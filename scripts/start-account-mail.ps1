[CmdletBinding()]
param([switch]$ConfigureSmtp, [switch]$ConfigureOAuth, [switch]$VerifyContent, [switch]$VerifyLocal)

$ErrorActionPreference = 'Stop'
try {
    if ($VerifyLocal -and $ConfigureSmtp) { throw 'VerifyLocal uses only local mail mode; do not combine it with ConfigureSmtp.' }
    if (($VerifyContent -or $VerifyLocal) -and -not $env:DB_PASSWORD) {
        $databasePassword = Read-Host 'Local MySQL password (input is hidden)' -AsSecureString
        $env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', $databasePassword).Password
        Remove-Variable databasePassword
    }
    if ($VerifyContent) { & (Join-Path $PSScriptRoot 'verify-content.ps1') }
    if ($ConfigureSmtp) {
        $env:MAIL_MODE = 'smtp'
        $env:MAIL_LOCAL_PREVIEW = 'false'
        if (-not $env:SMTP_HOST) { $env:SMTP_HOST = Read-Host 'SMTP host' }
        if (-not $env:SMTP_PORT) { $env:SMTP_PORT = '587' }
        if (-not $env:SMTP_USERNAME) { $env:SMTP_USERNAME = Read-Host 'SMTP username' }
        if (-not $env:SMTP_FROM) { $env:SMTP_FROM = Read-Host 'SMTP from email' }
        if (-not $env:SMTP_PASSWORD) {
            $mailPassword = Read-Host 'SMTP password (input is hidden)' -AsSecureString
            $env:SMTP_PASSWORD = [System.Net.NetworkCredential]::new('', $mailPassword).Password
            Remove-Variable mailPassword
        }
        if (-not $env:SMTP_HOST -or -not $env:SMTP_FROM -or -not $env:SMTP_USERNAME -or -not $env:SMTP_PASSWORD) { throw 'SMTP host, from, username and password are required.' }
        Write-Host 'SMTP mode configured. Messages are sent only when a user requests a link.'
    } else {
        $env:MAIL_MODE = 'local'
        $env:MAIL_LOCAL_PREVIEW = 'true'
        Write-Host 'Local development mail mode: no external email is sent.'
        Write-Host 'Open the LOCAL DEVELOPMENT MAIL INBOX URL shown after backend startup.'
    }
    if ($VerifyLocal) {
        if (-not $env:MAIL_LOCAL_ACCESS_KEY) {
            $keyBytes=New-Object byte[] 32
            $generator=[System.Security.Cryptography.RandomNumberGenerator]::Create()
            try { $generator.GetBytes($keyBytes); $env:MAIL_LOCAL_ACCESS_KEY=[Convert]::ToBase64String($keyBytes).Replace('+','-').Replace('/','_').TrimEnd('=') }
            finally { $generator.Dispose(); [Array]::Clear($keyBytes,0,$keyBytes.Length) }
        }
        $projectRoot=[System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
        $null=New-Item -ItemType Directory -Force -Path (Join-Path $projectRoot 'logs')
        $resultFile=Join-Path $projectRoot 'logs/account-mail-smoke.result.txt'
        'local_mail_smoke=pending' | Set-Content -Encoding UTF8 -LiteralPath $resultFile
        $verificationJob=Start-Job -ArgumentList $projectRoot,$env:MAIL_LOCAL_ACCESS_KEY,$resultFile -ScriptBlock {
            param($root,$key,$result)
            try { & (Join-Path $root 'scripts/verify-account-mail.ps1') -InboxKey $key -WaitSeconds 300 | Set-Content -Encoding UTF8 -LiteralPath $result }
            catch { ('local_mail_smoke=failed; '+$_.Exception.Message) | Set-Content -Encoding UTF8 -LiteralPath $result }
        }
        Write-Host 'A reserved local test account will verify mail links after startup. Result: logs/account-mail-smoke.result.txt'
    }
    & (Join-Path $PSScriptRoot 'start-github-oauth.ps1') -ConfigureOAuth:$ConfigureOAuth
} finally {
    foreach ($variable in @('MAIL_MODE','MAIL_LOCAL_PREVIEW','MAIL_LOCAL_ACCESS_KEY','SMTP_HOST','SMTP_PORT','SMTP_USERNAME','SMTP_FROM','SMTP_PASSWORD')) {
        Remove-Item -LiteralPath "Env:$variable" -ErrorAction SilentlyContinue
    }
}
