package threatinc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.intel.group.FGRaidAction.FGRaidType;
import com.fs.starfarer.api.impl.campaign.intel.group.GenericRaidFGI.GenericRaidParams;
import com.fs.starfarer.api.impl.campaign.missions.FleetCreatorMission.FleetStyle;
import com.fs.starfarer.api.impl.campaign.missions.hub.HubMissionWithTriggers.ComplicationRepImpact;
import com.fs.starfarer.api.util.Misc;

/**
 * THE GRAND FLEET (the user, 2026-10-26, docs/grand-fleet.md): an NPC faction's whole offence is one
 * grand fleet. It musters at the base nearest the nearest known Threat world to a share of the navy
 * (the board's Navy figure), waits for the hulls and for the fuel and supplies of a cruise, sails
 * with every marine and armament the base and its donors hold - nothing sized to the target - and
 * destroys the nearest Threat world (ships against whatever holds the orbit, fuel razing strata,
 * marines landing when the beachhead holds), then the next nearest from where it stands, until fuel
 * or supplies fall to the passage home plus a reserve. Each leg is a {@link ThreatPurgeFGI}; a hop
 * hands everything aboard - the live fleets, the marines, the ordnance, the hold - to the next leg,
 * which sails from the system just fought in ({@link ThreatPurgeFGI#hopFrom}). Knob npcGrandFleet;
 * off, the council's sized sieges run as before.
 */
public class ThreatGrandFleets {

	protected static final String KEY = "threatinc_grandFleets";

	/** One faction's grand fleet: what it musters toward, or the leg it is on. Persisted. */
	public static class GrandFleet {
		public String factionId;
		public String baseId;
		public float sizeFP;
		public String targetSystemId;
		public String why = "";
		public ThreatPurgeFGI purge;
		/** Every expedition of the faction not yet ended (live); null on a save from before 2026-12-14, where purge alone is out. */
		public List<ThreatPurgeFGI> outs;
		public int leg;
		public int destroyed;
		public long sailed;
		/** A day's burn as banked at launch: the hold over the cruise, the ordnance over the cruise. */
		public float dailySupplies, dailyFuel;
		/** The systems the muster banked fuel for after the target, in order (chainFrom): the hops try them first. */
		public List<String> chainIds;
		/** When the muster against {@link #targetSystemId} began (musterDoctrine): how long it has waited for a higher mission. */
		public long musterSince;
		/** SAVE, THEN SEND (2026-12-15, musterSaving): hold - the navy holds its faction's other spending, since holdSince, last judged on holdDay; sending - its colonies are shipping a funded mission's stock to the muster base. */
		public boolean hold, sending;
		public long holdSince;
		public float holdDay;
		/** System id -> timestamp a leg was called off over it (calledOff); null on an older save. */
		public Map<String, Long> retryAfter;
		public GrandFleet() {}
	}

	@SuppressWarnings("unchecked")
	protected static Map<String, GrandFleet> all() {
		Object v = Global.getSector().getPersistentData().get(KEY);
		if (!(v instanceof Map)) {
			v = new LinkedHashMap<String, GrandFleet>();
			Global.getSector().getPersistentData().put(KEY, v);
		}
		return (Map<String, GrandFleet>) v;
	}

	public static GrandFleet of(String factionId) {
		GrandFleet g = all().get(factionId);
		if (g == null) {
			g = new GrandFleet();
			g.factionId = factionId;
			all().put(factionId, g);
		}
		return g;
	}

	/** Once a day (ThreatWarCouncil.advance): every NPC faction at war musters or sends its grand fleet. */
	public static void daily(Random random) {
		IncursionManager.pruneEndedPurges();
		IncursionManager.pruneEndedOperations();
		if (!ThreatIncConfig.npcGrandFleet()) return;
		for (String fid : new ArrayList<String>(ThreatWarState.warFactionIds())) {
			FactionAPI faction = Global.getSector().getFaction(fid);
			if (faction == null || faction.isPlayerFaction() || !ThreatWarState.isAtWar(fid)) continue;
			if (ThreatIncConfig.npcNavyDoctrine()) musterDoctrine(faction, random);
			else muster(faction, random);
		}
	}

	protected static boolean out(GrandFleet g) {
		if (g.purge == null) return false;
		if (g.purge.isEnded() || g.purge.isEnding() || g.purge.isAborted()) {
			g.purge = null;
			return false;
		}
		return true;
	}

	/**
	 * The faction's expeditions not yet ended (the user, 2026-12-14: a navy of 150k FP had one 3,000-FP expedition out
	 * and 98% of its hulls at home - "a faction launches another expedition whenever it has the hulls and stock for
	 * one"). One that is ending or aborted still holds its hulls until it has ended, and counts here.
	 */
	protected static List<ThreatPurgeFGI> live(GrandFleet g) {
		if (g.outs == null) g.outs = new ArrayList<ThreatPurgeFGI>();
		if (g.purge != null && !g.outs.contains(g.purge)) g.outs.add(g.purge);
		for (java.util.Iterator<ThreatPurgeFGI> it = g.outs.iterator(); it.hasNext();) {
			ThreatPurgeFGI p = it.next();
			if (p == null || p.isEnded()) it.remove();
		}
		if (g.purge != null && !g.outs.contains(g.purge)) g.purge = null;
		return g.outs;
	}

	/** The faction's military score, the board's Navy figure: hulls free and at sea. */
	public static float navy(String factionId) {
		return ThreatHulls.freeFP(factionId) + ThreatHulls.committedFP(factionId);
	}

	/**
	 * What the faction's grand fleet musters to: the share of its navy, within the floor and cap. The floor is a
	 * floor (run gf1, 2026-10-26: the Diktat sailed its whole 243-FP navy, then 75 FP, into a 1,214-FP swarm):
	 * a navy below it waits for its yards.
	 */
	public static float musterFP(String factionId) {
		float navy = navy(factionId);
		float size = Math.max(ThreatIncConfig.grandFleetShare() * navy, ThreatIncConfig.grandFleetMinFP());
		return Math.max(0f, Math.min(size, ThreatIncConfig.grandFleetMaxFP()));
	}

	/**
	 * The fuel that razes every hive of the targets to nothing as they stand on arrival (ThreatStrata.atArrival,
	 * ThreatGroundFronts.fuelPerStratum), x grandFleetOrdnanceMargin for what grows under the guns. Run gf1
	 * (2026-10-26) banked grandFleetCruiseDays of razing at the fleet's full rate instead: 723,000 fuel for the
	 * Hegemony's 3,000 FP, and no grand fleet but the Diktat's sailed in a year.
	 */
	public static float razeFuel(List<MarketAPI> targets) {
		float strata = 0f;
		if (targets != null) {
			for (MarketAPI t : targets) {
				if (t != null && t.isInEconomy() && ThreatStrata.has(t)) strata += Math.max(0f, ThreatStrata.atArrival(t));
			}
		}
		return strata * ThreatGroundFronts.fuelPerStratum() * Math.max(1f, ThreatIncConfig.grandFleetOrdnanceMargin());
	}

	/** The swarm fleet points the observer last saw over the system's worlds (IncursionManager.systemSwarms) x grandFleetOutweigh: what a grand fleet must bring to pick it. */
	public static float swarmsSeen(String observer, StarSystemAPI system) {
		return IncursionManager.systemSwarms(observer, system) * Math.max(0f, ThreatIncConfig.grandFleetOutweigh());
	}

	/** Whether a leg called off over the system within grandFleetRetryDays: it is not picked again until then. */
	public static boolean onCooldown(GrandFleet g, StarSystemAPI system) {
		if (g == null || g.retryAfter == null || system == null) return false;
		Long at = g.retryAfter.get(system.getId());
		if (at == null) return false;
		if (Global.getSector().getClock().getElapsedDaysSince(at) < Math.max(0f, ThreatIncConfig.grandFleetRetryDays())) return true;
		g.retryAfter.remove(system.getId());
		return false;
	}

	/** A leg called off over a world (ThreatPurgeFGI.callOff, outweighed by the swarms it met): its system waits grandFleetRetryDays. */
	public static void calledOff(ThreatPurgeFGI purge, MarketAPI at) {
		if (purge == null || !(purge.isGrandFleet() || purge.isNavy()) || purge.getFaction() == null || at == null || at.getStarSystem() == null) return;
		GrandFleet g = of(purge.getFaction().getId());
		if (g.retryAfter == null) g.retryAfter = new HashMap<String, Long>();
		g.retryAfter.put(at.getStarSystem().getId(), Global.getSector().getClock().getTimestamp());
	}

	/** Difficulty points, grandFleetPointsPerFleet a fleet, summing to about fp / 25. */
	public static List<Integer> sizesFor(float fp) {
		List<Integer> sizes = new ArrayList<Integer>();
		int points = Math.round(fp / IncursionManager.FP_PER_RESPONSE_DIFFICULTY);
		int per = ThreatIncConfig.grandFleetPointsPerFleet();
		while (points >= per) {
			sizes.add(per);
			points -= per;
		}
		if (points >= 3 || sizes.isEmpty()) sizes.add(Math.max(3, points));
		return sizes;
	}

	/** The known Threat worlds, by star system, as the observer knows them. */
	protected static Map<StarSystemAPI, List<MarketAPI>> knownHives(String observer) {
		Map<StarSystemAPI, List<MarketAPI>> by = new LinkedHashMap<StarSystemAPI, List<MarketAPI>>();
		for (MarketAPI m : ThreatIncData.getAllLiveColonyMarkets()) {
			if (m == null || !m.isInEconomy() || !ThreatGroundFronts.isHiveTarget(m)) continue;
			StarSystemAPI s = m.getStarSystem();
			if (s == null || !ThreatIntel.known(observer, s.getId())) continue;
			List<MarketAPI> l = by.get(s);
			if (l == null) by.put(s, l = new ArrayList<MarketAPI>());
			l.add(m);
		}
		return by;
	}

	/** The faction's bases (its own, and allies' staging hosts) in reach of the system, nearest first. */
	protected static List<MarketAPI> basesFor(String fid, StarSystemAPI s) {
		List<MarketAPI> out = new ArrayList<MarketAPI>();
		for (MarketAPI b : IncursionManager.siegeBasesFor(s)) {
			if (b == null || !b.isInEconomy()) continue;
			if (fid.equals(b.getFactionId()) || ThreatCoalition.stagingHost(b, fid)) out.add(b);
		}
		return out;
	}

	protected static float ly(StarSystemAPI a, StarSystemAPI b) {
		if (a == null || b == null) return Float.MAX_VALUE;
		return Misc.getDistanceLY(a.getLocation(), b.getLocation());
	}

	protected static void muster(FactionAPI faction, Random random) {
		String fid = faction.getId();
		GrandFleet g = of(fid);
		if (out(g)) return;
		float size = musterFP(fid);
		g.sizeFP = size;
		if (size <= 0f) {
			g.why = "no navy";
			return;
		}
		// the nearest known Threat world a base of ours reaches, and that base
		String observer = ThreatIntel.observerOf(faction);
		StarSystemAPI target = null;
		MarketAPI base = null;
		float best = Float.MAX_VALUE;
		Map<StarSystemAPI, List<MarketAPI>> hives = knownHives(observer);
		String refused = null;
		float refusedAt = Float.MAX_VALUE;
		for (StarSystemAPI s : hives.keySet()) {
			List<MarketAPI> bases = basesFor(fid, s);
			if (bases.isEmpty()) continue;
			float d = ly(bases.get(0).getStarSystem(), s);
			if (d >= best) continue;
			// run gf1 (2026-10-26): a 250-FP grand fleet sailed into Sindria's 1,214-FP swarm four times over
			if (onCooldown(g, s)) {
				if (d < refusedAt) { refusedAt = d; refused = "called off over " + s.getName() + " lately"; }
				continue;
			}
			float swarms = swarmsSeen(observer, s);
			if (swarms > size) {
				if (d < refusedAt) {
					refusedAt = d;
					refused = Misc.getWithDGS(Math.round(swarms)) + " FP of swarms seen at " + s.getName() + " against " + (int) size;
				}
				continue;
			}
			best = d;
			target = s;
			base = bases.get(0);
		}
		if (target == null || base == null) {
			g.why = refused != null ? "outweighed - " + refused : "no known Threat world in reach";
			g.baseId = null;
			g.targetSystemId = null;
			ThreatIncConfig.logQuiet("grand:" + fid, "Grand fleet " + fid + ": " + (refused != null
					? "no Threat world it outweighs - " + refused : "no known Threat world in reach of a base"));
			return;
		}
		g.baseId = base.getId();
		g.targetSystemId = target.getId();
		List<MarketAPI> targets = hives.get(target);
		// the hulls
		float free = ThreatHulls.enabled() ? ThreatHulls.freeFP(fid) : size;
		if (free < size) {
			g.why = "hulls " + (int) free + " of " + (int) size + " FP";
			ThreatFactionStock.noteHullShort(fid, size - free);
			ThreatIncConfig.logQuiet("grand:" + fid, "Grand fleet " + fid + ": musters at " + base.getName() + " for "
					+ target.getName() + " - " + g.why);
			return;
		}
		// the cruise: the passage out, the fuel that razes the targets (razeFuel), grandFleetCruiseDays of the hold
		List<Integer> sizes = sizesFor(size);
		float fp = ThreatAidCapacity.expeditionPoints(sizes);
		int points = 0;
		for (Integer s : sizes) points += s;
		float cruise = Math.max(1f, ThreatIncConfig.grandFleetCruiseDays());
		float passage = IncursionManager.expeditionPassage(base, target, sizes);
		// THE RAZING FUEL IS TAKEN AS FOUND, NEVER A HOLD (the user, 2026-10-27, on hw288c where no grand fleet ever sailed:
		// every base read "fuel 0 of 180,000-355,000" on a fuel income of 0 - "every attack goes with whatever it has, they
		// can still land marines and defend the orbit"): the muster waits on hulls, the passage out and the cruise's
		// supplies only; razeFuel is what the convoys stage for and the log reads against, the kill bank (grandFleetKills,
		// grandFleetOrdnanceMargin) is gone and a hop is decided from what is aboard (hopNeed)
		float ordnance = razeFuel(targets);
		g.chainIds = new ArrayList<String>();
		float fuelWant = passage;
		float suppliesWant = IncursionManager.siegeSuppliesPerPoint(base, faction, target, cruise) * points;
		List<MarketAPI> donors = IncursionManager.siegeDonors(base, faction, target);
		List<MarketAPI> pool = ThreatIncConfig.siegePoolProvisions() ? donors : new ArrayList<MarketAPI>();
		List<MarketAPI> marinePool = ThreatIncConfig.siegePoolMarines() ? donors : new ArrayList<MarketAPI>();
		float haveFuel = IncursionManager.siegePooled(base, pool, Commodities.FUEL);
		float haveSupplies = Math.max(0f, IncursionManager.siegePooled(base, pool, Commodities.SUPPLIES)
				- ThreatFactionStock.yardWant(fid));
		float marines = IncursionManager.siegePooled(base, marinePool, Commodities.MARINES);
		float arms = IncursionManager.siegePooled(base, marinePool, Commodities.HAND_WEAPONS);
		if (haveFuel < fuelWant || haveSupplies < suppliesWant) {
			g.why = haveFuel < fuelWant ? "fuel " + Misc.getWithDGS(Math.round(haveFuel)) + " of " + Misc.getWithDGS(Math.round(fuelWant))
					: "supplies " + Misc.getWithDGS(Math.round(haveSupplies)) + " of " + Misc.getWithDGS(Math.round(suppliesWant));
			if (haveFuel < fuelWant) ThreatFactionStock.noteShort(fid, Commodities.FUEL, fuelWant - haveFuel);
			if (haveSupplies < suppliesWant) ThreatFactionStock.noteShort(fid, Commodities.SUPPLIES, suppliesWant - haveSupplies);
			// the convoys fill the base for it, as they fill a staged hammer's
			ThreatConvoys.stageForPlay(base, "grand:" + fid, fid, target,
					new float[] { marines, arms, fuelWant + ordnance, suppliesWant });
			ThreatIncConfig.logQuiet("grand:" + fid, "Grand fleet " + fid + ": musters at " + base.getName() + " for "
					+ target.getName() + " (" + (int) size + " FP, " + (int) best + " ly) - " + g.why);
			return;
		}
		launch(g, faction, base, target, targets, sizes, fp, passage, ordnance, suppliesWant, cruise, random);
	}

	/**
	 * The next {@code n} known Threat systems a grand fleet of {@code size} would hop to from {@code from}: each the
	 * nearest from the one before that it outweighs and was not called off over lately (the muster's bank prices them).
	 */
	protected static List<StarSystemAPI> chainFrom(GrandFleet g, String observer, StarSystemAPI from, float size,
			Map<StarSystemAPI, List<MarketAPI>> hives, int n, List<StarSystemAPI> skip) {
		List<StarSystemAPI> out = new ArrayList<StarSystemAPI>();
		StarSystemAPI at = from;
		while (out.size() < n) {
			StarSystemAPI next = null;
			float best = Float.MAX_VALUE;
			for (StarSystemAPI s : hives.keySet()) {
				if (s == from || out.contains(s) || (skip != null && skip.contains(s))) continue;
				float d = ly(at, s);
				if (d >= best || onCooldown(g, s) || swarmsSeen(observer, s) > size) continue;
				best = d;
				next = s;
			}
			if (next == null) break;
			out.add(next);
			at = next;
		}
		return out;
	}

	/**
	 * (Unused since 2026-10-27 - no kill bank; kept for the sighting rule it records.) The chain the muster banked for. The worlds already in it stay while they stand and were not called off over
	 * ({@link #onCooldown}) - a sighting of swarms above the fleet's size is weighed at the hop (legDone), not
	 * here: run gf5, a day's sighting at Yma dropped it from the bank the day the Hegemony sailed, and three
	 * cruises running came up a few thousand fuel short of it (the user, 2026-10-27: hold the chain) - and
	 * {@link #chainFrom} fills the rest from the last of them.
	 */
	protected static List<StarSystemAPI> heldChain(GrandFleet g, String observer, StarSystemAPI target, float size,
			Map<StarSystemAPI, List<MarketAPI>> hives, int n) {
		List<StarSystemAPI> out = new ArrayList<StarSystemAPI>();
		if (g.chainIds != null) {
			for (String id : g.chainIds) {
				if (out.size() >= n) break;
				StarSystemAPI s = Global.getSector().getStarSystem(id);
				if (s == null || s == target || out.contains(s) || !hives.containsKey(s) || onCooldown(g, s)) continue;
				out.add(s);
			}
		}
		if (out.size() < n) {
			List<StarSystemAPI> skip = new ArrayList<StarSystemAPI>(out);
			skip.add(target);
			StarSystemAPI from = out.isEmpty() ? target : out.get(out.size() - 1);
			out.addAll(chainFrom(g, observer, from, size, hives, n - out.size(), skip));
		}
		return out;
	}

	/** ", then X, Y" for the log, or nothing. */
	protected static String chainNames(List<StarSystemAPI> chain) {
		if (chain == null || chain.isEmpty()) return "";
		StringBuilder b = new StringBuilder(", then ");
		for (int i = 0; i < chain.size(); i++) {
			if (i > 0) b.append(", ");
			b.append(chain.get(i).getName());
		}
		return b.toString();
	}

	/** A system the navy could attack from its nearest base, with what that base holds for it. */
	protected static class Candidate {
		StarSystemAPI system;
		MarketAPI base;
		List<MarketAPI> targets;
		float ly, passage, suppliesWant, haveFuel, haveSupplies, marines, arms, impact;
		ThreatSuppression.Plan plan;

		boolean provisioned() {
			return haveFuel >= passage && haveSupplies >= suppliesWant;
		}
	}

	protected static Candidate candidate(FactionAPI faction, MarketAPI base, StarSystemAPI s, List<MarketAPI> targets,
			List<Integer> sizes, float fp, int points, float cruise) {
		return candidate(faction, base, s, targets, sizes, fp, points, cruise, false);
	}

	/** As above; {@code pooled}: the fuel, supplies and marines are what the base and every colony whose stock reaches it hold TOGETHER (ThreatConvoys.navyPooled) - what a navy that saves before it sends is judged on (musterSaving). */
	protected static Candidate candidate(FactionAPI faction, MarketAPI base, StarSystemAPI s, List<MarketAPI> targets,
			List<Integer> sizes, float fp, int points, float cruise, boolean pooled) {
		String fid = faction.getId();
		Candidate c = new Candidate();
		c.system = s;
		c.base = base;
		c.targets = targets;
		c.ly = ly(base.getStarSystem(), s);
		c.passage = IncursionManager.expeditionPassage(base, s, sizes);
		c.suppliesWant = IncursionManager.siegeSuppliesPerPoint(base, faction, s, cruise) * points;
		List<MarketAPI> donors = IncursionManager.siegeDonors(base, faction, s);
		List<MarketAPI> pool = ThreatIncConfig.siegePoolProvisions() ? donors : new ArrayList<MarketAPI>();
		List<MarketAPI> marinePool = ThreatIncConfig.siegePoolMarines() ? donors : new ArrayList<MarketAPI>();
		c.haveFuel = IncursionManager.siegePooled(base, pool, Commodities.FUEL);
		c.haveSupplies = Math.max(0f, IncursionManager.siegePooled(base, pool, Commodities.SUPPLIES) - ThreatFactionStock.yardWant(fid));
		c.marines = IncursionManager.siegePooled(base, marinePool, Commodities.MARINES);
		c.arms = IncursionManager.siegePooled(base, marinePool, Commodities.HAND_WEAPONS);
		if (pooled) {
			c.haveFuel = ThreatConvoys.navyPooled(base, faction, Commodities.FUEL);
			c.haveSupplies = Math.max(0f, ThreatConvoys.navyPooled(base, faction, Commodities.SUPPLIES) - ThreatFactionStock.yardWant(fid));
			c.marines = ThreatConvoys.navyPooled(base, faction, Commodities.MARINES);
		}
		c.plan = ThreatSuppression.assess(s, targets, fp, c.marines, cruise, Math.max(0f, c.haveFuel - c.passage));
		return c;
	}

	/**
	 * THE HIGHEST MISSION THE MUSTER MEETS (the user, 2026-12-13: "they sail when they meet the recommended criteria
	 * for any of the three mission types ... if they are close to full siege they shouldn't send bombing run right
	 * before ... If they simply can't generate enough marines then they might only do bombing expeditions"): a
	 * siege with its needs met; else a raid, else a bombing - but with npcMissionWaitShare of the marines the next
	 * mission up takes, it waits for that one, npcMissionWaitDays at most. Null: it waits, {@code why} says for what.
	 */
	protected static String choose(ThreatSuppression.Plan p, float waited, String[] why) {
		if (ThreatSuppression.SIEGE.equals(p.type)) return ThreatSuppression.SIEGE;
		boolean patient = waited < ThreatIncConfig.npcMissionWaitDays();
		float share = Math.max(0f, ThreatIncConfig.npcMissionWaitShare());
		if (patient && p.landing != null && p.marinesNeed > 0f && p.marines >= share * p.marinesNeed) {
			why[0] = "marines " + Misc.getWithDGS(Math.round(p.marines)) + " of " + Misc.getWithDGS(Math.round(p.marinesNeed)) + " for a siege";
			return null;
		}
		if (p.raidMet()) return ThreatSuppression.RAID;
		if (patient && p.raidMarines > 0f && p.marines >= share * p.raidMarines) {
			why[0] = "marines " + Misc.getWithDGS(Math.round(p.marines)) + " of " + Misc.getWithDGS(Math.round(p.raidMarines)) + " for a raid";
			return null;
		}
		// WHAT IT HOLDS IS WHAT IT GOES WITH (the user, 2026-12-15: "they were supposed to raid if there isnt enough
		// fuel. sat bombing is just nice to have"): short of every port's party it raids the ports its marines cover,
		// the cheapest first, with a sat bomb wherever the fuel past the passage pays one; with no party at all, the
		// sat bombs that fuel pays. It never waits for a bombing's fuel - hw364c's musters stood 520 times on "fuel past
		// the passage 1,013 of 100,135 for a bombing, marines 552 of 28,483 for a raid"
		if (ThreatIncConfig.npcPartMissions()) {
			if (p.raidSome()) return ThreatSuppression.RAID;
			float least = p.raidLeast > 0f ? p.raidLeast : p.marinesNeed;
			// close to its first party it waits for it, as for the missions above
			boolean near = patient && p.raidLeast > 0f && p.marines >= share * p.raidLeast;
			if (!near && (p.bombingMet() || p.bombSome())) return ThreatSuppression.BOMBING;
			why[0] = "marines " + Misc.getWithDGS(Math.round(p.marines)) + " of " + Misc.getWithDGS(Math.round(least))
					+ (p.raidLeast > 0f ? " for a raid" : " for a siege");
			return null;
		}
		if (p.bombingMet()) return ThreatSuppression.BOMBING;
		why[0] = p.bombingNeed > 0f ? "fuel past the passage " + Misc.getWithDGS(Math.round(p.ordnance)) + " of "
				+ Misc.getWithDGS(Math.round(p.bombingNeed)) + " for a bombing, marines " + Misc.getWithDGS(Math.round(p.marines))
				+ " of " + Misc.getWithDGS(Math.round(p.raidMarines)) + " for a raid"
				: "marines " + Misc.getWithDGS(Math.round(p.marines)) + " of " + Misc.getWithDGS(Math.round(p.marinesNeed)) + " for a siege";
		return null;
	}

	/**
	 * AN NPC NAVY'S OFFENCE BY THE DOCTRINE (the user, 2026-12-13: "the whole grand fleet thing should be replaced
	 * with this new logic"; knob npcNavyDoctrine, off: {@link #muster}). The fleet is the grand fleet's muster
	 * (musterFP); the target is the nearest known Threat system in reach whose swarms that fleet covers
	 * (ThreatSuppression's fleet need) - or, before it, the one it could mount a full siege on whose loss costs the
	 * network most (ThreatNetwork.impact; "if they have enough to exterminate a system even if it's not closest
	 * that should also be a priority if it would potentially cause a density/isolation/accessibility hit on the
	 * network"). It waits for the hulls, the passage's fuel and the cruise's supplies, then launches the mission
	 * {@link #choose} names as an ordinary typed expedition (ThreatPurgeFGI.setNavy): it divides, bombs, raids,
	 * lands and goes on as the player's does, and comes home when it is done - no legs, no hops.
	 */
	protected static void musterDoctrine(FactionAPI faction, Random random) {
		String fid = faction.getId();
		GrandFleet g = of(fid);
		// SEVERAL AT ONCE (the user, 2026-12-14): the next expedition musters while others are out, at a system none of
		// them is bound for, on the hulls the ones out do not hold (an NPC expedition is not on the hull ledger, so what
		// it fights with comes off the free figure here). navyExpeditionsAtOnce caps them; 0: hulls and stock alone
		int atOnce = ThreatIncConfig.navyExpeditionsAtOnce();
		int active = 0;
		float outFP = 0f;
		java.util.Set<String> busy = new java.util.HashSet<String>();
		for (ThreatPurgeFGI p : live(g)) {
			outFP += Math.max(0f, p.fightingFP());
			if (p.isEnding() || p.isAborted()) continue;
			active++;
			StarSystemAPI at = p.targetSystem();
			if (at != null) busy.add(at.getId());
		}
		if (atOnce > 0 && active >= atOnce) {
			g.hold = false;
			g.sending = false;
			return;
		}
		float size = musterFP(fid);
		g.sizeFP = size;
		if (size <= 0f) {
			g.hold = false;
			g.sending = false;
			g.why = "no navy";
			return;
		}
		String observer = ThreatIntel.observerOf(faction);
		Map<StarSystemAPI, List<MarketAPI>> hives = knownHives(observer);
		List<Integer> sizes = sizesFor(size);
		float fp = ThreatAidCapacity.expeditionPoints(sizes);
		int points = 0;
		for (Integer s : sizes) points += s;
		float cruise = Math.max(1f, ThreatIncConfig.grandFleetCruiseDays());
		Candidate nearest = null, prize = null, ready = null, stuck = null;
		// SAVE, THEN SEND: every candidate is read on its base's whole stock network (musterSaving)
		boolean save = ThreatIncConfig.navySavesThenSends();
		String refused = null;
		float refusedAt = Float.MAX_VALUE;
		for (StarSystemAPI s : hives.keySet()) {
			List<MarketAPI> bases = basesFor(fid, s);
			if (bases.isEmpty()) continue;
			if (busy.contains(s.getId())) continue;
			float d = ly(bases.get(0).getStarSystem(), s);
			if (onCooldown(g, s)) {
				if (d < refusedAt) { refusedAt = d; refused = "called off over " + s.getName() + " lately"; }
				continue;
			}
			Candidate c = candidate(faction, bases.get(0), s, hives.get(s), sizes, fp, points, cruise, save);
			if (c.plan.fleetShort()) {
				if (d < refusedAt) {
					refusedAt = d;
					refused = Misc.getWithDGS(Math.round(c.plan.fleetNeed)) + " FP needed at " + s.getName() + " against " + (int) fp;
				}
				continue;
			}
			if (nearest == null || c.ly < nearest.ly) nearest = c;
			// stock on its way to a muster stays that muster's: the target does not change under the convoys
			if (save && g.sending && s.getId().equals(g.targetSystemId)) stuck = c;
			// the nearest it can launch some mission against with what its base there holds
			if (ThreatIncConfig.npcPartMissions() && c.provisioned() && (ThreatSuppression.SIEGE.equals(c.plan.type) || c.plan.raidSome()
					|| c.plan.bombSome()) && (ready == null || c.ly < ready.ly)) ready = c;
			if (ThreatSuppression.SIEGE.equals(c.plan.type) && c.provisioned()) {
				c.impact = ThreatNetwork.impact(s);
				if (c.impact > 0f && (prize == null || c.impact > prize.impact)) prize = c;
			}
		}
		Candidate c = stuck != null ? stuck : prize != null ? prize : ready != null ? ready : nearest;
		if (c == null) {
			g.hold = false;
			g.sending = false;
			g.why = refused != null ? "outweighed - " + refused : active > 0 ? "no other Threat world in reach" : "no known Threat world in reach";
			if (g.baseId != null) ThreatConvoys.clearPlayStaging("grand:" + fid);
			g.baseId = null;
			g.targetSystemId = null;
			g.musterSince = 0L;
			if (active == 0 || refused != null) ThreatIncConfig.logQuiet("grand:" + fid, "Navy " + fid + ": " + (refused != null
					? "no Threat system its fleet covers - " + refused : "no known Threat world in reach of a base"));
			return;
		}
		long now = Global.getSector().getClock().getTimestamp();
		if (g.musterSince <= 0L || !c.system.getId().equals(g.targetSystemId)) g.musterSince = now;
		// the muster moved: the base it left stages nothing for it (the staging is keyed by base, and one left
		// behind held its stock back from the new one until the next launch)
		if (g.baseId != null && !g.baseId.equals(c.base.getId())) ThreatConvoys.clearPlayStaging("grand:" + fid);
		g.baseId = c.base.getId();
		g.targetSystemId = c.system.getId();
		String head = "Navy " + fid + ": musters at " + c.base.getName() + " for " + c.system.getName() + " (" + (int) size + " FP, "
				+ (int) c.ly + " ly" + (c == prize ? ", priority " + ThreatNetwork.levelName(ThreatNetwork.level(c.system)) : "") + ") - ";
		float free = ThreatHulls.enabled() ? Math.max(0f, ThreatHulls.freeFP(fid) - outFP) : size;
		if (save) {
			musterSaving(g, faction, c, sizes, fp, points, cruise, size, free, active, head, random);
			return;
		}
		if (free < size) {
			g.why = "hulls " + (int) free + " of " + (int) size + " FP";
			// with an expedition out the yards are not asked for more: the hulls come home
			if (active == 0) ThreatFactionStock.noteHullShort(fid, size - free);
			ThreatIncConfig.logQuiet("grand:" + fid, head + g.why);
			return;
		}
		float waited = Global.getSector().getClock().getElapsedDaysSince(g.musterSince);
		String[] why = new String[] { "" };
		String type = choose(c.plan, waited, why);
		if (type == null || !c.provisioned()) {
			g.why = c.haveFuel < c.passage ? "fuel " + Misc.getWithDGS(Math.round(c.haveFuel)) + " of " + Misc.getWithDGS(Math.round(c.passage))
					: c.haveSupplies < c.suppliesWant ? "supplies " + Misc.getWithDGS(Math.round(c.haveSupplies)) + " of "
					+ Misc.getWithDGS(Math.round(c.suppliesWant)) : why[0];
			if (c.haveFuel < c.passage) ThreatFactionStock.noteShort(fid, Commodities.FUEL, c.passage - c.haveFuel);
			if (c.haveSupplies < c.suppliesWant) ThreatFactionStock.noteShort(fid, Commodities.SUPPLIES, c.suppliesWant - c.haveSupplies);
			// the convoys fill the base for the mission it waits for
			ThreatConvoys.stageForPlay(c.base, "grand:" + fid, fid, c.system, new float[] { Math.max(c.marines, c.plan.marinesNeed),
					c.arms, c.passage + c.plan.bombingNeed, c.suppliesWant });
			ThreatIncConfig.logQuiet("grand:" + fid, head + g.why + " (" + (int) waited + " d)");
			return;
		}
		launchDoctrine(g, faction, c, type, sizes, fp, cruise, random);
	}

	/**
	 * SAVE, THEN SEND (the user, 2026-12-15: "i would rather colonies dont constantly send to staging. they just send
	 * when they have enough for the expedition ... once they have enough they can send everything and be defenceless
	 * that part is fine. we would also need something that holds all other activities when they are saving and close
	 * the expedition requirement ... no relief fleets or anything else that consumes resources"; knob
	 * navySavesThenSends). The candidate is read on what its muster base and every colony whose stock reaches it hold
	 * TOGETHER (candidate's pooled figures). Short of a mission nothing moves and no base stages. Funded, the colonies
	 * ship that mission's stock to the base and no more (ThreatConvoys.stageForNavy: each gives all it holds above its
	 * garrison floor, its fuel to nothing), and the navy launches when the base itself holds it and the hulls are
	 * free. While a mission is funded, or the stock stands within navyHoldShare of one, the faction spends on nothing
	 * else ({@link #holding}) - navyHoldDays at most, and never with an own world under a Threat army.
	 */
	protected static void musterSaving(GrandFleet g, FactionAPI faction, Candidate c, List<Integer> sizes, float fp, int points,
			float cruise, float size, float free, int active, String head, Random random) {
		String fid = faction.getId();
		String play = "grand:" + fid;
		float waited = Global.getSector().getClock().getElapsedDaysSince(g.musterSince);
		String[] why = new String[] { "" };
		String type = choose(c.plan, waited, why);
		boolean funded = type != null && c.provisioned();
		float close = funded ? 1f : closeness(c);
		// never with an own world under a Threat army: its relief is provisioned from the colonies' spendable stock and
		// bombards the landing on their fuel (ThreatGroundFronts.reliefBombarding). The worlds are read directly -
		// homeUnderAttack() is the 2026-10-20 knob, off, and read false through all of hw368c: the hold stood over 35 of
		// its 40 landings and relief destroyed 11 of them where hw367c's destroyed 20 of 50
		boolean invaded = !ThreatGroundFronts.invadedWorlds(fid).isEmpty();
		boolean hold = close >= Math.max(0f, ThreatIncConfig.navyHoldShare()) && !invaded;
		if (!hold) g.holdSince = 0L;
		else if (g.holdSince <= 0L) g.holdSince = Global.getSector().getClock().getTimestamp();
		float cap = ThreatIncConfig.navyHoldDays();
		float held = hold ? Global.getSector().getClock().getElapsedDaysSince(g.holdSince) : 0f;
		boolean lapsed = hold && cap > 0f && held > cap;
		if (lapsed) hold = false;
		ThreatIncConfig.logOnChange("navyhold:" + fid, hold ? "on" : "off", "Navy " + fid + ": " + (hold
				? "its faction spends on nothing else - " + (funded ? "a " + ThreatSuppression.noun(type) + " is funded"
						: (int) (close * 100f) + "% of a mission saved")
				: "its faction spends freely" + (lapsed ? " (held " + (int) held + " d, the limit)" : invaded ? " (an own world is invaded)" : "")));
		g.hold = hold;
		g.holdDay = ThreatPosture.today();
		// THE HOME GUARD (the user, 2026-12-15, "yes build"): navyHomeGuardShare of the whole navy stays home for relief -
		// a navy launches only on the hulls beyond it. hw369c's reliefs fired with 780 FP where hw367c's fired with 1,176
		float guard = ThreatHulls.enabled() ? Math.max(0f, ThreatIncConfig.navyHomeGuardShare()) * navy(fid) : 0f;
		if (free < size + guard && active == 0) ThreatFactionStock.noteHullShort(fid, size + guard - free);
		if (!funded) {
			// saving: nothing moves
			g.sending = false;
			ThreatConvoys.clearPlayStaging(play);
			g.why = "saving - " + (c.haveFuel < c.passage ? "fuel " + Misc.getWithDGS(Math.round(c.haveFuel)) + " of "
					+ Misc.getWithDGS(Math.round(c.passage)) : c.haveSupplies < c.suppliesWant ? "supplies "
					+ Misc.getWithDGS(Math.round(c.haveSupplies)) + " of " + Misc.getWithDGS(Math.round(c.suppliesWant)) : why[0]);
			if (c.haveFuel < c.passage) ThreatFactionStock.noteShort(fid, Commodities.FUEL, c.passage - c.haveFuel);
			if (c.haveSupplies < c.suppliesWant) ThreatFactionStock.noteShort(fid, Commodities.SUPPLIES, c.suppliesWant - c.haveSupplies);
			ThreatIncConfig.logQuiet(play, head + g.why + " (" + (int) waited + " d)");
			return;
		}
		// funded: the launch is read on what the base alone holds
		Candidate at = candidate(faction, c.base, c.system, c.targets, sizes, fp, points, cruise, false);
		String atType = choose(at.plan, waited, new String[] { "" });
		boolean ready = atType != null && at.provisioned() && rank(atType) >= rank(type);
		if (!ready) {
			g.sending = true;
			float[] need = missionNeed(c, type, fp);
			ThreatConvoys.stageForNavy(c.base, play, fid, c.system, need);
			g.why = "sending for a " + ThreatSuppression.noun(type) + " - at the base marines " + Misc.getWithDGS(Math.round(at.marines))
					+ " of " + Misc.getWithDGS(Math.round(need[0])) + ", fuel " + Misc.getWithDGS(Math.round(at.haveFuel)) + " of "
					+ Misc.getWithDGS(Math.round(need[2])) + ", supplies " + Misc.getWithDGS(Math.round(at.haveSupplies)) + " of "
					+ Misc.getWithDGS(Math.round(need[3]));
			ThreatIncConfig.logQuiet(play, head + g.why + " (" + (int) waited + " d)");
			return;
		}
		// DEFENCE FIRST, FOR THE WORLDS THAT MATTER (the user, 2026-12-15: "only when its an important colony under attack.
		// like one with heavy industry/orbital works etc. or the staging world (primary colony etc). we dont want to nerf
		// offence because a tiny world is sieged"): nothing new launches while a Threat army stands on one (vitalInvaded);
		// the navy keeps saving and sending, and the expeditions already out go on
		MarketAPI vital = ThreatIncConfig.navyDefendsHome() ? vitalInvaded(fid, c.base) : null;
		if (vital != null) {
			g.why = "holds for " + vital.getName() + " - a Threat army is on it";
			ThreatIncConfig.logQuiet(play, head + g.why);
			return;
		}
		if (free < size + guard) {
			g.why = "hulls " + (int) free + " of " + (int) (size + guard) + " FP" + (guard > 0f ? " (" + (int) guard + " stay home)" : "");
			ThreatIncConfig.logQuiet(play, head + g.why);
			return;
		}
		g.sending = false;
		g.hold = false;
		g.holdSince = 0L;
		launchDoctrine(g, faction, at, atType, sizes, fp, cruise, random);
	}

	/**
	 * The faction's important world with a Threat army on it, or null: one with a shipyard (ThreatFactionStock.isYard -
	 * Heavy Industry, Orbital Works), the navy's muster base, or the faction's largest colony. A small world's
	 * invasion is its relief's business alone.
	 */
	protected static MarketAPI vitalInvaded(String fid, MarketAPI base) {
		List<MarketAPI> invaded = ThreatGroundFronts.invadedWorlds(fid);
		if (invaded.isEmpty()) return null;
		MarketAPI capital = null;
		for (MarketAPI m : ThreatReserves.marketsOf(fid)) {
			if (capital == null || m.getSize() > capital.getSize()) capital = m;
		}
		for (MarketAPI m : invaded) {
			if (m == base || m == capital) return m;
			for (com.fs.starfarer.api.campaign.econ.Industry ind : m.getIndustries()) {
				if (ThreatFactionStock.isYard(ind.getId())) return m;
			}
		}
		return null;
	}

	/** How near the pooled stock stands to a mission, 0-1: the least of its marines, the passage's fuel and the cruise's supplies as shares of what a siege, a raid or a bombing takes - the nearest of the three. */
	protected static float closeness(Candidate c) {
		ThreatSuppression.Plan p = c.plan;
		float supplies = c.suppliesWant > 0f ? c.haveSupplies / c.suppliesWant : 1f;
		float prov = Math.min(supplies, c.passage > 0f ? c.haveFuel / c.passage : 1f);
		float best = 0f;
		if (p.landing != null && p.marinesNeed > 0f) best = Math.max(best, Math.min(prov, p.marines / p.marinesNeed));
		if (p.raidMarines > 0f) best = Math.max(best, Math.min(prov, p.marines / p.raidMarines));
		if (p.bombingNeed > 0f) best = Math.max(best, Math.min(supplies, c.haveFuel / (c.passage + p.bombingNeed)));
		return Math.min(1f, best);
	}

	/** Siege over raid over bombing. */
	protected static int rank(String type) {
		return ThreatSuppression.SIEGE.equals(type) ? 3 : ThreatSuppression.RAID.equals(type) ? 2 : 1;
	}

	/** What the mission loads, ThreatReserves.COMMODITIES order: a siege's marines (the landing's and its parties'), a raid's parties x splitMarineReserve; the passage, the sat bombs the plan counts (a bombing: every world's) and navyLoadBombardDays over the landing world; the cruise's supplies. No armaments are shipped - the base's own go aboard. */
	protected static float[] missionNeed(Candidate c, String type, float fp) {
		boolean siege = ThreatSuppression.SIEGE.equals(type), raid = ThreatSuppression.RAID.equals(type);
		float marines = siege ? c.plan.marinesNeed : raid ? Math.max(ThreatIncConfig.frontMinMarines(),
				(float) Math.ceil(c.plan.raidMarines * Math.max(1f, ThreatIncConfig.splitMarineReserve()))) : 0f;
		float bombs = ThreatSuppression.BOMBING.equals(type) ? Math.max(c.plan.bombingNeed, c.plan.bombFuel) : c.plan.bombFuel;
		float slices = c.plan.landing != null ? ThreatGroundFronts.bombardFuelPerDay(c.plan.landing.market, fp)
				* Math.max(0f, ThreatIncConfig.navyLoadBombardDays()) : 0f;
		return new float[] { marines, 0f, c.passage + bombs + slices, c.suppliesWant };
	}

	/** Whether the faction's navy holds its faction's other spending now (musterSaving, judged daily): task forces, hunts, scouts, garrisons, outposts, depot and aid convoys wait. */
	public static boolean holding(String factionId) {
		if (factionId == null || !ThreatIncConfig.navySavesThenSends()) return false;
		GrandFleet g = all().get(factionId);
		return g != null && g.hold && ThreatPosture.today() - g.holdDay <= 3f;
	}

	/**
	 * WHAT THE MISSION NEEDS, NOT ALL THE BASE HOLDS (the user, 2026-12-15, "Yes 1 and 2"): the fuel an NPC navy's
	 * expedition loads - the passage, the sat bombs its plan counts (a bombing: one on every world), and
	 * navyLoadBombardDays of tactical bombardment over the landing world - never more than the base holds, never
	 * less than the passage. The rest stays for the next muster: with several expeditions at once the first took
	 * every unit (hw357a: 21,011 loaded a launch against a passage of 8,594, 1.12M of 4.39M brought home months
	 * later) and the next read "fuel 3,624 of 8,201". Knob under 0: all the base holds, as before.
	 */
	protected static float fuelLoad(Candidate c, String type, float fp) {
		float days = ThreatIncConfig.navyLoadBombardDays();
		if (days < 0f) return Math.max(c.passage, c.haveFuel);
		float bombs = ThreatSuppression.BOMBING.equals(type) ? Math.max(c.plan.bombingNeed, c.plan.bombFuel) : c.plan.bombFuel;
		float slices = c.plan.landing != null ? ThreatGroundFronts.bombardFuelPerDay(c.plan.landing.market, fp) * days : 0f;
		return Math.max(c.passage, Math.min(c.haveFuel, c.passage + bombs + slices));
	}

	/** The expedition launches: a siege with every marine and armament pooled, a raid with its parties x splitMarineReserve, a bombing with none; the fuel its mission needs (fuelLoad), the cruise's hold. */
	protected static void launchDoctrine(GrandFleet g, FactionAPI faction, Candidate c, String type, List<Integer> sizes,
			float fp, float cruise, Random random) {
		String fid = faction.getId();
		MarketAPI base = c.base;
		GenericRaidParams params = params(faction, base, c.system, c.targets, sizes, cruise, random);
		params.noun = ThreatSuppression.noun(type);
		params.forcesNoun = faction.getDisplayName() + " " + ThreatSuppression.noun(type);
		params.raidParams.raidApproachText = "moving to attack";
		params.raidParams.raidActionText = "attacking";
		List<MarketAPI> donors = IncursionManager.siegeDonors(base, faction, c.system);
		List<MarketAPI> pool = ThreatIncConfig.siegePoolProvisions() ? donors : new ArrayList<MarketAPI>();
		List<MarketAPI> marinePool = ThreatIncConfig.siegePoolMarines() ? donors : new ArrayList<MarketAPI>();
		boolean siege = ThreatSuppression.SIEGE.equals(type), raid = ThreatSuppression.RAID.equals(type);
		float wantMarines = siege ? c.marines : raid ? Math.min(c.marines,
				(float) Math.ceil(c.plan.raidMarines * Math.max(1f, ThreatIncConfig.splitMarineReserve()))) : 0f;
		float marines = wantMarines > 0f ? IncursionManager.siegeDraw(base, marinePool, Commodities.MARINES, wantMarines, "marines") : 0f;
		float arms = siege && c.arms > 0f ? IncursionManager.siegeDraw(base, marinePool, Commodities.HAND_WEAPONS, c.arms, "armaments") : 0f;
		float fuel = IncursionManager.siegeDraw(base, pool, Commodities.FUEL, fuelLoad(c, type, fp), "fuel");
		float supplies = IncursionManager.siegeDraw(base, pool, Commodities.SUPPLIES, c.suppliesWant, "supplies");
		ThreatConvoys.clearPlayStaging("grand:" + fid);
		ThreatConvoys.clearCommitment(base);
		ThreatPurgeFGI purge = new ThreatPurgeFGI(params, false);
		purge.setCargoAllotment(Math.round(marines), arms);
		float paidPassage = Math.min(fuel, c.passage);
		float perPoint = ThreatIncConfig.expeditionSuppliesPerPoint();
		int points = 0;
		for (Integer s : sizes) points += s;
		float deposit = Math.min(supplies, points * perPoint);
		purge.setProvisions(paidPassage, deposit);
		purge.setHold(supplies - deposit);
		purge.setOrdnance(fuel - paidPassage, 0f);
		if (perPoint > 0f && deposit > 0f) {
			purge.setLedger(base.getId(), deposit / perPoint * IncursionManager.FP_PER_RESPONSE_DIFFICULTY);
		}
		purge.setNavy();
		purge.setMission(type);
		Global.getSector().getIntelManager().addIntel(purge, true);
		IncursionManager.getPurgeList().add(purge);
		g.purge = purge;
		live(g);
		g.leg = 1;
		g.destroyed = 0;
		g.sailed = Global.getSector().getClock().getTimestamp();
		g.musterSince = 0L;
		g.why = "";
		ThreatNotice.titled(ThreatSuppression.title(type)).icon(faction).fleetOp(faction)
				.line("%s launches %s FP from %s for %s.", ThreatNotice.faction(faction),
						ThreatNotice.hl(Misc.getWithDGS(Math.round(fp))), ThreatNotice.market(base),
						ThreatNotice.hl(c.system.getNameWithLowercaseType()))
				.line("%s marines, %s fuel, %s supplies aboard.", ThreatNotice.hl(Misc.getWithDGS(Math.round(marines))),
						ThreatNotice.hl(Misc.getWithDGS(Math.round(fuel))), ThreatNotice.hl(Misc.getWithDGS(Math.round(supplies))))
				.send();
		ThreatIncConfig.log("Navy " + fid + " launches a " + ThreatSuppression.noun(type) + " from " + base.getName() + " for "
				+ c.system.getName() + ": " + (int) fp + " FP in " + sizes.size() + " fleets, " + (int) marines + " marines, " + (int) arms
				+ " armaments, " + (int) fuel + " fuel (passage " + (int) paidPassage + "), " + (int) supplies + " supplies; "
				+ ThreatSuppression.text(c.plan));
	}

	/** The first leg sails: every marine, armament and fuel unit pooled above the reserve (the passage first), the cruise's hold. */
	protected static void launch(GrandFleet g, FactionAPI faction, MarketAPI base, StarSystemAPI target,
			List<MarketAPI> targets, List<Integer> sizes, float fp, float passage, float ordnance, float suppliesWant,
			float cruise, Random random) {
		String fid = faction.getId();
		GenericRaidParams params = params(faction, base, target, targets, sizes, cruise, random);
		List<MarketAPI> donors = IncursionManager.siegeDonors(base, faction, target);
		List<MarketAPI> pool = ThreatIncConfig.siegePoolProvisions() ? donors : new ArrayList<MarketAPI>();
		List<MarketAPI> marinePool = ThreatIncConfig.siegePoolMarines() ? donors : new ArrayList<MarketAPI>();
		float marines = IncursionManager.siegeDraw(base, marinePool, Commodities.MARINES,
				IncursionManager.siegePooled(base, marinePool, Commodities.MARINES), "marines");
		float arms = IncursionManager.siegeDraw(base, marinePool, Commodities.HAND_WEAPONS,
				IncursionManager.siegePooled(base, marinePool, Commodities.HAND_WEAPONS), "armaments");
		float fuel = IncursionManager.siegeDraw(base, pool, Commodities.FUEL,
				Math.max(passage, IncursionManager.siegePooled(base, pool, Commodities.FUEL)), "fuel");
		float supplies = IncursionManager.siegeDraw(base, pool, Commodities.SUPPLIES, suppliesWant, "supplies");
		ThreatConvoys.clearPlayStaging("grand:" + fid);
		ThreatConvoys.clearCommitment(base);
		ThreatPurgeFGI purge = new ThreatPurgeFGI(params, false);
		purge.setCargoAllotment(Math.round(marines), arms);
		float paidPassage = Math.min(fuel, passage);
		float perPoint = ThreatIncConfig.expeditionSuppliesPerPoint();
		int points = 0;
		for (Integer s : sizes) points += s;
		float deposit = Math.min(supplies, points * perPoint);
		purge.setProvisions(paidPassage, deposit);
		purge.setHold(supplies - deposit);
		purge.setOrdnance(fuel - paidPassage, 0f);
		if (perPoint > 0f && deposit > 0f) {
			purge.setLedger(base.getId(), deposit / perPoint * IncursionManager.FP_PER_RESPONSE_DIFFICULTY);
		}
		purge.setGrandFleet(1);
		Global.getSector().getIntelManager().addIntel(purge, true);
		IncursionManager.getPurgeList().add(purge);
		g.purge = purge;
		g.leg = 1;
		g.destroyed = 0;
		g.sailed = Global.getSector().getClock().getTimestamp();
		g.dailySupplies = Math.max(0f, supplies - deposit) / cruise;
		g.dailyFuel = ThreatGroundFronts.hiveRazePerDay(fp) * ThreatGroundFronts.fuelPerStratum();
		g.why = "";
		ThreatNotice.titled("Grand Fleet Sails").icon(faction).fleetOp(faction)
				.line("%s grand fleet of %s FP sails from %s for %s.", ThreatNotice.faction(faction),
						ThreatNotice.hl(Misc.getWithDGS(Math.round(fp))), ThreatNotice.market(base),
						ThreatNotice.hl(target.getNameWithLowercaseType()))
				.line("%s marines, %s fuel, %s supplies aboard.", ThreatNotice.hl(Misc.getWithDGS(Math.round(marines))),
						ThreatNotice.hl(Misc.getWithDGS(Math.round(fuel))), ThreatNotice.hl(Misc.getWithDGS(Math.round(supplies))))
				.send();
		ThreatIncConfig.log("Grand fleet " + fid + " sails from " + base.getName() + " for " + target.getName() + ": "
				+ (int) fp + " FP in " + sizes.size() + " fleets, " + (int) marines + " marines, " + (int) arms
				+ " armaments, " + (int) fuel + " fuel (passage " + (int) paidPassage + ", " + (int) (fuel - paidPassage) + " to raze with; the targets take " + (int) ordnance + "), " + (int) supplies
				+ " supplies (hold " + (int) (supplies - deposit) + "); " + targets.size() + " worlds");
	}

	/** The leg's expedition params: a purge of every hive in the system, holding its orbit the whole cruise. */
	protected static GenericRaidParams params(FactionAPI faction, MarketAPI base, StarSystemAPI system,
			List<MarketAPI> targets, List<Integer> sizes, float cruise, Random random) {
		GenericRaidParams params = new GenericRaidParams(new Random(random.nextLong()), true);
		params.factionId = faction.getId();
		params.source = base;
		params.prepDays = 3f + 4f * random.nextFloat();
		params.payloadDays = cruise;
		params.raidParams.maxDurationIfSpawnedFleetsConcurrent = cruise;
		params.raidParams.maxDurationIfSpawnedFleetsPerSequentialStage = cruise;
		params.raidParams.where = system;
		params.raidParams.type = FGRaidType.SEQUENTIAL;
		params.raidParams.tryToCaptureObjectives = false;
		params.raidParams.allowedTargets.addAll(targets);
		params.raidParams.allowNonHostileTargets = true;
		params.raidParams.raidApproachText = "sailing to destroy";
		params.raidParams.raidActionText = "destroying";
		params.noun = "grand fleet";
		params.forcesNoun = faction.getDisplayName() + " grand fleet";
		params.style = FleetStyle.STANDARD;
		params.repImpact = ComplicationRepImpact.NONE;
		params.makeFleetsHostile = false;
		params.fleetSizes.addAll(sizes);
		params.raidParams.raidsPerColony = IncursionManager.expeditionPasses(sizes.size());
		return params;
	}

	/**
	 * A leg is done with its system - its raid finished, or ({@code forced}) it can do nothing more there.
	 * With the fuel and supplies for the passage to the next nearest known Threat world, the passage home
	 * from there and the reserve, it hops; otherwise it turns home (forced: at once).
	 */
	public static void legDone(ThreatPurgeFGI purge, boolean forced) {
		if (purge == null || !purge.isGrandFleet() || purge.hopped()) return;
		FactionAPI faction = purge.getFaction();
		if (faction == null) return;
		String fid = faction.getId();
		GrandFleet g = of(fid);
		StarSystemAPI here = purge.getParams() != null && purge.getParams().raidParams != null
				? purge.getParams().raidParams.where : null;
		MarketAPI base = purge.getParams() != null ? purge.getParams().source : null;
		float fp = purge.fightingFP();
		// the worlds this leg destroyed
		if (purge.getParams() != null && purge.getParams().raidParams != null) {
			for (MarketAPI t : purge.getParams().raidParams.allowedTargets) {
				// only the worlds this leg razed (gf4: a leg arriving to a system another faction had emptied took the credit)
				if (t != null && (!t.isInEconomy() || !ThreatGroundFronts.isHiveTarget(t)) && purge.razed(t.getId())) g.destroyed++;
			}
		}
		if (here == null || base == null || base.getStarSystem() == null || fp <= 0f) {
			ThreatIncConfig.log("Grand fleet " + fid + " leg " + g.leg + " done" + (here != null ? " at " + here.getName() : "")
					+ ": nothing left to fight with (" + (int) fp + " FP), " + g.destroyed + " worlds destroyed");
			if (forced) home(purge, g, "nothing left to fight with");
			return;
		}
		String observer = ThreatIntel.observerOf(faction);
		Map<StarSystemAPI, List<MarketAPI>> hives = knownHives(observer);
		int points = 0;
		for (Integer s : sizesFor(fp)) points += s;
		float rate = ThreatIncConfig.expeditionFuelPerPointLY();
		float fuelLeft = purge.ordnanceLeft();
		float suppliesLeft = purge.hold();
		float reserveDays = Math.max(0f, ThreatIncConfig.grandFleetReserveDays());
		StarSystemAPI next = null;
		float best = Float.MAX_VALUE;
		String refused = null;
		// the nearest known Threat world it outweighs that the fuel and supplies aboard reach (no banked chain since
		// 2026-10-27: the fuel aboard is whatever the base held, the hop is decided from it)
		for (StarSystemAPI s : hives.keySet()) {
			if (s == here) continue;
			float d = ly(here, s);
			if (d >= best) continue;
			if (onCooldown(g, s)) continue;
			float swarms = swarmsSeen(observer, s);
			if (swarms > fp) {
				refused = Misc.getWithDGS(Math.round(swarms)) + " FP of swarms seen at " + s.getName() + " against " + (int) fp;
				continue;
			}
			float[] need = hopNeed(g, here, s, base, points, rate, hives.get(s), reserveDays);
			if (fuelLeft < need[0]) {
				refused = "fuel " + (int) fuelLeft + " of " + (int) need[0] + " for " + s.getName();
				continue;
			}
			if (suppliesLeft < need[1]) {
				refused = "supplies " + (int) suppliesLeft + " of " + (int) need[1] + " for " + s.getName();
				continue;
			}
			best = d;
			next = s;
		}
		if (next == null) {
			ThreatIncConfig.log("Grand fleet " + fid + " leg " + g.leg + " done at " + here.getName() + ": turns home"
					+ (refused != null ? " - " + refused : " - no other known Threat world"));
			if (forced) home(purge, g, refused != null ? refused : "no other known Threat world");
			return;
		}
		// the passage priced from the systems, not the nearest-search's best: a banked hop leaves best unset (gf4: passage 2147483647, 0 fuel aboard)
		hop(purge, g, faction, base, here, next, hives.get(next), fp, points * ly(here, next) * rate);
	}

	/** What a hop from {@code here} to {@code s} needs aboard: {fuel for the passage there - the razing is whatever is left (2026-10-27); supplies for those days, the passage home and the reserve}. */
	protected static float[] hopNeed(GrandFleet g, StarSystemAPI here, StarSystemAPI s, MarketAPI base, int points,
			float rate, List<MarketAPI> targets, float reserveDays) {
		float d = ly(here, s);
		float home = ly(s, base.getStarSystem());
		float fuel = points * d * rate;
		float supplies = (ThreatReach.days(d) + ThreatReach.days(home) + reserveDays) * g.dailySupplies;
		return new float[] { fuel, supplies };
	}

	/** The next leg: a new expedition from the system just fought in, everything aboard handed over. */
	protected static void hop(ThreatPurgeFGI old, GrandFleet g, FactionAPI faction, MarketAPI base, StarSystemAPI here,
			StarSystemAPI next, List<MarketAPI> targets, float fp, float passage) {
		String fid = faction.getId();
		Random random = new Random(Global.getSector().getClock().getTimestamp() ^ fid.hashCode());
		List<Integer> sizes = sizesFor(fp);
		float cruise = Math.max(1f, ThreatIncConfig.grandFleetCruiseDays());
		GenericRaidParams params = params(faction, base, next, targets, sizes, cruise, random);
		ThreatPurgeFGI.hopFrom = here.getCenter();
		ThreatPurgeFGI nu;
		try {
			nu = new ThreatPurgeFGI(params, false);
		} finally {
			ThreatPurgeFGI.hopFrom = null;
		}
		nu.setCargoAllotment(Math.round(old.getMarinesAllotted()), old.getArmamentsAllotted());
		nu.setProvisions(0f, 0f);
		nu.setHold(old.hold());
		nu.setOrdnance(Math.max(0f, old.ordnanceLeft() - passage), 0f);
		nu.setGrandFleet(g.leg + 1);
		nu.adoptFleetsFrom(old);
		old.markHopped();
		// the old leg is ended without vanilla's abort: its route would stand in the manager until it expired
		if (old.getRoute() != null) {
			com.fs.starfarer.api.impl.campaign.fleets.RouteManager.getInstance().removeRoute(old.getRoute());
		}
		Global.getSector().getIntelManager().addIntel(nu, true);
		IncursionManager.getPurgeList().add(nu);
		g.purge = nu;
		g.leg++;
		g.targetSystemId = next.getId();
		old.endImmediately();
		ThreatIncConfig.log("Grand fleet " + fid + " leg " + g.leg + ": " + (int) fp + " FP sails on from " + here.getName()
				+ " to " + next.getName() + " (" + (int) ly(here, next) + " ly, passage " + (int) passage + " fuel); "
				+ (int) nu.getMarinesAllotted() + " marines, " + (int) nu.ordnanceLeft() + " fuel, " + (int) nu.hold()
				+ " supplies aboard; " + g.destroyed + " worlds destroyed so far");
	}

	/** The leg turns home at once (ThreatPurgeFGI.callOffShort's shape), saying why. */
	protected static void home(ThreatPurgeFGI purge, GrandFleet g, String why) {
		FactionAPI faction = purge.getFaction();
		if (faction == null || purge.isEnding() || purge.isEnded() || purge.isAborted()) return;
		purge.setFailedButNotDefeated(true);
		purge.abort();
		ThreatIncConfig.log("Grand fleet " + faction.getId() + " leg " + g.leg + " turns home: " + why);
	}

	/** The grand fleet is home or gone (ThreatPurgeFGI.notifyEnding, not a hop). */
	public static void ended(ThreatPurgeFGI purge, float keep) {
		if (purge == null || !(purge.isGrandFleet() || purge.isNavy())) return;
		FactionAPI faction = purge.getFaction();
		if (faction == null) return;
		GrandFleet g = of(faction.getId());
		if (g.outs != null) g.outs.remove(purge);
		if (g.purge == purge) g.purge = null;
		if (purge.isNavy()) {
			// its fleets may still hold an orbit or be going on (ThreatOnward): the expedition's own sitrep says how it went
			ThreatIncConfig.log("Navy " + faction.getId() + ": its " + ThreatSuppression.noun(purge.mission()) + " is over, "
					+ Math.round(Math.max(0f, Math.min(1f, keep)) * 100f) + "% of its strength with it");
			return;
		}
		MarketAPI base = purge.getParams() != null ? purge.getParams().source : null;
		// destroyed outright, or vanilla's abort line crossed (its route damage; the notice is the only word of it)
		boolean lost = keep < purge.getGroupAbortsMissionFPFraction();
		int strength = Math.round(Math.max(0f, Math.min(1f, keep)) * 100f);
		ThreatNotice n = ThreatNotice.titled(lost ? "Grand Fleet Lost" : "Grand Fleet Returns").icon(faction).fleetOp(faction);
		if (lost) {
			n.line("%s grand fleet was destroyed after %s legs.", ThreatNotice.faction(faction), ThreatNotice.hl(g.leg));
		} else {
			n.line("%s grand fleet returns to %s after %s legs.", ThreatNotice.faction(faction),
					base != null ? ThreatNotice.market(base) : ThreatNotice.hl("home"), ThreatNotice.hl(g.leg));
		}
		n.line("%s Threat worlds destroyed, %s of its strength left.", ThreatNotice.hl(g.destroyed),
				ThreatNotice.hl(strength + "%")).send();
		ThreatIncConfig.log("Grand fleet " + faction.getId() + (lost ? " lost" : " home") + " after " + g.leg + " legs, "
				+ g.destroyed + " worlds destroyed, strength " + strength + "%");
	}

	/** The faction tab's one line: {text, highlights...}, or null with nothing to say. */
	public static String[] boardLine(String factionId) {
		if (factionId == null) return null;
		GrandFleet g = all().get(factionId);
		if (g == null) return null;
		if (ThreatIncConfig.npcNavyDoctrine()) {
			List<ThreatPurgeFGI> outs = new ArrayList<ThreatPurgeFGI>();
			for (ThreatPurgeFGI p : live(g)) {
				if (!p.isEnding() && !p.isAborted()) outs.add(p);
			}
			if (outs.size() > 1) {
				float fp = 0f, marines = 0f;
				for (ThreatPurgeFGI p : outs) {
					fp += Math.max(0f, p.fightingFP());
					marines += p.getMarinesAllotted();
				}
				return new String[] { "Expeditions: %s out, %s FP, %s marines aboard", String.valueOf(outs.size()),
						Misc.getWithDGS(Math.round(fp)), Misc.getWithDGS(Math.round(marines)) };
			}
			if (outs.size() == 1) g.purge = outs.get(0);
		}
		if (out(g)) {
			StarSystemAPI s = g.purge.getParams() != null && g.purge.getParams().raidParams != null
					? g.purge.getParams().raidParams.where : null;
			String fp = Misc.getWithDGS(Math.round(g.purge.fightingFP()));
			String where = s != null ? s.getNameWithLowercaseType() : "at sea";
			if (g.purge.isNavy()) {
				return new String[] { ThreatSuppression.title(g.purge.mission()) + ": %s FP at the " + where + ", %s marines aboard",
						fp, Misc.getWithDGS(Math.round(g.purge.getMarinesAllotted())) };
			}
			return new String[] { "Grand fleet: %s FP at the " + where + ", leg %s, %s worlds destroyed, %s marines aboard",
					fp, String.valueOf(g.leg), String.valueOf(g.destroyed), Misc.getWithDGS(Math.round(g.purge.getMarinesAllotted())) };
		}
		MarketAPI base = g.baseId != null ? Global.getSector().getEconomy().getMarket(g.baseId) : null;
		String free = Misc.getWithDGS(Math.round(ThreatHulls.freeFP(factionId)));
		String size = Misc.getWithDGS(Math.round(g.sizeFP));
		String label = ThreatIncConfig.npcNavyDoctrine() ? "Expedition" : "Grand fleet";
		if (base == null) {
			return new String[] { label + ": %s of %s FP mustered - " + g.why, free, size };
		}
		return new String[] { label + ": %s of %s FP mustered at " + base.getName() + " - " + g.why, free, size };
	}
}
