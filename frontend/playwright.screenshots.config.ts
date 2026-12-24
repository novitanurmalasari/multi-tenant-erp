import { defineConfig, devices } from '@playwright/test';

/** Takes the README screenshots (docs/screenshots) from a running stack: `npm run screenshots`. */
export default defineConfig({
  testDir: './e2e',
  testMatch: '**/*.shot.ts',
  workers: 1,
  timeout: 120_000,
  reporter: 'list',
  use: {
    baseURL: process.env['E2E_BASE_URL'] ?? 'http://localhost:4300',
    viewport: { width: 1280, height: 800 },
    deviceScaleFactor: 1,
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'], viewport: { width: 1280, height: 800 }, channel: process.env['E2E_CHANNEL'] || undefined } }],
});
