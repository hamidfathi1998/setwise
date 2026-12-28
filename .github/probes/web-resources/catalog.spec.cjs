const { test, expect } = require('../browser-storage/node_modules/@playwright/test');

// Only requests served by the in-process media fixture may target another origin.
const interceptedMedia = new WeakSet();

test.beforeEach(async ({ page, baseURL }) => {
  await page.route(url => url.origin !== baseURL, route => route.abort());
});

test.afterEach(async ({ page, baseURL }) => {
  const external = (await page.requests()).filter(request =>
    new URL(request.url()).origin !== baseURL && !interceptedMedia.has(request));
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

const languages = { en: 'Language: \u2068English\u2069', fa: 'زبان: \u2068فارسی\u2069' };

// Independent reader/writer on the page's real origin. Wait for commit, not request success.
async function preference(page, key, value) {
  return page.evaluate(({ key, value }) => new Promise((resolve, reject) => {
    const open = indexedDB.open('setwise-preferences', 1);
    open.onupgradeneeded = () => open.result.createObjectStore('preferences');
    open.onerror = () => reject(open.error);
    open.onsuccess = () => {
      const transaction = open.result.transaction('preferences', value === undefined ? 'readonly' : 'readwrite');
      const store = transaction.objectStore('preferences');
      const request = value === undefined ? store.get(key) : store.put(value, key);
      transaction.oncomplete = () => resolve(request.result);
      transaction.onabort = () => reject(transaction.error);
      open.result.close();
    };
  }), { key, value });
}

async function abortNextWrite(page) {
  await page.evaluate(() => {
    const original = IDBObjectStore.prototype.put;
    IDBObjectStore.prototype.put = function (...args) {
      IDBObjectStore.prototype.put = original;
      const request = original.apply(this, args);
      request.addEventListener('success', () => this.transaction.abort());
      return request;
    };
  });
}

// Each explicit load or retry permits exactly one local response. Hold it for any in-flight checks.
async function requestInvalidSample(page, baseURL, button, whilePreparing) {
  const sample = 'https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.mp4';
  let release;
  const pending = new Promise(resolve => { release = resolve; });
  await page.route(sample, async route => {
    interceptedMedia.add(route.request());
    await pending;
    await route.fulfill({
      headers: { 'Access-Control-Allow-Origin': baseURL },
      contentType: 'video/mp4', body: 'invalid media fixture',
    });
  }, { times: 1 });
  try {
    const [request] = await Promise.all([page.waitForRequest(sample), pressButton(page, button)]);
    expect(request.resourceType()).toBe('media');
    if (whilePreparing) await whilePreparing();
  } finally {
    release();
  }
}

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
  // Pointer feedback is painted inside the canvas, beyond CSS animation controls.
  let previous;
  let identical = 0;
  await expect.poll(async () => {
    const frame = await page.screenshot({ path: test.info().outputPath(`${language}-${theme}.png`) });
    identical = previous?.equals(frame) ? identical + 1 : 1;
    previous = frame;
    return identical;
  }).toBe(3);
}

for (const target of ['js', 'wasmJs']) {
  const url = `/${target}/productionExecutable/`;

  test(`${target} restores the override before the first status and shares it across browser targets`, async ({ page }) => {
    await page.goto(url);
    await expect(page.getByRole('button', { name: languages.en })).toBeVisible();
    expect(await preference(page, 'language')).toBeUndefined();
    await preference(page, 'appearance', 'dark');
    await pressButton(page, languages.en);
    await expect.poll(() => preference(page, 'language')).toBe('fa');
    await page.addInitScript(() => {
      window.firstLanguages = [];
      new MutationObserver(() => {
        const status = document.querySelector('main [role=status]');
        if (status) window.firstLanguages.push(status.lang);
        if (document.querySelector('main [role=button]')) window.firstLanguages.push(document.documentElement.lang);
      }).observe(document, { childList: true, subtree: true, attributes: true });
    });
    for (const destination of [url, target === 'js' ? '/wasmJs/productionExecutable/' : '/js/productionExecutable/']) {
      await page.goto(destination);
      await expect(page.getByRole('button', { name: languages.fa })).toBeVisible();
      await expect(page.locator('html')).toHaveAttribute('dir', 'rtl');
      expect(await page.evaluate(() => [...new Set(window.firstLanguages)])).toEqual(['fa']);
      expect(await preference(page, 'appearance')).toBe('dark');
    }
    await pressButton(page, languages.fa);
    await expect.poll(() => preference(page, 'language')).toBe('en');
    await page.reload();
    await expect(page.getByRole('button', { name: languages.en })).toBeVisible();
    await expect(page.locator('html')).toHaveAttribute('dir', 'ltr');
  });

  test(`${target} corrupt storage follows system changes until an explicit selection`, async ({ page }) => {
    await page.goto(`${url}styles.css`);
    const invalid = { tag: 'fa' };
    await preference(page, 'language', invalid);
    await page.goto(url);
    await expect(page.getByText('Couldn’t load your language preference.', { exact: false })).toBeVisible();
    await pressButton(page, 'Open video lab');
    const changeLocale = tag => page.evaluate(value => {
      Object.defineProperty(navigator, 'language', { configurable: true, value });
      window.dispatchEvent(new Event('languagechange'));
    }, tag);
    await changeLocale('fa-AF');
    await expect(page.getByRole('button', { name: 'آماده‌سازی نمونه' })).toBeEnabled();
    await expect(page.getByText('زبان انتخابی شما خوانده نشد.', { exact: false })).toBeVisible();
    expect(await preference(page, 'language')).toEqual(invalid);
    await pressButton(page, languages.fa);
    await expect.poll(() => preference(page, 'language')).toBe('en');
    await changeLocale('fa-IR');
    await expect(page.getByRole('button', { name: 'Prepare sample' })).toBeEnabled();
    await expect(page.getByText('Couldn’t load your language preference.', { exact: false })).toHaveCount(0);
  });

  test(`${target} denied IndexedDB keeps the in-session language and offers a working retry`, async ({ page }) => {
    await page.addInitScript(() => {
      const database = window.indexedDB;
      Object.defineProperty(window, 'indexedDB', {
        get() {
          if (window.allowStorage) return database;
          throw new DOMException('synthetic denial', 'SecurityError');
        },
      });
    });
    await page.goto(url);
    await expect(page.getByText('Couldn’t load your language preference.', { exact: false })).toBeVisible();
    await pressButton(page, languages.en);
    await expect(page.getByText('زبان ذخیره نشد.', { exact: false })).toBeVisible();
    await expect(page.getByRole('button', { name: 'باز کردن آزمایش ویدیو' })).toBeEnabled();
    await page.evaluate(() => { window.allowStorage = true; });
    await pressButton(page, 'تلاش دوباره برای ذخیرهٔ زبان');
    await expect.poll(() => preference(page, 'language')).toBe('fa');
    await expect(page.getByText('زبان ذخیره نشد.', { exact: false })).toHaveCount(0);
  });

  test(`${target} a failed schema creation rolls back and the next selection can create it`, async ({ page }) => {
    await page.addInitScript(() => {
      const create = IDBDatabase.prototype.createObjectStore;
      IDBDatabase.prototype.createObjectStore = function (...args) {
        IDBDatabase.prototype.createObjectStore = create;
        create.apply(this, args);
        throw new DOMException('synthetic upgrade failure', 'InvalidStateError');
      };
    });
    await page.goto(url);
    await expect(page.getByText('Couldn’t load your language preference.', { exact: false })).toBeVisible();
    await expect.poll(() => page.evaluate(async () =>
      (await indexedDB.databases()).some(db => db.name === 'setwise-preferences'))).toBe(false);
    await pressButton(page, languages.en);
    await expect.poll(() => preference(page, 'language')).toBe('fa');
  });

  test(`${target} a real transaction abort after put success keeps the last committed value`, async ({ page }) => {
    await page.goto(`${url}styles.css`);
    await preference(page, 'language', 'fa');
    await page.goto(url);
    await expect(page.getByRole('button', { name: languages.fa })).toBeVisible();
    await abortNextWrite(page);
    await pressButton(page, languages.fa);
    await expect(page.getByText('Couldn’t save this language.', { exact: false })).toBeVisible();
    expect(await preference(page, 'language')).toBe('fa');
    await pressButton(page, 'Retry saving language');
    await expect.poll(() => preference(page, 'language')).toBe('en');
    await expect(page.getByRole('button', { name: 'Retry saving language' })).toHaveCount(0);
  });

  test(`${target} a timed-out queued write cannot commit after its caller is cancelled`, async ({ page }) => {
    await page.goto(url);
    await expect(page.getByRole('button', { name: languages.en })).toBeVisible();
    // Hold a real transaction ahead of the application write until the cancellation path runs.
    await page.evaluate(() => new Promise((resolve, reject) => {
      const open = indexedDB.open('setwise-preferences', 1);
      open.onerror = () => reject(open.error);
      open.onsuccess = () => {
        const tx = open.result.transaction('preferences', 'readwrite');
        const store = tx.objectStore('preferences');
        window.keepBusy = true;
        const hold = () => {
          if (window.keepBusy) store.get('language').onsuccess = hold;
        };
        hold();
        open.result.close();
        resolve();
      };
    }));
    try {
      await pressButton(page, languages.en);
      await expect(page.getByText('زبان ذخیره نشد.', { exact: false })).toBeVisible();
    } finally {
      await page.evaluate(() => { window.keepBusy = false; });
    }
    expect(await preference(page, 'language')).toBeUndefined();
    await pressButton(page, 'تلاش دوباره برای ذخیرهٔ زبان');
    await expect.poll(() => preference(page, 'language')).toBe('fa');
  });

  test(`${target} startup indicator follows motion and color preferences before Compose mounts`, async ({ page }) => {
    let release;
    const pending = new Promise(resolve => { release = resolve; });
    // Let the document load (which starts SVG animation) but hold the renderer download.
    await page.route(`${url}*.wasm`, async route => {
      await pending;
      await route.continue();
    });
    const main = page.getByRole('main');
    const arc = main.locator('svg circle:last-child');
    // Measure rendered transforms, including SVG animations that bypass CSS.
    const rotations = () => arc.evaluate(async circle => {
      const angles = new Set();
      for (let frame = 0; frame < 6; frame++) {
        await new Promise(requestAnimationFrame);
        const { a, b } = circle.getCTM();
        angles.add(Math.atan2(b, a));
      }
      return angles.size;
    });
    try {
      await page.emulateMedia({ reducedMotion: 'reduce', colorScheme: 'dark' });
      await page.goto(url);
      await expect(arc).toBeInViewport({ ratio: 1 });
      expect(await rotations()).toBe(1);
      await expect(main).toHaveCSS('background-color', 'rgb(32, 42, 53)');
      await expect(arc).toHaveCSS('stroke', 'rgb(0, 200, 135)');
      await page.emulateMedia({ reducedMotion: 'no-preference', colorScheme: 'light' });
      await expect(main).toHaveCSS('background-color', 'rgb(243, 247, 245)');
      await expect(arc).toHaveCSS('stroke', 'rgb(0, 121, 86)');
      expect(await rotations()).toBeGreaterThan(1);
      await page.emulateMedia({ reducedMotion: 'reduce' });
      expect(await rotations()).toBe(1);
    } finally {
      release();
    }
    await expect(main.getByRole('button', { name: 'Open video lab' })).toBeVisible();
    await expect(arc).toHaveCount(0);
  });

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

  test(`${target} language updates the same HTML video while metadata is pending`, async ({ page, baseURL }) => {
    await page.setViewportSize({ width: 1280, height: 1000 });
    const main = page.getByRole('main');
    const video = main.locator('video');
    await page.goto(url);
    await pressButton(page, 'Open real playback lab');
    await requestInvalidSample(page, baseURL, 'Load HTTPS sample', async () => {
      await expect(video).toHaveAttribute('lang', 'en');
      await expect(video).toHaveAttribute('aria-label', 'Flower sample video; unmirrored picture');
      const original = await video.elementHandle();
      await pressButton(page, 'Language: \u2068English\u2069');
      await expect(main.getByText('در حال آماده‌سازی ویدیو', { exact: true })).toBeVisible();
      await expect(video).toHaveAttribute('lang', 'fa');
      await expect(video).toHaveAttribute('aria-label', 'ویدیوی نمونهٔ گل؛ تصویر بدون آینه‌سازی');
      await expect(video).toHaveAttribute('dir', 'ltr');
      expect(await video.evaluate((current, first) => current === first, original)).toBe(true);
    });
    await expect(main.getByText('این رسانه قابل پخش نیست.', { exact: true })).toBeVisible();
    await expect(video).toHaveCount(0);
    await expect(main.getByRole('button', { name: 'تلاش دوباره', exact: true })).toBeEnabled();
    await pressButton(page, 'زبان: \u2068فارسی\u2069');
    await expect(main.getByText('This media cannot be played.', { exact: true })).toBeVisible();
  });

  test(`${target} playback and language save retries are independent`, async ({ page, baseURL }) => {
    await page.setViewportSize({ width: 1280, height: 1200 });
    await page.goto(url);
    await pressButton(page, 'Open real playback lab');
    await requestInvalidSample(page, baseURL, 'Load HTTPS sample');
    const main = page.getByRole('main');
    await expect(main.getByText('This media cannot be played.', { exact: true })).toBeVisible();
    await abortNextWrite(page);
    await pressButton(page, languages.en);
    const saveError = main.getByText('زبان ذخیره نشد.');
    const mediaError = main.getByText('این رسانه قابل پخش نیست.', { exact: true });
    const saveRetry = 'تلاش دوباره برای ذخیرهٔ زبان';
    const mediaRetry = 'تلاش دوباره';
    await expect(saveError).toBeVisible();
    await expect(mediaError).toBeVisible();
    await requestInvalidSample(page, baseURL, mediaRetry, async () => {
      await expect(main.getByText('در حال آماده‌سازی ویدیو', { exact: true })).toBeVisible();
      await expect(mediaError).toHaveCount(0);
      await expect(saveError).toBeVisible();
      await expect(main.getByRole('button', { name: saveRetry, exact: true })).toBeEnabled();
    });
    await expect(mediaError).toBeVisible();
    expect(await preference(page, 'language')).toBeUndefined();
    await pressButton(page, saveRetry);
    await expect.poll(() => preference(page, 'language')).toBe('fa');
    await expect(saveError).toHaveCount(0);
    await expect(main.getByRole('button', { name: saveRetry, exact: true })).toHaveCount(0);
    await expect(mediaError).toBeVisible();
    await expect(main.getByRole('button', { name: mediaRetry, exact: true })).toBeEnabled();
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

      test('a pending font shows a static localized status before the first controls', async ({ page }) => {
        await page.emulateMedia({ reducedMotion: 'reduce', colorScheme: 'light' });
        let release;
        const pending = new Promise(resolve => { release = resolve; });
        await page.route('**/vazirmatn.ttf', async route => {
          await pending;
          await route.continue();
        });
        const main = page.getByRole('main');
        const status = main.getByRole('status');
        try {
          await Promise.all([page.waitForRequest('**/vazirmatn.ttf'), page.goto(url)]);
          await expect(status).toBeInViewport({ ratio: 1 });
          await expect(status).toHaveAttribute('lang', language);
          await expect(status).toHaveAttribute('dir', persian ? 'rtl' : 'ltr');
          await expect(status).toHaveText(persian ? 'در حال بارگذاری…' : 'Loading…');
          await expect(status).toHaveCSS('font-family', /system-ui/);
          await expect(main.getByRole('button')).toHaveCount(0);
          for (const colorScheme of ['light', 'dark']) {
            await page.emulateMedia({ reducedMotion: 'reduce', colorScheme });
            await expect(main).toHaveCSS('background-color', colorScheme === 'light' ? 'rgb(243, 247, 245)' : 'rgb(32, 42, 53)');
            await expect(status).toHaveCSS('color', colorScheme === 'light' ? 'rgb(23, 44, 42)' : 'rgb(244, 247, 250)');
            expect(await status.evaluate(el => el.scrollWidth <= el.clientWidth && el.scrollHeight <= el.clientHeight)).toBe(true);
            const first = await page.screenshot({ path: test.info().outputPath(`loading-${colorScheme}.png`) });
            await page.evaluate(async () => {
              for (let frame = 0; frame < 6; frame++) await new Promise(requestAnimationFrame);
            });
            expect(first.equals(await page.screenshot())).toBe(true);
          }
        } finally {
          release();
        }
        await expect(main.getByRole('button', { name: persian ? 'باز کردن آزمایش ویدیو' : 'Open video lab' })).toBeEnabled();
        await expect(status).toHaveCount(0);
      });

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
          // Wait for the catalog-only loading state, even when the font status has the same text.
          await expect(main.getByRole('status')).toHaveCount(0);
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
        await expect(page.getByRole('status')).toHaveCount(0);
        await expect(alert).toHaveAttribute('lang', language);
        await expect(alert).toHaveAttribute('dir', persian ? 'rtl' : 'ltr');
        await expect(alert).toHaveText(persian ? 'بارگذاری قلم‌های ست‌وایز ممکن نشد. برای تلاش دوباره برنامه را باز کنید.'
          : 'SetWise could not load its fonts. Reopen the app to try again.');
        const fits = () => alert.evaluate(el => el.scrollWidth <= el.clientWidth && el.scrollHeight <= el.clientHeight);
        expect(await fits()).toBe(true);
        await page.screenshot({ path: test.info().outputPath('recovery.png') });

        await page.addStyleTag({ content: 'html { font-size: 200% }' });
        await expect(alert).toHaveCSS('font-size', '32px');
        expect(await fits()).toBe(true);
        await page.emulateMedia({ colorScheme: 'dark' });
        await expect(alert).toHaveCSS('color', 'rgb(244, 247, 250)');
        await page.screenshot({ path: test.info().outputPath('recovery-large.png') });

        // With less room than the message, Tab and End must reach the final instruction.
        await page.setViewportSize({ width: 320, height: 180 });
        await expect(alert).toBeInViewport({ ratio: 1 });
        expect(await alert.evaluate(el => el.scrollWidth <= el.clientWidth && el.scrollHeight > el.clientHeight)).toBe(true);
        for (let i = 0; i < 3 && !await alert.evaluate(el => el === document.activeElement); i++) {
          await page.keyboard.press('Tab');
        }
        await expect(alert).toBeFocused();
        await expect(alert).toHaveCSS('outline-style', 'solid');
        await page.keyboard.press('End');
        await expect.poll(() => alert.evaluate(el => el.scrollHeight - el.clientHeight - el.scrollTop)).toBeLessThan(1);
        await page.screenshot({ path: test.info().outputPath('recovery-end.png') });
        await page.keyboard.press('Home');
        await expect.poll(() => alert.evaluate(el => el.scrollTop)).toBe(0);
      });
    });
  }
}
