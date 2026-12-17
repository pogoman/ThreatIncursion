package threatinc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.StarSystemAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.MarketCMD;

/**
 * WHAT AN ATTACK ON A HIVE SYSTEM IS, FROM WHAT IT CARRIES (the user, 2026-12-13: "we should have the mission type
 * auto selected from the resources allocated ... if not enough marines to suppress and siege, the mission should be
 * a raid expedition. if no marines obviously its a bombing expedition, if full complement its a siege expedition
 * (do away with the generic purge expedition)"). One sum for the Attack's prompt, the expedition's name and what it
 * does: the system's worlds against the fleet, the marines and the days given.
 *
 * A siege suppresses every world but the one it lands on (docs/hive-supply-lines.md, "Suppressing a system"), so it
 * takes: FLEET to hold every orbit against the swarms standing and what the worlds bud before they are sealed;
 * MARINES for a raid party at every other world (a third of its defence, vanilla's 25% gate) and to dig in on the
 * landing world; DAYS to do it. Short of any of the three with marines aboard it is a raid: ports are raided,
 * nothing lands. With no marines it is a bombing.
 */
public class ThreatSuppression {

	public static final String BOMBING = "bombing";
	public static final String RAID = "raid";
	public static final String SIEGE = "siege";

	/** One hive world of the system, as the attack meets it. */
	public static class World {
		public MarketAPI market;
		/** Its ground defence (MarketCMD.getDefenderStr: on a hive, its strata standing). */
		public float defence;
		/** The smallest raid party that passes the gate ({@link #party}). */
		public float party;
		/** Swarm points standing over it. */
		public float swarm;
		/** Fleet points it buds a day, and all it could bud; 0 while it is sealed. */
		public float budPerDay, canBud;
		/** Marines a landing needs to stay dug in (ThreatGroundFronts.grindRequirement). */
		public float digIn;
		/** The world the marines land on: the weakest. */
		public boolean landing;
		/** The fuel past the passage covers its task group's sat bomb (ThreatPurgeFGI.satBombGroup): no raid party. */
		public boolean bombed;
		/** What that bomb costs. */
		public float bombPrice;
		/** Nothing left to raid: its port already down (ThreatPurgeFGI.raidTargets). */
		public boolean down;
		/** The marines aboard cover its raid party, the cheapest raids first. */
		public boolean covered;
	}

	/** The system against what the attack carries. */
	public static class Plan {
		public String type = BOMBING;
		public List<World> worlds = new ArrayList<World>();
		public World landing;
		/** What the attack carries. */
		public float fleet, marines, days;
		/** Swarm points standing in the system, what its worlds bud a day together, and what they bud before they are sealed. */
		public float standing, budPerDay, budBeforeSealed;
		/** Of the worlds' staged points, what stands up in one go once they are attacked (ThreatBudding.stagedAtOnce). */
		public float staged;
		/** What a siege takes. */
		public float fleetNeed, marinesNeed, daysNeed;
		/** The fuel past the passage, what the sat bombs take of it, and how many worlds they cover. */
		public float ordnance, bombFuel;
		public int bombs;
		/** What a raid takes - every port's party, the weakest world's too - and a bombing: a sat bomb on every world. */
		public float raidMarines, bombingNeed;
		/** The smallest party any of its ports takes: what the least raid waits for. */
		public float raidLeast;
		/** Worlds to raid (every world but the landing world with a port still up) and how many the marines cover. */
		public int raids, covered;

		public boolean fleetShort()   { return fleet < fleetNeed; }
		public boolean marinesShort() { return marines < marinesNeed; }
		public boolean daysShort()    { return days < daysNeed; }
		/** The fleet, the term and the marines for every port: a raid's effective suppression. */
		public boolean raidMet()      { return !fleetShort() && !daysShort() && raidMarines > 0f && marines >= Math.max(raidMarines, ThreatIncConfig.frontMinMarines()); }
		/** The fleet and the fuel for a sat bomb on every world: a bombing's. */
		public boolean bombingMet()   { return !fleetShort() && bombingNeed > 0f && ordnance >= bombingNeed; }
		/** The fleet, the term and the marines for at least one port: a raid on the worlds its parties cover, the cheapest first. */
		public boolean raidSome()     { return !fleetShort() && !daysShort() && covered > 0 && !SIEGE.equals(type); }
		/** The fleet and the fuel for at least one sat bomb. */
		public boolean bombSome()     { return !fleetShort() && bombs > 0; }
	}

	/** The smallest party that passes vanilla's raid gate at the world: a third of its defence and a little over (MarketCMD.DISRUPTION_THRESHOLD 25%). */
	public static float party(MarketAPI market) {
		return (float) Math.ceil(MarketCMD.getDefenderStr(market) * MarketCMD.DISRUPTION_THRESHOLD
				/ (1f - MarketCMD.DISRUPTION_THRESHOLD) * 1.02f) + 1f;
	}

	/** "Siege Expedition", "Raid Expedition", "Bombing Expedition". */
	public static String title(String type) {
		return SIEGE.equals(type) ? "Siege Expedition" : RAID.equals(type) ? "Raid Expedition" : "Bombing Expedition";
	}

	/** The expedition's noun in a sentence: "siege expedition". */
	public static String noun(String type) {
		return title(type).toLowerCase();
	}

	/** Swarm points standing in the system: the Threat's armed fleets, none running (ThreatBudding.warfleet). */
	public static float standing(StarSystemAPI system) {
		float fp = 0f;
		if (system == null) return 0f;
		for (CampaignFleetAPI f : system.getFleets()) {
			if (ThreatBudding.warfleet(f) && Factions.THREAT.equals(f.getFaction().getId())) fp += f.getFleetPoints();
		}
		return fp;
	}

	/**
	 * The system's hive worlds against a fleet, its marines and its term. The fleet need is splitGroupMargin times
	 * the swarms standing and what the worlds bud in suppressSealDays (never more than they can bud); the marine
	 * need a party at every world but the landing world whose port is up, and the landing world's dig-in; the days
	 * suppressDays. Siege when all three are met, raid with marines aboard, else bombing.
	 */
	public static Plan assess(StarSystemAPI system, List<MarketAPI> targets, float fleet, float marines, float days) {
		return assess(system, targets, fleet, marines, days, 0f);
	}

	/** As above with {@code ordnance} fuel past the passage: the worlds its sat bombs cover, the heaviest budders first, need no raid party. */
	public static Plan assess(StarSystemAPI system, List<MarketAPI> targets, float fleet, float marines, float days, float ordnance) {
		Plan p = new Plan();
		p.ordnance = Math.max(0f, ordnance);
		p.fleet = fleet;
		p.marines = marines;
		p.days = days;
		p.daysNeed = ThreatIncConfig.suppressDays();
		if (system == null || targets == null) return p;
		float sealDays = Math.max(0f, ThreatIncConfig.suppressSealDays());
		for (MarketAPI m : targets) {
			if (m == null || !m.isInEconomy() || !ThreatGroundFronts.strataTarget(m)) continue;
			World w = new World();
			w.market = m;
			w.defence = MarketCMD.getDefenderStr(m);
			w.party = party(m);
			w.swarm = ThreatGroundFronts.friendlyPointsNear(Factions.THREAT, m);
			w.canBud = ThreatBudding.buddableFP(m, true);
			w.budPerDay = w.canBud > 0f ? ThreatBudding.flowFP(m) : 0f;
			w.digIn = ThreatGroundFronts.grindRequirement(m);
			w.down = ThreatPurgeFGI.raidTargets(m).isEmpty();
			p.worlds.add(w);
			p.budPerDay += w.budPerDay;
			p.staged += ThreatBudding.stagedAtOnce(m);
			p.budBeforeSealed += Math.min(w.canBud, ThreatBudding.stagedAtOnce(m) + w.budPerDay * sealDays);
			if (ThreatGroundFronts.getFront(m.getId()) == null && (p.landing == null || w.digIn < p.landing.digIn)) p.landing = w;
		}
		p.standing = standing(system);
		p.fleetNeed = (float) Math.ceil(Math.max(1f, ThreatIncConfig.splitGroupMargin()) * (p.standing + p.budBeforeSealed));
		if (p.landing != null) {
			p.landing.landing = true;
			p.marinesNeed = p.landing.digIn;
		}
		List<World> raids = new ArrayList<World>();
		for (World w : p.worlds) {
			if (w.landing || w.down || ThreatGroundFronts.getFront(w.market.getId()) != null) continue;
			raids.add(w);
		}
		// the sat bombs first, in the order the task groups are formed (the heaviest budders first)
		if (p.ordnance > 0f && ThreatIncConfig.splitSatBomb() && ThreatSatBomb.enabled()) {
			List<World> order = new ArrayList<World>(raids);
			Collections.sort(order, new Comparator<World>() {
				public int compare(World a, World b) {
					return Float.compare(b.budPerDay, a.budPerDay);
				}
			});
			float fuel = p.ordnance;
			for (World w : order) {
				if (ThreatSatBomb.targets(w.market).isEmpty()) continue;
				w.bombPrice = ThreatSatBomb.price(w.market, ThreatIncConfig.splitBombFP());
				if (w.bombPrice <= 0f || w.bombPrice > fuel) continue;
				fuel -= w.bombPrice;
				w.bombed = true;
				p.bombs++;
				p.bombFuel += w.bombPrice;
				raids.remove(w);
			}
		}
		for (World w : raids) p.marinesNeed += w.party;
		for (World w : p.worlds) {
			if (w.down || ThreatGroundFronts.getFront(w.market.getId()) != null) continue;
			if (!w.bombed) p.raidMarines += w.party;
			if (!w.bombed && (p.raidLeast <= 0f || w.party < p.raidLeast)) p.raidLeast = w.party;
			if (!ThreatSatBomb.targets(w.market).isEmpty()) p.bombingNeed += ThreatSatBomb.price(w.market, ThreatIncConfig.splitBombFP());
		}
		p.marinesNeed = (float) Math.ceil(p.marinesNeed);
		p.raids = raids.size();
		Collections.sort(raids, new Comparator<World>() {
			public int compare(World a, World b) {
				return Float.compare(a.party, b.party);
			}
		});
		boolean siege = marines >= ThreatIncConfig.frontMinMarines() && p.landing != null
				&& !p.fleetShort() && !p.marinesShort() && !p.daysShort();
		// a siege keeps the landing's marines back; a raid spends them all on ports, the weakest world's too
		float left = marines - (siege ? p.landing.digIn : 0f);
		if (!siege && p.landing != null && !p.landing.down) {
			raids.add(p.landing);
			p.raids++;
			Collections.sort(raids, new Comparator<World>() {
				public int compare(World a, World b) {
					return Float.compare(a.party, b.party);
				}
			});
		}
		for (World w : raids) {
			if (w.party > left) break;
			left -= w.party;
			w.covered = true;
			p.covered++;
		}
		p.type = marines < ThreatIncConfig.frontMinMarines() ? BOMBING : siege ? SIEGE : RAID;
		return p;
	}

	/** The plan in one line, for the log. */
	public static String text(Plan p) {
		if (p == null) return "no plan";
		StringBuilder b = new StringBuilder(title(p.type));
		b.append(": fleet ").append((int) p.fleet).append(" of ").append((int) p.fleetNeed).append(" FP (")
				.append((int) p.standing).append(" standing, ").append((int) p.budPerDay).append(" a day budding, ")
				.append((int) p.budBeforeSealed).append(" before sealed), marines ").append((int) p.marines).append(" of ")
				.append((int) p.marinesNeed).append(", days ").append((int) p.days).append(" of ").append((int) p.daysNeed)
				.append("; landing ").append(p.landing != null ? p.landing.market.getName() + " (" + (int) p.landing.digIn + " to dig in)" : "none")
				.append("; sat bombs ").append(p.bombs).append(" for ").append((int) p.bombFuel).append(" of ").append((int) p.ordnance)
				.append(" fuel; raids ").append(p.covered).append(" of ").append(p.raids).append(" covered:");
		for (World w : p.worlds) {
			if (w.landing && SIEGE.equals(p.type)) continue;
			b.append(' ').append(w.market.getName()).append(' ').append(w.down ? "port down" : w.bombed ? "sat bomb " + (int) w.bombPrice
					: (int) w.party + (w.covered ? "" : " (short)"))
					.append(',');
		}
		return b.toString();
	}
}
