package threatinc;

import java.util.ArrayList;
import java.util.List;

import org.apache.log4j.Logger;

import com.fs.starfarer.api.GameState;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.combat.BaseEveryFrameCombatPlugin;
import com.fs.starfarer.api.combat.CombatEngineAPI;
import com.fs.starfarer.api.combat.CombatFleetManagerAPI;
import com.fs.starfarer.api.combat.CombatTaskManagerAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.Tags;
import com.fs.starfarer.api.input.InputEventAPI;
import com.fs.starfarer.api.mission.FleetSide;
import com.fs.starfarer.api.util.IntervalUtil;

/**
 * A Threat fleet deploys its fabricators last (the user, 2026-12-08: "if the threat has loads of ships in
 * a fleet it deploys fabricators last ... that way fabricators always fabricate").
 * <p>
 * Vanilla's {@code ConstructionSwarmSystemAI} builds only while its side has 35 deployment points spare. A
 * budded fleet fills the battle size and refills it from reserves as ships die, so a fabricator deployed
 * first never gets that room. Here the fabricators are kept out of the Threat's reserves while any other
 * ship waits there; once the rest are in, they go back and deploy into the points the losses free, and
 * from then on nothing refills the room but what they build - the state vanilla's small fabricator
 * fleets start in.
 * <p>
 * Held fabricators return to the reserves when nothing else is left to deploy, when the other reserves
 * have not moved for {@link #STALL_SECONDS} while there is room (ships the AI will not send), when the
 * player's side retreats, and when combat ends. Enemy side, campaign battles against the Threat only.
 * Registered in data/config/settings.json ("plugins"); off with {@code threatinc_fabricatorsLast}.
 */
public class ThreatFabricatorsLast extends BaseEveryFrameCombatPlugin {

	private static final Logger log = Global.getLogger(ThreatFabricatorsLast.class);

	/** Seconds the other reserves may sit unmoved with room to deploy before the fabricators go in anyway. */
	private static final float STALL_SECONDS = 15f;

	private CombatEngineAPI engine;
	private final IntervalUtil tick = new IntervalUtil(0.9f, 1.1f);
	/** Fabricators taken out of the reserves, to put back. */
	private final List<FleetMemberAPI> held = new ArrayList<FleetMemberAPI>();
	private boolean threatBattle = true;
	private boolean checkedFaction = false;
	private boolean released = false;
	private int lastOthers = -1;
	private float stalled = 0f;

	@Override
	public void init(CombatEngineAPI engine) {
		this.engine = engine;
		held.clear();
		threatBattle = true;
		checkedFaction = false;
		released = false;
		lastOthers = -1;
		stalled = 0f;
		// the AI's opening deployment can come before the first frame: hold them here if the reserves exist yet
		try {
			advance(0f, null);
		} catch (RuntimeException e) {
			log.warn("Fabricators last: no reserves at init yet (" + e + ")");
		}
	}

	/** Every frame, paused included, so no fabricator slips out in the opening deployment; the stall timer ticks. */
	@Override
	public void advance(float amount, List<InputEventAPI> events) {
		if (engine == null || released || !threatBattle) return;
		if (Global.getCurrentState() != GameState.COMBAT) return;
		CombatFleetManagerAPI fm = engine.getFleetManager(FleetSide.ENEMY);
		if (fm == null) return;
		// combat ending: never let it close with a fabricator outside the reserves
		if (engine.isCombatOver()) {
			release(fm, "combat over");
			return;
		}

		if (!checkedFaction) {
			if (engine.getContext() == null) return;
			checkedFaction = true;
			CampaignFleetAPI other = engine.getContext().getOtherFleet();
			if (other == null || other.getFaction() == null || !Factions.THREAT.equals(other.getFaction().getId())
					|| !ThreatIncConfig.fabricatorsLast()) {
				threatBattle = false;
				return;
			}
		}

		CombatFleetManagerAPI player = engine.getFleetManager(FleetSide.PLAYER);
		CombatTaskManagerAPI playerTasks = player == null ? null : player.getTaskManager(false);
		if (playerTasks != null && playerTasks.isInFullRetreat()) {
			release(fm, "the player's side is retreating");
			return;
		}

		int others = 0;
		List<FleetMemberAPI> fabsInReserve = new ArrayList<FleetMemberAPI>();
		for (FleetMemberAPI m : fm.getReservesCopy()) {
			if (m.isFighterWing()) continue;
			if (m.getHullSpec() != null && m.getHullSpec().hasTag(Tags.THREAT_FABRICATOR)) fabsInReserve.add(m);
			else others++;
		}

		if (others == 0) {
			// nothing else to send: the held go in; with none held and the battle under way, the plugin is done
			if (!held.isEmpty()) release(fm, "the rest of the reserves are deployed");
			else if (amount > 0f) released = true;
			return;
		}

		for (FleetMemberAPI m : fabsInReserve) {
			fm.removeFromReserves(m);
			held.add(m);
		}
		if (!fabsInReserve.isEmpty()) {
			log.info("Fabricators last: holding " + held.size() + " fabricator(s) while " + others
					+ " other ship(s) wait in reserve");
		}

		if (held.isEmpty() || engine.isPaused() || amount <= 0f) return;
		tick.advance(amount);
		if (!tick.intervalElapsed()) return;
		// a reserve the AI will not send (no CR, nothing that fits) must not hold the fabricators forever
		int room = fm.getMaxStrength() - fm.getCurrStrength();
		if (others == lastOthers && room >= smallestHeldDP()) {
			stalled += tick.getIntervalDuration();
			if (stalled >= STALL_SECONDS) {
				release(fm, others + " other reserve(s) unmoved for " + (int) STALL_SECONDS + " s with "
						+ room + " DP free");
				return;
			}
		} else {
			stalled = 0f;
		}
		lastOthers = others;
	}

	/** Deployment cost of the cheapest held fabricator; 0 when none is held. */
	private int smallestHeldDP() {
		int min = 0;
		for (FleetMemberAPI m : held) {
			int dp = (int) m.getDeploymentPointsCost();
			if (min == 0 || dp < min) min = dp;
		}
		return min;
	}

	/** Puts every held fabricator back in the reserves, once for the battle. */
	private void release(CombatFleetManagerAPI fm, String why) {
		released = true;
		if (held.isEmpty()) return;
		for (FleetMemberAPI m : held) fm.addToReserves(m);
		log.info("Fabricators last: " + held.size() + " fabricator(s) back in reserve - " + why);
		held.clear();
	}
}
