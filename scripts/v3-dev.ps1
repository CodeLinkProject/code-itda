# Reuses the isolated MySQL data and credentials from the integration test.
# Override both paths if you move the files out of the Windows temporary directory.
[CmdletBinding()]
param(
    [ValidateSet('Start', 'Stop', 'Status')][string]$Action = 'Start',
    [string]$DatabaseDirectory = 'C:/Dev/code-itda-v3-data',
    [string]$SettingsFile = (Join-Path ([IO.Path]::GetTempPath()) 'codeitda-integration-20261209-local.json')
)

$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$runtime = Join-Path ([IO.Path]::GetTempPath()) 'codeitda-v3-dev'
$stateFile = Join-Path $runtime 'processes.json'
$mysqlBin = Join-Path $env:ProgramFiles 'MySQL/MySQL Server 8.0/bin'
$site = 'http://127.0.0.1:5177'
$backend = 'http://127.0.0.1:8185'
$integrationsFile = Join-Path ([Environment]::GetFolderPath('LocalApplicationData')) 'CodeItda/local-dev-integrations.json'
$state = @()
if (Test-Path -LiteralPath $stateFile) {
    $state = Get-Content -Raw -LiteralPath $stateFile | ConvertFrom-Json
    $state = @($state)
}

function Get-ManagedProcess($entry) {
    if (-not $entry) { return }
    $process = Get-Process -Id $entry.Id -ErrorAction SilentlyContinue
    if ($process -and $process.StartTime.ToUniversalTime().Ticks.ToString() -eq $entry.Started) { $process }
}

function Start-Managed($name, $executable, [string[]]$arguments, $directory, [hashtable]$environment = @{}) {
    $options = @{
        FilePath = $executable; ArgumentList = $arguments; WorkingDirectory = $directory
        WindowStyle = 'Hidden'; PassThru = $true
        RedirectStandardOutput = Join-Path $runtime "$name.out.log"
        RedirectStandardError = Join-Path $runtime "$name.err.log"
    }
    $previous = @{}
    try {
        foreach ($key in $environment.Keys) {
            $previous[$key] = [Environment]::GetEnvironmentVariable($key)
            [Environment]::SetEnvironmentVariable($key, $environment[$key])
        }
        $process = Start-Process @options
    } finally {
        foreach ($key in $previous.Keys) {
            [Environment]::SetEnvironmentVariable($key, $previous[$key])
        }
    }
    $script:state += [pscustomobject]@{ Name = $name; Id = $process.Id; Started = $process.StartTime.ToUniversalTime().Ticks.ToString() }
    ConvertTo-Json -InputObject @($script:state) | Set-Content -LiteralPath $stateFile -Encoding UTF8
}

function Wait-Ready($name, $port, $processName, [scriptblock]$probe) {
    $entry = $script:state | Where-Object Name -eq $name
    $end = (Get-Date).AddSeconds(75)
    do {
        if (-not (Get-ManagedProcess $entry)) { throw "$name exited. Inspect logs in $runtime." }
        $listener = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($listener) {
            if ($listener.OwningProcess -ne $entry.Id) {
                $child = Get-CimInstance Win32_Process -Filter "ProcessId=$($listener.OwningProcess)"
                if (-not $child -or $child.ParentProcessId -ne $entry.Id -or $child.Name -ne $processName) {
                    throw "Port $port has a different owner."
                }
                $process = Get-Process -Id $child.ProcessId
                $entry.Id = $process.Id
                $entry.Started = $process.StartTime.ToUniversalTime().Ticks.ToString()
                ConvertTo-Json -InputObject @($script:state) | Set-Content -LiteralPath $stateFile -Encoding UTF8
            }
            try { if (& $probe) { return } } catch { }
        }
        Start-Sleep -Milliseconds 500
    } while ((Get-Date) -lt $end)
    throw "$name was not ready. Inspect logs in $runtime."
}

function Test-Health($origin) {
    (Invoke-RestMethod -Uri "$origin/api/v1/health" -TimeoutSec 3).status -eq 'UP'
}

function Stop-Managed {
    foreach ($name in 'frontend', 'backend', 'database') {
        $entry = $script:state | Where-Object Name -eq $name
        $process = Get-ManagedProcess $entry
        if (-not $process) { continue }
        $listener = Get-NetTCPConnection -LocalPort 33317 -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($name -eq 'database' -and $listener) {
            if ($listener.OwningProcess -ne $entry.Id) { throw 'Local MySQL listener ownership changed.' }
            & (Join-Path $mysqlBin 'mysqladmin.exe') --protocol=tcp -h 127.0.0.1 -P 33317 -u root shutdown
            if ($LASTEXITCODE) { throw 'Local MySQL shutdown failed.' }
        } else {
            Stop-Process -Id $entry.Id
        }
        if (-not $process.WaitForExit(15000)) { throw "$name did not stop." }
    }
}

$running = @($state | Where-Object { Get-ManagedProcess $_ })
if ($Action -eq 'Status') {
    foreach ($name in 'database', 'backend', 'frontend') {
        $status = if ($running.Name -contains $name) { 'running' } else { 'stopped' }
        Write-Host "$name $status"
    }
    Write-Host "Frontend $site"
    Write-Host "Backend  $backend"
    Write-Host "Integrations $integrationsFile"
    return
}
if ($Action -eq 'Stop') { Stop-Managed; return }
if ($running.Count -eq 3 -and (Test-Health $site)) {
    Write-Host "CodeItda $site (already running; stop and start to reload integration settings)"
    return
}
if ($running.Count) { throw 'Some local services are already running. Use -Action Stop first.' }
foreach ($port in 33317, 8185, 5177) {
    if (Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue) {
        throw "Port $port is already occupied. Existing processes were left running."
    }
}

$database = (Resolve-Path -LiteralPath $DatabaseDirectory).Path
if (-not (Test-Path -LiteralPath (Join-Path $database 'codeitda_v3') -PathType Container)) {
    throw 'The selected data directory does not contain the existing codeitda_v3 schema.'
}
$settings = Get-Content -Raw -LiteralPath $SettingsFile | ConvertFrom-Json
if (-not $settings.DB_PASSWORD -or -not $settings.JWT_SECRET) { throw 'Missing local DB_PASSWORD or JWT_SECRET.' }

$integrations = $null
if (Test-Path -LiteralPath $integrationsFile) {
    try {
        $integrations = Get-Content -Raw -Encoding UTF8 -LiteralPath $integrationsFile | ConvertFrom-Json
    } catch {
        throw "Cannot read integration settings as JSON: $integrationsFile"
    }
    if ($integrations -isnot [pscustomobject]) { throw 'Local integration settings must be a JSON object.' }
}
$backendEnvironment = @{
    DB_PASSWORD = $settings.DB_PASSWORD
    JWT_SECRET = $settings.JWT_SECRET
    FRONTEND_ORIGIN = $site
    GITHUB_CALLBACK_URL = "$site/api/v1/auth/github/callback"
    MYCODE_V3_ENABLED = 'true'
    MYCODE_GITHUB_MAX_FILES = '200'
    MYCODE_GITHUB_MAX_BLOB_REQUESTS = '400'
    MYCODE_ANALYSIS_REAL_MAX_CHUNKS = '300'
    MYCODE_ANALYSIS_PARALLEL = '2'
    MYCODE_AI_DAILY_CALL_LIMIT = '500'
    MYCODE_GITHUB_COLLECTION_TIMEOUT_SECONDS = '300'
    MYCODE_ANALYSIS_TIMEOUT_SECONDS = '900'
    MYCODE_SEARCH_TOP_K = '5'
}
foreach ($key in 'GITHUB_CLIENT_ID', 'GITHUB_CLIENT_SECRET', 'GITHUB_TOKEN', 'MYCODE_AI_API_KEY') {
    $value = $integrations.$key
    if ($null -ne $value -and $value -isnot [string]) { throw "$key must be a JSON string." }
    # Ignore inherited credentials so only the dedicated local settings opt in to external services.
    $backendEnvironment[$key] = ([string]$value).Trim()
}
if ([bool]$backendEnvironment.GITHUB_CLIENT_ID -ne [bool]$backendEnvironment.GITHUB_CLIENT_SECRET) {
    throw 'Set both GITHUB_CLIENT_ID and GITHUB_CLIENT_SECRET in the local integration settings.'
}
foreach ($key in 'MYCODE_GITHUB_MAX_FILES', 'MYCODE_GITHUB_MAX_BLOB_REQUESTS',
    'MYCODE_ANALYSIS_REAL_MAX_CHUNKS', 'MYCODE_ANALYSIS_PARALLEL', 'MYCODE_AI_DAILY_CALL_LIMIT',
    'MYCODE_GITHUB_COLLECTION_TIMEOUT_SECONDS', 'MYCODE_ANALYSIS_TIMEOUT_SECONDS', 'MYCODE_SEARCH_TOP_K') {
    if ($null -ne $integrations.$key) {
        $limit = 0
        if (-not [int]::TryParse([string]$integrations.$key, [ref]$limit) -or $limit -lt 1) {
            throw "$key must be a positive integer."
        }
        $backendEnvironment[$key] = [string]$limit
    }
}
if ($backendEnvironment.MYCODE_SEARCH_TOP_K -notin @('3', '5')) {
    throw 'MYCODE_SEARCH_TOP_K must be 3 or 5.'
}

$frontend = Join-Path $root 'frontend'
$backendDirectory = Join-Path $root 'backend'
$vite = Join-Path $frontend 'node_modules/vite/bin/vite.js'
if (-not (Test-Path -LiteralPath $vite)) {
    & npm.cmd --prefix $frontend ci
    if ($LASTEXITCODE) { throw 'npm ci failed.' }
}
Push-Location -LiteralPath $backendDirectory
try {
    & .\gradlew.bat bootJar
    if ($LASTEXITCODE) { throw 'Backend build failed.' }
} finally { Pop-Location }

$jar = @(Get-ChildItem (Join-Path $backendDirectory 'build/libs') -Filter '*.jar' | Where-Object Name -NotLike '*-plain.jar')
if ($jar.Count -ne 1) { throw 'Expected exactly one executable backend JAR.' }

New-Item -ItemType Directory -Force -Path $runtime | Out-Null
$state = @()
try {
    Start-Managed 'database' (Join-Path $mysqlBin 'mysqld.exe') @('--no-defaults',
        "--datadir=""$database""", '--port=33317', '--bind-address=127.0.0.1', '--mysqlx=OFF', '--console') $database
    Wait-Ready 'database' 33317 'mysqld.exe' { $true }

    Start-Managed 'backend' (Get-Command java.exe).Source @('-jar', ('"{0}"' -f $jar[0].FullName),
        '--spring.config.location=classpath:/application.properties', '--spring.profiles.active=local-integration',
        '--server.address=127.0.0.1', '--server.port=8185',
        '--spring.datasource.url=jdbc:mysql://127.0.0.1:33317/codeitda_v3?connectionTimeZone=UTC',
        '--spring.datasource.username=codeitda_local', '--spring.jpa.hibernate.ddl-auto=none',
        '--spring.sql.init.mode=never', '--spring.jpa.show-sql=false', '--auth.cookie-secure=false',
        '--auth.mail.mode=disabled', '--github.oauth.diagnostics-file=') $backendDirectory $backendEnvironment
    Wait-Ready 'backend' 8185 'java.exe' { Test-Health $backend }
    Start-Managed 'frontend' (Get-Command node.exe).Source @(('"{0}"' -f $vite),
        '--host', '127.0.0.1', '--port', '5177', '--strictPort') $frontend @{ CODEITDA_API_TARGET = $backend }
    Wait-Ready 'frontend' 5177 'node.exe' { Test-Health $site }
} catch {
    Stop-Managed
    throw
}

Write-Host "CodeItda $site"
Write-Host "Backend  $backend"
Write-Host "Logs     $runtime"
Write-Host "Integrations $integrationsFile"
