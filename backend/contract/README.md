# Backend transport contract boundary

`:backend:contract` is a pure Kotlin/JVM library reserved for explicit wire values
and API contracts. It does not depend on domain implementation, Ktor, persistence,
Compose, locale or theme. Transport adapters in `:backend` will map wire values to
domain values explicitly; domain models must not become implicit API payloads.

SW-017 introduces no DTOs, serialization policy, endpoints or OpenAPI schema.
Error/pagination contracts and the initial DTOs remain SW-021/SW-022 work. This
JVM boundary does not add a client dependency or a shared multiplatform API yet.
