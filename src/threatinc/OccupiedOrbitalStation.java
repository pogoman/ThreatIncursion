package threatinc;

import com.fs.starfarer.api.impl.campaign.econ.impl.OrbitalStation;
import com.fs.starfarer.api.loading.IndustrySpecAPI;
import com.fs.starfarer.api.ui.TooltipMakerAPI;
import com.fs.starfarer.api.util.Misc;

/**
 * Vanilla's OrbitalStation (every orbital station, battlestation and star fortress) with the occupation's consumption
 * bar (the user, Agiel 2026-12-15: the swarm was eating a station whose card read "Disrupted: 9 days left" - "no it
 * isnt"). A station is claimed only while it is down and held down while claimed (ThreatOccupation.holdDown), so
 * vanilla's card showed a repair countdown that never ended. Here the bar reads "Consumed: N days left" and the tooltip
 * says so in place of vanilla's "until return to normal function". No fields but transients, XStream-aliased to
 * vanilla's name and set as the spec's plugin at load ({@link ThreatOccupation#registerPlugins}), so saves stay portable.
 */
public class OccupiedOrbitalStation extends OrbitalStation implements OccupiedIndustry {
	/** The swarm is eating the station now (never while vanilla is still building it). */
	private boolean eaten() {
		return !super.isBuilding() && ThreatOccupation.consuming(this);
	}
	// the card draws vanilla's build bar as the swarm's consumption, as the other Occupied plugins do
	@Override
	public boolean isBuilding() {
		return super.isBuilding() || ThreatOccupation.consuming(this);
	}
	/** Reads as upgrading while eaten, so the card writes no big Building label. */
	@Override
	public boolean isUpgrading() {
		return super.isUpgrading() || eaten();
	}
	/** Vanilla's own test on vanilla's own flags: whether the station can fight never reads the consumption or the tooltip's view of it. */
	@Override
	public boolean isFunctional() {
		return !super.isDisrupted() && !(super.isBuilding() && !super.isUpgrading());
	}
	/** Vanilla's own building flag, for ThreatOccupation (never isBuilding, which reads the consumption). */
	public boolean underConstruction() {
		return super.isBuilding();
	}
	/** Vanilla's shut-down refund reads the uneaten share of a part-eaten station (ThreatOccupation.refundCost). */
	@Override
	public float getBuildCost() {
		return ThreatOccupation.refundCost(this, super.getBuildCost());
	}
	@Override
	public float getBuildOrUpgradeProgress() {
		if (eaten()) return ThreatOccupation.consumeProgress(this);
		return super.getBuildOrUpgradeProgress();
	}
	@Override
	public String getBuildOrUpgradeProgressText() {
		if (eaten()) return ThreatOccupation.consumeText(this);
		return super.getBuildOrUpgradeProgressText();
	}
	@Override
	public String getBuildOrUpgradeDaysText() {
		if (eaten()) return ThreatOccupation.consumeDaysText(this);
		return super.getBuildOrUpgradeDaysText();
	}
	/**
	 * THE TOOLTIP TELLS THE TRUTH: vanilla writes "Operations disrupted! N days until return to normal function" for
	 * any disrupted industry, and an eaten station does not return. While its tooltip is built - and only then -
	 * an eaten station does not read as disrupted, and the line below stands in its place. Transient: XStream skips it.
	 */
	private transient boolean inTooltip;
	@Override
	public void createTooltip(IndustryTooltipMode mode, TooltipMakerAPI tooltip, boolean expanded) {
		inTooltip = true;
		try {
			super.createTooltip(mode, tooltip, expanded);
		} finally {
			inTooltip = false;
		}
	}
	@Override
	public boolean isDisrupted() {
		return super.isDisrupted() && !(inTooltip && eaten());
	}
	@Override
	protected void addRightAfterDescriptionSection(TooltipMakerAPI tooltip, IndustryTooltipMode mode) {
		super.addRightAfterDescriptionSection(tooltip, mode);
		if (mode != IndustryTooltipMode.NORMAL || !eaten()) return;
		tooltip.addPara("The Threat is consuming it: %s left.", 10f, Misc.getNegativeHighlightColor(), Misc.getHighlightColor(),
				ThreatOccupation.consumeDaysText(this));
	}
	/** No "Cancel upgrade" on a held card: the spec names no upgrade while consumed (ThreatOccupation.heldSpec). Transient: XStream skips it. */
	private transient IndustrySpecAPI heldSpec;
	@Override
	public IndustrySpecAPI getSpec() {
		if (heldSpec == null) heldSpec = ThreatOccupation.heldSpec(this, super.getSpec());
		return heldSpec;
	}
	/** Refused while held: it would refund the upgrade. */
	@Override
	public void cancelUpgrade() {
		if (ThreatOccupation.held(this)) return;
		super.cancelUpgrade();
	}
}
