package threatinc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.lwjgl.util.vector.Vector2f;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.FleetAssignment;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.econ.CommodityOnMarketAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.impl.campaign.fleets.FleetFactoryV3;
import com.fs.starfarer.api.impl.campaign.fleets.FleetParamsV3;
import com.fs.starfarer.api.impl.campaign.ids.ShipRoles;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.FleetTypes;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.submarkets.BaseSubmarketPlugin;
import com.fs.starfarer.api.util.Misc;

/**
 * CONVOYS - the physical staging layer (docs/strategy-layer.md). A mobilised
 * faction's expedition draws only from the colony it sails from, so the rest
 * of the faction ships war materiel to that STAGING BASE by convoy: a real
 * fleet with the marines, armaments, fuel and supplies aboard, moving through
 * hyperspace like any other. Lose the convoy and the stock is gone; the
 * Threat hunts them, and so can the player.
 *
 * <p>Logistics AI runs on the slow tick, per mobilised faction: every
 * military world within expedition range of a live hive is a staging base;
 * when one is short of what an expedition against its nearest hive would
 * draw, net of what is already at sea to it, the same-faction colonies with
 * spare stock in reach each send a convoy of what they can spare of it - as
 * many in parallel as the shortfall and the donors support, each fleet grown
 * to carry its load (no per-convoy load cap and no one-convoy-per-base rule
 * since 2026-09-29) up to vanilla's maxShipsInAIFleet - a load past that
 * sails in several fleets. Arrivals and losses resolve on the fast poll.
 */
public class ThreatConvoys {

	public static final String KEY_CONVOYS = "threatinc_convoys";
	/** Fleet memory flag marking a war-materiel convoy. */
	public static final String CONVOY_FLAG = "$threatinc_convoy";
	/** The smallest load worth a front run or a relief convoy; below it the sailing waits. */
	public static final float FRONT_RUN_MIN_MARINES = 50f;
	public static final float FRONT_RUN_MIN_ARMAMENTS = 20f;
	/** The smallest load of heavy armaments worth a relief convoy to a besieged colony's defenders (2026-10-17). */
	public static final float RELIEF_MIN_ARMS = 100f;

	/** One convoy in flight. The cargo is also physically aboard the fleet. */
	public static class Convoy {
		public CampaignFleetAPI fleet;
		public String factionId;
		public String fromMarketId;
		public String toMarketId;
		public float marines;
		public float armaments;
		public float fuel;
		public float supplies;
		/** Units of ship hulls aboard (ThreatHulls.unitFP each), for the recipient faction's pool. */
		public float ships;
		/** The hulls aboard are the player's own share moving between two of their colonies (ThreatHulls.takeShare, 2026-10-28), not the navy's. */
		public boolean ownHulls;
		public long departedTimestamp;
		/** Set for a FRONT RUN: the hive world whose friendly front this convoy supplies or picks up. */
		public String frontMarketId;
		/** A withdrawal run: lands empty, lifts the front off, carries it home. */
		public boolean pickup;
		/** Whether the run has been ordered from the jump-point in to the planet. */
		public boolean runningIn;
		/** When it started waiting at the jump-point for the orbit to clear; 0 = not waiting. */
		public long waitSinceTimestamp;
		/** The faction whose colony receives the cargo when it is not the sender's own; null otherwise. */
		public String recipientFactionId;
		/** A player aid convoy: paid in credits, on the capacity ledger, earning standing on landing. */
		public boolean aid;
		/** A FEEDING CONVOY (2026-10-18): a forward base's size upkeep; landed, its cargo is the base's feeding credit and it is settled where it stands (ThreatFeeding). */
		public boolean feeding;
		/**
		 * On the first fleet of a sailing split across several (a load past
		 * vanilla's maxShipsInAIFleet): what all of them carry, in
		 * ThreatReserves.COMMODITIES order ({@link ThreatConvoys#carried}).
		 * Transient - the planner reads it the tick it sails; null otherwise.
		 */
		public transient float[] sailing;
		/**
		 * A FOUNDING CONVOY (2026-10-11): the planet it founds a forward base over on arrival, carrying
		 * the base's kit (dispatchFounding, pollFounding). Null for every other convoy.
		 */
		public String siteId;
		/** A founding convoy's hive: the found Threat system the base is built toward. */
		public String hiveSystemId;
		/** The player's request for aid this convoy answers (ThreatAidRequests.Request.id, 2026-10-29): charged on landing, the part reopened if lost. Null otherwise. */
		public String requestId;

		public boolean isFrontRun() {
			return frontMarketId != null;
		}

		public boolean isFounding() {
			return siteId != null;
		}

		/** The sender: a colony, or - for a front run out of one - an outpost. */
		public String fromName() {
			return ThreatBases.nameOf(fromMarketId);
		}

		/** The destination: a colony, a hive world (front run), or an outpost. */
		public String toName() {
			if (siteId != null) {
				SectorEntityToken site = Global.getSector().getEntityById(siteId);
				return (site != null ? site.getName() : siteId) + " (founding)";
			}
			MarketAPI m = Global.getSector().getEconomy().getMarket(toMarketId);
			if (m != null) return m.getName();
			// a hive world a siege destroyed has left the economy; its planet has not
			return ThreatBases.nameOf(toMarketId);
		}
	}

	@SuppressWarnings("unchecked")
	public static List<Convoy> all() {
		Object val = Global.getSector().getPersistentData().get(KEY_CONVOYS);
		if (!(val instanceof List)) {
			val = new ArrayList<Convoy>();
			Global.getSector().getPersistentData().put(KEY_CONVOYS, val);
		}
		return (List<Convoy>) val;
	}

	public static boolean isConvoy(CampaignFleetAPI fleet) {
		return fleet != null && fleet.getMemoryWithoutUpdate().getBoolean(CONVOY_FLAG);
	}

	public static List<Convoy> convoysFor(String factionId) {
		List<Convoy> result = new ArrayList<Convoy>();
		for (Convoy c : all()) {
			if (factionId == null || factionId.equals(c.factionId)) result.add(c);
		}
		return result;
	}

	/** Whether this fleet is a convoy the layer is still tracking (not arrived, lost or recalled). */
	public static boolean isTracked(CampaignFleetAPI fleet) {
		if (fleet == null) return false;
		for (Convoy c : all()) {
			if (c.fleet == fleet) return true;
		}
		return false;
	}

	/** Cargo value for escort sizing: marines weigh most, provisions least. */
	public static float cargoValue(float marines, float armaments, float fuel, float supplies) {
		return marines * 1f + armaments * 0.5f + fuel * 0.1f + supplies * 0.1f;
	}

	/** cargoValue of a load in AID_COMMODITIES order (a 4-long load carries no hulls). */
	public static float cargoValue(float[] load) {
		// null: an empty load - the hull port's own convoy is gated with none (ThreatAid.quoteAid, portPays; the NPE of 2026-10-31 evening)
		if (load == null) return 0f;
		return cargoValue(load[0], load[1], load[2], load[3]) + hullsIn(load) * 1f;
	}

	/** The ship hulls of a load: its 5th entry (AID_COMMODITIES), 0 for a reserve-goods load. */
	public static float hullsIn(float[] load) {
		return load != null && load.length > 4 ? Math.max(0f, load[4]) : 0f;
	}

	// ------------------------------------------------------------------
	// THE LEVERS (the user, 2026-10-28; ThreatIncursionIntel.levers): every hand
	// order moves a share of its source's spare, one lever a good - None 0, Med
	// half, Max all. No ask, no shortfall, no reference load.
	// ------------------------------------------------------------------

	/** The share of a source's spare a lever's tier moves: None 0, Med half, Max all. */
	public static float share(int tier) {
		return tier <= 0 ? 0f : tier == 1 ? 0.5f : 1f;
	}

	/** Whether every lever is at None: nothing to move, the order's buttons grey. */
	public static boolean allNone(int[] tiers) {
		if (tiers == null) return true;
		for (int t : tiers) if (t > 0) return false;
		return true;
	}

	/**
	 * THE DOOR SHUTS BOTH WAYS (the user, 2026-10-31: "if threat controls space then no convoys
	 * should leave"): a colony the Threat blockades (ThreatBlockade.penalty above 0 - the same live
	 * weighing as the door in, {@link #holdsOff}) sends nothing until its orbit is cleared: no hand
	 * order, no planner's convoy, no front run, no founding kit, no aid. Every dispatch refuses it
	 * and every donor pick passes it over, so the board's buttons grey with the reason
	 * ({@link #sealedNote}). An outpost has no market to blockade.
	 */
	public static boolean sealed(ThreatBases.Base donor) {
		return donor != null && donor.market != null && sealed(donor.market);
	}

	/** As above for a colony. */
	public static boolean sealed(MarketAPI donor) {
		return donor != null && ThreatBlockade.penalty(donor) > 0f;
	}

	/** " X's orbit is blockaded by the Threat." for every colony of the faction the door shuts, else "" - the tail of a disabled reason. */
	public static String sealedNote(String factionId) {
		if (factionId == null) return "";
		String out = "";
		for (MarketAPI m : ThreatReserves.marketsOf(factionId)) {
			if (sealed(m)) out += " " + m.getName() + "'s orbit is blockaded by the Threat.";
		}
		return out;
	}

	/**
	 * What a hand order may take of one reserve good at a colony: its stock above its floor
	 * (ThreatReserves.available) - and, on a world with a Threat army of its own, no more than
	 * its front spares ({@link #frontWorldSpare}: Arkoman, 2026-10-28, sent Haven all 945 of the
	 * arms its own stalled front was burning). 0 for ship hulls, which are no reserve good. THE PLAYER IS NEVER GATED (the user, 2026-10-31:
	 * "the player should be able to do whatever the fuck they want. if i want to transfer 300 marines
	 * from a world that is being overrun then i can do it. stop putting arbitrary restrictions in"):
	 * a player colony spares everything above its floor (playerReserveFloorFraction, 0), front or no
	 * front; the front cap is the NPC donors', whose orders nobody watches.
	 */
	public static float handSpare(MarketAPI donor, String commodityId) {
		if (donor == null || commodityId == null || Commodities.SHIPS.equals(commodityId)) return 0f;
		float spare = ThreatReserves.available(donor, commodityId);
		if (!donor.isPlayerOwned() && ThreatGroundFronts.hasFront(donor)) spare = Math.min(spare, frontWorldSpare(donor, commodityId));
		return Math.max(0f, spare);
	}

	/**
	 * A load of the colony's spare at the levers, AID_COMMODITIES order: each reserve good's
	 * {@link #handSpare} times its lever's {@link #share}, fitted to a player colony's own free
	 * hulls under the ledger (ThreatAidCapacity.fitLoad); then, with {@code ownHulls}, the Hulls
	 * lever's share of the whole units the colony's own free hulls spare above the convoy's own
	 * points (ThreatHulls.takeShare). {@code tiers} is 5 long (the colonies table's levers) or 2
	 * (the fronts table's: marines and arms).
	 */
	public static float[] leverLoad(MarketAPI donor, int[] tiers, boolean ownHulls) {
		float[] load = new float[ThreatReserves.AID_COMMODITIES.length];
		if (donor == null || tiers == null) return load;
		for (int i = 0; i < ThreatReserves.COMMODITIES.length && i < tiers.length; i++) {
			load[i] = (float) Math.floor(share(tiers[i]) * handSpare(donor, ThreatReserves.COMMODITIES[i]));
		}
		if (donor.isPlayerOwned() && !ThreatHulls.enabled()) { // freighters draw no hulls from the pool
			load = ThreatAidCapacity.fitLoad(ThreatAidCapacity.ownFreeFP(donor), load);
		}
		if (ownHulls && tiers.length > 4 && donor.isPlayerOwned() && ThreatHulls.enabled()) {
			load[4] = (float) Math.floor(share(tiers[4]) * hullUnitsSpared(donor, load));
		}
		return load;
	}

	/**
	 * Whole units of its own free hulls a player colony spares to a hull-moving convoy of
	 * {@code load} (AID_COMMODITIES order; its hull entry is scratch here and left 0): the free
	 * points less the convoy's own - ThreatAidCapacity.convoyPoints of the load WITH its hulls
	 * aboard, the escort and the freighters, 40 FP for a small one - by ThreatHulls.unitFP. The
	 * figure ThreatHulls.takeShare takes at sail, so the quote is the take. Until 2026-10-31 night
	 * the quote kept back the points of the load without its hulls - 0 for a hull-only convoy -
	 * and Arkoman at 137 FP quoted a unit the take (137 - 40 = 97) could not deliver: the convoy
	 * sailed empty, sail() expired it, and the board read "Stage Refused / No colony within convoy
	 * range can spare materiel for Haven" (log 555330, 741715).
	 */
	public static int hullUnitsSpared(MarketAPI donor, float[] load) {
		if (donor == null || load == null || load.length < 5 || !ThreatHulls.enabled()) return 0;
		float free = ThreatAidCapacity.ownFreeFP(donor);
		float unit = ThreatHulls.unitFP();
		load[4] = 0f;
		int units = (int) Math.floor(Math.max(0f, free - ThreatAidCapacity.convoyPoints(load)) / unit);
		// the hulls aboard are cargo the freighters are sized to: settle in a pass or two (the points only rise
		// with the hulls, so the units only fall)
		for (int i = 0; i < 4 && units > 0; i++) {
			load[4] = units;
			int can = (int) Math.floor(Math.max(0f, free - ThreatAidCapacity.convoyPoints(load)) / unit);
			if (can >= units) break;
			units = can;
		}
		load[4] = 0f;
		return Math.max(0, units);
	}

	/** Units of ship hulls at sea to the market (Convoy.ships), net of what the fleets have lost. */
	public static float inboundShips(String marketId) {
		float out = 0f;
		for (Convoy c : all()) {
			if (!marketId.equals(c.toMarketId)) continue;
			CargoAPI cargo = c.fleet != null && c.fleet.isAlive() ? c.fleet.getCargo() : null;
			out += cargo != null ? cargo.getCommodityQuantity(Commodities.SHIPS) : c.ships;
		}
		return out;
	}

	/** What a sailing carries, in ThreatReserves.COMMODITIES order: every fleet of a split one (Convoy.sailing), else the convoy's own load. */
	public static float[] carried(Convoy c) {
		if (c == null) return new float[ThreatReserves.COMMODITIES.length];
		if (c.sailing != null) return c.sailing.clone();
		return new float[] {c.marines, c.armaments, c.fuel, c.supplies};
	}

	// ------------------------------------------------------------------
	// the escort's voyage (2026-09-29: closed economy - an NPC escort is
	// paid like any other NPC fleet, and never sails free)
	// ------------------------------------------------------------------

	/**
	 * {fuel, supplies} one escort point's voyage of {@code ly} costs: the
	 * sortie rate (ThreatFleetOrders.sortieWants) - expeditionSuppliesPerPoint
	 * per FP_PER_RESPONSE_DIFFICULTY points, fuel for the distance.
	 */
	protected static float[] escortRate(float ly) {
		return threatinc.rules.ReachRules.voyageCost(1f, Math.max(0f, ly), ThreatIncConfig.expeditionFuelPerPointLY(),
				ThreatIncConfig.expeditionSuppliesPerPoint());
	}

	/** What the donor may spend on an escort above its base: a colony's spendable stock (ThreatReserves.spendable), an outpost's whole stockpile. */
	protected static float escortStock(ThreatBases.Base donor, String commodityId) {
		if (donor.isOutpost()) return ThreatReserves.stock(donor.id(), commodityId);
		return ThreatReserves.spendable(donor.market, commodityId);
	}

	/**
	 * What the donor may spend on a voyage and its base escort: a colony's
	 * stock above its floor (ThreatReserves.available - what its reach is read
	 * from, stockReachLY), an outpost's whole stockpile. The base escort was
	 * first paid from the spendable stock, which a donor ships as cargo, and
	 * its supplies decided whether anything sailed: a test's NPC sailings fell
	 * from 82 to 17, every refusal a donor with fuel to spare and no supplies
	 * above its floor (2026-10-01).
	 */
	protected static float voyageStock(ThreatBases.Base donor, String commodityId) {
		if (donor.isOutpost()) return ThreatReserves.stock(donor.id(), commodityId);
		return ThreatReserves.available(donor.market, commodityId);
	}

	/**
	 * Whether the donor pays the voyage of {@code ly}: the fuel
	 * {@link #baseEscort} points burn on it ({@link #haulFuel}), from its stock
	 * above the floor ({@link #voyageStock}), then from the fuel it ships
	 * ({@code fuelLoad}). It is the convoy's passage, burnt whatever escort
	 * sails with it; a donor that cannot pay it sends nothing
	 * ({@link #buildHulls}) - the user's rule, a supply fleet goes wherever its
	 * fuel takes it (2026-10-01).
	 */
	protected static boolean paysVoyage(ThreatBases.Base donor, float ly, float fuelLoad) {
		return paysVoyage(donor, ly, fuelLoad, baseEscort());
	}

	/** As above for a convoy of {@code fp} fleet points - the hulls it sails with ({@link #hullPoints}), not the base escort alone (2026-10-31 afternoon). */
	protected static boolean paysVoyage(ThreatBases.Base donor, float ly, float fuelLoad, float fp) {
		float bill = voyageFuel(fp, ly);
		return bill <= 0f || Math.max(voyageStock(donor, Commodities.FUEL), Math.max(0f, fuelLoad)) >= bill - 0.5f;
	}

	/**
	 * THE HULLS A CONVOY SAILS WITH, in fleet points, as {@link #buildHulls} sizes them: the escort,
	 * freighters to the cargo (a point per 60 units, 10 at least), tankers to the fuel (a point per
	 * 100, 5 at least), transports to the troops (a point per 40 marines, 10 at least; a front run's
	 * always). What its voyage is billed on since 2026-10-31 afternoon (the user, on a 2,365-marine
	 * convoy quoted 151 fuel against a 467 FP task force's 2,252 over the same 12 ly: "the
	 * difference is ridiculous") - until then the base escort's 30 FP, whatever sailed.
	 */
	public static float hullPoints(float[] ask, boolean frontRun, float escort) {
		float marines = at(ask, 0), arms = at(ask, 1), fuel = at(ask, 2), supplies = at(ask, 3);
		float cargoUnits = arms + fuel + supplies + hullsIn(ask);
		float freighterPts = Math.max(10f, cargoUnits / 60f);
		float tankerPts = fuel > 0f ? Math.max(5f, fuel / 100f) : 0f;
		float transportPts = marines > 0f || frontRun ? Math.max(10f, marines / 40f) : 0f;
		return Math.max(0f, escort) + freighterPts + tankerPts + transportPts;
	}

	/** A load's entry, 0 past its end (a front run's load is two long). */
	protected static float at(float[] load, int i) {
		return load != null && i < load.length ? Math.max(0f, load[i]) : 0f;
	}

	/** Fuel a convoy of {@code fp} fleet points burns over {@code ly}: the sortie rate (expeditionFuelPerPointLY a difficulty point a light-year), the voyage a task force pays. */
	public static float voyageFuel(float fp, float ly) {
		return threatinc.rules.ReachRules.voyageCost(Math.max(0f, fp), Math.max(0f, ly),
				ThreatIncConfig.expeditionFuelPerPointLY(), 0f)[0];
	}

	/** Supplies a convoy of {@code fp} fleet points of this faction eats on the voyage there and back (no stay), at the faction's measured rate (ThreatReach.suppliesPerFP) - its hold, paid at launch; 0 with fleet upkeep off. */
	public static float voyageHold(String factionId, float fp, float ly) {
		if (!ThreatIncConfig.fleetUpkeep()) return 0f;
		return ThreatReach.tripSupplies(factionId, fp, ThreatReach.daysAway(ly, true, 0f));
	}

	/** As above for the hulls actually built: their vanilla maintenance for the days there and back. */
	public static float voyageHold(CampaignFleetAPI fleet, float ly) {
		if (!ThreatIncConfig.fleetUpkeep() || fleet == null) return 0f;
		return ThreatFrontlines.maintenancePerMonth(fleet) * ThreatReach.daysAway(ly, true, 0f) / 30f;
	}

	/** The fleet points a convoy of {@code load} from {@code donor} over {@code ly} would sail with ({@link #hullPoints} at the escort the donor pays for, paidEscort) - what a quote or gate bills before the hulls exist. */
	public static float estimateFP(ThreatBases.Base donor, float[] load, float ly, boolean frontRun) {
		float want = ThreatIncConfig.convoyEscortFP() + escortForValue(load);
		float escort = donor != null ? paidEscort(donor, want, ly, at(load, 2), at(load, 3)) : want;
		return hullPoints(load, frontRun, escort);
	}

	/**
	 * The escort points the donor pays a voyage of {@code ly} for, at most
	 * {@code want}: the escort shrinks to what is paid, to none - a donor with
	 * no supplies to spare sends its convoy unescorted. Up to the base escort
	 * ({@link #baseEscort}) it is paid from the stock above the floor
	 * ({@link #voyageStock}), then from the fuel and supplies the convoy ships
	 * as cargo ({@code fuelLoad}, {@code suppliesLoad}); above the base from
	 * the spendable stock beside the cargo ({@link #escortStock}). The base
	 * escort's fuel is the voyage's ({@link #paysVoyage}), paid whatever sails.
	 * The player's convoys pay it as the NPCs' do (2026-10-31); their hulls
	 * stay the ledger's business.
	 */
	protected static float paidEscort(ThreatBases.Base donor, float want, float ly, float fuelLoad,
			float suppliesLoad) {
		if (want <= 0f) return 0f;
		float[] rate = escortRate(ly);
		float base = Math.min(want, baseEscort());
		float fp = want;
		if (rate[0] > 0f) fp = Math.min(fp, payable(donor, Commodities.FUEL, base, rate[0], fuelLoad));
		if (rate[1] > 0f) fp = Math.min(fp, payable(donor, Commodities.SUPPLIES, base, rate[1], suppliesLoad));
		return Math.max(0f, fp);
	}

	/** The escort points one commodity pays for at {@code rate} a point: the base from the stock above the floor and the cargo, the rest from the spendable stock beside the cargo and the base's bill. */
	protected static float payable(ThreatBases.Base donor, String commodityId, float base, float rate, float load) {
		load = Math.max(0f, load);
		float beside = Math.max(0f, voyageStock(donor, commodityId) - load);
		float baseBill = base * rate;
		if (beside + load < baseBill) return (beside + load) / rate;
		float extra = escortStock(donor, commodityId) - load - Math.min(baseBill, beside);
		return base + Math.max(0f, extra) / rate;
	}

	/**
	 * Draws a convoy's voyage and its escort of {@code escort} points from the
	 * donor and records them on the fleet (ThreatReturns.provision), so the
	 * return re-banks its hulls at what survived: the voyage's fuel
	 * ({@link #paysVoyage}) and the base escort's supplies from the stock above
	 * the floor beside the cargo, the cargo ({@code load}) for the rest; the
	 * escort above the base from the spendable stock beside the cargo
	 * (paidEscort). Call after the hulls are final: the launch strength is
	 * read here. Returns {fuel, supplies} burnt from the cargo, which does not
	 * sail.
	 */
	protected static float[] payEscort(CampaignFleetAPI fleet, ThreatBases.Base donor, float escort, float ly,
			float[] load) {
		float[] rate = escortRate(ly);
		float base = baseEscort();
		float over = Math.max(0f, escort - base);
		float[] burnt = new float[2];
		// the voyage's fuel on the hulls that sail - escort, freighters, tankers and transports (2026-10-31
		// afternoon; the base escort's alone until then), or nothing sails: the pre-build gate (paysVoyage
		// on hullPoints) read the ask, the hulls built can run over it
		float voyage = voyageFuel(fleet.getFleetPoints(), ly);
		if (voyage > 0f && Math.max(voyageStock(donor, Commodities.FUEL), at(load, 2)) < voyage - 0.5f) return null;
		float fuel = payEscortPart(donor, Commodities.FUEL, voyage, 0f, at(load, 2), burnt, 0);
		// the escort's deposit as before, and the hulls' maintenance for the days there and back (the hold a
		// task force carries, voyageHold) - paid as far as the donor's stock and the supplies cargo go: a
		// convoy burns nothing in flight (ThreatUpkeep.charge skips it), so a short hold holds nothing up
		float supplies = payEscortPart(donor, Commodities.SUPPLIES, Math.min(escort, base) * rate[1] + voyageHold(fleet, ly),
				over * rate[1], at(load, 3), burnt, 1);
		// freighters draw no hulls from the faction's pool (ThreatHulls; hw30: supply fleets held
		// more than the pool had and no warship could sail)
		fleet.getMemoryWithoutUpdate().set(ThreatReturns.MEM_NO_HULLS, true);
		ThreatReturns.provision(fleet, donor.id(), fuel, supplies);
		return burnt;
	}

	/**
	 * One commodity of an escort's voyage: the base's {@code baseBill} from
	 * the stock above the floor beside the cargo, then the cargo (into
	 * {@code burnt[k]}); the {@code extraBill} from the spendable stock beside
	 * the cargo. Returns the whole drawn.
	 */
	protected static float payEscortPart(ThreatBases.Base donor, String commodityId, float baseBill, float extraBill,
			float load, float[] burnt, int k) {
		float drawn = 0f;
		if (baseBill > 0f) {
			drawn = drawVoyage(donor, commodityId,
					Math.min(baseBill, Math.max(0f, voyageStock(donor, commodityId) - load)));
			if (drawn < baseBill && load > 0f) {
				burnt[k] = ThreatReserves.draw(donor.id(), commodityId, Math.min(baseBill - drawn, load));
				drawn += burnt[k];
			}
		}
		if (extraBill > 0f) {
			drawn += drawEscort(donor, commodityId,
					Math.min(extraBill, Math.max(0f, escortStock(donor, commodityId) - load)));
		}
		return drawn;
	}

	// ------------------------------------------------------------------
	// reach and hauls (2026-10-01, the user's call: no fuel radius - a supply
	// fleet goes wherever its fuel pays for)
	// ------------------------------------------------------------------

	/** The base escort (convoyEscortFP): what a convoy sails with when its donor's supplies pay for it, and whose fuel every voyage burns (haulFuel). */
	public static float baseEscort() {
		return Math.max(0f, ThreatIncConfig.convoyEscortFP());
	}

	/** Fuel a voyage of {@code ly} burns, the base escort's at escortRate, whatever escort sails: what any sailing that far costs at least. */
	public static float haulFuel(float ly) {
		return baseEscort() * escortRate(ly)[0];
	}

	/**
	 * {fuel, supplies} a convoy of {@code load} (COMMODITIES order, hulls after) from
	 * {@code donor} over {@code ly} draws beside its cargo ({@link #payEscort}): the voyage's
	 * fuel whatever sails ({@link #haulFuel}) and the value escort's above it, and the supplies
	 * of the escort the donor pays for ({@link #paidEscort}). What a hand order's prompt quotes
	 * (ThreatFactionView.addTakesLine, 2026-10-31).
	 */
	public static float[] voyageBill(ThreatBases.Base donor, float[] load, float ly) {
		return voyageBill(donor, load, ly, false);
	}

	/** As above; a front run's hulls carry transports whatever the load ({@code frontRun}). Since 2026-10-31 afternoon the bill is the hulls' ({@link #hullPoints}): their voyage fuel, the escort's deposit and their maintenance there and back ({@link #voyageHold}). */
	public static float[] voyageBill(ThreatBases.Base donor, float[] load, float ly, boolean frontRun) {
		if (donor == null || load == null) return new float[] {0f, 0f};
		float[] rate = escortRate(ly);
		float want = ThreatIncConfig.convoyEscortFP() + escortForValue(load);
		float escort = paidEscort(donor, want, ly, at(load, 2), at(load, 3));
		float fp = hullPoints(load, frontRun, escort);
		return new float[] {voyageFuel(fp, ly), escort * rate[1] + voyageHold(donor.factionId(), fp, ly)};
	}

	/** Whether the donor's fuel above its floor, or the fuel in the load, pays a convoy's voyage of {@code ly} on the hulls the load takes ({@link #paysVoyage}, {@link #estimateFP}): a hand order's donor rule, the player's too (2026-10-31). */
	public static boolean canPayVoyage(ThreatBases.Base donor, float[] load, float ly) {
		return donor != null && paysVoyage(donor, ly, at(load, 2), estimateFP(donor, load, ly, false));
	}

	/** "Haven has 120 fuel above its floor; the voyage to Ogre takes 216." - why a hand order's donor sends nothing. */
	public static String voyageShortText(ThreatBases.Base donor, float[] load, float ly, boolean frontRun, String toName) {
		return donor.name() + " has " + Misc.getWithDGS((int) Math.max(0f, voyageStock(donor, Commodities.FUEL)))
				+ " fuel above its floor; the voyage to " + toName + " takes "
				+ Misc.getWithDGS((int) Math.ceil(voyageFuel(estimateFP(donor, load, ly, frontRun), ly))) + ".";
	}

	/**
	 * Fuel a unit of a commodity pooled across {@code ly} burns: as if it
	 * sailed in reference loads ({@link #capacityFor}), each paying its
	 * voyage. A pool takes a donor's stock aboard elsewhere without a
	 * convoy - a siege's donors, a hunt's, a garrison's upkeep, a founding, a
	 * fleet's ordnance - so it pays the passage here, in proportion: a day's
	 * upkeep pays a day's share of it.
	 */
	public static float haulPerUnit(String commodityId, float ly) {
		return threatinc.rules.ReachRules.haulPerUnit(haulFuel(ly), capacityFor(commodityId));
	}

	/** The haul rate for stock pooled from {@code donor} to a pool at {@code to}: none within a system, none for the player's (any range, as before). */
	public static float haulRate(MarketAPI donor, MarketAPI to, String commodityId) {
		if (to == null || to.getStarSystem() == null) return 0f;
		return haulRate(donor, to.getStarSystem().getLocation(), commodityId);
	}

	/** As above to a hyperspace location: a fleet's supply line (ThreatGroundFronts.payOrdnance). */
	public static float haulRate(MarketAPI donor, Vector2f at, String commodityId) {
		if (donor == null || at == null || donor.getStarSystem() == null || donor.isPlayerOwned()) return 0f;
		return haulPerUnit(commodityId, Misc.getDistanceLY(donor.getStarSystem().getLocation(), at));
	}

	/**
	 * Of {@code have} a donor holds for a pool, what arrives paid for at
	 * {@code perUnit} (haulRate): fuel pays its own passage out of the load;
	 * anything else as much as {@code fuelHave} pays for.
	 */
	public static float netOfHaul(String commodityId, float have, float fuelHave, float perUnit) {
		return threatinc.rules.ReachRules.netOfHaul(Commodities.FUEL.equals(commodityId), have, fuelHave, perUnit);
	}

	/** Burns the haul of {@code amount} pooled from {@code donor} (its fuel above the floor); call before the draw, with the amount netOfHaul allowed. */
	public static void payHaul(MarketAPI donor, float amount, float perUnit) {
		if (donor == null || amount <= 0f || perUnit <= 0f) return;
		ThreatReserves.drawAbove(donor, Commodities.FUEL, amount * perUnit);
	}

	protected static float drawEscort(ThreatBases.Base donor, String commodityId, float amount) {
		if (amount <= 0f) return 0f;
		if (donor.isOutpost()) return ThreatReserves.draw(donor.id(), commodityId, amount);
		return ThreatReserves.drawSpendable(donor.market, commodityId, amount);
	}

	/** Takes up to {@code amount} of {@link #voyageStock}; returns what was taken. */
	protected static float drawVoyage(ThreatBases.Base donor, String commodityId, float amount) {
		if (amount <= 0f) return 0f;
		if (donor.isOutpost()) return ThreatReserves.draw(donor.id(), commodityId, amount);
		return ThreatReserves.drawAbove(donor.market, commodityId, amount);
	}

	/** Donors whose unpaid base escort was logged, and when: one line a donor a month. */
	protected static final Map<String, Long> HELD_LOGGED = new HashMap<String, Long>();

	/** Logs a sailing whose donor cannot pay its voyage (paysVoyage): its fuel above the floor against the bill. */
	protected static void logHeld(ThreatBases.Base from, float ly, float fp) {
		Long last = HELD_LOGGED.get(from.id());
		if (last != null && Global.getSector().getClock().getElapsedDaysSince(last) < 30f) return;
		HELD_LOGGED.put(from.id(), Global.getSector().getClock().getTimestamp());
		ThreatIncConfig.log("Convoy held: " + from.name() + " cannot pay a " + Math.round(ly) + " ly voyage of "
				+ Math.round(fp) + " FP (fuel " + Math.round(voyageStock(from, Commodities.FUEL)) + " of "
				+ Math.round(voyageFuel(fp, ly)) + ")");
	}

	/** A convoy that never sailed: its escort's voyage back to the donor in full. */
	protected static void refundEscort(CampaignFleetAPI fleet, ThreatBases.Base donor) {
		if (fleet == null || donor == null) return;
		com.fs.starfarer.api.campaign.rules.MemoryAPI mem = fleet.getMemoryWithoutUpdate();
		ThreatBases.deposit(donor, Commodities.FUEL, mem.getFloat(ThreatReturns.MEM_FUEL));
		ThreatBases.deposit(donor, Commodities.SUPPLIES, mem.getFloat(ThreatReturns.MEM_SUPPLIES));
		mem.unset(ThreatReturns.MEM_FUEL);
		mem.unset(ThreatReturns.MEM_SUPPLIES);
	}

	/**
	 * Cargo still at sea to this base, in ThreatReserves.COMMODITIES order:
	 * every logistics convoy bound for it that has not landed, read off the
	 * fleet's hold (what a fight left aboard) while it is alive. The planners
	 * size the next sailing to the shortfall net of this, so several convoys
	 * can sail to one base at once without over-shipping (2026-09-29: one
	 * convoy per base at a time made a staging target of tens of thousands a
	 * queue of sequential round trips).
	 */
	protected static float[] inbound(String marketId) {
		return inbound(marketId, false);
	}

	/** As {@link #inbound(String)}; with {@code landing} only convoys not held off by a blockade (waitSinceTimestamp, the blockade door) - what will actually land. */
	protected static float[] inbound(String marketId, boolean landing) {
		float[] out = new float[ThreatReserves.COMMODITIES.length];
		if (marketId == null) return out;
		for (Convoy c : all()) {
			if (c.isFrontRun() || !marketId.equals(c.toMarketId)) continue;
			if (landing && c.waitSinceTimestamp != 0L) continue;
			CargoAPI cargo = c.fleet != null && c.fleet.isAlive() ? c.fleet.getCargo() : null;
			out[0] += cargo != null ? cargo.getMarines() : c.marines;
			out[1] += cargo != null ? cargo.getCommodityQuantity(Commodities.HAND_WEAPONS) : c.armaments;
			out[2] += cargo != null ? cargo.getCommodityQuantity(Commodities.FUEL) : c.fuel;
			out[3] += cargo != null ? cargo.getCommodityQuantity(Commodities.SUPPLIES) : c.supplies;
		}
		return out;
	}

	// ------------------------------------------------------------------
	// logistics AI (slow tick)
	// ------------------------------------------------------------------

	/**
	 * A STAGING BASE is the military world a siege sails from: the faction's
	 * nearest base in expedition range of a live hive (the same pick the
	 * Siege button makes, ThreatFleetOrders.pickBase). Returns the nearest
	 * hive this world is the staging base for, or null - a military world
	 * that is in range of hives but never the nearest base for any is not a
	 * staging base, it is a donor. Before 2026-09-05 every military world in
	 * range of any hive counted, so with one hive cluster all five of the
	 * player's colonies were "staging", all wanted 4,700 marines, nobody had
	 * spare, and nothing ever concentrated anywhere. The player's base stages
	 * for the nearest hive the PLAYER HAS FOUND, at any range (the Siege
	 * button has none for the player): until 2026-09-05 evening it stocked
	 * for the nearest hive full stop, and the board named a system the
	 * player could not find on the map.
	 */
	public static StarSystemAPI stagingHive(MarketAPI base) {
		if (base == null || base.getStarSystem() == null || base.getFaction() == null) return null;
		if (!IncursionManager.isBase(base)) return null;
		// a war council play names the system (ThreatPlays): every reader agrees,
		// the swarm's pressure read among them - staging telegraphs, decoy or not
		PlayStaging play = playStagingOf(base);
		if (play != null) {
			StarSystemAPI named = ThreatScoutRoute.systemById(play.systemId);
			if (named != null) return named;
		}
		boolean player = base.isPlayerOwned();
		boolean debug = ThreatIncConfig.debugMode();
		float range = player ? Float.MAX_VALUE : IncursionManager.expeditionRangeLY(base);
		StarSystemAPI best = null;
		float bestDist = Float.MAX_VALUE;
		for (String systemId : new ArrayList<String>(ThreatIncData.colonyMarkets().keySet())) {
			if (ThreatIncData.getLiveColonyMarkets(systemId).isEmpty()) continue;
			if (player && !debug && !ThreatIncData.discoveredSystems().contains(systemId)) continue;
			if (!player && !ThreatScouts.sectorKnows(systemId)) continue;
			StarSystemAPI system = ThreatScoutRoute.systemById(systemId);
			if (system == null) continue;
			float d = Misc.getDistanceLY(base.getStarSystem().getLocation(), system.getLocation());
			if (d > range || d >= bestDist) continue;
			if (ThreatFleetOrders.pickBase(base.getFaction(), system.getLocation()) != base) continue;
			bestDist = d;
			best = system;
		}
		return best;
	}

	/**
	 * How far a market's stock reaches another market: as far as its fuel
	 * above the floor pays a convoy's voyage ({@link #haulFuel}) - the
	 * donor rule of the staging planner, relief, relays and every pool
	 * (IncursionManager.marketsReaching). No radius: until 2026-10-01 it was
	 * the larger of convoyRangeLY (15 ly) and the market's fuel radius
	 * (strikeLYPerFuel x the fuel its fleets could carry), which nothing paid
	 * for; the user abolished it - a supply fleet goes wherever its fuel
	 * takes it. The player's at any range.
	 */
	public static float stockReachLY(MarketAPI donor) {
		if (donor == null) return 0f;
		if (donor.getFaction() != null && donor.getFaction().isPlayerFaction()) return Float.MAX_VALUE;
		float perLY = haulFuel(1f);
		return perLY > 0f ? ThreatReserves.available(donor, Commodities.FUEL) / perLY : Float.MAX_VALUE;
	}

	/**
	 * The faction's nearest staging base this colony's stock reaches
	 * ({@link #stockReachLY}; not itself), or null. The player's colonies feed
	 * a base at any range (2026-09-05 evening: Diggers, a fuel world 20 ly
	 * out, showed a dash while the Supplies button could sail from it -
	 * "distance costs time, never permission" holds for the planner too).
	 */
	public static MarketAPI stagingBaseFor(MarketAPI colony) {
		if (colony == null || colony.getStarSystem() == null || colony.getFaction() == null) return null;
		// as far as its fuel pays the voyage (run 9: the flat convoyRangeLY kept
		// Hegemony's marines circling its core worlds while its forward staging
		// base got two convoys in three years)
		float range = stockReachLY(colony);
		MarketAPI best = null;
		float bestDist = Float.MAX_VALUE;
		for (MarketAPI m : ThreatReserves.marketsOf(colony.getFaction().getId())) {
			if (m == colony || m.getStarSystem() == null) continue;
			float d = Misc.getDistanceLY(colony.getStarSystem().getLocation(),
					m.getStarSystem().getLocation());
			if (d > range || d >= bestDist) continue;
			if (stagingHive(m) == null) continue;
			bestDist = d;
			best = m;
		}
		return best;
	}

	/**
	 * Target stock of each reserve commodity at a staging base, in
	 * ThreatReserves.COMMODITIES order: what the siege the Siege button would
	 * launch from here against its hive draws (IncursionManager.siegeWants -
	 * the same figures the button and its prompt show), or a hunting force's
	 * while that siege is past the faction's means ({@link #siegeStock}), times
	 * stagingTargetMult. All zeros for a world that is not a staging base.
	 * Memoised per base for a day: each call is a
	 * stagingHive sweep plus a full siegeSizes, and the planner asks for a
	 * donor's (through ThreatReserves.stagingBank, per donor per commodity
	 * per base) and the board for a colony's (per commodity) many times over
	 * in one tick or render. The memo empties after a day, on every
	 * war board render and on game load ({@link #forgetStagingTargets}): a
	 * player base's target follows its free fleet points, which a board order
	 * changes with the clock stopped. A RELAY's target is added on top
	 * ({@link #relayTargets}): the stock it passes on to a staging base its
	 * donors cannot reach.
	 */
	public static float[] stagingTargets(MarketAPI base) {
		return withVoyage(base, bankTargets(base));
	}

	/**
	 * What the base keeps banked for sieges, its own and those it relays for:
	 * {@link #stagingTargets} without a garrison voyage's want. The staging bank
	 * (ThreatReserves.stagingBank) - a voyage's stock must stay spendable, as
	 * the voyage draws only that.
	 */
	public static float[] bankTargets(MarketAPI base) {
		float[] wants = siegeStock(base);
		float[] relay = relayTargets(base);
		for (int i = 0; i < wants.length; i++) wants[i] += relay[i];
		return wants;
	}

	/**
	 * The targets {@code bank} raised to what a garrison's voyage from the base
	 * waits on (ThreatFrontlines.garrisonWants, 2026-09-29): the voyage's fuel
	 * and supplies above the stock a voyage never draws (ThreatReserves.spendable's
	 * keep), so the stock convoys bring is stock the voyage can spend.
	 */
	protected static float[] withVoyage(MarketAPI base, float[] bank) {
		if (base == null || base.isPlayerOwned()) return bank;
		float[] voyage = ThreatFrontlines.garrisonWants(base);
		String[] cs = {Commodities.FUEL, Commodities.SUPPLIES};
		for (int k = 0; k < cs.length; k++) {
			int i = ThreatAid.index(cs[k]);
			if (i < 0 || voyage[k] <= 0f) continue;
			float keep = Math.max(ThreatReserves.floor(base, cs[k]),
					ThreatReserves.monthsBasis(base, cs[k]) * ThreatIncConfig.donorKeepFraction() + bank[i]);
			bank[i] = Math.max(bank[i], keep + voyage[k]);
		}
		return bank;
	}

	/** One commodity of {@link #bankTargets}. */
	public static float bankTarget(MarketAPI base, String commodityId) {
		int i = ThreatAid.index(commodityId);
		return i >= 0 ? bankTargets(base)[i] : 0f;
	}

	/** A market's own targets, relays aside: its siege's stock, raised to any garrison voyage's want - what a relay plan weighs a market's need and keep by. */
	protected static float[] ownWants(MarketAPI m) {
		return withVoyage(m, siegeStock(m));
	}

	/** Drops the day's memos when a day has passed since they were drawn. */
	protected static void ageTargetsMemo() {
		long now = Global.getSector().getClock().getTimestamp();
		// a day's memo: rebuilt at every clock instant, the half-day reserve poll
		// re-sized every staging base's siege on every pass (rc1 review)
		float age = targetsMemoStamp == Long.MIN_VALUE ? Float.MAX_VALUE
				: Global.getSector().getClock().getElapsedDaysSince(targetsMemoStamp);
		if (age < 0f || age >= 1f) {
			targetsMemo.clear();
			WANTS_MEMO.clear();
			huntStaged.clear();
			relayMemo.clear();
			targetsMemoStamp = now;
		}
	}

	/**
	 * {@link #stagingTargets} for the base's own siege alone, relays aside: what
	 * the siege from here draws, times stagingTargetMult - or, while the faction
	 * cannot pay for that siege ({@link #siegeFundable}), what a hunting force
	 * from here against the same hive draws (ThreatSoftening.stagingWants,
	 * 2026-09-29). Staged for Pelephanar's siege, weighed on 14,288 FP of
	 * system swarms, Hegemony's staging bases and relays banked 100-560k fuel
	 * against a faction total of 59.6k: none of it was ever spendable, and the
	 * hunts that would have thinned the system went unpaid. Once hunts thin it enough the siege fits and the
	 * target returns to it; relays follow either way (ownWants). The verdict holds
	 * until it is clearly wrong ({@link #HUNT_VERDICTS}).
	 */
	protected static float[] siegeStock(MarketAPI base) {
		if (base == null) return new float[] {0f, 0f, 0f, 0f};
		ageTargetsMemo();
		float[] memo = targetsMemo.get(base.getId());
		if (memo != null) return memo.clone();
		float[] wants;
		Map<String, String> verdicts = ThreatIncData.map(HUNT_VERDICTS);
		// a play's staging: what its own expedition draws, priced when the play
		// named the base - no siege of the swarm's size, no hunt verdict
		List<PlayStaging> plays = playStagingsOf(base);
		// a commitment no hammer re-staged within stagingCommitDays lapses (S1): the marines are the faction's again
		for (java.util.Iterator<PlayStaging> it = plays.iterator(); it.hasNext();) {
			PlayStaging s = it.next();
			if (s.committed && ThreatPosture.today() - s.commitDay > Math.max(1f, ThreatIncConfig.stagingCommitDays())) {
				playStaging().remove(base.getId() + "#commit");
				it.remove();
				ThreatIncConfig.log("Staging: " + base.getName() + "'s commitment lapsed after " + (int) ThreatIncConfig.stagingCommitDays() + " d with no hammer staged there");
			}
		}
		boolean anyPlay = false;
		for (PlayStaging play : plays) anyPlay |= play.wants != null;
		if (anyPlay) {
			// every play staging here, its own faction's and its guests' (allied staging), summed: each siege draws its own
			verdicts.remove(base.getId());
			wants = new float[ThreatReserves.COMMODITIES.length];
			float mult = ThreatIncConfig.stagingTargetMult();
			for (PlayStaging play : plays) {
				if (play.wants == null) continue;
				// a navy's funded mission states its own margin and keep (stageForNavy)
				float by = play.playId != null && play.playId.startsWith("grand:") && ThreatIncConfig.navySavesThenSends() ? 1f : mult;
				for (int i = 0; i < wants.length && i < play.wants.length; i++) wants[i] += play.wants[i] * by;
			}
			targetsMemo.put(base.getId(), wants.clone());
			return wants;
		}
		StarSystemAPI hive = stagingHive(base);
		if (hive == null) {
			wants = new float[] {0f, 0f, 0f, 0f};
			verdicts.remove(base.getId());
		} else {
			wants = IncursionManager.siegeWants(base, base.getFaction(), hive);
			// the player orders their own sieges; only an NPC base stages for its hunt
			if (!base.isPlayerOwned()) {
				float[] have = fundingInReach(base);
				// hysteresis: a base staging for a hunt goes back to its siege only
				// with headroom, one staging for its siege drops it only once it no
				// longer fits at all
				boolean wasHunt = hive.getId().equals(verdicts.get(base.getId()));
				// what cheaper sieges the faction funds first out of the same network
				float[] committed = committedBefore(base, wants);
				for (int i = 0; i < have.length; i++) have[i] = Math.max(0f, have[i] - committed[i]);
				// ONLY THE NAVY'S MUSTER BASE STOCKS FOR A MISSION (the user, 2026-12-15: "what is the point of staging if
				// they dont move any resources to the staging colony"): under the navy rule no NPC base launches a siege of
				// its own (IncursionManager.launchPlanned), yet every base nearest some hive banked that siege's 40-75k of
				// fuel x1.5 and gave its convoys only what was above it - hw364c, the Hegemony's 138k of fuel sat 18-31k on
				// five bases while its muster read 19k. Such a base now stocks a hunting force's needs, as one whose siege
				// is past the faction's means does, and the rest goes to the muster (stageForPlay's wants)
				boolean navy = ThreatIncConfig.navyStagesAlone() && ThreatIncConfig.npcGrandFleet() && ThreatIncConfig.npcNavyDoctrine();
				// SAVE, THEN SEND (the user, 2026-12-15: "i would rather colonies dont constantly send to staging"): no base
				// stocks anything until its navy's mission is funded (ThreatGrandFleets.musterSaving, stageForNavy)
				if (navy && ThreatIncConfig.navySavesThenSends()) {
					verdicts.remove(base.getId());
					wants = new float[] {0f, 0f, 0f, 0f};
					targetsMemo.put(base.getId(), wants.clone());
					return wants;
				}
				boolean fits = !navy && siegeFundable(wants, have, wasHunt ? SIEGE_RETURN_SHARE : 1f);
				if (fits) verdicts.remove(base.getId());
				else verdicts.put(base.getId(), hive.getId());
				int fuel = ThreatAid.index(Commodities.FUEL), supplies = ThreatAid.index(Commodities.SUPPLIES);
				ThreatIncConfig.logOnChange("staging:" + base.getId(), fits ? "siege" : navy ? "navy" : "hunt", "Staging: "
						+ base.getName() + " stocks for " + (fits ? "its siege of " : "a hunting force against ")
						+ hive.getName() + (navy ? " (the navy's muster base stocks the mission)" : "")
						+ " - the siege wants " + (int) wants[fuel] + " fuel, " + (int) wants[supplies]
						+ " supplies; in reach with " + (int) ThreatIncConfig.stagingHorizonMonths()
						+ " months' banking: " + (int) have[fuel] + " fuel, " + (int) have[supplies] + " supplies");
				if (!fits) {
					wants = ThreatSoftening.stagingWants(base, hive);
					huntStaged.add(base.getId());
				}
			}
			float mult = ThreatIncConfig.stagingTargetMult();
			for (int i = 0; i < wants.length; i++) wants[i] *= mult;
		}
		targetsMemo.put(base.getId(), wants.clone());
		return wants;
	}

	/**
	 * The funding the faction's cheaper siege stagers claim out of the same
	 * stock network as {@code base}, COMMODITIES order: each staging base read
	 * its siege against the whole network's stock and banking alone, so a
	 * dozen bases all staged for sieges on one pool, none ever reached its
	 * target, and the fuel they held back starved the hunts (2026-09-29,
	 * ti-h9b: 1,148 postponements in 40 months, the median pool 23% of need).
	 * Now the faction funds its sieges cheapest first: a base's siege fits only
	 * in what its network holds after every cheaper one that fits. Cheaper
	 * sieges are read at their own verdicts (siegeStock, memoised a day); a
	 * base reached while its own verdict is being read counts nothing.
	 */
	protected static float[] committedBefore(MarketAPI base, float[] wants) {
		float[] out = new float[ThreatReserves.COMMODITIES.length];
		if (base == null || base.getFaction() == null || ALLOCATING.contains(base.getId())) return out;
		int fuel = ThreatAid.index(Commodities.FUEL);
		ALLOCATING.add(base.getId());
		try {
			for (MarketAPI m : stockNetwork(base)) {
				if (m == base || m.isPlayerOwned() || ALLOCATING.contains(m.getId())) continue;
				StarSystemAPI hive = stagingHive(m);
				if (hive == null) continue;
				PlayStaging play = playStagingOf(m);
				float[] w = play != null && play.wants != null ? play.wants : WANTS_MEMO.get(m.getId());
				if (w == null) {
					w = IncursionManager.siegeWants(m, m.getFaction(), hive);
					WANTS_MEMO.put(m.getId(), w);
				}
				// cheaper first; an equal want goes by id so two bases never both yield
				if (w[fuel] > wants[fuel] || (w[fuel] == wants[fuel] && m.getId().compareTo(base.getId()) >= 0)) continue;
				// its own verdict (memoised): a siege staged for, not a hunt
				if (stagesForHunt(m)) continue;
				for (int i = 0; i < out.length; i++) out[i] += w[i];
			}
		} finally {
			ALLOCATING.remove(base.getId());
		}
		return out;
	}

	/** Bases whose siege verdict is being read (committedBefore): the walk never re-enters one. */
	private static final java.util.Set<String> ALLOCATING = new java.util.HashSet<String>();
	/** A day's siegeWants by staging base id (committedBefore); emptied with targetsMemo. */
	private static final Map<String, float[]> WANTS_MEMO = new HashMap<String, float[]>();

	/**
	 * Whether the base stages for a hunting force, its siege being past what
	 * the faction can pay for ({@link #siegeStock}): its staging bank is then
	 * any hunt's in reach, not only one in its own staging hive
	 * (ThreatSoftening.huntSpendable).
	 */
	public static boolean stagesForHunt(MarketAPI base) {
		if (base == null) return false;
		// fills the day's memo, and this set with it
		siegeStock(base);
		return huntStaged.contains(base.getId());
	}

	/**
	 * Persistent: staging base id -> the hive whose hunt it stages for, while
	 * its siege there is past the faction's means ({@link #siegeStock}). Epsilon
	 * Mengryla I Forward Base, its siege needing 115-136k fuel against 117-120k
	 * in reach, flipped between the two four times in one run, and each flip
	 * turned its convoys around.
	 */
	protected static final String HUNT_VERDICTS = "threatinc_huntStagingVerdicts";
	/** The share of the funding in reach a siege may need for a base staging for a hunt to go back to it. */
	protected static final float SIEGE_RETURN_SHARE = 0.8f;

	/**
	 * Whether a siege's fuel and supplies ({@code wants}, COMMODITIES order) fit
	 * in {@code have} ({@link #fundingInReach}). Marines and armaments are not
	 * weighed: they are not what a hunt spends.
	 */
	protected static boolean siegeFundable(float[] wants, float[] have) {
		return siegeFundable(wants, have, 1f);
	}

	/** As above, the siege needing at most {@code share} of each. */
	protected static boolean siegeFundable(float[] wants, float[] have, float share) {
		String[] cs = {Commodities.FUEL, Commodities.SUPPLIES};
		for (String c : cs) {
			int i = ThreatAid.index(c);
			if (i >= 0 && wants[i] > have[i] * share) return false;
		}
		return true;
	}

	/**
	 * What the faction can bring to the base within stagingHorizonMonths, in
	 * COMMODITIES order: the stock of every market in its convoy network
	 * ({@link #stockNetwork}) plus that many months of what each banks
	 * (ThreatReserves.accrualPer30).
	 */
	protected static float[] fundingInReach(MarketAPI base) {
		float[] out = new float[ThreatReserves.COMMODITIES.length];
		float months = Math.max(0f, ThreatIncConfig.stagingHorizonMonths());
		for (MarketAPI m : stockNetwork(base)) {
			for (int i = 0; i < out.length; i++) {
				String c = ThreatReserves.COMMODITIES[i];
				out[i] += ThreatReserves.stock(m.getId(), c) + ThreatReserves.accrualPer30(m, c) * months;
			}
		}
		return out;
	}

	/**
	 * The base and every market of its faction whose stock can reach it by
	 * convoy, directly (IncursionManager.marketsReaching) or passed on through
	 * others - the reach relays give it ({@link #relayPlan}).
	 */
	protected static List<MarketAPI> stockNetwork(MarketAPI base) {
		List<MarketAPI> out = new ArrayList<MarketAPI>();
		if (base == null || base.getFaction() == null) return out;
		java.util.Set<String> seen = new java.util.HashSet<String>();
		out.add(base);
		seen.add(base.getId());
		// each market joins once, from the faction's finite list: the walk ends
		for (int k = 0; k < out.size(); k++) {
			for (MarketAPI m : IncursionManager.marketsReaching(base.getFaction(), out.get(k))) {
				if (seen.add(m.getId())) out.add(m);
			}
		}
		return out;
	}

	/** One commodity of {@link #stagingTargets}. */
	public static float stagingTarget(MarketAPI base, String commodityId) {
		int i = ThreatAid.index(commodityId);
		return i >= 0 ? stagingTargets(base)[i] : 0f;
	}

	/** {@link #siegeStock} by market id, good for a day from targetsMemoStamp. */
	private static final Map<String, float[]> targetsMemo = new HashMap<String, float[]>();
	/** Ids of the bases whose memoised {@link #siegeStock} is a hunting force's ({@link #stagesForHunt}); emptied with targetsMemo. */
	private static final java.util.Set<String> huntStaged = new java.util.HashSet<String>();
	private static long targetsMemoStamp = Long.MIN_VALUE;

	/** Drops the stagingTargets memos; the faction view calls it as it renders, so a board order's effect shows on the same paused frame. */
	public static void forgetStagingTargets() {
		targetsMemo.clear();
		huntStaged.clear();
		relayMemo.clear();
	}

	// ------------------------------------------------------------------
	// a war council play's staging (ThreatPlays, docs/war-council.md section 16)
	// ------------------------------------------------------------------

	public static final String KEY_PLAY_STAGING = "threatinc_playStaging";

	/** A base a play stages: the system it names (the target, or a decoy) and what its expedition draws, COMMODITIES order. */
	public static class PlayStaging {
		public String playId;
		public String systemId;
		public float[] wants;
		/** The play's faction (null in saves before 2026-10-19: the base's own). */
		public String factionId;
		/** The base staged (null in saves before 2026-10-19: the map key). */
		public String baseId;
		/** S1 (2026-10-19): the play ended but the base keeps staging for its landing (key base#commit) - cleared when a siege sails from the base or stagingCommitDays pass. */
		public boolean committed;
		/** The day the commitment was made (committed). */
		public float commitDay;
	}

	/** Base market id -> its play's staging. Saved. */
	public static Map<String, PlayStaging> playStaging() {
		return ThreatIncData.map(KEY_PLAY_STAGING);
	}

	/** The play staging the base - the base's own faction's first, else a guest's (allied staging) - or null; never while the war council is off. */
	protected static PlayStaging playStagingOf(MarketAPI base) {
		List<PlayStaging> all = playStagingsOf(base);
		if (all.isEmpty()) return null;
		for (PlayStaging s : all) {
			if (s.factionId == null || s.factionId.equals(base.getFactionId())) return s;
		}
		return all.get(0);
	}

	/**
	 * Every play staging the base (a base stages several since 2026-10-19 - its own faction's hammers and its
	 * allies' guests, ALLIED STAGING); empty while the war council is off. The map is keyed base#play; an entry
	 * from before is keyed by the base alone.
	 */
	protected static List<PlayStaging> playStagingsOf(MarketAPI base) {
		List<PlayStaging> out = new ArrayList<PlayStaging>();
		if (base == null || !ThreatIncConfig.warCouncil()) return out;
		Map<String, PlayStaging> all = playStaging();
		if (all.isEmpty()) return out;
		for (Map.Entry<String, PlayStaging> e : all.entrySet()) {
			PlayStaging s = e.getValue();
			if (s == null) continue;
			String at = s.baseId != null ? s.baseId : e.getKey();
			if (base.getId().equals(at)) out.add(s);
		}
		return out;
	}

	/** The guests' factions staging at the base (allied staging): the play factions other than the base's own. */
	protected static java.util.Set<String> guestFactionsAt(MarketAPI base) {
		java.util.Set<String> out = new java.util.LinkedHashSet<String>();
		for (PlayStaging s : playStagingsOf(base)) {
			if (s.factionId != null && !s.factionId.equals(base.getFactionId())) out.add(s.factionId);
		}
		return out;
	}

	/** Base id -> the mission's needs a navy's colonies are shipping there (stageForNavy), COMMODITIES order. Not saved: the muster restates it daily. */
	protected static final Map<String, float[]> NAVY_NEEDS = new java.util.HashMap<String, float[]>();

	/**
	 * A FUNDED MISSION'S STOCK GOES TO THE MUSTER (ThreatGrandFleets.musterSaving): the base wants {@code need}
	 * (COMMODITIES order) x navyStageMargin above what it keeps back from a launch - its floor, a front's keep, the
	 * yards' supplies. The planner then ships exactly the shortfall, from the colonies holding the most first, each
	 * giving all it has above its garrison floor ({@link #navyGives}).
	 */
	public static void stageForNavy(MarketAPI base, String playId, String factionId, StarSystemAPI system, float[] need) {
		if (base == null || need == null) return;
		float margin = Math.max(1f, ThreatIncConfig.navyStageMargin());
		float[] wants = new float[ThreatReserves.COMMODITIES.length];
		for (int i = 0; i < wants.length && i < need.length; i++) {
			if (need[i] <= 0f) continue;
			String c = ThreatReserves.COMMODITIES[i];
			float kept = Math.max(0f, ThreatReserves.stock(base.getId(), c) - ThreatReserves.available(base, c));
			if (Commodities.SUPPLIES.equals(c)) kept += ThreatFactionStock.yardWant(factionId);
			wants[i] = need[i] * margin + kept;
		}
		NAVY_NEEDS.put(base.getId(), need.clone());
		stageForPlay(base, playId, factionId, system, wants);
	}

	/** Whether the base's own faction's navy is shipping a funded mission's stock here (stageForNavy). */
	protected static boolean navyStaging(MarketAPI base) {
		return base != null && !base.isPlayerOwned() && ThreatIncConfig.navySavesThenSends()
				&& playStaging().containsKey(base.getId() + "#grand:" + base.getFactionId());
	}

	/** {@link #worthSailing} for the planner; to a navy's muster (navyStaging) any shortfall over 3% of the mission's need sails - the margin over the need is 10%, so a base is never left just short by a load too small to send. */
	protected static boolean worth(MarketAPI base, int i, float shortBy, float target) {
		if (!navyStaging(base)) return worthSailing(ThreatReserves.COMMODITIES[i], shortBy, target);
		float[] need = NAVY_NEEDS.get(base.getId());
		return shortBy >= Math.max(1f, need != null && i < need.length ? 0.03f * need[i] : 0f);
	}

	/** What a colony gives its navy's funded mission: all it holds above its floor (the marines manning its defences among them), its fuel to nothing; a forward base keeps its garrison's upkeep, a world under a Threat army gives as {@link #frontWorldSpare}. */
	protected static float navyGives(MarketAPI donor, String commodityId) {
		if (donor == null || Commodities.SHIPS.equals(commodityId)) return 0f;
		if (ThreatGroundFronts.hasFront(donor)) return frontWorldSpare(donor, commodityId);
		float have = Commodities.FUEL.equals(commodityId) ? ThreatReserves.stock(donor.getId(), commodityId)
				: ThreatReserves.available(donor, commodityId);
		if (Commodities.SUPPLIES.equals(commodityId)) {
			have -= ThreatFeeding.credit(donor);
			if (ThreatFrontlines.isOutpost(donor)) {
				have -= ThreatFrontlines.garrisonUpkeepAt(donor) * Math.max(0f, ThreatIncConfig.siegeOutpostKeepMonths());
			}
		}
		return Math.max(0f, have);
	}

	/** What a navy's muster base and every colony of its faction whose stock reaches it hold together for a mission: the base's stock above its floor, what is at sea to it, and each donor's {@link #navyGives} net of its haul there. */
	public static float navyPooled(MarketAPI base, FactionAPI faction, String commodityId) {
		if (base == null || faction == null) return 0f;
		float have = ThreatReserves.available(base, commodityId);
		int i = ThreatAid.index(commodityId);
		float[] at = inbound(base.getId());
		if (i >= 0 && i < at.length) have += at[i];
		for (MarketAPI m : IncursionManager.marketsReaching(faction, base)) {
			if (m == base || sealed(m)) continue;
			have += netOfHaul(commodityId, navyGives(m, commodityId), navyGives(m, Commodities.FUEL), haulRate(m, base, commodityId));
		}
		return have;
	}

	/** As below, the base's own faction's play. */
	public static void stageForPlay(MarketAPI base, String playId, StarSystemAPI system, float[] wants) {
		stageForPlay(base, playId, base != null ? base.getFactionId() : null, system, wants);
	}

	/** The play of { factionId} stages the base against the system for its expedition's {@code wants} (IncursionManager.expeditionWants); keyed base#play, so a base stages several. */
	public static void stageForPlay(MarketAPI base, String playId, String factionId, StarSystemAPI system, float[] wants) {
		if (base == null || system == null || playId == null) return;
		PlayStaging s = new PlayStaging();
		s.playId = playId;
		s.systemId = system.getId();
		s.wants = wants != null ? wants.clone() : null;
		s.factionId = factionId;
		s.baseId = base.getId();
		// a live play takes the base's commitment over (S1): one landing's want, not two
		playStaging().remove(base.getId() + "#commit");
		playStaging().put(base.getId() + "#" + playId, s);
		if (factionId != null && !factionId.equals(base.getFactionId())) {
			ThreatIncConfig.log("Staging: " + base.getName() + " (" + base.getFactionId() + ") hosts " + factionId + "'s play "
					+ playId + " against " + system.getName() + " (allied staging)");
		}
		forgetStagingTargets();
	}

	/** The play's bases stage as the faction's sieges would again. */
	public static void clearPlayStaging(String playId) {
		clearPlayStaging(playId, false);
	}

	/**
	 * As above; with {@code commit} (a play that ended without its siege sailing) and stagingCommitment on, the base
	 * keeps the staging as ITS commitment (S1, the user 2026-10-19: hw227a shipped Ailmar's 2,255 marines to Ilm the week
	 * its hammer failed): keyed base#commit, the latest replacing an older one, until {@link #clearCommitment} or
	 * stagingCommitDays pass ({@link #siegeStock}).
	 */
	public static void clearPlayStaging(String playId, boolean commit) {
		if (playId == null) return;
		boolean any = false;
		java.util.List<PlayStaging> commits = new ArrayList<PlayStaging>();
		for (java.util.Iterator<PlayStaging> it = playStaging().values().iterator(); it.hasNext();) {
			PlayStaging s = it.next();
			if (!playId.equals(s.playId)) continue;
			it.remove();
			any = true;
			if (commit && ThreatIncConfig.stagingCommitment() && s.wants != null && s.baseId != null) commits.add(s);
		}
		for (PlayStaging s : commits) {
			s.playId = null;
			s.committed = true;
			s.commitDay = ThreatPosture.today();
			playStaging().put(s.baseId + "#commit", s);
			MarketAPI b = Global.getSector().getEconomy().getMarket(s.baseId);
			ThreatIncConfig.log("Staging: " + (b != null ? b.getName() : s.baseId) + " keeps its commitment to the landing ("
					+ (int) s.wants[0] + " marines, " + (int) s.wants[1] + " armaments, " + (int) s.wants[2] + " fuel, " + (int) s.wants[3]
					+ " supplies" + (s.factionId != null ? ", " + s.factionId : "") + ") after play " + playId);
		}
		if (any) forgetStagingTargets();
	}

	/** The base's commitment is met or void (a siege sailed from it, S1): it stages as its faction's sieges would again. */
	public static void clearCommitment(MarketAPI base) {
		if (base == null) return;
		if (playStaging().remove(base.getId() + "#commit") != null) {
			ThreatIncConfig.log("Staging: " + base.getName() + " met its commitment - a siege sailed");
			forgetStagingTargets();
		}
	}

	// ------------------------------------------------------------------
	// relays: stock carried on toward a staging base past its donors' reach
	// ------------------------------------------------------------------

	/** One faction's relays for the day: relay market id -> its target, and -> the ids of the markets it passes stock on to. */
	protected static class RelayPlan {
		final Map<String, float[]> target = new HashMap<String, float[]>();
		final Map<String, java.util.Set<String>> serves = new HashMap<String, java.util.Set<String>>();
	}

	/** Faction id -> {@link RelayPlan}, good for a day from targetsMemoStamp; not saved. */
	private static final Map<String, RelayPlan> relayMemo = new HashMap<String, RelayPlan>();
	/** Set while a plan is drawn: a nested ask (through a donor's keep) reads no relays rather than recursing. */
	private static boolean drawingRelays = false;

	/**
	 * What a market holds to pass on, in ThreatReserves.COMMODITIES order: its
	 * relay target ({@link #relayPlan}). Zeros for the player's (their convoys
	 * reach any range) and for a market that relays for nothing.
	 */
	public static float[] relayTargets(MarketAPI market) {
		float[] out = new float[ThreatReserves.COMMODITIES.length];
		if (market == null || market.getFaction() == null || market.isPlayerOwned()) return out;
		float[] t = relayPlan(market.getFaction()).target.get(market.getId());
		if (t != null) System.arraycopy(t, 0, out, 0, out.length);
		return out;
	}

	/**
	 * RELAYS (2026-09-29). A market's stock reaches another only within
	 * stockReachLY - then convoyRangeLY or a military world's fuel range, since
	 * 2026-10-01 as far as its fuel pays the voyage - so a
	 * forward staging base drew on the two to six markets near it while the
	 * core's fifteen could not reach it at all, and its sieges sailed from the
	 * core at two to three times the passage (Chicomoztoc to Damar's Star, 31.9
	 * ly, while Gamma Shero stood 11.4 ly out). Stock does not jump that gap: a
	 * RELAY carries it. A market short of what its donors in reach can give
	 * names one relay - a depot whose stock reaches it, reached itself by more
	 * of the faction's markets, the most of them new - and the relay takes the
	 * rest as a target of its own. Convoys stock the relay from its donors
	 * like any staging base (planLogistics), and it sends what it holds for
	 * the market on ({@link #sendable}); hunts and other staging bases leave it
	 * (the staging bank, {@link #spare}). A relay short in turn names its own,
	 * so a chain climbs toward the core a convoy hop at a time.
	 *
	 * <p>Every market is weighed once, fewest markets reaching it first. A
	 * relay is always reached by more markets than the one it serves, so it is
	 * weighed after everything that relays through it, and no chain can loop:
	 * the plan ends within the faction's market count.
	 */
	protected static RelayPlan relayPlan(FactionAPI faction) {
		ageTargetsMemo();
		RelayPlan plan = relayMemo.get(faction.getId());
		if (plan != null) return plan;
		plan = new RelayPlan();
		if (faction.isPlayerFaction() || drawingRelays) return plan;
		drawingRelays = true;
		try {
			drawRelays(faction, plan);
		} finally {
			drawingRelays = false;
		}
		relayMemo.put(faction.getId(), plan);
		return plan;
	}

	protected static void drawRelays(FactionAPI faction, RelayPlan plan) {
		List<MarketAPI> markets = ThreatReserves.marketsOf(faction.getId());
		final Map<MarketAPI, Integer> reached = new HashMap<MarketAPI, Integer>();
		Map<MarketAPI, float[]> want = new java.util.LinkedHashMap<MarketAPI, float[]>();
		for (MarketAPI m : markets) {
			if (m.getStarSystem() == null) continue;
			reached.put(m, IncursionManager.marketsReaching(faction, m).size());
			// a siege's stock, or a garrison voyage's (ownWants)
			float[] own = ownWants(m);
			for (float w : own) {
				if (w > 0f) {
					want.put(m, own);
					break;
				}
			}
		}
		int n = ThreatReserves.COMMODITIES.length;
		java.util.Set<MarketAPI> weighed = new java.util.HashSet<MarketAPI>();
		// one market marked weighed a pass, from a finite list: at most one
		// pass per market
		while (true) {
			MarketAPI needy = null;
			for (MarketAPI m : want.keySet()) {
				if (weighed.contains(m)) continue;
				if (needy == null || reached.get(m) < reached.get(needy)) needy = m;
			}
			if (needy == null) break;
			weighed.add(needy);
			MarketAPI relay = pickRelay(faction, needy, reached);
			if (relay == null) continue;
			// short net of its stock, what is at sea to it and what every donor
			// in reach but the relay could send
			float[] w = want.get(needy);
			float[] at = inbound(needy.getId());
			float[] unmet = new float[n];
			boolean any = false;
			for (int i = 0; i < n; i++) {
				String c = ThreatReserves.COMMODITIES[i];
				float u = w[i] - ThreatReserves.stock(needy.getId(), c) - at[i];
				for (MarketAPI d : IncursionManager.marketsReaching(faction, needy)) {
					if (d == needy || d == relay || u <= 0f) continue;
					u -= ownSpare(plan, d, i);
				}
				unmet[i] = Math.max(0f, u);
				if (worthSailing(c, unmet[i], w[i])) any = true;
			}
			if (!any) continue;
			float[] t = plan.target.get(relay.getId());
			if (t == null) t = new float[n];
			float[] rw = want.containsKey(relay) ? want.get(relay) : ownWants(relay);
			for (int i = 0; i < n; i++) {
				t[i] += unmet[i];
				rw[i] += unmet[i];
			}
			plan.target.put(relay.getId(), t);
			// weighed later: it is reached by more markets than the needy
			want.put(relay, rw);
			java.util.Set<String> ids = plan.serves.get(relay.getId());
			if (ids == null) {
				ids = new java.util.HashSet<String>();
				plan.serves.put(relay.getId(), ids);
			}
			ids.add(needy.getId());
			ThreatIncConfig.logOnChange("relay:" + needy.getId(), relay.getId(), "Relay: " + faction.getId() + " "
					+ relay.getName() + " passes stock on to " + needy.getName() + " ("
					+ (int) unmet[0] + " marines, " + (int) unmet[1] + " armaments, " + (int) unmet[2]
					+ " fuel, " + (int) unmet[3] + " supplies past its donors' reach)");
		}
	}

	/**
	 * The relay for a market its donors cannot keep stocked, or null: a depot
	 * of the faction whose stock reaches it (stockReachLY), not under a ground
	 * front, reached by more of the faction's markets than it is, the most of
	 * them markets that cannot reach it themselves; the nearest breaks a tie.
	 */
	protected static MarketAPI pickRelay(FactionAPI faction, MarketAPI needy, Map<MarketAPI, Integer> reached) {
		List<MarketAPI> near = IncursionManager.marketsReaching(faction, needy);
		java.util.Set<MarketAPI> reachesNeedy = new java.util.HashSet<MarketAPI>(near);
		Integer own = reached.get(needy);
		if (own == null) return null;
		MarketAPI best = null;
		int bestFresh = 0;
		float bestDist = Float.MAX_VALUE;
		for (MarketAPI m : near) {
			if (m == needy || m.isPlayerOwned() || ThreatGroundFronts.hasFront(m)) continue;
			if (!ThreatReserves.hasDepot(m)) continue;
			Integer r = reached.get(m);
			if (r == null || r <= own) continue;
			int fresh = 0;
			for (MarketAPI s : IncursionManager.marketsReaching(faction, m)) {
				if (!reachesNeedy.contains(s)) fresh++;
			}
			if (fresh <= 0) continue;
			float d = Misc.getDistanceLY(m.getStarSystem().getLocation(), needy.getStarSystem().getLocation());
			if (fresh > bestFresh || (fresh == bestFresh && d < bestDist)) {
				best = m;
				bestFresh = fresh;
				bestDist = d;
			}
		}
		return best;
	}

	/** What a donor could send of commodity {@code i} by the plan so far: its stock above its keep, its own needs (ownKeep) and any relay target already set. */
	protected static float ownSpare(RelayPlan plan, MarketAPI donor, int i) {
		if (ThreatGroundFronts.hasFront(donor) || donor.isPlayerOwned()) return 0f;
		String c = ThreatReserves.COMMODITIES[i];
		float[] relay = plan.target.get(donor.getId());
		float keep = ownKeep(donor, i) + (relay != null ? relay[i] : 0f);
		return Math.max(0f, ThreatReserves.stock(donor.getId(), c) - keep);
	}

	/** The stock a market keeps of commodity {@code i} for itself, relays aside: its donor keep and its siege's stock, or a garrison voyage's whole want when that is more (ownWants). */
	protected static float ownKeep(MarketAPI m, int i) {
		String c = ThreatReserves.COMMODITIES[i];
		return Math.max(ThreatReserves.monthsBasis(m, c) * ThreatIncConfig.donorKeepFraction() + siegeStock(m)[i],
				ownWants(m)[i]);
	}

	/**
	 * What a relay holds for the market it passes stock on to: its stock above
	 * its keep and its own siege's needs, up to its relay target. 0 unless it
	 * is that market's relay ({@link #relayPlan}), or under a ground front.
	 */
	protected static float relayHold(MarketAPI relay, MarketAPI to, String commodityId) {
		if (relay == null || to == null || relay.getFaction() == null || relay.isPlayerOwned()) return 0f;
		// a backed depot banks no staging keep (ThreatReserves.stagingBank), so
		// {@link #spare} already offers the whole of it
		if (ThreatGroundFronts.hasFront(relay) || ThreatReserves.isBacked(relay)) return 0f;
		RelayPlan plan = relayPlan(relay.getFaction());
		java.util.Set<String> ids = plan.serves.get(relay.getId());
		if (ids == null || !ids.contains(to.getId())) return 0f;
		int i = ThreatAid.index(commodityId);
		float[] t = plan.target.get(relay.getId());
		if (i < 0 || t == null) return 0f;
		float above = ThreatReserves.stock(relay.getId(), commodityId) - ownKeep(relay, i);
		return Math.max(0f, Math.min(t[i], above));
	}

	/**
	 * A REFERENCE load (convoyMarineCapacity / convoyCargoCapacity): the unit
	 * the "worth a sailing" floors are measured in ({@link #minLoad}, the
	 * planner's shortfall test, {@link #pickAllyDonor}) and the Min / Med size
	 * of the player's hand-ordered run to an outpost. Not a ceiling on any
	 * load since 2026-09-29: a convoy carries its whole shortfall or its
	 * donor's whole spare, and {@link #fitHulls} grows the fleet to carry it.
	 */
	public static float capacityFor(String commodityId) {
		if (Commodities.MARINES.equals(commodityId)) return ThreatIncConfig.convoyMarineCapacity();
		// a unit of ship hulls is fabFPPerShipUnit FP of navy: a load of them is small in units, so the
		// minimum-load gate reads the hold in units weighed by their worth
		if (Commodities.SHIPS.equals(commodityId)) {
			return Math.max(1f, ThreatIncConfig.convoyCargoCapacity() / ThreatHulls.unitFP());
		}
		return ThreatIncConfig.convoyCargoCapacity();
	}

	/** What a base is short of its targets, net of its stock and of what is already at sea to it ({@link #inbound}). */
	protected static float[] shortfall(MarketAPI base, float[] targets) {
		float[] at = inbound(base.getId());
		float[] out = new float[ThreatReserves.COMMODITIES.length];
		for (int i = 0; i < out.length; i++) {
			out[i] = targets[i] - ThreatReserves.stock(base.getId(), ThreatReserves.COMMODITIES[i]) - at[i];
		}
		return out;
	}

	/** Whether a shortfall is worth a sailing: convoyMinLoadFraction of a reference load, or of the whole target when that is smaller. */
	protected static boolean worthSailing(String commodityId, float shortBy, float target) {
		return shortBy > 0f
				&& shortBy >= ThreatIncConfig.convoyMinLoadFraction() * Math.min(capacityFor(commodityId), target);
	}

	/**
	 * ALLIED STAGING (the user, 2026-10-19): the markets of every guest faction staging a play at the base
	 * ({@link #guestFactionsAt}) whose stock reaches it (IncursionManager.marketsReaching), those in {@code have}
	 * aside - they join the host's planner as donors for the base, their convoys flagged aid and bound for the host.
	 */
	protected static List<MarketAPI> guestDonors(MarketAPI base, List<MarketAPI> have) {
		List<MarketAPI> out = new ArrayList<MarketAPI>();
		if (base == null || !ThreatIncConfig.alliedStaging()) return out;
		for (String gid : guestFactionsAt(base)) {
			FactionAPI guest = Global.getSector().getFaction(gid);
			if (guest == null || guest.isPlayerFaction()) continue;
			for (MarketAPI m : IncursionManager.marketsReaching(guest, base)) {
				if (m == base || have.contains(m) || out.contains(m)) continue;
				out.add(m);
			}
		}
		return out;
	}

	/**
	 * CONVOYS ONLY (the user, 2026-10-19: "no teleporting"): the Path's markets whose marines reach the base
	 * (IncursionManager.marketsReaching, outposts aside) - zealots for an ally's siege, sailed as marine convoys
	 * instead of pooled at the launch (IncursionManager.zealotDonors, off with siegePoolMarines). Only while the
	 * Path is at war, Welcoming or better with the base's faction (ThreatCoalition.willingness 0.5), and the base
	 * is a staging base of another NPC faction. Empty with pathZealotMarines off or the marine pool on.
	 */
	protected static List<MarketAPI> zealotConvoyDonors(MarketAPI base, List<MarketAPI> have) {
		List<MarketAPI> out = new ArrayList<MarketAPI>();
		if (base == null || base.getFaction() == null || !ThreatIncConfig.pathZealotMarines() || ThreatIncConfig.siegePoolMarines()) return out;
		String path = com.fs.starfarer.api.impl.campaign.ids.Factions.LUDDIC_PATH;
		if (base.isPlayerOwned() || path.equals(base.getFactionId()) || stagingHive(base) == null) return out;
		FactionAPI pathFaction = Global.getSector().getFaction(path);
		if (pathFaction == null || !ThreatWarState.isAtWar(pathFaction)) return out;
		if (ThreatCoalition.willingness(pathFaction, base.getFactionId()) < 0.5f) return out;
		for (MarketAPI m : IncursionManager.marketsReaching(pathFaction, base)) {
			if (m == base || ThreatFrontlines.isOutpost(m) || have.contains(m) || out.contains(m)) continue;
			out.add(m);
		}
		return out;
	}

	/**
	 * One planning pass: for each mobilised faction, each staging base short
	 * of its targets net of what is already at sea to it, neediest first (as
	 * a fraction of the target); then, for as long as it is still short and a
	 * donor it has not drawn on this pass can spare some - the colony with the
	 * most of its neediest commodity, another staging base's stock above its
	 * own siege's needs included - a convoy of everything that donor can
	 * spare that the base still wants. Several donors mean several convoys in
	 * parallel (2026-09-29: one convoy per base, each capped at a hull load,
	 * turned a staging target of tens of thousands into a queue of round
	 * trips - the main throttle on staging).
	 */
	public static void planLogistics(Random random) {
		if (!ThreatWarState.enabled() || !ThreatIncConfig.convoyEnabled()) return;
		for (String factionId : ThreatWarState.warFactionIds()) {
			FactionAPI faction = Global.getSector().getFaction(factionId);
			if (faction == null) continue;
			// NOTHING OF THE PLAYER'S MOVES UNORDERED (the user, 2026-10-30, after "Your faction Expedition Sails" notices: "turn off
			// the random supply convoys for player. nothing moves unless player orders it"): no staging stock, relief, front
			// run, outpost return, feeding convoy or Support sortie sails from the player's colonies by itself - the board's
			// Supplies, Reinforce, Deploy and Fleet buttons are the only orders (knob threatinc_playerAutoConvoys)
			if (faction.isPlayerFaction() && !ThreatIncConfig.playerAutoConvoys()) continue;
			List<MarketAPI> markets = ThreatReserves.marketsOf(factionId);
			// the bases short of the most (as a share of their target) sail
			// first, so the donors' stock goes to them first. No cap on
			// sailings: every one needs a donor with the stock to spare (the
			// per-tick cap of 2 held Hegemony's fronts back, 2026-09-27)
			List<Object[]> wants = new ArrayList<Object[]>();
			for (MarketAPI base : markets) {
				float[] targets = stagingTargets(base);
				float[] shortBy = shortfall(base, targets);
				// every commodity worth a sailing, neediest first: a base whose
				// worst need no donor holds still takes the next - before
				// 2026-09-24 Chicomoztoc, short of fuel nobody banked, got no
				// convoy at all while donors sat on marines it needed
				final float[] fractionShort = new float[ThreatReserves.COMMODITIES.length];
				List<Integer> order = new ArrayList<Integer>();
				for (int i = 0; i < ThreatReserves.COMMODITIES.length; i++) {
					if (!worth(base, i, shortBy[i], targets[i])) continue;
					fractionShort[i] = shortBy[i] / Math.max(1f, targets[i]);
					order.add(Integer.valueOf(i));
				}
				if (order.isEmpty()) continue;
				java.util.Collections.sort(order, new java.util.Comparator<Integer>() {
					public int compare(Integer a, Integer b) {
						return Float.compare(fractionShort[b], fractionShort[a]);
					}
				});
				wants.add(new Object[] {base, targets, order, Float.valueOf(fractionShort[order.get(0)])});
			}
			java.util.Collections.sort(wants, new java.util.Comparator<Object[]>() {
				public int compare(Object[] a, Object[] b) {
					return Float.compare((Float) b[3], (Float) a[3]);
				}
			});
			// HOME UNDER ATTACK (the user, 2026-10-20: "take care of your own back yard first before thinking of
			// leaving"): an own world under a Threat army draws the donors first, before the fronts in the field,
			// and no depot stages while one stands (below). Otherwise fronts first: an army in the field outranks
			// a depot for the donors' stock (seen in-game 2026-09-04 - staging traffic drew the donors dry and the
			// front starved), then the invaded worlds, then outposts shipping a purged system's stock home.
			boolean homeAttacked = ThreatGroundFronts.homeUnderAttack(factionId);
			if (homeAttacked) {
				planRelief(faction, random);
				planFrontRuns(faction, random);
			} else {
				planFrontRuns(faction, random);
				planRelief(faction, random);
			}
			planOutpostReturns(faction, random);
			// then the forward bases' size upkeep (ThreatFeeding, 2026-10-18): sustenance before any depot
			ThreatFeeding.shipBases(faction, markets, random);
			// DEPOTS BEFORE THE SECTOR (the user, 2026-10-31): a colony's standing shortage is topped up from its own
			// faction's surplus before the staging wants draw the donors (planDepotTopUps)
			planDepotTopUps(faction, markets, random);
			if (homeAttacked) {
				StringBuilder names = new StringBuilder();
				for (MarketAPI m : ThreatGroundFronts.invadedWorlds(factionId)) {
					if (names.length() > 0) names.append(", ");
					names.append(m.getName());
				}
				ThreatIncConfig.logQuiet("homeattack:" + factionId, "Home under attack: " + factionId + " stages no troops while "
						+ names + " stand(s) under a Threat army - the relief draws its depots down to their floors; fuel and"
						+ " supplies still run to the bases the relief is built at");
			}
			// WAR WANTS (2026-10-20, after hw244: the humans hull-rich and supply-poor AT THE BASES while the staging
			// loop stood skipped): under HOME UNDER ATTACK the depots still take fuel and supplies, never troops
			final boolean provisionsOnly = homeAttacked;
			for (Object[] w : wants) {
				MarketAPI base = (MarketAPI) w[0];
				float[] targets = (float[]) w[1];
				@SuppressWarnings("unchecked")
				List<Integer> order = (List<Integer>) w[2];
				// the donors: the faction's markets; the markets of every guest staging a play here (ALLIED STAGING,
				// 2026-10-19: the guest's own markets haul to its host's base); and, for marines alone, the Path's
				// zealots (CONVOYS ONLY: no longer pooled at the launch, they sail)
				List<MarketAPI> donors = new ArrayList<MarketAPI>(markets);
				donors.addAll(guestDonors(base, donors));
				List<MarketAPI> zealots = zealotConvoyDonors(base, donors);
				// each donor sails once per pass, so the loop ends within the
				// donors' count however the draws fall
				java.util.Set<MarketAPI> drawn = new java.util.HashSet<MarketAPI>();
				// the navy's own staging: its colonies give all they hold, and its hold on other spending is not on it
				ThreatReserves.navyScope = navyStaging(base) ? base.getFactionId() : null;
				try {
				while (drawn.size() < donors.size() + zealots.size()) {
					// net of everything at sea to it, the convoys just sailed
					// and any relief or outpost return planned above included
					float[] shortBy = shortfall(base, targets);
					MarketAPI donor = null;
					boolean marinesOnly = false;
					for (Integer i : order) {
						String c = ThreatReserves.COMMODITIES[i];
						if (provisionsOnly && (Commodities.MARINES.equals(c) || Commodities.HAND_WEAPONS.equals(c))) continue;
						if (!worth(base, i.intValue(), shortBy[i], targets[i])) continue;
						donor = pickDonor(donors, base, c, drawn);
						if (donor == null && Commodities.MARINES.equals(c) && !zealots.isEmpty()) {
							donor = pickDonor(zealots, base, c, drawn);
							marinesOnly = donor != null;
						}
						if (donor != null) break;
					}
					if (donor == null) break;
					drawn.add(donor);
					float[] load = new float[ThreatReserves.COMMODITIES.length];
					for (int i = 0; i < ThreatReserves.COMMODITIES.length; i++) {
						if (shortBy[i] <= 0f) continue;
						if (provisionsOnly && (Commodities.MARINES.equals(ThreatReserves.COMMODITIES[i])
								|| Commodities.HAND_WEAPONS.equals(ThreatReserves.COMMODITIES[i]))) continue;
						if (marinesOnly && !Commodities.MARINES.equals(ThreatReserves.COMMODITIES[i])) continue;
						load[i] = Math.min(shortBy[i], sendable(donor, base, ThreatReserves.COMMODITIES[i]));
					}
					FactionAPI sender = donor.getFaction() != null ? donor.getFaction() : faction;
					boolean guest = !factionId.equals(sender.getId());
					Convoy sent = guest ? dispatch(donor, base, sender, load, random, factionId, true)
							: dispatch(donor, base, faction, load, random);
					if (sent != null && guest) {
						ThreatIncConfig.log("Staging: " + sender.getId() + " sails " + donor.getName() + " -> " + base.getName()
								+ " (" + factionId + "'s base): " + (marinesOnly ? (int) load[ThreatAid.index(Commodities.MARINES)]
								+ " zealots" : "allied staging"));
					}
				}
				} finally {
					ThreatReserves.navyScope = null;
				}
			}
		}
	}

	/**
	 * DEPOTS BEFORE THE SECTOR (the user, 2026-10-31, on Chalcedon asking the sector for 4,500 supplies
	 * for 745 days while Epiphany banked 26,953): a colony whose depot need stands on the ledger
	 * (ThreatAidRequests.shortageStanding - vanilla's peacetime shortage the depot has left uncovered for
	 * missionAidShortageDays or cannot cover at all, its stock pinned at the garrison floor) is topped up
	 * from its own faction's colonies first: the one in reach sparing the most ({@link #spare}) sends the
	 * need's Med figure (the ask x convoyExtraLoadFactor, as ThreatNeeds sizes it) net of what is at sea
	 * to it, whole when it can, else what it spares when that is worth a sailing (as pickAllyDonor). Before,
	 * the only in-faction traffic was the staging planner's (a base's siege stock - Chalcedon staged
	 * nothing), the depot flow (ThreatCoalition.aidStockPlans) was allies only and the Send button the
	 * player's, so a faction asked the sector while a sibling sat on a surplus. Runs after the forward
	 * bases' feeding and before the staging wants, which see the donors' remainder; marines and
	 * armaments for a world under a Threat army are the relief's. The player's faction never gets here
	 * (nothing of the player's moves unordered).
	 */
	protected static void planDepotTopUps(FactionAPI faction, List<MarketAPI> markets, Random random) {
		float extra = Math.max(1f, ThreatIncConfig.convoyExtraLoadFactor());
		for (MarketAPI needy : markets) {
			if (needy.getStarSystem() == null || needy.getPrimaryEntity() == null) continue;
			boolean underArmy = ThreatAidRequests.underArmy(needy);
			for (String c : ThreatReserves.COMMODITIES) {
				if (underArmy && (Commodities.MARINES.equals(c) || Commodities.HAND_WEAPONS.equals(c))) continue;
				if (!ThreatAidRequests.shortageStanding(needy, c)) continue;
				int idx = ThreatAid.index(c);
				if (idx < 0) continue;
				int asked = ThreatAidRequests.requestItems(needy, c);
				float need = asked * extra - inbound(needy.getId())[idx];
				float unit = Math.max(1f, Global.getSettings().getCommoditySpec(c).getEconUnit());
				if (need < unit) continue;
				MarketAPI donor = null;
				float bestSpare = 0f;
				for (MarketAPI d : markets) {
					if (d == needy || d.getStarSystem() == null || d.getPrimaryEntity() == null) continue;
					if (Misc.getDistanceLY(d.getStarSystem().getLocation(),
							needy.getStarSystem().getLocation()) > stockReachLY(d)) continue;
					float s = spare(d, c);
					if (s > bestSpare) {
						bestSpare = s;
						donor = d;
					}
				}
				if (donor == null) continue;
				// a spare covering the whole need sails whatever the minimum-load fraction says (as pickAllyDonor)
				if (bestSpare < Math.min(need, capacityFor(c) * ThreatIncConfig.convoyMinLoadFraction())) {
					ThreatIncConfig.logQuiet("depotshort:" + needy.getId() + ":" + c, "Depot: " + faction.getId()
							+ " has no colony sparing " + ThreatReserves.label(c) + " for " + needy.getName()
							+ " (" + asked + " asked, " + donor.getName() + " spares " + (int) bestSpare + ")");
					continue;
				}
				float amount = Math.min(need, bestSpare);
				float[] load = new float[ThreatReserves.COMMODITIES.length];
				load[idx] = amount;
				Convoy sent = dispatch(donor, needy, faction, load, random);
				if (sent == null) continue;
				ThreatIncConfig.log("Depot: " + faction.getId() + " sails " + (int) amount + " " + ThreatReserves.label(c)
						+ " " + donor.getName() + " -> " + needy.getName() + " against its standing shortage ("
						+ asked + " asked, " + (int) bestSpare + " spared)");
			}
		}
	}

	/**
	 * RELIEF: an own colony with a Threat army on its surface comes before
	 * every depot. Its banked marines already fight
	 * (ThreatGroundFronts.defenderStrength), so every marine landed there is
	 * defence. The want is what the colony's counter-attack needs to beat the
	 * army (ThreatGroundFronts.reliefNeed) less what is already at sea to it;
	 * every colony in reach that can spare marines sends what it can of that,
	 * the richest first, in parallel. Until 2026-09-29 it was one hull load
	 * (convoyMarineCapacity) from one donor at a time per invaded world, and
	 * an NPC donor had to be within the flat convoyRangeLY - now it reaches as
	 * far as its fuel pays (stockReachLY), as the staging planner's donors do.
	 */
	protected static void planRelief(FactionAPI faction, Random random) {
		List<MarketAPI> markets = ThreatReserves.marketsOf(faction.getId());
		for (MarketAPI besieged : markets) {
			if (besieged.getStarSystem() == null || besieged.getPrimaryEntity() == null) continue;
			if (!ThreatGroundFronts.isThreatOwned(ThreatGroundFronts.getFront(besieged.getId()))) {
				continue;
			}
			float[] atSea = inbound(besieged.getId());
			float need = ThreatGroundFronts.reliefNeed(besieged) - atSea[0];
			// and the armaments its defenders burn (2026-10-17), beside the marines
			float armsNeed = ThreatGroundFronts.defenderArmsNeed(besieged) - atSea[1];
			if (need < FRONT_RUN_MIN_MARINES && armsNeed < RELIEF_MIN_ARMS) continue;
			// HOME UNDER ATTACK (the user, 2026-10-20): while the swarm holds the orbit the marines wait at HOME - a
			// convoy sent now only waits at the jump-point and turns back (hw242: Yama got 0 of 2,891); the fleets
			// break the orbit first (ThreatFleetOrders.planRelief), then the convoys run in
			if (ThreatIncConfig.homeUnderAttack() && ThreatBlockade.penalty(besieged) > 0f) {
				ThreatIncConfig.logQuiet("reliefblockade:" + besieged.getId(), "Relief convoy waits at home: " + faction.getId()
						+ " cannot run " + (int) need + " marines into " + besieged.getName()
						+ " while the Threat holds its orbit - the fleets must clear it first");
				continue;
			}			final Map<MarketAPI, Float> spares = new HashMap<MarketAPI, Float>();
			for (MarketAPI d : markets) {
				if (d == besieged || d.getStarSystem() == null || d.getPrimaryEntity() == null) continue;
				if (Misc.getDistanceLY(d.getStarSystem().getLocation(),
						besieged.getStarSystem().getLocation()) > stockReachLY(d)) continue;
				float s = reliefSpare(d, Commodities.MARINES);
				float arms = reliefSpare(d, Commodities.HAND_WEAPONS);
				if (s >= FRONT_RUN_MIN_MARINES || (armsNeed >= RELIEF_MIN_ARMS && arms >= RELIEF_MIN_ARMS)) {
					spares.put(d, s);
				}
			}
			List<MarketAPI> donors = new ArrayList<MarketAPI>(spares.keySet());
			java.util.Collections.sort(donors, new java.util.Comparator<MarketAPI>() {
				public int compare(MarketAPI a, MarketAPI b) {
					return Float.compare(spares.get(b), spares.get(a));
				}
			});
			// one body or none (reliefMarinesOnlyIfEnough, 2026-10-20): the donors in reach must meet the marines'
			// whole need this pass or the marines wait - fed in pieces of 100-500 they only bleed (hw240c: Jangala
			// took 19 convoys and fell; Nachiketa took 3,008 on the landing day and held); the armaments still sail
			if (need >= FRONT_RUN_MIN_MARINES && ThreatIncConfig.reliefOnlyIfEnough()) {
				float pooled = 0f;
				for (MarketAPI d : donors) pooled += Math.max(0f, spares.get(d));
				if (pooled < need) {
					ThreatIncConfig.logQuiet("reliefshort:" + besieged.getId(), "Relief convoy held: " + faction.getId() + " can pool "
							+ (int) pooled + " of the " + (int) need + " marines " + besieged.getName() + " needs from " + donors.size()
							+ " world(s) in reach - not one body, the marines wait");
					need = 0f;
				}
			}
			float wanted = need;
			int sailed = 0;
			float carried = 0f;
			float carriedArms = 0f;
			MarketAPI first = null;
			for (MarketAPI donor : donors) {
				if (need < FRONT_RUN_MIN_MARINES && armsNeed < RELIEF_MIN_ARMS) break;
				float[] load = new float[ThreatReserves.COMMODITIES.length];
				if (need >= FRONT_RUN_MIN_MARINES) load[0] = Math.min(need, spares.get(donor));
				if (armsNeed >= RELIEF_MIN_ARMS) load[1] = Math.min(armsNeed, reliefSpare(donor, Commodities.HAND_WEAPONS));
				if (load[0] <= 0f && load[1] <= 0f) continue;
				Convoy c = dispatch(donor, besieged, faction, load, random);
				if (c == null) continue;
				// every fleet of the sailing, when the load was split across several
				float[] aboard = carried(c);
				float lifted = aboard[0];
				need -= lifted;
				armsNeed -= aboard[1];
				carried += lifted;
				sailed++;
				if (first == null) first = donor;
				carriedArms += aboard[1];
				ThreatIncConfig.log("Relief convoy: " + faction.getId() + " " + (int) lifted + " marines, "
						+ (int) aboard[1] + " armaments " + donor.getName() + " -> " + besieged.getName());
			}
			if (sailed > 0 && carried > 0f) {
				ThreatIncConfig.log("Relief pooled: " + faction.getId() + " " + (int) carried + " marines, " + (int) carriedArms
						+ " armaments in " + sailed + " convoy(s) to " + besieged.getName() + " (need was " + (int) wanted + ")");
			}
			// only the player's own: another faction's relief is progress, not news
			if (sailed > 0 && faction.isPlayerFaction()) {
				ThreatNotice n = ThreatNotice.titled(sailed > 1 ? "Relief Convoys Sail" : "Relief Convoy Sails")
						.icon(faction);
				if (sailed > 1) {
					n.line("Your %s convoys carry %s marines and %s heavy armaments", "" + sailed,
							Misc.getWithDGS((int) carried), Misc.getWithDGS((int) carriedArms));
				} else {
					n.line("Your convoy carries %s marines and %s heavy armaments from %s",
							Misc.getWithDGS((int) carried), Misc.getWithDGS((int) carriedArms),
							ThreatNotice.market(first));
				}
				n.line("To the defence of %s", ThreatNotice.market(besieged)).send();
			}
		}
	}

	/**
	 * An outpost's stockpile is the forward base for front runs in its own
	 * system; once that system holds no hive there is nothing left to run to,
	 * so the stock ships home to the faction's nearest base - the outflow that
	 * keeps a ground victory's survivors in the war instead of in a station
	 * nothing can draw from. The whole stock sails at once, the fleet grown to
	 * carry it (2026-09-29: one hull load per convoy, one convoy per outpost
	 * at a time, left most of a big garrison sitting in the station for
	 * months); whatever the hulls could not take sails on the next pass.
	 */
	protected static void planOutpostReturns(FactionAPI faction, Random random) {
		for (ThreatOutposts.Outpost o : ThreatOutposts.outpostsOf(faction.getId())) {
			if (!o.alive() || o.entity == null || !ThreatOutposts.hasStock(o)) continue;
			if (!ThreatIncData.getLiveColonyMarkets(o.systemId).isEmpty()) continue; // still a forward base
			ThreatBases.Base from = ThreatBases.of(o);
			if (from == null) continue;
			MarketAPI home = outpostHome(faction, o);
			if (home == null) continue;
			float[] load = new float[ThreatReserves.COMMODITIES.length];
			for (int i = 0; i < ThreatReserves.COMMODITIES.length; i++) {
				load[i] = ThreatReserves.stock(from.id(), ThreatReserves.COMMODITIES[i]);
			}
			Convoy c = dispatch(from, home, faction, load, random, null, false);
			if (c == null) continue;
			ThreatIncConfig.log("Outpost stock shipping home: " + from.name() + " -> "
					+ home.getName());
		}
	}

	/** Where an outpost's stock ships home once its system holds no hive: the nearest base, else the nearest colony. */
	public static MarketAPI outpostHome(FactionAPI faction, ThreatOutposts.Outpost o) {
		if (faction == null || o == null || o.entity == null) return null;
		MarketAPI home = ThreatFleetOrders.pickBase(faction, o.entity.getLocationInHyperspace());
		if (home == null) home = nearestColony(faction, o.entity.getLocationInHyperspace());
		return home;
	}

	/** The faction's nearest colony to a hyperspace location, military or not. */
	protected static MarketAPI nearestColony(FactionAPI faction, Vector2f hyperLoc) {
		if (hyperLoc == null) return null;
		MarketAPI best = null;
		float bestDist = Float.MAX_VALUE;
		for (MarketAPI m : ThreatReserves.marketsOf(faction.getId())) {
			if (m.getStarSystem() == null || m.getPrimaryEntity() == null) continue;
			float d = Misc.getDistanceLY(m.getStarSystem().getLocation(), hyperLoc);
			if (d < bestDist) {
				bestDist = d;
				best = m;
			}
		}
		return best;
	}

	// ------------------------------------------------------------------
	// front runs: supply and withdrawal (docs/design-theory.md 8.3)
	// ------------------------------------------------------------------

	protected static boolean convoyBoundForFront(String hiveMarketId) {
		for (Convoy c : all()) {
			if (hiveMarketId.equals(c.frontMarketId)) return true;
		}
		return false;
	}

	/** Whether a withdrawal run is already on its way to this front. */
	protected static boolean pickupBoundFor(String hiveMarketId) {
		for (Convoy c : all()) {
			if (c.pickup && hiveMarketId.equals(c.frontMarketId)) return true;
		}
		return false;
	}

	/** [marines, armaments] aboard the supply runs already at sea to this front (the hold, while the fleet lives). */
	protected static float[] inboundFront(String hiveMarketId) {
		float[] out = new float[2];
		for (Convoy c : all()) {
			if (c.pickup || !hiveMarketId.equals(c.frontMarketId)) continue;
			CargoAPI cargo = c.fleet != null && c.fleet.isAlive() ? c.fleet.getCargo() : null;
			out[0] += cargo != null ? cargo.getMarines() : c.marines;
			out[1] += cargo != null ? cargo.getCommodityQuantity(Commodities.HAND_WEAPONS) : c.armaments;
		}
		return out;
	}

	/** What a friendly front wants brought: [marines, armaments]; a withdrawal call wants a pickup instead. */
	public static float[] frontWants(ThreatGroundFronts.GroundFront front, MarketAPI hive) {
		// the whole peak back, or what holds it, whichever is more (2026-09-29:
		// runs reinforced only to frontReinforceFraction, 0.8, of the peak - an
		// army was never let back to the strength it landed at)
		float marines = Math.max(ThreatGroundFronts.landedStrength(front) - front.marines,
				ThreatGroundFronts.holdGap(front, hive));
		// armaments for the army the run leaves behind, not the depleted one:
		// a front reinforced back toward its peak burns at the peak's rate
		float strength = Math.max(ThreatGroundFronts.landedStrength(front),
				front.marines + Math.max(0f, marines));
		// at the rate it actually burns: a pushing front burns frontPushUpkeepMult
		// times as fast, and runs sized at the dug-in rate carried ~20 days of a
		// push that the next run took 22-45 days to follow (run 11, Beta Vigri I
		// dry six times)
		float burn = ThreatGroundFronts.dailyUpkeep(strength);
		if (ThreatGroundFronts.STANCE_PUSH.equals(front.stance)) burn *= ThreatIncConfig.frontPushUpkeepMult();
		float armaments = ThreatIncConfig.frontResupplyDays() * burn - front.armaments;
		return new float[] {Math.max(0f, marines), Math.max(0f, armaments)};
	}

	/**
	 * Where a front run sails from. An OUTPOST of the faction in the hive's
	 * own system is the forward base: it is already there, and a ground
	 * victory next door leaves its garrison stockpile behind, so a run that
	 * the outpost can actually cover loads there instead of crossing
	 * light-years - and a pickup lands the front in it rather than shipping it
	 * home. An outpost too thin to cover the run falls through to the nearest
	 * military colony in reach, as before - never a link: its stock dies with
	 * its station (run 16 lost a withdrawn front's survivors that way), so a
	 * link that is nearest gives way to the nearest colony base, as
	 * {@code ThreatGroundFronts.evacuate} falls back.
	 */
	protected static ThreatBases.Base pickFrontBase(FactionAPI faction, MarketAPI hive,
			boolean pickup, float[] wants) {
		return pickFrontBase(faction, hive, pickup, wants, null);
	}

	/** As above, passing over the bases in {@code skip} (ids of those already drawn on this pass). */
	protected static ThreatBases.Base pickFrontBase(FactionAPI faction, MarketAPI hive,
			boolean pickup, float[] wants, java.util.Set<String> skip) {
		ThreatOutposts.Outpost o = ThreatOutposts.outpostIn(faction.getId(), hive.getStarSystem());
		ThreatBases.Base forward = o != null ? ThreatBases.of(o) : null;
		if (forward != null && (skip == null || !skip.contains(forward.id()))) {
			if (pickup) return forward;
			float marines = Math.min(wants[0], ThreatOutposts.stock(o, Commodities.MARINES));
			float armaments = Math.min(wants[1],
					ThreatOutposts.stock(o, Commodities.HAND_WEAPONS));
			if (marines >= FRONT_RUN_MIN_MARINES || armaments >= FRONT_RUN_MIN_ARMAMENTS) {
				return forward;
			}
		}
		MarketAPI base = ThreatFleetOrders.pickBase(faction, hive.getLocationInHyperspace());
		// a link in the hive's own system is always nearest, and pickBase takes it
		if (ThreatFrontlines.isOutpost(base)) base = colonyBase(faction, hive.getLocationInHyperspace(), base);
		if (base != null && skip != null && skip.contains(base.getId())) base = null;
		if (sealed(base)) base = null; // the door shuts both ways (2026-10-31)
		if (pickup || hive.getStarSystem() == null) return ThreatBases.of(base);
		// a front loads where the most of what it wants is: the nearest base, or any of the faction's
		// markets in reach of the hive (the siege pool, IncursionManager.siegeDonors) - the player's any
		// colony of theirs at any range (2026-10-30 21:00: the Domain row's Transfer read "No base in
		// reach has marines or heavy armaments above its floor" at the nearest base alone while other
		// colonies had both; distance costs time, never permission). One base alone let Hegemony's Loka
		// front go dry and fall with 15k marines banked elsewhere (run 9)
		MarketAPI best = base;
		float bestScore = base != null ? frontScore(base, wants) : -1f;
		java.util.List<MarketAPI> pool = faction.isPlayerFaction()
				? ThreatReserves.marketsOf(faction.getId())
				: IncursionManager.factionMarketsInReach(faction, hive.getStarSystem());
		for (MarketAPI m : pool) {
			if (m == base || ThreatFrontlines.isOutpost(m)) continue;
			if (skip != null && skip.contains(m.getId())) continue;
			if (sealed(m)) continue;
			float s = frontScore(m, wants);
			if (s > bestScore) {
				bestScore = s;
				best = m;
			}
		}
		return ThreatBases.of(best);
	}

	/**
	 * The faction's nearest colony base by hyperspace distance, at any range
	 * and never a link; else any colony of theirs, else {@code link} itself -
	 * the fallback {@code ThreatGroundFronts.evacuate} lands survivors by.
	 */
	protected static MarketAPI colonyBase(FactionAPI faction, Vector2f hyperLoc, MarketAPI link) {
		MarketAPI base = null, colony = null;
		float best = Float.MAX_VALUE;
		for (MarketAPI m : ThreatReserves.marketsOf(faction.getId())) {
			if (ThreatFrontlines.isOutpost(m)) continue;
			if (colony == null) colony = m;
			if (!IncursionManager.isBase(m) || m.getPrimaryEntity() == null) continue;
			float d = Misc.getDistanceLY(hyperLoc, m.getLocationInHyperspace());
			if (d < best) {
				best = d;
				base = m;
			}
		}
		return base != null ? base : colony != null ? colony : link;
	}

	/** How much of a front run's wants a market covers, 0-2 (marines + armaments, each as a share). */
	protected static float frontScore(MarketAPI m, float[] wants) {
		if (wants[0] <= 0f && wants[1] <= 0f) {
			// a front that wants nothing: the levers still send - the colony with the most above its floor
			return ThreatReserves.available(m, Commodities.MARINES) + ThreatReserves.available(m, Commodities.HAND_WEAPONS);
		}
		float marines = wants[0] > 0f
				? Math.min(1f, ThreatReserves.available(m, Commodities.MARINES) / wants[0]) : 0f;
		float arms = wants[1] > 0f
				? Math.min(1f, ThreatReserves.available(m, Commodities.HAND_WEAPONS) / wants[1]) : 0f;
		return marines + arms;
	}

	/**
	 * Every friendly front of a mobilised faction with no pickup already bound
	 * for it: a withdrawal call gets a pickup (once any supply run at sea has
	 * landed - its landing may call the withdrawal off), a hungry front gets
	 * supply runs for what it wants net of the runs already at sea to it -
	 * from the faction's forward outpost or best base in reach first, then
	 * the next best for whatever that one could not cover, each out of its
	 * stock above a colony's floor. Until 2026-09-29 a front took one run at
	 * a time, each capped at a hull load (convoyMarineCapacity /
	 * convoyCargoCapacity).
	 */
	protected static void planFrontRuns(FactionAPI faction, Random random) {
		if (!ThreatIncConfig.frontRunsEnabled()) return;
		for (ThreatGroundFronts.GroundFront front
				: new ArrayList<ThreatGroundFronts.GroundFront>(ThreatGroundFronts.fronts().values())) {
			String owner = front.factionId != null ? front.factionId
					: com.fs.starfarer.api.impl.campaign.ids.Factions.PLAYER;
			if (!faction.getId().equals(owner)) continue;
			if (pickupBoundFor(front.marketId)) continue;
			MarketAPI hive = ThreatIncData.resolveColonyMarket(front.marketId);
			if (hive == null || hive.getStarSystem() == null) continue;
			// a contested orbit is a closed door: the navy clears it first
			// (one Support sortie per world at a time), and next tick's run goes in
			if (canRunTo(faction, hive) != null) {
				ThreatIncConfig.logQuiet("fr_door_" + front.marketId, "Front run for " + hive.getName()
						+ " held back: orbit contested and no cover");
				supportFor(faction, hive);
				continue;
			}
			if (front.withdrawRequested) {
				if (convoyBoundForFront(front.marketId)) continue; // a supply run lands first
				ThreatBases.Base to = pickFrontBase(faction, hive, true, new float[] {0f, 0f});
				if (to == null) continue;
				dispatchFrontRun(to, hive, front, faction, new float[] {0f, 0f}, true, random);
				continue;
			}
			float[] wants = frontWants(front, hive);
			float[] atSea = inboundFront(front.marketId);
			wants[0] = Math.max(0f, wants[0] - atSea[0]);
			wants[1] = Math.max(0f, wants[1] - atSea[1]);
			float upkeepDays = ThreatGroundFronts.dailyUpkeep(front) > 0f
					? wants[1] / ThreatGroundFronts.dailyUpkeep(front) : 0f;
			// not worth a sailing for less than a few days of armaments or a handful of marines
			// - unless it cannot hold without them (and nothing at sea is bringing it)
			boolean covered = atSea[0] > 0f || atSea[1] > 0f;
			if (upkeepDays < 10f && wants[0] < 100f
					&& (ThreatGroundFronts.frontCanHold(front, hive) || covered)) continue;
			// each base sails once per pass, so the loop ends within the
			// faction's market count (plus its forward outpost)
			java.util.Set<String> drawn = new java.util.HashSet<String>();
			int bases = ThreatReserves.marketsOf(faction.getId()).size() + 1;
			for (int n = 0; n < bases; n++) {
				ThreatBases.Base base = pickFrontBase(faction, hive, false, wants, drawn);
				if (base == null) {
					if (n == 0) {
						ThreatIncConfig.logQuiet("fr_nobase_" + front.marketId, "Front run for " + hive.getName()
								+ ": no base of " + faction.getId() + " in reach");
					}
					break;
				}
				drawn.add(base.id());
				float[] load = new float[] {
						Math.min(wants[0], ThreatBases.available(base, Commodities.MARINES)),
						Math.min(wants[1], ThreatBases.available(base, Commodities.HAND_WEAPONS))};
				if (load[0] < FRONT_RUN_MIN_MARINES && load[1] < FRONT_RUN_MIN_ARMAMENTS) {
					if (n == 0) {
						ThreatIncConfig.logQuiet("fr_thin_" + front.marketId, "Front run for " + hive.getName()
								+ ": wants " + (int) wants[0] + " marines, " + (int) wants[1]
								+ " armaments; the best source (" + base.name() + ") has " + (int) load[0]
								+ " and " + (int) load[1]);
					}
					break;
				}
				Convoy c = dispatchFrontRun(base, hive, front, faction, load, false, random);
				if (c == null) continue;
				float[] sent = carried(c);
				wants[0] = Math.max(0f, wants[0] - sent[0]);
				wants[1] = Math.max(0f, wants[1] - sent[1]);
				if (wants[0] < FRONT_RUN_MIN_MARINES && wants[1] < FRONT_RUN_MIN_ARMAMENTS) break;
			}
		}
	}

	/**
	 * Why no run can sail to this world now, or null. A run is REFUSED
	 * outright while Defense Swarms hold the orbit and nothing friendly is
	 * there to clear it - the fleet does not sail to idle at the jump-point.
	 * The in-flight wait in {@link #pollFrontRun} stays as the fallback for
	 * runs already at sea when the orbit closes behind them.
	 */
	public static String canRunTo(FactionAPI faction, MarketAPI hive) {
		if (faction == null || hive == null) return "No front there.";
		// what the faction last saw over it, not the garrison list (the fog of war, 2026-10-01)
		if (!ThreatGroundFronts.orbitContested(ThreatIntel.observerOf(faction), hive)) return null;
		if (ThreatFleetOrders.friendlyOrbit(faction.getId(), hive.getId())) return null;
		// an autoresolved siege's flotilla holding the orbit over its own front
		// (run 9: Loka's run waited at the door while 5,900 FP of cover held it)
		if (ThreatGroundFronts.coverHolds(hive, faction.getId())) return null;
		return "Orbit contested - send Support or Defend first.";
	}

	/**
	 * Sends one Support sortie to clear a contested orbit, if none is out
	 * already (a Defend on its way there counts). Sized to the orbit by
	 * ThreatFleetOrders.buildSortie; held back only while the base's stock
	 * cannot provision that much (sortieReachFP), which saves a build and a
	 * refund every tick. (2026-09-29: it was refused outright whenever the
	 * orbit needed more than one guardFleetFP task force - the sortie was the
	 * fixed size, not the need - so a front under a strong swarm never got
	 * its door opened and starved.)
	 */
	protected static boolean supportFor(FactionAPI faction, MarketAPI hive) {
		if (!ThreatIncConfig.supportEnabled()) return false;
		if (ThreatFleetOrders.hasSupport(faction.getId(), hive.getId())) return false;
		if (ThreatFleetOrders.hasDefend(faction.getId(), hive.getId())) return false;
		float need = IncursionManager.siegeOrbitNeeded(faction, java.util.Collections.singletonList(hive));
		MarketAPI base = ThreatFleetOrders.pickBase(faction, hive.getLocationInHyperspace());
		if (base != null && need > 0f) {
			float reach = ThreatFleetOrders.sortieReachFP(base, hive.getLocationInHyperspace());
			if (need > reach) {
				ThreatIncConfig.logQuiet("fr_nosupport_" + hive.getId(), "Support for " + hive.getName()
						+ " waits: " + (int) need + " FP of orbit to clear, " + base.getName()
						+ " can provision " + (int) reach);
				return false;
			}
		}
		return ThreatFleetOrders.dispatchSupport(faction, hive) != null;
	}

	/**
	 * What the board's Supply order sends the front at the fronts table's levers ({marines, arms};
	 * the user, 2026-10-28): of the base's marines and heavy armaments above its floor, each
	 * lever's {@link #share} (None 0, Med half, Max all), from the base {@link #pickFrontBase}
	 * picks for what the front wants. The run's hulls grow to carry it. Until 2026-10-28 the
	 * Supply run ladder asked for what the front wanted (Min), that x convoyExtraLoadFactor
	 * (Med) or everything (Max).
	 */
	public static float[] supplyAsk(ThreatGroundFronts.GroundFront front, MarketAPI hive, int[] levers) {
		FactionAPI owner = front != null
				? Global.getSector().getFaction(ThreatGroundFronts.ownerOf(front)) : null;
		ThreatBases.Base base = owner != null && hive != null
				? pickFrontBase(owner, hive, false, frontWants(front, hive)) : null;
		if (base == null || levers == null || levers.length < 2) return new float[] {0f, 0f};
		return new float[] {
				(float) Math.floor(share(levers[0]) * ThreatBases.available(base, Commodities.MARINES)),
				(float) Math.floor(share(levers[1]) * ThreatBases.available(base, Commodities.HAND_WEAPONS))};
	}

	/**
	 * The board's Supply order: a run to this front now, from the faction's
	 * outpost in the hive's system or the nearest base, carrying what the load tier asks for. Null if the orbit is
	 * contested with nothing friendly holding it, no base is in reach, or it
	 * has nothing above its floor to send.
	 */
	public static Convoy supplyFront(MarketAPI hive, FactionAPI faction, int[] levers, Random random) {
		ThreatGroundFronts.GroundFront front = ThreatGroundFronts.getFront(hive.getId());
		if (front == null || faction == null || !ThreatIncConfig.frontRunsEnabled()) return null;
		if (convoyBoundForFront(hive.getId())) return null;
		if (canRunTo(faction, hive) != null) return null;
		float[] asked = supplyAsk(front, hive, levers);
		ThreatBases.Base base = pickFrontBase(faction, hive, false, frontWants(front, hive));
		if (base == null) return null;
		float[] load = new float[] {
				Math.min(asked[0], ThreatBases.available(base, Commodities.MARINES)),
				Math.min(asked[1], ThreatBases.available(base, Commodities.HAND_WEAPONS))};
		if (load[0] <= 0f && load[1] <= 0f) return null;
		return dispatchFrontRun(base, hive, front, faction, load, false, random);
	}

	/**
	 * AN ALLY'S SUPPLY RUN TO THE PLAYER'S FRONT (ThreatAidRequests.accept, 2026-10-31): the helper's
	 * run from its base to the hive world the player's landing attacks, {@code load} = [marines,
	 * armaments], flagged for the player so the player's own cover opens its door (pollFrontRun) and
	 * its landing is received as aid. The lead convoy, or null when nothing sailed.
	 */
	public static Convoy aidFrontRun(ThreatBases.Base base, MarketAPI hive, FactionAPI helper, float[] load, Random random) {
		if (base == null || hive == null || helper == null || load == null) return null;
		ThreatGroundFronts.GroundFront front = ThreatGroundFronts.getFront(hive.getId());
		if (front == null || !front.isPlayerOwned()) return null;
		Convoy c = dispatchFrontRun(base, hive, front, helper, load, false, random);
		if (c != null) c.recipientFactionId = com.fs.starfarer.api.impl.campaign.ids.Factions.PLAYER;
		return c;
	}

	/** Why the board's Supply order at this load tier would send nothing now, or null if a run would sail. */
	public static String supplyBlockReason(FactionAPI faction, MarketAPI hive, int[] levers) {
		ThreatGroundFronts.GroundFront front = hive != null
				? ThreatGroundFronts.getFront(hive.getId()) : null;
		if (front == null || faction == null) return "No front there.";
		if (!ThreatIncConfig.frontRunsEnabled()) return "Front runs are disabled in the mod settings.";
		if (convoyBoundForFront(hive.getId())) return "A run is already on its way there.";
		String refused = canRunTo(faction, hive);
		if (refused != null) return refused;
		if (allNone(levers)) return "Marines and Arms are both at None.";
		float[] asked = supplyAsk(front, hive, levers);
		if (asked[0] < 1f && asked[1] < 1f) {
			ThreatBases.Base base = pickFrontBase(faction, hive, false, frontWants(front, hive));
			return base == null ? "No base in reach." + sealedNote(faction.getId())
					: base.name() + " has no marines or heavy armaments above its floor to send at the levers.";
		}
		// the run's voyage, paid or nothing sails (buildHulls; the player's runs pay too, 2026-10-31)
		ThreatBases.Base base = pickFrontBase(faction, hive, false, frontWants(front, hive));
		if (base != null) {
			float ly = Misc.getDistanceLY(base.hyperLoc(), hive.getLocationInHyperspace());
			float[] run = {asked[0], asked[1], 0f, 0f};
			if (!paysVoyage(base, ly, 0f, estimateFP(base, run, ly, true))) return voyageShortText(base, run, ly, true, hive.getName());
		}
		return null;
	}

	/** Why the Recall's lift of a front would send nothing (the Domain row's Recall is greyed with it), or null when the evacuation convoy would sail. */
	public static String pullOutBlockReason(FactionAPI faction, MarketAPI hive) {
		ThreatGroundFronts.GroundFront front = hive != null
				? ThreatGroundFronts.getFront(hive.getId()) : null;
		if (front == null || faction == null) return "No front there.";
		if (!ThreatIncConfig.frontRunsEnabled()) return "Front runs are disabled in the mod settings.";
		if (pickupBoundFor(hive.getId())) return "An evacuation convoy is already on its way there.";
		if (pickFrontBase(faction, hive, true, new float[] {0f, 0f}) == null) return "No base in reach.";
		return null;
	}

	/**
	 * What the Recall's lift does, for its tooltip and confirm: "An evacuation convoy from Haven
	 * lifts the 288 marines and 101 heavy armaments off Ogre." - and, while the orbit is contested,
	 * that it waits at the door (frontRunWaitDays at most, then home).
	 */
	public static String pullOutText(FactionAPI faction, MarketAPI hive) {
		String why = pullOutBlockReason(faction, hive);
		if (why != null) return why;
		ThreatGroundFronts.GroundFront front = ThreatGroundFronts.getFront(hive.getId());
		ThreatBases.Base base = pickFrontBase(faction, hive, true, new float[] {0f, 0f});
		String text = "An evacuation convoy from " + base.name() + " lifts the "
				+ Misc.getWithDGS((int) front.marines) + " marines and " + Misc.getWithDGS((int) front.armaments)
				+ " heavy armaments off " + hive.getName() + ".";
		if (canRunTo(faction, hive) != null) {
			text += " It waits at the door while the orbit is contested, "
					+ (int) ThreatIncConfig.frontRunWaitDays() + " days at most.";
		}
		return text;
	}

	/**
	 * The Recall's lift of a front (the board's Pull out order until 2026-10-30 evening): the front
	 * is marked for withdrawal and the evacuation convoy sails NOW from the nearest base - the
	 * user, 2026-10-30: "recall should send convoy here to retrieve marines and arms". It waits at
	 * the door while the orbit is contested (poll, frontRunWaitDays at most) and lifts the front
	 * whole when it lands; a supply run already bound there lands first or finds no front and
	 * goes home. Until then a contested orbit or a run at sea refused the order outright, and the
	 * player's fronts have no planner pass to retry it (planLogistics skips the player, 2026-10-30
	 * evening). Returns the convoy, or null when none sailed.
	 */
	public static Convoy pullOutFront(MarketAPI hive, FactionAPI faction, Random random) {
		ThreatGroundFronts.GroundFront front = ThreatGroundFronts.getFront(hive.getId());
		if (front == null || faction == null || !ThreatIncConfig.frontRunsEnabled()) return null;
		if (pickupBoundFor(hive.getId())) return null;
		ThreatBases.Base base = pickFrontBase(faction, hive, true, new float[] {0f, 0f});
		if (base == null) return null;
		front.withdrawRequested = true;
		Convoy c = dispatchFrontRun(base, hive, front, faction, new float[] {0f, 0f}, true, random);
		if (c == null) front.withdrawRequested = false;
		return c;
	}

	/**
	 * Builds the run at the base: transports and freighters sized to the load
	 * (or, for a pickup, to the front it will lift), escorted by cargo value.
	 * Sails for the hive system's jump-point; poll() takes it from there. The
	 * base may be a colony or an outpost - a run out of an outpost spawns at
	 * the station and draws from its stockpile, which has no floor.
	 *
	 * <p>A supply load past what one fleet under vanilla's maxShipsInAIFleet
	 * carries sails as several runs in parallel ({@link #nextHulls}), each
	 * paying its own escort; the first is returned, with the whole sailing on
	 * {@link Convoy#sailing}. A pickup is one fleet, grown to the limit: the
	 * front is lifted whole by whichever run lands, and what its berths
	 * cannot hold rides home aboard it rather than being split off a front
	 * still fighting.
	 */
	protected static Convoy dispatchFrontRun(ThreatBases.Base base, MarketAPI hive,
			ThreatGroundFronts.GroundFront front, FactionAPI faction, float[] load, boolean pickup,
			Random random) {
		StarSystemAPI system = base.starSystem();
		SectorEntityToken from = base.entity();
		SectorEntityToken door = ThreatFleetOrders.interceptPoint(hive.getStarSystem());
		if (system == null || from == null || door == null) return null;
		if (sealed(base)) { // the door shuts both ways (2026-10-31)
			ThreatIncConfig.log("Front run refused at " + base.name() + ": blockaded by the Threat, nothing leaves");
			return null;
		}

		// (2026-09-29: closed economy) a run's voyage and escort are what the base pays for -
		// the player's too (2026-10-31)
		boolean paysEscort = true;
		float ly = Misc.getDistanceLY(base.hyperLoc(), hive.getLocationInHyperspace());
		if (pickup) {
			// the run grows to the whole front it will lift (2026-09-29), up to the limit
			float[] ask = {Math.max(100f, front.marines), Math.max(100f, front.armaments), 0f, 0f};
			Hulls h = buildHulls(base, faction, ask, ask, ly, paysEscort, true, true, random);
			return h != null ? sailFrontRun(h, base, hive, faction, true, paysEscort, ly, door, random) : null;
		}
		float[] whole = {load[0], load[1], 0f, 0f};
		float[] remaining = whole.clone();
		Split split = new Split(whole);
		Convoy lead = null;
		float[] sailed = new float[whole.length];
		int fleets = 0;
		// ends: every run that sails carries its whole ask of at least one unit
		// or the loop stops (sailed())
		while (true) {
			Hulls h = nextHulls(split, remaining, base, faction, ly, paysEscort, true, random);
			if (h == null) break;
			Convoy c = sailFrontRun(h, base, hive, faction, false, paysEscort, ly, door, random);
			if (c == null) break;
			if (lead == null) lead = c;
			fleets++;
			if (!sailed(h, c, remaining, sailed)) break;
		}
		if (lead != null && fleets > 1) {
			lead.sailing = sailed;
			ThreatIncConfig.log("Supply run split: " + faction.getId() + " " + base.name() + " -> "
					+ hive.getName() + " in " + fleets + " fleets (" + (int) sailed[0] + " marines, "
					+ (int) sailed[1] + " armaments)");
		}
		return lead;
	}

	/** One front run of the sailing: the fleet paid for, placed at the base, loaded (a supply run) and sent for the door. */
	protected static Convoy sailFrontRun(Hulls h, ThreatBases.Base base, MarketAPI hive, FactionAPI faction,
			boolean pickup, boolean paysEscort, float ly, SectorEntityToken door, Random random) {
		CampaignFleetAPI fleet = h.fleet;
		float escort = builtEscort(h);
		if (paysEscort) {
			float[] paid = payEscort(fleet, base, escort, ly, h.ask);
			if (paid == null) {
				logHeld(base, ly, fleet.getFleetPoints());
				return null;
			}
			burn(h, paid);
		}
		float[] load = h.ask;
		StarSystemAPI system = base.starSystem();
		SectorEntityToken from = base.entity();

		system.addEntity(fleet);
		fleet.setLocation(from.getLocation().x, from.getLocation().y);
		fleet.setName(pickup ? "Evacuation Convoy" : "Supply Convoy");
		fleet.setNoFactionInName(false);
		fleet.getMemoryWithoutUpdate().set(CONVOY_FLAG, true);
		fleet.getMemoryWithoutUpdate().set(MemFlags.MEMORY_KEY_TRADE_FLEET, true);
		fleet.getMemoryWithoutUpdate().set(MemFlags.MEMORY_KEY_LOW_REP_IMPACT, true);

		Convoy c = new Convoy();
		c.fleet = fleet;
		c.factionId = faction.getId();
		c.fromMarketId = base.id();
		c.toMarketId = hive.getId();
		c.frontMarketId = hive.getId();
		c.pickup = pickup;
		c.departedTimestamp = Global.getSector().getClock().getTimestamp();
		if (!pickup) {
			CargoAPI cargo = fleet.getCargo();
			int m = (int) Math.min(load[0], cargo.getFreeCrewSpace());
			if (m > 0) {
				int taken = (int) ThreatBases.draw(base, Commodities.MARINES, m);
				if (taken > 0) cargo.addMarines(taken);
				c.marines = taken;
			}
			int a = (int) Math.min(load[1], cargo.getSpaceLeft());
			if (a > 0) {
				int taken = (int) ThreatBases.draw(base, Commodities.HAND_WEAPONS, a);
				if (taken > 0) cargo.addCommodity(Commodities.HAND_WEAPONS, taken);
				c.armaments = taken;
			}
			if (c.marines <= 0f && c.armaments <= 0f) {
				refundEscort(fleet, base);
				Misc.fadeAndExpire(fleet);
				return null;
			}
		}
		fleet.addAssignment(FleetAssignment.GO_TO_LOCATION, door, 1000f,
				(pickup ? "withdrawal run to " : "supply run to ") + hive.getName());
		all().add(c);
		ThreatIncConfig.log((pickup ? "Withdrawal run dispatched: " : "Supply run dispatched: ")
				+ faction.getId() + " " + base.name() + " -> " + hive.getName() + " ("
				+ (int) c.marines + " marines, " + (int) c.armaments + " armaments; escort "
				+ (int) escort + " FP, " + fleet.getFleetData().getNumMembers() + " ships)");
		// the hive may come for it - with the swarm's fog on, once it sees it (ThreatRaiders.sweep)
		if (!ThreatIncConfig.swarmFogOfWar()) ThreatRaiders.consider(c, random);
		return c;
	}

	/**
	 * A front run inside the hive system: wait at the door while Defense
	 * Swarms hold the orbit (up to frontRunWaitDays, then home), run in when
	 * it clears, and on arrival either land the cargo on the front or lift
	 * the front off. Returns true when the convoy was handled (or removed).
	 */
	protected static void pollFrontRun(Convoy c) {
		CampaignFleetAPI fleet = c.fleet;
		ThreatGroundFronts.GroundFront front = ThreatGroundFronts.getFront(c.frontMarketId);
		MarketAPI hive = ThreatIncData.resolveColonyMarket(c.frontMarketId);
		if (front == null || hive == null || hive.getPrimaryEntity() == null) {
			// the front died, won, or was pulled out by hand: nothing to do there
			returnHome(c);
			return;
		}
		SectorEntityToken planet = hive.getPrimaryEntity();
		if (fleet.getContainingLocation() != planet.getContainingLocation()) return; // en route
		if (!c.runningIn) {
			// the same door canRunTo keeps: our own escort or orbit cover over the
			// planet lets the run in
			// (an ally's run to the player's front, 2026-10-31: the player's cover opens it too)
			String door = canRunTo(fleet.getFaction(), hive);
			if (door != null && c.recipientFactionId != null) {
				door = canRunTo(Global.getSector().getFaction(c.recipientFactionId), hive);
			}
			if (door != null) {
				long now = Global.getSector().getClock().getTimestamp();
				if (c.waitSinceTimestamp == 0L) {
					c.waitSinceTimestamp = now;
					ThreatIncConfig.log("Front run waiting at the door of " + hive.getName()
							+ ": orbit contested");
				} else if (Global.getSector().getClock().getElapsedDaysSince(c.waitSinceTimestamp)
						> ThreatIncConfig.frontRunWaitDays()) {
					ThreatIncConfig.log("Front run gave up at " + hive.getName()
							+ ": orbit still contested after " + (int) ThreatIncConfig.frontRunWaitDays()
							+ " days");
					returnHome(c);
				}
				return;
			}
			c.runningIn = true;
			fleet.clearAssignments();
			fleet.addAssignment(FleetAssignment.GO_TO_LOCATION, planet, 1000f,
					"running in to " + hive.getName());
			return;
		}
		if (!ThreatReturns.onLeg(fleet, planet, "running in to " + hive.getName())) return;
		CargoAPI cargo = fleet.getCargo();
		FactionAPI faction = Global.getSector().getFaction(c.factionId);
		if (c.pickup) {
			// the level has to be read before the front is taken apart, and rides
			// home on the fleet so the base it lands at is seasoned by it
			float level = ThreatMarineXP.frontLevel(front);
			int[] rec = ThreatGroundFronts.withdraw(hive.getId());
			if (rec[0] > 0) {
				cargo.addMarines(rec[0]);
				fleet.getMemoryWithoutUpdate().set(ThreatReturns.MEM_MARINE_LEVEL, level);
			}
			if (rec[1] > 0) cargo.addCommodity(Commodities.HAND_WEAPONS, rec[1]);
			ThreatNotice n = ThreatNotice.titled("Ground Forces Lifted Off").icon(faction);
			if (faction != null && faction.isPlayerFaction()) {
				n.line("Your ground forces have left %s", ThreatNotice.market(hive));
			} else {
				n.line("%s ground forces have left %s", ThreatNotice.faction(faction),
						ThreatNotice.market(hive));
			}
			n.line("%s marines and %s heavy armaments are on their way home",
					Misc.getWithDGS(rec[0]), Misc.getWithDGS(rec[1])).send();
			ThreatIncConfig.log("Front withdrawn to fleet at " + hive.getName() + ": " + rec[0]
					+ " marines, " + rec[1] + " armaments");
		} else {
			int marines = cargo.getMarines();
			int armaments = (int) cargo.getCommodityQuantity(Commodities.HAND_WEAPONS);
			if (marines > 0) cargo.removeMarines(marines);
			if (armaments > 0) cargo.removeCommodity(Commodities.HAND_WEAPONS, armaments);
			ThreatGroundFronts.resupply(front, marines, armaments);
			// only the player's own runs: another faction's resupply is progress, not news
			if (faction != null && faction.isPlayerFaction()) {
				ThreatNotice.titled("Supplies Landed").good().icon(faction)
						.line("%s marines and %s heavy armaments reach the front on %s",
								Misc.getWithDGS(marines), Misc.getWithDGS(armaments), ThreatNotice.market(hive))
						.send();
			}
			ThreatIncConfig.log("Supply run delivered at " + hive.getName() + ": " + marines
					+ " marines, " + armaments + " armaments");
			// an ally's run answering the player's call (ThreatAidRequests, 2026-10-31): received and charged
			if (c.recipientFactionId != null && c.requestId != null) ThreatAidRequests.onConvoyLanded(c, ThreatBases.of(hive));
		}
		all().remove(c);
		// home on the tracked leg: survivors and any undelivered cargo return to
		// the base - an NPC's nearest base when its own changed hands, not into
		// another faction's depot
		ThreatBases.Base home = homeBase(c);
		ThreatReturns.sendHome(fleet, c.factionId, home != null ? home.id() : c.fromMarketId);
	}

	/**
	 * A player-ordered staging run (the board's Supplies button): fill a
	 * convoy for this colony from the same-faction colony that can spare the
	 * most, at the board's load tier ({@link #stageLoad}), regardless of
	 * whether the destination is a staging base. Returns the convoy or null.
	 */
	public static Convoy stageTo(MarketAPI target, FactionAPI faction, int[] levers, Random random) {
		return stageTo(ThreatBases.of(target), faction, levers, random);
	}

	/** As above to either kind of base - a colony, or the player's outpost (its station is the depot). */
	public static Convoy stageTo(ThreatBases.Base target, FactionAPI faction, int[] levers, Random random) {
		MarketAPI donor = stageDonor(target, faction, levers);
		if (donor == null) return null;
		return dispatch(ThreatBases.of(donor), target, faction, stageLoad(donor, target, levers),
				random, null, false);
	}

	/**
	 * What a hand-ordered convoy from this donor carries to this target at the colonies table's
	 * levers (the user, 2026-10-28): {@link #leverLoad} - each good's share of what the donor
	 * spares above its sortie floor, and to another of the player's colonies the Hulls lever's
	 * share of its own free hulls ("supplies button moves hulls"; an outpost has no hull share to
	 * land). AID_COMMODITIES order, 5 long. Until 2026-10-28 the Amount ladder sized it to the
	 * target's shortfall (Min), that x convoyExtraLoadFactor (Med) or everything (Max). The
	 * planner's rules (the donor keep, a worthwhile load, a staging base's own siege needs, convoy
	 * range) are for the automatic traffic, not the hand order. A player donor's load is fitted
	 * to its own free hulls here, so the board quotes exactly what dispatch will carry.
	 */
	public static float[] stageLoad(MarketAPI donor, MarketAPI target, int[] levers) {
		return stageLoad(donor, ThreatBases.of(target), levers);
	}

	/** As above to either kind of base. */
	public static float[] stageLoad(MarketAPI donor, ThreatBases.Base target, int[] levers) {
		if (donor == null || target == null) return new float[ThreatReserves.AID_COMMODITIES.length];
		boolean ownHulls = target.market != null && target.market.isPlayerOwned() && donor.isPlayerOwned();
		return leverLoad(donor, levers, ownHulls);
	}

	/**
	 * Why no Supplies convoy can sail to this target - the button's disabled tooltip and the
	 * Confirm: convoys off, every lever at None, or no colony that can spare a load.
	 * {@code whose} is "yours" or the faction's name.
	 */
	public static String stageOffReason(ThreatBases.Base target, int[] levers, String whose) {
		String name = target != null ? target.name() : "the world";
		if (!ThreatIncConfig.convoyEnabled()) return "Convoys are disabled in the mod settings.";
		if (allNone(levers)) return "Every lever is at None.";
		return "No colony of " + whose + " can spare a load and the voyage's fuel for " + name + "."
				+ (target != null && target.market != null && target.market.getFaction() != null ? sealedNote(target.market.getFactionId()) : "")
				+ ("yours".equals(whose) ? hullShortNote(target, levers) : "");
	}

	/**
	 * " Arkoman has 137 fleet points free: a hull unit is 100 and the convoy's own ships hold 40."
	 * for every colony of the player's with hulls free but not a whole unit to spare once the
	 * convoy's own points are kept back ({@link #hullUnitsSpared}), at the Hulls lever to another
	 * of the player's colonies; else "". The tail of a disabled reason (the user, 2026-10-31 night:
	 * "Stage Refused" said "within convoy range" of a 137 FP colony a system away).
	 */
	public static String hullShortNote(ThreatBases.Base target, int[] levers) {
		if (target == null || target.market == null || !target.market.isPlayerOwned()) return "";
		if (levers == null || levers.length < 5 || levers[4] <= 0 || !ThreatHulls.enabled()) return "";
		String out = "";
		for (MarketAPI m : ThreatReserves.marketsOf(Global.getSector().getPlayerFaction().getId())) {
			if (m == target.market || !m.isPlayerOwned() || m.getStarSystem() == null) continue;
			float free = ThreatAidCapacity.ownFreeFP(m);
			if (free < 1f) continue;
			float[] probe = leverLoad(m, levers, false);
			if (hullUnitsSpared(m, probe) > 0) continue;
			probe[4] = 1f;
			out += " " + m.getName() + " has " + Misc.getWithDGS((int) free) + " fleet points free: a hull unit is "
					+ Misc.getWithDGS((int) ThreatHulls.unitFP()) + " and the convoy's own ships hold "
					+ Misc.getWithDGS((int) Math.ceil(ThreatAidCapacity.convoyPoints(probe))) + ".";
		}
		return out;
	}

	/**
	 * The colony a Stage order to this target would load at: the same-faction
	 * colony whose {@link #stageLoad} is worth the most (by cargo value -
	 * marines first), preferring colonies that are not staging bases
	 * themselves; null when nothing anywhere can be spared. The board's
	 * Stage button greys out on null instead of the order failing after
	 * Confirm. No range for the player's hand orders (2026-09-05, the user's
	 * call: fuel reach is too many variables to model; distance costs time
	 * and fuel, not permission); an NPC's as far as the donor's fuel pays
	 * (stockReachLY).
	 */
	public static MarketAPI stageDonor(MarketAPI target, FactionAPI faction, int[] levers) {
		return stageDonor(ThreatBases.of(target), faction, levers);
	}

	/** As above to either kind of base. */
	public static MarketAPI stageDonor(ThreatBases.Base target, FactionAPI faction, int[] levers) {
		if (target == null || faction == null || !ThreatIncConfig.convoyEnabled()) return null;
		if (target.starSystem() == null || allNone(levers)) return null;
		// (2026-10-10: a target without a Waystation could receive nothing; a convoy lands anywhere)
		MarketAPI best = null;
		float bestValue = 0f;
		boolean bestIsStaging = true;
		for (MarketAPI donor : ThreatReserves.marketsOf(faction.getId())) {
			if (donor == target.market || donor.getStarSystem() == null) continue;
			if (sealed(donor)) continue; // the door shuts both ways (2026-10-31)
			if (Misc.getDistanceLY(donor.getStarSystem().getLocation(),
					target.starSystem().getLocation()) > stockReachLY(donor)) continue;
			float[] load = stageLoad(donor, target, levers);
			float value = cargoValue(load);
			if (value <= 0f) continue;
			// the voyage's fuel or nothing sails (buildHulls) - the player's hand order too (2026-10-31)
			ThreatBases.Base from = ThreatBases.of(donor);
			float voyageLY = Misc.getDistanceLY(from.hyperLoc(), target.hyperLoc());
			if (!paysVoyage(from, voyageLY, load[2], estimateFP(from, load, voyageLY, false))) continue;
			boolean staging = stagingHive(donor) != null;
			// a donor that is not itself a staging base beats one that is
			if (best != null && staging && !bestIsStaging) continue;
			if (best != null && staging == bestIsStaging && value <= bestValue) continue;
			best = donor;
			bestValue = value;
			bestIsStaging = staging;
		}
		return best;
	}

	// ------------------------------------------------------------------
	// REINFORCE (user, 2026-10-17): the board's order for a colony under a
	// Threat army - the player's own, or an ally's through ThreatAid - once
	// the orbit is cleared. "once youve cleared space of your own colony
	// that is under attack. there is no way to send marines to defend ...
	// like you can when you are sieging". A plain convoy of marines and
	// heavy armaments into the colony's stockpile, where the marines are
	// called up over marineArmingDays (ThreatReserves.armedMarines) and the
	// armaments feed the defenders' burn (ThreatGroundFronts.burnDefenderArms).
	// Sized by the fronts table's Supply run ladder; held off by the blockade
	// door (holdsOff) while the Threat holds the orbit.
	// ------------------------------------------------------------------

	/**
	 * What a Reinforce convoy from this donor carries at the fronts table's levers ({marines,
	 * arms}; the user, 2026-10-28): {@link #leverLoad} - each lever's share of what the donor
	 * spares, a donor with a Threat army of its own keeping what its front wants
	 * ({@link #handSpare}). Until 2026-10-28 the Supply run ladder asked for what the defence
	 * wanted net of what was at sea (Min), that x convoyExtraLoadFactor (Med) or everything (Max).
	 */
	public static float[] reinforceLoad(MarketAPI donor, MarketAPI besieged, int[] levers) {
		if (donor == null || besieged == null) return new float[ThreatReserves.AID_COMMODITIES.length];
		return leverLoad(donor, levers, false);
	}

	/**
	 * The same-faction colony a Reinforce order would load at: the one whose
	 * {@link #reinforceLoad} is worth the most (marines first, as cargoValue weighs), a colony
	 * that is not itself a staging base before one that is; null when nothing can be spared.
	 * With the Marines lever on, a donor with no marines to send is no donor, as
	 * ThreatAid.quoteBattle rules for an ally (Haven, 2026-10-28: Max offered "0 marines and 945
	 * heavy armaments" from Arkoman, whose 1,548 all hold its own front). No range for the
	 * player's hand orders (as {@link #stageDonor}).
	 */
	public static MarketAPI reinforceDonor(MarketAPI besieged, FactionAPI faction, int[] levers) {
		if (besieged == null || faction == null || !ThreatIncConfig.convoyEnabled()) return null;
		if (besieged.getStarSystem() == null || allNone(levers)) return null;
		if (!ThreatGroundFronts.isThreatOwned(ThreatGroundFronts.getFront(besieged.getId()))) return null;
		MarketAPI best = null;
		float bestValue = 0f;
		boolean bestIsStaging = true;
		for (MarketAPI donor : ThreatReserves.marketsOf(faction.getId())) {
			if (donor == besieged || donor.getStarSystem() == null) continue;
			if (sealed(donor)) continue; // the door shuts both ways (2026-10-31)
			if (Misc.getDistanceLY(donor.getStarSystem().getLocation(),
					besieged.getStarSystem().getLocation()) > stockReachLY(donor)) continue;
			float[] load = reinforceLoad(donor, besieged, levers);
			if (levers[0] > 0 && load[0] < 1f) continue;
			float value = cargoValue(load[0], load[1], 0f, 0f);
			if (value <= 0f) continue;
			boolean staging = stagingHive(donor) != null;
			if (best != null && staging && !bestIsStaging) continue;
			if (best != null && staging == bestIsStaging && value <= bestValue) continue;
			best = donor;
			bestValue = value;
			bestIsStaging = staging;
		}
		return best;
	}

	/** The board's Reinforce order to the player's own colony: the convoy, or null when none can sail. */
	public static Convoy reinforceTo(MarketAPI besieged, FactionAPI faction, int[] levers, Random random) {
		MarketAPI donor = reinforceDonor(besieged, faction, levers);
		if (donor == null) return null;
		return dispatch(ThreatBases.of(donor), ThreatBases.of(besieged), faction,
				reinforceLoad(donor, besieged, levers), random, null, false);
	}

	/** Why no Reinforce convoy can sail to this colony at the fronts table's levers - the button's disabled tooltip and the Confirm. {@code whose} is "yours" or the faction's name. */
	public static String reinforceOffReason(MarketAPI besieged, int[] levers, String whose) {
		String name = besieged != null ? besieged.getName() : "the world";
		if (!ThreatIncConfig.convoyEnabled()) return "Convoys are disabled in the mod settings.";
		if (besieged != null && !ThreatGroundFronts.isThreatOwned(ThreatGroundFronts.getFront(besieged.getId()))) {
			return "No Threat army on " + name + ".";
		}
		if (allNone(levers)) return "Marines and Arms are both at None.";
		boolean marines = levers[0] > 0;
		String held = "";
		if (marines && besieged != null && besieged.getFaction() != null) {
			for (MarketAPI m : ThreatReserves.marketsOf(besieged.getFaction().getId())) {
				if (m == besieged || !ThreatGroundFronts.hasFront(m)) continue;
				float kept = ThreatReserves.frontKeep(m, Commodities.MARINES);
				if (kept >= 1f) held += " " + m.getName() + "'s " + Misc.getWithDGS((int) kept) + " hold its own front.";
			}
		}
		return "No colony of " + whose + " can spare " + (marines ? "marines" : "heavy armaments") + " for " + name + "." + held
				+ (besieged != null && besieged.getFaction() != null ? sealedNote(besieged.getFactionId()) : "");
	}

	/**
	 * Stock a colony gives an invaded own world (HOME UNDER ATTACK, the user 2026-10-20): everything above its
	 * floor. The donor keep and a staging base's commitment are a siege's, and no siege is staged while a home
	 * world is under a Threat army - hw240c: Ragnar Complex kept 9,326 marines for the Hegemony's landing plays
	 * while Jangala and Yama fell with 200-370. A world under a front gives nothing, as in {@link #spare}. With
	 * the knob off, {@link #spare}. THE DRIBBLE (the user, 2026-10-28: "the bug is the dribble.
	 * All marines available should be brought" - hw302a Cibola took 13,887 marines in 112 convoys of
	 * 100-240 and lost 5 of 5 while Salamanca sat on 7,315): under reliefBringsAll the same rule
	 * stands on its own, whatever the home-under-attack bundle says.
	 */
	public static float reliefSpare(MarketAPI donor, String commodityId) {
		if (!ThreatIncConfig.homeUnderAttack() && !ThreatIncConfig.reliefBringsAll()) return spare(donor, commodityId);
		if (donor == null) return 0f;
		if (ThreatGroundFronts.hasFront(donor)) return frontWorldSpare(donor, commodityId);
		return Math.max(0f, ThreatReserves.stock(donor.getId(), commodityId) - ThreatReserves.floor(donor, commodityId));
	}

	/**
	 * What a colony with an army on its own surface can still spare: heavy armaments above
	 * what its own defenders want banked ({@link ThreatGroundFronts#defenderArmsWant},
	 * frontResupplyDays of their burn) and its floor, and marines above what its ground
	 * victory wants deployed ({@link ThreatGroundFronts#deployWant}, the user 2026-10-24:
	 * "Rest can still continue to be staged for expedition") - nothing else, its fuel and
	 * supplies provision its relief. The user, Sindria 2026-10-24:
	 * "sindrias front ran out of arms despite all its nearby colonies having plenty ...
	 * volturn is adjacent with 1800 arms" - Volturn was the Diktat's one armaments maker,
	 * under invasion itself, and a front world gave nothing at all.
	 */
	public static float frontWorldSpare(MarketAPI donor, String commodityId) {
		if (donor == null) return 0f;
		float keep;
		if (Commodities.HAND_WEAPONS.equals(commodityId)) {
			keep = ThreatGroundFronts.defenderArmsWant(donor);
		} else if (Commodities.MARINES.equals(commodityId)) {
			keep = ThreatGroundFronts.deployWant(donor);
		} else {
			return 0f;
		}
		keep = Math.max(keep, ThreatReserves.floor(donor, commodityId));
		return Math.max(0f, ThreatReserves.stock(donor.getId(), commodityId) - keep);
	}

	/** Stock a colony can spare: what it holds above its keep fraction of its own months basis (ThreatReserves.monthsBasis), plus a staging base's own siege needs. */
	public static float spare(MarketAPI donor, String commodityId) {
		if (donor != null && !Commodities.SHIPS.equals(commodityId)) {
			// its navy's funded mission takes all it holds (navyGives); while that navy saves, nothing else is spared
			if (donor.getFactionId() != null && donor.getFactionId().equals(ThreatReserves.navyScope)) return navyGives(donor, commodityId);
			if (ThreatReserves.held(donor)) return 0f;
		}
		return spareOf(donor, commodityId);
	}

	/** {@link #spare} whatever the navy holds: a forward base's feeding reads it (upkeep is never held). */
	public static float spareOf(MarketAPI donor, String commodityId) {
		// ship hulls: the faction's built navy at its hull port (ThreatHulls.spareUnits), no reserve
		if (Commodities.SHIPS.equals(commodityId)) return ThreatHulls.spareUnits(donor);
		// a colony under a ground front gives nothing but the heavy armaments above its own
		// defenders' want (frontWorldSpare, 2026-10-24), as it gives no siege
		// (IncursionManager.siegeDonors): its depot arms the defence and
		// provisions its relief. Nachiketa shipped 2,287 fuel to its staging
		// base with a swarm on it and relief then had nothing to sail on (2026-09-29)
		if (ThreatGroundFronts.hasFront(donor)) return frontWorldSpare(donor, commodityId);
		// a staging base keeps its own siege's needs, then gives like any donor.
		// A player base has no staging bank (its stockpile is vanilla's), so its
		// staging target is kept here: without it two player staging bases each
		// shipped the other everything above half its cap, every month (rc1 review)
		float bank = donor.isPlayerOwned() ? stagingTarget(donor, commodityId)
				: ThreatReserves.stagingBank(donor, commodityId);
		float keep = ThreatReserves.monthsBasis(donor, commodityId) * ThreatIncConfig.donorKeepFraction() + bank;
		// and what a garrison's voyage from it waits on (stagingTargets), which
		// is outside the bank so the voyage can spend it
		if (!donor.isPlayerOwned()) keep = Math.max(keep, stagingTarget(donor, commodityId));
		// a forward base's feeding credit is its size upkeep, never a donor's spare (ThreatFeeding, 2026-10-18)
		if (Commodities.SUPPLIES.equals(commodityId)) keep += ThreatFeeding.credit(donor);
		return Math.max(0f, ThreatReserves.stock(donor.getId(), commodityId) - keep);
	}

	/**
	 * What a donor may send a base of one commodity: all it can spare
	 * (2026-09-29: it was clipped to a hull load, convoyMarineCapacity /
	 * convoyCargoCapacity; the fleet now grows to the load in
	 * {@link #fitHulls}). The old EQUALISATION rule (never more than half the gap
	 * between the two stocks, 2026-09-04) is gone: it existed because every
	 * military world was a staging base and they shipped the same goods past
	 * each other, and it made concentrating at one base impossible - the
	 * receiver could never hold more than its donors. Now only the faction's
	 * nearest base for a hive stages ({@link #stagingHive}) and a staging
	 * base donates only what it holds above its own siege's needs
	 * ({@link #spare}; until 2026-09-24 it never donated), so no colony is
	 * both short of a commodity and sparing it: the traffic in each
	 * commodity has one direction and needs no damping. A relay adds what it
	 * holds for this base ({@link #relayHold}): the stock it was stocked with
	 * to pass on, which it spares no one else.
	 */
	public static float sendable(MarketAPI donor, MarketAPI base, String commodityId) {
		return spare(donor, commodityId) + relayHold(donor, base, commodityId);
	}

	/**
	 * The least worth a sailing from this donor (a floor, not a cap):
	 * convoyMinLoadFraction of a reference load, or of what the donor spares
	 * over its months basis (its basis above its keep) when that is smaller.
	 * Before 2026-09-05 it was the fraction of a hull load alone - 1,000
	 * marines or 3,000 units at the defaults - which no colony's reserve ever
	 * reached, so nothing sailed.
	 */
	public static float minLoad(MarketAPI donor, String commodityId) {
		float fullSpare = ThreatReserves.monthsBasis(donor, commodityId)
				* (1f - ThreatIncConfig.donorKeepFraction());
		return ThreatIncConfig.convoyMinLoadFraction()
				* Math.min(capacityFor(commodityId), Math.max(0f, fullSpare));
	}

	/** The planner's donor: the colony whose stock reaches the base (stockReachLY; the player's at any range) with the most to send; a staging base counts what it holds above its own siege's needs. */
	protected static MarketAPI pickDonor(List<MarketAPI> markets, MarketAPI base, String commodityId) {
		return pickDonor(markets, base, commodityId, null);
	}

	/** As above, passing over the donors in {@code skip} (those already drawn on this pass). */
	protected static MarketAPI pickDonor(List<MarketAPI> markets, MarketAPI base, String commodityId,
			java.util.Set<MarketAPI> skip) {
		MarketAPI best = null;
		float bestSend = 0f;
		for (MarketAPI donor : markets) {
			if (donor == base || donor.getStarSystem() == null) continue;
			if (skip != null && skip.contains(donor)) continue;
			if (sealed(donor)) continue; // the door shuts both ways (2026-10-31)
			// a donor reaches as far as its own fuel pays (stagingBaseFor)
			float reach = base.isPlayerOwned() ? Float.MAX_VALUE : stockReachLY(donor);
			if (Misc.getDistanceLY(donor.getStarSystem().getLocation(),
					base.getStarSystem().getLocation()) > reach) continue;
			float s = sendable(donor, base, commodityId);
			if (s > bestSend) {
				bestSend = s;
				best = donor;
			}
		}
		// not worth a sailing
		// a navy's funded mission takes any load: the least worth a sailing would leave its base just short
		if (best != null && (ThreatReserves.navyScope != null ? bestSend < 1f : bestSend < minLoad(best, commodityId))) return null;
		return best;
	}

	/**
	 * Builds the convoy fleet at the donor, loads the cargo aboard (clamped to
	 * what the hulls can actually carry), draws exactly that from the donor's
	 * reserve, and sends it to the base.
	 */
	public static Convoy dispatch(MarketAPI donor, MarketAPI base, FactionAPI faction,
			float[] load, Random random) {
		return dispatch(donor, base, faction, load, random, null, false);
	}

	/**
	 * As above, bound for another faction's colony: an ally's help, or the
	 * player's aid (docs/player-aid.md). A player convoy is fitted to the
	 * donor's free capacity first and held on the ledger once loaded.
	 */
	public static Convoy dispatch(MarketAPI donor, MarketAPI base, FactionAPI faction,
			float[] load, Random random, String recipientFactionId, boolean aid) {
		return dispatch(ThreatBases.of(donor), ThreatBases.of(base), faction, load, random,
				recipientFactionId, aid);
	}

	public static Convoy dispatch(ThreatBases.Base donor, MarketAPI base, FactionAPI faction,
			float[] load, Random random, String recipientFactionId, boolean aid) {
		return dispatch(donor, ThreatBases.of(base), faction, load, random, recipientFactionId, aid);
	}

	/**
	 * The convoy itself, from either kind of base: a colony, or an outpost
	 * shipping its stockpile home ({@link #planOutpostReturns}). An outpost has
	 * no capacity ledger and no floor, so its whole stock is loadable, and no
	 * economy, so its hulls are built without a market's quality or size.
	 *
	 * <p>A load past what one fleet under vanilla's maxShipsInAIFleet carries
	 * sails as several convoys in parallel (2026-09-29: fitHulls grew one
	 * fleet to 50-100 ships for a whole shortfall), each paying its own
	 * escort, tracked, and settled like any other; the first is returned,
	 * with the whole sailing on {@link Convoy#sailing}. The total shipped is
	 * the load - only its division into fleets changes.
	 */
	public static Convoy dispatch(ThreatBases.Base donor, ThreatBases.Base base, FactionAPI faction,
			float[] load, Random random, String recipientFactionId, boolean aid) {
		if (donor == null || base == null || faction == null) return null;
		if (sealed(donor)) { // the door shuts both ways (2026-10-31)
			ThreatIncConfig.log("Convoy refused at " + donor.name() + ": blockaded by the Threat, nothing leaves (" + faction.getId() + " -> " + base.name() + ")");
			return null;
		}
		// a player colony's convoy stays the hulls its free points bought - the
		// load is clamped to what they carry, the fleet is never grown past the
		// ledger (nothing sails over-extended), and it is never split; NPC
		// convoys and outpost returns grow to fit their load
		boolean ledger = faction.isPlayerFaction() && donor.market != null && !ThreatHulls.enabled();
		if (ledger) {
			// the colony's own hulls: staged warships never fold into a convoy
			load = ThreatAidCapacity.fitLoad(ThreatAidCapacity.ownFreeFP(donor.market), load);
		}
		if (donor.starSystem() == null || donor.entity() == null || base.entity() == null) return null;
		if (load[0] <= 0f && load[1] + load[2] + load[3] + hullsIn(load) <= 0f) return null;

		// (2026-09-29: closed economy) a convoy's voyage and escort are what the donor pays for
		// beside the cargo - the player's too since 2026-10-31 (the user: "sending supply convoys
		// do they consume supplies and fuel? they probably should"); the ledger holds the
		// player's hulls as before
		boolean paysEscort = true;
		float ly = Misc.getDistanceLY(donor.hyperLoc(), base.hyperLoc());
		if (ledger) {
			Hulls h = buildHulls(donor, faction, load, load, ly, paysEscort, false, false, random);
			return h != null ? sail(h, donor, base, faction, paysEscort, ly, recipientFactionId, aid, random) : null;
		}
		float[] remaining = load.clone();
		Split split = new Split(load);
		Convoy lead = null;
		float[] sailed = new float[load.length];
		int fleets = 0;
		// ends: every convoy that sails carries its whole ask of at least one
		// unit or the loop stops (sailed()), and the load is finite
		while (true) {
			Hulls h = nextHulls(split, remaining, donor, faction, ly, paysEscort, false, random);
			if (h == null) break;
			Convoy c = sail(h, donor, base, faction, paysEscort, ly, recipientFactionId, aid, random);
			if (c == null) break;
			if (lead == null) lead = c;
			fleets++;
			if (!sailed(h, c, remaining, sailed)) break;
		}
		if (lead != null && fleets > 1) {
			lead.sailing = sailed;
			ThreatIncConfig.log("Convoy split: " + faction.getId() + " " + donor.name() + " -> " + base.name()
					+ " in " + fleets + " fleets (" + (int) sailed[0] + " marines, " + (int) sailed[1]
					+ " armaments, " + (int) sailed[2] + " fuel, " + (int) sailed[3] + " supplies"
					+ (hullsIn(sailed) > 0f ? ", " + (int) hullsIn(sailed) + " ship hulls" : "") + ")");
		}
		return lead;
	}

	/**
	 * Books what one fleet of a sailing loaded: into {@code sailed}, off
	 * {@code remaining}. True while another fleet should follow - this one
	 * took its whole ask and something is left; a fleet that came up short
	 * (the donor ran dry, or no hull of the role was to be had) ends the
	 * sailing, and the rest waits for the next pass.
	 */
	protected static boolean sailed(Hulls h, Convoy c, float[] remaining, float[] sailed) {
		float[] got = {c.marines, c.armaments, c.fuel, c.supplies, c.ships};
		boolean whole = true;
		boolean left = false;
		for (int i = 0; i < remaining.length; i++) {
			sailed[i] += got[i];
			// what the escort burnt of the load is gone, not left for the next fleet
			// (burnt is fuel and supplies only; a 5-long load's ship hulls burn nothing)
			float burnt = h.burnt != null && i >= 2 && i - 2 < h.burnt.length ? h.burnt[i - 2] : 0f;
			remaining[i] = Math.max(0f, remaining[i] - got[i] - burnt);
			// loads are whole units: an ask of 40.6 is met by 40
			if (got[i] < (float) Math.floor(h.ask[i])) whole = false;
			if (remaining[i] >= 1f) left = true;
		}
		return whole && left;
	}

	/** One convoy of the sailing: the escort paid for, the fleet placed at the donor, loaded, and sent. */
	protected static Convoy sail(Hulls h, ThreatBases.Base donor, ThreatBases.Base base, FactionAPI faction,
			boolean paysEscort, float ly, String recipientFactionId, boolean aid, Random random) {
		CampaignFleetAPI fleet = h.fleet;
		StarSystemAPI system = donor.starSystem();
		SectorEntityToken from = donor.entity();
		SectorEntityToken to = base.entity();
		// paid before the cargo is drawn: it was sized on the stock beside the
		// load, and what it burnt of the load does not sail
		float escort = builtEscort(h);
		if (paysEscort) {
			float[] paid = payEscort(fleet, donor, escort, ly, h.ask);
			if (paid == null) {
				// the hulls built want more voyage fuel than the donor has: nothing drawn, nothing placed
				logHeld(donor, ly, fleet.getFleetPoints());
				return null;
			}
			burn(h, paid);
		}
		float[] load = h.ask;

		system.addEntity(fleet);
		fleet.setLocation(from.getLocation().x, from.getLocation().y);
		fleet.setName(aid ? "Aid Convoy" : "Supply Convoy");
		fleet.setNoFactionInName(false);
		fleet.getMemoryWithoutUpdate().set(CONVOY_FLAG, true);
		fleet.getMemoryWithoutUpdate().set(MemFlags.MEMORY_KEY_TRADE_FLEET, true);
		fleet.getMemoryWithoutUpdate().set(MemFlags.MEMORY_KEY_LOW_REP_IMPACT, true);

		// load what fits; draw only what was loaded
		CargoAPI cargo = fleet.getCargo();
		Convoy c = new Convoy();
		c.fleet = fleet;
		c.factionId = faction.getId();
		c.fromMarketId = donor.id();
		c.toMarketId = base.id();
		c.departedTimestamp = Global.getSector().getClock().getTimestamp();
		c.recipientFactionId = recipientFactionId;
		c.aid = aid;

		int m = (int) Math.min(load[0], cargo.getFreeCrewSpace());
		if (m > 0) {
			// aboard is what was drawn: a donor holding less than asked sails less
			int taken = (int) ThreatReserves.draw(donor.id(), Commodities.MARINES, m);
			if (taken > 0) cargo.addMarines(taken);
			c.marines = taken;
		}
		c.armaments = loadCommodity(cargo, donor.id(), Commodities.HAND_WEAPONS, load[1]);
		c.fuel = loadCommodity(cargo, donor.id(), Commodities.FUEL, load[2]);
		c.supplies = loadCommodity(cargo, donor.id(), Commodities.SUPPLIES, load[3]);
		// ship hulls come out of the donor faction's built navy (ThreatHulls.give), as units in the hold -
		// or, between two of the player's colonies, off the donor's own share (ThreatHulls.takeShare, 2026-10-28)
		int hulls = (int) Math.min(hullsIn(load), cargo.getSpaceLeft());
		if (hulls > 0) {
			boolean ownMove = recipientFactionId == null && faction.isPlayerFaction() && donor.market != null
					&& donor.market.isPlayerOwned() && base.market != null && base.market.isPlayerOwned();
			int taken = ownMove ? ThreatHulls.takeShare(donor.market, hulls, ThreatAidCapacity.convoyPoints(load))
					: ThreatHulls.give(faction.getId(), hulls);
			if (taken > 0) cargo.addCommodity(Commodities.SHIPS, taken);
			c.ships = taken;
			c.ownHulls = ownMove && taken > 0;
		}
		if (c.marines <= 0f && c.armaments <= 0f && c.fuel <= 0f && c.supplies <= 0f && c.ships <= 0f) {
			refundEscort(fleet, donor);
			Misc.fadeAndExpire(fleet);
			return null;
		}

		fleet.addAssignment(FleetAssignment.GO_TO_LOCATION, to, 1000f,
				"carrying war materiel to " + base.name());
		fleet.addAssignment(FleetAssignment.GO_TO_LOCATION_AND_DESPAWN, from, 1000f,
				"returning to " + donor.name());
		all().add(c);
		if (faction.isPlayerFaction() && donor.market != null && !ThreatHulls.enabled()) {
			float[] loaded = {c.marines, c.armaments, c.fuel, c.supplies};
			ThreatAidCapacity.commit(donor.market, ThreatAidCapacity.convoyPoints(loaded), fleet,
					"convoy to " + base.name());
		}

		ThreatIncConfig.log("Convoy dispatched: " + faction.getId() + " " + donor.name()
				+ " -> " + base.name() + " (" + (int) c.marines + " marines, "
				+ (int) c.armaments + " armaments, " + (int) c.fuel + " fuel, "
				+ (int) c.supplies + " supplies; escort " + (int) escort + " FP, "
				+ fleet.getFleetData().getNumMembers() + " ships)");
		// the hive may come for it - with the swarm's fog on, once it sees it (ThreatRaiders.sweep)
		if (!ThreatIncConfig.swarmFogOfWar()) ThreatRaiders.consider(c, random);
		return c;
	}

	/**
	 * After an off-screen fight vanilla removes hulls but not their cargo:
	 * trim what is aboard to what the surviving ships can carry, so losses
	 * are a fraction of the load (Blackett's constant loss per attack), not
	 * nothing-or-everything. Marines beyond the berths, then provisions
	 * beyond the holds, cheapest first.
	 */
	protected static void trimToHulls(Convoy c) {
		CargoAPI cargo = c.fleet.getCargo();
		int overCrew = -cargo.getFreeCrewSpace();
		if (overCrew > 0) {
			int drop = Math.min(cargo.getMarines(), overCrew);
			if (drop > 0) {
				cargo.removeMarines(drop);
				ThreatIncConfig.log("Convoy mauled: " + drop + " marines lost with their transports ("
						+ c.fromName() + " -> " + c.toName() + ")");
			}
		}
		float over = cargo.getSpaceUsed() - cargo.getMaxCapacity();
		if (over <= 0f) return;
		String[] order = {Commodities.SUPPLIES, Commodities.FUEL, Commodities.HAND_WEAPONS};
		for (String id : order) {
			if (over <= 0f) break;
			float have = cargo.getCommodityQuantity(id);
			float drop = Math.min(have, over);
			if (drop > 0f) {
				cargo.removeCommodity(id, drop);
				over -= drop;
				ThreatIncConfig.log("Convoy mauled: " + (int) drop + " " + id + " lost with their "
						+ "freighters (" + c.fromName() + " -> " + c.toName() + ")");
			}
		}
	}

	/**
	 * Adds the faction's own personnel, freighter and tanker hulls until the
	 * load fits (2026-09-24). The fleet is built to about a point of hull per
	 * 40 marines / 60 units, but an NPC navy's fleet-size multiplier and the
	 * hulls vanilla happens to pick left convoys with a few dozen free
	 * berths: 300 marines planned, 19 to 76 loaded, the rest left behind.
	 * A bigger load now means a bigger, slower convoy, as it should. Not
	 * for a player colony's logistics convoy: its hulls are what its free
	 * fleet points bought (ThreatAidCapacity.fitLoad), and growing them would
	 * sail more than the ledger holds. Front runs, which the ledger does not
	 * hold, grow for everyone (2026-09-29). Never past vanilla's
	 * maxShipsInAIFleet ({@link #fleetShipLimit}): a load that needs more
	 * sails in several fleets ({@link #nextHulls}). The dispatch log carries
	 * the ship count; the split search builds fleets it drops, so nothing is
	 * logged here.
	 */
	protected static void fitHulls(CampaignFleetAPI fleet, FactionAPI faction, float marines,
			float cargoUnits, float fuel, Random random) {
		CargoAPI cargo = fleet.getCargo();
		int limit = fleetShipLimit();
		// each pass runs until the load fits or the fleet is at the ship limit
		// (2026-09-29: MAX_FIT_HULLS, 12 a pass, silently cut a big load to what
		// 12 more hulls held). It also stops when no hull of the role can be
		// added, or when one was added and the room did not grow - so it always
		// ends: every turn that continues adds a ship toward the limit
		while (cargo.getFreeCrewSpace() < marines && fleet.getFleetData().getNumMembers() < limit) {
			float room = cargo.getFreeCrewSpace();
			if (!addHull(fleet, faction, marines - room, 400f, 150f, ShipRoles.PERSONNEL_LARGE,
					ShipRoles.PERSONNEL_MEDIUM, ShipRoles.PERSONNEL_SMALL, random)) break;
			if (cargo.getFreeCrewSpace() <= room) break;
		}
		while (cargo.getSpaceLeft() < cargoUnits && fleet.getFleetData().getNumMembers() < limit) {
			float room = cargo.getSpaceLeft();
			if (!addHull(fleet, faction, cargoUnits - room, 1000f, 300f, ShipRoles.FREIGHTER_LARGE,
					ShipRoles.FREIGHTER_MEDIUM, ShipRoles.FREIGHTER_SMALL, random)) break;
			if (cargo.getSpaceLeft() <= room) break;
		}
		while (cargo.getFreeFuelSpace() < fuel && fleet.getFleetData().getNumMembers() < limit) {
			float room = cargo.getFreeFuelSpace();
			if (!addHull(fleet, faction, fuel - room, 1000f, 300f, ShipRoles.TANKER_LARGE,
					ShipRoles.TANKER_MEDIUM, ShipRoles.TANKER_SMALL, random)) break;
			if (cargo.getFreeFuelSpace() <= room) break;
		}
	}

	// ------------------------------------------------------------------
	// splitting a load across fleets (2026-09-29: vanilla's ship limit)
	// ------------------------------------------------------------------

	/** The most ships an AI fleet may have: vanilla's maxShipsInAIFleet, an engine limit. */
	public static int fleetShipLimit() {
		return Math.max(1, Global.getSettings().getInt("maxShipsInAIFleet"));
	}

	/** One convoy fleet built for an ask, not yet paid for, placed or loaded. */
	protected static class Hulls {
		CampaignFleetAPI fleet;
		/** What this fleet is to carry, in ThreatReserves.COMMODITIES order. */
		float[] ask;
		/** The escort points it was built with. */
		float escort;
		/** {fuel, supplies} its escort burnt of the ask (payEscort), or null. */
		float[] burnt;
	}

	/** Takes what the escort burnt off the fleet's ask: that cargo does not sail. */
	protected static void burn(Hulls h, float[] burnt) {
		if (burnt == null || (burnt[0] <= 0f && burnt[1] <= 0f)) return;
		h.burnt = burnt;
		h.ask = h.ask.clone();
		h.ask[2] = Math.max(0f, h.ask[2] - burnt[0]);
		h.ask[3] = Math.max(0f, h.ask[3] - burnt[1]);
	}

	/**
	 * Builds one convoy fleet at {@code from} for {@code ask}: freighters
	 * sized to the cargo, transports to the troops (roughly one point of hull
	 * per 60 units / 40 marines, so the load actually fits; a front run's at
	 * least ten points each, as it always sailed), and an escort by cargo value
	 * (docs/design-theory.md 8.2, Blackett: a rich convoy is a real fleet, a
	 * trickle sails with a picket) - an NPC's only as much as the donor pays
	 * for (paidEscort) with the {@code reserve} of fuel and supplies it ships
	 * as cargo; null when the donor cannot pay the voyage (paysVoyage). With
	 * {@code grow}, fitHulls adds hulls up to the ship
	 * limit. Nothing is paid, placed or drawn here: a fleet the split search
	 * passes over is simply dropped.
	 */
	protected static Hulls buildHulls(ThreatBases.Base from, FactionAPI faction, float[] ask, float[] reserve,
			float ly, boolean paysEscort, boolean frontRun, boolean grow, Random random) {
		return buildHulls(from, faction, ask, reserve, ly, paysEscort, frontRun, grow, 0f, random);
	}

	/** As above, with an escort of at least {@code minEscort} points asked for (a founding convoy's guard, dispatchFounding). */
	protected static Hulls buildHulls(ThreatBases.Base from, FactionAPI faction, float[] ask, float[] reserve,
			float ly, boolean paysEscort, boolean frontRun, boolean grow, float minEscort, Random random) {
		float escort = Math.max(minEscort, ThreatIncConfig.convoyEscortFP() + escortForValue(ask));
		if (paysEscort) {
			// a supply fleet goes wherever its fuel takes it and no further (the
			// radius abolished, 2026-10-01): a voyage unpaid stays home, and the
			// escort shrinks to what is paid, to none - but never under the minimum asked
			// for: that part's voyage is the caller's to pay (a founding kit's guard,
			// dispatchFounding pays it from the garrison pool or sails nothing).
			// The voyage is the hulls' that will sail (hullPoints, 2026-10-31 afternoon)
			float fpEst = hullPoints(ask, frontRun, escort);
			if (!paysVoyage(from, ly, at(reserve, 2), fpEst)) {
				logHeld(from, ly, fpEst);
				return null;
			}
			escort = Math.max(minEscort, paidEscort(from, escort, ly, at(reserve, 2), at(reserve, 3)));
		}
		float cargoUnits = at(ask, 1) + at(ask, 2) + at(ask, 3) + hullsIn(ask);
		float freighterPts = Math.max(10f, cargoUnits / 60f);
		float tankerPts = at(ask, 2) > 0f ? Math.max(5f, at(ask, 2) / 100f) : 0f;
		float transportPts = at(ask, 0) > 0f || frontRun ? Math.max(10f, at(ask, 0) / 40f) : 0f;
		FleetParamsV3 params = new FleetParamsV3(from.sourceMarket(), from.hyperLoc(),
				faction.getId(), null, FleetTypes.SUPPLY_FLEET,
				escort, freighterPts, tankerPts, transportPts, 0f, 0f, 0f);
		// a convoy is exactly the hulls the ledger sized and the escort it pays
		// for: vanilla's own fleet-size scaling is off for NPC navies too
		// (2026-09-29: closed economy - the multiplier's share of the escort was
		// unpaid; it was on even for the player's front runs)
		params.ignoreMarketFleetSizeMult = true;
		CampaignFleetAPI fleet = FleetFactoryV3.createFleet(params);
		if (fleet == null || fleet.isEmpty()) return null;
		ThreatFleetComposer.beltGuard(fleet);
		if (grow) fitHulls(fleet, faction, ask[0], ask[1] + ask[3] + hullsIn(ask), ask[2], random);
		Hulls h = new Hulls();
		h.fleet = fleet;
		h.ask = ask;
		h.escort = escort;
		return h;
	}

	/** The escort points a load's cargo value calls for, over the convoyEscortFP every convoy sails with. */
	protected static float escortForValue(float[] ask) {
		return cargoValue(ask) / 1000f * ThreatIncConfig.convoyEscortPerThousand();
	}

	/**
	 * The escort points the donor pays for: those asked, or - vanilla pruned
	 * the fleet to maxShipsInAIFleet - only what was built (as
	 * ThreatFleetOrders' relief pays, ThreatSoftening.BUILT_SHORT).
	 */
	protected static float builtEscort(Hulls h) {
		float built = ThreatSoftening.combatFP(h.fleet);
		return built < h.escort * ThreatSoftening.BUILT_SHORT ? built : h.escort;
	}

	/** The smallest share of its ask the fleet's berths, hold or tanks take; 1 or more when it takes the whole. */
	protected static float holds(CampaignFleetAPI fleet, float[] ask) {
		CargoAPI cargo = fleet.getCargo();
		float share = Float.MAX_VALUE;
		if (ask[0] >= 1f) share = Math.min(share, cargo.getFreeCrewSpace() / ask[0]);
		float hold = ask[1] + ask[3] + hullsIn(ask);
		if (hold >= 1f) share = Math.min(share, cargo.getSpaceLeft() / hold);
		if (ask[2] >= 1f) share = Math.min(share, cargo.getFreeFuelSpace() / ask[2]);
		return Math.max(0f, share);
	}

	/** How close the split search brings the share it sails to the share known not to fit. */
	protected static final float SPLIT_PRECISION = 1.25f;

	/**
	 * The split search's state across one sailing: shares of the whole load
	 * one fleet was seen to carry within the ship limit, and not to. The next
	 * fleet starts from the share the last one carried, so a long sailing
	 * builds once per fleet after the first.
	 */
	protected static class Split {
		final float[] load;
		/** The largest share seen to fit one fleet; 0 = none yet. */
		float fits = 0f;
		/** The smallest share seen not to; Float.MAX_VALUE = none yet. */
		float over = Float.MAX_VALUE;

		Split(float[] load) {
			this.load = load.clone();
		}
	}

	/**
	 * The next fleet of a sailing: built for the largest share of the load
	 * that one fleet carries within vanilla's ship limit, as near as
	 * SPLIT_PRECISION - the whole of {@code remaining} when that fits, as it
	 * nearly always does. A share that does not fit is dropped unpaid; the
	 * search narrows from what the fleet held (a fleet that held 40% of the
	 * ask tries 40%), then halves the gap between the share that fits and the
	 * one that did not. A fleet under the limit that still cannot hold its
	 * ask found no more hulls of the role, and sails with what fits, as
	 * before the split. Null if nothing could be built.
	 *
	 * <p>Ends: while nothing fits, each probe asks at most 0.8 of the last,
	 * and an ask under one unit counts as a fit; once one fits, each probe
	 * halves the log of over/fits until it is within SPLIT_PRECISION.
	 */
	protected static Hulls nextHulls(Split split, float[] remaining, ThreatBases.Base from,
			FactionAPI faction, float ly, boolean paysEscort, boolean frontRun, Random random) {
		int limit = fleetShipLimit();
		Hulls best = null;
		float share = split.fits > 0f ? split.fits : 1f;
		while (true) {
			float[] ask = new float[remaining.length];
			boolean whole = true;
			float units = 0f;
			for (int i = 0; i < ask.length; i++) {
				ask[i] = Math.min(remaining[i], share * split.load[i]);
				if (ask[i] < remaining[i]) whole = false;
				units += ask[i];
			}
			// the escort pays beside everything still to ship, not only this fleet's share
			Hulls h = buildHulls(from, faction, ask, remaining, ly, paysEscort, frontRun, true, random);
			if (h == null) return best;
			float held = holds(h.fleet, ask);
			boolean fits = held >= 1f
					|| h.fleet.getFleetData().getNumMembers() < limit
					|| units < 1f
					// the escort alone fills the fleet, and no smaller ask sheds a ship of it
					|| (held <= 0f && escortForValue(ask) < 1f);
			if (fits) {
				// every fit is at a larger share than the last: the search climbs from it
				best = h;
				split.fits = share;
				if (split.over <= share) split.over = Float.MAX_VALUE;
			} else {
				split.over = share;
				if (split.fits >= share) split.fits = 0f;
			}
			if (best != null) {
				if (whole || split.over == Float.MAX_VALUE || split.over <= split.fits * SPLIT_PRECISION) {
					return best;
				}
				share = (float) Math.sqrt(split.fits * split.over);
			} else {
				share = held > 0f ? Math.min(share * held, share * 0.8f) : share * 0.5f;
			}
		}
	}

	/** One hull of the size the shortfall calls for, falling back to smaller ones; false if none could be added. */
	protected static boolean addHull(CampaignFleetAPI fleet, FactionAPI faction, float missing,
			float largeAt, float mediumAt, String large, String medium, String small, Random random) {
		String[] roles = missing >= largeAt ? new String[] {large, medium, small}
				: missing >= mediumAt ? new String[] {medium, small, large}
				: new String[] {small, medium, large};
		for (String role : roles) {
			float fp = faction.pickShipAndAddToFleet(role, FactionAPI.ShipPickParams.priority(),
					fleet, random);
			if (fp > 0f) {
				fleet.getFleetData().setSyncNeeded();
				fleet.getFleetData().syncIfNeeded();
				return true;
			}
		}
		return false;
	}

	protected static float loadCommodity(CargoAPI cargo, String donorId, String commodityId,
			float wanted) {
		if (wanted <= 0f) return 0f;
		// fuel rides in the tanks, everything else in the hold
		float room = Commodities.FUEL.equals(commodityId) ? cargo.getFreeFuelSpace() : cargo.getSpaceLeft();
		float fits = Math.max(0f, Math.min(wanted, room));
		int units = (int) fits;
		if (units <= 0) return 0f;
		float taken = ThreatReserves.draw(donorId, commodityId, units);
		if (taken > 0f) cargo.addCommodity(commodityId, (int) taken);
		return (int) taken;
	}

	// ------------------------------------------------------------------
	// founding convoys (the user, 2026-10-11: "make humans need physical convoys to found a FB like
	// the threat has a seeding swarm")
	// ------------------------------------------------------------------

	/** Whether a founding convoy of the faction is at sea toward this hive system (ThreatFrontlines.planFor counts it as reaching the hive). */
	public static boolean foundingBoundFor(String factionId, String hiveSystemId) {
		if (hiveSystemId == null || factionId == null) return false;
		for (Convoy c : all()) {
			if (c.isFounding() && hiveSystemId.equals(c.hiveSystemId) && factionId.equals(c.factionId)) return true;
		}
		return false;
	}

	/** Whether any founding convoy is at sea to this planet (ThreatFrontlines.pickSite passes it over). */
	public static boolean foundingBoundTo(String siteId) {
		if (siteId == null) return false;
		for (Convoy c : all()) {
			if (c.isFounding() && siteId.equals(c.siteId)) return true;
		}
		return false;
	}

	/**
	 * A founding's cost with its convoy's passage beside it ({supplies, fuel}): the base escort's voyage
	 * of {@code ly} (baseEscort x escortRate), what payEscort takes from the stock beside the kit - so the
	 * payer is chosen and the kit pooled with the passage in hand (ThreatFrontlines.payer, planFor).
	 */
	public static float[] withPassage(float[] kit, float ly) {
		float[] rate = escortRate(ly);
		float base = baseEscort();
		return new float[] { kit[0] + base * rate[1], kit[1] + base * rate[0] };
	}

	/** The star system a convoy is bound for - its base's, or a founding convoy's site's; null when gone. */
	public static StarSystemAPI destinationSystem(Convoy c) {
		if (c == null) return null;
		if (c.isFounding()) {
			SectorEntityToken site = Global.getSector().getEntityById(c.siteId);
			return site != null ? site.getStarSystem() : null;
		}
		ThreatBases.Base to = ThreatBases.of(c.toMarketId);
		return to != null ? to.starSystem() : null;
	}

	/**
	 * A FOUNDING CONVOY: a forward base's kit (ThreatOutposts.linkCost - 1,500 supplies + 800 fuel and
	 * the supplies of the structures it opens with) sails from the paying base to the site in a real
	 * convoy, built and escorted as a supply convoy is (buildHulls, payEscort), and the base is founded
	 * when it arrives with the whole kit aboard (pollFounding); lost at sea, the kit is lost, as a
	 * Seeding Swarm's is. The passage is paid from the stock beside the kit: a payer that cannot pay it
	 * without eating into the kit sends nothing (a base founded short of its kit would be a paper
	 * base), and nothing is drawn. Null when nothing sailed.
	 */
	public static Convoy dispatchFounding(MarketAPI payer, PlanetAPI site, StarSystemAPI hive, FactionAPI faction,
			float[] cost, Random random) {
		ThreatBases.Base donor = ThreatBases.of(payer);
		if (donor == null || site == null || faction == null || cost == null) return null;
		StarSystemAPI system = donor.starSystem();
		SectorEntityToken from = donor.entity();
		if (sealed(donor)) return null; // the door shuts both ways (2026-10-31)
		if (system == null || from == null || site.getStarSystem() == null) return null;
		float[] load = { 0f, 0f, cost[1], cost[0] };
		float ly = Misc.getDistanceLY(donor.hyperLoc(), site.getLocationInHyperspace());
		// THE GUARD SAILS WITH THE KIT (2026-10-18 20:55, the user, option 1): a front site's escort is sized to
		// its guard (ThreatFrontlines.guardFP) and stays as the garrison when the kit lands (foundLanded,
		// adoptGarrison); a payer that cannot pay that escort sends nothing - no base lands unguarded
		float guardFP = ThreatIncConfig.frontlineGarrisonEnabled() ? ThreatFrontlines.guardFP(site, faction.getId()) : 0f;
		Hulls h = buildHulls(donor, faction, load, load, ly, true, false, true, guardFP, random);
		if (h == null) return null;
		CampaignFleetAPI fleet = h.fleet;
		float escort = builtEscort(h);
		if (guardFP > 0f && escort < guardFP * 0.95f) {
			// built and not placed: nothing paid or drawn yet (buildHulls)
			ThreatIncConfig.logQuiet("fl_guardpassage_" + faction.getId() + site.getId(), "Frontline: " + faction.getId()
					+ " cannot pay the guard's passage to " + site.getName() + " from " + payer.getName() + " ("
					+ (int) escort + " of " + (int) guardFP + " FP of escort paid)");
			return null;
		}
		// the guard part of the escort is a garrison sailing with the kit: priced and paid as sendGarrison
		// pays a guard's voyage, from the payer and the markets reaching it (ThreatFrontlines.payGuardVoyage) -
		// hw208 (22:05): paid against the payer's own stock beside the kit it was 30 of 200 FP every time and
		// 72 of 82 foundings were refused. The convoy's own escort (the rest) pays as before
		float guardPart = Math.min(guardFP, escort);
		system.addEntity(fleet);
		fleet.setLocation(from.getLocation().x, from.getLocation().y);
		burn(h, payEscort(fleet, donor, escort - guardPart, ly, h.ask));
		if (guardPart > 0f) {
			float[] gv = ThreatFrontlines.payGuardVoyage(payer, guardPart, ly);
			if (gv == null) {
				if (h.burnt != null) {
					ThreatReserves.deposit(donor.id(), Commodities.FUEL, h.burnt[0]);
					ThreatReserves.deposit(donor.id(), Commodities.SUPPLIES, h.burnt[1]);
				}
				refundEscort(fleet, donor);
				Misc.fadeAndExpire(fleet);
				float[] gc = ThreatFrontlines.voyageCost(guardPart, ly);
				ThreatIncConfig.logQuiet("fl_guardpool_" + faction.getId() + site.getId(), "Frontline: " + faction.getId()
						+ " cannot pay the guard's passage to " + site.getName() + " from " + payer.getName() + " and its pool ("
						+ (int) guardPart + " FP: " + (int) gc[0] + " fuel, " + (int) gc[1] + " supplies)");
				return null;
			}
			com.fs.starfarer.api.campaign.rules.MemoryAPI mem = fleet.getMemoryWithoutUpdate();
			ThreatReturns.provision(fleet, donor.id(), mem.getFloat(ThreatReturns.MEM_FUEL) + gv[0],
					mem.getFloat(ThreatReturns.MEM_SUPPLIES) + gv[1]);
		}
		if (h.ask[2] < cost[1] || h.ask[3] < cost[0]) {
			// the passage would come out of the kit: put back what it burnt and stay home
			if (h.burnt != null) {
				ThreatReserves.deposit(donor.id(), Commodities.FUEL, h.burnt[0]);
				ThreatReserves.deposit(donor.id(), Commodities.SUPPLIES, h.burnt[1]);
			}
			refundEscort(fleet, donor);
			Misc.fadeAndExpire(fleet);
			ThreatIncConfig.logQuiet("fl_passage_" + faction.getId() + site.getId(), "Frontline: " + faction.getId()
					+ " cannot pay the passage to " + site.getName() + " beside the kit at " + payer.getName()
					+ " (" + (int) ly + " ly)");
			return null;
		}
		// vanilla burns a fleet's hyperspace fuel from its hold (hw156's first run: 60-140 of the kit's 800
		// fuel gone on 7-11 ly, 14 of 28 kits arrived "short"): the passage billed (ThreatReturns.MEM_FUEL,
		// payEscort) sails ABOARD on top of the kit, topped up from the payer to vanilla's own estimate of
		// the trip; what the voyage leaves of it comes home with the hulls as cargo (ThreatReturns)
		float passageFuel = fleet.getMemoryWithoutUpdate().getFloat(ThreatReturns.MEM_FUEL);
		float trip = fleet.getLogistics().getFuelCostPerLightYear() * ly * 1.5f;   // 1.25 left 4 of 46 kits 10-70 fuel short (hw156)
		float topUp = 0f;
		if (passageFuel < trip) topUp = ThreatBases.draw(donor, Commodities.FUEL, trip - passageFuel);
		if (passageFuel + topUp < trip - 0.5f) {
			if (topUp > 0f) ThreatBases.deposit(donor, Commodities.FUEL, topUp);
			if (h.burnt != null) {
				ThreatReserves.deposit(donor.id(), Commodities.FUEL, h.burnt[0]);
				ThreatReserves.deposit(donor.id(), Commodities.SUPPLIES, h.burnt[1]);
			}
			refundEscort(fleet, donor);
			Misc.fadeAndExpire(fleet);
			ThreatIncConfig.logQuiet("fl_tripfuel_" + faction.getId() + site.getId(), "Frontline: " + faction.getId()
					+ " cannot fuel the trip to " + site.getName() + " from " + payer.getName() + " (" + (int) trip
					+ " fuel for " + (int) ly + " ly, " + (int) (passageFuel + topUp) + " in hand)");
			return null;
		}
		fleet.setName("Founding Convoy");
		fleet.setNoFactionInName(false);
		fleet.getMemoryWithoutUpdate().set(CONVOY_FLAG, true);
		fleet.getMemoryWithoutUpdate().set(MemFlags.MEMORY_KEY_TRADE_FLEET, true);
		fleet.getMemoryWithoutUpdate().set(MemFlags.MEMORY_KEY_LOW_REP_IMPACT, true);

		CargoAPI cargo = fleet.getCargo();
		Convoy c = new Convoy();
		c.fleet = fleet;
		c.factionId = faction.getId();
		c.fromMarketId = donor.id();
		c.siteId = site.getId();
		c.hiveSystemId = hive != null ? hive.getId() : null;
		c.departedTimestamp = Global.getSector().getClock().getTimestamp();
		c.fuel = loadCommodity(cargo, donor.id(), Commodities.FUEL, cost[1]);
		c.supplies = loadCommodity(cargo, donor.id(), Commodities.SUPPLIES, cost[0]);
		cargo.addCommodity(Commodities.FUEL, passageFuel + topUp);   // the passage, beside the kit
		if (c.fuel < cost[1] - 1f || c.supplies < cost[0] - 1f) {
			// the stock went under it (canFund read it a tick ago): the kit goes back, nothing sails
			if (c.fuel > 0f) ThreatReserves.deposit(donor.id(), Commodities.FUEL, c.fuel);
			if (topUp > 0f) ThreatBases.deposit(donor, Commodities.FUEL, topUp);
			if (c.supplies > 0f) ThreatReserves.deposit(donor.id(), Commodities.SUPPLIES, c.supplies);
			refundEscort(fleet, donor);
			Misc.fadeAndExpire(fleet);
			ThreatIncConfig.log("Frontline: " + faction.getId() + " loaded " + (int) c.supplies + " of " + (int) cost[0]
					+ " supplies for a base at " + site.getName() + " from " + payer.getName() + " - unloaded, nothing sails");
			return null;
		}

		fleet.addAssignment(FleetAssignment.GO_TO_LOCATION, site, 1000f,
				"founding a forward base at " + site.getName());
		fleet.addAssignment(FleetAssignment.GO_TO_LOCATION_AND_DESPAWN, from, 1000f,
				"returning to " + donor.name());
		all().add(c);
		ThreatIncConfig.log("Founding convoy dispatched: " + faction.getId() + " " + donor.name() + " -> "
				+ site.getName() + " in " + site.getStarSystem().getName() + " (" + (int) c.supplies + " supplies, "
				+ (int) c.fuel + " fuel + " + (int) (passageFuel + topUp) + " for the trip; escort " + (int) escort + " FP, " + fleet.getFleetData().getNumMembers()
				+ " ships, " + (int) ly + " ly)");
		// the hive may come for it - with the swarm's fog on, once it sees it (ThreatRaiders.sweep)
		if (!ThreatIncConfig.swarmFogOfWar()) ThreatRaiders.consider(c, random);
		return c;
	}

	/**
	 * A founding convoy at sea: turns for home with the kit when its site is taken (a colony, an
	 * outpost, a link of any faction), and on arrival founds the base (ThreatFrontlines.foundLanded) if
	 * the kit's supplies are still aboard - a fight at sea that took part of it sends it home short, nothing
	 * founded (no paper bases); the fuel the engine burnt sailing is the passage, not a loss. What the founding leaves aboard lands in the new base's depot, and the
	 * fleet settles at home as a supply convoy does (ThreatReturns).
	 */
	protected static void pollFounding(Convoy c) {
		CampaignFleetAPI fleet = c.fleet;
		SectorEntityToken site = Global.getSector().getEntityById(c.siteId);
		PlanetAPI planet = site instanceof PlanetAPI ? (PlanetAPI) site : null;
		FactionAPI faction = Global.getSector().getFaction(c.factionId);
		if (planet == null || faction == null || !ThreatOutposts.eligible(planet) || ThreatFrontlines.hostsLink(planet)) {
			ThreatIncConfig.log("Founding convoy turned back: " + c.factionId + " " + c.fromName() + " -> "
					+ c.toName() + ", the site is taken");
			returnHome(c);
			return;
		}
		if (!ThreatReturns.onLeg(fleet, planet, "founding a forward base at " + planet.getName())) return;
		CargoAPI cargo = fleet.getCargo();
		float[] cost = ThreatOutposts.linkCost(faction);
		float supplies = cargo.getCommodityQuantity(Commodities.SUPPLIES);
		float fuel = cargo.getCommodityQuantity(Commodities.FUEL);
		// the kit is short only if the supplies are: vanilla's engine burns the convoy's own fuel as it
		// sails (55-128 of 800 on 3-9 ly, gs1 2026-10-11), the passage dispatchFounding already paid, and a
		// fight takes supplies before fuel (trimToHulls) - so fuel alone short is that burn, and the
		// founding takes what fuel is aboard (kit + passage paid once, not the passage twice)
		if (supplies < cost[0] - 1f || fuel <= 0f) {
			ThreatIncConfig.log("Founding convoy arrived short at " + planet.getName() + ": " + c.factionId + " "
					+ (int) supplies + " of " + (int) cost[0] + " supplies, " + (int) fuel + " of " + (int) cost[1]
					+ " fuel aboard - turned for home, nothing founded");
			returnHome(c);
			return;
		}
		cargo.removeCommodity(Commodities.SUPPLIES, Math.min(supplies, cost[0]));
		cargo.removeCommodity(Commodities.FUEL, Math.min(fuel, cost[1]));
		all().remove(c);
		StarSystemAPI hive = null;
		if (c.hiveSystemId != null) {
			for (StarSystemAPI s : Global.getSector().getStarSystems()) {
				if (c.hiveSystemId.equals(s.getId())) {
					hive = s;
					break;
				}
			}
		}
		MarketAPI link = ThreatFrontlines.foundLanded(faction, planet, hive, c.fromName(), fleet, c.fromMarketId);
		if (link != null) {
			float leftS = cargo.getCommodityQuantity(Commodities.SUPPLIES);
			float leftF = cargo.getCommodityQuantity(Commodities.FUEL);
			if (leftS > 0f) cargo.removeCommodity(Commodities.SUPPLIES, leftS);
			if (leftF > 0f) cargo.removeCommodity(Commodities.FUEL, leftF);
			ThreatReserves.deposit(link.getId(), Commodities.SUPPLIES, leftS);
			ThreatReserves.deposit(link.getId(), Commodities.FUEL, leftF);
		}
		if (ThreatFrontlines.isGuard(fleet)) return;   // the escort stands as the garrison (adoptGarrison)
		ThreatBases.Base home = homeBase(c);
		if (home == null || !ThreatReturns.sendHome(fleet, c.factionId, home.id())) {
			fleet.clearAssignments();
			fleet.addAssignment(FleetAssignment.GO_TO_LOCATION_AND_DESPAWN, planet, 1000f, "standing down");
		}
	}

	// ------------------------------------------------------------------
	// resolution (fast poll)
	// ------------------------------------------------------------------

	/** Distance from the destination entity at which a convoy counts as arrived (ThreatReturns.arrived). */
	public static final float ARRIVAL_RANGE = ThreatReturns.ARRIVAL_RANGE;

	public static void poll() {
		if (all().isEmpty()) return;
		for (Convoy c : new ArrayList<Convoy>(all())) {
			CampaignFleetAPI fleet = c.fleet;
			if (fleet == null || !fleet.isAlive() || fleet.isExpired()) {
				lost(c);
				continue;
			}
			float days = Global.getSector().getClock().getElapsedDaysSince(c.departedTimestamp);
			if (days > ThreatIncConfig.convoyTimeoutDays()) {
				// (2026-09-29: closed economy) a convoy still afloat past its time is
				// not written off with its cargo: it turns for home and settles there
				// (returnHome). That is its last leg - ThreatReturns gives it
				// convoyTimeoutDays more, then despawns it - so it cannot loop
				ThreatIncConfig.log("Convoy timed out after " + (int) days + " days: " + c.factionId + " "
						+ c.fromName() + " -> " + c.toName() + ", sent home");
				returnHome(c);
				continue;
			}
			trimToHulls(c);
			if (c.isFrontRun()) {
				pollFrontRun(c);
				continue;
			}
			if (c.isFounding()) {
				pollFounding(c);
				continue;
			}
			ThreatBases.Base base = ThreatBases.of(c.toMarketId);
			if (base == null || base.entity() == null || !boundFor(c, base)) {
				// the destination fell or changed hands: turn around, stock stays aboard
				// until the fleet despawns home, where it is returned to the donor
				returnHome(c);
				continue;
			}
			SectorEntityToken to = base.entity();
			// a blockaded colony is a closed door: the convoy holds off at the
			// jump-point until the blockade lifts, or gives up (user, 2026-10-17)
			if (holdsOff(c, base)) continue;
			// vanilla ends the leg at the entity's edge and the queue falls
			// through to the despawning return: the convoy is kept on it
			if (ThreatReturns.onLeg(fleet, to, "carrying war materiel to " + base.name())) {
				arrived(c, base);
			}
		}
	}

	/**
	 * THE BLOCKADE DOOR (user, 2026-10-17: "if the colony is blockaded the resupply convoys
	 * should not be able to enter and should circle and wait until giving up after x period").
	 * A convoy inside the system of a colony the Threat blockades
	 * ({@link ThreatBlockade#penalty} above 0 - the same live weighing as the Blockaded
	 * condition, half or full) holds a passive orbit at the system's jump-point
	 * (ThreatFleetOrders.interceptPoint) instead of running in, for up to
	 * {@code convoyBlockadeWaitDays}; then it turns for home with its cargo
	 * ({@link #returnHome}). The moment the blockade lifts the leg resumes (onLeg re-sets
	 * it, the target having changed). Every plain convoy goes through here - the player's,
	 * an NPC's relief, an ally's aid; front runs have their own door ({@link #pollFrontRun}),
	 * and an outpost has no market to blockade. Returns true while the convoy is held, or
	 * was sent home.
	 */
	protected static boolean holdsOff(Convoy c, ThreatBases.Base base) {
		CampaignFleetAPI fleet = c.fleet;
		if (base.market == null || base.entity() == null) return false;
		if (fleet.getContainingLocation() != base.entity().getContainingLocation()) return false; // en route
		if (ThreatBlockade.penalty(base.market) <= 0f) {
			if (c.waitSinceTimestamp != 0L) {
				ThreatIncConfig.log("Convoy runs in to " + base.name() + ": blockade lifted after "
						+ (int) Global.getSector().getClock().getElapsedDaysSince(c.waitSinceTimestamp) + " days");
				c.waitSinceTimestamp = 0L;
			}
			return false;
		}
		long now = Global.getSector().getClock().getTimestamp();
		if (c.waitSinceTimestamp == 0L) {
			c.waitSinceTimestamp = now;
			ThreatIncConfig.log("Convoy holding off " + base.name() + ": blockaded by the Threat ("
					+ c.factionId + " " + c.fromName() + " -> " + c.toName() + ")");
		} else if (ThreatIncConfig.homeUnderAttack() && ThreatGroundFronts.hasFront(base.market)
				&& base.market.getFactionId() != null
				&& !base.market.getFactionId().equals(c.recipientFactionId != null ? c.recipientFactionId : c.factionId)) {
			// the world fell while the convoy waited: its marines go home, not to the swarm (2026-10-20)
			ThreatIncConfig.log("Convoy turns home from " + base.name() + ": the world has fallen while it waited");
			returnHome(c);
			return true;
		} else if (!(ThreatIncConfig.homeUnderAttack() && ThreatGroundFronts.hasFront(base.market))
				&& Global.getSector().getClock().getElapsedDaysSince(c.waitSinceTimestamp)
				> ThreatIncConfig.convoyBlockadeWaitDays()) {
			// (a relief to an invaded own world never gives up - HOME UNDER ATTACK, 2026-10-20 - it waits for the
			// fleets to clear the orbit; every other convoy turns home after convoyBlockadeWaitDays)
			ThreatIncConfig.log("Convoy gave up at " + base.name() + ": still blockaded after "
					+ (int) ThreatIncConfig.convoyBlockadeWaitDays() + " days");
			returnHome(c);
			return true;
		}
		SectorEntityToken door = base.starSystem() != null
				? ThreatFleetOrders.interceptPoint(base.starSystem()) : null;
		if (door == null) door = base.entity();
		com.fs.starfarer.api.campaign.ai.FleetAssignmentDataAPI a = fleet.getCurrentAssignment();
		if (a == null || a.getTarget() != door || a.getAssignment() != FleetAssignment.ORBIT_PASSIVE) {
			fleet.clearAssignments();
			fleet.addAssignment(FleetAssignment.ORBIT_PASSIVE, door, 1000f,
					"waiting off " + base.name() + ": blockaded");
		}
		return true;
	}

	protected static void arrived(Convoy c, ThreatBases.Base base) {
		CampaignFleetAPI fleet = c.fleet;
		CargoAPI cargo = fleet.getCargo();
		// whatever is still aboard - losses in transit are real losses
		int marines = cargo.getMarines();
		int armaments = (int) cargo.getCommodityQuantity(Commodities.HAND_WEAPONS);
		int fuel = (int) cargo.getCommodityQuantity(Commodities.FUEL);
		int supplies = (int) cargo.getCommodityQuantity(Commodities.SUPPLIES);
		int ships = (int) cargo.getCommodityQuantity(Commodities.SHIPS);
		if (marines > 0) cargo.removeMarines(marines);
		if (armaments > 0) cargo.removeCommodity(Commodities.HAND_WEAPONS, armaments);
		if (fuel > 0) cargo.removeCommodity(Commodities.FUEL, fuel);
		if (supplies > 0) cargo.removeCommodity(Commodities.SUPPLIES, supplies);
		if (ships > 0) cargo.removeCommodity(Commodities.SHIPS, ships);
		// a player aid convoy's standing weights are read before the goods land (ThreatNeeds.purposeWeights)
		float[] weights = null;
		if (c.recipientFactionId != null && base.market != null
				&& Global.getSector().getPlayerFaction().getId().equals(c.factionId)) {
			weights = ThreatNeeds.purposeWeights(base.market, new float[] { marines, armaments, fuel, supplies, ships });
		}
		ThreatReserves.deposit(base.id(), Commodities.MARINES, marines);
		ThreatReserves.deposit(base.id(), Commodities.HAND_WEAPONS, armaments);
		ThreatReserves.deposit(base.id(), Commodities.FUEL, fuel);
		ThreatReserves.deposit(base.id(), Commodities.SUPPLIES, supplies);
		// ship hulls go to the colony's faction's pool, not its depot (ThreatHulls); the player's own
		// share moved between two of their colonies lands as the receiver's share (2026-10-28)
		if (ships > 0 && base.market != null && c.ownHulls) {
			ThreatHulls.landShare(base.market, ships);
		} else if (ships > 0 && base.market != null) {
			String owner = base.market.getFactionId();
			float builtBefore = ThreatHulls.built(owner);
			ThreatHulls.receive(owner, ships, c.fromName() + " (" + c.factionId + ")");
			// the player's hulls landed at a colony that is not the hull port stay there (the user, 2026-10-24:
			// a colony short of the hulls to field a task force asks for them, ThreatNeeds.FLEET)
			MarketAPI port = ThreatHulls.hullPort(owner);
			float landed = ThreatHulls.built(owner) - builtBefore;
			if (landed > 0f && base.market.isPlayerOwned() && port != null && port != base.market) {
				ThreatHulls.moveHome(port.getId(), base.market, landed);
			}
		}
		// rule 5 (docs/economy-coherence.md): war stock lands in the depot only.
		// It used to land as a trade modifier too, and vanilla's market screens
		// sold the military's shipment as cheap excess (2026-09-27).
		all().remove(c);

		// another faction's colony: the player's standing, an ally's word
		FactionAPI sender = Global.getSector().getFaction(c.factionId);
		if (c.recipientFactionId != null && sender != null) {
			if (sender.isPlayerFaction() && base.market != null) {
				ThreatAid.onDelivered(base.market, c.recipientFactionId, marines, armaments, fuel,
						supplies, ships, true, null, weights);
			} else {
				// an answer to the player's request for aid lands: the part is received and charged (ThreatAidRequests); any other ally's convoy, its word
				if (!ThreatAidRequests.onConvoyLanded(c, base) && base.market != null) ThreatCoalition.onAllyDelivered(c, base.market);
			}
		}
		// the player's own transfer between their worlds and outposts lands: the same notice as aid landing
		// (the user, 2026-10-31: "can we also get this notification when player's own aid arrives")
		if (c.recipientFactionId == null && sender != null && sender.isPlayerFaction() && !c.feeding) {
			ThreatNotice.titled("Transfer Landed").icon(sender)
					.line("%s from %s at %s", ThreatNotice.hl(ThreatFactionView.cargoText(marines, armaments, fuel, supplies, ships)),
							ThreatNotice.hl(c.fromName()), ThreatAidRequests.targetNotice(base))
					.send();
		}

		if (c.feeding) {
			// absorbed where it lands (the user, 2026-10-18): no leg home
			ThreatIncConfig.log("Convoy arrived: " + c.factionId + " at " + base.name() + " (" + marines + " marines, "
					+ armaments + " armaments, " + fuel + " fuel, " + supplies + " supplies) - feeding");
			ThreatFeeding.absorbed(c, base, supplies);
			return;
		}
		MarketAPI donor = Global.getSector().getEconomy().getMarket(c.fromMarketId);
		ThreatBases.Base npcHome = sender != null && !sender.isPlayerFaction() ? ThreatBases.of(c.fromMarketId) : null;
		if (sender != null && sender.isPlayerFaction() && donor != null
				&& donor.getPrimaryEntity() != null) {
			// a player fleet comes home on the tracked leg: the ledger gets its points back
			ThreatReturns.sendHome(fleet, c.factionId, donor.getId());
		} else if (npcHome != null && npcHome.entity() != null && c.factionId.equals(npcHome.factionId())) {
			// (2026-09-29: closed economy) an NPC convoy comes home on the tracked
			// leg too: its escort's hulls are re-banked at what survived (ThreatReturns)
			ThreatReturns.sendHome(fleet, c.factionId, npcHome.id());
		} else {
			// an NPC sender whose donor is gone or changed hands settles at its
			// faction's nearest base instead (2026-09-29: closed economy - the
			// despawning return below ended its escort unsettled)
			ThreatBases.Base fallback = sender != null && !sender.isPlayerFaction()
					? fallbackHome(fleet, c.factionId) : null;
			if (fallback == null || !ThreatReturns.sendHome(fleet, c.factionId, fallback.id())) {
				SectorEntityToken home = donor != null ? donor.getPrimaryEntity() : base.entity();
				fleet.clearAssignments();
				fleet.addAssignment(FleetAssignment.GO_TO_LOCATION_AND_DESPAWN, home, 1000f,
						"returning to " + (donor != null ? donor.getName() : base.name()));
			}
		}
		ThreatIncConfig.log("Convoy arrived: " + c.factionId + " at " + base.name() + " ("
				+ marines + " marines, " + armaments + " armaments, " + fuel + " fuel, "
				+ supplies + " supplies)");
	}

	/** Whether the convoy's destination still belongs to whom it was sent to. */
	protected static boolean boundFor(Convoy c, ThreatBases.Base base) {
		if (base.isOutpost() && !base.outpost.alive()) return false; // the station died
		if (c.factionId.equals(base.factionId())) return true;
		return c.recipientFactionId != null && c.recipientFactionId.equals(base.factionId());
	}

	/**
	 * The helper's colony in reach of another faction's colony that can spare
	 * the most of a commodity, or null. An NPC helper reaches as far as its
	 * donor's fuel pays (stockReachLY), as the staging planner's donors
	 * (2026-09-29: the flat convoyRangeLY, 15 ly, kept allies' stock out of
	 * reach of sieges their fuel could reach); the player's at any range.
	 */
	public static MarketAPI pickAllyDonor(FactionAPI helper, MarketAPI needy, String commodityId) {
		return pickAllyDonor(helper, needy, commodityId, Float.MAX_VALUE);
	}

	/**
	 * As above for a known need: a spare that covers the whole need is worth a sailing whatever the
	 * minimum-load fraction says - an ally answers a colony's shortage as the player answers its help
	 * request, with what it asked for (the user, 2026-10-19; hw211b let 13 of 25 requests expire).
	 */
	public static MarketAPI pickAllyDonor(FactionAPI helper, MarketAPI needy, String commodityId, float need) {
		if (helper == null || needy == null || needy.getStarSystem() == null) return null;
		MarketAPI best = null;
		float bestSpare = 0f;
		for (MarketAPI donor : ThreatReserves.marketsOf(helper.getId())) {
			if (donor.getStarSystem() == null || donor.getPrimaryEntity() == null) continue;
			if (sealed(donor)) continue; // the door shuts both ways (2026-10-31)
			float reach = helper.isPlayerFaction() ? Float.MAX_VALUE : stockReachLY(donor);
			if (Misc.getDistanceLY(donor.getStarSystem().getLocation(),
					needy.getStarSystem().getLocation()) > reach) continue;
			float s = spare(donor, commodityId);
			if (s > bestSpare) {
				bestSpare = s;
				best = donor;
			}
		}
		// hulls sail by the unit: a ship is a load (hw62b: Tri-Tachyon's 25 spare units never sailed
		// against a 30-unit minimum read off the cargo hold; no hull convoy in nine games since hw60)
		if (best != null && !Commodities.SHIPS.equals(commodityId) && bestSpare < Math.min(need, capacityFor(commodityId)
				* ThreatIncConfig.convoyMinLoadFraction())) return null;
		return best;
	}

	/** Strips the landing trade modifiers older builds left on markets (rule 5). Idempotent. */
	public static void stripLandedMods() {
		for (MarketAPI market : Global.getSector().getEconomy().getMarketsCopy()) {
			for (CommodityOnMarketAPI com : market.getAllCommodities()) {
				for (String source : new ArrayList<String>(com.getTradeModPlus().getFlatMods().keySet())) {
					if (source.startsWith(ThreatReserves.CONVOY_SOURCE_PREFIX)) {
						com.getTradeModPlus().unmodifyFlat(source);
					}
				}
			}
		}
	}

	protected static void lost(Convoy c) {
		all().remove(c);
		FactionAPI faction = Global.getSector().getFaction(c.factionId);
		ThreatNotice n = ThreatNotice.titled("Convoy Lost").bad().icon(faction);
		if (faction != null && faction.isPlayerFaction()) {
			n.line("Your supply convoy from %s to %s", c.fromName(), c.toName());
		} else {
			n.line("%s " + (c.isFounding() ? "founding" : "supply") + " convoy from %s to %s",
					faction != null ? ThreatNotice.faction(faction) : ThreatNotice.gray(c.factionId),
					c.fromName(), c.toName());
		}
		ThreatColonyManager.announce(n.line(c.isFounding() ? "Lost with the base's kit" : "Lost with its cargo"));
		ThreatIncConfig.log((c.isFounding() ? "Founding convoy lost: " : "Convoy lost: ") + c.factionId + " " + c.fromName() + " -> " + c.toName());
	}

	/**
	 * Where an NPC convoy whose donor is gone or changed hands goes home to
	 * settle: its faction's nearest base to the fleet (ThreatFleetOrders.pickBase),
	 * else its nearest colony. Null for the player's - the ledger holds it for
	 * its own colony - and for a faction with nowhere left.
	 */
	protected static ThreatBases.Base fallbackHome(CampaignFleetAPI fleet, String factionId) {
		if (fleet == null || factionId == null) return null;
		FactionAPI faction = Global.getSector().getFaction(factionId);
		if (faction == null || faction.isPlayerFaction()) return null;
		Vector2f at = fleet.getLocationInHyperspace();
		MarketAPI home = ThreatFleetOrders.pickBase(faction, at);
		if (home == null || home.getPrimaryEntity() == null) home = nearestColony(faction, at);
		return home != null && home.getPrimaryEntity() != null ? ThreatBases.of(home) : null;
	}

	/** Where a convoy settles: its donor while still the sender's and there, else {@link #fallbackHome}; null with neither. */
	protected static ThreatBases.Base homeBase(Convoy c) {
		// the donor may be an outpost (a front run out of one): still theirs, still there
		ThreatBases.Base donor = ThreatBases.of(c.fromMarketId);
		if (donor != null && donor.entity() != null && c.factionId.equals(donor.factionId())) return donor;
		return fallbackHome(c.fleet, c.factionId);
	}

	/**
	 * Recalled, timed out, or its destination is gone: the convoy turns for
	 * the donor with the cargo still aboard, and whatever survives the trip
	 * home goes back into the donor's reserve on arrival (ThreatReturns). An
	 * NPC donor that is gone or changed hands gives way to the faction's
	 * nearest base ({@link #fallbackHome}); with none, the fleet fades out.
	 */
	protected static void returnHome(Convoy c) {
		all().remove(c);
		CampaignFleetAPI fleet = c.fleet;
		ThreatBases.Base home = homeBase(c);
		if (home != null) {
			ThreatReturns.sendHome(fleet, c.factionId, home.id());
		} else if (fleet != null) {
			Misc.fadeAndExpire(fleet);
		}
		ThreatIncConfig.log("Convoy recalled: " + c.factionId + " " + c.fromName()
				+ " -> " + c.toName());
	}
}
