package com.akash.appkhoji.domain.search

/**
 * Curated Bangla & Banglish aliases for popular apps (especially common in Bangladesh & Xiaomi phones).
 * Keys are lowercase English app labels or package hints.
 */
object BuiltInBanglaAliases {

    private val byLabelLower: Map<String, List<String>> = mapOf(
        // Payments & local Bangladesh apps
        "bkash" to listOf("বিকাশ", "bikash", "b kash", "বিকাস"),
        "nagad" to listOf("নগদ", "nogod", "nagod"),
        "rocket" to listOf("রকেট", "dbbl"),
        "upay" to listOf("উপায়", "উপায়"),
        "cellfin" to listOf("সেলফিন"),
        "pathao" to listOf("পাঠাও"),
        "uber" to listOf("উবার"),
        "daraz" to listOf("দারাজ"),
        "foodpanda" to listOf("ফুডপান্ডা", "ফুড পান্ডা"),
        "mybl" to listOf("মাইবিএল", "বাংলালিংক", "banglalink"),
        "mygp" to listOf("মাইজিপি", "গ্রামীণফোন", "grameenphone", "gp"),
        "myrobi" to listOf("মাইরবি", "রবি", "robi"),
        "myairtel" to listOf("এয়ারটেল", "airtel"),
        "alaap" to listOf("আলাপ"),
        "hishabee business" to listOf("হিসাবী", "হিসাবি"),
        "patient aid" to listOf("পেশেন্ট এইড"),
        "ridmik keyboard" to listOf("রিদমিক", "বাংলা কিবোর্ড"),

        // Social & messaging
        "whatsapp" to listOf("হোয়াটসঅ্যাপ", "হোয়াটসঅ্যাপ", "হোয়াটস্যাপ", "হটস্যাপ", "wa", "whats app"),
        "whatsapp business" to listOf("হোয়াটসঅ্যাপ বিজনেস", "ওয়াটসঅ্যাপ বিজনেস"),
        "facebook" to listOf("ফেসবুক", "ফেচবুক", "fb", "face book"),
        "messenger" to listOf("মেসেঞ্জার", "মেসেন্জার", "msg"),
        "instagram" to listOf("ইনস্টাগ্রাম", "ইন্সটাগ্রাম", "insta", "ig"),
        "telegram" to listOf("টেলিগ্রাম", "tg"),
        "imo" to listOf("ইমো"),
        "snapchat" to listOf("স্ন্যাপচ্যাট", "স্ন্যাপ"),
        "tiktok" to listOf("টিকটক", "টিক টক"),
        "twitter" to listOf("টুইটার", "এক্স"),
        "x" to listOf("টুইটার", "এক্স"),
        "linkedin" to listOf("লিংকডইন"),
        "discord" to listOf("ডিসকর্ড"),
        "viber" to listOf("ভাইবার"),
        "skype" to listOf("স্কাইপ"),

        // Media & entertainment
        "youtube" to listOf("ইউটিউব", "ইউ টিউব", "yt", "you tube"),
        "yt music" to listOf("ওয়াইটি মিউজিক", "ইউটিউব মিউজিক", "গান", "music"),
        "spotify" to listOf("স্পটিফাই", "গান"),
        "mx player" to listOf("এমএক্স প্লেয়ার", "ভিডিও প্লেয়ার"),
        "vlc" to listOf("ভিএলসি", "ভিডিও"),
        "netflix" to listOf("নেটফ্লিক্স"),
        "moviebox" to listOf("মুভিবক্স", "মুভি"),
        "snaptube" to listOf("স্ন্যাপটিউব"),

        // Google suite
        "google" to listOf("গুগল"),
        "chrome" to listOf("ক্রোম", "ব্রাউজার"),
        "gmail" to listOf("জিমেইল", "ইমেইল", "মেইল", "mail"),
        "maps" to listOf("ম্যাপস", "ম্যাপ", "মানচিত্র", "গুগল ম্যাপস"),
        "drive" to listOf("ড্রাইভ", "গুগল ড্রাইভ"),
        "photos" to listOf("ফটোস", "ফটো", "ছবি", "গুগল ফটোস"),
        "play store" to listOf("প্লে স্টোর", "প্লেস্টোর", "ps", "store"),
        "translate" to listOf("ট্রান্সলেট", "অনুবাদ"),
        "keep notes" to listOf("কিপ নোটস", "নোটস", "নোট"),
        "meet" to listOf("মিট", "গুগল মিট"),
        "find hub" to listOf("ফাইন্ড হাব"),

        // System & Xiaomi apps
        "phone" to listOf("ফোন", "কল", "ডায়ালার", "dialer"),
        "messages" to listOf("মেসেজ", "এসএমএস", "sms", "ম্যাসেজ"),
        "messaging" to listOf("মেসেজ", "এসএমএস", "sms"),
        "contacts" to listOf("কনট্যাক্টস", "কন্টাক্ট", "নম্বর", "নাম্বার"),
        "camera" to listOf("ক্যামেরা", "ক্যাম"),
        "gallery" to listOf("গ্যালারি", "গ্যালারী", "ছবি", "ফটো"),
        "settings" to listOf("সেটিংস", "সেটিং"),
        "calculator" to listOf("ক্যালকুলেটর", "হিসাব", "calc"),
        "calendar" to listOf("ক্যালেন্ডার", "তারিখ"),
        "clock" to listOf("ক্লক", "ঘড়ি", "ঘড়ি", "অ্যালার্ম", "alarm"),
        "file manager" to listOf("ফাইল ম্যানেজার", "ফাইল", "files"),
        "cx file explorer" to listOf("সিএক্স ফাইল", "ফাইল এক্সপ্লোরার"),
        "recorder" to listOf("রেকর্ডার", "ভয়েস রেকর্ডার"),
        "notes" to listOf("নোটস", "নোট"),
        "security" to listOf("সিকিউরিটি", "নিরাপত্তা", "ক্লিনার"),
        "cleaner" to listOf("ক্লিনার"),
        "themes" to listOf("থিমস", "থিম"),
        "weather" to listOf("ওয়েদার", "আবহাওয়া"),
        "browser" to listOf("ব্রাউজার", "ইন্টারনেট"),
        "mi remote" to listOf("রিমোট", "এমআই রিমোট"),
        "camscanner" to listOf("ক্যামস্ক্যানার", "স্ক্যানার"),
        "remini" to listOf("রেমিনি"),
        "binance" to listOf("বাইন্যান্স", "বাইনান্স"),
    )

    private val byPackageContains: Map<String, List<String>> = mapOf(
        "com.bKash" to listOf("বিকাশ", "bikash"),
        "com.konasl.nagad" to listOf("নগদ", "nogod"),
        "com.whatsapp" to listOf("হোয়াটসঅ্যাপ", "wa"),
        "com.facebook.katana" to listOf("ফেসবুক", "fb"),
        "com.facebook.orca" to listOf("মেসেঞ্জার"),
        "com.google.android.youtube" to listOf("ইউটিউব", "yt"),
        "com.android.vending" to listOf("প্লে স্টোর", "প্লেস্টোর"),
        "com.android.camera" to listOf("ক্যামেরা"),
        "com.miui.gallery" to listOf("গ্যালারি", "ছবি"),
        "com.android.settings" to listOf("সেটিংস"),
        "com.miui.calculator" to listOf("ক্যালকুলেটর", "হিসাব"),
        "com.android.deskclock" to listOf("ঘড়ি", "অ্যালার্ম"),
        "com.miui.securitycenter" to listOf("সিকিউরিটি", "ক্লিনার"),
        "com.android.fileexplorer" to listOf("ফাইল ম্যানেজার", "ফাইল"),
    )

    fun aliasesFor(label: String, packageName: String): List<String> {
        val result = linkedSetOf<String>()
        byLabelLower[label.trim().lowercase()]?.let(result::addAll)
        val pkgLower = packageName.lowercase()
        byPackageContains.forEach { (hint, aliases) ->
            if (pkgLower.contains(hint.lowercase())) {
                result.addAll(aliases)
            }
        }
        return result.toList()
    }
}
