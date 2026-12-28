package com.akash.appkhoji.domain.search

import kotlin.math.min

/**
 * Offline, instant app search with Bangla aliases, Bangla→Latin transliteration,
 * initials, prefix, substring, typo-tolerant edit distance, and recency tie-breaking.
 */
object AppSearchEngine {

    private val whitespaceRegex = Regex("[\\s_\\-./&]+")

    fun search(query: String, apps: List<AppSearchItem>): List<SearchResult> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return apps
                .sortedWith(
                    compareByDescending<AppSearchItem> { it.lastUsedAt }
                        .thenBy { it.label.lowercase() },
                )
                .map { SearchResult(item = it, score = 0, matchType = MatchType.NONE) }
        }

        val qLower = trimmed.lowercase()
        val qCompact = qLower.replace(whitespaceRegex, "")
        val qIsBangla = BanglaTransliterator.containsBangla(trimmed)
        val qTranslit = if (qIsBangla) {
            BanglaTransliterator.transliterate(trimmed).replace(whitespaceRegex, "")
        } else {
            ""
        }
        val qPhonetic = BanglaTransliterator.toPhoneticKey(trimmed)

        return apps.mapNotNull { item ->
            scoreApp(item, qLower, qCompact, qIsBangla, qTranslit, qPhonetic)
        }.sortedWith(
            compareByDescending<SearchResult> { it.score }
                .thenByDescending { it.item.lastUsedAt }
                .thenBy { it.item.label.length }
                .thenBy { it.item.label.lowercase() },
        )
    }

    private fun scoreApp(
        item: AppSearchItem,
        qLower: String,
        qCompact: String,
        qIsBangla: Boolean,
        qTranslit: String,
        qPhonetic: String,
    ): SearchResult? {
        val labelLower = item.label.trim().lowercase()
        val labelWords = labelLower.split(whitespaceRegex).filter { it.isNotEmpty() }
        val labelCompact = labelLower.replace(whitespaceRegex, "")
        val initials = buildInitials(labelWords)

        val builtInAliases = BuiltInBanglaAliases.aliasesFor(item.label, item.packageName)
        val allAliases = (item.aliases + builtInAliases).map { it.trim().lowercase() }.filter { it.isNotEmpty() }

        var bestScore = -1
        var bestType = MatchType.NONE

        fun consider(score: Int, type: MatchType) {
            if (score > bestScore) {
                bestScore = score
                bestType = type
            }
        }

        // 1. Direct label matches
        if (labelLower == qLower || labelCompact == qCompact) {
            consider(1000, MatchType.EXACT)
        } else if (labelLower.startsWith(qLower) || (qCompact.isNotEmpty() && labelCompact.startsWith(qCompact))) {
            consider(860 - (labelLower.length - qLower.length).coerceAtMost(40), MatchType.PREFIX)
        } else if (labelWords.any { it.startsWith(qLower) }) {
            consider(780, MatchType.WORD_PREFIX)
        }

        // 2. Initials match (e.g., "wa", "fm", "ytm", "ps")
        if (!qIsBangla && qCompact.length >= 2 && initials.isNotEmpty()) {
            if (initials == qCompact) {
                consider(760, MatchType.INITIALS)
            } else if (initials.startsWith(qCompact)) {
                consider(710, MatchType.INITIALS)
            }
        }

        // 3. Substring match on label
        if (labelLower.contains(qLower) || (qCompact.length >= 2 && labelCompact.contains(qCompact))) {
            val pos = labelLower.indexOf(qLower).coerceAtLeast(0)
            consider(640 - pos.coerceAtMost(40), MatchType.SUBSTRING)
        }

        // 4. Built-in & user aliases (Bangla & English)
        for (alias in allAliases) {
            val aliasCompact = alias.replace(whitespaceRegex, "")
            when {
                alias == qLower || (qCompact.isNotEmpty() && aliasCompact == qCompact) -> {
                    consider(950, MatchType.ALIAS)
                }
                alias.startsWith(qLower) || (qCompact.isNotEmpty() && aliasCompact.startsWith(qCompact)) -> {
                    consider(820, MatchType.ALIAS)
                }
                alias.contains(qLower) || (qCompact.length >= 2 && aliasCompact.contains(qCompact)) -> {
                    consider(660, MatchType.ALIAS)
                }
            }
        }

        // 5. Bangla-to-Latin transliteration & phonetic match
        if (qIsBangla && qTranslit.length >= 2) {
            val labelPhonetic = BanglaTransliterator.toPhoneticKey(labelLower)
            when {
                labelCompact == qTranslit || (qPhonetic.length >= 2 && labelPhonetic == qPhonetic) -> {
                    consider(790, MatchType.TRANSLITERATION)
                }
                labelCompact.startsWith(qTranslit) || (qPhonetic.length >= 2 && labelPhonetic.startsWith(qPhonetic)) -> {
                    consider(700, MatchType.TRANSLITERATION)
                }
                labelCompact.contains(qTranslit) || (qPhonetic.length >= 2 && labelPhonetic.contains(qPhonetic)) -> {
                    consider(560, MatchType.TRANSLITERATION)
                }
            }
        }

        // 6. Fuzzy typo tolerance (Levenshtein edit distance)
        if (bestScore < 560) {
            val probe = if (qIsBangla && qPhonetic.length >= 3) qPhonetic else qCompact
            val maxDist = maxAllowedDistance(probe.length)
            if (maxDist > 0) {
                val candidates = buildList {
                    if (qIsBangla) {
                        add(BanglaTransliterator.toPhoneticKey(labelLower))
                        labelWords.forEach { add(BanglaTransliterator.toPhoneticKey(it)) }
                    } else {
                        add(labelCompact)
                        labelWords.forEach { add(it) }
                        allAliases.forEach { alias ->
                            if (!BanglaTransliterator.containsBangla(alias)) {
                                add(alias.replace(whitespaceRegex, ""))
                            }
                        }
                    }
                    // Also allow Bangla typo matching directly against Bangla aliases
                    if (qIsBangla) {
                        allAliases.forEach { alias ->
                            if (BanglaTransliterator.containsBangla(alias)) {
                                val d = levenshtein(qCompact, alias.replace(whitespaceRegex, ""), maxDist)
                                if (d in 1..maxDist) {
                                    consider(460 - d * 60, MatchType.FUZZY)
                                }
                            }
                        }
                    }
                }

                var minDist = Int.MAX_VALUE
                for (candidate in candidates) {
                    if (candidate.isEmpty()) continue
                    val dist = levenshtein(probe, candidate, maxDist)
                    if (dist < minDist) {
                        minDist = dist
                    }
                    // Also check fuzzy prefix for longer app names (e.g., "whatsap" vs "whatsapp")
                    if (candidate.length > probe.length + 1) {
                        val prefix = candidate.take(probe.length + 1)
                        val pDist = levenshtein(probe, prefix, maxDist)
                        if (pDist < minDist) {
                            minDist = pDist
                        }
                    }
                }

                if (minDist in 0..maxDist) {
                    val base = if (minDist == 0) 540 else 440 - minDist * 70
                    consider(base, MatchType.FUZZY)
                }
            }
        }

        if (bestScore < 0) return null
        return SearchResult(item = item, score = bestScore, matchType = bestType)
    }

    private fun buildInitials(words: List<String>): String {
        if (words.isEmpty()) return ""
        val sb = StringBuilder(words.size)
        for (w in words) {
            sb.append(w[0])
        }
        return sb.toString()
    }

    private fun maxAllowedDistance(len: Int): Int = when {
        len < 3 -> 0
        len <= 5 -> 1
        else -> 2
    }

    internal fun levenshtein(a: String, b: String, limit: Int): Int {
        if (a == b) return 0
        val lenDiff = kotlin.math.abs(a.length - b.length)
        if (lenDiff > limit) return limit + 1

        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)

        for (i in 1..a.length) {
            curr[0] = i
            var rowMin = curr[0]
            val ai = a[i - 1]
            for (j in 1..b.length) {
                val cost = if (ai == b[j - 1]) 0 else 1
                val value = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost,
                )
                curr[j] = value
                if (value < rowMin) rowMin = value
            }
            if (rowMin > limit) return limit + 1
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }
}
