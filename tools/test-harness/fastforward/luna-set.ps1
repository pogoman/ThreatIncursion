# Sets one ThreatInc knob for test runs, e.g. -Key threatinc_swarmFogOfWar -Value false for a fog-off
# comparison run. A knob with a row in the mod options (LunaSettings.csv) goes into the LunaLib store; any
# other - every testing switch since 2026-12-16 - goes into saves\common\threatinc_test.json.data, which
# ThreatIncConfig reads before anything else, at launch and at every game load. A debug switch set to false is
# taken out of that file, and the file goes with its last entry. Both are global, not per save: set it back
# when the run is done. -Common: another saves\common folder (sbs.ps1 gives each game its own).
param([Parameter(Mandatory = $true)][string]$Key, [Parameter(Mandatory = $true)][string]$Value,
  [string]$Common = "C:\Program Files (x86)\Fractal Softworks\Starsector\saves\common")
$csv = "$PSScriptRoot\..\..\..\data\config\LunaSettings.csv"
$enc = New-Object System.Text.UTF8Encoding($false)
$k = [regex]::Escape($Key)
if (-not (Select-String -Path $csv -Pattern "^$k," -Quiet)) {
  $f = "$Common\threatinc_test.json.data"
  $set = [ordered]@{}
  if (Test-Path $f) {
    foreach ($p in ([IO.File]::ReadAllText($f) | ConvertFrom-Json).PSObject.Properties) { $set[$p.Name] = [string]$p.Value }
  }
  if ($Key -like 'threatinc_debug*' -and $Value -eq 'false') { $set.Remove($Key) } else { $set[$Key] = $Value }
  if ($set.Count) { [IO.File]::WriteAllText($f, ($set | ConvertTo-Json), $enc) } else { Remove-Item $f -ErrorAction SilentlyContinue }
  "test file: $Key = $Value"
  exit 0
}
$f = "$Common\LunaSettings\threatinc.json.data"
# the game writes the store on exit: edit it with the game closed
if (-not (Test-Path $f)) { "no LunaLib store at $f - open the mod's settings once in game first"; exit 1 }
$t = [IO.File]::ReadAllText($f)
if ([string]::IsNullOrWhiteSpace($t)) { "empty store - nothing edited"; exit 1 }
if ($t -match ('"' + $k + '":\s*[^,\r\n}]+')) {
  $t = [regex]::Replace($t, '"' + $k + '":\s*[^,\r\n}]+', '"' + $Key + '": ' + $Value)
} else {
  $i = $t.IndexOf('{')
  $t = $t.Substring(0, $i + 1) + "`n" + '   "' + $Key + '": ' + $Value + ',' + $t.Substring($i + 1)
}
[IO.File]::WriteAllText($f, $t, $enc)
[regex]::Match($t, '"' + $k + '":\s*[^,\r\n}]+').Value
