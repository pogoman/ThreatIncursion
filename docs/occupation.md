# Occupation without ownership (2026-10-27)

The user's direction (2026-10-27): the Threat never takes a human world. A landed army
occupies it, infests and feeds on it, and the owner keeps the market, so the world can be
pushed off and reclaimed. Industries are claimed one by one, each marked, each pinned
disrupted at the maximum; what the industry exports feeds the army, so the more it holds
the more troops it has - strata on the world without a hive. This note says what the engine
(0.98a-RC8: `starfarer.api.jar` by javap, sources in `starfarer.api.zip`) allows, what the
mod already has, and the choices left. Read before `strata-are-the-threat.md` 13, which
this supersedes at its end state (a ground victory no longer seeds a hive).

## 1. What already exists

- **The infestation (phase E, built 2026-10-25, untested).** `ThreatGroundWarCondition.apply`
  multiplies every industry's supply by (1 - `ThreatGroundFronts.infestShare`), the share =
  districts held / size; `feedOnWorld` grows the front's strata (`GroundFront.marines`) by
  `coreStrataPerSizeMonth` x size x share / 30 a day. The fronts table reads "+N/d".
- **Industries seized one by one.** `ThreatGroundFronts.seizedIndustries`: held / size of the
  world's disruptable civilian industries (not Population, not the defence structures, not
  ours), in id order so the same ones stay seized poll to poll, each pinned disrupted at
  `districtSeizeDays` (`pin`), released when the district is retaken. The condition's tooltip
  already names them.
- **The end state is the only part the user does not want:** `colonyGroundVictory` ->
  `ThreatColonyManager.convertConquered` tears the market down and founds a hive
  (`conquestConverts`). Everything above runs while the world is still the owner's.
- **Reclaiming** exists both ways: Push / Dig in, counter-attacks and the line retake
  districts (`ground-war-defenders.md` "The defenders choose too"); `pin` recovers.

So the ask is a change of end state plus three visible things: per-industry claims on their
own clock, a marker on each claimed industry, growth from what each one makes.

## 2. What the engine allows (verified)

**Ownership.** `MarketAPI.setFactionId` is the only switch and only our code calls it
(`convertConquered`, outposts). Not calling it keeps the world the owner's for ever, with no
engine objection: a front, a condition and pinned industries are all per market and faction
blind.

**One engine rule can still take the world away:** `DecivTracker` (vanilla, monthly) warns
and then decivilises any market with stability 0 for `decivMinStreak` 3 months running and
half its 12-month history at 0, at 10% a month over the streak - and our own
`processPendingDecivChecks` would then turn the ruin into a hive. A fully infested world
(every supply x0, shortages everywhere) will sit at 0. The escape is vanilla's own: the
market memory flag `$core_noDeciv` (`DecivTracker.NO_DECIV_KEY`) stops both the warning
and the deciv. Set it while a Threat front stands, clear it when the front is gone.
Story-critical worlds are exempt anyway.

**Per-industry state.** `Industry` objects are per market; `getAllSupply()` and
`getSupply(commodity).getQuantity().modifyMult(id, mult, desc)` are per industry (the
condition already walks them). A claim clock per industry is a map in `GroundFront`
(industry id -> days), which is already persisted in the save. Industries can appear
(build queue) or vanish (shut down, raided) under a front: the map is reconciled against
`market.getIndustries()` each poll, as `seizedIndustries` is today.

**Disruption.** `Industry.setDisrupted(days)` writes an expiry into market memory; no cap
in the engine. `canBeDisrupted` is false only for Population & Infrastructure (and our own
structures). The industry card reads `getBuildOrUpgradeProgressText`: "Disrupted: N days
left", counting down, red. A clock that climbs reads "Disrupted: 361 days left" rising a
day a day, which is odd; a clock pinned at a fixed figure (as `pin` does) reads one steady
number. Either is a one-liner.

**The catch: a disrupted industry produces nothing.** `BaseIndustry.isFunctional` is false
while disrupted and vanilla's `apply` then books no supply and no demand. So "disrupted"
and "the swarm eats its export" cannot both be read off the industry: once it is disrupted
there is no export figure. Two shapes, both engine-trivial:

| Shape | The industry | What the swarm grows on | How the card reads |
| --- | --- | --- | --- |
| A. Disrupted | pinned disrupted, zero output and demand | a figure of what it WOULD make: its spec's base supply at the world's size (`hive-economy.md` "Vanilla industry numbers"), or a flat per-industry rate | "Disrupted: N days left" in red, vanilla's own look, nothing else to draw |
| B. Eaten | runs, its supply x0 for the market (`modifyMult`), demand still booked | the industry's real output units (`getSupply(c).getQuantity().getModifiedValue()`) or its credits (`CommodityOnMarketAPI.getExportIncome`) | the card looks normal; its tooltip lists "Threat infestation x0" on each output |

Shape A matches the user's words (disruption climbs to the max). Shape B gives a true
"export eaten" figure. A hybrid - disrupted, and the growth read from the base supply
table - is what the user described and is what section 4 recommends.

**A marker on a claimed industry.** The card draws `Industry.getCurrentImage()` and
`getCurrentName()`, and the tooltip comes from `createTooltip`. Vanilla's `BaseIndustry`
returns the spec's image and name, so only a plugin subclass can change them per market.
Four routes:

1. **Own every vanilla industry plugin.** The precedent is `ThreatPlanetaryShield`
   (`industries.csv` row with our class, XStream alias to vanilla's name so saves stay
   portable - holds while the subclass declares no instance fields, which an override of
   `getCurrentImage` / `getCurrentName` / `addRightAfterDescriptionSection` satisfies).
   Vanilla has 17 plugin classes across ~33 rows (10 station rows share `OrbitalStation`).
   Cost: 17 three-method subclasses, the full vanilla rows copied into our `industries.csv`
   (every column, re-copied on a vanilla patch), and one "infested" overlay image or ~30
   variants. `IndustrySpecAPI.setPluginClass` also exists, so the re-pointing can be done
   at mod load without copying the csv - but an industry instance already in a save keeps
   its old class until replaced (the shield migration at `ThreatIncModPlugin` 178-194
   shows the remove / add / carry-over of AI core, improvement, special item, build
   progress and disruption), on every market in the sector. This is the only route to a
   true per-industry icon, name ("Mining - infested") and tooltip line. It collides with
   any other mod that overrides the same rows; vanilla-only is the platform, so acceptable.
2. **One condition icon on the world.** The existing `threatinc_ground_war` condition with
   its own icon (`market_conditions.csv`), shown on the planet card and colony screen,
   tooltip listing the claimed industries and the growth. Zero engine risk, already half
   there. Per world, not per industry.
3. **A visible structure card "Threat Infestation"** in the industry grid, with our image,
   beside the industries it has claimed (the hidden `ThreatSiegeMalus` carrier made
   visible, as `FabricationCore` is). Its tooltip is the list. Per world again, but it sits
   where the player looks at industries.
4. `IndustrySpecAPI.setImageName` - global, every market at once: no.

**Growth and troops.** `GroundFront.marines` is the army's strata, persists, shows on the
fronts table and fights the line. "Convert it to more swarms" in space is mod code, not
engine: `ThreatBudding` spawns the hive's fleets from strata and is hive-only today, and
spawning a fleet at any planet is routine. Whether an occupied human world buds fleets or
only grows ground troops is a design choice, not an engine one.

**What vanilla keeps doing to an occupied world the owner still holds.** Its patrols spawn
while the military structure is functional (not while we disrupt it); trade fleets keep
coming for goods it no longer makes; its shortages and stability hit the owner's economy and
the player's own markets when the world is theirs (the intended ripple, phase E); the
player can still queue builds there; pirates and other factions raid it as before. The
mod's own council sees no hive (`isHiveTarget` false), so NPC grand fleets will not sail
for it; relief (`relief-holds-and-bombards`) does answer a front on an owned world and is
the doctrine that fits.

## 3. What is not possible or not worth it

- No per-industry icon without owning the plugin class (route 1). Vanilla exposes no
  overlay, badge or per-instance image hook.
- No "disrupted and still producing": disruption is a hard off in `BaseIndustry.apply`.
- The disruption text cannot be reworded without the subclass either; the number can be
  chosen (steady pin or climbing clock).

## 4. Recommended shape (to decide)

Ownership never moves; `$core_noDeciv` while a front stands; the ground victory becomes
"every industry claimed" with the army staying as the garrison it is today
(`digInAtConquest` without the conversion). Each claimed industry pinned disrupted
(shape A), claims advancing one industry per clock in a fixed order (or on the district
line as now), each claim growing the army by the industry's base supply at the world's
size (a Mining at size 6 feeds more than a Farming at 3), the figure in strata a day as
`infestGrowthPerDay` is now. Marker: route 2 now (condition icon + list), route 1 later if
the user wants the icon on the card itself. Knobs: claim days per industry, strata per
output unit, whether the occupied world buds fleets.

**DECIDED (the user, 2026-10-27 dialog):** marker = route 3, a visible Threat Infestation
structure card; shape B, a claimed industry runs and its output is eaten (x0 to the market,
the units feed the army); claims on their own clock, one industry per `occupationClaimDays`
in a fixed order; an occupied world BUDS FLEETS from its strata too, a new source of swarms
in human space. Ownership never moves.

## 5. BUILT 2026-10-27 (jar 14:09, untested, uncommitted)

- `ThreatOccupation` (new): `occupies` (a Threat front on a human world in the economy, knob
  `occupationEnabled`), `holdsAll` (every district), the claim clock in `tick` (one industry
  per `occupationClaimDays` while a district is held, `claimable` in id order, Population /
  defence structures / ours excluded; claims of industries gone from the market dropped), the
  growth (`growthPerDay` = `eatenUnits` x `occupationStrataPerUnit`: troops to the front while
  districts are contested, `budPool` once every district is held), `bud` (a garrison swarm of
  the pool at `occupationBudFP`, "Infestation Swarm", on `ThreatSwarmDefend` over the world for
  as long as the front stands, home = none so it despawns into hyperspace when the front
  goes), `occupy` (the victory: stance entrench, "World Occupied" notice once), `release` (a
  district retaken releases the defenders' pick - military first, soonest lost; logged, no notice since 2026-12-09), `holdDeciv` (`$core_noDeciv`
  + `DECIV_HELD_KEY` renewed 90 d a tick, the `raiseUnrest` guard).
- `ThreatInfestation` (new): the visible structure card `threatinc_infestation`
  (industries.csv: structure, unraidable, no_saturation_bombardment, Swarm Nexus image, order
  9990), installed by `syncSiegeState` while anything is claimed; tooltip: Claimed, Next in N
  days, Eaten units / strata a day, troops on the ground or the budding pool.
- `ThreatGroundWarCondition.apply`: under the occupation, every claimed industry's supply
  x0 ("Threat infestation"), the units before the cut summed into `front.eatenUnits`; every
  other industry unmodified. Tooltip: "Claimed by the swarm", "Next claim", "The swarm eats N
  units a day". With the knob off, phase E's share cut as before.
- `ThreatGroundFronts`: `GroundFront.claims / claimDays / eatenUnits / budPool /
  occupiedAnnounced`; the tick calls `ThreatOccupation.tick` where `feedOnWorld` was (gone);
  the line resets its progress instead of taking a district past the last; the seized
  industries are no longer pinned disrupted under the occupation (`districtSeizeDays` only
  with it off); `colonyGroundVictory` occupies and returns before the teardown;
  `loseStratum` releases one claim; `infestGrowthPerDay` reads the occupation's figure.
- `ThreatWarBoard`: a front holding every district reads "occupying" in place of its stance.
- Knobs (settings.json, LunaSettings.csv, no migration): `occupationEnabled` true,
  `occupationClaimDays` 30, `occupationStrataPerUnit` 1.0, `occupationBudFP` 60.
- Not touched: `lastStratumProtected` (a story-critical world with `destroyStoryCritical`
  off is still never fully held), `ThreatAidMissionIntel.strikeLanded` (the defence contract
  no longer fails at the victory - the colony is not lost), the attrition rule (an occupying
  army at entrench still bleeds by it; the growth is what offsets it).

**Verify:** a Threat landing holding a district claims an industry on day 30 with the
notice, the colony screen shows the Threat Infestation card and the industry's supply
tooltip reads "Threat infestation x0"; the fronts table's Held cell reads "+N/d" once an
industry is claimed and N = units x 1 a day; the last district taken reads "World Occupied",
the market keeps its faction and the board's front reads "occupying"; at 60 FP of pool an
Infestation Swarm rises and stays over the world; a district retaken drops a claim and the
card goes when the last claim does; the front pushed off ends everything and the industries
produce again; no "Colony Lost" and no deciv warning on an occupied world through a year.

**Fix 1 (2026-10-27, the user's save: two districts of Arkoman held, no marker on the colony
screen).** On a save loaded onto the jar the clock started at zero, so the first claim and the
card were 30 days away, and the old pins on the seized industries had gone with nothing in
their place. Now (1) the card shows from the first district held ("Claimed: nothing yet",
"Next: X in N days"); (2) a front from before the occupation (`claims` null, a district
held) starts with the industries its districts had seized (`seizedIndustries`) as its
claims, their pins lifted (`setDisrupted(0)`), logged "starts with N industries claimed".

**Fix 2 (2026-10-27, the user's Haven screenshot: "no markers on the industries", "a new
military base saying threat infestation", "infesting the battle station next").** (1) The
card is retired: `ThreatOccupation.showsCard` false, `ThreatInfestation.isHidden` true, the
csv row kept so saves holding one still load and `syncSiegeState` removes it. (2) THE
MARKER is vanilla's own shortage icon: a claimed industry demands one unit of the mod
commodity `threatinc_infested` (`commodities.csv`: nonecon, hide_in_codex, no_drop, the Threat
crest as icon) that nothing supplies, set by the condition's apply (`modifyFlat` 1, `unmark`
off a released one and in unapply, `clearUnmodified` drops the empty entry) - the red
shortage icon on the card and a "Threat Infestation" line in the industry's demand list.
(3) Claimable = producers: `isIndustry()` (vanilla's "industry" tag) with a supply - never a
port, waystation, station, defence or Population; claims an older jar made outside the rule
are dropped on the next tick. UNTESTED: whether vanilla draws the deficit icon for a
nonecon commodity, and whether `market.getCommodityData` serves one (if the colony screen
dies in `getAllDeficit`, drop the nonecon tag and give the commodity no demand class).

**Fix 3 (2026-10-27, Haven again: "no icon saying what's been infested (2 districts
taken)").** A district taken claims an industry on the spot: `ThreatOccupation.catchUp`
claims one industry per district held that is not yet claimed, from `takeStratum`
(`onDistrictTaken`) and each tick (so a front from any earlier jar catches up at once); the
clock then claims the rest while ground is held. The dialog's "own clock" stands for the
claims beyond the districts; the user's expectation in play is that held ground reads as
infested industries at once.

**Fix 4 (2026-10-27, the user: "move the icon to the production area ... producing threat
swarm icon ... use the fabrication core icon ... shade the industry a dark green").** (1) The
marker is production, not shortage: a claimed industry SUPPLIES the commodity (renamed
"Threat Swarm", icon `fabrication_core.png`) at the units it feeds the swarm (`modifyFlat`,
at least 1), so its production list reads "Threat Swarm N" and nothing else - its real outputs,
cut to 0, drop off the list (`BaseIndustry.clearUnmodified` removes supply at or below 0).
`eatenUnits` keeps its last full read on a conditions-only pass (the cut entries are gone by
then). (2) THE GREEN IMAGE: `getCurrentImage` is the only per-market hook, so the seven
vanilla producing plugins (Farming, Mining, TechMining, Refining, LightIndustry,
HeavyIndustry, FuelProduction) get field-less subclasses `Occupied*` returning
`ThreatOccupation.image`: the dark-green copy under `graphics/threatinc/industry/occupied/`
(nine files, made from vanilla's by `tint-green.ps1`: luminance x (0.22, 0.55, 0.24)) while
claimed. Wired the planetary-shield way: `aliasPlugins` in `configureXStream` (our classes
write as vanilla's names, vanilla's names load as ours - every Mining in a save is an
OccupiedMining after load, and the save stays loadable without the mod), `registerPlugins`
in `onApplicationLoad` (`setPluginClass` on the nine specs so new industries are ours too;
`loadTexture` on the nine images). Another mod's industry or image is left alone. The colony
screen reads the image when it opens, so a claim made while it is open shows on reopening.

**Fix 5 (2026-10-27, the user's Mining tooltip: "no shading on the card ... I still want the
icon on the industry tile, like a surplus production so highlighted in green ... a png like the
other resource icons, just the main threat ship").** (1) WHY THE CARD STAYED VANILLA: a save
stores an industry under its class's SIMPLE name (`<Mining z=... id="mining">`, 91 of them in
the user's save), so fix 4's alias of the class name matched nothing and every Mining loaded
as vanilla's Mining - the same reason the planetary shield needed `migrateExistingShields`.
`aliasPlugins` now aliases the simple name (`Mining` -> `OccupiedMining`; ours still writes as
`Mining`, so the save stays loadable without the mod), and `ThreatOccupation.ensurePlugins`
is the fallback each tick: a claimed industry whose class is not its spec's plugin is rebuilt
on ours the shield way (AI core, improvement, special item, disruption carried; a build in
progress waits), logged "rebuilt on threatinc.Occupied...". The colony screen reads
`getCurrentImage` when it opens (`marketinfo.intnew`, javap 2026-10-27). (2) THE TILE ICON:
the tile's only commodity row is `getAllDeficit`, drawn in vanilla's red shortage style
(hard-coded `IconRenderMode`), so a green production icon cannot be put there; the swarm
icon is drawn INTO the occupied image instead - `make-icons.ps1` renders the nine images at
2x (380x190), shaded as before, with the icon in a green highlight box top-right (since 2026-10-31 on the
LEFT, vertically centred - the top-right box sat under vanilla's item slot, the user's Haven Military Base
with a Beta Core over it; fill
18/58/24 a190, edge 86/190/96), clear of the shortage row bottom-left. (3) THE ICON:
`graphics/threatinc/icons/threat_swarm.png`, 80x80 with alpha like the cargo icons, is
vanilla's Fabricator sprite (`graphics/ships/threat/fabricator.png`, the ship at the centre
of the Fabrication Core image) alone; `commodities.csv` points at it, so the tooltip's
production list shows the same ship.

**Fix 6 (2026-10-27 evening, the user's save: Haven's Farming "says it's infested" but plain).**
Vanilla's plugins swap the image by condition - Farming draws `farming_low/med/high` by
farmland, Mining `mining_low` / `gas_giant_mining`, Light Industry `_low/_high` and the
`light_industry_orbital*` set, Fuel Production `advanced_fuel_production` - and `image` only
greens a file it has a copy of, so any variant drew vanilla's. All twenty now have a copy
(`ThreatOccupation.IMAGES`), made by `tools/occupied-images.ps1` (the fix-5 recipe, committed;
it reproduces the original nine byte for byte). A new vanilla variant goes in both lists.

## 6. THE HIVE POOL (2026-10-27 evening, the user's decision; built, untested)

> **SUPERSEDED 2026-12-09 (the user, Ilm): the landing keeps no reserve.** `budPool` is gone as a stock: everything below that says "the pool" now means the troops on the front (`front.marines`). Gains land on the front, swarms rise off its spare beyond `groundWant`, and a saved pool is folded into the front on the first tick. `facts.md`, "THE LANDING KEEPS NO RESERVE".


hw292 (round 62, set A from day 0, the first games on the occupation jar) ran clean - 0
exceptions, 0 human worlds consumed, 35-45 worlds occupied a game - and the swarm won, but
the occupation fed on a factory's rule, not a hive's: the claimed industries' output went to
the front at ONE TROOP PER UNIT A DAY (section 5). Raesvelg (Hegemony, size 8) refilled
11,092 FP of troops against 4,738 marines landed in 29 convoys and 4,885 bombed off, and the
front never moved; once every district was held the same output budded a 60-FP Infestation
Swarm every fill (934-1,552 a game), every faction's navy sat on relief at home (5,972 relief
sorties against 730 on the jar before) and grand fleets sailed 3 / 3 / 3 times. The user:
"i want it to behave like a normal threat world, they can dynamically shift troops from
space and back to the siege at will (albeit over time) ... everything is a bit overtuned";
the claims stay ("so you are saying remove the infestation of individual industries?" - no).

**The rule: an occupied world is a hive of its size without the title.**

- **The pool.** The claimed industries feed ONE strata pool (`GroundFront.budPool`) at the
  rate a hive of the world's size grows when fed in full: `coreStrataPerSizeMonth` (200) x
  size a month x the share of the world's producers claimed (`ThreatOccupation.share`,
  claimed of claimable) x `occupationRateMult` (1). A size 8 with every producer claimed
  grows 53 a day, a size 4 with half of them 13. Cap (`cap`): the pool, the strata rising,
  the troops on the ground and the swarms above (`held`) never exceed `ThreatStrata.sizeAt`
  of the world's size - the strata a hive of that size begins at (size 4: 3,200; size 8:
  51,200). `eatenUnits` stays the marker's figure (the "Threat Swarm N" production line).
- **The flow.** Every move is at the hive's flow (`flowPerDay`): `strataFlowPerDay` (400) a
  day, or `strataFlowFractionPerDay` (0.02) of what the occupation holds; one direction a
  tick, the ground first (`shift`).
- **Down.** The ground short (`fabricateNeed`: the hold line or the counter-attack, with
  `fabricateHoldMargin`) draws troops from the pool at the flow, armed by `fabricateArms`.
- **Up.** A force over the world (`hostilePointsNear`) that the Infestation Swarms standing
  (`standingFP`, the swarm's `ThreatSwarmDefend` entries there) do not outweigh by
  `systemDefenceMargin` (1.25) draws a swarm, ONLY IF ENOUGH: the pool and the strata risen
  must cover the want (at least `occupationBudFP`, 60 FP); the strata rise into
  `budRising` at the flow and the swarm spawns WHOLE when they hold the want ("Swarm
  Rising", a garrison swarm on Defend over the world as before). The force gone before it
  spawns, the rising goes back to the pool; short of enough, the swarm stays in the ground
  ("cannot match N FP over it" in the log). No more 60-FP drips to be annihilated.
- **Up under fire (2026-12-18, the user; compiled, not run).** Bombarded (`ThreatGroundFronts.underFire`: a fleet firing,
  or the player's dock bombardment within 2 days, the Threat not holding the space), the swarm rises over
  `occupationFireRiseDays` (1) rather than at the flow, as one swarm of at least
  `occupationBudFP`, and leaves the rest on the ground only if the rest can hold it (`groundWant`). If not, every troop
  goes up and the front ends; the swarm lands again (`reland`) after `defendLingerDays` with the orbit won, if it still
  has the hulls to hold the ground (`relandTroops`; the flagship lands too when the rest fall short, and nothing is left over them; short of that bar it still lands, whole, if it kept `occupationRelandKept` of the fleet points it rose with, `keptEnough`), and flies to the nearest hive otherwise. It stays up while hostile ships are over the world, its landing standing or not (`contesting`). Merely standing over it still meets "only if enough".
- **Back.** The orbit quiet for `defendLingerDays` (10): the swarms above are absorbed into
  the pool at the flow (`absorb`: the smallest first, a hull at a time, the fleet whole when
  down to the bite). The ground quiet (every district held, both gaps 0): troops beyond the
  ground's want (`groundWant` - the hold line and the counter-attack with margin, never
  under a stratum of `strataSizeBase` 400 a district held) re-embark into the pool at the
  flow.
- **Already there, unchanged:** a Defend swarm over its own short front breaks its hulls into
  troops (`defendFabricates` / `fabricateTroops`); the attrition rule bleeds the front; a
  front pushed off ends the pool, the rising and the swarms above with it (home = none).
- **Knobs:** `occupationRateMult` 1 (new, settings.json only), `occupationBudFP` 60 (now the
  least swarm the pool buds), `occupationStrataPerUnit` gone. New front fields `budRising`,
  `orbitQuietDays` (0 on older saves).

**Verify (from day 0 against hw292):** the fronts table's Held cell "+N/d" reads the hive
rate x share and 0 at the cap; a relief over an occupied world draws one whole swarm sized to
it or none; a quiet orbit absorbs the swarm within about 10 days plus the flow; a size-8
occupied world no longer fabricates 11k FP a war; grand fleets sail again (hw290 21 / 25 /
9 sails) and the navies come off relief.

**hw294 (round 63, set A from day 0, jar 18:19:09, capped at w3,500-3,800):** 0 exceptions, 0
worlds consumed, 43-48 occupied, relief sorties 435-536 (hw292 5,972), sends 1,379-1,927, buds
546-1,184, absorbs 682-1,023. **Fix 1 (19:40):** the pool had absorbed every swarm Defend fleet
over the world - the strike fleets that came to defend it - into pools of up to 179k strata
(Cibola, cap 12,800) and budded them back a top-up at a time. Now `absorb` takes only swarms the
pool budded (`BUD_KEY` in fleet memory, set in `bud`), `held` counts only those (`buddedFP`;
`standingFP` still counts every swarm for the want), and neither an absorb nor a re-embark takes
the pool above `cap`. `game-runs-2.md` 72.

**Fix 2 (2026-10-27 23:05, the user: "they should when no threat detected so they help grow colony"):** a quiet orbit (no hostile in the system for defendLingerDays) absorbs ANY swarm of the Threat's on station over the world into the pool - parked strike fleets included, not only the pool's buds (`absorb`, the cap still binds) - and `standDown` sends whatever the full pool cannot take home to its hive to despawn and re-bank (`ThreatSwarmDefend.sendHome`). Why: hw297a kept 60-90 strike fleets parked over sieged and occupied worlds for years, and vanilla's fleet AI weighing them was 60% of the frame (`performance.md`). **Fix 2b (23:18, hw298b first poll):** Athulf stood down 10 swarms (14k FP) with the pool at 0 of 3,200 - `absorb` had returned false on a tick whose bite rounded below one hull, and `standDown` read that as "full". The stand-down now runs only when `cap - held` is under one hull of strata (`ThreatStrata.strataOf(1)`); otherwise the quiet orbit waits for the next absorb tick. **Fix 2c (2026-10-28 01:12, hw300 read):** with the gate in, the stand-down lines read "holds 3756 of 3200, pool 0" and "holds 1675 of 3200, pool 180" - the world was "full" of its OWN buds: `held` counts the budded swarms above, so `absorb`'s room (`cap - held`) was 0 whenever the buds alone filled the cap, and `standDown` sent them home to the hive instead of back into the pool. Now `absorb` picks the smallest swarm that fits, and a bud's own strata are added back to its room (taking it back changes nothing the world holds); a parked strike fleet, which `held` does not count, still needs real room. The stand-down line prints what the world held before the release.

## 7. CONSUMPTION (2026-10-28, the user's decision; built 09:28, trial hw304)

After hw303 (the dribble fixed, 185-193k marines landed, no world freed): an occupied world was a
hive without the title and nobody retakes a hive. The user's plan: "the threat actually full consume
each industry which results in it being destroyed/removed. Ideally we show the progress like when
its building ... once the industry is consumed they no longer generate troops from it and if a world
has no industries left they lift off and find another." Decisions: the builder restores the prior
state one at a time, quickest to build first; military structures are consumed last ("the most well
protected"); no lump reward - the pool is paid over time as before; the number of districts held is
the number of industries consumed in parallel.

**The clocks** (`ThreatOccupation.consume`, from the front's tick after the claim clock): the front's
`consumeDays` map holds days consumed by industry id. `active` picks the claims being eaten: the oldest
claims, as many as districts held (`strataHeld`), a military claim only once no producer stands on the
world. Each advances by the tick; at `consumeTime` (the industry's vanilla build time x
`occupationConsumeMult`, 1.0 - Mining 60 days, Refining 90, Heavy Industry 120, Orbital Works 150)
`consumeIndustry` removes it from the world (`market.removeIndustry`), drops the claim, records the id
in the market's memory (`CONSUMED_KEY`, `$threatinc_consumed`) and logs it (no notice since 2026-12-09, facts.md). No lump:
`growthPerDay` is unchanged, and `share` now reads claimed producers over the producers the world HAD
(consumed ones counted, so an eaten producer feeds nothing); the military feed nothing either way.

**The order** (`claimable` = `producers` then `military`): the producers as before (vanilla's
"industry" tag with a supply, never Population, ports, stations, ours), by id; then the key structures
a holding front wears (`colonyKeyStructures`: Ground Defenses, Heavy Batteries, Patrol HQ, Military
Base, High Command, the Lion's Guard) minus the orbital station, by id, under `occupationConsumeMilitary`.
A district retaken releases ONE claim - the defenders' pick, `nextRelease` - and its clock with it (what
the swarm had eaten of it is saved); see "A claim moves with a district" below.

**The bar** (the user: "show the progress like when its building"): the `Occupied*` plugins - the seven
producers and the two new ones, `OccupiedMilitaryBase` (Patrol HQ, Military Base, High Command) and
`OccupiedGroundDefenses` (Ground Defenses, Heavy Batteries), aliased and registered like the rest -
report `isBuilding` true while `ThreatOccupation.consuming`, with `getBuildOrUpgradeProgress` the
consumption fraction and the texts "Consumed: N days left" / "N days", so vanilla's own card draws its
build bar as the consumption. Wrinkles: vanilla reads a building industry as not functional, which on
a claimed producer changes nothing (its output was x0) and on a military structure nothing either (a
held one is pinned disrupted already); the builder's `projectRunning` reads the world as building, so
nothing is started on it while the swarm eats; a player's own world would offer "cancel construction"
on a consumed card (a removal, no refund - `getBuildCost` is vanilla's) - not handled, player worlds
are not in the batches. The Ground War condition's tooltip adds "Consuming X: N days left" per active
claim and "Consumed by the swarm: N industries".

**The lift-off** (`liftOff`, after the clocks): ground held, no claim left and nothing left to claim
(`anyToClaim` false - every producer and military structure eaten or claimed, or none ever there; one
rebuilding from a retaken district still counts as left, where `next` only waits the rebuild out - the
user, Haven 2026-10-31, 3,559 strata lifted off a world with 5 of 6 districts held the tick the Military
Base went to rebuilding) - the troops, the pool
and the strata rising re-embark as one Infestation Swarm (`ThreatFleetComposer.createSized`, garrison
job) bound for the nearest live hive's bank (`ThreatColonyManager.bindStrayToNearest`, then
GO_TO_LOCATION_AND_DESPAWN at the hive as `ThreatSwarmDefend.sendHome` does; what is shot down on the
way is lost, nothing is teleported); the swarms above stand down (`standDown`); the market is marked
gutted (`GUTTED_KEY`, `$threatinc_gutted`, expires after `occupationGuttedDays` 180) - no strike targets
it meanwhile (`IncursionManager.isStrikeableWorld`), and since 2026-12-15 no strike at another world of its
system makes a first landing on it either (`ThreatStrikeFGI.doCustomRaidAction`, `strikeSparesGutted`: 33 of
141 occupations in hw360a had begun inside the hold, on the yard being rebuilt) and vanilla's deciv is held off for as long - the
Swarm Lifts Off notice goes out and the front is withdrawn (`ThreatGroundFronts.withdraw`; the fronts
tick returns on a front gone). The strike planner picks the next target on its own.

**A claim moves with a district** (the user, 2026-10-31 afternoon, Haven, after a trim-only reading of the
same afternoon was undone: "it kind of makes sense they would try take back the military base first rather
than 5 other random districts ... a district taken either side gives either side a claim to one industry, so
either takes it back or starts consuming (or resuming consuming if it was rebuilding)"): a district the swarm
takes claims one industry (`onDistrictTaken` -> `claimOne` -> `claim`), a district the defenders retake releases
one (`release` from `loseStratum`, before the count drops), a consumed industry's slot takes the next standing
one (`consumeIndustry` -> `claimOne`), and the tick never catches up (its catch-up had re-claimed what a retake
had just freed); `trim` still caps claims at the districts held. THE SWARM'S PICK (`next`): the easiest to
consume first - the fewest days left to eat (`consumeDaysLeftOf` = `consumeTime` x (1 - `eatenShare`)), the
`claimable` order on a tie - "as this gives them more swarm faster"; an industry rebuilding from a retake is
taken only on a district taken (`next(…, onTake)`) and RESUMES: the rebuild mark lifted, vanilla's build ended
(`cancelUpgrade`, past the plugins' refusal since nothing holds the card at that moment), its clock set to
the eaten share, notice "Consumption resumes at N% eaten". THE DEFENDERS' PICK (`nextRelease`): a military
claim before a producer, within each the fewest days from being consumed, the newest on a tie - "humans should
prioritise military buildings, whichever will be lost soonest". No progress rides on the pick: the line's push
is the front's, and the pick is resolved the moment the district changes hands ("if building is lost while
they are pushing then it goes to next and progress is not lost"). THE OBJECTIVE COLUMN (fronts table, after ETA - named Target for an hour; the days column, Objective since
2026-10-24, is ETA now): what the next district decides for THE TAB'S side, like every column (a gaining-side
reading lasted an hour: the swarm at 0/4 on Epiphany read the world's "Extermination") - our landing's next
claim, or our world's next reclaim, in our colour; with no structure decided the layer itself ("District" / "Stratum"), and "Extermination" for whichever side
holds every layer - the landing with all taken ("Consume" for the swarm, which never takes the world), the world with none lost (the user, 2026-10-31); the row tooltip gives both ("Swarm claims next: X, N d to
consume (resumed from the rebuild)", "W reclaims next: Y, consumed in M d"). Source typechecked 2026-10-31,
UNTESTED.

**The cut comes off with the claim** (2026-12-15, `ThreatGroundWarCondition.dropCuts`; `facts.md`, "WHY DID YARDS"): the
x0 on a claimed industry's outputs sits on supply entries vanilla no longer lists, so it is dropped by hand where a
claim ends (`releaseClaim`) and where the front goes (`ThreatGroundFronts.syncSiegeState`) - before that a landing
bombarded out from orbit left what it had claimed making nothing until the next save.

**A landing that ends releases everything** (2026-12-16, jar 15:24, not run; the user, Herzog): bombarded out, ground down,
spent or overrun, the front leaves through `ThreatGroundFronts.remove`, which calls `ThreatOccupation.releaseAll` first -
every claim left rebuilds from its eaten share, as on a district retaken. Before, the clocks went with the front and a
half-eaten industry stood whole at once. The colony's own end (`colonyGroundVictory`, `colonyRazed`) releases nothing.

**The restore** (`ThreatCoreBuild.restoreStep`) - and since 2026-12-15 08:47 the ONLY thing an NPC faction's core
pass builds: REBUILD ONLY is the rule (`threatinc_humansRebuildOnly` true, the user: "i wanted rebuild only to stay
on") - is YARD, MILITARY, REST, AND FREE (the user, 2026-12-15 07:00; run with building on in hw360, not yet
with rebuild only). Order by `restoreRank`: the shipyard, the Patrol HQ / Military Base / High Command that makes the
world a base (`baseMaker`), the other military, everything else; the quickest build within a class. With
`threatinc_restoreFree` (true) a restore costs no supplies, only its build time: the step runs first in the
faction's pass, starts one at every core site that has something to restore and nothing building (`startFree`),
takes those sites off the pass's list, holds nothing and never ends the pass. What follows is the rule it
replaced, still the code's path with the knob off (in the pass after the yard step, before HOME FIRST):
at a core site with consumed industries and no swarm on it, SHIPYARDS FIRST, THE MILITARY LAST (the user,
2026-12-14 22:00; `restorePick`, `restoreRank`: yards, then everything else not military, then the military,
the quickest vanilla build time within a class; of the faction's sites one with a yard to restore starts
first; knob `restoreYardsFirst`. Until then the quickest build first, the user's 2026-10-28 rule: it never
reached a yard, the slowest build, and in the rebuild-only runs hw350a/b every faction's supplies budget
read 0 from day 3,000 - only yards make supplies. Run in hw351-353, `game-runs-2.md` s107.) A consumed id whose
upgrade chain stands on the world is dropped, not restored beside it (`ThreatOccupation.chainMate`, 2026-12-15:
the yard step had raised a Heavy Industry and upgraded it, and a second Heavy Industry was then "restored"). An
industry needs a free slot. Paid as any structure (`ThreatFrontlines.startNew`: the depot, then the
faction's markets in reach) or its price held at the colony (`ThreatFactionStock.hold`); a restore
started is the faction's whole pass. The world KEEPS what the eaten industry had installed (the user,
2026-12-07, replacing "the restored industry is bare"): `consumeIndustry` -> `ThreatOccupation.keepItems` stores
its AI core, special item and improvement in market memory `$threatinc_consumedItems` by industry id, and
`reinstallItems` (every `ThreatGroundFronts.poll`, every market) puts them back once an industry of the SAME id
stands built, outside the swarm's hands (`underConstruction`, `held`), with its own slot empty - the item only
where its spec's params name the id. Player and NPC worlds alike. Logs "keeps what X had installed",
"reinstalls ... on the rebuilt X". Jar 21:28:12, UNTESTED in game. Industries eaten before that build lost
theirs for good; a one-off `restoreStartingItems` put vanilla's nine starting items back on the ledger of the
user's save on 2026-12-10 and was removed the same day (`facts.md`). A player world rebuilds itself. The consumed list drops an id that
stands again by any road (the yard step rebuilds a yard first).

**Knobs** (settings.json): `occupationConsume` true, `occupationConsumeMult` 1.0,
`occupationConsumeMilitary` true, `occupationGuttedDays` 180. **Dumps**: a world's `consumed` and
`gutted`, a front's `claims` and `consuming`. **Logs**: "Occupation: the swarm has consumed X on W",
"Occupation: the swarm lifts off W", "Core build: W restores id". Defaults the user has not confirmed:
Population and the ports never consumed; consumption time = build time x 1; the gutted / deciv hold
180 days; the lift-off re-banks at the nearest hive.

**Fix 1 (09:37, hw304 void):** the plugins' `isBuilding` true made vanilla read a consumed producer as
not functional and clear its supply; `producers` dropped it as "no supply", the tick dropped the claim
as no longer claimable, `next` found only the military, and every occupation lifted off within 60-120
days with 0-2 industries consumed. Now the plugins override `isFunctional` on vanilla's own terms
(disrupted / vanilla-building / vanilla-upgrading only) and `producers` keeps a claimed producer whatever
its live supply reads.

**Fix 2 (09:50, the user's save from the other machine - Haven, 3 districts held, four cards consumed,
"any way to drop the building text?"):** vanilla's card (`campaign.ui.marketinfo.intnew`) writes its big
"Building" label only when the industry is building and NOT upgrading and not disrupted, and draws the
bar (our progress and text) either way - so the plugins report `isUpgrading` true while consumed as well,
and the label is gone. **The release rule (the user, same message: "if the threat loses a district the
industry should start rebuilding from where it was consumed up to ... it shouldnt just instantly be
restored"):** `release` now frees the newest claim BEING CONSUMED (a district held is a consumption
slot and the last slot closes; the newest claim when none is active), and what the swarm had eaten of
it is rebuilt by vanilla's own build - `startBuilding` with the progress set so the days left are the
eaten share of the build time (40% eaten of a 60-day Mining = 24 days), unpaid, the world's own work;
the notice and the log say "rebuilding from N% eaten, M days". A fully consumed industry is still the
builder's restore at full price and time. The four-at-three in the user's save is the fix-1 jar's
bug (with every producer "gone" the military ran in parallel from the start); the clocks only ever
advance for `active`, at most `strataHeld` of them - hw305's dumps (`consuming` against `strataHeld`)
check it.

**A first build under a claim (2026-12-16, the user's save, Chicomoztoc; compiled, not run):** a claim on a
structure still being built stops the build, as it already did for a rebuild. The unbuilt share is its eaten share, so
the card reads "Consumed: N days left", and a release rebuilds it from there. A slot freed by a consumed industry
waits for a first build to stand; a district taken claims it at once. `ThreatOccupation.claim`, `firstBuild`,
`unbuiltShare`, `haltClaimedBuilds` (claims made by older jars).

**Fix 3 (10:00, hw305 first read):** (a) Tigra City - a strike landed, took one district and lifted off at once with "0 industries consumed, nothing left to claim": its Orbital Works was under construction (no supply yet) and nothing else stood; `producers` now counts a producer under construction. (b) No strike for nothing: the strike target pickers (`pickStrikeTarget`, `stagedCandidates`) and the offensive's prong check skip a world with nothing claimable (`ThreatOccupation.worthEating`). (c) Closed economy: a bud stood down was "on no ledger" and its points vanished at the hive; `standDown` binds an unbound swarm to the nearest hive's bank (`bindStrayToNearest`) and sends it there, so its points are re-banked on arrival.

**Fix 4 (12:26, THE HANG - hw306a, hw308b):** fix 3a's `ind.isBuilding()` in `producers` reached the
Occupied plugins' override, which reads `consuming` -> `active` -> `producers` -> `isBuilding` ... without
end; the `StackOverflowError` died in `consuming`'s `catch (Throwable)`, so nothing was logged and the
tick looped for good (jstack: 1,020 threatinc frames). `producers` and `release` now read vanilla's own
flag through `OccupiedIndustry.underConstruction()` (each plugin: `super.isBuilding()`), and `consuming`
rethrows a `StackOverflowError`. Rule: occupation code never asks an Occupied plugin's `isBuilding`,
`isUpgrading` or `isFunctional` - they answer through `consuming`.

**Fix 5 (2026-10-28 evening, the user's save - Haven, Farming "Consumed: 46 days left", a claimed Ground
Defenses with no bar and no green: "military buildings arent actually getting consumed? even though it
says they are").** They were waiting: `active` let a military claim consume only once NO producer stood
on the world, so with two producers chewing a third district's slot sat idle over the claimed Ground
Defenses, and the claimed-military images did not exist (`IMAGES` held the producers only, so the card
drew vanilla's plain picture). Now (1) `active` fills the slots producers first, then the military claims
in whatever slots the producers leave free - the military still come after the producers in priority,
never ahead of one, but no held district idles; (2) the eight military images (ground_defenses,
heavy_batteries, heavy_batteries_orbital, patrol_hq, military_base, military_base_orbital, high_command,
lions_guard) have their dark-green copies (`tools/occupied-images.ps1`, `IMAGES`). Judgement call to
confirm: "consumed last" now means "after the producers in the queue", not "only once every producer
is gone" - with one district held and a producer standing, the military still wait.

**A station over the front (same message: "this colony has a battlestation, the swarm as a priority
should bud fleets to take that out as it multiplies ground defence by 2x/3x").** Vanilla's station
multiplies the ground defence while it flies (OrbitalStation DEFENSE_BONUS: x1.5 orbital, x2
battlestation, x3 star fortress) and holds the orbit against any landing; Haven's came back from its
repairs over the occupation with no swarm fleet left above it, and the pool ("cannot match 281 FP over it,
0 FP in the ground") could never bud against it - under consumption the pool fills only by the lump.
Now `ThreatGroundFronts.stationOverFront` (a hostile station flying, `stationFlies`, over a world the
swarm's army stands on) makes `wantsExpedition` true: the next strike answers it first (relief-first,
`strikeReinforceWeight`), sized by the staged planner to the defence seen x `strikeStagedMargin` - the
station counted (`targetDefence`) - and it goes to that world alone (`launchStrike`'s relief rule). Two
supports: the swarm's army on a world is its eyes in that system (`ThreatSwarmIntel.armyIn`, in
`eyesIn`), so the place's defence figure is a live daily read, not the one from before the landing; and
a front's relief passes the opening gates (`pickStrikeTarget` / `stagedCandidates`: the player grace,
the core-world phase, `warOpen`) - the war there is open, the army is on the ground. The pool's own
only-if-enough rule is unchanged. Jar 17:23:36, untested.

**Fix 6 (2026-10-28 21:29, the user's save - Arkoman: "my forces just took back district on arkoman
and it says we regained 5/5 but now mining is still green and stuck on consumed 34 days left").** The
log: one district held, Mining being eaten, Orbital Works claimed behind it; the retake logged
"reclaims Orbital Works, 1 still claimed ... 0 held". Two faults. (1) `loseStratum` decremented
`strataHeld` BEFORE `release`, so `active` (capped at the districts held, now 0) read empty and the
release took "the newest claim" - Orbital Works - instead of the one being consumed; now the release
runs first, while the slot it was eaten in still counts. (2) A front holding no district kept its
leftover claims: `consuming` stayed true on Mining's clock (the card frozen at "Consumed: 34 days left"),
`isClaimed` kept the green image, and nothing moved until the beachhead was overrun or the swarm
retook ground. Now the last district retaken releases every claim left (`releaseAll`), each rebuilt
from its eaten share as a retaken district rebuilds one - a front holding no district holds no
industry. Mining at 26 of 60 days eaten rebuilds in 26 days ("Building: 26 days left", vanilla's bar),
not 34: the rule is the eaten share (fix 2), the days left on the consumption bar are the other side
of it.

**The army rises against the force over it (same evening, Haven: "the threat have 3-4k units and
still arent making a swarm to take out the battlestation").** The Up rule drew on the pool alone, and
under consumption the pool fills only by the lump - Haven read "cannot match 281 FP over it (0 FP
standing, 0 FP in the ground)" with thousands of troops on the front. Now, the pool and the rising
short of the want, what the front holds beyond `groundWant` (the hold line and the counter-attack with
margin, never under a stratum a district held) comes off the front into the rising at the flow
(`shift`, log "takes N troops off the front toward the orbit"), and the only-if-enough test counts that
spare: short even with it, "cannot match ... N troops spare on the front". The ground's own draw
(`fabricateNeed`) still runs first each tick, so a front short on the line never lifts. Jar 21:29:36,
untested.

**The effect scales with what stands (2026-10-28 22:24, the user's decision: "it doesn't make sense for a
partially consumed building to give full effect but then when swarm are fought off it goes back to
building state and loses its effect"; asked what vanilla does on a shortage, chose "scales with what
stands", and "relabel to rebuilding also").** Vanilla scales a structure's bonus by the share of its input
demand met (`BaseIndustry.getDeficitMult`, linear, 0..1; Ground Defenses x(1 + 1.0 x met), Heavy
Batteries x(1 + 2.0 x met), the military bases and the station on supplies) and switches it off only for
disruption and construction; its partial logic is for SHORTAGES, there is no partial disruption in the
engine, which is what the custom (now removed) disruption logic was for. Now a military structure's
ground-defence multiplier is scaled by what stands of it, the same shape (`ThreatOccupation.standing`:
1 - the eaten share while consumed, the rebuild's progress while rebuilding; `scaleEffect` after vanilla's
apply in `OccupiedGroundDefenses` / `OccupiedMilitaryBase`, re-setting the mult to 1 + (bonus x
shortage factor) x standing, "(consumed by the swarm)" / "(rebuilding)" on the modifier line in vanilla's
Defenses tooltip). The rebuild `release` starts is marked on the market (`REBUILDING_KEY`,
`$threatinc_rebuilding`; `rebuilding`, the mark lapsing when vanilla's build is over): the plugins report it
as vanilla's UPGRADING state - functional (the old structure runs through an upgrade in vanilla), so the
scaled effect applies and the big Building label is not written - with the bar reading "Rebuilding: N
days left" (`rebuildText`) on all nine plugins, producers included. A producer's output stays off while
claimed and while rebuilding (vanilla's under-construction rule; it was the swarm's either way). Patrol
counts and the stability bonus are vanilla's whole, as vanilla leaves them on a shortage. Jar 22:24:30,
untested.

**No "Cancel upgrade" on a held card (2026-10-29, the user: "the upgrading bug is unfortunately a
dealbreaker, that button cannot be available").** Vanilla's industry popup (`marketinfo.b`, read from the
bytecode) builds its buttons from the plugin: "Stop construction..." when building and not upgrading,
"Cancel upgrade..." when upgrading AND `getSpec().getUpgrade()` is non-null, "Upgrade to X..." when not
building and the spec names an upgrade, "Downgrade to X..." when not upgrading and the spec names a
downgrade. Pressing Cancel upgrade adds the upgrade's cost x `industryRefundFraction` to the player's
credits and then calls `cancelUpgrade()`: rebuilding, that stood the structure up whole; consumed, the
plugin stayed "upgrading" so the button stayed and paid the refund again at every press. Now the nine
plugins' `getSpec()` returns `ThreatOccupation.HeldSpec` (vanilla's spec, every call passed through, a
transient field so XStream skips it) whose `getUpgrade()` is null while the structure is HELD
(`ThreatOccupation.held`: consumed or rebuilding), so the popup never builds the button, and
`cancelUpgrade()` is refused in those states. The Downgrade button was already hidden (both states read
as upgrading); a claimed industry not yet consumed still offers vanilla's upgrade and downgrade. Jar
09:01:02, untested.

## 8. THE LUMP (2026-10-28 12:50 - SUPERSEDED 2026-12-05 by the stream, section 10)

The user: "perhaps the threat only gets troops after it fully consumes the industry, so it's
kinda like a timer for the humans to fight back"; of the two shapes offered (a lump the day it is
eaten, or a digest stream after), **lump on completion** - this replaces section 7's "no lump,
paid out over time" (rule 3 of the 09:30 decision).

- **Nothing flows while the swarm chews:** `growthPerDay` is 0 under `occupationConsume` (the
  fronts table's "+N/d" reads 0). The front lives on what it landed with and what is absorbed over
  it. A district retaken mid-chew costs the swarm the whole industry, which rebuilds from the eaten
  share (section 7 fix 2).
- **The lump** (`ThreatOccupation.lump`, paid in `consumeIndustry`): what the stream would have paid
  over the chew - the hive rate (`ratePerDay`: `coreStrataPerSizeMonth` x size / 30 x
  `occupationRateMult`) x the industry's share of the industries the world had (claimable now +
  consumed, military included) x its consume days - into `budPool`, capped at the pool cap less what
  is held. Size 6, four producers, rate 40 a day: a Mining (60 d) pays 600, a Heavy Industry (90 d)
  900, the whole world 3,000-4,000 over 300-400 days. The notice "Industry Consumed" carries "+N
  troops to the swarm's pool"; the log line "Occupation: the swarm has consumed X on Y (... +N of M
  troops to the pool, pool P)" shows the cap's cut (N < M).
- Military structures pay a lump too (they fed nothing under the stream, which counted producers
  only) - the user's words cover every industry; consumed last, they are the end of the timer.

## 9. ONE CLAIM A DISTRICT (2026-10-30, the user: "why is orbital works perma green?")

Arkoman, Held 4/5 (one district the swarm's): Mining green and "Consumed: 40 days left", Orbital
Works green with no bar, Ground Defenses claimed too - "the district was taken back only mining
should be consuming". The 30-day claim clock (section 5) had claimed all three industries while the
swarm held ground, and a district retaken released one, so claims outlived districts: a one-district
front sat on three industries, two of them eaten x0 and never consumed. The log: "the swarm claims
Ground Defenses on Arkoman (3 claimed)".

Now **claims = districts held**, no more. The clock is retired: `catchUp` claims one industry per
district the moment it is held (as before), `ThreatOccupation.trim` releases the newest claim not
being consumed while claims exceed districts (from the tick and from `loseStratum`, which also
retired `releaseAll`), each rebuilt from its eaten share with "Industry Reclaimed". A front from an
older save with claims beyond its districts is trimmed on its first tick. Every claim is therefore
an active consumption slot. Knob `occupationClaimDays` removed (settings, Luna row, config);
`GroundFront.claimDays` kept so saves load; the "Next claim" tooltip line gone. Untested.

## 10. THE STREAM, THE PRORATED REFUND, THE VACANT SLOT (2026-12-05, the user, Hadria)

The user, on their own Hadria (Farming claimed, sold before it was eaten): "the threat should gain
troops iteratively while consuming, rather than lump sum. else player can cancel last second and
they get nothing" and "make shut down only refund proportional to amount consumed".

- **The stream** (replaces section 8's lump): `ThreatOccupation.consume` pays each active claim's
  `lump` x the tick's share of its consume time into `budPool` as it is eaten (`pay`, to the pool
  cap); `consumeIndustry` pays nothing more. A claim released by a retake, or an industry sold
  mid-chew, leaves the swarm what it has eaten so far; a resumed claim carries on from its clock and
  never pays twice. The Industry Consumed notice lost its troops bullet.
- **The prorated refund:** the shut-down dialog pays `industryRefundFraction` (0.75) x the build costs
  of the industry and every tier below it (`marketinfo.b.computeShutdownRefund`, decompiled from
  0.98.5a-RC9; it reads `getBuildCost` only, no building / upgrading special case). The nine
  Occupied plugins' `getBuildCost` returns `ThreatOccupation.refundCost`: inside a
  `computeShutdownRefund` frame, on the industry standing on the market with an eaten share, a cost
  that makes the dialog's sum the uneaten share - `(own + below) x (1 - eaten) - below` - and its own
  cost everywhere else. Misc's `computeShutdownRefund` (abandoning a colony) adds the upgrade's full
  cost and counts a building industry at full cost, so on that path the scaling is approximate.
- **The vacant slot:** the tick claims the next standing industry into every slot below the districts
  held (a claim whose industry was sold or shut down, a district taken with nothing to claim then).
  Before, only a consumption or a district taken refilled a slot, and something claimable kept the
  swarm from lifting off - it sat on Hadria neither eating nor leaving.

Built 2026-12-05 (javac clean), untested in game.

## 11. A RETAKE FREES AN INDUSTRY ONLY WHEN THE DISTRICTS LEFT CANNOT COVER THE CLAIMS (2026-12-05 evening, the user)

"If a district is retaken but the swarm still have capacity to hold the industry they keep it ... the
target for the humans would just be district, not the industry as they wont get back til they take
potentially the next district."

- `ThreatOccupation.release` (from `loseStratum`, before the count drops) returns while the claims are
  fewer than the districts held: the districts left still cover every claim, so nothing is released,
  nothing goes to rebuilding and no Industry Reclaimed notice is sent. With claims == districts held it
  releases the defenders pick as before (section 7, `nextRelease`). `trim` is unchanged.
- The board: the world Target cell and its tooltip read `ThreatOccupation.nextReclaim` - null while the
  swarm has room to spare, so the objective reads the district (`ThreatWarBoard.worldObjective`).
- The vacant-slot fill of section 10 is untouched: a swarm holding districts with a slot free still
  claims the next standing industry.
- THE STREAM ON THE BOARD: `growthPerDay` under consumption is `streamPerDay` (each industry being eaten
  pays one industry share of the hive rate, 0 at the cap); the tick does not pay it again.

Built 2026-12-05, jar 21:00:57, untested in game.

## 12. GROUND DEFENCE FIRST, AND A DOWNED STATION IS EATEN (2026-12-14, the user; jar 17:17:03, not run in game)

The user, after hw343a showed 13 yards eaten against 51 built and navies of 769k FP: "lets just change
consumption order by threat then. priority order now defence buildings that increase ground defence score in
order of how much they increase, and let them consume battlestations etc as well. in response allow humans to
build battlestations and upgrade them all the way through the star fortress".

- **The claim order** (`next`, knob `occupationDefenceFirst`): the unclaimed structure with the highest
  `defenceBonus`, then the rest by the fewest days left to eat (section 9's rule, 2026-10-31). `defenceBonus` is
  the bonus in the structure's vanilla multiplier on `GROUND_DEFENSES_MOD`, read from vanilla's constants so a
  disrupted or part-eaten structure still ranks:

  | Structure | Bonus |
  |---|---|
  | Heavy Batteries, Star Fortress, Planetary Shield | 2 |
  | Ground Defenses, Battlestation | 1 |
  | Orbital Station | 0.5 |
  | High Command | 0.3 |
  | Military Base | 0.2 |
  | Patrol HQ | 0.1 |

  Any other structure ranks by the multiplier it holds on the stat now ("ind_" + id).
- **Then the other military, then the yards** (`claimRank`, the user 17:40 after hw347a: "that's what I meant
  they should prioritise military structures", and yes to the yards next; knob `occupationYardsNext`, jar
  17:45:55, not run): a ground-defence structure ranks 10 + its bonus, any other military structure
  (`isMilitary` - the Lion's Guard HQ) 2, Heavy Industry and Orbital Works 1, everything else 0. hw347a, before
  this: 6 yards eaten in 620 days, the navies at 91k FP.
- **Eating order** (`active`): the claims in the order made, one a district held. The rule of 2026-10-28
  evening (producers take the slots, the military the ones left) holds only with the knob off.
- **STATIONS ARE OFF THE MENU since 2026-12-15** (the user, Agiel's card: "maybe just turn off battle station
  consuming"; knob `occupationConsumeStations` false, not run in game). `military` lists no station, so none is
  claimed or held down, and a world with only its station left is gutted: `liftOff`, not `worthEating`. A claim an
  older jar made is dropped at the next ground tick with what was eaten of it; the station repairs within
  `STATION_HELD_DAYS`. The shield is still eaten. The station rules below hold only with the knob on.
- **The station and the shield** (`military`, knob `occupationConsumeDefences`): claimable like any military
  structure. This undoes 2026-10-27 ("they are infesting the battle station next???"). `isMilitary` counts
  them, so the defenders' pick (`nextRelease`) takes them back first. Neither has an Occupied plugin: no
  consumption bar on the card, no scaled effect; eaten, `market.removeIndustry` takes its entity and fleet.
- **A station that can fight is not eaten** (the user, 17:12: "battlestation cannot be consumed unless it is
  disrupted/undergoing repairs. if it can fight no consumption"): `military` lists the station only while it is
  not functional (`stationFights` - disrupted, or still being built), so `next` never claims a fighting one,
  it keeps no swarm on the world (`anyToClaim`, `liftOff`) and a world is `worthEating` for it only while it is down.
- **A claimed station stays down** (`holdDown`, knob `occupationHoldsStationDown`, confirmed by the user 17:25; the user: "weird interactions
  where consumption starts while its disrupted and then it becomes undisrupted midway"): from the claim (`claim`)
  and at every tick while claimed its disruption is kept at 10 days at least, so its repairs never finish under
  the troops eating it. A district retaken releases the claim (`releaseClaim` rebuilds the eaten share) and the
  clock runs out. With the knob off, or should it fight again some other way, the tick drops the claim as no
  longer claimable and forgets what was eaten of it.
- **The humans' answer** (`ThreatCoreBuild.stationStep`, knob `coreStationLadder`): a core colony upgrades its
  station to a star fortress whatever its size - 5,000 then 10,000 supplies - after every other step of the
  pass, never in HOME FIRST (`coreComplete` reads `militaryNext`, unchanged). An eaten station is dropped from
  the restore list (`restoreStep`): `militaryNext` raises an orbital station and the ladder climbs again.
  Forward bases keep `ThreatFrontlines.tierForSize`.

Not checked in game: how long vanilla keeps a beaten station disrupted against how soon a district falls (whether
the swarm ever gets its claim in), a claimed station's card, a station claimed while upgrading, the release of a
part-eaten station (`releaseClaim` puts it under vanilla's build, which keeps it out of the fight until rebuilt).

## 13. A LANDING GONE TO GROUND EATS NOTHING (2026-12-16, the user; run in hw375b/c; going to ground is OFF since 2026-12-18, section 6 "Up under fire")

The user: "they should start rebuilding as the swarm are essentially dormant". While `GroundFront.grounded`
(`ground-war-orbit-control.md`, "Gone to ground") `ThreatOccupation.tick` releases every claim (`releaseAll`, as section 7
rebuilds a retaken one) and returns: no claim, no consumption, no budding, no lift-off; vanilla's deciv is still held off.
The districts stay the swarm's. Coming up, `wake` claims one industry a district held on the `onTake` order, so a
rebuilding one resumes from what is still eaten. What was consumed whole stays gone.
