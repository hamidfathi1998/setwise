// Inspect actual Chrome coverage capabilities; this never manufactures Kotlin counters.
const fs = require('node:fs');
const path = require('node:path');
const http = require('node:http');
const crypto = require('node:crypto');
const repo = path.resolve(__dirname, '../../..');
const { chromium } = require(path.join(repo, '.github/probes/browser-storage/node_modules/playwright'));

(async () => {
    const distribution = fs.realpathSync(process.argv[2]);
    const output = path.resolve(process.argv[3]);
    if (!process.env.CHROME_BIN || fs.existsSync(output) || output.startsWith(repo + path.sep)) {
        throw new Error('Configure CHROME_BIN and a new external evidence directory');
    }
    fs.mkdirSync(output, { recursive: true });
    const result = { startedAt: new Date().toISOString(), distribution,
        scope: 'Browser profiler capability inspection; not original Kotlin coverage',
        security: { chromiumSandbox: true, ignoreHTTPSErrors: false }, scripts: [], pageErrors: [] };
    const mime = { '.html': 'text/html', '.js': 'application/javascript', '.mjs': 'application/javascript',
        '.wasm': 'application/wasm', '.css': 'text/css', '.json': 'application/json' };
    const server = http.createServer((request, response) => {
        try {
            const pathname = decodeURIComponent(new URL(request.url, 'http://probe.invalid').pathname);
            const filename = fs.realpathSync(path.join(distribution, pathname === '/' ? 'index.html' : pathname));
            if (!filename.startsWith(distribution + path.sep) || !fs.statSync(filename).isFile()) throw new Error('Missing fixture');
            response.setHeader('Content-Type', mime[path.extname(filename)] || 'application/octet-stream');
            fs.createReadStream(filename).pipe(response);
        } catch (_) { response.writeHead(404); response.end(); }
    });
    let browser;
    try {
        await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
        browser = await chromium.launch({ executablePath: process.env.CHROME_BIN, headless: true, chromiumSandbox: true });
        result.browser = browser.version();
        const context = await browser.newContext({ ignoreHTTPSErrors: false });
        const page = await context.newPage();
        page.on('pageerror', error => result.pageErrors.push(String(error)));
        const cdp = await context.newCDPSession(page);
        cdp.on('Debugger.scriptParsed', script => result.scripts.push({ scriptId: script.scriptId,
            url: script.url, language: script.scriptLanguage, sourceMapURL: script.sourceMapURL, length: script.length }));
        await cdp.send('Debugger.enable');
        await cdp.send('Profiler.enable');
        await cdp.send('Profiler.startPreciseCoverage', { callCount: true, detailed: true });
        await page.goto(`http://127.0.0.1:${server.address().port}/`, { waitUntil: 'domcontentloaded' });
        // The production canvas can legitimately report zero CSS/layout pixels
        // in a headless viewport. Capability proof needs the real Wasm module,
        // not a particular renderer size, so wait for the module request instead.
        await page.waitForFunction(() => document.readyState === 'complete', null, { timeout: 30000 });
        await page.waitForFunction(
            () => performance.getEntriesByType('resource').some(entry => /\.wasm(?:\?|$)/.test(entry.name)),
            null,
            { timeout: 30000 },
        );
        await page.screenshot({ path: path.join(output, 'app-observation.png'), fullPage: true });
        const coverage = await cdp.send('Profiler.takePreciseCoverage');
        fs.writeFileSync(path.join(output, 'raw-profiler-coverage.json'), JSON.stringify(coverage, null, 2));
        result.pageLoaded = true;
        result.wasmScripts = result.scripts.filter(script => script.language === 'WebAssembly' || script.url.startsWith('wasm://'));
        result.wasmCoverageEntries = coverage.result.filter(entry => result.wasmScripts.some(script => script.scriptId === entry.scriptId));
        result.profilerEntryCount = coverage.result.length;
        result.originalKotlinLineMetric = null;
        result.originalKotlinBranchMetric = null;
        result.measurementStatus = 'BLOCKED';
        result.reason = 'Profiler function/block ranges do not provide an original Kotlin line/branch denominator or validated source decisions';
        result.binaryHashes = fs.readdirSync(distribution).filter(name => name.endsWith('.wasm')).map(name => ({ name,
            sha256: crypto.createHash('sha256').update(fs.readFileSync(path.join(distribution, name))).digest('hex') }));
        await cdp.send('Profiler.stopPreciseCoverage');
        await context.close();
        result.inspectionPassed = result.wasmScripts.length > 0 && result.pageErrors.length === 0;
    } catch (error) { result.inspectionPassed = false; result.failure = String(error); }
    finally {
        if (browser) await browser.close();
        await new Promise(resolve => server.close(resolve));
        result.finishedAt = new Date().toISOString();
        fs.writeFileSync(path.join(output, 'result.json'), JSON.stringify(result, null, 2));
    }
    console.log(JSON.stringify({ ...result, scripts: undefined, wasmCoverageEntries: undefined }, null, 2));
    process.exitCode = result.inspectionPassed ? 0 : 1;
})().catch(error => { console.error(error); process.exitCode = 1; });
