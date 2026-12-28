# Appsearch (formerly AppKhoji) Progress

## Summary
- **Phase 0** (`d5235ce`): Project setup, Gradle 9.6.1 / AGP 9.5.3 / Kotlin 2.5.0 / Compose BOM 2026.09.00, Material 3 theme.
- **Phase 1** (`d79e4cb`, `da447f7`, `c4d6c01`): Onboarding checklist, `AccessibilityService`, Diagnostics overlay & node-tree dumper. Verified real HyperOS 3 `com.miui.home` dumps on Redmi Turbo 3 (`OS3.0.307.0.WNPCNXM`, `1220×2712`, Android 16).
- **Phase 2** (`790624d`): Room DB (`installed_apps`, `app_locations`), `LauncherApps` sync (with Dual Apps), runtime icon loader, offline Bangla & fuzzy search engine, alias editor.
- **Phase 3** (`87273fe`, `97f23dc`): Search cursor bug fix, HyperOS 3 Navigator, Find flow, non-blocking pulsing highlight ring, Status/Cancel/Not-Found overlay, `TYPE_APPLICATION` window selection fix, 0-swipe save fix. Confirmed working on real device by user.
- **Phase 4**: `AutoScannerStateMachine` & `ScanReviewScreen` (scans all home pages, dock, collapsed folders, large folders; never launches apps or overwrites `MANUAL` entries; review tabs: Found / Unmatched / Missing).
- **Phase 5**: `LocationJsonCodec` (strips Markdown code fences, validates version/types/ranges, package→label→fuzzy matching, Merge/Replace), `LocationEditorScreen` (visual interactive grid picker), `ImportExportScreen` (system file picker, clipboard paste, share, privacy warning + Copy AI prompt), `AllAppsScreen`.
- **Phase 6**: `FloatingBubbleController` (`TYPE_ACCESSIBILITY_OVERLAY`, draggable, edge-snap, persisted position, hidden during scan/find), `SearchWidgetProvider` + layout, `SearchTileService` (`PendingIntent` API on Android 14+), transparent `SearchPopupActivity` (auto-focus keyboard).
- **Phase 7**: Renamed app to **`Appsearch`** (Bangla & English), polished adaptive + monochrome vector icon, `SettingsScreen` (bubble toggle, swipe speed, highlight duration, grid size/drawer, language Bangla/English/System, clear locations/data).
- **Phase 8**: Generated 100-year signing keystore (stored outside repo) + git-ignored `keystore.properties`, configured release signing with R8 & resource shrinking, built & verified **`Appsearch-v1.0.0.apk`** (**3.4 MB** with IconKitchen icon, v2 signature valid), updated Bangla `README.md`.
- **Post-release fixes (`4e4586b`)**: Direct jump from saved location map without full sweep, auto-save after Auto Scan, and vertical + horizontal in-folder scrolling for large folders in both Scan and Find.
- **Final unit tests**: **31/31 passed** (`Phase6FolderScrollTest`: 4 added).

## Final Verification
- `.\gradlew.bat testDebugUnitTest assembleRelease --no-daemon`: **BUILD SUCCESSFUL** (R8 + lintVitalRelease passed, 0 compiler warnings).
- Unit tests: **27/27 passed** (`AppInfoConstantsTest`: 2, `AppSearchEngineTest`: 8, `Phase1DiagnosticsTest`: 4, `Phase3NavigatorTest`: 8, `Phase4ScannerTest`: 1, `Phase5JsonTest`: 4).
- Signature check (`apksigner verify --verbose --print-certs`): **Verifies** (v2, `CN=Akash, OU=Akash, O=Akash, L=Dhaka, ST=Dhaka, C=BD`, RSA 2048).
- Merged release manifest permissions: ONLY `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` (zero `INTERNET`, zero `QUERY_ALL_PACKAGES`, zero `SYSTEM_ALERT_WINDOW`).
- Release APK on-device install test: Skipped (device disconnected from wireless `adb` during build; ready to install manually or via `adb install`).
