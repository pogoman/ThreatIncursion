package threatinc;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.ai.FleetAssignmentDataAPI;
import com.fs.starfarer.api.campaign.econ.CommodityOnMarketAPI;
import com.fs.starfarer.api.campaign.econ.Industry;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.econ.MutableCommodityQuantity;
import com.fs.starfarer.api.impl.campaign.fleets.RouteManager.OptionalFleetData;
import com.fs.starfarer.api.impl.campaign.fleets.RouteManager.RouteData;
import com.fs.starfarer.api.impl.campaign.fleets.RouteManager.RouteSegment;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.Industries;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.MilitaryResponseScript;
import com.fs.starfarer.api.impl.campaign.intel.group.GenericRaidFGI;
import com.fs.starfarer.api.impl.campaign.procgen.StarSystemGenerator;
import com.fs.starfarer.api.impl.campaign.procgen.themes.WarfleetAssignmentAI;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.MarketCMD;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.MarketCMD.BombardType;
import com.fs.starfarer.api.util.Misc;

/**
 * NPC siege expedition against Threat colonies - the successor to the plain
 * saturation-purge {@code GenericRaidFGI}. Leaves {@code params.bombardment}
 * null so {@code FGRaidAction.performRaid} routes every pass (live-fleet and
 * autoresolve alike) through {@link #doCustomRaidAction}, which applies the
 * siege doctrine:
 *
 * <ul>
 * <li>THE ORBITAL DUEL (2026-09-06, the strike's doctrine mirrored -
 * docs/ground-war.md "Sieges from orbit"): a live fleet over a hive not yet
 * ready to be landed on delivers a slice of the siege instead of a pass
 * ({@link SiegeRaidAction#performRaid}, {@link #siegePass}): its fleet
 * points against the hive's ground-defence figure suppress the war-strata,
 * each day finding fewer targets, and the weapon growths answer with ships
 * lost. The landing waits until orbit has done what it can - a day buys
 * less than the defenders repair, or the ordnance is spent - or the troops
 * could hold as they are ({@link ThreatGroundFronts#readyToLand}); the ground
 * forces landed next open the door for...</li>
 * <li>...COMMANDO RAIDS against whatever on the world takes the most from
 * the hive ({@link #pickRaidTarget}: the Core, the Nexus, a port the world
 * imports through, or an economy industry that is the hive's best source of
 * something), the same targeted disruption a player raid applies - feeding
 * {@link ThreatColonyManager#computeHealth}'s decline engine with no extra
 * plumbing.</li>
 * </ul>
 *
 * <p>Once orbit has done what it can the expedition lands its marines as a
 * ground front ({@link ThreatGroundFronts}), and a ground victory ends the
 * colony. A world its navy finds cheaper to raze (the raze task,
 * IncursionManager.razeWorlds) takes saturation instead, level by level
 * until it is gone ({@link #razePass}) - the other way a colony dies. Every
 * day of bombardment burns ordnance the expedition drew at launch
 * ({@link #ordnance}, {@link #razeFuel}): no fuel, no bombardment. Siege
 * slices spend no pass; the pass budget is
 * IncursionManager.expeditionPasses (a softening pass, the landing, and one
 * for every fleet to reinforce the front with whatever is still aboard; no
 * fixed count since 2026-09-29 - and once the marines are ashore a pass
 * with too few left to crew a raid (frontMinMarines) simply stands down rather
 * than mount a zero-marine commando raid that only gets repulsed).
 *
 * Every pass is recorded; when the expedition ends (for any reason) a
 * {@link ThreatSiegeReportIntel} sitrep is posted detailing what was done to
 * each planet, estimated marine losses, and the colonies' current state.
 */
public class ThreatPurgeFGI extends GenericRaidFGI {

	/** One ground action taken by the expedition, for the after-action report. */
	public static class SiegeActionRecord {
		public String marketId;
		public String marketName;
		/** Player-facing action name: "Tactical bombardment", "Ground landing", "Commando raid". */
		public String action;
		/** Industries hit, comma-joined; the troops landed for a ground landing. */
		public String targets;
		/** Approximate days of disruption inflicted (0 if none). */
		public int disruptDays;
		public boolean success;
		/** Estimated marine casualties - NPC ground actions are abstract. */
		public int estMarinesLost;
		public int sizeBefore;
		public boolean destroyed;
		/** Campaign timestamp of the action; the sitrep posts weeks later, on the fleets' return. */
		public long timestamp;
	}

	protected List<SiegeActionRecord> siegeActions = new ArrayList<SiegeActionRecord>();
	protected boolean reportPosted = false;
	/** True for an expedition the player paid for (player-faction fleets). */
	protected boolean playerCommissioned = false;

	/**
	 * STRATEGY LAYER (docs/strategy-layer.md): a mobilised faction's
	 * expedition carries its landing force as REAL cargo. The allotment is
	 * what was drawn from the base's reserve and is still with the
	 * expedition; while the fleets are spawned it is kept in step with what
	 * is actually aboard (a transport destroyed in space is marines lost),
	 * and while they are abstract (route mode) it is the figure the landing
	 * uses, discounted by the route's damage.
	 */
	protected boolean carriesCargo = false;
	protected float marinesAllotted = 0f;
	protected float armamentsAllotted = 0f;
	/** Loaded so far during the current spawn pass. */
	protected float marinesLoaded = 0f;
	protected float armamentsLoaded = 0f;

	public ThreatPurgeFGI(GenericRaidParams params, boolean playerCommissioned) {
		super(params);
		this.playerCommissioned = playerCommissioned;
	}

	// ------------------------------------------------------------------
	// THE GRAND FLEET (ThreatGrandFleets, the user 2026-10-26)
	// ------------------------------------------------------------------
	/** This expedition is a leg of its faction's grand fleet: it bombards with or without marines, and when done with its system hops to the next (ThreatGrandFleets.legDone) instead of turning home. */
	protected boolean grandFleet = false;
	protected int grandLeg = 0;
	/** This leg handed everything aboard to the next: no refund, no settlement, no return. */
	protected boolean hopped = false;
	/** Worlds this expedition's bombardment or landing destroyed (ThreatGrandFleets.legDone credits only these). */
	protected java.util.Set<String> razed;
	/** The entity the next constructed expedition sails FROM in place of its source - a grand fleet's hop, the system it just fought in. Read once in { #initActions}, during the super constructor, so it is static. */
	protected static transient com.fs.starfarer.api.campaign.SectorEntityToken hopFrom;

	public void setGrandFleet(int leg) {
		grandFleet = true;
		grandLeg = leg;
	}

	/**
	 * AN NPC NAVY'S EXPEDITION UNDER THE SUPPRESSION DOCTRINE (the user, 2026-12-13: "the whole grand fleet thing
	 * should be replaced with this new logic"; ThreatGrandFleets.musterDoctrine): typed like the player's Attack
	 * (ThreatSuppression) and flown like it - it divides, bombs, raids, lands - and nothing of a grand fleet's.
	 */
	protected boolean navy = false;

	public void setNavy() {
		navy = true;
	}

	public boolean isNavy() {
		return navy;
	}

	/** Flown by the doctrine: the player's commission or an NPC navy's expedition. */
	protected boolean doctrinal() {
		return playerCommissioned || navy;
	}

	public boolean isGrandFleet() {
		return grandFleet;
	}

	/** Bombards this hive with or without marines while its ordnance lasts: a grand fleet, or the player's commissioned expedition (the user, 2026-12-11: "it left with zero marines cause its meant to be a bombard fleet"). */
	public boolean bombardsDry(MarketAPI market) {
		return (grandFleet || doctrinal()) && market != null && ThreatGroundFronts.strataTarget(market);
	}

	// ------------------------------------------------------------------
	// THE BOMBING RAID (the user, 2026-12-11): a commission with no marines aboard. Fuel to raze
	// one of its hives outright: it focuses that hive and fights for its orbit. Fuel for none: it
	// softens the system - bombards wherever no swarm holds the orbit, moves on after
	// SOFTEN_DAYS_PER_WORLD, never fights the swarms for an orbit - and goes home once the fuel is
	// spent. One hive: it stays over it. Marines aboard: the siege as before.
	// ------------------------------------------------------------------
	/** Days a softening raid bombards one world before it moves on to the next. */
	public static final float SOFTEN_DAYS_PER_WORLD = 5f;
	/** Each hive's last bombardment by this expedition (market id -> clock timestamp): the soften rotation goes to the least recent. */
	protected Map<String, Long> lastBombed;

	/** A commission sent without marines (or with none left aboard): a bombing raid. */
	public boolean dryRaid() {
		return doctrinal() && carriesCargo && marinesAboard() < ThreatIncConfig.frontMinMarines();
	}

	/** The marines the expedition carries: aboard its live fleets, else its allotment less route damage. */
	protected float marinesAboard() {
		if (!anyFleetLive()) return marinesAllotted * (1f - routeDamage());
		float marines = 0f;
		for (CampaignFleetAPI fleet : getFleets()) {
			if (fleet == null || !fleet.isAlive() || fleet.isExpired()) continue;
			marines += fleet.getCargo().getMarines();
		}
		return marines;
	}

	/** The fuel razing every stratum of the hive costs. */
	public static float razeCost(MarketAPI market) {
		return ThreatStrata.of(market) * ThreatGroundFronts.fuelPerStratum();
	}

	/** The hives of these worlds a bombing raid can work: in the economy, a hive, bombed with or without marines. */
	protected List<MarketAPI> dryHives(List<MarketAPI> worlds) {
		List<MarketAPI> hives = new ArrayList<MarketAPI>();
		if (worlds == null) return hives;
		for (MarketAPI m : worlds) {
			if (m == null || !m.isInEconomy() || !ThreatGroundFronts.isHiveTarget(m) || !bombardsDry(m)) continue;
			hives.add(m);
		}
		return hives;
	}

	/** The cheapest of these hives the ordnance left razes outright, or null - the bombing raid's focus. */
	public MarketAPI razeableTarget(List<MarketAPI> hives) {
		MarketAPI best = null;
		float bestCost = 0f;
		for (MarketAPI m : hives) {
			float cost = razeCost(m);
			if (cost > ordnanceLeft()) continue;
			if (best == null || cost < bestCost) {
				best = m;
				bestCost = cost;
			}
		}
		return best;
	}

	/** Whether the bombing raid softens these hives: two or more, and fuel to raze none of them. */
	public boolean softens(List<MarketAPI> hives) {
		return dryRaid() && hives != null && hives.size() >= 2 && razeableTarget(hives) == null;
	}

	/** The cheapest raze among these hives, for the logs. */
	protected static float cheapestRaze(List<MarketAPI> hives) {
		float min = Float.MAX_VALUE;
		for (MarketAPI m : hives) min = Math.min(min, razeCost(m));
		return min == Float.MAX_VALUE ? 0f : min;
	}

	/** Notes a bombardment of the world now (the soften rotation's order). */
	protected void noteBombed(MarketAPI market) {
		if (market == null) return;
		if (lastBombed == null) lastBombed = new LinkedHashMap<String, Long>();
		lastBombed.put(market.getId(), Global.getSector().getClock().getTimestamp());
	}

	/** The daily siege's worlds it is not done with. */
	protected List<MarketAPI> dailyOpen(SiegeRaidAction action) {
		List<MarketAPI> open = new ArrayList<MarketAPI>();
		for (MarketAPI m : dailyWorlds(action)) {
			if (siegeResolved != null && siegeResolved.contains(m.getId())) continue;
			open.add(m);
		}
		return open;
	}

	/** The off-screen soften rotation's next hive after {@code w}: no swarm over its orbit, bombarded least recently; null for none. */
	protected MarketAPI softenNextDaily(List<MarketAPI> hives, MarketAPI w) {
		String ourId = ourFactionId();
		MarketAPI best = null;
		long bestAt = 0L;
		for (MarketAPI m : hives) {
			if (m == w || ourId == null) continue;
			if (livePoints(ThreatGroundFronts.hostileFleetsNear(ourId, m)) > 0f) continue;
			long at = lastBombedAt(m);
			if (best == null || at < bestAt) {
				best = m;
				bestAt = at;
			}
		}
		return best;
	}

	/**
	 * THE SAT BOMB RUN (the user, 2026-12-11: "they should sat bomb the most valuable planet industry wise
	 * then move to the next to get that 365 disruption timer started"): what a softening raid's sat bomb
	 * would take offline at the hive - the build cost of each industry ThreatSatBomb disrupts that is not
	 * already down for more than a month.
	 */
	public static float satBombValue(MarketAPI market) {
		float value = 0f;
		for (com.fs.starfarer.api.campaign.econ.Industry ind : ThreatSatBomb.targets(market)) {
			if (ind.getDisruptedDays() > 30f) continue;
			value += Math.max(1f, ind.getBuildCost());
		}
		return value;
	}

	/** The softening raid's next sat bomb: the hive not yet bombed, orbit free, with the most industry to take offline that a fleet of fp can pay to bomb; null for none. */
	public MarketAPI satBombTarget(List<MarketAPI> hives, float fp) {
		if (!ThreatSatBomb.enabled() || fp <= 0f || hives == null) return null;
		String ourId = ourFactionId();
		MarketAPI best = null;
		float bestValue = 0f;
		for (MarketAPI m : hives) {
			if (satBombed != null && satBombed.contains(m.getId())) continue;
			if (ourId != null && ThreatGroundFronts.orbitContestedFor(ourId, m)) continue;
			float value = satBombValue(m);
			if (value <= 0f) continue;
			float price = ThreatSatBomb.price(m, fp);
			if (price <= 0f || price > ordnanceLeft()) continue;
			if (best == null || value > bestValue) {
				best = m;
				bestValue = value;
			}
		}
		return best;
	}

	/** The softening raid's sat bomb over the hive by a fleet of fp, paid from the ordnance. True when dropped. */
	public boolean raidSatBomb(MarketAPI market, float fp, String where) {
		if (market == null || fp <= 0f || !ThreatGroundFronts.strataTarget(market)) return false;
		float price = ThreatSatBomb.price(market, fp);
		if (price <= 0f || (paysOrdnance && ordnance < price)) return false;
		if (satBombed == null) satBombed = new java.util.HashSet<String>();
		satBombed.add(market.getId());
		recordRazing(market.getId(), market.getName(), market.getSize(), false);
		float[] sat = ThreatSatBomb.drop(market, fp, ourFactionId(), razeReason());
		if (paysOrdnance) ordnance = Math.max(0f, ordnance - price);
		noteBombed(market);
		boolean gone = sat[2] > 0f;
		if (gone) recordRazing(market.getId(), market.getName(), market.getSize(), true);
		if (!ThreatGroundFronts.isHiveTarget(market)) markRazed(market.getId());
		ThreatIncConfig.log("Bombing raid on " + where + ": sat bomb on " + market.getName() + " by " + (int) fp + " FP for "
				+ (int) price + " fuel, " + (int) sat[1] + " industries disrupted" + (gone ? ", destroyed" : "")
				+ "; " + (int) ordnanceLeft() + " ordnance left");
		return true;
	}

	/** Whether this expedition has bombarded or sat bombed any world. */
	public boolean bombedAny() {
		return (lastBombed != null && !lastBombed.isEmpty()) || (satBombed != null && !satBombed.isEmpty());
	}

	/** Days a bombing raid's fleets ignore every other fleet once they turn for home (notifyActionFinished). */
	public static final float DRY_HOME_BLINKER_DAYS = 30f;

	/** When this expedition last bombarded the world; 0 for never. */
	protected long lastBombedAt(MarketAPI market) {
		if (market == null || lastBombed == null) return 0L;
		Long at = lastBombed.get(market.getId());
		return at != null ? at : 0L;
	}

	public int grandLeg() {
		return grandLeg;
	}

	public void markHopped() {
		hopped = true;
	}

	/** Whether this expedition destroyed the world with that id. */
	public boolean razed(String marketId) {
		return marketId != null && razed != null && razed.contains(marketId);
	}

	protected void markRazed(String marketId) {
		if (marketId == null) return;
		if (razed == null) razed = new java.util.HashSet<String>();
		razed.add(marketId);
	}

	public boolean hopped() {
		return hopped;
	}

	/** A hop with the fleets spawned: the next leg takes the live fleets as they are, and this leg has none left to send home. */
	public void adoptFleetsFrom(ThreatPurgeFGI old) {
		if (old == null || !old.isSpawnedFleets()) return;
		fleets.addAll(old.fleets);
		old.fleets.clear();
		setSpawnedFleets(true);
		setTotalFPSpawned(old.getTotalFPSpawned());
		everSpawned = true;
	}

	/** A hop sails from where the last leg fought (hopFrom), not from the source: the travel action starts there and there is no departure wait. */
	@Override
	protected void initActions() {
		super.initActions();
		com.fs.starfarer.api.campaign.SectorEntityToken from = hopFrom;
		hopFrom = null;
		if (from == null || raidAction == null || raidAction.getWhere() == null) return;
		com.fs.starfarer.api.impl.campaign.intel.group.FGTravelAction t =
				new com.fs.starfarer.api.impl.campaign.intel.group.FGTravelAction(from, raidAction.getWhere().getCenter());
		int idx = travelAction != null ? actions.indexOf(travelAction) : -1;
		if (idx >= 0) {
			t.setId(travelAction.getId());
			t.setIntel(this);
			actions.set(idx, t);
		} else {
			addAction(t, "travel_hop");
		}
		travelAction = t;
		if (waitAction != null) actions.remove(waitAction);
		origin = from;
		// super.initActions built the route from the stock actions - a wait at the source, a travel from
		// it - so the current segment's action was never among this leg's, and vanilla's spawn (the player
		// in range) threw every action away and aborted (run gf2: all four hops). Rebuilt from the hop's.
		if (route != null) com.fs.starfarer.api.impl.campaign.fleets.RouteManager.getInstance().removeRoute(route);
		int total = 0;
		for (Integer i : params.fleetSizes) total += i;
		createRoute(params.factionId, total, params.fleetSizes.size(), null, params);
	}

	public boolean isPlayerCommissioned() {
		return playerCommissioned;
	}

	/** Whose operation this is for a notice (ThreatNotice.fleetOp): the player's when commissioned, else its faction's. */
	public com.fs.starfarer.api.campaign.FactionAPI opActor() {
		return playerCommissioned ? Global.getSector().getPlayerFaction() : getFaction();
	}

	public void setCargoAllotment(int marines, float armaments) {
		carriesCargo = true;
		marinesAllotted = Math.max(0, marines);
		armamentsAllotted = Math.max(0f, armaments);
	}

	/** Fuel for the passage and supplies drawn from the base at launch (refunded in part on return). */
	protected float fuelDrawn = 0f;
	protected float suppliesDrawn = 0f;

	public void setProvisions(float fuel, float supplies) {
		fuelDrawn = Math.max(0f, fuel);
		suppliesDrawn = Math.max(0f, supplies);
	}

	/**
	 * The HOLD (docs/fleet-provisions.md): the ships' supplies for the whole
	 * trip, drawn at launch beside the deposit and burned by ThreatUpkeep at
	 * the expedition's fighting strength, spawned or not; restocked at a base
	 * of its faction in the target system; what is left comes home with the
	 * hulls (refundOnReturn). 0 on sieges from before 2026-10-11.
	 */
	protected float hold = 0f;
	protected float holdFull = 0f;

	public void setHold(float supplies) {
		hold = Math.max(0f, supplies);
		holdFull = hold;
	}

	public float hold() {
		return hold;
	}

	public float holdFull() {
		return holdFull;
	}

	/** Takes up to {@code amount} from the hold; returns what was taken. */
	public float burnHold(float amount) {
		float taken = Math.max(0f, Math.min(hold, amount));
		hold -= taken;
		return taken;
	}

	public void stockHold(float amount) {
		if (amount > 0f) hold += amount;
	}

	/**
	 * ORDNANCE (docs/suppression-balance.md v2, 2026-09-28: fuel is ordnance):
	 * fuel drawn at launch for the bombardment itself, apart from the passage
	 * (IncursionManager.expeditionFuel). Every siege slice burns
	 * bombardFuelPerDay a day out of it; out of it, orbit has done what it can
	 * and the troops land on what it left. What is not burned comes home with
	 * the refund. An expedition that drew none - no reserve behind it, or one
	 * sailing from before ordnance existed - bombards as it always did
	 * ({@link #paysOrdnance} false).
	 */
	protected float ordnance = 0f;
	/** Fuel set aside at launch to raze the worlds in {@link #razeIds}: poured by the razing passes alone. */
	protected float razeFuel = 0f;
	protected boolean paysOrdnance = false;
	/** Worlds this expedition razes from orbit instead of landing on (IncursionManager.razeWorlds). */
	protected java.util.Set<String> razeIds = new java.util.LinkedHashSet<String>();
	/** Hive id -> the bombing squadron saturating it ({@link #squadron}): {fleet points sent in, fleet points left}. Null in a save from before squadrons. */
	protected java.util.Map<String, float[]> squadrons;
	/** Hives this expedition has sat-bombed (ThreatSatBomb): one act a world. */
	protected java.util.Set<String> satBombed;
	/** Saturation days-down goal of the Bombard order's tier (IncursionManager.bombardGoalDays; 0: the commander's stop, and every save from before tiers). */
	protected float downGoal = 0f;

	/**
	 * The term the player's Attack STAYS IN THE SYSTEM, every world together (the ledger's Days lever;
	 * IncursionManager.launchSiegeExpedition termDays; the user, 2026-10-31 evening, on "Holds each world up
	 * to 240 days": "so theres 6 colonies in a system it can stay in the system over 1200 days?" - it could,
	 * for an hour); 0 - and every older save - the NPC rule, siegeOrbitDays a world.
	 */
	protected float orbitTermDays;
	/** Days the daily siege has run in the system (the raid segment's elapsed, {@link #dailyDay}): what the term is spent against. */
	protected float termElapsed;

	public void setOrbitTerm(float days) {
		orbitTermDays = Math.max(0f, days);
	}

	/** Days one world's siege may run: the whole term for a player's Attack (spent across its worlds, {@link #worldDaysUp}), else siegeOrbitDays a world. */
	public float orbitDays() {
		return orbitTermDays > 0f ? orbitTermDays : ThreatIncConfig.siegeOrbitDays();
	}

	/** Whether the days are up on the world under siege: the term spent in the system (an Attack), else siegeOrbitDays over this world. */
	protected boolean worldDaysUp() {
		return orbitTermDays > 0f ? termElapsed >= orbitTermDays - 0.5f : abstractWorldDays >= ThreatIncConfig.siegeOrbitDays();
	}

	/** Days left on the world under siege when live fleets take it up ({@link #spawnBuiltAndStaged}'s re-timing): the term less the days spent, else siegeOrbitDays less this world's. */
	protected float worldDaysLeft() {
		return Math.max(1f, orbitTermDays > 0f ? orbitTermDays - termElapsed : ThreatIncConfig.siegeOrbitDays() - abstractWorldDays);
	}

	public void setDownGoal(float days) {
		downGoal = Math.max(0f, days);
	}

	public void setOrdnance(float tactical, float razing) {
		ordnance = Math.max(0f, tactical);
		razeFuel = Math.max(0f, razing);
		paysOrdnance = true;
	}

	public void setRazeWorlds(java.util.Collection<String> ids) {
		razeIds = new java.util.LinkedHashSet<String>();
		if (ids != null) razeIds.addAll(ids);
	}

	/** The war council play this siege serves (ThreatPlays), or null for one the old launch sent. */
	protected String playId;

	public String getPlayId() { return playId; }

	public void setPlayId(String id) { playId = id; }

	/** The fleet points of this siege's play already in the target's system (its hunting forces): they fight beside it, so a break-off weighs them. 0 for a siege without a play. */
	protected float friendsNear(MarketAPI world) {
		if (playId == null || world == null || world.getStarSystem() == null) return 0f;
		return ThreatSoftening.playFP(playId, world.getStarSystem());
	}

	/** Vanilla's colony-threat alarm only when a target is the player's (ThreatStrikeFGI.getCommMessageSound). */
	@Override
	public String getCommMessageSound() {
		if (!isSendingUpdate() && !ThreatStrikeFGI.targetsPlayer(getParams())) return getSoundMajorPosting();
		return super.getCommMessageSound();
	}

	/** Every world the expedition sailed for is one it razes. */
	public boolean razesAll() {
		if (getParams() == null || getParams().raidParams == null) return false;
		for (MarketAPI target : getParams().raidParams.allowedTargets) {
			if (!razes(target)) return false;
		}
		return !getParams().raidParams.allowedTargets.isEmpty();
	}

	/**
	 * A siege called off inside vanilla's segment-end resolve aborts, and
	 * vanilla then finishes the expired route as a plain failure, which would
	 * clear the abort (reviewed 2026-09-29): an abort stands.
	 */
	@Override
	public void finish(boolean isAbort) {
		if (!isAbort && isAborted()) return;
		// forces still in orbit over the base are its guards again
		releaseStagedLive();
		super.finish(isAbort);
	}

	/** Whether the expedition razes this world rather than lands on it. */
	public boolean razes(MarketAPI market) {
		return market != null && razeIds != null && razeIds.contains(market.getId());
	}

	/** The tactical ordnance left for the siege slices; without limit for an expedition that drew none. */
	public float ordnanceLeft() {
		return paysOrdnance ? Math.max(0f, ordnance - bombsOwed(null)) : Float.MAX_VALUE;
	}

	/** The fuel left for the razing passes; without limit for an expedition that drew none. */
	public float razeFuelLeft() {
		return paysOrdnance ? razeFuel : Float.MAX_VALUE;
	}

	/**
	 * Pays a slice's ordnance out of what the expedition carries: the days of
	 * bombardment a fleet of fp gets from what is left, never more than asked,
	 * the fuel burned.
	 */
	protected float burnOrdnance(MarketAPI market, float fp, float days) {
		float want = ThreatGroundFronts.bombardFuelPerDay(market, fp) * days;
		if (!paysOrdnance || want <= 0f) return days;
		// the task groups' sat bombs come first: the slices burn what the pool holds past them
		float paid = Math.min(want, Math.max(0f, ordnance - bombsOwed(null)));
		ordnance -= paid;
		return days * paid / want;
	}

	/** Set once the fleets have become real - one-way; vanilla never re-abstracts them. */
	protected boolean everSpawned = false;

	/**
	 * Hands a live expedition fleet to the returns ledger: it sails home on a
	 * tracked leg and whatever is aboard - marines, armaments - is credited to
	 * the base when it arrives. A fleet lost on the way home returns nothing.
	 */
	protected boolean sendHomeTracked(CampaignFleetAPI fleet) {
		MarketAPI base = params != null ? params.source : null;
		if (fleet == null || base == null || !fleet.isAlive() || fleet.isExpired()) return false;
		String factionId = getFaction() != null ? getFaction().getId() : null;
		return ThreatReturns.sendHome(fleet, factionId, base.getId());
	}

	/**
	 * Every road home vanilla knows - the natural return once the siege is
	 * done, an abort, a fleet cut below fleetAbortsMissionFPFraction and sent
	 * back alone - runs through here. A cargo expedition's fleets take the
	 * tracked leg instead of vanilla's untracked return-and-despawn, so the
	 * marines still aboard reach the base's reserve rather than vanishing with
	 * the hull.
	 */
	@Override
	protected void giveReturnAssignments(CampaignFleetAPI fleet) {
		// a fleet holding a capacity-ledger entry takes the tracked leg too: it
		// settles that entry on arrival (vanilla's despawning return would read
		// as a loss to the ledger)
		if (fleet != null && (carriesCargo || ThreatAidCapacity.heldBy(fleet) != null)) {
			cutLoose(fleet);
			fleet.getMemoryWithoutUpdate().set(MemFlags.MEMORY_KEY_FLEET_DO_NOT_GET_SIDETRACKED, true);
			if (sendHomeTracked(fleet)) {
				if (trackedHome == null) trackedHome = new ArrayList<CampaignFleetAPI>();
				if (!trackedHome.contains(fleet)) trackedHome.add(fleet);
				return;
			}
		}
		super.giveReturnAssignments(fleet);
	}

	/**
	 * Fleets vanilla dropped from getFleets() while still alive (stragglers,
	 * fleets cut below fleetAbortsMissionFPFraction) and that are on tracked
	 * legs home: they still count as surviving strength for the provisions
	 * refund.
	 */
	protected List<CampaignFleetAPI> trackedHome = new ArrayList<CampaignFleetAPI>();

	/**
	 * The expedition is over, however it ended - natural return, recalled,
	 * standing down because its targets are gone, or beaten. Real fleets go
	 * home on tracked legs through ONE door, {@link #giveReturnAssignments},
	 * which vanilla calls for every fleet when the group finishes; here they
	 * are only counted, for the provisions refund. They settle on arrival:
	 * what is aboard is what survived, a fleet lost on the way returns
	 * nothing, and marines on fleets destroyed in the siege died with them. An
	 * expedition that never became real refunds its un-landed allotment less
	 * the route's damage. Of the passage's fuel only the leg home of the hulls
	 * lost from fleets that came home returns (ThreatReturns.fuelBack); the
	 * ordnance the bombardment did not burn returns whole in those fleets.
	 * Supplies come back at returnRefundMult scaled by the surviving strength,
	 * except an NPC siege's hull share of them, which comes back in full at that
	 * strength. A siege the hull
	 * ledger settled at spawn holds no supplies here: they ride its fleets,
	 * each refunded as it comes home ({@link #settleLedger}).
	 */
	protected void refundOnReturn() {
		if (!carriesCargo) return;
		MarketAPI base = params != null ? params.source : null;
		float keep;
		float marines = 0f;
		float armaments = 0f;
		int homebound = 0;
		// the fuel pools that came home (share of what set out), and the leg home
		// of the hulls those fleets lost (ThreatReturns.fuelBack, fleet by fleet)
		float poolsHome;
		float lostLeg;
		if (everSpawned) {
			float fp = 0f;
			float spawned = 0f;
			float lost = 0f;
			java.util.List<CampaignFleetAPI> counted = new ArrayList<CampaignFleetAPI>();
			for (CampaignFleetAPI fleet : getFleets()) {
				if (fleet == null || !fleet.isAlive() || fleet.isExpired()) continue;
				counted.add(fleet);
				if (trackedHome != null && trackedHome.contains(fleet)) homebound++;
			}
			if (trackedHome != null) {
				for (CampaignFleetAPI fleet : trackedHome) {
					if (fleet == null || !fleet.isAlive() || fleet.isExpired()) continue;
					if (getFleets().contains(fleet)) continue;
					counted.add(fleet);
					homebound++;
				}
			}
			for (CampaignFleetAPI fleet : counted) {
				float now = fleet.getFleetPoints();
				float at = fleet.getMemoryWithoutUpdate().getFloat(KEY_SPAWN_FP);
				if (at < now) at = now;
				fp += now;
				spawned += at;
				lost += at - now;
			}
			float base0 = baselineFP();
			keep = base0 > 0f ? Math.max(0f, Math.min(1f, fp / base0)) : 0f;
			poolsHome = base0 > 0f ? Math.max(0f, Math.min(1f, spawned / base0)) : 0f;
			lostLeg = base0 > 0f ? Math.max(0f, Math.min(1f, lost / base0)) : 0f;
		} else {
			keep = 1f - routeDamage();
			marines = marinesAllotted * keep;
			armaments = armamentsAllotted * keep;
			// the route's damage cannot tell a fleet lost whole from hulls lost
			// out of fleets that come home: read as whole fleets, never free fuel
			poolsHome = Math.max(0f, keep);
			lostLeg = 0f;
		}
		// (2026-09-29) the passage was drawn for the round trip: the survivors
		// burned their way home, so only the lost hulls' leg comes back - it was
		// returnRefundMult x strength, which sailed the whole flotilla home free.
		// Ordnance left over is cargo in the pools that came home, in full
		float unburned = paysOrdnance ? ordnance + razeFuel : 0f;
		float fuel = fuelDrawn * ThreatReturns.RETURN_LEG_SHARE * lostLeg + unburned * poolsHome;
		// (2026-09-29: closed economy - an NPC siege's hulls come home at what
		// survived: the hull share of its supplies in full, ThreatReturns.suppliesBack)
		boolean player = getFaction() != null && getFaction().isPlayerFaction();
		float supplies = ThreatReturns.suppliesBack(suppliesDrawn, keep, player);
		// the hold rides the ships: what is left comes home with the hulls that survived
		supplies += hold * keep;
		hold = 0f;
		holdFull = 0f;
		if (base != null) {
			ThreatReserves.deposit(base.getId(), Commodities.MARINES, marines);
			ThreatReserves.deposit(base.getId(), Commodities.HAND_WEAPONS, armaments);
			ThreatReserves.deposit(base.getId(), Commodities.FUEL, fuel);
			ThreatReserves.deposit(base.getId(), Commodities.SUPPLIES, supplies);
		}
		marinesAllotted = 0f;
		armamentsAllotted = 0f;
		fuelDrawn = 0f;
		suppliesDrawn = 0f;
		ordnance = 0f;
		razeFuel = 0f;
		// the fleets left over a landing or a blockade are not on their way home (run 2026-12-13: "Turned for
		// Pelesius: 21 fleets" on the landing day, the fleets three more weeks on Defend)
		int holding = 0;
		if (trackedHome != null) {
			for (CampaignFleetAPI fleet : trackedHome) {
				if (fleet != null && fleet.isAlive() && !fleet.isExpired()
						&& fleet.getMemoryWithoutUpdate().getBoolean(ThreatFleetOrders.ORDER_FLAG)) holding++;
			}
		}
		holding = Math.min(holding, homebound);
		String home = base != null ? base.getName() : "home";
		if (holding > 0 && holding >= homebound) {
			journal(holding + (holding == 1 ? " fleet holds" : " fleets hold") + " orbit.");
		} else if (holding > 0) {
			journal(holding + (holding == 1 ? " fleet holds" : " fleets hold") + " orbit; " + (homebound - holding) + " turned for " + home + ".");
		} else {
			journal("Turned for " + home + ": " + homebound + " fleets, " + Misc.getWithDGS((int) marines) + " marines aboard.");
		}
		ThreatIncConfig.log("Expedition return to " + (base != null ? base.getName() : "nowhere")
				+ ": " + homebound + " fleets on tracked legs home, " + (int) marines
				+ " marines, " + (int) armaments + " armaments, " + (int) fuel + " fuel (with "
				+ (int) unburned + " ordnance unburned), "
				+ (int) supplies + " supplies refunded (strength " + (int) (keep * 100f) + "%)");
	}

	/**
	 * Surviving strength, 0..1: live fleet points (tracked legs home
	 * included) over what was spawned, or the route's damage while the
	 * expedition was still abstract - the same figure refundOnReturn scales
	 * by. The capacity ledger restations staged detachments at it when the
	 * expedition is over (ThreatAidCapacity.poll).
	 */
	public float survivingFraction() {
		if (!everSpawned) return Math.max(0f, 1f - routeDamage());
		float fp = 0f;
		for (CampaignFleetAPI fleet : getFleets()) {
			if (fleet == null || !fleet.isAlive() || fleet.isExpired()) continue;
			fp += fleet.getFleetPoints();
		}
		if (trackedHome != null) {
			for (CampaignFleetAPI fleet : trackedHome) {
				if (fleet == null || !fleet.isAlive() || fleet.isExpired()) continue;
				if (getFleets().contains(fleet)) continue;
				fp += fleet.getFleetPoints();
			}
		}
		return baselineFP() > 0f ? Math.max(0f, Math.min(1f, fp / baselineFP())) : 0f;
	}

	public boolean carriesCargo() {
		return carriesCargo;
	}

	/**
	 * Takes one fleet out of the expedition (the board's per-fleet Recall and
	 * Intercept, 2026-09-06). The group's spawned-strength baseline drops by
	 * the fleet's own, so the rest is not judged beaten for its absence
	 * (vanilla aborts a group below groupAbortsMissionFPFraction of what it
	 * spawned); an expedition left with no fleet ends. Returns false when the
	 * fleet is not in the group.
	 */
	public boolean detach(CampaignFleetAPI fleet) {
		return detach(fleet, true);
	}

	/**
	 * {@code endIfEmpty} false: an expedition left with no fleet finishes as
	 * vanilla's does (FGRaidAction.directFleets ends its action on an empty
	 * group, and the return action does the same) rather than as a rout - a
	 * landing fleet staying behind on Defend is the expedition succeeding,
	 * not scattering. Its spawn points move to {@link #detachedBaselineFP},
	 * so the refund and surviving-fraction sums still measure it.
	 */
	public boolean detach(CampaignFleetAPI fleet, boolean endIfEmpty) {
		if (fleet == null || !getFleets().contains(fleet)) return false;
		float spawnFP = fleet.getMemoryWithoutUpdate().getFloat(KEY_SPAWN_FP);
		if (spawnFP <= 0f) spawnFP = fleet.getFleetPoints();
		// its share of the expedition's hold goes with it (docs/fleet-provisions.md): out of the
		// group it is billed on its own hold by ThreatUpkeep.charge, and a hive system has no base
		// to restock from (the user, 2026-10-12: two task forces left to defend a landing stood
		// down "0 supplies aboard, 0 days" - the hold priced for the stay had stayed on the group).
		// PLAYER ONLY for 0.8 (the user, 2026-10-12): an NPC fleet left over a landing has no hold
		// of its own and is billed from its home depot by ThreatUpkeep.charge's pre-hold fallback -
		// the remote supply flow banned on 2026-10-11, kept so NPC sieges keep their cover until
		// the front resolves. TO REVISIT AFTER 0.8: give NPC defend fleets a hold share and a stay
		// sized for the campaign (siegeHoldDays) - see memory npc-defend-fleets-after-0-8
		// its own upkeep clock starts now - the group's hold paid for its days in the group
		ThreatUpkeep.restartClock(fleet);
		float live = liveFP();
		if (hold > 0f && live > 0f && fleet.isAlive() && getFaction() != null && getFaction().isPlayerFaction()) {
			float share = burnHold(hold * Math.max(0f, fleet.getFleetPoints()) / live);
			if (share > 0f) {
				ThreatReturns.setHold(fleet, ThreatReturns.hold(fleet) + share);
				ThreatIncConfig.log("Expedition: " + fleet.getName() + " leaves with " + (int) share
						+ " supplies of the hold (" + (int) hold + " left on the " + ourFactionId() + " expedition)");
			}
		}
		getFleets().remove(fleet);
		if (trackedHome != null) trackedHome.remove(fleet);
		if (!endIfEmpty && getFleets().isEmpty()) {
			// the last fleet out: everything still on the baseline - the fleets
			// the siege destroyed included - moves over, so baselineFP() stays
			// what was spawned and the refund reads the real losses
			detachedBaselineFP += getTotalFPSpawned();
			setTotalFPSpawned(0f);
		} else {
			if (!endIfEmpty) detachedBaselineFP += Math.min(spawnFP, getTotalFPSpawned());
			setTotalFPSpawned(Math.max(0f, getTotalFPSpawned() - spawnFP));
		}
		cutLoose(fleet);
		if (endIfEmpty && getFleets().isEmpty() && !isEnding() && !isEnded()) abort();
		return true;
	}

	/** Spawned points of fleets that left to defend a landing: still the expedition's for the refund and surviving-fraction sums. */
	protected float detachedBaselineFP = 0f;

	/** The expedition's spawned-strength baseline, fleets that stayed to defend a landing included. */
	protected float baselineFP() {
		return getTotalFPSpawned() + detachedBaselineFP;
	}

	/**
	 * THE LANDING FLEET STAYS (2026-09-07, the user: "after a siege expedition
	 * has dropped off its marines it should hold the space above the sieged
	 * planet"): the fleet whose pass landed or reinforced the front, and every
	 * other expedition fleet in the system with nothing left to land, leave
	 * the expedition for an indefinite Defend order over the world
	 * ({@link ThreatFleetOrders#adoptLandingDefend}) - holding the orbit,
	 * bombarding only while the front cannot hold. A landing takes the
	 * marines off every fleet in the system ({@link #unloadForLanding}), so
	 * for a cargo expedition that is every fleet here; one not yet arrived
	 * still carries its marines, sweeps on, and stays in its turn when it
	 * reinforces. Knob: landingDefendEnabled.
	 */
	protected void stayOnDefend(CampaignFleetAPI passing, MarketAPI market) {
		if (market == null || getFaction() == null) return;
		if (!ThreatIncConfig.landingDefendEnabled()) return;
		// a grand fleet keeps its fleets: they stay over the hive as the expedition (siegePass's live stay) and
		// sail on with the next leg (run gf3: 12 fleets handed to Defend left the leg with 0 FP and no hop)
		if (grandFleet) return;
		if (passing == null && !anyFleetLive()) {
			// autoresolved: no fleet to put on DEFEND, so what the abstract siege
			// left stays over the landing as the front's orbit cover - out of one
			// flotilla, as the live fleets stay where they landed: a second front
			// the sweep lands or reinforces gets what the first did not keep, not
			// all of it again
			ThreatGroundFronts.GroundFront front = ThreatGroundFronts.getFront(market.getId());
			if (front == null) return;
			// a reinforcing pass whose siege ran on an earlier world reads the allotment
			float left = abstractLeft > 0f ? abstractLeft : abstractAllotment();
			left = Math.min(left, abstractFlotilla());
			if (left > front.coverFP) {
				abstractFP -= left;
				front.coverFP = left;
				ThreatIncConfig.log("Orbit cover over " + market.getName() + ": the "
						+ getFaction().getId() + " flotilla holds it with " + (int) left + " FP");
			}
			return;
		}
		MarketAPI base = sourceBase();
		if (base == null) return;
		for (CampaignFleetAPI fleet : new ArrayList<CampaignFleetAPI>(getFleets())) {
			if (fleet == null || !fleet.isAlive() || fleet.isExpired()) continue;
			if (fleet != passing) {
				if (market.getContainingLocation() == null
						|| fleet.getContainingLocation() != market.getContainingLocation()) {
					continue;
				}
				// only a cargo expedition's fleets are known to be empty
				if (!carriesCargo
						|| fleet.getCargo().getMarines() >= ThreatIncConfig.frontMinMarines()) {
					continue;
				}
			}
			if (!detach(fleet, false)) continue;
			if (ThreatFleetOrders.adoptLandingDefend(fleet, getFaction(), market, base) == null) {
				giveReturnAssignments(fleet); // out of the group and refused: home, not adrift
			}
			// still one of the expedition's fleets for the refund sums (detach took it out)
			if (trackedHome == null) trackedHome = new ArrayList<CampaignFleetAPI>();
			if (!trackedHome.contains(fleet)) trackedHome.add(fleet);
		}
	}

	/**
	 * A fleet with nothing left to land joins the defence of the
	 * expedition's own front - this world's if it is ours, else the nearest
	 * of the sweep's - rather than duelling batteries over a world it can
	 * never take (2026-09-07, Gamma Hero I). False when there is no such
	 * front: the pass then goes ahead and spends itself on nothing.
	 */
	protected boolean joinDefend(CampaignFleetAPI fleet, MarketAPI market) {
		if (fleet == null || getFaction() == null) return false;
		if (!ThreatIncConfig.landingDefendEnabled()) return false;
		MarketAPI world = ownFrontWorld(market, fleet);
		if (world == null) return false;
		stayOnDefend(fleet, world);
		return !getFleets().contains(fleet);
	}

	/** This world if the expedition's own front stands on it, else the sweep's own-front world nearest the fleet, else null. */
	protected MarketAPI ownFrontWorld(MarketAPI market, CampaignFleetAPI fleet) {
		String ourId = getFaction() != null ? getFaction().getId() : null;
		if (ourId == null) return null;
		if (market != null && ownFrontOn(market, ourId)) return market;
		if (getParams() == null || getParams().raidParams == null) return null;
		MarketAPI best = null;
		float bestDist = Float.MAX_VALUE;
		for (MarketAPI target : getParams().raidParams.allowedTargets) {
			if (target == null || !target.isInEconomy() || target.getPrimaryEntity() == null) continue;
			if (!ownFrontOn(target, ourId)) continue;
			float dist = fleet != null && fleet.getContainingLocation() == target.getContainingLocation()
					? Misc.getDistance(fleet, target.getPrimaryEntity()) : Float.MAX_VALUE / 2f;
			if (dist < bestDist) {
				bestDist = dist;
				best = target;
			}
		}
		return best;
	}

	protected static boolean ownFrontOn(MarketAPI market, String factionId) {
		ThreatGroundFronts.GroundFront front = ThreatGroundFronts.getFront(market.getId());
		return front != null && factionId.equals(ThreatGroundFronts.ownerOf(front));
	}

	/**
	 * A fleet leaving its group takes nothing of the group's mind with it:
	 * vanilla's WarfleetAssignmentAI (which captures objectives and raids on
	 * its own - seen 2026-09-06: every fleet detached to Intercept or
	 * recalled sat on the hive's comm relay instead), the raid's
	 * military-response pull and its assignments, the busy flag the raid
	 * action leaves, and the blinkers. From here on only its own orders move
	 * it, and no response script (a raid's, or a system's fight for its
	 * objectives) may borrow it.
	 */
	public static void cutLoose(CampaignFleetAPI fleet) {
		if (fleet == null) return;
		fleet.removeScriptsOfClass(WarfleetAssignmentAI.class);
		com.fs.starfarer.api.campaign.rules.MemoryAPI mem = fleet.getMemoryWithoutUpdate();
		mem.unset(MemFlags.MEMORY_KEY_FLEET_DO_NOT_GET_SIDETRACKED);
		mem.unset(MemFlags.FLEET_MILITARY_RESPONSE);
		Misc.setFlagWithReason(mem, MemFlags.FLEET_BUSY, fleet.getId(), false, 0f);
		mem.unset(MemFlags.FLEET_BUSY);
		mem.set(MemFlags.FLEET_NO_MILITARY_RESPONSE, true);
		if (fleet.getAI() != null) {
			for (FleetAssignmentDataAPI a : fleet.getAI().getAssignmentsCopy()) {
				if (MilitaryResponseScript.RESPONSE_ASSIGNMENT.equals(a.getCustom())) {
					fleet.getAI().removeAssignment(a);
				}
			}
		}
	}

	/** Set once the capacity ledger's group entries have been split among the real fleets. */
	protected boolean ledgerSplit = false;

	/**
	 * Vanilla's incremental spawn (its default) never stamps KEY_SPAWN_FP on
	 * a fleet, so its own "cut below fleetAbortsMissionFPFraction" check
	 * never fires and {@link #detach} had nothing to take off the group's
	 * baseline: three fleets detached from four left the fourth judged
	 * beaten and the expedition aborted (2026-09-06, Gamma Hero). Stamped
	 * here the tick after each fleet becomes real. Once every fleet is real
	 * the capacity ledger's group entries are split among them
	 * ({@link ThreatAidCapacity#splitGroup}), so each settles its own share.
	 */
	protected void noteSpawnFP() {
		for (CampaignFleetAPI fleet : getFleets()) {
			if (fleet == null) continue;
			if (fleet.getMemoryWithoutUpdate().getFloat(KEY_SPAWN_FP) <= 0f) {
				fleet.getMemoryWithoutUpdate().set(KEY_SPAWN_FP, (float) fleet.getFleetPoints());
			}
		}
		if (!ledgerSplit && isSpawnedFleets() && !isSpawning() && !getFleets().isEmpty()) {
			ledgerSplit = true;
			if (rebaseSpawnFP) {
				// spawned mid daily siege: the survivors' FP back to the flotilla's
				// (route damage d), so vanilla aborts at the same share of it and the
				// refund scales by what survived, as the abstract siege does
				rebaseSpawnFP = false;
				setTotalFPSpawned(getTotalFPSpawned() / Math.max(0.05f, 1f - routeDamage()));
			}
			ThreatAidCapacity.splitGroup(this);
			// calibrates the orbit gate's estimate (IncursionManager.siegeOrbitNeeded)
			journal("Launched" + (params != null && params.source != null ? " from " + params.source.getName() : "") + ": "
					+ Misc.getWithDGS((int) getTotalFPSpawned()) + " fleet points in " + getFleets().size() + " fleets"
					+ (carriesCargo ? ", " + Misc.getWithDGS((int) marinesAllotted) + " marines aboard" : "") + ".");
			ThreatIncConfig.log("Siege fleets real: " + getFleets().size() + " fleets, "
					+ (int) getTotalFPSpawned() + " FP spawned against ~"
					+ (int) ThreatAidCapacity.expeditionPoints(getParams().fleetSizes) + " estimated");
		}
	}

	/** Detaches one fleet and sends it home on the tracked leg (its cargo refunds on arrival). */
	public boolean recallFleet(CampaignFleetAPI fleet) {
		if (!detach(fleet)) return false;
		giveReturnAssignments(fleet);
		return true;
	}

	/**
	 * An expedition that never spawned resolves when it reaches its target
	 * (2026-09-29, overnight run N4), not when vanilla's payload segment ends:
	 * vanilla autoresolves an unspawned raid at the END of the segment, which
	 * is siegeOrbitDays (~120 d) long, so a strike whose siege needed 0-51 d
	 * landed 150-180 d after launch and a relief strike reached its front
	 * months after the front had fallen. The resolution is the same one -
	 * vanilla's autoresolve, whose performRaid runs the whole abstract siege
	 * and the landing (abstractSiege) - only a day after arrival, and the
	 * segment then ends so the route moves on. Knob: abstractResolveOnArrival.
	 * An NPC siege the daily siege has taken ({@link #advanceDaily}) is never
	 * resolved here: the swarm's strikes still are.
	 */
	public static void resolveOnArrival(com.fs.starfarer.api.impl.campaign.intel.group.FleetGroupIntel intel) {
		if (intel == null || !ThreatIncConfig.abstractResolveOnArrival()) return;
		if (intel instanceof ThreatPurgeFGI && ((ThreatPurgeFGI) intel).dailySiege) return;
		if (intel instanceof ThreatStrikeFGI && ((ThreatStrikeFGI) intel).dailySiege) return;
		if (intel.isSpawnedFleets() || intel.isEnding() || intel.isEnded() || intel.isAborted()) return;
		com.fs.starfarer.api.impl.campaign.fleets.RouteManager.RouteData route = intel.getRoute();
		if (route == null) return;
		com.fs.starfarer.api.impl.campaign.fleets.RouteManager.RouteSegment seg = route.getCurrent();
		if (seg == null || !(seg.custom instanceof com.fs.starfarer.api.impl.campaign.intel.group.FGRaidAction)) return;
		com.fs.starfarer.api.impl.campaign.intel.group.FGRaidAction action =
				(com.fs.starfarer.api.impl.campaign.intel.group.FGRaidAction) seg.custom;
		if (action.isActionFinished() || seg.elapsed < 1f) return;
		// a razing's window is already the days it razes for (razeRun)
		if (intel instanceof ThreatPurgeFGI && ((ThreatPurgeFGI) intel).razesAll()) return;
		action.autoresolve();
		if (action.isActionFinished()) seg.daysMax = Math.min(seg.daysMax, seg.elapsed + 0.1f);
	}

	/** The base the expedition sailed from, or null for an abstract one. */
	public MarketAPI sourceBase() {
		return params != null ? params.source : null;
	}

	/**
	 * THE COMMANDER'S BREAK-OFF (2026-09-28, after run 5): an NPC siege that
	 * has landed nothing yet weighs the armed fleets hostile to it over each
	 * hive it has still to take against its own, and outweighed by
	 * siegeBreakOffRatio turns home intact rather than fight on to vanilla's
	 * abort line. The launch weighed one world's Defense Swarms
	 * (IncursionManager.siegeOrbitFaced); the hive's garrisons converge on a
	 * besieged world (ThreatColonyManager.redistributeGarrisons), and ten
	 * sieges of run 5 were ground to a quarter with their ordnance unburned.
	 * A siege with a front down stays over it. The base posts a swarm bounty,
	 * as its launch gate does. True when it broke off.
	 */
	protected boolean breaksOff(List<MarketAPI> live) {
		float ratio = ThreatIncConfig.siegeBreakOffRatio();
		if (ratio <= 0f || playerCommissioned || live == null || live.isEmpty()) return false;
		if (isEnding() || isEnded() || isAborted() || isSucceeded()) return false;
		com.fs.starfarer.api.campaign.FactionAPI faction = getFaction();
		if (faction == null || faction.isPlayerFaction()) return false;
		float ours = liveFP() + groupsFP();
		if (ours <= 0f || holdsAFront()) return false;
		float worst = 0f;
		MarketAPI at = null;
		for (MarketAPI target : live) {
			if (!ThreatGroundFronts.isHiveTarget(target)) continue;
			float hostile = ThreatGroundFronts.hostilePointsNear(faction.getId(), target);
			if (hostile > worst) {
				worst = hostile;
				at = target;
			}
		}
		if (at == null || !threatinc.rules.BattleRules.callsOff(worst, ours, friendsNear(at), ratio)) return false;
		callOff(at, worst, ours, getTotalFPSpawned());
		return true;
	}

	/** A front of this faction down on any world the expedition sailed for: it stays over its troops. */
	protected boolean holdsAFront() {
		com.fs.starfarer.api.campaign.FactionAPI faction = getFaction();
		if (faction == null || getParams() == null || getParams().raidParams == null) return false;
		for (MarketAPI target : getParams().raidParams.allowedTargets) {
			if (target == null) continue;
			ThreatGroundFronts.GroundFront front = ThreatGroundFronts.getFront(target.getId());
			if (front != null && faction.getId().equals(ThreatGroundFronts.ownerOf(front))) return true;
		}
		return false;
	}

	/**
	 * The break-off off-screen (2026-09-29, overnight run N1): vanilla's
	 * FGRaidAction.autoresolve weighs the expedition's strength in the system
	 * against every hostile fleet there plus the target's station, and where the
	 * defence is as strong it charges up to 75% damage and skips the raid - so an
	 * unspawned razing or siege met by converging Defense Swarms came home at a
	 * quarter strength with its ordnance unburned (7 of 15 razings of run 6),
	 * and breaksOff, which reads live fleets, never saw it. Same test in
	 * vanilla's own units, before vanilla fights: outweighed by
	 * siegeBreakOffRatio over a hive it has still to take, it turns home intact.
	 * The notice quotes the swarms in the expedition's FP at vanilla's ratio.
	 */
	protected boolean breaksOffAbstract(com.fs.starfarer.api.impl.campaign.intel.group.FGRaidAction.FGRaidParams p,
			com.fs.starfarer.api.impl.campaign.intel.group.FGRaidAction action) {
		float ratio = ThreatIncConfig.siegeBreakOffRatio();
		if (ratio <= 0f || playerCommissioned || p == null || p.where == null) return false;
		if (isEnding() || isEnded() || isAborted() || isSucceeded() || isSpawnedFleets()) return false;
		com.fs.starfarer.api.campaign.FactionAPI faction = getFaction();
		if (faction == null || faction.isPlayerFaction() || holdsAFront()) return false;
		float str = com.fs.starfarer.api.impl.campaign.command.WarSimScript.getFactionStrength(faction, p.where);
		if (getRoute() != null && getRoute().isExpired() && getRoute().getExtra() != null) {
			str += getRoute().getExtra().getStrengthModifiedByDamage();
		}
		if (str <= 0f) return false;
		float enemy = com.fs.starfarer.api.impl.campaign.command.WarSimScript.getEnemyStrength(faction, p.where, false);
		float worst = 0f;
		MarketAPI at = null;
		for (MarketAPI target : p.allowedTargets) {
			if (target == null || !target.isInEconomy() || !ThreatGroundFronts.isHiveTarget(target)) continue;
			if (action.getRaidCount().getCount(target) >= p.raidsPerColony) continue;
			float def = enemy + com.fs.starfarer.api.impl.campaign.command.WarSimScript.getStationStrength(
					target.getFaction(), p.where, target.getPrimaryEntity());
			if (def > worst) {
				worst = def;
				at = target;
			}
		}
		if (at == null || worst < str * ratio) return false;
		float ours = abstractAllotment();
		ThreatIncConfig.log("Abstract break-off at " + at.getName() + ": strength " + (int) str + " vs "
				+ (int) worst + " defending (vanilla units)");
		callOff(at, ours * worst / str, ours, ours / Math.max(0.01f, 1f - routeDamage()));
		return true;
	}

	/** Turn the expedition home intact: notice, log, and the base's swarm bounty. */
	protected void callOff(MarketAPI at, float worst, float ours, float sailed) {
		com.fs.starfarer.api.campaign.FactionAPI faction = getFaction();
		setFailedButNotDefeated(true);
		abort();
		// a grand fleet outweighed here: its system waits grandFleetRetryDays before it is picked again
		if (grandFleet || navy) ThreatGrandFleets.calledOff(this, at);
		ThreatNotice.titled(grandFleet ? "Grand Fleet Turns Home" : "Siege Called Off").icon(faction).fleetOp(opActor(), at)
				.line(grandFleet ? "%s grand fleet over %s turns home." : "%s siege of %s turns home.",
						ThreatNotice.faction(faction), ThreatNotice.market(at))
				.line("Defense Swarms %s fleet points against its %s fleet points.", ThreatNotice.hl(Misc.getWithDGS((int) worst)),
						ThreatNotice.hl(Misc.getWithDGS((int) ours)))
				.send();
		ThreatIncConfig.log("Siege called off over " + at.getName() + " (" + faction.getId() + "): "
				+ (int) worst + " FP of swarms against " + (int) ours + " FP, "
				+ (int) (100f * ours / Math.max(1f, sailed)) + "% of what sailed");
		com.fs.starfarer.api.campaign.StarSystemAPI system = at.getStarSystem();
		IncursionManager.noteSwarmsMet(faction.getId(), system, worst);
		MarketAPI base = sourceBase();
		if (base != null && system != null) {
			ThreatSwarmBountyIntel.post(base, system,
					(int) (ours / Math.max(0.01f, ThreatIncConfig.npcSiegeOrbitMargin())));
		}
	}

	/**
	 * Turn a live siege home that cannot land - its beachhead would not hold the world's
	 * counter-attack ({@link #doCustomRaidAction}, siegeNoDoomedLanding) - and has nothing left to
	 * bombard with: notice and log. No swarm bounty and no swarms noted, none were met; the planner
	 * sizes the next landing on the world as it will stand (ThreatStrata.atArrival).
	 */
	protected void callOffShort(MarketAPI at, float troops, int need) {
		com.fs.starfarer.api.campaign.FactionAPI faction = getFaction();
		if (faction == null || at == null || isEnding() || isEnded() || isAborted()) return;
		// a grand fleet with nothing left to do here sails on to the next world, or home (ThreatGrandFleets.legDone)
		if (grandFleet) {
			ThreatGrandFleets.legDone(this, true);
			return;
		}
		setFailedButNotDefeated(true);
		abort();
		ThreatNotice.titled("Siege Called Off").icon(faction).fleetOp(opActor(), at)
				.line("%s siege of %s turns home.", ThreatNotice.faction(faction), ThreatNotice.market(at))
				.line("%s marines aboard against the %s a landing needs.",
						ThreatNotice.hl(Misc.getWithDGS((int) troops)), ThreatNotice.hl(Misc.getWithDGS(need)))
				.send();
		ThreatIncConfig.log("Siege called off over " + at.getName() + " (" + faction.getId() + "): " + (int) troops
				+ " marines against the " + need + " a landing needs, nothing left to bombard with");
	}

	/**
	 * Its fleets could not be supplied (ThreatUpkeep): the siege turns home,
	 * as a fleet whose ships go unsupplied cannot hold an orbit.
	 */
	public void outOfSupplies(float owed) {
		turnsHomeForSupplies("Siege Out of Supplies", "Its fleets owe %s supplies", owed,
				" supplies of upkeep owed, turns home");
	}

	/**
	 * Its hold is below what the leg home burns and no base in the system
	 * can restock it (ThreatUpkeep, docs/fleet-provisions.md): the siege turns
	 * home on what it has left.
	 */
	public void shortOfSupplies(float aboard) {
		turnsHomeForSupplies("Siege Short of Supplies", "Its fleets have %s supplies left", aboard,
				" supplies aboard, turns home");
	}

	/** The target system the expedition sails against, or null. */
	public com.fs.starfarer.api.campaign.StarSystemAPI targetSystem() {
		if (getParams() != null && getParams().raidParams != null) {
			for (MarketAPI target : getParams().raidParams.allowedTargets) {
				if (target != null && target.getStarSystem() != null) return target.getStarSystem();
			}
		}
		return null;
	}

	protected void turnsHomeForSupplies(String title, String figureLine, float figure, String logTail) {
		com.fs.starfarer.api.campaign.FactionAPI faction = getFaction();
		com.fs.starfarer.api.campaign.StarSystemAPI system = targetSystem();
		journal(title + ": the expedition turns home.");
		setFailedButNotDefeated(true);
		abort();
		ThreatNotice.titled(title).icon(faction).fleetOp(opActor())
				.line("%s siege of the %s turns home", ThreatNotice.faction(faction),
						system != null ? system.getNameWithLowercaseTypeShort() : "hive")
				.line(figureLine, ThreatNotice.hl(Misc.getWithDGS((int) figure)))
				.send();
		ThreatIncConfig.log(title + " (" + faction.getId() + ", "
				+ (system != null ? system.getName() : "?") + "): " + (int) figure + logTail);
	}

	/** What is aboard: a daily siege still abstract books its toll as route damage, not off the cargo, so the survivors' share. */
	public float getMarinesAllotted() {
		return dailySiege && !everSpawned ? marinesAllotted * Math.max(0f, 1f - routeDamage()) : marinesAllotted;
	}

	public float getArmamentsAllotted() {
		return dailySiege && !everSpawned ? armamentsAllotted * Math.max(0f, 1f - routeDamage()) : armamentsAllotted;
	}

	/** The abstract FP the board shows beside its marines: a daily siege still abstract, the survivors' share; else as it sailed. */
	public float abstractNow() {
		return dailySiege && !everSpawned ? abstractAllotment() : abstractFull();
	}

	/**
	 * Whether the expedition still takes the world: a target of a daily siege it
	 * is done with (siegeResolved) is free for other sieges and raids while it
	 * fights the rest (IncursionManager.bookedWorlds, siegeFactionsIn,
	 * siegeTargetsOf; ThreatAttackPlanner.siegeLive).
	 */
	public static boolean takes(GenericRaidFGI purge, MarketAPI world) {
		if (world == null) return false;
		if (!(purge instanceof ThreatPurgeFGI)) return true;
		ThreatPurgeFGI p = (ThreatPurgeFGI) purge;
		return !p.dailySiege || p.siegeResolved == null || !p.siegeResolved.contains(world.getId());
	}

	/** A daily siege's fleets spawned mid-siege: their spawned FP is the survivors', re-based once they are real (noteSpawnFP). False on an older save. */
	protected boolean rebaseSpawnFP;

	// ------------------------------------------------------------------
	// the task forces on station that sail with the expedition (2026-10-11)
	// ------------------------------------------------------------------
	//
	// The user: "it should also use the actual staged fleets guarding haven not some imaginary
	// number" and, after a first cut that stashed their ships at the click and let vanilla respawn
	// them, "if you need to remake the fleets at least send them back to the planet or something
	// dont just fucking delete them". A player's siege or bombing from a staging colony takes the
	// guards on station there as they are. They STAY in orbit, alive, until the expedition spawns
	// (vanilla spawns it at once while the player is within its spawn range, which is the case
	// at the board over Haven): then the same fleets are handed to it where they float, the built
	// fleets appearing beside them (no incremental spawn, which would blink every fleet off the
	// map and back). Only an expedition the player cannot see takes them off the map, and only
	// when it leaves the base (departStaged -> stashLive): their ships are kept and put back
	// together, the same hulls, officers and condition, should the player come within range of
	// it later. Until the first cut the staged guards were expired at the launch and vanilla
	// built their points again as new fleets.

	/** The task forces taken that are still on the map, in orbit over the base, waiting for the spawn or the departure. */
	protected List<CampaignFleetAPI> stagedLive = new ArrayList<CampaignFleetAPI>();
	/** The vanilla-scale size each live force stands for in params.fleetSizes (IncursionManager.stagedSize). */
	protected List<Integer> stagedLiveSizes = new ArrayList<Integer>();
	/** Each live force's ledger entries, for a guard again should the expedition end before it sails. */
	protected Map<CampaignFleetAPI, List<ThreatAidCapacity.Commitment>> stagedEntries =
			new LinkedHashMap<CampaignFleetAPI, List<ThreatAidCapacity.Commitment>>();
	/** The base the forces were taken at. */
	protected String stagedBaseId;
	/** Ships of each task force taken off the map (an expedition that left unseen), one list a fleet, in the order of {@link #stagedSizes}. */
	protected List<List<com.fs.starfarer.api.fleet.FleetMemberAPI>> stagedShips =
			new ArrayList<List<com.fs.starfarer.api.fleet.FleetMemberAPI>>();
	/** The vanilla-scale size each stashed force stands for in params.fleetSizes. */
	protected List<Integer> stagedSizes = new ArrayList<Integer>();
	/** Each stashed force's name. */
	protected List<String> stagedNames = new ArrayList<String>();

	/**
	 * Takes the task forces staged at the base into this expedition: each guard order ends and
	 * what the fleet carries settles at the base (ThreatFleetOrders.fold keeping the fleet), its
	 * ledger entries ride the group as a fold's would (charged to their senders, back on station
	 * at the base when home), and the fleet stays where it is, restocked from the base, until the
	 * spawn takes it ({@link #spawnBuiltAndStaged}) or the expedition leaves unseen
	 * ({@link #departStaged}). Returns the live fleet points taken. Only forces whose size is in
	 * params.fleetSizes count (IncursionManager.playerExpeditionSizes put them there first).
	 */
	public float takeStaged(MarketAPI base, List<ThreatFleetOrders.Order> staged, String label) {
		return takeStaged(base, staged, label, true);
	}

	/** As above; {@code restock} false leaves each fleet's own hold empty - a DEPLOYED fleet's hold went into the expedition's (IncursionManager.launchSiegeExpedition, deployed). */
	public float takeStaged(MarketAPI base, List<ThreatFleetOrders.Order> staged, String label, boolean restock) {
		float taken = 0f;
		if (base == null || staged == null) return taken;
		if (stagedLive == null) stagedLive = new ArrayList<CampaignFleetAPI>();
		if (stagedLiveSizes == null) stagedLiveSizes = new ArrayList<Integer>();
		if (stagedEntries == null) stagedEntries = new LinkedHashMap<CampaignFleetAPI, List<ThreatAidCapacity.Commitment>>();
		for (ThreatFleetOrders.Order o : staged) {
			CampaignFleetAPI fleet = o != null ? o.fleet : null;
			if (fleet == null || !fleet.isAlive() || fleet.isExpired()) continue;
			List<ThreatAidCapacity.Commitment> held = ThreatAidCapacity.heldAllBy(fleet);
			if (held.isEmpty()) continue;
			float live = ThreatAidCapacity.liveFP(fleet), charged = 0f;
			for (ThreatAidCapacity.Commitment c : held) charged += c.fp;
			for (ThreatAidCapacity.Commitment c : held) {
				// detached while it settles: release() would put it straight back on station
				c.fleet = null;
				c.group = this;
				c.hostMarketId = base.getId();
				c.foldedFP = charged > 0f ? live * c.fp / charged : live / held.size();
				c.lostTimestamp = 0L;
				c.label = label;
			}
			ThreatFleetOrders.fold(o, base, true);
			if (!fleet.isAlive()) continue;
			// its hold again, from the base: the settle emptied it, and it may wait here for days
			if (restock) {
				ThreatUpkeep.restockFleet(fleet, fleet.getFaction().getId());
			} else {
				// a deployed fleet's hold went into the expedition's: no hold of its own to burn or
				// restock while it waits here (ThreatUpkeep.charge leaves a player fleet with none alone)
				fleet.getMemoryWithoutUpdate().unset(ThreatReturns.MEM_HOLD_FULL);
			}
			stagedLive.add(fleet);
			stagedLiveSizes.add(IncursionManager.stagedSize(live));
			stagedEntries.put(fleet, new ArrayList<ThreatAidCapacity.Commitment>(held));
			stagedBaseId = base.getId();
			ThreatIncConfig.log("Expedition: " + fleet.getName() + " on station over " + base.getName() + " ("
					+ (int) live + " FP, " + fleet.getFleetData().getNumMembers() + " ships) sails with the " + label);
			taken += live;
		}
		return taken;
	}

	/**
	 * An expedition the player cannot see sails: the forces still in orbit over the base go with
	 * it off the map ({@link #stashLive}) the moment the route leaves the base - vanilla spawns
	 * nothing out of the player's sight, and a fleet left behind would be a guard that never went.
	 */
	protected void departStaged() {
		if (stagedLive == null || stagedLive.isEmpty() || isSpawnedFleets()) return;
		RouteData route = getRoute();
		RouteSegment cur = route != null ? route.getCurrent() : null;
		boolean leaving = cur != null && cur.isTravel();
		if (!leaving && route != null && params != null && route.getElapsed() > params.prepDays + 0.5f) leaving = true;
		if (leaving) stashLive();
	}

	/** The staged forces still on the map leave it from where they are, over the base: their ships are kept for the spawn. */
	protected void stashLive() {
		if (stagedLive == null) return;
		if (stagedShips == null) stagedShips = new ArrayList<List<com.fs.starfarer.api.fleet.FleetMemberAPI>>();
		if (stagedSizes == null) stagedSizes = new ArrayList<Integer>();
		if (stagedNames == null) stagedNames = new ArrayList<String>();
		for (int i = 0; i < stagedLive.size(); i++) {
			CampaignFleetAPI fleet = stagedLive.get(i);
			if (fleet == null || !fleet.isAlive()) continue;
			List<com.fs.starfarer.api.fleet.FleetMemberAPI> ships = fleet.getFleetData().getMembersListCopy();
			for (com.fs.starfarer.api.fleet.FleetMemberAPI m : ships) fleet.getFleetData().removeFleetMember(m);
			stagedShips.add(ships);
			stagedSizes.add(i < stagedLiveSizes.size() ? stagedLiveSizes.get(i) : 1);
			stagedNames.add(fleet.getName());
			ThreatIncConfig.log("Expedition: " + fleet.getName() + " (" + ships.size() + " ships) departs unseen with the "
					+ (params != null ? params.noun : "expedition"));
			fleet.despawn();
		}
		stagedLive.clear();
		stagedLiveSizes.clear();
		if (stagedEntries != null) stagedEntries.clear();
	}

	/**
	 * The expedition ends before it ever sailed with the forces still in orbit: they dock, their
	 * hulls the base's (ThreatHulls.moveHome; the user, 2026-10-12: a fleet home is home - until then
	 * they were put back on station as guards, restation). Stage them again with a Fleet order.
	 */
	protected void releaseStagedLive() {
		if (stagedLive == null || stagedLive.isEmpty()) return;
		MarketAPI base = stagedBaseId != null ? Global.getSector().getEconomy().getMarket(stagedBaseId) : null;
		for (CampaignFleetAPI fleet : new ArrayList<CampaignFleetAPI>(stagedLive)) {
			List<ThreatAidCapacity.Commitment> mine = stagedEntries != null ? stagedEntries.get(fleet) : null;
			if (fleet == null || !fleet.isAlive()) continue;
			if (mine == null) mine = new ArrayList<ThreatAidCapacity.Commitment>();
			for (ThreatAidCapacity.Commitment c : mine) {
				ThreatAidCapacity.all().remove(c);
				ThreatHulls.moveHome(c.marketId, base, c.fp);
				ThreatIncConfig.log("Capacity: " + (int) c.fp + " FP back from " + c.label + " (never sailed)");
			}
			Misc.fadeAndExpire(fleet);
		}
		stagedLive.clear();
		stagedLiveSizes.clear();
		if (stagedEntries != null) stagedEntries.clear();
	}

	/**
	 * Vanilla's spawn for the fleets the yards build (their sizes alone), then the task forces
	 * taken at the launch: the ones still in orbit handed over where they float (and then no
	 * incremental spawn, which would take every fleet off the map and bring them back one a
	 * quarter day), the ones that left unseen put back together from their stashed ships, lost
	 * to the route's damage at the same odds as a built fleet. Each is loaded with the landing
	 * as a built fleet is.
	 */
	protected void spawnBuiltAndStaged() {
		boolean anyLive = false;
		if (stagedLive != null) {
			for (CampaignFleetAPI f : stagedLive) if (f != null && f.isAlive()) anyLive = true;
		}
		if (anyLive) doIncrementalSpawn = false;
		List<Integer> removed = new ArrayList<Integer>();
		if (params != null) {
			if (stagedSizes != null) {
				for (Integer size : stagedSizes) if (params.fleetSizes.remove(size)) removed.add(size);
			}
			if (stagedLiveSizes != null) {
				for (Integer size : stagedLiveSizes) if (params.fleetSizes.remove(size)) removed.add(size);
			}
		}
		List<CampaignFleetAPI> beforeBuilt = new ArrayList<CampaignFleetAPI>(getFleets());
		float paidPoints = 0f;
		if (params != null) {
			for (Integer size : params.fleetSizes) if (size != null) paidPoints += size * ThreatGroundFronts.ABSTRACT_FP_PER_POINT;
		}
		builtQueue = null;
		try {
			super.spawnFleets();
		} finally {
			if (params != null) params.fleetSizes.addAll(removed);
		}
		pruneBuiltToPaid(beforeBuilt, paidPoints);
		if (stagedLive != null && !stagedLive.isEmpty()) {
			for (int i = 0; i < stagedLive.size(); i++) {
				CampaignFleetAPI fleet = stagedLive.get(i);
				int size = i < stagedLiveSizes.size() ? stagedLiveSizes.get(i) : 1;
				if (fleet == null || !fleet.isAlive() || fleet.isExpired()) continue;
				fleet.clearAssignments();
				fleet.getMemoryWithoutUpdate().set(MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE, true);
				fleet.getMemoryWithoutUpdate().set(MemFlags.MEMORY_KEY_WAR_FLEET, true);
				fleet.getMemoryWithoutUpdate().set(MemFlags.FLEET_NO_MILITARY_RESPONSE, true);
				configureFleet(size, fleet);
				getFleets().add(fleet);
			}
			stagedLive.clear();
			stagedLiveSizes.clear();
			if (stagedEntries != null) stagedEntries.clear();
		}
		if (stagedShips == null || stagedShips.isEmpty()) return;
		float damage = routeDamage();
		for (int i = 0; i < stagedShips.size(); i++) {
			List<com.fs.starfarer.api.fleet.FleetMemberAPI> ships = stagedShips.get(i);
			String name = i < stagedNames.size() ? stagedNames.get(i) : "Task Force";
			int size = i < stagedSizes.size() ? stagedSizes.get(i) : 1;
			if (damage > 0f && getRandom().nextFloat() < damage) {
				ThreatIncConfig.log("Expedition: " + name + " lost on the way (route damage "
						+ (int) (damage * 100f) + "%)");
				continue;
			}
			if (ships == null || ships.isEmpty() || getRoute() == null || getRoute().getCurrent() == null) continue;
			CampaignFleetAPI fleet = Global.getFactory().createEmptyFleet(params.factionId,
					com.fs.starfarer.api.impl.campaign.ids.FleetTypes.TASK_FORCE, true);
			fleet.getMemoryWithoutUpdate().set(MemFlags.MEMORY_KEY_FLEET_TYPE, com.fs.starfarer.api.impl.campaign.ids.FleetTypes.TASK_FORCE);
			if (params.source != null) fleet.getMemoryWithoutUpdate().set(MemFlags.MEMORY_KEY_SOURCE_MARKET, params.source.getId());
			fleet.setTransponderOn(true);
			com.fs.starfarer.api.fleet.FleetMemberAPI flag = null;
			for (com.fs.starfarer.api.fleet.FleetMemberAPI m : ships) {
				m.setFlagship(false);
				fleet.getFleetData().addFleetMember(m);
				if (!m.isCivilian() && (flag == null || m.getFleetPointCost() > flag.getFleetPointCost())) flag = m;
			}
			if (flag == null) flag = ships.get(0);
			fleet.getFleetData().setFlagship(flag);
			if (flag.getCaptain() != null && !flag.getCaptain().isDefault()) fleet.setCommander(flag.getCaptain());
			fleet.setName(name);
			fleet.setNoFactionInName(false);
			fleet.getMemoryWithoutUpdate().set(MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE, true);
			fleet.getMemoryWithoutUpdate().set(MemFlags.MEMORY_KEY_WAR_FLEET, true);
			fleet.getMemoryWithoutUpdate().set(MemFlags.FLEET_NO_MILITARY_RESPONSE, true);
			fleet.getFleetData().sort();
			fleet.getFleetData().setSyncNeeded();
			fleet.getFleetData().syncIfNeeded();
			fleet.forceSync();
			configureFleet(size, fleet);
			setLocationAndCoordinates(fleet, getRoute().getCurrent());
			getFleets().add(fleet);
		}
		stagedShips.clear();
		stagedSizes.clear();
		stagedNames.clear();
	}

	/**
	 * Spawn pass: reload the allotment onto the fresh fleets, then hand back
	 * to the base whatever would not fit - the reserve was drawn for it, and
	 * troops with no berth stay home rather than vanish. Fleets spawned in
	 * the middle of a daily siege take over what it left: the cargo less the
	 * route damage it booked (it never took its toll off the cargo), and no
	 * more fleet points than its flotilla had left ({@link #pruneToAllotment}).
	 */
	@Override
	protected void spawnFleets() {
		marinesLoaded = 0f;
		armamentsLoaded = 0f;
		boolean midSiege = dailySiege && !everSpawned;
		if (midSiege && carriesCargo) {
			float keep = Math.max(0f, 1f - routeDamage());
			if (keep < 1f) {
				marinesAllotted *= keep;
				armamentsAllotted *= keep;
			}
		}
		List<CampaignFleetAPI> before = new ArrayList<CampaignFleetAPI>(getFleets());
		spawnBuiltAndStaged();
		everSpawned = true;
		// vanilla fills the group's list; it moves them to its incremental
		// spawn only once this returns
		List<CampaignFleetAPI> spawned = new ArrayList<CampaignFleetAPI>(getFleets());
		spawned.removeAll(before);
		// no Go Dark (ThreatFleetOrders.noStealth: 21 of 22 fleets crept at burn 1 for six weeks between Dyrim and
		// Big Ping, run 2026-12-13), and the belt guard every other fleet the mod builds carries
		for (CampaignFleetAPI f : spawned) {
			ThreatFleetComposer.beltGuard(f);
			ThreatFleetOrders.noStealth(f);
		}
		if (midSiege) {
			pruneToAllotment(spawned);
			// vanilla stamps the spawned FP from these survivors: the abort line and
			// the refund's baseline are fractions of the flotilla as it sailed
			rebaseSpawnFP = true;
		}
		settleLedger(spawned);
		if (!carriesCargo) return;
		MarketAPI base = params != null ? params.source : null;
		float marinesLeft = marinesAllotted - marinesLoaded;
		float armamentsLeft = armamentsAllotted - armamentsLoaded;
		// a damaged expedition spawns fewer fleets (the missing ones were
		// destroyed): their troops are gone, not home - unless the cargo already
		// paid its share of the damage (midSiege), when what has no berth goes home
		if (base != null && (routeDamage() <= 0f || midSiege) && (marinesLeft > 0f || armamentsLeft > 0f)) {
			ThreatReserves.deposit(base.getId(), Commodities.MARINES, marinesLeft);
			ThreatReserves.deposit(base.getId(), Commodities.HAND_WEAPONS, armamentsLeft);
			ThreatIncConfig.log("Expedition cargo: " + (int) marinesLeft + " marines, "
					+ (int) armamentsLeft + " armaments did not fit - returned to "
					+ base.getName());
		}
		marinesAllotted = marinesLoaded;
		armamentsAllotted = armamentsLoaded;
	}

	// ------------------------------------------------------------------
	// the hull ledger (2026-09-29: closed economy)
	// ------------------------------------------------------------------
	//
	// An NPC siege draws its supplies at expeditionSuppliesPerPoint a point,
	// and prices a point at FP_PER_RESPONSE_DIFFICULTY fleet points; vanilla
	// builds each fleet from the faction's own fleet sizes, with its jitter.
	// When the fleets spawn, what they came out at is settled against what
	// the expedition still held (its route damage off): the same reserve pays
	// the difference, or takes back the excess, and what it cannot pay for is
	// pruned - warships first, then whole fleets - and never sails. The
	// supplies then ride the fleets (ThreatReturns.provision): each settles
	// its own share at the hull-share rule when it is home (ThreatReturns.settle),
	// once, and the group's refund (refundOnReturn) no longer holds them. An
	// expedition that never spawns stays on the estimate. The player's
	// expeditions (their capacity ledger) and sieges from before the ledger
	// (ledgerHome null) are left as they were.

	/** Market id whose reserve paid the flotilla's hulls; null for an expedition the ledger does not settle. */
	protected String ledgerHome;
	/** Fleet points the supplies drawn paid for, at the estimate. */
	protected float ledgerPaid;
	/** Fleet points the spawn pass fielded, after any pruning. */
	protected float ledgerBuilt;
	/** The spawn-time settle has run. */
	protected boolean ledgerSpawned;

	/** Books the flotilla on the base's reserve: paid is the fleet points the supplies drawn came to. */
	public void setLedger(String homeMarketId, float paid) {
		ledgerHome = homeMarketId;
		ledgerPaid = Math.max(0f, paid);
	}

	/**
	 * Settles the fleets just built against what the expedition still held,
	 * prunes what the reserve cannot pay for, and stamps each fleet with the
	 * supplies behind it. Once.
	 */
	protected void settleLedger(List<CampaignFleetAPI> spawned) {
		if (ledgerHome == null || ledgerSpawned || ledgerPaid <= 0f || suppliesDrawn <= 0f) return;
		ledgerSpawned = true;
		// supplies a fleet point was paid at
		float rate = suppliesDrawn / ledgerPaid;
		float held = suppliesDrawn * (1f - routeDamage());
		float built = pointsOf(spawned);
		// the base while its faction holds it, else the nearest of the pool
		MarketAPI base = sourceBase();
		MarketAPI bank = base != null && getFaction() != null && getFaction().getId().equals(base.getFactionId())
				? base : null;
		List<MarketAPI> pool = new ArrayList<MarketAPI>();
		if (ThreatIncConfig.siegePoolProvisions() && base != null && getFaction() != null
				&& params.raidParams != null && params.raidParams.where != null) {
			pool = IncursionManager.siegeDonors(base, getFaction(), params.raidParams.where);
		}
		if (bank == null && !pool.isEmpty()) bank = pool.remove(0);
		float got = 0f;
		if (built * rate > held && bank != null) {
			got = IncursionManager.siegeDraw(bank, pool, Commodities.SUPPLIES, built * rate - held, "supplies");
		}
		// short of it: each pass takes one warship or one whole fleet off a
		// finite muster, so the cut ends - paid for, or nothing left
		float payable = (held + got) / rate;
		float fielded = built;
		while (fielded > payable + 0.01f) {
			if (!pruneOne(spawned, fielded - payable)) break;
			fielded = pointsOf(spawned);
		}
		// what was paid and does not sail - the excess, and what the cut took - goes back
		float back = held + got - fielded * rate;
		if (back > 0f && bank != null) ThreatReserves.deposit(bank.getId(), Commodities.SUPPLIES, back);
		for (CampaignFleetAPI fleet : spawned) {
			ThreatReturns.provision(fleet, ledgerHome, 0f, fleet.getFleetPoints() * rate);
		}
		ledgerBuilt = fielded;
		suppliesDrawn = 0f;
		ThreatIncConfig.log("Siege ledger: spawned " + (int) built + " FP against " + (int) (held / rate)
				+ " held (" + (int) ledgerPaid + " paid); reserve drew " + (int) got + ", got back "
				+ (int) Math.max(0f, back) + " supplies" + (fielded < built ? "; pruned " + (int) (built - fielded)
						+ " FP unpaid" : "") + (back > 0f && bank == null ? " - no market left, lost" : ""));
	}

	/** Fleet points of these fleets now. */
	protected static float pointsOf(List<CampaignFleetAPI> fleets) {
		float fp = 0f;
		for (CampaignFleetAPI fleet : fleets) {
			if (fleet != null) fp += fleet.getFleetPoints();
		}
		return fp;
	}

	/**
	 * The player's built fleets come out at no more than the fleet points their hulls paid for
	 * (ABSTRACT_FP_PER_POINT a size, what the capacity ledger committed and the hold was priced
	 * on), cut by {@link #pruneOne}. Vanilla builds each size from the faction's doctrine and
	 * hull list (HubMissionWithTriggers.CreateFleetAction: a fraction of
	 * getApproximateMaxFPPerFleet times the doctrine's ship-count mult) - NPC ledgers settled
	 * 1.13-1.34x the points paid (hw logs, 2026-10-08) and the player's doctrine can run past 2x,
	 * at which the hold, burned at the fleets' real points, is gone on arrival (the user,
	 * 2026-10-12: a siege "arrived at the system then turned back due to 0 supplies ... seems
	 * like it only calculated enough for the journey there"). An NPC siege settles the excess
	 * against its reserve instead ({@link #settleLedger}); the player's draw never exceeds the
	 * quote, so the excess is not fielded. The task forces staged at the base are not built
	 * fleets and are never cut.
	 */
	protected void pruneBuiltToPaid(List<CampaignFleetAPI> before, float paidPoints) {
		if (getFaction() == null || !getFaction().isPlayerFaction() || !ThreatAidCapacity.enabled()) return;
		if (paidPoints <= 0f) return;
		List<CampaignFleetAPI> built = new ArrayList<CampaignFleetAPI>(getFleets());
		built.removeAll(before);
		if (built.isEmpty()) return;
		float cap = paidPoints * Math.max(0f, 1f - routeDamage());
		float spawned = pointsOf(built);
		float fielded = spawned;
		while (fielded > cap + 0.01f) {
			if (!pruneOne(built, fielded - cap)) break;
			fielded = pointsOf(built);
		}
		ThreatIncConfig.log("Expedition spawn (" + ourFactionId() + "): " + (int) spawned + " FP built against "
				+ (int) cap + " FP paid for" + (fielded < spawned ? ", pruned " + (int) (spawned - fielded) + " FP" : ""));
	}

	/**
	 * Fleets spawned in the middle of a daily siege come out at no more than
	 * the flotilla it had left ({@link #abstractAllotment}), cut by
	 * {@link #pruneOne}: the hulls the route damage stands for died over the
	 * world. Vanilla's spawn reads the damage its own way and mostly comes out
	 * under it already. Once, before the hull ledger settles what sailed.
	 */
	protected void pruneToAllotment(List<CampaignFleetAPI> spawned) {
		float cap = abstractAllotment();
		float built = pointsOf(spawned);
		float fielded = built;
		while (fielded > cap + 0.01f) {
			if (!pruneOne(spawned, fielded - cap)) break;
			fielded = pointsOf(spawned);
		}
		ThreatIncConfig.log("Daily siege spawn (" + ourFactionId() + "): " + (int) built + " FP built against "
				+ (int) cap + " FP left" + (fielded < built ? ", pruned " + (int) (built - fielded) + " FP" : "")
				+ (abstractWorld != null ? "; " + abstractWorldDays + " d into " + abstractWorld : ""));
	}

	/**
	 * Takes one cut off the spawned fleets toward {@code over} fleet points:
	 * the warship that covers it with least to spare, else the largest that
	 * does not - never a flagship, nor a transport carrying the landing. With
	 * none left, a whole fleet by the same rule. False when nothing is left.
	 */
	protected boolean pruneOne(List<CampaignFleetAPI> spawned, float over) {
		CampaignFleetAPI from = null;
		com.fs.starfarer.api.fleet.FleetMemberAPI pick = null;
		for (CampaignFleetAPI fleet : spawned) {
			if (fleet == null) continue;
			for (com.fs.starfarer.api.fleet.FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) {
				if (m.isFlagship() || m.isCivilian()) continue;
				if (pick == null || betterCut(m.getFleetPointCost(), pick.getFleetPointCost(), over)) {
					pick = m;
					from = fleet;
				}
			}
		}
		if (pick != null) {
			com.fs.starfarer.api.campaign.CargoAPI cargo = from.getCargo();
			// its crew goes with it
			cargo.removeCrew(Math.min(cargo.getCrew(), Math.round(pick.getMinCrew())));
			from.getFleetData().removeFleetMember(pick);
			from.getFleetData().setSyncNeeded();
			from.getFleetData().syncIfNeeded();
			from.updateCounts();
			from.forceSync();
			// the landing that no longer has a berth or a hold stays home
			unloadToBase(from, Math.max(0, -cargo.getFreeCrewSpace()), Math.max(0f, -cargo.getSpaceLeft()));
			return true;
		}
		CampaignFleetAPI whole = null;
		for (CampaignFleetAPI fleet : spawned) {
			if (fleet == null) continue;
			if (whole == null || betterCut(fleet.getFleetPoints(), whole.getFleetPoints(), over)) whole = fleet;
		}
		if (whole == null) return false;
		unloadToBase(whole, whole.getCargo().getMarines(),
				whole.getCargo().getCommodityQuantity(Commodities.HAND_WEAPONS));
		spawned.remove(whole);
		getFleets().remove(whole);
		if (whole.getContainingLocation() != null) whole.despawn();
		return true;
	}

	/** Whether a cut of {@code a} points beats one of {@code b} toward {@code over}: the least that covers it, else the most. */
	protected static boolean betterCut(float a, float b, float over) {
		boolean aCovers = a >= over;
		if (aCovers != (b >= over)) return aCovers;
		return aCovers ? a < b : a > b;
	}

	/** Takes landing cargo loaded at spawn off a fleet and back into the base's reserve, which paid for it. */
	protected void unloadToBase(CampaignFleetAPI fleet, int marines, float armaments) {
		MarketAPI base = sourceBase();
		if (!carriesCargo || fleet == null || base == null) return;
		com.fs.starfarer.api.campaign.CargoAPI cargo = fleet.getCargo();
		int m = (int) Math.min(Math.min(marines, cargo.getMarines()), marinesLoaded);
		if (m > 0) {
			cargo.removeMarines(m);
			marinesLoaded -= m;
			marinesAllotted -= m;
			ThreatReserves.deposit(base.getId(), Commodities.MARINES, m);
		}
		float a = Math.min(Math.min(armaments, cargo.getCommodityQuantity(Commodities.HAND_WEAPONS)), armamentsLoaded);
		if (a > 0f) {
			cargo.removeCommodity(Commodities.HAND_WEAPONS, a);
			armamentsLoaded -= a;
			armamentsAllotted -= a;
			ThreatReserves.deposit(base.getId(), Commodities.HAND_WEAPONS, a);
		}
	}

	/**
	 * Fleets vanilla's incremental spawn built and never placed, the
	 * expedition ending first: they never sailed, so their supplies come back
	 * in full with the landing they carry. Once - the list is emptied.
	 */
	protected void settleUnplaced() {
		if (ledgerHome == null || spawning == null || spawning.isEmpty()) return;
		for (CampaignFleetAPI fleet : new ArrayList<CampaignFleetAPI>(spawning)) {
			if (fleet == null) continue;
			com.fs.starfarer.api.campaign.rules.MemoryAPI mem = fleet.getMemoryWithoutUpdate();
			com.fs.starfarer.api.campaign.CargoAPI cargo = fleet.getCargo();
			ThreatReserves.deposit(ledgerHome, Commodities.SUPPLIES, mem.getFloat(ThreatReturns.MEM_SUPPLIES));
			ThreatReserves.deposit(ledgerHome, Commodities.MARINES, cargo.getMarines());
			ThreatReserves.deposit(ledgerHome, Commodities.HAND_WEAPONS,
					cargo.getCommodityQuantity(Commodities.HAND_WEAPONS));
			cargo.clear();
			mem.unset(ThreatReturns.MEM_SUPPLIES);
			mem.unset(ThreatReturns.MEM_HOME);
		}
		ThreatIncConfig.log("Siege ledger: " + spawning.size() + " fleet(s) never placed - re-banked at " + ledgerHome);
		spawning.clear();
	}

	/** Cargo-carrying fleets sail with troop transports in the mix. */
	@Override
	protected void configureFleet(int size,
			com.fs.starfarer.api.impl.campaign.missions.FleetCreatorMission m) {
		super.configureFleet(size, m);
		if (carriesCargo && marinesAllotted > 0f) {
			m.triggerSetFleetComposition(0.1f, 0.1f,
					ThreatIncConfig.expeditionTransportMult(), 0f, 0f);
		}
	}

	/** The fleets a spawn's first {@link #createFleet} built and folded, not yet handed to vanilla's loop; null before it. Not saved. */
	protected transient List<CampaignFleetAPI> builtQueue;

	/**
	 * THE FLEET CAP (the user, 2026-10-29: "8 300FP fleets ... super annoying ... causes more
	 * lag", then one 7,000 FP fleet was "way too laggy"): the whole flotilla is built on the
	 * first size vanilla's spawn asks for - every size in params.fleetSizes as vanilla builds
	 * it (its own quality, route damage, transports and share of the landing: configureFleet)
	 * - and folded, ships and cargo ({@link #foldUnplaced}), into as few fleets of up to
	 * ThreatIncConfig.fleetMaxFP as take it; the loop's later calls hand those out one at a
	 * time, then nothing (vanilla skips a null). The sizes stay the ledger's and the board's
	 * units. Vanilla's difficulty 10 is its FleetSize.MAXIMUM, ~300 FP a fleet - the "8 300FP
	 * fleets". Staged task forces stay their own fleets.
	 */
	@Override
	protected CampaignFleetAPI createFleet(int size, float damage) {
		if (params == null || params.fleetSizes == null || params.fleetSizes.size() <= 1) {
			return super.createFleet(size, damage);
		}
		if (builtQueue == null) {
			builtQueue = new ArrayList<CampaignFleetAPI>();
			int built = 0;
			for (Integer s : new ArrayList<Integer>(params.fleetSizes)) {
				if (s == null) continue;
				CampaignFleetAPI f = super.createFleet(s, damage);
				if (f == null) continue;
				built++;
				CampaignFleetAPI into = null;
				for (CampaignFleetAPI lead : builtQueue) {
					if (ThreatIncConfig.fitsFleet(lead.getFleetPoints(), f.getFleetPoints())) {
						into = lead;
						break;
					}
				}
				if (into == null) {
					builtQueue.add(f);
				} else {
					foldUnplaced(into, f);
				}
			}
			if (built > builtQueue.size()) {
				float cap = ThreatIncConfig.fleetMaxFP();
				ThreatIncConfig.log("Expedition: " + built + " fleets built as " + builtQueue.size()
						+ (cap < Float.MAX_VALUE ? " under the " + (int) cap + " FP fleet cap" : ", no fleet cap"));
			}
		}
		return builtQueue.isEmpty() ? null : builtQueue.remove(0);
	}

	/**
	 * Moves a fleet never placed in a location into the lead: its ships (the lead keeps its
	 * flagship) and its cargo - the crew that mans them, the marines and arms configureFleet
	 * loaded, the supplies and fuel vanilla gave it. The emptied fleet is dropped.
	 */
	protected static void foldUnplaced(CampaignFleetAPI lead, CampaignFleetAPI from) {
		for (com.fs.starfarer.api.fleet.FleetMemberAPI m : from.getFleetData().getMembersListCopy()) {
			from.getFleetData().removeFleetMember(m);
			m.setFlagship(false);
			lead.getFleetData().addFleetMember(m);
		}
		lead.getCargo().addAll(from.getCargo());
		from.getCargo().clear();
		lead.getFleetData().sort();
		lead.getFleetData().setSyncNeeded();
		lead.getFleetData().syncIfNeeded();
		lead.forceSync();
	}

	/** Loads the allotment aboard, as much as each fleet's berths and holds take. */
	@Override
	protected void configureFleet(int size, CampaignFleetAPI fleet) {
		super.configureFleet(size, fleet);
		if (!carriesCargo || fleet == null) return;
		com.fs.starfarer.api.campaign.CargoAPI cargo = fleet.getCargo();
		int marines = (int) Math.min(marinesAllotted - marinesLoaded, cargo.getFreeCrewSpace());
		if (marines > 0) {
			cargo.addMarines(marines);
			marinesLoaded += marines;
		}
		int armaments = (int) Math.min(armamentsAllotted - armamentsLoaded, cargo.getSpaceLeft());
		if (armaments > 0) {
			cargo.addCommodity(Commodities.HAND_WEAPONS, armaments);
			armamentsLoaded += armaments;
		}
	}

	/** Whether any expedition fleet is currently a real, living fleet (not in route mode). */
	protected boolean anyFleetLive() {
		for (CampaignFleetAPI fleet : getFleets()) {
			if (fleet != null && fleet.isAlive() && !fleet.isExpired()) return true;
		}
		return false;
	}

	/**
	 * While the fleets are real, the allotment IS what is aboard: a transport
	 * lost in space took its marines with it. Never adjusted upward.
	 */
	@Override
	protected void advanceImpl(float amount) {
		super.advanceImpl(amount);
		departStaged();
		// first: a siege it takes is never then resolved on arrival as well
		advanceDaily();
		resolveOnArrival(this);
		noteSpawnFP();
		ensureLog();
		if (!carriesCargo || !anyFleetLive()) return;
		float marines = 0f;
		float armaments = 0f;
		for (CampaignFleetAPI fleet : getFleets()) {
			if (fleet == null || !fleet.isAlive() || fleet.isExpired()) continue;
			marines += fleet.getCargo().getMarines();
			armaments += fleet.getCargo().getCommodityQuantity(Commodities.HAND_WEAPONS);
		}
		if (marines < marinesAllotted) marinesAllotted = marines;
		if (armaments < armamentsAllotted) armamentsAllotted = armaments;
	}

	/** Route-mode damage fraction (0 = untouched), for the abstract landing figure. */
	protected float routeDamage() {
		try {
			if (getRoute() != null && getRoute().getExtra() != null
					&& getRoute().getExtra().damage != null) {
				return Math.max(0f, Math.min(1f, getRoute().getExtra().damage));
			}
		} catch (Throwable t) {
			// no route yet
		}
		return 0f;
	}

	/**
	 * Takes the landing force off the fleets in this location (or off the
	 * abstract allotment in route mode). Returns [marines, armaments] landed.
	 */
	protected float[] unloadForLanding(MarketAPI market) {
		float marines = 0f;
		float armaments = 0f;
		if (anyFleetLive()) {
			for (CampaignFleetAPI fleet : getFleets()) {
				if (fleet == null || !fleet.isAlive() || fleet.isExpired()) continue;
				if (market.getContainingLocation() != null
						&& fleet.getContainingLocation() != market.getContainingLocation()) {
					continue;
				}
				com.fs.starfarer.api.campaign.CargoAPI cargo = fleet.getCargo();
				int m = cargo.getMarines();
				int a = (int) cargo.getCommodityQuantity(Commodities.HAND_WEAPONS);
				if (m > 0) cargo.removeMarines(m);
				if (a > 0) cargo.removeCommodity(Commodities.HAND_WEAPONS, a);
				marines += m;
				armaments += a;
			}
		} else {
			float keep = 1f - routeDamage();
			marines = marinesAllotted * keep;
			armaments = armamentsAllotted * keep;
			if (dailySiege) {
				// the daily siege books its toll as route damage alone: the
				// share it took died with the hulls, and none of it is left
				// aboard to land on the next world or come home
				marinesAllotted = 0f;
				armamentsAllotted = 0f;
				return new float[] {marines, armaments};
			}
		}
		marinesAllotted = Math.max(0f, marinesAllotted - marines);
		armamentsAllotted = Math.max(0f, armamentsAllotted - armaments);
		return new float[] {marines, armaments};
	}

	@Override
	protected Object readResolve() {
		super.readResolve();
		if (siegeActions == null) siegeActions = new ArrayList<SiegeActionRecord>();
		if (trackedHome == null) trackedHome = new ArrayList<CampaignFleetAPI>();
		if (siegeAnnounced == null) siegeAnnounced = new java.util.HashSet<String>();
		if (siegeResolved == null) siegeResolved = new java.util.HashSet<String>();
		if (razeIds == null) razeIds = new java.util.LinkedHashSet<String>();
		// saves from before everSpawned existed: vanilla's own spawn bookkeeping
		// says whether the fleets were ever real (else a spawned expedition would
		// refund its allotment AND settle the same marines from cargo)
		if (!everSpawned && (spawnedFleets || totalFPSpawned > 0f)) everSpawned = true;
		// the daily siege's fields load as false, 0 and null from an older save:
		// an expedition in flight is taken from the day it is at (advanceDaily),
		// never made to catch up the days already past
		return this;
	}

	/**
	 * The player faction defines no personNamePrefix, so the vanilla name
	 * ("Your Your purge expedition...") and description come out mangled -
	 * both get bespoke player-facing text.
	 */
	@Override
	public String getBaseName() {
		if (playerCommissioned) return ThreatSuppression.title(mission());
		return super.getBaseName();
	}

	/**
	 * Vanilla's Assessment weighs fleets against fleets ("the defending fleets are outmatched") and knows nothing
	 * of what a hive buds once the expedition is in its system: not shown (the user, 2026-12-13).
	 */
	@Override
	protected void addAssessmentSection(com.fs.starfarer.api.ui.TooltipMakerAPI info, float width, float height, float opad) {
	}

	/** The expedition's kind (ThreatSuppression): set at the launch from what it carries; null on an older save's. */
	protected String mission;

	/** Siege, raid or bombing: as launched, else by what it carries - a commission with no marines, or one that razes every target, bombs. */
	public String mission() {
		if (mission != null) return mission;
		boolean razesAll = params != null && params.raidParams != null && !params.raidParams.allowedTargets.isEmpty();
		if (razesAll) {
			for (MarketAPI m : params.raidParams.allowedTargets) {
				if (m != null && !razes(m)) razesAll = false;
			}
		}
		return dryRaid() || razesAll ? ThreatSuppression.BOMBING : ThreatSuppression.SIEGE;
	}

	/** Names the expedition by its kind; null keeps what it would be by its cargo. */
	public void setMission(String type) {
		mission = type != null ? type : mission();
		if (params != null) params.noun = ThreatSuppression.noun(mission);
	}

	/** What stands at one of the expedition's hive worlds now, for its status line. */
	protected String worldState(MarketAPI m) {
		String id = m.getId();
		if (ThreatGroundFronts.getFront(id) != null) return siegePhase(m);
		if (id.equals(landAt)) return "landing world";
		List<CampaignFleetAPI> group = groups != null ? groups.get(id) : null;
		int fleets = group != null ? group.size() : 0;
		boolean tried = raidTried != null && raidTried.contains(id);
		if (raidTargets(m).isEmpty()) {
			Industry port = ThreatColonyManager.getPort(m);
			return port != null && port.getDisruptedDays() >= 1f ? "port down " + Math.round(port.getDisruptedDays()) + " d" : "suppressed";
		}
		if (fleets > 0 && tried) return "blockaded by " + fleets + (fleets == 1 ? " fleet" : " fleets");
		if (fleets > 0) return fleets + (fleets == 1 ? " fleet sent" : " fleets sent");
		if (id.equals(blockadeWorld)) return "blockaded";
		return tried ? "too strong to raid" : "port up";
	}

	@Override
	protected void addBasicDescription(com.fs.starfarer.api.ui.TooltipMakerAPI info,
			float width, float height, float opad) {
		if (!playerCommissioned) {
			super.addBasicDescription(info, width, height, opad);
			return;
		}
		info.addImage(getFaction().getLogo(), width, 128, opad);
		com.fs.starfarer.api.campaign.StarSystemAPI system =
				params != null && params.raidParams != null ? params.raidParams.where : null;
		String where = system != null ? "the " + system.getNameWithLowercaseTypeShort()
				: "an infested system";
		String from = params != null && params.source != null
				? params.source.getName() : "your colony";
		info.addPara("A %s you commissioned from " + from + ", operating against the Threat "
				+ "colonies of " + where + ". The expedition is autonomous: it fights with "
				+ "your faction's doctrine and blueprints, on troops and provisions drawn "
				+ "from that colony's reserve.",
				opad, com.fs.starfarer.api.util.Misc.getHighlightColor(), getNoun());
	}

	/** A bombing raid's line for the hive: bombarding it, on its way, its orbit held, or not yet. */
	protected String dryPhase(MarketAPI market) {
		String id = market.getId();
		String at = null;
		boolean arrived = true;
		if (anyFleetLive() && raidAction instanceof SiegeRaidAction) {
			at = ((SiegeRaidAction) raidAction).dryWorldId;
			arrived = ((SiegeRaidAction) raidAction).dryArrived > 0L;
		} else {
			at = abstractWorld;
		}
		String ourId = ourFactionId();
		boolean held = ourId != null && ThreatGroundFronts.orbitContestedFor(ourId, market);
		if (id.equals(at)) return held ? "orbit held" : arrived ? "bombarding" : "moving to bombard";
		return held ? "orbit held" : "waiting";
	}

	/** What the expedition is doing to this colony right now. */
	protected String siegePhase(MarketAPI market) {
		ThreatGroundFronts.GroundFront front = ThreatGroundFronts.getFront(market.getId());
		if (front != null && getFaction() != null
				&& getFaction().getId().equals(ThreatGroundFronts.ownerOf(front))) {
			return "landed " + Misc.getWithDGS(Math.round(front.marines)) + " troops";
		}
		if (ThreatIncConfig.siegeFightsForOrbit() && getFaction() != null && isSpawnedFleets()
				&& ThreatGroundFronts.orbitContestedFor(getFaction().getId(), market)) {
			return "clearing the orbit";
		}
		if (razes(market)) return ThreatRazing.razes(market) ? "razing from orbit" : "saturating from orbit";
		return ThreatGroundFronts.landingPhase(market, abstractTroops(market), "besieging from orbit", ourFactionId(),
				orbitDoneHere(market));
	}

	/**
	 * Siege status: while the expedition is working the system, one line per
	 * surviving target - what is being done to it and how much of its pass
	 * budget is spent - and, for a cargo expedition, what is still aboard.
	 */
	@Override
	protected void addStatusSection(com.fs.starfarer.api.ui.TooltipMakerAPI info,
			float width, float height, float opad) {
		super.addStatusSection(info, width, height, opad);
		if (isEnding() || isEnded() || isAborted() || isSucceeded() || isFailed()) return;
		if (getCurrentAction() == null || params == null || params.raidParams == null) return;
		java.awt.Color h = Misc.getHighlightColor();
		if (getCurrentAction() == raidAction) {
			int budget = Math.max(1, params.raidParams.raidsPerColony);
			com.fs.starfarer.api.util.CountingMap<MarketAPI> passes =
					raidAction instanceof com.fs.starfarer.api.impl.campaign.intel.group.FGRaidAction
					? ((com.fs.starfarer.api.impl.campaign.intel.group.FGRaidAction) raidAction)
							.getRaidCount() : null;
			// a bombing raid spends no passes: each hive shows what is done to it and the strata it has left
			// (the user, 2026-12-11: "i can see their fuel going down but no passes")
			boolean dry = dryRaid();
			for (MarketAPI target : params.raidParams.allowedTargets) {
				if (target == null) continue;
				if (ThreatIncData.resolveColonyMarket(target.getId()) == null) continue;
				if (dry && ThreatGroundFronts.isHiveTarget(target)) {
					info.addPara(target.getName() + ": %s, %s strata left.", 3f, h, dryPhase(target),
							Misc.getWithDGS((int) ThreatStrata.of(target)));
					continue;
				}
				// a razing spends no pass until the world is gone
				if (razes(target)) {
					info.addPara(target.getName() + ": %s.", 3f, h, siegePhase(target));
					continue;
				}
				// a marine expedition against a hive: what is true of the world now (the user, 2026-12-13)
				if (carriesCargo && ThreatIncConfig.groundRaidsEnabled() && ThreatGroundFronts.isHiveTarget(target)) {
					info.addPara(target.getName() + ": %s.", 3f, h, worldState(target));
					continue;
				}
				int used = passes != null ? passes.getCount(target) : 0;
				info.addPara(target.getName() + ": %s, %s passes.", 3f, h,
						siegePhase(target), used + "/" + budget);
			}
		}
		if (carriesCargo && paysOrdnance) {
			info.addPara("Aboard: %s marines, %s heavy armaments, %s fuel.", 3f, h,
					Misc.getWithDGS((int) getMarinesAllotted()),
					Misc.getWithDGS((int) getArmamentsAllotted()),
					Misc.getWithDGS((int) (ordnance + razeFuel)));
		} else if (carriesCargo) {
			info.addPara("Aboard: %s marines, %s heavy armaments.", 3f, h,
					Misc.getWithDGS((int) getMarinesAllotted()),
					Misc.getWithDGS((int) getArmamentsAllotted()));
		}
	}
	@Override
	public boolean hasCustomRaidAction() {
		return true;
	}

	@Override
	protected GenericPayloadAction createPayloadAction() {
		return new SiegeRaidAction(params.raidParams, params.payloadDays);
	}

	/**
	 * The siege's raid action: vanilla's, plus the orbit. While Defense Swarms
	 * hold the orbit of a world still to be raided, no pass is delivered there
	 * ({@link #canRaid} for a real fleet) and every expedition fleet in the
	 * system is made aggressive and un-blinkered so it hunts the swarms down.
	 * Vanilla's raid fleets are re-flagged every tick not to get sidetracked,
	 * which is exactly why a single swarm ship used to stall a siege for its
	 * whole stay while the passes were spent on commando raids the landing
	 * gate had refused (seen 2026-09-05: pirates and the player alike, four
	 * raids at ~1,200 marines each, no landing). Once the orbit is clear the
	 * passes resume - tactical, then the landing. Bookkeeping calls (null
	 * fleet) are untouched, so the stage and its time limit run as vanilla's.
	 * Knob: {@code siegeFightsForOrbit}.
	 */
	public static class SiegeRaidAction
			extends com.fs.starfarer.api.impl.campaign.intel.group.FGRaidAction {

		public SiegeRaidAction(FGRaidParams params, float raidDays) {
			super(params, raidDays);
		}

		protected boolean orbitHeld(MarketAPI market) {
			if (market == null || intel == null || intel.getFaction() == null) return false;
			return ThreatGroundFronts.orbitContestedFor(intel.getFaction().getId(), market);
		}

		/**
		 * The orbital duel (the strike's AnnihilationAction, mirrored): a live
		 * fleet over a hive not yet ready to be landed on delivers a slice of
		 * the siege instead of a pass, spending none; an abstract expedition
		 * runs its whole siege in one go first. A world the expedition razes
		 * takes its saturation passes ({@link ThreatPurgeFGI#razePass}) and
		 * spends none until it is done with: then all of them at once, so the
		 * stage moves on as it does once a world's passes are spent - a world
		 * decivilized mid-stage otherwise holds the fleets over its ruin for
		 * the stage's full siegeOrbitDays, since vanilla only ever counts it
		 * finished by its passes.
		 */
		@Override
		public void performRaid(CampaignFleetAPI fleet, MarketAPI market) {
			if (market == null || !market.isInEconomy()) return;
			if (intel instanceof ThreatPurgeFGI && ThreatGroundFronts.isHiveTarget(market)) {
				ThreatPurgeFGI purge = (ThreatPurgeFGI) intel;
				if (purge.razes(market)) {
					if (purge.razePass(fleet, market)) passesSpent(market);
					return;
				}
				if (fleet != null) {
					if (purge.siegePass(fleet, market)) return;
				} else if (!purge.carriesCargo() || purge.bombardsDry(market)
						|| purge.abstractTroops(market) >= ThreatIncConfig.frontMinMarines()) {
					// nothing to land means no siege either (siegePass's rule)
					purge.abstractSiege(market);
					// vanilla counts the pass before it asks us what to do with
					// it: a world not yet ready to land on after the abstract siege
					// waits here, spending nothing
					if (purge.waitsInOrbit(market)) return;
				}
				// too few marines to hold a landing: a ground raid in its place, and on to the next world
				if (purge.groundRaidInstead(this, fleet, market)) {
					if (!purge.holdsPass) passesSpent(market);
					return;
				}
			}
			super.performRaid(fleet, market);
		}

		/**
		 * Off-screen, the commander's break-off comes before vanilla's fight
		 * ({@link ThreatPurgeFGI#breaksOffAbstract}): an outweighed expedition
		 * turns home rather than take vanilla's 75% for nothing. A fight that
		 * goes ahead costs the defenders too ({@link ThreatAbstractBattle}):
		 * both strengths read before vanilla's half of it. A siege the daily
		 * siege has taken is never resolved here, by any of vanilla's entries
		 * ({@link ThreatPurgeFGI#dailyAutoresolve}): it has fought and paid
		 * day by day already.
		 */
		@Override
		public void autoresolve() {
			if (intel instanceof ThreatPurgeFGI && ((ThreatPurgeFGI) intel).dailySiege) {
				((ThreatPurgeFGI) intel).dailyAutoresolve(this);
				return;
			}
			if (!isActionFinished() && intel instanceof ThreatPurgeFGI
					&& ((ThreatPurgeFGI) intel).breaksOffAbstract(getParams(), this)) {
				return;
			}
			ThreatPurgeFGI purge = !isActionFinished() && intel instanceof ThreatPurgeFGI && getParams() != null
					&& getParams().where != null && ThreatAbstractBattle.enabled() ? (ThreatPurgeFGI) intel : null;
			float str = 0f, def = 0f, before = 0f;
			java.util.Set<String> defenders = null;
			if (purge != null) {
				str = ThreatAbstractBattle.attackerStrength(purge.getFaction(), getParams().where, purge.getRoute());
				def = ThreatAbstractBattle.defenderStrength(purge.getFaction(), getParams().where);
				defenders = ThreatAbstractBattle.defenders(purge.getFaction(), getParams().where);
				before = purge.fightingFP();
			}
			super.autoresolve();
			if (purge != null) {
				ThreatAbstractBattle.fought(purge.getFaction(), getParams().where, str, def,
						before - purge.fightingFP(), "siege", defenders);
				purge.journal("Battle in the " + getParams().where.getNameWithLowercaseType() + ": "
						+ Misc.getWithDGS((int) Math.max(0f, before - purge.fightingFP())) + " fleet points lost.");
			}
		}

		/**
		 * A world the stage was done with is opened again (ThreatPurgeFGI.reopen, the landing once the system is
		 * suppressed): its passes back, and vanilla's stage told - off its finished list, among its markets, its
		 * response script issued anew. Without that the fleets sat over the world with no assignment and no
		 * pass (run 2026-12-13, Rathon, the player within spawn range so vanilla's raid AI gave the passes).
		 */
		protected void reopenWorld(MarketAPI world) {
			getRaidCount().remove(world);
			SectorEntityToken entity = world.getPrimaryEntity();
			if (entity == null || stages == null || stages.isEmpty()) return;
			com.fs.starfarer.api.impl.campaign.intel.group.FGRaidAction.RaidSubstage stage = stages.get(0);
			if (stage.finishedRaiding != null) stage.finishedRaiding.remove(entity);
			if (!stage.markets.contains(entity)) stage.markets.add(entity);
			List<SectorEntityToken> again = new ArrayList<SectorEntityToken>();
			again.add(entity);
			orderFleetMovements(again);
		}

		/** The world opened for the landing stays open to vanilla's stage: a save made before reopenWorld told the stage, or a stage that closed it again. */
		protected void healReopened() {
			if (!(intel instanceof ThreatPurgeFGI) || isActionFinished() || stages == null || stages.isEmpty() || getParams() == null) return;
			String id = ((ThreatPurgeFGI) intel).landAt;
			if (id == null || !((ThreatPurgeFGI) intel).landOpen) return;
			MarketAPI world = Global.getSector().getEconomy().getMarket(id);
			if (world == null || world.getPrimaryEntity() == null || !ThreatGroundFronts.isHiveTarget(world)) return;
			if (ThreatGroundFronts.getFront(id) != null || getRaidCount().getCount(world) >= getParams().raidsPerColony) return;
			com.fs.starfarer.api.impl.campaign.intel.group.FGRaidAction.RaidSubstage stage = stages.get(0);
			boolean closed = (stage.finishedRaiding != null && stage.finishedRaiding.contains(world.getPrimaryEntity()))
					|| !stage.markets.contains(world.getPrimaryEntity());
			if (closed) {
				reopenWorld(world);
				ThreatIncConfig.log("Siege of " + world.getName() + ": opened again for the landing");
			}
		}

		/** Every pass the world has left, spent at once: vanilla's stage takes it as done. */
		protected void passesSpent(MarketAPI market) {
			int left = getParams().raidsPerColony - getRaidCount().getCount(market);
			if (left > 0) getRaidCount().add(market, left);
		}

		/**
		 * A world gone from the economy, or no longer the Threat's, is done with: its passes are spent so
		 * vanilla's stage ends with the last of them and the fleets move on (the user's game, 2026-10-27:
		 * the Independents' grand fleet razed Sindria, cleansed Askonia and then sat over the dead world
		 * with nothing to attack - performRaid never counts a pass against a world not in the economy,
		 * so the stage ran its full duration). Live only; the daily siege passes a dead world itself.
		 */
		protected void passDeadWorlds() {
			if (!isActionFinished() && intel instanceof ThreatPurgeFGI && getParams() != null
					&& getParams().allowedTargets != null && !((ThreatPurgeFGI) intel).dailySiege) {
				for (MarketAPI t : new ArrayList<MarketAPI>(getParams().allowedTargets)) {
					if (t == null || getRaidCount().getCount(t) >= getParams().raidsPerColony) continue;
					if (t.isInEconomy() && ThreatGroundFronts.isHiveTarget(t)) continue;
					passesSpent(t);
					ThreatIncConfig.log("Siege of " + t.getName() + ": " + (t.isInEconomy() ? "no longer a hive" : "gone")
							+ ", passed over - the stage moves on");
				}
			}
		}

		/**
		 * The worlds it razes come first ({@link #razingFirst}); fleets spawned
		 * in the middle of a daily siege take it up where it is
		 * ({@link #dailyStages}).
		 */
		@Override
		protected void computeSubstages() {
			super.computeSubstages();
			if (!(intel instanceof ThreatPurgeFGI) || stages == null || stages.isEmpty()) return;
			ThreatPurgeFGI purge = (ThreatPurgeFGI) intel;
			razingFirst(purge);
			if (purge.dailySiege) dailyStages(purge);
		}

		/**
		 * Fleets spawned in the middle of a daily siege take it up where it
		 * is: the worlds it is done with are dropped, the world it was over
		 * comes first with what is left of its siegeOrbitDays, and vanilla's
		 * late autoresolve (directFleets, the player away past
		 * originalDuration) never comes before the stages have run out - it is
		 * never wanted for a daily siege. Here in the action's own body: the
		 * fields are vanilla's protected ones.
		 */
		protected void dailyStages(ThreatPurgeFGI purge) {
			originalDuration = Math.max(originalDuration, getDurDays());
			java.util.Set<String> done = purge.siegeResolved != null ? purge.siegeResolved
					: new java.util.HashSet<String>();
			RaidSubstage at = null;
			for (java.util.Iterator<RaidSubstage> it = stages.iterator(); it.hasNext();) {
				RaidSubstage stage = it.next();
				if (stage.markets.isEmpty()) continue;
				boolean over = true;
				for (com.fs.starfarer.api.campaign.SectorEntityToken e : stage.markets) {
					MarketAPI m = e.getMarket();
					if (m == null) continue;
					if (!done.contains(m.getId())) over = false;
					if (m.getId().equals(purge.abstractWorld)) at = stage;
				}
				if (over) it.remove();
			}
			if (at != null) {
				stages.remove(at);
				stages.add(0, at);
				at.maxDuration = purge.worldDaysLeft();
			}
			ThreatIncConfig.log("Daily siege taken up by live fleets: " + stages.size() + " stage(s) left"
					+ (at != null ? ", " + purge.abstractWorld + " first for " + (int) at.maxDuration + " d" : ""));
		}

		/**
		 * The worlds it razes come first: a razing is days, a siege months, and
		 * a landing sends every fleet with nothing left aboard to hold its orbit
		 * (stayOnDefend) - a razing left for after it would have no fleets to fly
		 * it. Otherwise vanilla's order, nearest first.
		 */
		protected void razingFirst(ThreatPurgeFGI purge) {
			if (stages.size() < 2) return;
			List<RaidSubstage> razing = new ArrayList<RaidSubstage>();
			List<RaidSubstage> rest = new ArrayList<RaidSubstage>();
			for (RaidSubstage stage : stages) {
				boolean razes = !stage.markets.isEmpty();
				for (com.fs.starfarer.api.campaign.SectorEntityToken e : stage.markets) {
					if (!purge.razes(e.getMarket())) razes = false;
				}
				if (razes) razing.add(stage);
				else rest.add(stage);
			}
			if (razing.isEmpty() || rest.isEmpty()) return;
			stages.clear();
			stages.addAll(razing);
			stages.addAll(rest);
		}

		@Override
		public boolean canRaid(CampaignFleetAPI fleet, MarketAPI market) {
			if (!super.canRaid(fleet, market)) return false;
			// a bombing raid takes its own passes (driveDry): vanilla's raid AI gives it none
			if (fleet != null && dryDriven) return false;
			// a real pass asks with its fleet; the stage's bookkeeping asks with null
			if (fleet != null && ThreatIncConfig.siegeFightsForOrbit() && orbitHeld(market)) {
				return false;
			}
			return true;
		}

		/**
		 * The fight for the orbit, scoped to the orbit: a fleet within
		 * siegeHuntRange of a hive world whose Defense Swarms hold it hunts
		 * them, and every other fleet of the expedition keeps vanilla's
		 * blinkers on and stays over its target
		 * ({@link ThreatFleetOrders#siegeLeash}). Stripping the blinkers off
		 * the whole expedition, as this did, sent it after the first swarm
		 * that ran and it never came back.
		 */
		@Override
		public void directFleets(float amount) {
			passDeadWorlds();
			healReopened();
			if (intel instanceof ThreatPurgeFGI && !intel.isSpawning()) ((ThreatPurgeFGI) intel).tickSplit(this, amount);
			super.directFleets(amount);
			if (isActionFinished() || intel == null) return;
			// fleets still mustering at the source are not strays (vanilla's own guard)
			if (intel.isSpawning()) return;
			FGRaidParams p = getParams();
			if (p == null || p.where == null) return;
			List<MarketAPI> live = new ArrayList<MarketAPI>();
			List<MarketAPI> contested = new ArrayList<MarketAPI>();
			for (MarketAPI target : p.allowedTargets) {
				if (target == null || !target.isInEconomy()) continue;
				if (getRaidCount().getCount(target) >= p.raidsPerColony) continue;
				live.add(target);
				if (orbitHeld(target)) contested.add(target);
			}
			if (intel instanceof ThreatPurgeFGI && ((ThreatPurgeFGI) intel).breaksOff(live)) return;
			if (intel instanceof ThreatPurgeFGI && driveDry((ThreatPurgeFGI) intel, live)) return;
			boolean hunt = ThreatIncConfig.siegeFightsForOrbit();
			for (CampaignFleetAPI fleet : intel.getFleets()) {
				ThreatFleetOrders.siegeLeash(fleet, contested,
						ThreatFleetOrders.anchorWorld(fleet, live), hunt, "Siege");
			}
			// vanilla's raid AI starts no pass while the player is out of spawn range
			// (BaseAssignmentAI.canTakeAction), so a spawned expedition the player has left
			// sat over its worlds doing nothing until its stages ran out (offscreenPasses)
			if (!com.fs.starfarer.api.impl.campaign.fleets.RouteManager.isPlayerInSpawnRange(p.where.getCenter())) {
				offscreenPasses(live);
			}
		}

		/**
		 * A bombing raid that bombarded succeeded (the user, 2026-12-11: "theres a new intel saying they are
		 * defeated ... they clearly arent fucking defeated"): its slices and sat bombs spend no pass, so
		 * vanilla's count read 0 and the intel "Defeated". Its share: the hives it bombarded of its targets.
		 */
		@Override
		public float getSuccessFraction() {
			float vanilla = super.getSuccessFraction();
			if (!(intel instanceof ThreatPurgeFGI)) return vanilla;
			ThreatPurgeFGI purge = (ThreatPurgeFGI) intel;
			if (!purge.doctrinal() || !purge.carriesCargo || !purge.bombedAny()) return vanilla;
			int bombed = purge.lastBombed != null ? purge.lastBombed.size() : 0;
			if (purge.satBombed != null) {
				for (String id : purge.satBombed) {
					if (purge.lastBombed == null || !purge.lastBombed.containsKey(id)) bombed++;
				}
			}
			float share = (float) Math.max(1, bombed) / Math.max(1, getParams().allowedTargets.size());
			return Math.max(vanilla, Math.min(1f, share));
		}

		/** A bombing raid flies its own fleets (driveDry): vanilla's response scripts would pull them back to the stage's world. */
		@Override
		protected void orderFleetMovements(List<com.fs.starfarer.api.campaign.SectorEntityToken> targets) {
			if (dryScriptsCleared && intel instanceof ThreatPurgeFGI && ((ThreatPurgeFGI) intel).dryRaid()) return;
			super.orderFleetMovements(targets);
		}

		/** The world a bombing raid's fleets work now (driveDry), and when they reached it (0: not yet). */
		protected String dryWorldId;
		protected long dryArrived;
		/** Vanilla's raid response scripts are gone for this bombing raid: driveDry flies its fleets. */
		protected boolean dryScriptsCleared;
		/** Set each frame driveDry flies the fleets: vanilla's raid AI is then given no pass (canRaid). */
		protected transient boolean dryDriven;
		/** A bombing raid's fleet took its pass (dryPass): the next comes when this lapses. */
		public static final String DRY_PASS_KEY = "$threatinc_dryPass";
		/** The world a bombing raid's fleet last bombarded over (dryPass): a new one starts a fresh slice. */
		public static final String DRY_OVER_KEY = "$threatinc_dryOver";

		/**
		 * THE BOMBING RAID, live (the user, 2026-12-11: "the point is to soften up the system. so they should
		 * keep flying between worlds bombarding and moving on"): a commission with no marines aboard is flown
		 * here, on screen and off, instead of by vanilla's stages and raid AI. Every fleet goes to one world:
		 * the hive its fuel razes outright (fighting for that orbit), the only hive, or the softening
		 * rotation's (softenWorld - no hunting). Each fleet within 2,000 of it, out of battle, bombards about
		 * once a day while the orbit is free; the fuel spent, the raid action ends and the fleets go home.
		 * False when this is no bombing raid or it has no hive left to work: the siege as before.
		 */
		protected boolean driveDry(ThreatPurgeFGI purge, List<MarketAPI> live) {
			dryDriven = false;
			if (!purge.dryRaid()) return false;
			List<MarketAPI> hives = purge.dryHives(live);
			if (hives.isEmpty()) return false;
			dryDriven = true;
			String where = getParams().where.getName();
			if (!dryScriptsCleared) {
				removeAggroMilitaryScripts(false);
				dryScriptsCleared = true;
			}
			if (purge.ordnanceLeft() <= 0f) {
				ThreatIncConfig.log("Bombing raid on " + where + ": ordnance spent - home");
				setActionFinished(true);
				return true;
			}
			MarketAPI focus = hives.size() == 1 ? hives.get(0) : purge.razeableTarget(hives);
			// softening, the sat bombs come first: the hive with the most industry to take offline, then the next
			MarketAPI sat = focus == null ? purge.satBombTarget(hives, smallestFP()) : null;
			if (sat != null && !sat.getId().equals(dryWorldId)) {
				ThreatIncConfig.log("Bombing raid on " + where + ": sat bomb run to " + sat.getName() + " ("
						+ ThreatSatBomb.targetNames(sat) + "; " + (int) purge.ordnanceLeft() + " ordnance)");
				dryWorldId = sat.getId();
				dryArrived = 0L;
			}
			MarketAPI world = focus != null ? focus : sat != null ? sat : softenWorld(purge, hives);
			if (world == null || world.getPrimaryEntity() == null) return true;
			if (focus != null && !world.getId().equals(dryWorldId)) {
				ThreatIncConfig.log("Bombing raid on " + where + ": focuses " + world.getName() + " ("
						+ (hives.size() == 1 ? "the only hive" : (int) ThreatPurgeFGI.razeCost(world) + " fuel razes it") + ", "
						+ (int) purge.ordnanceLeft() + " ordnance)");
				dryWorldId = world.getId();
				dryArrived = 0L;
			}
			boolean held = orbitHeld(world);
			boolean hunt = focus != null && ThreatIncConfig.siegeFightsForOrbit();
			List<MarketAPI> contested = new ArrayList<MarketAPI>();
			if (hunt && held) contested.add(world);
			SectorEntityToken planet = world.getPrimaryEntity();
			boolean near = false;
			for (CampaignFleetAPI fleet : new ArrayList<CampaignFleetAPI>(intel.getFleets())) {
				if (fleet == null || !fleet.isAlive() || fleet.isExpired()) continue;
				orderOver(fleet, world, focus != null);
				ThreatFleetOrders.siegeLeash(fleet, contested, world, hunt, "Bombing raid");
				if (fleet.getContainingLocation() == planet.getContainingLocation()
						&& Misc.getDistance(fleet, planet) <= 2000f) near = true;
				// the sat bomb's fuel is not spent on slices over its hive while the run waits for a bomber
				if (sat == null) dryPass(fleet, world, held);
			}
			if (near && dryArrived == 0L) dryArrived = Global.getSector().getClock().getTimestamp();
			// the smallest fleet over the hive drops it: the same 365 days of disruption at the least fuel
			if (sat != null && !held) {
				CampaignFleetAPI bomber = null;
				for (CampaignFleetAPI fleet : intel.getFleets()) {
					if (fleet == null || !fleet.isAlive() || fleet.isExpired() || fleet.getBattle() != null) continue;
					if (fleet.getContainingLocation() != planet.getContainingLocation()
							|| Misc.getDistance(fleet, planet) > 2000f) continue;
					if (bomber == null || fleet.getFleetPoints() < bomber.getFleetPoints()) bomber = fleet;
				}
				if (bomber != null) purge.raidSatBomb(sat, bomber.getFleetPoints(), where);
			}
			return true;
		}

		/** The fleet points of the expedition's smallest live fleet: the cheapest sat bomb it can drop. */
		protected float smallestFP() {
			float min = 0f;
			for (CampaignFleetAPI fleet : intel.getFleets()) {
				if (fleet == null || !fleet.isAlive() || fleet.isExpired()) continue;
				float fp = fleet.getFleetPoints();
				if (min <= 0f || fp < min) min = fp;
			}
			return min;
		}

		/**
		 * The softening rotation's world: the one it is over until SOFTEN_DAYS_PER_WORLD have passed there or a
		 * swarm holds its orbit; then the hive with a free orbit bombarded least recently (nearest first among
		 * equals). Every orbit held: it stays where it is rather than fight for one.
		 */
		protected MarketAPI softenWorld(ThreatPurgeFGI purge, List<MarketAPI> hives) {
			MarketAPI cur = null;
			for (MarketAPI m : hives) {
				if (m.getId().equals(dryWorldId)) cur = m;
			}
			boolean dwelt = cur != null && dryArrived > 0L
					&& Global.getSector().getClock().getElapsedDaysSince(dryArrived) >= SOFTEN_DAYS_PER_WORLD;
			boolean curHeld = cur != null && orbitHeld(cur);
			if (cur != null && !dwelt && !curHeld) return cur;
			SectorEntityToken from = cur != null ? cur.getPrimaryEntity() : null;
			if (from == null && !intel.getFleets().isEmpty()) from = intel.getFleets().get(0);
			MarketAPI best = null;
			long bestAt = 0L;
			float bestDist = 0f;
			for (MarketAPI m : hives) {
				if (m == cur || orbitHeld(m)) continue;
				long at = purge.lastBombedAt(m);
				float dist = from != null && from.getContainingLocation() == m.getContainingLocation()
						? Misc.getDistance(from, m.getPrimaryEntity()) : Float.MAX_VALUE;
				if (best == null || at < bestAt || (at == bestAt && dist < bestDist)) {
					best = m;
					bestAt = at;
					bestDist = dist;
				}
			}
			if (best == null) {
				if (cur != null) return cur;
				best = hives.get(0);
			}
			if (best != cur) {
				ThreatIncConfig.log("Bombing raid on " + getParams().where.getName() + ": softening, "
						+ (cur != null ? cur.getName() + " (" + (curHeld ? "orbit held" : "done") + ") -> " : "")
						+ best.getName() + "; " + (int) purge.ordnanceLeft() + " ordnance, the cheapest razing "
						+ (int) ThreatPurgeFGI.cheapestRaze(hives));
				dryWorldId = best.getId();
				dryArrived = 0L;
			}
			return best;
		}

		/** Sends the fleet over the bombing raid's world unless it is already bound there or fighting. */
		protected void orderOver(CampaignFleetAPI fleet, MarketAPI world, boolean focus) {
			if (fleet.getBattle() != null) return;
			SectorEntityToken planet = world.getPrimaryEntity();
			com.fs.starfarer.api.campaign.ai.FleetAssignmentDataAPI curr = fleet.getCurrentAssignment();
			if (curr != null && curr.getTarget() == planet) return;
			fleet.clearAssignments();
			fleet.addAssignment(com.fs.starfarer.api.campaign.FleetAssignment.GO_TO_LOCATION, planet, 60f,
					"moving to bombard " + world.getName());
			fleet.addAssignment(focus ? com.fs.starfarer.api.campaign.FleetAssignment.ORBIT_AGGRESSIVE
					: com.fs.starfarer.api.campaign.FleetAssignment.ORBIT_PASSIVE, planet, 1000f,
					"bombarding " + world.getName());
		}

		/** One fleet's bombing pass over the world: within 2,000, out of battle, the orbit free, about once a day. */
		protected void dryPass(CampaignFleetAPI fleet, MarketAPI world, boolean held) {
			if (held || fleet.getBattle() != null) return;
			SectorEntityToken planet = world.getPrimaryEntity();
			if (fleet.getContainingLocation() != planet.getContainingLocation()) return;
			if (Misc.getDistance(fleet, planet) > 2000f) return;
			com.fs.starfarer.api.campaign.rules.MemoryAPI mem = fleet.getMemoryWithoutUpdate();
			if (mem.getBoolean(DRY_PASS_KEY)) return;
			if (!super.canRaid(fleet, world)) return;
			mem.set(DRY_PASS_KEY, true, 1f);
			// a new world's first slice is half a day, not the days flown to it (siegeSliceDays)
			if (!world.getId().equals(mem.getString(DRY_OVER_KEY))) {
				mem.set(DRY_OVER_KEY, world.getId());
				mem.set(ThreatGroundFronts.SIEGE_LAST_KEY, Global.getSector().getClock().getTimestamp());
			}
			performRaid(fleet, world);
		}

		/** A live fleet took its off-screen pass (offscreenPasses): the next comes when this lapses. */
		public static final String OFFSCREEN_PASS_KEY = "$threatinc_offscreenPass";

		/**
		 * OFF-SCREEN PASSES (the user, 2026-12-11, a commissioned purge's live fleets aborted at 28 percent
		 * with 0 passes and every ton of ordnance unburned: "when im not in the system and its resolved off
		 * screen they literally do nothing at all"). Out of spawn range each live fleet within vanilla's raid
		 * reach (2,000) of its world, out of battle, takes the pass vanilla would have given it, about once a
		 * day - canRaid and performRaid as in range, so a held orbit still stops it and a slice spends none.
		 */
		protected void offscreenPasses(List<MarketAPI> live) {
			for (CampaignFleetAPI fleet : new ArrayList<CampaignFleetAPI>(intel.getFleets())) {
				if (fleet == null || !fleet.isAlive() || fleet.isExpired() || fleet.getBattle() != null) continue;
				com.fs.starfarer.api.campaign.rules.MemoryAPI mem = fleet.getMemoryWithoutUpdate();
				if (mem.getBoolean(OFFSCREEN_PASS_KEY)) continue;
				MarketAPI world = ThreatFleetOrders.anchorWorld(fleet, live);
				if (world == null || world.getPrimaryEntity() == null) continue;
				if (fleet.getContainingLocation() != world.getContainingLocation()) continue;
				if (Misc.getDistance(fleet, world.getPrimaryEntity()) > 2000f) continue;
				if (!canRaid(fleet, world)) continue;
				mem.set(OFFSCREEN_PASS_KEY, true, 1f);
				performRaid(fleet, world);
			}
		}
	}

	@Override
	public void doCustomRaidAction(CampaignFleetAPI fleet, MarketAPI market, float raidStr) {
		if (market == null || market.getPrimaryEntity() == null || !market.isInEconomy()) return;
		if (ThreatIncData.resolveColonyMarket(market.getId()) == null) return;

		SiegeActionRecord rec = new SiegeActionRecord();
		rec.marketId = market.getId();
		rec.marketName = market.getName();
		rec.sizeBefore = market.getSize();
		rec.timestamp = Global.getSector().getClock().getTimestamp();

		// COMBINED ARMS: the landing draws on every expedition fleet in-system,
		// not just the one whose orbit triggered the pass - one operation, one
		// ground force.
		float groundStr = combinedRaidStr(market, raidStr);

		// THE ORBITAL DUEL has to have done all it can first
		// (SiegeRaidAction.performRaid delivers the slices; a live fleet only
		// gets here once orbit has done what it can or the troops could
		// hold, an abstract expedition once its whole siege has run): a pass
		// over a world not yet ready to land on waits rather than raids
		if (waitsInOrbit(market)) {
			ThreatIncConfig.log("Siege pass at " + rec.marketName
					+ " waits: bombardment still has work to do");
			return;
		}

		// THE LANDING GATE (ThreatGroundFronts.landingBlocked, the same one the
		// strike runs): saturation fallout on the ground, another faction's
		// army holding it, or - with live fleets in the system - Defense
		// Swarms holding the orbit. (Autoresolve has no orbit to contest:
		// vanilla already skipped the colony if its defenders outweighed the
		// expedition.) A blocked pass falls through to a commando raid; the
		// tactical branch above has already taken the pass if softening still
		// helps.
		String ourId = getFaction() != null ? getFaction().getId() : null;
		String landingBlocked = ourId == null ? "no faction to land for"
				: ThreatGroundFronts.landingBlocked(ourId, market, fleet != null);
		ThreatGroundFronts.GroundFront standing = ThreatGroundFronts.getFront(market.getId());

		// NO DOOMED BEACHHEAD (siegeNoDoomedLanding): readyToLand lets an NPC first
		// landing go once orbit has done all it can, beachhead or not, and 10 of
		// 11 hw4s landings came that way, overrun by the first counter-attack
		// (329 against 780). Short of the beachhead, nothing goes down - no
		// landing, no commando raid - and the marines sail home for the next one
		if (landingBlocked == null && standing == null && ourId != null
				&& !com.fs.starfarer.api.impl.campaign.ids.Factions.PLAYER.equals(ourId)
				&& ThreatIncConfig.siegeNoDoomedLanding() && !ThreatGroundFronts.beachheadSurvives(market, groundStr)) {
			int need = ThreatGroundFronts.beachheadTroops(market);
			ThreatIncConfig.logQuiet("doomed:" + rec.marketId, "Siege pass at " + rec.marketName + ": no landing - "
					+ (int) groundStr + " troops would not outlast a counter-attack of "
					+ (int) ThreatGroundFronts.counterAttackStrength(market) + " (need " + need + ")");
			// a live siege whose orbit has nothing left to give (no ordnance to raze the difference
			// off) turns home at once, saying why, instead of holding the orbit its stay with nothing
			// to land and nothing to bomb with (2026-10-26, the Hegemony over a conquered Sindria)
			if (fleet != null && !playerCommissioned && orbitDoneHere(market, groundStr)) {
				callOffShort(market, groundStr, need);
			}
			return;
		}

		// REINFORCEMENT: a front of our own already stands on this world (the
		// gate has said so - a foreign one would have blocked the landing), so
		// the expedition feeds it instead of raiding - the troops and
		// armaments aboard go to the men on the ground.
		if (standing != null && landingBlocked == null) {
			float[] landed = unloadForLanding(market);
			if ((landed[0] >= 1f || landed[1] >= 1f) && ThreatGroundFronts.landOrReinforce(
					market, ourId, Math.round(landed[0]), landed[1]) != null) {
				rec.action = "Reinforced ground front";
				rec.targets = Math.round(landed[0]) + " troops, " + (int) landed[1]
						+ " heavy armaments";
				rec.success = true;
				siegeActions.add(rec);
				ThreatIncConfig.log("Siege pass (reinforce) vs " + rec.marketName + ": "
						+ rec.targets);
				stayOnDefend(fleet, market);
				return;
			}
		}
		if (landingBlocked != null) {
			ThreatIncConfig.logQuiet("blocked:" + rec.marketId, "Siege pass at " + rec.marketName + ": no landing - "
					+ landingBlocked);
		}

		// GROUND FRONT (docs/ground-war.md): with the war-strata softened and
		// no front on this world yet, the expedition lands a persistent ground
		// force - an NPC-owned front that pushes stratum by stratum toward the
		// Fabrication Core on its own stance AI. Only ground victory kills a
		// colony, so this is how NPC navies erase hives without the player.
		// It carries a finite armaments supply; when that runs dry it withers,
		// and the next expedition lands a fresh one.
		if (ThreatIncConfig.frontsEnabled()
				&& standing == null
				&& landingBlocked == null
				&& groundStr >= ThreatGroundFronts.grindRequirement(market)) {
			float supply = ThreatGroundFronts.landingSupply(groundStr,
					ThreatIncConfig.npcFrontSupplyDays());
			int troops = Math.round(groundStr);
			if (carriesCargo) {
				// the landing force is what is actually aboard, and the
				// armaments are the ones drawn from the base - both leave the
				// fleets for the surface (docs/strategy-layer.md)
				float[] landed = unloadForLanding(market);
				troops = Math.round(landed[0]);
				supply = landed[1];
				journal("Landed on " + market.getName() + ": " + Misc.getWithDGS(troops) + " marines, "
						+ Misc.getWithDGS((int) supply) + " heavy armaments.");
				ThreatIncConfig.log("Landing from cargo at " + market.getName() + ": "
						+ troops + " marines, " + (int) supply + " armaments");
			}
			if (ThreatGroundFronts.landOrReinforce(market, ourId, troops, supply) != null) {
				rec.action = "Ground landing";
				rec.targets = troops + " troops, campaign against the "
						+ "Fabrication Core";
				rec.success = true;
				siegeActions.add(rec);
				ThreatIncConfig.log("Siege pass (landing) vs " + rec.marketName + ": "
						+ (int) groundStr + " troops");
				stayOnDefend(fleet, market);
				return;
			}
		}

		// A commando raid is a marine assault. Once the landing force is ashore
		// (or a fleet never carried enough), there is nothing to raid WITH -
		// don't mount, and don't report, a raid the expedition can't crew.
		// Before this guard, every pass after the landing fired a zero-marine
		// doIndustryRaid that was repulsed on the spot (user, 2026-09-06).
		// frontMinMarines is the mod's floor for a viable marine force
		// everywhere else - the player ground deploy, strike landings.
		if (groundStr < ThreatIncConfig.frontMinMarines()) {
			// every fleet's pass lands here with the same combined figure: once per world
			ThreatIncConfig.logQuiet("nocommando:" + rec.marketId, "Siege pass at " + rec.marketName + ": no commando raid - "
					+ (int) groundStr + " marines aboard (need "
					+ (int) ThreatIncConfig.frontMinMarines() + ")");
			return;
		}

		Industry target = pickRaidTarget(market);
		if (target == null) return;
		// A RAID THAT CAN BREAK NOTHING IS NOT RUN (2026-12-16, hw376e): nothing of a hive's own is disrupted since the
		// strata (FabricationCore.canBeDisrupted), and every raid picks the Core - 5,054 of 5,054 over four seeds read
		// "+0d" or "repulsed". Each still added alarmPerRaid to the swarm's grudge, 14 passes a visit and a visit a day
		// for a grand fleet that stays over another army's front (56 in one day over Dorus, hegemony's grudge 163: its
		// worlds weighed x33 as targets), and filled the siege's report with raids that did nothing
		if (!target.canBeDisrupted()) {
			ThreatIncConfig.logQuiet("noraid:" + rec.marketId, "Siege pass at " + rec.marketName + ": no commando raid - the "
					+ target.getCurrentName() + " cannot be disrupted");
			return;
		}
		float before = target.getDisruptedDays();
		float durMult = Global.getSettings().getFloat("punitiveExpeditionDisruptDurationMult");
		boolean ok = new MarketCMD(market.getPrimaryEntity())
				.doIndustryRaid(getFaction(), groundStr, target, durMult);
		rec.action = "Commando raid";
		rec.targets = target.getCurrentName();
		rec.success = ok;
		rec.disruptDays = ok ? (int) (target.getDisruptedDays() - before) : 0;
		if (ok && getFaction() != null) {
			ThreatAlarm.add(getFaction().getId(), ThreatIncConfig.alarmPerRaid(),
					"raid on " + market.getName());
		}
		rec.estMarinesLost = estimateMarineLosses(market, groundStr, ok);
		siegeActions.add(rec);
		ThreatIncConfig.log("Siege pass (raid) vs " + rec.marketName + ": "
				+ rec.targets + " (ground str " + (int) groundStr + ")"
				+ (ok ? " +" + rec.disruptDays + "d" : " - repulsed"));
	}

	// ---- the orbital siege (docs/ground-war.md "Sieges from orbit") ----

	/** Worlds whose siege has been recorded for the sitrep. */
	protected java.util.Set<String> siegeAnnounced = new java.util.HashSet<String>();
	/** Worlds whose siege has been run abstractly (no live fleets). */
	protected java.util.Set<String> siegeResolved = new java.util.HashSet<String>();
	/** Fleet points the last abstract siege left, what stays over its landing (stayOnDefend). */
	protected float abstractLeft;
	/**
	 * What of the unspawned expedition's flotilla is still free to stay over a
	 * landing as orbit cover, in abstract FP: its allotment less route damage,
	 * less the cover already left over its landings (stayOnDefend) - one
	 * flotilla, however many fronts the sweep lands or reinforces. Read from
	 * the allotment the first time it is asked for (abstractStarted), so an
	 * older save starts it there too.
	 */
	protected float abstractFP;
	protected boolean abstractStarted;

	/** The expedition's allotment in abstract FP less route damage: what each world's abstract siege starts from. */
	protected float abstractAllotment() {
		return abstractFull() * Math.max(0f, 1f - routeDamage());
	}

	/** The expedition's allotment in abstract FP as it sailed, before route damage: what vanilla's abort line is a fraction of. */
	protected float abstractFull() {
		float fp = 0f;
		if (getParams() != null && getParams().fleetSizes != null) {
			for (Integer size : getParams().fleetSizes) {
				if (size != null) fp += size * ThreatGroundFronts.ABSTRACT_FP_PER_POINT;
			}
		}
		return fp;
	}

	/** The part of the abstract flotilla not yet left over a landing as cover. */
	protected float abstractFlotilla() {
		if (!abstractStarted) {
			abstractStarted = true;
			abstractFP = abstractAllotment();
		}
		return abstractFP;
	}

	/**
	 * A live fleet over a hive: a slice of the orbital siege in place of a
	 * pass, spending none. False when the pass should go ahead - a front of
	 * ours already stands here to reinforce, or the world is ready to be
	 * landed on. While Defense Swarms hold the orbit nothing happens either
	 * way: the fleets hunt them ({@link SiegeRaidAction#directFleets}).
	 */
	protected boolean siegePass(CampaignFleetAPI fleet, MarketAPI market) {
		if (fleet == null || market == null) return false;
		if (!ThreatIncConfig.frontsEnabled()) return false;
		String ourId = getFaction() != null ? getFaction().getId() : null;
		if (ourId == null) return false;
		float troops = combinedRaidStr(market, MarketCMD.getRaidStr(fleet));
		ThreatGroundFronts.GroundFront front = ThreatGroundFronts.getFront(market.getId());
		// the grand fleet's live stay (the user, 2026-10-26; run gf3 landed and sailed home): its front down or
		// nothing aboard to land, every pass is a slice of bombardment, unspent, while the ordnance lasts and
		// the hive stands - its fleets never leave for Defend (stayOnDefend); dry, the pass goes ahead and the
		// stage runs out, and ThreatGrandFleets.legDone takes the fleets on
		if (bombardsDry(market) && troops < ThreatIncConfig.frontMinMarines()
				&& (front == null || ourId.equals(ThreatGroundFronts.ownerOf(front)))) {
			if (ThreatGroundFronts.orbitContestedFor(ourId, market)) {
				ThreatIncConfig.log("Siege of " + market.getName() + ": the orbit is contested");
				return true;
			}
			if (ordnanceLeft() <= 0f) return false;
			return liveSlice(fleet, market);
		}
		// only a cargo expedition knows what it has left to land; the other
		// kind fights on vanilla's raid strength, which never runs out
		if (front != null) {
			// our own front and nothing aboard to reinforce it with: the fleet
			// stays over it on Defend instead of spending the pass
			if (carriesCargo && troops <= 0f && ourId.equals(ThreatGroundFronts.ownerOf(front))) {
				return joinDefend(fleet, market);
			}
			return false;
		}
		// nothing left to land: no duel over a world the expedition can never
		// take (2026-09-07, Gamma Hero I - the batteries were paid for
		// nothing). The fleet joins the defence of the front it did land;
		// with none, the pass goes ahead and spends itself on nothing
		// a grand fleet bombards with or without marines: fuel destroys strata (the user, 2026-10-26)
		if (carriesCargo && troops < ThreatIncConfig.frontMinMarines() && !grandFleet) {
			if (joinDefend(fleet, market)) return true;
			ThreatIncConfig.log("Siege of " + market.getName() + ": nothing left to land, no siege");
			return false;
		}
		if (ThreatGroundFronts.orbitContestedFor(ourId, market)) {
			ThreatIncConfig.log("Siege of " + market.getName() + ": the orbit is contested");
			return true;
		}
		if (ThreatGroundFronts.readyToLand(market, troops, ourId, orbitDoneHere(market, troops))) return false;
		return liveSlice(fleet, market);
	}

	/**
	 * THE SAT BOMB (the user, 2026-10-27): the expedition's first stroke over a hive, once a hive, paid
	 * from its siege ordnance - and only when the ordnance left after it still razes the rest of the
	 * hive at the tac price, so the bomb is a stroke on top of the mission, never in its place. True
	 * when dropped (the day's pass).
	 */
	protected boolean satBombFirst(MarketAPI market, float fp) {
		if (market == null || fp <= 0f || !ThreatSatBomb.enabled() || !ThreatGroundFronts.strataTarget(market)) return false;
		String id = market.getId();
		if (satBombed == null) satBombed = new java.util.HashSet<String>();
		if (satBombed.contains(id)) return false;
		// the landing world is not bombed (the user, 2026-12-13): the fleets over it seal it
		if (carriesCargo && ThreatIncConfig.groundRaidsEnabled() && ourFactionId() != null) {
			MarketAPI land = chooseLanding(null, market, combinedRaidStr(market, 0f), ourFactionId());
			if (land != null && land.getId().equals(id)) return false;
		}
		float price = ThreatSatBomb.price(market, fp);
		if (price <= 0f) return false;
		// worth it only when the hive has industries to disrupt and survives the stroke: a hive the bomb
		// would raze to nothing is the tac raze at a fifth of the price (hw297: 9 of 16 NPC drops destroyed, 0 disrupted)
		if (ThreatSatBomb.targets(market).isEmpty() || ThreatSatBomb.strata(market, fp) >= ThreatStrata.of(market)) return false;
		float rest = Math.max(0f, ThreatStrata.of(market) - ThreatSatBomb.strata(market, fp))
				* ThreatGroundFronts.fuelPerStratum();
		// an expedition that has divided suppresses, it does not raze: the bomb for its price (satBombGroup's rule)
		if (splitDone) rest = 0f;
		if (paysOrdnance && ordnance < price + rest) {
			ThreatIncConfig.logQuiet("satbomb:" + id, "Sat bomb vs " + market.getName() + " held: " + (int) ordnance
					+ " ordnance against " + (int) price + " + " + (int) rest + " to raze the rest");
			return false;
		}
		satBombed.add(id);
		String ourId = getFaction() != null ? getFaction().getId() : null;
		recordRazing(id, market.getName(), market.getSize(), false);
		float[] sat = ThreatSatBomb.drop(market, fp, ourId, razeReason());
		if (paysOrdnance) ordnance = Math.max(0f, ordnance - price);
		boolean gone = sat[2] > 0f;
		if (gone) recordRazing(id, market.getName(), market.getSize(), true);
		journal("Saturation bombardment of " + market.getName() + ": " + (int) sat[1] + " industries disrupted, "
				+ Misc.getWithDGS((int) sat[0]) + " strata razed" + (gone ? ", the hive destroyed" : "") + ".");
		ThreatIncConfig.log("Sat bomb vs " + market.getName() + ": " + (int) fp + " FP paid " + (int) price
				+ " ordnance, razed " + (int) sat[0] + " strata, disrupted " + (int) sat[1] + " industries"
				+ (gone ? ", destroyed" : "") + (paysOrdnance ? "; " + (int) ordnance + " ordnance left" : ""));
		return true;
	}

	// ---- the expedition's log ----

	/**
	 * THE EXPEDITION'S LOG (the user, 2026-12-13: "As much as possible should be logged against the Intel marker
	 * for the expedition. Including battles fought, and where the fleet was lost if it were lost"): dated lines,
	 * oldest first, under the expedition's intel and its after-action sitrep (the same list, so what happens to
	 * its fleets on the way home still reaches the sitrep). Written by {@link #journal}; a fleet's battles and
	 * loss by its {@link ExpeditionLog}.
	 */
	protected List<String> journal;
	public static final int JOURNAL_MAX = 120;
	/** The running event the last line totals ({@link #journalSum}): its key, the line, the total, the date it began. */
	protected String mergeKey;
	protected String mergeLine;
	protected float mergeSum;
	protected String mergeSince;

	/** A line for the expedition's log, dated today; a repeat of the last line is not added. Copied to the game log. */
	public void journal(String text) {
		if (text == null || text.isEmpty()) return;
		if (journal == null) journal = new ArrayList<String>();
		String line = Global.getSector().getClock().getDateString() + ": " + text;
		if (!journal.isEmpty() && journal.get(journal.size() - 1).equals(line)) return;
		journal.add(line);
		// the launch stays; the oldest after it goes
		while (journal.size() > JOURNAL_MAX) journal.remove(1);
		com.fs.starfarer.api.campaign.StarSystemAPI system = targetSystem();
		ThreatIncConfig.log("Expedition log (" + ourFactionId() + ", " + (system != null ? system.getName() : "?") + "): " + line);
	}

	/**
	 * A running total for one kind of event (battles in one place against one enemy, fleets home): while
	 * the last line of the log is that event's, it is replaced and the total grows; otherwise a new total
	 * starts. The caller writes the line with the total and {@link #mergeSince}.
	 */
	protected float journalSum(String key, float add) {
		if (journal == null) journal = new ArrayList<String>();
		boolean same = key.equals(mergeKey) && !journal.isEmpty() && journal.get(journal.size() - 1).equals(mergeLine);
		if (same) {
			journal.remove(journal.size() - 1);
			mergeSum += add;
		} else {
			mergeKey = key;
			mergeSum = add;
			mergeSince = Global.getSector().getClock().getDateString();
		}
		return mergeSum;
	}

	/** Ends {@link #journalSum}: the line with its total, "since" the day the event began when that was not today. */
	protected void journalTotal(String text) {
		String today = Global.getSector().getClock().getDateString();
		journal(text + (mergeSince != null && !mergeSince.equals(today) ? " (since " + mergeSince + ")" : "") + ".");
		mergeLine = journal.get(journal.size() - 1);
	}

	/** A battle one of the expedition's fleets fought: one line a place and enemy, the fleet points it cost totalled. */
	protected void journalBattle(CampaignFleetAPI fleet, com.fs.starfarer.api.campaign.BattleAPI battle,
			CampaignFleetAPI winner, float lost) {
		String where = whereText(fleet);
		String enemy = enemyText(fleet, battle, winner);
		float total = journalSum("battle|" + where + "|" + enemy, lost);
		journalTotal("Battle " + where + enemy + ": "
				+ (total >= 1f ? Misc.getWithDGS(Math.round(total)) + " fleet points lost" : "no losses"));
	}

	/** One of the expedition's fleets destroyed: where, and by whom. */
	protected void journalLost(CampaignFleetAPI fleet, Object param) {
		String where = whereText(fleet);
		com.fs.starfarer.api.campaign.BattleAPI battle = param instanceof com.fs.starfarer.api.campaign.BattleAPI
				? (com.fs.starfarer.api.campaign.BattleAPI) param : fleet.getBattle();
		String enemy = enemyText(fleet, battle, param instanceof CampaignFleetAPI ? (CampaignFleetAPI) param : null);
		int n = Math.round(journalSum("lost|" + where + "|" + enemy, 1f));
		journalTotal((n == 1 ? "Fleet lost " : n + " fleets lost ") + where + (enemy.isEmpty() ? "" : enemy.replace(" against ", " to ")));
	}

	/** A line for the log of the expedition this fleet came with, whatever order it flies under now (ThreatOnward); false when it carries none. */
	public static boolean journalFor(CampaignFleetAPI fleet, String text) {
		if (fleet == null || fleet.getEventListeners() == null) return false;
		for (com.fs.starfarer.api.campaign.listeners.FleetEventListener l : fleet.getEventListeners()) {
			if (!(l instanceof ExpeditionLog) || ((ExpeditionLog) l).fgi == null) continue;
			((ExpeditionLog) l).fgi.journal(text);
			return true;
		}
		return false;
	}

	/** One of the expedition's fleets home and settled (ThreatReturns): the log's last word on it, and its listener off. */
	public static void fleetHome(CampaignFleetAPI fleet, String homeName, float health) {
		if (fleet == null || fleet.getEventListeners() == null) return;
		for (com.fs.starfarer.api.campaign.listeners.FleetEventListener l
				: new ArrayList<com.fs.starfarer.api.campaign.listeners.FleetEventListener>(fleet.getEventListeners())) {
			if (!(l instanceof ExpeditionLog)) continue;
			fleet.removeEventListener(l);
			ThreatPurgeFGI fgi = ((ExpeditionLog) l).fgi;
			if (fgi == null) continue;
			int n = Math.round(fgi.journalSum("home|" + homeName, 1f));
			fgi.journalTotal((n == 1 ? "Fleet home at " : n + " fleets home at ") + homeName
					+ (n == 1 ? ", strength " + Math.round(health * 100f) + "%" : ""));
		}
	}

	/** "over Rathon", "in the Harkad star system", "in hyperspace near the Harkad star system". */
	protected static String whereText(CampaignFleetAPI fleet) {
		com.fs.starfarer.api.campaign.LocationAPI loc = fleet.getContainingLocation();
		if (loc == null) return "in flight";
		if (loc.isHyperspace()) {
			com.fs.starfarer.api.campaign.StarSystemAPI near = Misc.getNearestStarSystem(fleet);
			return near != null ? "in hyperspace near the " + near.getNameWithLowercaseType() : "in hyperspace";
		}
		MarketAPI over = null;
		float best = 3000f;
		for (MarketAPI m : Misc.getMarketsInLocation(loc)) {
			if (m == null || m.getPrimaryEntity() == null) continue;
			float d = Misc.getDistance(fleet, m.getPrimaryEntity());
			if (d < best) {
				best = d;
				over = m;
			}
		}
		if (over != null) return "over " + over.getName();
		return loc instanceof com.fs.starfarer.api.campaign.StarSystemAPI
				? "in the " + ((com.fs.starfarer.api.campaign.StarSystemAPI) loc).getNameWithLowercaseType() : "in " + loc.getName();
	}

	/** " against the Threat", " against Hegemony": the other side of the fleet's battle; "" when it cannot be told. */
	protected static String enemyText(CampaignFleetAPI fleet, com.fs.starfarer.api.campaign.BattleAPI battle, CampaignFleetAPI winner) {
		com.fs.starfarer.api.campaign.FactionAPI enemy = null;
		try {
			List<CampaignFleetAPI> others = battle != null ? battle.getOtherSideFor(fleet) : null;
			if (others == null || others.isEmpty()) others = battle != null ? battle.getSnapshotBothSides() : null;
			if (others != null) {
				for (CampaignFleetAPI o : others) {
					if (o == null || o == fleet || o.getFaction() == null) continue;
					if (!o.getFaction().isHostileTo(fleet.getFaction())) continue;
					enemy = o.getFaction();
					break;
				}
			}
		} catch (RuntimeException ex) {
			enemy = null;
		}
		if (enemy == null && winner != null && winner != fleet && winner.getFaction() != null
				&& winner.getFaction().isHostileTo(fleet.getFaction())) enemy = winner.getFaction();
		if (enemy == null) return "";
		return " against " + (com.fs.starfarer.api.impl.campaign.ids.Factions.THREAT.equals(enemy.getId())
				? "the Threat" : ThreatWarState.displayName(enemy.getId()));
	}

	/** Day the fleets' listeners were last checked ({@link #ensureLog}). */
	protected transient int logCheckedDay = -1;

	/** Every live fleet of the expedition carries its {@link ExpeditionLog}, and no earlier expedition's. Once a day. */
	protected void ensureLog() {
		int day = Global.getSector().getClock().getDay();
		if (day == logCheckedDay) return;
		logCheckedDay = day;
		for (CampaignFleetAPI fleet : getFleets()) {
			if (fleet == null || !fleet.isAlive() || fleet.isExpired() || fleet.getEventListeners() == null) continue;
			boolean mine = false;
			for (com.fs.starfarer.api.campaign.listeners.FleetEventListener l
					: new ArrayList<com.fs.starfarer.api.campaign.listeners.FleetEventListener>(fleet.getEventListeners())) {
				if (!(l instanceof ExpeditionLog)) continue;
				if (((ExpeditionLog) l).fgi == this) mine = true;
				else fleet.removeEventListener(l);
			}
			if (mine) continue;
			ExpeditionLog log = new ExpeditionLog();
			log.fgi = this;
			log.fp = fleet.getFleetPoints();
			fleet.addEventListener(log);
		}
	}

	/**
	 * On each of an expedition's fleets: its battles and its loss go into the expedition's log. It stays on the
	 * fleet until the fleet is home and settled ({@link #fleetHome}) or a later expedition takes the fleet
	 * ({@link #ensureLog}), so a fleet lost on the way home is still logged.
	 */
	public static class ExpeditionLog implements com.fs.starfarer.api.campaign.listeners.FleetEventListener {
		public ThreatPurgeFGI fgi;
		/** The fleet's points when last counted: a battle's cost is the fall from this. */
		public float fp;

		public void reportBattleOccurred(CampaignFleetAPI fleet, CampaignFleetAPI primaryWinner,
				com.fs.starfarer.api.campaign.BattleAPI battle) {
			if (fgi == null || fleet == null) return;
			try {
				float now = fleet.isAlive() ? fleet.getFleetPoints() : 0f;
				float lost = Math.max(0f, fp - now);
				fp = now;
				fgi.journalBattle(fleet, battle, primaryWinner, lost);
			} catch (RuntimeException ex) {
				// a log line never breaks a battle
				ThreatIncConfig.log("Expedition log: battle line failed: " + ex);
			}
		}

		public void reportFleetDespawnedToListener(CampaignFleetAPI fleet,
				com.fs.starfarer.api.campaign.CampaignEventListener.FleetDespawnReason reason, Object param) {
			if (fgi == null || fleet == null) return;
			if (reason != com.fs.starfarer.api.campaign.CampaignEventListener.FleetDespawnReason.DESTROYED_BY_BATTLE
					&& reason != com.fs.starfarer.api.campaign.CampaignEventListener.FleetDespawnReason.NO_MEMBERS) return;
			try {
				fgi.journalLost(fleet, param);
			} catch (RuntimeException ex) {
				ThreatIncConfig.log("Expedition log: loss line failed: " + ex);
			}
		}
	}

	/** The log under the expedition's intel: a heading and a line an event, oldest first. */
	public static void addJournal(com.fs.starfarer.api.ui.TooltipMakerAPI info, List<String> journal, float opad) {
		if (journal == null || journal.isEmpty()) return;
		info.addSectionHeading("Log", com.fs.starfarer.api.ui.Alignment.MID, opad);
		float pad = opad;
		for (String line : new ArrayList<String>(journal)) {
			int colon = line.indexOf(": ");
			if (colon > 0) {
				info.addPara("%s " + line.substring(colon + 2).replace("%", "%%"), pad, Misc.getGrayColor(), line.substring(0, colon));
			} else {
				info.addPara(line.replace("%", "%%"), pad);
			}
			pad = 3f;
		}
	}

	@Override
	public void createSmallDescription(com.fs.starfarer.api.ui.TooltipMakerAPI info, float width, float height) {
		super.createSmallDescription(info, width, height);
		addJournal(info, journal, 10f);
	}

	// ---- the ground raid (docs/hive-supply-lines.md 5) ----

	/** Hives this expedition has ground-raided (market ids). */
	protected java.util.Set<String> groundRaided;
	/** Unused since 2026-12-12 (a raid is for disruption only, the user): kept so older saves load. */
	protected float lootFuel;
	protected float lootMetals;

	/**
	 * BOMB, THEN RAID, THEN SIEGE - THE WHOLE SYSTEM SUPPRESSED BEFORE ANY LANDING (the user, 2026-12-12: "sat
	 * bomb every planet, if not enough fuel then raid everything that isn't disrupted across every planet in
	 * the system ... if every planet in the system is disrupted and still the fleet has the resources they
	 * should siege"; 2026-12-13, on a force that raided one world and landed on the next: "Yes the whole system
	 * should be suppressed"). At the landing gate - orbit has done what it can, the pass would land - the
	 * marines raid what still works on this world ({@link #groundRaid}, vanilla's 25% gate) and the pass is
	 * spent: no landing while another world of the expedition is still to be bombed or raided
	 * ({@link #unsuppressed}). With the system suppressed as far as this expedition can, the marines land on
	 * this world if they can take it ({@link #canLand}); if not, the weakest world they can take is opened
	 * again for the landing ({@link #reopen}), once. True when the pass is spent here; false sends it on to
	 * the landing. Never onto a front. Grand fleets included.
	 */
	protected boolean groundRaidInstead(SiegeRaidAction action, CampaignFleetAPI fleet, MarketAPI market) {
		if (!ThreatIncConfig.groundRaidsEnabled() || !ThreatIncConfig.frontsEnabled()) return false;
		if (market == null || !carriesCargo || !ThreatGroundFronts.strataTarget(market)) return false;
		if (ThreatGroundFronts.getFront(market.getId()) != null) return false;
		String ourId = ourFactionId();
		if (ourId == null) return false;
		float troops = raidTroops(fleet, market);
		// its marines out with the task groups, the body waits (run 2026-12-13: a raid expedition whose last
		// marines had gone to a group took vanilla's pass over Thalos and ended six days after it divided,
		// the groups sent home with five ports unraided)
		if (troops < ThreatIncConfig.frontMinMarines() && splitDone && groups != null && !groups.isEmpty()) {
			holdsPass = true;
			return true;
		}
		if (troops < ThreatIncConfig.frontMinMarines()) return false;
		// THE LANDING WORLD IS CHOSEN ON ARRIVAL AND NEVER RAIDED (the user, 2026-12-13: "the target colony for the
		// final siege doesn't need raiding or bombing as the blockade effectively handles that"): the fleets over it
		// seal it (ThreatBudding.sealed), and every other world is suppressed before the marines go down
		holdsPass = false;
		MarketAPI land = chooseLanding(action, market, troops, ourId);
		boolean here = land != null && land.getId().equals(market.getId());
		if (!here && !suppressedHere(market, ourId) && !grouped(market)) {
			groundRaid(market, troops);
			troops = raidTroops(fleet, market);
		}
		MarketAPI open = unsuppressed(action, market, ourId);
		if (open != null) {
			// a world the stage was done with whose port is about to work again is opened for another raid
			if (!splitDone && doneWith(action, open)) {
				reopen(action, open);
				ThreatIncConfig.log("Siege of " + market.getName() + ": " + open.getName() + " is opened again, its port about to work");
				journal("Back to " + open.getName() + ": its port is about to work again.");
			}
			ThreatIncConfig.logQuiet("suppress:" + market.getId() + ":" + open.getId(), "Siege of " + market.getName()
					+ ": no landing yet, " + open.getName() + " is still to be suppressed");
			// split, the fleets here wait where they are while the groups work: the pass is not spent
			holdsPass = splitDone;
			return true;
		}
		if (!suppressedSaid) {
			suppressedSaid = true;
			journal("System suppressed: nothing left to raid.");
		}
		if (land == null && ThreatSuppression.RAID.equals(mission())) {
			ThreatIncConfig.logQuiet("suppressed:" + market.getId(), "Raid on " + market.getName() + ": the system is suppressed, nothing lands");
			return true;
		}
		if (land == null) {
			ThreatIncConfig.logQuiet("suppressed:" + market.getId(), "Siege of " + market.getName()
					+ ": the system is suppressed, but " + (int) troops + " marines cannot dig in anywhere (need "
					+ (int) ThreatGroundFronts.grindRequirement(market) + " here) - no landing");
			return true;
		}
		if (!here) {
			// the pass here is spent; the landing world is opened for the fleets to gather over
			if (doneWith(action, land) || !landOpen) {
				landOpen = true;
				reopen(action, land);
				ThreatIncConfig.log("Siege of " + market.getName() + ": the system is suppressed - the landing goes to " + land.getName());
			}
			return true;
		}
		ThreatIncConfig.log("Siege of " + market.getName() + ": the system is suppressed, " + (int) troops
				+ " marines land (need " + (int) ThreatGroundFronts.grindRequirement(market) + " to dig in)");
		return false;
	}

	/**
	 * The world the marines will land on: the expedition's weakest hive they can take (canLand), chosen at the
	 * first pass and again whenever the choice can no longer be taken or is gone. Null with none - then every
	 * world is raided and nothing lands. Said in the expedition's log when it changes.
	 */
	protected MarketAPI chooseLanding(SiegeRaidAction action, MarketAPI at, float troops, String ourId) {
		// a raid expedition raids ports and lands nothing (ThreatSuppression)
		if (ThreatSuppression.RAID.equals(mission())) return null;
		MarketAPI cur = landAt != null ? Global.getSector().getEconomy().getMarket(landAt) : null;
		if (cur != null && cur.isInEconomy() && ThreatGroundFronts.strataTarget(cur) && !razes(cur)
				&& ThreatGroundFronts.getFront(cur.getId()) == null && canLand(cur, troops, ourId)) return cur;
		MarketAPI best = null;
		float bestNeed = Float.MAX_VALUE;
		for (MarketAPI m : suppressWorlds(action, at)) {
			if (razes(m) || ThreatGroundFronts.getFront(m.getId()) != null) continue;
			if (!canLand(m, troops, ourId)) continue;
			float need = ThreatGroundFronts.grindRequirement(m);
			if (need < bestNeed) {
				bestNeed = need;
				best = m;
			}
		}
		String id = best != null ? best.getId() : null;
		if (id == null ? landAt != null : !id.equals(landAt)) {
			ThreatIncConfig.log("Siege of " + at.getName() + ": the landing world is " + (best != null ? best.getName()
					+ " (" + (int) bestNeed + " to dig in, " + (int) troops + " marines)" : "none - " + (int) troops + " marines can take no world")
					+ (cur != null ? ", " + cur.getName() + " before" : ""));
			if (best != null) journal((landAt == null ? "Landing world: " : "The landing goes to ") + best.getName() + ".");
			landAt = id;
			landOpen = false;
		}
		return best;
	}

	/** Whether the stage is done with the world: its passes spent (live), its daily siege resolved (off screen). */
	protected boolean doneWith(SiegeRaidAction action, MarketAPI m) {
		if (siegeResolved != null && siegeResolved.contains(m.getId())) return true;
		return action != null && action.getParams() != null
				&& action.getRaidCount().getCount(m) >= action.getParams().raidsPerColony;
	}

	/** Hives this expedition could not raid, its marines under vanilla's 25% when it tried (market ids). */
	protected java.util.Set<String> raidTried;
	/** The world opened again for the landing once the system was suppressed (market id); one an expedition. */
	protected String landAt;
	/** The log has said the system is suppressed. */
	protected boolean suppressedSaid;
	/** The landing world has been opened for the landing (reopen); SiegeRaidAction.healReopened keeps it open only then. */
	protected boolean landOpen;
	/** The world this expedition holds from orbit because its marines could not raid it (formBlockade, market id); one an expedition. */
	protected String blockadeWorld;

	/** The marines the expedition has for this world: aboard its live fleets there, else its allotment. */
	protected float raidTroops(CampaignFleetAPI fleet, MarketAPI market) {
		return fleet != null ? combinedRaidStr(market, MarketCMD.getRaidStr(fleet)) : abstractTroops(market);
	}

	/**
	 * THE PORT FIRST, AND NO MORE THAN STARVES THE CORE (the user, 2026-12-13: "we just need the hives to go into
	 * decline. if taking spaceport is enough and a given world doesnt have industries that can support the core,
	 * then no need to disrupt the industries as well"). What a ground raid still has to put down on the hive: its
	 * port while that works or is within reRaidDays of working again, then - only where the world would feed its
	 * own Core with nothing imported (starvesAlone) - the industry that makes most of the Core's metals and fuel,
	 * and the next, until it would starve. Empty: the world is suppressed. With raidPortFirst off, every
	 * industry the sat bomb would take (ThreatSatBomb.targets), the port first.
	 */
	protected static List<Industry> raidTargets(MarketAPI market) {
		List<Industry> list = new ArrayList<Industry>();
		if (market == null) return list;
		Industry port = ThreatColonyManager.getPort(market);
		float soon = Math.max(0f, ThreatIncConfig.reRaidDays());
		List<Industry> up = new ArrayList<Industry>();
		for (Industry ind : ThreatSatBomb.targets(market)) {
			if (!ind.canBeDisrupted() || ind.getDisruptedDays() > soon) continue;
			if (ind == port) list.add(0, ind);
			else up.add(ind);
		}
		if (!ThreatIncConfig.raidPortFirst()) {
			list.addAll(up);
			return list;
		}
		java.util.Set<Industry> down = new java.util.HashSet<Industry>(list);
		while (!up.isEmpty() && !starvesAlone(market, down)) {
			Industry best = null;
			int most = 0;
			for (Industry ind : up) {
				int made = made(ind, Commodities.METALS) + made(ind, Commodities.FUEL);
				if (made > most) {
					most = made;
					best = ind;
				}
			}
			if (best == null) break;
			up.remove(best);
			down.add(best);
			list.add(best);
		}
		return list;
	}

	/** Units of the commodity the industry supplies now. */
	protected static int made(Industry ind, String commodityId) {
		com.fs.starfarer.api.campaign.econ.MutableCommodityQuantity q = ind.getSupply(commodityId);
		return q != null ? Math.max(0, q.getQuantity().getModifiedInt()) : 0;
	}

	/**
	 * Whether the Core starves on what the world makes itself - nothing imported, its port down - with the
	 * {@code down} industries out as well: ThreatColonyManager.coreState's rule (two or more units short across
	 * metals and fuel, or a famine) on the working industries' own supply. A world whose Core asks nothing
	 * (a conquered world being consumed) has nothing to starve.
	 */
	protected static boolean starvesAlone(MarketAPI market, java.util.Collection<Industry> down) {
		int metalsDemand = ThreatColonyManager.coreDemand(market, Commodities.METALS);
		int fuelDemand = ThreatColonyManager.coreDemand(market, Commodities.FUEL);
		if (metalsDemand + fuelDemand <= 0) return true;
		int metals = 0, fuel = 0;
		for (Industry ind : market.getIndustries()) {
			if (ind == null || !ind.isFunctional() || (down != null && down.contains(ind))) continue;
			metals = Math.max(metals, made(ind, Commodities.METALS));
			fuel = Math.max(fuel, made(ind, Commodities.FUEL));
		}
		metals = Math.min(metals, metalsDemand);
		fuel = Math.min(fuel, fuelDemand);
		return (metalsDemand - metals) + (fuelDemand - fuel) >= 2
				|| ThreatColonyManager.famine(metalsDemand, metals) || ThreatColonyManager.famine(fuelDemand, fuel);
	}

	/**
	 * Whether this expedition has nothing more to do to the world's surface: nothing left to raid (raidTargets -
	 * its port down for longer than reRaidDays, and what would feed its Core with it), a blockade group of its
	 * own holding it (formBlockade), or its marines too few to raid it.
	 */
	protected boolean suppressedHere(MarketAPI m, String ourId) {
		if (raidTargets(m).isEmpty()) return true;
		if (m.getId().equals(blockadeWorld)) return true;
		return raidTried != null && raidTried.contains(m.getId());
	}

	/** The expedition's hive worlds: its action's targets, else every hive world where the world is. */
	protected List<MarketAPI> suppressWorlds(SiegeRaidAction action, MarketAPI at) {
		List<MarketAPI> out = new ArrayList<MarketAPI>();
		List<MarketAPI> from = action != null && action.getParams() != null && action.getParams().allowedTargets != null
				&& !action.getParams().allowedTargets.isEmpty() ? action.getParams().allowedTargets
				: at.getContainingLocation() != null ? Misc.getMarketsInLocation(at.getContainingLocation()) : null;
		if (from == null) return out;
		for (MarketAPI m : from) {
			if (m != null && m.isInEconomy() && ThreatGroundFronts.strataTarget(m)) out.add(m);
		}
		return out;
	}

	/**
	 * A world of the expedition, other than this one, that is still to be bombed or raided; null when the
	 * system is suppressed as far as this expedition can. A world it is done with - its passes spent, its
	 * daily siege resolved, razed by task, a front standing on it - holds nothing up.
	 */
	protected MarketAPI unsuppressed(SiegeRaidAction action, MarketAPI at, String ourId) {
		for (MarketAPI m : suppressWorlds(action, at)) {
			if (m == at || razes(m)) continue;
			// the landing world is sealed by the fleets over it, never raided
			if (landAt != null && landAt.equals(m.getId())) continue;
			if (ThreatGroundFronts.getFront(m.getId()) != null) continue;
			if (suppressedHere(m, ourId)) continue;
			return m;
		}
		return null;
	}

	/**
	 * Whether the marines land on the world: enough for a front, and either the world can be taken as it
	 * stands (ThreatGroundFronts.readyToLand) or they are enough to dig in (grindRequirement, the landing's
	 * own bar in doCustomRaidAction) and, for an NPC, to outlast the first counter-attack (beachheadSurvives).
	 */
	protected static boolean canLand(MarketAPI market, float troops, String ourId) {
		if (troops < ThreatIncConfig.frontMinMarines()) return false;
		if (ThreatGroundFronts.readyToLand(market, troops, ourId, false)) return true;
		if (troops < ThreatGroundFronts.grindRequirement(market)) return false;
		return com.fs.starfarer.api.impl.campaign.ids.Factions.PLAYER.equals(ourId)
				|| ThreatGroundFronts.beachheadSurvives(market, troops);
	}

	/** Opens a world the expedition was done with again, for the landing: its passes back (live), its daily siege unresolved (off screen). */
	protected void reopen(SiegeRaidAction action, MarketAPI world) {
		if (action != null) action.reopenWorld(world);
		if (siegeResolved != null) siegeResolved.remove(world.getId());
	}

	/**
	 * The raid, for disruption only (the user, 2026-12-12: "let's not worry about raid resources"), by
	 * vanilla's rules (MarketCMD, impl.campaign.graid): effectiveness = marines / (marines + the world's
	 * ground defence, which on a hive is its strata standing), and under vanilla's 25% for a disruption
	 * (MarketCMD.DISRUPTION_THRESHOLD, the gate the player faces) there is no raid and no marine is
	 * spent. A marine token per 10%, dealt one at a time over the industries still working
	 * ({@link #raidTargets}), each put down vanilla's days for its danger
	 * (DisruptIndustryRaidObjectivePluginImpl: 60 to 10 a token). Marines are lost by vanilla's danger,
	 * hazard and effectiveness terms and the hive's multiplier (IncursionManager.modifyMarineLossesStatPreRaid).
	 */
	protected void groundRaid(MarketAPI market, float troops) {
		String ourId = ourFactionId();
		// THE SMALLEST PARTY THAT PASSES THE GATE (the user, 2026-12-13: "only raid at the most effective ... no need
		// to disrupt longer they just want to suppress system with the end goal being siege"): a third of the
		// world's defence goes down, and the marines the raid costs are a share of that party, not of everyone
		// aboard (the Harkad run lost 46,556 of 62,589 raiding seven worlds with all of them each time)
		float aboard = troops;
		float gate = ThreatSuppression.party(market);
		if (ThreatIncConfig.raidGateParty() && gate < troops) troops = gate;
		float re = Math.round(MarketCMD.getRaidEffectiveness(market, troops) * 100f) / 100f;
		if (re < MarketCMD.DISRUPTION_THRESHOLD) {
			ThreatIncConfig.logQuiet("raidgate:" + market.getId(), "Ground raid on " + market.getName() + ": "
					+ (int) troops + " marines are " + Math.round(re * 100f) + "% effective, under the "
					+ Math.round(MarketCMD.DISRUPTION_THRESHOLD * 100f) + "% a raid needs - no raid");
			if (raidTried == null) raidTried = new java.util.HashSet<String>();
			if (raidTried.add(market.getId())) {
				journal("No raid on " + market.getName() + ": " + Misc.getWithDGS((int) troops) + " marines are "
						+ Math.round(re * 100f) + "% effective, " + Math.round(MarketCMD.DISRUPTION_THRESHOLD * 100f) + "% needed.");
				formBlockade(market);
			}
			return;
		}
		List<Industry> targets = raidTargets(market);
		if (targets.isEmpty()) return;
		if (groundRaided == null) groundRaided = new java.util.HashSet<String>();
		groundRaided.add(market.getId());
		int tokens = Math.max(MarketCMD.MIN_MARINE_TOKENS, Math.min(MarketCMD.MAX_MARINE_TOKENS,
				Math.round(re / MarketCMD.RE_PER_MARINE_TOKEN)));
		List<com.fs.starfarer.api.impl.campaign.graid.GroundRaidObjectivePlugin> objectives =
				new ArrayList<com.fs.starfarer.api.impl.campaign.graid.GroundRaidObjectivePlugin>();
		for (Industry ind : targets) {
			objectives.add(new com.fs.starfarer.api.impl.campaign.graid.DisruptIndustryRaidObjectivePluginImpl(market, ind));
		}
		for (int i = 0; i < tokens; i++) {
			com.fs.starfarer.api.impl.campaign.graid.GroundRaidObjectivePlugin o = objectives.get(i % objectives.size());
			o.setMarinesAssigned(o.getMarinesAssigned() + 1);
		}
		// vanilla's multiplier: the effectiveness left over past the last whole token (MarketCMD.performRaid)
		float leftover = (Math.round(re * 100f) % Math.round(MarketCMD.RE_PER_MARINE_TOKEN * 100f)) / 100f;
		float durMult = 1f + leftover / Math.max(MarketCMD.RE_PER_MARINE_TOKEN, re);
		java.util.Random random = new java.util.Random();
		StringBuilder disrupted = new StringBuilder();
		float danger = 0f, assigned = 0f;
		List<com.fs.starfarer.api.impl.campaign.graid.GroundRaidObjectivePlugin> used =
				new ArrayList<com.fs.starfarer.api.impl.campaign.graid.GroundRaidObjectivePlugin>();
		for (com.fs.starfarer.api.impl.campaign.graid.GroundRaidObjectivePlugin o : objectives) {
			int n = o.getMarinesAssigned();
			if (n <= 0) continue;
			used.add(o);
			danger += o.getDangerLevel().marineLossesMult * n;
			assigned += n;
			// its performRaid writes to the raid dialog; the days are its own rule
			com.fs.starfarer.api.impl.campaign.graid.DisruptIndustryRaidObjectivePluginImpl d =
					(com.fs.starfarer.api.impl.campaign.graid.DisruptIndustryRaidObjectivePluginImpl) o;
			Industry ind = d.getSource();
			float dur = d.getBaseDisruptDuration(n) * durMult * StarSystemGenerator.getNormalRandom(random, 1f, 1.1f);
			if (dur < 2f) dur = 2f;
			ind.setDisrupted(ind.getDisruptedDays() + dur);
			if (disrupted.length() > 0) disrupted.append(", ");
			disrupted.append(ind.getCurrentName()).append(" ").append(Math.round(dur)).append(" d");
		}
		// the marines it cost: vanilla's terms (MarketCMD.getMarineLossesStat) and the hive's own
		com.fs.starfarer.api.combat.MutableStat loss = new com.fs.starfarer.api.combat.MutableStat(1f);
		loss.modifyMultAlways("danger", danger / Math.max(1f, assigned), "Danger level of objectives");
		loss.modifyMult("hazard", market.getHazardValue(), "Colony hazard rating");
		if (re > MarketCMD.MIN_RE_TO_REDUCE_MARINE_LOSSES) {
			float extra = (re - MarketCMD.MIN_RE_TO_REDUCE_MARINE_LOSSES) / (1f - MarketCMD.MIN_RE_TO_REDUCE_MARINE_LOSSES);
			loss.modifyMultAlways("reMult", MarketCMD.MAX_MARINE_LOSS_REDUCTION_MULT
					+ (1f - MarketCMD.MAX_MARINE_LOSS_REDUCTION_MULT) * (1f - extra), "High raid effectiveness");
		}
		com.fs.starfarer.api.campaign.listeners.ListenerUtil.modifyMarineLossesStatPreRaid(market, used, loss);
		float lossShare = Math.max(0f, Math.min(MarketCMD.MAX_MARINE_LOSSES, loss.getModifiedValue()));
		int lost = loseMarines(market, lossShare * troops / Math.max(1f, aboard));
		// vanilla's marks of a raid: the 30-day flag, the timestamp, the defenders' preparedness
		MarketCMD.applyDefenderIncreaseFromRaid(market);
		Misc.setFlagWithReason(market.getMemoryWithoutUpdate(), MemFlags.RECENTLY_RAIDED, ourId, true, 30f);
		Misc.setRaidedTimestamp(market);
		market.reapplyIndustries();
		ThreatColonyManager.applyHiveAccessibility(market);
		SiegeActionRecord rec = new SiegeActionRecord();
		rec.marketId = market.getId();
		rec.marketName = market.getName();
		rec.sizeBefore = market.getSize();
		rec.timestamp = Global.getSector().getClock().getTimestamp();
		rec.action = "Ground raid";
		rec.targets = disrupted + " disrupted";
		rec.success = true;
		siegeActions.add(rec);
		ThreatNotice.titled("Ground Raid").icon(getFaction()).fleetOp(opActor(), market)
				.line("%s marines raid %s.", ThreatNotice.faction(getFaction()), ThreatNotice.market(market))
				.line("Disrupted: %s.", ThreatNotice.hl(disrupted.toString()))
				.line("Marines lost: %s.", ThreatNotice.hl(Misc.getWithDGS(lost)))
				.send();
		journal("Raided " + market.getName() + " with " + Misc.getWithDGS((int) troops) + " marines: " + disrupted + " disrupted; "
				+ Misc.getWithDGS(lost) + " lost.");
		ThreatIncConfig.log("Ground raid on " + market.getName() + " (" + ourId + "): " + (int) troops + " marines of " + (int) aboard + ", "
				+ Math.round(re * 100f) + "% effective, " + tokens + " tokens; disrupted " + disrupted
				+ "; lost " + lost + " marines (" + Math.round(lossShare * 100f) + "%)"
				// the terms of the loss, for the breakdown the user asked for (2026-12-13): share = danger x hazard x effectiveness term x hive
				+ " [defence " + (int) MarketCMD.getDefenderStr(market) + ", danger " + Math.round(1000f * danger / Math.max(1f, assigned)) / 10f
				+ "%, hazard " + Math.round(market.getHazardValue() * 100f) + "%, effectiveness term "
				+ Math.round(100f * loss.getModifiedValue() / Math.max(0.0001f, (danger / Math.max(1f, assigned)) * market.getHazardValue()
						* ThreatIncConfig.hiveMarineLossMult())) / 100f + ", hive x" + ThreatIncConfig.hiveMarineLossMult() + "]");
	}

	// ------------------------------------------------------------------
	// THE SPLIT (the user, 2026-12-13: "the fleet should split and raid multiple planets simultaneously (spread the
	// marine min number across individual fleets), and blockade as much as possible"). One body going world to
	// world took ten weeks over Harkad's eight (run 2026-12-13) while every world it had not reached budded; the
	// expedition arrived 51,000 FP and reached its landing world with 2,400. In the system it now divides: the
	// body goes to the landing world and seals it; every other world gets a task group of splitGroupMargin times
	// the swarm over it, carrying that world's raid party, the heaviest budders first while fleets last. A group
	// holds its world's orbit, raids the port, and is then free for the next world or the landing world; a world
	// its marines cannot raid it holds; a group outweighed falls back. The groups are fleets taken out of the
	// expedition on blockade orders (ThreatFleetOrders.adoptBlockade). Knob: splitEnabled.
	// ------------------------------------------------------------------

	/** The task groups: the world each holds (market id) and its fleets. */
	protected Map<String, List<CampaignFleetAPI>> groups;
	/** The expedition has divided (split): from then the groups work the worlds and the body waits. */
	protected boolean splitDone;
	/** Days since the groups were last tended (tickSplit). */
	protected transient float splitClock;
	/** Set by groundRaidInstead: the pass at this world is not spent, the fleets wait over it. */
	protected transient boolean holdsPass;
	/** The fleets a raid's marines are lost from, while a task group raids (loseMarines); null: the expedition's own. */
	protected transient List<CampaignFleetAPI> raidFrom;

	/** Whether a task group of this expedition holds the world. */
	protected boolean grouped(MarketAPI m) {
		return groups != null && m != null && groups.containsKey(m.getId());
	}

	/** Fleet points of the task groups. */
	protected float groupsFP() {
		float fp = 0f;
		if (groups == null) return 0f;
		for (List<CampaignFleetAPI> g : groups.values()) fp += pointsOf(g);
		return fp;
	}

	/** Marines aboard the live fleets in the list. */
	protected static float marinesOf(List<CampaignFleetAPI> fleets) {
		float n = 0f;
		for (CampaignFleetAPI f : fleets) {
			if (f != null && f.isAlive() && !f.isExpired()) n += f.getCargo().getMarines();
		}
		return n;
	}

	/** Moves marines between two sets of fleets: off the first in proportion to what each holds, onto the second in equal shares. Returns the number moved. */
	protected static int moveMarines(List<CampaignFleetAPI> from, List<CampaignFleetAPI> to, float want) {
		float have = marinesOf(from);
		if (to == null || to.isEmpty() || have < 1f || want < 1f) return 0;
		float share = Math.min(1f, want / have);
		int moved = 0;
		for (CampaignFleetAPI f : from) {
			if (f == null || !f.isAlive() || f.isExpired()) continue;
			int n = (int) Math.floor(f.getCargo().getMarines() * share);
			if (n <= 0) continue;
			f.getCargo().removeMarines(n);
			moved += n;
		}
		int each = moved / to.size(), rest = moved - each * to.size();
		for (int i = 0; i < to.size(); i++) {
			int n = each + (i == 0 ? rest : 0);
			if (n > 0) to.get(i).getCargo().addMarines(n);
		}
		return moved;
	}

	/** Moves every heavy armament off the first set of fleets onto the second, in equal shares. Returns the number moved. */
	protected static float moveArms(List<CampaignFleetAPI> from, List<CampaignFleetAPI> to) {
		if (from == null || to == null || to.isEmpty()) return 0f;
		float moved = 0f;
		for (CampaignFleetAPI f : from) {
			if (f == null || !f.isAlive() || f.isExpired()) continue;
			float a = f.getCargo().getCommodityQuantity(Commodities.HAND_WEAPONS);
			if (a <= 0f) continue;
			f.getCargo().removeCommodity(Commodities.HAND_WEAPONS, a);
			moved += a;
		}
		if (moved > 0f) {
			for (CampaignFleetAPI f : to) f.getCargo().addCommodity(Commodities.HAND_WEAPONS, moved / to.size());
		}
		return moved;
	}

	/** The expedition's own live fleets in the location; every one of them with null. */
	protected List<CampaignFleetAPI> bodyIn(com.fs.starfarer.api.campaign.LocationAPI where) {
		List<CampaignFleetAPI> out = new ArrayList<CampaignFleetAPI>();
		for (CampaignFleetAPI fleet : getFleets()) {
			if (fleet == null || !fleet.isAlive() || fleet.isExpired()) continue;
			if (where != null && fleet.getContainingLocation() != where) continue;
			out.add(fleet);
		}
		return out;
	}

	/** The worlds still to be suppressed that no group holds, the heaviest budders first; never the landing world. */
	protected List<MarketAPI> ungrouped(SiegeRaidAction action, MarketAPI at, String ourId) {
		List<MarketAPI> out = new ArrayList<MarketAPI>();
		for (MarketAPI m : suppressWorlds(action, at)) {
			if (landAt != null && landAt.equals(m.getId())) continue;
			if (razes(m) || ThreatGroundFronts.getFront(m.getId()) != null) continue;
			if (grouped(m) || suppressedHere(m, ourId)) continue;
			out.add(m);
		}
		java.util.Collections.sort(out, new java.util.Comparator<MarketAPI>() {
			public int compare(MarketAPI a, MarketAPI b) {
				return Float.compare(ThreatBudding.buddableFP(b, true), ThreatBudding.buddableFP(a, true));
			}
		});
		return out;
	}

	/** Fleet points a group needs over the world: splitGroupMargin times the swarm there, at least splitGroupMinFP. */
	protected static float groupNeed(MarketAPI m) {
		return Math.max(ThreatIncConfig.splitGroupMinFP(), ThreatIncConfig.splitGroupMargin()
				* ThreatGroundFronts.friendlyPointsNear(com.fs.starfarer.api.impl.campaign.ids.Factions.THREAT, m));
	}

	/** Takes fleets of at least {@code need} points off the list, never more than {@code spare} and never the last one: the smallest single fleet that covers what is left, else the largest. Null when they cannot be found. */
	protected static List<CampaignFleetAPI> pickGroup(List<CampaignFleetAPI> free, float need, float spare) {
		List<CampaignFleetAPI> pool = new ArrayList<CampaignFleetAPI>(free);
		List<CampaignFleetAPI> got = new ArrayList<CampaignFleetAPI>();
		float fp = 0f;
		while (fp < need && pool.size() > 1) {
			CampaignFleetAPI best = null;
			for (CampaignFleetAPI f : pool) {
				float p = f.getFleetPoints();
				if (fp + p > spare) continue;
				if (best == null) {
					best = f;
					continue;
				}
				float b = best.getFleetPoints();
				boolean covers = p >= need - fp, bestCovers = b >= need - fp;
				if (covers && bestCovers ? p < b : (covers && !bestCovers) || (!covers && !bestCovers && p > b)) best = f;
			}
			if (best == null) break;
			pool.remove(best);
			got.add(best);
			fp += best.getFleetPoints();
		}
		if (fp < need) return null;
		free.removeAll(got);
		return got;
	}

	/** Each half day in the target system: divides the expedition once most of it has arrived (split), then tends the groups (tendGroups). */
	protected void tickSplit(SiegeRaidAction action, float amount) {
		if (!ThreatIncConfig.splitEnabled() || !carriesCargo || grandFleet || !ThreatIncConfig.groundRaidsEnabled()) return;
		if (ThreatSuppression.BOMBING.equals(mission()) || !ThreatIncConfig.frontsEnabled()) return;
		splitClock += Global.getSector().getClock().convertToDays(amount);
		if (splitClock < 0.5f) return;
		splitClock = 0f;
		String ourId = ourFactionId();
		if (ourId == null || action == null || action.getParams() == null || action.getParams().where == null) return;
		try {
			if (!splitDone) split(action, ourId);
			else tendGroups(action, ourId);
		} catch (RuntimeException e) {
			Global.getLogger(ThreatPurgeFGI.class).error("[ThreatInc] The expedition's split threw", e);
		}
	}

	/** Divides the expedition over the system's worlds (the block comment above). */
	protected void split(SiegeRaidAction action, String ourId) {
		if (!anyFleetLive() || getFaction() == null) return;
		com.fs.starfarer.api.campaign.StarSystemAPI where = action.getParams().where;
		List<CampaignFleetAPI> here = bodyIn(where);
		int live = bodyIn(null).size();
		// most of it in the system
		if (here.size() < 2 || here.size() * 5 < live * 3) return;
		MarketAPI at = null;
		for (MarketAPI m : action.getParams().allowedTargets) {
			if (m != null && m.isInEconomy() && ThreatGroundFronts.strataTarget(m)) at = m;
		}
		MarketAPI base = sourceBase();
		if (at == null || base == null) return;
		float pool = marinesOf(here);
		splitDone = true;
		if (pool < ThreatIncConfig.frontMinMarines()) return;
		float total = pointsOf(here);
		MarketAPI land = chooseLanding(action, at, pool, ourId);
		List<MarketAPI> pending = ungrouped(action, at, ourId);
		// with no landing the body takes the heaviest world itself
		if (land == null && !pending.isEmpty()) pending.remove(0);
		if (pending.isEmpty()) return;
		float keep = total * ThreatIncConfig.splitBodyShare();
		if (land != null) keep = Math.max(keep, groupNeed(land));
		float spare = total - keep;
		List<CampaignFleetAPI> free = new ArrayList<CampaignFleetAPI>(here);
		Map<String, List<CampaignFleetAPI>> made = new LinkedHashMap<String, List<CampaignFleetAPI>>();
		List<MarketAPI> worlds = new ArrayList<MarketAPI>();
		for (MarketAPI m : pending) {
			float need = groupNeed(m);
			List<CampaignFleetAPI> g = need <= spare ? pickGroup(free, need, spare) : null;
			if (g == null) {
				ThreatIncConfig.log("Split: no group for " + m.getName() + " yet - " + (int) need + " FP needed, " + (int) spare + " to spare");
				continue;
			}
			spare -= pointsOf(g);
			made.put(m.getId(), g);
			worlds.add(m);
		}
		if (made.isEmpty()) {
			ThreatIncConfig.log("Split of the expedition on " + where.getName() + ": no group to spare - " + (int) total + " FP here, "
					+ (int) keep + " kept" + (land != null ? " over " + land.getName() : ""));
			return;
		}
		// the marines: the landing's kept back, then each raid its party, the cheapest first; a world they do not
		// reach is held by its group
		float budget = pool - (land != null ? Math.min(pool, ThreatGroundFronts.grindRequirement(land) * ThreatIncConfig.splitLandReserve()) : 0f);
		List<MarketAPI> byParty = new ArrayList<MarketAPI>(worlds);
		java.util.Collections.sort(byParty, new java.util.Comparator<MarketAPI>() {
			public int compare(MarketAPI a, MarketAPI b) {
				return Float.compare(ThreatSuppression.party(a), ThreatSuppression.party(b));
			}
		});
		// a world the pool will sat bomb takes no party (run 2026-12-13: seven groups carried 46,721 marines to
		// worlds they then bombed, and 15,867 were left for the landing)
		java.util.Set<String> bombs = new java.util.HashSet<String>();
		if (ThreatIncConfig.splitSatBomb() && ThreatSatBomb.enabled()) {
			float owed = bombsOwed(null);
			for (MarketAPI m : worlds) {
				if (ThreatSatBomb.targets(m).isEmpty()) continue;
				float price = ThreatSatBomb.price(m, Math.min(pointsOf(made.get(m.getId())), ThreatIncConfig.splitBombFP()));
				if (price <= 0f || (paysOrdnance && ordnance < owed + price)) continue;
				owed += price;
				bombs.add(m.getId());
			}
		}
		Map<String, Float> give = new java.util.HashMap<String, Float>();
		for (MarketAPI m : byParty) {
			if (bombs.contains(m.getId())) continue;
			float want = (float) Math.ceil(ThreatSuppression.party(m) * ThreatIncConfig.splitMarineReserve());
			if (want > budget) continue;
			give.put(m.getId(), want);
			budget -= want;
		}
		// the groups' own marines go to the body first, then each takes its party from it
		for (List<CampaignFleetAPI> g : made.values()) moveMarines(g, free, marinesOf(g));
		// and their armaments, which only the landing uses (run 2026-12-13: all 34,484 left with the groups'
		// ten fleets and 62,588 marines landed on Rathon with none)
		for (List<CampaignFleetAPI> g : made.values()) moveArms(g, free);
		if (groups == null) groups = new LinkedHashMap<String, List<CampaignFleetAPI>>();
		StringBuilder said = new StringBuilder();
		int held = 0;
		for (MarketAPI m : worlds) {
			List<CampaignFleetAPI> g = made.get(m.getId());
			Float party = give.get(m.getId());
			int aboard = party != null ? moveMarines(free, g, party) : 0;
			float fp = pointsOf(g);
			List<CampaignFleetAPI> out = sendGroup(g, m, base);
			if (out.isEmpty()) continue;
			groups.put(m.getId(), out);
			action.passesSpent(m);
			boolean bomb = bombs.contains(m.getId());
			if (aboard <= 0 && !bomb) {
				// no party for it: a standing blockade
				if (raidTried == null) raidTried = new java.util.HashSet<String>();
				raidTried.add(m.getId());
				held++;
			}
			if (said.length() > 0) said.append(", ");
			said.append(m.getName());
			ThreatIncConfig.log("Split: " + out.size() + " fleets, " + (int) fp + " FP to " + m.getName() + " (" + (int) groupNeed(m) + " needed, "
					+ (int) ThreatGroundFronts.friendlyPointsNear(com.fs.starfarer.api.impl.campaign.ids.Factions.THREAT, m) + " FP of swarms over it), "
					+ aboard + " marines aboard" + (bomb ? " - a sat bomb" : aboard <= 0 ? " - a blockade, its party "
					+ (int) ThreatSuppression.party(m) : " for a party of " + (int) ThreatSuppression.party(m)));
		}
		if (groups.isEmpty()) return;
		if (land != null) {
			// the body: every other world is the groups' now, and it goes to the landing world
			for (MarketAPI m : suppressWorlds(action, at)) {
				if (m != land) action.passesSpent(m);
			}
			landOpen = true;
			action.reopenWorld(land);
		}
		ThreatIncConfig.log("Split of the expedition on " + where.getName() + ": " + groups.size() + " groups of " + here.size() + " fleets, "
				+ (int) total + " FP; " + free.size() + " fleets, " + (int) pointsOf(free) + " FP and " + (int) marinesOf(free) + " marines "
				+ (land != null ? "go to " + land.getName() : "go on") + "; " + held + " of the groups hold with no party");
		journal("Split: " + groups.size() + (groups.size() == 1 ? " group to " : " groups to ") + said + "; " + free.size()
				+ (free.size() == 1 ? " fleet" : " fleets") + (land != null ? " to " + land.getName() + "." : " go on."));
	}

	/** Takes the fleets out of the expedition (or off their last world) and puts them on blockade orders over the world. Returns those that went. */
	protected List<CampaignFleetAPI> sendGroup(List<CampaignFleetAPI> g, MarketAPI world, MarketAPI base) {
		List<CampaignFleetAPI> out = new ArrayList<CampaignFleetAPI>();
		for (CampaignFleetAPI fleet : g) {
			if (fleet == null || !fleet.isAlive() || fleet.isExpired()) continue;
			if (getFleets().contains(fleet) && !detach(fleet, false)) continue;
			if (ThreatFleetOrders.adoptBlockade(fleet, getFaction(), world, base, false) == null) {
				giveReturnAssignments(fleet);
				continue;
			}
			if (trackedHome == null) trackedHome = new ArrayList<CampaignFleetAPI>();
			if (!trackedHome.contains(fleet)) trackedHome.add(fleet);
			out.add(fleet);
		}
		return out;
	}

	/**
	 * The groups, each half day: a group over its world with the orbit held raids the port (groundRaid, its own
	 * marines); one whose world has nothing left to raid is free (release); one outweighed - under splitFallback
	 * of the swarm over it - falls back and the world is given up; one that could not raid holds. With no group
	 * still working, the worlds nobody could be sent to are given up, so the landing is not held for ever.
	 */
	protected void tendGroups(SiegeRaidAction action, String ourId) {
		if (groups == null || groups.isEmpty()) return;
		MarketAPI base = sourceBase();
		MarketAPI at = null;
		boolean working = false;
		for (String id : new ArrayList<String>(groups.keySet())) {
			List<CampaignFleetAPI> g = groups.get(id);
			if (g == null) continue;
			MarketAPI w = Global.getSector().getEconomy().getMarket(id);
			for (CampaignFleetAPI f : new ArrayList<CampaignFleetAPI>(g)) {
				if (f == null || !f.isAlive() || f.isExpired() || !ThreatFleetOrders.blockading(f, id)) g.remove(f);
			}
			boolean hive = w != null && w.isInEconomy() && ThreatGroundFronts.strataTarget(w);
			if (hive) at = w;
			if (g.isEmpty()) {
				groups.remove(id);
				if (hive && !suppressedHere(w, ourId)) {
					if (raidTried == null) raidTried = new java.util.HashSet<String>();
					raidTried.add(id);
					ThreatIncConfig.log("Split: the group over " + w.getName() + " is gone - the world is given up");
					journal("Group lost over " + w.getName() + ".");
				}
				continue;
			}
			if (!hive || ThreatGroundFronts.getFront(id) != null) {
				release(action, g, id, base, ourId);
				continue;
			}
			List<CampaignFleetAPI> near = new ArrayList<CampaignFleetAPI>();
			for (CampaignFleetAPI f : g) {
				if (ThreatGroundFronts.nearWorld(f, w)) near.add(f);
			}
			float fp = pointsOf(g), nearFP = pointsOf(near);
			float swarm = ThreatGroundFronts.friendlyPointsNear(com.fs.starfarer.api.impl.campaign.ids.Factions.THREAT, w);
			if (raidTargets(w).isEmpty()) {
				ThreatIncConfig.log("Split: " + w.getName() + " has nothing left to raid - its group of " + g.size() + " fleets, " + (int) fp + " FP is free");
				release(action, g, id, base, ourId);
				continue;
			}
			if (!near.isEmpty() && fp < ThreatIncConfig.splitFallback() * swarm) {
				if (raidTried == null) raidTried = new java.util.HashSet<String>();
				raidTried.add(id);
				ThreatIncConfig.log("Split: the group over " + w.getName() + " falls back - " + (int) fp + " FP against " + (int) swarm + " FP of swarms");
				journal("Fell back from " + w.getName() + ": " + Misc.getWithDGS((int) swarm) + " fleet points of swarms over it.");
				release(action, g, id, base, ourId);
				continue;
			}
			boolean ready = nearFP >= fp * 0.6f && (swarm <= 0f || nearFP >= 1.25f * swarm);
			// THE SAT BOMB FIRST (the user, 2026-12-13: "task groups should sat bomb when fuel covers it"): a
			// group over its world drops it from the expedition's one pool, and the raid is for where that
			// runs short - a held world with no party included
			if (ready && satBombGroup(w, Math.min(nearFP, ThreatIncConfig.splitBombFP()))) {
				working = true;
				continue;
			}
			// held for want of a party: the party, once the marines the other groups bring back reach it (run
			// 2026-12-13: Thalos held by one fleet with none aboard while 52,686 landed on Rathon)
			// not while its bomb is paid for and only waits for the group to gather (Thalos took 32,633 marines the
			// day before its bomb fell); a group sent to bomb whose bomb is no longer covered holds like any other
			boolean bombDue = bombCovers(w, Math.min(fp, ThreatIncConfig.splitBombFP()));
			if (!bombDue && marinesOf(g) < 1f) {
				if (raidTried == null) raidTried = new java.util.HashSet<String>();
				raidTried.add(id);
			}
			if (!bombDue && raidTried != null && raidTried.contains(id)) {
				List<CampaignFleetAPI> body = bodyIn(w.getContainingLocation());
				MarketAPI land = landAt != null ? Global.getSector().getEconomy().getMarket(landAt) : null;
				float back = land != null ? ThreatGroundFronts.grindRequirement(land) * ThreatIncConfig.splitLandReserve() : 0f;
				float want = (float) Math.ceil(ThreatSuppression.party(w) * ThreatIncConfig.splitMarineReserve()) - marinesOf(g);
				if (want < 1f || marinesOf(body) - back < want) continue;
				int aboard = moveMarines(body, g, want);
				if (aboard <= 0) continue;
				raidTried.remove(id);
				ThreatIncConfig.log("Split: the group over " + w.getName() + " takes a party - " + aboard + " marines, " + (int) marinesOf(g) + " aboard");
				journal("Raid party for " + w.getName() + ": " + Misc.getWithDGS(aboard) + " marines.");
			}
			working = true;
			// the raid, once most of the group is over the world and outweighs the swarm there
			if (!ready || bombDue) continue;
			raidFrom = near;
			try {
				groundRaid(w, marinesOf(near));
			} finally {
				raidFrom = null;
			}
		}
		if (working || at == null || landAt == null) return;
		for (MarketAPI m : ungrouped(action, at, ourId)) {
			if (raidTried == null) raidTried = new java.util.HashSet<String>();
			raidTried.add(m.getId());
			ThreatIncConfig.log("Split: no group for " + m.getName() + " (" + (int) groupNeed(m) + " FP needed) - the world is given up");
			journal("No fleets to spare for " + m.getName() + ".");
		}
	}

	/**
	 * The fuel the task groups' sat bombs still wait for (satBombGroup): each group's world not yet bombed that
	 * has something to disrupt, at splitBombFP's price, in the order the groups were formed - up to and not
	 * including {@code beforeId}, or all of them with null. The body's slices leave it in the pool.
	 */
	protected float bombsOwed(String beforeId) {
		if (!paysOrdnance || groups == null || groups.isEmpty() || !ThreatIncConfig.splitSatBomb() || !ThreatSatBomb.enabled()) return 0f;
		float owed = 0f;
		for (Map.Entry<String, List<CampaignFleetAPI>> e : groups.entrySet()) {
			if (beforeId != null && beforeId.equals(e.getKey())) break;
			if (satBombed != null && satBombed.contains(e.getKey())) continue;
			MarketAPI w = Global.getSector().getEconomy().getMarket(e.getKey());
			if (w == null || !w.isInEconomy() || !ThreatGroundFronts.strataTarget(w) || raidTargets(w).isEmpty()) continue;
			owed += ThreatSatBomb.price(w, Math.min(pointsOf(e.getValue()), ThreatIncConfig.splitBombFP()));
		}
		return owed;
	}

	/** Whether the group over the world still has its sat bomb to drop and the pool covers it past the groups formed before it (satBombGroup's own test). */
	protected boolean bombCovers(MarketAPI w, float fp) {
		if (!ThreatIncConfig.splitSatBomb() || !ThreatSatBomb.enabled() || w == null || fp <= 0f) return false;
		if ((satBombed != null && satBombed.contains(w.getId())) || ThreatSatBomb.targets(w).isEmpty()) return false;
		float price = ThreatSatBomb.price(w, fp);
		return price > 0f && (!paysOrdnance || ordnance >= price + bombsOwed(w.getId()));
	}

	/**
	 * A TASK GROUP'S SAT BOMB (the user, 2026-12-13): once a world, a bomb of {@code fp} points' weight paid from
	 * the expedition's pool when the pool covers it past the bombs of the groups formed before this one - a
	 * year off every industry the hive has, its port among them, and no marine spent. True when dropped;
	 * false sends the group to its raid.
	 */
	protected boolean satBombGroup(MarketAPI w, float fp) {
		if (!ThreatIncConfig.splitSatBomb() || !ThreatSatBomb.enabled() || w == null || fp <= 0f) return false;
		String id = w.getId();
		if (satBombed == null) satBombed = new java.util.HashSet<String>();
		if (satBombed.contains(id) || ThreatSatBomb.targets(w).isEmpty()) return false;
		float price = ThreatSatBomb.price(w, fp);
		if (price <= 0f) return false;
		float ahead = bombsOwed(id);
		if (paysOrdnance && ordnance < price + ahead) {
			ThreatIncConfig.logQuiet("groupbomb:" + id, "Split: no sat bomb for " + w.getName() + " - " + (int) ordnance
					+ " ordnance against " + (int) price + (ahead > 0f ? " and " + (int) ahead + " for the groups before it" : ""));
			return false;
		}
		satBombed.add(id);
		recordRazing(id, w.getName(), w.getSize(), false);
		float[] sat = ThreatSatBomb.drop(w, fp, ourFactionId(), razeReason());
		if (paysOrdnance) ordnance = Math.max(0f, ordnance - price);
		boolean gone = sat[2] > 0f;
		if (gone) recordRazing(id, w.getName(), w.getSize(), true);
		journal("Saturation bombardment of " + w.getName() + ": " + (int) sat[1] + " industries disrupted, "
				+ Misc.getWithDGS((int) sat[0]) + " strata razed" + (gone ? ", the hive destroyed" : "") + ".");
		ThreatIncConfig.log("Split: sat bomb vs " + w.getName() + " - " + (int) fp + " FP paid " + (int) price
				+ " ordnance, razed " + (int) sat[0] + " strata, disrupted " + (int) sat[1] + " industries"
				+ (gone ? ", destroyed" : "") + (paysOrdnance ? "; " + (int) ordnance + " ordnance left" : ""));
		return true;
	}

	/**
	 * A group done with its world: its marines back with the expedition, then the next world no group holds that
	 * it outweighs (the heaviest budder first, its party taken from the expedition), else the landing world,
	 * else it stays where it is.
	 */
	protected void release(SiegeRaidAction action, List<CampaignFleetAPI> g, String fromId, MarketAPI base, String ourId) {
		groups.remove(fromId);
		if (g.isEmpty() || base == null) return;
		com.fs.starfarer.api.campaign.LocationAPI where = g.get(0).getContainingLocation();
		List<CampaignFleetAPI> body = bodyIn(where);
		moveMarines(g, body, marinesOf(g));
		MarketAPI land = landAt != null ? Global.getSector().getEconomy().getMarket(landAt) : null;
		MarketAPI at = land;
		if (at == null) {
			for (MarketAPI m : action.getParams().allowedTargets) {
				if (m != null && m.isInEconomy() && ThreatGroundFronts.strataTarget(m)) at = m;
			}
		}
		float fp = pointsOf(g);
		MarketAPI next = null;
		if (at != null) {
			for (MarketAPI m : ungrouped(action, at, ourId)) {
				// with no landing the worlds the stage has still to visit are the body's own
				if (land == null && !doneWith(action, m)) continue;
				if (fp >= groupNeed(m)) {
					next = m;
					break;
				}
			}
		}
		if (next != null) {
			float want = (float) Math.ceil(ThreatSuppression.party(next) * ThreatIncConfig.splitMarineReserve());
			float reserve = land != null ? ThreatGroundFronts.grindRequirement(land) * ThreatIncConfig.splitLandReserve() : 0f;
			// a world the pool will bomb takes no party (run 2026-12-13: one fleet left for Thalos with 32,641 of
			// the landing's marines)
			boolean bomb = bombCovers(next, Math.min(fp, ThreatIncConfig.splitBombFP()));
			int aboard = !bomb && marinesOf(body) - reserve >= want ? moveMarines(body, g, want) : 0;
			List<CampaignFleetAPI> out = sendGroup(g, next, base);
			if (out.isEmpty()) return;
			groups.put(next.getId(), out);
			if (aboard <= 0 && !bomb) {
				if (raidTried == null) raidTried = new java.util.HashSet<String>();
				raidTried.add(next.getId());
			}
			ThreatIncConfig.log("Split: the group goes on to " + next.getName() + " - " + out.size() + " fleets, " + (int) fp + " FP, " + aboard
					+ " marines" + (bomb ? " (a sat bomb)" : aboard <= 0 ? " (a blockade)" : ""));
			journal("Group on to " + next.getName() + ".");
		} else if (land != null && !landAt.equals(fromId)) {
			sendGroup(g, land, base);
			ThreatIncConfig.log("Split: the group joins the landing at " + land.getName() + " - " + g.size() + " fleets, " + (int) fp + " FP");
		}
	}

	/**
	 * THE WORLD TOO STRONG TO RAID IS HELD FROM ORBIT (2026-12-13; proposed to the user with the suppression design
	 * and built on "yes, build"): a hive whose defence all the marines aboard cannot raid would go on budding swarms
	 * onto the landing (Thalos, the Harkad run: 38,604 FP ordered to Rathon). Fleets of the expedition here - the
	 * ones with the fewest marines first, never more than half its points - leave it for a blockade order over the
	 * world (ThreatFleetOrders.adoptBlockade), 1.5 times the swarm standing there, which seals it while they
	 * outweigh the swarm by ThreatBlockade.hiveCut's 1.25. Their marines and armaments go to the fleets that
	 * stay. One world an expedition; none when the swarm over it is too heavy. Knob: blockadeGroupEnabled.
	 */
	protected void formBlockade(MarketAPI world) {
		if (!ThreatIncConfig.blockadeGroupEnabled() || blockadeWorld != null || world == null || grandFleet) return;
		// a split expedition's group already holds it
		if (grouped(world) || raidFrom != null) return;
		if (landAt != null && landAt.equals(world.getId())) return;
		if (getFaction() == null || !anyFleetLive() || world.getPrimaryEntity() == null) return;
		MarketAPI base = sourceBase();
		if (base == null) return;
		List<CampaignFleetAPI> here = new ArrayList<CampaignFleetAPI>();
		float total = 0f;
		for (CampaignFleetAPI fleet : getFleets()) {
			if (fleet == null || !fleet.isAlive() || fleet.isExpired()) continue;
			if (fleet.getContainingLocation() != world.getContainingLocation()) continue;
			here.add(fleet);
			total += fleet.getFleetPoints();
		}
		if (here.size() < 2) return;
		float swarm = ThreatGroundFronts.friendlyPointsNear(com.fs.starfarer.api.impl.campaign.ids.Factions.THREAT, world);
		float need = Math.max(1f, swarm * 1.5f);
		if (need > total * 0.5f) {
			ThreatIncConfig.log("Siege of " + world.getName() + ": no blockade - " + (int) swarm + " FP of swarms stand over it, the expedition has "
					+ (int) total + " FP here");
			journal("No blockade of " + world.getName() + ": the swarm over it is too heavy.");
			return;
		}
		java.util.Collections.sort(here, new java.util.Comparator<CampaignFleetAPI>() {
			public int compare(CampaignFleetAPI a, CampaignFleetAPI b) {
				int c = Float.compare(a.getCargo().getMarines(), b.getCargo().getMarines());
				return c != 0 ? c : b.getFleetPoints() - a.getFleetPoints();
			}
		});
		List<CampaignFleetAPI> group = new ArrayList<CampaignFleetAPI>();
		float fp = 0f;
		for (CampaignFleetAPI fleet : here) {
			if (fp >= need || group.size() >= here.size() - 1) break;
			if (fp + fleet.getFleetPoints() > total * 0.5f && !group.isEmpty()) continue;
			group.add(fleet);
			fp += fleet.getFleetPoints();
		}
		if (group.isEmpty() || fp < need) {
			ThreatIncConfig.log("Siege of " + world.getName() + ": no blockade - no fleets of " + (int) need + " FP to spare of " + (int) total);
			return;
		}
		List<CampaignFleetAPI> stay = new ArrayList<CampaignFleetAPI>(here);
		stay.removeAll(group);
		float marines = 0f, arms = 0f;
		for (CampaignFleetAPI fleet : group) {
			float m = fleet.getCargo().getMarines();
			float a = fleet.getCargo().getCommodityQuantity(Commodities.HAND_WEAPONS);
			if (m > 0f) fleet.getCargo().removeMarines((int) m);
			if (a > 0f) fleet.getCargo().removeCommodity(Commodities.HAND_WEAPONS, a);
			marines += (int) m;
			arms += a;
		}
		for (CampaignFleetAPI fleet : stay) {
			if (marines > 0f) fleet.getCargo().addMarines(Math.round(marines / stay.size()));
			if (arms > 0f) fleet.getCargo().addCommodity(Commodities.HAND_WEAPONS, arms / stay.size());
		}
		int held = 0;
		float heldFP = 0f;
		for (CampaignFleetAPI fleet : group) {
			float points = fleet.getFleetPoints();
			if (!detach(fleet, false)) continue;
			if (ThreatFleetOrders.adoptBlockade(fleet, getFaction(), world, base) == null) {
				giveReturnAssignments(fleet);
				continue;
			}
			if (trackedHome == null) trackedHome = new ArrayList<CampaignFleetAPI>();
			if (!trackedHome.contains(fleet)) trackedHome.add(fleet);
			held++;
			heldFP += points;
		}
		if (held <= 0) return;
		blockadeWorld = world.getId();
		ThreatIncConfig.log("Siege of " + world.getName() + ": blockade - " + held + " fleets, " + (int) heldFP + " FP hold its orbit against "
				+ (int) swarm + " FP of swarms; " + (int) marines + " marines moved to the " + stay.size() + " fleets that go on");
		journal("Blockade of " + world.getName() + ": " + held + (held == 1 ? " fleet, " : " fleets, ") + Misc.getWithDGS((int) heldFP)
				+ " fleet points hold its orbit.");
	}

	/** Takes a share of the marines the expedition has at the world: out of its live fleets' holds there, else off its allotment. Returns the number lost. */
	protected int loseMarines(MarketAPI market, float share) {
		if (share <= 0f) return 0;
		if (raidFrom != null) {
			// a task group's raid: out of its own holds
			int gone = 0;
			for (CampaignFleetAPI fleet : raidFrom) {
				int n = Math.round(fleet.getCargo().getMarines() * share);
				if (n <= 0) continue;
				fleet.getCargo().removeMarines(n);
				gone += n;
			}
			return gone;
		}
		if (!anyFleetLive()) {
			float before = marinesAllotted;
			marinesAllotted *= (1f - share);
			return Math.round((before - marinesAllotted) * (1f - routeDamage()));
		}
		int lost = 0;
		for (CampaignFleetAPI fleet : getFleets()) {
			if (fleet == null || !fleet.isAlive() || fleet.isExpired()) continue;
			if (market.getContainingLocation() != null && fleet.getContainingLocation() != market.getContainingLocation()) continue;
			int n = Math.round(fleet.getCargo().getMarines() * share);
			if (n <= 0) continue;
			fleet.getCargo().removeMarines(n);
			lost += n;
		}
		return lost;
	}

	/** One live slice of the orbital siege by this fleet: a day's ordnance for every day since its last pass, the batteries' answer taken off the fleet. Always true (the pass is not spent). */
	protected boolean liveSlice(CampaignFleetAPI fleet, MarketAPI market) {
		String ourId = getFaction() != null ? getFaction().getId() : null;
		float fp = fleet.getFleetPoints();
		// the sat bomb first, once a hive (satBombFirst): the day's pass
		if (ThreatGroundFronts.strataTarget(market) && satBombFirst(market, fp)) {
			if (!ThreatGroundFronts.isHiveTarget(market)) markRazed(market.getId());
			return true;
		}
		// a day's ordnance for every day since its last pass, from what the
		// expedition carries: short of it, the slice is as long as it buys
		float days = burnOrdnance(market, fp, ThreatGroundFronts.siegeSliceDays(fleet));
		boolean hive = ThreatGroundFronts.strataTarget(market);
		noteBombed(market);
		ThreatGroundFronts.BombardDay est = ThreatGroundFronts.bombardDay(fp, market, false);
		float loss = ThreatGroundFronts.siegeSlice(fp, ThreatGroundFronts.orbitPoints(ourId, market, fp), market,
				days, true, true, -1f, "Orbital bombardment", ourId);
		float removed = ThreatGroundFronts.applyFleetLosses(fleet, loss);
		if (hive && !ThreatGroundFronts.isHiveTarget(market)) markRazed(market.getId());
		if (siegeAnnounced == null) siegeAnnounced = new java.util.HashSet<String>();
		if (siegeAnnounced.add(market.getId())) {
			SiegeActionRecord rec = new SiegeActionRecord();
			rec.marketId = market.getId();
			rec.marketName = market.getName();
			rec.sizeBefore = market.getSize();
			rec.timestamp = Global.getSector().getClock().getTimestamp();
			rec.action = "Orbital siege";
			rec.targets = "war-strata suppressed from orbit";
			rec.success = true;
			siegeActions.add(rec);
		}
		if (hive) {
			// a hive answers nothing and has no fortifications: the slice razes strata (the hiveRaze line above it)
			ThreatIncConfig.log("Siege slice vs " + market.getName() + ": " + (int) fp + " FP for "
					+ String.format("%.1f", days) + " d razing strata" + (ThreatGroundFronts.isHiveTarget(market) ? "" : " - destroyed")
					+ (paysOrdnance ? "; " + (int) ordnance + " ordnance left" : ""));
			return true;
		}
		ThreatIncConfig.log("Siege slice vs " + market.getName() + ": " + (int) fp + " FP for "
				+ String.format("%.1f", days) + " d at " + String.format("%.1f", est.rate)
				+ " d/day, defences " + Math.round(ThreatGroundFronts.fortificationCondition(market) * 100f)
				+ "%, batteries cost " + String.format("%.1f", loss) + " FP (" + (int) removed + " removed)"
				+ (paysOrdnance ? "; " + (int) ordnance + " ordnance left" : ""));
		return true;
	}

	/**
	 * The fleet points this expedition bombards the world with: its live
	 * fleets in the world's location - one expedition, one orbit, as the
	 * landing is one ground force - or, never spawned, what its abstract siege
	 * of the world left, or its allotment before that.
	 */
	protected float orbitFP(MarketAPI market) {
		float fp = 0f;
		for (CampaignFleetAPI fleet : getFleets()) {
			if (fleet == null || !fleet.isAlive() || fleet.isExpired()) continue;
			if (market.getContainingLocation() != null
					&& fleet.getContainingLocation() != market.getContainingLocation()) {
				continue;
			}
			fp += fleet.getFleetPoints();
		}
		if (fp > 0f) return fp;
		if (siegeResolved != null && siegeResolved.contains(market.getId())) return abstractLeft;
		return abstractAllotment();
	}

	/**
	 * Orbit has nothing more to give this expedition over the world
	 * (ThreatGroundFronts.orbitDone): for the fleet points it has there, a day
	 * now gains less than a day of the defenders' repair or costs more to the
	 * guns than it takes off the world, or its ordnance will not buy half a
	 * day - or another day of the guns would take the expedition below
	 * vanilla's abort line, and its commander lands on what orbit has left
	 * rather than turn for home. The landing gate's orbit test - the slices,
	 * the pass that follows and the status line all read this one.
	 */
	protected boolean orbitDoneHere(MarketAPI market) {
		return orbitDoneHere(market, market != null ? abstractTroops(market) : 0f);
	}

	/** As above for {@code troops} aboard: short of the hold, the orbit keeps working past the ships' worth (ThreatGroundFronts.bombardPlan). */
	protected boolean orbitDoneHere(MarketAPI market, float troops) {
		// an unspawned expedition's siege ran once and its commander stopped it -
		// the days, the guns or the fuel: the troops land on what orbit left
		if (market != null && liveFP() <= 0f && siegeResolved != null
				&& siegeResolved.contains(market.getId())) return true;
		String ourId = ourFactionId();
		if (ThreatGroundFronts.orbitDone(market, orbitFP(market), ordnanceLeft(), troops,
				ourId != null && !com.fs.starfarer.api.impl.campaign.ids.Factions.PLAYER.equals(ourId))) return true;
		return ThreatGroundFronts.gunsWouldBreak(market, liveFP(), getTotalFPSpawned(),
				groupAbortsMissionFPFraction);
	}

	/** Its upkeep while it has no fleets to bill (ThreatUpkeep.chargeAbstract): when last charged, and what is still owed. */
	protected long upkeepAt;
	protected float upkeepOwed;

	/** What the expedition fights with now: its live fleets' points, or, never spawned, its allotment less route damage. */
	protected float fightingFP() {
		return isSpawnedFleets() ? liveFP() : abstractAllotment();
	}

	/** The fleet points the expedition's live fleets hold now, wherever they are - what vanilla weighs against its abort line. */
	protected float liveFP() {
		float fp = 0f;
		for (CampaignFleetAPI fleet : getFleets()) {
			if (fleet != null && fleet.isAlive() && !fleet.isExpired()) fp += fleet.getFleetPoints();
		}
		return fp;
	}

	// ---- the raze task (docs/suppression-balance.md v2 sections 4 and 8) ----

	/** The unrest a razing raises is put down to the razer's bombardment, as vanilla names it. */
	protected String razeReason() {
		return (getFaction() != null ? getFaction().getDisplayName() : "Orbital") + " bombardment";
	}

	/**
	 * Whether the razing fuel aboard would not finish even the world's top
	 * level ({@link ThreatRazing#shortOfALevel}): nothing is poured, and the
	 * fuel comes home with the refund. The swarm pours without limit.
	 */
	protected boolean shortOfALevel(MarketAPI market) {
		if (!paysOrdnance) return false;
		float fuel = razeFuelLeft();
		if (!ThreatRazing.shortOfALevel(market, fuel)) return false;
		ThreatIncConfig.log("Razing of " + market.getName() + ": short of a level (" + (int) fuel + " of "
				+ (int) ThreatRazing.fuelForTopLevel(market) + " fuel), the fuel goes home");
		return true;
	}

	/**
	 * One pass of the RAZE TASK over a world the expedition razes
	 * (IncursionManager.razeWorlds): a live fleet delivers saturation for the
	 * days since its last pass (ThreatGroundFronts.saturationSlice) - every
	 * building suppressed, the guns' answer, the fuel poured into the world's
	 * levels until the last one ends it - paid from the fuel set aside for the
	 * razing; an expedition that never spawned razes in one go
	 * ({@link #razeAbstract}). Nothing while the orbit is held against it: the
	 * fleets fight for it first. True once the world is done with - razed,
	 * razed as far as saturation goes, or the razing fuel spent - and then the
	 * stage moves on; a world razed is gone, and nothing more touches it. A
	 * hive has no bar (ThreatRazing.razes): only its bombing squadron
	 * ({@link #squadron}) saturates it, each fleet over it sending its share,
	 * and it is done with at the commander's stop
	 * (ThreatGroundFronts.saturationSpent) or once the guns turn the squadron
	 * back, and it stands.
	 */
	protected boolean razePass(CampaignFleetAPI fleet, MarketAPI market) {
		String ourId = ourFactionId();
		if (ourId == null || market == null) return false;
		if (fleet == null) return abstractRaze(market);
		if (ThreatGroundFronts.orbitContestedFor(ourId, market)) {
			ThreatIncConfig.log("Razing of " + market.getName() + ": the orbit is contested");
			return false;
		}
		boolean bar = ThreatRazing.razes(market);
		if (bar && ThreatRazing.razeable(market) <= 0) {
			ThreatIncConfig.log("Razing of " + market.getName() + ": razed as far as saturation goes");
			return true;
		}
		float fp = fleet.getFleetPoints();
		float orbit = ThreatGroundFronts.orbitPoints(ourId, market, fp);
		float[] squad = bar ? null : squadron(market, ourId, orbit);
		if (squad != null && squad[1] < squad[0] * ThreatGroundFronts.GROUP_ABORT_FRACTION) {
			ThreatIncConfig.log("Saturation of " + market.getName() + ": the guns turned its squadron back");
			return true;
		}
		if (squad != null && ThreatGroundFronts.saturationDone(market, squad[1], downGoal)) {
			ThreatIncConfig.log("Saturation of " + market.getName() + (downGoal > 0f
					&& ThreatGroundFronts.leastDown(market) >= downGoal - 0.5f
					? ": down the " + (int) downGoal + " days ordered" : ": a day adds less than a day anywhere"));
			return true;
		}
		if (razeFuelLeft() < 1f) {
			ThreatIncConfig.log("Razing of " + market.getName() + ": no fuel left to pour");
			return true;
		}
		if (shortOfALevel(market)) return true;
		String id = market.getId();
		String name = market.getName();
		int size = market.getSize();
		// THE SAT BOMB (the user, 2026-10-27): over a hive, once, when the flotilla carries the price -
		// the strata of satBombStrataDays at a stroke and the hive's industries disrupted; short of
		// the price, or done, the tac raze below
		if (ThreatSatBomb.enabled() && ThreatGroundFronts.strataTarget(market)) {
			if (satBombed == null) satBombed = new java.util.HashSet<String>();
			float price = ThreatSatBomb.price(market, fp);
			if (!satBombed.contains(id) && price > 0f && (!paysOrdnance || razeFuelLeft() >= price)) {
				satBombed.add(id);
				recordRazing(id, name, size, false);
				float[] sat = ThreatSatBomb.drop(market, fp, ourId, razeReason());
				if (paysOrdnance) razeFuel = Math.max(0f, razeFuel - price);
				boolean gone = sat[2] > 0f;
				if (gone) recordRazing(id, name, size, true);
				journal("Saturation bombardment of " + name + ": " + (int) sat[1] + " industries disrupted, "
						+ Misc.getWithDGS((int) sat[0]) + " strata razed" + (gone ? ", the hive destroyed" : "") + ".");
				ThreatIncConfig.log("Sat bomb vs " + name + ": " + (int) fp + " FP paid " + (int) price + " fuel, razed "
						+ (int) sat[0] + " strata, disrupted " + (int) sat[1] + " industries" + (gone ? ", destroyed" : "")
						+ (paysOrdnance ? "; " + (int) razeFuel + " razing fuel left" : ""));
				return gone;
			}
		}
		float days = ThreatGroundFronts.siegeSliceDays(fleet);
		recordRazing(id, name, size, false);
		// the fleets over the world bomb as one; over a hive that is the
		// squadron, this fleet sending its share of it
		float bombs = squad != null ? Math.min(orbit, squad[1]) : orbit;
		float pours = fp * bombs / Math.max(1f, orbit);
		float[] out = ThreatGroundFronts.saturationSlice(pours, bombs, market, days, razeFuelLeft(), true, true, -1f,
				ourId, razeReason());
		if (paysOrdnance) razeFuel = Math.max(0f, razeFuel - out[1]);
		if (squad != null) squad[1] = Math.max(0f, squad[1] - out[0]);
		float removed = ThreatGroundFronts.applyFleetLosses(fleet, out[0]);
		boolean destroyed = out[3] > 0f;
		if (destroyed) recordRazing(id, name, size, true);
		ThreatIncConfig.log("Razing slice vs " + name + ": " + (int) pours + " of " + (int) fp + " FP for "
				+ String.format("%.1f", days) + " d poured " + (int) out[1] + " fuel, " + (int) out[2]
				+ " levels razed" + (destroyed ? ", destroyed" : "") + "; batteries cost "
				+ String.format("%.1f", out[0]) + " FP (" + (int) removed + " removed)"
				+ (paysOrdnance ? "; " + (int) razeFuel + " razing fuel left" : ""));
		return destroyed;
	}

	/**
	 * The bombing squadron over this hive, {fleet points sent in, fleet points
	 * left}: chosen when its saturation begins (ThreatGroundFronts.squadronPlan),
	 * from the expedition's fleets and the razing fuel aboard, and kept until
	 * the hive is done with. The guns' answer comes off it, and it turns back
	 * at its own abort line; the rest of the flotilla holds the orbit.
	 */
	protected float[] squadron(MarketAPI market, String ourId, float orbit) {
		if (squadrons == null) squadrons = new java.util.HashMap<String, float[]>();
		float[] squad = squadrons.get(market.getId());
		if (squad != null) return squad;
		float flotilla = Math.max(orbit, liveFP());
		float fp = ThreatGroundFronts.squadronPlan(market, flotilla, razeFuelLeft(),
				flotilla * ThreatGroundFronts.GROUP_ABORT_FRACTION, ourId, downGoal)[5];
		squad = new float[] { fp, fp };
		squadrons.put(market.getId(), squad);
		ThreatIncConfig.log("Saturation of " + market.getName() + ": a squadron of " + (int) fp + " of "
				+ (int) flotilla + " FP bombs, the rest hold the orbit");
		return squad;
	}

	/**
	 * An expedition that never spawned razes the world in one go
	 * ({@link #razeAbstract}), its allotment less route damage standing in for
	 * the fleets; the batteries' toll comes off what it carries as the
	 * abstract siege's does - or, in a daily siege, is booked as route damage,
	 * its one ledger. True once the world is razed.
	 */
	protected boolean abstractRaze(MarketAPI market) {
		if (siegeResolved == null) siegeResolved = new java.util.HashSet<String>();
		if (!siegeResolved.add(market.getId())) return false;
		if (shortOfALevel(market)) return false;
		String id = market.getId();
		String name = market.getName();
		int size = market.getSize();
		float start = abstractAllotment();
		recordRazing(id, name, size, false);
		float[] out = razeAbstract(market, start, groupAbortsMissionFPFraction, razeFuelLeft(), ourFactionId(),
				razeReason(), downGoal);
		if (paysOrdnance) razeFuel = Math.max(0f, out[1]);
		abstractLeft = out[0];
		if (start > 0f && out[0] < start) {
			if (dailySiege) {
				addRouteLoss(1f - out[0] / start);
			} else {
				float keep = Math.max(0f, out[0] / start);
				marinesAllotted *= keep;
				armamentsAllotted *= keep;
			}
		}
		boolean destroyed = out[2] > 0f;
		if (destroyed) recordRazing(id, name, size, true);
		return destroyed;
	}

	/** The razing, for the sitrep: once when it begins, once when the world is gone. */
	protected void recordRazing(String marketId, String marketName, int sizeBefore, boolean destroyed) {
		if (siegeAnnounced == null) siegeAnnounced = new java.util.HashSet<String>();
		if (!destroyed && !siegeAnnounced.add(marketId)) return;
		SiegeActionRecord rec = new SiegeActionRecord();
		rec.marketId = marketId;
		rec.marketName = marketName;
		rec.sizeBefore = sizeBefore;
		rec.timestamp = Global.getSector().getClock().getTimestamp();
		rec.action = destroyed ? "Razed from orbit" : "Saturation bombardment";
		rec.success = true;
		rec.destroyed = destroyed;
		siegeActions.add(rec);
	}

	/**
	 * A razing that never spawned (vanilla autoresolve) runs in one go: the
	 * saturation slices of ThreatGroundFronts.saturationSlice against the same
	 * guns, {@code start} abstract fleet points standing in for the fleets, a
	 * step of vanilla's gap between passes at a time - or the whole days that
	 * finish the colony, if fewer: a bombardment is never less than a day -
	 * until the world is razed, saturation can take no more, the fuel is
	 * poured (Float.MAX_VALUE: the swarm's, without limit), the group's abort
	 * fraction or siegeOrbitDays. What it razes is real. Shared with the
	 * swarm's saturation doctrine (ThreatStrikeFGI). A hive has no bar
	 * (ThreatRazing.razes): its bombing squadron (ThreatGroundFronts.squadronPlan)
	 * saturates it to the commander's stop (ThreatGroundFronts.saturationSpent)
	 * or its own abort line, and it stands. Returns {fleet points left, fuel
	 * left, 1 when the world is gone}.
	 */
	public static float[] razeAbstract(MarketAPI market, float start, float abortFraction, float fuel,
			String razerFactionId, String reason) {
		return razeAbstract(market, start, abortFraction, fuel, razerFactionId, reason, 0f);
	}

	/** As above to a saturation days-down goal ({@code downGoal}, ThreatGroundFronts.saturationDone; 0: the commander's stop). */
	public static float[] razeAbstract(MarketAPI market, float start, float abortFraction, float fuel,
			String razerFactionId, String reason, float downGoal) {
		float[] result = new float[] { start, fuel, 0f };
		if (market == null || start <= 0f) return result;
		String name = market.getName();
		boolean bar = ThreatRazing.razes(market);
		// over a hive only the squadron bombs; the rest holds the orbit
		float squad = bar ? start
				: ThreatGroundFronts.squadronPlan(market, start, fuel, start * abortFraction, razerFactionId,
						downGoal)[5];
		float fp = squad;
		float elapsed = 0f;
		float budget = ThreatIncConfig.siegeOrbitDays();
		float perFP = Math.max(0f, ThreatIncConfig.satFuelPerFPDay());
		while (fp > 0f && elapsed < budget && fp > squad * abortFraction) {
			if (fuel < 1f) break;
			if (bar ? ThreatRazing.razeable(market) <= 0 : ThreatGroundFronts.saturationDone(market, fp, downGoal)) break;
			float days = ThreatGroundFronts.SIEGE_FIRST_SLICE_DAYS;
			if (bar && perFP > 0f) {
				float pour = Math.min(ThreatRazing.fuelToDestroyThrough(market), fuel);
				days = Math.min(days, Math.max(1f, (float) Math.ceil(pour / (perFP * fp))));
			}
			// one frame: nothing runs down between steps; the stats recomputed
			// after each, so the next step meets the defence this one left
			float[] out = ThreatGroundFronts.saturationSlice(fp, market, days, fuel, false, false, -1f,
					razerFactionId, reason);
			fp = Math.max(0f, fp - out[0]);
			if (fuel < Float.MAX_VALUE) fuel = Math.max(0f, fuel - out[1]);
			elapsed += days;
			if (out[3] > 0f) {
				result[2] = 1f;
				break;
			}
			ThreatGroundFronts.syncSiegeState(market);
			market.reapplyIndustries();
		}
		if (result[2] <= 0f) {
			ThreatGroundFronts.syncSiegeState(market);
			market.reapplyIndustries();
		}
		result[0] = Math.max(0f, start - (squad - fp));
		result[1] = fuel;
		ThreatIncConfig.log("Abstract razing of " + name + " by " + razerFactionId + ": " + (int) elapsed
				+ " d, " + (int) start + " -> " + (int) result[0] + " FP"
				+ (bar ? "" : ", a squadron of " + (int) squad + " bombing")
				+ (fuel < Float.MAX_VALUE ? ", " + (int) fuel + " fuel left" : "")
				+ (result[2] > 0f ? ", destroyed" : ""));
		return result;
	}

	/**
	 * An expedition that never spawned (vanilla autoresolve) runs its whole
	 * siege of a world in one go ({@link ThreatGroundFronts#abstractSiege}),
	 * its allotted strength less route damage standing in for the fleets and
	 * its ordnance paying for each day: what that does not burn stays aboard
	 * for the next world. Never in a daily siege: it ran the siege day by day
	 * ({@link #dailyDay}) and marked the world before its passes.
	 */
	protected void abstractSiege(MarketAPI market) {
		if (dailySiege) return;
		if (siegeResolved == null) siegeResolved = new java.util.HashSet<String>();
		if (market == null || !siegeResolved.add(market.getId())) return;
		if (ThreatGroundFronts.getFront(market.getId()) != null) return;
		float start = abstractAllotment();
		float[] out = ThreatGroundFronts.abstractSiege(market, start, abstractTroops(market),
				groupAbortsMissionFPFraction, ourFactionId(), ordnanceLeft());
		float left = out[0];
		if (paysOrdnance) ordnance = Math.max(0f, out[1]);
		abstractLeft = left;
		// the batteries' toll comes off what the expedition carries
		if (start > 0f && left < start) {
			float keep = Math.max(0f, left / start);
			marinesAllotted *= keep;
			armamentsAllotted *= keep;
		}
	}

	// ---- the daily siege (docs/ground-war-code-paths.md section 8) ----
	//
	// A siege expedition the player is not near - an NPC's, and one the player
	// commissioned or sent, which never calls off (as live: breaksOff) - runs
	// its siege a day at a time (the user's decision 2026-10-01), on its payload segment's own
	// clock, world by world: each day it weighs the fleets hostile to it over
	// the world and goes home outmatched, fights a day, and bombards a day
	// while the orbit is its own - so swarms sent in reply reach a siege that
	// is still running. The landing is vanilla's passes, as the one-frame
	// resolution delivers them. Route damage is its one ledger: fights,
	// batteries and a razing's toll are booked there, never off the cargo.
	// Knob: abstractSiegeDaily. ThreatStrikeFGI keeps the one-frame path.

	/** The daily siege has this expedition's payload. Set once, never cleared; false on an older save. */
	protected boolean dailySiege;
	/** The swarm had this siege in sight when it came down (takeDaily): the system's swarms on their way fight it from the first day. */
	protected boolean seenComing;
	/** Whole days of the payload segment the daily siege has run. */
	protected int abstractDays;
	/** Market id of the world the daily siege is over; null between worlds. */
	protected String abstractWorld;
	/** Siege days spent on that world so far: days the orbit was contested and days it bombarded. */
	protected int abstractWorldDays;
	/** Abstract fleet points when that world's siege began, and its days of fighting: its summary line. */
	protected float abstractWorldFP;
	protected int abstractWorldFights;
	/** Days that world's siege has waited for its play's hunts to come up (dailyDay); at most HUNT_WAIT_DAYS. */
	protected int abstractWorldWaits;
	/** Days a daily siege outweighed alone waits for its play's hunts in the system to reach the world. */
	protected static final int HUNT_WAIT_DAYS = 3;
	/** Siege days one frame catches up at most. */
	protected static final int DAILY_CATCH_UP = 3;

	/**
	 * Runs the siege days the payload segment owes. An unspawned NPC siege is
	 * taken the first frame its route is over the target ({@link #takeDaily});
	 * siege day k then runs once the segment has run k whole days, at most
	 * DAILY_CATCH_UP in a frame. Nothing once the fleets are real: their
	 * stages take it up (SiegeRaidAction.dailyStages).
	 */
	protected void advanceDaily() {
		if (isSpawnedFleets() || isEnding() || isEnded() || isAborted()) return;
		RouteData route = getRoute();
		RouteSegment seg = route != null ? route.getCurrent() : null;
		if (seg == null || seg.custom == null || seg.custom != raidAction) return;
		if (!(raidAction instanceof SiegeRaidAction)) return;
		SiegeRaidAction action = (SiegeRaidAction) raidAction;
		if (action.isActionFinished()) return;
		if (!dailySiege) {
			// a razing-only expedition keeps vanilla's window (razeRun)
			if (!ThreatIncConfig.abstractSiegeDaily() || razesAll() || getFaction() == null
					|| abstractFull() <= 0f) return;
			takeDaily(action, seg);
		}
		int owed = Math.min((int) Math.floor(seg.elapsed) - abstractDays, DAILY_CATCH_UP);
		for (int i = 0; i < owed; i++) {
			abstractDays++;
			if (!dailyDay(action, seg)) return;
		}
	}

	/**
	 * Takes the payload for the daily siege, counting from the whole day the
	 * segment is at - an expedition in flight when an older save loads never
	 * catches up the days already past - and widens the segment once to a
	 * window every world's siege fits in, so vanilla's segment end never comes
	 * first.
	 */
	protected void takeDaily(SiegeRaidAction action, RouteSegment seg) {
		dailySiege = true;
		abstractDays = (int) Math.floor(seg.elapsed);
		termElapsed = seg.elapsed;
		int worlds = dailyWorlds(action).size();
		// an Attack's term is the whole stay; an NPC siege's is a stay a world
		float window = orbitTermDays > 0f ? Math.max(abstractDays, orbitTermDays) + 10f
				: abstractDays + Math.max(1, worlds) * (orbitDays() + 10f);
		if (seg.daysMax < window) seg.daysMax = window;
		// seen before it came down - the picket, a scout, a swarm on its road: the system's
		// swarms meet it as one (ThreatPosture.defenders); without the swarm's fog, always
		seenComing = !ThreatSwarmIntel.enabled() || ThreatSwarmIntel.inSight(ThreatSwarmIntel.siegeKey(this));
		ThreatIncConfig.log("Daily siege takes over " + whereName(action) + " (" + ourFactionId() + "): " + worlds
				+ " world(s), " + (int) abstractAllotment() + " FP, window " + (int) seg.daysMax + " d"
				+ (seenComing ? ", seen coming" : ", unseen"));
		// the hive answers a siege over its world the day it arrives
		ThreatPosture.alarm();
	}

	/** The world this siege is fighting over off-screen today, its fleets unspawned; null otherwise (ThreatPosture.siegesAt). */
	protected String dailyWorldId() {
		return dailySiege && !isSpawnedFleets() ? abstractWorld : null;
	}

	/**
	 * The worlds the daily siege takes in turn: those vanilla's autoresolve
	 * would raid, in its order, the ones it razes first (as the live stages,
	 * SiegeRaidAction.razingFirst).
	 */
	protected List<MarketAPI> dailyWorlds(SiegeRaidAction action) {
		List<MarketAPI> out = new ArrayList<MarketAPI>();
		List<MarketAPI> sieges = new ArrayList<MarketAPI>();
		com.fs.starfarer.api.impl.campaign.intel.group.FGRaidAction.FGRaidParams p = action.getParams();
		if (p == null || p.where == null || getFaction() == null) return out;
		for (MarketAPI market : Misc.getMarketsInLocation(p.where)) {
			if (!p.allowAnyHostileMarket && !p.allowedTargets.contains(market)) continue;
			if (!p.allowNonHostileTargets && !getFaction().isHostileTo(market.getFaction())) continue;
			if (razes(market)) out.add(market);
			else sieges.add(market);
		}
		out.addAll(sieges);
		return out;
	}

	/**
	 * The world the daily siege is over: the one it is at, else the next not
	 * yet done with, its siege begun. A world gone from the economy or from
	 * the Threat is done with, without a pass. Null when none is left.
	 */
	protected MarketAPI dailyWorld(SiegeRaidAction action) {
		if (siegeResolved == null) siegeResolved = new java.util.HashSet<String>();
		List<MarketAPI> worlds = dailyWorlds(action);
		if (abstractWorld != null) {
			MarketAPI at = null;
			for (MarketAPI market : worlds) {
				if (abstractWorld.equals(market.getId())) at = market;
			}
			if (at != null && ThreatGroundFronts.isHiveTarget(at)) return at;
			dailySummary(at != null ? at.getName() : abstractWorld, abstractWorldDays, "gone");
			if (abstractWorldDays > 0) markRazed(abstractWorld);
			siegeResolved.add(abstractWorld);
			resetWorld();
		}
		// a bombing raid with the fuel to raze one hive outright takes that hive first (driveDry's focus)
		if (dryRaid()) {
			MarketAPI focus = razeableTarget(dryHives(dailyOpen(action)));
			if (focus != null) worlds.add(0, focus);
		}
		for (MarketAPI market : worlds) {
			if (siegeResolved.contains(market.getId())) continue;
			if (!ThreatGroundFronts.isHiveTarget(market)) {
				siegeResolved.add(market.getId());
				ThreatIncConfig.log("Daily siege of " + market.getName() + ": no longer a hive, passed over");
				continue;
			}
			abstractWorld = market.getId();
			abstractWorldDays = 0;
			abstractWorldFP = abstractAllotment();
			abstractWorldFights = 0;
			return market;
		}
		return null;
	}

	/**
	 * One siege day over the world the daily siege is at: weigh, go home,
	 * fight, then - the orbit its own - land or bombard. False when no more
	 * days should run this frame (it went home, was beaten, or is done).
	 */
	protected boolean dailyDay(SiegeRaidAction action, RouteSegment seg) {
		com.fs.starfarer.api.campaign.FactionAPI faction = getFaction();
		if (seg != null) termElapsed = Math.max(termElapsed, seg.elapsed);
		float frac = groupAbortsMissionFPFraction;
		// past vanilla's abort line some other way: its abort follows this frame
		if (faction == null || 1f - routeDamage() < frac) return false;
		MarketAPI w = dailyWorld(action);
		if (w == null) {
			dailyDone(action, seg);
			return false;
		}
		String ourId = faction.getId();
		boolean razing = razes(w);
		boolean front = ThreatGroundFronts.getFront(w.getId()) != null;
		// a grand fleet stays over a hive until its strata are gone (the user, 2026-10-26): with or without marines
		boolean stays = bombardsDry(w);
		// nothing aboard to land: no siege of it (siegePass's rule), the passes stand down
		if (!razing && !front && !stays && carriesCargo && abstractTroops(w) < ThreatIncConfig.frontMinMarines()) {
			endWorld(action, w, "nothing to land", true);
			return true;
		}
		// weigh: the fleets weighed are the fleets struck
		List<CampaignFleetAPI> hostile = ThreatGroundFronts.hostileFleetsNear(ourId, w);
		float ours = abstractAllotment();
		if (ours <= 0f) {
			// nothing left to fight with (an abort line of 0): done
			dailySummary(w.getName(), abstractWorldDays + 1, "beaten");
			siegeResolved.add(w.getId());
			resetWorld();
			dailyDone(action, seg);
			return false;
		}
		// the hive's system defends as one: its spare swarms are sent to the world, and a
		// siege seen coming fights those on their way from its first day (ThreatPosture.rally)
		ThreatPosture.rally(w, ours + friendsNear(w));
		hostile = ThreatPosture.defenders(w, hostile, seenComing);
		float enemy = livePoints(hostile);
		// THE BOMBING RAID off-screen (SiegeRaidAction.driveDry's rule): softening, it bombards no orbit a swarm
		// holds and moves on after SOFTEN_DAYS_PER_WORLD days bombarded; every orbit held, it waits, never fights
		if (stays && dryRaid()) {
			List<MarketAPI> hives = dryHives(dailyOpen(action));
			// the sat bomb run first (raidSatBomb): to the hive with the most industry to take offline, drop, on
			MarketAPI sat = softens(hives) ? satBombTarget(hives, abstractAllotment()) : null;
			if (sat != null) {
				if (sat != w) {
					ThreatIncConfig.log("Bombing raid on " + whereName(action) + ": sat bomb run, " + w.getName() + " -> "
							+ sat.getName() + " (" + ThreatSatBomb.targetNames(sat) + "; " + (int) ordnanceLeft() + " ordnance)");
					abstractWorld = sat.getId();
					abstractWorldDays = 0;
					abstractWorldFP = abstractAllotment();
					abstractWorldFights = 0;
					abstractWorldWaits = 0;
					return true;
				}
				if (enemy <= 0f && raidSatBomb(w, abstractAllotment(), whereName(action))) {
					abstractWorldDays++;
					return true;
				}
			}
			if (softens(hives) && (enemy > 0f || abstractWorldDays >= SOFTEN_DAYS_PER_WORLD)) {
				MarketAPI next = softenNextDaily(hives, w);
				if (next != null) {
					ThreatIncConfig.log("Bombing raid on " + whereName(action) + ": softening, " + w.getName() + " ("
							+ (enemy > 0f ? (int) enemy + " FP hold the orbit" : abstractWorldDays + " d bombarded") + ") -> "
							+ next.getName() + "; " + (int) ordnanceLeft() + " ordnance, the cheapest razing "
							+ (int) cheapestRaze(hives));
					abstractWorld = next.getId();
					abstractWorldDays = 0;
					abstractWorldFP = abstractAllotment();
					abstractWorldFights = 0;
					abstractWorldWaits = 0;
					return true;
				}
				if (enemy > 0f) {
					ThreatIncConfig.logQuiet(dailyKey(w), "Bombing raid on " + whereName(action)
							+ ": every orbit held, waits over " + w.getName() + " (" + (int) enemy + " FP)");
					return true;
				}
			}
		}
		// go home outmatched, as the live commander does (breaksOff); a front down holds it
		float ratio = ThreatIncConfig.siegeBreakOffRatio();
		if (ratio > 0f && !playerCommissioned && !faction.isPlayerFaction()
				&& threatinc.rules.BattleRules.callsOff(enemy, ours, friendsNear(w), ratio) && !holdsAFront()) {
			ThreatIncConfig.log("Daily siege of " + w.getName() + " called off: " + (int) enemy + " FP against "
					+ (int) ours + " + " + (int) friendsNear(w) + " of its hunts in the system");
			dailySummary(w.getName(), abstractWorldDays + 1, "called off");
			siegeResolved.add(w.getId());
			resetWorld();
			callOff(w, enemy, ours, abstractFull());
			return false;
		}
		// the play's hunts at the world fight beside it (war-council.md 4.1: the hunt forces
		// fight for the orbits and the siege comes with them); pd4a's 2,650 FP siege fought
		// 3,805 alone with 3,213 FP of its hunts in the system
		List<CampaignFleetAPI> friends = playId != null ? ThreatSoftening.playFleetsNear(playId, w)
				: new ArrayList<CampaignFleetAPI>();
		float allies = livePoints(friends);
		if (enemy > 0f && ratio > 0f && enemy >= (ours + allies) * ratio && friendsNear(w) > allies
				&& abstractWorldWaits < HUNT_WAIT_DAYS) {
			// outweighed without the hunts still on their way in: wait for them a day or three
			abstractWorldWaits++;
			ThreatIncConfig.logQuiet(dailyKey(w), "Daily siege of " + w.getName() + " waits for its hunts, day "
					+ abstractWorldWaits + ": " + (int) enemy + " FP against " + (int) ours + " + " + (int) allies);
			return true;
		}
		if (enemy > 0f) {
			// a day of exchange, both strengths as the day began; the hunts there pay the same share
			float mine = ours + allies;
			float share = threatinc.rules.BattleRules.dayShare(mine, enemy);
			addRouteLoss(share);
			ThreatAbstractBattle.foughtDay(faction, w, hostile, mine, enemy, ours * share, friends, share);
			abstractWorldFights++;
			if (1f - routeDamage() < frac) {
				dailySummary(w.getName(), abstractWorldDays + 1, "beaten");
				siegeResolved.add(w.getId());
				resetWorld();
				return false;
			}
			// contested, weighed here: orbitHeld counts an abstract besieger as nothing
			float left = livePoints(hostile);
			float now = abstractAllotment() + livePoints(friends);
			if (threatinc.rules.BattleRules.orbitContested(left, now, ThreatIncConfig.orbitContestFraction())) {
				if (worldDaysUp()) {
					endWorld(action, w, "held", false);
					return true;
				}
				abstractWorldDays++;
				ThreatIncConfig.logQuiet(dailyKey(w), "Daily siege of " + w.getName() + ", day " + abstractWorldDays
						+ ": the orbit is contested, " + (int) left + " FP against " + (int) now);
				return true;
			}
		}
		if (razing) {
			endWorld(action, w, "razing", true);
			return true;
		}
		if (front && !stays) {
			endWorld(action, w, "front", true);
			return true;
		}
		float fp = abstractAllotment();
		// the sat bomb first, once a hive (satBombFirst): the day's stroke
		if (ThreatGroundFronts.strataTarget(w) && satBombFirst(w, fp)) {
			abstractWorldDays++;
			if (stays) stayWindow(seg);
			return true;
		}
		String why;
		if ((!stays || !grandFleet) && worldDaysUp()) { // a commission keeps its Days term; a grand fleet stays till the hive is gone
			why = "days";
		} else if (ThreatGroundFronts.gunsWouldBreak(w, fp, abstractFull(), frac)) {
			why = "guns";
		} else {
			float[] out = ThreatGroundFronts.abstractSiegeStep(w, fp, abstractTroops(w), abstractFull() * frac, ourId,
					ordnanceLeft(), 1f, true);
			int verdict = (int) out[3];
			if (verdict == ThreatGroundFronts.SIEGE_STEP_SLICED) {
				if (fp > 0f && out[0] < fp) addRouteLoss(1f - out[0] / fp);
				if (paysOrdnance) ordnance = Math.max(0f, out[1]);
				abstractWorldDays++;
				noteBombed(w);
				ThreatIncConfig.logQuiet(dailyKey(w), "Daily siege of " + w.getName() + ", day " + abstractWorldDays
						+ ": bombarded, " + (int) fp + " -> " + (int) abstractAllotment() + " FP"
						+ (paysOrdnance ? ", " + (int) ordnance + " ordnance left" : ""));
				if (stays) stayWindow(seg);
				return true;
			}
			if (verdict == ThreatGroundFronts.SIEGE_STEP_GUNS) why = "guns";
			else if (verdict == ThreatGroundFronts.SIEGE_STEP_DRY
					|| ThreatGroundFronts.bombardDaysFor(w, ordnanceLeft(), fp) < 0.5f) why = "dry";
			else why = "ready";
		}
		// the grand fleet's stay: it lands what it carries when the landing is ready (or the guns leave no
		// better day), keeps the world as its daily world, bombards while the ordnance lasts and holds the
		// orbit over its front when orbit can do no more; dry, it lands what it carries and holds the orbit over
		// its front all the same (the user, 2026-10-27: "they can still land marines and defend the orbit") - only
		// a hive it can neither bomb nor land on, with no front to cover, ends its stay
		if (stays) {
			boolean troops = abstractTroops(w) >= ThreatIncConfig.frontMinMarines();
			// dry with nothing it can land - no marines aboard, or a landing the rule refuses (waitsInOrbit: not ready,
			// or too few to hold) - and no front to cover: the leg moves on (hw289, 2026-10-27: a fleet re-tried a
			// refused landing every day of its stay, "landed (dry), stays, no front" x161)
			if ("dry".equals(why) && !front && (!troops || waitsInOrbit(w))) {
				endWorld(action, w, "dry, nothing it can land", false);
				return true;
			}
			if (!troops && !front) {
				endWorld(action, w, why, false);
				return true;
			}
			if (troops) {
				landStaying(action, w, why);
				// dry and the pass refused the landing (the beachhead test - "Siege pass at X: no landing"): nothing more
				// it can do here, the leg moves on (hw290, 2026-10-27: Diti re-tried a refused landing x106)
				if ("dry".equals(why) && !front && !ownFrontOn(w, ourId)) {
					endWorld(action, w, "dry, landing refused", false);
					return true;
				}
			} else {
				ThreatIncConfig.logQuiet(dailyKey(w), "Daily siege of " + w.getName() + ", day " + (abstractWorldDays + 1)
						+ ": holds the orbit over its front (" + why + ")");
			}
			abstractWorldDays++;
			stayWindow(seg);
			return true;
		}
		// an Attack with no marines and no fuel past the passage is a blockade (phase D): it holds the
		// orbit its stay rather than landing nothing and sailing home
		if ("dry".equals(why) && abstractTroops(w) <= 0f && ThreatGroundFronts.strataTarget(w)
				&& !worldDaysUp()) {
			abstractWorldDays++;
			ThreatIncConfig.logQuiet(dailyKey(w), "Daily siege of " + w.getName() + ", day " + abstractWorldDays
					+ ": blockading - nothing to bomb with, no marines to land");
			return true;
		}
		endWorld(action, w, why, true);
		return true;
	}

	/** A staying grand fleet's landing: vanilla's passes over the world as {@link #endWorld} delivers them, the world kept as the daily world. */
	protected void landStaying(SiegeRaidAction action, MarketAPI w, String why) {
		if (siegeResolved == null) siegeResolved = new java.util.HashSet<String>();
		siegeResolved.add(w.getId());
		int n = Math.max(1, action.getParams() != null ? action.getParams().raidsPerColony : 1);
		for (int i = 0; i < n && !isEnding() && !isEnded() && !isAborted(); i++) {
			action.performRaid(null, w);
		}
		String ourId = ourFactionId();
		ThreatIncConfig.log("Daily siege of " + w.getName() + ", day " + (abstractWorldDays + 1) + ": landed (" + why
				+ "), stays" + (ourId != null && ownFrontOn(w, ourId) ? "" : ", no front"));
	}

	/** A staying grand fleet's segment never closes under it: its window is kept 30 days ahead. */
	protected void stayWindow(RouteSegment seg) {
		if (seg != null && seg.daysMax < seg.elapsed + 30f) seg.daysMax = seg.elapsed + 30f;
	}

	/**
	 * Ends the daily siege of a world. With {@code passes}, vanilla's passes
	 * over it as its autoresolve delivers them - the landing, a standing
	 * front's reinforcement, a razing's one go ({@link #abstractRaze}) - the
	 * world marked as sieged first, so the landing gate reads its orbit as
	 * done ({@link #orbitDoneHere}) and abstractSiege adds nothing; a razing
	 * marks itself. Done with either way: the next day takes the next world.
	 */
	protected void endWorld(SiegeRaidAction action, MarketAPI w, String why, boolean passes) {
		if (siegeResolved == null) siegeResolved = new java.util.HashSet<String>();
		boolean razing = razes(w);
		if (!razing) siegeResolved.add(w.getId());
		abstractLeft = abstractAllotment();
		int days = abstractWorldDays + 1;
		if (passes) {
			int n = Math.max(1, action.getParams() != null ? action.getParams().raidsPerColony : 1);
			for (int i = 0; i < n && !isEnding() && !isEnded() && !isAborted(); i++) {
				action.performRaid(null, w);
			}
		}
		siegeResolved.add(w.getId());
		String said = why;
		if (razing) {
			said = "razing" + (w.isInEconomy() ? "" : ", destroyed");
		} else if ("days".equals(why) || "dry".equals(why) || "ready".equals(why) || "guns".equals(why)) {
			String ourId = ourFactionId();
			said = ("guns".equals(why) ? "guns" : "landed (" + why + ")")
					+ (ourId != null && ownFrontOn(w, ourId) ? "" : ", no front");
		}
		dailySummary(w.getName(), days, said);
		resetWorld();
	}

	/** Every world done with: the payload ends, and the route turns for home. */
	protected void dailyDone(SiegeRaidAction action, RouteSegment seg) {
		action.setActionFinished(true);
		seg.daysMax = Math.min(seg.daysMax, seg.elapsed + 0.1f);
		ThreatIncConfig.log("Daily siege of " + whereName(action) + " done (" + ourFactionId() + "): "
				+ (int) abstractAllotment() + " FP turn for home after " + abstractDays + " d");
	}

	/**
	 * Vanilla's autoresolve, for a siege the daily siege has taken - from any
	 * of its entries: the arrival, the segment's end, the live action's late
	 * one, and with it vanilla's damage loop. Nothing is weighed or charged
	 * again. The fleets real, their stages run it out. Still abstract and
	 * unfinished, the window has closed on it (only if something cut the
	 * segment short): the payload ends where it is.
	 */
	protected void dailyAutoresolve(SiegeRaidAction action) {
		if (action.isActionFinished() || isSpawnedFleets()) return;
		if (abstractWorld != null) {
			MarketAPI w = Global.getSector().getEconomy().getMarket(abstractWorld);
			dailySummary(w != null ? w.getName() : abstractWorld, abstractWorldDays, "window closed");
			if (siegeResolved == null) siegeResolved = new java.util.HashSet<String>();
			siegeResolved.add(abstractWorld);
			resetWorld();
		}
		ThreatIncConfig.log("Daily siege window closed over " + whereName(action) + " (" + ourFactionId() + ") after "
				+ abstractDays + " d");
		action.setActionFinished(true);
	}

	/** The one line a world's daily siege ends with. */
	protected void dailySummary(String name, int days, String outcome) {
		journal("Siege of " + name + ": " + days + " days, " + Misc.getWithDGS((int) abstractWorldFP) + " to "
				+ Misc.getWithDGS((int) abstractAllotment()) + " fleet points, " + abstractWorldFights + " days of fighting, " + outcome + ".");
		ThreatIncConfig.log("Daily siege of " + name + ": " + days + " d, " + (int) abstractWorldFP + " -> "
				+ (int) abstractAllotment() + " FP, " + abstractWorldFights + " fight days, " + outcome);
	}

	protected void resetWorld() {
		abstractWorld = null;
		abstractWorldDays = 0;
		abstractWorldFP = 0f;
		abstractWorldFights = 0;
		abstractWorldWaits = 0;
	}

	protected String dailyKey(MarketAPI w) {
		return "dailysiege:" + ourFactionId() + ":" + w.getId();
	}

	protected static String whereName(SiegeRaidAction action) {
		return action.getParams() != null && action.getParams().where != null
				? action.getParams().where.getName() : "?";
	}

	/** Fleet points of the fleets in the list still alive. */
	protected static float livePoints(List<CampaignFleetAPI> fleets) {
		float fp = 0f;
		for (CampaignFleetAPI fleet : fleets) {
			if (fleet != null && fleet.isAlive() && !fleet.isExpired()) fp += fleet.getFleetPoints();
		}
		return fp;
	}

	/** Books a loss of {@code share} of the flotilla as route damage, as vanilla's autoresolve does: 1 - (1 - damage)(1 - share). */
	protected void addRouteLoss(float share) {
		if (share <= 0f || getRoute() == null) return;
		OptionalFleetData extra = getRoute().getExtra();
		if (extra == null) return;
		float damage = extra.damage != null ? extra.damage : 0f;
		extra.damage = Math.min(1f, 1f - (1f - damage) * (1f - Math.min(1f, share)));
	}

	/** The ground strength an unspawned expedition would land: its cargo, or vanilla's estimate of its raid strength. */
	protected float abstractTroops(MarketAPI market) {
		float fallback = getParams() != null && getParams().fleetSizes != null
				? IncursionManager.siegeRaidStrEstimate(getParams().fleetSizes) : 0f;
		return combinedRaidStr(market, fallback);
	}

	protected String ourFactionId() {
		return getFaction() != null ? getFaction().getId() : null;
	}

	/**
	 * Whether a pass here should wait rather than spend itself: no front of
	 * ours yet and the world not ready to be landed on. The orbit test is the
	 * one the slices stopped on ({@link #orbitDoneHere}), so a pass a slice let
	 * through is never then turned back here as not ready.
	 */
	protected boolean waitsInOrbit(MarketAPI market) {
		if (!ThreatIncConfig.frontsEnabled() || market == null) return false;
		if (ThreatGroundFronts.getFront(market.getId()) != null) return false;
		return !ThreatGroundFronts.readyToLand(market, abstractTroops(market), ourFactionId(),
				orbitDoneHere(market));
	}

	/**
	 * The expedition's total ground strength against a market: summed over
	 * every live expedition fleet in the same location. Falls back to the
	 * per-fleet figure the caller received when no fleets are spawned (the
	 * autoresolve path, whose strength-derived figure is already whole-
	 * expedition scale).
	 */
	protected float combinedRaidStr(MarketAPI market, float fallback) {
		// cargo-carrying expeditions land the marines they actually brought:
		// aboard the live fleets here, or the (damage-discounted) allotment
		// while the fleets are abstract
		if (carriesCargo) {
			if (!anyFleetLive()) return marinesAllotted * (1f - routeDamage());
			float aboard = 0f;
			for (CampaignFleetAPI fleet : getFleets()) {
				if (fleet == null || !fleet.isAlive() || fleet.isExpired()) continue;
				if (market.getContainingLocation() != null
						&& fleet.getContainingLocation() != market.getContainingLocation()) {
					continue;
				}
				aboard += fleet.getCargo().getMarines();
			}
			return aboard;
		}
		float total = 0f;
		for (CampaignFleetAPI fleet : getFleets()) {
			if (fleet == null || !fleet.isAlive()) continue;
			if (market.getContainingLocation() != null
					&& fleet.getContainingLocation() != market.getContainingLocation()) {
				continue;
			}
			total += MarketCMD.getRaidStr(fleet);
		}
		if (total <= 0f) return fallback;
		return Math.max(total, fallback);
	}

	/** Raid value of a world's Fabrication Core: the kill, always the top prize. */
	public static final float RAID_VALUE_CORE = 100f;
	/** Raid value of its Swarm Nexus: silences garrison regrowth and staging. */
	public static final float RAID_VALUE_NEXUS = 60f;
	/** Raid value of its port, per growth input the world ships in (the trickle rule starves it). */
	public static final float RAID_VALUE_PORT_PER_IMPORT = 12f;

	/**
	 * What one unit of hive-wide availability of each commodity is worth
	 * taking away. Fuel is reach and hulls are garrisons; metals feed the
	 * forges; the raw inputs sit further up the chain.
	 */
	protected static float raidWeight(String commodityId) {
		if (Commodities.FUEL.equals(commodityId) || Commodities.SHIPS.equals(commodityId)) return 6f;
		if (Commodities.METALS.equals(commodityId) || Commodities.RARE_METALS.equals(commodityId)) return 4f;
		if (Commodities.HEAVY_MACHINERY.equals(commodityId)) return 2f;
		return 3f; // ore, rare ore, volatiles
	}

	/**
	 * The industry whose disruption takes the most from the hive, scored on
	 * this world right now - the same reasoning the mission board applies:
	 *
	 * <ul>
	 * <li>Fabrication Core: the kill (RAID_VALUE_CORE). Swarm Nexus: the
	 * garrison and staging (RAID_VALUE_NEXUS).</li>
	 * <li>Port: worth what the world ships in - each growth input it demands
	 * but does not make (RAID_VALUE_PORT_PER_IMPORT), since a disrupted port
	 * cuts shipping to a trickle. High on a forge world importing its metals,
	 * nothing on a self-sufficient mine.</li>
	 * <li>Economy industries: worth what they take from the hive. Availability
	 * is best-single-source, so a mine, refinery, fuel plant or forge only
	 * matters when THIS world is the hive's largest producer of something
	 * another hive world wants: value = weight x the gap to the second-best
	 * producer, doubled when there is no second. One of ten equal mines scores
	 * zero and is left alone; the only fuel plant, or the one big one, is hunted
	 * - which is exactly what the hive's redundancy is there to blunt.</li>
	 * </ul>
	 *
	 * Anything already carrying fresh disruption is skipped, so damage spreads
	 * across the world's organs instead of stacking on one; when every
	 * candidate is down, the one closest to recovering is hit again.
	 */
	protected Industry pickRaidTarget(MarketAPI market) {
		Industry best = null;
		float bestScore = -1f;
		Industry soonest = null;
		for (Industry ind : market.getIndustries()) {
			float score = raidValue(market, ind);
			if (score <= 0f) continue;
			if (ind.getDisruptedDays() >= 1f) {
				if (soonest == null || ind.getDisruptedDays() < soonest.getDisruptedDays()) soonest = ind;
				continue;
			}
			if (score > bestScore) {
				bestScore = score;
				best = ind;
			}
		}
		return best != null ? best : soonest;
	}

	/** This industry's raid value on this world, 0 for anything not worth a landing. */
	protected float raidValue(MarketAPI market, Industry ind) {
		if (ind == null || ind.isBuilding()) return 0f;
		String id = ind.getId();
		if (ThreatColonyManager.FABRICATION_CORE.equals(id)) return RAID_VALUE_CORE;
		if (ThreatColonyManager.SWARM_NEXUS.equals(id)) return RAID_VALUE_NEXUS;
		if (Industries.SPACEPORT.equals(id) || Industries.MEGAPORT.equals(id)) {
			int imports = 0;
			for (String input : ThreatColonyManager.growthInputs()) {
				CommodityOnMarketAPI com = market.getCommodityData(input);
				if (com != null && com.getMaxDemand() > 0 && com.getMaxSupply() <= 0) imports++;
			}
			return imports * RAID_VALUE_PORT_PER_IMPORT;
		}
		// economy industries: what the hive loses when this world's output drops out
		float value = 0f;
		for (MutableCommodityQuantity q : ind.getAllSupply()) {
			int made = q.getQuantity().getModifiedInt();
			if (made <= 0) continue;
			String c = q.getCommodityId();
			int secondBest = 0;
			boolean wanted = false;
			for (MarketAPI other : ThreatIncData.getAllLiveColonyMarkets()) {
				if (other == market) continue;
				CommodityOnMarketAPI com = other.getCommodityData(c);
				if (com == null) continue;
				if (com.getMaxDemand() > 0) wanted = true;
				secondBest = Math.max(secondBest, com.getMaxSupply());
			}
			if (!wanted || secondBest >= made) continue;
			float gap = secondBest > 0 ? made - secondBest : made * 2f;
			value += raidWeight(c) * gap;
		}
		return value;
	}

	/**
	 * Casualty ESTIMATE for the after-action report - NPC ground actions are
	 * abstract (no marines are actually simulated), so this mirrors the shape
	 * of the player-side loss math: committed strength, raid effectiveness
	 * against the hive's defenses, hazard, and the hive counter-swarm
	 * multiplier.
	 */
	protected int estimateMarineLosses(MarketAPI market, float raidStr, boolean success) {
		float marines = raidStr * 3f; // marine-equivalents behind this ground strength
		float eff = MarketCMD.getRaidEffectiveness(market, raidStr);
		float frac = 0.16f * Math.max(1f, market.getHazardValue())
				* ThreatIncConfig.hiveMarineLossMult();
		frac *= 1.5f - Math.min(1f, eff); // harder fights bleed more
		if (!success) frac *= 0.5f; // repulsed at the perimeter, not in the depths
		if (frac > 0.8f) frac = 0.8f;
		if (frac < 0f) frac = 0f;
		return Math.round(marines * frac);
	}

	/**
	 * The sitrep goes out the moment the siege operations finish - when the
	 * payload action completes and the fleets turn for home - not when they
	 * arrive weeks later. Posted on return, every clock it described had run
	 * out before anyone read it ("disrupted ~15 days" beside a colony that
	 * was already nominal again). An expedition aborted or destroyed before
	 * finishing still reports from notifyEnding.
	 */
	@Override
	protected void notifyActionFinished(com.fs.starfarer.api.impl.campaign.intel.group.FGAction action) {
		super.notifyActionFinished(action);
		// a grand fleet's leg is done when its action is, razed or not (gf4: a target dead before arrival left vanilla's
		// success at 0, "failed", and the leg sailed home credited nothing instead of hopping)
		// a bombing raid done is a bombing raid going home (the user, 2026-12-11, its fleets still chasing Defense
		// Swarms after the fuel was spent: "they were there to bomb and leave"): vanilla's trip home takes the
		// blinkers off every fleet in a system where one is fighting, so they go home blind to other fleets
		if (action != null && action == raidAction && doctrinal() && carriesCargo
				&& marinesAboard() < ThreatIncConfig.frontMinMarines()) {
			for (CampaignFleetAPI fleet : getFleets()) {
				if (fleet == null || !fleet.isAlive()) continue;
				com.fs.starfarer.api.campaign.rules.MemoryAPI mem = fleet.getMemoryWithoutUpdate();
				mem.unset(MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE);
				mem.unset(MemFlags.MEMORY_KEY_ALLOW_LONG_PURSUIT);
				mem.set(MemFlags.FLEET_IGNORES_OTHER_FLEETS, true, DRY_HOME_BLINKER_DAYS);
				mem.set(MemFlags.MEMORY_KEY_FLEET_DO_NOT_GET_SIDETRACKED, true, DRY_HOME_BLINKER_DAYS);
			}
			ThreatIncConfig.log("Bombing raid done: " + getFleets().size() + " fleet(s) home, "
					+ (bombedAny() ? "succeeded" : "nothing bombarded"));
		}
		if (action != null && action == raidAction && !isAborted() && (grandFleet || !isFailed())) {
			postSiegeReport();
			// a grand fleet done with its system sails on to the next (ThreatGrandFleets.legDone) or home
			if (grandFleet && !hopped) ThreatGrandFleets.legDone(this, false);
		}
	}

	@Override
	protected void notifyEnding() {
		super.notifyEnding();
		postSiegeReport();
		// a grand fleet's leg that hopped handed everything aboard to the next leg: nothing to settle or refund
		if (hopped) return;
		float keep = survivingFraction();
		settleUnplaced();
		refundOnReturn();
		if (grandFleet || navy) ThreatGrandFleets.ended(this, keep);
	}

	/** Posts the after-action sitrep once, however the expedition ended. */
	protected void postSiegeReport() {
		if (reportPosted) return;
		reportPosted = true;

		String outcome;
		if (isAborted()) {
			outcome = "aborted";
		} else if (isFailed() && !grandFleet) {
			outcome = "destroyed";
		} else {
			outcome = "completed";
		}

		String systemName = params != null && params.raidParams != null
				&& params.raidParams.where != null
				? params.raidParams.where.getNameWithLowercaseType() : "an infested system";

		journal("destroyed".equals(outcome) ? "Destroyed in the " + systemName + "."
				: "aborted".equals(outcome) ? "Stood down." : "Operations complete.");
		ThreatSiegeReportIntel report = new ThreatSiegeReportIntel(
				getFaction() != null ? getFaction().getId() : null, systemName,
				new ArrayList<SiegeActionRecord>(siegeActions), outcome);
		// the same list: what its fleets meet on the way home still reaches the sitrep
		report.journal = journal;
		// an AI siege's sitrep is listed, not announced (ThreatNotice.fleetOp)
		Global.getSector().getIntelManager().addIntel(report, !opActor().isPlayerFaction());
		ThreatIncConfig.log("Siege expedition " + outcome + " (" + siegeActions.size()
				+ " ground actions) - sitrep posted.");
		if (isAborted()) {
			// vanilla aborts without a word: the state it found (run gf2's silent hop aborts)
			RouteData r = getRoute();
			RouteSegment cur = r != null ? r.getCurrent() : null;
			String seg = cur == null ? "no segment" : cur.custom == null ? "a plain segment"
					: cur.custom.getClass().getSimpleName() + (actions.contains(cur.custom) ? "" : " (not among its actions)");
			ThreatIncConfig.log("Expedition abort state: " + seg + ", " + actions.size() + " actions left, "
					+ (isSpawnedFleets() ? "fleets live" : "abstract") + ", route damage " + (int) (routeDamage() * 100f)
					+ "%, daily siege " + (dailySiege ? "on, day " + abstractDays : "off")
					+ (grandFleet ? ", grand fleet leg " + grandLeg : ""));
		}
	}
}
