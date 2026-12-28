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
- Connected device (`1f1c4caf`): **Xiaomi Redmi Turbo 3 (`24069RA21C`)**, Android `16` (API `36`), HyperOS `OS3.0` (`OS3.0.307.0.WNPCNXM`, `V816`), Screen `1220x2712` @ `480 dpi`
- Default launcher: `com.miui.home/.launcher.Launcher` (App Vault package: `com.miui.personalassistant`)
- On-device test: **Confirmed by user** (app opened on phone).

## Phase 1 — Onboarding, AccessibilityService, Diagnostics
Status: **Completed (installed & launched on `1f1c4caf`; waiting for user to capture 5 launcher dumps)**

### Completed in Phase 1
- Added `AppKhojiAccessibilityService` with `canRetrieveWindowContent`, `canPerformGestures`, `flagReportViewIds`, `flagRetrieveInteractiveWindows`, `flagIncludeNotImportantViews` (`TYPE_ACCESSIBILITY_OVERLAY` only — no `SYSTEM_ALERT_WINDOW`).
- Added `AccessibilityStatusMonitor` (tracks `Settings.Secure` + live connected state + battery optimization + best-effort MIUI AppOps checks for Autostart & Background Pop-up).
- Added `AppPreferences` (DataStore) and `AppContainer` (manual DI).
- Added `DumpModels`, `NodeTreeAnalyzer`, `DumpRepository` (saves JSON dumps + FileProvider share + rename/delete/clear), and `NodeTreeDumper` (captures all interactive windows, screen metrics, status/nav bar insets, full node trees without logging screen text).
- Added `DiagnosticsOverlayController` (draggable 1-tap `TYPE_ACCESSIBILITY_OVERLAY` button so open folders/drawers don't collapse on tap).
- Added Compose Navigation screens (Bangla default + English strings): `HomeScreen`, `OnboardingScreen` (5-step checklist + Xiaomi intents with fallbacks + killed/disabled banner), `DiagnosticsScreen` (overlay toggle, tag chips, 5-screen capture checklist, saved dumps list, detail preview, share/delete/clear).
- Added `Phase1DiagnosticsTest` (4 unit tests) + R8 serialization keep rules.
- Verified:
  - `.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon`: **BUILD SUCCESSFUL** (6/6 tests passed).
  - Merged manifest: zero forbidden permissions (`INTERNET`, `QUERY_ALL_PACKAGES`, `SYSTEM_ALERT_WINDOW`).
  - Installed & launched on `1f1c4caf` (`pidof com.akash.appkhoji` = running, zero crashes).

### Real HyperOS 3 (`com.miui.home`) dump findings (Redmi Turbo 3, `1220×2712`, `statusBar=124px`, `navBar=0px`)
- **All required screens verified** (user does not use App Drawer or App Vault):
- **Home (`dump_20261228_225022_home.json`, Page 1/14):**
  - Zero truncation (`truncated=0`).
  - `com.miui.home:id/workspace` contains all **14 pages** at once (14 `FrameLayout` children + 1 `SeekBar` page indicator).
  - `SeekBar` exposes `contentDescription="Page X of 14 pages"` and 10 clickable dot `ImageView`s (`"1 screen"`..`"10 screen"`).
  - Every visible app icon is a clickable/long-clickable `TextView` with both `text` and `contentDescription` set to the exact label, plus exact `boundsInScreen`.
  - Exact 4×6 grid: cols `[38..324]`, `[324..610]`, `[610..896]`, `[896..1182]` (286px); rows `[260..570]`, `[570..880]`, `[880..1190]`, `[1190..1500]`, `[1500..1810]`, `[1810..2120]` (310px).
  - Dock (`com.miui.home:id/hotseat_content_screen`): `[12,2305,1208,2615]`, 4 icons.
  - Widgets: `com.miui.home:id/widget_container` (2 widgets on Page 1).
  - MIUI Cleaner shortcut: `clear_content_body` (`desc="Cleaner"`, dynamic percentage text e.g. `"41%"` / `"39%"` in `icon_title`).
  - Off-screen pages expose labels with `isVisibleToUser=false` and clipped/offset bounds (`left > 1220`, `right = 1220`).
- **Opened Folder (`dump_20261228_225031_folder.json`):**
  - Zero truncation (`truncated=0`).
  - Container IDs: `folder_cling`, `folder_cling_blur_view`, `folder`, `folder_header`, `folder_grid`, `folder_grid_view`, `folder_icon_1x1`.
  - Folder title: `com.miui.home:id/title` (`TextView`, `[156,626,1064,831]`).
  - Icons inside: **3-column grid** of clickable/long-clickable `TextView`s (`text` + `contentDescription` + exact `boundsInScreen`, cols `[168..454]`, `[464..750]`, `[760..1046]`, rows `286px` tall).
  - Note: While folder is open, `workspace` is absent from the active tree — clean state indicator.
  - Duplicate app labels confirmed inside folder (multi-location support required).
- **Large Folder (`dump_20261228_225113_large_folder.json`, Page 6/14):**
  - Zero truncation (`truncated=0`).
  - Container: clickable `RelativeLayout` (`desc=<folderName>`, bounds `[610,1500,1182,2120]` = 2×2 cells: `572×620px`).
  - **Every visible mini-icon inside is directly exposed** as a clickable `ImageView` with exact `contentDescription` and exact `boundsInScreen` (`133×133px` each in a 3×3 layout inside the folder!).
  - Folder title label: `com.miui.home:id/icon_title` at bottom `[610,2043,1182,2120]` — safe target for opening the folder without launching an app.
  - Duplicate app labels also confirmed on Page 6 (`Daily Deeds` ×2).
- **App Drawer & App Vault:** User does not enable either (Classic home screen mode).

## Phase 2 — App list, search, open
Status: **Completed (installed & launched on `1f1c4caf`; ready for user test)**

### Completed in Phase 2
- **Room DB (`AppKhojiDatabase` v1):** `installed_apps` (composite PK `packageName`, `activity`, `userSerial` for dual apps & same-named apps) + `app_locations` (multiple locations per app, 1-based `page`/`row`/`column`, `area = HOME|DOCK|DRAWER`, `source = SCAN|JSON|MANUAL`, `confirmed`). Added grid settings defaults (`rows=6`, `columns=4`, `drawerEnabled=false`) in DataStore.
- **Installed app sync (`InstalledAppsRepository`):** Discovers launchable apps across all user profiles (including Dual Apps) via `LauncherApps` + `UserManager`, auto-refreshes via `LauncherApps.Callback` on install/uninstall/update and on app start/resume, preserves user aliases & `lastUsedAt`, launches apps directly.
- **Runtime icon loader (`AppIconLoader`):** Async off-main-thread icon loader with bounded `LruCache` and Dual App badging.
- **Offline Bangla & fuzzy search (`AppSearchEngine`, `BanglaTransliterator`, `BuiltInBanglaAliases`):** Exact, prefix, word-prefix, initials, substring, built-in Bangla aliases (বিকাশ, নগদ, ইউটিউব, ফেসবুক, হোয়াটসঅ্যাপ, ঘড়ি, etc.), Bangla→Latin phonetic transliteration (`্যা→a`, `ngk→nk`, `tt→t`), user-editable aliases, Levenshtein typo tolerance, and recency tie-breaking.
- **Home/Search UI (`HomeScreen`, `HomeViewModel`, `AliasEditorDialog`):** Google-style rounded instant search bar, runtime icons, Dual/match badges, **Open** & **Where?** actions (Where shows Phase 3 placeholder snackbar), edit-aliases dialog, quick Setup/Diagnostics top-bar icons, service status banner.
- **Warnings cleaned:** Removed `runCatching` unused-result warnings in `DiagnosticsOverlayController` & `InstalledAppsRepository`.
- **Verified:**
  - `.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon`: **BUILD SUCCESSFUL** (14/14 unit tests passed, 0 compiler warnings).
  - Merged manifest: zero forbidden permissions (`INTERNET`, `QUERY_ALL_PACKAGES`, `SYSTEM_ALERT_WINDOW`).
  - Installed & launched on `1f1c4caf` (`pidof com.akash.appkhoji` = `27749`, zero crashes).

## Phase 3 — Navigator, find flow, highlight overlay (+ search cursor fix)
Status: **Completed (installed & launched on `1f1c4caf`; ready for real-device testing)**

### Bug fix from Phase 2
- Fixed search box cursor jump / reversed typing (`"camscaner"` → `"amscanerc"`): `OutlinedTextField` was bound to `uiState.query` bouncing asynchronously through `flowOn(Dispatchers.Default)`. Moved `query` to synchronous Compose `mutableStateOf` inside `HomeViewModel` fed into `snapshotFlow { query }` for background filtering.

### Completed in Phase 3
- **Platform-independent launcher domain:** `LauncherNode`, `LabelNormalizer` (strips unread counts, badges, `"39%"` percentages), `GridMath` (verified Redmi Turbo 3 4×6 home, dock, and 3-column folder grid math), `LauncherTreeParser` (uses real HyperOS 3 `com.miui.home` view IDs: `workspace`, `hotseat_content_screen`, `folder_cling`, `folder_grid_view`, `title`, `icon_title`, `clear_content_body`, `SeekBar` `"Page X of Y pages"` + clickable dots, 2×2 **Large Folder** mini-icons + safe `icon_title` tap bounds, off-screen workspace page peek!).
- **Navigator state machine (`NavigatorStateMachine`):** `GLOBAL_ACTION_HOME` → check visible page/dock → try saved location → fast HyperOS 3 tree peek & dot click jump → full page sweep (opening collapsed/large folders safely, bouncing back home on unexpected app launch) → approximate grid cell fallback → Not Found with **Open** & **Rescan**.
- **Driver (`AccessibilityLauncherDriver`):** Event-driven waits (`SharedFlow` from `onAccessibilityEvent` with timeouts, no blind sleeps), `dispatchGesture` percentage swipes, safe node caching.
- **Overlays (`TYPE_ACCESSIBILITY_OVERLAY` only):**
  - `HighlightOverlayController`: pulsing ring window (`FLAG_NOT_TOUCHABLE` so it NEVER blocks taps on the icon!) + separate clickable info/close chip (`পেজ X · রো Y · কলাম Z` / `ডক` / `ফোল্ডার` / `আনুমানিক`, auto-dismiss after 8s, on close tap, or on app launch!).
  - `StatusOverlayController`: progress pill with **Cancel** button + Not Found pill with **Open**, **Rescan**, and Close.
- **Safety & persistence:** Single operation at a time; cancels on user Cancel, leaving launcher, incoming call (`AudioManager.mode`), or `ACTION_SCREEN_OFF`. Persists discovered locations as `SCAN` without overwriting `MANUAL` entries.
- **Real-device bug fixes (verified via live `adb` logcat on `192.168.0.182:45129`):**
  - **Root cause of `"not found"` on YouTube:** HyperOS 3 exposes TWO `com.miui.home` windows — a 61px `TYPE_SYSTEM` gesture-pill bar (1 empty node, listed FIRST) and the real `TYPE_APPLICATION` launcher window (465 nodes). `AccessibilityLauncherDriver.currentSnapshot()` now filters strictly for `TYPE_APPLICATION` and selects the active/largest-area window.
  - Rethrow `CancellationException` instead of swallowing it as `LauncherUnavailable`.
  - Tightened `left_launcher` check to verify an actual active full-screen non-launcher `TYPE_APPLICATION` window (ignoring transient events from `"android"` / background accessibility tools).
  - Fixed 0-swipe first-page hits so `locationUpdated = true` when the found location isn't already saved identically in Room.
- **Verified:**
  - `.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon`: **BUILD SUCCESSFUL** (22/22 unit tests passed, 0 compiler warnings).
  - Installed on `adb-1f1c4caf-xZDXY9._adb-tls-connect._tcp`; `AppKhojiAccessibilityService` reconnected cleanly (`Accessibility service connected`).

### Next Phases
- Phase 4: Auto scan and review
- Phase 5: Manual editor, JSON import/export, AI prompt
- Phase 6: Floating bubble, home widget, Quick Settings tile
- Phase 7: Polish, custom icon, Settings
- Phase 8: Full test pass, signed release APK, final Bangla README
