# Appsearch (অ্যাপসার্চ)

শাওমি (HyperOS / MIUI ও POCO Launcher) ফোনের জন্য **সম্পূর্ণ অফলাইন** অ্যাপ সার্চ ও লোকেটর অ্যাপ। যেকোনো ইনস্টল করা অ্যাপ বাংলা বা ইংরেজিতে মুহূর্তেই খুঁজুন, সরাসরি খুলুন অথবা **“কোথায়?”** চাপুন — অ্যাপ নিজেই হোম স্ক্রিনে গিয়ে সঠিক পেজে সোয়াইপ করে (এবং প্রয়োজনে ফোল্ডার খুলে) আইকনের চারপাশে পালসিং হাইলাইট রিং দেখাবে।

## প্রধান বৈশিষ্ট্য
- **অফলাইন ও গোপনীয়:** কোনো `INTERNET`, `QUERY_ALL_PACKAGES` বা `SYSTEM_ALERT_WINDOW` পারমিশন নেই। সব ওভারলে `TYPE_ACCESSIBILITY_OVERLAY` দিয়ে চলে। কোনো অ্যাকাউন্ট, বিজ্ঞাপন বা অ্যানালিটিক্স নেই।
- **বাংলা ও ফাজি সার্চ:** exact, prefix, word-prefix, initials (`wa`, `fm`, `yt`), বানান ভুল সহনশীলতা, বিল্ট-ইন বাংলা অ্যালিয়াস (বিকাশ, নগদ, ইউটিউব, ফেসবুক, হোয়াটসঅ্যাপ, ঘড়ি ইত্যাদি), বাংলা→ল্যাটিন উচ্চারণ ম্যাচ ও কাস্টম উপনাম।
- **HyperOS 3 লঞ্চার সাপোর্ট:** Redmi Turbo 3 (`OS3.0.307.0.WNPCNXM`, `com.miui.home`)-এর আসল নোড ট্রি ডাম্পের ভিত্তিতে নির্মিত (`workspace`, `hotseat_content_screen`, সাধারণ ফোল্ডার, ২×২ বড় ফোল্ডার ও মিনি-আইকন, `SeekBar` পেজ ইন্ডিকেটর)।
- **অটো স্ক্যান ও রিভিউ:** এক ট্যাপেই সব পেজ, ডক ও ফোল্ডার ঘুরে সব অ্যাপের অবস্থান সংগ্রহ করে; `MANUAL` এন্ট্রি কখনো ওভাররাইট করে না।
- **ম্যানুয়াল এডিটর ও JSON / AI Prompt:** ভিজুয়াল গ্রিড দেখে হাতে অবস্থান সেট, JSON ইমপোর্ট/এক্সপোর্ট/শেয়ার/ক্লিপবোর্ড পেস্ট (Markdown code fence অটো-স্ট্রিপ করে) এবং **“Copy AI prompt”** বাটন।
- **৩টি দ্রুত এন্ট্রি পয়েন্ট:**
  - **Floating Search Bubble** (ড্র্যাগযোগ্য, এজে স্ন্যাপ করে, বন্ধ করা যায়, স্ক্যান/খোঁজার সময় লুকিয়ে থাকে)
  - **Home Screen Search Widget**
  - **Quick Settings Tile**
  - *(তিনটিই একই স্বচ্ছ সার্চ পপআপ খোলে — কিবোর্ড অটো-ওপেন হয়!)*
- **সেটিংস:** ফ্লোটিং বাবল, সোয়াইপ স্পিড, হাইলাইট সময়কাল, হোম গ্রিড, ভাষা (বাংলা / English / সিস্টেম) ও ডেটা ক্লিয়ার।

## ডাউনলোড / রিলিজ APK
- ফাইল: `Appsearch-v1.0.0.apk` (R8 ও রিসোর্স শ্রিঙ্কিংসহ সাইন করা রিলিজ বিল্ড)
- সাইনিং কীস্টোর: `D:\android app sing key\appsearch-release.jks` *(এবং লোকাল `keystore.properties` — উভয়ই ব্যাকআপ করে রাখুন; কোনোটিই git-এ কমিট করা হয়নি)*
- প্যাকেজ আইডি: `com.akash.appkhoji` | `minSdk = 29` | `targetSdk = 37` | `compileSdk = 37`

## শাওমি ফোনে প্রথমবার সেটআপ
1. APK ইনস্টল করে **Appsearch** খুলুন।
2. উপরের **চেকলিস্ট** আইকনে গিয়ে ৫টি ধাপ সম্পন্ন করুন:
   - সম্মতি দিন
   - **App Info → (⋮) → Allow restricted settings**
   - **Accessibility → Downloaded apps → Appsearch → চালু**
   - **Other permissions → Display pop-up windows while running in the background → Always allow**
   - **Autostart চালু**, **Battery saver → No restrictions**, ও **Recents-এ Lock**

## বিল্ড ও টেস্ট
```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
.\gradlew.bat assembleRelease
```

## প্রযুক্তি স্ট্যাক
- Gradle `9.6.1`, AGP `9.5.3` (built-in Kotlin), Kotlin `2.5.0`, KSP `2.3.16`
- Jetpack Compose (BOM `2026.09.00`), Material 3, Dynamic Color, Navigation Compose
- Room `2.8.5`, DataStore Preferences `1.3.0`, kotlinx.serialization `1.13.0`, Coroutines `1.11.0`
- Manual Dependency Injection, MVVM
