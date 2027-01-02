import { defineConfig } from '@playwright/test';

export default defineConfig({
  testDir: './e2e',
  workers: 1,
  timeout: 60000,
  expect: { timeout: 15000 },
  use: {
    baseURL: 'http://127.0.0.1:4300',
    launchOptions: { executablePath: process.env['CHROMIUM_BIN'], args: ['--disable-gpu'] },
    reducedMotion: 'reduce',
  },
  webServer: [
    {
      command:
        'java -jar ../backend/target/app.jar --server.address=127.0.0.1 --spring.profiles.active=demo --spring.datasource.url=jdbc:h2:mem:e2e',
      url: 'http://127.0.0.1:8080/api/public/club',
      timeout: 120000,
      reuseExistingServer: process.env['TSZ_REUSE_DEMO'] === 'true',
    },
    {
      command: 'npm start -- --host 127.0.0.1 --port 4300',
      url: 'http://127.0.0.1:4300',
      timeout: 120000,
      reuseExistingServer: process.env['TSZ_REUSE_DEMO'] === 'true',
    },
  ],
});
