# Drive the Starsector window by window messages (works while the desktop is locked): shot / click / key / keydown / keyup / rect.
# Only a window whose title STARTS with "Starsector 0." (the launcher and the game) is ever driven: on 2026-12-13 a looser match
# found some other 2256x1774 window with Starsector in its title and the clicks went there.
param([string]$Action = "rect", [string]$Out = "", [double]$Scale = 1.0, [int]$X = 0, [int]$Y = 0, [int]$Vk = 0, [int]$Ms = 60)
$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.Drawing
Add-Type @"
using System; using System.Runtime.InteropServices;
public class Bg {
  [StructLayout(LayoutKind.Sequential)] public struct RECT { public int Left, Top, Right, Bottom; }
  [DllImport("user32.dll")] public static extern bool GetClientRect(IntPtr h, out RECT r);
  [DllImport("user32.dll")] public static extern bool PrintWindow(IntPtr h, IntPtr dc, uint flags);
  [DllImport("user32.dll")] public static extern bool PostMessage(IntPtr h, uint msg, IntPtr w, IntPtr l);
  [DllImport("user32.dll")] public static extern uint MapVirtualKey(uint code, uint type);
  [DllImport("user32.dll", CharSet=CharSet.Unicode)] public static extern int GetWindowText(IntPtr h, System.Text.StringBuilder s, int n);
  [DllImport("user32.dll")] public static extern bool EnumWindows(EnumProc cb, IntPtr l);
  [DllImport("user32.dll")] public static extern bool IsWindowVisible(IntPtr h);
  [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
  public delegate bool EnumProc(IntPtr h, IntPtr l);
  public static IntPtr Find(string needle) {
    IntPtr found = IntPtr.Zero;
    EnumWindows((h, l) => { if (!IsWindowVisible(h)) return true;
      var sb = new System.Text.StringBuilder(256); GetWindowText(h, sb, 256);
      if (sb.ToString().StartsWith(needle, StringComparison.OrdinalIgnoreCase)) { found = h; return false; } return true; }, IntPtr.Zero);
    return found; }
}
"@ -ErrorAction SilentlyContinue
[Bg]::SetProcessDPIAware() | Out-Null
$h = [Bg]::Find("Starsector 0.")
if ($h -eq [IntPtr]::Zero) { "NOWINDOW"; exit 0 }
$cr = New-Object Bg+RECT; [Bg]::GetClientRect($h, [ref]$cr) | Out-Null
$cw = $cr.Right; $ch = $cr.Bottom
function MkLP([int]$x, [int]$y) { [IntPtr](($y -shl 16) -bor ($x -band 0xFFFF)) }
switch ($Action) {
  "rect" { "WINDOW client ${cw}x${ch}" }
  "shot" {
    $bmp = New-Object System.Drawing.Bitmap $cw, $ch
    $g = [System.Drawing.Graphics]::FromImage($bmp); $dc = $g.GetHdc()
    $ok = [Bg]::PrintWindow($h, $dc, 3)   # client only + full content
    $g.ReleaseHdc($dc); $g.Dispose()
    if ($Scale -ne 1.0) { $s = New-Object System.Drawing.Bitmap ([int]($cw*$Scale)), ([int]($ch*$Scale)); $g2 = [System.Drawing.Graphics]::FromImage($s)
      $g2.InterpolationMode = 'HighQualityBicubic'; $g2.DrawImage($bmp, 0, 0, $s.Width, $s.Height); $g2.Dispose(); $bmp.Dispose(); $bmp = $s }
    # how much of it is not black, so a blank grab is known without reading it
    $n = 0; $t = 0; for ($i = 5; $i -lt $bmp.Width; $i += 40) { for ($j = 5; $j -lt $bmp.Height; $j += 40) { $p = $bmp.GetPixel($i, $j); $t++; if ($p.R + $p.G + $p.B -gt 30) { $n++ } } }
    $bmp.Save($Out, [System.Drawing.Imaging.ImageFormat]::Png); $bmp.Dispose()
    "SHOT $Out ok=$ok ${cw}x${ch} lit $n of $t"
  }
  "click" {
    [Bg]::PostMessage($h, 0x0200, [IntPtr]0, (MkLP $X $Y)) | Out-Null; Start-Sleep -Milliseconds 120
    [Bg]::PostMessage($h, 0x0201, [IntPtr]1, (MkLP $X $Y)) | Out-Null; Start-Sleep -Milliseconds $Ms
    [Bg]::PostMessage($h, 0x0202, [IntPtr]0, (MkLP $X $Y)) | Out-Null
    "CLICK $X,$Y"
  }
  "move" { [Bg]::PostMessage($h, 0x0200, [IntPtr]0, (MkLP $X $Y)) | Out-Null; "MOVE $X,$Y" }
  "keydown" { $sc = [Bg]::MapVirtualKey($Vk, 0); [Bg]::PostMessage($h, 0x0100, [IntPtr]$Vk, [IntPtr](1 -bor ($sc -shl 16))) | Out-Null; "KEYDOWN $Vk" }
  "keyup" { $sc = [Bg]::MapVirtualKey($Vk, 0); [Bg]::PostMessage($h, 0x0101, [IntPtr]$Vk, [IntPtr]([int64](1 -bor ($sc -shl 16)) -bor 0xC0000000)) | Out-Null; "KEYUP $Vk" }
  "key" {
    $sc = [Bg]::MapVirtualKey($Vk, 0)
    [Bg]::PostMessage($h, 0x0100, [IntPtr]$Vk, [IntPtr](1 -bor ($sc -shl 16))) | Out-Null; Start-Sleep -Milliseconds $Ms
    [Bg]::PostMessage($h, 0x0101, [IntPtr]$Vk, [IntPtr]([int64](1 -bor ($sc -shl 16)) -bor 0xC0000000)) | Out-Null
    "KEY $Vk"
  }
}

