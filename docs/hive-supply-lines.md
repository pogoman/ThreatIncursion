# Hive supply lines: port, swarm density, ground raids

**SPEC, 2026-12-12. Nothing here is built.** Revised the same day after a review against the source
and five decisions by the user (section 8). Written for the user to mark up. Each open choice is in
section 8 with a recommendation; everything else is what would be built if nobody objects.

## 1. Aim

The hive is a network with redundancy, and it stays one. But a hit must stunt it, and enough hits in
enough places must bleed it out (`facts.md`, "THE NETWORK MUST BLEED", 2026-12-11). In the user's save
(256 hives, 4.4M strata) no sat bomb target changes anything, for four reasons:

1. One producer feeds every world (vanilla's broadcast), so every producer is a spare for every other.
2. The swarm density is saturated: every hive sits at the +50% cap, most far past it.
3. The fuel stock (3.5M) outlasts any hit.
4. Damage heals for free.

The user's direction: solve it through vanilla's own systems, with no new hidden ledger and no
invisible maths.

- 2026-12-11: "An inaccessible planet drops out of the density by definition no? it should be based on accessibility always."
- 2026-12-11: "We could make tac bombardment disrupt spaceport which effectively makes the colony inaccessible."
- 2026-12-11, on the Spaceport's removal in October: "the network idea was just to replace distance
  from coreworlds accessibility buff/negative ... really the two can coexist."
- 2026-12-12: "maybe we have fleets carry out actual raids rather than sieges if they don't have enough
  marines to effectively siege a world. As a raid targets a specific resource and industry so by
  vanilla causes shortages ... I think simplicity wise we keep shipping stuff off. Fleets could then
  also bring back resources that they raided."
- 2026-12-12, on a disrupted port: "my preference is to keep inline with vanilla wherever possible",
  then "true vanilla -50%". On a blockaded hive: "vanilla's -60%".
- 2026-12-12, on vanilla's distance line: "why don't we just have it in tooltip ... I don't want
  invisible maths happening. Accessibility is supposed to represent the actual accessibility." Then,
  told it measures distance from other colonies: "for the threat it makes zero sense ... they dont
  trade with human factions. i told you to get rid of it ages ago ... it certainly should not".

## 2. What changes

| | Today | Spec |
|---|---|---|
| Port | None on a hive world (round 4, 2026-10-25) | Every hive world has a Spaceport again |
| Port disrupted | Not possible | Vanilla's rule: its +50% is gone, 5 units of shipping fewer |
| What disrupts the port | Nothing | The tac raze, the sat bomb, a ground raid |
| A blockaded hive | Shipping landed at zero | Vanilla's rule: -60%, or -30% at even strength |
| Vanilla's distance line | Lifted from the tooltip, still counted in imports | Gone from hive worlds: not shown, not counted |
| Density | Every other hive's strata, by distance | The same, each world counted by its own shipping |
| A fleet with too few marines to siege | Bombards, or waits | Raids the surface: vanilla's raid to disrupt |
| A raid's shortage | Vanilla applies it, the Core never sees it | The Core reads it |
| Convoys, shipping disruption | None | None (section 7) |
| Producers, the Core's demands, the planner, the fuel stock | | Unchanged |

## 3. The port and the blockade

**The port returns.** `foundColony` adds it as an essential structure again and a load pass adds it to
every live hive (the reverse of `ensureSpaceport`, which today removes it). It cannot be shut down,
only disrupted.

**It asks for nothing.** Vanilla's Spaceport demands fuel, supplies and ships and supplies crew. The
Core already holds the fuel slot (size - 2). The hive's port is the mod's own industry (its own id,
its class extending vanilla's `Spaceport`), shown as "Spaceport", with the demands and crew supply
stripped. `getPort` reads the new id. The hive port leaves with the hive when the world changes hands.

**Disrupted, it loses its +50%** (the user, 2026-12-12). That is all vanilla does to a disrupted
port: `Spaceport.apply` drops its accessibility line and keeps `hasSpaceport` true (`hive-economy.md`,
"The disrupted-port rule", tested on Jannow). The mod adds no rule of its own; it only stops
cancelling vanilla's (section 4).

**Blockaded, the world takes vanilla's penalty** (the user, 2026-12-12). `BlockadeFGI`: -60% at full
strength, -30% when the blockaders roughly match the defenders. The hive's line, "Blockaded", is
`threatinc_blockadeAccessPenalty` (0.6, the figure the Threat's own blockade of a human colony
already uses) times `ThreatBlockade.hiveCut` (a half or all). This replaces the 2026-10-25 rule that
any blockade lands shipping at zero. The blockade's cut of the world's output into the hive's stock
(`ThreatColonyUpkeep.importCut`) is unchanged.

**What each does to a world:**

| Total with a working port | Shipping | Port disrupted | Blockaded | Both |
|---|---|---|---|---|
| +50% (saturated) | 10 units | 5: settles at size 6 | 4: size 5 | 0: size 1 |
| +30% | 8 | 3: size 4 | 2: size 3 | 0: size 1 |
| +10% | 6 | 1: size 2 | 0: size 1 | 0: size 1 |

- **Imports.** An importer above the size its shipping feeds starves down to it and holds there
  (`coreState`: one unit short holds, two starve a size per 90 days, four a size per 30). With its
  port disrupted a saturated size-8 importer falls to 7 in 30 days and to 6 in 90 more; a size 6 only
  stops growing. A blockade at even strength (-30%, 7 units) costs it nothing.
- **Exports.** Vanilla caps each exporter by its own shipping (verified, section 11), so a refinery
  on 5 units exports 5 at most. If it was the hive's biggest, the tier falls.
- **Density.** The world counts for half or less in its neighbours' swarm density (section 4).
- **The stock.** `importCut` already holds half of a disrupted port's output from the hive's stock
  (`PORT_DOWN_CUT`). That matches the rule and stays.

**So each hit is a cap, not a kill.** A disrupted port or a blockade alone holds a dense region's
importers at size 5 or 6. Only the two together, or either one where the hive is thin, cut a world off.

**What disrupts the port** (vanilla's actions and vanilla's days; the user, 2026-12-12):

- A saturation bombardment (`ThreatSatBomb.drop`; `ThreatSatBomb.targets` now lists the port): the
  same `satBombDisruptDays` (365, vanilla's `bombardDisruptDuration`) as everything else it disrupts.
- A ground raid, by vanilla's raid-to-disrupt days (section 5). The player's raid dialog does the same.
- Not tactical bombardment: vanilla's Spaceport is not one of its targets (no `tactical_bombardment`
  tag), so the tac raze leaves the port alone.

## 4. Accessibility: the swarm density alone, nothing hidden

**The hidden line.** Vanilla gives every colony a line for its distance from the centre of its
economy group, "Proximity to / Isolation from other colonies" (`core_base`): +50% less 2% a light year.
Hives are their own group, so on a hive it is distance from the middle of the swarm. The user had it
taken off hive worlds on 2026-10-27, and since then `applyHiveAccessibility` has lifted it at every
poll. That only hid it: vanilla writes it back on every economy step just before it works out
imports, so every open hive has imported at its tooltip's total plus this line (`facts.md`,
2026-12-07 and 2026-12-12). On the save:

| Vanilla's line | Hive worlds | Imports today |
|---|---|---|
| +30% to +50% | 44 | 13 to 15 units |
| +10% to +30% | 116 | 11 to 13 |
| 0% to +10% | 28 | 10 to 11 |
| -10% to 0% | 50 | 9 to 10 |
| below -10% | 18 (mean size 2.7) | under 9 |

**It goes, for real** (the user, 2026-12-12, after first saying to show it: "for the threat it makes
zero sense ... i told you to get rid of it ages ago ... it certainly should not"). The swarm density
is the hive's only distance figure. Vanilla's line neither shows nor counts on a hive world.

**Why lifting it never worked, and what does.** Vanilla writes the line inside `CommodityMarketData`'s
constructor, for every market of the group with no condition: it reads the market's shipping for
exports, calls `getAccessibilityMod().modifyFlatAlways("core_base", ...)`, then reads shipping for
imports. The mod has no hook between the write and the read. So the hive world's accessibility stat
itself refuses the write: a `StatBonus` subclass whose `modifyFlatAlways` ignores `core_base`, put
into `Market.accessibilityMod` (a protected field, set by reflection) when a hive world is founded
and on load, and swapped back to a plain `StatBonus` when the world changes hands. If the swap
fails (a game update renames the field), the fallback is an exact cancel: the line is left in place
and listed, the Swarm density line is landed against it and never lifted, so the total is still the
density's at every read. The special case that kept the line under a blockade (2026-12-07) goes.

**Lines on a hive world after this:**

- Spaceport: vanilla's +50%, gone while the port is disrupted.
- Colony size, Part of core worlds, Hostilities: vanilla's, where they apply. They are already inside
  the landed total, so they move no figure.
- Swarm density: the mod's. It lands the total at the density's figure, whatever the lines above add
  up to.
- Blockaded: -60% or -30%, while a blockade holds.

**The density's total.** -30% to +50% from the strata density (`hiveDensityAccess`), which is what
the tooltip has always said. The +50% cap (the user, 2026-12-12: "let's cap it 50% and most
importantly the accessibility figure needs to be accurate in game no hidden modifiers") is the
density's own maximum; nothing sits on top of it. No hive world asks for more than 8 units, so the
table in section 3 holds wherever the hive is saturated.

**What removing it changes (not measured).** Every open hive has been importing on density plus
the line.

- Saturated worlds, most of the save: 11 to 15 units become 10. No world asks for more than 8, so
  nothing changes.
- The 68 worlds with a negative line gain what it took.
- Thin worlds near the centre lose a bonus. A young hive's first worlds sit at the swarm's centre
  with little strata around them: the tooltip says about -30%, 2 units, and they have imported on up
  to +20%, 7 units. Every day-0 batch since 2026-10-27 ran with that bonus, so early growth will
  slow, and `densityRef` or `densityAccessMin` may need retuning. This phase needs a day-0 batch
  against the last baseline.

**By accessibility.** `strataDensity` counts each other world's strata times its share of full
shipping: `Misc.getShippingCapacity(other, true)` / 10, capped at 1. A world with a disrupted port or
under blockade counts for half or less; one with both counts for nothing. With vanilla's write
refused the stat reads the same before and after an economy step, so the live figure is safe to
read.

**The scale.** This is a feedback loop: a world with less shipping gives its neighbours less density.
The simulation on the save (`tools/save-analysis/access-sim.pl`) says the slope decides everything:

| Scale | Port-down bombs -> worlds shrinking |
|---|---|
| As coded (1 unit a doubling, ref 6,400) | 30 -> 30: only the bombed worlds |
| 2 units a doubling, re-centred (ref 372,000) | 5 -> 18, 10 -> 33, 20 -> 43, 30 -> 160 |
| 3 units a doubling, re-centred (ref 449,000) | 3 -> 20, 5 -> 203 of 256: a chain collapse |
| 3 units a doubling, floating ref (0.6 x the median world) | 10 -> 31, 30 -> 51, no collapse |

These figures are for a port that cuts a world off entirely and leaves the density altogether, so
every row is an upper bound; the table below is the re-run for the -50% rule.

A fixed re-centred ref cannot serve a whole war: the value that fits 4.4M strata would hold a young
hive at size 3.

**Built (the user, 2026-12-12: "thought we were changing it because everywhere was insanely dense
so there were no real restrictions on colony growth?").** The reference floats: the density that
reads 0% is `densityRefMedianMult` (0.6) times the median hive world's density, recomputed each poll
(`refreshDensityRef`), at 30% a doubling (`densityAccessPerDoubling`, 0.10 before). A world's own
strata count (`densitySelfWeight` 1, 0 before): with a relative reference a young hive's producer is
its largest world, and counting only its small neighbours it read the lowest density of all, which
caps its exports at 2 units.

Re-run with the -50% port rule (a bombed world keeps half its shipping and half its weight):

| Slope, floating ref | Nothing bombed | 10 ports down -> worlds shrinking |
|---|---|---|
| 1 unit a doubling (c 0.25) | 0 shrink | 11, 1 of them not bombed |
| 2 units a doubling (c 0.50) | 0 shrink | 12, 2 not bombed |
| 3 units a doubling (c 0.60), built | 0 shrink | 28, 20 not bombed, 16% of the strata |
| The same with self weight 1 (c 0.61) | 0 shrink | 28, 20 not bombed |

Only the steepest slope makes a bombed port thin the worlds around it. A new game is not measured.

## 5. Ground raids

**Since 2026-12-12 night a raid is for disruption only** (the user: "let's not worry about raid
resources"): no valuables, no loot home, and under vanilla's 25% no raid at all. Grand fleets raid
too. No landing comes before the whole system is suppressed (the user, 2026-12-13): every world of
the expedition bombed, raided, tried or done with; then the marines land on the world they are over
if they can take it, else on the weakest they can (`unsuppressed`, `canLand`, `landingWorld`). What this section says of valuables and loot is the first
build's, kept for the vanilla rules it records. `facts.md`, top entry and the Decisions list.

### How vanilla does it (`MarketCMD`, `impl.campaign.graid`, read 2026-12-12)

- Effectiveness = raid strength / (raid strength + the world's ground defence). Under 25% nothing can
  be disrupted; under 5% nothing can be taken.
- **Raid to disrupt** adds days to one industry's disruption, by the marines assigned and the
  effectiveness (`DisruptIndustryRaidObjectivePluginImpl`).
- **Raid for valuables** puts the loot in the raider's hold and a "Recent raid" line of -N units on
  that commodity's available at the world for 120 days (`CommodityGroundRaidObjectivePluginImpl`).
- Marines are lost by each objective's danger. A hive multiplies the loss (`hiveMarineLossMult`,
  `IncursionManager.modifyMarineLossesStatPreRaid`).
- The player can already do both to a hive from vanilla's raid dialog. Today the shortage does
  nothing to the Core (section 6).

### The fleets'

An expedition over a hive does one of three things, by the marines aboard:

| Marines aboard | It does | Status |
|---|---|---|
| Under `frontMinMarines` | A bombing run: sat bomb first, then the tac raze | Built 2026-12-11 |
| Could not hold a landing | Bombards as now, then a ground raid where it would have landed | Built 2026-12-12 |
| Enough to land (`readyToLand`) | The siege | As now |

The raid sits at the landing gate (`ThreatPurgeFGI.groundRaidInstead`, called from
`SiegeRaidAction.performRaid` on screen and off): orbit has done what it can and the pass would
land. If the marines could not hold as the world stands, they raid and the fleet moves on. Until
now such a force landed anyway. Grand fleets raid too (2026-12-12 night).

- **World.** The one the expedition is over, unless this faction raided it in the last 30 days
  (vanilla's `RECENTLY_RAIDED` flag): then it moves on without raiding or landing.
- **Objectives.** Vanilla's own raid objects, a marine token per 10% effectiveness, dealt one at a
  time in this order: the port, then the world's Refining or Fuel Production (both need 25%
  effectiveness). Nothing is taken for valuables (2026-12-12 night); the targets are the sat bomb's
  that still work (`raidTargets`).
- **Cost.** Marines, by vanilla's loss rule times the hive's multiplier. After a raid the fleet moves
  to the next world. Under `frontMinMarines` it is a bombing run while its ordnance lasts, then it
  goes home.
- **Loot.** It rides with the expedition and comes home with the share of its fleets that do
  (`refundOnReturn`). Fuel goes to the base's reserve. Metals are sold at the base's price (the
  user, 2026-12-12: "metals paid market price"): to the player when the commission is theirs. An
  NPC faction keeps no credit ledger, so its metals are logged and gone. The hive's fuel stock
  (`ThreatFuel`) is not charged: vanilla's shortage line is the cost.
- **Off screen** the same call runs on the expedition's allotment.
- **Name.** The planner's "raid" (`ThreatFleetOrders.dispatchRaid`) is an orbital bombardment order.
  This is a "ground raid" in code, logs and the board.
- **Notice.** One `ThreatNotice`, "Ground Raid": the world, what was disrupted and for how long, what
  was taken.

### What a raid costs the world

| Hit | Effect | Outcome |
|---|---|---|
| Port disrupted | 5 units of shipping fewer | The table in section 3 |
| Refining or Fuel Production disrupted | The world imports instead | Nothing, unless its shipping no longer covers it |
| Valuables, 1 unit short | The Core holds | No growth for 120 days |
| Valuables, 2 units short | The Core starves, a size per 90 days | One size and a third over the 120 days |
| Valuables, 4 units short | A size per 30 days | Four sizes |

The hits add up on one world. A saturated refinery world of size 7, its port and its refinery both
disrupted, must import 7 metals through 5 units: two short, it starves. Disrupting the refinery alone
changes nothing while another producer's broadcast covers it. How many units a raid of a given size
takes is vanilla's formula and is not worked out here (section 11).

### What a raid costs (run 2026-12-13)

Marines lost = every marine aboard x danger x hazard x effectiveness term x hive (vanilla's
`MarketCMD.getMarineLossesStat`, run by `ThreatPurgeFGI.groundRaid`; the log line carries the terms).

| Term | Value |
|---|---|
| Danger | The tokens' average: Spaceport and Fuel Production 16%, Mining 8% (`RaidDangerLevel`) |
| Hazard | The world's hazard rating, 150-225% on Harkad's worlds |
| Effectiveness term | 1.0 up to 50% effective, then a line down to 0.05 at 100% |
| Hive | `threatinc_hiveMarineLossMult`, 1.5 |

Effectiveness = marines / (marines + strata standing). A token per 10%, at most 10; each token is
20 days on a Spaceport or Fuel Production, 30 on Mining.

| World | Aboard | Defence | Effective | Tokens | Lost | Share |
|---|---|---|---|---|---|---|
| New Caldwell | 62,589 | 28,100 | 69% | 7 | 13,199 | 21% |
| Big Ping | 49,390 | 8,700 | 85% | 9 | 4,633 | 9% |
| Komana | 44,757 | 19,200 | 70% | 7 | 11,773 | 26% |
| Ultima Astrid | 32,984 | 8,800 | 79% | 8 | 4,665 | 14% |
| Rathon | 28,319 | 290 | 99% | 10 | 616 | 2% |
| Dyrim | 27,703 | 6,100 | 82% | 8 | 4,235 | 15% |
| Al Nagang | 23,468 | 20,800 | 53% | 5 | 7,435 | 32% |
| Thalos | 16,033 | 73,000 | 18% | - | no raid | - |
| Total | | | | | 46,556 | 74% |

The whole force takes the loss each time. A party of a third of the defence (the 25% gate, 3
tokens) losing only its own share would have cost about 11,300 over the same seven worlds.
Proposed to the user 2026-12-13, not built.

## 6. The Core answers vanilla's shortages

The user, 2026-12-12: "it has demands, i would expect vanilla shortages to affect it ... resource
shortage is a vanilla system". The Core's demand is vanilla's (`FabricationCore` declares metals
and fuel like any industry). What it sees is the better of vanilla's live figure and vanilla's own
import rule recomputed (`availableAt`), because the live figure is one economy step stale after a
world changes size and a world flapped between sizes on it (hw282). That recomputed figure could
not see a temporary shortage, so a raid for valuables did nothing to the Core. Built: `availableAt`
takes vanilla's temporary shortages off (`tempShortage`: a raid's "Recent raid", a lost shipment),
local production included, as vanilla does. The colony screen and the Core agree.

## 7. What stays out

- **Hive convoys and shipping disruption** (the user, 2026-12-12: "simplicity wise we keep shipping
  stuff off"). The review found two more reasons. 40 routes over 256 worlds put a world on a route
  about once in 96 days, too sparse for a parked fleet to cut a region off. And vanilla's danger roll
  (`WarSimScript.getDangerFor`) reads nothing in a hive system: it counts only factions that own a
  market there, and never the player's fleet. Hives stay on `getMarketsWithoutTradeFleetSpawn`.
- **A rule that cuts a world off outright.** Neither a disrupted port nor a blockade lands shipping
  at zero any more; each takes vanilla's own figure.
- **No producer capacity.** Vanilla's broadcast stays.
- **The Core's demands** (fuel at size, starve at one short): not needed for this, judged afterwards.
- **The planner** (`planHiveEconomy`): unchanged. It builds every link once and spreads spares across
  systems; it does not answer one world's shortage, so it will not undo a raid.
- **The fuel stock** (`ThreatFuel`): untouched but for looted fuel. Its switch, `threatPaysPassage`,
  gates nothing in this save but held up to 31 sends a month in early-war batches. Test it off in a
  batch and decide then.
- **The hive answering** (hunting the raider): not in this spec.

## 8. Choices

Decided by the user on 2026-12-12:

- No hive convoys; a fleet with too few marines to siege raids the surface.
- A disrupted port loses its +50% and nothing more.
- A blockaded hive takes vanilla's -60% (-30% at even strength), not zero shipping.
- Vanilla's distance line does not exist on a hive world: not shown and not counted. (Earlier the
  same day the user had said to show and count it; this replaces that.) The swarm density alone
  gives the total, -30% to +50%, so the +50% cap is the density's own.
- Nothing is hidden: the tooltip's total is the figure the game ships on.

- The Core answers vanilla's shortages and nothing of its own.
- Disruption days are vanilla's for every action ("stop inventing code for existing vanilla
  logic"): a saturation bombardment 365, a raid vanilla's days. Tactical bombardment does not
  disrupt a port, because vanilla's Spaceport is not one of its targets.
- The density scale changes: a relative reference (section 4).
- A ground raid's first objective is the port.
- Loot: none - a raid is for disruption only (the user, later that night; first built as
  everything home, metals paid at market price).

Open:

1. **How the port and the density share the world's accessibility.** The user asked what "the
   total" meant; not decided. Built on A.
   - A: with a working port and a free orbit, a world's accessibility is the density's -30% to
     +50%. The tooltip shows Spaceport +50% and Swarm density carrying the rest (0 on a saturated
     world, down to -80% on a world alone).
   - B: every line at its own value: port +50%, density -30% to +30%, capped at +50%. That is 7
     units at the least, so nothing below size 8 is ever held by isolation.
2. **Accessibility and the fleets** (the user's idea, 2026-12-12, "not thought about it properly
   yet"): a colony's accessibility affecting its ability to bud or absorb fleets - the speed, or
   how much; fleets on the way to reinforce a world whose accessibility dropped turning back or
   going to the nearest world. Not built.

## 9. Build order

All five phases are built (jar 2026-12-12 19:45). None has run in the game.

1. **Vanilla's distance line removed.** Check: the log line `Distance line after an economy step`
   reads every hive world refusing it, 0 carrying it, 0 off their landed total; the same after a
   save and load; no hive tooltip lists the line.
2. **The Core's read.** Check: raid a hive's metals for valuables; the Core shows the shortage and
   holds or starves.
3. **Port and blockade.** Check: every hive world lists a Spaceport at +50%; a sat-bombed world
   loses that line and 5 units; a blockaded one reads "Blockaded -60%" (-30% at even strength); a
   healthy world's total is unchanged.
4. **Ground raids.** Check: commission a fleet with a few hundred marines against a strong hive;
   the log's `Ground raid on` line gives effectiveness, days disrupted, marines lost; under
   25% `no raid`. Run 2026-12-13.
5. **Density.** Check: the log's `Swarm density: reference` line; a disrupted port's neighbours
   read lower; how many worlds start shrinking in the user's save (the simulation says none).

Then a day-0 batch against the last baseline (hive count, mean size, strata) before any release.

## 10. Code points

- `ThreatColonyManager.applyHiveAccessibility`, `ISOLATION_MOD_ID`, `hiveBlockaded`, `shippingAccessibility`,
  `hiveDensityAccess`, `strataDensity`: sections 3-4.
- `ThreatColonyManager.ensureSpaceport`, `maintainPorts`, `getPort`, `foundColony`: the port's return.
- `ThreatColonyManager.availableAt`, `coreState`, `nextSizeFed`: the Core's read of a shortage.
- `ThreatBlockade.syncHive`, `hiveCut`, `HiveBlockadeCondition`: the blockade's strength, unchanged; its line is new.
- `ThreatColonyUpkeep.importCut`, `reachesStock`: the stock's cuts, unchanged.
- `ThreatGroundFronts.hiveRazePerDay` and its callers, `ThreatSatBomb.drop`: what disrupts the port.
- `ThreatPurgeFGI.siegePass`, `dryRaid`, `satBombTarget`, `performRaid`, `refundOnReturn`: the ground raid.
- `IncursionManager.modifyMarineLossesStatPreRaid`, `reportRaidToDisruptFinished`: the player's raid hooks, already there.
- `HiveVitalityCondition`: keeps `setHasSpaceport(true)`, as vanilla does for a disrupted port.
- `ThreatMapFog`: the import fix of 2026-12-11 (jar 19:35) is still not run in game and this builds on it.
- Vanilla: `Market.accessibilityMod` (protected), `StatBonus.modifyFlatAlways`: where the distance line is refused.
- Vanilla: `CommodityMarketData.computeBaseAccessibility`, `BlockadeFGI.getAccessibilityPenalty`,
  `MarketCMD.getRaidEffectiveness`, `getRaidStr`, `DISRUPTION_THRESHOLD`, `VALUABLES_THRESHOLD`,
  `DisruptIndustryRaidObjectivePluginImpl`, `CommodityGroundRaidObjectivePluginImpl`, `Spaceport`.

## 11. Verified, and not

Verified against vanilla RC9 on 2026-12-12 (`facts.md`, the 2026-12-12 entries):

- Exports are capped by the exporter's own shipping (`CommodityMarketData`, javap).
- A disrupted vanilla Spaceport keeps `hasSpaceport` true and loses only its accessibility line.
- A raid for valuables puts a 120-day shortage on the commodity; a raid to disrupt adds days to the industry.
- Vanilla's distance line is +50% less 2% a light year from the size-weighted centre of the market's
  economy group (`computeBaseAccessibility`, `accessibilityDistFromCOM` 50), and hives are their own group.
- Vanilla's blockade is an accessibility penalty of 0.6, halved at even strength (`FGBlockadeAction`, `BlockadeFGI`).
- Vanilla writes the distance line for every market of the group with no condition, between the
  export read and the import read (`CommodityMarketData`'s constructor, javap); `StatBonus.modifyFlatAlways`
  is public and not final; `Market.accessibilityMod` is a protected field with no setter.

Not verified:

- Phase 1 in the game. It is built (jar 2026-12-12 18:08: `HiveAccessStat`,
  `ThreatColonyManager.refuseDistanceLine`, `checkDistanceLine`) and passed out of the game on the
  game's own Java and a real `Market` object: the stat was swapped in, the line refused while the
  world is the Threat's and let through for a human owner, and XStream wrote and read the class
  back. The game's mod sandbox (`ScriptClassLoader`) blocks `java.lang.reflect` but not the method
  handles the swap uses. It has not run in the game: the launcher crashed on Play each time it was
  started from the session (`testing-harness.md`, the end). The pass is one log line after an
  economy step, `Distance line after an economy step: N hive worlds, N refuse it, 0 carry it, 0 off
  their landed total`, and the same line after a save and load.
- How much slower a young hive grows without the hidden bonus (section 4).

- The counts in section 4's table: computed from the save dump's positions with each world weighed
  by its size; vanilla's weight is a function of size not read out of the bytecode.
- How many units short a raid of a given size leaves a hive, and how many days it disrupts for.
- That vanilla's raid dialog lists the hive's port as a target once it is an industry on the world.
- That loose cargo in a returning fleet's hold reaches the reserve (`refundOnReturn`, `ThreatReturns`).
- Which path hands a hive world to a human owner, and that the hive port leaves with it.
- What vanilla's Spaceport asked of a hive before phase A, and whether a shortage of it cut anything.
- The simulated figures: end states with the planner frozen, the disruption never lapsing and a
  bombed world cut off entirely.
## Suppressing a system (built 2026-12-13)

The human strategy against a hive system, as the user set it over four rounds (`facts.md`, "DECISIONS
2026-12-13"): every world but the landing world is put out of the fight, then the marines land.

**What takes a world out.** A hive world buds, absorbs and breaks a swarm up onto a front only while
its port works and no full blockade holds its orbit (`ThreatBudding.sealed`). Sealed, it raises no
fleet and takes none in, and with nothing imported its Core starves. Only its neighbours can defend
it, which is why the whole system is suppressed first.

**The hive's answer.** The system buds its defence when a hostile warfleet enters it
(`ThreatBudding.pollEntry`), sized to the intruders as the rally is (`systemDefenceMargin`), each
unsealed world its share, held over itself. When the intruder comes over a world, that world's rally
calls the others' swarms (`ThreatPosture.rally`). The swarms stand while the intruder is in the system.

**From the sighting (the user, 2026-12-14; jar 14:36:20; run once, hw344a - `game-runs-2.md` s101: it holds a system warned 7+ days ahead with the mass, and 11 of 17 sieges were first seen on arrival).** A hive under 20,000 strata
buds 80 FP a day and is sealed about five days after the navy arrives, so a system that waits for the
entry raises 400 FP; and hw343a's Meros shipped 751 FP to a strike staging five days before a siege it
had watched for 52 days arrived (`facts.md`, "WHY DO THE SMALL HIVES NOT BUD A DEFENCE"). Two rules,
both read from the swarm's own contacts (`ThreatSwarmIntel.siegesBound`: every siege it has a contact
on, however old, that has not ended, aborted or turned for home; fogged games only):

- `ThreatBudding.pollEntry` weighs a siege seen bound for the system as one in it - the larger of the
  two readings - so the Defend orders go out at the sighting and the swarms stand until the siege is
  gone. `systemDefenceOnlyIfEnough` still applies. Knob `threatinc_budOnSiegeSighted`.
- `ThreatBudding.holds(world)`: a world of that system gives nothing out of it - no strike share
  (`ThreatColonyManager.strikeGivable`, so its spare leaves the strike fund too), no stance or staging
  shift (`ThreatBudding.shift`; `pollSighted` drops one already budding and settles its pool), no spare
  swarm to another system's rally (`ThreatPosture.regionalPool`), no seeding wave
  (`ThreatColonyManager` beside `seedReady`). Inside its own system it gives as before. Knob
  `threatinc_holdOnSiegeSighted`.

To watch in the next run: a siege seen at launch is 50-80 days out, and the system's worlds stand
budded down to their floor stratum for all of it.

**The split** (`ThreatPurgeFGI.split`, `tendGroups`, `release`). World by world took ten weeks over
Harkad's eight and the landing never came (`facts.md`, "THE SEQUENTIAL SUPPRESSION RUN"). In the
target system the expedition divides: the body to the landing world, a task group to every other
world - `splitGroupMargin` times the swarm over it, the heaviest budders first, carrying that
world's raid party. A group raids once it outweighs the swarm over its world, is free when the port
is down, holds a world too strong to raid, and falls back when outweighed. The body waits over the
landing world, sealing it, until nothing is left to suppress. Without live fleets, or with
`splitEnabled` off, the order below runs world by world.

**The fuel** (`ThreatPurgeFGI.satBombGroup`, `bombsOwed`). Siege fuel past the passage is one pool on the
expedition. A task group that holds its world's orbit drops a sat bomb from it before it would raid - a year off
every industry, no marines - when the pool covers the bomb past those of the groups formed before it; where it
does not, the group raids. The body's bombardment of the landing world burns what the bombs leave.
`ThreatSuppression.assess` counts the same bombs, the heaviest budders first, and asks no raid party for a world
its bomb covers. Nor does the split: a world the pool will bomb sends its group with no marines (`tickSplit`'s
`bombs`), a held group takes no party while its bomb only waits for it to gather (`bombCovers`), and the groups'
heavy armaments stay with the body for the landing (`moveArms`). Run 2026-12-13 13:36: seven worlds bombed in
eleven days for 210,000 fuel, then the system taken world by world (`facts.md`, "THE SAT-BOMB SIEGE").

**Going on** (`ThreatOnward`). A front that eradicates its hive does not send everyone home while another world
can be taken. `ThreatGroundFronts.hiveGroundVictory` asks `ThreatOnward.goOn` before it evacuates: with fleets of
the front's faction still on Defend over the dead world, `pick` chooses the system's weakest hive the survivors
can land on (`ThreatPurgeFGI.canLand`) whose swarms those fleets outweigh by `onwardOrbitMargin`, and only while
every other hive is suppressed. The survivors are carried in a `Leg` (the old front object, off the map), the
fleets' orders are moved to the new world (`retarget`), and `ThreatOnward.poll` (each `ThreatFleetOrders.poll`)
lands them through `landOrReinforce` once the fleets over it are `onwardOrbitMargin` x its swarms and the orbit is not contested (60% of the fleet was asked for until a run where most of it crept there at burn 1 - vanilla's Go Dark, now taken from every fleet under orders, `ThreatFleetOrders.noStealth`),
with the veterancy they left with. A world that can no longer be landed on is replaced by another pick; with none,
or after `onwardDays`, the survivors go home by `evacuate` and the orders end at the next poll. The expedition's
log takes its lines through `ThreatPurgeFGI.journalFor` (the `ExpeditionLog` listener each fleet still carries).

**The mission** (`ThreatSuppression.assess`). An attack is a bombing with no marines, a siege when
its fleet, marines and term cover what suppressing the system takes, else a raid: ports raided,
nothing landed. The Attack prompt shows the type and the three needs.

**The expedition's order of work** (`ThreatPurgeFGI.groundRaidInstead`):

1. The landing world is chosen at the first pass: the weakest the marines can take (`chooseLanding`),
   chosen again if that changes. It is not raided or sat-bombed; the fleets over it seal it.
2. Every other world is raided for its port (`raidTargets`). Another industry goes down only where
   the world would feed its own Core with the port down (`starvesAlone`).
3. A raid is the smallest party that passes vanilla's 25% gate - a third of the world's defence -
   and loses marines from that party alone (`groundRaid`).
4. A world the marines cannot raid is held by a blockade group the expedition leaves over it
   (`formBlockade`, `ThreatFleetOrders.adoptBlockade`).
5. A port within `reRaidDays` of working again is raided once more; no landing while any world still
   has something to raid (`unsuppressed`).
6. Then the landing.

Knobs: `fleetsNeedPort`, `budOnSystemEntry`, `raidGateParty`, `raidPortFirst`, `reRaidDays`,
`blockadeGroupEnabled`. What the player reads: the Fabrication Core's description, and "Swarms: none
budded or absorbed" on its tooltip while the world is sealed.
