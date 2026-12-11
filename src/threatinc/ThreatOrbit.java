package threatinc;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.LocationAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.util.Misc;

/**
 * ONE FLEET, ONE WORLD (the user, 2026-12-07: "i cant dock at persean league
 * planet due to threat fleet that is over another adjacent planet ... use some
 * variables tied to a threat fleet"). Athulf and Fikenhild are both moons of
 * Horn, never 1,400 units apart: the swarms stationed over invaded Athulf were
 * inside ORBIT_HOLD_RANGE of Fikenhild every day, and a bare range test counted
 * them over both - the dock locked, the Space column, the blockade, the landing
 * contest. Salamanca's Defense Swarm closing the bombardment of Chupi Orco
 * (2026-11-08) was the same defect.
 *
 * <p>Every read of who is over a world goes through {@link #over}, and a fleet
 * is over one world at most:
 * <ul>
 * <li>A fleet with a STATION - the world its own record holds it to
 * ({@link #stationId}) - is over that world while it is within
 * ORBIT_HOLD_RANGE of it, and over no other world, ever, however close.</li>
 * <li>A fleet with none (a patrol, the player, a swarm passing through) is
 * over the world nearest it, within the same range.</li>
 * </ul>
 * The range only says whether the fleet has arrived; which world it counts at
 * is never a distance.
 */
public class ThreatOrbit {

	/**
	 * Fleet memory: the id of the world the fleet is held to, for a fleet no
	 * other record names one for - an expedition's fleet, bound to the target
	 * its leash anchors it to (ThreatFleetOrders.siegeLeash, every frame of the
	 * raid). Set with a term and renewed, so it lapses with the orders.
	 */
	public static final String STATION_KEY = "$threatinc_station";

	/** How long an expedition's binding outlives the frame that set it. */
	public static final float STATION_DAYS = 1f;

	/** Holds the fleet to the world for {@link #STATION_DAYS}; renewed by whoever directs it. */
	public static void hold(CampaignFleetAPI fleet, MarketAPI world) {
		if (fleet == null || world == null) return;
		fleet.getMemoryWithoutUpdate().set(STATION_KEY, world.getId(), STATION_DAYS);
	}

	/** Holds the fleet to the world until {@link #release}: a station nothing renews. */
	public static void holdFor(CampaignFleetAPI fleet, MarketAPI world) {
		if (fleet == null || world == null) return;
		fleet.getMemoryWithoutUpdate().set(STATION_KEY, world.getId());
	}

	public static void release(CampaignFleetAPI fleet) {
		if (fleet != null) fleet.getMemoryWithoutUpdate().unset(STATION_KEY);
	}

	/**
	 * The id of the world the fleet is held to, or null for a fleet held to
	 * none. The most specific record wins: a swarm's station over a landing
	 * (ThreatSwarmDefend), a standing order (ThreatFleetOrders), an
	 * expedition's anchor (STATION_KEY), a reinforcement's destination, a
	 * garrison's hive, an orbital station's own colony. The player's own fleet
	 * is held to nothing.
	 */
	public static String stationId(CampaignFleetAPI fleet) {
		if (fleet == null || fleet.isPlayerFleet()) return null;
		ThreatSwarmDefend.Entry e = ThreatSwarmDefend.of(fleet);
		if (e != null && e.marketId != null) return e.marketId;
		String id = orderedWorld(fleet);
		if (id != null) return id;
		MemoryAPI mem = fleet.getMemoryWithoutUpdate();
		if (mem != null) {
			id = mem.getString(STATION_KEY);
			if (id == null) id = mem.getString(ThreatColonyManager.REINFORCE_TARGET_KEY);
			if (id == null) id = mem.getString(ThreatColonyManager.GARRISON_FLAG);
			if (id != null) return id;
		}
		if (fleet.isStationMode()) {
			MarketAPI own = Misc.getStationMarket(fleet);
			if (own != null) return own.getId();
		}
		return null;
	}

	/**
	 * The world a standing order holds the fleet to: a Guard, Defend or
	 * Support names it; a Hunt names the hive it works until it goes after a
	 * loose swarm; an Intercept names a system and no world.
	 */
	protected static String orderedWorld(CampaignFleetAPI fleet) {
		for (ThreatFleetOrders.Order o : ThreatFleetOrders.all()) {
			if (o.fleet != fleet) continue;
			if (o.targetId == null || ThreatFleetOrders.KIND_INTERCEPT.equals(o.kind)) return null;
			if (ThreatFleetOrders.KIND_HUNT.equals(o.kind) && o.chasingId != null) return null;
			return o.targetId;
		}
		return null;
	}

	/** Whether the fleet is held to a world other than this one that still exists: it counts there or nowhere. */
	public static boolean heldElsewhere(CampaignFleetAPI fleet, MarketAPI market) {
		String id = stationId(fleet);
		if (id == null || market == null || id.equals(market.getId())) return false;
		MarketAPI station = Global.getSector().getEconomy().getMarket(id);
		return station != null && station.getPrimaryEntity() != null;
	}

	/**
	 * Whether the fleet stands over the world - the one test behind every orbit
	 * read (ThreatGroundFronts.nearWorld): in the world's location, within
	 * ORBIT_HOLD_RANGE of it, and this the one world it counts at (the class
	 * comment).
	 */
	public static boolean over(CampaignFleetAPI fleet, MarketAPI market) {
		if (fleet == null || market == null) return false;
		SectorEntityToken world = market.getPrimaryEntity();
		if (world == null) return false;
		LocationAPI loc = world.getContainingLocation();
		if (loc == null || fleet.getContainingLocation() != loc) return false;
		float dist = Misc.getDistance(fleet.getLocation(), world.getLocation());
		if (dist > ThreatFleetOrders.ORBIT_HOLD_RANGE) return false;
		String id = stationId(fleet);
		if (id != null) {
			if (id.equals(market.getId())) return true;
			MarketAPI station = Global.getSector().getEconomy().getMarket(id);
			if (station != null && station.getPrimaryEntity() != null) return false;
		}
		// held to no world (or to one that is gone): the nearest world has it
		for (MarketAPI other : Misc.getMarketsInLocation(loc)) {
			if (other == null || other.getId().equals(market.getId())) continue;
			SectorEntityToken there = other.getPrimaryEntity();
			if (there == null || there == world || there.getContainingLocation() != loc) continue;
			if (Misc.getDistance(fleet.getLocation(), there.getLocation()) < dist) return false;
		}
		return true;
	}

	/** "held to Athulf", "over the nearest world" - why a fleet counts where it does, for the logs. */
	public static String why(CampaignFleetAPI fleet) {
		String id = stationId(fleet);
		if (id == null) return "nearest world";
		MarketAPI station = Global.getSector().getEconomy().getMarket(id);
		return "held to " + (station != null ? station.getName() : id);
	}

	/** Every armed fleet in range of the world, counted over it or not and why: "Infestation Swarm 310 FP threat [held to Athulf, not counted]". For the logs. */
	public static String roll(MarketAPI market) {
		StringBuilder sb = new StringBuilder();
		SectorEntityToken world = market != null ? market.getPrimaryEntity() : null;
		if (world == null || world.getContainingLocation() == null) return "";
		for (CampaignFleetAPI fleet : world.getContainingLocation().getFleets()) {
			if (fleet == null || !fleet.isAlive() || fleet.isExpired()) continue;
			if (fleet.getFleetPoints() <= 0f || fleet.getFaction() == null) continue;
			if (Misc.isTrader(fleet) || Misc.isSmuggler(fleet) || Misc.isScavenger(fleet)) continue;
			if (Misc.getDistance(fleet.getLocation(), world.getLocation()) > ThreatFleetOrders.ORBIT_HOLD_RANGE) continue;
			sb.append(sb.length() > 0 ? "; " : "").append(fleet.getName()).append(' ')
					.append((int) fleet.getFleetPoints()).append(" FP ").append(fleet.getFaction().getId())
					.append(" [").append(why(fleet)).append(over(fleet, market) ? "" : ", not counted").append(']');
		}
		return sb.toString();
	}
}
