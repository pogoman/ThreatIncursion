# Side-by-side game runs (2026-10-04): several new games on the hw4 sector at once, fast-forwarded together.
# Each game has its own saves and logs folder (<Starsector>\saves\_sbs\<tag> - saves is the one place under
# the game the harness may write, the Starsector folder itself is not: a copy of saves\common with the run's
# LunaLib store, its own clone of the pristine save, its own starsector.log), so the runs share nothing but
# the launcher prefs, which each launch sets in turn. A game is launched and loaded in the foreground (about
# 90 s each); after that no window needs the foreground.
#
# Fast-forward with nothing held (2026-12-14, the user works on this machine while batches run): the games are
# started with speed-up as a TOGGLE (the gameplay setting speedupToggle, which the launcher reads from the
# gameplaySettings pref; CampaignState then flips its fastForward on the key EVENT instead of following the key's
# state), so one Shift posted to each window turns it on and the keyboard is left alone. The toggle cannot be
# read back: the clock is the check - a game advancing under -SlowRate days a minute gets the Shift again.
# -HoldShift is the way before it: LWJGL keeps Left Shift down only while the SYSTEM reports it down
# (WindowsKeyboard.poll: GetAsyncKeyState), so with speed-up on hold a Shift posted to a window alone is dropped
# at once (trial sbs1: 7 days a minute against 215). The script then holds Left Shift system-wide and posts the
# key-down to every game window four times a second; typing on this machine is shifted meanwhile, so the moment
# keyboard or mouse is touched it lets go and waits for -IdleSeconds of quiet (the games run on at normal speed).
#
#   sbs.ps1 -Tags hw6a,hw6b,hw6c -Days 3750                       three runs on shipped defaults
#   sbs.ps1 -Tags a,b -Knobs "b:threatinc_someKnob=2;threatinc_other=true"   a knob set for one run only - ONLY a knob with a
#       LunaSettings.csv row (63 since 2026-10-27); any other is read from settings.json, shared by every run
#   sbs.ps1 -Tags sa,sb -TrialSeconds 150                         a timed trial: days run by each game
#
# Status lines in %TEMP%\threatinc-tests\sbs-status.txt, the logs ti-<tag>.txt and exc-<tag>.txt beside it,
# the dumps in tools\warsim\validation\<tag>; sbs-go.done at the end. The user's settings are restored.
# Saves a game only in checkpoint mode (the user, 2026-10-07: "why wait 15 minutes every time - a save from
# right before the threat attack"):
#   sbs.ps1 -Tags ck -Checkpoint ck1 -Base save_X        one game, F5 every -SaveEvery war days into ITS OWN
#                                                        clone (self-contained, so F5 writes there and nowhere
#                                                        else), stopped at the first "Offensive launched" /
#                                                        "Strike launched"; the last save from BEFORE that
#                                                        line becomes <Starsector>\saves\save_Xck1 (clone.ps1)
#   sbs.ps1 -Tags hw57a,hw57b,hw57c -Bases "hw57a=save_Xck1;hw57b=save_Xck1;hw57c=save_Xck1" -Days 2400
# A failing run becomes the checkpoint (the user, 2026-10-10 19:00: "switch to specific checkpoint when we have
# a failing run so we can try different strategies until threat win"): with -Snapshots N every game quicksaves
# into its own clone every N war days and the save is copied to <Starsector>\saves\save_X<tag>d<war> (21 MB
# each), so a game the swarm lost can be resumed with -Bases from the save before its collapse:
#   sbs.ps1 -Tags hw146a,hw146b,hw146c -Bases "..." -Days 1800 -Snapshots 300
#   sbs.ps1 -Tags hw147a,hw147b,hw147c -Bases "hw147a=save_Xhw146bd2700;..." -Days 1100
# Otherwise never saves a game. Run with no game open; it kills any that is.
param([Parameter(Mandatory = $true)][string[]]$Tags, [int]$Days = 3750, [int]$TrialSeconds = 0,
  [string]$Knobs = "", [int]$IdleSeconds = 60, [int]$MaxMinutes = 240, [switch]$KeepSettings,
  [string]$Base = "", [string]$Bases = "", [string]$Checkpoint = "", [int]$SaveEvery = 60, [int]$Snapshots = 0, [string]$Resolution = "1600x900",
  [switch]$HoldShift, [int]$SlowRate = 12)
$star = 'C:\Program Files (x86)\Fractal Softworks\Starsector'
$core = "$star\starsector-core"; $saves = "$star\saves"; $root = "$saves\_sbs"
$mod = "$star\mods\ThreatIncursion"; $h = "$mod\tools\test-harness"; $ff = "$h\fastforward"
$d = if ($env:THREATINC_TEST_OUT) { $env:THREATINC_TEST_OUT } else { Join-Path $env:TEMP "threatinc-tests" }
# -Base "tag=save_X;tag2=save_Y": a pristine new game per tag, each given the new-game prep (2026-10-11, random-seed batches)
$newOf = @{}; foreach ($kv in ($Base -split ";" | Where-Object { $_ -match "=" })) { $k, $v = $kv.Split("="); $newOf[$k] = $v }
$base = if ($newOf.Count) { @($newOf.Values)[0] } elseif ($Base) { $Base } else { "save_AmaruDugas_2921423183749615243" }
# -Bases "tag=save_X;tag2=save_Y": an in-progress save per tag (2026-10-06, old-save compatibility); cloned as it is, no new-game prep
$baseOf = @{}; foreach ($kv in ($Bases -split ";" | Where-Object { $_ })) { $k, $v = $kv.Split("="); $baseOf[$k] = $v }
$key = 'HKCU:\Software\JavaSoft\Prefs\com\fs\starfarer'
$st = "$d\sbs-status.txt"
$Tags = @($Tags | ForEach-Object { $_ -split ',' } | Where-Object { $_ })
function Say($m) { "$(Get-Date -Format 'HH:mm:ss') $m" | Add-Content $st }
Add-Type @"
using System; using System.Runtime.InteropServices;
public class SBS {
  [StructLayout(LayoutKind.Sequential)] public struct LASTINPUTINFO { public uint cbSize; public uint dwTime; }
  [DllImport("user32.dll")] public static extern bool GetLastInputInfo(ref LASTINPUTINFO p);
  [DllImport("user32.dll")] public static extern bool PostMessage(IntPtr h, uint msg, IntPtr w, IntPtr l);
  [DllImport("user32.dll")] public static extern void keybd_event(byte vk, byte scan, uint flags, UIntPtr extra);
  [DllImport("user32.dll")] public static extern bool SetWindowPos(IntPtr h, IntPtr after, int x, int y, int cx, int cy, uint flags);
  [DllImport("user32.dll")] public static extern bool EnumWindows(EnumProc cb, IntPtr l);
  [DllImport("user32.dll")] public static extern bool IsWindowVisible(IntPtr h);
  [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
  [DllImport("user32.dll")] public static extern int GetSystemMetrics(int n);
  [DllImport("user32.dll")] public static extern uint GetWindowThreadProcessId(IntPtr h, out uint pid);
  [DllImport("user32.dll", CharSet=CharSet.Unicode)] public static extern int GetWindowText(IntPtr h, System.Text.StringBuilder s, int n);
  public delegate bool EnumProc(IntPtr h, IntPtr l);
  // the visible window of this process whose title holds the needle (the launcher, then the game)
  public static IntPtr Find(uint pid, string needle) {
    IntPtr found = IntPtr.Zero;
    EnumWindows((h, l) => {
      uint p; GetWindowThreadProcessId(h, out p);
      if (p != pid || !IsWindowVisible(h)) return true;
      var sb = new System.Text.StringBuilder(256); GetWindowText(h, sb, 256);
      if (sb.ToString().IndexOf(needle, StringComparison.OrdinalIgnoreCase) >= 0) { found = h; return false; }
      return true;
    }, IntPtr.Zero);
    return found;
  }
  public static uint LastInput() { var l = new LASTINPUTINFO(); l.cbSize = 8; GetLastInputInfo(ref l); return l.dwTime; }
}
"@
function UI { powershell -NoProfile -ExecutionPolicy Bypass -File "$h\ui.ps1" @args }
# topmost while a game is launched (its clicks must land on it whatever else is open), not after
function Place($hwnd, $x, $y) { powershell -NoProfile -ExecutionPolicy Bypass -File "$h\place.ps1" -X $x -Y $y -Hwnd $hwnd | Out-Null }
# A PAUSED campaign whose window is not the active one sleeps and reads no key (BaseGameState.traverse, core setting
# idleWhileWindowNotVisible): a Space posted to it does nothing until the window is active again (hw343b, 2026-12-14:
# the user at work took the foreground during the load, and minimised the window). So before any key meant for a
# paused game the window is put on top and its title bar clicked; an unpaused game needs none of this
function Wake($hwnd, $x, $y) { Place $hwnd $x $y; UI -Action click -Hwnd $hwnd -X 300 -Y -14 | Out-Null; Start-Sleep -Milliseconds 400 }
function Idle { (([long][BitConverter]::ToUInt32([BitConverter]::GetBytes([Environment]::TickCount), 0)) - [long][SBS]::LastInput()) / 1000 }
function Games { Get-CimInstance Win32_Process -Filter "Name = 'java.exe'" | Where-Object { $_.CommandLine -like '*com.fs.starfarer.StarfarerLauncher*' } }
function KillGames { Games | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }; Start-Sleep 3 }
function Hits($log, $pat) { if (Test-Path $log) { (Select-String -Path $log -Pattern $pat | Measure-Object).Count } else { 0 } }
function Day($tag) {
  $ti = "$d\ti-$tag.txt"
  if (-not (Test-Path $ti)) { return $null }
  $c = Select-String -Path $ti -Pattern '^Clock: day (-?\d+) war (-?\d+)'
  if (-not $c) { return $null }
  [pscustomobject]@{ Run = [long]$c[$c.Count - 1].Matches[0].Groups[1].Value - [long]$c[0].Matches[0].Groups[1].Value
    War = [int]$c[$c.Count - 1].Matches[0].Groups[2].Value }
}
function Post($hwnd, $vk, $scan) {
  [SBS]::PostMessage($hwnd, 0x100, [IntPtr]$vk, [IntPtr](($scan -shl 16) -bor 1)) | Out-Null
  Start-Sleep -Milliseconds 80
  [SBS]::PostMessage($hwnd, 0x101, [IntPtr]$vk, [IntPtr]::new(([long]$scan -shl 16) -bor 1 -bor 0xC0000000L)) | Out-Null
}
function Restore {
  if ($KeepSettings) { return }
  powershell -NoProfile -ExecutionPolicy Bypass -File "$d\backup-20261002\restore.ps1" | Out-Null
  Say "user settings restored"
}

New-Item -ItemType Directory -Force $d | Out-Null
Remove-Item "$d\sbs-go.done", $st -ErrorAction SilentlyContinue
if (Get-Process LogonUI -ErrorAction SilentlyContinue) { Say "LOCKED - nothing run"; "done" | Set-Content "$d\sbs-go.done"; exit }
KillGames
# the run settings into the shared store (resolution, autosave off, Shift at 48x, the debug switches); every
# game's own copy of saves\common is taken after, so restore.ps1 at the end leaves the user's as it was
powershell -NoProfile -ExecutionPolicy Bypass -File "$ff\run-settings.ps1" -Save $base -Resolution $Resolution | Out-Null
# speed-up as a toggle for these games (on hold with -HoldShift). The pref is one JSON string, each capital
# spelt /X; a machine that never changed its gameplay settings has none, and the launcher reads every key it
# does not find at its default. restore.ps1 puts the user's value back (or takes the value away again)
$gs = (Get-ItemProperty $key).'gameplay/Settings'
$tog = if ($HoldShift) { 'false' } else { 'true' }
if ($gs -match '"speedup/Toggle":(true|false)') { $gs = $gs -replace '"speedup/Toggle":(true|false)', ('"speedup/Toggle":' + $tog) }
elseif (-not $HoldShift) {
  if (-not $gs -or $gs -match '^\s*\{\s*\}\s*$') { $gs = '{"speedup/Toggle":true,"autosave/On":false}' }
  else { $gs = '{"speedup/Toggle":true,' + $gs.TrimStart().Substring(1) }
}
if ($gs) { Set-ItemProperty $key -Name 'gameplay/Settings' -Value $gs }
# not $knobs: PowerShell names ignore case, and that is the -Knobs string itself
$knobOf = @{}
foreach ($part in ($Knobs -split '\|' | Where-Object { $_ })) { $t, $kv = $part -split ':', 2; $knobOf[$t] = $kv }
$java = (Get-Content "$core\starsector.bat" -TotalCount 1)
# the windows side by side where the screen is wide enough, overlapping where it is not
[SBS]::SetProcessDPIAware() | Out-Null
$sw = [SBS]::GetSystemMetrics(0); $sh = [SBS]::GetSystemMetrics(1)
$rx = [Math]::Max(0, [Math]::Min(1720, $sw - 1620)); $ry = [Math]::Max(0, [Math]::Min(470, $sh - 990))
$slots = @(@(0, 0), @($rx, 0), @(0, $ry), @($rx, $ry))
$g = @()
$i = 0
# a tag whose launch fails (no process, the launcher's Play never taken, Continue missed) goes to the back of the
# queue once (2026-10-19: the second slot lost its window three rounds running); the body resets its clone, logs
# and tailer, so the rerun starts clean
$queue = New-Object System.Collections.Generic.List[string]; foreach ($t in $Tags) { $queue.Add($t) }
$retried = @{}
function Requeue($t) {
  if ($retried[$t]) { return }
  $retried[$t] = $true
  "stop" | Set-Content "$d\tail-$t.stop"; Start-Sleep 10
  $queue.Add($t); Say "$t relaunched after the others"
}
while ($queue.Count -gt 0) {
  $tag = $queue[0]; $queue.RemoveAt(0)
  $b = if ($baseOf[$tag]) { $baseOf[$tag] } elseif ($newOf[$tag]) { $newOf[$tag] } else { $base }
  $inst = "$root\$tag"; $log = "$inst\logs\starsector.log"; $name = "${b}sbs$tag"
  Remove-Item $inst -Recurse -Force -ErrorAction SilentlyContinue
  Remove-Item "$saves\$name" -Recurse -Force -ErrorAction SilentlyContinue
  Remove-Item "$d\ti-$tag.txt", "$d\exc-$tag.txt", "$d\tail-$tag.stop" -ErrorAction SilentlyContinue
  New-Item -ItemType Directory -Force "$inst\saves", "$inst\logs" | Out-Null
  if (-not (Test-Path "$inst\logs")) { Say "$tag NO FOLDER at $inst"; continue }
  if ($baseOf[$tag]) { powershell -NoProfile -ExecutionPolicy Bypass -File "$ff\clone.ps1" -Base $b -To "sbs$tag" | Out-Null }
  else { powershell -NoProfile -ExecutionPolicy Bypass -File "$ff\newgame-prep.ps1" -Base $b -To "sbs$tag" | Out-Null }
  if (-not (Test-Path "$saves\$name\campaign.xml")) { Say "$tag CLONE FAILED"; continue }
  Move-Item "$saves\$name" "$inst\saves\$name"
  Copy-Item "$saves\common" "$inst\saves\common" -Recurse
  Get-ChildItem "$inst\saves\common" -Filter 'threatinc_sim*' | Remove-Item -Force
  if ($knobOf[$tag]) {
    $store = "$inst\saves\common\LunaSettings\threatinc.json.data"
    $t = [IO.File]::ReadAllText($store)
    foreach ($kv in $knobOf[$tag].Split(';')) {
      $k, $v = $kv.Split('=')
      $pat = '"' + [regex]::Escape($k) + '":\s*[^,\r\n}]+'
      if ($t -match $pat) { $t = [regex]::Replace($t, $pat, '"' + $k + '": ' + $v) }
      else { $at = $t.IndexOf('{'); $t = $t.Substring(0, $at + 1) + "`n" + '   "' + $k + '": ' + $v + ',' + $t.Substring($at + 1) }
      Say "$tag knob $k = $v"
    }
    [IO.File]::WriteAllText($store, $t, (New-Object System.Text.UTF8Encoding($false)))
  }
  # Continue at this game's clone (the prefs escape each capital with a slash), its own saves and logs
  $esc = -join ($name.ToCharArray() | ForEach-Object { if ([char]::IsUpper($_)) { "/$_" } else { "$_" } })
  Set-ItemProperty $key -Name continue -Value "..\saves\_sbs\$tag\saves\$esc"
  $line = $java -replace '-Dcom\.fs\.starfarer\.settings\.paths\.saves=\S+', "-Dcom.fs.starfarer.settings.paths.saves=../saves/_sbs/$tag/saves" `
    -replace '-Dcom\.fs\.starfarer\.settings\.paths\.logs=\S+', "-Dcom.fs.starfarer.settings.paths.logs=../saves/_sbs/$tag/logs"
  [IO.File]::WriteAllText("$inst\start.bat", $line + "`r`n", (New-Object System.Text.ASCIIEncoding))
  Start-Process powershell -ArgumentList "-NoProfile -ExecutionPolicy Bypass -File `"$ff\tail-ti.ps1`" -Tag $tag -FromStart -Log `"$log`"" -WindowStyle Hidden
  $x = $slots[$i % $slots.Count][0]; $y = $slots[$i % $slots.Count][1]; $i++
  Say "$tag launching at $x,$y"
  Start-Process -FilePath "$inst\start.bat" -WorkingDirectory $core -WindowStyle Minimized
  # its java process: the one whose command line names this game's saves folder
  $procId = 0; $deadline = (Get-Date).AddSeconds(60)
  do { Start-Sleep 1; $p = Games | Where-Object { $_.CommandLine -like "*_sbs/$tag/saves*" } | Select-Object -First 1; if ($p) { $procId = [uint32]$p.ProcessId } } while (-not $procId -and (Get-Date) -lt $deadline)
  if (-not $procId) { Say "$tag NO PROCESS"; Requeue $tag; continue }
  # the launcher: Play sits at the same share of it whatever the display scaling; retried while it is the window up
  $deadline = (Get-Date).AddSeconds(180); $hwnd = [IntPtr]::Zero; $placed = $false; $r = ""
  do {
    Start-Sleep 3
    $hwnd = [SBS]::Find($procId, "Starsector")
    if ($hwnd -eq [IntPtr]::Zero) { continue }
    $r = UI -Action rect -Hwnd $hwnd
    if ($r -match 'client (\d+)x(\d+)' -and [int]$Matches[1] -lt 1000) {
      if (-not $placed) { Place $hwnd ($x + 200) ($y + 150); $placed = $true }
      UI -Action click -Hwnd $hwnd -X ([int]([int]$Matches[1] * 298 / 597)) -Y ([int]([int]$Matches[2] * 254 / 373)) | Out-Null
      Start-Sleep 4
    }
  } while ($r -notlike "*client $Resolution*" -and (Get-Date) -lt $deadline)
  if ($r -notlike "*client $Resolution*") { Say "$tag NO GAME WINDOW ($r)"; Stop-Process -Id $procId -Force -ErrorAction SilentlyContinue; Requeue $tag; continue }
  Place $hwnd $x $y
  if (-not (Test-Path $log)) { Say "$tag NO LOG at $log (the logs path was not taken)"; Stop-Process -Id $procId -Force -ErrorAction SilentlyContinue; continue }
  $deadline = (Get-Date).AddSeconds(300)
  do { Start-Sleep 3 } while ((Hits $log "Reading save data from") -lt 1 -and (Get-Date) -lt $deadline)
  Start-Sleep 8
  $loaded = $false
  # Continue on the main menu: the 1600x900 set, or 1920x1080's. 0.98.5a-RC10 (shot 2026-12-13, 3440x1440 monitor): Continue spans
  # x 1338-1635, y 295-335; RC8's 1350,372 / 1392,372 now land on Tutorials
  $continues = if ($Resolution -eq "1920x1080") { @(@(1486, 315), @(1486, 315), @(1546, 315)) } else { @(@(1232, 282), @(1290, 256), @(1190, 282)) }  # 1232,282 first: 0.98.5a-RC10's menu (2026-12-12)
  foreach ($xy in $continues) {
    $hwnd = [SBS]::Find($procId, "Starsector")
    UI -Action click -Hwnd $hwnd -X $xy[0] -Y $xy[1] | Out-Null
    $deadline = (Get-Date).AddSeconds(60)
    do { Start-Sleep 3 } while ((Hits $log "Loading stage 39 - last") -lt 1 -and (Get-Date) -lt $deadline)
    if ((Hits $log "Loading stage 39 - last") -ge 1) { $loaded = $true; break }
  }
  if (-not $loaded) { Say "$tag NOT LOADED (Continue missed, or the save was not found)"; Stop-Process -Id $procId -Force -ErrorAction SilentlyContinue; Requeue $tag; continue }
  Start-Sleep 6
  # paused after the load: a posted Space starts the clock (a second one if the first stopped it)
  $running = $false
  foreach ($try in 1..2) {
    $c0 = Hits "$d\ti-$tag.txt" '^Clock: day'
    Wake $hwnd $x $y
    Post $hwnd 0x20 0x39
    Start-Sleep 28
    if ((Hits "$d\ti-$tag.txt" '^Clock: day') -gt $c0) { $running = $true; break }
  }
  [SBS]::SetWindowPos($hwnd, [IntPtr](-2), 0, 0, 0, 0, 0x13) | Out-Null
  Say ("$tag loaded, pid $procId, clock " + $(if ($running) { "running" } else { "NOT RUNNING" }))
  $g += [pscustomobject]@{ Tag = $tag; ProcId = $procId; Hwnd = $hwnd; Inst = $inst; Done = $false; Last = -1; LastAt = (Get-Date); Nudged = 0
    Base = $b; LastSaveWar = -1; LaunchWar = -1; X = $x; Y = $y; RateDay = 0; RateAt = (Get-Date); TogRate = -1.0; NoTogUntil = (Get-Date) }
}

if ($g.Count -gt 0) {
  $down = [IntPtr]0x002A0001
  $held = $false; $mark = 0; $t0 = Get-Date; $next = $t0; $ffSeconds = 0.0; $tick = Get-Date
  $start = @{}; foreach ($x in $g) { $c = Day $x.Tag; $start[$x.Tag] = if ($c) { $c.Run } else { 0 } }
  Say ("fast-forward: " + (($g | ForEach-Object { $_.Tag }) -join ', ') + $(if ($HoldShift) { " (Shift held)" } else { " (speed-up toggled, nothing held)" }))
  if (-not $HoldShift) {
    # one Shift, down and up, posted to each window: the toggle goes on
    foreach ($x in $g) { Post $x.Hwnd 0x10 0x2A; $x.RateDay = $start[$x.Tag]; $x.RateAt = Get-Date }
  }
  try {
    while ($true) {
      $now = Get-Date
      if (-not $HoldShift) { Start-Sleep -Milliseconds 1000 }
      else {
        if (-not $held) {
          # hold Left Shift system-wide; what the hold itself stamps as the last input is the mark to compare with
          [SBS]::keybd_event(0xA0, 0x2A, 0, [UIntPtr]::Zero); Start-Sleep -Milliseconds 150
          $held = $true; $mark = [SBS]::LastInput(); $tick = Get-Date
        } elseif ([SBS]::LastInput() -ne $mark) {
          # someone is at the machine: let go, and wait for it to fall quiet
          [SBS]::keybd_event(0xA0, 0x2A, 2, [UIntPtr]::Zero); $held = $false
          $ffSeconds += ((Get-Date) - $tick).TotalSeconds
          Say "keyboard or mouse touched: Shift released, waiting for $IdleSeconds s of quiet"
          do { Start-Sleep 5; $idle = Idle } while ($idle -lt $IdleSeconds -and ((Get-Date) - $t0).TotalMinutes -lt $MaxMinutes)
          foreach ($x in $g) { $x.LastAt = Get-Date }
          continue
        }
        foreach ($x in $g) { if (-not $x.Done) { [SBS]::PostMessage($x.Hwnd, 0x100, [IntPtr]0x10, $down) | Out-Null } }
        Start-Sleep -Milliseconds 250
      }
      if ($now -lt $next) { continue }
      $next = $now.AddSeconds(20)
      foreach ($x in $g) {
        if ($x.Done) { continue }
        if (-not (Get-Process -Id $x.ProcId -ErrorAction SilentlyContinue)) { $x.Done = $true; Say "$($x.Tag) GAME GONE"; continue }
        $c = Day $x.Tag
        $run = if ($c) { $c.Run } else { 0 }
        if ($run -gt $x.Last) { $x.Last = $run; $x.LastAt = $now; $x.Nudged = 0 }
        elseif (($now - $x.LastAt).TotalSeconds -gt 60 -and $x.Nudged -lt 3) {
          # the clock stands: a dialog (Enter, Escape), then a pause (Space)
          $x.Nudged++; $x.LastAt = $now
          Wake $x.Hwnd $x.X $x.Y
          if ($x.Nudged -eq 2) { Post $x.Hwnd 0x20 0x39 } else { Post $x.Hwnd 0x0D 0x1C; Start-Sleep 1; Post $x.Hwnd 0x1B 0x01 }
          Start-Sleep 2; [SBS]::SetWindowPos($x.Hwnd, [IntPtr](-2), 0, 0, 0, 0, 0x13) | Out-Null
          Say "$($x.Tag) clock stands at day ${run}: nudge $($x.Nudged)"
          $x.RateDay = $run; $x.RateAt = $now
        }
        if (-not $HoldShift -and ($now - $x.RateAt).TotalSeconds -ge 40) {
          # the toggle cannot be read back, so the clock is the check: a game that advances, but slower than any
          # speed-up would, has it off (the Shift was dropped, or something turned it off) and gets the Shift
          # again. A game slower AFTER a Shift had it on and lagging: one more Shift, then left for 15 minutes
          $rate = ($run - $x.RateDay) * 60 / ($now - $x.RateAt).TotalSeconds
          if ($x.TogRate -ge 0 -and $rate -gt 0 -and $rate -lt $x.TogRate * 0.8) {
            Post $x.Hwnd 0x10 0x2A; $x.NoTogUntil = $now.AddMinutes(15); $x.TogRate = -1.0
            Say ("$($x.Tag) slower after the Shift ({0:0} days a minute): toggled back, left for 15 minutes" -f $rate)
          } elseif ($rate -gt 0 -and $rate -lt $SlowRate -and $now -ge $x.NoTogUntil) {
            Post $x.Hwnd 0x10 0x2A; $x.TogRate = $rate
            Say ("$($x.Tag) at {0:0} days a minute: Shift posted to turn speed-up on" -f $rate)
          } else { $x.TogRate = -1.0 }
          $x.RateDay = $run; $x.RateAt = $now
        }
        if (($Checkpoint -or $Snapshots -gt 0) -and $c) {
          $war = $c.War
          $every = if ($Checkpoint) { $SaveEvery } else { $Snapshots }
          if ($Checkpoint -and (Hits "$d\ti-$($x.Tag).txt" '^(Offensive|Strike) launched') -gt 0) {
            # the war has opened: the save from before this line is the checkpoint (harvested below)
            $x.LaunchWar = $war; $x.Done = $true
            Stop-Process -Id $x.ProcId -Force -ErrorAction SilentlyContinue
            Say "$($x.Tag) WAR OPENED at war day $war; last save at war day $($x.LastSaveWar)"
          } elseif ($war - $x.LastSaveWar -ge $every) {
            # F5 with Shift let go; the save has landed when the clone's descriptor is rewritten
            if ($HoldShift) {
              [SBS]::keybd_event(0xA0, 0x2A, 2, [UIntPtr]::Zero); $held = $false
              $ffSeconds += ((Get-Date) - $tick).TotalSeconds
              Start-Sleep -Milliseconds 400
            }
            $desc = "$($x.Inst)\saves\$($x.Base)sbs$($x.Tag)\descriptor.xml"
            $before = (Get-Item $desc -ErrorAction SilentlyContinue).LastWriteTime
            Post $x.Hwnd 0x74 0x3F
            $saveDeadline = (Get-Date).AddSeconds(90)
            do { Start-Sleep 2; $after = (Get-Item $desc -ErrorAction SilentlyContinue).LastWriteTime } while ($after -eq $before -and (Get-Date) -lt $saveDeadline)
            if ($after -ne $before) {
              $x.LastSaveWar = $war; Say "$($x.Tag) quicksaved at war day $war"
              if (-not $Checkpoint -and $Snapshots -gt 0) {
                # the snapshot: the clone's save copied to <saves>\<Base><tag>d<war>, resumable with -Bases
                $snap = "$($x.Tag)d$war"
                $tmp = "$saves\$($x.Base)sbs$($x.Tag)"
                Remove-Item $tmp -Recurse -Force -ErrorAction SilentlyContinue
                Remove-Item "$saves\$($x.Base)$snap" -Recurse -Force -ErrorAction SilentlyContinue
                Copy-Item "$($x.Inst)\saves\$($x.Base)sbs$($x.Tag)" $tmp -Recurse -Force
                powershell -NoProfile -ExecutionPolicy Bypass -File "$ff\clone.ps1" -Base $x.Base -From "sbs$($x.Tag)" -To $snap | Out-Null
                Remove-Item $tmp -Recurse -Force -ErrorAction SilentlyContinue
                if (Test-Path "$saves\$($x.Base)$snap\campaign.xml") { Say "$($x.Tag) SNAPSHOT $($x.Base)$snap" } else { Say "$($x.Tag) SNAPSHOT FAILED at war day $war" }
              }
            }
            else { Say "$($x.Tag) QUICKSAVE NOT SEEN at war day $war (descriptor unchanged)" }
            $x.LastAt = Get-Date
            # the save stood the clock: the speed check starts over from here
            $c2 = Day $x.Tag; $x.RateDay = if ($c2) { $c2.Run } else { $run }; $x.RateAt = Get-Date
          }
        }
        if ($TrialSeconds -le 0 -and $run -ge $Days) {
          $x.Done = $true
          Stop-Process -Id $x.ProcId -Force -ErrorAction SilentlyContinue
          Say "$($x.Tag) REACHED $run days, war day $($c.War)"
        }
      }
      $el = ((Get-Date) - $t0).TotalSeconds
      if (-not ($g | Where-Object { -not $_.Done })) { break }
      if ($TrialSeconds -gt 0 -and $el -ge $TrialSeconds) { break }
      if ($el / 60 -ge $MaxMinutes) { Say "MAX MINUTES"; break }
    }
  } finally {
    if ($HoldShift) { [SBS]::keybd_event(0xA0, 0x2A, 2, [UIntPtr]::Zero) }
    if ($held) { $ffSeconds += ((Get-Date) - $tick).TotalSeconds }
    if (-not $HoldShift) { $ffSeconds = ((Get-Date) - $t0).TotalSeconds }
  }
  foreach ($x in $g) {
    $c = Day $x.Tag
    $run = if ($c) { $c.Run } else { 0 }
    Say ("{0}: {1} days in {2:0} s of fast-forward ({3:0} a minute), war day {4}" -f $x.Tag, ($run - $start[$x.Tag]), $ffSeconds,
      $(if ($ffSeconds -gt 0) { ($run - $start[$x.Tag]) * 60 / $ffSeconds } else { 0 }), $(if ($c) { $c.War }))
  }
}
foreach ($tag in $Tags) { "stop" | Set-Content "$d\tail-$tag.stop" }
Start-Sleep 5
KillGames
foreach ($x in $g) {
  $dump = @(Get-ChildItem "$($x.Inst)\saves\common" -Filter 'threatinc_sim*' -ErrorAction SilentlyContinue)
  if ($TrialSeconds -le 0 -and $dump.Count -gt 0) {
    $val = "$mod\tools\warsim\validation\$($x.Tag)"
    New-Item -ItemType Directory -Force $val | Out-Null
    $dump | Copy-Item -Destination $val -Force
    powershell -NoProfile -ExecutionPolicy Bypass -File "$ff\guard-digest.ps1" -Tag $x.Tag | Out-File -Encoding utf8 "$d\digest-$($x.Tag).txt"
  }
  Say "$($x.Tag) dumps: $($dump.Count)"
  if ($Checkpoint -and $x.LastSaveWar -ge 0) {
    # the checkpoint: the clone's last save from before the war opened. A save renames the one before it to
    # .bak first, so when the last F5 landed after the launch line the .bak pair is the one from before it
    $cl = "$($x.Inst)\saves\$($x.Base)sbs$($x.Tag)"
    $useBak = $x.LaunchWar -ge 0 -and $x.LastSaveWar -ge $x.LaunchWar
    if ($useBak -and (Test-Path "$cl\campaign.xml.bak") -and (Test-Path "$cl\descriptor.xml.bak")) {
      Move-Item "$cl\campaign.xml.bak" "$cl\campaign.xml" -Force
      Move-Item "$cl\descriptor.xml.bak" "$cl\descriptor.xml" -Force
      Say "$($x.Tag) checkpoint from the save before the last (the last was after the launch)"
    }
    $tmp = "$saves\$($x.Base)sbs$($x.Tag)"
    Remove-Item $tmp -Recurse -Force -ErrorAction SilentlyContinue
    Remove-Item "$saves\$($x.Base)$Checkpoint" -Recurse -Force -ErrorAction SilentlyContinue
    Move-Item $cl $tmp
    powershell -NoProfile -ExecutionPolicy Bypass -File "$ff\clone.ps1" -Base $x.Base -From "sbs$($x.Tag)" -To $Checkpoint | Out-Null
    Remove-Item $tmp -Recurse -Force -ErrorAction SilentlyContinue
    if (Test-Path "$saves\$($x.Base)$Checkpoint\campaign.xml") { Say "$($x.Tag) CHECKPOINT $($x.Base)$Checkpoint (last save war day $($x.LastSaveWar), war opened $($x.LaunchWar))" }
    else { Say "$($x.Tag) CHECKPOINT FAILED" }
  }
  # the clone is not kept (21 MB a game); the log and the dumps are
  Remove-Item "$($x.Inst)\saves\$($x.Base)sbs$($x.Tag)" -Recurse -Force -ErrorAction SilentlyContinue
}
Restore
Say "done"
"done" | Set-Content "$d\sbs-go.done"
