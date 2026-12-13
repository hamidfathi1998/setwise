# Backend transport contract boundary

`:backend:contract` is a pure Kotlin/JVM library for explicit wire values and
API contracts. It does not depend on domain implementation, Ktor, persistence,
Compose, locale or theme. Transport adapters in `:backend` will map wire values to
domain values explicitly; domain models must not become implicit API payloads.

[SW-021](../../docs/api-v1.md) defines stable error codes, allowlisted field paths
and cursor paging. Ktor handles HTTP and JSON in `:backend`. An endpoint supplies
its authorized position lookup, ordered query and continuation storage. The initial
business DTOs and OpenAPI schema remain SW-022 work.
