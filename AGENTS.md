# Agent rules

- **Deploy**: when the maintainer says "Deploy", merge the current changes into the remote default branch (`master`) and push it. This repository has no `main` branch.
- **Remote branches**: never push any branch other than `master` to the remote. Keep feature branches local; only `master` is published.
- **UI**: use the theme tokens in `src/main/kotlin/ui/theme/` (`MyColors`, `Dimensions`, `Motion`) and existing widgets; do not hardcode colors. Screenshots in `docs/screenshots/` must use placeholder data (for example `com.example.app`), never real package names or environment variables.
- **Screenshots**: Computer Use cannot attach to the running Compose app, so render screens headlessly instead. Write a temporary test (for example `src/test/kotlin/ShotTmpTest.kt`), run it with `./gradlew test --tests ShotTmpTest`, copy the PNGs to `docs/screenshots/`, then delete the test. Recipe:
  - Build `AppStore(mockk<Terminal>(relaxed = true), TestScope()) { mockk(relaxed = true) }` and `startKoin { modules(module { single { store } }) }`.
  - `state` has a private setter, so set placeholder data by reflection: `AppStore::class.java.getDeclaredMethod("setState", AppStore.AppState::class.java).apply { isAccessible = true }.invoke(store, store.state.copy(targetsList = ..., packageList = ..., selectedPackage = "com.example.app", logcatLogs = ...))`.
  - Per page: `Pref.prefs.put("SideMenuSelectedPage", item.name)` (the sidebar restores the page from this preference, tests use in-memory prefs) and `store.showPage(item)`.
  - Render with `ImageComposeScene(1280, 920, Density(1f)) { AppTheme { Column(Modifier.fillMaxSize().background(MyColors.bgDeep)) { TopBar(); Row { SideBar(); Content() } } } }`. Call `Snapshot.sendApplyNotifications()` and `scene.render(i * 50_000_000L)` about 40 times, then `encodeToData(EncodedImageFormat.PNG)` the last image. Do not use `MainContent()`, it calls adb on launch.
  - View every PNG and confirm only placeholder data (no real package names, tokens or environment variables) before committing.
