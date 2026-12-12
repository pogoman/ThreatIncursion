# Hive supply lines - test handover (2026-12-12)

For whoever tests the five phases of [hive-supply-lines.md](hive-supply-lines.md) on another
machine. Nothing here has run in the game: the launcher fails when started from a session on the
desktop it was built on (`testing-harness.md`, the end). Write what you find into `facts.md` and
commit it.

## Set up

1. Pull `main`. The jar is committed (`jars/ThreatInc.jar`, built 2026-12-12 20:13); check its
   timestamp is not older than that. Rebuild only if you change source (`compile.ps1`, game closed).
2. The game on the build machine is 0.98.5a-RC10. `CLAUDE.md` still says RC9, and the checkers in
   `tools/engine-compat/` have not been run against RC10.
3. Copy `tools/test-harness/saves/save_CaseySnowbank_5558478830323378821dl1` into
   `<Starsector>/saves/`. It is the user's war save (256 hive worlds), cloned. It needs these mods
   enabled: LunaLib, LazyLib, Piracy Reworked, Radio Any Planet, Remnant Retribution, Shift Speed,
   SpeedUp.
4. Turn on Verbose Logging (LunaLib, `threatinc_debugLogging`; or
   `tools/test-harness/fastforward/luna-set.ps1`). The ground raid, port and density lines need it.
   The distance-line check and the debug stock log without it.
5. Load the save (Casey Snowbank, level 15). Everything below is read from `starsector.log`,
   lines starting `[ThreatInc]`.

## The stocked staging colony

The repo copy of the save carries a marker (`threatinc_debugStock` = `pending` in its persistent
data). On the first load `ThreatDebugStock` adds, at the player's staging colony
(`ThreatFactionView.stagingColony`): 50,000 marines, 50,000 heavy armaments, 300,000 fuel, 300,000
supplies, 60,000 fleet points of hulls (landed at the hull port, then moved to the staging colony)
and 20,000,000 credits. It fires once.

- Pass: `Debug stock at <colony> (the player's staging colony): ...` with the figures.
- Fail: `Debug stock failed and stays pending` (with a stack trace), or `the player has no colony`.
- Save the game afterwards under a new name so the stock is kept.

## At rest, before sending anything

Unpause for about 30 seconds (a month covers every poll), then read the log.

| Phase | Line | Pass |
|---|---|---|
| 1 Distance line | `Distance line after an economy step:` | every hive world refuses it, 0 carry it, 0 off their landed total, writes refused above 0 |
| 1 Fallback | `Distance line: the game refused the hive's own accessibility stat` | must not appear |
| 3 Port | `Hive planner: Spaceport at` | appears (once, quiet) as ports are added to the old save |
| 5 Density | `Swarm density: reference <n> (0.6 x the median of <n> worlds)` | appears; the simulation gave about 450,000 |
| 5 At rest | `Core starving at <world> (size N):` and `Starved out:` | the simulation says no world shrinks at rest; count any that do |

In the game: open a hive world's colony screen and hover Accessibility. Expect Spaceport +50% and
Swarm density, no Proximity or Isolation line, and a total between -30% and +50% that matches the
shipping the world imports on (total + 50%, a unit per 10%). Save, reload, and check the distance
line again.

Also grep the log for `Exception` near `threatinc`.

## Expeditions from the staging colony

Order attacks on an infested system from the war board (Known infested systems, Attack), with the
staging colony as the source. Three sizes, ideally against the same strong system:

| Marines sent | Expect | Log |
|---|---|---|
| None | A bombing run: sat bomb on the most valuable world, then the tac raze | `Bombing raid on`, `Sat bomb vs` |
| A few hundred to a few thousand, too few to hold | Bombardment, then a ground raid where it would have landed, then the next world | `Ground raid on <world> (<faction>): N marines, N% effective, N tokens; disrupted ...; took ...; lost ...` |
| Plenty | The siege lands as before | the usual siege lines |

After a sat bomb or a ground raid on a world, check:

- `Accessibility at <world> (open, port down): ...` and the tooltip: the Spaceport line gone, 5
  units fewer.
- The Fabrication Core's tooltip on that world: metals and fuel seen against demand, and whether it
  holds or starves (a raid for valuables leaves a 120-day "Recent raid" shortage).
- Its neighbours: Swarm density lower on worlds within 20 light-years, and any that start starving.
- No loot comes home: since 2026-12-12 night a raid is for disruption only, and under 25%
  effectiveness the log reads `under the 25% a raid needs - no raid`.
- Park a fleet over a hive world to blockade it: `Accessibility at <world> (blockaded 60)` (or 30 at
  even strength) and a "Blockaded" line on the tooltip.

For the network as a whole, save before and after and dump both:

```
perl tools/save-analysis/hives.pl <save>/campaign.xml > before.tsv
perl tools/save-analysis/density.pl before.tsv
```

Compare hive count, sizes and total strata.

## What is most likely to be wrong

- The stat swap is refused in the real game (it passed outside it): the fallback line above.
- Worlds shrinking at rest, because the density scale was calibrated by simulation on this save only.
- A force that should land raids instead, or the reverse: the raid replaces any landing whose
  marines fail `ThreatGroundFronts.readyToLand` once bombardment is done. NPC sieges take the same
  path, so watch whether they still land.
- Loot quantities and marine losses: vanilla's formulas, never run for a fleet.
- A new game: not simulated at all. A day-0 batch is owed before a release.

## Turning a piece off (`data/config/settings.json`)

- `threatinc_groundRaidsEnabled` false: expeditions land as before.
- `threatinc_densityRefMedianMult` 0 with `threatinc_densityAccessPerDoubling` 0.10 and
  `threatinc_densitySelfWeight` 0: the old density scale.
- `threatinc_densityByShipping` false: a world counts in full whatever its shipping.
