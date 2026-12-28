# AppKhoji Progress

## Phase 0 — Environment, project, theme, empty app
Status: **Completed (build & unit tests passed; awaiting phone connection for on-device test)**

### Build & test verification
- `.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon`: **BUILD SUCCESSFUL**
- Note: `Compose BOM 2026.12.00` and `2026.11.01` required `compileSdk 37.1` (`minCompileMinorSdk=1`), so pinned to `2026.09.00` (`ui-android 1.12.1`, `material3 1.4.0`), which matches installed `android-37.0` (`minCompileMinorSdk=0`).
- APK generated: `app/build/outputs/apk/debug/app-debug.apk`
- Unit tests: `AppInfoConstantsTest` passed.
- On-device test: Pending (no device connected via `adb` yet).

### Environment verified
- OS: Windows
- JDK: `17.0.12` (`C:\Program Files\Java\jdk-17`) — Android Studio JBR `21.0.10` also available
- Android SDK: `C:\Users\akash\AppData\Local\Android\Sdk`
  - Platforms installed: `android-31`, `android-34`, `android-35`, `android-36`, `android-36-2`, `android-36.1`, `android-37.0`
  - Build-tools installed: `34.0.0`, `35.0.0`, `36.0.0`, `36.1.0`, `37.0.0`
  - Platform-tools (`adb`): `1.0.41` (`37.0.0-14910828`)
- Git: `2.53.0.windows.2`
- Connected device: None detected during initial check (`adb devices -l` empty)

### Completed in Phase 0
- Checked latest stable Maven versions directly from Google Maven & Maven Central (`AGP 9.5.3`, `Kotlin 2.5.0`, `KSP 2.3.16`, `Compose BOM 2026.09.00` — newest compatible with installed `android-37.0` (`minCompileMinorSdk=0`), `Room 2.8.5`, `DataStore 1.3.0`, `Serialization 1.13.0`, `Coroutines 1.11.0`, `Gradle 9.6.1`).
- Created Kotlin DSL Gradle project with Version Catalog (`gradle/libs.versions.toml`), `.gitignore`, `local.properties`, and `proguard-rules.pro`.
- Configured manifest with `<queries>` for `MAIN`/`LAUNCHER` (no `INTERNET`, no `QUERY_ALL_PACKAGES`, no `SYSTEM_ALERT_WINDOW`).
- Added Bangla (default) and English string resources.
- Added Material 3 theme (dynamic color on Android 12+, light/dark fallback palette), splash screen, adaptive launcher icon placeholder, and starter `MainActivity`.
- Added unit test `AppInfoConstantsTest`.

### Next Phases
- Phase 1: Onboarding, AccessibilityService, Diagnostics overlay node-tree dumper
- Phase 2: App list, search, open
- Phase 3: Navigator, find flow, highlight overlay
- Phase 4: Auto scan and review
- Phase 5: Manual editor, JSON import/export, AI prompt
- Phase 6: Floating bubble, home widget, Quick Settings tile
- Phase 7: Polish, custom icon, Settings
- Phase 8: Full test pass, signed release APK, final Bangla README
