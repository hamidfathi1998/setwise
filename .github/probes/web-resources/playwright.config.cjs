const { defineConfig } = require('../browser-storage/node_modules/@playwright/test');
const path = require('node:path');

if (!process.env.CHROME_BIN) throw new Error('Set CHROME_BIN to an installed Chrome executable');

const origin = 'http://127.0.0.1:8767';
const build = path.resolve('webApp/build');

module.exports = defineConfig({
  forbidOnly: true,
  workers: 1,
  timeout: 60_000,
  expect: { timeout: 15_000 },
  outputDir: path.join(build, 'reports/web-resources'),
  reporter: [
    ['list'],
    ['junit', { outputFile: path.join(build, 'test-results/web-resources/TEST-resources.xml') }],
  ],
  use: {
    baseURL: origin,
    launchOptions: { executablePath: process.env.CHROME_BIN, chromiumSandbox: true },
    locale: 'en-US',
    viewport: { width: 360, height: 780 },
    screenshot: 'only-on-failure',
  },
  webServer: {
    command: 'python3 -m http.server 8767 --bind 127.0.0.1',
    cwd: path.join(build, 'dist'),
    url: origin,
  },
});
