package threatinc;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.Factions;

/**
 * Debug: a test save stocks the player's staging colony once, on load (the user, 2026-12-12: "give the
 * player staging planet loads of hulls and marines and supplies and fuel etc that way the test can try
 * sending out expeditions"). The switch is in the SAVE, not in the settings, so no other game is touched:
 * a persistent-data entry {@link #KEY} with the value {@link #PENDING}, added by hand to the save's
 * campaign.xml (docs/testing-harness.md, "A stocked staging colony"). It fires once and rewrites the
 * marker, so loading the save again adds nothing.
 */
public class ThreatDebugStock {

	public static final String KEY = "threatinc_debugStock";
	public static final String PENDING = "pending";

	public static final float MARINES = 50000f;
	public static final float ARMAMENTS = 50000f;
	public static final float FUEL = 300000f;
	public static final float SUPPLIES = 300000f;
	/** Fleet points of hulls landed for the player and moved to the staging colony. */
	public static final float HULLS_FP = 60000f;
	public static final float CREDITS = 20000000f;

	/** On load (ThreatIncModPlugin.onGameLoad): stocks the staging colony if the save asks for it. Always logged. */
	public static void onLoad() {
		Object marker = Global.getSector().getPersistentData().get(KEY);
		if (!PENDING.equals(marker)) return;
		org.apache.log4j.Logger log = Global.getLogger(ThreatDebugStock.class);
		try {
			stock(log);
		} catch (Throwable t) {
			// a debug aid never stops a save loading
			log.warn("[ThreatInc] Debug stock failed and stays pending: " + t, t);
		}
	}

	protected static void stock(org.apache.log4j.Logger log) {
		MarketAPI base = ThreatFactionView.stagingColony();
		if (base == null) {
			log.warn("[ThreatInc] Debug stock: the save asks for it but the player has no colony; left pending");
			return;
		}
		ThreatReserves.deposit(base.getId(), Commodities.MARINES, MARINES);
		ThreatReserves.deposit(base.getId(), Commodities.HAND_WEAPONS, ARMAMENTS);
		ThreatReserves.deposit(base.getId(), Commodities.FUEL, FUEL);
		ThreatReserves.deposit(base.getId(), Commodities.SUPPLIES, SUPPLIES);
		// the hulls land at the hull port (ThreatHulls.receive: losses rebuilt first), then move to the staging colony
		float before = ThreatHulls.shareFP(base);
		int units = (int) Math.ceil(HULLS_FP / ThreatHulls.unitFP());
		ThreatHulls.receive(Factions.PLAYER, units, "the debug stock");
		MarketAPI port = ThreatHulls.hullPort(Factions.PLAYER);
		if (port != null && port != base) ThreatHulls.moveHome(port.getId(), base, units * ThreatHulls.unitFP());
		if (Global.getSector().getPlayerFleet() != null) {
			Global.getSector().getPlayerFleet().getCargo().getCredits().add(CREDITS);
		}
		Global.getSector().getPersistentData().put(KEY, "done " + Global.getSector().getClock().getDateString());
		log.info("[ThreatInc] Debug stock at " + base.getName() + " (the player's staging colony): +" + (int) MARINES
				+ " marines, +" + (int) ARMAMENTS + " heavy armaments, +" + (int) FUEL + " fuel, +" + (int) SUPPLIES
				+ " supplies, hulls " + (int) before + " -> " + (int) ThreatHulls.shareFP(base) + " FP"
				+ (port != null && port != base ? " (moved from the hull port " + port.getName() + ")" : "")
				+ ", +" + (int) CREDITS + " credits; marines now " + (int) ThreatReserves.stock(base.getId(), Commodities.MARINES)
				+ ", fuel " + (int) ThreatReserves.stock(base.getId(), Commodities.FUEL)
				+ ", supplies " + (int) ThreatReserves.stock(base.getId(), Commodities.SUPPLIES));
	}
}
