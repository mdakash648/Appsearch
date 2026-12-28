# Appsearch (অ্যাপসার্চ)

শাওমি (**HyperOS / MIUI** এবং **POCO Launcher**) ফোনের জন্য **সম্পূর্ণ অফলাইন** অ্যান্ড্রয়েড অ্যাপ সার্চ ও লোকেটর। যেকোনো ইনস্টল করা অ্যাপ বাংলা বা ইংরেজিতে মুহূর্তেই খুঁজুন, সরাসরি খুলুন অথবা **“কোথায়?”** চাপুন — অ্যাপ নিজেই হোম স্ক্রিনে গিয়ে সরাসরি সঠিক পেজে জাম্প করে (এবং বড় ফোল্ডারের ভেতরে স্ক্রল করে) আইকনের চারপাশে পালসিং হাইলাইট রিং দেখাবে।

---

## মূল বৈশিষ্ট্যসমূহ

- **১০০% অফলাইন ও গোপনীয়:** কোনো `INTERNET`, `QUERY_ALL_PACKAGES` বা `SYSTEM_ALERT_WINDOW` পারমিশন নেই। সব ওভারলে `TYPE_ACCESSIBILITY_OVERLAY` দিয়ে চলে। কোনো অ্যাকাউন্ট, বিজ্ঞাপন বা অ্যানালিটিক্স নেই।
- **বাংলা ও ফাজি সার্চ ইঞ্জিন:**
  - `exact`, `prefix`, `word-prefix`, `initials` (`wa`, `fm`, `yt`), `substring` ও বানান ভুলের সহনশীলতা (Levenshtein edit distance)।
  - বিল্ট-ইন বাংলা অ্যালিয়াস (বিকাশ, নগদ, ইউটিউব, ফেসবুক, হোয়াটসঅ্যাপ, ঘড়ি, ক্যামেরা, গ্যালারি ইত্যাদি)।
  - অফলাইন বাংলা→ল্যাটিন উচ্চারণ ম্যাচ (transliteration)।
  - প্রতিটি অ্যাপের জন্য **কাস্টম বাংলা/ইংরেজি উপনাম** যোগ করার সুবিধা।
  - ডুয়াল অ্যাপ (Dual Apps) ও একই নামের একাধিক অ্যাপ আলাদাভাবে সমর্থিত।
- **HyperOS 3 লঞ্চার সাপোর্ট:** আসল `com.miui.home` নোড ট্রি ডাম্পের ওপর ভিত্তি করে তৈরি (`workspace`, `hotseat_content_screen`, সাধারণ ফোল্ডার, ২×২ বড় ফোল্ডার ও মিনি-আইকন, `SeekBar` পেজ ইন্ডিকেটর, `folder_grid_view`)।
- **অটো স্ক্যান ও ডিরেক্ট জাম্প:**
  - একবার **অটো স্ক্যান** চালালেই সব হোম পেজ, ডক ও ফোল্ডার (**ভার্টিকেল ও হরিজন্টাল স্ক্রলসহ**) ঘুরে সব অ্যাপের অবস্থান অটোমেটিক Room ডেটাবেসে সেভ হয়।
  - `MANUAL` এন্ট্রি কখনো ওভাররাইট হয় না; শেষে `পাওয়া`, `অমিলা` ও `মিসিং` রিভিউ স্ক্রিন দেখায়।
  - একবার ম্যাপ হয়ে গেলে পরবর্তীতে **“কোথায়?”** চাপলে আর সব পেজ ঘুরে দেখে না — **সরাসরি** সেই পেজ ও ফোল্ডারে চলে যায় (এবং দরকারমতো ফোল্ডার স্ক্রল করে)।
- **ম্যানুয়াল এডিটর, JSON ও AI প্রম্পট:**
  - ভিজুয়াল গ্রিড দেখে হাতে অবস্থান সেট/মুছা (`MANUAL`)।
  - JSON ইমপোর্ট/এক্সপোর্ট/শেয়ার/ক্লিপবোর্ড পেস্ট (Markdown code fence অটো-স্ট্রিপ ও ভ্যালিডেশনসহ, `Merge` বা `Replace` অপশন)।
  - প্রাইভেসি সতর্কতাসহ **“Copy AI prompt”** বাটন।
- **৩টি দ্রুত এন্ট্রি পয়েন্ট (একই স্বচ্ছ সার্চ পপআপ খোলে, কিবোর্ড অটো-ওপেন):**
  - **Floating Search Bubble** (ড্র্যাগযোগ্য, এজে স্ন্যাপ করে, অবস্থান মনে রাখে, স্ক্যান/খোঁজার সময় লুকিয়ে থাকে)
  - **Home Screen Search Widget**
  - **Quick Settings Tile**
- **কাস্টমাইজযোগ্য সেটিংস:** ফ্লোটিং বাবল অন/অফ, সোয়াইপ স্পিড, হাইলাইট সময়কাল, হোম গ্রিড সেটিংস/ড্রয়ার, ভাষা (**বাংলা / English / সিস্টেম**) ও ডেটা ক্লিয়ার।
- **নিরাপত্তা:** একবারে ১টি অপারেশন চলে; **বাতিল** চাপলে, লঞ্চার ছেড়ে অন্য অ্যাপে গেলে, কল এলে বা স্ক্রিন বন্ধ হলে সাথে সাথেই থামে। পালসিং রিংটি আইকনে ট্যাপ ব্লক করে না।

---

## শাওমি ফোনে সেটআপ নির্দেশিকা

১. অ্যাপ ইনস্টল করে **Appsearch** খুলুন এবং উপরের **চেকলিস্ট** আইকনে যান।  
২. নিচের ৫টি ধাপ সম্পন্ন করুন:
   - সম্মতি দিন
   - **App Info → (⋮) → Allow restricted settings** চালু করুন
   - **Accessibility → Downloaded apps → Appsearch → চালু** করুন
   - **Other permissions → Display pop-up windows while running in the background → Always allow** দিন
   - **Autostart চালু**, **Battery saver → No restrictions**, ও **Recents-এ Lock** করে দিন

---

## বিল্ড করার নিয়ম

> **নোট:** এই রিপোজিটরিতে কোনো release APK, keystore বা `keystore.properties` রাখা হয়নি।

```powershell
# ডিবাগ বিল্ড ও ইউনিট টেস্ট
.\gradlew.bat testDebugUnitTest assembleDebug

# সাইন করা রিলিজ বিল্ড (প্রথমে নিচের মতো keystore.properties তৈরি করুন)
.\gradlew.bat assembleRelease
```

রিলিজ সাইনিংয়ের জন্য প্রজেক্টের রুট ফোল্ডারে `keystore.properties` ফাইল তৈরি করুন (`.gitignore`-এ যুক্ত আছে):

```properties
storeFile=/path/to/your-release.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=YOUR_KEY_ALIAS
keyPassword=YOUR_KEY_PASSWORD
```

---

## প্রযুক্তি স্ট্যাক

- **Build:** Gradle `9.6.1`, AGP `9.5.3` (built-in Kotlin), Kotlin `2.5.0`, KSP `2.3.16`
- **SDK:** `minSdk = 29`, `targetSdk = 37`, `compileSdk = 37`
- **UI:** Jetpack Compose (BOM `2026.09.00`), Material 3, Dynamic Color, Navigation Compose
- **Data:** Room `2.8.5`, DataStore Preferences `1.3.0`, kotlinx.serialization `1.13.0`, Coroutines `1.11.0`
- **Architecture:** MVVM, Manual Dependency Injection

## প্রজেক্ট স্ট্রাকচার

```text
app/src/main/java/com/akash/appkhoji/
  data/      (db, apps, json, prefs, diagnostics, repository)
  domain/    (search, launcher parser, navigator, scanner, models)
  service/   (AccessibilityService, driver, overlays, floating bubble)
  ui/        (home, onboarding, diagnostics, scan, apps, editor, importexport, settings, popup)
  widget/    (SearchWidgetProvider)
  tile/      (SearchTileService)
```

---

## টেস্ট কভারেজ

ইউনিট টেস্টে যাচাই করা হয়েছে:
- `AppInfoConstantsTest` — সাপোর্টেড লঞ্চার ও গ্রিড কনস্ট্যান্টস
- `AppSearchEngineTest` — exact/prefix/initials/fuzzy, বাংলা অ্যালিয়াস, বাংলা→ল্যাটিন ট্রান্সলিটারেশন, ডুয়াল অ্যাপ ও recency র‍্যাঙ্কিং
- `Phase1DiagnosticsTest` — নোড ট্রি সামারি, ডাম্প সিরিয়ালাইজেশন ও হেলথ স্টেট
- `Phase3NavigatorTest` — ব্যাজ স্ট্রিপিং, গ্রিড ম্যাথ, HyperOS 3 পার্সার (বড় ফোল্ডার ও Cleaner সহ), ডাইরেক্ট ডট জাম্প, ফোল্ডার সার্চ, ০-সোয়াইপ সেভ ও বাতিল
- `Phase4ScannerTest` — অটো স্ক্যান ও `MANUAL` সুরক্ষা
- `Phase5JsonTest` — Markdown fence স্ট্রিপিং, ভ্যালিডেশন, রাউন্ড-ট্রিপ এক্সপোর্ট/ইমপোর্ট ও AI প্রম্পট
- `Phase6FolderScrollTest` — লম্বা ভার্টিকেল ফোল্ডার স্ক্রলিং (ডুপ্লিকেট ছাড়া), সেভ করা পেজ/ফোল্ডারে ডিরেক্ট জাম্প ও হরিজন্টাল ফলব্যাক
