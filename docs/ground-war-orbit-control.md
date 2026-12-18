# Ground war - fabrication, holding the orbit, relief, stations

Split out of `ground-war.md` on 2026-10-01. One-line answers: `facts.md`.

### Fabricating troops from the fleet (2026-09-08, built, untested)

**The swarm's alone (2026-09-28).** It had been built for every Defend fleet, player and NPC
navies included; the user never meant that - bioships go down as troops, a navy's hulls do
not. `defendFabricates` and `fabricateTroops` now refuse any faction but the Threat, and the
player's Defend tooltip no longer offers it. A navy's Defend fleet bombards while it pays and
otherwise holds the orbit; its troops come from the next expedition.

The user, after watching the Defend behaviour they liked run out of road: a covering
fleet bombards while its front cannot hold - but the bombardment stops mattering once the
defences are fully worn, and a losing front then just watches a full fleet sit in orbit doing
nothing. So **once there is nothing left to bombard, the fleet starts sending fragments of
itself down as ground troops instead.** Hulls broken up into soldiers.

The trigger is the exact complement of the one that was already there
(`ThreatGroundFronts.defendFabricates`):

| | `defendBombards` | `defendFabricates` |
| --- | --- | --- |
| Its own front on the ground | cannot hold | cannot hold |
| Orbit | still pays for this fleet | done for it (`orbitDoneFor`: spent, or no ordnance - 2026-09-28) |

Both are false while the front holds, so the two states tile the "front in trouble" case
between them and neither runs while the ground is safe. Four rules the user set, and where
each one lives:

1. **Only while the front cannot hold.** `defendFabricates` is re-evaluated every poll and
   `fabricateNeed` returns 0 the moment the front is over the line, so the fleet stops
   cutting itself up the same poll the ground is safe and goes back to ordinary Defend -
   which, with the defences fully worn, means holding the orbit and paying nothing.
   **To the counter-attack line, not the hold line (2026-10-09, hw93a).** The line is now the heavier of
   the hold line and what repels the world's counter-attack out of cover (`counterGap`: `counterAttackStrength`
   with the margin, at the front's entrenchment and experience), swarm fronts only. Fed to the hold line
   alone - 17% of the defender - a front on a world whose counter-attack outweighs it never pushes: it is
   battered every cadence (odds under 2, so never overrun), fed +240 troops back to the line, braced again.
   Eldfell's front stood 77 months at 473-737 against 759-957 with 82 First Strike fleets over it paying
   11k supplies a month; 45 counter-attacks, 21 feeds, strata 1-3 taken and lost four times. The bite is
   still what the front is short, measured against the blow that actually lands.
   The Defend fleet's guns go first (`defendBombards`): a front holding the hold line but short of the
   counter line is bombarded for while orbit still pays, and fed hulls once orbit is done - hw100b's
   Nortia (150 against 263, odds under 2) had sat under an idle fleet reading "the front holds".
2. **It never gives up.** A Defend order and a swarm station both stand down when the
   batteries grind them below `defendMinStrength` (0.33) of their arrival strength. A
   fabricating fleet is **exempt** (`defendCommitted`, checked in both
   `ThreatFleetOrders.poll` and `ThreatSwarmDefend.tick`): it can fabricate now, or it has
   fabricated before and the front it fed still stands. It leaves when the front does, won
   or lost - never because feeding the front cost it ships. `applyFleetLosses` still spares
   the flagship and the last hull, so the fleet thins toward a single ship rather than
   vanishing, and a fleet down to that keeps holding the orbit with nothing left to give.
3. **Proportional, not everything.** `fabricateNeed` is the gap to
   `holdRequirement x fabricateHoldMargin` (1.05 - a little daylight so the front does not
   sit on the boundary and oscillate), and that gap alone is what gets converted. A shallow
   deficit costs a shallow bite. The margin is measured against what the front will be
   worth *after* the drop, not before: the fragments land with their own armaments, so
   pricing in the dry penalty and then cancelling it by landing would over-feed the front by
   half its own weight.
4. **The price is the undisrupted batteries.** `fabricateCost` is the day's return fire
   (2026-09-28: `bombardReturnFirePerGunDefence x D x share`) read at **full**
   condition instead of the suppressed one, charged on top of the hulls that became troops
   and banked as ordinary battery damage. The fragments go down through defended air, so
   the guns get the shot they would have had on the first day of the siege even though they
   are ground down to nothing.

**Cost and commitment are deliberately two numbers, not one.** The obvious build - spend
the undisrupted-battery toll per day and land *that* as troops - is wrong in a way that only
shows up at the edges: a world with no batteries charges nothing, so the rate would be zero
and a front there would never be fed at all, which is the exact opposite of what a cheap
world should mean. The commitment is sized by the front's need; the price is sized by the
guns; a world with no guns is fed for free.

**The tail nobody hits until they do:** a front with plenty of soldiers that cannot hold
only because it ran dry computes no gap, yet is still losing. It is short of guns, not men.
`fabricateNeed` falls through to `frontMinMarines` for that case so a drop still happens and
its armaments arrive - without it, a dry front that was strong enough on paper would sit
there for ever while the fleet above it fabricated nothing. Drops carry
`fabricateArms`: enough to bring the *whole* front (the troops there plus the ones landing)
up to `fabricateSupplyDays` (30) of burn, topped up rather than issued flat, so a long siege
does not pile armaments up.

Hulls leave the fleet as whole ships, smallest first, the remainder banked in its own
account (`FABRICATE_BANK_KEY`, kept apart from `SIEGE_DAMAGE_KEY` so a hull the batteries had
all but paid for is never handed to the ground as troops). So fragments go down a ship at a
time, not as a daily trickle - which is what the animation keys off.

Both theatres, as everything in the duel is: `ThreatGroundFronts.tickSupport` for a faction's
or the player's Defend order, `ThreatSwarmDefend.tick` for the swarm's stations. Support does
**not** fabricate - it bombards whether or not the front could hold, and that stays its whole
difference from Defend.

**Seen from the map** (`ThreatFabricationVisual`, the bonus ask). The engine turns out to
have everything needed: `IncursionManager.advance` already runs every frame, and vanilla's
own bombardment burst is a public `EveryFrameScript` scattering `Misc.addHitGlow` particles.
The fabrication visual is the same particles driven the other way - trails starting at 2.4x
the planet's radius and falling **into** the surface over ~1.1s, one per fragment, with a
floating "Fleet fragments landing" label and a `Pings.DANGER` ping. Reusing the bombardment
burst would have been trivial and would have said the opposite of what is happening: this is
the state where the fleet has *stopped* bombarding. Drawn only for a player in the same
location, and every call guarded - a campaign visual is never worth an exception in the siege
tick. The board and the fleet's own assignment say it too: `Order.task` reads "breaking up
for the front on X".

Knobs: `fabricateEnabled` (true), `fabricateTroopsPerFP` (25), `fabricateHoldMargin` (1.05),
`fabricateSupplyDays` (30). Off, a Defend fleet with the defences fully worn simply holds the orbit as before.
`fabricateDefendEnabled` (true, 2026-10-03) turns off only the Defend fleet's break-up: a strike short of its beachhead
still breaks hulls (`ThreatStrikeFGI.beachheadLanding`), and the Defend fleet's stop reads the landing's worth
(`defendWorth` returns `swarmWorth`).

### The swarm does not fight on armaments (2026-09-08, built, untested)

The user, immediately after the fabrication build: *"given the Threat never resupply, can we
remove their need for armaments - and given they can make more soldiers, can we increase
their losses when pushing to compensate."* Both halves are one call, and the second is the
price of the first.

**Why the rule was wrong.** For a faction, armaments are the far end of a logistics chain -
convoys, front runs, a base with a stockpile - and running dry is that chain failing. That
is a real decision with a real counterplay. The swarm has no chain: `ThreatConvoys.planFrontRuns`
and `supplyFront` both resolve their target through `ThreatIncData.resolveColonyMarket`,
which only answers for **hive** markets, and a Threat front stands on a **human colony** - so
the lookup returns null and the front is skipped. Nothing in the game can resupply a Threat
front except another landing. Its armaments were therefore not a supply line at all; they
were a countdown wearing the costume of one, and every penalty hung off them was a timer the
player could not influence except by killing the relieving expedition.

**What changed.** `ThreatGroundFronts.needsArms(front)` is false for a Threat-owned front,
and `isDry(front)` - the single test every dry rule now goes through - is false with it. So a
swarm front burns nothing, never announces dry, and takes none of:

| Dry penalty | Knob | Now |
| --- | --- | --- |
| Half effectiveness | `frontDryEffectivenessMult` (0.5) | never applies |
| Tripled attrition | `frontUnsuppliedLossMult` (3.0, retired 2026-10-24 with THE ATTRITION RULE) | never applied |
| Dig in and wait for the next expedition | - | never fires |
| The final push after 120 dry days | `frontDryFinalPushDays` | never fires |
| Collapse when dry and below grind strength | `frontGrindFraction` | never fires |

`threatFrontNeedsArms` true restores every row of that table unchanged.

**What replaced the pressure, until 2026-10-24.** `pushLossMult` - a Threat front took
`threatPushLossMult` (2.0) times the casualties **while it was pushing** (retired with THE ATTRITION
RULE, `attritionPerDay`: attacking costs the cover, and a weaker force bleeds more by the odds). That is the whole
compensation, and it is deliberately on the assault and not on holding: the swarm can now
break up its own hulls for replacements (`fabricateEnabled`) and can no longer be starved, so
what it should pay for is *ground*, in bodies. A dug-in Threat front bleeds at the ordinary
rate. The counterplay moves from "outlast them" to "make them come to you" - hold the
districts, let them assault, and every push costs them double.

The multiplier is applied in three places that must agree or the board lies: the tick that
actually kills marines (`tickFront`), the per-30-day readout (`attritionPer30Days`), and the
forward-looking tooltip estimate (`pushCasualtyEstimate` - which already omitted
`frontUnsuppliedLossMult` and would have under-quoted every swarm row).

**The signal that had to be re-keyed.** `wantsExpedition` - how a landed front tells
`IncursionManager.pickStrikeTarget` to weight this world up by `strikeReinforceWeight` (4x)
for the next wave - used to mean "dry". With dryness gone it would have returned false for
ever, and a stalled swarm landing would have quietly lost its reinforcement priority: a
behaviour change nobody asked for, hidden inside one that was. It is re-keyed to the thing
dryness stood for - **a front that cannot hold is the one that needs the next wave**
(`!frontCanHold`). Under `threatFrontNeedsArms` the old test is used unchanged.

**What the player sees.** A swarm row's Arms cell reads a grey `-` rather than a day count or
`dry`, its row tooltip says "Heavy armaments: not used - it carries no supply line and needs
none", and its Losses line names the `x2.0 swarm assault` factor while it is pushing. The
colony-screen tooltip (`ThreatGroundWarCondition`, which exists only for a Threat front)
loses its armaments line - that line was carrying the player's read on how the siege ends -
and carries their casualty rate instead, which is the new answer to the same question.

Knobs: `threatFrontNeedsArms` (false), `threatPushLossMult` (2.0).

### The swarm holds the orbit

A swarm that has taken the space over its own besieged hive **bombards the enemy front**:
`tickSwarmBombard` kills `swarmBombardMarinesPerFPDay` (0.05) marines a day per fleet point the
swarm holds the orbit with, divided by the front's cover (`coverMult`: dug in up to 1.5x, a pushing
front exposed) and scaled by the front's own veterancy - 1,015 FP overhead is 51 marines a day on
a pushing front - and pays `swarmBombardFuelPerFPDay` (2.86, the human saturation rate) fuel per
fleet point a day from the swarm's stock (`ThreatFuel`, census purpose "bombard"); a day the stock
cannot pay is skipped and logged once ("Swarm bombardment over X held: no fuel"). Seen: vanilla's
bombard burst on the planet and a log line once per whole day ("Swarm bombards the <owner> front
at X: N FP over the orbit, M marines a day, front K marines, held D d, fuel F a day"); the board's
row tooltip quotes the marines a day. Why (the user, 2026-10-12, "1% for how much fuel? ...
Shouldnt be proportional to the FP overhead?"): until then the grind was
`swarmFrontBombardPer30Days` (0.60) of the front per 30 days x `fp / (fp + defenseStrength)` - capped
at 2% a day however many swarms stood overhead, free, invisible and unlogged - and 1,015 FP over
Delta Mengryla I read about 1% a day against a 1,378-marine push on a starved size-3 hive, which
fell. `swarmBombardMarinesPerFPDay` 0 falls back to that fraction rule.

**The ordnance is carried, not piped** (user, 2026-10-12 evening, after that rule paid 61k fuel over 18
days for a hive whose port was offline and imports cut: "the swarm pays nothing for fuel and they
could keep bombarding"). A swarm fleet's hold is `swarmBombardHoldDays` (10) x `swarmBombardFuelPerFPDay`
x its FP (`bombardHoldFull`, fleet memory `MEM_BOMBARD_HOLD`), drawn from the stock at first use
wherever it stands - the load it would have sailed with - and from then on refilled only within hold
range of a hive whose port can hand it over: standing, not disrupted, imports not fully cut
(`portArms`, `reloadBombardHold`; "Swarm sails armed" / "Swarm rearms at X" in the log). **The ordnance
has a founding budget** (hw161, 2026-10-12: on ZhiFarah the bombardment drew 1.12M fuel, the stock sat
under 1k from war day 3,300 and 70 hives were founded against 135 without it): while a seeding is held
on fuel this month (`ThreatFuel.heldOnFuelThisMonth`) a load, and a stock-paid day with the holds off,
leaves one founding's fuel in the stock (`bombardReserve`, the S6 rule growth keeps for the kit's
supplies; off with `threatinc_foundingBudget`); a load cut short says "(founding reserve N)". **The hold comes home** (hw162: 35 strike flotillas on Aphelion loaded 517k fuel for human-world sieges and fired none of it): a fleet despawned any way but destroyed in battle puts its hold back in the stock (`HoldRefund`, armed at the first load; `ThreatFuel.deposit`, the withdrawing wave's rule; "Swarm home with its ordnance" / "Swarm lost with its ordnance" in the log). The tick
bombards with the armed fleets only and each pays from its own hold; the daily line reads "N FP armed
of M over the orbit ... F aboard", and a day with nothing aboard is "held: no ordnance aboard". A dry
garrison or reinforcement over a hive whose port cannot arm it leaves for the nearest hive that can
(`ThreatColonyManager.sendToRearm`: off the garrison list, passage both ways paid from the stock,
`REARM_RETURN_KEY`), reloads on arrival and flies back (`rearmAndReturn`, from the reinforcement
arrivals poll); nowhere to go or no fuel for the trip, it stays dry and is judged again a day later.
A raider (`ThreatRaiders.isRaider`) is never sent: it keeps its garrison flag while out and its poll seats
it home - hw217c (2026-10-19) sent one to rearm, the poll seated it too, and the two leashes fought over it
7,800 times (`sendToGarrison` now strips the fleet from every garrison list, and the raider poll seats no
fleet the reinforcement book holds).
A dry strike or Defend over a human world stands down home as before (`ordnanceAvailable`,
`orbitDoneFor`).

**Guns while the fuel is good, soldiers while it is not** (the user, 2026-10-13, after hw165-hw171: in
five of 21 random games the holds drained the stock to 0 at +120k a month, founding stopped and the
humans' landings eradicated the hives - "only take fuel for bombard in the first place if reserves are
good. Otherwise they can go with no fuel and just reinforce the front right by breaking up ships.
Conversely a navy that is small but with lots of fuel doesn't break up ships but bombards a lot
instead"). The stock arms a hold only from what lies above its reserve: `swarmBombardReserveMonths` (1)
of the hive's monthly fuel income (`ThreatFuel.perMonth`, summed once a day) on top of the founding
kit (`bombardReserve`; a load cut short says "(reserve N)"). A swarm fleet over its own besieged hive
that the stock would not arm **breaks up its ships for the ground** instead (`breakUpForHive`, knob
`threatinc_hiveBreakUpEnabled`, under the fabricate master): what the hive is short to beat the front -
the front's defence x (1 + `fabricateHoldMargin`) less the hive's counter-attack strength
(`hiveTroopNeed`) - at `fabricateTroopsPerFP` troops a point, smallest hulls first, the flagship and the
last hull spared, no battery toll (the ground is its own), into the hive's STRATA (`ThreatStrata.add`;
until 2026-10-24 a troop count of its own, market memory `$threatinc_hiveTroops`, which `ThreatStrata.of`
folds in). The strata are the troops (the user, 2026-10-24): they are the hive's defender and
counter-attack strength (`Theatre.HIVE`, through the Nexus top-up), and the strata standing bleed as a
colony's marines do (THE ATTRITION RULE, `worldLossPerDay` in `bleedHiveStrata`) - for good, whatever
becomes of the landing, the size stepping down with them. Only a fleet the stock WOULD
arm flies to a port that can hand the ordnance over (`sendToRearm`); a fleet the stock arms bombards and
keeps its hulls, so a fuel-rich navy never breaks up and a fuel-poor one does. Log: "Swarm breaks up
over X: <fleet> (N FP) lands T troops against the <owner> front (...); hive troops H, counter-attack C;
fuel stock S under the reserve R", and the daily held line carries "stock S / reserve R; N FP broke up
for the ground (T troops)". Told as a notice under the Threat's crest (the user, 2026-10-13: "should say
how much fp converted into x troops"): "Swarm Breaks Up" - the fleet, FP and troops on the hive; the
front it faces and its marines; the hive's troops and counter-attack strength; the stock and reserve. Built 2026-10-13 07:35, first trial hw172 from hw171a / hw171b / hw167b's
w2,850 snapshots. So a blockade that shuts a hive's port starves the swarm's guns over it, as it
starves the hive's. The board's rate (`swarmBombardPer30Days`, `swarmArmedFP`) counts fleets with
ordnance or a way to get it. `swarmBombardHoldDays` 0 restores the stock paying every day. It needs
`swarmOrbitMinFleetFP` (50) at the planet to count as holding the orbit at all - a bombardment
is a fleet operation, not a lone frigate - and hostile fleets on station weighing `orbitContestFraction`
(0.5) of the swarm's there stop it
(`swarmOrbitContested`; until 2026-10-12 any armed hostile fleet did, so one fleet dancing inside the
radius stopped a swarm that held the system - the user: "my presence shouldn't necessarily stop them").

**Orbit cover for autoresolved landings (2026-09-26, overnight after run 7).** Far from the
player, vanilla resolves an NPC siege without spawning any fleet, so after an abstract
landing no flotilla existed to put on DEFEND. The swarm then held the orbit unopposed and
bombarded the front until it ran dry and was overrun: runs 6 and 7 lost both Gamma
Golgotha II landings this way (2,917 and 3,333 marines). Now `ThreatPurgeFGI.stayOnDefend`,
with no live fleet, leaves what the world's abstract siege left (its allotment less route
damage and that world's batteries, in abstract FP) on the front as `GroundFront.coverFP` -
out of one flotilla (`abstractFP`), as the live fleets stay where they landed: the next
world the sweep lands on or reinforces gets only what earlier landings did not keep
(2026-09-27: each world's pass read the whole flotilla afresh, and one expedition
reinforcing two fronts covered both with all of it). Each world's siege itself still
starts from the whole allotment.
The cover contests the orbit while it is at least the
swarm's FP there. Once the swarm outweighs it, the cover is lost for good and logged
("Orbit cover over ... lost").

**The swarm guards its unspawned landings too (2026-10-02, the user: "every faction should guard
their siege on screen or off").** Before, only a spawned strike - one near the player - left its landing
fleet on `ThreatSwarmDefend`; an unspawned one went home after the pass (`Strike ledger: ended unspawned`,
117-174 a run in hw4). Now `ThreatStrikeFGI.stayOnDefend` with no fleet calls `guardUnspawned`: the strike's
first `params.fleetSizes` entry - the pack `spawnFleets` would build - is built over the world and put on
Defend, one guard a world a strike. Since 2026-10-04 (`strikeGuardWhole`, built 68d019a; hw7: 2-7 fleets a landing, relief sized to them) it
leaves its share of the fleets, not one: `guardShare` = what it has left over the worlds it may still land on,
rounded up, and all of them once fewer than `frontMinMarines` troops are aboard; `guardOne` builds each. In
hw6b a strike of 4,219 FP left 291 FP over Chicomoztoc and took the rest home (`game-runs.md` 4). The entry leaves the strike (`fabricatedFP` scaled so `ledgerShare` holds);
its share of what the strike held is weighted by `estimateFP` of its pack against all packs (by size points
until 2026-10-03, which built guards at 1.35x their share in hw4d against 0.96x for a spawn); the bank pays the
guard beyond that share or takes back what it fell short, as at a
spawn, and the guard re-banks on despawn (ledger-bound). A strike whose every entry stayed passes no more
(`abstractSpent`, checked in `AnnihilationAction.performRaid`). Unlike the humans' `coverFP`, the swarm's
guard is a real fleet, so every reader of a live Defend station applies. Log: `Strike guard over X`.

**This replaced the scour** (removed 2026-09-08, user). The hive used to saturation-bomb its
OWN surface once the swarm had held the orbit unopposed for `threatScourDays`, annihilating
the front to the last marine and closing the ground with fallout for `falloutDays`. That rule
predated the siege system and cut across all of it: orbital superiority skipped the ground war
rather than feeding it, and no amount of entrenchment, veterancy, reinforcement or bracing
mattered against a guillotine on a timer. A swarm that owns the orbit now does what every
other besieger does - it grinds - and its counter-attacks (paced by `counterAttackTempo`,
which since the same day answers being outnumbered on a hive as well as a colony) do the rest.

The counterplay keeps its shape - get a fleet over the planet - but becomes a question of
degree rather than a deadline: contesting the orbit stops the bleeding, and arriving late now
costs troops instead of everything.

The player's saturation bombardment became a campaign to destruction on 2026-09-28
("Bombardment v2"); fallout went with it.
### Relief (2026-09-27, built, untested)

**The relief fights as one (2026-12-15, built, not run).** A relief fleet over a world no longer decides to fight or run on its own: vanilla's fleet AI counts only fleets of factions at Friendly or better as its side (`TacticalModule.hasEnoughStuffAround`, `CampaignFleet.isFriendlyTo`), and a coalition (`ThreatCoalition.coalition`) is every war faction that is merely not hostile, so the Church's 1,430 FP and the Diktat's 713 over Persean Athulf each weighed 2,084 FP of swarm alone and ran (the user's save, war day 2,622). Call chain: `IncursionManager.advance` -> `ThreatReliefMuster.advance` (every 0.1 d) -> `muster(market, reliefs)`: fleets on station by `ThreatGroundFronts.nearWorld`; an existing battle of a Threat fleet there is joined by every fleet of ours (`BattleAPI.join(fleet, side)`), otherwise ours are summed against theirs and at `reliefOrbitMargin` one battle is created (`FactoryAPI.createBattle`) and both sides join. `ThreatGroundFronts.tickRelief` keeps the relief's hold-station blinders on (`ThreatFleetOrders.fightOrbit` false) while the knob `reliefFightsTogether` is on. Fleets of different factions are never folded into one fleet (the user's decision). Engine notes and what is unverified: `facts.md`, Decisions, 2026-12-15 19:55.

A Threat army on an NPC faction's own world is answered by `ThreatFleetOrders.planRelief`,
on the ground-front poll (it was monthly):

- **Sized to break the hold.** The relief is the Threat's points over the world
  (`pointsNear`, `ORBIT_HOLD_RANGE`) times `reliefOrbitMargin` (1.0 since 2026-10-22; the siege's
  `npcSiegeOrbitMargin` 1.5 until then - the enough gate, the one-body build and `guardNeed` over
  a swarm-held orbit read the same margin), less the guards
  already bound there, built at the nearest base whose depot can provision one
  (`pickReliefBase`) from fleets of `reliefFleetFP` (300
  combat points) and merged into one "Relief Force" up to `softenMergeMaxShips`. There is no
  fleet cap (`sendRelief`, 2026-09-29: 50 fleets of `reliefFleetFP` held a relief to ~15,000 FP):
  it builds until it reaches what is owed or the depot cannot provision another. Each fleet
  is what the depot pays for in full (2026-09-29: a depot at `expeditionMinProvisionsFraction`
  of one fleet's provisions used to send the whole fleet half paid), from the stock above
  its floor, so a depot runs out rather than conjuring fleets. The nearest base alone was
  often the invaded world itself, drained dry, and relief never sailed while Chicomoztoc
  sat 3 ly away stocked (Nachiketa, 2026-09-29, verified on a clone of the user's save:
  3,245 FP sailed on load, took the orbit, the garrison overran the beachhead). A colony
  under a ground front donates nothing to logistics convoys (`ThreatConvoys.spare`), as it
  already gave no siege. With no swarm overhead nothing sails (`reliefGoal` 0, the user
  2026-10-24: "it only needs to send them when the threat are occupying space"); until then
  one guard of `guardFleetFP` went anyway, and the old flat 100-point guard
  (258 FP built) sat 2,600 units off Coatl against 2,812 FP for 76 days.
- **Only if enough (2026-10-08, hw65 - the humans' mirror of the swarm's rally rule, under the same
  `systemDefenceOnlyIfEnough` switch).** `sendRelief` sails nothing unless what the base can field
  (`sortieFirstPayableFP`: its stock above the floor, capped at the faction's free hulls) plus the
  guards already bound there outweighs the army over the world (`reliefNeed`: the swarm's points, or
  one `guardFleetFP` guard with none) - `reliefEnough`. Held, it logs once per faction and world
  (`Relief held: F can field N FP from B against M over W (G bound) - not enough, holds`) and keeps its
  hulls and provisions; `reliefOwed` counts only a relief that would sail, so a siege does not wait on
  hulls the faction will not send. hw65: once the yards were gone, each ground-front poll built
  whatever the base could pay - 4-10 FP - and sailed it at armies of 1-6k FP: 1,800-3,400 sends a
  game (698 from Ailmar to Eldfell alone, 345 destroyed there), 34-61k FP a game fed in and lost,
  every hull the yards made. The `reliefStays` orbit rule is unchanged: what sails still holds the
  orbit until the invaders are gone.
- **Any distance (2026-10-03, the user: "Why wouldn't a far away base be allowed to send relief?").** `pickReliefBase`
  takes the nearest base whose depot can provision one relief fleet at its distance; `canProvisionRelief` prices the
  voyage by the light-year, and the time is the voyage's. It used to skip any base beyond its expedition range
  (`expeditionRangeLY`, `ThreatReach.baseRangeLY`), which is how far a whole siege could sail on the depot, so a base
  that could pay for relief but not a siege counted as out of reach: 11 of the 30 worlds taken in hw4q (14 of 32 in
  hw4p) got none. An ally's relief (`ThreatCoalition.allyAid`) picks its base the same way; an ally's guard against
  a strike still uses `pickBase`. Marine convoys already had no radius (`ThreatConvoys.stockReachLY`, 2026-10-01).
- **The siege hull ledger (2026-09-29, closed economy).** The purge's counterpart to the
  strike's bank ledger: `ThreatPurgeFGI.setLedger` books an NPC siege's fleet points at launch and
  `settleLedger` settles them against the fleets that really spawn (shortfall from the base then
  the donors, excess refunded, unpaid warships pruned, supplies stamped on each fleet and
  refunded per fleet on arrival home). Details: docs/strategy-board-returns.md "Returns".
- **Marines by convoy: sized to the need (2026-09-29).** `ThreatConvoys.planRelief` sends
  what the counter-attack needs to beat the army by `siegeBeachheadMargin`
  (`ThreatGroundFronts.reliefNeed`: 0 with no Threat front on the world or once the garrison
  is enough; banked marines not yet armed count), less what is already at sea to the world
  (`inbound`). Every colony in reach that can spare marines sends what it can of that, the
  richest first, in parallel - it was one hull load (`convoyMarineCapacity`) from one donor
  at a time per invaded world. An NPC donor reaches as far as its fuel pays a convoy's base
  escort (`ThreatConvoys.stockReachLY`, 2026-10-01; it was the larger of the flat `convoyRangeLY`
  and its fuel radius), and the convoy sails only if that escort is paid - docs/strategy-convoys.md
  "Logistics reach".
- **Relief before offensives.** While a faction owes relief it could send
  (`reliefOwed`), no base of it starts a new siege. Running sieges keep their fleets.
- **Help after the landing.** While the swarm holds the orbit over the army, the owner
  posts a swarm bounty on the system (`ThreatSwarmBountyIntel.postRelief`, ends when the
  army is gone), and allies send relief for what the owner could not
  (`ThreatCoalition.allyAid`, by standing and `allyAidChance`; 2026-09-29: every willing helper
  ships what it can spare until the shortage is covered, net of what is at sea - it was one
  convoy per helped colony, one helper per need, clipped to a hull load). Before this, allied
  guards and Defend contracts stopped once the strike landed. The Defend contract itself
  still covers strikes in flight only.
- **Coalition relief (the user, 2026-10-08, trialled from hw75).** A Threat army the owner's best base cannot outweigh alone (`reliefEnough`) is answered by the owner and its coalition partners together (`ThreatCoalition.jointRelief`, from `planRelief`) when what they can field between them, with the guards already bound there, outweighs the army: each sends what its nearest provisioning base can pay, the owner first then the partners nearest first, until the owed points are covered, and every fleet holds the orbit as any relief. Partners are the coalition - every war faction not hostile to the owner, whatever the standing (`ThreatCoalition.coalition`, the trade rule of 2026-10-06; the first hw75/hw76 run gated partners on Favourable standing and found none in 154 held joint reliefs) - with no chance roll - a joint answer is a decision, not `allyAid`'s monthly lottery; `reliefOwed` counts a joint relief that would sail (`jointEnough`), so a siege waits for it. Why: hw65-hw74 no ally relieved a besieged capital (Chicomoztoc 220 days under a 5,800 FP front in hw65a) because an ally's relief, like the owner's, had to be enough from one base alone, and relief was held two to three times per send. Knob `coalitionRelief`.
- **Relief goes where the swarm is (the user, 2026-10-23: "theres a hegemony relief force sitting right over
  volturn where there are no threat fleets, while sindria is being burned to the ground").** The Hegemony's 1,070 FP
  relief over Volturn was bombarding the army there at 7 troops a day on two weeks of fuel, bound to Volturn until
  its army was gone, while Sindria's 1,651 FP of swarm went unanswered. `ThreatFleetOrders.retaskReliefs` (first
  thing in `planRelief`): a relief with no term on station over a world with no Threat fleet over it moves to the
  owner's nearest other invaded world where the swarm holds the orbit and its points with the guards already bound
  there outweigh the swarm (`reliefNeed`), or the player is at the wall; in-system free, across systems only with
  the voyage's fuel above its passage home from there (`reliefCanReach`). The order is re-targeted (the guards
  bound to the new world count it at once, so a coalition send there needs less), the log says "Relief moves", the
  notice "Relief Moves". The quiet world is owed its `guardFleetFP` guard again on the same poll. Knob
  `threatinc_reliefRetask` (true). Sindria: 1,070 + 549 of the player's = 1,619 against 1,651, so the League's
  412 then closes the gap.
- **Home when the system is quiet (the user, 2026-10-24: relief that had cleared a system of Threat fleets "seem to
  stay there indefinitely").** `ThreatFleetOrders.reliefQuiet` (in `poll`, beside `reliefDone`): a relief with no term
  on station whose world's system holds no live Threat fleet anywhere (`ThreatGroundFronts.threatInSystem`) starts a
  count (`Order.quietSince`); after `threatinc_reliefQuietDays` (1 since 2026-12-08; 7 before - Mazalot, three
  reliefs of 3,452 FP still on station a week after the swarm's guard stood down, the user: "all their FP sits
  idle") of it running the relief goes home on the tracked
  leg, log "Relief home", notice "Relief Returns". A Threat fleet entering the system resets the count to 0, as does a
  `retaskReliefs` move - the move runs first on every `planRelief`, so a relief that can help a neighbour in the system
  moves rather than leaving. Knob 0 keeps the old hold until the army on the ground is gone. Trade-off accepted: the
  relief no longer stays to bombard a dug-in army once the swarm's fleets are gone (`tickReliefBombard` needs the relief
  on station); the ground war there is the defenders' and the convoys'.
- **The player bombards a landing (the user, 2026-12-08: "Can the player tac bomb threat troops on a human world/their own?" - only NPC relief could).** Any human world a Threat army stands on, the player's own included, offers "Bombard the Threat landing" under its military options (the user, 2026-12-09; the dock's main menu before). Another faction's world: vanilla's military options, the option slotted in above Go back as vanilla builds them (`ThreatincMarketCMD.showDefensesWithLanding` wraps the option panel for the call, since a rebuild after the build drops vanilla's enabled state on Engage, raid and bombardment); under Nexerelin, which owns those menus, `NexPostShowDefenses` adds it last (`rules.csv` `threatincNexBombardLanding`). The player's own colony, which vanilla gives no military options: "Consider your military options" while the landing stands (`threatincMilitaryOwnOption`, flag `$threatinc_bombardLanding` set by `ThreatincAidCMD.option`, own colony only), opening `ThreatincAidCMD.military` - the troops, Bombard, Go back. The prompt's Back and the confirm return to the military options it came from (`ThreatincAidCMD.toMilitary`: re-selects `marketConsiderHostile` the dialog's way on another's world). A day by the player's fleet takes the hive's rate off the army, a troop a stratum (`landingBombardTroops` = `landingRazePerDay`: `bombardStrataPerFPDay` x FP, never more than stand) for `fuelPerStratum` a troop, as far as the tanks pay (`ThreatincAidCMD.bombardTroops`; 2026-12-09, the user: "shouldnt strata = troops? is it not 1:1?"); `bombardLanding` applies it and destroys an army ground below `frontMinMarines`; the confirm plays vanilla's tac-bomb explosions over the world (`MarketCMD.addBombardVisual`, 2026-12-09). Gates (`ThreatincAidCMD.bombardBlocked`): no Threat fleet over the world, the shared once-a-day lock (`bombardLocked`), the fuel. Not gated on the defenders losing, as the relief's is. Nothing of the world is touched: no unrest, no disruption, no standing lost. On another faction's world each day earns standing with it (the user, 2026-12-09), sized by the bombardment: its fuel priced as aid at that market (`ThreatAid.standingFor`, the aid rate and square-root curve) x `threatinc_landingBombardRepMult` (1, 0 off) - about +2 for a 280 FP day, +3 for 1,000 FP; the prompt shows it, vanilla's relationship line reports it (`ThreatincAidCMD.bombardStanding`). While the swarm holds the orbit the dock lock greys the military options, own colony's included; the confirm says why it is greyed otherwise.
- **The player at the wall (the user, 2026-10-23, Sindria: "i clicked the defend button and sent loads of my own
  fleets to help them ... if they send fleets with my fleets we can win").** While the player's own guard or Defend
  fleets, or the player's fleet, stand over an invaded world (`ThreatFleetOrders.playerAtTheWall`,
  `playerPointsFor`), the enough gates are off for that world: `reliefEnough` passes, `ThreatCoalition.jointEnough`
  passes, `jointRelief` sends what the owner and its partners can build ("Relief follows the player" in the log) and
  the one-body stand-down does not fire. The player's presence is the commitment; the player judges the odds and
  withdraws to stop the sends. Knob `threatinc_reliefFollowsPlayer` (true). WITH REAL WEIGHT (2026-12-14, hw350b:
  the harness's parked 35 FP fleet set off 754 reliefs of 14-23 FP): the player's points over the world must reach
  `reliefPlayerMinFP` (100), and no relief under `reliefMinFP` (100) is sent unless it covers what is owed
  (`reliefTooSmall`; run in hw351-353, no trickle - the 100 FP player path itself is not exercised by the harness). Sindria in the user's save: the
  coalition could field 1,321 FP (League 412 + a partner, with the player's 549 of guards) against 1,651 and held;
  it now sails to join the player's fleets.
- **Holds until the army is gone (2026-10-03, the user: "relief should stay until invaders defeated").** With
  `threatinc_reliefStays` on, relief has no term: `sendRelief` queues the voyage and an orbit with no end, the
  order is leashed like a Defend (`enforceLeash`, "Relief"), and `ThreatGroundFronts.tickRelief` keeps it on its
  orbit and fighting while any Threat fleet is over the world. It goes home (`ThreatFleetOrders.poll`,
  `ThreatGroundFronts.reliefDone`) when the Threat army is gone, beaten or the world fallen, or when it is worn
  below `defendMinStrength` AND the swarm there outweighs it by `siegeBreakOffRatio`, a navy's Defend's rule;
  `planRelief` then sends what the swarm there asks. While it holds the orbit nothing comes down: the swarm's
  landings, its guard's bombardment (`supportSlice`) and its break-up (`fabricateTroops`) all refuse a contested
  orbit, as they always did, and the marine convoys get through. Before, relief left after `guardDays` (90).
- **Under bombardment a landing rises (the user, 2026-12-18; compiled, not run).** It raises a swarm against the ships
  over it within `occupationFireRiseDays` (1), twice their points, or every troop it has when the rest could not hold the ground
  (`ThreatGroundFronts.underFire`, `ThreatOccupation.shift`; `occupation.md` 6). Replaces going to ground, below, now off.
- **Gone to ground (the user, 2026-12-16; OFF since 2026-12-18).** A Threat landing on a human world hides from losses it cannot take, from
  orbit or the ground alike; no other side can. `tickGround` runs first in `tickFront`. Down it goes when standing it
  loses `groundLossShare` (0.05) of its troops a day or more, it would not take the last district before dying, and it
  outlasts itself standing: the sooner of its last troop and being thrown off, the world taken to push either way.
  While `grounded` its force is 0 in the line and the marines' losses (`forceOf`), it holds and cannot push, and it
  takes `groundLossMult` (0.1) of ground attrition and bombardment (`lossMultOf`). It comes up after `groundDwellDays` (3)
  on end in which standing would cost under half the share: every poll with something to hide from starts them again, and a
  fleet sent there counts within its leash, in battle or off station alike (`fireOverFP`); once down, a push closing in does not bring it up. The defenders'
  doctrine looks again the moment it goes down. `effectiveStrength` / `defenseStrength` still read the real army, so
  marine asks do not shrink while it hides. It is dormant: every industry it was eating is released and rebuilds from its
  eaten share, and it claims, eats and buds nothing until it comes up (`ThreatOccupation.tick`, `wake`). Board: Force 0, State "to ground" on the Threat tab, the row tooltip gives
  the troops and the multiplier. Off: `threatinc_groundEnabled` false.
  | Sample (arithmetic, not a run) | Before | Marines hold | Marines push |
  | --- | --- | --- | --- |
  | 4,200 troops v 1,152, 1,984 FP over, no district held | dead 2.5 d | dead 21 d | thrown off 6 d |
  | 5,000 v 1,500, 1,000 FP, 2 districts | dead 5 d | - | thrown off 18 d |
  | 500 v 2,500, no fleet, 2 districts | dead 11.5 d | - | thrown off 18 d |

- **Every fleet bombards, not relief alone (the user, 2026-12-16: "all fleets should be able to bomb threat if they control space").** `reliefBombarding` takes every order over its own world - the player's Deploy, guards, Defends - on station, out of battle, while the Threat does not hold the space (`threatHoldsSpace`, the board's Space column); it no longer needs the orbit clear of every Threat fleet, nor the defenders losing. Past what it carries and its supply line, a fleet over its own faction's world burns that world's spendable fuel (`hostPaysFire`). The entry below describes the rule as first built.
- **Bombards the army while the defenders are losing (2026-10-03, the user).** Breaking hulls up for troops gives
  up the orbit, and the side that takes it now uses it. `tickReliefBombard`, on the front's tick beside
  `tickSwarmBombard`, uses the hive's rate since 2026-12-09 (`landingRazePerDay`: `bombardStrataPerFPDay` x its FP troops a day, `fuelPerStratum` each, split by fleet points; on/off `reliefBombardEnabled`). Before, the swarm's formula: 0.60 of the army per 30 days, times the
  relief's points over the army's defence strength, times its veterancy loss multiplier. It fires only with no Threat
  fleet over the world and while `defendersLosing`: the army is pushing, or it holds and the next counter-attack
  would not overrun it, which is what keeps a Defend fleet's guns cold, seen from the other side. Each fleet pays
  its share of the fuel from what it carries above its passage home (`reliefFuelHome`) and then its supply line
  (`payOrdnance` with `keep`). A fleet that cannot pay a day does not fire, so it never burns the fuel it needs to
  stay or go home. An army bombarded to nothing (`groundDown`: 0 troops, or under `frontCollapseTroops`, default 0) is destroyed ("Threat Landing Destroyed"). The board's
  Losses figure includes it (`attritionPer30Days`). The simulator has no relief bombardment; its relief rules are off.

To verify: Coatl-like siege gets a Relief Force at about 1.5x the Threat FP within a
day of loading; it engages rather than keeping its distance; a depot too dry to
provision one leaves the owner short, and the bounty and allied relief follow; no new
siege launches from that faction meanwhile.

### A station that comes back (2026-09-08, built, untested)

*The user: the Threat held the space over a core world it was sieging, "the siege went so long
my destroyed/disrupted star fortress came back online and multiplied my ground defence - the
threat ignored it".*

Everything that **reads** the orbit was already live and already right. `supportSlice` fires
nothing and `fabricateTroops` sends nothing down while `orbitContestedFor` is true, and both
log "fights for the orbit": orbit before ground, the same order `siegePass` keeps before a
landing. Nothing was latched and nothing was cached.

What was missing was the other half - something that turns that refusal into an **attack**.
Hold station (`ThreatFleetOrders.leash`, `orbitFleetsHunt` false by default) sets
`FLEET_IGNORES_OTHER_FLEETS` and strips `MAKE_AGGRESSIVE` from every Defend or Support fleet
and every swarm station, every frame, and once the fleet is at the planet it never takes them
off again. That rule was written against defenders that **run** - four Defend fleets over Gamma
Hero II were being drawn off one at a time. A station cannot run. So the blanket blinder blinded
the swarm to the one hostile guaranteed to still be sitting there, and a siege that outlasted
its target's repairs orbited beside a live star fortress for the rest of its life.

Two things now take the blinders off, both stamped on the fleet each poll by
`ThreatGroundFronts.fightsForOrbit` via `ThreatFleetOrders.fightOrbit`
(`$threatinc_orbitFight`, one day, so it lapses on its own if the poll stops):

- **The orbit is held against the besieger** (`orbitContestedFor`) - a relief force, an ally's
  task force, the player in person, or a station heavy enough to win the contest.
- **A station flies there at all** (`stationFlies`), whatever it weighs. Losing the contest is
  not the test, and this is the case the user hit: a besieger that outweighs a star fortress
  still *holds* the space by `orbitHeld` and would leave it alone forever. A station is the one
  fortification orbit cannot grind down - `ThreatSiegeMalus.FORTIFICATION_IDS` is ground works
  only (ground defences, heavy batteries, patrol HQ, military base, high command) - so while it
  is undisrupted it goes on multiplying the world's ground defence and nothing else in the siege
  can touch it. Vanilla despawns the station fleet while the industry is disrupted and respawns
  it when the disruption ends, so "it still flies" *is* "it is no longer under repair".

The anti-chase rule is kept whole. Aggression is granted at the planet only, `ALLOW_LONG_PURSUIT`
and `$doNotGetSidetracked` are stripped with it, and the leash still walks the fleet back from
anything it follows out. When the station dies the flag stops being stamped, hold station
re-blinkers the fleet on the next frame, and the siege goes back to grinding - now against a
ground defence without the multiplier. `idleReason` says "fighting for the orbit" so the board
shows why the guns are cold.

Knob: the existing `siegeFightsForOrbit` (default on) - a doctrine that never fights for an
orbit still does not.

