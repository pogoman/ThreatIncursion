# NPC navies by the doctrine, and a system's place in the network

Built 2026-12-13 (the user's two decisions of that afternoon, quoted in `facts.md`). Replaces the grand
fleet's muster and legs (`docs/grand-fleet.md`) while `threatinc_npcNavyDoctrine` is on; off, the old
`ThreatGrandFleets.muster` / `launch` / `hop` run as before.

## 1. The muster (`ThreatGrandFleets.musterDoctrine`)

Daily per faction, from `ThreatGrandFleets.daily`. The state is still the faction's `GrandFleet`
(`purge`, `baseId`, `targetSystemId`, `why`, `musterSince`), so the board's one line and the hull
reservation work unchanged.

1. **The fleet** is the grand fleet's: `musterFP` (a share of the navy, `grandFleetMaxFP` at most),
   cut into `sizesFor`.
2. **The candidates** are the known Threat systems (`knownHives`, the faction's observer) with a base
   in reach (`basesFor`, nearest first), not called off lately (`onCooldown`). Each is assessed
   (`candidate`) by `ThreatSuppression.assess` with that fleet, the marines pooled at the base
   (`IncursionManager.siegePooled`), the cruise's days and the fuel pooled past the passage as ordnance.
   A system whose `fleetNeed` the fleet does not cover is dropped (`Plan.fleetShort`).
3. **The target** is the nearest candidate - unless some candidate assesses as a full Siege and is
   provisioned (passage fuel, cruise supplies): then the one with the highest
   `ThreatNetwork.impact`, wherever it lies in reach ("if they have enough to exterminate a system even if
   it's not closest that should also be a priority if it would ... cause a density/isolation/accessibility
   hit on the network").
4. **It waits** on hulls (`ThreatHulls.freeFP`), the passage's fuel and the cruise's supplies, as the
   grand fleet did, the convoys staging for it (`ThreatConvoys.stageForPlay`, key `grand:<faction>`).
5. **The mission** is `choose(plan, waited, why)`: a Siege when the plan is one; else, while it has waited
   under `npcMissionWaitDays` (90) and holds `npcMissionWaitShare` (0.6) of the marines the next mission up
   takes, it waits for that one ("if they are close to full siege they shouldn't send bombing run right
   before"); else a Raid when `Plan.raidMet()`, else a Bombing when `Plan.bombingMet()` ("If they simply
   can't generate enough marines then they might only do bombing expeditions"). `musterSince` restarts
   when the target changes.
6. **The launch** (`launchDoctrine`) is an ordinary typed expedition: `ThreatPurgeFGI` with `setNavy()`
   and `setMission(type)`, never `setGrandFleet`. A siege draws every marine and armament pooled; a raid
   its parties x `splitMarineReserve`; a bombing none. The fuel is what the mission needs (`fuelLoad`, the
   user 2026-12-15): the passage, the sat bombs the plan counts (a bombing: one on every world) and
   `navyLoadBombardDays` (1) of tactical bombardment over the landing world - the rest of the base's fuel
   stays for the next muster (until then every unit the base held went, and with several expeditions at once
   the next muster found none; `facts.md`, "WHY IS FUEL ALWAYS"). And the cruise's hold. Notice titled by the mission (`ThreatSuppression.title`).

`ThreatPurgeFGI.doctrinal()` (`playerCommissioned || navy`) is what the mission rules test, so a navy's
expedition divides into task groups, sat bombs, raids, forms the blockade group, lands on the world it
chooses on arrival and goes on to the next (`ThreatOnward`) exactly as the player's does. There are no
legs: it comes home when it is done, `ThreatGrandFleets.ended` clears `purge`, and the next muster
starts. A leg called off still puts the system on `grandFleetRetryDays`' cooldown (`calledOff`).

Log lines: `Navy <faction>: musters at <base> for <system> (...) - <what it waits for> (N d)`,
`Navy <faction>: no Threat system its fleet covers - ...`, `Navy <faction> launches a <mission> from ...`.

## 2. A system's place in the network (`ThreatNetwork`)

A hive world's accessibility is the strata around it (`ThreatColonyManager.strataDensity`: its own, plus
every other hive within `densityRangeLY` at `strata x share / (1 + (d / densityLY)^2)`; 0.30 a doubling
against the floating reference, -30% to +50%; at 0% and below it ships nothing). There is no routing, so
a system is never a conduit: it is weight. `ThreatNetwork.impact(system)` is, over every hive world in
OTHER systems, that world's strata x the accessibility it would lose with the system gone - the game's
own rule, as the network stands. A world's `share` (`ThreatColonyManager.densityShare`: 1, less 0.5 with
its port down, less the blockade's cut) is in it, so a suppressed system already gives less and weighs
less ("if a system is highly suppressed obviously this dynamically affects the priority").

- `level(system)`: its rank among all hive systems - the top tenth Critical, the next fifth High, the
  next three tenths Medium, the rest (and any that holds nothing up) Low. Recomputed once a game day.
- `suppressed(system)`: the share of its strata on worlds with nothing left to raid
  (`ThreatPurgeFGI.raidTargets` empty) or sealed (`ThreatBudding.sealed`).

Both are TRUE figures over the whole network, not only what the observer has sighted (the user: "it
shows true figure as you can imagine the Scout is observing traffic giving an indication of how
centralised the hub is"), and neither shows a number of strata ("how does the Scout know the exact mass.
It should just say like level of importance").

**Recorded at the sighting.** `ThreatIntel.picture` writes `Report.priority` (level + 1; 0 in an older
report) and `Report.suppressed` with the rest of the report, so the board shows them as last seen and
they age with it.

**The board.** The Known infested systems table has two columns after System (`ThreatWarBoard.addLedger`,
the old Threat and Worlds slots): **Priority** - Critical and High in the highlight colour, Medium
white, Low grey - and **Suppressed**, a percentage, grey at 0%, the player's blue at 100%. "-" for a
system never seen or not yet a colony. The Notes column went the same day (its text opens the row's hover).


**NPC targeting** reads the live `impact` (section 1, step 3), not a report.

## 3. Knobs

| Setting | Default | |
|---|---|---|
| `threatinc_npcNavyDoctrine` | true | off: the grand fleet as before |
| `threatinc_npcMissionWaitShare` | 0.6 | share of the next mission's marines that makes it wait |
| `threatinc_npcMissionWaitDays` | 90 | the longest it waits for a higher mission |
| `threatinc_npcPartMissions` | false | OFF since hw365c failed (2026-12-15). On: a raid on the ports its marines cover, sat bombs where spare fuel pays |
| `threatinc_navyStagesAlone` | true | only the muster base stocks a mission; other NPC bases stock a hunting force's needs |

### Part missions (tried, failed, off) and the one staging base (2026-12-15)

**Part missions failed in hw365c and are off** (`facts.md`, Decisions 14:20): a raid left the day one
port's party was aboard, the marines never built up to a siege, and hives eradicated fell from 46 to
9 by war day 2,700. The user's rule: "the expedition goes when they have enough to siege and bomb the
rest or siege and raid the rest or combination of the two" - which is `assess`'s siege. What follows
describes the code behind the knob.

hw364c's musters stood 520 times on "fuel past the passage 1,013 of 100,135 for a bombing, marines
552 of 28,483 for a raid": `choose` asked a party for every world of the system for a raid and a sat
bomb for every world for a bombing, and `musterDoctrine` took the nearest system the fleet covered
whatever the base held. The user: "they were supposed to raid if there isnt enough fuel. sat bombing
is just nice to have". Now `choose` goes siege, near-siege wait, whole raid, near-raid wait, then a
raid on the ports the marines cover (`Plan.raidSome`, cheapest first), then the sat bombs the spare
fuel pays (`Plan.bombSome`) unless it is close to its first party (`Plan.raidLeast`). The target is
`prize`, else `ready` - the nearest system some mission can launch against now with what its base
holds - else the nearest, which it stages for. A muster that changes base clears its staging at the
old one (`clearPlayStaging`), since staging is keyed by base.

The same run showed the Hegemony's 138k of fuel sitting 18-31k on five bases: each base nearest a
hive banked "its siege" (`ThreatConvoys.siegeStock`), a siege `IncursionManager.launchPlanned` no
longer launches for an NPC. With `navyStagesAlone` such a base takes the hunt verdict - a hunting
force's fuel and supplies - and its convoys give everything above that and its donor keep
(`ThreatConvoys.spare`) to the muster base.

## 4. Verified, and not

- Run 2026-12-13 13:36 (jar 13:35, dl1 save): the muster lines print for every faction on day 1
  (`Navy persean: musters at Sindria for Beta Bentzon Disk ... supplies 0 of 15,663`,
  `Navy luddic_path: no Threat system its fleet covers - 20,094 FP needed ... against 250`).
- Same run: `Navy sindrian_diktat launches a siege expedition from Cruor for Wendigo Star System: 2375 FP
  in 10 fleets, 5194 marines ... marines 5194 of 4469`. Unseen, it ran the abstract daily siege: sat
  bombed Vidur, `Landing world: Vidur`, called off after 23 days at 58% strength, `Navy sindrian_diktat:
  its siege expedition is over`, and the next muster began the day after. `facts.md`, "THE SAT-BOMB SIEGE
  AND THE FIRST NPC NAVY".
- NOT yet seen: an NPC expedition dividing on screen (unseen it does not: the abstract siege works a
  system world by world), an NPC raid or bombing launch, the priority branch picking a far system.

**Reports from before 2026-12-13** carry no priority: `ThreatIntel.backfill` fills them once on load from
the network as it stands, so the column is not blank until every system is scouted again.

## Save, then send; saving holds the rest (2026-12-15 15:26, built, not run)

The user's rule, replacing "the muster base stocks constantly": colonies keep their stock until the
faction can pay for a mission, then send exactly that mission's stock to the muster base.

- **Judged on the pool.** `ThreatGrandFleets.candidate(..., pooled)` reads fuel, supplies and marines from
  `ThreatConvoys.navyPooled`: the base above its floor, cargo at sea to it, and every faction colony in
  convoy reach (`IncursionManager.marketsReaching`) at `navyGives` - all above its floor, fuel to nothing -
  net of the haul. `choose` runs on that plan, as before.
- **Saving.** Not funded: `clearPlayStaging`, no base wants anything (`ThreatConvoys.siegeStock` zeros for
  NPC bases), `g.why` "saving - ...".
- **Sending.** Funded but the base alone cannot launch the same mission or a higher one (`rank`):
  `stageForNavy(base, play, fid, system, missionNeed)` - the base wants need x `navyStageMargin` plus what
  it keeps back; `planLogistics` ships the shortfall inside `ThreatReserves.navyScope` (donors give
  `navyGives`, any load sails, shortfalls over 3% of the need are worth a sailing: `worth`). The target is
  kept while sending (`stuck`).
- **Launch.** The base alone meets the mission and the hulls are free: `launchDoctrine` on the base's own
  candidate.
- **The hold.** `GrandFleet.hold`, set daily: funded, or `closeness` >= `navyHoldShare`; not with an own
  world under a Threat army (`ThreatGroundFronts.invadedWorlds` read directly - `homeUnderAttack()` is a knob, off;
  hw368c ran with the exception dead and relief bombardment halved); `navyHoldDays` at most. `ThreatGrandFleets.holding(fid)` ->
  `ThreatReserves.held(market)` -> `spendable` 0, `ThreatConvoys.spare` 0, and the gates in
  `IncursionManager.dispatchFactionResponse`, `ThreatSoftening.huntSpendable`, `ThreatFrontlines.canFund`,
  `ThreatOutposts.build`. Never held: upkeep (`spareOf` for forward-base feeding), front supply runs, the
  marine levy, the navy's own staging.
- Knobs: `threatinc_navySavesThenSends`, `navyStageMargin` 1.1, `navyHoldShare` 0.6, `navyHoldDays` 180.
- What to read in a run's log: "Navy X: musters at B for S (...) - saving - / sending for a ... /
  hulls ...", "Navy X: its faction spends on nothing else", "Held: X sends no task force".
