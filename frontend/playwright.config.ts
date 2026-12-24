import { defineConfig, devices } from '@playwright/test';

/**
 * End-to-end tests against the whole Docker stack (nginx, backend, PostgreSQL, Redis,
 * MailHog): `docker compose up -d --build --wait`, then `npx playwright test`.
 *
 *   E2E_BASE_URL   the frontend (default http://localhost:4300)
 *   E2E_MAILHOG_URL MailHog's API (default http://localhost:8026)
 *   E2E_CHANNEL    a browser installed on the machine, e.g. "chrome", instead of
 *                  Playwright's own Chromium (`npx playwright install chromium`)
 */
export default defineConfig({
  testDir: './e2e',
  testMatch: '**/*.e2e.ts',
  fullyParallel: false,
  workers: 1,
  retries: process.env['CI'] ? 1 : 0,
  timeout: 60_000,
  reporter: process.env['CI'] ? [['github'], ['html', { open: 'never' }]] : [['list'], ['html', { open: 'never' }]],
  use: {
    baseURL: process.env['E2E_BASE_URL'] ?? 'http://localhost:4300',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
    acceptDownloads: true,
  },
  projects: [
    {
      name: 'chromium',
      use: { ...devices['Desktop Chrome'], channel: process.env['E2E_CHANNEL'] || undefined },
    },
  ],
});
