# BUILD PROMPT: "AppKhoji", an Android app locator for Xiaomi

You are a senior Android engineer. Build this app completely: environment check, project creation, code, tests, signed release APK and final polish. No project exists yet.

## 0. Working rules
- Work phase by phase (section 12). After each phase: build, run the tests, fix all errors, then STOP and give me a short report **in Bangla** with exact steps to test on my phone. Continue only when I reply.
- Never claim something works on the device unless I confirmed it or you verified it through adb.
- Do not guess how the Xiaomi launcher exposes its views. Verify with the diagnostic tool (Phase 1) and adapt the code to real dumps.
- Use the latest **stable** Android Gradle Plugin, Kotlin, Compose BOM and libraries that are compatible with each other. Check them; do not rely on memory.
- Commit to git after every phase. Keep a README.md and PROGRESS.md.
- Ask me only when you are truly blocked. Otherwise choose a sensible default and note it.

## 1. Product
I search for any installed app, then either open it or ask "where is it?". For the second, the app goes to the home screen, swipes automatically to the right page, and draws a highlight circle around the icon.

- Personal project, very few users, young and tech-comfortable. No elderly-specific design.
- Distribution: **signed release APK only**. No Play Store.
- Target: **Xiaomi phones only** (MIUI / HyperOS, default launcher `com.miui.home`; also handle the POCO launcher `com.mi.android.globallauncher` if present).
- **No voice search.** No accounts, ads, analytics or INTERNET permission.

## 2. Setup and project creation
1. Check JDK, Android SDK, platform-tools, build-tools and adb. Install what is missing, or tell me exactly what to install.
2. Create a Gradle project (Kotlin DSL, version catalog, wrapper). Name `AppKhoji`, package `com.akash.appkhoji`, minSdk 29, targetSdk and compileSdk = latest stable.
3. Stack: Kotlin, Jetpack Compose with Material 3, MVVM, Coroutines/Flow, Room, DataStore, kotlinx.serialization. Manual dependency injection.
4. Tell me how to enable Developer options, USB debugging, "USB debugging (Security settings)" and "Install via USB" on Xiaomi.
5. Ask me once for my phone model, Android and HyperOS/MIUI version, or read them with adb.

## 3. Structure
```
app/src/main/java/com/akash/appkhoji/
  data/        (db, repository, json, installed apps)
  domain/      (search, matching, location models)
  service/     (AccessibilityService, navigator, scanner, overlays)
  ui/          (onboarding, home, editor, import, settings, diagnostics, search popup)
  widget/  tile/  receiver/
```

## 4. Permissions and onboarding
- AccessibilityService with `canRetrieveWindowContent`, `canPerformGestures`, `flagReportViewIds`, `flagRetrieveInteractiveWindows`.
- App list: `<queries>` with MAIN/LAUNCHER intent. No QUERY_ALL_PACKAGES. No SYSTEM_ALERT_WINDOW; all overlays use `TYPE_ACCESSIBILITY_OVERLAY`.
- Onboarding checklist with a live status and a button for each step, with fallbacks if a Xiaomi settings intent fails:
  1. Consent screen explaining what is read and that nothing leaves the phone.
  2. Allow restricted settings (App info, menu, "Allow restricted settings"), needed for sideloaded apps.
  3. Enable the accessibility service.
  4. Xiaomi "Display pop-up windows while running in the background".
  5. Autostart on, battery saver "No restrictions", lock the app in Recents.
- If the service gets killed or disabled, show a clear banner with a fix button.

## 5. Data model
Room tables: installed apps (packageName, activity, label, aliases, icon loaded at runtime) and locations (packageName, area = HOME | DOCK | DRAWER, page, row, column, folderName?, folderPage?, source = SCAN | JSON | MANUAL, updatedAt, confirmed). Grid settings: rows, columns, drawer on/off.
Page, row and column start at 1. Home page 1 is the leftmost real home page, not App Vault. Allow several locations per app. Handle dual apps and same-named apps.
Update the app list on install, uninstall and update, and on app start.

## 6. Accessibility engine
### Navigator (state machine)
- `GLOBAL_ACTION_HOME`, wait for the launcher window, then move to page 1: swipe toward the left pages until App Vault or a package change or no change is detected, then step back if needed.
- Swipe with `dispatchGesture`, using percentages of the real screen size. Wait for the gesture callback plus window/content events, with timeouts. No blind fixed sleeps.
- Read only nodes with `isVisibleToUser`. Match by label and content description (strip badge and unread-count text).
- Take position from `getBoundsInScreen`.
- Cancel immediately if the user touches the Cancel button, leaves the launcher, receives a call, or the screen turns off. Only one operation at a time.

### Find flow
1. Go to the saved page (open the folder or drawer if needed).
2. Verify the icon is really there and highlight it.
3. If not, search all pages, folders, dock and drawer, then update the saved location.
4. If the launcher exposes no usable node, fall back to the saved grid cell and label the result "approximate".
5. If not found, say so and offer "Open app" and "Rescan".

### Auto scan
- Walk all home pages, dock, folders and drawer; record labels, pages, rows, columns. Derive grid cells from bounds, counting empty cells and widgets correctly.
- Never launch apps or touch widgets while scanning. Xiaomi large folders launch an app when a large icon is tapped, so tap only the area that opens the folder. If an unexpected app opens, go back home and resume.
- Show progress and Cancel. Afterwards show a review screen: found, unmatched, missing. Never silently overwrite MANUAL entries.

### Highlight overlay
Pulsing circle plus a small label (page, row, column, folder). Correct for status bar, cutout and density. It must not block taps on the icon. Dismiss on tap of its close chip, on app launch, or after 8 seconds (configurable).

## 7. Input methods
1. Auto scan (default).
2. JSON import, export and share through the system file picker, plus paste from clipboard.
3. Manual editor: pick an app, set area, page, row, column, folder with a visual grid.

JSON:
```json
{"version":1,"grid":{"rows":6,"columns":4},
 "apps":[{"name":"WhatsApp","packageName":null,"area":"home","page":2,"row":3,"column":1,"folder":null,"folderPage":null}]}
```
- `packageName` is optional on import and always filled on export.
- Validate version, types and ranges; show readable errors. Strip Markdown code fences that AI tools add.
- Match by packageName first, then exact label, then fuzzy. Show a preview where I confirm uncertain matches, then choose Merge or Replace.

### "Copy AI prompt" button
Fill `{APP_LIST}` with installed app labels, then copy:
```
These are screenshots of my Xiaomi home screen pages, dock, folders and app drawer, attached in order.
Return only valid JSON in this format:
{"version":1,"grid":{"rows":R,"columns":C},"apps":[{"name":"","area":"home|dock|drawer","page":1,"row":1,"column":1,"folder":null,"folderPage":null}]}
Rules: page, row and column start at 1. Count empty cells and widget space. For apps inside a folder, page/row/column are the folder's position and folderPage is the page inside it.
Use names exactly as in this installed app list: {APP_LIST}
Do not guess apps that are not visible.
```
Above the button, remind me to hide private notifications or widgets before sending screenshots to any AI.

## 8. Search
- Instant, offline. Each result has two actions: **Open** and **Where is it?**
- Case-insensitive, partial, initials, typo-tolerant (edit distance).
- Bangla support: built-in aliases for common apps (বিকাশ=bKash, নগদ=Nagad, ইউটিউব=YouTube, ফেসবুক=Facebook, হোয়াটসঅ্যাপ=WhatsApp, etc.), basic Bangla-to-Latin transliteration, and user-editable aliases.
- Rank exact, then prefix, then fuzzy; recently used first on ties.

## 9. Entry points
All share one search popup (transparent Activity, keyboard opens automatically, Google-style rounded search box).
- **Floating bubble:** draggable, snaps to edge, remembers position, can be turned off, hidden during scanning.
- **Home widget:** looks like a search bar; tapping opens the popup.
- **Quick Settings tile:** opens the popup (use the PendingIntent API on newer Android).
- In-app search on the main screen.

## 10. UI
Modern Material 3, dynamic color, light and dark, smooth but light animations. Bangla (default) and English string resources; no hard-coded strings. Screens: Onboarding, Home/Search, All apps and locations, Editor, Import/Export, Scan review, Settings, Diagnostics.

## 11. Quality, privacy, release
- Unit tests: JSON parsing and validation, fuzzy and Bangla matching, grid math, navigator state machine with fake node trees.
- Screen content stays on the phone. No logging of screen text in release builds. Ignore windows other than the launcher.
- Release: R8 and resource shrinking with correct keep rules; generate a signing keystore; keep passwords in a git-ignored `keystore.properties`; never commit the keystore. Tell me to back both up.
- Output `AppKhoji-v1.0.0.apk` and verify the signature. Re-test the release build, not only debug.

## 12. Phases
0. Environment, project, theme, empty app running on my phone.
1. Onboarding, accessibility service, **Diagnostics**: overlay button that saves the current launcher node tree to a file. Ask me to capture home, folder, large folder, drawer and App Vault. Report what is readable before continuing.
2. App list, search, open.
3. Navigator, find flow, highlight. This is the main risk; iterate until reliable on my phone.
4. Auto scan and review.
5. Manual editor, JSON import/export, AI prompt.
6. Bubble, widget, tile.
7. Polish: icon, splash, empty and error states, Settings (swipe speed, highlight duration, bubble, language, clear data).
8. Full test pass, signed release APK, final README in Bangla.

## Definition of done
On my phone: search an app and open it; "Where is it?" highlights the correct icon on a home page, in the dock, in a folder and in the drawer (if enabled); a moved app is found and updated; JSON export then import gives the same data; all three entry points work after a reboot.

Start now with Phase 0.
