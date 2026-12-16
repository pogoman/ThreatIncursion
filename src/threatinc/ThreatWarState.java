package threatinc;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.util.Misc;

/**
 * WAR MODE - the gate on the whole strategy layer (docs/strategy-layer.md).
 *
 * <p>NPC factions behave exactly as vanilla until the Threat strikes one of
 * their colonies. That strike mobilises the faction: from then on its
 * colonies accrue visible reserves ({@link ThreatReserves}), its logistics
 * run ({@link ThreatConvoys}), its expeditions draw real troops from those
 * reserves, and its fleets appear on the war board. Nothing about a faction
 * that has not been struck is touched. The player's faction is different:
 * it mobilises only when the player chooses to, from their own tab on the
 * war board, and stands down the same way. Mobilising puts every player
 * colony on War footing (its wartime demand) and seeds reserves; standing
 * down lifts the footing and freezes the reserves. A strike on a player
 * world never mobilises the player by itself.
 *
 * <p>Stateless like the other managers: the record lives in persistent data.
 */
public class ThreatWarState {

	public static final String KEY_WARS = "threatinc_factionWar";

	/** One mobilised faction. Serialized into the save via persistent data. */
	public static class FactionWar {
		public String factionId;
		public long enteredTimestamp;
		public long lastStruckTimestamp;
		public String lastStruckMarketId;
		public int strikesSuffered;
	}

	@SuppressWarnings("unchecked")
	public static Map<String, FactionWar> wars() {
		Object val = Global.getSector().getPersistentData().get(KEY_WARS);
		if (!(val instanceof Map)) {
			val = new LinkedHashMap<String, FactionWar>();
			Global.getSector().getPersistentData().put(KEY_WARS, val);
		}
		return (Map<String, FactionWar>) val;
	}

	/** The master switch: with the layer off nobody is ever "at war". */
	public static boolean enabled() {
		return ThreatIncConfig.enabled() && ThreatIncConfig.strategyEnabled();
	}

	public static boolean isAtWar(String factionId) {
		return enabled() && factionId != null && wars().containsKey(factionId);
	}

	public static boolean isAtWar(FactionAPI faction) {
		return faction != null && isAtWar(faction.getId());
	}

	public static FactionWar get(String factionId) {
		if (factionId == null) return null;
		return wars().get(factionId);
	}

	/**
	 * Whether any NPC faction has mobilised: the war the swarm opens on its own terms
	 * (IncursionManager.openingWaits). The player's own mobilisation is not the war - the
	 * swarm strikes the player's worlds outside the opening (the user, 2026-10-11).
	 */
	public static boolean npcAtWar() {
		for (String id : warFactionIds()) {
			if (!Factions.PLAYER.equals(id)) return true;
		}
		return false;
	}

	/** Ids of every mobilised faction, in mobilisation order. */
	public static List<String> warFactionIds() {
		if (!enabled()) return new ArrayList<String>();
		return new ArrayList<String>(wars().keySet());
	}

	/**
	 * A Threat strike has been launched at this colony: its faction is at war
	 * from this moment. Called from IncursionManager.launchStrike for NPC and
	 * player worlds alike. Records the strike either way.
	 */
	public static void recordStrike(MarketAPI struck) {
		if (!enabled() || struck == null) return;
		FactionAPI faction = struck.getFaction();
		if (faction == null || Factions.THREAT.equals(faction.getId())) return;
		String id = faction.getId();
		long now = Global.getSector().getClock().getTimestamp();
		FactionWar war = wars().get(id);
		if (war == null && !faction.isPlayerFaction()) {
			war = mobilise(faction, "struck at " + struck.getName());
		}
		if (war == null) return; // the player mobilises by choice, not by being struck
		war.lastStruckTimestamp = now;
		war.lastStruckMarketId = struck.getId();
		war.strikesSuffered++;
	}

	/**
	 * Enter war mode for a faction not yet in it: record it, add the War
	 * footing's demand, seed its depots, and tell the player.
	 * Returns the record, or null if the faction was already at war.
	 */
	public static FactionWar mobilise(FactionAPI faction, String why) {
		return mobilise(faction, why, true);
	}

	/** As above; {@code notify} false sends no notice (the caller sends one for several, IncursionManager.mobiliseAtPhase). */
	public static FactionWar mobilise(FactionAPI faction, String why, boolean notify) {
		if (!enabled() || faction == null) return null;
		String id = faction.getId();
		// never the pseudo "neutral" faction: ownerless stations get struck too,
		// and it has no colonies and no navy to mobilise; never an excluded
		// faction (pirates): raiders, not a navy
		if (Factions.THREAT.equals(id) || faction.isNeutralFaction() || excluded(id)
				|| wars().containsKey(id)) return null;
		float late = lateMonths(id);
		FactionWar war = new FactionWar();
		war.factionId = id;
		war.enteredTimestamp = Global.getSector().getClock().getTimestamp();
		war.lastStruckTimestamp = war.enteredTimestamp;
		wars().put(id, war);
		// the War footing's demand first - syncWarFooting recomputes the
		// economy, so vanilla's imports of it are in availability - then the
		// depots, seeded at the rate they will actually bank. The other way
		// round an importer seeded nothing but militia (2026-09-24)
		ThreatReserves.syncWarFooting(warFactionIds());
		ThreatReserves.seed(id, late);
		ThreatHulls.lateStart(id, late);
		if (notify) ThreatNotice.titled("Mobilised for War").icon(faction)
				.line("%s has mobilised for war against the Threat.", ThreatNotice.faction(faction))
				.line("Its colonies now stock marines, armaments, fuel and supplies.")
				.send();
		ThreatIncConfig.log("War mode: " + id + " mobilised (" + why + ")");
		return war;
	}

	/** Persistent: the day on the war clock (ThreatIncData.daysSinceStart) the first NPC faction mobilised - the war's opening. */
	protected static final String KEY_WAR_OPENED = "threatinc_warOpenedDay";

	/**
	 * THE LATE WAR'S HEAD START (the user, 2026-12-15, after hw360a opened at day 1,707 against 167 hives where four
	 * other games of the seed opened at 1,133-1,348: "if war starts late starting resources for human factions should
	 * be scaled accordingly to give them boost"): the months the war opened after lateWarFromDay, times
	 * lateWarBoostMult, lateWarMaxMonths at most. A mobilising faction's depots are seeded with that many months
	 * of banking more (ThreatReserves.seed) and its navy with that many months of its yards' output
	 * (ThreatHulls.lateStart). Counted from the WAR's opening - the first NPC faction to mobilise, recorded here -
	 * not the faction's own day: one that joins years into a war that opened on time gets nothing. 0 for the
	 * player (their stock is their own), and in a save whose war opened before this build.
	 */
	protected static float lateMonths(String factionId) {
		float mult = ThreatIncConfig.lateWarBoostMult();
		if (mult <= 0f || Factions.PLAYER.equals(factionId)) return 0f;
		Map<String, Object> data = Global.getSector().getPersistentData();
		Object opened = data.get(KEY_WAR_OPENED);
		if (!(opened instanceof Float)) {
			for (String other : wars().keySet()) if (!Factions.PLAYER.equals(other)) return 0f; // opened before this build
			opened = Float.valueOf(ThreatIncData.daysSinceStart());
			data.put(KEY_WAR_OPENED, opened);
		}
		float months = Math.max(0f, ((Float) opened - ThreatIncConfig.lateWarFromDay()) / 30f) * mult;
		return Math.min(months, Math.max(0f, ThreatIncConfig.lateWarMaxMonths()));
	}

	/** A faction that takes no part in the war effort (warExcludedFactions - pirates by default). */
	public static boolean excluded(String factionId) {
		return factionId != null && ThreatIncConfig.warExcludedFactions().contains(factionId);
	}

	/** Whether the player may mobilise: the layer on, not yet at war, and a colony to put on footing. */
	public static boolean playerMayMobilise() {
		return enabled() && !wars().containsKey(Factions.PLAYER)
				&& !Misc.getPlayerMarkets(false).isEmpty();
	}

	/** The player's choice, from the war board: mobilise their own faction. */
	public static void mobilisePlayer() {
		if (!playerMayMobilise()) return;
		mobilise(Global.getSector().getFaction(Factions.PLAYER), "by the player's order");
	}

	/**
	 * The player's choice, from the war board: stand their faction down. The
	 * War footing is lifted from every player colony and the reserves are
	 * kept, frozen, exactly as an NPC faction's are when it stands down.
	 */
	public static void standDownPlayer() {
		if (!enabled() || !wars().containsKey(Factions.PLAYER)) return;
		wars().remove(Factions.PLAYER);
		ThreatReserves.syncWarFooting(warFactionIds());
		ThreatNotice.titled("Stood Down").icon(Global.getSector().getFaction(Factions.PLAYER))
				.line("Your faction has stood down from war footing.")
				.line("Your colonies no longer stock for the war effort.")
				.line("What they hold is kept.")
				.send();
		ThreatIncConfig.log("War mode: player stood down by order");
	}

	/** Persistent marker: the one-time backfill below has run for this save. */
	public static final String KEY_BACKFILL = "threatinc_factionWarBackfill";

	/**
	 * Existing saves: war mode is recorded when a strike LAUNCHES, so a save
	 * updated mid-war has expeditions in flight and task forces out against
	 * factions nobody flagged. Once per save, mobilise every faction that is
	 * evidently already fighting - a target of any strike in flight, or the
	 * owner of any task force out - and count those strikes. Also catches a
	 * strike that slipped through while the layer was disabled.
	 */
	public static void backfill() {
		if (!enabled()) return;
		Object done = Global.getSector().getPersistentData().get(KEY_BACKFILL);
		if (done instanceof Boolean && (Boolean) done) return;
		Global.getSector().getPersistentData().put(KEY_BACKFILL, true);
		int mobilised = 0;
		for (Object curr : IncursionManager.getStrikeList()) {
			if (!(curr instanceof com.fs.starfarer.api.impl.campaign.intel.group.GenericRaidFGI)) continue;
			com.fs.starfarer.api.impl.campaign.intel.group.GenericRaidFGI fgi =
					(com.fs.starfarer.api.impl.campaign.intel.group.GenericRaidFGI) curr;
			if (fgi.isEnded() || fgi.isEnding()) continue;
			if (fgi.getParams() == null || fgi.getParams().raidParams == null) continue;
			for (MarketAPI target : fgi.getParams().raidParams.allowedTargets) {
				if (target == null || target.getFaction() == null) continue;
				boolean was = isAtWar(target.getFactionId());
				recordStrike(target);
				if (!was && isAtWar(target.getFactionId())) mobilised++;
			}
		}
		for (Object curr : IncursionManager.getResponseList()) {
			if (!(curr instanceof ThreatResponseIntel)) continue;
			ThreatResponseIntel r = (ThreatResponseIntel) curr;
			if (r.isEnded() || r.isEnding() || r.getFaction() == null) continue;
			if (r.getFaction().isPlayerFaction()) continue; // the player's choice alone
			// mobilise without a strike record: the task force IS the evidence
			if (mobilise(r.getFaction(), "task force out") != null) mobilised++;
		}
		ThreatReserves.syncWarFooting(warFactionIds());
		ThreatIncConfig.log("War mode backfill: " + mobilised + " faction(s) mobilised from "
				+ "expeditions and task forces already in flight");
	}

	/**
	 * Stand-down check, on the fast poll. With warModeStandDownDays at 0 a
	 * mobilised faction stays mobilised for the rest of the game; otherwise it
	 * stands down that many days after its last strike, provided no live hive
	 * remains within expedition range of any of its military worlds. Reserves
	 * are kept, frozen, when it does. The player's faction is not on the
	 * timer: it mobilises and stands down by the player's order only.
	 */
	public static void poll() {
		if (!enabled()) return;
		backfill();
		// a "neutral" record left by an older build, which mobilised it when an
		// ownerless station was struck; or a faction excluded since the save
		// was made (pirates, 2026-09-05) - it stands down, reserves kept
		for (String id : new ArrayList<String>(wars().keySet())) {
			FactionAPI faction = Global.getSector().getFaction(id);
			boolean bogus = faction == null || faction.isNeutralFaction();
			if (!bogus && !excluded(id)) continue;
			wars().remove(id);
			ThreatReserves.syncWarFooting(warFactionIds());
			if (bogus) {
				ThreatIncConfig.log("War mode: dropped " + id + " (not a real faction)");
			} else {
				ThreatColonyManager.announce(ThreatNotice.titled("Stood Down").icon(faction)
						.line("%s takes no part in the war effort: stood down.",
								ThreatNotice.faction(faction)));
				ThreatIncConfig.log("War mode: dropped " + id + " (excluded from mobilisation)");
			}
		}
		// the swarm gone from the sector (sl2, 2026-10-06: two factions flew patrols five years after the last hive)
		if (ThreatIncConfig.warStandDownOnEradication() && ThreatIncursionIntel.isEradicated()) {
			for (String id : new ArrayList<String>(wars().keySet())) {
				if (Factions.PLAYER.equals(id)) continue;
				FactionAPI faction = Global.getSector().getFaction(id);
				wars().remove(id);
				ThreatReserves.syncWarFooting(warFactionIds());
				ThreatColonyManager.announce(ThreatNotice.titled("Stood Down").icon(faction)
						.line("%s has stood down from war footing.", faction == null ? id : ThreatNotice.faction(faction))
						.line("The swarm is gone from the sector."));
				ThreatIncConfig.log("War mode: " + id + " stood down - the swarm is eradicated");
			}
		}
		float days = ThreatIncConfig.warModeStandDownDays();
		if (days <= 0f) return;
		for (String id : new ArrayList<String>(wars().keySet())) {
			FactionWar war = wars().get(id);
			if (war == null || Factions.PLAYER.equals(id)) continue;
			float since = Global.getSector().getClock().getElapsedDaysSince(war.lastStruckTimestamp);
			if (since < days) continue;
			FactionAPI faction = Global.getSector().getFaction(id);
			if (faction != null && hiveInReach(faction)) continue;
			wars().remove(id);
			ThreatColonyManager.announce(ThreatNotice.titled("Stood Down").icon(faction)
					.line("%s has stood down from war footing.",
							faction == null ? id : ThreatNotice.faction(faction))
					.line("No hive remains in reach and the swarm has not struck for %s days.",
							(int) days));
			ThreatIncConfig.log("War mode: " + id + " stood down");
		}
	}

	/** Whether any known live hive system lies within expedition range of one of the faction's military worlds. */
	public static boolean hiveInReach(FactionAPI faction) {
		for (MarketAPI market : ThreatReserves.marketsOf(faction.getId())) {
			if (!IncursionManager.hasMilitary(market)) continue;
			if (market.getStarSystem() == null) continue;
			// the fuel radius too: billed reach shrinks with the stock, and a
			// faction that spent its stock is not out of the war (review, 2026-10-01)
			float range = Math.max(IncursionManager.expeditionRangeLY(market),
					ThreatColonyManager.fuelRangeLY(market));
			for (MarketAPI hive : ThreatIncData.getAllLiveColonyMarkets()) {
				StarSystemAPI system = hive.getStarSystem();
				if (system == null || !ThreatScouts.sectorKnows(hive)) continue;
				if (Misc.getDistanceLY(market.getStarSystem().getLocation(),
						system.getLocation()) <= range) {
					return true;
				}
			}
		}
		return false;
	}

	public static String displayName(String factionId) {
		FactionAPI faction = Global.getSector().getFaction(factionId);
		if (faction == null) return factionId;
		// vanilla's "independent" and "pirates" are lower-case; a label is not
		return faction.isPlayerFaction() ? "Your faction" : Misc.ucFirst(faction.getDisplayName());
	}
}
