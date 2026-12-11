package threatinc;

import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.BaseCampaignEventListener;
import com.fs.starfarer.api.campaign.BattleAPI;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.CargoAPI.CargoItemType;
import com.fs.starfarer.api.campaign.FleetEncounterContextPlugin;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.SectorEntityToken;
import com.fs.starfarer.api.campaign.SpecialItemData;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.fleet.FleetMemberAPI;
import com.fs.starfarer.api.impl.campaign.GateEntityPlugin;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.rulecmd.AddRemoveCommodity;
import com.fs.starfarer.api.impl.campaign.rulecmd.BaseCommandPlugin;
import com.fs.starfarer.api.impl.campaign.rulecmd.missions.GateCMD;
import com.fs.starfarer.api.util.Misc;
import com.fs.starfarer.api.util.Misc.Token;

/**
 * The Gate Control Fragment, brought over from Remnant Retribution when that mod was retired
 * (2026-12-08, the user): a fragment cut from the command core of a Remnant Nexus the player
 * destroys ({@link Salvage}) repairs one dormant Gate, skipping the Academy questline one gate
 * at a time.
 *
 * Used from data/campaign/rules.csv as a condition ("hasFragment", which shows the dialog
 * option) and as the action ("repair").
 *
 * The repair is what the questline grants, for a single gate: the global gates-active and
 * player-can-use flags are set (areGatesActive() / canUseGates() return true on the flag and
 * look for a Janus Device in cargo only when it is unset), but only this gate gets the scanned
 * flag and $canScanGates stays unset, so every other gate stays dormant until another fragment
 * is spent or the questline is done.
 */
public class ThreatincGateCMD extends BaseCommandPlugin {

	public static final String ITEM_ID = "threatinc_gate_fragment";

	/** Whether fragments drop: the setting, and Remnant Retribution (which drops its own) not enabled. */
	public static boolean enabled() {
		return ThreatIncConfig.gateFragments() && !Global.getSettings().getModManager().isModEnabled("remret");
	}

	@Override
	public boolean execute(String ruleId, InteractionDialogAPI dialog, List<Token> params, Map<String, MemoryAPI> memoryMap) {
		if (dialog == null || params.isEmpty()) return false;
		String command = params.get(0).getString(memoryMap);

		if ("hasFragment".equals(command)) {
			// a fragment already in the hold can be spent whatever the setting says now
			CargoAPI cargo = Global.getSector().getPlayerFleet().getCargo();
			return cargo.getQuantity(CargoItemType.SPECIAL, new SpecialItemData(ITEM_ID, null)) > 0;
		}

		if ("repair".equals(command)) {
			repair(dialog);
			return true;
		}

		return false;
	}

	/** Spends one fragment on the gate the dialog is open at: that gate alone comes online. */
	protected void repair(InteractionDialogAPI dialog) {
		SectorEntityToken gate = dialog.getInteractionTarget();
		CargoAPI cargo = Global.getSector().getPlayerFleet().getCargo();
		TextPanelAPI text = dialog.getTextPanel();

		// the fragment is consumed by the attunement
		cargo.removeItems(CargoItemType.SPECIAL, new SpecialItemData(ITEM_ID, null), 1);
		AddRemoveCommodity.addItemLossText(new SpecialItemData(ITEM_ID, null), 1, text);

		// the memory flags alone enable gate use; no Janus Device is granted (it
		// would sit in cargo as an item that cannot be removed)
		MemoryAPI global = Global.getSector().getMemoryWithoutUpdate();
		global.set(GateEntityPlugin.GATES_ACTIVE, true);
		global.set(GateEntityPlugin.PLAYER_CAN_USE_GATES, true);

		// only this gate is attuned
		gate.getMemoryWithoutUpdate().set(GateEntityPlugin.GATE_SCANNED, true);
		GateEntityPlugin.addGateScanned();
		GateCMD.notifyScanned(gate);

		ThreatIncConfig.log("Gate repaired with a control fragment: "
				+ (gate.getContainingLocation() == null ? gate.getName()
						: gate.getName() + " (" + gate.getContainingLocation().getName() + ")"));
	}

	/**
	 * Adds a fragment to the salvage of a battle in which the player destroyed a Remnant Nexus
	 * (one per station lost). Transient, added on every load (ThreatIncModPlugin).
	 */
	public static class Salvage extends BaseCampaignEventListener {
		public Salvage() {
			super(false);
		}

		@Override
		public void reportEncounterLootGenerated(FleetEncounterContextPlugin plugin, CargoAPI loot) {
			if (!enabled()) return;
			if (plugin == null || plugin.getBattle() == null || loot == null) return;
			BattleAPI battle = plugin.getBattle();
			if (!battle.isPlayerInvolved()) return;

			int nexusKills = 0;
			for (CampaignFleetAPI other : battle.getNonPlayerSideSnapshot()) {
				if (other.getFaction() == null) continue;
				if (!Factions.REMNANTS.equals(other.getFaction().getId())) continue;
				boolean stationFleet = other.isStationMode();
				for (FleetMemberAPI loss : Misc.getSnapshotMembersLost(other)) {
					if (stationFleet || loss.isStation()) nexusKills++;
				}
			}
			if (nexusKills <= 0) return;

			loot.addSpecial(new SpecialItemData(ITEM_ID, null), nexusKills);
			ThreatIncConfig.log("Gate Control Fragment recovered from Nexus wreckage (x" + nexusKills + ")");
		}
	}
}
