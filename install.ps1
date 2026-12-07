# Installa il launcher sulla TV e carica config e sfondo.
# Non tocca la home di sistema: serve makedefault.ps1 per quello.
$ErrorActionPreference = "Continue"
. (Join-Path $PSScriptRoot "common.ps1")

$Root = $PSScriptRoot
$Adb  = Resolve-Adb
$Tv   = Resolve-TvAddress
$Pkg  = $script:PackageName
$Dir  = "/sdcard/tvlauncher"
$Apk  = Join-Path $Root "tvlauncher.apk"

if (-not (Test-Path $Apk)) { Write-Host "APK non trovato. Lancia prima build.ps1" -ForegroundColor Red; exit 1 }

& $Adb connect $Tv 2>&1 | Out-Null
Start-Sleep -Milliseconds 500

Write-Host "Installo sulla TV..." -ForegroundColor Cyan
& $Adb -s $Tv install -r -g "$Apk"
if ($LASTEXITCODE -ne 0) { Write-Host "Installazione fallita" -ForegroundColor Red; exit 1 }

# /sdcard/tvlauncher invece di Android/data: su Android 11 adb non puo' scrivere la seconda.
& $Adb -s $Tv shell "mkdir -p $Dir" 2>&1 | Out-Null

function Push-IfExists($localName) {
    $local = Join-Path $Root $localName
    if (-not (Test-Path $local)) { return $false }
    $out = & $Adb -s $Tv push "$local" "$Dir/$localName" 2>&1
    if ($LASTEXITCODE -eq 0) {
        Write-Host "  $localName caricato" -ForegroundColor DarkGray
        return $true
    }
    Write-Host "  $localName NON caricato: $out" -ForegroundColor Yellow
    return $false
}

$cfgOk = Push-IfExists "config.json"
foreach ($name in @("wallpaper.jpg", "wallpaper.png", "wallpaper.jpeg", "wallpaper.webp")) {
    if (Test-Path (Join-Path $Root $name)) { Push-IfExists $name | Out-Null; break }
}

& $Adb -s $Tv shell am force-stop $Pkg 2>&1 | Out-Null
& $Adb -s $Tv shell am start -n $script:MainActivity 2>&1 | Out-Null

Write-Host ""
if ($cfgOk) {
    Write-Host "Installato e configurato." -ForegroundColor Green
} else {
    Write-Host "Installato, ma senza config: l'app usa i valori di default." -ForegroundColor Yellow
}
