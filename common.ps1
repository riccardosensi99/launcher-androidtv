# Impostazioni condivise dagli altri script.
# Si puo' sovrascrivere tutto con variabili d'ambiente, senza toccare i file.

function Resolve-Adb {
    if ($env:ADB_PATH -and (Test-Path $env:ADB_PATH)) { return $env:ADB_PATH }
    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    $candidates = @(
        (Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe"),
        (Join-Path $env:USERPROFILE "Downloads\platform-tools-latest-windows\platform-tools\adb.exe"),
        (Join-Path $env:USERPROFILE "platform-tools\adb.exe"),
        "C:\platform-tools\adb.exe"
    )
    foreach ($c in $candidates) { if (Test-Path $c) { return $c } }
    throw "adb non trovato. Imposta `$env:ADB_PATH con il percorso di adb.exe"
}

function Resolve-TvAddress {
    if ($env:TV_ADDR) { return $env:TV_ADDR }
    return "192.168.1.150:5555"
}

function Resolve-Sdk {
    if ($env:ANDROID_HOME -and (Test-Path $env:ANDROID_HOME)) { return $env:ANDROID_HOME }
    if ($env:ANDROID_SDK_ROOT -and (Test-Path $env:ANDROID_SDK_ROOT)) { return $env:ANDROID_SDK_ROOT }
    $local = Join-Path $env:LOCALAPPDATA "Android\Sdk"
    if (Test-Path $local) { return $local }
    throw "SDK Android non trovato. Imposta `$env:ANDROID_HOME"
}

# Prende la versione piu' recente installata, qualunque essa sia.
function Resolve-Newest($parent, $what) {
    if (-not (Test-Path $parent)) { throw "$what non trovato: $parent" }
    $dir = Get-ChildItem $parent -Directory | Sort-Object Name -Descending | Select-Object -First 1
    if (-not $dir) { throw "nessun $what in $parent" }
    return $dir.FullName
}

function Find-Keytool {
    $candidates = @()
    if ($env:JAVA_HOME) { $candidates += (Join-Path $env:JAVA_HOME "bin\keytool.exe") }
    foreach ($c in @("java", "javac")) {
        $cmd = Get-Command $c -ErrorAction SilentlyContinue
        if ($cmd) { $candidates += (Join-Path (Split-Path $cmd.Source) "keytool.exe") }
    }
    $candidates += "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe"
    $candidates += "C:\Program Files\Android\Android Studio\jre\bin\keytool.exe"
    $globs = @(
        "C:\Program Files\Java\*\bin\keytool.exe",
        "C:\Program Files (x86)\Java\*\bin\keytool.exe",
        "C:\Program Files\Eclipse Adoptium\*\bin\keytool.exe",
        "C:\Program Files\Microsoft\jdk*\bin\keytool.exe",
        "C:\Program Files\Amazon Corretto\*\bin\keytool.exe",
        (Join-Path $env:LOCALAPPDATA "Programs\Eclipse Adoptium\*\bin\keytool.exe"),
        (Join-Path $env:LOCALAPPDATA "Android\Sdk\jbr\bin\keytool.exe")
    )
    foreach ($g in $globs) {
        foreach ($f in (Get-ChildItem -Path $g -ErrorAction SilentlyContinue)) {
            $candidates += $f.FullName
        }
    }
    foreach ($c in $candidates) { if ($c -and (Test-Path $c)) { return $c } }
    return $null
}

$script:PackageName  = "com.mytv.launcher"
$script:MainActivity = "com.mytv.launcher/com.mytv.launcher.MainActivity"
# Pacchetti TCL da NON disattivare mai: senza, alcuni tasti del telecomando muoiono.
$script:KeepEnabled  = @(
    "com.tcl.suspension"   # pannello del tasto SORGENTE / INPUT
)
$script:StockHome    = @(
    "com.google.android.apps.tv.launcherx",
    "com.google.android.tungsten.setupwraith"
)
