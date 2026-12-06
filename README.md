# SetWise

A coach-to-athlete training application built with Kotlin and Compose Multiplatform.
The release clients are Android, Desktop and Web. Existing iOS scaffolding is
preserved; a public iOS release is not part of the current delivery scope.

**Baseline status:** the repository contains the sample Compose application and
the supplied light/dark PNG icons. Product features, bilingual resources, theme
preferences, backend services and coverage gates are planned, not implemented.

## Start here

- [Project brief](docs/project-brief.md): product, architecture, languages, appearance,
  design direction, security and release requirements.
- [Session guide](docs/session-guide.md): start, validate and complete one task.
- [Baseline record](docs/baseline.md): existing source, assets and actual validation.
- [Design/localization references](docs/design/README.md): authoritative cards and
  the distinction between approved direction and future implementation.
- [Agent instructions](AGENTS.md): concise repository rules for automated sessions.

The Daymark workspace is [SetWise](http://127.0.0.1:4317/projects/bfa84ff6-4e6a-4f15-942a-e4f6ad2fa801).
That address is a local planning tool, not the product server. Follow scheduled
card order, including suffix cards such as `SW-005A`, and read the current card.

## Repository layout

| Directory | Responsibility |
| --- | --- |
| `shared/` | Shared Compose UI, common code and platform adapters/tests |
| `androidApp/` | Android entry point and launcher resources |
| `desktopApp/` | Desktop JVM entry point and packaging |
| `webApp/` | JavaScript/Wasm entry points and Web resources |
| `iosApp/` | Preserved SwiftUI/Xcode integration scaffold |
| `docs/` | Product requirements, session workflow and verification records |

The Ktor backend, PostgreSQL deployment and media infrastructure do not exist yet.

## Prerequisites

- A JDK capable of launching the checked-in Gradle wrapper. Daemon criteria request
  Java 21 with the configured Azul toolchain.
- Android SDK Platform 37 with minor API level 1 and the required build tools.
  Set `ANDROID_HOME` or configure an ignored local `local.properties`.
- Chrome/Chromium for browser tests; set `CHROME_BIN` to its executable if needed.
- Network access for uncached dependencies. Gradle provisions Kotlin/JS Node and
  Yarn; do not commit their installations or `node_modules`.
- Xcode and the appropriate SDKs only for intentional work on Apple targets.

Inspect the toolchain with `./gradlew --version`. Dependency versions are in
`gradle/libs.versions.toml`; do not upgrade them as incidental cleanup.

## Run the scaffold

```sh
./gradlew :androidApp:assembleDebug
./gradlew :desktopApp:run
./gradlew :webApp:jsBrowserDevelopmentRun
./gradlew :webApp:wasmJsBrowserDevelopmentRun
```

Desktop hot reload: `./gradlew :desktopApp:hotRun --auto`.
For preserved iOS integration, open `iosApp/` in Xcode.

## Validate

```sh
./gradlew :shared:testAndroidHostTest :shared:jvmTest :shared:jsTest :shared:wasmJsTest
./gradlew :androidApp:assembleDebug :desktopApp:packageUberJarForCurrentOS \
  :webApp:jsBrowserDistribution :webApp:wasmJsBrowserDistribution
git diff --check
git ls-files -ci --exclude-standard
```

The final command should print nothing. Use `--offline` only when dependencies are
cached. Browser tests must launch a browser, not be silently skipped. A desktop
JAR is not an installed native package; an APK build is not a device smoke test.

Keep both `kotlin-js-store/yarn.lock` and `kotlin-js-store/wasm/yarn.lock` versioned.
They are reviewed dependency-resolution inputs, not generated application output.
Review intentional dependency/lock changes; do not disable lock validation merely
to turn a failed build green.

The existing arithmetic example tests do not establish product behavior or
coverage. The requirement is real **100% first-party line and branch coverage**;
measurement and enforcement must be proven in their dedicated tasks. See the
baseline record for observed results and remaining limitations.

## Secrets and commits

Keep local SDK configuration, real environment files, private keys, signing stores
and generated output outside Git. Example configuration must contain no usable
credentials. Ignore rules do not remove already tracked secrets: review the entire
staged diff and tracked ignored-file list before every commit.

Use the selected card's Notes as the atomic Conventional Commit message, the
configured Git identity and real timestamps. Do not push, publish or create paid
infrastructure without explicit approval.
