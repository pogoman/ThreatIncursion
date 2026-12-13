package threatinc;

import java.util.Random;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;

/**
 * Debug: an Attack ordered from outside the game, for a test that cannot click the board (2026-12-12: the
 * laptop's screen was locked and no frame of the game could be read). With debug logging on, each poll
 * looks for the file {@link #FILE} in saves/common (the game adds ".data"); its one line is
 * {@code system|fleet tier|days tier|marines|arms|fuel|supplies} - the system's name or the start of it,
 * the ledger's Fleet and Days tiers and the four levers as 0 None, 1 Med, 2 Max. The file is deleted, the
 * Attack is planned and sailed from the staging colony exactly as the board's Attack button does
 * (IncursionManager.attackBlockFacts, attackPlan, launchAttack), and the plan and the outcome are logged.
 * docs/testing-harness.md, "An Attack without the board".
 */
public class ThreatDebugAttack {

	public static final String FILE = "threatinc_debug_attack";

	/** Each poll (IncursionManager.advance): runs the order file if there is one. */
	public static void poll() {
		if (!ThreatIncConfig.debugLogging()) return;
		org.apache.log4j.Logger log = Global.getLogger(ThreatDebugAttack.class);
		try {
			if (!Global.getSettings().fileExistsInCommon(FILE)) return;
			String text = Global.getSettings().readTextFileFromCommon(FILE);
			Global.getSettings().deleteTextFileFromCommon(FILE);
			if (text == null || text.trim().isEmpty()) return;
			run(text.trim(), log);
		} catch (Throwable t) {
			// a debug aid never stops the game
			log.warn("[ThreatInc] Debug attack failed: " + t, t);
		}
	}

	protected static void run(String order, org.apache.log4j.Logger log) {
		// "notes|<system>": the ledger row's hover as the board would draw it (ThreatObjectives.structureLine), to the log
		if (order.startsWith("notes|")) {
			String want = order.substring(6).trim().toLowerCase();
			for (StarSystemAPI sys : Global.getSector().getStarSystems()) {
				if (!sys.getBaseName().toLowerCase().startsWith(want) && !sys.getName().toLowerCase().startsWith(want)) continue;
				ThreatIntel.Report seen = ThreatIntel.report(com.fs.starfarer.api.impl.campaign.ids.Factions.PLAYER, sys.getId());
				for (MarketAPI m : ThreatIncData.getLiveColonyMarkets(sys.getId())) {
					java.util.List<String> days = new java.util.ArrayList<String>();
					String line = ThreatObjectives.structureLine(ThreatWarBoard.seenOver(seen, m), m, days);
					log.info("[ThreatInc] Debug notes for " + sys.getName() + " (report " + ThreatIntel.when(seen) + "): "
							+ (line == null ? m.getName() + ": ???" : String.format(line, days.toArray())));
				}
				return;
			}
			log.info("[ThreatInc] Debug notes: no system named " + want);
			return;
		}
		String[] p = order.split("\\|");
		if (p.length < 7) {
			log.warn("[ThreatInc] Debug attack: '" + order + "' is not system|fleet|days|marines|arms|fuel|supplies");
			return;
		}
		MarketAPI base = ThreatFactionView.stagingColony();
		FactionAPI faction = Global.getSector().getPlayerFaction();
		StarSystemAPI system = null;
		String want = p[0].trim().toLowerCase();
		for (StarSystemAPI s : Global.getSector().getStarSystems()) {
			if (s.getBaseName() != null && s.getBaseName().toLowerCase().startsWith(want)) system = s;
		}
		if (base == null || system == null) {
			log.warn("[ThreatInc] Debug attack: no staging colony or no system '" + p[0] + "'");
			return;
		}
		int fleetTier = Integer.parseInt(p[1].trim()), daysTier = Integer.parseInt(p[2].trim());
		int[] levers = new int[] { Integer.parseInt(p[3].trim()), Integer.parseInt(p[4].trim()),
				Integer.parseInt(p[5].trim()), Integer.parseInt(p[6].trim()), 1, 1 };
		String blocked = IncursionManager.attackBlockReason(base, faction, system, fleetTier, daysTier, levers);
		IncursionManager.Attack a = IncursionManager.attackPlan(base, faction, system, fleetTier, daysTier, levers);
		String plan = (int) a.points + " FP in " + (a.fleetPoints != null ? a.fleetPoints.size() : 0) + " fleets, "
				+ (int) a.marines + " marines, " + (int) a.fuel + " fuel (" + (int) a.razeFuel + " past the passage), "
				+ (int) a.supplies + " supplies, " + (int) a.term + " days";
		log.info("[ThreatInc] Debug attack on " + system.getName() + " would be a "
				+ ThreatSuppression.text(ThreatSuppression.assess(system, a.targets, a.points, a.marines, a.term, a.razeFuel)));
		if (blocked != null) {
			log.info("[ThreatInc] Debug attack on " + system.getName() + " from " + base.getName() + " blocked: " + blocked
					+ " (plan " + plan + ")");
			return;
		}
		ThreatPurgeFGI purge = IncursionManager.launchAttack(a, faction, new Random());
		// an eighth field forces the mission (siege, raid, bombing) whatever the assessment says: a test of the other path
		if (purge != null && p.length > 7 && !p[7].trim().isEmpty()) {
			purge.setMission(p[7].trim());
			log.info("[ThreatInc] Debug attack on " + system.getName() + ": mission forced to " + ThreatSuppression.title(purge.mission()));
		}
		log.info("[ThreatInc] Debug attack on " + system.getName() + " from " + base.getName() + ": planned " + plan
				+ "; " + (purge == null ? "REFUSED at the launch" : "sailed with " + (int) a.points + " FP, "
						+ (int) a.marines + " marines, " + (int) a.fuel + " fuel, " + (int) a.supplies + " supplies"));
	}
}
