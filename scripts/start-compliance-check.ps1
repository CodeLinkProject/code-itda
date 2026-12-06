[CmdletBinding()]
param([int]$ExpectedBackendPid, [int]$WaitSeconds=300)
$ErrorActionPreference='Stop'
$projectRoot=[System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$api='http://127.0.0.1:8080/api/v1'
$oldCookie=$null
function Request-Check([string]$Path,[string]$Method='GET',$Body=$null,[string]$Cookie='',[string]$Access='',[int]$Expected=200){
    $headers=@{'X-CodeItda-Request'='web'}
    if($Access){$headers.Authorization='Bearer '+$Access}
    $options=@{Uri=($api+$Path);Method=$Method;Headers=$headers;UseBasicParsing=$true;TimeoutSec=10;ErrorAction='Stop'}
    if($Cookie){
        # Windows PowerShell does not reliably send a raw Cookie header. Use an explicit jar per request.
        $cookieParts=$Cookie -split '=',2
        if($cookieParts.Count -ne 2){throw 'Invalid test cookie format.'}
        $cookieSession=New-Object Microsoft.PowerShell.Commands.WebRequestSession
        $cookieSession.Cookies.Add([Uri]($api+'/auth/'),[System.Net.Cookie]::new($cookieParts[0],$cookieParts[1],'/api/v1/auth'))
        $options.WebSession=$cookieSession
    }
    if($null -ne $Body){$options.ContentType='application/json';$options.Body=($Body | ConvertTo-Json -Compress)}
    $response=$null
    try {$response=Invoke-WebRequest @options;$status=[int]$response.StatusCode}
    catch {if($_.Exception.Response){$status=[int]$_.Exception.Response.StatusCode}else{$status=0}}
    if($status -ne $Expected){throw ('Compliance HTTP check failed for '+$Path+'; status='+$status)}
    return $response
}
if($ExpectedBackendPid){
    $backendProcess=Get-Process -Id $ExpectedBackendPid -ErrorAction Stop
    if($backendProcess.Path -ne 'C:\DevelopKits\jdk-21\bin\java.exe'){throw 'Unexpected backend executable; not stopping.'}
    if(-not(netstat -ano -p tcp | Select-String (':8080\s+.*LISTENING\s+'+$ExpectedBackendPid+'$'))){throw 'Backend listener changed; not stopping.'}
    # Create a reserved test session before migration. Raw secrets remain only in this process.
    $email='pk-preservation-'+[Guid]::NewGuid().ToString('N')+'@example.invalid'
    $password='Migration!'+[Guid]::NewGuid().ToString('N')
    $null=Request-Check '/auth/signup' 'POST' @{email=$email;password=$password;nickname='migration-check'} '' '' 201
    $login=Request-Check '/auth/login' 'POST' @{email=$email;password=$password}
    $oldCookie=($login.Headers['Set-Cookie'] -split ';')[0]
    Stop-Process -Id $ExpectedBackendPid
}
Start-Process powershell.exe -ArgumentList '-NoExit','-ExecutionPolicy','Bypass','-File',(Join-Path $PSScriptRoot 'start-account-mail.ps1'),'-VerifyLocal'
$deadline=(Get-Date).AddSeconds($WaitSeconds)
$ready=$false
do {
    try {$null=Request-Check '/health';$ready=$true;break}catch{}
    Start-Sleep -Milliseconds 1000
}while((Get-Date) -lt $deadline)
if(-not $ready){throw 'Backend did not become ready. Inspect its input window; do not remove the database backup.'}
if($oldCookie){
    $rotated=Request-Check '/auth/refresh' 'POST' $null $oldCookie
    $access=($rotated.Content | ConvertFrom-Json).data.accessToken
    $me=Request-Check '/members/me' 'GET' $null '' $access
    if(($me.Content | ConvertFrom-Json).data.email -ne $email){throw 'Migrated refresh cookie did not identify its original member.'}
    $null=Request-Check '/auth/refresh' 'POST' $null $oldCookie '' 401
    $null=Request-Check '/members/me' 'GET' $null '' $access 401
    $result='primary_key_session_smoke=passed; old_refresh_preserved=true; owner_preserved=true; replay_revokes_session=true'
}else{$result='primary_key_session_smoke=not_run; reason=no_preexisting_backend'}
New-Item -ItemType Directory -Path (Join-Path $projectRoot 'logs') -Force | Out-Null
$result | Set-Content -Encoding UTF8 -LiteralPath (Join-Path $projectRoot 'logs/primary-key-session.result.txt')
Write-Output $result
