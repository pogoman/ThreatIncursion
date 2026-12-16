package threatinc;

import com.fs.starfarer.api.campaign.CampaignFleetAPI;

/**
 * Clears the speed limit vanilla's go-slow leaves on a fleet (2026-12-14, hw342). CampaignFleet.doGoSlow
 * sets the movement module's hard speed limit to the go-slow speed (burn 2) on any frame the fleet AI asks
 * a fleet to go slow, and clears it again (resetAfterGoingSlowIfNeeded) only on an iteration that is not a
 * fast-forward one - the first of each rendered frame. A location the player is not in is advanced once in
 * 60 iterations, so with the speed-up multiplier a divisor of 60 (vanilla's 2, the harness's 10) its turn
 * falls on the same iteration of every frame: for most locations never the first, and a fleet that was asked
 * to go slow once there - a hyperspace storm, a belt - crawls at burn 2 with its travel speed intact until
 * the speed-up key is released. hw340-hw342: 1,400-1,800 reinforcements a game read at 90 days out, 97% of
 * them `slow true` at speed 44; the median reinforcement took 49-55 days to arrive.
 * The one class of the mod that names engine classes (the build links starfarer_obf.jar for it): a
 * game version that renames them disables it, once, with a log line.
 */
public class ThreatGoSlowReset {
	private static boolean broken = false;
	/** Limits cleared this session, for the log's census line. */
	public static int cleared = 0;

	/** Called by the belt guard on a frame the fleet is not asked to go slow: lifts the limit the last go-slow left. */
	public static void clear(CampaignFleetAPI fleet) {
		if (broken || fleet == null || !fleet.wasSlowMoving()) return;
		try {
			if (!(fleet instanceof com.fs.starfarer.campaign.fleet.CampaignFleet)) return;
			com.fs.starfarer.campaign.fleet.SmoothMovementModule m =
					((com.fs.starfarer.campaign.fleet.CampaignFleet) fleet).getMovementModule();
			if (m != null && m.getHardSpeedLimit() >= 0f) {
				m.setHardSpeedLimit(-1f);
				cleared++;
				if (cleared == 1 || cleared == 100 || cleared == 10000 || cleared == 1000000) {
					ThreatIncConfig.log("Go-slow reset: " + cleared + " stuck speed limit(s) lifted this session");
				}
			}
		} catch (Throwable t) {
			broken = true;
			ThreatIncConfig.log("Go-slow reset off: the engine's fleet classes have changed (" + t + ")");
		}
	}
}
