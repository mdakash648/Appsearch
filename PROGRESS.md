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

### Status
Phase 1 is **COMPLETE** and verified on real hardware. Ready for Phase 2 upon user confirmation.

### Next Phases
- Review real dumps from Redmi Turbo 3 (Home, Folder, Large Folder, Drawer, App Vault) before starting Phase 2.
- Phase 2: App list, search, open
- Phase 3: Navigator, find flow, highlight overlay
- Phase 4: Auto scan and review
- Phase 5: Manual editor, JSON import/export, AI prompt
- Phase 6: Floating bubble, home widget, Quick Settings tile
- Phase 7: Polish, custom icon, Settings
- Phase 8: Full test pass, signed release APK, final Bangla README
