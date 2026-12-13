package threatinc;

import java.util.ArrayList;
import java.util.List;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.FleetAssignment;
import com.fs.starfarer.api.campaign.ai.FleetAssignmentDataAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.util.Misc;

/**
 * RETURNS - what comes back when a fleet comes home (docs/strategy-layer.md).
 *
 * <p>Every fleet the strategy layer sends out (task forces, guard and
 * intercept sorties, convoys) is provisioned from a base's reserve. When it
 * is recalled - or its order simply runs out - it is sent home on a tracked
 * leg instead of despawning, and on arrival the base gets back:
 *
 * <ul>
 * <li>everything still physically aboard: marines, heavy armaments, fuel and
 * supplies in the cargo - so losses in transit or in battle are simply what
 * did not come back;</li>
 * <li>a refund of the abstract provisions drawn at launch: of the fuel, the
 * leg home of the hulls it lost ({@link #fuelBack} - the survivors burned
 * theirs); of the supplies, returnRefundMult of them scaled by the fleet's
 * surviving strength (fleet points now over fleet points at launch) - the
 * sortie consumed the rest.
 * An NPC navy's supplies draw is split (2026-09-29: closed economy): the
 * {@link #hullShare} of it paid for the hulls and comes back in full at the
 * surviving strength, only the rest at returnRefundMult ({@link #suppliesBack}).</li>
 * </ul>
 *
 * A fleet destroyed on the way home returns nothing. Provisioning data rides
 * the fleet's memory so any fleet the layer built can be settled here.
 */
public class ThreatReturns {

	public static final String KEY_RETURNS = "threatinc_fleetReturns";

	/** Fleet memory: the base that provisioned it, and what it drew. */
	public static final String MEM_HOME = "$threatinc_homeMarket";
	/** Veterancy level of marines a pickup convoy is carrying home, so the base they land at inherits it. */
	public static final String MEM_MARINE_LEVEL = "$threatinc_marineLevel";
	public static final String MEM_FUEL = "$threatinc_drawFuel";
	public static final String MEM_SUPPLIES = "$threatinc_drawSupplies";
	public static final String MEM_FP0 = "$threatinc_fpAtLaunch";
	/**
	 * The HOLD (docs/fleet-provisions.md): supplies the fleet carries for its
	 * voyage and stay, burned by ThreatUpkeep as it goes and restocked from a
	 * base in its system; and what it sailed with, the figure a restock fills
	 * back up to. What is left comes home with the surviving hulls (settle).
	 */
	public static final String MEM_HOLD = "$threatinc_hold";
	public static final String MEM_HOLD_FULL = "$threatinc_holdFull";

	/** Loads the fleet's hold: {@code supplies} aboard, and that much as its full load. */
	public static void setHold(CampaignFleetAPI fleet, float supplies) {
		if (fleet == null) return;
		fleet.getMemoryWithoutUpdate().set(MEM_HOLD, Math.max(0f, supplies));
		fleet.getMemoryWithoutUpdate().set(MEM_HOLD_FULL, Math.max(0f, supplies));
	}

	/** Supplies aboard for the voyage. */
	public static float hold(CampaignFleetAPI fleet) {
		return fleet == null ? 0f : Math.max(0f, fleet.getMemoryWithoutUpdate().getFloat(MEM_HOLD));
	}

	/**
	 * What the hold was loaded to at launch - a restock fills it back to this.
	 * A fleet never loaded (a save from before the hold, a fleet restationed
	 * at home after settling) fills to the stay its distance from home says
	 * (ThreatReach.sortieStay: sortieHomeStayDays in its home's system, sortieStayDays beyond).
	 */
	public static float holdFull(CampaignFleetAPI fleet) {
		if (fleet == null) return 0f;
		float full = fleet.getMemoryWithoutUpdate().getFloat(MEM_HOLD_FULL);
		if (full > 0f) return full;
		ThreatBases.Base home = ThreatBases.of(homeOf(fleet));
		float ly = home != null && home.hyperLoc() != null
				? Misc.getDistanceLY(fleet.getLocationInHyperspace(), home.hyperLoc()) : 0f;
		return ThreatFrontlines.maintenancePerMonth(fleet) * ThreatReach.sortieStay(ly) / 30f;
	}

	/** Takes up to {@code amount} from the hold; returns what was taken. */
	public static float burnHold(CampaignFleetAPI fleet, float amount) {
		if (fleet == null || amount <= 0f) return 0f;
		float have = hold(fleet);
		float taken = Math.min(have, amount);
		fleet.getMemoryWithoutUpdate().set(MEM_HOLD, have - taken);
		return taken;
	}

	/** Adds {@code amount} to the hold (a restock). */
	public static void stockHold(CampaignFleetAPI fleet, float amount) {
		if (fleet == null || amount <= 0f) return;
		fleet.getMemoryWithoutUpdate().set(MEM_HOLD, hold(fleet) + amount);
	}

	/**
	 * Fleet memory: fuel a DEPLOYED fleet carries (ThreatDeploy, the user, 2026-10-29: "deploy ... with
	 * fuel sized on its modifiers"): the Fuel lever's share of its colony's reserve, aboard as a figure
	 * like the hold - what an Attack sails with (the passage first, the rest razes), back in the
	 * colony's reserve whole when the fleet is dissolved or settled ({@link #settle}). Kept apart from
	 * MEM_FUEL, the voyage draw, of which a settle refunds only the leg home.
	 */
	public static final String MEM_FUEL_ABOARD = "$threatinc_fuelAboard";

	/** Fuel aboard a deployed fleet ({@link #MEM_FUEL_ABOARD}); 0 for any other. */
	public static float fuelAboard(CampaignFleetAPI fleet) {
		return fleet == null ? 0f : Math.max(0f, fleet.getMemoryWithoutUpdate().getFloat(MEM_FUEL_ABOARD));
	}

	/** Sets the fuel aboard a deployed fleet. */
	public static void setFuelAboard(CampaignFleetAPI fleet, float fuel) {
		if (fleet == null) return;
		fleet.getMemoryWithoutUpdate().set(MEM_FUEL_ABOARD, Math.max(0f, fuel));
	}

	/**
	 * Takes everything a deployed fleet carries off it for the Attack that sails it
	 * (IncursionManager.launchSiegeExpedition in deployed mode): {marines, arms, fuel aboard, hold},
	 * ThreatReserves.COMMODITIES order. The cargo's marines and heavy armaments are removed, the fuel
	 * aboard and the hold zeroed (the hold's full mark too, so nothing restocks it). Nothing is
	 * deposited anywhere: the expedition carries it from here.
	 */
	public static float[] unloadAboard(CampaignFleetAPI fleet) {
		float[] took = new float[4];
		if (fleet == null || !fleet.isAlive()) return took;
		CargoAPI cargo = fleet.getCargo();
		int marines = cargo.getMarines();
		float arms = cargo.getCommodityQuantity(Commodities.HAND_WEAPONS);
		if (marines > 0) cargo.removeMarines(marines);
		if (arms > 0f) cargo.removeCommodity(Commodities.HAND_WEAPONS, arms);
		took[0] = marines;
		took[1] = arms;
		took[2] = fuelAboard(fleet);
		took[3] = hold(fleet);
		fleet.getMemoryWithoutUpdate().unset(MEM_FUEL_ABOARD);
		fleet.getMemoryWithoutUpdate().set(MEM_HOLD, 0f);
		fleet.getMemoryWithoutUpdate().set(MEM_HOLD_FULL, 0f);
		return took;
	}

	/** Days the hold keeps the fleet's ships, at their maintenance; a large figure for a fleet that burns nothing. */
	public static float holdDays(CampaignFleetAPI fleet) {
		if (fleet == null) return 0f;
		float perMonth = ThreatFrontlines.maintenancePerMonth(fleet);
		if (perMonth <= 0f) return Float.MAX_VALUE;
		return hold(fleet) / perMonth * 30f;
	}
	/**
	 * Fleet memory: the strength a fleet already out was given a new order at
	 * ({@link #rebaseline}), for that order's stand-down rule. Kept apart from
	 * MEM_FP0, which stays what {@link #settle} scales the refund by: a fleet
	 * re-hunted at half strength must still be refunded as a fleet at half
	 * strength (2026-09-24).
	 */
	public static final String MEM_FP_ORDER = "$threatinc_fpAtOrder";
	/** Fleet memory: the last settle kept the fleet on station (ThreatAidCapacity.release). */
	public static final String MEM_KEPT = "$threatinc_keptOnStation";
	/** Fleet memory: the fleet draws no hulls from its faction's pool - a convoy of freighters (ThreatHulls; vanilla's trade fleets are no patrols). */
	public static final String MEM_NO_HULLS = "$threatinc_noHulls";

	/**
	 * Distance past the two hulls' radii at which a fleet counts as arrived
	 * at an entity ({@link #arrived}). Vanilla ends a GO_TO_LOCATION the
	 * moment the fleet reaches the entity's edge, so the range must reach
	 * that far out for the largest planet, or the fleet stops - idle, its leg
	 * done - just outside it while the planet orbits away (2026-09-06: a
	 * detachment sat 46 days in Sun Wukong's own system, no assignment, the
	 * planet 7000 units on).
	 */
	public static final float ARRIVAL_RANGE = 350f;

	/**
	 * Share of an NPC fleet's supplies draw that paid for its hulls rather
	 * than its voyage (2026-09-29: closed economy - what comes home intact is
	 * not destroyed). It comes back in full at the surviving strength; the
	 * rest keeps returnRefundMult. Losses are the real cost of a sortie, and
	 * sailing one costs its voyage. Default of the knob-to-be
	 * threatinc_returnHullShare.
	 */
	public static final float HULL_SHARE = 0.8f;

	/** The hull share of a supplies draw, 0..1 (returnHullShare; {@link #HULL_SHARE} is its default). */
	public static float hullShare() {
		return Math.max(0f, Math.min(1f, ThreatIncConfig.returnHullShare()));
	}

	/**
	 * Supplies refunded of {@code drawn} at surviving strength {@code health}:
	 * the hull share at 1.0, the voyage share at returnRefundMult. With fleet
	 * upkeep on the voyage is the hold's business (docs/fleet-provisions.md),
	 * so the whole deposit comes back with the hulls - the player's fleets
	 * included since 2026-10-11 (they kept the old rule, all of it at
	 * returnRefundMult, while they alone paid no voyage); {@code player} is
	 * kept for the callers.
	 */
	public static float suppliesBack(float drawn, float health, boolean player) {
		if (drawn <= 0f) return 0f;
		float h = Math.max(0f, Math.min(1f, health));
		float mult = ThreatIncConfig.returnRefundMult();
		if (player && !ThreatUpkeep.enabled()) return drawn * mult * h;
		// paying its ships' upkeep while out (ThreatUpkeep), its voyage is paid
		// for: the whole draw comes back with the hulls
		float hull = ThreatUpkeep.enabled() ? 1f : hullShare();
		return drawn * h * (hull + (1f - hull) * mult);
	}

	/**
	 * Share of a voyage's fuel draw that is the leg home: a fleet is drawn
	 * expeditionFuelPerPointLY a point per light-year out, about vanilla's
	 * burn there and back.
	 */
	public static final float RETURN_LEG_SHARE = 0.5f;

	/**
	 * Voyage fuel refunded of {@code drawn} to a fleet home at surviving
	 * strength {@code health} (2026-09-29): the leg home of the hulls it lost.
	 * A fleet carries its round trip in one pool; every hull burned the way
	 * out, the survivors burned the way home, and the lost hulls' share of the
	 * way home is still in the pool. A fleet destroyed whole brings nothing
	 * home - its fuel went down with it. It was returnRefundMult x health, which
	 * gave a whole fleet its way home free.
	 */
	public static float fuelBack(float drawn, float health) {
		return fuelBack(drawn, health, true);
	}

	/** As above; {@code flownHome} false - a fleet settled where it stands, never sailing home - brings the whole leg home back. */
	public static float fuelBack(float drawn, float health, boolean flownHome) {
		if (drawn <= 0f) return 0f;
		if (!flownHome) return drawn * RETURN_LEG_SHARE;
		float h = Math.max(0f, Math.min(1f, health));
		return drawn * RETURN_LEG_SHARE * (1f - h);
	}

	/**
	 * {fuel, supplies} a fleet settled where it stands hands its host ({@link #settle} with the
	 * leg home never flown): the leg home of its fuel draw, its deposit and the hold its surviving
	 * hulls carry. What a task force on station brings to the sortie it folds into - the base's
	 * reserve gets it at the fold, and the sortie's draw finds it there (the user, 2026-10-11:
	 * "if i send it out of system, i pay the difference of required vs what is currently carried").
	 */
	public static float[] carried(CampaignFleetAPI fleet) {
		if (fleet == null || !fleet.isAlive()) return new float[] {0f, 0f};
		float h = health(fleet);
		float fuel = fuelBack(fleet.getMemoryWithoutUpdate().getFloat(MEM_FUEL), h, false)
				+ fuelAboard(fleet) * Math.max(0f, Math.min(1f, h));
		float supplies = suppliesBack(fleet.getMemoryWithoutUpdate().getFloat(MEM_SUPPLIES), h, playerFleet(fleet))
				+ hold(fleet) * Math.max(0f, Math.min(1f, h));
		return new float[] {fuel, supplies};
	}

	/** Whether the fleet is the player's, for the refund rule ({@link #suppliesBack}). */
	protected static boolean playerFleet(CampaignFleetAPI fleet) {
		return fleet != null && fleet.getFaction() != null && fleet.getFaction().isPlayerFaction();
	}

	/** Whether the fleet is at the entity: same location, within ARRIVAL_RANGE past both radii. */
	public static boolean arrived(CampaignFleetAPI fleet, SectorEntityToken to) {
		if (fleet == null || to == null) return false;
		if (fleet.getContainingLocation() != to.getContainingLocation()) return false;
		return Misc.getDistance(fleet, to) <= ARRIVAL_RANGE + to.getRadius() + fleet.getRadius();
	}

	/**
	 * Keeps a fleet on its leg to an entity. True once it is there
	 * ({@link #arrived}). Otherwise, when its current assignment is no longer
	 * that leg - vanilla ended it short of the range, or something cleared
	 * the queue - the leg is issued again, so the fleet chases a planet that
	 * has moved on instead of drifting where it stopped.
	 */
	public static boolean onLeg(CampaignFleetAPI fleet, SectorEntityToken to, String text) {
		if (arrived(fleet, to)) return true;
		if (fleet == null || to == null) return false;
		FleetAssignmentDataAPI a = fleet.getCurrentAssignment();
		if (a == null || a.getTarget() != to) {
			fleet.clearAssignments();
			fleet.addAssignment(FleetAssignment.GO_TO_LOCATION, to, 1000f, text);
		}
		return false;
	}

	/**
	 * Days until a fleet on a tracked leg is home, at the board's rough
	 * hyperspace pace (ThreatWarBoard.EST_LY_PER_DAY) plus a day for the
	 * in-system leg; a day once it is in the home's own system. 0 with no home.
	 */
	public static float etaDays(Return r) {
		if (r == null || r.fleet == null) return 0f;
		ThreatBases.Base home = ThreatBases.of(r.homeMarketId);
		SectorEntityToken to = home != null ? home.entity() : null;
		if (to == null) return 0f;
		if (r.fleet.getContainingLocation() == to.getContainingLocation()) return 1f;
		float ly = Misc.getDistanceLY(r.fleet.getLocationInHyperspace(), to.getLocationInHyperspace());
		return (float) Math.ceil(ly / ThreatWarBoard.EST_LY_PER_DAY) + 1f;
	}

	/** One fleet on its way home. */
	public static class Return {
		public CampaignFleetAPI fleet;
		public String factionId;
		public String homeMarketId;
		/**
		 * The system the fleet is returning FROM - where it stood when it was
		 * sent home. Lets the board turn a returning fleet back around to hold
		 * that hive's door (ThreatFactionView Intercept), even once it is out in
		 * hyperspace, instead of only while it still sits in the system. Null if
		 * it was already in hyperspace when recalled - then there is no origin to
		 * go back to.
		 */
		public String fromSystemId;
		public long departedTimestamp;
		/**
		 * Why it turned home, in the board's words ("supplies low", "recalled"), or null for a leg
		 * nothing stood down (the user, 2026-10-31, of a Returning row reading "en route": "it also
		 * needs to say why they are turning back").
		 */
		public String why;
	}

	@SuppressWarnings("unchecked")
	public static List<Return> all() {
		Object val = Global.getSector().getPersistentData().get(KEY_RETURNS);
		if (!(val instanceof List)) {
			val = new ArrayList<Return>();
			Global.getSector().getPersistentData().put(KEY_RETURNS, val);
		}
		return (List<Return>) val;
	}

	/** Records on the fleet what it was provisioned with, for the refund on return. */
	public static void provision(CampaignFleetAPI fleet, String baseMarketId, float fuel,
			float supplies) {
		if (fleet == null) return;
		fleet.getMemoryWithoutUpdate().set(MEM_HOME, baseMarketId);
		fleet.getMemoryWithoutUpdate().set(MEM_FUEL, fuel);
		fleet.getMemoryWithoutUpdate().set(MEM_SUPPLIES, supplies);
		fleet.getMemoryWithoutUpdate().set(MEM_FP0, fleet.getFleetPoints());
		// the hull pool (ThreatHulls, 2026-10-06): an NPC navy's fleet holds its
		// hulls against its faction's pool from here until it is home (release) or
		// lost (a debt). The player's are committed by the order that built them
		if (ThreatHulls.enabled() && !playerFleet(fleet) && ThreatAidCapacity.heldBy(fleet) == null
				&& !fleet.getMemoryWithoutUpdate().getBoolean(MEM_NO_HULLS)) {
			MarketAPI base = baseMarketId != null ? Global.getSector().getEconomy().getMarket(baseMarketId) : null;
			if (base != null && ThreatAidCapacity.applies(base) && fleet.getFleetPoints() > 0) {
				ThreatAidCapacity.commit(base, fleet.getFleetPoints(), fleet, fleet.getNameWithFaction());
			}
		}
	}

	public static String homeOf(CampaignFleetAPI fleet) {
		if (fleet == null) return null;
		return fleet.getMemoryWithoutUpdate().getString(MEM_HOME);
	}

	/** Stamps the order baseline {@link #orderHealth} reads at the fleet's points now; the launch baseline is left alone. */
	public static void rebaseline(CampaignFleetAPI fleet) {
		if (fleet == null) return;
		fleet.getMemoryWithoutUpdate().set(MEM_FP_ORDER, fleet.getFleetPoints());
	}

	/** Surviving strength, 0..1: fleet points now over fleet points at launch. */
	public static float health(CampaignFleetAPI fleet) {
		if (fleet == null) return 0f;
		float fp0 = fleet.getMemoryWithoutUpdate().getFloat(MEM_FP0);
		if (fp0 <= 0f) return 1f;
		return Math.max(0f, Math.min(1f, fleet.getFleetPoints() / fp0));
	}

	/**
	 * Surviving strength for an order's stand-down rule, 0..1: fleet points
	 * now over the points it was given the order at ({@link #rebaseline}), or
	 * over launch ({@link #health}) for a fleet that sailed on it.
	 */
	public static float orderHealth(CampaignFleetAPI fleet) {
		if (fleet == null) return 0f;
		float fp0 = fleet.getMemoryWithoutUpdate().getFloat(MEM_FP_ORDER);
		if (fp0 <= 0f) return health(fleet);
		return Math.max(0f, Math.min(1f, fleet.getFleetPoints() / fp0));
	}

	/**
	 * Sends the fleet home on a tracked leg. Anything it carries and the
	 * provisions it drew are settled when it arrives. The home is a reserve
	 * key, so it may be a colony OR an outpost ({@link ThreatBases}); a front
	 * run out of the outpost in the hive's own system comes back to it. Falls
	 * back to a plain despawn when the home is gone.
	 */
	public static boolean sendHome(CampaignFleetAPI fleet, String factionId, String homeMarketId) {
		return sendHome(fleet, factionId, homeMarketId, null);
	}

	/** As above, with why it turns home for the board's Returning row ({@link Return#why}). */
	public static boolean sendHome(CampaignFleetAPI fleet, String factionId, String homeMarketId, String why) {
		if (fleet == null || !fleet.isAlive()) return false;
		ThreatBases.Base home = ThreatBases.of(homeMarketId);
		SectorEntityToken to = home != null ? home.entity() : null;
		if (to == null) {
			fleet.clearAssignments();
			ThreatAidCapacity.release(fleet, null); // the hulls are the pool's again (ThreatHulls)
			Misc.fadeAndExpire(fleet);
			return false;
		}
		fleet.clearAssignments();
		// its own road home: not to be pulled off it by a raid's response
		// scripts or a system's fight for its objectives, which vanilla's
		// despawning return is immune to and this tracked one was not
		fleet.getMemoryWithoutUpdate().set(MemFlags.MEMORY_KEY_FLEET_DO_NOT_GET_SIDETRACKED, true);
		fleet.getMemoryWithoutUpdate().set(MemFlags.FLEET_NO_MILITARY_RESPONSE, true);
		fleet.getMemoryWithoutUpdate().unset(MEM_KEPT);
		fleet.addAssignment(FleetAssignment.GO_TO_LOCATION, to, 1000f,
				"returning to " + home.name());
		Return r = null;
		for (Return t : all()) {
			if (t.fleet == fleet) r = t; // already tracked: the record follows the new leg
		}
		if (r == null) {
			r = new Return();
			r.fleet = fleet;
			all().add(r);
		}
		r.factionId = factionId;
		r.homeMarketId = homeMarketId;
		r.why = why;
		// where it is standing as it turns for home - the hive it just left. The
		// fleet has not moved yet (only its assignment changed), so its current
		// system is the origin. Null in hyperspace: nothing to turn back to.
		r.fromSystemId = fleet.getStarSystem() != null ? fleet.getStarSystem().getId() : null;
		r.departedTimestamp = Global.getSector().getClock().getTimestamp();
		return true;
	}

	/**
	 * Whether a fleet's order has run out with nothing after it (2026-09-29:
	 * closed economy - an order that ended on its own used to fall through to
	 * a despawning return and the fleet was never settled): its queue is
	 * empty, or - a provisioned fleet from an older build - only that
	 * despawning return is left. Never a fleet already on its tracked leg, or
	 * one settled and fading out. The caller sends it home ({@link #sendHome}).
	 */
	public static boolean orderRanOut(CampaignFleetAPI fleet) {
		if (fleet == null || !fleet.isAlive() || fleet.isExpired()) return false;
		if (fleet.hasTag(Tags.FADING_OUT_AND_EXPIRING) || tracked(fleet)) return false;
		FleetAssignmentDataAPI a = fleet.getCurrentAssignment();
		if (a == null) return true;
		return homeOf(fleet) != null && a.getAssignment() == FleetAssignment.GO_TO_LOCATION_AND_DESPAWN;
	}

	/** Whether the fleet is on a tracked leg home now (not yet settled). */
	public static boolean tracked(CampaignFleetAPI fleet) {
		if (fleet == null) return false;
		for (Return r : all()) {
			if (r.fleet == fleet) return true;
		}
		return false;
	}

	/**
	 * Takes a fleet off its tracked leg for a new duty: it is no longer bound
	 * home, and may be sidetracked again. What it drew still rides it, for
	 * the settle when it next comes home.
	 */
	public static void untrack(CampaignFleetAPI fleet) {
		if (fleet == null) return;
		for (Return r : new ArrayList<Return>(all())) {
			if (r.fleet == fleet) all().remove(r);
		}
		fleet.getMemoryWithoutUpdate().unset(MemFlags.MEMORY_KEY_FLEET_DO_NOT_GET_SIDETRACKED);
	}

	public static void poll() {
		if (all().isEmpty()) return;
		for (Return r : new ArrayList<Return>(all())) {
			CampaignFleetAPI fleet = r.fleet;
			if (fleet == null || !fleet.isAlive() || fleet.isExpired()) {
				all().remove(r);
				ThreatIncConfig.log("Return lost: " + r.factionId + " fleet bound for "
						+ r.homeMarketId);
				continue;
			}
			ThreatBases.Base home = ThreatBases.of(r.homeMarketId);
			SectorEntityToken to = home != null ? home.entity() : null;
			if (to == null) {
				all().remove(r);
				ThreatAidCapacity.release(fleet, null);
				Misc.fadeAndExpire(fleet);
				continue;
			}
			float days = Global.getSector().getClock().getElapsedDaysSince(r.departedTimestamp);
			if (days > ThreatIncConfig.convoyTimeoutDays()) {
				all().remove(r);
				ThreatAidCapacity.release(fleet, null);
				Misc.fadeAndExpire(fleet);
				ThreatIncConfig.log("Return timed out: " + r.factionId + " fleet bound for "
						+ home.name());
				continue;
			}
			if (onLeg(fleet, to, "returning to " + home.name())) {
				settle(fleet, home);
				all().remove(r);
				// ships restationed over the host stay (ThreatAidCapacity.release)
				if (!kept(fleet)) Misc.fadeAndExpire(fleet);
			}
		}
	}

	/**
	 * The fleet is home: deposit what is aboard, refund the provisions in
	 * proportion to what survived, then hand its capacity-ledger entries
	 * back - which may keep the fleet on station over the host
	 * ({@link #kept}). Returns [marines, armaments, fuel, supplies] credited.
	 */
	public static float[] settle(CampaignFleetAPI fleet, MarketAPI home) {
		return settle(fleet, ThreatBases.of(home));
	}

	/** Whether the last settle kept the fleet on station: the caller must not expire it. */
	public static boolean kept(CampaignFleetAPI fleet) {
		return fleet != null && fleet.getMemoryWithoutUpdate().getBoolean(MEM_KEPT);
	}

	/** As above, for a home that may be a colony or an outpost. */
	public static float[] settle(CampaignFleetAPI fleet, ThreatBases.Base home) {
		return settle(fleet, home, true);
	}

	/** As above; {@code flownHome} false for a fleet settled where it stands, whose leg home was never flown ({@link #fuelBack}). */
	public static float[] settle(CampaignFleetAPI fleet, MarketAPI home, boolean flownHome) {
		return settle(fleet, ThreatBases.of(home), flownHome);
	}

	public static float[] settle(CampaignFleetAPI fleet, ThreatBases.Base home, boolean flownHome) {
		if (fleet == null || home == null) return new float[] {0f, 0f, 0f, 0f};
		CargoAPI cargo = fleet.getCargo();
		float marines = cargo.getMarines();
		float armaments = cargo.getCommodityQuantity(Commodities.HAND_WEAPONS);
		float fuel = cargo.getCommodityQuantity(Commodities.FUEL);
		float supplies = cargo.getCommodityQuantity(Commodities.SUPPLIES);
		// only the layer's own cargo counts: a factory fleet carries some
		// fuel and supplies of its own, which are the refund's business below
		// (an expedition or task force bringing troops home still only banks the
		// troops: the fuel and supplies in its hold are the factory's, not drawn)
		boolean carriedCargo = fleet.getMemoryWithoutUpdate().getBoolean(ThreatConvoys.CONVOY_FLAG);
		if (!carriedCargo) {
			fuel = 0f;
			supplies = 0f;
		}
		// the voyage's fuel: only the lost hulls' leg home comes back (fuelBack)
		float drawFuel = fuelBack(fleet.getMemoryWithoutUpdate().getFloat(MEM_FUEL), health(fleet), flownHome);
		// a deployed fleet's fuel rides its ships, like the hold (ThreatDeploy)
		drawFuel += fuelAboard(fleet) * Math.max(0f, Math.min(1f, health(fleet)));
		fleet.getMemoryWithoutUpdate().unset(MEM_FUEL_ABOARD);
		// an NPC fleet's hulls come home at what survived (suppliesBack)
		float drawSupplies = suppliesBack(fleet.getMemoryWithoutUpdate().getFloat(MEM_SUPPLIES), health(fleet),
				playerFleet(fleet));
		// the hold rides the ships: what is left of it comes home with the hulls
		// that survived, the lost hulls' share went down with them (docs/fleet-provisions.md)
		drawSupplies += hold(fleet) * Math.max(0f, Math.min(1f, health(fleet)));
		// emptied, not forgotten: a fleet kept on station here restocks from this
		// base to holdFull's default from now on (ThreatUpkeep.restockFleet)
		setHold(fleet, 0f);

		ThreatBases.deposit(home, Commodities.MARINES, marines);
		// veterans lifted off a front season the garrison they land in, and are
		// posted at once rather than walking the arming ramp (2026-09-08)
		float marineLevel = fleet.getMemoryWithoutUpdate().getFloat(MEM_MARINE_LEVEL);
		if (marineLevel > 0f && marines > 0f) {
			MarketAPI seasoned = Global.getSector().getEconomy().getMarket(home.id());
			if (seasoned != null) ThreatReserves.armReturning(seasoned, marines, marineLevel);
			fleet.getMemoryWithoutUpdate().unset(MEM_MARINE_LEVEL);
		}
		ThreatBases.deposit(home, Commodities.HAND_WEAPONS, armaments);
		ThreatBases.deposit(home, Commodities.FUEL, fuel + drawFuel);
		ThreatBases.deposit(home, Commodities.SUPPLIES, supplies + drawSupplies);
		cargo.clear();
		ThreatPurgeFGI.fleetHome(fleet, home.name(), health(fleet));
		ThreatIncConfig.log("Return settled at " + home.name() + ": " + (int) marines
				+ " marines, " + (int) armaments + " armaments, " + (int) (fuel + drawFuel)
				+ " fuel, " + (int) (supplies + drawSupplies) + " supplies (strength "
				+ (int) (health(fleet) * 100f) + "%)");
		// home: whatever the capacity ledger held for it is the colony's again -
		// or, ships folded in from staging here, the fleet stays on station
		// (after the refund: restationing re-baselines the provisions to nil)
		MarketAPI host = Global.getSector().getEconomy().getMarket(home.id());
		boolean kept = ThreatAidCapacity.release(fleet, host);
		fleet.getMemoryWithoutUpdate().set(MEM_KEPT, kept);
		return new float[] {marines, armaments, fuel + drawFuel, supplies + drawSupplies};
	}
}
