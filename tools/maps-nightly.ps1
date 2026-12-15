# Runs the real maps in core/maps/real against their stages (Lab "maps run", 10 attempts per stage) and appends the
# output to maps-nightly.log in the repository root. The tables also go to the lab log (docs/lab-log/).
#
# To run it every night at 3:00 as a Windows scheduled task (use the full path of your checkout):
#   schtasks /create /tn "MinePather maps nightly" /sc daily /st 03:00 /tr "powershell -NoProfile -ExecutionPolicy Bypass -File C:\path\to\MinePather-Plus\tools\maps-nightly.ps1"
# Run it once now with:   schtasks /run /tn "MinePather maps nightly"
# Remove it again with:   schtasks /delete /tn "MinePather maps nightly" /f

$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
$log = Join-Path $root 'maps-nightly.log'
Add-Content -Path $log -Value ("==== maps run, " + (Get-Date -Format 'yyyy-MM-dd HH:mm') + " ====")
# Gradle writes some lines to stderr: take them as text, not as errors
& .\gradlew.bat :core:run --args="maps run --trials 10" 2>&1 | ForEach-Object { "$_" } | Add-Content -Path $log
$code = $LASTEXITCODE
Add-Content -Path $log -Value ("==== exit code " + $code + " ====")
exit $code
