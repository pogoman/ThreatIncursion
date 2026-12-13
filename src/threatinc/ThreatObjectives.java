package threatinc;

import java.awt.Color;

import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.Industries;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

/**
 * THE LEDGER'S NOTES (the user, 2026-10-30 16:30: "Each entry should read Worlds: x, Mass: y Remark: Size 8
 * Fuel Production or Remark: Starving, Remark: Feeding ... dont worry about isolated etc player can figure
 * that out via map"). Everything here reads the player's report of the system (ThreatIntel: what a scout,
 * an allied fleet or the player's own fleet last saw there), never the live world. The cell
 * ({@link #cellText}): the worlds, the strata mass as seen, and one remark ({@link #remark}) - "Scout
 * lost" (a party sent there lost since the last look, ThreatIntel.lostDay), "Never scouted", "Strike
 * staging" (swarms massing for a strike when seen), "Starving" (a Core starving when seen), the system's
 * largest producer as "Size 8 Fuel Production" (fuel before metals before ore at a size), "Feeding" (a
 * Core fed in full and growing when seen). The Age column is days since the newest of the report and a
 * loss ({@link #ageText}); the row tooltip lists each world as seen.
 */
public class ThreatObjectives {

	/** The cell: "Worlds: 3, Mass: 24,000, Size 8 Fuel Production"; a seeded system its stage alone. */
	public static String cellText(ThreatWarBoard.Entry e) {
		if (!e.isColony()) {
			return ThreatIncData.STAGE_COLONIZING.equals(e.stage) ? "Colonizing" : "Seeded";
		}
		float mass = massSeen(e);
		// no "Remark:" label (the user, 2026-10-30 17:00); the age at the end, "(25d)", in place of the Age column (17:50)
		String age = ageText(e);
		// the system's top undisrupted producer always shows, the state beside it (the user, 2026-12-11: "this should
		// always show the most important industry in the system. undisrupted ... now that we took our fuel
		// production it should list the next highest value target")
		String target = bestMade(e);
		String state = state(e);
		String note = target != null && state != null ? target + ", " + state
				: target != null ? target : state != null ? state : "-";
		return "Worlds: " + e.markets.size() + ", Mass: " + (mass >= 0f ? n(mass) : "?") + ", " + note
				+ (age != null ? " (" + age + ")" : "");
	}

	/** The one remark, the most important first: the state, else the top undisrupted producer, else "-". */
	public static String remark(ThreatWarBoard.Entry e) {
		String state = state(e);
		if (state != null) return state;
		String best = bestMade(e);
		return best != null ? best : "-";
	}

	/** The system's state as last seen, the most important first: Scout lost, Never scouted, Strike staging, Starving, Feeding; null for none. */
	public static String state(ThreatWarBoard.Entry e) {
		float lost = ThreatIntel.lostDay(Factions.PLAYER, e.systemId);
		float seenDay = e.seen != null ? e.seen.day : -1f;
		if (lost >= 0f && lost > seenDay) return "Scout lost";
		if (e.seen == null) return "Never scouted";
		boolean starving = false, feeding = false, staging = false;
		for (MarketAPI m : e.markets) {
			ThreatIntel.Report s = ThreatWarBoard.seenOver(e.seen, m);
			if (s == null) continue;
			if (s.worldStaging(m.getId()) > 0f) staging = true;
			int fed = s.worldFed(m.getId());
			if (fed == ThreatWarBoard.STARVING) starving = true;
			if (fed == ThreatWarBoard.GROWING) feeding = true;
		}
		if (staging) return "Strike staging";
		if (starving) return "Starving";
		if (feeding) return "Feeding";
		return null;
	}

	/** The cell's colour: a lost party in the loss colour, a strike staging in the Threat's, nothing known grey, else the highlight. */
	public static Color noteColor(ThreatWarBoard.Entry e, Color bright, Color h, Color gray, Color loss) {
		String r = e.isColony() ? remark(e) : "";
		if ("Never scouted".equals(r) || "-".equals(r)) return gray;
		if ("Scout lost".equals(r)) return loss;
		if ("Strike staging".equals(r)) return bright;
		return h;
	}

	/**
	 * The note's age: days since the player's report (Report.age, the census's own arithmetic) or since a newer
	 * lost party - "25d", "today"; null when nothing is known. The Age column it replaced (16:00-17:50) read "-"
	 * on every row for a reason never found.
	 */
	public static String ageText(ThreatWarBoard.Entry e) {
		float lost = ThreatIntel.lostDay(Factions.PLAYER, e.systemId);
		float seenDay = e.seen != null ? e.seen.day : -1f;
		int days;
		if (lost >= 0f && lost > seenDay) days = (int) Math.max(0f, ThreatPosture.today() - lost);
		else if (e.seen != null) days = (int) e.seen.age();
		else return null;
		return days < 1 ? "today" : days + "d";
	}

	/** The row tooltip's lines: the loss, the last look, then each world as the report saw it. */
	public static void addTooltip(TooltipMakerAPI tooltip, ThreatWarBoard.Entry e, float pad) {
		Color h = Misc.getHighlightColor();
		float lost = ThreatIntel.lostDay(Factions.PLAYER, e.systemId);
		float seenDay = e.seen != null ? e.seen.day : -1f;
		float first = pad;
		if (lost >= 0f && lost > seenDay) {
			tooltip.addPara("A scouting party sent there was lost %s days ago; nothing newer is known.", first, h,
					"" + (int) Math.max(0f, ThreatPosture.today() - lost));
			first = 4f;
		}
		if (e.seen == null) {
			tooltip.addPara("Never scouted.", first);
			return;
		}
		tooltip.addPara("Last look " + ThreatIntel.when(e.seen) + ".", first);
		for (MarketAPI m : e.markets) {
			ThreatIntel.Report s = ThreatWarBoard.seenOver(e.seen, m);
			if (s == null) continue;
			int size = s.worldSize(m.getId());
			float strata = s.worldStrata(m.getId());
			StringBuilder b = new StringBuilder(m.getName() + ": ");
			b.append(size > 0 ? "size " + size : "size ?");
			b.append(", ").append(strata >= 0f ? n(strata) + " strata" : "strata ?");
			for (String ind : s.worldMade(m.getId())) b.append(", ").append(what(ind));
			int fed = s.worldFed(m.getId());
			if (fed == ThreatWarBoard.STARVING) b.append(", Core starving");
			else if (fed == ThreatWarBoard.GROWING) b.append(", Core fed in full");
			else if (fed == ThreatWarBoard.HOLDING) b.append(", Core holding");
			float massing = s.worldStaging(m.getId());
			if (massing > 0f) b.append(", ").append(n(massing)).append(" FP massing for a strike");
			tooltip.addPara(b.toString() + ".", 4f);
		}
	}

	/**
	 * THE ROW'S HOVER (the user, 2026-12-13: "we need more notes when the mouse hovers over ... status of all
	 * structures on each planet that a fleet has come in proximity/interacted with. So that means disruption
	 * days. These can update daily as we can extrapolate remaining disruption days from the initial disruption
	 * event ... just a row for each planet and if planet not visited can just be ???"). One line a world from
	 * the player's report (ThreatIntel.Report.structures), never the live world: its structures as seen, a
	 * disrupted one followed by the days it has left, counted down from the report's day; "???" for a world no
	 * report covers.
	 */
	public static void addStructures(TooltipMakerAPI tooltip, ThreatWarBoard.Entry e, float pad) {
		float first = pad;
		for (MarketAPI m : e.markets) {
			java.util.List<String> days = new java.util.ArrayList<String>();
			String line = structureLine(ThreatWarBoard.seenOver(e.seen, m), m, days);
			if (line == null) tooltip.addPara(m.getName().replace("%", "%%") + ": %s", first, Misc.getGrayColor(), "???");
			else tooltip.addPara(line, first, Misc.getHighlightColor(), days.toArray(new String[0]));
			first = 3f;
		}
	}

	/**
	 * One world's line for {@link #addStructures}: "Rathon: Spaceport %s, Mining %s, Fuel Production", a "%s" for
	 * each disrupted structure and its days left ("46d") added to days; null when the report does not cover
	 * the world or predates the record.
	 */
	public static String structureLine(ThreatIntel.Report s, MarketAPI m, java.util.List<String> days) {
		String seen = s != null && s.structures != null ? s.structures.get(m.getId()) : null;
		if (seen == null) return null;
		int age = (int) s.age();
		StringBuilder b = new StringBuilder(m.getName().replace("%", "%%") + ": ");
		int listed = 0;
		for (String part : seen.split(",")) {
			int colon = part.lastIndexOf(':');
			if (colon <= 0) continue;
			String id = part.substring(0, colon);
			int left = 0;
			try {
				left = Integer.parseInt(part.substring(colon + 1)) - age;
			} catch (NumberFormatException ex) {
				left = 0;
			}
			com.fs.starfarer.api.loading.IndustrySpecAPI spec = null;
			try {
				spec = com.fs.starfarer.api.Global.getSettings().getIndustrySpec(id);
			} catch (RuntimeException ex) {
				spec = null;
			}
			if (listed++ > 0) b.append(", ");
			b.append((spec != null ? spec.getName() : id).replace("%", "%%"));
			if (left > 0) {
				b.append(" %s");
				days.add(left + "d");
			}
		}
		if (listed == 0) b.append("none");
		return b.toString();
	}

	/** Strata over the system's worlds as the report saw them, -1 when none recorded. */
	protected static float massSeen(ThreatWarBoard.Entry e) {
		float mass = 0f;
		boolean any = false;
		for (MarketAPI m : e.markets) {
			ThreatIntel.Report s = ThreatWarBoard.seenOver(e.seen, m);
			float st = s != null ? s.worldStrata(m.getId()) : -1f;
			if (st < 0f) continue;
			mass += st;
			any = true;
		}
		return any ? mass : -1f;
	}

	/**
	 * "Size 8 Fuel Production": the largest producer the report saw in the system that is not disrupted now (fuel
	 * before metals before ore at a size) - the next target for a sat bomb; null with none. Disruption is read
	 * off the world as it stands: the player's own bombs did it, and a hive's disruption is not in a report.
	 */
	protected static String bestMade(ThreatWarBoard.Entry e) {
		String bestInd = null;
		int bestSize = -1, bestRank = 0;
		for (MarketAPI m : e.markets) {
			ThreatIntel.Report s = ThreatWarBoard.seenOver(e.seen, m);
			if (s == null) continue;
			int size = s.worldSize(m.getId());
			for (String ind : s.worldMade(m.getId())) {
				com.fs.starfarer.api.campaign.econ.Industry live = m.getIndustry(ind);
				if (live != null && live.isDisrupted()) continue;
				int rank = Industries.FUELPROD.equals(ind) ? 3 : Industries.REFINING.equals(ind) ? 2 : 1;
				if (size > bestSize || (size == bestSize && rank > bestRank)) {
					bestSize = size;
					bestRank = rank;
					bestInd = ind;
				}
			}
		}
		if (bestInd == null) return null;
		return (bestSize > 0 ? "Size " + bestSize + " " : "") + what(bestInd);
	}

	protected static String what(String industry) {
		return Industries.FUELPROD.equals(industry) ? "Fuel Production" : Industries.REFINING.equals(industry) ? "Refining" : "Mining";
	}

	protected static String n(float v) {
		return Misc.getWithDGS(Math.round(v));
	}
}
