import { defineConfig } from '@playwright/test'
import { existsSync } from 'node:fs'
import { join } from 'node:path'

const localChrome = join(process.env.PROGRAMFILES || '', 'Google/Chrome/Application/chrome.exe')
const localEdge = join(process.env['PROGRAMFILES(X86)'] || '', 'Microsoft/Edge/Application/msedge.exe')
const localChannel = !process.env.CI && existsSync(localChrome) ? 'chrome'
  : (!process.env.CI && existsSync(localEdge) ? 'msedge' : undefined)

export default defineConfig({
  testDir: './tests/e2e',
  timeout: 30_000,
  use: {
    baseURL: 'http://127.0.0.1:5173',
    trace: 'retain-on-failure',
    channel: localChannel,
  },
  webServer: {
    command: 'npm run dev -- --host 127.0.0.1',
    url: 'http://127.0.0.1:5173',
    reuseExistingServer: true,
    timeout: 60_000,
  },
})
