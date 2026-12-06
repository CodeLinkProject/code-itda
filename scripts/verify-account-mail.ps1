[CmdletBinding()]
param([Parameter(Mandatory=$true)][string]$InboxKey, [int]$WaitSeconds = 180)

$ErrorActionPreference = 'Stop'
$baseUrl = 'http://127.0.0.1:5173/api/v1'
$headers = @{ 'X-CodeItda-Request' = 'web' }
$webSession = New-Object Microsoft.PowerShell.Commands.WebRequestSession
function Invoke-Api([string]$Method, [string]$Path, $Body = $null, [string]$Access = '') {
    # PowerShell WebRequestSession retains explicitly supplied headers between requests.
    # Public requests must not inherit a JWT revoked by the password reset.
    $webSession.Headers.Remove('Authorization')
    $requestHeaders = @{ 'X-CodeItda-Request' = 'web' }
    if ($Access) { $requestHeaders['Authorization'] = 'Bearer ' + $Access }
    $requestOptions = @{ Method=$Method; Uri=($baseUrl+$Path); Headers=$requestHeaders; WebSession=$webSession; UseBasicParsing=$true; TimeoutSec=15; ErrorAction='Stop' }
    if ($null -ne $Body) { $requestOptions.ContentType='application/json'; $requestOptions.Body=($Body | ConvertTo-Json -Compress) }
    try { $response = Invoke-WebRequest @requestOptions }
    catch {
        $failureStatus = if ($_.Exception.Response) { [int]$_.Exception.Response.StatusCode } else { 0 }
        $failureCode = 'unknown'
        try { $failureCode = ($_.ErrorDetails.Message | ConvertFrom-Json).code } catch { }
        throw ('Local API check failed: ' + $Method + ' ' + $Path + '; status=' + $failureStatus + '; code=' + $failureCode)
    }
    if ($response.Content) { return ($response.Content | ConvertFrom-Json).data }
}
function Read-ActionToken([string]$Email, [string]$Purpose) {
    $inbox = Invoke-WebRequest -UseBasicParsing -Uri 'http://127.0.0.1:8025/' -Headers @{ 'X-CodeItda-Local-Mail-Key'=$InboxKey } -TimeoutSec 10
    foreach ($article in [regex]::Matches($inbox.Content,'<article>.*?</article>')) {
        if ($article.Value.Contains($Email) -and $article.Value.Contains($Purpose)) {
            $tokenMatch = [regex]::Match($article.Value,'#token=([A-Za-z0-9_-]{43})')
            if ($tokenMatch.Success) { return $tokenMatch.Groups[1].Value }
        }
    }
    throw 'Expected local test mail was not found.'
}
function Assert-Rejected([string]$Path, [string]$Access, [string]$Method='GET', $Body=$null) {
    $requestHeaders = @{ 'X-CodeItda-Request'='web' }
    if ($Access) { $requestHeaders.Authorization='Bearer '+$Access }
    $requestOptions = @{ Uri=($baseUrl+$Path); Method=$Method; Headers=$requestHeaders; UseBasicParsing=$true; TimeoutSec=15; ErrorAction='Stop' }
    if ($null -ne $Body) { $requestOptions.ContentType='application/json'; $requestOptions.Body=($Body | ConvertTo-Json -Compress) }
    $actual=0
    try { $result=Invoke-WebRequest @requestOptions; $actual=[int]$result.StatusCode }
    catch { if ($_.Exception.Response) { $actual=[int]$_.Exception.Response.StatusCode } }
    $expected = if ($Path -like '*confirm') { 400 } else { 401 }
    if ($actual -ne $expected) { throw ('Expected rejection was not observed for '+$Path) }
}
$deadline=(Get-Date).AddSeconds($WaitSeconds)
$ready=$false
do {
    try {
        $status=Invoke-Api 'GET' '/auth/mail/status'
        if ($status.enabled -and $status.mode -eq 'local') { $ready=$true; break }
    } catch { }
    Start-Sleep -Milliseconds 1000
} while ((Get-Date) -lt $deadline)
if (-not $ready) { throw 'Backend local mail mode is not ready; enter the DB password in its window and rerun.' }

# Reserved .invalid recipient: never contact an external mail server or reuse a real member.
$email='local-mail-check-'+[Guid]::NewGuid().ToString('N')+'@example.invalid'
$original='Original!'+[Guid]::NewGuid().ToString('N')
$replacement='Replacement!'+[Guid]::NewGuid().ToString('N')
$null=Invoke-Api 'POST' '/auth/signup' @{ email=$email; password=$original; nickname='local-mail-check' }
$session=Invoke-Api 'POST' '/auth/login' @{ email=$email; password=$original }
Write-Output 'local_mail_stage=initial_login_passed'
$null=Invoke-Api 'POST' '/members/me/email-verification/request' $null $session.accessToken
$verificationToken=Read-ActionToken $email 'VERIFY_EMAIL'
$null=Invoke-Api 'POST' '/auth/email-verification/confirm' @{ token=$verificationToken }
$verification=Invoke-Api 'GET' '/members/me/email-verification' $null $session.accessToken
if (-not $verification.verified) { throw 'Email verification state was not persisted.' }
Write-Output 'local_mail_stage=email_verified'
$null=Invoke-Api 'POST' '/auth/password-reset/request' @{ email=$email }
$resetToken=Read-ActionToken $email 'RESET_PASSWORD'
$null=Invoke-Api 'POST' '/auth/password-reset/confirm' @{ token=$resetToken; newPassword=$replacement }
Write-Output 'local_mail_stage=password_reset_confirmed'
Assert-Rejected '/members/me' $session.accessToken
Assert-Rejected '/auth/login' '' 'POST' @{ email=$email; password=$original }
$newSession=Invoke-Api 'POST' '/auth/login' @{ email=$email; password=$replacement }
$null=Invoke-Api 'GET' '/members/me' $null $newSession.accessToken
Assert-Rejected '/auth/password-reset/confirm' '' 'POST' @{ token=$resetToken; newPassword=('Other!'+[Guid]::NewGuid().ToString('N')) }
$null=Invoke-Api 'POST' '/auth/logout'
Write-Output 'local_mail_smoke=passed; email_verified=true; old_session_revoked=true; old_password_rejected=true; new_login=true; replay_rejected=true'
