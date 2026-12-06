[CmdletBinding()]
param()
$ErrorActionPreference='Stop'
$projectRoot=[System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$mysqlCommand=Get-Command mysql.exe -ErrorAction SilentlyContinue
$mysqlPath=if($mysqlCommand){$mysqlCommand.Source}else{'C:/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe'}
if(-not(Test-Path -LiteralPath $mysqlPath)){throw 'mysql.exe is required.'}
if(-not $env:DB_PASSWORD){
    $password=Read-Host 'Local MySQL password for isolated SQL checks (input is hidden)' -AsSecureString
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
    $fixture=Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $projectRoot 'database/verification/mysql-content-check.sql')
    $result=& $mysqlPath @mysqlArguments "--database=$scratchDatabase" '--execute' $fixture
    if($LASTEXITCODE -ne 0){throw 'SQL content checks failed; no service database was modified.'}
    $result | Write-Output
    $logDirectory=Join-Path $projectRoot 'logs'
    New-Item -ItemType Directory -Path $logDirectory -Force | Out-Null
    $result | Set-Content -Encoding UTF8 -LiteralPath (Join-Path $logDirectory 'content-check.result.txt')
} finally {
    # Delete only the random database that THIS invocation created; never the service database.
    if($created -and $scratchDatabase -match '^code_itda_verify_[a-f0-9]{32}$'){
        & $mysqlPath @mysqlArguments '--execute' "DROP DATABASE $scratchDatabase;"
        if($LASTEXITCODE -ne 0){Write-Warning 'The scratch database could not be removed; inspect the isolated verification database.'}
    }
    if($null -eq $previousMysqlPassword){Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue}else{$env:MYSQL_PWD=$previousMysqlPassword}
    if($clearPassword){Remove-Item Env:DB_PASSWORD -ErrorAction SilentlyContinue}
}
