[CmdletBinding()]
param()
$ErrorActionPreference='Stop'
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$projectRoot=[System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
Push-Location $projectRoot
try {
    $sourceFiles=@(rg --files --hidden -g '!.git/**' -g '!.idea/**' -g '!.agents/**' -g '!.codex/**' -g '!.aws/**' | Sort-Object)
    if($LASTEXITCODE -ne 0 -or $sourceFiles.Count -eq 0){throw 'Source enumeration failed.'}
    $backupName='source-snapshot-'+(Get-Date).ToUniversalTime().ToString('yyyyMMdd-HHmmss')+'-'+[Guid]::NewGuid().ToString('N').Substring(0,8)+'.zip'
    $artifactDirectory=Join-Path $projectRoot 'artifacts'
    New-Item -ItemType Directory -Path $artifactDirectory -Force | Out-Null
    $backupPath=Join-Path $artifactDirectory $backupName
    $archive=[System.IO.Compression.ZipFile]::Open($backupPath,[System.IO.Compression.ZipArchiveMode]::Create)
    try {
        foreach($sourceFile in $sourceFiles){
            if($sourceFile -match '(^|[\\/])(node_modules|build|dist|logs|artifacts|secrets|\.git)([\\/]|$)' -or ($sourceFile -match '(^|[\\/])\.env($|\.)' -and $sourceFile -notmatch '\.env\.example$')){throw 'An excluded file appeared in the source list.'}
            $sourcePath=[System.IO.Path]::GetFullPath((Join-Path $projectRoot $sourceFile))
            if(-not $sourcePath.StartsWith($projectRoot+[System.IO.Path]::DirectorySeparatorChar,[StringComparison]::OrdinalIgnoreCase)){throw 'Source must remain inside the project.'}
            $null=[System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive,$sourcePath,$sourceFile.Replace('\','/'),[System.IO.Compression.CompressionLevel]::Optimal)
        }
    } finally {$archive.Dispose()}
    $readArchive=[System.IO.Compression.ZipFile]::OpenRead($backupPath)
    try {
        if($readArchive.Entries.Count -ne $sourceFiles.Count){throw 'Snapshot file count differs.'}
        Write-Output ('source_snapshot='+$backupPath)
        Write-Output ('snapshot_files='+$readArchive.Entries.Count)
    } finally {$readArchive.Dispose()}
    Write-Output ('snapshot_sha256='+(Get-FileHash -LiteralPath $backupPath -Algorithm SHA256).Hash.ToLowerInvariant())
} finally {Pop-Location}
