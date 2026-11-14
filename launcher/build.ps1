# Compile le launcher FREE_TV sans Gradle : javac -> d8 -> aapt2 -> zipalign -> apksigner.
# Prerequis : un JDK (javac) et le SDK Android installe par  setup.ps1 -Launcher
$ErrorActionPreference = 'Stop'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$root = Split-Path -Parent $here

$sdk = $env:ANDROID_HOME
if (-not $sdk -or -not (Test-Path $sdk)) { $sdk = Join-Path $root 'vendor\android-sdk' }
if (-not (Test-Path (Join-Path $sdk 'build-tools'))) {
    throw "SDK Android introuvable. Lance d'abord : powershell -ExecutionPolicy Bypass -File setup.ps1 -Launcher"
}
$bt = Get-ChildItem (Join-Path $sdk 'build-tools') -Directory | Sort-Object { [version]($_.Name -replace '[^0-9.]', '') } | Select-Object -Last 1
$plat = Get-ChildItem (Join-Path $sdk 'platforms') -Directory | Sort-Object { [int]($_.Name -replace '\D', '') } | Select-Object -Last 1
$jar = Join-Path $plat.FullName 'android.jar'
if (-not (Test-Path $jar)) { throw "android.jar introuvable dans $($plat.FullName)" }
if (-not (Get-Command javac -ErrorAction SilentlyContinue)) { throw 'javac introuvable : installe un JDK (17 ou plus).' }

# d8 et apksigner (.bat) exigent un JAVA_HOME valide, c'est-a-dire le dossier du JDK et pas son sous-dossier bin.
# Erreur frequente : JAVA_HOME = C:\Program Files\OpenJDK\bin. On corrige pour ce script seulement.
$jh = $env:JAVA_HOME
if ($jh -and -not (Test-Path (Join-Path $jh 'bin\java.exe')) -and (Test-Path (Join-Path $jh 'java.exe'))) { $env:JAVA_HOME = Split-Path -Parent $jh }
if (-not $env:JAVA_HOME -or -not (Test-Path (Join-Path $env:JAVA_HOME 'bin\java.exe'))) {
    $env:JAVA_HOME = Split-Path -Parent (Split-Path -Parent (Get-Command javac).Source)
}

function Invoke-Tool {
    param([string]$Exe, [string[]]$Arguments)
    & $Exe @Arguments
    if ($LASTEXITCODE -ne 0) { throw "Echec : $(Split-Path -Leaf $Exe) (code $LASTEXITCODE)" }
}

$build = Join-Path $here 'build'
if (Test-Path $build) { Remove-Item -Recurse -Force $build }
New-Item -ItemType Directory -Force (Join-Path $build 'classes') | Out-Null

Write-Host '[1/5] javac'
$sources = (Get-ChildItem (Join-Path $here 'src') -Recurse -Filter *.java).FullName
Invoke-Tool 'javac' (@('-source', '8', '-target', '8', '-Xlint:-options', '-encoding', 'UTF-8', '-bootclasspath', $jar, '-d', (Join-Path $build 'classes')) + $sources)

Write-Host '[2/5] d8'
# Un seul .jar plutôt que la liste des .class : d8.bat passe par cmd.exe, limité à 8191 caractères.
$classesJar = Join-Path $build 'classes.jar'
Invoke-Tool 'jar' @('cf', $classesJar, '-C', (Join-Path $build 'classes'), '.')
Invoke-Tool (Join-Path $bt.FullName 'd8.bat') @('--release', '--lib', $jar, '--min-api', '21', '--output', $build, $classesJar)

Write-Host '[3/5] aapt2'
# Version : lue dans Version.java (seule source), affichée dans INFOS SYSTEME et vérifiée lors des mises à jour.
$verSrc = Get-Content (Join-Path $here 'src\dev\freetv\launcher\Version.java') -Raw
$verName = [regex]::Match($verSrc, 'NAME\s*=\s*"([^"]+)"').Groups[1].Value
$verCode = [regex]::Match($verSrc, 'CODE\s*=\s*(\d+)').Groups[1].Value
if (-not $verName -or -not $verCode) { throw 'Version introuvable dans Version.java' }
Write-Host "      version $verName ($verCode)"
$unsigned = Join-Path $build 'unsigned.apk'
Invoke-Tool (Join-Path $bt.FullName 'aapt2.exe') @('link', '-o', $unsigned, '--manifest', (Join-Path $here 'AndroidManifest.xml'), '-I', $jar,
    '--min-sdk-version', '21', '--target-sdk-version', '34', '--version-code', $verCode, '--version-name', $verName)
Push-Location $build
try { Invoke-Tool (Join-Path $bt.FullName 'aapt.exe') @('add', 'unsigned.apk', 'classes.dex') } finally { Pop-Location }

Write-Host '[4/5] zipalign'
$aligned = Join-Path $build 'aligned.apk'
Invoke-Tool (Join-Path $bt.FullName 'zipalign.exe') @('-f', '-p', '4', $unsigned, $aligned)

Write-Host '[5/5] apksigner'
# Cle de signature locale, generee une fois et jamais partagee : c'est elle qui garantit
# que seule ta machine peut publier une mise a jour du launcher sur ta TV.
$ksDir = Join-Path $here 'keystore'
$ks = Join-Path $ksDir 'freetv.jks'
$passFile = Join-Path $ksDir 'pass.txt'
if (-not (Test-Path $ks)) {
    New-Item -ItemType Directory -Force $ksDir | Out-Null
    $bytes = New-Object byte[] 24
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    $pass = [Convert]::ToBase64String($bytes) -replace '[^A-Za-z0-9]', 'x'
    [System.IO.File]::WriteAllText($passFile, $pass)
    Invoke-Tool 'keytool' @('-genkeypair', '-keystore', $ks, '-storepass', $pass, '-keypass', $pass, '-alias', 'freetv',
        '-keyalg', 'RSA', '-keysize', '2048', '-validity', '10000', '-dname', 'CN=FREE_TV local build')
}
$out = Join-Path $build 'freetv-launcher.apk'
Invoke-Tool (Join-Path $bt.FullName 'apksigner.bat') @('sign', '--ks', $ks, '--ks-key-alias', 'freetv',
    '--ks-pass', "file:$passFile", '--out', $out, $aligned)  # sans --key-pass : même mot de passe (relire le fichier = fin de fichier)
Invoke-Tool (Join-Path $bt.FullName 'apksigner.bat') @('verify', $out)

$kb = [math]::Round((Get-Item $out).Length / 1KB)
Write-Host ""
Write-Host "OK  $out  ($kb Ko)"
Write-Host "SHA-256 : $((Get-FileHash $out -Algorithm SHA256).Hash.ToLower())"
Write-Host "Installe-le depuis le tableau de bord : onglet APPS > Installer le launcher."
