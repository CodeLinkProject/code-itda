[CmdletBinding()]
param([int]$ExpectedBackendPid, [string]$ClientId)
$ErrorActionPreference='Stop'
try {
    Write-Host 'GitHub OAuth App: Homepage http://127.0.0.1:5173'
    Write-Host 'Callback http://127.0.0.1:5173/api/v1/auth/github/callback'
    Write-Host 'Credentials remain in process memory. Nothing is written to configuration files.'
    Write-Host 'Client ID comes from GitHub Settings > Developer settings > OAuth Apps > your App. It is NOT your GitHub username.'
    Write-Host 'Client Secret comes from Generate a new client secret on that App. It is NOT your GitHub password.'
    if($ClientId){$env:GITHUB_CLIENT_ID=$ClientId.Trim()}
    if(-not $env:GITHUB_CLIENT_ID){$env:GITHUB_CLIENT_ID=Read-Host 'GitHub OAuth App Client ID'}
    if(-not $env:GITHUB_CLIENT_SECRET){
        $secret=Read-Host 'GitHub OAuth App Client Secret (input is hidden)' -AsSecureString
        $env:GITHUB_CLIENT_SECRET=[System.Net.NetworkCredential]::new('',$secret).Password
        Remove-Variable secret
    }
    # Check the entered pair directly before restarting the backend or asking for DB credentials.
    # A random, nonexistent code can never authorize a user or return a usable token.
    $env:GITHUB_CLIENT_ID=$env:GITHUB_CLIENT_ID.Trim()
    while($true){
        $env:GITHUB_CLIENT_SECRET=$env:GITHUB_CLIENT_SECRET.Trim()
        if([string]::IsNullOrWhiteSpace($env:GITHUB_CLIENT_SECRET)){throw 'Client Secret was empty.'}
        try {
            $probe=Invoke-RestMethod -Method Post -Uri 'https://github.com/login/oauth/access_token' -TimeoutSec 15 -Headers @{Accept='application/json'} -Body @{
                client_id=$env:GITHUB_CLIENT_ID
                client_secret=$env:GITHUB_CLIENT_SECRET
                code=('codeitda-invalid-probe-'+[Guid]::NewGuid().ToString('N'))
            }
        } catch { throw 'Direct GitHub credential check could not complete. No credential details were logged.' }
        if($probe.error -eq 'bad_verification_code'){
            Write-Host 'Direct GitHub check: no client credential error; fresh browser authorization is still required.'
            Remove-Variable probe
            break
        }
        if($probe.error -ne 'incorrect_client_credentials'){
            Remove-Variable probe
            throw 'Direct GitHub credential check returned an unexpected result. No response details were logged.'
        }
        Remove-Variable probe
        Write-Host 'GitHub directly rejected this Client ID / Secret pair. The running backend has not been stopped.'
        Write-Host 'Use the full secret value, not its label, masked dots, or GitHub password. Ctrl+C cancels.'
        $secret=Read-Host 'Paste the complete Client Secret again (input is hidden)' -AsSecureString
        $env:GITHUB_CLIENT_SECRET=[System.Net.NetworkCredential]::new('',$secret).Password
        Remove-Variable secret
    }
    if(-not $env:DB_PASSWORD){
        $databasePassword=Read-Host 'Local MySQL password (input is hidden)' -AsSecureString
        $env:DB_PASSWORD=[System.Net.NetworkCredential]::new('',$databasePassword).Password
        Remove-Variable databasePassword
    }
    if([string]::IsNullOrWhiteSpace($env:GITHUB_CLIENT_ID) -or [string]::IsNullOrWhiteSpace($env:GITHUB_CLIENT_SECRET) -or [string]::IsNullOrEmpty($env:DB_PASSWORD)){throw 'Required local credentials were not provided.'}
    $projectRoot=[System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
    $env:GITHUB_OAUTH_DIAGNOSTICS_FILE=Join-Path $projectRoot 'logs/github-oauth-diagnostics.result.json'
    if($ExpectedBackendPid){
        $backendProcess=Get-Process -Id $ExpectedBackendPid -ErrorAction Stop
        if([System.IO.Path]::GetFileName($backendProcess.Path) -ne 'java.exe'){throw 'Unexpected executable; not stopping.'}
        if(-not(netstat -ano -p tcp | Select-String (':8080\s+.*LISTENING\s+'+$ExpectedBackendPid+'$'))){throw 'Backend listener changed; not stopping.'}
        Stop-Process -Id $ExpectedBackendPid
    }
    & (Join-Path $PSScriptRoot 'start-account-mail.ps1')
} finally {
    foreach($variable in @('GITHUB_CLIENT_ID','GITHUB_CLIENT_SECRET','DB_PASSWORD','GITHUB_OAUTH_DIAGNOSTICS_FILE')){Remove-Item -LiteralPath "Env:$variable" -ErrorAction SilentlyContinue}
}
