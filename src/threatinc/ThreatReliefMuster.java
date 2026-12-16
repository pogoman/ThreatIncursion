package threatinc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.BattleAPI.BattleSide;
import com.fs.starfarer.api.campaign.CampaignClockAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.util.Misc;

/**
 * THE RELIEF OVER A WORLD FIGHTS AS ONE (the user, 2026-12-15: "all of them together probably could
 * fight the threat, but they all run as individual fleets. they dont seem to consider their strength
 * together"). Vanilla's fleet AI weighs a hostile fleet against its own ships and the fleets of
 * factions at Friendly or better (TacticalModule.hasEnoughStuffAround, CampaignFleet.isFriendlyTo); a
 * coalition relief is several factions that are only not hostile (ThreatCoalition.coalition), so each
 * of its fleets weighed the swarm alone and ran. The engine does let fleets that are merely not
 * hostile share a battle, and once they do the fight is decided on the whole side
 * (BattleAutoresolverPluginImpl asks the combined fleets).
 *
 * <p>So the decision is made here, on the sum. Relief fleets keep their hold-station blinders
 * (ThreatGroundFronts.tickRelief) and decide nothing alone. Every {@link #INTERVAL_DAYS}, per invaded
 * world with a relief on station: a battle a Threat fleet over the world is already in takes every
 * fleet of ours on station; with none, the fleets of ours on station are summed against the Threat
 * fleets on station, and when ours reach reliefOrbitMargin x theirs - the figure the relief was sized
 * to (ThreatFleetOrders.reliefNeed) - the largest of each side are put in a battle and the rest of
 * both sides join it. Short of that they hold together. A battle the player is in is left alone.
 * Knob reliefFightsTogether.
 */
public class ThreatReliefMuster {

	/** How often the reliefs are weighed (days): a battle between AI fleets can be over inside a colony poll. */
	public static final float INTERVAL_DAYS = 0.1f;
	/** Days before a second battle is started over the same world: a side that broke off is not marched straight back in. */
	public static final float REST_DAYS = 1f;
	/** Memory key (market): a battle was started here within {@link #REST_DAYS}. */
	protected static final String STARTED_KEY = "$threatinc_reliefMustered";

	/** When the reliefs were last weighed; not saved. */
	protected static long last = 0L;

	public static void advance() {
		if (!ThreatIncData.isStarted() || !ThreatIncConfig.reliefFightsTogether()) return;
		CampaignClockAPI clock = Global.getSector().getClock();
		if (last != 0L) {
			float since = clock.getElapsedDaysSince(last);
			if (since >= 0f && since < INTERVAL_DAYS) return;
		}
		last = clock.getTimestamp();
		Map<String, List<CampaignFleetAPI>> byWorld = new LinkedHashMap<String, List<CampaignFleetAPI>>();
		for (ThreatFleetOrders.Order o : ThreatFleetOrders.all()) {
			if (!o.relief || !o.indefinite() || o.targetId == null) continue;
			if (o.fleet == null || !o.fleet.isAlive() || o.fleet.isExpired()) continue;
			List<CampaignFleetAPI> at = byWorld.get(o.targetId);
			if (at == null) {
				at = new ArrayList<CampaignFleetAPI>();
				byWorld.put(o.targetId, at);
			}
			at.add(o.fleet);
		}
		for (Map.Entry<String, List<CampaignFleetAPI>> e : byWorld.entrySet()) {
			MarketAPI market = Global.getSector().getEconomy().getMarket(e.getKey());
			if (market == null || market.getPrimaryEntity() == null) continue;
			muster(market, e.getValue());
		}
	}

	/** One world: joins the fight over it, or starts it when our side on station outweighs the swarm's. */
	protected static void muster(MarketAPI market, List<CampaignFleetAPI> reliefs) {
		SectorEntityToken planet = market.getPrimaryEntity();
		if (planet.getContainingLocation() == null) return;
		List<CampaignFleetAPI> swarm = new ArrayList<CampaignFleetAPI>();
		List<CampaignFleetAPI> stand = new ArrayList<CampaignFleetAPI>();
		for (CampaignFleetAPI f : planet.getContainingLocation().getFleets()) {
			if (f == null || !f.isAlive() || f.isExpired() || f.getFaction() == null) continue;
			if (f.getFleetPoints() <= 0f || f.isPlayerFleet() || f.isStationMode()) continue;
			if (!ThreatGroundFronts.nearWorld(f, market)) continue;
			if (Factions.THREAT.equals(f.getFaction().getId())) {
				swarm.add(f);
			} else if (reliefs.contains(f) || defends(f, market)) {
				stand.add(f);
			}
		}
		if (swarm.isEmpty() || stand.isEmpty()) return;
		Collections.sort(swarm, LARGEST);
		Collections.sort(stand, LARGEST);
		// one side: a fleet hostile to one already counted stands apart (two helpers at war with each other)
		List<CampaignFleetAPI> ours = new ArrayList<CampaignFleetAPI>();
		for (CampaignFleetAPI f : stand) {
			if (!hostileToAny(f, ours)) ours.add(f);
		}

		BattleAPI battle = null;
		for (CampaignFleetAPI t : swarm) {
			BattleAPI b = t.getBattle();
			if (b != null && !b.isDone()) {
				battle = b;
				break;
			}
		}
		boolean started = false;
		float our = 0f;
		float their = 0f;
		if (battle == null) {
			if (market.getMemoryWithoutUpdate().contains(STARTED_KEY)) return;
			CampaignFleetAPI lead = null;
			CampaignFleetAPI enemy = null;
			for (CampaignFleetAPI f : ours) {
				if (f.getBattle() != null) continue;
				our += f.getFleetPoints();
				if (lead == null) lead = f;
			}
			for (CampaignFleetAPI t : swarm) {
				if (t.getBattle() != null) continue;
				their += t.getFleetPoints();
				if (enemy == null) enemy = t;
			}
			if (lead == null || enemy == null) return;
			if (our < their * Math.max(0f, ThreatIncConfig.reliefOrbitMargin())) return; // they hold together
			battle = Global.getFactory().createBattle(lead, enemy);
			if (battle == null) return;
			market.getMemoryWithoutUpdate().set(STARTED_KEY, true, REST_DAYS);
			started = true;
		}
		if (battle.isPlayerInvolved()) return; // the player's encounter is not reshaped under the dialog

		CampaignFleetAPI threat = null;
		for (CampaignFleetAPI t : swarm) {
			if (t.getBattle() == battle) {
				threat = t;
				break;
			}
		}
		if (threat == null) return;
		BattleSide theirSide = battle.pickSide(threat);
		if (theirSide != BattleSide.ONE && theirSide != BattleSide.TWO) return;
		BattleSide ourSide = theirSide == BattleSide.ONE ? BattleSide.TWO : BattleSide.ONE;

		int joined = 0;
		float joinedFP = 0f;
		for (CampaignFleetAPI f : ours) {
			if (f.getBattle() != null) continue;
			// the swarm may be fighting someone we are at war with: that is not our fight
			if (hostileToAny(f, battle.getSide(ourSide))) continue;
			if (!battle.join(f, ourSide)) continue;
			joined++;
			joinedFP += f.getFleetPoints();
		}
		boolean oursIn = false;
		for (CampaignFleetAPI f : ours) {
			if (f.getBattle() == battle) {
				oursIn = true;
				break;
			}
		}
		int swarms = 0;
		float swarmFP = 0f;
		if (oursIn) {
			// what was weighed is what is met: the Threat fleets on station come too
			for (CampaignFleetAPI t : swarm) {
				if (t.getBattle() != null) continue;
				if (!battle.join(t, theirSide)) continue;
				swarms++;
				swarmFP += t.getFleetPoints();
			}
		}
		if (started) {
			ThreatIncConfig.log("Relief fights as one over " + market.getName() + ": " + (int) our + " FP on station against "
					+ (int) their + " FP of the Threat - battle started, " + joined + " more fleet(s) (" + (int) joinedFP
					+ " FP) and " + swarms + " swarm(s) (" + (int) swarmFP + " FP) join");
		} else if (joined > 0 || swarms > 0) {
			ThreatIncConfig.log("Relief fights as one over " + market.getName() + ": " + joined + " fleet(s) (" + (int) joinedFP
					+ " FP) and " + swarms + " swarm(s) (" + (int) swarmFP + " FP) join the fight over the world");
		}
	}

	/** A fleet on station that stands with the relief: a warship of a faction at war with the Threat and not with the world's owner. */
	protected static boolean defends(CampaignFleetAPI f, MarketAPI market) {
		if (Misc.isTrader(f) || Misc.isSmuggler(f) || Misc.isScavenger(f)) return false;
		if (!f.getFaction().isHostileTo(Factions.THREAT)) return false;
		return market.getFaction() != null && !f.getFaction().isHostileTo(market.getFaction());
	}

	/** Whether the fleet is at war with any of the others. */
	protected static boolean hostileToAny(CampaignFleetAPI f, List<CampaignFleetAPI> others) {
		if (others == null) return false;
		for (CampaignFleetAPI o : others) {
			if (o == null || o == f || o.getFaction() == null) continue;
			if (f.getFaction().isHostileTo(o.getFaction()) || o.getFaction().isHostileTo(f.getFaction())) return true;
		}
		return false;
	}

	protected static final Comparator<CampaignFleetAPI> LARGEST = new Comparator<CampaignFleetAPI>() {
		public int compare(CampaignFleetAPI a, CampaignFleetAPI b) {
			return Float.compare(b.getFleetPoints(), a.getFleetPoints());
		}
	};
}
