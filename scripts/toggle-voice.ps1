<#
.SYNOPSIS
  Toggle voice assistant mode on an Android TV / Google TV over ADB.
.EXAMPLE
  .\scripts\toggle-voice.ps1 -TvHost 192.168.1.50 -Mode tv-voice
  .\scripts\toggle-voice.ps1 -TvHost 192.168.1.50 -Mode google
#>
param(
    [Parameter(Mandatory = $true)][string]$TvHost,
    [Parameter(Mandatory = $true)][ValidateSet('tv-voice', 'google')][string]$Mode,
    [string]$Adb = 'adb'
)
$ErrorActionPreference = 'Stop'

& $Adb connect "$TvHost`:5555" | Out-Null

if ($Mode -eq 'tv-voice') {
    Write-Host "Granting RECORD_AUDIO to com.adarsh.tvvoice..."
    & $Adb -s "$TvHost`:5555" shell pm grant com.adarsh.tvvoice android.permission.RECORD_AUDIO
    Write-Host "TV Voice ready. Launch it from its tile or map your remote key."
    Write-Host "Note: Before disabling com.google.android.katniss, confirm another RecognitionService is available!"
} else {
    Write-Host "Re-enabling Google Assistant (com.google.android.katniss)..."
    & $Adb -s "$TvHost`:5555" shell pm enable --user 0 com.google.android.katniss
    Write-Host "Google Assistant enabled."
}
