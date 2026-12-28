package com.akash.appkhoji.domain.search

import com.akash.appkhoji.data.db.AppLocationEntity

data class AppSearchItem(
    val packageName: String,
    val activity: String,
    val userSerial: Long = 0L,
    val label: String,
    val aliases: List<String> = emptyList(),
    val lastUsedAt: Long = 0L,
    val isDualApp: Boolean = false,
    val locations: List<AppLocationEntity> = emptyList(),
) {
    val uniqueKey: String
        get() = "$packageName/$activity#$userSerial"
}

enum class MatchType {
    NONE,
    EXACT,
    PREFIX,
    WORD_PREFIX,
    INITIALS,
    SUBSTRING,
    ALIAS,
    TRANSLITERATION,
    FUZZY,
}

data class SearchResult(
    val item: AppSearchItem,
    val score: Int,
    val matchType: MatchType,
)
