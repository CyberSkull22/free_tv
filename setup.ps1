# Installe les outils necessaires dans vendor\ (rien n'est installe ailleurs sur le PC).
#   setup.ps1            -> ADB (platform-tools officiels de Google)
#   setup.ps1 -Launcher  -> en plus : SDK Android minimal pour compiler le launcher (~250 Mo)
#   setup.ps1 -Update    -> met a jour ADB (nouveaux platform-tools, signature Google reverifiee
#                           AVANT de remplacer l'ancienne version)
# Tout est telecharge en HTTPS depuis dl.google.com, et adb.exe n'est accepte que si sa
# signature numerique Google est valide.
param([switch]$Launcher, [switch]$Update)
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$vendor = Join-Path $root 'vendor'
New-Item -ItemType Directory -Force $vendor | Out-Null

function Get-Zip {
    param([string]$Url, [string]$Dest)
    $zip = Join-Path $vendor ('dl-' + [guid]::NewGuid().ToString('N') + '.zip')
    Write-Host "  telechargement : $Url"
    try {
        Invoke-WebRequest -Uri $Url -OutFile $zip -UseBasicParsing
        Expand-Archive -Path $zip -DestinationPath $Dest -Force
    } finally {
        # Supprime l'archive meme si le telechargement ou l'extraction echoue.
        if (Test-Path $zip) { Remove-Item -Force $zip }
    }
}

# Signature exacte : chaine de confiance valide ET certificat au nom de l'entreprise Google LLC.
# Un simple test « contient Google » laisserait passer un certificat « Not Google Ltd ».
function Test-GoogleSigned {
    param([string]$File)
    $sig = Get-AuthenticodeSignature $File
    if ($sig.Status -ne 'Valid' -or -not $sig.SignerCertificate) { return $false }
    $parts = $sig.SignerCertificate.Subject -split ',\s*'
    return ($parts -ccontains 'CN=Google LLC') -and ($parts -ccontains 'O=Google LLC') -and ($parts -ccontains 'C=US')
}

$adb = Join-Path $vendor 'platform-tools\adb.exe'
if ($Update -and (Test-Path $adb)) {
    Write-Host '[ADB] recherche de mise a jour...'
    $new = Join-Path $vendor 'pt-new'
    if (Test-Path $new) { Remove-Item -Recurse -Force $new }
    Get-Zip 'https://dl.google.com/android/repository/platform-tools-latest-windows.zip' $new
    $newAdb = Join-Path $new 'platform-tools\adb.exe'
    if (-not (Test-GoogleSigned $newAdb)) {
        $nsig = Get-AuthenticodeSignature $newAdb
        Remove-Item -Recurse -Force $new
        throw "Le nouvel adb.exe n'a pas une signature Google valide ($($nsig.Status)). Rien n'a ete remplace."
    }
    & $adb kill-server 2>$null
    Remove-Item -Recurse -Force (Join-Path $vendor 'platform-tools')
    Move-Item (Join-Path $new 'platform-tools') (Join-Path $vendor 'platform-tools')
    Remove-Item -Recurse -Force $new
    Write-Host '[ADB] mis a jour.'
}
if (Test-Path $adb) {
    Write-Host '[ADB] deja present.'
} else {
    Write-Host '[ADB] installation des platform-tools...'
    Get-Zip 'https://dl.google.com/android/repository/platform-tools-latest-windows.zip' $vendor
}
$sig = Get-AuthenticodeSignature $adb
if (-not (Test-GoogleSigned $adb)) {
    Remove-Item -Recurse -Force (Join-Path $vendor 'platform-tools')
    throw "adb.exe n'a pas une signature Google valide ($($sig.Status)). Fichiers supprimes par securite."
}
Write-Host "[ADB] signature valide : $($sig.SignerCertificate.Subject)"
& $adb version | Select-Object -First 1

if ($Launcher) {
    $sdk = Join-Path $vendor 'android-sdk'
    $mgr = Join-Path $sdk 'cmdline-tools\latest\bin\sdkmanager.bat'
    if (-not (Test-Path $mgr)) {
        Write-Host '[SDK] installation des outils en ligne de commande...'
        $tmp = Join-Path $vendor 'cmdline-tmp'
        Get-Zip 'https://dl.google.com/android/repository/commandlinetools-win-11076708_latest.zip' $tmp
        New-Item -ItemType Directory -Force (Join-Path $sdk 'cmdline-tools') | Out-Null
        Move-Item (Join-Path $tmp 'cmdline-tools') (Join-Path $sdk 'cmdline-tools\latest')
        Remove-Item -Recurse -Force $tmp
    }
    if (-not (Get-Command java -ErrorAction SilentlyContinue)) { throw 'Java introuvable : installe un JDK 17 ou plus.' }
    Write-Host '[SDK] installation de platforms;android-34 et build-tools;34.0.0'
    Write-Host '      Google va afficher les licences du SDK : lis-les et reponds y pour accepter.'
    & $mgr "--sdk_root=$sdk" 'platforms;android-34' 'build-tools;34.0.0'
    if ($LASTEXITCODE -ne 0) { throw 'sdkmanager a echoue.' }
    Write-Host '[SDK] pret. Compile le launcher avec : powershell -ExecutionPolicy Bypass -File launcher\build.ps1'
}

Write-Host ''
Write-Host 'OK. Lance maintenant : .\freetv.cmd'
