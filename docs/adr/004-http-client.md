# ADR 004: Ktor client feasibility boundary

Date: 2026-12-08 (Asia/Tehran). Status: validated on the available macOS arm64,
Genymotion Android 15/API 35 and Chrome JS/Wasm runners. Consult the SW-014 report
for exact executed results and limits. Artifact directories use UTC timestamps.

## Decision

Evaluate pinned Ktor 3.6.2 with test-only CIO on Desktop/JVM, the Android engine on
the available device and Js/Fetch on both JS and Wasm. Share a small typed probe and
safe error/resource contract in common tests; keep platform engine configuration
in the relevant target tests. Preserve existing release sources and dependencies.

Use configured public HTTPS fixtures, default TLS trust, no automatic redirects
and request deadlines. Distinguish HTTP denial/rate-limit/status, malformed payload,
request timeout, invalid configuration and opaque network failures through safe
keys. Propagate caller cancellation. Never retain raw response/exception prose or
credential material as a presentation result. The common resource fixture covers
English and Persian; it is not a new production UI.

## Credential boundary

Public browser requests explicitly omit credentials. The separate fixture include
client is used only to demonstrate native Fetch behavior with a synthetic secure
HttpOnly partitioned cookie. Browser permission still depends on CORS, cookie
policy and server configuration. Never bypass any of these boundaries to pass.

Production browser authentication must use the approved Secure/HttpOnly/SameSite
cookie plus CSRF/origin-allowlist contract. The public echo endpoint deliberately
reflects origins and does not establish that server security. No production cookie
policy, credential store, session rotation or authentication server is selected by
this probe. Native secure credential storage remains a separate gate.

## Evidence and consequences

MockEngine makes status/schema/timeout mapping and cancellation deterministic, but
cannot establish TLS, browser CORS or cookie behavior. Real target tests are
required in addition. JS and Wasm must both execute, rather than inferring one from
the other. Record failed attempts and availability/host restrictions honestly.

The actual native and browser engine tests passed trusted-HTTPS success, status/
payload handling and request deadlines. Both browser targets additionally passed
real CORS denial and the synthetic HttpOnly/partitioned-cookie include/omit checks.
The eight shared MockEngine/resource/cancellation cases passed on all five runners.
This establishes feasibility within those test boundaries, with the service and
runner limitations in the probe guide.

This test infrastructure does not ship a production API module or certify product
coverage, installed native applications, iOS, other browsers/OSes, backend CSRF or
server ownership checks. See the [probe guide](../http-client.md) for commands and
the [security contract](../security-model.md) for required production boundaries.
