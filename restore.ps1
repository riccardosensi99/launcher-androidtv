# Rimette la home originale di Google TV. Da usare se qualcosa va storto.
$ErrorActionPreference = "Continue"
. (Join-Path $PSScriptRoot "common.ps1")

$Adb = Resolve-Adb
$Tv  = Resolve-TvAddress

& $Adb connect $Tv 2>&1 | Out-Null
Start-Sleep -Milliseconds 500

foreach ($p in $script:StockHome) {
    Write-Host "Riattivo $p" -ForegroundColor Cyan
    & $Adb -s $Tv shell pm enable $p 2>&1
}

& $Adb -s $Tv shell cmd package set-home-activity "com.google.android.apps.tv.launcherx/.home.HomeActivity" 2>&1 | Out-Null
& $Adb -s $Tv shell input keyevent KEYCODE_HOME 2>&1 | Out-Null

Write-Host ""
Write-Host "Home originale ripristinata. Se lo schermo resta nero, premi Home." -ForegroundColor Yellow
