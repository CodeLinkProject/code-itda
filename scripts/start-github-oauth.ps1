[CmdletBinding()]
param([switch]$ConfigureOAuth)

$ErrorActionPreference = 'Stop'
try {
$projectRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
if ($env:DB_URL -and $env:DB_URL -notmatch '^jdbc:mysql://(localhost|127\.0\.0\.1):3306/code_itda(\?.*)?$') {
    throw 'This helper prepares only local code_itda on port 3306. Apply 006 manually for another DB URL.'
}
if ($ConfigureOAuth) {
    if ([string]::IsNullOrWhiteSpace($env:GITHUB_CLIENT_ID)) { $env:GITHUB_CLIENT_ID = Read-Host 'GitHub OAuth Client ID' }
    if ([string]::IsNullOrWhiteSpace($env:GITHUB_CLIENT_SECRET)) {
        $oauthSecret = Read-Host 'GitHub OAuth Client Secret (input is hidden)' -AsSecureString
        $env:GITHUB_CLIENT_SECRET = [System.Net.NetworkCredential]::new('', $oauthSecret).Password
        Remove-Variable oauthSecret
    }
    if ([string]::IsNullOrWhiteSpace($env:GITHUB_CLIENT_ID) -or [string]::IsNullOrWhiteSpace($env:GITHUB_CLIENT_SECRET)) { throw 'Both GitHub OAuth credentials are required.' }
}
if ([string]::IsNullOrEmpty($env:DB_PASSWORD)) {
    $databasePassword = Read-Host 'Local MySQL password (input is hidden)' -AsSecureString
    $env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', $databasePassword).Password
    Remove-Variable databasePassword
}
$databaseUser = if ($env:DB_USERNAME) { $env:DB_USERNAME } else { 'root' }
$mysqlCommand = Get-Command mysql.exe -ErrorAction SilentlyContinue
$mysqlPath = if ($mysqlCommand) { $mysqlCommand.Source } else { 'C:/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe' }
if (-not (Test-Path -LiteralPath $mysqlPath)) { throw 'mysql.exe not found. Apply database/006_github_identities.sql manually.' }
$previousMysqlPassword = $env:MYSQL_PWD
try {
    # The child receives the password via its process environment, never command arguments or files.
    $env:MYSQL_PWD = $env:DB_PASSWORD
    $arguments = @('--protocol=TCP','--host=127.0.0.1','--port=3306',"--user=$databaseUser",'--database=code_itda','--default-character-set=utf8mb4','--batch','--skip-column-names')
    $exists = & $mysqlPath @arguments '--execute' "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='code_itda' AND table_name='github_identities';"
    if ($LASTEXITCODE -ne 0) { throw 'Could not inspect the local database.' }
    if ([int]$exists -eq 0) {
        $schemaSql = Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $projectRoot 'database/006_github_identities.sql')
        & $mysqlPath @arguments '--execute' $schemaSql
        if ($LASTEXITCODE -ne 0) { throw 'GitHub identity schema creation failed.' }
        Write-Host 'Created github_identities. Existing member and learning tables were preserved.'
    } else { Write-Host 'github_identities already exists; no table was recreated.' }
    $audit = & $mysqlPath @arguments '--execute' "SELECT COUNT(*) AS identity_tables FROM information_schema.tables WHERE table_schema='code_itda' AND table_name='github_identities';"
    if ($LASTEXITCODE -ne 0) { throw 'GitHub schema verification failed.' }
    $columns = & $mysqlPath @arguments '--execute' "SELECT GROUP_CONCAT(column_name ORDER BY ordinal_position SEPARATOR ',') FROM information_schema.columns WHERE table_schema='code_itda' AND table_name='github_identities';"
    if ($LASTEXITCODE -ne 0 -or $columns -ne 'id,member_id,github_user_id,github_login,linked_at') { throw 'Existing GitHub schema differs from 006; review it manually.' }
    $selectionExists = & $mysqlPath @arguments '--execute' "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='code_itda' AND table_name='github_repository_selections';"
    if ($LASTEXITCODE -ne 0) { throw 'Could not inspect repository selection schema.' }
    if ([int]$selectionExists -eq 0) {
        $selectionSql = Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $projectRoot 'database/007_github_repository_selections.sql')
        & $mysqlPath @arguments '--execute' $selectionSql
        if ($LASTEXITCODE -ne 0) { throw 'Repository selection schema creation failed.' }
        Write-Host 'Created github_repository_selections. Existing data was preserved.'
    }
    $selectionColumns = & $mysqlPath @arguments '--execute' "SELECT GROUP_CONCAT(column_name ORDER BY ordinal_position SEPARATOR ',') FROM information_schema.columns WHERE table_schema='code_itda' AND table_name='github_repository_selections';"
    if ($LASTEXITCODE -ne 0 -or $selectionColumns -ne 'id,identity_id,github_repository_id,owner,name,selected_at') { throw 'Existing repository selection schema differs from 007; review it manually.' }
    $beforeMailSchema = & $mysqlPath @arguments '--execute' 'SELECT (SELECT COUNT(*) FROM members),(SELECT COUNT(*) FROM concepts),(SELECT COUNT(*) FROM concept_learning_records);'
    if ($LASTEXITCODE -ne 0) { throw 'Could not inspect existing records before mail schema preparation.' }
    $mailSql = Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $projectRoot 'database/008_account_mail.sql')
    & $mysqlPath @arguments '--execute' $mailSql
    if ($LASTEXITCODE -ne 0) { throw 'Account mail schema preparation failed.' }
    foreach ($mailTable in @('member_email_verifications','account_mail_tokens')) {
        $mailColumns = & $mysqlPath @arguments '--execute' "SELECT GROUP_CONCAT(column_name ORDER BY ordinal_position SEPARATOR ',') FROM information_schema.columns WHERE table_schema='code_itda' AND table_name='$mailTable';"
        $expectedColumns = if ($mailTable -eq 'member_email_verifications') { 'member_id,email,verified_at' } else { 'hash,member_id,purpose,email,credential_digest,expires_at,consumed' }
        if ($LASTEXITCODE -ne 0 -or $mailColumns -notin @($expectedColumns,('id,'+$expectedColumns))) { throw "Existing $mailTable differs from 008/010; review it manually." }
    }
    Write-Host 'Account email tables verified. Existing records were preserved.'
    $settingsSql = Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $projectRoot 'database/009_member_settings.sql')
    & $mysqlPath @arguments '--execute' $settingsSql
    if ($LASTEXITCODE -ne 0) { throw 'Member settings schema preparation failed.' }
    $settingsColumns = & $mysqlPath @arguments '--execute' "SELECT GROUP_CONCAT(column_name ORDER BY ordinal_position SEPARATOR ',') FROM information_schema.columns WHERE table_schema='code_itda' AND table_name='member_settings';"
    if ($LASTEXITCODE -ne 0 -or $settingsColumns -notin @('member_id,concept_filter,statistics_days','id,member_id,concept_filter,statistics_days')) { throw 'Existing member settings schema differs from 009/010; review it manually.' }
    & (Join-Path $PSScriptRoot 'align-primary-keys.ps1')
    $afterMailSchema = & $mysqlPath @arguments '--execute' 'SELECT (SELECT COUNT(*) FROM members),(SELECT COUNT(*) FROM concepts),(SELECT COUNT(*) FROM concept_learning_records);'
    if ($LASTEXITCODE -ne 0 -or $beforeMailSchema -ne $afterMailSchema) { throw 'Existing record counts changed during schema preparation; review before starting.' }
    $logDirectory = Join-Path $projectRoot 'logs'
    New-Item -ItemType Directory -Path $logDirectory -Force | Out-Null
    @(('identity_tables=' + $audit), 'repository_selection_schema=verified') | Set-Content -Encoding UTF8 -LiteralPath (Join-Path $logDirectory 'github-oauth-setup.result.txt')
} finally {
    if ($null -eq $previousMysqlPassword) { Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue } else { $env:MYSQL_PWD = $previousMysqlPassword }
    Remove-Variable previousMysqlPassword
}
if (-not $env:GITHUB_CLIENT_ID -or -not $env:GITHUB_CLIENT_SECRET) {
    Write-Host 'GitHub OAuth remains disabled until configured. See docs/github-oauth.md.'
}
& (Join-Path $PSScriptRoot 'start-backend.ps1')
} finally {
    Remove-Item Env:GITHUB_CLIENT_ID -ErrorAction SilentlyContinue
    Remove-Item Env:GITHUB_CLIENT_SECRET -ErrorAction SilentlyContinue
    Remove-Item Env:DB_PASSWORD -ErrorAction SilentlyContinue
}
