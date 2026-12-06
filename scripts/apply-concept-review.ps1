[CmdletBinding()]
param(
    [string]$DatabaseServer = '127.0.0.1',
    [int]$DatabasePort = 3306,
    [string]$DatabaseName = 'code_itda',
    [string]$DatabaseUser = 'root'
)

$ErrorActionPreference = 'Stop'
$projectRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$mysqlCommand = Get-Command mysql.exe -ErrorAction SilentlyContinue
$mysqlPath = if ($mysqlCommand) { $mysqlCommand.Source } else { 'C:/Program Files/MySQL/MySQL Server 8.0/bin/mysql.exe' }
if (-not (Test-Path -LiteralPath $mysqlPath)) { throw 'MySQL client not found. Add mysql.exe to PATH.' }

$patchPath = Join-Path $projectRoot 'database/005_concept_content_review.sql'
$patchSql = (Get-Content -Raw -Encoding UTF8 -LiteralPath $patchPath).Replace("`r`n", "`n")
$countsSql = "SELECT (SELECT COUNT(*) FROM concepts) AS concepts, (SELECT COUNT(*) FROM concept_learning_records) AS completion_records;"
$auditSql = @"
SELECT concept_code, SHA2(content,256) AS content_sha256,
       SHA2(example,256) AS example_sha256, SHA2(dialect_note,256) AS dialect_note_sha256
FROM concepts
WHERE concept_code IN ('DB-01-02-01','DB-02-01-04','DB-02-01-05','DB-02-02-01',
                       'DB-02-02-04','DB-02-02-05','DB-02-03-02','DB-02-03-03')
ORDER BY concept_code;
"@
$sql = "SET NAMES utf8mb4; $countsSql START TRANSACTION;`n" +
    $patchSql.Replace(";`n", "; SELECT ROW_COUNT() AS updated_rows;`n") +
    "`n$countsSql $auditSql COMMIT;"

Write-Host 'Update the 8 reviewed concepts only when their changed fields still match the original draft.'
Write-Host 'Concept IDs, learning records and custom content edits are preserved.'
Write-Host 'Enter the local MySQL password at the prompt. It is not stored.'
$auditOutput = & $mysqlPath '--protocol=TCP' "--host=$DatabaseServer" "--port=$DatabasePort" `
    "--user=$DatabaseUser" "--database=$DatabaseName" '--default-character-set=utf8mb4' `
    '--batch' '--raw' '-p' '--execute' $sql
if ($LASTEXITCODE -ne 0) { throw 'Content update failed. The connection closes without committing an incomplete transaction.' }
$logDirectory = Join-Path $projectRoot 'logs'
New-Item -ItemType Directory -Path $logDirectory -Force | Out-Null
$auditOutput | Set-Content -LiteralPath (Join-Path $logDirectory 'concept-content-review.result.txt') -Encoding UTF8
$auditOutput | ForEach-Object { Write-Host $_ }
Write-Host 'Content update completed. Refresh the concept learning page.'
