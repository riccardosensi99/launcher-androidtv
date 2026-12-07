# Compila l'APK usando solo l'SDK Android gia' installato.
# Niente Gradle, nessuna dipendenza da scaricare, nessuna libreria esterna.
$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot "common.ps1")

$Root       = $PSScriptRoot
$Sdk        = Resolve-Sdk
$BuildTools = Resolve-Newest (Join-Path $Sdk "build-tools") "build-tools"
$Platform   = Resolve-Newest (Join-Path $Sdk "platforms") "piattaforma"
$AndroidJar = Join-Path $Platform "android.jar"
$Out        = Join-Path $Root "build"
$Keystore   = Join-Path $Root "launcher.keystore"
$FinalApk   = Join-Path $Root "tvlauncher.apk"

if (-not (Test-Path $AndroidJar)) { throw "android.jar non trovato in $Platform" }
Write-Host "SDK: $(Split-Path $BuildTools -Leaf) / $(Split-Path $Platform -Leaf)" -ForegroundColor DarkGray

Write-Host "[1/7] pulizia" -ForegroundColor Cyan
if (Test-Path $Out) { Remove-Item -Recurse -Force $Out }
New-Item -ItemType Directory -Force -Path "$Out\res","$Out\gen","$Out\classes","$Out\dex" | Out-Null

Write-Host "[2/7] compilo le risorse" -ForegroundColor Cyan
& "$BuildTools\aapt2.exe" compile --dir "$Root\res" -o "$Out\res\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile fallito" }

Write-Host "[3/7] collego le risorse e genero R.java" -ForegroundColor Cyan
& "$BuildTools\aapt2.exe" link `
    -o "$Out\app-unsigned.apk" `
    -I "$AndroidJar" `
    --manifest "$Root\AndroidManifest.xml" `
    --java "$Out\gen" `
    --min-sdk-version 21 `
    --target-sdk-version 29 `
    "$Out\res\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 link fallito" }

Write-Host "[4/7] compilo il codice Java" -ForegroundColor Cyan
$sources = @()
$sources += (Get-ChildItem -Recurse -Filter *.java -Path "$Root\java").FullName
$sources += (Get-ChildItem -Recurse -Filter *.java -Path "$Out\gen").FullName
& javac -source 11 -target 11 -nowarn -encoding UTF-8 -classpath "$AndroidJar" -d "$Out\classes" $sources
if ($LASTEXITCODE -ne 0) { throw "javac fallito" }

Write-Host "[5/7] converto in dex" -ForegroundColor Cyan
$classes = (Get-ChildItem -Recurse -Filter *.class -Path "$Out\classes").FullName
$d8 = Join-Path $BuildTools "d8.bat"
if (Test-Path $d8) {
    & $d8 --lib "$AndroidJar" --min-api 21 --output "$Out\dex" $classes
} else {
    & java -cp (Join-Path $BuildTools "lib\d8.jar") com.android.tools.r8.D8 `
        --lib "$AndroidJar" --min-api 21 --output "$Out\dex" $classes
}
if ($LASTEXITCODE -ne 0) { throw "d8 fallito" }

Write-Host "[6/7] assemblo l'APK" -ForegroundColor Cyan
Copy-Item "$Out\app-unsigned.apk" "$Out\app-with-dex.apk" -Force

$dexFiles = Get-ChildItem -Path "$Out\dex" -Filter "classes*.dex"
if ($dexFiles.Count -eq 0) { throw "nessun classes.dex generato" }

# Niente dipendenza da 'jar': si usano le API zip di .NET.
Add-Type -AssemblyName System.IO.Compression | Out-Null
Add-Type -AssemblyName System.IO.Compression.FileSystem | Out-Null
$zip = [System.IO.Compression.ZipFile]::Open("$Out\app-with-dex.apk", [System.IO.Compression.ZipArchiveMode]::Update)
try {
    foreach ($d in $dexFiles) {
        $old = $zip.GetEntry($d.Name)
        if ($old) { $old.Delete() }
        [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
            $zip, $d.FullName, $d.Name,
            [System.IO.Compression.CompressionLevel]::Optimal) | Out-Null
    }
} finally {
    $zip.Dispose()
}

$DebugKs = Join-Path $env:USERPROFILE ".android\debug.keystore"
$KsType  = $null
if (Test-Path $Keystore) {
    $KsPath = $Keystore; $KsAlias = "launcher"
} elseif (Test-Path $DebugKs) {
    $KsPath = $DebugKs; $KsAlias = "androiddebugkey"
} else {
    $Keytool = Find-Keytool
    if ($Keytool) {
        & $Keytool -genkeypair -keystore "$Keystore" -storepass android -keypass android `
            -alias launcher -keyalg RSA -keysize 2048 -validity 10000 `
            -dname "CN=TV Launcher, O=Home, C=IT"
        if ($LASTEXITCODE -ne 0) { throw "keytool fallito" }
        $KsPath = $Keystore; $KsAlias = "launcher"
    } else {
        # Nessun JDK raggiungibile: si usa il generatore di certificati di Windows.
        $P12 = Join-Path $Root "launcher.p12"
        if (-not (Test-Path $P12)) {
            $cert = New-SelfSignedCertificate -Type Custom -Subject "CN=TV Launcher, O=Home, C=IT" `
                -KeyAlgorithm RSA -KeyLength 2048 -HashAlgorithm SHA256 -KeySpec Signature `
                -KeyExportPolicy Exportable -NotAfter (Get-Date).AddYears(30) `
                -CertStoreLocation "Cert:\CurrentUser\My"
            $pwd = ConvertTo-SecureString -String "android" -Force -AsPlainText
            Export-PfxCertificate -Cert $cert -FilePath $P12 -Password $pwd | Out-Null
            Remove-Item ("Cert:\CurrentUser\My\" + $cert.Thumbprint) -ErrorAction SilentlyContinue
        }
        $KsPath = $P12; $KsAlias = $null; $KsType = "PKCS12"
    }
}

& "$BuildTools\zipalign.exe" -f -p 4 "$Out\app-with-dex.apk" "$Out\app-aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "zipalign fallito" }

Write-Host "[7/7] firmo" -ForegroundColor Cyan
$signArgs = @("sign", "--ks", "$KsPath", "--ks-pass", "pass:android", "--key-pass", "pass:android")
if ($KsType)  { $signArgs += @("--ks-type", $KsType) }
if ($KsAlias) { $signArgs += @("--ks-key-alias", $KsAlias) }
$signArgs += @("--out", "$FinalApk", "$Out\app-aligned.apk")
& "$BuildTools\apksigner.bat" @signArgs
if ($LASTEXITCODE -ne 0) { throw "apksigner fallito" }

$size = [math]::Round((Get-Item $FinalApk).Length / 1KB, 1)
Write-Host ""
Write-Host "Fatto: $FinalApk ($size KB)" -ForegroundColor Green
