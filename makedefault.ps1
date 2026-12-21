# Rende questo launcher l'unica home attiva.
#
# Vanno disattivati DUE pacchetti, non uno solo: spegnendo solo launcherx,
# setupwraith/RecoveryActivity viene lanciata in loop dal sistema come home
# di ripiego e la TV diventa inutilizzabile (schermo lampeggiante).
$ErrorActionPreference = "Continue"
. (Join-Path $PSScriptRoot "common.ps1")

$Adb = Resolve-Adb
$Tv  = Resolve-TvAddress
$Pkg = $script:PackageName

& $Adb connect $Tv 2>&1 | Out-Null
Start-Sleep -Milliseconds 500

# Senza una home funzionante installata si resta senza niente.
$installed = & $Adb -s $Tv shell pm list packages $Pkg 2>&1
if ("$installed" -notmatch [regex]::Escape($Pkg)) {
    Write-Host "Il launcher non risulta installato. Lancia prima install.ps1" -ForegroundColor Red
    exit 1
}

Write-Host "Permessi..." -ForegroundColor Cyan
& $Adb -s $Tv shell pm grant $Pkg android.permission.READ_TV_LISTINGS 2>&1 | Out-Null
& $Adb -s $Tv shell pm grant $Pkg android.permission.READ_EXTERNAL_STORAGE 2>&1 | Out-Null

# Il tasto SORGENTE del telecomando apre il pannello di com.tcl.suspension:
# se e' disattivato il tasto non fa nulla. Va lasciato acceso.
foreach ($p in $script:KeepEnabled) {
    Write-Host "Mi assicuro che $p sia attivo" -ForegroundColor Cyan
    & $Adb -s $Tv shell pm enable $p 2>&1 | Out-Null
}

foreach ($p in $script:StockHome) {
    Write-Host "Disattivo $p" -ForegroundColor Cyan
    & $Adb -s $Tv shell pm disable-user --user 0 $p 2>&1
}

& $Adb -s $Tv shell cmd package set-home-activity $script:MainActivity 2>&1 | Out-Null
Start-Sleep -Milliseconds 500
& $Adb -s $Tv shell input keyevent KEYCODE_HOME 2>&1 | Out-Null

Write-Host ""
Write-Host "Home risolta ora:" -ForegroundColor Cyan
& $Adb -s $Tv shell cmd package resolve-activity --brief -c android.intent.category.HOME -a android.intent.action.MAIN 2>&1
Write-Host ""
Write-Host "Per tornare indietro:  .\restore.ps1" -ForegroundColor Green
