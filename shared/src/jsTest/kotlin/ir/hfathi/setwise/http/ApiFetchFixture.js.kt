package ir.hfathi.setwise.http

import kotlinx.coroutines.await
import kotlin.js.Promise

internal actual fun installApiFetchFixture(mode: String) {
    js("""{
        const fixture = { original: globalThis.fetch, calls: [], mode: mode };
        fixture.started = new Promise(resolve => { fixture.onStart = resolve; });
        globalThis.__setwiseApiFixture = fixture;
        globalThis.fetch = (url, init) => {
            const call = { url: url, credentials: init.credentials, mode: init.mode,
                referrerPolicy: init.referrerPolicy, redirect: init.redirect, aborted: false };
            fixture.calls.push(call);
            init.signal.addEventListener('abort', () => { call.aborted = true; });
            fixture.onStart();
            if (fixture.mode === 'reject') return Promise.reject(new TypeError('PRIVATE_FETCH_DETAIL'));
            if (fixture.mode === 'pending') return new Promise((resolve, reject) => {
                init.signal.addEventListener('abort', () => reject(new DOMException('Aborted', 'AbortError')));
            });
            return Promise.resolve(new Response('"ready"', {status: 200, headers: {'Content-Type': 'application/json'}}));
        };
    }""")
}

internal actual fun apiFetchFixtureState(): String = js("JSON.stringify(globalThis.__setwiseApiFixture.calls)")
internal actual suspend fun awaitApiFetchFixtureRequest() {
    val started: Promise<Unit> = js("globalThis.__setwiseApiFixture.started")
    started.await()
}
internal actual fun restoreApiFetchFixture() {
    js("globalThis.fetch = globalThis.__setwiseApiFixture.original; delete globalThis.__setwiseApiFixture;")
}
