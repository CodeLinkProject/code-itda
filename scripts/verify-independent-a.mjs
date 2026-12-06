import assert from 'node:assert/strict'
import { randomUUID } from 'node:crypto'
import { writeFile, mkdir } from 'node:fs/promises'

const base = 'http://127.0.0.1:5173/api/v1'
const email = 'independent-check-' + randomUUID() + '@example.invalid'
const password = 'LocalCheck!' + randomUUID()
async function call(path, { method = 'GET', body, token, cookie, status = 200 } = {}) {
  const response = await fetch(base + path, { method, headers: { 'Content-Type': 'application/json', 'X-CodeItda-Request': 'web', ...(token ? { Authorization: 'Bearer ' + token } : {}), ...(cookie ? { Cookie: cookie } : {}) }, ...(body ? { body: JSON.stringify(body) } : {}) })
  assert.equal(response.status, status, 'Unexpected response for ' + path)
  const payload = response.status === 204 ? null : await response.json()
  return { response, data: payload?.data, error: payload?.code ? { code: payload.code, message: payload.message } : null }
}
await call('/auth/signup', { method: 'POST', body: { email, password, nickname: 'independent-check' }, status: 201 })
const login = await call('/auth/login', { method: 'POST', body: { email, password } })
let token = login.data.accessToken
let cookie = login.response.headers.get('set-cookie').split(';')[0]
const rotated = await call('/auth/refresh', { method: 'POST', cookie })
const rotatedToken = rotated.data.accessToken
const sid = access => JSON.parse(Buffer.from(access.split('.')[1], 'base64url').toString()).sid
assert.equal(typeof sid(rotatedToken), 'string')
assert.equal(sid(rotatedToken), sid(token))
assert.equal((await call('/members/me', { token: rotatedToken })).data.email, email)
await call('/auth/refresh', { method: 'POST', cookie, status: 401 })
await call('/members/me', { token: rotatedToken, status: 401 })
const fresh = await call('/auth/login', { method: 'POST', body: { email, password } })
token = fresh.data.accessToken
cookie = fresh.response.headers.get('set-cookie').split(';')[0]
try {
  assert.deepEqual((await call('/members/me/settings', { token })).data, { conceptFilter: 'all', statisticsDays: 90 })
  const chosen = { conceptFilter: 'completed', statisticsDays: 365 }
  await call('/members/me/settings', { method: 'PUT', token, body: chosen })
  assert.deepEqual((await call('/members/me/settings', { token })).data, chosen)
  await call('/members/me/settings', { method: 'PUT', token, body: { conceptFilter: 'all', statisticsDays: 90 } })
  const subjects = (await call('/subjects', { token })).data
  const map = (await call('/subjects/' + subjects[0].subjectId + '/concept-map', { token })).data
  assert.equal(map.totalConcepts, 30)
  assert.equal((await call('/no-such-resource', { token, status: 404 })).error.code, 'RESOURCE_NOT_FOUND')
  const wrongMethod = await call('/subjects', { token, method: 'DELETE', status: 405 })
  assert.equal(wrongMethod.error.code, 'METHOD_NOT_ALLOWED')
  assert.ok(wrongMethod.response.headers.get('allow'))
} finally { await call('/auth/logout', { method: 'POST', cookie, status: 204 }) }
await call('/members/me', { token, status: 401 })
const result = 'independent_a_smoke=passed; refresh_rotation=true; session_key_stable=true; replay_revokes_session=true; settings_saved=true; defaults_restored=true; concepts=30; api_404_405_contract=true; logout_verified=true\n'
await mkdir(new URL('../logs/', import.meta.url), { recursive: true })
await writeFile(new URL('../logs/independent-a-smoke.result.txt', import.meta.url), result)
process.stdout.write(result)
