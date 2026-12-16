package threatinc;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.RepLevel;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.util.Misc;

/**
 * COALITION - factions acting together, on their own initiative
 * (docs/design-theory.md 8.7, docs/player-aid.md section 5).
 *
 * <p>Two things happen on the slow tick. When a mobilised faction launches a
 * siege against a hive system it posts a CALL for coalitionCallDays; every
 * OTHER mobilised faction with a base in reach that has not yet answered
 * rolls coalitionSupportChance and, on success, raises a pooled hunting force
 * against the Defense Swarms over the worlds the siege is fighting
 * (ThreatSoftening.send, its purge's targets) so the siege lands under cover.
 *
 * <p>And allies help each other's colonies. Every mobilised faction looks at
 * every other mobilised faction's colonies with a need the sector would post
 * a request for ({@link ThreatAidRequests}): a strike coming that the
 * defenders are outmatched by, or a commodity the depot is exhausted for or
 * has been short of for missionAidShortageDays. Its willingness is its
 * standing with the needy faction - Cooperative 1.0, Friendly 0.75, Welcoming
 * 0.5, Favourable 0.25, anything less nothing - times allyAidChance per tick
 * per need; its means are what its own bases and donor colonies can spare.
 * Aid is a real guard task force or a real convoy, paid from the helper's
 * reserves, that can be lost on the way. The player never helps here - the
 * player helps by choice, from the war board - but IS a possible recipient:
 * an ally will guard a struck player colony or land a convoy at it.
 */
public class ThreatCoalition {

	public static final String KEY_CALLS = "threatinc_coalitionCalls";

	public static class Call {
		public String systemId;
		public String callerFactionId;
		public long issuedTimestamp;
		public List<String> answered = new ArrayList<String>();

		public float daysLeft() {
			return Math.max(0f, ThreatIncConfig.coalitionCallDays()
					- Global.getSector().getClock().getElapsedDaysSince(issuedTimestamp));
		}
	}

	@SuppressWarnings("unchecked")
	public static List<Call> all() {
		Object val = Global.getSector().getPersistentData().get(KEY_CALLS);
		if (!(val instanceof List)) {
			val = new ArrayList<Call>();
			Global.getSector().getPersistentData().put(KEY_CALLS, val);
		}
		return (List<Call>) val;
	}

	public static Call callFor(String systemId) {
		for (Call c : all()) {
			if (systemId.equals(c.systemId)) return c;
		}
		return null;
	}

	/** A mobilised faction's siege posts (or renews) the call for its target system. */
	public static void post(FactionAPI faction, StarSystemAPI system) {
		if (!ThreatWarState.enabled() || !ThreatIncConfig.coalitionEnabled()) return;
		if (faction == null || system == null || !ThreatWarState.isAtWar(faction)) return;
		Call c = callFor(system.getId());
		if (c == null) {
			c = new Call();
			c.systemId = system.getId();
			all().add(c);
		}
		c.callerFactionId = faction.getId();
		c.issuedTimestamp = Global.getSector().getClock().getTimestamp();
		c.answered.clear();
		c.answered.add(faction.getId());
		ThreatIncConfig.log("Coalition call posted by " + faction.getId() + " for "
				+ system.getName());
	}

	/** Slow tick: allies answer open calls, then help each other's colonies. */
	public static void tick(Random random) {
		answerCalls(random);
		allyAid(random);
	}

	protected static void answerCalls(Random random) {
		if (all().isEmpty()) return;
		for (Call c : new ArrayList<Call>(all())) {
			if (c.daysLeft() <= 0f) {
				all().remove(c);
				continue;
			}
			StarSystemAPI system = ThreatScoutRoute.systemById(c.systemId);
			if (system == null || ThreatIncData.getLiveColonyMarkets(c.systemId).isEmpty()) {
				all().remove(c);
				continue;
			}
			for (String factionId : ThreatWarState.warFactionIds()) {
				if (c.answered.contains(factionId)) continue;
				FactionAPI faction = Global.getSector().getFaction(factionId);
				if (faction == null || faction.isPlayerFaction()) continue; // the player answers by hand
				// no answer to an enemy's call, nor into a system where an enemy's fleets
				// already fight: the Diktat answered Hegemony's Blost call while hostile to
				// it and fought its Support task force instead of the swarms (Run 7)
				if (c.callerFactionId != null && faction.isHostileTo(c.callerFactionId)) continue;
				if (ThreatSoftening.hostileAt(faction, c.systemId)) continue;
				MarketAPI base = ThreatFleetOrders.pickBase(faction, system.getLocation());
				if (base == null) continue;
				if (ThreatIncConfig.softenEnabled() && ThreatSoftening.hunting(factionId, c.systemId)) {
					// its hunting force is already there: that is the answer
					c.answered.add(factionId);
					continue;
				}
				if (random.nextFloat() >= ThreatIncConfig.coalitionSupportChance()) continue;
				// hunts the system's Defense Swarms under cover of the siege
				// (Intercept at the jump-point until 2026-09-24)
				if (ThreatIncConfig.softenEnabled()) {
					// with a pooled hunting force sized to win, not one guard fleet (a lone 100 FP
					// answer met 171 FP swarms, Run 6); a faction that cannot pay for one yet
					// tries again while the call stands
					// over the worlds the caller's siege is fighting (its purge's targets),
					// not the system's strongest garrison: a siege takes a subset since 2026-09-27.
					// From the best paid base free to hunt, as a bounty's hunt (huntBases)
					boolean sent = false;
					for (MarketAPI from : ThreatSoftening.huntBases(faction, system)) {
						if (ThreatSoftening.send(faction, from, system,
								IncursionManager.siegeTargetsOf(c.callerFactionId, c.systemId))) {
							sent = true;
							break;
						}
					}
					if (!sent) continue;
					c.answered.add(factionId);
					ThreatIncConfig.log("Coalition: " + factionId + " answers " + c.callerFactionId
							+ "'s call at " + system.getName() + " with a hunting force");
					continue;
				}
				ThreatFleetOrders.Order o = ThreatFleetOrders.dispatchHunt(faction, system);
				c.answered.add(factionId);
				if (o != null) {
					ThreatIncConfig.log("Coalition: " + factionId + " answers " + c.callerFactionId
							+ "'s call at " + system.getName());
				}
			}
		}
	}

	// ------------------------------------------------------------------
	// allies helping each other (docs/player-aid.md section 5)
	// ------------------------------------------------------------------

	/**
	 * ALLIED STAGING (the user, 2026-10-19: "one chain per hive? theres like 30 hives ... the allied sharing fix
	 * sounds better"): whether this base may stage the guest faction's sieges - a base (IncursionManager.isBase)
	 * of another mobilised NPC faction at Welcoming or better with the guest ({@link #willingness} 0.5) and not
	 * hostile to it. The guest sieges from it as from its own: its stock is the depot's (the host's convoys refill
	 * it), the guest's markets in reach send convoys to it too (ThreatConvoys.guestDonors), the guest's own hull
	 * pool pays. Knob alliedStaging. Never the player's base.
	 */
	public static boolean stagingHost(MarketAPI base, String guestFid) {
		if (!ThreatIncConfig.alliedStaging() || base == null || guestFid == null || base.getFaction() == null) return false;
		FactionAPI host = base.getFaction();
		if (host.isPlayerFaction() || guestFid.equals(host.getId())) return false;
		if (com.fs.starfarer.api.impl.campaign.ids.Factions.THREAT.equals(host.getId())) return false;
		if (!ThreatWarState.isAtWar(host.getId()) || host.isHostileTo(guestFid) || !base.isInEconomy()) return false;
		if (!IncursionManager.isBase(base)) return false;
		return willingness(host, guestFid) >= 0.5f;
	}

	/** How far a faction will go for another, 0..1, by its standing with it. */
	public static float willingness(FactionAPI helper, String needyFactionId) {
		if (helper == null || needyFactionId == null) return 0f;
		RepLevel level = helper.getRelationshipLevel(needyFactionId);
		if (level == null) return 0f;
		if (level.isAtWorst(RepLevel.COOPERATIVE)) return 1f;
		if (level.isAtWorst(RepLevel.FRIENDLY)) return 0.75f;
		if (level.isAtWorst(RepLevel.WELCOMING)) return 0.5f;
		if (level.isAtWorst(RepLevel.FAVORABLE)) return 0.25f;
		return 0f;
	}

	/**
	 * A faction's coalition partners: the other mobilised NPC factions it
	 * would help (willingness above 0) and is not hostile to either way. They
	 * pool their reports of the swarm as they are made (ThreatIntel, user's
	 * answer 2a, 2026-10-01). Empty for the player, who reads the reports of
	 * factions at Cooperative instead.
	 */
	public static List<String> partners(String factionId) {
		List<String> out = new ArrayList<String>();
		if (factionId == null || com.fs.starfarer.api.impl.campaign.ids.Factions.PLAYER.equals(factionId)) return out;
		FactionAPI self = Global.getSector().getFaction(factionId);
		if (self == null) return out;
		for (String other : ThreatWarState.warFactionIds()) {
			if (other.equals(factionId) || com.fs.starfarer.api.impl.campaign.ids.Factions.PLAYER.equals(other)) continue;
			if (ThreatWarState.excluded(other)) continue;
			FactionAPI them = Global.getSector().getFaction(other);
			if (them == null || self.isHostileTo(them) || them.isHostileTo(self)) continue;
			if (willingness(self, other) <= 0f && willingness(them, factionId) <= 0f) continue;
			out.add(other);
		}
		return out;
	}

	/**
	 * The coalition against the Threat a faction belongs to: every other war
	 * faction not hostile to it either way, whatever their standing - the
	 * trade rule (the user, 2026-10-06: any two war factions not hostile trade)
	 * applied to relief. partners() asks for willingness (Favourable or better),
	 * which vanilla's NPC factions rarely are to each other: hw75/hw76's first
	 * run found 0 partners in 154 held joint reliefs.
	 */
	public static List<String> coalition(String factionId) {
		List<String> out = new ArrayList<String>();
		if (factionId == null || com.fs.starfarer.api.impl.campaign.ids.Factions.PLAYER.equals(factionId)) return out;
		FactionAPI self = Global.getSector().getFaction(factionId);
		if (self == null) return out;
		for (String other : ThreatWarState.warFactionIds()) {
			if (other.equals(factionId) || com.fs.starfarer.api.impl.campaign.ids.Factions.PLAYER.equals(other)) continue;
			if (ThreatWarState.excluded(other)) continue;
			FactionAPI them = Global.getSector().getFaction(other);
			if (them == null || self.isHostileTo(them) || them.isHostileTo(self)) continue;
			out.add(other);
		}
		return out;
	}

	/** Whether a guard task force is already bound for or over the colony. */
	protected static boolean guardBoundFor(MarketAPI market) {
		return ThreatFleetOrders.guardBoundFor(market.getId());
	}

	/**
	 * Each mobilised colony with a need, each other mobilised NPC faction: by
	 * willingness and chance, one helper sends a guard or relief; every willing
	 * helper ships what it can spare until each need on the ledger (ThreatNeeds)
	 * is covered. The player's colonies get the fleets, never unasked goods.
	 */
	public static void allyAid(Random random) {
		if (!ThreatWarState.enabled() || !ThreatIncConfig.allyAidEnabled()) return;
		List<String> ids = ThreatWarState.warFactionIds();
		if (ids.size() < 2) return;
		float chance = ThreatIncConfig.allyAidChance();
		for (String needyId : ids) {
			FactionAPI needy = Global.getSector().getFaction(needyId);
			if (needy == null) continue;
			for (MarketAPI market : ThreatReserves.marketsOf(needyId)) {
				if (market.getStarSystem() == null || market.getPrimaryEntity() == null) continue;
				// a strike coming, or a landed Threat army whose relief the owner
				// could not pay for in full (2026-09-27: help used to stop at the landing)
				float owed = ThreatFleetOrders.reliefShort(market);
				boolean fleetsNeeded = (ThreatAidRequests.needsDefence(market) && !guardBoundFor(market)) || owed > 0f;
				List<ThreatNeeds.Need> needs = needy.isPlayerFaction() ? null : ThreatNeeds.of(market);
				// THE PLAYER FIRST (the user, 2026-10-31 evening: "any standing requests by a faction have a grace period of
				// a few days where they ask the player first"): an NPC world's ask for a fleet is raised on its tab
				// (ThreatAidRequests.sectorMayAnswer) and is the player's alone for aidAskGraceDays; the helpers answer after,
				// each sailing recorded as the ask's answer (ThreatAidRequests.answered). The player's own worlds are
				// guarded as before: nobody asks the player for them.
				if (fleetsNeeded && needs != null && !ThreatAidRequests.sectorMayAnswer(market, ThreatNeeds.FLEETS,
						owed > 0f ? ThreatNeeds.ORBIT : ThreatNeeds.FLEET, owed > 0f ? owed : fleetsAsk(needs))) {
					fleetsNeeded = false;
				}
				if (fleetsNeeded) {
					for (String helperId : ids) {
						if (helperId.equals(needyId)) continue;
						FactionAPI helper = Global.getSector().getFaction(helperId);
						if (helper == null || helper.isPlayerFaction()) continue;
						float w = willingness(helper, needyId);
						if (w <= 0f || random.nextFloat() >= w * chance) continue;
						// ALLY RELIEF BY THE POOL (the user, 2026-10-20 22:30, option B): a willing ally's relief of an
						// NPC world is the coalition's joint relief - built at every partner's base, sailed when together
						// they outweigh the army (jointRelief) - not its one base against the whole swarm, which
						// reliefEnough held every time once a siege had grown (hw260: 'not enough, holds' and
						// 'cannot relieve' 40-100 a game). One attempt a poll, on the first willing ally's roll; the
						// player's worlds keep the ally's own send below - the coalition has no player in it.
						if (owed > 0f && ThreatIncConfig.allyAidJointRelief() && !needy.isPlayerFaction()) {
							float joint = jointRelief(needy, market, null, owed);
							if (joint > 0f) ThreatAidRequests.answered(market, ThreatNeeds.FLEETS, ThreatNeeds.ORBIT, helper, null, joint, true);
							break;
						}
						// relief from the nearest base that can provision it at any distance, as the
						// owner's own (pickReliefBase, 2026-10-03); a guard against a strike keeps pickBase
						MarketAPI base = owed > 0f ? ThreatFleetOrders.pickReliefBase(helper, market)
								: ThreatFleetOrders.pickBase(helper, market.getLocationInHyperspace());
						if (base == null) continue;
						if (owed > 0f) {
							float sent = ThreatFleetOrders.sendRelief(helper, market, base, owed);
							if (sent <= 0f) continue;
							if (needs != null) ThreatAidRequests.answered(market, ThreatNeeds.FLEETS, ThreatNeeds.ORBIT, helper, base, sent, true);
						} else {
							ThreatFleetOrders.Order ord = ThreatFleetOrders.dispatchGuard(helper, market, base, false);
							if (ord == null) continue;
							if (needs != null) {
								ord.requestId = ThreatAidRequests.answered(market, ThreatNeeds.FLEETS, ThreatNeeds.FLEET, helper, base,
										ord.fleet != null ? ord.fleet.getFleetPoints() : 0f, false).id;
							}
						}
						report(helper, needy, "Allied Task Force Sails", "sends a task force to guard %s",
								ThreatNotice.market(market));
						break;
					}
				}
				// ON THE LEDGER (2026-10-23, docs/war-effort-rework.md section 3): every willing ally answers
				// the colony's needs (ThreatNeeds) - a line's at Med (push back), the rest at Min - net of
				// what will land, until each is covered; a need the swarm's orbit suspends is asked of nobody,
				// and hulls are aidHulls' (the navy need at the hull port). The player's colonies ask at a
				// standing price instead (ThreatAidRequests): no goods sail to them unasked. (2026-09-29: one
				// convoy per helped colony, one helper per need and a hull-load clip were caps.)
				if (needs == null) continue;
				for (ThreatNeeds.Need n : needs) {
					if (n.suspended || n.isFleets() || Commodities.SHIPS.equals(n.good)) continue;
					String c = n.good;
					float need = ThreatNeeds.HOLD.equals(n.purpose) || ThreatNeeds.PUSH_BACK.equals(n.purpose) ? n.med : n.min;
					if (need < 1f) continue;
					// the player first (ThreatAidRequests.sectorMayAnswer, 2026-10-31 evening): the ask stands on the tab through the grace
					if (!ThreatAidRequests.sectorMayAnswer(market, c, n.purpose, need)) continue;
					for (String helperId : ids) {
						if (need < 1f) break;
						if (helperId.equals(needyId)) continue;
						FactionAPI helper = Global.getSector().getFaction(helperId);
						if (helper == null || helper.isPlayerFaction()) continue;
						float w = willingness(helper, needyId);
						// every willing ally answers a standing need, as the player answers it (the user, 2026-10-19:
						// "factions should send supply convoys to help with shortages like the player does"); the
						// chance roll stays on the task forces above
						if (w <= 0f) continue;
						MarketAPI donor = ThreatConvoys.pickAllyDonor(helper, market, c, need);
						if (donor == null) continue;
						float amount = Math.min(need, ThreatConvoys.spare(donor, c));
						if (amount < 1f) continue;
						float[] load = new float[ThreatReserves.AID_COMMODITIES.length];
						load[ThreatAid.index(c)] = amount;
						ThreatConvoys.Convoy convoy = ThreatConvoys.dispatch(donor, market, helper, load,
								random, needyId, false);
						if (convoy == null) continue;
						convoy.requestId = ThreatAidRequests.answered(market, c, n.purpose, helper, donor, amount, false).id;
						report(helper, needy, "Allied Convoy Sails", "sends %s %s from %s to %s (%s)",
								Misc.getWithDGS((int) amount), ThreatReserves.label(c),
								ThreatNotice.market(donor), ThreatNotice.market(market), n.purpose);
						need -= amount;
					}
				}
			}
		}
		aidStockPlans(ids, random);
	}

	/** The fleet points a world's fleets need asks for (ThreatNeeds.FLEET / MEET), its Med figure; 0 with none on the ledger. */
	protected static float fleetsAsk(List<ThreatNeeds.Need> needs) {
		float out = 0f;
		if (needs == null) return out;
		for (ThreatNeeds.Need n : needs) {
			if (n.isFleets()) out = Math.max(out, n.tier(1));
		}
		return out;
	}

	/**
	 * Trade through the war (user, 2026-10-06): a war faction whose stock plan
	 * reads short of fuel or supplies - a producer it cannot pay for, or a
	 * stock that runs dry before one could stand (ThreatFactionStock.aidNeed)
	 * - is sent a real convoy by every war faction whose plan reads surplus of
	 * it, each from its colony in reach with the most to spare, until the need
	 * is covered net of what is at sea; one sailing a faction a month per
	 * stock. Any two war factions not hostile to each other trade, whatever
	 * their standing: the shortage rule above reads vanilla's peacetime market,
	 * never the war reserve, so in hw33b the Hegemony sat on 27k supplies for
	 * 1,200 days with its yards a hive and no ally sent a unit.
	 */
	protected static void aidStockPlans(List<String> ids, Random random) {
		String[] stocks = { Commodities.FUEL, Commodities.SUPPLIES };
		for (String needyId : ids) {
			FactionAPI needy = Global.getSector().getFaction(needyId);
			if (needy == null || needy.isPlayerFaction() || ThreatWarState.excluded(needyId)) continue;
			for (String c : stocks) {
				if (!ThreatFactionStock.mayAid(needyId, c)) continue;
				float need = ThreatFactionStock.aidNeed(needyId, c);
				if (need <= 0f) continue;
				MarketAPI to = ThreatFactionStock.aidTarget(needyId, c);
				if (to == null) continue;
				need -= ThreatConvoys.inbound(to.getId())[ThreatAid.index(c)];
				float unit = Global.getSettings().getCommoditySpec(c).getEconUnit();
				if (need < unit) continue;
				// the player first (ThreatAidRequests.sectorMayAnswer, 2026-10-31 evening)
				if (!ThreatAidRequests.sectorMayAnswer(to, c, ThreatNeeds.DEPOT, need)) continue;
				boolean sailed = false;
				for (String helperId : ids) {
					if (need < unit) break;
					if (helperId.equals(needyId) || ThreatWarState.excluded(helperId)) continue;
					FactionAPI helper = Global.getSector().getFaction(helperId);
					if (helper == null || helper.isPlayerFaction()) continue;
					if (helper.isHostileTo(needy) || needy.isHostileTo(helper)) continue;
					if (!ThreatFactionStock.surplus(helperId, c)) continue;
					MarketAPI donor = ThreatConvoys.pickAllyDonor(helper, to, c, need);
					if (donor == null) continue;
					float amount = Math.min(need, ThreatConvoys.spare(donor, c));
					if (amount < unit) continue;
					float[] load = new float[ThreatReserves.AID_COMMODITIES.length];
					load[ThreatAid.index(c)] = amount;
					ThreatConvoys.Convoy convoy = ThreatConvoys.dispatch(donor, to, helper, load, random, needyId, false);
					if (convoy == null) continue;
					convoy.requestId = ThreatAidRequests.answered(to, c, ThreatNeeds.DEPOT, helper, donor, amount, false).id;
					String held = ThreatFactionStock.heldIndustry(to);
					report(helper, needy, "Allied Convoy Sails", "sends %s %s from %s to %s (%s)",
							Misc.getWithDGS((int) amount), ThreatReserves.label(c), ThreatNotice.market(donor),
							ThreatNotice.market(to), held != null && Commodities.SUPPLIES.equals(c)
									? "for its " + held : ThreatReserves.label(c) + " runs dry");
					need -= amount;
					sailed = true;
				}
				if (sailed) ThreatFactionStock.aided(needyId, c);
			}
			aidHulls(needyId, needy, ids, random);
		}
	}

	/**
	 * Hulls move like any good (the user, 2026-10-07, after hw50: Tri-Tachyon sat on 8,262 free FP
	 * while the Persean League's sieges waited on 850): a faction short of hulls
	 * (ThreatFactionStock.hullsShort) with losses not yet rebuilt is sent units of the ships
	 * commodity by every faction not hostile to it whose plan reads a hull surplus, out of the
	 * helper's BUILT navy at its hull port (ThreatHulls.spareUnits), to the needy faction's hull
	 * port, until its losses are covered net of what is at sea; one sailing a month a faction.
	 */
	protected static void aidHulls(String needyId, FactionAPI needy, List<String> ids, Random random) {
		String c = Commodities.SHIPS;
		if (!ThreatFactionStock.mayAid(needyId, c)) return;
		MarketAPI to = ThreatHulls.hullPort(needyId);
		if (to == null) return;
		// its losses to rebuild, or the hulls its last postponed siege was short of (ThreatFactionStock.hullShortFP),
		// whichever is more: the rich lend the pool to a sieging ally (the user, 2026-10-19 - six yards-first games
		// ran 106-408 hull-bound postponements a game beside 24-100k FP of free allied hulls)
		float lend = (float) Math.ceil(ThreatFactionStock.hullShortFP(needyId) / ThreatHulls.unitFP());
		float lost = ThreatHulls.shortUnits(needyId);
		String reason = lend > lost ? "a siege short of hulls" : "hulls lost to rebuild";
		float need = Math.max(lost, lend) - ThreatConvoys.inboundShips(to.getId());
		if (need < 1f) return;
		// the player first (ThreatAidRequests.sectorMayAnswer, 2026-10-31 evening)
		if (!ThreatAidRequests.sectorMayAnswer(to, c, ThreatNeeds.NAVY, need)) return;
		boolean sailed = false;
		// why no helper sent any, for the log: the gate each stopped at (hw60-62: no hull convoy in nine games)
		StringBuilder why = new StringBuilder();
		for (String helperId : ids) {
			if (need < 1f) break;
			if (helperId.equals(needyId) || ThreatWarState.excluded(helperId)) continue;
			FactionAPI helper = Global.getSector().getFaction(helperId);
			if (helper == null || helper.isPlayerFaction()) continue;
			String gate = null;
			MarketAPI donor = null;
			if (helper.isHostileTo(needy) || needy.isHostileTo(helper)) gate = "hostile";
			else if (!ThreatFactionStock.hullsSurplus(helperId)) gate = "none free";
			// a faction whose own siege waits on hulls lends none (hw215a: the Independents and the Church lent each other 27 convoys)
			else if (ThreatFactionStock.hullShortFP(helperId) > 0f) gate = "short itself";
			else if ((donor = ThreatConvoys.pickAllyDonor(helper, to, c)) == null) gate = "no port in reach with a unit";
			if (gate != null) {
				why.append(why.length() > 0 ? ", " : "").append(helperId).append(" ").append(gate);
				continue;
			}
			float amount = Math.min(need, ThreatConvoys.spare(donor, c));
			if (amount < 1f) continue;
			float[] load = new float[ThreatReserves.AID_COMMODITIES.length];
			load[ThreatAid.index(c)] = (float) Math.floor(amount);
			ThreatConvoys.Convoy convoy = ThreatConvoys.dispatch(donor, to, helper, load, random, needyId, false);
			if (convoy == null) continue;
			convoy.requestId = ThreatAidRequests.answered(to, c, ThreatNeeds.NAVY, helper, donor, convoy.ships, false).id;
			report(helper, needy, "Allied Convoy Sails", "sends %s %s from %s to %s (%s)",
					Misc.getWithDGS((int) convoy.ships), ThreatReserves.label(c), ThreatNotice.market(donor),
					ThreatNotice.market(to), reason);
			need -= convoy.ships;
			sailed = true;
		}
		if (sailed) ThreatFactionStock.aided(needyId, c);
		else ThreatIncConfig.logQuiet("hullaid:" + needyId, "Ally aid: no hulls for " + needyId + " (" + (int) need
				+ " units short at " + to.getName() + ") - " + (why.length() > 0 ? why : "no helper"));
	}

	/** An ally's convoy landed at another faction's colony. */
	public static void onAllyDelivered(ThreatConvoys.Convoy c, MarketAPI base) {
		FactionAPI helper = Global.getSector().getFaction(c.factionId);
		if (helper == null) return;
		ThreatColonyManager.announce(ThreatNotice.titled("Allied Convoy Landed").icon(helper)
				.line("%s convoy lands at %s", ThreatNotice.faction(helper), ThreatNotice.market(base))
				.line("Delivered: %s", ThreatFactionView.cargoText(c.marines, c.armaments, c.fuel, c.supplies, c.ships)));
	}

	/**
	 * Debug narration of an ally's aid: "{Helper} {what}" with the names in
	 * {@code what} highlighted, then who it is for and the helper's standing.
	 */
	protected static void report(FactionAPI helper, FactionAPI needy, String title, String what,
			Object... args) {
		String standing = helper.getRelationshipLevel(needy.getId()) != null
				? helper.getRelationshipLevel(needy.getId()).getDisplayName() : "";
		Object[] withWho = new Object[args.length + 1];
		withWho[0] = ThreatNotice.faction(helper);
		System.arraycopy(args, 0, withWho, 1, args.length);
		ThreatNotice n = ThreatNotice.titled(title).icon(helper).line("%s " + what, withWho);
		if (needy.isPlayerFaction()) n.line("For you");
		else n.line("For %s", ThreatNotice.faction(needy));
		if (!standing.isEmpty()) n.line("Standing: %s", standing);
		ThreatColonyManager.announce(n);
		ThreatIncConfig.log("Ally aid: " + helper.getId() + " for " + needy.getId() + ": " + n.plain());
	}

	// ------------------------------------------------------------------
	// coalition relief: the owner and its partners relieve a world together
	// ------------------------------------------------------------------

	/** One faction's share of a joint relief: the base it sails from and what that base can field. */
	protected static class Sender {
		FactionAPI faction; MarketAPI base; float can; float dist;
		Sender(FactionAPI faction, MarketAPI base, float can, float dist) {
			this.faction = faction; this.base = base; this.can = can; this.dist = dist;
		}
	}

	/**
	 * Who would sail a joint relief of the world and what each can field: the
	 * owner from its base, then every partner willing toward it (standing at
	 * least Favourable, not hostile) from the nearest base of its own that
	 * can provision a relief fleet (pickReliefBase), nearest first. {@code total[0]}
	 * is their points plus the guards already bound there.
	 */
	protected static List<Sender> jointSenders(FactionAPI owner, MarketAPI market, MarketAPI ownerBase, float[] total) {
		List<Sender> out = new ArrayList<Sender>();
		org.lwjgl.util.vector.Vector2f loc = market.getLocationInHyperspace();
		total[0] = ThreatFleetOrders.guardPointsFor(market.getId());
		// hw246 (2026-10-20): a base's payable points are capped at its FACTION's free hulls (ThreatHulls.cap), so
		// every base of one faction promised the same hulls - 'hegemony 1429 of 1373 FP from Chicomoztoc, 0 of 1373
		// from Coatl, 0 of 1341 from Ancyra', fieldable 12,221 on 1,373 free. The pool is counted once a faction.
		java.util.Map<String, Float> hullsLeft = new java.util.HashMap<String, Float>();
		if (ownerBase != null) {
			float can = capHulls(hullsLeft, owner.getId(), ThreatFleetOrders.sortieFirstPayableFP(ownerBase, loc));
			if (can >= 1f) { out.add(new Sender(owner, ownerBase, can, -1f)); total[0] += can; }
		}
		// HOME UNDER ATTACK (the user, 2026-10-20: "the fleets are supposed to defend homeworlds first"): every
		// other base of the owner that can provision a relief sends too, nearest first - one base alone was the
		// relief's whole measure (hw242: 'not enough, holds' 24-90 times a game while the faction's other bases sat)
		if (ThreatGroundFronts.homeUnderAttack(owner.getId())) {
			List<Sender> more = new ArrayList<Sender>();
			for (MarketAPI b : ThreatReserves.marketsOf(owner.getId())) {
				if (b == ownerBase || b.getStarSystem() == null || !IncursionManager.isBase(b)) continue;
				if (!ThreatFleetOrders.canProvisionRelief(b, market)) continue;
				float can = capHulls(hullsLeft, owner.getId(), ThreatFleetOrders.sortieFirstPayableFP(b, loc));
				if (can < 1f) continue;
				more.add(new Sender(owner, b, can, Misc.getDistanceLY(b.getStarSystem().getLocation(), loc)));
				total[0] += can;
			}
			java.util.Collections.sort(more, new java.util.Comparator<Sender>() {
				public int compare(Sender a, Sender b) { return Float.compare(a.dist, b.dist); }
			});
			out.addAll(more);
		}		List<Sender> partners = new ArrayList<Sender>();
		for (String pid : coalition(owner.getId())) {
			FactionAPI p = Global.getSector().getFaction(pid);
			if (p == null || p.isPlayerFaction()) continue;
			MarketAPI base = ThreatFleetOrders.pickReliefBase(p, market);
			if (base == null) continue;
			float can = capHulls(hullsLeft, pid, ThreatFleetOrders.sortieFirstPayableFP(base, loc));
			if (can < 1f) continue;
			float d = base.getStarSystem() == null ? 0f : Misc.getDistanceLY(base.getStarSystem().getLocation(), loc);
			partners.add(new Sender(p, base, can, d));
			total[0] += can;
		}
		java.util.Collections.sort(partners, new java.util.Comparator<Sender>() {
			public int compare(Sender a, Sender b) { return Float.compare(a.dist, b.dist); }
		});
		out.addAll(partners);
		return out;
	}

	/**
	 * A sender's payable points, no more than what is left of its faction's free hulls after the
	 * senders before it in this joint relief ({@code left}, by faction; the whole pool when the hull
	 * pool is off). What it takes is struck off for the next sender of the same faction.
	 */
	protected static float capHulls(java.util.Map<String, Float> left, String factionId, float can) {
		if (!ThreatHulls.enabled() || !ThreatIncConfig.coalitionHullCap() || factionId == null || can <= 0f) return Math.max(0f, can);
		Float l = left.get(factionId);
		float have = l != null ? l : ThreatHulls.freeFP(factionId);
		float got = Math.max(0f, Math.min(can, have));
		left.put(factionId, have - got);
		return got;
	}

	/** Whether the owner and its partners together can field a relief that outweighs the army over the world. */
	public static boolean jointEnough(FactionAPI owner, MarketAPI market, MarketAPI ownerBase) {
		if (!ThreatIncConfig.coalitionRelief() || owner == null || market == null) return false;
		float[] total = new float[1];
		List<Sender> senders = jointSenders(owner, market, ownerBase, total);
		return !senders.isEmpty() && (total[0] >= ThreatFleetOrders.reliefNeed(market) || ThreatFleetOrders.playerAtTheWall(market));
	}

	/**
	 * COALITION RELIEF (the user, 2026-10-08, the second human change after
	 * yards at home): a Threat army the owner's best base cannot outweigh
	 * alone (ThreatFleetOrders.reliefEnough) is answered by the owner and its
	 * partners together when what they can field between them, with the
	 * guards already bound there, outweighs the army (reliefNeed). Each sends
	 * what its base can pay, the owner first then the partners nearest first,
	 * until the owed points are covered; every fleet holds the orbit as any
	 * relief. Partners are the coalition (every war faction not hostile to the
	 * owner, whatever the standing - the trade rule), no chance roll: a joint
	 * answer is a decision, not allyAid's
	 * 30-day lottery. hw65-hw74: no ally relieved a besieged capital
	 * (Chicomoztoc 220 days under a 5,800 FP front in hw65a) because an
	 * ally's relief, like the owner's, had to be enough from one base alone,
	 * and relief was held two to three times per send. Called from
	 * ThreatFleetOrders.planRelief when the owner alone is not enough; knob
	 * coalitionRelief. Returns the points sent.
	 */
	public static float jointRelief(FactionAPI owner, MarketAPI market, MarketAPI ownerBase, float owed) {
		if (!ThreatIncConfig.coalitionRelief() || owner == null || market == null || owed <= 0f) return 0f;
		float[] total = new float[1];
		List<Sender> senders = jointSenders(owner, market, ownerBase, total);
		float need = ThreatFleetOrders.reliefNeed(market);
		// THE PLAYER AT THE WALL (the user, 2026-10-23): the player's fleets over the world lift the enough gate and the
		// one-body stand-down - the partners send what they can build and fight beside them
		boolean follow = ThreatFleetOrders.playerAtTheWall(market);
		if (!senders.isEmpty() && follow && total[0] < need) {
			ThreatIncConfig.logQuiet("relief-follow:" + market.getId(), "Relief follows the player: "
					+ (int) ThreatFleetOrders.playerPointsFor(market) + " FP of the player's over " + market.getName() + " - " + owner.getId()
					+ " and " + Math.max(0, senders.size() - 1) + " partner(s) send what they can field (" + (int) total[0] + " FP against " + (int) need + ")");
		}
		// THE LEAST RELIEF (2026-12-14, ThreatFleetOrders.reliefTooSmall): following the player is still a relief
		// worth sending
		if (!senders.isEmpty() && follow && ThreatFleetOrders.reliefTooSmall(total[0], owed)) {
			ThreatIncConfig.logQuiet("relief-joint-small:" + market.getId(), "Coalition relief held: " + owner.getId()
					+ " and its partners can field " + (int) total[0] + " FP of the " + (int) owed + " owed over "
					+ market.getName() + " - under the least relief of " + (int) ThreatIncConfig.reliefMinFP() + ", holds");
			return 0f;
		}
		if (senders.isEmpty() || (total[0] < need && !follow)) {
			ThreatIncConfig.logQuiet("relief-joint-held:" + market.getId(), "Coalition relief held: " + owner.getId()
					+ " and " + Math.max(0, senders.size() - 1) + " of " + coalition(owner.getId()).size() + " partner(s) with a base can field " + (int) total[0]
					+ " FP against " + (int) need + " over " + market.getName() + " - not enough, holds");
			return 0f;
		}
		// ONE BODY OR NONE (the user, 2026-10-20, the fleets as the marines): the joint relief is BUILT first, at
		// every sender's base, and sails only when what was built covers the owed points; short, every fleet
		// stands down where it was built and the hulls stay home. hw244a: 'fieldable' was a paper figure - 704k FP
		// promised over the game, 131k built, 161 of 193 joint reliefs under half of it - and what sailed bled in
		// at 29-356 FP against 1,300-4,600 FP swarms (Mairaath 50 fleets, Olinadu 32, Kazeron 19 and fell).
		float sent = 0f;
		List<Object[]> parts = new ArrayList<Object[]>();
		StringBuilder who = new StringBuilder(), paper = new StringBuilder();
		for (Sender s : senders) {
			if (sent >= owed) break;
			List<CampaignFleetAPI> fleets = ThreatFleetOrders.buildRelief(s.faction, market, s.base, owed - sent);
			float got = ThreatFleetOrders.reliefPoints(fleets);
			if (paper.length() > 0) paper.append(", ");
			paper.append(s.faction.getId()).append(' ').append((int) got).append(" of ").append((int) s.can)
					.append(" FP from ").append(s.base.getName());
			if (got <= 0f) continue;
			parts.add(new Object[] { s, fleets });
			sent += got;
		}
		boolean small = sent > 0f && ThreatFleetOrders.reliefTooSmall(sent, owed);
		if (((ThreatIncConfig.reliefOneBody() && !follow) || small) && sent + 0.5f < owed) {
			for (Object[] p : parts) {
				@SuppressWarnings("unchecked") List<CampaignFleetAPI> fleets = (List<CampaignFleetAPI>) p[1];
				ThreatFleetOrders.standDownUnsailed(fleets, ((Sender) p[0]).base);
			}
			// WAR WANTS (2026-10-20): the owed points nobody could provision are the owner's want
			if (ownerBase != null) ThreatFleetOrders.noteReliefShort(owner, ownerBase, market, owed - sent);
			else if (!senders.isEmpty()) ThreatFleetOrders.noteReliefShort(owner, senders.get(0).base, market, owed - sent);
			ThreatIncConfig.log("Coalition relief held: built " + (int) sent + " FP of the " + (int) owed + " owed over "
					+ market.getName() + " (" + owner.getId() + "; army " + (int) need + ", fieldable " + (int) total[0]
					+ " on paper): " + paper + " - not enough, the hulls stay home");
			return 0f;
		}
		for (Object[] p : parts) {
			Sender s = (Sender) p[0];
			@SuppressWarnings("unchecked") List<CampaignFleetAPI> fleets = (List<CampaignFleetAPI>) p[1];
			float got = ThreatFleetOrders.sailRelief(s.faction, market, s.base, fleets);
			if (who.length() > 0) who.append(", ");
			who.append(s.faction.getId()).append(' ').append((int) got).append(" FP from ").append(s.base.getName());
			if (s.faction != owner) report(s.faction, owner, "Allied Relief Sails", "sends %s FP to relieve %s",
					Misc.getWithDGS((int) got), ThreatNotice.market(market));
		}
		if (sent > 0f) {
			ThreatIncConfig.log("Coalition relief: " + (int) sent + " FP to invaded " + market.getName() + " (" + owner.getId()
					+ "; owed " + (int) owed + ", army " + (int) need + ", fieldable " + (int) total[0] + (follow ? ", the player at the wall" : "") + "): " + who);
		}
		return sent;
	}
}
