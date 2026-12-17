package threatinc;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.util.Misc;

/**
 * THE OFFENSIVE - the swarm's grand strategy (the user, 2026-10-07: "they should go
 * through periods where they are saving and then do a multi pronged attack on all
 * known systems ... if they are losing ... focus on nearby bases only ... it depends
 * on their resources vs the known resources of their enemy").
 *
 * Every monthly pass (IncursionManager.tryStrikes) the hive prices a strike at every
 * target system it knows - one prong a system, from the nearest hive system that can
 * stage it, sized by stagedPlan to outweigh the strongest defence seen there - and
 * reads its means: the strike fund, and what the fund gains a month until the
 * campaign's deadline. The campaign is the most valuable set of prongs the means pay
 * by the deadline (value per fleet point, the stance's weights); nothing sails until
 * the fund holds the whole set's bill, then every prong launches in the same pass.
 * At the deadline the fund pays what it can and a new campaign starts. With
 * strikeStagedGarrisons a prong takes the hive's spare Defense Swarms first, up to
 * its need, and the fund builds only what is missing; one pass shares the spare
 * among its prongs (Spares) and a held prong earmarks its swarms until its day
 * (earmarked). Losing, by degree (ThreatStance.losingPressure, 0-1): the reach
 * shrinks from every known target toward offensiveNearLY of a live hive, spoiling
 * blows weigh more, and the horizon shortens toward offensiveLosingMonths.
 * A front of its own short of troops gets its relief strike at once, outside the
 * campaign (strikeReliefFirst), as before. The war's opening strikes keep their floor
 * (strikeStagedMinFP). Off (swarmOffensive): the closest payable target, one a pass.
 * State: threatinc_offensive -> {campaign start day}. docs/strikes-staged.md.
 */
public class ThreatOffensive {

	protected static final String KEY = "threatinc_offensive";
	protected static final String KEY_CHEAPEST = "threatinc_offensiveCheapest";

	/** One strike of the campaign: the target, who stages it and what it costs the fund. */
	protected static class Prong {
		MarketAPI target, staging;
		StarSystemAPI source;
		/** The fund's bill, the strike's fleet points, its passage fuel (round trip) and days away. */
		float cost, fp, fuel, days, ly, score, def, expected;
		/** An approach: a forward base within offensiveApproachLY of its staging hive stands in its system - priced first, whatever the focus. */
		boolean approach;
		/** The plan it was priced at: the garrison swarms it takes from which hive systems (spareFP of them). */
		IncursionManager.StagedPlan plan;

		/** Supplies its trip burns beyond what its garrison swarms paid at home (ThreatReach.awayFP). */
		float supplies() {
			return ThreatReach.suppliesPerMonth(ThreatReach.awayFP(fp, plan != null ? plan.spareFP : 0f))
					* Math.max(1f, days) / 30f;
		}

		/** Fleet points a month it keeps away beyond the garrison swarms' home charge (sustainableFP's unit). */
		float awayFP() {
			return ThreatReach.awayFP(fp, plan != null ? plan.spareFP : 0f);
		}
	}

	/**
	 * The hive's spare Defense Swarms one pass shares among its prongs (strikeStagedGarrisons): a
	 * prong takes the first fleets of each system's walk (IncursionManager.stagedPlan), so what it
	 * took is skipped for the next, as consumeGarrison will take them in the same order.
	 */
	protected static class Spares {
		final IncursionManager im;
		final Map<String, List<IncursionManager.StagedSpare>> bySource = new HashMap<String, List<IncursionManager.StagedSpare>>();
		/** Colony id -> garrison fleets of its walk already given to a prong (its entries in the gather order, in order). */
		final Map<String, Integer> taken = new HashMap<String, Integer>();

		Spares(IncursionManager im) {
			this.im = im;
		}

		/** What is left for a prong staged in this system, in the gather order (IncursionManager.stagedSpares). */
		List<IncursionManager.StagedSpare> left(StarSystemAPI source) {
			List<IncursionManager.StagedSpare> all = bySource.get(source.getId());
			if (all == null) {
				all = im.stagedSpares(source);
				bySource.put(source.getId(), all);
			}
			// a colony has an entry a tier: the fleets given so far skip its first entry, then its next
			Map<String, Integer> skip = new HashMap<String, Integer>(taken);
			List<IncursionManager.StagedSpare> out = new ArrayList<IncursionManager.StagedSpare>();
			for (IncursionManager.StagedSpare s : all) {
				Integer t = skip.get(s.colony.getId());
				int k = t != null ? t : 0;
				if (k >= s.walk.size()) {
					skip.put(s.colony.getId(), k - s.walk.size());
					continue;
				}
				skip.put(s.colony.getId(), 0);
				IncursionManager.StagedSpare c = new IncursionManager.StagedSpare();
				c.colony = s.colony;
				c.ly = s.ly;
				c.tier = s.tier;
				c.dist = s.dist;
				c.size = s.size;
				c.score = s.score;
				c.walk = s.walk.subList(k, s.walk.size());
				out.add(c);
			}
			return out;
		}

		void take(Prong p) {
			if (p.plan == null) return;
			for (int i = 0; i < p.plan.from.size(); i++) {
				String id = p.plan.from.get(i).getId();
				Integer t = taken.get(id);
				taken.put(id, (t != null ? t : 0) + p.plan.counts.get(i));
			}
		}
	}

	/** The campaign's start (the last launch), or NaN for none - never -1: the calendar's days are negative (facts.md, "Why is 0 a bad never"). */
	protected static float startDay() {
		Object v = Global.getSector().getPersistentData().get(KEY);
		return v instanceof float[] && ((float[]) v).length > 0 ? ((float[]) v)[0] : Float.NaN;
	}

	protected static void setStartDay(float day) {
		Global.getSector().getPersistentData().put(KEY, new float[] { day });
	}

	/**
	 * The fund's bill of the cheapest prong the last pass priced whose passage the fuel in stock pays and whose
	 * supplies away the free stock and the spare keep (2026-10-11, hw151c), costing at least a month's saving of the
	 * fund (hw152c: 15-31 FP prongs flipped the chest), or 0 for none: what a full chest must be
	 * able to field (ThreatStance.evaluate - hw70, 2026-10-08: a 4-hive fund read full at 1,800 FP with the
	 * cheapest prong at 8,244, and the chest's feeding held the spread until the war).
	 */
	public static float cheapestProngCost() {
		Object v = Global.getSector().getPersistentData().get(KEY_CHEAPEST);
		return v instanceof Float ? (Float) v : 0f;
	}

	protected static void setCheapestProngCost(float cost) {
		Global.getSector().getPersistentData().put(KEY_CHEAPEST, cost);
	}

	protected static final String KEY_TRIP_SHORT = "threatinc_offensiveTripShort";

	/**
	 * The supplies in stock the cheapest prong the fund and the fuel could send lacks for its trip beyond what the
	 * flow pays over it, when no prong passes the supplies away (the last pass); 0 when one does or none is priced.
	 * The navy's upkeep leaves it in the stock (ThreatFuel.keptAhead, K2 2026-10-13: hw177c's offensive read "out on
	 * the supplies away (0 free)" for 11 passes with the fund at 55-72k).
	 */
	public static float tripShort() {
		Object v = Global.getSector().getPersistentData().get(KEY_TRIP_SHORT);
		return v instanceof Float ? (Float) v : 0f;
	}

	protected static void setTripShort(float supplies) {
		Global.getSector().getPersistentData().put(KEY_TRIP_SHORT, Math.max(0f, supplies));
	}

	/** The monthly pass: relief strikes at once, then the campaign - saved for, or launched whole. */
	public static void pass(IncursionManager im) {
		float day = ThreatPosture.today();
		setCheapestProngCost(0f);
		setTripShort(0f);
		Map<String, MarketAPI> stagings = new HashMap<String, MarketAPI>();
		Map<String, StarSystemAPI> sources = new HashMap<String, StarSystemAPI>();
		for (String systemId : new ArrayList<String>(ThreatIncData.colonyMarkets().keySet())) {
			MarketAPI colony = ThreatColonyManager.pickStrikeStaging(systemId, true);
			StarSystemAPI source = im.getSystem(systemId);
			if (colony == null || source == null) continue;
			stagings.put(systemId, colony);
			sources.put(systemId, source);
		}
		if (stagings.isEmpty()) return;
		// DEFENCE FIRST (the user, 2026-10-10, C1): a hive short of what today's pressure needs held prices no
		// prong - the fund stands for the defence (payDefence) until every hive can stand what is over it
		if (ThreatIncConfig.defenceFirst()) {
			float shortFP = ThreatPosture.defenceShortFP();
			if (shortFP > 0f) {
				note("Offensive: the defence first - " + ThreatPosture.defenceShortSummary() + "; the fund ("
						+ (int) ThreatColonyManager.strikeFund() + " FP, +" + (int) ThreatColonyManager.strikeFundPerMonth()
						+ "/mo) pays it, no prong priced");
				return;
			}
		}
		// the war's opening waits on the fund bar (IncursionManager.stagedPlan, strikeStagedOpenFP): no prong is
		// priced before it is met - a prong priced earlier was refused on its day every month and its bill, held
		// out of the fund, read the bar 8k higher than it was (hw143b: 14-24k of 40k with an 8k prong held).
		// The player's worlds are outside the opening (the user, 2026-10-11): while the bar holds, the campaign
		// is the player's worlds alone - sized to their defence, launched the pass the fund pays them
		boolean opening = ThreatIncConfig.strikeFundShare() > 0f && IncursionManager.openingWaits()
				&& ThreatColonyManager.strikeFund() < ThreatIncConfig.strikeStagedOpenFP();
		List<MarketAPI> candidates = im.stagedCandidates(null);
		for (MarketAPI m : new ArrayList<MarketAPI>(candidates)) {
			if (scheduled(m) || (opening && !m.isPlayerOwned())) candidates.remove(m);
		}
		if (opening && candidates.isEmpty()) {
			noteQuiet("offensiveopen", "Offensive: no prong priced before the war opens - the strike fund holds "
					+ (int) ThreatColonyManager.strikeFund() + " of " + (int) ThreatIncConfig.strikeStagedOpenFP() + " FP");
			return;
		}
		if (candidates.isEmpty()) return;

		// relief first: a front of the swarm's own short of troops (strikeReliefFirst)
		if (ThreatIncConfig.strikeReliefFirst()) {
			for (MarketAPI target : new ArrayList<MarketAPI>(candidates)) {
				if (!ThreatGroundFronts.wantsExpedition(target)) continue;
				String near = nearest(target, sources);
				if (near == null) continue;
				if (im.launchStrike(stagings.get(near), sources.get(near), target) != null) {
					candidates.remove(target);
					if (!ThreatIncConfig.hiveFogOfWar()) ThreatIncData.markDiscovered(near);
				}
			}
		}

		// the prongs: one a target system, sized for the strongest defence seen in it
		// losing is a trend and a degree (ThreatStance.losingPressure, the user 2026-10-07: "a series of worlds
		// falling not just a one off"), and a war's verdict (hw45b): the reach shrinks from every known target
		// toward offensiveNearLY as it rises; with nothing within the reach, the swarm takes what it knows
		float pressure = ThreatStance.losingPressure();
		boolean losing = pressure > 0f;
		float nearLY = 0f;
		float floorLY = Math.max(0f, ThreatIncConfig.offensiveNearLY());
		if (losing && floorLY > 0f) {
			float farthest = 0f;
			for (MarketAPI target : candidates) {
				String near = target.getStarSystem() != null ? nearest(target, sources) : null;
				if (near != null) farthest = Math.max(farthest,
						Misc.getDistanceLY(sources.get(near).getLocation(), target.getStarSystem().getLocation()));
			}
			if (farthest > floorLY) nearLY = farthest - (farthest - floorLY) * pressure;
			boolean anyNear = false;
			for (MarketAPI target : candidates) {
				String near = target.getStarSystem() != null ? nearest(target, sources) : null;
				if (near != null && Misc.getDistanceLY(sources.get(near).getLocation(), target.getStarSystem().getLocation()) <= nearLY) {
					anyNear = true;
					break;
				}
			}
			if (!anyNear) nearLY = 0f;
		}
		Map<String, float[]> memo = new HashMap<String, float[]>();
		Map<String, Prong> bySystem = new HashMap<String, Prong>();
		float margin = Math.max(1f, ThreatIncConfig.strikeStagedMargin());
		for (MarketAPI target : candidates) {
			if (target.getStarSystem() == null) continue;
			String near = nearest(target, sources);
			if (near == null) continue;
			float ly = Misc.getDistanceLY(sources.get(near).getLocation(), target.getStarSystem().getLocation());
			if (nearLY > 0f && ly > nearLY) continue;
			float def = IncursionManager.sizedDefence(target, memo);
			if (def >= Float.MAX_VALUE) continue;
			Prong have = bySystem.get(target.getStarSystem().getId());
			if (have != null && have.def >= def) continue;
			Prong p = new Prong();
			p.target = target;
			p.staging = stagings.get(near);
			p.source = sources.get(near);
			p.ly = ly;
			p.def = def;
			bySystem.put(target.getStarSystem().getId(), p);
		}
		// APPROACHES FIRST (the user, 2026-10-11, after hw154a: 61 forward bases within 6-17 ly of its hives sailed 532
		// siege passes and 35 of 56 landings took the hive, while the one-faction focus left five factions' bases
		// alone and 14 strikes at bases killed 4): a forward base within offensiveApproachLY of its nearest staging
		// hive makes its system an approach - priced first, nearest first, whatever the focus and whatever its size
		float approachLY = ThreatIncConfig.offensiveApproachLY();
		Set<String> approaches = new HashSet<String>();
		if (approachLY > 0f) {
			for (MarketAPI target : candidates) {
				if (target.getStarSystem() == null || !ThreatFrontlines.isOutpost(target)) continue;
				String near = nearest(target, sources);
				if (near != null && Misc.getDistanceLY(sources.get(near).getLocation(), target.getStarSystem().getLocation()) <= approachLY) {
					approaches.add(target.getStarSystem().getId());
				}
			}
		}
		for (Prong p : bySystem.values()) p.approach = approaches.contains(p.target.getStarSystem().getId());

		// the means by the deadline, and the campaign they pay
		// the means: the spare strata plus what is already budded toward the strikes (ThreatBudding.strikeBound) -
		// a bill budding at the stagings left the fund but is the campaign's; read as the fund alone the campaign
		// read itself poorer every pass of its own budding and never refreshed its orders (2026-10-30)
		float fund = ThreatColonyManager.strikeFund() + ThreatBudding.strikeBound();
		float perMonth = ThreatColonyManager.strikeFundPerMonth();
		float fullHorizon = ThreatIncConfig.offensiveHorizonMonths();
		float horizon = Math.max(1f, fullHorizon - (fullHorizon - ThreatIncConfig.offensiveLosingMonths()) * pressure);
		float start = startDay();
		// (hw42-49: "-1 for none" against day -642,000 reset the start every pass, so the deadline never came)
		if (Float.isNaN(start) || start > day) {
			start = day;
			setStartDay(day);
		}
		float deadline = start + horizon * 30f;
		float monthsLeft = Math.max(0f, (deadline - day) / 30f);
		float budget = fund + perMonth * monthsLeft;
		// LOSING HOLDS THE NAVY (the user, 2026-10-10, D1 after hw143a; bends the 2026-10-07 "losing spends"):
		// from offensiveHoldLosing the campaign prices only what the fund replaces in a month, and the fund above
		// that pays the pressed hives' garrisons (payDefence). hw143a: at the line (2.0k FP a hive against
		// Hegemony's 1,625 median siege) the offensive drew 39k FP of garrison spare into 21 strikes from
		// d3,000, 13 of 15 never landed, the navy per hive fell to 1.0k and every siege won
		float holdAt = ThreatIncConfig.offensiveHoldLosing();
		boolean holding = holdAt > 0f && pressure >= holdAt;
		if (holding) {
			// the hives first, the campaign what is left in the fund today (hw144b: priced "a month's fund" every
			// month, the campaign took the fund's whole income and 8.3k FP of 13 passes reached the hives)
			payDefence(0f);
			float left = Math.max(0f, ThreatColonyManager.strikeFund());
			budget = Math.min(budget, Math.min(left, perMonth));
			note("Offensive: losing " + ThreatStance.losingSummary() + " holds the navy - the pressed hives paid ("
					+ ThreatPosture.defenceShortSummary() + " still short), the campaign prices " + (int) budget + " FP of the "
					+ (int) left + " left");
		}
		// the fuel and the supplies away are summed over the prongs too (hw42a: priced one at a time, the
		// first prong's passage took the whole stock and the held one could not sail on its day)
		float fuelStock = ThreatFuel.stock(), fuelBudget = fuelStock + Math.max(0f, ThreatFuel.perMonth()) * monthsLeft;

		// DEFEAT IN DETAIL (the user, 2026-10-07): the campaign masses on one faction - every known system
		// of the focus - until its worlds answer with under offensiveBrokenAnswer of what the strikes were
		// sized for, or nothing known of it is left to strike; then the next. A campaign spread over four
		// factions split no navy (hw58: 300-5,700 FP prongs against factions fielding 20k); all its prongs
		// at one share that one's. Spoiling blows while losing stay, whoever's.
		// ...and the supplies the prongs burn away: the free stock and the spare flow over the trip, as canSustain
		// allows - not the flow to the deadline (hw46: the hive banks none of its spare, so a campaign waiting on
		// it waited forever); what the set wants beyond that is booked as demand for the planner
		// (the flow signed, as canSustain reads it: floored at 0 the pricing passed a set the launch gate refused)
		float suppliesStock = ThreatReach.freeStock(), suppliesFlow = Math.min(1e9f, ThreatReach.spare());
		String focus = null;
		if (ThreatIncConfig.offensiveFocus() && !bySystem.isEmpty()) {
			focus = chooseFocus(im, bySystem.values(), memo, budget, fuelBudget, suppliesStock, suppliesFlow, margin, losing, pressure);
			if (focus != null) {
				for (Prong p : new ArrayList<Prong>(bySystem.values())) {
					if (focus.equals(p.target.getFactionId()) || (losing && spoiler(p)) || p.approach) continue;
					bySystem.remove(p.target.getStarSystem().getId());
				}
			}
		}
		// what each faction can answer with, as seen: its navy seen elsewhere is shared among the
		// prongs at it (the user, 2026-10-07: the swarm knows what it has seen, not the total)
		Map<String, Integer> atFaction = new HashMap<String, Integer>();
		for (Prong p : bySystem.values()) {
			Integer n = atFaction.get(p.target.getFactionId());
			atFaction.put(p.target.getFactionId(), n == null ? 1 : n + 1);
		}
		// ranked each against the whole spare: its size is the same whoever pays it, and the spare is shared out below
		Spares whole = new Spares(im);
		List<Prong> prongs = new ArrayList<Prong>();
		for (Prong p : bySystem.values()) {
			if (!price(im, p, memo, atFaction.get(p.target.getFactionId()), whole)) continue;
			// losing: the near first, by degree (the spoiling blow's weight is in value)
			p.score = value(p, losing, pressure, margin) / Math.max(1f, price(p))
					/ (losing ? (float) Math.pow(Math.max(1f, p.ly), pressure) : 1f);
			prongs.add(p);
		}
		java.util.Collections.sort(prongs, new java.util.Comparator<Prong>() {
			public int compare(Prong a, Prong b) {
				// the approaches first, nearest first; then by score
				if (a.approach != b.approach) return a.approach ? -1 : 1;
				if (a.approach) return Float.compare(a.ly, b.ly);
				int c = Float.compare(b.score, a.score);
				return c != 0 ? c : Float.compare(a.ly, b.ly);
			}
		});
		StringBuilder approachLine = null;
		for (Prong p : prongs) {
			if (!p.approach) continue;
			if (approachLine == null) approachLine = new StringBuilder();
			else approachLine.append(", ");
			approachLine.append(p.target.getName()).append(" (").append((int) p.ly).append(" ly, ").append((int) p.fp).append(" FP)");
		}
		if (approachLine != null) {
			ThreatIncConfig.log("Offensive: approaches first - " + approaches.size() + " forward base system(s) within " + (int) approachLY
					+ " ly priced ahead of the campaign: " + approachLine);
		}

		// the cheapest bill among the priced prongs the fuel in stock could send AND the supplies away could keep
		// (the test the campaign puts to its first prong, below): what the chest must cover to read full
		// (ThreatStance.evaluate) - a prong the fuel cannot sail is out on the fuel, not on the fund (ck4: the
		// fund read full at 8,700 against a 7,968 FP prong with the fuel at 0, the plants not yet built), and one
		// the supplies away cannot keep is out on the supplies (hw151c, 2026-10-11: the fund read full at 89-137k FP
		// for 1,200 days while every prong was "out on the supplies away" - 39 passes paid nothing - so the chest fed
		// the fleets before expansion and gated every founding on a supplies surplus a stock of 0-16k never had;
		// a fund that fields nothing is poor, not full - the user's rule after hw70). And worth fielding: a prong
		// under a month's saving is not what the fund saves for (hw152c, 2026-10-11: prongs of 15 and 31 FP read a
		// 90k fund full twice and re-gated the foundings for the month)
		float cheapest = 0f, shortCost = 0f, shortStock = 0f;
		for (Prong p : prongs) {
			if (p.cost <= 0f || p.cost < perMonth || p.fuel > fuelStock) continue;
			float need = p.supplies();
			float flowPays = suppliesFlow * Math.max(1f, p.days) / 30f;
			if (need > 0f && need > suppliesStock + flowPays) {
				// out on the supplies alone: the stock the cheapest such lacks is what the navy leaves (K2, tripShort)
				if (shortCost <= 0f || p.cost < shortCost) {
					shortCost = p.cost;
					shortStock = Math.max(0f, need - Math.max(0f, flowPays));
				}
				continue;
			}
			if (cheapest <= 0f || p.cost < cheapest) cheapest = p.cost;
		}
		setCheapestProngCost(cheapest);
		setTripShort(cheapest > 0f ? 0f : shortStock);
		float supplies = 0f, suppliesShort = 0f;
		Prong firstOut = null;
		String firstWhy = null;
		List<Prong> campaign = new ArrayList<Prong>();
		float cost = 0f, fuel = 0f, away = 0f, longest = 0f, spare = 0f;
		// the spare goes to the best prongs first: each is re-priced on what the ones before it left
		Spares shared = new Spares(im);
		for (Prong p : prongs) {
			if (!price(im, p, memo, atFaction.get(p.target.getFactionId()), shared)) continue;
			if (cost + p.cost > budget || fuel + p.fuel > fuelBudget) {
				if (firstOut == null) {
					firstOut = p;
					firstWhy = cost + p.cost > budget ? "the fund: " + (int) p.cost + " FP of " + (int) budget + " by the deadline"
							: "the fuel: " + (int) p.fuel + " of " + (int) fuelBudget;
				}
				continue;
			}
			float need = p.supplies();
			float keeps = suppliesStock + suppliesFlow * Math.max(1f, Math.max(longest, p.days)) / 30f;
			// a prong burning nothing new (spare swarms, their home charge moving with them) is kept whatever
			// the flow, as canSustain keeps it (hw54b: 36k FP in the fund, 7.6k of spare swarms, the spare
			// -2.7k a month - "nothing the fund pays by the deadline" for 1,850 days)
			if (need > 0f && supplies + need > keeps) {
				// the first prong the supplies leave out is the planner's to answer (one a pass)
				if (suppliesShort <= 0f) suppliesShort = supplies + need - keeps;
				if (firstOut == null) {
					firstOut = p;
					firstWhy = "the supplies away: " + (int) need + " for " + (int) p.awayFP() + " FP over " + (int) p.days
							+ " days, " + (int) keeps + " kept (" + (int) suppliesStock + " free, " + (int) suppliesFlow + "/mo spare)";
				}
				continue;
			}
			campaign.add(p);
			shared.take(p);
			cost += p.cost;
			fuel += p.fuel;
			supplies += need;
			away += p.awayFP();
			longest = Math.max(longest, p.days);
		}
		// fewer prongs at a faction than were priced: each meets a bigger share of its navy - re-price
		// the set, and drop from its tail while the means no longer pay it
		while (!campaign.isEmpty()) {
			// the counts of the set as it stands now: a prong dropped from the tail leaves the rest a bigger share
			Map<String, Integer> inCampaign = new HashMap<String, Integer>();
			for (Prong p : campaign) {
				Integer n = inCampaign.get(p.target.getFactionId());
				inCampaign.put(p.target.getFactionId(), n == null ? 1 : n + 1);
			}
			// the spare is shared out in the order the prongs will sail, the farthest first: each muster takes
			// the first fleets of a system's walk on its day (hw48: shared in rank order, a held prong met a bigger
			// fleet on its day than it was priced for, and its set-aside fuel did not pay the passage)
			List<Prong> bySail = new ArrayList<Prong>(campaign);
			java.util.Collections.sort(bySail, new java.util.Comparator<Prong>() {
				public int compare(Prong a, Prong b) {
					return Float.compare(b.ly, a.ly);
				}
			});
			shared = new Spares(im);
			Prong unpriced = null;
			for (Prong p : bySail) {
				if (!price(im, p, memo, inCampaign.get(p.target.getFactionId()), shared)) {
					unpriced = p;
					break;
				}
				shared.take(p);
			}
			if (unpriced != null) {
				campaign.remove(unpriced);
				continue;
			}
			cost = 0f;
			fuel = 0f;
			away = 0f;
			longest = 0f;
			supplies = 0f;
			spare = 0f;
			for (Prong p : campaign) {
				cost += p.cost;
				fuel += p.fuel;
				away += p.awayFP();
				longest = Math.max(longest, p.days);
				supplies += p.supplies();
				spare += p.plan != null ? p.plan.spareFP : 0f;
			}
			if (cost <= budget && fuel <= fuelBudget
					&& (supplies <= 0f || supplies <= suppliesStock + suppliesFlow * Math.max(1f, longest) / 30f)) break;
			// a prong no budget pays on its own goes first, the least valuable of those (hw58c: a 19k FP defence
			// prong beyond the fuel budget at the head of the set had the tail dropped one by one until nothing
			// was left - "nothing the fund pays" for months with 44-47k FP in the fund); else the tail
			int drop = campaign.size() - 1;
			for (int i = campaign.size() - 1; i >= 0; i--) {
				Prong p = campaign.get(i);
				if (p.cost > budget || p.fuel > fuelBudget) {
					drop = i;
					break;
				}
			}
			campaign.remove(drop);
		}
		// A RICH SWARM SENDS MORE (the user, 2026-12-15: "it actually made me wonder if the threat are going easy on everyone"):
		// a strike is sized to the defence it expects, never to what the fund holds - a fund of 1.4M FP sent the strikes a
		// poor one does. While the fund holds more than offensiveRichMonths of its income, the campaign's strikes are scaled
		// up together, to offensiveRichMaxScale at most, until the campaign spends the fund above that reserve - tried from
		// the largest down, and only a size the fuel in stock and the supplies away pay today, so it never adds a wait.
		// Never while losing holds the navy. The expected defence stays what was seen (responseRatio learns from it).
		float richReserve = Math.max(0f, ThreatIncConfig.offensiveRichMonths()) * Math.max(0f, perMonth);
		float richMax = ThreatIncConfig.offensiveRichMaxScale();
		if (!campaign.isEmpty() && richReserve > 0f && richMax > 1f && !holding && cost > 0f && fund - richReserve > cost * 1.05f) {
			float spend = fund - richReserve;
			float was = cost, wasFP = 0f, nowFP = 0f;
			for (Prong p : campaign) wasFP += p.fp;
			float[] best = null;
			float took = 1f;
			for (float s = Math.min(richMax, spend / cost); s > 1.05f; s *= 0.85f) {
				float[] sums = reprice(im, campaign, memo, s);
				if (sums == null || sums[0] > spend || sums[1] > Math.max(fuelStock, fuel)) continue;
				if (sums[4] > Math.max(supplies, suppliesStock + suppliesFlow * Math.max(1f, sums[3]) / 30f)) continue;
				if (sums[2] > Math.max(away, ThreatReach.sustainableFP(sums[3]))) continue;
				best = sums;
				took = s;
				break;
			}
			if (best == null) best = reprice(im, campaign, memo, 1f);
			if (best != null) {
				cost = best[0];
				fuel = best[1];
				away = best[2];
				longest = best[3];
				supplies = best[4];
				spare = best[5];
			}
			for (Prong p : campaign) nowFP += p.fp;
			noteQuiet("offensiverich", "Offensive: the fund is rich - " + (int) fund + " FP against a reserve of " + (int) richReserve
					+ " (" + ThreatIncConfig.offensiveRichMonths() + " months of +" + (int) perMonth + "/mo): " + campaign.size()
					+ " prong(s) sized x" + String.format("%.2f", took) + ", " + (int) wasFP + " -> " + (int) nowFP + " FP, "
					+ (int) was + " -> " + (int) cost + " from the fund" + (took <= 1f ? " (no larger size is paid by the fuel and the supplies away today)" : ""));
		}
		if (suppliesShort > 0f) ThreatFuel.noteDemand(com.fs.starfarer.api.impl.campaign.ids.Commodities.SUPPLIES, suppliesShort);
		String where = (losing ? "losing " + ThreatStance.losingSummary() + (nearLY > 0f ? ", within " + (int) nearLY + " ly"
				: ", all known") + ", horizon " + (int) horizon + " mo" : "all known") + (focus != null ? ", focus " + focus : "");
		if (campaign.isEmpty()) {
			// what kept the best prong out, so a hoard reads as what it is (hw61a: "nothing the fund pays" nine
			// months running with 114-118k FP in the fund - the supplies away kept every prong at the focus out)
			noteQuiet("offensive", "Offensive: nothing the means pay by the deadline - " + prongs.size()
					+ " target(s) " + where + ", fund " + (int) fund + " FP (+" + (int) perMonth + "/mo), "
					+ (int) monthsLeft + " month(s) left" + (firstOut != null ? "; the best prong, "
					+ firstOut.target.getName() + " (" + (int) firstOut.fp + " FP), is out on " + firstWhy : ""));
			if (day >= deadline) setStartDay(day);
			clearSaving();
			return;
		}
		boolean sustained = away <= ThreatReach.sustainableFP(longest);
		if ((fund < cost || fuelStock < fuel || !sustained) && day < deadline) {
			// the supplies it waits on are demand on the stock too
			if (!sustained && supplies > suppliesStock) ThreatFuel.noteDemand(com.fs.starfarer.api.impl.campaign.ids.Commodities.SUPPLIES, supplies - suppliesStock);
			// the fuel it waits on is demand on the stock: the planner builds the plants (ThreatFuel.heldShort)
			if (fuelStock < fuel && ThreatIncConfig.strikeWaitBooksFuel()) ThreatFuel.heldShort("the offensive", fuel);
			setSaving(campaign);
			Global.getSector().getPersistentData().put(KEY_SAVING_FUEL, fuel);
			note("Offensive: saving for " + campaign.size() + " of " + prongs.size() + " target(s) " + where
					+ ", " + (int) cost + " FP from the fund with " + (int) spare + " FP of spare swarms, " + (int) fuel + " fuel and " + (int) supplies + " supplies (" + (!sustained ? "not yet kept, " : "") + (int) suppliesStock + " free, +" + (int) suppliesFlow + "/mo spare); fund " + (int) fund + " FP (+" + (int) perMonth
					+ "/mo), fuel " + (int) fuelStock + " (+" + (int) ThreatFuel.perMonth() + "/mo), launch in "
					+ (int) Math.ceil(Math.max(Math.max(0f, cost - fund) / Math.max(1f, perMonth),
							Math.max(0f, fuel - fuelStock) / Math.max(1f, ThreatFuel.perMonth())))
					+ " month(s), deadline in " + (int) monthsLeft + "; first " + names(campaign, 4));
			return;
		}

		// launch: every prong of the campaign the fund pays, the most valuable first - the farthest
		// sails today and the rest wait so all arrive together (the user, 2026-10-07): a prong's
		// bill leaves the fund now and comes back the day it sails (poll)
		float arriveIn = 0f;
		for (Prong p : campaign) arriveIn = Math.max(arriveIn, arrival(p.ly));
		// in sail order, the farthest first - the order the spare was shared in (each launch musters the head of a walk)
		List<Prong> bySail = new ArrayList<Prong>(campaign);
		java.util.Collections.sort(bySail, new java.util.Comparator<Prong>() {
			public int compare(Prong a, Prong b) {
				return Float.compare(b.ly, a.ly);
			}
		});
		List<Prong> go = new ArrayList<Prong>();
		float fundLeft = ThreatColonyManager.strikeFund() + ThreatBudding.strikeBound(), fuelLeft = ThreatFuel.stock();
		for (Prong p : bySail) {
			if (p.cost > fundLeft + 0.5f || p.fuel > fuelLeft + 0.5f) continue;
			if (IncursionManager.isActiveStrikeTarget(p.target)) continue;
			fundLeft -= p.cost;
			fuelLeft -= p.fuel;
			go.add(p);
		}
		int sent = 0, held = 0;
		float sentFP = 0f, sentSpare = 0f;
		StringBuilder at = new StringBuilder();
		try {
			// the held prongs first: their bills, fuel and garrison swarms set aside until their day (earmarked);
			// then each prong that sails now, with the spare the others leave it
			PENDING.clear();
			heldBefore = schedule().size();
			for (Prong p : go) {
				if (arriveIn - arrival(p.ly) < 1f) addEarmark(PENDING, p.plan, 1);
			}
			for (int round = 0; round < 2; round++) {
				for (Prong p : go) {
					float wait = arriveIn - arrival(p.ly);
					if ((wait >= 1f) != (round == 0)) continue;
					if (wait >= 1f) {
						// its bill, its passage fuel and its trip's supplies are set aside until its day (neither spent
						// nor demanded yet; hw51: held only as a flow, the supplies were drawn from the stock by the
						// sends and the first prong in the days before, and 8 of 9 held prongs were refused)
						float burnMonth = ThreatReach.suppliesPerMonth(p.awayFP());
						float trip = Math.max(0f, burnMonth * Math.max(1f, p.days) / 30f);
						ThreatColonyManager.addStrikeFund(-p.cost);
						ThreatFuel.setStock(com.fs.starfarer.api.impl.campaign.ids.Commodities.FUEL, ThreatFuel.stock() - p.fuel);
						ThreatFuel.setStock(com.fs.starfarer.api.impl.campaign.ids.Commodities.SUPPLIES,
								ThreatFuel.stock(com.fs.starfarer.api.impl.campaign.ids.Commodities.SUPPLIES) - trip);
						schedule().add(p.target.getId() + "|" + p.staging.getId() + "|" + p.source.getId() + "|"
								+ (day + wait) + "|" + p.cost + "|" + p.fuel + "|" + p.expected + "|" + earmark(p.plan) + "|"
								+ burnMonth + "|" + trip + "|" + p.fp);
						held++;
					} else {
						addEarmark(PENDING, p.plan, -1);
						// the campaign's supplies gate (above) stands for its prongs' own: launchStrike's per-fleet
						// canSustain is skipped and the plan capped at the size priced, as for a held prong (poll)
						ThreatReach.setPrepaid(p.supplies());
						IncursionManager.setPricedFP(p.fp);
						boolean sailed;
						try {
							sailed = im.launchStrike(p.staging, p.source, p.target, p.expected) != null;
						} finally {
							ThreatReach.clearPrepaid();
							IncursionManager.setPricedFP(Float.MAX_VALUE);
						}
						if (!sailed) continue;
						if (!ThreatIncConfig.hiveFogOfWar()) ThreatIncData.markDiscovered(p.source.getId());
						sent++;
					}
					sentFP += p.fp;
					sentSpare += p.plan != null ? p.plan.spareFP : 0f;
					if (at.length() > 0) at.append(", ");
					at.append(p.target.getName()).append(" (").append(p.target.getFactionId()).append(", ").append((int) p.ly)
							.append(" ly, ").append((int) p.fp).append(" FP, ").append((int) p.cost).append(" from the fund, for ")
							.append((int) p.expected).append(" expected").append(wait >= 1f ? ", in " + (int) wait + " d" : "")
							.append(")");
				}
			}
		} finally {
			PENDING.clear();
			heldBefore = -1;
		}
		if (sent + held == 0) {
			// nothing sailed (each prong's own launch says why): the campaign stands, saved for, until its deadline;
			// its bills are budding at the stagings (launchStrike's orderStrike), so the shift keeps filling them
			if (day >= deadline) setStartDay(day);
			setSaving(campaign);
			note("Offensive: none of " + campaign.size() + " planned prong(s) could sail today (" + where
					+ "); fund " + (int) ThreatColonyManager.strikeFund() + " FP, " + (int) ThreatBudding.strikeBound()
					+ " budded toward the strikes; first " + names(campaign, 4));
			return;
		}
		setStartDay(day);
		clearSaving();
		note("Offensive launched: " + sent + " strike(s) now and " + held + " to follow, of " + campaign.size()
				+ " planned, " + (int) sentFP + " FP (" + (int) sentSpare + " of spare swarms), arriving together in ~"
				+ (int) arriveIn + " days (" + where
				+ (day >= deadline && fund < cost ? ", at the deadline" : "") + "); fund left "
				+ (int) ThreatColonyManager.strikeFund() + " FP; at " + at);
	}

	/**
	 * Prices the prong for the answer it expects: the day's defence seen there, plus the faction's
	 * navy seen elsewhere (ThreatSwarmIntel.knownNavyFP) shared among the nAtFaction prongs at that
	 * faction, times what the faction's worlds have met earlier strikes with over what they were
	 * sized for (responseRatio, learned both ways since hw60) - never under the defence seen on the day;
	 * stagedPlan against an unlimited bank and the spare the pass leaves it (Spares). False when nothing pays it.
	 */
	protected static boolean price(IncursionManager im, Prong p, Map<String, float[]> memo, Integer nAtFaction, Spares spares) {
		String f = p.target.getFactionId();
		int n = nAtFaction != null ? Math.max(1, nAtFaction) : 1;
		float navy = ThreatSwarmIntel.knownNavyFP(f, p.target.getStarSystem().getId());
		p.expected = Math.max(p.def, (p.def + navy / n) * ThreatSwarmIntel.responseRatio(f));
		IncursionManager.StagedPlan plan;
		IncursionManager.setNeedMult(richMult);
		try {
			plan = im.stagedPlan(p.staging, p.source, p.target, memo, null, spares.left(p.source),
					Float.MAX_VALUE, p.expected);
		} finally {
			IncursionManager.setNeedMult(1f);
		}
		// a prong of spare swarms alone can cost the fund nothing
		if (plan == null || plan.fp <= 0f) return false;
		p.plan = plan;
		p.cost = plan.bankFP;
		p.fp = plan.fp;
		p.fuel = ThreatFuel.passage(plan.fp, p.ly, true);
		p.days = ThreatReach.strikeDays(p.ly);
		return true;
	}

	/** The rich swarm's multiplier on its strikes' size while a campaign is re-priced ({@link #reprice}); 1 outside. */
	protected static float richMult = 1f;
	/**
	 * Re-prices the campaign's prongs at mult x the size their expected defence asks, the spare shared in sail order as
	 * the pass shares it. {cost, fuel, away, longest, supplies, spare}, or null when a prong cannot be priced at it. The
	 * prongs keep the last pricing made.
	 */
	protected static float[] reprice(IncursionManager im, List<Prong> campaign, Map<String, float[]> memo, float mult) {
		Map<String, Integer> inCampaign = new HashMap<String, Integer>();
		for (Prong p : campaign) {
			Integer n = inCampaign.get(p.target.getFactionId());
			inCampaign.put(p.target.getFactionId(), n == null ? 1 : n + 1);
		}
		List<Prong> bySail = new ArrayList<Prong>(campaign);
		java.util.Collections.sort(bySail, new java.util.Comparator<Prong>() {
			public int compare(Prong a, Prong b) {
				return Float.compare(b.ly, a.ly);
			}
		});
		Spares shared = new Spares(im);
		richMult = Math.max(1f, mult);
		try {
			for (Prong p : bySail) {
				if (!price(im, p, memo, inCampaign.get(p.target.getFactionId()), shared)) return null;
				shared.take(p);
			}
		} finally {
			richMult = 1f;
		}
		float[] sums = new float[6];
		for (Prong p : campaign) {
			sums[0] += p.cost;
			sums[1] += p.fuel;
			sums[2] += p.awayFP();
			sums[3] = Math.max(sums[3], p.days);
			sums[4] += p.supplies();
			sums[5] += p.plan != null ? p.plan.spareFP : 0f;
		}
		return sums;
	}
	/** What the prong is worth to the campaign: strikeValue x the stance's weight; losing, a spoiling blow x (1 + 9p). */
	protected static float value(Prong p, boolean losing, float pressure, float margin) {
		float value = IncursionManager.strikeValue(p.target) * ThreatStance.strikeTargetMult(p.target, p.source, 1f / margin);
		// losing: the spoiling blow - a base staging against a hive, a forward base
		if (losing && spoiler(p)) value *= 1f + 9f * pressure;
		return value;
	}

	/** A forward base, or a base staging against a hive: the blow that spoils an attack. */
	protected static boolean spoiler(Prong p) {
		return ThreatFrontlines.isOutpost(p.target) || ThreatStance.stagingAgainstHive(p.target);
	}

	/**
	 * The prong's price: the strike's fleet points, from the spare or the fund, and the supplies the
	 * trip burns beyond the spare's home charge, in fleet points (the swarm's bottleneck).
	 */
	protected static float price(Prong p) {
		return p.fp + p.supplies() / Math.max(0.01f, ThreatReach.suppliesPerFP());
	}

	// ------------------------------------------------------------------
	// DEFEAT IN DETAIL - the faction the campaigns mass on (the user, 2026-10-07)
	// ------------------------------------------------------------------

	protected static final String KEY_FOCUS = "threatinc_offensiveFocus";

	/** The faction the campaigns mass on (offensiveFocus), or null for none yet. */
	public static String focus() {
		if (Global.getSector() == null) return null;
		Object v = Global.getSector().getPersistentData().get(KEY_FOCUS);
		return v instanceof String ? (String) v : null;
	}

	/**
	 * The faction this pass's campaign masses on: the one it has, while its worlds still answer
	 * (ThreatSwarmIntel.answerShare at least offensiveBrokenAnswer) and something known of it is
	 * left to strike; else the faction the means cover most completely with the most value - each
	 * faction's prongs priced at its own count (one navy shared among all of them, the multi-prong's
	 * payoff), taken best score first while the budget and the fuel pay, scored covered value x the
	 * share of its value covered. Null when nothing pays a prong anywhere. Logged on a change.
	 */
	protected static String chooseFocus(IncursionManager im, Collection<Prong> all, Map<String, float[]> memo, float budget,
			float fuelBudget, float suppliesStock, float suppliesFlow, float margin, boolean losing, float pressure) {
		Map<String, List<Prong>> byFaction = new HashMap<String, List<Prong>>();
		for (Prong p : all) {
			List<Prong> list = byFaction.get(p.target.getFactionId());
			if (list == null) byFaction.put(p.target.getFactionId(), list = new ArrayList<Prong>());
			list.add(p);
		}
		String had = focus(), why = null;
		if (had != null) {
			List<Prong> at = byFaction.get(had);
			float answer = ThreatSwarmIntel.answerShare(had);
			if (at == null || at.isEmpty()) why = "nothing known of it left to strike";
			else if (answer < ThreatIncConfig.offensiveBrokenAnswer()) why = "broken - its worlds answered the last strikes with "
					+ String.format("%.2f", answer) + "x what they were sized for";
		}
		String best = null;
		float bestScore = -1f, bestCovered = 0f, bestTotal = 0f, hadCovered = 0f;
		int bestN = 0, bestOf = 0;
		for (Map.Entry<String, List<Prong>> e : byFaction.entrySet()) {
			List<Prong> list = e.getValue();
			Spares spares = new Spares(im);
			List<Prong> scored = new ArrayList<Prong>();
			for (Prong p : list) {
				if (!price(im, p, memo, list.size(), spares)) continue;
				p.score = value(p, losing, pressure, margin) / Math.max(1f, price(p));
				scored.add(p);
			}
			if (scored.isEmpty()) continue;
			java.util.Collections.sort(scored, new java.util.Comparator<Prong>() {
				public int compare(Prong a, Prong b) {
					return Float.compare(b.score, a.score);
				}
			});
			// the means are the fund, the fuel AND the supplies away, as the campaign loop (pass) gates them:
			// on fund and fuel alone the focus held hegemony for nine months of "nothing the fund pays" with
			// 114-118k FP in the fund (hw61a) - every prong at it too big to feed, none at anyone else allowed
			float total = 0f, covered = 0f, cost = 0f, fuel = 0f, supplies = 0f, longest = 0f;
			int n = 0;
			for (Prong p : scored) {
				float v = value(p, losing, pressure, margin);
				total += v;
				if (cost + p.cost > budget || fuel + p.fuel > fuelBudget) continue;
				float need = p.supplies();
				float keeps = suppliesStock + suppliesFlow * Math.max(1f, Math.max(longest, p.days)) / 30f;
				if (need > 0f && supplies + need > keeps) continue;
				cost += p.cost;
				fuel += p.fuel;
				supplies += need;
				longest = Math.max(longest, p.days);
				covered += v;
				n++;
			}
			if (e.getKey().equals(had)) hadCovered = covered;
			if (covered <= 0f || total <= 0f) continue;
			float score = covered * (covered / total);
			if (score > bestScore) {
				bestScore = score;
				best = e.getKey();
				bestCovered = covered;
				bestTotal = total;
				bestN = n;
				bestOf = scored.size();
			}
		}
		// the focus is kept while it is not broken, something of it is left and the means still pay a prong there
		if (had != null && why == null) {
			if (hadCovered > 0f) return had;
			why = "nothing of it the means pay now";
		}
		if (best == null) {
			if (had != null) {
				Global.getSector().getPersistentData().remove(KEY_FOCUS);
				ThreatIncConfig.log("Offensive: focus off " + had + " (" + why + "); nothing the means pay anywhere");
			}
			return null;
		}
		if (!best.equals(had)) {
			Global.getSector().getPersistentData().put(KEY_FOCUS, best);
			ThreatIncConfig.log("Offensive: focus on " + best + " - the means cover " + bestN + " of " + bestOf
					+ " known system(s) (value " + (int) bestCovered + " of " + (int) bestTotal + ")"
					+ (had != null ? "; " + had + " " + why : ""));
		}
		return best;
	}

	// ------------------------------------------------------------------
	// the garrison swarms a prong will take, set aside until it sails
	// ------------------------------------------------------------------

	/** During a launch: the garrison fleets the prongs yet to sail today were given (hive system id -> fleets). */
	protected static final Map<String, Integer> PENDING = new HashMap<String, Integer>();

	/** During a launch: the schedule's entries from before it (heldSuppliesPerMonth); -1 otherwise. */
	protected static int heldBefore = -1;

	/**
	 * Supplies a month the held prongs will burn once they sail (the schedule's 9th field) - for the
	 * Reach log. Their trips' supplies are not a flow held back from ThreatReach.spare (hw49-51) but
	 * stock taken out at launch and put back on the day (the 10th field, heldSupplies), as their fuel
	 * is: a flow hold let every other trip draw the same stock (canSustain), and in hw51 the sends and
	 * the first prong had spent it by the held prongs' days. During a launch only the prongs held
	 * before it count.
	 */
	public static float heldSuppliesPerMonth() {
		return heldField(8);
	}

	/** Supplies the held prongs' trips hold out of the stock until their days (the schedule's 10th field). */
	public static float heldSupplies() {
		return heldField(9);
	}

	protected static float heldField(int index) {
		if (Global.getSector() == null) return 0f;
		List<String> list = schedule();
		int n = heldBefore >= 0 ? Math.min(heldBefore, list.size()) : list.size();
		float sum = 0f;
		for (int i = 0; i < n; i++) {
			String[] f = list.get(i).split("\\|");
			if (f.length <= index) continue;
			try {
				sum += Float.parseFloat(f[index]);
			} catch (NumberFormatException x) {
				// a malformed entry reserves nothing
			}
		}
		return sum;
	}

	/** "systemId:fleets;..." - the garrison fleets the plan takes from each hive system. */
	protected static String earmark(IncursionManager.StagedPlan plan) {
		StringBuilder sb = new StringBuilder();
		if (plan == null) return "";
		for (int i = 0; i < plan.from.size(); i++) {
			if (plan.from.get(i).getStarSystem() == null || plan.counts.get(i) <= 0) continue;
			if (sb.length() > 0) sb.append(';');
			sb.append(plan.from.get(i).getStarSystem().getId()).append(':').append(plan.counts.get(i));
		}
		return sb.toString();
	}

	/** A schedule entry's earmark field ("systemId:fleets;...") as a hive system id -> fleets map. */
	public static Map<String, Integer> earmarkMap(String field) {
		Map<String, Integer> out = new HashMap<String, Integer>();
		if (field == null || field.isEmpty()) return out;
		for (String part : field.split(";")) {
			int c = part.lastIndexOf(':');
			if (c <= 0) continue;
			try {
				int n = Integer.parseInt(part.substring(c + 1));
				if (n > 0) out.put(part.substring(0, c), n);
			} catch (NumberFormatException x) {
				// a malformed earmark sets nothing aside
			}
		}
		return out;
	}

	/** Adds (sign 1) or takes back (-1) the plan's garrison fleets in a hive system id -> fleets map. */
	protected static void addEarmark(Map<String, Integer> to, IncursionManager.StagedPlan plan, int sign) {
		if (plan == null) return;
		for (int i = 0; i < plan.from.size(); i++) {
			if (plan.from.get(i).getStarSystem() == null) continue;
			String id = plan.from.get(i).getStarSystem().getId();
			Integer had = to.get(id);
			int n = (had != null ? had : 0) + sign * plan.counts.get(i);
			if (n > 0) to.put(id, n);
			else to.remove(id);
		}
	}

	/**
	 * Garrison fleets of a hive system's spare that the held prongs will take on their day (and,
	 * during a launch, the prongs yet to sail): no other strike musters them meanwhile
	 * (IncursionManager.stagedSpares). A held prong re-plans on its day with what is there.
	 */
	public static int earmarked(String systemId) {
		if (systemId == null) return 0;
		Integer pending = PENDING.get(systemId);
		int n = pending != null ? pending : 0;
		for (String e : schedule()) {
			String[] f = e.split("\\|");
			if (f.length < 8 || f[7].isEmpty()) continue;
			for (String part : f[7].split(";")) {
				int c = part.lastIndexOf(':');
				if (c <= 0 || !systemId.equals(part.substring(0, c))) continue;
				try {
					n += Integer.parseInt(part.substring(c + 1));
				} catch (NumberFormatException x) {
					// a malformed earmark sets nothing aside
				}
			}
		}
		return n;
	}

	/** Days from launch to the target: the muster and the crossing at the board's estimated speed. */
	protected static float arrival(float ly) {
		return ThreatReach.STRIKE_PREP_DAYS + ThreatReach.days(ly);
	}

	// ------------------------------------------------------------------
	// the prongs held back to arrive with the farthest
	// ------------------------------------------------------------------

	// ------------------------------------------------------------------
	// the last pass's verdict, for the debug board (ThreatDebugBoard)
	// ------------------------------------------------------------------

	protected static final String KEY_LAST_PASS = "threatinc_offensiveLastPass";

	/** Logs the pass's verdict and keeps it ("day|text") for the debug board. */
	protected static void note(String text) {
		ThreatIncConfig.log(text);
		Global.getSector().getPersistentData().put(KEY_LAST_PASS, (int) ThreatPosture.today() + "|" + text);
	}

	/** As note, through logQuiet (one line a key until it changes). */
	protected static void noteQuiet(String key, String text) {
		ThreatIncConfig.logQuiet(key, text);
		Global.getSector().getPersistentData().put(KEY_LAST_PASS, (int) ThreatPosture.today() + "|" + text);
	}

	/** The last pass's verdict as {day, text}, or null before any. */
	public static String[] lastPassNote() {
		Object v = Global.getSector().getPersistentData().get(KEY_LAST_PASS);
		if (!(v instanceof String)) return null;
		String s = (String) v;
		int bar = s.indexOf('|');
		return bar > 0 ? new String[] { s.substring(0, bar), s.substring(bar + 1) } : new String[] { "?", s };
	}

	// ------------------------------------------------------------------
	// what the campaign is saving for - the shift stages the front ahead of it (ThreatBudding.shift)
	// ------------------------------------------------------------------

	protected static final String KEY_SAVING = "threatinc_offensiveSaving";

	/** Records the campaign's stagings and their bills ("stagingId|costFP", one a staging) while it is saved for or budding. */
	protected static void setSaving(List<Prong> campaign) {
		Global.getSector().getPersistentData().remove(KEY_SAVING_FUEL);
		Map<String, Float> bills = new HashMap<String, Float>();
		for (Prong p : campaign) {
			if (p.staging == null) continue;
			Float had = bills.get(p.staging.getId());
			bills.put(p.staging.getId(), (had != null ? had : 0f) + p.cost);
		}
		List<String> list = new ArrayList<String>();
		for (Map.Entry<String, Float> e : bills.entrySet()) list.add(e.getKey() + "|" + e.getValue());
		Global.getSector().getPersistentData().put(KEY_SAVING, list);
	}

	protected static void clearSaving() {
		Global.getSector().getPersistentData().remove(KEY_SAVING);
		Global.getSector().getPersistentData().remove(KEY_SAVING_FUEL);
	}

	protected static final String KEY_SAVING_FUEL = "threatinc_offensiveSavingFuel";

	/** Fuel the campaign being saved for needs for its trips; 0 with none saved for. A front haul leaves it in the stock (ThreatBudding.shift). */
	public static float savingFuel() {
		Object v = Global.getSector().getPersistentData().get(KEY_SAVING_FUEL);
		return v instanceof Float ? (Float) v : 0f;
	}

	/** The staging colony's market id -> fleet points of the campaign's bill it stages, while the offensive saves for one; empty else. */
	@SuppressWarnings("unchecked")
	public static Map<String, Float> savingStagings() {
		Map<String, Float> out = new HashMap<String, Float>();
		Object v = Global.getSector().getPersistentData().get(KEY_SAVING);
		if (!(v instanceof List)) return out;
		for (String e : (List<String>) v) {
			int bar = e.indexOf('|');
			if (bar <= 0) continue;
			try {
				out.put(e.substring(0, bar), Float.parseFloat(e.substring(bar + 1)));
			} catch (NumberFormatException ignored) {
			}
		}
		return out;
	}

	// ------------------------------------------------------------------
	// the prongs held back to arrive with the farthest
	// ------------------------------------------------------------------

	protected static final String KEY_SCHEDULE = "threatinc_offensiveSchedule";

	/** "targetId|stagingId|sourceSystemId|launchDay|cost|fuel|expected|earmark|suppliesPerMonth|tripSupplies|pricedFP" per prong waiting its day (earmark: earmarked; supplies: heldSuppliesPerMonth, heldSupplies; pricedFP: IncursionManager.pricedFP on its day); a prong held for its staging (poll) adds "|heldSinceDay|fundEscrow". */
	@SuppressWarnings("unchecked")
	protected static List<String> schedule() {
		Object v = Global.getSector().getPersistentData().get(KEY_SCHEDULE);
		if (v instanceof List) return (List<String>) v;
		List<String> list = new ArrayList<String>();
		Global.getSector().getPersistentData().put(KEY_SCHEDULE, list);
		return list;
	}

	/** Whether a prong at the world waits its day (no second strike is planned at it). */
	public static boolean scheduled(MarketAPI market) {
		if (market == null) return false;
		for (String e : schedule()) {
			if (e.startsWith(market.getId() + "|")) return true;
		}
		return false;
	}

	/**
	 * DEFENCE FIRST (the user, 2026-10-10, C1, after hw141b): daily, the strike fund pays each hive's share of
	 * the defence's shortfall (ThreatPosture.defenceShortFP: the pressure's need less held, inbound and banked)
	 * into its bank, the most short first, and the forge builds it (maintainGarrisons builds while held is
	 * under want, and want is never under need). The campaign's means go to the hives the humans are over
	 * before any prong - hw140c sent 85k FP of strikes out while 41 sieges took 21 hives. {@code keep} FP of the
	 * fund stay for the campaign (the losing hold, pass: a month's fund).
	 */
	protected static void payDefence(float keep) {
		float fund = ThreatColonyManager.strikeFund() - Math.max(0f, keep);
		if (fund <= 0f) return;
		final Map<String, Float> shortBy = new HashMap<String, Float>();
		List<MarketAPI> hives = new ArrayList<MarketAPI>();
		for (MarketAPI c : ThreatIncData.getAllLiveColonyMarkets()) {
			float s = ThreatPosture.defenceShortFP(c);
			if (s <= 0f) continue;
			shortBy.put(c.getId(), s);
			hives.add(c);
		}
		if (hives.isEmpty()) return;
		java.util.Collections.sort(hives, new java.util.Comparator<MarketAPI>() {
			public int compare(MarketAPI a, MarketAPI b) { return Float.compare(shortBy.get(b.getId()), shortBy.get(a.getId())); }
		});
		for (MarketAPI c : hives) {
			if (fund <= 0f) break;
			float pay = Math.min(fund, shortBy.get(c.getId()));
			if (pay <= 0f || !ThreatColonyManager.spendStrikeFund(c, pay)) continue;
			fund -= pay;
			note("Offensive: the defence first - " + (int) pay + " FP from the fund to " + c.getName()
					+ " (short " + (int) shortBy.get(c.getId()).floatValue() + " of need " + (int) ThreatPosture.needFP(c) + "; "
					+ (int) fund + " FP left in the fund)");
		}
	}

	/**
	 * Daily (IncursionManager.advance): every prong whose day has come sails, its bill back in the fund for launchStrike to draw.
	 * A PRONG WAITS FOR ITS STAGING (the user, 2026-12-14, after 68-86% of every run's prongs were dropped on their day
	 * with the staging still budding - hw343a: 13 sailed, 60 dropped, 331k FP staged of 1,307k wanted): a prong
	 * launchStrike holds to stage (ThreatBudding.orderStrike) goes back on the schedule with its bill, fuel and trip set
	 * aside again, is asked every day - which keeps the order from lapsing - and sails the day its points are staged, for
	 * prongStagingDays at most. One prong a staging colony is asked a day (the order holds one bill). Its fund escrow is
	 * what is not yet staged or inbound, since budding takes the rest out of the spare strata the fund is read from.
	 */
	public static void poll() {
		if (IncursionManager.instance == null) return;
		if (ThreatIncConfig.defenceFirst()) payDefence(0f);
		if (schedule().isEmpty()) return;
		float day = ThreatPosture.today();
		java.util.Set<String> asked = new java.util.HashSet<String>();
		for (String e : new ArrayList<String>(schedule())) {
			String[] f = e.split("\\|");
			if (f.length < 5) {
				schedule().remove(e);
				continue;
			}
			float launchDay, cost, fuel, expected, trip, priced, heldSince, escrow;
			try {
				launchDay = Float.parseFloat(f[3]);
				cost = Float.parseFloat(f[4]);
				fuel = f.length > 5 ? Float.parseFloat(f[5]) : 0f;
				expected = f.length > 6 ? Float.parseFloat(f[6]) : Float.NaN;
				trip = f.length > 9 ? Float.parseFloat(f[9]) : 0f;
				priced = f.length > 10 ? Float.parseFloat(f[10]) : Float.MAX_VALUE;
				// a prong held for its staging: the day it was first held, and what of its bill the fund still holds for it
				heldSince = f.length > 11 ? Float.parseFloat(f[11]) : -1f;
				escrow = f.length > 12 ? Float.parseFloat(f[12]) : cost;
			} catch (NumberFormatException x) {
				schedule().remove(e);
				continue;
			}
			if (day < launchDay) continue;
			// held for its staging already (ThreatPosture.today runs negative, so the day itself cannot say)
			boolean held = f.length > 11;
			// a staging colony already asked today holds another prong's bill: this one waits its turn, untouched
			if (asked.contains(f[1])) continue;
			int slot = schedule().indexOf(e);
			schedule().remove(e);
			// its bill, fuel and trip supplies back for launchStrike to draw (or to stay, the prong off)
			ThreatColonyManager.addStrikeFund(escrow);
			if (fuel > 0f) ThreatFuel.setStock(com.fs.starfarer.api.impl.campaign.ids.Commodities.FUEL, ThreatFuel.stock() + fuel);
			if (trip > 0f) {
				ThreatFuel.setStock(com.fs.starfarer.api.impl.campaign.ids.Commodities.SUPPLIES,
						ThreatFuel.stock(com.fs.starfarer.api.impl.campaign.ids.Commodities.SUPPLIES) + trip);
			}
			MarketAPI target = Global.getSector().getEconomy().getMarket(f[0]);
			MarketAPI staging = Global.getSector().getEconomy().getMarket(f[1]);
			StarSystemAPI source = ThreatScoutRoute.systemById(f[2]);
			String name = target != null ? target.getName() : f[0];
			if (target == null || staging == null || source == null || target.getStarSystem() == null
					|| !IncursionManager.isStrikeableWorld(target) || !ThreatOccupation.worthEating(target) || IncursionManager.isActiveStrikeTarget(target)
					|| !ThreatIncData.colonyMarkets().containsKey(source.getId())) {
				ThreatIncConfig.log("Offensive: the prong at " + name + " is off - target or staging gone; " + (int) cost
						+ " FP back in the fund");
				continue;
			}
			// DEFENCE FIRST (C1): a prong does not sail while any hive is short of what the pressure needs held
			if (ThreatIncConfig.defenceFirst() && ThreatPosture.defenceShortFP() > 0f) {
				ThreatIncConfig.log("Offensive: the prong at " + name + " cannot sail today - the defence first ("
						+ ThreatPosture.defenceShortSummary() + "); " + (int) cost + " FP back in the fund");
				continue;
			}
			// its trip is prepaid and its plan capped at the size priced: the campaign paid for both, so the
			// supplies gate does not run again (hw52: gated whole, each held prong was charged alone the flow
			// the campaign had made negative, 8 of 9 refused; hw53: gated on the burn beyond the prepaid trip,
			// a plan grown past its priced size on bigger first fleets was refused)
			// ...and the fleets it earmarked are its to muster, whatever its systems' reserves read today (hw54c: the
			// systems that gave the earlier prongs their swarms read "regrowing" and offered the third prong none)
			ThreatReach.setPrepaid(trip);
			IncursionManager.setPricedFP(priced);
			IncursionManager.setLaunchingEarmark(earmarkMap(f.length > 7 ? f[7] : ""));
			boolean sailed;
			try {
				sailed = IncursionManager.instance.launchStrike(staging, source, target, expected) != null;
			} finally {
				ThreatReach.clearPrepaid();
				IncursionManager.setPricedFP(Float.MAX_VALUE);
				IncursionManager.setLaunchingEarmark(null);
			}
			if (!sailed) {
				boolean budding = ThreatBudding.hasStrikeOrder(staging);
				float waitDays = ThreatIncConfig.prongStagingDays();
				if (budding && f.length >= 11 && waitDays > 0f && (!held || day - heldSince < waitDays)) {
					// held to stage: back on the schedule, its means set aside again, asked again tomorrow
					asked.add(staging.getId());
					float keep = Math.max(0f, cost - ThreatColonyManager.staged(staging.getId()) - ThreatBudding.strikeInbound(staging));
					ThreatColonyManager.addStrikeFund(-keep);
					if (fuel > 0f) ThreatFuel.setStock(com.fs.starfarer.api.impl.campaign.ids.Commodities.FUEL, Math.max(0f, ThreatFuel.stock() - fuel));
					if (trip > 0f) {
						ThreatFuel.setStock(com.fs.starfarer.api.impl.campaign.ids.Commodities.SUPPLIES,
								ThreatFuel.stock(com.fs.starfarer.api.impl.campaign.ids.Commodities.SUPPLIES) - trip);
					}
					StringBuilder again = new StringBuilder();
					for (int i = 0; i < 11; i++) again.append(i > 0 ? "|" : "").append(f[i]);
					again.append("|").append(held ? heldSince : day).append("|").append(keep);
					// in its old place, so the same prong is the one its staging is asked for tomorrow
					schedule().add(Math.max(0, Math.min(slot, schedule().size())), again.toString());
					if (!held) {
						ThreatIncConfig.log("Offensive: the prong at " + name + " buds at " + staging.getName() + ", "
								+ (int) ThreatColonyManager.staged(staging.getId()) + " of " + (int) ThreatBudding.strikeWant(staging)
								+ " FP staged; it waits for its staging, " + (int) waitDays + " days at most");
					}
					continue;
				}
				// not staging, or its staging never filled: the prong is off
				ThreatIncConfig.log("Offensive: the prong at " + name + (budding
						? " buds at " + staging.getName() + ", " + (int) ThreatColonyManager.staged(staging.getId()) + " of "
								+ (int) ThreatBudding.strikeWant(staging) + " FP staged"
								+ (held ? " after " + (int) (day - heldSince) + " days, and is off; " : "; ")
						: " cannot sail today; ") + (int) cost + " FP back in the fund");
				continue;
			}
			if (!ThreatIncConfig.hiveFogOfWar()) ThreatIncData.markDiscovered(source.getId());
			ThreatIncConfig.log("Offensive: the prong at " + name + (held
					? " sails, its staging full after " + (int) (day - heldSince) + " days" : " sails on its day"));
		}
	}

	/** The hive system nearest the target that can stage a strike, or null. */
	protected static String nearest(MarketAPI target, Map<String, StarSystemAPI> sources) {
		if (target.getStarSystem() == null) return null;
		String best = null;
		float bestLY = Float.MAX_VALUE;
		for (Map.Entry<String, StarSystemAPI> e : sources.entrySet()) {
			float ly = Misc.getDistanceLY(e.getValue().getLocation(), target.getStarSystem().getLocation());
			if (ly < bestLY) {
				bestLY = ly;
				best = e.getKey();
			}
		}
		return best;
	}

	protected static String names(List<Prong> prongs, int max) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < prongs.size() && i < max; i++) {
			if (i > 0) sb.append(", ");
			sb.append(prongs.get(i).target.getName()).append(" ").append((int) prongs.get(i).cost);
		}
		if (prongs.size() > max) sb.append(" +").append(prongs.size() - max);
		return sb.toString();
	}
}
