package threatinc;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.lwjgl.util.vector.Vector2f;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BaseCampaignEventListener;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.impl.campaign.fleets.RouteManager;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.util.Misc;

/**
 * A FACTION MOBILISES WHEN A THREAT STRIKE COMES CLOSE TO ONE OF ITS FLEETS (the user, 2026-12-09:
 * "if a threat fleet comes within spitting distance of a factions fleet be it supply convoy or
 * whatever... that should be enough of a cause for them to mobilise, regardless if the threat have
 * actually attacked or not"). Until then a faction mobilised only when a seen strike swept a system
 * holding one of its worlds (IncursionManager.onStrikeDetected); the Sindrian Diktat and the Luddic
 * Church sat out 1,000 days of war with strikes flying past their patrols.
 *
 * <p>Only strikes and offensive prongs count (ThreatStrikeFGI, IncursionManager.getStrikeList) - never
 * Scouting Swarms, seeding swarms, budding transfers, convoys or garrisons - and only once the war is
 * open (IncursionManager.openingWaits): nobody knows anything until the first attack. A sighting
 * mobilises and nothing else: no strike recorded, no grudge, no lead for the scouts. The player
 * mobilises by button. docs/strategy-reserves-sieges.md, "War mode".
 */
public final class ThreatProximity {

	private ThreatProximity() {
	}

	/** When the last pass ran; 0 before the first. Transient: a load runs one at once. */
	private static long lastPoll;

	/** Factions a battle with a strike mobilises at the next poll ({faction id, why}): the economy is not recomputed inside a battle report. */
	private static final List<String[]> FOUGHT = new ArrayList<String[]>();

	/** The rule is on, the war layer runs and the war is open. */
	public static boolean active() {
		return ThreatIncConfig.proximityMobilise() && ThreatWarState.enabled() && !IncursionManager.openingWaits();
	}

	/**
	 * Every proximityPollDays: each live strike's place against the fleets and abstract routes of the
	 * factions not yet at war, location by location (IncursionManager.advance).
	 */
	public static void poll() {
		if (!active()) {
			FOUGHT.clear();
			return;
		}
		for (String[] fought : new ArrayList<String[]>(FOUGHT)) {
			ThreatWarState.mobilise(Global.getSector().getFaction(fought[0]), fought[1]);
		}
		FOUGHT.clear();
		if (lastPoll != 0L) {
			float since = Global.getSector().getClock().getElapsedDaysSince(lastPoll);
			// another save's clock reads negative: run now
			if (since >= 0f && since < ThreatIncConfig.proximityPollDays()) return;
		}
		lastPoll = Global.getSector().getClock().getTimestamp();
		Set<String> open = unmobilised();
		if (open.isEmpty()) return;
		Map<LocationAPI, List<Vector2f>> spots = strikeSpots();
		for (Map.Entry<LocationAPI, List<Vector2f>> e : spots.entrySet()) {
			LocationAPI loc = e.getKey();
			boolean hyper = loc.isHyperspace();
			float range = hyper ? ThreatIncConfig.proximityHyperLY() * Misc.getUnitsPerLightYear()
					: ThreatIncConfig.proximitySystemRange();
			for (CampaignFleetAPI fleet : new ArrayList<CampaignFleetAPI>(loc.getFleets())) {
				if (open.isEmpty()) return;
				String id = factionId(fleet);
				if (id == null || !open.contains(id) || !fleet.isAlive()) continue;
				if (!near(fleet.getLocation(), e.getValue(), range, hyper)) continue;
				mobilise(id, "a Threat strike passed its fleet " + fleet.getName() + " " + where(loc), open);
			}
			// far from the player a fleet is an abstract route: in hyperspace its interpolated place,
			// inside a system no exact place - the same system is enough
			for (RouteManager.RouteData route : new ArrayList<RouteManager.RouteData>(
					RouteManager.getInstance().getRoutesInLocation(loc))) {
				if (open.isEmpty()) return;
				if (route == null || route.getActiveFleet() != null) continue; // spawned: read above
				String id = route.getFactionId();
				if (id == null || !open.contains(id)) continue;
				if (!near(hyper ? route.getInterpolatedHyperLocation() : null, e.getValue(), range, hyper)) continue;
				mobilise(id, "a Threat strike passed one of its fleets " + where(loc), open);
			}
		}
	}

	/**
	 * Where every live strike is, by location: its spawned fleets' points, or its route's - the
	 * interpolated point in hyperspace, null (the whole system) inside a system, as
	 * IncursionManager.detectStrikes reads it.
	 */
	protected static Map<LocationAPI, List<Vector2f>> strikeSpots() {
		Map<LocationAPI, List<Vector2f>> out = new LinkedHashMap<LocationAPI, List<Vector2f>>();
		for (Object curr : new ArrayList<Object>(IncursionManager.getStrikeList())) {
			if (!(curr instanceof ThreatStrikeFGI)) continue;
			ThreatStrikeFGI strike = (ThreatStrikeFGI) curr;
			if (strike.isEnded() || strike.isEnding()) continue;
			if (strike.isSpawnedFleets()) {
				for (CampaignFleetAPI fleet : strike.getFleets()) {
					if (fleet == null || !fleet.isAlive()) continue;
					add(out, fleet.getContainingLocation(), fleet.getLocation());
				}
			} else if (strike.getRoute() != null && strike.getRoute().getCurrent() != null) {
				RouteManager.RouteData route = strike.getRoute();
				LocationAPI loc;
				try {
					loc = route.getCurrent().getCurrentContainingLocation();
				} catch (RuntimeException ex) {
					continue; // a segment with neither end
				}
				if (loc == null) continue;
				add(out, loc, loc.isHyperspace() ? route.getInterpolatedHyperLocation() : null);
			}
		}
		return out;
	}

	private static void add(Map<LocationAPI, List<Vector2f>> out, LocationAPI loc, Vector2f at) {
		if (loc == null) return;
		List<Vector2f> list = out.get(loc);
		if (list == null) {
			list = new ArrayList<Vector2f>();
			out.put(loc, list);
		}
		list.add(at);
	}

	/** Whether a place is within range of a strike there; a side with no exact place inside a system is near. */
	private static boolean near(Vector2f at, List<Vector2f> spots, float range, boolean hyper) {
		for (Vector2f spot : spots) {
			if (spot == null || at == null) {
				if (!hyper) return true;
				continue;
			}
			if (Misc.getDistance(at, spot) <= range) return true;
		}
		return false;
	}

	/**
	 * The factions a sighting may mobilise: holding a colony, not at war, and not the player (who
	 * mobilises by button), the Threat, the neutral faction or an excluded one (pirates).
	 */
	protected static Set<String> unmobilised() {
		Set<String> out = new HashSet<String>();
		Set<String> seen = new HashSet<String>();
		for (MarketAPI m : Global.getSector().getEconomy().getMarketsCopy()) {
			if (m == null || m.isHidden() || m.getFaction() == null) continue;
			String id = m.getFactionId();
			if (id == null || !seen.add(id)) continue;
			FactionAPI faction = m.getFaction();
			if (faction.isPlayerFaction() || faction.isNeutralFaction() || Factions.THREAT.equals(id)) continue;
			if (ThreatWarState.excluded(id) || ThreatWarState.wars().containsKey(id)) continue;
			out.add(id);
		}
		return out;
	}

	private static String factionId(CampaignFleetAPI fleet) {
		return fleet != null && fleet.getFaction() != null ? fleet.getFaction().getId() : null;
	}

	private static String where(LocationAPI loc) {
		return loc == null || loc.isHyperspace() ? "in hyperspace" : "in " + loc.getName();
	}

	/** Mobilises through ThreatWarState.mobilise alone - its notice, its log line - and strikes the faction off the list. */
	private static void mobilise(String id, String why, Set<String> open) {
		open.remove(id);
		ThreatWarState.mobilise(Global.getSector().getFaction(id), why);
	}

	/** Whether this fleet flies in a live strike or offensive prong. */
	public static boolean isStrikeFleet(CampaignFleetAPI fleet) {
		if (fleet == null || !Factions.THREAT.equals(factionId(fleet))) return false;
		for (Object curr : new ArrayList<Object>(IncursionManager.getStrikeList())) {
			if (!(curr instanceof ThreatStrikeFGI)) continue;
			ThreatStrikeFGI strike = (ThreatStrikeFGI) curr;
			if (strike.isEnded() || !strike.isSpawnedFleets()) continue;
			if (strike.getFleets().contains(fleet)) return true;
		}
		return false;
	}

	/**
	 * A battle with a strike's fleet counts as well: every faction not yet at war with a fleet in it
	 * mobilises at the next poll (within a day). Transient, added on every load (ThreatIncModPlugin).
	 */
	public static class Listener extends BaseCampaignEventListener {
		public Listener() {
			super(false);
		}

		@Override
		public void reportBattleOccurred(CampaignFleetAPI primaryWinner, BattleAPI battle) {
			if (battle == null || !active()) return;
			List<CampaignFleetAPI> fleets = battle.getSnapshotBothSides();
			if (fleets == null || fleets.isEmpty()) return;
			boolean strike = false;
			for (CampaignFleetAPI f : fleets) {
				if (isStrikeFleet(f)) {
					strike = true;
					break;
				}
			}
			if (!strike) return;
			Set<String> open = unmobilised();
			for (CampaignFleetAPI f : fleets) {
				String id = factionId(f);
				if (id == null || !open.remove(id)) continue;
				FOUGHT.add(new String[] { id, "a Threat strike fought its fleet " + f.getName() + " " + where(f.getContainingLocation()) });
			}
		}
	}
}
