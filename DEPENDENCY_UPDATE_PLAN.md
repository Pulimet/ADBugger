# Dependency Update Plan

Versions checked on 2026-11-30 against Gradle Plugin Portal, Maven Central and services.gradle.org (stable releases only).

| Dependency | Current | Latest stable | Notes |
|---|---|---|---|
| Gradle wrapper | 9.7.0 | 9.9.3 | `./gradlew wrapper --gradle-version 9.9.3` |
| Kotlin (and Compose compiler plugin) | 2.1.10 | 2.4.21 | Both tied to `kotlin.version` |
| Compose Multiplatform plugin | 1.7.0 | 1.12.2 | `compose.version`; 1.13.0 is still rc |
| Koin (`koin-core`, `koin-compose`) | 4.0.0 | 4.2.2 | 4.3.0 is beta; confirm the tag on the release page |
| stately-concurrent-collections | 2.1.0 | 2.1.0 | Up to date |
| compose-icons (10 packs) | 1.1.1 | 1.1.1 | Up to date; library looks unmaintained, consider replacing |

## Order of work

Each step is its own commit or PR and must pass `./gradlew build` plus a manual `./gradlew run` smoke test.

1. **Gradle wrapper** to 9.9.3. Fix deprecation warnings.
2. **Kotlin** 2.1.10 to 2.4.21 in `gradle.properties`. Resolve compiler warnings and errors. Step through 2.2 and 2.3 if the jump is noisy.
3. **Compose Multiplatform** 1.7.0 to 1.12.2 in `gradle.properties`. Review breaking changes (resources API, `compose.components.resources`, window APIs, Material deprecations). Remove the dev Space repository in `build.gradle.kts` and `settings.gradle.kts` if unused.
4. **Koin** 4.0.0 to 4.2.2 for both artifacts. Check `koin/Koin.kt` and `koinInject` usage.
5. **Cleanup**: move versions to `gradle/libs.versions.toml` and add Dependabot or Renovate for Gradle and GitHub Actions.
6. **Verify**: run `packageDmg` and `packageMsi`, then refresh README badges and tech stack.

## Status (2026-11-30)

Steps 1 to 5 are done. `./gradlew build` passes, `./gradlew run` starts, and `createDistributable` produces `ADBugger.app`. Changes made:

- Library versions moved to `gradle/libs.versions.toml`; Kotlin and Compose stay in `gradle.properties` because `settings.gradle.kts` reads them.
- Added `.github/dependabot.yml` for Gradle and GitHub Actions (weekly).
- `packageDmg` hung locally (DMG styling step), so DMG and MSI packaging should be verified by the release workflow.

Earlier changes (steps 1 to 4):

- Gradle 9.9.3, Kotlin 2.4.21, Compose 1.12.2, Koin 4.2.2.
- Removed the defunct JetBrains Space dev repository (it broke plugin resolution).
- Added `material-icons-core:1.7.3` explicitly, because Compose no longer bundles `androidx.compose.material.icons`.
- Replaced deprecated `compose.components.resources` with an explicit dependency, and moved the `AwtWindow` import to `androidx.compose.ui.awt`.

Still open: DMG and MSI packaging checks in CI.

## Risks

- Large Kotlin and Compose jumps may need UI code changes.
- ProGuard `rules.pro` may need new keep rules for release builds.
- The icon packs are large; replacing them would shrink build and app size.
