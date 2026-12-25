import { defineConfig } from '@playwright/test'

export default defineConfig({
  testDir: './e2e',
  testMatch: '**/*.e2e.ts',
  use: {
    baseURL: 'http://localhost:5173',
    channel: 'chrome',
    launchOptions: { executablePath: process.env.CAMPUSRIDE_CHROME_PATH },
  },
})
