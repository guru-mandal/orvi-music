# Generates a private Android release keystore and keystore.properties (both git-ignored).
# Usage: .\scripts\create-release-keystore.ps1

param(
    [string]$KeystorePath = "orvi-release.jks",
    [string]$Alias = "orvi",
    [string]$StorePassword = "",
    [string]$KeyPassword = ""
)

$ErrorActionPreference = "Stop"

if (-not $StorePassword) {
    $StorePassword = -join ((48..57) + (65..90) + (97..122) | Get-Random -Count 18 | ForEach-Object { [char]$_ })
}
if (-not $KeyPassword) {
    $KeyPassword = $StorePassword
}

if (Test-Path $KeystorePath) {
    Write-Host "Keystore already exists at $KeystorePath" -ForegroundColor Yellow
} else {
    keytool -genkeypair `
        -v `
        -keystore $KeystorePath `
        -alias $Alias `
        -keyalg RSA `
        -keysize 2048 `
        -validity 10000 `
        -storepass $StorePassword `
        -keypass $KeyPassword `
        -dname "CN=Orvi Open Source, OU=Mobile, O=Orvi, L=India, S=India, C=IN"
}

@"
storeFile=$KeystorePath
storePassword=$StorePassword
keyAlias=$Alias
keyPassword=$KeyPassword
"@ | Set-Content -Path "keystore.properties" -Encoding ASCII

$b64 = [Convert]::ToBase64String([IO.File]::ReadAllBytes((Resolve-Path $KeystorePath)))
Write-Host ""
Write-Host "Done! Created '$KeystorePath' and 'keystore.properties' (both git-ignored)." -ForegroundColor Green
Write-Host "For GitHub Actions Secrets (Repo Settings -> Secrets and variables -> Actions):" -ForegroundColor Cyan
Write-Host "  KEY_ALIAS      = $Alias"
Write-Host "  STORE_PASSWORD = $StorePassword"
Write-Host "  KEY_PASSWORD   = $KeyPassword"
Write-Host "  KEYSTORE_BASE64 length = $($b64.Length) chars (copy from orvi-keystore.b64.txt if generated)"
$b64 | Set-Content -Path "orvi-keystore.b64.txt" -Encoding ASCII
Write-Host "Saved base64 string to 'orvi-keystore.b64.txt' (delete after pasting into GitHub Secrets!)." -ForegroundColor Yellow
