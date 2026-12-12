package threatinc;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.fs.starfarer.api.EveryFrameScript;
import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CoreUITabId;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.econ.CommodityOnMarketAPI;
import com.fs.starfarer.api.campaign.econ.EconomyAPI;
import com.fs.starfarer.api.campaign.econ.EconomyAPI.EconomyUpdateListener;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI.SurveyLevel;
import com.fs.starfarer.api.campaign.listeners.CoreUITabListener;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;

/**
 * Keeps hives the player has not found off vanilla's map and intel screens.
 *
 * <p>Vanilla's map reads markets, not {@link ThreatIncData#discoveredSystems}:
 * a hive is a real, unhidden market, so from the day it was founded the galaxy
 * map listed it under the system's Markets, counted its planet fully surveyed,
 * and coloured and named it in the system view. Hiding it for real
 * ({@code setHidden}, as vanilla hides pirate bases) would cut its imports.
 *
 * <p>So the veil goes on only while a core tab is open - the game is paused
 * and the economy is not stepping: every Threat market (found or not since
 * 2026-10-30: the map must never show a hive's size; debug mode shows all) is
 * hidden, turned back into a condition-only planet at the survey level the
 * player had before the hive, and its planet made neutral. It comes off the
 * frame the tab closes. The mod's own reads go through {@link #hidden} and
 * {@link #conditionOnly}, which see through it.
 *
 * <p>An economy step does land under the veil (2026-12-11: four of the user's
 * five saves had not one import on 232-256 hives, and the hive's fuel read 81
 * units against 254 with imports - every plant off a volatiles deposit at 0).
 * Vanilla's CommodityMarketData drops a hidden market's imports in any step,
 * and they stay dropped until its next one. So the veil watches the economy
 * ({@link #economyUpdated}) and, the frame after a step ran under it, works the
 * economy out again with the hidden flags lifted for that step alone
 * ({@link #recompute}); a load or a tab closing that finds the hive's imports
 * gone ({@link #importsDropped}) does the same. The survey level to restore is
 * kept in the market's memory, so a save taken veiled still unveils on load.
 */
public class ThreatMapFog implements EveryFrameScript, CoreUITabListener, EconomyUpdateListener {

	/** On a veiled market: the survey level to put back. */
	public static final String KEY_VEIL = "$threatinc_veilSurvey";
	/** Set when the hive is founded: the planet's survey level before it. */
	public static final String KEY_PRIOR_SURVEY = "$threatinc_priorSurvey";

	protected static final Set<String> veiled = new HashSet<String>();
	protected static boolean active = false;
	/** An economy step ran while the veil was on: the hive's imports are gone until recompute puts them back. */
	protected static boolean steppedVeiled = false;
	/** recompute's own steps are running: they are not steps under the veil. */
	protected static boolean recomputing = false;
	/** The markets importsDropped found short, to look at again after the recompute. */
	protected static final List<MarketAPI> suspects = new ArrayList<MarketAPI>();
	/** Whether importsDropped is still trusted: off once a recompute did not cure what it found. */
	protected static boolean statCheck = true;
	/** Vanilla's key of the import line on a commodity's available stat (CommodityMarketData.KEY_IMPORTS). */
	protected static final String KEY_IMPORTS = "core_base";

	/** market.isHidden() as the war reads it: the veil is not a hiding. */
	public static boolean hidden(MarketAPI market) {
		return market.isHidden() && !veiled.contains(market.getId());
	}

	/** market.isPlanetConditionMarketOnly() as the war reads it. */
	public static boolean conditionOnly(MarketAPI market) {
		return market.isPlanetConditionMarketOnly() && !veiled.contains(market.getId());
	}

	/** On load, before anything reads a market: lifts a veil a save was taken under. */
	public static void onGameLoad() {
		veiled.clear();
		active = false;
		steppedVeiled = false;
		recomputing = false;
		statCheck = true;
		suspects.clear();
		List<MarketAPI> hives = new ArrayList<MarketAPI>();
		for (MarketAPI market : Global.getSector().getEconomy().getMarketsCopy()) {
			if (market.getMemoryWithoutUpdate().contains(KEY_VEIL)) unveil(market);
			if (Factions.THREAT.equals(market.getFactionId())) hives.add(market);
		}
		// a save taken after a step under the veil carries the hive with no imports
		if (importsDropped(hives)) {
			steppedVeiled = true;
			suspects.addAll(hives);
		}
	}

	/** Watches the economy's steps for this game; an earlier load's watcher, if the save kept one, goes. */
	public void watchEconomy() {
		EconomyAPI economy = Global.getSector().getEconomy();
		for (EconomyUpdateListener l : new ArrayList<EconomyUpdateListener>(economy.getUpdateListeners())) {
			if (l instanceof ThreatMapFog) economy.removeUpdateListener(l);
		}
		economy.addUpdateListener(this);
	}

	public void commodityUpdated(String commodityId) {
		if (active && !recomputing && !veiled.isEmpty()) steppedVeiled = true;
	}

	public void economyUpdated() {
		if (active && !recomputing && !veiled.isEmpty()) steppedVeiled = true;
		// vanilla has just tried to write its distance line on every hive world: none may carry it
		ThreatColonyManager.checkDistanceLine();
	}

	public boolean isEconomyListenerExpired() {
		return false;
	}

	public void reportAboutToOpenCoreTab(CoreUITabId tab, Object param) {
		veil();
	}

	public void advance(float amount) {
		boolean open = Global.getSector().getCampaignUI().getCurrentCoreTab() != null;
		if (open && !active) veil();
		if (!open && active) unveilAll();
		if (steppedVeiled) recompute();
	}

	/**
	 * Whether a market among these wants an import and has no import line on it: vanilla writes the
	 * line (KEY_IMPORTS) on every commodity a market demands above its own supply, whatever reaches
	 * it, and skips it only for a hidden market - so its absence is a step taken under the veil.
	 */
	protected static boolean importsDropped(List<MarketAPI> markets) {
		for (MarketAPI market : markets) {
			if (market == null || !market.isInEconomy() || hidden(market) || conditionOnly(market)) continue;
			for (CommodityOnMarketAPI com : market.getCommoditiesCopy()) {
				if (com.getMaxDemand() <= com.getMaxSupply()) continue;
				if (com.getAvailableStat().getFlatStatMod(KEY_IMPORTS) == null) return true;
				break; // one demanded commodity tells: a step writes or skips them all
			}
		}
		return false;
	}

	/**
	 * Vanilla's full recompute (tripleStep: imports, then the plants fed by them, then their
	 * importers) with the veil lifted for it: the veiled markets are real markets for the steps and
	 * veiled again after them if a tab is still open. Every recompute of ours goes through here
	 * (ThreatColonyManager.flushEconomy), so none drops the hive's imports.
	 */
	public static void tripleStep() {
		List<MarketAPI> lifted = new ArrayList<MarketAPI>();
		for (String id : veiled) {
			MarketAPI market = Global.getSector().getEconomy().getMarket(id);
			if (market == null) continue;
			market.setHidden(false);
			market.setPlanetConditionMarketOnly(false);
			lifted.add(market);
		}
		recomputing = true;
		try {
			Global.getSector().getEconomy().tripleStep();
		} finally {
			recomputing = false;
			for (MarketAPI market : lifted) {
				market.setHidden(true);
				market.setPlanetConditionMarketOnly(true);
			}
		}
	}

	/** Works the economy out again after a step ran under the veil (tripleStep above). */
	protected static void recompute() {
		steppedVeiled = false;
		long start = System.currentTimeMillis();
		try {
			tripleStep();
			ThreatIncConfig.log("Economy recomputed after a step under the map veil (" + veiled.size() + " veiled, "
					+ (System.currentTimeMillis() - start) + " ms)");
		} catch (Throwable t) {
			ThreatIncConfig.log("Economy recompute after the map veil failed: " + t);
		}
		// a recompute that leaves a suspect without its import line would be run at every tab closed
		if (!suspects.isEmpty() && importsDropped(suspects)) {
			statCheck = false;
			ThreatIncConfig.log("Map veil: a hive still reads no import line after the recompute - the check is off for this session");
		}
		suspects.clear();
	}

	public boolean isDone() {
		return false;
	}

	public boolean runWhilePaused() {
		return true;
	}

	protected static void veil() {
		if (active) return;
		active = true;
		// debug mode shows the player everything (the user, 2026-10-30 15:40: "no debug mode should show")
		if (ThreatIncConfig.debugMode()) return;
		SectorEntityToken player = Global.getSector().getPlayerFleet();
		for (String systemId : ThreatIncData.colonyMarkets().keySet()) {
			// found systems too (the user, 2026-10-30: hovering a system on the map showed the hives' sizes):
			// the board and the tiles carry what the scouts last saw, the map shows nothing live
			StarSystemAPI system = ThreatScoutRoute.systemById(systemId);
			if (system == null) continue;
			// the player is there: found on the next tick, and a dialog may be open on the hive
			if (player != null && player.getContainingLocation() == system) continue;
			for (MarketAPI market : Global.getSector().getEconomy().getMarkets(system)) {
				if (!Factions.THREAT.equals(market.getFactionId())) continue;
				if (market.isHidden() || market.isPlanetConditionMarketOnly()) continue;
				veil(market);
			}
		}
	}

	protected static void veil(MarketAPI market) {
		MemoryAPI mem = market.getMemoryWithoutUpdate();
		mem.set(KEY_VEIL, market.getSurveyLevel().name());
		veiled.add(market.getId());
		market.setSurveyLevel(level(mem.getString(KEY_PRIOR_SURVEY), SurveyLevel.NONE));
		// the Markets list shows only when some market in the system is not hidden
		market.setHidden(true);
		// the planet hover names any market that is not condition-only
		market.setPlanetConditionMarketOnly(true);
		// the planet's map colour is its own faction, not its market's
		SectorEntityToken entity = market.getPrimaryEntity();
		if (entity != null) entity.setFaction(Factions.NEUTRAL);
	}

	protected static void unveilAll() {
		active = false;
		List<MarketAPI> were = new ArrayList<MarketAPI>();
		for (String id : new HashSet<String>(veiled)) {
			MarketAPI market = Global.getSector().getEconomy().getMarket(id);
			if (market == null) continue;
			unveil(market);
			were.add(market);
		}
		veiled.clear();
		// a step the listener was not told of (advance does the recompute, the veil now off)
		if (!steppedVeiled && statCheck && importsDropped(were)) {
			steppedVeiled = true;
			suspects.addAll(were);
		}
	}

	protected static void unveil(MarketAPI market) {
		MemoryAPI mem = market.getMemoryWithoutUpdate();
		market.setPlanetConditionMarketOnly(false);
		market.setHidden(false);
		market.setSurveyLevel(level(mem.getString(KEY_VEIL), SurveyLevel.FULL));
		SectorEntityToken entity = market.getPrimaryEntity();
		if (entity != null) entity.setFaction(market.getFactionId());
		mem.unset(KEY_VEIL);
		veiled.remove(market.getId());
	}

	protected static SurveyLevel level(String name, SurveyLevel fallback) {
		if (name == null) return fallback;
		try {
			return SurveyLevel.valueOf(name);
		} catch (IllegalArgumentException e) {
			return fallback;
		}
	}
}
