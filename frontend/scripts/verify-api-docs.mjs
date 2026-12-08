import assert from 'node:assert/strict'
import { chromium } from '@playwright/test'

const origin = new URL(process.env.API_DOCS_ORIGIN ?? 'http://127.0.0.1:8080').origin
assert.ok(['127.0.0.1', 'localhost'].includes(new URL(origin).hostname), 'Local documentation check only')
const browser = await chromium.launch({ channel: 'msedge', headless: true })
try {
  const page = await browser.newPage()
  const externalRequests = []
  page.on('request', request => {
    if (new URL(request.url()).origin !== origin) externalRequests.push(true)
  })
  const errors = []
  page.on('pageerror', () => errors.push(true))
  await page.goto(origin + '/swagger-ui/index.html')
  await page.getByRole('heading', { name: 'CodeItda 개발자 A 구현 API', exact: false }).waitFor()
  await page.locator('.opblock').last().waitFor()
  assert.equal(await page.locator('.opblock').count(), 41, 'All reviewed operations must render')
  const response = await page.request.get(origin + '/v3/api-docs')
  assert.equal(response.status(), 200)
  const spec = await response.json()
  assert.equal(spec.openapi, '3.0.3')
  assert.equal(spec.components.schemas.ConceptDetail.properties.completedAt.nullable, true)
  assert.equal(externalRequests.length, 0, 'Swagger must not contact an external CDN or validator')
  assert.equal(errors.length, 0, 'Swagger must render without JavaScript errors')
  assert.equal(await page.evaluate(() => localStorage.length + sessionStorage.length), 0)
  console.log('swagger_browser=passed operations=41 external_requests=0')
} finally {
  await browser.close()
}
