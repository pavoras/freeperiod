<#
  FreePeriod. gate.
  -Schnell   common engine/shared metadata, engine JVM and shared Android unit tests, app compile (offline, no debug key needed)
  -Voll      + app unit/Robolectric tests (Roborazzi compare), lint, release manifest INTERNET check
  -Aufnehmen record Roborazzi references instead of comparing
  -Online    allow Gradle network access (to fill the shared cache)
  -Tests     optional Gradle --tests filter for :app:testPlayDebugUnitTest
  Exit code 0 = green. Full log in .tools/check-<mode>.log
#>
param(
    [switch] $Schnell,
    [switch] $Voll,
    [switch] $Aufnehmen,
    [switch] $Online,
    [string] $Tests
)
$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
$tools = Join-Path $env:USERPROFILE 'dev-tools'
$env:JAVA_HOME = Join-Path $tools 'jdk17'
$env:GRADLE_USER_HOME = Join-Path $tools 'gradle-home'
$env:ANDROID_HOME = Join-Path $tools 'android-sdk'
$gradle = Join-Path $tools 'gradle-8.11.1\bin\gradle.bat'

if (-not ($Schnell -or $Voll -or $Aufnehmen)) { $Schnell = $true }
$mode = if ($Aufnehmen) { 'aufnehmen' } elseif ($Voll) { 'voll' } else { 'schnell' }
# Quick mode may run in a sandbox: keep AGP's user dir inside the repo (no debug key needed).
if ($mode -eq 'schnell') { $env:ANDROID_USER_HOME = Join-Path $repo '.tools\android-user-home' }

# Quick mode compiles only: packaging needs the debug key in ~/.android, outside a sandbox.
$tasks = @(':engine:jvmTest', ':app:compilePlayDebugKotlin', ':app:compileFdroidDebugKotlin', ':app:compilePlayDebugUnitTestKotlin')
$extra = @()
if ($Voll -or $Aufnehmen) {
    $tasks += ':app:testPlayDebugUnitTest'
    # Both stores: Play (with the supporter purchase) and F-Droid (free dependencies only).
    if ($Voll) { $tasks += @(':app:assemblePlayDebug', ':app:lintPlayDebug', ':app:assemblePlayRelease', ':app:assembleFdroidRelease') }
    $extra += if ($Aufnehmen) { '-Proborazzi.test.record=true' } else { '-Proborazzi.test.compare=true' }
    # A filter applies to the task right before it, so keep it with the app unit tests.
    if ($Tests) { $tasks = @(':app:testPlayDebugUnitTest', '--tests', $Tests) }
}
if ($Schnell -or $Voll) {
    $extra += '-Pfreeperiod.checkCommonMetadata=true'
    $tasks += @(':shared:testDebugUnitTest', ':engine:compileCommonMainKotlinMetadata', ':shared:compileCommonMainKotlinMetadata')
}
$gargs = @('--console=plain', '-Porg.gradle.java.installations.auto-download=false') + $extra + $tasks
if (-not $Online) { $gargs = @('--offline') + $gargs }

New-Item -ItemType Directory -Force (Join-Path $repo '.tools') | Out-Null
# One log per run, so parallel rounds never overwrite each other's output.
$log = Join-Path $repo ".tools\check-$mode-$PID.log"
# No -Wait: it also waits for the Gradle daemon the build leaves running, so it never returns.
$proc = Start-Process -FilePath $gradle -ArgumentList $gargs -WorkingDirectory $repo -NoNewWindow -PassThru `
    -RedirectStandardOutput $log -RedirectStandardError "$log.err"
$null = $proc.Handle  # keep the handle so ExitCode is available after exit
$proc.WaitForExit()
$code = $proc.ExitCode
Add-Content -Path $log -Value (Get-Content "$log.err" -Raw -ErrorAction SilentlyContinue)
Remove-Item "$log.err" -ErrorAction SilentlyContinue

if ($code -eq 0 -and $Voll) {
    $manifests = Get-ChildItem (Join-Path $repo 'app\build\intermediates') -Recurse -Filter AndroidManifest.xml |
        Where-Object { $_.FullName -match 'merged_manifest\\(play|fdroid)Release' }
    if (@($manifests).Count -lt 2) { Write-Output 'FAIL: merged release manifests (play, fdroid) not found'; exit 2 }
    if ($manifests | Select-String -SimpleMatch 'android.permission.INTERNET') {
        Write-Output 'FAIL: release manifest contains android.permission.INTERNET'; exit 3
    }
    Write-Output 'OK: no INTERNET permission in the release manifests (play, fdroid)'
}

$results = foreach ($task in $tasks) {
    if ($task -match '^:([^:]+):(jvmTest|testDebugUnitTest|testPlayDebugUnitTest)$') {
        Get-ChildItem (Join-Path $repo "$($Matches[1])\build\test-results\$($Matches[2])") `
            -Filter 'TEST-*.xml' -ErrorAction SilentlyContinue
    }
}
if ($results) {
    $sum = @{ tests = 0; failures = 0; errors = 0; skipped = 0 }
    foreach ($r in $results) { $x = [xml](Get-Content $r.FullName -Raw); foreach ($k in @($sum.Keys)) { $sum[$k] += [int]$x.testsuite.$k } }
    Write-Output ("Tests: {0} run, {1} failed, {2} errors, {3} skipped" -f $sum.tests, $sum.failures, $sum.errors, $sum.skipped)
}
if ($code -ne 0) {
    Write-Output "FAIL ($mode), exit $code. Last lines of $log :"
    Get-Content $log -Tail 40
} else { Write-Output "GREEN ($mode)" }
exit $code


