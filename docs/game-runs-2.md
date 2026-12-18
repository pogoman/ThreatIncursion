# Game test runs, from hw11 (2026-10-05)

Continues `game-runs.md` (sections 1-8: how a run is made, the digests, hw6-hw10). Section numbers carry on.

## 9. hw11a-hw11c (2026-10-05, on a second machine): the rally reads the cover over a landed army

Build `e5ce9b9` on shipped defaults (`systemDefence` on, margin 1.25, `strikeSeenBySystem` on, `postureMass`
off). 33 minutes of fast-forward, no exception, no council error. **The rally now reaches a covered world, but
to one landing in five and with too little: the covers fall no more often than in hw10 and the hives die as
before.** Two runs extinct, one at 3 hives and falling; all three had 78-93% of their hives found at m48, the
band that died in hw8 and hw10.

| | hw11a | hw11b | hw11c | hw10a / b / c |
|---|---|---|---|---|
| extinct | m81 | never (3 hives at m123) | m78 | never (175) / m93 / m74 |
| hives m60, m84, m108 | 11, 0, 0 | 14, 25, 18 | 6, 0, 0 | 25, 64, 124 / 25, 3, 0 / 7, 0, 0 |
| hives the humans had found at m48 | 14 of 16 | 14 of 18 | 13 of 14 | 9 of 14 / 15 of 17 / 13 of 15 |
| landings left under cover (median cover) | 19 (1,362 FP) | 45 (1,137 FP) | 21 (688 FP) | 16 (924) / 31 (1,493) / 21 (1,312) |
| landings a rally reached while the cover stood | 3 | 11 | 0 | - |
| rallied to a world while its cover stood | 11 fleets (3.2k FP) | 32 (4.7k FP) | 0 | 1 (115 FP) / 1 (100 FP) / 0 |
| other transfers to it meanwhile | 19 (2.9k FP) | 256 (27.6k FP) | 8 (1.0k FP) | 139 (16.4k) / 36 (5.1k) / 15 (1.7k) |
| covers the swarm outweighed (median days after the landing) | 1 (57) | 8 (28) | 3 (25) | 7 (27) / 3 (38) / 0 |
| landings ended: hive eradicated, army overrun | 18, 1 | 42, 2 | 17, 4 | 14, 2 / 30, 1 / 16, 5 |
| of the covers lost: hive eradicated anyway, army overrun | 0, 1 | 8, 0 | 1, 2 | 6, 1 / 3, 0 / - |
| sieges down, called off | 75, 7 | 263, 61 | 55, 4 | 432, 244 / 146, 34 / 60, 12 |
| sieges ended `front` (FP down) | 22 (43.1k) | 31 (45.7k) | 7 (9.5k) | not read |
| fleets rallied in all (FP) | 153 (33.8k) | 1,333 (253.6k) | 76 (14.6k) | 2,902 (501k) / 603 (126k) / 164 (31k) |
| Threat FP lost a human FP | 1.15 | 1.31 | 1.40 | 1.25 / 1.35 / 1.31 |
| seeding swarms, strikes, since found | 3, 4 | 41, 27 | 0, 1 | 221, 173 / 26, 20 / 1, 2 |
| human worlds lost | 1 | 0 | 1 | 2 / 0 / 1 |

Against the handover's six questions (`handover-2026-10-05-testing.md` 6):

1. **The rally reaches a covered world, rarely.** 11 / 32 / 0 fleets against 1 / 1 / 0, and the `Posture: X
   rallied` lines name worlds with an army on them - but 3 of 19 / 11 of 45 / 0 of 21 landings drew any, and
   the ordinary transfers still carry more (hw11b 27.6k FP against 4.7k). Read from `rally`, not yet measured
   in a log: a donor with a siege over it, an army on it or a hostile fleet near it gives nothing, and the
   humans land on a system's hives together (hw11a, Alpha Laphirial: nine landings between day 1578 and day
   2158, each standing 81-750 days), so the worlds that could give are the ones excluded. hw11c had 734 FP of
   fleets left at m60 and nothing to send.
2. **The swarm does not take the orbit back more often.** 1 of 19 / 8 of 45 / 3 of 21 covers outweighed, a
   median 57 / 28 / 25 days after the landing (hw10: 7 of 16 / 3 of 31 / 0 of 21 at 27-38 days).
3. **It does not save the hive.** Of the 12 covers lost, 9 hives were eradicated anyway and 3 armies overrun;
   hw11b lost 8 covers and all 8 hives. Armies overrun 1 / 2 / 4 of the landings (hw10 2 / 1 / 5). So both
   links are short: the rally rarely arrives, and a lost cover rarely turns the ground (`tickSwarmBombard`,
   `swarmFrontBombardPer30Days` 0.60).
4. **The war** follows the found share, as in hw8 and hw10: 88% / 78% / 93% found at m48, extinct m81 / 3
   hives at m123 / extinct m78. No run fell in the 41-64% band that survived before, so the batch says nothing
   about a runaway. hw11b recovered to 38 hives at m89 with 18-23 of 25-31 found, then fell.
5. **No side effect seen.** Sieges called off 9% / 23% / 7% (hw10 56% / 23% / 20%): the cover rally did not
   starve the defence against the next siege - it sent 3.2k and 4.7k FP in whole runs.
6. **No exception, no council error** (exceptions file 270 bytes, vanilla's noise, on this machine too).

**Proposed, the user's call (nothing built).**

- Let a world with an army on it or a siege over it still give its spare to a neighbour whose cover it can
  outweigh, or count the system's covers together and mass on the lightest first. As built the rule that
  protects a donor empties the pool exactly when the system is being taken world by world.
- What a regained orbit is worth: 9 of 12 hives fell after the cover was lost. The bombardment rate and the
  hive's counter-attack are the figures to look at before more fleets are sent to win an orbit that does not
  save the world.
- A log line when `rally` finds the world short and the pool empty (which donors were excluded and why), so
  the first proposal is measured rather than read from the code. This one is instrumentation only.

**The harness on a second machine.** The first launch failed at the launcher (`Error loading settings`):
`run-settings.ps1` wrote the prefs value `gameplay/Settings` empty on a machine that had never had one. Fixed:
it is edited only where it exists, and `restore-settings.ps1` removes it when the backup has none. On such a
machine vanilla autosave is left as it is; a clone is deleted at the end either way. Three games ran in 6.4 GB
of free memory at 113 days a minute each.

## 10. hw12a-hw12c (2026-10-05): rally only if enough; troops a broken-up FP 10; forge output doubled

Build `72724b4` (`systemDefenceOnlyIfEnough` on) in all three; hw12b `fabricateTroopsPerFP` 10 (set 10.01:
a store at version 11 migrates an exact 10 back to 5), hw12c `fabFPPerShipUnit` 200. No exception, no council
error. **None of the three saves the swarm.**

| | hw12a (rule) | hw12b (+ troops 10) | hw12c (+ forges x2) | hw11a / b / c |
|---|---|---|---|---|
| extinct | m95 | never (2 hives at m120) | never (5 unfound at m120) | m81 / never (3) / m78 |
| hives m60, m84, m108 | 16, 6, 0 | 14, 17, 12 | 23, 22, 5 | 11, 0, 0 / 14, 25, 18 / 6, 0, 0 |
| found at m48 | 14 of 18 | 15 of 17 | 11 of 18 | 14 of 16 / 14 of 18 / 13 of 14 |
| swarm income since found | 95k FP | 282k | 369k | 47k / 318k / 27k |
| sieges arrived (FP), escorts (FP) | 114 (170k), 53 (152k) | 263 (425k), 96 (229k) | 254 (553k), 107 (284k) | 75 (106k), 36 (167k) / 263 (355k), 109 (509k) / 55 (56k), 28 (62k) |
| sieges called off | 17 | 110 | 135 | 7 / 61 / 4 |
| Threat FP lost a human FP | 1.37 | 1.36 | 1.29 | 1.15 / 1.31 / 1.40 |
| rallies sent, declined (`no rally`) | 222, 526 | 589, 1,245 | 743, 398 | 153 / 1,333 / 76, - |
| covers lost, of landings; those hives eradicated anyway | 5 of 32; 1 | 4 of 45; 3 | 11 of 37; 9 | 1 of 19; 0 / 8 of 45; 8 / 3 of 21; 1 |
| seeding swarms, strikes since found (recalled, all) | 12, 7 (9) | 42, 39 (35) | 43, 51 (48) | 3, 4 (2) / 41, 27 (25) / 0, 1 (1) |
| Threat landings, human worlds lost | 6, 0 | 5, 1 | 7, 0 | 6, 1 / 4, 0 / 6, 1 |

- The rule declines 398-1,245 rallies a run and changes no outcome that three runs can show.
- Troops at 10 has nothing to act on: the swarm lands 5-7 times a run, and 35 of 40 strikes are called home.
- Doubled forges gave 70k FP of fleets at the peak and four times hw12a's income; the humans sent 553k FP of
  sieges, 135 of 254 turned away with 97% of their FP (section 8, "a massed defence saves the world and kills
  nothing"), the trade stayed 1.29, and 48 of 54 strikes were recalled (108k of 127k FP). It fell from 22
  hives at m84 to 5 at m108.
- Common to all nine runs of hw10-hw12: the swarm loses 1.15-1.40 FP a human FP over its own worlds, an
  outweighed siege leaves free, and the strikes turn home within a median 2-5 days.

## 11. hw13a-hw13c (2026-10-05): the strike recall off

Build `72724b4`, `postureRecallLY` 0 in all three, nothing else changed (5 troops a broken-up FP, forges 100).
No exception, no council error. **Worse or the same: extinct m74, m63, and 1 hive from m84.**

| | hw13a | hw13b | hw13c | hw12a, recall on |
|---|---|---|---|---|
| extinct | m74 | m63 | never (1 hive from m84) | m95 |
| hives m48, m60, m72 | 19, 3, 1 | 12, 1, 0 | 17, 10, 2 | 18, 16, 17 |
| found at m48 | 17 of 19 | 12 of 12 | 15 of 17 | 14 of 18 |
| strikes since found (FP), recalled | 4 (8.6k), 0 | 4 (7.5k), 0 | 7 (7.2k), 0 | 7 (6.1k), 9 |
| Threat landings, overrun or destroyed | 12, 10 | 6, 5 | 7, 6 | 6, 6 |
| human worlds lost | 2 | 1 | 1 | 0 |
| sieges arrived (FP) | 45 (68k) | 56 (66k) | 73 (84k) | 114 (170k) |
| Threat FP lost a human FP | 1.43 | 1.14 | 1.31 | 1.37 |
| seeding swarms since found | 1 | 3 | 2 | 12 |

- The strikes sail and take 1-2 worlds a run; 21 of 25 landings are overrun or destroyed, and the 7-9k FP
  sent is not at home when the sieges come: 3 hives at m60 in hw13a (16 in hw12a), 1 in hw13b.
- It launches no more strikes than with the recall on (4 / 4 / 7 since found): the gate passes over most
  targets (`Strike gate: X passed over, defence N against a strike of N`).
- The humans' sieges are not drawn off: 45-73 arrive in the 20-40 months the swarm lasts.
- Found 88-100% at m48, the dying band, so three runs do not show the recall saves a swarm; they show that
  removing it does not.

## 12. hw14a-hw14c (2026-10-05): the Nexus off the tactical target list, its defence bonus gone

**Build `d53ecf9` did not do what the heading says.** Its `nexusBombardable` gate went into HIVE `keyStructures`
(what a holding ground front suppresses), not `fortifications` (what tactical bombardment wears). So this batch
tested: no Nexus defence bonus, a holding army no longer suppresses the Nexus, and **tactical bombardment still
puts it down** (hw14a: 15-20 days after the first bombing day, e.g. Epsilon Laphirial IV bombed day 1367, Nexus
down day 1384, landed day 3188). The gate was moved to `fortifications` afterwards; that build has no run yet.
The rest shipped defaults, rally only if enough on. No council error; the exceptions files are vanilla's two hull-spec lines. **No run extinct: 4 hives
and fading, 29, and 52 and growing at m120** - the first batch with a swarm alive in all three. The found share at
m48 is lower than in hw11-hw13 (67% / 72% / 25% against 78-100%): hw14c sits in the band that ran away before
(hw10a 64%), hw14a and hw14b between the bands, so the batch does not separate the change from the share.

| | hw14a | hw14b | hw14c | hw11a / b / c |
|---|---|---|---|---|
| hives m60, m84, m108, m120 | 30, 21, 7, 4 | 19, 29, 35, 29 | 20, 41, 44, 52 | 11, 0, 0, 0 / 14, 25, 18, 6 / 6, 0, 0, 0 |
| found at m48 | 14 of 21 | 13 of 18 | 4 of 16 | 14 of 16 / 14 of 18 / 13 of 14 |
| hives able to earn, m52 and m60 | 25 of 25, 21 of 30 | 16 of 21, 11 of 19 | 12 of 16, 18 of 19 | 6 of 16, 2 of 10 (hw11a) |
| swarm income since found | 268k FP | 372k | 705k | 47k / 318k / 27k |
| sieges arrived (FP) | 287 (329k) | 301 (400k) | 458 (698k) | 75 (106k) / 263 (355k) / 55 (56k) |
| sieges called off | 73 | 92 | 215 | 7 / 61 / 4 |
| human landings, hives eradicated, armies overrun | 52, 39, 11 | 49, 39, 9 | 46, 32, 13 | 19, 18, 1 / 45, 42, 2 / 21, 17, 4 |
| Threat FP lost a human FP | 1.37 | 1.32 | 1.33 | 1.15 / 1.31 / 1.40 |
| seeding swarms, strikes since found | 28, 42 | 57, 41 | 110, 91 | 3, 4 / 41, 27 / 0, 1 |
| Threat landings, human worlds lost | 12, 2 | 5, 0 | 2, 0 | 6, 1 / 4, 0 / 6, 1 |

- More hives can earn at m52-m60 than in hw11a, but not because the Nexus is spared: bombardment still downs it
  (`organs.pl`; longest read 277-286 days, the 300 bombardment cap, no longer the front's 360). The cause is not
  established: fewer hives were found by m48, and most of hw14a's were first bombed late (around day 1699).
- The swarm rebuilds what it loses: 1,512 / 2,165 / 3,418 swarms built since found (hw11: 186 / 1,822 / 137),
  28 / 57 / 110 seeding swarms, and the hives overrun 9-13 armies a run (hw11: 1-4) although their ground
  defence is a third lower; why is not established.
- It still trades at 1.32-1.37 over its own worlds and takes 0-2 human worlds: it survives by out-seeding its
  losses, not by winning fights. hw14a's income failed from m96 (8 of 15 able to earn, 0 of 6 at m112).
- hw14c is growing at m120 (52 hives, 54k FP of fleets, 458 sieges absorbed): whether that is a runaway needs
  a longer run.

## 13. hw15a-hw15c (2026-10-05): the Nexus really off the tactical target list

Build `c16e063` (the gate in HIVE `fortifications`; `nexusDefenseBonus` 0; a holding front suppresses the Nexus
again). No council error; the exceptions files are vanilla's two hull-spec lines. `organs.pl` confirms the
change: a bombed hive's Nexus stays up until an army lands (hw15a Epsilon Laphirial IV bombed day 1397, landed
2320, Nexus down 2345), and hives bombed since days 1500-1800 still earn at m90. **No run extinct; two of three
run away: 19, 100 and 120 hives at m120.**

| | hw15a | hw15b | hw15c | hw14a / b / c |
|---|---|---|---|---|
| hives m60, m84, m108, m120 | 27, 37, 24, 19 | 20, 50, 70, 100 | 20, 46, 105, 120 | 30, 21, 7, 4 / 19, 29, 35, 29 / 20, 41, 44, 52 |
| found at m48 | 7 of 21 | 13 of 19 | 13 of 18 | 14 of 21 / 13 of 18 / 4 of 16 |
| fleets FP at m120 | 27.8k | 114.2k | 177.3k | |
| swarm income since found | 540k FP | 887k | 1,050k | 268k / 372k / 705k |
| sieges arrived (FP) | 415 (604k) | 474 (856k) | 521 (773k) | 287 (329k) / 301 (400k) / 458 (698k) |
| sieges called off | 151 | 273 | 322 | 73 / 92 / 215 |
| human landings, hives eradicated, armies overrun | 66, 58, 7 | 48, 22, 24 | 43, 34, 7 | 52, 39, 11 / 49, 39, 9 / 46, 32, 13 |
| Threat FP lost a human FP | 1.42 | 1.30 | 1.28 | 1.37 / 1.32 / 1.33 |
| seeding swarms, strikes since found | 93, 76 | 159, 124 | 198, 215 | 28, 42 / 57, 41 / 110, 91 |
| Threat landings, human worlds lost | 5, 0 | 4, 0 | 5, 1 | 12, 2 / 5, 0 / 2, 0 |

- The found share no longer decides it: hw15b and hw15c were 68-72% found at m48, the band that died in
  hw11-hw13, and both grow without pause from m60 (EXPAND 75-77 of 82-83 months since found).
- Income since found is two to four times hw14's on like shares, and the humans answer with more sieges
  (415-521) of which 36-62% are called off.
- The swarm still does not win fights (1.28-1.42 over its own worlds) and takes 0-1 human worlds in ten years
  with 76-215 strikes: it grows by seeding (93-198 swarms), not by conquest.
- hw15a, the least found at m48, is the one in decline (39 hives at m83, 19 at m120, 58 eradicated): the humans
  there landed 66 times and lost 7 armies.
- A check at m55-m60 already showed the change (Nexus up under bombardment); only the end state needed m120.

## 14. hw16a-hw16c (2026-10-05): the strike recall off on the hw15 build

Build `c16e063`, `postureRecallLY` 0 (checked in each game's LunaLib store). No council error. **The swarm dies
again: 2 hives at m120, extinct m99, extinct m67** (hw15: 19, 100, 120 hives), and takes 2, 2 and 1 human worlds
(Qaras and Kanta's Den twice, Kapteyn Starworks).

| | hw16a | hw16b | hw16c | hw15a / b / c |
|---|---|---|---|---|
| hives m48, m60, m72, m84 | 16, 16, 8, 2 | 17, 15, 8, 3 | 16, 5, 0, 0 | 21, 27, 35, 37 / 19, 20, 30, 50 / 18, 20, 44, 46 |
| found at m48 | 12 of 16 | 14 of 17 | 14 of 16 | 7 of 21 / 13 of 19 / 13 of 18 |
| strikes since found (FP) | 12 (15k) | 17 (13k) | 6 (5k) | 76 / 124 / 215, 90-94% recalled |
| Threat landings, overrun, human worlds lost | 17, 14, 2 | 14, 12, 2 | 9, 6, 1 | 5, 5, 0 / 4, 4, 0 / 5, 4, 1 |
| guards left over landings (FP), hulls broken up | 31 (12.8k), 60 FP | 29 (9.9k), 72 FP | 28 (10.9k), 0 | 16, 0 / 10, 0 / 18, 51 FP |
| relief forces (FP) | 21 (33.6k) | 18 (19.8k) | 8 (16.5k) | 9 (10.7k) / 5 (10.6k) / 5 (12.9k) |
| fleets rallied to the defence | 207 (50k FP) | 184 (44k) | 119 (23k) | 834 (197k) / 3,191 (606k) / 2,207 (416k) |
| seeding swarms since found | 6 | 7 | 2 | 93 / 159 / 198 |
| sieges arrived, human landings, hives eradicated | 133, 20, 18 | 109, 24, 22 | 66, 17, 17 | 415, 66, 58 / 474, 48, 22 / 521, 43, 34 |
| Threat FP lost a human FP | 1.36 | 1.42 | 1.33 | 1.42 / 1.30 / 1.28 |

- Every strike arrives and three times as many landings are made, but 32 of 40 are overrun: relief outweighs the
  guards about 2 to 1 (33.6k FP of relief against 12.8k of guards in hw16a) and the guards break up 0-72 FP.
- What sails does not come back to defend: the hives halve between m60 and m72 in all three, with a fifth of
  hw15's rallies. This is hw13's result on a build whose Nexus is safe from bombardment.
- hw15's 76-215 strikes were the same swarms launched and recalled over and over; let go, a strike is made 6-17
  times a run. Most are 270-800 FP at 27-41 ly; three in hw16a were 4.6-5.0k FP.
- The found share at m48 is 75-88%, above hw15b and hw15c (68-72%), so part of the gap may be the share.

## 15. hw17a-hw17c (2026-10-05): a recalled strike sends home only what the system is short

Build `1a535b2` (`postureRecallPartial` true; the rest as hw15). No council error. **Extinct m92, m109, m96.** The
change works as built and changes little: the shortfall is at least the strike in 29 of 38 recalls at m71-m83
(715 FP called to a system 5,487 FP short), so the strike comes home whole; the rest sailed on after 1, 3 and 3
recalls. In hw15c only 40 of 203 recalls had a shortfall below the strike; the 3,353 FP for 218 FP that prompted
the change was not typical.

| | hw17a | hw17b | hw17c | hw15a / b / c |
|---|---|---|---|---|
| hives m48, m60, m72, m84 | 12, 17, 13, 5 | 14, 8, 5, 2 | 16, 8, 3, 2 | 21, 27, 35, 37 / 19, 20, 30, 50 / 18, 20, 44, 46 |
| found (month), found at m48 | m36, 11 of 12 | m36, 14 of 14 | m41, 13 of 16 | m42, 7 of 21 / m40, 13 of 19 / m40, 13 of 18 |
| strikes launched, recalls, sailed on after | 22, 21, 1 | 10, 10, 3 | 14, 10, 3 | 76-215, 90-94% recalled |
| Threat landings, overrun, human worlds lost | 4, 2, 1 | 2, 3, 1 | 9, 10, 1 | 5, 5, 0 / 4, 4, 0 / 5, 4, 1 |
| sieges arrived, human landings, hives eradicated | 139, 28, 27 | 115, 23, 21 | 62, 19, 17 | 415, 66, 58 / 474, 48, 22 / 521, 43, 34 |
| Threat FP lost a human FP | 1.34 | 1.38 | 1.42 | 1.42 / 1.30 / 1.28 |

- The batch does not test the change against hw15: these swarms were found earlier (m36 twice) and 81-100% found
  at m48, the share that died in hw11-hw13; hw15's were 33-72%. Three games a batch do not separate a change from
  the found share.
- The swarm's shortfalls are thousands of FP against strikes of hundreds: defence takes any strike in range,
  whole or in part.

## 16. hw19a-hw19c (2026-10-05): information by ship - no strike leads, carried sightings, patrols, no phase mobilisation

Build c67316e: `strikeLeads` false, `carriedIntel` true, `patrolsEnabled` true, `threatinc_mobiliseAtPhase` 0
(`information-by-ship.md`). hw18 (the same without the mobilisation change) was stopped at about month 65: every
faction mobilised at phase 3 on war day 1066 and patrols found the first hive 50-105 days later, before any strike.
The user: "They only mobilise when they are attacked."

| | hw19a | hw19b | hw19c | hw15 (picket, leads, phase 3) |
|---|---|---|---|---|
| First strike detected = first mobilisation, war day | 1356 | 1362 | 1246 | - |
| First hive known, days after it | 71 | 175 | 58 | - |
| Found, month | 46 | 50 | 42 | 42 / 40 / 40 |
| Hives at m120 (peak) | 17 (32) | 4 (27), extinct m121 | 119 (121) | 19 / 100 / 120 |
| Sieges arrived | 326 | 237 | 462 | - |
| Sieges seen coming / unseen | 107 / 219 | 44 / 193 | 203 / 259 | 415-521 / 0 |
| Sieges first seen by eyes / by patrol | 224 / 160 | 199 / 63 | 231 / 381 | - |
| Sieges ended beaten / landed / called off | 127 / 92 / 79 | 105 / 58 / 32 | 150 / 97 / 200 | - |
| Strikes (recalled) | 70 (75) | 37 (45) | 247 (303) | - |
| Threat landings / human worlds lost | 9 / 2 | 8 / 1 | 25 / 2 | 5 / 0, 4 / 0, 5 / 1 |
| Human landings / hives eradicated | 69 / 52 | 48 / 44 | 60 / 49 | - |

- No exceptions (270 bytes each). Nobody mobilised before a strike began over a human world.
- The search alone finds the first hive 2-6 months after the first strike; the month it is found moved from 40-42 to 42-50.
- The swarm sees 19-44% of sieges before they arrive (the picket saw every one in hw15); the rest are first seen in
  its own system.
- Patrol size followed losses on both sides (humans to 160 FP, swarm to 240 FP in hw18) and came back down.
  No patrol was destroyed by a force flying as a route (`meetAbstract` never returned DESTROYED): every meeting ended
  with the patrol running home.
- Outcomes spread as wide as in hw15 (extinct, held at 17, runaway at 119), so this batch does not show what the
  change did to the balance.

## 17. hw20a-hw20c (2026-10-05): staged strikes paid from the hive's banks, the recall gone

Build 2e00823: `strikeStaged` true, `strikeStagedMargin` 1.5 (facts, Decisions). Strikes are built from the pooled banks
of the hive, sized to 1.5 x the defence last seen, closest known target first.

| | hw20a | hw20b | hw20c | hw19 (garrison strikes, recall) |
|---|---|---|---|---|
| First strike, war day | 915 | 916 | 946 | 1246-1362 |
| Found, month | 38 | 36 | 37 | 42-50 |
| Hives at m120 (peak) | 9 (27) | 0, extinct m108 (17) | 0, extinct m68 (17) | 17 / 4 / 119 |
| Strikes (FP) | 45 (44.9k) | 12 (10.9k) | 4 (4.7k) | 70 / 37 / 247 |
| Forward bases founded / destroyed by a strike | 47 / 17 | 29 / 3 | 13 / 0 | 52 / 1, 55 / 1, 116 / 24 |
| Threat landings / human worlds lost | 10 / 1 | 5 / 2 | 4 / 2 | 9 / 2, 8 / 1, 25 / 2 |
| Human landings / overrun by the hive | 73 / 1 | 33 / 2 | 20 / 2 | 69 / 13, 48 / 4, 60 / 10 |

- The banks are no store: the pool read 22-1,400 FP after most launches (production goes into the garrisons as it is
  banked), so every strike after the first few is the two-swarm minimum, 650-1,000 FP - the size of the old strikes.
- The defence the swarm holds for a forward base is often its founding figure (120), so 1.5 x it asks for nothing.
- A strike no longer waits on a full garrison, so the war opens 300-450 days earlier and the hive is found at m36-38.
- The strikes it does send land: 17 bases destroyed in hw20a (1 in hw19a). Not enough to hold: extinct at m68 and m108.
- Human landings are overrun by the hive 1-2 times a game against 4-13: the banks that regrow a besieged garrison are
  the banks the strikes spend.

## 18. hw21a-hw21c (2026-10-05): staged strikes take the hive's spare garrison swarms first (a trial)

Build 1005e77: `strikeStagedGarrisons` true on the hw20 build (`IncursionManager.stagedPlan`, `stagedSpares`).

| | hw21a | hw21b | hw21c |
|---|---|---|---|
| First strike / first hive found, war day | 976 / 1165 | 916 / 1101 | 915 / 1123 |
| Found, month | 37 | 36 | 36 |
| Hives at found (peak) | 17 | 14 | 16 |
| Extinct, month | 96 | 79 | 112 |
| Strikes (mean FP, max) | 21 (852, 2,012) | 13 (669, 1,686) | 22 (838, 1,632) |
| Forward bases founded / destroyed by a strike | 19 / 5 | 21 / 4 | 34 / 9 |
| Threat landings / human worlds lost | 12 / 1 | 5 / 2 | 9 / 2 |

- The hive has no spare: 35-39 garrison swarms taken in the first 60 months of a game, then "spares 0 FP of swarms".
  A garrison settles where the colony's income meets its upkeep (4% a month of its fleets), so production stands as
  garrison within the reserve; nothing is above it.
- Strikes are the size of hw20's; all three games extinct. Six of six staged games (hw20, hw21) end worse than hw19:
  the war opens at day 915-976 (hw19: 1246-1362), the hive is found at m36-38 with 14-17 hives.

## 19. hw22a-hw22c (2026-10-06): a hive-wide strike fund pays staged strikes (a trial)

Build f464a23: `strikeFundShare` 0.3 of every colony's fabrication set aside (`ThreatColonyManager.strikeFund`), staged
strikes paid from it alone, at least `strikeStagedMinFP` 3,000; `strikeStagedGarrisons` false.

| | hw22a | hw22b | hw22c |
|---|---|---|---|
| First strike / first hive found, war day | 1218 / 1338 | 1129 / 1263 | 1156 / 1279 |
| Found, month | 43 | 41 | 41 |
| Hives at m120 (peak) | 6 (25) | 43 (65) | 0, extinct m92 (21) |
| Strikes (mean FP, max) | 32 (3,404, 3,726) | 62 (3,459, 3,831) | 16 (3,588, 4,694) |
| Forward bases founded / destroyed by a strike | 49 / 19 | 82 / 36 | 30 / 6 |
| Threat landings / human worlds lost | 6 / 1 | 12 / 1 | 5 / 1 |
| Human landings / hives eradicated | 98 / 88 | 125 / 117 | 38 / 35 |

- Strikes are 3,400-3,600 FP, five times hw20's, and kill 20-44% of the forward bases founded (hw19: 2%, 2%, 21%).
- The fund takes months to fill, so the war opens at day 1129-1218 (hw20: 915) and the hive is found at m41-43.
- Hive survival is back in hw19's range (hw19: 17 / 4 / 119 at m120); human worlds lost still 1 a game: the strikes go
  to the closest targets, which are forward bases.

## 20. hw23a-hw23c (2026-10-06): the strike fund with strikes of at least 8,000 FP (a trial)

Build 1c814ff: as hw22 with `strikeStagedMinFP` 8,000.

| | hw23a | hw23b | hw23c |
|---|---|---|---|
| First strike / first hive found, war day | 1492 / 1605 | 1401 / 1531 | 1490 / 1599 |
| Found, month (hives then) | 52 (25) | 49 (17) | 52 (21) |
| Hives at m120 (peak) | 91 (97) | 185 (191) | 105 (110) |
| Strikes (mean FP, max) | 32 (8,306, 11,104) | 34 (8,600, 12,190) | 31 (8,495, 11,899) |
| Strikes at colonies / Threat landings | 15 / 28 | 26 / 37 | 17 / 24 |
| Human worlds lost | 13 | 23 | 14 |
| Forward bases founded / destroyed by a strike | 70 / 16 | 35 / 7 | 69 / 13 |
| Human landings / hives eradicated | 56 / 51 | 44 / 36 | 54 / 43 |

- The swarm wins all three: 13-23 human worlds lost (every batch before: 0-2), 91-185 hives at m120.
- Two things changed at once: strikes of 8-12k FP take colonies (28-37 landings), and the fund takes until day
  1401-1492 to fill, so the hive is found at m49-52 (hw22: m41-43; hw19: m42-50) - 1-2 years more of growth. hw24
  separates them (the fund share 0.5, the war opening sooner).

## 21. hw24a-hw24c (2026-10-06): the strike fund at 0.5, strikes of at least 8,000 FP (a trial)

Build 8ad3875: as hw23 with `strikeFundShare` 0.5.

| | hw24a | hw24b | hw24c |
|---|---|---|---|
| First strike / first hive found, war day | 1310 / 1445 | 1310 / 1435 | 1308 / 1416 |
| Found, month (hives then) | 47 (20) | 46 (22) | 46 (18) |
| Hives at m120 (peak) | 1, extinct m107 (22) | 104 (109) | 51 (53) |
| Strikes (mean FP) | 12 (8,186) | 46 (8,300) | 41 (8,373) |
| Threat landings / human worlds lost | 4 / 1 | 27 / 21 | 20 / 6 |
| Forward bases founded / destroyed by a strike | 22 / 9 | 63 / 21 | 63 / 22 |
| Human landings / hives eradicated | 33 / 25 | 48 / 37 | 66 / 51 |

- The fund fills sooner (war day 1308-1310, found m46-47, hw23: 1401-1492, m49-52) and half the production never
  becomes garrison: one game extinct, two won. Outcomes spread again where hw23's did not.

## 22. hw25a-hw25c (2026-10-06): hw23 repeated (fund 0.3, strikes of at least 8,000 FP)

Build 1c090f1, the hw23 setting again.

| | hw25a | hw25b | hw25c |
|---|---|---|---|
| First strike / first hive found, war day | 1463 / 1565 | 1460 / 1590 | 1493 / 1601 |
| Found, month (hives then) | 51 (22) | 51 (22) | 52 (25) |
| Hives at m120 (peak) | 139 (141) | 127 (128) | 64 (65) |
| Strikes (mean FP) | 32 (8,267) | 33 (8,334) | 31 (8,173) |
| Threat landings / human worlds lost | 31 / 19 | 25 / 11 | 17 / 10 |
| Forward bases founded / destroyed by a strike | 44 / 14 | 41 / 10 | 43 / 15 |
| Human landings / hives eradicated | 39 / 28 | 50 / 40 | 59 / 49 |

- Holds: six of six games at this setting end with the swarm at 64-185 hives and 10-23 human worlds lost. The
  opening is the same to the month (war day 1401-1493, found m49-52).

## 23. hw26a-hw26c (2026-10-06): the strike fund with strikes of at least 5,000 FP (a trial)

Build 389aeec: as hw23 with `strikeStagedMinFP` 5,000.

| | hw26a | hw26b | hw26c |
|---|---|---|---|
| First strike / first hive found, war day | 1280 / 1388 | 1279 / 1415 | 1280 / 1379 |
| Found, month (hives then) | 45 (20) | 46 (22) | 44 (25) |
| Hives at m120 (peak) | 58 (63) | 0, extinct m115 (30) | 58 (59) |
| Strikes (mean FP) | 49 (5,456) | 25 (5,445) | 47 (5,424) |
| Threat landings / human worlds lost | 26 / 4 | 9 / 2 | 32 / 13 |
| Forward bases founded / destroyed by a strike | 86 / 31 | 52 / 12 | 63 / 15 |
| Human landings / hives eradicated | 63 / 54 | 60 / 57 | 53 / 46 |

- Between hw22 (3,000) and hw23/25 (8,000) on every count: the opening (day 1279-1280), the found month (44-46),
  the outcome (two won, one extinct), the worlds lost (2-13).

## 24. hw27a-hw27c (2026-10-06): 3,000 FP strikes, the war opened only once the fund holds 8,000 FP (a trial)

Build b2e7e79: as hw22 (`strikeStagedMinFP` 3,000) with `strikeStagedOpenFP` 8,000 - the war's first strike waits for
the fund the 8,000 FP setting waits for, then the strikes are hw22's size.

| | hw27a | hw27b | hw27c |
|---|---|---|---|
| First strike / first hive found, war day | 1401 / 1529 | 1371 / 1512 | 1311 / 1414 |
| Found, month (hives then) | 49 (24) | 49 (21) | 46 (21) |
| Hives at m120 (peak) | 15 (33) | 82 (82) | 40 (48) |
| Strikes (mean FP) | 45 (3,244) | 64 (3,424) | 58 (3,404) |
| Threat landings / human worlds lost | 14 / 2 | 19 / 1 | 26 / 1 |
| Forward bases founded / destroyed by a strike | 74 / 25 | 82 / 42 | 66 / 28 |
| Human landings / hives eradicated | 64 / 54 | 152 / 137 | 82 / 75 |

- Size and timing separate cleanly. The later opening alone keeps the hive alive (three of three survive, hw22: one
  extinct) but takes no worlds (1-2 lost, as every batch before hw23); 8,000 FP strikes take them (10-23).

## 25. The night of 2026-10-05/06 in one table, and what was left on

Every batch three games from the same save, 3,750 days. Columns: hives at m120 (extinct month), human worlds lost.

| Batch | Build | a | b | c |
|---|---|---|---|---|
| hw19 | garrison strikes, recall, information by ship | 17 / 2 | ext m121 / 1 | 119 / 2 |
| hw20 | staged strikes from the banks, no recall | 9 / 1 | ext m108 / 2 | ext m68 / 2 |
| hw21 | + the hive's spare garrison swarms | ext m96 / 1 | ext m79 / 2 | ext m112 / 2 |
| hw22 | strike fund 0.3, strikes >= 3,000 FP | 6 / 1 | 43 / 1 | ext m92 / 1 |
| hw23 | fund 0.3, >= 8,000 | 91 / 13 | 185 / 23 | 105 / 14 |
| hw24 | fund 0.5, >= 8,000 | ext m107 / 1 | 104 / 21 | 51 / 6 |
| hw25 | hw23 again | 139 / 19 | 127 / 11 | 64 / 10 |
| hw26 | fund 0.3, >= 5,000 | 58 / 4 | ext m115 / 2 | 58 / 13 |
| hw27 | fund 0.3, >= 3,000, opened at an 8,000 fund | 15 / 2 | 82 / 1 | 40 / 1 |
| hw28 | fund 0.3, >= 5,000, opened at an 8,000 fund | 108 / 16 | 129 / 14 | ext m119 / 1 |

- Ranked by the swarm's own score (colonies and worlds destroyed, `run-scoring`): hw23/hw25's setting wins outright,
  six of six. Left on in `settings.json` as the defaults: `strikeStaged` true, `strikeFundShare` 0.3,
  `strikeStagedMinFP` 8000, `strikeStagedOpenFP` 0, `strikeStagedGarrisons` false, `strikeStagedMargin` 1.5. Whether
  the swarm should win this often is the user's call; `strikeStagedMinFP` 3000-5000 gives the contested range.
- Two mechanisms, separately measured: how late the war opens decides whether the hive survives; how big its strikes
  are decides whether it takes worlds.

## 26. hw28a-hw28c (2026-10-06): 5,000 FP strikes, the war opened at an 8,000 FP fund (a trial)

Build 79599c1 with `strikeStagedMinFP` 5,000 and `strikeStagedOpenFP` 8,000.

| | hw28a | hw28b | hw28c |
|---|---|---|---|
| First strike / first hive found, war day | 1310 / 1416 | 1400 / 1528 | 1430 / 1516 |
| Hives at m120 (peak) | 108 (118) | 129 (135) | 1, extinct m119 (29) |
| Strikes (mean FP) | 58 (5,753) | 56 (5,546) | 19 (5,406) |
| Threat landings / human worlds lost | 40 / 16 | 39 / 14 | 7 / 1 |
| Forward bases founded / destroyed by a strike | 53 / 17 | 58 / 19 | 60 / 9 |
| Human landings / hives eradicated | 49 / 41 | 45 / 35 | 57 / 46 |

- Two games as decisive as the 8,000 setting, one lost late: the contested range is narrow and the outcome still
  turns on the first years of the war. Added to the §25 table.

## 27. sat / sl - old saves on the current build (2026-10-06)

The upgrade test the user asked for: the latest Saturn save (`save_SaturnHadean_8807243588242812142`, mod 0.6.0, 2026-09-07, war
day 2361) and StarLord save (`save_StarLord_1669224817518795825`, a 0.7.0 dev build of 2026-09-30, war day 5420), cloned as they
are (`sbs.ps1 -Bases`) and run 100-120 days each.

- Both load in about 3 minutes and run with no exception (`exc-*` at the clean 270 bytes). Static check first: every mod class and
  field the saves hold still exists in the jar (`tools/test-harness/savefields.pl` vs `javap -p`).
- On load: planetary shields migrated, marine arming seeded (45 colonies), the hive ledger opened with the 180-day endowment (51k FP
  over 29 colonies on sat), the swarm intel seeded from charted systems on sl.
- The strike fund starts at 0 and reached 7,729 FP (sat) / 5,317 FP (sl) by day 120: an upgraded campaign sees its first staged
  strike 4-6 months in, none before. 37 / 28 "waits: the strike fund holds" lines, the nearest known target each pass.
- Patrols fly from the first poll: sat 21 Patrol Swarms out at the first census (546 FP), sl 24 out + 18 human patrols; patrols
  gave up on 7 / 12 unreachable stops. The new logging worked (arrivals, battles, home lines); the home line said "back with 0"
  because a despawned fleet reports 0 FP - fixed to the last live reading the same day.
- Not a balance run: an old save carries its drift (facts, "Does loading an old save behave like a new game?").

## 28. sl2 - the StarLord campaign played out alone (2026-10-06)

The user: "run it until one side wins i want to see what happens without my intervention". `save_StarLord_1669224817518795825`
(war day 5420, Jan c221, 61 hives, Hegemony and the League mobilised) cloned as it was, Fleets Ignore You on, run 5,770 days.

**The humans win, ten years in.** Hives 61 -> 75 (Aug c222, the peak) -> 24 (Nov c229) -> 0; the last hive, Vassago, fell on
6 Apr c231 (war day 9165) to a League front. The war board then hid itself (`ThreatIncursionIntel.isHidden`: no known system
infested), which is what the user saw as "the Abyssal War tab was gone" in Major Events. The game ran five more years of
nothing until the player fleet ran out of supplies and vanilla's accident report paused it.

| | sl2 |
|---|---|
| Hives found / eradicated | 101 / 411 |
| Human landings / sieges called off | 424 / 93 |
| Forward bases founded / destroyed by a strike | 118 / 24 |
| Staged strikes (mean FP) | 35 (8,207) |
| Threat landings / human colonies lost | 1 (Mazalot) / 0 |
| Factions mobilised during the run | 1 (Independent) |

- The strike fund started at 0 on the old save and the first staged strike flew ~5 months in; 35 strikes in ten years, one
  landing, no colony taken - against 424 human landings. Strikes went mostly at forward bases (24 of 118 destroyed), the
  nearest known target. An established human war machine (two factions mobilised for 15 years) outproduces the fund 10:1.
- Mid-war upgrade note: the hive count still rose for 18 months after the load (61 -> 75), then fell 7-10 a year.
- **Bug found and fixed:** 15 Patrol Swarms (448 FP) stood "returning" from the last hive's death to the end, and ~15 human
  parties likewise - a party whose home world is gone (hive eradicated, forward base dismantled) never despawns.
  `ThreatScoutRoute.checkReturn` dismisses a returning party whose world is gone, that has no orders left, or that has been
  returning twice `scoutLegMaxDays`; counted home, not lost (no level raised). Dismissals log "<party> dismissed: why".
- **Open (design, the user's):** `warModeStandDownDays` is 0, so Hegemony and the League stayed mobilised and flew patrols
  for five years after the swarm was extinct. A stand-down on `ThreatIncursionIntel.isEradicated` would end the war footing.

## 29. hw29a - how the swarm went extinct with the floor on the opening strike only (2026-10-06)

Batch sl3 / hw29a / hw29b (the user's StarLord save and two new games), the first with `strikeStagedMinFP` binding the
opening strike only. Stopped at 3,750 days on the user's word; only hw29a is written up - "what went wrong in that run".
hw29a: 4 -> 24 hives by war day 1840, 0 by day 3462; hw29b 36 hives / 5 colonies lost; sl3 145 hives / 20 colonies lost.

**What went wrong, in order:**

1. **The opening strike woke everyone at once.** The 8,101 FP strike sailed on day 1461 at Yama; the next three, now sized to
   their targets (4,401 / 677 / 2,031 FP), went at Chicomoztoc, Qaras and Culann within 150 days - the closest known targets
   were in four factions' systems. Hegemony, the League, Tri-Tachyon and the Independents all mobilised between days 1533 and
   1658. A 20-hive swarm with 17,000 FP of garrisons faced four war economies from the first year of the war.
2. **Every hive was found inside 18 months.** Found 4 (day 1654) -> 20 (day 1840) -> 24 of 24 (day 2024): four factions'
   patrols and 104 hunting forces walked the whole ring. The fog bought the swarm nothing once the war was open.
3. **It was drowning in the wrong resources.** Stance CONSOLIDATE from day 1840 to extinction, but the stance no longer blocks
   founding (`stanceConsolidateSpreadShare` 1 since 2026-10-04) - I first wrote this run up as "consolidated to death" and
   that was wrong. Swarms are bought with FP and FP comes only from forge output (`facts.md` "How is a Threat fleet paid
   for?"); fuel and supplies buy no ship. Every posture line from day 1840 reads `want 23k, held 10k, surplus 0.0k`: the forges'
   4-5k FP a month went whole into garrison replacement and the hunts ate it, so seeding (650 FP of hulls from the same pool)
   got nothing - 17 colonies in the game, 4 waves in the last 4.5 years, 2 destroyed. More FP needs more forges, every size-3+
   hive had one (dump d2825: 9 forged worlds of 11, the 2 new hives size 1), more forges needs more hives. Meanwhile it banked
   **1.7 million fuel and 450,000 supplies** it could spend on nothing.
4. **The garrisons were ground down faster than the income rebuilt them.** Fleets 26,353 FP (day 1654) -> 11,703 (day 2024)
   -> 15,376 -> 8,556 -> 7,199 -> 3,633 (day 3127): 46 / 103 / 73 / 63 hunts a year and 42 landings (mean 1,248 troops,
   max 4,667) killed 1 / 10 / 6 / 5 / 9 / 2 hives a year. 232 defence rallies in year 4 and 137 in year 5 were sent and lost.
5. **The strike fund bought nothing that mattered.** 30% of production -> 54 strikes, 46 of them at forward bases (27
   destroyed, 58 founded) and 2 colonies taken. The humans' economy never felt it; the swarm's lost a third of its income to it.

Not the cause: fuel or supplies (surplus throughout after day 1654; the dump's `swarm.fuel` reads 0 in many months because it
is a different field from the census ledger), the patrol or stand-down code, exceptions (none).

What the run points at, for the user: (a) the currency - a swarm whose garrisons are being killed faster than its forges replace them cannot turn a
million fuel and half a million supplies into one ship; (b) the opening - the first strikes should perhaps not fan out across four factions'
worlds in 150 days; (c) 30% of production to strikes at forward bases while the hives starve of garrison.

## 30. hw30 - the hull pool's first batch, stopped at war day ~2000 (2026-10-06)

Three new games on the hull pool as first built (2e18c918). Hegemony's pool read 4,430 FP standing and 1,400 FP/mo of yards at
mobilisation (estimate 6,000 / 600); the hive's want 7.6-9.8k for 19-23 hives before anyone woke (hw29a 17k for 20). By war
day 2000: 31 / 32 / 38 hives; human colonies lost 7 / 8 / 13 (Chicomoztoc, Yama, Coatl, Qaras among them - Hegemony's pool
fell to 674 and its yards to 200 FP/mo with its worlds); hives eradicated 2 / 2 / 0; hunts 9 / 2 / 4, sieges 0 / 2 / 0,
sieges postponed 46 / 51 / 71; Threat strikes 56 / 60 / 42 (hw29a: 12 by day 1833) - the garrison want down, the surplus
went to the strike fund. **Defect:** out exceeded standing everywhere (Tri-Tachyon 2,314 FP out of a 197 FP pool): supply
convoys and scouting parties were committed at spawn but never gated at launch, so freighters held the warship hulls and
every hunt and siege read 0 free. Fixed for hw31: convoys draw no hulls, scouts and patrols launch only with hulls free
(`hull-pool.md` 3). Dumps: `tools/warsim/validation/hw30a-c`.

## 31. hw31 - the hull pool, convoys exempt and scouts gated, to war day 3,100-3,750 (2026-10-06)

Three new games on 7d8e6459; c ran to day 3,758, a and b read at ~3,130-3,150. No exceptions. Hives 107 / 94 / 88 (size
471 / 479 / 395), swarm fleets 175k / 232k / 178k FP on 54 / 65 / 52 forges (21-26k FP/mo); eradicated 14 / 0 / 30; Threat
strikes 114 / 105 / 200, human sieges 91 / 34 / 105; the core held (hw30 lost Chicomoztoc by day 2000). c held the swarm at
25-30 hives from day 2000 to 2574 before it regrew. Pools at the end: Hegemony 1.2k / 3.2k / 8.4k standing (c built Military
Bases and starfortresses on its forward bases; yards 200 / 3,600 / 3,800 FP/mo), Persean 2.7-6.7k, Tri-Tachyon 0.3-1.1k,
Independent 0.5-3.2k - every pool out to the last hull, out > standing where a faction's bases died with fleets away.

**Stockpiles.** Swarm: fuel-bound days 600-1000 (first plant ~day 497, producing from ~740), supplies-bound 1000-1900
(stock 1-9k against 28-40k/mo spent; 53-85 sends held, last at 1886-2069), then nothing held: fuel hoarded 230-555k (10-28
months' cover), supplies about one month's spend (b 117k against 172k/mo at the end). Humans: never short of either - the
reserve starts at mobilisation (day 1535) and nothing spends it: 350k-1.1M fuel and 110-520k supplies a faction by day 3000.
All 476 / 437 / 493 "Expedition postponed" lines had both resources over the bill: hull-bound. "Hunting force waits" 815 /
889 / 320. The only resource bind: 75 / 26 / 54 "short of fuel to saturate" at a single base's own fuel.

**Builds.** Hive: fuel plants 11 / 10 / 7 in the shortage window (days 1164-1559), Heavy Industry for supplies 6 / 9 / 4
(1131-1836), spare refineries 18-22, and when fuel overshot it converted 6 / 6 / 3 fuel plants back (to Heavy Industry and
Bastions); neither shortage recurred. Humans: core worlds build only Waystations (26-27); forward bases one fixed sequence
(Patrol HQ +120 d, station +60, fuel plant / Heavy Industry +120 each, then Military Base, starfortress), fuel first 8 / 9 /
16 bases against Heavy Industry first 2 / 4 / 0; the fuel-to-Heavy-Industry swap never fired; most founded bases died within
~120 d (24 / 22 / 37 dismantled, 23 of c's by strikes). The wrong priority under the pool: fuel never binds, yards do.

**Fog.** First hive found 18-50 days after the first mobilisation, always from a same-faction sighting carried home in a
median 14-15 days; no cross-faction sharing (Mam: Hegemony day 1596, Persean 2964); "found" is per system, hence 88/91 by day
3000 on ~25-30 find lines. Tri-Tachyon in b and luddic_path in a stayed blind: hull-starved pools kept their parties home
(the scout gate). Swarm: 550-600 patrols (127-143 d out, 88-90% of stops empty), 1,060-1,270 scouting swarms; seen sieges
rallied within 30 d 11/37, 6/21, 17/41, "no rally (could stand against)" x65. Human parties 36-373 a faction, 5-11% fight.

For the user: hull scale (`hullPoolMult`, `fabFPPerShipUnit`, the forge invest rule - humans 1-8k pools and 0.2-3.8k/mo yards
against 50-65 forges); forward-base build order (Heavy Industry first, the swap keyed on hull debt); the reserve accrual that
buys nothing; scouts gated on hulls (exempt them like convoys?); guards holding hulls for good. Dumps: hw31c
`tools/warsim/validation/hw31c`, a and b when they finish.

## 32. hw32 - the faction stock plan and one banking rate, full runs (2026-10-06)

Three new games on 3b19fa78 (`ThreatFactionStock` driving `ThreatFrontlines.build`, `reserveSurplusMult` 1.0), to war
day 3752-3763, no exceptions. Against hw31 by run: bases founded 96 / 79 / 73 (79 / ~49 / 42); abandoned for no garrison
33 / 65 / 13 (64 / ? / 15) - a halved per base founded, c level, b worse (its Tri-Tachyon never built a yard, 645 FP lost on
a 270 pool, Hegemony's yards stayed at 800); struck 22 / 8 / 17. Heavy Industry built 43 / 23 / 41 (19 / - / 19), fuel
plants 38 / 19 / 39, Military Bases 23 / 9 / 33 (1 / 0 / 12); yards at the end Hegemony 2,900 / 800 / 5,800 FP/mo (200 /
3,600 / 3,800), Persean 2,700 / 1,300 / 1,700, Tri-Tachyon 2,100 / 0 / 2,100, Independent 3,700 / 1,300 / 2,700. The plan
line reads as meant (`hulls 0 free of 2175, 343 to rebuild at 400/mo (short)`); zero conversions fired - Heavy Industry
goes up before any fuel plant, so no surplus plant ever stands to be torn down, and the Patrol HQ path needs hulls in
surplus, never seen. Hegemony supplies banked 25 / 8 / 58 units at 1.0 (hw31a 16 at 1.5): forward-base Heavy Industry now
counts. Every pool 0 free at the end: hunts waiting 2,121 / 1,155 / 1,823, postponed 598 / 775 / 922 - production-bound
now, not rule-bound. Sieges 87 / 86 / 154, hives eradicated 30 / 14 / 36 (14 / 0 / 30). Swarm 153 / 165 / 155 hives,
267k / 378k / 206k FP, 18-45k FP/mo against 2-6k of yards a faction. Dumps: `tools/warsim/validation/hw32a-c`.

## 33. hw33 - yards build a navy, full runs (2026-10-06)

Three new games on 57dc3bb9 (`ThreatHulls.built`: yard output beyond losses adds to the standing hulls), the hw4 sector; a and b to war
day 3797 / 3762, c stopped at 2881 for the first run on a second sector (hw34). No exceptions. The first split result: hw33a the
humans win - the swarm peaks at 34 hives / 24k FP (d1805-2045), Hegemony hulls 6k -> 32k (d2405) -> 69k (d3005), hives 29 -> 4 -> 0
(last eradicated d3379); end navies 117k / 89k / 78k / 78k FP all free, yards still adding 500-1,400 a month, 460k-1.3M fuel and
356-748k supplies; all 47 bases dismantled, 29 for no hive in reach. hw33b the swarm wins on one world: it landed on Chicomoztoc
(Hegemony Orbital Works) at d1627 against 709 FP free (relief 303 of 4,266 owed), took it at the third landing d2481, and Hegemony
eradicated the hive at d2561 - its yards 1,400 -> 0, 6.5k lost on 5.8k, 0 free from d2405; its four forward bases queued Heavy
Industry and none could pay the 5,000 supplies (27k left, 7k/mo). Persean alone (24k, 10.7k free); swarm 40 hives d2405, 60 d3005,
128 d3725, 206k supplies/mo. hw33c to d2881 tracked a (31 -> 24 hives, Hegemony 28.8k / 16k free). Against hw32 (a / b / c):
hunting forces waiting on hulls 57 / 440 / 99 (1,155-2,121), postponed 26 / 251 / 56 (598-922), sieges sailed 164 / 241 / 153,
completed 82 / 75 / 64 (22-39), hives eradicated 44 / 40 / 35 (7-18), founded 41 / 162 / 55 (163-168); bases founded 47 / 91 / 56,
no garrison 2 / 36 / 10, struck 15 / 35 / 31; Heavy Industry 29 / 17 / 17, fuel plants 26 / 11 / 14. Supplies now bind the humans:
b and c end at 15-55k a faction. Dumps: `tools/warsim/validation/hw33a-c`, logs `ti-hw33*-keep.txt`.

## 34. hw34 - the second sector (AphelionDysnomia), two runs on the navy build (2026-10-06)

Two new games on 57dc3bb9 (a16eb264 docs) on `save_AphelionDysnomia_4103534775338436064`, the first sector other than hw4; the
swarm lands in the Ala system (Beszel, Labraxas, Strathcona, Blue), an edge system by the Persean League. hw34a to war day
3759: the opening strike at Cibola (persean, 31 ly, 135 days) on day 1407; all seven factions mobilise over the run (Church,
Path and Diktat too, Hegemony last); the swarm wins, 114 hives, 1.3M fuel / 550k supplies, 153 founded against 47 eradicated,
242 sieges sailed; human navies 9-20k FP a faction with 2-19k lost at the end, 93 bases founded and dismantled. The old ally
aid fired 115 times here (peacetime shortages exist in this sector) against 0 in hw31-33. hw34b never had a war: the bootstrap
wave to Blue stalled alive for ten years (facts, "Why did hw34b's swarm do nothing"), the hive had fuel 0 throughout, three
size-7 hives on 840k supplies and 76k FP banked, 0 strikes, and the game ran 190 days a minute. Logs `ti-hw34a/b-keep.txt`; dumps
kept in `tools/warsim/validation/hw34a-b`.

## 35. hw35 - trade convoys, holds and the wave fix, three runs on the second sector (2026-10-06)

Three new games on 8421ab1a on `save_AphelionDysnomia_4103534775338436064`, to war day 3699 (a, ended by hand) / 3789 / 3759, no
exceptions. The wave fix: every game's bootstrap wave to Blue stalled in the Ala system ("had not arrived in 330 days, in the
system"), was re-steered, stalled again and was moved to its orbit; every game had a war (hw34b had none). Hives at the end 91 /
0 / 48 (b: 32 at d2409, 11 at d2709, 0 by d3789), founded 118 / 47 / 112, eradicated 34 / 48 / 65; sieges sailed 162 / 110 / 311,
completed 69 / 68 / 113. Navies: a Persean 11.7k with 10.3k lost and yards 0, Tri-Tachyon 13k; b Persean 134k, Independent 150k,
Tri-Tachyon 71k, Church 53k all free; c Persean 45k (41k free), Tri-Tachyon 60k, Hegemony 25k. Supplies a faction at the end
19-39k / 32k-817k / 16-51k. Holds: 37 / 12 / 42 bases held supplies for the shortage's producer; Heavy Industry built 19 / 33 / 25,
fuel plants 17 / 33 / 15. Trade convoys 7 / 9 / 16, of which supplies 1 / 2 / 3: it sails across standings (Persean -> Tri-Tachyon
at Suspicious, Church -> Independent at Neutral) but almost only fuel, which everyone hoards (250k-2.9M) - no war faction reads
surplus in supplies (banking >= trailing demand and four months in stock) while the war runs. Bases founded-and-dismantled 68 / 14 /
69 (a: 40 no garrison; c: 47 struck), standing 24 / 45 / 27. Dumps `tools/warsim/validation/hw35a-c`, logs `ti-hw35*-keep.txt`.

## 36. hw36 - standing upkeep in supplies, both sides (2026-10-06)

Three games on b10e4345 (standing upkeep: a faction's free hulls and a hive's garrison pay their side's measured maintenance per FP x `standingUpkeepMult` 1 a month, `ThreatHulls.maintain` / `ThreatColonyManager.payGarrisonSupplies`; unpaid hulls lost) on `save_AphelionDysnomia_4103534775338436064`, to war day 3793 (a) / 3366 (b, ended by hand) / 3731 (c, ended by hand). No exceptions.

**hw36a had no war in 3,750 days.** The swarm's opening strike (8k FP, ~40k supplies for its trip) was never affordable: the garrison charge is paid first every day from the hive stock, and the garrison is grown from forge FP to the posture want whatever the supplies - so the swarm grew to 51 hives and 70k FP, built 43 forges to feed them (76.5k supplies made a month, 76.7k spent, stock 0-10k the whole game, demand 117k), held 30 sends, launched 0 strikes and never lost a swarm to unpaid supplies. Nobody mobilised. The charge took 100% of the swarm's supplies and shrank nothing.

**hw36b/c had wars** (b: 71 strikes, 96 human sieges, 20 of 43 hives destroyed, 22 left at 37k FP; c: 18 strikes, 51 sieges, 14 of 42 destroyed, 29 left at 49k FP). Humans paid their standing upkeep 90-100% (b: Persean 429k of 472k supplies over 57 months, Tri-Tachyon 298k of 330k, Independent 392k of 403k; c: 95-100%) and lost hulls where they could not (b: Persean 33k FP starved, Tri-Tachyon 22k, Church 12.5k, Independent 12k; c: Persean 9k) - their navies settled at 7-14k FP (10-13k built) against hw35's 17k+. The swarm lost 0 swarms in every game: its income refills the stock daily and the garrison is the first thing paid; it recycled 13-31 for FP as before. Trade convoys 17 (b) / 34 (c), holds 83 / 76, 14 / 5 Heavy Industries built; human supplies 15-61k a faction at the end.

**Read:** the charge binds the humans (fixed want: vanilla patrols + yards) and not the swarm (want on FP, fed first), so supplies bound the swarm's *action* instead of its navy - the opposite of the intent. The user's fix (4ac4340c, hw37): growth bound by the supplies surplus on both sides (`suppliesKeepSwarm`, `suppliesKeepFP`), unpaid upkeep booked as demand, a held strike's supplies shortfall booked like its fuel. Rate knob untouched. Dumps in `tools/warsim/validation/hw36a-c`.

## 37. hw37 - navies bound by supplies, both sides (2026-10-06)

Three games on 4ac4340c (hw36's charge plus: a hive grows no swarm and a faction's yards bank no hull their supplies surplus cannot keep; unpaid upkeep booked as demand; a held strike books its supplies shortfall) on `save_AphelionDysnomia_4103534775338436064`, to war day 3785 / 3775 / 3784. No exceptions. Every game had a war (first strike at Cibola in all three, Census 123 of 123 in each).

**The gates fire and both navies sit under the supplies line.** Garrison growth waited on supplies 423 / 218 / 342 times, yards sat idle 46 / 181 / 46; standing upkeep was paid 98-100% (b: Independent 750k of 765k supplies over 68 months, Church 661k of 669k, Persean 724k of 728k; a and c 100%) and the only starvation was b's 4-12k FP a faction. The swarm still grew to 47-57k FP in a and c (each new hive's first swarm is always built, and its forges' output grew with it: made 56-59k a month, spent the same, stock 0-6k all war), and lost swarms to unpaid supplies only once the human sieges took its producers (a: 87 swarms lost, c: 62, b: 0).

**The humans won all three.** a: 106 sieges, 32 of 48 hives eradicated, 17 left at 29k FP (from 39 at 47k); b: 84 sieges, 35 of 38, 3 left at 5k FP by war day ~2900, the Church and Path pressing Ala to the end; c: 88 sieges, 25 of 45, 22 left at 42k FP. Human navies 4-15k FP (Church 14k in b, Independent 15k in c), human supplies 15-51k a faction at the end, swarm supplies 0 with 650-840k fuel. Hunting forces waited on supplies 66-206 times a game; 0 / 20 / 5 trade convoys, 25 / 0 / 78 holds, 8-13 Heavy Industries built.

**Read:** the compounding race is gone - no side's navy outran its supplies, and the sector that split 1-1 in hw33 and went to the swarm's pre-war growth in hw36a now plays the same way three times. What decides it now is the war economy itself: the humans bank supplies on top of their upkeep and besiege; the swarm spends every supply it makes keeping what it has and sits at 0. The rate knob (`standingUpkeepMult`, 1 for both) and the swarm's supplies production are the user's levers. Dumps in `tools/warsim/validation/hw37a-c`.

## 38. hw38 - innate patrols, tangible actions: the cut-back (2026-10-07)

Three games on 5eeb5ff2 (vanilla's patrols uncharged both sides; only the navy a faction's yards built beyond the table pays standing upkeep; the hive's garrison charge and growth gate removed) on `save_AphelionDysnomia_4103534775338436064`, to war day 3777 / 3761 / 3777. No exceptions.

**Both sides fight.** Strikes 80 / 104 / 87 (hw37: 9-24), human sieges 216 / 224 / 242, hives founded 60 / 188 / 85, eradicated 37 / 36 / 70. The swarm's stock is off the floor (4-10k mid-war, b 278k at the end) and its fuel is spent (a 35k at the end from 295k; hw37 sat on 650-840k). Standing upkeep on the built navies was paid 90-100% everywhere; starvation 0.5-3.3k FP a faction. Human navies 2-15k FP, 4-7 factions mobilised a game (hw37: 2-4).

**Outcomes split 1-2.** a: the swarm peaked at 48 hives / 63k FP and was pushed back to 27 / 30k, four factions pressing at the end - open. b: the swarm snowballed - 165 hives, 198k FP, seven factions mobilised and four of their navies broken (Persean 4,495 FP lost of 4,516, yards gone; Independent, Church, Path at 0 free) - a swarm win. c: 70 of 85 hives eradicated, 18 left at 26k FP against six factions pressing - a human win.

**Read:** the hull-compounding race is gone and the war is decided by territory - hives founded against worlds besieged - with real offence on both sides. The one-evening charge on vanilla's figure (hw36-37) was the thing suppressing the swarm's strikes. Next: hw39 on the same build for sample size, then the first sector (hw4) to check the shape holds off the Ala landing. Dumps in `tools/warsim/validation/hw38a-c`.

## 39. hw39 - the cut-back, second batch for sample size (2026-10-07)

Three more games on 5eeb5ff2 on the second sector, to war day 3778 / 3793 / 3768. No exceptions. a: 114 strikes, 244 sieges, 101 founded / 60 eradicated - the swarm holds 46 hives at 60k FP with the Church, Persean and Path navies broken (0 free, 631-3,664 lost); swarm ahead. b: 40 strikes, 227 sieges, 84 / 61 - the swarm pushed from 40 hives to 11 and back to 23, five factions at 5-11k FP; open. c: 25 strikes, 129 sieges, 44 / 45 - the swarm eradicated outright (0 hives by ~war day 3400) with every faction's navy intact and home; human win.

**Six games on the cut-back (hw38-39): swarm 2 (38b won, 39a ahead), humans 2 (38c, 39c), open 2 (38a, 39b).** The sector that went 1-1 in hw33 on hull compounding, swarm-by-default in hw36 and 3-0 humans in hw37 now goes either way on the war fought. Standing upkeep on built navies paid 90-100% throughout, starvation 0.5-3k FP a faction; yards idle 50-220 times a game (a built navy waits on its supplies surplus). Dumps in `tools/warsim/validation/hw39a-c`. Next: the first sector (hw4).

## 40. hw40 - the cut-back on the first sector (2026-10-07)

Three games on 5eeb5ff2 on `save_AmaruDugas_2921423183749615243` (hw4), to war day 3758 / 3759 / 3755. No exceptions. **Swarm 3-0.** Strikes 99 / 109 / 122, human sieges 255 / 271 / 268, founded 129 / 115 / 162 against eradicated 25 / 40 / 54; the swarm ends at 104 / 80 / 117 hives, 218k / 155k / 240k FP, 0.66-1.39M supplies in stock (never a bind). Humans: 4-5 factions mobilised, standing upkeep paid 98-100% (Tri-Tachyon 427k of 437k in b), the navies lost in the field - by the end most factions sit at 0 free with 2-8k FP lost and yards at 100-900 FP/mo (Hegemony 100 in c, its yards gone); hunts waited 600-740 times ("5 bases pay for 219 FP, reported swarms need 1,029").

**Read:** sector-dependent. On the second sector the cut-back goes 2-2-2 (hw38-39); here the swarm runs away on spread - sieges disrupt a hive rather than remove it (razing disrupts only, 2026-10-01), foundings outrun eradications 3-4 to 1, each hive's forges add FP and supplies the swarm never needs. Not an economy question: the levers are the hive's founding pace and cost, what a human siege does to a hive, and human yard output - the user's call. Dumps in `tools/warsim/validation/hw40a-c`.

Addendum (hw40a's log): a hive is eradicated only by a ground front (25 "Hive Eradicated" notices, all fronts; sieges disrupt). 188 of 255 siege expeditions aborted with 0 ground actions - the daily sieges were beaten or called off by the garrisons they met ("Daily siege of Coatl: 825 -> 261 FP, beaten"; "Alpha Laphirial II called off: 2,470 FP against 1,627 + 259 of its hunts"), and the council's plays reported "its siege could not be paid after all" 313 times across three factions. The human bind on this sector is hulls in the field against 100 hives' innate garrisons, not supplies.

## 41. hw41 - the first sector again (2026-10-07)

Three more games on 5eeb5ff2 on the first sector, to war day 3757 / 3759 / 3771. No exceptions. **Swarm 3-0 again - six of six on this sector.** Strikes 122 / 115 / 114, human sieges 322 / 281 / 329, founded 112 / 167 / 144 against eradicated 51 / 54 / 86; the swarm ends at 69 / 122 / 61 hives, 107k / 174k / 80k FP, 0.38-0.68M supplies. Humans 4-6 factions, navies 1-11k FP with most at 0-700 free and 0.4-7.7k lost (Hegemony 7,709 lost of 7,583 in a, yards 200/mo). c was the closest: 86 eradicated, the swarm down to 61 hives, Hegemony intact at 9.7k FP.

**Twelve games on the cut-back:** second sector 2-2-2, first sector swarm 6-0. The economy is the same in both; what differs is the sector - where the swarm lands, how many hives it can seed before the first strike, how many factions border it - and on the first sector spread outruns eradication every time (hives fall only to ground fronts; the daily sieges are beaten by innate garrisons, `hw40` addendum). The levers are design, not knobs: the hive's founding pace, what a siege does to a hive, human yard output. Dumps in `tools/warsim/validation/hw41a-c`.

## 42. hw42-hw47 - the offensive (2026-10-07)

The user, on hearing the swarm launched one strike a month at the closest payable target: "Christ so we have no grand strategy layer at all ... they should go through periods where they are saving and then do a multi pronged attack on all known systems ... if they are losing ... focus on nearby bases only ... It depends on their resources vs the known resources of their enemy." Built as `ThreatOffensive` (`strikes-staged.md` 2) and iterated through six batches on the second sector (`save_AphelionDysnomia`), each abandoned at the first fault:

- **hw42** (7792a9c8 + arrival timing 03baaaf3): the opening came at war day 1772-1913 as two 8,000 prongs - and the held prong could not sail on its day: each prong had been priced for fuel on its own, and the first one's 30-ly passage took the whole stock (~100k). Fixed 13ed59c8: the campaign sums fuel and supplies away, a held prong's fuel is set aside with its bill.
- **hw43**: hw43c did the thing - after its opening it saved two months and launched a 9-prong campaign (one now, eight to follow, "arriving together in ~98 days"), every prong sailing on its day. hw43a/b had no war by day 1800: with no fuel in stock every prong priced as none inside `stagedPlan`, so the campaign saw "0 targets" and never saved for fuel. Fixed f25156ae: pricing skips the live gates, the fuel it saves for is booked as demand.
- **hw44** abandoned at m3 for the sizing change (9a64880a): a prong is priced for the defence seen plus the faction's navy seen elsewhere shared among the campaign's prongs at it, times a learned answer ratio.
- **hw45**: 21 targets known, 34k in the fund, "nothing the fund pays by the deadline" - the hives on this sector bank 0 supplies (all of +21k/mo spent on growth, structures and the navy charge), so no prong passed the supplies-away rule; and hw45b read "losing" from an exchange lost before any war, and with no target within 10 ly could never open. hw45a opened just before the kill: one 12,014 FP strike at Chicomoztoc sized for 8,194 expected (the Hegemony's whole known navy on the one prong). Fixed 445bb134: supplies a budget, losing needs a war and falls back to all known when nothing is near.
- **hw46**: three games at "launch in 0 month(s)" to day 3000 - the supplies budget counted the spare flow to the deadline as if banked, and the hive banks none of it. Fixed daa6bdd7: the budget is what `canSustain` allows (free stock plus the spare flow over the trip), the first prong left out is booked as demand, and a prong's price in the ranking includes the supplies its trip burns.
- **hw47** (daa6bdd7) ran to the end, war day 3765 / 3794 / 3791, no exceptions. **Humans 3-0: the swarm extinct in a and c, 10 hives in b.** Campaigns 7 / 3 / 3, strikes 23 / 8 / 12, held prongs sailed 0 / 1 / 2 (one dropped, target gone); human sieges 116 / 68 / 100, eradicated 19 / 14 / 24 of 18-23 founded. Openings: 8,430 FP at Chicomoztoc for 6,658 expected (a), 8,137 (b, at day ~2650 - it waited on supplies), 10,238 for 7,334 expected (c); each lost (off-screen: 10,000 vs 2,301 defending, half the strike lost), the exchange flipped the stance to losing, and the follow-ups were 1-3 prongs of 1-7k at the Luddic worlds and nearby bases. The swarm held 20-31k FP of fleets and **0 supplies the whole run** (+11-26k/mo made, all spent); the humans' built navies reached 22-26k FP (Hegemony, yards 1,300-1,400/mo, 628k supplies of standing upkeep paid in full). The learned answer ratio never reported (23 strikes ended, no `noteMet`): the report read the target back from vanilla's `allowedTargets` at the end; now from what was captured at launch, with a log when it skips (untested).

**Read:** the offensive works as a mechanism - saving, multi-prong, arriving together, sized for the expected answer - and on this sector it is supplies-sized: a 36k FP campaign at 40 ly needs ~160k supplies away, the spare flow keeps 8-15k FP away at a time, and the swarm pays the same supplies to keep a 20-30k FP navy at home (the navy charge). The lever is the user's: draw the prongs from the spare garrisons (`strikeStagedGarrisons`), hold less (want at the patrol table + launch stock), or accept one strike at a time here. A single lost opening reads as "losing" (8k lost, 0 killed), so the swarm turns cautious after its first blow - whether losing should mean hives falling is a one-line call in `ThreatStance.losing`.

## 43. hw48-hw49 - the spare garrison in the prongs, losing by degree (2026-10-07)

The user's two instructions of the handover (`strikes-staged.md` 3-4), built as 8fe40060; the user confirmed the losing shape ("yes proceed with tests"). Second sector, against hw47's humans 3-0.

- **hw48** (8fe40060) stopped at war day 2486 / 2993 / 2308 (m75-89) for five faults. What worked: openings of 24k FP with 17k of spare swarms (a, b) and 13.8k with 6.9k (c), campaigns of 3, 6 and 8 prongs, the losing pressure moving by degree (0.12-0.67, no hive fallen in a and c; b 7 of a 24-hive peak). State at the stop: a 22 hives 17.6k FP, b 17 hives 4.5k FP (14 eradicated), c 20 hives 27.9k FP; the fund unspent at 16-33k (+0.8-1.1k/mo) - the spare pays most, fuel and supplies bind. The faults: (1) 4-7 held prongs "cannot sail today" - the spare was shared in rank order but each muster takes the first fleets of a system's walk on its day, farthest first, so a held prong met a bigger fleet than it was priced for (1,954-7,390 FP against 674-1,349) and its set-aside fuel did not pay it; (2) launches of 0 strikes logged as launched - the campaign's pricing floors the spare flow at 0, `canSustain` at launch read it negative and refused a trip that burned nothing new; (3) the spare's supplies credit counted the navy charge as paid while it starved (68-88 swarms lost to it; 11-38 "owes supplies for its fleets away" against hw47a's 17 in a whole run); (4) the answer ratio still never learned - 28 strikes "ended with no read": off-screen strikes land through the abstract siege and never stand in the system as fleets, and only `autoresolve` sampled them; (5) the status file: a `tail -F` on `sbs-status.txt` holds it locked and every status line of the batch fails (`testing-harness.md`). Fixed: the spare is shared in sail order (farthest first) in the final pricing; a trip with no new burn is always sustainable; the credit is scaled by last month's paid share of the navy charge (`ThreatColonyManager.navyPaidShare`); an off-screen strike samples from its route's place (`ThreatStrikeFGI.sampleMet`); "none of N planned prong(s) could sail today" keeps the campaign.
- **hw49** (e579f186) ran to the end, war day 3760 / 3769 / 3800. **Humans 2-1 by eradication**: a 23 hives 17.0k FP (1 eradicated of 23 founded, no forward base founded against it), b extinct (28 of 24+ founded), c 12 hives 11.8k FP (16 of 22). Against hw47 (3-0, two extinctions) one game more survives and the swarm's own score moves little: founded 23 / 24 / 22 (hw47 18 / 21 / 23). Launches 12 / 9 / 11 of 1-11 prongs (a: 33k FP with 23k of spare swarms, 14k with 9k; b: 14k with 9k; c: 10k, 9k, 7k), held prongs sailed 7 / 9 / 4, "cannot sail today" 7 / 5 / 10 - every one "the spare supplies do not keep N FP away" (two on fuel in c). The fund still piles up (43k / 37k / 30k at +0.5-1.1k/mo): the spare pays the prongs, supplies gate the launches. Swarms lost to the unpaid navy charge 8.8k / 15.8k / 14.4k FP (hw47 10.4k / 26.0k / 14.9k). Losing pressure ran 0.1-0.96, exchange-driven in a and c with no hive fallen (a ended at 0.96 with 15.2k lost beyond sunk of 15.8k made) - the confirmed shape, `losingExchangeShare` the user's knob. Two faults found: (1) the met read never happened - not the route's place (hw48's fix) but the sentinel: `metSampleDay = -1` for "not yet" when the calendar's day is -642,000 (`facts.md` "Why is 0 a bad never"), so every strike of every batch since the answer ratio was built reported "no read" (18 / 38 / 35 here) and the ratio never left 1; a flag since. (2) The held prongs' supplies: the spare's credit for garrison swarms away was given at launch only; the next monthly feed counted the strike away at its whole burn (`Reach: spare -1562 supplies/mo` the month after a 26k campaign launched) and the held prongs were refused on their day. Fixed for hw50: the feed takes back the navy charge the garrison swarms away no longer pay (`ThreatReach.navyShedPerMonth`), and held prongs reserve their supplies a month in `ThreatReach.spare` (the schedule's 9th field, `ThreatOffensive.heldSuppliesPerMonth`). Logs kept as `ti-hw49*-keep.txt`.
- **hw50** (20a1568a, the Fable review's fixes) ran to the end, war day 3783 / 3770 / 3784. **The swarm survives everywhere**: a 17 hives 37.5k FP (34 founded, 18 eradicated), b 31 hives 49.5k FP (42 / 15), c 31 hives 39.7k FP (48 / 21) - against hw49's 23 / 0 / 12 and hw47's 0 / 10 / 0. The humans' forward bases founded 48 / 28 / 79, lost 32 / 8 / 39. What changed it: the navy charge in the feed's spare - swarms lost to it 77 / 0 / 0 FP (hw49 8.8k / 15.8k / 14.4k) - and the met read: 38 / 21 / 54 strikes reported what they met, none "no read", the answer ratio learned to 1.51x (a, independent) and 2.01x (c, persean). The deadline counts down now (saving lines read "deadline in 10 ... 0"); no campaign launched *at* it yet - the fund paid each before. Launches 10 / 5 / 14, held prongs sailed 7 / 1 / 11, refused 12 / 6 / 14, all on supplies. Traced in c: a 9-prong campaign from one staging system, eight held for 2-10 days; in those days `redistributeGarrisons` sent eight Defense Swarms out of the system (`Reinforcement: Gilead -> Beszel`, 7 remaining to 1) and the upkeep recycle scrapped one more, so every held prong re-planned bigger from the fund and was refused on the spare (-523/mo). The earmarks were honoured by `stagedSpares` alone. Fixed for hw51: a system with an earmark donates no garrison (`redistributeByPressure`, `pickDonor`) and recycles none for upkeep (`recycleForUpkeep`) until its prongs sail. Losing pressure ended at 0.02-0.11 (one hive fallen, exchange far below fabrication). Logs kept as `ti-hw50*-keep.txt`.
- **hw51** (16de1695, earmarks honoured by sends and the recycle) ran to the end, war day 3810 / 3790 / 3784. **Humans 1-2**: a 6 hives 6.8k FP (35 founded, 33 eradicated - the swarm shrinking from a 22-hive peak, losing pressure 0.34-0.75 read right for once), b 35 hives 48.9k FP (61 / 30), c 23 hives 46.3k FP (40 / 21). The humans' forward bases founded 48 / 82 / 69, lost 93 / 47 / 30. Launches 7 / 17 / 11, met reads 38 / 69 / 51 (none "no read"), no navy starvation. Held prongs sailed 3 / 13 / 5, refused 0 / 9 / 19 - still on supplies, with the earmarked fleets now in place: in c a 10-prong campaign (12.5k FP, 12.7k of it spare swarms) launched with the spare at -92 a month and the stock paying; by the held prongs' days (2-15 later) the spare read -1,086 with 21 sends in flight refilling the emptied staging systems and the first prong away, and the stock below the founding kit, so eight of nine were refused ("the spare supplies do not keep 651 FP away 138 days" - the 25% of a spare swarm's burn its home charge does not credit). The flow hold (`heldSuppliesPerMonth` in `ThreatReach.spare`) protected nothing: `canSustain` lets any trip short of flow draw the stock. Fixed for hw52: a held prong's trip supplies leave the stock at launch and return on its day, as its fuel does (`ThreatOffensive.heldSupplies`, schedule field 10); the flow hold is gone from `spare`. Also for hw52: hulls move like any good (`player-aid.md` 4-5) - the humans' shortage in hw50 was hulls, not provisions. Logs kept as `ti-hw51*-keep.txt`.
- **hw52** (cd61450d, prepaid trips and hull aid) stopped at m75 (war day 2444 / 2163 / 2319) for two faults. Held prongs sailed 1 / 3 / 9, refused 8 / 0 / 3 - in a, a 10-prong campaign (9.8k FP, 9.6k of it spare swarms) launched on day 2195 and eight of nine held prongs were refused on their days, "the spare supplies do not keep 648 FP away 149 days", with the trip supplies back in the stock: `poll` returned them and `launchStrike` gated the whole trip again, so each prong alone was charged the flow the campaign as a set had made negative (-283 a month x five months) against a stock under the founding kit. Fixed for hw53: the day's gate charges only what the plan burns beyond the prepaid trip (`ThreatReach.setPrepaid`, read by `canSustain`). Hull aid never showed: every allied convoy's load is 5-long now and `ThreatConvoys.sailed` indexed the escort's burn (fuel, supplies) by the load's index - `ArrayIndexOutOfBoundsException` in b and c on the first allied convoy, so no hull request, convoy or landing can be read from this batch. Fixed (the burn is read for fuel and supplies only). The swarm stood at 25 / 29 / 30 hives when stopped. Logs kept as `ti-hw52*-keep.txt`.
- **hw53** (edc69a0a, the day's gate charging only the burn beyond the prepaid trip, the convoy index fix) stopped at m65-80 (war day 2474 / 1950 / 2439) by the new watcher (`watch.sh`, 3-minute polls) on its first refusal, read, and stopped for good once the cause was clear. Allied convoys sail clean again (4 / 6 / 2, no exceptions); no hull request or hull convoy yet at m65-80 (the humans had not lost hulls they could not rebuild). Held prongs sailed 3 / 4 / 2, refused 1 / 2 / 0 - in b a 6-prong campaign from Hadon Veleset: four sailed, Gilead (priced 1,136 FP, 96 from the fund, 999 expected) planned 1,468 FP on its day and Athulf (priced 565) 995, both refused on the burn beyond the prepaid trip against a stock at the founding kit. The earmark is a count of fleets a system, so a held prong finds on its day the first fleets left in the walk, not the fleets it was priced on - bigger here. Fixed for hw54: a held prong's plan is capped at the size it was priced at (`IncursionManager.setPricedFP`, schedule field 11) and not gated on supplies again (`ThreatReach.setPrepaid` read by `canSustain`): the campaign paid for that size and that trip. The refusal line now prints its figures (`ThreatReach.sustainNote`: spare swarms, new burn, prepaid, flow, free stock). Swarm at 28 / 25 / 20 hives when stopped. Logs kept as `ti-hw53*-keep.txt`.
- **hw54** (the priced-size cap, not gated again) stopped at m72-91 (war day 2172 / 2359 / 2743) by the watcher's balance signals. The cap holds: a launched 4 campaigns, 5 held prongs sailed, 0 refused. b and c launched nothing until day ~2300 / ~2700: "nothing the fund pays by the deadline - 21 targets, fund 36k" 30 / 50 / 47 times, with 7.6-8.5k FP of spare swarms idle - the pricing's two supplies checks had no floor for a prong burning nothing new, so with the spare negative (b: -2.7k a month, sustenance 19.5k + navy charge 12k over a 35-40k output) a campaign needing 0 supplies was refused; `canSustain` has had that floor since hw48. Fixed for hw55. The balance behind it, the user's to weigh: the swarm's supplies stock peaks at 45-75k with 4-7 hives and falls to ~0 as it founds 17-24 (hw53 the same), and from then on the Reach spare is negative - the navy charge alone is 12k of a 35-40k output. c's one refusal, with the new figures: a 3-prong campaign of 25k FP, all spare swarms; on the third prong's day "0 FP of spare swarms, new burn 5794/mo = 22330 for the trip, prepaid 0, flow -6669/mo, free stock 0" - its earmarked fleets were not there, and it re-planned 8.1k FP from the fund. Logs kept as `ti-hw54*-keep.txt`. (hw55 was started on the pricing fix alone and stopped minutes in, once the refusal's figures had shown the earmark fault; no record.) Fixed for hw56: a held prong's own earmarked fleets are offered to it on its day whatever its systems' reserves read (`IncursionManager.setLaunchingEarmark`, read by `stagedSpares`) - `ownAvailableForLaunch` read the colonies that gave the earlier prongs their swarms as "regrowing" and offered the third prong none.
- **hw56** (the launching earmark) flagged by the watcher at m20 (`broke`, all three at war ~1750-1830: the known supplies curve, fund ~20k, stock 29 / 1,461 / 2,325 against 21-24k a month) and at m24 (`ref`), then left to war 2728 / 2592 / 3019 for the record and stopped. Held prongs: a 0 sailed / 12 refused, b 5 / 7, c 8 / 10 - every refusal "0 FP of spare swarms ... prepaid 0, free stock 0" on a prong priced from spare swarms (a's first: 683 FP planned from the fund for a 269-FP prong of 2 earmarked fleets). The launching earmark forced the COUNT offered but not the walk behind it: `musterPool` gated each colony of the system on `ownAvailableForLaunch` too, so every colony that had given the pass's strikes a swarm read "regrowing", gave nothing, and the walk fell back on the staging colony's own garrison; a system whose staging gates (forge, fuel, nexus) had closed since the pass was skipped outright. Fixed for hw57: the earmark's muster takes live fleets from every colony of the system (`IncursionManager.launchingEarmarkCovers`, read by `musterPool` for peek and consume alike), the staging pick is ungated for it, and each earmarked system logs "Earmark at X: N fleet(s) set aside, M found (FP; available, earmarked by others, live)". The pricing floor works: a saved for a 323-FP prong with 8,079 FP of spare swarms and 0 supplies under a negative flow and launched it; b read "nothing the fund pays by the deadline" at 21.7k FP with 20 targets for a while (to read in hw57 with the Earmark lines). Outcomes: a 9 campaigns / 12 strikes, 20 hives, forward bases 35 founded / 3 lost, fund 52k; b 12 / 24, 20 hives, 25 / 8, fund 52k; c 11 / 23, the swarm fell from a 23-hive peak to 2 hives by war 3019 (31 razed/decivilised lines) with 44k in the fund - the humans' first win on this sector; the watcher's `collapse` would have fired had it still been running. Hull aid: no hull convoy in 2,600-3,000 war days, and no case for one - the only faction short of hulls was Luddic Path in c (1,243 FP lost, no yards, 0 free), hostile to every would-be donor; the yard factions rebuilt their losses within the month (Persean League 3,959 built and 6,699 free, Independent 7,788 built and 6,258 free at c's end) and were never short. Exceptions 0. Logs `ti-hw56*.txt`.
- **hw57a** (the earmark's muster ungated; the first run from the pre-war checkpoint `ck1`, one game at a time - testing-harness.md) stopped at war 2077 by the watcher's `ref` at m7: held prongs 4 sailed / 8 refused, still "0 FP of spare swarms". The new Earmark line settled it: "Earmark at Labraxas: 2 fleet(s) set aside, 13 found (2930 FP; 19 available, 6 earmarked by others)" two lines above a refusal - the fleets were found and offered, and `stagedPlan`'s per-fleet `canSustain` refused the FIRST of them: a prong of spare swarms alone prepays 0 supplies (its trip burns nothing new as a whole), `canSustain` skipped its gate only for a prepaid amount above 0, and the first fleet's re-embodied estimate a few FP over its own fleet points is a "new burn" against a negative flow. The plan then built one fleet from the fund (620 FP for a 1,215-FP prong) and was refused for its supplies. Fixed for hw58: the prepaid MARK skips the gate whatever the amount (`ThreatReach.setPrepaid` / `clearPrepaid`, `prepaidSet`), and the pass's prongs sailing now launch under the same mark and the priced-size cap as the held ones (the campaign's supplies gate stands for its prongs). Exceptions 0; 16 hives, forward bases 14 founded / 1 lost. Log `ti-hw57a-keep.txt`.
- **hw58** (the prepaid mark; from the checkpoint `ck1`, one game at a time, ~25 min a game to war day 3800) - the first batch where every held prong sailed: a 6 sailed / 0 refused, b 6 / 0, c 8 / 0 (campaigns 16 / 10 / 11, strikes 71 / 51 / 86, of them relief strikes for the swarm's own fronts 49 / 35 / 66). Exceptions 0. Hull aid works: 9 / 8 / 8 convoys sailed and landed (Hegemony to Luddic Church from Chicomoztoc; Tri-Tachyon to Hegemony, Persean League and Independent from Culann; the ledgers read "losses rebuilt"). Outcomes at war ~3800: a 20 hives at peak -> 11, forward bases 66 founded / 28 lost, fund 1.9k; b 16 -> 7, 56 / 27, "nothing the fund pays" at 15.7k with 135k supplies banked; c 24 hives at its peak at the end, 60 / 30, fund 47k hoarded since war 2952. Against hw56 (prongs refused) at war 2700: hives 18 / 12 / 18 vs 19 / 20; human sieges on the hive 906 / 2,104 / 469 vs 762 / 504; garrison held at the end 6.9k of 19.1k wanted (a), 6.2k of 14.8k (b) vs hw56a's 19.3k of 25.4k; 33 of a's 68 strike ledgers ended "no hive left" (the hive that sent them fell meanwhile); strikes razed nothing, forward bases fall at half the rate they are founded. The swarm trades its defence for strikes at cheap bases and loses the exchange (-17k to -33k FP a year). Where the swarms came from: the staging is the hive system nearest the target, the spare gathered nearest the staging first, each world to its reserve and nothing while regrowing - Labraxas gave 49 fleets in 22 musters, Strathcona 46 in 22 (left with 2), Acorn 30 (2), Kharon 15 (1), while Yesod in the rear gave 1 and kept 11 -> the user's decision (facts.md Decisions, "Where a strike takes its swarms"), built for hw59. c's hoard: "nothing the fund pays by the deadline" with 44-47k FP and 15-28 known targets - the campaign loop drops prongs from the least valuable end until the set is affordable, so a top-valued prong no fuel budget pays (Mairaath, defence 6,722; relief strikes of 12-19k FP "the fuel stock does not pay the passage") empties the campaign; flagged to the user, not changed. Humans' pools: 207 / 221 / 272 STARVE lines, mostly Sindrian Diktat and Hegemony saturation plays the pools cannot pay. Logs `ti-hw58*-keep.txt`.
- **hw59** (the weighted gather, 159b741e; three games at once from `ck1`, ~35 min to war day 3700-3800): the gather works as built - tier 1 (above want) gave 4 fleets at the opening, then tier 2 stripped the top-scored colonies to zero one after another (New Pender 14/14, Acorn 8/8, Labraxas 7/7, Beszel 7/7, Strathcona 4/6) where hw58a's rule took 1-6 from ten systems; over the runs 101/187, 151/280 and 111/204 musters took a colony to its last fleet. Every held prong sailed (7/12/3, 0 refused), 13/17/12 campaigns of 300-5,700 FP after the 8k opener, spread over four factions. The swarm ended worse than hw58: hives 6 (peak 19) / 13 (22) / 6 (19) against 11 / 7 / 24; held 9.9k of 11.4k, 7.4k of 16.1k, 10.0k of 6.4k wanted. The user, on my offer of a tier-2 round-robin: "you always suggest a knob to turn, but you never come up with strategic ideas" - then "yes lets build two suggested to start": defence in depth (`ThreatPosture.exposure`) and defeat in detail (`ThreatOffensive.chooseFocus`), facts.md Decisions; the pre-war phase changes, so `ck2` replaces `ck1` and hw60 is their first run.
- **hw60** (exposure, focus, the front and the corridor, a6e1ad20; three games from `ck2`, 60 min: a reached war day 3332 only, b and c 4490-4500): the sector turned over. Hives 61 / 102 / 99 at the end of peaks 61 / 106 / 101 against hw59's 6 / 13 / 6 - the pre-war exposure of 0 banked every garrison into foundings (38-41 hives at the war's opening against ~20). Humans: forward bases 35/11, 74/62, 98/58 founded/lost, STARVE lines 82 / 757 / 590, no exceptions. The focus works (hegemony -> persean -> luddic_church -> independent -> tritachyon -> hegemony in b, each left "broken, answered 0.18-0.3x" or "nothing known left"), every held prong sailed (9 / 10 / 39, 0 refused), nothing-pays 22 / 47 / 32 (the loop fix fb78435b was not in the jar). Three findings, all three changed for hw61 (the overnight brief: premises, not knobs): (1) **supplies bind everything** - c made 197k a month and spent 207k (colony sustenance 87k, navy upkeep 8k, the rest fleets away, builds, foundings) with the stock at 0-7k while 2.5M fuel (70-130 months of demand) and 294k FP sat idle; 176 seedings held on supplies, 20 of 29 campaign saving lines "not yet kept", 72 "waiting build" turns and two forge conversions in 77 months (one a month, and never 5k in stock) -> the shortage's answer is paid first (`ThreatFuel.reserved`, the humans' yards-first rule) and `convertSurplus` converts as many plants a turn as the surplus spares; (2) **strikes sized double** - met 0.41-0.61 of sized over 240 strikes, the ratio floored at 1 -> `responseRatio` learns both ways, the prong never under the defence seen; (3) **a colony with reinforcements inbound was stripped to zero** (Chlorr, 430 FP inbound to its system, offered its whole station as "above its want", eradicated weeks later; 24 of b's 41 falls followed a strip, a 1/1, c 2/10) -> tier 1 measures the station alone. Landings: b 66 landings, 21 overrun, 23 Threat ground victories over 23 worlds, 41 human; c 39 / 8 / 14 / 10. Patrols 228-1,222 swarm sorties. Logs `ti-hw60*-keep.txt`.
- **hw61** (the forge reserve, conversions as the surplus spares, the ratio both ways, the station-only tier 1, the campaign-loop drop; ca0aec6f; three games from `ck2`, all to war day ~4495): hives 87 / 89 / 80 at the end of peaks 87 / 91 / 85, eradicated 55 / 17 / 51 of which after a strip 9 / 0 / 2 (hw60b 24 of 41) - the station-only room holds. The ratio learns (0.43-0.90x at the end), strikes met 0.54-0.74 of sized (hw60 0.41-0.61), mean strike 1,100-1,520 FP. Every held prong sailed (20 / 47 / 17, 0 refused). Humans lost 84 / 68 / 115 forward bases of 81 / 100 / 95 founded, STARVE 324-620. Forges: 18 / 52 / 21 built (hw60c 40 over its run) and 4 / 4 / 8 conversions - the surplus test holds the rest back, rightly: c spent 89k fuel a month against 61k made. Supplies still bind: b made 205k and spent 215k with 807 in stock, seedings held 138 / 270 / 112. **Two of the batch's own changes misfired and one older one surfaced**, all three fixed for hw62: (1) the reserve starved the standing navy - b lost 275 swarms (28,432 FP) to unpaid navy upkeep (hw60: 0) because `payNavySupplies` and `paySupplies` drew on the free stock; commitments pay from the whole stock now, the reserve bites sustenance, growth, foundings and new trips; (2) the fund hoarded again - 219k / 293k / 241k FP at the end, "nothing the fund pays" 55 / 36 / 51 times: `chooseFocus` held hegemony on fund and fuel alone while every prong at it was too big to feed (the supplies-away gate), so the campaign loop emptied; the focus now needs a prong the means - supplies included - pay, and the empty-campaign line names the best prong and what kept it out; (3) no hull convoy sailed in hw60 or hw61a/b (c: 8) because `hullsSurplus` asked the donor for no unrebuilt losses at all. Landings a 42 -> 9 overrun, 15 Threat ground victories / 55 human; b 48 / 15 / 13 / 17; c 52 / 22 / 15 / 51. Exceptions 0. Logs `ti-hw61*-keep.txt`.
- **hw62** (the reserve exempts commitments, the focus gated on supplies away, the hull-aid donor test; d7dd9679; three games from `ck2`, a and c to war day ~4490, b to 3811 - the slow one at 27 days a minute): hives 48 / 66 / 75 of peaks 76 / 81 / 80; eradicated 75 / 35 / 32, after a strip 6 / 3 / 4; navy losses to unpaid upkeep 0 / 0 / 0 (fix 1 holds); hull convoys 1 / 1 / 2 (fix 3: the first since hw58a, few - the second gate, below); strikes 130 / 82 / 85 at 628 / 830 / 1,152 FP mean, met 1.06 / 0.97 / 0.91 of sized. The fund never spent: 38k -> 172k / 168k / 230k FP month by month in every game, "nothing the means pay" 65 / 38 / 60 times, the new line naming the binder each time - "the best prong, Zeta Toyol I Forward Base (553 FP), is out on the supplies away: 78 for 56 FP over 57 days, -2282 kept (0 free, -1091/mo spare)". The supplies spare sits at zero by construction: hw62a's 89k a month went to fleets away 22.5k, the navy charge 22.9k, sustenance 31k, and the feed keeps sustenance/0.7 for expansion (~13k) while seedings took 5k each (173 / 116 / 110 a game); a lost 29 hives to Hegemony, Tri-Tachyon and Luddic Church fronts (22 / 15 / 15 eradications) with 141k FP banked. Human yards 0-1,300 FP/mo at the end. -> hw63: THE CHEST (`ThreatStance.chestFull`: a fund at a horizon's saving with a known target feeds the fleets before expansion, founds nothing without a surplus, presses when not losing) and hull convoys by the unit (`pickAllyDonor`'s 30-unit hold minimum never met; hw62b Tri-Tachyon 25 spare), `aidHulls` logging each helper's gate. 54db5cdc.
- **hw63** (THE CHEST and hull convoys by the unit, 54db5cdc, jar 01:52 - the chest still gated on a weak target, e4ed546b's known-world gate is hw64's; three games from `ck2`, 60 min, war days 4355 / 4486 / 4152; the first launch at 01:52 was discarded - it loaded while hw62's cleanup restored the user's settings and ran 918 days unlogged, `facts.md`): hives 88 / 64 / 44 of peaks 88 / 64 / 45 (hw62: 48 / 66 / 75 of 76 / 81 / 80); eradicated 0 / 4 / 8 (hw62: 75 / 35 / 32), none after a strip of 41 / 39 / 30; campaigns 48 / 22 / 17 (hw62: 15 / 11 / 16); the fund cycles instead of climbing - a 38k -> 40k -> 34k, b 38-89k, c 28-78k, chest full/spent 9/8, 4/4, 2/2 (hw62: 172k / 168k / 230k never spent); "nothing the means pay" 12 / 30 / 8 (hw62: 65 / 38 / 60); strikes met 0.41 / 0.50 / 0.49 of sized (the humans answer with half); navy losses to unpaid upkeep 0 / 0 / 450 FP (14 swarms of 7-30 FP in c, the stock at zero under the full chest; hw61b 28k); hull convoys 13 / 71 / 80 (hw62: 1 / 1 / 2), the no-hulls line's gates mostly "no port in reach with a unit" and "hostile"; seedings held 476 / 177 / 120 (foundings wait while the chest is full). Humans: forward bases 49 / 111 / 145 founded, 45 / 126 / 132 lost; yards 0-500 FP/mo at the end; 313-432 unpaid plays. a is won outright by war day ~4300: 0 known targets, 700k supplies and 237k FP banked, 262k supplies made a month off 61 forge builds. Vanilla's academy fleet NPE twice in a (no source market left). The chest does what it was built for; the sector swings to the swarm in all three - the levers (founding pace, the humans' yards) are the user's. d4942bb2.
- **hw64** (the chest on any known world, e4ed546b, jar 03:17; three games from `ck2`, 60 min, all to war day ~4500 at 48 days a minute): hives peaks 74 / 91 / 40; eradicated 3 / 3 / 11 (hw62: 75 / 35 / 32), none after a strip; campaigns 23 / 49 / 23, "nothing the means pay" 31 / 9 / 23; the fund cycles in a and b (20-79k, 38-104k; chest full/spent 3/2, 2/1) and climbs to 140k in c under a chest full once and never spent - c's supplies spare binds (made 99.7k, spent 98.5k a month, strikes met 0.65 of sized); navy losses 0 / 0 / 0; hull convoys 83 / 47 / 52; seedings held 157 / 248 / 164. Humans: bases founded 136 / 61 / 109, lost to strikes 64 / 47 / 70; yards 0-1,700 FP/mo at the end. Confirms hw63's shape with the known-world gate. -> hw65: bases bound by hulls (a46ad657). dcc1b6cf.
- **hw65** (bases bound by hulls, a46ad657, jar 04:17; three games from `ck2`, 60 min, war days 4502 / 4514 / 4492): hives peaks 80 / 56 / 49; eradicated 0 / 8 / 4, none after a strip; campaigns 56 / 35 / 35, "nothing the means pay" 6 / 9 / 14; the fund 38k -> 322k in a (won outright by the end: nothing known left to strike, 630k supplies banked), 38-132k in b, 38-90k in c, the chest full once each and never spent (every strike pays from the month, as hw64c); hull convoys 19 / 29 / 100; seedings held 616 / 143 / 267; navy losses 0 / 0 / 0; no exceptions. Humans: bases founded 3 / 29 / 84 (hw64: 136 / 61 / 109), lost to strikes 3 / 18 / 40 (64 / 47 / 70), foundings held for hulls 84 / 150 / 167 - the shape holds - yet every faction still ends at 0 free hulls with yards at 0-700 FP/mo. The hulls' drain found: relief fed in piecemeal. `sendRelief` sails whatever the base can pay each ground-front poll - 4-10 FP once the pool is at 0 free - at armies of 1-6k FP: 1,881 / 2,888 / 3,356 sends, 34k / 61k / 60k FP a game, 696 / 1,482 / 1,691 relief fleets destroyed (698 sends from Ailmar to Eldfell alone over 670 days, 345 lost there). hw65a's Hegemony went from 4,440 FP and 1,400 FP/mo of yards to 0 and 0 in ~15 months while the 5,800 FP opening strike's front took Chicomoztoc's strata over 220 days (war days 2563-2782) and 63 relief orders of its own were lost one by one; no ally relieved it. -> hw66: relief only if enough (`reliefEnough`, the swarm's rally rule mirrored; `ground-war-orbit-control.md` "Only if enough").
- **hw66** (relief only if enough, edd067f4, jar 05:11; three games from `ck2`, all to 2300 days by 05:52, war days 4515 / 4518 / 4487): the first contested sector of the night. Hives peaks 35 / 67 / 40, eradicated 42 / 9 / 27 (hw65: 80 / 56 / 49 peaks, 0 / 8 / 4 eradicated); a's swarm ends at 32k FP of fleets with 0 supplies in stock, b's at 100k FP with 241k banked, c's at 65k. Relief: sends 127 / 266 / 390 (hw65: 1,881 / 2,888 / 3,356), FP sent 25k / 36k / 67k (34k / 61k / 60k) at a mean 198 / 136 / 173 FP a send (18 / 21 / 17), relief fleets destroyed 5 / 62 / 95 (696 / 1,482 / 1,691), reliefs held 496 / 702 / 600. The humans keep a navy: free hulls at the end 19.6k / 9 / 16.1k FP with yards 3,900 / 0 / 2,700 FP/mo (hw65: 0 free everywhere, 0-700 FP/mo); forward bases founded 64 / 74 / 120, lost to strikes 35 / 64 / 81, held for hulls 89 / 105 / 73, and now "cannot pay" 155 / 36 / 153 - the pools, not the hulls, bind the founding where the navy is kept. b is hw65 again: every faction's hulls lost (built ~ lost, 0 out), yards 0, the swarm 67 hives - the variance between games is the opening strike's luck, hence hw67, the same jar. Campaigns 29 / 47 / 39; chest full/spent 2/1, 1/0, 2/1; hull convoys 59 / 77 / 90; navy losses 0; no exceptions.
- **hw67** (hw66's jar, the confirmation; three games from `ck2`, all to 2300 days by 06:36, war days 4495 / 4506 / 4498): confirms relief only if enough in all three. Relief sends 384 / 192 / 164, FP sent 66k / 28k / 30k, relief fleets destroyed 60 / 53 / 26 (hw65: 696-1,691), held 632 / 583 / 483; every faction keeps yards: free hulls at the end 5.8k / 1.7k / 1.3k FP, yards 2,400 / 2,400 / 2,100 FP/mo (hw65: 0 and 0-700). Hives peaks 37 / 58 / 38, eradicated 11 / 7 / 30; the swarm holds a and b (97k / 185k FP of fleets, 31k / 134k banked) and is beaten down in c (104k FP, 30 hives eradicated); supplies spent as made in all three (stock 39 / 0 / 38k), fuel 16k-636k. Humans: bases founded 81 / 112 / 102, lost to strikes 46 / 71 / 70, held for hulls 70 / 127 / 90, cannot pay 123 / 41 / 91 (the pools bind the founding now, not the hulls). Campaigns 32 / 26 / 27; chest full/spent 1/0, 3/2, 2/1; hull convoys 80 / 120 / 103; navy losses 0; no exceptions. The night's last batch.
- **hw68** (the counter-stroke, eb1dae56, jar 08:43; three games from `ck2`, 60 min, war days 4504 / 4496 / 4524; the first batch read against the user's criterion of 2026-10-08, "if the humans win the mod isnt working correctly"): **no better than hw66/67, and the counter-stroke is a trade, not a relief.** Hives peak 44 / 80 / 46, end 22 / 80 / 33; eradicated 26 / 3 / 23 (hw67: 11 / 7 / 30); worlds taken 17 / 42 / 27 (hw67: 17 / 17 / 22); the swarm ends at 34k / 77k / 63k FP of fleets making 6.6k / 10.8k / 5.3k FP/mo. b is the walkover again (every human yard at 0, free hulls 185, 34 human worlds taken); a and c are the humans' games (yards 4,500 / 4,500 FP/mo, 13.8k / 7.5k FP free). Counter-strikes sailed 13 / 2 / 15 against 31 / 3 / 24 landings, refused on supplies 10 / 1 / 9 (every refusal "the spare supplies do not keep N FP away ... free stock 0": hw68a at war 2905 had 51k FP in the fund and 32k supplies in stock inside the forge reserve and the kit, 42 hives spending 88-102k a month against 65k made, fleets away 46k of it); found the besieger's staging base 3 / 0 / 5 times, the rest went to the nearest payable world of the faction - a 120-defence forward base. Of the 30 that sailed, 26 hives died anyway (the landing-to-fall window of 60-140 days is the strike's own passage; a landed siege runs on, `ThreatPlays.pausable` holds only plays not yet under way); 15 forward bases destroyed, 7 Threat landings on core worlds (Tibicena, Suddene, Citadel Arcadia x2, Jangala, Laicaille Habitat x2, Epiphany), 8 nothing. How a lost: fleets 95k FP at m35 -> 44k by y4 with 580 "navy upkeep unpaid" lines - the swarm's navy died of supplies, not in battle, and the undefended hives were eradicated one by one from m30 (y4-y6 8 / 8 / 6). c the same from y6 (14 eradicated) once supplies hit 0. Retaliations 12 / 2 / 14 on top. Logs `ti-hw68*-keep.txt`. Watcher false alarms fixed (b97a552c, 3e949ae1: hoard's never-launched test at 1500 on a ck2 start of ~2185; broke's sed never substituted and awk compared words).
- **hw69** (sustenance first, 64afc3a9, jar 09:52; counter-stroke knob off; three games from `ck2`, 60 min, war days 4522 / 4486 / 4496): **the swarm wins all three - the first batch since hw60 the humans lose everywhere, by the user's criterion the first pass.** Hives 37 -> 67 / 50 / 58 (size 134 -> 300 / 246 / 236), eradicated 1 / 9 / 11 (hw68: 26 / 3 / 23, hw67: 11 / 7 / 30); worlds taken 41 / 26 / 32 (hw68: 17 / 42 / 27); supplies income 42k -> 102k / 110k / 92k a month (hw68a fell 72k -> 25k); fleets end 63k / 117k / 109k FP. The mechanism did what was chosen: hw69b ran its stock to 854 -> 197 at war 3400-3550 - hw68a's collapse point - and sustenance stayed paid in full (`short 0`, 11 worlds growing), the navy paid for it with 14 swarms lost to unpaid upkeep, no size was starved; sizes 209 -> 233 -> 246 through the zero-stock months. Starved levels 0 / 0 / 9 (hw69c's all forgeless size-3 worlds under human blockades, imports cut 50-100% - the blockade lever, not the hold). Humans: a down to 7 colonies (Persean and Church gone, every yard 0, Hegemony 3 worlds), b 23 colonies (Hegemony 10, yards 300, TT / Church / Path gone), c 22 colonies (Hegemony 10 with 9 bases and 821k fuel, yards 1,600). Core worlds taken in all three: Kazeron, Chicomoztoc (a, b), Sindria (a), Jangala (a), Eochu Bres (b, c), Culann, Nova Maxios, Fikenhild; forward bases founded 32 / lost 72 in b by war 3459. Logs `ti-hw69*-keep.txt`. Open for the user: the pendulum - whether three swarm wins with the humans down to 7-23 worlds in 6 years is the shape wanted (the player is meant to be needed), and if the humans should last longer, the unbuilt human-side shapes (coalition relief, yards at home) rather than any swarm knob.
- **hw70** (the new sector: three games from `ck3`, the `AmaruDugas` / hw4 sector, jar 10:53 = sustenance first with the counter-stroke deleted; 60 min, war days 4422 / 4422 / 4421; the war opens on day 2133 on the offensive's deadline, the opener at Jangala, Hegemony, 31 ly, 3.5k FP + 4.8k from the bank): **the humans win hw70a and hold the other two - the opposite of hw69, and by the user's criterion a fail.** The swarm opened at 13 / 13 / 14 hives (size 61 / 61 / 62, fleets 12k FP, supplies 30k a month) where ck2's opened at 37 (size 134, 42k). End: hives 3 / 20 / 16 (size 21 / 78 / 64), eradicated 30 / 20 / 20, worlds taken 12 / 15 / 10 (Chicomoztoc m7 and Jangala m8-9 in all three; b also Sindria, Culann, Donn), supplies income 15k / 32k / 31k a month, fleets 8.6k / 36.6k / 30.1k FP, stock under 5k in 49 / 40 / 51 of 72 months, swarms lost to unpaid navy upkeep 170 / 172 / 502 lines, seedings held 76 / 98 / 93 - a navy its income cannot keep, shed monthly, and no founding. Humans: a 34 of 44 colonies kept (Hegemony 12 -> 5, Persean and Independent 11 each), hulls 5-20k a faction, yards 700-1,900 a month; b 28 of 46 (Hegemony 2, hulls 1.3k, yards 0); c about 30 of 44 (Hegemony 4). Hegemony is broken in all three ("its worlds answered the last strikes with 0.35x"); no other faction loses more than four worlds. **The cause is the pre-war, not the geography:** `ck3`'s pre-war ran under the chest rule (54db5cdc, 01:28 today), `ck2`'s checkpoint (22:13 the day before) did not. On day 707 "chest 1834 of 1800 FP a horizon (full); no weak target" - a fund of 150 FP a month over a 12-month horizon, with the cheapest prong (Qaras) at 8,244 FP - and "the fleets are fed before expansion" held until day 2131: the fleets grew 5k -> 15.7k FP by day 1841 (ck2 pre-war 8k), their upkeep turned the supplies to a deficit from day 1716 (spent 24-26k against 20-21k made), `canFound` wants a supplies surplus while the chest is full, so every Seeding Swarm from day 1856 to 2129 was held with 188k-402k fuel and 144-175k supplies in stock, and with the pending claims at the cap no system was claimed after day 1947. Hives at war 1593 / 1716 / 1841 / 1963 / 2085: ck3 8 / 8 / 10 / 11 / 12, ck2 7 / 15 / 21 / 26 / 29. Shared and not the cause: both sectors found nothing between day ~340 and ~1470 (fuel under 500 until the plants came), both hives sit 19-33 ly from the nearest faction world. Human-side points of the hw69 review on the new sector: the opener again hits the nearest faction's biggest known world and the one-faction focus breaks that faction; relief held "not enough" 69 / 356 / 153 against 26 / 198 / 78 sent (Independent lost 85 of 170 sent in b); Starve 65 of 131 attempts "no saturation expedition the pools pay", 36 ran for 0 Nexus world-days; 570 / 1,033 / 776 distinct plays for 34 / 21 / 21 landings; forward bases founded 38 / 54 / 41, lost 15 / 36 / 20; the yards decide the hull war (a: every yard running, the humans win). Only the blind time is the sector's: first hive found 113-132 days after the opening (ck2: about a year). Logs `ti-hw70*-keep.txt`, pre-war `ti-ck3.txt`. Open for the user: the chest rule before the war - "full" measured as fieldable (the fund pays the cheapest known prong), or no chest before the first war, or the rule deleted; then `ck3` remade and hw71.
- **hw71 + hw72** (the chest fix - a full chest must be fieldable, a6818b7b + 29929c06, jar 12:58; one batch, both sectors at once: hw71a from `ck2` (old sector, war opens 2231), hw72a / hw72b from `ck5` (the new sector remade on the fix, war opens 2425); hw71b was killed at launch - four 2 GB games left 70 MB free, three is the ceiling; war days 4591 / 4714 / 4721, 76-79 months): **the swarm wins all three and the humans are all but gone.** hw71a: hives 39 -> 83 (size 379), eradicated 1, worlds taken 41, fleets 103k FP, supplies income 124k a month, fund banked 308k FP; humans 50 -> 10 colonies (Hegemony 2, Persean 1, Independent 6, Diktat 1), every yard 0, hulls 0-4k. hw72a: hives 32 -> 174 (size 795), eradicated 0, taken 46, fleets 140k, income 192k a month, banked 346k; humans 50 -> 5 (Hegemony 1, Independent 4). hw72b: hives 32 -> 130 (size 582), eradicated 2, taken 43, fleets 144k, income 163k, banked 348k; humans 50 -> 3 (Independent 3). The fix did what it was for: the new sector opened at 32 hives (ck3 13, ck4 on the first cut 18) and its swarm outgrew the old sector's. The chest cycled full / spent 8-11 times a game with the fund still banking 300k+ FP - the hw62 hoard shape is back at a larger scale (campaigns 44-50 launched, strikes 170-216 at 700-1,300 FP mean; the fund grows faster than the campaigns spend it). Human side: relief held 2-3x per sent (hw71a Persean 90 sent / 197 held), Starve 0-15 a faction, forward bases founded 43 / 5 / 36 and lost 40 / 5 / 25, hulls unrebuilt once the yards fell (hw71a Hegemony 1,234 built, 1,261 unrebuilt, yards 0). Blind time 129 / 93 / 86 days. hw70's human win is gone with the pre-war lock; what is left is the pendulum, the user's: three games of 76-79 months end with 3-10 human colonies of 50 and no yard running. Logs `ti-hw71a-keep.txt`, `ti-hw72a/b-keep.txt`; the batch's status lines were lost to a locked `sbs-status.txt` (`testing-harness.md`).
- **hw73 + hw74** (yards at home, f404c36a, jar 14:11; one batch, both sectors at once: hw73a from `ck2`, hw74a / hw74b from `ck5`; war days 4597 / 4747 / 4712, 78-80 months, 33 min): **the old sector holds, the new sector still falls.** hw73a: hives 38 -> peak 50 (m24) -> 34, hives eradicated 14, human colonies destroyed 20, humans 50 -> 28 colonies (Hegemony 10 of 10 kept, Persean 4, Independent 9, Tri-Tachyon 2, Church 2, Path 1; hw71a ended at 10); yards 5-7k FP a month from m24 to the end (hw71a: 0), hulls Hegemony 15.8k FP (12.4k built, 14.6k out), Persean 7.9k, Independent 6.0k, Tri-Tachyon 3.9k, nothing unrebuilt; home yards built 12 (Persean 7, Hegemony 2, Independent 2, Tri-Tachyon 1), held for 17 times; the swarm ends with fleets 109k FP on 78k supplies a month spent 78-80k, stock 0, sends held 29-31, fund banked 75k. hw74a: hives 32 -> 91, eradicated 13, humans 50 -> 5 (Hegemony 1, Independent 2, Church 2); home yards 24 built (every faction), 23 holds; yards peaked 6.4k a month at m36 and fell with the worlds to 300 (Independent alone); fund banked 329k, fuel 2.55M. hw74b: hives 32 -> 84, eradicated 14, humans 4 (Hegemony 1, Independent 3); 13 built, 15 holds; yards peaked 3.8k at m24, 400 at the end; banked 300k. Human colonies by year (a / b): m24 36 / 42, m36 32 / 27, m48 21 / 18, m60 15 / 14; Hegemony 9 -> 1 by m60 / m48, the opener's victim as in hw70-hw72. Reading: the yards decide the hull war where the core lives long enough to use them - the old sector's swarm (34-50 hives, 78k supplies a month) is matched by 5-7k FP a month of yards and loses 14 hives, and the war is contested at the end (hives falling, humans at 28 and falling slowly); the new sector's swarm (84-91 hives, 113-139k a month, 2.4-2.5M fuel banked) takes the yard worlds themselves within three years and no yard outlives its world. Still open on the swarm's side: hw73a's navy outgrew its income (109k FP on 78k a month, stock at 0 for the last year with 29-31 sends held) and the new sector's fund hoards 300k+ FP. Logs `ti-hw73a-keep.txt`, `ti-hw74a/b-keep.txt`.
- **hw75 + hw76** (coalition relief on top of yards at home, 79e34157 + 17e3d89b, jar 15:47; one batch, both sectors: hw75a from `ck2`, hw76a / b from `ck5`; a first run on the Favourable-standing gate found 0 partners in 154 held joint reliefs and was stopped at 17 minutes; war days 4597 / 4747 / 4718, 78-79 months, 41 min): **the old sector now trends human, the new sector still falls.** hw75a: hives 38 -> 52 (m24) -> 27 (m60) -> 35, hives eradicated 12, human worlds destroyed 26, humans 50 -> 38 (Hegemony 10, Persean 9, Independent 9, Tri-Tachyon 3, Diktat 3, Church 2, Path 2; hw73a 28, hw71a 10); yards 8-11k FP a month from m24; joint reliefs sent 103 (held 96, the coalition fielding a mean 0.37 of the army), own relief sent 483 and held 5 (hw73a: 214 / 440); home yards 24; strikes 163. hw76a: hives 32 -> 162, eradicated 0, humans 3 (Hegemony 1, Persean 1, Path 1); joint reliefs 90 sent, 235 held (0.29 of the army; 106 with no partner able to provision); yards peaked 3k; fund 308k, fuel 2.0M. hw76b: hives 32 -> 132, humans 6 (Hegemony 1, Independent 5); 87 sent, 211 held (0.26); fund 398k. Human colonies by year (a / b): m24 37 / 36, m36 19 / 28, m48 16 / 18, m60 10 / 14, m72 5 / 7; Hegemony 9 -> 2 by m36 as before. **The supplies breakdown (new this build, the census's `[feed, away, navy, build, found]` and `Away fleets`)** - hw75a's last month, 69k made and spent: feed 23.6k, away 32k (strikes 8-27k a month over the last 20 months; reinforcements in transit 16k - 179 fleets, 25k FP, forever shuffling between hives under posture), navy at home 13.4k, spare 1.5k, 145 seedings held on an empty stock, the fund 54k. hw76a (196k): feed 100k, away 34k (strikes 16-19k, reinforcements 8-11k), navy 29k, builds 28k, founding 5k, spare 20k yet 483 seedings held - the stock is spent to 2k every month by whatever pays first. hw76b (125k): feed 58k, away 34k (strikes 22-28k), navy 13k, builds 14k. Reading: coalition relief does what it was for where a coalition can field the army (the old sector: own relief held 5 times, joint 96, worlds kept 38) and nothing where it cannot (the new sector's armies are 3-4x what the whole coalition fields); the old sector is now the user's "humans must not win" question in the other direction. The swarm's "navy it cannot supply and use" is three things: the home navy above the patrols (13-30k a month), the reinforcements in transit (6-17k) and the campaigns in the field (8-28k); the sends held are seedings waiting on a stock that never holds a founding. Logs `ti-hw75a-keep.txt`, `ti-hw76a/b-keep.txt`; the stopped first run `aborted/ti-hw7[56]*-nopartners.txt`.
- **hw77 + hw78** (the navy fits the spare, 15f82c6d, jar 16:36, on top of coalition relief and yards at home; one batch, both sectors: hw77a from `ck2`, hw78a / b from `ck5`; war days 4639 / 4681 / 4726, 78-79 months, 43 min): **the swarm is stronger on both sectors; the old sector is contested again rather than trending human, the new one falls faster.** hw77a: hives 38 -> 62 -> 55 (hw75a 35), 74 founded, 31 eradicated, humans 50 -> 36 (Hegemony 10, Persean 8, Independent 11, Tri-Tachyon 4, Church 1, Path 2; hw75a 38), 4,602 swarms recycled for 881,719 FP (703k FP back at the hull share), 2,161 swarms fabricated over the same months, so the rule churns: the nexus rebuilds from the bank what the fit recycled; transfers held on a short flow 421; sends held 0 at the end (12-24 through the war), seedings held 77 (hw75a 145), fund 13.8k FP, fleets 83.6k FP (hw73a 109k), supplies 34k in stock at +78k / -70k a month [feed 29k, away 31.6k, navy 8.9k], spare -3k at the end. hw78a / b: hives 191 / 177 (hw76 162 / 132), founded 131 / 111, humans 9 / 4 (hw76 3 / 6), recycled 3,927 / 2,984 swarms for 879k / 558k FP, transfers held 310 / 134, joint reliefs sent 110 / 104 of 167 / 292 planned, seedings held 462 / 327, fund 196k / 332k FP, supplies +133k / +156k against -130k / -153k a month [feed 64k / 65k, away 34.5k / 26k, navy 15k / 21.6k, build 17k / 40.5k], spare 15.6k / 30k, sends held 53 / 51. The recycling runs 100-560 a month from m22 (ck2) and m26 (ck5) once the first sends are held; on ck5 it runs with the spare at -2k to -20k and "11,625 still to save" in a line - the fit cannot close a gap the away fleets open. **Open:** ck5 holds 50 sends a month with a positive spare of 15-30k, so something earlier in the month's order drains the stock before the sends (the build spend of 17-40k is the suspect); whether an old sector at 55 hives against 36 human worlds is the contested shape wanted.
- **hw79 + hw80** (the builder respects the fit, febabf9f + 606a1e31, jar 18:47; one batch, both sectors: hw79a from `ck2`, hw80a / b from `ck5`; a first run on febabf9f alone, the builder gated on the fit binding NOW, still churned a build and a recycle a poll at the same hive - 255 / 260 in a month - and was stopped at 20 minutes (the feed records the spare before the fit recycles, so the next poll read it above the want); 606a1e31 holds the floor a month after the fit's last recycle; war days 4589 / 4716 / 4736, 81 months, 42 min): **the nexus churn is gone and the old sector falls to the swarm; a second loop opened through the pressure pass.** hw79a: hives 38 -> 65 (m24) -> 75 -> 83 -> 92 (hw77a 57 -> 45 -> 37 -> 55), humans 50 -> 23 (Hegemony 12, Independent 5, Diktat 3, Persean 1, Tri-Tachyon 1, Path 1, Church 0; hw77a 36), recycled 2,284 swarms / 307k FP (hw77a 4,602 / 882k), the nexus built 1,021 (hw77a 5,727, hw75a 1,112) and the same hive-month built-then-recycled pairs 66 (hw77a 4,019). But the pressure pass fabricated 4,330 swarms for receivers (hw77a 2,161, hw75a 2,216) and 1,060 of them were recycled at the same hive (hw77a 144): with every colony held at the fit's floor, every colony is short of the posture's want, so `redistributeByPressure` finds no donor and has a fabricator build the receiver a swarm from its bank, which the fit recycles - fabricated 214 / recycled 203 in m22. Fleets 107k FP, fund 120k, supplies 80k at +82k / -98k [feed 26k, away 61k, navy 10.7k], spare -14k, sends held 45, seedings held 197, joint reliefs 65 of 106. hw80a / b: hives 177 / 87 (hw78 191 / 177), humans 4 / 4 (hw78 9 / 4), recycled 811 / 974, nexus built 1,177 / 745, pressure fabricated 2,056 / 1,039, fund 277k / 339k, sends held 60 / 0, seedings held 348 / 183. The watcher's per-batch check (scratchpad check-churn.sh, same-hive pairs over the last three months) passed the whole run because it paired only the nexus's builds; the pressure pass's fabrication is added to it for hw81.
- **hw81 + hw82** (the fit's floor is the colony's want, f65b0bd2, jar 19:34; one batch, both sectors: hw81a from `ck2`, hw82a / b from `ck5`; `ThreatPosture.wantFP` returns `fitFloor` for a colony nobody attacks while the fit is active, so the pressure pass, the nexus and the launch gates read one want; the watcher's check pairs the pressure pass's fabrication on the receiver; 81 months, 42 min, ended 20:19): **recycling a third of hw79a's and the nexus at the ordinary rate, but a third loop opened at the receiver.** hw81a: hives 38 -> 45 (m20) -> 77 (m40) -> 68 (m60) -> 70 (hw79a 92), humans 50 -> 22 (Hegemony 7, Persean 3, Independent 3, Diktat 3, Tri-Tachyon 2, Church 2, Path 2; hw79a 23), recycled 1,241 swarms / 125k FP (hw79a 2,284 / 307k), the nexus built 1,199 (hw79a 1,021, hw75a 1,112) - but the pressure pass fabricated 5,200 swarms for receivers (hw79a 4,330) and 395 were recycled at the hive they were for in the same month (hw79a 1,060 paired on the fabricator): Gream, nobody attacking it, had its want move with the pressure, so nine swarms a month were fabricated at other hives and sent to it, recycled the poll they arrived, and sent again. Fleets 73k FP, fund 56k, supplies 45k at +80k / -67k [feed 27k, away 30k, navy 11k], spare +14.6k, sends held 43, seedings held 169. hw82a / b: hives 32 -> 185 / 180 (hw80 177 / 87), humans 2 / 3 (Independent 2 / Independent 2 + Hegemony 1; hw80 4 / 4), recycled 344 / 114, nexus built 832 / 977, pressure fabricated 874 / 882 (same-hive pairs 125 / 44), fund 301k / 264k, spare +30k / +39k, sends held 50 / 59. Fix for hw83 / hw84 (33ad93bc): the pass fabricates for a receiver only when its system is attacked (donations of existing surplus still flow), and the fit skips a colony `ThreatPosture.recentlyReceived`.
- **hw83 + hw84** (nothing fabricated for a quiet hive while the fit is active, the fit skips a colony just reinforced, 33ad93bc, jar 20:20; one batch, both sectors: hw83a from `ck2`, hw84a / b from `ck5` - hw84a never loaded (the harness missed Continue), so one game a sector; 81 / 80 months, ended 21:03): **the third loop is closed; the old sector is contested, forty hives eradicated under sieges the pressure pass fed a swarm at a time; the new sector's game crashed at the swarm's victory.** hw83a: hives 37 -> 52 (m20) -> 58 (m40) -> 39 (m62) -> 53 (hw81a 70, hw79a 92), humans 50 -> 25 (Hegemony 9, Independent 8, Persean 3, Tri-Tachyon 2, Church 2, Path 1, Diktat 0; hw81a 22), recycled 897 swarms (hw81a 1,241), the nexus built 1,166, same hive-month built-then-recycled pairs 252 (hw81a 395, 3 a month), `nothing fabricated` 127 times. But the pressure pass fabricated 4,501 swarms / 470k FP (hw81a 5,200) for receivers under attack - mean 105 FP, 2,419 of them under 100 - and 40 hives were eradicated by human fronts (Hegemony 16, Independent 14, Tri-Tachyon 4, Persean 4, Church 2), none of them recycled beforehand, each fed swarms as it fell: Nomios (m78), under a 4,450 FP Hegemony siege with 800 FP standing, was sent 91 swarms of 40-90 FP in three months, Epiphany's bank fabricating one a dispatch from 1,668 FP down to 74, each hunted down as it arrived (675 hunt battles a game, the swarm's side 152 FP against 508 on average). The ordinary transfers and the fabrication for a receiver sat outside the rally's `systemDefenceOnlyIfEnough` rule (facts, 2026-10-05: "The ordinary transfers are not under it"). Fleets 100k FP, fund 146k, supplies 0 at +78k / -80k [feed 25k, away 44k, navy 8.5k], spare -4.3k, sends held 33, seedings held 192. hw84b: hives 32 -> 46 -> 69 -> 137 -> 167 (hw82 185 / 180), humans 2 (Independent 2; hw82 2 / 3), recycled 142, nexus built 1,096, pressure fabricated 749, fund 311k, spare +55.6k, sends held 47 - and at war day 4704 the game fataled from vanilla's `MiscAcademyFleetCreator.createData` ("from" is null: no market left that could send an academy fleet; facts had it as harmless after hw63a, where the harness's nudges hid the dialog). Fixes for hw85 / hw86: `ThreatAcademyFleetGuard` (the academy creator subclassed under vanilla's id to send nothing when no market can) and, for hw87 / hw88, the pass's enough gate (`ThreatPosture.forceOver` / `standsFor`: an attacked receiver is sent nothing, transfer or fabrication, unless what stands for it plus what every donor could spare and every bank could build would outweigh the force over it; log `Posture: no transfer to X - N FP over it, M FP could stand`).
- **hw85 + hw86** (the academy guard, f23c009d, jar 23:15 - otherwise hw83's build, so a second sample of it on both sectors; hw85a from `ck2`, hw86a / b from `ck5`; 81 months each, no exception, ended 00:01): **the old sector contested again, the new one the swarm's; the academy fatal did not recur.** hw85a: hives 38 -> 57 (m20) -> 63 (m40) -> 60 (m60) -> 61 (hw83a 53, hw81a 70, hw79a 92), humans 50 -> 31 (Hegemony 10, Independent 8, Persean 3, Diktat 3, Tri-Tachyon 3, Church 2, Path 2; hw83a 25), recycled 1,490, nexus built 1,165, pressure fabricated 5,441 (hw83a 4,501), 18 hives eradicated (hw83a 40); fleets 80k FP, fund 32k, supplies 26k at +76k / -75k [feed 25k, away 36k, navy 13k], spare +3.9k, sends held 35. The watcher's churn check flagged m45 (38 same-hive pairs in three months), every pair a swarm fabricated for a hive under attack and recycled by the fit at that hive once the attack had passed - the defence standing down, not a loop; the batch read on. hw86a / b: hives 32 -> 133 / 156 (hw84b 167, hw82 185 / 180), humans 7 / 3 (Independent 3, Path 2, Church 1, Persean 1 / Independent 2, Hegemony 1), recycled 565 / 262, nexus built 1,084 / 949, pressure fabricated 1,965 / 1,050, eradicated 9 / 1, fund 292k / 263k, spare +15k / +26k, sends held 53 / 51; hw86a lost 151 swarms to unpaid upkeep (supplies 10.7k at +114k / -110k). Next, hw87 / hw88 (811737ff): the pressure pass under the rally's enough rule.
- **hw87 + hw88** (the pressure pass under the rally's enough rule, 811737ff, jar 00:03 - gated on what the sector could gather: every donor's spare and every idle bank; hw87a from `ck2`, hw88a / b from `ck5`; 81 months each, no exception, ended 00:47): **the best old-sector sample of the strategy, but the gate barely bit.** hw87a: hives 38 -> 49 (m20) -> 58 (m40) -> 76 (m60) -> 76 (hw85a 61, hw83a 53, hw81a 70, hw79a 92), humans 50 -> 19 (Hegemony 9, Independent 4, Path 2, Persean 1, Diktat 1, Tri-Tachyon 1, Church 1; hw85a 31), recycled 787, nexus built 1,115, pressure fabricated 4,489 (hw83a 4,501) and sent 7,291, `no transfer` 49 (one line a receiver), rallied 817, 25 hives eradicated (hw85a 18, hw83a 40), 703 hunt battles; fleets 78k FP, fund 63k, supplies 77k at +79k / -76k [feed 26k, away 41k, navy 8k], spare +4.9k, sends held 51. The gate summed the sector's idle banks (60k FP) as what "could stand", so a want of 1,000 under a 4,450 FP siege still drew 400 FP a poll from them. hw88a / b: hives 32 -> 150 / 168 (hw86 133 / 156), humans 7 / 6 (Independent 3, Hegemony 1, Church 1, Path 1, Persean 1 / Independent 4, Church 1, Path 1), recycled 378 / 333, pressure fabricated 844 / 984, eradicated 5 / 2, fund 306k / 345k, spare +19k / +11k, sends held 57 / 56. hw89 / hw90: what could stand is what stands plus what the pass would send this poll (the receiver's accept, or less if the sector holds less).
- **hw89 + hw90** (the enough gate on what the pass would send, a8677deb, jar 00:48; hw89a from `ck2`, hw90a / b from `ck5`; 81 months each, no exception, ended 01:33): **the gate bites where it applies, the feed falls by a third, and the old sector's hives are hunted one swarm at a time.** hw89a: hives 38 -> 56 (m20) -> 50 (m40, a trough of 46 at m43) -> 55 (m60) -> 64 (hw87a 76, hw85a 61, hw83a 53), humans 50 -> 18 (Hegemony 5, Independent 5, Church 4, Diktat 3, Persean 1; hw87a 19), recycled 775, nexus built 1,398, pressure fabricated 3,142 (hw87a 4,489) and sent 4,914 (7,291), `no transfer ... could stand` 117 (Meros: 658 FP over it, 476 could stand - 0 standing, 476 more wanted, 21,675 to gather), 25 hives eradicated (25), 786 hunt battles (703): 257 hunts completed, 67 stood down hurt. The hunts are the mechanism: a garrison swarm orbits 400-700 units out on an aggressive orbit, up to 1,400 from its neighbour - outside the engine's 500-unit `battleJoinRange` - and one that chases a hunter is caught alone coming back under the 700-unit leash, so 487 of the first hunt battles read met a single swarm in 89% of them (171 FP against 478 on average, 839 FP of garrison reported standing by), 303 of them 600+ units from the world. Fleets 101k FP, fund 116k, supplies 12k at +90k / -92k [feed 30k, away 53k, navy 6k], spare -5.3k, sends held 45. hw90a / b: hives 32 -> 162 / 184 (hw88 150 / 168), humans 4 / 4 (Independent 3, Hegemony 1 / Independent 2, Hegemony 1, Path 1), recycled 254 / 289, pressure fabricated 1,082 / 880, eradicated 4 / 6, hunt battles 153 / 92, fund 284k / 260k, spare +28k / +12k, sends held 44 / 51. hw91 / hw92 (693f8025): the garrison fights as one - `ThreatGarrisonMuster` joins the hive's other swarms and the reinforcements bound for it to a garrison swarm's battle within 1,500 units of the world.
- **hw91 + hw92** (the garrison fights as one, `ThreatGarrisonMuster`, 693f8025, jar 01:35; hw91a from `ck2`, hw92a / b from `ck5`; 81 months each, no exception, ended 02:21): **the hunts now meet the garrison - 27% of hunt battles against a single swarm (hw89a 89%), 559 musters, hunts completed 155 and stood down 144 (hw89a 257 / 67) - and the old sector stays a trade of worlds.** hw91a: hives 38 -> 56 (m20) -> 44 (m40) -> 52 (m60) -> 66 (hw89a 64), humans 50 -> 21 (Hegemony 6, Independent 5, Diktat 3, Persean 2, Church 2, Path 2, Tri-Tachyon 1; hw89a 18), 39 hives eradicated (hw89a 25) against 36 human colonies lost, recycled 842, nexus built 1,255, pressure fabricated 4,074 (3,142: garrisons now die together in a fight they lose, and are refilled), 396 hunt battles (786); fleets 82k FP, fund 97k, supplies 65k at +81k / -100k [feed 26k, away 30k, navy 7k, found 35k], spare +17k, sends held 0. The eradications follow modest hunting (1-6 hunt battles at the hive in its last three months): a siege that outweighs the garrison takes the hive, and the rally does not come when the system cannot match it - the rule the user set. hw92a / b: hives 32 -> 175 / 115 (hw90 162 / 184), humans 7 / 3 (Church 3, Hegemony 1, Independent 1, Path 1, Persean 1 / Independent 2, Church 1), recycled 340 / 756, pressure fabricated 936 / 1,157, eradicated 5 / 0, hunt battles 60 / 85 (single 21 / 25), musters 187 / 315, fund 277k / 304k, spare +30k / +7k, sends held 51 / 71. hw93 / hw94: the same build again, a second sample of both sectors.
- **hw93 + hw94** (the muster build again, 693f8025, jar 01:35; hw93a from `ck2`, hw94a / b from `ck5`; 81 months each, no exception, ended 03:05): **the old sector trades worlds once more, its swarm supplies-bound at 0 in stock with the fund at 128k FP; the new sector is swept.** hw93a: hives 38 -> 59 (m20) -> 48 (m40) -> 42 (m60) -> 47 (hw91a 66), humans 50 -> 29 (Hegemony 12, Independent 7, Persean 4, Tri-Tachyon 3, Church 2, Path 1; hw91a 21), 33 hives eradicated against 29 human colonies lost, recycled 919, nexus built 1,149, pressure fabricated 3,498 (mean 115 FP, 1,665 of them under 100), 364 hunt battles (single swarm 112, 31%), 457 musters, hunts completed 84 / stood down 199; fleets 118k FP, fund 128k, supplies 0 at +80k / -84k [feed 27k, away 49k, navy 9k], spare -7k, sends held 37. The away bill at the end: 151 reinforcements in flight (20k FP, 15.5k a month), 82 First Strike fleets on Defend over the swarm's own sieges (14k FP, 11k), 124 Defense Swarms off station (7k FP, 5k). Read from the reinforcements: Culann, a captured Tri-Tachyon world wanting 4,582 FP under a human siege, was fabricated 57 swarms of 52-97 FP in one poll - `fabricateFor` built the receiver's cheapest garrison row, a size-1 table's LOW swarm, one a dispatch (3,498 such swarms in the game). hw94a / b: hives 32 -> 190 / 148 (hw92 175 / 115), humans 0 / 4 (- / Hegemony 2, Independent 2), recycled 319 / 222, pressure fabricated 951 / 746, eradicated 0 / 2, hunt battles 69 / 55 (single 26 / 12), musters 238 / 172, fund 365k / 297k, spare +29k / +24k, sends held 53 / 50. hw95 / hw96: the same build, a third sample. The fix (`ThreatColonyManager.rowFor`): the swarm fabricated for a receiver is the dearest garrison row of any size's table that its deficit, the fabricator's idle bank and the fuel pay for, the cheapest row only when nothing more fits - hw97 / hw98.
- **hw95 + hw96** (the muster build a third time, 693f8025, jar 01:35; hw95a from `ck2`, hw96a / b from `ck5`; 81 months each, no exception, ended 03:55): **the old sector's worst sample on this build - 40 hives against 32 worlds, 62 hives eradicated for 20 colonies lost; the new sector swept again.** hw95a: hives 38 -> 63 (m20) -> 44 (m40) -> 36 (m60) -> 40 (hw93a 47, hw91a 66), humans 50 -> 32 (Hegemony 10, Independent 10, Church 4, Tri-Tachyon 4, Persean 3, Path 1), eradicated by ten-month bucket 1 / 9 / 13 / 18 / 4 / 8 / 9, recycled 851, nexus built 1,191, pressure fabricated 4,350 (mean 110 FP, 55% under 100), 376 hunt battles (single swarm 79, 21%), 543 musters, hunts completed 182 / stood down 174, human sieges 249 sailed, 70 landed, 126 called off; fleets 92k FP, fund 38k, supplies 33k at +83k / -79k [feed 28k, away 40k, navy 11k], spare -5.5k, sends held 25. Away at the end: 181 reinforcements in flight (26k FP, 19.5k a month; sends 119 at a mean of 26 ly), 65 First Strike fleets on Defend (7.8k FP, 5.9k). The front at Mairaath was counter-attacked 55 times, Chalcedon's braced 19 - the Eldfell loop (hw93 / hw94) again. hw96a / b: hives 32 -> 143 / 116 (hw94 190 / 148), humans 0 / 6 (- / Independent 3, Hegemony 1, Church 1, Path 1), recycled 200 / 571, pressure fabricated 733 / 2,092, eradicated 1 / 29, hunt battles 61 / 280 (single 23 / 84), musters 209 / 469, fund 359k / 258k, spare +36k / +8k, sends held 56 / 47; 96 First Strike fleets on Defend in each (27k / 22k FP, 22k / 17k a month). Old-sector samples on the muster build: 66 / 47 / 40 hives against 21 / 29 / 32 worlds - a slide. hw97 / hw98 (jar 03:55, `rowFor`): the swarm fabricated for a receiver sized to its deficit.
- **hw97 + hw98** (the swarm fabricated for a receiver sized to its deficit, `rowFor`, 711cec96, jar 03:55; hw97a from `ck2`, hw98a / b from `ck5`; 81 months each, no exception, ended 04:41): **the swarms built are bigger and fewer, the flight thinner, and the old sector's weakest swarm result so far - one sample, not read as the fix's doing.** hw97a: hives 38 -> 49 (m20) -> 38 (m40) -> 39 (m60) -> 42 (hw95a 40, hw93a 47, hw91a 66), humans 50 -> 43 (Independent 12, Hegemony 10, Persean 8, Tri-Tachyon 5, Church 3, Diktat 3, Path 2; hw95a 32), 41 hives eradicated against 9 colonies lost (hw95a 62 / 20), pressure fabricated 2,792 at a mean of 195 FP, 27% under 100 (hw95a 4,350 / 110 / 55%; 544k FP built for receivers against hw95a's 402k - the bigger rows spend the idle banks deeper), 111 reinforcements in flight at the end (18.5k FP, 12.8k a month; hw95a 181 / 26k / 19.5k), 55 First Strike fleets on Defend (10.7k FP, 8.5k); recycled 888, nexus built 1,132, 421 hunt battles (single swarm 143, 34%), 545 musters, hunts completed 123 / stood down 199. The offensive thinned: 150 strikes launched, 52 Threat landings, 9 ground victories, 6 conquests (hw89a-hw95a: 170-218 strikes, 62-107 landings, 20-39 victories, 15-29 conquests); fund by m20 / m40 / m60 28k / 39k / 25k (hw93a 36k / 14k / 116k, hw95a 24k / 46k / 67k); fleets 107k FP, supplies 3k at +80k / -83k [feed 27k, away 36k, navy 10k, found 10k], spare -4.4k, sends held 6. Eldfell's front was counter-attacked 53 times, Kazeron's braced 28 - the loop `counterGap` (7fb70a50) answers in hw99 / hw100. hw98a / b: hives 32 -> 145 / 168 (hw96 143 / 116), humans 6 / 1 (Independent 2, Church 2, Hegemony 1, Path 1 / Independent 1), recycled 385 / 178, pressure fabricated 668 / 567 (mean 202 / 187), eradicated 2 / 0, hunt battles 101 / 28, musters 252 / 120, fund 345k / 337k, spare +35k / +46k, sends held 58 / 61, reinforcements in flight 67 / 136 (hw96 94 / 89); Madeira's front braced 37 times, Fikenhild's 60. If hw99a reads as weak as hw97a, a sample with `counterGap` alone (rowFor off) separates the two.
- **hw99 + hw100** (the swarm front fed to the counter-attack line, `counterGap`, 7fb70a50 on top of `rowFor`, jar 04:42; hw99a from `ck2`, hw100a / b from `ck5`; 81 months each, no exception, ended 05:26): **the old sector's best swarm result of the night - 80 hives against 29 worlds - and the new sector's heaviest sweeps; the feed still idled on a holding front (fixed for hw101 / hw102).** hw99a: hives 38 -> 49 (m20) -> 43 (m40) -> 70 (m60) -> 80 (hw97a 42, hw95a 40, hw93a 47, hw91a 66), humans 50 -> 29 (Independent 8, Hegemony 7, Persean 7, Church 2, Path 2, Tri-Tachyon 2, Diktat 1; hw97a 43), 23 hives eradicated against 26 colonies lost (hw97a 41 / 9); strikes launched 167, Threat landings 80, ground victories 26, conquests 21 (hw97a 150 / 52 / 9 / 6), counter-attacks on swarm fronts repelled 21 / battered 76 / overran 30, 30 landings destroyed, hull break-ups 229 (hw97a 68); pressure fabricated 2,798 (mean 194 FP, 31% under 100), 107 reinforcements in flight at the end (21k FP, 11.5k a month), 40 First Strike fleets on Defend (6.5k FP, 4.9k; hw97a 55 / 10.7k); recycled 732, nexus built 1,260, 445 hunt battles (single swarm 125, 28%), 605 musters, hunts completed 95 / stood down 189. The economy ran hot at the end: fleets 97k FP, fund 64k, supplies 72k at +98k / -119k [feed 35k, away 63k, navy 7k, build 14k], spare -20k, fuel 114k at +92k / -212k, sends held 46. Laicaille Habitat's front was still braced 13 times and counter-attacked 23 (hw99a idled 599 polls as "the front holds"): a holding front short of the counter line was neither bombarded for (`defendBombards` asked only hold-or-overrun) nor fed while orbit still paid - 4084b5d1 bombards for it first. hw100a / b: hives 32 -> 167 / 216 (hw98 145 / 168), humans 1 / 3 (Independent 1 / Independent 2, Hegemony 1), ground victories 54 / 55, conquests 41 / 46 (hw98a 2 eradicated, 47 colonies lost), recycled 89 / 235, pressure fabricated 584 / 594, eradicated 1 / 2, hunt battles 73 / 47, musters 172 / 198, fund 315k / 300k, spare +48k / +9k, sends held 55 / 0; Gilead's front braced 36 times, Nortia's 41 (held at 150 against counter-attacks of 263 under an idle fleet). hw101 / hw102 (jar 05:27): `counterGap` complete - the guns go first on a front short of the counter line.
- **hw101 + hw102** (`counterGap` complete - the Defend fleet's guns go first on a front short of the counter line, 4084b5d1, jar 05:27; hw101a from `ck2`, hw102a / b from `ck5`; 81 months each, no exception, ended 06:14): **the old sector swings again - 71 hives at month 40, 36 at the end, with the fund at 189k FP and 139k supplies in stock while the sieges landed - and the new sector is contested for the first time in one of its two games.** hw101a: hives 38 -> 57 (m20) -> 71 (m40, peak 74) -> 37 (m60) -> 36 (hw99a 80), humans 50 -> 22 (Hegemony 8, Independent 6, Persean 4, Diktat 3, Tri-Tachyon 1; hw99a 29), 50 hives eradicated (2 / 2 / 11 / 23 / 7 by ten-month bucket from m20) against 33 colonies lost; strikes launched 163, Threat landings 77, ground victories 33, conquests 23 (hw99a 26 / 21), counter-attacks on swarm fronts repelled 12 / battered 63 / overran 17, hull break-ups 170; pressure fabricated 2,957 (mean 149 FP, 48% under 100), 67 reinforcements in flight at the end (14k FP, 8.3k a month), 54 First Strike fleets on Defend (13.6k FP, 10.4k); recycled 580, nexus built 1,331, 534 hunt battles (single swarm 171, 32%), 663 musters, hunts completed 223 / stood down 219, human sieges 229 sailed, 52 landed. The fall is human eradications, not starvation: supplies 13-66k in stock through it, the fund rising 22k -> 93k -> 189k as garrisons withdrew to the bank; at the end fleets 75k FP, fund 189k, supplies 139k at +81k / -73k [feed 27k, away 39k, navy 7k], spare +8k, fuel 129k at +117k / -265k, sends held 35; `no rally to Suddene (1,218 FP could stand against 1,622 / 2,527)`. hw102a: hives 32 -> 214 (the night's heaviest sweep), humans 3 (Independent 2, Hegemony 1), ground victories 51, conquests 40, fund 243k, spare +156k, 184 reinforcements in flight (35k FP, 27k a month). hw102b: hives 32 -> 49 (m20) -> 74 (m40) -> 87 (m60) -> 76, humans 22 (Independent 8, Church 4, Persean 4, Diktat 3, Tri-Tachyon 2, Hegemony 1) - the new sector's first contested game of the night (hw92-hw100: 1-7 worlds), 38 hives eradicated against 34 colonies lost, 106 First Strike fleets on Defend (22k FP, 17.4k a month), counter-attacks battered 107, Mairaath's front braced 33 times, Orthrus's counter-attacked 32. hw103 / hw104: the same build, a second sample.
- **hw103 + hw104** (the complete counterGap build again, 4084b5d1, jar 05:27, a second sample; hw103a from `ck2`, hw104a / b from `ck5`; 81 months each, no exception, ended 07:11): **the old sector's second-best game of the night, 77 hives against 27 colonies, with 281 reinforcements (80k FP) in flight at the end - the leak found while it ran.** hw103a: hives 38 -> 52 (m20) -> 75 (m40) -> 86 (m60) -> 77 (hw101a 36, hw99a 80), human colonies 50 -> 27 (Hegemony 12, Independent 6, Persean 4, Tri-Tachyon 4, Church 1) and 24 forward bases, 53 hives eradicated against 22 conquests; strikes launched 155, landings 97, ground victories 29, counter-attacks on swarm fronts repelled 13 / battered 57 / overran 16, hull break-ups 132; pressure fabricated 2,699 (mean 246 FP, 30% under 100), sent 4,438, sends 4,944 / arrived 4,033 / disbanded 534, musters 553, rallied 506 / no rally 367; Nova Maxios's front braced 25 times. End: fleets 233k FP, fund 281k, income 21k a month, supplies 15k at +162k / -163k, fuel 1,319k, spare -1.8k, sends held 10 - and 281 reinforcement swarms, 80k FP, in flight (hw101a 61 / 11k): the swarm's navy is in transit, not on station. Read from hw101a's dumps while this ran: in every run 92-177 reinforcement swarms (18-34k FP) sat 120+ days inside one system - most in Thule and Beta Cormoran - while their targets fell (Zipacna's 724 FP swarm stood in Beta Cormoran from war day 2690 to Zipacna's fall at 3418; the rally met a 520 FP siege with 196 FP while the system read 3,065 FP held, +2,730 inbound). hw104a / b: hives 32 -> 169 / 154 (hw102 214 / 76), humans 3 / 5 (Independent 2, Hegemony 1 / Church 3, Hegemony 1, Persean 1), ground victories 52 / 51, conquests 39 / 40, eradicated 1 / 1, hull break-ups 245 / 269, fund 291k / 322k, spare +90k / +53k, 111 / 102 reinforcements in flight (25k / 24k FP). hw105 / hw106 (e66c0a5a, jar 07:11): overdue reinforcements logged where they stand and ordered on again (`ThreatColonyManager.overdue`, `reinforcementOverdueDays` 90), the dump's REINFORCEMENT records carrying days in flight; watcher `check-overdue.sh`.
- **hw105 + hw106** (overdue reinforcements ordered on, e66c0a5a, jar 07:11; hw105a from `ck2`, hw106a / b from `ck5`; 81 months each, no exception, ended 07:54): **the old sector's best game of the night - 92 hives against 15 colonies - and the leak read: a fresh order does not move a stuck swarm.** hw105a: hives 38 -> 55 (m20) -> 54 (m40) -> 63 (m60) -> 92 (hw103a 77), humans 50 -> 15 (Hegemony 7, Tri-Tachyon 3, Persean 2, Independent 1, Church 1, Path 1; +6 forward bases), 25 hives eradicated (53) against 34 conquests, 42 ground victories, 179 hull break-ups; sends 4,034 / arrived 3,554 / disbanded 261; 137 reinforcements (21.6k FP) in flight at the end (281 / 80k), 82 of them 90+ days out; overdue logged 1,347, 104 swarms ordered on 3+ times; fleets 113k FP, fund 160k, supplies 21k at +90k / -91k, fuel 124k, spare +10k, sends held 42. The stuck swarms move at burn 9 (`getCurrBurnLevel` is the real speed) with the order active and no battle, yet never close: three swarms for Blue stood 990 days inside Blue's own system, their distance to Blue a clean 540-day sinusoid between 3k and 22k units - the planet's orbit seen from a fleet circling one spot. Most arrive (88%); the tenth that does not accumulates. hw106a / b: hives 32 -> 244 / 192 (hw104 169 / 154), humans 5 / 8 (Independent 3, Hegemony 1, Church 1 / Church 4, Hegemony 2, Independent 2), eradicated 0 / 3, ground victories 47 / 50, in flight at the end 46 / 55 (10.5k / 9.5k FP), fund 286k / 285k, spare +12k / +51k, sends held 41 / 54. hw107 / hw108: 095cce7a (jar 07:55) reads everything about an overdue swarm (position from the centre, heading, speed, fleeing, tactical target, terrain, nearest hostile) and escalates - order afresh, fresh fleet AI, carried to 1,500 units from the target.
- **hw107 + hw108** (the whereabouts read and the remedy ladder, 095cce7a, jar 07:55; hw107a from `ck2`, hw108a / b from `ck5`; 81 months each, no exception, ended 08:38): **the leak's cause read - vanilla's asteroid belts pin a big fleet at full burn - and the old sector's swing laid bare: 65 hives against 36 colonies after hw105a's 92 against 15 on the same build but for the read.** hw107a: hives 38 -> 64 (m20) -> 56 (m40) -> 46 (m60) -> 65, humans 50 -> 36 (Hegemony 11, Independent 9, Persean 4, Tri-Tachyon 4, Church 3, Diktat 3, Path 2; +8 forward bases), 44 hives eradicated against 13 conquests, 16 ground victories; sends 4,948 / arrived 4,386 / disbanded 370, 61 in flight at the end (8.8k FP, 7 of them 90+ days out - the carry works), 156 swarms carried; fund 103k, supplies 22k at +90k / -92k, fuel 234k (spent 176k of 84k made), spare +2k, sends held 14. hw108a / b: hives 32 -> 170 / 162, humans 1 / 4 (Church 1 / Independent 3, Hegemony 1), eradicated 3 / 0, in flight at the end 111 / 66, fund 227k / 266k, spare +117k / +104k. The read (1,838 overdue lines, three runs): 1,497 at full speed and 333 crawling at burn 2; of 766 consecutive reads of one swarm, 214 found it at the same unit of position 90 days apart - all at full speed, a fresh AI no help - and 1,240 of the full-speed reads stood in an asteroid belt or ring (the source system's, usually: the hive's own belt). `AsteroidBeltTerrainPlugin.applyEffect` knocks any fleet that is not slow-moving off course (`AsteroidImpact`, a reversed velocity for 0.2 s) each time its impact timeout runs out, heavier for a big fleet; a 16-25 ship swarm at burn 9 never gets out. The plugin skips a fleet whose memory holds `$asteroidImpactTimeout`, so every fleet the mod builds or orders, both sides, now carries it for good (`ThreatFleetComposer.beltSafe`; hw111 / hw112). The crawlers (speed 44 = burn 2.2, 223 of them in hyperspace with human fleets 1-20k units off, 85 inside the target's system in no terrain) are the next read - the movement fields (burn modifiers, abilities, go-slow) are in the same jar.
- **hw111 + hw112** (beltSafe and the movement read, 8f6d8988, jar 08:43; hw111a from `ck2`, hw112a / b from `ck5`; 81 months each, no exception, ended 09:28): **the belt diagnosis refuted, the new sector's humans wiped out twice, the old sector's best end state but one.** hw111a: hives 38 -> 55 (m20) -> 51 (m40) -> 55 (m60) -> 89, humans 50 -> 21 (Hegemony 9, Independent 5, Diktat 3, Church 1, Path 1, Persean 1, Tri-Tachyon 1; +9 forward bases), 35 hives eradicated against 27 conquests, 34 ground victories; sends 3,918 / arrived 3,543 / disbanded 226 (the gap 149, 3.8% - hw107a's 3.9%: the belt key changed nothing), 83 in flight at the end (18.9k FP, 23 of them 90+ days); fund 102k, supplies 2k at +110k / -110k, fuel 909k, spare +5k, sends held 26. hw112a / b: hives 32 -> 154 / 203, humans 0 / 0 (no colony and no forward base left in either game), eradicated 2 / 0, sends 2,069 / 1,574, arrived 2,008 / 1,540, in flight at the end 83 / 43, fund 269k / 282k, spare +38k / +142k. The read (1,180 overdue lines with the movement fields, 137 frozen pairs - the same swarm at the same unit of position a span apart): every frozen read is at full speed (160-180) with the belt key set (`impact true`), in an asteroid belt or ring (Asteroid Belt 61, Hama's Band 24, The Ingwin 9, Inged's Crown 10, The Danavas 2), no burn modifier, no ability, orbit null, listed in its location, listeners 0, and its heading unchanged across the span - the AI is not steering it either; a fresh AI does not help, the carry does. So the belt is where these swarms were built and never left, not what holds them, and `AsteroidImpact` is not the cause. The other population, 261 reads at speed 44 (burn 2), is `slow true`: the fleet goes at vanilla's sneak burn (`Misc.getGoSlowBurnLevel`, the fleet's minimum burn x the sneak multiplier, 9 -> 2) with its travel speed 180 intact - 192 of them in hyperspace with a human fleet 500-20,000 units off, 69 with no hostile in range; who calls `goSlowOneFrame` on them every frame is the open question (the mod never does). hw113 / hw114 run the frame pulse: a script on every reinforcement swarm that records the last frame the engine advanced it, read back as `pulse N frames, last D d ago` with `alive`, `current`, `station`, `aimode` - a frozen swarm whose pulse stopped is one the engine no longer advances.
- **hw113 + hw114** (the frame pulse, e461aa25, jar 09:28; hw113a from `ck2`, hw114a / b from `ck5`; 81 months each, no exception, ended 10:12): **the pulse told nothing - an entity script never runs outside the player's location - and the old sector swung back: 49 hives against 33 colonies.** hw113a: hives 38 -> 67 (m20) -> 59 (m40) -> 57 (m60) -> 49, humans 50 -> 33 (Hegemony 10, Independent 8, Persean 6, Tri-Tachyon 4, Diktat 3, Church 2; +12 forward bases), 43 hives eradicated against 16 conquests, 21 ground victories, no rally 440 against rallied 291; sends 4,751 / arrived 4,312 / disbanded 324 (gap 115, 2.4%), 37 in flight at the end (5 of them 90+ days); fund 92k, supplies 173k at +93k / -91k, fuel 365k, spare +13k, sends held 33. hw114a / b: hives 32 -> 164 / 146, humans 5 / 1 (Independent 3, Hegemony 1, Church 1 / Independent 1), eradicated 1 / 3, sends 2,149 / 1,153, arrived 2,058 / 1,129, in flight at the end 82 / 16, fund 258k / 349k, spare +97k / +18k. The read: every one of 1,296 overdue lines says `pulse never ran` with `current false` - `LocationAPI.addScript`'s javadoc says a location that is not current runs fewer frames, and an entity's scripts, it turns out, run only in the player's location (so vanilla's `AsteroidImpact` only ever knocks fleets the player can see, and beltSafe was moot twice over). The crawlers are settled: of 39 slow-true swarms read twice in hw111/hw112, all 39 had moved 10,000+ units between reads (28 from hyperspace into a system) - they arrive late, not never. hw115 / hw116 run the carry split: kick 1 zeroes the frozen swarm's velocity in place, kick 2 nudges its position one unit, kick 3 carries; the read adds `moved N units since the send` from the position stored at the send (`REINFORCE_AT_KEY`) - a frozen swarm that never moved from its send is one the engine never integrated.
- **hw115 + hw116** (the carry split and `moved since the send`, c44ddd2d, jar 10:13; hw115a from `ck2`, hw116a / b from `ck5`; 81 months each, no exception, ended 10:57): **the frozen swarms never moved a unit from where they were sent, and resets in place free about half of them; the old sector's third human-leaning sample in a row.** hw115a: hives 38 -> 70 (m20) -> 67 (m40) -> 45 (m60) -> 44, humans 50 -> 32 (Hegemony 10, Independent 10, Persean 5, Church 3, Diktat 3, Path 1; +25 forward bases), 44 hives eradicated against 15 conquests, 22 ground victories, 57 counter-attacks battered the swarm's fronts; sends 4,831 / arrived 4,461 / disbanded 302 (gap 68, 1.4%), 17 in flight at the end (4 of them 90+ days); fund 65k, supplies 111k at +88k / -89k, fuel 448k, spare +3k, sends held 31. hw116a / b: hives 32 -> 202 / 144, humans 4 / 4 (Independent 3, Hegemony 1 both), eradicated 3 / 2, sends 2,544 / 1,977, arrived 2,482 / 1,909, in flight at the end 42 / 63, fund 269k / 277k, spare +94k / +41k. The read (774 swarms read overdue across the three runs): 68 had `moved 0 units since the send` at their first read - 8.8% of the overdue, every one in a belt or ring (Asteroid Belt 40, Inged's Crown 10, Hama's Band 10, the rest named rings) - the swarm never left the spot it was sent from, velocity at full burn, heading set. A span after `velocity zeroed` (kick 1): 11 free (moved 2,000+ units), 6 creeping (under 2,000 a span), 4 still at the unit; after the one-unit nudge (kick 2): 2 free, 14 creeping. So the fleet's velocity state is part of it (zeroing it frees half) and the spot is the rest (a nudge in place does not; the carry to 1,500 units from the target always does). hw117 / hw118: kick 1 clears the fleet AI's nav avoid list, kick 2 hops the swarm 500 units along its own heading, kick 3 carries; the overdue and arrival lines carry the fleet id and the days out, so a swarm's reads and its arrival link.
- **hw117 + hw118** (avoid list, hop, carry, fleet ids, cdc351a7, jar 10:35; hw117a from `ck2`, hw118a / b from `ck5`; 81 months each, no exception, ended 11:45): **the old sector's biggest swarm win of the night on the same rules that gave 44 hives two hours earlier - 151 hives against 6 colonies - and neither in-place remedy frees a frozen swarm.** hw117a: hives 38 -> 56 (m20) -> 60 (m40) -> 93 (m60) -> 151, humans 50 -> 6 (Hegemony 3, Independent 3; no forward base left), 10 hives eradicated against 42 conquests, 52 ground victories; sends 4,413 / arrived 4,246 / disbanded 99, 14 in flight at the end (none 90+ days); fund 278k, supplies 1k at +172k / -176k, fuel 3.2M, spare +34k, sends held 59. hw118a / b: hives 32 -> 191 / 103, humans 3 / 3 (Independent 2, Hegemony 1 both), eradicated 0 / 1, sends 2,015 / 958, arrived 1,906 / 922, in flight at the end 122 / 35, fund 264k / 452k, spare +141k / +49k. The old sector on one build (hw111a-hw117a, the carry stopgap in all four): 89 / 21, 49 / 33, 44 / 32, 151 / 6 - the sector's outcome is not the build's; it is the opening (which yard world the first strike takes, which hives the first sieges find). The read (650 swarms read overdue, by fleet id): 46 had `moved 0 units since the send` (7%), all in a belt or ring; a span after the nav avoid list was cleared 12 still at the unit, 19 creeping, 3 free; after the 500-unit hop along the heading 7 creeping, 4 free; the carry frees all. Frozen swarms whose ids were followed to an arrival: carried ones arrive within days of the carry (arrivals at 180 / 181 / 271 days out). hw119 / hw120: the carry at the second read (the swarm loses 180 days, not 270), and the read adds the velocity vector, the facing and the distance to the source hive's planet - a vector that flips between reads is an oscillation about a point, one that holds is a dead stop.
- **hw119 + hw120** (carry at the second read, velocity vector read, a1ef95c4, jar 11:19; hw119a from `ck2`, hw120a / b from `ck5`; 81 months each, no exception, ended 12:30): **the old sector's fifth sample on one build lands mid-range (65 hives / 30 colonies), and every frozen swarm is a dead stop - velocity and facing held to the unit between reads.** hw119a: hives 38 -> 54 (m20) -> 63 (m40) -> 48 (m60) -> 65, humans 50 -> 30 (+10 forward bases), 48 eradicated / 17 conquests, 23 ground victories; sends 5,441 / arrived 5,024 / disbanded 271, rallied 676 / no rally 487, 25 in flight at the end (5 of them 90+ days); fund 77k, supplies 20k at +114k / -107k, fuel 811k, spare +24k, sends held 32. hw120a / b: hives 32 -> 203 / 160, humans 2 / 2, eradicated 1 / 3, fund 304k (a), spare +106k (a). The old sector on one build: 89 / 21, 49 / 33, 44 / 32, 151 / 6, 65 / 30. Carried at the second read: 177 / 154 / 80 swarms (of 221 / 209 / 153 read overdue). The read: 52 / 34 / 20 pairs of reads a span apart at the same unit of position, and in every pair the velocity vector is identical (full burn, aimed at the target) and the facing identical in 101 of 106 - a dead stop, not an oscillation: nothing integrates the fleet's position. Facing reversed against velocity in 31 / 13 / 8 of the frozen (21 / 21 / 12 aligned) and 8 / 14 / 6 of the free - commoner among frozen swarms, not their mark. Source hives: small bodies (radius under 60) behind 27 / 13 / 6 frozen swarms, radius 150+ behind 15 / 6 / 4 - not the mark either. The user's answers the same afternoon (`facts.md` Decisions): regional relief built for hw121, counterGap kept, the carry kept while the cause is hunted (the decompile of `CampaignFleet.advance` next), beltSafe removed.
- **hw121a / b / c** (regional relief, beltSafe removed, 2c241317, jar 12:46; all three from `ck2`; 81 months each, no exception, ended 13:38): **regional relief takes the old sector out of the coin-flip - the floor rises from 44 hives to 97, eradications fall from a mean of 36 to 23.** hw121a: hives 38 -> 53 (m20) -> 70 (m40) -> 102, humans 50 -> 13 (no forward base), 18 eradicated / 33 conquests; hw121b: 38 -> 53 -> 51 -> 70 (m60) -> 97, humans 23 + 22 forward bases, 24 eradicated / 29 conquests, fuel down to 200k (+109k / -337k), spare -1.8k; hw121c: 38 -> 63 (m40) -> 71 (m60) -> 152, humans 8 + 2, 26 eradicated / 42 conquests, supplies 0 at +194k / -195k. Regional sends 480 / 751 / 369 (100k / 145k / 106k FP, mean 11-13 ly) to 59 / 67 / 55 worlds, of which 18 / 21 / 21 were eradicated after their first relief; donors 64 / 81 / 54, 10 / 20 / 5 of them eradicated after giving (`regread.pl`). By war day 3,650 the eradications were 13 / 18 / 12 against 8-28 (mean ~18) in hw101a-hw119a's old-sector games - the effect shows in the second half, where the unrelieved sector lost 20-30 more. Carried 175 / 183 / 435 (hw119a 177): long regional voyages add overdue swarms. Against the five old-sector games of the build before (hw111a-hw119a): 89 / 21, 49 / 33, 44 / 32, 151 / 6, 65 / 30.
- **hw122a / b + hw123a** (engine-list read, pulse fixed, kick count reset, 18fbfde9 + 3dc2b813, jar 13:19; hw122a / b from `ck5`, hw123a from `ck2`; 81 months each, no exception, ended 14:27): **regional relief's fourth old-sector game ends 78 hives / 13 colonies (floor 78 against 44 before it); the new sector stays the swarm's; and the frozen swarms are advanced - their movement module is pinned.** hw123a: hives 38 -> 55 (m20) -> 71 (m40) -> 62 (m60) -> 78, humans 50 -> 13 (no forward base), 27 eradicated / 33 conquests, 712 regional sends (153k FP, mean 11 ly) to 57 worlds, 26 of them eradicated after; carried 185. hw122a / b: hives 32 -> 224 / 174, humans 2 / 1, eradicated 3 / 2, 101 / 77 regional sends; carried 116 / 92. Old sector with regional relief: 102 / 97 / 152 / 78 hives (13 / 23 / 8 / 13 colonies). The read (hw123a 58 frozen pairs, hw122a 49, hw122b 39): every frozen swarm is in the engine's CampaignEntity list (x1), in a location the sector holds, and its pulse ran 450 frames a span (the engine advances it); inside its own advance it stands at one fixed point (the pulse's position, the same at both reads), and the overdue read finds it exactly 6.0 s of its velocity further on (4d962: pulse -7260/6822, velocity -138/-144, read -8092/5957). So the movement module's stored location (`SmoothMovementModule.loc`, copied to the fleet each advance) never integrates, and the location loop's one tick of velocity is undone before the next real tick. `$ai_moveDest` reads none on every swarm, frozen or free - not the AI's key, no use. hw124 / hw125 (jar 14:32): the pulse adds the frame times it is given (live calls, their sum and largest) and the distance between the last two live calls.
- **hw124a / b + hw125a** (frame-time pulse, 063ff6f7, jar 14:32; hw124a / b from `ck5`, hw125a from `ck2`; 81 months each, no exception, ended 15:17): **regional relief's fifth old-sector game ends 111 hives / 24 colonies + 6 forward bases (five samples 102 / 97 / 152 / 78 / 111); the new sector stays the swarm's; a frozen swarm flips between two points.** hw125a: hives 38 -> 45 (m20) -> 64 (m40) -> 102 (m60) -> 111, 36 eradicated / 25 conquests, 815 regional sends (145k FP, mean 13.2 ly) to 71 worlds, 28 of them eradicated after. hw124a / b: hives 32 -> 230 / 181, humans 2 / 2, eradicated 1 / 1, 57 / 104 regional sends. Carried 130 / 93 / 137. The read: frozen swarms are given normal frames (451 live calls and 902 s a 90-day span, largest 2.000 s; moving swarms 490-580 calls, 990-1,030 s), but the distance between their last two live calls is 6.00-6.03 s of their velocity (8 of 8; 58a8c: pulse -11700/6363, velocity 44/174, step 1,080, read -11432/7409) - the same as the offset at the read. A frozen swarm flips between two points 6 s of travel apart on alternate calls, for 90+ days, and so reads the same at every read. The leading hypothesis: it is listed in two locations, and each location's loop sets its containing location to itself before advancing it, so the AI steers for a different destination on alternate advances. hw126 / hw127: the read counts every location listing the fleet, and the pulse keeps its last six calls (location, position).
- **hw126a / b + hw127a** (locations listing the fleet + pulse ring, 018d6519, jar 15:21; hw126a / b from `ck5`, hw127a from `ck2`; stopped at war day 3,456-3,672 at 15:52 once the read had answered - not a relief sample): **no fleet is listed in two locations; every frozen swarm shakes between two points in an asteroid belt - vanilla's go-slow brake overshooting.** 67 frozen pairs (22 / 23 / 22): every one `listed in 1`, every ring A-B-A-B with B = A - 6 s x velocity, every one in a belt or field (Asteroid Belt 44, Hama's Band 10, The Ingwin 5, Inged's Crown 2, The Valkyries 2, Stone River 1, Shoals of Perdition 1, mixed 2). The cause (decompiled): the fleet AI's TacticalModule sets `slowDown` in terrain flagged DANGEROUS_UNLESS_GO_SLOW (asteroid belts and fields) and calls `goSlowOneFrame` every frame; `CampaignFleet.doGoSlow` brakes by steering for a point 10,000 units behind the fleet, and `SmoothMovementModule.advance` brakes at full acceleration (a swarm's = its travel speed, 180) for the whole frame. A background location is advanced 60 iterations at once - 2.0 s a frame on fast-forward - so the brake is 360 against a speed of 180: the fleet reverses at full speed instead of stopping, and the next frame reverses it back. Position step 3 x 180 x 2 = 1,080 units (measured 1,068-1,080). At 1 s frames (normal speed) the brake lands at 0 and vanilla crawls. hw128 / hw129 (jar 15:48): `ThreatFleetComposer.beltGuard` on every mod fleet, both sides.
- **hw128a / b + hw129a** (the first belt guard, e211bf3d, jar 15:48; stopped at 16:06, war day ~3,000, on the watcher's `frozen` signal): **the guard tripped on every overdue swarm (2,073 frames on 459bf) and changed nothing - frozen pairs 2 / 2 / 17, the same A-B-A-B shake 1,080 units long.** It scaled `fleet.getVelocity()`, the entity's copy, which `CampaignFleet.advance` overwrites from the movement module after the movement step; the brake reads the module's own vector (`getVelocityFromMovementModule()`, written by `setVelocity(x, y)`). Fixed for hw130 / hw131 (jar 16:07).
- **hw130a / b + hw131a** (the fixed belt guard, 645a1122, jar 16:07; hw130a / b from `ck5`, hw131a from `ck2`; 81 months each, no exception, ended 16:55): **no swarm froze - overdue reads 1 / 3 / 0 over the whole game (67-111 by war day ~3,200 before), no carry - and with every reinforcement arriving the swarm takes both sectors.** hw131a: hives 38 -> 51 (m20) -> 61 (m40) -> 196 (m60) -> 251, humans 50 -> 2 (no forward base), 3 hives eradicated / 43 conquests, counter-attacks repelled 18 / battered 48 / overran 7, sends 3,644 / arrived 3,413, regional sends 112 (32k FP, 10 ly; against 369-815 before). hw130a / b: hives 32 -> 219 / 344, humans 0 / 1, eradicated 0 / 0, 43 / 41 conquests. Old sector, five relief games before: 102 / 97 / 152 / 78 / 111 hives, humans 8-24.
- **hw132a / b / c** (the user's new-seed test, 2026-10-09: `save_OceanPena_1024894203100914406` from day 0, jar 17:10 - belt guard, no carry; stopped 17:49 at day ~3,200 with a and c wiped): **on a fresh sector the swarm loses every game.** No claim before the war in a and c: 4 hives in one system from day ~340 to the opening at day 1,365 / 1,368, found 0, with 4 spread-capable forges, appetite 1.2-2.5 and 9k-58k fuel in stock from day ~1,350; the first claims came after the opening strike. b opened later (day 1,703) and had spread to 11 first. Hives 17 / 26 / 16 at the peak, then 0 / 3 / 0; humans 43 / 45 (+17 forward bases) / 45; hives eradicated 28 / 47 / 36; no exception, overdue 0. The checkpoints the hw60-hw131 runs started from opened at 32 (ck5) and 38 (ck2) hives, both made on 2026-10-07 / 08 builds.
- **hw133a / b** (OceanPena from day 0 to the opening, jar 17:51 - the spread picker's `Spread target: none` log; stopped 18:08 at day 1,436 / 1,551): **every claim refused for want of a forge with a swarm to spare** - candidates 176-177, `no forge` 176-177, fuel never reached. Each colony held 1 fleet against a reserve of 1-2 at day 640-760 and 4-5 against 6 on the eve of the strike, always above its FP want. The strikes opened the war at day 1,436 / ~1,550, the first claims within days of them. `hive-garrison-and-upkeep.md` "The fleet count locks".
- **hw134a / b** (the current build from day 0 on ck5's own sector `save_AmaruDugas_2921423183749615243`, jar 17:51, to day ~2,050; ended 18:27, no strike yet): **the lock is not the seed's - first claim day 1,856 / 1,614 against ck5's 1,553 on the 2026-10-08 13:15 build, 11 / 13 hives at day ~2,050 against ck5's 32 at its opening.** hw134b's unlock was the padding: 3 pressure-pass fabrications and 4 reinforcements landed at Alpha Laphirial VI and lifted it to 7 fleets against the reserve of 6, with every colony holding 4-7x its FP want (Alpha Laphirial I: 2,803 of 363 in 5 fleets). ck5's pre-war had 13 such fabrications, hw133a's 2: the fit-floor change (f65b0bd2, 2026-10-08 19:34) ended the churn that had masked the gate.
- **hw135a / b / c** (option A first cut, 10cc32b0, jar 20:32; OceanPena from day 0, stopped 20:50 at day ~1,050 on its own check): **still no claim - every colony held ONE fleet, the founding seed at ~745 FP against a reserve FP of 150, and "never the last fleet" locked it; the count also fitted largest first and broke at the first fleet too big.** Second cut 6210e81c (jar 20:56): `launchOrder` (fitted largest first, skipping one too big, never the last; read by the count and the muster alike) and `splitLaunchSwarm` (a forge colony with a swarm's worth above its reserve FP but nothing a launch can take carves one off its largest fleet, `ThreatFleetComposer.splitOff`). hw136a / b / c.
- **hw136a / b / c** (second cut 6210e81c, jar 20:56; OceanPena from day 0, stopped 21:15 at day ~1,000): **the split works (4-5 a game, 88-128 FP off the ~700 FP founding fleet) and hw136c made this seed's first pre-war claims (3 from day 1,002), but in a and b the navy fit recycled each piece the poll after it was carved** - the smallest on station, with the fit binding on a negative early spare and later on "49 sends held" that were held on FUEL (0-1,400 in stock), which recycling navy for supplies cannot answer. Third cut (jar 21:18): `fitWant` counts only sends held on supplies (`ThreatFuel.heldOnSuppliesThisMonth`), `fitFloor` holds a forge colony's launch stock (`stockFP`) and the fleets that are that stock (`launchStockFleets`) are never the fit's victim. hw137a / b / c.
- **hw137a / b / c** (third cut 6ae245db, jar 21:18; OceanPena from day 0; interim at 21:40, day ~1,470): **the spread unlocked - first claims day 760 / 760 / 791, one fit recycle a game, and 17 / 16 / 17 hives at the opening strike (day ~1,310-1,370) against hw132's 4 / 11 / 4 on the same seed.** The picker's refusals are now the fuel bill (`fuel unpaid 172, cheapest 1,482, stock 349`), no forge gate. **End (22:36, 157 months, no exception, overdue 0): 49 / 62 / 2 hives (peaks 63 / 62 / 35), humans 35 (+43 forward bases) / 32 / 32 colonies of 43-45, hives eradicated 68 / 98 / 85, conquests 12 / 18 / 16, strikes 117 / 164 / 91.** Two games the swarm's by spread, one (c) ground down from 35 hives at day ~2,600 to 2 (35 at day 3,400 -> 17 at 3,830: human saturation sieges against a swarm holding ~2k fuel all window, its strikes all held - fuel-bound; a ended with 1.0M fuel, b 150k) - the sector is contested where hw132 was a wipe; handover 37.
- **hw138a / b / c** (the economy-redundancy rule 0c463b6b + 8eb8fc59, jar 10:49; OceanPena from day 0 at 1920x1080 - the driver listed no 1600x900 that morning, `sbs.ps1 -Resolution`; interim at 11:44, war day ~1,700, 22-25 hives): **the balance pull doubles the volatiles share of the early claims.** Of the first 20 worlds founded, volatiles deposits on 6 / 6 / 5 (hw137: 3 / 3 / 3; the sector: volatiles on 177 of 709 deposit worlds, ore on 587, rare ore 317 - `founded-deposits.pl`); rare ore 8 / 7 / 7 (hw137 9 / 7 / 8). The census `Mineable balance:` at 22-25 hives: ore 15-17 worlds, rare ore 8-10 (behind 0.41-0.46), volatiles 4.9-5.6 (behind 0.64-0.69) - volatiles never catch ore's cover on this sector (ore is on four worlds in five), so `behind` stays high by construction and the check's `lopsided` flag was dropped; the read is sources against claims. Opening strike day ~1,310-1,480 with 16-20 hives (hw137 17 / 16 / 17). **Read at 11:55 (war day 2,700-3,000): b collapsed, 30 hives -> 6, with 260-290k fuel in stock the whole way** - not hw137c's fuel lock. At its peak (25-29 hives, months 60-72) b was supplies-bound (stock 0.2-11k, spent 35-42k of 33-41k a month; `no transfer to X - the flow is short (spare -277 a month)`), its garrisons averaged 127 FP, and six human factions (Sindrian from d1,760, Hegemony only at d2,820) fought 511 daily-siege fights at a mean 675 FP against 127 (a: 291 at 502 vs 181, c: 251 at 444 vs 171); the swarm lost 63k FP to sieges and 42k in its own strikes (a 51k / 64k, c 49k / 44k), fleets 33.8k -> 7.9k FP in five months at 27-29 hives, 33 hives eradicated one every ~60 days. In the collapse window (d2,650-2,950): 62 siege fights, 0 regional rallies (`no rally to New Pender (1,311 FP could stand against 1,677)` - the only-if-enough gate, regionalRelief), 5 strikes, the offensive held on the fund (`losing 0.76, fund 1,596 FP`), recycling 994 FP. Defeat in detail: 28 garrisons too small to stand and a region never able to outweigh one siege. a and c at 39-40 / 35 hives, 56k / 55k FP, fuel 75k / 576k, supplies 17k / 44k. All three bank fuel and run supplies near zero: supplies, not fuel, binds this build. **End (12:35, war day ~4,710, no exception): 85 / 0 / 168 hives (peaks 87 / 30 / 168), humans 16 / 42 / 21 colonies, hives eradicated 70 / 33 / 30, fleets 165k / - / 266k FP, fuel 2.7M / - / 1.2M, supplies 60k / - / 0 (+132k / +255k a month).** hw137 on the same seed ended 49 / 62 / 2: the two games that held are the swarm's decisively, the one that fell fell by defeat in detail (above). Volatiles sources at the end 33 of 85 hives (a), 45 of 168 (c); the balance line reads volatiles 25 / 36 worlds behind ore's 55 / 117 by 0.54 / 0.70 - the structural gap, not a shortage (short today 0).
- **hw139a / b / c** (the consolidation build 7cf9397a, OceanPena day 0, `-Resolution 1920x1080`, 12:36-13:34, no exception): **98 / 58 / 106 hives (peaks 98 / 58 / 106), humans 20 / 33 / 21 colonies, fleets 178k / 60k / 257k FP, fuel 0.7M / 0.9M / 0.8M, supplies 62k / 107k / 90k.** The swarm's three of three - but the losing pressure peaked at 0.18 / 0.34 / 0.19, under `consolidateLosing` 0.5, so `Posture: consolidating` never logged: the feature ran untested. Reading: a lost five swarms (593 FP) at Tartessus to unpaid navy upkeep at war day ~3,600 - the supplies ceiling (stock 3k, demand 157k/mo against 111k made), the standing-upkeep rule of 2026-10-06 as designed, none in hw138. hw140 launched 13:36 on the same seed to provoke a losing game.
- **hw140a / b / c** (the consolidation build again, same seed, 13:36-): **c is the loser the feature waited for - and it fell anyway**: consolidation from war day 2,965 (stand 4,425 FP, 1 keystone of 24), 6 hives / 763 FP by war day 3,931; the keystone set flapped 36 times, no keystone ever reached its stand (1,858 of 4,933), 157 transfers refused into sieges, the colony bank scrapped 3.4k FP of keystone swarms; the sieges that come are 331-475 FP, serial. Handover 40: defects to fix (hysteresis, keystone not under attack, bank), decision A1 / A2 (recommended: size the stand to the forces that come) / A3. a / b at war day ~3,200: 35 / 57 hives, not losing. **End (14:31): 22 / 74 / 1 hives (peaks 47 / 76 / 26), humans 25 / 23 / 28 colonies, fleets 96k / 152k / 0 FP, fuel 2.8M / 0.4M / 0.2M, supplies 3k / 29k / 64k.** a consolidated too (32 sets, 10-13 keystones of 36 at a 4.7-5k stand, ended four times) and held 22 hives with a 96k navy it could not keep in supplies (3k in stock, demand 104k/mo against 78k made, 66 swarms lost to unpaid navy upkeep) - contested; c wiped. hw141 launched 14:35 on the fixes (sticky keystones, the stand the 75th-percentile force at the margin, the keystone's bank never scraps it; A2 as the default pending the user).
- **hw141a / b / c** (the consolidation fixes df201ecd, same seed, 14:35-): **b wiped at war day 3,590** (peak 25) - consolidated from day 2,056 at 22 hives / 6.3k FP (stand 3,145, 2 keystones), the keystone sticky and 3,843 of 4,401 full, then the stand swung 446-4,812 with the 120-day sample and the set refilled; a / c 36 / 43 hives at 15:06, not losing. Handover 41: ten games on this seed are identical to day 1,500 and decided by 2,000 - the losers face 24-41 human sieges from 4-5 factions by day 2,000 with a 14-24k navy, the winners 0-7 and triple their navy by 2,500; the offensive spent 17-85k FP on strikes through the campaign while the 365-day trend read 0.05-0.36. Options C1 (defence paid before the offensive, under pressure now - recommended) / C2 / C3. **End (15:50): 58 / 0 / 69 hives, humans 30 / 35 / 11 colonies, fleets 58k / 0 / 159k FP, supplies 247k / 1k / 45k.** The user chose C1 (built f3b1fb01, jar 49fd98d9); hw142 launched 15:51 on it.
- **hw142a / b / c** (defence first f3b1fb01, same seed, 15:52-): read at war day ~2,200 - **b 24 hives / 17k FP at d2000 -> 1 hive by ~d2,300**, a / c 22 / 23 hives at 35k / 46k, not losing. C1 fired (9 passes blocked, the fund paid 1,076 times) and was immaterial: 1.2k FP/mo of fund against 12-16k shortfalls, and the 28k FP of strikes had sailed before the first siege landed (d1,790). b fell to 87 sieges / 89k FP from five factions in 750 days (median siege 1,641 FP) against a 26k navy. Handover 42: F1 the navy's size, F2 how many factions commit, F3 the opening. **End (16:35): 0 / 0 / 0 hives - the swarm wiped in all three (peaks 36 / 25 / 29), humans 30 / 41 / 29 colonies.** Defence first paid 98k / 20k / 73k FP of fund into the besieged hives (hw142a: 270 swarms built there into the sieges) and froze the offensive 38 / 16 / 37 passes while the coalition grew (a: 107 sieges / 118k FP in days 2,500-3,000). The user, 16:30: both fixes off by knob, the opening bar `strikeStagedOpenFP` 40000 - handover 43; hw143 launched 16:36 on it.
- **hw143a / b / c** (opening bar `strikeStagedOpenFP` 40000, defence first and consolidation off, d69b7f33, same seed, 16:36-17:19, ended by hand at war day 3,900-4,400): **0 / 34 / 36 hives** on 0 / 39k / 116k FP, humans 31 / 24 / 26 colonies. Opened at war day 2,009 / 1,947 / 2,036 (was 1,306-1,673) with 19 / 18 / 23 hives and a 32-38k navy (was 7-14k), no faction had seen a hive before the opening in any game; by the end 8 / 6 / 7 factions had. **a** grew to 36 hives / 73k by d2,727, then Hegemony (108k FP of sieges d2,700-3,700) and the Independents (86k) took it to 14 hives / 5k by d3,650 while the offensive launched 28 strikes / 83k FP through the campaign (the losing pressure 0.31-0.62 from d3,088 - and losing makes the offensive strike sooner and nearer by design, the 2026-10-07 rule). **b** took 366k FP of sieges (Independents 191k, Persean 105k) and held 43 to d3,950, 34 at the end with four factions in PRESS. **c** faced 170k and grew its navy to 124k. The day-2,000 rule did not hold: the bar bought the size to win when the strongest faction stays out; the open failure is the offensive spending the navy through a campaign the trend has not called. Also found: the offensive priced prongs before the bar (refused monthly, bar read 8k high) - fixed with the pass gate and `openingWaits` (attacked first opens now). handover 44.
- **hw144a / b / c** (losing holds the navy, first cut 082c13b2: `offensiveHoldLosing` 0.3, the campaign priced a month's fund each pass; opening bar 40k, pass gate, `openingWaits`; same seed, 17:48-18:42): **81 / 9 / 68 hives** on 216k / 11k / 79k FP, humans 12 / 28 / 33 colonies. Opened at war day 2,125 / 2,036 / 2,129 (hw143: 1,947-2,036 - the pass gate moved the opening 90-180 days later and the games diverged from hw143 at ~d1,900). Every faction found hives in all three (8 of 8). **a** was pressed lightly (163 sieges / 138k FP, Sindrian 50k the most) and grew to 81 hives / 216k - the biggest swarm of any run, humans down to 12 colonies. **b** faced 398 sieges / 498k FP (Hegemony 135 / 233k, median 1,200): the hold fired 43 times from d3,420 (losing 0.31-0.94), strikes fell to 0-4 per 200 days, but the first cut priced "a month's fund" every month - the fund's whole income - so 24.7k FP reached the hives over 1,300 days while the siege fights ran 1:1 (d3,300-3,750: 336 fights, 66k Threat FP lost against 62k human; half the fights found no Threat fleet over the world); navy 84k at d3,000 -> 11k, hives 45 -> 9. **c** faced 400 sieges / 525k FP (Independents 168 / 165k, Hegemony 124 / 187k) and held 68 hives, navy 79k, having founded 40 hives in 500 days from d3,300. The volume of sieges is not the decider (b 498k lost, c 525k held); the navy per hive against the strongest attacker's median siege is (a 2.7k, c 1.2-2.7k with 68 hives, b 0.8k). Fixed for hw145 (e276bee5): the hold pays the hives first and prices from what is left. handover 45.
- **hw145a / b / c** (hold fixed e276bee5, 18:42-18:55): stopped by hand at ~day 1,000 (the user, "need to speed things up") to make the OceanPena pre-war checkpoint ck1 on the current build; rerun from ck1 as hw146.
- **hw146a / b / c** (the fixed losing hold e276bee5; the first batch from the OceanPena checkpoint ck1 at war day 1,883 with `-Snapshots 300`, to war day 3,800; 19:06-19:41, 35 min with 21 snapshots of 21 MB): **53 / 45 / 66 hives** on 113k / 47k / 97k FP at d3,808-3,825, humans 24 / 31 / 20 colonies - the first batch on this seed with no game lost by 3,800. Strikes 135 / 68 / 89, sieges 213 / 386 / 258. The hold fired 9 / 11 / 0 times and paid 6k / 64k / 0 FP to the hives (hw144b's first cut: 25k in 43 passes). **b** is the one to watch: navy per hive 2.1k at d3,116 -> 1.07k at d3,730 (navy 84k -> 50k, hives 40 -> 47) under 386 sieges, losing 0.32-0.37 - and at the last hold pass the fund held 45k with the hives reading "0 FP short" (the hold pays `needFP`, the posture's pressure need, which the fights do not confirm) while the campaign priced 3k. Held at 3,800; the trend says it may not hold to 4,700. a grew to a 1.9-2.0k/hive navy and held 54; c 1.4-1.8k/hive, 55-66 hives. Snapshots `save_OceanPena_...ck1hw146<g>d<war>` every ~300 days from 1,892 to 3,759.
  hw146 addendum (Opus session, 19:50): the war ran 68 days a minute (the ck1 batch is ~32 min, not 18); the supplies stock rose as the navy fell (b 1k -> 71k, c -> 63k banked while b's navy fell 99k -> 47k). hw147 = the opening-bar sweep (80k) from ck1, launched 19:44.
- **hw147a / b / c** (the Opus session's trial, opening bar 80000 from ck1, launched ~19:45): the games were gone by 19:48 with the batch at war day ~1,900 (no `done`, no `REACHED`; the session that launched it was closed) - unread. `threatinc_strikeStagedOpenFP` set back to 40000 (the user's 16:30 value, hw143-hw146 tested on it) at 20:05 so the build the user plays is the tested one; the 80k sweep stays a candidate trial.
- **hw148a / b / c** (random-seed general testing by the user's loop after hw146 held; the third seed `save_ZhiFarah_3202965389391319559` from day 0, build a68a032f: bar 40000, hold 0.3, defence first off, consolidation off; `-Days 3800 -Snapshots 300`, 20:15-20:53, 38 min at 78 days a minute): **41 / 42 / 43 hives** on 105k / 100k / 111k FP at war day 3,829-3,861, humans 20 / 25 / 29 colonies - no game lost by 3,800 on the first batch of a new seed. The war opened at war day 2,213 / 2,422 / 2,397 (the bar at 38k) with 31 / 27 / 29 hives and a 46-54k navy, all from Chlorr at Sindria / Jangala / Ancyra. Strikes 76 / 105 / 67, human sieges 129 / 141 / 161, founded 46 / 58 / 39, eradicated 15 / 30 / 14. Peaks 42 / 55 / 54: **b and c are falling at the end** (b 55 -> 42 from d3,180, c 54 -> 43 from d3,540) on a navy that holds 100k (2.4-2.6k a hive, above hw144's decider line); the hold fired 0 / 3 / 3 times at losing 0.30-0.45, c paid 8.2k, b 0 - every hold pass read "0 FP short at 0 hives" with 66-96k FP left in the fund (hw146b's pattern on a second seed: the fund idles on `needFP` while hives fall). a steady 37-42 with the navy per hive rising 2.2k -> 2.6k. b's late fights ran 59 won / 81 lost in the last 300 days. Snapshots `save_ZhiFarah_...hw148<g>d<war>` every ~300 days; the last before the slides: b d3,563 (hw148bd3563), c d3,620. Reading caveat: b's log has no `Stance: losing pressure` line after the war opened, so check-hold.sh's losing figure read 0.00 there; the hold lines carry it.
- **hw149b / c** (hw148 b and c run on from their last snapshots before the slides, `save_ZhiFarah_3202965389391319559hw148bd3563` and `...hw148cd3620`, `-Days 1200 -Snapshots 300`, launched 21:00, ~15 min, same build a68a032f): do they fall by war day 4,700, and where are the swarms when the sieges land. **b 71 hives, c 33** at war day 4,799 / 4,824 (21:17; navies 118k / 125k, humans 24 / 27 colonies). Neither game lost: **b turned round** - 45 -> 36 at d4,334, then 47 -> 65 -> 71 (banked 198k FP, 26 eradicated, 27 landings, the hold fired 9 times and paid 0); **c fell to 33 and sat there** 600 days (34-33 from d4,300; 21 eradicated, 22 landings; the hold fired 16 times and paid 27.6k; supplies 60 at the end on a 125k navy). The frontier churn is the shape in both (landings = eradications); b out-founded it, c did not. Diagnosis in handover 9a; S1 (the line) built 21:10 (36aae174) and trialled as hw150 on the same saves.
- **hw150b / c** (S1 the line, `threatinc_postureLine` true, jar 21:18; the same snapshots as hw149 - `save_ZhiFarah_3202965389391319559hw148bd3563` and `...hw148cd3620`, `-Days 1200 -Snapshots 300`, launched 21:20, ~17 min): the A/B against hw149 - hives at ~4,800 (71 / 33), landings and eradications (27 / 22), the `Posture: the line` figures, the hold payments (0 / 27.6k), the supplies stock. **b 35 hives, c 31** at war day 4,783 / 4,858 (21:38) against hw149's 71 / 33 on the same saves - **the line loses the A/B.** Landings 17 / 20 (hw149 27 / 22), eradicated 15 / 20 (26 / 21), sieges called off 61 / 76 (56 / 85): a little fewer landings, the same losses. The fund paid 13k / 146k FP into the frontier banks (hw149 0 / 28k) but the supplies stock was 0 within four months in both (b: spend 93-105k a month against 84-86k income from the first census; hw149b held 84-146k through the run), so the forges could not keep what was paid for - c's defenders were below the siege in 266 of 275 siege fights - and the spread died: b founded 3 against hw149b's 43 (banked 40k against 198k). Navies 114k / 148k, humans 28 / 29 colonies. Knob `threatinc_postureLine` set false (code kept). The decider on this seed is the supplies surplus and what it buys - foundings turned b round in hw149, nothing turned c (0 founded in both builds, supplies 0-15k all along) - handover 9c.
- **hw151b / c** (S6 a founding budget before growth, `threatinc_foundingBudget` true, the line off; the hw148 b / c snapshots `save_ZhiFarah_3202965389391319559hw148bd3563` / `...hw148cd3620`, `-Days 1200 -Snapshots 300`, launched 21:58, ~17 min): against hw149's 71 / 33 hives - c's foundings (0 in hw149), its supplies stock, hives at ~4,800. The first launch stopped at 22:12 on input to the game windows (b at war day 3,875, c 3,624, no exception); relaunched unchanged 2026-10-11 08:20 (partial snapshots deleted, logs kept as `ti-hw151b/c-interrupted.txt`), done 08:46, no exception. **S6 changed nothing:** b 45 -> 35 -> 63 hives (peak 67, hw149 71), c 51 -> 30 (hw149 33), c founded nothing again with 37 sends held. The kit is kept (41 `Feed: a seeding is held` lines, often 5,000 of 5,000 kept, stock up to 10.8k with a seeding still held), but the gate is the chest, not the stock: c's chest read full all run (123-137k FP against a 42k horizon), and `ThreatFuel.canFound` then founds only on a supplies `surplus` (the stock covering `buildDays` of an ~89k a month demand), never true at 0-11k. b's chest dipped below full (28-54k against 43-45k), so b founded. The navy is not frozen by the kit but by the hw62 chest rule. **Review (Fable, 2026-10-11 09:30):** the gate is right, the cause is one step up - the chest reads full on an FP-and-fuel test (`cheapestProngCost`) while every prong is "out on the supplies away" (15 passes; 39 "nothing the means pay"; fund 134-137k FP, +3.5k/mo unspent); by the hw70 rule that fund is poor, not full. c spends all 88k of its supplies on sustenance+growth 37k, fleets away 28-36k and the navy 15-22k, the planner wants a forge every month but 28 of 31 hives have one (+0 building, 905k fuel at 39 months cover), and the losing hold fired 24 passes in c (losing 0.32-0.34, 29k paid to Ogre and Yama in 23 payments) and 9 in b (0.30-0.32) - not the cause. b: away 17-26k, stock 53-145k, chest spent from d~3,900, 33 founded. S6 kept the kit from growth only; the away and navy charges still draw first.
- **hw152b / c** (F1 the chest counts a prong fieldable only if the supplies away keep it, jar 09:22, S6 on, the line off; the hw148 b / c snapshots `save_ZhiFarah_3202965389391319559hw148bd3563` / `...hw148cd3620`, `-Days 1200 -Snapshots 300`, launched 09:22, ~17 min; watcher `check-chest.sh`): against hw149's 71 / 33 and hw151's 63 / 30 - does c's chest read spent (`Stance: the chest is spent`), do its 37 held seedings sail (foundings, 0 in hw149/hw151), its supplies stock, hives at ~4,800; does b still turn round. Done 09:52, no exception. **c 40 hives, b 59** at war day 4,839 / 4,775 (hw149 33 / 71, hw151 30 / 63). **c is unfrozen:** it founded 17 (0 in both earlier builds), turned round from 33 at ~d4,500 to 40 and rising (hw151c 33 -> 30 over the same days), sends held 6 at the end against 37-43 all through hw151c; eradicated 29, landings 32 - the churn still runs at the hw149-151 pace, the spread now outpaces it. The chest in c read spent at the first pass (82k of 44k, cheapest prong 0) and flapped full twice on prongs of 31 and 15 FP the supplies could keep (five transitions; hw151c none), the fund banked 48k -> 104k unspent (43 passes "nothing the means pay", 31 "out on the supplies away", 4 offensive launches), fuel 1.4M. Supplies still all spent (feed 36-41k, away 29-38k, navy 15-21k of 86-91k) - the kit now sails from the free stock when the chest is spent. b: founded 18, 21 offensive launches, stock 53k -> 180k -> 4k as it founded 37 -> 59 from d4,500; 59 is below hw149's 71 and hw151's 63 (b's chest read full 3 transitions; b's spread started later). Snapshots `...hw148cd3620hw152cd3926/4234/4534/4836`, `...hw148bd3563hw152bd...`.
- **hw153b / c** (the chest's prong floor: a prong counts toward a full chest only at a month's saving of the fund or more, `ThreatOffensive.cheapestProngCost`, jar 10:02, F1 + S6 on; the same hw148 b / c snapshots, `-Days 1200 -Snapshots 300`, launched 10:02, about 17 min; watcher `reads/watch.sh` with `check-chest.sh`, flag `flap` at 4 flips): against hw152's 59 / 40 - c's chest flips (5 in hw152c, on 15 and 31 FP prongs), its foundings (17) and hives; does b hold 59+. Done 10:26, no exception. **c 51 hives, b 53** at war day 4,823 / 4,786 (hw152 40 / 59, hw151 30 / 63, hw149 33 / 71), humans 32 / 30 colonies. **The chest stayed spent in both** (one flip each way early, then spent to the end; cheapest prong 0 at every late pass) and the spread ran all run: c founded 44 (hw152 17, hw151 0), b 72 (18). **c's best result on this save** - 51 -> 34 at ~d4,100 (the same fall as every build), then 34 -> 51 by d4,800 and still rising, sends held 0-13 through the climb. The churn is the war: c 55 landings / 47 eradicated, b 77 / 68 - the humans erase a hive a month and the swarm founds one and a half. b peaked 60 at d3,900 and held 53-60 all run (hw152b sat at 37-41 until d4,500): b's spread opened 600 days earlier, b ends below hw149's 71 only because hw149b's late surge ran on a 198k bank. Funds idle: chest 189k / 153k FP (40 / 42 passes "nothing the means pay", 31 / 31 "out on the supplies away", 9 / 4 offensive launches), fuel 1.4M / 1.1M. Supplies all spent both games (feed 36-43k, away 18-37k, navy 15-22k, found 5-20k a census). c's navy-unpaid lines 30 (hw151c 74). Snapshots `...hw148cd3620hw153cd...`, `...hw148bd3563hw153bd...`.
- **hw154a / b / c** (random seeds, the user 2026-10-11 "can you run some random seed tests", after hw153 turned c's snapshot 34 -> 51 hives): the current build (jar 10:02: F1, the prong floor, S6) from day 0 on three sectors at once - a OceanPena, b ZhiFarah, c AphelionDysnomia (`sbs.ps1 -Base "tag=save;..."`, new 2026-10-11: a pristine save per tag, each given the new-game prep), `-Days 3800 -Snapshots 300`, launched 10:41, relaunched 10:45 with `-Resolution 1920x1080` (the first came up at a 1280x720 client: the 1600x900 mode was missing again, as on 2026-10-10); watcher `reads/watch.sh` with `check-chest.sh`. Question: does the swarm win, or at least hold, on sectors it was not tuned on (hw148 on ZhiFarah from day 0: b and c lost)?
  **Read (done 11:37, no exception, ~79 game days a minute each): b and c the swarm's, a lost late.** b (ZhiFarah) **71 hives / 21 human colonies** (peak 72; Tri-Tachyon wiped; hw148b on the same seed lost), war opened ~d2,330 (Hegemony, 32k FP of 6 prongs); c (AphelionDysnomia) **100 / 20** (peak 106), 105 strikes; both supplies-bound all run (stock ~0 on +86-112k/mo), funds idle 49-108k FP on ~1M fuel, c's chest full on 4.8-6.9k prongs (the floor lets them count), b's chest flipped 4 times. **a (OceanPena) 13 hives of a 44 peak / 34 colonies** - every human faction PRESS at the end. a's fall, REVIEWED ON FABLE 12:30 - the first read ("the fund went into garrisons, then the hold fired with an empty fund") was wrong: the "banked" figure it quoted is `ThreatColonyManager.bankedFP` (the hives' own fabrication banks), not the fund. The fund ROSE 48k -> 62k (w2,855-w3,129) while hives fell 42 -> 33 and garrisons 66k -> 49k; the hold fired from w3,007 and paid its need in full ("0 FP short", "13 FP short" at w3,007 / w3,160 / w3,311) because the need it pays is the posture's per-colony share (`ThreatPosture.needFP`, median 1.6k a hive, p90 5k) - not the force at the gate; it emptied the fund only w3,311-w3,372 (25k -> 2k) and from then paid nothing (24k short at 18 hives, w3,463). The fleet exchange was POSITIVE the whole fall (+5.8k to +10.4k of 77-91k a year, w3,007-w3,463): the swarm won the fights it took and lost its hives on the ground. The kill chain (Tartessus, w2,959-w3,024): wanted 1.0-2.6k, held 0.9-1.0k, fed in 81-167 FP reinforcements; a 4,431 FP Hegemony force arrives, "no rally to Tartessus (1087 FP could stand against 4431)" (rally only if enough), landing, "Hegemony's front has destroyed the Fabrication Core". 56 human landings on hives, 35 eradicated the hive within 120 days; human siege flotillas median 4.3k FP, p90 7k (532 saturate/siege passes, 61 forward bases founded, 4 lost to strikes). a's humans were not bigger (47 colonies at the first census in a and c, 44 in b): they kept more (34 vs 20-21) because a's opening was 8k of 2 prongs against the Luddic Church (b 32k of 6, c 25k of 3, both on the Hegemony) and a knew at most 6 systems (b/c 10). The 113k supplies at the end are a consequence (fewer fleets to feed), not a lever: FP comes from forges. Snapshots `save_OceanPena_1024894203100914406hw154ad2538` / `ad2838` are the test bed by the failing-run rule (the turn is ~w2,880).
- **hw155a / b / c** (approaches first + the base one size up, 70c64e5e, jar 12:19; three games from hw154a's d2538 snapshot, `-Days 1300 -Snapshots 300 -Resolution 1920x1080`, 12:19-12:44, no exception; watcher `check-bases.sh`): against hw154a's fall (41 hives at w2,571 -> 17 at w3,766, fleets 53k -> 9k, 56 landings / 42 eradicated, 13 base strikes of ~700 FP, 4 of 53 bases destroyed). **End: a: w3796 hives 36 fleets 21180 humans 32; b: w3853 hives 20 fleets 7401 humans 31; c: w3842 hives 38 fleets 49053 humans 32; ** **c held, a held its hives but not its navy, b fell.** a: hives 41 -> 31 (w3,309) -> 38 (w3,615) -> 36, fleets 50-68k to w3,615 then 50k -> 21k in 150 days with the exchange still positive (+5-19k): the garrisons bled in the daily siege fights ("Off-screen fight over X (daily siege)", ~220 fights w3,600-3,800, hunting fleets of 4 factions) faster than 7k FP/mo rebuilt them, 25 landings / 18 eradicated by w3,615 (hw154a 40 / 29), 12 / 6 more in the last 180 days; c: 41 -> 31 -> 47 (w3,610) -> 38 (a late surge: landings 30 -> 44, eradicated 24 -> 36 in the last window), fleets 50-66k; b: 41 -> 35 (w3,305) -> 23, fleets 69k -> 8.5k from w3,153, 59 landings / 44 eradicated - the hw154a shape, and from w3,600 the exchange went negative (-35k of 45k) where hw154a's never did. **Bases: struck 15 / 20 / 15 times (hw154a 13), mean 1.9-4.4k FP (0.7k), destroyed 8 / 9 / 10 of them (4 of 13) - 53-67% of base strikes kill against 31%; every 4k+ strike at a base killed it, the 300-700 FP ones about half.** The sizing rule is modest (station tiers 120 / 240 / 480 strength: a size-3 base sized as a star fortress adds 240-480), but the approach prongs priced 3-35k FP because `price` adds the faction's whole seen navy shared over its few prongs (Maida FB 35k in b): the campaign launched one approach a pass (c: Tartessus FB 7.1k, Kolasis FB 6.5k, Olinadu FB 2.7k, all destroyed) with the fund at 200-450 after, and in b the four approaches left (7-35k each) were never affordable - 47 fund-waits - while the hold (losing 0.49-1.0) paid 12-27k short to 14 pressed hives from an empty fund. The humans founded 52 / 63 / 62 bases in the window against 8 / 9 / 10 destroyed: ~6 founded a kill. Snapshots `...hw154ad2538hw155[abc]d...`.

- **hw156a / b / c** (founding convoys 4f266636 + 1a5599a2 + 45c9f580 on top of the other session's 2026-10-11 builds - carried provisions 78fac9c0, navy-wide standing upkeep, player outside the opening - jar 13:29; a/b from hw154a's d2538 snapshot as hw155 was, c from AphelionDysnomia hw154c's d2229 save, ~110 days before its opening strike landed; 1,260 days, 13:31-13:52): **the convoy works and changes nothing; the war swung anyway, and the swing is the provisions build's.** Founding convoys: a 55 sailed / 46 landed / 0 lost / 7 short (fights trimmed the kit, 4 fuel-short by 10-70 before the 1.5x trip margin), b 66 / 61 / 0 / 5, c 14 / 13 / 0 / 1; 24 ships and a 30 FP escort each, 9-13 ly, 770-1,060 fuel for the trip beside the kit's 800; the swarm saw them 835 times and 380 raider sorties went out - not one convoy died. Bases founded a 52 / b 68 (hw155 58-67 from the same snapshot), destroyed by strike 8 / 8 (hw155 8-10): the founding pace is unchanged. The two early starts (13:13, 13:18) found and fixed the kit pooling (canFund counted the markets reaching the payer, the convoy loaded from the payer alone) and vanilla's hyperspace fuel burn eating the kit's 800 fuel (14 of 28 kits "short" at 660-740 fuel). **The war:** a 41 -> 49 hives, fleets 52k -> 129k, 21 landings / 14 eradicated (hw155a 36 hives / 21k, 37 landed / 28 eradicated), 7 human colonies lost (Persean 8 -> 3); b 41 -> 41 hives, 79k fleets (hw155b 20 / 7k); c 42 -> 137 hives in 1,260 days, humans 48 -> 6 colonies (hw154c, same seed, no change: 100 hives / 20 colonies at d3,800). Since the convoy left the base count where it was, the swing is the carried-provisions build: human hunts and task forces now sail with a hold and stand down "supplies low" 182 / 230 / 67 times a game (hw155 had no such stand-down), 409-498 restocks at forward bases, sieges called off 98 (hw155a 121), hunting forces mustered 165 (195). A finding for that build's handover (section A, "H should equal W except at an empty depot"): forward bases launch task forces with an empty hold (`Order draw at Satanazes Forward Base: 0 fuel, 0 supplies, hold 0 of 1545 supplies (0 days)`) that stand down at once (`stood down (supplies low, 0 aboard)`), and every `Fleet upkeep` line reads owed (mean 122 of ~300 a line). Open for the user: the convoy is realism, not a lever, unless the raiders are sized to kill one (`ThreatRaiders.detach`); c's steamroll (137 hives, 6 colonies) is the other side of "humans must not win unattended". Snapshots `hw156ad2557..3817`, `hw156bd2551..3786`, `hw156cd2236..3512`; dumps `tools/warsim/validation/hw156a/b/c`.
- **hw157a / b / c** (staged launches 2fc56b73 - an NPC task force, hunt or raid sails only with its full fuel, deposit and hold from its own base, nobody pays toward it remotely; raider margin knob 3; jar 14:24; hw156's three bases, 1,260 days, 14:24-14:50): **the rule holds, and the hold it waits on was priced too low.** Zero-hold draws 0 of 749 / 942 / 1,090 (gs1a 105 of 838); stand-downs "supplies low" 44 / 42 / 84 (hw156 182 / 230 / 67), of which with 0 aboard 1 / 2 / 24 - every one a RELIEF force: `absorb` merged the relief's fleets without their holds (fixed 29b28c9c). Orders held 272 / 276 / 65 (true counts; the quiet log showed 49 / 61 / 4 at 14:33), every one short on the hold alone with fuel and deposit paid, the hold 57-98% of the want: the gate and the planner price it per point at the faction's measured supplies/FP (`ThreatReach.sortieHold`, measured over every homed fleet - convoys and garrisons too), the launch wants the built hulls' own maintenance. Fixed 29b28c9c (jar 14:52): `buildTaskForce` trims the smallest warships to the hold the base paid down to `TRIM_FLOOR` 75% ("Order trimmed at"), the rate is measured on task forces only, the draw log carries built FP vs asked and the hulls' rate vs the measured. Founding convoys: 56 / 59 / 23 sailed, 52 / 54 / 22 landed, **1 / 1 / 0 lost** (hw156 0 of 135) - the margin bites a little; bases founded 61 / 72 / 24, destroyed by strike 0 / 9 / 5. War: hives 41 -> 36 / 41 -> 45 / 42 -> 106 (hw156 49 / 41 / 137), swarm fleets 61k / 89k / 100k; humans a hegemony 8 colonies + 11 links, independent 11 + 14, persean 8 + 9, tritachyon 5 + 15; b hegemony 10, independent 8, persean 3; c persean 0, church 0, hegemony 6, independent 8 - c is the swarm's, a and b hold. Fund left 75k / 25k / 104k. Exceptions 0. hw158 = the same bases on the 14:52 jar, launched 14:52.
- **hw158a / b / c** (hold-trim 29b28c9c on 2fc56b73 - trim the smallest warships to the paid hold, rate measured on task forces, absorb merges holds; jar 14:52; hw156's bases, 1,260 days, 14:52-15:16): **the rate was never the gap - vanilla builds 109-114% of the fleet points asked - and no trimmed fleet sailed.** The draw log's new figures: built 111 / 109 / 114% of asked FP, the hulls' rate 1.12 / 1.12 / 1.03 vs the measured 1.10 / 1.10 / 1.14 supplies/FP/mo - the hold was priced for the FP asked and wanted for the FP built. Trimmed 728 / 481 / 119 (mean 269 -> 224 FP, 83-87%), and every trimmed fleet was then HELD ("2180 of 2696 fuel, 533 of 660 supplies, hold 2771 of 2771"): the trim refunded the deposit share of the hulls left home but the staged check still compared against the untrimmed want - my bug, fixed 15:20 (the want shrinks with the hulls). Held 1,349 / 950 / 217 (unquiet log; Eventide 144, Skathi 110 - a base re-asked every pass), of which short on fuel 659 / 428 / 96, deposit 728 / 481 / 119 (= the trimmed), hold 625 / 472 / 98 (beyond the 75% floor). hw157's "every held order short on the hold alone" was the quiet log's artefact: one line per base per shape. Draws 583 / 609 / 641 (hw157 749 / 942 / 1,090), zero-hold 0; stand-downs "supplies low" 15 / 5 / 36 (hw157 44 / 42 / 84), 0 aboard 0 / 1 / 3 (relief, pre-fix fleets); relief stand-downs 14 / 5 / 36. Founding convoys 48 / 63 / 29 sailed, 48 / 60 / 27 landed, 0 / 1 / 0 lost; bases founded 61 / 66 / 30, destroyed 4 / 10 / 14. War: hives 41 -> 30 / 41 -> 39 / 42 -> 125 (hw157 36 / 45 / 106), swarm fleets 102k / 86k / 92k; humans a hegemony 6 colonies, independent 10, persean 8, tritachyon 5; b 10 / 10 / 7 / 5; c hegemony 5, independent 6, persean 0, tritachyon 1, church 1 - a and b hold with half the hunts launching, c the swarm's. Fund left 14k / 19k / 152k. Exceptions 0. hw159 = the same bases on the 15:20 jar, launched 15:21.
- **hw159a / b / c** (the trim's want scales with the hulls, jar 15:20; hw156's bases, 1,260 days, 15:21-15:46): **staged launches CONFIRMED - trimmed fleets sail, nothing launches short, nothing runs out.** Draws 709 / 925 / 740 (built 106 / 107 / 113% of the FP asked, hulls 1.13 / 1.13 / 1.08 vs 1.12 / 1.15 / 1.15 measured supplies/FP/mo), zero-hold 0; trimmed 236 / 225 / 73 (mean 229 -> 192 FP, 84%) and they sailed; held 448 / 375 / 47, every one short on the hold alone beyond the 75% floor (fuel and deposit 0 short); stand-downs "supplies low" 6 / 9 / 24, ALL relief forces rotating home by rule 4, 0 aboard 0 / 0 / 2; restocked 465 / 336 / 289. Founding convoys 50 / 47 / 36 sailed, 48 / 43 / 33 landed, 0 lost; all convoys lost 6 / 15 / 7 of 852 / 832 / 616 (raider margin 3). Bases founded 55 / 58 / 39, destroyed by strike 5 / 3 / 11. War: hives 41 -> 35 / 41 -> 43 / 42 -> 99 (hw158 30 / 39 / 125, hw157 36 / 45 / 106, hw156 49 / 41 / 137), swarm fleets 95k / 98k / 100k, fund left 2k / 3k / 66k; humans a hegemony 8 colonies + 4 links, independent 8 + 7, persean 8 + 8, tritachyon 4 + 14, church 0; b 10 / 9 / 7 / 5 / 1; c hegemony 6, independent 7, persean 5, tritachyon 2, church 0, diktat 3. OceanPena contested (a trends human, b even), Aphelion the swarm's. Exceptions 0. Open: sieges still pool remote payment (siegeDonors); raiders kill ~1% of convoys; the held-beyond-floor orders (a base's hold short by more than its frigates free).
- **hw160a / b / c** (random seeds from day 0 again, the user 2026-10-11 16:30 "random seed test", on the staged-launch build as hw159 ran it - jar rebuilt 16:34 from d7945902; `-Base "hw160a=save_OceanPena_...;hw160b=save_ZhiFarah_...;hw160c=save_AphelionDysnomia_..."`, `-Days 3800 -Snapshots 300 -Resolution 1920x1080`, 16:34-17:19, 84-85 days a minute, no exception, watcher quiet on the healthy-game signals ignored). Question: does the build that held hw156's bases (hw159) also win fresh sectors, against hw154 (b 71 / c 100 won, a 13 of 44 lost on the ground)?
  **Read (17:25): all three better than hw154; b and c the swarm's, a holds at its peak.** War opened at w2,027-2,074 (hw154 ~d2,330), 2 prongs of ~8.2k on the Luddic Church in a and b. **a (OceanPena) 44 hives at the end = its peak** (hw154a: 13 of 44), humans 34 colonies (hegemony 7, independent 12, Tri-Tachyon 5, Persean 5, Sindrian 3, Church 2), 53 forward bases; 45 hives eradicated on the ground w2,400-3,700 (6 / 12 / 12 / 12 / 3 a 300-day bin, by Tri-Tachyon, Sindrian, Persean, Independent fronts) but 41 founded over the same span, fleets 153k FP, exchange +6k of 180k a year, stance PRESS<->EXPAND at the end, losing pressure 0.00, fund 12-21k after launches; supplies-bound (stock ~0 on +111k/mo, 50k away), fuel idle at 995k. Contested, not falling - the ground war still kills a hive a month. **b (ZhiFarah) 119 hives** (peak 130; hw154b 71), humans 16 colonies, Church and Tri-Tachyon all but gone, 57 strikes; swarm supplies-bound (stock ~0-18k on +138k/mo), fuel 1.45M idle, banked 155k. **c (AphelionDysnomia) 148 hives** (peak 149; hw154c 100), humans 4 colonies (hegemony 3, independent 1), 130 strikes, councils "outmatched" at the end; supplies 5k on +124k/mo, fuel 1.5M idle. Snapshots every 300 war days a game (`save_OceanPena_...hw160ad3786` the latest of a).
  Open (unchanged): the idle fuel / supplies-bound navy on every sector (b/c 1.4-1.5M fuel, stock ~0); a's ground losses (a hive a month to 4-7k flotillas, the hw154a pattern at a rate the founding now outruns). The user's call whether a's "holds at 44" counts as won or stays the test bed (`failing-run-is-the-checkpoint`).

## 44. hw161 - the orbit-contest build on random seeds (2026-10-12)

- **hw161a / b / c** (random seeds from day 0 as hw160 ran them - a OceanPena, b ZhiFarah, c AphelionDysnomia - on the 2026-10-12 18:21 jar (f82e1dd3: starved guns weighed, the swarm's orbit contested by weight, proportional bombardment paid in fuel, reinforcements engage on arrival; `handover-2026-10-12-orbit-contest-testing.md`), `-Days 3800 -Snapshots 300 -Resolution 1920x1080`, 19:01-20:04, no exception; watcher signals all hw160-baseline (STARVE, hoard in b as hw160b at the same clock, broke = supplies-bound, starved c 10k FP vs hw160b 21k); check `reads/check-orbit.sh`). Question: what the build does to the NPC war against hw160 (44 / 119 / 148 hives, humans 34 / 16 / 4).
  **Read (20:05): a better than ever, c the swarm's and 200 days behind its opening, b LOST its expansion to two of the build's own changes.** End: **a 76 hives (= peak) / 33 colonies** (hw160a 44 / 34), **b 41 (peak 51) / 40** (hw160b 119 / 16), **c 130 (= peak) / 18** (hw160c 148 / 4; opened w2,288 vs 2,074 and tracked ~20 hives behind from there). War opened w2,034 / 2,210 / 2,288.
  **The build's signals.** (A) Weighed guns: pairing each `Blockade ... cut 100%` with the next hive `siegeSlice`, hw161 defence ~2.1k with return fire on 81 of 82; but hw160's old jar already fired back on 85 of 109 at 1.5-2.9k - NPC sieges were never met by silent guns from day one (most NPC hives import no metals/machinery, or vanilla's monthly update lags the cut), the change shows only at the margin; the user's observation is the imported-input case. (B) Proportional bombardment runs at the designed rate on every logged day (marines/day 0.043-0.047 x FP, 0 lines outside 0.033-0.05): bombard days 175 / 282 / 46, fronts ground out 7 / 18 / 2, longest a front stood 26 / 52 / 17 d; hives eradicated on the ground 11 / 28 / 2 (hw160 45 / 4 / 5). Reinforcements engaged on arrival 3,445 / 1,729 / 1,506 times.
  **Finding 1 - b: the bombardment drank the founding fund.** hw160b's fuel climbed 12k -> 611k -> 1.0M -> 1.8M from w3,000 and its hives 44 -> 66 -> 106 -> 130 on it (founded 135). hw161b paid **1,122k fuel** to bombardment (per 300 d 47k / 150k / 287k / 369k / 270k; 230 days held "no fuel"), stock 740-969 from w3,300, hives 46 -> 42 -> 41, founded 70, strikes in the last 600 d 4 + 8 (hw160b 33 + 13). a paid 571k of a stock that still reached 459k and founded 87; c 151k (stock 1.74M). 2.86 fuel/FP/day at 1.4-1.8k FP over an orbit is 4-5k a day, a founding kit every four hours. **Fix proposed:** the bombardment pays from the budget the fund and the founding do (held while a seeding is held for fuel, S6; priced against the posture's spare like a prong); a lower rate or per-day cap is the fallback. The 19:20 jar (333c0840, a carried 10-day hold reloaded only at an arming port) bounds the spend where the hive's port is down or cut, not where it stands - to measure (hw162). Also: the fuel census cannot show the bombard spend (`ThreatFuel.monthSummary` brackets purposes for supplies only, `PURPOSES` lacks "bombard"; the key is never zeroed) - add it.
  **Finding 2 - the arrival engagement feeds reinforcements into the daily siege grinder.** `ThreatColonyManager.engageOnArrival` holds a reinforcement unseated on ORBIT_AGGRESSIVE while any hostile FP is over the hive. Outweighed engagements (N < H) 2,420 / 1,287 / 1,119 at a median 6% / 15% / 16% of the hostile weight (339k / 177k / 135k FP thrown in). Reinforcement FP that reached hives 491k / 640k / 520k (hw160 365k / 354k / 375k); daily-siege fights 580 / 768 / 320 (hw160 315 / 324 / 132), swarm FP lost in them 143k / 226k / 54k (116k / 58k / 20k) - b four times, 8-10 Threat fleets a fight against 2. Epsilon Prisma II: 186 engagements, 124 garrison fleets fabricated, 98 blockade lines. Not a miscount (`ThreatPosture.boundFor` counts engaged swarms): they die, the deficit reopens, the feed sends again - "rally only if enough" never applies to the garrison feed. Not traced: `ThreatPosture.defenders` weighs engaged and seated swarms alike, so why seated arrivals died slower in hw160 (a seated swarm may be withdrawn or recycled where an engaged one holds "defending the hive" for ever). **Fix proposed:** engage on arrival only where it was built for - the player holding station (`ThreatBlockade.playerHoldsStation`), NPC-siege arrivals seated as before; and the feed under a siege gated by the enough rule. Fleet exchange negative all run in every game (a -29k of 223k/yr at the end; hw160a +6k).
  Snapshots every 300 war days (`save_OceanPena_...hw161ad3761` the latest of a, `...hw161bd3119`, `...hw161cd2810`); dumps `tools/warsim/validation/hw161a/b/c`; findings file in the session scratchpad.

## 45. hw162 - both fixes and the carried hold, from hw161's pre-war snapshots (2026-10-12)

- **hw162a / b / c** (jar 20:17 = the 19:20 carried hold (333c0840) + hw161's two fixes (1b849aad: NPC-siege arrivals seated, the ordnance's founding budget, fuel census by purpose); the user: "both fixes and can we skip the seed phase and jump right to first strike" - `-Bases` from hw161's snapshots before each opening strike, a `...hw161ad1927` (opened w2,034), b `...hw161bd2202` (w2,210), c `...hw161cd2186` (w2,288); `-Days 1900 -Snapshots 300`, 20:17-20:57, no exception, watcher on the four baseline signals ignored). Question: does b (hw161 41 hives, hw160 119) recover with the arrivals seated and the ordnance budgeted?
  **Read (21:00): all three the swarm's; b recovered to 78 at hw161's clock (41), c 192 (130), a 70 (76).** At the w3,600-3,899 bin (hw161's end): **a 70 / b 78 / c 192** hives (hw161 76 / 41 / 130; hw160 43 / 130 / 149); at their own ends (a w3,839, b w4,122, c w4,101) 70 / 79 / 208, humans 35 / 37 / 5 colonies. Engagements 0 / 0 / 3 (fix 1). b founded 84 (hw161b 70, hw160b 135) on a fuel stock that ran 53k -> 125k -> 3k -> 0 -> 27k -> 17k: **the bombardment still drinks b's fuel** - 821 bombard days, 1.63M fuel fired, 1.85M loaded into holds (439 loads, 950 port rearms, 700 rearm trips) on +147k/mo; the budget keeps a founding's fuel, not the stock. c: 57 loads / 736k fuel into holds, 0 bombard days, fuel 1.09M at the end - the loads are strike flotillas' 10-day holds for human-world sieges (the old per-day payOrdnance paid as it went), nothing returned them: **the hold comes home** built as `ThreatGroundFronts.HoldRefund` (a fleet despawned any way but destroyed in battle deposits its hold; jar 21:00), hw163 the trial from the same snapshots.
  **The daily siege grinder is the humans' size, not the arrivals.** Daily-siege fights / swarm FP lost: b hw160 324 / 58k, hw161 768 / 226k, hw162 732 / 202k with 0 engagements - the attacker's mean weight 553 FP (hw160b) -> 984 / 1,183 and siege launches 955 -> 2,171 / 2,395: the 2026-10-12 human-side build ("a colony sails its own hulls plus what is staged over it", `ThreatFleetOrders`) sieges twice as often at twice the weight, and the hives' garrisons pay for it (hives eradicated b 39 vs hw160b 4). a: 315 / 116k -> 562 / 181k at the same attacker weight (1.1-1.25k); c 132 / 20k -> 88 / 12k. The swarm still wins b on hives founded (84) against hives eradicated (39). For the user: the human sieges' new weight is the lever if b's 37 colonies (hw160b 16) read as too strong; the hold rule, with the refund, is the fuel lever.
  Fuel census now reads the purposes: b's last month `spent 134647 [other 60973, bombard hold 73673]` on +147k - half the income into holds.
  Snapshots `...hw161ad1927hw162ad2886`, `...hw161bd2202hw162bd...`, `...hw161cd2186hw162cd3109`; dumps `tools/warsim/validation/hw162a/b/c`.

## 46. hw163 - the hold refund, same snapshots (2026-10-12)

- **hw163a / b / c** (jar 21:00 = hw162's jar + `ThreatGroundFronts.HoldRefund`; the same three pre-war snapshots as hw162, `-Days 1900 -Snapshots 300`, 21:00-21:49, no exception; watcher signals baseline plus one `ref` - a's fuel stock at 0 at w3,000 refused a 12k prong its day, hw162a was at 6k there). Question: what the refund does to the fuel curves against hw162.
  **Read (21:55): the refund accounts as designed, the war diverged far beyond it - a single trial per build cannot read a fix of this size.** Refunds a 106 / 389k fuel, b 435 / 670k, c 165 / 634k; lost with the fleet 101 / 437k, 166 / 227k, 74 / 272k; first loads 1.12M / 1.39M / 1.34M, fired 575k / 1.46M / 379k. **Hives at hw161's clock a 62 / b 52 / c 107 (hw162 70 / 78 / 192), at the end 62 (peak 65) / 43 (peak 72) / 108 (peak 119)**, humans 35 / 42 / 29 colonies; hives eradicated on the ground 25 / 64 / 21 (hw162 6 / 39 / 2). b peaked 70 at w3,000 (hw162b 62) and fell from there with its fuel at 0-58k and founding 23 -> 12 -> 12 -> 6 -> 7 a bin. **c is the tell:** the humans besieged it 14x more than in hw162 (daily-siege fights 1,233 vs 88, siege launches 2,696 vs 962, completed 47 vs 4, landings 32 vs 2) on the same seed, snapshot and jar but the refund - which cannot reach the human planner. The war's shape from a snapshot is chaotic (hw119-hw120's lesson on the old sector: 89 / 21, 49 / 33, 44 / 32, 151 / 6 on one build): one game a snapshot reads the opening, not the fix. **hw164 = hw163 repeated unchanged** (launched 21:53) to size the variance; a fix is read on two or more games a snapshot from here.
  Fuel income at the end a +182k / b +118k / c +163k (hw162 +157k / +147k / +126k) - the refund's negative demand note (`ThreatFuel.deposit`) did not starve the plants. b's bombardment still fires 1.46M (hw162b 1.63M) - the fuel lever stands open for the user.
  Snapshots `...hw161a d1927hw163ad...`, dumps `tools/warsim/validation/hw163a/b/c`.

## 47. hw164 - hw163 repeated unchanged (2026-10-12)

- **hw164a / b / c** (jar 21:00, the same three pre-war snapshots, nothing changed from hw163; `-Days 1900 -Snapshots 300`, 21:53-22:38, no exception, watcher on the five baseline signals). Question: how much two games from one snapshot on one jar differ - the size of the noise a fix must beat.
  **Read (22:45): the swarm's, all three, and b landed 88 hives from hw163 on nothing but the dice.** At hw161's clock **a 54 / b 118 / c 149** (hw163 62 / 52 / 107; hw162 70 / 78 / 192; hw161 76 / 41 / 130), at the end 54 / 131 / 169, humans 30 / 36 / 5 colonies, hives eradicated 16 / 21 / 4 (hw163 25 / 64 / 21). Same jar, same snapshot: **b 43 vs 131, c 108 vs 169, a 62 vs 54** - the spread between two games of one build is as large as every build-to-build difference measured today, so hw163's fall was noise and the refund jar (21:00) stands. The refund: 154 / 201 / 67 holds home with 654k / 777k / 512k fuel, 49 / 62 / 11 lost with destroyed fleets; fired 753k / 1.15M / 59k. a's fuel went 0 at w2,700-3,000 again (hw162a 6k, hw163a 0-5k) and recovered to 947k; b's sat at 0-4k at w2,400 and the end, 240-453k between; c idle at 1.08M. Three games of one snapshot (hw162-hw164): a 70 / 62 / 54, b 78 / 43 / 131, c 192 / 108 / 169 - the user's call how many games a build earns from here (two a snapshot was the rule set after hw163; the spread says three).
  Dumps `tools/warsim/validation/hw164a/b/c`.

## 48. hw165-hw171 - seven overnight rounds on the hold-refund jar, no changes (2026-10-12/13)

- **hw165-hw171** (jar 21:00 = 7ae11bf2's hold-refund jar, nothing changed; the user 22:50: "run random seed tests overnight ... each round different seed, another session will review results in morning"; driver `scratchpad/overnight/run-overnight.ps1`, each round three games from day 0 (`-Base`) `-Days 3800 -Snapshots 300`, 22:56-05:59, seven rounds of 56-63 min, **no exception in 21 games, every game reached w3,800**; dumps `tools/warsim/validation/hw165a..hw171c`, snapshots `save_<Sector>_<id>hw<tag>d<war>` every 300 war days, digests `%TEMP%\threatinc-tests\digest-hw16*.txt`). **Deviation from the ask:** no new sector could be generated (the new-game screens need the foreground and the user's console held it), so the rounds alternate the six pristine sectors on disk - odd rounds AmaruDugas / PoseidonDeimos / AresDaniels, even rounds OceanPena / ZhiFarah / AphelionDysnomia - rotating the letters; "different seed" is the game dice only, each sector played 3-4 times. Question: the current jar's baseline on unattended random games.
  **Read (2026-10-13 morning): the swarm's in 12 of 21, contested in 4, stalled or falling in 5 - and the five share one mechanism: where the humans land on hives in volume, the swarm's orbit bombardment of the landed fronts drains its fuel to 0 through the 10-day holds, founding stops, and the ground eradications then outrun it.** Hives at w3,800 (peak in brackets where passed) / human colonies (36-48 at the start):

  | round | a | b | c |
  |---|---|---|---|
  | hw165 | AmaruDugas **126** / 17 | PoseidonDeimos **106** / 28 | AresDaniels **115** / 30 |
  | hw166 | OceanPena **75** / 15 | ZhiFarah 80 / 34 | AphelionDysnomia **211** / 1 |
  | hw167 | PoseidonDeimos 61 / 33 | AresDaniels 75 (75 at m113) / 37 | AmaruDugas **147** / 5 |
  | hw168 | ZhiFarah **100** / 30 | AphelionDysnomia **99** / 27 | OceanPena **91** / 6 |
  | hw169 | AresDaniels **90** / 16 | AmaruDugas **116** / 2 | PoseidonDeimos 80 / 37 |
  | hw170 | AphelionDysnomia 93 (95) / 31 | OceanPena 72 / 43 | ZhiFarah **118** / 30 |
  | hw171 | AmaruDugas 69 (92) / 33 | PoseidonDeimos 59 (67) / 38 | AresDaniels 87 (90) / 33 |

  Bold = the swarm's (hives still climbing in the last 12 months, humans under 31 colonies, or both): 12. Contested (hives 61-80, still climbing, humans 33-43): hw166b, hw167a, hw169c, hw170b. Stalled or falling (peak passed): hw167b, hw170a, hw171a, hw171b, hw171c - by the standing rule (humans must not win unattended) these five are the broken ones at w3,800, hw171a and hw171b outright (92 -> 69 and 67 -> 59 hives).
  **The sector is not the seed.** AmaruDugas 126 / 147 / 116 / 69, PoseidonDeimos 106 / 61 / 80 / 59, AresDaniels 115 / 75 / 90 / 87, OceanPena 75 / 91 / 72 (hw160a 44, hw161a 76), ZhiFarah 80 / 100 / 118 (hw160b 119, hw161b 41), AphelionDysnomia 211 / 99 / 93 (hw160c 148, hw161c 130): one sector on one jar spans 59-126, as wide as the whole table - hw164's lesson (one build, one snapshot, b 43 vs 131) holds from day 0 too. War openings w1,896-2,468, the late openers (hw168b w2,468, hw170c w2,391, hw167c w2,344) no worse off. On the two sectors hw160/hw161 played, this jar is no worse than hw160 and better than hw161 on ZhiFarah.
  **The mechanism, hw171a as the clean case.** Hive siege slices by month bin (to m75 / m76-100 / m101-112 / m113+): 0 / 158 / **975** / 261 - the humans' landing wave came at w3,000-3,350. The swarm answered from orbit: 519 bombard days (`Swarm bombards the ... front`), 922k fuel fired; holds loaded 1.23M at first use (349 `sails armed`) and reloaded 996k at port (867 `rearms`), 639k came home (238 `home with its ordnance`), 253k lost with destroyed fleets (97). Fuel stock 189k (m75) -> 631k (m100) -> **3k (m112) -> 3k (end)**; the last month spent 125k on +123k income, 96k of it `bombard hold`; 29 days `held: no ordnance aboard (port cannot arm)`, `sends held 46` (seedings waiting on the stock). Fabrication Cores destroyed by human fronts 2 by m100, 17 by m112, **32 at the end** - 30 of 32 after the stock emptied - against 69 hives founded; hives 77 (m100) -> 80 -> 69. The same shape: hw167b 485 bombard days / 1.46M fired, holds 2.35M + 1.07M rearmed, 770k home, 545k lost, cores 9 -> 23, peak 75 at m113; hw170a 292 days / 677k, holds 1.48M + 470k, fuel 16k at the end, cores 2 -> 21; hw171b 138 days, fuel 8k, cores 0 -> 11; hw171c 211 days, fuel 167k and supplies 31, cores 1 -> 10. Price: hw171a fired 922k fuel to grind out 13 fronts - 71k a front (hw167b 56k) where a seed carries 800 fuel. Every stalled game ended with the stock at or under 170k; the games still climbing on heavy bombardment did it on the largest incomes (hw165c 356 days, 850k fired, 2.3M loaded - 115 hives on +178k/mo, stock 730k; hw170c 385 days - 118 hives on +128k/mo but stock 41k and 23 `held` days, heading the same way). The quiet winners barely bombarded: hw165a 67 days / 195k fired, stock 2.17M, cores 4; hw166c 14 days, 942k, cores 0; hw169b 2 days, 2.63M, cores 1; hw167c 0 days, 1.75M, cores 0.
  **For the user (strategy before knobs; the fuel lever hw163 left open).** O1, recommended: the bombardment is budgeted the way the navy is - a hive's port arms a hold, and a fleet fires, only from the fuel above a founding reserve sized to the seedings held this month (`ThreatGroundFronts.bombardReserve` today keeps one founding's fuel, not the stock; the S6 rule applied to the ordnance as a whole); the landed fronts are met on the ground while the stock is short, and the spread - the swarm's recovery (hw150's lesson) - never starves for guns. O2: fire only where it is decisive - a front the garrison outweighs is left to the ground, the bombardment goes to fronts the garrison cannot hold, so the 71k-a-front days stop. O3, the knobs: `threatinc_swarmBombardFuelPerFPDay` (2.86) and `threatinc_swarmBombardHoldDays` (10) - half either halves the drain and changes nothing in shape. Measured against this table from the same six sectors, three games a sector (hw164's rule: the dice are as big as the fix).
  Tools: `reads/fuelseries.pl` fixed for the bracketed fuel census (it printed only the pre-war rows since 1b849aad); `reads/check-orbit.sh <tag>` reads a round. The 2026-10-01 sectors PoseidonDeimos and AresDaniels ran clean on the current jar.

## 49. hw172 - guns while the fuel is good, soldiers while it is not, from the fallen games' snapshots (2026-10-13)

- **hw172a / b / c** (jar 07:35 = 199ee28c: a bombard hold loads only from the fuel stock above `swarmBombardReserveMonths` (1) of the hive's fuel income plus the founding kit, and a swarm over its own besieged hive that the stock would not arm breaks up ships into hive troops; `ground-war-orbit-control.md` "Guns while the fuel is good". The user's rule, 07:10, after the hw165-hw171 read. Per "the failing run is the checkpoint": `-Bases` from the w2,850 snapshots of the three games that fell - a `...hw171ad2829` (AmaruDugas, hw171a 92 -> 69), b `...hw171bd2861` (PoseidonDeimos, hw171b 67 -> 59), c `...hw167bd2850` (AresDaniels, hw167b peak 75 at m113); `-Days 1000 -Snapshots 300`, 07:37-08:02, no exception; the watcher's hoard / nowar / starve / humans / starved / broke signals are all snapshot-start or baseline noise, ignored; check `reads/check-breakup.sh`). Question: does the fuel-or-ships rule hold the three games the holds drained?
  **Read (08:05): all three ended above their source game, and the mechanism did what it says - but only a mattered to it; b and c never went under the reserve.** At the end (w3,850-3,870): **a 80 hives (peak 91) / 32 colonies** (hw171a 69, peak 92 / 33), **b 72 (= peak) / 37** (hw171b 59, peak 67 / 38), **c 87 (= peak, climbing) / 36** (hw167b 75 / 37). Per 300-day bin from the snapshot, hives / fuel / cores destroyed: a 71 / 548k / 0 -> 91 / 130k / 4 -> 81 / 140k / 11 -> 80 / 146k / 4 (hw171a 69 / 602k / 1 -> 92 / 568k / 3 -> 78 / 36k / 17 -> 69 / 2k / 10); b 56 -> 69 -> 67 -> 72 on 483k / 474k / 206k / 395k, cores 0 / 1 / 5 / 0 (hw171b 56 -> 67 -> 61 -> 59 on 512k / 454k / 0 / 8k, cores 0 / 0 / 9 / 2); c 63 -> 76 -> 85 -> 87 on 501k / 822k / 596k / 266k, cores 2 / 4 / 4 / 3 (hw167b 65 -> 71 -> 74 -> 75, cores 4 / 4 / 6 / 5).
  **a is the evidence.** The stock sat pinned at the reserve from w3,300 (76-96k against a 69-96k reserve; 85 loads cut short, "fuel stock 96000 under the reserve 96000"), never at 0 (hw171a 2-3k from m112); 40 break-ups, 7,261 FP into 9,020 hive troops (21 in w3,300-3,599, 19 after; largest pool 998), the fronts they met 553-1,038 marines; the hives' counter-attacks retook 33 strata (hw171a also 33); Cores destroyed 19 against hw171a's 31 over the same days under heavier sieges (hive slices 1,596 vs 1,394 whole-game); hives 91 -> 80 against 92 -> 69; `sends held 3` at the end (hw171a 46) - the founding flowed. Holds: 301 loads (907k) + 1,159 rearms (719k), fired 761k over 322 days, 401k home, 234k lost. A dry fleet over a hive whose counter-attack already beats the front breaks nothing ("held: no ordnance aboard ... stock 87847 / reserve 96000" with no break-up: `hiveTroopNeed` 0) - the design.
  **b and c read the dice.** b's stock crossed the reserve once (1 break-up, 290 troops) and ended at 395k; c never did (0 break-ups, stock 267k-864k, 2.0M loaded + 0.66M rearmed, 739k home, 1.1M fired over 297 days, 17 fronts ground out) - their gains over hw171b / hw167b (+13 / +12 hives) are the spread hw164 measured, not the rule. **hw173 = hw172 repeated unchanged** (launched 08:06) to size it; three games a snapshot is the rule from here.
  For the user: the reserve depth (one month of income) was my call. At it the stock in a sat at the reserve for 550 days - the bombardment spends every fuel above it, so the founding lives on the month's income and nothing more banks. A deeper reserve (2-3 months) shifts the balance further to soldiers; `threatinc_hiveBreakUpEnabled` off restores the dry-and-wait of hw171.
  Snapshots `...hw171ad2829hw172ad3465` (the latest of a), `...hw171bd2861hw172bd3484`, `...hw167bd2850hw172cd3470`; dumps `tools/warsim/validation/hw172a/b/c`.

## 50. hw173 - hw172 repeated unchanged (2026-10-13)

- **hw173a / b / c** (jar 07:35, the same three w2,850 snapshots as hw172, nothing changed; `-Days 1000 -Snapshots 300`, 08:03-08:28, no exception; watcher on hoard / nowar / starve / humans / starved / broke / hulls, all baseline). Question: how much of hw172's gain is the dice.
  **Read (08:35): two games a snapshot, six of six above the source game, and a - the one game the rule touches - is the swarm's twice over.** At the end: **a 108 hives (peak 109, climbing) / 26 colonies** (hw172a 80, hw171a 69), **b 82 (= peak) / 30** (hw172b 72, hw171b 59), **c 87 (peak 87) / 37** (hw172c 87, hw167b 75). Per bin, hives / fuel / cores / break-ups: a 74 / 562k / 0 / 0 -> 83 / 99k / 7 / 29 -> 100 / 127k / 2 / 34 -> 108 / 288k / 5 / 1 (hw172a 71 -> 91 -> 81 -> 80, cores 0 / 4 / 11 / 4; hw171a 69 -> 92 -> 78 -> 69, cores 1 / 3 / 17 / 10); b 56 -> 64 -> 74 -> 82 on 492k / 286k / 116k / 396k, cores 0 / 1 / 2 / 1, break-ups 0 / 0 / 3 / 0 (hw172b 56 -> 69 -> 67 -> 72; hw171b 56 -> 67 -> 61 -> 59); c 65 -> 79 -> 83 -> 87 on 495k / 396k / 798k / 633k, cores 1 / 2 / 2 / 4, no break-up (hw172c 63 -> 76 -> 85 -> 87; hw167b 65 -> 71 -> 74 -> 75).
  **a, twice.** The rule fired in both games: hw173a 64 break-ups, 11,575 FP into 11,260 hive troops (29 in w3,000-3,299, 34 in w3,300-3,599, 1 after - the wave met and over), stock pinned at the reserve 66-128k (16 loads cut short, 21 held days) and climbing to 288k once the landings stopped; Cores destroyed 14 (hw172a 19, hw171a 31); `sends held 0` at the end. Holds 292 loads (862k) + 920 rearms (674k), fired 767k over 374 days, 328k home, 191k lost. The two games differ by 28 hives at the end (80 / 108) on the same snapshot and jar - hw164's spread - but both held what hw171a lost, and both did it with the stock never at 0.
  **b and c are the dice, consistently up.** b 72 / 82 against 59 on 1 and 3 break-ups (its stock dipped under the reserve for one bin), c 87 / 87 against 75 on none (stock 266k-864k, 1.5-2.0M loaded, 0.57-0.74M home, 0.9-1.1M fired). The reserve never bound them, and hw167b / hw171b ran on the same jar but for the reserve and the break-up, so their +13 / +23 and +12 / +12 are the spread between games, read as such.
  **For the user:** by "the failing run is the checkpoint" the three games are the swarm's on this build (all climbing at the end, humans 26 / 30 / 37); the next read is random seeds from day 0 against the hw165-hw171 table (12 / 4 / 5), three games a sector. Open: the reserve depth (one month of income, mine); the human sieges' weight (hw162's lever) untouched.
  Snapshots `...hw171ad2829hw173ad...`, dumps `tools/warsim/validation/hw173a/b/c`.

## 51. hw174-hw179 - random seeds from day 0 on the fuel-or-ships jar (2026-10-13)

- **The batch** (jar 08:38 = 56d9985b: 199ee28c's fuel-or-ships rule + the break-up notice; nothing changed; the user ~11:20 "can you run tests", naming a `handover-2026-10-13-testing.md` that was never written, so s50's next step). Six rounds of three games from day 0 (`-Base`), `-Days 3800 -Snapshots 300`, driver `scratchpad/seeds-hw174/run-seeds.ps1` (s48's overnight driver, six rounds): even rounds AmaruDugas / PoseidonDeimos / AresDaniels, odd rounds OceanPena / ZhiFarah / AphelionDysnomia, letters rotated so each sector runs three times, once a letter. Watcher `reads/watch.sh` ignoring hoard / starved / broke / hulls / humans (s48 baseline), with a check file flagging a fall (hives under 80% of a 40+ peak) or a dry stock (fuel under 1k after w2,500). Question: s48's table (12 swarm / 4 contested / 5 stalled) on the jar that keeps the fuel off 0.
- **hw174** (a AmaruDugas, b PoseidonDeimos, c AresDaniels; 11:23-12:22, no exception, no signal). End w3,810-3,824: **a 94 hives (peak 104) / 35 colonies**, **b 90 (= peak) / 29**, **c 111 (= peak) / 21** - against the same sectors in s48 (AmaruDugas 126 / 147 / 116 / 69, PoseidonDeimos 106 / 61 / 80 / 59, AresDaniels 115 / 75 / 90 / 87): b and c the swarm's and climbing, a past its peak by 10. The fuel stock never went to 0 after the opening in any game (end 79k / 62k / 249k; lowest late bins a 7k at 38 hives, b 15k at 60). **The break-up runs at scale on day-0 games**: a 241 break-ups, 42.9k FP into 43.6k hive troops (hw173a 64), 240 loads cut short by the reserve; b 102 / 17.3k FP; c 35 / 4.6k. **a fell on the ground, not the fuel**: 1,557 hive siege slices, Cores destroyed 29 (hw171a 32) with the stock at 79-140k and 0 seedings held - the human sieges' volume (hw162's lever, untouched) is what a hive count past its peak now reads, the fuel mechanism of s48's five is gone from this game. b held 110 seedings at the end on 62k fuel (+106k/mo, spent 149k) - founding waits on the stock while it climbs. Holds: a fired 769k over 526 days (hw171a 922k / 519), b 264k / 147, c 239k / 108.
- **hw175** (a OceanPena, b ZhiFarah, c AphelionDysnomia; 12:23-13:21, no exception). End w3,812-3,830: **a 60 (= peak, climbing) / 29 colonies**, **b 55 (peak 68) / 43**, **c 153 (= peak) / 5** - s48: OceanPena 75 / 91 / 72, ZhiFarah 80 / 100 / 118, AphelionDysnomia 211 / 99 / 93. c the swarm's (1.62M fuel idle, no break-up); a contested and climbing (57 seedings held on 187k fuel); **b fell, and on the ground again**: peak 67-68 at w3,000, then 67 -> 55 with the stock 14k -> 160k -> 22k -> 58k (never 0 after w3,000; one census at 778 on the climb), supplies piling 20k -> 139k, Cores destroyed 17, 829 hive siege slices, 216 break-ups (37.7k FP into 32.7k troops, 150 held-no-ordnance days, 66 with a break-up) against humans that held 43 colonies. b's fuel income ran +22-34k/mo through w2,700-3,000 (a 72k, c 98k at the end) and reached 90k only as it fell. **b is also the game whose opening split**: its campaign priced 6 prongs, the opening bar refused the now-prong in the pass (silently) and the first three held ones on their days, two sailed (`facts.md` "four of hw175b's six opening prongs"; corrected by the Fable review, which also found hw163a's refusal was a fuel gate - 1 of 48 games) - whether the split cost b anything is not readable from one game. The check written for the fix (`scratchpad/seeds-hw174/check-opening.sh`) then found **the silent now-prong drop in 13 of 51 games hw160-hw176** (hw174a among them: 0 now + 1 of 2, the opening 8k instead of 16k) - since the 40k bar, a quarter of the openings sailed at half their priced weight, s48's table included. Fixed after hw176 (the user, on the review): hw177-hw179 run on the fixed jar. Kin of it, not fixed: hw176a's one held prong refused at w~3,600 by the fuel gate ("the fuel stock does not pay the passage of 16880 FP over 5 ly", 37k in stock) - its own priced fuel came back that day, but the stock it reads is net of its siblings' held fuel, as the bar read the fund (hw163a's one refusal the same); proposed: a held prong's passage counts as prepaid, as its trip supplies already do (`ThreatReach.setPrepaid`). For the user.
- **hw177, first read of the opening-bar fix (jar 14:18).** The openings sail whole: a 2 now + 4 to follow of 6 planned with the fund left at 12.9k (the bar would have refused every prong), b 1 + 1 of 2, c 1 of 1, no "waits to open the war" line in any game. But b's held second prong (Gilead, 33 ly) was then refused on its day by the fuel gate at 112k stock - with the now-prong sailing, the fuel kin above now reaches the opening. Its mechanism: the pass deducts `p.fuel = ThreatFuel.passage(plan.fp)` at the priced size and returns it on the day, but `stagedPlan`'s gate (`!pricing && !ThreatFuel.canPay(passage(plan.fp ...))`) re-reads the whole passage against a stock the other spenders have drawn meanwhile; the launch itself already pays `min(stock, passage)` (`IncursionManager` launch, ~line 1249). Proposed: for a priced prong (`pricedFP` set) the gate passes - its fuel came back that day - and the launch pays what the stock holds, as for its supplies. **Built for hw179 as a gate at the priced size, not a skip** (Fable's review, the user 15:20): `stagedPlan` checks the round trip of min(plan, `pricedFP`) - hw177b priced 8,019, planned 8,484 on its day, refused short by 118 fuel - so a prong still waits if the stock is genuinely drained; `launchStrike` pays min(stock, passage) of the day's size as before.
  End (14:18-15:00, no exception; b's one fuel refusal the only one): **a ZhiFarah 89 (= peak) / 21 colonies**, **b AphelionDysnomia 125 (= peak) / 10**, **c OceanPena 47 (peak 49) / 32** - a and b the swarm's; c the lowest OceanPena yet (s48 75 / 91 / 72, hw175a 60) and **flat from w~3,000 on idle stock**: hives 46 -> 47 -> 49 -> 47 over the last 900 days while the fleets grew 58k -> 113k and fuel recovered 73k -> 347k on +126k/mo, 49 seedings held at the end, Cores destroyed 12, 64 break-ups. Not the fuel failure (stock never 0 after the climb) and not only the ground: growth went to the navy while the founding waited; to read after the batch (why a seeding is held on 346k fuel and 28k supplies) - from the chest-full arm of the founding check first (F1, `chest-counts-supplies-f1`: the chest read full with supplies income equal to spend), not the S6 founding budget, whose kit the free supplies cover (Fable's review).
- **hw176** (a PoseidonDeimos, b AresDaniels, c AmaruDugas; 13:18-14:18, the last round on the 08:38 jar; no exception; one held prong refused by the fuel gate in a, below). End w3,813-3,819: **a 89 (= peak) / 27 colonies**, **b 130 (= peak) / 13**, **c 126 (= peak) / 6** - all three the swarm's and climbing. a carried the war on the ground and held it: 1,622 hive siege slices (hw174a 1,557), 204 break-ups (27.7k FP into 24.6k troops), Cores destroyed 9 (hw174a 29), fuel 208k at the end. b and c barely besieged (83 / 200 slices, no break-up), c 1.89M fuel idle. b's opening dropped two of six prongs silently (below).
- **hw178** (a AresDaniels, b AmaruDugas, c PoseidonDeimos; 15:00-15:41, the opening-bar jar 14:18; no exception, no refusal): openings whole (a 2 + 4 of 6, b 1 + 3 of 4, c 1 of 1; no "waits to open the war"), 23 / 33 / 18 held prongs sailed, 0 refused. End w3,816-3,838: **a 112 (= peak) / 19 colonies**, **b 137 (= peak) / 1**, **c 98 (= peak) / 25** - all three the swarm's, each the best or second-best of its sector (AresDaniels s48 115 / 75 / 90 / 87, hw174c 111, hw176b 130; AmaruDugas 126 / 147 / 116 / 69, hw174a 94, hw176c 126; PoseidonDeimos 106 / 61 / 80 / 59, hw174b 90, hw176a 89). c carried the heaviest siege (953 slices) on 443k fuel with 25 break-ups and 4 cores lost; b's 2.08M fuel idle, no siege.
- **hw179** (a AphelionDysnomia, b OceanPena, c ZhiFarah; 15:42-16:22, jar 15:42 = the fuel gate at the priced size; no exception): **0 prongs refused** (35 / 22 / 10 sailed), openings whole (1 of 1, 1 + 1 of 2, 1 + 3 of 4), b's 10 "does not pay the passage" lines are unpriced strikes waiting, as designed. End w3,810-3,834: **a 115 (= peak) / 15 colonies**, **b 67 (= peak, climbing) / 20**, **c 71 (= peak, climbing) / 27** - all three the swarm's; c the break-up game (188, 30k FP into 25k troops, 74 loads cut short by the reserve, fuel 71k at the end, never 0).
- **The batch read (16:25), 18 games against s48's 21 by s48's own rule** (bold = still climbing in the last 12 months or humans under 31; stalled = peak passed): **swarm 15 / contested 0 / stalled 3** (hw174a 94 of 104, hw175b 55 of 68, hw177c 47 of 49) against **12 / 4 / 5**; hw175a (60, climbing, 29 colonies) is the swarm's by the rule, the weakest of the 15. **Mean hives at w3,800 unchanged: 98.3 vs 98.6**; human colonies 21.0 vs 25.0. By sector (today vs s48 mean): AmaruDugas 119 vs 115, PoseidonDeimos 92 vs 77, AresDaniels 118 vs 92, AphelionDysnomia 131 vs 134, **OceanPena 58 vs 79, ZhiFarah 72 vs 99** - the s48 even-round sectors up, two of the odd-round three down, inside hw164's spread (one snapshot 43 vs 131) at three games a sector. **What changed is the shape of a loss, not the mean**: no game's fuel stock went to 0 after its climb (s48: all five stalls), the break-up ran at scale where the humans landed (241 / 216 / 204 / 188 in hw174a / hw175b / hw176a / hw179c), and the three stalls have the fuel - two lost on the ground to the human sieges' volume (hw174a Cores destroyed 29, hw175b 17), one (hw177c) froze its founding with fuel in hand. The two strike-gate fixes came in mid-batch (hw177-hw178 the opening bar, hw179 also the fuel gate); 1 of 18 games before them lost its opening (hw175b), none after.
- **hw177c's stall traced (Fable's lead, confirmed): the chest-full arm of `ThreatFuel.canFound`.** A seeding needs free supplies for the kit and, while `ThreatStance.chestFull()`, `ThreatFuel.surplus(SUPPLIES)` - production covering trailing demand AND the stock holding `buildDays` of that demand. hw177c's supplies stock sat 1-10k from w2,900 (+80-100k/mo, all spent: the fleets 52k -> 113k FP), so `surplus` never held; the chest toggled full (9 "chest is full ... the fleets are fed before expansion" lines, `45261 of 44640 FP a horizon, cheapest prong 7395`) and spent (8), and the founding waited in both arms - full on the surplus test, spent on a kit the empty stock rarely held - while fuel climbed to 347k with 49 seedings held. The fund full is the other half: strikes ran 16 / 10 / 9 / 15 / 7 / 7 a 300-day bin from w2,100, offensives 5 / 5 / 5 / 1 / 4 / 1 - spending, but not enough to draw the chest under a horizon. For the user (strategy before knobs): ~~K1, the chest-full arm asks the flow (production >= demand) not the stock~~ **withdrawn (Fable's review, checked here)**: a held seeding books its own kit as supplies demand once a month (`ThreatFuel.held`, `noteDemand` for a wave), so 49 held foundings inflate the trailing demand the test reads - hw177c's last plan line "supplies 29168 in stock, demand 182562/mo trailing over 120 d, made 101250/mo ... runs dry, wants a spare" - and production never covers it; the same inflation has the planner build supplies producers for phantom demand. And with the navy sized to the supplies income, an honest flow test would sit at equality and flip month to month. **K3 first, as the cause**: the chest was full because the offensive spent ~7 strikes a 300-day bin on a fund over a horizon; a chest that spends reopens the founding by the existing rule. If the founding rule is touched after that, the fix is to leave the held foundings' own bookings out of the demand the surplus test reads (K4).
  **K3 read (16:55): the chest was mostly *spent*, and the offensive and the founding starve on the same thing - free supplies at 0.** The stance prints only on a change: from w2,823 the chest read spent for ~730 of the last ~1,000 days (w2,823-3,191, w3,280-3,642) and full only in two spells (w3,191-3,280, ended by a 7-prong 58k launch; w3,642-end). In the spent arm the founding needs `free(SUPPLIES)` >= the kit, and every offensive pass of the window reads "0 free": "nothing the means pay by the deadline ... the best prong ... is out on the supplies away: 1585 for 2509 FP over 32 days, 1932 kept (0 free, 1798/mo spare)", 11 such passes against 9 launches from w2,900, the fund climbing 55k -> 69k -> 72k unspent. Where the supplies go, the last census: made 101,250, spent 102,083 = **feed 39,997 / navy 32,598 / away 24,487 / build 5,000 / found 0**. The navy's upkeep (fleets 52k -> 113k FP over the plateau) and the fleets away take what the sustenance leaves; nothing banks, so neither a prong's trip nor a kit is ever free. **So the dominant hold is the spent arm, which K2 (= F2: the kit reserved ahead of the fleets away and the navy) fixes; K4 fixes the two full spells.** The offensive's own starvation is the same cause - the navy sized to the supplies income ("navy fits supply and use") leaves no supplies for using it - and a navy that keeps a month's founding kit and one prong's trip back would answer both. For the user.
  **The navy fit did fire (Fable's review, checked): 451 recycles, the last at w3,615 "spare 4950 of 5000 a month wanted, 44 send(s) held, 0 still to save"** - satisfied at its own target, one founding's supplies a month (`fitWant`). Two reasons it still leaves 44-53 seedings held: the spare is a *flow* - the navy, the fleets away and the feed draw the stock first each month, so the kit never accumulates (stock 1-10k, 5k of it reserved for a forge build) - which K2 fixes; and the target is one kit a month, a pace ceiling with 49 waiting and 347k fuel idle - whether the fit wants the held sends' kits (bounded by what the navy can give above its floors) is the user's shape decision. K2 = F2 from 2026-10-11 (unbuilt, `facts.md` "F1 built"): the kit as a `ThreatFuel.reserve` ahead of the fleets away and the navy - fixes only the spent-chest arm, not the full one. This is hw151c's deadlock (`facts.md` "hw151c still found nothing") with F1 satisfied - a 7.4k prong the supplies keep, so the chest reads full legitimately. K3: read why a full chest (fund over a horizon, cheapest prong 7.4k) spent only 7 strikes a bin in the last 600 days before touching the founding - an offensive that drew it down would reopen the founding by the existing rule.
- **hw180a / b / c - K2 from hw177c's own snapshot** (jar 17:15 = fa26732b, `ThreatFuel.keptAhead`; `-Bases` `save_OceanPena_...hw177cd2863` x3, `-Days 1000 -Snapshots 300`, 17:16-17:38, no exception, no refusal). Question: does keeping the kit and a prong's trip ahead of the navy and the fleets away unfreeze hw177c (48 hives at the snapshot -> 47 at w3,807, 0 founded after it, 49 sends held)?
  **Read (17:45): yes, all three.** End w3,867-3,887: **a 89 (= peak) / 28 colonies**, **b 71 (= peak) / 31**, **c 72 (peak 75) / 31** against hw177c's 47 / 32 - founded after the snapshot **37 / 23 / 23** against 0, sends held at the end 29 / 43 / 44 (hw177c 49; 55 at the snapshot). Offensives 7 / 11 / 10, "out on the supplies away" 10 / 16 / 13 passes. Last month's supplies, a: made 139.6k, feed 62.7k / navy 32.4k / away 7.9k / build 12.8k / **found 15.0k** (hw177c: found 0). Production grew with the spread (+67k -> +120-140k/mo). Cores destroyed 7 / 11 / 13 (hw177c 12 over the same days) under heavier sieges (hive slices 1,164 / 1,298 / 1,687). Fuel dipped to 3k (b) and 5k (c) at one census each as the foundings drew it, never stayed.
  **The cost: the navy starves rather than recycles.** Swarms lost to "navy upkeep unpaid" 514 / 341 / 537 = **61.6k / 39.0k / 75.1k FP** over 1,000 days (~120 FP each - the small swarms, a few supplies owed a day at a time), while the fleets still grew 62k -> 101-107k. A recycle would have returned ~80% of that FP to the bank; a starved swarm returns nothing. **Proposed (for the user):** when K2's reserve is what leaves the navy unpaid, the fit recycles the swarm into the bank instead (`recycleForUpkeep`'s path) - the same shrink, the FP kept.
  **Two wrinkles.** (1) The log line repeats: 17-25k "Upkeep: the navy leaves N supplies ..." lines a game - `logQuiet` keys on the wording and the hive's name changes it every call; fix: key per hive, or drop the name. (2) The phantom demand stands (a "demand 194448/mo trailing ... made 139562/mo ... runs dry, wants a spare") - K4's job, next in the user's order.
  Snapshots `...hw177cd2863hw180[abc]d...`, dumps `tools/warsim/validation/hw180a/b/c`.
- **hw181a / b / c - the builder gate, recycle for kept-ahead upkeep, and K4, from hw177c's snapshot** (jar 17:49 = f0536aa7; same `-Bases` x3, `-Days 1000 -Snapshots 300`, launched 17:51; check file `scratchpad/seeds-hw174/check-hw181.sh`). Question: with no navy built at a hive whose upkeep went unpaid in the last month and the kept-ahead shortfall recycled, does hw180's churn (718 fabricated / 514 lost in a) stop while the game stays unfrozen (hw180 89 / 71 / 72 hives, founded 37 / 23 / 23)? And does K4 let the chest-full arm found more?
  **Read (18:12, no exception, no refusal; the watcher's hoard and hulls signals are the snapshot's own - launches counted from the load, hw180a had 811 STARVE lines - and churn was read at the end):**

  | game | hives (hw180) | founded after the snapshot (hw180) | garrison builds (hw180) | navy swarms lost (hw180) | recycled for upkeep kept ahead | fleets (hw180) | banked (hw180) |
  |---|---|---|---|---|---|---|---|
  | a | 81 (89) | 26 (37) | 327 / 71k (718 / 172k) | 0 (514 / 61k) | 450 / 47k | 126k (106k) | 63k (42k) |
  | b | 79 (71) | 30 (23) | 448 / 105k (702 / 189k) | 0 (341 / 38k) | 426 / 40k | 122k (109k) | 81k (46k) |
  | c | 76 (72) | 28 (23) | 368 / 94k (783 / 179k) | 0 (537 / 75k) | 784 / 88k | 107k (104k) | 84k (27k) |

  **The loop's cost cut ~4x, the outcome the same.** Builds fell 45-59% in FP; what the kept-ahead upkeep takes is recycled at the hull share, so the FP thrown away is ~20% of 47 / 40 / 88k = 9 / 8 / 18k against 61 / 38 / 75k lost; fleets and banks end larger. Hives 78.7 mean vs 77.3, founded 28 vs 27.7 - the same game. **The gate holds per hive** (hw181a: 23 of 195 builds within 30 days of the hive's own recycle, the below-patrols ones it allows), but **a rotation remains**: 122 builds came more than 30 days after the hive's last recycle and 50 at hives that never recycled - the stock is one, so one hive builds while another is left unpaid; c recycled 88k against 94k built. Options if it matters: a longer window, or a sector-wide gate (no navy built anywhere while any hive's upkeep went unpaid - bends Fable's per-hive wording, the user's call).
  **K4 changed nothing here:** 41-47 seedings still held at the end, held on the stock itself (391-4,621 supplies at the last hold, `free` < the kit), not on the chest-full surplus arm (the chest flipped full / spent 1-6 times a game). Random seeds next (hw182+).
  **So far (two rounds): the fuel failure of s48 is gone - no game's stock reached 0 after its climb - and the games that fall now fall to the human sieges' volume on the ground** (hw174a 29 cores, hw175b 17), with the break-up at scale (a 241, b 216 break-ups). The human sieges' weight (hw162's lever) is the open one.

## 52. hw182-hw184 - random seeds from day 0 on the builder-gate + recycle + K4 jar (2026-10-13) - STALE JAR, see s53

- **The batch** (jar 17:49 = f0536aa7, nothing changed since hw181; driver `scratchpad/seeds-hw174/run-seeds-4.ps1`, s51's six rounds from day 0, `-Days 3800 -Snapshots 300`, launched 18:11; watcher `reads/watch.sh` ignoring hoard / starved / broke / hulls / humans / nowar with `check-hw181.sh` (fall, dry, churn, logspam)). Question: s51's table (15 swarm / 0 contested / 3 stalled, mean 98.3 hives) on the jar that keeps the kit ahead and recycles the navy it cannot keep.
- **hw182** (a AmaruDugas, b PoseidonDeimos, c AresDaniels; 18:11-18:55, no exception, no refusal, openings w2,220 / 2,129 / 2,135). End w3,805-3,816: **a 62 (peak 66 at m105) / 30 colonies**, **b 110 (= peak, climbing) / 32**, **c 119 (= peak, climbing) / 25** - b and c the swarm's, b the best PoseidonDeimos yet (s48 106 / 61 / 80 / 59, s51 90 / 89 / 98) and c AresDaniels' second best (s48 115 / 75 / 90 / 87, s51 111 / 130 / 112); **a the lowest AmaruDugas yet** (s48 126 / 147 / 116 / 69, s51 94 / 126 / 137): stalled by s48's rule (peak passed, 59-65 hives over the last 13 months), on the ground - Cores destroyed 24 (5 / 11 / 8 over the last three 300-day bins) from only 516 hive siege slices (b 9 from 1,143, c 7 from 674), 14 break-ups, founded 70 (b 105, c 103) and slowing (14 / 9 / 7 / 7 a bin), fleets 58-88k FP through the last 900 days (b 228k, c 108k), fuel 64-142k and supplies 10-27k at the censuses, 1 seeding held. Not the fuel (never 0 after the climb, loads cut short 9) and not a supplies deadlock: a lost hives faster than it founded them to light sieges its small navy did not meet - why the navy stayed small on +63k supplies a month (b +219k) is the read to do if a repeats. **The churn on full games**: garrison builds 645 / 702 / 738 = 134k / 185k / 167k FP against recycles for kept-ahead upkeep 922 / 718 / 769 = 84k / 73k / 63k, navy lost 0 / 0 / 24 (1k) - the per-hive gate holds (no starving), the cross-hive rotation hw181 named runs the whole game; keptahead lines 26-51 (hw180: 17-25k). Founding: sends held at the end 1 / 32 / 0. Holds fired 476k / 478k / 581k over 209 / 205 / 333 days; break-ups 14 / 38 / 47.
  **hw183a died on launch (18:56, 17 s into loading, no error, no crash file, the only such death in 60+ launches) and `sbs.ps1` sat on "launching" past its own deadlines**; driver, launcher and tail killed 19:02, the driver restarted at hw183 (`run-seeds-5.ps1`, same jar), hw183a loaded 19:03.
- **hw183** (a OceanPena, b ZhiFarah, c AphelionDysnomia; 19:02-19:45 after the restart, no exception, no refusal, openings w2,034 / 1,996 / 2,226). End w3,805-3,842: **a 104 (= peak) / 20 colonies**, **b 81 (peak 83) / 28**, **c 203 (= peak, climbing) / 6** - c the swarm's outright (the best AphelionDysnomia yet: s48 211 / 99 / 93, s51 153 / 125 / 115; 2.0M fuel idle, 94 hive siege slices, no break-up). **a is hw177c's frozen founding at a higher level** (OceanPena s48 75 / 91 / 72, s51 60 / 47 / 67): hives 104 flat for the last 11 censuses, founded 3 / 5 / 6 / 1 a 300-day bin from w2,700, **58 seedings held** on 118k fuel and a supplies stock of 7k against +147k/mo - the month spent 146k as feed 70.0k / navy 40.5k / away 17.7k / build 17.8k / **found 0**, the fit's spare 1.9k of 5k wanted (recycled 862 swarms / 118k FP for kept-ahead upkeep, built 801 / 189k), cores destroyed 0 under 1,169 slices, the chest full at the end (fund 88-89k of a 72k horizon, cheapest prong 20k; 8 full / 7 spent flips, offensives still sailing - 8 strikes in the last bin, the fund refilled). The mechanism is `canFound`'s chest-full arm: the kit is free (K2 keeps it), but under a full chest the founding also needs `surplus(SUPPLIES, K4)` - production over the trailing demand AND the stock holding a build-time of it - and the plan line reads "demand 215070/mo trailing, made 147000/mo, covers 0.0 months" on a stock the month spends to 7k; K4 nets out only the held foundings' own bookings. **b falls on the ground** (ZhiFarah s48 80 / 100 / 118, s51 55 / 89 / 71): flat 80-83 for 13 months, cores destroyed 19 (4 and 10 in the last two bins) under 1,821 slices, 42 break-ups (8.9k FP), holds fired 761k over 253 days, fleets 106k, 24 seedings held but founding 15k last month, fuel 254k - the human sieges' weight (hw162's lever), with the swarm answering from orbit and the ground at once and still losing cores.
  **For the user (the open shape, two games now - hw177c and hw183a):** the chest-full arm blocks the founding whenever the stock is spent to the floor each month, which K2 makes the normal state (the kit is kept, nothing more). F3, recommended: while the chest is full the founding pays from the kept kit whenever the fund could not field a prong this month (the hw62 purpose - fleets fed before expansion - met by K2's reserve, not by a surplus the stock never holds); F4: the founding's surplus test reads production against demand net of every held booking and drops the stock-holds-a-build-time clause. Either is a 5-line change in `ThreatFuel.canFound`; retest from `save_OceanPena_...hw183ad3548` (the last snapshot, hives 104) against this read.

## 53. hw185-hw190 - the merged jar from pre-opening snapshots (2026-10-13 evening)

- **Every jar this machine ran today (hw174-hw184, 33 games) lacked the other machine's four morning commits** (e2918fff: hive guns x3 and a hive commander's worth 10, leashed reinforcements, saturation unrest by what it broke, pushed 09:41-11:16; `handover-2026-10-13-testing.md` was on the remote all day - the session that ran s51 looked for it and never fetched). The hive-guns change acts on the ground war, so s51/s52's "lost on the ground to human siege volume" reads (hw174a, hw175b, hw182a, hw183b) are not readings of the release build; the economy reads (the frozen founding, K2, the builder gate, the churn) stand, the files do not overlap. **Standing rule from the user (20:40): pull from main and rebuild before any test session** (`CLAUDE.md` Quick facts, memory `pull-before-testing`). Merged as a961b808 (clean bar the generated symbols index and the jar), built 20:36, pushed.
- **The batch** (the user 20:45: "make these test sessions real quick - start the random-seed saves right before the first strike"): driver `scratchpad/seeds-hw174/run-prewar.ps1`, six rounds hw185-hw190, each game resuming its sector's last 300-day snapshot before its opening strike from hw182/hw183 (`-Bases`; AmaruDugas d1998 / PoseidonDeimos d2013 / AresDaniels d1913 in the even rounds, OceanPena d1988 / ZhiFarah d1723 / AphelionDysnomia d2199 in the odd, letters rotated), `-Days 1800 -Snapshots 300` to ~w3,800, ~25 min a round. The pre-war 2,000 days were played on the stale jar (the four commits touch nothing before the first landing). Watcher with `check-merged.sh` (fall, dry, leash = 60+ "Reinforcement strayed" recalls, keptahead logspam), ignoring the known churn. Questions: s52's table on the release build; the handover's A (hive slice `loss` x3, sieges still landing and bombarding) and B (leash recalls rare off-screen).
- **hw185** (a AmaruDugas from hw182a's d1998, b PoseidonDeimos from hw182b's d2013, c AresDaniels from hw182c's d1913; 20:38-21:09, no exception, no refusal). End w3,725-3,824: **a 127 (peak 128) / 17 colonies**, **b 118 (= peak, climbing) / 36**, **c 85 (peak 86, climbing slowly) / 30** - against the same pre-war saves played on the stale jar (hw182: a 62 stalled, b 110, c 119): a is the swarm's where it stalled before (cores destroyed 3 vs 24, hive slices 158 vs 516), b the same, c weaker (hw182c 119 the second-best AresDaniels; here 214 break-ups / 39k FP into 30k troops, 128 held-no-ordnance days, fuel 45k, cores destroyed 9 under 976 slices). All three the swarm's by s48's rule, c the weakest. **Handover A holds: hive sieges cost three times the ships.** Mean `loss` a hive slice 1.52 / 1.70 / 1.82 FP against hw182's 0.61 / 0.48 / 0.46 on the same sectors (x2.5-4.0); colony slices 0.1-0.8 a slice, unchanged. Sieges still land and bombard (158 / 899 / 976 hive slices, 0 "postponed: marines"), and more turn home: "Siege Called Off" + "turns home" 54 / 112 / 169 against hw182's 75 106 135 (whole games, so per war day the rise is larger). **Handover B: the leash fires 39 / 38 / 49 times a game** over 1,800 days ("Reinforcement strayed ... recalled"), about one recall a 40 days sector-wide - not a 30-day loop on one fleet by the count; the repeat-per-fleet read is pending if a game shows a frozen reinforcement.
- **hw186** (a OceanPena from hw183a's d1988, b ZhiFarah from hw183b's d1723, c AphelionDysnomia from hw183c's d2199; 21:10-21:41, no exception, no refusal). End w3,552-4,017: **a 115 (= peak, climbing) / 24 colonies**, **b 138 (= peak, climbing) / 21**, **c 185 (= peak, climbing) / 14** - against the same pre-war saves on the stale jar (hw183: a 104 frozen from w2,700 with 58 held, b 81 falling on the ground with 19 cores, c 203): all three the swarm's and climbing in the last year. a did not freeze this time (founded 63, hives 93 -> 115 over the last 13 censuses, 46 seedings still held at the end - the arm is still there, the dice differ: hw164's lesson); b lost 3 cores under 201 slices against 19 under 1,821. Hive slice `loss` 1.41 / 2.03 / 1.90 a slice against hw183's 0.45 / 0.48 / 0.64 (x3.0-4.2; handover A holds again); "Called Off" + "turns home" 124 / 43 / 92 over 1,800 days against hw183's 103 / 165 / 43 over 3,800.
  **The leash flaps at its own edge (handover B, the one finding of the round).** c's 83 recalls are 33 at Asharu and 20 at Jangala, 45 of them at 1,500-1,505 units - in siege spells (w3,023-3,029, w3,927-3,931, w3,945-3,953) three to six fleets of 45-725 FP sit on their ORBIT_AGGRESSIVE orbit a few units past `ORBIT_HOLD_RANGE` (1,500) and are recalled daily: each recall blinkers the fleet (FLEET_IGNORES_OTHER_FLEETS), clears its engaged mark and re-issues the walk, so a reinforcement over a besieged hive stops fighting every day of the siege. The case the leash was built for (Delta Mengryla I, fleets 13-15,000 units out) is the other 38: 2,000-15,000 units, STANDING_DOWN. a 29 recalls (2 at the edge), b 8 (0). **Proposed (the other machine's code, e2918fff / ef916517): recall only beyond twice the hold range (3,000 units), or beyond the hold range plus the orbit's radius, and never a fleet whose current assignment is ORBIT_AGGRESSIVE on the planet itself within, say, 2,000** - a one-line hysteresis in `ThreatColonyManager.enforceReinforcementLeash`. Not built here (a release is in hand on the other machine).
- **hw187 cancelled at w~2,900 (the user 21:45: build the leash fix, retest the save).** The other machine's 21:26-21:46 commits (military options ask the navy's own orbit gate - `ThreatincMarketCMD` only, the player's menu; the leash untouched) merged as d68721a4. **The fix: `ThreatColonyManager.REINFORCEMENT_LEASH_MULT` = 2** - a reinforcement is recalled beyond twice `ORBIT_HOLD_RANGE` (3,000 units), so the aggressive orbiters at 1,500-1,505 are left to fight and the 13-15,000-unit strays still come back (c1f80c94, jar 21:49, pushed).
- **hw188** (a and c from hw186c's d2847 snapshot, b from its d3803; `-Days 300`; launched 21:50): the flapping spells were w3,023-3,029 (Asharu, 13 recalls in 7 days) and w3,927-3,953 (Asharu 14, Jangala 18). Question: on the fixed jar, recalls at 1,500-1,505 units 0, the far strays still recalled, the sieges' outcome at Asharu / Jangala no worse (hw186c: counter-attacks repelled 17, retook 36, cores destroyed 5).
  **hw188 read (22:00, no exception): the flap is gone, the far strays still come back.** Recalls over 300 days: a 8 / b 1 / c 3, **0 at 1,400-1,599 units** (hw186c over the same window w2,847-3,151: 18 (11 at the edge)); every recall 3,206-11,121 units out (Skathi 11,121, Bascule 10,244, Raesvelg 9,938 - the Delta Mengryla I case). Hives 121 / 201 / 124 (hw186c 123 at d2,847, 185 at the end), hive slices 107 / 102 / 83, cores destroyed 3 / 1 / 4, counter-attacks repelled 2 / 1 / 2, strata retaken 9 / 2 / 6 - the sieges land and are fought as before; Asharu itself drew 0 0 slices in a / c this time (the dice chose other hives). Release-ready as far as this read goes.

## 54. hw189-hw194 - the defenders build from pre-opening snapshots (2026-10-18)

- **The jar**: `origin/main` fetched and merged 09:42 (seven commits since ffc6ee28: the 0.8.0 / 0.8.1 releases, Scouting Swarm fixes, and 0fcb269e "Defenders get the attacker's tools"), rebuilt out of process 09:45 (symbols 4,233 methods in 104 classes). What the batch tests is 0fcb269e: swarm strikes under the ground doctrine run their siege a day at a time like NPC sieges (`ThreatStrikeFGI.advanceDaily`; Haven fell in one frame before), Reinforce convoys (player and NPC relief carry armaments), convoys to a Threat-blockaded colony hold off at the jump-point up to `convoyBlockadeWaitDays` 30 then turn home, defending marines burn heavy armaments and fight dry without (`defenderArmsEnabled`), defender stance Push / Dig in (NPC colonies pick by the odds), `marineCounterAttackMult` 0.25 -> 1.0 with stability no longer pacing counter-attacks, `frontOverrunMusterDays` 10. All untested in a batch before this.
- **The batch** (the user 09:30: "run tests from random seeds from just before first strike to test siege changes on balance"): driver `scratchpad/seeds-hw174/run-siege.ps1`, s53's recipe - six rounds hw189-hw194, each game resuming its sector's last 300-day snapshot before its opening strike (set A AmaruDugas d1998 / PoseidonDeimos d2013 / AresDaniels d1913 in the even rounds, set B OceanPena d1988 / ZhiFarah d1723 / AphelionDysnomia d2199 in the odd, letters rotated), `-Days 1800 -Snapshots 300` to ~w3,800, ~25 min a round, launched 09:48. Watcher `watch-siege.sh` (reads/watch.sh per round with `check-siege.sh`: s53's fall / dry / leash / logspam plus deadstrike = 5+ strikes and no "Daily strike takes over" 600 days in, stalled = 20+ strike windows closed against 0 takeovers, convoywait = 30+ convoys gave up at a blockade), ignoring hoard / starved / broke / hulls / humans. **Baselines on the same snapshots**: hw185 (A: 127 / 118 / 85 hives) and hw186 (B: 115 / 138 / 185), all the swarm's on a961b808. Questions: do the swarm's strikes still take worlds when their siege runs a day at a time against counter-attacks at full weight (hives and human colonies at ~w3,800 against hw185/hw186); do the blockade holds starve relief; does any game turn human (the rule: the humans must not win unattended).
- **Early read (10:05, hw189 at w2,480-2,630, no exception)**: the daily strike works as built - "Daily strike takes over <system>: N world(s), F FP, 0 troops aboard, window D d" on arrival, then the same day the ships break up into troops and land ("Strike pass (landing) vs Chicomoztoc: 3638 troops, 2728 armaments; 242 still aboard", the strike 4,850 -> 2,750 FP), the fronts fight under the ground engine from there ("Threat ground victory at Derinkuyu / Tigra City / Ancyra / Skathi / Raesvelg" by w2,480 in c); "nothing to land" is `endWorld`'s reason after a full landing, not a stall. c at w2,480: 60 hives / 22 strikes against hw185c's 57 / 16 at the same day. **Two watcher false alarms**: `nowar` (the snapshots resume at ~w2,000 with a fresh log) and `convoywait` (c: 40 gave up, 80 holding off, 24 ran in by w2,480 - supply convoys from many senders to the ten besieged colonies (Mazalot, Derinkuyu, Chicomoztoc, Ancyra, Sphinx...) each hold 30 days and turn home, the designed rule; the volume is a read for the user, not a defect), both added to the ignore list; exceptions, fall, dry, leash and deadstrike still stop it.
- **hw189** (a AmaruDugas from hw182a's d1998, b PoseidonDeimos from hw182b's d2013, c AresDaniels from hw182c's d1913; 09:48-10:26, no exception, no refusal). End w3,740-3,814: **a 115 (= peak) hives / 7 human colonies (hegemony 1, tritachyon 0, persean 2, independent 4)**, **b 124 (= peak) / 12 (4 / 1 / 3 / 4)**, **c 118 (= peak) / 9 (1 / 2 / 0 / 6)** - against hw185 on the same snapshots (a 127 / 14, b 118 / 34, c 85 / 23): hives level or up, **the humans hold a third of the colonies they held before.** The swarm's siege: strikes 66 / 103 / 95 (hw185 69 / 41 / 80), daily takeovers 55 / 89 / 77, landings 58 / 64 / 58 (65 / 22 / 46), Threat ground victories 40 / 42 / 40 (35 / 12 / 20), strata retaken by the defenders 31 / 33 / 44 (20 / 14 / 36). **Why the humans fall faster: the daily strike finishes a world and moves on.** hw185b's strike sat over Mairaath for years (972 First Strike + 240 Second Strike "fabricates - bombardment has done what it can" lines on that one world, the hw93a shape) while hw189b's spread over Chalcedon 44 / Fikenhild 51 / Mairaath 46 / Eochu Bres 23 / Ancyra 23 - windows of 260-520 d a system, 2-4 worlds each, "done: 0 FP turn for home" when spent. The colony census by faction (hegemony / tritachyon / persean / independent): hw189b 12 / 5 / 12 / 12 at w2,942 -> 8 / 5 / 6 / 12 at w3,312 -> 5 / 1 / 3 / 4 at w3,801; hw185b 10 / 5 / 12 / 12 from w3,032 to w3,645, 6 / 5 / 12 / 12 at the end. hw189c 4 / 4 / 12 / 10 at w2,391 -> 1 / 2 / 1 / 6; hw185c 2 / 4 / 12 / 10 -> 2 / 3 / 10 / 8. The defenders' new tools are in use (dig in 95 / 110 / 91, push 53 / 62 / 53 - NPC colonies pick by the odds; "Counter-attack at Baetis retook a stratum (1264 vs 817): 0 held, 64 marines lost") and did not hold the worlds. The humans' sieges of hives: hive slices 362 / 817 / 865 (158 / 899 / 976), cores destroyed 14 / 6 / 4 (6 / 12 / 18). Convoys at blockades over 1,800 days: holding off 364 / 426 / 491, gave up 99 / 84 / 68, ran in 217 / 293 / 391 - most get through when the blockade lifts. Forward bases founded / lost 17 / 16, 26 / 61, 40 / 31 (13 / 11, 47 / 173, 81 / 65). Not a human win anywhere; the question this leaves the user is whether the swarm's daily strike is now too strong for the defenders (one round; hw190 on set B next).
- **Why hw189 made the swarm stronger (10:40, the user: "should have been a nerf?"): the daily strike skipped the bombardment and landed its whole weight on arrival.** `ThreatStrikeFGI.dailyDay`'s nothing-to-land gate (the purge's rule, "no siege of a world it cannot land on") read `troopsAboard < frontMinMarines`; an unspawned swarm strike carries 0 aboard (its troops are the hulls broken up at the landing), so every daily siege ended on day one with `endWorld(..., "nothing to land", passes = true)`, and the passes landed the strike - Chicomoztoc: 4,850 -> 2,750 FP into 3,638 troops, "0 fight days". Daily summaries hw189c: 35 "nothing to land", 14 "landed (ready)", 5 bombarded days in 1,800 war days; troops landed 59,706 / 58,857 (b) against hw185c 32,383 / hw185b 24,111, no fuel for bombardment, no FP to the batteries. The one-frame path sized the landing as `Math.max(worldShare(), troopsAboard)` and bombarded under the beachhead gate first (Haven's 54 days). **Fix (the user, 10:42: "Fix and rerun"):** the gate reads `Math.max(worldShare(), troopsAboard)` (the figure `abstractSiegeStep` gets two lines below; `worldShare` floors at `strikeFrontMinTroops` 300, so the gate no longer fires on a swarm strike and the step's own "spent" / "beaten" ends an exhausted one). **hw190 cancelled at ~w2,900; rerun as hw191-hw196** (`run-siege-2.ps1`, the same six rounds from the same snapshots) on the fixed jar.
- **hw191 early read (10:48, w2,180-2,290, no exception): the gate fix takes.** The daily siege now runs its step: "siegeSlice Chicomoztoc [colony] fp=4300 defence=4950 ... loss=2.64" / "Daily strike at Chicomoztoc, day 1: bombarded, 4300 -> 4297 FP", a slice a day on the defended world; worlds the beachhead gate passes at once (Tigra City, Eventide, Yama, Ancyra - 905-2,000 troops landed against light defences) land on day one as "landed (ready)", the one-frame path's rule. No "nothing to land" exits.
- **hw191** (set A again on the fixed jar - a AmaruDugas, b PoseidonDeimos, c AresDaniels from the hw182 pre-opening snapshots; 10:41-11:25, no exception, no refusal). End w3,725-3,826: **a 70 hives (peak 79 at w3,395) / 35 human colonies (hegemony 7, tritachyon 11, persean 5, independent 12)**, **b 132 (= peak) / 33 (11 / 8 / 4 / 10)**, **c 91 (= peak) / 27 (9 / 4 / 9 / 5)** - against hw185 (127 / 14, 118 / 34, 85 / 23) and the unfixed hw189 (115 / 7, 124 / 12, 118 / 9). **With the gate fixed the defenders build is the nerf the user expected, and more**: the swarm's landings 17 / 30 / 46 (hw185 55 / 18 / 39; hw189 56 / 60 / 57), troops landed 11k / 30k / 37k (hw185 40k / 24k / 32k), Threat ground victories 9 / 10 / 16 (35 / 12 / 20; hw189 40 / 42 / 40). The swarm's daily sieges in a: 17 "landed (ready)" after a mean 6.7 bombarded days and 838 FP lost to the guns, 6 "beaten" in orbit (7 days, 3.5 fights), 36 "outpost" (forward-base strikes - hw189a had 10: the humans, holding 35 colonies, keep founding bases within approach range and the approaches-first rule prices the strikes at them), 49 strikes turned for home with their worlds done. **a is contested and trending human**: hives 21 -> 79 by w3,395, then 72 / 67 / 72 / 70 under 2,050 hive siege slices (hw185a 158, hw189a 362) destroying 68 cores (3 / 9 / 14 / 8 a 300-day bin from w2,400; hw185a 3 in the whole game) - the humans kept their colonies and their navies and turned them on the hives. c is hw185c's shape (91 vs 85 hives, 27 vs 23 colonies, cores destroyed 38 vs 18). b is the swarm's and the best PoseidonDeimos on this snapshot (132), with its fuel pinned near 0 three times (22k at w2,266, 3.6k at w3,002, 14k at w3,736; "other" 139-186k a month against +120k income, 286 seedings held on fuel, 144 break-ups, 0 bombard holds). Defender stances in use: dig in 38 / 48 / 64, push 29 / 37 / 47. **The user's rules apply: the humans must not win an unattended run, contested is not success (a); one round a snapshot is noise-sized (hw164) - hw192 (set B) and the repeats run before any change; strategy before knobs.**
- **Batch stopped during hw192 (11:41, the user: "majority failed this round so that's already a bad build ... we need to look at humans and where their advantage is coming from").** hw192-hw196 not run. **The humans' side of hw191a, from the log:** 240 daily siege resolutions on hives (hw185a 44) - beaten 68, called off 81, **landed (dry) 58**, landed (ready) 27, guns 5 - 67 landings of 57,140 marines, 22 beachheads overrun, 34 cores destroyed. **The humans mostly do not bombard before landing:** the siege planner prices ordnance only for the bombard days its plan needs, and with the landing gate at `frontLandingMult` 0.75 x troops >= 0.17 x defence a 930-marine expedition against a hive of defence ~1,500 needs none - 1,703 expedition draws, median ordnance 0 (p90 952 fuel); `paysOrdnance` with 0 ordnance reads "dry" on day one and `endWorld` lands the marines at full fortification condition (Rotanna: 944 marines landed dry at w2,382, battered 1,587 vs 753, overrun 2,216 vs 1,088 - and the hive still fell to the next). The hive guns x3 cost the humans 2,954 FP over the whole game (2,050 slices, mean loss 1.44, mean defence 1,518, condition 0.65) because the ships are over the hive for a day. **The user's proposed rule: marines lost to the standing batteries on the drop, as FP is lost to them in orbit** - the dry day-one landing against intact guns is exactly the case it prices.
- **Forward bases (the user, 11:50: "are humans getting overpowered due to forward base spam? are we not taxing them enough?").** hw191a ends with 36 forward bases (links 10 / 10 / 9 / 7; hw185a 6, hw189a 1), founded 50, given up 0, growing every census from w2,327 on. **The swarm cannot kill one on the daily path: `ThreatStrikeFGI.endWorld` adds the world to `siegeResolved` before it runs the passes, and `stationAssault` opens with `if (!siegeResolved.add(id)) return`, so every abstract strike at a base exits "outpost" on day one with nothing done** ("Daily strike at Vlaandom Forward Base: 1 d, 400 -> 400 FP, 0 fight days, outpost"; one of 23,800 FP at Beta Shethe Mah I). "Station assault on" lines: hw191a/b/c 0, hw189a 0, hw185a (one-frame) 3; the 5 / 15 / 8 stations destroyed in hw191 are live fleets' battles. hw191a put 37 of its 57 strikes, 158,627 FP mustered, at bases; hw191b 44 of 84, hw191c 14 of 60 - the approaches-first rule prices the near bases first, so the fund is spent on strikes that cannot win. **The tax:** a base costs its kit once (5,500 supplies + 800 fuel by convoy, the link kit ~4,000 supplies at vanilla build time), its garrison's supplies upkeep (`ThreatFrontlines.payUpkeep`, `upkeepBudget`), and nothing for its structures (declined 2026-10-01 "for now") or its innate patrols and station (vanilla's, uncharged both sides); the four factions end hw191a with 147-298k fuel and 37-201k supplies in stock.
- **Fix bases first (the user, 11:55): the daily strike's base assault, ebdca078 (12:11).** `stationAssault` is guarded by its own `stationsAssaulted` set, never `siegeResolved` (which `endWorld` marks before the passes - the guard that made every abstract base strike exit "outpost" with nothing done since 0fcb269e), and the outpost branch of `ThreatStrikeFGI.dailyDay` moved below the orbit fight: the base's station fleet and guards are weighed and fought a day at a time like any defender (`hostileFleetsNear` counts the station; `ThreatAbstractBattle` never damages it, so it holds while it alone contests the orbit), and once the orbit is the strike's the world ends "outpost" and the assault runs. `docs/frontlines.md` has the path.
- **hw193** (set A on the base-fix jar - a AmaruDugas, b PoseidonDeimos, c AresDaniels from the hw182 pre-opening snapshots; 12:11-13:02, no exception, no refusal). **Cut short by the harness**: `sbs.ps1` pauses fast-forward whenever the keyboard is touched and `-MaxMinutes 45` is wall time, so with the user typing from 12:27 the round reached only **w3,085 / 3,046 / 2,944** (hw191 reached ~w3,800 in the same 45 minutes). Read at the same war day in each game, counting every faction the census lists (the census lists mobilised factions only - hw191a lists three at w3,085 - so colony totals are the mobilised factions' colonies; the hw191 end figures above, 35 / 33 / 27, counted the four main factions only):
  - **a @w3,085**: hives 47 (= peak) / colonies 38 / links 5 / strikes 46 (0 at bases) / landings 33 / victories 12 - hw191 58 / 24 / 14 / 26 (13) / 12 / 6, hw185 89 / 35 / 6 / 34 (0) / 36 / 18.
  - **b @w3,046**: hives 56 / colonies 31 / links 14 / strikes 10 (5 at bases, 3 assaults, 3 bases destroyed, 2 strikes beaten by the station and its guards) / landings 9 / victories 2 - hw191 61 / 40 / 16 / 33 (9, 0 assaults) / 22 / 8, hw185 65 / 41 / 7 / 15 (4, 3 / 3) / 17 / 6.
  - **c @w2,944**: hives 73 (= peak) / colonies 30 / links 14 / strikes 44 (10 at bases, 9 assaults, 9 destroyed, 1 beaten) / landings 31 / victories 19 - hw191 64 / 37 / 15 / 35 (4, 0) / 38 / 14, hw185 71 / 31 / 16 / 45 (8, 6 / 6) / 36 / 18.
  **The fix works as built**: 12 of 12 outpost exits became assaults and destroyed bases ("Station assault on Xolotl Forward Base: the strike beat its defenders (strength 9877 vs 641 left after the fight)", one fight day each), and 3 strikes were beaten in orbit by a base's station and guards - the path the one-frame hw185 had (3 / 6 assaults) and hw191 lacked (0). **Balance at the same day**: c is level with the hw185 baseline (73 vs 71 hives, 30 vs 31 colonies); b behind on hives (56 vs 65) with the humans fewer (31 vs 41) on 10 strikes; **a weak** (47 hives, never grew, against hw185's 89) - 46 strikes all at colonies, 33 landings, 12 victories, 14 of its 32 beachheads overrun by counter-attacks (hw191a 9 of 17), the fund 62k banked. One truncated round, noise-sized (hw164's rule); the engine of a's weakness is the counter-attack interaction below, not the base fix.
- **The effects ledger (the user, 12:40: "every time I brainstorm a new idea you check logs then find another bug - is there stuff you aren't fully checking?").** Both of the day's bugs were paths that fired every time and did nothing - invisible to an outcome read and to a watcher checking the round's hypothesis. `tools/test-harness/reads/effects-ledger.sh <tag> [a b c]` now pairs every logged mechanism's attempt line with its effect line per game; 0 or 100 percent is a bug candidate. hw191 ledger: blockade hold, convoys, relief, the NPC defender stance AI all work; **0 repelled counter-attacks in 370 is `ThreatGroundFronts.tickDefenderStance` digging in whenever a counter-attack would lose** (dig in 38 / 48 / 64, push 29 / 37 / 47) - not a bug, but the engine of the nerf: the Threat lands at `beachheadNeeded` (survive the first counter-attack at 2:1, 1.25 margin = ~0.83 of the defence in marines, 0.63 after `frontLandingMult`) while the garrison now counter-attacks with the whole defence (`marineCounterAttackMult` 1.0, was 0.25), so every Threat beachhead is hit at 1.5-3x odds (307 of 370), loses a stratum a cadence and half are overrun (hw191: 9 / 14 / 25 of 17 / 30 / 46 Threat fronts). **One real bug: the Relief and Swarm-defend leashes recalled at the hold range itself** - `ThreatFleetOrders.leash` recalled a fleet beyond `nearPlanet` (1,500) while its ORBIT_AGGRESSIVE rides at 1,500-1,700: hw191 1,005 Relief and 391 Swarm-defend recalls at a median 1,670 units (hw193: 342 / 13 / 456 and 163 / 14 / 150), the hw186c reinforcement defect fixed there alone. **Unobservable**: `burnDefenderArms` and `Garrison musters` had no effect line.
- **The user, 12:50: "fix leash, add arm logging, and do the Threat need to size landings better to avoid instant counter attack?"** Built 13:03 (jar 13:03:07, symbols 4,234): `ThreatFleetOrders.LEASH_MULT` 2 - the leash leaves a fleet alone within 2x the hold range (`withinLeash`), as the reinforcement fix did; three armaments lines in `ThreatGroundFronts` - "Defenders of X: N armed marines, A armaments, burn B a day (D days)" at a Threat landing, "Defenders of X dry: ... fight at x0.5 until armaments arrive" and "Defenders of X rearmed" once a transition (`GroundFront.defendersDry`). Landing size: no bug - the sizing still does what it was written for (first-blow overruns are rare), the counter-attack's weight changed under it. Options put to the user: (1) size to repel - land to hold the first counter-attack at 1:1 with the margin, ~1.6x the marines, both sides since `beachheadNeeded` sizes human sieges too (recommended); (2) dig in on landing for the 1.5x cover (0.63 -> 0.94 of the defence, not enough, bends "troops that land push"); (3) `marineCounterAttackMult` back to 0.5. Not built; the user decides. Next round on the 13:03 jar when the machine is idle (the harness pauses on keyboard use).
- **The user, 13:12: "Size to repel but also I assume if a counter-attack is incoming attackers dig in and entrench, right?"** Partly, before: `shouldBrace` (2026-09-08) dug a front in only while it held NO ground and the blow would overrun it; a front holding a stratum pressed on and took the setback - written against counter-attacks at `marineCounterAttackMult` 0.25, and at 1.0 every counter-attack won. **Built 13:17 (jar 13:17:47, symbols 4,240), two knobs both on:** `threatinc_beachheadRepels` - the beachhead line is drawn at 1:1 x `siegeBeachheadMargin` (hold the first counter-attack) instead of the 2:1 overrun odds (`BattleRules.beachheadOdds`; `IncursionManager.beachheadNeeded`, `ThreatGroundFronts.beachheadTroops` / `beachheadSurvives` / `troopsToLand`), ~2x the marines a landing carried (0.83 -> 1.67 of the defence), both sides; `threatinc_frontBraceWhenBeaten` - `shouldBrace` tests `beatenIfPushing` (the blow beats the front at cover 1) through `counterAttackDanger`, ground held or not, the assault-lands-first and finalPush exceptions kept; the board's "pressing on" line reads the same test. `docs/ground-war-fronts.md` "Bracing". Expected: fewer, bigger Threat landings that repel while pushing, then dig in as attrition turns the odds and resume as the entrenchment ramp or the garrison's bleed turns them back; the swarm's strikes dearer, so fewer. **hw194** = set A again on this jar, `-MaxMinutes 90` so the keyboard pause cannot truncate it (`run-siege-4.ps1`), launched 13:20.
- **hw194 mid-round (13:45, a w2,869 / b w2,853 / c w2,764): the brace FLAPS.** Braces 69 / 10 / 93 and climbing, repelled 0 / 0 / 1, "resumes its assault at 0 d of progress" after nearly every brace. Cause (ThreatGroundFronts.shouldBrace): the hold-fire exit read the NPC defenders' current stance, and tickDefenderStance reads the front's current cover - so the day the front braced the defenders dug in, the brace saw "no blow coming" and resumed, the defenders pushed, and round again (c Ragnar Complex 26 braces w2,258-2,285, a Laicaille Habitat 21, b Volturn 4; 4 flapping worlds in c by the ledger). Each flip zeroed the push progress and the cover, so a flapping front neither assaulted nor dug in - Ragnar still fell later. Fixed in source: only a player-owned colony's hold-fire order short-circuits the brace. hw194 stands as the repel-line read with the brace mostly wasted; hw195 (same snapshots, fixed jar) is the brace trial. Ledger row "front braces -> resumes" added (flapping worlds > 5 braces).
- **hw194 read (14:00; a w3,815 / b w3,829 / c w3,721, 0 exceptions) - the repel line read, the brace wasted by the flap.** Hives at w3,000: 64 / 69 / 86 (hw193 43 / 56 / 73, hw191 56 / 59 / 65, hw185 baseline 86 / 66 / 73); colonies (the four main factions) 35 / 37 / 25 (hw193 33 / 24 / 24). End: a 72 hives / 35 colonies, b 129 / 3, c 102 / 25 (hw185 ends 127 / 118 / 85). b and c the swarm's, c above its baseline; a contested and trending human - 53 human landings, 23 hives eradicated (the repel line sizes the humans' landings up too). Threat landings 21 / 66 / 42 at 21k / 66k / 51k troops (hw193 32 / 7 / 30 at 28k / 8k / 32k, so ~1,000 a landing, was ~900-1,150 - the repel line raised the ASK, the strikes carried what they had); victories 8 / 53 / 19. Counter-attacks 129 / 79 / 125: repelled 0 / 0 / 1 (structural: the NPC AI attacks only when it wins - a repel can only come from a hive or a player colony), overran 18 / 13 / 23, retook 41 / 46 / 55, battered 70 / 20 / 47. Braces 214 / 158 / 279 with 7 / 9 / 10 flapping worlds: every Threat front that flapped in a (Mazalot 56 braces, Raesvelg 38, Culann 36, Kazeron 27) and three of four in c (Citadel Arcadia 54, Sindria 44, Laicaille 36) took nothing - the flap stalled a's and c's sieges outright. Leash FIXED (0 of 223 / 108 / 90 relief recalls and 0 of 118 / 108 / 102 swarm-defend recalls inside 3,000 units). Arms: defenders dry 4 / 14 / 11 times, rearmed 1 / 3 / 6, of 25 / 80 / 53 logged landings. hw195 (same snapshots, 13:57 jar) launched 13:59 as the brace trial.
- **hw195 read (14:40; a w3,802 / b w3,819 / c w3,734, 0 exceptions) - the brace trial: the flap is gone, the fronts win more, the sector is noise.** Braces 36 / 7 / 23 against hw194's 214 / 158 / 279, resumes 12 / 1 / 9 with progress kept; flapping worlds 2 / 0 / 0 (a Mairaath 11, Mazalot 6 - re-braces across a long siege, not daily). At the front the brace shows: Threat victories per landing 15 of 27 / 8 of 14 / 32 of 44 (hw194 8 of 21 / 53 of 67 / 19 of 44; hw193 12 of 32 / 2 of 7 / 19 of 30), overruns per counter-attack 7 of 81 / 2 of 23 / 15 of 57 (hw194 18 of 129 / 13 of 79 / 23 of 125), repelled 0 as before. Hives at w3,000: 52 / 57 / 78 (hw194 64 / 69 / 86, hw193 43 / 56 / 73, hw185 86 / 66 / 73); end a 67 hives / 31 colonies, b 95 / 34, c 87 / 16. b swung from the swarm's (hw194 129 / 3 on 128 strikes) to contested (34 strikes) on the same snapshot and jar - the opening's variance, as on 2026-10-09; one game a snapshot cannot rank the brace at sector level. a is the human-trending seed in every round since hw191 (hives 56-72 against 24-35 colonies; the baseline reached 127): the humans land to the repel line too and eradicate 12-23 hives there. Bases: 15 / 22 / 29 assaults, all destroyed. hw196 = set B (hw183 snapshots, baseline hw186 115 / 138 / 185) on the same jar, launched 14:35.
- **The user, 14:40: "there's no point waiting for that, let's proceed with the marines landing loss change."** hw196 (set B) stopped at ~w2,400 unread. Built: THE DROP UNDER THE GUNS - a landing loses `dropLossPerGunDefence` 0.3 (hive 0.3) x the defence the batteries still add (`gunDefence`, the return fire's figure, so bombardment spares marines), at most 0.6 of the landing; both sides, once per landing or reinforcement (`ThreatGroundFronts.dropped`), never on fabricated troops; every gate and the planner size for the survivors (`afterDrop`, `landingFor`, `BattleRules.dropLoss` / `landingForSurvivors`, `IncursionManager.raidStrNeededAt` at the worn gun defence); the player's Land tooltip quotes the toll and the landing reports it. Scale: a size-6 colony with Heavy Batteries (defence ~2,000, battery share 2/3) takes ~400 of a 1,500-marine drop intact; a hive at the opening a few hundred of a 930-marine human landing. `ground-war-sieges.md` "The drop under the guns", facts DECISION 14:50, ledger row "drops under the guns". Jar 14:45:52 (4,251 methods). hw197 = set A on it, launched 14:47; read against hw195 (67 / 95 / 87, a 15 of 27 victories, humans 12 hives eradicated in a).
- **hw197 read (15:30; a w3,806 / b w3,824 / c w3,723, 0 exceptions) - the drop under the guns, first round.** Hives at w3,000: 61 / 66 / 83 (hw195 52 / 57 / 78, hw194 64 / 69 / 86, baseline 86 / 66 / 73); end 95 / 88 / 119 hives against 27 / 29 / 12 colonies (hw195 67 / 95 / 87 vs 31 / 34 / 16). a's best run since the baseline (hw191-hw195: 56-72 hives); c the swarm's; b contested. Hives eradicated by the humans 2 / 2 / 1 (hw195 12 / 2 / 7, hw194 23 / 0 / 8). The toll as paid: the Threat dropped 35k / 66k / 47k marines and lost 2,299 / 3,420 / 2,673 (6.6 / 5.2 / 5.7 percent) in 24 / 28 / 42 drops that met guns, 8 / 11 / 15 of them on intact defences; the humans landed far less - fronts deployed 3 / 9 / 3 against hw195's 15 / 2 / 14, the planner now carrying the toll in its ask - and lost 51 / 169 / 37 marines in 1 / 6 / 2 drops of 3 / 9 / 3 landings, because most hives have no battery growths (gun defence 19-169 at 13-60 percent condition) - a hive's drop toll is a few percent, a colony's a tenth. So the rule as built taxes the Threat more than the humans, the opposite of the intent, unless the hive constant is raised as the return fire's was (0.0024 = 3x, 2026-10-13): hiveDropLossPerGunDefence 0.9 recommended, or hive guns on more hives. One game a snapshot: a's swing (67 -> 95) is inside the opening's variance seen on b (129 -> 95 across hw194/hw195); the eradication count is the number to watch.

**hw198 (16:08, set A, swarm softens when it saves marines - 1a).** The user (16:00): "let's do 1 as well" after the hw197 read (0 / 20 / 78 bombardment days against 34 / 32 / 55 landings; a third to a half of the Threat's drops on intact guns). `ThreatGroundFronts.swarmWorth(market)` counts the drop toll: defence points wanted per fleet point lost = fabricateTroopsPerFP x mult / (frontHoldFraction + dropLossConstant x batteryShare x mult), the share as worn, so a day of bombardment is worth the marines it spares on the drop too; the strike's three gates read it, `defendWorth` keeps the hold line. Option 3 (base upkeep at parity) needed no build - bases have paid the hive size table since 2026-09-30 (`ThreatFrontlines.feedSize`). Jar 16:06:23 (4,252 methods). Read against hw197 95 / 88 / 119 and hw195 67 / 95 / 87: siege slices vs landings, drops on intact guns, victories per landing.

**16:20-16:40, tangible feeding built (the user: "make the supply thing tangible so they send convoys both sides to maintain worlds and forward bases. The convoys don't need to return home they can just be absorbed when they reach their target").** `ThreatFeeding` (knob `threatinc_feedConvoys`, load 3 months, reserve 1): a world eats from a larder only a sailing fills. Hive: the feed's allotment beyond a world's own forge output docks and sails as a feeding swarm (the nearest hive's smallest spare Defense Swarm sent as a reinforcement, fuel paid), seated in the target garrison on arrival with the cargo landing in the larder; killed, the upkeep is lost. Bases: `feedSize` draws the depot alone (the instant home / faction draw is off), a feeding convoy of 3 months of the bill sails when credit + at sea < 1 month (home base first, else the planner's donor), settled where it lands and expired. Garrison upkeep untouched both sides. Larders open with 2 months once. Ledger rows "feeding swarm -> landed", "feeding convoy -> absorbed". Compiled clean to a scratch dir (hw198 holds the jar); jar and trial after hw198 ends (~16:55): hw199 set A vs hw198 / hw197, then set B. hw198 mid-round (w2,930): hives 60 / 60 / 72, landings 14 / 12 / 32, drops on intact guns 3 / 6 / 8 of 11 / 10 / 24, no exceptions.

**hw198 read (16:48, 1a soften when it saves marines, set A).** Hives 85 / 102 / 124 (peak 90 / 102 / 124) vs hw197 95 / 88 / 119 and hw195 67 / 95 / 87; colonies 29 / 30 / 12 vs hw197 27 / 29 / 12. **No measurable soften effect**: the swarm's drops on intact guns 9 / 9 / 13 of 23 / 16 / 39 (39 / 56 / 33 percent) vs hw197 35 / 50 / 37 percent; "bombardment still has work to do" waits 0 / 0 / 70 vs 26 / 29 / 29, bombarded days 31 / 18 / 27 vs 22 / 11 / 29. Cause, from the gate's shape: `readyToLand(market, troops, THREAT, orbitDone)` lands the moment the troops aboard can hold and survive the counter-attack, orbit or no orbit - the worth decides only when the troops are SHORT (whether to keep bombarding or give up), so a lower worth cannot make a swarm that can already hold bombard first. A soften-before-landing rule would have to gate the landing itself on the guns (e.g. land only once gunDefence is under what the drop toll makes worth bombarding off), not the worth - the user's call. Humans: fronts deployed 24 / 17 / 3 vs hw197 3 / 9 / 3 (hw195 15 / 2 / 14), eradications 22 / 11 / 3 vs 2 / 2 / 1 - a is the human-trending snapshot it was in hw194 / hw195 (23 / 12 eradicated); hw197's 2 was the outlier. Threat landings 32 / 24 / 55, victories 16 / 16 / 32 (50 / 67 / 58 percent). No exceptions. Jar 16:44:48 (4,271 methods, 105 classes) = tangible feeding; hw199 launched 16:48 on it (set A).

**17:00 audit: are the humans cheating (the user)?** On hw198a. No instant move the Threat lacks (link garrison upkeep draws home / in-reach on the spot, 87k of 157k supplies, as the hive's navy charge draws its one stock). Structural edges, all vanilla's: core colonies pay no size upkeep and come pre-built (144 size-points free vs the hive's 256 paying 30k/mo); supplies never bind them - stocks grew while colonies fell (Hegemony 101k -> 214k, ~510k idle across four factions at the end; the Threat spent 71.5k of 68.5k and held 8k); "made" tripled as links built producers (Hegemony 14 -> 49 units/mo; four factions ~87k vs the hive's 68.5k); reserves cover vanilla shortages under blockade (~344k supplies, ~840k fuel issued in a) where a hive's imports are cut; mobilisation's 6 free months and 5 militia marines/size/mo. Hulls favour the Threat 72.8k vs ~31k FP (Hegemony 12.3k FP idle at the end). Lever for the user: size upkeep on human colonies too. facts line added.

**17:30 build (the user: "ok try hive cover and size upkeep humans").** `ThreatHiveCover` (hive stock covers hive worlds' vanilla shortages as human depots do) and `ThreatCoreUpkeep` (size upkeep on every mobilised faction's core colony, from its own depot, feeding convoys refill, starve a size per starveDays; player exempt by default). Compiled clean; jar after the hw199 read. Trial hw200 set A.

**17:25 hw199 read (tangible feeding).** Hives 63 / 106 / 78 vs hw198 85 / 102 / 124; humans eradicated 30 / 5 / 13 vs 22 / 11 / 3; founded 60 / - / 78 vs 85 / - / 110. Feeding works (swarms 392 / 2,096 / 571 sailed, 1 / 1 / 0 lost; convoys 283 / 150 / 354, absorbed 141 / 74 / 171; human bases starved down 26 / 9 / 64; hive short 0). a and c worse, b better; human sieges up (200 / 268 vs 130 / 146); a idle on 90k supplies. Open: garrison churn (50-68k FP moved by feeding swarms) or the dock's hold. hw200 built (jar 17:26:38) but NOT launched: the user paused, then reversed the core upkeep (knob false) - new direction: bases as pure staging depots + military, founded as needed; the core grows vanilla and builds military over time at a supplies cost. Design proposed, nothing built.

**17:50 build (the user: "yes all 3 and keep hive cover").** Bases build military only (producers, conversions, holds gone from `buildStep`); founding gated on the faction's own report + no base in the planner's reach (`pickBase`); `ThreatCoreBuild` builds the shortage's answer and the next military step at core colonies, one start a faction a month, vanilla cost and time (replaces homeYards). Hive cover on, core size upkeep off. hw200 set A the trial.

**17:51-17:57 hw200 launch.** First launch ran under the hw199 tag (run-siege-10.ps1 kept `$n = 199`; the sed on the hw199 script missed the bare number) and the harness deleted / overwrote the hw199 raw logs before it was stopped at 17:55 - the hw199 read above (17:25) is the record. Relaunched 17:57 as hw200 on jar 17:50:40 (834ad644 + ledger fixes). Lesson: a new driver script must be grepped for the bare round number, not the tag.

**18:11 hw200 ABORTED (early check).** Hives 27 / 51 / 43 at war ~3,000-3,180 (hw198 / hw199 ~60-70 there). Cause: the hive cover covered every vanilla deficit at a hive world, population demand included - recreational drugs cost 636k / 563k / 583k supplies a game, the supplies stock fell 80k -> 5k (a), 1.3k (b), founding and growth stalled. The human side read as intended in the same check: bases founded 2 / 1 / 1 (10-15 a faction before), core build starts 88 / 75 / 71 (Patrol HQs, Military Base and Battlestation upgrades), holds 0 / 13 / 16, 0 exceptions. Fix: `ThreatHiveCover.COVERED` = fuel, supplies, heavy machinery, hand weapons only (as narrow as the humans' `ThreatReserves.COMMODITIES`). hw201 the rerun. Lesson: a new cover rule's first check reads WHAT it bought, not how many issues.

**18:50 hw201 read (staging-only bases + founding on need + core build + hive cover, industry inputs).** Hives 90 / 132 / 104 vs hw198 85 / 102 / 124 (hw199 63 / 106 / 78); humans eradicated 6 / 3 / 6 vs 22 / 11 / 3 - the swarm's in all three. Bases founded 3 / 7 / 11 (hw198 70 / 74 / 53), every one lost to battle or a strike, humans end with 0-1 links; sieges 67 / 76 / 166 (130 / 210 / 146). Core builds 103 / 130 / 111 (Military Base upgrades, battlestations, heavy batteries, Heavy Industry answers), holds 5-11. Hive cover 59 / 124 / 259 issues, 750-3,000 supplies/mo, 0-8 refused. Feeding 364 / 1,640 / 887 swarms, 0-1 lost. 0 exceptions. Open for the user: too few bases now? Set B (hw202) launched 18:52 on the same jar.

**19:08 hw202a CLONE FAILED at launch:** the set B list in run-siege-9..12 named the OceanPena pre-opening snapshot `hw183ad1998`; the save is `...hw183ad1988` (the hw186 / hw190 / hw192 / hw196 rounds used the right name). b and c ran from 18:51 unaffected; a relaunched alone 19:09 (sbs.ps1 -Tags hw202a), ends ~19:50. Scripts fixed.

**19:09-19:12 hw202 KILLED by my own relaunch of a.** `sbs.ps1` kills every Starsector process on start (`KillGames`), so the solo hw202a launch ended b at d3,144 (90 hives) and c at d3,451 (151 hives) - partial logs in scratchpad/overnight. Rerun as hw203 (set B, same jar 18:13:03) from 19:12, ends ~19:55. facts line added.

**19:12-19:15 hw203 killed too:** the solo hw202a harness was still waiting on its load when hw203 started; hw203's KillGames ended it, and its exit path killed hw203a in turn. Everything stopped, no harness left, hw204 (set B, same jar) launched clean at 19:15, ends ~20:00. Rule: one sbs.ps1 at a time - check for a running one before any launch.

**hw204 read (19:50; set B - a OceanPena w3,807 / b ZhiFarah w3,529 / c AphelionDysnomia w4,028 on 4364b4db, 0 exceptions) - all three the swarm's, a and b slower than the pre-change baseline.** Hives 90 / 94 / 145 (hw186, the same snapshots on the defenders jar before the day's ground and economy changes: 115 / 138 / 185; hw202 partial on this jar: b 90 at w3,144, c 151 at w3,451 - hw204b had 58 at w3,144, so one build swings 30 hives), climbing in every game (a 56 -> 90 and b 48 -> 94 over the last 1,000 days, c 118 -> 145). Colonies left 30 / 32 / 7 (hw186 24 / 21 / 14): in a and b the mobilised core holds (persean 9 / 8, independent 11 / 10), c is near-wiped. Threat ground victories 23 / 19 / 48 of 40 / 27 / 63 landings; hives eradicated by human fronts 8 / 4 / 1 of 33 / 27 / 51 landings (`Colony eradicated:` is a hive's core destroyed). **Bases: 12 / 1 / 2 founded, but not by the frontline planner** - 12 / 1 / 1 came from `ThreatOutposts.planNPC` (the 2026-09-26 purged-world path: a forward base raised over a hive world the faction's front has just eradicated, `Outpost: X holds Y with a forward base (paid from Z)`), paid on the spot from a base as far as Tartessus and skipping the founding convoy (2026-10-11), the hulls gate and the new reach gate; the planner's own `planFor` founded 0 / 0 / 1 (a: 4 "cannot pay", 4 "founds no link - hulls"). hw201 was the same (3 / 7 / 10 of 3 / 7 / 11 from planNPC). So "founded as needed" is in force and founds almost nothing; the bases that exist are reconquest bases. 3 / 0 / 1 lost to strikes. **Core build** 138 / 108 / 87 starts (Military Base upgrades 23 / 22 / 19, Battlestations 13+17 / 11+11 / 6+6, Heavy Batteries 15 / 13 / 6, High Command 7 / 5 / 3, Star Fortress 5 / 2 / 1, Heavy Industry to answer hulls 16 / 10 / 15, fuel plants 2 / 1 / 2), holds 15 / 31 / 6. **Hive cover** 138 / 105 / 62 issues: fuel 144k / 87k / 57k (2-5 percent of the fuel spent), supplies 66k / 39k / 25k (about 1 percent of the supplies spent; heavy machinery 9 / 7 / 0 issues, no hand weapons), "cannot cover one" 5 / 3 / 1 at month-end stock lows under 1,100. **Feeding** swarms 1,032 / 1,008 / 3,317 sent, 1,010 / 987 / 3,292 landed, 0 lost; base feeding convoys 27 / 2 / 2, held 11 / 2 / 0. Ledger: no 0-or-100-percent row beyond the known ones (counter-attacks repelled 1 / 0 / 0 of 84 / 56 / 73 is the dig-in; `front reinforced` 0 tried / 7 effect is a stale pattern, `Siege pass (reinforce)` is no longer logged). Nothing to fix. hw205 = set A second sample on the same jar, launched 19:51 (run-siege-15.ps1, siege15.done), ends ~20:30. **For the user:** (1) the purged-world path is now the only working founder and it breaks the convoy rule - either route it through `dispatchFounding` from the front's own base (recommended: the front is already there, so the kit sails from the nearest base and the base stands up when it lands) or accept it as reconquest; (2) with the planner founding ~0, is "as needed" too tight (its reach test is `ThreatFleetOrders.pickBase` within expeditionRangeLY, and the hulls gate refuses 4 a game)?

**hw205 read (20:25; set A second sample on 4364b4db - a AmaruDugas w3,802 / b PoseidonDeimos w3,835 / c AresDaniels w3,732, 0 exceptions) - all three the swarm's, stronger than hw201.** Hives 134 / 149 / 128 (hw201 on the same jar 90 / 132 / 104; hw198 85 / 102 / 124; hw185 baseline 127 / 118 / 85), climbing in every game; colonies 23 / 13 / 28. Threat ground victories 29 / 43 / 26 of 38 / 55 / 44 landings; hives eradicated by human fronts 1 / 1 / 7. Bases founded 0 / 0 / 10 (c: 6 planNPC, 4 planner convoys) - the planner's gate founded nothing in a and b. Core builds 95 / 114 / 109 (holds 4 / 23 / 12), hive cover 39 / 154 / 145 issues (0.9k / 0 / 1.2k supplies, 0 / 0 / 1.5k fuel - trivial), feeding 262 / 2,372 / 816 swarms, 0 lost. Ledger: nothing new (`front reinforced` tried 0 is the stale pattern). Ran at 47 days a minute against 70 (javac and a build were running beside it). Nothing to fix; the two decisions above (planNPC removed, THE CHAIN) were built meanwhile - jar 20:26:17 (76969cef), hw206 (set B) then hw207 (set A) launched 20:27 on it (run-siege-16.ps1, siege16.done), ends ~21:40.

**hw206 read (21:05; set B on the chain build 76969cef, jar 20:26 - a OceanPena w3,802 / b ZhiFarah w3,536 / c AphelionDysnomia w4,009, 0 exceptions) - all three the swarm's; the chain founds, and churns.** Hives 98 / 84 / 131 (hw204 on the 18:13 jar 90 / 94 / 145), colonies 34 / 30 / 10. Every base came by founding convoy (59 / 17 / 11 sailed, 0 lost, 1 turned back; 0 from the removed purged-world path). **Founded 55 / 16 / 9 on 32 / 14 / 8 sites** - the user at 20:50: "33 founded??????". Cause: 27 / 5 / 4 bases were dismantled "no garrison to hold it" (the 2026-09-30 no-paper-bases rule: a front link unguarded 60 days is torn down) after the guard asked of the nearest colony base was refused "cannot pay the voyage" (82 refusals in a) or recalled "behind the front" (22) and the front came back; the empty site broke the chain and was re-founded - Satanazes four times by three factions. 12 / 7 / 5 fell to the swarm. Each of five factions also runs its own chain toward the same hives (Lilith: 10 bases). Options given 20:52: (1) the guard sails with the kit and nothing is dismantled for want of one, (2) one chain per hive sector-wide with shared staging, (3) a dismantled site closed a year. **The user chose 1 (20:55).** Built 21:10: `ThreatConvoys.dispatchFounding` sizes the escort to `ThreatFrontlines.guardFP` (guardNeed in FP, 0 under 30) via a `buildHulls` minimum-escort overload and sails nothing when the paid escort is under 95 percent of it ("cannot pay the guard's passage"); `pollFounding` hands the fleet to `foundLanded`, which at a front site (`needNow` 30 FP up) calls `adoptGarrison`: the convoy is re-flagged a war fleet, ordered DEFEND_LOCATION over the link, registered as its garrison with the donor as home and its warship points committed to the donor's hull ledger (MEM_NO_HULLS cleared); a rear kit's convoy goes home as before. The poll's "no garrison to hold it" dismantling is gone (unguardedDays still counts for the monthly retry); `planFor`'s prefilter is the garrison budget alone (`guardBudgetOk`). hw207 (set A, chain build) runs to ~21:40; the option-1 jar builds after it, hw208 (B) / hw209 (A) the trial.

**21:23 hw207a (PoseidonDeimos, set A on the chain build) tripped the watcher's `dry` signal:** fuel stock 594 at w2,955, one swarm broke up over Komana (fuel 34k under the 37.5k reserve). The bombard hold drank 128k fuel in two months (`[bombard hold 76647]`, `[51651]`) - the orbit-bombardment fuel drain open since hw165 (O1 bombard budget, the user's call), not today's changes: hw201b and hw205b on the same snapshot bottomed at 151 and 2,042 fuel. Watcher restarted with `dry` ignored; hw207 runs on.

**hw207 read (21:45; set A on the chain build 76969cef - a PoseidonDeimos w3,815 / b AresDaniels w3,733 / c AmaruDugas w3,821, 0 exceptions) - all three the swarm's, the same churn.** Hives 114 / 101 / 88 (hw205 on the 18:13 jar, same snapshots in a different letter order: AmaruDugas 134, PoseidonDeimos 149, AresDaniels 128 - so PoseidonDeimos 149 -> 114, AresDaniels 128 -> 101, AmaruDugas 134 -> 88), colonies 38 / 28 / 28. Founded 44 / 45 / 19 on 28 / 28 / 12 sites, all by convoy (46 / 48 / 20 sailed); dismantled "no garrison to hold it" 13 / 16 / 6, destroyed 15 / 12 / 5; 0 from the removed path. Hives eradicated by human fronts 3 / 5 / 1; Threat ground victories 10 / 20 / 24 of 21 / 31 / 34 landings. Core builds 132 / 108 / 101, hive cover 182 / 162 / 102 issues, feeding lost 0. a's fuel bottomed at 594 (the bombard-hold drain above). The chain build costs the swarm 20-45 hives a game against the 18:13 jar on both sets (set B 98 / 84 / 131 vs 90 / 94 / 145 is level; set A 114 / 101 / 88 vs 149 / 128 / 134 is down) - the bases are back, half of them churned. hw208 (set B) / hw209 (set A) on the option-1 jar 21:44:41 (b67bf644 + 9e4687d8) launched 21:45 (run-siege-17.ps1, siege17.done), end ~23:00.

**22:05 hw208 early check (option 1, set B, ~w2,850-3,180): the mechanism works, the purse was wrong.** 0 exceptions; one kit landed at a front site and its convoy stood as the garrison (Xolotl: 209 FP, strength 312 of 280 needed); 0 bases dismantled unguarded (hw206 at this point: 27). But founded only 3 / 2 / 5 (hw206 33 / 6 / 8): "cannot pay the guard's passage" 25 / 21 / 26 times, every one 30 FP paid of 200 asked (the minimum guard, frontlineGarrisonFP; a few 800-3,600 beside big hives) - from colonies as big as Jangala and Tartessus. Cause: `paidEscort` pays the escort above the convoy's base 30 FP from the payer's OWN spendable stock beside the kit (`escortStock`), while a garrison's voyage was paid from `ThreatFrontlines.pooled` - the base and every market reaching it (hw206a sent 42 garrisons that way). Fixed 22:15: the minimum escort is exempt from the donor's trim (`buildHulls`), and `dispatchFounding` pays the guard part as a garrison voyage from the pool (`ThreatFrontlines.payGuardVoyage`: pooled check, drawSpendable + payFromOthers, folded into the fleet's provision so a refusal or the return refunds it); the convoy's own escort pays as before. hw208 runs on as data (the no-dismantle half); the driver is stopped before hw209, the jar rebuilt, hw209 (B) / hw210 (A) the trial (run-siege-18.ps1, siege18.done).

**22:30 hw208 read (option 1 first cut b67bf644, set B, jar 21:44 - a OceanPena / b ZhiFarah / c AphelionDysnomia, all to ~w3,800, 0 exceptions) - all three the swarm's, the churn gone, the founding starved by the purse.** Hives 81 / 111 / 105 (hw206 chain build 98 / 84 / 131, hw204 18:13 jar 90 / 94 / 145), colonies 26 / 34 / 29. Founded 3 / 10 / 10 on 3 / 10 / 10 sites (hw206 33 / 6 / 8 on 6 / 6 / 8 sites - every base founded once), all by convoy (3 / 11 / 10 sailed, 0 turned back); the kit's escort stood as the garrison 0 / 6 / 1 times, rear sites sent the convoy home 3 / 4 / 9; dismantled unguarded 0 / 0 / 0 (hw206 55 in all), destroyed 3 / 5 / 9. "Cannot pay the guard's passage" 82 / 54 / 65: 66 / 47 / 61 of them 30 of 200 FP (the purse bug fixed 22:15), the rest 800-7,633 FP guards beside big hives (the strongest strike in reach x margin; those stay unpayable from the pool too, by design - no guard a faction cannot match). Hives eradicated by human fronts 1 / 4 / 0, Threat ground victories 27 / 23 / 22. Core builds 140 / 120 / 143, hive cover 296 / 114 / 167 issues, feeding lost 0; a's fuel bottomed at 0 (the bombard-hold drain, O1). Effects ledger c: feeding 1,934 -> 1,910 landed, 102 relief leash recalls + 94 defend recalls at hold range, 10 founding convoys -> 10 bases. hw209 (B) / hw210 (A) on the pooled-guard jar 22:25:29 (2a34741f) launched 22:26 (run-siege-18.ps1, siege18.done), end ~23:40; the hypothesis: founding back to 10-30 a game with the guard aboard, 0 unguarded dismantling, swarm holds.

**22:46 hw209 early check (pooled guard 2a34741f, set B, ~w2,940-3,130): the purse fix works.** 0 exceptions; founded 26 / 7 / 6 (hw208 at this point 3 / 2 / 5, hw206 33 / 6 / 8 with half churned), the kit's escort stood as the garrison 4 / 0 / 1 times, rear sites sent 22 / 7 / 5 convoys home, dismantled unguarded 0; the guard's passage refused 9 / 1 / 8 - all but one from the pool at 200 FP (800-1,500 fuel short), one 512 of 803 FP. a OceanPena hives 50 at w2,940 (hw208a 62 at the same day) with 24 bases founded and 7 destroyed: more bases, fewer hives, the trade the chain buys. b 66, c 100. One adoption stood 235 FP at a need of 5,062 (Beta Chira I, from Gamma Chira I Forward Base): the need read at dispatch (guardFP, no link) was 200; the landing read counts the strike in reach of the new link. Ends ~23:00, hw210 (A) follows.

**23:06 hw209 read (pooled guard 2a34741f, set B, jar 22:25 - a OceanPena w3,805 / b ZhiFarah w3,536 / c AphelionDysnomia w4,015, 0 exceptions) - all three the swarm's, the bases back without the churn.** Hives 111 / 93 / 142 (hw208 option-1 first cut 81 / 111 / 105, hw206 chain build 98 / 84 / 131, hw204 18:13 jar 90 / 94 / 145), colonies 37 / 35 / 7 with 27 / 24 / 0 bases standing at the end. Founded 49 / 35 / 6 on 45 / 35 / 6 sites (every re-founding after a destruction, none after a dismantling), all by convoy (49 / 36 / 6 sailed, 0 turned back); the kit's escort stood as the garrison 8 / 4 / 1 times, rear sites sent 41 / 31 / 5 convoys home; dismantled unguarded 0 / 0 / 0, destroyed 22 / 11 / 6 (a: 14 by a Threat fleet, 8 in battle). The guard's passage refused 40 / 11 / 13 - 30 / 10 / 13 from the pool (200 FP, 800-1,500 fuel short), the rest the payer's own purse for 800-3,214 FP guards beside big hives; c founded only 6 because its humans hold 7 colonies. Hives eradicated by human fronts 4 / 11 / 0, Threat ground victories 16 / 17 / 45. Core builds 264 / 146 / 111, hive cover 180 / 77 / 25 issues. Adopted guards landed at strength 334-524 against needs of 280 (eight times) and 875-5,062 (five): the need read at dispatch (guardFP: the strongest known strike in reach) grew by the landing - a swarm arrived or was seen meanwhile; garrisonBase tops those up or they fall. OPEN for the user: (1) the chain's cost in hives on set B is gone (111 / 93 / 142 vs 90 / 94 / 145 on the 18:13 jar) but a founds 49 bases and loses 22 - is that the staging line wanted, or too many? (2) one chain per hive sector-wide (shared staging) still unbuilt; (3) O1 bombard budget (a's fuel bottomed at 0 again). hw210 (set A) launched 23:06, ends ~23:45.

**23:42 hw210 read (pooled guard 2a34741f, set A, jar 22:25 - a PoseidonDeimos w3,814 / b AresDaniels w3,728 / c AmaruDugas w3,811, 0 exceptions) - all three the swarm's; the bases stand, the chain still costs set A hives.** Hives 144 / 84 / 91 (hw207 chain build on the same systems 114 / 101 / 88; hw205 18:13 jar 149 / 128 / 134), colonies 12 / 30 / 29 with 6 / 19 / 19 bases standing. Founded 18 / 33 / 26 on 17 / 32 / 25 sites (one re-founding each after a destruction), 18 / 33 / 27 sailed, 1 turned back; the kit's escort stood as the garrison 7 / 2 / 2 times, rear sites sent 11 / 31 / 24 home; dismantled unguarded 0, destroyed 12 / 13 / 7. Guard's passage refused 9 / 13 / 10 (6 / 12 / 9 from the pool at 200 FP, the rest the own purse for 650-1,071 FP guards). Hives eradicated by human fronts 1 / 10 / 3, Threat ground victories 42 / 14 / 25; core builds 107 / 116 / 120, hive cover 125 / 121 / 118 issues; fuel bottomed at 0 in all three (O1). One guard landed at 71 FP (strength 81 of 280, Yami from Salamanca): 200 sailed, the convoy was fought on the way - garrisonBase tops it up or the base falls. Two adoptions stood 306-346 against needs of 5,567 and 9,902 (the need grew in transit, as in hw209).

**The six-game read of option 1 + the pooled guard (hw209 + hw210) against the 18:13 jar (hw204 + hw205):** swarm 6 of 6 (hives 111 / 93 / 142 + 144 / 84 / 91 vs 90 / 94 / 145 + 149 / 128 / 134 - set B level, set A down 5-44 in two of three: the bases cost the swarm hives on PoseidonDeimos's neighbours but never the game); bases founded 6-49 a game, each site once bar re-foundings after a destruction, 0 dismantled unguarded (the chain build hw206/hw207 churned 55 and 35); 0 exceptions in 12 games today. Bases standing at the end 27 / 24 / 0 + 6 / 19 / 19. OPEN for the user: (1) the density - OceanPena 49 founded, 22 destroyed, 27 standing; AresDaniels 33 / 13 / 19 - the staging line wanted, or one chain per hive sector-wide (shared staging, unbuilt)? (2) O1 bombard budget: fuel bottomed at 0 in 5 of 6 games. (3) the guard sized at dispatch (guardFP, no link) lands against a need that grew in transit (280 -> 1,125-9,902 in 7 of 23 adoptions); garrisonBase must top up or the base falls - a need read per hop would keep the kit home instead.

**2026-10-19 00:10-07:05: are the bases helping the humans (the user's question) - and YARDS FIRST.** Read of hw204/hw205 vs hw209/hw210 in `facts.md` ("Are the forward bases helping the humans"): the bases stage (346 of 634 siege orders from a base in hw209a vs 43 of 329) and keep 2-7 colonies in 4 of 6 games, but outcomes do not move because all 720 of hw209a's postponed sieges were hull-bound (25 FP a point) with 200-250k fuel and 60-70k supplies banked; a kit is ten days of hegemony's income, the count is the planner's shape (six factions chaining toward 19 hives); core builds 80-120 military vs 10-18 producers a game; human navy and stock lines are logged monthly but nothing summarises them (digest card proposed). The user (00:20): heavy industry is the primary objective, the wartime economy focuses 100% on hull production first where possible -> YARDS FIRST built (`ThreatCoreBuild.yardStep`, `ThreatFactionStock.yardWant`, `canFund` + siege provisioning net of it; `hull-pool.md` 6), jar 07:04:36. hw211 (set B) / hw212 (set A) the trial (run-siege-19.ps1, siege19.done) against hw209 111 / 93 / 142 and hw210 144 / 84 / 91; the hypothesis: Heavy Industry at every core colony that can site one within the first year, yards FP/mo up (hw209a all humans 4.4k -> 4.2k), fewer kits early, the hull bound on sieges lifts late - and the swarm must still win.

**07:26 hw211 early check (YARDS FIRST fa59fa7a, set B, ~w2,670-3,020): the yards go up at once, the navy triples.** 0 exceptions; Heavy Industry built 32 / 31 / 31 and upgraded to Orbital Works 30 / 30 / 29 - nearly every core colony that can site one, inside the first months (the stocks pay: Sindrian 'fuel 137k covers 20 months, supplies 87k surplus'); yard holds 14 / 20 / 34 (quiet, 27-4,361 supplies short at the colony), 'founds nothing while its yards wait' 4 / 4 / 6. Yards output all humans 4.5k -> 12.9k / 4.5k -> 13.2k / 3.8k -> 7.6k FP a month (hw209a ended 4.4k -> 4.2k). Bases founded 35 / 13 / 13 (hw209 at this point 26 / 7 / 6), military builds 68 / 34 / 50. Hives 50 / 57 / 102 (hw209 at the same day 50 / 66 / 100). Ends ~07:45, hw212 (A) follows.

**07:53 hw211 read (YARDS FIRST fa59fa7a, set B, jar 07:04 - a OceanPena / b ZhiFarah / c AphelionDysnomia, 0 exceptions) - all three still the swarm's, the human navy is now vast and mostly idle.** Hives 93 / 67 (peak 71) / 136 (hw209 111 / 93 / 142), colonies 35 / 43 / 20 (hw209 37 / 35 / 7) with 41 / 25 / 2 bases standing. Heavy Industry built 32 / 31 / 32, Orbital Works 30 / 31 / 30 (every core colony that could), yards output all humans 4.5k -> 11.5k / 4.5k -> 14.5k / 3.8k -> 4.4k FP a month; the human hull pool 11k -> 79k / 11k -> 100k / 7k -> 24k FP, of it FREE at the end 69k / 92k / 2.5k. Bases founded 54 / 37 / 30 (hw209 49 / 35 / 6), kits waited on the yards 4 / 5 / 11 times, military builds 100 / 91 / 78; siege orders 1,053 / 477 / 1,741, play successes 54 / 53 / 17 (hw209a 13), hives eradicated by human fronts 11 / 13 / 3 (hw209 4 / 11 / 0), postponed-for-provisions lines 240 / 126 / 145 (hw209a 720). The yards did what was asked - the hull bound is gone in a and b - and the war did not turn: ZhiFarah held 43 of 50 colonies against 67 hives with 92k FP of free hulls never sent. What binds the human offensive now is the next question (the postponement reasons and the plays' neutral outcomes, below). hw212 (set A) running, ends ~08:30.

**08:33 hw212 read (YARDS FIRST, set A - a PoseidonDeimos w3,805 / b AresDaniels w3,682 / c AmaruDugas w3,808, 0 exceptions) - all three the swarm's.** Hives 137 / 79 / 83 (hw210 same systems 144 / 84 / 91), colonies 24 / 33 / 32 (hw210 12 / 30 / 29) with 1 / 36 / 24 bases standing. Heavy Industry 33 / 25 / 27, Orbital Works 32 / 23 / 25, yards 4.5k -> 5.4k / 4.2k -> 9.8k / 3.8k -> 7.8k FP a month, hull pool 11k -> 42k / 12k -> 45k / 8k -> 44k with 36k / 29k / 35k FREE; bases founded 17 / 55 / 32, play successes 22 / 56 / 48, hives eradicated 8 / 8 / 15 (hw210 1 / 10 / 3), postponed-for-provisions 112 / 408 / 106.

**The six-game read of YARDS FIRST (hw211 + hw212) against hw209 + hw210:** swarm 6 of 6 (hives 93 / 67 / 136 + 137 / 79 / 83 vs 111 / 93 / 142 + 144 / 84 / 91 - down 5-26 a game, no game turned); humans keep 2-12 more colonies in 5 of 6; the yards are built at once (25-33 Heavy Industry, 23-32 Orbital Works a game) and the human hull pool ends 24-100k FP (was 21-27k) with 60-90% of it FREE in 5 of 6; play successes 17-56 a game (was 13-36), hives eradicated by human fronts 3-15 (was 0-11); 0 exceptions. The hull bound is lifted and the war did not turn: what binds the human offensive now is the war council - Hegemony in hw211b ran at most 3 plays at once (`majorLimit` = siege capacity / councilMajorPlayFP, a 2026-10-02 simulator result), 88 plays in 1,800 days for 14 successes, 19 of its sieges 'could not be paid after all' with 15-30k FP free (the postponement reads the base's faction free hulls at the launch day; its hulls were out), the hull-poor factions (Tri-Tachyon 420 free, 104 unpaid) get no hulls from the rich (the hull aid convoy carries the ships commodity from a port's stockpile, not the pool), and plays wait on fresh reports ('the picture is fresh' 62, 'no fresh report' 19). Hegemony's free hulls grew 4k -> 15k by month 10 and sat. OPTIONS for the user (strategy before knobs): N1 plays scale with the free navy - majorLimit and the play's size from free FP, so 30k free runs ten plays, not three (recommended: the yards' output has nowhere to go otherwise); N2 hull lending - the rich lend pool hulls to a sieging ally's base (the pool, not the ships commodity); N3 council off for the humans (pd7a killed 27 hives vs 1-2 - a big swing, and the user built the council to replace FP-sized sieges).

**hw213 (B) / hw214 (A) - COUNCIL OFF, allied convoys answer shortages, hull lending (2026-10-19 09:10, the user's decision 08:40: "Ehh turn the council off and yeah factions should send supply convoys to help with shortages like the player does with supply missions").** Jar 09:05. Three changes: (1) `threatinc_warCouncil` false - `ThreatAttackPlanner.active` is true again and `launchPlanned` sails the sieges through `launchSiegeExpedition` (same fuel / supplies / hull gates, no `majorLimit`); facts 269 records the last council-off run (pd7a, 2026-10-02: ~2 sieges a month, 27 hives killed) on a build 17 days older than every economic rule since, so the planner's pace on today's economy is what this round measures; `ThreatStance` is read today only by `ThreatColonyUpkeep.feedShare` / growth order. (2) `ThreatCoalition.allyAid`'s stock pass sends from every willing ally (willingness > 0) without the `allyAidChance` 0.5 roll, and `ThreatConvoys.pickAllyDonor` takes the need so a spare that covers it sails under the `convoyMinLoadFraction` floor (hw211b: 25 help requests posted, 13 expired - 5 fuel, 6 supplies, 2 armaments; 18 allied convoys in 1,800 days against 91 / 97 in hw211a / hw212b). (3) hull lending: `launchSiegeExpedition` notes a hull-bound shortfall (`ThreatFactionStock.noteHullShort`, 30 days) and `aidHulls` lends `max(losses to rebuild, shortfall)` units from allies' free built pools (`ThreatHulls.spareUnits`, half the free built navy at the hull port). Read: hives vs hw211 93 / 67 / 136 and hw212 137 / 79 / 83; `Siege` launches and `Expedition postponed .* pay for` counts; `Allied Convoy Sails` by commodity and `a siege short of hulls`; `Help request withdrawn (expired)`; exceptions.

- **hw213 early check (2026-10-19 09:26, COUNCIL OFF + allied convoys + hull lending, set B, ~w2,900-3,100 of 3,800): hives 64 / 68 / 110 (hw211 at the same point 50 / 57 / 102), 0 exceptions; planner prongs sailed 347 / 252 / 809 with 159 / 15 / 98 hull-bound postponements; allied convoys 145 / 19 / 128 (hull lends "a siege short of hulls" 82 / 7 / 47, fuel 21 / 7 / 29, supplies 15 / 0 / 24); help requests posted 38 / 26 / 30, expired 10 / 8 / 10 (hw211b 13 of 25); Hegemony free hulls 8.1k / 8.7k / 32.5k.** (game-runs-2.md s54)

**hw213 STOPPED at ~w3,100 (2026-10-19 09:30, the user: "alright scratch it bring council back then do N1").** Council off read at the early check only: hives 64 / 68 / 110 against hw211's 50 / 57 / 102 at the same point, planner prongs 347 / 252 / 809, hull lends 82 / 7 / 47, allied convoys 145 / 19 / 128, help requests expired 10 / 8 / 10 of 38 / 26 / 30 - the planner's hundreds of prongs did not slow the swarm. Logs kept at `%LOCALAPPDATA%\Temp\threatinc-tests\ti-hw213[abc].txt`; hw214 never ran.

**hw215 (B) / hw216 (A) - COUNCIL BACK + N1 (2026-10-19 09:42 jar).** N1 on the code as it is, not as the hw212 read described it: there is no play cap (facts 501, 2026-10-04). The council's invasion line (`ThreatPlays.invade`, every `councilInvadeDays` 7 on the faction's day) picks the easiest hive its pools pay (`payingBase` -> `IncursionManager.siegeCanPay`), starts a hammer there and strikes the same day; `siegeCanPay` read marines, fuel and supplies but NOT the hull pool, while `launchSiegeExpedition` caps payable by `freeFP / 25` - so a hull-poor faction's play was refused at the launch and ended NEUTRAL, and the pass returned: nothing else that week. hw211b: Tri-Tachyon 104 of its 156 plays ended "its siege could not be paid after all" (the Hegemony 14 successes in 88 plays); hw211a: Church 143, Independents 95, Path 74, Tri-Tachyon 44. Built: (1) `siegeCanPay` caps payable by the free hulls as the launch does and notes the shortfall (`ThreatFactionStock.noteHullShort`) so the allies' hull lending (08:40) fires on it; (2) the pass goes on past a refusal to the next system. Sizing is unchanged: each siege by the faction's report of the world (the user, 2026-10-02). Expect: "could not be paid after all" near 0, more hammers a pass for the rich factions (Hegemony 15-30k free), hull lends to the poor. Read: hives vs hw211 / hw212; `Play .*: siege of .* sails` counts; refused plays; `a siege short of hulls`; Hegemony free hulls at the end.

- **hw215 early check (2026-10-19 10:02, COUNCIL BACK + N1, set B, ~w2,650-2,850): hives 53 / 51 / 94 (hw211 at ~w2,900 50 / 57 / 102), 0 exceptions; council sieges sail - c 70 HAMMER sieges by then (Independents 30, Persean 13, Hegemony 12); plays refused 12 / 1 / 43, EVERY one supplies-short at the launch: `siegeCanPay` does not net off the yard hold (`yardWant`) the launch nets off since YARDS FIRST - fix written (`scratchpad/patch-n1b.pl`), applied after hw216 for hw217 / hw218; hull lending ran in circles (a: Independents -> Church 15, Church -> Independents 12) - same patch, a faction with its own noted shortfall lends none; allied convoys 258 / 44 / 151; Hegemony a: 7,594 of 8,265 FP OUT, 671 free (spending, at last).** (game-runs-2.md s54)

**hw215 read (2026-10-19 10:24): hives 70 / 91 / 189, colonies 33 / 38 / 12 - mixed.** Against hw211 (93 / 67 / 136, colonies 35 / 43 / 20): OceanPena (a) is the best result on that snapshot yet - play successes 107 (54), hives eradicated by human fronts 26 (11), human landings 84 -> 26 cores destroyed (52 -> 11), the Hegemony kept 9-11k FP at sea through the game and ended 17.6k FP with 8.7k free; ZhiFarah (b) 91 (67) and Aphelion (c) 189 (136) fell: the Hegemony's core went 12 -> 5 and 12 -> 1 colonies (hw211 12 -> 12 and 12 -> 8), swarm strikes launched 63 / 131 (41 / 125), Threat ground victories 18 / 41 (8 / 37), successes 20 / 14 (53 / 17), human landings -> cores destroyed 4 / 5 (13 / 3). The Hegemony's navy in b: 18.7k FP at month 24 -> 4.6k at the end, "lost N FP with Hegemony task force" 163 times (relief and guard task forces against the strikes on its core), "cannot keep up N FP (supplies unpaid)" 5, yards 2.6k -> 1.3k FP/mo as the colonies went. N1 itself works: council sieges sailed 224 / 127 / 118 a game (play lines `HAMMER: siege of N FP sails`), the invasion pass no longer stops at a refusal; the refusals left (12 / 1 / 43) were ALL supplies-short at the launch = `siegeCanPay` not netting off the yard hold (`ThreatFactionStock.yardWant`) that `launchSiegeExpedition` nets off since YARDS FIRST - `scratchpad/patch-n1b.pl` adds it. Hull lending ran in circles in a: 515 hull convoys, 1,870 units lent, 1,831 landed, 0 lost at sea, Independents -> Church 34 and Church -> Independents 31 - a faction "short" for a siege (`hullShortFP`) still read as a surplus lender (`hullsSurplus` = free > 0); the same patch gates a helper with its own noted shortfall ("short itself"). Help requests still expire: 20 / 28 / 16 of 55 / 49 / 50. hw216 (set A) running from 10:24; `after-siege21.sh` applies n1b, rebuilds and launches hw217 (B) / hw218 (A) when it ends (~11:05). Open: whether the humans sailing more sieges exposes the core (more swarm strikes in b / c) or b / c are the opening's swing (one game a snapshot).

**hw216 DROPPED - hw216a hung on launch (2026-10-19 10:24-10:40).** `sbs-status.txt` stopped at "10:24:03 hw216a launching at 0,0"; the java process sat at 277 MB for 16 minutes and never logged "loaded" (a normal load is ~70 s; hw183a did the same on 2026-10-13). The watcher's 15-minute wait reported "hw216 never started"; driver, harness and game killed 10:40, the round not rerun (a failed clone means rerunning the whole round, facts "Never start a second sbs.ps1"). Instead `patch-n1b.pl` applied and the jar rebuilt 10:41 (siegeCanPay nets the yard hold off supplies as the launch does; a faction with its own noted hull shortfall lends none - "short itself" in the `Ally aid: no hulls` gate list), **hw217 (B) / hw218 (A) launched 10:42** by `run-siege-22.ps1`; hw218 covers set A on the N1 build. Read against hw215 70 / 91 / 189 (B) and hw212 137 / 79 / 83 (A): refused plays should be near 0, hull convoys far fewer than hw215a's 515.

**hw217 early check (2026-10-19 11:02, N1b, set B, b lost - "NO GAME WINDOW" at launch, the round ran a / c).** hw217a war ~w2,976: hives 61, refused plays 0 (hw215a 12), play sieges 59, hull convoys 55 / 48 landed (hw215a 515 all game), "short itself" gate 27; the Hegemony 42k FP with 39k FREE and 2.8k out - the navy sits again despite N1b, to read at the end. hw217c w3,180: hives 101, refused 0 (43), sieges 75, hull convoys 76. The watcher stopped on a `leash` signal in c: 7,804 lines "Reinforcement strayed from Khore: Defense Swarm (12 FP) 6257 units out (was: GO_TO_LOCATION -> Pair 'returning to the hive') - recalled" - DIAGNOSED (facts): a dry RAIDER returning to Pair was sent to rearm at Khore (its garrison flag never cleared on detach) and then seated home by the raider poll, so the garrison leash and the reinforcement leash fought over it every frame. Fixed in `scratchpad/patch-leash-raider.pl` (rearm skips raiders; the raider poll seats nothing a reinforcement book holds; `sendToGarrison` strips every garrison list), applied to the sources 11:12, built when hw218 frees the jar. `leash` added to the watcher's ignore list for this round.

**hw217 read (2026-10-19 11:23): hives 86 / - / 131, colonies 46 / - / 33 - contested both.** Set B on N1b (b "NO GAME WINDOW" at launch, the round ran a / c). Against hw215 (70 / 91 / 189, colonies 33 / 38 / 12) and hw211 (93 / 67 / 136, colonies 35 / 43 / 20): OceanPena (a) 86 hives but the humans at 46 colonies, their most on any snapshot - the Hegemony's core 11 of 12 (hw215a also held), 20 hives eradicated by human fronts (hw215a 26), human landings 73 -> 20 cores destroyed; Aphelion (c) 131 (189) and the Hegemony's core 9 of 12 (hw215c 1 of 12) under the same 93 swarm strikes - so hw215c's collapse was the opening's swing, not the sieges exposing the core. Council sieges sailed 203 / 262 (hw215 224 / 118), the Hegemony's 53 / 60 at a median 1,700 FP; refused plays 0 / 0 (12 / 43): the yard hold in `siegeCanPay` was the last refusal. Hull lending: 141 / 157 hull convoys (hw215a 515), siege-short lends 110 / 138, the "no hulls" gate 47 / 100 - the circle is broken but a quarter of all allied convoys still carry hulls. The Hegemony's navy in a: 42k FP with 39k free at ~w2,976, 26k with 15k free and 10k out at the end (yards 4.5k FP/mo); in c 8.4k, 1.5k free, 6.7k out - spent. Help requests expired 20 / 19 of 58 / 73. Effects: swarm strikes 93 / 93 -> 68 / 85 sieges taken over, daily sieges 95 / 101 -> landed 32 / 32 -> Threat ground victories 17 / 20; feeding swarms 1,256 / 1,325 landed 1,214 / 1,288; reinforcements 2,222 / 5,297 sent. The leash loop (7,804 lines, c) is in this log, fixed for hw219 (facts). OPEN for the user: OceanPena leans human (46 colonies, 86 hives) - whether the invade passes start too few plays is what the new pass line answers in hw219 / hw220.

**hw218 read (2026-10-19 12:00): hives 112 / - / 83, colonies 37 / - / 40.** Set A on N1b (b AresDaniels "NO GAME WINDOW" at 300,0 - the same slot and offset as hw217b; the first game at 0,0 and the third at 600,0 ran both times, so the second launch is what the loaded machine drops). Same snapshots as hw212 (137 / 79 / 83, colonies 24 / 33 / 32) and hw210 (144 / 84 / 91): PoseidonDeimos (a) 112 hives, colonies 37, the Hegemony's core 12 -> 1 (hulls 1.3k FP, 497 out; its council sieges 13 of 124; swarm strikes 63 -> 49 takeovers, Threat ground victories 23 of 32 landings, human landings 24 -> 2 cores) - the swarm's, fewer hives than hw212 but the Hegemony gone; AmaruDugas (c) 83 hives, colonies 40 (32), the Hegemony 12 -> 7 with 17.4k hulls, 15.2k FREE, 2.2k out and 19 of 117 council sieges - 18 hives eradicated by human fronts, human landings 67 -> 18 cores, the navy idle as in hw217a. Refused plays 0 / 0; allied convoys 138 / 63 of which hulls 99 / 31 (siege-short lends 95 / 31); help requests expired 8 / 18. Leash strays 22 / 17 - the Khore loop was hw217c's raider alone. Feeding swarms 1,891 / 411 (hive upkeep is the swarm's main traffic in a). **N1b over four games: refused plays 0 in all, no exceptions; swarm 2 (hw217c 131, hw218a 112), contested 2 leaning human (hw217a 86 hives / 46 colonies, hw218c 83 / 40).** In both leaning games the Hegemony holds 15k FP free with 13-19 sieges of its own a game: the pass line in hw219 / hw220 says what stops the passes.

**hw219 early check (2026-10-19 12:23, leash fix + invade-pass line, set B; b lost its window again - third b-slot failure today): hw219a ~w3,085 hives 55 (hw217a 61 at the same point), hw219c ~w3,250 hives 143 (hw217c ~101).** Refused plays 0 / 0, play sieges 94 / 32, hull convoys 66 / 68, 0 exceptions, the watcher quiet (leash armed: strays 22 / 17 in hw218, none looping). THE IDLE NAVY EXPLAINED: the Hegemony in a holds 40k FP with 39.3k free and 803 out; its invade passes (739 in the log) end "no paying base in N: {marines=N}" - 594 systems refused for marines, 67 cannot pay, 22 its front finishes first; in c 479 / 104 / 1. Its reserve ledgers raise +40..+77 marines per market per 30 days (vanilla surplus x 0.5 + militia), the reserve 4,443 -> 2,052 marines over the game, while a full-strength landing wants 1,141-2,667 (the sieges that did sail). The marines bind the human offensive now that the yards do not - options P1 / P2 / P3 in facts for the user; the caveat that more human landings press the swarm harder in games the humans already lean.

**hw219 read (2026-10-19 12:39): hives 95 / - / 195, colonies 52 / - / 11.** Set B on the leash fix + invade-pass line (jar 12:01, d4020bd5; b "NO GAME WINDOW" a third time). Against hw217 (86 / - / 131, colonies 46 / - / 33) and hw215 (70 / 91 / 189, colonies 33 / 38 / 12): OceanPena (a) 95 hives, the humans 52 colonies (their most anywhere), the Hegemony's core 11 of 12, 14 hives eradicated by human fronts, human landings 81 -> 14 cores destroyed, swarm strikes 53 -> 50 takeovers, Threat ground victories 9 of 16; the Hegemony 39k FP, 35k free, 4k out, 44 council sieges of its own (263 all factions) - its passes refused 1,360 systems: marines 1,095, cannot pay 233, its front finishes first 32 (the marine bind, facts 12:30). Aphelion (c) 195 hives, colonies 11, the Hegemony 12 -> 4 (7.3k hulls), 130 swarm strikes -> 108 takeovers, 46 Threat ground victories of 83 landings, 5 bases founded all game - the swarm's outright, where hw217c on the N1b jar made 131 / 33: the leash fix changes no strategy, so Aphelion swings 60 hives on its opening (hw215c 189, hw217c 131, hw219c 195). Leash strays 14 / 8 (hw217c 7,804) - FIXED; "re-tasked meanwhile" 0 (the rearm pass skips raiders now, so the poll's guard never fires). Refused plays 0 / 0; allied convoys 193 / 244 with hulls 98 / 125, siege-short lends 97 / 92; help requests expired 24 / 21. hw220 (A) runs to ~13:17.

**hw220 read (2026-10-19 13:16): hives 113 / - / 41, colonies 51 / - / 70.** Set A on the leash fix + pass line (b "NO GAME WINDOW" a fourth time at 12:43; the relaunch patch 1ada125b landed after this harness had started). Same snapshots as hw218 (112 / - / 83, colonies 37 / - / 40) and hw212 (137 / 79 / 83, colonies 24 / 33 / 32). PoseidonDeimos (a) 113 hives, colonies 51, the Hegemony 12 -> 6 (8.9k hulls, 3.4k out), swarm strikes 42 -> 33 takeovers, Threat ground victories 10 of 27, human landings 37 -> 8 cores, 44 bases founded - the swarm's with a stronger human core than hw218a (1 colony left then). AmaruDugas (c) HUMAN: 41 hives at the peak, colonies 70, the swarm 62k FP on 9.4k FP/mo income (hw218c 57k / 8.8k but 83 hives), the Hegemony 10 of 12 with 17.4k hulls, 14.8k FREE, 2.6k out, 21 council sieges of its own (209 all factions), 10 hives eradicated, human landings 49 -> 10 cores, Threat ground victories 7 of 15, 40 swarm strikes -> 39 takeovers; the invade passes refused 621 systems, marines 522, cannot pay 98. Nothing in this build steers a strategy, so AmaruDugas 83 / 83 / 91 (hw212c, hw218c, hw210c) -> 41 is the opening: a human win unattended on a snapshot the swarm held three times. Refused plays 0 / 0; allied convoys 154 / 60 with hulls 98 / 51; leash strays 7 / 13; help requests expired 10 / 21. THE DAY (eight games, four rounds on N1 / N1b / leash): swarm Aphelion x3 (131-195), PoseidonDeimos x2 (112-113), AmaruDugas 83; humans lean OceanPena x3 (33 -> 46 -> 52 colonies, hives 70 -> 86 -> 95) and WIN AmaruDugas (70 colonies). Next: the marine step (the user's version, 13:00) - a marine-bound faction's core build raises the military ladder (Patrol HQ -> Military Base -> High Command) before another yard - specced in war-council-invasions.md, then hw221 (B) / hw222 (A).

**hw221 scratched 13:42 (2026-10-19), hw223 / hw224 launched 13:43 on the allied-staging build.** hw221 (B, the marine step): a alone ran (b lost its window again, the relaunch would have come after c); at d84 of the run 33 `marine step` lines - Diktat, Tri-Tachyon and the Persean League each raising Patrol HQ -> Military Base -> High Command at their largest colonies 234-3,105 marines short, holds where supplies ran out; passes still refused on marines (the buildings had not raised any yet). Scratched for the user's 13:55 decision: ALLIED STAGING A (an ally's base at Welcoming+ is a staging base; its stock the depot's; the guest's markets convoy to it; the guest's hulls pay) + CONVOYS ONLY (siege pools off, zealots sail as marine convoys, the invade pass stages one hammer a faction when no base holds a landing's stock). Trial hw223 (B) / hw224 (A) vs hw219 / hw220 (95 / - / 195, 113 / - / 41) and hw217 / hw218. Watch for: `hosts ... (allied staging)`, `sails X -> Y (<host>'s base)`, `staged N` on the pass lines, 0 `pooled for` lines (the pool is off), base counts (the point: fewer chains), and whether staged hammers reach STRIKE or fail at 60 days for stock.

**hw223 scratched 14:15 (2026-10-19): the LunaLib store overrode the pool knobs.** The two siege-pool knobs have LunaSettings rows, so the game read them from `saves/common/LunaSettings/threatinc.json.data` (true) rather than `settings.json` (false): 219 / 198 pooled draws, staged hammers struck at once ("its stock is in"), 90 staged in 70 days - the one-at-a-time gate never bound because nothing waited. Allied staging itself ran (41 / 18 hostings, 32 / 8 guest convoys, Diktat staging at the League's Madeira; a Diktat siege pooled Persean marines through the host, which is the pool, not the convoys). Store and CSV default set false; hw225 (B) / hw226 (A) relaunched 14:19 (run-siege-26). hw223b lost its window twice, relaunch included.

**hw225 read (2026-10-19 14:46): hives 84 / - / 123, colonies 34 / - / 17, bases 63 / - / 12.** First valid round of allied staging A + convoys only (set B; b lost its window twice, relaunch included). Pool off: 0 pooled draws. Allied staging: 27 / 18 hostings (the Diktat at the League's Madeira, the Path at the Church's Gilead), 17 / 11 guest convoys, 0 exceptions. Convoys: 1,024 dispatched, 889 landed, 461 holding off blockades (Baetis 95), 187k marines carried. BUT the human sieges stalled: hammers 215 / 142, struck 68 / 25, failed for stock 120 / 104 (60 days: 30 preparing + 30 waiting), held for relief owed 57 / 49; sieges sailed 76 / 27 (hw219a 263), paid-today strikes 58 / 13 (176). OceanPena 84 hives / 34 colonies (hw219a 95 / 52), Aphelion 123 / 17 (195 / 10). Unknown what the refusals were (siegeCanPay said no without saying why; Hegemony hulls 14.4k of 17.9k out at the check). Build 14:55: lastRefusal on the wait / failure lines, staging gate per base (was per faction). Next hw227 (B) / hw228 (A): read the refusal reasons first, then the sailed count against 263.

**hw227 read (2026-10-19 15:25): hives 88 / - / 176, colonies 22 / - / 13.** Convoys only with the refusal reasons logged and the staging gate per base. The swarm takes both (OceanPena 88 / 22 against hw219a's 95 / 52), but the human sieges are dead, not beaten: staged hammers 424 / 279, filled 0 / 6, failed 454 / 291 - refused for marines 342 / 264 (figures like 1,374 of 1,520, 826 of 2,666: the want grows as the garrison does), for points 109 / 27; sieges sailed 63 / 78, all paid-today strikes. Traced at Ailmar: marine convoys land in dribs (mean 256 / 189 marines), the hammer fails at 60 d, its staging clears, and the planner ships the base's marines to another base's default staging (Ailmar -> Ilm 2,255, -> Vannin 2,844); 42 of 46 big marine convoys in a were base-to-base. Marines circulate among 44 / 55 staging bases and never land. Per-base gate worse than per-faction (37 vs 76 sailed at the early check). Decision pending (S1 / S3 / min-load); hw228 (A) running.

**S1 built 15:37 (the user 15:30: "s1"), hw229 (B) / hw230 (A) from 15:37.** A play's staging outlives the play as the base's commitment (no marines shipped out while a landing want stands; cleared when a siege sails from the base or after 180 d), the waiting hammer gets another 30-d window whenever its refused figure rose a tenth of the need, two staging hammers a faction at once, one a base. hw228 (set A, convoys only without S1) was killed at ~d600 to free the jar. Watch: `keeps its commitment` / `met its commitment` / `lapsed`, `stock rising`, `its stock is in` (hw227: 0 / 6), sieges sailed (hw227 63 / 78, hw219a 263), hives / colonies against hw227 88 / 22, 176 / 13.

**hw229 died with the session (15:55) - partial read 16:20, relaunched as hw231 (B) / hw232 (A) at 16:14.** Both games went GAME GONE the same second the Claude session dropped; the driver and watcher were children of its shell. hw229a reached w2,688 (700 d), hw229c w2,811 (612 d), b never got a window. S1 ran clean: commitments kept 56 / 36, met by a siege sailing 2 / 4, lapsed at 180 d 2 / 2, taken over by a new play 28 / 36; 17 / 13 hammers renewed their window on rising stock, 3 waited 61-71 d. Against hw227 on the same snapshots per 1,000 war days: hammers staged 124 / 109 (hw227 317 / 226), failed 67 / 54 (250 / 184), strikes 21 / 21 (25 / 23), filled from muster 2 / 0 in all (hw227 8 / 9 in the whole run), base-to-base stock passes 151 / 77 (281 / 94), big marine convoys 4 / 6 (27 / 11). So the churn and the marine circulation halved, strikes held level, and a staged hammer still almost never fills: every refusal but three is marines, wants of 1,140-2,666 at a base (`marines 1021 of 1901 at Citadel Arcadia`, `305 of 2448 at Epsilon Sidor I Forward Base`) and most failures still wait only 29-31 d because the stock did not rise a tenth of the want in the window. Hives at the same month: a 37 (hw227a 40), c 73 (hw227c 87). The relaunch runs as Windows scheduled tasks (`scratchpad/seeds-hw174/launch-siege-29.cmd`, `launch-watch-29.cmd`; `schtasks /run /tn ThreatIncSiege29`), detached from any session; early check `check-hw231.sh` at ~16:37, full read ~17:25.

**hw231 read (2026-10-19 16:50, the S1 relaunch, set B, 1,800 d, 0 exceptions): hives 110 / 116 / 146, human colonies 36 / 38 / 20, bases 58 / 46 / 17 - the swarm's 3 of 3, and the human sieges live.** Against hw227 on the same snapshots (88 / - / 176 hives, 22 / - / 9 colonies by the corrected count): hammers staged 422 / 169 / 422 (hw227 575 / - / 362), failed 250 / 86 / 275 (454 / 291), struck on their day 82 / 39 / 55, filled from muster 20 / 18 / 13 (0 / 6), renewed on rising stock 111 / 53 / 86; commitments kept 280 / 90 / 318, met by a siege sailing 37 / 20 / 38, lapsed at 180 d 19 / 5 / 18; council sieges 109 / 64 / 74 (47 / 41); base-to-base passes 537 / 343 / 318 (509 / 150) and big marine convoys 59 / 31 / 19 (27 / 11) - the planner still moves stock between bases, now toward committed ones. The refusals are still marines (192 / 81 / 228) far over points (27 / 5 / 39) and most failed hammers waited the bare 29-31 d: a tenth of a 1,100-2,700 want in 30 d is about a faction's entire marine income, so the window rarely renews; the base's commitment keeps the stock and the next hammer at that base fills - that is where the 20 / 18 / 13 fills come from. The b game (ZhiFarah) got its window for the first time since hw217. OceanPena ran livelier both ways: 110 hives (hw227a 88) and 36 colonies (22). Verdict: S1 confirmed; the marine income (the marine step, facts 673 / 677) stays the human sieges' bind. hw232 (set A) from 16:49, read ~17:25.

**hw232 read (2026-10-19 17:20, S1, set A: PoseidonDeimos / AresDaniels / AmaruDugas, 1,800 d, 0 exceptions): hives 117 / 68 / 81, human colonies 28 / 29 / 33, bases 25 / 57 / 59 - the swarm's 3 of 3.** Set A baselines (corrected colony count): hw218 (N1b) Poseidon 112 / 27, Amaru 83 / 31; hw220 (marine step) Poseidon 113 / 37, Amaru 41 / 35; hw212 (yards first) 137 / 24, Ares 79 / 33, Amaru 83 / 32. S1 keeps the swarm where the best of those were while the human sieges run: hammers staged 191 / 407 / 246, failed 118 / 233 / 124, struck on their day 32 / 83 / 53, filled from muster 18 / 12 / 15, renewed on rising stock 54 / 87 / 53; commitments kept 123 / 280 / 148, met by a siege 25 / 52 / 28, lapsed 4 / 14 / 13; council sieges 56 / 103 / 78; refusals marines 96 / 200 / 106 over points 17 / 32 / 18. AresDaniels is the closest (68 hives; the Hegemony down to 1 colony, the League 9). Verdict over hw231 + hw232: S1 CONFIRMED on all six snapshots - the swarm takes every game (hives 68-146 vs colonies 20-38) and the human siege machine is alive again (filled 13-20 a game vs hw227's 0 / 6). Still open for the user: the marine income as the sieges' bind (facts 673 / 677 - the marine step is the built answer, its effect unread), the remaining instant pools (link upkeep, founding kits, ordnance, hive feeding), O1 bombard budget, hive drop constant. Unattended next: hw233 (B) / hw234 (A), day-0 full wars on the same jar from 17:20 (`run-seeds-6.ps1`), ~70 min a round, to see the opening under S1.

**hw233 read (2026-10-19 18:00, day-0 full wars on the S1 jar, set B): hives 84 / 4 / 4, colonies 35 / - / - - TWO GAMES NEVER LEFT THE SEEDS.** hw233a (OceanPena) is the swarm's as usual (84 hives, 80 founded, 92 waves, 1,848 feeding sends). hw233b (ZhiFarah) and hw233c (Aphelion): 4 seed hives for 3,800 days, found 0, 4 bootstrap waves and no other, the strike fund 14.6k / 39.7k of the 40k opening bar, 360 / 361 `Feeding: no hive can spare a swarm to carry N supplies to X (larder 0)` lines and 0 feeding sends; the forge seed (Socona / Strathcona) grew to size 6, the other three sat at size 2 unfed; supplies 131k in stock, fuel 123k (c: fuel 299), banked 18.5k / 39.7k FP - starving beside a full bank. hw234 (set A, running at 18:15): a (Poseidon) fed and spreading (111 sends, 11 hives at w1,556), b / c the same stall. The seeds are identical in shape (4 hives, 600 FP each, held 2.9k, want 0.7k); the difference is whether the forge seed happens to hold a launch-stock swarm small enough for the spare (hw233a: Mag Mell's 141 FP swarm fed Unhcegila in-system at line 1,205, then everything grew). Cause and fix in facts (DAY-0 REGRESSION): feeding looked for an existing spare fleet at hives the navy fit builds to their floor; now it fabricates the carrier from the bank. Build after hw234 ends; then hw235 (B) / hw236 (A) from day 0 again.

**hw234 read (2026-10-19 18:36, set A day-0): a (Poseidon) 66 hives / 38 colonies, 2,796 feeding sends, 64 founded; b (Ares) / c (Amaru) 4 seed hives, 0 feeding sends, 4 bootstrap waves, 0 founded - the day-0 regression confirmed 4 of 6.** BUILT 18:37 (jar 18:37:24): the feeding carrier fabricated from the bank, MARINES FOLLOW THE WAR FOOTING (the levy + the yard pause) and `reserveTroopSurplusMult` 1.0 (facts). hw235 (B) / hw236 (A) from day 0 at 18:37, ~70 min a round: the first read is whether b / c leave the seeds (`Feeding: X fabricated a N FP carrier`, waves past the 4 bootstrap ones), then the levy lines and the pass refusals.

**hw235 read (2026-10-19 19:24, day-0 set B on the 18:37 jar, 3,800 d, 0 exceptions): hives 42 / 97 / 124, human colonies 40 / 41 / 23 (bases 51 / 58 / 35). THE FEEDING CARRIER IS CONFIRMED: b / c founded 101 / 127 colonies (hw233 b / c 0, never left the seeds), carriers fabricated 17 / 24 / 21, one momentary 'no hive can spare or fabricate' line in all. THE LEVY OVERSHOOTS: 161 / 161 / 157 levies a game (one faction 44-48), 223k marines raised for 447k supplies in a, and the factions end with 20k-107k reserve marines each (hw233a, the same seed on the old jar: 3k-12k). Cause: the levy's want is the BASE's shortfall (ThreatPlays.payingBase notes need - pooled, and with the siege pools off pooled is the base's own marines above its floor), so it raises marines the faction already holds at home, and the stockpile counts into every core world's counter-attack (ThreatGroundFronts.colonyMarineDefense x marineCounterAttackMult). hw235a (OceanPena, hw233a 84 hives / 35 colonies -> 42 / 40): beachheads of 6.5k-12.9k troops, 15 strike landings held back + 74 waiting on the bombardment (hw233a 0 / 90), 171 First Strikes in orbit burning 42.5k supplies a month of 97k made (Away fleets 71k FP, 52k/mo; hw233a 39k FP, 19k/mo), spare -18k/mo from mid-war (hw233a +16.5k), 89 seedings held for supplies, growth 0, 10 hives destroyed by human landings. The yard pause fired 170-194 times a game on the same misread coverage. Refusals turned from marines to cannot-pay (a 2 marines / 11 cannot pay), the hammers ran (filled from muster 19 / 19 / 36, met 37 / 31 / 35, sieges 403 / 883 / 921).**

**FIX patched 2026-10-19 19:45 (`patch-levy-net.pl`, javac clean, built after hw236): the levy nets the faction's whole reserve - `ThreatFactionStock.factionMarines(f)` sums `ThreatReserves.available(m, MARINES)` over `marketsOf(f)`, `marineNeed(f)` reads the note's want, `marineCoverage(f)` = factionMarines / need (was 1 - short / need), `marineLevyWant(f)` = need - factionMarines; `ThreatCoreBuild.marineLevy` raises only that and otherwise says (quiet) 'holds X marines against its landing's want of Y - the base is short, not the faction; the convoys' job, no levy'; the levy line names 'holds X of the landing's Y'. Expected: reserves back near the want (3-12k), the core worlds landable again, a's spare positive.** hw236 (A, day 0, the overshooting jar) runs to ~20:15; then the build, hw237 (B) / hw238 (A) from the pre-opening S1 snapshots (run-siege-30, baselines hw231 110 / 116 / 146 and hw232 117 / 68 / 81) and a day-0 set B round against hw235.

**hw236 read (2026-10-19 20:08, day-0 set A on the 18:37 jar - the overshooting levy, 3,800 d, 0 exceptions): hives 115 / 106 / 82, human colonies 33 / 30 / 34 (bases 53 / 54 / 55) - THE SWARM'S 3 OF 3 (hw234: a 66 / 38, b / c never left the seeds). The carrier CONFIRMED on set A too: founded 134 / 114 / 87, carriers 10 / 43 / 30. The levy overshot here as well (134 / 151 / 136 levies, reserve marines 18k-102k a faction) but the swarm's spare stayed positive (+8.4k / +6.9k / +4.2k a month) and only a felt it (18 landings held back): the set A sectors carry more hives per human colony than OceanPena. Hammers filled from muster 28 / 22 / 17, met 41 / 47 / 26, play sieges 183 / 165 / 88, refusals marines 12 / 24 / 16 vs points 72 / 107 / 111. BUILT 20:09:43 (jar 1,167,028 bytes) the levy-net fix; hw237 (B) / hw238 (A) from the S1 pre-opening snapshots then hw239 (day-0 set B) launched 20:09:54 as one chained task (ThreatIncChain30 / WatchChain30, launch-chain-30-8.cmd; disabled after the run).**

**hw237 read (2026-10-19 20:43, LEVY-NET jar 20:09:43, set B S1 snapshots, 1,800 d, 0 exceptions): hives 96 / 97 / 112, human colonies 37 / 32 / 29 (hw231 on the same snapshots, no levy, banking 0.5: 110 / 116 / 146 vs 36 / 38 / 20) - THE SWARM'S 3 OF 3, 14-34 hives lighter than hw231. THE NETTING WORKS: levies 27 / 19 / 54 a game (hw235 161), each line's 'holds X of the landing's Y' tracks the reserve (tritachyon holds 17,045 of 20,293, luddic_church 18,922 of 20,150), reserve marines end at 4k-47k a faction (hw235 20k-107k; hw231 1.5k-41k, independent 40.8k in hw231a from banking alone) - about twice the baseline, the banking-1.0 half of the user's option 3, not the levy. The late landing wants are 20k marines (the hives the humans want are size 450-567 in all): the levy raises toward them a few hundred at a time, bounded by spendable supplies. Swarm spare positive in all (+16.8k / +4.9k / +39.0k; hw231 +0.2k / +17.3k / +22.1k), landings held back 13 / 8 / 0 (hw231 6 / 0 / 8), beachheads 2.2k-8.4k. Hammers filled from muster 19 / 13 / 35, met 45 / 18 / 46, play sieges 149 / 67 / 160; refusals marines 152 / 42 / 133 vs points 122 / 93 / 64 (a's last pass all cannot-pay, b / c marines). hw238 (A) running from 20:44, hw239 (day-0 B) after it (~21:20-22:05).**

**hw238 read (2026-10-19 21:14, LEVY-NET jar, set A S1 snapshots: PoseidonDeimos / AresDaniels / AmaruDugas, 1,800 d, 0 exceptions): hives 114 / 68 / 68, human colonies 36 / 35 / 33 (hw232, no levy, banking 0.5: 117 / 68 / 81 vs 28 / 29 / 33) - THE SWARM'S 3 OF 3, within 0-13 hives of the baseline, the humans +8 / +6 / 0 colonies. Levies 35 / 33 / 10, yards paused 36 / 44 / 14, reserve marines 3k-38k a faction (hw232 3k-29k), landings held back 0 / 3 / 0 (hw232 0 / 38 / 0), spare +28.1k / +5.8k / -0.6k a month (hw232 +42.5k / -0.1k / +10.7k). Hammers filled from muster 23 / 29 / 21, met 47 / 54 / 20, play sieges 134 / 155 / 70; refusals marines 74 / 139 / 70 vs points 43 / 47 / 42 - marines bind again at the base (the convoys' side), no longer the faction. With hw237 (B: 96 / 97 / 112 vs 110 / 116 / 146) the levy-net build is the swarm's 6 of 6 on the S1 snapshots, costing it 0-34 hives a game for the balance; hw239 (day-0 set B vs hw235 42 / 97 / 124) running from 21:14.**

**hw239 read (2026-10-19 21:58, LEVY-NET jar, day-0 set B: OceanPena / ZhiFarah / Aphelion, 3,800 d, 0 exceptions): hives 113 / 65 / 99, human colonies 35 / 35 / 32 (hw235 on the overshooting levy 42 / 97 / 124 vs 40 / 41 / 23; hw233 before the carrier 84 / 4 / 4) - THE SWARM'S 3 OF 3. OceanPena recovers (42 -> 113, above hw233a's 84): levies 8, held back 4, spare +12.5k a month, Away fleets 29 First Strikes (hw235a 171). ZhiFarah is the soft game: 65 hives, spare -2.0k a month, 80 landings waiting on the bombardment, 24 seedings held for supplies, Persean reserve 58.9k marines. Levies 8 / 29 / 21, reserve marines 8k-59k a faction (banking 1.0; hw233a 3-12k). Hammers filled from muster 20 / 34 / 17, met 36 / 43 / 45, play sieges 120 / 139 / 117; refusals marines 66 / 94 / 75 vs points 73 / 86 / 107 (a / c last pass cannot-pay). THE EVENING'S STANDING (jar 20:09:43, commits c89e64bd / 9a1ee417): the feeding carrier and the netted levy are the swarm's 9 of 9 (hw237 96 / 97 / 112, hw238 114 / 68 / 68, hw239 113 / 65 / 99) against baselines of 110 / 116 / 146, 117 / 68 / 81 and 84 / 4 / 4; the balance costs the swarm 0-34 hives a game on the snapshots. OPEN FOR THE USER: (1) banking 1.0 roughly doubles every faction's reserve (8-59k vs 3-29k) and the stockpile counts into the core worlds' defence - keep (the user's option 3) or read it against hw231/hw232; (2) marine refusals now sit at the BASE (hw238 139 of 186 in b) - the convoy side (commitment windows, convoy size), not the levy; (3) ZhiFarah's supplies spare dips negative on 65 hives with 80 strikes waiting on the bombardment (O1 bombard budget still open). Harness idle from 21:58.**

**DECISION 2026-10-20 00:20 (the user, after the hw239 read of WHY the humans lose - every colony to a Threat ground assault, 9 / 14 / 21 a game, the opening wave 4-12 at once; supplies at 1.3-3 months with spending above income; 42-61 bases founded a game, dismantled only when a strike destroyed the station): "the human response to first strike should be consolidate in terms of council strategy. And they should only start striking and founding forward bases once they exhausted internal investment options so upgrading all their colonies to max military building strength" - "go". HOME FIRST. Before it the core build ran one start a faction every 30 d (165 starts for six factions in a 3,800-d war, 11 High Commands, 15 heavy batteries, 3 star fortresses on 33 colonies) while the chain founded and the council planned daily, and the stance (ThreatFactionStance) reached CONSOLIDATE only when a faction was already losing the exchange, never gating the core build or the plays.**

**BUILT 2026-10-20 07:57 (jar 07:57:45, `patch-home-first.pl`, javac clean): `ThreatCoreBuild.homeFirstHolds(fid)` - true from a faction's mobilisation until `coreComplete` (every core colony size 3+: `militaryNext` null = its size's top of the ladder Patrol HQ / ground defences / station and the upgrades to High Command, heavy batteries, star fortress; `yardNeeded` false; nothing building), then `fid|done` for the war - never re-entered when a colony grows; `threatinc_homeFirstMaxDays` 900 ends a hold the stockpiles never pay off (logged 'hold lapsed', a hatch). While it holds: `ThreatFactionStance.set` / `evaluate` force CONSOLIDATE ('home first - N of M core colonies complete, ...'), `ThreatPlays.plan` returns before any play ('Council f: home first - no play until the core is complete'), the founding pass in ThreatFrontlines skips the faction, and `poll` runs the core build every site a pass with no 30-day throttle, an unpaid military step holding its price (`holdMilitary`). `militaryStep` now reads `militaryNext` (ground defences need a slot like any industry - started without one they failed forever). Knobs `threatinc_homeFirst` true / `threatinc_homeFirstMaxDays` 900 (settings.json). Trial hw240 (B) / hw241 (A) from the S1 snapshots launched 07:58 (run-siege-31, tasks ThreatIncSiege31 / Watch31, disabled after the run) against hw237 96 / 97 / 112 vs 37 / 32 / 29 and hw238 114 / 68 / 68 vs 36 / 35 / 33. Read: 'Home first: f holds' at mobilisation, 'core complete after N d' (how long the hold lasts), 'hold lapsed' (0 wanted), stance CONSOLIDATE lines, founding convoys 0 before the release, colonies lost in the opening wave vs kept after, hives at the end.**

**hw240 read (2026-10-20 08:32, HOME FIRST jar 07:57:45, set B S1 snapshots, 1,800 d, 0 exceptions): hives 97 / 133 / 172, human colonies 35 / 40 / 22 (hw237, levy-net: 96 / 97 / 112 vs 37 / 32 / 29) - THE SWARM'S 3 OF 3 and bigger in b / c by 36-60 hives (unpressed for 650-900 d: hw240c 106 -> 135 hives at the points hw237c had 88 -> 105). HOME FIRST FIRES AS BUILT: 7 holds a game at mobilisation, 0 founding convoys and 0 plays while held (quiet 'home first - no play' lines 37-87 a game), core starts 155 / 157 / 138 a game (hw239b 165 for the WHOLE war), holds released by 'core complete' after 259-826 d (Tri-Tachyon 662-665, Hegemony 826, Independents 650-817), the 900-d hatch took 8 of 21 factions - all but two at 6-9 of 7-10 colonies complete with the LAST build running (a star fortress or High Command) or one step unpaid; bases founded after the release 20 / 5 / 24 (hw237 50 / 31 / 53). THE HUMANS STILL LOSE THEIR WORLDS TO LANDINGS: colonies lost 16 / 11 / 34 (hw237 13 / 12 / 22), Threat landings 27 / 21 / 55 (23 / 20 / 46), NOT ONE REPELLED. A fully built world does not stop a landing: Yesod (size 6, yards + Orbital Works) fell to 2,017 troops with 440 armed marines and 380 armaments; Kazeron to 826 troops with 105 armed marines (its defences at 13% from the siege). At the moment of each landing the defenders had 100-1,900 armed marines (median ~450, arms 250-6,700 - arms are not the limit) against landings of 400-7,400 troops, while the faction held 10k-35k reserve marines - at its levy payers and banking worlds, not where the swarm lands. NPC relief convoys do carry marines to a besieged world (232 in c) but 25-460 at a time from a near same-faction world; Yesod got two arms convoys and no marines. So the humans' loss is legitimate in cause (ground assaults the defence cannot repel) but points at a design gap: marines garrison where they are raised, not where the swarm lands, and relief is sized by the donor, not the landing. hw241 (A) running from 08:32.**

**WHY A BUILT WORLD FALLS (2026-10-20 08:50, hw240c, 55 landings): marines are garrisoned where they are banked, not where the swarm lands, and relief arrives in pieces. (1) A colony's marine stock is its own banking (ThreatReserves.monthsBasis x reserveCapMonths 6, floor 0.25 of it) and a world in deficit banks 25-35 marines a month - the pressed Persean / Hegemony worlds read 'DEPOT TOO LOW' at 194-372 marines (Yesod 194, Kazeron 211, Mazalot 261, Fikenhild 329, Jangala 372, Yama 216) while the same factions held 9,326 at Ragnar Complex (the Hegemony's STAGING BASE: 'keeps its commitment to the landing (9140 marines ...)' for its own plays, three times over), 4,528 Nachiketa, 3,487 Citadel Arcadia, 5,573 Baetis (Independents), 2,315 Madeira + 1,370-2,393 at each Forward Base (Persean). (2) The swarm lands 400-7,400 troops on worlds holding 100-1,900 armed marines; a landing kills the world in 1-4 months (median 2), the First Strike holds the orbit meanwhile. (3) ThreatConvoys.planRelief fires only once the front exists and ships each donor's spare - above donorKeepFraction 0.5 of ITS basis plus a staging base's whole commitment - as its own convoy: Jangala received 19 convoys of 96-486 marines (3.5k in all) against 3,445 troops and fell at 2 months; Kazeron 10 of 51-730; Sindria 5 of 25-457 vs 4,567. One body at once held: Nachiketa 3,308 armed + a 3,008 convoy on the landing day vs 5,714 troops; Raesvelg 3,052 vs 5,587 fell at 6.5 months when its 1,201 came at month 5. hw66's lesson (relief fed in piecemeal is a drain) holds for marines. The 900-d HOME FIRST hatch beside it took 8 of 21 holds with the last build running.**

**DECISION 2026-10-20 08:50 (the user, told the above): "so if a world is under siege, for a human faction this should be highest priority to save as they have static number ... there is no stockpiling for sieges period while the home front is under attack. take care of your own back yard first before thinking about leaving". HOME UNDER ATTACK.**

**BUILT 2026-10-20 08:56 (`patch-home-attack.pl`, javac clean, jar after hw241): `ThreatGroundFronts.invadedWorlds(fid)` / `homeUnderAttack(fid)` (an own world under a Threat army, knob `threatinc_homeUnderAttack` true). While it holds: `ThreatConvoys.planLogistics` runs `planRelief` BEFORE `planFrontRuns` and skips the staging-depot loop entirely (quiet 'Home under attack: f stages nothing while X stand(s) under a Threat army'); `planRelief` draws `reliefSpare` = stock above the colony's FLOOR (the donor keep and the staging commitment are a siege's; a world under a front still gives nothing) for marines and armaments; ONE BODY OR NONE (`threatinc_reliefMarinesOnlyIfEnough` true): the donors in reach must pool the marines' whole `reliefNeed` this pass or the marines wait (quiet 'Relief convoy held: f can pool N of the M marines X needs'), the armaments sail regardless; 'Relief pooled: f N marines, A armaments in k convoy(s) to X (need was M)'. `ThreatPlays.plan` starts no play ('Council f: home under attack - no play while N own world(s) stand under a Threat army') and a pausable play is held '(home under attack)' as relief owed holds it. The player's faction is under the same rule (its colonies give down to playerReserveFloorFraction). Trial hw242 (B) / hw243 (A) from the S1 snapshots (run-siege-32) vs hw240 97 / 133 / 172 and hw241. Read: landings repelled (was 0), colonies lost (hw240 16 / 11 / 34), 'Relief pooled' sizes vs 'Relief convoy held', 'stages nothing' days, hives at the end.**

**hw241 read (2026-10-20 09:04, HOME FIRST jar 07:57:45, set A S1 snapshots, 1,800 d, 0 exceptions): hives 143 / 107 / 123, human colonies 30 / 34 / 26 (hw238, levy-net: 114 / 68 / 68 vs 36 / 35 / 33) - THE SWARM'S 3 OF 3 and 29-55 hives bigger than without the hold. Colonies lost 23 / 19 / 23 (hw238 8 / 16 / 16), landings 42 / 46 / 40 (17 / 43 / 24), hives eradicated by the humans 1 / 10 / 1 (hw238 10 / 25 / 16), bases founded 5 / 18 / 0 (32 / 49 / 43), holds lapsed at 900 d 3 / 5 / 3 of 7 (Hegemony 4 of 5, Independents 8 of 9, Persean 5-7 of 7-12 complete). HOME FIRST on both sets: the swarm wins 6 of 6 and grows 30-60 hives bigger unpressed, the humans lose MORE worlds (hw240 + hw241: 126 vs 81 on the baselines) and eradicate a tenth of the hives - the consolidation buys the swarm 650-900 quiet days and the fully built worlds still fall to landings (WHY above). Keep as the user's intent; the garrison question (HOME UNDER ATTACK) is the fix on trial, hw242 / hw243 from 09:05 on the 09:05:16 jar.**

**hw242 read (2026-10-20 09:37, HOME UNDER ATTACK jar 09:05:16, set B S1 snapshots, 1,800 d, 0 exceptions): hives 97 / 112 / 182, human colonies 37 / 33 / 10 (hw240 97 / 133 / 172 vs 35 / 40 / 22) - THE SWARM'S 3 OF 3; colonies lost 14 / 13 / 43 (16 / 11 / 34), landings 34 / 26 / 58, hives eradicated 0 / 4 / 2 (hw240c 16), human sieges sailed in c 444 vs 714, bases founded 16 / 18 / 3. THE RULE FIRES AS BUILT: staging stopped 103-121 days a game, plays refused 16-30 + 1-5 held, pooled reliefs 68 / 108 / 118 of 50-3,980 marines (39k / 66k / 77k marines sailed), holds 23 / 8 / 28 (the Diktat and the Path can never pool a body: both their donors are under landings). THE MARINES ARE NOT THE DECISION - THE ORBIT IS. Two failure modes, both legitimate: (1) THE BLOCKADE DOOR: a relief convoy to a world the swarm holds the orbit of waits 30 d off the jump-point and turns home with its marines (the user's 2026-10-17 rule) - Yama got 0 of 2,891, Chicomoztoc 0 of 4,790, Coatl 1,187 of 4,248, Kazeron 1,147 of 4,041; 214-466 convoys blockaded a game, 29-87 gave up. (2) THE ORBIT FEEDS THE ARMY: the swarm's First Strike over the world breaks its hulls into troops whenever the front is short ('broke up N FP of hulls into N troops' 36k / 52k / 52k troops a game; hw240b 33k) - Culann (Tri-Tachyon) was landed with 5,164 troops against 2,839 armed marines, took 18,504 relief marines in 19 bodies over 11 months with no blockade, and fell: the orbit fed 11,940 more troops into the army meanwhile, 19 counter-attacks cost 2,834 marines, the rest died holding the line. The human relief FLEETS that would break the orbit were refused 'no base can provision' 35 / 37 / 108 times and the coalition held 'not enough' 24 / 49 / 90 times. So pooled marines reach only worlds whose orbit is clear, and there the army is fed from orbit faster than the marines arm (20 d). c collapsed (10 colonies) because the humans stopped staging for 121 d and eradicated 2 hives instead of 16 while the swarm grew to 176 by month 24 (hw240c 135). Options for the user: (B1, recommended) the back yard rule for FLEETS too - while an own world is blockaded no siege fleet sails, the staged sieges stand down and the navy (coalition included) masses to break the orbit first; marine convoys hold at HOME, not at the jump-point, until the orbit is clear, and the 30-d give-up goes; (B2) relief convoys sail with the relief fleet as one operation (escorted through the blockade); (B3) keep the marine rule and accept the orbit as the war. Beside it: HOME FIRST + HOME UNDER ATTACK together cost the humans their sieges (0-4 hives eradicated) - the swarm grows unpressed. hw243 (A) running from 09:37 vs hw241 143 / 107 / 123.**

**THE USER 2026-10-20 09:45, on the hw242 read: "are you saying you still sent fleets on sieges while homeworlds were attacked? thats literally what i meant ... the fleets are supposed to defend homeworlds first" - the 08:56 build had read the rule as marines, staging convoys and new plays only; the NPC sieges sailed on (444-1,285 a game) and the relief fleet kept its one-nearest-base, only-if-enough gate while the swarm held the orbits. My misreading, not a test of the rule.**

**BUILT 2026-10-20 09:51 (`patch-home-attack-fleets.pl`, javac clean, jar after hw243) - HOME UNDER ATTACK FOR THE FLEETS, under the same knob: (1) no siege sails - both NPC siege gates in IncursionManager skip a faction with an own world under a Threat army (before `siegeAllowed`); (2) the running sieges come home - `IncursionManager.recallSiegesOf(fid, why)` aborts every live ThreatPurgeFGI of the faction (failed-but-not-defeated, hulls and cargo refund on return as any recalled siege; notice 'Siege Recalled', log 'Home under attack: f recalls its siege of X'), called each relief pass from `ThreatFleetOrders.planRelief`; a council play under way stands down (`ThreatPlays.advanceOne`: standDownForces + end 'home under attack - its forces come home'; one not yet under way stays held); (3) the relief masses - `ThreatCoalition.jointSenders` adds EVERY base of the owner that can provision a relief (was one), nearest first, beside the partners, and when no base of its own can provision one `planRelief` goes to the partners alone (`jointRelief` with no owner base; was 'cannot relieve - no base can provision it', 35-108 a game); the enough gate stays, measured over all of them; (4) the marines wait at HOME while the swarm holds the orbit (`ThreatConvoys.planRelief` skips a blockaded world, quiet 'Relief convoy waits at home: f cannot run N marines into X while the Threat holds its orbit - the fleets must clear it first') and a relief convoy already at the door of an invaded own world never gives up (`holdsOff`: the 30-d give-up is every other convoy's; if the world fell while it waited it turns home). Trial hw244 (B) / hw245 (A) from the S1 snapshots (run-siege-33) vs hw242 97 / 112 / 182 and hw243. Read: 'recalls its siege' and 'Siege Recalled' counts, relief sent vs 'not enough, holds', orbits broken (blockade lifted) and convoys run in, colonies lost (hw242 14 / 13 / 43), landings repelled, hives at the end.**

**hw243 read (2026-10-20 10:12, HOME UNDER ATTACK marine-only jar 09:05:16, set A S1 snapshots, 1,800 d, 0 exceptions): hives 116 / 115 / 123, human colonies 36 / 25 / 37 (hw241 143 / 107 / 123 vs 30 / 34 / 26) - THE SWARM'S 3 OF 3; colonies lost 13 / 26 / 13 (23 / 19 / 23), landings 33 / 55 / 29, hives eradicated 0 / 30 / 12 (1 / 10 / 1), founded 15 / 17 / 14; pooled reliefs 96 / 121 / 83 with 20 / 33 / 8 held, staging stopped 103-127 d, plays refused 18-40; convoys blockaded 412 / 311 / 171 (gave up 31 / 52 / 32), the orbit broke 40k / 40k / 27k troops into the armies, relief fleets refused 'no base can provision' 50 / 74 / 22 and the coalition held 57 / 55 / 32 times - the same two orbit failures as hw242. Marine-only HOME UNDER ATTACK over both sets: hives 97 / 112 / 182 + 116 / 115 / 123 vs the HOME FIRST baselines 97 / 133 / 172 + 143 / 107 / 123, colonies 37 / 33 / 10 + 36 / 25 / 37 vs 35 / 40 / 22 + 30 / 34 / 26 - a wash, the orbit decides. FLEETS jar 10:12:56 built after it; hw244 (B) / hw245 (A) from 10:13 (run-siege-33, tasks ThreatIncSiege33 / Watch33 disabled after the run).**

**hw244 read (2026-10-20 10:46, HOME UNDER ATTACK FLEETS jar 10:12:56, set B S1 snapshots, 1,800 d, 0 exceptions): hives 127 / 86 / 171, human colonies 32 / 40 / 16 (hw242 97 / 112 / 182 vs 37 / 33 / 10) - THE SWARM'S 3 OF 3, colonies lost 18 / 7 / 40 (14 / 13 / 43), hives eradicated 1 / 5 / 1, founded 22 / 1 / 16. The rule FIRES: sieges recalled 8 / 3 / 11, plays stood down 10 / 4 / 14, partners' relief where no own base could provision 139 / 11 / 151 (was refused 35-108), convoys wait at home 62 / 20 / 106 and gave up 3 / 7 / 6 (29 / 35 / 87), troops broken from orbit 29k / 27k / 49k (36k / 52k / 52k); sieges still sailed 592 / 568 / 660 (the other factions' - the gate is per faction). But THE ORBIT STILL DECIDES, and WHY is now read (hw244a): the coalition's 'fieldable' is a PAPER FIGURE - 193 joint reliefs promised 704k FP over the game and built 131k (161 of 193 under half: 'fieldable 1405: independent 10 FP from Nortia', 'fieldable 5134: tritachyon 29 FP from Culann'), the relief fleets sailed at a median 181 FP (p90 1,423) against swarms over the invaded worlds of median 3,508 FP (max 12,511), 14-50 fleets a world (Mairaath 50 fleets 10,124 FP in all, Kazeron 19 / 19,375, Olinadu 32 / 13,276 - all fell), relief fleets never fought (0 engagements logged). The humans are HULL-RICH and SUPPLY-POOR: Persean League 17,461 FP of hulls FREE while its bases drew 'Order draw at Culann: 1 fuel, 1 supplies ... 6 FP of 1 asked' - payableFP is bound by the base's fuel and supplies above its floor (Persean 25k supplies over 15 markets, Hegemony 78k), the hulls never the bind. hw66's lesson a fourth time: relief fed in piecemeal is a drain, and a gate on an estimate (reliefEnough / jointEnough) lets the piecemeal through.**

**BUILT 2026-10-20 11:05 (`patch-relief-one-body.pl`, javac clean with the LunaLib bridge off the check classpath, jar after hw245): ONE BODY OR NONE for relief fleets, the marines' rule - `ThreatFleetOrders.sendRelief` is now `buildRelief` (the build loop, fleets provisioned at the base, unsailed) + `sailRelief` (the orders and the ledger) and stands a build short of the owed points down (`standDownUnsailed`: `ThreatSoftening.refundShort` the voyage, `ThreatReturns.settle(fleet, base, false)` the hold and the hull ledger, despawn; 'Relief held at B: f built N FP of the M owed over X - not enough, the hulls stay home'), then `planRelief` tries the coalition; `ThreatCoalition.jointRelief` BUILDS every sender's fleets first and sails them only when the built sum covers the owed, else stands them all down ('Coalition relief held: built N FP of the M owed over X (owner; army A, fieldable F on paper): f got of can FP from B, ... - not enough, the hulls stay home' - the per-sender promised / built figures name where the paper figure comes from). Trial hw246 (B) / hw247 (A) from the S1 snapshots (run-siege-34) vs hw244 / hw245. Read: 'Coalition relief held: built' vs 'Coalition relief:' sails, the promised / built gap per sender, relief fleet sizes (median 181 in hw244a), troops broken from orbit, colonies lost vs 18 / 7 / 40. OPEN FOR THE USER: the humans' bind is SUPPLIES AT THE BASES, not hulls (17k free) - a strategic question (where the supplies go; the staging-depot skip under HOME UNDER ATTACK also stops supplies moving between depots; O1 bombard budget), and whether a relief that can never be provisioned whole should mass supplies first (convoys to the relief base) - options, not knobs.**

**hw245 read (2026-10-20 11:17, HOME UNDER ATTACK FLEETS jar 10:12:56, set A S1 snapshots, 1,800 d, 0 exceptions): hives 133 / 104 / 109, human colonies 36 / 29 / 37 (hw243 116 / 115 / 123 vs 36 / 25 / 37) - THE SWARM'S 3 OF 3, colonies lost 15 / 17 / 14 (13 / 26 / 13), eradicated 2 / 7 / 3, founded 10 / 11 / 1; recalls 0 / 11 / 5, plays stood down 4 / 13 / 8, partners' relief 31 / 68 / 29, waits at home 48 / 69 / 44, gave up 4 / 2 / 4, troops broken from orbit 31k / 42k / 29k (40k / 40k / 27k). The fleet half over both sets: hives 127 / 86 / 171 + 133 / 104 / 109 vs the marine-only 97 / 112 / 182 + 116 / 115 / 123, colonies lost 18 / 7 / 40 + 15 / 17 / 14 vs 14 / 13 / 43 + 13 / 26 / 13 - a wash, for the reason hw244a gave (relief a paper figure, bases dry).**

**DECISION 2026-10-20 11:10 (the user, told the hw244a read): "i dont know why the economy is so hard to get right. its just not enough hulls? build hull producers. not enough marines -> ... not enough supplies -> .... understand? too many hulls? recycle and rebuild something else. not fucking rocket science" - "dont the threat literally already do this?" It does (ThreatFuel answers the shortest input, convertSurplus tears a surplus plant down for the short stock, recycleForUpkeep scraps fleets the bank cannot keep, the navy fits what the supplies keep). The humans had the same shape with two holes: (1) fuel and supplies shortage read only what WAS drawn (ThreatFactionStock.noteDemand) while hulls and marines noted every refusal (noteHullShort / noteMarineShort) - a relief provisioned at 1 FP registered 1 FP, so the Persean League with 17,461 FP of free hulls and dry bases never read short and answerShortage fired 0 times in hw244a; (2) the surplus half (surplusProducer / mayConvert) had no human caller, and idle hulls were never recycled while their standing upkeep ate the supplies. WAR WANTS.**

**BUILT 2026-10-20 11:15 (`patch-war-wants.pl` 1-3, javac clean, jar 11:17:00 with ONE BODY OR NONE): WAR WANTS - `ThreatFactionStock.noteShort(f, c, amount)` / `shortWant` / `wantPerMonth` note a fuel or supplies want the war refused (largest in 30 d) at three sites - a sortie the base could not provision (`ThreatFleetOrders.provisionTaskForce` 'Order held'), a relief built short (`noteReliefShort`: the short points priced by `sortieWants` less the base's available, from `sendRelief` and `ThreatCoalition.jointRelief`), a siege the pools could not price (`IncursionManager.siegeCanPay`, fuel and supplies per point); `runsDry` / `months` fold the want into the demand and `surplus` is false while one stands, so `shortest` and `answerShortage` see it. THE CONVERSION `ThreatCoreBuild.convertStep` (the swarm's convertSurplus for the humans, knob `threatinc_convertSurplusHuman`): shortest = supplies or hulls, no core colony with a slot for their producer -> a Fuel Production the fuel surplus spares (`surplusProducer`, no special item / AI core, no front) on the largest colony that can import a yard's inputs is torn down and Heavy Industry started or its price held; one a faction a 30 d (`mayConvert`); never a yard. THE RECYCLING `ThreatHulls.scrapIdle` (the swarm's recycleForUpkeep, knob `threatinc_scrapIdleHulls`): while a supplies want stands, built hulls at home beyond `suppliesKeepFP` are scrapped over a month, their deposit (expeditionSuppliesPerPoint a point x 0.8) banked at the hull port ('Hulls: f scraps N FP of idle hulls for S supplies'). And the HOME UNDER ATTACK staging skip now skips TROOPS only (`ThreatConvoys.planLogistics` provisionsOnly): fuel and supplies still run to the bases the relief is built at - hw244a's bases were dry while the loop stood skipped. Knob `threatinc_warWants`. Trial hw246 (B) / hw247 (A) from the S1 snapshots (run-siege-34, jar 11:17:00, BOTH changes) vs hw244 / hw245. Read: 'Core build: .* answers supplies', 'converts its Fuel Production', 'Hulls: .* scraps', 'Coalition relief held: built' vs 'Coalition relief:', relief fleet sizes, troops broken from orbit, colonies lost.**

**hw246 EARLY READ + FIX (2026-10-20 11:30-11:40, 12 game-months in): the one-body rule sails whole reliefs ('Coalition relief: 2198 FP to invaded Athulf'; 29 / 1 / 6 sailed, 383 / 111 / 510 held, 19 / - / 6 of the holds at 90%+ of the owed), scrapIdle runs (Independents 4,510 / 3,236 FP scrapped at ~1 supply a point), answerShortage still 0 (every core-build hold is a HOME FIRST step or a yard at 4,500-8,400 supplies; a faction banks ~17k supplies a month against the swarm's 90k), 0 exceptions. THE PAPER FIGURE NAMED: 'hegemony 1429 of 1373 FP from Chicomoztoc, hegemony 0 of 1373 FP from Coatl, 0 of 1341 from Ancyra ...' - `ThreatHulls.cap` caps every base at the FACTION's free hulls, so each base of one faction promised the same pool (fieldable 12,221 on 1,373 free). FIXED (`patch-hull-cap.pl`, javac clean, for the hw248 jar): `ThreatCoalition.capHulls` counts a faction's free hulls once across its senders; `noteReliefShort` notes a hull want above the free pool (`noteHullShort`) and `hullsShort` reads it, so a relief short of hulls is a yard want.**

**hw246 read (2026-10-20 11:50, ONE BODY OR NONE + WAR WANTS jar 11:17:00, set B S1 snapshots, 1,800 d, 0 exceptions): hives 92 / 108 / 178, human colonies 37 / 27 / 13 (hw244 127 / 86 / 171 vs 32 / 40 / 16) - THE SWARM'S 3 OF 3, colonies lost 11 / 19 / 44 (18 / 7 / 40), eradicated 0 / 0 / 0, founded 42 / 23 / 3: a better for the humans, b and c worse - over the set a wash again. The one-body rule HOLDS far more than it sails: coalition reliefs held 389 / 518 / 626 (447k / 570k / 574k FP built of 931k / 1,436k / 1,384k owed) and sailed 39 / 65 / 20 (median 552 / 391 / 226 FP a fleet), own-base reliefs held 11 / 40 / 0 and sailed 45 / 86 / 14, 19 / 11 / 9 of the holds at 90%+ of the owed; sorties 'Order held' 47 / 22 / 235. WAR WANTS: answerShortage fired 0 / 1 / 0, convertStep 0 / 0 / 0 (no fuel plant the surplus spares, or a slot is free and the step is held on supplies), scrapIdle 75,651 / 23,339 / 14,856 FP scrapped at ~1 supply a point (the saved upkeep is the real effect). Troops broken from orbit 22.6k / 38.4k / 37.2k (29k / 27k / 49k). Every core-build hold is a HOME FIRST step or a yard waiting on 4,500-8,400 supplies: the human factions bank ~17k supplies a month against the swarm's ~90k, so the bind is supplies INCOME, not where the supplies go. Hull cap once a faction (53222bb0, source only) goes into the jar after hw247 for round 35 (hw248 B / hw249 A).**

**hw247 read (2026-10-20 12:35, ONE BODY OR NONE + WAR WANTS jar 11:17:00, set A S1 snapshots, 1,800 d, 0 exceptions): hives 101 / 94 / 96, human colonies 36 / 25 / 33 (hw245 133 / 104 / 109 vs 36 / 29 / 37) - THE SWARM'S 3 OF 3, colonies lost 15 / 28 / 21 (15 / 17 / 14), hives eradicated 0 / 3 / 0, founded 91 / 93 / 89; the swarm 15-39 hives lighter than hw245 on every game and the humans lose 18 more worlds over the set - on set A the build costs both sides, a wash again (set B hw246 likewise). The one-body rule still holds far more than it sails: coalition reliefs held 753 / 357 / 601 (895k / 488k / 565k FP built of 2,107k / 933k / 1,492k owed) and sailed 37 / 58 / 41 (median 753 / 362 / 832 FP a fleet, up from hw246's 552 / 391 / 226), own-base reliefs held 16 / 10 / 38 and sailed 45 / 63 / 60, 22 / 10 / 34 of the holds at 90%+ of the owed; sorties 'Order held' 565 / 153 / 18. WAR WANTS: answerShortage fired 2 / 0 / 0, convertStep 0 / 0 / 0, scrapIdle 28,132 / 37,576 / 31,180 FP scrapped. Troops broken from orbit 28.9k / 40.5k / 23.1k (hw245 30.7k / 42.2k / 28.6k). Round 35 (hw248 B / hw249 A) running from 12:21 on the 12:21:27 jar = hull cap once a faction (53222bb0); the session was signed out at 12:03 and resumed 12:06 - the round-34 and round-35 watchers had been left on hw244/245 (the round-35 one fixed before launch), nothing else lost.**

**hw248 read (2026-10-20 12:55, HULL CAP ONCE A FACTION jar 12:21:27 on one body + war wants, set B S1 snapshots, 1,800 d, 0 exceptions): hives 75 / 97 / 159, human colonies 37 / 34 / 13 (hw246 92 / 108 / 178 vs 37 / 27 / 13) - THE SWARM'S 3 OF 3, colonies lost 16 / 11 / 41 (11 / 19 / 44), hives eradicated 3 / 2 / 0, founded 75 / 96 / 152: the swarm 11-19 hives lighter on every game, b 7 worlds better for the humans, a and c level. THE PAPER FIGURE IS GONE: coalition reliefs built short 39 / 88 / 142 (99k / 159k / 272k FP built of 144k / 244k / 415k owed) against hw246's 389 / 518 / 626, and every promise is now met or exceeded (e.g. 'independent 507 of 478 FP from Ailmar'); 56 / 53 / 149 further plans held honestly at 'can field 0 FP'. Sailed 29 / 34 / 32 (39 / 65 / 20) at a median 1,380 / 854 / 632 FP a fleet (552 / 391 / 226) - fewer, whole reliefs. Own-base reliefs held 14 / 8 / 15, sailed 63 / 31 / 35; sorties 'Order held' 14 / 48 / 80; answerShortage 2 / 1 / 0, convertStep 0, scrapIdle 102,985 / 84,857 / 18,643 FP (the hull want above the free pool now feeds the yards, and the idle surplus is recycled harder); troops broken from orbit 23.3k / 14.2k / 36.1k (22.6k / 38.4k / 37.2k). THE REMAINING HOLDS ARE A GATE MISMATCH, not hulls: 35 / 64 / 119 of the built-short holds show fieldable-on-paper BELOW the owed points ('owed 1,636, army 1,091, fieldable 1,119') - ThreatCoalition.jointRelief plans the coalition against reliefNeed (the swarm's points over the colony, 1x) but one body or none sails only against reliefShort (reliefGoal = swarm x npcSiegeOrbitMargin, less the guards there), so a coalition fielding between 1x and the margin plans, builds and stands down every pass. For the user: plan on the owed points (recommended - no futile builds), or sail on the 1x need. hw249 (A) running from 12:54.**

**hw249 read (2026-10-20 14:18, HULL CAP ONCE A FACTION jar 12:21:27, set A S1 snapshots, 1,800 d, 0 exceptions): hives 134 / 106 / 97, human colonies 33 / 33 / 30 (hw247 101 / 94 / 96 vs 36 / 25 / 33) - THE SWARM'S 3 OF 3, colonies lost 17 / 20 / 22 (15 / 28 / 21), hives eradicated 1 / 3 / 1, founded 128 / 102 / 95: b 8 worlds better for the humans, a and c a little worse - over both sets the cap is a wash on the board and a fix in the ledger. Coalition reliefs built short 90 / 65 / 169 (196k / 110k / 273k FP of 287k / 159k / 406k owed; hw247 753 / 357 / 601), of which 65 / 51 / 149 are the GATE MISMATCH (fieldable on paper below the owed points); 75 / 70 / 82 held at 'can field 0'; sailed 36 / 29 / 21 at a median 1,075 / 1,013 / 433 FP (753 / 362 / 832). Own-base reliefs held 18 / 8 / 10, sailed 46 / 34 / 35; 'Order held' 57 / 47 / 77; answerShortage 3 / 0 / 0, convertStep 0, scrapIdle 78,090 / 78,399 / 40,042 FP; troops broken from orbit 23.4k / 27.8k / 23.7k. Sieges spawned 7 / 50 / 15, recalled by home under attack 6 / 0 / 1; HOME FIRST holds lapsed at 900 d 2 / 4 / 1.**

**THE USER 2026-10-20 13:10, on the hw248 read + the striking comparison (hw237 / hw238 humans striking from day one: 87 worlds lost, 65 hives eradicated over both sets; hw247 / hw248 with HOME FIRST + HOME UNDER ATTACK: 132 lost, 8 eradicated; hw248b launched 19 sieges and recalled 17; the big factions held 900 d by the hatch in every game): 'you dont have to block sieges while structures are being built, just no point going on a siege when choc is being razed right. its not dependent on structures being build its dependent on worlds under attack ... only recall sieges that have only just sailed. if there are 30% or more to their destination they should commit as offence is still a form of defence and time wasted is a net loss'. BUILT 14:18:51 (scratchpad/patch-siege-commit.pl, javac clean, symbols regenerated): HOME FIRST OFF (threatinc_homeFirst false - the structure gate is gone, HOME UNDER ATTACK is the only offence gate: ThreatPlays 235, IncursionManager 1692 / 2198) and SIEGES COMMIT (IncursionManager.siegeProgress: the lead fleet's hyperspace position between the base and the target system, 1 once in the system; recallSiegesOf skips a siege at threatinc_recallSiegeMaxProgress 0.3 or more, logged quietly 'commits its siege of X - N% of the way'). Trial hw250 (B) / hw251 (A) launched 14:19 as ThreatIncSiege36 / Watch36 (run-siege-36) vs hw248 / hw249. Signals: 'Home first' lines 0, sieges spawned up, 'commits its siege' vs 'recalls its siege', eradications back toward hw237's 5 / 3 / 6, worlds lost not worse. OPEN for the user: the coalition plan gate (jointRelief plans on reliefNeed 1x, one body sails on reliefShort = the margin) - 65 / 51 / 149 futile builds a game on hw249; recommended: plan on the owed points.**

**hw250 read (2026-10-20 14:55, SIEGES COMMIT + HOME FIRST OFF jar 14:18:51, set B S1 snapshots, 1,800 d, 0 exceptions): hives 124 / 98 / 110, human colonies 34 / 33 / 31 (hw248 75 / 97 / 159 vs 37 / 34 / 13; striking hw237 96 / 97 / 112 vs 37 / 32 / 29) - THE SWARM'S 3 OF 3 still, colonies lost 15 / 14 / 21 (16 / 11 / 41), hives eradicated 3 / 2 / 4 (3 / 2 / 0), founded 121 / 95 / 104. AphelionDysnomia (c) is the story: 31 worlds held against 13 with HOME FIRST and 29 striking - the humans' offence back on from day one keeps the swarm at 110 hives where the hold let it reach 159; a pays for it (124 hives vs 75, 3 worlds fewer). 'Home first' lines 0. SIEGES SAILED 88 / 54 / 135 (hw248 107 / 67 / 19; hw237 149 / 67 / 160 - the Siege ledger line of the hw248 read is NOT one a siege; the play launch line 'HAMMER: siege of N FP sails from' is), reached the hive 74 / 39 / 115, landed 4 / 3 / 4 (hw237 10 / 8 / 30), beaten in orbit 58 / 33 / 60, called off 49 / 22 / 98 - the sieges that sail lose the orbit to the swarm's converging hunts, and that is where the eradications went, not the recall: recalls 2 / 3 / 13, commits 1 / 0 / 0 (nearly every recall is an unspawned or just-sailed siege - the recall log now carries the progress, source only). HOME UNDER ATTACK's no-play refusal 98 / 55 / 81 a game (hw248a 5 - HOME FIRST used to pre-empt it): the gate on NEW sieges while an own world is under a swarm army is now the only brake on the offence, as the user chose. Coalition built short 144 / 60 / 119, sailed 31 / 7 / 25; own-base held 8 / 4 / 8, sailed 31 / 15 / 30; scrapIdle 25k / 59k / 40k FP; troops broken from orbit 11.2k / 20.7k / 11.3k (22.6k / 14.2k / 36.1k). hw251 (A) running from 14:55.**

**hw251 read (2026-10-20 15:26, SIEGES COMMIT + HOME FIRST OFF jar 14:18:51, set A S1 snapshots, 1,800 d, 0 exceptions): hives 120 / 90 / 88, human colonies 30 / 31 / 33 (hw249 134 / 106 / 97 vs 33 / 33 / 30; striking hw238 114 / 68 / 68 vs 36 / 35 / 33) - THE SWARM'S 3 OF 3, colonies lost 19 / 18 / 11 (17 / 20 / 22), hives eradicated 1 / 2 / 9 (1 / 3 / 1; striking 10 / 25 / 16), founded 115 / 90 / 85. Sieges sailed 98 / 181 / 68 (hw249 74 / 73 / 51; hw238 134 / 155 / 70), reached 76 / 145 / 54, landed 4 / 4 / 10, beaten 52 / 73 / 37, called off 49 / 103 / 28; recalls 8 / 8 / 5, commits 1 / 1 / 0; HUA no-play 76 / 90 / 46. Over both sets the build is the swarm's 6 of 6 with the humans holding 192 worlds (hw248 / hw249: 180; striking hw237 / hw238: 202) and losing 98 (116; 87), eradicating 21 (9; 65): the offence is back to the striking rounds' siege count on four of six games, and still loses the orbit - landings 4-10 a game against the swarm's converging hunts (beaten 33-73, called off 22-103). AmaruDugas (c) eradicated 9 on 10 landings. Coalition built short 120 / 196 / 94, sailed 17 / 28 / 10; own-base held 11 / 11 / 51, sailed 21 / 32 / 22; scrapIdle 34k / 17k / 35k FP; troops broken from orbit 46.5k / 18.3k / 11.3k. HARNESS IDLE 15:26; jar 15:26:29 = the recall log with progress (no behaviour change). OPEN for the user: (1) the coalition plan gate (plan on owed); (2) the orbit over a sieged hive - the swarm's hunts beat 33-73 sieges a game, the human offence's bind now that it sails.**

**THE USER 2026-10-20 15:35 ('so basically after all is said and done striking still wins?' - yes: six-game sums worlds held / lost / hives eradicated / swarm hives: striking hw237 / hw238 202 / 87 / 65 / 555, HOME FIRST + under attack hw248 / hw249 180 / 116 / 9 / 775, sieges commit + homeFirst off hw250 / hw251 192 / 98 / 21 / 630; the worlds are lost from orbit and the relief the home rules bring back never breaks it, while the sieges given up were what thinned the swarm). 'yes try that' to the clean comparison: HOME UNDER ATTACK OFF (threatinc_homeUnderAttack false in settings.json, 15:35; homeFirst already off) on the current build - hull cap + war wants + one body + sieges commit, no home gates - vs hw237 (B) / hw238 (A) on the same snapshots. Jar 16:04:53 (settings are read from data/config, the rebuild was only the symbols); hw252 (B) / hw253 (A) launched 16:05 as ThreatIncSiege37 / Watch37 (run-siege-37). If it matches ~202 / 87 / 65 the home gates go and the hull cap stays (a bug fix); if not, the gap is in today's other changes. Then open: the orbit over a sieged hive, the coalition plan gate.**

**hw252 read (2026-10-20 16:38, HOME UNDER ATTACK OFF jar 16:04:53 - hull cap + war wants + one body + sieges commit, no home gates - set B S1 snapshots, 1,800 d, 0 exceptions): hives 56 / 58 / 117, human colonies 34 / 35 / 30 (striking hw237 96 / 97 / 112 vs 37 / 32 / 29; hw250 124 / 98 / 110 vs 34 / 33 / 31) - the swarm's 3 of 3 on count but its smallest set ever: colonies lost 17 / 12 / 17 (13 / 12 / 22), hives eradicated 8 / 21 / 0 (5 / 3 / 6), founded 56 / 57 / 113. Sieges sailed 123 / 107 / 47 (hw237 149 / 67 / 160), reached 106 / 94 / 47, landed 10 / 26 / 0, beaten 54 / 46 / 36, called off 62 / 38 / 23; recalls 0, 'home under attack' lines 0. So with no home gate at all the humans match or beat the striking rounds on a and b and hold c level - the home rules were the whole regression; today's other changes (hull cap, war wants, one body, sieges commit) are at worst neutral and ZhiFarah (b) killed 21 hives on 26 landings. Coalition built short 236 / 23 / 97, sailed 16 / 12 / 22; own-base held 13 / 2 / 14, sailed 20 / 15 / 31; scrapIdle 32k / 69k / 144k FP; troops broken from orbit 30.8k / 18.6k / 12.6k. hw253 (A) running from 16:37.**

**hw253 read (2026-10-20 17:06, HOME UNDER ATTACK OFF jar 16:04:53, set A S1 snapshots, 1,800 d, 0 exceptions): hives 99 / 91 / 82, human colonies 26 / 30 / 33 (striking hw238 114 / 68 / 68 vs 36 / 35 / 33; hw251 120 / 90 / 88 vs 30 / 31 / 33) - the swarm's 3 of 3, colonies lost 22 / 22 / 16 (8 / 16 / 16), hives eradicated 2 / 6 / 1 (10 / 25 / 16), founded 96 / 88 / 79; sieges sailed 59 / 108 / 61 (hw238 134 / 155 / 70), reached 43 / 64 / 51, landed 2 / 7 / 4, beaten 26 / 33 / 34, called off 42 / 99 / 35; recalls 0. ROUND 37 VERDICT (hw252 + hw253, no home gates, six games): humans hold 188 worlds (striking hw237 / hw238 202; home-gated hw248 / hw249 180; sieges commit hw250 / hw251 192), lose 106 (87; 116; 98), eradicate 38 (65; 9; 21), swarm hives 503 (555; 775; 630). Set B beats striking (56 / 58 / 117 hives, 21 kills on ZhiFarah), set A falls short of it (hw238b's 25 kills on 155 sieges not repeated - sieges sailed 59-108 vs 134-155). So the home gates were the regression and removing them returns most of the ground; the rest of the gap to the 2026-10-19 build is in sieges sailed on set A (ONE BODY / war wants / hull cap leave the yards and bases poorer in hulls for sieges - the supplies scrapped 23-144k FP a game are hulls the sieges would have sailed). Coalition built short 59 / 117 / 40, sailed 17 / 18 / 0; own-base held 3 / 18 / 2, sailed 33 / 32 / 4; scrapIdle 39k / 30k / 23k FP; troops broken from orbit 32.5k / 17.3k / 13.6k. HARNESS IDLE 17:06. For the user: keep the home gates off (recommended - the data), and whether scrapIdle (recycling idle hulls into supplies while a supplies want stands) is eating the siege hulls - the next clean trial is scrapIdle off on the same snapshots.**

**hw254 read (2026-10-20 19:08, VARIANCE CHECK - set A on the 2026-10-19 levy-net jar 9a1ee417, rebuilt 18:36:00, 1,800 d, 0 exceptions): hives 112 / 65 / 49, human colonies 37 / 36 / 29 (hw238 same jar 114 / 68 / 68 vs 36 / 35 / 33; today's gate-less hw253 99 / 91 / 82 vs 26 / 30 / 33), colonies lost 9 / 15 / 12 (hw238 8 / 16 / 16; hw253 22 / 22 / 16), hives eradicated 12 / 32 / 17 (10 / 25 / 16; 2 / 6 / 1), sieges sailed 158 / 144 / 79 (134 / 155 / 70; 59 / 108 / 61), landed 17 / 36 / 27 (hw253 2 / 7 / 4), own-base reliefs held 0 and sailed 159 / 133 / 108 (hw253 held 3 / 18 / 2, sailed 33 / 32 / 4). hw238 REPEATS - set A is not noise: the 10-19 build sails twice the sieges, lands 5x, kills 5x and holds 13 more worlds than today's build with the home gates off. So today's NON-GATE changes cost the humans' offence: in the jar beyond the gates are ONE BODY OR NONE for relief fleets (no knob; reliefs sailed 400 vs 69 over the set, each held build provisioned and refunded), the hull cap (no knob), WAR WANTS (knobs: noteShort / convertSurplusHuman / scrapIdleHulls - 23-144k FP of hulls scrapped a game), reliefMarinesOnlyIfEnough (knob, 08:56), and the HUA fleets build's coalition senders (behind the knob or not - unverified). Working tree restored to HEAD and the jar rebuilt (19:09). NEXT (the user's call, recommended): bisect in two rounds on set A - (1) today's jar with the four knobs off; (2) if that does not restore hw254, revert ONE BODY OR NONE (sendRelief sails what it builds) and the hull cap by code.**

**hw255 read (2026-10-20 19:43, BISECT round 39 - today's jar, home gates off AND warWants / convertSurplusHuman / scrapIdleHulls / reliefMarinesOnlyIfEnough off, set A, 1,800 d, 0 exceptions): hives 130 / 68 / 75, human colonies 45 / 29 / 28 (hw254 10-19 jar 112 / 65 / 49 vs 37 / 36 / 29; hw253 today gates off 99 / 91 / 82 vs 26 / 30 / 33), colonies lost 4 / 19 / 26 (9 / 15 / 12; 22 / 22 / 16), hives eradicated 10 / 17 / 9 (12 / 32 / 17; 2 / 6 / 1), sieges sailed 193 / 191 / 110 (158 / 144 / 79; 59 / 108 / 61), landed 19 / 27 / 17 (17 / 36 / 27; 2 / 7 / 4), scrapped 0. THE FOUR KNOBS WERE MOST OF IT: with them off the offence is back at or above the 10-19 build (sieges 494 vs 381, worlds held 102 vs 102, kills 36 vs 61, lost 49 vs 36); PoseidonDeimos (a) its best ever at 45 worlds and 4 lost. What is still short of hw254 is the relief: own-base reliefs held 9 / 1 / 8 and sailed 13 / 28 / 34 against hw254's 159 / 133 / 108 (no stand-down on the 10-19 jar), coalition built short 40 / 121 / 76 - ONE BODY OR NONE, which b and c pay for in worlds (19 / 26 lost). Round 40 (hw256, set A, launched 19:43 as ThreatIncSiege40 / Watch40): the same settings plus threatinc_reliefOneBody OFF (reliefs sail what they build; the hull cap stays), jar 19:43:30 with the two bisect knobs (9a2854dd). If hw256 matches hw254 the day's keepers are the hull cap and the sieges-commit code, and the rest (home gates, war wants' three, reliefMarinesOnlyIfEnough, one body) stays off.**

**hw256 read (2026-10-20 20:16, BISECT round 40 - round 39's settings plus threatinc_reliefOneBody OFF, jar 19:43:30, set A, 1,800 d, 0 exceptions): hives 127 / 39 / 66, human colonies 26 / 36 / 35 (hw254 10-19 jar 112 / 65 / 49 vs 37 / 36 / 29; hw255 130 / 68 / 75 vs 45 / 29 / 28), colonies lost 17 / 13 / 10 (9 / 15 / 12), hives eradicated 6 / 25 / 12 (12 / 32 / 17), sieges sailed 104 / 172 / 83, landed 7 / 36 / 26, own-base reliefs held 0 and sailed 121 / 56 / 97 (hw254 159 / 133 / 108; hw255 13 / 28 / 34), coalition built short 0, sailed 28 / 20 / 29. THE BISECT CLOSES: with one body off the reliefs sail as on the 10-19 jar and set A is back within variance of hw254 (worlds held 97 vs 102, lost 40 vs 36, kills 43 vs 61, swarm 232 vs 226 hives; b 39 hives / 25 kills and c 35 worlds / 10 lost beat hw254, a's 26 worlds is PoseidonDeimos variance - 45 in hw255, 37 in hw254). The watcher's FAIL on hw256b was the 'fall' signal: the swarm at 39 hives, 80% under its peak 55 - AresDaniels contested, the first time today a game leaned human. VERDICT on 2026-10-20's builds: the HOME gates (homeFirst, homeUnderAttack), WAR WANTS' three (warWants, convertSurplusHuman, scrapIdleHulls), reliefMarinesOnlyIfEnough and reliefOneBody each cost the humans' offence or relief and stay OFF; the keepers are the HULL CAP (a ledger bug) and the sieges-commit code (inert without the gate). Confirmation round 41 (hw257, set B, launched 20:17 as ThreatIncSiege41 / Watch41) on the same config vs hw237 (96 / 97 / 112, 37 / 32 / 29, kills 5 / 3 / 6) and hw252 (56 / 58 / 117, 34 / 35 / 30, kills 8 / 21 / 0).**

**WHEN THE WORLDS FALL (2026-10-20 20:35, the user: 'what sent me down the road initially was you saying they were losing due to the initial strike being so devastating, which is why i thought consolidate'): worlds fallen by month after the opening strike, three games a row - striking hw237 0 / 5 / 24 / 5 / 13 (months 0-6 / 7-12 / 13-24 / 25-36 / 37-60), hw254 0 / 9 / 14 / 5 / 8, bisected hw256 0 / 15 / 10 / 5 / 10, HOME FIRST hw248 0 / 11 / 18 / 24 / 4. NO WORLD FALLS IN THE FIRST SIX MONTHS ON ANY BUILD; the opening strike (a 76-90 FP escort) mobilises and takes nothing. The losses are mid-war strikes from orbit once the hives have grown, spread over years 2-5 - and under HOME FIRST worst in year 3 (24 vs 5), when the humans were still at home. The 'devastating first strike' premise behind CONSOLIDATE (an earlier session's reading, not a measurement) was wrong; the only thing that has reduced the losses is killing hives.**

**hw257 read (2026-10-20 20:50, CONFIRMATION round 41 - the bisected config on set B, jar 19:43:30, 1,800 d, 0 exceptions): hives 93 / 87 / 114, human colonies 39 / 34 / 30 (striking hw237 96 / 97 / 112 vs 37 / 32 / 29; gates-off-only hw252 56 / 58 / 117 vs 34 / 35 / 30), colonies lost 13 / 10 / 22 (13 / 12 / 22), hives eradicated 33 / 3 / 10 (5 / 3 / 6), sieges sailed 216 / 91 / 193 (149 / 67 / 160), landed 43 / 3 / 17, own-base reliefs held 0 and sailed 272 / 42 / 176, coalition sailed 72 / 12 / 67. CONFIRMED on set B: the bisected config matches the 10-19 build on worlds (held 103 vs 98, lost 45 vs 47) and kills three times as many hives (46 vs 14; OceanPena 33 on 43 landings). SIX-GAME SUMS, hw256 + hw257 (held / lost / eradicated / swarm hives): 200 / 85 / 89 / 526 - the best six games on these snapshots (striking hw237 / hw238 202 / 87 / 65 / 555; home-gated hw248 / hw249 180 / 116 / 9 / 775). The config as it stands in settings.json (20:16): homeFirst, homeUnderAttack, warWants, convertSurplusHuman, scrapIdleHulls, reliefMarinesOnlyIfEnough, reliefOneBody OFF; coalitionHullCap ON; sieges-commit code in (inert). HARNESS IDLE 20:50. Open for the user: (1) distribution, not production - in the best runs no faction is ever short at the core (supplies / fuel end 2-4x their lows, Persean 407k supplies, Tri-Tach 408k fuel) while forward bases refuse sieges for fuel 600-960 times a game and core marine depots read DEPOT TOO LOW 200-600 times: the lever is the base fill from the core's surplus, not producers; (2) the orbit over a sieged hive (beaten 41-97 a game); (3) the coalition plan gate; (4) 120 commits unpushed.**

**hw258 read (2026-10-20 21:34, round 42 'NO BASES' - BUT NOT A NO-BASES RUN, see below; the bisected config, jar 19:43:30, set B, 1,800 d, 0 exceptions): hives 94 / 88 / 181, human colonies 39 / 34 / 17, bases at the end 62 / 44 / 19 (hw257 same config 93 / 87 / 114 vs 39 / 34 / 30, bases 74 / 37 / 45), colonies lost 10 / 10 / 35 (13 / 10 / 22), hives eradicated 16 / 13 / 10 (33 / 3 / 10), sieges sailed 126 / 114 / 96 of which from forward bases 71 / 58 / 17 (216 / 91 / 193), landed 26 / 14 / 15, beaten 30 / 59 / 71, called off 46 / 41 / 82, 'short of fuel to saturate' plans 594 / 506 / 1,245, own reliefs sailed 155 / 53 / 178, coalition 80 / 20 / 62, convoys 1,011 / 622 / 794. AphelionDysnomia (c) fell hard (17 worlds, swarm 181) - the same snapshot gave 30 / 114 in hw257 and 28 / 75 in hw255: this is the variance of one config, and hw258 counts as a THIRD run of the bisected config (nine games hw256-hw258: held 290 / lost 130 / eradicated 128 / swarm 789). WHY IT WAS NOT A NO-BASES RUN: `threatinc_frontlinesEnabled` has a LunaSettings.csv row (line 375), and `ThreatIncConfig.b()` asks LunaLib first for any key with a row - LunaLib's store `saves/common/LunaSettings/threatinc.json.data` held `true` and settings.json's `false` was never read. The seven knobs flipped today (homeFirst, homeUnderAttack, warWants, convertSurplusHuman, scrapIdleHulls, reliefMarinesOnlyIfEnough, reliefOneBody) have NO csv row, so the bisect itself was genuine. hw259 (set A, the same mistake) was ABORTED 6 minutes in at 21:38; the store was flipped to `false` (the csv default stays `true` for players) and the real trial relaunched 21:39 as hw260 (B) / hw261 (A), ThreatIncSiege43 / Watch43, run-siege-43, siege43.done, ends ~22:45. RULE FOR TRIALS: before flipping a knob in settings.json, `grep <key> data/config/LunaSettings.csv` - a hit means the trial flips the store (`perl -i -pe` on threatinc.json.data while no game runs; the game rewrites that file at every launch from its own values) and the first game's log is checked for the effect before the round is trusted.

**hw260 read (2026-10-20 22:08, NO BASES round 43 - the genuine one, LunaLib store threatinc_frontlinesEnabled false, verified links 0 / founding convoys 0 / 'Forward Base' 0 at the 10th census; bisected config, jar 19:43:30, set B, 1,800 d, 0 exceptions): hives 90 / 90 / 189, human colonies 35 / 37 / 19 (WITH bases, same config: hw257 93 / 87 / 114 vs 39 / 34 / 30, hw258 94 / 88 / 181 vs 39 / 34 / 17), colonies lost 17 / 15 / 30 (hw257 13 / 10 / 22, hw258 10 / 10 / 35), hives eradicated 17 / 8 / 14 (33 / 3 / 10; 16 / 13 / 10), sieges sailed 174 / 85 / 106 (216 / 91 / 193; 126 / 114 / 96), landed 20 / 11 / 21, beaten 90 / 45 / 120, called off 68 / 43 / 84, 'short of fuel to saturate' plans 310 / 476 / 996 (hw257 611 / 329 / 999 - the fuel refusals are the CORE worlds' too, not a base artefact), DEPOT TOO LOW 403 / 203 / 510 (293 / 172 / 489), own reliefs sailed 222 / 232 / 307 (272 / 42 / 176), coalition 114 / 60 / 143 (72 / 12 / 67), convoys 963 / 754 / 777 (1,518 / 474 / 1,222), hulls broken up 119 / 228 / 149 (21,405 / 8,046 / 22,234 - the breaking-up was the bases' doing). Three-game sums, set B: no bases held 91 / lost 62 / kills 39 / swarm 369; with bases hw257 103 / 45 / 46 / 294 and hw258 90 / 55 / 39 / 363. READ: without bases the humans siege from the core at about the same rate (sieges 365 vs 500 / 336), kill as many hives (39 vs 46 / 39), lose a few more worlds (62 vs 45 / 55) - inside this config's own variance (hw257 vs hw258). The bases' measurable effect on set B is nil; AphelionDysnomia falls either way (189 / 181 / 114 hives). Set A hw261 ends ~22:42.

**hw261 read (2026-10-20 22:41, NO BASES round 43, set A, bisected config, jar 19:43:30, 1,800 d, 0 exceptions): hives 115 / 104 / 59, human colonies 34 / 25 / 42 (WITH bases hw256 127 / 39 / 66 vs 26 / 36 / 35), colonies lost 17 / 27 / 9 (17 / 13 / 10), hives eradicated 2 / 13 / 45 (6 / 25 / 12), sieges sailed 143 / 154 / 151 (104 / 172 / 83), landed 6 / 18 / 51, beaten 78 / 43 / 67, 'short of fuel to saturate' 706 / 465 / 565 (728 / 603 / 529), DEPOT TOO LOW 373 / 375 / 177 (226 / 444 / 189), own reliefs sailed 369 / 175 / 123, coalition 130 / 69 / 42 (28 / 20 / 29), convoys 999 / 788 / 949 (679 / 1,537 / 759), hulls broken up 172 / 114 / 34. AmaruDugas (c) the humans' best game of the day without a base (45 kills, swarm 59). BASES VERDICT, six games each: NO BASES hw260 + hw261 held 192 / lost 115 / eradicated 99 / swarm 647; WITH bases hw256 + hw257 200 / 85 / 89 / 526, and the nine with-bases games scaled to six 193 / 87 / 85 / 526. Worlds held and hives killed the same; worlds LOST 115 vs 85-87 and the swarm's hives 647 vs 526 - the bases are a modest shield for the worlds (a third fewer losses), not a sword, and not the fuel fix they were built for (the refusals are the core's too). The user's reading (22:15): 'the bases just serve as distractions' - partly: they soak convoys, kits and hulls (broken-up lines 8-22k with bases vs 34-230 without) and die (hw257 ended with 8 / 2 / 0 links), but the worlds behind them fall less. Bases stay ON (store and settings.json back to true, 22:45) as the nine-game baseline for the next trial.

**hw262 read (2026-10-20 23:17, COALITION A + B round 44, jar 22:44:06, bases on, set B, 1,800 d, 0 exceptions): hives 98 / 121 / 157, human colonies 36 / 37 / 17 (baseline hw257 93 / 87 / 114 vs 39 / 34 / 30; hw258 94 / 88 / 181 vs 39 / 34 / 17), colonies lost 13 / 10 / 40 (13 / 10 / 22; 10 / 10 / 35), hives eradicated 13 / 12 / 1 (33 / 3 / 10; 16 / 13 / 10), sieges sailed 218 / 77 / 10 (216 / 91 / 193; 126 / 114 / 96), own reliefs sailed 144 / 74 / 196, partners' reliefs for base-less worlds (A) 31 / 14 / 153, coalition reliefs sailed 79 / 42 / 223 (hw257 72 / 12 / 67) for 50,837 / 38,600 / 61,346 FP (hw257 74,682 / 29,347 / 63,480), of which under 100 FP 19 / 0 / 102 (11 / 0 / 16), coalition held 51 / 42 / 188, 'cannot relieve' 15 / 12 / 107. Sums: held 90 / lost 63 / eradicated 26 / swarm 376 (hw257 103 / 45 / 46 / 294, hw258 90 / 55 / 39 / 363). READ: A and B fire (the base-less worlds get relieved: 31 / 14 / 153 sends) and a / b sit inside the baseline's variance; c (AphelionDysnomia) is the worst game of the day on that snapshot - 40 worlds lost, 1 kill, 10 sieges sailed all game (193 / 96 before), 223 coalition sends of which 102 under 100 FP: the pooled relief with ONE BODY off bleeds in by the dozen FP against a swarm of 1,000-1,400 and the navy that bled never sieged. The dribble is the known hw244a shape (one body was built for it and then cost more than it saved); set A hw263 ends ~23:47 before any verdict.

**hw263 read (2026-10-20 23:48, COALITION A + B round 44, jar 22:44:06, bases on, set A, 1,800 d, 0 exceptions): hives 132 / 57 / 89, human colonies 44 / 32 / 41 (baseline hw256 127 / 39 / 66 vs 26 / 36 / 35; no bases hw261 115 / 104 / 59 vs 34 / 25 / 42), colonies lost 8 / 16 / 10 (17 / 13 / 10), hives eradicated 7 / 21 / 10 (6 / 25 / 12), sieges sailed 130 / 146 / 131 (104 / 172 / 83), own reliefs sailed 101 / 82 / 64, partners' reliefs for base-less worlds (A) 1 / 11 / 11, coalition reliefs sailed 36 / 39 / 26 (28 / 20 / 29) for 50,808 / 46,126 / 32,915 FP (39,186 / 23,068 / 22,333) with NONE under 100 FP (hw262c's 102 dribbles were that snapshot's collapse, not the rule), held 30 / 57 / 41, 'cannot relieve' 4 / 23 / 17. Sums: held 117 / lost 34 / eradicated 38 / swarm 278 - the best set-A result of the day on worlds (hw256 97 / 40 / 43 / 232; hw254 10-19 jar 102 / 36 / 61 / 226). SIX GAMES A + B (hw262 + hw263): held 207 / lost 97 / eradicated 64 / swarm 654 vs the baseline hw256 + hw257 200 / 85 / 89 / 526 (nine games scaled 193 / 87 / 85 / 526). READ: A + B do what the user asked - base-less invaded worlds are relieved (1-153 sends a game, 0 before), the coalition sails 25-50% more FP and whole on set A - and the worlds come out at the baseline or better (set A 117 held / 34 lost, both the day's best; set B dragged by AphelionDysnomia's 40-world collapse, 17 colonies, the snapshot's floor). The cost is the offence: hives eradicated 64 vs 85-89 and the swarm 654 vs 526 - the hulls that relieve do not siege. Not decisive on six games; the user's call: keep both, or bisect B (the per-poll pooled relief from allyAid, where the hw262c dribble came from) with A alone. Harness idle 23:48.

**Rounds 45-46 read (2026-10-21 12:25, Fable; jar 22:44:06 unchanged, bases on, 1,800 d, 0 exceptions in 12 games): round 45 A ALONE (B off) hw264 set B hives 104 / 90 / 156, colonies 32 / 43 / 15, lost 19 / 11 / 41, eradicated 12 / 14 / 6; hw265 set A 126 / 69 / 99, 36 / 34 / 38, lost 11 / 14 / 12, eradicated 6 / 20 / 19. Round 46 A + B (third round) hw266 set B 79 / 99 / 162, 28 / 28 / 26, lost 6 / 7 / 23, eradicated 12 / 9 / 6; hw267 set A 125 / 54 / 70, 35 / 31 / 33, lost 16 / 18 / 14, eradicated 5 / 42 / 17. TWELVE GAMES A + B (hw262 / hw263 / hw266 / hw267): held 388 / lost 181 / eradicated 155 / swarm 1,243 vs the nine-game baseline hw256-hw258 scaled to twelve 387 / 173 / 171 / 1,052; by set, set B six vs six 172 / 99 / 53 / 716 vs 193 / 100 / 85 / 657 and set A six vs three-scaled 216 / 82 / 102 / 527 vs 194 / 80 / 86 / 464 - the humans' score equal, the set-B kills gap (play SUCCESS 125 vs 214 at equal plays begun) reversed on set A, so variance; the swarm ends 9-14% bigger. Mechanism findings: the coalition's relief FP with A + B is at the baseline's (hw266 165k vs hw257 167k), so 'relieving hulls do not siege' is not a mechanism; the sub-100-FP sends carry under 3% of the relief FP (noise); A's share of the coalition FP is 9-30%; 'no partner with a base' (half of every game's coalition holds) means no partner depot can pay the voyage (isBase already includes core military worlds) - the fuel bind, and the Diktat's coalition is one faction, so A did nothing for Sindria (hw264c: '0 of 1 partner(s) with a base can field 0 FP against 3555', the first world lost). B is inert-to-harmful: 0 sends through allyAid's joint call in hw266 (planRelief's A path and the owner-base path take every send first) and the branch breaks after jointRelief whether or not it sailed, skipping the ally's own sendRelief. DECISION (the user: 'do what you think is best'): A ON, B OFF (settings.json; neither has a LunaSettings row), no code change, no further round - A alone (round 45) already has six games. Read script tools/test-harness/reads/read-coalition.sh. Stale ThreatIncSiege35-44 tasks found armed (their 23:58 reruns overwrote the hw262 / hw263 logs; digests survive) and disabled; only Siege46 / Watch46 remain, disabled. Harness idle 12:25.

**Round 49 read (2026-10-21 15:40, SIEGE STOCK BOUND BY USE, jar 14:21:22, A on / B off, siegeStockMonths 3, 1,800 d, 0 exceptions in six games): hw272 set B hives 90 / 89 / 112, colonies 37 / 34 / 34, lost 12 / 13 / 14, eradicated 25 / 0 / 5, sieges 208 / 72 / 153, 'at siege' lines 20 / 25 / 24, FP starved 1,101 / 19,713 / 7,447, play successes 47 / 0 / 17; hw273 set A (a PoseidonDeimos, b AresDaniels, c AmaruDugas) hives 119 / 61 / 49, colonies 42 / 40 / 39, lost 10 / 9 / 5, eradicated 12 / 25 / 16, sieges 214 / 254 / 161, 'at siege' 17 / 16 / 9, FP starved 26,129 / 581 / 0, play successes 23 / 95 / 51; the Diktat built up to 5,815 / 0 / 4,479 and 20,945 / 9,838 / 0 FP from its chest, Sindria lost in hw272a and hw272c only. SIX GAMES: held 226 / lost 63 / eradicated 83 / swarm 520 vs the baseline scaled to six 193 / 87 / 85 / 526, A alone (round 45) 198 / 108 / 77 / 644, the unbounded stock rule (round 47) 191 / 117 / 87 / 616. Per snapshot the fewest worlds lost on record: AphelionDysnomia 14 (22-41 in every earlier game), set B 39 (45-71), set A 24 (34-48), AmaruDugas 5. The swarm ends the same size as the baseline (520 vs 526, 49-119 hives a game against 34-42 colonies - it still wins the spread) and the humans kill as many hives (83 vs 85); what changed is the worlds held: the besieged factions build the fleets their reliefs are owed from their chests, sail them, and hold. FP starved 0-26k a game (14k-114k unbounded) - the chest is spent on fleets in use, not a navy. VERDICT: the user's 'put up a good fight' delivered without a balance shift; KEEP (settings as built: siegeStockMonths 3, reliefCoalitionNoBase on, allyAidJointRelief off). Harness idle 15:40. Caveat (hw272b, ZhiFarah, the one sour game): 0 hives killed and 0 play successes - plays refused for marines 46 / points 43 times and the League starved 17,704 FP, so there the chest's hulls competed with the plays for the same stock; ZhiFarah killed 3-14 in the six earlier games. One game; the six-game verdict stands.

## 55. hw276 - random seeds from day 0 on the STRATA ARE THE THREAT jar (2026-10-26)

- **hw276** (2026-10-26 11:46-~13:00, the user: "pull and build and then run a general seed test"; merged 2e71d1aa = the other machine's strata build phases A-E + overrun-sized landings, jar 11:43:28; driver `scratchpad/seeds-hw174/run-seeds-9.ps1`, set B from day 0 `-Base` `-Days 3800 -Snapshots 300`, watcher `watch-seeds-9.sh` with check-siege.sh; a OceanPena, b ZhiFarah, c AphelionDysnomia). **Read at w2,000-2,400 (12:17): the swarm never moves.** Hives 4 / 4 / 4 (the bootstrap seeds), founded 0, strikes 0, scouts 0, places known 0, exceptions 0. a and b: all four hives flap size 2 <-> 3 every day (a: 7,016 starves / 7,024 grows by w2,438; `Hive worlds: shrinking 4`; strata 6,400 = 1,280 FP, fund 640, fuel 0 +0/mo, `Hive stock plan: fuel 0 ... made 0/mo`); the planner built MINING x4, refining x3 and one fuelprod (Shapishico) that never made fuel. c: all four hives size 8 (strata 307k = 61k FP, spare 20k, fund 60.8k, fuel 417k +9,000/mo, stance EXPAND, "forges paying 4/4") and 21 `Spread target: none - candidates 172, no forge 172 ... no swarm to spare (garrison 0, reserve 0, held 0 of want 0, reserve FP 0, fleets [], pressure spare none)` passes, `Spread-capable forge: ... ships 0.0`, `Mission board: dormant (phase 2, never reached phase 3)`, `Swarm intel census: places 0 in 0 systems (eyes 0, scout 0)`, `Patrol census (swarm): 0 out ... launched 0`. Baseline for the same recipe: hw165-hw171 (s48) 59-211 hives at w3,800, first claims ~d760-790, 17+ hives by the opening (hw137); hw239 (set B) 42 / 97 / 124.
  **Diagnosis (facts, 2026-10-26 12:40): three leftovers of phases C and D, each a gate reading a layer the build removed.** (1) `pickForgeSource` requires `garrisonAvailableForLaunch >= 1` - no garrison exists, so no Seeding Swarm launches anywhere (the design: the wave buds from the strata). (2) `shipsAvailable` is 0 on every hive (the Forge that supplied SHIPS went with the military layer; `FabricationCore` supplies heavy machinery only) and gates `pickStrikeStaging` (every strike), `ThreatSwarmScouts.pickStaging` (every scout, so nothing is ever known and the offensive has no target) and `isStableForExpansion` (the spread's stability test). (3) `coreDemand` wants FUEL from size 3 while a seed without a local fuel source has none: fed at size 2 the Core grows the strata to exactly `sizeAt(3)` (`sizeChanged` sets the floor on a size up), at size 3 the fuel famine takes one day's starvation and the size falls, so the hive flaps daily and the 90-day `starveDaysPerSize` clock never runs - growth 0 forever. **The driver was stopped at 12:40 after the read** (set A would meet the same gates on every seed); hw276 ran on under sbs.ps1 to 3,800. **Not balance: three code fixes** - bud the Seeding Swarm at `seedStrata` + carrier where a world has the spare strata and the fuel; drop the `ships` gate on scouts / strikes / stability (or have the Core supply `ships` at its size); a growth rule that checks the NEXT size's inputs (or a buffer above the floor on a size up) so a world never grows into a famine. hw274 / hw275 (the other machine, from a 37-hive checkpoint with targets already known and sizes already up) could not see any of the three.
  **End (12:30, w3,815 / 3,846 / 3,838, 122 days a minute, 0 exceptions, 129 dumps a game, snapshots every 300 days):** hives 4 / 4 / 4, founded 0, strikes 0, scouts 0, places known 0, humans untouched. a: 11,410 "Starved a level" / 11,418 "Colony grew to" (sizes 8 total, strata 6,389 = 1,277 FP, fund 637, fuel 0 +0/mo); b: 11,440 / 11,448 (sizes 10, strata 6,407, fund 641, fuel 0); c: 225 / 253 (sizes 32 = four size-8 hives, strata 307,200 = 61,440 FP, spare 20,480, fund 60,800, fuel 922k +9,000/mo, `Hive worlds: holding 4`). The whole run read from the w2,000 census: nothing changed after it. Digests `%TEMP%\threatinc-tests\digest-hw276[abc].txt`, dumps `tools/warsim/validation/hw276[abc]`. Harness idle 12:30.

## 56. hw277-hw278 - the three leftovers fixed, random seeds from day 0 (2026-10-26)

- **hw277-hw278** (2026-10-26 13:01, the user on the hw276 read: "Yes fix all with recommended then retest"; jar 13:00:40 = the three leftovers fixed - the Seeding Swarm buds from the strata (`seedWaveFP`), `coreStands` for the ships gate on strikes / scouts / stability, the Core grows a world only into a size it can feed (`nextSizeFed`) with a famine two or more units at nothing; driver `scratchpad/seeds-hw174/run-seeds-10.ps1`, hw277 set B (a OceanPena, b ZhiFarah, c AphelionDysnomia), hw278 set A, from day 0 `-Base` `-Days 3800 -Snapshots 300`, watcher `watch-seeds-10.sh`). Read against hw276 (4 / 4 / 4, nothing moved) and the day-0 tables (s48, hw239). What to see: no starve/grow flap (a fuel-less cluster holds at 3), waves launched, scouts charting, an opening strike.
  **Read (13:48, w3,200+, 0 exceptions): the flap is gone (starves 8 / 4 / 4 vs 11,4k), the spread works, and the swarm stalls at size 3.** a OceanPena: 4 hives at size 2 for the whole run, all "held at the next size's floor" (size 3 would be metals 1 + fuel 1 short); b ZhiFarah: 4 hives at size 3, "holding 4" (fuel 1 short), growth 0; c AphelionDysnomia: 8 waves by w613 -> 12 hives, then "holding 10", growth 0, fund 2,640, fuel stock 12k, one fuel plant (Beszel, size 3) making 0/mo. Phase 1 all game in all three (no hive at `strikeMinSize` 4), 0 scouts, 0 places, 0 strikes, humans untouched. Two findings: (1) the Seeding Swarm sailed as the old 600 FP expedition ("Seeding Swarm from Labraxas: 600 FP of hulls, 80 FP of seed strata", "charged 600 FP, only 463 above its floor of 800", "Founded Knossos: 600 FP of hulls absorbed, 1900 strata (size 3)") - fix 4 built (`createSized(JOB_SEEDING, seedFP())`, bill 2 x seedFP); (2) OPEN for the user: at vanilla's numbers a fuel plant nets 0-1 fuel (fuel at size - 2 less its volatiles shortfall) while every size-3+ world demands size - 2, so one-short HOLD everywhere - the strata economy cannot bootstrap past size 3 (`strata-are-the-threat.md` 10 "OPEN after hw277", options R / S / T, R recommended). Driver stopped before set A (13:27). Round 52 hw278 = set B on the fix-4 jar, the carrier check.
- **hw278** (2026-10-26 13:42, round 52 = set B on the fix-4 jar 13:41:51, the carrier check; driver `run-seeds-11.ps1`, one round, set A held back for the fuel-chain decision). **Early read 13:55 (w1,095, 0 exceptions): FIX 4 HOLDS** - every wave "83 FP of hulls, 80 FP of seed strata", "Founding bill at Labraxas: 160 FP, 3 pooled from Beszel", no "charged ... only N above its floor" line; c AphelionDysnomia 17 waves / 17 founded by w665 -> 21 hives (hw277c 8 by w613 and done), strata 33.6k; a OceanPena and b ZhiFarah 4 hives each at size 2, held at the next size's floor, 0 waves (size 2 < `spreadMinSize` 3). The size-3 HOLD of the fuel chain stands (the OPEN question above); the round runs to ~14:27 under sbs.ps1, read its end from `%TEMP%\threatinc-tests\ti-hw278[abc].txt` and `watch-hw278.out`.
  **hw278 end (14:14, w3,822-3,870, 0 exceptions): fix 4 confirmed, the size-3 HOLD confirmed.** a OceanPena 4 hives / b ZhiFarah 4 hives, both at size 2 all game, "held at the next size's floor 4"; c AphelionDysnomia 17 waves / 17 founded (every one "83 FP of hulls absorbed, 815 strata (size 2)"), 21 hives by w665 and then "held at the next size's floor 21" to the end; 0 scouts, 0 strikes, phase 1 everywhere. **The user's decision (14:05): a hive industry produces at its size** - see s57.

## 57. hw279-hw280 - a hive industry produces at its size, random seeds from day 0 (2026-10-26)

- **hw279-hw280** (2026-10-26 14:15, the user: "i would prefer to have no planet or size not dependent on fuel or metals. is it possible to just have the mine give the same as the size? rather than size - 2?" -> "go"; jar 14:15:05 = `threatinc_hiveOutputOffset` 2 on a hive Mining's and Fuel Production's supply bonus and Refining's demand reduction (`ThreatColonyManager.applyHiveOutput`, re-asserted by `FabricationCore.apply`), on top of the four leftover fixes; driver `scratchpad/seeds-hw174/run-seeds-12.ps1`, hw279 set B (a OceanPena, b ZhiFarah, c AphelionDysnomia), hw280 set A, from day 0 `-Days 3800 -Snapshots 300`, watcher `watch-seeds-12.sh`). Read against hw278 (every hive held at size 3 or 2) and the day-0 tables (s48, hw239). What to see: hives climbing past 3 where a mine and a plant stand, phase 2 (scouts, places known) and an opening strike, and whether a cluster on moderate deposits reaches 8.
  **hw279 read at w1,485-1,604 (14:30): THE LIFT WORKS WHERE A MINE STANDS, AND TWO MORE LEFTOVERS SHOW.** a OceanPena 30 waves -> 34 hives, scouts 16; c AphelionDysnomia 74 waves -> 73 hives, scouts 21, fuel made 3,000/mo, fleets 426 FP; b ZhiFarah 4 hives at size 2 (no volatiles in its cluster, fuel made 0). But every hive is size 2 ("size 68" over 34, "147" over 73), "held at the next size's floor" 34 / 4 / 61, phase 1 everywhere, 0 strikes. (1) Every wave desizes its source - "Budded from Strathcona: size 4 -> 3" before each "Seeding Swarm from Strathcona": `chargeFP` keeps only `shiftFloorStrata` (800) while the gate (`poolableFP` -> `spareFP`) keeps `sizeAt(size)`, so the seed's 400 strata came out from under the size; the homes churn 3 <-> 4 and seed again. (2) A size-2 seed never grows to 3: `nextSizeFed` read fuel 0 of 1 - vanilla computes no availability for a commodity the market does not demand, and a size-2 Core demands no fuel - so metals 1 short + fuel 1 "short" = HOLD at 2 on every seed, mine or no mine. **Fix 5 (built after hw279 ends):** `chargeFP(market, fp, keepSize)` with the size's floor for a wave's two charges; `nextSizeFed` ignores an input the world does not demand yet (its first unit is asked at the new size, where one short is a HOLD); the "Hive worlds" census names three held worlds' inputs (`inputsText`). Driver stopped before set A (14:35); round 54 = hw280 (set B) + hw281 (set A).
  **hw279 end (14:50, w3,819-3,864, 0 exceptions):** a OceanPena 34 hives (30 waves, 16 scouts), b ZhiFarah 4, c AphelionDysnomia 173 hives (171 waves, 21 scouts) - every one size 2 ("size 347" over 173, "held at the next size's floor 167"), phase 1 everywhere, 0 strikes; the spread without growth. Fix 5 jar 14:51:22.

## 58. hw280-hw281 - fix 5 (a wave keeps its source's size, undemanded inputs out of the next-size test), random seeds from day 0 (2026-10-26)

- **hw280-hw281** (2026-10-26 14:51, jar 14:51:22 = round 53's build + fix 5; driver `scratchpad/seeds-hw174/run-seeds-13.ps1`, hw280 set B, hw281 set A, from day 0 `-Days 3800 -Snapshots 300`, watcher `watch-seeds-13.sh`). Read against hw279 (173 size-2 hives, no strike). What to see: hives at 3 and climbing, the "Hive worlds" census's "e.g. X: metals a/b, fuel c/d" naming what holds the rest, phase 2 and an opening strike, no "Budded from X: size N -> N-1" on a wave.
  **hw280 read at w1,398-1,519 (15:05): THE SPREAD WORKS, EVERY WORLD HOLDS AT THE SIZE-4 FLOOR.** a OceanPena 105 waves -> 106 hives (size 312), b ZhiFarah 109 -> 102 (285), c AphelionDysnomia 143 -> 138 (398); phase 2 in all three, strikes 0, scouts 0, 0 exceptions, no "Budded from X: size 4 -> 3" (fix 5 holds); "held at the next size's floor" 85 / 65 / 97, every example "metals 3/4, fuel 1/2 at size 4" (Unhcegila, Mag Mell, New Pender; Vreccis, Socona, Baba Yaga; Beszel, Strathcona, Blue) with density accessibility +49-50% and 9-10 units of shipping, the planner placing refineries ("refining (first) at Socona", "(bigger) at Baba Yaga"). Not a supply fault: vanilla's `getAvailable` is capped at the world's current demand (`facts.md` "How does vanilla compute a market's available units?"), so the next size read each input exactly one short and the test (short < 2) held every world. Driver stopped before hw281 (set A) at 15:10; hw280 runs on to 3,800 as the fix-5 end read. FIX 6 (`ThreatColonyManager.availableAt`, the next-size test and the census by vanilla's rule) in source, javac clean, built after hw280.
  **hw280 end (15:49, w3,813-3,831 for b / c, a to w3,432 in its 75 minutes; 0 exceptions):** the war OPENS on all three despite the hold - a OceanPena 356 hives (size 1,360; 14 strikes, 2 human worlds consumed, fund 537k FP, fleets 77k FP, 170 worlds held at the size-4 floor, 133 growing), b ZhiFarah 352 hives (size 1,014; 3 strikes, 262 held, 29 growing), c AphelionDysnomia 393 hives (size 1,177; 8 strikes, 3 worlds consumed, 282 held, 58 growing); phase 3 in all three, the mission board offering. The spread by numbers works (757 / 832 / 914 waves, seeds landing at 78-91 FP as size 1-2) but the mass sits at size 3 - a's 1,235 "Colony grew to 4+" lines against b's 54 show what the size-4 refineries a few worlds got by the "bigger" rule unlock. Fix 6 built 15:49:58; round 55 (s59).

## 59. hw282-hw283 - fix 6 (the next-size test by vanilla's availability rule), random seeds from day 0 (2026-10-26)

- **hw282-hw283** (2026-10-26 15:51, jar 15:49:58 = round 54's build + fix 6; driver `scratchpad/seeds-hw174/run-seeds-14.ps1`, hw282 set B, hw283 set A, from day 0 `-Days 3800 -Snapshots 300`, watcher `watch-seeds-14.sh`, scheduled tasks ThreatIncSeeds14 / ThreatIncWatchSeeds14). Read against hw280 (every world at the size-4 floor, "metals 3/4, fuel 1/2"). What to see: the "Hive worlds" census's held count a fraction of the hives and its examples short on metals alone ("metals 3/4, fuel 2/2 at size 4, shipping 10") only until a size-4 refinery stands; worlds at 5-8 by w2,000; the war opening earlier and heavier than hw280's (14 / 3 / 8 strikes).
  **hw282 read at w626-936 (16:07) and STOPPED: FIX 6 CONFIRMED, A FRESH SIZE-UP FLAPS DAILY.** a OceanPena 44 hives (size 174), b ZhiFarah 47 (149), c AphelionDysnomia 64 (232); "held at the next size's floor" 0 in all three (hw280: every world), size-ups to 4 / 5 / 6 = a 115 / 39 / 32, b 67 / 44 / 14, c 109 / 63 / 20, refineries placed ("refining (bigger) at Mag Mell / New Pender / Labraxas"), 0 exceptions, no strike yet (w900). But "Starved a level" 227 / 175 / 249 lines - Strathcona "grew to 6" / "Starved a level ... 6 -> 5" alternating twenty-seven times, Beszel twenty: a world just grown reads vanilla's stale figures (its old demand's, one short per input) until the economy tick, two short = starving, the size-up lands at the floor and one day's hunger drops it. FIX 7 (`coreState` reads the better of live and rule) built 16:07:39; driver, watcher, harness and games stopped by hand at 16:07, hw283 (set A) not run.

## 60. hw284-hw285 - fix 7 (no flap on a fresh size-up), random seeds from day 0 (2026-10-26)

- **hw284-hw285** (2026-10-26 16:08, jar 16:07:39 = round 55's build + fix 7; driver `scratchpad/seeds-hw174/run-seeds-15.ps1`, hw284 set B, hw285 set A, from day 0 `-Days 3800 -Snapshots 300`, watcher `watch-seeds-15.sh`, scheduled tasks ThreatIncSeeds15 / ThreatIncWatchSeeds15). Read against hw282 (227 / 175 / 249 starve lines by w900). What to see: "Starved a level" rare and never alternating with "grew to" on one world; sizes climbing to 7-8 by w2,000; the war opening (phase 3, strikes) earlier than hw280's; held at the floor 0 or metals-only.
  **hw284 read at w935-956 (16:23): FIX 7 CONFIRMED.** a OceanPena 50 hives (size 209), b ZhiFarah 56 (219), c AphelionDysnomia 73 (287; its first strike); held at the floor 0, growing 38 / 48 / 58, size-ups to 4 = 35 / 42 / 46 and past 4 = 43 / 22 / 46; "Starved a level" 5 / 8 / 2 (hw282: 227 / 175 / 249 by w900), all before w300 and none since - the home worlds' first days (Unhcegila grew 2 -> 3 -> 4 on war 127-128 on absorbed strata with no fuel plant anywhere, starved 4 -> 3 on war 131 - famine by design, growth by absorption is not gated; and one size each on war ~214 with three worlds shrinking at once and no line saying why). 0 exceptions. Left to run both sets. FIX 8 in source for the next build: the rule's second (global) import route and a "Core starving at X" line naming the inputs (`starveText`).
  **hw284 at w1,263-1,564 (16:33):** the war OPEN on all three - a 142 hives (11 strikes, 1 world consumed), b 128 (4 strikes), c 128 (6 strikes, 2 consumed); phase 3, blockades 3-4 a game, held at the floor 0, starve lines 10 / 17 / 11 (blockades now).
  **hw284 end (17:29, the 75-minute cap at w3,029 / 3,263 / 3,159; 0 exceptions): THE SWARM GROWS, STRIKES AND CONSUMES ON EVERY SEED.** a OceanPena 405 hives (size 2,337; 67 strikes, 12 human worlds consumed, 46 worlds grown to 8, 324 growing / 34 holding / 0 at the floor), b ZhiFarah 312 hives (1,833; 7 strikes, 2 consumed, 73 to size 8, 6 blockades), c AphelionDysnomia 435 hives (2,883; 76 strikes, 13 consumed, 115 to size 8); starve lines 67 / 82 / 68 over the whole run (hw282: 227 / 175 / 249 by w900), the home worlds' first days and blockades. Against hw280 (fix 5: every world at the size-4 floor, 356 / 352 / 393 hives at size 3, 14 / 3 / 8 strikes): sizes 5-8 across the hive and four to ten times the strikes. hw285 (set A) started 17:29 on the same jar.
  **hw285 (set A) at w615-655 (17:40):** 41 / 28 / 54 hives, held at the floor 0, starve lines 6 / 8 / 6 (the home system's first days), 0 exceptions - set B's picture.
  **hw285 end (18:48; a / c to w3,805-3,815, b to w3,376 at the 75-minute cap; 0 exceptions): THE SAME ON SET A.** a AmaruDugas 441 hives (size 3,163; 85 strikes, 16 human worlds consumed, 316 worlds grown to 8, 151 growing / 282 holding / 0 at the floor), b PoseidonDeimos 421 hives (2,629; 43 strikes, 12 consumed, 98 to size 8), c AresDaniels 518 hives (3,563; 62 strikes, 17 consumed, 318 to size 8); starve lines 55 / 111 / 120 over the run (home-world starts, blockades, the consumed worlds' own hunger). The mission board reads "phase 2" at the end of all three after "phase 3" mid-run (by design: `getPhase` needs a known strikeable size-6+ human world in reach for phase 3 - `coreWorldInReach` - and the swarm has consumed them; `facts.md` hw285 line). **Round 56 verdict (six seeds, two sets, one jar): the strata build spreads, grows to the cap and fights on every seed, 0 exceptions in six games** - hw276's frozen 4 hives were five code leftovers (fixes 1-7), none of them balance.

## 61. hw286-hw287 - fix 8 (the rule's global route, "Core starving at" lines), random seeds from day 0 (2026-10-26)

- **hw286-hw287** (2026-10-26 18:51, jar 18:51:27 = round 56's build + fix 8; driver `scratchpad/seeds-hw174/run-seeds-16.ps1`, hw286 set B, hw287 set A, from day 0 `-Days 3800 -Snapshots 300`, watcher `watch-seeds-16.sh`, scheduled tasks ThreatIncSeeds16 / ThreatIncWatchSeeds16). The confirmation round on the final jar, read against hw284 / hw285 (405-518 hives, 7-85 strikes, 0 at the floor). What to see: the same shape; every "Starved a level" preceded by a "Core starving at X" line naming the inputs (the home worlds' first-days famine "fuel live 0 / rule 0 of 2", blockades "shipping 0"); no new hold from the global route reading high.
  **hw286 read at w300-315 (19:01):** 14 / 5 / 7 hives, held at the floor 0, 0 exceptions, every "Starved a level" preceded by its "Core starving at" line - and they say what the home worlds' first-days starvation is: each home world opens at size 4 on absorbed strata before any refinery stands ("Core starving at Unhcegila (size 4): metals live 0 / rule 0 of 4, fuel live 0 / rule 0 of 2 at size 4, shipping 1, famine"; New Pender and Mag Mell the same with fuel 2 of 2 once the plant stood) - the design's famine on an ungated absorption, a size or two per home world in the first 300 days, then never again. Live and rule figures agree on every line (the rule reads vanilla right).

## 62. gf1 - the first grand fleet run, from the user's StarLord save (2026-10-26 night)

The 21:18 jar (grand fleet doctrine, `docs/grand-fleet.md`), the user's current save
`save_StarLord_8637357637131209349sd1hw275d3725` cloned as `...gf1`, 364 days at normal speed
(the harness yields the machine while the user is at it), 0 exceptions. Findings and fixes are
in `grand-fleet.md` section 6: the fuel bank priced 120 days of full-rate razing (723,000 fuel
for the Hegemony) so only the Diktat ever sailed, and the Diktat sailed its whole 243-FP navy
four times into Sindria's 1,214-4,382-FP swarm and was called off each time. Both fixed in the
22:03 jar (bank = the kill; the floor is a floor; the target is the nearest world the fleet
outweighs; called-off systems wait 60 days), untested. The hop never ran.

## 63. gf2 - the second grand fleet run, the day-4036 StarLord save (2026-10-26 night)

The 22:03 jar, `save_StarLord_8637357637131209349sd1hw275d4036` cloned as `...gf2`, war days
4,039-4,361 at normal speed (the user at the machine), 0 exceptions. Every faction musters and
sails; the outweigh rule works; legs landed everything and left after two days credited 0 (the
fronts eradicated 12 hives behind them); all four hops aborted silently on arrival (the route
built from the stock actions); the Path's leg came home at 25% unannounced. All three fixed in the
22:52 jar (`grand-fleet.md` 7), untested. Open: the fuel bank is one kill, so big systems are
never hopped to.

## 64. gf3 - the third grand fleet run, the day-4036 StarLord save (2026-10-27 morning)

The 06:21 jar (gf2's fixes + the two-kill bank), clone `...gf3`, war days 4,039-4,283, 0
exceptions, the game closed at 06:37. The stay works and bombardment razes hives (13 razed, 10
eradicated), but the purge stand-down aborted every leg at its kill (credited 0, no hop), and live
legs near the player handed their fleets to Defend and went home empty. Both fixed in the 06:45
jar (`grand-fleet.md` 8), untested. The two-kill bank sails near pairs; far pairs cost 150,000-
515,000 fuel.

## 65. gf4 - the fourth grand fleet run, the day-4036 StarLord save (2026-10-27 morning)

The 06:55 jar (gf3's fixes + banked chain first), clone `...gf4`, war days 4,039-4,278, 0
exceptions, stopped at 07:33 when the game crawled (3-6 days a round from day 4,262). The first hops
ran and kills are credited; the live stay razed Volturn to 0. Four faults fixed in the 07:37 jar
(`grand-fleet.md` 9): hops with 0 fuel (passage from an unset `best`), legs that razed nothing
read as "failed" and never hopped, "Grand Fleet Lost" at 100% strength, kill credit to any dead
target. 1 razed, 4 eradicated in 239 days.

## 66. gf5 - the fifth grand fleet run, the day-4036 StarLord save (2026-10-27 morning)

The 07:37 jar (gf4's four fixes), clone `...gf5`, war days 4,039-4,391, 0 exceptions, stopped at
08:24 (the harness crawl after round 1 again). Every fix confirmed: hops carry fuel, empty arrivals
hop on, ends read right, credit is the razer's; 13 razed + 9 eradicated, Hegemony 6 worlds in 3
cruises and 7 at Yma in one leg. Open: the chain blinks on a day's sighting and the bank sails one
kill short (`grand-fleet.md` 10). Hives 47 -> 116 over the run.


## 67. hw288-hw289 - the grand fleet jar, random seeds from day 0 (2026-10-27)

- **hw288-hw289** (2026-10-27 11:38, jar 11:34:08 = 12a9f391: round 57's build + the grand fleet doctrine and gf1-gf5's fixes from the other machine; driver `scratchpad/seeds-hw174/run-seeds-17.ps1`, hw288 set B, hw289 set A, from day 0 `-Days 3800 -Snapshots 300`, watcher `watch-seeds-17.sh` with `check-grand.sh` (nograndfleet / grandlost / grandidle on top of check-siege.sh), scheduled tasks ThreatIncSeeds17 / ThreatIncWatchSeeds17). The general seed test the user asked for after the pull: the first day-0 games with NPC offence as one grand fleet a faction (the gf runs were the user's StarLord save at day 3,725-4,036). Read against hw284 / hw285 / hw286 (405-518 hives, 7-85 strikes, 0 at the floor, 0 exceptions). What to see: the same swarm shape; grand fleets mustering and sailing once the war opens (the "Grand fleet X: musters at" / "sails from" / "leg N done" / "home after" lines), kills credited, no 0-fuel hops; 0 exceptions.
  **hw288 read at w1,850-1,980 (12:12):** the swarm's shape is round 56's - a OceanPena 151 hives (20 strikes), b ZhiFarah 87 (10), c AphelionDysnomia 119 (18); held at the floor 0, starve lines 17 / 8 / 11 (hw284 at w1,263-1,564: 142 / 128 / 128 hives, 10 / 17 / 11 starve lines), 0 exceptions. **Grand fleets sail from day 0 too**: a - the Independents' first cruise 500 FP in 2 fleets for Tia (1 world destroyed, turned home at 13,245 FP of swarms seen at Zagan against 500, home at 100%), their second 3,000 FP in 12 fleets with 6,283 marines and 156,438 fuel (passage 2,752, razing 153,686) for Mayasura then the banked Dantalion, "home after 3 legs, 8 worlds destroyed, strength 99%"; b - the Hegemony 750 FP for Beta Vecna, home after 3 legs with 4 worlds destroyed at 100%; c - no sail yet, every faction mustering on fuel ("fuel N of N" for Duzahk / Naraka / Tia / New Labrador, the Independents' first muster "hulls 113 of 308 FP"). The watcher tripped on "ref" (a held prong's "cannot sail today", as hw284 / hw286 did) and was restarted with it ignored (`watch-seeds-17b.sh`, ThreatIncWatchSeeds17b).
  **hw288 end (13:03, the 75-minute cap at w3,589 / 3,665 / 3,828; 0 exceptions): THE SWARM'S SHAPE IS ROUND 56'S, GRAND FLEETS SAIL WHERE A BASE HAS FUEL AND NEVER WHERE IT HAS NONE.** a OceanPena 371 hives (24 strikes, 5 human worlds consumed, 105 worlds grown to 8), b ZhiFarah 463 (46 strikes, 11 consumed, 210 to 8), c AphelionDysnomia 489 (61 strikes, 16 consumed, 356 to 8); held at the floor 0, starve lines 28 / 33 / 46 (hw284: 405 / 312 / 435 hives, 12 / 2 / 13 consumed, 67 / 82 / 68 starve lines). Grand fleets: a 3 cruises (first sail war 1,328; the Independents 1 + 8 + 0 worlds destroyed, every one home at 99-100%), b 7 cruises (first sail war 1,295; Hegemony 4, Church 0 + 3, Diktat 1 at 52%, Path 2 + 7, Tri-Tachyon LOST at 31% with 0) = 9 / 17 worlds destroyed; c 0 sails in 3,800 days - every mustering base (Nortia, Citadel Arcadia, Skathi, Yesod) read "fuel 0 of 180,000-355,000" on a fuel income of 0 a month. The swarm outgrows the grand fleets everywhere (hives x2.5 over the second half) - the figure the user said to watch, not a fault. **The user (12:40): "i thought the point was every attack goes with whatever it has, they can still land marines no and defend the orbit? why is fuel stopping them?" - DECISION option 1** (`facts.md`, `grand-fleet.md` 12): the driver was stopped at 12:58 before hw289 (set A) could start on the old jar.

## 68. hw289-hw290 - a grand fleet sails on hulls, passage and supplies (fuel as found), random seeds from day 0 (2026-10-27)

- **hw289-hw290** (2026-10-27 13:00, jar 12:59:42 = round 58's build + option 1: `ThreatGrandFleets.muster` holds on hulls, the passage out and the cruise's supplies only, `launch` takes every pooled fuel unit above the reserve, `hopNeed` wants the passage there only, a dry stay lands its marines and holds the orbit over its front; `grandFleetKills` / `grandFleetOrdnanceMargin` unused; driver `scratchpad/seeds-hw174/run-seeds-18.ps1`, hw289 set B, hw290 set A, from day 0 `-Days 3800 -Snapshots 300`, watcher `watch-seeds-18.sh` + `check-grand.sh` with "ref" ignored, tasks ThreatIncSeeds18 / ThreatIncWatchSeeds18). Read against hw288 (371 / 463 / 489 hives; grand fleets 3 / 7 / 0 cruises, 9 / 17 / 0 worlds destroyed). What to see: every faction with hulls and marines sailing once the war opens, hw288c's seed (AphelionDysnomia) included; cruises ending "home after N legs" with worlds destroyed by the fronts; fleets holding the orbit over a landed front when dry rather than leaving; the hive count against hw288's; 0 exceptions.
  **hw289 read at w2,100-2,200 (13:30):** grand fleets sail on every seed - 25 / 32 / 22 sails (hw288 by its end: 3 / 7 / 0), Tri-Tachyon on b "home after 6 legs, 12 worlds destroyed"; hives 105 / 116 / 122; 0 exceptions. Small fleets sail and die under the new rule (c: a 250-FP Diktat fleet with 0 marines for a 5-world Duzahk, the Independents' 325 FP for an 8-world Penelope's Star, lost at 27-33%) - the outweigh test reads the swarms last SEEN, 0 where no one has looked. One fault from the stay rule: a dry fleet whose landing the rule refuses re-tried it daily ("landed (dry), stays, no front" x161 on b, Ogre days 4-25) where the old rule moved on - fixed in source 13:45 (`grand-fleet.md` 12). The watcher tripped "grandidle" at w1,516 (6 sails, 0 legs - the fleets were simply out); the check now wants the first sail 300+ days old.
  **hw289 end (STOPPED 13:52 at w3,165 / 3,648 / 3,651 for the merge, 0 exceptions): GRAND FLEETS WORK FROM DAY 0 ON EVERY SEED, THE SWARM STILL WINS.** a OceanPena 277 hives (size 1,521; 52 strikes, 6 human worlds consumed, 35 worlds grown to 8), b ZhiFarah 339 (2,438; 50 strikes, 14 consumed, 161 to 8), c AphelionDysnomia 479 (3,320; 71 strikes, 15 consumed, 281 to 8) against hw288's 371 / 468 / 489 (at w2,500: 216 / 251 / 330 vs 252 / 302 / 356). Grand fleets: 66 / 49 / 38 sails from war 1,264 / 1,258 / 1,207, 61 / 45 / 29 home, 4 / 4 / 9 lost, worlds destroyed credited 140 / 138 / 11 ("Hive Eradicated" 30 / 21 / 5) - hw288: 9 / 17 / 0. hw289c (the seed where nothing sailed before) sailed 38 times and destroyed 11 worlds, but its swarm (479 hives) is hw288c's: its fleets are the small ones that die. Snapshots `save_<Sector>_<id>hw289[abc]d<war>` every 300 days to d3,125-3,542. hw290 (set A) was not run on this jar.

## 69. hw290-hw291 - the merged jar (fuel as found + the dry stay moves on + density bounded to 20 ly), random seeds from day 0 (2026-10-27)

- **hw290-hw291** (2026-10-27 13:52, jar 13:52:40 = round 59's build + the dry-stay fix (a dry fleet with nothing it can land and no front to cover moves on, `ThreatPurgeFGI`) + the other session's a78af1f8 (hive density bounded to `densityRangeLY` 20, vanilla's isolation line lifted on hive worlds - `ThreatColonyManager.strataDensity` / `applyHiveAccessibility`; the user: "pull and incorporate for next test"); driver `scratchpad/seeds-hw174/run-seeds-19.ps1`, **hw290 SET A first** (set A has not run on option 1), hw291 set B, from day 0 `-Days 3800 -Snapshots 300`, watcher `watch-seeds-19.sh` + `check-grand.sh`, tasks ThreatIncSeeds19 / ThreatIncWatchSeeds19). Read hw291 (set B) against hw289 (277 / 339 / 479 hives, 66 / 49 / 38 sails, 140 / 138 / 11 destroyed) and hw290 against hw285 (441 / 421 / 518 hives, no grand fleets). What to see: "landed (dry), stays, no front" gone, "dry, nothing it can land" in its place and the leg hopping on; the density bound's effect on the spread (isolated seeds holding at size 3 until a hive lands within 20 ly - a slower or tighter spread than hw289's); grand fleets on every seed; 0 exceptions.
  **hw290 read at w2,250-2,365 (14:25):** 254 / 229 / 209 hives (census), grand fleets 21 / 25 / 9 sails, 17 / 42 / 27 worlds destroyed, "dry, nothing it can land" 14 / 23 / 14 - but "landed (dry), stays, no front" persists (90 / 176 / 95; Diti x106): `waitsInOrbit` passes a dry fleet (orbit done, so `readyToLand` says yes) and the pass then refuses the landing on the beachhead test ("Siege pass at Diti: no landing - 1433 troops would not outlast a counter-attack of 10873 (need 18122)"), so the stay tried again the next day. Fixed in source 14:30: after `landStaying`, dry with no front of ours on the world ends it ("dry, landing refused") and the leg moves on (`grand-fleet.md` 12).
  **hw290 end (14:58, all three to d3,800 at w3,810-3,817; 0 exceptions): SET A ON OPTION 1 + THE DENSITY BOUND = SET A'S BASELINE.** a AmaruDugas 439 hives (size 3,166; 45 strikes, 15 human worlds consumed, 283 worlds grown to 8), b PoseidonDeimos 439 (3,085; 76 strikes, 10 consumed, 267 to 8), c AresDaniels 453 (3,161; 55 strikes, 18 consumed, 254 to 8) against hw285 (set A, no grand fleets): 441 / 421 / 518 hives, 16 / 12 / 17 consumed, 316 / 98 / 318 to 8. Grand fleets 23 / 28 / 24 sails, 21 / 22 / 20 home, 2 / 6 / 4 lost, 17 / 42 / 49 worlds destroyed credited ("Hive Eradicated" 6 / 10 / 9); starve lines 11 / 11 / 21, held at the floor 0. The density bound (`densityRangeLY` 20) left the spread and the sizes where they were (0 worlds held at the floor, the hive count within hw285's range). hw291 (set B) had just started on this jar (15:01-15:03) and was stopped for the landing-refused build.

## 70. hw291-hw292 - the landing-refused fix (a dry stay moves on when the pass refuses its landing), random seeds from day 0 (2026-10-27)

- **hw291-hw292** (2026-10-27 15:05, jar 15:04:52 = round 60's build + the landing-refused fix; driver `scratchpad/seeds-hw174/run-seeds-20.ps1`, hw291 set B, hw292 set A, from day 0 `-Days 3800 -Snapshots 300`, watcher `watch-seeds-20.sh` + `check-grand.sh`, tasks ThreatIncSeeds20 / ThreatIncWatchSeeds20). Read hw291 against hw289 (set B, option 1 without the density bound: 277 / 339 / 479 hives at w3,165-3,651, 66 / 49 / 38 sails, 140 / 138 / 11 destroyed) and hw292 against hw290. What to see: "landed (dry), stays, no front" at most once a world (the "dry, landing refused" line after it, the leg hopping on); the cruise count and worlds destroyed against hw289; the density bound's effect on set B; 0 exceptions.
  **hw291 read at w1,844-2,248 (15:31): THE DRY-STAY LOOP IS GONE.** "landed (dry), stays, no front" 10 / 6 / 30, each followed by its "dry, landing refused" (10 / 6 / 30 - at most 2-4 on one world, one a visit), "dry, nothing it can land" 8 / 10 / 92; grand fleets 14 / 22 / 64 sails, 18 / 16 / 154 worlds destroyed (hw289 at w2,100-2,200: 25 / 32 / 22 sails); hives 165 / 175 / 175 (hw289 105 / 116 / 122 by the stale watcher); 0 exceptions (the 4 lines a game are vanilla's loading noise). The watcher quit in the relaunch gap ("batch ended" - no java.exe for a moment at 15:05) and was restarted as ThreatIncWatchSeeds20b.
  **hw291 end (16:17, a / c to d3,800 at w3,809 / 3,822, b to w3,660 at the cap; 0 exceptions): SET B ON THE LANDING-REFUSED JAR - GRAND FLEETS CRUISE ALL WAR LONG, THE SWARM STILL WINS.** a OceanPena 401 hives (size 3,078; 92 strikes, 40 human worlds consumed, 576 size-ups to 8), b ZhiFarah 324 (2,043; 56 strikes, 6 consumed, 298 to 8), c AphelionDysnomia 328 (2,001; 87 strikes, 16 consumed, 110 to 8) - against hw289 (277 / 339 / 479) and hw288 (371 / 468 / 489); at w2,500: 334 / 219 / 192 (hw289 216 / 251 / 330). Grand fleets 64 / 178 / 162 sails, 58 / 158 / 151 home, 6 / 12 / 8 lost, 76 / 148 / 388 worlds destroyed credited ("Hive Eradicated" 32 / 64 / 104; hw289 140 / 138 / 11). The dry stay: "landed (dry), stays, no front" 28 / 156 / 72, each with its "dry, landing refused" (one a visit), "dry, nothing it can land" 56 / 94 / 225, "holds the orbit over its front" 6 / 30 / 22; starve lines 30 / 50 / 32, held at the floor 0. hw292 (set A) was launching on this jar at 16:19 and was stopped for the pull the user asked for.

## 71. hw292-hw293 - the occupation + settings-review jar, random seeds from day 0 (2026-10-27)

- **hw292-hw293** (2026-10-27 16:20, jar 16:20:40 = 974cbaff, round 61's build merged with the other session's 33b2e18a: the Occupation (a landed Threat army occupies a human world - ownership stays, industries claimed one by one, the world reclaimable; `ThreatOccupation`, `docs/occupation.md`) and the settings review (LunaSettings.csv rewritten to 65 rows under seven headers; the cut knobs read settings.json - on THIS machine that moves marineCounterAttackMult 0.25 -> 1.0, reserveSurplusMult 1.5 -> 1.0, strikeTroopsPerPoint 20 -> 0 from the store's values to the json's; Luna migration 22 drops the retired keys). The user: "for next test please pull from main and rebuild first". Driver `scratchpad/seeds-hw174/run-seeds-21.ps1`, hw292 set A first, hw293 set B, from day 0 `-Days 3800 -Snapshots 300`, watcher `watch-seeds-21.sh` + `check-grand.sh`, tasks ThreatIncSeeds21 / ThreatIncWatchSeeds21. Read hw292 against hw290 (439 / 439 / 453 hives, 15 / 10 / 18 consumed, 23 / 28 / 24 sails) and hw293 against hw291. What to see: "has consumed its world" gone or rare (worlds occupied, not converted - the occupation's own lines instead), the hive count with no conquest conversions, grand fleets as before, 0 exceptions on the new classes (the Occupied* plugins, XStream aliases).
  **hw292 read at w1,980-2,220 (16:53): THE OCCUPATION RUNS, 0 EXCEPTIONS; HUMAN WORLDS ARE NO LONGER CONSUMED; GRAND FLEETS BARELY SAIL.** "has consumed its world" 0 / 0 / 0 (hw290 at the end 15 / 10 / 18); "Occupation: the swarm claims X on Y" 69 / 78 / 96 (Farming and Light Industry on Gilead, Tartessus and Yama; Fuel Production, Orbital Works and Refining on Sindria), "holds every district" 17 / 24 / 29, and the occupied worlds bud Infestation Swarms continually ("Occupation: Sindria buds Infestation Swarm ... FP" x109 on b, Yama x77 / Eventide x68 on c); no "no swarm could be built", "no alias" or "image not loaded" lines. Hives 136 / 171 / 165 (hw290 at w2,250-2,365: 254 / 229 / 209). Grand fleets 2 / 3 / 3 sails by w2,000-2,200 (hw290: 21 / 25 / 9): every faction musters on "hulls N of N FP" or "supplies N of N" (Nortia, Chicomoztoc, Mazalot, Tartessus, Ilm, Citadel Arcadia) where hw290's held on the outweigh test - the occupied home worlds feed the swarm instead of the navy, and the settings review's reserveSurplusMult 1.0 (the store's 1.5 no longer read) leaves less surplus. For the user: the occupation drains the factions that would sail.
  **hw292 end (17:40, the 75-minute cap at w2,946 / 2,945 / 3,144 - the games ran at 31-34 days a minute against ~50 before, the Infestation Swarm fleets loading the sim; 0 exceptions): THE OCCUPATION HOLDS THE CORE, THE SWARM IS SMALLER, THE NPC OFFENCE IS GONE.** a AmaruDugas 181 hives (size 894; 81 strikes, 24 size-ups to 8), b PoseidonDeimos 206 (1,356; 83 strikes, 48 to 8), c AresDaniels 252 (1,456; 77 strikes, 18 to 8) - hw290 (set A, the conversion jar) had 254 / 229 / 209 at w2,250-2,365 and 439 / 439 / 453 at d3,800 with 15 / 10 / 18 human worlds consumed; here 0 consumed, 35 / 43 / 45 distinct human worlds occupied ("the swarm claims" 117 / 111 / 152 industries, "holds every district" 68 / 87 / 106), Infestation Swarms budded 934 / 1,552 / 1,431, industries reclaimed 80 / 32 / 140 ("Orthrus reclaims Mining, 1 still claimed"). Grand fleets 3 / 3 / 3 sails and 6 / 13 / 13 worlds destroyed in ~3,000 days (hw290: 23 / 28 / 24 sails, 17 / 42 / 49) - every faction held on "hulls N of N FP" or "supplies N of N" at its base all war: the occupied home worlds feed the swarm, not the navy. Snapshots `save_<Sector>_<id>hw292[abc]d<war>` every 300 days to d2,859-3,0xx. hw293 (set B) follows on the same jar.

**hw293 STOPPED 18:17 (the user: "its invalid anyway") at w2,217 / ~2,100 / 2,427:** 194 / 172 / 204 hives, Infestation Swarms budded 490 / 486 / 568, grand fleets 12 / 10 / 2 sails, 0 exceptions - the same shape as hw292. Round 63 hw294 (set A) / hw295 (set B) from day 0 on THE HIVE POOL jar 18:19:09 (`docs/occupation.md` 6): one pool at a hive's rate, shifted between the ground and the orbit.

## 72. hw294 - round 63, THE HIVE POOL from day 0 (2026-10-27 18:20-19:39)

Set A on the hive-pool jar 18:19:09 (f1f78244), 75 minutes, 38-44 days a minute; hw295 (set B)
stopped before it ran, superseded by v3.

| game | war day | hives | worlds occupied / consumed | pool sends / buds / short / absorbs / up | grand fleet sails | exc |
| --- | --- | --- | --- | --- | --- | --- |
| hw294a | 3,691 | 332 | 48 / 0 | 1,927 / 1,184 / 347 / 1,023 / 86 | 6 | 0 |
| hw294b | 3,505 | 287 | 43 / 0 | 1,379 / 551 / 394 / 682 / 72 | 9 | 0 |
| hw294c | 3,821 | 381 | 43 / 0 | 1,879 / 546 / 343 / 759 / 74 | 3 | 0 |

- The pool runs clean and does what section 6 of `occupation.md` says: troops go down to a short
  front in small lots ("6 short"), one whole swarm rises against a force the standing swarms do
  not outweigh (124-254 FP against 200-240 FP over it), "cannot match" leaves the strata in the
  ground, quiet orbits absorb. Relief sorties fell from 5,972 (hw292) to 435-536.
- **Bug: the pool ate the navy.** `absorb` took ANY swarm Defend fleet over the world, strike
  fleets included ("Sindria absorbs 26 FP of First Strike"); over 3,700 days 682-1,023 absorbs
  turned the strike fleets defending occupied worlds into pools of up to 179,185 strata
  (Cibola, size 6, cap 12,800), budded back a top-up at a time. FIXED 19:40: the pool absorbs
  only swarms it budded (`ThreatOccupation.BUD_KEY`), and neither an absorb nor a re-embark
  takes it above the cap.
- Buds are top-ups to hostile x 1.25 above what stands, so one every ~150 days a world; not a
  drip, kept.

Round 64 hw296 (set A) / hw297 (set B) from day 0 on the v3 jar 19:40:43: BACK TO VANILLA
(`suppression-balance.md` 10) + the pool fix.

**hw296 (round 64, set A, v3 jar 19:40:43, capped 21:02 at w2,759-3,116, 37-41 days a minute):** 283 / 220 / 180 hives, 29 / 40 / 36 worlds occupied, 0 swarm bombardment lines (the swarm lands on arrival), 1 / 1 / 18 besieged-hive break-ups (Thrinakia against the Tri-Tachyon front), relief sorties 83 / 502 / 307, buds 42 / 81 / 60, grand fleet sails 8 / 6 / 12, 0 exceptions. **Miss:** hives razed, 0 sat bombs - NPC expeditions raze through the siege path (`liveSlice` / the abstract daily siege), the branch sat in `razePass`; `satBombFirst` added to the siege path (paid from the ordnance, only when enough stays to raze the rest). hw297 (set B) not run on that jar.

## 73. hw297 - round 65, the siege-path sat bomb (2026-10-27 21:02-)

Set B from day 0 on jar 21:02:26 (satBombFirst + the merged occupied-industry images), driver run-seeds-24.ps1 (ThreatIncSeeds24 / WatchSeeds24), launched by handover-23-24.sh the moment hw296 ended. Verify: "Sat bomb vs" lines from expeditions over hives (price = 3 days of the tac raze x 5), "disrupts N industries", the rest of the hive still razed after it; 0 exceptions.

**hw297 cap (22:17, w3,120-3,339):** 274 / 306 / 316 hives, 53 / 36 / 33 worlds occupied, sat bombs dropped 5 / 2 / 9 (held for ordnance 15 / 10 / 24), tac razes 36 / 35 / 53, relief sorties 336 / 321 / 317, grand fleet sails 5 / 4 / 19, 0 swarm bombardment, 0 exceptions. The siege-path sat bomb works; the swarm wins all three. Next: round 66 hw298 (set A) on the phase 1b cleanup + strike-lands jar (handover-24-25.sh).

## 74. hw298 - round 66, reabsorb + 1x120 patrol + 60-ship fleets (2026-10-27 23:01-)

Set A, TWO games (the user on the machine; three games x 3.6 GB left 585 MB of 16 GB), from day 0 on jar 23:00:49 = phase 1b cleanup + the unspawned strike lands on arrival + NPC sat bomb only where it disrupts + the user's three performance decisions (`performance.md` DECIDED). Verify: "stands down N swarm(s)" and "Occupation: X absorbs ... of <strike>" lines, strikes spawned as about half the fleets (hw297a 5-39), patrol census ~30 out at 120 FP (was ~60 at 30), days a minute late in the war above hw296's 20, 0 "Daily strike ... bombarded", 0 exceptions. Overnight: rounds 67-69 hw299 (set B) / hw300 (set A) / hw301 (set B), three games each, from handover-25-26.sh (ThreatIncSeeds26 / WatchSeeds26).

**Did the humans ever push the Threat off a world (the user, 23:10)?** Practically never: over the nine games of rounds 63-65, Threat landings destroyed 0-2 a game (all early, small), beachheads overrun 0-4, districts retaken 4-12 a game out of 130-210 taken; no occupied world was ever freed.

**First poll (23:17, w1,650-1,750):** hw298a 142 hives / hw298b 135, 0 mod exceptions (the two the
checker counts are vanilla ship-hull loading noise), 0 "Daily strike ... bombarded", stand-downs
4 / 15, absorbs 10 / 17, strikes spawn as 2-14 fleets (was 5-39), the patrol census 13-16 out at
2,100-2,400 FP (was ~60 fleets of 30). Grand fleet sails 4 / 12, sat bombs 0 / 1.
**Bug found (23:15):** "Athulf stands down 10 swarm(s), 14015 FP, quiet 10 d and the pool full (0
of 3200 strata)" (the line printed the pool, not `held`; it now prints both) - `standDown` ran on an EMPTY pool because `absorb` returned false (its per-tick
bite rounds below one hull), so ten swarms sailed home that should have become strata. FIXED
23:18: the stand-down runs only when the pool has less than one hull-worth of room
(`cap - held < strataOf(1)`); scratch javac clean; `handover-25-26b.sh` rebuilds the jar, commits
and starts rounds 67-69 on it when hw298 ends.

**hw298 cap (23:59, 58 minutes for two games; hw296's three took 75):**

| game | war day | hives | worlds the occupation touched | districts retaken | grand fleet sails | sat bombs | stand-downs / absorbs | late war d/min (w3,000-3,500) | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw298a | 3,495 | 309 | 32 | 17 | 6 | 1 | 40 / 55 | 28 | 0 |
| hw298b | 3,812 | 317 | 45 | 11 | 12 | 1 | 117 / 86 | 38 | 0 |

- Same war as hw296 (283 / 220 / 180 hives at w3,100-3,300 there; here 309 / 317 at w3,500-3,800)
  with a third fewer fleets: strikes spawn as 2-42 fleets (the 60-ship pack), the patrol census
  peaks at 43 out + 28 returning (was ~60 + 60 of 30 FP), 0 "Daily strike ... bombarded", 0 sat
  bombs wasted on hives they would not disrupt (1 dropped a game). Late-war rate 28-38 days a
  minute against hw296's 20 - but two games on the machine, not three; hw300 (three) is the
  like-for-like read.
- Humans retook 11-17 districts a game and freed no world (as rounds 63-65).
- The stand-down ran 40 / 117 times; the Athulf case (10 swarms home at 0 of 3,200) is the
  sub-hull-bite bug above, fixed in the jar the overnight rounds run on (00:00:03, 7290e50f).

**Round 67 hw299 LOST at launch (23:58-23:59):** the one-shot task `ThreatIncSeeds26` had been
created `/sc once /st 23:58` as a placeholder to be started by `schtasks /run`, and it fired
itself at 23:58:00 - a minute before hw298 ended - so hw299's three games launched beside hw298's
two, and the handover's kill at 23:59:16 took them with hw298. Driver 26 went on to hw300 (set
A, 00:00:08, on the rebuilt jar) and will run hw301 (set B); its watcher died waiting on hw299
(`watch-seeds-26b.sh` watches hw300-hw301 instead, task `WatchSeeds26b`). hw299's set B re-runs
as **hw302, round 70** (`run-seeds-27.ps1`, `handover-26-27.sh` starts it when hw301 ends).
Rule: a one-shot task meant for `schtasks /run` gets a far-future start date (`/sd 01.01.2030`),
never today's time.

## 75. hw300 - round 68, set A three games on the stand-down-gate jar (2026-10-28 00:00-01:16)

Set A (shifted: PoseidonDeimos / AresDaniels / AmaruDugas) from day 0 on jar 00:00:03 (7290e50f:
the performance jar + the stand-down gate), driver run-seeds-26.ps1, 76 minutes to the 3,800-day
cap with three games on the machine - the like-for-like read against hw296 (75 min to w3,100-3,300).

| game | war day | hives | worlds occupied | districts retaken | grand fleet sails | sat bombs | stand-downs / absorbs | late war d/min (w3,200-3,650) | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw300a | 3,808 | 260 | 34 | 6 | 18 | 1 | 37 / 37 | 20 | 0 |
| hw300b | 3,811 | 323 | 35 | 4 | 7 | 1 | 111 / 73 | 35 | 0 |
| hw300c | 3,817 | 394 | 51 | 13 | 7 | 8 | 180 / 213 | 41 | 0 |

- **Performance, like for like:** three games reach w3,800 in the 75 minutes hw296's three
  needed for w3,100-3,300 (about a fifth more war an hour); the late war runs 20-41 days a minute
  against hw296's 20. Strikes spawn as 3-74 fleets, the patrol census peaks at 44-48 out + 28-29
  returning (was ~60 + 60). Not the 3x the profile's fleet count suggested: the vanilla fleet AI
  cost is per fleet in range, and strikes still park 40+ fleets over a world for years.
- **The war itself is the same:** 260-394 hives, 34-51 worlds occupied, 4-13 districts retaken,
  no world freed, grand fleets sail 7-18 times and come home.
- **The stand-down gate works but found the next bug:** "holds 3756 of 3200, pool 0", "holds
  1675 of 3200, pool 180" - `held` counts the world's own buds above it, so a world "full" of its
  buds had no absorb room and `standDown` sent them to the hive. Fix 2c (01:12, `occupation.md`):
  a bud's own strata are added back to its room, the smallest swarm that fits is taken, parked
  strike fleets still need real room. Scratch javac clean; `handover-26-27b.sh` rebuilds the jar
  when hw301 ends and runs hw302 on it. hw301 (set B) runs on the gate jar meanwhile.
- hw300c dropped 8 sat bombs (the others 1): the siege-path sat bomb fires where the hive has
  industries to disrupt, and this game's targets had them.

## 76. hw301 - round 69, set B three games on the stand-down-gate jar (2026-10-28 01:17-02:33)

Set B (shifted: ZhiFarah / AphelionDysnomia / OceanPena) from day 0 on jar 00:00:03, driver
run-seeds-26.ps1's last round, 75 minutes to the cap.

| game | war day | hives | worlds occupied | districts retaken | grand fleet sails | sat bombs | stand-downs / absorbs | late war d/min (w2,900-3,900) | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw301a | 3,663 | 339 | 24 | 5 | 12 | 0 | 14 / 14 | 28 | 0 |
| hw301b | 3,137 | 284 | 44 | 12 | 19 | 0 | 30 / 29 | 13 | 0 |
| hw301c | 3,890 | 352 | 36 | 5 | 4 | 0 | 96 / 121 | 29 | 0 |

- Set B's read matches set A's (hw300): 284-352 hives, 24-44 worlds occupied, 5-12 districts
  retaken, no world freed, grand fleets sail 4-19 times and come home, 0 exceptions, 0 "Daily
  strike ... bombarded". hw297 (set B, the v3 jar) had 274 / 306 / 316 hives at w3,120-3,339.
- Late war 13-29 days a minute; hw301b is the slow one (w3,137 at the cap, 44 worlds occupied -
  the most fleets parked). The occupation's stand-downs ran 14-96 times, absorbs 14-121.
- No NPC sat bomb this round (hw300: 1 / 1 / 8): the siege path drops it only where the hive
  has industries to disrupt and the flotilla carries the price.

hw302 (round 70, the set B re-run of the lost hw299) follows on the absorb-room jar
(`handover-26-27b.sh`: kill, rebuild, commit, launch).

## 77. hw302 - round 70, set B three games on the absorb-room jar (2026-10-28 02:39-03:57)

Set B (OceanPena / ZhiFarah / AphelionDysnomia, the lost hw299's games) from day 0 on jar
02:39:18 (a9a25cd3: the gate jar + Fix 2c, a bud's own strata count as absorb room), driver
run-seeds-27.ps1, 75 minutes to the cap. The watcher stopped at 03:01 on a `nograndfleet` signal
(hw302a: no grand fleet sailed by w1,885 - six sailed by the cap); the figures are from the logs.

| game | war day | hives | worlds occupied | districts retaken | grand fleet sails | sat bombs | stand-downs / absorbs | late war d/min (w2,800-3,750) | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw302a | 3,806 | 368 | 47 | 9 | 6 | 0 | 144 / 255 | 28 | 0 |
| hw302b | 3,832 | 360 | 40 | 9 | 9 | 3 | 76 / 110 | 25 | 0 |
| hw302c | 3,422 | 301 | 34 | 5 | 21 | 2 | 57 / 57 | 21 | 0 |

- The absorb-room fix holds: absorbs now outnumber stand-downs (255 / 110 / 57 against 144 / 76
  / 57; hw301 on the gate jar 14 / 29 / 121 against 14 / 30 / 96), every stand-down line reads
  "holds >= cap" ("holds 3212 of 3200, pool 1939"; "holds 51200 of 51200, pool 48939" on
  Chicomoztoc, size 8), none at an empty pool. Pools of a quiet size-8 world reach the cap
  (51,200 strata) from the strike fleets parked over it - the user's "reabsorb so they help grow
  the colony".
- The war: 301-368 hives (set B's best yet: hw297 274-316, hw301 284-352), 34-47 worlds
  occupied, 5-9 districts retaken, no world freed, grand fleets sail 6-21 times and come home, 0
  exceptions, 0 "Daily strike ... bombarded". Late war 21-28 days a minute.

**Overnight 2026-10-27/28 in one line:** four rounds (hw298 two games, hw300 / hw301 / hw302
three each, 11 games) on the performance jar and its two occupation fixes - 258-394 hives at
w3,400-3,900 in 75 minutes (hw296: w3,100-3,300), late war 13-41 days a minute (was 20), 0
exceptions, no world ever freed, grand fleets sail and come home. hw299 was lost to a self-firing
one-shot task (section 74) and re-run as hw302.

## 78. hw303 - round 71, THE DRIBBLE: reliefBringsAll from the hw302 snapshots (2026-10-28 08:13-)

The user's reading of section 77's Cibola trace (facts, 2026-10-28): "the bug is the dribble. All
marines available should be brought". Built as `reliefBringsAll` (jar 08:12:49): the relief
draws everything every donor holds above its floor, staging banks included. hw303a = hw302a's
day-1,293 snapshot (OceanPena), hw303b = hw302b's day-1,263 (ZhiFarah), 1,500 days, two games,
driver run-seeds-28.ps1, watcher ignores `nograndfleet`. Read: relief convoys' sizes ("Relief
pooled ... (need was N)"), districts retaken, worlds freed, and what the swarm's pool does
against a landing of thousands (the counterGap refill at 400 a day).

**hw303 cap (08:41, 1,500 days in 27 minutes, two games):**

| game | war day | hives | relief passes | marines pooled, median / max a pass / total | districts taken / retaken | beachheads overrun | worlds freed | defender pushes | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw303a | 2,800 | 220 | 227 | 712 / 4,999 / 185,616 | 76 / 11 | 0 | 0 | 652 | 0 |
| hw303b | 2,779 | 251 | 208 | 822 / 7,204 / 193,339 | 65 / 9 | 3 | 0 | 835 | 0 |

- **The dribble is gone:** a relief pass pools 700-800 marines at the median and up to 7,204
  (Yama, 11 convoys in one pass); 185-193k marines reached invaded worlds in 1,500 days, against
  13,887 at Cibola over a whole 3,800-day game before.
- **The worlds still do not come back:** 9-11 districts retaken against 65-76 taken, no world
  freed. The defenders pushed 652 / 835 times, every push logged at the band's edge (-0.10 to
  -0.12: the flip logs at the crossing) and every one dug back in.
- **Yama, the clean case (hw303b):** 7,204 landed, 6,736 on hand a month later against an army
  of 6,651 with its pool at 0 and 4,794 short of its own want. One push at -0.10, then dug in;
  the marines bled 6,736 -> 5,575 -> 4,498 -> 3,648 -> 2,970 -> 2,467 over six months while the
  army fell 6,651 -> 5,386 and the pool sent 18-23 a day. By heads the defenders led; by the
  line's force (veterancy up to x2 and half losses, cover 1.5, the doctrine's band) they did not.
  The front's level is not logged, so the veterancy weight is inferred from the knobs
  (`npcLandingVeterancy` 0.15 at every reinforcement, XP earned per district taken: 65-76 a
  game to the humans' 9-11), not measured.
- The user's answer (09:00): a new plan - the swarm CONSUMES each claimed industry (progress
  shown like construction, the industry removed when eaten, no more troops from it; a world with
  nothing left is abandoned for the next) - under discussion (after-effects listed in chat:
  the builder must restore consumed industries, Population / Spaceport never eaten, military
  last, deciv hold outlives the occupation, lift-off = the pool sails as a strike).

## 79. hw304 - round 72, CONSUMPTION from the hw302 snapshots (2026-10-28 09:30-)

The user's plan after section 78 (facts DECISION 09:30): the swarm CONSUMES each claimed industry over
its build time and removes it, military last, no lump reward, as many at once as districts held; a
world with nothing left to claim is left (the pool and troops re-embark for the nearest hive) and the
owner's builder restores what was eaten, quickest first. Built 09:28 (jar 09:28:55, 0e343617;
`occupation.md` 7). hw304a = hw302a d1,293 (OceanPena), hw304b = hw302b d1,263 (ZhiFarah), 1,500 days,
two games, driver run-seeds-29.ps1. Read: industries consumed and the clocks ("has consumed"), worlds
gutted and left ("lifts off"), the builder's restores, districts taken / retaken, exceptions.

**hw304 VOID (09:35, stopped at war day ~1,450):** every occupation lifted off within 60-120 days with "0 industries consumed, nothing left to claim" (Athulf, Tigra City, Derinkuyu, Orthrus) or after the military alone (Yama: Ground Defenses, then off - its Farming, Light Industry, Refining and Heavy Industry claims of hw302b dropped at load). Cause: the plugins' `isBuilding` true made vanilla read a consumed producer as not functional and clear its supply, `producers` filtered it out as "no supply", the tick dropped the claim as no longer claimable, and `next` found only the military. What worked: the clocks and removals (Ground Defenses at 60 d, Patrol HQ 60, Heavy Batteries 90), the lift-off fleets (564-1,508 FP bound for the nearest hive), the restores (Ilm, Raesvelg, Yama) and the holds. **Fix 1 (jar 09:37:17):** the Occupied plugins override `isFunctional` (disrupted / vanilla-building / upgrading only), and `producers` keeps a claimed producer whatever its live supply reads. hw305 = round 73, the same snapshots.

## 80. hw305 - round 73, CONSUMPTION fix 1 from the hw302 snapshots (2026-10-28 09:40-)

hw304 re-run on jar 09:37:17 (fix 1): hw305a = hw302a d1,293, hw305b = hw302b d1,263, 1,500 days, two
games, driver run-seeds-30.ps1. Read: producers consumed (not only the military), lift-offs with a count,
restores, districts retaken, the lifted swarms' fate.

**hw305 cap (10:10, 1,500 days in 27 minutes, 55 d/min, two games, jar 09:37:17 = fix 1 only):**

| game | war day | hives | consumed | lift-offs (industries eaten: n) | restores / holds | claims / reclaims | occupied / retaken | re-landings (< 180 d) | lifted FP / re-banked | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw305a | 2,804 | 247 | 89 | 29 (0: 2, 1: 4, 2: 7, 3: 5, 4: 7, 5: 3, 6: 1) | 32 / 57 | 106 / 10 | 19 / 10 | 12 (5) | 22,859 / 14,601 | 0 |
| hw305b | 2,771 | 253 | 123 | 43 (0: 2, 1: 4, 2: 10, 3: 10, 4: 11, 5: 2, 6: 4) | 38 / 95 | 156 / 20 | 28 / 20 | 17 (5) | 25,221 / 14,741 | 0 |

- **The cycle works:** a landing claims, eats the producers in id order over their build times
  (Mining 17 / 22, Orbital Works 13 / 19, Light Industry 10 / 10, Farming 8 / 8, Heavy Industry 5 / 10,
  Refining 3 / 8, Fuel Production 2 / 2, Aquaculture 1 / 0), then the military (Ground Defenses 10 / 10,
  Patrol HQ 9 / 10, Heavy Batteries 7 / 14, Military Base 4 / 8, High Command 0 / 1), and lifts off -
  29 / 43 worlds left in 1,500 days against 0 worlds freed in hw303. The pool and troops sail as one
  Infestation Swarm bound for the nearest hive: 14.6k / 14.7k FP re-banked ("Ledger: Infestation
  Swarm home") of 22.9k / 25.2k lifted, the rest in flight at the cap or lost on the way.
- **The humans rebuild:** 32 / 38 restores (mining 8 / 11, patrolhq 5 / 5, grounddefenses 5 / 6,
  lightindustry 5 / 4, farming 4 / 6, heavyindustry 2 / 0, heavybatteries 2 / 3, refining 0 / 1,
  militarybase 0 / 1, aquaculture 1 / 0), 57 / 95 holds ("holds N supplies to restore X") where the
  price waited on supplies.
- **The swarm is not weaker for it:** 247 / 253 hives at d2,800 against hw303's 220 / 251.
- **Re-landings at gutted worlds:** 12 / 17, five a game within the 180-day gutted hold (+3, +19 days:
  strikes already in flight when the swarm lifted off - they land, take a district, find nothing and
  lift off again; the rest 230-1,143 days later, the world restored). Open: an in-flight strike could
  re-target.
- **Two lift-offs a game with 0 eaten** (Tigra City with its Orbital Works under construction and
  nothing else) - fix 3 counts a building producer and the pickers skip a world with nothing to eat.
- The parallel cap (`consuming` <= `strataHeld`) could not be read from the dumps: the validation
  copies hold only the first three monthly dumps (09:39-09:41) - to look at. Districts retaken 10 / 20
  as before (the line's force terms, unchanged).
- Fixes 2 + 3 (no Building label, the rebuild rule, building producers count, no strike for nothing,
  buds re-banked) built as jar 10:10:43; **hw306 (round 74)** on it from 10:11, the same snapshots.

## 81. hw306 - round 74, CONSUMPTION fixes 2 + 3 from the hw302 snapshots (2026-10-28 10:11-10:34)

Jar 10:10:43 (035d4e6b): no "Building" label, THE REBUILD RULE (a released claim rebuilds from where
it was eaten), building producers count, no strike for nothing, buds re-banked. Same snapshots as
hw305, 1,500 days, two games, driver run-seeds-31.ps1.

| game | war day | hives | consumed | lift-offs (eaten: n) | restores / holds | claims / reclaims / rebuilds | occupied / retaken | re-landings (< 180 d) | lifted FP / re-banked | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw306a | 1,622 (HUNG) | 134 | 32 | 9 (1: 1, 2: 4, 3: 1, 4: 3) | 2 / 2 | 44 / 1 / 1 | 5 / 1 | 6 (6) | 4,129 / 1,705 | 0 |
| hw306b | 2,768 | 217 | 91 | 31 (0: 2, 1: 2, 2: 4, 3: 8, 4: 9, 5: 3, 6: 3) | 26 / 53 | 127 / 20 / 12 | 23 / 20 | 16 (6) | 22,362 / 16,373 | 0 |

- **The rebuild rule fires** (hw306b: 12 of 20 reclaims had been eaten into): "Ilm reclaims Mining
  ... rebuilding from 15% eaten, 9 days to rebuild", "Athulf reclaims Heavy Industry ... 72% eaten, 87
  days" - the eaten share of the build time, vanilla's own build, no price.
- **hw306b = hw305b's shape:** 91 consumed (Heavy Industry 13, Mining 12, Orbital Works 11, Heavy
  Batteries 9, Ground Defenses 9, Light Industry 8, Farming 8, Refining 7, Patrol HQ 6, Military Base 4,
  Fuel Production 3), 31 worlds left, 26 restores + 53 holds, 20 districts retaken, 16.4k of 22.4k
  lifted FP re-banked, hives 217 at d2,768 (hw305b 253, hw303b 251 - one game's variance or the
  swarm's own strata leaving on every lift-off: to watch over more seeds). Two empty-handed landings
  (Lost Astropolis: a strike in flight in the snapshot).
- **hw306a HUNG at campaign day 325 (war 1,622) at 10:19** after the d1,620 snapshot: the clock
  stood through three nudges, no exception, the last log lines ordinary (a grand fleet muster, a
  budding). The only earlier hang on record is hw296 (2026-10-27). Re-run as **hw307a** (round 75, the
  same snapshot, 10:52) to see whether it repeats on this jar.

## 82. hw307a - round 75, the hung game re-run (2026-10-28 10:57-11:20)

hw306a's snapshot (hw302a d1,293) on the same jar 10:10:43, alone, 1,500 days (a first launch at
10:52 found no game window - the hung hw306a instance was still up - and was relaunched at 10:57).

| game | war day | hives | consumed | lift-offs (eaten: n) | restores / holds | claims / reclaims / rebuilds | occupied / retaken | re-landings (< 180 d) | lifted FP / re-banked | d/min | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw307a | 2,798 | 241 | 121 | 41 (0: 1, 1: 1, 2: 10, 3: 10, 4: 10, 5: 6, 6: 3) | 48 / 57 | 169 / 27 / 17 | 27 / 27 | 27 (10) | 23,366 / 13,744 | 74 | 0 |

- **No hang:** 1,500 days in 20 minutes through the day the hw306a instance froze. The freeze is not
  reproducible from the same snapshot on the same jar - a one-off (the second on record after hw296),
  not a loop in the consumption code. Noted, not chased; a third would be.
- **The parallel cap holds:** 52 monthly dumps, 368 front rows, `consuming` never above `strataHeld`
  (held 1: 1 eaten at once; held 3: 1-2; held 5: 1-2; the oldest claims, military waiting on the
  producers). At the end 27 worlds carry 1-6 consumed industries not yet restored, 7 are gutted.
- **The cycle, a game's worth:** 121 consumed (Mining 20, Orbital Works 15, Light Industry 14, Heavy
  Industry 14, Ground Defenses 11, Heavy Batteries 10, Farming 10, Refining 8, Patrol HQ 8, Military
  Base 5, Fuel Production 3, Aquaculture 2, High Command 1), 41 lift-offs, 48 restores + 57 holds, 17
  rebuilds from the retaken districts, 27 re-landings (Athulf eaten and left five times; 10 within the
  180-day hold from strikes in flight). Hives 241 (hw305a 247).
- Open for the user: the swarm's own strata leave on every lift-off (23.4k FP lifted, 13.7k re-banked,
  the rest in flight or lost) - the hive count is level with hw303's, so the drain is not biting yet;
  the in-flight strikes on gutted worlds (a re-target on arrival would save them); the unconfirmed
  defaults (Population / ports never eaten, consume time = build time, 180-day hold).

## 83. hw308 - round 76, day-0 seeds on the consumption jar; THE HANG FOUND (2026-10-28 11:23-12:26)

Set B from day 0 on jar 10:10:43 (fixes 1-3), 3,800 days, 75 minutes, driver run-seeds-33.ps1. Stopped at
12:26 (a and c at war ~3,100-3,200, a mid-run read) to build fix 4; hw309 never ran.

| game | war day | hives | consumed | lift-offs | restores | claims / reclaims / rebuilds | occupied / retaken | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw308a | 3,197 | 170 | 93 | 31 | 42 | 125 / 16 / 7 | 13 / 16 | 0 |
| hw308b | 1,296 (HUNG 11:43) | 93 | 0 | 0 | 0 | 2 / 0 / 0 | 0 / 0 | 0 |
| hw308c | 3,061 | 260 | 156 | 54 | 37 | 217 / 34 / 14 | 40 / 34 | 0 |

- **The hang is ours, and found.** hw308b froze at campaign day 1,272 (war 1,296) right after a
  snapshot save, as hw306a had (campaign day 325 / war 1,622). A `jstack` of the three games (the
  bundled jre is OpenJDK 17, so JDK 17's jstack attaches) showed a and c in vanilla's fleet AI and b's
  campaign thread RUNNABLE in both dumps with 1,020 threatinc frames repeating:
  `ThreatOccupation.producers` -> `OccupiedLightIndustry.isBuilding` -> `ThreatOccupation.consuming`
  -> `active` -> `producers` ... Fix 3a had made `producers` ask `ind.isBuilding()` of an unclaimed
  industry with no supply; the Occupied plugins' override answers through `consuming`, which lists
  the active claims, which lists the producers. The `StackOverflowError` was caught by `consuming`'s
  `catch (Throwable)`, so no exception was logged and the tick began again from the next industry -
  a loop with no end, the clock standing. It fires only when an unclaimed producer has an empty
  supply read at the tick (a Military Base or Ground Defenses out of the producers list, a disrupted
  industry, a fresh build), which is why hw307a's re-run did not reproduce it.
- **Fix 4 (12:26, jar 12:26:44, a1be8feb):** `producers` and `release` read vanilla's own building
  flag through `OccupiedIndustry.underConstruction()` (each Occupied plugin returns
  `super.isBuilding()`), never the override; `consuming` rethrows a `StackOverflowError` instead of
  swallowing it. **hw310 / hw311 (rounds 78-79)** re-run the day-0 seeds on it from 12:27.
- a and c, to the stop: the cycle as in hw305-hw307 (93 / 156 consumed, 31 / 54 lift-offs, 42 / 37
  restores, 16 / 34 districts retaken), hives 170 / 260 at d3,100-3,200 - set B's spread as before.

## 84. hw310 - round 78, day-0 seeds on the fix-4 jar: NO HANG (2026-10-28 12:27-13:47)

Set B from day 0 on jar 12:26:44 (fix 4, the recursion), 3,800 days, 75 minutes, driver
run-seeds-34.ps1 (its hw311 round was not started: the lump build took its slot).

| game | war day | hives | consumed | lift-offs | restores | claims / reclaims / rebuilds | occupied / retaken | d/min | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw310a | 3,755 | 328 | 191 | 78 | 61 | 247 / 34 / 17 | 55 / 34 | 47 | 0 |
| hw310b | 3,648 | 288 | 98 | 31 | 56 | 153 / 43 / 29 | 20 / 43 | 45 | 0 |
| hw310c | 3,812 | 342 | 207 | 100 | 31 | 221 / 11 / 6 | 57 / 11 | 48 | 0 |

- **No hang in three games over the full 3,800 days** (hw308b and hw306a froze at war 1,296 and
  1,622) - fix 4 holds; the three ran to the 75-minute cap or the day count together.
- The cycle at scale, a full war: 98-207 industries consumed, 31-100 lift-offs, 31-61 restores,
  11-43 districts retaken; hives 288-342 at d3,650-3,800 (hw300-hw302 on the old occupation:
  258-394). The swarm is not weaker for leaving gutted worlds.
- **hw312 / hw313 (rounds 80-81)** re-run the day-0 seeds on the LUMP jar 13:47:52 (section 8 of
  `occupation.md`: nothing while the swarm chews, the stream's worth the day an industry is eaten).

## 85. hw312 - round 80, day-0 set B on the LUMP jar (2026-10-28 13:48-15:02)

Jar 13:47:52 (8e9d7e8b, `occupation.md` 8: nothing to the pool while the swarm chews, the stream's
worth the day an industry is eaten). Same seeds, same shift and same days as hw310 (fix 4, the
stream) - the only change between the two rounds is the lump.

| game | war day | hives (hw310) | consumed (hw310) | lift-offs | restores (hw310) | retaken (hw310) | lumps / capped | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw312a | 3,802 | 349 (328) | 217 (191) | 82 | 90 (61) | 71 (34) | 217 / 39 | 0 |
| hw312b | 3,826 | 274 (288) | 132 (98) | 54 | 66 (56) | 70 (43) | 132 / 20 | 0 |
| hw312c | 3,820 | 344 (342) | 158 (207) | 67 | 77 (31) | 60 (11) | 158 / 43 | 0 |

- **The lump fires as designed:** 507 payments, 280k of 335k troops' worth paid (84%; the rest cut at
  the pool cap on small worlds - 102 of the 507 capped). By industry: Orbital Works 74 x (66k of 79k),
  Mining 96 x (29k of 42k), Heavy Batteries 64 x (32k of 41k), Heavy Industry 40 x (34k of 37k),
  Military Base 34 x (23k of 28k), Light Industry 42 x (23k of 27k), Refining 31, Farming 34, Ground
  Defenses 33, Patrol HQ 29, Fuel Production 12, High Command 8, Aquaculture 8, Lion's Guard HQ 2.
- **The timer works on the ground, the war is unchanged:** districts retaken 71 / 70 / 60 against
  34 / 43 / 11 on the stream, restores 90 / 66 / 77 against 61 / 56 / 31 - and hives 349 / 274 / 344
  against 328 / 288 / 342, the swarm's end state the same. (MISREAD, corrected 16:30: the first cut of
  this read said "hives 144 / 120 / 176, halved" - that was the watcher's last figure at war ~1,800,
  where it had stopped on a grandidle signal at 14:10, carried by check-hw288.sh's hives field. The
  census line of the log ("Census: threat hives N") is the end state; the check script reads it now.)
- 0 exceptions, no hang, 47-48 d/min.

## 86. hw313 - round 81, day-0 set A on the LUMP jar (2026-10-28 15:02-16:23)

Same jar 13:47:52, set A (Amaru Dugas / Poseidon Deimos / Ares Daniels), 3,800 days. No day-0 round
of the stream consumption exists for set A (hw309 / hw311 never ran), so the comparison is hw300-hw302
(the endless occupation): 260-394 hives, 4-13 districts retaken.

| game | war day | hives | consumed | lift-offs | restores | claims / reclaims / rebuilds | occupied / retaken | lumps | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw313a | 3,646 | 303 | 157 | 59 | 22 | 256 / 59 / 25 | 37 / 59 | 157 | 0 |
| hw313b | 3,810 | 343 | 62 | 13 | 32 | 133 / 42 / 20 | 18 / 43 | 62 | 0 |
| hw313c | 3,673 | 350 | 205 | 76 | 69 | 318 / 71 / 37 | 58 / 71 | 205 | 0 |

- **Set A reads as set B did:** the lump fires (424 payments, 230k of 283k worth paid), districts
  retaken 59 / 43 / 71 (hw300-hw302: 4-13), restores 22 / 32 / 69, hives 303 / 343 / 350 (hw300-hw302:
  260-394). The humans fight back on the ground many times more than under the old occupation and the
  swarm's spread is what it was. 0 exceptions, no hang.
- **Six games on the lump, the verdict:** the chew window is a real timer (retaken 43-71 a game against
  11-43 on the stream and 4-13 on the endless occupation) and costs the swarm nothing at the sector
  level (hives 274-350 against 288-342 / 260-394). Nothing to tune from the data; the open items stand
  (lift-off strata drain, in-flight strikes on gutted worlds, the unconfirmed defaults).
- The watcher stopped at 14:10 in hw312 on a `grandidle` signal (5 grand fleets sailed, 0 legs done by
  war 1,786 - read on each time since hw284) and never watched hw313; `grandidle` joins the ignore list.

## 87. hw314-hw315 - rounds 82-83, day-0 seeds on the merged jar 22:29:54 (2026-10-28 22:31-)

The general seed test after the pull (the user: "pull and build jar then run general seed test
monitoring the recent changes in particular"). Local main fast-forwarded 2b332641 -> fece9daa (fourteen
commits from the other machine), jar rebuilt here 22:29:54. Driver `run-seeds-36.ps1`, hw314 set B
(OceanPena / ZhiFarah / AphelionDysnomia), hw315 set A, from day 0 `-Days 3800 -Snapshots 300`, 75
minutes a round; watcher `watch-seeds-36.sh` + `check-grand.sh` (`grandidle` on the ignore list);
tasks ThreatIncSeeds36 / WatchSeeds36 (`/sd 01.01.2030`, `/run`).

What the jar carries beyond hw312 / hw313's lump jar, all "untested" on commit - the recent changes
to read for:
- the share rule (`ThreatGroundFronts.lineRateOf`: a pusher gains covered force x its share of the
  field, the other's push subtracted), pressure breaks cover (`coverPressure`), the bleed-out doctrine
  (`pushPaysOff` - NPC and swarm push while the next district comes before the force bleeds out);
- manned defences (`mannedGarrison`: ground defence counts as far as armed marines man it, 20 points
  a marine; `ThreatReserves.floor` keeps the manning need at home) - NPC colonies short of marines
  now fall faster; the effect scales with what stands of a consumed / rebuilding structure;
- consumption fixes 5 and 6 (military claims consume in free slots; `releaseAll` on the last district
  retaken), the occupation's army rising against the force over it (spare troops off the front);
- a hostile station over the swarm's front makes the next strike an expedition (`stationOverFront`).

Read against hw312 (set B) / hw313 (set A): hives 274-350, consumed 62-217, lift-offs 13-82, restores
22-90, retaken 43-71, 0 exceptions. What to see: districts taken and retaken at a different pace (the
share rule and manned defences both move the line), "Front collapsed" / "Threat ground victory" counts,
expeditions over stations, the hive count unchanged, 0 exceptions on the new paths.

**Mid-run read 23:00 (war ~2,100, 0 exceptions, hives 146 / 148 / 187):** the cycle runs (consumed
83 / 108 / 152, retaken 45 / 75 / 56 already - hw312 reached 60-71 at d3,800), the lump fires,
relief pools, the dig-in doctrine fires ("Threat front at X digs in: the push does not pay (line
-0.20..-0.25)" - the dug-in line with the defenders pushing at parity, as the share rule gives).
**THE FLAP:** the swarm's front flaps push / dig in every half-day tick at parity - Sphinx 50 dig-ins
in 130 days, Cibola 27, Ancyra 14, Derinkuyu 11 in hw314a (221 lines by w2,100), Laicaille 8 in b,
none past 5 in c; `orderPush` / `orderEntrench` wipe the push progress each flip, so the front paid
push losses and spent its cover for nothing and the garrison retook Sphinx. Cause: in
`doctrinePushes` "push rate <= 0 -> push, it slows a loss" and "rate > 0 but the push does not pay
-> dig in" sit a hair apart at parity. FIX a2261df6 (source only, hysteresis: a pushing side keeps a
push that slows a loss, a dug-in side resumes only when the push pays; both doctrines). The round
runs on unchanged; `handover-36-37.sh` (task HandoverSeeds37) rebuilds the jar when round 36 is
done, commits it and runs **hw316 (set B) / hw317 (set A)** as rounds 84-85 on it. Read hw316
against hw314: dig-in lines a handful a world, Sphinx-like worlds consumed or lifted off rather
than retaken by flapping; the rest unchanged.

**hw314 END (23:52, set B, 75 min; hw312 in brackets - same seeds, the lump jar):**

| game | war day | hives | consumed | lift-offs | restores | claims / reclaims / rebuilds | retaken | dig-ins (worlds 5+) | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw314a | 3,453 (3,802) | 239 (349) | 77 (217) | 20 (82) | 36 (90) | 202 / 107 / 58 | 83 (71) | 237 (5) | 0 |
| hw314b | 3,824 (3,826) | 295 (274) | 86 (132) | 23 (54) | 59 (66) | 261 / 162 / 84 | 134 (70) | 117 (3) | 0 |
| hw314c | 3,816 (3,820) | 310 (344) | 179 (158) | 54 (67) | 98 (77) | 396 / 207 / 108 | 170 (60) | 296 (10) | 0 |

- **The ground war doubled on the human side:** districts retaken 83 / 134 / 170 against hw312's
  71 / 70 / 60, reclaims 107-207, restores 36-98 (hw312 66-90). Consumed fewer in a and b (77 / 86
  against 217 / 132), more in c (179 against 158); lift-offs 20-54 (hw312 54-82). The swarm's spread
  at the end of the day count is inside the band (b 295 vs 274, c 310 vs 344); a ran slowly (100k
  log lines, war 3,453 at the 75-minute cap, 239 hives at that day - not comparable).
- **The flap is in every game** (dig-in lines 237 / 117 / 296, five / three / ten worlds past 5),
  so the read mixes three things: the share rule, manned defences, and swarm fronts freezing at
  parity. hw316 (set B on the hysteresis jar) separates the flap's share.
- Human landings on hives: 68-117 fronts deployed, 9-16 ground victories, 0 collapses; the lump
  fires on every consumption (77 / 86 / 179 payments); grand fleets 22 / 33 / 42 sails, 0-3 lost;
  0 exceptions, no hang.

**hw315 END (01:13, set A, 75 min; hw313 in brackets - same seeds, the lump jar):**

| game | war day | hives | consumed | lift-offs | restores | claims / reclaims / rebuilds | retaken | dig-ins (worlds 5+) | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw315a | 3,808 (3,646) | 244 (303) | 155 (157) | 39 (59) | 70 (22) | 373 / 213 / 113 | 183 (59) | 246 (12) | 0 |
| hw315b | 3,601 (3,810) | 301 (343) | 141 (62) | 42 (13) | 69 (32) | 393 / 240 / 126 | 208 (43) | 275 (9) | 0 |
| hw315c | 3,814 (3,673) | 318 (350) | 212 (205) | 72 (76) | 79 (69) | 489 / 253 / 120 | 238 (71) | 278 (10) | 0 |

- **Set A reads as set B did, harder:** districts retaken 183 / 208 / 238 against hw313's 59 / 43 /
  71 (three to five times), restores 69-79 against 22-69; the swarm's hives 244 / 301 / 318 against
  303 / 343 / 350 - the spread down a tenth to a fifth, where set B's stayed inside the band. The flap
  is in every game (246-278 dig-in lines, 9-12 worlds past 5). Consumed 141-212 (hw313 62-205).
- hw315b ran slowly (war 3,601 at the cap) under a vanilla sound.C "Unable to load ... .ogg" spam
  (455k lines of it in `exc-hw315b.txt`, the files present on disk - a vanilla read failure; the game
  ran on, 0 mod exceptions). The watcher tripped on it at w0 and stopped; `watch.sh` now filters
  sound.C from the exc signal (ce7ade56).
- 0 exceptions, no hang. **The flap costs the swarm** is the hypothesis hw316 / hw317 test: the
  jar 01:15:03 (320a8199, the hysteresis) launched hw316 (set B) at 01:15 from `handover-36-37.sh`.

**hw316 mid-run read 01:40 (set B on the hysteresis jar, war ~1,550): THE FLAP STANDS.** Dig-in
lines 81 / 96 / 8, four / four / one worlds past 5 - Eldfell 31 in 70 days, daily, as Sphinx was.
The hysteresis closed the sign gap but the bleed-out test alternates by itself: pushing spends the
cover that made the push pay (`coverStep`), digging in regrows it, and `effectiveStrength` carries
the ramp. FIX 2, THE DWELL: a stance the doctrine chose holds `doctrineDwellDays` (10, new knob)
before the doctrine looks again - both ticks, `GroundFront.doctrineDaysLeft` /
`defenderDoctrineDaysLeft`. Source only (the jar is hw316's); `handover-37-38.sh` (task
HandoverSeeds38) rebuilds when round 37 is done and runs **hw318 (set B) / hw319 (set A)** as
rounds 86-87 on it. hw317 (set A) runs on the hysteresis jar as planned, a second read of it.

**hw316 END (02:31, set B on the hysteresis jar 01:15:03; hw314 / hw312 in brackets):**

| game | war day | hives (hw314 / hw312) | consumed (hw314) | lift-offs | restores | retaken (hw314 / hw312) | dig-ins (worlds 5+, worst) | grand sails | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw316a | 3,820 | 345 (239 at w3,453 / 349) | 188 (77) | 94 | 39 | 102 (83 / 71) | 818 (20, Eldfell 123) | 2 | 0 |
| hw316b | 3,831 | 202 (295 / 274) | 138 (86) | 37 | 75 | 127 (134 / 70) | 532 (18, Citadel Arcadia 97) | 54 | 0 |
| hw316c | 3,810 | 333 (310 / 344) | 175 (179) | 61 | 110 | 144 (170 / 60) | 749 (25, Derinkuyu 125) | 28 | 0 |

- **The hysteresis moved the flap, it did not stop it:** dig-in lines 818 / 532 / 749 against hw314's
  237 / 117 / 296, on 18-25 worlds. With the sign gap closed the front now flaps on the bleed-out
  test alone (cover spent pushing, regrown dug in), on more worlds than before.
- The war's shape under it: the swarm consumed more in a and b (188 / 138 against 77 / 86), hives a
  345 (hw312's 349) and c 333, b 202 - a low read with 54 grand-fleet sails and 30 human victories
  on hives (hw314b 33 sails, 9); retaken 102 / 127 / 144, between hw312's and hw314's.
- hw316a: 2 grand fleet sails and 0 human victories all war (hw314a 22 / 10) - seed variance to
  watch on hw318a. 0 exceptions, no hang.
- hw317 (set A) started 02:32 on the same jar; **hw318 / hw319 on THE DWELL jar** follow from
  `handover-37-38.sh` (~03:50).

**hw317 END (03:53, set A on the hysteresis jar; hw315 / hw313 in brackets):**

| game | war day | hives (hw315 / hw313) | consumed (hw315) | lift-offs | restores | retaken (hw315 / hw313) | dig-ins (worlds 5+) | grand sails | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw317a | 3,818 | 299 (244 / 303) | 177 (155) | 117 | 26 | 109 (183 / 59) | 813 (19) | 3 | 0 |
| hw317b | 3,809 | 259 (301 / 343) | 144 (141) | 56 | 58 | 134 (208 / 43) | 591 (15) | 12 | 0 |
| hw317c | 3,811 | 344 (318 / 350) | 139 (212) | 47 | 69 | 134 (238 / 71) | 960 (26) | 17 | 0 |

- As hw316: the flap moved onto the bleed-out test (591-960 dig-in lines, 15-26 worlds), retaken
  109-134 (hw315 183-238, hw313 43-71), hives 299 / 259 / 344 (hw315 244 / 301 / 318). 0 exceptions.
- Grand fleets sailed 3 / 12 / 17 times (hw315 40 / 26 / 11) - the human offence is quieter on
  this jar in a and b of both sets; open, read on hw318 / hw319.

## 88. hw318-hw319 - rounds 86-87, day-0 seeds on THE DWELL jar 03:54:27 (2026-10-29 03:54-)

Jar 03:54:27 = 925e6424 (e81406e0 THE DWELL `doctrineDwellDays` 10 + a2261df6 the hysteresis on
fece9daa), launched by `handover-37-38.sh` the moment round 37 ended; driver `run-seeds-38.ps1`,
hw318 set B, hw319 set A, from day 0 `-Days 3800 -Snapshots 300`, watcher `watch-seeds-38.sh`.
Read hw318 against hw316 (set B, hysteresis alone: dig-ins 818 / 532 / 749) and hw314 (237 / 117 /
296).

**hw318 at 25 minutes (war ~1,750, 04:20): THE DWELL HOLDS.** Dig-in lines 15 / 28 / 13 (hw316 at
the same day 81 / 96 / 8), the worst world 5 in 270 days (Athulf in b: war 1,504 / 1,525 / 1,554 /
1,673 / 1,769 - weeks apart, where Eldfell and Sphinx flapped daily), 0 exceptions, the fronts take
and lose districts as before (took 59 / 69 / 90, retaken 5 / 30 / 7).

**hw318 END (05:15, set B on THE DWELL jar; hw316 / hw314 / hw312 in brackets):**

| game | war day | hives (hw316 / hw314 / hw312) | consumed | lift-offs | restores | retaken (hw316 / hw314 / hw312) | dig-ins (worlds 5+, worst) | marines flips | grand sails | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw318a | 3,805 | 377 (345 / 239 at w3,453 / 349) | 215 | 88 | 36 | 55 (102 / 83 / 71) | 62 (5, Mairaath 8) | 137 | 10 | 0 |
| hw318b | 3,726 | 292 (202 / 295 / 274) | 170 | 57 | 94 | 84 (127 / 134 / 70) | 60 (3, Yama 7) | 170 | 29 | 0 |
| hw318c | 3,819 | 251 (333 / 310 / 344) | 101 | 28 | 76 | 83 (144 / 170 / 60) | 59 (1, Skathi 9) | 113 | 80 | 0 |

- **THE FLAP IS GONE:** dig-in lines 62 / 60 / 59 all war against 818 / 532 / 749 on the hysteresis
  alone and 237 / 117 / 296 on the merged jar; the worst world 7-9 decisions in 3,800 days. The
  defenders' doctrine changed stance 113-170 times a game, each held ten days.
- The war's shape on it: hives 377 / 292 / 251 (hw312 349 / 274 / 344), retaken 55 / 84 / 83 -
  back at the lump jar's 60-71 from the merged jar's 83-170: a swarm front that holds its stance
  takes and keeps districts the flapping one lost. hw318c: 80 grand-fleet sails, 35 human victories
  on hives, 143 swarm break-ups - the human offence at its strongest in this seed, hives 251.
- 0 exceptions, no hang. hw319 (set A) started 05:15 on the same jar.

**hw319 END (06:36, set A on THE DWELL jar; hw317 / hw315 / hw313 in brackets):**

| game | war day | hives (hw317 / hw315 / hw313) | consumed | lift-offs | restores | retaken (hw317 / hw315 / hw313) | dig-ins (worlds 5+, worst) | marines flips | grand sails | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw319a | 3,804 | 274 (299 / 244 / 303) | 178 | 60 | 83 | 60 (109 / 183 / 59) | 59 (5, Ancyra 10) | 116 | 36 | 0 |
| hw319b | 3,571 | 297 (259 / 301 / 343) | 129 | 50 | 61 | 76 (134 / 208 / 43) | 33 (1, Raesvelg 5) | 95 | 24 | 0 |
| hw319c | 3,106 | 297 (344 / 318 / 350) | 150 | 46 | 49 | 62 (134 / 238 / 71) | 45 (2, Suddene 9) | 119 | 8 | 0* |

- **Set A confirms set B:** dig-in lines 59 / 33 / 45 all war (hysteresis alone 813 / 591 / 960,
  merged jar 246-278), retaken 60 / 76 / 62 - the lump jar's 43-71 again (the merged jar's 183-238
  was the flap), hives 274 / 297 / 297 at the day reached.
- *hw319c: `Java heap space` from vanilla's `CampaignGameManager` at 58 minutes (a snapshot save
  failed), the game ran on at a crawl to war 3,106 at the cap; the two hull-spec lines otherwise.
  Three games of 3.6 GB on this machine are at the memory edge (performance.md, 2026-10-27: two at
  a time was the user's decision) - every round since hw310 ran three; the first heap failure.

**ROUNDS 82-87 VERDICT (2026-10-29 06:40, twelve games on the merged jar's three builds):** the
pulled changes (share rule, pressure breaks cover, bleed-out doctrine, manned defences, consumption
fixes 5-6, the army rising, station-over-front strikes) run clean - 0 mod exceptions in eighteen
games, no hang, the lump on every consumption, grand fleets sailing and coming home. The one
defect was THE FLAP in the new doctrine: push / dig-in every half-day tick at parity (merged jar
117-296 dig-ins a game), which the hysteresis alone made worse (532-960) and THE DWELL ends (33-62,
the worst world 5-10 decisions in a war). With the flap gone the humans' retakes are back at the
lump jar's 43-84 (the merged jar's 83-238 were the flap's gift), the swarm's hives 251-377 at
d3,800 - inside the lump jar's 274-350 band. Open: the human offence varies by seed more than
before (grand sails 2-80, hive victories 0-35 a game); the heap on three games at once; and the
push-progress wipe on a doctrine dig-in (`orderEntrench`), which the dwell bounds but keeps - the
user's call whether a doctrine dig-in should keep a half-taken district.

## 89. hw320-hw321 - rounds 88-89, day-0 seeds on the KEEP-PROGRESS jar 06:53:50 (2026-10-29 06:54-)

The user, 07:00, on the open item: "digging in shouldn't wipe ground taken/progress wtf" ->
01d1ebb3: `orderPush` / `orderEntrench` leave `pushProgress` as it stands. Jar 06:53:50 on the dwell
build; driver `run-seeds-39.ps1`, hw320 set B, hw321 set A, from day 0 `-Days 3800 -Snapshots 300`,
watcher `watch-seeds-39.sh`, tasks ThreatIncSeeds39 / WatchSeeds39. Read against hw318 / hw319
(the dwell: dig-ins 33-62, retaken 55-84, hives 251-377). What to see: districts taken by a front
that dug in and pushed again (a resumed push finishing its district), dig-in lines about the same,
the swarm's consumed count up a little, retaken not up; 0 exceptions, the heap on three games.

**hw320 END (08:02, set B on the keep-progress jar; hw318 in brackets - the dwell alone):**

| game | war day | hives | took | consumed | lift-offs | restores | retaken | dig-ins (worlds 5+) | marines flips | grand sails | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw320a | 3,821 | 341 (377) | 414 (349) | 228 (215) | 103 (88) | 93 (36) | 88 (55) | 51 (2) | 131 | 10 | 0 |
| hw320b | 3,835 | 352 (292) | 278 (270) | 155 (170) | 72 (57) | 93 (94) | 68 (84) | 49 (2) | 114 | 26 | 0 |
| hw320c | 3,815 | 347 (251) | 385 (200) | 214 (101) | 126 (28) | 40 (76) | 32 (83) | 20 (0) | 85 | 15 | 0 |

- **A resumed push finishes its district:** districts taken 414 / 278 / 385 against 349 / 270 / 200,
  consumed 228 / 155 / 214 against 215 / 170 / 101, lift-offs 103 / 72 / 126 against 88 / 57 / 28.
  Hives 341 / 352 / 347 - the lump jar's 349 / 274 / 344 and above, the tightest set-B read of the
  week. Retaken 88 / 68 / 32 (hw318 55 / 84 / 83): no gift to the defenders.
- Dig-in lines 51 / 49 / 20, two or no worlds past 5 - the dwell holds with progress kept. 0
  exceptions, no heap failure on three games this time. hw321 (set A) started 08:02.

**hw321 END (09:23, set A on the keep-progress jar; hw319 in brackets - the dwell alone):**

| game | war day | hives | took | consumed | lift-offs | restores | retaken | dig-ins (worlds 5+) | marines flips | grand sails | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw321a | 3,808 | 273 (274) | 327 (272) | 186 (178) | 73 (60) | 90 (83) | 100 (60) | 56 (2) | 144 | 22 | 0 |
| hw321b | 3,532 | 260 (297 at w3,571) | 329 (236) | 183 (129) | 61 (50) | 73 (61) | 111 (76) | 89 (7) | 171 | 22 | 0 |
| hw321c | 3,807 | 316 (297 at w3,106) | 334 (232) | 187 (150) | 73 (46) | 71 (49) | 109 (62) | 58 (2) | 140 | 12 | 0 |

- Set A as set B: districts taken 327 / 329 / 334 against 272 / 236 / 232, consumed 186 / 183 / 187
  against 178 / 129 / 150, lift-offs up; hives 273 / 260 / 316 at the day reached (hw319 274 / 297 /
  297). Retaken 100 / 111 / 109 against 60 / 76 / 62 - up on this set where set B's were not; the
  defenders also keep their progress across a Hold now, so the sword cuts both ways and the line
  moves more in both directions. 0 exceptions, no heap failure, no hang.

**ROUNDS 88-89 VERDICT (09:30, six games):** the keep-progress rule is confirmed and KEPT: a resumed
push finishes its district (taken +15-90% a game), the swarm's consumption and lift-offs up, its
spread at or above the lump jar's band on set B (341-352) and inside it on set A (260-316), the
dwell's dig-in count unchanged (20-89), 0 exceptions in twenty-four games since the pull. The
current jar is origin's (the other machine's build of the merged tree, 8d24a655: keep-progress +
dwell + hysteresis + fleet-on-own-row + gate pricing). Nothing running.

## 90. hw322-hw323 - rounds 90-91, THE STRATEGY LAYER from the pre-opening snapshots (2026-10-30 16:35-)

The user, 16:25: "pull and build jar and run balance test from prestrike seed, given recent changes to
threat strategy layer. so be sure to monitor specifics with regard to that." Pulled 13bc6c2d (fast-forward,
51 files), jar 16:29:33. The layer under test (all 2026-10-30, untested in a batch): strikes bud at every
giver in parallel + the shift stages the front while the offensive saves (ce34f3ec), the shift's donor the
richest quiet world (3cedccdf), critical producers keep their size + standing swarms count as held
(10103995), one claim a district (4e988984), staging notes from scouts only (cc5dcb9a). Driver
`run-seeds-40.ps1`, from the pre-opening snapshots (the 300-day save before each game's first strike):
hw322 set A = hw321a d939 / hw321b d934 / hw321c d956 (first strikes w1,188 / 1,042 / 1,223), hw323 set B =
hw320a d955 / hw320b d926 / hw320c d626 (w1,063 / 1,061 / 920); `-Days 2900 -Snapshots 300`, watcher
`watch-seeds-40.sh` with `check-strategy.sh` (nostage: no parallel staging line 500 d into the war;
savinglong: 400 d saving without a launch; shiftstuck: 30+ shift swarms that cannot sail), tasks
ThreatIncSeeds40 / WatchSeeds40. Read with `strategy-read.sh` against hw320 / hw321 (the keep-progress
jar, same saves): campaigns launched 59-78 a game, 50-101 days from "saving for" to the launch, strike
buds 197-242, parallel staging lines 0, shift swarms 1,364-3,217 spawned / 0-10 stuck, "Shifted from" size
drops 501-710, hives 260-352, 0 exceptions. What to see: the parallel staging line fires and the wait from
saving to launch shortens; the launched FP per campaign up (bills budding at every giver); the back line
drawn down by the richest-donor shifts without the sole largest producer of metals / fuel / ore losing a
size; the shift not stacking swarms over a staging; hives at or above the band; 0 exceptions on saves
from the older jar.

**hw322 END (17:45, set A from the hw321 pre-opening snapshots; hw321 cut at the same war day in
brackets - the same saves on the keep-progress jar; a ran its 2,900 days, b / c met the 70-minute cap):**

| game | war day | hives | campaigns launched | wait saving -> launch (d) | mean campaign FP | strikes | parallel staging lines | shift swarms spawned / stuck | "Shifted from" size drops | starved levels | claims | consumed | lift-offs | retaken | dig-ins | grand sails | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw322a | 3,807 | 296 (273) | 60 (59) | 76 (69) | 67.7k (80.2k) | 127 (111) | 3,307 (0) | 5,511 / 23 (3,217 / 0) | 81 (710) | 4 (21) | 314 (311) | 246 (186) | 100 (73) | 63 (100) | 62 (56) | 23 (22) | 0 |
| hw322b | 3,255 | 227 (227) | 45 (55) | 85 (102) | 74.9k (102.5k) | 108 (79) | 3,276 (0) | 5,518 / 8 (1,794 / 0) | 209 (555) | 4 (9) | 326 (303) | 228 (144) | 75 (48) | 84 (107) | 54 (88) | 31 (17) | 0 |
| hw322c | 3,417 | 303 (294) | 54 (56) | 51 (80) | 73.8k (58.1k) | 92 (91) | 4,133 (0) | 6,099 / 10 (1,346 / 0) | 121 (470) | 7 (7) | 245 (295) | 148 (172) | 57 (58) | 70 (99) | 45 (54) | 20 (12) | 0 |

- **The parallel path fires and the front is fed:** 3,276-4,133 "stages N FP of Shifting Swarm for its
  strike" lines a game (the old jar: none - every bill budded at the staging alone), shift swarms spawned
  3-4x the old jar's. Campaigns launched and their mean FP about the old jar's (a 60 / 67.7k against 59 /
  80.2k; b fewer and smaller, 45 / 74.9k against 55 / 102.5k; c 54 / 73.8k against 56 / 58.1k); the wait
  from "saving for" to the launch 51-85 days against 69-102. Strikes sailed 127 / 108 / 92 against 111 /
  79 / 91.
- **The back line keeps its size:** "Shifted from X: size n -> n-1" 81 / 209 / 121 against 710 / 555 /
  470, "Starved a level" 4 / 4 / 7 against 21 / 9 / 7 - the richest-quiet-donor + keepStrata floor draws
  mass without desizing the givers. Hives 296 / 227 / 303 against 273 / 227 / 294.
- **The ground war:** consumed 246 / 228 / 148 against 186 / 144 / 172, lift-offs 100 / 75 / 57 against
  73 / 48 / 58, retaken by the defenders 63 / 84 / 70 against 100 / 107 / 99, dig-ins unchanged.
- **Wrinkle (open):** stuck shift swarms 23 / 8 / 10 (old jar 0): the richest donor buds one swarm of the
  whole amount - hw322a's Beta Blost Dantalion II / IV-A spawned 5,375 and 5,392 FP (320-333 ships) whose
  passage `ThreatFuel.canPay` refused ("a reinforcement from X held, 29,750 fuel ... in stock") - so it
  stands as a Defend fleet over the donor until absorbed. Count flat from w2,219 on a, so a nuisance, not
  a drain; the fix would size the shift to the fuel the passage can pay (`ThreatBudding.shift` /
  `spawn`). 0 exceptions on the three saves from the older jar. hw323 (set B) follows.

**ROUND 90 VERDICT (17:50; the user, 17:48: "dont need to do more rounds if balance looks ok" - hw323 stopped
before it started, tasks ThreatIncSeeds40 / WatchSeeds40 disabled):** the 2026-10-30 strategy layer holds
the balance on set A from the pre-opening snapshots, read like-for-like against the same saves on the
keep-progress jar: hives at or above (296 / 227 / 303 vs 273 / 227 / 294), the swarm's consumption up and
the defenders' retakes down, campaigns launched at the old pace with a shorter wait (51-85 d vs 69-102),
the parallel staging path live (3.3-4.1k lines), the back line no longer desized by its shifts (81 / 209 /
121 drops vs 470-710) and starvations down (4 / 4 / 7 vs 21 / 9 / 7); 0 exceptions on saves from the older
jar. Set B untested. Open: a shift swarm of the donor's whole amount (5.4k FP) held on fuel stands as
defence (23 / 8 / 10 a game).

## 91. hw324-hw325 - rounds 92-93, THE PASSAGE SIZES THE SHIFT (2026-10-30 17:54-18:54)

The user, 17:52, on the hw322 wrinkle: "ah ok do that fix and test". `ThreatBudding.fuelAffordFP(from, to)`
= the free fuel over the one-way passage of one FP (ThreatFuel.passage is linear in FP; 5% margin for the
archetype's rounding); `shift()` counts a donor's give as min(buddable, afford); `advance()` caps a SHIFT
pool's want at the afford each poll, settles the pool's excess over it back before spawning, and drops a
shift the fuel pays under a seed's worth of (the pool settles). Set A pre-opening snapshots again, read
against hw322 at the same war day.

- **hw324 (jar 17:53:25, without the settle) STOPPED at w1,234:** c had 25 stuck shifts already (hw322c 10
  all war) - pools budded while the fuel stood at 95k spawned whole after the strikes drained it to 3.5-5.6k
  (800-1,300 FP swarms held on fuel), the cap lowered the want but the spawn took the pool. Fix 2 (3f3f7e76):
  the excess settles first. Jar 18:04:02.
- **hw325 (jar 18:04:02):** a never started - my sed renumbering of the driver changed a digit of its seed
  id and the clone failed (the hw202a mistake again; the watcher waited on a's log and never ran, so the
  exception count below is strategy-read's); b and c ran their 2,900 days in 49 minutes.

| game | war day | hives | stuck shifts | drops on fuel / settles | mean shift swarm FP | campaigns | wait (d) | strikes | consumed | lift-offs | retaken | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw325b @ hw322b's end w3,370 | 3,371 | 269 (228; old jar 234) | 0 (8) | 5 / 2 | 404 (371) | 65 (45) | 69 (85) | 134 (111) | 213 (237) | 115 (82) | 61 (87) | 0 |
| hw325c @ hw322c's end w3,544 | 3,545 | 324 (315; old jar 296) | 0 (10) | 65 / 10 | 377 (327) | 61 (59) | 58 (51) | 133 (106) | 198 (166) | 98 (62) | 51 (71) | 0 |
| hw325b END | 3,853 | 304 | 0 | 5 / 2 | 404 | 80 | 64 | 158 | 225 | 139 | 78 | 0 |
| hw325c END | 3,871 | 351 | 0 | 65 / 10 | 377 | 70 | 58 | 153 | 215 | 109 | 68 | 0 |

**ROUNDS 92-93 VERDICT (18:58):** the fix ends the stuck shifts (0 / 0 against 8 / 10, hw324c's 25) at no
cost: the shift swarms are the same size (377-404 FP mean), the drops on fuel are rare (5 / 65 a game, 2 / 10
settles), and the balance reads at or above hw322 - hives 269 / 324 against 228 / 315 at the same day,
campaigns and strikes up, retaken down. KEPT. Set A's a seed and set B untested on this jar.

## 92. hw326-hw327 - rounds 94-95, GENERAL SEED TEST from day 0 on the merged jar 08:20:52 (2026-10-31 08:23-)

The user, 08:15: "git pull and build and run general seed test". Pulled 6ee74ef5 (the other machine's
Fleet-lever / aid-parity rework, da05c946, on the passage-sizes-the-shift build), jar 08:20:52, symbols
5,072 methods. Driver `run-seeds-43.ps1`: hw326 set B (OceanPena / ZhiFarah / AphelionDysnomia), hw327
set A (AmaruDugas / PoseidonDeimos / AresDaniels), from day 0 `-Days 3800 -Snapshots 300 -MaxMinutes 75`;
watcher `watch-seeds-43.sh` with `check-shift.sh`, tasks ThreatIncSeeds43 / WatchSeeds43 (/sd 01.01.2030,
run then disabled). Read against hw320 / hw321 (the last day-0 rounds, s89: hives 251-377, retaken 32-88)
and hw325 (0 stuck shifts). What to see: 0 exceptions on the merged UI code, 0 stuck shifts from day 0, the
balance inside s89's band.

- **08:53 watcher FAIL on c at w1,415, read on (watcher relaunched as WatchSeeds43b with both ignored):**
  `shiftdrops` 358 "drops its shift ... the fuel pays" lines (hw325 5 / 65 all war) and `deadstrike` (check-siege's
  old take-over signal). The drops are the SHARED FREE FUEL moving under far donors: `ThreatBudding.shift` orders a
  donor whose give is min(buddable, fuelAffordFP) at order time, every concurrent order reads the same
  `ThreatFuel.free` figure, and a 21-25 ly donor's pool fills over 10-15 days at 400 FP a day while strikes and
  nearer shifts spend that fuel - a same-day dip takes its passage under the floor (afford 53-70 FP against
  591-665 wanted) and `advance` settles the pool back (Beta Cormoran II / Meros / Bascule -> Delta Deina I, w836, all
  in one tick). Strata not lost; c had 1,456 orders, 976 shift spawns, 32 settles, 358 drops (a 19, b 92) - churn on
  a fuel-poor swarm (c's fuel 1.2-1.8k pre-opening against 28-39k wanted), not a stuck navy. Candidate fix for the
  user: book the shift's passage fuel at order time (as held strikes book their shortfall) or a drop dwell.

**hw326 END (09:38, set B on the merged jar; hw320 in brackets, hw320c cut at c's day):**

| game | war day | hives | strikes | consumed | lift-offs | restores | retaken | dig-ins | staged shifts | stuck | drops | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw326a | 3,811 | 347 (341) | 164 (138) | 248 (228) | 104 (103) | 79 (93) | 119 (88) | 67 (51) | 2,524 (0) | 0 (0) | 32 | 0 |
| hw326b | 3,830 | 332 (352) | 121 (72) | 198 (155) | 100 (72) | 46 (93) | 58 (68) | 42 (49) | 2,505 (0) | 2 (10) | 8 | 0 |
| hw326c @ 75 min | 2,732 | 264 (252) | 61 (74) | 112 (156) | 31 (68) | 65 (22) | 73 (31) | 73 (20) | 3,260 (0) | 0 (0) | 7 | 0 |

- **Balance inside s89's band from day 0:** hives 347 / 332 at the end and 264 at c's cut against 341 / 352 / 252,
  strikes up (164 / 121 against 138 / 72), consumed and lift-offs at or above. Retaken and dig-ins run higher on a
  and c (119 / 73 against 88 / 31; 67 / 73 against 51 / 20) - the humans' ground game is livelier on this jar, one
  round's reading. hw326c ran at ~45 d/min late and hit the 75-minute cap at w2,732 (hw320c reached 3,815: this
  machine ran three games beside the session).
- **Shifts:** 0 / 2 / 0 stuck (hw325's fix holds from day 0), drops 32 / 8 / 7 by the strategy read (the watcher's
  358 on c at w1,415 counts the pre-opening churn, see above), 2,500-3,300 shift swarms staged for strikes a game.

**10:20 the user: "ok try A" (of A book the passage at order time / B a drop dwell / C share the figure).** BUILT 10:35:
`ThreatBudding.bookFuel` / `bookedFuel` / `KEY_FUEL`, `fuelAffordFP(from, to, ownBooked)`, `ThreatFuel.freeRaw`, `canPay(FUEL)`
above the bookings (facts). javac clean against the scratch dir while hw327 holds the jar; jar built after hw327 closes.
Retest: hw328 set B / hw329 set A from day 0 (`run-seeds-44.ps1`), read against hw326 / hw327: drops near 0, orders
about the spawns, the strike planner's fuel line lower by the bookings, balance held. No new commits on origin at 10:30.

**hw327 END (11:02, set A on the merged jar; hw321 in brackets):**

| game | war day | hives | strikes | consumed | lift-offs | restores | retaken | dig-ins | shift orders / spawns / drops | stuck | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw327a | 3,824 | 263 | 158 (111) | 238 (186) | 126 (73) | 52 (90) | 60 (100) | 32 (56) | 3,958 / 3,670 / 56 | 0 | 0 |
| hw327b | 3,820 | 239 | 100 (89) | 214 (183) | 65 (61) | 125 (73) | 73 (111) | 52 (89) | 7,943 / 7,134 / 102 | 0 | 0 |
| hw327c @ 75 min | 3,399 | 293 | 105 (107) | 187 (187) | 58 (73) | 82 (71) | 88 (109) | 59 (58) | 9,237 / 7,066 / 1,535 | 0 | 0 |

**ROUNDS 94-95 VERDICT (11:05):** the merged jar holds the balance from day 0 on all six seeds, 0 exceptions, 0 stuck
shifts; strikes and consumption up, retaken down against the last day-0 rounds. The one wrinkle is the shift's order-and-drop
churn on the shared free fuel (hw326c 358, hw327c 1,535 drops of 9,237 orders) - the booking fix above answers it, retest hw328 /
hw329. The strategy-read script misread hw327 b / c at 10:07 (1st strike 17 / 10, hives 0): read the direct greps.

**SAVE COMPATIBILITY v0.8.2 -> 0.9 (11:09-11:45, the user: "try an old save on 0.8 release version"):** step 1 on the v0.8.2
checkout (its committed jar): cp1a OceanPena / cp1b AmaruDugas from day 0 to d1869 / d1857, 0 exc, snapshots d1618 / d1669
(29 / 35 hives, the 0.8.2 war not yet open). Static: 11 classes / 65 fields, 0 missing, 0 undeclared mod fields
(`compat-fields.sh`). Step 2 on the 0.9 jar 11:07:56: both load in ~75 s, cp2a d1618 -> w2,968 and cp2b d1669 -> w3,114
with 0 exceptions, strikes 31 / 41, hives 156 / 175, shift orders 1,774 / 2,616 with 17 / 59 drops (the booking jar), 0 stuck.
PASS. facts: "Will a 0.8.2 (release) save load on the 0.9 build?".

**ROUNDS 96-97 LAUNCHED 11:49 (hw328 set B / hw329 set A, day 0, the booking jar 11:07:56 = 635430b0, HEAD 5d6490ec):**
driver `run-seeds-44.ps1`, watcher `watch-seeds-44.sh` with `shiftdrops` ARMED (300+ drop lines fail the round). Read against
hw326 / hw327 at the same days: drops near 0 (hw326c 358 at w1,415; hw327c 1,535 at the end), orders about the spawns, the
Offensive's fuel figure lower by the bookings, hives / strikes / consumed inside the band, 0 exc.

**12:09 hw328 STOPPED at w1,467 / 1,377 / 1,437 (drops 0 / 2 / 75, launches 7 / 5 / 3, 0 exc)** for the forward-base
compatibility test (the user, 12:05: "forward bases are supposed to be removed from the save in 0.9 as they are no longer
used by the human factions and i dont want to break the AI. this needs to be tested"); hw329 never started; the retest
relaunches after. Read before the stop: c's 75 drops all fell in one window at its opening launch - `ThreatOffensive`
prices and pays prongs from `ThreatFuel.stock()` (lines 325 / 555 / 585), not above the bookings, so a launch draws the
stock under them and every pending shift settles once. Left as is (the strike is the priority act; a shift settles, nothing
is lost); the user to say if the planner should honour the bookings instead.

**FORWARD BASES ON UPGRADE (steps 3-4, 12:11-):** step 3 on the v0.8.2 checkout continued cp1's d1618 / d1669 saves
with bases ON (the harness store) to d3817 / d3713: 32 / 38 bases founded, 10 / 21 lost or given up in play, 0 exc;
snapshots `cp3ad3817` (~23 standing bases) / `cp3bd3545` (~19). Step 4 on main (jar 11:07:56): both loaded on 0.9 with
`threatinc_frontlinesEnabled=false` per game (`-Knobs`, what Luna migration 17 does to a player's store), 500 days.

**FORWARD BASES ON UPGRADE: PASS (13:10).** cp4a (OceanPena d3817, ~23 bases) / cp4b (AmaruDugas d3545, 19) on 0.9 with
the knob off: dismantled 22 (+1 fallen to a strike before) / 19 on the first tick, 0 exc, nothing founded after; the AI
went on - launches 3 / 9, strikes 3 / 16, core builds 9 / 17, convoys 1,115 / 763 lines, fronts 23 / 31, retaken 13 / 4 over the full 500 days (w4,333 / 4,057), launches 7 / 12, strikes 7 / 23, core builds 10 / 58.
Static on the deep saves: 40 classes, 0 missing, 0 undeclared mod fields. facts: "Are an 0.8.2 save's forward bases removed".

**ROUNDS 96-97 RELAUNCHED 13:16 as hw330 (set B) / hw331 (set A), day 0, jar 13:14:11 (HEAD da5ee480: the booking build merged
with the other machine's ThreatComms / ThreatOmens deletion, convoy hull bills, the fronts' Days lever):** driver
`run-seeds-45.ps1`, watcher `watch-seeds-45.sh` (shiftdrops armed), tasks ThreatIncSeeds45 / WatchSeeds45. Read as for
hw328 above; the hw328 fragment (w1,400) stays as the opening read: drops 0 / 2 / 75.

**hw330 END (14:26, set B on the booking jar 13:14:11; hw326 in brackets, hw326c cut at w2,732):**

| game | war day | hives | strikes | consumed | lift-offs | restores | retaken | dig-ins | shift orders / spawns / drops | stuck | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw330a | 3,820 | 291 (347) | 104 (164) | 202 (248) | 109 (104) | 36 (79) | 27 (119) | 35 (67) | 3,714 / 3,340 / 0 (32) | 0 | 0 |
| hw330b | 3,833 | 344 (332) | 126 (121) | 229 (198) | 119 (100) | 81 (46) | 38 (58) | 40 (42) | 6,251 / 5,275 / 0 (8) | 0 (2) | 0 |
| hw330c | 3,827 | 360 (264 @ w2,732) | 136 (61) | 253 (112) | 140 (31) | 59 (65) | 35 (73) | 35 (73) | 3,945 / 3,769 / 9 (358 @ w1,415) | 0 | 0 |

- **The booking ends the churn:** drops 0 / 0 / 9 all war (c's nine at its opening launch, w1,000-1,200) against 32 / 8 / 358+,
  orders within 10-15% of the spawns, 0 stuck, 0 exceptions, and every game ran its 3,800 days inside the cap (hw326c had hit
  it at w2,732 - fewer order-and-settle cycles per day).
- **Balance held or up for the swarm:** hives 291 / 344 / 360; retaken down to 27 / 38 / 35 (119 / 58 / 73) and a's strikes
  down (104 against 164) - a reads as the swarm needing fewer strikes, b / c as more of everything. The merged jar also
  carries the other machine's convoy hull bills and Days lever, so the human-side shifts are not the booking's alone.

**hw331 END (15:43, set A on the booking jar 13:14:11; hw327 in brackets, hw327c cut at w3,399):**

| game | war day | hives | strikes | consumed | lift-offs | restores | retaken | dig-ins | shift orders / spawns / drops | stuck | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw331a | 3,817 | 265 (263) | 122 (158) | 260 (238) | 111 (126) | 75 (52) | 42 (60) | 60 (32) | 5,568 / 5,126 / 0 (56) | 0 | 0 |
| hw331b | 3,820 | 211 (239) | 62 (100) | 114 (214) | 47 (65) | 61 (125) | 40 (73) | 56 (52) | 7,005 / 5,363 / 11 (102) | 0 | 0 |
| hw331c @ 75 min | 3,628 | 314 (293 @ w3,399) | 98 (105) | 196 (187) | 94 (58) | 90 (82) | 55 (88) | 27 (59) | 7,391 / 6,612 / 338 (1,535) | 0 | 0 |

- **Drops:** a 0, b 11 (its opening, w1,000-1,200), c 338 - ALL in one ten-day window at w2,402-2,416 (plus 20 at w2,163 /
  2,250), not a launch day: the prongs of one big offensive sail on their own days and each pays its passage from the raw
  stock (`ThreatOffensive` line 585 / `IncursionManager` 1272), the stock falls under the bookings, the pending orders settle,
  their bookings free, the shift orders again, the next prong sails. The month's census shows the spend (w2,179: 797k fuel
  spent of 759k). Bounded to the sailing window, nothing lost, the swarm at 314 hives after it.
- **b's hw331b saved 404 days without a launch at w1,901** (watcher `savinglong`, 232k FP wanted for 5 targets) - hw327b
  launched 23 times too; the seed's shape, not the booking.

**ROUNDS 96-97 VERDICT (15:50): THE BOOKING IS KEPT.** Six day-0 games: drops 0 / 0 / 9 / 0 / 11 / 338 against 32 / 8 /
358+ / 56 / 102 / 1,535 before, 0 stuck, 0 exceptions, orders within 10-25% of the spawns, every set-B game inside the cap.
Balance held: hives 291 / 344 / 360 and 265 / 211 / 314 against 347 / 332 / 264+ and 263 / 239 / 293+, retaken down on five
of six. Residual: a multi-prong launch on a fuel-poor seed (c) settles the pending shifts for its sailing window (338 in ten
days) because the planner pays prongs from the raw stock. The user's call: leave it (the strike first), or have the offensive
BOOK its prongs' fuel at "Offensive launched" (the same ledger the shifts use - `ThreatFuel.freeRaw`), so no shift orders
against fuel a sailing prong will take. Recommended: the booking at launch, one method.

## 93. hw332-hw333 - rounds 98-99, GENERAL SEED TEST from day 0 on the merged jar 15:54:25 (2026-10-31 15:55-)

The user, 15:52: "pull and build and run general seed testing". Origin up to date (54e3a91e: the booking build merged with
the other machine's 23 commits - standing curve both ways, hull credits 1,000 / FP, the Request column, no ladders on the
Requests table, no Ground War icon, ThreatDecivIntel), jar rebuilt 15:54:25 (1,333,778 bytes). Driver `run-seeds-46.ps1`:
hw332 set B, hw333 set A, day 0 `-Days 3800 -Snapshots 300 -MaxMinutes 75`, watcher `watch-seeds-46.sh` (shiftdrops armed),
tasks ThreatIncSeeds46 / WatchSeeds46. Read against hw330 / hw331 (s92: hives 291 / 344 / 360, 265 / 211 / 314, drops
0 / 0 / 9 / 0 / 11 / 338, 0 exc). What to see: 0 exceptions on the merged UI / standing code, drops at or under s92, balance
inside its band.

**16:05 hw332 STOPPED at ~w900 (the user: "pull and rebuild and restart changed some mechanics real quick"); 16:16 pulled
18460754** (a district changing hands touches neither side's cover, 49e549c3; the fleet-orders ETA, 87a7648b), jar rebuilt
16:16:38 (1,333,921 bytes). **Restarted 16:17 as hw334 (set B) / hw335 (set A)**, driver `run-seeds-47.ps1`, watcher
`watch-seeds-47.sh`, tasks ThreatIncSeeds47 / WatchSeeds47. Same read as above.

**hw334 END (17:32, set B on jar 16:16:38; hw330 in brackets, hw330c at its end w3,827):**

| game | war day | hives | strikes | consumed | lift-offs | restores | retaken | dig-ins | shift orders / spawns / drops | stuck | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw334a | 3,805 | 286 (291) | 115 (104) | 198 (202) | 77 (109) | 107 (36) | 84 (27) | 58 (35) | 6,473 / 5,348 / 0 (0) | 0 | 0 |
| hw334b | 3,832 | 319 (344) | 123 (126) | 197 (229) | 99 (119) | 23 (81) | 41 (38) | 33 (40) | 2,885 / 2,603 / 0 (0) | 0 | 0 |
| hw334c @ 75 min | 3,175 | 275 (360) | 110 (136) | 218 (253) | 72 (140) | 71 (59) | 66 (35) | 53 (35) | 4,883 / 4,365 / 232 (9) | 0 | 0 |

- 0 exceptions on the cover change and the ETA; drops 0 / 0 / 232 (c's all in w1,500-2,000, the launch-window settles of
  s92's open item); balance inside s92's band, retaken up on a (84 against 27, the cover no longer reset on a handover reads
  as the humans holding districts better) - one round's reading. Watcher `savinglong` on b (584 days saving at w2,033,
  hw330b saved long too) - read on; the watcher exited there, so hw335 is watched by `watch-seeds-47b.sh` (savinglong ignored).

**hw334c was not a hang (read 17:38-17:50): the quicksave at w3,175 ran out of heap.** `starsector.log` at 4,122,597 ms: "Saving stage 3" ran 85 s (the earlier saves 1.5-2.5 s) then `OutOfMemoryError: Java heap space` in XStream's marshaller (`PathTracker.getPath`), "Error saving game"; the game stayed up (the game thread asleep in vanilla's state loop, no mod frame in the dump, `scratchpad/jstack-hw334c.txt`), the harness read "QUICKSAVE NOT SEEN" until MAX MINUTES at 17:37:54. The heap is `starsector.bat`'s Xmx2048m; the working set sat at 1.86-2.04 GB. The serialised state, not a leak, is what grew: c's snapshot `campaign.xml` 11.3 MB at d332, 17.7 at d1652, 24.1 at d2571, 29.2 at d2873 (a 30 MB at d3705, b 21 MB at d3818 - both saved); at d2873 the save holds 751 fleets, 646 of them in a location's list, carrying 25,000 fleet members - 308 live Second Strike fleets with 14,910 ships (48 a fleet), 100 Shifting Swarms with 5,266, Infestation Swarms 1,211, Relief Forces 921 (`scratchpad/fleets-live.pl`); the 105 fleets held only by another object (a strike fleet's assignment target) are empty hulls of ~0 members. Mod objects in the save are small: 1,175 ThreatNotice (60 days kept, ~20 a day late war), 233 FabricationCore, 118 ThreatStrikeFGI. A live-heap histogram of hw335a early and late (`scratchpad/histo-hw335a-*.txt`) is the leak check proper.

**The seeds-47 driver died at 17:39:44, right after logging "ROUND hw335 start"** - its stdout ends in `^C`, nothing in the harness sends one, cause unknown; no clone, no game. hw335 relaunched 17:46 as `run-seeds-48.ps1` (set A, the same pairing: a PoseidonDeimos, b AresDaniels, c AmaruDugas; task ThreatIncSeeds48, `watch-seeds-47b.sh` still waiting on its log).

**A LEAK, found 18:20 on hw335a's live heap (`scratchpad/histo-hw335a-1..3.txt`, `jmap -histo:live`):** w20 207 MB; w2,119 (146 hives, 191k FP of swarm fleets) 575 MB with 2,198 CampaignFleet, 21,056 FleetMember, 2.3M MutableStat (112 MB) - three times the fleets a save of that size holds. The mod's own objects are tiny (the largest `ThreatColonyManager$FramePulse`, 1,629 of them, 104 KB) but each pulse holds its fleet and the static `PULSES` map was never pruned: every reinforcement swarm ever sent stayed reachable with its members and their stats. FIX in `ThreatColonyManager.pulse` (dead pulses dropped on each attach), javac-checked to a scratch folder 18:22; built, merged and pushed after hw335 releases the jar. No other static collection holds a fleet.

**hw335 STOPPED 18:40 at the user's word ("we need to test with all latest changes, I'm about to do a release"):** a w3,384 245 hives, b w2,810 196, c w3,734 291, 0 exc. The late histogram (hw335a w3,420, 247 hives, 97k FP of swarm fleets): 750 MB live, 4,375 CampaignFleet, 29,370 FleetMember, 3,636 FramePulse - the fleets in the heap kept growing while the swarm's own navy shrank, the leak confirmed. Live folder fast-forwarded to origin (2d5a3821: the leak fix + the other machine's 16 commits), jar 18:41:38, general seed test rerun from day 0 as hw336 (set B) / hw337 (set A), `run-seeds-49.ps1`, with a histogram of hw336a at ~w2,000 as the leak retest.

**LEAK RETEST (hw336a on the fixed jar, 19:23, w2,583, 175 hives, 288k FP of swarm fleets): FIXED.** 615 MB live, 1,154 CampaignFleet, 22,779 FleetMember, 437 FramePulse - against hw335a's 2,198 / 21,056 / 1,629 at w2,119 with a navy a third smaller (191k FP). Fleets per 1k FP of navy 4.0, was 11.5; the pulses are now only the live reinforcement swarms. The heap is the navy: MutableStat 2.5M (120 MB) tracks the 22.8k members.

**hw336 END (20:02, set B on the release jar 18:41:38, the same seeds as hw334; hw334 in brackets, hw334c at its 75-minute cap w3,175; `ground-read.sh` columns):**

| game | war day | hives | strikes | consumed | lift-offs | restores | retaken | dig-ins | shift drops / stuck | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw336a @ 75 min | 3,660 | 242 (286) | 75 | 176 (198) | 48 (77) | 97 (107) | 82 (84) | 62 (58) | 114 / 0 | 0 |
| hw336b | 3,826 | 261 (319) | 139 | 218 (197) | 91 (99) | 80 (23) | 110 (41) | 87 (33) | 0 / 0 | 0 |
| hw336c | 3,809 | 344 (275) | 105 | 236 (218) | 105 (72) | 48 (71) | 57 (66) | 27 (53) | 155 / 0 | 0 |

- 0 exceptions, 0 failed saves (c saved 29 MB at w3,809 where hw334c died at w3,175 - the heap the leak took back), 0 stuck shifts; the cycle (claims, consumption, lift-off, restores, retakes) on every seed; hives 242-344 inside s92's band (hw330 291 / 344 / 360, hw331 265 / 211 / 314). a slower (39 d/min, 56 on hw334; a hit the cap at w3,660) - three games plus the 19:23 histogram's full GC, read on.

**hw337 END (21:22, set A on the release jar; hw331 in brackets, hw335 at its 18:40 stop in braces):**

| game | war day | hives | strikes | consumed | lift-offs | restores | retaken | dig-ins | shift drops / stuck | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw337a | 3,824 | 259 (265) {245 @3,384} | 166 | 176 | 116 | 18 | 83 | 76 | 0 / 0 | 0 |
| hw337b | 3,826 | 295 (211) {196 @2,810} | 164 | 238 | 102 | 96 | 88 | 65 | 5 / 0 | 0 |
| hw337c | 3,812 | 271 (314) {291 @3,734} | 113 | 216 | 64 | 123 | 93 | 86 | 452 / 0 | 0 |

**ROUNDS 98-99 VERDICT (the release test, jar 18:41:38 = the leak fix + the other machine's commits to 2d5a3821): PASS.** Six games to 3,660-3,826 war days, 0 exceptions, 0 failed saves, 0 stuck shifts, 47 d/min on set A (hw336a's 39 was the histogram's GC and three games); hives 242-344, inside the hw330 / hw331 band on every seed; the occupation cycle on all six. Residual, not a regression: hw337c 452 shift drops in the launch windows (hw331c 338, hw334c 232 - s92's open item, the offensive paying its prongs from the raw stock); the watcher flagged it at w2,400, read on. Not in this jar: the 20:03 hull-transfer quote / Stage-refusal wording (af9f444e, a player-mechanics change, the user: "it will go in the release"); the next round pulls and builds first (the user).

## 94. hw338 - round 100, GENERAL SEED TEST from day 0 on the pulled jar 19:30:43 (2026-12-13 19:52-20:20)

The user: "pull build then general seed test". Pulled 19 commits to a516b20f (suppression, task groups, typed
expeditions, the Attack's levers), jar rebuilt 19:30:43 (1,466,553 bytes). The first seed batch since hw337 (10-31), the
first on 0.98.5a-RC10 and the first on this machine, which holds two of the six pristine sectors and RAM for two games:
hw338a AphelionDysnomia, hw338b AmaruDugas, `-Days 3800 -Snapshots 300 -Resolution 1920x1080 -MaxMinutes 75`, driver
`run-seeds-50.ps1`, watcher `watch-seeds-50.sh`, task ThreatIncSeeds50. Harness changes to get there:
`testing-harness.md` "Desktop (3440x1440 monitor), 2026-12-13". Enabled beside the mod: LazyLib, LunaLib, Piracy
Reworked, Radio Any Planet, Shift Speed, SpeedUp. Both games reached 3,800 days in 28 minutes (107 days a minute each),
0 exceptions.

| game | seed | war day | hives | strikes | claims | consumed | lift-offs | restores | retaken | dig-ins | human fronts / victories | eradicated | starved | exc |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| hw338a | AphelionDysnomia (hw336c: 344) | 3,878 | 4 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 / 0 | 0 | 0 | 0 |
| hw338b | AmaruDugas (hw337c: 271) | 3,814 | 123 | 14 (113) | 39 | 26 (216) | 9 (64) | 9 (123) | 2 (93) | 3 (86) | 42 / 17 | 31 | 32 | 0 |

- **hw338a: the swarm never left its four home worlds.** Census every month from war day ~160 to the end: hives 4
  (size 12), strata 9,901, growth 0 FP/mo, fund 1,967 FP, fuel 0 (+0/mo), `Hive worlds: holding 4`. Landing order
  Beszel, Labraxas, Strathcona, Blue; the planner's builds Mining, Mining, Refining (first), Mining - no fuel plant.
  The chain of causes, by symbol, is in `facts.md` "WHY DID hw338a's SWARM SIT AT 4 HIVES": one slot a world at size
  3, the Core one fuel short holds, no size 4, and no claim in the home system without banked fuel
  (`hasOperationalFuel`). The watcher printed it from its first line and did not flag it: `nowar` and `hoard` are on
  the ignore list the October rounds left.
- **hw338b: alive, and far quieter than October's.** 8 hives until war day ~1,600 on a fund of 40-108k FP and
  275-910k fuel; first strike war day 1,256, first seeding beyond the home system war day 1,615; 20 hives at ~1,900,
  68 at ~3,000, 123 at the end with 110k FP of fleets and a 292k FP fund. 19 `Offensive launched`, 14 strikes, 3
  swarm fronts, 0 swarm ground victories; the humans deployed 42 fronts and eradicated 31 hives. Diagnosed the same
  evening: the hive Spaceport's unmet hull demand (s95, `facts.md` "WHY DID hw338b's SWARM SIT AT 8 HIVES").
- Not a like-for-like round: two seeds, two games, three more mods than the October rounds may have run with, and
  six weeks of changes (ground war, hive supply lines, `strataPerFP` 5 -> 3) since the last seed test.

## 95. hw339 - round 101, the two seeds of hw338 again on jar 20:33:13 (2026-12-13 20:33-21:52)

HEAD a516b20f plus two uncommitted changes: `ThreatFuel.grantArrival` (`threatinc_arrivalFuel` 5,000, the user's fix
for hw338a) and `ThreatColonyManager.shipSupplyMult` reading 1 on a hive world (the bug that held hw338b). Same
harness, 1920x1080, two games, 75-minute cap; the cap ended it, not the 3,800 days.

| | hw338a | hw339a | hw338b | hw339b |
|---|---|---|---|---|
| seed | AphelionDysnomia | same | AmaruDugas | same |
| last war day | 3,878 | 3,235 | 3,814 | 2,860 (hung) |
| hives | 4 | 264 | 123 | 300 |
| first seeding beyond home | never | 446 | 1,615 | 371 |
| first strike | never | 1,516 | 1,256 | 1,130 |
| strikes / offensives | 0 / 0 | 21 / 33 | 14 / 19 | 44 / 30 |
| waves / colonies founded | 4 / 4 | 320 / 301 | 170 / 157 | 378 / 331 |
| swarm fleets, FP | 0 | 888k | 110k | 1,005k |
| fund, FP | 1,967 | 623k | 292k | 895k |
| exceptions | 0 | 0 | 0 | 0 |

- **The arrival reserve unsticks the home (hw339a).** "Arrival reserve: 5000 fuel banked with the home chain" on war
  day 135; Blue sent Seeding Swarms to Svaron and Acorn by 246 (0 fuel each, the reserve untouched); `fuelprod (first)`
  at Acorn by 341; Hadon Veleset (1 ly) claimed 341, first seeding out of Ala 446; 24 hives at 652, 102 at 1,643.
- **The hull-supply fix ends the 1,200-day wait (hw339b).** Epsilon Laphirial claimed on war day 267 and its wave
  out on 371 (hw338b: claimed 400, wave 1,615); 27 hives at 571, 102 at 1,373, 209 at 2,268. `facts.md` "WHY DID
  hw338b's SWARM SIT AT 8 HIVES".
- **OPEN: hw339b hung in a quicksave at war day 2,860 (21:20:26, "Saving stage 3", no line after it for 30 minutes,
  window not responding, 13,684 s of CPU against hw339a's 5,114).** No `OutOfMemoryError` was written before the
  harness killed it, so the cause is not proven; hw334c's heap death (s93) looked the same at stage 3, the heap is
  2,048 MB, and the game held 300 hives with 1,005k FP of swarm fleets - October's rounds carried 97-288k FP at
  175-247 hives. hw339a saved at w3,210 with 888k FP. Why a swarm keeps as much in fleets as in strata is not read.
- **OPEN: the shift order-and-drop loop is back at a strike staging (the watcher's `shiftdrops`, hw339a 793,
  hw339b 258).** 633 of hw339a's drops are shifts "to Pair; the strike staging", 635 of them in war days 2,100-2,200
  against 722 orders, with 218k fuel in the stock: the donors of one staging order together, each books its passage,
  and each then reads the free fuel as 0 ("the fuel pays the passage of 0 FP") and settles its pool back. Nothing is
  lost (the pool returns to strata) and strikes still launched (21); `ThreatBudding.advance`, `fuelAffordFP`,
  `bookFuel`. Not diagnosed further.
- Not run: the general seed test's other October seeds, and neither change against a save made before it (the
  reserve is granted at the chain's launch, so a running war gets none).
- **The 1M FP read the same evening (no leak; `facts.md` "WHY DID hw339's SWARMS HOLD ABOUT 1M FP IN FLEETS").** Strikes
  of 17-127k FP each against October's 3-51k, priced at 3-4 times an expected defence that a learned ratio of up to
  5.81 has multiplied (the humans met strikes with 40-55k FP), on fleet points that 3 strata now buy instead of 5;
  36,131 ships in hw339b's last good save.

## 96. hw340 - round 102, the same two seeds on jar 22:36:09: strata per FP 5 again, the learned answer steadied (2026-12-13 22:36-23:52)

HEAD a516b20f plus the uncommitted changes of s95 and the user's two decisions of 22:30 (`facts.md`): `strataPerFP`
3 -> 5, `responseKeep` 0.9 and `responseRatioMax` 2. Both games ran the full 3,800 days, 50 a minute each, 0
exceptions, 0 failed saves.

| | hw339a | hw340a | hw339b | hw340b |
|---|---|---|---|---|
| last war day | 3,235 (cap) | 3,816 | 2,860 (hung) | 3,816 |
| hives | 264 | 331 | 300 | 284 |
| first seeding beyond home | 446 | 543 | 371 | 365 |
| first strike | 1,516 | 1,686 | 1,130 | 1,499 |
| strikes / offensives | 21 / 33 | 69 / 44 | 44 / 30 | 37 / 38 |
| swarm fleets, FP (census) | 888k | 604k | 1,005k | 259k |
| strikes in the field (last dump) | 11, 435k | 14, 385k (3-64k each) | 12, 556k | 6, 110k (5-52k each) |
| reinforcements (last dump) | 429, 375k | 146, 69k | 377, 249k | 312, 126k |
| ships in the last save | 34,798 | 20,436 | 36,131 | 11,282 |
| hives the humans eradicated | 37 | 20 | 31 | 130 |
| shift drops on fuel | 793 | 990 | 258 | 87 |

- **Strike sizes are back in October's band** (hw337c 3-51k each): the learned answer read 0.05-2.00 and sat on its
  cap twice in the samples; the biggest late prong was Gilead, 85k FP for 24k expected.
- **hw340a's home took its fuel plant on a home world** (Labraxas, war day 252): at 5 strata a fleet point the four
  home worlds land at size 4 with a second slot, which is the inference of s94 confirmed. The arrival reserve was
  banked in both games all the same.
- hw340a still held 604k FP in fleets at 331 hives; read in s97 (the strike groups are home, on a return leg that
  does not finish; October the same).
- hw340b's humans eradicated 130 hives, 58 of them on the ground (31 and 19 in hw339b to w2,860); read in s97.
  The 28 and 188 first written here counted the ground victories twice.
- The shift order-and-drop loop (hw340a 990): read in s97, one fuel squeeze counted giver by giver.

## s97 - hw340 read: where the fleet points are, why AmaruDugas's humans razed 130 hives (2026-12-14)

The user, on s96's table: "Diagnose and investigate reasons for all. Not saying there's problem". Read from the two
logs, the dumps and the last hw340a save; nothing built, nothing run. Scripts in `scratchpad/hw340/` (`erad.pl`,
`census.pl`, `exped.pl`, `navy.pl`, `hulls.pl`, `striketl.pl`, `fleetloc.pl`, `fleetstate.pl`). The one-line answers
are in `facts.md` (2026-12-14, five entries).

**Correction to s96.** "Hives the humans eradicated" was 20 and 130, not 28 and 188: I added the "Ground victory"
lines to the "Colony eradicated" lines, which are the same hives.

| | hw339a | hw340a | hw339b | hw340b |
|---|---|---|---|---|
| hives eradicated: razed from orbit / ground front | 28 / 9 | 12 / 8 | 12 / 19 | 72 / 58 |
| human siege expeditions | 54 | 27 | 46 | 117 |
| strata bombed off hives | 360k | 69k | 143k | 530k |
| human hulls lost, FP | 98k | 119k | 81k | 38k |
| human navies standing at the end, FP | 332k (w3,009) | 104k | 256k (w2,705) | 729k |
| musters held for hulls after w2,000 | 37 | 281 | 78 | 0 |
| swarm growth, FP a month, at w2,400 | 44k | 37k | 70k | 19k |
| strike groups reading "arrived" for over 130 days at the end | 8 (412k) | 9 (307k) | 6 (223k) | 2 (28k) |
| "Starved a level" lines | 87 | 119 | 83 | 1,889 |

- **The fleet points "in the field" are at home.** Eight of hw340a's strike groups finished their attacks 180-1,320
  days before the end and sit in Duzahk on vanilla's return leg, which had not completed; the dump writes them with
  their target system and eta 0. October's games show the same (hw336c 10 groups, 208k FP; hw337c 9, 241k), so
  December's larger total is bigger strikes parked the same way, not a new behaviour. Cause not proven.
- **hw340b is the swarm losing the production race for 1,200 days.** At 5 strata a fleet point its income was 0.60
  of hw339b's per hive and equal to the humans' yards; its few, small strikes cost the humans no hulls, their navies
  grew unopposed to 729k FP, and 117 expeditions razed hives as fast as they were founded (133 hives at w1,629,
  161 at w2,823). hw340a, the same build, went the other way: at w2,100 its humans had 68k FP standing and yards of 11k a
  month against the swarm's 25k (hw340b 124k and 16k against 21k); 69 strikes followed and the humans' free hulls
  were down to 67k by w3,309.
- **No human world changed hands in any of the four games** (50 colonies, size 257, at every census): the
  occupation cycle claims, consumes and lifts off (hw340a 325 claims, 259 industries consumed, 84 lift-offs).
- **The first strike waits on its staging**, and "cannot sail today" means "ordered to bud", not refused.
- **The shift drops are one fuel squeeze counted giver by giver** (hw340a: 702 of 990 at one staging in 12 days).
- **Three Duzahk hives flapped between size 5 and 6** all war at -30% accessibility (1,606 lines), a small cost.


**hw341a, the return-leg trace (2026-12-14 08:14-08:22; hw340a's war-day 2,834 snapshot, 200 days, one game, jar
08:13:58 = the s96 build plus `ThreatStrikeFGI.traceReturn`; 0 exceptions).** The user: "Yes [trace it] and come up
with suggested fixes for all reported and diagnosed issues".

| group | fleets, FP | reads | in the home system | within 574 units of Babi Ngepet | in battle |
|---|---|---|---|---|---|
| Mayasura | 25, 51,760 | 14 over 160 days | 25 | 6-13 | 0 |
| Zagan | 12, 21,611 | 14 over 160 days | 12 | 0-7 | 0 |
| Hybrasil | 27, 46,288 | 13 over 60 days | 0-6 | 0 | 0 |
| Valhalla | 29, 35,744 | 12 over 55 days | 0 | 0 | 0 |

Vanilla ends the leg when every fleet is near on one check; these groups never are. The fleets fly at burn 7-8
between vanilla's three orders, an arrived fleet slows to burn 2-4 and is left out of the group's centre, and the
moon moves about 600 units a day. Neither group lost or re-banked a fleet point in the 200 days. The first build of
the trace logged every frame (the day stamps are negative numbers, so its "not yet set" test never held); stopped at
war day 2,837 and rebuilt.

Also read for the fix list: the staging hive's own Seeding Swarms spend a strike's staged points (Ogre, hw340b);
hw340b founded faster than it was razed from w2,400 (74-89 waves per 400 days against 42-51); "no hive left, lost"
is written for a strike with 0 FP left, not for a dead hive. The nine suggested fixes are in `facts.md`
("SUGGESTED FIXES FOR THE hw340 READ"); nothing is built.

## s98 - hw342: strike fleets fly home alone, staged points are the strike's (2026-12-14)

The user, on s97's nine suggested fixes: "Build 1 and 3". Jar 08:37:20 = HEAD a516b20f + the uncommitted s95-s97
changes + `threatinc_strikeHomeAlone` and `threatinc_strikeStagedHeld` (`facts.md`, DECISION 2026-12-14). origin/main
had nothing new. hw341b first (60 days from hw340a's war-day 2,834 snapshot): the two parked groups ended on the first
tick and 43 strike fleets of 76,762 FP re-banked within 21 days. Then hw342, the two seeds of hw340 from day 0,
08:41-09:45: both the full 3,800 days at 62 a minute each, 0 exceptions, 0 failed saves. The user touched the machine
at 09:34 (Shift released for a minute); both games finished inside the 75-minute cap. hw340 in brackets.

| | hw342a AphelionDysnomia | hw342b AmaruDugas |
|---|---|---|
| hives at the end | 374 (331) | 296 (284) |
| hives the humans eradicated | 9 (20) | 78 (130) |
| first offensive / first strike, war day | 1,590 / 1,590 (1,647 / 1,647) | 1,189 / 1,341 (825 / 1,463) |
| offensives / strikes | 64 / 146 (44 / 69) | 36 / 69 (38 / 37) |
| prongs that sailed on their day / were ordered to bud | 59 / 127 (28 / 95) | 25 / 150 (14 / 105) |
| strike groups ended and sent home | 82, 830k FP (0) | 29, 527k FP (0) |
| strike fleets re-banked | 928, 1,593k FP (514, 796k) | 540, 772k FP (136, 180k) |
| strike groups reading "arrived" over 130 days, last dump | 0 (9, 307k FP) | 0 (2, 28k) |
| swarm fleets at the end, FP (census) | 124k (604k) | 552k (259k) |
| reinforcements in flight, last dump | 4, 1k (146, 69k) | 592, 213k (312, 126k) |
| staged points at the end, FP | 16k (166k) | 208k (65k) |
| human siege expeditions | 15 (27) | 69 (117) |
| human navies standing at the end, FP (unrebuilt) | 108k, 72k (140k, 4k) | 414k, 71k (785k, 0k) |
| human hull losses logged, FP | 529k (579k) | 660k (217k) |
| claims / industries consumed / lift-offs | 467 / 361 / 162 (325 / 259 / 84) | 271 / 185 / 46 (148 / 106 / 29) |
| human colonies | 50 (50) | 50 (50) |
| shift drops on fuel | 1,714 (990) | 3,675 (87) |
| "Starved a level" lines | 191 (119) | 253 (1,889) |
| fleets in the last save, file size | 908, 25 MB (1,161, 28 MB) | 2,250, 40 MB (991, 25 MB) |

- **No strike group parks.** 111 groups ended the tick their attack was over; every strike in the last dumps is
  outbound, at its work or abstract.
- **The swarm strikes about twice as often and the humans' navies are thinned in both games.** hw342b's stood at
  414k FP with 71k unrebuilt, against 785k and nothing unrebuilt; its hives were razed 78 times, not 130.
- **Two games a build is not a measure of the fixes' size**: the same build's two seeds went opposite ways in hw340,
  and hw342b's first offensive came 364 days later than hw340b's for reasons neither fix touches.
- **Staged points now pile up at shared staging worlds (hw342b: 125-341k FP from w2,400, 208k at the end).** One
  world stages for several prongs - Aka Mainyu for six in w3,470-3,807, bills of 41-161k FP each against one pool of
  4-90k - and `ThreatBudding.orderStrike` holds one bill a colony, the last asked. Before fix 3 the Seeding Swarms
  spent such points; now they wait. Xuthus held 165k for a 220k bill at Tibicena when its order lapsed.
- **The shift drops went up, not down** (fix 5 is not built): more orders meet the same fuel squeeze. hw342a's are
  1,448 at Babi Ngepet in w1,000-1,100, an 8,244-FP order placed with the stock at 1,248 and +9,000 a month.
- **hw342b ends on 592 reinforcement fleets in flight and a 40 MB save** (2,250 fleets; hw340b 991): the Shifting
  Swarms flying to the stagings. hw342a ends on 4.
- No human world changed hands.

Not built: fixes 2 and 4-9 of `facts.md`'s list. New from this read, not in that list: one staging world carrying
several prongs' bills on one order.

## s99 - hw343c: the 150-day check of the 10:18 jar, and the first batch with no Shift held (2026-12-14 12:06-12:12)

HEAD a516b20f + working tree, jar 10:18:19 (go-slow reset, nearest givers called whole, fixes 2, 4, 7). One game from
`save_AmaruDugas_...hw342bd3188`, 157 days, 0 exceptions. Read with `scratchpad/hw340/window.pl` and `fresh.pl`
(arrivals split by whether the fleet was launched inside the window), the same window of hw342b beside it.

| w3,188-3,338 | hw342b (jar 08:37) | hw343c (jar 10:18) |
|---|---|---|
| Reinforcements arrived | 981, 372k FP | 675, 337k FP |
| - launched inside the window | 600, median 51 d, p90 106, 394 over 40 d | 323, median 24 d, p90 38, 18 over 40 d |
| - launched before it | 381, median 70 d | 352, median 59 d |
| Overdue reads (90 days out) | 258 | 3 |
| Far orders | 164, 64k FP | 59, 67k FP |
| Shifting Swarms spawned | 740 | 294 |
| Staged swarms | 737, 376 FP each | 420, 494 FP each |
| Reinforcement fleets in flight, w3,250 / 3,280 / 3,310 / 3,340 | 432 / 471 / 432 / 226 | 128 / 18 / 23 / 42 |
| Strikes launched | 7 | 6 |

- **The crawl was the stuck go-slow limit**: fleets launched under the fix arrive in half the days and almost none
  goes overdue; the 354 fleets the snapshot carried were down to 109 thirty days in. Two of the three overdue reads
  were inherited fleets (one still at burn 2 with no `slow` flag - not a go-slow case).
- **The same points move in fewer, larger fleets**: 67k FP ordered in 59 orders, not 164.
- "Go-slow reset" logs at its 1st, 100th and 10,000th lift: between 100 and 9,999 here.
- **The harness held no key** (`testing-harness.md`, "Fast-forward holds nothing"): one posted Shift, 36 days a
  minute with the user working and the window minimised; hw342b under the held Shift did this stretch at 37.
- 150 days of one game is a check of the mechanism, not of the war: the two full seeds are not run.

## s100 - hw343: both seeds on the 10:18 jar, stopped by the user at war days 3,583 and 3,141 (2026-12-14 12:15-13:18)

HEAD a516b20f + working tree, jar 10:18:19. hw343a AphelionDysnomia, hw343b AmaruDugas, no Shift held, 0 exceptions.
The user stopped the batch at 13:18 ("i need my resources back computer is unusable": two games and six `node`
processes at 100% of 12 cores, 0.7 GB of RAM free), so each game is read to its last day against the same days of
hw342 and hw340 (`window.pl`, `cmp.pl <log> <maxWarDay>`, `era.pl`, `series.pl`; dumps copied by hand, 121 and 106).

| to war day | hw340a 3,583 | hw342a 3,583 | hw343a 3,583 | hw340b 3,141 | hw342b 3,141 | hw343b 3,141 |
|---|---|---|---|---|---|---|
| Reinforcements arrived | 4,801 | 5,677 | 6,708 | 3,778 | 4,242 | 6,322 |
| - median / p90 / max days out | 52 / 138 / 721 | 56 / 134 / 378 | 20 / 43 / 75 | 50 / 107 / 227 | 48 / 113 / 266 | 23 / 48 / 90 |
| Overdue reads | 1,662 | 1,754 | 0 | 756 | 764 | 0 |
| Shift drops | 990 | 1,714 | 1 | 87 | 3,675 | 0 |
| Far orders, FP | 2,458, 1,171k | 2,472, 926k | 1,013, 486k | 1,366, 563k | 1,683, 813k | 710, 467k |
| Strikes, FP in all | 59, 1,402k | 132, 1,964k | 53, 534k | 26, 295k | 43, 636k | 28, 259k |
| Strike orders lapsed, FP | 35, 1,375k | 17, 310k | 57, 1,189k | 27, 343k | 32, 1,033k | 65, 1,220k |
| Offensives | 36 | 56 | 27 | 33 | 24 | 15 |
| Human sieges launched | 26 | 15 | 159 | 69 | 56 | 155 |
| Hives eradicated | 20 | 9 | 167 | 79 | 72 | 147 |
| Human navies standing | 94k | 110k | 769k | 575k | 429k | 796k |
| Hives / strata at the end | 313 / 3,967k | 348 / 5,629k | 264 / 948k | 194 / 910k | 240 / 4,636k | 225 / 1,956k |

- **The go-slow reset (fix A) does what it was built for, from day 0 in both games**: no reinforcement is ever read
  overdue, the median flight is 20-23 days against 48-56, the longest 75-90 days against 266-721; over 10,000 stuck
  limits lifted a game. Reinforcement fleets in flight stay at 27-200 a dump (hw342b: 432 at w3,305, 635 at w3,605).
  Snapshot saves: hw343b d3,072 26 MB with 284 Shifting Swarm entries, hw342b d3,188 25 MB with 373 - no smaller yet;
  the 40 MB save was hw342b's last 600 days, which this run did not reach.
- **The crawl had been the hives' shield.** `ThreatGrandFleets` sends a navy at the nearest known system whose
  fleet need it covers (the swarms its report sees standing there, plus what the hive buds before it is sealed),
  and logs "no Threat system its fleet covers" when there is none: hw342a 60 and hw342b 54 such lines in
  w2,000-2,999, at a median 16-31k FP needed against navies of 725-3,000; hw343a 3 and hw343b 1, at 2-4k. In
  hw342 the systems held hundreds of Shifting Swarms at burn 2, months out; a reinforcement that arrives is
  absorbed into the strata and nothing stands. So the humans launch 159 and 155 sieges (hw342: 15 and 56) at
  the same kind of target as ever (standing defence median 0, 69% under 100 FP), 167 and 147 hives are razed,
  their navies stand at 769k / 796k at the end and the swarm ends on 948k and 1,956k strata (5,629k, 4,636k).
  To w1,500 the games match hw342's (hives 105-125, strata 0.7-0.8M).
- **The surge comes before any shortfall in the strikes**, so it is not the nearest-givers rule (fix B): in
  w1,500-1,999 hw343a staged 93k FP of strike swarms (hw342a 89k) and its humans already launched 20 sieges (2).
  Fix B's own share is unmeasured. Over the game the strikes carried 534k and 259k FP (hw342: 1,964k, 636k), 60
  and 27 prongs found 331k of 1,307k and 443k of 924k staged on their day, 57 and 65 orders lapsed; staged
  strikes waiting on the fuel stock 22 and 141 (6, 65). The first cut of this section blamed
  `advanceStrikeNearest`'s `if (afford < farMin) break`: wrong - `fuelAffordFP` reads one fuel stock for the
  whole swarm and a farther giver pays more a point, so ending the pass there is right. No shift is dropped any
  more (1 and 0) because none is placed without fuel.
- Two seeds, one build, and fix A and fix B ran together: `threatinc_strikeGiversNearest` false runs fix A alone.
  What stands over a hive now that its reinforcements arrive is a design choice, the user's.
- **The harness** (first full batch with no key held): 35-140 days a minute with the machine free (the early war fastest), 15-20 with
  it saturated. hw343b's clock did not start (window minimised while paused - `testing-harness.md`, "A paused game
  that is not the active window"); under load the speed check twice took a slow clock for speed-up off, toggled,
  saw it worse and toggled back (40 s each).

## s101 - hw344a: a siege seen coming holds the system's strata and starts its defence (2026-12-14 14:51-15:03)

One game, 623 days from hw343a's war-day-1,296 snapshot (`save_AphelionDysnomia_...hw343ad1296`), jar 14:36:20 =
HEAD a516b20f + the working tree + `holdOnSiegeSighted` / `budOnSiegeSighted`. 0 exceptions, 66 days a minute,
window minimised. Against hw343a's own days 1,296-1,916 (the 10:18 jar).

| w1,296-1,916 | hw344a | hw343a |
|---|---|---|
| Sieges launched | 24 | 19 |
| Sieges called off | 7 | 6 |
| Hives eradicated | 24 | 18 |
| Defence ordered at a sighting | 15 times, 34k FP | - |
| Defence ordered at the entry | 40 times, 46k FP | 46 times, 76k FP |
| Shifts dropped for a seen siege | 8 | - |
| Strikes launched | 11 | 19 |
| Hives at w1,916 | 112 | 125 |
| Strata at w1,916 | 913k | 672k |
| Swarms standing at w1,916 | 43k FP | 19k FP |

- **Where the siege is seen ahead and the system has the mass, the hive holds.** Meros (the s100 case): 675 FP
  seen w1,576, its shift to Tered Kathon dropped the same poll, 1,322 FP ordered, the siege arrived w1,583 and
  was called off after 2 days (hw343a: 396 FP against 825, razed in 4). Ergates, Duzahk, Mbombo and Tia - seen
  7 to 35 days ahead - ordered 4-12k FP each at the sighting and lost 1 hive between them.
- **Most sieges are first seen the day they arrive.** 11 of the 17 systems a siege came to (hw343a: 4 of 13).
  Those 11 lost 22 of the 24 hives. The sighting is the swarm's fog doing what it was built to do: a siege
  that crosses no picket, patrol or hive system on its way is seen at the jump point.
- **A system too small to outweigh the siege buds nothing, warned or not** (`systemDefenceOnlyIfEnough`):
  Delta Deina's second siege (246 FP could stand against 850, seen 37 days ahead) and Zeta Ran (252 against
  3,000, 11 days). "Buds no defence" was logged for 13 of the 17 systems at some poll.
- **The totals do not move**, and one 620-day game cannot show whether they would: the sieges went to
  different systems than hw343a's after the first hundred days. The per-system outcomes are the evidence.
- Harness: `Wake` ran for the first time (the starting Space took on the first try).

## s102 - hw345a: prongs wait for their staging, navies may send several expeditions, ended expeditions pruned (2026-12-14 16:11-16:24)

One game, 628 days from the same snapshot as s101 (hw343a's war day 1,296), jar 16:09:18 = s101's + the three
changes. 0 exceptions, 56 days a minute. Against hw344a (s101's jar) and hw343a (the 10:18 jar), days 1,296-1,916.

| w1,296-1,916 | hw345a | hw344a | hw343a |
|---|---|---|---|
| Prongs sailed / dropped | 12 / 0 (2 still waiting) | 4 / 28 | 5 / 38 |
| Strikes launched | 19, 150k FP | 11, 92k FP | 19, 167k FP |
| Expeditions launched | 31, 49k FP | 31, 63k FP | 25, 46k FP |
| Most out at once, a faction | 2 (three factions) | 1 | 1 |
| Hives eradicated | 27 | 24 | 18 |
| Strata razed off hives | 142k | 116k | 141k |
| Human hulls lost | 70k FP | 37k FP | 72k FP |
| Size-ups / size-downs | 1,900 / 1,798 | 1,130 / 932 | 1,393 / 1,277 |
| At w1,916: hives, strata, swarms standing | 128, 516k, 74k FP | 112, 912k, 43k FP | 125, 671k, 18k FP |

- **The prong wait works.** 11 of the 12 that sailed had waited (median 17 days, 72 at most); none was dropped.
- **BUG FOUND AND FIXED (jar 16:25:02, not run): the wait had no end and logged daily.** `ThreatPosture.today()`
  runs negative (-642,928), and the code read "held" as heldSince >= 0: every day looked like the first, so the
  60-day limit never ran (Mazalot's prong waited 475 days at 21,886 of 23,918 FP staged, Ragnar Complex's 190) and
  "it waits for its staging" was logged 714 times. Now `held` is the entry having the extra fields.
- **Several expeditions barely shows here: the navies are small in this window** (1-31k FP at w1,916; "hulls" was the
  muster's wait 253 times). Three factions reached two out at once; the count launched is hw344a's. The hoard is
  a later thing (124k at w1,500 rising to 769k in hw343a): this needs a run from a late snapshot.
- **The size flap is not better** - worse than both. The dropped prongs were not its main source, or the
  waiting prongs' staging added shifts of their own; not looked into.
- **The prune works**: 10 ended expeditions logged off the list.

## s103 - hw346a: several expeditions against a hoard (2026-12-14 16:35-16:42)

One game, 308 days from hw343a's war day 2,867 (navies 46-125k FP each), jar 16:25:02 = s102's + the prong
limit fix, HEAD a516b20f + working tree. 0 exceptions, 57 days a minute. Against hw343a itself (jar 10:18) over
the same days - which also lacks the hold-at-the-sighting rule and the prong wait, so the swarm's side is not
a clean comparison.

| w2,867-3,167 | hw346a | hw343a |
|---|---|---|
| Expeditions launched | 47, 131k FP | 30, 86k FP |
| Most out at once: a faction / the sector | 3 / 12 | 1 / 6 |
| Sieges landed | 26 | 16 |
| Hives eradicated | 24 | 28 |
| Human hulls lost | 17k FP | 8k FP |
| Muster waits | fuel 176, hulls 115, marines 15, outweighed 9 | hulls 32, fuel 16, marines 2 |
| Navies at the end | 143k, 130k, 126k, 81k, 36k, 4k | 129k, 125k, 115k, 86k, 57k, 11k |
| At w3,167: hives, strata, swarms standing | 233, 1,289k, 74k FP | 221, 1,022k, 39k FP |
| Fleets in the save / stored expeditions | 940 / 0 | 595 / 127 ended |

- **Several at once works and fuel is what stops a fourth.** Half as many expeditions again, up to three a
  faction. A launch draws all its base's pooled fuel, so the next waits on fuel (176 waits; 16 before). The
  hoard is untouched: 131k FP flew in 300 days out of 520k standing, and 95% came home.
- **More sieges did not raze more hives** (24 against 28) - one game, and the swarm here holds and buds at the
  sighting.
- **The prong limit works**: Madeira's prong off after 60 days at 17,118 of 31,878 FP, two sailed after 11 and 27.
- **The prune works**: no expedition object in the end save (127 ended in hw343a's at the same day).
- **ANOMALY, not fixed: 206 Shifting Swarms in flight at the end** (51 in hw343a's save at the same day, 25 at
  the start). The dump: 218 reinforcement fleets, 68k FP, 130 of them (34k FP, 264 FP each) bound for one strike
  staging, Kasdalur in Ming Dadi; 37 for New Labrador. No held prong is at Kasdalur - it is an ordinary strike
  order filling at 80 FP a day a giver, each share its own fleet. Shifting Swarms spawned in the window: 845
  against 673.
- **ANOMALY, older than today: hull aid empties a navy.** Tri-Tachyon sent 263 and 131 hull units (39k of its
  53k FP) at w3,052 to the Persean League (96k FP free) and the Diktat (29k free) as "a siege short of hulls", and
  had 0 of 3,000 for its own expedition after. `ThreatCoalition.aidHulls` lends `hullShortFP`, a want above the
  free pool noted by `noteHullShort` - whose caller here was not traced. hw343a did the same (the Hegemony 740
  units to the Diktat in the same window).
- Size-ups / size-downs 975 / 787 against 1,271 / 1,049: lower here, higher in s102's window. No conclusion.

## s104 - hw347a: ground defence first, downed stations eaten, the core station ladder (2026-12-14 17:18-17:32)

One game, 626 days from hw343a's war day 1,296, jar 17:17:03 = s103's + `occupation.md` 12, HEAD a516b20f +
working tree. 0 exceptions, 53 days a minute. Against hw345a (s102, jar 16:09) and hw343a over the same days.

| w1,296-1,916 | hw347a | hw345a | hw343a |
|---|---|---|---|
| First claim on a world | Heavy Batteries 10, Ground Defenses 6, a station 2, a producer 3 | Mining 10, Farming 5, Heavy Batteries 3, other 4 | Mining 5, Farming 4, Heavy Batteries 3, other 2 |
| Industries consumed | 63 | 55 | 41 |
| - stations | 8 (6 Orbital Stations, 2 Star Fortresses) | 0 | 0 |
| - yards | 6 | 7 | 5 |
| Districts taken / retaken | 102 / 8 | 95 / 6 | 71 / 5 |
| Worlds fully occupied | 15 | 11 | 11 |
| Strikes / landings / lift-offs | 17 / 29 / 11 | 19 / 33 / 12 | 19 / 23 / 9 |
| Core stations: built / to battlestation / to star fortress | 8 / 9 / 5 | 4 / 9 / 1 | 7 / 10 / 2 |
| Navies at w1,916, yards | 91k FP, 12k a month | 73k, 11k | 83k, 13k |
| Hives eradicated; hives, strata at w1,916 | 27; 122, 762k | 27; 128, 516k | 18; 125, 671k |

- **The order holds**: every world with a ground-defence structure lost that first; the three producer-first
  worlds had none standing. Asher: Ground Defenses > Orbital Station > Mining > Refining > Orbital Works.
- **Stations are claimed and eaten**: 10 claimed, 8 eaten in 16-101 days (median 33), 2 taken back by a district
  retaken (Chicomoztoc's Star Fortress at 32% eaten after 103 days, Hesperus's Battlestation after 118). That a
  claim was only ever made on a downed station is the code's rule, not read from this log.
- **The humans' ladder**: 5 star fortresses against 1-2, and twice the orbital stations of hw345a - the eaten
  ones being raised again.
- **The navies are not dented**: 91k FP and 12k a month of yards, 6 yards eaten as before. The order was never
  aimed at the yards; it is worlds occupied (15 against 11) that moved, by 4, in one game.
- Prongs: 11 held, all 11 sailed (median 30 days), 11 log lines for it (714 before the fix). Hegemony had 4
  expeditions out at once.

## s105 - hw348a: military first, then the shipyards (2026-12-14 17:47-17:59)

One game, 627 days from hw343a's war day 1,296, jar 17:45:55 = s104's + `claimRank`, HEAD a516b20f + working
tree. 0 exceptions, 62 days a minute. Against hw347a (s104, defences first only) and hw345a (s102, the old order).

| w1,296-1,916 | hw348a | hw347a | hw345a |
|---|---|---|---|
| Yards claimed / eaten | 25 / 14 | 18 / 6 | 16 / 7 |
| Yards built or rebuilt / upgraded | 45 / 36 | 39 / 37 | 38 / 36 |
| Yard output at w1,916 | 10k FP a month | 12k | 11k |
| Navies at w1,916 | 71k FP | 91k | 73k |
| Industries consumed | 74 | 63 | 55 |
| Stations claimed / eaten / taken back | 19 / 7 / 1 | 10 / 8 / 2 | 0 |
| Districts taken / retaken, worlds fully occupied | 121 / 5, 19 | 102 / 8, 15 | 95 / 6, 11 |
| Strikes / landings / lift-offs | 25 (212k FP) / 41 / 20 | 17 (94k) / 29 / 11 | 19 (150k) / 33 / 12 |
| Human expeditions, home at median | 20, 71% | 27, 99% | 31, 90% |
| Hives eradicated; hives, strata at w1,916 | 11; 137, 878k | 27; 122, 762k | 27; 128, 516k |

- **The yards are eaten twice as often** (14 against 6-7) and come third on a world at the median, after its
  defences; two worlds with no defence standing lost a Heavy Industry first.
- **The humans rebuild as fast**: 45 yards built or rebuilt. Output ended 2k a month lower and the navies 20k
  lower than hw347a's, level with hw345a's. Hegemony ended at 1k FP of hulls.
- **The war went the swarm's way in this game** - 25 strikes for 212k FP, 11 hives lost against 27, expeditions
  home at 71% - and one game does not say how much of that is the order: the strikes were also more and larger.
- Ancyra's station was claimed three times, once at each of three landings (w1,484, w1,676, w1,906), the first two
  landings destroyed with the claim standing: no loop. 19 station claims, 7 eaten, 1 taken back, the rest ended
  with their landing.
- Prongs: 22 held, 19 sailed (median 18 days), 2 dropped at the limit.

## s106 - hw349a/b and hw350a/b: the humans rebuild only (2026-12-14 18:17-20:18, the user's trial)

Two seeds (a AphelionDysnomia, b AmaruDugas), 3,800 days from the new-game saves, `threatinc_humansRebuildOnly`
on for the run (`facts.md`, TRIAL 2026-12-14 18:10), HEAD a516b20f + working tree, 0 exceptions in all four.
Against hw343a/b (jar 10:18, humans building freely) - which also lacks the afternoon's changes (hold at the
sighting, several expeditions, the prong wait, military first then the yards), so the columns differ by more
than the switch.

**hw349a/b (jar 18:16:45) is not the test**: the switch also blocked the mobilisation Waystation, no world was a
base (`IncursionManager.isBase`), and neither game launched one expedition in 3,800 days - every muster read
"no known Threat world in reach of a base". It is a game with no human offensive: 385 and 422 hives, 14.7M and
14.8M strata in the w3,500 era, navies 192k and 217k FP sat at home. 88 days a minute.

**hw350a/b (jar 19:05:08, the Waystation allowed)**, 55 days a minute:

| | hw350a w3,580 | hw343a w3,580 | hw350b w3,140 | hw343b w3,140 |
|---|---|---|---|---|
| Hives, strata | 300, 7,099k | 263, 816k | 225, 1,663k | 225, 1,956k |
| Navies, yards a month | 42k FP, 0 | 769k, 17.0k | 38k, 4.0k | 796k, 16.9k |
| Swarm strikes, landings | 127, 255 | 53, 98 | 76, 161 | 28, 51 |
| Worlds fully occupied | 93 | 27 | 55 | 6 |
| Structures eaten (yards, stations) | 320 (9, 43) | 111 (13, 0) | 161 (4, 23) | 30 (4, 0) |
| Restores, other builds | 190, 0 | 80, 224 | 141, 0 | 19, 204 |
| Expeditions, hives eradicated | 80, 19 | 166, 81 | 88, 22 | 161, 73 |

- **The switch works**: no build, upgrade or conversion but the restores, in either game.
- **The yards the sector starts with give 3-4k FP a month**, and the navies stay at 35-45k FP all game against
  330-800k. The muster's wait is hulls (706 and 1,669 times), not supplies or fuel.
- **It is a contest to about w2,000** (hw350a: 75 expeditions, 18 hives eradicated by then) **and then the humans
  go under.** hw350a: w2,000-2,500 the swarm lands 94 times and eats 169 structures, 7 of them yards; the
  factions' supplies income reads +0 a month - what makes supplies is what is eaten - and the restores stall on
  supplies (122, 452, 385 "holds N supplies to restore" a 500-day era, none started after w3,500). At the end no
  faction has a working yard or a hive in reach; 332 hives, 9.3M strata. hw350b holds longer - yards 3-4k to
  w3,500, then 0.6k as 99 structures go in the last era; 277 hives, 4.4M strata at w3,806.
- **At w3,140 seed b's hive count is the same with a twentieth of the navy** (225 and 225, strata 1.66M against
  1.96M): the 796k FP of hw343b bought 51 more hives eradicated and 49 fewer worlds occupied, not fewer hives.
- hw350b ran at 6-12 days a minute from w2,860 to about w3,000 and then recovered. 307 fleets at w2,945, 84 at
  w3,125 - not a flood; 5-7 strikes of 111-118k FP were in flight, the largest one fleet of 42,636 FP. Cause
  not traced.

### s106, looked into (the user, 20:30: "they run out of supplies and can't rebuild? ... investigate any other issues")

- **Why the supplies end.** Only Heavy Industry and Orbital Works make supplies in vanilla (size - 2; Light
  Industry's and Tech-Mining's lines are commented out in the API source). The sector starts with about 40 units
  of it. A faction banks up to the larger of its own making and the sector's best exporter (`Reserve budget:`):
  hw350a's log reads made 14 / best 10 at w1,000, made 0 / best 5 for six of seven factions by w2,500, and
  made 0 / best 0 / banked 0 for all seven from w3,000.
- **Why the yards do not come back: `ThreatCoreBuild.restoreStep` restores the quickest build first, and the yard
  is the slowest** (Orbital Works 150 days against 60-90). hw350a spent 444k supplies on 190 restores - Ground
  Defenses 37, Patrol HQ 29, Mining 28, Heavy Batteries 27 - and 2 of its 9 eaten yards (6k: an Orbital Works
  restores for its 3,000 upgrade price); 160 of the 190 were eaten again at the next landing. hw350b: 527k on
  215 restores, 3 yards of 9, 113 eaten again. Chicomoztoc lost its Orbital Works at w2,346, restored Patrol HQ
  and Mining three times over and lost them three times, and never started the yard; no yard restore was ever
  held for supplies - the pass never reached it. With building allowed `yardStep` (yards first, every pass)
  raises a new Heavy Industry instead, so the shipped game does not stall this way (hw348a: 14 eaten, 45 built).
- **The swarm lands on worlds it has already stripped**: 74 of hw350a's 238 landings (12 of 170 in hw350b, 2 of
  64 in hw343a) lifted off within 15 days with "nothing left to claim". `pickStrikeTarget` and
  `ThreatOffensive` ask `ThreatOccupation.worthEating` of the target, but the strike is at a SYSTEM and
  `ThreatStrikeFGI.doCustomRaidAction` lands a party on each of its worlds without asking (Athulf 10 times).
- **The slow patch was a relief trickle, and the player's parked fleet set it off.** hw350b w2,800-3,100: 423
  relief sends, 344 of them under 100 FP (14-23 FP each, a day's hulls), 648 to Jangala over the game, 130-207
  guard task forces in flight, 6-20 days a minute. The harness's player fleet (35 FP) sits over Jangala from the
  start; `ThreatFleetOrders.playerAtTheWall` reads any player points over an invaded world as the commitment
  and lifts `reliefEnough`, `jointEnough` and the one-body stand-down ("Relief follows the player: 35 FP of the
  player's over Jangala ... 3616 FP against 11425"). A player docked at an invaded world does the same. No
  floor on a relief's size stands behind those gates.

### s106, fixed (jar 2026-12-14 22:04, HEAD a516b20f + working tree; built, NOT RUN)

The user, 22:00: "Yes" to yards-first rebuilding with the two bug fixes.

- **The restore order** (`ThreatCoreBuild.restoreStep`, `restorePick`, `restoreRank`; knob
  `threatinc_restoreYardsFirst`): shipyards, then everything else not military, then the military, the quickest
  build within a class. Of a faction's sites the one with a yard to restore starts first (one restore a pass); a
  site whose yard waits on supplies restores nothing else, its hold being the yard's. Other sites carry on - a
  waiting yard does not stop them (their funds are their own reach). Not covered: a yard on a world of no war
  faction (Kapteyn Starworks) is still never restored.
- **No landing for nothing** (`ThreatStrikeFGI.doCustomRaidAction`, knob `threatinc_strikeLandsOnlyToEat`): a
  first landing needs `ThreatOccupation.worthEating` of its own world; log "Strike landing at X skipped: nothing
  on it to claim" (quiet, by world). A front already down is reinforced as before. The strike still bombards the
  world from orbit.
- **Relief with real weight** (`ThreatFleetOrders.playerAtTheWall`, `reliefTooSmall`; knobs
  `threatinc_reliefPlayerMinFP` 100, `threatinc_reliefMinFP` 100): the player's points over the world must reach
  100 to lift the gates; a relief under 100 FP that does not cover what is owed is held before it is built
  ("Relief held: ... under the least relief of 100") and stood down if it comes out of the build that small, the
  owner's and the coalition's alike.

To check in a run: restores of `orbitalworks` / `heavyindustry` against yards eaten; "skipped: nothing on it to
claim" against landings lifting off within 15 days; relief sends under 100 FP (hw350b 754) and "Relief follows
the player" lines (should be none with a 35 FP player fleet).

## s107 - the night of 2026-12-14/15: the three fixes run (hw351, hw352, hw353)

Jar 22:04:01 = HEAD a516b20f + working tree (origin/main fetched 22:30, nothing new). The two seeds
(a AphelionDysnomia, b AmaruDugas), 3,800 days, one batch after another (`scratchpad/hw340/run-night1.ps1`):
hw351 rebuild-only with the three fixes, hw352 the shipped defaults, hw353 rebuild-only with
`restoreYardsFirst` false. Analysis scripts: `tot.pl`, `eras.pl`, `fix.pl`, `regap.pl`, `dumpmax.pl`, `reinf.pl`.

### hw351a/b - rebuild-only, the three fixes on (against hw350a/b, jar 19:05, no fixes)

46 minutes, 90 days a minute to the end in both (hw350: 70 minutes, hw350b 6-20 a minute for 300 days), 0 exceptions.

| | hw350a | hw351a | hw350b | hw351b |
|---|---|---|---|---|
| yards eaten / yard restores | 9 / 2 | 16 / 14 | 9 / 3 | 20 / 19 |
| restores / eaten, all | 190 / 336 | 328 / 429 | 215 / 287 | 324 / 411 |
| landings / lifting off within 15 d | 238 / 74 | 208 / 0 | 170 / 12 | 182 / 1 |
| "skipped: nothing on it to claim" (quiet lines) | - | 68, 24 worlds | - | 39, 18 worlds |
| relief sends / under 100 FP | 197 / 15 | 161 / 9 | 1,092 / 754 | 193 / 11 |
| guard fleets in flight, peak | 22 | 18 | 207 | 26 |
| hives / strata at the end | 332 / 9.3M | 332 / 10.5M | 277 / 4.4M | 292 / 5.6M |
| navies / yards a month at the end | 41k / 0 | 27k / 0.5k | 36k / 0.6k | 54k / 2.1k |
| expeditions / hives eradicated | 80 / 19 | 73 / 12 | 109 / 31 | 153 / 28 |

- **The restore order works.** A yard's restore starts within a day of the swarm lifting off (Asher w1,207 ->
  w1,208, Chicomoztoc w1,376 the same day, 14 of 16 and 19 of 20; the two never restored are Kapteyn Starworks,
  a pirate world, and a yard eaten at the end). hw351b's supplies budget never reads 0 (hw350b's did not either);
  hw351a's reads 0 for every faction at w3,000 and is back at made 5 / best 5 by w3,500 (hw350a: 0 from w3,000 on).
- **It does not change who wins.** A game without new yards is still lost: navies 27-54k against 5-10M strata.
  The yard is eaten again - Nova Maxios six times, Chicomoztoc five in hw351b - and a third to a half of the yard
  restores are landed on again before the 150-day build is out (`regap.pl`: days from the restore to the next
  landing there, yards, a: 0-30 3, 31-150 1, later or never 10; b: 0-30 4, 31-150 6, later or never 9). A
  producer under construction is claimable by design (`ThreatOccupation.producers`, fix 3 of hw305), so a
  strike already in the system eats the site: Nova Maxios paid 3,000 at w3,185, was landed on at w3,187, the
  site claimed at w3,199 and consumed at w3,251, and paid 3,000 again the next day. Of all restores 10% (a) and
  10% (b) are landed on within 30 days, 70% not within 150.
- **No landing for nothing works**: 0 and 1 landings lift off within 15 days (74 and 12).
- **The relief floor works**: no "Relief follows the player" line, 9 and 11 sends under 100 FP - each covered
  what was owed - and the guard fleets in flight peak at 18 and 26 (hw350b 207).
- Dumps: most fleets in flight 173 (a, w1,959) and 265 (b, w2,255), of them 82 and 207 swarm reinforcements; the
  207 are one strike gathering at Duzahk (165 of 214 bound there at the w2,675 peak, 16 in the next dump but
  one) - the known gathering (`facts.md`, "206 shifting swarms"), not a leak. Biggest single fleet 37.7k and
  39.9k FP, a strike.

### hw352a/b - the shipped defaults, the first full-length run of the 2026-12-14 changes

50 minutes, 80 days a minute, 0 exceptions. Against hw343a/b (jar 10:18 of the same day: before several
expeditions at once, the swarm strike prong's staging wait, defence-first consumption, stations eaten and the
station ladder, yards next, and the three fixes of 22:04; hw343 was stopped at w3,583 / w3,141).

| | hw343a | hw352a | hw343b | hw352b |
|---|---|---|---|---|
| hives / strata at the end | 264 / 0.9M | 329 / 2.0M | 225 / 2.0M | 296 / 3.6M |
| navies / yards a month | 769k / 17.0k | 416k / 13.3k | 796k / 16.9k | 310k / 11.0k |
| strikes / landings / worlds occupied | 53 / 98 / 27 | 78 / 151 / 53 | 28 / 51 / 6 | 87 / 143 / 57 |
| eaten (yards, stations) | 111 (13, 0) | 235 (25, 40) | 30 (4, 0) | 259 (35, 40) |
| restores / other builds | 80 / 224 | 138 / 319 | 19 / 204 | 153 / 311 |
| expeditions / hives eradicated | 166 / 81 | 190 / 59 | 161 / 73 | 133 / 28 |
| muster waits on fuel / fuel past the passage | 126 / 119 | 1,174 / 402 | 42 / 60 | 694 / 319 |
| relief sends (FP) | 182 | 269 (610k) | 39 | 310 (752k) |
| most fleets in flight (reinforcements of them) | 248 (224) | 347 (280) | 295 (272) | 346 (333) |

- **A contested war to the end in both seeds**: the swarm bites (235-259 structures eaten against 30-111, 53-57
  worlds occupied) and the navies stand at 310-416k where they stood at 770-800k; neither side collapses.
  Three factions are down to 2-4k FP of navy at the end (a: Luddic Church, Tri-Tachyon; b: Luddic Church,
  Sindrian Diktat, Luddic Path).
- **FUEL is what holds the human expeditions now** (`Navy X: musters at ... - fuel N of M`): 1,174 and 694
  waits on fuel (hw343: 126 and 42), every faction, from w1,500 to the end, while supplies pile up - hw352a's
  Hegemony holds 1.4-1.6M supplies at +24k a month and 49-83k fuel at +7-16k against 13-24k spent ("holds"); one
  expedition of 1,613 FP at 35 ly asks 22.8k. Fuel Production built to answer it: 6 in hw352a
  (`ThreatCoreBuild.answerShortage` needs a free industry slot at a colony that can import the inputs, and the
  yard step takes the pass first; `convertStep` only ever turns a Fuel Production INTO a yard). Not changed -
  the user's call.
- **BUG, pre-existing, FIXED in source 2026-12-15 00:15: a second shipyard "restored" beside the one the yard
  step had already raised.** Eldfell (hw352a) lost its Heavy Industry at w1,508; the yard step built a new one
  there (w1,579, 5,000) and upgraded it to Orbital Works (w1,700); the day that finished `restoreStep` restored
  "heavyindustry" - `m.hasIndustry(id)` reads false with the upgrade standing - for 5,000 more, and the yard step
  paid 3,000 to upgrade that into the Orbital Works it already had (w1,970). 4 worlds in hw352a, 5 in hw352b, 2
  in hw343a, 1 in hw348a (`scratchpad/hw340/dup.pl`); none in the military or ground-defence chains in these
  runs. `ThreatCoreBuild.restorePick` now drops a consumed id whose upgrade chain stands on the world
  (`ThreatOccupation.chainMate`, above or below), and `reinstallItems` puts what the eaten structure had
  installed onto its upgrade when that is what stands.
- **The three fixes in the shipped game**: yards 25 eaten / 11 restored and 35 / 17 (the yard step raises the
  rest); 6 and 15 "skipped: nothing on it to claim" lines, 1 and 0 landings lifting off within 15 days; 0 and 2
  relief sends under 100 FP, no "Relief follows the player".
- **Reinforcements in flight peak at 282 and 333** (140k and 163k FP, median fleet 310-320 FP) and are 30 and 0
  two dumps later: strike gatherings, three at once at the hw352b peak (Alpha Kestral 125, Tia 100, Penelope's
  Star 85). The known gathering, not a leak (hw343: 224 and 272).
- Notices to the player: 582 in hw352a over 3,800 days (hw343a 506), Threat Landing 104, Hive Found 101,
  Expedition Landed 92 the most.

### hw353a/b - rebuild-only with `restoreYardsFirst` FALSE (the other two fixes on)

48 minutes, 84 days a minute, 0 exceptions. The restore order alone, against hw351a/b:

| | hw353a (quickest first) | hw351a (yards first) | hw353b (quickest first) | hw351b (yards first) |
|---|---|---|---|---|
| yards eaten / yard restores | 5 / 1 | 16 / 14 | 9 / 4 | 20 / 19 |
| days from a yard's loss to its restore | 214 | 0-29 for 13 of 14, one 1,150 | 413, 590, 212, 213 | 1-15 for 15 of 19, the rest 37-147 |
| supplies budget read 0 for every faction | never | at w3,000 only | from w2,500 to the end | never |
| hives / strata at the end | 301 / 3.9M | 332 / 10.5M | 379 / 6.7M | 292 / 5.6M |
| navies / yards a month at the end | 35k / 0.8k | 27k / 0.5k | 26k / 0 | 54k / 2.1k |
| expeditions / hives eradicated | 128 / 22 | 73 / 12 | 65 / 15 | 153 / 28 |

- **The order is what brings the yards back**: quickest-first restores a yard 200-600 days after its loss or
  never, and hw353b repeats hw350a's stall (budget 0 for all seven factions from w2,500). Yards-first restores
  it the next day as a rule (the medians 1 and 1) and the budget holds; the one long wait is Kazeron in hw351a,
  w2,679 to w3,829, across the w3,000 trough.
- **The outcome of a rebuild-only game does not follow the order**: seed a ends worse for the humans with
  yards first, seed b better, and hw350a / hw353a (the same order, the same seed) end at 9.3M and 3.9M strata -
  the spread between two runs of one seed is as wide as the spread between the orders. The swarm eats more
  yards when more stand (16-20 against 5-9).
- The other two fixes hold with the old order: 1 and 0 landings lifting off within 15 days, no "Relief follows
  the player", 11 and 17 relief sends under 100 FP (each covering what was owed).

### hw354a/b - the shipped defaults again, on the jar of 01:01:31 (the chain fix), a snapshot every 1,900 days

52 minutes, 80 days a minute, 0 exceptions. Second script of the night (`scratchpad/hw340/run-night2.ps1`).

| | hw352a | hw354a | hw352b | hw354b |
|---|---|---|---|---|
| hives / strata at the end | 329 / 2.0M | 291 / 5.9M | 296 / 3.6M | 260 / 1.4M |
| navies / yards a month | 416k / 13.3k | 72k / 2.2k | 310k / 11.0k | 232k / 5.2k |
| strikes / landings / worlds occupied | 78 / 151 / 53 | 160 / 319 / 129 | 87 / 143 / 57 | 103 / 206 / 86 |
| eaten (yards, stations) | 235 (25, 40) | 385 (57, 67) | 259 (35, 40) | 313 (42, 52) |
| Heavy Industry built / upgraded to Orbital Works / yards restored | 62 / 59 / 11 | 73 / 66 / 25 | 69 / 57 / 17 | 72 / 62 / 7 |
| expeditions / hives eradicated | 190 / 59 | 104 / 22 | 133 / 28 | 191 / 34 |
| muster waits on fuel / hulls | 1,174 / 407 | 352 / 790 | 694 / 461 | 786 / 821 |
| second yard restored beside its upgrade (`dup.pl`) | 4 | 0 | 5 | 0 |

- **The chain fix works**: no restore beside a standing chain-mate in either game; kept items reinstalled 4 and 6 times.
- **ONE SEED, ONE CONFIGURATION, TWO DIFFERENT WARS.** hw352a and hw354a differ only by the chain fix, which
  first matters at w1,850, and they are apart from the first census (w500: 63 hives and 380k strata against 69
  and 295k; w1,500 era: navies 166k against 111k, swarm fleets 94k against 155k). hw352a ends with the navies at
  416k and the yards at 13k a month; in hw354a the swarm eats 57 yards (the humans raise 73 Heavy Industries and
  restore 25 yards and lose them), the Independents end with no navy, the navies stand at 72k and the humans
  launch 5 expeditions after w3,000. Seed b moves the other way (strata 3.6M -> 1.4M). A single pair of runs
  cannot rank two configurations by outcome: hw350a / hw353a (9.3M and 3.9M strata) said the same. Counts of a
  mechanism (duplicate restores, landings for nothing, relief sizes) are comparable; who wins is not.
- **Save size**: hw354a 21 MB at w1,901 and 26 MB at w3,819; hw354b 19 MB at w1,923 (its end snapshot was not
  taken - the game reached its days first). hw343a 22-23 MB at w3,170-3,470, hw342a 25 MB at w3,788, hw349a/b
  22-23 MB at w3,800, 11 MB at w340. No bloat.

### hw355a/b - the shipped defaults with `threatinc_expeditionFuelPerPointLY` 5 (10): fuel at half its cost

45 minutes, 93 days a minute, 0 exceptions. An experiment, not a proposal; the knob is back at 10.

| | hw352a | hw354a | hw355a (fuel 5) | hw352b | hw354b | hw355b (fuel 5) |
|---|---|---|---|---|---|---|
| expeditions / hives eradicated | 190 / 59 | 104 / 22 | 320 / 48 | 133 / 28 | 191 / 34 | 34 / 6 |
| muster waits: fuel / fuel past the passage / hulls / supplies | 1,174 / 402 / 407 / 136 | 352 / 161 / 790 / 297 | 755 / 401 / 1,020 / 512 | 694 / 319 / 461 / 390 | 786 / 425 / 821 / 365 | 267 / 44 / 354 / 532 |
| navies / yards a month at the end | 416k / 13.3k | 72k / 2.2k | 483k / 12.3k | 310k / 11.0k | 232k / 5.2k | 120k / 0.9k |
| hives / strata at the end | 329 / 2.0M | 291 / 5.9M | 221 / 0.7M | 296 / 3.6M | 260 / 1.4M | 367 / 13.1M |
| yards eaten | 25 | 57 | 29 | 35 | 42 | 72 |

- **In the game the humans held (a), half-price fuel gave 320 expeditions against 190 and 104, and the waits
  moved to hulls (1,020)**; the swarm launched one strike after w3,500. Fuel does hold the expeditions at 10.
  The 320 expeditions razed 48 hives, fewer than hw352a's 190 did (59).
- **In the other (b) the humans collapsed all the same**: 72 yards eaten by w2,500, yards at 1-2k a month, no
  expedition after w2,500. Cheap fuel does not stop the spiral.

### The collapse, looked into (hw354a, hw355b): the yards go, then the supplies, then the bases

Two of the six shipped-configuration games of the night ended with the humans beaten (hw354a, hw355b), and the
rebuild-only games all did. The same sequence each time:

- **The swarm eats the yards faster than they come back**: 57 and 72 eaten (25-42 in the four games that held),
  against 73 Heavy Industries built and 25 yards restored in hw354a. Yard output falls from 12-14k a month to
  1-2k and the supplies with it (only yards make supplies): hw355b's budgets and `musters ... - supplies 0 of
  21,657`.
- **Then nothing is restored**: hw355b restored 79 of 318 structures eaten. Chicomoztoc, the Hegemony's capital,
  lost five structures at w2,742, held 265-1,000 supplies "to restore mining" for 210 days, paid for the Mining
  at w2,955, then held 2,250 for Refining until the swarm landed again at w3,154 - its military never restored:
  the order is yards, the other producers, the military LAST (the decision of 2026-12-14 22:00).
- **Then the worlds stop being bases** (`IncursionManager.isBase`: a military structure and a working
  Waystation). hw355b: 42 Patrol HQs, Military Bases and High Commands eaten, 4 restored and 10 Patrol HQs raised
  by the ladder. Bases of the seven factions, of their 50 worlds (`scratchpad/hw340/bases.pl`): 25 at w1,384, 21
  at w1,834, 9 at w2,284, 7 at w2,734, 2 at w3,184 and at the end - the Hegemony 0 of 12, the Independents 0 of
  12. From w2,500 the navies (84-120k FP, never lost) launch nothing: 244 "no known Threat world in reach of a
  base" with 261-367 hives standing. The games that held keep 20-30 bases throughout (hw352a, hw355a, hw343a).
- Base counts fall in the rebuild-only games under either restore order (hw350a 30 -> 6 and hw353b 28 -> 4 with
  quickest-first; hw351a 29 -> 7 and hw351b 28 -> 15 with the military last), so the order is not shown to cause
  it; the military eaten FIRST (the decision of 2026-12-14 17:40) is what makes a struck world stop being a base,
  and the order decides how long it stays so when supplies are short.
- Nothing changed. What could be: the structure that makes the world a base again restored straight after the
  yard; a floor under supplies income when no yard stands (the trickle or the free recovery offered on
  2026-12-14 and not taken); or nothing - the swarm winning a war the player stays out of.

### hw356a/b - saves of 2026-12-13 loaded on the jar of 2026-12-15 01:01, 800 days

Both load and run with 0 exceptions. hw356b (hw340b's snapshot at w2,284, a jar from before every change of
2026-12-14) is a live war: 71 days a minute, 31 strikes, 64 landings, 142 structures eaten (20 yards, 25
stations - none had been eaten in that save before), 55 restores (7 yards), 13 landings skipped for nothing, 68
expeditions, 15 hives razed, navies 327k at w3,101. hw356a is no test of the war: hw338a, the game its save came
from, never had one (4 hives and 9,901 strata from its first census to its last); it shows only that such a
save loads and ticks. hw359a replaces it (hw340a's snapshot at w2,219, a strong swarm): 0 exceptions, 57 days a
minute, 55 strikes, 193 structures eaten (46 yards, 32 stations), 57 restores (9 yards), 11 expeditions, the
navies down to 92k at w3,028.

### hw357a/b, hw358a/b - the shipped defaults twice more (jar 01:01:31): eight games of one configuration

Third script (`scratchpad/hw340/run-night3.ps1`), 53 and 48 minutes, 78-80 days a minute, 0 exceptions in all
four, no second yard restored, 0-1 landings lifting off within 15 days, 0-14 relief sends under 100 FP.

The eight games on the shipped defaults (hw352 on the 22:04 jar, the rest on 01:01), at day 3,800:

| | navies | yards a month | bases of 50 worlds | yards eaten | hives / strata | expeditions / razed | |
|---|---|---|---|---|---|---|---|
| hw352a | 416k | 13.3k | 20 | 25 | 329 / 2.0M | 190 / 59 | holds |
| hw354a | 72k | 2.2k | 15 | 57 | 291 / 5.9M | 104 / 22 | collapses |
| hw357a | 404k | 12.8k | 24 | 33 | 257 / 2.5M | 209 / 45 | holds |
| hw358a | 122k | 6.1k | 9 | 66 | 311 / 2.9M | 163 / 28 | collapses |
| hw352b | 310k | 11.0k | 25 | 35 | 296 / 3.6M | 133 / 28 | holds |
| hw354b | 232k | 5.2k | 22 | 42 | 260 / 1.4M | 191 / 34 | holds |
| hw357b | 96k | 6.9k | 8 | 85 | 328 / 4.4M | 79 / 20 | collapses |
| hw358b | 259k | 11.0k | 22 | 34 | 233 / 2.8M | 200 / 50 | holds |

- **Three of eight collapse, either seed** (navies under 125k, under 16 bases, 57-85 yards eaten); five hold at
  230-420k with 20-25 bases and 25-42 yards eaten. No game ends with the swarm beaten: 233-329 hives stand in
  every one, 20-59 razed.
- In the collapsed games five or six of the seven factions end with a navy under 10k (hw357b: the Independents and the
  Church at 0, the Hegemony alone at 74k).
- Fuel is the first wait in seven of the eight (565-1,174 musters waiting on fuel; hw354a 352, behind hulls).

## s108 - 2026-12-15 morning: the free restore, no fuel cover, the mission's fuel (hw360a/b, jar 07:19)

The user's three decisions of the morning (`facts.md`, 07:00 and 07:15): what the swarm ate is restored yard,
military, rest and FREE; the depots issue no fuel against a colony's fuel shortage; an NPC navy's expedition
loads its passage, its planned sat bombs and a day of bombardment, not every unit its base holds. Shipped
defaults, both seeds, 3,800 days, 47 minutes, 81 days a minute, 0 exceptions, HEAD a516b20f + the working tree.

| | hw358a | hw360a | hw358b | hw360b |
|---|---|---|---|---|
| navies / yards a month at the end | 122k / 6.1k | 84k / 5.2k | 259k / 11.0k | 546k / 11.3k |
| hives / strata at the end | 311 / 2.9M | 306 / 3.0M | 233 / 2.8M | 231 / 1.0M |
| strikes / landings | 101 / 201 | 158 / 300 | 87 / 190 | 64 / 107 |
| eaten (yards) / restored (yards) | 355 (66) / 151 (18) | 423 (66) / 284 (65) | 245 (34) / 140 (11) | 172 (25) / 116 (23) |
| bases of 50 worlds, w2,800 / w3,400 / end | 22 / 10 / 9 | 31 / 30 / 28 | 29 / 23 / 22 | 35 / 36 / 36 |
| expeditions / hives razed | 163 / 28 | 80 / 12 | 200 / 50 | 326 / 94 |
| muster waits: fuel / fuel past the passage / hulls | 1,146 / 276 / 528 | 222 / 155 / 1,119 | 565 / 424 / 769 | 722 / 557 / 726 |
| fuel banked / issued as cover | 6.8M / 2.2M | 4.2M / 0 | 8.3M / 1.6M | 7.7M / 0 |
| fuel loaded a launch / passage | 20.5k / 9.1k | 22.6k / 7.4k | 27.3k / 10.0k | 19.6k / 10.6k |
| sieges landed ready / dry | 423 / 362 | 205 / 104 | 480 / 229 | 665 / 781 |

- **The restore**: no "holds N supplies to restore" line in either game; 65 of 66 and 23 of 25 yards eaten came
  back (18 of 66 and 11 of 34); no second yard beside a chain-mate. **The bases hold**: 26-33 and 29-36 all war,
  where the collapsed games of s107 ended on 8-15. "No known Threat world in reach of a base": 28 and 13 lines.
- **Fuel**: no cover issued. hw360b banked 7.7M, loaded 6.4M on 326 expeditions (190-209 the best before) and
  razed 94 hives (59 the best before); fuel is still its first wait (722 + 557), at half again the launches. A
  siege's load past its passage and bombs fell from 27-29% to 14%; the planned sat bombs rose (112 for 1.4M; hw357a
  80 for 1.05M). More sieges land with their bombardment run dry (781 of 1,446; hw358b 229 of 709).
- **hw360a is still a lost game for the humans' navy** - 84k, yards 5.2k a month, 12 hives razed - under 158
  strikes and 300 landings (hw354a: 160 strikes, 72k). What changed in it: the worlds stay bases, the yards
  come back, and the muster waits on HULLS (1,119) rather than fuel or a base. One game a seed: the outcomes do
  not rank the build (s107), the counts above do.
- Core pass starts other than restores: 101 and 93, with 165 / 195 upgrades (hw358: 150 / 128 and 238 / 199).
  NOT a fall in new building (corrected the same morning): the old figure counted the yard step re-buying eaten
  yards as new ones (hw357a: 24 after w2,000; hw360a: 2) - the free restore does that now. `tot.pl`'s "other
  builds" reads wrong on this jar (a free restore logs no "builds" line).
- **Why hw360a's navy stays at 84k** (`facts.md`, "WHY DID hw360a's NAVY"): the swarm opened at w1,707, 400-550
  days later than in the four other seed-a games, at 167 hives; the hulls lost are the same as in the game that
  held (507k, 497k) and the yards made 590k against 900k - 66 yards eaten, 33 of 141 occupations begun INSIDE the
  180-day gutted hold, on the yard being rebuilt. The hold fixed after this run (jar 08:27, not run).
- Fleets in flight peak 263 and 298 (reinforcements 208 and 254, the strike gathering); relief under 100 FP 10
  and 2; landings lifting off within 15 days 0.

## s109 - 2026-12-15 08:52: rebuild only as the rule, the gutted hold on landings, the late war's head start (hw361a/b, jar 08:47)

Both seeds, shipped settings (`humansRebuildOnly` true, `restoreFree`, `strikeSparesGutted`, `lateWarBoostMult` 1).
STOPPED BY HAND at 09:32, war day 2,995 and 2,929 of 3,800 (the user, working: "computer is becoming unusable" -
two games at once); 0 exceptions, settings restored, dumps 101 / 99 in `tools/warsim/validation/hw361a|b`.

| at the stop | hw361a | hw361b | hw360a / b at the end (building on) |
|---|---|---|---|
| war opened | w1,378 | w1,136 | w1,735 / w1,124 |
| navies | 87k | 22k | 84k / 546k |
| yards a month | 4.5k, 2.2k at the stop | 0.9-2.8k | 5.2k / 11.3k |
| hives, strata | 232, 1.7M | 240, 2.2M | 306, 3.0M / 231, 1.0M |
| strikes, landings | 42, 93 | 123, 163 | 158, 300 / 64, - |
| structures eaten (yards) | 71 (1) | 328 (9) | 423 (66) / 172 (25) |
| restores | 49 | 271 | 284 / 116 |
| expeditions, hives eradicated | 136, 27 | 37, 4 | 80 / 326 |
| hulls lost | 236k | 107k | 507k / - |
| bases | 29-31 | 24-31 | 26-33 / 29-36 |

- **The gutted hold works**: occupations begun within 180 days of the last lift-off 0 of 37 and 0 of 104 (33 of
  141 in hw360a); "skipped: gutted and left, the hold stands" 1 and 42. Yards eaten 1 and 9.
- **Rebuild only builds nothing**: 0 "builds" and 0 "upgrades" lines from the core pass in both.
- **The head start fired on seed a only** (opened w1,378: 5 months): depots seeded with 11 months, 27k FP of
  hulls over six factions (Hegemony 8.4k). Seed b opened at w1,136, before day 1,200: nothing, as designed.
- **Seed a holds at about what building gave it** (87k against 84k, half the hull losses, 27 hives eradicated).
  **Seed b is lost under rebuild only**: 22k of navy all game against 546k with building on, 37 expeditions
  against 326, 85 worlds occupied. Its starting yards make 1.9k a month before the war and never more than 2.8k.
- **NOT EXPLAINED: yards standing and making nothing** (hw361b). Tri-Tachyon reads 0 FP a month from w1,475 to
  the stop - Culann's Orbital Works was claimed at w1,456, the landing bombarded out by relief at w1,466
  (`ThreatGroundFronts.landingBombardedOut` removes the front without `ThreatOccupation.releaseClaim`), no
  "consumed" line ever, and the second occupation (w2,444) does not find the yard among its claimables (4:
  batteries, station, base, refining). Independent 0 from w1,985, Hegemony 0 at w1,985-2,195, Sindria 0 at
  w2,015-2,135 with its yard unclaimed (its armaments supply fell 9 to 7 the same month). Three factions in one
  month reads as an input shortage (38 Mining and 15 Refining eaten in the game) but the log held no yard
  state. Read in the code afterwards: not a shortage (vanilla caps a yard's input deficit at size - 3, so it
  always makes 1 unit) and not a stale claim (the x0 cut is `ThreatGroundWarCondition`'s, gone with the front;
  vanilla drops a zeroed supply entry and the next apply makes it afresh). hw350b and hw351b (rebuild only, the
  trial) show the same 120-day zeros. Left: a disruption, or the yard gone without a "consumed" line. Jar 09:40 logs it each month: "Yards: F - world id N units, disrupted / building / short: ..."
  (`ThreatHulls.yardStates`). No save was left to inspect (the games were killed).

## s110 - 2026-12-15 09:47: the yard state log finds the dead yards (hw362b, seed b alone to day 2,200, jar 09:40)

One game (the user at the machine: one at a time), 26 minutes, 0 exceptions, settings restored, 75 dumps.
`ThreatHulls.yardStates` logs "Yards: F - world id N units, ..." each month.

- **THE CAUSE: A LANDING BOMBARDED OUT FROM ORBIT LEAVES EVERYTHING IT HAD CLAIMED CUT TO 0.** Chicomoztoc: Orbital
  Works claimed w1,297, the landing "bombarded to nothing" by relief at w1,355, and from w1,385 to the end the
  yard reads "0 units of 0", standing, not disrupted, not building; the next landing (w1,474) takes districts 4
  and 5 with nothing to claim. `ThreatGroundWarCondition` cuts a claimed industry's outputs x0; vanilla's
  `getAllSupply` lists only entries above 0, so neither the condition's apply nor its unapply ever reached the
  zeroed entry to take the x0 off. It lasted until the next SAVE (`BaseIndustry.writeReplace` drops zeroed
  entries) - which a player's game does and a test game never does. A claim released on the ground and not yet
  eaten kept it the same way.
- **How much of every long test this was** (`scratchpad/hw340/deadcuts.pl`: claims standing when a landing was
  bombed out, an upper bound - a yard eaten later and restored comes back whole): hw360a 141 industries, 27 of
  them yards; hw357b 93 (33 yards); hw358a 78 (26); hw360b 50 (17); hw361b 53 (5 yard claims; the game has 7 yards);
  hw361a 37 (1); hw362b 40 (3). The "collapse" games of s107 and hw360a's halved yard output are this at least
  in part; no long run before jar 10:16 measures the humans' production right.
- FIXED, jar 10:16, NOT RUN: `ThreatGroundWarCondition.dropCuts` drops the zeroed entries (as a save would) where
  a claim ends (`ThreatOccupation.releaseClaim`) and where the condition goes
  (`ThreatGroundFronts.syncSiegeState`); the reapply that follows makes them afresh.
- The other zeros are honest: "the swarm eating it", "building" (the 120-150 days of a restore), and
  "disrupted 106 d" / "89 d" on Sindria and Culann while the swarm held them (the station hold-down's clock is
  not it - cause not looked at; the yard came back at 3 units).

## s111 - 2026-12-15 10:47: rebuild only with the cut fixed (hw363b, seed b alone, 3,800 days, jar 10:16)

One game, 62 minutes at 61 days a minute (the user working on the machine), 0 exceptions, settings restored, 128
dumps. Shipped settings: rebuild only, free restore, the gutted hold on landings, the cut off with the claim.

- **The cut fix holds**: 45 landings bombarded out, 44 with claims standing, and no yard reads "0 units of 0" in
  599 yard-months (83 building, 30 being eaten). Occupations inside the 180-day hold 0 of 129; 48 landings
  turned away by it. Nothing built or upgraded.
- **Yards 2.9-4.2k a month all war** (0.9-2.8k in hw361b with the cut stuck), 18 eaten and 18 restored.
- **The navy still stands at 20-26k from w1,500 to the end**: the yards made about 300k FP and 300k were lost,
  283k of it with relief task forces (212 sends). Bases hold at 28-31 of 49 worlds; expeditions 105, hives
  eradicated 15. The swarm ends at 297 hives and 3.5M strata (hw360b, building on: 231 and 1.0M, navies 546k on
  11.3k a month, 326 expeditions) and occupied a world 118 times, 428 structures eaten, 378 restored.
- Reading: on seed b rebuild only leaves the humans 3-4k FP a month, relief spends all of it, and nothing is left
  to carry the war to the hives. The late war's head start does not apply (opened on time). Seed a (4.5k a month
  from its starting yards, 87k in hw361a) has not been run on this jar.

## s112 - 2026-12-15 12:16: a new sector from day 0 (hw364c, seed c `save_MorganDavid_6844879549691797796`, jar 10:16)

The user: "lets run a fresh general test new seed etc". The other-seed pristine saves are not on this machine,
so a new sector was generated through New Game (mercenary start, Normal, tutorial skipped, no skills picked;
`tools/test-harness/fastforward/launch-1080.ps1` = `launch.ps1 -MenuOnly` at 1920x1080, then `step.ps1` clicks read by a sonnet
agent, 2.5 minutes; New Game at 1486,467). One game, 3,800 days in 43 minutes at 89 days a minute, 0 exceptions,
settings restored, 128 dumps. The pristine save stays in the game's `saves` folder for later runs (not in the repo).

| | hw364c (seed c) | hw363b (seed b) |
|---|---|---|
| war opened | w1,269 (head start 2 months, 11k FP) | w1,136 |
| navies | 29k at w1,250, 185k at w3,000, 159k at the end | 20-26k |
| yards a month | 4.5k, 3.4k at the end; eaten 3, restored 3 | 2.9-4.2k; 18 / 18 |
| expeditions, hives eradicated | 259, 72 | 105, 15 |
| hives, strata at the end | 285, 2.0M | 297, 3.5M |
| strikes, landings, structures eaten, restores | 59, 106, 116, 77 | 139, 216, 428, 378 |
| hulls lost | 348k (117k of it in w3,000-3,250) | 300k |
| bases | 28-31 of 50 | 28-31 of 49 |
| muster waits: hulls / fuel / fuel past the passage | 988 / 572 / 520 | 2,150 / 8 / 54 |

- Every fix held: 32 landings bombarded out (26 with claims standing) and no yard left at 0 - one line,
  Raesvelg "0 units of 0" at w3,392, two days after its landing was destroyed at w3,390, 4 units the next month
  (the entries dropped by `dropCuts`, the market's figure a step behind); occupations inside the gutted hold 0 of
  46 (9 landings turned away); nothing built or upgraded; no fuel cover issued.
- Rebuild only is not what limits this sector: no yard was eaten until w3,250 and the navy grows by about 100
  FP a day for 1,700 days. FUEL is: the two factions with navies near 60k each (Hegemony 67k, Persean League
  59k) launched 40 and 34 expeditions in 2,500 days; their 3,000-FP musters ask 64-70k of fuel past the passage
  and find 5-10k at the base ("waits on fuel past the passage" 93 and 131, on the passage itself 128 and 182),
  banking 12-16k a month over the whole faction. `facts.md`, "WHY IS FUEL ALWAYS", cause 3 (the navy outgrows
  it) on a seed where the navy is allowed to grow.

## s113 - 2026-12-15 13:33: the three fuel fixes together (hw365c, seed c, jar 13:27) - stopped at w2,925, failed

Fuel by the War footing, part missions, the navy stages alone (`facts.md`, Decisions 13:10). The user
stopped it ("this is already test failed"). At w2,700 against s112 (hw364c): hives 242 (192), strata
1.76M (0.94M), strikes 60 (21), landings 108 (40), eaten 159 (26), navies 68k (125k), hives eradicated
9 (46). Launches 47 sieges / 34 raids / 24 bombings against 126 / 4 / 20: a raid left the day one
port's party was aboard and the marines never reached a siege. Fuel banked followed size (Hegemony
23.7k a month, Diktat 7.3k), colonies short of fuel 7% of colony-months (21%), no wait on a bombing's
fuel. The three changes are not separated; banking and staging have no clean run. 0 exceptions.

## s114 - 2026-12-15 14:22-17:25: five runs from one snapshot (hw366c-hw370c, seed c, war day 1,257 -> 2,800)

hw366c ran from day 0 (jar 14:22: part missions off, fuel banked by war footing, the navy stages alone) and left the
snapshot `save_MorganDavid_6844879549691797796hw366cd1257`; the user stopped it at w2,485. The four after it start
from that save (`-Bases "tag=...hw366cd1257" -Days 1543`), each one game alone, 0 exceptions, settings restored.

| run | jar | what changed |
|---|---|---|
| hw367c | 14:50 | reinforcements fly offline away from the player |
| hw368c | 15:26 | save, then send; the spending hold; no shortage cover (the hold stood over invaded factions - a bug) |
| hw369c | 16:22 | the hold lifts for an invaded faction; reinforcements live again |
| hw370c | 17:01 | no launch while an important world is invaded; a third of the navy stays home |

At war day 2,792:

| | hw367c | hw368c | hw369c | hw370c |
|---|---|---|---|---|
| hives | 204 | 99 | 177 | 150 |
| strata | 1.75M | 0.54M | 1.00M | 0.59M |
| swarm fleets FP | 105k | 61k | 73k | 42k |
| navies FP | 59k | 97k | 87k | 135k |
| strikes / landings | 43 / 76 | 33 / 56 | 49 / 90 | 27 / 60 |
| structures eaten | 84 | 119 | 136 | 74 |
| worlds occupied | 20 | 22 | 34 | 19 |
| hives eradicated | 12 | 32 | 17 | 34 |
| sieges / raids / bombings launched | 81 / 3 / 13 | 126 / 1 / 3 | 105 / 0 / 1 | 115 / 0 / 0 |
| landings destroyed by relief | 20 of 56 | 11 of 46 | 21 of 65 | 16 of 41 |
| FP firing in a relief bombardment | 1,176 | 1,453 | 780 | 1,132 |
| structures eaten a landing | 1.4 | 2.6 | 2.1 | 1.9 |
| task forces | 39 | 3 | 27 | 12 |
| convoys | 1,102 | 802 | 738 | 765 |

Days a real minute at w1,400 / 1,600 / 1,800 / 2,000 / 2,200 / 2,400 / 2,600: hw367c 84 84 74 70 67 42 45; hw368c
34 51 50 72 59 75 40 (analysis scripts beside the game early); hw369c 89 81 82 63 82 92 55; hw370c 78 79 60 60 77
84 80. Profiles (`tools/test-harness/profile/`, JFR, 180 s each): the mod on the stack 17-27%, no hot spot, nothing
that grows; the readings are in `facts.md`.

Read: offline reinforcements bought no speed (hw367c against hw366c). Save-then-send halves the swarm against the
old staging. The hold over an invaded faction halved relief bombardment (hw368c). The home guard gave the fewest
structures eaten and the largest navies with MORE sieges, each larger. Every column is one game.

## s115 - 2026-12-15 20:20-20:57: general seed test, one game (hw371c, seed c from day 0, jar 20:19)

Launched on the user's "run general seed test just the one game". HEAD a516b20f (= origin/main, fetched 20:15), jar 20:19:02,
rebuilt by a second session a minute before launch: this session's work (the relief fights as one, the swarm counts a navy once
per system, the home rules) and that session's (`aidCreditsPerMarine` 1,800, `occupationConsumeStations` false, `chainMate`).
3,804 days in 2,125 s (107 a minute), war day 3,806, 0 exceptions, settings restored, profiler attached (three recordings).

| at w3,806 | hw364c (jar 10:16) | hw371c |
|---|---|---|
| hives | 285 | 202 |
| strata | 2.00M | 1.04M |
| swarm fleets | 225k | 97k |
| navies | 159k | 180k |
| strikes | 59 | 45 |
| landings | 106 | 61 |
| worlds occupied | 37 | 14 |
| structures eaten | 116 (13 stations) | 78 (0 stations) |
| expeditions | 259 | 207 |
| hives eradicated | 72 | 46 |
| destroyed by relief | 32 of 73 landings | 14 of 46 |
| days a minute, late | 28-50 | 73-107 |

The relief rule: 145 battles started by `ThreatReliefMuster`, 34 of them under 2 x; in 23 of the 34 the swarm's guard stood down
within 7 days (Chicomoztoc w1,415, 3,205 against 3,158; Athulf w3,382, 2,140 against 2,135). Relief's share of armies destroyed
did not rise. One game, five rule changes from hw364c. Detail in `facts.md`, Decisions, 2026-12-15 19:55.

## s116 - 2026-12-15 21:30-22:18: a rich swarm sends more, one game (hw372c, seed c from day 0, jar 21:22:31)

Launched on the user's "Yes test now". HEAD a516b20f (= origin/main, fetched 21:29); the jar newer than every source. 3,804 days
in 2,696 s (85 a minute), war day 3,808, 0 exceptions, settings restored, three profiler recordings.

| at w3,806 | hw371c (jar 20:19) | hw372c |
|---|---|---|
| hives | 202 | 249 |
| strata | 1.04M | 1.44M |
| swarm fleets | 97k | 271k |
| navies | 180k | 165k |
| strikes | 45 | 63 |
| landings | 61 | 122 |
| worlds occupied | 14 | 31 |
| structures eaten | 78 | 149 |
| expeditions | 207 | 181 |
| hives eradicated | 46 | 48 |
| destroyed by relief | 14 of 46 | 28 of 92 |
| mean strike launched | 8,778 FP | 22,324 FP |

The rule fired twice in 18 offensives (x1.00, x1.11): the fund sat under its 6-month reserve. The gap between the two games is
not the rule's; it is what one game is worth on this seed. Detail and the read of the user's save: `facts.md`, 2026-12-15 21:15.

## s117 - 2026-12-16 15:27-16:23: the rich rule off, a landing that ends releases its claims, one game (hw373c, seed c from day 0, jar 15:24)

Launched on the user's "Yes, run it". HEAD 0ebd5abd (origin/main a516b20f, fetched 15:27). 3,811 days in 3,084 s (74 a minute), war
day 3,814, 0 exceptions, settings restored, three profiler recordings (the mod on the stack 21% / 29% / 30%).

| at w3,806 | hw364c | hw371c | hw372c (rich rule on) | hw373c |
|---|---|---|---|---|
| hives, strata | 285, 2.00M | 202, 1.04M | 249, 1.44M | 282, 1.11M |
| swarm fleets / navies | 225k / 159k | 97k / 180k | 271k / 165k | 172k / 111k |
| strikes, landings | 59, 106 | 45, 61 | 63, 122 | 91, 184 |
| worlds occupied, structures eaten (yards) | 37, 116 (3) | 14, 78 (6) | 31, 149 (3) | 63, 246 (11) |
| expeditions, hives eradicated | 259, 72 | 207, 46 | 181, 48 | 133, 34 |
| destroyed by relief | 32 of 73 | 14 of 46 | 28 of 92 | 46 of 136 |
| strike over expected defence | 3.19 x | 3.24 x | 4.50 x | 3.31 x |
| industries sent to rebuild | - | 9 | 14 | 75 |

- **The claim release works** and **the rich rule's side effect is gone** (the ratio row). Not exercised: a claimed first build
  ("stops building" 0) and the Orbital Works upgrade back (0).
- **The humans did worst of the four.** Structures eaten a landing 1.8 (1.7, 1.6), so the swarm's gain is its landings (184), not
  faster eating. Whether the lost free restore has a part in it one game cannot say.
- **NEW BUG: a strike's guard is built whole whatever it lost** (`facts.md`, "WHY IS A STRIKE'S GUARD BIGGER"). Fixed after this run (jar 16:30), not run.
- Slow late: 23-49 days a minute from w3,000 (hw372c 47-69) with 189-299 swarm fleets away, the user at the machine. At 16:11
  the harness read 10 a minute, posted Shift, read 3 and toggled back. Not traced further.

## s118 - 2026-12-16 16:41-16:48: the guard trim, from a checkpoint (hw374b, hw349b's save of war day 2,556, 265 days, jar 16:30)

Launched on the user's "Yes, run it". HEAD d80d9273, origin/main 0 ahead. 6.5 minutes from launch to done (265 days in 284 s),
0 exceptions, settings restored.

| war days 2,556-2,817 | hw349b (old jar) | hw374b (the fix) |
|---|---|---|
| strikes launched, guards left | 14, 38 | 14, 19 |
| guards built / held | 69,775 / 31,569 (x2.21) | 24,728 / 22,793 (x1.08) |
| over 1.5 x its share | 28 | 3 (Ilm) |
| landings destroyed by relief | 0 | 4 |

- **The trim works.** Without Ilm, x1.02. The three at Ilm stand at 600 FP for shares of 126-131: the flagship, a
  `fabricator_unit`, always stays. No guard came out under 0.8 x its share.
- The relief count goes the way expected, but hw349b ran the older rules of 2026-12-14 and it is one run: not a measure.

## s119 - 2026-12-16 20:17-21:14: two general seed games, a landing goes to ground (hw375b seed b, hw375c seed c, from day 0, jar 20:07:19)

Launched on the user's "ok run two general seed tests". HEAD 7cd8140c (= origin/main, fetched 20:15) + the day's uncommitted
work: every fleet bombards, going to ground, dormant while down, up only after 3 quiet days on end. 3,796 / 3,812 days in
3,103 s side by side (73 / 74 a minute), war day 3,813 / 3,815, 0 exceptions, settings restored, snapshots every 300 days.
Landings are counted from the logs ("Front deployed ... (threat)"), so they differ from older tables.

| | hw363b | hw375b | hw373c | hw375c |
|---|---|---|---|---|
| landings | 171 | 214 | 136 | 92 |
| destroyed by relief bombardment | 45 | 3 | 46 | 6 |
| pushed off by the marines | 1 | 62 (56 while down) | 5 | 42 (37 while down) |
| collapsed | 3 | 2 | 4 | 3 |
| lifted off, the world eaten | 118 | 139 | 73 | 38 |
| beaten, of those that ended | 29% | 33% | 43% | 57% |
| structures eaten | 428 | 432 | 247 | 124 |
| strikes | 139 | 192 | 92 | 65 |
| hives at the end | 297 | 388 | 282 | 237 |
| navies at the end | 27k | 42k | 111k | 129k |

- **Going to ground works as asked**: 109 and 78 times, 2 of them from ground losses alone; median 13 and 7 days down, at most
  43; 94% / 92% of the troops left on coming up. Bombardment pins, the marines finish.
- **Dormant works**: 139 / 82 industries sent to rebuild, 75 / 37 claims resumed part eaten.
- **No flicker**: 10 of the 53 second hidings came within 3 days of coming up. Their causes: every fleet overhead out of fuel,
  then refuelled (Culann, Coatl); fleets beyond the leash for 3 days and back (Volturn, Yama); a landing that reckoned it
  would win standing and then did not (Nortia). A fleet in battle on station stood over 1 and 2 of the 48 and 35 ups.
- Dear when it happens: Culann 11,479 -> 8,205 and Nortia 7,874 -> 6,246 between coming up and going down again.
- One game a seed, and hw363b is many rules older than hw375b: the wars' totals are not a measure of this rule. Seed c sits inside its
  earlier four (hives 197-285); seed b's 388 hives is its highest yet, with its largest navy.

## s120 - 2026-12-16 22:18 - 2026-12-17 morning: the overnight seed test before release (hw376-, jar 20:07:19, then the night's builds 23:18, 23:53, 00:12)

Launched on the user's "general seed testing run overnight while i sleep. we are preparing for release so we are looking for bugs and any major/unexpected
balance issues. please use checkpoint saves". Two new seeds from day 0 (hw376d NoelChristian, hw376e KorshidHobbs: 3,800 days each, 0 exceptions), then every
question answered from their snapshots. No game of the night threw an exception.

**Bugs found and fixed (in the jar of 00:12, uncommitted):**
- **Ended strikes and task forces never left the save.** `threatinc_activeStrikes` / `threatinc_activeResponses` kept every ended one with its dead fleets:
  references to strikes in seed d's snapshots 0 (w968) -> 960 (w3,732); the user's own save held 126 strikes, 120 of them over, and 58 task forces, 50 over.
  `IncursionManager.pruneEndedOperations`, daily from `ThreatGrandFleets.daily`. The user's save resumed (hw383a): 25.6 -> 24.4 MB in the first days.
- **Siege raids that could do nothing, 14 at a time, each feeding the swarm's grudge.** Nothing of a hive's own is disrupted since the strata
  (`FabricationCore.canBeDisrupted` false), and `pickRaidTarget` always picks the Core: 5,054 of 5,054 commando raids over four seeds read "+0d" or
  "repulsed". A grand fleet that stays over another army's front re-ran vanilla's 14 passes every day (`landStaying`), each +0.5 grudge: 56 in one day over
  Dorus (hw376e w2,484), Hegemony's grudge 163, so its worlds weighed x33 as strike targets (`ThreatAlarm.targetMult`). `doCustomRaidAction` no longer runs
  a raid whose target cannot be disrupted.

**BALANCE: seed e's swarm is wiped out with no player** (87 hives at w1,375, 50 at w2,170, 14 at w2,783, 0 from w3,458; navies 284k) - the first unattended
defeat since the December rules. Seed d: 325 hives at the end, navies 61k. Resumed from seed e's own snapshots, hives at ~w2,600 (from w992) and ~w3,310
(from w1,646, already beaten down to 67):

| rules | from w992 | from w1,646 |
|---|---|---|
| as they are | 18 (the original), 74 (hw378a) | 0 (the original), 0 (hw378b) |
| staged swarms defend at once | 64 (hw379b) | 1 (hw379a) |
| no losing hold (`offensiveHoldLosing` 0) | 25 (hw381b) | 0 (hw381a) |
| **both** | **147 (hw380b), 114 (hw382b)** | **35 (hw380a), 38 (hw382a)** |

From w1,315 (its peak): 119 at w2,634 as they are (hw377a), 107 with a campaign capped at 25% of the standing strata (hw377b; the trial is out of the code): the cap does
nothing. So a swarm of ~85 hives at the war's opening can go either way, and one beaten under ~65 does not come back on today's rules.

**What stands idle in a losing swarm.** Two stocks; from the checkpoints only freeing both helped, and from day 0 not even that (below):
1. **Staged swarms defend at the budding pace.** A world's staged points are swarms that flew in whole for a strike; a strike that lapses leaves them there.
   Its own defence spends them first (`ThreatBudding.take`), but at the flow, ~80-110 FP a day: at w2,127-2,133 Xuthus held 9,079 FP staged and met two 3,000-FP
   sieges with one swarm of 110 FP a day (hw378b). 14-30k FP stood staged through the whole fall. Switch `threatinc_stagedDefendsAtOnce` (OFF): they stand up in
   one go, in swarms of at most `strikeShiftMaxFP`; the siege estimate (`ThreatSuppression`, the player's and the NPCs') counts them.
2. **The losing hold idles the fund.** From losing pressure 0.3 the campaign prices one month's income (~7k FP) and "the rest pays the pressed hives" - which
   read "0 FP short" (hw146b noted the same at 45k): hw379b sat on 70-98k FP from w1,878 to w2,150 with its best target at 17k. Off alone it is worse
   (hw381: the strikes drain the hives the staged points do not defend).

**On a healthy swarm (seed d from w1,893, both on: hw383b)**: 228 hives at w2,700 against 249 in the original - no runaway.

**Both rules from day 0 (hw384c seed c, hw384e seed e, 3,800 days, 0 exceptions): the checkpoint gain does not hold up.** Seed e: 106 hives at w1,412,
92 at w1,870, 44 at w2,943, **1 at w3,800** - lost again, about 500 days later than hw376e. Seed c: 313 hives at w3,795 against 217 at w3,712 in hw375c (one
game each). Lesson: a rule that rescues a game from its crisis is not shown to win it from the start; run day 0 before calling it a fix.

**Ruled out: strikes staged longer than they can wait.** hw384e opened a 47,703-FP strike on Chicomoztoc at Ogre, read "181 d" to stage against
`prongStagingDays` 60; 22 worlds flew in, it was dropped at 24,635 FP and 23-45k FP stood at Ogre for 300 days. But over 16 games the losing ones dropped 0-3
such strikes each, and 35 of 80 read at 91+ days did leave.

**The user's own save, cloned (hw383a, w2,892 -> w4,093): 0 exceptions**, 298 -> 407 hives, its file flat (24.4 -> 24.7 MB over 900 days).

**The raid fix, 15 games: 0 "Siege pass (raid)" lines, 593 passes skipped.**

**Seed e again from day 0 (hw385a today's rules, hw385b both trial rules, 3,000 days):** 0 hives from w2,517, and 10 at w2,970. The defeat is the seed's, not luck.

**WHAT HOLDS SEED E: the war's opening bar (`threatinc_strikeStagedOpenFP`, a trial figure of 2026-10-10).** Every game opens on 40,000 FP in the fund and the
first human siege lands 120-200 days later. Seed e held when it opened with more behind it (corrected 2026-12-17 morning: its enemies being 3 ly off is not the cause - seed c opens on the same Hegemony worlds - and no hive was known to any faction before any opening). The opening campaign costs 33-42k FP at either bar:

| game | bar | opened | hives then | fund left | first siege | hives at the end |
|---|---|---|---|---|---|---|
| hw376e | 40k | w1,095 | 73 | 36k | w1,253 | 0 (w3,458) |
| hw384e (both trial rules) | 40k | w1,247 | 75 | 9k | w1,412 | 1 (w3,800) |
| hw385a | 40k | w883 | 54 | 10k | w1,038 | 0 (w2,517) |
| hw385b (both trial rules) | 40k | w1,035 | 61 | 53k | w1,167 | 10 (w2,970) |
| hw386a (from w642) | 100k | w1,074 | 67 | 63k | w1,269 | **103 (w3,158)** |
| hw387a | 100k | w1,095 | 72 | 73k | w1,253 | **101 (w2,974)** |
| hw386b (from w642) | 150k | w1,224 | 90 | 129k | w1,390 | **118 (w3,154)** |
| hw387b | 150k | w1,095 | 91 | 111k | w1,254 | **90 (w2,975)** |
| hw375c (seed c) | 40k | w1,308 | 90 | 41k | w1,440 | 217 |
| hw376d (seed d) | 40k | w1,246 | 121 | 160k | w1,363 | 325 |

4 of 4 hold on a higher bar, 0 of 4 on 40k. 100k and 150k read alike. The default is unchanged: the figure is the user's.

**The higher bar on the healthy seeds (hw388c / hw388d, 100k, from day 0, 3,800 days, 0 exceptions):** seed c 355 hives at w3,801 (40k: 217 in hw375c, 313 in
hw384c with both trial rules), seed d 246 at w3,798 (40k: 325 in hw376d). No runaway, one game each. So six games have run on a higher bar
(100k: seed e twice, c, d; 150k: seed e twice) and the swarm was alive at the end of all six.

**The last build (jar 05:34:01, the campaign cap taken out again, every default unchanged):** hw389b, seed c from w2,875, 359 days, 0 exceptions. hw391a, the user's other save
cloned, 62 days, 0 exceptions, 114 of 123 strikes and 48 of 58 task forces pruned; stopped there by vanilla popups of its unattended fleet.

**The fuel behind seed e's defeat and seed d's late opening (2026-12-17 morning, logs only, 51 full games):** the war opened before the second fuel plants on hw385a (256 days) and hw376e (159), whose stock then stood under 25k for 9 and 8 of the next 10 months; no other full game has more than 6. Seed d's opening waited because garrison shifts to "the front system" burned 210k (hw388d) and 547k fuel (hw376d) before the war. Sieges by w2,000: median 6 before 12-14 noon, 37 after. Reading and limits in `facts.md`, "WHAT CHANGED THAT LETS A SWARM BE WIPED OUT".

**The two fixes run (hw392, 2026-12-17 08:08-08:40, jar 07:55:04, seeds e and d from the day-642 snapshots of hw376e / hw376d, 2,300 days, 0 exceptions):** the war plants were built before the war (a plant a month from w646) and nothing was hauled to a front before one existed; neither swarm ran short of fuel. Seed e lost all the same: opened w891 with 58 hives (w1,095 with 73 without the fixes), 0 hives from w2,400. Seed d opened w1,040, 216 hives at w2,900 (257 without). The harness died at 08:19 on a Ctrl+C of unknown origin; the games ran on, were stopped by process id at their last day and the settings restored by hand, so the last snapshots are hw392ed1591 and hw392dd1300 and no dumps were digested. Figures in `facts.md`, the 2026-12-17 DECISION entry.

**The 100,000 bar on a new sector (hw393f, 2026-12-17 08:59-09:45, jar 07:55:04 + `strikeStagedOpenFP` 100000, seed f `save_AutumnChase_5191021596082440855`, normal, from day 0, 3,800 days, snapshots every ~300 days, 0 mod exceptions):** opened w972 with 66 hives; 97 hives at +300, 98 at +600, 120 at +900, 134 at +1,500, 220 at w3,802. Saves 10 MB at day 0, 19 MB at w3,211, 18 MB at w3,529. The founders' low was 17 of 105 hives at +540. Human worlds 50 at the start and the end. The pristine save is kept.

## s121 - 2026-12-18 21:34-22:18: general seed test, a bombed landing rises (hw394b from day 0 to w1,277, jar 21:34:40; hw395b from hw394b's w1,053 to w3,812, jar 21:43:42 = 0.9.7)

The user: "can we do general seed test now and make sure we log these parts specifically". Seed b, one game, snapshots every ~300 days, read with
`tools/test-harness/reads/check-rise.sh`. hw394b was stopped at w1,277: 1 of 6 orbit winners landed again (a strike's overrun bar) and that one stood down
at once (worn against its size before the landing). Both fixed and resumed from w1,053. hw395b: 2,754 days in 1,945 s, 0 exceptions.

- **The rise works.** 154 rises under bombardment (125 all go up, 29 leave a garrison); 253 swarms up, 108 of them the whole landing, mean 729 FP, 70 of the 108
  smaller than the ships over them. At most 17 troops left behind by a whole rise, never all up unbombed, no swarm that could not be built. The 2 STUCK lines: Eventide landed on the same poll, Ilm a day later.
- **After the rise:** 27 land again (21 bombed up again, 3 destroyed, 2 ate the world and left), 52 go home short of hulls, 29 are destroyed. 36 of the 52 had under
  half their hulls left. Of the 16 with more, 10 had enough counting the flagship, which a landing spares (Chicomoztoc class: 1,280 of 1,280 FP, 3,400 troops without it, 6,082 needed).
- **Against hw375b (same seed, going to ground on; w1,060 to the end).** Not the rise alone: the opening bar, the hopeless garrisons' hold and the 12-17 build are between them.

| | hw375b | hw395b |
|---|---|---|
| strikes | 192 | 109 |
| landings | 214 | 162 |
| lifted off, the world eaten | 139 | 43 |
| industries eaten | 571 | 200 |
| hives eradicated | 32 | 151 |
| hives at w1,500 / 2,500 / 3,500 / end | 119 / 223 / 318 / 388 | 147 / 185 / 279 / 305 |

## s122 - 2026-12-18 22:45-23:31: the flagship lands too, the Fable review's fixes (hw396b from hw394b's w1,053 to w3,823, jar 22:45:45)

The user: "yes land it too also fable review then retest". Same save and length as hw395b. 2,764 days in 2,592 s, 0 exceptions.

- **Rise:** 203 rises under bombardment (130 all go up), 413 swarms up, 105 whole, none with 300 troops left, none whole unbombed.
- **After a whole rise:** 31 land again, 3 with the flagship (Jangala w1,498: 945 FP into 4,725 troops; Tartessus w1,730: 1,955 FP into 9,775, the world eaten by w1,965;
  Raesvelg w2,321: 1,143 FP into 5,715). 50 fly home short of `relandTroops` with every hull counted: 26 under half their hulls, 24 with half or more, four of them
  untouched (1,676 FP: 8,380 troops, 9,030 needed) - a fresh landing's bar is above what the landing stood on the ground with.
- **Checks:** 1 STUCK (Eventide's swarm away from the world for 5 days, landed the next day); 1 "no swarm could be built" (Sindria, 299 troops risen of 300: a poll's rounding, the next poll lifts the last).
- **Run-to-run spread, same save, near-same code.** s121's table read hw395b as the easier war; hw396b is back at hw375b's. The split opens before w1,500 (eradications 10 / 45 in
  hw395b's first two 500-day blocks, 1 / 15 here), before any flagship landed: it is the seed's spread, not the rise.

| from w1,060 | hw375b | hw395b | hw396b |
|---|---|---|---|
| strikes | 192 | 109 | 168 |
| landings | 214 | 162 | 276 |
| lifted off, the world eaten | 139 | 43 | 156 |
| industries eaten | 571 | 200 | 634 |
| hives eradicated | 32 | 151 | 36 |
| hives at w1,500 / 2,500 / 3,500 / end | 119 / 223 / 318 / 388 | 147 / 185 / 279 / 305 | 142 / 231 / 377 / 404 |
