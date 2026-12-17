package threatinc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.FleetAssignment;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.PlanetAPI;
import com.fs.starfarer.api.campaign.RepLevel;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.econ.Industry;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.listeners.ColonyDecivListener;
import com.fs.starfarer.api.campaign.listeners.ColonyPlayerHostileActListener;
import com.fs.starfarer.api.impl.campaign.command.WarSimScript;
import com.fs.starfarer.api.impl.campaign.fleets.FleetFactoryV3;
import com.fs.starfarer.api.impl.campaign.fleets.FleetParamsV3;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.FleetTypes;
import com.fs.starfarer.api.impl.campaign.ids.MemFlags;
import com.fs.starfarer.api.impl.campaign.intel.events.RemnantHostileActivityFactor;
import com.fs.starfarer.api.impl.campaign.intel.group.FGRaidAction.FGRaidType;
import com.fs.starfarer.api.impl.campaign.intel.group.FleetGroupIntel;
import com.fs.starfarer.api.impl.campaign.intel.group.GenericRaidFGI;
import com.fs.starfarer.api.impl.campaign.intel.group.GenericRaidFGI.GenericRaidParams;
import com.fs.starfarer.api.impl.campaign.missions.FleetCreatorMission;
import com.fs.starfarer.api.impl.campaign.missions.FleetCreatorMission.FleetStyle;
import com.fs.starfarer.api.impl.campaign.missions.hub.HubMissionWithTriggers.ComplicationRepImpact;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.MarketCMD.BombardType;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.MarketCMD.TempData;
import com.fs.starfarer.api.util.IntervalUtil;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.api.util.WeightedRandomPicker;

/**
 * The incursion clock. Once the Threat is woken (vanilla story flags), seeds
 * infestations on the uninhabited fringe, dispatches Seeding Swarms that found
 * real fabrication colonies, grows those colonies into a self-contained hive
 * economy, and - in later phases - launches strikes against inhabited worlds,
 * converting the dead ones into new colonies. A hive dies only to a siege
 * won on the ground - never to a timer, and never from orbit: saturation
 * takes no size off it (ThreatRazing.razes).
 */
public class IncursionManager implements EveryFrameScript, ColonyDecivListener,
		ColonyPlayerHostileActListener,
		com.fs.starfarer.api.campaign.listeners.MarineLossesStatModifier {

	public static final String KEY_STRIKES = "threatinc_activeStrikes";
	public static final String KEY_PURGES = "threatinc_activePurges";
	public static final String TRIGGER_SENSOR_MODS = "$hasThreatDetectionSensorMods";
	public static final String TRIGGER_ENCOUNTERED = "$encounteredThreat";
	public static final String TRIGGER_ONESLAUGHT = "$foundOneslaught";

	protected IntervalUtil interval = new IntervalUtil(0.4f, 0.6f); // days between checks
	protected float daysSinceTick = 999f; // run the first tick immediately on start
	/**
	 * Fleet points per point of response difficulty: the 0-10 difficulty scale
	 * kept for config compatibility, but paid out in real FP - max difficulty
	 * is a ~250 FP battle group, not a vanilla "standard fleet".
	 */
	public static final float FP_PER_RESPONSE_DIFFICULTY = 25f;

	protected Random random = new Random();

	// Last pre-interaction player reputation with each faction that cares about
	// atrocities, captured every unpaused frame while no dialog is open. When the
	// player saturation-bombs a Threat colony, vanilla MarketCMD has already
	// applied the atrocity penalty by the time our listener fires, so we restore
	// these snapshotted values to undo it. Transient - only meaningful within the
	// frames immediately before a bombardment, never serialized.
	protected transient Map<String, Float> atrocityRepSnapshot;
	/** Set once the bootstrap heal has run this session (transient: every load runs it). */
	protected transient boolean bootstrapHealed;

	public boolean isDone() {
		return false;
	}

	public boolean runWhilePaused() {
		return false;
	}

	/** The live manager (transient, re-created each load), for static callers such as retaliation. */
	protected static IncursionManager instance;

	public void advance(float amount) {
		instance = this;
		float days = Global.getSector().getClock().convertToDays(amount);

		// The engine renders intel but never advances it: an IntelInfoPlugin's
		// advance() only runs if some script drives it. Vanilla self-advancing
		// intel registers itself via Global.getSector().addScript(this) (see
		// RaidIntel) or is driven by its owning manager (BaseEventManager);
		// this mod's intel does neither, so every lifecycle that lives in
		// advanceImpl - mission payouts, expiry, endAfterDelay cleanup - would
		// otherwise never run. Driven here, manager-style, every frame; intel
		// already standing in old saves is picked up with no migration.
		advanceModIntel(amount);

		// per-frame: Defense Swarms snap back to their colony when lured out
		// of position - the interval throttle below is far too slow to stop a
		// kiting run (see GARRISON_LEASH_RADIUS)
		if (ThreatIncConfig.enabled()) {
			ThreatColonyManager.enforceGarrisonLeash();
			// a reinforcement that fought on arrival and was drawn off is walked back the same way
			ThreatColonyManager.enforceReinforcementLeash();
			// and a garrison swarm's fight near its world pulls the rest of the garrison in
			ThreatGarrisonMuster.advance();
			// and the relief over an invaded world is weighed and fights as one
			ThreatReliefMuster.advance();
			// Support / Defend fleets and the swarm's stations keep to their orbit the same way
			ThreatFleetOrders.enforceLeash();
			ThreatSwarmDefend.enforceLeash();
		}

		// Every-frame, ahead of the interval throttle: keep a fresh snapshot of
		// player reputation with the factions that punish atrocities. When the
		// player saturation-bombs a Threat colony, vanilla MarketCMD applies the
		// atrocity penalty before our listener can run, so we restore these
		// pre-bombardment values afterward. Frozen while a dialog is open (see
		// updateAtrocityRepSnapshot) so it always holds the pre-strike numbers.
		if (ThreatIncConfig.enabled() && ThreatIncConfig.bombardNoAtrocity()) {
			updateAtrocityRepSnapshot();
		}

		interval.advance(days);
		if (!interval.intervalElapsed()) return;

		// the player's calls for aid are looked at daily (ThreatAidRequests.tick paces itself by aidRequestCheckDays), not on the
		// 30-day tick below - there every faction sat "not looked at yet" for weeks (the user, 2026-10-29 night: "no one is responding")
		if (ThreatIncConfig.enabled()) ThreatAidRequests.tick(random);

		if (!ThreatIncConfig.enabled()) return;

		// testing aid: grant the Mk.I sensor mods (10x detection vs Threat) that a
		// normal playthrough would have earned before the incursion ever starts
		if (ThreatIncConfig.debugGrantSensorMods()
				&& Global.getSector().getPlayerFleet() != null
				&& !Global.getSector().getPlayerFleet().getMemoryWithoutUpdate().getBoolean(TRIGGER_SENSOR_MODS)) {
			Global.getSector().getPlayerFleet().getMemoryWithoutUpdate().set(TRIGGER_SENSOR_MODS, true);
			ThreatIncConfig.log("Debug: granted Threat detection sensor mods.");
		}
		// testing aid: no fleet stops for the player's, so an unattended run is
		// never held by an encounter dialog (2026-10-01: a Threat strike caught
		// the new-game test fleet in Corvus and the clock sat stopped). Two days
		// at a time, so switching it off lets it lapse
		if (ThreatIncConfig.debugPlayerIgnored() && Global.getSector().getPlayerFleet() != null) {
			Global.getSector().getPlayerFleet().getMemoryWithoutUpdate()
					.set(com.fs.starfarer.api.impl.campaign.ids.MemFlags.FLEET_IGNORED_BY_OTHER_FLEETS, true, 2f);
		}

		// old-layout saves must be migrated before anything touches colony data
		if (ThreatIncData.isStarted()) {
			ThreatColonyManager.migrateLegacyData(random);
			// backfill the rare-economy flag for saves started before it existed
			if (Global.getSector().getPersistentData().get(ThreatIncData.KEY_RARE_ECONOMY) == null) {
				ThreatIncData.setUsesRareEconomy(ThreatColonyManager.ogSystemHasRareOre());
			}
			// once per session (transient flag)
			if (!bootstrapHealed) {
				bootstrapHealed = true;
				ThreatColonyManager.adoptUnbookedConquests();
			}
		}

		// debug: full reset back to pre-incursion state. Latched so it fires
		// once per toggle-on; the incursion then restarts fresh via the normal
		// triggers (turn the setting off again afterward)
		String resetLatchKey = "threatinc_resetLatched";
		if (ThreatIncConfig.debugReset()) {
			boolean latched = Boolean.TRUE.equals(
					Global.getSector().getPersistentData().get(resetLatchKey));
			if (!latched && ThreatIncData.isStarted()) {
				ThreatColonyManager.resetIncursion();
				Global.getSector().getPersistentData().put(resetLatchKey, true);
				return;
			}
		} else {
			Global.getSector().getPersistentData().remove(resetLatchKey);
		}

		if (!ThreatIncData.isStarted()) {
			if (isTriggered()) {
				start();
			}
			return;
		}

		// debug: instant war (ThreatDebugWar, docs/testing-harness.md) - latched
		// like the reset above, fires once per toggle-on; the poll below then
		// picks the new colonies up in the same pass
		ThreatDebugWar.poll(this, random);
		ThreatDebugWar.pollFloor();
		ThreatDebugWar.pollReclaimed();

		daysSinceTick += interval.getIntervalDuration();

		// discovery: physically entering an infested system reveals it
		CampaignFleetAPI player = Global.getSector().getPlayerFleet();
		if (player != null && player.getContainingLocation() instanceof StarSystemAPI) {
			String hereId = ((StarSystemAPI) player.getContainingLocation()).getId();
			if (ThreatIncData.stages().containsKey(hereId)) {
				ThreatIncData.markDiscovered(hereId);
			}
		}

		// fast-cadence upkeep so deaths/arrivals feel immediate
		// (also migrates pre-Fabrication-Core saves: adds the structure, strips
		// the retired pop-machinery supply mod)
		// the swarm is a machine menace at war with all life: keep it pinned
		// vengeful with every faction so it never drifts back toward neutral
		enforceThreatHostility();
		ThreatColonyManager.ensureFabricationCores();
		// a test's Attack ordered by file, debug logging on (ThreatDebugAttack)
		ThreatDebugAttack.poll();
		// a planner build its bank could not pay for is retried each poll
		ThreatColonyManager.buyWaitingStructures();
		// likewise the Core-distance accessibility offset: re-apply so it tracks
		// the shifting economy COM and survives save load and econ recompute
		ThreatColonyManager.applyHiveAccessibility();
		// worn defenses track their disruption clock daily, not monthly
		ThreatColonyManager.refreshWornDefenses();
		ThreatColonyManager.pollColonies();
		// vitality accrues CONTINUOUSLY at this poll cadence (~half-day), not
		// on the 30-day tick - tick-quantized decline left the meter stale for
		// up to a month and made short disruption windows a matter of phase luck
		ThreatColonyManager.updateColonyVitality(interval.getIntervalDuration());
		// ground fronts tick at the same continuous cadence: upkeep, attrition,
		// entrenchment, and organ suppression (docs/ground-war.md)
		ThreatGroundFronts.poll(interval.getIntervalDuration());
		// Nexerelin (optional): no invasion lands on a world the swarm besieges
		ThreatNexCompat.poll();
		// the strategy layer (docs/strategy-layer.md): war-mode stand-downs,
		// per-colony reserve accrual, convoy arrivals and losses
		ThreatWarState.poll();
		ThreatReserves.poll(interval.getIntervalDuration());
		// size upkeep on the core colonies and the hive's cover of its worlds' shortages (2026-10-18)
		ThreatCoreUpkeep.poll(interval.getIntervalDuration());
		ThreatHiveCover.poll(interval.getIntervalDuration());
		ThreatConvoys.poll();
		ThreatRaiders.poll();
		ThreatScouts.poll(random);
		ThreatSwarmScouts.poll(random);
		ThreatSwarmPatrols.poll(random);
		// what the swarm sees of the humans today (docs/threat-fog.md); its own
		// daily latch, and before ThreatPosture.poll reads the reports (off, it
		// only drops its seeding flags, so switching it back on seeds again)
		ThreatSwarmIntel.poll();
		// what each faction sees today, then what it plans from it (docs/attack-planner.md)
		ThreatIntel.poll();
		// notices past threatinc_noticeIntelDays leave the Intel tab (daily latch)
		ThreatNotice.pruneExpired();
		ThreatWarCouncil.poll(random);
		ThreatAttackPlanner.poll(random);
		// the dated line and the simulator's monthly state (docs/war-sim.md 5)
		ThreatSimDump.poll();
		// fabricators for the fleets already flying (a save from before the rule, grown or packed
		// fleets): FP-neutral, a fabricator per threatinc_fabricatorPerFP (2026-11-08)
		ThreatFleetComposer.anchorFleets();
		ThreatFleetOrders.poll();
		// hunting forces muster, move on and break off on the poll, not the monthly tick
		ThreatSoftening.advanceHunts();
		// a hunt just thinned a hive system: the sieges look now, not at the
		// next monthly tick, by when the swarms have grown back
		if (siegePassPending) {
			siegePassPending = false;
			java.util.List<String> names = new ArrayList<String>();
			for (String id : THINNED.keySet()) {
				StarSystemAPI thinned = ThreatScoutRoute.systemById(id);
				if (thinned != null && recentlyThinned(id)) names.add(thinned.getName());
			}
			ThreatIncConfig.log("Siege pass after a hunt thinned " + names);
			tryPurgeBombardments();
		}
		ThreatReturns.poll();
		ThreatUpkeep.poll();
		ThreatAidCapacity.poll();
		ThreatHulls.rebuild(); // the yards pay down the hull debt (ThreatHulls)
		ThreatHulls.maintain(); // the hulls at home pay their supplies, or are lost
		ThreatOutposts.poll();
		ThreatFrontlines.poll(random);
		detectStrikes();
		// a strike close to a fleet of a faction not yet at war mobilises it (ThreatProximity, 2026-12-09)
		ThreatProximity.poll();
		ThreatOffensive.poll(); // the offensive's held prongs sail on their day (ThreatOffensive)
		sweepOrphanedExpeditions();
		upgradeInFlightStrikes();
		dedupDecivIntel();
		ThreatColonyManager.checkWaveArrivals(random);
		ThreatColonyManager.clearSeedingSwarmIntel();
		ThreatColonyManager.clearThreatMissionIntel();
		// each hive system weighs the war around it (every postureDays): the
		// garrison it wants, what it lets go, the appetite to spread
		ThreatPosture.poll();
		ThreatColonyManager.maintainGarrisons(random);
		// the strata bud, shift and are absorbed at the flow rate (ThreatBudding, phase C 2026-10-25)
		ThreatBudding.poll(interval.getIntervalDuration(), random);
		// colonies cover each other: landed reinforcements join their new
		// garrison first (so they count as on-station), then worn-down colonies
		// draw fresh help from siblings - same system, then fuel range
		ThreatColonyManager.checkReinforcementArrivals();
		ThreatFeeding.shipHive(); // docked upkeep sails as feeding swarms (ThreatFeeding, 2026-10-18)
		ThreatColonyManager.redistributeGarrisons();
		processPendingDecivChecks();
		syncSystemMarkers();

		float tickDays = ThreatIncConfig.tickDays();
		if (ThreatIncConfig.debugFastClock()) tickDays = Math.max(1f, tickDays / 10f);

		if (daysSinceTick >= tickDays) {
			daysSinceTick = 0f;
			tick();
		}
	}

	/**
	 * Drives the advance() of every intel plugin this mod owns - the engine
	 * only ever renders them. Copies the lists because a payout or expiry can
	 * end an intel mid-iteration.
	 */
	protected void advanceModIntel(float amount) {
		List<com.fs.starfarer.api.campaign.comm.IntelInfoPlugin> intel =
				new ArrayList<com.fs.starfarer.api.campaign.comm.IntelInfoPlugin>();
		intel.addAll(Global.getSector().getIntelManager().getIntel(ThreatMissionIntel.class));
		intel.addAll(Global.getSector().getIntelManager().getIntel(ThreatBountyIntel.class)); // legacy stub
		intel.addAll(Global.getSector().getIntelManager().getIntel(ThreatResponseIntel.class));
		intel.addAll(Global.getSector().getIntelManager().getIntel(InfestedSystemIntel.class));
		intel.addAll(Global.getSector().getIntelManager().getIntel(ThreatSiegeReportIntel.class));
		// help requests (2026-09-24: missing until now - posted ones never
		// withdrew, Defend windows never closed, accepted terms never ran)
		intel.addAll(Global.getSector().getIntelManager().getIntel(ThreatAidMissionIntel.class));
		intel.addAll(Global.getSector().getIntelManager().getIntel(ThreatSwarmBountyIntel.class));
		intel.addAll(Global.getSector().getIntelManager().getIntel(ThreatAidAnswersIntel.class));
		for (com.fs.starfarer.api.campaign.comm.IntelInfoPlugin curr : intel) {
			if (curr instanceof EveryFrameScript) {
				((EveryFrameScript) curr).advance(amount);
			}
		}
		ThreatIncursionIntel.checkEradicated();
	}

	protected boolean isTriggered() {
		if (ThreatIncConfig.debugForceStart()) return true;
		// the instant war needs a started incursion to build on (ThreatDebugWar)
		if (ThreatIncConfig.debugInstantWar()) return true;
		if (Global.getSector().getPlayerFleet() == null) return false;
		// optional: the swarm was always coming - no story trigger required
		if (ThreatIncConfig.startAtGameStart()) return true;
		if (Global.getSector().getPlayerFleet().getMemoryWithoutUpdate().getBoolean(TRIGGER_SENSOR_MODS)) return true;
		if (Global.getSector().getPlayerFleet().getMemoryWithoutUpdate().getBoolean(TRIGGER_ENCOUNTERED)) return true;
		if (Global.getSector().getMemoryWithoutUpdate().getBoolean(TRIGGER_ONESLAUGHT)) return true;

		// alternate trigger: a player colony grown large enough to register as a
		// major concentration of the "technological base" the Threat exists to
		// destroy - you don't have to find them for them to notice you
		if (ThreatIncConfig.colonySizeTrigger()) {
			int threshold = ThreatIncConfig.triggerColonySize();
			for (MarketAPI market : Misc.getPlayerMarkets(false)) {
				if (market.getSize() >= threshold) return true;
			}
		}
		return false;
	}

	protected void start() {
		ThreatIncData.setStarted();
		ThreatIncData.setDataVersion(ThreatIncData.CURRENT_DATA_VERSION);

		// grant the Threat-detection sensor mods (10x detection vs the swarm's
		// heavy stealth) if the player doesn't already have them. A normal
		// playthrough earns these before ever provoking the Threat, but the
		// colony-size trigger can start the incursion for a player who never did
		// the Abyss mission - without this they'd be effectively blind to it.
		CampaignFleetAPI playerFleet = Global.getSector().getPlayerFleet();
		if (playerFleet != null
				&& !playerFleet.getMemoryWithoutUpdate().getBoolean(TRIGGER_SENSOR_MODS)) {
			playerFleet.getMemoryWithoutUpdate().set(TRIGGER_SENSOR_MODS, true);
			ThreatIncConfig.log("Granted Threat detection sensor mods on war start.");
		}

		// the incursion begins from one resource-complete home system - the
		// swarm's OG base, chosen because it alone can support the whole
		// production chain (ore + volatiles mining, refining, heavy industry).
		// The bootstrap swarms from the Abyss found the full chain there; every
		// later colony is fed from this heart via the shared hive economy.
		StarSystemAPI og = pickOGSystem();
		if (og == null) og = pickFringeSeedTarget(); // no ideal system; take the best fringe
		if (og != null) {
			ThreatIncData.setStage(og.getId(), ThreatIncData.STAGE_SEEDED);
			ThreatIncData.bootstrapSeeds().add(og.getId());
			ThreatIncData.setOGSystem(og.getId());
			// rare ore is a permanent economic chokepoint whenever the home
			// system was built on it (normal starts always are)
			ThreatIncData.setUsesRareEconomy(
					ThreatColonyManager.systemHasDeposit(og, com.fs.starfarer.api.impl.campaign.ids.Commodities.RARE_ORE));
			ThreatIncConfig.log("OG home system: " + og.getName()
					+ " (deposit wealth " + (int) ThreatColonyManager.systemDepositWealth(og)
					+ ", " + ThreatColonyManager.countColonizablePlanets(og) + " planets, the chain lands on "
					+ ThreatColonyManager.pickChainPlanets(og).size() + ")");
		}

		// optional extra fringe footholds beyond the OG (single colonies, fed
		// by the OG economy once its forge is online)
		int extra = Math.max(0, ThreatIncConfig.initialSeeds() - 1);
		for (int i = 0; i < extra; i++) {
			StarSystemAPI target = pickFringeSeedTarget();
			if (target != null) {
				ThreatIncData.setStage(target.getId(), ThreatIncData.STAGE_SEEDED);
				ThreatIncData.bootstrapSeeds().add(target.getId());
				ThreatIncConfig.log("Extra initial seed: " + target.getName());
			}
		}

		ThreatIncursionIntel.ensureAdded();

		ThreatNotice.titled("The Abyss Stirs").bad()
				.line("Deep-space listening posts have picked up anomalous fabrication "
						+ "signatures from the darkest fringes of the sector.")
				.line("Whatever was woken in the %s is no longer content to stay there.", "Abyss")
				.send();

		ThreatIncConfig.log("Abyssal War started.");
	}

	// ------------------------------------------------------------------
	// tick logic
	// ------------------------------------------------------------------

	protected void tick() {
		advanceStages();
		ThreatColonyManager.maintainPorts();
		ThreatColonyManager.maintainHomeRelics();
		ThreatColonyManager.maintainHiveEconomy();
		trySpread();
		tryConversions();
		tryStrikes();
		tryPurgeBombardments();
		// bases with no siege to fight hunt the swarms of bountied hives
		// (after the sieges, which always come first)
		ThreatSoftening.tick(random);
		// mobilised factions ship war materiel to their staging bases (and
		// marines to their own worlds under Threat invasion)
		ThreatConvoys.planLogistics(random);
		// grudges fade unless renewed
		ThreatAlarm.decay();
		// allies answer open coalition calls and help each other's colonies
		ThreatCoalition.tick(random);
		// shortages are dated for the comms; the player's calls for aid run on the interval above (ThreatAidRequests.tick)
		ThreatAidRequests.tickShortages();
		// the ledger's slow tick: the dock flag on every mobilised NPC colony (the war comms are gone, 2026-10-31)
		ThreatNeeds.tick(random);
		manageMissions();
		checkPhaseAnnouncements();
		mobiliseAtPhase();
		// importers see this tick's new industries, ports and relics now, not
		// on vanilla's next monthly economy step
		ThreatColonyManager.flushEconomy();
	}

	// ------------------------------------------------------------------
	// defense-board contracts: the sector teaches the player how to fight back
	// ------------------------------------------------------------------

	/**
	 * From phase 3, the colonial defense boards offer contracts against the
	 * hive network - ordinary missions, taken or ignored the way a survey or
	 * derelict-analysis posting is. Every tick they re-score every link the
	 * swarm runs by what severing it would cost the swarm (share of that link's
	 * output, how redundant it is, how much of the network hangs off it, how
	 * close it sits to worlds still alive) against what severing it would cost
	 * a fleet (garrisons, ground defenses, the burn out there). See
	 * {@link ThreatMissionIntel#tierValue}.
	 *
	 * Several OFFERS stand at once, up to the configured cap, spread across the
	 * four levers - rare mining, fuel, refining, nexus - so the player picks a
	 * front instead of being handed one. Accepting one starts the player's
	 * completion clock; an accepted contract is theirs, sits outside the cap,
	 * is never withdrawn, and only keeps its own target from being re-offered.
	 * The board of offers evolves: when the swarm brings a genuinely more
	 * valuable target online, the weakest offer is withdrawn to make room.
	 *
	 * Churn is bounded on purpose. At most one supersession per tick; a new
	 * objective must beat the one it displaces by the configured margin, not
	 * merely edge it out; and nothing is pulled inside its minimum stand period
	 * or while the player is in the target's system (see
	 * {@link ThreatMissionIntel#canBeSuperseded}).
	 */
	protected void manageMissions() {
		if (!ThreatIncConfig.missionsEnabled()) {
			// RETIRED 2026-10-30 (the user: "we should also retire the strategic missions no longer
			// need them ... missions no longer [make] sense as threat shifts colony sizes constantly"):
			// no knob (a stored LunaLib "true" kept the boards posting, 13:30 the same day); an older
			// save's offers are withdrawn, an accepted contract runs out as the player's. The ledger's
			// Priority column ranks the links instead.
			for (ThreatMissionIntel curr : ThreatMissionIntel.getPosted()) curr.standDown();
			return;
		}
		if (!boardsMobilized()) {
			ThreatIncConfig.log("Mission board: dormant (phase " + getPhase()
					+ ", never reached phase 3)");
			return;
		}
		// an offer outlives its sponsor's war footing only until the next tick
		if (ThreatWarState.enabled()) {
			for (ThreatMissionIntel curr : ThreatMissionIntel.getPosted()) {
				if (!ThreatWarState.isAtWar(curr.getFactionId())) curr.standDown();
			}
		}
		// the boards speak in a mobilised faction's name; nobody at war, no contract
		if (ThreatWarState.enabled() && ThreatWarState.warFactionIds().isEmpty()) {
			ThreatIncConfig.log("Mission board: dormant (no faction mobilised)");
			return;
		}

		int cap = Math.max(1, ThreatIncConfig.maxPostedMissions());
		List<ThreatMissionIntel> open = ThreatMissionIntel.getOpen();
		List<ThreatMissionIntel> posted = ThreatMissionIntel.getPosted();
		ThreatIncConfig.log("Mission board: phase " + getPhase() + ", offered "
				+ posted.size() + "/" + cap + " (strategic "
				+ inTier(posted, ThreatMissionIntel.TIER_STRATEGIC).size()
				+ ", immediate "
				+ inTier(posted, ThreatMissionIntel.TIER_IMMEDIATE).size() + "), accepted "
				+ (open.size() - posted.size()));

		// 1. cover both boards first. Whatever else is offered, the sector
		// always names its decisive target AND something a captain can act on
		// now - the whole point of running two tiers.
		for (int tier = 0; tier < ThreatMissionIntel.TIER_COUNT && posted.size() < cap; tier++) {
			if (!inTier(posted, tier).isEmpty()) continue;
			ThreatMissionIntel.Objective best =
					ThreatMissionIntel.bestObjective(tier, open, null);
			if (best != null) {
				ThreatMissionIntel mission = postMission(best);
				posted.add(mission);
				open.add(mission);
			}
		}

		// 2. spare slots go to whichever board is thinner, so a cap of 3 reads
		// as 2 strategic + 1 immediate rather than drifting to one tier. Tiers
		// score on unrelated scales, so they are never compared directly.
		while (posted.size() < cap) {
			int tier = inTier(posted, ThreatMissionIntel.TIER_IMMEDIATE).size()
					< inTier(posted, ThreatMissionIntel.TIER_STRATEGIC).size()
					? ThreatMissionIntel.TIER_IMMEDIATE : ThreatMissionIntel.TIER_STRATEGIC;
			ThreatMissionIntel.Objective best =
					ThreatMissionIntel.bestObjective(tier, open, null);
			if (best == null) {
				// that board is exhausted; try the other before giving up
				best = ThreatMissionIntel.bestObjective(
						tier == ThreatMissionIntel.TIER_IMMEDIATE
								? ThreatMissionIntel.TIER_STRATEGIC
								: ThreatMissionIntel.TIER_IMMEDIATE, open, null);
			}
			if (best == null) {
				ThreatIncConfig.log("Mission board: no further candidate objectives ("
						+ ThreatIncData.getAllLiveColonyMarkets().size() + " live colonies)");
				break;
			}
			ThreatMissionIntel mission = postMission(best);
			posted.add(mission);
			open.add(mission);
		}

		if (posted.size() < cap) return;

		// 3. a board left with no offers at all while the other is full is a
		// structural fault, not a close call - correct it before considering any
		// ordinary value swap, and take only one action per tick either way.
		if (ensureTierCoverage(posted, open)) return;

		trySupersede(posted, open);
	}

	/**
	 * Guarantees the "one of each, always" rule when every offer slot is taken.
	 * Filling and superseding cannot do this between them: filling only runs
	 * while slots are free, and supersession is deliberately locked within a
	 * tier, so a board that reaches cap on one tier alone would otherwise never
	 * open the other - which happens any time one board runs dry while the
	 * other is filling.
	 *
	 * Makes room by withdrawing the weakest offer on the over-full board. This
	 * waives the minimum stand period, since the board is malformed rather than
	 * merely out of date, but never the hard protections in
	 * {@link ThreatMissionIntel#canBeWithdrawn} - an accepted contract or a
	 * target the player is standing on is left alone even at the cost of
	 * coverage.
	 *
	 * @param posted the offers awaiting acceptance (the board proper)
	 * @param open every open contract, offered or accepted, for target exclusion
	 * @return true if it restructured the board this tick
	 */
	protected boolean ensureTierCoverage(List<ThreatMissionIntel> posted,
			List<ThreatMissionIntel> open) {
		for (int tier = 0; tier < ThreatMissionIntel.TIER_COUNT; tier++) {
			if (!inTier(posted, tier).isEmpty()) continue;

			// the weakest withdrawable offer, never one that would empty the
			// board it sits on in the process
			ThreatMissionIntel victim = null;
			float worst = Float.MAX_VALUE;
			for (ThreatMissionIntel curr : posted) {
				if (!curr.canBeWithdrawn()) continue;
				if (inTier(posted, curr.getTier()).size() < 2) continue;
				float value = curr.currentValue();
				if (value < worst) {
					worst = value;
					victim = curr;
				}
			}
			if (victim == null) continue;

			List<ThreatMissionIntel> others = new ArrayList<ThreatMissionIntel>(open);
			others.remove(victim);
			ThreatMissionIntel.Objective best =
					ThreatMissionIntel.bestObjective(tier, others, victim.getMarketId());
			if (best == null) continue;

			ThreatIncConfig.log("Mission board: " + ThreatMissionIntel.tierName(tier)
					+ " board empty at cap - withdrawing weakest "
					+ ThreatMissionIntel.tierName(victim.getTier()) + " offer to cover it");
			victim.withdraw(best.describe());
			posted.remove(victim);
			open.remove(victim);
			ThreatMissionIntel mission = postMission(best);
			posted.add(mission);
			open.add(mission);
			return true;
		}
		return false;
	}

	/**
	 * At most one swap per tick, and always within a tier. Keeping supersession
	 * tier-local is what preserves the "one of each, always" guarantee - an
	 * immediate offer can never be displaced by a strategic one and leave that
	 * board empty. Since the two tiers score on unrelated scales, each is judged
	 * by its own ratio of challenger to incumbent, and the board with the most
	 * lopsided ratio gets the single swap. Only OFFERS are ever swapped out;
	 * accepted contracts are the player's.
	 */
	protected void trySupersede(List<ThreatMissionIntel> posted, List<ThreatMissionIntel> open) {
		float margin = ThreatIncConfig.missionSupersedeMargin();

		ThreatMissionIntel bestWeakest = null;
		ThreatMissionIntel.Objective bestChallenger = null;
		float bestRatio = margin;

		for (int tier = 0; tier < ThreatMissionIntel.TIER_COUNT; tier++) {
			ThreatMissionIntel weakest = null;
			float weakestValue = Float.MAX_VALUE;
			for (ThreatMissionIntel curr : inTier(posted, tier)) {
				if (!curr.canBeSuperseded()) continue;
				float value = curr.currentValue();
				if (value < weakestValue) {
					weakestValue = value;
					weakest = curr;
				}
			}
			if (weakest == null) continue;

			// score the challenger against a board with that slot vacated, so
			// the outgoing offer's own type no longer suppresses its kind
			List<ThreatMissionIntel> others = new ArrayList<ThreatMissionIntel>(open);
			others.remove(weakest);
			ThreatMissionIntel.Objective challenger =
					ThreatMissionIntel.bestObjective(tier, others, weakest.getMarketId());
			if (challenger == null) continue;

			// a collapsed incumbent (its link went redundant) is always beaten
			float ratio = weakestValue <= 0f ? Float.MAX_VALUE : challenger.value / weakestValue;
			if (ratio > bestRatio) {
				bestRatio = ratio;
				bestWeakest = weakest;
				bestChallenger = challenger;
			}
		}

		if (bestWeakest == null || bestChallenger == null) return;
		bestWeakest.withdraw(bestChallenger.describe());
		postMission(bestChallenger);
	}

	protected static List<ThreatMissionIntel> inTier(List<ThreatMissionIntel> missions, int tier) {
		List<ThreatMissionIntel> result = new ArrayList<ThreatMissionIntel>();
		for (ThreatMissionIntel curr : missions) {
			if (curr.getTier() == tier) result.add(curr);
		}
		return result;
	}

	/**
	 * Whether the defense boards are running an objective board at all. They
	 * mobilize when the swarm first fields a full armada (phase 3) and stay
	 * mobilized after that, even if the phase later regresses.
	 *
	 * The latch is not cosmetic. Phase 3 requires a size-6+ colony whose hull
	 * supply is near nominal, and the hive's economy fluctuates as the player
	 * and the sector tear at it. Gating the board on a live phase-3 test
	 * switched it off exactly when the swarm was most active, and the sector
	 * stopped naming targets in the middle of a colonization wave. Escalation
	 * still regresses and still matters - it gates strikes and core-world
	 * targeting - but an admiralty that has seen one armada does not forget it.
	 *
	 * Read-only on purpose: the flag is owned by checkPhaseAnnouncements, which
	 * runs later in the same tick. On the tick phase 3 is first reached the live
	 * test below carries the board, and the announcement sets the flag right
	 * after - so the escalation message is never swallowed.
	 */
	protected boolean boardsMobilized() {
		return getPhase() >= 3 || ThreatIncData.isPhase3Announced();
	}

	/**
	 * Offers a contract. Queued, not added: like every vanilla mission posting
	 * it reaches the player the next time they are in comm relay range, and
	 * until then it sits in the comm queue - which {@link ThreatMissionIntel#getOpen}
	 * counts, so the board never double-posts while an offer is in transit.
	 */
	protected ThreatMissionIntel postMission(ThreatMissionIntel.Objective objective) {
		ThreatMissionIntel mission = new ThreatMissionIntel(
				objective.tier, objective.type, objective.market.getId());
		Global.getSector().getIntelManager().queueIntel(mission);
		// an offer names the world publicly: its system now counts as known
		if (objective.market.getStarSystem() != null) {
			ThreatIncData.markDiscovered(objective.market.getStarSystem().getId());
		}
		ThreatIncConfig.log("Mission offered ["
				+ ThreatMissionIntel.tierName(objective.tier) + "]: type " + objective.type
				+ " vs " + objective.market.getName() + " (impact " + objective.impact
				+ ", difficulty " + objective.difficulty + ", value " + objective.value
				+ ", sponsor " + mission.getFactionId() + ")");
		return mission;
	}

	/**
	 * Legacy: the old round-robin type counter, from when one bounty stood at a
	 * time and the lever was picked by rotation rather than by value. Kept only
	 * so a debug reset still purges it out of existing saves.
	 */
	public static final String KEY_BOUNTY_ROTATION = "threatinc_bountyRotation";

	/**
	 * Debug fast-clock scales every duration in the incursion, not just the
	 * tick cadence - otherwise stage timers still take months of real game time.
	 */
	public static float timeScale() {
		return ThreatIncConfig.debugFastClock() ? 0.1f : 1f;
	}

	/** Matured seeds get a Seeding Swarm dispatched at them. */
	protected void advanceStages() {
		for (Map.Entry<String, String> entry : new ArrayList<Map.Entry<String, String>>(
				ThreatIncData.stages().entrySet())) {
			if (!ThreatIncData.STAGE_SEEDED.equals(entry.getValue())) continue;
			String systemId = entry.getKey();
			if (ThreatIncData.daysInStage(systemId)
					< ThreatIncConfig.seedToColonyDays() * timeScale()) continue;

			StarSystemAPI system = getSystem(systemId);
			if (system == null) {
				ThreatIncData.clearSystem(systemId);
				continue;
			}

			// the OG home system stands up its full production chain at once:
			// several bootstrap swarms from the Abyss, one per chain planet
			if (ThreatIncData.isOGSystem(systemId)) {
				ThreatColonyManager.launchOGChain(system, random);
				ThreatFuel.grantArrival();
				// always announced: this is the incursion's opening move, and
				// the player must know SEVERAL swarms are coming - killing one
				// does not stop the chain
				ThreatColonyManager.announce(ThreatNotice.titled("Swarms Inbound").bad()
						.line("Dense Threat swarms are in transit toward the %s.",
								system.getNameWithLowercaseType())
						.line("Multiple fabricator fleets: a coordinated colonization effort."));
				continue;
			}

			PlanetAPI planet = pickWaveTarget(system);
			if (planet == null) {
				ThreatIncData.clearSystem(systemId);
				ThreatIncConfig.log("No colonizable planet in " + system.getName() + "; claim abandoned.");
				continue;
			}

			// waves fly in parallel (2026-09-29: one attempt at a time held every
			// matured claim behind the one in flight): each is a Defense Swarm a
			// ready forge in fuel reach can spare (pickWaveSource), and the
			// launch spends it, so the next claim finds the forge poorer. The
			// claim leaves SEEDED as its wave sails, so it never draws two
			MarketAPI source = pickWaveSource(system);
			if (source == null) {
				// no colony can source a wave. Only the initial seeds may fall
				// back to the Abyss itself - the one-time arrival event; every
				// other claim stays dormant until the hive can afford it
				if (!ThreatIncData.bootstrapSeeds().contains(systemId)) continue;
			}
			boolean launched = ThreatColonyManager.launchColonizationWave(
					source, system, planet, random);
			if (launched && getPhase() >= 2) {
				ThreatColonyManager.announce(ThreatNotice.titled("Swarm Inbound").bad()
						.line("A dense Threat swarm is in transit toward the %s.",
								system.getNameWithLowercaseType()));
			}
		}
	}

	/**
	 * In an uninhabited system any planet will do; in an inhabited one (deciv
	 * conversion) only worlds the swarm killed are claimable.
	 */
	protected PlanetAPI pickWaveTarget(StarSystemAPI system) {
		boolean inhabited = false;
		for (MarketAPI market : Misc.getMarketsInLocation(system)) {
			if (!Factions.THREAT.equals(market.getFactionId())) {
				inhabited = true;
				break;
			}
		}
		if (!inhabited) return ThreatColonyManager.pickColonyPlanet(system);

		for (PlanetAPI planet : system.getPlanets()) {
			if (planet.isStar() || planet.getMarket() == null) continue;
			if (!ThreatMapFog.conditionOnly(planet.getMarket())) continue;
			if (planet.getMarket().hasCondition(
					com.fs.starfarer.api.impl.campaign.ids.Conditions.DECIVILIZED)) {
				return planet;
			}
		}
		return null;
	}

	/** Nearest healthy colony big enough to source a wave; null if none can. */
	protected MarketAPI pickWaveSource(StarSystemAPI target) {
		return ThreatColonyManager.pickForgeSource(target, true);
	}

	protected void trySpread() {
		// no colonies means no spread; existing seeds still mature into waves
		if (ThreatIncData.totalColonySize() <= 0) return;

		// consolidate before reaching outward: unclaimed resource planets in
		// systems the swarm already holds come first, each wave paid for with
		// a Defense Swarm mustered from the source colony's garrison
		ThreatColonyManager.tryExpandInSystem(random);

		// outward claims are commitments against real standing forces: one
		// pending claim per stable colony with a swarm to spare. No dice -
		// launch throughput IS the garrison surplus the hive's nexuses grow
		int freeForges = 0;
		for (MarketAPI market : ThreatIncData.getAllLiveColonyMarkets()) {
			if (market.getSize() < ThreatIncConfig.spreadMinSize()) continue;
			if (!ThreatColonyManager.seedReady(market)) continue;
			if (!ThreatColonyManager.isStableForExpansion(market)) continue;
			// a forge of a pressed system stays home only under posturePressedForgesHome
			// (off since 2026-10-04): what it may launch is already what it holds
			// above the pressure's need (ThreatPosture.launchSpareFP)
			if (ThreatIncConfig.posturePressedForgesHome() && ThreatPosture.pressed(market.getStarSystem())) continue;
			freeForges++;
			ThreatIncConfig.log("Spread-capable forge: " + market.getName() + " (size "
					+ market.getSize()
					+ ", strata " + (int) ThreatStrata.of(market) + ", banked " + (int) ThreatColonyManager.poolableFP(market)
					+ " FP of a wave's " + (int) ThreatColonyManager.seedWaveFP(market) + ")");
		}
		if (freeForges <= 0) return;

		// a pending claim per free forge (2026-09-29: one claim at a time, and
		// maxInfestedSystems, held the spread to a trickle whatever the hive
		// could build): each claim is a wave a forge must still pay for, so the
		// forges bound them, and forge readiness, garrison surplus and fuel
		// reach bound the waves (pickForgeSource)
		int pending = 0;
		for (Map.Entry<String, String> entry : ThreatIncData.stages().entrySet()) {
			if (ThreatIncData.STAGE_SEEDED.equals(entry.getValue())
					&& !ThreatIncData.bootstrapSeeds().contains(entry.getKey())) {
				pending++;
			}
		}
		// ...and under posture, the share of them the hive's appetite commits:
		// what its quiet systems hold above their want, and banks that pay the
		// next founding (ThreatPosture.claimCap)
		if (pending >= ThreatPosture.claimCap(freeForges)) return;

		StarSystemAPI target = pickSpreadTarget();
		if (target == null) return;

		// (a system a Remnant Nexus stands in is claimed like any other, and the wave
		// sent to it fights the Nexus before it founds: ThreatColonyManager.assaultNexus.
		// Until 2026-12-08 a 35% roll here decided it, with no fleet sent and no loss)
		float fromHive = distanceToNearestInfested(target);
		ThreatIncData.setStage(target.getId(), ThreatIncData.STAGE_SEEDED);
		ThreatIncConfig.log("Spread to: " + target.getName() + " (" + (int) fromHive + " ly from the hive, "
				+ (int) distanceToNearestInhabited(target) + " ly from the nearest faction world"
				+ (ThreatColonyManager.standingNexus(target) != null ? ", a Remnant Nexus stands there" : "") + ")");
	}

	/**
	 * The swarm moves into the graveyards it creates: worlds decivilized by
	 * Threat bombardment get colonization waves of their own, even inside
	 * inhabited systems. One launch per tick.
	 */
	protected void tryConversions() {
		if (!ThreatIncConfig.convertDecivWorlds()) return;
		if (ThreatIncData.decivTargets().isEmpty()) return;
		// graveyard grabs are opportunism, not necessity - a strained hive
		// doesn't add mouths it can't feed. Alongside waves already in flight
		// and with no system ceiling (2026-09-29): a wave per ready forge in
		// reach with a swarm to spare (pickForgeSource) is the bound
		if (!ThreatColonyManager.anyNominalColony()) return;

		for (String planetId : new ArrayList<String>(ThreatIncData.decivTargets())) {
			SectorEntityToken entity = Global.getSector().getEntityById(planetId);
			if (!(entity instanceof PlanetAPI)) {
				ThreatIncData.decivTargets().remove(planetId);
				continue;
			}
			PlanetAPI planet = (PlanetAPI) entity;
			StarSystemAPI system = planet.getStarSystem();
			MarketAPI market = planet.getMarket();
			if (system == null || market == null
					|| !ThreatMapFog.conditionOnly(market)
					|| !market.hasCondition(
							com.fs.starfarer.api.impl.campaign.ids.Conditions.DECIVILIZED)
					|| Misc.isStoryCritical(market)) {
				ThreatIncData.decivTargets().remove(planetId);
				continue;
			}
			// systems awaiting their first colony keep their claim; systems
			// the swarm already holds can still absorb their local ruins
			String sysStage = ThreatIncData.stages().get(system.getId());
			if (ThreatIncData.STAGE_SEEDED.equals(sysStage)
					|| ThreatIncData.STAGE_COLONIZING.equals(sysStage)) continue;
			if (ThreatIncData.waveFleets().containsKey(planetId)) continue;

			// fuel range is the only reach limit - enforced in pickForgeSource
			MarketAPI source = ThreatColonyManager.pickForgeSource(system, true);
			if (source == null) continue; // out of reach or unaffordable; keep the target

			if (ThreatColonyManager.launchColonizationWave(source, system, planet, random)) {
				ThreatIncData.decivTargets().remove(planetId);
				ThreatColonyManager.announce(ThreatNotice.titled("Swarm Inbound").bad()
						.line("Something is moving through the ruins of %s.", planet.getName())
						.line("A dense Threat swarm is inbound to claim the world it killed."));
				return;
			}
		}
	}

	/** The staged strike pass: of every staging world's closest payable target, the closest of all sails - one a pass. */
	protected void tryStagedStrike() {
		MarketAPI bestColony = null, bestTarget = null;
		StarSystemAPI bestSource = null;
		float bestLY = Float.MAX_VALUE;
		for (String systemId : new ArrayList<String>(ThreatIncData.colonyMarkets().keySet())) {
			MarketAPI colony = ThreatColonyManager.pickStrikeStaging(systemId, true);
			StarSystemAPI source = getSystem(systemId);
			if (colony == null || source == null) continue;
			MarketAPI target = pickStrikeTarget(colony, source);
			if (target == null) continue;
			float ly = Misc.getDistanceLY(source.getLocation(), target.getStarSystem().getLocation());
			if (ThreatGroundFronts.wantsExpedition(target) && ThreatIncConfig.strikeReliefFirst()) ly -= 100000f;
			if (ly < bestLY) {
				bestLY = ly;
				bestColony = colony;
				bestSource = source;
				bestTarget = target;
			}
		}
		if (bestColony == null) return;
		if (launchStrike(bestColony, bestSource, bestTarget) == null) return;
		if (!ThreatIncConfig.hiveFogOfWar()) ThreatIncData.markDiscovered(bestSource.getId());
	}

	protected void tryStrikes() {
		if (getPhase() < 2) return;
		if (ThreatIncConfig.strikeStaged()) {
			// the offensive (the user, 2026-10-07): the hive saves and strikes every
			// known target at once; off, the closest payable target, one a pass
			if (ThreatIncConfig.swarmOffensive()) ThreatOffensive.pass(this);
			else tryStagedStrike();
			return;
		}
		// (2026-09-29: closed economy - no concurrency cap: a strike is paid
		// from its colony's bank, and that is the limit)

		// shuffled so seeding order does not decide which hive moves first
		List<String> systemIds = new ArrayList<String>(ThreatIncData.colonyMarkets().keySet());
		java.util.Collections.shuffle(systemIds, random);
		for (String systemId : systemIds) {
			// a strike is staged by the system's biggest colony with the means:
			// hulls delivered by the hive network, fuel economy intact, Swarm
			// Nexus ready, and - the real cost - a FULL garrison with swarms to
			// spare above the defensive reserve. The expedition is those swarms,
			// mustered and sent; the nexus regrows them at its usual cadence, so
			// strike tempo is paced by swarm production, not a timer. Strikes
			// and expansion draw on the same garrison pool: an aggressive hive
			// spreads slower, and vice versa.
			MarketAPI colony = ThreatColonyManager.pickStrikeStaging(systemId, true);
			if (colony == null) continue;

			StarSystemAPI source = getSystem(systemId);
			if (source == null) continue;

			MarketAPI target = pickStrikeTarget(colony, source);
			if (target == null) continue;

			// (2026-09-29) nothing launched when the bank cannot pay the muster
			if (launchStrike(colony, source, target) == null) continue;
			// under the fog a strike hides its origin (ThreatScouts); without
			// it the raid intel names its origin and the system is known
			if (!ThreatIncConfig.hiveFogOfWar()) ThreatIncData.markDiscovered(systemId);
		}
	}

	protected ThreatStrikeFGI launchStrike(MarketAPI colony, StarSystemAPI source, MarketAPI target) {
		return launchStrike(colony, source, target, Float.NaN);
	}

	/** @param expectedDef the defence the strike is sized for in place of the fog's figure (ThreatOffensive), or NaN */
	protected ThreatStrikeFGI launchStrike(MarketAPI colony, StarSystemAPI source, MarketAPI target, float expectedDef) {
		GenericRaidParams params = new GenericRaidParams(new Random(random.nextLong()), true);

		params.factionId = Factions.THREAT;
		params.makeFleetsHostile = false; // threat fleets are hostile by construction

		// the colony itself is the staging market - no fake-market hack needed
		params.source = colony;

		params.prepDays = 7f + 7f * random.nextFloat();
		// the siege holds orbit for siegeOrbitDays (2026-09-06): suppressing a
		// colony's fortifications from orbit is a campaign, not a pass
		params.payloadDays = ThreatIncConfig.siegeOrbitDays() * (0.9f + 0.2f * random.nextFloat());
		// vanilla re-times the payload stage once the fleets spawn
		// (FGRaidAction.computeSubstages): every world in the sweep gets this long
		params.raidParams.maxDurationIfSpawnedFleetsConcurrent = ThreatIncConfig.siegeOrbitDays();
		params.raidParams.maxDurationIfSpawnedFleetsPerSequentialStage = ThreatIncConfig.siegeOrbitDays();

		params.raidParams.where = target.getStarSystem();
		params.raidParams.type = FGRaidType.SEQUENTIAL;
		params.raidParams.tryToCaptureObjectives = false;
		params.raidParams.allowedTargets.add(target);
		// sweep doctrine: the expedition works through EVERY eligible world in
		// the target system, not just the picked one - a strike contests a
		// system, not a planet. Secondary targets pass the same filters that
		// gated the primary pick (see pickStrikeTarget), minus the size floor:
		// once the swarm commits to a system, its outposts burn too.
		int sweepPhase = getPhase();
		boolean coreAllowed = sweepPhase >= 3;
		boolean playerAllowed = ThreatIncData.daysSincePlayerStruck()
				>= ThreatIncConfig.playerGraceDays();
		// a relief strike goes to its front alone (2026-09-29, overnight run N6):
		// swept across the system it split its troops into even shares and
		// the front it was sent for got 300 of them
		boolean relief = ThreatIncConfig.strikeReliefFirst() && ThreatGroundFronts.wantsExpedition(target);
		// a strike at the player before the war opens takes the player's worlds alone (the user, 2026-10-11:
		// it wakes no navy) - an NPC world sharing the system would mobilise its faction and open the war
		boolean playerOnly = target.isPlayerOwned() && openingWaits();
		for (MarketAPI other : relief ? java.util.Collections.<MarketAPI>emptyList()
				: Global.getSector().getEconomy().getMarkets(target.getStarSystem())) {
			if (other == target || other.getPrimaryEntity() == null || ThreatMapFog.hidden(other)) continue;
			if (Factions.THREAT.equals(other.getFactionId())) continue;
			if (other.getMemoryWithoutUpdate().getBoolean(ThreatColonyManager.COLONY_FLAG)) continue;
			if (!coreAllowed && other.getSize() >= 6) continue;
			if (other.isPlayerOwned() && !playerAllowed) continue;
			if (playerOnly && !other.isPlayerOwned()) continue;
			// nor a war the hive is not ready to open (warOpen): a swept world's
			// faction mobilises as the primary's does (onStrikeDetected)
			if (!warOpen(other, sweepPhase)) continue;
			if (isActiveStrikeTarget(other)) continue;
			if (!ThreatIncConfig.destroyStoryCritical() && Misc.isStoryCritical(other)) continue;
			params.raidParams.allowedTargets.add(other);
		}
		params.raidParams.allowNonHostileTargets = true;
		// PAYLOAD AUTHORITY (docs/ground-war.md "Threat ground assaults"): the
		// swarm besieges, it does not annihilate. Leaving bombardment unset is
		// what routes every pass through ThreatStrikeFGI.doCustomRaidAction -
		// soften the defenses, land a Threat ground front, then reinforce it -
		// so a world is only ever lost the way a hive is: on the ground.
		//
		// The bombardment doctrine is one knob away: strikeSaturationEnabled
		// restores the bombardment payload, flown by the rules every besieger
		// flies (ThreatStrikeFGI.AnnihilationAction): frontier staging harasses
		// with a tactical slice, developed staging razes each world from orbit,
		// its one pass spent only once the world is gone.
		if (ThreatIncConfig.strikeSaturationEnabled()) {
			if (colony.getSize() <= ThreatIncConfig.strikeMinSize() + 1) {
				params.raidParams.setBombardment(BombardType.TACTICAL);
			} else {
				params.raidParams.setBombardment(BombardType.SATURATION);
			}
			params.raidParams.raidsPerColony = strikeSatPasses(colony.getSize());
		} else {
			params.raidParams.bombardment = null;
			params.raidParams.raidApproachText = "moving to assault";
			params.raidParams.raidActionText = "assaulting";
			// the passes are set once the swarms are mustered (expeditionPasses)
		}
		params.noun = "Threat strike";
		params.forcesNoun = "Threat forces";

		params.style = FleetStyle.STANDARD;
		params.repImpact = ComplicationRepImpact.NONE;

		// the expedition IS the colony's mustered Defense Swarms: everything
		// comes from somewhere. The colony sends what stands above its
		// defensive reserve, and each expedition fleet is sized to the actual
		// swarm that left orbit. The nexus grows replacements as its bank
		// pays, so strike tempo is bought with real fleets - and
		// killing a colony's swarms directly starves its next strike.
		if (ThreatIncConfig.strikeStaged()) {
			// built for the purpose from the whole hive's bank, sized to the
			// target; the garrisons stay home (the user, 2026-10-05)
			float[] stagedDef = { 0f };
			StagedPlan plan = stagedPlan(colony, source, target, new java.util.HashMap<String, float[]>(), stagedDef, null,
					Float.NaN, expectedDef);
			if (plan == null) return null;
			// THE PREPARATION IS THE BUDDING (phase C, 2026-10-25): the bill buds into the staging colony's
			// staged points at its system's flow (ThreatBudding.advanceStrike, from the fund or the hive's
			// banks); until they hold it the launch waits, and the draw in sendStrike takes them
			if (!ThreatBudding.strikeStaged(colony, plan.bankFP)) {
				ThreatBudding.orderStrike(colony, target, plan.bankFP);
				return null;
			}
			ThreatBudding.clearStrike(colony);
			// the spare garrison fleets leave their worlds; the rest is built
			float[] paid = { 0f };
			java.util.List<Integer> swarmSizes = new ArrayList<Integer>();
			int taken = 0;
			for (int i = 0; i < plan.from.size(); i++) {
				// each entry is one colony's fleets, largest first, as stagedSpares weighed them: no availability gate again
				for (int sz : ThreatColonyManager.consumeFromColony(plan.from.get(i), plan.counts.get(i), paid)) {
					swarmSizes.add(strikeFleetSize(sz));
					taken++;
				}
			}
			for (int i = 0; i < plan.built; i++) swarmSizes.add(plan.sizes.get(plan.sizes.size() - 1 - i));
			if (swarmSizes.isEmpty()) return null;
			ThreatStrikeFGI sent = sendStrike(params, colony, source, target, swarmSizes, paid[0],
					ThreatFuel.ly(source, target.getStarSystem()),
					" [staged: " + taken + " swarm(s) from " + plan.from.size() + " walk(s), " + plan.built
							+ " built; defence " + (Float.isNaN(expectedDef) ? "seen " : "expected ") + (int) stagedDef[0]
							+ (ThreatIncConfig.strikeFundShare() > 0f
									? ", strike fund left " + (int) ThreatColonyManager.strikeFund()
									: ", hive bank before " + (int) ThreatColonyManager.hivePoolableFP(colony)) + " FP]");
			// what it was sized for, against what it meets (ThreatStrikeFGI.reportMet)
			if (sent != null) sent.setExpected(stagedDef[0], target);
			return sent;
		}
		int sendable = ThreatColonyManager.garrisonAvailableForLaunch(colony);
		// (2026-09-29: closed economy - the fleets are re-embodied at their
		// expedition size, which can weigh more than the swarms that left: a
		// swarm shot under strength, or the strength multiplier's up-tier. The
		// staging colony's bank pays that excess, so the muster is what it can
		// pay for: every sendable swarm if the bank covers the estimate, else
		// one fleet fewer at a time - never a strike the bank cannot pay, and
		// the swarms it cannot pay for stay home)
		// One sorted walk of the pool (2026-09-29 review: every step re-peeked,
		// re-sorting every garrison): a muster of n fleets takes the walk's
		// first n (peekMuster), so the excess of each n is a running sum. Not
		// monotone - a swarm can weigh more than its re-embodiment - so every
		// n is read, the largest the bank pays for wins
		java.util.List<ThreatColonyManager.MusterFleet> walk = ThreatColonyManager.peekMuster(colony, sendable);
		float[] excessOf = new float[walk.size() + 1];
		float[] fpOf = new float[walk.size() + 1];
		for (int i = 0; i < walk.size(); i++) {
			java.util.List<Integer> sizes = new ArrayList<Integer>();
			for (int size : walk.get(i).sizes) sizes.add(strikeFleetSize(size));
			float est = ThreatStrikeFGI.estimateFP(sizes);
			excessOf[i + 1] = excessOf[i] + est - walk.get(i).fp;
			fpOf[i + 1] = fpOf[i] + est;
		}
		// the passage there and back comes out of the hive's fuel (ThreatFuel):
		// the muster is also no bigger than the stock fuels
		float ly = ThreatFuel.ly(source, target.getStarSystem());
		float daysAway = ThreatReach.strikeDays(ly);
		int count = walk.size();
		// ...and while the defence is massed, no bigger than the posture leaves free (ThreatPosture.strikeCapFP)
		String[] why = { null };
		float cap = ThreatPosture.strikeCapFP(source, target, why);
		if (cap < Float.MAX_VALUE) {
			float sum = 0f;
			count = 0;
			while (count < walk.size() && sum + walk.get(count).fp <= cap) sum += walk.get(count++).fp;
			if (count <= 0) {
				if (walk.size() > 0) {
					ThreatIncConfig.logQuiet("strikehome:" + colony.getId(), "Strike from " + colony.getName()
							+ " held: " + why[0]);
				}
				return null;
			}
		}
		for (; count > 0; count--) {
			float excess = excessOf[count];
			if (!ThreatFuel.canPay(ThreatFuel.passage(fpOf[count], ly, true))) continue;
			// ...and no bigger than the supplies the colonies leave and the stock keep away (ThreatReach)
			if (!ThreatReach.canSustain(fpOf[count], daysAway)) continue;
			if (excess <= 0f || ThreatColonyManager.canAffordFP(colony, excess)) break;
		}
		if (count <= 0) {
			if (sendable > 0 && walk.size() > 0
					&& !ThreatFuel.canPay(ThreatFuel.passage(fpOf[1], ly, true))) {
				ThreatFuel.held("strike from " + colony.getName());
			} else if (sendable > 0 && walk.size() > 0 && !ThreatReach.canSustain(fpOf[1], daysAway)) {
				ThreatIncConfig.logQuiet("strikewait:" + colony.getId(), "Strike from " + colony.getName()
						+ " held: the colonies leave " + (int) ThreatReach.spare() + " supplies a month and "
						+ (int) ThreatReach.freeStock() + " in stock, one swarm burns "
						+ (int) ThreatReach.suppliesPerMonth(fpOf[1]) + " a month for " + (int) daysAway + " days");
			} else if (sendable > 0) {
				ThreatIncConfig.log("Strike from " + colony.getName() + " held: the bank ("
						+ (int) ThreatColonyManager.bankedFP(colony) + " FP) cannot re-embody even one swarm");
			}
			return null;
		}
		float[] paid = { 0f };
		java.util.List<Integer> mustered = ThreatColonyManager.consumeGarrison(colony, count, paid);
		if (mustered.isEmpty()) return null;
		java.util.List<Integer> swarmSizes = new ArrayList<Integer>();
		for (int size : mustered) swarmSizes.add(strikeFleetSize(size));
		return sendStrike(params, colony, source, target, swarmSizes, paid[0], ly, null);
	}

	/**
	 * The launch itself, for swarms mustered from the garrison (launchStrike)
	 * or built for the strike (strikeStaged): packs them, draws what they
	 * weigh above {@code paid} from the staging colony's bank, pays the
	 * passage and books the strike. {@code note} ends the log line.
	 */
	protected ThreatStrikeFGI sendStrike(GenericRaidParams params, MarketAPI colony, StarSystemAPI source,
			MarketAPI target, java.util.List<Integer> swarmSizes, float paid, float ly, String note) {
		// each swarm is re-embodied as EXACTLY the swarm that left orbit (its
		// fabrication tier rides the fleet's memory); the strength multiplier
		// up- or down-tiers the re-embodiment for players who want it
		// ...and the swarms fly packed, as few fleets as maxShipsInAIFleet
		// allows (2026-09-29 review: a fleet a swarm, dozens of them): an
		// entry a fleet, its swarms' sizes summed, so the strength is the
		// same and the count - the passes, the board - is the real fleets'
		java.util.List<java.util.List<Integer>> packs = ThreatStrikeFGI.pack(swarmSizes);
		for (java.util.List<Integer> pack : packs) params.fleetSizes.add(ThreatStrikeFGI.packSize(pack));
		if (params.raidParams.bombardment == null) {
			params.raidParams.raidsPerColony = expeditionPasses(params.fleetSizes.size());
		}
		// the estimated excess is drawn now and booked on the strike; the
		// spawn settles the rest against what the fleets really weigh.
		// Estimated swarm by swarm: a packed entry is no swarm's size
		float drawn = Math.max(0f, ThreatStrikeFGI.estimateFP(swarmSizes) - paid);
		if (drawn > 0f) ThreatColonyManager.chargeFP(colony, drawn);
		ThreatFuel.pay(Math.min(ThreatFuel.stock(),
				ThreatFuel.passage(ThreatStrikeFGI.estimateFP(swarmSizes), ly, true)));
		ThreatReach.commit(ThreatReach.awayFP(ThreatStrikeFGI.estimateFP(swarmSizes), paid));
		ThreatReach.note("strike", ly);

		ThreatStrikeFGI strike = new ThreatStrikeFGI(params);
		strike.setPacks(packs);
		strike.setLedger(colony.getId(), paid + drawn);
		Global.getSector().getIntelManager().addIntel(strike);
		getStrikeList().add(strike);

		if (target.isPlayerOwned()) {
			ThreatIncData.setPlayerStruck();
		}
		// the struck faction's scouts and task force answer when the strike is
		// SEEN (detectStrikes), not when it is launched - without strike
		// detection that is the same moment
		if (strike.isDetected()) onStrikeDetected(strike);

		ThreatIncConfig.log("Strike launched from " + source.getName() + " at " + target.getName()
				+ " (" + target.getFactionId() + ", " + (int) ly + " ly, ~" + (int) ThreatReach.strikeDays(ly)
				+ " days away; " + swarmSizes.size() + " swarm(s) mustered in " + packs.size() + " fleet(s), "
				+ (int) paid + " FP + "
				+ (int) drawn + " drawn from the bank, sweeping "
				+ params.raidParams.allowedTargets.size()
				+ " world(s) in " + target.getStarSystem().getName() + ")" + (note != null ? note : ""));
		return strike;
	}


	/**
	 * Strike warning (docs/frontlines.md): a strike nobody has seen is hidden.
	 * Each poll, a strike whose fleets are in sight of the player, share a
	 * system with a colony or outpost, or fly within strikeDetectLY of a
	 * military world or frontline outpost in hyperspace, is spotted - and the
	 * struck faction answers from then on.
	 */
	protected void detectStrikes() {
		for (Object curr : new ArrayList<Object>(getStrikeList())) {
			if (!(curr instanceof ThreatStrikeFGI)) continue;
			ThreatStrikeFGI strike = (ThreatStrikeFGI) curr;
			if (strike.isDetected() || strike.isEnded() || strike.isEnding()) continue;
			String by = null;
			if (strike.isSpawnedFleets()) {
				for (CampaignFleetAPI fleet : strike.getFleets()) {
					by = ThreatFrontlines.detectedBy(fleet);
					if (by != null) break;
				}
			} else if (strike.getRoute() != null) {
				// far from the player the group flies as an abstract route
				// (vanilla spawns fleets only near the player): read its place
				com.fs.starfarer.api.impl.campaign.fleets.RouteManager.RouteData route = strike.getRoute();
				com.fs.starfarer.api.campaign.LocationAPI loc = route.getCurrent() != null
						? route.getCurrent().getCurrentContainingLocation() : null;
				by = ThreatFrontlines.detectedAt(loc, route.getInterpolatedHyperLocation());
				// unseen by any world: a patrol out there may meet it (ThreatScouts.sight)
				if (by == null) {
					float fp = 0f;
					if (strike.getParams() != null && strike.getParams().fleetSizes != null) {
						for (Integer size : strike.getParams().fleetSizes) {
							if (size != null) fp += size * ThreatGroundFronts.ABSTRACT_FP_PER_POINT;
						}
					}
					ThreatScouts.sight(strike, loc, route.getInterpolatedHyperLocation(), fp, true);
				}
			}
			// the payload has begun: it is at the target, seen or not
			if (by == null && strike.getCurrentAction() != null
					&& strike.getCurrentAction() == strike.getRaidAction()) {
				by = "its target";
			}
			if (by == null) continue;
			strike.markDetected(by);
			onStrikeDetected(strike);
		}
	}

	/** A patrol brought home the sighting of a strike (ThreatScouts.deliver): seen now, if it still flies unseen. */
	public static void strikeReported(String key, String by) {
		if (instance == null || key == null) return;
		for (Object curr : new ArrayList<Object>(getStrikeList())) {
			if (!(curr instanceof ThreatStrikeFGI)) continue;
			ThreatStrikeFGI strike = (ThreatStrikeFGI) curr;
			if (strike.isDetected() || strike.isEnded() || strike.isEnding()) continue;
			if (!key.equals(ThreatScouts.strikeKey(strike))) continue;
			strike.markDetected(by);
			instance.onStrikeDetected(strike);
			return;
		}
	}

	/** The struck NPC faction's scouts get a lead and its task force sails; outposts call relief. */
	protected void onStrikeDetected(ThreatStrikeFGI strike) {
		if (strike.getParams() == null || strike.getParams().raidParams == null) return;
		MarketAPI colony = strike.getParams().source;
		StarSystemAPI source = colony != null ? colony.getStarSystem() : null;
		java.util.List<MarketAPI> targets = struckWorlds(strike);
		MarketAPI target = targets.isEmpty() ? null : targets.get(0);
		// seen late, the world may already be gone
		if (target != null && !target.isInEconomy()) target = null;
		// the struck faction mobilises (docs/strategy-layer.md): from here on
		// its colonies stock reserves, its logistics run and its fleets take
		// orders. NPC and player alike - once the strike is seen
		if (target != null) ThreatWarState.recordStrike(target);
		// no task force against a hive that died while the strike flew unseen
		boolean hiveAlive = colony != null && colony.isInEconomy()
				&& Factions.THREAT.equals(colony.getFactionId());
		// every other faction with a world in the sweep - since 2026-10-05 in
		// the system, the humans not knowing the worlds (struckWorlds) - is struck as well
		// (2026-10-02, run hw3: from phase 3 the sweep takes in worlds of
		// factions not at war, and only the primary's owner mobilised - the
		// swarm landed on Nomios and Agreus 900 days before the independents
		// did). One strike a faction; its scouts get the same lead
		java.util.Set<String> struck = new java.util.HashSet<String>();
		if (target != null) struck.add(target.getFactionId());
		for (MarketAPI other : targets) {
			if (other == null || other == target || !other.isInEconomy()) continue;
			if (Factions.THREAT.equals(other.getFactionId()) || !struck.add(other.getFactionId())) continue;
			ThreatWarState.recordStrike(other);
			if (source != null && hiveAlive && !other.isPlayerOwned()) {
				ThreatScouts.addLead(other.getFactionId(), source.getId());
			}
		}
		if (target != null && source != null && hiveAlive && !target.isPlayerOwned()) {
			// an NPC colony was struck: its scouts go looking for where the
			// strike came from. A task force goes against the attacking colony's
			// garrison only if its hive is already found - none follows later
			ThreatScouts.addLead(target.getFactionId(), source.getId());
			dispatchFactionResponse(target, source, colony);
		}
		ThreatFrontlines.sendRelief(strike, random);
	}

	/**
	 * The worlds the humans read a seen strike as bound for: every world they
	 * hold in its system, the largest of a faction that fights first
	 * (2026-10-05, the user: "humans shouldn't know the exact world just the
	 * system"). With strikeSeenBySystem off, the worlds on its list, the
	 * picked one first, as before.
	 */
	protected static java.util.List<MarketAPI> struckWorlds(ThreatStrikeFGI strike) {
		StarSystemAPI where = strike.getParams().raidParams.where;
		if (!ThreatIncConfig.strikeSeenBySystem() || where == null) return strike.getParams().raidParams.allowedTargets;
		java.util.List<MarketAPI> out = new ArrayList<MarketAPI>();
		for (MarketAPI m : Global.getSector().getEconomy().getMarkets(where)) {
			if (m == null || m.getPrimaryEntity() == null || m.getFaction() == null) continue;
			if (Factions.THREAT.equals(m.getFactionId())) continue;
			if (m.getMemoryWithoutUpdate().getBoolean(ThreatColonyManager.COLONY_FLAG)) continue;
			out.add(m);
		}
		java.util.Collections.sort(out, new java.util.Comparator<MarketAPI>() {
			public int compare(MarketAPI a, MarketAPI b) {
				boolean fa = !a.isPlayerOwned() && !ThreatWarState.excluded(a.getFactionId());
				boolean fb = !b.isPlayerOwned() && !ThreatWarState.excluded(b.getFactionId());
				if (fa != fb) return fa ? -1 : 1;
				return b.getSize() - a.getSize();
			}
		});
		return out;
	}

	/**
	 * Reactive defense: the struck colony's faction musters a task force from its
	 * nearest military world and sends it against the Threat colony that launched
	 * the strike - it fights the Defense Swarms orbiting the colony planet.
	 * Breaking the garrison opens the colony to bombardment (theirs or yours).
	 */
	protected void dispatchFactionResponse(MarketAPI struckColony, StarSystemAPI hiveSystem, MarketAPI threatColony) {
		if (!ThreatIncConfig.responseEnabled()) return;
		if (threatColony == null || threatColony.getPrimaryEntity() == null) return;

		FactionAPI faction = struckColony.getFaction();
		if (faction == null || faction.isPlayerFaction()) return;
		// an excluded faction (pirates) runs no military operations at all
		if (ThreatWarState.excluded(faction.getId())) return;
		// SAVING HOLDS THE REST (the user, 2026-12-15): no task force while the navy saves for its expedition
		if (ThreatGrandFleets.holding(faction.getId())) {
			ThreatIncConfig.logQuiet("held:" + faction.getId(), "Held: " + faction.getId() + " sends no task force - its navy is saving for an expedition");
			return;
		}
		// no counter-attack on a hive no one has found: the scouts go first
		if (!ThreatScouts.sectorKnows(hiveSystem.getId())) return;

		MarketAPI base = findResponseBase(faction, hiveSystem);
		if (base == null) return; // no military world in reach: the faction can't respond

		// measured at the BASE's system: the hive system is enemy territory where
		// the faction has no assets, so strength there is ~0 and every task force
		// would collapse to the minimum difficulty
		float strength = WarSimScript.getFactionStrength(faction, base.getStarSystem());
		int minDiff = ThreatIncConfig.responseMinDifficulty();
		// the faction's whole strength converts into a FLOTILLA, not one fleet:
		// a real navy answers a hive system with a battle group, a backwater
		// militia still sends its one gunboat squadron. Sized to the budget and
		// what the depot pays for (2026-09-29: it stopped at four fleets of
		// responseMaxDifficulty 10 - 250 FP a fleet, not vanilla's scale, as
		// these are built on fleet points), in fleets of softenFleetFP, the
		// mod's hunting-fleet size; vanilla prunes each to maxShipsInAIFleet
		int budget = Math.max(minDiff,
				minDiff + Math.round(strength / ThreatIncConfig.responseStrengthDivisor()));
		int least = Math.max(1, minDiff);
		int perFleet = Math.max(least,
				Math.round(ThreatIncConfig.softenFleetFP() / FP_PER_RESPONSE_DIFFICULTY));

		StarSystemAPI baseSystem = base.getStarSystem();
		SectorEntityToken baseEntity = base.getPrimaryEntity();
		if (baseSystem == null || baseEntity == null) return;

		// a mobilised faction pays for the sortie out of its base's reserves,
		// fuel for the distance and supplies for the fleets, fleet by fleet: a
		// fleet sails only while the depot can pay for it
		boolean pays = ThreatWarState.isAtWar(faction);
		float dist = Misc.getDistanceLY(baseSystem.getLocation(), hiveSystem.getLocation());
		float fuelPerPoint = dist * ThreatIncConfig.expeditionFuelPerPointLY();
		// the deposit and, beside it, the hold each fleet carries (docs/fleet-provisions.md)
		float depositPerPoint = ThreatIncConfig.expeditionSuppliesPerPoint();
		float suppliesPerPoint = depositPerPoint + ThreatReach.sortieHoldPerPoint(faction.getId(), dist);
		float fuelDrawn = 0f;
		float suppliesDrawn = 0f;

		java.util.List<CampaignFleetAPI> fleets = new ArrayList<CampaignFleetAPI>();
		int spent = 0;
		// budget falls by at least one point a fleet, so this ends; the guard
		// only stops a runaway strength read
		for (int guard = 0; budget >= least; guard++) {
			if (guard >= SIEGE_FLEETS_SANITY) {
				ThreatIncConfig.log("Task force from " + base.getName() + " hit the sanity stop at "
						+ fleets.size() + " fleets");
				break;
			}
			int difficulty = Math.min(budget, perFleet);
			if (pays) {
				// the last fleet shrinks to what the depot can still pay for
				float payable = Float.MAX_VALUE;
				if (fuelPerPoint > 0f) payable = Math.min(payable, ThreatReserves.available(base,
						com.fs.starfarer.api.impl.campaign.ids.Commodities.FUEL) / fuelPerPoint);
				if (suppliesPerPoint > 0f) payable = Math.min(payable, ThreatReserves.available(base,
						com.fs.starfarer.api.impl.campaign.ids.Commodities.SUPPLIES) / suppliesPerPoint);
				if (payable < difficulty) difficulty = (int) payable;
				if (difficulty < least) {
					ThreatIncConfig.log("Task force from " + base.getName() + ": the depot pays for "
							+ fleets.size() + " fleet(s), " + spent + " of " + (spent + budget) + " points");
					break;
				}
			}
			// vanilla's 0-10 "standard fleet" scale tops out around a bounty
			// fleet - a rounding error against a hive garrison. Build with
			// direct fleet points instead, quality and doctrine drawn from the base
			float fp = difficulty * FP_PER_RESPONSE_DIFFICULTY;
			FleetParamsV3 fleetParams = new FleetParamsV3(
					base,
					base.getLocationInHyperspace(),
					faction.getId(),
					null,
					FleetTypes.TASK_FORCE,
					fp,           // combat
					fp * 0.1f,    // freighters
					fp * 0.1f,    // tankers
					0f, 0f, 0f,   // transports/liners/utility
					0f);
			// built at the points paid for, not the base's fleet-size multiplier on
			// top (2026-09-29: closed economy - a 1.5 multiplier sailed half again free)
			fleetParams.ignoreMarketFleetSizeMult = true;
			CampaignFleetAPI fleet = FleetFactoryV3.createFleet(fleetParams);
			if (fleet == null || fleet.isEmpty()) break;
			ThreatFleetComposer.beltGuard(fleet);

			baseSystem.addEntity(fleet);
			fleet.setLocation(baseEntity.getLocation().x, baseEntity.getLocation().y);
			// the fleet name gets the faction prefix from the game, so the name
			// itself must not repeat it - "Tri-Tachyon Tri-Tachyon Task Force"
			fleet.setName("Task Force");
			fleet.setNoFactionInName(false);
			fleet.getMemoryWithoutUpdate().set(MemFlags.MEMORY_KEY_MAKE_AGGRESSIVE, true);
			fleet.getMemoryWithoutUpdate().set(MemFlags.MEMORY_KEY_WAR_FLEET, true);
			// under orders: no response script may borrow it (ThreatFleetOrders.buildTaskForce)
			fleet.getMemoryWithoutUpdate().set(MemFlags.FLEET_NO_MILITARY_RESPONSE, true);
			fleet.getMemoryWithoutUpdate().set("$threatinc_response", true);

			// nothing queued behind the attack: when it runs out the intel sends
			// the fleet home through ThreatReturns, to settle (2026-09-29: closed
			// economy - a queued despawning return ended it unsettled)
			fleet.addAssignment(FleetAssignment.ATTACK_LOCATION, threatColony.getPrimaryEntity(), 120f,
					"attacking the Threat colony in the " + hiveSystem.getNameWithLowercaseType());

			if (pays) {
				float fuel = ThreatReserves.drawAbove(base,
						com.fs.starfarer.api.impl.campaign.ids.Commodities.FUEL, difficulty * fuelPerPoint);
				float supplies = ThreatReserves.drawAbove(base,
						com.fs.starfarer.api.impl.campaign.ids.Commodities.SUPPLIES, difficulty * suppliesPerPoint);
				// each fleet remembers what it cost, for the refund when it comes home:
				// the deposit first, the rest of the draw is its hold
				float deposit = Math.min(supplies, difficulty * depositPerPoint);
				ThreatReturns.provision(fleet, base.getId(), fuel, deposit);
				ThreatReturns.setHold(fleet, supplies - deposit);
				// vanilla prunes a fleet to maxShipsInAIFleet: pay only for what was built
				float share = Math.min(1f, ThreatSoftening.combatFP(fleet) / Math.max(1f, fp));
				if (share < ThreatSoftening.BUILT_SHORT) {
					ThreatSoftening.refundShort(fleet, base, 1f - share);
					fuel *= share;
					supplies *= share;
				}
				fuelDrawn += fuel;
				suppliesDrawn += supplies;
			}
			fleets.add(fleet);
			spent += difficulty;
			budget -= difficulty;
			// leftover too small to be worth a straggler fleet: the loop's test
		}
		if (fleets.isEmpty()) return;
		if (pays) {
			ThreatIncConfig.log("Expedition draw (task force) at " + base.getName() + ": "
					+ (int) fuelDrawn + " fuel, " + (int) suppliesDrawn + " supplies");
		}

		ThreatResponseIntel intel = new ThreatResponseIntel(fleets, faction, base.getName(),
				threatColony, hiveSystem.getNameWithLowercaseTypeShort());
		Global.getSector().getIntelManager().addIntel(intel);
		getResponseList().add(intel);

		ThreatIncConfig.log(faction.getId() + " dispatched a task force from " + base.getName()
				+ " (" + fleets.size() + " fleet(s), total difficulty " + spent
				+ ") against the Threat in " + hiveSystem.getName());
	}

	/**
	 * Siege expeditions against hive colonies (see ThreatPurgeFGI for the
	 * doctrine - tactical bombardment and commando raids feeding the decline
	 * engine; bombardment never reduces hive population). Three triggers: a
	 * colony whose garrison has been wiped out draws a siege at any size (the
	 * window of opportunity); a colony still small (purgePreemptMaxSize) draws
	 * a preemptive siege garrison or not - navies do not politely wait for a
	 * foothold to grow into a fortress; and a defended larger colony draws the
	 * rare full assault, with extra escorts, on a stretched cooldown.
	 */
	/**
	 * Hive system id -> when a hunting force last thinned it (ThreatSoftening:
	 * a colony's swarms gone, or a force done). Not saved. A hunt took Alpha
	 * Novy Tayvay I's swarms to 355 FP and opened the orbit gate, but sieges
	 * are weighed on the monthly tick and the hive had regrown to 3,233 FP
	 * before the next one; now a thinned system is looked at on the next poll,
	 * on the follow-up cooldown of a wounded colony.
	 */
	protected static final java.util.Map<String, Long> THINNED = new java.util.HashMap<String, Long>();
	protected static boolean siegePassPending;

	/** A hunting force has thinned the system's swarms: weigh its sieges on the next poll. */
	public static void huntThinned(String systemId) {
		if (systemId == null) return;
		THINNED.put(systemId, Global.getSector().getClock().getTimestamp());
		siegePassPending = true;
		ThreatAttackPlanner.newsForAll("a hunt thinned the swarms in " + systemId);
	}

	/** Whether a hunt thinned the system within purgeFollowUpDays. */
	protected static boolean recentlyThinned(String systemId) {
		Long when = THINNED.get(systemId);
		if (when == null) return false;
		float days = Global.getSector().getClock().getElapsedDaysSince(when);
		// negative: stamped in a timeline an earlier save was loaded over
		return days >= 0f && days < ThreatIncConfig.purgeFollowUpDays() * timeScale();
	}

	/** Forgets the not-saved siege state (thinned systems, strength reads): a load must not inherit the abandoned timeline's. */
	public static void forgetThinned() {
		THINNED.clear();
		siegePassPending = false;
		SIEGE_STRENGTH.clear();
		// a reload at the same clock instant would otherwise hand out the old session's markets
		BASES_MEMO.clear();
		DONORS_MEMO.clear();
		basesMemoStamp = Long.MIN_VALUE;
		TARGETS_MEMO.clear();
		targetsMemoStamp = Long.MIN_VALUE;
		NEED_MEMO.clear();
		needMemoStamp = Long.MIN_VALUE;
		RAZE_MEMO.clear();
		razeMemoStamp = Long.MIN_VALUE;
		payableMemoStamp = Long.MIN_VALUE;
		WarFootingDemand.forgetPeacetimeDemand();
	}

	protected void tryPurgeBombardments() {
		if (!ThreatIncConfig.responsePurgeEnabled()) return;
		// the attack planner picks the sieges now, from each faction's reports
		// (ThreatAttackPlanner, 2026-10-01); this pass is the old way, kept for
		// attackPlanner off
		if (ThreatIncConfig.attackPlanner() || ThreatIncConfig.warCouncil()) return;

		// a siege takes the whole system, so each system is weighed once a pass:
		// its sibling colonies re-ran the same sizing after a postponement
		java.util.Set<String> weighed = new java.util.HashSet<String>();
		// the low-hanging fruit first (user's rule 2026-09-27): the easiest hives
		// claim the marines and the reserves before the hard ones - after the
		// systems a faction presses (ThreatFactionStance, 2026-10-01)
		ThreatFactionStance.refresh();
		for (MarketAPI colony : ThreatFactionStance.pressedFirst(easiestFirst(null, ThreatIncData.getAllLiveColonyMarkets()))) {
			// no siege of a hive no one has found (ThreatScouts)
			if (!ThreatScouts.sectorKnows(colony)) continue;

			StarSystemAPI system = colony.getStarSystem();
			if (system == null) continue;
			if (onPurgeCooldown(null, colony)) continue;
			if (!weighed.add(system.getId())) continue;

			// nearest military world of a MOBILISED NPC faction within response
			// range. Only a faction in war mode keeps a reserve ledger, and the
			// expedition's troops, armaments, fuel and supplies are drawn from
			// that base's reserve (launchSiegeExpedition) - a faction the swarm
			// has never struck launches nothing, because it has nothing banked
			// to launch with (decided 2026-09-05: no expedition from nowhere)
			// The nearest base is the system's (it stages, and it alone is barred
			// from hunting there); while it cannot pay, the next nearest in reach
			// may sail instead - every Persean siege of Run 6 came from the same
			// two bases while the rest of the League's depots sat full. Those
			// that can pay go first, cheapest first (cheapestFirst)
			java.util.List<MarketAPI> bases = siegeBasesFor(system);
			if (bases.isEmpty()) continue;
			MarketAPI nearest = bases.get(0);
			// the factions pressing this system sail first (ThreatFactionStance)
			bases = ThreatFactionStance.pressingFirst(system, cheapestFirst(system, bases));
			java.util.List<MarketAPI> targets = null;
			MarketAPI base = null;
			MarketAPI first = null;
			FactionAPI faction = null;
			int difficulty = 0;
			ThreatPurgeFGI purge = null;
			// every base in reach is weighed, in that order, until one sails
			// (2026-09-29: siegeBaseTries stopped at the third that could take
			// anything); tries counts those with something to take, for the log
			int tries = 0;
			for (int i = 0; i < bases.size() && purge == null; i++) {
				base = bases.get(i);
				faction = base.getFaction();
				// a faction already besieging the system may send another at the
				// worlds no running siege has booked (2026-09-29): siegeTargets
				// leaves out every booked world, its own sieges' included
				// relief before offensives (user, 2026-09-27): no new siege while
				// one of the faction's own invaded worlds is owed relief it can send
				if (ThreatFleetOrders.reliefOwed(faction)) continue;
				// consolidating, only a spoiling blow at a system facing it
				// HOME UNDER ATTACK (the user, 2026-10-20): no siege sails while an own world is under a Threat army
				if (ThreatGroundFronts.homeUnderAttack(faction.getId())
						&& !ThreatGroundFronts.homeFightIn(faction.getId(), system.getId())) continue; // but the home fight (2026-10-26)
				if (!ThreatFactionStance.siegeAllowed(faction, system)) continue;
				// ONE sizing (siegeTargets + siegeSizesFor) for the launch, the hunting gate
				// (hasSiegeableHive) and the convoy planner (ThreatConvoys.stagingTargets): a base
				// judged able to take the orbit sails the flotilla that was judged,
				// or the judgement locks it out of both sieging and hunting
				targets = siegeTargets(base, faction, system);
				// the trigger colony is off its cooldown, but need not be a target:
				// siegeTargets falls back to worlds on cooldown so the convoys stage
				// toward one, and nothing sails at them
				if (targets.isEmpty() || !anySiegeReady(ThreatIntel.observerOf(faction), targets)) continue;
				tries++;
				if (first == null) first = base;
				difficulty = siegeDifficulty(base, faction, targets, anyTargetGarrisoned(ThreatIntel.observerOf(faction), targets));
				java.util.List<Integer> fleetSizes = siegeSizesFor(base, faction, targets, 0f);
				if (tries == 1 && ThreatIncConfig.debugLogging()) {
					java.util.Set<String> raze = razeWorlds(base, faction, system, targets);
					ThreatIncConfig.logQuiet("sizing:" + system.getId(), "Siege sizing vs " + system.getName() + ": " + fleetSizes.size()
							+ " fleets, ground str ~" + (int) siegeRaidStrEstimate(fleetSizes)
							+ " against " + (int) siegeRaidStrNeeded(landTargets(targets, raze), ThreatIntel.observerOf(faction)) + " needed, ~"
							+ (int) ThreatAidCapacity.expeditionPoints(fleetSizes) + " FP against "
							+ (int) siegeOrbitWeighed(faction, targets) + " FP of Defense Swarms weighed ("
							+ (int) siegeOrbitFaced(ThreatIntel.observerOf(faction), targets) + " over the strongest world)"
							+ (raze.isEmpty() ? "" : ", razing " + raze.size() + " of " + targets.size()));
				}
				// a postponed (short of marines) or refused (over free FP) launch
				// returns null WITHOUT stamping the siblings' cooldown - so if we
				// announced regardless, every colony in the system would each fire
				// its own "launched a purge expedition" beat for an expedition that
				// never sailed (2 for a 2-colony system, 4 for a 4-colony one)
				purge = launchSiegeExpedition(base, faction, system,
						targets, fleetSizes, false, random);
				if (purge != null && base != first) {
					ThreatIncConfig.log("Siege of " + system.getName() + " sails from " + base.getName()
							+ ": " + first.getName() + ", the first base weighed, cannot pay for it");
				}
				if (purge != null && base != nearest && base.getStarSystem() != null
						&& nearest.getStarSystem() != null) {
					ThreatIncConfig.log("Siege of " + system.getName() + " sails from " + base.getName() + " ("
							+ (int) Misc.getDistanceLY(base.getStarSystem().getLocation(), system.getLocation())
							+ " ly), not the nearest base, " + nearest.getName() + " ("
							+ (int) Misc.getDistanceLY(nearest.getStarSystem().getLocation(), system.getLocation())
							+ " ly)");
				}
			}
			if (purge == null) continue;
			announceSiege(faction, system, targets, purge, difficulty);
		}
	}

	/**
	 * A siege the planner chose (ThreatAttackPlanner, 2026-10-01): the base's
	 * flotilla against these worlds, sized and launched as the monthly pass
	 * launched it (siegeSizesFor, launchSiegeExpedition - its own gates postpone
	 * what the pools cannot pay), and announced. The expedition, or null.
	 */
	public static ThreatPurgeFGI launchPlanned(MarketAPI base, FactionAPI faction, StarSystemAPI system,
			java.util.List<MarketAPI> targets, Random random) {
		if (base == null || faction == null || system == null || targets == null || targets.isEmpty()) return null;
		// THE GRAND FLEET (the user, 2026-10-26): no sized NPC siege; the faction attacks as one grand fleet
		if (ThreatIncConfig.npcGrandFleet() && !faction.isPlayerFaction()) return null;
		int difficulty = siegeDifficulty(base, faction, targets,
				anyTargetGarrisoned(ThreatIntel.observerOf(faction), targets));
		java.util.List<Integer> fleetSizes = siegeSizesFor(base, faction, targets, 0f);
		ThreatPurgeFGI purge = launchSiegeExpedition(base, faction, system, targets, fleetSizes, false, random);
		if (purge != null) announceSiege(faction, system, targets, purge, difficulty);
		return purge;
	}

	/**
	 * The launch's orbit gate alone ("the orbit first", launchSiegeExpedition),
	 * for a system the planner holds back once its chance is met: when the
	 * swarms the faction last saw over these worlds outweigh the largest siege
	 * the base can field, the postponement is logged and the bounty goes up as
	 * the launch would post it, so the hunts and the player still thin what no
	 * siege of the faction can take. True when the orbit outweighs it.
	 */
	public static boolean orbitBounty(MarketAPI base, FactionAPI faction, StarSystemAPI system,
			java.util.List<MarketAPI> targets) {
		if (base == null || faction == null || system == null || targets == null || targets.isEmpty()) return false;
		if (!ThreatWarState.isAtWar(faction)) return false;
		float orbitNeed = siegeOrbitNeeded(faction, targets);
		float fieldable = ThreatAidCapacity.expeditionPoints(siegeSizesFor(base, faction, targets, 0f));
		if (orbitNeed <= 0f || fieldable >= orbitNeed) return false;
		int allowed = (int) (fieldable / Math.max(0.01f, ThreatIncConfig.npcSiegeOrbitMargin()));
		ThreatIncConfig.logQuiet("postpone:" + base.getId() + ":" + system.getId(), "Expedition postponed at "
				+ base.getName() + " against " + system.getName() + ": " + (int) fieldable + " FP against "
				+ (int) siegeOrbitWeighed(faction, targets) + " FP of Defense Swarms over " + system.getName()
				+ " (takes at most " + allowed + ")");
		ThreatSwarmBountyIntel.post(base, system, allowed);
		return true;
	}

	/** The launch's notice and log line: the player-facing beat of a siege. */
	protected static void announceSiege(FactionAPI faction, StarSystemAPI system, java.util.List<MarketAPI> targets,
			ThreatPurgeFGI purge, int difficulty) {
		// a purge launches at a colony whose garrison is gone; PREEMPTIVELY
		// at a foothold still small enough to stomp; or - rarest and
		// heaviest - as a full assault on a defended entrenched hive, with
		// extra escorts and on a stretched cooldown. Waiting for a hive to
		// disarm itself is how it gets to size 8. The sizing's own test
		// (siegeHeavyAssault) names the assault: one world both garrisoned and
		// too big to stomp; a garrisoned foothold beside a big empty hive is neither
		boolean defended = anyTargetGarrisoned(ThreatIntel.observerOf(faction), targets);
		int biggest = 0;
		for (MarketAPI t : targets) biggest = Math.max(biggest, t.getSize());
		boolean heavyAssault = siegeHeavyAssault(faction, targets);
		boolean preemptive = defended && !heavyAssault && biggest <= ThreatIncConfig.purgePreemptMaxSize();
		int inSystem = ThreatIncData.getLiveColonyMarkets(system.getId()).size();
		// the worlds it razes from orbit rather than lands on (razeWorlds)
		java.util.List<MarketAPI> razed = new ArrayList<MarketAPI>();
		for (MarketAPI t : targets) {
			if (purge.razes(t)) razed.add(t);
		}

		// the launch is the player-facing beat of the whole siege system:
		// always shown, one sentence
		ThreatNotice n;
		if (!razed.isEmpty() && razed.size() == targets.size()) {
			// nothing to land on: the fleets carry fuel, not troops
			n = ThreatNotice.titled("Bombing Expedition").icon(faction)
					.line("%s has launched a bombing expedition into the %s.",
							ThreatNotice.faction(faction), system.getNameWithLowercaseType());
		} else if (preemptive) {
			n = ThreatNotice.titled("Preemptive Siege").icon(faction)
					.line("%s has launched a preemptive siege expedition into the %s.",
							ThreatNotice.faction(faction), system.getNameWithLowercaseType())
					.line("Against the swarm's %s before they entrench.",
							targets.size() > 1 ? targets.size() + " colonies" : "young foothold");
		} else if (heavyAssault) {
			n = ThreatNotice.titled("Full Siege").icon(faction)
					.line("%s has committed to a full siege of the %s.",
							ThreatNotice.faction(faction), system.getNameWithLowercaseType())
					.line("Fighting through the Defense Swarms to bombard and land on its "
							+ "entrenched colonies.");
		} else {
			n = ThreatNotice.titled("Siege Expedition").icon(faction)
					.line("%s has launched a siege expedition into the %s.",
							ThreatNotice.faction(faction), system.getNameWithLowercaseType());
			if (targets.size() < inSystem) {
				n.line("Against %s of the %s Threat colonies there.", targets.size(), inSystem);
			} else if (targets.size() > 1) {
				n.line("Against all %s Threat colonies there.", targets.size());
			} else {
				n.line("Against the undefended Threat colony there.");
			}
		}
		if (!razed.isEmpty()) n.line("To saturate %s from orbit.", worldNames(razed));
		n.fleetOp(purge != null ? purge.opActor() : faction).send();
		ThreatIncConfig.log(faction.getId()
				+ (preemptive ? " preemptive" : heavyAssault ? " heavy-assault" : "")
				+ " purge expedition vs " + system.getName() + " (" + targets.size() + " of " + inSystem
				+ " colonies, difficulty " + difficulty
				+ (razed.isEmpty() ? "" : ", razing " + razed.size()) + ")");
	}

	/** Whether any of the worlds is off its siege cooldown for the observer: the launch's gate, and the hunting gate's (hasSiegeableHive). */
	public static boolean anySiegeReady(String observer, java.util.List<MarketAPI> targets) {
		for (MarketAPI t : targets) {
			if (!onPurgeCooldown(observer, t)) return true;
		}
		return false;
	}

	/**
	 * Whether the colony's last siege is too recent for the next one to launch.
	 * A defended world waits longer; whether it is defended is what the
	 * observer last saw (ThreatIntel; null: nothing known, so not defended).
	 */
	public static boolean onPurgeCooldown(String observer, MarketAPI colony) {
		StarSystemAPI system = colony.getStarSystem();
		boolean defended = ThreatIntel.worldFleets(observer, colony) > 0;
		boolean heavyAssault = defended && colony.getSize() > ThreatIncConfig.purgePreemptMaxSize();
		float cooldown = ThreatIncConfig.purgeCooldownDays() * timeScale();
		if (heavyAssault) cooldown *= ThreatIncConfig.purgeDefendedCooldownMult();
		// FOLLOW-UP PRESSURE: a wounded colony - a ground front on its
		// surface, or key organs still disrupted - draws the next
		// expedition on a short cooldown. Navies press an advantage;
		// without this, the recovery between full-interval visits erases
		// everything a lone expedition achieved.
		boolean wounded = ThreatGroundFronts.hasFront(colony)
				|| ThreatColonyManager.anyOrganDisrupted(colony)
				|| (system != null && recentlyThinned(system.getId()));
		if (wounded) {
			cooldown = Math.min(cooldown,
					ThreatIncConfig.purgeFollowUpDays() * timeScale());
		}
		Long last = ThreatIncData.lastPurgeTimes().get(colony.getId());
		if (last == null) return false;
		float since = Global.getSector().getClock().getElapsedDaysSince(last);
		return since >= 0f && since < cooldown;
	}

	/** The base an NPC siege of this hive system sails from: the nearest military world of a mobilised NPC faction in reach, or null. */
	public static MarketAPI siegeBaseFor(StarSystemAPI system) {
		java.util.List<MarketAPI> bases = siegeBasesFor(system);
		return bases.isEmpty() ? null : bases.get(0);
	}

	/**
	 * The markets a short NPC siege draws on (2026-09-26): every other market of
	 * the siege base's faction in reach of the hive system (expeditionRangeLY,
	 * the rule siegeBasesFor applies) that holds a reserve - bases and plain
	 * colonies alike - nearest the siege base first. Each gives everything
	 * above its floor (ThreatReserves.available: reserveFloorFraction of the
	 * largest cap seen; a market under a ground front gives nothing), with no
	 * donor keep share and no staging hold. Until then only sibling BASES gave,
	 * and only their spendable stock: in Run 5 (2.4 years, no player) the
	 * faction's marines covered the landing in 374 of 375 marine postponements
	 * but the base and its pool held a median tenth of them; supplies bound 220
	 * of 244 provision postponements at a median 299 in the depot against a
	 * 12,600 bill the faction held 2.5x of. Four sieges sailed.
	 *
	 * <p>Sibling forward bases give too (2026-09-29, overnight): run 6's
	 * Hegemony held 19-53k fuel at Alpha Spair I and Calu, both waiting on
	 * supplies, while Temblor next door postponed its siege for fuel 73 times
	 * across the whole run. A base keeps back its garrison's supply upkeep for
	 * siegeOutpostKeepMonths ({@link #donorAvailable}); the rest pays whichever
	 * of the faction's sieges is ready first.
	 *
	 * <p>In reach of the BASE, not the hive (2026-09-29): a donor's stock goes
	 * aboard at the base, nothing of it sails for the hive, so the reach is the
	 * convoys' between two markets ({@link #marketsReaching}). Weighed by each
	 * donor's own expeditionRangeLY to the hive, every depot without a military
	 * structure - reach 0 - was shut out.
	 */
	public static java.util.List<MarketAPI> siegeDonors(MarketAPI base, FactionAPI faction, StarSystemAPI system) {
		java.util.List<MarketAPI> result = new ArrayList<MarketAPI>();
		if (base == null || faction == null || system == null) return result;
		for (MarketAPI m : marketsReaching(faction, base)) {
			// a forward base keeps its garrison's upkeep back (donorAvailable)
			if (m != base) result.add(m);
		}
		final org.lwjgl.util.vector.Vector2f at = base.getStarSystem() != null
				? base.getStarSystem().getLocation() : system.getLocation();
		java.util.Collections.sort(result, new java.util.Comparator<MarketAPI>() {
			public int compare(MarketAPI a, MarketAPI b) {
				return Float.compare(Misc.getDistanceLY(a.getStarSystem().getLocation(), at),
						Misc.getDistanceLY(b.getStarSystem().getLocation(), at));
			}
		});
		return result;
	}

	/** Faction id + system id -> {@link #factionMarketsInReach}, for the clock instant in basesMemoStamp; not saved. */
	private static final java.util.Map<String, java.util.List<MarketAPI>> DONORS_MEMO =
			new java.util.HashMap<String, java.util.List<MarketAPI>>();

	/** Every market of the faction with a reserve, in reach of the hive system (expeditionRangeLY); memoised per clock instant like siegeBasesFor. */
	protected static java.util.List<MarketAPI> factionMarketsInReach(FactionAPI faction, StarSystemAPI system) {
		long now = Global.getSector().getClock().getTimestamp();
		if (now != basesMemoStamp) {
			BASES_MEMO.clear();
			DONORS_MEMO.clear();
			basesMemoStamp = now;
		}
		String key = faction.getId() + ":" + system.getId();
		java.util.List<MarketAPI> memo = DONORS_MEMO.get(key);
		if (memo == null) {
			memo = new ArrayList<MarketAPI>();
			for (MarketAPI m : ThreatReserves.marketsOf(faction.getId())) {
				if (m.getStarSystem() == null || ThreatReserves.get(m.getId()) == null) continue;
				if (Misc.getDistanceLY(m.getStarSystem().getLocation(), system.getLocation()) > expeditionRangeLY(m)) continue;
				memo.add(m);
			}
			DONORS_MEMO.put(key, memo);
		}
		return new ArrayList<MarketAPI>(memo);
	}

	/**
	 * Every market of the faction with a reserve whose stock reaches {@code to}
	 * (ThreatConvoys.stockReachLY: the convoys' reach between two markets), the
	 * market itself included; memoised per clock instant with factionMarketsInReach.
	 */
	public static java.util.List<MarketAPI> marketsReaching(FactionAPI faction, MarketAPI to) {
		java.util.List<MarketAPI> out = new ArrayList<MarketAPI>();
		if (faction == null || to == null || to.getStarSystem() == null) return out;
		long now = Global.getSector().getClock().getTimestamp();
		if (now != basesMemoStamp) {
			BASES_MEMO.clear();
			DONORS_MEMO.clear();
			basesMemoStamp = now;
		}
		String key = "to:" + faction.getId() + ":" + to.getId();
		java.util.List<MarketAPI> memo = DONORS_MEMO.get(key);
		if (memo == null) {
			memo = new ArrayList<MarketAPI>();
			for (MarketAPI m : ThreatReserves.marketsOf(faction.getId())) {
				if (m.getStarSystem() == null || ThreatReserves.get(m.getId()) == null) continue;
				if (Misc.getDistanceLY(m.getStarSystem().getLocation(), to.getStarSystem().getLocation())
						> ThreatConvoys.stockReachLY(m)) continue;
				memo.add(m);
			}
			DONORS_MEMO.put(key, memo);
		}
		out.addAll(memo);
		return out;
	}

	/**
	 * Every market of the faction with a reserve whose stock reaches a
	 * hyperspace location (ThreatConvoys.stockReachLY), nearest it first: a
	 * fleet's supply line where no market stands (ThreatGroundFronts.payOrdnance).
	 */
	public static java.util.List<MarketAPI> marketsReaching(FactionAPI faction, final org.lwjgl.util.vector.Vector2f hyperLoc) {
		java.util.List<MarketAPI> out = new ArrayList<MarketAPI>();
		if (faction == null || hyperLoc == null) return out;
		for (MarketAPI m : ThreatReserves.marketsOf(faction.getId())) {
			if (m.getStarSystem() == null || ThreatReserves.get(m.getId()) == null) continue;
			if (Misc.getDistanceLY(m.getStarSystem().getLocation(), hyperLoc) > ThreatConvoys.stockReachLY(m)) continue;
			out.add(m);
		}
		java.util.Collections.sort(out, new java.util.Comparator<MarketAPI>() {
			public int compare(MarketAPI a, MarketAPI b) {
				return Float.compare(Misc.getDistanceLY(a.getStarSystem().getLocation(), hyperLoc),
						Misc.getDistanceLY(b.getStarSystem().getLocation(), hyperLoc));
			}
		});
		return out;
	}

	/**
	 * The Path's markets whose marines join the faction's siege (user's call
	 * 2026-09-27): its strength is its zealots, and hives die to ground
	 * victories. Only while the Path is at war and Welcoming or better with the
	 * besieger (ThreatCoalition.willingness); drawn after the faction's own
	 * donors, each above its floor. In reach of the siege's base, as the
	 * faction's own donors (siegeDonors).
	 */
	protected static java.util.List<MarketAPI> zealotDonors(FactionAPI faction, MarketAPI base, StarSystemAPI system) {
		java.util.List<MarketAPI> out = new ArrayList<MarketAPI>();
		if (!ThreatIncConfig.pathZealotMarines() || faction == null || base == null || system == null) return out;
		// CONVOYS ONLY (the user, 2026-10-19): with the marine pool off the zealots are not pooled either - the Path's
		// markets sail marine convoys to an allied base short of them (ThreatConvoys.zealotConvoyDonors)
		if (!ThreatIncConfig.siegePoolMarines()) return out;
		if (Factions.LUDDIC_PATH.equals(faction.getId())) return out;
		FactionAPI path = Global.getSector().getFaction(Factions.LUDDIC_PATH);
		String key = "zealots:" + faction.getId() + ":" + system.getId();
		if (path == null || !ThreatWarState.isAtWar(path)) {
			ThreatIncConfig.logQuiet(key, "Zealots: none for " + faction.getId() + " at " + system.getName() + " - the Path is not at war");
			return out;
		}
		float will = ThreatCoalition.willingness(path, faction.getId());
		if (will < 0.5f) {
			ThreatIncConfig.logQuiet(key, "Zealots: none for " + faction.getId() + " at " + system.getName()
					+ " - the Path's willingness is " + String.format("%.2f", will) + " of 0.50");
			return out;
		}
		float held = 0f;
		for (MarketAPI m : marketsReaching(path, base)) {
			if (ThreatFrontlines.isOutpost(m)) continue;
			out.add(m);
			held += donorAvailable(m, base, com.fs.starfarer.api.impl.campaign.ids.Commodities.MARINES);
		}
		ThreatIncConfig.logQuiet(key, "Zealots: " + out.size() + " Path world(s) in reach of " + base.getName()
				+ " offer " + faction.getId() + " " + (int) held + " marines");
		return out;
	}

	/** Stock the siege base and its donors hold above their floors (the donors' net of the haul to the base), for the launch's gates. */
	protected static float siegePooled(MarketAPI base, java.util.List<MarketAPI> donors, String commodityId) {
		return ThreatReserves.available(base, commodityId) + donorsPooled(base, donors, commodityId);
	}

	/** The marines a siege from {@code base} against the system could put aboard now, as the launch reads them: the base's and its donors' above their floors, and the Path's zealots. */
	protected static float siegeMarinesPooled(MarketAPI base, FactionAPI faction, StarSystemAPI system) {
		String marines = com.fs.starfarer.api.impl.campaign.ids.Commodities.MARINES;
		java.util.List<MarketAPI> pool = ThreatIncConfig.siegePoolMarines() && !faction.isPlayerFaction()
				? siegeDonors(base, faction, system) : new ArrayList<MarketAPI>();
		float have = siegePooled(base, pool, marines);
		if (!faction.isPlayerFaction()) have += donorsPooled(base, zealotDonors(faction, base, system), marines);
		return have;
	}

	/** The donors' part of {@link #siegePooled}: what they give a siege at {@code base}, net of the haul there. */
	protected static float donorsPooled(MarketAPI base, java.util.List<MarketAPI> donors, String commodityId) {
		float have = 0f;
		for (MarketAPI m : donors) have += donorAvailable(m, base, commodityId);
		return have;
	}

	/**
	 * What a donor gives a siege at {@code base}: its stock above the floor
	 * ({@link #donorHolds}), net of the haul there (ThreatConvoys.netOfHaul,
	 * 2026-10-01: the stock goes aboard at the base, and with no radius left
	 * it pays its passage like any convoy).
	 */
	protected static float donorAvailable(MarketAPI m, MarketAPI base, String commodityId) {
		return ThreatConvoys.netOfHaul(commodityId, donorHolds(m, commodityId),
				donorHolds(m, com.fs.starfarer.api.impl.campaign.ids.Commodities.FUEL),
				ThreatConvoys.haulRate(m, base, commodityId));
	}

	/**
	 * A donor's stock above the floor, less - for a forward base -
	 * siegeOutpostKeepMonths of its garrison's supply upkeep
	 * (ThreatFrontlines.payUpkeep), so the pool never recalls a garrison.
	 */
	protected static float donorHolds(MarketAPI m, String commodityId) {
		float have = ThreatReserves.available(m, commodityId);
		if (have <= 0f || !com.fs.starfarer.api.impl.campaign.ids.Commodities.SUPPLIES.equals(commodityId) || !ThreatFrontlines.isOutpost(m)) return have;
		return Math.max(0f, have - ThreatFrontlines.garrisonUpkeepAt(m)
				* Math.max(0f, ThreatIncConfig.siegeOutpostKeepMonths()));
	}

	/**
	 * Draws up to {@code amount} of a commodity for a siege: the base first,
	 * then the donors nearest it first, each above its floor and paying its
	 * haul to the base; logs what the donors gave. Returns what was drawn.
	 */
	protected static float siegeDraw(MarketAPI base, java.util.List<MarketAPI> donors, String commodityId,
			float amount, String label) {
		float drawn = ThreatReserves.drawAbove(base, commodityId, amount);
		java.util.List<String> from = new ArrayList<String>();
		for (MarketAPI m : donors) {
			if (drawn >= amount) break;
			float can = Math.min(amount - drawn, donorAvailable(m, base, commodityId));
			if (can <= 0f) continue;
			ThreatConvoys.payHaul(m, can, ThreatConvoys.haulRate(m, base, commodityId));
			float got = ThreatReserves.drawAbove(m, commodityId, can);
			drawn += got;
			if (got >= 1f) from.add(m.getName() + " " + (int) got);
		}
		if (!from.isEmpty()) {
			ThreatIncConfig.log("Expedition " + label + " pooled for " + base.getName() + ": "
					+ Misc.getAndJoined(from));
		}
		return drawn;
	}

	/** System id -> {@link #siegeBasesFor}, for the clock instant in basesMemoStamp; not saved. */
	private static final java.util.Map<String, java.util.List<MarketAPI>> BASES_MEMO =
			new java.util.HashMap<String, java.util.List<MarketAPI>>();
	private static long basesMemoStamp = Long.MIN_VALUE;

	/**
	 * Every military world of a mobilised NPC faction in reach of the hive
	 * system, nearest first. Memoised per clock instant: the hunting gate asks
	 * it per known hive per base, each time a walk of every market (rc1 review).
	 */
	public static java.util.List<MarketAPI> siegeBasesFor(StarSystemAPI system) {
		if (system == null) return new ArrayList<MarketAPI>();
		long now = Global.getSector().getClock().getTimestamp();
		if (now != basesMemoStamp) {
			BASES_MEMO.clear();
			DONORS_MEMO.clear();
			basesMemoStamp = now;
		}
		java.util.List<MarketAPI> memo = BASES_MEMO.get(system.getId());
		if (memo == null) {
			memo = findSiegeBases(system);
			BASES_MEMO.put(system.getId(), memo);
		}
		return new ArrayList<MarketAPI>(memo);
	}

	protected static java.util.List<MarketAPI> findSiegeBases(StarSystemAPI system) {
		java.util.List<MarketAPI> result = new ArrayList<MarketAPI>();
		final java.util.Map<MarketAPI, Float> dist = new java.util.HashMap<MarketAPI, Float>();
		for (MarketAPI market : Global.getSector().getEconomy().getMarketsCopy()) {
			if (market.getFaction() == null || market.getFaction().isPlayerFaction()) continue;
			if (Factions.THREAT.equals(market.getFactionId())) continue;
			if (!ThreatWarState.isAtWar(market.getFactionId())) continue;
			if (market.getStarSystem() == null || market.getPrimaryEntity() == null) continue;
			if (!isBase(market)) continue;
			float d = Misc.getDistanceLY(market.getStarSystem().getLocation(), system.getLocation());
			if (d > expeditionRangeLY(market)) continue;
			dist.put(market, d);
			result.add(market);
		}
		java.util.Collections.sort(result, new java.util.Comparator<MarketAPI>() {
			public int compare(MarketAPI a, MarketAPI b) {
				return Float.compare(dist.get(a), dist.get(b));
			}
		});
		return result;
	}

	/**
	 * Whether this base has a hive to siege: a known hive system it is the
	 * siege base for (siegeBaseFor) whose Defense Swarms its fullest flotilla
	 * outweighs. Such a base spends on the siege, not on hunting forces
	 * (ThreatSoftening) - the siege always comes first. The flotilla weighed
	 * is exactly the one tryPurgeBombardments sails (siegeSizes), so a base
	 * this says can siege is never then outweighed at the launch.
	 *
	 * <p>Only while the siege could actually sail (rc1 review): a system on its
	 * siege cooldown or with every world booked by a running siege, a landing the base
	 * cannot man, arm or provision, or sieges switched off bar nothing. Before,
	 * Nachiketa - nearest base for three hive systems - sat out every hunt and
	 * coalition call of both rc1 runs while it could launch nothing. What the
	 * base banks toward its siege stays safe from hunts either way
	 * (ThreatReserves.spendable).
	 */
	public static boolean hasSiegeableHive(MarketAPI base) {
		if (base == null || base.getFaction() == null) return false;
		if (!ThreatIncConfig.responsePurgeEnabled()) return false;
		FactionAPI faction = base.getFaction();
		java.util.Set<String> seen = new java.util.HashSet<String>();
		for (MarketAPI colony : ThreatIncData.getAllLiveColonyMarkets()) {
			StarSystemAPI system = colony.getStarSystem();
			if (system == null || !seen.add(system.getId())) continue;
			if (!ThreatScouts.sectorKnows(colony)) continue;
			if (siegeBaseFor(system) != base) continue;
			// a siege its stance forbids (CONSOLIDATE, a system not facing it) bars
			// no hunt: tryPurgeBombardments will not sail it (review, 2026-10-01)
			// HOME UNDER ATTACK (the user, 2026-10-20): no siege sails while an own world is under a Threat army
			if (ThreatGroundFronts.homeUnderAttack(faction.getId())
					&& !ThreatGroundFronts.homeFightIn(faction.getId(), system.getId())) continue; // but the home fight (2026-10-26)
			if (!ThreatFactionStance.siegeAllowed(faction, system)) continue;
			// worlds its own running siege has booked are left out by siegeTargets
			java.util.List<MarketAPI> targets = siegeTargets(base, faction, system);
			if (targets.isEmpty() || !anySiegeReady(ThreatIntel.observerOf(faction), targets)) continue;
			if (siegeAffordable(base, faction, system, targets)) return true;
		}
		return false;
	}

	/** Whether the flotilla this base would sail against these worlds takes their orbit and is paid for. */
	protected static boolean siegeAffordable(MarketAPI base, FactionAPI faction, StarSystemAPI system,
			java.util.List<MarketAPI> targets) {
		java.util.List<Integer> sizes = siegeSizesFor(base, faction, targets, 0f);
		if (siegeOrbitNeeded(faction, targets) > ThreatAidCapacity.expeditionPoints(sizes)) return false;
		return siegeCanPay(base, faction, system, targets, sizes);
	}

	/**
	 * The bases in reach of a siege of the system in the order they are
	 * weighed (2026-09-29): those that can take and pay for it
	 * (siegeAffordable) first, the cheapest first - what the siege would draw
	 * (expeditionWants) at vanilla's base prices, so the passage and the
	 * fleets each base sails decide it - then the rest nearest first, as
	 * siegeBasesFor has them. Nearest-first sailed Damar's Star's sieges 31.9
	 * ly from Chicomoztoc whenever the forward base 11.4 ly out was short.
	 */
	protected static java.util.List<MarketAPI> cheapestFirst(StarSystemAPI system, java.util.List<MarketAPI> bases) {
		final java.util.Map<MarketAPI, Float> cost = new java.util.HashMap<MarketAPI, Float>();
		for (MarketAPI b : bases) {
			FactionAPI f = b.getFaction();
			if (f == null || ThreatFleetOrders.reliefOwed(f)) continue;
			java.util.List<MarketAPI> targets = siegeTargets(b, f, system);
			if (targets.isEmpty() || !anySiegeReady(ThreatIntel.observerOf(f), targets)) continue;
			if (!siegeAffordable(b, f, system, targets)) continue;
			float[] wants = expeditionWants(b, system, targets, siegeSizesFor(b, f, targets, 0f),
					razeWorlds(b, f, system, targets));
			float credits = 0f;
			for (int i = 0; i < wants.length; i++) credits += wants[i] * basePrice(ThreatReserves.COMMODITIES[i]);
			cost.put(b, credits);
		}
		java.util.List<MarketAPI> out = new ArrayList<MarketAPI>(bases);
		// a stable sort: the bases that cannot pay keep their nearest-first order
		java.util.Collections.sort(out, new java.util.Comparator<MarketAPI>() {
			public int compare(MarketAPI a, MarketAPI b) {
				Float ca = cost.get(a), cb = cost.get(b);
				if (ca != null && cb != null) return Float.compare(ca, cb);
				if (ca != null) return -1;
				if (cb != null) return 1;
				return 0;
			}
		});
		return out;
	}

	/**
	 * Whether the base can man, arm and provision this flotilla by the launch's
	 * own gates (launchSiegeExpedition): marines and armaments with the pool, and
	 * the fuel and supplies for the fleets that must sail - the passage, the
	 * ordnance, and the whole of any razing (razeWorlds).
	 */
	protected static boolean siegeCanPay(MarketAPI base, FactionAPI faction, StarSystemAPI system,
			java.util.List<MarketAPI> targets, java.util.List<Integer> sizes) {
		return siegeCanPay(base, faction, system, targets, sizes, null);
	}

	/** Why the last siegeCanPay said no (for the plays' wait and failure lines, 2026-10-19): the gate and its figures; "" after a yes. */
	protected static String lastRefusal = "";
	/** The gate that refused ("marines", "hand_weapons", "fuel", "points"), what it had and what it needed - for ThreatPlays.strike's wait-while-rising (S1, 2026-10-19). */
	protected static String lastRefusalGate = "";
	protected static float lastRefusalHave = 0f, lastRefusalNeed = 0f;

	/** As above, razing the worlds in {@code razeGiven} rather than those the faction's navy would pick (null: razeWorlds) - a war council play's siege (ThreatPlays). */
	protected static boolean siegeCanPay(MarketAPI base, FactionAPI faction, StarSystemAPI system,
			java.util.List<MarketAPI> targets, java.util.List<Integer> sizes, java.util.Set<String> razeGiven) {
		lastRefusal = lastRefusalGate = "";
		lastRefusalHave = lastRefusalNeed = 0f;
		if (sizes.isEmpty() || !ThreatWarState.isAtWar(faction)) return true;
		java.util.Set<String> raze = razeGiven != null ? razeGiven : razeWorlds(base, faction, system, targets);
		float[] wants = expeditionWants(base, system, targets, sizes, raze);
		java.util.List<MarketAPI> donors = !faction.isPlayerFaction()
				? siegeDonors(base, faction, system) : new ArrayList<MarketAPI>();
		java.util.List<MarketAPI> pool = ThreatIncConfig.siegePoolMarines() ? donors : new ArrayList<MarketAPI>();
		for (int i = 0; i < 2; i++) {
			if (wants[i] <= 0f) continue;
			String c = ThreatReserves.COMMODITIES[i];
			float have = siegePooled(base, pool, c);
			// the Path's zealots join the marines here as they do at the launch
			// (zealotDonors), or the gate refuses a landing the launch could pay for
			if (i == 0 && !faction.isPlayerFaction()) have += donorsPooled(base, zealotDonors(faction, base, system), c);
			if (have < wants[i] * minMarinesFraction(faction)) {
				// AN ATTACK TAKES WHAT IT HAS (the user, 2026-10-26): the marines and arms pooled sail, however few
				if (!faction.isPlayerFaction() && ThreatIncConfig.npcAttackTakesWhatItHas()) continue;
				lastRefusal = c + " " + (int) have + " of " + (int) (wants[i] * minMarinesFraction(faction)) + " at " + base.getName();
				lastRefusalGate = c;
				lastRefusalHave = have;
				lastRefusalNeed = wants[i] * minMarinesFraction(faction);
				return false;
			}
		}
		if (faction.isPlayerFaction() || base.getStarSystem() == null) return true;
		java.util.List<MarketAPI> provisionPool = ThreatIncConfig.siegePoolProvisions() ? donors
				: new ArrayList<MarketAPI>();
		int points = 0;
		for (Integer size : sizes) points += size;
		// the passage and the ordnance grow with the fleets; the razing fuel is
		// set aside whole (the launch's own gate)
		float[] fuel = expeditionFuel(base, system, targets, sizes, raze);
		float haveFuel = siegePooled(base, provisionPool,
				com.fs.starfarer.api.impl.campaign.ids.Commodities.FUEL) - fuel[2];
		if (haveFuel < 0f) {
			lastRefusal = "razing fuel " + (int) fuel[2] + " over the " + (int) (haveFuel + fuel[2]) + " at " + base.getName();
			lastRefusalGate = "fuel";
			lastRefusalHave = haveFuel + fuel[2];
			lastRefusalNeed = fuel[2];
			return false;
		}
		// an attack that takes what it has is gated on the passage alone, as the launch gates it: its ordnance is
		// drawn as far as the depot holds it (npcAttackTakesWhatItHas, 2026-10-26)
		boolean takesWhatItHas = !faction.isPlayerFaction() && ThreatIncConfig.npcAttackTakesWhatItHas();
		float fuelPerPoint = points > 0 ? (fuel[0] + (takesWhatItHas ? 0f : fuel[1])) / points : 0f;
		float suppliesPerPoint = siegeSuppliesPerPoint(base, faction, system,
				siegeStayDays(landTargets(targets, raze), razeTargets(targets, raze),
						ThreatAidCapacity.expeditionPoints(sizes), faction.getId()));
		float payable = Float.MAX_VALUE;
		if (fuelPerPoint > 0f) {
			payable = Math.min(payable, haveFuel / fuelPerPoint);
		}
		if (suppliesPerPoint > 0f) {
			// net of the yard hold, as the launch reads it (YARDS FIRST; hw215's remaining refusals were all this)
			float haveSupplies = Math.max(0f, siegePooled(base, provisionPool,
					com.fs.starfarer.api.impl.campaign.ids.Commodities.SUPPLIES)
					- ThreatFactionStock.yardWant(faction.getId()));
			payable = Math.min(payable, haveSupplies / suppliesPerPoint);
		}
		int mustPay = 0;
		if (ThreatIncConfig.npcSiegeFullStrength()) {
			float strGoal = Math.min(siegeRaidStrNeeded(landTargets(targets, raze), ThreatIntel.observerOf(faction)),
					siegeRaidStrEstimate(sizes));
			mustPay = Math.max(pointsForStrength(sizes, strGoal),
					pointsForOrbit(sizes, siegeFleetGoal(faction, targets, raze)));
		}
		float minProvisions = Math.max(mustPay, points * ThreatIncConfig.expeditionMinProvisionsFraction());
		// WAR WANTS (the user, 2026-10-20): what the siege asked of fuel and supplies and the pools could not pay
		if (payable < minProvisions) {
			if (fuelPerPoint > 0f) {
				ThreatFactionStock.noteShort(faction.getId(), com.fs.starfarer.api.impl.campaign.ids.Commodities.FUEL,
						minProvisions * fuelPerPoint - haveFuel);
			}
			if (suppliesPerPoint > 0f) {
				float haveSupplies = Math.max(0f, siegePooled(base, provisionPool,
						com.fs.starfarer.api.impl.campaign.ids.Commodities.SUPPLIES)
						- ThreatFactionStock.yardWant(faction.getId()));
				ThreatFactionStock.noteShort(faction.getId(), com.fs.starfarer.api.impl.campaign.ids.Commodities.SUPPLIES,
						minProvisions * suppliesPerPoint - haveSupplies);
			}
		}
		// and the hulls, as the launch reads them (N1, the user 2026-10-19): this test said yes to sieges the
		// free pool could not man, the launch refused them and the council's invasion pass stopped at the
		// refusal - hw211b Tri-Tachyon 104 plays 'could not be paid after all', hw211a Church 143
		if (ThreatHulls.enabled()) {
			float hullPayable = ThreatHulls.freeFP(faction.getId()) / FP_PER_RESPONSE_DIFFICULTY;
			if (hullPayable < minProvisions) {
				ThreatFactionStock.noteHullShort(faction.getId(), (minProvisions - hullPayable) * FP_PER_RESPONSE_DIFFICULTY);
			}
			payable = Math.min(payable, hullPayable);
		}
		if (payable < minProvisions) {
			lastRefusalGate = "points";
			lastRefusalHave = payable;
			lastRefusalNeed = minProvisions;
			lastRefusal = "pays " + (int) payable + " of " + (int) minProvisions + " points at " + base.getName() + " (fuel "
					+ (int) haveFuel + " for " + (int) fuelPerPoint + " a point, supplies "
					+ (int) Math.max(0f, siegePooled(base, provisionPool, com.fs.starfarer.api.impl.campaign.ids.Commodities.SUPPLIES)
							- ThreatFactionStock.yardWant(faction.getId())) + " for " + (int) suppliesPerPoint + " a point"
					+ (ThreatHulls.enabled() ? ", hulls free " + (int) ThreatHulls.freeFP(faction.getId()) + " FP" : "") + ")";
		}
		return payable >= minProvisions;
	}

	/**
	 * Supplies a difficulty point of siege flotilla must find in the pool: its
	 * hulls' deposit (expeditionSuppliesPerPoint, back with the survivors) and,
	 * the factions' reach being their bill (2026-10-01), its ships' supplies for
	 * the whole trip (ThreatReach.tripSupplies over siegeTripDays) - which
	 * ThreatUpkeep then charges as it goes. A far siege costs more than a near
	 * one of the same fleets, and an empty depot reaches nothing.
	 */
	public static float siegeSuppliesPerPoint(MarketAPI base, FactionAPI faction, StarSystemAPI system,
			float stay) {
		float per = ThreatIncConfig.expeditionSuppliesPerPoint();
		if (!ThreatReach.factionsBilled() || faction == null || faction.isPlayerFaction()) return per;
		return per + ThreatReach.tripSupplies(faction.getId(), ThreatGroundFronts.ABSTRACT_FP_PER_POINT,
				siegeTripDays(base, system, stay));
	}

	/**
	 * Days a siege's flotilla of {@code fp} stays at its worlds: as long as its
	 * commander would bombard the slowest of those it lands on
	 * (ThreatGroundFronts.bombardPlan), and a day to land, or saturate those in
	 * {@code razed} in turn (razeRun, by {@code factionId}'s squadrons) - a
	 * hive's saturation runs to the commander's stop, weeks, not the days a
	 * razing's bar took; at least a slice's days. Billed at siegeOrbitDays, the most it may
	 * stay, the gate asked ~299 supplies a point in h40a (review, 2026-10-01),
	 * where the hive bills its strikes no stay at all (ThreatReach.strikeDays).
	 */
	public static float siegeStayDays(java.util.List<MarketAPI> land, java.util.List<MarketAPI> razed, float fp,
			String factionId) {
		return siegeStayDays(land, razed, fp, factionId, 0f);
	}

	/** As above at a saturation days-down goal ({@code downGoal}, ThreatGroundFronts.razePlan; 0: the commander's stop). */
	public static float siegeStayDays(java.util.List<MarketAPI> land, java.util.List<MarketAPI> razed, float fp,
			String factionId, float downGoal) {
		float stay = ThreatGroundFronts.SIEGE_MAX_SLICE_DAYS;
		if (fp <= 0f) return stay;
		if (land != null) {
			for (MarketAPI t : land) {
				if (t != null) stay = Math.max(stay, ThreatGroundFronts.bombardPlan(t, fp)[0] + 1f);
			}
		}
		if (razed != null && !razed.isEmpty()) {
			float orbit = 0f;
			for (float[] world : razeRun(razed, fp, -1f, factionId, downGoal)) orbit += world[0];
			stay = Math.max(stay, orbit);
		}
		return stay;
	}

	/** Days a siege from base is away: its muster and passage (razeArrivalDays), its {@code stay} (siegeStayDays) and the passage home. */
	public static float siegeTripDays(MarketAPI base, StarSystemAPI system, float stay) {
		float ly = base != null && base.getStarSystem() != null && system != null
				? Misc.getDistanceLY(base.getStarSystem().getLocation(), system.getLocation()) : 0f;
		return razeArrivalDays(base, system) + Math.max(0f, stay) + ThreatReach.days(ly);
	}

	/**
	 * Every Threat colony in the system - the expedition purges the SYSTEM,
	 * not one world, worked through sequentially until the system is clean or
	 * the expedition is dead.
	 */
	public static java.util.List<MarketAPI> collectSiegeTargets(StarSystemAPI system) {
		java.util.List<MarketAPI> targets = new ArrayList<MarketAPI>();
		for (MarketAPI other : ThreatIncData.getLiveColonyMarkets(system.getId())) {
			if (other.getPrimaryEntity() == null) continue;
			targets.add(other);
		}
		return targets;
	}

	/** Base id + system id -> {@link #siegeTargets}, for the clock instant in targetsMemoStamp; not saved. */
	private static final java.util.Map<String, java.util.List<MarketAPI>> TARGETS_MEMO =
			new java.util.HashMap<String, java.util.List<MarketAPI>>();
	private static long targetsMemoStamp = Long.MIN_VALUE;

	/**
	 * The worlds an NPC siege from this base takes, easiest first - the
	 * low-hanging fruit (user's rule 2026-09-27): the whole system when the
	 * base can take and pay for it; short of that, the most of its easiest
	 * worlds it can; short of that, the first world it can take alone; short of
	 * even one, the easiest alone, so its convoys stage toward the nearest win
	 * instead of waiting on marines for the biggest hive while the small ones
	 * grow. Worlds on their siege cooldown are left out (the launch needs one
	 * off it - anySiegeReady - so that last fallback only stages convoys), and
	 * so are worlds a running siege is taking, its own or another faction's
	 * (bookedWorlds): run 19 sent 14 of 37
	 * sieges at Epsilon Qades, and 7 stood down when someone else's landing got
	 * there first. So are worlds another faction's army holds
	 * (heldByOtherArmy): a front outlives its purge, and the landing gate
	 * refuses the ground - run 19's "1 of 2" siege raided Epsilon Qades I for
	 * all four passes. Empty when every world is someone else's. The player's
	 * Siege order takes the whole system, as ordered.
	 */
	public static java.util.List<MarketAPI> siegeTargets(MarketAPI base, FactionAPI faction,
			StarSystemAPI system) {
		java.util.List<MarketAPI> all = system != null
				? collectSiegeTargets(system) : new ArrayList<MarketAPI>();
		if (base == null || faction == null || faction.isPlayerFaction() || all.isEmpty()) return all;
		long now = Global.getSector().getClock().getTimestamp();
		if (now != targetsMemoStamp) {
			TARGETS_MEMO.clear();
			targetsMemoStamp = now;
		}
		String key = base.getId() + ":" + system.getId();
		java.util.List<MarketAPI> memo = TARGETS_MEMO.get(key);
		if (memo != null) return new ArrayList<MarketAPI>(memo);
		java.util.Set<MarketAPI> taken = bookedWorlds();
		java.util.List<MarketAPI> free = new ArrayList<MarketAPI>();
		for (MarketAPI t : easiestFirst(ThreatIntel.observerOf(faction), all)) {
			if (!taken.contains(t) && !heldByOtherArmy(faction, t) && !frontFinishesFirst(base, faction, system, t)) {
				free.add(t);
			}
		}
		if (free.isEmpty()) {
			TARGETS_MEMO.put(key, free);
			return new ArrayList<MarketAPI>();
		}
		java.util.List<MarketAPI> ready = new ArrayList<MarketAPI>();
		for (MarketAPI t : free) {
			if (!onPurgeCooldown(ThreatIntel.observerOf(faction), t)) ready.add(t);
		}
		if (ready.isEmpty()) ready = free;
		java.util.List<MarketAPI> pick = null;
		if (!ThreatWarState.isAtWar(faction)) {
			pick = ready;
		} else {
			for (int n = ready.size(); n >= 2; n--) {
				java.util.List<MarketAPI> set = new ArrayList<MarketAPI>(ready.subList(0, n));
				if (siegeAffordable(base, faction, system, set)) {
					pick = set;
					break;
				}
			}
			// no run of them: the first world it can take alone - the easiest
			// landing may sit under swarms it cannot match while a harder one
			// under light swarms is affordable now
			for (int i = 0; pick == null && i < ready.size(); i++) {
				java.util.List<MarketAPI> one = new ArrayList<MarketAPI>(ready.subList(i, i + 1));
				if (siegeAffordable(base, faction, system, one)) pick = one;
			}
		}
		// nothing affordable: the easiest alone, for its convoys to stage toward
		if (pick == null) pick = new ArrayList<MarketAPI>(ready.subList(0, 1));
		TARGETS_MEMO.put(key, pick);
		return new ArrayList<MarketAPI>(pick);
	}

	/** Whether another faction's front stands on the world - the landing gate's test (ThreatGroundFronts.landingBlocked): a siege of it could only raid. */
	protected static boolean heldByOtherArmy(FactionAPI faction, MarketAPI world) {
		ThreatGroundFronts.GroundFront front = ThreatGroundFronts.getFront(world.getId());
		return front != null && !ThreatGroundFronts.ownerOf(front).equals(faction.getId());
	}

	/**
	 * Whether the faction's own front takes the world's last stratum before a
	 * siege from base could even arrive (ThreatGroundFronts.daysToLastStratum
	 * against razeArrivalDays): no fleet is sent to reinforce or raze what the
	 * front is about to finish (run 6: a razing sailed for a hive its front
	 * took a day later).
	 */
	protected static boolean frontFinishesFirst(MarketAPI base, FactionAPI faction, StarSystemAPI system,
			MarketAPI world) {
		ThreatGroundFronts.GroundFront front = ThreatGroundFronts.getFront(world.getId());
		if (front == null || !faction.getId().equals(ThreatGroundFronts.ownerOf(front))) return false;
		float days = ThreatGroundFronts.daysToLastStratum(front, world);
		return days >= 0f && days <= razeArrivalDays(base, system);
	}

	/**
	 * The worlds a live siege is taking, whoever's: never booked twice. The
	 * faction's own sieges count too (2026-09-29): it may run several in one
	 * system now, one siege per faction per system having left the worlds a
	 * first siege could not afford unbesieged until it came home.
	 */
	protected static java.util.Set<MarketAPI> bookedWorlds() {
		return bookedWorlds(null);
	}

	/** The booked worlds, leaving out the sieges of the plays named (ThreatPlays: a play's own siege is not in its way). */
	protected static java.util.Set<MarketAPI> bookedWorlds(java.util.Collection<String> exceptPlays) {
		java.util.Set<MarketAPI> out = new java.util.HashSet<MarketAPI>();
		for (Object curr : getPurgeList()) {
			if (!(curr instanceof GenericRaidFGI)) continue;
			GenericRaidFGI purge = (GenericRaidFGI) curr;
			if (purge.isEnded() || purge.isEnding() || purge.getFaction() == null) continue;
			if (exceptPlays != null && purge instanceof ThreatPurgeFGI
					&& exceptPlays.contains(((ThreatPurgeFGI) purge).getPlayId())) continue;
			if (purge.getParams() == null || purge.getParams().raidParams == null) continue;
			// a daily siege frees the worlds it is done with (ThreatPurgeFGI.takes)
			for (MarketAPI t : purge.getParams().raidParams.allowedTargets) {
				if (ThreatPurgeFGI.takes(purge, t)) out.add(t);
			}
		}
		return out;
	}

	/**
	 * The hives sorted by the landing each needs alone, then the Defense Swarms
	 * the observer last saw over it: easiest first (null: by the landing only).
	 */
	public static java.util.List<MarketAPI> easiestFirst(String observer, java.util.List<MarketAPI> hives) {
		final java.util.Map<MarketAPI, float[]> ease = new java.util.HashMap<MarketAPI, float[]>();
		for (MarketAPI h : hives) {
			java.util.List<MarketAPI> one = java.util.Collections.singletonList(h);
			ease.put(h, new float[] {siegeRaidStrNeeded(one, observer), siegeOrbitFaced(observer, one)});
		}
		java.util.List<MarketAPI> result = new ArrayList<MarketAPI>(hives);
		java.util.Collections.sort(result, new java.util.Comparator<MarketAPI>() {
			public int compare(MarketAPI a, MarketAPI b) {
				float[] ea = ease.get(a), eb = ease.get(b);
				int c = Float.compare(ea[0], eb[0]);
				return c != 0 ? c : Float.compare(ea[1], eb[1]);
			}
		});
		return result;
	}

	/** Whether the observer last saw Defense Swarms over any of the worlds (ThreatIntel). */
	public static boolean anyTargetGarrisoned(String observer, java.util.List<MarketAPI> targets) {
		for (MarketAPI target : targets) {
			if (ThreatIntel.worldFleets(observer, target) > 0) return true;
		}
		return false;
	}

	/**
	 * Headroom on the ground strength a siege brings: vanilla raises defender
	 * preparedness after every raid, so the second and third passes face more
	 * than the first did.
	 */
	public static final float SIEGE_RAID_HEADROOM = 1.25f;

	/** Target ids -> {{@link #siegeRaidStrNeeded}, {@link #siegeWearFP}}, for the clock instant in needMemoStamp; not saved. */
	private static final java.util.Map<String, float[]> NEED_MEMO = new java.util.HashMap<String, float[]>();
	private static long needMemoStamp = Long.MIN_VALUE;

	/**
	 * The ground strength a siege must put on the surface to disrupt anything.
	 * Vanilla's raid effectiveness is raidStr / (raidStr + defenderStr) and an
	 * industry raid needs MarketCMD.DISRUPTION_THRESHOLD (0.25) of it, so the
	 * landing force must be at least a third of the strongest target's
	 * defender strength as it will stand AFTER the siege's bombardment - plus
	 * headroom for the preparedness bump. Hive defenses run to thousands
	 * (the strata, ThreatStrata.standing, multiplied by the Nexus and the batteries),
	 * which is exactly why a flotilla sized by difficulty alone spent its
	 * raids being repulsed.
	 *
	 * <p>THE PLANNED BOMBARDMENT (docs/suppression-balance.md v2, 2026-09-28).
	 * Orbit never wears a fortification out now - each day finds fewer targets -
	 * so "after the bombardment" is what bombarding until orbit has done what it
	 * can leaves (ThreatGroundFronts.bombardPlan), and that turns on the fleet
	 * points overhead. They are planned as the flotilla that carries this
	 * landing (siegeRaidStrPerPoint marines and FP_PER_RESPONSE_DIFFICULTY fleet
	 * points a difficulty point), solved together with the landing, since a
	 * bigger flotilla wears the defence further and needs a smaller one. That is
	 * the least any siege of these worlds sails with - siegeFleetSizes grows the
	 * flotilla to carry its landing, then to the orbit and past its baseline -
	 * so a landing is never sized on wear its fleets cannot deliver, and the
	 * figure turns on the worlds alone: the launch, the sizing, the convoys and
	 * the board read the same one. The ordnance is drawn for the flotilla that
	 * actually sails (expeditionFuel), which wears at least this far.
	 *
	 * <p>Read at the crossing's LANDING side (2026-09-29): no day is flown until
	 * it takes bombardFPWorth defence off per fleet point the guns take, so the
	 * need is a step in the fleet points - unworn below the first day's line,
	 * about a third of that above it. The low side sat just under the step and
	 * asked the unworn landing, 3x (12,882 for every size-9 hive). The fleets
	 * that wear it this far are {@link #siegeWearFP}, a goal every sizing
	 * grows the flotilla to (siegeFleetSizes, siegeFleetGoal). The launch's
	 * own bombardment carries the troops (bombardPlan with troops aboard),
	 * which only flies longer while they could not hold, so it wears at
	 * least as far as this plan.
	 */
	public static float siegeRaidStrNeeded(java.util.List<MarketAPI> targets) {
		return needAndWear(targets, 0f, null)[0];
	}

	/**
	 * As above, sized by the faction whose siege it is ({@code observer}, ThreatIntel.observerOf; null:
	 * nobody's, carried for the orbit's worst): the headroom for the hulls the orbit costs is charged in
	 * full only while that faction's report shows a Defense Swarm over a world landed on
	 * ({@link #marineHeadroom}). The user, 2026-10-24, over a size-2 hive with no swarm and no guns: "i
	 * cant even aford to siege it" - the landing wanted 2,666 marines, 1,333 of them for hulls no orbit
	 * would cost.
	 */
	public static float siegeRaidStrNeeded(java.util.List<MarketAPI> targets, String observer) {
		return needAndWear(targets, 0f, observer)[0];
	}

	/**
	 * The marines a landing on these worlds needs for its line to move at {@code rate}
	 * toward it once ashore (ThreatGroundFronts.lineRateOf, THE LINE: frontPushBackRate
	 * pushes the hive back, frontOverrunRate overruns it; 0: {@link #siegeRaidStrNeeded},
	 * the landing that holds) - the board's Siege tiers (the user, 2026-10-24: "sieges min
	 * is min for landing and holding, med is amt for pushing, and max is amt for
	 * overrunning"). Never less than the holding need; carried for the drop's toll and
	 * the orbit's losses as the holding need is.
	 */
	public static float siegeRaidStrNeeded(java.util.List<MarketAPI> targets, float rate) {
		return needAndWear(targets, rate, null)[0];
	}

	/** As above, sized by the faction whose siege it is ({@link #siegeRaidStrNeeded(java.util.List, String)}). */
	public static float siegeRaidStrNeeded(java.util.List<MarketAPI> targets, float rate, String observer) {
		return needAndWear(targets, rate, observer)[0];
	}

	/** The marines the board's Siege order lands at its Force tier: Min holds the landing ({@link #siegeRaidStrNeeded}), Med pushes the line back (frontPushBackRate), Max overruns it (frontOverrunRate); sized on the player's own reports. */
	public static float siegeTierMarines(java.util.List<MarketAPI> targets, int tier) {
		if (tier == 1) return siegeRaidStrNeeded(targets, Math.max(0f, ThreatIncConfig.frontPushBackRate()), Factions.PLAYER);
		if (tier >= 2) return siegeRaidStrNeeded(targets, Math.max(0f, ThreatIncConfig.frontOverrunRate()), Factions.PLAYER);
		return siegeRaidStrNeeded(targets, Factions.PLAYER);
	}

	/** The Siege tier's outcome in words, for its prompt and refusal: "hold the landing", "push the line back", "overrun the hive". */
	public static String siegeTierOutcome(int tier) {
		if (tier == 1) return "push the line back";
		if (tier >= 2) return "overrun the hive";
		return "hold the landing";
	}

	/**
	 * The fleet points that bombard the worlds far enough for the landing
	 * {@link #siegeRaidStrNeeded} sizes, and carry it: the least any siege of
	 * them sails with (siegeFleetGoal). 0 with nothing to land on.
	 */
	public static float siegeWearFP(java.util.List<MarketAPI> targets) {
		return needAndWear(targets, 0f, null)[1];
	}

	/** {landing need at the line rate wanted (0: holding), fleet points that wear the worlds to it}, as the observer's reports size it (null: the orbit's worst), memoised per clock instant. */
	protected static float[] needAndWear(java.util.List<MarketAPI> targets, float rate, String observer) {
		if (targets == null || targets.isEmpty()) return new float[] {0f, 0f};
		long now = Global.getSector().getClock().getTimestamp();
		if (now != needMemoStamp) {
			NEED_MEMO.clear();
			needMemoStamp = now;
		}
		StringBuilder key = new StringBuilder().append(observer != null ? observer : "").append('@')
				.append((int) (rate * 1000f)).append('#');
		for (MarketAPI target : targets) key.append(target != null ? target.getId() : "-").append('|');
		float[] memo = NEED_MEMO.get(key.toString());
		if (memo != null) return memo.clone();
		// the flotilla's fleet points per marine it lands
		float carry = FP_PER_RESPONSE_DIFFICULTY / Math.max(1f, ThreatIncConfig.siegeRaidStrPerPoint());
		// the fleets that carry the landing their wear leaves: need falls as the
		// fleets grow, so one crossing. Below it (lo) the fleets are too few to
		// carry what their own wear needs landed; at hi they carry it
		float lo = 0f;
		float hi = carry * raidStrNeededAt(targets, 0f, rate, observer);
		for (int i = 0; i < 16 && hi - lo > 1f; i++) {
			float mid = (lo + hi) / 2f;
			if (mid >= carry * raidStrNeededAt(targets, mid, rate, observer)) {
				hi = mid;
			} else {
				lo = mid;
			}
		}
		// sized at the landing side: hi fleet points wear the worlds to this
		// need and carry it (hi >= carry x need). The low side is the unworn
		// need wherever the first day's line falls inside the search
		float need = raidStrNeededAt(targets, hi, rate, observer);
		// AN ATTACK TAKES WHAT IT HAS (the user, 2026-10-26): with strata razed for good (ThreatStrata, 2026-10-25) a
		// flotilla's plan wears a hive to nothing, and the landing sized at that wear fell to 0 marines - every siege
		// of the 2026-10-26 run sailed with none (the Hegemony for Sindria, 16,872 held). An NPC landing is sized on
		// the strata as they stand at arrival, no credit for the orbit's work: the marines sail and land once the
		// bombardment has done its part. The player's tiers keep the worn figure.
		if (ThreatIncConfig.npcAttackTakesWhatItHas() && !Factions.PLAYER.equals(observer)) {
			need = Math.max(need, raidStrNeededAt(targets, 0f, rate, observer));
		}
		float[] out = {need, hi};
		NEED_MEMO.put(key.toString(), out.clone());
		return out;
	}

	/** {@link #siegeRaidStrNeeded} after {@code fp} fleet points have bombarded each world as far as orbit goes (0: not at all). */
	protected static float raidStrNeededAt(java.util.List<MarketAPI> targets, float fp) {
		return raidStrNeededAt(targets, fp, 0f, null);
	}

	/** As above for a landing whose line then moves at {@code rate} toward it ({@link #siegeRaidStrNeeded(java.util.List, float)}; 0: holds), as the observer sizes it (null: carried for the orbit's worst). */
	protected static float raidStrNeededAt(java.util.List<MarketAPI> targets, float fp, float rate, String observer) {
		float def = 0f, gun = 0f;
		MarketAPI hardest = null;
		for (MarketAPI target : targets) {
			if (target == null) continue;
			// a young colony reads vanilla's shallow base until its Swarm Nexus goes
			// up, weeks before the siege arrives: sized on that, landings of 300
			// met counter-attacks of 1,180 (Rhesh, Run 7). Size on the Nexus anchor
			// too, worn as far as the plan wears what stands - a bombardment no
			// longer strips the Nexus bonus whole
			float d = Math.max(com.fs.starfarer.api.impl.campaign.rulecmd.salvage.MarketCMD.getDefenderStr(target),
					nexusAnchoredDefense(target));
			float wear = ThreatGroundFronts.bombardPlan(target, fp)[1];
			if (d * wear > def) {
				def = d * wear;
				hardest = target;
				// its guns worn with the rest: what the drop will face there (dropLoss, 2026-10-18)
				gun = ThreatGroundFronts.gunDefence(target, d) * wear;
			}
		}
		float threshold = com.fs.starfarer.api.impl.campaign.rulecmd.salvage.MarketCMD.DISRUPTION_THRESHOLD;
		float raid = def * threshold / Math.max(0.01f, 1f - threshold) * SIEGE_RAID_HEADROOM;
		// the marines are cargo: the hulls the orbit costs take theirs down with them (hw4s, Epsilon Laphirial II:
		// 1150 -> 498 FP over 87 days, 758 drawn, 329 landed against 780), so carry for the losses on the way in
		float need = Math.max(raid, beachheadNeeded(def));
		// the line's price (THE LINE): the marines ashore, exposed as they land (frontLandingMult), whose
		// line against the worn defence and its counter-attacks moves at the rate wanted
		if (rate > 0f && def > 0f) need = Math.max(need, lineMarinesFor(def, ThreatGroundFronts.hiveCounterAttackPace(hardest), rate));
		// and the guns take theirs on the way down (2026-10-18): carry the drop's toll too
		need = ThreatGroundFronts.landingFor(hardest, need, gun);
		return need * marineHeadroom(targets, fp, observer);
	}

	/**
	 * What the landing is carried by for the marines that go down with the hulls the orbit costs:
	 * siegeMarineHeadroom in full while the observer's report shows a Defense Swarm over a world
	 * landed on, or nobody sizes it (null); else only the guns' planned toll on {@code fp} fleet
	 * points of bombardment (bombardPlan's fleet points left), which is 1 over a world without
	 * batteries. The user, 2026-10-24 (Beta Prisma I: no swarm, no guns, 2,666 marines wanted for a
	 * landing of 1,333): the headroom was for a fight nobody would have.
	 */
	protected static float marineHeadroom(java.util.List<MarketAPI> targets, float fp, String observer) {
		float full = Math.max(1f, ThreatIncConfig.siegeMarineHeadroom());
		if (observer == null || targets == null) return full;
		float left = 1f;
		for (MarketAPI target : targets) {
			if (target == null) continue;
			if (ThreatIntel.worldFP(observer, target) > 0f) return full;
			if (fp > 0f) left = Math.min(left, ThreatGroundFronts.bombardPlan(target, fp)[2] / fp);
		}
		return Math.max(1f, Math.min(full, 1f / Math.max(0.01f, left)));
	}

	/**
	 * Marines ashore at landing effectiveness (frontLandingMult, no cover yet) whose line against a
	 * hive defence of {@code def} pushing at {@code pace} moves toward them at {@code rate}
	 * (ThreatGroundFronts.lineRateOf with both sides pushing), found by halving. 0 when no number reaches it.
	 */
	protected static float lineMarinesFor(float def, float pace, float rate) {
		float mult = Math.max(0.01f, ThreatIncConfig.frontLandingMult());
		float pressure = def * Math.max(0f, pace);
		float hi = Math.max(1f, def);
		int i = 0;
		while (i++ < 40 && ThreatGroundFronts.lineRateOf(hi * mult, 1f, def, 1f, pressure, true, true) < rate) hi *= 2f;
		if (ThreatGroundFronts.lineRateOf(hi * mult, 1f, def, 1f, pressure, true, true) < rate) return 0f;
		float lo = 0f;
		for (int j = 0; j < 40 && hi - lo > Math.max(1f, hi * 0.005f); j++) {
			float mid = (lo + hi) / 2f;
			if (ThreatGroundFronts.lineRateOf(mid * mult, 1f, def, 1f, pressure, true, true) >= rate) {
				hi = mid;
			} else {
				lo = mid;
			}
		}
		return hi;
	}

	/**
	 * A hive's defender strength as the siege sized here will meet it: the strata standing less what a
	 * front holds (ThreatStrata.standing, FabricationCore - no structure multiplies it since phase D),
	 * grown on by the Core's state over siegeGrowthDays, the muster and passage (ThreatStrata.atArrival).
	 * Sized on today's figure, every landing against a growing hive arrived under its beachhead
	 * (2026-10-26, Sindria: a Hegemony siege idled its stay over a conquered hive and went home).
	 */
	public static float nexusAnchoredDefense(MarketAPI target) {
		return ThreatStrata.atArrival(target);
	}

	/**
	 * The landing that survives the first counter-attack: the hive throws its
	 * whole defender strength at a fresh beachhead (landing effectiveness
	 * frontLandingMult, no cover yet) and overruns it past 2:1 odds
	 * (ThreatGroundFronts.hiveCounterAttack). Sized for the raids alone - a
	 * quarter of the defences - 18 of 19 Persean landings were overrun in
	 * Run 6. siegeBeachheadMargin over the 2:1 line; 0 sizes for the raids only.
	 */
	public static float beachheadNeeded(float defenderStr) {
		float margin = ThreatIncConfig.siegeBeachheadMargin();
		if (margin <= 0f || defenderStr <= 0f) return 0f;
		// the repel line since 2026-10-18 (beachheadRepels): the landing holds the counter-attack, not merely outlives it
		return threatinc.rules.BattleRules.beachheadNeeded(defenderStr, margin, ThreatIncConfig.groundStrengthExponent(),
				ThreatIncConfig.frontLandingMult(), ThreatIncConfig.beachheadRepels());
	}

	/**
	 * What a flotilla of these difficulty points lands: NPC raid strength is a
	 * quarter of the fleets' crew capacity, and crew capacity tracks fleet
	 * size, so difficulty points times siegeRaidStrPerPoint (measured, not
	 * derived - see the setting).
	 */
	/**
	 * The share of the marines wanted a siege may launch with. An NPC siege
	 * sails at full strength (npcSiegeFullStrength, 2026-09-24): with half,
	 * the flotilla was trimmed to two fleets the target's garrison tore
	 * apart before a single landing (Hegemony at Thrial, twice). The
	 * player's own sieges keep expeditionMinMarinesFraction.
	 */
	public static float minMarinesFraction(FactionAPI faction) {
		if (faction != null && !faction.isPlayerFaction() && ThreatIncConfig.npcSiegeFullStrength()) {
			return 1f;
		}
		return ThreatIncConfig.expeditionMinMarinesFraction();
	}

	/** Difficulty points, taken in order, before the flotilla's estimate reaches the need (all of them if it never does). */
	public static int pointsForStrength(java.util.List<Integer> fleetSizes, float need) {
		int points = 0;
		for (Integer size : fleetSizes) {
			if (points * ThreatIncConfig.siegeRaidStrPerPoint() >= need) break;
			points += size;
		}
		return points;
	}

	/** Difficulty points, taken in order, before the flotilla's fleet points reach the orbit need (all of them if they never do; 0 when the orbit is not weighed). */
	public static int pointsForOrbit(java.util.List<Integer> fleetSizes, float orbitNeed) {
		int points = 0;
		for (Integer size : fleetSizes) {
			if (points * FP_PER_RESPONSE_DIFFICULTY >= orbitNeed) break;
			points += size;
		}
		return points;
	}

	public static float siegeRaidStrEstimate(java.util.List<Integer> fleetSizes) {
		int points = 0;
		for (Integer size : fleetSizes) points += size;
		return points * ThreatIncConfig.siegeRaidStrPerPoint();
	}

	/**
	 * Fleet points of the Defense Swarms the observer last saw over the targets:
	 * its reports (ThreatIntel, the fog of war, 2026-10-01), never the live
	 * garrisons; 0 for a world it has never seen. With the fog off, the swarms
	 * there now.
	 */
	public static float siegeOrbitFP(String observer, java.util.List<MarketAPI> targets) {
		float fp = 0f;
		for (MarketAPI target : targets) {
			if (target == null) continue;
			fp += ThreatIntel.worldFP(observer, target);
		}
		return fp;
	}

	/**
	 * The Defense Swarms a siege's flotilla fights at once: the strongest
	 * single world's (npcSiegeOrbitPerWorld), since a siege is SEQUENTIAL -
	 * the whole flotilla takes the system's worlds one at a time - and a
	 * garrison fights over its own world only. Off: every world's summed.
	 */
	public static float siegeOrbitFaced(String observer, java.util.List<MarketAPI> targets) {
		if (!ThreatIncConfig.npcSiegeOrbitPerWorld()) return siegeOrbitFP(observer, targets);
		float most = 0f;
		for (MarketAPI target : targets) {
			most = Math.max(most, siegeOrbitFP(observer, java.util.Collections.singletonList(target)));
		}
		return most;
	}

	/**
	 * The fleet points an NPC flotilla must bring to take the targets' orbit
	 * (2026-09-24): the Defense Swarms it faces (siegeOrbitFaced) times
	 * npcSiegeOrbitMargin. A siege sized only by its landing sailed into
	 * Thrial's six garrisons at full marines and came home at 39% without a
	 * landing. Weighing every world's swarms at once instead left the gate shut
	 * for good: 679 postponements and one siege in a 21-month run. 0 for the
	 * player's own sieges and with the gate off.
	 */
	public static float siegeOrbitNeeded(FactionAPI faction, java.util.List<MarketAPI> targets) {
		if (faction == null || faction.isPlayerFaction() || !ThreatIncConfig.npcSiegeOrbitGate()) return 0f;
		return siegeOrbitWeighed(faction, targets) * Math.max(0f, ThreatIncConfig.npcSiegeOrbitMargin());
	}

	/**
	 * The Defense Swarms an NPC siege weighs itself against: what its faction
	 * last saw over the strongest world it takes (siegeOrbitFaced, from its
	 * reports - ThreatIntel), and with npcSiegeOrbitSystem every swarm it saw
	 * over the system's worlds. A siege called off writes what its eyes met
	 * into the faction's report (noteSwarmsMet), so the next plan knows; the
	 * old 90-day memory of it (swarmsMet) went with the fog (2026-10-01).
	 */
	public static float siegeOrbitWeighed(FactionAPI faction, java.util.List<MarketAPI> targets) {
		String observer = ThreatIntel.observerOf(faction);
		float faced = siegeOrbitFaced(observer, targets);
		if (!ThreatIncConfig.npcSiegeOrbitSystem()) return faced;
		java.util.Set<com.fs.starfarer.api.campaign.StarSystemAPI> systems =
				new java.util.LinkedHashSet<com.fs.starfarer.api.campaign.StarSystemAPI>();
		for (MarketAPI t : targets) {
			if (t != null && t.getStarSystem() != null) systems.add(t.getStarSystem());
		}
		for (com.fs.starfarer.api.campaign.StarSystemAPI system : systems) {
			faced = Math.max(faced, systemSwarms(observer, system));
		}
		return faced;
	}

	/** Fleet points of every Defense Swarm the observer last saw over the Threat's worlds in the system (each fleet once). */
	public static float systemSwarms(String observer, com.fs.starfarer.api.campaign.StarSystemAPI system) {
		ThreatIntel.Report r = system != null ? ThreatIntel.report(observer, system.getId()) : null;
		return r != null ? r.nearFP : 0f;
	}

	/**
	 * A siege called off (ThreatPurgeFGI.callOff) saw the swarms that turned it
	 * back: its eyes write the faction's report of the system, which every
	 * plan and sizing reads (ThreatIntel). Replaced the 90-day memory of the
	 * figure (siegeMetMemoryDays) on 2026-10-01: a report ages instead.
	 */
	public static void noteSwarmsMet(String factionId, com.fs.starfarer.api.campaign.StarSystemAPI system, float fp) {
		if (factionId == null || system == null) return;
		ThreatIntel.see(factionId, system, ThreatIntel.EYES);
	}

	/**
	 * The flotilla for a siege expedition, sized to the target. The baseline is
	 * the old shape - two core fleets, an escort when any target still fields
	 * Defense Swarms, a second for a heavy assault on a defended entrenched
	 * hive, a fourth for a multi-world campaign - and then fleets are added
	 * until the estimated ground strength clears siegeRaidStrNeeded.
	 * Difficulty still sets the quality of each fleet; the defenses set how
	 * many there are. Shared by the NPC trigger and the player commission
	 * preview so the quoted bill always matches the fleets that actually sail.
	 * No fleet ceiling (2026-09-29: siegeMaxFleets blocked 814 of 1,284 siege
	 * attempts): whether the flotilla the need calls for can be paid is the
	 * launch's provisions gate, and a player's is fitted to its free points.
	 * A goal no flotilla meets (siegeFleetGoal's Float.MAX_VALUE) is not grown
	 * toward: the flotilla comes back short of it and the caller reads that.
	 *
	 * <p>The flotilla grows until it can LAND at least {@code marineGoal} - the player's
	 * Extra/All siege tiers ask for a bigger landing than the defenses alone
	 * demand, and the fleets must be big enough to carry it or the surplus never
	 * boards (ThreatPurgeFGI clips marines to crew space). 0 means "the need".
	 */
	public static java.util.List<Integer> siegeFleetSizes(int difficulty, boolean anyGarrisoned,
			boolean heavyAssault, java.util.List<MarketAPI> targets, float marineGoal) {
		return siegeFleetSizes(difficulty, anyGarrisoned, heavyAssault, targets, marineGoal, 0f);
	}

	/** As above, and the flotilla also grows until its fleet points reach {@code orbitGoal} (siegeOrbitNeeded; 0 = not weighed). */
	public static java.util.List<Integer> siegeFleetSizes(int difficulty, boolean anyGarrisoned,
			boolean heavyAssault, java.util.List<MarketAPI> targets, float marineGoal, float orbitGoal) {
		return siegeFleetSizes(difficulty, anyGarrisoned, heavyAssault, targets, targets, marineGoal, orbitGoal);
	}

	/**
	 * As above, the landing sized for {@code landTargets} alone: the worlds the
	 * siege lands on. A world it razes (razeWorlds) needs the orbit's fleets
	 * and no landing, so a siege that razes every world sails for the orbit only.
	 */
	public static java.util.List<Integer> siegeFleetSizes(int difficulty, boolean anyGarrisoned,
			boolean heavyAssault, java.util.List<MarketAPI> targets, java.util.List<MarketAPI> landTargets,
			float marineGoal, float orbitGoal) {
		java.util.List<Integer> sizes = new ArrayList<Integer>();
		sizes.add(Math.min(10, difficulty));
		sizes.add(Math.max(5, difficulty - 2));
		if (anyGarrisoned) sizes.add(Math.min(10, difficulty));
		if (heavyAssault) sizes.add(Math.min(10, difficulty));
		if (targets.size() >= 3) sizes.add(Math.max(5, difficulty - 2));
		float needed = Math.max(siegeRaidStrNeeded(landTargets), marineGoal);
		// the landing is sized on the wear of siegeWearFP fleet points: at least
		// that many sail, whoever's siege it is (siegeFleetGoal carries it too)
		if (attainable(orbitGoal)) orbitGoal = Math.max(orbitGoal, siegeWearFP(landTargets));
		// a goal no flotilla meets is "cannot be done", never a loop toward it
		if (!attainable(needed)) needed = 0f;
		if (!attainable(orbitGoal)) orbitGoal = 0f;
		int extra = Math.min(VANILLA_MAX_DIFFICULTY, Math.max(6, difficulty));
		// the fleets both goals call for, counted rather than looped: each extra
		// fleet adds extra points of ground strength and fleet points alike
		double forStr = 0d;
		float strPerFleet = extra * ThreatIncConfig.siegeRaidStrPerPoint();
		float str = siegeRaidStrEstimate(sizes);
		if (needed > str && strPerFleet > 0f) forStr = Math.ceil((needed - str) / strPerFleet);
		double forOrbit = 0d;
		float fp = ThreatAidCapacity.expeditionPoints(sizes);
		if (orbitGoal > fp) forOrbit = Math.ceil((orbitGoal - fp) / (extra * FP_PER_RESPONSE_DIFFICULTY));
		// a goal past the sanity stop is "cannot be done", as a non-finite one
		// is: not grown toward, so the flotilla comes back short of it and the
		// caller reads that (2026-09-29 review: clamped, it was a 100,000-fleet
		// list). No goal the sector could pay for gets near it (sectorPayableFP
		// bounds razeFleetPoints)
		if (forStr > SIEGE_FLEETS_SANITY) {
			ThreatIncConfig.log("Siege sizing: " + (long) forStr + " fleets wanted for " + (int) needed
					+ " ground strength, past the sanity stop - cannot be done");
			forStr = 0d;
		}
		if (forOrbit > SIEGE_FLEETS_SANITY) {
			ThreatIncConfig.log("Siege sizing: " + (long) forOrbit + " fleets wanted for " + (int) orbitGoal
					+ " FP, past the sanity stop - cannot be done");
			forOrbit = 0d;
		}
		int more = (int) Math.max(forStr, forOrbit);
		for (int i = 0; i < more; i++) sizes.add(extra);
		return sizes;
	}

	/**
	 * Fleets past which a siege's sizing reads a goal as unattainable and logs:
	 * a guard against a runaway goal, never a strategic bound - the largest
	 * flotilla the whole sector's supplies could provision is a few thousand
	 * fleets.
	 */
	protected static final int SIEGE_FLEETS_SANITY = 100000;

	/** vanilla's createStandardFleet / GenericRaidFGI difficulty scale tops out at 10 a fleet: an engine scale, more force comes as more fleets. */
	public static final int VANILLA_MAX_DIFFICULTY = 10;

	/** Whether a sizing goal is a real figure: not NaN, not infinite, not siegeFleetGoal's Float.MAX_VALUE "no flotilla does it". */
	public static boolean attainable(float goal) {
		return !Float.isNaN(goal) && !Float.isInfinite(goal) && goal < Float.MAX_VALUE;
	}

	/** Sector-wide supplies stock -> fleet points, for the clock instant in payableMemoStamp; not saved. */
	private static float payableMemo;
	private static long payableMemoStamp = Long.MIN_VALUE;

	/**
	 * The largest flotilla anyone could field: the fleet points the sector's
	 * whole reserve stock of supplies provisions at expeditionSuppliesPerPoint
	 * (what an NPC siege pays with), or every player colony's fleet capacity
	 * together (what bounds the player's), whichever is more - the resource
	 * bound razeFleetPoints searches up to. Float.MAX_VALUE when supplies cost
	 * nothing (no NPC bound). With the player's capacity ledger off the player
	 * part is 0 (2026-09-29 review: it made the whole bound Float.MAX_VALUE,
	 * dropping the NPC supplies bound with it). Memoised per clock instant.
	 */
	public static float sectorPayableFP() {
		float perPoint = ThreatIncConfig.expeditionSuppliesPerPoint();
		if (perPoint <= 0f) return Float.MAX_VALUE;
		long now = Global.getSector().getClock().getTimestamp();
		if (now != payableMemoStamp) {
			boolean aid = ThreatAidCapacity.enabled();
			float supplies = 0f;
			float capacity = 0f;
			for (MarketAPI m : Global.getSector().getEconomy().getMarketsCopy()) {
				supplies += ThreatReserves.stock(m.getId(), com.fs.starfarer.api.impl.campaign.ids.Commodities.SUPPLIES);
				if (aid && m.isPlayerOwned()) capacity += ThreatAidCapacity.capacityFP(m);
			}
			payableMemo = Math.max(supplies / perPoint * FP_PER_RESPONSE_DIFFICULTY, capacity);
			payableMemoStamp = now;
		}
		return payableMemo;
	}

	/**
	 * Builds and launches one siege expedition - the single construction path
	 * for both NPC purges and player-commissioned operations. The player
	 * variant differs only in flags that would otherwise misfire for the
	 * player faction: the fleets must NOT be triggered hostile to the player
	 * (GenericRaidParams.makeFleetsHostile defaults to true), the intel must
	 * not play the colony-threat alarm (playerTargeted=false), and the
	 * faction-name strings come from overrides in ThreatPurgeFGI.
	 */
	public static ThreatPurgeFGI launchSiegeExpedition(MarketAPI base, FactionAPI faction,
			StarSystemAPI system, java.util.List<MarketAPI> targets,
			java.util.List<Integer> fleetSizes, boolean playerCommissioned, Random random) {
		return launchSiegeExpedition(base, faction, system, targets, fleetSizes,
				playerCommissioned, random, 0f);
	}

	/**
	 * As {@link #launchSiegeExpedition(MarketAPI, FactionAPI, StarSystemAPI, java.util.List, java.util.List, boolean, Random)},
	 * but the landing draws up to {@code marineGoal} marines from the base's
	 * reserve rather than only the computed need - the player's Extra/All siege
	 * tiers. 0 keeps the need. The fleetSizes passed in must already be big
	 * enough to lift the goal (see {@link #siegeFleetSizes}); the postpone gate
	 * still measures against the need, so a bigger ask never blocks a viable
	 * landing.
	 */
	public static ThreatPurgeFGI launchSiegeExpedition(MarketAPI base, FactionAPI faction,
			StarSystemAPI system, java.util.List<MarketAPI> targets,
			java.util.List<Integer> fleetSizes, boolean playerCommissioned, Random random,
			float marineGoal) {
		return launchSiegeExpedition(base, faction, system, targets, fleetSizes, playerCommissioned, random,
				marineGoal, null);
	}

	/**
	 * As above, razing the worlds in {@code razeGiven} rather than those the
	 * faction's navy would pick (razeWorlds): the player's Bombard order razes
	 * every world it is sent against. Null: razeWorlds decides.
	 */
	public static ThreatPurgeFGI launchSiegeExpedition(MarketAPI base, FactionAPI faction,
			StarSystemAPI system, java.util.List<MarketAPI> targets,
			java.util.List<Integer> fleetSizes, boolean playerCommissioned, Random random,
			float marineGoal, java.util.Set<String> razeGiven) {
		return launchSiegeExpedition(base, faction, system, targets, fleetSizes, playerCommissioned, random,
				marineGoal, razeGiven, null);
	}

	/**
	 * As above, for a play of the war council ({@code playId} non-null,
	 * ThreatPlays; docs/war-council.md section 16): the council decided when
	 * and where, so the orbit gate (postpone and bounty) does not apply - its
	 * hunts go in beside the siege and the siege judges the orbit on arrival.
	 * Its fleets are sized as the planner's (siegeSizesFor, 2026-10-02), so
	 * the fleet goal weighs the orbit for it too: the orbit's fleets are not
	 * for trimming. The marines, the provisions and what the ground and the
	 * guns need apply as always. The expedition carries the play's id, and
	 * calls no allies to the door: a joint play has its own path.
	 */
	public static ThreatPurgeFGI launchSiegeExpedition(MarketAPI base, FactionAPI faction,
			StarSystemAPI system, java.util.List<MarketAPI> targets,
			java.util.List<Integer> fleetSizes, boolean playerCommissioned, Random random,
			float marineGoal, java.util.Set<String> razeGiven, String playId) {
		return launchSiegeExpedition(base, faction, system, targets, fleetSizes, playerCommissioned, random,
				marineGoal, razeGiven, playId, null);
	}

	/** The vanilla-scale fleet size a task force of {@code liveFP} fleet points stands for in an expedition's fleet sizes (FP_PER_RESPONSE_DIFFICULTY a point). */
	public static int stagedSize(float liveFP) {
		// floored since 2026-10-29 (ThreatDeploy): rounded up, a deployed fleet's size could read more
		// points than the colony has free (own 0 + the fleet's live), and fitExpedition would shrink the
		// size - then the value no longer matched the staged list's at the spawn and vanilla built it
		return Math.max(1, (int) Math.floor(liveFP / FP_PER_RESPONSE_DIFFICULTY));
	}

	/**
	 * The player's siege or bombing at the board's Force tier (the user, 2026-10-11: a Max siege
	 * from Haven quoted 3 fleets of 550 with 1,503 free, "where did it get 550FP of 3 fleets?
	 * force is set to max" - and "it should also use the actual staged fleets guarding haven not
	 * some imaginary number"). {@code needSizes} is what the system needs (siegeFleetSizes); the
	 * expedition's points are that need (Min), half the base's free points at least (Med) or all
	 * of them (Max), never more than are free. The colony's own free hulls are used first; past
	 * them the task forces on station there sail with it, whole (ThreatAidCapacity.stagedToFold:
	 * the smallest that covers what is left, else the largest), each standing in the sizes as
	 * {@link #stagedSize} of its live points, FIRST in the list; the yards build the rest from the
	 * own hulls - the need's fleets fitted to them, grown by whole fleets above Min. The forces
	 * picked go to {@code stagedOut} for the launch ({@link ThreatPurgeFGI#takeStaged}). An NPC's,
	 * or with nothing staged at Min, the need fitted to the free points as before.
	 */
	public static java.util.List<Integer> playerExpeditionSizes(MarketAPI base, FactionAPI faction,
			java.util.List<Integer> needSizes, int tier, java.util.List<ThreatFleetOrders.Order> stagedOut) {
		if (base == null || faction == null || needSizes == null) return needSizes;
		if (!faction.isPlayerFaction() || !ThreatAidCapacity.enabled()) return needSizes;
		java.util.List<Integer> need = ThreatAidCapacity.fitExpedition(base, faction, needSizes, false);
		float needPts = ThreatAidCapacity.expeditionPoints(need);
		float free = Math.max(0f, ThreatAidCapacity.freeFP(base));
		float own = Math.max(0f, ThreatAidCapacity.ownFreeFP(base));
		float target = tier >= 2 ? free : tier == 1 ? Math.max(needPts, free / 2f) : needPts;
		target = Math.min(target, free);
		java.util.List<ThreatFleetOrders.Order> staged = ThreatAidCapacity.stagedToFold(base, target - own, null);
		if (staged.isEmpty() && tier <= 0) return need;
		java.util.List<Integer> sizes = new ArrayList<Integer>();
		float stagedPts = 0f;
		for (ThreatFleetOrders.Order o : staged) {
			float live = ThreatAidCapacity.liveFP(o.fleet);
			stagedPts += live;
			sizes.add(stagedSize(live));
		}
		if (stagedOut != null) stagedOut.addAll(staged);
		float buildPts = Math.min(own, Math.max(0f, target - stagedPts));
		int minDiff = ThreatIncConfig.responseMinDifficulty();
		java.util.List<Integer> built = new ArrayList<Integer>(need);
		// the need's fleets fitted to the own hulls, as fitExpedition fits them: whole fleets off the
		// end, then each shrunk, then none at all - the staged forces are real fleets already
		while (built.size() > 1 && ThreatAidCapacity.expeditionPoints(built) > buildPts + 0.5f) {
			built.remove(built.size() - 1);
		}
		boolean changed = true;
		while (changed && ThreatAidCapacity.expeditionPoints(built) > buildPts + 0.5f) {
			changed = false;
			for (int i = built.size() - 1; i >= 0; i--) {
				if (built.get(i) > minDiff) {
					built.set(i, built.get(i) - 1);
					changed = true;
					if (ThreatAidCapacity.expeditionPoints(built) <= buildPts + 0.5f) break;
				}
			}
		}
		if (ThreatAidCapacity.expeditionPoints(built) > buildPts + 0.5f) built.clear();
		if (tier > 0) {
			float max = VANILLA_MAX_DIFFICULTY * FP_PER_RESPONSE_DIFFICULTY;
			while (ThreatAidCapacity.expeditionPoints(built) + max <= buildPts + 0.5f) built.add(VANILLA_MAX_DIFFICULTY);
			int rest = (int) ((buildPts - ThreatAidCapacity.expeditionPoints(built)) / FP_PER_RESPONSE_DIFFICULTY);
			if (rest >= minDiff) built.add(rest);
		}
		sizes.addAll(built);
		if (sizes.isEmpty()) return need;
		return sizes;
	}

	/**
	 * As above; {@code staged} are the player's task forces on station at the base that sail with
	 * the expedition as they are ({@link #playerExpeditionSizes}, {@link ThreatPurgeFGI#takeStaged});
	 * null folds them the old way (expired, their points built again).
	 */
	public static ThreatPurgeFGI launchSiegeExpedition(MarketAPI base, FactionAPI faction,
			StarSystemAPI system, java.util.List<MarketAPI> targets,
			java.util.List<Integer> fleetSizes, boolean playerCommissioned, Random random,
			float marineGoal, java.util.Set<String> razeGiven, String playId,
			java.util.List<ThreatFleetOrders.Order> staged) {
		return launchSiegeExpedition(base, faction, system, targets, fleetSizes, playerCommissioned, random,
				marineGoal, razeGiven, playId, staged, 0f);
	}

	/**
	 * As above at a saturation days-down goal ({@code downGoal}: the Bombard order's tier,
	 * bombardGoalDays; 0: the commander's stop) - the expedition's squadrons stop there
	 * (ThreatPurgeFGI.razePass), and its fuel, stay and window are priced to it.
	 */
	public static ThreatPurgeFGI launchSiegeExpedition(MarketAPI base, FactionAPI faction,
			StarSystemAPI system, java.util.List<MarketAPI> targets,
			java.util.List<Integer> fleetSizes, boolean playerCommissioned, Random random,
			float marineGoal, java.util.Set<String> razeGiven, String playId,
			java.util.List<ThreatFleetOrders.Order> staged, float downGoal) {
		return launchSiegeExpedition(base, faction, system, targets, fleetSizes, playerCommissioned, random,
				marineGoal, razeGiven, playId, staged, downGoal, -1f);
	}

	/**
	 * As above in ATTACK MODE ({@code fuelGiven} >= 0; phase D, docs/strata-are-the-threat.md 8): the fuel
	 * drawn is exactly that - the passage first, the rest the bombardment's ordnance - and the landing
	 * exactly {@code marineGoal} marines (0: none); nothing is priced to the target. -1: priced as always.
	 */
	public static ThreatPurgeFGI launchSiegeExpedition(MarketAPI base, FactionAPI faction,
			StarSystemAPI system, java.util.List<MarketAPI> targets,
			java.util.List<Integer> fleetSizes, boolean playerCommissioned, Random random,
			float marineGoal, java.util.Set<String> razeGiven, String playId,
			java.util.List<ThreatFleetOrders.Order> staged, float downGoal, float fuelGiven) {
		return launchSiegeExpedition(base, faction, system, targets, fleetSizes, playerCommissioned, random, marineGoal,
				razeGiven, playId, staged, downGoal, fuelGiven, false);
	}

	/**
	 * As above; {@code deployed} - the player's Attack since 2026-10-29 (ThreatDeploy): the expedition is
	 * the fleet(s) deployed at the base, {@code staged}, and sails with everything aboard them - marines,
	 * arms, fuel and the hold taken off the fleets (ThreatReturns.unloadAboard), nothing drawn from the
	 * reserve; {@code marineGoal} and {@code fuelGiven} are those figures for the sizing above the draw.
	 */
	public static ThreatPurgeFGI launchSiegeExpedition(MarketAPI base, FactionAPI faction,
			StarSystemAPI system, java.util.List<MarketAPI> targets,
			java.util.List<Integer> fleetSizes, boolean playerCommissioned, Random random,
			float marineGoal, java.util.Set<String> razeGiven, String playId,
			java.util.List<ThreatFleetOrders.Order> staged, float downGoal, float fuelGiven, boolean deployed) {
		return launchSiegeExpedition(base, faction, system, targets, fleetSizes, playerCommissioned, random, marineGoal,
				razeGiven, playId, staged, downGoal, fuelGiven, deployed, 0f);
	}

	/**
	 * As above staying {@code termDays} in the system in all, every world together (the ledger's Days lever,
	 * 2026-10-31 evening; the payload's window, ThreatPurgeFGI.orbitTermDays and worldDaysUp - a live stage gets an
	 * equal share); 0: siegeOrbitDays a world, the NPC rule.
	 */
	public static ThreatPurgeFGI launchSiegeExpedition(MarketAPI base, FactionAPI faction,
			StarSystemAPI system, java.util.List<MarketAPI> targets,
			java.util.List<Integer> fleetSizes, boolean playerCommissioned, Random random,
			float marineGoal, java.util.Set<String> razeGiven, String playId,
			java.util.List<ThreatFleetOrders.Order> staged, float downGoal, float fuelGiven, boolean deployed,
			float termDays) {
		GenericRaidParams params = new GenericRaidParams(
				new Random(random.nextLong()), !playerCommissioned);
		params.factionId = faction.getId();
		params.source = base;
		params.prepDays = 7f + 7f * random.nextFloat();
		// the siege holds orbit for siegeOrbitDays per world (2026-09-06, the
		// strike's rule): suppressing a hive's war-strata from orbit is a
		// campaign, not a pass; vanilla re-times the payload stage once the
		// fleets spawn (FGRaidAction.computeSubstages). The player's Attack
		// holds its Days lever's term instead (termDays, 2026-10-31)
		float orbitDays = termDays > 0f ? termDays : ThreatIncConfig.siegeOrbitDays();
		params.payloadDays = orbitDays * (0.9f + 0.2f * random.nextFloat());
		params.raidParams.maxDurationIfSpawnedFleetsConcurrent = orbitDays;
		// an Attack's term is the WHOLE stay (the user, 2026-10-31 evening: six worlds at 240 days a world is not
		// 1,440 days): the daily siege spends it across the worlds (ThreatPurgeFGI.worldDaysUp), a live stage gets
		// an equal share of it; an NPC siege holds siegeOrbitDays a world
		params.raidParams.maxDurationIfSpawnedFleetsPerSequentialStage = termDays > 0f
				? Math.max(1f, termDays / Math.max(1, targets.size())) : orbitDays;
		params.raidParams.where = system;
		params.raidParams.type = FGRaidType.SEQUENTIAL;
		params.raidParams.tryToCaptureObjectives = false;
		params.raidParams.allowedTargets.addAll(targets);
		params.raidParams.allowNonHostileTargets = true;
		// no params.bombardment: ThreatPurgeFGI runs the siege doctrine - the
		// orbital duel while orbit still has work to do (slices spend no pass),
		// a ground landing once it has done what it can or the troops could
		// hold; a world it razes (razeWorlds) takes its own saturation passes
		// instead (ThreatPurgeFGI.razePass), never vanilla's instant one. The
		// passes are the landing and the reinforcements: set once the flotilla
		// is final (expeditionPasses), below.
		params.raidParams.raidApproachText = "moving to besiege";
		params.raidParams.raidActionText = "conducting siege operations against";
		params.noun = "purge expedition";
		// vanilla writes "the <forcesNoun> are withdrawing", so no "Your" here
		params.forcesNoun = playerCommissioned ? "commissioned forces"
				: faction.getDisplayName() + " forces";
		params.style = FleetStyle.STANDARD;
		params.repImpact = ComplicationRepImpact.NONE;
		// GenericRaidParams.makeFleetsHostile defaults to true, whose bare
		// triggerMakeHostile() call turns the fleets hostile to the PLAYER
		// (Misc reads the flagless $cfai_makeHostile as player-hostility),
		// overriding faction standing - which is why even a Cooperative
		// sponsor's purge would pursue the player. The purge fleets don't need
		// it: the Threat is perma-hostile to everyone (see permaHostile), so
		// they engage the colonies via normal relations regardless. Off for
		// every expedition - NPC and player-commissioned alike.
		params.makeFleetsHostile = false;
		// a player expedition is what its base can field (docs/player-aid.md):
		// fleets dropped, then shrunk, to the colony's free capacity - and
		// refused when even the smallest flotilla is more than that (2026-09-05:
		// five sieges sailed 1,025 FP from a 239 FP colony)
		fleetSizes = ThreatAidCapacity.fitExpedition(base, faction, fleetSizes);
		if (faction.isPlayerFaction() && ThreatAidCapacity.enabled()) {
			float points = ThreatAidCapacity.expeditionPoints(fleetSizes);
			float free = ThreatAidCapacity.freeFP(base);
			if (points > free) {
				ThreatIncConfig.log("Expedition refused at " + base.getName() + ": " + (int) points
						+ " FP wanted, " + (int) free + " FP free");
				return null;
			}
		}
		params.fleetSizes.addAll(fleetSizes);

		// STRATEGY LAYER (docs/strategy-layer.md): a mobilised faction's
		// expedition draws its landing force and provisions from the BASE's
		// reserve - troops that then ride the fleets as real cargo. Short of
		// marines, the expedition waits for the convoys to stage more.
		float[] drawn = null;
		float[] fuelParts = null;
		// the worlds it razes from orbit rather than lands on (razeWorlds, or
		// the caller's): decided once, before anything is drawn, and carried by
		// the expedition
		java.util.Set<String> raze = razeGiven != null ? new java.util.LinkedHashSet<String>(razeGiven)
				: razeWorlds(base, faction, system, targets);
		java.util.List<MarketAPI> land = landTargets(targets, raze);
		if (!raze.isEmpty() && land.isEmpty()) {
			// nothing to land on: its fleets say what they are there for
			params.raidParams.raidApproachText = "moving to bombard";
			params.raidParams.raidActionText = "bombarding";
			// an unspawned expedition acts only when its payload window ends
			// (vanilla autoresolves at the segment's end): a siege's window is
			// siegeOrbitDays, a razing's the days it razes for. At 120 days the
			// hives grew a size before the bombs fell (Qaras, 2026-09-28)
			float days = 0f;
			for (float[] world : razeRun(razeTargets(targets, raze),
					ThreatAidCapacity.expeditionPoints(fleetSizes), -1f, faction.getId(), downGoal)) {
				days += Math.max(1f, world[0]);
			}
			params.payloadDays = Math.max(2f, Math.min(params.payloadDays, (float) Math.ceil(days) + 1f));
		}
		if (ThreatWarState.isAtWar(faction)) {
			// the orbit first (2026-09-24): Defense Swarms that outweigh the
			// largest siege this base can field are the player's to thin - a
			// bounty goes up now, while the base banks its marines and
			// provisions, so whether a siege sails is the garrison's to decide,
			// not the colony's size. Every swarm destroyed brings it closer.
			// The largest siege it can field is the one its depots can pay for
			// (2026-09-29: no longer siegeMaxFleets fleets): sized to the need,
			// the flotilla falls short here only past the sizing's sanity stop,
			// and the provisions gate below posts the bounty when the pool
			// cannot pay for the orbit's fleets
			float orbitNeed = playId != null ? 0f : siegeOrbitNeeded(faction, targets);
			// the fleet points the siege sails with at least: the orbit's, and
			// what outlasts the guns of the worlds it razes (siegeFleetGoal); a
			// play's siege is sized on the orbit too since 2026-10-02
			float fleetGoal = siegeFleetGoal(faction, targets, raze, true, downGoal);
			float fieldable = ThreatAidCapacity.expeditionPoints(params.fleetSizes);
			if (orbitNeed > 0f && fieldable < orbitNeed) {
				float garrison = siegeOrbitWeighed(faction, targets);
				int allowed = (int) (fieldable / Math.max(0.01f, ThreatIncConfig.npcSiegeOrbitMargin()));
				ThreatIncConfig.logQuiet("postpone:" + base.getId() + ":" + system.getId(), "Expedition postponed at " + base.getName() + " against " + system.getName() + ": "
						+ (int) fieldable + " FP against " + (int) garrison + " FP of Defense Swarms over "
						+ system.getName() + " (takes at most " + allowed + ")");
				ThreatSwarmBountyIntel.post(base, system, allowed);
				return null;
			}
			// the ground strength this flotilla sets out with: the target's need
			// (the sizing reaches it; the min only guards a zero raid-strength
			// setting, where no fleet adds any)
			float need = siegeRaidStrNeeded(land, ThreatIntel.observerOf(faction));
			float strGoal = Math.min(need, siegeRaidStrEstimate(params.fleetSizes));
			float[] wants = expeditionWants(base, system, targets, fleetSizes, raze, 0f, downGoal);
			if (fuelGiven >= 0f) wants[0] = Math.max(0f, marineGoal); // attack mode: the ladder's marines, none a need
			// the landing the player asked for: the need (wants[0]), or the
			// Extra/All tier's bigger goal - never below the need
			float lift = marineGoal > wants[0] ? marineGoal : wants[0];
			// what the base may actually commit: its stock above the floor
			float haveMarines = ThreatReserves.available(base,
					com.fs.starfarer.api.impl.campaign.ids.Commodities.MARINES);
			// a navy's landing is the navy's: short at the base, every market of
			// the faction in reach puts aboard what it holds above its floor
			// (siegeDonors, 2026-09-26: colonies as well as bases; a forward base keeps its garrison's upkeep
			// or staging hold - a size-4 hive's beachhead is ~2,400 troops; one
			// full depot holds ~560, and sibling bases' spare stock held a tenth
			// of the faction's marines in Run 5)
			java.util.List<MarketAPI> donors = !faction.isPlayerFaction()
					? siegeDonors(base, faction, system) : new ArrayList<MarketAPI>();
			java.util.List<MarketAPI> pool = ThreatIncConfig.siegePoolMarines() ? donors : new ArrayList<MarketAPI>();
			java.util.List<MarketAPI> marinePool = haveMarines < lift ? new ArrayList<MarketAPI>(pool)
					: new ArrayList<MarketAPI>();
			// the Path's zealots come after the faction's own (zealotDonors)
			java.util.List<MarketAPI> zealots = haveMarines < lift && !faction.isPlayerFaction()
					? zealotDonors(faction, base, system) : new ArrayList<MarketAPI>();
			marinePool.addAll(zealots);
			for (MarketAPI m : marinePool) {
				haveMarines += donorAvailable(m, base, com.fs.starfarer.api.impl.campaign.ids.Commodities.MARINES);
			}
			float minMarines = wants[0] * minMarinesFraction(faction);
			// SHORT OF TROOPS, SOFTEN FIRST (2026-09-28, run 4): a base that
			// cannot raise the landing still sails if bombarding on past the
			// ships' worth lets the marines it has land - they sail with all of
			// them, and the ordnance of the longer bombardment
			float shortLanding = 0f;
			// AN ATTACK TAKES WHAT IT HAS (the user, 2026-10-26, npcAttackTakesWhatItHas): short of the landing it
			// sails with the marines pooled, however few, and the ordnance to raze what they cannot cover
			// (expeditionFuel at the short landing - 1 marine prices the whole raze), drawn as far as the depot
			// holds it; the hulls and the passage alone refuse it. The flotilla is not trimmed to the marines.
			boolean takesWhatItHas = !faction.isPlayerFaction() && ThreatIncConfig.npcAttackTakesWhatItHas();
			if (wants[0] > 0f && haveMarines < minMarines && !faction.isPlayerFaction()
					&& (takesWhatItHas || landsAfterSoftening(land, ThreatAidCapacity.expeditionPoints(params.fleetSizes), haveMarines))) {
				shortLanding = Math.max(1f, haveMarines);
				ThreatIncConfig.logQuiet("short:" + base.getId() + ":" + system.getId(),
						"Expedition at " + base.getName() + " against " + system.getName()
						+ " lands " + (int) haveMarines + " of " + (int) wants[0]
						+ " marines after a longer bombardment");
				wants = expeditionWants(base, system, targets, fleetSizes, raze, shortLanding);
				lift = haveMarines;
			} else if (wants[0] > 0f && haveMarines < minMarines && !deployed) {
				// (a deployed Attack's marines are aboard its fleets already, launchAttack: the reserve left behind
				// is no measure of them - at the Marines lever's Max it is empty and every Attack was refused, 2026-12-12)
				ThreatIncConfig.logQuiet("postpone:" + base.getId() + ":" + system.getId(), "Expedition postponed at " + base.getName() + " against " + system.getName() + ": "
						+ (int) haveMarines + " of " + (int) wants[0]
						+ " marines available (need " + (int) minMarines + ")");
				return null;
			}
			// SEND WHAT YOU CAN (docs/design-theory.md 8.6): short of the force
			// the tier asked for, the flotilla shrinks to the landing it can
			// lift rather than never sailing - never below two fleets. NPC only: the player
			// sized the force on the board and every staged task force sails whatever the
			// sizes say (takeStaged), so a trim here priced the hold on 2 fleets for 11 that
			// sailed (2026-10-12: 5,820 supplies for 2,863 FP, the landing's defend fleets
			// stood down at once); what the Siege button quoted is what sails
			if (haveMarines < lift && !faction.isPlayerFaction() && !takesWhatItHas) {
				int before = params.fleetSizes.size();
				while (params.fleetSizes.size() > 2
						&& siegeRaidStrEstimate(params.fleetSizes) > haveMarines) {
					params.fleetSizes.remove(params.fleetSizes.size() - 1);
				}
				if (params.fleetSizes.size() < before) {
					ThreatIncConfig.log("Expedition trimmed at " + base.getName() + ": "
							+ before + " -> " + params.fleetSizes.size() + " fleets for "
							+ (int) haveMarines + " marines");
				}
			}
			// an NPC siege is paid for as well (2026-09-24): the flotilla shrinks
			// to the fuel and supplies its depot holds above the floor, and
			// below expeditionMinProvisionsFraction of what it would burn it
			// waits for convoys and the War footing to refill the depot. The
			// player's expedition pays what it can - cost, never permission.
			// Pooled like the marines (siegePoolProvisions, 2026-09-26): the
			// base's stock above its floor plus every donor's. Read at the base
			// alone, supplies bound 220 of Run 5's 244 provision postponements
			// at a median 299 against a 12,600 bill the faction held 2.5x of.
			java.util.List<MarketAPI> provisionPool = ThreatIncConfig.siegePoolProvisions() ? donors
					: new ArrayList<MarketAPI>();
			if (!faction.isPlayerFaction()) {
				int points = 0;
				for (Integer size : params.fleetSizes) points += size;
				// fuel is the passage and the ordnance (expeditionFuel), both growing
				// with the fleets; the razing fuel is set aside whole, as razeWorlds
				// razes only what the reserve holds over the passage
				float[] fuel = expeditionFuel(base, system, targets, params.fleetSizes, raze, shortLanding, downGoal);
				// an attack that takes what it has is gated on the passage alone: its ordnance is drawn as far as the depot holds it
				float fuelPerPoint = points > 0 ? (fuel[0] + (takesWhatItHas ? 0f : fuel[1])) / points : 0f;
				float suppliesPerPoint = siegeSuppliesPerPoint(base, faction, system,
						siegeStayDays(land, razeTargets(targets, raze),
								ThreatAidCapacity.expeditionPoints(params.fleetSizes), faction.getId(), downGoal));
				float haveFuel = Math.max(0f, siegePooled(base, provisionPool,
						com.fs.starfarer.api.impl.campaign.ids.Commodities.FUEL) - fuel[2]);
				// YARDS FIRST (the user, 2026-10-19): the supplies held for a yard the faction cannot pay yet
				// provision no siege (ThreatFactionStock.yardWant) - hw209a's 720 postponements were all
				// hull-bound anyway; the yards are what lifts that bound
				float haveSupplies = Math.max(0f, siegePooled(base, provisionPool,
						com.fs.starfarer.api.impl.campaign.ids.Commodities.SUPPLIES)
						- ThreatFactionStock.yardWant(faction.getId()));
				String pooledNote = provisionPool.isEmpty() ? "" : " across " + (provisionPool.size() + 1) + " markets";
				// the fleet points the depot can pay for
				float payable = Float.MAX_VALUE;
				if (fuelPerPoint > 0f) payable = Math.min(payable, haveFuel / fuelPerPoint);
				if (suppliesPerPoint > 0f) payable = Math.min(payable, haveSupplies / suppliesPerPoint);
				// and the hulls: the faction's free pool, in points (ThreatHulls, 2026-10-06)
				if (ThreatHulls.enabled()) {
					payable = Math.min(payable, ThreatHulls.freeFP(faction.getId()) / FP_PER_RESPONSE_DIFFICULTY);
				}
				// full strength (2026-09-24): the fleets that reach the target's
				// ground strength, its orbit and a razing's guns are not for
				// trimming - the depot pays for them or the siege waits, whatever
				// the floor fraction says. Only the fleets beyond them shrink to
				// what it can pay for.
				int mustPay = 0;
				if (ThreatIncConfig.npcSiegeFullStrength()) {
					mustPay = Math.max(pointsForStrength(params.fleetSizes, strGoal),
							pointsForOrbit(params.fleetSizes, fleetGoal));
				}
				float minProvisions = Math.max(mustPay,
						points * ThreatIncConfig.expeditionMinProvisionsFraction());
				// hulls bind the launch: the faction's allies may lend the shortfall from their free pools
				// (ThreatFactionStock.noteHullShort -> ThreatCoalition.aidHulls; the user, 2026-10-19)
				if (ThreatHulls.enabled() && points > 0 && payable < minProvisions) {
					float hullPayable = ThreatHulls.freeFP(faction.getId()) / FP_PER_RESPONSE_DIFFICULTY;
					if (hullPayable < minProvisions) {
						ThreatFactionStock.noteHullShort(faction.getId(),
								(minProvisions - hullPayable) * FP_PER_RESPONSE_DIFFICULTY);
					}
				}
				if (points > 0 && payable < minProvisions) {
					// the ledger of needs reads the shortfall (provision the expedition, ThreatNeeds)
					ThreatNeeds.notePostponed(base, system, haveFuel, points * fuelPerPoint, haveSupplies,
							points * suppliesPerPoint, minProvisions / points);
					ThreatIncConfig.logQuiet("postpone:" + base.getId() + ":" + system.getId(), "Expedition postponed at " + base.getName() + " against " + system.getName() + ": "
							+ (int) haveFuel + "/" + (int) (points * fuelPerPoint) + " fuel"
							+ (fuel[2] > 0f ? " past " + (int) fuel[2] + " for razing" : "") + ", "
							+ (int) haveSupplies + "/" + (int) (points * suppliesPerPoint)
							+ " supplies" + pooledNote + " pay for " + (int) Math.min(points, payable) + " of the "
							+ points + " points (needs " + (int) Math.ceil(minProvisions) + ")");
					// the orbit alone is past what the pool can pay for: its swarms are
					// the player's to thin, the bounty the fleet ceiling used to post
					float payableFP = payable * FP_PER_RESPONSE_DIFFICULTY;
					if (orbitNeed > 0f && payableFP < orbitNeed) {
						ThreatSwarmBountyIntel.post(base, system,
								(int) (payableFP / Math.max(0.01f, ThreatIncConfig.npcSiegeOrbitMargin())));
					}
					return null;
				}
				// payable >= mustPay, and mustPay is the leading fleets, so the
				// trim never reaches them
				int before = params.fleetSizes.size();
				while (params.fleetSizes.size() > 2 && points > payable) {
					points -= params.fleetSizes.remove(params.fleetSizes.size() - 1);
				}
				if (params.fleetSizes.size() < before) {
					ThreatIncConfig.log("Expedition trimmed at " + base.getName() + ": "
							+ before + " -> " + params.fleetSizes.size() + " fleets for "
							+ (int) haveFuel + " fuel, " + (int) haveSupplies + " supplies");
				}
				// the same rule from the other side; holds by construction, kept
				// so a trim below what the target needs can never sail
				if (ThreatIncConfig.npcSiegeFullStrength()
						&& siegeRaidStrEstimate(params.fleetSizes) < strGoal) {
					ThreatIncConfig.logQuiet("postpone:" + base.getId() + ":" + system.getId(), "Expedition postponed at " + base.getName() + " against " + system.getName() + ": "
							+ (int) haveFuel + " fuel, " + (int) haveSupplies + " supplies pay for "
							+ (int) siegeRaidStrEstimate(params.fleetSizes) + " of the "
							+ (int) strGoal + " ground strength the siege sails with");
					return null;
				}
				// the orbit again, the landing's bombardment and the razing's guns: a
				// flotilla the depot trimmed below them waits for convoys (the base's
				// job, so no request)
				float brings = ThreatAidCapacity.expeditionPoints(params.fleetSizes);
				if (fleetGoal > 0f && brings < fleetGoal) {
					String bound = fleetGoal <= orbitNeed ? "orbit"
							: fleetGoal <= siegeWearFP(land) ? "bombardment" : "razing";
					ThreatIncConfig.logQuiet("postpone:" + base.getId() + ":" + system.getId(), "Expedition postponed at " + base.getName() + " against " + system.getName() + ": "
							+ (int) haveFuel + " fuel, " + (int) haveSupplies + " supplies pay for "
							+ (int) brings + " of the " + (int) Math.ceil(fleetGoal) + " FP the "
							+ bound + " needs");
					return null;
				}
			}
			// a short landing rests on the fleets' wear: trimmed for provisions
			// below what softens the worlds enough, it waits
			if (shortLanding > 0f && !takesWhatItHas && !landsAfterSoftening(land,
					ThreatAidCapacity.expeditionPoints(params.fleetSizes), shortLanding)) {
				ThreatIncConfig.logQuiet("postpone:" + base.getId() + ":" + system.getId(), "Expedition postponed at " + base.getName() + " against " + system.getName() + ": "
						+ (int) ThreatAidCapacity.expeditionPoints(params.fleetSizes) + " FP cannot soften it enough for "
						+ (int) shortLanding + " marines");
				return null;
			}
			// provisions to what actually sails (the landing's own wants
			// depend on the targets, not the fleets)
			wants = expeditionWants(base, system, targets, params.fleetSizes, raze, shortLanding, downGoal);
			fuelParts = expeditionFuel(base, system, targets, params.fleetSizes, raze, shortLanding, downGoal);
			if (fuelGiven >= 0f) {
				// attack mode: the ladder's fuel - the passage first, the rest the ordnance
				wants[0] = Math.max(0f, marineGoal);
				wants[2] = Math.max(0f, fuelGiven);
				fuelParts = new float[] { Math.min(wants[2], fuelParts[0]), Math.max(0f, wants[2] - fuelParts[0]), 0f };
			}
			// the landing's arms come with its marines: pooled the same way, and short
			// of them the siege waits as it does for marines. Marines alone were
			// pooled, so fronts landed with 161 of 600 arms and were overrun (rc1 logs)
			String arms = ThreatReserves.COMMODITIES[1];
			if (!faction.isPlayerFaction() && wants[1] > 0f) {
				float haveArms = siegePooled(base, pool, arms);
				float minArms = wants[1] * minMarinesFraction(faction);
				if (haveArms < minArms && !takesWhatItHas) {
					ThreatIncConfig.logQuiet("postpone:" + base.getId() + ":" + system.getId(), "Expedition postponed at " + base.getName() + " against " + system.getName() + ": "
							+ (int) haveArms + " of " + (int) wants[1]
							+ " armaments available (need " + (int) minArms + ")");
					return null;
				}
			}
			drawn = new float[ThreatReserves.COMMODITIES.length];
			if (deployed && staged != null) {
				// DEPLOYED (ThreatDeploy, 2026-10-29): the attack is the fleet deployed at the base and
				// sails with everything aboard it - nothing is drawn from the reserve. The fuel pays the
				// passage first; the rest is ordnance
				for (ThreatFleetOrders.Order o : staged) {
					float[] took = ThreatReturns.unloadAboard(o != null ? o.fleet : null);
					for (int i = 0; i < drawn.length && i < took.length; i++) drawn[i] += took[i];
				}
				wants = new float[] { drawn[0], drawn[1], drawn[2], drawn[3] };
				lift = drawn[0];
				fuelParts = new float[] { Math.min(drawn[2], fuelParts[0]), Math.max(0f, drawn[2] - fuelParts[0]), 0f };
			} else {
				// marines: draw up to the tier's goal; the rest to the want - each
				// from the base first, then the donors nearest it (siegeDraw)
				float zealotsHeld = siegePooled(null, zealots, com.fs.starfarer.api.impl.campaign.ids.Commodities.MARINES);
				drawn[0] = siegeDraw(base, marinePool,
						com.fs.starfarer.api.impl.campaign.ids.Commodities.MARINES, lift, "marines");
				float zealotsGave = zealotsHeld
						- siegePooled(null, zealots, com.fs.starfarer.api.impl.campaign.ids.Commodities.MARINES);
				if (zealotsGave >= 1f) {
					ThreatCoalition.report(Global.getSector().getFaction(Factions.LUDDIC_PATH), faction,
							"Zealots Join Siege", "sends %s marines to the siege of %s",
							Misc.getWithDGS((int) zealotsGave), system.getNameWithLowercaseTypeShort());
				}
				drawn[1] = siegeDraw(base, pool, arms, wants[1], "armaments");
				drawn[2] = siegeDraw(base, provisionPool,
						com.fs.starfarer.api.impl.campaign.ids.Commodities.FUEL, wants[2], "fuel");
				drawn[3] = siegeDraw(base, provisionPool,
						com.fs.starfarer.api.impl.campaign.ids.Commodities.SUPPLIES, wants[3], "supplies");
			}
			// the siege sailed: the base's staging commitment (S1) is met
			ThreatConvoys.clearCommitment(base);
			ThreatIncConfig.log("Expedition draw at " + base.getName() + ": "
					+ (int) drawn[0] + "/" + (int) lift + " marines, "
					+ (int) drawn[1] + "/" + (int) wants[1] + " armaments, "
					+ (int) drawn[2] + "/" + (int) wants[2] + " fuel (passage " + (int) fuelParts[0]
					+ ", ordnance " + (int) fuelParts[1] + ", razing " + (int) fuelParts[2] + "), "
					+ (int) drawn[3] + "/" + (int) wants[3] + " supplies");
		}

		params.raidParams.raidsPerColony = expeditionPasses(params.fleetSizes.size());
		ThreatPurgeFGI purge = new ThreatPurgeFGI(params, playerCommissioned);
		if (drawn != null) {
			purge.setCargoAllotment(Math.round(drawn[0]), drawn[1]);
			// the fuel drawn pays the passage first, then the razing it was set
			// aside for; what is left is the bombardment's ordnance
			float passage = Math.min(drawn[2], fuelParts[0]);
			float razing = Math.min(drawn[2] - passage, fuelParts[2]);
			// the supplies drawn: the hulls' deposit first, the rest the hold the
			// expedition carries for its trip (docs/fleet-provisions.md)
			float perPoint = ThreatIncConfig.expeditionSuppliesPerPoint();
			int launchPoints = 0;
			for (Integer size : params.fleetSizes) launchPoints += size;
			float deposit = Math.min(drawn[3], launchPoints * perPoint);
			purge.setProvisions(passage, deposit);
			purge.setHold(drawn[3] - deposit);
			purge.setOrdnance(drawn[2] - passage - razing, razing);
			// an NPC siege's supplies paid for its hulls at the estimate: settled
			// against what vanilla builds when the fleets spawn (ThreatPurgeFGI.settleLedger)
			if (!faction.isPlayerFaction() && perPoint > 0f && deposit > 0f) {
				purge.setLedger(base.getId(), deposit / perPoint * FP_PER_RESPONSE_DIFFICULTY);
			}
		}
		purge.setRazeWorlds(raze);
		purge.setDownGoal(downGoal);
		purge.setOrbitTerm(termDays);
		purge.setPlayId(playId);
		purge.setMission(null);
		Global.getSector().getIntelManager().addIntel(purge, !purge.opActor().isPlayerFaction());
		getPurgeList().add(purge);
		// the draw changed what every other siege can pay for
		TARGETS_MEMO.clear();
		RAZE_MEMO.clear();
		if (faction.isPlayerFaction() && staged != null) {
			// the task forces on station sail as they are (takeStaged, their entries riding the group);
			// the own hulls' share is committed with no fold - what the yards build is the rest
			String label = (land.isEmpty() && !raze.isEmpty() ? "razing" : "purge") + " expedition against the "
					+ system.getNameWithLowercaseType();
			float points = ThreatAidCapacity.expeditionPoints(params.fleetSizes);
			// a deployed fleet's hold is the expedition's now (unloadAboard above): no restock of its own
			float taken = purge.takeStaged(base, staged, label, !deployed);
			if (points - taken > 0.5f) ThreatAidCapacity.commit(base, points - taken, null, purge, label, false);
		} else if (faction.isPlayerFaction()) {
			ThreatAidCapacity.commitGroup(base, ThreatAidCapacity.expeditionPoints(params.fleetSizes),
					purge, (land.isEmpty() && !raze.isEmpty() ? "razing" : "purge") + " expedition against the "
							+ system.getNameWithLowercaseType());
		}
		// a mobilised faction's siege calls its allies to the door; a play's does not
		if (playId == null) ThreatCoalition.post(faction, system);
		// stamp every targeted colony so siblings don't each trigger their own
		// duplicate purge of the same system while this one is in flight (a
		// commissioned expedition suppresses NPC duplication the same way)
		for (MarketAPI target : targets) {
			ThreatIncData.lastPurgeTimes().put(target.getId(),
					Global.getSector().getClock().getTimestamp());
		}
		ThreatNeeds.clearPostponed(base.getId());
		return purge;
	}

	/**
	 * What one siege expedition from this base against this system draws
	 * from the base's reserve, in ThreatReserves.COMMODITIES order: marines
	 * (raid strength ~= marines, as vanilla's own player raids - the same
	 * figure siegeRaidStrNeeded sizes the flotilla against), heavy armaments
	 * (npcFrontSupplyDays of the biggest target's front upkeep), fuel (the
	 * passage, the ordnance and any razing - expeditionFuel) and supplies
	 * (fleet points). Shared by the launch and the convoy planner, so what a
	 * staging base stocks is exactly what an expedition will take. The worlds
	 * it razes are the base's faction's call (razeWorlds).
	 */
	public static float[] expeditionWants(MarketAPI base, StarSystemAPI system,
			java.util.List<MarketAPI> targets, java.util.List<Integer> fleetSizes) {
		return expeditionWants(base, system, targets, fleetSizes,
				razeWorlds(base, base != null ? base.getFaction() : null, system, targets));
	}

	/** As above, razing {@code raze} (razeWorlds): no landing on those worlds, their razing fuel instead. */
	public static float[] expeditionWants(MarketAPI base, StarSystemAPI system,
			java.util.List<MarketAPI> targets, java.util.List<Integer> fleetSizes, java.util.Set<String> raze) {
		return expeditionWants(base, system, targets, fleetSizes, raze, 0f);
	}

	/** As above for a siege short of troops that lands {@code shortLanding} after a longer bombardment (landsAfterSoftening; 0: the full landing). */
	public static float[] expeditionWants(MarketAPI base, StarSystemAPI system,
			java.util.List<MarketAPI> targets, java.util.List<Integer> fleetSizes, java.util.Set<String> raze,
			float shortLanding) {
		return expeditionWants(base, system, targets, fleetSizes, raze, shortLanding, 0f);
	}

	/** As above at a saturation days-down goal ({@code downGoal}; 0: the commander's stop): the razing fuel and the stay's hold are priced to it. */
	public static float[] expeditionWants(MarketAPI base, StarSystemAPI system,
			java.util.List<MarketAPI> targets, java.util.List<Integer> fleetSizes, java.util.Set<String> raze,
			float shortLanding, float downGoal) {
		return expeditionWants(base, system, targets, fleetSizes, raze, shortLanding, downGoal, 0f);
	}

	/** As above with the hold priced on a stay of {@code stayDays} at the worlds (the player's Attack at its Days lever, 2026-10-31 evening; {@link #expeditionHold}); 0: the siege's own stay. */
	public static float[] expeditionWants(MarketAPI base, StarSystemAPI system,
			java.util.List<MarketAPI> targets, java.util.List<Integer> fleetSizes, java.util.Set<String> raze,
			float shortLanding, float downGoal, float stayDays) {
		float marines = shortLanding > 0f ? shortLanding : siegeRaidStrNeeded(landTargets(targets, raze),
				ThreatIntel.observerOf(base != null ? base.getFaction() : null));
		// the landing force arms itself: npcFrontSupplyDays of its own burn
		float armaments = ThreatGroundFronts.landingSupply(marines,
				ThreatIncConfig.npcFrontSupplyDays());
		int points = 0;
		for (Integer size : fleetSizes) points += size;
		float[] fuel = expeditionFuel(base, system, targets, fleetSizes, raze, shortLanding, downGoal);
		float supplies = points * ThreatIncConfig.expeditionSuppliesPerPoint();
		// and the HOLD (docs/fleet-provisions.md): the ships' supplies for the whole
		// trip - what the gate prices (siegeSuppliesPerPoint) is now drawn and carried
		supplies += expeditionHold(base, base != null ? base.getFaction() : null, system, targets, raze, points,
				downGoal, stayDays);
		return new float[] {marines, armaments, fuel[0] + fuel[1] + fuel[2], supplies};
	}

	/**
	 * The hold a siege of {@code points} from the base carries against the
	 * system: its ships' supplies over siegeTripDays at its stay there
	 * (siegeStayDays), the trip part of siegeSuppliesPerPoint. 0 with fleet
	 * upkeep off or for a faction not billed its reach.
	 */
	public static float expeditionHold(MarketAPI base, FactionAPI faction, StarSystemAPI system,
			java.util.List<MarketAPI> targets, java.util.Set<String> raze, int points) {
		return expeditionHold(base, faction, system, targets, raze, points, 0f);
	}

	/** As above at a saturation days-down goal ({@code downGoal}; 0: the commander's stop). */
	public static float expeditionHold(MarketAPI base, FactionAPI faction, StarSystemAPI system,
			java.util.List<MarketAPI> targets, java.util.Set<String> raze, int points, float downGoal) {
		return expeditionHold(base, faction, system, targets, raze, points, downGoal, 0f);
	}

	/** As above with the stay given ({@code stayDays} > 0: the player's Attack at its Days lever, the term it holds a world - no siegeHoldDays floor). */
	public static float expeditionHold(MarketAPI base, FactionAPI faction, StarSystemAPI system,
			java.util.List<MarketAPI> targets, java.util.Set<String> raze, int points, float downGoal, float stayDays) {
		if (!ThreatIncConfig.fleetUpkeep() || !ThreatReach.factionsBilled() || faction == null || points <= 0) return 0f;
		float fp = points * ThreatGroundFronts.ABSTRACT_FP_PER_POINT;
		if (stayDays > 0f) return ThreatReach.tripSupplies(faction.getId(), fp, siegeTripDays(base, system, stayDays));
		float stay = siegeStayDays(landTargets(targets, raze), razeTargets(targets, raze), fp, faction.getId(),
				downGoal);
		// the player's siege is provisioned for the months the ground campaign takes, not the
		// bombardment's days (the user, 2026-10-12: "a siege is a long affair, the ships that come
		// with should be prepared for months of siege"); NPC sieges keep the bombardment stay and
		// restock at their forward bases in the target system (the user: player only)
		if (faction.isPlayerFaction()) stay = Math.max(stay, ThreatIncConfig.siegeHoldDays());
		return ThreatReach.tripSupplies(faction.getId(), fp, siegeTripDays(base, system, stay));
	}

	/**
	 * The fuel one siege expedition draws, {passage, ordnance, razing}
	 * (docs/suppression-balance.md v2: fuel is ordnance). The passage is
	 * expeditionPassage. The ordnance is the tactical bombardment of the world
	 * it lands on, flown until orbit has done what it can
	 * (ThreatGroundFronts.bombardPlan, never past siegeOrbitDays) by the fleet
	 * points of the flotilla that sails, at bombardFuelPerFPDay - none over a
	 * world a front already stands on, where its passes reinforce instead. ONE
	 * world (2026-09-29): the first landing or reinforcement takes every marine
	 * aboard (ThreatPurgeFGI.unloadForLanding), and a world with nothing to land
	 * on it is not bombarded (siegePass, performRaid) - so it is billed at the
	 * dearest of them, as which comes first turns on the fleets' approach.
	 * Summed, a six-world system billed six bombardments for the one it flies. The
	 * razing is what saturation must pour to destroy each world in
	 * {@code raze}. What is not burned comes home with the refund.
	 */
	public static float[] expeditionFuel(MarketAPI base, StarSystemAPI system,
			java.util.List<MarketAPI> targets, java.util.List<Integer> fleetSizes, java.util.Set<String> raze) {
		return expeditionFuel(base, system, targets, fleetSizes, raze, 0f);
	}

	/** As above for a siege short of troops: the ordnance of the longer bombardment its {@code shortLanding} needs (0: the full landing). */
	public static float[] expeditionFuel(MarketAPI base, StarSystemAPI system,
			java.util.List<MarketAPI> targets, java.util.List<Integer> fleetSizes, java.util.Set<String> raze,
			float shortLanding) {
		return expeditionFuel(base, system, targets, fleetSizes, raze, shortLanding, 0f);
	}

	/** As above at a saturation days-down goal ({@code downGoal}; 0: the commander's stop): the razing is what the squadrons burn to get there. */
	public static float[] expeditionFuel(MarketAPI base, StarSystemAPI system,
			java.util.List<MarketAPI> targets, java.util.List<Integer> fleetSizes, java.util.Set<String> raze,
			float shortLanding, float downGoal) {
		float fp = ThreatAidCapacity.expeditionPoints(fleetSizes);
		float ordnance = 0f;
		float razing = 0f;
		float arrival = razeArrivalDays(base, system);
		for (MarketAPI target : targets) {
			if (target == null) continue;
			if (raze != null && raze.contains(target.getId())) {
				razing += razingFuel(target, fp, arrival, base != null ? base.getFactionId() : null, downGoal);
			} else if (!ThreatGroundFronts.hasFront(target)) {
				ordnance = Math.max(ordnance, siegeOrdnance(target, fp, shortLanding));
			}
		}
		return new float[] {expeditionPassage(base, system, fleetSizes), ordnance, razing};
	}

	/** Fuel a flotilla of these sizes draws for its passage: fleet points x light-years x expeditionFuelPerPointLY. */
	public static float expeditionPassage(MarketAPI base, StarSystemAPI system, java.util.List<Integer> fleetSizes) {
		int points = 0;
		for (Integer size : fleetSizes) points += size;
		float dist = base != null && base.getStarSystem() != null && system != null
				? Misc.getDistanceLY(base.getStarSystem().getLocation(), system.getLocation()) : 0f;
		return points * dist * ThreatIncConfig.expeditionFuelPerPointLY();
	}

	/** Days before a siege from base reaches the system: the longest preparation (7-14 d) and the passage at the board's estimated speed. */
	public static float razeArrivalDays(MarketAPI base, StarSystemAPI system) {
		float ly = base != null && base.getStarSystem() != null && system != null
				? Misc.getDistanceLY(base.getStarSystem().getLocation(), system.getLocation()) : 0f;
		return 14f + (float) Math.ceil(ly / ThreatWarBoard.EST_LY_PER_DAY) + 1f;
	}

	/** Fuel the tactical bombardment of one world burns for a flotilla of fp: the days its plan runs (ThreatGroundFronts.bombardPlan) at bombardFuelPerDay. */
	public static float siegeOrdnance(MarketAPI world, float fp) {
		return siegeOrdnance(world, fp, 0f);
	}

	/** As above for a landing of {@code troops} (0: the plan's own), which bombards on while they could not hold. */
	public static float siegeOrdnance(MarketAPI world, float fp, float troops) {
		if (world == null || fp <= 0f) return 0f;
		return ThreatGroundFronts.bombardPlan(world, fp, ThreatIncConfig.siegeOrbitDays(), troops, true)[0]
				* ThreatGroundFronts.bombardFuelPerDay(world, fp);
	}

	/**
	 * SHORT OF TROOPS, SOFTEN FIRST (2026-09-28, run 4): whether {@code troops},
	 * fewer than the plan's landing, take every world in {@code land} once a
	 * flotilla of {@code fp} bombards on past the ships' worth
	 * (ThreatGroundFronts.bombardPlan) - the gain, the abort line and
	 * siegeOrbitDays still end it. A world a front already stands on is
	 * reinforced, not landed on.
	 */
	public static boolean landsAfterSoftening(java.util.List<MarketAPI> land, float fp, float troops) {
		if (land == null || land.isEmpty() || fp <= 0f || troops <= 0f) return false;
		for (MarketAPI target : land) {
			if (target == null || ThreatGroundFronts.hasFront(target)) continue;
			if (ThreatGroundFronts.bombardPlan(target, fp, ThreatIncConfig.siegeOrbitDays(), troops, true)[3] < 1f) {
				return false;
			}
		}
		return true;
	}

	/** The worlds of a siege it lands on: all but those it razes. */
	public static java.util.List<MarketAPI> landTargets(java.util.List<MarketAPI> targets, java.util.Set<String> raze) {
		if (raze == null || raze.isEmpty()) return targets;
		java.util.List<MarketAPI> land = new ArrayList<MarketAPI>();
		for (MarketAPI target : targets) {
			if (target != null && !raze.contains(target.getId())) land.add(target);
		}
		return land;
	}

	// ------------------------------------------------------------------
	// the raze task (docs/suppression-balance.md v2 section 8)
	// ------------------------------------------------------------------

	/** Base + faction + target ids -> {@link #razeWorlds}, for the clock instant in razeMemoStamp; not saved. */
	private static final java.util.Map<String, java.util.Set<String>> RAZE_MEMO =
			new java.util.HashMap<String, java.util.Set<String>>();
	private static long razeMemoStamp = Long.MIN_VALUE;

	/**
	 * THE RAZE TASK (docs/suppression-balance.md v2 section 8): the worlds of an
	 * NPC siege its navy razes from orbit instead of landing on. A razing costs
	 * the fuel saturation must pour to destroy the world
	 * (ThreatRazing.fuelToDestroyThrough), a landing the marines and heavy
	 * armaments it takes (siegeRaidStrNeeded, landingSupply) - both at vanilla's
	 * base prices - and a world is razed where that is the cheaper, a flotilla
	 * the base can field razes it and outlasts its guns (razeFleetPoints: the
	 * siege's fleets grow to that, and the razing is done within
	 * siegeOrbitDays), and the siege's reserve holds the fuel over that
	 * flotilla's passage (and over the rest of the siege's fuel, when it lands
	 * on other worlds too). Typically a conquest seed or a small hive. Never a
	 * world saturation cannot finish (a story-critical one stops short of its
	 * last level), one another faction's front stands on, the player's siege - the player razes by the Bombard order, or by hand - or
	 * any with npcRazeEnabled off. A world the faction's own front stands on is
	 * razed whenever the flotilla and the fuel allow, whatever the landing
	 * would cost: saturation finishes it faster than the push (2026-09-28) -
	 * unless the front takes the last stratum first (daysToLastStratum).
	 * A hive is not razed but saturated (ThreatRazing.razes, 2026-10-01): where
	 * its landing is beyond the marines left and it still produces, for the
	 * fuel of a stay to the commander's stop (razingFuel). Ids, in the
	 * targets' order: an earlier
	 * world's fuel is set aside, and its guns fought, before a later one is
	 * weighed. Memoised per clock instant.
	 */
	public static java.util.Set<String> razeWorlds(MarketAPI base, FactionAPI faction, StarSystemAPI system,
			java.util.List<MarketAPI> targets) {
		java.util.Set<String> raze = new java.util.LinkedHashSet<String>();
		if (base == null || faction == null || system == null || targets == null || targets.isEmpty()) return raze;
		if (faction.isPlayerFaction() || !ThreatWarState.isAtWar(faction)) return raze;
		if (!ThreatIncConfig.npcRazeEnabled()) return raze;
		long now = Global.getSector().getClock().getTimestamp();
		if (now != razeMemoStamp) {
			RAZE_MEMO.clear();
			razeMemoStamp = now;
		}
		StringBuilder key = new StringBuilder(base.getId()).append(':').append(faction.getId());
		for (MarketAPI target : targets) key.append('|').append(target != null ? target.getId() : "-");
		java.util.Set<String> memo = RAZE_MEMO.get(key.toString());
		if (memo != null) return new java.util.LinkedHashSet<String>(memo);
		boolean anyGarrisoned = anyTargetGarrisoned(ThreatIntel.observerOf(faction), targets);
		int difficulty = siegeDifficulty(base, faction, targets, anyGarrisoned);
		boolean heavyAssault = siegeHeavyAssault(faction, targets);
		// the siege's reserve: the base's fuel and, pooled, its donors'
		java.util.List<MarketAPI> donors = siegeDonors(base, faction, system);
		java.util.List<MarketAPI> pool = ThreatIncConfig.siegePoolProvisions() ? donors : new ArrayList<MarketAPI>();
		float pooled = siegePooled(base, pool, com.fs.starfarer.api.impl.campaign.ids.Commodities.FUEL);
		float fuelPrice = basePrice(com.fs.starfarer.api.impl.campaign.ids.Commodities.FUEL);
		float marinePrice = basePrice(com.fs.starfarer.api.impl.campaign.ids.Commodities.MARINES);
		float armsPrice = basePrice(com.fs.starfarer.api.impl.campaign.ids.Commodities.HAND_WEAPONS);
		// the marines and armaments the landings already decided on take: a hive
		// is saturated only where its landing is beyond what is left (2026-10-01).
		// Read as the launch reads them (siegeCanPay): the marine pool, the Path's
		// zealots with the marines
		java.util.List<MarketAPI> marinePool = ThreatIncConfig.siegePoolMarines() ? donors
				: new ArrayList<MarketAPI>();
		float marinesLeft = siegePooled(base, marinePool, com.fs.starfarer.api.impl.campaign.ids.Commodities.MARINES)
				+ donorsPooled(base, zealotDonors(faction, base, system),
						com.fs.starfarer.api.impl.campaign.ids.Commodities.MARINES);
		float armsLeft = siegePooled(base, marinePool, com.fs.starfarer.api.impl.campaign.ids.Commodities.HAND_WEAPONS);
		float minLanding = minMarinesFraction(faction);
		// the razing fuel of the worlds already razed, set aside whole
		float setAside = 0f;
		float arrival = razeArrivalDays(base, system);
		for (MarketAPI target : targets) {
			if (target == null) continue;
			boolean hive = !ThreatRazing.razes(target);
			// a front of our own there: finish it by saturation whatever the
			// landing would cost - razing is faster than the push (2026-09-28);
			// anyone else's front stands on it, not ours to raze. A hive is never
			// saturated under a front: saturation cannot finish it, the front can
			boolean ours = false;
			ThreatGroundFronts.GroundFront ownFront = null;
			if (ThreatGroundFronts.hasFront(target)) {
				ThreatGroundFronts.GroundFront front = ThreatGroundFronts.getFront(target.getId());
				if (hive || front == null || !faction.getId().equals(ThreatGroundFronts.ownerOf(front))) continue;
				ours = true;
				ownFront = front;
			}
			float marines = siegeRaidStrNeeded(java.util.Collections.singletonList(target), ThreatIntel.observerOf(faction));
			float arms = ThreatGroundFronts.landingSupply(marines, ThreatIncConfig.npcFrontSupplyDays());
			if (hive) {
				// SATURATE OR LAND (2026-10-01, user's call): saturation takes
				// nothing off a hive (ThreatRazing.razes) - it wears every structure a
				// day at a time, raises the unrest and halts the growth - and troops
				// take it. Land wherever the marines left cover the landing the launch
				// would commit; saturate a world still producing when they do not, its
				// flotilla outlasting the guns and the reserve holding the fuel of a
				// stay to the commander's stop (razingFuel). The landing is weighed
				// first: it is the answer most of the time, and every base weighs
				// every hive each pass (review, 2026-10-01)
				float held = marinesLeft;
				if (marines > 0f && marinesLeft >= marines * minLanding && armsLeft >= arms * minLanding) {
					marinesLeft = Math.max(0f, marinesLeft - marines);
					armsLeft = Math.max(0f, armsLeft - arms);
					continue;
				}
				// AN ATTACK TAKES WHAT IT HAS (the user, 2026-10-26): a hive beyond the marines left is not saturated
				// in their place - the attack sails with the marines pooled and the ordnance to raze what they cannot
				// cover (launchSiegeExpedition's short landing), and lands once the bombardment has done its part
				if (ThreatIncConfig.npcAttackTakesWhatItHas()) {
					marinesLeft = Math.max(0f, marinesLeft - marines);
					armsLeft = Math.max(0f, armsLeft - arms);
					ThreatIncConfig.logOnChange("raze:" + base.getId() + ":" + target.getId(), "takes",
							"Saturate or siege of " + target.getName() + " (size " + target.getSize() + ") from "
							+ base.getName() + ": sieges - the attack takes the " + Misc.getWithDGS(Math.round(Math.min(held, marines)))
							+ " marines it has of the " + Misc.getWithDGS(Math.round(marines)) + " the landing wants and razes the rest");
					continue;
				}
				String verdict;
				String flotilla = "";
				float fuel = 0f;
				if (!producing(target)) {
					verdict = "sieges - nothing standing worth saturating";
				} else {
					java.util.Set<String> with = new java.util.LinkedHashSet<String>(raze);
					with.add(target.getId());
					float survives = razeFleetPoints(razeTargets(targets, with), faction.getId());
					java.util.List<Integer> sizes = siegeFleetSizes(difficulty, anyGarrisoned, heavyAssault, targets,
							new ArrayList<MarketAPI>(), 0f, siegeFleetGoal(faction, targets, with));
					float fp = ThreatAidCapacity.expeditionPoints(sizes);
					// the flotilla holds the orbit; its bombing squadron saturates
					float[] plan = ThreatGroundFronts.squadronPlan(target, fp, Float.MAX_VALUE,
							fp * ThreatGroundFronts.GROUP_ABORT_FRACTION, faction.getId());
					fuel = plan[1];
					float spare = pooled - expeditionPassage(base, system, sizes) - setAside;
					if (fp < survives) {
						verdict = "sieges - the guns would break a saturating flotilla";
					} else if (fuel > spare) {
						verdict = "sieges - short of fuel to saturate it";
					} else {
						verdict = "saturates - the landing is beyond its marines";
					}
					flotilla = " for " + (int) plan[0] + " d, " + (int) plan[5] + " of " + (int) fp
							+ " FP bombing, down " + (int) plan[4] + " d ("
							+ (survives < Float.MAX_VALUE ? "outlasts the guns from " + (int) Math.ceil(survives) + " FP"
									: "no flotilla outlasts the guns")
							+ ", " + (spare >= 0f ? Misc.getWithDGS(Math.round(spare)) + " fuel to spare"
									: Misc.getWithDGS(Math.round(-spare)) + " fuel short of the passage") + ")";
				}
				if (verdict.startsWith("saturates")) {
					raze.add(target.getId());
					setAside += fuel;
				} else {
					marinesLeft = Math.max(0f, marinesLeft - marines);
					armsLeft = Math.max(0f, armsLeft - arms);
				}
				ThreatIncConfig.logOnChange("raze:" + base.getId() + ":" + target.getId(), verdict,
						"Saturate or siege of " + target.getName() + " (size " + target.getSize() + ") from "
						+ base.getName() + ": saturating " + Misc.getWithDGS(Math.round(fuel)) + " fuel" + flotilla
						+ ", landing " + Misc.getWithDGS(Math.round(marines)) + " marines of "
						+ Misc.getWithDGS(Math.round(held)) + " held - " + verdict);
				continue;
			}
			int layers = ThreatRazing.enemyLayers(target);
			if (layers <= 0 || ThreatRazing.razeable(target) < layers) continue;
			float fuel = ThreatRazing.fuelToDestroyThrough(target, arrival);
			float razeCost = fuel * fuelPrice;
			float siegeCost = marines * marinePrice + arms * armsPrice;
			// the flotilla if it razed this world after those already razed, and
			// landed nowhere (the least that sails): the orbit's fleets, grown to
			// outlast the guns of every world it razes in turn (siegeFleetGoal)
			java.util.Set<String> with = new java.util.LinkedHashSet<String>(raze);
			with.add(target.getId());
			float survives = razeFleetPoints(razeTargets(targets, with), faction.getId());
			java.util.List<Integer> sizes = siegeFleetSizes(difficulty, anyGarrisoned, heavyAssault, targets,
					new ArrayList<MarketAPI>(), 0f, siegeFleetGoal(faction, targets, with));
			float fp = ThreatAidCapacity.expeditionPoints(sizes);
			// the days that flotilla saturates this world (capped at siegeOrbitDays)
			float days = ThreatGroundFronts.razePlan(target, fp, fuel)[0];
			// its front takes the last stratum before the flotilla could finish
			// the razing: nothing sails to race it (run 6, Beta Vigri I)
			float frontDays = ownFront != null ? ThreatGroundFronts.daysToLastStratum(ownFront, target) : -1f;
			boolean frontFirst = frontDays >= 0f && frontDays <= arrival + Math.max(1f, days);
			// the fuel the siege's reserve holds over that flotilla's passage
			// and the razings already set aside
			float spare = pooled - expeditionPassage(base, system, sizes) - setAside;
			String verdict;
			if (razeCost >= siegeCost && !ours) {
				verdict = "sieges - the landing is cheaper";
			} else if (frontFirst) {
				verdict = "leaves it to its front";
			} else if (fp < survives) {
				verdict = days >= ThreatIncConfig.siegeOrbitDays() - 0.5f
						? "sieges - the razing would outlast the siege"
						: "sieges - the guns would break the flotilla";
			} else if (fuel > spare) {
				verdict = ours ? "reinforces - short of fuel to finish it" : "sieges - short of fuel";
			} else {
				verdict = ours ? "razes - finishing its front" : "razes";
				raze.add(target.getId());
				setAside += fuel;
				spare -= fuel;
			}
			// every pass weighs every target from every base: logged when the verdict changes
			ThreatIncConfig.logOnChange("raze:" + base.getId() + ":" + target.getId(), verdict, "Raze or siege of "
					+ target.getName() + " (size " + target.getSize() + ") from " + base.getName() + ": razing "
					+ Misc.getWithDGS(Math.round(fuel)) + " fuel (" + Misc.getWithDGS(Math.round(razeCost))
					+ " cr, " + (int) days + " d at " + (int) fp + " FP, "
					+ (survives < Float.MAX_VALUE ? "outlasts the guns from " + (int) Math.ceil(survives) + " FP"
							: "no flotilla outlasts the guns")
					+ "), landing "
					+ Misc.getWithDGS(Math.round(marines)) + " marines + " + Misc.getWithDGS(Math.round(arms))
					+ " armaments (" + Misc.getWithDGS(Math.round(siegeCost)) + " cr), "
					+ Misc.getWithDGS(Math.round(Math.max(0f, spare))) + " fuel to spare - " + verdict
					+ (frontFirst ? " (its last stratum falls in " + (int) frontDays + " d, a razing lands in "
							+ (int) (arrival + days) + ")" : ""));
		}
		// the razing must not leave the rest of the siege short: with worlds
		// still to land on, the fleets carrying their landing sail too, and their
		// passage and ordnance come out of the same reserve. A razing that would
		// hold back a siege the reserve could pay for goes back to a siege, the
		// last one decided first - unless besieging it takes more fuel still
		if (!raze.isEmpty() && raze.size() < targets.size()) {
			java.util.List<String> order = new ArrayList<String>(raze);
			float total = siegeFuelTotal(base, faction, system, targets, difficulty, anyGarrisoned, heavyAssault,
					order);
			for (int i = order.size() - 1; i >= 0 && total > pooled; i--) {
				String back = order.get(i);
				MarketAPI world = Global.getSector().getEconomy().getMarket(back);
				// a hive is saturated only where its landing is beyond the marines:
				// sent back to a siege, that landing held the whole siege back on
				// its marines, the cheaper worlds with it (review, 2026-10-01)
				if (world != null && !ThreatRazing.razes(world)) continue;
				java.util.List<String> fewer = new ArrayList<String>(order);
				fewer.remove(i);
				float less = siegeFuelTotal(base, faction, system, targets, difficulty, anyGarrisoned, heavyAssault,
						fewer);
				if (less >= total) break;
				ThreatIncConfig.logQuiet("razeback:" + base.getId() + ":" + back, "Raze or siege of "
						+ (world != null ? world.getName() : back) + " from " + base.getName()
						+ ": sieges - razing it leaves the siege short, " + Misc.getWithDGS(Math.round(total))
						+ " fuel wanted in all, " + Misc.getWithDGS(Math.round(pooled)) + " held");
				order = fewer;
				total = less;
			}
			raze = new java.util.LinkedHashSet<String>(order);
		}
		RAZE_MEMO.put(key.toString(), new java.util.LinkedHashSet<String>(raze));
		return raze;
	}

	/** All the fuel a siege of these worlds razing {@code raze} draws: its flotilla sized for the rest's landing and the razing's guns (siegeFleetGoal), then expeditionFuel. */
	protected static float siegeFuelTotal(MarketAPI base, FactionAPI faction, StarSystemAPI system,
			java.util.List<MarketAPI> targets, int difficulty, boolean anyGarrisoned, boolean heavyAssault,
			java.util.Collection<String> raze) {
		java.util.Set<String> set = new java.util.LinkedHashSet<String>(raze);
		java.util.List<Integer> sizes = siegeFleetSizes(difficulty, anyGarrisoned, heavyAssault, targets,
				landTargets(targets, set), 0f, siegeFleetGoal(faction, targets, set));
		float[] fuel = expeditionFuel(base, system, targets, sizes, set);
		return fuel[0] + fuel[1] + fuel[2];
	}

	/** The worlds of a siege it razes, in the targets' order: the order the expedition razes them in. */
	public static java.util.List<MarketAPI> razeTargets(java.util.List<MarketAPI> targets,
			java.util.Collection<String> raze) {
		java.util.List<MarketAPI> out = new ArrayList<MarketAPI>();
		if (targets == null || raze == null || raze.isEmpty()) return out;
		for (MarketAPI target : targets) {
			if (target != null && raze.contains(target.getId())) out.add(target);
		}
		return out;
	}

	/**
	 * THE fleet points a siege of these worlds sails with at least: what takes
	 * their orbit (siegeOrbitNeeded), what wears the worlds it lands on as far
	 * as its landing was sized on (siegeWearFP) and what razes every world in
	 * {@code raze} and outlasts its guns (razeFleetPoints), whichever is more -
	 * the goal siegeFleetSizes grows the flotilla to, and the fleets an NPC
	 * launch will not trim. Every sizing of a flotilla with a raze set reads it
	 * (siegeSizesFor, razeWorlds, siegeFuelTotal, siegeCanPay, the launch, the
	 * Bombard order), so none can disagree with another. Float.MAX_VALUE when
	 * no flotilla outlasts the guns.
	 */
	public static float siegeFleetGoal(FactionAPI faction, java.util.List<MarketAPI> targets,
			java.util.Collection<String> raze) {
		return siegeFleetGoal(faction, targets, raze, true);
	}

	/** As above; {@code weighOrbit} false leaves the orbit's term out (a war council play's siege: the gates that read the swarm do not apply). */
	public static float siegeFleetGoal(FactionAPI faction, java.util.List<MarketAPI> targets,
			java.util.Collection<String> raze, boolean weighOrbit) {
		return siegeFleetGoal(faction, targets, raze, weighOrbit, 0f);
	}

	/** As above at a saturation days-down goal ({@code downGoal}, razeFleetPoints; 0: the commander's stop). */
	public static float siegeFleetGoal(FactionAPI faction, java.util.List<MarketAPI> targets,
			java.util.Collection<String> raze, boolean weighOrbit, float downGoal) {
		java.util.Set<String> razed = raze != null ? new java.util.HashSet<String>(raze) : null;
		float goal = Math.max(weighOrbit ? siegeOrbitNeeded(faction, targets) : 0f,
				siegeWearFP(landTargets(targets, razed)));
		if (raze == null || raze.isEmpty()) return goal;
		return Math.max(goal, razeFleetPoints(razeTargets(targets, raze), faction != null ? faction.getId() : null,
				downGoal));
	}

	/** World ids in razing order -> {@link #razeFleetPoints}, for the clock instant in razeFPMemoStamp; not saved. */
	private static final java.util.Map<String, Float> RAZE_FP_MEMO = new java.util.HashMap<String, Float>();
	private static long razeFPMemoStamp = Long.MIN_VALUE;

	/**
	 * The least fleet points that raze these worlds in turn and outlast their
	 * guns (docs/suppression-balance.md v2 sections 4 and 8): with each world's
	 * razing fuel aboard (ThreatRazing.fuelToDestroyThrough), the flotilla
	 * finishes every one within siegeOrbitDays (ThreatGroundFronts.razePlan) and
	 * never falls below vanilla's abort line, GROUP_ABORT_FRACTION of what set
	 * out, the losses over one world carried to the next (razeRun). The guns
	 * fire at their own rate whatever the fleet, so a fleet too small is sunk
	 * before the fuel is poured - 200 FP over a size-4 hive's Heavy Batteries
	 * lasts about five days - and one this size loses about two thirds of
	 * itself doing it. Found by bisection, as siegeRaidStrNeeded is; the
	 * flotilla rounds it up in whole fleets (siegeFleetSizes). The search is
	 * open-ended (2026-09-29: it stopped at siegeMaxFleets fleets of the top
	 * difficulty): the ceiling doubles from one top fleet until it razes them
	 * all. Float.MAX_VALUE when not even more than anyone could pay for does
	 * (sectorPayableFP); 0 with nothing to raze. Memoised per clock instant.
	 */
	public static float razeFleetPoints(java.util.List<MarketAPI> worlds, String factionId) {
		return razeFleetPoints(worlds, factionId, 0f);
	}

	/** As above to a saturation days-down goal ({@code downGoal}, ThreatGroundFronts.razePlan; 0: the commander's stop). */
	public static float razeFleetPoints(java.util.List<MarketAPI> worlds, String factionId, float downGoal) {
		if (worlds == null || worlds.isEmpty()) return 0f;
		long now = Global.getSector().getClock().getTimestamp();
		if (now != razeFPMemoStamp) {
			RAZE_FP_MEMO.clear();
			razeFPMemoStamp = now;
		}
		StringBuilder key = new StringBuilder(factionId != null ? factionId : "-").append('@')
				.append((int) downGoal).append(':');
		for (MarketAPI world : worlds) key.append(world != null ? world.getId() : "-").append('|');
		Float memo = RAZE_FP_MEMO.get(key.toString());
		if (memo != null) return memo;
		// what anyone could pay for, and never past what siegeFleetSizes would
		// build: a need its sanity stop reads as "cannot be done" is Float.MAX_VALUE
		// here too (2026-09-29 review: with supplies free the search ran 64
		// doublings to a need of ~10^22 FP, and the sizing clamped it to a
		// 100,000-fleet list). The smallest fleet the sizing adds is difficulty 6
		float payable = Math.min(sectorPayableFP(),
				(float) SIEGE_FLEETS_SANITY * 6 * FP_PER_RESPONSE_DIFFICULTY);
		float hi = VANILLA_MAX_DIFFICULTY * FP_PER_RESPONSE_DIFFICULTY;
		boolean razes = razesAll(worlds, hi, factionId, downGoal);
		// the guard only stops a runaway search (2^64 top fleets); the payable
		// ceiling is what ends it (under 17 doublings)
		for (int i = 0; !razes && hi < payable && i < 64; i++) {
			hi *= 2f;
			razes = razesAll(worlds, hi, factionId, downGoal);
			if (i == 63 && !razes) {
				ThreatIncConfig.log("Raze sizing hit the search guard at " + (long) hi + " FP");
			}
		}
		float need = Float.MAX_VALUE;
		if (razes) {
			// more fleet points only ever help: the guns fire at their own
			// rate, and a bigger fleet pours faster and silences them sooner
			float lo = hi > VANILLA_MAX_DIFFICULTY * FP_PER_RESPONSE_DIFFICULTY ? hi / 2f : 0f;
			for (int i = 0; i < 64 && hi - lo > 1f; i++) {
				float mid = (lo + hi) / 2f;
				if (razesAll(worlds, mid, factionId, downGoal)) {
					hi = mid;
				} else {
					lo = mid;
				}
			}
			// more than anyone could pay for is no flotilla at all
			if (hi <= payable) need = hi;
		}
		RAZE_FP_MEMO.put(key.toString(), need);
		return need;
	}

	/** Whether a flotilla of fp razes every one of these worlds in turn, each with its own razing fuel aboard, above the abort line throughout (razeRun). */
	protected static boolean razesAll(java.util.List<MarketAPI> worlds, float fp, String factionId, float downGoal) {
		for (float[] world : razeRun(worlds, fp, -1f, factionId, downGoal)) {
			if (world[3] < 1f) return false;
		}
		return true;
	}

	/**
	 * The razing of these worlds in turn by one flotilla of fp fleet points, as
	 * its expedition flies it: ThreatGroundFronts.squadronPlan a world at a
	 * time, each on the fleet points and the fuel the last one left, a hive
	 * saturated by the squadron {@code factionId}'s commander sends in. Per
	 * world {days, fuel spent, fleet points lost, 1 when razed, 1 when reached,
	 * fuel aboard on arrival, the days its least-worn structure is then down
	 * for, the fleet points that bombed it}.
	 * {@code fuel} is what it carries for all of them; negative,
	 * each world has its own razing fuel aboard - the sizing's case. The losses
	 * run against one abort line, GROUP_ABORT_FRACTION of what set out: a world
	 * finished only below it is not razed, and once the guns have turned the
	 * fleets for home they reach nothing more. A razing that runs out of days
	 * moves on to the next world, as the expedition's stage does. A hive is
	 * saturated, not razed (ThreatRazing.razes): "razed" is its saturation run
	 * to the commander's stop, and in the sizing's case it has the fuel that
	 * stay burns aboard.
	 */
	public static float[][] razeRun(java.util.List<MarketAPI> worlds, float fp, float fuel, String factionId) {
		return razeRun(worlds, fp, fuel, factionId, 0f);
	}

	/** As above to a saturation days-down goal ({@code downGoal}, ThreatGroundFronts.razePlan; 0: the commander's stop): a hive is done with at the goal. */
	public static float[][] razeRun(java.util.List<MarketAPI> worlds, float fp, float fuel, String factionId,
			float downGoal) {
		float[][] out = new float[worlds.size()][8];
		float start = Math.max(0f, fp);
		float floor = start * ThreatGroundFronts.GROUP_ABORT_FRACTION;
		float budget = ThreatIncConfig.siegeOrbitDays();
		float fleet = start;
		float left = Math.max(0f, fuel);
		boolean turned = false;
		for (int i = 0; i < worlds.size(); i++) {
			MarketAPI world = worlds.get(i);
			if (world == null || turned || fleet <= 0f || fleet < floor) continue;
			float aboard = fuel >= 0f ? left
					: ThreatRazing.razes(world) ? ThreatRazing.fuelToDestroyThrough(world) : Float.MAX_VALUE;
			float[] plan = ThreatGroundFronts.squadronPlan(world, fleet, aboard, floor, factionId, downGoal);
			// a hive's stay with no limit on its fuel burnt what the stay took
			if (aboard == Float.MAX_VALUE) aboard = plan[1];
			boolean finished = plan[3] >= 1f;
			out[i][0] = plan[0];
			out[i][1] = plan[1];
			out[i][2] = fleet - plan[2];
			out[i][3] = finished && plan[2] >= floor ? 1f : 0f;
			out[i][4] = 1f;
			out[i][5] = aboard;
			out[i][6] = plan[4];
			out[i][7] = plan[5];
			// stopped short with days and fuel left: the guns stopped it, and
			// the expedition turns for home
			if (!finished && plan[0] < budget - 0.5f && aboard - plan[1] >= 1f) turned = true;
			if (plan[2] < floor) turned = true;
			fleet = plan[2];
			if (fuel >= 0f) left = Math.max(0f, left - plan[1]);
		}
		return out;
	}

	/**
	 * The fuel a razing of this world takes with fp over it: a colony's whole
	 * bar (ThreatRazing.fuelToDestroyThrough, priced at {@code arrivalDays}),
	 * or over a hive, which has no bar, what the bombing squadron
	 * {@code factionId}'s commander sends in burns to the stop
	 * (ThreatGroundFronts.squadronPlan).
	 */
	public static float razingFuel(MarketAPI target, float fp, float arrivalDays, String factionId) {
		return razingFuel(target, fp, arrivalDays, factionId, 0f);
	}

	/** As above to a saturation days-down goal ({@code downGoal}; 0: the commander's stop). */
	public static float razingFuel(MarketAPI target, float fp, float arrivalDays, String factionId, float downGoal) {
		if (target == null) return 0f;
		if (ThreatRazing.razes(target)) return ThreatRazing.fuelToDestroyThrough(target, arrivalDays);
		return ThreatGroundFronts.squadronPlan(target, fp, Float.MAX_VALUE,
				fp * ThreatGroundFronts.GROUP_ABORT_FRACTION, factionId, downGoal)[1];
	}

	/**
	 * The saturation days-down goal of the board's Bombard order at its Force tier (the
	 * user, 2026-10-24: tiers sized for outcomes): Min bombardTierMinDays of disruption on
	 * the least-worn structure, Med bombardTierMedDays, Max the commander's stop (0).
	 */
	public static float bombardGoalDays(int tier) {
		return 0f; // retired with the Bombard order (phase D): the commander's stop
	}

	/** Whether a hive world still makes something saturation would stop: a forge, a fuel plant or its Fabrication Core in working order. */
	public static boolean producing(MarketAPI market) {
		if (market == null) return false;
		for (Industry ind : market.getIndustries()) {
			if (ind == null || ind.isDisrupted() || !ind.isFunctional()) continue;
			String id = ind.getId();
			if (com.fs.starfarer.api.impl.campaign.ids.Industries.HEAVYINDUSTRY.equals(id)
					|| com.fs.starfarer.api.impl.campaign.ids.Industries.ORBITALWORKS.equals(id)
					|| com.fs.starfarer.api.impl.campaign.ids.Industries.FUELPROD.equals(id)
					|| ThreatColonyManager.FABRICATION_CORE.equals(id)) {
				return true;
			}
		}
		return false;
	}

	/** A commodity's vanilla base price (credits a unit): what the raze task weighs a razing against a landing by. */
	protected static float basePrice(String commodityId) {
		com.fs.starfarer.api.campaign.econ.CommoditySpecAPI spec = Global.getSettings().getCommoditySpec(commodityId);
		return spec != null ? spec.getBasePrice() : 0f;
	}

	/** The worlds' names for a notice: one in its owner's colour, several joined. */
	protected static ThreatNotice.Hl worldNames(java.util.List<MarketAPI> worlds) {
		if (worlds.size() == 1) return ThreatNotice.market(worlds.get(0));
		java.util.List<String> names = new ArrayList<String>();
		for (MarketAPI world : worlds) names.add(world.getName());
		return ThreatNotice.hl(Misc.getAndJoined(names));
	}

	/**
	 * What the board's Siege button would launch from this base against this
	 * system, by the same path ThreatFactionView.executeOrder takes: the
	 * targets, a difficulty sized to the job, the flotilla trimmed to a
	 * player base's free capacity, and that flotilla's draw in
	 * ThreatReserves.COMMODITIES order. All zeros with nothing to besiege.
	 */
	public static float[] siegeWants(MarketAPI base, FactionAPI faction, StarSystemAPI system) {
		java.util.List<MarketAPI> targets = siegeTargets(base, faction, system);
		if (base == null || faction == null || targets.isEmpty()) return new float[] {0f, 0f, 0f, 0f};
		return expeditionWants(base, system, targets, siegeSizesFor(base, faction, targets, 0f),
				razeWorlds(base, faction, system, targets));
	}

	/**
	 * The flotilla the board's Siege button would sail from this base
	 * against this system: sized to the job, trimmed to a player base's free
	 * points (ThreatAidCapacity.fitExpedition). Empty with nothing to besiege.
	 */
	public static java.util.List<Integer> siegeSizes(MarketAPI base, FactionAPI faction,
			StarSystemAPI system) {
		return siegeSizes(base, faction, system, 0f);
	}

	/**
	 * As {@link #siegeSizes(MarketAPI, FactionAPI, StarSystemAPI)}, sized to land
	 * at least {@code marineGoal} (0 = the need) before the free-points trim.
	 * THE sizing of a siege from a base: the NPC launch (tryPurgeBombardments),
	 * the hunting gate (hasSiegeableHive), the convoy planner (ThreatConvoys.stagingTargets)
	 * and the board's quotes all read it, so none can disagree with another.
	 */
	public static java.util.List<Integer> siegeSizes(MarketAPI base, FactionAPI faction,
			StarSystemAPI system, float marineGoal) {
		return siegeSizesFor(base, faction, siegeTargets(base, faction, system), marineGoal);
	}

	/**
	 * As {@link #siegeSizes(MarketAPI, FactionAPI, StarSystemAPI, float)}, against
	 * these worlds - its landing sized for the worlds it lands on, and its
	 * fleet points for the orbit and the guns of those it razes (razeWorlds,
	 * siegeFleetGoal).
	 */
	public static java.util.List<Integer> siegeSizesFor(MarketAPI base, FactionAPI faction,
			java.util.List<MarketAPI> targets, float marineGoal) {
		return siegeSizesFor(base, faction, targets, marineGoal, null);
	}

	/**
	 * As above, razing the worlds in {@code razeGiven} rather than those the
	 * faction's navy would pick (razeWorlds; null: the navy's) - a war council
	 * play's saturation expedition (ThreatPlays.saturate). THE sizing of every
	 * NPC siege: the planner's (launchPlanned) and, since 2026-10-02 (the
	 * user's decision), a play's too - the swarms the faction's report shows
	 * over the strongest world it takes x npcSiegeOrbitMargin (siegeFleetGoal,
	 * siegeOrbitNeeded), the landing and the guns; never a share of the means.
	 */
	public static java.util.List<Integer> siegeSizesFor(MarketAPI base, FactionAPI faction,
			java.util.List<MarketAPI> targets, float marineGoal, java.util.Set<String> razeGiven) {
		if (base == null || faction == null || targets == null || targets.isEmpty()) return new java.util.ArrayList<Integer>();
		boolean anyGarrisoned = anyTargetGarrisoned(ThreatIntel.observerOf(faction), targets);
		int difficulty = siegeDifficulty(base, faction, targets, anyGarrisoned);
		java.util.Set<String> raze = razeGiven != null ? razeGiven
				: razeWorlds(base, faction, targets.get(0).getStarSystem(), targets);
		java.util.List<Integer> sizes = siegeFleetSizes(difficulty, anyGarrisoned,
				siegeHeavyAssault(faction, targets), targets, landTargets(targets, raze), marineGoal,
				siegeFleetGoal(faction, targets, raze));
		return ThreatAidCapacity.fitExpedition(base, faction, sizes, false);
	}

	/**
	 * Why the board's Siege order would raise nothing now, or null if it
	 * would sail: the gates launchSiegeExpedition applies to the PLAYER's own
	 * sieges (a base must have the free fleet points for the smallest
	 * flotilla, staged task forces included; in war mode it must commit
	 * expeditionMinMarinesFraction of the landing's marines), so the button
	 * greys out instead of the order failing after Confirm. The board orders
	 * only the player's sieges (ThreatFleetOrders.canPlayerOrder); an NPC's
	 * orbit and provisions gates live in the launch alone.
	 */
	public static String siegeBlockReason(MarketAPI base, FactionAPI faction, StarSystemAPI system) {
		return siegeBlockReason(base, faction, system, 0);
	}

	/** As above at the board's Force tier, whose flotilla the fuel and supplies gate prices (playerExpeditionSizes). */
	public static String siegeBlockReason(MarketAPI base, FactionAPI faction, StarSystemAPI system, int tier) {
		return ThreatNotice.text(siegeBlockFacts(base, faction, system, tier));
	}

	/** {@link #siegeBlockReason} one fact per line, the names and figures highlighted: the refusal notice's. */
	public static ThreatNotice.Reason siegeBlockFacts(MarketAPI base, FactionAPI faction, StarSystemAPI system) {
		return siegeBlockFacts(base, faction, system, 0);
	}

	/** As above at the board's Force tier: the provisions gate prices the tier's flotilla (the user, 2026-10-11 20:10: a Max siege quoting 9,626 supplies of Haven's 7,423 was clickable). */
	public static ThreatNotice.Reason siegeBlockFacts(MarketAPI base, FactionAPI faction, StarSystemAPI system, int tier) {
		if (base == null) {
			return ThreatNotice.Reason.of(faction != null && faction.isPlayerFaction()
					? "No military colony of yours has a Waystation" : "No base in reach");
		}
		if (system == null || collectSiegeTargets(system).isEmpty()) {
			return ThreatNotice.Reason.of("Nothing there to besiege yet");
		}
		if (faction == null) return null;
		if (faction.isPlayerFaction() && ThreatAidCapacity.enabled()) {
			float points = ThreatAidCapacity.expeditionPoints(siegeSizes(base, faction, system));
			float free = ThreatAidCapacity.freeFP(base);
			if (points > free) {
				return ThreatNotice.Reason.of("%s has %s fleet points free", ThreatNotice.market(base),
						(int) Math.max(0f, free))
						.line("The smallest expedition needs %s", (int) Math.ceil(points));
			}
		}
		if (!ThreatWarState.isAtWar(faction)) return null;
		float[] wants = siegeWants(base, faction, system);
		float have = ThreatReserves.available(base,
				com.fs.starfarer.api.impl.campaign.ids.Commodities.MARINES);
		float min = wants[0] * minMarinesFraction(faction);
		if (wants[0] > 0f && have < min) {
			return ThreatNotice.Reason.of("%s can commit %s marines", ThreatNotice.market(base),
					Misc.getWithDGS((int) have))
					.line("The landing needs at least %s of the %s it wants",
							Misc.getWithDGS((int) Math.ceil(min)), Misc.getWithDGS((int) wants[0]));
		}
		// the tier is the outcome (siegeTierMarines; the user, 2026-10-24): Med and Max land what the
		// outcome takes or are refused with the figure
		java.util.List<MarketAPI> tierTargets = collectSiegeTargets(system);
		float goal = tier > 0 ? siegeTierMarines(tierTargets, tier) : 0f;
		if (tier > 0 && have < goal - 0.5f) {
			return ThreatNotice.Reason.of("%s can commit %s marines", ThreatNotice.market(base),
					Misc.getWithDGS((int) have))
					.line("To " + siegeTierOutcome(tier) + " takes %s", Misc.getWithDGS((int) Math.ceil(goal)));
		}
		// the player's expedition sails fuelled and supplied or not at all (the user, 2026-10-11: "needs
		// to say exactly how many supplies fuel etc is required, and of course if not enough then button
		// is greyed out"); an NPC siege keeps its own provisions gate (expeditionMinProvisionsFraction)
		if (faction.isPlayerFaction()) {
			float[] takes = expeditionWants(base, system, tierTargets,
					playerExpeditionSizes(base, faction, siegeSizes(base, faction, system, goal), 0, null));
			float fuelHave = ThreatReserves.available(base, com.fs.starfarer.api.impl.campaign.ids.Commodities.FUEL);
			float suppliesHave = ThreatReserves.available(base, com.fs.starfarer.api.impl.campaign.ids.Commodities.SUPPLIES);
			if (fuelHave < takes[2] - 0.5f || suppliesHave < takes[3] - 0.5f) {
				return ThreatNotice.Reason.of("%s has %s fuel and %s supplies", ThreatNotice.market(base),
						Misc.getWithDGS((int) fuelHave), Misc.getWithDGS((int) suppliesHave))
						.line("The expedition takes %s fuel and %s supplies", Misc.getWithDGS((int) Math.ceil(takes[2])),
								Misc.getWithDGS((int) Math.ceil(takes[3])));
			}
		}
		return null;
	}

	// ------------------------------------------------------------------
	// the player's Bombard order (docs/suppression-balance.md v2 section 9)
	// ------------------------------------------------------------------

	/**
	 * The worlds the board's Bombard order saturates in this system: every hive
	 * with a structure for it to fall on - a hive has no bar
	 * (ThreatRazing.razes), so the order presses it to the commander's stop -
	 * bar one a ground front stands on: saturation over a front is the
	 * in-person menu's, which pays danger close.
	 */
	public static java.util.List<MarketAPI> bombardTargets(StarSystemAPI system) {
		java.util.List<MarketAPI> out = new ArrayList<MarketAPI>();
		if (system == null) return out;
		for (MarketAPI target : collectSiegeTargets(system)) {
			if (ThreatGroundFronts.hasFront(target)) continue;
			if (ThreatRazing.razes(target) ? ThreatRazing.razeable(target) <= 0
					: ThreatGroundFronts.saturationTargets(target).isEmpty()) continue;
			out.add(target);
		}
		return out;
	}

	/** The worlds' ids in order: the raze set of an expedition that razes every one of them. */
	public static java.util.Set<String> idsOf(java.util.List<MarketAPI> worlds) {
		java.util.Set<String> ids = new java.util.LinkedHashSet<String>();
		for (MarketAPI world : worlds) {
			if (world != null) ids.add(world.getId());
		}
		return ids;
	}

	/**
	 * The flotilla the board's Bombard order asks for against these worlds: a
	 * siege's (siegeFleetSizes) with no landing, grown to raze every one and
	 * outlast its guns (siegeFleetGoal). The launch fits it to the base's free
	 * points (ThreatAidCapacity.fitExpedition), as it does a Siege's.
	 */
	public static java.util.List<Integer> bombardFleetSizes(MarketAPI base, FactionAPI faction,
			java.util.List<MarketAPI> targets) {
		return bombardFleetSizes(base, faction, targets, 0f);
	}

	/** As above to a saturation days-down goal ({@code downGoal}, bombardGoalDays; 0: the commander's stop): the flotilla that gets every world there and outlasts its guns. */
	public static java.util.List<Integer> bombardFleetSizes(MarketAPI base, FactionAPI faction,
			java.util.List<MarketAPI> targets, float downGoal) {
		if (targets == null || targets.isEmpty()) return new ArrayList<Integer>();
		boolean anyGarrisoned = anyTargetGarrisoned(ThreatIntel.observerOf(faction), targets);
		return siegeFleetSizes(siegeDifficulty(base, faction, targets, anyGarrisoned), anyGarrisoned,
				siegeHeavyAssault(faction, targets), targets, new ArrayList<MarketAPI>(), 0f,
				siegeFleetGoal(faction, targets, idsOf(targets), true, downGoal));
	}

	/** As {@link #bombardFleetSizes}, fitted to the base's free points without a log line: the board's quotes. */
	public static java.util.List<Integer> bombardSizes(MarketAPI base, FactionAPI faction,
			java.util.List<MarketAPI> targets) {
		return bombardSizes(base, faction, targets, 0f);
	}

	/** As above to a saturation days-down goal ({@code downGoal}; 0: the commander's stop). */
	public static java.util.List<Integer> bombardSizes(MarketAPI base, FactionAPI faction,
			java.util.List<MarketAPI> targets, float downGoal) {
		if (base == null || faction == null) return new ArrayList<Integer>();
		return ThreatAidCapacity.fitExpedition(base, faction, bombardFleetSizes(base, faction, targets, downGoal), false);
	}

	/**
	 * The fuel an expedition of these fleets would carry, drawn as the launch
	 * draws the player's - from the base's own reserve, the passage first, then
	 * the razing, then the ordnance: {passage, ordnance carried, ordnance
	 * wanted, razing carried, razing wanted, drawn in all, the reserve it is
	 * drawn from}.
	 */
	public static float[] expeditionFuelCarried(MarketAPI base, StarSystemAPI system,
			java.util.List<MarketAPI> targets, java.util.List<Integer> sizes, java.util.Set<String> raze) {
		return expeditionFuelCarried(base, system, targets, sizes, raze, 0f);
	}

	/** As above to a saturation days-down goal ({@code downGoal}; 0: the commander's stop). */
	public static float[] expeditionFuelCarried(MarketAPI base, StarSystemAPI system,
			java.util.List<MarketAPI> targets, java.util.List<Integer> sizes, java.util.Set<String> raze,
			float downGoal) {
		float[] want = expeditionFuel(base, system, targets, sizes, raze, 0f, downGoal);
		float have = ThreatReserves.available(base, com.fs.starfarer.api.impl.campaign.ids.Commodities.FUEL);
		float drawn = Math.min(have, want[0] + want[1] + want[2]);
		float passage = Math.min(drawn, want[0]);
		float razing = Math.min(drawn - passage, want[2]);
		return new float[] {passage, drawn - passage - razing, want[1], razing, want[2], drawn, have};
	}

	// ------------------------------------------------------------------
	// THE ATTACK ORDER (phase D, docs/strata-are-the-threat.md 8): one order on a hive row, sized by
	// three ladders to the staging colony's own stock - Fleet (one fleet / half the hulls free /
	// all), Fuel (the passage / half the fuel above the floor / all), Marines (none / half the pool /
	// all, clipped to what the fleets carry). At the target the expedition holds the orbit, razes a
	// stratum a fleet point a day for the fuel past the passage while nothing of the swarm stands,
	// and lands its marines under the landing gate as built (ThreatPurgeFGI).
	// ------------------------------------------------------------------

	/**
	 * What an Attack from a colony against a system would sail with at the ledger's levers (the user,
	 * 2026-10-31 evening: "it shouldnt use the deployed fleet should deploy from selected colony").
	 */
	public static class Attack {
		/** The colony the fleet is built at and sails from: the ledger's Colony toggle (ThreatFactionView.attackSource). */
		public MarketAPI base;
		public StarSystemAPI system;
		public java.util.List<MarketAPI> targets = new ArrayList<MarketAPI>();
		/** The largest hive there: what the prompt's strata figures name. */
		public MarketAPI target;
		public java.util.List<Integer> sizes = new ArrayList<Integer>();
		/** Whole-fleet points built: the Fleet lever's pick of the colony's free hulls (ThreatAid.forcePoints - one fleet / half / all); 0 under ThreatIncConfig.forceMinFP. */
		public float points;
		/** The colony's own free hulls, whole-fleet points (ThreatAidCapacity.ownFreeFP). */
		public float free;
		/** The fleets it sails as, whole-fleet points each (ThreatAid.forceFleetSizes: 2,400s, a 1,200, the rest). */
		public java.util.List<Float> fleetPoints = new ArrayList<Float>();
		/** The Fleet lever's tier. */
		public int tier;
		/** Fuel and supplies the colony holds above its floor (ThreatReserves.available): what the load may draw on. */
		public float fuelHave, suppliesHave;
		/** The passage's fuel, the fuel loaded, the fuel past the passage and the strata it razes. */
		public float passage, fuel, razeFuel, strata;
		/** Days of bombardment the fuel buys at the flotilla's rate. */
		public float days;
		/** The marines loaded, the colony's pool and what the fleet could carry. */
		public float marines, marinesHave, lift;
		/** Heavy armaments and supplies loaded, and the supplies the expedition's deposit and hold take (expeditionWants) - the least the Supplies lever loads. */
		public float arms, supplies, suppliesWant;
		/** Days of passage at the board's estimated speed. */
		public float passageDays;
		/** Days the attack stays in the system in all (the ledger's Days lever, ThreatIncConfig.attackTermDays). */
		public float term;
		/** The colonies table's levers the load is sized at (ThreatIncursionIntel.colonyLevers). */
		public int[] levers;
	}

	/**
	 * The Attack's own gate: null when it would sail, else why not - a colony to build at
	 * (ThreatFactionView.attackSource), a target, the smallest fleet within the colony's free hulls,
	 * the passage's fuel and the expedition's supplies within what the colony holds above its floor
	 * (the levers' share, floored at those two figures; {@link #attackPlan}).
	 */
	public static ThreatNotice.Reason attackBlockFacts(MarketAPI base, FactionAPI faction, StarSystemAPI system,
			int fleetTier, int daysTier, int[] levers) {
		if (base == null) return ThreatNotice.Reason.of("No colony of yours to attack from");
		if (system == null || collectSiegeTargets(system).isEmpty()) {
			return ThreatNotice.Reason.of("Nothing there to attack yet");
		}
		if (faction == null) return null;
		Attack a = attackPlan(base, faction, system, fleetTier, daysTier, levers);
		if (a.sizes.isEmpty() || a.points <= 0f) {
			return ThreatNotice.Reason.of("%s has %s fleet points free", ThreatNotice.market(base),
					Misc.getWithDGS((int) a.free))
					.line("An attack needs at least %s", Misc.getWithDGS((int) Math.ceil(ThreatIncConfig.forceMinFP())));
		}
		// the colony's stock above its floor against the figures (the user, 2026-10-31 evening, "Haven has 0 supplies
		// for it": the lever's share of the spare was shown, not what Haven held)
		if (a.fuel < a.passage - 0.5f) {
			return ThreatNotice.Reason.of("%s has %s fuel above its floor", ThreatNotice.market(base),
					Misc.getWithDGS((int) a.fuelHave))
					.line("The passage takes %s", Misc.getWithDGS((int) Math.ceil(a.passage)));
		}
		if (a.supplies < a.suppliesWant - 0.5f) {
			return ThreatNotice.Reason.of("%s has %s supplies above its floor", ThreatNotice.market(base),
					Misc.getWithDGS((int) a.suppliesHave))
					.line("The attack takes %s for %s days", Misc.getWithDGS((int) Math.ceil(a.suppliesWant)),
							"" + (int) a.term);
		}
		return null;
	}

	/** {@link #attackBlockFacts} as one string for a button's disabled tooltip. */
	public static String attackBlockReason(MarketAPI base, FactionAPI faction, StarSystemAPI system, int fleetTier,
			int daysTier, int[] levers) {
		return ThreatNotice.text(attackBlockFacts(base, faction, system, fleetTier, daysTier, levers));
	}

	/**
	 * The Attack from the colony at the ledger's levers (2026-10-31 evening, the user: "it shouldnt use the
	 * deployed fleet should deploy from selected colony"; the deployed fleet sailed whole from 2026-10-29 to
	 * then, three ladders out of the base's reserve before that). NEW fleets are built at the colony from its
	 * own free hulls at the Fleet lever's pick, as the Defend's (ThreatAid.forcePoints: one fleet / half the
	 * hulls free / all of them, as fleets of fleetMaxFP, a half-fleet and the rest - forceFleetSizes; under
	 * forceMinFP none). NOTHING IS SIZED (the user, 2026-10-31 evening: "we dont size we deploy what we have
	 * its up to the player"; a swarm-matching tier and a siege-need tier each lasted an hour that evening).
	 * They are loaded at the colonies table's levers exactly as a Deploy is (ThreatDeploy.plan:
	 * each good the lever's share of what the colony spares), the fuel never under the passage and the
	 * supplies never under what the expedition takes while the colony holds them above its floor. The
	 * {@code daysTier} is the term it stays in the system in all (ThreatIncConfig.attackTermDays).
	 */
	public static Attack attackPlan(MarketAPI base, FactionAPI faction, StarSystemAPI system, int fleetTier, int daysTier,
			int[] levers) {
		Attack a = new Attack();
		a.base = base;
		a.system = system;
		a.term = ThreatIncConfig.attackTermDays(daysTier);
		a.levers = levers != null && levers.length >= 4 ? levers : new int[] { 1, 1, 1, 1, 1, 1 };
		if (base == null || faction == null || system == null) return a;
		a.targets = collectSiegeTargets(system);
		for (MarketAPI m : a.targets) {
			if (a.target == null || ThreatStrata.of(m) > ThreatStrata.of(a.target)) a.target = m;
		}
		// THE FLEET IS THE PLAYER'S PICK, NOTHING IS SIZED (the user, 2026-10-31 evening: "there is no sizing ... you
		// deploy everything at the selected colony should be increments of 2.4k and 1.2k fleets if above or if less
		// than 1.2k then whatever there is. min should be 300fp if that doesnt exist then attack not available ...
		// player owns fleet size select"): the Defend's rule (ThreatAid.forcePoints - one fleet / half / all of the
		// colony's own free hulls), sailing as the fleets forceFleetSizes lists
		a.tier = fleetTier;
		a.free = Math.max(0f, ThreatAidCapacity.ownFreeFP(base));
		a.points = ThreatAid.forcePoints(base, true, fleetTier);
		if (a.points > 0f) {
			a.fleetPoints = ThreatAid.forceFleetSizes(a.points);
			for (Float pts : a.fleetPoints) a.sizes.add(stagedSize(pts));
		}
		a.passage = expeditionPassage(base, system, a.sizes);
		// the supplies the expedition takes: its hulls' deposit and the hold for the passage and
		// the siege's months (expeditionWants; every world lands, nothing razed by plan)
		// priced on the Days lever's term, as a Defend's hold is on its (expeditionHold stayDays), not the months of
		// siegeHoldDays: the attack sails home after the term, whatever stands
		a.suppliesWant = a.sizes.isEmpty() ? 0f
				: expeditionWants(base, system, a.targets, a.sizes, new java.util.HashSet<String>(), 0f, 0f, a.term)[3];
		// the load at the colonies table's levers (the Deploy's rule); the fuel and the supplies draw on the colony's
		// stock above its floor up to the passage and the expedition's figure whatever the lever says
		float[] load = new float[4];
		for (int i = 0; i < 4; i++) {
			load[i] = (float) Math.floor(ThreatConvoys.share(a.levers[i]) * ThreatConvoys.handSpare(base, ThreatReserves.COMMODITIES[i]));
		}
		a.fuelHave = ThreatReserves.available(base, com.fs.starfarer.api.impl.campaign.ids.Commodities.FUEL);
		a.suppliesHave = ThreatReserves.available(base, com.fs.starfarer.api.impl.campaign.ids.Commodities.SUPPLIES);
		load[2] = Math.max(load[2], Math.min(a.fuelHave, (float) Math.ceil(a.passage)));
		load[3] = Math.max(load[3], Math.min(a.suppliesHave, (float) Math.ceil(a.suppliesWant)));
		a.marines = load[0];
		a.arms = load[1];
		a.fuel = load[2];
		a.supplies = load[3];
		a.razeFuel = Math.max(0f, a.fuel - a.passage);
		a.strata = ThreatGroundFronts.fuelPerStratum() > 0f ? a.razeFuel / ThreatGroundFronts.fuelPerStratum() : 0f;
		float perDay = ThreatGroundFronts.hiveRazePerDay(a.points);
		a.days = perDay > 0f ? a.strata / perDay : 0f;
		a.marinesHave = ThreatReserves.available(base, com.fs.starfarer.api.impl.campaign.ids.Commodities.MARINES);
		a.lift = siegeRaidStrEstimate(a.sizes);
		float ly = base.getStarSystem() != null
				? Misc.getDistanceLY(base.getStarSystem().getLocation(), system.getLocation()) : 0f;
		a.passageDays = (float) Math.ceil(ly / ThreatWarBoard.EST_LY_PER_DAY);
		return a;
	}

	/**
	 * Sails the Attack: its fleets are built at the colony (ThreatDeploy.build, one a fleet of
	 * Attack.fleetPoints), staged over it for the moment and loaded at the levers (ThreatDeploy.load on
	 * the first; marines and arms its berths and holds could not take go aboard the others; the fuel
	 * topped up to the passage), then the siege expedition sails in attack mode with them and
	 * everything aboard, staying the Days lever's term in all. The plan's figures are re-read from
	 * the fleets as built. Null when refused - fleets built and then refused stand down where they are,
	 * their goods back in the reserve.
	 */
	public static ThreatPurgeFGI launchAttack(Attack a, FactionAPI faction, Random random) {
		if (a == null || a.base == null || a.system == null || a.targets.isEmpty() || a.points <= 0f) return null;
		ThreatBases.Base at = ThreatBases.of(a.base);
		if (at == null) return null;
		String label = "attack on the " + a.system.getNameWithLowercaseType();
		// the fleets are the player's pick (ThreatAid.forceFleetSizes: 2,400s, a 1,200, the rest), each built whole
		java.util.List<Float> plan = a.fleetPoints == null || a.fleetPoints.isEmpty() ? ThreatAid.forceFleetSizes(a.points)
				: a.fleetPoints;
		java.util.List<CampaignFleetAPI> fleets = new ArrayList<CampaignFleetAPI>();
		java.util.List<ThreatFleetOrders.Order> staged = new ArrayList<ThreatFleetOrders.Order>();
		for (Float pts : plan) {
			float[] got = new float[] { 0f };
			CampaignFleetAPI fleet = ThreatDeploy.build(a.base, faction, pts / ThreatAidCapacity.TASK_FORCE_HULL_MULT, null,
					at, label, got);
			if (fleet == null) break;
			// TO THE PROMPT'S POINTS (2026-12-12: four Attacks built 8-9% under it): the build is in combat
			// points at TASK_FORCE_HULL_MULT live points each, and a big fleet's auxiliaries come out nearer
			// 1.10 than 1.2 - so the shortfall is built again into the same fleet until it is within 3%
			for (int more = 0; more < 3; more++) {
				float gap = pts - ThreatAidCapacity.liveFP(fleet);
				if (gap < Math.max(40f, 0.03f * pts)) break;
				float before = ThreatAidCapacity.liveFP(fleet);
				ThreatDeploy.build(a.base, faction, gap / ThreatAidCapacity.TASK_FORCE_HULL_MULT, fleet, at, label, got);
				if (ThreatAidCapacity.liveFP(fleet) <= before) break;
			}
			ThreatFleetOrders.Order order = ThreatFleetOrders.guardOrder(fleet, faction, at, a.base,
					ThreatIncConfig.guardOwnDays(), false);
			order.arrived = true;
			fleets.add(fleet);
			staged.add(order);
		}
		if (fleets.isEmpty()) return null;
		CampaignFleetAPI lead = fleets.get(0);
		// the load at the levers rides the lead (ThreatDeploy.load: the fuel and the hold are figures, the marines and
		// arms within its berths and holds); what they could not take goes aboard the other fleets, to the plan's figure
		float[] back = new float[4];
		float[] now = ThreatDeploy.load(lead, a.base, a.levers, a.suppliesWant, back);
		float marinesShort = Math.max(0f, a.marines - now[0]), armsShort = Math.max(0f, a.arms - now[1]);
		for (int i = 1; i < fleets.size() && (marinesShort >= 1f || armsShort >= 1f); i++) {
			CampaignFleetAPI f = fleets.get(i);
			float m = (float) Math.floor(Math.min(marinesShort, f.getCargo().getFreeCrewSpace()));
			if (m >= 1f) {
				m = (float) Math.floor(ThreatReserves.drawAbove(a.base, com.fs.starfarer.api.impl.campaign.ids.Commodities.MARINES, m));
				if (m >= 1f) {
					f.getCargo().addMarines((int) m);
					marinesShort -= m;
				}
			}
			float w = (float) Math.floor(Math.min(armsShort, f.getCargo().getSpaceLeft()));
			if (w >= 1f) {
				w = (float) Math.floor(ThreatReserves.drawAbove(a.base, com.fs.starfarer.api.impl.campaign.ids.Commodities.HAND_WEAPONS, w));
				if (w >= 1f) {
					f.getCargo().addCommodity(com.fs.starfarer.api.impl.campaign.ids.Commodities.HAND_WEAPONS, w);
					armsShort -= w;
				}
			}
		}
		if (now[2] < a.passage - 0.5f) {
			float more = (float) Math.floor(ThreatReserves.drawAbove(a.base,
					com.fs.starfarer.api.impl.campaign.ids.Commodities.FUEL, a.passage - now[2]));
			if (more > 0f) ThreatReturns.setFuelAboard(lead, now[2] + more);
		}
		// the figures again, from the fleets as built and loaded
		a.sizes.clear();
		a.fleetPoints = new ArrayList<Float>();
		a.marines = 0f;
		a.arms = 0f;
		a.fuel = 0f;
		a.supplies = 0f;
		for (CampaignFleetAPI f : fleets) {
			float live = ThreatAidCapacity.liveFP(f);
			a.fleetPoints.add(live);
			a.sizes.add(stagedSize(live));
			a.marines += f.getCargo().getMarines();
			a.arms += f.getCargo().getCommodityQuantity(com.fs.starfarer.api.impl.campaign.ids.Commodities.HAND_WEAPONS);
			a.fuel += ThreatReturns.fuelAboard(f);
			a.supplies += ThreatReturns.hold(f);
		}
		a.points = ThreatAidCapacity.expeditionPoints(a.sizes);
		a.razeFuel = Math.max(0f, a.fuel - a.passage);
		a.strata = ThreatGroundFronts.fuelPerStratum() > 0f ? a.razeFuel / ThreatGroundFronts.fuelPerStratum() : 0f;
		ThreatIncConfig.log("Attack built at " + a.base.getName() + " for the " + a.system.getName() + ": " + (int) a.points
				+ " FP in " + fleets.size() + " fleets, aboard "
				+ ThreatDeploy.loadText(new float[] { a.marines, a.arms, a.fuel, a.supplies }));
		ThreatPurgeFGI purge = launchSiegeExpedition(a.base, faction, a.system, a.targets, a.sizes, true, random, a.marines,
				new java.util.HashSet<String>(), null, staged, 0f, a.fuel, true, a.term);
		if (purge == null) {
			for (ThreatFleetOrders.Order o : staged) ThreatFleetOrders.fold(o, a.base);
		} else {
			// what it is, from what it flies with (ThreatSuppression)
			ThreatSuppression.Plan mission = ThreatSuppression.assess(a.system, a.targets, a.points, a.marines, a.term, a.razeFuel);
			purge.setMission(mission.type);
			ThreatIncConfig.log("Attack on the " + a.system.getName() + " is a " + ThreatSuppression.text(mission));
		}
		return purge;
	}

	/**
	 * Why the board's Bombard order would raise nothing now, or null if it
	 * would sail: the Siege's gates that apply to a saturation (a base, the
	 * free fleet points for the smallest flotilla), a hive to saturate, and
	 * fuel in the base's reserve past the passage - short of the whole stay's,
	 * it sails with what there is.
	 */
	public static String bombardBlockReason(MarketAPI base, FactionAPI faction, StarSystemAPI system) {
		return bombardBlockReason(base, faction, system, 0);
	}

	/** As above at the board's Force tier, whose flotilla the fuel and supplies gates price (playerExpeditionSizes). */
	public static String bombardBlockReason(MarketAPI base, FactionAPI faction, StarSystemAPI system, int tier) {
		return ThreatNotice.text(bombardBlockFacts(base, faction, system, tier));
	}

	/** {@link #bombardBlockReason} one fact per line, the names and figures highlighted: the refusal notice's. */
	public static ThreatNotice.Reason bombardBlockFacts(MarketAPI base, FactionAPI faction, StarSystemAPI system) {
		return bombardBlockFacts(base, faction, system, 0);
	}

	/** As above at the board's Force tier: the fuel and supplies gates price the tier's flotilla. */
	public static ThreatNotice.Reason bombardBlockFacts(MarketAPI base, FactionAPI faction, StarSystemAPI system, int tier) {
		if (base == null) {
			return ThreatNotice.Reason.of(faction != null && faction.isPlayerFaction()
					? "No military colony of yours has a Waystation" : "No base in reach");
		}
		java.util.List<MarketAPI> all = system != null ? collectSiegeTargets(system) : new ArrayList<MarketAPI>();
		if (all.isEmpty()) return ThreatNotice.Reason.of("Nothing there to bombard yet");
		java.util.List<MarketAPI> targets = bombardTargets(system);
		if (targets.isEmpty()) {
			boolean fronted = true;
			for (MarketAPI hive : all) {
				if (!ThreatGroundFronts.hasFront(hive)) fronted = false;
			}
			return ThreatNotice.Reason.of(fronted ? "A ground front stands on every hive there"
					: "Nothing there to bombard");
		}
		if (faction == null) return null;
		// the tier is the outcome (bombardGoalDays), never more hulls: the flotilla is the need, the
		// task forces on station first (playerExpeditionSizes at Min)
		float downGoal = bombardGoalDays(tier);
		java.util.List<Integer> sizes = bombardSizes(base, faction, targets, downGoal);
		if (faction.isPlayerFaction() && ThreatAidCapacity.enabled()) {
			float points = ThreatAidCapacity.expeditionPoints(sizes);
			float free = ThreatAidCapacity.freeFP(base);
			if (points > free) {
				return ThreatNotice.Reason.of("%s has %s fleet points free", ThreatNotice.market(base),
						(int) Math.max(0f, free))
						.line("The smallest expedition needs %s", (int) Math.ceil(points));
			}
		}
		// the whole job or nothing (the user, 2026-10-11: "given saturation requires 90k fuel the
		// player shouldnt be able to send it at all"): the base's fuel pays the passage and every
		// world's saturation, and the flotilla carries it
		sizes = playerExpeditionSizes(base, faction, sizes, 0, null);
		float[] fuel = expeditionFuelCarried(base, system, targets, sizes, idsOf(targets), downGoal);
		float passage = fuel[0], carried = fuel[3], takes = fuel[4], have = fuel[6];
		float need = expeditionPassage(base, system, sizes) + takes;
		if (have < need - 0.5f || carried < takes - 0.5f) {
			return ThreatNotice.Reason.of("%s has %s fuel", ThreatNotice.market(base), Misc.getWithDGS((int) have))
					.line("The bombing takes %s, the passage %s", Misc.getWithDGS((int) Math.ceil(takes)),
							Misc.getWithDGS((int) Math.ceil(need - takes)));
		}
		// and its supplies, the same way (the user, 2026-10-11: every order says what it takes and is greyed out short)
		if (faction.isPlayerFaction()) {
			float[] wants = expeditionWants(base, system, targets, sizes, idsOf(targets), 0f, downGoal);
			float suppliesHave = ThreatReserves.available(base, com.fs.starfarer.api.impl.campaign.ids.Commodities.SUPPLIES);
			if (suppliesHave < wants[3] - 0.5f) {
				return ThreatNotice.Reason.of("%s has %s supplies", ThreatNotice.market(base), Misc.getWithDGS((int) suppliesHave))
						.line("The bombing takes %s", Misc.getWithDGS((int) Math.ceil(wants[3])));
			}
		}
		return null;
	}

	// ------------------------------------------------------------------
	// siege sizing (NPC sieges and the board's Siege order alike)
	// ------------------------------------------------------------------

	/**
	 * The quality of each fleet in a siege from this base. An NPC navy sends
	 * what it has: its strength at the BASE's system (the hive system is enemy
	 * territory where it has none - see dispatchFactionResponse), from
	 * responseMinDifficulty to vanilla's top quality. The player's own siege is sized to the job
	 * (computeSiegeDifficulty). The defenses set how many fleets there are
	 * either way (siegeFleetSizes).
	 */
	public static int siegeDifficulty(MarketAPI base, FactionAPI faction,
			java.util.List<MarketAPI> targets, boolean anyGarrisoned) {
		if (faction == null || faction.isPlayerFaction() || base == null) {
			return computeSiegeDifficulty(targets, anyGarrisoned);
		}
		float strength = siegeStrength(base, faction);
		int difficulty = ThreatIncConfig.responseMinDifficulty()
				+ Math.round(strength / ThreatIncConfig.responseStrengthDivisor());
		// vanilla's per-fleet quality scale, not a force cap: more strength
		// sails as more fleets (siegeFleetSizes)
		if (difficulty > VANILLA_MAX_DIFFICULTY) difficulty = VANILLA_MAX_DIFFICULTY;
		return difficulty;
	}

	/** One read of a base's navy strength, when it was taken, and for which owner. */
	protected static class StrengthRead {
		float strength;
		long at;
		String factionId;
	}

	/** Base market id -> its siege strength read; not saved. A base that changed hands reads afresh. */
	protected static final java.util.Map<String, StrengthRead> SIEGE_STRENGTH = new java.util.HashMap<String, StrengthRead>();

	/**
	 * The faction's strength at the base's system, read once per strategy tick.
	 * Read live, the same base's 25-fleet flotilla swung between ~3,550 and ~6,150
	 * FP from one tick to the next on patrol traffic, and the orbit gate, the
	 * hunting bar, the bounty and the staging targets flipped with it (rc1
	 * review): now every one of them reads the same figure for a month.
	 */
	protected static float siegeStrength(MarketAPI base, FactionAPI faction) {
		long now = Global.getSector().getClock().getTimestamp();
		StrengthRead read = SIEGE_STRENGTH.get(base.getId());
		if (read != null && faction.getId().equals(read.factionId)) {
			float age = Global.getSector().getClock().getElapsedDaysSince(read.at);
			if (age >= 0f && age < Math.max(1f, ThreatIncConfig.tickDays())) return read.strength;
		}
		read = new StrengthRead();
		read.strength = WarSimScript.getFactionStrength(faction, base.getStarSystem());
		read.at = now;
		read.factionId = faction.getId();
		SIEGE_STRENGTH.put(base.getId(), read);
		return read.strength;
	}

	/**
	 * Whether an NPC siege of these targets is a full assault - the expedition
	 * purges the SYSTEM, so a defended hive there too big to stomp
	 * preemptively (purgePreemptMaxSize) earns the extra escort whichever
	 * colony's cooldown triggered the launch. The player's flotilla never adds
	 * one; its tiers grow it instead (siegeMarineGoal).
	 */
	public static boolean siegeHeavyAssault(FactionAPI faction, java.util.List<MarketAPI> targets) {
		if (faction == null || faction.isPlayerFaction()) return false;
		for (MarketAPI target : targets) {
			if (target == null) continue;
			if (ThreatIntel.worldFleets(ThreatIntel.observerOf(faction), target) > 0
					&& target.getSize() > ThreatIncConfig.purgePreemptMaxSize()) {
				return true;
			}
		}
		return false;
	}

	/**
	 * The player's siege is sized to the JOB, not to a navy: the biggest
	 * colony in the target system sets the tempo, live Defense Swarms add a
	 * point, from responseMinDifficulty to vanilla's top quality.
	 */
	public static int computeSiegeDifficulty(java.util.List<MarketAPI> targets,
			boolean anyGarrisoned) {
		int maxSize = 0;
		for (MarketAPI target : targets) {
			if (target.getSize() > maxSize) maxSize = target.getSize();
		}
		int difficulty = 3 + maxSize + (anyGarrisoned ? 1 : 0);
		if (difficulty < ThreatIncConfig.responseMinDifficulty()) {
			difficulty = ThreatIncConfig.responseMinDifficulty();
		}
		if (difficulty > VANILLA_MAX_DIFFICULTY) difficulty = VANILLA_MAX_DIFFICULTY;
		return difficulty;
	}

	// ------------------------------------------------------------------
	// deciv listener: the swarm claims what it kills
	// ------------------------------------------------------------------

	public void reportColonyAboutToBeDecivilized(MarketAPI market, boolean fullyDestroyed) {
	}

	public void reportColonyDecivilized(MarketAPI market, boolean fullyDestroyed) {
		if (market == null) return;
		// our own colony dying is handled by the colony poll
		if (market.getMemoryWithoutUpdate().getBoolean(ThreatColonyManager.COLONY_FLAG)) return;
		if (!ThreatIncConfig.convertDecivWorlds()) return;
		if (!(market.getPrimaryEntity() instanceof PlanetAPI)) return;

		// cause can't be checked here: the RECENTLY_BOMBARDED flag is set after
		// the deciv listeners fire - confirm on the next poll instead
		String planetId = market.getPrimaryEntity().getId();
		if (!ThreatIncData.pendingDecivChecks().contains(planetId)) {
			ThreatIncData.pendingDecivChecks().add(planetId);
		}
	}

	// ------------------------------------------------------------------
	// hostile-act listener: exterminating the swarm is not a war crime
	// ------------------------------------------------------------------

	public void reportRaidForValuablesFinishedBeforeCargoShown(InteractionDialogAPI dialog,
			MarketAPI market, TempData actionData, CargoAPI cargo) {
	}

	/**
	 * Raiding a hive world costs marines beyond what its raw ground-defense
	 * number says: the counter-swarms contest every corridor. Shows up as a
	 * named line in the raid screen's losses breakdown.
	 */
	public void modifyMarineLossesStatPreRaid(MarketAPI market,
			java.util.List<com.fs.starfarer.api.impl.campaign.graid.GroundRaidObjectivePlugin> objectives,
			com.fs.starfarer.api.combat.MutableStat stat) {
		if (!ThreatIncConfig.enabled() || market == null) return;
		if (!Factions.THREAT.equals(market.getFactionId())) return;
		float mult = ThreatIncConfig.hiveMarineLossMult();
		if (mult == 1f) return;
		stat.modifyMult("threatinc_hive", mult, "Hive counter-swarms");
	}

	public void reportRaidToDisruptFinished(InteractionDialogAPI dialog,
			MarketAPI market, TempData actionData, Industry industry) {
		// raiding the FORGE (fabrication) or the SWARM NEXUS (staging) kills a
		// preparing expedition; raiding any other hive industry is not credited
		if (!ThreatIncConfig.enabled() || market == null || industry == null) return;
		if (!Factions.THREAT.equals(market.getFactionId())) return;
		ThreatAlarm.add(Factions.PLAYER, ThreatIncConfig.alarmPerRaid(),
				"raid on " + market.getName());
		if (ThreatColonyManager.SWARM_NEXUS.equals(industry.getId())) {
			abortStrikesFrom(market.getId(), market.getName(), "the raid on its Swarm Nexus");
			return;
		}
		Industry forge = ThreatColonyManager.getForge(market);
		if (forge == null || !forge.getId().equals(industry.getId())) return;
		abortStrikesFrom(market.getId(), market.getName(), "the raid on its forge");
	}

	public void reportTacticalBombardmentFinished(InteractionDialogAPI dialog,
			MarketAPI market, TempData actionData) {
		// a bombardment disrupts every surface industry, the forge included
		if (!ThreatIncConfig.enabled() || market == null) return;
		if (!Factions.THREAT.equals(market.getFactionId())) return;
		ThreatAlarm.add(Factions.PLAYER, ThreatIncConfig.alarmPerRaid(),
				"tactical bombardment of " + market.getName());
		abortStrikesFrom(market.getId(), market.getName(), "the bombardment");
		// recompute defenses now so the freshly-suppressed value is live at once,
		// not on the next colony poll (~half a day of stale ground strength).
		// ThreatincMarketCMD.bombardConfirm already reapplies on our own path;
		// this covers a bombardment routed through the vanilla fallback, which
		// sets disruption but never reapplies. reapply is idempotent.
		market.reapplyIndustries();
	}

	/**
	 * Undo the vanilla saturation-bombardment atrocity penalty when the colony
	 * bombed is a Threat colony. Vanilla {@code MarketCMD.bombardConfirm} has
	 * already dropped every "cares about atrocities" faction to (at worst)
	 * hostile by the time this fires, keyed purely off the witnessing faction -
	 * it never checks who owned the target. We restore each third-party faction
	 * to its pre-bombardment reputation (snapshotted every frame while no dialog
	 * is open) and re-pin the Threat itself to vengeful.
	 */
	public void reportSaturationBombardmentFinished(InteractionDialogAPI dialog,
			MarketAPI market, TempData actionData) {
		if (!ThreatIncConfig.enabled()) return;
		if (market == null || market.getFaction() == null) return;
		if (!Factions.THREAT.equals(market.getFaction().getId())) return; // only Threat colonies

		// strike recall first, independent of the atrocity-waiver setting. If the
		// bombardment decivilized the colony outright the faction is already
		// neutral and this is skipped - the colony poll catches that case.
		abortStrikesFrom(market.getId(), market.getName(), "the saturation bombardment");

		// recompute defenses now so the suppressed value is live immediately, not
		// on the next colony poll. threatSatConfirm already reapplies on our own
		// path; this covers the vanilla fallback, which never does. Idempotent.
		market.reapplyIndustries();

		if (!ThreatIncConfig.bombardNoAtrocity()) return;

		if (actionData != null && actionData.willBecomeHostile != null
				&& atrocityRepSnapshot != null) {
			for (FactionAPI fac : actionData.willBecomeHostile) {
				if (fac == null) continue;
				if (Factions.THREAT.equals(fac.getId())) continue; // stays vengeful, handled below
				Float pre = atrocityRepSnapshot.get(fac.getId());
				if (pre != null) {
					fac.setRelationship(Factions.PLAYER, pre);
				}
			}
		}

		// the swarm does not forgive being bombed; keep it perma-hostile
		enforceThreatHostility();
		ThreatIncConfig.log("Waived atrocity reputation penalty for bombing Threat colony "
				+ market.getName() + ".");
	}

	// ------------------------------------------------------------------
	// faction relations
	// ------------------------------------------------------------------

	/**
	 * Pin the Threat faction to rock-bottom vengeful with every real faction,
	 * including the player. Only rewrites a relationship that has drifted above
	 * the floor, so it fires no reputation-change events once settled.
	 */
	protected void enforceThreatHostility() {
		if (!ThreatIncConfig.permaHostile()) return;
		FactionAPI threat = Global.getSector().getFaction(Factions.THREAT);
		if (threat == null) return;
		for (FactionAPI other : Global.getSector().getAllFactions()) {
			if (other == null || other == threat) continue;
			if (other.isNeutralFaction()) continue; // the pseudo "neutral" faction
			if (threat.getRelationship(other.getId()) > -1f) {
				threat.setRelationship(other.getId(), -1f); // -1 == deepest vengeful
			}
		}
	}

	/**
	 * Refresh the pre-bombardment reputation snapshot. Frozen while an
	 * interaction dialog is open, so the stored values are always the ones from
	 * before the player entered the bombardment menu.
	 */
	protected void updateAtrocityRepSnapshot() {
		if (Global.getSector().getCampaignUI() != null
				&& Global.getSector().getCampaignUI().getCurrentInteractionDialog() != null) {
			return; // freeze: keep the last pre-interaction values
		}
		if (atrocityRepSnapshot == null) atrocityRepSnapshot = new HashMap<String, Float>();
		for (FactionAPI fac : Global.getSector().getAllFactions()) {
			if (fac == null || fac.isPlayerFaction()) continue;
			if (!fac.getCustomBoolean(Factions.CUSTOM_CARES_ABOUT_ATROCITIES)) continue;
			atrocityRepSnapshot.put(fac.getId(), fac.getRelationship(Factions.PLAYER));
		}
	}

	protected void processPendingDecivChecks() {
		if (ThreatIncData.pendingDecivChecks().isEmpty()) return;
		for (String planetId : new ArrayList<String>(ThreatIncData.pendingDecivChecks())) {
			ThreatIncData.pendingDecivChecks().remove(planetId);

			SectorEntityToken entity = Global.getSector().getEntityById(planetId);
			if (!(entity instanceof PlanetAPI)) continue;
			MarketAPI market = ((PlanetAPI) entity).getMarket();
			if (market == null) continue;
			// a conquest already seeded a hive here: nothing to come back for
			if (Factions.THREAT.equals(market.getFactionId())) continue;
			// the swarm's kill, either way it was made: a ground assault names
			// the Threat in the mod's own flag, a saturation pass in vanilla's
			boolean taken = Factions.THREAT.equals(market.getMemoryWithoutUpdate()
					.getString(ThreatGroundFronts.KILLED_BY_FLAG));
			boolean bombarded = Misc.flagHasReason(market.getMemoryWithoutUpdate(),
					MemFlags.RECENTLY_BOMBARDED, Factions.THREAT);
			if (!taken && !bombarded) continue;

			if (!ThreatIncData.decivTargets().contains(planetId)) {
				ThreatIncData.decivTargets().add(planetId);
				ThreatColonyManager.announce(ThreatNotice.titled("Colony Lost").bad()
						.line(taken ? "%s has fallen to the Threat ground assault."
								: "%s has fallen silent under Threat bombardment.",
								ThreatNotice.red(entity.getName()))
						.line("The swarm does not abandon its kills: expect them to come "
								+ "for the ruins."));
				ThreatIncConfig.log("Deciv conversion target: " + entity.getName());
			}
		}
	}

	// ------------------------------------------------------------------
	// target selection
	// ------------------------------------------------------------------

	protected StarSystemAPI pickFringeSeedTarget() {
		WeightedRandomPicker<StarSystemAPI> picker = new WeightedRandomPicker<StarSystemAPI>(random);
		for (StarSystemAPI system : Global.getSector().getStarSystems()) {
			if (!isValidSpreadCandidate(system)) continue;
			// the Abyss's opening waves land where nothing stands against them
			if (ThreatColonyManager.standingNexus(system) != null) continue;
			float d = distanceToNearestInhabited(system);
			if (d <= 0) continue;
			picker.add(system, d * d); // strongly prefer the deep fringe
		}
		return picker.pick();
	}

	/**
	 * The swarm's home system: the deepest-fringe uninhabited system that meets
	 * the bare minimum to be self-sufficient (ore + rare ore + volatiles + enough
	 * planets). It crawls in from the Abyssal edge and takes root as far from the
	 * inhabited sector as it can while still standing up a full economy - not the
	 * richest core-adjacent prize, just the most remote viable one.
	 */
	protected StarSystemAPI pickOGSystem() {
		// pass 1: every viable full-chain system, and the deepest fringe distance.
		// A sector with no system of homeWorlds planets takes the most it has,
		// down to the three a chain needs
		List<StarSystemAPI> viable = new ArrayList<StarSystemAPI>();
		float maxDist = -1f;
		for (int worlds = ThreatIncConfig.homeWorlds(); worlds >= 3 && viable.isEmpty(); worlds--) {
			for (StarSystemAPI system : Global.getSector().getStarSystems()) {
				if (!isValidSpreadCandidate(system)) continue;
				// the home is not a system a Remnant Nexus holds (the opening waves would have to take it first)
				if (ThreatColonyManager.standingNexus(system) != null) continue;
				if (!ThreatColonyManager.canSupportChain(system, worlds)) continue;
				float d = distanceToNearestInhabited(system);
				if (d <= 0) continue;
				viable.add(system);
				if (d > maxDist) maxDist = d;
			}
		}
		// pass 2: "far enough out" is a threshold, not a maximization - any
		// system in the outer half of the viable fringe qualifies, and the OG is
		// picked at random among the qualifiers so each incursion starts
		// somewhere different. (The outer-half bar always keeps at least the
		// deepest system, so this can't come up empty when anything is viable.)
		WeightedRandomPicker<StarSystemAPI> picker = new WeightedRandomPicker<StarSystemAPI>(random);
		for (StarSystemAPI system : viable) {
			if (distanceToNearestInhabited(system) < maxDist * 0.5f) continue;
			picker.add(system, 1f);
		}
		return picker.pick();
	}

	protected StarSystemAPI pickSpreadTarget() {
		// a hive with no nominal colony doesn't stretch itself thinner: every
		// new world is another mouth on the same starved chain, so a strained
		// hive claims ONLY systems whose deposits would fix its economy
		boolean strainedHive = !ThreatColonyManager.anyNominalColony();
		// deposits of the inputs the hive has fewest full-strength worlds of get
		// priority: a balance across inputs, so no one world's loss starves a
		// chain (their output feeds the whole network via in-group trade)
		Map<String, ThreatColonyManager.MineableNeed> needs = ThreatColonyManager.mineableNeeds();

		// billed reach (ThreatReach): a claim may be anywhere a forge can send a
		// wave; what the hive could not defend is weighed, not walled off
		boolean billed = ThreatReach.enabled();
		Map<MarketAPI, Float> bases = billed ? siegeBases() : null;
		List<org.lwjgl.util.vector.Vector2f> peace = billed ? unwarredLocations() : null;
		WeightedRandomPicker<StarSystemAPI> picker = new WeightedRandomPicker<StarSystemAPI>(random);
		StarSystemAPI best = null;
		float bestW = 0f;
		// why nothing was picked, for the log: the systems each gate turned away
		int valid = 0, noForge = 0, unpaid = 0, unplaced = 0, unneeded = 0, weightless = 0;
		float cheapestUnpaid = Float.MAX_VALUE;
		for (StarSystemAPI system : Global.getSector().getStarSystems()) {
			if (!isValidSpreadCandidate(system)) continue;
			valid++;

			// reachable = some stable forge colony can send a wave: the fuel
			// to send it this far (the old radius, pickForgeSource), or billed,
			// a forge the stocks pay the wave from
			MarketAPI source = ThreatColonyManager.pickForgeSource(system, true);
			if (source == null) {
				noForge++;
				continue;
			}
			// billed: a claim whose founding and way out the fuel stock cannot pay
			// now would hold its forge's claim for months while nearer ones wait
			if (billed) {
				float fuel = ThreatColonyManager.foundingFuel(source, system);
				if (!ThreatFuel.canPay(com.fs.starfarer.api.impl.campaign.ids.Commodities.FUEL, fuel)) {
					unpaid++;
					cheapestUnpaid = Math.min(cheapestUnpaid, fuel);
					continue;
				}
			}

			float dInfested = distanceToNearestInfested(system);
			float dInhabited = distanceToNearestInhabited(system);
			if (dInfested < 0 || dInhabited < 0) {
				unplaced++;
				continue;
			}

			// the swarm ADVANCES: it hunts the sector's biomass and technology,
			// it doesn't colonize wilderness for its own sake. Strong pull
			// toward inhabited space (squared), mild preference for staying
			// near the existing network (short supply lines) - fuel range
			// already hard-limits the jump distance. And it colonizes with
			// PURPOSE: systems whose deposits relieve the hive's current
			// shortfalls weigh far heavier - a rare-starved hive lunges at
			// rare-ore worlds
			float need = ThreatColonyManager.systemNeedScore(system, needs);
			if (strainedHive && need <= 0f) {
				unneeded++;
				continue;
			}
			float w;
			if (billed) {
				// billed reach (ThreatReach): both pulls in the bill's terms - per
				// day a swarm needs from the network to reach it, per day a strike
				// staged there is away at the nearest world of a faction not yet at
				// war with it - and the share of it the hive could hold. The squared
				// pull toward inhabited space leaned on the radius to keep the jump
				// short. A faction at war is no pull (2026-10-01): its worlds are a
				// siege's staging, weighed in holdShare - ng3a's claims in the war
				// went a median 2 ly from a human world and were razed within ~11
				// months, 35 of 62 worlds lost. Every faction at war: no pull at all
				float dPeace = nearestLY(system, peace);
				w = threatinc.rules.SpreadRules.billedWeight(need, holdShare(system, bases),
						ThreatReach.days(dInfested), dPeace >= 0f ? ThreatReach.strikeDays(dPeace) : 1f);
			} else {
				w = (1f + need * 0.01f)
						/ ((1f + dInfested) * (1f + dInhabited * dInhabited));
			}
			// expanding to diversify, the swarm leans away from its strongest
			// rival (ThreatStance)
			w *= ThreatStance.spreadMult(system);
			if (w <= 0f) weightless++;
			// billed, the best claim, not a draw: with no radius every system in
			// the sector is a candidate, and the far ones' small weights summed
			// to a lottery ticket - h37a sent 2 of 17 claims 27-28 ly out on it
			if (billed) {
				if (w > bestW) {
					bestW = w;
					best = system;
				}
			} else {
				picker.add(system, w);
			}
		}
		StarSystemAPI picked = billed ? best : picker.pick();
		if (picked == null) {
			StringBuilder forges = new StringBuilder();
			for (MarketAPI market : ThreatIncData.getAllLiveColonyMarkets()) {
				String why = ThreatColonyManager.forgeSourceBlock(market, true);
				forges.append(forges.length() > 0 ? "; " : "").append(market.getName()).append(": ")
						.append(why != null ? why : "can send");
			}
			ThreatIncConfig.log("Spread target: none - candidates " + valid + ", no forge " + noForge
					+ ", fuel unpaid " + unpaid
					+ (unpaid > 0 ? " (cheapest " + (int) cheapestUnpaid + ", stock "
							+ (int) ThreatFuel.stock(com.fs.starfarer.api.impl.campaign.ids.Commodities.FUEL) + ")" : "")
					+ ", no distance " + unplaced + ", strained " + unneeded + ", weight 0 " + weightless
					+ "; forges: " + forges);
		}
		return picked;
	}

	/**
	 * Faction worlds that could put a siege on a hive world: a military
	 * structure with fuel range (a mobilised faction builds the depot it stages
	 * from, isBase). The reach weighed is the larger of the base's bill
	 * (expeditionRangeLY) and the fuel radius: a faction not yet mobilised has
	 * no reserve to bill, but would have one the day the swarm struck it, and
	 * a claim beside it is not safe for that (2026-10-01). In the swarm's fog
	 * (ThreatSwarmIntel) only the bases it has seen, at the reach it saw.
	 */
	protected static Map<MarketAPI, Float> siegeBases() {
		boolean fog = ThreatSwarmIntel.enabled();
		// each base's range once per pick: holdShare reads it for every candidate
		Map<MarketAPI, Float> out = new java.util.LinkedHashMap<MarketAPI, Float>();
		for (MarketAPI m : Global.getSector().getEconomy().getMarketsCopy()) {
			if (m.getStarSystem() == null || ThreatMapFog.hidden(m)) continue;
			if (Factions.THREAT.equals(m.getFactionId()) || m.isPlayerOwned()) continue;
			if (!hasMilitary(m)) continue;
			float range;
			if (fog) {
				ThreatSwarmIntel.Place seen = ThreatSwarmIntel.place(m.getId());
				if (seen == null) continue;
				range = seen.reachLY;
			} else {
				range = liveSiegeBaseReachLY(m);
			}
			if (range <= 0f) continue;
			out.put(m, range);
		}
		return out;
	}

	/**
	 * The reach siegeBases weighs a base at today: the larger of its bill
	 * (expeditionRangeLY) and its fuel radius. The swarm's eyes and scouts
	 * record seenSiegeBaseReachLY instead (ThreatSwarmIntel.Place.reachLY).
	 */
	public static float liveSiegeBaseReachLY(MarketAPI m) {
		return Math.max(expeditionRangeLY(m), ThreatColonyManager.fuelRangeLY(m));
	}

	/**
	 * liveSiegeBaseReachLY as the swarm sees it at the base: the bill on the
	 * base's own stock alone (ThreatReach.ownRangeLY), with no donor pooled -
	 * their depots are elsewhere, unseen - and its fuel radius.
	 */
	public static float seenSiegeBaseReachLY(MarketAPI m) {
		float bill = ThreatReach.factionsBilled() && !m.isPlayerOwned() && !Factions.THREAT.equals(m.getFactionId())
				? ThreatReach.ownRangeLY(m) : ThreatColonyManager.fuelRangeLY(m);
		return Math.max(bill, ThreatColonyManager.fuelRangeLY(m));
	}

	/**
	 * The share of a claim the hive could hold (billed reach, 2026-09-30): the
	 * days the nearest faction military world that reaches the system needs to
	 * put a siege on it (razeArrivalDays) over the days the swarms of the nearest
	 * hive world need to get there - 1 when the hive gets there first or no
	 * base reaches it. This replaced the radius that held claims inside the
	 * network's reach: the swarm may claim anywhere, and weighs what it could
	 * not defend.
	 */
	protected float holdShare(StarSystemAPI system, Map<MarketAPI, Float> bases) {
		float siege = Float.MAX_VALUE;
		for (Map.Entry<MarketAPI, Float> e : bases.entrySet()) {
			MarketAPI base = e.getKey();
			float d = Misc.getDistanceLY(base.getStarSystem().getLocation(), system.getLocation());
			if (d > e.getValue()) continue;
			siege = Math.min(siege, razeArrivalDays(base, system));
		}
		if (siege == Float.MAX_VALUE) return 1f;
		float support = Float.MAX_VALUE;
		for (String systemId : ThreatIncData.colonyMarkets().keySet()) {
			if (ThreatIncData.getLiveColonyMarkets(systemId).isEmpty()) continue;
			StarSystemAPI hive = getSystem(systemId);
			if (hive == null) continue;
			support = Math.min(support, ThreatReach.days(Misc.getDistanceLY(hive.getLocation(), system.getLocation())));
		}
		if (support <= 0f) return 1f;
		return Math.min(1f, siege / support);
	}

	protected boolean isValidSpreadCandidate(StarSystemAPI system) {
		if (system == null || system.getCenter() == null) return false;
		if (ThreatIncData.stages().containsKey(system.getId())) return false;
		// spread claims uninhabited systems only; inhabited worlds get strikes
		// (and, if those kill them, conversion waves)
		if (!Misc.getMarketsInLocation(system).isEmpty()) return false;
		// a colony needs somewhere to dig in
		if (!ThreatColonyManager.systemHasColonizablePlanet(system)) return false;
		return true;
	}

	protected float distanceToNearestInhabited(StarSystemAPI system) {
		float best = -1f;
		for (MarketAPI market : Global.getSector().getEconomy().getMarketsCopy()) {
			if (market.getStarSystem() == null) continue;
			if (ThreatMapFog.hidden(market)) continue;
			if (Factions.THREAT.equals(market.getFactionId())) continue;
			float d = Misc.getDistanceLY(system.getLocation(), market.getStarSystem().getLocation());
			if (best < 0 || d < best) best = d;
		}
		return best;
	}

	/**
	 * Where the charted worlds of factions the hive is not at war with lie -
	 * those a strike would open a war on (warOpen at phase 0): the pull a claim
	 * feels toward the next war's targets.
	 */
	protected static List<org.lwjgl.util.vector.Vector2f> unwarredLocations() {
		List<org.lwjgl.util.vector.Vector2f> out = new ArrayList<org.lwjgl.util.vector.Vector2f>();
		for (MarketAPI market : Global.getSector().getEconomy().getMarketsCopy()) {
			if (market.getStarSystem() == null) continue;
			if (ThreatMapFog.hidden(market)) continue;
			if (Factions.THREAT.equals(market.getFactionId())) continue;
			// (with the war layer off nobody is at war: every world pulls, as before)
			if (ThreatWarState.enabled() && warOpen(market, 0)) continue;
			out.add(market.getStarSystem().getLocation());
		}
		return out;
	}

	/** Light-years from the system to the nearest of {@code at}, or -1 when it is empty. */
	protected static float nearestLY(StarSystemAPI system, List<org.lwjgl.util.vector.Vector2f> at) {
		float best = -1f;
		for (org.lwjgl.util.vector.Vector2f loc : at) {
			float d = Misc.getDistanceLY(system.getLocation(), loc);
			if (best < 0 || d < best) best = d;
		}
		return best;
	}

	protected float distanceToNearestInfested(StarSystemAPI system) {
		float best = -1f;
		for (String systemId : ThreatIncData.stages().keySet()) {
			StarSystemAPI other = getSystem(systemId);
			if (other == null) continue;
			float d = Misc.getDistanceLY(system.getLocation(), other.getLocation());
			if (best < 0 || d < best) best = d;
		}
		return best;
	}

	/**
	 * A mustered swarm's expedition size as the strike fields it: the
	 * strength multiplier up- or down-tiers the re-embodiment, clamped 3-9.
	 */
	public static int strikeFleetSize(int size) {
		float mult = ThreatIncConfig.strikeStrengthMult();
		int adjusted = size;
		if (mult >= 2f) adjusted += 2;
		else if (mult >= 1.25f) adjusted += 1;
		if (mult <= 0.5f) adjusted -= 2;
		else if (mult <= 0.8f) adjusted -= 1;
		return Math.max(3, Math.min(9, adjusted));
	}

	protected MarketAPI pickStrikeTarget(MarketAPI staging, StarSystemAPI source) {
		return pickStrikeTarget(staging, source, null);
	}

	/**
	 * RETALIATION (docs/design-theory.md 8.1): a ground victory draws an
	 * immediate strike at the winning faction from the nearest hive that can
	 * muster one and reach a world of theirs. Same rules as any strike
	 * (phase, the bank, garrison surplus, reach, target filters), so it
	 * is a strike the swarm could have launched anyway - just aimed, now.
	 */
	public static boolean retaliate(String factionId, StarSystemAPI near) {
		if (instance == null || factionId == null || !ThreatIncConfig.retaliationEnabled()) return false;
		// the swarm does not avenge its own victories: a Threat ground front
		// winning on a human world is not a hive being lost
		if (Factions.THREAT.equals(factionId)) return false;
		if (!ThreatAlarm.enabled() || getPhase() < 2) return false;
		MarketAPI bestColony = null;
		StarSystemAPI bestSource = null;
		MarketAPI bestTarget = null;
		float bestDist = Float.MAX_VALUE;
		for (String systemId : new ArrayList<String>(ThreatIncData.colonyMarkets().keySet())) {
			MarketAPI colony = ThreatColonyManager.pickStrikeStaging(systemId, true);
			if (colony == null) continue;
			StarSystemAPI source = instance.getSystem(systemId);
			if (source == null) continue;
			MarketAPI target = instance.pickStrikeTarget(colony, source, factionId);
			if (target == null) continue;
			float d = near != null ? Misc.getDistanceLY(source.getLocation(), near.getLocation()) : 0f;
			if (d < bestDist) {
				bestDist = d;
				bestColony = colony;
				bestSource = source;
				bestTarget = target;
			}
		}
		if (bestColony == null) return false;
		ThreatStrikeFGI strike = instance.launchStrike(bestColony, bestSource, bestTarget);
		// (2026-09-29) a muster the bank cannot pay for launches nothing: no
		// announcement of a strike that is not coming
		if (strike == null) return false;
		// announced to the sector below, so it is seen from the start
		if (!strike.isDetected()) {
			strike.markDetected("the swarm's announcement");
			instance.onStrikeDetected(strike);
		}
		if (!ThreatIncConfig.hiveFogOfWar()) ThreatIncData.markDiscovered(bestSource.getId());
		ThreatNotice n = ThreatNotice.titled("Swarm Retaliates").bad()
				.line("The swarm answers the loss of a hive.");
		if (ThreatScouts.sectorKnows(bestSource.getId())) {
			n.line("A Threat expedition is mustering at %s against %s.",
					ThreatNotice.market(bestColony), ThreatNotice.market(bestTarget));
		} else {
			n.line("A Threat expedition is mustering against %s.", ThreatNotice.market(bestTarget));
		}
		n.send();
		ThreatIncConfig.log("Retaliation: " + bestColony.getName() + " -> " + bestTarget.getName()
				+ " (" + factionId + ")");
		return true;
	}

	/**
	 * @param onlyFactionId restrict candidates to this faction's worlds (retaliation), or null
	 */
	protected MarketAPI pickStrikeTarget(MarketAPI staging, StarSystemAPI source, String onlyFactionId) {
		if (ThreatIncConfig.strikeStaged()) return pickStagedTarget(staging, source, onlyFactionId);
		int phase = getPhase();
		boolean coreAllowed = phase >= 3;
		boolean playerAllowed = ThreatIncData.daysSincePlayerStruck() >= ThreatIncConfig.playerGraceDays();

		// reach is the bill (ThreatReach, 2026-09-30): any world whose passage the
		// stock pays, with the muster the spare supplies keep away, weighed by
		// what it is worth per day away. Off: the old fuel radius
		boolean billed = ThreatReach.enabled();
		float rangeLY = billed ? Float.MAX_VALUE : ThreatColonyManager.fuelRangeLY(staging);
		if (rangeLY <= 0f) return null;

		// the strike the colony would muster, in vanilla's strength units - the
		// ones its off-screen fight is weighed in (strikeOutweighed); billed, no
		// more swarms than the colonies' spare supplies keep away (launchStrike
		// takes the same walk)
		int points = 0;
		float musterFP = 0f;
		if (billed) {
			// days away at the system's first target (launchStrike re-reads it at the real one)
			float daysAway = ThreatReach.strikeDays(Math.max(0f, ThreatReach.facedLY(source)));
			for (ThreatColonyManager.MusterFleet mf : ThreatColonyManager.peekMuster(staging,
					ThreatColonyManager.garrisonAvailableForLaunch(staging))) {
				java.util.List<Integer> sizes = new ArrayList<Integer>();
				for (int size : mf.sizes) sizes.add(strikeFleetSize(size));
				float est = ThreatStrikeFGI.estimateFP(sizes);
				if (!ThreatReach.canSustain(musterFP + est, daysAway)) break;
				for (int size : sizes) points += size;
				musterFP += est;
			}
			if (points <= 0) {
				ThreatIncConfig.logQuiet("strikewait:" + staging.getId(), "Strikes from " + staging.getName()
						+ " wait: the colonies leave " + (int) ThreatReach.spare() + " supplies a month and "
						+ (int) ThreatReach.freeStock() + " in stock for fleets away");
				return null;
			}
		} else {
			for (int size : ThreatColonyManager.peekGarrison(staging,
					ThreatColonyManager.garrisonAvailableForLaunch(staging))) {
				points += strikeFleetSize(size);
			}
		}
		float strikeStr = FleetGroupIntel.getApproximateStrengthForTotalDifficultyPoints(Factions.THREAT, points);
		java.util.Map<String, float[]> outweighed = new java.util.HashMap<String, float[]>();
		WeightedRandomPicker<MarketAPI> picker = new WeightedRandomPicker<MarketAPI>(random);
		// relief before offensives, the swarm's as the navies' (2026-09-29): a
		// front of its own losing ground in reach takes the strike
		WeightedRandomPicker<MarketAPI> relief = new WeightedRandomPicker<MarketAPI>(random);
		// the cheapest passage of a world passed over only for its fuel
		float waitedOn = Float.MAX_VALUE;
		for (MarketAPI market : Global.getSector().getEconomy().getMarketsCopy()) {
			if (!isStrikeableWorld(market)) continue;
			if (!ThreatOccupation.worthEating(market)) continue; // nothing to consume there (fix 3, 2026-10-28)
			// a front of the swarm's own signalling (wantsExpedition) is relieved past the opening
			// gates - the grace, the core phase, warOpen: the war there is open, its army is on the
			// ground (2026-10-28 evening, Haven's battlestation over the occupation)
			boolean reliefOf = ThreatGroundFronts.wantsExpedition(market);
			// size 6+ markets are "core worlds" - phase 3 only
			if (!coreAllowed && isCoreWorld(market) && !reliefOf) continue;
			if (market.isPlayerOwned() && !playerAllowed && !reliefOf) continue;
			// no war opened before the hive is ready for it (warOpen)
			if (!warOpen(market, phase) && !reliefOf) continue;
			if (onlyFactionId != null && !onlyFactionId.equals(market.getFactionId())) continue;
			if (isActiveStrikeTarget(market)) continue; // one strike per world
			// the swarm strikes only what it has scouted (ThreatSwarmScouts) - and,
			// in its fog, a world it has a defence figure for (strikeSeen)
			if (!ThreatSwarmScouts.swarmKnows(market)) continue;
			if (!strikeSeen(market)) continue;

			float d = Misc.getDistanceLY(source.getLocation(), market.getStarSystem().getLocation());
			if (d > rangeLY) continue;
			// billed: the passage there and back comes out of the fuel stock
			float passage = billed ? ThreatFuel.passage(musterFP, d, true) : 0f;
			boolean unpaid = billed && !ThreatFuel.canPay(passage);
			if (strikeOutweighed(market, strikeStr, outweighed)) continue;
			// a world the strike would take but for its fuel: the cheapest is booked below
			if (unpaid) {
				if (passage < waitedOn) waitedOn = passage;
				continue;
			}

			// billed, what the world is worth per day the strike is away: near
			// unless far is worth the weeks
			float w = strikeValue(market) / (billed ? ThreatReach.strikeDays(d) : 1f);
			// a dry front of the swarm's is signalling: the next expedition
			// answers it (2026-09-06)
			if (ThreatGroundFronts.wantsExpedition(market)) {
				w *= Math.max(1f, ThreatIncConfig.strikeReinforceWeight());
				if (ThreatIncConfig.strikeReliefFirst()) relief.add(market, w);
			}
			// the sector stance (ThreatStance): pressing, the weak worlds it
			// picked out; consolidating, only a spoiling blow at a base staging
			// against the hive; expanding, as it comes
			float odds = strikeStr > 0f ? targetDefence(market, outweighed) / (strikeStr * breakOffRatio()) : 1f;
			w *= ThreatStance.strikeTargetMult(market, source, odds);
			if (w <= 0f) continue;
			picker.add(market, w);
		}
		if (!relief.isEmpty()) return relief.pick();
		// every world it would strike waits on fuel: what the stock is short of
		// the cheapest passage is demand on it, once a SHORT_DAYS a source (ThreatFuel.heldShort), so
		// the planner can answer it with a plant (the user, 2026-10-02; before,
		// a waiting muster booked nothing - hw4 logged no "strike from .. held"
		// in 115 months, docs/war-sim-calibration.md 7). Knob strikeWaitBooksFuel
		if (picker.isEmpty() && waitedOn < Float.MAX_VALUE && onlyFactionId == null
				&& ThreatIncConfig.strikeWaitBooksFuel()) {
			ThreatFuel.heldShort("strike from " + staging.getName(), waitedOn);
		}
		return picker.pick();
	}

	/**
	 * STAGED STRIKES (the user, 2026-10-05: "Yes and yes. Also they should
	 * prioritise the closest known targets including forward bases"): a strike
	 * is built for its target from the whole hive's bank at a staging world,
	 * as the humans build a siege from their pooled means, and the garrisons
	 * stay home - so nothing is recalled (ThreatPosture.recallStrikes).
	 * The swarms it takes to outweigh the defence the swarm last saw at the
	 * world by strikeStagedMargin, at least two; null when the hive's banks,
	 * the fuel stock or the spare supplies do not pay for them.
	 * {@code defOut[0]} takes the defence it was sized to.
	 */
	protected java.util.List<Integer> stagedSizes(MarketAPI staging, StarSystemAPI source, MarketAPI target,
			java.util.Map<String, float[]> memo, float[] defOut) {
		StagedPlan plan = stagedPlan(staging, source, target, memo, defOut, null);
		return plan != null ? plan.sizes : null;
	}

	/** A staged strike as planned: its swarms' expedition sizes, and the garrison fleets it takes from which colonies. */
	/**
	 * The difficulty points of hull a strike breaks up to land on the world
	 * (ThreatStrikeFGI.embark): the larger of the landing floor
	 * (strikeFrontMinTroops) and the landing that overruns the world
	 * (ThreatGroundFronts.overrunTroops; the user, 2026-10-25), at fabricateTroopsPerFP a fleet
	 * point and ThreatGroundFronts.ABSTRACT_FP_PER_POINT a difficulty point.
	 * 0 with fabrication off (the pool lands then, strikeTroopsPerPoint).
	 */
	public static int landingPoints(MarketAPI target) {
		if (target == null || !ThreatIncConfig.fabricateEnabled()) return 0;
		float troops = Math.max(ThreatIncConfig.strikeFrontMinTroops(), ThreatGroundFronts.overrunTroops(target));
		float fp = troops / Math.max(0.01f, ThreatIncConfig.fabricateTroopsPerFP());
		return (int) Math.ceil(fp / ThreatGroundFronts.ABSTRACT_FP_PER_POINT);
	}

	protected static class StagedPlan {
		java.util.List<Integer> sizes = new ArrayList<Integer>();
		java.util.List<MarketAPI> from = new ArrayList<MarketAPI>();
		java.util.List<Integer> counts = new ArrayList<Integer>();
		/** Estimated fleet points of the whole strike, and of what the banks pay of it (built swarms, and re-embodiment above what the garrison swarms weigh). */
		float fp, bankFP;
		/** Fleet points of the garrison swarms it takes, as they stand (ThreatReach.awayFP). */
		float spareFP;
		int built;
	}

	/**
	 * One colony's garrison fleets offered to a staged strike, one tier of them (stagedSpares): the fleets in
	 * the order a muster takes them (ThreatColonyManager.peekColony, largest first), the tier (1 above the
	 * colony's want, 2 below it), its distance from the source and its score in the gather order.
	 */
	protected static class StagedSpare {
		MarketAPI colony;
		java.util.List<ThreatColonyManager.MusterFleet> walk;
		float ly;
		int tier = 1;
		/**
		 * Light-years from the nearest known human world (safety), and the colony's surplus - its fleets above
		 * its want for a tier-1 entry, its live fleets for a tier-2 one: the score's two parts.
		 */
		float dist;
		int size;
		float score;
	}

	/**
	 * The spare Defense Swarms of every hive system, nearest the source first
	 * (strikeStagedGarrisons; 2026-10-05, after hw20: the banks hold a few
	 * hundred FP at any time - the production goes into the garrisons - so a
	 * strike paid from them alone stays two swarms; the hive's mass is its
	 * garrisons, as a faction's is its stock). Less the fleets the offensive's
	 * held prongs have earmarked (ThreatOffensive.earmarked).
	 */
	/**
	 * The size a held prong was priced at, while it launches on its day (ThreatOffensive.poll): stagedPlan
	 * takes spare swarms and builds no further than it. Its campaign paid for that size and its trip's
	 * supplies (ThreatReach.setPrepaid); bigger first fleets in the walk on the day are not a bigger strike
	 * (hw53b: Gilead priced 1,136 FP planned 1,468 on its day and was refused on the burn beyond its
	 * prepaid trip). Float.MAX_VALUE: no cap.
	 */
	protected static float pricedFP = Float.MAX_VALUE;
	/** A RICH SWARM SENDS MORE (the user, 2026-12-15): the multiplier on the staged margin while ThreatOffensive re-prices a campaign it can afford to send larger (ThreatOffensive.reprice); 1 outside. Not saved. */
	protected static float needMult = 1f;
	public static void setNeedMult(float mult) {
		needMult = mult > 1f ? mult : 1f;
	}

	/** Caps the plan of the strike about to launch at the size its campaign priced (pricedFP); MAX_VALUE clears it. */
	public static void setPricedFP(float fp) {
		pricedFP = fp > 0f ? fp : Float.MAX_VALUE;
	}

	/**
	 * The garrison fleets a hive system set aside for the held prong launching now (its schedule entry's
	 * earmark, ThreatOffensive.poll): stagedSpares offers them whatever the system's reserve reads today.
	 * The earmark kept every other strike, send and recycle off them, but ownAvailableForLaunch reads a
	 * colony that gave the earlier prongs its swarms as "regrowing" and offers nothing (hw54c: a 3-prong
	 * campaign of 25k FP of spare swarms, the third prong on its day "0 FP of spare swarms", re-planned
	 * 8.1k FP from the fund and refused). Empty otherwise.
	 */
	protected static java.util.Map<String, Integer> launchingEarmark = java.util.Collections.emptyMap();

	/** Sets the launching held prong's earmark (hive system id -> fleets); null clears it. */
	public static void setLaunchingEarmark(java.util.Map<String, Integer> earmark) {
		launchingEarmark = earmark != null ? earmark : java.util.Collections.<String, Integer>emptyMap();
	}

	/**
	 * Whether the held prong launching now earmarked garrison fleets of this colony's system: its muster
	 * takes them from every colony of the system whatever each one's own availability reads today
	 * (ThreatColonyManager.musterPool). hw56: avail was forced to the earmark (above) but the walk
	 * behind it still gated each colony on ownAvailableForLaunch - every colony that had given the
	 * pass's strikes a swarm read "regrowing" and the walk fell back on the staging colony's own
	 * garrison alone; 12 of 12 held prongs in hw56a and 10 in hw56c found "0 FP of spare swarms".
	 */
	public static boolean launchingEarmarkCovers(MarketAPI colony) {
		return colony != null && colony.getStarSystem() != null && launchingEarmark.containsKey(colony.getStarSystem().getId());
	}

	/**
	 * The garrison fleets a staged strike may take, every colony of the hive weighed (the user, 2026-10-07:
	 * "no hard never take, just weighted ... prefer far back and with most swarms first, further better than
	 * bigger by a little, but prefer not to strip a world clean"). Two tiers: every colony's fleets above
	 * its posture want (tier 1; above its reserve with the posture off) before any REAR colony's fleets below
	 * it (tier 2, down to its last fleet) - a front colony (ThreatPosture.frontline: any exposure to a known
	 * human world or hostiles seen) is never taken below its want (the user, 2026-10-07, after hw59: "frontline
	 * worlds should never be stripped, whether humans know about them or not"). Within a tier, the colonies by score: spareGatherDistanceShare
	 * of the colony's distance from the nearest known human world (the safest first - the humans strike
	 * what is near them) and the rest its surplus (the user: "then from those highest above the posture
	 * threshold" - its fleets above its want in tier 1, its live fleets in tier 2), each against the
	 * hive's largest of that tier. Before (hw51-58) the systems
	 * nearest the STAGING gave first, each to its reserve and nothing while regrowing: three frontline
	 * systems staged every strike and were milked to 1-2 fleets while a rear world sat on 11 (hw58a).
	 * Less the fleets the offensive's held prongs have earmarked (ThreatOffensive.earmarked), taken off
	 * the least preferred end. One entry a colony a tier; stagedPlan takes them in order and
	 * launchStrike musters each entry from its colony (ThreatColonyManager.consumeFromColony).
	 */
	protected java.util.List<StagedSpare> stagedSpares(final StarSystemAPI source) {
		java.util.List<StagedSpare> out = new ArrayList<StagedSpare>();
		if (!ThreatIncConfig.strikeStagedGarrisons() || source == null) return out;
		java.util.List<StarSystemAPI> enemy = new ArrayList<StarSystemAPI>();
		for (MarketAPI m : stagedCandidates(null)) {
			if (m.getStarSystem() != null && !enemy.contains(m.getStarSystem())) enemy.add(m.getStarSystem());
		}
		float maxDist = 0f;
		for (String systemId : new ArrayList<String>(ThreatIncData.colonyMarkets().keySet())) {
			StarSystemAPI sys = getSystem(systemId);
			if (sys == null) continue;
			float dist = Float.MAX_VALUE;
			for (StarSystemAPI e : enemy) dist = Math.min(dist, Misc.getDistanceLY(sys.getLocation(), e.getLocation()));
			if (dist == Float.MAX_VALUE) dist = 0f;
			float ly = Misc.getDistanceLY(source.getLocation(), sys.getLocation());
			java.util.List<StagedSpare> mine = new ArrayList<StagedSpare>();
			for (MarketAPI m : ThreatIncData.getLiveColonyMarkets(systemId)) {
				int live = ThreatColonyManager.countLiveGarrison(m.getId());
				if (live <= 0) continue;
				java.util.List<ThreatColonyManager.MusterFleet> walk = ThreatColonyManager.peekColony(m, live);
				if (walk.isEmpty()) continue;
				// tier 1: the largest fleets whose leaving keeps the colony at its want
				int k1;
				if (ThreatPosture.enabled()) {
					// what stands on station alone: ownedFleetFP counts reinforcements still in flight and raiders
					// out, so a colony with 430 FP inbound offered its whole station as "above its want" and was
					// stripped to zero (hw60b Chlorr, eradicated weeks later; 24 of b's 41 falls followed a strip)
					float station = 0f;
					for (ThreatColonyManager.MusterFleet mf : walk) station += mf.fp;
					float room = station - ThreatPosture.wantFP(m);
					k1 = 0;
					for (ThreatColonyManager.MusterFleet mf : walk) {
						if (room - mf.fp < 0f) break;
						room -= mf.fp;
						k1++;
					}
				} else {
					k1 = Math.max(0, live - ThreatColonyManager.garrisonReserve(m));
				}
				k1 = Math.min(k1, walk.size());
				if (k1 > 0) mine.add(spare(m, walk.subList(0, k1), ly, 1, dist, k1));
				// THE FRONT is never stripped (the user, 2026-10-07; hw59a: one 10k strike at a forward base took 52
				// fleets from all 15 colonies, besieged systems included, and nine of them fell in the months after):
				// only a rear colony - no exposure, ThreatPosture.frontline - offers what it holds below its want
				if (k1 < walk.size() && !ThreatPosture.frontline(sys)) mine.add(spare(m, walk.subList(k1, walk.size()), ly, 2, dist, live));
			}
			// the held prongs' earmarked fleets come off the least preferred end: tier 2 first, the last colony first
			int others = ThreatOffensive.earmarked(systemId);
			for (int tier = 2; tier >= 1 && others > 0; tier--) {
				for (int i = mine.size() - 1; i >= 0 && others > 0; i--) {
					StagedSpare s = mine.get(i);
					if (s.tier != tier) continue;
					int cut = Math.min(others, s.walk.size());
					s.walk = s.walk.subList(0, s.walk.size() - cut);
					others -= cut;
					if (s.walk.isEmpty()) mine.remove(i);
				}
			}
			Integer own = launchingEarmark.get(systemId);
			if (own != null) {
				int n = 0;
				float fp = 0f;
				for (StagedSpare s : mine) {
					for (ThreatColonyManager.MusterFleet mf : s.walk) {
						n++;
						fp += mf.fp;
					}
				}
				ThreatIncConfig.log("Earmark at " + sys.getName() + ": " + own + " fleet(s) set aside, " + n + " offered (" + (int) fp
						+ " FP; " + ThreatOffensive.earmarked(systemId) + " earmarked by others)");
			}
			maxDist = Math.max(maxDist, dist);
			out.addAll(mine);
		}
		float share = Math.max(0f, Math.min(1f, ThreatIncConfig.spareGatherDistanceShare()));
		int[] maxSize = { 0, 0, 0 };
		for (StagedSpare s : out) maxSize[s.tier] = Math.max(maxSize[s.tier], s.size);
		for (StagedSpare s : out) {
			s.score = share * (maxDist > 0f ? s.dist / maxDist : 1f)
					+ (1f - share) * (maxSize[s.tier] > 0 ? (float) s.size / maxSize[s.tier] : 1f);
		}
		java.util.Collections.sort(out, new java.util.Comparator<StagedSpare>() {
			public int compare(StagedSpare x, StagedSpare y) {
				if (x.tier != y.tier) return x.tier - y.tier;
				return Float.compare(y.score, x.score);
			}
		});
		return out;
	}

	protected static StagedSpare spare(MarketAPI colony, java.util.List<ThreatColonyManager.MusterFleet> walk, float ly, int tier,
			float dist, int size) {
		StagedSpare s = new StagedSpare();
		s.colony = colony;
		s.walk = walk;
		s.ly = ly;
		s.tier = tier;
		s.dist = dist;
		s.size = size;
		return s;
	}

	/**
	 * stagedSizes with what it takes from where. With strikeStagedGarrisons
	 * the strike is every spare garrison fleet of the hive within
	 * strikeStagedGatherLY of the staging system that the fuel, the supplies
	 * and the banks (for the re-embodiment's excess) pay for - the mass, not a
	 * match of the defence - and swarms built from the banks only to reach
	 * the margin over the defence seen, or two swarms. With the offensive
	 * (swarmOffensive) the spare is taken only up to that margin, so the
	 * campaign's prongs share the hive's navy and the fund builds the rest.
	 */
	protected StagedPlan stagedPlan(MarketAPI staging, StarSystemAPI source, MarketAPI target,
			java.util.Map<String, float[]> memo, float[] defOut, java.util.List<StagedSpare> spares) {
		return stagedPlan(staging, source, target, memo, defOut, spares, Float.NaN, Float.NaN);
	}

	/**
	 * stagedPlan against a bank of bankLimit fleet points instead of what the fund (or the banks) holds
	 * now: Float.MAX_VALUE prices a strike the offensive is saving for (ThreatOffensive.plan); NaN reads
	 * the real bank. defGiven: the defence to size for in place of what the fog has seen at the target
	 * (the offensive's expected answer, ThreatOffensive); NaN reads the fog.
	 */
	protected StagedPlan stagedPlan(MarketAPI staging, StarSystemAPI source, MarketAPI target,
			java.util.Map<String, float[]> memo, float[] defOut, java.util.List<StagedSpare> spares, float bankLimit, float defGiven) {
		if (staging == null || source == null || target == null || target.getStarSystem() == null) return null;
		float def = !Float.isNaN(defGiven) ? defGiven : sizedDefence(target, memo);
		if (def >= Float.MAX_VALUE) return null;
		if (defOut != null) defOut[0] = def;
		float need = def * ThreatIncConfig.strikeStagedMargin() * needMult;
		// A RICH SWARM SENDS MORE (ThreatOffensive.pass): a prong launching at the size its campaign priced fills to that size
		if (pricedFP < Float.MAX_VALUE && ThreatIncConfig.offensiveRichMonths() > 0f) need = Float.MAX_VALUE;
		// SHIPS ARE THE SOLDIERS (2026-10-25): the landing comes out of the strike's hulls
		// (ThreatStrikeFGI.embark), so the muster buys it on top of the orbit - the points left
		// once the landing's hulls are broken up must still meet the need
		int landingPoints = landingPoints(target);
		int size = strikeFleetSize(Math.min(9, staging.getSize() + 3));
		// with a strike fund the strike is paid from it alone. The war's OPENING strike - nobody mobilised
		// yet - sails with at least strikeStagedMinFP, so the hive is strong before the first attack
		// wakes the humans (the user, 2026-10-06: the floor was never meant for every strike; sl2 spent
		// 8,169 FP on each 120-defence forward base). Every later strike is sized to its target alone.
		boolean funded = ThreatIncConfig.strikeFundShare() > 0f;
		// the player's worlds are outside the opening (the user, 2026-10-11): no floor, no bar - a strike at
		// one is sized to its defence and sails the pass the fund pays it, whoever has mobilised
		boolean playerTarget = target.isPlayerOwned();
		float minFP = funded && !playerTarget && !ThreatWarState.npcAtWar() ? ThreatIncConfig.strikeStagedMinFP() : 0f;
		// (the strata flying to the staging for its strike count, else the plan shrinks while its bill is on the way - ThreatBudding.strikeInbound)
		float bank = !Float.isNaN(bankLimit) ? bankLimit
				: funded ? ThreatColonyManager.strikeFund() + ThreatColonyManager.staged(staging.getId()) + ThreatBudding.strikeInbound(staging)
				: ThreatColonyManager.hivePoolableFP(staging);
		// the war's first strike waits until the fund holds strikeStagedOpenFP (a trial of 2026-10-06, hw27:
		// does the swarm win on the size of its strikes or on the growth before the war opens?). Attacked
		// first means open now (the user, 2026-10-10): once an NPC faction has mobilised or struck at the hive
		// (ThreatAlarm.npcAlarm) the bar no longer holds. A prong of a priced campaign (pricedFP set, ThreatOffensive
		// pass and poll) met the bar when the campaign was priced: the fund it reads now is net of its siblings'
		// held bills (hw175b: 6 prongs priced on a ~50k fund, the bar then read 9k / 17k / 26k / 34k and refused four)
		if (funded && !playerTarget && Float.isNaN(bankLimit) && pricedFP >= Float.MAX_VALUE && openingWaits()
				&& bank < ThreatIncConfig.strikeStagedOpenFP()) {
			if (defOut != null) ThreatIncConfig.logQuiet("strikeopen", "Staged strike waits to open the war: the strike fund holds "
					+ (int) bank + " of " + (int) ThreatIncConfig.strikeStagedOpenFP() + " FP");
			return null;
		}
		float ly = ThreatFuel.ly(source, target.getStarSystem());
		float daysAway = ThreatReach.strikeDays(ly);
		StagedPlan plan = new StagedPlan();
		int points = 0;
		String why = null;
		if (spares == null) spares = stagedSpares(source);
		float gather = ThreatIncConfig.strikeStagedGatherLY();
		boolean full = false;
		// pricing a prong (bankLimit set) the fuel and the supplies away are the campaign's sum to pay (ThreatOffensive)
		boolean pricing = !Float.isNaN(bankLimit);
		// the offensive's prongs take the spare only up to the strike's need, so one campaign's prongs share the
		// hive's navy (the user, 2026-10-07: "spend it"); one strike a pass takes all the means pay - the mass
		boolean toNeed = ThreatIncConfig.swarmOffensive();
		for (StagedSpare s : spares) {
			if (full) break;
			if (gather > 0f && s.ly > gather) continue;
			int count = 0;
			for (ThreatColonyManager.MusterFleet mf : s.walk) {
				if (toNeed && plan.sizes.size() >= 2 && plan.fp >= minFP
						&& (FleetGroupIntel.getApproximateStrengthForTotalDifficultyPoints(Factions.THREAT,
								Math.max(0, points - landingPoints)) >= need
								|| plan.fp >= pricedFP)) {
					full = true;
					break;
				}
				java.util.List<Integer> sizes = new ArrayList<Integer>();
				for (int sz : mf.sizes) sizes.add(strikeFleetSize(sz));
				float est = ThreatStrikeFGI.estimateFP(sizes);
				float excess = Math.max(0f, est - mf.fp);
				if (plan.bankFP + excess > bank || (!pricing && (!ThreatFuel.canPay(ThreatFuel.passage(plan.fp + est, ly, true))
						|| !ThreatReach.canSustain(ThreatReach.awayFP(plan.fp + est, plan.spareFP + mf.fp), daysAway)))) {
					full = true;
					break;
				}
				plan.sizes.addAll(sizes);
				for (int sz : sizes) points += sz;
				plan.fp += est;
				plan.bankFP += excess;
				plan.spareFP += mf.fp;
				count++;
			}
			if (count > 0) {
				plan.from.add(s.colony);
				plan.counts.add(count);
			}
		}
		while (plan.sizes.size() < 2 || plan.fp < minFP
				|| (FleetGroupIntel.getApproximateStrengthForTotalDifficultyPoints(Factions.THREAT,
						Math.max(0, points - landingPoints)) < need
						&& plan.fp < pricedFP)) {
			java.util.List<Integer> one = new ArrayList<Integer>();
			one.add(size);
			float est = ThreatStrikeFGI.estimateFP(one);
			if (plan.bankFP + est > bank) {
				why = (funded ? "the strike fund holds " : "the hive banks ") + (int) bank + " FP and spares "
						+ (int) (plan.fp - plan.bankFP) + " FP of swarms";
				break;
			}
			plan.sizes.add(size);
			points += size;
			plan.fp += est;
			plan.bankFP += est;
			plan.built++;
		}
		// a prong of a priced campaign is gated at the size priced: that passage came back to the stock on its day
		// (ThreatOffensive.poll), the day's overshoot past it is the launch's to pay from what the stock holds
		// (hw177b: priced 8,019, planned 8,484 on its day, refused short by 118 fuel)
		float gateFP = Math.min(plan.fp, pricedFP);
		if (why == null && !pricing && !ThreatFuel.canPay(ThreatFuel.passage(gateFP, ly, true))) {
			why = "the fuel stock does not pay the passage of " + (int) gateFP + " FP over " + (int) ly + " ly";
			if (defOut != null && ThreatIncConfig.strikeWaitBooksFuel()) {
				ThreatFuel.heldShort("strike from " + staging.getName(), ThreatFuel.passage(gateFP, ly, true));
			}
		}
		if (why == null && !pricing && !ThreatReach.canSustain(ThreatReach.awayFP(plan.fp, plan.spareFP), daysAway)) {
			why = "the spare supplies do not keep " + (int) plan.fp + " FP away " + (int) daysAway + " days ("
					+ ThreatReach.sustainNote(plan.fp, plan.spareFP, daysAway) + ")";
		}
		if (why == null) return plan;
		// only the closest candidate speaks and books fuel (defOut set)
		if (defOut != null) ThreatIncConfig.logQuiet("strikestaged:" + staging.getId(), "Staged strike from "
				+ staging.getName() + " at " + target.getName() + " (" + (int) ly + " ly, defence " + (int) def
				+ ") waits: " + why);
		return null;
	}

	/**
	 * Every world a staged strike could sail at today: strikeable, open to war at this phase, not
	 * under a strike already, known to the swarm with a defence seen (strikeSeen). Forward bases are
	 * worlds like any other here.
	 * @param onlyFactionId restrict to this faction's worlds (retaliation), or null
	 */
	protected List<MarketAPI> stagedCandidates(String onlyFactionId) {
		int phase = getPhase();
		boolean coreAllowed = phase >= 3;
		boolean playerAllowed = ThreatIncData.daysSincePlayerStruck() >= ThreatIncConfig.playerGraceDays();
		List<MarketAPI> near = new ArrayList<MarketAPI>();
		for (MarketAPI market : Global.getSector().getEconomy().getMarketsCopy()) {
			if (!isStrikeableWorld(market)) continue;
			if (!ThreatOccupation.worthEating(market)) continue; // nothing to consume there (fix 3, 2026-10-28)
			// a front of the swarm's own signalling (wantsExpedition) is relieved past the opening gates
			// (2026-10-28 evening, Haven's battlestation over the occupation)
			boolean reliefOf = ThreatGroundFronts.wantsExpedition(market);
			if (!coreAllowed && isCoreWorld(market) && !reliefOf) continue;
			if (market.isPlayerOwned() && !playerAllowed && !reliefOf) continue;
			if (!warOpen(market, phase) && !reliefOf) continue;
			if (onlyFactionId != null && !onlyFactionId.equals(market.getFactionId())) continue;
			if (isActiveStrikeTarget(market)) continue;
			if (!ThreatSwarmScouts.swarmKnows(market) || !strikeSeen(market)) continue;
			near.add(market);
		}
		return near;
	}

	/**
	 * The staged strike's target from this staging world: the closest world
	 * the swarm knows that the hive can pay a strike for (stagedSizes), a
	 * front of its own short of troops first (strikeReliefFirst). Forward
	 * bases are worlds like any other here.
	 */
	protected MarketAPI pickStagedTarget(MarketAPI staging, final StarSystemAPI source, String onlyFactionId) {
		List<MarketAPI> near = stagedCandidates(onlyFactionId);
		final boolean reliefFirst = ThreatIncConfig.strikeReliefFirst();
		java.util.Collections.sort(near, new java.util.Comparator<MarketAPI>() {
			public int compare(MarketAPI a, MarketAPI b) {
				if (reliefFirst) {
					boolean ra = ThreatGroundFronts.wantsExpedition(a), rb = ThreatGroundFronts.wantsExpedition(b);
					if (ra != rb) return ra ? -1 : 1;
				}
				return Float.compare(Misc.getDistanceLY(source.getLocation(), a.getStarSystem().getLocation()),
						Misc.getDistanceLY(source.getLocation(), b.getStarSystem().getLocation()));
			}
		});
		java.util.Map<String, float[]> memo = new java.util.HashMap<String, float[]>();
		boolean first = true;
		java.util.List<StagedSpare> spares = stagedSpares(source);
		for (MarketAPI market : near) {
			if (stagedPlan(staging, source, market, memo, first ? new float[1] : null, spares) != null) return market;
			first = false;
		}
		return null;
	}

	/**
	 * What a world is worth striking: the swarm hunts concentration - the
	 * bigger the world, the more biomass and technology to erase (distance is
	 * paid in fuel and days away, ThreatReach) - a frontline outpost is worth what hangs
	 * off it (docs/frontlines.md, "The Threat breaks the chain"), and the
	 * swarm turns on whoever is hurting it (ThreatAlarm grudge).
	 */
	public static float strikeValue(MarketAPI market) {
		float w = threatinc.rules.StrikeRules.sizeValue(market.getSize());
		if (ThreatFrontlines.isOutpost(market)) w = ThreatFrontlines.strikeWeight(market);
		return w * ThreatAlarm.targetMult(market.getFactionId());
	}

	/** siegeBreakOffRatio, 1 when unset: the strike gate's odds are defence over strike times this. */
	protected static float breakOffRatio() {
		float ratio = ThreatIncConfig.siegeBreakOffRatio();
		return ratio > 0f ? ratio : 1f;
	}

	/**
	 * The defence a strike is SIZED for: targetDefence, and at a forward base under size 4 the base one size up
	 * (strikeBaseGrowth, the user, 2026-10-11, after hw154a sized 14 base strikes to "defence seen 120-370" and
	 * killed 4 of 61 bases): sizes 1-2 cost a link nothing and it grows a size every frontlineGrowDays (60) -
	 * about a strike's passage - and the steps that matter are the station's, a battlestation from size 3 and a
	 * star fortress from 4 (docs/frontlines.md). The station it grows into is weighed as the strongest of that
	 * tier its faction flies anywhere (ThreatFrontlines.tierStrength - what the class fields, not a sighting), in
	 * place of the one the swarm saw there (ThreatSwarmIntel.Place.stationFP); from size 4 as seen.
	 */
	public static float sizedDefence(MarketAPI target, java.util.Map<String, float[]> memo) {
		float def = targetDefence(target, memo);
		if (def >= Float.MAX_VALUE || target == null || !ThreatIncConfig.strikeBaseGrowth() || !ThreatFrontlines.isOutpost(target)) return def;
		ThreatSwarmIntel.Place seen = ThreatSwarmIntel.enabled() ? ThreatSwarmIntel.place(target.getId()) : null;
		int size = seen != null && seen.size > 0 ? seen.size : target.getSize();
		if (size >= 4) return def;
		float stationNow = seen != null && seen.size > 0 ? seen.stationFP : stationStrength(target);
		float grown = ThreatFrontlines.tierStrength(target.getFaction(), ThreatFrontlines.tierForSize(size + 1));
		if (grown <= stationNow) return def;
		float sized = def - stationNow + grown;
		ThreatIncConfig.logQuiet("basegrowth" + target.getId(), "Strike sizing: " + target.getName() + " (size " + size + ") sized as size "
				+ (size + 1) + " - defence seen " + (int) def + ", its next station " + (int) grown + " for the " + (int) stationNow
				+ " seen: " + (int) sized);
		return sized;
	}

	/** The world's station in vanilla strength units (WarSimScript), 0 with none. */
	public static float stationStrength(MarketAPI market) {
		if (market == null || market.getStarSystem() == null || market.getPrimaryEntity() == null) return 0f;
		return WarSimScript.getStationStrength(market.getFaction(), market.getStarSystem(), market.getPrimaryEntity());
	}

	/**
	 * The defence a strike at the world meets, in vanilla strength units, as the
	 * swarm knows it. With its fog (ThreatSwarmIntel, docs/threat-fog.md) the
	 * figure it last saw there - Float.MAX_VALUE for a world it has never seen,
	 * which has no figure and is no strike candidate (strikeSeen); off, the live
	 * read (liveTargetDefence).
	 */
	protected static float targetDefence(MarketAPI target, java.util.Map<String, float[]> memo) {
		if (!ThreatSwarmIntel.enabled()) return liveTargetDefence(target, memo);
		ThreatSwarmIntel.Place seen = target != null ? ThreatSwarmIntel.place(target.getId()) : null;
		return seen != null ? seen.defenceFP : Float.MAX_VALUE;
	}

	/**
	 * The defence a strike at the world meets today, in vanilla strength units:
	 * the hostile fleets of its system and its station, as strikeOutweighed
	 * weighs them (the system's fleets memoised in {@code memo}, {Threat, enemy}).
	 * The swarm's eyes and scouts record it (ThreatSwarmIntel); its readers go
	 * through targetDefence.
	 */
	public static float liveTargetDefence(MarketAPI target, java.util.Map<String, float[]> memo) {
		StarSystemAPI system = target.getStarSystem();
		if (system == null) return 0f;
		// memo may be null: a single read (the swarm's sweep) memoises nothing
		float[] fleets = memo != null ? memo.get(system.getId()) : null;
		if (fleets == null) {
			FactionAPI threat = Global.getSector().getFaction(Factions.THREAT);
			fleets = new float[] { WarSimScript.getFactionStrength(threat, system),
					WarSimScript.getEnemyStrength(threat, system, true) };
			if (memo != null) memo.put(system.getId(), fleets);
		}
		return fleets[1] + WarSimScript.getStationStrength(target.getFaction(), system, target.getPrimaryEntity());
	}

	/**
	 * With the swarm's fog (ThreatSwarmIntel), whether it has seen the world: one
	 * never seen has no defence figure (targetDefence) and is no strike candidate
	 * until a scout or its eyes look. Off, every world.
	 */
	protected static boolean strikeSeen(MarketAPI market) {
		return !ThreatSwarmIntel.enabled() || ThreatSwarmIntel.place(market.getId()) != null;
	}

	/**
	 * Whether a strike at the world starts no war the hive is not ready for
	 * (2026-10-01): a faction mobilises the day its first world is struck
	 * (ThreatWarState.recordStrike), so before phase 3 - an armada-capable hive
	 * with a core world in reach - the swarm strikes only a faction at war with
	 * it already, one that has hurt it (a grudge, ThreatAlarm), or one that
	 * never mobilises (pirates, ownerless stations). ng1b's new hive struck the
	 * Hegemony at month 26 with six worlds; the Hegemony mobilised at 29 and
	 * razed it over the next eight years. The player's worlds are open at every
	 * phase (the user, 2026-10-11: a fledgling adversary whose mobilisation wakes
	 * no navy - struck as soon as seen and payable, outside the opening).
	 */
	public static boolean warOpen(MarketAPI market, int phase) {
		if (phase >= 3 || market == null || !ThreatWarState.enabled()) return true;
		if (market.isPlayerOwned()) return true;
		String factionId = market.getFactionId();
		// the cheap reads first: this runs per market per pick
		if (ThreatWarState.isAtWar(factionId) || ThreatAlarm.grudge(factionId) > 0f) return true;
		FactionAPI faction = Global.getSector().getFaction(factionId);
		return faction == null || faction.isNeutralFaction() || ThreatWarState.excluded(factionId);
	}

	/**
	 * Whether the war's opening still waits on the fund bar (strikeStagedOpenFP): no NPC faction has
	 * mobilised and none has struck at the hive (ThreatAlarm.npcAlarm). Attacked first means open now
	 * (the user, 2026-10-10): the swarm takes as long as it needs to open the war on its own terms, but a
	 * faction that attacks first is answered with what the fund holds. The player is outside the opening
	 * (the user, 2026-10-11): neither the player's mobilisation nor the player's grudge opens the war on
	 * the core - the player's worlds are struck on their own, sized to their defence (stagedPlan).
	 */
	public static boolean openingWaits() {
		return !ThreatWarState.npcAtWar() && ThreatAlarm.npcAlarm() <= 0f;
	}

	/** The strike gate's filters short of reach and weight: a world a strike may be aimed at now. */
	protected static boolean strikeAllowed(MarketAPI market) {
		if (!isStrikeableWorld(market)) return false;
		int phase = getPhase();
		if (phase < 3 && isCoreWorld(market)) return false;
		if (!warOpen(market, phase)) return false;
		if (market.isPlayerOwned() && ThreatIncData.daysSincePlayerStruck() < ThreatIncConfig.playerGraceDays()) {
			return false;
		}
		if (isActiveStrikeTarget(market)) return false;
		return ThreatSwarmScouts.swarmKnows(market) && strikeSeen(market);
	}

	/**
	 * The strike gate (2026-09-29, overnight run N4): vanilla's off-screen fight
	 * skips a raid whose target the defenders hold as strongly - the patrols,
	 * garrisons and relief guards in the system plus the world's station - and
	 * charges the raiders up to 75% for it; 17 of 24 strikes measured in N4
	 * landed nothing, 12 of 13 against forward bases. The swarm scouts what it
	 * strikes (ThreatSwarmScouts): a world whose system outweighs the strike by
	 * siegeBreakOffRatio - its swarms already there counted with it - is not
	 * picked. Knob: strikeDefenceGate. Weighed per world - the station is the world's.
	 */
	protected static boolean strikeOutweighed(MarketAPI target, float strikeStr, java.util.Map<String, float[]> memo) {
		if (!ThreatIncConfig.strikeDefenceGate() || target == null || target.getStarSystem() == null) return false;
		float ratio = ThreatIncConfig.siegeBreakOffRatio();
		if (ratio <= 0f) return false;
		String key = target.getId();
		StarSystemAPI system = target.getStarSystem();
		FactionAPI threat = Global.getSector().getFaction(Factions.THREAT);
		// the system's fleets once per pick; the station per world
		float[] fleets = memo.get(system.getId());
		if (fleets == null) {
			fleets = new float[] { WarSimScript.getFactionStrength(threat, system),
					WarSimScript.getEnemyStrength(threat, system, true) };
			memo.put(system.getId(), fleets);
		}
		float ours = strikeStr + fleets[0];
		// the defence as the swarm knows it (targetDefence): in its fog the figure
		// last seen there; off, the live read above
		float def = targetDefence(target, memo);
		boolean out = def >= ours * ratio;
		if (out) {
			ThreatIncConfig.logQuiet("strikegate:" + key, "Strike gate: " + target.getName() + " passed over, defence "
					+ (int) def + " against a strike of " + (int) ours + " (vanilla units)");
		}
		return out;
	}

	/**
	 * A world the swarm could ever send a strike at: inhabited, size 3+, not
	 * the hive's own, and killable. The engine refuses the killing blow on
	 * story-critical worlds, and an annihilation doctrine has no use for a
	 * target it cannot kill - unless the player has opted into breaking
	 * vanilla storylines. Shared by the target picker and the phase gate so
	 * "core worlds in reach" means a world a strike could actually go to.
	 */
	protected static boolean isStrikeableWorld(MarketAPI market) {
		if (market.getStarSystem() == null || market.getPrimaryEntity() == null) return false;
		if (ThreatMapFog.hidden(market)) return false;
		if (Factions.THREAT.equals(market.getFactionId())) return false;
		if (market.getMemoryWithoutUpdate().getBoolean(ThreatColonyManager.COLONY_FLAG)) return false;
		if (market.getMemoryWithoutUpdate().getBoolean(ThreatOccupation.GUTTED_KEY)) return false; // eaten bare and left (consumption, 2026-10-28)
		// frontline outposts start at size 1 and are targets from the first day
		if (market.getSize() < 3 && !ThreatFrontlines.isOutpost(market)) return false;
		if (!ThreatIncConfig.destroyStoryCritical() && Misc.isStoryCritical(market)) return false;
		return true;
	}

	/** Size 6+ is a core world: the strike budget it takes rivals core defenses. */
	protected static boolean isCoreWorld(MarketAPI market) {
		return market.getSize() >= 6;
	}

	/**
	 * Whether an armada-capable hive could actually reach a core world: some
	 * strikeable size-6+ market sits within its fuel range - the same gate
	 * pickStrikeTarget applies, so phase 3 is never announced while every
	 * core world is beyond what the hive's fuel buys.
	 */
	protected static boolean coreWorldInReach(MarketAPI staging) {
		StarSystemAPI source = staging.getStarSystem();
		if (source == null) return false;
		// billed reach (ThreatReach): a core world the stock fuels a swarm to and back
		boolean billed = ThreatReach.enabled();
		float rangeLY = billed ? Float.MAX_VALUE : ThreatColonyManager.fuelRangeLY(staging);
		if (rangeLY <= 0f) return false;
		float swarmFP = billed ? ThreatPosture.oneSwarmFP(staging) : 0f;
		for (MarketAPI market : Global.getSector().getEconomy().getMarketsCopy()) {
			if (!isCoreWorld(market) || !isStrikeableWorld(market)) continue;
			// pickStrikeTarget's own gate: a world its scouts have not charted is not in reach
			if (!ThreatSwarmScouts.swarmKnows(market) || !strikeSeen(market)) continue;
			float d = Misc.getDistanceLY(source.getLocation(), market.getStarSystem().getLocation());
			if (d > rangeLY) continue;
			if (billed && !ThreatFuel.canPay(ThreatFuel.passage(swarmFP, d, true))) continue;
			return true;
		}
		return false;
	}

	// ------------------------------------------------------------------
	// phases, bookkeeping, helpers
	// ------------------------------------------------------------------

	public static int getPhase() {
		if (!ThreatIncData.isStarted()) return 0;

		// phases are CAPABILITY, not calendar. Phase 2 the moment some colony
		// could actually stage a strike (strike-sized, forged, fueled); phase 3
		// when some colony can field a full-budget armada - core-world-sized
		// (its size-squared strike budget rivals core defenses) with a
		// near-nominal hull economy - AND a core world sits within its fuel
		// range (coreWorldInReach), so the label is literally true. Both can
		// REGRESS: burn their forges, cut their fuel, shrink their colonies,
		// and the sector's danger level genuinely drops - the escalation is
		// theirs to earn and yours to undo.
		boolean canStrike = false;
		boolean canStrikeCore = false;
		for (MarketAPI market : ThreatIncData.getAllLiveColonyMarkets()) {
			if (market.getSize() < ThreatIncConfig.strikeMinSize()) continue;
			if (!ThreatColonyManager.coreStands(market)) continue;
			if (!ThreatColonyManager.hasOperationalFuel(market)) continue;
			canStrike = true;
			if (isCoreWorld(market)
					&& ThreatColonyManager.shipSupplyMult(market)
							>= ThreatColonyManager.STABLE_SHIP_SUPPLY_MULT
					&& coreWorldInReach(market)) {
				canStrikeCore = true;
				break;
			}
		}
		if (canStrikeCore && ThreatIncConfig.phase3Enabled()) return 3;
		if (canStrike) return 2;
		return 1;
	}

	/**
	 * Every faction mobilises once the swarm reaches mobiliseAtPhase, struck or
	 * not; off (0) by default since 2026-10-05, the user: "They only mobilise
	 * when they are attacked" (before: 3, the user, 2026-10-02; run hw4c: the Diktat, first
	 * struck in phase 3, mobilised that day and lost Sindria within the month;
	 * simulator round 27: worlds lost 9 -> 5, docs/war-sim-calibration.md 9).
	 * The player's faction is excepted: mobilising is their choice, on the board.
	 * One notice names every faction it moved.
	 */
	protected void mobiliseAtPhase() {
		int at = ThreatIncConfig.mobiliseAtPhase();
		if (at <= 0 || !ThreatWarState.enabled() || getPhase() < at) return;
		java.util.Set<String> owners = new java.util.LinkedHashSet<String>();
		for (MarketAPI market : Global.getSector().getEconomy().getMarketsCopy()) {
			if (market.getStarSystem() == null || market.getPrimaryEntity() == null) continue;
			if (market.isPlayerOwned() || market.getFactionId() == null) continue;
			if (Factions.THREAT.equals(market.getFactionId()) || ThreatWarState.isAtWar(market.getFactionId())) continue;
			owners.add(market.getFactionId());
		}
		if (owners.isEmpty()) return;
		ThreatNotice n = null;
		for (String id : owners) {
			FactionAPI faction = Global.getSector().getFaction(id);
			if (faction == null || faction.isPlayerFaction()) continue;
			if (ThreatWarState.mobilise(faction, "the swarm reached phase " + at, false) == null) continue;
			if (n == null) n = ThreatNotice.titled("Sector Mobilised");
			n.line("%s has mobilised for war against the Threat.", ThreatNotice.faction(faction));
		}
		if (n != null) n.send();
	}

	protected void checkPhaseAnnouncements() {
		if (getPhase() >= 3 && !ThreatIncData.isPhase3Announced()) {
			// no notice (the user, 2026-10-05): nobody knows of the swarm until the first attack
			ThreatIncData.setPhase3Announced();
		}
	}

	public static final String KEY_RESPONSES = "threatinc_activeResponses";

	@SuppressWarnings("unchecked")
	public static List<Object> getResponseList() {
		Object val = Global.getSector().getPersistentData().get(KEY_RESPONSES);
		if (!(val instanceof List)) {
			val = new ArrayList<Object>();
			Global.getSector().getPersistentData().put(KEY_RESPONSES, val);
		}
		return (List<Object>) val;
	}

	public static int countActiveResponses() {
		int count = 0;
		List<Object> list = getResponseList();
		List<Object> dead = new ArrayList<Object>();
		for (Object curr : list) {
			if (curr instanceof ThreatResponseIntel && ((ThreatResponseIntel) curr).isFleetActive()) {
				count++;
			} else {
				dead.add(curr);
			}
		}
		list.removeAll(dead);
		return count;
	}

	protected MarketAPI findResponseBase(FactionAPI faction, StarSystemAPI hiveSystem) {
		MarketAPI best = null;
		float bestDist = Float.MAX_VALUE;
		for (MarketAPI market : Global.getSector().getEconomy().getMarketsCopy()) {
			if (market.getFaction() != faction) continue;
			if (market.getStarSystem() == null || market.getPrimaryEntity() == null) continue;
			if (!isBase(market)) continue;
			float d = Misc.getDistanceLY(market.getStarSystem().getLocation(), hiveSystem.getLocation());
			if (d > expeditionRangeLY(market)) continue;
			if (d < bestDist) {
				bestDist = d;
				best = market;
			}
		}
		return best;
	}

	/**
	 * How far a colony can send a task force or siege expedition: the fuel
	 * available there times strikeLYPerFuel - the same rule the hive's strikes
	 * run on (ThreatColonyManager.fuelRangeLY). A size-8 Hegemony world fed by
	 * Sindria reaches deep; a player colony capped at size 6 reaches what its
	 * own fuel supply buys; a world with no fuel sends nothing. Replaced the
	 * flat threatinc_responseRangeLY in Sept 2026 so both sides played by one
	 * rule - until the hive's reach became its bill (ThreatReach, billedReach),
	 * and then the factions' too (2026-10-01, humanBilledReach): a faction base
	 * reaches as far as its war reserve and its donors pay a siege flotilla's
	 * passage and supplies there and back (ThreatReach.baseRangeLY) - a forward
	 * base from the day it holds stock, no military structure needed. The
	 * player's worlds keep the fuel radius (their own rules, ThreatAidCapacity).
	 */
	public static float expeditionRangeLY(MarketAPI base) {
		if (base != null && ThreatReach.factionsBilled() && !base.isPlayerOwned()
				&& !Factions.THREAT.equals(base.getFactionId())) {
			return ThreatReach.baseRangeLY(base);
		}
		// fuel available, capped by what the base's fleets can carry
		// (ThreatColonyManager.expeditionFuelCapacity)
		return ThreatColonyManager.fuelRangeLY(base);
	}

	/** A military structure: what fields fleets. Static so the mission board can ask the same question the purge logic does. */
	protected static boolean hasMilitary(MarketAPI market) {
		// by id or a mod's tier above it (ThreatReserves.industryOrUpgrade): an upgrade replaces the vanilla industry's id
		return ThreatReserves.industryOrUpgrade(market, com.fs.starfarer.api.impl.campaign.ids.Industries.PATROLHQ) != null
				|| ThreatReserves.industryOrUpgrade(market, com.fs.starfarer.api.impl.campaign.ids.Industries.MILITARYBASE) != null
				|| ThreatReserves.industryOrUpgrade(market, com.fs.starfarer.api.impl.campaign.ids.Industries.HIGHCOMMAND) != null;
	}

	/**
	 * A BASE: a military structure to field fleets AND a functional Waystation
	 * to stock and ship them (ThreatReserves.hasDepot). Every pick of a
	 * colony to sail from, stage at or ship to asks this; whether a faction
	 * is in reach of a hive at all (ThreatWarState.hiveInReach) asks only
	 * hasMilitary, since an NPC faction's mobilisation is what builds its
	 * Waystations. A forward base (ThreatFrontlines link) is a base from its
	 * founding (2026-09-30): its station and garrison field fleets and its
	 * Waystation holds the stock. Held to a Patrol HQ, which a link builds only
	 * at size 3 with military imports, the nearest base to a hive stayed a core
	 * world 30+ ly out - Chicomoztoc staged Gamma Shevar and Thrial - and the
	 * links the front was founded for staged nothing.
	 */
	protected static boolean isBase(MarketAPI market) {
		return market != null && (hasMilitary(market) || ThreatFrontlines.isOutpost(market))
				&& ThreatReserves.hasDepot(market);
	}

	@SuppressWarnings("unchecked")
	public static List<Object> getStrikeList() {
		Object val = Global.getSector().getPersistentData().get(KEY_STRIKES);
		if (!(val instanceof List)) {
			val = new ArrayList<Object>();
			Global.getSector().getPersistentData().put(KEY_STRIKES, val);
		}
		return (List<Object>) val;
	}

	public static int countActiveStrikes() {
		return countActiveFGIs(getStrikeList());
	}

	/**
	 * Whether an active strike is already aimed at this market. Two staging
	 * systems picking targets independently must not dogpile one world - the
	 * concurrency cap is meant to spread the pressure, not stack it.
	 */
	protected static boolean isActiveStrikeTarget(MarketAPI market) {
		for (Object curr : getStrikeList()) {
			if (!(curr instanceof ThreatStrikeFGI)) continue;
			ThreatStrikeFGI strike = (ThreatStrikeFGI) curr;
			if (strike.isEnded() || strike.isEnding()) continue;
			if (strike.getParams() != null && strike.getParams().raidParams != null
					&& strike.getParams().raidParams.allowedTargets.contains(market)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Whether this colony is the staging world of a strike currently in flight
	 * (launchStrike sets params.source to the staging market). The immediate
	 * mission board treats such a world as the sector's problem RIGHT NOW - see
	 * {@link ThreatMissionIntel#immediateThreatMult}.
	 */
	public static boolean isActiveStrikeSource(MarketAPI market) {
		if (market == null) return false;
		for (Object curr : getStrikeList()) {
			if (!(curr instanceof ThreatStrikeFGI)) continue;
			ThreatStrikeFGI strike = (ThreatStrikeFGI) curr;
			if (strike.isEnded() || strike.isEnding()) continue;
			// unseen (ThreatStrikeFGI.undetected): the mission board reads this
			if (strike.isHidden()) continue;
			if (strike.getParams() != null && strike.getParams().source != null
					&& market.getId().equals(strike.getParams().source.getId())) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Bombardment passes an expedition may deliver PER WORLD. Always one under
	 * the sweep doctrine (every world in the target system, each at most once);
	 * kept as a method because {@link #upgradeInFlightStrikes} uses it to clamp
	 * strikes launched under earlier, heavier doctrines.
	 */
	public static int strikeSatPasses(int stagingSize) {
		return 1;
	}

	/**
	 * Passes a ground-doctrine siege or strike has per world: one that softens,
	 * one that lands, and one for every fleet's cargo to top the front up with.
	 * What is aboard and the payload days bound what the passes do - a pass
	 * with nothing to land spends itself on nothing - so the count only has to
	 * be finite, as vanilla's autoresolve runs every pass at once (2026-09-29:
	 * siegePassesPerColony 4 and strikePassesPerColony 3 left the cargo of
	 * every fleet past the third or fourth aboard). Never fewer than those were
	 * for the smallest expeditions.
	 */
	public static int expeditionPasses(int fleets) {
		return Math.max(1, fleets) + 2;
	}

	/**
	 * Fleets of a strike currently PREPARING at this colony - the mustered
	 * swarms re-embodying in orbit before departure; 0 if none. Lets the
	 * infestation intel show where the "missing" Defense Swarms went.
	 */
	public static int preparingStrikeFleetCount(MarketAPI market) {
		if (market == null) return 0;
		for (Object curr : getStrikeList()) {
			if (!(curr instanceof ThreatStrikeFGI)) continue;
			ThreatStrikeFGI strike = (ThreatStrikeFGI) curr;
			if (strike.isEnded() || strike.isEnding() || strike.isAborted()) continue;
			// unseen (ThreatStrikeFGI.undetected): the board reads this
			if (strike.isHidden()) continue;
			if (!strike.isPreparing()) continue;
			if (strike.getParams() == null || strike.getParams().source == null) continue;
			if (!market.getId().equals(strike.getParams().source.getId())) continue;
			return strike.getParams().fleetSizes.size();
		}
		return 0;
	}

	/** Whether some strike staged from this colony is still in its recall window. */
	public static boolean hasPreparingStrikeFrom(MarketAPI market) {
		if (market == null) return false;
		for (Object curr : getStrikeList()) {
			if (!(curr instanceof ThreatStrikeFGI)) continue;
			ThreatStrikeFGI strike = (ThreatStrikeFGI) curr;
			if (strike.isEnded() || strike.isEnding() || strike.isAborted()) continue;
			// unseen (ThreatStrikeFGI.undetected): the mission board reads this
			if (strike.isHidden()) continue;
			if (!strike.isPreparing()) continue;
			if (strike.getParams() != null && strike.getParams().source != null
					&& market.getId().equals(strike.getParams().source.getId())) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Recalls every in-flight strike staged from the given colony - the
	 * counterplay mirror of the launch. An expedition is fabricated, fueled and
	 * sustained by its staging forge; vanilla offers the same lever for raids
	 * (disrupting a raid's source military market aborts it - see
	 * {@code FleetGroupIntel.isSourceFunctionalMilitaryMarket}), but that check
	 * is keyed to Military Base/High Command industries hive colonies never
	 * run, so it can't fire for strikes. The hive's anchor is the forge colony:
	 * raid its forge into disruption, bombard the colony, or erase it outright,
	 * and the expedition breaks off (vanilla abort - the fleets withdraw),
	 * stillborn: what it mustered and paid is forfeit (markStillborn).
	 *
	 * Cause is attributed by the hostile-act/deciv hooks that call this rather
	 * than by watching disruption state, so the recall names what actually
	 * happened (a raid, a bombardment, the colony's destruction) instead of
	 * inferring it after the fact.
	 */
	public static void abortStrikesFrom(String marketId, String marketName, String cause) {
		if (marketId == null || !ThreatIncConfig.strikeRecallEnabled()) return;
		for (Object curr : getStrikeList()) {
			if (!(curr instanceof ThreatStrikeFGI)) continue;
			ThreatStrikeFGI strike = (ThreatStrikeFGI) curr;
			if (strike.isEnded() || strike.isEnding() || strike.isAborted()) continue;
			if (strike.isSucceeded()) continue;
			// the recall window is the PREPARATION phase only (same rule as
			// Commerce Wars enforcement strikes): break the forge while the
			// expedition is being fabricated and it is stillborn, but a fleet
			// already in flight is autonomous and flies on regardless
			if (!strike.isPreparing()) continue;
			if (strike.getParams() == null || strike.getParams().source == null) continue;
			if (!marketId.equals(strike.getParams().source.getId())) continue;
			// stillborn: the hive loses what it mustered and paid - no refund when
			// it ends, and fleets already in orbit leave unbound (2026-09-29
			// review: it was re-banked in full, so breaking the forge only
			// delayed the strike). Marked before the abort sends them off
			strike.markStillborn();
			strike.abort();
			ThreatColonyManager.announce(ThreatNotice.titled("Expedition Stillborn").good()
					.line("The Threat expedition being fabricated at %s is stillborn.", marketName)
					.line("%s has broken the forge before the fleets could depart.", cause));
			ThreatIncConfig.log("Strike recalled in preparation (" + cause + "): staged from "
					+ marketName);
		}
	}

	/**
	 * HOME UNDER ATTACK (the user, 2026-10-20: "the fleets are supposed to defend homeworlds first"): every siege
	 * expedition the faction has running turns home - its hulls return to the pool on arrival (ThreatPurgeFGI
	 * refundOnReturn / ThreatReturns) for the relief that breaks the orbit over the invaded world. Called each
	 * relief pass while ThreatGroundFronts.homeUnderAttack holds; an expedition already ending is left alone.
	 * hw242: the humans' sieges sailed on (444-1,285 a game) while their worlds fell under a swarm orbit the relief
	 * fleets were too few to break. Only a siege that has just sailed turns home: one recallSiegeMaxProgress or
	 * more of the way to its target commits (the user 2026-10-20: "offence is still a form of defence and time
	 * wasted is a net loss" - hw248b recalled 17 of its 19 sieges), logged quietly once a siege.
	 */
	public static int recallSiegesOf(String factionId, String why) {
		if (factionId == null) return 0;
		int n = 0;
		float commitAt = ThreatIncConfig.recallSiegeMaxProgress();
		for (Object curr : getPurgeList()) {
			if (!(curr instanceof ThreatPurgeFGI)) continue;
			ThreatPurgeFGI purge = (ThreatPurgeFGI) curr;
			if (purge.isEnded() || purge.isEnding() || purge.isAborted() || purge.getFaction() == null) continue;
			if (!factionId.equals(purge.getFaction().getId())) continue;
			com.fs.starfarer.api.campaign.StarSystemAPI system = purge.targetSystem();
			float progress = siegeProgress(purge);
			if (progress >= commitAt) {
				ThreatIncConfig.logQuiet("siege-commits:" + factionId + ":" + (system != null ? system.getId() : "hive"),
						"Home under attack: " + factionId + " commits its siege of "
						+ (system != null ? system.getName() : "a hive") + " - " + (int) (progress * 100f) + "% of the way");
				continue;
			}
			purge.setFailedButNotDefeated(true);
			purge.abort();
			n++;
			ThreatNotice.titled("Siege Recalled").icon(purge.getFaction()).fleetOp(purge.opActor())
					.line("%s siege of the %s turns home.", ThreatNotice.faction(purge.getFaction()),
							system != null ? system.getNameWithLowercaseTypeShort() : "hive")
					.line("%s", why).send();
			ThreatIncConfig.log("Home under attack: " + factionId + " recalls its siege of "
					+ (system != null ? system.getName() : "a hive") + " at " + (int) (progress * 100f) + "% of the way"
					+ (purge.isSpawnedFleets() ? "" : " (unspawned)") + " - " + why);
		}
		return n;
	}

	/**
	 * How far along its voyage a siege expedition is, 0 (nothing spawned, or still at its base) to 1 (a fleet in
	 * the target system), by its lead fleet's hyperspace position between the base and the target system.
	 */
	static float siegeProgress(ThreatPurgeFGI purge) {
		com.fs.starfarer.api.campaign.StarSystemAPI system = purge.targetSystem();
		if (system == null || !purge.isSpawnedFleets() || purge.getFleets() == null) return 0f;
		MarketAPI base = purge.sourceBase();
		org.lwjgl.util.vector.Vector2f from = base != null ? base.getLocationInHyperspace() : null;
		org.lwjgl.util.vector.Vector2f to = system.getLocation();
		if (from == null || to == null) return 0f;
		float whole = Misc.getDistance(from, to);
		float best = 0f;
		for (CampaignFleetAPI fleet : purge.getFleets()) {
			if (fleet == null || !fleet.isAlive()) continue;
			if (fleet.getContainingLocation() == system) return 1f;
			if (whole <= 1f) return 1f;
			org.lwjgl.util.vector.Vector2f at = fleet.getLocationInHyperspace();
			if (at == null) continue;
			float p = 1f - Misc.getDistance(at, to) / whole;
			best = Math.max(best, Math.max(0f, Math.min(1f, p)));
		}
		return best;
	}

	/** Factions with a siege expedition still running against a colony of the system. */
	public static java.util.Set<String> siegeFactionsIn(String systemId) {
		java.util.Set<String> result = new java.util.HashSet<String>();
		if (systemId == null) return result;
		for (Object curr : getPurgeList()) {
			if (!(curr instanceof GenericRaidFGI)) continue;
			GenericRaidFGI purge = (GenericRaidFGI) curr;
			if (purge.isEnded() || purge.isEnding() || purge.getFaction() == null) continue;
			if (purge.getParams() == null || purge.getParams().raidParams == null) continue;
			for (MarketAPI target : purge.getParams().raidParams.allowedTargets) {
				if (target != null && target.getStarSystem() != null && ThreatPurgeFGI.takes(purge, target)
						&& systemId.equals(target.getStarSystem().getId())) {
					result.add(purge.getFaction().getId());
					break;
				}
			}
		}
		return result;
	}

	/** The worlds the faction's running siege of the system is fighting (its purge's targets); empty with none. */
	public static java.util.List<MarketAPI> siegeTargetsOf(String factionId, String systemId) {
		java.util.List<MarketAPI> result = new ArrayList<MarketAPI>();
		if (factionId == null || systemId == null) return result;
		for (Object curr : getPurgeList()) {
			if (!(curr instanceof GenericRaidFGI)) continue;
			GenericRaidFGI purge = (GenericRaidFGI) curr;
			if (purge.isEnded() || purge.isEnding() || purge.getFaction() == null) continue;
			if (!factionId.equals(purge.getFaction().getId())) continue;
			if (purge.getParams() == null || purge.getParams().raidParams == null) continue;
			for (MarketAPI target : purge.getParams().raidParams.allowedTargets) {
				if (target != null && target.getStarSystem() != null && ThreatPurgeFGI.takes(purge, target)
						&& systemId.equals(target.getStarSystem().getId())) {
					result.add(target);
				}
			}
		}
		return result;
	}

	/**
	 * Stands down every in-flight purge expedition whose ENTIRE target list is
	 * dead. A purge campaigns through its whole system: one colony dying -
	 * even to the expedition's own bombardment - is progress, not completion,
	 * so the fleets press on to the next target and only stand down when no
	 * target remains (or they are destroyed). Flying on to saturation-bombard
	 * decivilized husks is nonsense, hence the cleanup. Unconditional (not
	 * gated on strikeRecallEnabled - this is target-validity cleanup, not
	 * player counterplay).
	 */
	public static void abortPurgesAgainst(String marketId, String marketName, String cause) {
		if (marketId == null) return;
		for (Object curr : getPurgeList()) {
			if (!(curr instanceof GenericRaidFGI)) continue;
			GenericRaidFGI purge = (GenericRaidFGI) curr;
			if (purge.isEnded() || purge.isEnding() || purge.isAborted()) continue;
			if (purge.isSucceeded()) continue;
			if (purge.getParams() == null || purge.getParams().raidParams == null) continue;
			// a grand fleet's leg ends on its own when its worlds are gone (the daily siege's "gone", the live
			// stage's run-out) and ThreatGrandFleets.legDone counts them and sails on; this abort credited it
			// nothing and sent it home (run gf3, every kill)
			if (purge instanceof ThreatPurgeFGI && ((ThreatPurgeFGI) purge).isGrandFleet()) continue;
			boolean containsDead = false;
			boolean anyAlive = false;
			for (MarketAPI target : purge.getParams().raidParams.allowedTargets) {
				if (target == null) continue;
				if (marketId.equals(target.getId())) containsDead = true;
				if (ThreatIncData.resolveColonyMarket(target.getId()) != null) anyAlive = true;
			}
			// the campaign continues while any listed colony still lives
			if (!containsDead || anyAlive) continue;
			// abort() -> finish(true) leaves the intel rendering as "Defeated"
			// ("...forces have been defeated and any remaining ships are
			// retreating in disarray") - wrong here: nobody beat these fleets,
			// their target simply ceased to exist. Flag it failed-but-not-defeated
			// first so vanilla titles it "- Failed" and reads "...are withdrawing."
			purge.setFailedButNotDefeated(true);
			purge.abort();
			ThreatNotice.titled("Expedition Stands Down").icon(purge.getFaction())
					.fleetOp(purge instanceof ThreatPurgeFGI ? ((ThreatPurgeFGI) purge).opActor() : purge.getFaction())
					.line("%s expedition is standing down.", ThreatNotice.faction(purge.getFaction()))
					.line("%s leaves it nothing to burn.", cause)
					.send();
			ThreatIncConfig.log("Purge expedition standing down (" + cause + "): last target "
					+ marketName + " destroyed, system purged");
		}
	}

	/**
	 * Catch-all for expeditions orphaned outside the event hooks: purges whose
	 * target colony is already gone, and strikes whose staging colony is
	 * already gone. The hooks in pollColonies fire at the moment of death, but
	 * a save can hold an orphan from before those hooks existed, or from a
	 * death that happened while the mod was disabled - this sweep, run from
	 * the fast-cadence upkeep, retires them on load.
	 */
	protected static void sweepOrphanedExpeditions() {
		for (Object curr : new ArrayList<Object>(getPurgeList())) {
			if (!(curr instanceof GenericRaidFGI)) continue;
			GenericRaidFGI purge = (GenericRaidFGI) curr;
			if (purge.isEnded() || purge.isEnding() || purge.isAborted()) continue;
			if (purge.isSucceeded()) continue;
			if (purge.getParams() == null || purge.getParams().raidParams == null) continue;
			boolean anyAlive = false;
			String deadName = null;
			for (MarketAPI target : purge.getParams().raidParams.allowedTargets) {
				if (target == null) continue;
				if (ThreatIncData.resolveColonyMarket(target.getId()) != null) {
					anyAlive = true;
					break;
				}
				deadName = target.getName();
			}
			if (anyAlive || deadName == null) continue;
			abortPurgesAgainst(firstTargetId(purge), deadName, "the colony's destruction");
		}

		if (ThreatIncConfig.strikeRecallEnabled()) {
			for (Object curr : new ArrayList<Object>(getStrikeList())) {
				if (!(curr instanceof ThreatStrikeFGI)) continue;
				ThreatStrikeFGI strike = (ThreatStrikeFGI) curr;
				if (strike.isEnded() || strike.isEnding() || strike.isAborted()) continue;
				if (strike.isSucceeded()) continue;
				if (!strike.isPreparing()) continue; // departed = autonomous
				if (strike.getParams() == null || strike.getParams().source == null) continue;
				MarketAPI source = strike.getParams().source;
				if (ThreatIncData.resolveColonyMarket(source.getId()) != null) continue;
				abortStrikesFrom(source.getId(), source.getName(), "the colony's destruction");
			}
		}
	}

	/**
	 * Clamps in-flight SATURATION strikes to the sweep doctrine's one pass per
	 * world. The serialized FGRaidAction reads its params object live - the
	 * very instance getParams().raidParams holds - so lowering the quota here
	 * changes the expedition's behavior mid-flight. Only ever clamps DOWN:
	 * saturation strikes launched under earlier doctrines (vanilla's punitive
	 * 2, the annihilation cap of 10, the exact-kill retrofit, or the
	 * size-tiered pass counts) are cut to one pass per world; tactical strikes
	 * are already the low tier and are left alone.
	 *
	 * <p>Ground-doctrine strikes (no bombardment type set) are left alone too:
	 * their passes are the siege itself - soften, land, reinforce - and are
	 * counted by expeditionPasses, not by this clamp.
	 */
	protected static void upgradeInFlightStrikes() {
		for (Object curr : getStrikeList()) {
			if (!(curr instanceof ThreatStrikeFGI)) continue;
			ThreatStrikeFGI strike = (ThreatStrikeFGI) curr;
			if (strike.isEnded() || strike.isEnding() || strike.isAborted()) continue;
			if (strike.getParams() == null || strike.getParams().raidParams == null) continue;
			if (strike.getParams().raidParams.bombardment == null) continue;
			if (strike.getParams().raidParams.bombardment == BombardType.TACTICAL) continue;

			MarketAPI source = strike.getParams().source;
			MarketAPI live = source != null
					? ThreatIncData.resolveColonyMarket(source.getId()) : null;
			int stagingSize = live != null ? live.getSize()
					: (source != null ? source.getSize() : 4);
			int passes = strikeSatPasses(stagingSize);
			if (strike.getParams().raidParams.raidsPerColony > passes) {
				strike.getParams().raidParams.raidsPerColony = passes;
				ThreatIncConfig.log("In-flight strike clamped to " + passes
						+ " saturation pass(es) (staging size " + stagingSize + ")");
			}
		}
	}

	/**
	 * Removes duplicate "X - Destroyed" / "X - Decivilized" intel entries:
	 * same entity, same title, posted within days of each other. The
	 * duplicates came from the first in-flight retrofit (surplus bombardment
	 * passes re-ran DecivTracker.decivilize on an already-dead market, and
	 * each call posts its own DecivIntel); this sweep also heals saves that
	 * already carry the spam. The time window keeps a legitimate repeat -
	 * a world recolonized and killed again much later - untouched.
	 */
	protected static void dedupDecivIntel() {
		java.util.Map<String, Long> seen = new HashMap<String, Long>();
		for (Object curr : new ArrayList<Object>(Global.getSector().getIntelManager()
				.getIntel(com.fs.starfarer.api.impl.campaign.intel.deciv.DecivIntel.class))) {
			com.fs.starfarer.api.impl.campaign.intel.deciv.DecivIntel intel =
					(com.fs.starfarer.api.impl.campaign.intel.deciv.DecivIntel) curr;
			SectorEntityToken where = intel.getMapLocation(null);
			String key = (where != null ? where.getId() : "?") + "|" + intel.getName();
			Long ts = intel.getPlayerVisibleTimestamp();
			if (!seen.containsKey(key)) {
				seen.put(key, ts);
				continue;
			}
			Long first = seen.get(key);
			if (ts != null && first != null) {
				float daysApart = Math.abs(
						Global.getSector().getClock().getElapsedDaysSince(first)
						- Global.getSector().getClock().getElapsedDaysSince(ts));
				if (daysApart > 60f) {
					seen.put(key, ts);
					continue;
				}
			}
			Global.getSector().getIntelManager().removeIntel(intel);
			ThreatIncConfig.log("Removed duplicate deciv intel: " + intel.getName());
		}
	}

	protected static String firstTargetId(GenericRaidFGI purge) {
		for (MarketAPI target : purge.getParams().raidParams.allowedTargets) {
			if (target != null) return target.getId();
		}
		return null;
	}

	@SuppressWarnings("unchecked")
	public static List<Object> getPurgeList() {
		Object val = Global.getSector().getPersistentData().get(KEY_PURGES);
		if (!(val instanceof List)) {
			val = new ArrayList<Object>();
			Global.getSector().getPersistentData().put(KEY_PURGES, val);
		}
		return (List<Object>) val;
	}

	/**
	 * ENDED EXPEDITIONS LEAVE THE SAVE (2026-12-14): the list was pruned only by countActivePurges, which nothing has
	 * called since the council's concurrency cap went, so every siege expedition ever launched stayed in the save with
	 * its action records (hw343b, war day 3,072: 147 ended of 155 launched, 2.2 MB) and every loop over the list walked
	 * them. Once a day (ThreatGrandFleets.daily). A play's own expedition stays: ThreatPlays.purgeOf reads it after its end.
	 */
	public static void pruneEndedPurges() {
		List<Object> list = getPurgeList();
		int before = list.size();
		for (java.util.Iterator<Object> it = list.iterator(); it.hasNext();) {
			Object curr = it.next();
			if (!(curr instanceof FleetGroupIntel)) {
				it.remove();
				continue;
			}
			if (!((FleetGroupIntel) curr).isEnded()) continue;
			if (curr instanceof ThreatPurgeFGI && ((ThreatPurgeFGI) curr).getPlayId() != null) continue;
			it.remove();
		}
		if (list.size() < before) {
			ThreatIncConfig.logQuiet("purgeprune", "Expeditions: " + (before - list.size()) + " ended expedition(s) off the list, " + list.size() + " kept");
		}
	}

	/**
	 * ENDED STRIKES AND TASK FORCES LEAVE THE SAVE (2026-12-16): the purge list's fix (pruneEndedPurges) left these two
	 * alone. hw375b at war day 3,802 held 191 strikes, 169 of them ended, and 138 task forces: 4.3 MB of a 29 MB save.
	 * Every reader of either list skips an ended one. Once a day (ThreatGrandFleets.daily).
	 */
	public static void pruneEndedOperations() {
		pruneEnded(getStrikeList(), "strike(s)", "strikeprune");
		pruneEnded(getResponseList(), "task force(s)", "responseprune");
	}

	/** Drops every ended intel from a list of the save's. */
	protected static void pruneEnded(List<Object> list, String what, String logKey) {
		int before = list.size();
		for (java.util.Iterator<Object> it = list.iterator(); it.hasNext();) {
			Object curr = it.next();
			if (!(curr instanceof com.fs.starfarer.api.impl.campaign.intel.BaseIntelPlugin)
					|| ((com.fs.starfarer.api.impl.campaign.intel.BaseIntelPlugin) curr).isEnded()) it.remove();
		}
		if (list.size() < before) {
			ThreatIncConfig.logQuiet(logKey, "Operations: " + (before - list.size()) + " ended " + what + " off the list, " + list.size() + " kept");
		}
	}

	public static int countActivePurges() {
		return countActiveFGIs(getPurgeList());
	}

	protected static int countActiveFGIs(List<Object> list) {
		int count = 0;
		List<Object> dead = new ArrayList<Object>();
		for (Object curr : list) {
			if (curr instanceof FleetGroupIntel) {
				FleetGroupIntel fgi = (FleetGroupIntel) curr;
				if (!fgi.isEnded() && !fgi.isEnding()) {
					// the player's paid operations stay in the list (for abort/
					// sweep lifecycle) but don't consume the NPC concurrency cap
					boolean playerOp = fgi instanceof ThreatPurgeFGI
							&& ((ThreatPurgeFGI) fgi).isPlayerCommissioned();
					if (!playerOp) count++;
				} else {
					dead.add(curr);
				}
			} else {
				dead.add(curr);
			}
		}
		list.removeAll(dead);
		return count;
	}

	protected StarSystemAPI getSystem(String systemId) {
		for (StarSystemAPI system : Global.getSector().getStarSystems()) {
			if (system.getId().equals(systemId)) return system;
		}
		return null;
	}

	/**
	 * Keeps one map-visible intel marker per infested system: adds missing
	 * markers, removes markers for systems that have been cleansed.
	 */
	protected void syncSystemMarkers() {
		// outside debug mode, a system's marker exists only once the player has
		// actually DISCOVERED the infestation - visited the system, or had it
		// found by any faction (ThreatScouts). Debug mode shows everything.
		boolean debug = ThreatIncConfig.debugMode();
		java.util.Set<String> marked = new java.util.LinkedHashSet<String>();
		List<Object> stale = new ArrayList<Object>();

		for (Object curr : Global.getSector().getIntelManager().getIntel(InfestedSystemIntel.class)) {
			InfestedSystemIntel marker = (InfestedSystemIntel) curr;
			String id = marker.getSystemId();
			if (!ThreatIncData.stages().containsKey(id)
					|| (!debug && !ThreatIncData.discoveredSystems().contains(id))) {
				stale.add(marker);
			} else {
				marked.add(id);
			}
		}
		for (Object curr : stale) {
			Global.getSector().getIntelManager().removeIntel((com.fs.starfarer.api.campaign.comm.IntelInfoPlugin) curr);
		}

		for (String systemId : ThreatIncData.stages().keySet()) {
			if (marked.contains(systemId)) continue;
			if (!debug && !ThreatIncData.discoveredSystems().contains(systemId)) continue;
			InfestedSystemIntel marker = new InfestedSystemIntel(systemId);
			Global.getSector().getIntelManager().addIntel(marker, true);
		}
	}
}
