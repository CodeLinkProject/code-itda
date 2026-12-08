import { defineConfig, devices } from '@playwright/test'

const port = Number(process.env.CODEITDA_E2E_PORT ?? '4173')
const externalOrigin = process.env.CODEITDA_E2E_ORIGIN
const origin = externalOrigin ?? 'http://127.0.0.1:' + port
if (!['127.0.0.1', 'localhost'].includes(new URL(origin).hostname)) {
  throw new Error('Browser fixtures must run against a local, dedicated environment')
}

export default defineConfig({
  testDir: './e2e', fullyParallel: false, workers: 1,
  timeout: 30_000, reporter: 'list',
  use: { baseURL: origin, ignoreHTTPSErrors: Boolean(externalOrigin), trace: 'off', screenshot: 'only-on-failure' },
  projects: [{ name: 'edge', use: { ...devices['Desktop Edge'], channel: 'msedge' } }],
  webServer: externalOrigin ? undefined : { command: 'npm run preview -- --host 127.0.0.1 --strictPort --bypass-lock --port ' + port, url: origin, reuseExistingServer: false },
})
