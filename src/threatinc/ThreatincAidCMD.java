package threatinc;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CampaignFleetAPI;
import com.fs.starfarer.api.campaign.CargoAPI;
import com.fs.starfarer.api.campaign.FactionAPI;
import com.fs.starfarer.api.campaign.InteractionDialogAPI;
import com.fs.starfarer.api.campaign.OptionPanelAPI;
import com.fs.starfarer.api.campaign.TextPanelAPI;
import com.fs.starfarer.api.campaign.econ.MarketAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.impl.campaign.ids.Commodities;
import com.fs.starfarer.api.impl.campaign.ids.Factions;
import com.fs.starfarer.api.impl.campaign.rulecmd.AddRemoveCommodity;
import com.fs.starfarer.api.impl.campaign.rulecmd.BaseCommandPlugin;
import com.fs.starfarer.api.impl.campaign.rulecmd.FireAll;
import com.fs.starfarer.api.util.Misc;

/**
 * The station commander's HAND-OVER (docs/war-effort-rework.md section 5): docked at a
 * mobilised faction's colony, the player sees EVERY need the colony has ({@link ThreatNeeds},
 * the suspended ones included - their own fleet fought its way in) and hands over what they
 * carry toward one: an option per tier the hold covers, plus "all you carry" when that is more
 * than Max or less than Min. What is handed over leaves the fleet's cargo, lands exactly as a
 * convoy does (reserve deposit), and earns standing weighted by the purpose
 * ({@link ThreatAid#onDelivered}). Ship hulls are never in a hold; fleets are the board's.
 *
 * <p>Wired from rules.csv: the option sits at order 30 on the market's main menu (before Leave)
 * and in the station or base commander's comm-directory conversation, on rows that read the
 * market memory flag {@link ThreatAidMissionIntel#MEM_REQUEST}. Since 2026-10-24 {@code option}
 * (a PopulateOptions row of its own) sets that flag at the dialog itself - true at every NPC colony
 * of a mobilised faction, cleared elsewhere - and, when the ordered row has not fired yet, clears
 * the panel and re-fires PopulateOptions once so the option takes its place (an option a script
 * adds lands after Leave: the user, 2026-10-24); it logs the decision either way. Back re-fires
 * PopulateOptions without touching $menuState, so it returns to whichever menu the player came
 * from. Commands: {@code option}, {@code menu}, {@code deliver <commodityId> <tier>}, {@code back}.
 * {@code bombard} and {@code bombardConfirm} are the player's day of bombardment at a Threat army on a human world
 * (the user, 2026-12-08; ThreatGroundFronts.bombardLanding), offered under the world's military options (the user,
 * 2026-12-09): vanilla's menu on another faction's world (ThreatincMarketCMD.showDefenses slots it in above Go back;
 * under Nexerelin a NexPostShowDefenses row adds it), and on the player's own colony, which vanilla gives no military
 * options, a "Consider your military options" of its own while a landing stands there ({@code military}).
 * {@code bombardBack} returns to whichever of the two the player came from.
 */
public class ThreatincAidCMD extends BaseCommandPlugin {

	public static final String OPTION_MENU = "threatincAidDeliver";
	public static final String OPTION_HAND = "threatincAidHand_";
	public static final String OPTION_BACK = "threatincAidBack";
	/** The "all you carry" tier. */
	public static final int TIER_ALL = 3;
	/** Market memory: a Threat army stands on this human world for the player's fleet to bombard ({@link #option}; the ordered rule row reads it). */
	public static final String MEM_BOMBARD = "$threatinc_bombardLanding";
	public static final String OPTION_BOMBARD = "threatincBombardLanding";
	public static final String OPTION_BOMBARD_CONFIRM = "threatincBombardLandingConfirm";
	public static final String OPTION_BOMBARD_BACK = "threatincBombardLandingBack";
	/** The player's own colony's military options, offered only while a Threat landing stands on it. */
	public static final String OPTION_MILITARY = "threatincMilitaryOwn";
	/** Vanilla's military options (MarketCMD's marketConsiderHostile row) and their Go back. */
	public static final String VANILLA_MILITARY = "marketConsiderHostile";
	public static final String VANILLA_GO_BACK = "mktGoBack";
	public static final String BOMBARD_LABEL = "Prepare to bombard the Threat landing"; // vanilla's wording: Prepare opens the figures, Launch flies it (the user, 2026-12-18)

	@Override
	public boolean execute(String ruleId, InteractionDialogAPI dialog, List<Misc.Token> params,
			Map<String, MemoryAPI> memoryMap) {
		if (dialog == null || params == null || params.isEmpty()) return false;
		String command = params.get(0).getString(memoryMap);
		MarketAPI market = dialog.getInteractionTarget() != null
				? dialog.getInteractionTarget().getMarket() : null;
		if ("back".equals(command)) {
			dialog.getOptionPanel().clearOptions();
			FireAll.fire(null, dialog, memoryMap, "PopulateOptions");
			return true;
		}
		if (market == null) return false;
		if ("option".equals(command)) {
			option(dialog, market, memoryMap);
			return true;
		}
		if ("menu".equals(command)) {
			menu(dialog, market);
			return true;
		}
		if ("bombard".equals(command)) {
			bombardPrompt(dialog, market);
			return true;
		}
		if ("bombardConfirm".equals(command)) {
			bombardConfirm(dialog, market, memoryMap);
			return true;
		}
		if ("military".equals(command)) {
			military(dialog, market);
			return true;
		}
		if ("bombardBack".equals(command)) {
			toMilitary(dialog, market, memoryMap);
			return true;
		}
		if ("militaryOption".equals(command)) {
			// Nexerelin's military options (NexPostShowDefenses, the last step of its build): added last, below its Go back
			if (!ThreatGroundFronts.landingBombardable(market) || dialog.getOptionPanel().hasOption(OPTION_BOMBARD)) return false;
			dialog.getOptionPanel().addOption(BOMBARD_LABEL, OPTION_BOMBARD);
			gateBombard(dialog.getOptionPanel(), market);
			return true;
		}
		if ("deliver".equals(command) && params.size() > 2) {
			int tier = 0;
			try {
				tier = Integer.parseInt(params.get(2).getString(memoryMap));
			} catch (NumberFormatException e) {
				tier = 0;
			}
			deliver(dialog, market, params.get(1).getString(memoryMap), tier);
			return true;
		}
		return false;
	}

	protected static float carried(CargoAPI cargo, String commodityId) {
		if (Commodities.MARINES.equals(commodityId)) return cargo.getMarines();
		if (Commodities.FUEL.equals(commodityId)) return cargo.getFuel();
		if (Commodities.SUPPLIES.equals(commodityId)) return cargo.getSupplies();
		return cargo.getCommodityQuantity(commodityId);
	}

	protected static void remove(CargoAPI cargo, String commodityId, int quantity) {
		if (Commodities.MARINES.equals(commodityId)) {
			cargo.removeMarines(quantity);
			ThreatMarineXP.fleetRecount(); // vanilla's pool must learn the heads are gone, or the next purchase reads them Elite
		} else if (Commodities.FUEL.equals(commodityId)) cargo.removeFuel(quantity);
		else if (Commodities.SUPPLIES.equals(commodityId)) cargo.removeSupplies(quantity);
		else cargo.removeCommodity(commodityId, quantity);
	}

	/**
	 * Adds a dock line with its names in their colours (the user, 2026-10-24: "color code faction names in
	 * the tooltip dialog"): the world and its faction in the owner's colour, "Threat" in the swarm's, the
	 * figures highlighted. Whole words only, left to right, no overlaps - what LabelAPI.setHighlight needs.
	 */
	protected static void colour(TextPanelAPI text, String s, MarketAPI market, String... figures) {
		com.fs.starfarer.api.ui.LabelAPI label = text.addPara(s);
		if (label == null) return;
		List<Object[]> marks = new ArrayList<Object[]>();
		java.awt.Color owner = market != null && market.getFaction() != null ? market.getFaction().getBaseUIColor()
				: Misc.getHighlightColor();
		if (market != null) {
			mark(marks, s, market.getName(), owner);
			if (market.getFaction() != null) mark(marks, s, ThreatWarState.displayName(market.getFaction().getId()), owner);
		}
		mark(marks, s, "Threat", ThreatNotice.threatColor());
		for (String f : figures) mark(marks, s, f, Misc.getHighlightColor());
		if (marks.isEmpty()) return;
		java.util.Collections.sort(marks, new java.util.Comparator<Object[]>() {
			public int compare(Object[] a, Object[] b) { return ((Integer) a[0]).compareTo((Integer) b[0]); }
		});
		List<String> tokens = new ArrayList<String>();
		List<java.awt.Color> colours = new ArrayList<java.awt.Color>();
		int end = -1;
		for (Object[] mk : marks) {
			int at = (Integer) mk[0];
			String token = (String) mk[1];
			if (at < end) continue; // overlaps the one before (a figure inside a name)
			tokens.add(token);
			colours.add((java.awt.Color) mk[2]);
			end = at + token.length();
		}
		label.setHighlight(tokens.toArray(new String[0]));
		label.setHighlightColors(colours.toArray(new java.awt.Color[0]));
	}

	/** Every whole-word occurrence of the token in the line, as {index, token, colour}. */
	private static void mark(List<Object[]> marks, String s, String token, java.awt.Color c) {
		if (token == null || token.isEmpty()) return;
		int from = 0;
		while (from < s.length()) {
			int i = s.indexOf(token, from);
			if (i < 0) break;
			from = i + token.length();
			boolean startOk = i == 0 || !Character.isLetterOrDigit(s.charAt(i - 1));
			boolean endOk = from >= s.length() || !(Character.isLetterOrDigit(s.charAt(from)) || s.charAt(from) == ',');
			if (startOk && endOk) marks.add(new Object[] { i, token, c });
		}
	}

	/** The need's line at the dock: the situation, the three figures, what the player carries. */
	protected static String needLine(MarketAPI market, ThreatNeeds.Need n, int have) {
		String world = market.getName();
		String good = ThreatReserves.label(n.good);
		String goodCap = Character.toUpperCase(good.charAt(0)) + good.substring(1);
		String figures = n.figures(); // "6,000 to cover the gap, 12,000 to fill the depot"
		String lead;
		if (ThreatNeeds.HOLD.equals(n.purpose)) {
			lead = world + (n.overrun ? " is being overrun by " : " is losing the line to ")
					+ Misc.getWithDGS(Math.round(n.troops)) + " Threat troops.";
		} else if (ThreatNeeds.PUSH_BACK.equals(n.purpose)) {
			lead = "The line at " + world + " holds against " + Misc.getWithDGS(Math.round(n.troops)) + " Threat troops.";
		} else if (ThreatNeeds.ARM.equals(n.purpose)) {
			lead = world + "'s defenders burn " + String.format("%.1f", n.troops) + " heavy armaments a day.";
		} else if (ThreatNeeds.EXPEDITION.equals(n.purpose)) {
			lead = "The expedition" + (n.target != null ? " against " + n.target : "") + " waits at " + world + " for " + good + ".";
		} else {
			lead = world + "'s depot is " + (n.exhausted ? "out of " : "short of ") + good + ".";
		}
		String s = lead + " " + goodCap + ": " + figures + ". You carry " + Misc.getWithDGS(have) + ".";
		if (n.suspended) s += " The swarm holds the orbit: nothing lands but what you bring yourself.";
		return s;
	}

	/** Guards the one re-population {@link #option} may fire. */
	protected static boolean repopulating = false;

	/**
	 * Gates the hand-over option: sets the market memory flag the ordered rows read at an NPC
	 * colony of a mobilised faction (clears it elsewhere), re-fires PopulateOptions once if the
	 * ordered row has not added the option yet, and logs the decision so a missing option can be
	 * read off the log. The needs themselves are listed by {@link #menu}.
	 */
	protected void option(InteractionDialogAPI dialog, MarketAPI market, Map<String, MemoryAPI> memoryMap) {
		FactionAPI faction = market.getFaction();
		String why = null;
		if (faction == null || faction.isPlayerFaction()) why = "your own colony";
		else if (Factions.THREAT.equals(faction.getId())) why = "a hive";
		else if (!ThreatWarState.isAtWar(faction)) why = ThreatWarState.displayName(faction.getId()) + " is not mobilised";
		MemoryAPI mem = market.getMemoryWithoutUpdate();
		if (why == null) mem.set(ThreatAidMissionIntel.MEM_REQUEST, true);
		else mem.unset(ThreatAidMissionIntel.MEM_REQUEST);
		// a Threat army on the player's own colony: military options of its own to bombard it from (the user,
		// 2026-12-08 / 12-09); another faction's world offers it inside vanilla's (ThreatincMarketCMD.showDefenses)
		boolean bombard = ThreatGroundFronts.landingBombardable(market) && market.isPlayerOwned();
		if (bombard) mem.set(MEM_BOMBARD, true);
		else mem.unset(MEM_BOMBARD);
		OptionPanelAPI panel = dialog.getOptionPanel();
		boolean present = panel.hasOption(OPTION_MENU);
		// the dock menu only: a commander's conversation (the station / base gate rows) has no such option
		boolean atDock = dialog.getInteractionTarget() == null || dialog.getInteractionTarget().getActivePerson() == null;
		boolean bombardMissing = bombard && atDock && !panel.hasOption(OPTION_MILITARY);
		// the swarm over the world (the board's Space column): every colony action is locked
		// (the user, 2026-10-24: "when swarm holds the orbit ALL colony actions other than the
		// basic view info should be disabled"); the menu is rebuilt first so the lock lands
		// on every option whatever order the rules fired in (shape first, state last)
		boolean locked = Factions.THREAT.equals(ThreatGroundFronts.spaceHolder(market));
		if (!repopulating && ((why == null && !present) || locked || bombardMissing)) {
			// the flag was not set when the ordered row was read: build the menu again, once
			repopulating = true;
			try {
				panel.clearOptions();
				FireAll.fire(null, dialog, memoryMap, "PopulateOptions");
			} finally {
				repopulating = false;
			}
			present = panel.hasOption(OPTION_MENU);
			if (why == null && !present) {
				// the ordered row still did not fire: the option goes in where it can
				panel.addOption("Deliver aid for the war effort", OPTION_MENU);
				ThreatIncConfig.log("Dock aid option at " + market.getName()
						+ ": the ordered rule did not fire with the flag set - added last");
			}
			if (bombardMissing && !panel.hasOption(OPTION_MILITARY)) {
				panel.addOption("Consider your military options", OPTION_MILITARY);
				ThreatIncConfig.log("Dock military option at " + market.getName()
						+ ": the ordered rule did not fire with the flag set - added last");
			}
		}
		if (locked && !repopulating) lockOptions(panel, market);
		if (!repopulating) {
			ThreatIncConfig.log("Dock aid option at " + market.getName() + ": " + (why == null
					? "offered, " + ThreatNeeds.of(market).size() + " need(s)" : "none - " + why));
		}
	}

	/**
	 * Vanilla's dock actions, locked while the swarm holds the orbit; Leave, the text and the comm
	 * directory stay, and repairs are locked with the rest (the user, 2026-12-07: comms were blocked
	 * and repairs allowed, "which makes no sense" - a call needs no dock, a dockyard does).
	 */
	protected static final String[] DOCK_ACTIONS = { "marketVisitBar", "marketOpenCargo", "marketOpenCoreUI",
			"marketOpenFleet", "marketOpenRefit", "marketRepair", VANILLA_MILITARY, OPTION_MILITARY, OPTION_MENU };

	/** Greys every dock action present with the one reason: the swarm holds the orbit. */
	protected static void lockOptions(OptionPanelAPI panel, MarketAPI market) {
		String why = "The swarm holds the orbit over " + market.getName()
				+ ": nothing docks until it is lifted. Defend on the war board.";
		int n = 0;
		for (String id : DOCK_ACTIONS) {
			if (!panel.hasOption(id)) continue;
			panel.setEnabled(id, false);
			panel.setTooltip(id, why);
			n++;
		}
		ThreatIncConfig.log("Dock at " + market.getName() + " locked: the swarm holds the orbit (" + n + " actions) - in range: "
				+ ThreatOrbit.roll(market));
	}

	protected void menu(InteractionDialogAPI dialog, MarketAPI market) {
		TextPanelAPI text = dialog.getTextPanel();
		OptionPanelAPI options = dialog.getOptionPanel();
		options.clearOptions();
		CargoAPI cargo = Global.getSector().getPlayerFleet().getCargo();
		FactionAPI faction = market.getFaction();
		String factionName = faction != null ? ThreatWarState.displayName(faction.getId()) : "port";
		List<ThreatNeeds.Need> needs = ThreatNeeds.of(market);
		boolean any = false;
		List<String> seen = new ArrayList<String>();
		List<String> enabled = new ArrayList<String>();
		List<String[]> tips = new ArrayList<String[]>();
		for (ThreatNeeds.Need n : needs) {
			any = true;
			if (n.isFleets()) {
				colour(text, market.getName() + (n.strike ? " is outweighed by a Threat strike in flight: "
						: "'s orbit is held by the swarm: ") + "it asks for warships, not freighters - "
						+ Misc.getWithDGS(Math.round(n.min)) + " fleet points to lift it. Defend on the war board.",
						market, Misc.getWithDGS(Math.round(n.min)));
				continue;
			}
			// ship hulls are never in a hold (vanilla's meta commodity): they sail from the player's hull port
			if (Commodities.SHIPS.equals(n.good)) {
				colour(text, "The " + factionName + " is short of " + n.shown(n.min) + " ship hulls to rebuild its navy. "
						+ "Ship hulls sail from your hull port by convoy: Aid on the war board.", market, n.shown(n.min));
				continue;
			}
			if (seen.contains(n.good)) continue; // one hand-over a good (an expedition short of both reads twice)
			seen.add(n.good);
			int have = (int) carried(cargo, n.good);
			colour(text, needLine(market, n, have), market, n.shown(n.min), n.shown(n.med), n.shown(n.max),
					Misc.getWithDGS(have));
			float[] tiers = { n.min, n.med, n.max };
			int offered = 0;
			float last = -1f;
			for (int t = 0; t < 3; t++) {
				int qty = Math.round(tiers[t]);
				if (qty < 1 || qty > have || qty == last) continue;
				last = qty;
				options.addOption("Hand over " + Misc.getWithDGS(qty) + " " + ThreatReserves.label(n.good)
						+ " (" + n.tierWord(t) + ")", OPTION_HAND + n.good + "_" + t);
				enabled.add(OPTION_HAND + n.good + "_" + t);
				offered++;
			}
			String allId = OPTION_HAND + n.good + "_" + TIER_ALL;
			if (have > 0 && (have > Math.round(n.max) || offered == 0)) {
				options.addOption("Hand over " + Misc.getWithDGS(have) + " " + ThreatReserves.label(n.good)
						+ " (all you carry)", allId);
				enabled.add(allId);
			} else if (have <= 0) {
				options.addOption("Hand over " + ThreatReserves.label(n.good), allId);
				tips.add(new String[] { allId, "You carry none." });
			}
		}
		if (!any) {
			text.addPara("The station commander has nothing to ask of you.");
		}
		options.addOption("Back", OPTION_BACK);
		// shape first, state last (CLAUDE.md): every setEnabled / setTooltip after the last addOption
		for (String[] tip : tips) {
			options.setEnabled(tip[0], false);
			options.setTooltip(tip[0], tip[1]);
		}
		options.setShortcut(OPTION_BACK, org.lwjgl.input.Keyboard.KEY_ESCAPE, false, false, false, true);
	}

	// ------------------------------------------------------------------
	// the player bombards a Threat landing (the user, 2026-12-08)
	// ------------------------------------------------------------------

	/** Troops the player's day at the landing takes: the fleet's rate (ThreatGroundFronts.landingBombardTroops), as far as the fuel in the tanks pays at fuelPerStratum a troop - a hive's tac day's rule. */
	protected static float bombardTroops(MarketAPI market, CampaignFleetAPI fleet) {
		float troops = ThreatGroundFronts.landingBombardTroops(market, fleet.getFleetPoints());
		float per = ThreatGroundFronts.fuelPerStratum();
		return per > 0f ? Math.min(troops, fleet.getCargo().getFuel() / per) : troops;
	}

	/** Whole fuel the day burns: its troops x fuelPerStratum, rounded up as a hive's (ThreatincMarketCMD.fuelFor). */
	protected static int bombardFuel(MarketAPI market, CampaignFleetAPI fleet) {
		return Math.max(0, (int) Math.ceil(bombardTroops(market, fleet) * ThreatGroundFronts.fuelPerStratum() - 0.001f));
	}

	/**
	 * Standing a day at the landing earns with the world's owner when it is another faction's (the user,
	 * 2026-12-09: "every time you bombard threat and its another factions front, you should gain like small
	 * amount of rep with them based on size of bombardment"): the fuel the day pours, priced as aid at that
	 * market (ThreatAid.standingFor - the one rate, on its square-root curve), times landingBombardRepMult.
	 * 0 on the player's own colony and the swarm's.
	 */
	protected static float bombardStanding(MarketAPI market, int fuel) {
		if (market == null || fuel <= 0 || market.isPlayerOwned()) return 0f;
		String owner = market.getFactionId();
		if (owner == null || Factions.THREAT.equals(owner) || Factions.PLAYER.equals(owner)) return 0f;
		float mult = ThreatIncConfig.landingBombardRepMult();
		return mult > 0f ? ThreatAid.standingFor(market, Commodities.FUEL, fuel) * mult : 0f;
	}

	/** Why the player's fleet cannot fly a day at the landing now, or null: the Threat holds the space, the day's lock, the fuel. */
	protected static String bombardBlocked(MarketAPI market, CampaignFleetAPI fleet) {
		if (!ThreatGroundFronts.landingBombardable(market)) return "No Threat landing stands here.";
		if (ThreatGroundFronts.threatHoldsSpace(market)) return "The Threat holds the space over this world.";
		if (ThreatGroundFronts.bombardLocked()) return "Your forces need a day to organize another bombardment.";
		if (fleet.getCargo().getFuel() < Math.max(1, Math.round(ThreatGroundFronts.fuelPerStratum()))) return "Not enough fuel.";
		return null;
	}

	/** Greys Bombard the Threat landing in a military menu while no day can be flown, with why ({@link #bombardBlocked}; the user, 2026-12-18: just after a bombardment the menu offered another). Last, after every option is added. */
	protected static void gateBombard(OptionPanelAPI options, MarketAPI market) {
		if (options == null || !options.hasOption(OPTION_BOMBARD)) return;
		String why = bombardBlocked(market, Global.getSector().getPlayerFleet());
		if (why == null) return;
		options.setEnabled(OPTION_BOMBARD, false);
		options.setTooltip(OPTION_BOMBARD, why);
	}

	/** The player's own colony's military options: the landing's troops, Bombard, and vanilla's Go back to the dock. */
	protected void military(InteractionDialogAPI dialog, MarketAPI market) {
		OptionPanelAPI options = dialog.getOptionPanel();
		ThreatGroundFronts.GroundFront front = ThreatGroundFronts.getFront(market.getId());
		if (front != null) {
			dialog.getTextPanel().addPara("%s Threat troops stand on " + market.getName() + ".", Misc.getHighlightColor(),
					Misc.getWithDGS((int) front.marines));
		}
		options.clearOptions();
		options.addOption(BOMBARD_LABEL, OPTION_BOMBARD);
		options.addOption("Go back", VANILLA_GO_BACK);
		// shape first, state last (CLAUDE.md)
		gateBombard(options, market);
		options.setShortcut(VANILLA_GO_BACK, org.lwjgl.input.Keyboard.KEY_ESCAPE, false, false, false, true);
	}

	/**
	 * Back to the military options the bombardment was opened from: the own colony's (#military), or vanilla's
	 * on another faction's world, re-selected as the player would (the dialog's own way: $option in local
	 * memory, then FireBest DialogOptionSelected), so whichever menu owns that world - ours, vanilla's,
	 * Nexerelin's - builds it.
	 */
	protected void toMilitary(InteractionDialogAPI dialog, MarketAPI market, Map<String, MemoryAPI> memoryMap) {
		if (market.isPlayerOwned()) {
			military(dialog, market);
			return;
		}
		MemoryAPI local = memoryMap != null ? memoryMap.get(com.fs.starfarer.api.campaign.rules.MemKeys.LOCAL) : null;
		if (local == null) {
			dialog.getOptionPanel().clearOptions();
			FireAll.fire(null, dialog, memoryMap, "PopulateOptions");
			return;
		}
		local.set("$option", VANILLA_MILITARY, 0);
		com.fs.starfarer.api.impl.campaign.rulecmd.FireBest.fire(null, dialog, memoryMap, "DialogOptionSelected");
	}

	/** The day before it is flown: the troops it takes, the fuel it burns. */
	protected void bombardPrompt(InteractionDialogAPI dialog, MarketAPI market) {
		TextPanelAPI text = dialog.getTextPanel();
		OptionPanelAPI options = dialog.getOptionPanel();
		CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
		java.awt.Color h = Misc.getHighlightColor();
		float fp = fleet.getFleetPoints();
		ThreatGroundFronts.GroundFront front = ThreatGroundFronts.getFront(market.getId());
		float troops = front != null ? front.marines : 0f;
		text.addPara("A day of bombardment by your %s fleet points destroys %s of %s Threat troops.", h,
				Misc.getWithDGS((int) fp), Misc.getWithDGS((int) Math.floor(bombardTroops(market, fleet))),
				Misc.getWithDGS((int) troops));
		if (ThreatGroundFronts.underPlayerFire(market, fp)) {
			text.addPara("The Threat troops go to ground under fire: %s of the losses.", h,
					Math.round(ThreatIncConfig.groundLossMult() * 100f) + "%");
		}
		text.addPara("The bombardment requires %s fuel. You have %s fuel.", h,
				Misc.getWithDGS(bombardFuel(market, fleet)), Misc.getWithDGS((int) fleet.getCargo().getFuel()));
		float standing = bombardStanding(market, bombardFuel(market, fleet));
		if (Math.round(standing) >= 1 && market.getFaction() != null) {
			com.fs.starfarer.api.ui.LabelAPI line = text.addPara("Standing with " + ThreatWarState.displayName(market.getFactionId())
					+ ": " + ThreatAid.standingText(standing) + ".");
			line.setHighlight(ThreatWarState.displayName(market.getFactionId()), ThreatAid.standingText(standing));
			line.setHighlightColors(market.getFaction().getBaseUIColor(), h);
		}
		options.clearOptions();
		options.addOption("Launch bombardment", OPTION_BOMBARD_CONFIRM);
		options.addOption("Back", OPTION_BOMBARD_BACK);
		// shape first, state last (CLAUDE.md)
		String why = bombardBlocked(market, fleet);
		if (why != null) {
			options.setEnabled(OPTION_BOMBARD_CONFIRM, false);
			options.setTooltip(OPTION_BOMBARD_CONFIRM, why);
		}
		options.setShortcut(OPTION_BOMBARD_BACK, org.lwjgl.input.Keyboard.KEY_ESCAPE, false, false, false, true);
	}

	/** Flies the day: the fuel, the troops (ThreatGroundFronts.bombardLanding), the day's lock, vanilla's tac-bomb explosions over the world (MarketCMD.addBombardVisual); then back to the military options (#toMilitary). */
	protected void bombardConfirm(InteractionDialogAPI dialog, MarketAPI market, Map<String, MemoryAPI> memoryMap) {
		TextPanelAPI text = dialog.getTextPanel();
		CampaignFleetAPI fleet = Global.getSector().getPlayerFleet();
		if (bombardBlocked(market, fleet) != null) {
			bombardPrompt(dialog, market);
			return;
		}
		float troops = bombardTroops(market, fleet);
		int fuel = bombardFuel(market, fleet);
		fleet.getCargo().removeFuel(fuel);
		float standing = bombardStanding(market, fuel);
		float loss = ThreatGroundFronts.bombardLanding(market, fleet.getFleetPoints(), troops);
		ThreatGroundFronts.lockBombard();
		com.fs.starfarer.api.impl.campaign.rulecmd.salvage.MarketCMD.addBombardVisual(market.getPrimaryEntity());
		AddRemoveCommodity.addCommodityLossText(Commodities.FUEL, fuel, text);
		ThreatGroundFronts.GroundFront front = ThreatGroundFronts.getFront(market.getId());
		if (ThreatGroundFronts.isThreatOwned(front)) {
			text.addPara("%s Threat troops destroyed, %s left.", Misc.getHighlightColor(),
					Misc.getWithDGS(Math.round(loss)), Misc.getWithDGS((int) front.marines));
		} else {
			text.addPara("The Threat landing on " + market.getName() + " is destroyed.", ThreatNotice.goodColor());
		}
		// vanilla's own relationship line in the text panel (ThreatAid.rep with the panel)
		if (standing > 0f) {
			ThreatAid.rep(market.getFactionId(), standing, text);
			ThreatIncConfig.log("Landing bombarded at " + market.getName() + " (" + market.getFactionId() + "): "
					+ fuel + " fuel, " + Math.round(loss) + " troops, rep +" + standing);
		}
		toMilitary(dialog, market, memoryMap);
	}

	protected void deliver(InteractionDialogAPI dialog, MarketAPI market, String commodityId, int tier) {
		TextPanelAPI text = dialog.getTextPanel();
		CargoAPI cargo = Global.getSector().getPlayerFleet().getCargo();
		List<ThreatNeeds.Need> needs = ThreatNeeds.of(market);
		ThreatNeeds.Need need = ThreatNeeds.find(needs, null, commodityId);
		int have = (int) carried(cargo, commodityId);
		int qty = tier >= TIER_ALL || need == null ? have : Math.min(have, Math.round(need.tier(tier)));
		if (qty <= 0 || Commodities.SHIPS.equals(commodityId)) {
			text.addPara("Nothing changes hands.");
			menu(dialog, market);
			return;
		}
		int idx = ThreatAid.index(commodityId);
		float[] handed = new float[ThreatReserves.AID_COMMODITIES.length];
		if (idx >= 0) handed[idx] = qty;
		// the standing weight is read before the goods land: what they serve, and what is surplus
		float[] weights = ThreatNeeds.purposeWeights(market, handed);
		boolean overMax = need != null && qty > Math.round(need.max);
		remove(cargo, commodityId, qty);
		ThreatReserves.deposit(market.getId(), commodityId, qty);
		int marines = Commodities.MARINES.equals(commodityId) ? qty : 0;
		int armaments = Commodities.HAND_WEAPONS.equals(commodityId) ? qty : 0;
		int fuel = Commodities.FUEL.equals(commodityId) ? qty : 0;
		int supplies = Commodities.SUPPLIES.equals(commodityId) ? qty : 0;
		text.addPara("Handed over: " + Misc.getWithDGS(qty) + " " + ThreatReserves.label(commodityId));
		text.highlightInLastPara(ThreatNotice.goodColor(), Misc.getWithDGS(qty));
		ThreatAid.onDelivered(market, market.getFactionId(), marines, armaments, fuel, supplies, 0,
				false, text, weights);
		menu(dialog, market);
	}
}
