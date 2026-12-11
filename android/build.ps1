# Builds Birl's Android app (a Trusted Web Activity of https://usebirl.co.uk), signed with the
# upload key: app-release-bundle.aab for Google Play and app-release-signed.apk to try on a phone.
# See README.md. Needs JDK 17 and the Android SDK, set in ~/.bubblewrap/config.json, and the
# upload key, which is never in this repository:
#   ~/.birl/android/birl-upload.jks          the key store (alias "upload")
#   ~/.birl/android/upload-key-pass.dpapi    its password, encrypted to this Windows account
param([string]$KeyDir = "$env:USERPROFILE\.birl\android")
$ErrorActionPreference = 'Stop'

$store = Join-Path $KeyDir 'birl-upload.jks'
$passFile = Join-Path $KeyDir 'upload-key-pass.dpapi'
if (-not (Test-Path $store) -or -not (Test-Path $passFile)) {
    throw "No upload key in $KeyDir (see README.md)"
}

# "bubblewrap update" writes Bubblewrap's own build.gradle back, with jcenter and an open Google
# Maven; this repository resolves from Maven Central and Google's Maven for its groups only.
if (Select-String -Path (Join-Path $PSScriptRoot 'build.gradle') -Pattern 'jcenter\(\)|google\(\)' -Quiet) {
    throw 'build.gradle has jcenter() or an open google(): put back the repositories (README.md, "Build")'
}

$secure = Get-Content $passFile | ConvertTo-SecureString
$bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
try {
    # Bubblewrap reads the passwords from these, so they're never typed or shown.
    $env:BUBBLEWRAP_KEYSTORE_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr)
    $env:BUBBLEWRAP_KEY_PASSWORD = $env:BUBBLEWRAP_KEYSTORE_PASSWORD
    # Bubblewrap runs "gradlew.bat" from this folder, which cmd won't find with this set.
    Remove-Item Env:NoDefaultCurrentDirectoryInExePath -ErrorAction SilentlyContinue
    Push-Location $PSScriptRoot
    try {
        # npm writes warnings to stderr, which PowerShell 5.1 would take as a failure under Stop.
        $ErrorActionPreference = 'Continue'
        npx --yes @bubblewrap/cli@1.28.1 build --skipPwaValidation --signingKeyPath $store --signingKeyAlias upload
        if ($LASTEXITCODE -ne 0) { throw "Bubblewrap build failed ($LASTEXITCODE)" }
    } finally {
        Pop-Location
    }
} finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
    Remove-Item Env:BUBBLEWRAP_KEYSTORE_PASSWORD, Env:BUBBLEWRAP_KEY_PASSWORD -ErrorAction SilentlyContinue
}
