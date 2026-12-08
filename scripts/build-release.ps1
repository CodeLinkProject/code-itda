[CmdletBinding()]
param([switch]$SkipChecks)
$ErrorActionPreference='Stop'
$projectRoot=[System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
Push-Location (Join-Path $projectRoot 'backend')
try {
    if(-not $SkipChecks){ & .\gradlew.bat test; if($LASTEXITCODE -ne 0){throw 'Backend tests failed.'} }
    & .\gradlew.bat bootJar
    if($LASTEXITCODE -ne 0){throw 'Backend packaging failed.'}
} finally { Pop-Location }
Push-Location (Join-Path $projectRoot 'frontend')
try {
    if(-not $SkipChecks){ & npm.cmd run lint; if($LASTEXITCODE -ne 0){throw 'Frontend lint failed.'} }
    & npm.cmd run build
    if($LASTEXITCODE -ne 0){throw 'Frontend build failed.'}
    if(-not $SkipChecks){ & npm.cmd run test:pwa; if($LASTEXITCODE -ne 0){throw 'PWA tests failed.'} }
} finally { Pop-Location }
$releaseId=(Get-Date).ToUniversalTime().ToString('yyyyMMdd-HHmmss')+'-'+[Guid]::NewGuid().ToString('N').Substring(0,8)
$releaseDirectory=Join-Path $projectRoot ('artifacts/release-'+$releaseId)
if(Test-Path -LiteralPath $releaseDirectory){throw 'Release destination must be new.'}
New-Item -ItemType Directory -Path $releaseDirectory | Out-Null
$frontendTarget=Join-Path $releaseDirectory 'frontend'
New-Item -ItemType Directory -Path $frontendTarget | Out-Null
Get-ChildItem -LiteralPath (Join-Path $projectRoot 'frontend/dist') | Copy-Item -Destination $frontendTarget -Recurse
$jar=Get-ChildItem -LiteralPath (Join-Path $projectRoot 'backend/build/libs') -Filter '*.jar' | Where-Object Name -NotLike '*-plain.jar'
if(@($jar).Count -ne 1){throw 'Expected exactly one executable backend jar.'}
Copy-Item -LiteralPath $jar.FullName -Destination (Join-Path $releaseDirectory 'backend.jar')
$releaseFiles=@(
    'database/001_member_auth.sql', 'database/002_auth_sessions.sql',
    'database/003_concept_schema.sql', 'database/004_concept_seed.sql',
    'database/005_concept_content_review.sql', 'database/006_github_identities.sql',
    'database/007_github_repository_selections.sql', 'database/008_account_mail.sql',
    'database/009_member_settings.sql', 'database/010_primary_key_alignment.sql',
    'database/learning/001-schema.sql', 'database/learning/002-db-questions.sql',
    'database/learning/integration-check.sql', 'database/mycode.sql',
    'deployment/environment.example', 'deployment/nginx.conf.example',
    'docs/deployment.md', 'docs/primary-key-alignment.md', 'docs/api/openapi.json'
)
$unpackagedSql = @(git -C $projectRoot ls-files -- database | Where-Object {
    $_ -like '*.sql' -and $_ -notlike 'database/verification/*' -and $_ -notin $releaseFiles
})
if($LASTEXITCODE -ne 0){throw 'Cannot list versioned database files.'}
if($unpackagedSql.Count){throw "Add versioned SQL to the release manifest: $($unpackagedSql -join ', ')"}
foreach($file in $releaseFiles){
    $target=Join-Path $releaseDirectory $file
    New-Item -ItemType Directory -Force -Path (Split-Path $target) | Out-Null
    Copy-Item -LiteralPath (Join-Path $projectRoot $file) -Destination $target
}
$revision=git -C $projectRoot rev-parse HEAD
if($LASTEXITCODE -ne 0){throw 'Cannot determine release commit.'}
[IO.File]::WriteAllText((Join-Path $releaseDirectory 'REVISION'), "$revision" + [char]10)
Copy-Item -LiteralPath (Join-Path $projectRoot 'README.md') -Destination $releaseDirectory
$rootPath=[System.IO.Path]::GetFullPath($releaseDirectory)+[System.IO.Path]::DirectorySeparatorChar
$manifest=Get-ChildItem -LiteralPath $releaseDirectory -Recurse -File | ForEach-Object {
    (Get-FileHash -LiteralPath $_.FullName -Algorithm SHA256).Hash.ToLowerInvariant()+'  '+$_.FullName.Substring($rootPath.Length).Replace('\','/')
}
[IO.File]::WriteAllText((Join-Path $releaseDirectory 'SHA256SUMS.txt'), ($manifest -join [char]10) + [char]10)
Compress-Archive -Path (Join-Path $releaseDirectory '*') -DestinationPath ($releaseDirectory+'.zip')
Write-Output ('release_package='+$releaseDirectory+'.zip')
