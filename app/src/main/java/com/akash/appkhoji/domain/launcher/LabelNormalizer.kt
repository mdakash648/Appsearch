package com.akash.appkhoji.domain.launcher

/**
 * Strips unread counts, notification badges, percentages, and extra punctuation
 * that Xiaomi / HyperOS / Android launchers append to icon labels or content descriptions.
 *
 * Verified real HyperOS 3 examples:
 * - "Settings: 1 new notification" -> "Settings"
 * - "eWeLink: 1 new notification"  -> "eWeLink"
 * - "WhatsApp, 3 notifications"    -> "WhatsApp"
 * - "39%"                          -> ""
 */
object LabelNormalizer {
    private val trailingNotificationPhraseRegex = Regex(
        """[:,\s·•\-|]+\d+\+?\s*(?:new\s+|unread\s+)?(?:unread|new|notification|notifications|message|messages|alert|alerts|item|items|টি নোটিফিকেশন|টি নতুন|টি মেসেজ).*$""",
        RegexOption.IGNORE_CASE,
    )
    private val trailingDotBadgeRegex = Regex(
        """[:,\s·•\-|]+(?:has\s+)?(?:new\s+notification|new\s+notifications|unread\s+notification|unread\s+notifications|notification\s+dot|badge)$""",
        RegexOption.IGNORE_CASE,
    )
    private val trailingCountRegex = Regex(
        """[\s,·•\-:|]+(\d+\+?|\d+%|new|unread|notifications?|\(\d+\+?\)|\[\d+\+?\])$""",
        RegexOption.IGNORE_CASE,
    )
    private val purePercentageRegex = Regex("""^\d+%$""")
    private val whitespaceRegex = Regex("""\s+""")

    fun normalize(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var s = raw.trim().replace('\u00A0', ' ')
        if (purePercentageRegex.matches(s)) return ""

        // Repeatedly strip trailing notification/unread/badge suffixes.
        var prev: String
        do {
            prev = s
            s = s.replace(trailingNotificationPhraseRegex, "").trim()
            s = s.replace(trailingDotBadgeRegex, "").trim()
            s = s.replace(trailingCountRegex, "").trim()
        } while (s != prev && s.isNotEmpty())

        return s.replace(whitespaceRegex, " ").trim()
    }

    /** Removes trailing "..." or "…" from truncated launcher labels (e.g. "Services & fe..."). */
    fun stripEllipsis(raw: String?): String {
        val norm = normalize(raw)
        return norm.trimEnd('.', '…').trim()
    }

    fun isTruncated(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        val t = raw.trim()
        return t.endsWith("...") || t.endsWith("…")
    }

    fun compactKey(raw: String?): String {
        return normalize(raw).lowercase().replace(Regex("""[\s\-_.'&]+"""), "")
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
        if (compactKey(n) == compactKey(t)) return 95
        if (isTruncated(nodeLabel)) {
            val prefix = stripEllipsis(nodeLabel).lowercase()
            if (prefix.length >= 4 && t.startsWith(prefix)) return 90
        }
        if (n.startsWith(t) && n.length <= t.length + 3) return 80
        return 0
    }
}
