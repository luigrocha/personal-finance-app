import { defineConfig, devices } from '@playwright/test';

/**
 * End-to-end tests against the mock (in-browser, synthetic data) build: no backend needed.
 * Locally you can point to an installed Chrome with PW_CHROME=/path/to/chrome.
 */
/** PW_PORT lets several checkouts run their E2E suites at the same time. */
const PORT = process.env['PW_PORT'] ?? '4300';

export default defineConfig({
  testDir: './e2e',
  fullyParallel: true,
  forbidOnly: !!process.env['CI'],
  retries: process.env['CI'] ? 1 : 0,
  reporter: process.env['CI'] ? [['github'], ['html', { open: 'never' }]] : 'list',
  use: {
    baseURL: `http://localhost:${PORT}`,
    locale: 'es-ES',
    timezoneId: 'America/Sao_Paulo',
    trace: 'retain-on-failure',
  },
  projects: [
    {
      name: 'chromium',
      use: {
        ...devices['Desktop Chrome'],
        launchOptions: process.env['PW_CHROME'] ? { executablePath: process.env['PW_CHROME'] } : {},
      },
    },
    {
      name: 'mobile',
      use: {
        ...devices['Pixel 7'],
        launchOptions: process.env['PW_CHROME'] ? { executablePath: process.env['PW_CHROME'] } : {},
      },
    },
  ],
  webServer: {
    command: `npx ng serve --configuration mock --port ${PORT}`,
    url: `http://localhost:${PORT}`,
    reuseExistingServer: !process.env['CI'],
    timeout: 180_000,
  },
});
