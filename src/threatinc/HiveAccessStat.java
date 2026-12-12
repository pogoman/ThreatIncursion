package threatinc;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.combat.StatBonus;

/**
 * A hive world's accessibility stat: vanilla's StatBonus, except that it refuses vanilla's distance
 * line ("Proximity to / Isolation from other colonies", core_base) while the world is the Threat's.
 * The swarm density is the hive's only distance figure (the user, 2026-10-27 and 2026-12-12: "for
 * the threat it makes zero sense ... it certainly should not"). Lifting the line never worked:
 * vanilla writes it in CommodityMarketData's constructor, for every market of the group, between
 * reading that market's shipping for exports and for imports, and no mod code runs in between.
 * So the write itself is refused here (docs/hive-supply-lines.md, section 4).
 */
public class HiveAccessStat extends StatBonus {

	/** Vanilla's distance line on the accessibility stat (CommodityMarketData.computeBaseAccessibility). */
	public static final String DISTANCE_LINE = "core_base";

	/** Writes of the line refused in this session, all worlds (not saved): proof that vanilla still tries. */
	public static int refused = 0;

	/** The world this stat belongs to: the line is refused only while it is the Threat's. */
	protected MarketAPI market;

	public HiveAccessStat() {
	}

	public HiveAccessStat(MarketAPI market) {
		this.market = market;
	}

	/** Whether a write under this id is vanilla's distance line on a world the swarm holds. */
	protected boolean refuses(String source) {
		return DISTANCE_LINE.equals(source) && ThreatStrata.has(market);
	}

	@Override
	public void modifyFlatAlways(String source, float value, String desc) {
		if (refuses(source)) {
			refused++;
			return;
		}
		super.modifyFlatAlways(source, value, desc);
	}

	@Override
	public void modifyFlat(String source, float value, String desc) {
		if (refuses(source)) {
			refused++;
			return;
		}
		super.modifyFlat(source, value, desc);
	}

	/**
	 * Puts a refusing stat on the market in place of its plain one, carrying every line over but the
	 * distance line. Market.accessibilityMod is protected with no setter, so it is set through
	 * method handles on java.lang.reflect.Field (no reflection type is named here). Throws when the
	 * game does not allow it or a game update renamed the field; the caller falls back.
	 */
	public static void install(MarketAPI market) throws Throwable {
		StatBonus old = market.getAccessibilityMod();
		if (old instanceof HiveAccessStat) return;
		HiveAccessStat mine = new HiveAccessStat(market);
		mine.applyMods(old);
		mine.unmodifyFlat(DISTANCE_LINE);
		Class<?> fieldClass = Class.forName("java.lang.reflect.Field", false, Class.class.getClassLoader());
		MethodHandles.Lookup lookup = MethodHandles.lookup();
		MethodHandle getDeclaredField = lookup.findVirtual(Class.class, "getDeclaredField",
				MethodType.methodType(fieldClass, String.class));
		MethodHandle setAccessible = lookup.findVirtual(fieldClass, "setAccessible",
				MethodType.methodType(void.class, boolean.class));
		MethodHandle set = lookup.findVirtual(fieldClass, "set",
				MethodType.methodType(void.class, Object.class, Object.class));
		Object field = null;
		for (Class<?> c = market.getClass(); c != null && field == null; c = c.getSuperclass()) {
			try {
				field = getDeclaredField.invoke(c, "accessibilityMod");
			} catch (NoSuchFieldException e) {
				// not declared on this class: look at its parent
			}
		}
		if (field == null) throw new NoSuchFieldException("accessibilityMod on " + market.getClass().getName());
		setAccessible.invoke(field, true);
		set.invoke(field, market, mine);
		if (market.getAccessibilityMod() != mine) throw new IllegalStateException("the market kept its own stat");
	}
}
