[CmdletBinding()]
param()
$ErrorActionPreference='Stop'
$projectRoot=[System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
if(-not $env:DB_PASSWORD){throw 'Run through start-account-mail/start-github-oauth or provide DB_PASSWORD securely.'}
if($env:DB_URL -and $env:DB_URL -notmatch '^jdbc:mysql://(localhost|127\.0\.0\.1):3306/code_itda(\?.*)?$'){throw 'This helper is limited to local code_itda.'}
$mysqlCommand=Get-Command mysql.exe -ErrorAction SilentlyContinue
$mysqlPath=if($mysqlCommand){$mysqlCommand.Source}else{'C:/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe'}
$dumpPath=Join-Path (Split-Path $mysqlPath) 'mysqldump.exe'
$previousMysqlPassword=$env:MYSQL_PWD
try {
    $env:MYSQL_PWD=$env:DB_PASSWORD
    $databaseUser=if($env:DB_USERNAME){$env:DB_USERNAME}else{'root'}
    $mysqlArguments=@('--protocol=TCP','--host=127.0.0.1','--port=3306',"--user=$databaseUser",'--database=code_itda','--default-character-set=utf8mb4','--batch','--skip-column-names')
    function Invoke-AlignmentSql([string]$Sql){
        $output=& $mysqlPath @mysqlArguments '--execute' $Sql
        if($LASTEXITCODE -ne 0){throw 'Primary-key alignment SQL failed. Keep the backup and review before restarting.'}
        return $output
    }
    $numeric=Invoke-AlignmentSql "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name IN ('auth_sessions','refresh_tokens','account_mail_tokens','member_email_verifications','member_settings') AND column_name='id' AND data_type='bigint' AND column_key='PRI' AND extra LIKE '%auto_increment%';"
    if([int]$numeric -ne 5){
        if(netstat -ano -p tcp | Select-String ':8080\s+.*LISTENING'){throw 'Stop the backend before primary-key alignment.'}
        if(-not(Test-Path -LiteralPath $dumpPath)){throw 'mysqldump.exe is required before migration.'}
        & (Join-Path $PSScriptRoot 'verify-primary-key-migration.ps1')
        $backupDirectory=Join-Path $projectRoot 'logs/backups'
        New-Item -ItemType Directory -Path $backupDirectory -Force | Out-Null
        $backupFile=Join-Path $backupDirectory ('before-010-'+(Get-Date).ToUniversalTime().ToString('yyyyMMdd-HHmmss')+'-'+[Guid]::NewGuid().ToString('N').Substring(0,8)+'.sql')
        & $dumpPath '--protocol=TCP' '--host=127.0.0.1' '--port=3306' "--user=$databaseUser" '--single-transaction' '--no-tablespaces' '--default-character-set=utf8mb4' "--result-file=$backupFile" 'code_itda'
        if($LASTEXITCODE -ne 0 -or -not(Test-Path -LiteralPath $backupFile) -or (Get-Item -LiteralPath $backupFile).Length -eq 0){throw 'Database backup failed; no migration was applied.'}
        $untouched='CHECKSUM TABLE members,subjects,subject_areas,subject_units,concepts,concept_learning_records,github_identities,github_repository_selections;'
        $before=Invoke-AlignmentSql $untouched
        function Get-AccountSnapshot {
            $hasKey=[int](Invoke-AlignmentSql "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='auth_sessions' AND column_name='session_key';")
            $keyColumn=if($hasKey){'session_key'}else{'id'}
            $reference=if($hasKey){"COALESCE((SELECT s.session_key FROM auth_sessions s WHERE CAST(s.id AS CHAR)=CAST(t.session_id AS CHAR)),CAST(t.session_id AS CHAR))"}else{'t.session_id'}
            return Invoke-AlignmentSql @"
SELECT COUNT(*),COALESCE(BIT_XOR(CRC32(CONCAT_WS('|',$keyColumn,member_id,current_hash,expires_at,COALESCE(revoked_at,'-')))),0) FROM auth_sessions;
SELECT COUNT(*),COALESCE(BIT_XOR(CRC32(CONCAT_WS('|',t.token_hash,$reference))),0) FROM refresh_tokens t;
SELECT COUNT(*),COALESCE(BIT_XOR(CRC32(CONCAT_WS('|',member_id,email,verified_at))),0) FROM member_email_verifications;
SELECT COUNT(*),COALESCE(BIT_XOR(CRC32(CONCAT_WS('|',hash,member_id,purpose,email,credential_digest,expires_at,consumed))),0) FROM account_mail_tokens;
SELECT COUNT(*),COALESCE(BIT_XOR(CRC32(CONCAT_WS('|',member_id,concept_filter,statistics_days))),0) FROM member_settings;
"@
        }
        $accountBefore=Get-AccountSnapshot
        $migration=Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $projectRoot 'database/010_primary_key_alignment.sql')
        $null=Invoke-AlignmentSql $migration
        $accountAfter=Get-AccountSnapshot
        $after=Invoke-AlignmentSql $untouched
        if(($before -join "`n") -cne ($after -join "`n") -or ($accountBefore -join "`n") -cne ($accountAfter -join "`n")){throw 'Data preservation check differs; retain backup and review before starting.'}
        $backupHash=(Get-FileHash -LiteralPath $backupFile -Algorithm SHA256).Hash.ToLowerInvariant()
        @('primary_key_alignment=passed','unchanged_domain_checksums=true','account_values_and_links_preserved=true',('database_backup='+$backupFile),('backup_sha256='+$backupHash)) |
            Set-Content -Encoding UTF8 -LiteralPath (Join-Path $projectRoot 'logs/primary-key-alignment.result.txt')
    }
    $allNumeric=Invoke-AlignmentSql "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name IN ('members','subjects','subject_areas','subject_units','concepts','concept_learning_records','auth_sessions','refresh_tokens','github_identities','github_repository_selections','account_mail_tokens','member_email_verifications','member_settings') AND column_name='id' AND data_type='bigint' AND column_key='PRI' AND extra LIKE '%auto_increment%';"
    if([int]$allNumeric -ne 13){throw 'Expected all 13 A tables to have BIGINT AUTO_INCREMENT keys.'}
    Write-Output 'primary_key_schema=verified; numeric_generated_tables=13'
} finally {
    if($null -eq $previousMysqlPassword){Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue}else{$env:MYSQL_PWD=$previousMysqlPassword}
}
