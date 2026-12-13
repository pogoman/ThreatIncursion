package threatinc;

import java.util.ArrayList;
import java.util.List;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FleetAssignment;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.util.Misc;

import org.lwjgl.util.vector.Vector2f;

/**
 * THE EXPEDITION GOES ON (the user, 2026-12-13: "if expedition takes a world and has capacity to take another it
 * should"; the split run that day eradicated Rathon with 52,000 marines alive and 22 fleets over it, and all of it
 * went home with seven ports down). A front that eradicates a hive while its faction's fleets still hold that orbit
 * (their landing's Defend orders, ThreatFleetOrders.adoptLandingDefend) lifts off into them instead of going home,
 * and the fleets fly to the system's next world: the weakest hive the survivors can land on ({@link #pick}). There
 * they land once most of them are over it and the orbit is theirs, and the Defend orders stand over the new front.
 * It repeats at every victory. Nothing aboard the fleets changes - the survivors and their armaments are carried
 * here, in the {@link Leg}, and go home ({@code ThreatGroundFronts.evacuate}) if the landing cannot be made.
 * Knobs: expeditionGoesOn, onwardOrbitMargin, onwardDays.
 */
public class ThreatOnward {
	public static final String KEY = "threatinc_onward";

	/** A landing force back aboard its fleets, on its way to the next world. */
	public static class Leg {
		public String factionId;
		public String systemId;
		public String worldId;
		public String worldName;
		/** The survivors - marines, armaments, what they learned: the front they lifted off from, off the map. */
		public ThreatGroundFronts.GroundFront force;
		public long since;
		/** An expedition that never spawned: no fleets, the flotilla its landing left over the front (GroundFront.coverFP) carries them. */
		public boolean cover;
		/** Where the system is, for the way home (evacuate picks the nearest base). */
		public float hyperX, hyperY;
	}

	@SuppressWarnings("unchecked")
	public static List<Leg> legs() {
		Object val = Global.getSector().getPersistentData().get(KEY);
		if (!(val instanceof List)) {
			val = new ArrayList<Leg>();
			Global.getSector().getPersistentData().put(KEY, val);
		}
		return (List<Leg>) val;
	}

	/** Whether a landing force of the faction's is on its way to this world: its fleets' Defend orders stand with no front under them yet. */
	public static boolean pending(String factionId, String worldId) {
		if (factionId == null || worldId == null) return false;
		for (Leg leg : legs()) {
			if (factionId.equals(leg.factionId) && worldId.equals(leg.worldId)) return true;
		}
		return false;
	}

	/** Whether a landing force of the faction's is between worlds in this system: its blockades hold meanwhile. */
	public static boolean pendingIn(String factionId, String systemId) {
		if (factionId == null || systemId == null) return false;
		for (Leg leg : legs()) {
			if (factionId.equals(leg.factionId) && systemId.equals(leg.systemId)) return true;
		}
		return false;
	}

	/** The faction's fleets on a landing's Defend (or a blockade) over the world, alive. */
	protected static List<ThreatFleetOrders.Order> holding(String factionId, String worldId) {
		List<ThreatFleetOrders.Order> list = new ArrayList<ThreatFleetOrders.Order>();
		for (ThreatFleetOrders.Order o : ThreatFleetOrders.all()) {
			if (!ThreatFleetOrders.KIND_DEFEND.equals(o.kind) || !o.indefinite()) continue;
			if (!factionId.equals(o.factionId) || !worldId.equals(o.targetId)) continue;
			if (o.fleet == null || !o.fleet.isAlive() || o.fleet.isExpired()) continue;
			list.add(o);
		}
		return list;
	}

	protected static float points(List<ThreatFleetOrders.Order> orders) {
		float fp = 0f;
		for (ThreatFleetOrders.Order o : orders) fp += o.fleet.getFleetPoints();
		return fp;
	}

	/** The system's hives that stand, {@code exceptId} left out. */
	protected static List<MarketAPI> hives(String systemId, String exceptId) {
		List<MarketAPI> list = new ArrayList<MarketAPI>();
		for (MarketAPI m : ThreatIncData.getLiveColonyMarkets(systemId)) {
			if (m == null || !m.isInEconomy() || m.getPrimaryEntity() == null) continue;
			if (exceptId != null && exceptId.equals(m.getId())) continue;
			if (!ThreatGroundFronts.isHiveTarget(m) || !ThreatGroundFronts.strataTarget(m)) continue;
			list.add(m);
		}
		return list;
	}

	/** Whether the hive is suppressed as it stands: nothing left to raid (its port down past reRaidDays), no fleet in or out (ThreatBudding.sealed), or an army of the faction's on it. */
	protected static boolean suppressed(MarketAPI m, String factionId) {
		ThreatGroundFronts.GroundFront f = ThreatGroundFronts.getFront(m.getId());
		if (f != null && factionId.equals(ThreatGroundFronts.ownerOf(f))) return true;
		return ThreatPurgeFGI.raidTargets(m).isEmpty() || ThreatBudding.sealed(m);
	}

	/**
	 * THE NEXT WORLD: the weakest hive of the system (least to dig in) the marines can land on
	 * (ThreatPurgeFGI.canLand), with no army on it, whose swarms the fleets outweigh by onwardOrbitMargin - and
	 * only while every OTHER hive is suppressed (the whole system before a landing, the user's rule of
	 * 2026-12-13). Null with none; {@code why} then says what stood in the way, for the log.
	 */
	protected static MarketAPI pick(String factionId, String systemId, String exceptId, float marines, float fp, StringBuilder why) {
		List<MarketAPI> all = hives(systemId, exceptId);
		if (all.isEmpty()) {
			if (why != null) why.append("no hive stands in the system");
			return null;
		}
		List<MarketAPI> up = new ArrayList<MarketAPI>();
		for (MarketAPI m : all) {
			if (!suppressed(m, factionId)) up.add(m);
		}
		if (up.size() > 1) {
			if (why != null) why.append(up.size() + " worlds are not suppressed (" + up.get(0).getName() + ", " + up.get(1).getName() + ")");
			return null;
		}
		MarketAPI best = null;
		float bestNeed = Float.MAX_VALUE;
		String last = null;
		// one world not suppressed: only it can take the landing - the fleets over it seal it
		for (MarketAPI m : up.isEmpty() ? all : up) {
			if (ThreatGroundFronts.getFront(m.getId()) != null) continue;
			float need = ThreatGroundFronts.grindRequirement(m);
			if (!ThreatPurgeFGI.canLand(m, marines, factionId)) {
				last = (int) marines + " marines cannot dig in on " + m.getName() + " (" + (int) need + " needed)";
				continue;
			}
			float swarm = ThreatGroundFronts.friendlyPointsNear(Factions.THREAT, m);
			if (fp < ThreatIncConfig.onwardOrbitMargin() * swarm) {
				last = (int) fp + " FP do not outweigh the " + (int) swarm + " FP of swarms over " + m.getName();
				continue;
			}
			if (need < bestNeed) {
				bestNeed = need;
				best = m;
			}
		}
		if (best == null && why != null) why.append(last != null ? last : "every hive has an army on it");
		return best;
	}

	/** The fleets' orders move to the world: their Defend is over it from now, and they fly there. */
	protected static void retarget(List<ThreatFleetOrders.Order> orders, MarketAPI world, String task) {
		for (ThreatFleetOrders.Order o : orders) {
			o.targetId = world.getId();
			o.targetName = world.getName();
			o.blockade = false;
			o.arrived = false;
			o.fleet.clearAssignments();
			o.fleet.addAssignment(FleetAssignment.ORBIT_AGGRESSIVE, world.getPrimaryEntity(), ThreatFleetOrders.NO_TERM_DAYS, task);
		}
	}

	/** A line for the log of the expedition these fleets came with (ThreatPurgeFGI.journalFor), once. */
	protected static void journal(List<ThreatFleetOrders.Order> orders, String text) {
		for (ThreatFleetOrders.Order o : orders) {
			if (ThreatPurgeFGI.journalFor(o.fleet, text)) return;
		}
	}

	/**
	 * A front has eradicated its hive (ThreatGroundFronts.hiveGroundVictory, in place of the evacuation): true when
	 * its survivors lift off into the fleets over it and go on to the system's next world - the caller then sends
	 * nobody home.
	 */
	public static boolean goOn(ThreatGroundFronts.GroundFront front, MarketAPI dead, StarSystemAPI system, Vector2f hyperLoc) {
		if (!ThreatIncConfig.expeditionGoesOn() || front == null || dead == null || system == null) return false;
		String fid = ThreatGroundFronts.ownerOf(front);
		if (fid == null || Factions.THREAT.equals(fid)) return false;
		int marines = Math.round(front.marines);
		List<ThreatFleetOrders.Order> held = holding(fid, dead.getId());
		// off screen there are no fleets: the flotilla the landing left over the front stands for them
		boolean cover = held.isEmpty() && front.coverFP > 0f;
		if (held.isEmpty() && !cover) return false;
		float fleet = cover ? front.coverFP : points(held);
		StringBuilder why = new StringBuilder();
		MarketAPI next = pick(fid, system.getId(), dead.getId(), marines, fleet, why);
		if (next == null) {
			ThreatIncConfig.log("Onward from " + dead.getName() + " (" + fid + "): no - " + why);
			return false;
		}
		Leg leg = new Leg();
		leg.factionId = fid;
		leg.systemId = system.getId();
		leg.worldId = next.getId();
		leg.worldName = next.getName();
		leg.force = front;
		leg.cover = cover;
		leg.since = Global.getSector().getClock().getTimestamp();
		if (hyperLoc != null) {
			leg.hyperX = hyperLoc.x;
			leg.hyperY = hyperLoc.y;
		}
		legs().add(leg);
		retarget(held, next, "moving to land on " + next.getName());
		ThreatIncConfig.log("Onward from " + dead.getName() + " (" + fid + "): " + marines + " marines and "
				+ (int) Math.floor(front.armaments) + " armaments aboard " + held.size() + " fleets, " + (int) fleet
				+ " FP - the landing goes to " + next.getName() + " (" + (int) ThreatGroundFronts.grindRequirement(next) + " to dig in)");
		journal(held, dead.getName() + " eradicated: " + Misc.getWithDGS(marines) + " marines back aboard.");
		journal(held, "The landing goes to " + next.getName() + ".");
		if (front.isPlayerOwned()) {
			ThreatNotice.titled("Landing Moves On").icon(Global.getSector().getPlayerFaction())
					.line("%s marines lift off from %s.", ThreatNotice.green(Misc.getWithDGS(marines)), dead.getName())
					.line("The landing goes to %s.", ThreatNotice.market(next))
					.send();
		}
		return true;
	}

	/** Each order poll (ThreatFleetOrders.poll): every landing force between worlds lands, moves to another world or goes home. */
	public static void poll() {
		if (legs().isEmpty()) return;
		for (Leg leg : new ArrayList<Leg>(legs())) {
			try {
				tend(leg);
			} catch (RuntimeException e) {
				// never the order poll's problem: the survivors go home
				ThreatIncConfig.log("Onward to " + leg.worldName + " threw: " + e);
				legs().remove(leg);
			}
		}
	}

	protected static void tend(Leg leg) {
		String fid = leg.factionId;
		List<ThreatFleetOrders.Order> held = holding(fid, leg.worldId);
		int marines = Math.round(leg.force.marines);
		if (held.isEmpty() && !leg.cover) {
			home(leg, held, "no fleet is left to carry them");
			return;
		}
		float fleet = leg.cover ? Math.max(0f, leg.force.coverFP) : points(held);
		MarketAPI world = Global.getSector().getEconomy().getMarket(leg.worldId);
		boolean gone = world == null || !world.isInEconomy() || world.getPrimaryEntity() == null
				|| !ThreatGroundFronts.isHiveTarget(world) || !ThreatGroundFronts.strataTarget(world);
		ThreatGroundFronts.GroundFront there = gone ? null : ThreatGroundFronts.getFront(world.getId());
		boolean ours = there != null && fid.equals(ThreatGroundFronts.ownerOf(there));
		if (gone || (there != null && !ours) || (!ours && !ThreatPurgeFGI.canLand(world, marines, fid))) {
			StringBuilder why = new StringBuilder();
			MarketAPI next = pick(fid, leg.systemId, null, marines, fleet, why);
			if (next == null) {
				home(leg, held, why.toString());
				return;
			}
			if (!next.getId().equals(leg.worldId)) {
				ThreatIncConfig.log("Onward (" + fid + "): " + leg.worldName + " cannot be landed on - the landing goes to " + next.getName());
				journal(held, "The landing goes to " + next.getName() + ".");
				leg.worldId = next.getId();
				leg.worldName = next.getName();
				retarget(held, next, "moving to land on " + next.getName());
			}
			return;
		}
		float days = Global.getSector().getClock().getElapsedDaysSince(leg.since);
		if (days > ThreatIncConfig.onwardDays()) {
			home(leg, held, (int) days + " days with the orbit of " + leg.worldName + " not taken");
			return;
		}
		// most of the fleets over the world and its orbit theirs: down they go
		float fp = fleet, near = 0f;
		for (ThreatFleetOrders.Order o : held) {
			if (ThreatGroundFronts.nearWorld(o.fleet, world)) near += o.fleet.getFleetPoints();
		}
		if (leg.cover) {
			// off screen: the flight between the worlds, then the swarms over it outweighed
			if (days < ThreatIncConfig.onwardCoverDays()) return;
			float swarm = ThreatGroundFronts.friendlyPointsNear(Factions.THREAT, world);
			if (fp < ThreatIncConfig.onwardOrbitMargin() * swarm) {
				ThreatIncConfig.logQuiet("onward:" + fid + ":" + leg.worldId, "Onward to " + leg.worldName + " (" + fid + "): "
						+ (int) fp + " FP against " + (int) swarm + " FP of swarms over it");
				return;
			}
		} else {
			// the fleets there outweigh the swarms over it: the rest come in over the front (run 2026-12-13: with
			// 60% of the fleet asked for, 22 fleets took six weeks to gather over Big Ping against the swarms
			// its neighbours sent, one of them alone over it and unopposed for the first of them)
			float swarm = ThreatGroundFronts.friendlyPointsNear(Factions.THREAT, world);
			if (near <= 0f || near < ThreatIncConfig.onwardOrbitMargin() * swarm || ThreatGroundFronts.orbitContestedFor(fid, world)) {
				ThreatIncConfig.logQuiet("onward:" + fid + ":" + leg.worldId, "Onward to " + leg.worldName + " (" + fid + "): "
						+ (int) near + " of " + (int) fp + " FP over it, " + (int) swarm + " FP of swarms");
				return;
			}
		}
		float level = ThreatMarineXP.frontLevel(leg.force);
		float arms = (float) Math.floor(leg.force.armaments);
		ThreatGroundFronts.GroundFront f = ThreatGroundFronts.landOrReinforce(world, fid, marines, arms);
		if (f == null) return;
		// what they learned on the last world lands with them
		if (!ours) f.xp = f.marines * Math.max(0f, Math.min(ThreatMarineXP.MAX_LEVEL, level));
		if (leg.cover) f.coverFP = Math.max(f.coverFP, fp);
		legs().remove(leg);
		retarget(held, world, ThreatFleetOrders.orbitTask(ThreatFleetOrders.KIND_DEFEND, world.getName()));
		ThreatIncConfig.log("Onward (" + fid + "): landed on " + world.getName() + " - " + marines + " marines, " + (int) arms
				+ " armaments, " + held.size() + " fleets, " + (int) fp + " FP over it");
		journal(held, "Landed on " + world.getName() + ": " + Misc.getWithDGS(marines) + " marines, "
				+ Misc.getWithDGS((int) arms) + " heavy armaments.");
	}

	/** No landing: the survivors go home as a front's do (ThreatGroundFronts.evacuate), and the fleets' orders, with no front and no leg, end at the next poll. */
	protected static void home(Leg leg, List<ThreatFleetOrders.Order> held, String why) {
		legs().remove(leg);
		ThreatIncConfig.log("Onward to " + leg.worldName + " (" + leg.factionId + "): home - " + why);
		journal(held, "No landing on " + leg.worldName + ": " + why + ".");
		ThreatGroundFronts.evacuate(leg.force, null, new Vector2f(leg.hyperX, leg.hyperY));
	}
}
