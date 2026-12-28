package com.akash.appkhoji.domain.launcher

/**
 * Strips unread counts, notification badges, percentages, and extra punctuation
 * that Xiaomi / Android launchers append to icon labels or content descriptions.
 */
object LabelNormalizer {
    private val trailingCountRegex = Regex(
        """[\s,·•\-:|]+(\d+\+?|\d+%|new|unread|notifications?|\(\d+\+?\)|\[\d+\+?\])$""",
        RegexOption.IGNORE_CASE,
    )
    private val trailingNotificationPhraseRegex = Regex(
        """[,\s]+\d+\+?\s*(unread|new|notification|notifications|message|messages|টি নোটিফিকেশন|টি নতুন).*$""",
        RegexOption.IGNORE_CASE,
    )
    private val purePercentageRegex = Regex("""^\d+%$""")
    private val whitespaceRegex = Regex("""\s+""")

    fun normalize(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var s = raw.trim().replace('\u00A0', ' ')
        if (purePercentageRegex.matches(s)) return ""

        // Repeatedly strip trailing unread/badge suffixes (e.g., "WhatsApp, 3 notifications" or "imo 2")
        var prev: String
        do {
            prev = s
            s = s.replace(trailingNotificationPhraseRegex, "").trim()
            s = s.replace(trailingCountRegex, "").trim()
        } while (s != prev && s.isNotEmpty())

        return s.replace(whitespaceRegex, " ").trim()
    }

    fun isSameLabel(a: String?, b: String?): Boolean {
        val na = normalize(a).lowercase()
        val nb = normalize(b).lowercase()
        return na.isNotEmpty() && na == nb
    }

    fun labelScore(nodeLabel: String?, targetLabel: String): Int {
        val n = normalize(nodeLabel).lowercase()
        val t = normalize(targetLabel).lowercase()
        if (n.isEmpty() || t.isEmpty()) return 0
        if (n == t) return 100
        if (n.replace(" ", "") == t.replace(" ", "")) return 95
        if (n.startsWith(t) && n.length <= t.length + 3) return 80
        return 0
    }
}
