import { defineConfig, devices } from '@playwright/test';

export default defineConfig({
  testDir: 'apps',
  testMatch: '**/e2e/*.spec.ts',
  timeout: 30_000,
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? [['github'], ['html', { open: 'never' }]] : 'list',
  use: { trace: 'retain-on-failure', screenshot: 'only-on-failure' },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
  webServer: [
    {
      command: 'node apps/painel-saude/demo/iniciar.ts',
      url: 'http://localhost:4100/api/status',
      reuseExistingServer: !process.env.CI,
    },
    {
      command: 'node apps/ocr-poka-yoke/servidor.ts',
      url: 'http://localhost:4200/',
      reuseExistingServer: !process.env.CI,
    },
  ],
});
