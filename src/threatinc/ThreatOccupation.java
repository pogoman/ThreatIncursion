package threatinc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.ModSpecAPI;
import com.fs.starfarer.api.combat.MutableStat;
import com.fs.starfarer.api.combat.StatBonus;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.FleetAssignment;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.SpecialItemData;
import com.fs.starfarer.api.campaign.econ.Industry;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.econ.impl.BaseIndustry;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.ids.Industries;
import com.fs.starfarer.api.impl.campaign.intel.deciv.DecivTracker;
import com.fs.starfarer.api.impl.campaign.rulecmd.salvage.MarketCMD;
import com.fs.starfarer.api.loading.IndustrySpecAPI;
import com.fs.starfarer.api.util.Misc;

import threatinc.ThreatGroundFronts.GroundFront;

/**
 * THE OCCUPATION (the user, 2026-10-27, docs/occupation.md): the swarm never takes a
 * human world. Its landing claims the world's industries one by one on a clock while it
 * holds a district, eats what each claimed industry makes (its output goes x0 to the
 * market, {@link ThreatGroundWarCondition}, the units read into the front) and grows on
 * it: troops on the ground while districts are still contested, a swarm budded over the
 * world once every district is held. Ownership never moves, vanilla's zero-stability
 * decivilisation is held off, and the world is reclaimed by pushing the front off it -
 * a district retaken releases the newest claim. The colony screen shows the
 * {@link ThreatInfestation} card while anything is claimed.
 */
public class ThreatOccupation {

	/** Days the deciv hold is renewed for each tick; it lapses on its own once the front is gone. */
	protected static final float DECIV_HOLD_DAYS = 90f;

	/**
	 * THE MARKER (the user, 2026-10-27: "a marker like the mining drug shortage icon"): a
	 * commodity of ours (commodities.csv, nonecon, the Threat crest) that every claimed
	 * industry demands one unit of and nothing supplies, so vanilla's own shortage icon sits
	 * on the claimed industry's card and a Threat Infestation line in its demand list
	 * ({@link ThreatGroundWarCondition#apply}).
	 */
	public static final String MARK = "threatinc_infested";

	/** Where the dark-green copies of vanilla's producing-industry images live (fix 4; 2x, swarm icon boxed top-right, fix 5). */
	public static final String OCCUPIED_IMAGES = "graphics/threatinc/industry/occupied/";
	protected static final String VANILLA_IMAGES = "graphics/icons/industry/";
	protected static final String STATION_PLUGIN = "com.fs.starfarer.api.impl.campaign.econ.impl.OrbitalStation";
	/** Vanilla's producing-industry plugins and ours over them (the image), by vanilla class name. */
	protected static final String[][] PLUGINS = {
			{ "com.fs.starfarer.api.impl.campaign.econ.impl.Farming", "threatinc.OccupiedFarming" },
			{ "com.fs.starfarer.api.impl.campaign.econ.impl.Mining", "threatinc.OccupiedMining" },
			{ "com.fs.starfarer.api.impl.campaign.econ.impl.TechMining", "threatinc.OccupiedTechMining" },
			{ "com.fs.starfarer.api.impl.campaign.econ.impl.Refining", "threatinc.OccupiedRefining" },
			{ "com.fs.starfarer.api.impl.campaign.econ.impl.LightIndustry", "threatinc.OccupiedLightIndustry" },
			{ "com.fs.starfarer.api.impl.campaign.econ.impl.HeavyIndustry", "threatinc.OccupiedHeavyIndustry" },
			{ "com.fs.starfarer.api.impl.campaign.econ.impl.FuelProduction", "threatinc.OccupiedFuelProduction" },
			// consumption (2026-10-28): the military structures draw their consumption bar too
			{ "com.fs.starfarer.api.impl.campaign.econ.impl.MilitaryBase", "threatinc.OccupiedMilitaryBase" },
			{ "com.fs.starfarer.api.impl.campaign.econ.impl.GroundDefenses", "threatinc.OccupiedGroundDefenses" },
			// the stations (the user, Agiel 2026-12-15): an eaten station's card says so
			{ STATION_PLUGIN, "threatinc.OccupiedOrbitalStation" } };
	/**
	 * The vanilla industry images with a dark-green copy, by file name - every variant vanilla
	 * swaps in by condition (Haven's Farming drew farming_med and stayed plain, 2026-10-27).
	 * Made by tools/occupied-images.ps1.
	 */
	protected static final String[] IMAGES = { "farming", "farming_low", "farming_med", "farming_high",
			"aquaculture", "mining", "mining_low", "gas_giant_mining", "techmining", "refining",
			"light_industry", "light_industry_low", "light_industry_high", "light_industry_orbital",
			"light_industry_orbital_low", "light_industry_orbital_high", "heavy_industry", "orbital_works",
			"fuel_production", "advanced_fuel_production",
			// the military structures (2026-10-28 evening, the user: a claimed Ground Defenses drew plain)
			"ground_defenses", "heavy_batteries", "heavy_batteries_orbital", "patrol_hq", "military_base",
			"military_base_orbital", "high_command", "lions_guard" };

	/**
	 * XStream: our plugin classes write as vanilla's names and vanilla's names read as ours,
	 * so every Mining in a save loads as an OccupiedMining and a save stays loadable without
	 * the mod. The name a save stores is the class's SIMPLE name ({@code <Mining z=...>},
	 * the user's save 2026-10-27), not its class name - the class-name alias of fix 4 matched
	 * nothing, which is also why the planetary shield needed its migrate fallback. Holds only
	 * while the subclasses declare no fields; {@link #ensurePlugins} is the fallback.
	 */
	public static void aliasPlugins(com.thoughtworks.xstream.XStream x) {
		for (String[] p : PLUGINS) {
			try {
				x.alias(p[0].substring(p[0].lastIndexOf('.') + 1), Class.forName(p[1]));
			} catch (Throwable t) {
				ThreatIncConfig.log("Occupation: no alias for " + p[1] + ": " + t);
			}
		}
	}

	/**
	 * The alias's fallback: a claimed industry still on vanilla's plugin (loaded before the
	 * alias held, or built while it did not) is rebuilt on ours, the planetary-shield recipe
	 * (ThreatIncModPlugin.retireShields, which now runs it the other way) - AI core, improvement, special item and
	 * disruption carried over, a build in progress left for a later day. Whether any was swapped.
	 */
	protected static boolean ensurePlugins(MarketAPI market, List<String> claims) {
		boolean any = false;
		for (String id : new ArrayList<String>(claims)) {
			Industry old = market.getIndustry(id);
			if (old == null || old.isBuilding() || old.getSpec() == null) continue;
			String plugin = old.getSpec().getPluginClass();
			if (plugin == null || !plugin.startsWith("threatinc.Occupied")) continue;
			if (plugin.equals(old.getClass().getName())) continue;
			// never a station: removing one takes its entity and its fleet out of the sky (it loads as ours by the alias)
			if (old.getSpec().hasTag(Industries.TAG_STATION)) continue;
			String aiCore = old.getAICoreId();
			boolean improved = old.isImproved();
			SpecialItemData special = old.getSpecialItem();
			float disrupted = old.getDisruptedDays();
			market.removeIndustry(id, null, false);
			market.addIndustry(id);
			Industry fresh = market.getIndustry(id);
			if (fresh == null) continue;
			if (aiCore != null) fresh.setAICoreId(aiCore);
			if (improved) fresh.setImproved(true);
			if (special != null) fresh.setSpecialItem(special);
			if (disrupted > 0f) fresh.setDisrupted(disrupted, false);
			any = true;
			ThreatIncConfig.log("Occupation: " + market.getName() + " " + fresh.getCurrentName() + " rebuilt on "
					+ plugin + " (was " + old.getClass().getName() + ")");
		}
		return any;
	}

	/** At application load: the specs' plugins are ours, so new industries draw the image too, and the images are loaded. */
	public static void registerPlugins() {
		for (String id : new String[] { "farming", "aquaculture", "mining", "techmining", "refining",
				"lightindustry", "heavyindustry", "orbitalworks", "fuelprod",
				"patrolhq", "militarybase", "highcommand", "grounddefenses", "heavybatteries" }) {
			com.fs.starfarer.api.loading.IndustrySpecAPI spec = com.fs.starfarer.api.Global.getSettings().getIndustrySpec(id);
			if (spec == null) continue;
			for (String[] p : PLUGINS) {
				if (p[0].equals(spec.getPluginClass())) spec.setPluginClass(p[1]);
			}
		}
		// every station on vanilla's plugin, whatever its id (orbital station, battlestation, star fortress x 3 techs, station_base)
		for (com.fs.starfarer.api.loading.IndustrySpecAPI spec : com.fs.starfarer.api.Global.getSettings().getAllIndustrySpecs()) {
			if (spec != null && STATION_PLUGIN.equals(spec.getPluginClass())) spec.setPluginClass("threatinc.OccupiedOrbitalStation");
		}
		for (String name : IMAGES) {
			try {
				com.fs.starfarer.api.Global.getSettings().loadTexture(OCCUPIED_IMAGES + name + ".png");
			} catch (Throwable t) {
				ThreatIncConfig.log("Occupation: image not loaded " + name + ": " + t);
			}
		}
	}

	/** Whether the swarm's front on the industry's world has claimed it. */
	public static boolean isClaimed(Industry ind) {
		if (ind == null || ind.getMarket() == null) return false;
		GroundFront front = ThreatGroundFronts.getFront(ind.getMarket().getId());
		return occupies(front, ind.getMarket()) && claims(front).contains(ind.getId());
	}

	/** The image a producing industry draws: its dark-green copy while claimed (where one exists), vanilla's otherwise. */
	public static String image(Industry ind, String base) {
		if (base == null || !isClaimed(ind) || !base.startsWith(VANILLA_IMAGES)) return base;
		String name = base.substring(VANILLA_IMAGES.length());
		for (String n : IMAGES) {
			if ((n + ".png").equals(name)) return OCCUPIED_IMAGES + name;
		}
		return base;
	}

	public static boolean enabled() {
		return ThreatIncConfig.occupationEnabled();
	}

	/** Whether the front is the swarm's on a human world still in the economy: the only fronts that occupy. */
	public static boolean occupies(GroundFront front, MarketAPI market) {
		return enabled() && front != null && market != null && market.isInEconomy()
				&& ThreatGroundFronts.isThreatOwned(front) && !ThreatGroundFronts.isHiveTarget(market);
	}

	/** Whether the swarm holds every district: the fight on the ground is over until the defenders push. */
	public static boolean holdsAll(GroundFront front, MarketAPI market) {
		return occupies(front, market) && front.strataHeld >= Math.max(1, market.getSize());
	}

	/**
	 * Whether the colony screen shows the infestation card: never since 2026-10-27 (the
	 * user, Haven: "why is there a new military base saying threat infestation") - the
	 * marker is on each claimed industry ({@link #MARK}) and the figures are the Ground War
	 * condition's. False keeps {@link ThreatGroundFronts#syncSiegeState} removing any card
	 * a save still holds.
	 */
	public static boolean showsCard(MarketAPI market) {
		return false;
	}

	/** The front's claims, in claim order (older saves hold none). */
	public static List<String> claims(GroundFront front) {
		if (front.claims == null) front.claims = new ArrayList<String>();
		return front.claims;
	}

	/**
	 * The world's PRODUCERS the swarm claims first, in a fixed order (by id) so the clock
	 * takes the same next one from poll to poll (the user, Haven 2026-10-27: "they are
	 * infesting the battle station next???"): vanilla's industries (the "industry" tag:
	 * Mining, Farming, Refining, the yards, Fuel Production...) that make something; never
	 * a structure (ports, waystation, stations), never Population, never ours. What feeds
	 * the pool ({@link #share}).
	 */
	public static List<Industry> producers(MarketAPI market) {
		List<Industry> list = new ArrayList<Industry>();
		if (market == null) return list;
		List<Industry> key = ThreatGroundFronts.colonyKeyStructures(market);
		// a claimed producer stays one whatever its live supply reads (fix 1, hw304: vanilla had cleared the
		// supply of a consumed industry and every claim was dropped as "no longer claimable")
		GroundFront front = ThreatGroundFronts.getFront(market.getId());
		List<String> held = front != null && front.claims != null ? front.claims : new ArrayList<String>();
		for (Industry ind : market.getIndustries()) {
			if (ind == null || ind.getSpec() == null || ind.getId() == null) continue;
			if (key.contains(ind)) continue;
			if (ind.getId().startsWith("threatinc_")) continue;
			if (Industries.POPULATION.equals(ind.getId())) continue;
			if (!ind.isIndustry()) continue;
			// a producer under construction has no supply yet and is a producer still (fix 3, hw305: Tigra City's
			// Orbital Works building, "nothing left to claim" after one district, a strike for nothing)
			if (ind.getAllSupply().isEmpty() && !held.contains(ind.getId()) && !underConstruction(ind)) continue;
			list.add(ind);
		}
		sortById(list);
		return list;
	}
	/**
	 * The world's MILITARY structures, claimed after the producers and consumed last (the
	 * user, 2026-10-28: "lets say they are the most well protected"): the key structures a
	 * holding front wears ({@link ThreatGroundFronts#colonyKeyStructures} - Ground Defenses,
	 * Heavy Batteries, Patrol HQ, Military Base, High Command, the Lion's Guard), never the
	 * orbital station, by id. They feed nothing. None with occupationConsumeMilitary off.
	 */
	public static List<Industry> military(MarketAPI market) {
		List<Industry> list = new ArrayList<Industry>();
		if (market == null || !ThreatIncConfig.occupationConsume() || !ThreatIncConfig.occupationConsumeMilitary()) return list;
		Industry station = ThreatFrontlines.stationOf(market);
		for (Industry ind : ThreatGroundFronts.colonyKeyStructures(market)) {
			if (ind == null || ind.getId() == null || ind == station) continue;
			if (ind.getId().startsWith("threatinc_")) continue;
			list.add(ind);
		}
		// THE STATION AND THE SHIELD TOO (the user, 2026-12-14: "let them consume battlestations etc as well"): every
		// other structure that raises the world's ground defence (defenceBonus) - its orbital station, a Planetary Shield
		if (ThreatIncConfig.occupationConsumeDefences()) {
			for (Industry ind : market.getIndustries()) {
				if (ind == null || ind.getId() == null || ind.getSpec() == null || list.contains(ind)) continue;
				if (ind.getId().startsWith("threatinc_") || Industries.POPULATION.equals(ind.getId())) continue;
				// NO STATION IS EATEN (the user, 2026-12-15, Agiel: "maybe just turn off battle station consuming")
				if (!ThreatIncConfig.occupationConsumeStations()
						&& (ind == station || ind.getSpec().hasTag(Industries.TAG_STATION))) continue;
				if (ind != station && defenceBonus(ind) <= 0f) continue;
				// A STATION THAT CAN FIGHT IS NOT EATEN (the user, 2026-12-14: "battlestation cannot be consumed unless it is
				// disrupted/undergoing repairs. if it can fight no consumption"): claimable only while it is down. One
				// repaired while claimed leaves the list, and the tick drops its claim as no longer claimable
				if (ind == station && stationFights(ind)) continue;
				list.add(ind);
			}
		}
		sortById(list);
		return list;
	}

	/**
	 * Where the structure stands in the swarm's claim order (next), the highest first. MILITARY FIRST (the user,
	 * 2026-12-14: "they should prioritise military structures"): the structures that raise the world's ground defence,
	 * the most first (10 + defenceBonus); then any other military structure (isMilitary - the Lion's Guard HQ), 2;
	 * then the shipyards, Heavy Industry and Orbital Works, 1 (the user's "Yes" to yards next, occupationYardsNext) -
	 * what builds the navies; then everything else, 0. Within a rank the easiest to consume.
	 */
	public static float claimRank(Industry ind) {
		if (ind == null || ind.getId() == null) return 0f;
		float bonus = defenceBonus(ind);
		if (bonus > 0f) return 10f + bonus;
		if (isMilitary(ind.getId())) return 2f;
		if (ThreatIncConfig.occupationYardsNext() && (Industries.HEAVYINDUSTRY.equals(ind.getId())
				|| Industries.ORBITALWORKS.equals(ind.getId())
				|| ind instanceof com.fs.starfarer.api.impl.campaign.econ.impl.HeavyIndustry)) return 1f;
		return 0f;
	}

	/** Days of disruption a claimed station is kept at, at least (holdDown); the ground tick comes round well inside them. */
	protected static final float STATION_HELD_DAYS = 10f;

	/**
	 * A CLAIMED STATION STAYS DOWN (2026-12-14, the user: "there are gonna be some weird interactions where consumption
	 * starts while its disrupted and then it becomes undisrupted midway"): the swarm claims a station only while it
	 * cannot fight, and from the claim until the claim is released (a district retaken, the swarm gone) its disruption
	 * is kept at STATION_HELD_DAYS at least - its repairs do not finish under the troops eating it, so it never comes
	 * back to the fight half eaten. Released, the clock runs out by itself. Knob occupationHoldsStationDown; off, a
	 * station repaired mid-way drops its claim and what was eaten of it (the tick).
	 */
	protected static void holdDown(Industry station) {
		if (station == null || !ThreatIncConfig.occupationHoldsStationDown()) return;
		if (station.isBuilding() && !station.isUpgrading()) return; // still being built: nothing to repair
		if (station.getDisruptedDays() < STATION_HELD_DAYS) station.setDisrupted(STATION_HELD_DAYS, false);
	}

	/** Whether the orbital station can fight: functional - not disrupted (beaten and under repair, raided, bombed) and not still being built. */
	public static boolean stationFights(Industry station) {
		return station != null && station.isFunctional();
	}

	/**
	 * How much the structure raises its world's ground defence, as vanilla's own figure: the bonus in its multiplier on
	 * GROUND_DEFENSES_MOD (1 + bonus) - Heavy Batteries, a Star Fortress and a Planetary Shield 2, Ground Defenses and a
	 * Battlestation 1, an Orbital Station 0.5, High Command 0.3, Military Base 0.2, Patrol HQ 0.1. Read off vanilla's
	 * constants and not the live stat, which a disrupted or part-eaten structure has left; any other structure by the
	 * multiplier it holds on the stat now. 0 for one that raises nothing.
	 */
	public static float defenceBonus(Industry ind) {
		if (ind == null || ind.getSpec() == null || ind.getId() == null) return 0f;
		String id = ind.getId();
		if (Industries.POPULATION.equals(id) || id.startsWith("threatinc_")) return 0f;
		IndustrySpecAPI spec = spec(id);
		if (spec == null) spec = ind.getSpec();
		if (spec.hasTag(Industries.TAG_STATION)) {
			if (spec.hasTag(Industries.TAG_STARFORTRESS)) return com.fs.starfarer.api.impl.campaign.econ.impl.OrbitalStation.DEFENSE_BONUS_FORTRESS;
			if (spec.hasTag(Industries.TAG_BATTLESTATION)) return com.fs.starfarer.api.impl.campaign.econ.impl.OrbitalStation.DEFENSE_BONUS_BATTLESTATION;
			return com.fs.starfarer.api.impl.campaign.econ.impl.OrbitalStation.DEFENSE_BONUS_BASE;
		}
		if (ind instanceof com.fs.starfarer.api.impl.campaign.econ.impl.GroundDefenses) {
			return Industries.HEAVYBATTERIES.equals(id) ? com.fs.starfarer.api.impl.campaign.econ.impl.GroundDefenses.DEFENSE_BONUS_BATTERIES
					: com.fs.starfarer.api.impl.campaign.econ.impl.GroundDefenses.DEFENSE_BONUS_BASE;
		}
		if (ind instanceof com.fs.starfarer.api.impl.campaign.econ.impl.MilitaryBase) {
			if (Industries.PATROLHQ.equals(id)) return com.fs.starfarer.api.impl.campaign.econ.impl.MilitaryBase.DEFENSE_BONUS_PATROL;
			if (Industries.HIGHCOMMAND.equals(id)) return com.fs.starfarer.api.impl.campaign.econ.impl.MilitaryBase.DEFENSE_BONUS_COMMAND;
			return com.fs.starfarer.api.impl.campaign.econ.impl.MilitaryBase.DEFENSE_BONUS_MILITARY;
		}
		if (ind instanceof com.fs.starfarer.api.impl.campaign.econ.impl.PlanetaryShield) {
			return com.fs.starfarer.api.impl.campaign.econ.impl.PlanetaryShield.DEFENSE_BONUS;
		}
		// BaseIndustry.getModId is "ind_" + id
		if (!(ind instanceof BaseIndustry) || ind.getMarket() == null) return 0f;
		StatBonus stat = ind.getMarket().getStats().getDynamic().getMod(com.fs.starfarer.api.impl.campaign.ids.Stats.GROUND_DEFENSES_MOD);
		MutableStat.StatMod mod = stat != null ? stat.getMultBonus("ind_" + id) : null;
		return mod != null ? Math.max(0f, mod.value - 1f) : 0f;
	}
	/** The world's industries the swarm claims, in claim order: the producers, then the military. */
	public static List<Industry> claimable(MarketAPI market) {
		List<Industry> list = producers(market);
		list.addAll(military(market));
		return list;
	}
	protected static void sortById(List<Industry> list) {
		Collections.sort(list, new Comparator<Industry>() {
			public int compare(Industry a, Industry b) {
				return a.getId().compareTo(b.getId());
			}
		});
	}
	/**
	 * Vanilla's building flag of an industry, never the Occupied plugins' overridden isBuilding (fix 4, 2026-10-28:
	 * producers -> isBuilding -> consuming -> active -> producers recursed without end, the StackOverflowError
	 * swallowed by consuming's catch, and the game hung at a tick - hw306a, hw308b).
	 */
	public static boolean underConstruction(Industry ind) {
		if (ind instanceof OccupiedIndustry) return ((OccupiedIndustry) ind).underConstruction();
		return ind != null && ind.isBuilding();
	}
	/** Whether a strike has anything to eat on the world: something claimable, or consumption off (fix 3: no strike for nothing). */
	public static boolean worthEating(MarketAPI market) {
		return !ThreatIncConfig.occupationConsume() || market == null || !claimable(market).isEmpty();
	}
	/** The industry spec, null for an unknown id (vanilla throws). */
	public static com.fs.starfarer.api.loading.IndustrySpecAPI spec(String id) {
		if (id == null) return null;
		try {
			return Global.getSettings().getIndustrySpec(id);
		} catch (Throwable t) {
			return null;
		}
	}
	/** Whether the industry id is a military structure - vanilla's tactical-bombardment tag, an orbital station, a Planetary Shield (its grounddefenses tag) - by spec, a consumed one included. */
	public static boolean isMilitary(String id) {
		com.fs.starfarer.api.loading.IndustrySpecAPI spec = spec(id);
		return spec != null && (spec.hasTag(Industries.TAG_TACTICAL_BOMBARDMENT) || spec.hasTag(Industries.TAG_STATION)
				|| spec.hasTag(Industries.TAG_GROUNDDEFENSES));
	}
	/** The claimed industries still on the market, in claim order. */
	public static List<Industry> claimed(MarketAPI market, GroundFront front) {
		List<Industry> list = new ArrayList<Industry>();
		if (market == null || front == null) return list;
		for (String id : claims(front)) {
			Industry ind = market.getIndustry(id);
			if (ind != null) list.add(ind);
		}
		return list;
	}

	/**
	 * The next industry the swarm claims: GROUND DEFENCE FIRST, the most first (occupationDefenceFirst, below), then the EASIEST TO CONSUME first - the fewest days left to eat
	 * ({@link #consumeDaysLeftOf}; the user, 2026-10-31 afternoon: "they should prioritise easiest to
	 * consume first (as this gives them more swarm faster)"; before, the producers by id, then the
	 * military), the claim order of {@link #claimable} on a tie. One rebuilding from a retaken district
	 * is taken only {@code onTake}: a district taken resumes it from its eaten share ({@link #claim}),
	 * while the slot a consumed industry frees takes a standing one, so a retake stands until the swarm
	 * takes a district back (the user, Haven 2026-10-31 morning: the same tick's catch-up had claimed
	 * the Military Base straight back). Null with nothing to claim.
	 */
	public static Industry next(MarketAPI market, GroundFront front, boolean onTake) {
		if (market == null || front == null) return null;
		List<String> claims = claims(front);
		// MILITARY FIRST (the user, 2026-12-14: "priority order now defence buildings that increase ground defence
		// score in order of how much they increase", then "they should prioritise military structures"): by claimRank -
		// the ground defences, the most first, the other military, the shipyards, the rest - within a rank the
		// easiest to consume as before
		boolean defenceFirst = ThreatIncConfig.occupationDefenceFirst();
		Industry pick = null;
		float pickLeft = 0f, pickBonus = 0f;
		for (Industry ind : claimable(market)) {
			if (claims.contains(ind.getId())) continue;
			if (!onTake && (rebuilding(ind) || firstBuild(ind))) continue; // neither stands yet
			float left = consumeDaysLeftOf(ind);
			float bonus = defenceFirst ? claimRank(ind) : 0f;
			if (pick == null || bonus > pickBonus + 0.001f || (bonus > pickBonus - 0.001f && left < pickLeft - 0.01f)) {
				pick = ind;
				pickLeft = left;
				pickBonus = bonus;
			}
		}
		return pick;
	}

	/** {@link #next} for a freed slot: never one rebuilding. */
	public static Industry next(MarketAPI market, GroundFront front) {
		return next(market, front, false);
	}

	/** The swarm's next claim as a district taken would make it ({@link #next} on take) - the fronts table's Target; null off an occupation. */
	public static Industry nextClaim(MarketAPI market, GroundFront front) {
		if (!occupies(front, market)) return null;
		return next(market, front, true);
	}

	/** Days the swarm would still need to eat the industry: its consume time less what it has eaten, consuming or rebuilding ({@link #eatenShare}). */
	public static float consumeDaysLeftOf(Industry ind) {
		return consumeTime(ind) * (1f - Math.max(eatenShare(ind), unbuiltShare(ind))) / eatSpeedOf(ind);
	}

	/** Whether the structure is being built for the first time: vanilla's build running, neither an upgrade nor a rebuild from the eaten share. */
	public static boolean firstBuild(Industry ind) {
		return ind instanceof BaseIndustry && ind.getMarket() != null && underConstruction(ind) && !rebuilding(ind) && !ind.isUpgrading();
	}

	/** The share of a first build still to go, 0-1; 0 for anything else. Apart from {@link #eatenShare}, which the shut-down refund reads. */
	public static float unbuiltShare(Industry ind) {
		if (!firstBuild(ind)) return 0f;
		return Math.max(0f, Math.min(1f, 1f - ((BaseIndustry) ind).getBuildProgress() / Math.max(1f, ind.getBuildTime())));
	}

	/**
	 * A claim an older jar made on a first build, the build left running beside the consumption (the user's save,
	 * Chicomoztoc 2026-12-16): the build stops and the clock takes the unbuilt share, as {@link #claim} does now.
	 * The claim and its clock are lifted for the moment of the call - the plugins refuse cancelUpgrade while held.
	 */
	protected static boolean haltClaimedBuilds(GroundFront front, MarketAPI market) {
		boolean any = false;
		List<String> claims = claims(front);
		for (int i = 0; i < claims.size(); i++) {
			String id = claims.get(i);
			Industry ind = market.getIndustry(id);
			if (!firstBuild(ind)) continue;
			float share = Math.max(unbuiltShare(ind), eatenShare(ind));
			claims.remove(i);
			consumeDays(front).remove(id);
			((BaseIndustry) ind).cancelUpgrade();
			claims.add(i, id);
			if (share > 0f) consumeDays(front).put(id, share * consumeTime(ind));
			BaseIndustry.buildNextInQueue(market);
			any = true;
			ThreatIncConfig.log("Occupation: " + market.getName() + " stops building " + ind.getCurrentName()
					+ " under the swarm (" + Math.round(share * 100f) + "% eaten)");
		}
		return any;
	}

	/** The share of the industry the swarm has eaten, 0-1: its clock's while consumed, what is still to rebuild while rebuilding, else 0. */
	public static float eatenShare(Industry ind) {
		if (ind == null || ind.getMarket() == null) return 0f;
		GroundFront front = ThreatGroundFronts.getFront(ind.getMarket().getId());
		Float days = front != null && front.consumeDays != null ? front.consumeDays.get(ind.getId()) : null;
		if (days != null && days > 0f) return Math.max(0f, Math.min(1f, days / consumeTime(ind)));
		if (rebuilding(ind) && ind instanceof BaseIndustry) {
			float time = Math.max(1f, ind.getBuildTime());
			return Math.max(0f, Math.min(1f, 1f - ((BaseIndustry) ind).getBuildProgress() / time));
		}
		return 0f;
	}

	/**
	 * THE DEFENDERS' PICK - the claim the world takes back when its defenders retake a district (the
	 * user, 2026-10-31 afternoon: "humans should prioritise military buildings, whichever will be lost
	 * soonest"): a military claim before a producer, within each the fewest days from being consumed
	 * ({@link #consumeDaysLeftOf}), the newest claim on a tie. Null with no claim standing.
	 */
	public static Industry nextRelease(GroundFront front, MarketAPI market) {
		if (front == null || market == null || !occupies(front, market)) return null;
		List<String> claims = claims(front);
		Industry pick = null;
		boolean pickMil = false;
		float pickLeft = 0f;
		for (int i = claims.size() - 1; i >= 0; i--) {
			Industry ind = market.getIndustry(claims.get(i));
			if (ind == null) continue;
			boolean mil = isMilitary(ind.getId());
			float left = consumeDaysLeftOf(ind);
			if (pick == null || (mil && !pickMil) || (mil == pickMil && left < pickLeft - 0.01f)) {
				pick = ind;
				pickMil = mil;
				pickLeft = left;
			}
		}
		return pick;
	}

	/**
	 * Whether a claimable industry stands unclaimed on the world, rebuilding or not - what keeps the
	 * swarm on it ({@link #liftOff}): {@link #next} waits a rebuild out, so reading its null as "nothing
	 * left to claim" lifted Haven's 3,559 strata off the world the tick the garrison retook a district and
	 * the Military Base, the last one standing, went to rebuilding (the user, 2026-10-31: "suddenly threat
	 * are gone ... there were 3k of them!").
	 */
	public static boolean anyToClaim(MarketAPI market, GroundFront front) {
		if (market == null || front == null) return false;
		List<String> claims = claims(front);
		for (Industry ind : claimable(market)) {
			if (!claims.contains(ind.getId())) return true;
		}
		return false;
	}

	/**
	 * One tick of the front ({@link ThreatGroundFronts}'s tick, after the attrition):
	 * a district held is an industry claimed, no more and no fewer (a claim a district, #trim), the eaten output grows
	 * the pool at a hive's rate and the swarm shifts it between the ground and the orbit (#shift); vanilla's
	 * deciv is held off.
	 */
	protected static void tick(GroundFront front, MarketAPI market, float elapsedDays) {
		// ONE FIGURE (the user, 2026-12-09, Ilm - 280 troops bombed off a day and the front never fell, refilled
		// from a reserve the board never showed: "why is there invisible strata and why wouldnt all strata be
		// troops anyway"): the landing keeps no reserve. What it eats, absorbs or re-embarks stands on the front
		// as troops; a reserve an older jar saved is folded into the front here. budRising alone is left - the
		// troops lifted off the front on their way up to a swarm.
		if (front.budPool > 0f) {
			ThreatIncConfig.log("Occupation: " + market.getName() + " folds its reserve of " + (int) front.budPool
					+ " into the front (" + (int) front.marines + " stood)");
			front.marines += front.budPool;
			front.budPool = 0f;
		}
		if (!occupies(front, market)) return;
		// DORMANT (the user, 2026-12-16, on a landing gone to ground: "they should start rebuilding as the swarm
		// are essentially dormant"): it lets go of every industry, each rebuilding from its eaten share as one
		// retaken does, and eats, claims, buds and lifts off nothing until it comes up (wake)
		if (front.grounded) {
			if (front.claims != null && !front.claims.isEmpty()) {
				releaseAll(front, market);
				ThreatGroundFronts.reapply(front.marketId);
			}
			holdDeciv(market);
			return;
		}
		boolean changed = false;
		if (front.claims == null && front.strataHeld > 0) {
			// a front from before the occupation (the user's save, Arkoman 2026-10-27): the
			// industries its districts had seized and pinned are its claims from the start,
			// and their pins are lifted - a claimed industry runs for the swarm
			List<String> seeded = claims(front);
			for (Industry ind : ThreatGroundFronts.seizedIndustries(market)) {
				seeded.add(ind.getId());
				if (ind.isDisrupted()) ind.setDisrupted(0f);
			}
			changed = true;
			ThreatIncConfig.log("Occupation: " + market.getName() + " starts with " + seeded.size()
					+ " industries claimed from the " + front.strataHeld + " districts held");
		}
		List<String> claims = claims(front);
		// claims of industries gone from the market (shut down, raided away), or that
		// the rule no longer claims (a station claimed by an older jar), are dropped
		List<String> allowed = new ArrayList<String>();
		for (Industry ind : claimable(market)) allowed.add(ind.getId());
		for (Iterator<String> it = claims.iterator(); it.hasNext();) {
			if (!allowed.contains(it.next())) {
				it.remove();
				changed = true;
			}
		}
		// a station back in the fight is whole again: what was eaten of it while it was down is forgotten - and at once
		// with stations off the menu (the claim an older jar made went above; its repair clock runs out by itself)
		Industry station = ThreatFrontlines.stationOf(market);
		if (station != null && front.consumeDays != null
				&& (stationFights(station) || !ThreatIncConfig.occupationConsumeStations())) front.consumeDays.remove(station.getId());
		// and one the swarm has claimed stays down: no repair ends under the troops eating it
		if (station != null && claims.contains(station.getId())) holdDown(station);
		// A CLAIM MOVES WITH A DISTRICT (the user, 2026-10-31 afternoon: "a district taken either side
		// gives either side a claim to one industry"): a district taken claims one (onDistrictTaken), a
		// district retaken releases one (release, from loseStratum), a consumed industry's slot takes the
		// next (consumeIndustry) - never a tick's catch-up, which re-claimed what a retake had just freed
		// (Haven, 2026-10-31 morning); and never more claims than districts held
		if (trim(front, market)) changed = true;
		if (haltClaimedBuilds(front, market)) changed = true;
		// A VACANT SLOT (the user, Hadria 2026-12-05: Farming sold while claimed, Ground Defenses
		// built after, and the swarm sat on the world neither eating nor lifting off): a claim whose
		// industry left the market, or a district held with nothing to claim when it was taken, takes
		// the next STANDING industry - never one rebuilding from a retake (next skips those). A retake
		// releases a claim only when the districts left cannot cover it (release), so claims == districts
		// held then and nothing bounces back
		int fill = 64;
		while (claims(front).size() < front.strataHeld && fill-- > 0 && claimOne(front, market, false)) changed = true;
		// CONSUMPTION (the user, 2026-10-28): the oldest claims, as many as districts held, are eaten over
		// their build time and removed; with nothing left to claim the swarm lifts off (section 7)
		if (consume(front, market, elapsedDays)) changed = true;
		if (liftOff(front, market)) return;
		if (holdsAll(front, market)) {
			// nothing left to take: the landing stands, and never spends itself pushing
			front.stance = ThreatGroundFronts.STANCE_ENTRENCH;
			front.pushProgress = Math.min(front.pushProgress, 0f);
		}
		// a claimed industry draws its green image only on our plugin
		if (ensurePlugins(market, claims)) changed = true;
		if (changed) ThreatGroundFronts.reapply(front.marketId);
		holdDeciv(market);
		// THE HIVE POOL (section 6): the eaten output grows the pool at a hive's rate, to the
		// cap; the swarm shifts it between the ground and the orbit over time
		// (under consumption growthPerDay is the stream's rate, already paid by consume above)
		float grow = ThreatIncConfig.occupationConsume() ? 0f : growthPerDay(front) * elapsedDays;
		if (grow > 0f) front.marines += Math.min(grow, Math.max(0f, cap(market) - held(front, market)));
		shift(front, market, elapsedDays);
	}

	/** A landing up from the ground (ThreatGroundFronts.tickGround) claims an industry for each district it still holds, as a district taken does: one rebuilding resumes from what is still eaten of it. */
	protected static void wake(GroundFront front, MarketAPI market) {
		if (!occupies(front, market)) return;
		int fill = 64;
		boolean any = false;
		while (fill-- > 0 && claimOne(front, market, true)) any = true;
		if (any) ThreatGroundFronts.reapply(front.marketId);
	}

	/**
	 * One claim: a district taken ({@code onTake}: a rebuilding industry resumes) or a consumed
	 * industry's slot freed (a standing one only), never above the districts held; whether anything
	 * was claimed.
	 */
	protected static boolean claimOne(GroundFront front, MarketAPI market, boolean onTake) {
		if (claims(front).size() >= front.strataHeld) return false;
		Industry nxt = next(market, front, onTake);
		if (nxt == null) return false;
		claim(front, market, nxt);
		return true;
	}

	/**
	 * The swarm claims the industry: on its list, "Industry Claimed". One rebuilding from a retaken
	 * district RESUMES from its eaten share (the user, 2026-10-31 afternoon: "or resuming consuming if it
	 * was rebuilding"): the rebuild mark is lifted and vanilla's build ended first (cancelUpgrade -
	 * building off, progress 0 - past the plugins' refusal, since nothing holds the card at that moment),
	 * then its clock is set to what was eaten.
	 *
	 * <p>A FIRST BUILD IS CLAIMED THE SAME WAY (2026-12-16, the user's Chicomoztoc: a Heavy Industry claimed while
	 * building, "Building: 2 days left" on the green card with the consumption running unseen beside it): the build
	 * stops, what was not built yet counts as eaten, and a release rebuilds it from there.
	 */
	protected static void claim(GroundFront front, MarketAPI market, Industry ind) {
		float eaten = 0f;
		if (rebuilding(ind)) {
			eaten = eatenShare(ind);
			rebuildingIds(market, false).remove(ind.getId());
			if (ind instanceof BaseIndustry) ((BaseIndustry) ind).cancelUpgrade();
		} else if (firstBuild(ind)) {
			eaten = unbuiltShare(ind);
			((BaseIndustry) ind).cancelUpgrade();
			BaseIndustry.buildNextInQueue(market); // vanilla starts the next only when a build finishes
		}
		claims(front).add(ind.getId());
		if (ind.getSpec() != null && ind.getSpec().hasTag(Industries.TAG_STATION)) holdDown(ind);
		if (eaten > 0f) consumeDays(front).put(ind.getId(), eaten * consumeTime(ind));
		announceClaim(front, market, ind, eaten);
	}

	/**
	 * Never more claims than districts held ({@link ThreatGroundFronts#loseStratum} and the tick; the user,
	 * Arkoman 2026-10-30, one district held and Mining, Orbital Works and Ground Defenses all green from
	 * the old 30-day claim clock: "the district was taken back only mining should be consuming"): the
	 * defenders' pick goes first ({@link #nextRelease}), each rebuilt from its eaten share; a front holding no
	 * district holds no industry (Arkoman 2026-10-28 evening, "regained 5/5 but now mining is still
	 * green"). True when anything was released.
	 */
	protected static boolean trim(GroundFront front, MarketAPI market) {
		if (!occupies(front, market)) return false;
		boolean any = false;
		int guard = 64;
		while (claims(front).size() > Math.max(0, front.strataHeld) && guard-- > 0) {
			List<String> claims = claims(front);
			Industry pick = nextRelease(front, market);
			String id = pick != null ? pick.getId() : claims.get(claims.size() - 1);
			releaseClaim(front, market, id);
			any = true;
		}
		return any;
	}

	/** A district taken claims one industry on the spot ({@link ThreatGroundFronts#takeStratum}; a rebuilding one resumes); the reapply follows there. */
	protected static void onDistrictTaken(GroundFront front, MarketAPI market) {
		if (!occupies(front, market)) return;
		claimOne(front, market, true);
	}

	/**
	 * A district retaken releases one claim, when the districts left hold fewer than the claims (the user,
	 * 2026-12-05; with room to spare the swarm keeps every industry) - the defenders' pick ({@link #nextRelease}; from
	 * {@link ThreatGroundFronts#loseStratum}), rebuilt from its eaten share. Restored 2026-10-31
	 * afternoon (the user, after the same afternoon's trim-only reading: "it kind of makes sense they
	 * would try take back the military base first rather than 5 other random districts").
	 */
	protected static void release(GroundFront front, MarketAPI market) {
		if (!occupies(front, market)) return;
		List<String> claims = claims(front);
		if (claims.isEmpty()) return;
		// THE SWARM KEEPS WHAT ITS DISTRICTS STILL COVER (the user, 2026-12-05: "if a district is retaken but
		// the swarm still have capacity to hold the industry they keep it ... the target for the humans would
		// just be district"): read before the count drops, so a claim is released only when the districts
		// left would hold fewer than the claims
		if (claims.size() < front.strataHeld) return;
		Industry pick = nextRelease(front, market);
		releaseClaim(front, market, pick != null ? pick.getId() : claims.get(claims.size() - 1));
	}

	/**
	 * What the world's next district retaken reclaims ({@link #release}): null while the districts the
	 * swarm would have left still cover every claim - the district itself is the objective then.
	 */
	public static Industry nextReclaim(GroundFront front, MarketAPI market) {
		if (front == null || market == null || !occupies(front, market)) return null;
		if (claims(front).size() < front.strataHeld) return null;
		return nextRelease(front, market);
	}


	/** The last district is the swarm's: the world is occupied, not taken ({@link ThreatGroundFronts#colonyGroundVictory}). */
	protected static void occupy(GroundFront front, MarketAPI market) {
		front.pushProgress = 0f;
		front.stance = ThreatGroundFronts.STANCE_ENTRENCH;
		front.consolidateDaysLeft = 0f;
		holdDeciv(market);
		if (!front.occupiedAnnounced) {
			front.occupiedAnnounced = true;
			ThreatNotice.titled("World Occupied").bad().between(market, false).icon(market.getFaction())
					.line("The swarm holds every district of %s.", ThreatNotice.market(market))
					.line("The world remains %s's.", ThreatNotice.faction(market.getFaction()))
					.send();
		}
		ThreatIncConfig.log("Occupation: the swarm holds every district of " + market.getName()
				+ " (" + claims(front).size() + " industries claimed, " + (int) front.marines + " troops)");
		ThreatGroundFronts.reapply(front.marketId);
	}

	/**
	 * The landing is gone while the world stands - bombarded out, ground down, spent, withdrawn: every claim left is
	 * released, each rebuilt from its eaten share as a district retaken does ({@link #releaseClaim}); so is every claim
	 * of a landing gone to ground, which keeps its front ({@link #tick}). Before 2026-12-16
	 * the clocks went with the front and a half-eaten industry stood whole again at once (the user, Herzog). Called
	 * before the front comes off the map ({@link ThreatGroundFronts#remove}).
	 */
	protected static void releaseAll(GroundFront front, MarketAPI market) {
		if (!occupies(front, market) || front.claims == null) return;
		for (String id : new ArrayList<String>(front.claims)) releaseClaim(front, market, id);
	}

	/** The claim is released: off the list, rebuilt from its eaten share (log only, no notice); the reapply is the caller's. */
	protected static void releaseClaim(GroundFront front, MarketAPI market, String id) {
		List<String> claims = claims(front);
		claims.remove(id);
		Float eatenDays = consumeDays(front).remove(id);
		Industry ind = market.getIndustry(id);
		String name = ind != null ? ind.getCurrentName() : id;
		ThreatGroundWarCondition.dropCuts(ind); // its outputs come back with the claim (the x0 sat on hidden entries)
		String rebuild = null;
		if (ind != null && eatenDays != null && eatenDays > 0f && ind instanceof BaseIndustry && !underConstruction(ind)) {
			float share = Math.max(0f, Math.min(1f, eatenDays / consumeTime(ind)));
			ind.startBuilding();
			((BaseIndustry) ind).setBuildProgress(Math.max(0f, ind.getBuildTime() * (1f - share)));
			List<String> rb = rebuildingIds(market, true);
			if (!rb.contains(id)) rb.add(id); // "Rebuilding" on the card, the effect scaling up with it (standing)
			rebuild = Math.round(share * 100f) + "% eaten, " + (int) Math.ceil(ind.getBuildTime() * share) + " days to rebuild";
		}
		// no notice: per-industry claim/consume/reclaim notices were spam (the user, 2026-12-09); the colony card shows it
		ThreatIncConfig.log("Occupation: " + market.getName() + " reclaims " + name
				+ ", " + claims.size() + " still claimed" + (rebuild != null ? " (rebuilding from " + rebuild + ")" : ""));
		// the front's reapply follows in loseStratum
	}

	protected static void announceClaim(GroundFront front, MarketAPI market, Industry ind, float eaten) {
		// log only: no per-industry notice (the user, 2026-12-09, "too much spam")
		ThreatIncConfig.log("Occupation: the swarm claims " + ind.getCurrentName() + " on "
				+ market.getName() + " (" + claims(front).size() + " claimed"
				+ (eaten > 0f ? ", resumed at " + Math.round(eaten * 100f) + "% eaten" : "") + ")");
	}

	// ------------------------------------------------------------------
	// CONSUMPTION (the user, 2026-10-28, docs/occupation.md 7): "the threat actually full
	// consume each industry which results in it being destroyed/removed ... once the
	// industry is consumed they no longer generate troops from it and if a world has no
	// industries left they lift off and find another"; military last, no lump reward, as
	// many at once as districts held, the owner's builder restores the world.
	// ------------------------------------------------------------------
	/** Market memory: the industry ids the swarm has consumed here that the owner has not rebuilt (ThreatCoreBuild.restoreStep). */
	public static final String CONSUMED_KEY = "$threatinc_consumed";
	/** Market memory (expires, occupationGuttedDays): the swarm lifted off with nothing left to eat - no strike targets the world, vanilla's deciv is held off. */
	public static final String GUTTED_KEY = "$threatinc_gutted";
	/** The industries the swarm has consumed on the world and the owner has not rebuilt; the live list when create, else possibly a copy. */
	@SuppressWarnings("unchecked")
	public static List<String> consumed(MarketAPI market, boolean create) {
		if (market == null) return new ArrayList<String>();
		MemoryAPI mem = market.getMemoryWithoutUpdate();
		Object val = mem.get(CONSUMED_KEY);
		if (val instanceof List) return (List<String>) val;
		List<String> list = new ArrayList<String>();
		if (create) mem.set(CONSUMED_KEY, list);
		return list;
	}
	/**
	 * The structure of the id's upgrade chain that stands on the world - above it ({@code up}: Orbital Works for
	 * Heavy Industry, Military Base or High Command for a Patrol HQ, Heavy Batteries for Ground Defenses) or below
	 * it - never the id itself; null with none.
	 */
	public static Industry chainMate(MarketAPI market, String id, boolean up) {
		com.fs.starfarer.api.loading.IndustrySpecAPI s = spec(id);
		for (int i = 0; s != null && i < 6; i++) {
			String next = up ? s.getUpgrade() : s.getDowngrade();
			if (next == null || market == null) return null;
			Industry ind = market.getIndustry(next);
			if (ind != null) return ind;
			s = spec(next);
		}
		return null;
	}
	/** Market memory: what the consumed industries had installed, by industry id - {@link #keepItems} and {@link #reinstallItems}. */
	public static final String ITEMS_KEY = "$threatinc_consumedItems";
	@SuppressWarnings("unchecked")
	protected static Map<String, Map<String, Object>> keptItems(MarketAPI market, boolean create) {
		MemoryAPI mem = market.getMemoryWithoutUpdate();
		Object val = mem.get(ITEMS_KEY);
		if (val instanceof Map) return (Map<String, Map<String, Object>>) val;
		Map<String, Map<String, Object>> map = new HashMap<String, Map<String, Object>>();
		if (create) mem.set(ITEMS_KEY, map);
		return map;
	}
	/**
	 * The owner keeps what the eaten industry had installed (the user, 2026-12-07: "i would prefer it if they
	 * still had them and can reinstall if the given structure is rebuilt"): its AI core, special item and
	 * improvement are kept on the world for {@link #reinstallItems}. A later consumption of the same id adds to
	 * what is kept, never erases it.
	 */
	protected static void keepItems(MarketAPI market, Industry ind) {
		String core = ind.getAICoreId();
		SpecialItemData item = ind.getSpecialItem();
		boolean improved = ind.isImproved();
		if (core == null && item == null && !improved) return;
		Map<String, Object> kept = keptItems(market, true).get(ind.getId());
		if (kept == null) {
			kept = new HashMap<String, Object>();
			keptItems(market, true).put(ind.getId(), kept);
		}
		if (core != null) kept.put("core", core);
		if (item != null) kept.put("item", new SpecialItemData(item.getId(), item.getData()));
		if (improved) kept.put("improved", Boolean.TRUE);
		ThreatIncConfig.log("Occupation: " + market.getName() + " keeps what " + ind.getCurrentName() + " had installed ("
				+ (core != null ? core + " " : "") + (item != null ? item.getId() + " " : "") + (improved ? "improved" : "")
				+ ") for its rebuild");
	}
	/**
	 * Every world's kept items go back on as the same structure (same id) stands again, built and not in the
	 * swarm's hands (ThreatGroundFronts.poll) - a Heavy Industry raised where Orbital Works was eaten waits for its
	 * upgrade; where the structure stands again as its own upgrade (a Heavy Industry eaten, Orbital Works there now:
	 * chainMate, 2026-12-15 - the old id is no longer restored beside it) the items go on that. The special item goes on only where it installs (its spec's params, as vanilla's install menu
	 * checks). A slot already filled keeps its own and the kept one waits. Player and NPC worlds alike.
	 */
	public static void reinstallItems() {
		for (MarketAPI market : Global.getSector().getEconomy().getMarketsCopy()) {
			if (market == null || !market.getMemoryWithoutUpdate().contains(ITEMS_KEY)) continue;
			Map<String, Map<String, Object>> kept = keptItems(market, false);
			if (occupies(ThreatGroundFronts.getFront(market.getId()), market)) continue; // still under the swarm
			boolean changed = false;
			for (String id : new ArrayList<String>(kept.keySet())) {
				Map<String, Object> k = kept.get(id);
				Industry ind = market.getIndustry(id);
				if (ind == null) ind = chainMate(market, id, true);
				if (k == null || k.isEmpty()) {
					kept.remove(id);
					continue;
				}
				if (ind == null || underConstruction(ind) || held(ind)) continue;
				StringBuilder put = new StringBuilder();
				Object core = k.get("core");
				if (core instanceof String && ind.getAICoreId() == null) {
					ind.setAICoreId((String) core);
					k.remove("core");
					put.append(core).append(' ');
				}
				Object item = k.get("item");
				if (item instanceof SpecialItemData && ind.getSpecialItem() == null && installsIn((SpecialItemData) item, ind)) {
					ind.setSpecialItem((SpecialItemData) item);
					k.remove("item");
					put.append(((SpecialItemData) item).getId()).append(' ');
				}
				if (Boolean.TRUE.equals(k.get("improved")) && !ind.isImproved()) {
					ind.setImproved(true);
					k.remove("improved");
					put.append("improved ");
				}
				if (k.isEmpty()) kept.remove(id);
				if (put.length() == 0) continue;
				changed = true;
				ThreatIncConfig.log("Occupation: " + market.getName() + " reinstalls " + put.toString().trim() + " on the rebuilt "
						+ ind.getCurrentName());
			}
			if (kept.isEmpty()) market.getMemoryWithoutUpdate().unset(ITEMS_KEY);
			if (changed) market.reapplyIndustries();
		}
	}
	/** Whether the special item installs in the industry: its spec's params name the industry's id. */
	protected static boolean installsIn(SpecialItemData item, Industry ind) {
		try {
			String params = Global.getSettings().getSpecialItemSpec(item.getId()).getParams();
			if (params == null) return false;
			for (String s : params.split(",")) {
				if (s.trim().equals(ind.getId())) return true;
			}
		} catch (Throwable t) {
			// an item from a mod no longer loaded
		}
		return false;
	}
	/** The front's consumption clocks by industry id (older saves hold none). */
	public static Map<String, Float> consumeDays(GroundFront front) {
		if (front.consumeDays == null) front.consumeDays = new HashMap<String, Float>();
		return front.consumeDays;
	}
	/** Days the swarm takes to consume the industry: its vanilla build time x occupationConsumeMult, a day at least. */
	public static float consumeTime(Industry ind) {
		float days = ind != null ? ind.getBuildTime() : 0f;
		return Math.max(1f, days * Math.max(0.01f, ThreatIncConfig.occupationConsumeMult()));
	}
	/**
	 * EATING SPEED (the user, 2026-12-09: "number of troops and size of colony. 1 threat troop on a size 8
	 * colony should take an absolute eturnity to consume an industry"; "No cap"): the share of the vanilla
	 * pace the landing eats at - its troops on the ground over occupationEatTroopsPerSize x the world's size,
	 * uncapped. The consume clocks ({@link #consumeDays}) count days of work at pace 1, so an industry's
	 * consume time and what it pays in all ({@link #lump}) are what they were; the days it really takes are
	 * its time / this. 1 with the knob at 0.
	 */
	public static float eatSpeed(GroundFront front, MarketAPI market) {
		float per = ThreatIncConfig.occupationEatTroopsPerSize();
		if (per <= 0f) return 1f;
		if (front == null || market == null) return 0f;
		return Math.max(0f, front.marines) / (per * Math.max(1, market.getSize()));
	}
	/** {@link #eatSpeed} for the industry's world, never under a figure that leaves a days-left readable. */
	protected static float eatSpeedOf(Industry ind) {
		MarketAPI market = ind != null ? ind.getMarket() : null;
		GroundFront front = market != null ? ThreatGroundFronts.getFront(market.getId()) : null;
		return Math.max(0.0001f, front != null ? eatSpeed(front, market) : 1f);
	}
	/**
	 * The claims being consumed now: the oldest, as many as districts held (the user: "the
	 * number of districts held is the number of industries they can consume in parallel").
	 * The producers take the slots first; the military claims fill the slots they leave free
	 * (the user, 2026-10-28 evening, Haven - two producers chewing, a third district's slot
	 * idle over a claimed Ground Defenses: "military buildings arent actually getting
	 * consumed"). Before, a military claim waited until no producer stood at all.
	 */
	public static List<String> active(GroundFront front, MarketAPI market) {
		List<String> list = new ArrayList<String>();
		if (!ThreatIncConfig.occupationConsume() || !occupies(front, market) || front.strataHeld <= 0) return list;
		// ground defence first (next): the claims are eaten in the order they were made, the defences ahead
		if (ThreatIncConfig.occupationDefenceFirst()) {
			for (String id : claims(front)) {
				if (list.size() >= front.strataHeld) break;
				if (market.getIndustry(id) != null) list.add(id);
			}
			return list;
		}
		for (String id : claims(front)) {
			if (list.size() >= front.strataHeld) break;
			if (market.getIndustry(id) == null || isMilitary(id)) continue;
			list.add(id);
		}
		for (String id : claims(front)) {
			if (list.size() >= front.strataHeld) break;
			if (market.getIndustry(id) == null || !isMilitary(id) || list.contains(id)) continue;
			list.add(id);
		}
		return list;
	}
	/** Whether the swarm is consuming the industry now: its card draws vanilla's build bar as the consumption (the Occupied plugins). */
	public static boolean consuming(Industry ind) {
		try {
			if (ind == null || ind.getMarket() == null || !ThreatIncConfig.occupationConsume()) return false;
			if (Global.getSector() == null) return false;
			GroundFront front = ThreatGroundFronts.getFront(ind.getMarket().getId());
			if (front == null || !occupies(front, ind.getMarket())) return false;
			Float days = front.consumeDays != null ? front.consumeDays.get(ind.getId()) : null;
			if (days != null && days > 0f) return true;
			return active(front, ind.getMarket()).contains(ind.getId());
		} catch (StackOverflowError e) {
			throw e; // fix 4: never swallowed - it was the hang
		} catch (RuntimeException e) {
			return false;
		}
	}
	/** How far consumed the industry is, 0-1. */
	public static float consumeProgress(Industry ind) {
		if (ind == null || ind.getMarket() == null) return 0f;
		GroundFront front = ThreatGroundFronts.getFront(ind.getMarket().getId());
		if (front == null || front.consumeDays == null) return 0f;
		Float days = front.consumeDays.get(ind.getId());
		if (days == null) return 0f;
		return Math.max(0f, Math.min(1f, days / consumeTime(ind)));
	}
	/** Days until the industry is consumed. */
	public static int consumeDaysLeft(Industry ind) {
		return (int) Math.min(99999f, Math.ceil(Math.max(0f, consumeTime(ind) * (1f - consumeProgress(ind)) / eatSpeedOf(ind))));
	}
	/** The card's bar text while consumed, on vanilla's "Building: N days left" shape. */
	public static String consumeText(Industry ind) {
		int d = consumeDaysLeft(ind);
		return "Consumed: " + d + (d == 1 ? " day" : " days") + " left";
	}
	/** The card's days text while consumed. */
	public static String consumeDaysText(Industry ind) {
		int d = consumeDaysLeft(ind);
		return d + (d == 1 ? " day" : " days");
	}

	// ------------------------------------------------------------------
	// THE EFFECT SCALES WITH WHAT STANDS (the user, 2026-10-28 evening: "it doesn't make sense for a
	// partially consumed building to give full effect but then when swarm are fought off it goes back
	// to building state and loses its effect"; chose "scales with what stands", and "relabel to
	// rebuilding also"). Vanilla's own shape: a shortage scales a structure's bonus by the share of
	// demand met (BaseIndustry.getDeficitMult); here the bonus scales by what stands of the structure -
	// 1 - the eaten share while the swarm consumes it, the rebuild's progress while it rebuilds. The
	// rebuild (release's vanilla build from the eaten share) is marked on the market, reads as
	// vanilla's "upgrading" (functional, no Building label) and its bar says "Rebuilding: N days left".
	// ------------------------------------------------------------------

	/** Market memory: the industry ids rebuilding what the swarm ate of them (release); the mark lapses when the build is over. */
	public static final String REBUILDING_KEY = "$threatinc_rebuilding";

	@SuppressWarnings("unchecked")
	public static List<String> rebuildingIds(MarketAPI market, boolean create) {
		if (market == null) return new ArrayList<String>();
		MemoryAPI mem = market.getMemoryWithoutUpdate();
		Object val = mem.get(REBUILDING_KEY);
		if (val instanceof List) return (List<String>) val;
		List<String> list = new ArrayList<String>();
		if (create) mem.set(REBUILDING_KEY, list);
		return list;
	}

	/** Whether the industry is rebuilding what the swarm ate of it: marked by release and still under vanilla's build (never the Occupied plugins' isBuilding). */
	public static boolean rebuilding(Industry ind) {
		try {
			if (ind == null || ind.getMarket() == null || ind.getId() == null) return false;
			List<String> ids = rebuildingIds(ind.getMarket(), false);
			if (!ids.contains(ind.getId())) return false;
			if (!underConstruction(ind)) {
				ids.remove(ind.getId()); // built, or cancelled: the mark lapses
				return false;
			}
			return true;
		} catch (StackOverflowError e) {
			throw e;
		} catch (RuntimeException e) {
			return false;
		}
	}

	/** What stands of the structure, 0-1: 1 - the eaten share while consumed, the rebuild's progress while rebuilding, 1 otherwise. */
	public static float standing(Industry ind) {
		if (ind == null) return 1f;
		if (rebuilding(ind) && ind instanceof BaseIndustry) {
			float time = Math.max(1f, ind.getBuildTime());
			return Math.max(0f, Math.min(1f, ((BaseIndustry) ind).getBuildProgress() / time));
		}
		if (consuming(ind)) return Math.max(0f, 1f - consumeProgress(ind));
		return 1f;
	}

	/** Days until the rebuild is done. */
	public static int rebuildDaysLeft(Industry ind) {
		if (!(ind instanceof BaseIndustry)) return 0;
		return (int) Math.ceil(Math.max(0f, ind.getBuildTime() - ((BaseIndustry) ind).getBuildProgress()));
	}

	/** The card's bar text while rebuilding, on vanilla's "Building: N days left" shape. */
	public static String rebuildText(Industry ind) {
		int d = Math.max(1, rebuildDaysLeft(ind));
		return "Rebuilding: " + d + (d == 1 ? " day" : " days") + " left";
	}

	// ------------------------------------------------------------------
	// NO "CANCEL UPGRADE" ON A HELD CARD (the user, 2026-10-29: "the upgrading bug is unfortunately a
	// dealbreaker, that button cannot be available"). Vanilla's industry popup (marketinfo.b) offers
	// "Cancel upgrade..." when the industry reports upgrading AND its spec names an upgrade; pressing
	// it refunds the upgrade's cost x industryRefundFraction, then cancelUpgrade() - which, rebuilding,
	// stood the structure up whole, and, consumed, paid the refund again at every press. The plugins'
	// getSpec hands the game a spec that names no upgrade while the swarm holds the structure
	// (consuming) or it rebuilds from the eaten share, so the button is never built; and they refuse
	// cancelUpgrade in those states.
	// ------------------------------------------------------------------

	/** Whether the structure is in the swarm's hands on its card: consumed, or rebuilding from the eaten share. */
	public static boolean held(Industry ind) {
		return ind != null && (consuming(ind) || rebuilding(ind));
	}

	/** The plugins' spec: vanilla's, naming no upgrade while the structure is held (no "Cancel upgrade" on the popup). */
	public static IndustrySpecAPI heldSpec(Industry ind, IndustrySpecAPI real) {
		if (real == null || ind == null) return real;
		if (real instanceof HeldSpec) return real;
		return new HeldSpec(ind, real);
	}

	/** Vanilla's spec, every call passed through, but getUpgrade is null while the industry is held. */
	public static final class HeldSpec implements IndustrySpecAPI {
		private final Industry ind;
		private final IndustrySpecAPI real;
		HeldSpec(Industry ind, IndustrySpecAPI real) { this.ind = ind; this.real = real; }
		public String getUpgrade() { return held(ind) ? null : real.getUpgrade(); }
		public String getId() { return real.getId(); }
		public void setId(String id) { real.setId(id); }
		public Industry getNewPluginInstance(MarketAPI market) { return real.getNewPluginInstance(market); }
		public String getPluginClass() { return real.getPluginClass(); }
		public void setPluginClass(String c) { real.setPluginClass(c); }
		public Set<String> getTags() { return real.getTags(); }
		public void addTag(String tag) { real.addTag(tag); }
		public boolean hasTag(String tag) { return real.hasTag(tag); }
		public String getName() { return real.getName(); }
		public String getDesc() { return real.getDesc(); }
		public void setDesc(String desc) { real.setDesc(desc); }
		public float getCost() { return real.getCost(); }
		public void setCost(float cost) { real.setCost(cost); }
		public float getBuildTime() { return real.getBuildTime(); }
		public void setBuildTime(float t) { real.setBuildTime(t); }
		public float getUpkeep() { return real.getUpkeep(); }
		public void setUpkeep(float u) { real.setUpkeep(u); }
		public float getIncome() { return real.getIncome(); }
		public void setIncome(float i) { real.setIncome(i); }
		public String getImageName() { return real.getImageName(); }
		public void setImageName(String n) { real.setImageName(n); }
		public void setName(String n) { real.setName(n); }
		public void setUpgrade(String u) { real.setUpgrade(u); }
		public String getDowngrade() { return real.getDowngrade(); }
		public void setDowngrade(String d) { real.setDowngrade(d); }
		public int getOrder() { return real.getOrder(); }
		public void setOrder(int o) { real.setOrder(o); }
		public Industry getDowngradePluginInstance(MarketAPI market) { return real.getDowngradePluginInstance(market); }
		public Industry getUpgradePluginInstance(MarketAPI market) { return real.getUpgradePluginInstance(market); }
		public String getData() { return real.getData(); }
		public void setData(String d) { real.setData(d); }
		public MarketCMD.RaidDangerLevel getDisruptDanger() { return real.getDisruptDanger(); }
		public void setDisruptDanger(MarketCMD.RaidDangerLevel d) { real.setDisruptDanger(d); }
		public ModSpecAPI getSourceMod() { return real.getSourceMod(); }
		@Override public boolean equals(Object o) { return o == this || real.equals(o instanceof HeldSpec ? ((HeldSpec) o).real : o); }
		@Override public int hashCode() { return real.hashCode(); }
		@Override public String toString() { return real.toString(); }
	}

	/**
	 * After vanilla's apply: the structure's multiplier on the stat (1 + bonus x shortage factor, as
	 * vanilla set it under modId) becomes 1 + (that - 1) x what stands, "(consumed by the swarm)" or
	 * "(rebuilding)" on the modifier line. Nothing while the structure is not functional (disrupted:
	 * vanilla has unapplied it) or stands whole.
	 */
	public static void scaleEffect(Industry ind, String statId, String modId) {
		if (ind == null || ind.getMarket() == null || statId == null || modId == null) return;
		float standing = standing(ind);
		if (standing >= 1f || !ind.isFunctional()) return;
		StatBonus stat = ind.getMarket().getStats().getDynamic().getMod(statId);
		if (stat == null) return;
		MutableStat.StatMod mod = stat.getMultBonus(modId);
		if (mod == null) return;
		float value = 1f + (mod.value - 1f) * standing;
		String why = rebuilding(ind) ? " (rebuilding)" : " (consumed by the swarm)";
		stat.modifyMult(modId, value, (mod.desc != null ? mod.desc : ind.getCurrentName()) + why);
	}
	/**
	 * One tick of the consumption: the active claims advance by the tick and pay the pool for what was
	 * eaten of them ({@link #lump} x the tick's share of the consume time - THE STREAM, the user,
	 * 2026-12-05: "the threat should gain troops iteratively while consuming, rather than lump sum, else
	 * player can cancel last second and they get nothing"); one at its time is eaten
	 * ({@link #consumeIndustry}). Whether any was (the market reapplies).
	 */
	protected static boolean consume(GroundFront front, MarketAPI market, float elapsedDays) {
		if (!ThreatIncConfig.occupationConsume() || elapsedDays <= 0f) return false;
		boolean any = false;
		Map<String, Float> clocks = consumeDays(front);
		for (String id : active(front, market)) {
			Industry ind = market.getIndustry(id);
			if (ind == null) continue;
			Float days = clocks.get(id);
			float before = days != null ? days : 0f;
			float time = consumeTime(ind);
			float now = before + elapsedDays * eatSpeed(front, market); // days of work at the landing's pace
			float slice = Math.min(now, time) - Math.min(before, time);
			if (slice > 0f) pay(front, market, lump(market, ind) * slice / time);
			if (now < time) {
				clocks.put(id, now);
				continue;
			}
			consumeIndustry(front, market, ind);
			any = true;
		}
		return any;
	}
	/** The industry is eaten: removed from the world, remembered for the owner's builder, claimed no more; its troops were paid as it was eaten ({@link #consume}). */
	protected static void consumeIndustry(GroundFront front, MarketAPI market, Industry ind) {
		String id = ind.getId(), name = ind.getCurrentName();
		List<String> gone = consumed(market, true);
		if (!gone.contains(id)) gone.add(id);
		keepItems(market, ind);
		claims(front).remove(id);
		consumeDays(front).remove(id);
		market.removeIndustry(id, null, false);
		int left = claimable(market).size();
		// log only: no per-industry notice (the user, 2026-12-09, "too much spam")
		ThreatIncConfig.log("Occupation: the swarm has consumed " + name + " on " + market.getName()
				+ " (" + gone.size() + " consumed, " + left + " left to claim; pool " + (int) front.budPool + ")");
		// the district's slot stays the swarm's: the next standing industry is claimed into it (never one
		// rebuilding from a retake - that waits for a district taken; the user, 2026-10-31 afternoon)
		claimOne(front, market, false);
	}
	/**
	 * THE LIFT-OFF (the user, 2026-10-28: "if a world has no industries left they lift off
	 * and find another"): ground held and nothing on the world left to claim or consume - an
	 * industry rebuilding from a retaken district still counts as left ({@link #anyToClaim}) -
	 * the troops and the pool re-embark as one swarm bound for the nearest hive's bank
	 * (ThreatColonyManager.bindStrayToNearest: what reaches it is credited, what is shot
	 * down on the way is lost), the swarms above stand down, the world is marked gutted for
	 * occupationGuttedDays (no strike targets it, vanilla's deciv is held off) and the front
	 * is withdrawn. True when it lifted off.
	 */
	protected static boolean liftOff(GroundFront front, MarketAPI market) {
		if (!ThreatIncConfig.occupationConsume() || !occupies(front, market) || front.strataHeld <= 0) return false;
		if (!claims(front).isEmpty() || anyToClaim(market, front)) return false;
		int eaten = consumed(market, false).size();
		float strata = Math.max(0f, front.budPool) + Math.max(0f, front.budRising) + Math.max(0f, front.marines);
		float fp = ThreatStrata.fpOf(strata);
		float sailed = 0f;
		String bound = null;
		SectorEntityToken planet = market.getPrimaryEntity();
		if (fp >= 1f && planet != null && planet.getContainingLocation() != null) {
			CampaignFleetAPI fleet = ThreatFleetComposer.createSized(ThreatFleetComposer.JOB_GARRISON, fp, Misc.random, market);
			if (fleet != null && fleet.getFleetData().getNumMembers() > 0) {
				fleet.setName("Infestation Swarm");
				ThreatColonyManager.makeDetectable(fleet);
				planet.getContainingLocation().addEntity(fleet);
				fleet.setLocation(planet.getLocation().x, planet.getLocation().y);
				bound = ThreatColonyManager.bindStrayToNearest(fleet);
				MarketAPI home = bound != null ? Global.getSector().getEconomy().getMarket(bound) : null;
				SectorEntityToken to = home != null ? home.getPrimaryEntity() : null;
				fleet.getMemoryWithoutUpdate().set(Misc.FLEET_RETURNING_TO_DESPAWN, true);
				if (to != null) {
					fleet.addAssignment(FleetAssignment.GO_TO_LOCATION_AND_DESPAWN, to, 1000f, "returning to the hive");
				} else {
					fleet.addAssignment(FleetAssignment.GO_TO_LOCATION_AND_DESPAWN,
							Global.getSector().getHyperspace().createToken(0f, 0f), 1000f);
				}
				sailed = fleet.getFleetPoints();
			}
		}
		front.budPool = 0f;
		front.budRising = 0f;
		front.marines = 0f;
		front.armaments = 0f;
		standDown(front, market);
		MemoryAPI mem = market.getMemoryWithoutUpdate();
		float days = Math.max(1f, ThreatIncConfig.occupationGuttedDays());
		mem.set(GUTTED_KEY, true, days);
		if (mem.getBoolean(ThreatGroundFronts.DECIV_HELD_KEY) || !mem.contains(DecivTracker.NO_DECIV_KEY)) {
			mem.set(DecivTracker.NO_DECIV_KEY, true, days);
			mem.set(ThreatGroundFronts.DECIV_HELD_KEY, true, days);
		}
		ThreatNotice notice = ThreatNotice.titled("Swarm Lifts Off").bad().icon(market.getFaction())
				.line("The swarm has consumed %s industries on %s and lifts off.", "" + eaten, ThreatNotice.market(market));
		if (sailed > 0f) notice.line("%s fleet points re-embark for the nearest hive.", "" + (int) sailed);
		notice.send();
		ThreatIncConfig.log("Occupation: the swarm lifts off " + market.getName() + " - " + eaten + " industries consumed, nothing left to claim; "
				+ (int) strata + " strata re-embark as " + (int) sailed + " FP bound for " + (bound != null ? bound : "nowhere"));
		ThreatGroundFronts.withdraw(market.getId());
		return true;
	}
	/**
	 * Vanilla's zero-stability decivilisation is held off while the swarm stands on
	 * the world (DecivTracker: 3 months at 0 and half the year, then 10% a month): an
	 * occupied world is the owner's until it is reclaimed. Never touches the key when
	 * something else set it (the same guard as {@link ThreatGroundFronts#raiseUnrest}).
	 */
	protected static void holdDeciv(MarketAPI market) {
		MemoryAPI mem = market.getMemoryWithoutUpdate();
		if (!mem.getBoolean(ThreatGroundFronts.DECIV_HELD_KEY) && mem.contains(DecivTracker.NO_DECIV_KEY)) return;
		mem.set(DecivTracker.NO_DECIV_KEY, true, DECIV_HOLD_DAYS);
		mem.set(ThreatGroundFronts.DECIV_HELD_KEY, true, DECIV_HOLD_DAYS);
	}

	/**
	 * The share of the world's producers the swarm has claimed, 0-1: the producers claimed over the
	 * producers the world had - a consumed one counts and feeds nothing (the user, 2026-10-28: "once the
	 * industry is consumed they no longer generate troops from it"); the military feed nothing either way.
	 */
	public static float share(MarketAPI market, GroundFront front) {
		if (market == null || front == null) return 0f;
		List<Industry> all = producers(market);
		int eaten = 0;
		for (String id : consumed(market, false)) if (!isMilitary(id)) eaten++;
		if (all.isEmpty()) return 0f;
		int feeding = 0;
		for (Industry ind : claimed(market, front)) if (all.contains(ind)) feeding++;
		return Math.max(0f, Math.min(1f, feeding / (float) (all.size() + eaten)));
	}

	/**
	 * Strata a day the occupation grows: THE HIVE POOL (the user, 2026-10-27, docs/occupation.md
	 * section 6) - the rate a hive of the world's size grows when fed in full
	 * (coreStrataPerSizeMonth x size a month) x the share of its producers claimed x
	 * occupationRateMult, in game days; 0 at the cap.
	 */
	public static float growthPerDay(GroundFront front) {
		if (front == null) return 0f;
		MarketAPI market = Global.getSector().getEconomy().getMarket(front.marketId);
		if (market == null) return 0f;
		// under consumption the pool is paid by what is eaten (consume), never by the share: the stream's rate
		if (ThreatIncConfig.occupationConsume()) return streamPerDay(front, market);
		float share = share(market, front);
		if (share <= 0f || held(front, market) >= cap(market)) return 0f;
		return Math.max(0f, ThreatIncConfig.coreStrataPerSizeMonth()) * Math.max(1, market.getSize()) / 30f
				* share * Math.max(0f, ThreatIncConfig.occupationRateMult())
				/ Math.max(0.01f, IncursionManager.timeScale());
	}

	/**
	 * Strata a day THE STREAM pays the pool now ({@link #consume}): each industry being eaten pays one
	 * industry's share of the hive rate ({@link #lump} over its consume time); 0 at the cap.
	 */
	public static float streamPerDay(GroundFront front, MarketAPI market) {
		if (front == null || market == null || held(front, market) >= cap(market)) return 0f;
		int eating = eating(front, market);
		if (eating <= 0) return 0f;
		int had = claimable(market).size() + consumed(market, false).size();
		return ratePerDay(market) / Math.max(1, had) * eating * eatSpeed(front, market);
	}

	/** How many industries the swarm is eating now ({@link #active}, those still on the market). */
	public static int eating(GroundFront front, MarketAPI market) {
		int n = 0;
		for (String id : active(front, market)) {
			if (market.getIndustry(id) != null) n++;
		}
		return n;
	}

	/** The hive rate a day the pool would grow fed in full: coreStrataPerSizeMonth x size x occupationRateMult, in game days. */
	public static float ratePerDay(MarketAPI market) {
		if (market == null) return 0f;
		return Math.max(0f, ThreatIncConfig.coreStrataPerSizeMonth()) * Math.max(1, market.getSize()) / 30f
				* Math.max(0f, ThreatIncConfig.occupationRateMult()) / Math.max(0.01f, IncursionManager.timeScale());
	}
	/**
	 * What an industry pays the pool over its whole consumption, paid as it is eaten ({@link #consume};
	 * a lump on completion 2026-10-28 to 2026-12-05): the hive rate x its share of the industries the
	 * world had (claimable now + consumed) x its consume days; uncapped here ({@link #pay} caps at the pool).
	 */
	public static float lump(MarketAPI market, Industry ind) {
		if (market == null || ind == null) return 0f;
		int had = claimable(market).size() + consumed(market, false).size();
		return ratePerDay(market) / Math.max(1, had) * consumeTime(ind);
	}
	/** Troops into the occupation's pool, to the cap. */
	protected static void pay(GroundFront front, MarketAPI market, float troops) {
		float added = Math.min(troops, Math.max(0f, cap(market) - held(front, market)));
		if (added > 0f) front.marines += added; // onto the front: the landing keeps no reserve
	}

	/**
	 * The build cost vanilla's shut-down refund reads off a part-eaten industry (the Occupied plugins'
	 * getBuildCost; the user, 2026-12-05: "make shut down only refund proportional to amount consumed"):
	 * the shut-down dialog pays industryRefundFraction x the costs of the industry and every tier below it
	 * (marketinfo.b.computeShutdownRefund, 0.98.5a-RC9), so this one's cost is set to make that sum the
	 * uneaten share of it - (own + below) x (1 - eaten) - below. Its own cost everywhere else, and on an
	 * industry not eaten at all.
	 *
	 * THE TOOLTIP'S PERCENT (the user, 2026-12-05, on "Returns 75% of the construction costs" over a
	 * part-eaten Mining: "75% isnt accurate anymore"): the text is hard-coded in the option menu
	 * (marketinfo.b's constructor), which reads industryRefundFraction again for it right after its
	 * computeShutdownRefund. Called from that constructor, the setting is put to the fraction really
	 * paid - the true one x the uneaten share - so the line reads "Returns 52%"; {@link #restoreRefundFraction}
	 * puts it back the next frame ({@link RefundFraction}). Should a refund ever be computed while it is
	 * still changed, the cost returned here is scaled so the sum paid is the same.
	 */
	public static float refundCost(Industry self, float own) {
		try {
			float eaten = eatenShare(self);
			if (eaten <= 0f && refundFractionTrue == null) return own;
			int in = shutdownFrame();
			if (in == 0) return own;
			MarketAPI market = self.getMarket();
			if (market == null || self.getId() == null || market.getIndustry(self.getId()) != self) return own;
			// what vanilla multiplies this refund's costs by (read before this call), and the true fraction
			float now = Global.getSettings().getFloat(REFUND_FRACTION);
			float base = refundFractionTrue != null ? refundFractionTrue : now;
			float uneaten = 1f - Math.min(1f, Math.max(0f, eaten));
			if (in == 2) showRefundFraction(base, base * uneaten);
			if (eaten <= 0f && now == base) return own;
			float below = 0f;
			String down = self.getSpec() != null ? self.getSpec().getDowngrade() : null;
			int guard = 8;
			while (down != null && guard-- > 0) {
				Industry d = market.instantiateIndustry(down);
				if (d == null) break;
				below += d.getBuildCost();
				down = d.getSpec() != null ? d.getSpec().getDowngrade() : null;
			}
			return (own + below) * uneaten * (now > 0f ? base / now : 1f) - below;
		} catch (RuntimeException e) {
			return own;
		}
	}

	/** Vanilla's setting: the share of the construction costs a shut-down returns. */
	public static final String REFUND_FRACTION = "industryRefundFraction";
	/** That setting's true value while {@link #refundCost} has the option menu printing a part-eaten industry's; null otherwise. */
	private static Float refundFractionTrue;

	/** The option menu's percent: the setting reads {@code shown} until the next frame; the true value again when they are the same. */
	protected static void showRefundFraction(float base, float shown) {
		if (Math.abs(shown - base) < 0.0005f) {
			restoreRefundFraction();
			return;
		}
		if (refundFractionTrue == null) refundFractionTrue = base;
		Global.getSettings().setFloat(REFUND_FRACTION, shown);
	}

	/** Puts vanilla's refund fraction back after {@link #showRefundFraction}. */
	public static void restoreRefundFraction() {
		if (refundFractionTrue == null) return;
		Global.getSettings().setFloat(REFUND_FRACTION, refundFractionTrue);
		refundFractionTrue = null;
	}

	/** Restores vanilla's refund fraction the frame after the option menu printed a part-eaten industry's (transient, runs paused: the colony screen pauses the game). */
	public static class RefundFraction implements com.fs.starfarer.api.EveryFrameScript {
		public static void register() {
			restoreRefundFraction();
			Global.getSector().addTransientScript(new RefundFraction());
		}
		public void advance(float amount) { restoreRefundFraction(); }
		public boolean isDone() { return false; }
		public boolean runWhilePaused() { return true; }
	}

	/**
	 * Where the caller stands in vanilla's shut-down refund: 0 outside it, 2 in the option menu's (the
	 * colony screen's computeShutdownRefund called from its own constructor, which prints the percent
	 * next), 1 in any other (the confirmation, Misc's).
	 */
	protected static int shutdownFrame() {
		StackTraceElement[] st = new Throwable().getStackTrace();
		for (int i = 0; i < st.length && i < 12; i++) {
			if (!"computeShutdownRefund".equals(st[i].getMethodName())) continue;
			boolean menu = i + 1 < st.length && "<init>".equals(st[i + 1].getMethodName())
					&& st[i].getClassName().equals(st[i + 1].getClassName());
			return menu ? 2 : 1;
		}
		return 0;
	}

	/** The most the occupation holds, all told: the strata a hive of the world's size begins at (ThreatStrata.sizeAt). */
	public static float cap(MarketAPI market) {
		return ThreatStrata.sizeAt(Math.max(1, market.getSize()));
	}

	/** What the occupation holds: the pool, the strata rising, the troops on the ground and the swarms above, as strata. */
	public static float held(GroundFront front, MarketAPI market) {
		return Math.max(0f, front.budPool) + Math.max(0f, front.budRising) + Math.max(0f, front.marines)
				+ ThreatStrata.strataOf(buddedFP(market));
	}

	/** Fleet memory: a swarm the pool budded - the only swarms it absorbs back (hw294, 2026-10-27: it ate the strike fleets defending it, pools of 179k strata). */
	public static final String BUD_KEY = "$threatinc_occBud";

	/** Fleet points of the swarms the pool budded that stand over the world. */
	public static float buddedFP(MarketAPI market) {
		float fp = 0f;
		for (ThreatSwarmDefend.Entry e : ThreatSwarmDefend.all()) {
			if (e.fleet == null || !e.fleet.isAlive() || e.fleet.isExpired()) continue;
			if (!market.getId().equals(e.marketId) || !e.fleet.getMemoryWithoutUpdate().getBoolean(BUD_KEY)) continue;
			fp += e.fleet.getFleetPoints();
		}
		return fp;
	}

	/** Fleet points of the swarm's Defend fleets over the world (the Infestation Swarms). */
	public static float standingFP(MarketAPI market) {
		float fp = 0f;
		for (ThreatSwarmDefend.Entry e : ThreatSwarmDefend.all()) {
			if (e.fleet == null || !e.fleet.isAlive() || e.fleet.isExpired()) continue;
			if (!market.getId().equals(e.marketId) || !Factions.THREAT.equals(e.factionId)) continue;
			fp += e.fleet.getFleetPoints();
		}
		return fp;
	}

	/** Strata a day the occupation moves, either way: the hive's flow (strataFlowPerDay, or strataFlowFractionPerDay of what it holds). */
	public static float flowPerDay(GroundFront front, MarketAPI market) {
		return Math.max(ThreatIncConfig.strataFlowPerDay(),
				ThreatIncConfig.strataFlowFractionPerDay() * held(front, market));
	}

	/**
	 * The troops the ground keeps standing: the hold line and the counter-attack with
	 * fabricateHoldMargin (the gaps' own arithmetic), never under a stratum
	 * (strataSizeBase) a district held nor frontMinMarines.
	 */
	public static float groundWant(GroundFront front, MarketAPI market) {
		float margin = Math.max(1f, ThreatIncConfig.fabricateHoldMargin());
		float mult = Math.max(0.01f, ThreatGroundFronts.entrenchMult(front));
		float hold = ThreatGroundFronts.holdRequirement(market) * margin / mult;
		float counter = ThreatGroundFronts.counterAttackStrength(market) * margin
				/ Math.max(0.01f, mult * ThreatMarineXP.frontEffectMult(front));
		float floor = Math.max(ThreatIncConfig.frontMinMarines(),
				ThreatStrata.perSize() * Math.max(1, front.strataHeld));
		return Math.max(floor, Math.max(hold, counter));
	}

	/** Market memory, expires: a landing here is leaving the ground whole - the rise is finished though the fire stops between two polls (its troops are off the front already). */
	public static final String RISING_WHOLE_KEY = "$threatinc_occRisingWhole";

	/** On a swarm a landing left the ground whole to raise: it fights for the orbit with no front under it, and lands again once the orbit is won ({@link #reland}). */
	public static final String WHOLE_KEY = "$threatinc_occWhole";

	/** Whether a swarm that left the ground whole is over the world: a relief stays for it though no landing stands (ThreatGroundFronts.reliefDone). */
	public static boolean risenOver(MarketAPI market) {
		if (market == null) return false;
		for (ThreatSwarmDefend.Entry e : ThreatSwarmDefend.all()) {
			if (e.fleet == null || !e.fleet.isAlive() || e.fleet.isExpired() || !market.getId().equals(e.marketId)) continue;
			if (e.fleet.getMemoryWithoutUpdate().getBoolean(WHOLE_KEY) && ThreatGroundFronts.nearWorld(e.fleet, market)) return true;
		}
		return false;
	}

	/**
	 * The fewest troops a swarm that left the ground whole lands again with: what a landing with no district stays for
	 * ({@link #groundWant}), through the guns' toll. Not a strike's bar, what overruns the world (hw394b, 2026-12-18:
	 * Chicomoztoc's won the orbit with 1,273 of 1,298 FP and flew home 52 troops short of it; 5 of 6 winners did).
	 */
	protected static int relandTroops(MarketAPI market) {
		return (int) Math.ceil(ThreatGroundFronts.landingFor(market, groundWant(new GroundFront(), market)));
	}

	/** Whether a swarm that left the ground whole can land again: the orbit its own, the world not eaten bare, and hulls enough for {@link #relandTroops} - the flagship's too when the rest fall short - or half of what it rose with ({@link #keptEnough}). */
	public static boolean canReland(CampaignFleetAPI fleet, MarketAPI market) {
		return relandBlock(fleet, market) == null;
	}

	/** Why the swarm cannot land again ({@link #canReland}), null when it can. */
	protected static String relandBlock(CampaignFleetAPI fleet, MarketAPI market) {
		if (fleet == null || market == null || !market.isInEconomy()) return "no world";
		if (!ThreatIncConfig.fabricateEnabled()) return "hulls do not break up";
		if (!fleet.getMemoryWithoutUpdate().getBoolean(WHOLE_KEY)) return "it did not leave the ground whole";
		if (market.getMemoryWithoutUpdate().getBoolean(GUTTED_KEY)) return "the world is eaten bare";
		String blocked = ThreatGroundFronts.landingBlocked(Factions.THREAT, market, true);
		if (blocked != null) return blocked;
		// every hull counts, the flagship too (the user, 2026-12-18: "yes land it too")
		float makes = fleet.getFleetPoints() * Math.max(0.01f, ThreatIncConfig.fabricateTroopsPerFP());
		int want = relandTroops(market);
		if (makes >= want || (keptEnough(fleet) && makes >= ThreatIncConfig.frontMinMarines())) return null;
		return (int) makes + " troops in its hulls, " + want + " needed, and under " + Math.round(ThreatIncConfig.occupationRelandKept() * 100f) + "% of its hulls left";
	}

	/**
	 * Whether the swarm still has occupationRelandKept of the fleet points it rose with: it won the orbit, so it lands
	 * again though short of the bar (the user, 2026-12-18: "Land if half left"; hw396b: 24 winners with half their hulls
	 * or more flew home, four untouched - bombard, lose the orbit, and the invasion still ended).
	 */
	protected static boolean keptEnough(CampaignFleetAPI fleet) {
		float share = ThreatIncConfig.occupationRelandKept();
		ThreatSwarmDefend.Entry e = ThreatSwarmDefend.of(fleet);
		return share > 0f && e != null && e.fp0 > 0f && fleet.getFleetPoints() >= e.fp0 * share;
	}

	/** The rise's own log line, "Rise: world | what" - one a step, so a run can be checked by grep (the user, 2026-12-18). {@code key} not null: a line a poll repeats ({@link ThreatIncConfig#logQuiet}). */
	protected static void riseLog(MarketAPI market, String key, String what) {
		String line = "Rise: " + (market != null ? market.getName() : "?") + " | " + what;
		if (key == null) ThreatIncConfig.log(line);
		else ThreatIncConfig.logQuiet("rise-" + key + ":" + (market != null ? market.getId() : "?"), line);
	}

	/**
	 * Lands the swarm again: hulls broken up into {@link #relandTroops}, the rest standing over them as any landing's swarm does.
	 * When the hulls beside the flagship fall short of that, the flagship lands too and the fleet is gone (the user, 2026-12-18;
	 * hw395b: 10 swarms that won the orbit flew home short only by it, one with all 1,280 FP). Whether a front stands after.
	 */
	public static boolean reland(CampaignFleetAPI fleet, MarketAPI market) {
		if (!canReland(fleet, market) || fleet.getBattle() != null || !ThreatGroundFronts.nearWorld(fleet, market)) return false;
		float perFP = Math.max(0.01f, ThreatIncConfig.fabricateTroopsPerFP());
		// what overruns the world if its hulls make it, else every hull but the flagship
		float all = fleet.getFleetPoints();
		int makes = (int) ((all - ThreatStrikeFGI.fleetFlagshipFP(fleet)) * perFP);
		int least = relandTroops(market);
		if (makes < least) {
			int landed = (int) (all * perFP);
			if (ThreatGroundFronts.landOrReinforce(market, Factions.THREAT, landed,
					ThreatGroundFronts.landingSupply(landed, ThreatIncConfig.strikeFrontSupplyDays())) == null) return false;
			riseLog(market, null, "lands again: " + (int) all + " FP of hulls into " + landed + " troops (" + least + " wanted), the flagship with them, 0 FP over them"
					+ (landed < least ? ", short of the bar but most of its hulls kept" : ""));
			ThreatReclaimed.refundAll(market, fleet);
			ThreatSwarmDefend.release(fleet);
			fleet.despawn();
			return true;
		}
		int want = Math.min(makes, Math.max(least, ThreatGroundFronts.overrunTroops(market)));
		// the converted hulls among them give their shapes back to the world's ledger, as an absorbed swarm's do (absorb)
		List<com.fs.starfarer.api.fleet.FleetMemberAPI> lost = new ArrayList<com.fs.starfarer.api.fleet.FleetMemberAPI>();
		float removed = ThreatGroundFronts.applyFleetLosses(fleet, want / perFP, lost, ThreatGroundFronts.FABRICATE_BANK_KEY);
		if ((int) (removed * perFP) < want && fleet.getFleetData().getNumMembers() > 1) {
			// the break-up stops at the hull the remainder does not buy: one more, the smallest left (ThreatStrikeFGI.embark)
			for (com.fs.starfarer.api.fleet.FleetMemberAPI m : ThreatGroundFronts.smallestFirst(fleet)) {
				if (m == fleet.getFlagship()) continue;
				removed += ThreatGroundFronts.applyFleetLosses(fleet, Math.max(1f, m.getFleetPointCost()), lost, ThreatGroundFronts.FABRICATE_BANK_KEY);
				break;
			}
		}
		int troops = (int) (removed * perFP);
		if (troops <= 0) return false;
		if (ThreatGroundFronts.landOrReinforce(market, Factions.THREAT, troops,
				ThreatGroundFronts.landingSupply(troops, ThreatIncConfig.strikeFrontSupplyDays())) == null) return false;
		fleet.getMemoryWithoutUpdate().unset(WHOLE_KEY);
		ThreatReclaimed.refund(market, lost);
		riseLog(market, null, "lands again: " + (int) removed + " FP of hulls into " + troops + " troops (" + want + " wanted), "
				+ (int) fleet.getFleetPoints() + " FP over them");
		return true;
	}

	/** The landing dies under the bombs (ThreatGroundFronts.landingBombardedOut): what had risen off it already flies as a swarm, if it makes one. */
	protected static void budLast(GroundFront front, MarketAPI market) {
		if (!occupies(front, market) || front.budRising < ThreatStrata.strataOf(Math.max(1f, ThreatIncConfig.occupationBudFP()))) return;
		bud(front, market, ThreatGroundFronts.hostilePointsNear(Factions.THREAT, market), true);
	}

	/** Whether the fleet is a swarm an occupation raised with hostile ships still over its world: it neither lands again nor goes home, its front standing or not (ThreatGroundFronts.defendFabricates, ThreatSwarmDefend.tick). */
	public static boolean contesting(CampaignFleetAPI fleet, MarketAPI market) {
		return fleet != null && market != null && market.isInEconomy() && fleet.getMemoryWithoutUpdate().getBoolean(BUD_KEY)
				&& ThreatGroundFronts.hostilePointsNear(Factions.THREAT, market) > 0f;
	}

	/**
	 * The swarm shifts its strata between the ground and the orbit over time (the user,
	 * 2026-10-27: "dynamically shift troops from space and back to the siege at will (albeit
	 * over time)"): one direction a tick, at the flow, the ground first. Down: the ground
	 * short (fabricateNeed) draws on the pool. Up: a force over the world the swarms standing
	 * do not outweigh by systemDefenceMargin draws a swarm - whole, once the strata risen
	 * hold the want, and only if the pool can cover it. Back: the orbit quiet for
	 * defendLingerDays absorbs the swarms above; the ground quiet re-embarks the troops
	 * beyond groundWant.
	 *
	 * <p>UNDER FIRE IT RISES WHATEVER IS OVER IT (the user, Hadria 2026-12-18: "if they are getting bombed from orbit
	 * they obvious bud and meet the ships in space"; until then such a landing went to ground): bombarded
	 * ({@link ThreatGroundFronts#underFire}), it raises what contests the orbit as one
	 * swarm over occupationFireRiseDays instead of the flow, and leaves the rest to hold its districts only if they can
	 * (groundWant); otherwise every troop goes up, the front with them ("50 wasnt gonna hold against my 500 marines";
	 * "if that means losing districts so be it"), and the swarm lands again once the orbit is won ({@link #reland}). A fleet that only stands over it still meets the old
	 * rule, only if enough.
	 */
	protected static void shift(GroundFront front, MarketAPI market, float elapsedDays) {
		float flow = flowPerDay(front, market) * Math.max(0f, elapsedDays);
		if (flow <= 0f) return;
		String name = market.getName();
		float need = ThreatGroundFronts.fabricateNeed(front, market);
		if (need > 0f) {
			int troops = (int) Math.min(need, Math.min(flow, front.budPool));
			if (troops > 0) {
				front.budPool -= troops;
				ThreatGroundFronts.resupply(front, troops, ThreatGroundFronts.fabricateArms(front, troops));
				ThreatGroundFronts.fabricationVisual(market, Factions.THREAT, troops);
				ThreatIncConfig.logQuiet("occdown:" + market.getId(), "Occupation: " + name + " sends " + troops
						+ " troops of its pool to the front (" + (int) need + " short; " + (int) front.marines
						+ " stand, pool " + (int) front.budPool + ")");
				return;
			}
		}
		float hostile = ThreatGroundFronts.hostilePointsNear(Factions.THREAT, market);
		if (hostile > 0f) {
			front.orbitQuietDays = 0f;
			float standing = standingFP(market);
			float want = hostile * Math.max(1f, ThreatIncConfig.systemDefenceMargin()) - standing;
			boolean fire = ThreatGroundFronts.underFire(market) || market.getMemoryWithoutUpdate().getBoolean(RISING_WHOLE_KEY);
			if (want <= 0f) {
				if (fire) riseLog(market, "covered", "bombed, but its swarms overhead suffice: " + (int) standing + " FP against " + (int) hostile);
				return;
			}
			float least = ThreatStrata.strataOf(Math.max(1f, ThreatIncConfig.occupationBudFP()));
			float wantStrata = ThreatStrata.strataOf(Math.max(want, ThreatIncConfig.occupationBudFP()));
			float have = front.budRising;
			int lifted = 0;
			boolean whole = false;
			if (have < wantStrata) {
				// THE ARMY IS THE STRATA TOO (the user, Haven 2026-10-28 evening: "the threat have 3-4k
				// units and still arent making a swarm to take out the battlestation" - the pool read 0,
				// filled only by the lump under consumption, while thousands stood on the ground): what
				// the front holds beyond what the ground needs (groundWant) rises off it at the flow,
				// only if the army's spare and the pool together can match the force
				float army = front.marines;
				float asked = wantStrata;
				float keep = groundWant(front, market);
				float spare = Math.max(0f, front.marines - keep);
				if (fire && have + spare < wantStrata && have + front.marines >= least) {
					// not enough for the orbit and the ground both: all of them go up, no token left for the marines
					whole = true;
					spare = Math.max(0f, front.marines);
					wantStrata = have + spare + Math.max(0f, front.budPool); // the pool too: the front goes with them
					market.getMemoryWithoutUpdate().set(RISING_WHOLE_KEY, true, 3f);
				} else if (have + spare < wantStrata) {
					if (fire) riseLog(market, "few", "bombed, but " + (int) (have + army) + " troops are too few for a swarm (" + (int) least + ")");
					ThreatIncConfig.logQuiet("occshort:" + market.getId(), "Occupation: " + name + " cannot match "
							+ (int) hostile + " FP over it (" + (int) standing + " FP standing, "
							+ (int) ThreatStrata.fpOf(have) + " FP in the ground, " + (int) spare
							+ " troops spare on the front); the swarm stays in the ground");
					return;
				}
				if (fire) flow = Math.max(flow, wantStrata * elapsedDays / Math.max(0.1f, ThreatIncConfig.occupationFireRiseDays()));
				lifted = (int) Math.min(flow, Math.min(spare, wantStrata - have));
				if (lifted > 0) {
					if (have <= 0f) riseLog(market, null, (fire ? "bombed" : "not bombed") + ", starts up: " + (int) hostile + " FP over it, " + (int) army
							+ " troops on " + front.strataHeld + " districts, orbit asks " + (int) asked + ", ground needs " + (int) keep + " -> "
							+ (whole ? "ALL go up" : (int) wantStrata + " go up, " + (int) (army - wantStrata) + " stay"));
					front.marines -= lifted;
					front.budRising += lifted;
					ThreatBudding.visual(market, "Strata rising", ThreatStrata.fpOf(lifted), true);
					ThreatIncConfig.logQuiet("occlift:" + market.getId(), "Occupation: " + name + " takes " + lifted
							+ " troops off the front toward the orbit (" + (int) hostile + " FP over it; "
							+ (int) front.marines + " stand, " + (int) spare + " were spare)");
				}
			}
			float move = Math.min(Math.max(0f, flow - lifted), Math.min(front.budPool, wantStrata - front.budRising));
			if (move > 0f) {
				front.budPool -= move;
				front.budRising += move;
				ThreatBudding.visual(market, "Strata rising", ThreatStrata.fpOf(move), true);
			}
			if (front.budRising >= wantStrata - 1f) {
				if (!bud(front, market, hostile, whole)) {
					riseLog(market, "nobud", "no swarm could be built of " + (int) front.budRising + " troops");
					if (whole) { // no swarm could be built: back to the ground, not lost with the front
						front.marines += front.budRising;
						front.budRising = 0f;
					}
				} else if (whole && front.marines < least) {
					ThreatIncConfig.log("Occupation: the landing on " + name + " left the ground whole; " + front.strataHeld + " districts let go");
					ThreatGroundFronts.remove(front.marketId);
					ThreatGroundFronts.reapply(front.marketId);
				}
			}
			return;
		}
		if (front.budRising > 0f) {
			riseLog(market, null, "called off, nothing left over the world: " + (int) front.budRising + " troops back on the front");
			front.marines += front.budRising; // nothing left to rise against: back onto the front
			front.budRising = 0f;
			market.getMemoryWithoutUpdate().unset(RISING_WHOLE_KEY);
		}
		front.orbitQuietDays += elapsedDays;
		if (front.orbitQuietDays >= ThreatIncConfig.defendLingerDays()) {
			if (absorb(front, market, ThreatStrata.fpOf(flow))) return;
			// the pool full (not a tick whose bite rounds below a hull - hw298: 10 swarms sent home at 0 of 3,200): the rest go home
			if (cap(market) - held(front, market) < ThreatStrata.strataOf(1f) && standDown(front, market)) return;
		}
		// (no re-embarking into a reserve: the troops beyond groundWant stand on the front, and a swarm rises off them)
	}

	/** The fleet memory bank the absorb's fractions of a hull accumulate in (ThreatGroundFronts.applyFleetLosses). */
	public static final String ABSORB_KEY = "$threatinc_occAbsorbBank";

	/**
	 * The smallest swarm over the world gives up to {@code fp} of its hulls to the pool,
	 * smallest first, the whole fleet when it is down to the bite or one ship (the shape of
	 * ThreatBudding.absorbHulls); whether anything was absorbed. Any swarm of the Threat's on
	 * station here - a parked strike as much as the pool's own bud (the user, 2026-10-27 23:00: "they
	 * should when no threat detected so they help grow colony"); the cap still binds, standDown takes
	 * the rest home.
	 */
	protected static boolean absorb(GroundFront front, MarketAPI market, float fp) {
		if (fp < 1f) return false;
		// The cap binds on what the world holds - but a bud the pool raised is already counted in
		// held, so taking it back costs no room (hw300: "holds 1675 of 3200, pool 180" sent two buds
		// home). The smallest swarm that fits is taken.
		float baseRoom = cap(market) - held(front, market);
		CampaignFleetAPI pick = null;
		float pickRoom = 0f;
		for (ThreatSwarmDefend.Entry e : ThreatSwarmDefend.all()) {
			if (e.fleet == null || !e.fleet.isAlive() || e.fleet.isExpired() || e.fleet.getBattle() != null) continue;
			if (!market.getId().equals(e.marketId) || !Factions.THREAT.equals(e.factionId)) continue;
			if (!ThreatGroundFronts.nearWorld(e.fleet, market)) continue;
			float room = baseRoom;
			if (e.fleet.getMemoryWithoutUpdate().getBoolean(BUD_KEY)) room += ThreatStrata.strataOf(e.fleet.getFleetPoints());
			if (ThreatStrata.fpOf(Math.max(0f, room)) < 1f) continue;
			if (pick == null || e.fleet.getFleetPoints() < pick.getFleetPoints()) { pick = e.fleet; pickRoom = room; }
		}
		if (pick == null) return false;
		fp = Math.min(fp, ThreatStrata.fpOf(Math.max(0f, pickRoom))); // never above the cap
		float have = pick.getFleetPoints();
		String fleetName = pick.getName();
		float got;
		if (have <= fp + 0.5f || pick.getFleetData().getNumMembers() <= 1) {
			got = have;
			ThreatReclaimed.refundAll(market, pick);
			ThreatSwarmDefend.release(pick);
			pick.despawn();
		} else {
			java.util.List<com.fs.starfarer.api.fleet.FleetMemberAPI> lost = new java.util.ArrayList<com.fs.starfarer.api.fleet.FleetMemberAPI>();
			got = ThreatGroundFronts.applyFleetLosses(pick, fp, lost, ABSORB_KEY);
			if (got <= 0f) return false;
			ThreatReclaimed.refund(market, lost);
		}
		front.marines += ThreatStrata.strataOf(got); // the hulls land as troops on the front
		ThreatBudding.visual(market, "Swarm absorbed", got, false);
		ThreatIncConfig.logQuiet("occabsorb:" + market.getId() + ":" + pick.getId(), "Occupation: " + market.getName()
				+ " absorbs " + (int) got + " FP of " + fleetName
				+ (pick.isAlive() ? " (" + (int) pick.getFleetPoints() + " FP left)" : " (the whole fleet)")
				+ "; pool " + (int) front.budPool + " strata");
		return true;
	}

	/**
	 * A quiet orbit with a full pool (the user, 2026-10-27 23:00): every swarm of the Threat's still
	 * on station here goes home to its hive, where it despawns and its points are re-banked
	 * (ThreatSwarmDefend.sendHome) - nothing of the swarm's sits over a world nobody contests. True
	 * when any was sent.
	 */
	protected static boolean standDown(GroundFront front, MarketAPI market) {
		int sent = 0;
		float fp = 0f;
		float holds = held(front, market);
		for (ThreatSwarmDefend.Entry e : new ArrayList<ThreatSwarmDefend.Entry>(ThreatSwarmDefend.all())) {
			if (e.fleet == null || !e.fleet.isAlive() || e.fleet.isExpired() || e.fleet.getBattle() != null) continue;
			if (!market.getId().equals(e.marketId) || !Factions.THREAT.equals(e.factionId)) continue;
			if (!ThreatGroundFronts.nearWorld(e.fleet, market)) continue;
			fp += e.fleet.getFleetPoints();
			if (!ThreatColonyManager.ledgerBound(e.fleet)) {
				// a bud is on no ledger ("Infestation Swarm is on no ledger", hw305): bound to the nearest hive's
				// bank and sent there, so its points are re-banked on arrival instead of lost (fix 3)
				String bound = ThreatColonyManager.bindStrayToNearest(e.fleet);
				if (bound != null && e.homeMarketId == null) e.homeMarketId = bound;
			}
			ThreatSwarmDefend.release(e.fleet);
			ThreatSwarmDefend.sendHome(e);
			sent++;
		}
		if (sent == 0) return false;
		ThreatIncConfig.log("Occupation: " + market.getName() + " stands down " + sent + " swarm(s), " + (int) fp
				+ " FP, quiet " + (int) front.orbitQuietDays + " d and the pool full (holds " + (int) holds + " of " + (int) cap(market)
				+ " strata, pool " + (int) front.budPool + ")");
		return true;
	}

	/**
	 * The strata risen become a swarm over the world, whole: built as a garrison swarm,
	 * stationed on Defend over the world ({@link ThreatSwarmDefend}) for as long as the
	 * front stands. What the composer could not place goes back to the front. {@code whole}: the landing left
	 * the ground with it ({@link #WHOLE_KEY}). Whether a swarm was built.
	 */
	protected static boolean bud(GroundFront front, MarketAPI market, float against, boolean whole) {
		float poolFP = ThreatStrata.fpOf(front.budRising);
		if (poolFP < Math.max(1f, ThreatIncConfig.occupationBudFP())) return false;
		SectorEntityToken planet = market.getPrimaryEntity();
		if (planet == null || planet.getContainingLocation() == null) return false;
		CampaignFleetAPI fleet = ThreatFleetComposer.createSized(ThreatFleetComposer.JOB_GARRISON, poolFP, Misc.random, market);
		if (fleet == null || fleet.getFleetData().getNumMembers() == 0) {
			ThreatIncConfig.logQuiet("occnobud:" + market.getId(), "Occupation: no swarm could be built over "
					+ market.getName() + " for " + (int) poolFP + " FP; the strata wait");
			return false;
		}
		fleet.setName("Infestation Swarm");
		fleet.getMemoryWithoutUpdate().set(BUD_KEY, true);
		if (whole) fleet.getMemoryWithoutUpdate().set(WHOLE_KEY, true);
		market.getMemoryWithoutUpdate().unset(RISING_WHOLE_KEY); // the rise is done, whole or not
		ThreatColonyManager.makeDetectable(fleet);
		planet.getContainingLocation().addEntity(fleet);
		fleet.setLocation(planet.getLocation().x, planet.getLocation().y);
		if (ThreatSwarmDefend.attach(fleet, market, Factions.THREAT, null) == null) {
			ThreatSwarmDefend.holdOrbit(fleet, market, "defending the orbit of " + market.getName());
			// no station entry to say which world it stands over (landingDefendEnabled off): the fleet says so itself
			ThreatOrbit.holdFor(fleet, market);
		}
		float spent = Math.min(front.budRising, ThreatStrata.strataOf(fleet.getFleetPoints()));
		front.marines += Math.max(0f, front.budRising - spent);
		front.budRising = 0f;
		ThreatNotice risen = ThreatNotice.titled("Swarm Rising").bad().between(market, false)
				.line("A swarm of %s fleet points has risen over %s.",
						"" + Math.round(fleet.getFleetPoints()), ThreatNotice.market(market))
				.line("Against %s fleet points over it.", "" + Math.round(against));
		if (whole) risen.line("No Threat troops are left on the surface.");
		risen.send();
		ThreatIncConfig.log("Occupation: " + market.getName() + " buds " + fleet.getName() + ", "
				+ (int) fleet.getFleetPoints() + " FP (" + fleet.getFleetData().getNumMembers()
				+ " ships) against " + (int) against + " FP over it; pool " + (int) front.budPool + " strata");
		riseLog(market, null, "up: " + (int) fleet.getFleetPoints() + " FP, " + fleet.getFleetData().getNumMembers() + " ships against " + (int) against
				+ " FP, " + (whole ? "WHOLE" : "part") + ", " + (int) front.marines + " troops left on the ground");
		return true;
	}
}
