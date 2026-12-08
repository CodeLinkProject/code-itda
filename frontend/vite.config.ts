import { defineConfig, searchForWorkspaceRoot } from 'vite'
import { fileURLToPath } from 'node:url'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    fs: { allow: [searchForWorkspaceRoot(process.cwd()), fileURLToPath(new URL('../database/learning/db-concepts.json', import.meta.url))] },
    proxy: {
      '^/api/v1/mycode/analyses(?:/[0-9]+/reanalyze)?$': {
        target: process.env.CODEITDA_API_TARGET ?? 'http://127.0.0.1:8080',
        proxyTimeout: 930_000,
      },
      '/api': process.env.CODEITDA_API_TARGET ?? 'http://127.0.0.1:8080',
    },
  },
})
