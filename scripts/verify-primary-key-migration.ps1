[CmdletBinding()]
param()
$ErrorActionPreference='Stop'
$projectRoot=[System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$mysqlCommand=Get-Command mysql.exe -ErrorAction SilentlyContinue
$mysqlPath=if($mysqlCommand){$mysqlCommand.Source}else{'C:/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe'}
if(-not(Test-Path -LiteralPath $mysqlPath)){throw 'mysql.exe is required.'}
if(-not $env:DB_PASSWORD){
    $password=Read-Host 'Local MySQL password for isolated migration checks (input is hidden)' -AsSecureString
    $env:DB_PASSWORD=[System.Net.NetworkCredential]::new('',$password).Password
    Remove-Variable password
    $clearPassword=$true
}
$previousMysqlPassword=$env:MYSQL_PWD
$scratchDatabase='code_itda_verify_'+[Guid]::NewGuid().ToString('N')
if($scratchDatabase -notmatch '^code_itda_verify_[a-f0-9]{32}$'){throw 'Invalid scratch database name.'}
$created=$false
try {
    $env:MYSQL_PWD=$env:DB_PASSWORD
    $databaseUser=if($env:DB_USERNAME){$env:DB_USERNAME}else{'root'}
    $mysqlArguments=@('--protocol=TCP','--host=127.0.0.1','--port=3306',"--user=$databaseUser",'--default-character-set=utf8mb4','--batch','--skip-column-names')
    $exists=& $mysqlPath @mysqlArguments '--execute' "SELECT COUNT(*) FROM information_schema.schemata WHERE schema_name='$scratchDatabase';"
    if($LASTEXITCODE -ne 0 -or [int]$exists -ne 0){throw 'Scratch name must not refer to an existing database.'}
    & $mysqlPath @mysqlArguments '--execute' "CREATE DATABASE $scratchDatabase DEFAULT CHARACTER SET utf8mb4;"
    if($LASTEXITCODE -ne 0){throw 'Scratch database could not be created.'}
    $created=$true
    function Invoke-FixtureSql([string]$Sql){
        $output=& $mysqlPath @mysqlArguments "--database=$scratchDatabase" '--execute' $Sql
        if($LASTEXITCODE -ne 0){throw 'Isolated primary-key migration SQL failed.'}
        return $output
    }
    foreach($file in @('001_member_auth.sql','002_auth_sessions.sql','008_account_mail.sql','009_member_settings.sql')){
        $null=Invoke-FixtureSql (Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $projectRoot ('database/'+$file)))
    }
    $null=Invoke-FixtureSql @'
INSERT INTO members(id,email,password_hash,nickname,created_at) VALUES(7,'migration-fixture@example.invalid','fixture-not-a-real-password-hash','fixture','2026-01-01 01:02:03.123456');
INSERT INTO auth_sessions(id,member_id,current_hash,expires_at,revoked_at) VALUES
 ('00000000-0000-4000-8000-000000000001',7,SHA2('current',256),'2030-01-01 01:02:03.123456',NULL),
 ('00000000-0000-4000-8000-000000000002',7,SHA2('revoked',256),'2030-01-02 01:02:03.123456','2026-01-01 01:02:03.123456');
INSERT INTO refresh_tokens(token_hash,session_id) VALUES
 (SHA2('old',256),'00000000-0000-4000-8000-000000000001'),
 (SHA2('current',256),'00000000-0000-4000-8000-000000000001'),
 (SHA2('revoked',256),'00000000-0000-4000-8000-000000000002');
INSERT INTO member_email_verifications(member_id,email,verified_at) VALUES(7,'migration-fixture@example.invalid','2026-01-01 01:02:03.123456');
INSERT INTO member_settings(member_id,concept_filter,statistics_days) VALUES(7,'remaining',365);
INSERT INTO account_mail_tokens(hash,member_id,purpose,email,credential_digest,expires_at,consumed) VALUES
 (SHA2('mail-one',256),7,'VERIFY_EMAIL','migration-fixture@example.invalid',SHA2('fixture',256),'2030-01-01 00:00:00',false),
 (SHA2('mail-two',256),7,'RESET_PASSWORD','migration-fixture@example.invalid',SHA2('fixture',256),'2030-01-01 00:00:00',true);
'@
    function Get-FixtureSnapshot([bool]$Aligned){
        $sessionKey=if($Aligned){'session_key'}else{'id'}
        $refreshSource=if($Aligned){'SELECT token_hash,s.session_key AS session_reference FROM refresh_tokens t JOIN auth_sessions s ON s.id=t.session_id'}else{'SELECT token_hash,session_id AS session_reference FROM refresh_tokens'}
        return Invoke-FixtureSql @"
SET SESSION group_concat_max_len=65536;
SELECT GROUP_CONCAT(CONCAT_WS('|',id,email,password_hash,nickname,created_at) ORDER BY id) FROM members;
SELECT GROUP_CONCAT(CONCAT_WS('|',$sessionKey,member_id,current_hash,expires_at,COALESCE(revoked_at,'-')) ORDER BY $sessionKey) FROM auth_sessions;
SELECT GROUP_CONCAT(CONCAT_WS('|',token_hash,session_reference) ORDER BY token_hash) FROM ($refreshSource) tokens;
SELECT GROUP_CONCAT(CONCAT_WS('|',member_id,email,verified_at) ORDER BY member_id) FROM member_email_verifications;
SELECT GROUP_CONCAT(CONCAT_WS('|',hash,member_id,purpose,email,credential_digest,expires_at,consumed) ORDER BY hash) FROM account_mail_tokens;
SELECT GROUP_CONCAT(CONCAT_WS('|',member_id,concept_filter,statistics_days) ORDER BY member_id) FROM member_settings;
"@
    }
    $before=Get-FixtureSnapshot $false
    $migration=Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $projectRoot 'database/010_primary_key_alignment.sql')
    $null=Invoke-FixtureSql $migration
    $after=Get-FixtureSnapshot $true
    if(($before -join "`n") -cne ($after -join "`n")){throw 'Existing fixture values or refresh-session links changed.'}
    $generated=Invoke-FixtureSql "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND column_name='id' AND data_type='bigint' AND column_key='PRI' AND extra LIKE '%auto_increment%';"
    if([int]$generated -ne 6){throw 'Expected six numeric generated keys in fixture.'}
    $idsBefore=Invoke-FixtureSql 'SELECT id FROM auth_sessions ORDER BY id; SELECT id FROM refresh_tokens ORDER BY id; SELECT id FROM account_mail_tokens ORDER BY id; SELECT id FROM member_email_verifications; SELECT id FROM member_settings;'
    $null=Invoke-FixtureSql $migration
    $idsAfter=Invoke-FixtureSql 'SELECT id FROM auth_sessions ORDER BY id; SELECT id FROM refresh_tokens ORDER BY id; SELECT id FROM account_mail_tokens ORDER BY id; SELECT id FROM member_email_verifications; SELECT id FROM member_settings;'
    if(($idsBefore -join ',') -ne ($idsAfter -join ',')){throw 'Repeated migration changed generated identifiers.'}
    $null=Invoke-FixtureSql "INSERT INTO auth_sessions(session_key,member_id,current_hash,expires_at) VALUES('00000000-0000-4000-8000-000000000003',7,SHA2('new',256),'2030-01-01'); INSERT INTO refresh_tokens(token_hash,session_id) SELECT SHA2('new',256),id FROM auth_sessions WHERE session_key='00000000-0000-4000-8000-000000000003';"
    $newLinks=Invoke-FixtureSql 'SELECT COUNT(*) FROM refresh_tokens t JOIN auth_sessions s ON s.id=t.session_id;'
    if([int]$newLinks -ne 4){throw 'New generated rows did not retain their FK link.'}
    $result='primary_key_migration_fixture=passed; existing_values_preserved=true; rerun_stable=true; generated_keys=true'
    $logDirectory=Join-Path $projectRoot 'logs'
    New-Item -ItemType Directory -Path $logDirectory -Force | Out-Null
    $result | Set-Content -Encoding UTF8 -LiteralPath (Join-Path $logDirectory 'primary-key-fixture.result.txt')
    Write-Output $result
} finally {
    if($created -and $scratchDatabase -match '^code_itda_verify_[a-f0-9]{32}$'){
        & $mysqlPath @mysqlArguments '--execute' "DROP DATABASE $scratchDatabase;"
        if($LASTEXITCODE -ne 0){Write-Warning 'Isolated migration database cleanup needs review.'}
    }
    if($null -eq $previousMysqlPassword){Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue}else{$env:MYSQL_PWD=$previousMysqlPassword}
    if($clearPassword){Remove-Item Env:DB_PASSWORD -ErrorAction SilentlyContinue}
}
