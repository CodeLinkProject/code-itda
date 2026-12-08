import { createServer } from 'node:http'
import { Readable } from 'node:stream'
import { expect, test } from '@playwright/test'
import type { Page } from '@playwright/test'

const member = { memberId: 42, email: 'browser-test@example.invalid', nickname: '브라우저테스트', createdAt: '2026-12-01T00:00:00Z' }
async function api(page: Page, signedIn = false) {
  await page.route('**/api/v1/**', async route => {
    const path = new URL(route.request().url()).pathname.replace('/api/v1', '')
    const response = (data: unknown, status = 200) => route.fulfill({ status, json: { data } })
    if (path === '/auth/refresh') return signedIn ? response({ accessToken: 'browser-test-token', expiresIn: 900 }) : route.fulfill({ status: 401, json: { code: 'UNAUTHORIZED', message: '로그인이 필요합니다.' } })
    if (path === '/members/me') return response(member)
    if (path === '/members/me/settings') return response({ conceptFilter: 'remaining', statisticsDays: 30 })
    if (path === '/members/me/email-verification') return response({ verified: false, verifiedAt: null, deliveryEnabled: true, deliveryMode: 'local' })
    if (path === '/members/me/github') return response({ enabled: false, connected: false })
    if (path === '/auth/github/status') return response({ enabled: false })
    if (path === '/auth/mail/status') return response({ enabled: true, mode: 'local' })
    return route.fulfill({ status: 404, json: { code: 'TEST_UNEXPECTED_API', message: path } })
  })
}

test('login exposes password recovery and submission does not reveal account existence', async ({ page }) => {
  await api(page)
  await page.route('**/api/v1/auth/password-reset/request', route => route.fulfill({ status: 202, json: { data: { message: '가입된 이메일이면 재설정 링크가 발송됩니다.' } } }))
  await page.goto('/login')
  await page.getByRole('link', { name: '비밀번호를 잊으셨나요?' }).click()
  await page.getByLabel('가입 이메일').fill('unknown@example.invalid')
  await page.getByRole('button', { name: '재설정 링크 요청' }).click()
  await expect(page.getByRole('status')).toContainText('가입된 이메일이면')
})

test('verification removes fragment and waits for explicit confirmation', async ({ page }) => {
  await api(page)
  const calls: unknown[] = []
  await page.route('**/api/v1/auth/email-verification/confirm', route => { calls.push(route.request().postDataJSON()); return route.fulfill({ status: 204 }) })
  const token = 'v'.repeat(43)
  await page.goto('/verify-email#token=' + token)
  await expect(page.getByRole('heading', { name: '이메일 인증', exact: true })).toBeVisible()
  await expect(page).toHaveURL(/\/verify-email$/)
  expect(calls).toHaveLength(0)
  await page.getByRole('button', { name: '이메일 인증 완료하기' }).click()
  await expect(page.getByRole('status')).toContainText('인증을 완료')
  expect(calls).toEqual([{ token }])
})

test('reset rejects mismatched confirmation then submits the original in-memory token', async ({ page }) => {
  await api(page)
  const calls: unknown[] = []
  await page.route('**/api/v1/auth/password-reset/confirm', route => { calls.push(route.request().postDataJSON()); return route.fulfill({ status: 204 }) })
  const token = 'r'.repeat(43)
  await page.goto('/reset-password#token=' + token)
  await page.getByLabel('새 비밀번호', { exact: true }).fill('BrowserPassword123!')
  await page.getByLabel('비밀번호 확인', { exact: true }).fill('DifferentPassword123!')
  await page.getByRole('button', { name: '비밀번호 재설정', exact: true }).click()
  await expect(page.getByRole('alert')).toContainText('일치하지')
  expect(calls).toHaveLength(0)
  await page.getByLabel('비밀번호 확인', { exact: true }).fill('BrowserPassword123!')
  await page.getByRole('button', { name: '비밀번호 재설정', exact: true }).click()
  await expect(page.getByRole('status')).toContainText('재설정했습니다')
  expect(calls).toEqual([{ token, newPassword: 'BrowserPassword123!' }])
  await expect(page).toHaveURL(/\/reset-password$/)
})

test('settings saves selected defaults and supports choosing initial defaults', async ({ page }) => {
  await api(page, true)
  const saved: unknown[] = []
  await page.route('**/api/v1/members/me/settings', route => {
    if (route.request().method() === 'PUT') { saved.push(route.request().postDataJSON()); return route.fulfill({ json: { data: route.request().postDataJSON() } }) }
    return route.fulfill({ json: { data: { conceptFilter: 'remaining', statisticsDays: 30 } } })
  })
  await page.goto('/settings')
  await page.getByLabel('개념맵 기본 보기').selectOption('completed')
  await page.getByLabel('통계 기본 활동 기간').selectOption('365')
  await page.getByRole('button', { name: '학습 설정 저장' }).click()
  await expect(page.getByRole('status').filter({ hasText: '학습 설정을 저장' })).toBeVisible()
  expect(saved[0]).toEqual({ conceptFilter: 'completed', statisticsDays: 365 })
  await page.getByRole('button', { name: '기본값으로 선택' }).click()
  await page.getByRole('button', { name: '학습 설정 저장' }).click()
  expect(saved[1]).toEqual({ conceptFilter: 'all', statisticsDays: 90 })
})

test('concept map applies saved filter while preserving manual choices', async ({ page }) => {
  await api(page, true)
  await page.route('**/api/v1/subjects', route => route.fulfill({ json: { data: [{ subjectId: 1, name: '데이터베이스' }] } }))
  await page.route('**/api/v1/subjects/1/concept-map', route => route.fulfill({ json: { data: { subjectId: 1, name: '데이터베이스', totalConcepts: 2, completedConcepts: 1, areas: [{ areaId: 1, areaCode: 'DB-01', name: '모델링', units: [{ unitId: 1, unitCode: 'DB-01-01', name: '기본', concepts: [{ conceptId: 1, conceptCode: 'DB-01-01-01', title: '미학습개념', summary: '미학습', completed: false }, { conceptId: 2, conceptCode: 'DB-01-01-02', title: '완료개념', summary: '완료', completed: true }] }] }] } } }))
  await page.goto('/concepts')
  await expect(page.getByRole('button', { name: '미학습', exact: true })).toHaveAttribute('aria-pressed', 'true')
  await expect(page.getByRole('heading', { name: '미학습개념' })).toBeVisible()
  await expect(page.getByRole('heading', { name: '완료개념' })).toHaveCount(0)
  await page.getByRole('button', { name: '전체', exact: true }).click()
  await expect(page.getByRole('heading', { name: '완료개념' })).toBeVisible()
})

test('production service worker caches only public files and shows offline notice', async ({ page, context }) => {
  await api(page)
  await page.goto('/login')
  await page.evaluate(async () => { await navigator.serviceWorker.ready })
  await page.reload()
  await expect.poll(() => page.evaluate(() => !!navigator.serviceWorker.controller)).toBe(true)
  const paths = await page.evaluate(async () => {
    const cacheNames = await caches.keys()
    const urls: string[] = []
    for (const name of cacheNames) for (const request of await (await caches.open(name)).keys()) urls.push(new URL(request.url).pathname)
    return urls
  })
  expect(paths).toContain('/offline.html')
  expect(paths.some(path => path.startsWith('/api/') || ['/index.html', '/login', '/settings'].includes(path))).toBe(false)
  await context.setOffline(true)
  await page.goto('/mycode?conceptCode=DB-02-03-03')
  await expect(page.getByRole('heading', { name: '인터넷 연결을 확인해주세요.' })).toBeVisible()
})

test('mobile settings has no horizontal page overflow', async ({ page }) => {
  await page.setViewportSize({ width: 375, height: 812 })
  await api(page, true)
  await page.goto('/settings')
  await expect(page.getByRole('heading', { name: '학습 화면 설정' })).toBeVisible()
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true)
})

test('late settings read during token refresh cannot overwrite a successful save', async ({ page }) => {
  await page.clock.install()
  await api(page, true)
  let refreshes = 0
  await page.route('**/api/v1/auth/refresh', route => {
    refreshes++
    return route.fulfill({ json: { data: { accessToken: 'token-' + refreshes, expiresIn: refreshes === 1 ? 62 : 900 } } })
  })
  let gets = 0
  let releaseOld: (() => void) | undefined
  let oldResponseSent = false
  await page.route('**/api/v1/members/me/settings', async route => {
    if (route.request().method() === 'PUT') return route.fulfill({ json: { data: route.request().postDataJSON() } })
    gets++
    if (gets === 2) await new Promise<void>(resolve => { releaseOld = resolve })
    await route.fulfill({ json: { data: { conceptFilter: 'remaining', statisticsDays: 30 } } })
    if (gets >= 2) oldResponseSent = true
  })
  await page.goto('/settings')
  await expect(page.getByLabel('개념맵 기본 보기')).toHaveValue('remaining')
  await page.getByLabel('개념맵 기본 보기').selectOption('completed')
  await page.clock.fastForward(3_000)
  await expect.poll(() => !!releaseOld).toBe(true)
  await page.getByRole('button', { name: '학습 설정 저장' }).click()
  await expect(page.getByRole('status').filter({ hasText: '학습 설정을 저장' })).toBeVisible()
  releaseOld?.()
  await expect.poll(() => oldResponseSent).toBe(true)
  await expect(page.getByLabel('개념맵 기본 보기')).toHaveValue('completed')
})

test('PWA manifest, install controls and waiting update work in Edge', async ({ page, context, baseURL }) => {
  const workerResponse = await fetch(new URL('/sw.js', baseURL))
  expect(workerResponse.ok).toBe(true)
  const worker = await workerResponse.text()
  const nextCache = 'codeitda-static-integration-next'
  let updated = false
  const server = createServer(async (request, response) => {
    try {
      if (request.url === '/sw.js') {
        response.writeHead(200, { 'Content-Type': 'text/javascript', 'Cache-Control': 'no-store' })
        response.end(updated ? worker.replace(/codeitda-static-[a-f0-9]+/, nextCache) : worker)
        return
      }
      const file = await fetch(new URL(request.url ?? '/', baseURL))
      response.writeHead(file.status, { 'Content-Type': file.headers.get('content-type') ?? 'text/plain' })
      if (file.body) Readable.fromWeb(file.body).pipe(response)
      else response.end()
    } catch {
      response.writeHead(502).end()
    }
  })
  await new Promise<void>(resolve => server.listen(0, '127.0.0.1', resolve))
  const address = server.address()
  if (!address || typeof address === 'string') throw new Error('Local server did not start')
  const origin = 'http://127.0.0.1:' + address.port
  try {
    await api(page, true)
    await page.goto(origin + '/settings')
    await page.evaluate(async () => { await navigator.serviceWorker.ready })
    await page.reload()
    await expect.poll(() => page.evaluate(() => !!navigator.serviceWorker.controller)).toBe(true)
    const cdp = await context.newCDPSession(page)
    const { installabilityErrors } = await cdp.send('Page.getInstallabilityErrors')
    expect(installabilityErrors.filter(error => error.errorId !== 'in-incognito')).toEqual([])
    await expect(page.locator('link[rel=manifest]')).toHaveAttribute('href', '/manifest.webmanifest')

    // Exercise the app's install controls without keeping an OS installation.
    await page.evaluate(() => {
      const install = new Event('beforeinstallprompt', { cancelable: true })
      Object.assign(install, { prompt: async () => {}, userChoice: Promise.resolve({ outcome: 'accepted' }) })
      window.dispatchEvent(install)
    })
    await page.getByRole('button', { name: '앱 설치', exact: true }).click()
    await expect(page.getByText('설치를 요청했습니다.')).toBeVisible()
    await page.evaluate(() => window.dispatchEvent(new Event('appinstalled')))
    await expect(page.getByText('앱 모드로 이용하고 있습니다.')).toBeVisible()

    updated = true
    await page.evaluate(async () => { await (await navigator.serviceWorker.ready).update() })
    const button = page.getByRole('button', { name: '새 버전으로 다시 열기' })
    await expect(button).toBeVisible()
    await Promise.all([page.waitForEvent('framenavigated', frame => frame === page.mainFrame()), button.click()])
    await expect.poll(() => page.evaluate(async () => (await caches.keys()).filter(key => key.startsWith('codeitda-static-'))))
      .toEqual([nextCache])
    await expect(page.getByRole('heading', { name: '학습 화면 설정' })).toBeVisible()
  } finally {
    await page.close()
    server.closeAllConnections()
    await new Promise<void>((resolve, reject) => server.close(error => error ? reject(error) : resolve()))
  }
})
