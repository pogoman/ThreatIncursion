#!/bin/bash
# check-rise.sh <tag|file>: the bombed landing that rises (2026-12-18), step by step, from the "Rise: <world> | ..." lines.
# Counts each step, then FAILS: STUCK swarms, a whole rise that left a front's troops, a swarm that could not be built,
# and rises started that never came up. Seconds to run.
f="$1"; [ -f "$f" ] || f="$(cygpath "$TEMP")/threatinc-tests/ti-$1.txt"
[ -f "$f" ] || { echo "no log $f"; exit 1; }
r=$(mktemp); grep "Rise: " "$f" > "$r"
n() { grep -c -E "$1" "$r"; }
echo "lines $(wc -l < "$r") | clock: $(grep -E '^Clock: day' "$f" | tail -1 | cut -c1-60)"
echo "started bombed      $(n '\| bombed, starts up')   (ALL $(n '\| bombed, starts up.*ALL go up'), part $(n '\| bombed, starts up.* stay$'))"
echo "started not bombed  $(n '\| not bombed, starts up')   (ALL $(n '\| not bombed.*ALL go up'))"
echo "up                  $(n '\| up: ')   (WHOLE $(n '\| up: .*WHOLE'), part $(n '\| up: .*part'))"
echo "called off          $(n 'called off')"
echo "too few / covered   $(n 'too few for a swarm') / $(n 'overhead suffice')"
echo "relief stays        $(n 'stays for the risen swarm')"
echo "orbit won           $(n 'orbit won: ')"
echo "lands again         $(n 'lands again: ')   (the flagship too $(n 'the flagship with them'), short of the bar $(n 'short of the bar'))"
echo "swarm goes home     $(n 'its swarm goes home')"
echo "swarm gone          $(n 'its swarm is gone')"
echo "-- FAILS: stuck $(n 'STUCK'), no swarm built $(n 'no swarm could be built'), whole with troops left over 300: $(grep -E '\| up: .*WHOLE' "$r" | sed -E 's/.*WHOLE, ([0-9]+) troops.*/\1/' | awk '$1>=300' | wc -l), ALL on a world not bombed: $(n '\| not bombed.*ALL go up')"
echo "-- why home:"; grep 'goes home' "$r" | sed -E 's/.*no landing: //; s/[0-9]+/N/g' | sort | uniq -c | sort -rn | head
echo "-- landings destroyed by bombardment: $(grep -c 'destroyed by relief bombardment\|destroyed by the player' "$f"), fronts deployed by the Threat: $(grep -c 'Front deployed.*(threat)' "$f"), gone to ground: $(grep -c 'goes to ground' "$f")"
rm -f "$r"
