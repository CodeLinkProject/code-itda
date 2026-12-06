$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath (Join-Path $PSScriptRoot '../backend')

if ([string]::IsNullOrEmpty($env:DB_PASSWORD)) {
    $databasePassword = Read-Host 'Local MySQL password (input is hidden)' -AsSecureString
    $env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', $databasePassword).Password
    Remove-Variable databasePassword
}
if ([string]::IsNullOrEmpty($env:JWT_SECRET)) {
    $randomBytes = New-Object byte[] 32
    $randomGenerator = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $randomGenerator.GetBytes($randomBytes)
        $env:JWT_SECRET = [Convert]::ToBase64String($randomBytes)
    } finally {
        $randomGenerator.Dispose()
        [Array]::Clear($randomBytes, 0, $randomBytes.Length)
    }
    Remove-Variable randomBytes, randomGenerator
}

Write-Host 'Starting CodeItda backend at http://127.0.0.1:8080'
try {
    & .\gradlew.bat bootRun
} finally {
    Remove-Item Env:DB_PASSWORD -ErrorAction SilentlyContinue
    Remove-Item Env:JWT_SECRET -ErrorAction SilentlyContinue
}
