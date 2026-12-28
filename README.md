<h1 align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/app-icon-1024-dark.png">
    <img src="iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/app-icon-1024.png" width="64" height="64" alt="SetWise logo">
  </picture>
  SetWise
</h1>

<p align="center">
  <a href="docs/assets/readme/setwise-hero.jpg"><img src="docs/assets/readme/setwise-hero.jpg" width="1000" alt="SetWise notebook-style banner: a personal engineering project for Android, iOS, Desktop and Web, illustrated with workout notes and device sketches."></a>
</p>

<p align="center">
  <strong>Better training. Thoughtful engineering. One feature at a time.</strong>
</p>

<p align="center">
  A personal software-engineering study, built around a real coach-to-athlete workflow.
</p>

## Hi, I'm building SetWise 👋

I'm developing this project independently to explore **shared UI, API design,
offline synchronization and reliable data** through a practical training app.
The goal: a coach builds a program, an athlete follows it, and both can review
what actually happened.
<p align="left">
 <a><img src="docs/SetWise_multiplatform_workout_sh…_8a24d003.jpg"></a>
</p>
The codebase has **Android, iOS, Desktop and Web** scaffolding. Android, Desktop
and Web baseline builds have been checked; Apple-specific validation is still
pending. The planned experience includes **English/Persian, RTL/LTR and
Light/Dark/System** appearance.

> **On the workbench:** the scaffold and original icons exist. Workout features,
> business backend services and deployment are still planned—not shipped capabilities.

The current app opens a [video contract lab](docs/video-player.md) with a deterministic
fake for preparation, play/pause, seeking, errors and cleanup. The
[Android](docs/android-video.md), [Desktop](docs/desktop-video.md) and
[Web](docs/web-video.md) playback labs use real licensed HTTPS samples with
English/Persian controls and theme review. Web signed-URL expiry, other Desktop
operating systems and measured line/branch coverage remain open gates.

The [browser storage spike](docs/browser-storage.md) records the IndexedDB decision
and an isolated real-browser probe for persistence, migration, accounts and storage
failures. It does not add a production workout repository or offline capability.
The [native storage spike](docs/native-storage.md) exercises the shared migration
fixture against actual Android SQLite and Desktop/JVM JDBC drivers.
The [HTTP connectivity spike](docs/http-client.md) evaluates Ktor on Android,
Desktop/JVM and both browser targets with configured public HTTPS fixtures.
The [shared API client](docs/api-client.md) now provides explicit staging/production
bases, bounded GET retries, JSON decoding and safe machine errors. Screens and
authenticated sessions are not connected to it yet.
The [bilingual resource catalogs](docs/ui-resources.md) now supply the shared and
platform labs, integer plurals, accessibility copy and safe error mappings. Licensed
Persian/Latin fonts are bundled with an offline fallback. Android, Desktop and Web
[remember your language](docs/ui-resources.md#language-preferences): choose **Language**
or **زبان** and reopen the app on the same device or browser origin. The lab's
appearance setting is still temporary. Cross-platform rendering and full coverage
acceptance remain open.

The [feasibility checkpoint](docs/feasibility-checkpoint.md) records the tested
boundaries and remaining release blockers. Its
[backlog forecast](docs/planning/sw016-reestimate.md) replaces the uniform two-hour
assumption with explicit ranges; development can continue while release stays blocked.

The [Ktor/JVM backend skeleton](docs/backend.md) now has an independent entry point,
external host/port configuration, health endpoints and isolated domain/contract
Gradle boundaries. The [local PostgreSQL stack](docs/postgres.md) adds private
networking, persistent storage, restricted roles and versioned Flyway migrations.
The backend has no database connection, business API or authentication yet.
Its [integration fixtures](docs/backend-integration-tests.md) exercise disposable
PostgreSQL databases with deterministic time/IDs and rollback/parallel isolation.
The [v1 API contract](docs/api-v1.md) defines bilingual error resources, request IDs
and bounded cursor pagination. The [OpenAPI document](docs/openapi/v1.json) and
[workout DTOs](docs/openapi/README.md) describe planned catalog and set logging routes.
The backend writes [structured request logs](docs/backend-logging.md) with server-generated
request IDs, route templates and status codes. It omits headers, bodies and exception text.

## Why this stack?

A Kotlin-first stack I can study end to end and maintain myself. Kotlin, Compose
and Gradle exist today; the Ktor backend skeleton exists, while deployment remains
planned.

| Technology | Why I'm choosing it (alternatives) |
| --- | --- |
| **Kotlin + Compose Multiplatform** | Shared typed logic and declarative UI, with platform adapters when needed (**Flutter, React Native**). |
| **Ktor Client** | Coroutine-based HTTP across Kotlin targets, not just JVM/Android (**Retrofit, OkHttp**). |
| **Ktor / JVM** | Small, explicit Kotlin server modules instead of a broad application framework (**Spring Boot, Micronaut**). |
| **PostgreSQL** | Transactions and relational constraints for linked users, versioned programs and workout records (**MySQL, MongoDB**). |
| **S3-compatible storage** | Private media outside the app server, using a widely supported API (**server-local files, Firebase Storage**). |
| **Docker Compose** | Simple single-VPS deployment without managing a cluster (**Kubernetes, Docker Swarm**). |
| **Caddy** | Automatic HTTPS with concise reverse-proxy and static-file configuration (**Nginx, Apache**). |
| **GitHub Actions** | PR tests, builds and downloadable reports without running my own CI server (**Jenkins, GitLab CI**). |
| **Gradle Kotlin DSL + Kotlin Test** | Kotlin-based builds and shared test assertions across targets (**Maven, platform-specific test suites**). |

I'll test the trade-offs—especially Web rendering, iOS integration, video, storage
and coverage—rather than assume this stack wins everywhere.
[Versions](gradle/libs.versions.toml) · [Technical brief](docs/project-brief.md)
· [Domain contract](docs/domain-model.md)

## A sketch of the architecture

<p align="center">
  <a href="docs/assets/readme/setwise-architecture.jpg"><img src="docs/assets/readme/setwise-architecture.jpg" width="1000" alt="SetWise planned architecture illustration: Android, iOS, Desktop and Web share Compose Multiplatform and Ktor Client; Caddy proxies API requests to Ktor/JVM, backed by private PostgreSQL and separate S3-compatible media. iOS validation is pending. Planned workflow: test, build, check staging, release."></a>
</p>

The sketch simplifies the entry point: requests follow **HTTPS → Caddy → Ktor/JVM**.
The server owns access checks and database operations; media uses authorized,
short-lived URLs. **Planned architecture, not a live deployment.**
[Artwork notes](docs/assets/README.md)

## What I want to build

- [ ] **The core loop:** accounts, coach-athlete invitations, exercise videos,
  program building/assignment, session logging, rest timer and coach reports.
- [ ] **A dependable beta:** offline training, interrupted-session recovery,
  duplicate-safe sync, progress charts and sandbox purchases.
- [ ] **A careful public release:** verified payments, coach discovery, privacy,
  account deletion, tested backups and installable releases.
- [ ] **A comfortable interface:** English/Persian, proper RTL/LTR, responsive
  layouts and saved Light/Dark/System preferences.

## Tests, pull requests & CI

My workflow is **a focused branch → tests → a PR to `main` → passing checks → merge**.
Features need success/failure tests; bug fixes need a regression test. I keep test
data deterministic and never hide failures behind broad exclusions or empty assertions.

<p align="center">
  <a href="docs/assets/readme/setwise-ci-flow.jpg"><img src="docs/assets/readme/setwise-ci-flow.jpg" width="1000" alt="SetWise pull-request workflow: a feature branch opens a PR to main; GitHub Actions runs workflow/report checks, Android host and emulator tests, Desktop JVM, JS/Wasm browser and iOS simulator tests. Required checks allow merge readiness only after all pass; failures lead to reading reports, fixing and pushing again. Branch protection is required."></a>
</p>

*Workflow overview, not a completed test run. Android device tests use an emulator;
iOS tests use Apple's Simulator, not physical phones.*

The [CI workflow](.github/workflows/ci.yml) defines PostgreSQL migrations, Backend JVM,
Android host/device, Desktop JVM, JS/Wasm browser and iOS simulator checks. Failures appear in **PR Checks / Actions**,
with failing test names, summaries and downloadable reports retained for 14 days.
Missing reports or silently skipped tests do not count as a pass. I don't open an
Issue automatically for every red build; reproducible bugs and recurring CI problems
deserve their own issues.

**Merge protection needs a GitHub rule requiring `Required checks`**—the workflow
file alone cannot block a merge. [PR and testing guide](CONTRIBUTING.md) ·
[CI setup and reporting](docs/ci.md)

The [backend JVM check](docs/backend.md#behavior-checks) requires **100% first-party
line and branch coverage** across the backend and its libraries. Client source
inventories, JavaScript source mapping and Wasm metrics still need work.
[Testing strategy](docs/testing-strategy.md) ·
[Current evidence](docs/feasibility-checkpoint.md)
CD is separate: staging checks and an explicitly approved release are planned;
pull requests do not deploy or receive production secrets.

## How I keep the work manageable

I use **Daymark**, a local, Trello-like task manager on my personal computer.
Each small card holds its scope, acceptance checks, estimate and commit message.
It's a development tool, not part of the app's infrastructure.

**My rhythm:** one task branch → small commits with meaningful tests → a PR →
passing CI → merge.
I'll keep this page and its architecture updated as features actually land.

<details>
<summary><strong>Want to try the current scaffold?</strong></summary>

Use the Gradle wrapper with its configured Azul Java 21 toolchain. Android needs
SDK 37.1. For iOS, open `iosApp/` in Xcode.

```sh
./gradlew :androidApp:assembleDebug
./gradlew :desktopApp:run
./gradlew :webApp:wasmJsBrowserDevelopmentRun
```

These commands build or launch the current sample. The [development guide](docs/session-guide.md)
describes how to validate a change and prepare it for review.

</details>

---

<p align="center">
  <a href="docs/assets/readme/readme-stickers.jpg"><img src="docs/assets/readme/readme-stickers.jpg" width="860" alt="SetWise logo and handwritten stickers: real training; one feature at a time; build, test, repeat."></a>
</p>

## Contributions are welcome 💚

I'm building SetWise on my own, but ideas, bug reports, tests, accessibility fixes
and thoughtful pull requests are welcome. Please discuss large changes first,
keep contributions focused, and include relevant checks—no secrets or personal data.

You don't have to build the whole gym. Help make the next set better.
