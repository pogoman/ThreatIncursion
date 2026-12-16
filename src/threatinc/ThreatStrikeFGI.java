package threatinc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.ids.Stats;
import com.fs.starfarer.api.impl.campaign.fleets.RouteManager;
import com.fs.starfarer.api.impl.campaign.intel.group.FGAction;
import com.fs.starfarer.api.impl.campaign.intel.group.FGRaidAction;
import com.fs.starfarer.api.impl.campaign.intel.group.GenericRaidFGI;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.MarketCMD.BombardType;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.CountingMap;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.api.impl.combat.threat.DisposableThreatFleetManager;
import com.fs.starfarer.api.impl.combat.threat.DisposableThreatFleetManager.FabricatorEscortStrength;

/**
 * A raid fleet-group whose fleets are authentic Threat swarms (built via the
 * vanilla threat fleet factory) instead of doctrine-generated faction fleets.
 * The base class handles travel, raid actions, and defeat/abort reporting.
 */
public class ThreatStrikeFGI extends GenericRaidFGI {

	public ThreatStrikeFGI(GenericRaidParams params) {
		super(params);
		hideOrigin();
		undetected = ThreatIncConfig.strikeDetection() && !ThreatIncConfig.debugMode();
	}

	/**
	 * Nobody has seen this strike yet (docs/frontlines.md, "Strike warning"):
	 * the intel stays hidden - no entry, no updates, no board row - until a
	 * fleet of it is spotted (IncursionManager.detectStrikes). Negative so a
	 * strike from an older save, which never had the field, stays visible.
	 */
	protected boolean undetected = false;

	/**
	 * What the strike was sized for (the defence expected at its target, IncursionManager.sendStrike) and
	 * the most that opposed it in its target system while it was there, sampled daily (advanceImpl):
	 * reported to the swarm's intel when it ends (ThreatSwarmIntel.noteMet), so the next strike at the
	 * faction is sized for what its worlds answer with, not the day's patrols alone.
	 */
	protected float expectedFP = 0f, metFP = 0f, metSampleDay = -1f;
	// a flag, not a -1 day: the clock's day can be negative (the second sector's reads -642,000), and every strike of
	// hw42-49 reported "no read" for it
	protected boolean metRead = false;
	protected String expectedFactionId, expectedMarketId;
	protected boolean metReported = false;

	public void setExpected(float fp, MarketAPI target) {
		expectedFP = fp;
		expectedFactionId = target != null ? target.getFactionId() : null;
		expectedMarketId = target != null ? target.getId() : null;
	}

	/** Once a day while in the target system: the hostile strength there now, the strike's own fleets aside. */
	protected void sampleMet() {
		if (expectedFP <= 0f || getParams() == null || getParams().raidParams.where == null) return;
		float day = ThreatPosture.today();
		if (metRead && day - metSampleDay < 1f) return;
		boolean there = false;
		for (CampaignFleetAPI fleet : getFleets()) {
			if (fleet != null && fleet.getContainingLocation() == getParams().raidParams.where) {
				there = true;
				break;
			}
		}
		// far from the player the strike flies as an abstract route (vanilla spawns fleets only near the player):
		// its place is the route's
		if (!there && !isSpawnedFleets() && getRoute() != null && getRoute().getCurrent() != null) {
			there = getRoute().getCurrent().getCurrentContainingLocation() == getParams().raidParams.where;
		}
		if (!there) return;
		metSampleDay = day;
		metRead = true;
		MarketAPI primary = expectedMarketId != null ? Global.getSector().getEconomy().getMarket(expectedMarketId) : null;
		if (primary == null || primary.getStarSystem() == null) return;
		metFP = Math.max(metFP, IncursionManager.liveTargetDefence(primary, null));
	}

	/** An off-screen fight read the defence: counts as a sample (the fleets never stand in the system). */
	public void noteMet(float defence) {
		if (expectedFP <= 0f) return;
		if (!metRead) {
			metRead = true;
			metSampleDay = ThreatPosture.today();
		}
		metFP = Math.max(metFP, defence);
	}

	/** The strike is over: what it met goes to the swarm's intel, once. */
	protected void reportMet() {
		if (metReported || expectedFP <= 0f) return;
		metReported = true;
		if (expectedFactionId == null || !metRead) {
			ThreatIncConfig.log("Swarm intel: a strike sized for " + (int) expectedFP + " ended with no read of what it met"
					+ (expectedFactionId == null ? " (no faction)" : ""));
			return;
		}
		ThreatSwarmIntel.noteMet(expectedFactionId, expectedFP, metFP);
	}

	public boolean isDetected() {
		return !undetected;
	}

	/** Spotted: the intel appears with vanilla's "new intel" message. */
	public void markDetected(String by) {
		if (!undetected) return;
		undetected = false;
		if (!isEnding() && !isEnded()) {
			// "new" counts from now, not from the unseen launch
			setPlayerVisibleTimestamp(Global.getSector().getClock().getTimestamp());
			Global.getSector().getCampaignUI().addMessage(this,
					com.fs.starfarer.api.campaign.comm.CommMessageAPI.MessageClickAction.INTEL_TAB, this);
		}
		ThreatIncConfig.log("Strike on " + (getParams().raidParams.where != null
				? getParams().raidParams.where.getName() : "?") + " detected by " + by);
	}

	/** Threat news titles in the Threat's colour; ended entries keep vanilla's grey. */
	@Override
	public java.awt.Color getTitleColor(com.fs.starfarer.api.campaign.comm.IntelInfoPlugin.ListInfoMode mode) {
		java.awt.Color c = super.getTitleColor(mode);
		if (isEnded() || Misc.getGrayColor().equals(c)) return c;
		return ThreatNotice.threatColor();
	}

	@Override
	public boolean isHidden() {
		return undetected || super.isHidden();
	}

	/**
	 * Vanilla's colony-threat alarm only when a target is the player's (user,
	 * 2026-10-24): playerTargeted stays true for vanilla's strength checks, and
	 * GenericRaidFGI sounds the alarm on that flag alone.
	 */
	@Override
	public String getCommMessageSound() {
		if (!isSendingUpdate() && !targetsPlayer(getParams())) return getSoundMajorPosting();
		return super.getCommMessageSound();
	}

	/** Whether any world the expedition sails for is the player's. */
	public static boolean targetsPlayer(GenericRaidParams params) {
		if (params == null || params.raidParams == null) return false;
		for (MarketAPI target : params.raidParams.allowedTargets) {
			if (target != null && (target.isPlayerOwned() || target.getFaction().isPlayerFaction())) return true;
		}
		return false;
	}

	/**
	 * Vanilla's return leg reads "returning to <source world>" on the fleets:
	 * under the fog of war that named a hive nobody had found (rc1 review).
	 */
	protected void hideOrigin() {
		if (getReturnAction() != null) getReturnAction().setTravelText("returning to the hive");
	}

	/**
	 * Whether the expedition is still at its staging colony - the pre-launch
	 * planning window plus the fleets mustering in orbit. This is the recall
	 * window (same rule as Commerce Wars enforcement strikes): sabotage the
	 * source while the operation is being fabricated and it is stillborn, but
	 * once the fleets depart the expedition is autonomous - the swarm's
	 * fleets need no home to keep flying.
	 */
	public boolean isPreparing() {
		if (isInPreLaunchDelay()) return true;
		com.fs.starfarer.api.impl.campaign.intel.group.FGAction curr = getCurrentAction();
		return curr != null && PREPARE_ACTION.equals(curr.getId());
	}

	/**
	 * The payload sweeps every eligible world in the target system
	 * (IncursionManager.launchStrike), spending up to
	 * IncursionManager.expeditionPasses passes on each - one a mustered swarm,
	 * and two more: what is aboard bounds what they do. What a pass DOES is {@link #doCustomRaidAction}: the
	 * swarm mirrors the siege it is subjected to - soften, land, reinforce.
	 *
	 * <p>With {@code strikeSaturationEnabled} the bombardment doctrine comes
	 * back instead: {@code raidParams.bombardment} is set, and each pass flies
	 * the bombardment every besieger flies (docs/suppression-balance.md v2) -
	 * a tactical slice for a frontier strike, saturation razing the world level
	 * by level for the rest ({@link #saturationPass}) - never vanilla's instant
	 * bombardment. Every day of it, tactical or saturation, is paid from the
	 * hive's fuel stock (2026-10-01, ThreatFuel.paysOrdnance; it poured
	 * without limit).
	 */
	@Override
	protected GenericPayloadAction createPayloadAction() {
		return new AnnihilationAction(getParams().raidParams, getParams().payloadDays);
	}

	public static class AnnihilationAction
			extends com.fs.starfarer.api.impl.campaign.intel.group.FGRaidAction {
		public AnnihilationAction(FGRaidParams params, float raidDays) {
			super(params, raidDays);
		}

		/**
		 * Autoresolve loops the full pass count blindly; skip passes at a
		 * target that is already dead so the husk isn't re-bombarded.
		 *
		 * The bombardment doctrine's pass is the day's slice by the rules
		 * every besieger flies (docs/suppression-balance.md v2): saturation
		 * razes a world level by level ({@link ThreatStrikeFGI#saturationPass})
		 * and spends no pass until it is gone - or razed as far as saturation
		 * goes, where destroyStoryCritical decides the killing blow as it did
		 * over vanilla's bombardment - then all of them at once, so the stage
		 * moves on; a frontier strike's tactical harassment is one slice a pass
		 * ({@link ThreatStrikeFGI#harassPass}).
		 */
		@Override
		public void performRaid(com.fs.starfarer.api.campaign.CampaignFleetAPI fleet,
				com.fs.starfarer.api.campaign.econ.MarketAPI market) {
			if (market == null || !market.isInEconomy()) return;
			// vanilla's autoresolve in flight: the loss up to this world is on the route before its first pass
			if (fleet == null && resolveLeft != null && intel.getRoute() != null && intel.getRoute().getExtra() != null) {
				Float left = resolveLeft.remove(market.getId());
				if (left != null && left < 1f) {
					resolveSeen = Math.min(1f, 1f - (1f - resolveBase) * left);
					intel.getRoute().getExtra().damage = resolveSeen;
				}
			}
			// an unspawned strike whose every fleet stayed over its landings has nothing left to pass with
			if (fleet == null && intel instanceof ThreatStrikeFGI && ((ThreatStrikeFGI) intel).abstractSpent()) return;

			// a forward base is a station, as vanilla's pirate base is: no
			// landing, no bombardment - the station is the base (2026-09-26)
			if (intel instanceof ThreatStrikeFGI && ThreatFrontlines.isOutpost(market)) {
				ThreatStrikeFGI strike = (ThreatStrikeFGI) intel;
				if (fleet != null) strike.stationPass(market);
				else strike.stationAssault(market);
				return;
			}

			// ground doctrine: no bombardment type is set, so the base class
			// routes the pass to doCustomRaidAction. None of the bombardment
			// guards below apply - a besieged world is meant to survive its
			// passes and be taken on the ground.
			if (getParams().bombardment == null) {
				// the siege of a human colony (2026-09-06): a live fleet over a
				// world not yet ready to be landed on delivers a slice of the
				// orbital siege instead of a pass, spending none; an abstract
				// expedition runs its whole siege in one go first
				if (intel instanceof ThreatStrikeFGI && !Factions.THREAT.equals(market.getFactionId())
						&& !ThreatGroundFronts.isHiveTarget(market)) {
					ThreatStrikeFGI strike = (ThreatStrikeFGI) intel;
					if (fleet != null) {
						if (strike.siegePass(fleet, market)) return;
					} else if (!ThreatIncConfig.strikeGroundFrontsEnabled()
							|| strike.landable(null) >= ThreatIncConfig.frontMinMarines()) {
						// (nothing left to land means no siege either - siegePass's rule)
						strike.abstractSiege(market);
						// vanilla counts the pass before it asks us what to do with
						// it: a world not yet ready to land on waits here, spending nothing
						if (ThreatIncConfig.frontsEnabled()
								&& ThreatGroundFronts.getFront(market.getId()) == null
								&& !ThreatGroundFronts.readyToLand(market, strike.availableLanding(market, null),
										strike.abstractOrbitDone(market))) {
							return;
						}
					}
				}
				super.performRaid(fleet, market);
				return;
			}

			if (!(intel instanceof ThreatStrikeFGI)) {
				super.performRaid(fleet, market);
				return;
			}
			// the swarm does not bombard its own
			if (Factions.THREAT.equals(market.getFactionId())) return;
			ThreatStrikeFGI strike = (ThreatStrikeFGI) intel;
			boolean done = getParams().bombardment == BombardType.SATURATION
					? strike.saturationPass(fleet, market)
					: strike.harassPass(fleet, market);
			if (done) passesSpent(market);
		}

		/**
		 * An off-screen fight costs the defenders too ({@link ThreatAbstractBattle}):
		 * both strengths read before vanilla's half of it, which charges the
		 * strike alone.
		 */
		@Override
		public void autoresolve() {
			// a siege the daily siege has taken is never resolved here, by any of vanilla's entries
			if (intel instanceof ThreatStrikeFGI && ((ThreatStrikeFGI) intel).dailySiege) {
				((ThreatStrikeFGI) intel).dailyAutoresolve(this);
				return;
			}
			ThreatStrikeFGI strike = !isActionFinished() && intel instanceof ThreatStrikeFGI && getParams() != null
					&& getParams().where != null && ThreatAbstractBattle.enabled() ? (ThreatStrikeFGI) intel : null;
			float str = 0f, def = 0f, before = 0f;
			java.util.Set<String> defenders = null;
			if (strike != null) {
				str = ThreatAbstractBattle.attackerStrength(strike.getFaction(), getParams().where, strike.getRoute());
				def = ThreatAbstractBattle.defenderStrength(strike.getFaction(), getParams().where);
				defenders = ThreatAbstractBattle.defenders(strike.getFaction(), getParams().where);
				before = strike.fightingFP();
				strike.noteMet(def);
			}
			planCharges();
			try {
				super.autoresolve();
			} finally {
				settleCharges();
			}
			if (strike != null) {
				ThreatAbstractBattle.fought(strike.getFaction(), getParams().where, str, def,
						before - strike.fightingFP(), "strike", defenders);
			}
		}

		/** A vanilla autoresolve in flight ({@link #planCharges}): the route damage as it began, the share of the strike left when vanilla raids each world, and the damage last written ahead. Null outside one. */
		private transient Float resolveBase;
		private transient Map<String, Float> resolveLeft;
		private transient float resolveSeen;

		/**
		 * THE LOSS BEFORE THE LANDING (2026-12-05): vanilla's autoresolve weighs each world, raids it, and
		 * only after the last world writes the strike's loss to its route - so the fleet a landing leaves
		 * over the world (buildFirst, sized by the route's damage) would stand as if the station and the
		 * patrols had cost it nothing. Vanilla's own loop is replayed here - the same strengths, the same
		 * 0.5 x defence / strength capped at 0.75 - and performRaid puts the loss up to each world on the
		 * route before that world's first pass; {@link #settleCharges} then leaves vanilla's own total in
		 * its place, so nothing is charged twice. An unspawned Threat strike only.
		 */
		protected void planCharges() {
			resolveBase = null;
			resolveLeft = null;
			FGRaidParams p = getParams();
			if (!(intel instanceof ThreatStrikeFGI) || isActionFinished() || intel.isSpawnedFleets()) return;
			if (p == null || p.where == null || intel.getFaction() == null) return;
			if (intel.getRoute() == null || intel.getRoute().getExtra() == null) return;
			RouteManager.OptionalFleetData extra = intel.getRoute().getExtra();
			float str = com.fs.starfarer.api.impl.campaign.command.WarSimScript.getFactionStrength(intel.getFaction(), p.where);
			if (intel.getRoute().isExpired()) str += extra.getStrengthModifiedByDamage();
			float enemy = com.fs.starfarer.api.impl.campaign.command.WarSimScript.getEnemyStrength(
					intel.getFaction(), p.where, ((ThreatStrikeFGI) intel).getParams().playerTargeted);
			float orig = str, mult = 1f;
			Map<String, Float> left = new HashMap<String, Float>();
			for (MarketAPI target : Misc.getMarketsInLocation(p.where)) {
				if (!p.allowAnyHostileMarket && !p.allowedTargets.contains(target)) continue;
				if (!p.allowNonHostileTargets && !intel.getFaction().isHostileTo(target.getFaction())) continue;
				float def = enemy + com.fs.starfarer.api.impl.campaign.command.WarSimScript.getStationStrength(
						target.getFaction(), p.where, target.getPrimaryEntity());
				mult *= 1f - Math.min(0.75f, 0.5f * def / Math.max(str, 1f));
				if (def >= str) continue;
				left.put(target.getId(), mult);
				str = orig * mult;
			}
			resolveBase = extra.damage != null ? extra.damage : 0f;
			resolveSeen = resolveBase;
			resolveLeft = left;
		}

		/** Vanilla's total loss in place of what was written ahead: it multiplied its share left into ours. */
		protected void settleCharges() {
			if (resolveLeft == null || resolveBase == null) return;
			RouteManager.OptionalFleetData extra = intel.getRoute() != null ? intel.getRoute().getExtra() : null;
			if (extra != null && resolveSeen > resolveBase) {
				float wrote = extra.damage != null ? extra.damage : resolveSeen;
				float mult = resolveSeen < 1f ? (1f - wrote) / (1f - resolveSeen) : 0f;
				extra.damage = Math.max(0f, Math.min(1f, 1f - (1f - resolveBase) * mult));
			}
			resolveBase = null;
			resolveLeft = null;
		}

		/**
		 * Every pass the world has left, spent at once, and one bombardment
		 * delivered for vanilla's success fraction: the stage takes the world
		 * as done, a razed one included - vanilla would otherwise hold the
		 * fleets over a decivilized world for the stage's whole duration.
		 */
		protected void passesSpent(MarketAPI market) {
			int left = getParams().raidsPerColony - getRaidCount().getCount(market);
			if (left > 0) getRaidCount().add(market, left);
			bombardCount++;
		}

		/**
		 * The bombardment doctrine's live passes: every fleet of the strike
		 * over the world bombards, its points adding to the others' - vanilla
		 * lets only the biggest fleet in reach deliver its one instant
		 * bombardment. Otherwise vanilla's test, unchanged.
		 */
		@Override
		public boolean canRaid(CampaignFleetAPI fleet, MarketAPI market) {
			FGRaidParams p = getParams();
			if (p == null || p.bombardment == null || fleet == null) return super.canRaid(fleet, market);
			if (market == null || !market.isInEconomy()) return false;
			if (!p.allowedTargets.contains(market) && !p.allowedTargets.isEmpty() && !p.allowAnyHostileMarket) {
				return false;
			}
			if (getRaidCount().getCount(market) >= p.raidsPerColony) return false;
			if (!intel.getFleets().contains(fleet)) return false;
			boolean hostile = market.getFaction().isHostileTo(fleet.getFaction())
					|| Misc.isFleetMadeHostileToFaction(fleet, market.getFaction());
			return (p.allowNonHostileTargets || hostile) && !isActionFinished();
		}

		/**
		 * Under the ground doctrine a pass counts only if it did something -
		 * a held orbit turning every landing back is the swarm failing, not
		 * succeeding. The saturation doctrine keeps vanilla's count.
		 */
		@Override
		public float getSuccessFraction() {
			if (getParams().bombardment != null || !(intel instanceof ThreatStrikeFGI)) {
				return super.getSuccessFraction();
			}
			int totalGoal = Math.max(1, getParams().raidsPerColony
					* Math.max(1, getParams().allowedTargets.size()));
			float achieved = ((ThreatStrikeFGI) intel).effectivePasses;
			return Math.max(0f, Math.min(1f, achieved / totalGoal));
		}

		/**
		 * The siege fights for the orbit (the purge's rule,
		 * ThreatPurgeFGI.SiegeRaidAction): while a defending fleet or station
		 * holds the orbit of a target the swarm has not landed on, the
		 * expedition's fleets at that world hunt instead of idling - and only
		 * there. Everything else about where an expedition fleet may go is
		 * {@link ThreatFleetOrders#siegeLeash}, which runs whatever the
		 * doctrine: a strike that does not fight for the orbit still has to
		 * stay on its target.
		 */
		@Override
		public void directFleets(float amount) {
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
				if (Factions.THREAT.equals(target.getFactionId())) continue;
				live.add(target);
				if (ThreatGroundFronts.getFront(target.getId()) != null) continue;
				if (ThreatGroundFronts.orbitContestedFor(Factions.THREAT, target)) {
					contested.add(target);
				}
			}
			// every doctrine clears the orbit first: a bombardment, as a landing,
			// is flown only over an orbit nothing holds against the swarm
			boolean hunt = ThreatIncConfig.siegeFightsForOrbit();
			for (CampaignFleetAPI fleet : intel.getFleets()) {
				ThreatFleetOrders.siegeLeash(fleet, contested,
						ThreatFleetOrders.anchorWorld(fleet, live), hunt, "Strike");
			}
		}
	}

	// ------------------------------------------------------------------
	// strike doctrine: soften, land, reinforce (docs/ground-war.md)
	// ------------------------------------------------------------------

	/**
	 * Under the ground doctrine every pass runs through
	 * {@link #doCustomRaidAction} - which the base class only calls when no
	 * bombardment type is set. With {@code strikeSaturationEnabled} the
	 * bombardment doctrine's passes (AnnihilationAction.performRaid) take over
	 * and this goes quiet.
	 */
	@Override
	public boolean hasCustomRaidAction() {
		return getParams() != null && getParams().raidParams != null
				&& getParams().raidParams.bombardment == null;
	}

	// ---- the troop pool ----

	/**
	 * SHIPS ARE THE SOLDIERS (the user, 2026-10-25: "where do their troops come
	 * from? ... they should break up their ships so it's actually a tracked
	 * resource that's consumed"). Strike fleets are swarm ships with no marine
	 * cargo: every troop a strike lands is a hull it breaks up at
	 * fabricateTroopsPerFP ({@link #embark}), the flagship and the last hull
	 * spared - so the landing visibly shrinks the fleet that made it, and the
	 * hive paid for every soldier when its ledger paid for the hull.
	 * {@code troopsAboard} is what has been broken up and not yet landed; the
	 * pool {@code strikeTroopsPerPoint} per difficulty point (20 until
	 * 2026-10-25, 0 since) was free troops the hive never paid for and is kept
	 * as a knob only. What a strike can still land is {@link #landable}: the
	 * fragments aboard plus what its hulls could still make. Each world is owed
	 * a landing no smaller than {@code strikeFrontMinTroops} - a small strike
	 * lands fewer worlds, not token forces - and a front takes what it needs
	 * past that (2026-09-29: the even split capped it, and a front short of
	 * holding watched the troops that would save it sail on to the next world).
	 */
	protected float troopsAllotted = 0f;
	protected float troopsAboard = 0f;
	protected boolean poolSet = false;
	/** Troops put ashore per world so far: what of its even share it has had. */
	protected Map<String, Float> landedAt = new HashMap<String, Float>();
	/** Passes that did something - a bombardment, a landing, a reinforcement - for the success fraction. */
	protected int effectivePasses = 0;

	@Override
	protected Object readResolve() {
		super.readResolve();
		hideOrigin();
		if (landedAt == null) landedAt = new HashMap<String, Float>();
		if (siegeAnnounced == null) siegeAnnounced = new HashSet<String>();
		if (siegeResolved == null) siegeResolved = new HashSet<String>();
		return this;
	}

	protected void ensurePool() {
		if (poolSet) return;
		poolSet = true;
		float points = 0f;
		if (getParams() != null && getParams().fleetSizes != null) {
			for (Integer size : getParams().fleetSizes) {
				if (size != null) points += size;
			}
		}
		troopsAllotted = Math.max(0f, points * ThreatIncConfig.strikeTroopsPerPoint());
		troopsAboard = troopsAllotted;
	}

	public float getTroopsAboard() {
		ensurePool();
		return troopsAboard;
	}

	/**
	 * The troops the strike's hulls could still make at fabricateTroopsPerFP:
	 * a live fleet's points less its flagship (spared, as the last hull is), an
	 * unspawned strike's abstract strength. 0 with fabrication off.
	 */
	protected float hullTroops(CampaignFleetAPI fleet) {
		if (!ThreatIncConfig.fabricateEnabled()) return 0f;
		float perFP = Math.max(0.01f, ThreatIncConfig.fabricateTroopsPerFP());
		float spare = fleet != null ? fleet.getFleetPoints() - fleetFlagshipFP(fleet) : abstractStrength();
		return Math.max(0f, spare) * perFP;
	}

	/** What the strike can still put on a world: the fragments aboard and the hulls it could break up. */
	public float landable(CampaignFleetAPI fleet) {
		ensurePool();
		return troopsAboard + hullTroops(fleet);
	}

	/**
	 * The landing an unspawned strike would make on the world now: its share
	 * or the beachhead the world asks, as far as its hulls go.
	 */
	protected float abstractLanding(MarketAPI market) {
		return Math.min(landable(null), Math.max(worldShare(), ThreatGroundFronts.overrunTroops(market)));
	}

	/**
	 * Breaks hulls up until {@code troops} are aboard for a landing of that
	 * many: the shortfall over the fragments already made, at
	 * fabricateTroopsPerFP a point, off a live fleet (smallest first, the
	 * flagship and the last hull spared; the fabrication bank, so the log
	 * reads it as a break-up) or the abstract strength (fabricatedFP). Returns
	 * what was made (0 when enough was aboard), or -1 when the hulls cannot
	 * make it - the strike keeps what it has aboard rather than land short.
	 */
	protected int embark(MarketAPI market, CampaignFleetAPI fleet, int troops, String why) {
		ensurePool();
		int shortfall = troops - Math.round(troopsAboard);
		if (shortfall <= 0) return 0;
		float perFP = Math.max(0.01f, ThreatIncConfig.fabricateTroopsPerFP());
		float fp = shortfall / perFP;
		float spare = fleet != null ? fleet.getFleetPoints() - fleetFlagshipFP(fleet) : abstractStrength();
		if (!ThreatIncConfig.fabricateEnabled() || fp > spare) {
			ThreatIncConfig.log("Strike landing at " + market.getName() + " held back: " + Math.round(troopsAboard)
					+ " troops aboard and " + (int) spare + " FP of hulls cannot make the " + troops + " to land ("
					+ why + ")");
			return -1;
		}
		float removed;
		if (fleet != null) {
			removed = ThreatGroundFronts.applyFleetLosses(fleet, fp, null, ThreatGroundFronts.FABRICATE_BANK_KEY);
			// hull granularity (hw274, 2026-10-25: "broke up 204 FP into 1020 troops, the beachhead needs
			// 1110", then a pass of nothing): the break-up stops at the hull the remainder wanted does not
			// buy, so the landing would wait a pass a few troops short. One more hull, the smallest left; what
			// it makes over the need stays aboard for the reinforcement passes
			if ((int) (removed * perFP) < shortfall && fleet.getFleetData().getNumMembers() > 1) {
				float next = 0f;
				for (FleetMemberAPI m : ThreatGroundFronts.smallestFirst(fleet)) {
					if (m == fleet.getFlagship()) continue;
					next = Math.max(1f, m.getFleetPointCost());
					break;
				}
				if (next > 0f) removed += ThreatGroundFronts.applyFleetLosses(fleet, next, null, ThreatGroundFronts.FABRICATE_BANK_KEY);
			}
			if (removed <= 0f) {
				ThreatIncConfig.logQuiet("embark:" + market.getId(), "Strike landing at " + market.getName()
						+ " held back: nothing left to break up but the flagship (" + why + ")");
				return -1;
			}
			fleet.getMemoryWithoutUpdate().set(ThreatGroundFronts.FABRICATE_FLAG_KEY, true);
		} else {
			fabricatedFP += fp;
			removed = fp;
		}
		int made = (int) (removed * perFP);
		// the fragments join the pool, so a landing that does not go ahead
		// keeps them aboard (availableLanding clips to what is aboard)
		troopsAboard += made;
		troopsAllotted += made;
		ThreatIncConfig.log("Strike at " + market.getName() + " broke up " + (int) removed + " FP of hulls into "
				+ made + " troops (" + why + "); " + Math.round(troopsAboard) + " aboard"
				+ (fleet != null ? ", " + (int) fleet.getFleetPoints() + " FP left" : ""));
		return made;
	}

	/** A world's share of the pool: an even split of the sweep, never below the floor. */
	protected float worldShare() {
		ensurePool();
		int worlds = 1;
		if (getParams() != null && getParams().raidParams != null) {
			worlds = Math.max(1, getParams().raidParams.allowedTargets.size());
		}
		return Math.max(ThreatIncConfig.strikeFrontMinTroops(), troopsAllotted / worlds);
	}

	/**
	 * What this pass can put ashore here: the fragments aboard (first cut to
	 * what the surviving expedition can still carry) and the hulls it could
	 * break up ({@link #landable}), then to what is left of the world's share
	 * or what its front needs now (worldNeed), whichever is more. Not yet
	 * made or drawn - {@link #embark} breaks the hulls up and
	 * {@link #commitLanding} takes it once the landing goes ahead.
	 */
	protected int availableLanding(MarketAPI market, CampaignFleetAPI fleet) {
		ensurePool();
		troopsAboard = Math.min(troopsAboard, troopsAllotted * survivingStrength(fleet));
		Float already = landedAt.get(market.getId());
		float room = Math.max(worldShare() - (already != null ? already : 0f), worldNeed(market));
		return Math.max(0, Math.round(Math.min(landable(fleet), room)));
	}

	/**
	 * What the world's front needs of the pool now: a landing that overruns
	 * the world (ThreatGroundFronts.overrunTroops; the user, 2026-10-25: "no
	 * counter attacks anymore. Landings should be sized to overrun"), or what
	 * puts the swarm's own front back over its hold line
	 * (ThreatGroundFronts.fabricateNeed). Nothing under another army.
	 */
	protected float worldNeed(MarketAPI market) {
		if (market == null) return 0f;
		ThreatGroundFronts.GroundFront front = ThreatGroundFronts.getFront(market.getId());
		if (front == null) return ThreatGroundFronts.overrunTroops(market);
		if (ThreatGroundFronts.isThreatOwned(front)) return ThreatGroundFronts.fabricateNeed(front, market);
		return 0f;
	}

	protected void commitLanding(MarketAPI market, int troops) {
		troopsAboard = Math.max(0f, troopsAboard - troops);
		Float already = landedAt.get(market.getId());
		landedAt.put(market.getId(), (already != null ? already : 0f) + troops);
	}

	// ---- the orbital siege (docs/ground-war.md "Sieges from orbit") ----

	/** Worlds this expedition has announced its siege of. */
	protected Set<String> siegeAnnounced = new HashSet<String>();
	/** Worlds whose siege has been run abstractly (no live fleets). */
	protected Set<String> siegeResolved = new HashSet<String>();
	/** Forward bases whose station the strike has assaulted (stationAssault's guard - never siegeResolved, which endWorld marks first on the daily path). */
	protected Set<String> stationsAssaulted = new HashSet<String>();

	/**
	 * A live fleet over a human colony: a slice of the orbital siege in place
	 * of a pass, spending none. False when the pass should go ahead - the
	 * swarm already has a front here to reinforce, or the world is ready to be
	 * landed on. While the orbit is held against the swarm nothing happens
	 * either way: the fleets fight for it
	 * ({@link AnnihilationAction#directFleets}).
	 */
	protected boolean siegePass(CampaignFleetAPI fleet, MarketAPI market) {
		if (fleet == null || market == null) return false;
		// with landings off the swarm still besieges - it just never comes down
		if (!ThreatIncConfig.frontsEnabled()) return false;
		int troops = availableLanding(market, fleet);
		ThreatGroundFronts.GroundFront front = ThreatGroundFronts.getFront(market.getId());
		if (front != null) {
			// the swarm's own front and nothing left to reinforce it with: the
			// fleet stays over it on Defend instead of spending the pass
			if (troops <= 0 && ThreatGroundFronts.isThreatOwned(front)) return joinDefend(fleet, market);
			return false;
		}
		// nothing left to land here (the world's share, or the pool, spent):
		// no duel over a world the swarm can never take (2026-09-07, the
		// purge's rule). The fleet joins the defence of a front it did land;
		// with none, the pass goes ahead and spends itself on nothing
		if (ThreatIncConfig.strikeGroundFrontsEnabled()
				&& troops < ThreatIncConfig.frontMinMarines()) {
			if (joinDefend(fleet, market)) return true;
			ThreatIncConfig.log("Siege of " + market.getName() + ": nothing left to land, no siege");
			return false;
		}
		if (ThreatGroundFronts.orbitContestedFor(Factions.THREAT, market)) {
			ThreatIncConfig.logQuiet("contested:" + market.getId(), "Siege of " + market.getName()
					+ ": the orbit is contested");
			return true;
		}
		// v3 (the user, 2026-10-27, docs/suppression-balance.md 10): THE SWARM NEVER BOMBARDS - the
		// orbit clear, it lands what it brought and fights on the ground
		ThreatIncConfig.logQuiet("lands:" + market.getId(), "Siege of " + market.getName() + ": the orbit is clear, "
				+ troops + " troops land on arrival");
		return false;
	}

	/**
	 * An expedition that never spawned (vanilla autoresolve) runs its whole
	 * siege of a world in one go ({@link ThreatGroundFronts#abstractSiege}),
	 * its abstract strength standing in for the fleets. The disruption it
	 * writes is real; the passes that follow land if it got there.
	 */
	protected void abstractSiege(MarketAPI market) {
		// v3 (the user, 2026-10-27): the swarm never bombards - an unspawned strike lands on arrival (the daily strike's step)
	}

	/** The expedition's strength in fleet points: what survives of the spawned fleets, else its planned sizes, less the hulls it broke up into troops. */
	protected float abstractStrength() {
		float start = totalFPSpawned > 0f ? totalFPSpawned * survivingStrength(null) : 0f;
		if (start <= 0f && getParams() != null && getParams().fleetSizes != null) {
			for (Integer size : getParams().fleetSizes) {
				if (size != null) start += size * ThreatGroundFronts.ABSTRACT_FP_PER_POINT;
			}
		}
		return Math.max(0f, start - fabricatedFP);
	}

	/** Abstract fleet points an unspawned strike broke up into troops for a beachhead ({@link #beachheadLanding}). */
	protected float fabricatedFP;

	// ---- the daily siege (docs/ground-war-code-paths.md section 8) ----
	//
	// A strike the player is not near runs its siege a day at a time (the
	// user's decision 2026-10-17: Haven took 54 days of bombardment in one
	// frame - -9 unrest and 164-day disruptions at once, then the landing -
	// with no warning and no time to answer), as a siege expedition does
	// (ThreatPurgeFGI.advanceDaily): on its payload segment's own clock,
	// world by world, each day weighing the fleets hostile to it over the
	// world, fighting a day, and bombarding a day while the orbit is its own.
	// The landing is vanilla's passes, as the one-frame resolution delivered
	// them. The fights and the batteries' toll are route damage, and the
	// troops aboard go down with the hulls. The swarm never turns home: it
	// fights to vanilla's abort line. Knob: abstractSiegeDaily.
	//
	// OFF SINCE 2026-12-05 (the user: "just put it back on vanilla systems" - the swarm has not
	// bombarded since v3, so the one-frame bombardment the daily siege was built against is gone):
	// knob strikeSiegeDaily false, and an unspawned strike is settled by vanilla's autoresolve a day
	// after arrival (AnnihilationAction.autoresolve; the station weighed and disrupted as vanilla does).

	/** The daily siege has this strike's payload. Set once, never cleared; false on an older save. */
	protected boolean dailySiege;
	/** Whole days of the payload segment the daily siege has run. */
	protected int abstractDays;
	/** Market id of the world the daily siege is over; null between worlds. */
	protected String abstractWorld;
	/** Siege days spent on that world so far: days the orbit was contested and days it bombarded. */
	protected int abstractWorldDays;
	/** Abstract fleet points when that world's siege began, and its days of fighting: its summary line. */
	protected float abstractWorldFP;
	protected int abstractWorldFights;

	/**
	 * Runs the siege days the payload segment owes (ThreatPurgeFGI.advanceDaily,
	 * the strike's copy). An unspawned strike under the ground doctrine is
	 * taken the first frame its route is over the target system
	 * ({@link #takeDaily}); siege day k then runs once the segment has run k
	 * whole days, at most DAILY_CATCH_UP in a frame. Nothing once the fleets
	 * are real: their stages take it up, and the clocks they read are the
	 * ones this wrote. The bombardment doctrines keep their one go
	 * ({@link #saturationPass}, {@link #harassPass}).
	 */
	protected void advanceDaily() {
		if (isSpawnedFleets() || isEnding() || isEnded() || isAborted() || stillborn) return;
		if (!(raidAction instanceof AnnihilationAction)) return;
		RouteManager.RouteData route = getRoute();
		RouteManager.RouteSegment seg = route != null ? route.getCurrent() : null;
		if (seg == null || seg.custom == null || seg.custom != raidAction) return;
		AnnihilationAction action = (AnnihilationAction) raidAction;
		if (action.isActionFinished()) return;
		if (!dailySiege) {
			// BACK ON VANILLA'S RESOLVE (the user, 2026-12-05: "that was back when we used disruption different
			// to vanilla. just put it back on vanilla systems"): a new strike is not taken - vanilla's
			// autoresolve settles it a day after arrival (ThreatPurgeFGI.resolveOnArrival), station and all.
			// A strike already taken on a save runs its days out. Knob: strikeSiegeDaily
			if (!ThreatIncConfig.strikeSiegeDaily()) return;
			if (!ThreatIncConfig.abstractSiegeDaily() || getParams() == null || getParams().raidParams == null
					|| getParams().raidParams.bombardment != null || getFaction() == null || dailyFull() <= 0f) {
				return;
			}
			takeDaily(action, seg);
		}
		int owed = Math.min((int) Math.floor(seg.elapsed) - abstractDays, ThreatPurgeFGI.DAILY_CATCH_UP);
		for (int i = 0; i < owed; i++) {
			abstractDays++;
			if (!dailyDay(action, seg)) return;
		}
	}

	/**
	 * Takes the payload for the daily siege, counting from the whole day the
	 * segment is at - a strike in flight when an older save loads never
	 * catches up the days already past - and widens the segment once to a
	 * window every world's siege fits in, so vanilla's segment end never comes
	 * first.
	 */
	protected void takeDaily(AnnihilationAction action, RouteManager.RouteSegment seg) {
		dailySiege = true;
		abstractDays = (int) Math.floor(seg.elapsed);
		int worlds = dailyWorlds(action).size();
		float window = abstractDays + Math.max(1, worlds) * (ThreatIncConfig.siegeOrbitDays() + 10f);
		if (seg.daysMax < window) seg.daysMax = window;
		ThreatIncConfig.log("Daily strike takes over " + whereName(action) + ": " + worlds + " world(s), "
				+ (int) dailyStrength() + " FP, " + (int) troopsAboard + " troops aboard, window "
				+ (int) seg.daysMax + " d");
	}

	/** The strike's abstract strength as it sailed, less the hulls broken into troops, before route damage: what vanilla's abort line is a fraction of. */
	protected float dailyFull() {
		float fp = 0f;
		if (getParams() != null && getParams().fleetSizes != null) {
			for (Integer size : getParams().fleetSizes) {
				if (size != null) fp += size * ThreatGroundFronts.ABSTRACT_FP_PER_POINT;
			}
		}
		return Math.max(0f, fp - fabricatedFP);
	}

	/** That strength less route damage: what each day's siege fights and bombards with. */
	protected float dailyStrength() {
		return dailyFull() * Math.max(0f, 1f - routeDamage());
	}

	/** Route-mode damage fraction (0 = untouched): the one ledger of an unspawned strike's losses. */
	protected float routeDamage() {
		try {
			if (getRoute() != null && getRoute().getExtra() != null && getRoute().getExtra().damage != null) {
				return Math.max(0f, Math.min(1f, getRoute().getExtra().damage));
			}
		} catch (Throwable t) {
			// no route yet
		}
		return 0f;
	}

	/** Books a loss of {@code share} of the flotilla as route damage, as vanilla's autoresolve does: 1 - (1 - damage)(1 - share). */
	protected void addRouteLoss(float share) {
		if (share <= 0f || getRoute() == null) return;
		RouteManager.OptionalFleetData extra = getRoute().getExtra();
		if (extra == null) return;
		float damage = extra.damage != null ? extra.damage : 0f;
		extra.damage = Math.min(1f, 1f - (1f - damage) * (1f - Math.min(1f, share)));
	}

	/** The worlds the daily siege takes in turn: those vanilla's autoresolve would raid, in its order. */
	protected List<MarketAPI> dailyWorlds(AnnihilationAction action) {
		List<MarketAPI> out = new ArrayList<MarketAPI>();
		FGRaidAction.FGRaidParams p = action.getParams();
		if (p == null || p.where == null || getFaction() == null) return out;
		for (MarketAPI market : Misc.getMarketsInLocation(p.where)) {
			if (!p.allowAnyHostileMarket && !p.allowedTargets.contains(market)) continue;
			if (!p.allowNonHostileTargets && !getFaction().isHostileTo(market.getFaction())) continue;
			out.add(market);
		}
		return out;
	}

	/**
	 * The world the daily siege is over: the one it is at, else the next not
	 * yet done with, its siege begun. A world gone from the economy, no longer
	 * hostile, or the swarm's own is done with, without a pass. Null when none
	 * is left.
	 */
	protected MarketAPI dailyWorld(AnnihilationAction action) {
		if (siegeResolved == null) siegeResolved = new HashSet<String>();
		List<MarketAPI> worlds = dailyWorlds(action);
		if (abstractWorld != null) {
			MarketAPI at = null;
			for (MarketAPI market : worlds) {
				if (abstractWorld.equals(market.getId())) at = market;
			}
			if (at != null && at.isInEconomy() && !Factions.THREAT.equals(at.getFactionId())) return at;
			dailySummary(at != null ? at.getName() : abstractWorld, abstractWorldDays, "gone");
			siegeResolved.add(abstractWorld);
			resetWorld();
		}
		for (MarketAPI market : worlds) {
			if (siegeResolved.contains(market.getId())) continue;
			if (!market.isInEconomy() || Factions.THREAT.equals(market.getFactionId())) {
				siegeResolved.add(market.getId());
				ThreatIncConfig.log("Daily strike at " + market.getName() + ": gone or the swarm's own, passed over");
				continue;
			}
			abstractWorld = market.getId();
			abstractWorldDays = 0;
			abstractWorldFP = dailyStrength();
			abstractWorldFights = 0;
			return market;
		}
		return null;
	}

	/**
	 * One siege day over the world the daily siege is at: weigh, fight, then -
	 * the orbit its own - land or bombard. False when no more days should run
	 * this frame (beaten, spent, or done).
	 */
	protected boolean dailyDay(AnnihilationAction action, RouteManager.RouteSegment seg) {
		com.fs.starfarer.api.campaign.FactionAPI faction = getFaction();
		float frac = groupAbortsMissionFPFraction;
		// past vanilla's abort line some other way: its abort follows this frame
		if (faction == null || 1f - routeDamage() < frac) return false;
		MarketAPI w = dailyWorld(action);
		if (w == null) {
			dailyDone(action, seg);
			return false;
		}
		// every fleet it had is over a landing: its remaining passes are nobody's (performRaid)
		if (abstractSpent()) {
			dailySummary(w.getName(), abstractWorldDays, "spent");
			siegeResolved.add(w.getId());
			resetWorld();
			dailyDone(action, seg);
			return false;
		}
		// a forward base is the station, and its pass the assault (stationAssault) -
		// once the orbit is won below: its station and guards fight the strike first
		// (until 2026-10-18 the branch sat here, before the fight, and the assault's
		// own guard then read endWorld's siegeResolved mark and returned - the daily
		// strike never destroyed a base, hw191a 37 of 57 strikes spent on bases);
		// a hive target takes vanilla's passes as before - neither is besieged
		boolean outpost = ThreatFrontlines.isOutpost(w);
		if (ThreatGroundFronts.isHiveTarget(w)) {
			endWorld(action, w, "hive", true);
			return true;
		}
		boolean front = ThreatGroundFronts.getFront(w.getId()) != null;
		// nothing to land: no siege of it (siegePass's rule), the passes stand down.
		// The landing is what the hulls could still make and the fragments aboard
		// (landable, 2026-10-25) - a strike worn to its flagships has nothing to land
		// (hw189, 2026-10-18: read as troopsAboard alone, the gate landed the whole
		// strike on arrival, unbombarded: 35 of 57 landings in c on day 1)
		if (ThreatIncConfig.strikeGroundFrontsEnabled() && !front && !outpost
				&& landable(null) < ThreatIncConfig.frontMinMarines()) {
			endWorld(action, w, "nothing to land", true);
			return true;
		}
		float ours = dailyStrength();
		if (ours <= 0f) {
			dailySummary(w.getName(), abstractWorldDays + 1, "beaten");
			siegeResolved.add(w.getId());
			resetWorld();
			dailyDone(action, seg);
			return false;
		}
		// weigh: the fleets weighed are the fleets struck. The swarm never turns home
		List<CampaignFleetAPI> hostile = ThreatGroundFronts.hostileFleetsNear(Factions.THREAT, w);
		// THE STATION FIRST (the user, Pelesius 2026-12-05: "the threat just landed troops on my world
		// completely ignoring the battlestation"): a station still flying holds the orbit whatever it weighs
		// (Theatre.orbitHeldAgainst) - it is fought, weighed by its own points whether or not the fleet
		// filter saw it, and beaten before anything lands. A forward base's station is its assault's, below
		CampaignFleetAPI station = outpost ? null : flyingStation(w);
		float stationFP = stationPoints(station);
		if (station != null) hostile.remove(station);
		float enemy = ThreatPurgeFGI.livePoints(hostile) + stationFP;
		if (abstractWorldDays == 0) {
			ThreatIncConfig.log("Daily strike at " + w.getName() + ", day 1: " + (int) ours + " FP against "
					+ (int) enemy + " over the world (" + hostile.size() + " fleet(s), station " + (int) stationFP + " FP)");
		}
		if (enemy > 0f) {
			// a day of exchange, both strengths as the day began; the troops go down with the hulls
			float share = threatinc.rules.BattleRules.dayShare(ours, enemy);
			addRouteLoss(share);
			ThreatAbstractBattle.foughtDay(faction, w, hostile, ours, enemy, ours * share);
			troopsAboard *= Math.max(0f, 1f - share);
			abstractWorldFights++;
			if (1f - routeDamage() < frac) {
				dailySummary(w.getName(), abstractWorldDays + 1, "beaten");
				siegeResolved.add(w.getId());
				resetWorld();
				return false;
			}
			// contested, weighed here: orbitHeld counts an abstract besieger as nothing
			float left = ThreatPurgeFGI.livePoints(hostile) + stationFP;
			float now = dailyStrength();
			if (threatinc.rules.BattleRules.orbitContested(left, now, ThreatIncConfig.orbitContestFraction())) {
				if (abstractWorldDays >= ThreatIncConfig.siegeOrbitDays()) {
					endWorld(action, w, "held", false);
					return true;
				}
				abstractWorldDays++;
				ThreatIncConfig.logQuiet(dailyKey(w), "Daily strike at " + w.getName() + ", day " + abstractWorldDays
						+ ": the orbit is contested, " + (int) left + " FP against " + (int) now);
				return true;
			}
		}
		// the orbit is the strike's, the station beaten: down for repairs as vanilla puts a station that
		// loses its battle (OrbitalStation.disrupt), and the landing waits for the next day
		if (stationFP > 0f) {
			com.fs.starfarer.api.campaign.econ.Industry ind = Misc.getStationIndustry(w);
			if (ind != null) com.fs.starfarer.api.impl.campaign.econ.impl.OrbitalStation.disrupt(ind);
			abstractWorldDays++;
			noteAction("station:" + w.getId(), "Beat the station over " + w.getName() + "; it is down for repairs.");
			ThreatIncConfig.log("Daily strike at " + w.getName() + ", day " + abstractWorldDays + ": the station is beaten ("
					+ (int) stationFP + " FP against " + (int) dailyStrength() + ") - down for repairs, the landing follows");
			return true;
		}
		// the orbit is the strike's: the station is the base, its pass the assault
		if (outpost) {
			endWorld(action, w, "outpost", true);
			return true;
		}
		if (front) {
			endWorld(action, w, "front", true);
			return true;
		}
		// v3 (the user, 2026-10-27): THE SWARM NEVER BOMBARDS - the orbit won, the landing is the next pass
		// (the unspawned strike's days of "bombarded" slices and their fuel are gone with it)
		endWorld(action, w, "ready", true);
		return true;
	}

	/**
	 * Ends the daily siege of a world. With {@code passes}, vanilla's passes
	 * over it as its autoresolve delivers them - the landing, a standing
	 * front's reinforcement, a forward base's assault - the world marked as
	 * sieged first, so the landing gate reads its orbit as done
	 * ({@link #abstractOrbitDone}) and {@link #abstractSiege} adds nothing.
	 * Done with either way: the next day takes the next world.
	 */
	protected void endWorld(AnnihilationAction action, MarketAPI w, String why, boolean passes) {
		if (siegeResolved == null) siegeResolved = new HashSet<String>();
		siegeResolved.add(w.getId());
		abstractLeft = dailyStrength();
		int days = abstractWorldDays + 1;
		if (passes) {
			int n = Math.max(1, action.getParams() != null ? action.getParams().raidsPerColony : 1);
			for (int i = 0; i < n && !isEnding() && !isEnded() && !isAborted(); i++) {
				action.performRaid(null, w);
			}
		}
		String said = why;
		if ("days".equals(why) || "dry".equals(why) || "ready".equals(why) || "guns".equals(why)) {
			said = ("guns".equals(why) ? "guns" : "landed (" + why + ")")
					+ (ThreatGroundFronts.getFront(w.getId()) != null ? "" : ", no front");
		}
		dailySummary(w.getName(), days, said);
		resetWorld();
	}

	/** Every world done with: the payload ends, and the route turns for home. */
	protected void dailyDone(AnnihilationAction action, RouteManager.RouteSegment seg) {
		action.setActionFinished(true);
		seg.daysMax = Math.min(seg.daysMax, seg.elapsed + 0.1f);
		ThreatIncConfig.log("Daily strike at " + whereName(action) + " done: " + (int) dailyStrength()
				+ " FP turn for home after " + abstractDays + " d");
	}

	/**
	 * Vanilla's autoresolve, for a strike the daily siege has taken - from any
	 * of its entries: the arrival, the segment's end, and with it vanilla's
	 * damage loop and the one-shot fight. Nothing is weighed or charged again.
	 * The fleets real, their stages run it out. Still abstract and unfinished,
	 * the window has closed on it (only if something cut the segment short):
	 * the payload ends where it is.
	 */
	protected void dailyAutoresolve(AnnihilationAction action) {
		if (action.isActionFinished() || isSpawnedFleets()) return;
		if (abstractWorld != null) {
			MarketAPI w = Global.getSector().getEconomy().getMarket(abstractWorld);
			dailySummary(w != null ? w.getName() : abstractWorld, abstractWorldDays, "window closed");
			if (siegeResolved == null) siegeResolved = new HashSet<String>();
			siegeResolved.add(abstractWorld);
			resetWorld();
		}
		ThreatIncConfig.log("Daily strike window closed over " + whereName(action) + " after " + abstractDays + " d");
		action.setActionFinished(true);
	}

	/** The one line a world's daily siege ends with. */
	protected void dailySummary(String name, int days, String outcome) {
		ThreatIncConfig.log("Daily strike at " + name + ": " + days + " d, " + (int) abstractWorldFP + " -> "
				+ (int) dailyStrength() + " FP, " + abstractWorldFights + " fight days, " + outcome);
	}

	/**
	 * The world's own station while it still flies - alive, not down for repairs, hostile to the swarm - as
	 * Theatre.orbitHeldAgainst reads it; null with none. Vanilla takes a disrupted station's fleet out of the
	 * system (OrbitalStation skeleton mode), so a beaten one is not met again until it is repaired.
	 */
	protected static CampaignFleetAPI flyingStation(MarketAPI w) {
		if (w == null) return null;
		CampaignFleetAPI station = Misc.getStationFleet(w);
		if (station == null || !station.isAlive() || station.isExpired()) return null;
		com.fs.starfarer.api.campaign.econ.Industry ind = Misc.getStationIndustry(w);
		if (ind != null && ind.isDisrupted()) return null;
		if (station.getFaction() == null || !station.getFaction().isHostileTo(Factions.THREAT)) return null;
		return stationPoints(station) > 0f ? station : null;
	}

	/** A station's fleet points: the fleet's, or its members' costs should the fleet read none. */
	protected static float stationPoints(CampaignFleetAPI station) {
		if (station == null) return 0f;
		float fp = station.getFleetPoints();
		if (fp > 0f) return fp;
		for (FleetMemberAPI m : station.getFleetData().getMembersListCopy()) fp += m.getFleetPointCost();
		return fp;
	}

	protected void resetWorld() {
		abstractWorld = null;
		abstractWorldDays = 0;
		abstractWorldFP = 0f;
		abstractWorldFights = 0;
	}

	protected String dailyKey(MarketAPI w) {
		return "dailystrike:" + w.getId();
	}

	protected static String whereName(AnnihilationAction action) {
		return action.getParams() != null && action.getParams().where != null
				? action.getParams().where.getName() : "?";
	}

	/**
	 * A strike's first landing on a world, sized to outlast the world's first
	 * counter-attack (2026-09-29, overnight run N1: 200-300 troops against
	 * counter-attacks of 440-680, 37 of 42 beachheads overrun, no colony
	 * taken). Short of {@link ThreatGroundFronts#overrunTroops} (sized to overrun since 2026-10-25), it lands more
	 * of what it carries than the world's even share - one world taken beats
	 * three beachheads lost - then breaks hulls up into the rest at
	 * fabricateTroopsPerFP, the rate a Defend fleet feeds its front with. A
	 * strike that cannot reach the line even so keeps its troops aboard.
	 * Returns the troops to land, or -1 when it holds back.
	 */
	protected int beachheadLanding(MarketAPI market, CampaignFleetAPI fleet, int troops) {
		int need = ThreatGroundFronts.overrunTroops(market);
		// the landing: what the pass allows (availableLanding), never under what
		// overruns the world - one world taken beats three beachheads lost
		int landing = Math.max(troops, need);
		if (landing <= 0) return 0;
		// SHIPS ARE THE SOLDIERS (2026-10-25): the hulls are broken up for it
		if (embark(market, fleet, landing, "the landing needs " + need + " to overrun the world") < 0) return -1;
		// the flagship and the last hull are spared, so a live fleet can come up
		// short: it keeps what it made aboard rather than land under the line
		int have = Math.round(troopsAboard);
		if (have < need) return -1;
		return Math.min(landing, have);
	}

	protected static float fleetFlagshipFP(CampaignFleetAPI fleet) {
		if (fleet == null || fleet.getFlagship() == null) return 0f;
		return fleet.getFlagship().getFleetPointCost();
	}

	/** Fleet points the last abstract siege left (abstractSiege); kept for saves that carry it. */
	protected float abstractLeft;

	/**
	 * Whether orbit is done for an unspawned strike: its siege of the world
	 * ran once and its commander stopped it - the days, or the guns about to
	 * break it - so the troops land on what orbit left. Read as orbitSpent
	 * alone, a siege stopped short of spent held the landing back for good:
	 * Eventide and Mazalot lost 42% and 31% of the strike and nothing landed.
	 */
	protected boolean abstractOrbitDone(MarketAPI market) {
		if (market != null) return true; // v3: orbit has nothing to give - the landing goes down on arrival
		if (market != null && siegeResolved.contains(market.getId())) return true;
		return ThreatGroundFronts.orbitSpent(market, abstractStrength(), 0f, false, ThreatGroundFronts.swarmWorth(market));
	}

	// ---- the bombardment doctrine: gone with v3 (the user, 2026-10-27) - the swarm never bombards; the passes are spent at once ----

	/**
	 * One pass of the saturation doctrine (docs/suppression-balance.md v2
	 * sections 4 and 8): the swarm razes a world by the rule every razer does -
	 * a live fleet's saturation for the days since its last pass
	 * (ThreatGroundFronts.saturationSlice: every building suppressed, the guns'
	 * answer, what it pours taking the colony a level at a time), an unspawned
	 * strike's whole razing in one go (ThreatPurgeFGI.razeAbstract). It pays
	 * what it pours from the hive's fuel stock (2026-10-01,
	 * ThreatFuel.paysOrdnance; it poured without limit): short of a tactical
	 * day it bombards the share it can pay, with none it stands, and what the
	 * stock could not pay is demand it did not meet (ThreatFuel.unmet). Nothing
	 * while the orbit is held against it: the fleets fight for it first. True
	 * once the world is done with: razed, or razed as far as saturation goes -
	 * a story-critical world stops short of its last level, where
	 * destroyStoryCritical deals the killing blow the razing refuses, as it did
	 * over vanilla's bombardment.
	 */
	protected boolean saturationPass(CampaignFleetAPI fleet, MarketAPI market) {
		if (market != null) return true; // v3: the swarm never bombards (no bombing strikes are launched; a pass here is spent on nothing)
		return true;
	}

	/**
	 * One pass of a frontier strike's tactical harassment: the tactical slice
	 * (ThreatGroundFronts.siegeSlice) for the days since the fleet's last pass,
	 * or vanilla's gap between passes for an unspawned strike, and the pass is
	 * spent - a harassment is a visit, not a siege. Nothing while the orbit is
	 * held against the swarm.
	 */
	protected boolean harassPass(CampaignFleetAPI fleet, MarketAPI market) {
		if (market != null) return true; // v3: the swarm never bombards
		return true;
	}

	/**
	 * A live pass over a forward base. The fleets fight its station for real
	 * (directFleets hunts while it flies) and a station beaten in battle ends
	 * the base (ThreatFrontlines.StationListener). A station already down -
	 * disrupted, not flying - leaves the base nothing to hold it with.
	 */
	protected void stationPass(MarketAPI market) {
		if (ThreatFrontlines.stationUp(market)) return;
		effectivePasses++;
		ThreatFrontlines.stationDestroyed(market, "a Threat strike (station down)");
	}

	/**
	 * An expedition that never spawned against a forward base: vanilla has
	 * already fought it. FGRaidAction.autoresolve weighs the strike's strength
	 * against every hostile fleet in the system - the garrison and any relief
	 * included - plus the station, skips a target whose defenders are as
	 * strong, and only otherwise disrupts the station and calls performRaid.
	 * So reaching here IS the station beaten, and the base goes with it (the
	 * disruption vanilla just wrote is why an earlier version read every
	 * station here as already down). Logged in vanilla's strength units.
	 */
	protected void stationAssault(MarketAPI market) {
		if (market == null) return;
		if (stationsAssaulted == null) stationsAssaulted = new HashSet<String>();
		if (!stationsAssaulted.add(market.getId())) return;
		if (market.getStarSystem() != null && market.getFaction() != null) {
			float str = com.fs.starfarer.api.impl.campaign.command.WarSimScript.getFactionStrength(
					getFaction(), market.getStarSystem());
			float def = com.fs.starfarer.api.impl.campaign.command.WarSimScript.getEnemyStrength(
					getFaction(), market.getStarSystem(), false)
					+ com.fs.starfarer.api.impl.campaign.command.WarSimScript.getStationStrength(
							market.getFaction(), market.getStarSystem(), market.getPrimaryEntity());
			ThreatIncConfig.log("Station assault on " + market.getName() + ": the strike beat its defenders"
					+ " (strength " + (int) str + " vs " + (int) def + " left after the fight)");
		}
		effectivePasses++;
		noteAction("base:" + market.getId(), "Destroyed the base at " + market.getName() + ".");
		ThreatFrontlines.stationDestroyed(market, "a Threat strike");
	}

	/**
	 * ONE PASS OF THE THREAT'S SIEGE. The swarm no longer erases worlds from
	 * orbit; it does to an inhabited world exactly what a purge expedition does
	 * to a hive, and for the same reason - only a ground victory kills a
	 * colony, in either direction. The three questions every landing asks -
	 * does the world still need softening, can anything land here for this
	 * owner, land or reinforce - are {@link ThreatGroundFronts}' to answer,
	 * the same code the purge runs.
	 *
	 * <ol>
	 * <li><b>Soften.</b> A live fleet over a world not yet ready to be landed on
	 * delivers a slice of the orbital siege instead of a pass ({@link #siegePass}):
	 * the defence structures are suppressed a little, in proportion to fleet
	 * strength against ground defence, and the batteries answer in ships. The
	 * landing waits until orbit has done what it can - a day buys less than
	 * the defenders repair - or the troops could hold as they are
	 * ({@link ThreatGroundFronts#readyToLand}).</li>
	 * <li><b>Land.</b> With the defenses suppressed and nothing blocking the
	 * landing (fallout, another army, a held orbit), the pass puts the world's
	 * share of the troop pool on the surface as a Threat-owned front with
	 * {@code strikeFrontSupplyDays} of armaments; {@link ThreatGroundFronts}
	 * runs the campaign from there.</li>
	 * <li><b>Reinforce.</b> A pass over the swarm's own front lands whatever of
	 * the world's share is still aboard. Vanilla spends passes as fleets
	 * arrive - all of them at once in autoresolve - so this is a top-up, not a
	 * schedule; a Threat front's real reinforcement is the next expedition.</li>
	 * </ol>
	 *
	 * <p>A pass that lands nothing - the orbit held, or the share spent - is
	 * still a pass spent: the defender's orbit superiority costs the swarm its
	 * passes, which is the whole counterplay.
	 */
	@Override
	public void doCustomRaidAction(CampaignFleetAPI fleet, MarketAPI market, float raidStr) {
		if (market == null || market.getPrimaryEntity() == null || !market.isInEconomy()) return;
		if (Factions.THREAT.equals(market.getFactionId())) return; // the swarm does not besiege itself
		ThreatGroundFronts.GroundFront front = ThreatGroundFronts.getFront(market.getId());

		if (!ThreatIncConfig.strikeGroundFrontsEnabled() || !ThreatIncConfig.frontsEnabled()) {
			return; // landings disabled: the swarm can only ever besiege
		}
		// NO LANDING FOR NOTHING (2026-12-14, hw350a): a strike is aimed at a system and its target world alone was
		// asked whether it had anything to eat (IncursionManager.pickStrikeTarget); a party went down on every
		// other world of it all the same - 74 of 238 landings lifted off within 15 days with nothing to claim
		// (Athulf and Suddene ten times each). A first landing needs something claimable; a front already down
		// is still reinforced
		if (front == null && ThreatIncConfig.strikeLandsOnlyToEat() && !ThreatOccupation.worthEating(market)) {
			ThreatIncConfig.logQuiet("strike-noeat:" + market.getId(), "Strike landing at " + market.getName()
					+ " skipped: nothing on it to claim");
			return;
		}
		// THE GUTTED HOLD COVERS THE LANDING TOO (2026-12-15, hw360a): a world the swarm ate bare and left is no
		// strike's target for occupationGuttedDays (IncursionManager.isStrikeableWorld), but a strike at ANOTHER
		// world of its system put a party down on it all the same the moment its first restore was worth eating
		// - 33 of 141 occupations began inside the hold, a median 61 days after the lift-off, 19 of them on the
		// yard under construction (Tartessus's yard eaten 7 times, finished once). No first landing in the hold
		if (front == null && ThreatIncConfig.strikeSparesGutted()
				&& market.getMemoryWithoutUpdate().getBoolean(ThreatOccupation.GUTTED_KEY)) {
			ThreatIncConfig.logQuiet("strike-gutted:" + market.getId(), "Strike landing at " + market.getName()
					+ " skipped: gutted and left, the hold stands");
			return;
		}

		// 2 and 3. land, or reinforce our own front - one gate, shared with the purge
		String blocked = ThreatGroundFronts.landingBlocked(Factions.THREAT, market, fleet != null);
		if (blocked != null) {
			ThreatIncConfig.log("Strike landing at " + market.getName() + " refused: " + blocked);
			return;
		}
		int troops = availableLanding(market, fleet);
		// 1. soften: the orbital siege (performRaid) must have done all it can,
		// or the troops must be able to hold as they are, before anything lands
		if (front == null && !ThreatGroundFronts.readyToLand(market, troops, Factions.THREAT, fleet != null
				? ThreatGroundFronts.orbitSpent(market,
						ThreatGroundFronts.orbitPoints(Factions.THREAT, market, fleet.getFleetPoints()),
						0f, false, ThreatGroundFronts.swarmWorth(market))
				: abstractOrbitDone(market))) {
			ThreatIncConfig.log("Strike landing at " + market.getName()
					+ " waits: bombardment still has work to do");
			return;
		}
		if (front == null && troops < ThreatIncConfig.frontMinMarines()) {
			ThreatIncConfig.log("Strike landing at " + market.getName() + " aborted: only "
					+ troops + " troops left aboard for it");
			return;
		}
		if (front == null) {
			troops = beachheadLanding(market, fleet, troops);
			if (troops < 0) return;
		} else if (troops > 0) {
			// a reinforcement is hulls too (embark, 2026-10-25)
			if (embark(market, fleet, troops, "its front is " + troops + " short of holding") < 0) return;
			troops = Math.min(troops, Math.round(troopsAboard));
		}
		if (troops <= 0) return; // the world's share is spent: nothing to reinforce with
		float supply = ThreatGroundFronts.landingSupply(troops,
				ThreatIncConfig.strikeFrontSupplyDays());
		if (ThreatGroundFronts.landOrReinforce(market, Factions.THREAT, troops, supply) == null) {
			return;
		}
		commitLanding(market, troops);
		effectivePasses++;
		Float landedHere = landedAt.get(market.getId());
		noteAction("land:" + market.getId(), "Landed " + Misc.getWithDGS(Math.round(landedHere != null ? landedHere : troops))
				+ " troops on " + market.getName() + ".");
		ThreatIncConfig.log("Strike pass (" + (front == null ? "landing" : "reinforce") + ") vs "
				+ market.getName() + ": " + troops + " troops, " + (int) supply + " armaments; "
				+ (int) troopsAboard + " still aboard");
		// the fleet that put them down stays over them (ThreatSwarmDefend);
		// the rest of the expedition sweeps on
		stayOnDefend(fleet, market);
	}

	/**
	 * Vanilla's incremental spawn never stamps KEY_SPAWN_FP on a fleet
	 * (ThreatPurgeFGI.noteSpawnFP), so a detached fleet would have nothing to
	 * take off the group's spawned-strength baseline; stamped here the tick
	 * after each fleet becomes real.
	 */
	@Override
	protected void advanceImpl(float amount) {
		super.advanceImpl(amount);
		sampleMet();
		advanceDaily();
		ThreatPurgeFGI.resolveOnArrival(this);
		if (endReturnLeg()) return;
		traceReturn();
		for (CampaignFleetAPI fleet : getFleets()) {
			if (fleet == null) continue;
			if (fleet.getMemoryWithoutUpdate().getFloat(KEY_SPAWN_FP) <= 0f) {
				fleet.getMemoryWithoutUpdate().set(KEY_SPAWN_FP, (float) fleet.getFleetPoints());
			}
		}
	}

	/**
	 * THE SWARMS FLY HOME ALONE (2026-12-14, traced in hw341a): vanilla's formation leg home ends only when every
	 * fleet is within the world's radius + 500 on one check (FGTravelAction.directFleets). Groups of 12-36 swarms never
	 * were - 6-13 of 25 and 0-7 of 12 near on 14 reads over 160 days, no battle, every fleet blinkered - so a strike
	 * that had finished its attack stood over its staging world for a thousand days, 220-410k FP a game neither
	 * re-banked nor fighting, its ledger open. A spawned strike whose payload is over ends here: vanilla's finish
	 * gives each fleet its own road home (giveReturnAssignments), it despawns there and its ledger re-banks it
	 * (ThreatColonyManager.settleLedger) - the road a straggler already took. A group parked in an old save is
	 * released on its first tick.
	 */
	protected boolean endReturnLeg() {
		if (!ThreatIncConfig.strikeHomeAlone() || !isSpawnedFleets() || isEnding() || isEnded()) return false;
		FGAction curr = getCurrentAction();
		if (curr == null || !RETURN_ACTION.equals(curr.getId())) return false;
		float fp = 0f;
		for (CampaignFleetAPI fl : getFleets()) if (fl != null && fl.isAlive()) fp += fl.getFleetPoints();
		ThreatIncConfig.log("Strike home: the strike from " + (raidAction == null || raidAction.getWhere() == null ? "?"
				: raidAction.getWhere().getName()) + " is over, " + getFleets().size() + " fleets of " + (int) fp + " FP fly home on their own");
		finish(false);
		return true;
	}

	/**
	 * Vanilla's road home for one fleet (Misc.giveStandardReturnToSourceAssignments) with the swarm's two differences:
	 * the order reads "returning to the hive" (hideOrigin - vanilla's names the staging world), and a fleet whose
	 * staging world is gone flies to the nearest live hive world, not to the centre of hyperspace.
	 */
	@Override
	protected void giveReturnAssignments(CampaignFleetAPI fleet) {
		if (fleet == null) return;
		MarketAPI source = Misc.getSourceMarket(fleet);
		MarketAPI hive = source == null ? null : ThreatIncData.resolveColonyMarket(source.getId());
		if (hive == null) hive = ThreatColonyManager.nearestLiveColony(fleet);
		if (!ThreatIncConfig.strikeHomeAlone() || hive == null || hive.getPrimaryEntity() == null) {
			super.giveReturnAssignments(fleet);
			return;
		}
		com.fs.starfarer.api.campaign.rules.MemoryAPI mem = fleet.getMemoryWithoutUpdate();
		mem.set(MemFlags.MEMORY_KEY_FLEET_DO_NOT_GET_SIDETRACKED, true);
		fleet.clearAssignments();
		mem.set(Misc.FLEET_RETURNING_TO_DESPAWN, true);
		mem.unset(MemFlags.FLEET_MILITARY_RESPONSE);
		mem.unset(MemFlags.FLEET_NO_MILITARY_RESPONSE);
		mem.set(MemFlags.FLEET_BUSY, true);
		com.fs.starfarer.api.campaign.SectorEntityToken home = hive.getPrimaryEntity();
		fleet.addAssignment(com.fs.starfarer.api.campaign.FleetAssignment.GO_TO_LOCATION, home, 1000f, "returning to the hive");
		fleet.addAssignment(com.fs.starfarer.api.campaign.FleetAssignment.ORBIT_PASSIVE, home, 1f + (float) Math.random(), "returning to the hive");
		fleet.addAssignment(com.fs.starfarer.api.campaign.FleetAssignment.GO_TO_LOCATION_AND_DESPAWN, home, 1000f, "returning to the hive");
	}

	/** Day the return leg was first seen under way, and the day of its last readout (not saved: 0 after a load). */
	protected transient float returnSince, returnTraced;
	/** The return leg has been seen under way since the load (the day stamps are negative numbers, so no 0 test). */
	protected transient boolean returnSeen;

	/**
	 * The return leg's readout (2026-12-14: strike groups stood in their staging system for a thousand days, the
	 * leg not finishing): where the group's fleets stand against vanilla's "every fleet near at once" test
	 * (FGTravelAction.directFleets) and what the farthest four are doing. Every 5 days for 60, then every 100.
	 */
	protected void traceReturn() {
		if (!isSpawnedFleets() || isEnding() || isEnded()) return;
		FGAction curr = getCurrentAction();
		if (curr == null || !RETURN_ACTION.equals(curr.getId())
				|| !(curr instanceof com.fs.starfarer.api.impl.campaign.intel.group.FGTravelAction)) return;
		final com.fs.starfarer.api.campaign.SectorEntityToken to =
				((com.fs.starfarer.api.impl.campaign.intel.group.FGTravelAction) curr).getTo();
		if (to == null) return;
		float today = ThreatPosture.today();
		if (!returnSeen) {
			returnSeen = true;
			returnSince = today;
			returnTraced = today - 1000f;
		}
		float on = today - returnSince;
		if (today - returnTraced < (on <= 60f ? 5f : 100f)) return;
		returnTraced = today;
		List<CampaignFleetAPI> fleets = new ArrayList<CampaignFleetAPI>(getFleets());
		int in = 0, battle = 0, near = 0, straggle = 0, blinkered = 0;
		float fp = 0f, w = 0f, cx = 0f, cy = 0f;
		for (CampaignFleetAPI fl : fleets) {
			fp += fl.getFleetPoints();
			if (fl.getBattle() != null) battle++;
			if (fl.getMemoryWithoutUpdate().contains(KEY_POTENTIAL_STRAGGLER)) straggle++;
			if (fl.getMemoryWithoutUpdate().getBoolean(MemFlags.MEMORY_KEY_FLEET_DO_NOT_GET_SIDETRACKED)) blinkered++;
			if (fl.getContainingLocation() != to.getContainingLocation()) continue;
			in++;
			if (Misc.getDistance(fl, to) < to.getRadius() + 500f) near++;
			cx += fl.getLocation().x * fl.getFleetPoints();
			cy += fl.getLocation().y * fl.getFleetPoints();
			w += fl.getFleetPoints();
		}
		float comDist = w <= 0f ? -1f : Misc.getDistance(new org.lwjgl.util.vector.Vector2f(cx / w, cy / w), to.getLocation());
		// vanilla's own centre leaves out every fleet it has flagged slow in the last two days (FGTravelAction.directFleets)
		int ignored = 0, orbiting = 0, toCentre = 0;
		float vw = 0f, vx = 0f, vy = 0f;
		for (CampaignFleetAPI fl : fleets) {
			if (fl.getMemoryWithoutUpdate().getBoolean("$FGTravelAction_ignoreFleetForCenterOfMass")) {
				ignored++;
				continue;
			}
			vx += fl.getLocation().x * fl.getFleetPoints();
			vy += fl.getLocation().y * fl.getFleetPoints();
			vw += fl.getFleetPoints();
		}
		org.lwjgl.util.vector.Vector2f vcom = vw < 1f ? (fleets.isEmpty() ? new org.lwjgl.util.vector.Vector2f() : new org.lwjgl.util.vector.Vector2f(fleets.get(0).getLocation()))
				: new org.lwjgl.util.vector.Vector2f(vx / vw, vy / vw);
		float vcomDist = Misc.getDistance(vcom, to.getLocation());
		float leash = 750f + Math.min(Math.max(fleets.size() - 5, 0) * 100f, 500f);
		for (CampaignFleetAPI fl : fleets) {
			float toCom = Misc.getDistance(fl.getLocation(), vcom);
			if (vcomDist < 500f + to.getRadius() && toCom < 500f) orbiting++;
			else if (toCom > leash) toCentre++;
		}
		java.util.Collections.sort(fleets, new java.util.Comparator<CampaignFleetAPI>() {
			public int compare(CampaignFleetAPI a, CampaignFleetAPI b) {
				boolean ao = a.getContainingLocation() != to.getContainingLocation();
				boolean bo = b.getContainingLocation() != to.getContainingLocation();
				if (ao != bo) return ao ? -1 : 1;
				return Float.compare(Misc.getDistance(b, to), Misc.getDistance(a, to));
			}
		});
		StringBuilder far = new StringBuilder();
		for (int i = 0; i < fleets.size() && i < 4; i++) {
			CampaignFleetAPI fl = fleets.get(i);
			com.fs.starfarer.api.campaign.ai.FleetAssignmentDataAPI as = fl.getCurrentAssignment();
			boolean out = fl.getContainingLocation() != to.getContainingLocation();
			far.append(i == 0 ? "" : " | ").append((int) fl.getFleetPoints()).append(" FP ")
					.append(out ? "in " + (fl.getContainingLocation() == null ? "nowhere" : fl.getContainingLocation().getName())
							: (int) Misc.getDistance(fl, to) + " off")
					.append(as == null ? ", no assignment" : ", " + as.getAssignment()
							+ (as.getTarget() == null ? "" : " " + (as.getTarget().getName() == null ? "a point "
									+ (int) Misc.getDistance(as.getTarget().getLocation(), to.getLocation()) + " off" : as.getTarget().getName())))
					.append(", burn ").append((int) fl.getCurrBurnLevel()).append(", speed ").append((int) fl.getVelocity().length())
					.append(fl.getBattle() != null ? ", in battle" : "")
					.append(Misc.isSlowMoving(fl) ? ", slow" : "")
					.append(fl.getAI() == null ? ", no AI" : "");
		}
		ThreatIncConfig.log("Return leg: the strike from " + (raidAction == null || raidAction.getWhere() == null ? "?"
				: raidAction.getWhere().getName()) + ", day " + (int) on + " seen on it, to " + to.getName() + " (radius "
				+ (int) to.getRadius() + "): " + fleets.size() + " fleets " + (int) fp + " FP, " + in + " in its system, " + near
				+ " near, " + battle + " in battle, " + straggle + " straggling, " + blinkered + " blinkered, centre "
				+ (int) comDist + " off" + (isSucceeded() ? ", succeeded" : "") + "; vanilla's centre " + (int) vcomDist + " off with " + ignored
				+ " left out as slow, orders: " + orbiting + " orbit, " + toCentre + " to the centre, "
				+ (fleets.size() - orbiting - toCentre) + " to the world; farthest: " + far);
		for (int i = 0; i < fleets.size() && i < 2; i++) {
			ThreatIncConfig.log("Return leg: fleet " + (i + 1) + ", " + ThreatColonyManager.whereabouts(fleets.get(i), to));
		}
	}

	/**
	 * Takes one fleet out of the expedition (ThreatPurgeFGI.detach, the
	 * swarm's copy): the group's spawned-strength baseline drops by the
	 * fleet's own, so the rest is not judged beaten for its absence; an
	 * expedition left with no fleet finishes as vanilla's does (its payload
	 * action ends on an empty group), not as a rout.
	 */
	public boolean detach(CampaignFleetAPI fleet) {
		if (fleet == null || !getFleets().contains(fleet)) return false;
		float spawnFP = fleet.getMemoryWithoutUpdate().getFloat(KEY_SPAWN_FP);
		if (spawnFP <= 0f) spawnFP = fleet.getFleetPoints();
		getFleets().remove(fleet);
		setTotalFPSpawned(getFleets().isEmpty() ? 0f
				: Math.max(0f, getTotalFPSpawned() - spawnFP));
		ThreatPurgeFGI.cutLoose(fleet);
		return true;
	}

	// ------------------------------------------------------------------
	// recalled to defend (ThreatPosture.recallStrikes)
	// ------------------------------------------------------------------

	/**
	 * Whether the strike can still be turned for home: not over, not
	 * stillborn, and not yet at its work - preparing at its colony or
	 * travelling out. One that has begun its payload, left a guard over a
	 * landing, or is on its way home is left alone.
	 */
	public boolean recallable() {
		if (isEnded() || isEnding() || isAborted() || isSucceeded() || isFailed() || stillborn) return false;
		if (guarded != null && !guarded.isEmpty()) return false;
		if (getParams() == null || getParams().fleetSizes == null) return false;
		if (isInPreLaunchDelay()) return true;
		FGAction curr = getCurrentAction();
		return curr != null && (PREPARE_ACTION.equals(curr.getId()) || TRAVEL_ACTION.equals(curr.getId()));
	}

	/** Where the strike is now, in hyperspace: its first live fleet's place, else - never spawned - its route's; null with neither. */
	public org.lwjgl.util.vector.Vector2f hyperLocation() {
		for (CampaignFleetAPI fleet : getFleets()) {
			if (fleet != null && fleet.isAlive() && fleet.getContainingLocation() != null) {
				return fleet.getLocationInHyperspace();
			}
		}
		if (isSpawnedFleets()) return null;
		RouteManager.RouteData route = getRoute();
		if (route == null || route.getCurrent() == null) return null;
		try {
			return route.getInterpolatedHyperLocation();
		} catch (RuntimeException e) {
			// a segment with neither end: nowhere
			return null;
		}
	}

	/** The first world it is bound for, or null. */
	public MarketAPI firstTarget() {
		if (getParams() == null || getParams().raidParams == null) return null;
		for (MarketAPI target : getParams().raidParams.allowedTargets) {
			if (target != null && target.getPrimaryEntity() != null) return target;
		}
		return null;
	}

	/**
	 * RECALLED TO DEFEND (2026-10-04, the user): the strike turns for a hive
	 * system under attack. Its fleets leave the expedition, the heaviest
	 * first, each for the world still shortest of its need ({@code shortBy},
	 * counted down as they go), and join its garrison on arrival
	 * (ThreatColonyManager.sendToGarrison). A strike that never spawned is
	 * built where its route stands first, the bank settling the difference
	 * as at a spawn (spawnFleets). The expedition then ends as a withdrawal
	 * with nothing left to re-bank. Returns the fleet points sent; 0, and the
	 * strike untouched, when it could not be turned.
	 *
	 * <p>ONLY WHAT IS SHORT (2026-10-05, the user; postureRecallPartial):
	 * with {@code needFP} below the strike's strength only the fleets that
	 * cover it turn - the smallest that covers what is left, else the
	 * heaviest - and the rest sail on; an unspawned strike builds them an
	 * entry at a time (buildFirst). Before, 3,353 FP came home for a system
	 * 218 FP short (hw15c) and 90-94% of strikes never arrived.
	 */
	public float recallTo(Map<MarketAPI, Float> shortBy, float needFP) {
		if (!recallable() || shortBy == null || shortBy.isEmpty()) return 0f;
		org.lwjgl.util.vector.Vector2f at = hyperLocation();
		if (!isSpawnedFleets() && needFP < Float.MAX_VALUE) return recallUnspawned(shortBy, needFP, at);
		if (!isSpawnedFleets()) {
			if (getRoute() == null || getRoute().getCurrent() == null || getParams().fleetSizes.isEmpty()) return 0f;
			spawnFleets();
			setSpawnedFleets(true);
		}
		List<CampaignFleetAPI> turning = new ArrayList<CampaignFleetAPI>();
		for (CampaignFleetAPI fleet : getFleets()) {
			if (fleet != null && fleet.isAlive()) turning.add(fleet);
		}
		java.util.Collections.sort(turning, new java.util.Comparator<CampaignFleetAPI>() {
			public int compare(CampaignFleetAPI a, CampaignFleetAPI b) {
				return b.getFleetPoints() - a.getFleetPoints();
			}
		});
		float sent = 0f;
		while (!turning.isEmpty() && sent < needFP) {
			// heaviest first; of those that cover what is left, the smallest
			CampaignFleetAPI fleet = turning.get(0);
			for (CampaignFleetAPI f : turning) {
				if (f.getFleetPoints() >= needFP - sent) fleet = f;
			}
			turning.remove(fleet);
			MarketAPI to = shortest(shortBy);
			if (to == null) break;
			float most = shortBy.get(to);
			// vanilla places a built fleet on its route; one it could not place starts where the route stood
			if (fleet.getContainingLocation() == null) {
				if (at == null) at = to.getLocationInHyperspace();
				Global.getSector().getHyperspace().addEntity(fleet);
				fleet.setLocation(at.x, at.y);
			}
			if (!detach(fleet)) continue;
			float fp = fleet.getFleetPoints();
			if (!ThreatColonyManager.sendToGarrison(fleet, to)) {
				giveReturnAssignments(fleet); // refused: home by vanilla's road, not adrift
				continue;
			}
			ThreatPosture.noteTransfer(to, fleet);
			shortBy.put(to, most - fp);
			sent += fp;
		}
		// the rest sails on
		if (!getFleets().isEmpty() && sent >= needFP) return sent;
		// a withdrawal, not a defeat (addHiddenOriginStatus, vanilla's status)
		setFailedButNotDefeated(true);
		abort();
		return sent;
	}

	/** The world of {@code shortBy} furthest below its need, or null. */
	protected static MarketAPI shortest(Map<MarketAPI, Float> shortBy) {
		MarketAPI to = null;
		float most = -Float.MAX_VALUE;
		for (Map.Entry<MarketAPI, Float> e : shortBy.entrySet()) {
			if (e.getKey() == null || e.getKey().getPrimaryEntity() == null || e.getValue() == null) continue;
			if (e.getValue() > most) {
				most = e.getValue();
				to = e.getKey();
			}
		}
		return to;
	}

	/**
	 * A strike that never spawned gives up only what is short (recallTo):
	 * its entries are built one at a time where its route stands
	 * (buildFirst, the ledger settled as for a guard) and sent to the worlds
	 * shortest, until the need is covered. It sails on with what is left,
	 * and ends as a withdrawal when nothing is.
	 */
	protected float recallUnspawned(Map<MarketAPI, Float> shortBy, float needFP, org.lwjgl.util.vector.Vector2f at) {
		if (stillborn || ledgerHome == null || getParams().fleetSizes.isEmpty()) return 0f;
		float sent = 0f;
		while (sent < needFP && !getParams().fleetSizes.isEmpty()) {
			List<CampaignFleetAPI> built = buildFirst(null);
			if (built == null) break;
			for (CampaignFleetAPI fleet : built) {
				MarketAPI to = shortest(shortBy);
				if (to == null) to = getParams().source;
				if (to == null || to.getPrimaryEntity() == null) {
					giveReturnAssignments(fleet);
					continue;
				}
				org.lwjgl.util.vector.Vector2f from = at != null ? at : to.getLocationInHyperspace();
				Global.getSector().getHyperspace().addEntity(fleet);
				fleet.setLocation(from.x, from.y);
				detach(fleet);
				float fp = fleet.getFleetPoints();
				if (!ThreatColonyManager.sendToGarrison(fleet, to)) {
					giveReturnAssignments(fleet); // refused: home by vanilla's road, not adrift
					continue;
				}
				ThreatPosture.noteTransfer(to, fleet);
				Float was = shortBy.get(to);
				if (was != null) shortBy.put(to, was - fp);
				sent += fp;
			}
		}
		if (getParams().fleetSizes.isEmpty()) {
			setFailedButNotDefeated(true);
			abort();
		}
		return sent;
	}

	/**
	 * THE LANDING FLEET STAYS (2026-09-07, the purge's rule): the fleet whose
	 * pass landed or reinforced the front leaves the expedition for a Defend
	 * station over the world ({@link ThreatSwarmDefend}) - holding the orbit,
	 * bombarding only while the front cannot hold - and the rest sweep on.
	 * An unspawned strike leaves one of its fleets the same way (guardUnspawned).
	 * Knob: landingDefendEnabled.
	 */
	protected void stayOnDefend(CampaignFleetAPI fleet, MarketAPI market) {
		if (market == null) return;
		if (!ThreatIncConfig.landingDefendEnabled()) return;
		if (fleet == null) {
			guardUnspawned(market);
			return;
		}
		if (!detach(fleet)) return;
		if (ThreatSwarmDefend.attach(fleet, market, Factions.THREAT,
				getParams() != null ? getParams().source : null) == null) {
			giveReturnAssignments(fleet); // out of the group and refused: home, not adrift
		} else {
			noteGuard(market, 1, fleet.getFleetPoints());
		}
	}

	/** Worlds an unspawned strike has left a guard over (guardUnspawned): one each. */
	protected Set<String> guarded;

	// ------------------------------------------------------------------
	// THE STRIKE'S ACTIONS (the user, 2026-12-11, on a "Threat strike - Successful ... withdrawing" that had
	// landed 300 troops on Agiel and left 11 fleets over it: "would be good to see threat actions")
	// ------------------------------------------------------------------
	/** What the strike has done, in order, for its intel: event key -> line; a repeated event rewrites its line. */
	protected java.util.LinkedHashMap<String, String> actionLog;
	/** Market id -> {fleets, FP} the strike has left on guard over it. */
	protected Map<String, float[]> guardTally;

	/** Notes an action for the intel's Actions section. */
	protected void noteAction(String key, String line) {
		if (actionLog == null) actionLog = new java.util.LinkedHashMap<String, String>();
		actionLog.put(key, line);
	}

	/** Counts fleets left on guard over the world, and rewrites its Actions line. */
	protected void noteGuard(MarketAPI market, int fleets, float fp) {
		if (market == null || fleets <= 0) return;
		if (guardTally == null) guardTally = new HashMap<String, float[]>();
		float[] t = guardTally.get(market.getId());
		if (t == null) {
			t = new float[2];
			guardTally.put(market.getId(), t);
		}
		t[0] += fleets;
		t[1] += fp;
		noteAction("guard:" + market.getId(), "Left " + (int) t[0] + (t[0] == 1f ? " fleet" : " fleets") + ", "
				+ Misc.getWithDGS(Math.round(t[1])) + " FP, over " + market.getName() + ".");
	}

	/** The worlds the strike has left fleets over, "Agiel and Hadria"; null for none. */
	protected String guardedNames() {
		if (guardTally == null || guardTally.isEmpty()) return null;
		List<String> names = new ArrayList<String>();
		for (String id : guardTally.keySet()) {
			MarketAPI m = Global.getSector().getEconomy().getMarket(id);
			names.add(m != null ? m.getName() : id);
		}
		StringBuilder b = new StringBuilder();
		for (int i = 0; i < names.size(); i++) {
			if (i > 0) b.append(i == names.size() - 1 ? " and " : ", ");
			b.append(names.get(i));
		}
		return b.toString();
	}

	/** The Actions section: one line an action, in order. */
	protected void addActions(TooltipMakerAPI info, float opad) {
		if (actionLog == null || actionLog.isEmpty()) return;
		info.addSectionHeading("Actions", faction.getBaseUIColor(), faction.getDarkUIColor(),
				com.fs.starfarer.api.ui.Alignment.MID, opad);
		float pad = opad;
		for (String line : actionLog.values()) {
			info.addPara(line, pad);
			pad = 3f;
		}
	}

	/**
	 * Whether an unspawned strike has left every fleet it had over its landings
	 * (guardUnspawned): its remaining passes are nobody's, as a spawned strike's
	 * whose last fleet stayed.
	 */
	public boolean abstractSpent() {
		return !isSpawnedFleets() && guarded != null && !guarded.isEmpty()
				&& getParams() != null && getParams().fleetSizes != null && getParams().fleetSizes.isEmpty();
	}

	/**
	 * Every faction guards its landing on screen or off (the user, 2026-10-02):
	 * a strike far from the player never spawns, so before this its landing was
	 * left with no fleet over it and the strike went home (hw4: 117-174
	 * "ended unspawned" a run, Swarm defend only where the test save's parked
	 * fleet spawned strikes). Its first fleet - one params.fleetSizes entry,
	 * the pack spawnFleets would build - is built now over the world and put on
	 * Defend, as the spawned fleet that landed is. The entry leaves the strike,
	 * which keeps the rest of what it held; the bank pays the guard's points
	 * beyond its share or takes back what it fell short, as at a spawn, and the
	 * guard re-banks itself on despawn (bound to the ledger, finishFleet).
	 *
	 * <p>Its share of the fleets, not one (2026-10-04, strikeGuardWhole; guardShare):
	 * a spawned strike ends with every fleet over a front (joinDefend), and an
	 * unspawned one took the rest home - hw6b, a strike of 4,219 FP left 291 FP
	 * over Chicomoztoc and 325 over Coatl, a relief of 714 FP took each orbit,
	 * and 7-12 of 10-17 landings a run were overrun.
	 */
	protected void guardUnspawned(MarketAPI market) {
		if (isSpawnedFleets() || stillborn || ledgerHome == null) return;
		if (market.getPrimaryEntity() == null || market.getPrimaryEntity().getContainingLocation() == null) return;
		if (getParams() == null || getParams().fleetSizes == null || getParams().fleetSizes.isEmpty()) return;
		if (guarded != null && guarded.contains(market.getId())) return;
		int leave = ThreatIncConfig.strikeGuardWhole() ? guardShare(market) : 1;
		for (int n = 0; n < leave && !getParams().fleetSizes.isEmpty(); n++) {
			if (!guardOne(market)) break;
		}
	}

	/**
	 * Fleets an unspawned strike leaves over this landing: an even share of
	 * what it has left over the worlds it may still land on, this one among
	 * them, rounded up - and all of them once too few troops are aboard to land
	 * anywhere else, as a spawned strike's fleets with nothing left to land
	 * join a front it did land (joinDefend).
	 */
	protected int guardShare(MarketAPI market) {
		int fleets = getParams().fleetSizes.size();
		if (landable(null) < ThreatIncConfig.frontMinMarines() || getParams().raidParams == null) return fleets;
		int worlds = 0;
		for (MarketAPI target : getParams().raidParams.allowedTargets) {
			if (target == null || !target.isInEconomy() || target.getPrimaryEntity() == null) continue;
			if (Factions.THREAT.equals(target.getFactionId())) continue;
			if (target != market && guarded != null && guarded.contains(target.getId())) continue;
			worlds++;
		}
		return Math.max(1, (int) Math.ceil(fleets / (float) Math.max(1, worlds)));
	}

	/** Fleet memory: the remainder bank of {@link #buildFirst}'s trim, cleared at once. */
	protected static final String GUARD_TRIM_KEY = "$threatinc_guardTrim";

	/**
	 * Builds the first entry of an unspawned strike - the pack spawnFleets
	 * would have built for it, trimmed to its share of what the strike holds -
	 * and takes it out of the strike, the bank settling what is left over
	 * (guardOne, recallUnspawned). The fleets are in no location yet. Null
	 * when none was built; {@code out}, when given, gets the points built,
	 * the share and what the strike held.
	 */
	protected List<CampaignFleetAPI> buildFirst(float[] out) {
		List<Integer> sizes = getParams().fleetSizes;
		int planned = 0;
		for (Integer s : sizes) if (s != null) planned += s;
		Integer entry = sizes.get(0);
		float share0 = ledgerShare();
		float held = ledgerPaid * share0;
		if (entry == null || planned <= 0 || held <= 0f) return null;
		Float damage = getRoute() != null && getRoute().getExtra() != null ? getRoute().getExtra().damage : null;

		// the pack spawnFleets would have built for this entry
		List<Integer> pack = null;
		if (packs != null) {
			for (List<Integer> p : packs) {
				if (packSize(p) == entry) {
					pack = p;
					break;
				}
			}
		}
		// its share of what the strike holds, by what its swarms are expected to
		// weigh against the rest's: by size points the first, largest pack came
		// out at 1.35 times its share (run hw4d, 191 guards), the bank paying the rest
		float weight = entry, total = planned;
		if (pack != null) {
			float all = 0f;
			for (List<Integer> p : packs) all += estimateFP(p);
			float mine = estimateFP(pack);
			if (all > 0f && mine > 0f) {
				weight = mine;
				total = all;
			}
		}
		float share = held * weight / total;
		float before = ledgerBuilt;
		packsLeft = new ArrayList<List<Integer>>();
		if (pack != null) packsLeft.add(pack);
		overflow = new ArrayList<CampaignFleetAPI>();
		List<CampaignFleetAPI> built = new ArrayList<CampaignFleetAPI>();
		CampaignFleetAPI fleet = createFleet(entry, damage != null ? damage : 0f);
		if (fleet != null) built.add(fleet);
		for (CampaignFleetAPI extra : overflow) {
			finishFleet(extra);
			built.add(extra);
		}
		packsLeft = null;
		overflow = null;
		if (built.isEmpty()) return null;
		// THE LOSSES SHOW (the user, Pelesius 2026-12-05: "did they lose anything of their fleet?" - a 350 FP
		// strike lost 50 to the station, then left a 667 FP guard, the bank paying 219 to make the pack whole):
		// what is built over the share comes off, smallest hulls first, so the fleet left over the world is
		// what the strike has left of it. The pack's recipe ignores damage under 0.4 (specFor). removeShips,
		// not applyFleetLosses: these fleets are in no location yet, and the engine calls that not alive
		float over = (ledgerBuilt - before) - share;
		for (CampaignFleetAPI f : built) {
			if (over < 1f) break;
			float cut = ThreatGroundFronts.removeShips(f, over, null, GUARD_TRIM_KEY);
			f.getMemoryWithoutUpdate().unset(GUARD_TRIM_KEY);
			ledgerBuilt -= cut;
			over -= cut;
		}

		// the entry leaves the strike; fabricatedFP scales with the planned
		// points, so ledgerShare - and what the rest holds - is unchanged
		sizes.remove(0);
		if (pack != null) packs.remove(pack);
		if (planned > 0) fabricatedFP *= (planned - entry) / (float) planned;
		ledgerPaid = share0 > 0f ? Math.max(0f, ledgerPaid - share / share0) : ledgerPaid;
		float diff = (ledgerBuilt - before) - share;
		if (diff > 0f) {
			ThreatColonyManager.drawFP(ledgerHome, diff);
		} else if (diff < 0f) {
			ThreatColonyManager.creditHome(ledgerHome, -diff, ledgerNear());
		}
		if (out != null) {
			out[0] = ledgerBuilt - before;
			out[1] = share;
			out[2] = held;
		}
		return built;
	}

	/** One fleet of an unspawned strike - its first entry - built over the world and put on Defend (guardUnspawned); false when none was. */
	protected boolean guardOne(MarketAPI market) {
		float[] n = new float[3];
		List<CampaignFleetAPI> built = buildFirst(n);
		if (built == null) return false;
		if (guarded == null) guarded = new HashSet<String>();
		guarded.add(market.getId());

		com.fs.starfarer.api.campaign.SectorEntityToken world = market.getPrimaryEntity();
		for (CampaignFleetAPI guard : built) {
			world.getContainingLocation().addEntity(guard);
			guard.setLocation(world.getLocation().x, world.getLocation().y);
			if (ThreatSwarmDefend.attach(guard, market, Factions.THREAT,
					getParams().source) == null) {
				giveReturnAssignments(guard); // refused: home, not adrift
			} else {
				noteGuard(market, 1, guard.getFleetPoints());
			}
		}
		ThreatIncConfig.log("Strike guard over " + market.getName() + ": the unspawned strike leaves "
				+ built.size() + " fleet(s), " + (int) n[0] + " FP, on Defend ("
				+ (int) n[1] + " of its " + (int) n[2] + " held); " + getParams().fleetSizes.size() + " fleet(s) left");
		return true;
	}

	/**
	 * A fleet with nothing left to land joins the defence of a front the
	 * swarm did land - this world's, else the nearest of the sweep's -
	 * rather than duelling batteries over a world it can never take. False
	 * when there is no such front.
	 */
	protected boolean joinDefend(CampaignFleetAPI fleet, MarketAPI market) {
		if (fleet == null || !ThreatIncConfig.landingDefendEnabled()) return false;
		MarketAPI world = ownFrontWorld(market, fleet);
		if (world == null) return false;
		stayOnDefend(fleet, world);
		return !getFleets().contains(fleet);
	}

	/** This world if a Threat front stands on it, else the sweep's Threat-front world nearest the fleet, else null. */
	protected MarketAPI ownFrontWorld(MarketAPI market, CampaignFleetAPI fleet) {
		if (market != null && ThreatGroundFronts.isThreatOwned(ThreatGroundFronts.getFront(market.getId()))) {
			return market;
		}
		if (getParams() == null || getParams().raidParams == null) return null;
		MarketAPI best = null;
		float bestDist = Float.MAX_VALUE;
		for (MarketAPI target : getParams().raidParams.allowedTargets) {
			if (target == null || !target.isInEconomy() || target.getPrimaryEntity() == null) continue;
			if (!ThreatGroundFronts.isThreatOwned(ThreatGroundFronts.getFront(target.getId()))) continue;
			float dist = fleet != null && fleet.getContainingLocation() == target.getContainingLocation()
					? Misc.getDistance(fleet, target.getPrimaryEntity()) : Float.MAX_VALUE / 2f;
			if (dist < bestDist) {
				bestDist = dist;
				best = target;
			}
		}
		return best;
	}

	/**
	 * The siege as it stands, for the intel: each world's phase and passes
	 * spent, and the troops still aboard - the purge's own readout, mirrored,
	 * so the defender reads the landing off the strike, not off a surprise.
	 * The bombardment doctrine carries no troops, and its razing spends no
	 * pass until the world is gone: its phase alone.
	 */
	protected void addSiegeStatus(TooltipMakerAPI info) {
		if (getParams() == null || getParams().raidParams == null) return;
		boolean bombard = getParams().raidParams.bombardment != null;
		java.awt.Color h = Misc.getHighlightColor();
		if (getCurrentAction() != null && getCurrentAction() == raidAction) {
			int budget = Math.max(1, getParams().raidParams.raidsPerColony);
			CountingMap<MarketAPI> passes = raidAction instanceof FGRaidAction
					? ((FGRaidAction) raidAction).getRaidCount() : null;
			for (MarketAPI target : getParams().raidParams.allowedTargets) {
				if (target == null || !target.isInEconomy()) continue;
				if (bombard) {
					info.addPara(target.getName() + ": %s.", 3f, h, phase(target));
					continue;
				}
				int used = passes != null ? passes.getCount(target) : 0;
				info.addPara(target.getName() + ": %s, %s passes.", 3f, h, phase(target),
						used + "/" + budget);
			}
		}
		if (!bombard) info.addPara("Aboard: %s troops.", 3f, h, Misc.getWithDGS((int) getTroopsAboard()));
	}

	/** What the strike is doing to this world right now. */
	protected String phase(MarketAPI market) {
		BombardType bombard = getParams() != null && getParams().raidParams != null
				? getParams().raidParams.bombardment : null;
		if (bombard != null) {
			boolean razing = bombard == BombardType.SATURATION;
			if (passesDone(market)) return razing ? "razed as far as it goes" : "bombarded";
			if (ThreatGroundFronts.orbitContestedFor(Factions.THREAT, market)) return "fighting for the orbit";
			return razing ? "razing from orbit" : "bombarding its defences";
		}
		ThreatGroundFronts.GroundFront front = ThreatGroundFronts.getFront(market.getId());
		if (ThreatGroundFronts.isThreatOwned(front)) {
			return "landed " + Misc.getWithDGS(Math.round(front.marines)) + " troops";
		}
		if (front != null) return "another army ashore";
		if (ThreatGroundFronts.orbitContestedFor(Factions.THREAT, market)) return "fighting for the orbit";
		return ThreatGroundFronts.landingPhase(market, abstractLanding(market), "suppressing the defences",
				abstractOrbitDone(market));
	}

	/** Whether every pass the world had is spent. */
	protected boolean passesDone(MarketAPI market) {
		if (!(raidAction instanceof FGRaidAction) || getParams() == null || getParams().raidParams == null) return false;
		return ((FGRaidAction) raidAction).getRaidCount().getCount(market) >= getParams().raidParams.raidsPerColony;
	}

	/**
	 * What fraction of the expedition is still flying: surviving fleet points
	 * over the points spawned when the fleets are real, or one minus the
	 * route's accumulated damage while they are abstract.
	 */
	protected float survivingStrength(CampaignFleetAPI fleet) {
		if (fleet != null || isSpawnedFleets()) {
			if (totalFPSpawned <= 0f) return 1f;
			float fp = 0f;
			for (CampaignFleetAPI curr : getFleets()) {
				if (curr == null || !curr.isAlive() || curr.isExpired()) continue;
				fp += curr.getFleetPoints();
			}
			return Math.max(0f, Math.min(1f, fp / totalFPSpawned));
		}
		try {
			if (getRoute() != null && getRoute().getExtra() != null
					&& getRoute().getExtra().damage != null) {
				return Math.max(0f, Math.min(1f, 1f - getRoute().getExtra().damage));
			}
		} catch (Throwable t) {
			// no route yet - the expedition is untouched
		}
		return 1f;
	}

	/**
	 * File the strike with the rest of the incursion intel, not just under
	 * the generic Military tab where nobody thinks to look for it.
	 */
	@Override
	public java.util.Set<String> getIntelTags(com.fs.starfarer.api.ui.SectorMapAPI map) {
		java.util.Set<String> tags = super.getIntelTags(map);
		tags.add(ThreatIncursionIntel.TAG_THREAT);
		return tags;
	}

	/**
	 * Tell the player the counterplay exists - the hive equivalent of
	 * vanilla's "disrupting the military facilities ... will abort the raid"
	 * line, which never shows for strikes because hive colonies run forges,
	 * not military bases. See {@link IncursionManager#abortStrikesFrom}.
	 */
	@Override
	protected void addStatusSection(com.fs.starfarer.api.ui.TooltipMakerAPI info,
			float width, float height, float opad) {
		// done, with fleets left over its worlds: vanilla's "withdrawing ... until return" is not what happened
		boolean over = isEnding() || isEnded() || isAborted() || isSucceeded() || isFailed();
		if (originKnown() && !(over && guardedNames() != null)) {
			super.addStatusSection(info, width, height, opad);
		} else {
			addHiddenOriginStatus(info, width, height, opad);
		}
		addActions(info, opad);
		if (over) return;
		addSiegeStatus(info);
		if (!ThreatIncConfig.strikeRecallEnabled()) return;
		com.fs.starfarer.api.campaign.econ.MarketAPI source =
				getParams() != null ? getParams().source : null;
		if (source == null) return;
		// the counterplay needs the forge found first
		if (isPreparing() && !originKnown()) return;
		if (!com.fs.starfarer.api.impl.campaign.ids.Factions.THREAT
				.equals(source.getFactionId())) return;
		if (isPreparing()) {
			info.addPara("The expedition is still being fabricated and fueled at "
					+ "%s. Disrupt the colony's forge or its Swarm Nexus - a raid will do - "
					+ "or bombard or destroy the colony before the fleets depart, and the "
					+ "operation is stillborn.", opad,
					com.fs.starfarer.api.util.Misc.getHighlightColor(), source.getName());
		} else {
			info.addPara("The expedition has departed and is %s - nothing done to its staging "
					+ "colony will turn it back now. It can only be met in space, or its "
					+ "target defended.", opad,
					com.fs.starfarer.api.util.Misc.getNegativeHighlightColor(), "autonomous");
		}
	}

	// ------------------------------------------------------------------
	// the fog (ThreatScouts): a strike does not say where it came from
	// ------------------------------------------------------------------

	/** Whether the player may be told where this strike came from. */
	protected boolean originKnown() {
		if (ThreatIncConfig.debugMode() || !ThreatIncConfig.hiveFogOfWar()) return true;
		MarketAPI source = getParams() != null ? getParams().source : null;
		if (source == null || source.getStarSystem() == null) return true;
		return ThreatIncData.discoveredSystems().contains(source.getStarSystem().getId());
	}

	@Override
	public com.fs.starfarer.api.campaign.SectorEntityToken getMapLocation(
			com.fs.starfarer.api.ui.SectorMapAPI map) {
		if (!originKnown()) return getDestination();
		return super.getMapLocation(map);
	}

	@Override
	public List<com.fs.starfarer.api.campaign.comm.IntelInfoPlugin.ArrowData> getArrowData(
			com.fs.starfarer.api.ui.SectorMapAPI map) {
		if (!originKnown()) return null;
		return super.getArrowData(map);
	}

	@Override
	protected void addETABulletPoints(String destName, java.awt.Color destHL, boolean withDepartedText,
			float eta, ETAType type, TooltipMakerAPI info, java.awt.Color tc, float initPad) {
		if (type == ETAType.RETURNING && !originKnown()) {
			destName = "its hive";
			destHL = null;
		}
		super.addETABulletPoints(destName, destHL, withDepartedText, eta, type, info, tc, initPad);
	}

	/** Vanilla's status section with the staging world left out. */
	protected void addHiddenOriginStatus(TooltipMakerAPI info, float width, float height, float opad) {
		com.fs.starfarer.api.impl.campaign.intel.group.FGAction curr = getCurrentAction();
		if (curr == null && !isEnding() && !isSucceeded()) return;
		info.addSectionHeading("Status", faction.getBaseUIColor(), faction.getDarkUIColor(),
				com.fs.starfarer.api.ui.Alignment.MID, opad);
		String noun = getNoun();
		String forces = getForcesNoun();
		if (isEnding() && !isSucceeded()) {
			if ((isFailed() || isAborted()) && !isFailedButNotDefeated()) {
				info.addPara("The " + forces + " have been defeated and any "
						+ "remaining ships are retreating in disarray.", opad);
			} else {
				info.addPara("The " + forces + " are withdrawing.", opad);
			}
		} else if ((isEnding() || isSucceeded()) && guardedNames() != null) {
			boolean rest = !getFleets().isEmpty();
			info.addPara("The " + noun + " was successful. Its fleets stay over %s" + (rest ? "; the rest are withdrawing." : "."),
					opad, Misc.getHighlightColor(), guardedNames());
		} else if (isEnding() || isSucceeded()) {
			info.addPara("The " + noun + " was successful and the " + forces + " are withdrawing.", opad);
		} else if (isInPreLaunchDelay() || PREPARE_ACTION.equals(curr.getId())) {
			info.addPara("The " + noun + " is being prepared at an unknown hive world.", opad);
		} else if (TRAVEL_ACTION.equals(curr.getId())) {
			info.addPara("Traveling to the " + raidAction.getWhere().getNameWithLowercaseTypeShort()
					+ " from an unknown hive world.", opad);
		} else if (RETURN_ACTION.equals(curr.getId())) {
			info.addPara("Returning to its hive.", opad);
		} else if (PAYLOAD_ACTION.equals(curr.getId())) {
			addPayloadActionStatus(info, width, height, opad);
		}
	}

	// ------------------------------------------------------------------
	// the fabrication ledger (2026-09-29: closed economy)
	// ------------------------------------------------------------------
	//
	// The strike is paid for: the mustered swarms' fleet points, plus what
	// the source colony's bank drew for the re-embodied fleets weighing more
	// (IncursionManager.launchStrike). When the fleets spawn, the bank settles
	// the difference between what they came out at and what the strike still
	// held (its route damage and hulls broken into troops taken off). What
	// survives goes back into the bank: each spawned fleet as it despawns
	// home (ThreatColonyManager.bindToLedger, once per fleet), or - a strike
	// that never spawned - its abstract remainder when it ends (notifyEnding).
	// Losses are real. A strike from before the ledger (ledgerHome null) is
	// left as it was.

	/** Market id whose bank paid for the strike; null for a strike from before the ledger. */
	protected String ledgerHome;
	/** Fleet points the strike was paid: the mustered swarms plus any excess drawn. */
	protected float ledgerPaid;
	/** Fleet points createFleet built. */
	protected float ledgerBuilt;
	/** The spawn-time settle has run. */
	protected boolean ledgerSpawned;
	/** The end-time settle has run. */
	protected boolean ledgerClosed;

	/** Books the strike on its source colony's bank: paid is what the swarms and the excess drawn came to. */
	public void setLedger(String homeMarketId, float paid) {
		ledgerHome = homeMarketId;
		ledgerPaid = Math.max(0f, paid);
	}

	public float getLedgerPaid() {
		return ledgerPaid;
	}

	/** Fleet points the strike holds while it flies unspawned - an abstract route, or still mustering - and 0 once spawned or over. */
	public float abstractFP() {
		if (ledgerHome == null || stillborn || isSpawnedFleets() || isEnding() || isEnded()) return 0f;
		return ledgerPaid * ledgerShare();
	}

	/** {fabricators, escort tier} of the fleet createFleet builds for an expedition size, at the damage it spawns with. */
	public static int[] specFor(int size, float damage) {
		FabricatorEscortStrength strength;
		int fabricators = 0;
		if (size <= 4) {
			strength = FabricatorEscortStrength.LOW;
		} else if (size <= 6) {
			strength = FabricatorEscortStrength.MEDIUM;
		} else if (size <= 8) {
			strength = FabricatorEscortStrength.HIGH;
		} else {
			strength = FabricatorEscortStrength.HIGH;
			fabricators = 1; // the armada brings a fabricator
		}
		// heavy pre-spawn damage downgrades the swarm a tier
		if (damage > 0.4f && strength != FabricatorEscortStrength.LOW) {
			strength = FabricatorEscortStrength.values()[strength.ordinal() - 1];
			fabricators = 0;
		}
		return new int[] { fabricators, strength.ordinal() };
	}

	/**
	 * What swarms of these expedition sizes (one size a swarm - never a packed
	 * fleet's total) are expected to come out at: the strike job's learned
	 * mean (ThreatColonyManager.swarmCostEstimate).
	 */
	public static float estimateFP(List<Integer> sizes) {
		float fp = 0f;
		if (sizes == null) return fp;
		for (Integer size : sizes) {
			if (size != null) {
				fp += ThreatColonyManager.swarmCostEstimate(ThreatFleetComposer.JOB_STRIKE, specFor(size, 0f));
			}
		}
		return fp;
	}

	// ------------------------------------------------------------------
	// packing: fewer, fuller fleets (2026-09-29 review)
	// ------------------------------------------------------------------
	//
	// A strike used to fly a fleet a mustered swarm - dozens of fleets from a
	// rich hive. Its swarms now fly packed into fleets of up to
	// maxShipsInAIFleet ships: params.fleetSizes holds one entry a FLEET, the
	// sum of its swarms' sizes (so every reader of the sizes' sum - troops,
	// route strength, the board's FP - reads the same total as before, and
	// every reader of the count reads real fleets), and packs holds which
	// swarms each entry is. createFleet builds the entry's swarms and merges
	// them; a swarm the fleet has no room for after all (an archetype's hull
	// mix ran to more ships than the estimate) takes the field as a fleet of
	// its own. Nothing is added or lost: the same swarms at the same sizes.

	/** The swarms (expedition sizes) each fleet embodies: one list a params.fleetSizes entry, summing to it. Null for a strike from before packing (a fleet a swarm). */
	protected List<List<Integer>> packs;
	/** packs not yet built by this spawn; not saved. */
	protected transient List<List<Integer>> packsLeft;
	/** Swarms a packed fleet had no room for in this spawn, fleets of their own placed after the rest; not saved. */
	protected transient List<CampaignFleetAPI> overflow;

	public void setPacks(List<List<Integer>> packs) {
		this.packs = packs;
	}

	/**
	 * The most ships a swarm of this spec rolls: vanilla's createThreatFleet
	 * escort ranges at their tops (7 / 11 / 27 / 26 at LOW / MEDIUM / HIGH /
	 * MAXIMUM) plus its fabricators. spec[1] is the FabricatorEscortStrength
	 * ordinal, which starts at NONE. What a launch packs by, so a pack fits
	 * whatever vanilla rolls; createFleet checks the real count.
	 */
	public static int shipsEstimate(int[] spec) {
		int[] byTier = { 0, 7, 11, 27, 26 }; // NONE, LOW, MEDIUM, HIGH, MAXIMUM
		return byTier[Math.max(0, Math.min(byTier.length - 1, spec[1]))] + Math.max(0, spec[0]);
	}

	/**
	 * A strike's swarms (an expedition size each) packed into as few fleets as
	 * the fleet cap allows (ThreatIncConfig.fleetMaxFP, 2026-10-29; was vanilla's
	 * maxShipsInAIFleet in ships): biggest first, each into the first fleet with
	 * room for its expected points (swarmCostEstimate), else a fleet of its own.
	 * Every swarm goes into exactly one fleet, so it ends.
	 */
	public static List<List<Integer>> pack(List<Integer> sizes) {
		List<Integer> sorted = new ArrayList<Integer>();
		for (Integer size : sizes) {
			if (size != null) sorted.add(size);
		}
		java.util.Collections.sort(sorted, java.util.Collections.reverseOrder());
		List<List<Integer>> out = new ArrayList<List<Integer>>();
		List<Float> fp = new ArrayList<Float>();
		for (int size : sorted) {
			float s = ThreatColonyManager.swarmCostEstimate(ThreatFleetComposer.JOB_STRIKE, specFor(size, 0f));
			int at = -1;
			for (int i = 0; i < out.size() && at < 0; i++) {
				if (ThreatIncConfig.fitsFleet(fp.get(i), s)) at = i;
			}
			if (at < 0) {
				out.add(new ArrayList<Integer>());
				fp.add(0f);
				at = out.size() - 1;
			}
			out.get(at).add(size);
			fp.set(at, fp.get(at) + s);
		}
		return out;
	}

	/** A pack's params.fleetSizes entry: its swarms' sizes summed. */
	public static int packSize(List<Integer> pack) {
		int sum = 0;
		for (Integer size : pack) {
			if (size != null) sum += size;
		}
		return sum;
	}

	/** Takes the next unbuilt pack whose entry is this size; null for a strike from before packing. */
	protected List<Integer> takePack(int size) {
		if (packsLeft == null) return null;
		for (int i = 0; i < packsLeft.size(); i++) {
			if (packSize(packsLeft.get(i)) == size) return packsLeft.remove(i);
		}
		return null;
	}

	// ------------------------------------------------------------------
	// stillborn (IncursionManager.abortStrikesFrom)
	// ------------------------------------------------------------------

	/** Broken in preparation: what was paid for it is forfeit. */
	protected boolean stillborn;

	/**
	 * The forge building the strike was broken before it departed: it is
	 * stillborn, and the hive loses what it mustered and paid - nothing is
	 * re-banked when it ends (notifyEnding), and fleets already embodied in
	 * orbit are unbound before vanilla's abort sends them off to despawn.
	 * Call before abort().
	 */
	public void markStillborn() {
		stillborn = true;
		for (CampaignFleetAPI fleet : getFleets()) ThreatColonyManager.unbindLedger(fleet);
		if (spawning != null) {
			for (CampaignFleetAPI fleet : spawning) ThreatColonyManager.unbindLedger(fleet);
		}
	}

	public boolean isStillborn() {
		return stillborn;
	}

	/**
	 * Share of what was paid the strike still holds while it has not spawned:
	 * one less its route damage, less the hulls broken into troops
	 * (fabricatedFP, on the planned sizes' scale).
	 */
	/** What the strike fights with now: its live fleets' points, or, never spawned, its planned points less route damage. */
	protected float fightingFP() {
		float fp = 0f;
		if (isSpawnedFleets()) {
			for (CampaignFleetAPI fleet : getFleets()) {
				if (fleet != null && fleet.isAlive()) fp += fleet.getFleetPoints();
			}
			return fp;
		}
		if (getParams() != null && getParams().fleetSizes != null) {
			for (Integer size : getParams().fleetSizes) {
				if (size != null) fp += size * ThreatGroundFronts.ABSTRACT_FP_PER_POINT;
			}
		}
		float damage = getRoute() != null && getRoute().getExtra() != null && getRoute().getExtra().damage != null
				? getRoute().getExtra().damage : 0f;
		return fp * Math.max(0f, 1f - damage);
	}

	protected float ledgerShare() {
		float planned = 0f;
		if (getParams() != null && getParams().fleetSizes != null) {
			for (Integer size : getParams().fleetSizes) {
				if (size != null) planned += size * ThreatGroundFronts.ABSTRACT_FP_PER_POINT;
			}
		}
		float share = 1f;
		try {
			if (getRoute() != null && getRoute().getExtra() != null && getRoute().getExtra().damage != null) {
				share -= getRoute().getExtra().damage;
			}
		} catch (Throwable t) {
			// no route: untouched
		}
		if (planned > 0f) share -= fabricatedFP / planned;
		return Math.max(0f, Math.min(1f, share));
	}

	/** The source's primary entity, to find the nearest live colony when the source is gone. */
	protected com.fs.starfarer.api.campaign.SectorEntityToken ledgerNear() {
		return getParams() != null && getParams().source != null ? getParams().source.getPrimaryEntity() : null;
	}

	/**
	 * Vanilla spawns the whole group at once, near the player: the fleets
	 * createFleet built are settled against what the strike still held - the
	 * bank pays what they weigh beyond it, and takes back what they fell short.
	 * A packed fleet's swarms that had no room in it take the field after the
	 * rest as fleets of their own, and the passes grow with them.
	 */
	@Override
	protected void spawnFleets() {
		ledgerBuilt = 0f;
		packsLeft = packs != null ? new ArrayList<List<Integer>>(packs) : null;
		overflow = new ArrayList<CampaignFleetAPI>();
		super.spawnFleets();
		for (CampaignFleetAPI fleet : overflow) {
			// placed as vanilla places the rest (GenericRaidFGI.spawnFleets)
			finishFleet(fleet);
			if (route != null) {
				setLocationAndCoordinates(fleet, route.getCurrent());
				fleets.add(fleet);
			}
		}
		if (!overflow.isEmpty() && getParams() != null && getParams().raidParams != null
				&& getParams().raidParams.bombardment == null) {
			// a pass for every fleet's cargo (IncursionManager.expeditionPasses)
			getParams().raidParams.raidsPerColony = Math.max(getParams().raidParams.raidsPerColony,
					IncursionManager.expeditionPasses(fleets.size()));
		}
		ThreatIncConfig.log("Strike spawned as " + fleets.size() + " fleet(s)"
				+ (overflow.isEmpty() ? "" : ", " + overflow.size() + " of them swarms a packed fleet had no room for"));
		packsLeft = null;
		overflow = null;
		// stillborn, what it was paid is forfeit already: nothing drawn or given back
		if (ledgerHome == null || ledgerSpawned || stillborn) return;
		ledgerSpawned = true;
		float held = ledgerPaid * ledgerShare();
		float diff = ledgerBuilt - held;
		if (diff > 0f) {
			ThreatColonyManager.drawFP(ledgerHome, diff);
		} else if (diff < 0f) {
			ThreatColonyManager.creditHome(ledgerHome, -diff, ledgerNear());
		}
		ThreatIncConfig.log("Strike ledger: spawned " + (int) ledgerBuilt + " FP against " + (int) held
				+ " held (" + (int) ledgerPaid + " paid); bank " + (diff >= 0f ? "drew " : "got back ")
				+ (int) Math.abs(diff));
	}

	/**
	 * The strike is over. Spawned, its fleets settle themselves as they come
	 * home; any still waiting to be placed (vanilla's incremental spawn, cut
	 * short) never flew and settle here. Never spawned, what it still held
	 * goes back into the bank now. Stillborn, nothing does (markStillborn).
	 * Once.
	 */
	@Override
	protected void notifyEnding() {
		super.notifyEnding();
		reportMet();
		if (ledgerHome == null || ledgerClosed) return;
		ledgerClosed = true;
		if (stillborn) {
			ThreatIncConfig.log("Strike ledger: stillborn, " + (int) (ledgerPaid * ledgerShare()) + " of "
					+ (int) ledgerPaid + " FP forfeit");
			return;
		}
		if (isSpawnedFleets()) {
			// vanilla takes a fleet off this list as it places it
			if (spawning != null) {
				for (CampaignFleetAPI fleet : new ArrayList<CampaignFleetAPI>(spawning)) {
					ThreatColonyManager.settleLedger(fleet, false);
				}
			}
			return;
		}
		float fp = ledgerPaid * ledgerShare();
		String to = ThreatColonyManager.creditHome(ledgerHome, fp, ledgerNear());
		ThreatIncConfig.log("Strike ledger: ended unspawned, " + (int) fp + " of " + (int) ledgerPaid
				+ " FP re-banked" + (fp < 0.5f ? " - nothing was left of it" : to == null ? " - no hive left, lost" : ""));
	}

	/**
	 * One params.fleetSizes entry: its pack's swarms (takePack; a strike from
	 * before packing, the one swarm the size is) built one by one and merged
	 * into one fleet while it has room under maxShipsInAIFleet. A swarm it has
	 * no room for goes to the overflow (spawnFleets).
	 */
	@Override
	protected CampaignFleetAPI createFleet(int size, float damage) {
		List<Integer> pack = takePack(size);
		if (pack == null) pack = java.util.Collections.singletonList(size);
		CampaignFleetAPI fleet = null;
		for (Integer swarmSize : pack) {
			CampaignFleetAPI swarm = createSwarm(swarmSize, damage);
			if (swarm == null) continue;
			if (fleet == null) {
				fleet = swarm;
			} else if (ThreatIncConfig.fitsFleet(fleet.getFleetPoints(), swarm.getFleetPoints())) {
				ThreatColonyManager.mergeInto(fleet, swarm);
			} else {
				stowOverflow(swarm);
			}
		}
		if (fleet != null) finishFleet(fleet);
		return fleet;
	}

	/** A swarm a packed fleet had no room for under the fleet cap: into an overflow fleet with room, else a fleet of its own. */
	protected void stowOverflow(CampaignFleetAPI swarm) {
		if (overflow == null) overflow = new ArrayList<CampaignFleetAPI>();
		float fp = swarm.getFleetPoints();
		for (CampaignFleetAPI curr : overflow) {
			if (ThreatIncConfig.fitsFleet(curr.getFleetPoints(), fp)) {
				ThreatColonyManager.mergeInto(curr, swarm);
				return;
			}
		}
		overflow.add(swarm);
	}

	/** One swarm of an expedition size, at the damage the strike spawns with; its cost is learned for the strike job. */
	protected CampaignFleetAPI createSwarm(int size, float damage) {
		int[] spec = specFor(size, damage);
		// the staging world's reclaimed-hull ledger fills the archetype's converted groups
		CampaignFleetAPI swarm = ThreatFleetComposer.create(ThreatFleetComposer.JOB_STRIKE,
				spec[0], FabricatorEscortStrength.values()[spec[1]], getRandom(), getParams().source);
		if (swarm != null) {
			ThreatColonyManager.learnSwarmCost(ThreatFleetComposer.JOB_STRIKE, spec, swarm.getFleetPoints());
		}
		return swarm;
	}

	/** A built strike fleet, whole: booked on the ledger, and fitted out for the job. */
	protected void finishFleet(CampaignFleetAPI fleet) {
		// a stillborn strike's fleets fly home unbound: what it was paid is forfeit
		if (ledgerHome != null && !stillborn) {
			ledgerBuilt += fleet.getFleetPoints();
			ThreatColonyManager.bindToLedger(fleet, ledgerHome);
		}

		// the swarm has no fuel economy: the doctrine's slices pay no fuel
		// (saturationPass), and wherever vanilla's own bombardment still asks,
		// it gates on fuel the fleet doesn't carry - a large (summed per member)
		// FLEET_BOMBARD_COST_REDUCTION zeroes that cost
		for (FleetMemberAPI member : fleet.getFleetData().getMembersListCopy()) {
			member.getStats().getDynamic().getMod(Stats.FLEET_BOMBARD_COST_REDUCTION)
					.modifyFlat("threatinc_strike", 100000f);
		}
		// An expedition is on a job. The swarm's fleet factory stamps every
		// Threat fleet ALLOW_LONG_PURSUIT (DisposableThreatFleetManager),
		// which turns one defender breaking off into a crossing of the
		// sector; a human raid fleet has no such reflex and neither does
		// this one. What aggression it gets is the siege leash's to grant,
		// in the orbit it is fighting for and nowhere else.
		fleet.getMemoryWithoutUpdate().unset(com.fs.starfarer.api.impl.campaign.ids.MemFlags
				.MEMORY_KEY_ALLOW_LONG_PURSUIT);
		// let the player see the incursion coming rather than only when it
		// arrives (our fleets lack the vanilla behavior script that would
		// otherwise restore detection range for a sensor-mod-equipped player)
		ThreatColonyManager.makeDetectable(fleet);
	}
}
