package threatinc;

import org.json.JSONObject;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.SettingsAPI;

import lunalib.lunaSettings.LunaSettings;

/**
 * Thin wrapper around LunaLib's settings API. This class references LunaLib
 * types directly, so it must ONLY be loaded when LunaLib is present - callers
 * gate every use behind {@link ThreatIncConfig#lunaAvailable()}.
 */
class LunaConfigBridge {

	static Integer getInt(String key) {
		return LunaSettings.getInt(ThreatIncConfig.MOD_ID, key);
	}

	static Float getFloat(String key) {
		return LunaSettings.getFloat(ThreatIncConfig.MOD_ID, key);
	}

	static String getString(String key) {
		return LunaSettings.getString(ThreatIncConfig.MOD_ID, key);
	}

	static Boolean getBoolean(String key) {
		return LunaSettings.getBoolean(ThreatIncConfig.MOD_ID, key);
	}

	/** Common-data file recording which stored-default migration last ran; kept apart from LunaLib's own file. */
	static final String MIGRATION_MARKER = "threatinc_lunaSettingsVersion";
	static final int MIGRATION_VERSION = 23;

	/**
	 * LunaLib writes every default to its stored file on first launch and
	 * never updates a key already there, so a changed default never reaches a
	 * player upgrading with LunaLib. Once per version, a stored value still
	 * equal to the OLD default is moved to the new one; anything the player
	 * set by hand is left alone. 0.7.0 (marker 1): siegeMaxFleets 10 -> 25,
	 * reserveInitialMonths 3 -> 6 (rc1 review - the release's main balance
	 * change never applied under LunaLib). Versions 2 and 3 (2026-09-26, run
	 * 7) only ever ran on dev installs: siegeMaxFleets 25 -> 40 -> 50, and
	 * frontlineGarrisonFP 400 -> 200, a knob 0.7.0 did not have. A released
	 * store therefore goes 25 -> 50 in one step (the bumps chain, so one still
	 * at 10 lands on 50) and a 40 set by hand is left alone; only a store the
	 * version-2 migration itself moved to 40 goes on to 50. Version 4 (run
	 * 17): expeditionSuppliesPerPoint 100 -> 30 - Hegemony's sieges waited 16
	 * months on 32,600-supply bills. Version 5 (bombardment v2 run 4):
	 * bombardReturnFirePerGunDefence 0.008 -> 0.0008. Version 6 (bombardment
	 * v2): frontDangerCloseLossFraction 0.05 -> 0.005 per day of bombardment.
	 * Version 7: coreDownFactor 1.0 -> 0.8 (bombardment v2), and
	 * responseStrengthDivisor 20 -> 30 - its menu maximum was 20 under a
	 * default of 30 until 0.7.0, so LunaLib stored the clamp. Version 8 (the
	 * attack planner): npcSiegeOrbitSystem true -> false. Version 9:
	 * npcSiegeOrbitMargin back to 1.5 where version 8, on dev installs, had
	 * moved it to 1.0. Version 10 (2026-10-02, no radar on either side): the
	 * retired radarRangeLY and swarmRadarRangeLY are dropped from the store,
	 * whatever they held. Version 11 (2026-10-02, the war simulator's round
	 * 17): reserveSurplusMult 1.0 -> 1.5. Round 18 then found the knob shared
	 * with the hive's banking, so the hive's side was split off as
	 * hiveSurplusMult (1.0) - a new key, which LunaLib defaults; no migration.
	 * Version 12 (2026-10-02, round 20): feedShareConsolidate 0.9 -> 0.5.
	 * Version 13 (2026-10-03, the user): fabricateTroopsPerFP 10 -> 5.
	 * Version 14 (2026-10-05, the user): nexusDefenseBonus 0.5 -> 0.
	 * Version 16 (2026-10-17, the user): marineCounterAttackMult 0.25 -> 1.0.
	 * Version 17 (2026-10-24, the user): frontlinesEnabled true -> false - forward bases are off by default.
	 * Version 18 (2026-10-25, the user): strikeTroopsPerPoint 20 -> 0 - ships are the soldiers.
	 * Version 22 (2026-10-27, the settings review): the knobs retired with it are dropped from the store.
	 * Version 23 (2026-12-09, the user): noticeIntelDays 60 -> 90.
	 */
	static void migrateStoredDefaults() {
		SettingsAPI settings = Global.getSettings();
		try {
			int from = settings.fileExistsInCommon(MIGRATION_MARKER)
					? parseVersion(settings.readTextFileFromCommon(MIGRATION_MARKER)) : 0;
			if (from >= MIGRATION_VERSION) return;
			String path = "LunaSettings/" + ThreatIncConfig.MOD_ID + ".json";
			if (settings.fileExistsInCommon(path)) {
				JSONObject json = new JSONObject(settings.readTextFileFromCommon(path));
				// each version's bumps only once: a value set back by hand after
				// an earlier migration is the player's
				boolean changed = false;
				// (2026-09-29: the siegeMaxFleets bumps went with the knob - sieges have no fleet cap)
				if (from < 1) {
					changed |= bump(json, "threatinc_reserveInitialMonths", 3, 6, false);
				}
				if (from < 4) {
					changed |= bump(json, "threatinc_expeditionSuppliesPerPoint", 100, 30, false);
				}
				if (from < 5) {
					changed |= bump(json, "threatinc_bombardReturnFirePerGunDefence", 0.008, 0.0008, false);
				}
				if (from < 6) {
				}
				if (from < 7) {
					changed |= bump(json, "threatinc_coreDownFactor", 1.0, 0.8, false);
					changed |= bump(json, "threatinc_responseStrengthDivisor", 20, 30, false);
				}
				// 2026-10-01, the attack planner: a siege weighs the strongest world it
				// takes (docs/attack-planner.md)
				if (from < 8) {
					changed |= bumpBoolean(json, "threatinc_npcSiegeOrbitSystem", true, false);
				}
				// version 8 also took the margin 1.5 -> 1.0, on dev installs only; h50a
				// landed half the sieges, so 1.5 is back per world (user, 2026-10-01).
				// Only a store version 8 moved returns; a released one never left 1.5
				if (from == 8) {
					changed |= bump(json, "threatinc_npcSiegeOrbitMargin", 1.0, 1.5, false);
				}
				// 2026-10-02: no radar on either side (docs/threat-fog.md); the knobs went
				if (from < 10) {
					changed |= drop(json, "threatinc_radarRangeLY");
					changed |= drop(json, "threatinc_swarmRadarRangeLY");
				}
				// 2026-10-02, the war simulator (round 17): council sieges were short of supplies 7x and the
				// pools' income the only admissible lever; 1.5 chosen over 60 seeds (docs/war-sim-council-trials.md 12)
				if (from < 11) {
					changed |= bump(json, "threatinc_reserveSurplusMult", 1.0, 1.5, false);
				}
				// 2026-10-02, the war simulator (round 20): a consolidating hive that fed 0.9 of its supplies to growth
				// scored less than one that banks half, and the largest stance share is the sustenance cap in every
				// stance - 0.7 leaves the swarm more for its Seeding Swarms (docs/war-sim-rounds.md 16)
				if (from < 12) {
					changed |= bump(json, "threatinc_feedShareConsolidate", 0.9, 0.5, false);
				}
				// 2026-10-03, the user: at 10 a guard's broken-up hulls fed its front past the defenders' marines
				// (docs/war-sim-real-runs.md 9-17)
				if (from < 13) {
					changed |= bump(json, "threatinc_fabricateTroopsPerFP", 10, 5, false);
				}
				// 2026-10-05, the user: the Nexus is no bombardment target and gives no defence bonus
				if (from < 14) {
					changed |= bump(json, "threatinc_nexusDefenseBonus", 0.5, 0, false);
				}
				// 2026-10-05, the user: a faction mobilises only when attacked, never by the swarm's phase
				if (from < 15) {
					changed |= bump(json, "threatinc_mobiliseAtPhase", 3, 0, false);
				}
				// 2026-10-17, the user: stockpile marines counter-attack at full weight
				if (from < 16) {
					changed |= bump(json, "threatinc_marineCounterAttackMult", 0.25, 1.0, false);
				}
				// 2026-10-24, the user: forward bases off by default ("thought we removed them completely")
				if (from < 17) {
					changed |= bumpBoolean(json, "threatinc_frontlinesEnabled", true, false);
				}
				// 2026-10-25, the user: ships are the soldiers - the free troop pool is gone
				if (from < 18) {
					changed |= bump(json, "threatinc_strikeTroopsPerPoint", 20, 0, false);
				}
				// 2026-10-25, the strata are the Threat (phase A): the size table doubles, the bank is the strata,
				// accessibility is the strata density - the knobs they replace go (docs/strata-are-the-threat.md 9)
				if (from < 19) {
					changed |= drop(json, "threatinc_hiveDefensePerSize");
					changed |= drop(json, "threatinc_coreDistanceOffset");
					changed |= drop(json, "threatinc_disruptedPortShipping");
					changed |= drop(json, "threatinc_blockadeStarvesSeeds");
					changed |= drop(json, "threatinc_fabricateTroopsPerFP");
				}
				if (from < 20) {
					for (String key : new String[] { "threatinc_foundingFPPerStructure", "threatinc_homeRelics",
							"threatinc_forgeNanoforgeChance", "threatinc_threatSuppliesUpkeep", "threatinc_foundingBudget",
							"threatinc_hiveCover", "threatinc_feedShareExpand", "threatinc_feedSharePress",
							"threatinc_feedShareConsolidate", "threatinc_navyFitsSpare", "threatinc_sustenanceFirst" }) {
						changed |= drop(json, key);
					}
				}
				// 2026-10-25, phase D: the military layer and the hive's bombardment knobs go with it
				if (from < 21) {
					for (String key : new String[] { "threatinc_nexusDefenseBonus", "threatinc_groundDefensesBonus", "threatinc_heavyBatteriesBonus", "threatinc_hiveBombardReturnFirePerGunDefence", "threatinc_strataSuppressDaysPerSize", "threatinc_hiveMilitaryTier", "threatinc_nexusBombardable", "threatinc_hiveBombardFPWorth", "threatinc_hiveDropLossPerGunDefence", "threatinc_hiveSiegeSuppressDaysPerDay", "threatinc_bombardTierMinDays", "threatinc_bombardTierMedDays" }) {
						changed |= drop(json, key);
					}
				}
				// 2026-10-27, the settings review: 439 LunaLib rows cut to 63 (the rest live in settings.json); these keys left the code too
				if (from < 22) {
					for (String key : new String[] { "threatinc_grandFleetsPerFaction", "threatinc_grandFleetKills", "threatinc_groundDefenseMult", "threatinc_councilMusterDays", "threatinc_councilFeintWindowDays", "threatinc_postureStagedHalfLifeDays", "threatinc_postureStagedFloor", "threatinc_outpostChance", "threatinc_homeYards" }) {
						changed |= drop(json, key);
					}
				}
				// 2026-12-09, the user: notices clear after about three months
				if (from < 23) {
					changed |= bump(json, "threatinc_noticeIntelDays", 60, 90, false);
				}
				if (changed) {
					settings.writeTextFileToCommon(path, json.toString(3));
					// LunaLib re-reads its stored file
					LunaSettings.SettingsCreator.refresh(ThreatIncConfig.MOD_ID);
					Global.getLogger(LunaConfigBridge.class).info(
							"[ThreatInc] LunaLib settings moved to the current defaults where they still held the old ones");
				}
			}
			settings.writeTextFileToCommon(MIGRATION_MARKER, String.valueOf(MIGRATION_VERSION));
		} catch (Throwable t) {
			Global.getLogger(LunaConfigBridge.class).warn("[ThreatInc] LunaLib settings migration skipped", t);
		}
	}

	protected static int parseVersion(String text) {
		try {
			return Integer.parseInt(text.trim());
		} catch (Throwable t) {
			return 0;
		}
	}

	/**
	 * Moves a stored value still at {@code oldDefault} to {@code newDefault};
	 * true when it did. An Int setting is written as an integer: LunaLib parses
	 * its stored text, and "25.0" is no int.
	 */
	protected static boolean bump(JSONObject json, String key, double oldDefault, double newDefault,
			boolean asInt) throws Exception {
		if (!json.has(key)) return false;
		if (Math.abs(json.getDouble(key) - oldDefault) > 0.001) return false;
		if (asInt) json.put(key, (int) Math.round(newDefault));
		else json.put(key, newDefault);
		return true;
	}

	/** Removes a retired knob from the store, whatever it held; true when it was there. */
	protected static boolean drop(JSONObject json, String key) {
		if (!json.has(key)) return false;
		json.remove(key);
		return true;
	}

	/**
	 * The Boolean twin of bump: getDouble on a stored JSON boolean throws,
	 * and that would abort the whole migration on every launch.
	 */
	protected static boolean bumpBoolean(JSONObject json, String key, boolean oldDefault, boolean newDefault)
			throws Exception {
		if (!json.has(key)) return false;
		Object stored = json.get(key);
		boolean value;
		if (stored instanceof Boolean) value = (Boolean) stored;
		else if (stored instanceof String) value = Boolean.parseBoolean(((String) stored).trim());
		else return false;
		if (value != oldDefault) return false;
		json.put(key, newDefault);
		return true;
	}
}
