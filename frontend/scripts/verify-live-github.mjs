import { chromium } from '@playwright/test'
import { randomUUID } from 'node:crypto'
import { mkdir, writeFile } from 'node:fs/promises'

// Real, headed OAuth flow. No API mocks, screenshots, traces, video or persisted browser profile.
// The user enters GitHub credentials/MFA and approves consent directly in the browser.
const origin = 'http://127.0.0.1:5173'
const api = origin + '/api/v1'
const report = { startedAt: new Date().toISOString(), provider: 'real-github', status: 'pending', checks: {}, notes: ['GitHub social signup is a separate flow; this run checks explicit link and linked sign-in.'] }
const file = new URL('../../logs/github-live-verification.result.json', import.meta.url)
let browser, context, token, identityId, memberId, currentPage, linkedByThisRun = false
let stage = 'configuration'
let tokenExpiresAt = 0
const email = 'github-live-check-' + randomUUID() + '@example.invalid'
const password = 'LocalOAuthCheck!' + randomUUID()
class CheckError extends Error { constructor(code) { super(code); this.code = code } }
async function save() {
  await mkdir(new URL('../../logs/', import.meta.url), { recursive: true })
  await writeFile(file, JSON.stringify(report, null, 2) + '\n')
}
function requireCheck(value, code) { if (!value) throw new CheckError(code) }
async function request(path, { method = 'GET', body, auth = false, expected = 200 } = {}) {
  const response = await context.request.fetch(api + path, {
    method, timeout: 65_000, headers: { 'X-CodeItda-Request': 'web', ...(auth ? { Authorization: 'Bearer ' + token } : {}) },
    ...(body ? { data: body } : {}),
  })
  if (response.status() !== expected) {
    const payload = await response.json().catch(() => null)
    const code = /^[A-Z_]+$/.test(payload?.code ?? '') ? payload.code : 'HTTP_' + response.status()
    throw new CheckError(code)
  }
  return expected === 204 ? null : (await response.json()).data
}
async function loginFixture() {
  const result = await request('/auth/login', { method: 'POST', body: { email, password } })
  token = result.accessToken
  tokenExpiresAt = Date.now() + result.expiresIn * 1000
}
async function callbackAfterClick(page, button, retryPath, attempt = 0) {
  const wait = page.waitForResponse(response => {
    const url = new URL(response.url())
    return url.origin === origin && url.pathname === '/api/v1/auth/github/callback'
  }, { timeout: 0 })
  const rejected = page.waitForResponse(response => {
    const url = new URL(response.url())
    return url.hostname === 'github.com' && url.pathname === '/login/oauth/authorize' && response.status() === 404
  }, { timeout: 0 }).then(() => { throw new CheckError('GITHUB_AUTHORIZATION_APP_NOT_FOUND') })
  console.log('GitHub window: sign in, complete MFA if requested, and approve this local OAuth App yourself.')
  const [callback] = await Promise.all([Promise.race([wait, rejected]), button.click()])
  report.checks.callbackObserved = 'passed'
  requireCheck(callback.status() === 302, 'CALLBACK_NOT_REDIRECT')
  const location = new URL(callback.headers().location, origin)
  const error = location.searchParams.get('error')
  if (error === 'GITHUB_OAUTH_STATE_INVALID' && attempt < 2) {
    // Keep the user's GitHub login, but obtain a fresh app state/PKCE/browser cookie.
    console.log('OAuth request expired. Starting a fresh request in the same browser.')
    await page.goto(origin + retryPath)
    return callbackAfterClick(page, button, retryPath, attempt + 1)
  }
  if (error) throw new CheckError(/^[A-Z_]+$/.test(error) ? error : 'CALLBACK_FAILED')
  requireCheck(location.origin === origin, 'UNEXPECTED_CALLBACK_ORIGIN')
}
try {
  await save()
  const available = await fetch(api + '/auth/github/status').then(response => response.json())
  requireCheck(available?.data?.enabled === true, 'GITHUB_OAUTH_NOT_CONFIGURED')
  browser = await chromium.launch({ channel: 'msedge', headless: false })
  context = await browser.newContext({ viewport: { width: 1100, height: 850 } })
  const member = await request('/auth/signup', { method: 'POST', body: { email, password, nickname: 'github-live-check' }, expected: 201 })
  memberId = member.memberId
  report.testMemberId = memberId
  await loginFixture()
  const page = await context.newPage()
  currentPage = page
  stage = 'open-settings'
  await page.goto(origin + '/settings')
  stage = 'user-link-authorization'
  report.stage = stage
  await save()
  await callbackAfterClick(page, page.getByRole('button', { name: 'GitHub 계정 연결하기', exact: true }), '/settings')
  stage = 'confirm-linked-identity'
  if (Date.now() >= tokenExpiresAt - 60_000) await loginFixture()
  const connection = await request('/members/me/github', { auth: true })
  requireCheck(connection.connected && Number.isSafeInteger(connection.githubUserId), 'LINK_NOT_PERSISTED')
  identityId = connection.githubUserId
  linkedByThisRun = true
  report.checks.link = 'passed'
  await save()

  stage = 'read-public-repositories'
  const repositories = await request('/members/me/github/repositories?page=1', { auth: true })
  requireCheck(Array.isArray(repositories.repositories), 'INVALID_REPOSITORY_PAGE')
  report.checks.publicRepositoryList = 'passed'
  report.publicRepositoriesOnFirstPage = repositories.repositories.length
  if (repositories.repositories.length) {
    stage = 'save-public-repositories'
    const chosen = repositories.repositories.slice(0, 2)
    const saved = await request('/members/me/github/repository-selections', { method: 'PUT', auth: true, body: { repositories: chosen.map(({ owner, name }) => ({ owner, name })) } })
    const restored = await request('/members/me/github/repository-selections', { auth: true })
    requireCheck(saved.repositories.length === chosen.length && restored.repositories.length === chosen.length
      && chosen.every(repository => restored.repositories.some(value => value.repositoryId === repository.repositoryId)), 'SELECTION_NOT_PERSISTED')
    report.checks.repositorySelection = 'passed'
    stage = 'analyze-saved-repositories'
    const analysis = await request('/experiments/github-a/analyze-saved', { method: 'POST', auth: true, body: { conceptCode: 'DB-01-01-02', refresh: true } })
    requireCheck(analysis.repositories.length === chosen.length, 'ANALYSIS_REPOSITORY_COUNT')
    report.checks.savedAnalysis = analysis.repositories.every(value => !value.errorCode) ? 'passed' : 'external-error-or-partial'
    report.analysis = analysis.repositories.map(value => ({ scannedFiles: value.scannedFiles, matches: value.matches.length, partial: value.partial, errorCode: value.errorCode }))
  } else {
    report.checks.repositorySelection = 'not-run-no-owned-public-repository'
    report.checks.savedAnalysis = 'not-run-no-owned-public-repository'
  }
  await save()

  stage = 'user-github-sign-in'
  await request('/auth/logout', { method: 'POST', expected: 204 })
  await page.goto(origin + '/login')
  report.stage = stage
  await save()
  await callbackAfterClick(page, page.getByRole('button', { name: 'GitHub로 계속하기', exact: true }), '/login')
  // Wait for the actual frontend to restore its session; avoid racing its Refresh cookie rotation.
  await page.getByRole('button', { name: '로그아웃', exact: true }).waitFor({ timeout: 30_000 })
  stage = 'confirm-github-sign-in'
  await page.close()
  token = (await request('/auth/refresh', { method: 'POST' })).accessToken
  const signedIn = await request('/members/me', { auth: true })
  requireCheck(signedIn.memberId === memberId, 'GITHUB_LOGIN_CHANGED_MEMBER')
  requireCheck((await request('/members/me/github', { auth: true })).githubUserId === identityId, 'GITHUB_ID_CHANGED')
  report.checks.linkedSignIn = 'passed'
  stage = 'unlink-and-revoke'
  await request('/members/me/github', { method: 'DELETE', auth: true, body: { currentPassword: password }, expected: 204 })
  linkedByThisRun = false
  await request('/members/me', { auth: true, expected: 401 })
  await loginFixture()
  requireCheck(!(await request('/members/me/github', { auth: true })).connected, 'UNLINK_NOT_PERSISTED')
  const cleared = await request('/members/me/github/repository-selections', { auth: true })
  requireCheck(!cleared.connected && cleared.repositories.length === 0, 'UNLINK_SELECTIONS_REMAIN')
  report.checks.unlinkAndRevokeSessions = 'passed'
  report.status = Object.values(report.checks).every(value => value === 'passed') ? 'passed' : 'completed-with-unverified-items'
} catch (error) {
  report.status = 'failed'
  report.errorCode = error instanceof CheckError ? error.code : error?.name === 'TimeoutError' ? 'USER_AUTHORIZATION_TIMEOUT' : 'LOCAL_VERIFICATION_ERROR'
  report.stage = stage
  report.errorType = /^[A-Za-z]+$/.test(error?.name ?? '') ? error.name : 'Error'
  // Keep only our source line number, never the first stack line, URL, token or request body.
  const site = String(error?.stack ?? '').match(/verify-live-github\.mjs:(\d+):(\d+)/)
  if (site) report.localToolLine = Number(site[1])
  if (String(error?.message ?? '').includes('Target page, context or browser has been closed')) report.errorCode = 'BROWSER_WINDOW_CLOSED'
  if (currentPage) report.browserPageClosed = currentPage.isClosed()
} finally {
  if (context && memberId) {
    try {
      if (linkedByThisRun) {
        await loginFixture()
        const current = await request('/members/me/github', { auth: true })
        requireCheck(current.githubUserId === identityId, 'CLEANUP_IDENTITY_CHANGED')
        await request('/members/me/github', { method: 'DELETE', auth: true, body: { currentPassword: password }, expected: 204 })
        report.checks.failureCleanup = 'passed'
      }
      await request('/auth/logout', { method: 'POST', expected: 204 })
    } catch { report.notes.push('Local test-account cleanup needs review. Original service accounts were not used by this run.') }
  }
  await browser?.close().catch(() => {})
  report.finishedAt = new Date().toISOString()
  await save()
  console.log('github_live_verification=' + report.status)
  if (report.errorCode) console.log('error_code=' + report.errorCode)
  console.log('report=logs/github-live-verification.result.json')
}
if (report.status === 'failed') process.exitCode = 1
