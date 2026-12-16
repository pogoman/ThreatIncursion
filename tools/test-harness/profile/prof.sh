#!/bin/bash
# prof.sh <tag>: Java Flight Recorder on the running game, 180 s at war day 1500, 2300 and 2600
TAG=$1; T="$TEMP/threatinc-tests/ti-$TAG.txt"; JRE="/c/Program Files (x86)/Fractal Softworks/Starsector/jre/bin"
OUT="C:\\Users\\trist\\AppData\\Local\\Temp\\threatinc-tests"
war() { tail -c 40000 "$T" 2>/dev/null | grep "^Clock:" | tail -1 | sed 's/.*war \(-\?[0-9]*\).*/\1/'; }
pid() { powershell -NoProfile -Command "(Get-Process java -ErrorAction SilentlyContinue | Select-Object -First 1).Id"; }
for step in "early 1500" "late 2300" "later 2600"; do set -- $step; name=$1; at=$2
  while :; do w=$(war); p=$(pid); [ -z "$p" ] && [ -n "$started" ] && { echo "game gone before $name"; exit 0; }; [ -n "$p" ] && started=1; [ -n "$w" ] && [ "$w" -ge "$at" ] && break; sleep 15; done
  echo "$(date +%H:%M:%S) war $w: recording $name on pid $p"
  "$JRE/jcmd.exe" $p JFR.start name=$name settings=profile duration=180s "filename=$OUT\\jfr-$TAG-$name.jfr" 2>&1 | tail -2
  sleep 200; echo "$(date +%H:%M:%S) war $(war): $name done"; ls -l "$TEMP/threatinc-tests/jfr-$TAG-$name.jfr" 2>&1 | awk '{print $5}'

done
