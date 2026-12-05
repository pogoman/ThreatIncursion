package threatinc;

import java.util.List;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.listeners.ShipRecoveryListener;
import com.fs.starfarer.api.combat.ShipHullSpecAPI;
import com.fs.starfarer.api.combat.ShipVariantAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.loading.VariantSource;
import com.fs.starfarer.api.util.IntervalUtil;
import com.fs.starfarer.api.util.Misc;

/**
 * Converted hulls the player recovers fly like vanilla ships (the user, 2026-12-05: "they just be
 * pilotable like vanilla"). The swarm's converted skin is recoverable after battle (no UNBOARDABLE
 * hint) but automated; a recovered one is swapped onto its crewed twin skin
 * (threatinc_&lt;hull&gt;_conv_crew, tools/converted-hulls/gen.py): no automated hullmod, so crew and
 * officers again, and no threat tags. A d-hull goes to the twin's d-hull, so the d-mods stay. Swapped
 * on recovery and, for any other way one reaches the player's fleet, by a daily sweep.
 * docs/fleet-archetypes.md "Recovering a converted hull".
 */
public class ThreatRecoveredHulls implements EveryFrameScript, ShipRecoveryListener {

	public static final String CREW_SUFFIX = "_crew";
	/** The twin skins' tag (gen.py CREW_TAGS). */
	public static final String CREW_TAG = "threatinc_converted_crew";

	private final IntervalUtil sweep = new IntervalUtil(1f, 1f);
	private boolean swept = false;

	/** Registers the transient sweep and recovery listener (ThreatIncModPlugin.onGameLoad). */
	public static void register() {
		ThreatRecoveredHulls h = new ThreatRecoveredHulls();
		Global.getSector().addTransientScript(h);
		Global.getSector().getListenerManager().addListener(h, true);
	}

	@Override
	public void reportShipsRecovered(List<FleetMemberAPI> ships, InteractionDialogAPI dialog) {
		if (ships == null) return;
		boolean any = false;
		for (FleetMemberAPI m : ships) any |= crew(m);
		if (any) sync();
	}

	@Override
	public void advance(float amount) {
		float days = Global.getSector().getClock().convertToDays(amount);
		sweep.advance(days);
		if (swept && !sweep.intervalElapsed()) return;
		swept = true;
		sweepPlayerFleet();
	}

	/** Swaps every converted hull in the player's fleet onto its crewed twin. */
	public static void sweepPlayerFleet() {
		CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
		if (fleet == null || fleet.getFleetData() == null) return;
		boolean any = false;
		for (FleetMemberAPI m : fleet.getFleetData().getMembersListCopy()) any |= crew(m);
		if (any) sync();
	}

	private static void sync() {
		CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
		if (fleet == null || fleet.getFleetData() == null) return;
		fleet.getFleetData().setSyncNeeded();
		fleet.getFleetData().syncIfNeeded();
	}

	/**
	 * Puts a converted hull (or its d-hull) onto its crewed twin, as vanilla's DModManager.setDHull
	 * swaps a hull spec. Returns true when it swapped.
	 */
	public static boolean crew(FleetMemberAPI m) {
		if (m == null || m.getVariant() == null || m.getHullSpec() == null) return false;
		ShipHullSpecAPI spec = m.getHullSpec();
		boolean dHull = spec.isDefaultDHull();
		ShipHullSpecAPI base = dHull ? spec.getDParentHull() : spec;
		if (base == null) return false;
		// already on its twin: only what the first build of this left behind (below) is cleared
		if (base.hasTag(CREW_TAG)) {
			String id = base.getHullId();
			ShipHullSpecAPI conv = id.endsWith(CREW_SUFFIX) ? hull(id.substring(0, id.length() - CREW_SUFFIX.length())) : null;
			return conv != null && strip(m.getVariant(), conv, spec);
		}
		if (!base.hasTag(ThreatFleetComposer.CONVERTED_TAG)) return false;
		ShipHullSpecAPI twin = hull(base.getHullId() + CREW_SUFFIX);
		if (twin == null) return false;
		if (dHull) {
			twin = hull(Misc.getDHullId(twin));
			if (twin == null) return false;
		}
		ShipVariantAPI v = m.getVariant().clone();
		v.setSource(VariantSource.REFIT);
		v.setHullSpecAPI(twin);
		strip(v, spec, twin);
		m.setVariant(v, false, true);
		m.updateStats();
		ThreatIncConfig.log("Recovered: " + m.getShipName() + " " + spec.getHullId() + " -> " + twin.getHullId());
		return true;
	}

	/**
	 * Takes off the variant every hullmod the converted hull builds in and its twin does not - the
	 * automated hullmod. A variant keeps its hull's built-in mods in its own list, so after the hull
	 * swap alone "Automated Ship" stayed on the recovered ship as an ordinary 0-point hullmod (the user,
	 * 2026-12-05). True when anything came off.
	 */
	protected static boolean strip(ShipVariantAPI v, ShipHullSpecAPI converted, ShipHullSpecAPI twin) {
		if (v == null || converted == null || twin == null) return false;
		boolean any = false;
		for (String id : new java.util.ArrayList<String>(converted.getBuiltInMods())) {
			if (twin.getBuiltInMods().contains(id) || !v.hasHullMod(id)) continue;
			v.removePermaMod(id);
			v.removeMod(id);
			any = true;
		}
		return any;
	}

	private static ShipHullSpecAPI hull(String id) {
		try {
			return Global.getSettings().getHullSpec(id);
		} catch (RuntimeException e) {
			return null;
		}
	}

	@Override
	public boolean isDone() { return false; }

	@Override
	public boolean runWhilePaused() { return false; }
}
