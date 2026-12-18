package threatinc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.econ.CommodityOnMarketAPI;
import com.fs.starfarer.api.campaign.econ.Industry;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.econ.CommoditySpecAPI;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.Industries;
import com.fs.starfarer.api.impl.campaign.ids.Stats;
import com.fs.starfarer.api.util.Misc;

/**
 * THE HULL POOL (docs/hull-pool.md; the user's decision 2026-10-06): one hull
 * economy for the player's faction, the NPC factions and the hive, from
 * vanilla's own figures.
 *
 * <p><b>Standing hulls.</b> A market's standing hulls are the patrols vanilla
 * would keep over it: the patrol counts its military structure and size set
 * ({@code PATROL_NUM_LIGHT/MEDIUM/HEAVY_MOD}, MilitaryBase.apply - a Patrol HQ
 * two light, a Military Base by size, a High Command one more medium and heavy;
 * the Swarm Nexus, Bastion and Command set the same) times the mean combat
 * points of each weight (MilitaryBase.getPatrolCombatFP: 20 / 37.5 / 62.5),
 * through Misc.getAdjustedFP - the market's fleet-size multiplier (size,
 * quantity doctrine, stability, shortages), as vanilla sizes a patrol it spawns.
 * Quality and officers are not in the count: the fleets built from it carry
 * them (FleetFactoryV3), and autoresolve weighs them per ship
 * (Misc.getMemberStrength). Until 2026-12-10 it was Misc.getAdjustedStrength,
 * vanilla's estimate for an unspawned route, which counted quality and officer
 * doctrine twice. Nothing is invented: a market with no military structure
 * keeps no hulls.
 *
 * <p><b>The pool.</b> A faction's pool is its markets' standing hulls summed.
 * Every fleet the mod sends out holds its fleet points against the pool
 * (ThreatAidCapacity's ledger, now every faction's), gives them back when it is
 * home, and leaves a <b>debt</b> for what did not come back. The debt is
 * rebuilt only by the faction's ships output - Heavy Industry and Orbital
 * Works' SHIPS supply, the hive's forges - at fabFPPerShipUnit a unit a month
 * ({@link #rebuild}), the rule the hive has always built swarms by. No Heavy
 * Industry, no replacement: a faction fields its standing navy once.
 *
 * <p>The hive's garrison want is the same figure (ThreatPosture.minimumFP);
 * its replacement is the forge bank as before, so the hive keeps no debt here.
 */
public class ThreatHulls {

	public static final String KEY_DEBT = "threatinc_hullDebt";
	public static final String KEY_REBUILT = "threatinc_hullRebuiltAt";
	/** Persistent: factionId -> fleet points of hulls its yards built beyond its losses - the war navy. */
	public static final String KEY_BUILT = "threatinc_hullBuilt";
	/** Persistent: marketId -> fleet points of hulls that came home to it from another of the player's colonies (+) or left it so (-). */
	public static final String KEY_MOVED = "threatinc_hullMoved";
	/** Persistent: the market id of the player's hull port, so it moves only by {@link #keepPlayerPort}. */
	public static final String KEY_PLAYER_PORT = "threatinc_hullPlayerPort";

	/** Mean combat points of vanilla's patrol weights (MilitaryBase.getPatrolCombatFP: 15-25, 30-45, 50-75). */
	public static final float LIGHT_FP = 20f, MEDIUM_FP = 37.5f, HEAVY_FP = 62.5f;

	public static boolean enabled() {
		return ThreatIncConfig.hullPool();
	}

	// ------------------------------------------------------------------
	// vanilla's patrol table, for the hive's own structures
	// ------------------------------------------------------------------

	/**
	 * The patrols vanilla's MilitaryBase.apply sets for a market of this size
	 * under a Patrol HQ (tier 0), a Military Base (1) or a High Command (2),
	 * as {light, medium, heavy}. The Swarm Nexus applies it for a hive at the
	 * colony's tier (SwarmBastion.tier), so a hive's standing hulls are read
	 * exactly as a human world's.
	 */
	public static int[] patrolTable(int size, int tier) {
		int light = 2, medium = 0, heavy = 0;
		if (tier > 0) {
			if (size == 5) { light = 2; medium = 1; }
			else if (size == 6) { light = 3; medium = 1; }
			else if (size == 7) { light = 3; medium = 2; }
			else if (size == 8) { light = 3; medium = 3; }
			else if (size >= 9) { light = 4; medium = 3; }
			medium = Math.max(medium + 1, size / 2 - 1);
			heavy = Math.max(heavy, medium - 1);
			if (tier > 1) {
				medium++;
				heavy++;
			}
		}
		return new int[] { light, medium, heavy };
	}

	/** Sets the market's patrol counts to the table's, under the given modifier id. */
	public static void applyPatrols(MarketAPI market, String modId, int[] counts) {
		if (market == null || counts == null) return;
		market.getStats().getDynamic().getMod(Stats.PATROL_NUM_LIGHT_MOD).modifyFlat(modId, counts[0]);
		market.getStats().getDynamic().getMod(Stats.PATROL_NUM_MEDIUM_MOD).modifyFlat(modId, counts[1]);
		market.getStats().getDynamic().getMod(Stats.PATROL_NUM_HEAVY_MOD).modifyFlat(modId, counts[2]);
	}

	public static void unapplyPatrols(MarketAPI market, String modId) {
		if (market == null) return;
		market.getStats().getDynamic().getMod(Stats.PATROL_NUM_LIGHT_MOD).unmodifyFlat(modId);
		market.getStats().getDynamic().getMod(Stats.PATROL_NUM_MEDIUM_MOD).unmodifyFlat(modId);
		market.getStats().getDynamic().getMod(Stats.PATROL_NUM_HEAVY_MOD).unmodifyFlat(modId);
	}

	// ------------------------------------------------------------------
	// standing hulls
	// ------------------------------------------------------------------

	/** Vanilla's patrol count of one weight over the market. */
	public static int patrols(MarketAPI market, String stat) {
		if (market == null) return 0;
		return (int) market.getStats().getDynamic().getMod(stat).computeEffective(0f);
	}

	/**
	 * The combat points of the patrols vanilla would keep over the market,
	 * unadjusted: counts by weight times the weight's mean.
	 */
	public static float patrolFP(MarketAPI market) {
		if (market == null) return 0f;
		return patrols(market, Stats.PATROL_NUM_LIGHT_MOD) * LIGHT_FP
				+ patrols(market, Stats.PATROL_NUM_MEDIUM_MOD) * MEDIUM_FP
				+ patrols(market, Stats.PATROL_NUM_HEAVY_MOD) * HEAVY_FP;
	}

	/**
	 * The market's standing hulls: {@link #patrolFP} through vanilla's
	 * Misc.getAdjustedFP (the fleet-size multiplier, More ships doctrine
	 * included), times hullPoolMult. Quality and officers act once, on the
	 * fleets built from it. 0 for a market with no patrols.
	 */
	public static float standingFP(MarketAPI market) {
		if (market == null) return 0f;
		float fp = patrolFP(market);
		if (fp <= 0f) return 0f;
		return Misc.getAdjustedFP(fp, market) * ThreatIncConfig.hullPoolMult();
	}

	/** The faction's markets that count: every one it owns in the economy (forward bases are markets). */
	public static List<MarketAPI> marketsOf(String factionId) {
		List<MarketAPI> result = new ArrayList<MarketAPI>();
		if (factionId == null) return result;
		for (MarketAPI m : Global.getSector().getEconomy().getMarketsCopy()) {
			if (factionId.equals(m.getFactionId())) result.add(m);
		}
		return result;
	}

	/**
	 * The colony's share of its faction's hulls: its standing patrols ({@link #standingFP}), plus
	 * the navy the yards built ({@link #built}) at the hull port ({@link #hullPort}), where hulls
	 * land and sail from. The shares sum to the faction's standing. Under the user's rule of
	 * 2026-10-11 ("so whats the point of staging bases again given it just pools from all bases?")
	 * a colony sails only this plus the task forces staged over it (ThreatAidCapacity.freeFP).
	 */
	public static float shareFP(MarketAPI market) {
		if (market == null) return 0f;
		float fp = standingFP(market);
		if (market == hullPort(market.getFactionId())) fp += built(market.getFactionId());
		return Math.max(0f, fp + moved(market));
	}

	@SuppressWarnings("unchecked")
	protected static Map<String, Float> movedMap() {
		Object val = Global.getSector().getPersistentData().get(KEY_MOVED);
		if (!(val instanceof Map)) {
			val = new HashMap<String, Float>();
			Global.getSector().getPersistentData().put(KEY_MOVED, val);
		}
		return (Map<String, Float>) val;
	}

	/** Fleet points of hulls that came home to the colony from another of the player's colonies, less those that went home elsewhere from it. */
	public static float moved(MarketAPI market) {
		Float f = market != null ? movedMap().get(market.getId()) : null;
		return f != null ? f : 0f;
	}

	/**
	 * Ships home at the player's colony {@code home} that another of the player's colonies sent
	 * are home's hulls from now on - its share up, the sender's down (the user, 2026-10-12: a
	 * fleet recalled to Haven came back half to Arkoman's Hulls cell, because a restationed
	 * fleet carries every sender's charge and the ledger gave each sender its points back).
	 * The faction's standing is unchanged. Returns whether anything moved.
	 */
	public static boolean moveHome(String fromMarketId, MarketAPI home, float fp) {
		if (!enabled() || home == null || fromMarketId == null || fp <= 0f) return false;
		if (fromMarketId.equals(home.getId()) || !home.isPlayerOwned()) return false;
		MarketAPI from = Global.getSector().getEconomy().getMarket(fromMarketId);
		if (from == null || !from.isPlayerOwned()) return false;
		Map<String, Float> moved = movedMap();
		moved.put(from.getId(), moved(from) - fp);
		moved.put(home.getId(), moved(home) + fp);
		ThreatIncConfig.log("Hulls: " + (int) fp + " FP of " + from.getName() + "'s came home to "
				+ home.getName() + " and stay there");
		return true;
	}

	/**
	 * Hull units a player colony's Supplies convoy carries off to another of the player's colonies
	 * (the user, 2026-10-28: "supplies button moves hulls"): whole units of the colony's own free
	 * hulls (ThreatAidCapacity.ownFreeFP) above {@code reserveFP} - the points the convoy's own
	 * freighters and escort hold - come off its share here, never out of the faction's built navy
	 * ({@link #give}), and land as the receiver's share ({@link #landShare}). Units actually taken.
	 */
	public static int takeShare(MarketAPI from, int units, float reserveFP) {
		if (!enabled() || from == null || units <= 0 || !from.isPlayerOwned()) return 0;
		int can = (int) Math.floor(Math.max(0f, ThreatAidCapacity.ownFreeFP(from) - Math.max(0f, reserveFP)) / unitFP());
		int taken = Math.min(units, can);
		if (taken <= 0) return 0;
		Map<String, Float> moved = movedMap();
		moved.put(from.getId(), moved(from) - taken * unitFP());
		ThreatIncConfig.log("Hulls: " + taken + " units (" + (int) (taken * unitFP()) + " FP) of " + from.getName()
				+ "'s share sail as cargo");
		return taken;
	}

	/** Hull units {@link #takeShare} sent landing at another of the player's colonies: its share from now on. */
	public static void landShare(MarketAPI home, int units) {
		if (!enabled() || home == null || units <= 0 || !home.isPlayerOwned()) return;
		Map<String, Float> moved = movedMap();
		moved.put(home.getId(), moved(home) + units * unitFP());
		ThreatIncConfig.log("Hulls: " + units + " units (" + (int) (units * unitFP()) + " FP) landed at "
				+ home.getName() + " and stay there");
	}

	/** The faction's standing hulls: its markets' summed, plus what its yards built (built). */
	public static float standingFP(String factionId) {
		float sum = built(factionId);
		for (MarketAPI m : marketsOf(factionId)) sum += standingFP(m);
		return sum;
	}

	// ------------------------------------------------------------------
	// production: what rebuilds a loss
	// ------------------------------------------------------------------

	/**
	 * Hull units the market's shipyard makes a month: its SHIPS supply from a
	 * working Heavy Industry or Orbital Works (the hive's forge is one), as
	 * ThreatColonyManager.forgeOutput reads the hive's. 0 without one.
	 */
	public static float shipUnits(MarketAPI market) {
		if (market == null) return 0f;
		Industry yard = market.getIndustry(Industries.HEAVYINDUSTRY);
		if (yard == null) yard = market.getIndustry(Industries.ORBITALWORKS);
		if (yard == null || yard.isDisrupted() || !yard.isFunctional()) return 0f;
		CommodityOnMarketAPI ships = market.getCommodityData(Commodities.SHIPS);
		if (ships == null) return 0f;
		return Math.max(0f, Math.min(ships.getMaxSupply(), ThreatReserves.structuralAvailable(ships)));
	}

	/** Fleet points of hulls the faction's shipyards make a month: units x fabFPPerShipUnit. */
	public static float productionFP(String factionId) {
		float units = 0f;
		for (MarketAPI m : marketsOf(factionId)) units += shipUnits(m);
		return units * ThreatIncConfig.fabFPPerShipUnit();
	}

	// ------------------------------------------------------------------
	// hulls as a good (the user, 2026-10-07: "vanilla sends convoys all the time
	// with ship hulls"): units of the ships commodity, fabFPPerShipUnit FP each,
	// carried by the allied aid convoy and handed over by the player at the
	// faction's hull port, into this pool as its own yards' output would be
	// ------------------------------------------------------------------

	/** Fleet points one unit of the ships commodity is worth to a pool: fabFPPerShipUnit. */
	public static float unitFP() {
		return Math.max(1f, ThreatIncConfig.fabFPPerShipUnit());
	}

	/**
	 * A quantity of an aid good as the player reads it: ship hulls in fleet points (a unit of the
	 * ships good is unitFP of them - the user, 2026-10-11: a contract for "4 ship hulls (400 fleet
	 * points)" sends 400 hulls, "400FP is 400 hulls"), every other good as it is. Pricing and the
	 * ledger keep units ({@link ThreatAid#valueAt}: 400 fleet points stay the 80,000-credit contract).
	 */
	public static int shown(String commodityId, float quantity) {
		if (Commodities.SHIPS.equals(commodityId)) return Math.round(quantity * unitFP());
		return Math.round(quantity);
	}

	/**
	 * The faction's hull port - where hulls are asked for and land: its shipyard market making the most
	 * ship units, else the market with the most standing hulls, else its largest market (one without a Threat army
	 * on it first); null with no market.
	 */
	public static MarketAPI hullPort(String factionId) {
		if (factionId == null || !enabled()) return null;
		MarketAPI picked = pickPort(factionId);
		if (Factions.PLAYER.equals(factionId)) return keepPlayerPort(picked);
		return picked;
	}

	/** Whether the market has a Heavy Industry or Orbital Works at all - working, disrupted, upgrading or building. */
	public static boolean hasYard(MarketAPI market) {
		return market != null && (market.hasIndustry(Industries.HEAVYINDUSTRY) || market.hasIndustry(Industries.ORBITALWORKS));
	}

	/**
	 * The player's hull port holds still (the user, 2026-12-18: Pelesius's only yard was upgrading - an upgrading
	 * industry produces nothing - so {@link #pickPort} skipped the idle yard and fell back to the largest colony, and the whole built
	 * navy jumped to Agiel's Hulls cell while Pelesius kept the debt of the fleets it had sent out). The port stays
	 * while the player owns it and it has a yard in any state ({@link #hasYard}); it moves only to a working yard
	 * making more while its own works too, or when it is lost. A move between two colonies the player still owns
	 * leaves every colony's hulls where they are ({@link #rebasePort}): only what the yards build from then on lands at
	 * the new port. A save from before the stored port is repaired once ({@link #repairPort}).
	 */
	protected static MarketAPI keepPlayerPort(MarketAPI picked) {
		Map<String, Object> data = Global.getSector().getPersistentData();
		Object stored = data.get(KEY_PLAYER_PORT);
		MarketAPI old = stored instanceof String ? Global.getSector().getEconomy().getMarket((String) stored) : null;
		if (old != null && !old.isPlayerOwned()) old = null;
		MarketAPI port = picked;
		if (old != null && hasYard(old)) {
			boolean better = picked != null && picked != old && shipUnits(old) > 0f && shipUnits(picked) > shipUnits(old);
			if (!better) port = old;
		} else if (port != null && !hasYard(port)) {
			// no port to keep: a yard idle by a disruption still outranks a colony with none
			for (MarketAPI m : marketsOf(Factions.PLAYER)) {
				if (m.getStarSystem() == null || m.getPrimaryEntity() == null || !hasYard(m)) continue;
				if (!hasYard(port) || m.getSize() > port.getSize()) port = m;
			}
		}
		if (port == null) return null;
		if (!(stored instanceof String)) {
			data.put(KEY_PLAYER_PORT, port.getId());
			repairPort(port);
		} else if (!port.getId().equals(stored)) {
			data.put(KEY_PLAYER_PORT, port.getId());
			if (old != null) rebasePort(old, port);
			else ThreatIncConfig.log("Hulls: the player's hull port is now " + port.getName() + " (the last one was lost)");
		}
		return port;
	}

	/** The built navy stays at the old port when the port moves: its share keeps it as moved hulls, the new port's share does not gain it. */
	protected static void rebasePort(MarketAPI from, MarketAPI to) {
		float b = built(Factions.PLAYER);
		Map<String, Float> moved = movedMap();
		moved.put(from.getId(), moved(from) + b);
		moved.put(to.getId(), moved(to) - b);
		ThreatIncConfig.log("Hulls: the player's hull port moves from " + from.getName() + " to " + to.getName()
				+ "; the built navy (" + (int) b + " FP) stays at " + from.getName());
	}

	/**
	 * Once, on a save from before the stored port: a player colony other than the port with hulls owed (moved below 0)
	 * owes them from a time it was the port and the built navy was in its share - the port wandered off it and took the
	 * navy along (Pelesius -2,405 and Agiel's -3,500 sent from that navy, 2026-12-18). The debt goes back to the port.
	 */
	protected static void repairPort(MarketAPI port) {
		Map<String, Float> moved = movedMap();
		for (MarketAPI m : marketsOf(Factions.PLAYER)) {
			if (m == port) continue;
			float owed = moved(m);
			if (owed >= 0f) continue;
			moved.put(m.getId(), 0f);
			moved.put(port.getId(), moved(port) + owed);
			ThreatIncConfig.log("Hulls: " + m.getName() + "'s " + (int) -owed + " FP owed goes back to the hull port " + port.getName());
		}
	}

	/** The faction's hull port by its yards and patrols as they are now - what {@link #hullPort} returns for an NPC faction. */
	protected static MarketAPI pickPort(String factionId) {
		MarketAPI best = null;
		float most = 0f;
		for (MarketAPI m : marketsOf(factionId)) {
			if (m.getStarSystem() == null || m.getPrimaryEntity() == null) continue;
			float u = shipUnits(m);
			if (u > most) {
				most = u;
				best = m;
			}
		}
		if (best != null) return best;
		for (MarketAPI m : marketsOf(factionId)) {
			if (m.getStarSystem() == null || m.getPrimaryEntity() == null) continue;
			float s = standingFP(m);
			if (s > most) {
				most = s;
				best = m;
			}
		}
		if (best != null) return best;
		// (2026-10-22, Sindria) no yard working and no patrol standing - the Diktat with Sindria's Orbital Works and
		// High Command suppressed by the front, Cruor's and Volturn's yards still building - and hulls had nowhere to
		// be asked for or to land: aidHulls and the hull contract both stop at a null port. The largest market
		// serves, one without a Threat army on it first.
		boolean bestInvaded = true;
		int bestSize = 0;
		for (MarketAPI m : marketsOf(factionId)) {
			if (m.getStarSystem() == null || m.getPrimaryEntity() == null) continue;
			boolean invaded = ThreatGroundFronts.isThreatOwned(ThreatGroundFronts.getFront(m.getId()));
			if (best != null && ((invaded && !bestInvaded) || (invaded == bestInvaded && m.getSize() <= bestSize))) continue;
			best = m;
			bestInvaded = invaded;
			bestSize = m.getSize();
		}
		return best;
	}

	/** Units of hulls the faction is short: its losses not yet rebuilt while short of hulls (ThreatFactionStock.hullsShort); 0 otherwise. */
	public static int shortUnits(String factionId) {
		if (factionId == null || !enabled() || !ThreatFactionStock.hullsShort(factionId)) return 0;
		float debt = debt(factionId);
		return debt > 0f ? (int) Math.ceil(debt / unitFP()) : 0;
	}

	/**
	 * Units of hulls the market can spare to an ally: at the faction's hull port, with hulls to spare
	 * (ThreatFactionStock.hullsSurplus), the built navy's free hulls above hullAidKeepFraction of them -
	 * vanilla's patrols (the standing table) are never given away. 0 elsewhere.
	 */
	public static int spareUnits(MarketAPI market) {
		if (market == null || !enabled()) return 0;
		String f = market.getFactionId();
		if (!ThreatFactionStock.hullsSurplus(f) || market != hullPort(f)) return 0;
		float keep = Math.max(0f, Math.min(1f, ThreatIncConfig.hullAidKeepFraction()));
		float fp = Math.min(freeFP(f), built(f)) * (1f - keep);
		return (int) Math.floor(fp / unitFP());
	}

	/** Units of built hulls the faction can send away now: its built navy's free hulls, whole units (the player's aid convoy asks for all of them). */
	public static int sendableUnits(String factionId) {
		if (factionId == null || !enabled()) return 0;
		return (int) Math.floor(Math.min(freeFP(factionId), built(factionId)) / unitFP());
	}

	/**
	 * Credits one fleet point of hulls is worth to the player's aid contracts and standing:
	 * threatinc_hullCreditsPerFP, or 0 - a unit of hulls is then priced as vanilla prices the ships
	 * good, itemsPerUnit items at the receiving market (ThreatAid.valueAt). The hull table (every
	 * boardable hull's value over its fleet points, about 9,600 an FP) priced 400 FP at 3.67M
	 * credits for a day; vanilla's good priced them at 1,000 (the user, 2026-10-10 and 2026-10-11).
	 */
	public static float creditsPerFP() {
		return Math.max(0f, ThreatIncConfig.hullCreditsPerFP());
	}

	/** Items of the ships good one unit of hulls is, for pricing: vanilla's econ unit of the good (200). */
	public static float itemsPerUnit() {
		CommoditySpecAPI spec = Global.getSettings().getCommoditySpec(Commodities.SHIPS);
		return spec != null && spec.getEconUnit() > 0f ? spec.getEconUnit() : 200f;
	}

	/** Takes units of hulls out of the faction's built navy for a convoy; the units actually taken (whole). */
	public static int give(String factionId, int units) {
		if (factionId == null || units <= 0 || !enabled()) return 0;
		int can = (int) Math.floor(built(factionId) / unitFP());
		int taken = Math.min(units, can);
		if (taken <= 0) return 0;
		builtMap().put(factionId, built(factionId) - taken * unitFP());
		return taken;
	}

	/**
	 * The late war's head start in hulls (ThreatWarState.lateMonths; the user, 2026-12-15): the faction's navy
	 * opens with {@code lateMonths} of what its yards make a month (productionFP), as if they had been building
	 * since the day a war usually opens.
	 */
	public static void lateStart(String factionId, float lateMonths) {
		if (factionId == null || lateMonths <= 0f || !enabled() || Factions.THREAT.equals(factionId)) return;
		float fp = productionFP(factionId) * lateMonths;
		if (fp <= 0f) return;
		builtMap().put(factionId, built(factionId) + fp);
		ThreatIncConfig.log("Hulls: " + ThreatWarState.displayName(factionId) + " opens a late war with " + (int) fp
				+ " FP built (" + (int) lateMonths + " months of its yards at " + (int) productionFP(factionId) + " FP/mo)");
	}

	/** Units of hulls landed for the faction: they rebuild its losses first, the rest joins its built navy. */
	public static void receive(String factionId, int units, String from) {
		if (factionId == null || units <= 0 || !enabled() || Factions.THREAT.equals(factionId)) return;
		float fp = units * unitFP();
		float d = debt(factionId);
		float toDebt = Math.min(d, fp);
		if (toDebt > 0f) {
			if (d - toDebt > 0f) debts().put(factionId, d - toDebt);
			else debts().remove(factionId);
			rebuiltAt(factionId, toDebt);
		}
		float toBuilt = fp - toDebt;
		if (toBuilt > 0f) builtMap().put(factionId, built(factionId) + toBuilt);
		ThreatIncConfig.log("Hulls: " + ThreatWarState.displayName(factionId) + " lands " + units + " units of hulls ("
				+ (int) fp + " FP) from " + from + ": " + (int) toDebt + " FP of losses rebuilt, " + (int) toBuilt
				+ " FP to its navy; " + (int) debt(factionId) + " FP still to rebuild");
	}

	/**
	 * The ships commodity's status at a market, as ThreatReserves.status reports a reserve good: stock,
	 * cap and output in units of the faction's pool; the deficit (what a request asks for) only at the
	 * hull port, and standing at once - a hull shortage is already a trailing judgment.
	 */
	public static ThreatReserves.CommodityStatus hullStatus(MarketAPI market) {
		if (market == null || !enabled()) return null;
		String f = market.getFactionId();
		ThreatReserves.CommodityStatus s = new ThreatReserves.CommodityStatus();
		s.commodityId = Commodities.SHIPS;
		s.econUnit = 1f;
		s.stock = freeFP(f) / unitFP();
		s.available = (int) s.stock;
		s.cap = standingFP(f) / unitFP();
		s.demand = (int) Math.ceil(s.cap);
		s.per30 = productionFP(f) / unitFP();
		if (market == hullPort(f)) {
			s.deficit = shortUnits(f);
			s.localDeficit = s.deficit;
			s.exhausted = s.deficit > 0;
		}
		return s;
	}

	// ------------------------------------------------------------------
	// the debt: hulls lost, not yet rebuilt
	// ------------------------------------------------------------------

	@SuppressWarnings("unchecked")
	protected static Map<String, Float> debts() {
		Object val = Global.getSector().getPersistentData().get(KEY_DEBT);
		if (!(val instanceof Map)) {
			val = new HashMap<String, Float>();
			Global.getSector().getPersistentData().put(KEY_DEBT, val);
		}
		return (Map<String, Float>) val;
	}

	/** Fleet points of hulls the faction has lost and not yet rebuilt. */
	public static float debt(String factionId) {
		Float d = factionId != null ? debts().get(factionId) : null;
		return d != null ? Math.max(0f, d) : 0f;
	}

	/**
	 * The player's colony {@code from} lost {@code fp} of its hulls: its share drops by that much
	 * (moved), so its Hulls cell is its own hulls less its own out with no faction-wide cap (the
	 * user, 2026-10-12: Arkoman's cell rose 9 -> 93 when a Haven fleet landed at Haven, because the
	 * faction's free total had capped every cell - "the hull FP split between haven and ark"). The
	 * yards' rebuild lands at the hull port ({@link #rebuiltAt}), so the shares still sum to the
	 * faction's standing less its debt. NPC colonies keep the cap (no NPC balance change before 0.8).
	 */
	public static void lostAt(MarketAPI from, float fp) {
		if (!enabled() || from == null || fp <= 0f || !from.isPlayerOwned()) return;
		movedMap().put(from.getId(), moved(from) - fp);
	}

	/** Losses the player's yards rebuilt (or allies landed) are hulls at the hull port from now on. */
	protected static void rebuiltAt(String factionId, float fp) {
		if (!enabled() || fp <= 0f || factionId == null) return;
		if (!factionId.equals(Global.getSector().getPlayerFaction().getId())) return;
		MarketAPI port = hullPort(factionId);
		if (port == null) return;
		movedMap().put(port.getId(), moved(port) + fp);
	}

	/** Books hulls lost: a fleet destroyed, or the part of one that did not come home. */
	public static void lose(String factionId, float fp, String label) {
		if (!enabled() || factionId == null || fp <= 0f) return;
		if (Factions.THREAT.equals(factionId)) return; // the hive's bank rebuilds its own
		float d = debt(factionId) + fp;
		debts().put(factionId, d);
		ThreatIncConfig.log("Hulls: " + ThreatWarState.displayName(factionId) + " lost " + (int) fp + " FP"
				+ (label != null ? " with " + label : "") + "; " + (int) d + " FP to rebuild at "
				+ (int) productionFP(factionId) + " FP/mo");
	}

	// ------------------------------------------------------------------
	// the navy: hulls the yards built beyond the losses (the user, 2026-10-06:
	// "its a wartime economy why would they stop producing"; no caps)
	// ------------------------------------------------------------------

	@SuppressWarnings("unchecked")
	protected static Map<String, Float> builtMap() {
		Object val = Global.getSector().getPersistentData().get(KEY_BUILT);
		if (!(val instanceof Map)) {
			val = new HashMap<String, Float>();
			Global.getSector().getPersistentData().put(KEY_BUILT, val);
		}
		return (Map<String, Float>) val;
	}

	/** Fleet points of hulls the faction's yards have built beyond its losses: standing hulls over vanilla's patrols, lost like any other. */
	public static float built(String factionId) {
		Float b = factionId != null ? builtMap().get(factionId) : null;
		return b != null ? Math.max(0f, b) : 0f;
	}

	/**
	 * Daily: every mobilised faction's shipyards (and any faction's with a
	 * loss to rebuild) make their month's output pro rata to the days since
	 * the last call; it pays the losses down first, and what is left adds to
	 * the faction's built hulls - a navy that grows with its yards for as
	 * long as it is at war, as the hive's grows with its forges. Nothing
	 * caps it; what caps a yard is its market's size and inputs.
	 */
	public static void rebuild() {
		if (!enabled()) return;
		Object at = Global.getSector().getPersistentData().get(KEY_REBUILT);
		long now = Global.getSector().getClock().getTimestamp();
		float days = at instanceof Long ? Global.getSector().getClock().getElapsedDaysSince((Long) at) : 0f;
		Global.getSector().getPersistentData().put(KEY_REBUILT, now);
		if (days <= 0f) return;
		Map<String, Float> debts = debts();
		List<String> ids = new ArrayList<String>(ThreatWarState.warFactionIds());
		for (String id : debts.keySet()) if (!ids.contains(id)) ids.add(id);
		for (String factionId : ids) {
			if (Factions.THREAT.equals(factionId)) continue;
			float made = productionFP(factionId) * days / 30f;
			Float d = debts.get(factionId);
			if (d != null && d <= 0f) {
				debts.remove(factionId);
				d = null;
			}
			if (made <= 0f) continue;
			if (d != null) {
				float left = d - made;
				if (left > 0f) {
					debts.put(factionId, left);
					rebuiltAt(factionId, made);
					continue;
				}
				debts.remove(factionId);
				rebuiltAt(factionId, d);
				made = -left;
				ThreatIncConfig.log("Hulls: " + ThreatWarState.displayName(factionId) + " rebuilt its losses");
			}
			if (made > 0f && ThreatWarState.isAtWar(factionId)) {
				// supplies-bound (the user, 2026-10-06, hw36): the yards bank no
				// hull the faction's supplies surplus cannot keep up
				float add = Math.min(made, suppliesKeepFP(factionId));
				if (add > 0f) builtMap().put(factionId, built(factionId) + add);
				if (add < made) {
					ThreatIncConfig.logQuiet("hull_idle_" + factionId, "Hulls: " + ThreatWarState.displayName(factionId)
							+ " yards idle: " + (int) ((made - add) * 30f / days) + " FP/mo its supplies cannot keep ("
							+ (int) ThreatFactionStock.perMonth(factionId, Commodities.SUPPLIES) + " banked, "
							+ (int) ThreatFactionStock.demandPerMonth(factionId, Commodities.SUPPLIES) + " demand a month)");
				}
			}
		}
	}

	/**
	 * Fleet points of hulls the faction's supplies surplus - what its reserves
	 * bank a month less their trailing demand, the standing upkeep already paid
	 * among it - would keep up at {@link #standingRate}. No bound with standing
	 * upkeep off.
	 */
	public static float suppliesKeepFP(String factionId) {
		float rate = standingRate(factionId);
		if (rate <= 0f) return Float.MAX_VALUE;
		float spare = ThreatFactionStock.perMonth(factionId, Commodities.SUPPLIES)
				- ThreatFactionStock.demandPerMonth(factionId, Commodities.SUPPLIES);
		// A SIEGE IS PAID FROM THE STOCK (the user, 2026-10-21, "option 1 then go", after Sindria fell in hw264c with
		// 45,402 supplies and 116k fuel in the Diktat's depots and 0 hulls all siege - its income 9,450 a month against
		// 9,699 demand kept nothing, and the rule never read the stock): with an own world under a Threat army the
		// stock keeps hulls too, spread over siegeStockMonths - the chest buys the fight; hulls the stock no longer
		// pays are lost by the standing-upkeep rule as ever, so the hw36 starvation cannot return.
		float months = ThreatIncConfig.siegeStockMonths();
		List<MarketAPI> invaded = months > 0f ? ThreatGroundFronts.invadedWorlds(factionId) : null;
		if (invaded != null && !invaded.isEmpty()) {
			// BOUND BY USE (the user, 2026-10-21 14:30, "go 1", after hw269a: the League kept 35,103 FP with 1,330 out and
			// 33,773 free on a chest that paid 36k supplies a month for them until it could pay no convoy or siege - hulls
			// were never the offence's bind, fuel is): the chest keeps only the hulls the invaded worlds' reliefs are
			// still owed (reliefShort) beyond what already sits free - the fleets for the fight at hand, never a navy.
			float owed = 0f;
			for (MarketAPI m : invaded) owed += ThreatFleetOrders.reliefShort(m);
			float need = Math.max(0f, owed - freeFP(factionId));
			float stock = ThreatFactionStock.stock(factionId, Commodities.SUPPLIES);
			float fromStockFP = Math.min(stock / months / rate, need);
			if (fromStockFP > 0f) {
				ThreatIncConfig.logQuiet("hull_siege_" + factionId, "Hulls: " + ThreatWarState.displayName(factionId)
						+ " at siege: " + (int) (stock / 1000f) + "k supplies in stock keep " + (int) (fromStockFP / 100f) * 100
						+ " FP for " + (int) months + " months (reliefs owed " + (int) (owed / 100f) * 100 + " FP, free " + (int) (freeFP(factionId) / 100f) * 100
						+ ") beside the income's " + (int) (Math.max(0f, spare) / rate / 100f) * 100 + " FP");
				spare += fromStockFP * rate;
			}
		}
		return Math.max(0f, spare) / rate;
	}

	// ------------------------------------------------------------------
	// standing upkeep: the navy the yards built beyond vanilla's table pays its
	// supplies (the user, 2026-10-06, after hw33-37: "we don't want the game to
	// be decided by who reaches the compound threshold first", then "every world
	// both sides has innate patrols based on vanilla systems and custom mod
	// actions draw on the tangible resources"). Vanilla's patrols - the standing
	// figure, a hive's garrison - are vanilla's to keep: its Military Base
	// demand, its shortages cutting fleet size and quality, which the figure
	// reads. Only what the mod adds is charged.
	// ------------------------------------------------------------------

	public static final String KEY_UPKEEP_AT = "threatinc_hullUpkeepAt";
	/** Since the last month line: factionId -> {wanted, paid, FP lost}. */
	protected static final Map<String, float[]> upkeepTally = new HashMap<String, float[]>();

	/** Supplies a month one of the faction's built hulls at home costs: its ships' maintenance per FP (ThreatReach.suppliesPerFP) times standingUpkeepMult. */
	public static float standingRate(String factionId) {
		return ThreatReach.suppliesPerFP(factionId) * ThreatIncConfig.standingUpkeepMult();
	}

	/** The faction's built hulls at home: the fleets out are held against vanilla's patrols first, so what is free beyond them is the navy held. */
	public static float builtAtHome(String factionId) {
		return Math.max(0f, Math.min(built(factionId), freeFP(factionId)));
	}

	/** Supplies a month the faction's built hulls at home cost, at {@link #standingRate}. */
	public static float standingUpkeepPerMonth(String factionId) {
		return builtAtHome(factionId) * standingRate(factionId);
	}

	/**
	 * Daily: every mobilised NPC faction's built hulls at home (builtAtHome -
	 * the fleets out pay as fleets, ThreatUpkeep; vanilla's patrols are
	 * vanilla's to keep) cost their maintenance for the days since the last
	 * call, each market paying its standing share from its reserve above its
	 * floor and holds, then any market of the faction above its floor. A
	 * hull-month nobody paid is a built hull lost ({@link #starve}) - so the
	 * navy beyond the table shrinks to what the faction's supplies keep up.
	 * Not the player's faction (its fleets keep the old rule too, ThreatUpkeep).
	 */
	public static void maintain() {
		if (!enabled() || ThreatIncConfig.standingUpkeepMult() <= 0f) return;
		Object at = Global.getSector().getPersistentData().get(KEY_UPKEEP_AT);
		long now = Global.getSector().getClock().getTimestamp();
		float days = at instanceof Long ? Global.getSector().getClock().getElapsedDaysSince((Long) at) : 0f;
		Global.getSector().getPersistentData().put(KEY_UPKEEP_AT, now);
		if (days <= 0f) return;
		// the player's built navy pays too (2026-10-11, docs/fleet-provisions.md):
		// from the colony stockpiles, hulls lost when they go unpaid, as every navy
		List<String> ids = new ArrayList<String>(ThreatWarState.warFactionIds());
		FactionAPI player = Global.getSector().getPlayerFaction();
		if (player != null && !ids.contains(player.getId()) && built(player.getId()) > 0f) ids.add(player.getId());
		for (String factionId : ids) {
			if (Factions.THREAT.equals(factionId)) continue;
			maintain(factionId, days);
		}
	}

	protected static void maintain(String factionId, float days) {
		float rate = standingRate(factionId);
		float home = builtAtHome(factionId);
		if (home <= 0f || rate <= 0f) return;
		float want = home * rate * days / 30f;
		// hulls at home eat from the navy's stores at home - any colony's stock
		// above its floor (the user, 2026-10-11: fine for a garrisoned navy; a fleet
		// away carries its own hold, ThreatUpkeep)
		List<MarketAPI> markets = marketsOf(factionId);
		float standing = 0f;
		for (MarketAPI m : markets) standing += standingFP(m);
		float paid = 0f;
		if (standing > 0f) {
			for (MarketAPI m : markets) {
				paid += ThreatReserves.drawAbove(m, Commodities.SUPPLIES, want * standingFP(m) / standing);
			}
		}
		for (MarketAPI m : markets) {
			if (paid >= want) break;
			paid += ThreatReserves.drawAbove(m, Commodities.SUPPLIES, want - paid);
		}
		float unpaid = Math.max(0f, want - paid);
		// the unpaid is demand the faction's planner builds for (ThreatFactionStock.shortest)
		if (unpaid > 0f) ThreatFactionStock.noteDemand(factionId, Commodities.SUPPLIES, unpaid);
		float lost = unpaid > 0f ? starve(factionId, unpaid / rate, unpaid) : 0f;
		scrapIdle(factionId, days);
		float[] t = upkeepTally.get(factionId);
		if (t == null) {
			t = new float[3];
			upkeepTally.put(factionId, t);
		}
		t[0] += want;
		t[1] += paid;
		t[2] += lost;
	}

	/** The player's Navy Unpaid notice: {fleet points struck, supplies unpaid} since the last one, and when that went out (not saved: a load sends the next at once). */
	protected static final float[] unpaidNote = new float[2];
	protected static long unpaidNoteAt = 0L;

	/** Built hulls the faction could not keep up, struck off its navy (never a debt: vanilla's patrols are not charged). Returns the FP struck. */
	protected static float starve(String factionId, float fp, float unpaid) {
		fp = Math.min(fp, built(factionId));
		if (fp <= 0f) return 0f;
		builtMap().put(factionId, built(factionId) - fp);
		ThreatIncConfig.logQuiet("hull_starve_" + factionId, "Hulls: " + ThreatWarState.displayName(factionId)
				+ " cannot keep up " + (int) fp + " FP (" + (int) unpaid + " supplies unpaid): " + (int) built(factionId)
				+ " built, " + (int) debt(factionId) + " lost, " + (int) freeFP(factionId) + " free");
		FactionAPI player = Global.getSector().getPlayerFaction();
		if (player != null && factionId.equals(player.getId()) && fp >= 1f) {
			// once when it starts, then a month's total at a time (198 notices in seven months, 2026-12-12)
			unpaidNote[0] += fp;
			unpaidNote[1] += unpaid;
			float since = unpaidNoteAt == 0L ? -1f : Global.getSector().getClock().getElapsedDaysSince(unpaidNoteAt);
			if (since < 0f || since >= 30f) {
				ThreatNotice.titled("Navy Unpaid").bad().icon(player)
						.line("%s fleet points struck off the navy", ThreatNotice.hl(Misc.getWithDGS(Math.round(unpaidNote[0]))))
						.line("%s supplies unpaid; %s fleet points built remain",
								ThreatNotice.hl(Misc.getWithDGS(Math.round(unpaidNote[1]))),
								ThreatNotice.hl(Misc.getWithDGS(Math.round(built(factionId)))))
						.send();
				unpaidNote[0] = 0f;
				unpaidNote[1] = 0f;
				unpaidNoteAt = Global.getSector().getClock().getTimestamp();
			}
		}
		return fp;
	}

	// ------------------------------------------------------------------
	// what the pool can pay
	// ------------------------------------------------------------------

	/** The share of a scrapped hull's supplies deposit that comes back (the swarm's recycleForUpkeep keeps 0.8 of a fleet's points). */
	public static final float SCRAP_RECOVERY = 0.8f;
	/**
	 * WAR WANTS - THE RECYCLING (the user, 2026-10-20: "too many hulls? recycle and rebuild something else"; the
	 * swarm's ThreatColonyManager.recycleForUpkeep): while a supplies want the faction could not pay stands
	 * (ThreatFactionStock.shortWant), built hulls at home beyond what its supplies surplus keeps (suppliesKeepFP)
	 * are scrapped over a month - struck off the built navy and their supplies deposit
	 * (expeditionSuppliesPerPoint a difficulty point, SCRAP_RECOVERY of it) banked at the hull port. hw244a:
	 * the Persean League kept 17,461 FP of hulls free and idle, their standing upkeep eating the supplies its
	 * relief could not be provisioned with. Knob threatinc_scrapIdleHulls. Returns the points scrapped.
	 */
	protected static float scrapIdle(String factionId, float days) {
		if (!ThreatIncConfig.scrapIdleHulls() || factionId == null || days <= 0f) return 0f;
		if (ThreatFactionStock.shortWant(factionId, Commodities.SUPPLIES) <= 0f) return 0f;
		float home = builtAtHome(factionId), keep = suppliesKeepFP(factionId);
		if (keep >= home) return 0f;
		float fp = Math.min(home - keep, (home - keep) * Math.min(1f, days / 30f));
		fp = Math.min(fp, built(factionId));
		if (fp < 1f) return 0f;
		MarketAPI port = hullPort(factionId);
		if (port == null) return 0f;
		builtMap().put(factionId, built(factionId) - fp);
		float supplies = fp / IncursionManager.FP_PER_RESPONSE_DIFFICULTY * ThreatIncConfig.expeditionSuppliesPerPoint() * SCRAP_RECOVERY;
		ThreatReserves.deposit(port.getId(), Commodities.SUPPLIES, supplies);
		ThreatIncConfig.log("Hulls: " + ThreatWarState.displayName(factionId) + " scraps " + (int) fp + " FP of idle hulls for "
				+ (int) supplies + " supplies at " + port.getName() + " (" + (int) built(factionId) + " built, the supplies keep "
				+ (int) keep + " FP; supplies wanted " + (int) ThreatFactionStock.shortWant(factionId, Commodities.SUPPLIES) + ")");
		return fp;
	}
	/** Fleet points the faction's fleets out hold against the pool (the ledger's live entries). */
	public static float committedFP(String factionId) {
		float sum = 0f;
		for (ThreatAidCapacity.Commitment c : ThreatAidCapacity.all()) {
			if (c.lostTimestamp != 0L) continue;
			MarketAPI m = c.marketId != null ? Global.getSector().getEconomy().getMarket(c.marketId) : null;
			if (m != null && factionId.equals(m.getFactionId())) sum += c.fp;
		}
		return sum;
	}

	/** Hulls the faction can send now: standing, less out, less lost and unbuilt. Never below 0. */
	public static float freeFP(String factionId) {
		if (factionId == null) return 0f;
		return Math.max(0f, standingFP(factionId) - committedFP(factionId) - debt(factionId));
	}

	/** Caps a reserve's payable fleet points at the faction's free hulls; payable unchanged with the pool off. */
	public static float cap(MarketAPI base, float payable) {
		if (!enabled() || base == null || payable <= 0f) return payable;
		return Math.min(payable, freeFP(base.getFactionId()));
	}

	/** One line for a faction: standing (built by its yards), out, lost, free, and the month's output. */
	public static String describe(String factionId) {
		return ThreatWarState.displayName(factionId) + " hulls " + (int) standingFP(factionId) + " FP (" + (int) built(factionId) + " built): "
				+ (int) committedFP(factionId) + " out, " + (int) debt(factionId) + " lost, "
				+ (int) freeFP(factionId) + " free; yards " + (int) productionFP(factionId) + " FP/mo";
	}

	/** The month line for the log: every mobilised faction and the player's. */
	public static void logMonth() {
		if (!enabled()) return;
		List<String> ids = new ArrayList<String>(ThreatWarState.warFactionIds());
		FactionAPI player = Global.getSector().getPlayerFaction();
		if (player != null && !ids.contains(player.getId())) ids.add(player.getId());
		for (String id : ids) {
			float[] t = upkeepTally.remove(id);
			ThreatIncConfig.log("Hulls: " + describe(id) + (t != null ? "; standing upkeep paid " + (int) t[1] + " of "
					+ (int) t[0] + " supplies" + (t[2] >= 1f ? ", " + (int) t[2] + " FP starved" : "") : ""));
			String yards = yardStates(id);
			if (yards != null) ThreatIncConfig.log("Yards: " + ThreatWarState.displayName(id) + " - " + yards);
		}
	}

	/**
	 * The month's log of a faction's yards, one clause each: what it makes, and when that is less than it could
	 * (shipUnits under the ships good's max supply) why - disrupted, building, or the inputs it is short of.
	 * Null with no yard standing. Log only (hw361b, 2026-12-15: three factions' yards read 0 FP a month for
	 * hundreds of days with the yard uneaten, and the log could not say why).
	 */
	protected static String yardStates(String factionId) {
		StringBuilder sb = new StringBuilder();
		for (MarketAPI m : marketsOf(factionId)) {
			Industry yard = m.getIndustry(Industries.HEAVYINDUSTRY);
			if (yard == null) yard = m.getIndustry(Industries.ORBITALWORKS);
			if (yard == null) continue;
			CommodityOnMarketAPI ships = m.getCommodityData(Commodities.SHIPS);
			float max = ships != null ? ships.getMaxSupply() : 0f;
			float units = shipUnits(m);
			if (sb.length() > 0) sb.append("; ");
			sb.append(m.getName()).append(" ").append(yard.getId()).append(" ").append((int) units).append(" units");
			if (yard.isDisrupted()) sb.append(", disrupted ").append((int) yard.getDisruptedDays()).append(" d");
			else if (ThreatOccupation.consuming(yard)) sb.append(", the swarm eating it");
			else if (ThreatOccupation.underConstruction(yard)) sb.append(", building");
			else if (!yard.isFunctional()) sb.append(", not functional");
			else if (units < max || units <= 0f) {
				sb.append(" of ").append((int) max).append(", short:");
				for (com.fs.starfarer.api.util.Pair<String, Integer> d : yard.getAllDeficit()) {
					if (d.two != null && d.two > 0) sb.append(" ").append(d.one).append(" ").append(d.two);
				}
			}
		}
		return sb.length() > 0 ? sb.toString() : null;
	}
}
