package threatinc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.util.Misc;

import org.lwjgl.util.vector.Vector2f;

/**
 * A HIVE SYSTEM'S PLACE IN THE NETWORK (the user, 2026-12-13: "start logging ... the importance of the system in the
 * network to help player and NPC factions with strategic targeting to fragment the network"; "It should just say
 * like level of importance ... a priority column on threat board and % suppression column. And if a system is
 * highly suppressed obviously this dynamically affects the priority"). A hive's accessibility is the strata around
 * it (ThreatColonyManager.strataDensity), so a system's weight is what every OTHER hive world loses with it gone:
 * {@link #impact} sums, over those worlds, their strata x the accessibility they would lose - by the game's own
 * rule, as the network stands, so a system with its ports down or blockaded already gives less and weighs less.
 * {@link #level} ranks it among all hive systems (the top tenth Critical, the next fifth High, the next three
 * tenths Medium), {@link #suppressed} is the share of its strata on worlds that are suppressed. True figures, the
 * whole network: a scout reads the traffic. Recomputed once a day.
 */
public class ThreatNetwork {
	public static final int LOW = 0, MEDIUM = 1, HIGH = 2, CRITICAL = 3;

	protected static transient Map<String, Float> impacts;
	protected static transient Map<String, Integer> levels;
	protected static transient int day = -1;

	/** "Low", "Medium", "High", "Critical". */
	public static String levelName(int level) {
		return level >= CRITICAL ? "Critical" : level == HIGH ? "High" : level == MEDIUM ? "Medium" : "Low";
	}

	/** The accessibility a density gives (ThreatColonyManager.hiveDensityAccess's rule). */
	protected static float access(float density, float ref) {
		float min = ThreatIncConfig.densityAccessMin(), max = ThreatIncConfig.densityAccessMax();
		if (density <= 0f) return min;
		float a = ThreatIncConfig.densityAccessPerDoubling() * (float) (Math.log(density / ref) / Math.log(2d));
		return Math.max(min, Math.min(max, a));
	}

	protected static void refresh() {
		int today = Global.getSector().getClock().getCycle() * 400 + Global.getSector().getClock().getMonth() * 32
				+ Global.getSector().getClock().getDay();
		if (impacts != null && today == day) return;
		day = today;
		impacts = new HashMap<String, Float>();
		levels = new HashMap<String, Integer>();
		List<MarketAPI> worlds = new ArrayList<MarketAPI>();
		for (MarketAPI m : ThreatIncData.getAllLiveColonyMarkets()) {
			if (m == null || !m.isInEconomy() || m.getStarSystem() == null || m.getLocationInHyperspace() == null) continue;
			if (!ThreatGroundFronts.isHiveTarget(m)) continue;
			worlds.add(m);
			if (!impacts.containsKey(m.getStarSystem().getId())) impacts.put(m.getStarSystem().getId(), 0f);
		}
		float ly = Math.max(0.01f, ThreatIncConfig.densityLY());
		float range = ThreatIncConfig.densityRangeLY();
		float ref = Math.max(1f, ThreatColonyManager.densityRefNow());
		Map<String, Float> gives = new HashMap<String, Float>();
		for (MarketAPI w : worlds) {
			// what each other system gives this world, as strataDensity weighs it
			gives.clear();
			Vector2f here = w.getLocationInHyperspace();
			String own = w.getStarSystem().getId();
			for (MarketAPI o : worlds) {
				if (o == w || own.equals(o.getStarSystem().getId())) continue;
				float distLY = Misc.getDistanceLY(here, o.getLocationInHyperspace());
				if (range > 0f && distLY > range) continue;
				float d = distLY / ly;
				float give = ThreatStrata.of(o) * ThreatColonyManager.densityShare(o) / (1f + d * d);
				if (give <= 0f) continue;
				String id = o.getStarSystem().getId();
				Float had = gives.get(id);
				gives.put(id, (had != null ? had : 0f) + give);
			}
			if (gives.isEmpty()) continue;
			float density = ThreatColonyManager.strataDensity(w);
			float now = access(density, ref);
			float strata = ThreatStrata.of(w);
			for (Map.Entry<String, Float> e : gives.entrySet()) {
				float loss = now - access(density - e.getValue(), ref);
				if (loss <= 0f) continue;
				impacts.put(e.getKey(), impacts.get(e.getKey()) + strata * loss);
			}
		}
		// the rank: the top tenth, the next fifth, the next three tenths; a system that holds nothing up is Low
		List<Float> sorted = new ArrayList<Float>(impacts.values());
		Collections.sort(sorted, Collections.reverseOrder());
		int n = sorted.size();
		float critical = n > 0 ? sorted.get(Math.min(n - 1, Math.max(0, (int) Math.ceil(n * 0.1f) - 1))) : 0f;
		float high = n > 0 ? sorted.get(Math.min(n - 1, Math.max(0, (int) Math.ceil(n * 0.3f) - 1))) : 0f;
		float medium = n > 0 ? sorted.get(Math.min(n - 1, Math.max(0, (int) Math.ceil(n * 0.6f) - 1))) : 0f;
		for (Map.Entry<String, Float> e : impacts.entrySet()) {
			float v = e.getValue();
			levels.put(e.getKey(), v <= 0f ? LOW : v >= critical ? CRITICAL : v >= high ? HIGH : v >= medium ? MEDIUM : LOW);
		}
	}

	/** What the rest of the network loses with the system gone: other hive worlds' strata x the accessibility each would lose. 0 for a system with no hive. */
	public static float impact(StarSystemAPI system) {
		if (system == null) return 0f;
		refresh();
		Float v = impacts.get(system.getId());
		return v != null ? v : 0f;
	}

	/** Its rank among all hive systems: {@link #LOW} to {@link #CRITICAL}. */
	public static int level(StarSystemAPI system) {
		if (system == null) return LOW;
		refresh();
		Integer v = levels.get(system.getId());
		return v != null ? v : LOW;
	}

	/** The share of the system's strata on hive worlds that are suppressed - nothing left to raid, or no fleet in or out (ThreatBudding.sealed). 0 to 1. */
	public static float suppressed(StarSystemAPI system) {
		if (system == null) return 0f;
		float all = 0f, down = 0f;
		for (MarketAPI m : ThreatIncData.getLiveColonyMarkets(system.getId())) {
			if (m == null || !m.isInEconomy() || !ThreatGroundFronts.isHiveTarget(m)) continue;
			float strata = Math.max(1f, ThreatStrata.of(m));
			all += strata;
			if (ThreatPurgeFGI.raidTargets(m).isEmpty() || ThreatBudding.sealed(m)) down += strata;
		}
		return all > 0f ? down / all : 0f;
	}
}
