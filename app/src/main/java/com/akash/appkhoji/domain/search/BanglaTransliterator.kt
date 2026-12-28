package com.akash.appkhoji.domain.search

/**
 * Lightweight, offline Bangla-to-Latin phonetic transliteration for app search.
 * Also normalizes common vowel/consonant ambiguities and Bengali digits.
 */
object BanglaTransliterator {

    private val vowelSigns = mapOf(
        'া' to "a",
        'ি' to "i",
        'ী' to "i",
        'ু' to "u",
        'ূ' to "u",
        'ৃ' to "ri",
        'ে' to "e",
        'ৈ' to "oi",
        'ো' to "o",
        'ৌ' to "ou",
    )

    private val independentVowels = mapOf(
        'অ' to "o",
        'আ' to "a",
        'ই' to "i",
        'ঈ' to "i",
        'উ' to "u",
        'ঊ' to "u",
        'ঋ' to "ri",
        'এ' to "e",
        'ঐ' to "oi",
        'ও' to "o",
        'ঔ' to "ou",
    )

    private val consonants = mapOf(
        'ক' to "k",
        'খ' to "kh",
        'গ' to "g",
        'ঘ' to "gh",
        'ঙ' to "ng",
        'চ' to "ch",
        'ছ' to "chh",
        'জ' to "j",
        'ঝ' to "jh",
        'ঞ' to "n",
        'ট' to "t",
        'ঠ' to "th",
        'ড' to "d",
        'ঢ' to "dh",
        'ণ' to "n",
        'ত' to "t",
        'থ' to "th",
        'দ' to "d",
        'ধ' to "dh",
        'ন' to "n",
        'প' to "p",
        'ফ' to "f",
        'ব' to "b",
        'ভ' to "bh",
        'ম' to "m",
        'য' to "j",
        'র' to "r",
        'ল' to "l",
        'শ' to "sh",
        'ষ' to "sh",
        'স' to "s",
        'হ' to "h",
        '\u09DC' to "r",  // ড় (precomposed)
        '\u09DD' to "rh", // ঢ় (precomposed)
        '\u09DF' to "y",  // য় (precomposed)
        'ৎ' to "t",
    )

    private val digits = mapOf(
        '০' to '0',
        '১' to '1',
        '২' to '2',
        '৩' to '3',
        '৪' to '4',
        '৫' to '5',
        '৬' to '6',
        '৭' to '7',
        '৮' to '8',
        '৯' to '9',
    )

    fun containsBangla(input: String): Boolean = input.any { it in '\u0980'..'\u09FF' }

    fun transliterate(input: String): String {
        if (input.isEmpty()) return ""
        val out = StringBuilder(input.length * 2)
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            val next = input.getOrNull(i + 1)

            // Handle nukta combinations (ড+়, ঢ+়, য+়)
            if (next == '়') {
                val combined = when (ch) {
                    'ড' -> "r"
                    'ঢ' -> "rh"
                    'য' -> "y"
                    else -> null
                }
                if (combined != null) {
                    out.append(combined)
                    i += 2
                    continue
                }
            }

            // Common conjunct ক্ষ -> kh / ksh
            if (ch == 'ক' && next == '্' && input.getOrNull(i + 2) == 'ষ') {
                out.append("kh")
                i += 3
                continue
            }

            // Handle য-ফলা (ya-phala): ্যা -> a (matches English loanwords like ব্যাংক=bank, ট্যাংক=tank, অ্যাপ=app)
            if (ch == '্' && next == 'য') {
                val after = input.getOrNull(i + 2)
                if (after == 'া') {
                    out.append("a")
                    i += 3
                } else {
                    out.append("y")
                    i += 2
                }
                continue
            }

            // Handle র-ফলা: ্র -> r
            if (ch == '্' && next == 'র') {
                out.append("r")
                i += 2
                continue
            }

            when {
                ch == '্' -> Unit // hasanta suppresses inherent vowel
                ch == 'ং' -> out.append("ng")
                ch == 'ঃ' -> out.append("h")
                ch == 'ঁ' -> Unit // chandrabindu ignored for fuzzy match
                ch in digits -> out.append(digits.getValue(ch))
                ch in independentVowels -> out.append(independentVowels.getValue(ch))
                ch in vowelSigns -> out.append(vowelSigns.getValue(ch))
                ch in consonants -> {
                    out.append(consonants.getValue(ch))
                    // Omit inherent 'o'/'a' when followed by a vowel sign, hasanta, space, or end of word
                    if (next != null && next in consonants) {
                        out.append('a')
                    }
                }
                else -> out.append(ch.lowercaseChar())
            }
            i++
        }
        return out.toString()
    }

    /**
     * Produces a simplified phonetic skeleton so minor vowel/aspiration differences
     * (e.g., "ph"/"f", "sh"/"s", "ee"/"i", "oo"/"u") still match smoothly.
     */
    fun toPhoneticKey(input: String): String {
        val base = if (containsBangla(input)) transliterate(input) else input.lowercase()
        return base
            .replace(Regex("[^a-z0-9]"), "")
            .replace("ngk", "nk")
            .replace("ngg", "ng")
            .replace("ph", "f")
            .replace("sh", "s")
            .replace("chh", "c")
            .replace("ch", "c")
            .replace("kh", "k")
            .replace("gh", "g")
            .replace("bh", "b")
            .replace("dh", "d")
            .replace("th", "t")
            .replace("ee", "i")
            .replace("oo", "u")
            .replace("aa", "a")
            .replace("tt", "t")
            .replace("v", "b")
            .replace("w", "o")
    }
}
