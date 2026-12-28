# AppKhoji (অ্যাপখোঁজি)

শাওমি (MIUI / HyperOS ও POCO Launcher) ফোনের জন্য অফলাইন অ্যাপ লোকেটর। যেকোনো ইনস্টল করা অ্যাপ মুহূর্তেই সার্চ করুন, সরাসরি খুলুন অথবা **"কোথায় আছে?"** দিলে অ্যাপ নিজেই হোম স্ক্রিনে গিয়ে সঠিক পেজে সোয়াইপ করে আইকনটি হাইলাইট করবে।

## মূল বৈশিষ্ট্য (পরিকল্পিত)
- কোনো অ্যাকাউন্ট, বিজ্ঞাপন, অ্যানালিটিক্স বা `INTERNET` পারমিশন নেই।
- `QUERY_ALL_PACKAGES` ও `SYSTEM_ALERT_WINDOW` ছাড়াই `<queries>` এবং `TYPE_ACCESSIBILITY_OVERLAY` ব্যবহার।
- বাংলা (ডিফল্ট) ও ইংরেজি ভাষা সমর্থন, Material 3 এবং ডাইনামিক কালার।
- টার্গেট লঞ্চার: `com.miui.home` এবং `com.mi.android.globallauncher`।
- বিতরণ: সাইন করা রিলিজ APK (`AppKhoji-v1.0.0.apk`)।

## প্রযুক্তি স্ট্যাক
- **Gradle:** 9.6.1 (Kotlin DSL, Version Catalog, Wrapper)
- **AGP:** 9.5.3 (built-in Kotlin)
- **Kotlin:** 2.5.0 | **KSP:** 2.3.16
- **SDK:** `minSdk = 29`, `targetSdk = 37`, `compileSdk = 37`
- **UI:** Jetpack Compose (BOM `2026.09.00`), Material 3, Navigation Compose
- **Data:** Room `2.8.5`, DataStore Preferences `1.3.0`, kotlinx.serialization `1.13.0`, Coroutines `1.11.0`
- **Architecture:** MVVM, Manual DI

## প্রজেক্ট স্ট্রাকচার
```text
app/src/main/java/com/akash/appkhoji/
  data/      (db, repository, json, installed apps)
  domain/    (search, matching, location models)
  service/   (AccessibilityService, navigator, scanner, overlays)
  ui/        (theme, onboarding, home, editor, import, settings, diagnostics, search popup)
  widget/    tile/    receiver/
```

## বিল্ড ও টেস্ট
```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```
