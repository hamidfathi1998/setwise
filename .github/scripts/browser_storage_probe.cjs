'use strict';

// A reproducible feasibility experiment, not the production persistence adapter.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const http = require('node:http');
const crypto = require('node:crypto');
const { performance } = require('node:perf_hooks');
const playwrightModule = process.env.SW_STORAGE_PLAYWRIGHT_MODULE || path.resolve(__dirname, '../probes/browser-storage/node_modules/@playwright/test');
const { chromium } = require(playwrightModule);

(async () => {
  const repo = path.resolve(__dirname, '../..');
  const fixture = path.join(repo, '.github/probes/browser-storage');
  const output = path.resolve(process.argv[2] || '');
  if (!process.argv[2] || output === repo || output.startsWith(repo + path.sep)) throw Error('Pass a fresh output directory outside the repository');
  if (fs.existsSync(output)) throw Error('Output must be new; preserve previous evidence');
  if (!process.env.CHROME_BIN || !fs.existsSync(process.env.CHROME_BIN)) throw Error('Set CHROME_BIN to an installed Chrome executable');
  fs.mkdirSync(output, { recursive: true });
  const result = { startedAt: new Date().toISOString(), node: process.version,
    playwright: require(playwrightModule + '/package.json').version, checks: [], pageErrors: [], fixtureSha256: {},
    security: { chromiumSandbox: true, ignoreHTTPSErrors: false, origin: 'dedicated loopback only', indexedDbDoubles: false },
    scope: 'Native IndexedDB feasibility; no production Kotlin adapter or product coverage claim' };
  for (const relative of ['.github/probes/browser-storage/fixture.html', '.github/probes/browser-storage/indexeddb.js',
    '.github/probes/browser-storage/package.json', '.github/probes/browser-storage/package-lock.json', '.github/scripts/browser_storage_probe.cjs']) {
    result.fixtureSha256[relative] = crypto.createHash('sha256').update(fs.readFileSync(path.join(repo, relative))).digest('hex');
  }
  const save = () => fs.writeFileSync(path.join(output, 'result.json'), JSON.stringify(result, null, 2) + '\n');
  const server = http.createServer((request, response) => {
    const name = request.url === '/' ? 'fixture.html' : request.url === '/indexeddb.js' ? 'indexeddb.js' : null;
    if (!name) { response.writeHead(404); response.end(); return; }
    response.writeHead(200, { 'Content-Type': name.endsWith('.js') ? 'text/javascript' : 'text/html; charset=utf-8',
      'Cache-Control': 'no-store', 'Referrer-Policy': 'no-referrer' });
    response.end(fs.readFileSync(path.join(fixture, name)));
  });
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  const origin = `http://127.0.0.1:${server.address().port}`;
  result.origin = origin;
  const database = 'sw012-' + crypto.randomUUID();
  result.databasePrefix = database;
  let context;
  let privateBrowser;
  let page;
  let original;
  const launchOptions = { executablePath: process.env.CHROME_BIN, headless: true, chromiumSandbox: true };
  const launchNormal = () => chromium.launchPersistentContext(path.join(output, 'normal-profile'), launchOptions);
  const visit = async owner => {
    const tab = await owner.newPage();
    tab.on('pageerror', error => result.pageErrors.push(String(error)));
    await tab.goto(origin);
    await tab.waitForFunction(() => !!window.storageProbe);
    return tab;
  };
  const check = async (name, work) => {
    const start = performance.now();
    const entry = { name, startedAt: new Date().toISOString() };
    result.checks.push(entry);
    save();
    try { entry.observation = await work(); entry.passed = true; }
    catch (error) { entry.passed = false; entry.failure = String(error); throw error; }
    finally { entry.elapsedSeconds = (performance.now() - start) / 1000; save(); }
  };
  try {
    context = await launchNormal();
    result.browser = context.browser().version();
    page = await visit(context);
    await check('secure-context-and-storage-estimate', async () => {
      const observed = await page.evaluate(async () => ({ secure: isSecureContext, indexedDb: typeof indexedDB.open === 'function',
        estimate: await navigator.storage.estimate(), persistedBefore: await navigator.storage.persisted(),
        persistRequested: await navigator.storage.persist(), persistedAfter: await navigator.storage.persisted() }));
      assert.equal(observed.secure, true); assert.equal(observed.indexedDb, true);
      assert.ok(observed.estimate.quota > 0); assert.equal(typeof observed.persistRequested, 'boolean');
      assert.equal(observed.persistRequested, observed.persistedAfter);
      return observed;
    });
    await check('version-one-seed-and-atomic-migration', async () => {
      await page.evaluate(name => storageProbe.seedVersionOne(name), database);
      const v1 = await page.evaluate(name => storageProbe.inspect(name, 1), database);
      original = await page.evaluate(name => storageProbe.inspect(name), database);
      assert.equal(v1.version, 1); assert.equal(original.version, 2);
      assert.equal(original.rows.programMetadata[0].title, v1.rows.programMetadata[0].title);
      assert.equal(original.rows.sessionLogs[0].recordedAt, '2026-12-07T00:00:00Z');
      assert.equal(original.rows.sessionLogs[0].weightKg, '12.5');
      assert.equal(original.rows.sessionLogs[0].schemaVersion, 2);
      assert.deepEqual(original.indexes.programMetadata, ['byAccount']);
      assert.deepEqual(original.rows.preferences, []);
      return { from: v1.version, to: original.version, originalValuesPreserved: true };
    });
    await check('tab-reload-retains-committed-records', async () => {
      await page.reload(); await page.waitForFunction(() => !!window.storageProbe);
      assert.deepEqual(await page.evaluate(name => storageProbe.inspect(name), database), original);
      return { preserved: true };
    });
    await check('tab-close-and-reopen-retains-records', async () => {
      await page.close(); page = await visit(context);
      assert.deepEqual(await page.evaluate(name => storageProbe.inspect(name), database), original);
      return { preserved: true };
    });
    await check('normal-browser-process-restart-retains-records', async () => {
      await context.close(); context = await launchNormal(); page = await visit(context);
      assert.deepEqual(await page.evaluate(name => storageProbe.inspect(name), database), original);
      return { preserved: true, shutdown: 'normal browser/context close; not abrupt power loss' };
    });
    await check('duplicate-key-aborts-all-writes', async () => {
      const error = await page.evaluate(async name => { try { await storageProbe.duplicateAbort(name); return null; } catch (e) { return e.name; } }, database);
      assert.equal(error, 'ConstraintError');
      assert.deepEqual(await page.evaluate(name => storageProbe.inspect(name), database), original);
      return { error, companionWriteRolledBack: true };
    });
    await check('migration-abort-preserves-version-one-schema-and-data', async () => {
      const name = database + '-rollback';
      await page.evaluate(name => storageProbe.seedVersionOne(name), name);
      const before = await page.evaluate(name => storageProbe.inspect(name, 1), name);
      const error = await page.evaluate(async name => { try { await storageProbe.migrate(name, true); return null; } catch (e) { return e.name; } }, name);
      assert.equal(error, 'AbortError');
      assert.deepEqual(await page.evaluate(name => storageProbe.inspect(name, 1), name), before);
      assert.equal(await page.evaluate(name => storageProbe.migrate(name), name), 2);
      return { error, rolledBackSchemaAndData: true, laterRetryVersion: 2 };
    });
    await check('blocked-upgrade-resumes-after-old-tab-closes', async () => {
      const name = database + '-blocked';
      await page.evaluate(name => storageProbe.seedVersionOne(name), name);
      await page.evaluate(name => storageProbe.holdVersionOne(name), name);
      const other = await visit(context);
      await other.evaluate(name => { window.upgrade = storageProbe.migrate(name); }, name);
      await other.waitForFunction(() => storageProbe.events.includes('blocked'));
      await page.waitForFunction(() => storageProbe.events.includes('versionchange-held-for-test'));
      await page.evaluate(() => storageProbe.releaseHeld());
      assert.equal(await other.evaluate(() => window.upgrade), 2);
      await other.close();
      return { blockedEvent: true, oldConnectionReceivedVersionchange: true, resumedVersion: 2 };
    });
    await check('old-client-cannot-downgrade-or-delete-new-schema', async () => {
      const error = await page.evaluate(async name => { try { await storageProbe.oldClient(name); return null; } catch (e) { return e.name; } }, database);
      assert.equal(error, 'VersionError');
      assert.deepEqual(await page.evaluate(name => storageProbe.inspect(name), database), original);
      return { error, noAutomaticReset: true };
    });
    await check('accounts-with-identical-record-ids-stay-separated', async () => {
      await page.evaluate(name => storageProbe.putAccount(name, 'fixture-b'), database);
      const a = await page.evaluate(name => storageProbe.readAccount(name, 'fixture-a'), database);
      const b = await page.evaluate(name => storageProbe.readAccount(name, 'fixture-b'), database);
      assert.equal(a.sessionLogs.length, 1); assert.equal(b.sessionLogs.length, 1);
      assert.equal(a.programMetadata[0].title, original.rows.programMetadata[0].title);
      assert.equal(b.programMetadata[0].title, 'fixture-b');
      return { sameIds: true, accountsReturned: ['fixture-a', 'fixture-b'], boundary: 'data partitioning, not server authorization' };
    });
    await check('language-and-theme-writes-do-not-overwrite-workouts', async () => {
      const before = await page.evaluate(name => storageProbe.inspect(name), database);
      for (const [language, appearance] of [['en', 'light'], ['fa', 'dark'], ['fa', 'system']]) {
        await page.evaluate(({ name, language, appearance }) => storageProbe.preferences(name, 'fixture-a', language, appearance), { name: database, language, appearance });
      }
      await page.reload(); await page.waitForFunction(() => !!window.storageProbe);
      const after = await page.evaluate(name => storageProbe.inspect(name), database);
      assert.deepEqual(after.rows.programMetadata, before.rows.programMetadata);
      assert.deepEqual(after.rows.sessionLogs, before.rows.sessionLogs);
      assert.deepEqual(after.rows.preferences, [{ accountId: 'fixture-a', language: 'fa', appearance: 'system' }]);
      return { workoutsUnchanged: true, independentPreferencesRestored: true, productionPreferenceUi: false };
    });
    await check('real-opaque-origin-storage-denial', async () => {
      const observed = await page.evaluate(() => new Promise((resolve, reject) => {
        const iframe = document.createElement('iframe');
        iframe.sandbox = 'allow-scripts';
        const timer = setTimeout(() => { iframe.remove(); reject(Error('Missing opaque-origin response')); }, 10000);
        const listener = event => {
          if (event.source !== iframe.contentWindow || event.data?.kind !== 'sw012-denied') return;
          clearTimeout(timer); window.removeEventListener('message', listener); iframe.remove(); resolve(event.data);
        };
        window.addEventListener('message', listener);
        iframe.srcdoc = `<script>try { indexedDB.open('sw012-denied'); parent.postMessage({kind:'sw012-denied',error:null},'*'); } catch(e) { parent.postMessage({kind:'sw012-denied',error:e.name},'*'); }<\/script>`;
        document.body.appendChild(iframe);
      }));
      assert.equal(observed.error, 'SecurityError');
      return { error: observed.error, method: 'actual sandboxed opaque-origin iframe; IndexedDB was not mocked' };
    });
    await check('real-bounded-browser-quota-aborts-transaction', async () => {
      // Establish the cap before the origin's first IDB connection/quota reservation.
      const quotaServer = http.createServer(server.listeners('request')[0]);
      await new Promise(resolve => quotaServer.listen(0, '127.0.0.1', resolve));
      const quotaOrigin = `http://127.0.0.1:${quotaServer.address().port}`;
      const quotaPage = await context.newPage();
      const cdp = await context.newCDPSession(quotaPage);
      const diagnostic = { origin: quotaOrigin, quotaCapBytes: 1048576, attemptedPayloadBytes: 2097152 };
      result.quotaDiagnostic = diagnostic;
      const stage = async (name, work) => {
        diagnostic.stage = name; save();
        let timer;
        try { return await Promise.race([work(), new Promise((_, reject) => { timer = setTimeout(() => reject(Error('Quota stage deadline: ' + name)), 10000); })]); }
        finally { clearTimeout(timer); save(); }
      };
      try {
        await stage('load-isolated-origin', () => quotaPage.goto(quotaOrigin)); await quotaPage.waitForFunction(() => !!window.storageProbe);
        diagnostic.beforeOverride = await stage('measure-before-cap', () => cdp.send('Storage.getUsageAndQuota', { origin: quotaOrigin }));
        await stage('apply-cap', () => cdp.send('Storage.overrideQuotaForOrigin', { origin: quotaOrigin, quotaSize: 1024 * 1024 }));
        diagnostic.afterOverride = await stage('measure-cap', () => cdp.send('Storage.getUsageAndQuota', { origin: quotaOrigin }));
        await stage('seed-capped-origin', () => quotaPage.evaluate(name => storageProbe.putAccount(name, 'fixture-a'), database));
        const before = await stage('read-capped-origin', () => quotaPage.evaluate(name => storageProbe.inspect(name), database));
        diagnostic.error = await stage('attempt-quota-write', () => quotaPage.evaluate(async name => { try { await storageProbe.quotaWrite(name); return null; } catch (e) { return e.name; } }, database));
        diagnostic.afterWrite = await stage('measure-after-write', () => cdp.send('Storage.getUsageAndQuota', { origin: quotaOrigin }));
        assert.equal(diagnostic.error, 'QuotaExceededError');
        assert.deepEqual(await quotaPage.evaluate(name => storageProbe.inspect(name), database), before);
      } finally {
        try { await stage('reset-cap', () => cdp.send('Storage.overrideQuotaForOrigin', { origin: quotaOrigin })); }
        finally {
          await quotaPage.close(); quotaServer.closeAllConnections();
          await new Promise(resolve => quotaServer.close(resolve));
        }
      }
      return { ...diagnostic, companionWriteRolledBack: true,
        method: 'real Chromium quota service override on a fresh origin before first IDB open; not physical disk exhaustion or LRU eviction' };
    });
    await check('account-removal-preserves-other-account', async () => {
      const beforeB = await page.evaluate(name => storageProbe.readAccount(name, 'fixture-b'), database);
      await page.evaluate(name => storageProbe.removeAccount(name, 'fixture-a'), database);
      const a = await page.evaluate(name => storageProbe.readAccount(name, 'fixture-a'), database);
      assert.deepEqual(a, { programMetadata: [], sessionLogs: [] });
      assert.deepEqual(await page.evaluate(name => storageProbe.readAccount(name, 'fixture-b'), database), beforeB);
      assert.deepEqual((await page.evaluate(name => storageProbe.inspect(name), database)).rows.preferences, []);
      return { deletedAccountEmpty: true, otherAccountPreserved: true };
    });
    await check('explicit-origin-data-removal-is-observable', async () => {
      const cdp = await context.newCDPSession(page);
      await cdp.send('Storage.clearDataForOrigin', { origin, storageTypes: 'indexeddb' });
      await page.reload(); await page.waitForFunction(() => !!window.storageProbe);
      const empty = await page.evaluate(name => storageProbe.inspect(name), database);
      assert.ok(Object.values(empty.rows).every(rows => rows.length === 0));
      return { allStoresEmpty: true, method: 'browser storage service clear of this isolated origin only; no eviction claim' };
    });
    await context.close(); context = undefined;
    await check('private-context-reload-works-but-final-close-clears-data', async () => {
      privateBrowser = await chromium.launch(launchOptions);
      let privateContext = await privateBrowser.newContext();
      const privatePage = await visit(privateContext);
      await privatePage.evaluate(name => storageProbe.putAccount(name, 'fixture-private'), database);
      await privatePage.reload(); await privatePage.waitForFunction(() => !!window.storageProbe);
      const within = await privatePage.evaluate(name => storageProbe.readAccount(name, 'fixture-private'), database);
      assert.equal(within.sessionLogs.length, 1);
      const quota = await privatePage.evaluate(async () => ({ estimate: await navigator.storage.estimate(), persist: await navigator.storage.persist() }));
      await privateContext.close();
      privateContext = await privateBrowser.newContext();
      const reopened = await visit(privateContext);
      const after = await reopened.evaluate(name => storageProbe.readAccount(name, 'fixture-private'), database);
      assert.deepEqual(after, { programMetadata: [], sessionLogs: [] });
      await privateContext.close();
      return { retainedWithinPrivateContext: true, clearedAfterLastContextClose: true, storage: quota,
        boundary: 'actual isolated off-the-record Chromium contexts; not a reliable private-mode detector' };
    });
    await check('no-uncaught-browser-errors', async () => { assert.deepEqual(result.pageErrors, []); return { errors: 0 }; });
    result.passed = true;
  } catch (error) {
    result.passed = false; result.failure = String(error); result.stack = error.stack; process.exitCode = 1;
    if (!result.checks.some(c => c.passed === false)) result.checks.push({ name: 'probe-infrastructure', passed: false, failure: String(error), elapsedSeconds: 0 });
  } finally {
    if (context) await context.close();
    if (privateBrowser) await privateBrowser.close();
    server.closeAllConnections(); await new Promise(resolve => server.close(resolve));
    result.finishedAt = new Date().toISOString(); save();
    const xml = value => String(value).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&apos;' }[c]));
    const cases = result.checks.map(c => `<testcase classname="BrowserStorageProbe" name="${xml(c.name)}" time="${c.elapsedSeconds}">${c.passed ? '' : `<failure message="${xml(c.failure)}"/>`}</testcase>`).join('\n');
    fs.writeFileSync(path.join(output, 'TEST-browser-storage.xml'), `<testsuite name="BrowserStorageProbe" tests="${result.checks.length}" failures="${result.checks.filter(c => c.passed === false).length}" errors="0" skipped="0">\n${cases}\n</testsuite>\n`);
    console.log(JSON.stringify({ passed: result.passed, checks: result.checks.length, failure: result.failure, output }, null, 2));
  }
})();
