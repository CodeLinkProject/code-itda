import { defineConfig, searchForWorkspaceRoot } from 'vite'
import { fileURLToPath } from 'node:url'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    fs: { allow: [searchForWorkspaceRoot(process.cwd()), fileURLToPath(new URL('../database/learning/db-concepts.json', import.meta.url))] },
    proxy: {
      '/api': process.env.CODEITDA_API_TARGET ?? 'http://127.0.0.1:8080',
    },
  },
})
