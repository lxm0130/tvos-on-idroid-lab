# SPDX-License-Identifier: GPL-3.0-or-later
<#
.SYNOPSIS
  Export, migrate, and verify the tvOS 48 kHz HDMI iDroidAudio.driver across Android phones running iDroid.

.EXAMPLE
  # 1) Export driver from an already-working phone
  pwsh .\scripts\setup-tv-audio.ps1 -ExportFrom 192.168.1.239:5555 -DriverDir .\iDroidAudio.driver

  # 2) Deploy driver to a new phone and verify ikernel.log
  pwsh .\scripts\setup-tv-audio.ps1 -Target 192.168.1.234:5555 -DriverDir .\iDroidAudio.driver

  # 3) One-shot migrate directly from phone A to phone B
  pwsh .\scripts\setup-tv-audio.ps1 -ExportFrom 192.168.1.239:5555 -Target 192.168.1.234:5555
#>
param(
  [string]$ExportFrom = "",
  [string]$Target = "",
  [string]$DriverDir = (Join-Path $env:TEMP "iDroidAudio.driver"),
  [string]$Adb = "adb"
)

$ErrorActionPreference = "Stop"
$HalDir = "files/tv/root/Library/Audio/Plug-Ins/HAL/iDroidAudio.driver"

if (-not $ExportFrom -and -not $Target) {
  throw "Specify -ExportFrom <addr>, -Target <addr>, or both."
}

function Connect-IfTcp([string]$Addr) {
  if ($Addr -match ":\d+$") {
    & $Adb connect $Addr | Out-Host
  }
  $state = (& $Adb -s $Addr get-state 2>&1).Trim()
  if ($state -ne "device") {
    throw "Device $Addr is not ready (state: $state)"
  }
}

function Get-LocalSha256([string]$Path) {
  return (Get-FileHash -LiteralPath $Path -Algorithm SHA256).Hash.ToLowerInvariant()
}

if ($ExportFrom) {
  Write-Host "=== Exporting iDroidAudio.driver from $ExportFrom ==="
  Connect-IfTcp $ExportFrom
  New-Item -ItemType Directory -Force -Path $DriverDir | Out-Null

  $b64Bin = & $Adb -s $ExportFrom shell run-as dev.idroid.panel base64 "$HalDir/iDroidAudio"
  if ($LASTEXITCODE -ne 0) { throw "Failed to read iDroidAudio from $ExportFrom" }
  [System.IO.File]::WriteAllBytes((Join-Path $DriverDir "iDroidAudio"), [Convert]::FromBase64String(($b64Bin -join "").Trim()))

  $b64Plist = & $Adb -s $ExportFrom shell run-as dev.idroid.panel base64 "$HalDir/Info.plist"
  if ($LASTEXITCODE -ne 0) { throw "Failed to read Info.plist from $ExportFrom" }
  [System.IO.File]::WriteAllBytes((Join-Path $DriverDir "Info.plist"), [Convert]::FromBase64String(($b64Plist -join "").Trim()))

  Write-Host "Exported to: $DriverDir"
  Write-Host "  iDroidAudio SHA256: $(Get-LocalSha256 (Join-Path $DriverDir 'iDroidAudio'))"
  Write-Host "  Info.plist  SHA256: $(Get-LocalSha256 (Join-Path $DriverDir 'Info.plist'))"
}

if ($Target) {
  $binPath = Join-Path $DriverDir "iDroidAudio"
  $plistPath = Join-Path $DriverDir "Info.plist"
  if (-not (Test-Path $binPath) -or -not (Test-Path $plistPath)) {
    throw "Driver files not found in $DriverDir (need iDroidAudio and Info.plist)."
  }

  $expBin = Get-LocalSha256 $binPath
  $expPlist = Get-LocalSha256 $plistPath

  Write-Host "=== Checking target $Target ==="
  Connect-IfTcp $Target
  $uid = (& $Adb -s $Target shell run-as dev.idroid.panel id 2>&1)
  if ($LASTEXITCODE -ne 0 -or $uid -notmatch "uid=") {
    throw "run-as dev.idroid.panel failed on $Target. Ensure debuggable iDroid APK is installed."
  }
  & $Adb -s $Target shell run-as dev.idroid.panel test -f files/tv/root/System/Library/xpc/launchd.plist
  if ($LASTEXITCODE -ne 0) {
    throw "tvOS is not initialized yet on $Target (missing launchd.plist)."
  }

  Write-Host "=== Deploying iDroidAudio.driver to $Target ==="
  & $Adb -s $Target shell run-as dev.idroid.panel mkdir -p "$HalDir"
  if ($LASTEXITCODE -ne 0) { throw "Failed to create $HalDir" }

  $b64Bin = [Convert]::ToBase64String([System.IO.File]::ReadAllBytes($binPath))
  $b64Plist = [Convert]::ToBase64String([System.IO.File]::ReadAllBytes($plistPath))
  $b64Bin | & $Adb -s $Target shell -T "run-as dev.idroid.panel sh -c 'base64 -d > $HalDir/iDroidAudio && chmod 755 $HalDir/iDroidAudio'"
  if ($LASTEXITCODE -ne 0) { throw "Failed to push iDroidAudio" }
  $b64Plist | & $Adb -s $Target shell -T "run-as dev.idroid.panel sh -c 'base64 -d > $HalDir/Info.plist && chmod 644 $HalDir/Info.plist'"
  if ($LASTEXITCODE -ne 0) { throw "Failed to push Info.plist" }

  $sums = (& $Adb -s $Target shell run-as dev.idroid.panel sha256sum "$HalDir/iDroidAudio" "$HalDir/Info.plist") -join "`n"
  if ($sums -notmatch $expBin -or $sums -notmatch $expPlist) {
    throw "SHA256 mismatch after deploy:`n$sums"
  }
  Write-Host "SHA256 verified."

  Write-Host "=== Restarting iDroid on $Target ==="
  & $Adb -s $Target shell am force-stop dev.idroid.panel
  Start-Sleep -Seconds 1
  & $Adb -s $Target shell am start -W -n dev.idroid.panel/.MainActivity | Out-Host

  Write-Host "=== Waiting for audio initialization in ikernel.log ==="
  $ok = $false
  for ($i = 0; $i -lt 30; $i++) {
    Start-Sleep -Seconds 1
    $log = (& $Adb -s $Target shell run-as dev.idroid.panel cat files/tv/ikernel.log 2>&1) -join "`n"
    if ($log -match "speaker:" -and $log -match "audio link") {
      Write-Host "Audio ready at t=${i}s!"
      $ok = $true
      break
    }
  }
  Write-Host "=== ikernel.log ==="
  & $Adb -s $Target shell run-as dev.idroid.panel cat files/tv/ikernel.log
  if (-not $ok) {
    Write-Warning "Audio lines not detected yet in ikernel.log. Wait for tvOS to finish booting and check again."
    exit 1
  }
}
