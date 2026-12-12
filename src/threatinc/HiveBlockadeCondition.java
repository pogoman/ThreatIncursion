package threatinc;

import java.awt.Color;

import com.fs.starfarer.api.impl.campaign.econ.BaseMarketConditionPlugin;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

/**
 * BLOCKADED, on a hive world (docs/ground-war.md "Blockade"): human warships
 * hold its orbit. Display only - the cut is ThreatBlockade.syncHive's, taken
 * off the stock's imports by ThreatColonyUpkeep, and vanilla's blockade penalty off
 * the world's accessibility by ThreatColonyManager.applyHiveAccessibility (-60%, -30%
 * at even strength; the user, 2026-12-12).
 */
public class HiveBlockadeCondition extends BaseMarketConditionPlugin {

	@Override
	public boolean hasCustomTooltip() {
		return true;
	}

	@Override
	protected void createTooltipAfterDescription(TooltipMakerAPI tooltip, boolean expanded) {
		if (market == null) return;
		float cut = market.getMemoryWithoutUpdate().getFloat(ThreatBlockade.HIVE_KEY);
		Color h = Misc.getHighlightColor();
		tooltip.addPara("Accessibility %s", 10f, h, ThreatColonyManager.signedPct(-ThreatColonyManager.hiveBlockadePenalty(market)));
		tooltip.addPara("Stock imports cut %s", 3f, h, Math.round(cut * 100f) + "%");
	}
}
