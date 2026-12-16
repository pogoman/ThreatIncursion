# Sets threatinc_debugPlayerIgnored (no fleet stops for the player's) in the test file (luna-set.ps1). It is
# global, not per save: turn it OFF again when testing is done, or no fleet will ever meet yours.
param([ValidateSet("on", "off")][string]$State = "on")
& "$PSScriptRoot\luna-set.ps1" -Key threatinc_debugPlayerIgnored -Value $(if ($State -eq "on") { "true" } else { "false" })
