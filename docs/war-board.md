# The Abyssal War board (`ThreatWarBoard.java`)

The sector-wide status screen for the incursion. It is the large description of
`ThreatIncursionIntel`, a permanent Major Events entry named "The Abyssal War" that
exists from the incursion's start until `ThreatIncursionIntel.isEradicated()` (no infested
system, no seeding swarm in transit, no expedition in flight). The per-system
`InfestedSystemIntel` entries are hidden (`isHidden()` true) but kept for the commission
machinery and as map anchors.

The board **reads only**. Every figure comes from state the simulation already keeps; the only
new arithmetic is the priority score, "systems within reach" (billed reach off), distances, a
system's share of its upkeep paid, and the hive supply model. `design/war-effort/Round2.dc.html`
is the layout it implements.

## Layout, top to bottom

1. **Header** (custom panel): crest, title in Orbitron, cycle/day line, and the phase bar with
   its three stage labels (Awakened / Strike-capable / Core worlds in reach) driven by
   `IncursionManager.getPhase()`, which is capability-based and can regress. Phase 3 also
   requires a strikeable size-6+ world within the armada-capable hive's fuel range
   (`coreWorldInReach`, the same gate `pickStrikeTarget` applies) - so "Core worlds in reach"
   is literally true, and cutting a hive's fuel can push the phase back.
2. **Totals strip** (custom panel, label/value pairs): known systems, hive worlds, swarm fleet
   sighted, expeditions out, sieges in, hives burned. Mass and missions went 2026-10-30.
3. **Notes and Age** (`ThreatObjectives`, 2026-10-30 15:00-16:00; the user: "tactical objectives table
   sorting top producers by priority" -> "just new second last column on the threat colony board,
   Notes" -> "notes should be updated by what scout finds ... Scout lost / Size 8 Fuel Production /
   Low strata mass (8000) / Isolated ... things of tactical value"): the ledger's **Notes** column
   (`Cols.NOTES`; the table lived 15:09-15:24), the note ending with its age "(25d)" (`ageText`: days since
   the player's report, `Report.age`, or a newer lost party; the Age column of 16:00-17:50, `Cols.AGE`, is 0
   width - it read "-" on every row for a reason never found). Every note reads the player's report of the system
   (`ThreatIntel.report(PLAYER, ...)`, the newest of the player's own and every Cooperative faction's;
   written daily for every observer with eyes there, `ThreatIntel.advanceDay`, and by a scout home) -
   never the live world. **The cell (16:30, the user: "Each entry should read Worlds: x, Mass: y Remark:
   Size 8 Fuel Production or Remark: Starving, Remark: Feeding")**: `cellText` = "Worlds: 3, Mass: 24,000,
   Remark: Size 8 Fuel Production" - the worlds count (the Worlds column went the same minute, width
   0), the strata mass as the report saw it, and ONE remark (`remark`), the most important: "Scout lost"
   (a party sent there lost since the last look, `ThreatIntel.markLost` from
   `ThreatScouts.Sorties.onLost`), "Never scouted", "Strike staging" (the report recorded swarms massing,
   `Report.worldStaging`; never the offensive's live plan - 15:45, "kinda cheating. fog of war"; the
   Strikes column counts expeditions in flight, so a staging has a remark and an empty Strikes cell
   until it sails), "Starving" (a Core starving when seen, `Report.worldFed`), the system's largest
   producer "Size 8 Fuel Production" / "Refining" / "Mining" (`Report.made`, fuel before metals before
   ore at a size, always with the size - old reports are backfilled on load, `ThreatIntel.backfill`),
   "Feeding" (a Core fed in full when seen). A seeded system reads "Remark: Seeded" / "Colonizing".
   Isolated, low mass and the top / next-producer objectives went ("dont worry about isolated etc
   player can figure that out via map"). Colours: a loss red, a staging the Threat's, nothing known
   grey. The row tooltip (`addTooltip`): the loss, the last look, one line a world as seen (size,
   strata, producers, Core state, FP massing); its live mass and growth / starving lines went. Colours: a loss red, a
   staging the Threat's, nothing known grey. The row tooltip (`addTooltip`) carries the notes, the loss,
   the last look, each objective's reasoning and the sat bomb's fuel / strata / days for the player's
   fleet (`ThreatSatBomb.price`); its live mass and growth / starving lines went. **Scout** floats on
   every row beside Map and Attack (`addLedgerButtons`, `ThreatFactionView.BUTTON_SCOUT`: a party of
   scoutFleetPoints from the nearest colony that can raise one, `ThreatScouts.playerRecon`; greyed with
   `scoutOffReason`). What breaks when the world is offline - every known importer left to the next-largest known
   source counted starving (two or more units short by `ThreatColonyManager.coreDemand`, or no source
   left) or holding (one short). Sorted by effect (starve x3 + hold, fuel +1). Availability is a broadcast of the largest single source (hive-economy.md), which is why
   the largest producer is the objective and the next-largest the follow-up.
   **Ledger**: stock table, one row per known system, **nearest first** (`Entry.coreLY`, never seen a
   core last, then score). **Since 2026-10-30 (the user: "a lot of the information here should not be
   shown as it is real time information") the ledger shows what the scouts know:** Distance (ly to the
   nearest major inhabited world, the first column since 15:00 - the Priority score column, the Core
   (ly) column and the Swarm fleet column are gone: "never accurate given defense fleets are absorbed
   when idle"; the strip's Swarm fleet figure and the tiles' Swarm fleet line went with it, the tiles'
   Strata line reads the report's strata, never the live figure), System, Worlds (a count), Strikes (count), Activity (crests, drawn: every siege
   expedition, task force, intercept, Support or Defend sortie, front run and ground front against
   the system - as many as fit the column), Supply (commodity icons,
   drawn, what the scouts saw it produce), Notes (above), **Actions** (since 2026-10-30 13:30: Attack, the
   player board's order - the fleet deployed at the nearest player colony sails against the system,
   `IncursionManager.attackBase` / `attackBlockReason` - and Map, which selects the system on the map;
   `ThreatWarBoard.addLedgerButtons`, floated after the front buttons; the player tab's own "Known
   hive systems" table went the same day). Mass, the Cores' state (with its trend
   glyph), Reach ("cant the threat sail as far as they like fuel permitting") and Flow are gone -
   their `Cols` widths are 0 and every cell and tooltip is guarded by `c.has`. The Threat/reason
   column was removed for space. No hover tooltip on a row since 2026-10-31 evening (`addRowTooltip` and the
   objectives block are gone - the user: "a dialog pops up with all this cheating information get rid of it");
   the header tooltips stay. Clicking a row selects the system (`tableRowClicked` with a String id).
4. **Selected system heading**, then that system's **Ground fronts table** (2026-09-05, shared
   with the faction view - `ThreatWarBoard.addFronts(rows, tableFaction)` - the System column went 2026-10-30 evening; the
   hive view passes `frontRowsIn(selected)` and no System column, a faction view passes
   `frontRowsFor(factionId)` - its own landings plus the swarm's landings on its worlds - with
   one). Shown only while the selection has a front; other systems' fronts show as crests in
   Activity. Columns, every figure from `ThreatGroundFronts`' readout helpers so the table
   quotes what the tick does: Force (owner in its colour, "You"), World, [System],
   Attackers (effective strength), Defenders (the world's figure), Disruption (the besieged world's military
   structures' disruption over the suppress cap, averaged, as a percentage - `disruptionFraction` over `militaryStructures`: never the port), State
   (holding / grinding / foothold), Strata `N` on a hive (the strata it still stands on; a table with a colony's front is headed Held and a colony's cell reads `held/size` districts - `heldCell`), Stance (push / regrouping / dug in),
   Attrition ("N / day" - troops a day at the current stance and supply, `attritionPer30Days` over
   `perDay`; every player-facing loss figure in the mod is a rate a day), Counter
   (days to the next counter-attack, green when the front would repel it now,
   `counterAttackRepelled`), Arms (days of armaments, "dry" red), ETA (days until this side takes the next layer, "-" while the
   line stands or moves against it; named Objective until 2026-10-31), Objective (what the next district decides for this side - our landing's next claim, or our world's next
   reclaim, in our colour;
   the layer itself with no structure decided, "Extermination" for the side holding every layer - "Consume" for the swarm with all taken, since it never takes the world; the world with none lost; `ThreatOccupation.nextClaim` / `nextRelease`, `landingObjective` / `worldObjective`, 2026-10-31), Victory ("~N d" until this side wins the world - `victoryDays`), Space (who holds the space over the world in their colour, grey "Empty" when
   nothing armed is there - `ThreatGroundFronts.spaceHolder`, the faction with the most armed
   points within `ORBIT_HOLD_RANGE`). The row tooltip is the arithmetic, one line per fact (`addFrontTooltip`):
   strength = troops x entrenchment x supply; defenders and the hold / grind requirements;
   which structures are disrupted and for how long (the defenders' whole "reinforcement");
   armaments, burn and days; losses and why; the next counter-attack's figures and outcome
   (repelled / costs N marines and a stratum / overrun); the push in progress or what one
   would cost; what the front wants brought. Click = the colony screen (`ROW_MARKET`).
   **A front the player can order took two rows until 2026-10-30 evening** (user's layout, 2026-09-06; one row since, its stance toggle in an Actions column - "The Domain table" below): the entry,
   then an empty row - same tooltip, same click - that its buttons float over, left to right:
   **Push** / **Dig in** (whichever the front is not doing - a front that lands able to hold
   is already pushing, `ThreatGroundFronts.autoPush`; `BUTTON_PUSH` / `BUTTON_ENTRENCH`
   -> `ThreatGroundFronts.orderPush` / `orderEntrench`, gated by `pushBlockReason` - holding
   strength - and `entrenchBlockReason`; the confirm quotes days, casualties, losses and burn),
   **Supply** (gated by `ThreatConvoys.supplyBlockReason`, which since 2026-09-05 also refuses
   when the front wants nothing or no base has anything to send - the "wants nothing" gate
   is skipped at the Max load tier, below), **Support** (Escort until
   2026-09-06), **Defend** (2026-09-07: the same station, bombarding only while the front
   cannot hold; `BUTTON_DEFEND` -> `ThreatFleetOrders.dispatchDefend`), **Pull out**. No
   Actions column: the columns share the whole width. `Fronts.buttonRows` holds each front's
   button-row index and `rowCount` the table's total, so `addFrontButtons` anchors a row's
   buttons `belowLeft` of the table panel by `(rowCount - index) * ROW_H`. All route through
   `ThreatFactionView.addOrderPrompt` / `executeOrder`, one code path, for both views.
   The table sits **above** the cards: the last colony card is a repositioned component and
   anything added after one lands beside it (platform trap 2).
5. **Colony cards**, three across wide / two narrow, `CARD_H`
   = 124 px, deliberately thin (Sept 2026): name, with the **Map** button (jumps the map to the
   planet) and **Colony** button flush right (`aboveRight(card, -24f)` with negative x offsets);
   line A "Fed n%  Swarms a/b  Reach n ly" (b is `garrisonTargetCount`, 2026-09-29: the
   posture base count, not the size table's n; Fed is the world's share of its supplies upkeep
   paid in the Fed colours below, "-" below size 3 - "Vitality n%" in its health colour with size
   upkeep off; "Swarms a/b of n"
   in red when the hull shortage caps the garrison below the size table's n; a ground front's
   "Front" figure replaces reach while one is on the ground; Reach only from strike size, see
   "Reach" below) at full width - it wrapped when it shared the line; line B
   "Def x  sat y a day  tac z a day" (2026-10-01: a day of saturation, `satFuelPerFPDay` x your fleet's FP as it stands, and a day of tactical bombardment by it; a hive has no bar to quote - a colony card would read "raze y fuel", the fuel through its shield) with the size forecast right-aligned on the same line ("s5 -> s6
   ~270 d", "s5 -> s4 ~22 d" while starving, "s8 max", "s5 holding" - "s5 stalled" with size
   upkeep off; in the Fed figure's colour, red while a front or saturation takes it); then the organ icons
   along the bottom (industry sprites, red-tinted while disrupted, day
   count beneath), each with a hover tooltip naming the industry, its state, its output and its
   inputs (`industryTooltip`, an invisible `createUIElement` hover target inside the card with
   `addTooltipTo` from the main maker).
   Everything else about a world - commodities with vanilla's full breakdown, accessibility,
   growth, hazard - is one click away on the **Colony** button, which opens vanilla's own colony
   screen: `ui.showDialog(planet, new ThreatColonyScreenDialog(planet))`, whose `init` calls
   `showCore(CoreUITabId.CARGO, planet, CoreUITradeMode.NONE, listener)` - exactly what
   vanilla's "View colony info" option does (`MakeOptionOpenCore ... CARGO` in rules.csv) - and
   dismisses itself when the screen closes; E inside it closes it back to the board rather than
   nesting a second Intel screen (`ThreatColonyScreenDialog.Guard`, 2026-10-24). The card's own commodity list, vitality bar, Info
   button and long colony tooltip were removed the same day for that reason: vanilla's UI to
   maintain, not ours.

All floating buttons (Map, Colony, the stance toggle, Defend, Deploy, Transfer, Outpost) are created after
everything else and anchored to siblings (the table panel, the cards); see platform trap 1 and 2.

**The Domain table and the Actions column (2026-10-30 evening, the user: "colony reserves tables
should just be renamed to Domain ... add worlds we are attacking in the colony reserves table ... if
threat are eliminated the entry can stay with an outpost button ... get rid of the outpost table ...
move the push/hold button to actions column right most side ... remove the system column entirely").**
The colonies table is headed **Domain** and holds, after the colonies: the hive worlds the player's
landings attack (`ThreatFactionView.attackedRows`; Military "Front", Def the hive's strata figure,
Marines / Arms the landing's, Status the line's state word, Fleet the points deployed over the hive,
the row tooltip the front's arithmetic; **Deploy** = `ThreatDeploy.plan` with the hive
as its target - built at the nearest colony at the Hulls lever, loaded at the others, a guard order
over the hive that `ThreatGroundFronts.guardOverHive` makes besiege like a Support sortie
(`tickSupport`) and that `ThreatFleetOrders.guardOrder` records with no recipient, so `stagedAt`
counts it for the Fleet cell; **Transfer** = the front's supply run, `BUTTON_SUPPLY` at
the Marines / Arms levers), then the purged worlds in reach (Military "Purged", Status the outpost's
price, an **Outpost** button - the "Purged worlds in reach" table under the board is gone), then the
outposts, then Total; `tableRows` counts them all for the floating buttons' offsets. The fronts table
lost its System column and the second row under each of the player's fronts (`Fronts.buttonRows`),
and gained an **Actions** column on the faction tabs holding ONE button a row: the player's landing's
order - Push while it holds or regroups, Hold while it pushes; the label is the action, not the state (the user, 21:00) - (no strength gate: `pushRefusal`
refuses only when nothing is left to take); the own colony's defenders' stance the same way; an
ally's Defend at the Fleet lever, which is drawn only for such a row. Supply, Support, Defend and
Pull out went from the fronts. Every lever is ONE button reading its tier; pressing it sets the next
round the ladder (`addTierSelector`). **21:00:** Deploy's cap is the Hulls lever's share of `fleetMaxFP`
(Med 1,200, Max 2,400); the player's supply run loads at whichever colony has the most of what the front
wants, at any range (`ThreatConvoys.pickFrontBase` - the nearest base alone greyed Transfer); **Recall**
sits left of Transfer in the Staging group (`BUTTON_RECALL_ALL`, `ThreatFactionView.recallAll`): a
colony row's calls home every fleet order based there (`Order.baseMarketId`), the expeditions and task
forces raised there (`ThreatPurgeFGI.sourceBase`, `ThreatResponseIntel.baseName`) and the convoys from
it; a Front row's lifts the front (`ThreatConvoys.pullOutFront`) and recalls the fleets over the hive
(`Order.targetId`). The fleets table keeps its per-fleet Recall. **2026-10-30 (the user, on Ogre's
retreating front: "recall should send convoy here to retrieve marines and arms"):** the lift sails the
evacuation convoy AT ONCE from the nearest base (`pickFrontBase`, pickup) and marks the front
`withdrawRequested`; it waits at the hive's door while the orbit is contested (`frontRunWaitDays` at
most, then home) and lifts the front whole when it lands. Before, a contested orbit or any convoy
already bound there refused the order outright, and the player's fronts had no planner pass to retry
it (`planLogistics` skips the player). Only an evacuation convoy already on its way greys the Recall
(`pullOutBlockReason`); the tooltip and confirm read `pullOutText` - "An evacuation convoy from Haven
lifts the 288 marines and 101 heavy armaments off Ogre. It waits at the door while the orbit is
contested, 30 days at most." A supply run landing on a player front no longer clears
`withdrawRequested` (`ThreatGroundFronts.resupply`; an NPC front's dry-front withdrawal still is).

**Deploy, Transfer, Attack and the call for aid** (2026-10-29, the user: "deploy should deploy a
fleet sized based on hulls modifier ... then the attack button is available assuming the staged
fleet has enough supplies and fuel"; `ThreatDeploy`). A colony row of the player's held **Deploy** (was Fleet) and **Transfer** (was
Supplies) until 2026-10-31 evening, when Deploy went (the user: "get rid of deploy button and just add
the fleet as an extra toggle"): the Domain's sixth lever, **Fleet** (`ThreatIncursionIntel.LEVER_DOMAIN_FLEET`,
None by default), makes **Transfer** the Deploy when set - on a colony, an outpost or a hive row alike
(`ThreatFactionView.fleetLeverSet`; the prompt and the order run `ThreatDeploy` instead of the convoy or
supply run) - and `ThreatDeploy.plan` is sized by it, the Hulls lever being the convoy's hull cargo only;
the Actions column holds Recall and Transfer. Every press of Deploy (now Transfer at the Fleet lever) raises a NEW fleet over the row
from a colony's free hulls at the Hulls lever (None / half / all of its free points, at most the
lever's share of one fleet, `fleetMaxFP`; greyed at None) and loads it at the other four levers -
marines to its berths and arms to its holds, fuel and supplies as figures aboard
(`ThreatReturns.MEM_FUEL_ABOARD`, the supplies hold) - drawn from that colony's reserve (`load`).
The hold is never under what the ships eat for the voyage and the stay (`Plan.holdNeed` =
`ThreatReach.sortieHold`, the sortie figure), drawn above the colony's floor whatever its front
spares, and the plan is refused with the figures when the colony cannot pay it (2026-10-31: a
Deploy from Arkoman, whose front spared no supplies, sailed for Ogre "Aboard: nothing" and the
upkeep pass stood it down in hyperspace "supplies low, 0 aboard" - the user: "it just gave up and
went back for no reason"). In the colony's own system there is no supplies floor at all: the fleet
restocks from the system's depots as it eats (`ThreatUpkeep.restockFleet`, the target's as readily as the source's), so a Deploy over Haven from
Arkoman's hulls is never refused on supplies (2026-10-31, 993 against 2,688, then 36 against a day's 90; the user: "it
would take the fleets 5 seconds to move to the other planet"). A Returning row's Status says why it turned home (`ThreatReturns.Return.why`,
set by `sendHome`'s four-argument form: a stand-down's reason before its figures - "supplies low",
"out of supplies", "badly hurt", "outmatched by X" - "time served", "station gone", "front gone",
"support lost", "relief done", "system quiet", "raid over", "recalled"; "en route" where nothing
stood it down; the user, 2026-10-31: "it also needs to say why they are turning back").
Fleets deployed there already are left alone: the Staging group's Recall folds them home
(`ThreatFleetOrders.fold`). The **Redeploy** that resized and reloaded the deployed fleet (`reabsorb`,
2026-10-29 to 2026-10-30) is gone - the user, 2026-10-30 22:00: "it should never redeploy/reprovision,
just let the player deploy new instances. if they want to amend one already deployed they can recall
etc. so the redeploy logic was an overcomplicaiton". The source is the row's colony while its own free
hulls at the lever make the smallest fleet, else the nearest colony's that do (`ThreatDeploy.nearestSource`;
the user, 2026-10-30: "cant deploy to arkoman despite having 5k+ hulls at haven" - Arkoman had no hulls,
Haven 5,449), the fleet built and loaded there and sailed over; an outpost's or a hive's row always
the nearest. **Attack** on a hive row sails the fleet deployed at the nearest colony with everything
aboard (`IncursionManager.attackBase`, `attackPlan`, `launchSiegeExpedition` deployed: the goods come
off the fleet into the expedition - no reserve draw - and `ThreatPurgeFGI.takeStaged` restocks
nothing), greyed with the figures while nothing is deployed, the fuel aboard is under the passage
or the supplies under the expedition's deposit and hold (`attackBlockFacts`). The Attack's Fleet /
Fuel / Marines ladders went - and came back as levers on 2026-10-31 evening (the user: "under threat board known
infested systems we have the attack button for each. we need fleet and days toggle like we have for the defend
button", then "it shouldnt use the deployed fleet should deploy from selected colony. add the colony toggle default
to the staging"): the Attack is now A DEPLOY THAT SAILS. A row reserved under the ledger's heading holds **Colony**,
**Fleet** and **Days** (`ThreatFactionView.addLedgerLevers`). Colony is the colony the attack is built at, cycling
the player's colonies like the Requests' Colony button (`BUTTON_ATTACK_SOURCE`, `ThreatIncursionIntel.attackSource`,
`ThreatFactionView.attackSource`); it defaults to the STAGING colony (`stagingColony`: the first colony that is a
staging base for a siege, `ThreatConvoys.stagingHive`, else the first with a military industry and a Waystation,
`IncursionManager.isBase`, else the first) - as does the Requests table's Colony toggle since the same evening
(`requestTarget`). Fleet (`LEVER_LEDGER_FLEET`, Max by default) is the player's pick of hulls, NOTHING SIZED - the Defend's rule
(the user, 2026-10-31 evening, after a swarm-matching tier quoted 60 FP for Svarga and a siege-need tier followed it:
"there is no sizing ... you deploy everything at the selected colony should be increments of 2.4k and 1.2k fleets if
above or if less than 1.2k then whatever there is. min should be 300fp if that doesnt exist then attack not available
... we dont size we deploy what we have its up to the player"; then "isnt this how defend button works? ... they
should both operate in exactly the same way"): NEW fleets built at the colony from its own free hulls - Min one fleet
(`fleetMaxFP` 2,400, or all that is free), Med half the free hulls, Max all of them (`ThreatAid.forcePoints`), sailing
as fleets of 2,400, then a 1,200, then the rest (`ThreatAid.forceFleetSizes`: 7,000 free at Max is 2,400 + 2,400 +
1,200 + 1,000); under `threatinc_forceMinFP` (300) free the button is off ("Haven has N fleet points free / An attack
needs at least 300"). `IncursionManager.attackPlan(base, faction, system, fleetTier, daysTier, levers)`, `Attack.free`
/ `fleetPoints` / `tier` / `points`; the prompt lists the fleets ("In 4 fleets: 2,400, 2,400, 1,200 and 1,000"). It is loaded at the
colonies table's levers exactly as a Deploy is (`ThreatDeploy.plan`'s rule: each good the lever's share of what the
colony spares, `ThreatConvoys.handSpare`), the fuel and the supplies drawing on the colony's stock above its floor
(`ThreatReserves.available`) up to the passage and the expedition's figure whatever the lever says; that figure is
the hulls' deposit plus the hold for the trip at the DAYS LEVER'S TERM (`expeditionWants(..., stayDays)` ->
`expeditionHold(..., stayDays)`: the term in place of `siegeStayDays` and the `siegeHoldDays` months floor - priced as a
Defend's hold is on its Days). The button is off, with the stock figures ("Haven has 12,400 supplies above its floor /
The attack takes 23,589 for 60 days"), when the colony cannot field the smallest fleet, the passage's fuel or
the expedition's supplies (`attackBlockFacts`); until this fix the tooltip showed the Supplies lever's share of the
spare - "Haven has 0 supplies for it" (the user, 2026-10-31 evening). `launchAttack` builds it (`ThreatDeploy.build`), stages it over the colony for the moment
(`guardOrder`, arrived), loads it (`ThreatDeploy.load`, the fuel topped up to the passage), then sails
`launchSiegeExpedition(..., deployed=true, termDays)` with it and everything aboard; a launch refused after the
build folds the fleet back (`ThreatFleetOrders.fold`). Days is the term the attack STAYS IN THE SYSTEM IN ALL, every world together (the user, 2026-10-31 evening, on
"Holds each world up to 240 days": "so theres 6 colonies in a system it can stay in the system over 1200 days?" - for an
hour it could; `ThreatPurgeFGI.worldDaysUp` spends the term across the worlds, `termElapsed` from the raid segment, a
live stage gets an equal share) - `threatinc_attackDaysMin` (60) / `siegeOrbitDays` (120) / `threatinc_attackDaysMax` (240),
`ThreatIncConfig.attackTermDays` - carried as `launchSiegeExpedition`'s `termDays` into the payload window and
`ThreatPurgeFGI.orbitTermDays` (0 on an NPC's or an older save's expedition: siegeOrbitDays a world as before). The Attack button's tooltip, the prompt ("Fleet: 1,200
of the 3,400 fleet points free at Haven", the fleets it sails as, "Stays up to N days"; the "can bud N fleet points against it" line went the same evening - the user: "no free intel for the player") and the
Attack Sails notice carry the colony, the size and the term. The deployed fleets over a colony are left alone: an
Attack never takes them (they were the attack from 2026-10-29 to the 31st; `ThreatFleetOrders.detachStaged`, which
carved a share off them for an hour that evening, is gone).
UNTESTED. The NPC tabs' "Hive systems in reach" table and its Hunt went ("we
dont need to see that table at all").

**The calls and the offers (2026-10-31, the user: "these are just on/off toggles. when toggle
active that counts as you asking the sector for the given commodity. the table then will have
responses from other factions which you can accept or ignore"; `ThreatAidRequests`,
docs/war-effort-rework.md 3).** No Request button and no shortfall prompt: under the **Requests for
aid** heading of the player's tab sits a toggle row (`ThreatFactionView.addRequestButtons`, floated
into the row reserved under the heading) - **Colony** reads the Domain entry the toggles are for
and cycles the next (the player's colonies, then the hive worlds their landings attack, then their
outposts, `requestTargets`; `ThreatIncursionIntel.requestTarget`), then **Fuel / Supplies / Marines /
Arms / Hulls / Fleet** (Fleet since 2026-10-31 evening: a call for a defence fleet, `ThreatNeeds.FLEETS` -
a faction's guard of the points its navy has free, from whichever of its bases in reach provisions the most of them (`ThreatAidRequests.quoteFleet` / `fleetBase`; the nearest alone until 2026-12-09), sailed by
`ThreatFleetOrders.dispatchGuardPoints` on Accept), each a button reading On or Off for that entry (`BUTTON_REQ_TOGGLE` ->
`ThreatAidRequests.toggle`, no Confirm; a front's Fuel, Supplies and Hulls and an outpost's Hulls are
off with the reason, `goodOffReason`). On is a standing call (`Call`): "Distress Call - {World}
calls for marines"; off withdraws it and drops its open offers. Every faction at Favourable or
better looks once a day on its own clock and puts an **offer** on the table (`Offer`, `quote`: all
that its colony sparing the most in reach spares, at least `aidRequestMinSpare`, cut to the standing
the player can spend with it; "Aid Offered" notice with the ETA and the price). Since 2026-10-31
evening (the user: "factions should only make offers from surplus colonies ... the speed in which a
faction responds to offer should be determined by how preoccupied they are with the war") a colony
offers only with its reserve of the good in the white state - no deficit, no cover, not exhausted
(`holdsSurplus`) - and offers what it can spare, `offerSpare` = `ThreatConvoys.spare`: above its own
keep (monthsBasis x donorKeepFraction, the garrison floor, a forward base's feeding credit for
supplies) and above its staging bank and target - the sieges it stages for and its commitment to a
landing. For a few hours on 2026-10-31 the bank was not held back (Ilm with 4,721 marines had
offered 216 from Ailmar), and Nachiketa offered its whole 15,438-marine landing commitment on
Arkoman's call; the user: a faction never strips its own ability to siege, and an offer is never
sized to the player's need - only an ask OF the player is sized (`askFigure`). An
offer the faction can no longer make is withdrawn ("Offer Withdrawn"); a beset faction looks less
often - its check days x (1 + besetness x `aidRequestBesetDelay`). The table
(`addRequests` / `addOfferRow`): World, Commodity, Age (days the call has stood), Answer ("Hegemony:
1,568 marines from Ilm" in the faction's colour; no row at all for a call nobody has answered - the
toggles say what is asked), Standing (charged on receipt), ETA (the quoted passage on an open offer,
the time left once accepted) and **Actions**: **Accept** and **Dismiss** on an offer, **Cancel** on
one at sea. The Colony button clears every call as it moves on (`clearCalls`). Accept (`BUTTON_REQ_ACCEPT`, a Confirm with the figures) quotes it
afresh and sails it now - a convoy to a colony or outpost (`ThreatConvoys.dispatch` with the base),
a supply run to a front (`ThreatConvoys.aidFrontRun`, the player's own cover opening its door) -
carrying the offer's id; Dismiss (`BUTTON_REQ_REJECT`, no Confirm) clears it and the faction offers
nothing more on that call until it is toggled again (`Call.declined`); Cancel (`BUTTON_REQ_CANCEL`)
turns the convoy home, nothing charged. A landed offer leaves the table ("Aid Landed", the standing
charged; the player's own transfer between their worlds lands as "Transfer Landed", no standing); with the call still on the faction may offer again - several offers of one good stand
together, from different factions or in turn. An offer whose call was toggled off still sails and
keeps its Cancel (`strays`). Since 2026-10-30 (the user: "each factions requests table should only
show their requests"; the same table as the player's since 2026-10-31, "other human faction request
boards should have the same table as player one") an NPC faction's tab lists its own needs instead:
its colonies' needs on the ledger (`ThreatNeeds.of`, `addFactionNeeds`), one row a world x good (the
most urgent need of the good) - World, Commodity, Age (days the shortage has stood,
`ThreatAidRequests.shortageSince`), Answer (the convoy at sea with the good and whose it is,
`convoysWith`; a task force bound for a fleets need; else waiting), Standing (a dash - NPC-to-NPC aid
charges no standing, the user's decision 2026-10-31), ETA (`convoyEta`), and **Send** on every row (`BUTTON_AID_NEED`). THE ASK IS WHAT THE PLAYER CAN FIELD
(the user, 2026-10-31 evening: "the amount asked should always be an amount the player can field. and the
player can only send or ignore the request. so there is no more min med max toggle"): the Commodity cell is
the need's figure at `threatinc_aidAskTier` (Med) cut to what `ThreatAid.quoteAid(target, good, amount)`
delivers from the player's colony sparing the most (`askFigure`, `sentOf`) - "590 ship hulls" - the good
alone when nothing can be fielded (Send off with the quote's reason); the row tooltip keeps the need's own
three figures. A fleets need's Send is a Defend of every hull free at staging (`aidNeedParts` -> `BUTTON_AID_FLEET`,
`ThreatAid.quoteDefend(market, 2, guardDays)`, as a Transfer to an own world at Max) for the default term -
the **Request** column (Commodity until 2026-10-31 evening) reads the exact points asked, "2,679 FP
defence fleet"; the row tooltip is the purpose alone, no figures. No ladders on the table (the user: "player sends all or nothing. no
buttons!").
THE PLAYER FIRST, THEN THE SECTOR: every NPC-to-NPC sailing of the coalition first raises the world's need as
an `ThreatAidRequests.Ask` (`sectorMayAnswer`), the player's alone for `threatinc_aidAskGraceDays` (4) from
its first raise; after that friendly factions with the capacity answer it, each sailing an `Answer`
(`answered`: who, what, from where, the ETA) that stays on the row - "Hegemony: 1,200 supplies from
Chicomoztoc", "landed" once it has - until `threatinc_aidAnswerShownDays` (15) after landing; a row with no
answer reads "asking you" through the grace and "open to the sector" after it. The rows are the ledger's
needs, then the asks the ledger does not list (a stock plan short of fuel or supplies, a navy short of hulls),
then answers whose need has cleared (grey, no Send). Until 2026-10-31 evening a **Send** lever above the
table (`LEVER_AID_SEND`, Min / Med / Max of the need) sized every row and a fleets need's Send was sized at
that figure (`BUTTON_AID_FLEET`, gone).
Standing is one rate either way (`ThreatAid.standingFor`, 2026-10-31 late): what a Send earns on
landing is what the same goods would cost as an accepted offer. Until 2026-10-31 a
request was logged from a Transfer or Deploy short of the colony's needs in the order's own confirm
box, one a world with a part a good in the lever's tier words, and the first faction with the
capacity sailed on its own; that flow, its Withdraw and the task-force part are gone. An ally's colony rows hold
no buttons any more (the Defend at every hull free and the Aid convoy went); its sieged world's
front row holds **Defend** at the Fleet lever instead (`BUTTON_AID_DEFEND` ->
`ThreatAid.quoteDefend(market, fleetTier)`). The fronts' Reinforce and Request went: a Transfer
reinforces an own world. The colonies table's columns (2026-10-30): Colony, Size, Military, Def,
**Hulls** (the colony's own free hulls), the four goods, Strikes, Status (widened), **Fleet** (the
points deployed over it, `ThreatAidCapacity.stagedFP`, after Status - the Convoys column went; a
colony's staging route and an outpost's forward-base / ships-home line are in the row tooltip) and
the buttons column (narrowed to its two buttons).

**Load ladders** (2026-09-07, `ThreatFactionView.addTierSelector`, docs/player-aid.md): a table
whose buttons move a quantity carries a **Min / Med / Max** selector in a row reserved under its
section heading (`addSpacer(SELECTOR_ROW_H)` before `beginTable2`; the buttons float in last,
`aboveLeft` the table). Three: **Force** over the hives table - since 2026-10-24 each tier is an
OUTCOME, never a share of the hulls (the user: "min med max for aggressive actions should be
sized for outcomes"): **Siege** lands the marines to hold the landing / push the line back
(`frontPushBackRate`) / overrun the hive (`frontOverrunRate`) - `IncursionManager.siegeTierMarines`,
found by halving `ThreatGroundFronts.lineRateOf` against the worn defence
(`raidStrNeededAt(targets, fp, rate)`), Med and Max refused with the figure when the base lacks the
marines; **Bombard** puts every hive's least-worn structure down `bombardTierMinDays` 30 /
`bombardTierMedDays` 90 days / as far as bombing goes (the commander's stop) -
`IncursionManager.bombardGoalDays`, threaded as `downGoal` through `razePlan`, `squadronPlan`,
`razeRun`, `razeFleetPoints`, `expeditionFuel` and the purge (`ThreatPurgeFGI.setDownGoal`,
`razePass` stops at `saturationDone`), so the flotilla, fuel and stay are priced to the days
ordered; **Hunt** beats the weakest Defense Swarm seen by `npcSiegeOrbitMargin` / matches every
swarm point seen in the system / that by the margin (`ThreatAid.huntAskFP`); **Support / Defend**
over a world is the Fleet lever's pick of hulls again since 2026-10-31 evening - one fleet / half the hulls free / all,
sailing as fleets of `fleetMaxFP`, a half-fleet and the rest (`ThreatAid.forcePoints`, `forceFleetSizes`; the
swarm-matching tiers x 1.25 / x 1.5 of 2026-10-24, `orbitAskFP`, are gone - the user: "we dont size we deploy what we
have its up to the player"; the floor is `threatinc_forceMinFP` 300). A force asks the nearest colony whose free hulls field it all
(`ThreatAid.pickTaskForceSource(loc, self, ask)`; a guard over the player's own colony asks its own
hulls first since 2026-10-29, the nearest other colony past them) and is refused with the figures when none can
("Haven has 900 fleet points free / To hunt the swarms seen takes 2,400"); the prompt carries one
line on what it was sized against (`Quote.sized`). Expedition hulls are the need
(`playerExpeditionSizes` at Min); the task forces on station still fold in first. Before this
(2026-10-11 to 2026-10-24) the tiers were one fleet / half the hulls free / all of them
(`ThreatAid.forceFP`, still what the colonies table's Amount ladder sails). **Scout** on every
hive-system row (own tab): the player's own recon party, `ThreatScouts.playerRecon` - one stop
and home, its report the player's, from the nearest colony with the hulls, fuel and supplies for
it (`playerScoutHome`), greyed with `scoutOffReason`. Then THE LEVERS (2026-10-28, the user:
"two sets of the 3 buttons, one for marines one for arms. None Med and Max, sending 0 half and
all"; `ThreatFactionView.addFrontLevers` / `addColonyLevers`, one `addLever` a good): over the
ground fronts only **Fleet** since 2026-10-29 evening ("remove resource selectors from ground
fronts table"; Marines and Arms sat there until then), over the colonies **Fuel**, **Supplies**,
**Marines**, **Arms** and **Hulls**, each **None / Med / Max** = nothing / half the source's spare /
all of it (`ThreatConvoys.share`, `handSpare`, `leverLoad`); since 2026-10-30 evening a lever is ONE button reading its tier, pressed it sets the next round the ladder. The Fleet lever is Support / Defend's
outcome tier (match the swarm / x1.25 / x1.5 - the Force ladder that set it went with the Attack's
ladders), for the player's own fronts and the Defend of an ally's sieged world alike; beside it since 2026-10-31 the **Days** lever (`LEVER_FRONT_DAYS`, 30 d / 90 d / 180 d from `threatinc_guardDaysMin` / `guardDays` / `guardDaysMax`, `ThreatIncConfig.guardTermDays`) is the term an ally's Defend holds the orbit AND the stay its hold is priced on (`ThreatReach.setStay` around `ThreatAid.quoteDefend` and `ThreatFleetOrders.dispatchGuard`), so a 30-day Defend quotes a third of the 90-day hold - the Defend tooltip and prompt show the term and the fuel and supplies; the Threat ledger has its own **Colony**, **Fleet** and **Days** row since 2026-10-31 evening (`attackSource`, `LEVER_LEDGER_FLEET` / `LEVER_LEDGER_DAYS`, `addLedgerLevers`: the colony the Attack is built at, its pick of hulls (one fleet / half / all, as fleets) and the term it holds each world, "Deploy, Transfer, Attack" above); the colonies'
five size Transfer and the Deploy (above), the fronts' Supply reads the colonies' Marines and Arms
(`ThreatIncursionIntel.frontLevers`), and a shortfall's request asks each faction at the same tier
(Max all one colony spares, Med half). Transfer moves hulls between the player's colonies off the
donor's share (`ThreatHulls.takeShare`). They replaced the **Supply run** ladder (what the front wanted / x2 /
everything) and the **Amount** ladder (the shortfall / x2 / everything, and one fleet / half /
all the hulls for Fleet and Defend, 2026-10-11 to 2026-10-28; "Convoy load" and sized by the
hives table's Force before that). A ladder reaches only the buttons in its own table. The tier is a view toggle like the faction
selector - no Confirm, the current tier's button drawn disabled - stored on the intel and read
by every order button in the table below, so a row's tooltip and its Confirm quote the tier's
own numbers. The fronts ladder only appears where a front of the player's carries orders
(`Fronts.tierSelector`). No ladder on the fleets or purged-worlds tables: nothing there moves
a quantity the player chooses.

**Faction selector** (Sept 2026, `ThreatFactionView`, docs/strategy-layer.md): once any faction
has mobilised, a row of buttons sits between the strip and the ledger - "The Threat" and one per
mobilised faction. Choosing a faction replaces the ledger and cards with that faction's colonies,
reserves, fleets and orders; the hive view above is untouched. Built without an in-game check.

## Data model (`Entry`, one per hive system)

Built by `buildEntries()` for every system in `ThreatIncData.stages()` the player has found
(`ThreatIncData.discoveredSystems()`, or debug mode). An unfound system is not listed at all and
counts toward none of the strip's totals, and while nothing is found the board itself is off the
intel list (`ThreatIncursionIntel.isHidden`). User's rule 2026-09-25, replacing the earlier gray
"Unknown" rows. Per entry:
stage, live markets, mass, the share of its supplies upkeep paid (`fed`; size-weighted health
with size upkeep off), whether a world starves and the days to the first size lost, the trend,
swarms live/desired/mustered
(`countLiveGarrison`, `garrisonTargetCount`, `preparingStrikeFleetCount`; 2026-09-29: "desired" is
`garrisonTargetCount` - the size table's `desiredGarrisonCount` with posture off, posture's base count
(reserve plus a forge's launch stock, docs/hive-garrison-and-upkeep.md "Posture") with it on, so a quiet colony
shows full at its lean target and the fabrication trend arrow reads the same count) - all counted in
fleets since 2026-09-29: a garrison fleet grown past one swarm (docs/hive-economy.md "Grown garrison
fleets") counts once, and `preparingStrikeFleetCount` is the strike's packed fleets, not its swarms -
staging colony and - billed reach - the faction and light-years of the world the system would
strike first (`ThreatReach.facedFaction` / `facedLY`) and whether it is grounded, or - billed reach
off - `fuelRangeLY` reach and the inhabited systems inside it, outbound ops (strikes from
`IncursionManager.getStrikeList()` where `params.source` is here; seeding swarms from
`SeedingSwarmIntel`), inbound ops (`getPurgeList()` sieges targeting the system,
`getResponseList()` task forces targeting a market here), open missions (`ThreatMissionIntel`
accepted then posted), distances to the nearest size-6 non-Threat non-player world and to the
nearest player colony, the commodities produced, and the priority score.

`Op.status` uses a fixed vocabulary from the fleet group's current action:
"mustering - recall" (strikes still at the staging colony; `getETAUntil(TRAVEL_ACTION)`),
"en route" (`getETAUntil(PAYLOAD_ACTION)`), "bombarding"/"engaging", "withdrawing".

## Priority score (`score(Entry)`)

Most urgent first, each contributor also names the reason chip: strike(s) in flight from here
(+1000 +50 each), living systems inside reach (+200 +40 each; billed reach: CAN STRIKE +200 flat, below), a
colony declining or starving (+60; chip DECLINING, or STARVING with the days to the first size
lost), network impact (`ThreatMissionIntel.networkImpact`, x100; chip HOME HIVE / NETWORK LINK),
mass (x8), proximity to the core (30 - ly). The fallback chips are FOOTHOLD, STALLED (HOLDING
under size upkeep) and ENTRENCHED. Non-colony stages score low (SEEDING / MARKED).

Under billed reach every world is in reach of a trip the hive pays for, so a count of systems
"in reach" means nothing and IN REACH is gone. Its tier goes to **CAN STRIKE** (+200, no
per-system term): a staging colony, not grounded, and a known world to strike. Without it a big
grounded system would rank level with one that can launch.

## Fed and vitality

Under size upkeep (`ThreatColonyUpkeep.enabled()`, 2026-09-30) the Vitality column is **Fed**:
the system's share of its supplies upkeep paid at the last feed, weighted by each world's bill
(`perMonth(size)` x `fedShare`), one tick at the break-even share (`upkeepBreakEven`, 0.5). It
reuses the reserve key: white paid in full, yellow short of it, red below break-even
(starving), grey "-" with nothing billed (every world below size 3). The glyph points down while
a world starves or a front or saturation takes one, up while one grows, a dash otherwise. A
world's state (`ThreatWarBoard.fedState`) is read off the engine's clocks: starving while
`daysToLoseSize` runs, growing while `daysToNextSize` runs, else holding (at break-even, at its
cap, or held by a front or saturation). The row tooltip adds "fed n%" to its title, a line of
how many worlds grow, hold and starve, and one line per starving world (the size it falls to,
the days). `InfestedSystemIntel`'s Hive Status and
`ThreatSiegeReportIntel`'s current state grade the same way ("starving, fed 30%"), and
`HiveVitalityCondition` drops its vitality line and the Core's worn figure. A hive's
counter-attacks pace on min(1, fed / break-even) x (size - strata held) / size
(`ThreatGroundFronts.hiveCounterAttackPace`, floored at 0.25 as before; no Core factor).

With size upkeep off everything reads vitality, as below.

### Vitality and needs - why 100% vitality with fuel short is correct

`computeHealth` = fabrication (organs on/off) x supply, and supply averages the growth inputs
(`ThreatColonyManager.growthInputs()`: ore, metals, heavy machinery, volatiles, plus rare ore
and rare metals whenever the incursion runs a rare economy), each weighted by the fraction of
its demand met. The same list feeds the half-fed growth gate. Rare inputs used to be excluded
from the average and bite only on total cutoff; dropped Sept 2026 at the user's call ("a
shortage is a shortage") - a hive seeded on a poor rare deposit is a little short for good and
the number says so. Fuel and hulls are outside it: fuel sets reach and launches, hulls the
garrison - which is why a card can read "Vitality 100%" beside "Swarms 3/3 of 5". The per-commodity
detail lives on vanilla's colony screen (Colony button); the only commodity icons the board
still draws are the ledger's Supply column and the organ tooltips, both filtered to `RELEVANT`
so vanilla goods the hive does not run on (drugs, supplies, organs, ...) never appear, and
the organ tooltips show units on hand then a faded red stack of units missing.

## Hive supply model (`HiveSupply`)

Computed once per render over the whole hive (known or not, like the bounty boards): per
relevant commodity, total production (`getMaxSupply`) and demand (`getMaxDemand`). Only demand
is read: a colony's output that no hive world wants is drawn dim. The Supply column and the
row tooltip show every commodity a system produces, as icons, nothing more. Shares of a hive
total, "largest known producer" green frames and the key-supplier chip were removed in Sept
2026: vanilla's economy is not a flow, one producer feeds every hive world that can reach it,
so a share of a total says nothing about who feeds whom - see [hive-economy.md](hive-economy.md).
What a player can read off the column is how many known systems make each resource; one is
the hive's weak point.

## Missions and sieges

**The contracts are retired (2026-10-30, the user: "retire the strategic missions no longer need
them ... missions no longer [make] sense as threat shifts colony sizes constantly").**
`ThreatIncConfig.missionsEnabled` is false, no knob (a stored LunaLib value had shadowed the csv default); `IncursionManager.manageMissions` withdraws an
older save's posted offers and an accepted contract runs out as the player's. The strip's Missions
figure went. A **High-value targets** table (`addTargets`, 12:17) lived under the ledger for an
hour; the user ("we dont need the table we just built can just put the priority there") had it
folded into the ledger's Priority column, which is the score `networkImpact` already feeds. Since
15:00 the Priority column is gone too (Distance first, nearest first) and the Tactical objectives
table above the ledger says what to hit.

Before that: missions came from `ThreatMissionIntel`; the board showed their count in the totals
strip and listed them in the row tooltip. The Missions column's View button was removed 2026-09-05.

**The purge commission is gone** (2026-09-05). The board's Purge button and the commission
section on the infested-system map icon were a second UI over `launchSiegeExpedition` with
their own base pick (`findPlayerExpeditionBase`) and quote, and the button did not consult
`siegeBlockReason`: it offered an 8-fleet expedition from a colony with 0 FP free. The one
way to raise a siege is the faction view's **Siege** button, gated and quoted by
`IncursionManager.siegeBlockReason` / `siegeWants`. NPC navies siege only while
**mobilised** (`tryPurgeBombardments` skips bases of factions not in war mode): a faction the
swarm has never struck keeps no reserve, so it launches nothing - no expedition from nowhere.
`commissionEnabled` was removed from the config.

**Bombard** (2026-09-28, built, untested; docs/suppression-balance.md v2 section 9) sits between
Siege and Hunt on each hive row: a saturating expedition, the player's twin of the NPC raze task.
It takes the system's hives with a structure for saturation to fall on and no front
(`IncursionManager.bombardTargets`), sizes its fleets to outlast their guns in turn
(`bombardFleetSizes`, `razeRun` over `ThreatGroundFronts.razePlan`), fits them to the base's free
points like a Siege, and carries the passage then the saturation's fuel - what each stay to the
commander's stop burns - from the base's own reserve, less if that is all there is. A hive has no
bar (2026-10-01, docs/ground-war-sieges.md "Saturation presses a hive"): the order presses each hive and
never ends one. The confirm: "Order a bombing expedition from B against the S?", the fleets and
their FP, "Takes N fuel from B's M: X for the bombing, Y for the passage." (one line since
2026-10-11; "Carries X of the Y ... Draws ..." before, the user: "nobody knows wtf carry vs draw
means"), and per hive "Name: N days in orbit, S FP bombing, about F FP lost, down D days." Since
2026-10-11 the order is refused unless the base's fuel pays the passage and every world's saturation
and the flotilla carries it (`bombardBlockFacts`: "B has M fuel / The bombing takes X, the passage
Y") - the user: a 90k-fuel saturation from an 18k reserve "shouldnt be able to send it at all". The launch notice is "Bombing
Expedition" ("To saturate ... from orbit"); the fleets table reads "bombarding the ...". Gated by
`bombardBlockReason`; refused with a "Bombing Refused" notice. To fit the third button the hives
table went from System .30 / Actions .21 to .26 / .25. The Siege prompt also quotes the fuel its
bombardment burns.

Siege expeditions, NPC and commissioned alike, are **sized to the target** (Sept 2026,
`IncursionManager.siegeFleetSizes`). Vanilla's raid effectiveness is `raidStr / (raidStr +
defenderStr)` and an industry raid needs `MarketCMD.DISRUPTION_THRESHOLD` = 0.25 of it, so the
landing force must be at least a third of the strongest target's `getDefenderStr` as it will
stand after the tactical pass (`ThreatGroundFronts.bombardPlan`: the defence left when the
flotilla's commander stops bombarding, since 2026-09-28), times `SIEGE_RAID_HEADROOM` (1.25) for
the preparedness bump each raid adds. NPC raid strength is a
quarter of crew capacity (`MarketCMD.getRaidStr`), which tracks fleet size, so fleets are added
to the old baseline shape until difficulty points x `threatinc_siegeRaidStrPerPoint` (43,
measured: 22 points landed 947) clears the need. The flotilla grows until it clears it
(2026-09-29: it stopped at `threatinc_siegeMaxFleets`, and that cap alone blocked 814 of 1,284
siege attempts in a test - the knob is gone). What decides whether it sails is the depots' pooled
provisions (an NPC) or the base's free fleet points (the player's, which fits the flotilla to
them); the commission quote shows the estimate against the need.
Before this, a difficulty-sized flotilla against Gamma Gibidigi I (defenses 3,000) landed 947
against the 1,000 needed and had both raids repulsed - the fee bought one tactical pass.

Expedition **reach is fuel and fleets** for every side (Sept 2026,
`ThreatColonyManager.fuelRangeLY`, which `IncursionManager.expeditionRangeLY` delegates to):
`strikeLYPerFuel x min(fuel available, expeditionFuelCapacity)`, where the capacity is
`threatinc_reachFuelCarry` (4 units at a fleet-size figure of 100 percent) times the colony's
fleet-size figure: vanilla's own `Stats.COMBAT_FLEET_SIZE_MULT` untouched for faction and player
worlds (the "Fleets" percentage on the colony screen), and hive vitality x size / 4 for hive
worlds. All the fuel in the sector is no use to a colony that only fields small fleets, so a
healthy size-4 hive world seeds 20 ly, a size-2 foothold 10, a size-8 world the fuel-bound 25,
while a size-8 Hegemony High Command world at 250 percent strikes as far as its fuel allows. The
flat `threatinc_responseRangeLY` (20) is gone. The mission board's faction-reach weighting uses
the same per-world figure. For hive worlds this radius holds only with billed reach off.

**Reach** on the board under billed reach (`ThreatReach.enabled()`, 2026-09-30; the hive has no
radius, docs/hive-reach-and-stock.md "Reach is the bill"): the light-years to the world the system would
strike first (`ThreatReach.facedLY`, rounded up) in that world's owner's colour (`facedFaction`).
"grounded", in the good colour, when the hive cannot keep one swarm away
(`ThreatReach.canSustain(ThreatPosture.oneSwarmFP(...))` false) or its fuel stock is empty
(`ThreatFuel.stock() <= 0`) - judged on the staging colony or, with none (an empty stock leaves
`pickStrikeStaging` nothing), the biggest world of strike size (`ThreatWarBoard.swarmSource`).
"-" when no colony here can stage, or it knows no world to strike. The card shows the same for
each world of strike size, grounded on that world's own swarm; the row tooltip names the
faction ("First target: Hegemony, 12 ly") or why it is grounded; `InfestedSystemIntel` says it
in words. The column took a point of width from Activity to fit "grounded" (the crests Activity
fits did not change). With billed reach off the old radius shows, red while a living system lies
inside it.

Disrupted defenses **wear** (Sept 2026, `ThreatColonyManager.disruptedDefenseResilience`, used
by `ThreatGroundDefenses` and `SwarmNexus`): a structure's bonus falls linearly with the
disruption days on its clock to nothing at `threatinc_defenseWearDays` (300), orbit included -
the orbital floor that used to stop bombardment at half effect is gone (2026-09-28).
Disruption stacks - tactical passes keep the longer duration, successful raids add theirs - so
repeated raids now lower the defense figure (and with it the raid odds and the bombardment
bill) where before every pass met the same half-effect batteries. The size-anchored base never
wears. Vanilla's own "defender preparedness" bump after each raid still applies on top; the
siege sizing headroom covers it. Vanilla only reapplies a disrupted industry when the
disruption ends or on the monthly economy step, so `refreshWornDefenses` (fast poll) reapplies
any hive world with a disrupted organ - the worn figure, and everything read off
`getDefenderStr` (siege sizing at launch, raid odds, bombardment cost, the card's Def line),
follows the clock daily. Sieges are sized once at launch against the figure then current;
they do not resize en route. With size upkeep off the same wear applies to the fabrication half
of vitality (`ThreatColonyManager.wornDownFactor`): a disrupted Core runs at `coreDownFactor`
when fresh and at zero once it carries `defenseWearDays`, so a Core hit again and again drags
vitality below the flat 25 percent it used to floor at.

**Since 2026-12-16 a hive takes no commando raid:** nothing of its own can be disrupted since the strata
(`FabricationCore.canBeDisrupted`), so `ThreatPurgeFGI.doCustomRaidAction` skips the raid. The doctrine below is history.

**Raid doctrine** (Sept 2026, `ThreatPurgeFGI.pickRaidTarget` / `raidValue`): each commando
raid lands on the industry worth most on that world right now. Fabrication Core 100 (the kill),
Swarm Nexus 60, port 12 per growth input the world ships in (the trickle rule starves it), and
economy industries by what the hive loses: availability is best-single-source, so a mine,
refinery, fuel plant or forge scores only when this world is the hive's largest producer of
something another hive world wants - weight (fuel and hulls 6, metals 4, ore/rare ore/volatiles
3, machinery 2) x the gap to the second-best producer, doubled when there is no second. One of
ten equal mines scores zero and is left alone; the only fuel plant is hunted. Anything already
carrying a day or more of disruption is skipped so damage spreads across a world's organs
rather than stacking on one; when everything is down the organ closest to recovering is hit
again. Replaced the fixed Nexus-Core-port-forge order, under which every raid after the
tactical pass went to the Core and the economy was never touched.

The sitrep (`ThreatSiegeReportIntel`) posts from `notifyActionFinished` when the payload action
completes, i.e. as the fleets turn for home, and each action carries "N days ago". Posted on
return, it arrived after every clock it described had run out - a Core raid of ~15 days beside a
colony already nominal again read as "the Core was never disrupted" (Gamma Gibidigi I, Sept
2026). Aborted or destroyed expeditions still report from `notifyEnding`. Raid disruption
durations are vanilla's (`doIndustryRaid`, scaled by `punitiveExpeditionDisruptDurationMult`) and
were deliberately left alone: a 90-day floor was added and reverted the same day, as a balance
change nobody asked for.

While a siege is running, the expedition's own intel carries a **Status** readout
(`ThreatPurgeFGI.addStatusSection`): one line per surviving target - what is being done to it
("softening defenses" / "landed N troops" / "raiding", from `needsSoftening` and the world's
front) and the passes spent of `raidParams.raidsPerColony` (`FGRaidAction.getRaidCount`) - and,
for a cargo expedition, the marines and heavy armaments still aboard. The per-target lines show
only while the raid action itself is current; the cargo line shows from launch.

## Things not done / open

- The narrow (1080p, 997 px) fold has not been re-checked since the cards grew.
- No sort toggles; nearest first, the priority reason in the row tooltip.
- Operations no longer have a table of their own; they live in the row tooltip.
- An NPC faction view shows its war council: a strategy line under the heading
  (`ThreatWarCouncil.strategyLine`), and one row per running play at the top of the fleets table
  (`ThreatFactionView.fleetRows`; kind, target, phase, planned FP, days to the next check).
- The fleets table also lists the faction's scouting parties and patrols (`ThreatScouts.all`; kind Patrol / Scout /
  Recon, home world, the system it is sweeping with its leg of the route or "returning to", status out / en route /
  sighting aboard, days out; no Recall - a party is no order). Added 2026-10-24, the user: "how come i cant see
  scouts under fleets in flight".
- A faction view's fronts table names worlds in systems the player has not discovered (any
  landing of that faction shows), the one place the board breaks the fog-of-war rule in
  [intel-ui-platform.md](intel-ui-platform.md) trap 8. Asked for that way; revisit if it reads
  as a leak. (The hive view's copy follows the selected system, which is always found.)
- The reworked fronts table (2026-09-05: per-system, new columns, faction view copy; 2026-09-06:
  the button row under each of the player's fronts) has not been seen in-game - javac only.
  Check first: the four buttons sit centred on the blank row under the right entry (with and
  without the System column, with several fronts, with a Threat front above a player one);
  the header tooltip indices; the table's place between the heading and the cards. A row-menu
  dialog (`ThreatOrdersDialog`) replaced every button for one evening and was reverted the
  next morning: buttons are the user's choice.
- Round-one text mockups in `design/war-effort/` page 1 are superseded; page 2 is current.
