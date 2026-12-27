const { test, expect } = require('../browser-storage/node_modules/@playwright/test');

test.beforeEach(async ({ page, baseURL }) => {
  await page.route(url => url.origin !== baseURL, route => route.abort());
});

test.afterEach(async ({ page, baseURL }) => {
  const external = (await page.requests()).filter(request => new URL(request.url()).origin !== baseURL);
  expect(external.map(request => new URL(request.url()).origin)).toEqual([]);
  expect(await page.pageErrors()).toEqual([]);
});

// Compose exposes semantic buttons behind its canvas. Send real pointer events at their bounds.
async function pressButton(page, name) {
  const control = page.getByRole('main').getByRole('button', { name, exact: true });
  await expect(control).toBeEnabled();
  await expect(control).toBeInViewport({ ratio: 1 });
  const box = await control.boundingBox();
  await page.mouse.click(box.x + box.width / 2, box.y + box.height / 2);
}

// Disconnect only after the local distribution has delivered its initial resources.
async function disconnect(page) {
  const requests = [];
  page.on('request', request => requests.push(new URL(request.url()).pathname));
  await page.context().setOffline(true);
  await expect.poll(() => page.evaluate(() => navigator.onLine)).toBe(false);
  return requests;
}

const appearance = {
  en: { light: 'Appearance: \u2068Light\u2069', dark: 'Appearance: \u2068Dark\u2069' },
  fa: { light: 'ظاهر: \u2068روشن\u2069', dark: 'ظاهر: \u2068تیره\u2069' },
};

async function capturePaused(page, language, theme) {
  const main = page.getByRole('main');
  const persian = language === 'fa';
  const position = persian ? '\u2066۵۰۰۰\u2069 / \u2066۱۰۰۰۰\u2069 میلی‌ثانیه' : '\u20665000\u2069 / \u206610000\u2069 ms';
  const choice = main.getByRole('button', { name: appearance[language][theme], exact: true });
  await expect(choice).toBeInViewport({ ratio: 1 });
  await expect(main.getByText(persian ? 'مکث‌شده' : 'Paused', { exact: true })).toBeVisible();
  await expect(main.getByText(position, { exact: true })).toBeInViewport({ ratio: 1 });
  await expect(main.getByText('A -> B', { exact: true })).toBeVisible();
  await page.mouse.move(0, 0);
  await page.screenshot({ path: test.info().outputPath(`${language}-${theme}.png`) });
}

for (const target of ['js', 'wasmJs']) {
  const url = `/${target}/productionExecutable/`;

  test(`${target} keyboard navigation keeps localized controls inside one main landmark`, async ({ page }) => {
    await page.goto(url);
    const main = page.getByRole('main');
    const button = name => main.getByRole('button', { name, exact: true });
    await expect(page.getByRole('button', { name: 'Open video lab' })).toBeVisible();
    await expect(main).toHaveCount(1);
    await expect(button('Open video lab')).toBeInViewport({ ratio: 1 });
    await expect(page.locator('html')).toHaveAttribute('lang', 'en');
    await expect(page.locator('html')).toHaveAttribute('dir', 'ltr');

    // First enter the canvas, then traverse the Compose controls with the keyboard.
    await page.keyboard.press('Tab');
    await expect(main.locator('canvas')).toBeFocused();
    await page.keyboard.press('Tab');
    await page.keyboard.press('Enter');
    await expect(button('باز کردن آزمایش ویدیو')).toBeInViewport({ ratio: 1 });
    await expect(page.locator('html')).toHaveAttribute('lang', 'fa');
    await expect(page.locator('html')).toHaveAttribute('dir', 'rtl');

    await page.keyboard.press('Tab');
    await page.keyboard.press('Enter');
    await expect(button(appearance.fa.light)).toBeVisible();
    await page.keyboard.press('Enter');
    await expect(button(appearance.fa.dark)).toBeVisible();
    await page.keyboard.press('Tab');
    await page.keyboard.press('Enter');
    await expect(button('پخش')).toBeDisabled();
    await expect(button('آماده‌سازی نمونه')).toBeEnabled();
    await expect(main.getByText('A -> B', { exact: true })).toBeVisible();

    await page.setViewportSize({ width: 1280, height: 800 });
    await expect(main.locator('canvas')).toHaveCSS('width', '1280px');
    await expect(button('شبیه‌سازی خطای پخش')).toBeInViewport({ ratio: 1 });
    await expect(button(appearance.fa.dark)).toBeInViewport({ ratio: 1 });
  });

  for (const viewport of [{ width: 360, height: 860 }, { width: 1280, height: 800 }]) {
    test(`${target} language and appearance preserve paused playback offline at ${viewport.width}px`, async ({ page }) => {
      await page.setViewportSize(viewport);
      await page.goto(url);
      await pressButton(page, 'Appearance: \u2068System\u2069');
      await pressButton(page, 'Open video lab');
      await pressButton(page, 'Prepare sample');
      await pressButton(page, 'Complete preparation');
      await pressButton(page, 'Play');
      await pressButton(page, 'Advance 5 seconds');
      await pressButton(page, 'Pause');
      await capturePaused(page, 'en', 'light');
      const requests = await disconnect(page);
      await pressButton(page, 'Language: \u2068English\u2069');
      await capturePaused(page, 'fa', 'light');
      await pressButton(page, appearance.fa.light);
      await capturePaused(page, 'fa', 'dark');
      await pressButton(page, 'زبان: \u2068فارسی\u2069');
      await capturePaused(page, 'en', 'dark');
      expect(requests).toEqual([]);
    });
  }

  for (const language of ['en', 'fa']) {
    test.describe(`${target} ${language}`, () => {
      const persian = language === 'fa';
      test.use({ locale: persian ? 'fa-IR' : 'en-US' });

      test('an incomplete catalog replaces localized loading with safe recovery', async ({ page }) => {
        let release;
        const pending = new Promise(resolve => { release = resolve; });
        await page.route('**/ui-strings.json', async route => {
          await pending;
          await route.fulfill({ json: { version: 1, entries: {} } });
        });
        const main = page.getByRole('main');
        const loading = main.getByText(persian ? 'در حال بارگذاری…' : 'Loading…', { exact: true });
        try {
          await page.goto(url);
          await expect(loading).toBeVisible();
        } finally {
          release();
        }
        const recovery = persian ? 'بارگذاری متن‌های ست‌وایز ممکن نشد. برای تلاش دوباره برنامه را باز کنید.'
          : 'SetWise could not load its text. Reopen the app to try again.';
        await expect(main.getByText(recovery, { exact: true })).toBeInViewport({ ratio: 1 });
        await expect(loading).toHaveCount(0);
        await expect(main.getByRole('button')).toHaveCount(0);
      });

      test('a missing preferred font uses the local fallback', async ({ page }) => {
        await page.route('**/vazirmatn.ttf', route => route.fulfill({ status: 404 }));
        await page.goto(url);
        const main = page.getByRole('main');
        const notice = persian ? 'قلم اصلی در دسترس نیست.' : 'The preferred font is unavailable.';
        await expect(main.getByText(notice)).toBeVisible();
        await expect(main.getByRole('button')).toHaveCount(4);
        const fallback = (await page.requests()).find(request => request.url().endsWith('/notosansarabic.ttf'));
        expect(fallback).toBeDefined();
        expect((await fallback.response())?.status()).toBe(200);
        await page.screenshot({ path: test.info().outputPath('fallback.png') });
        const requests = await disconnect(page);
        await pressButton(page, persian ? 'زبان: \u2068فارسی\u2069' : 'Language: \u2068English\u2069');
        await expect(main.getByText(persian ? 'The preferred font is unavailable.' : 'قلم اصلی در دسترس نیست.')).toBeVisible();
        await expect(main.getByRole('button', { name: persian ? 'Open video lab' : 'باز کردن آزمایش ویدیو' })).toBeEnabled();
        expect(requests).toEqual([]);
      });

      test('loss of both fonts exposes readable native recovery inside main', async ({ page }) => {
        await page.route('**/*.ttf', route => route.fulfill({ status: 404 }));
        await page.goto(url);
        const alert = page.getByRole('main').getByRole('alert');
        await expect(alert).toBeInViewport({ ratio: 1 });
        await expect(alert).toHaveAttribute('lang', language);
        await expect(alert).toHaveAttribute('dir', persian ? 'rtl' : 'ltr');
        await expect(alert).toContainText(persian ? 'بارگذاری قلم‌های ست‌وایز ممکن نشد.' : 'SetWise could not load its fonts.');
        expect(await alert.evaluate(el => el.scrollWidth <= el.clientWidth && el.scrollHeight <= el.clientHeight)).toBe(true);
        await page.screenshot({ path: test.info().outputPath('recovery.png') });
      });
    });
  }
}
