package com.example.ai

/**
 * Lightweight offline Banglish / English-phonetic to Bangla Unicode transliterator
 * and system prompt directive helper for Phonetic Mode & Auto Voice Speech Mode.
 */
object PhoneticBanglaTransliterator {

    private val MULTIGRAPH_MAP = linkedMapOf(
        "chh" to "ছ",
        "shh" to "ষ",
        "ng" to "ং",
        "kh" to "খ",
        "gh" to "ঘ",
        "ch" to "চ",
        "jh" to "ঝ",
        "th" to "থ",
        "dh" to "ধ",
        "ph" to "ফ",
        "bh" to "ভ",
        "sh" to "শ",
        "ou" to "ৌ",
        "oi" to "ৈ",
        "oo" to "ু",
        "ee" to "ী",
        "aa" to "া",
        "ai" to "াই"
    )

    private val WORD_PHRASE_DICT = mapOf(
        "ami" to "আমি",
        "tumi" to "তুমি",
        "apni" to "আপনি",
        "kemon" to "কেমন",
        "acho" to "আছো",
        "achen" to "আছেন",
        "bhalo" to "ভালো",
        "valo" to "ভালো",
        "achi" to "আছি",
        "ki" to "কি",
        "khobor" to "খবর",
        "amar" to "আমার",
        "tomar" to "তোমার",
        "apnar" to "আপনার",
        "naam" to "নাম",
        "nam" to "নাম",
        "jarvis" to "জার্ভিস",
        "bangla" to "বাংলা",
        "koro" to "করো",
        "korun" to "করুন",
        "korte" to "করতে",
        "hobe" to "হবে",
        "bolo" to "বলো",
        "bolun" to "বলুন",
        "dakho" to "দেখো",
        "dekho" to "দেখো",
        "dao" to "দাও",
        "din" to "দিন",
        "chai" to "চাই",
        "lagbe" to "লাগবে",
        "ekhon" to "এখন",
        "ajke" to "আজকে",
        "aaj" to "আজ",
        "kal" to "কাল",
        "shokal" to "সকাল",
        "raat" to "রাত",
        "dhonnobad" to "ধন্যবাদ",
        "shukriya" to "শুকরিয়া",
        "assalamu" to "আসসালামু",
        "alaikum" to "আলাইকুম",
        "nomoshkar" to "নমস্কার",
        "khub" to "খুব",
        "sundor" to "সুন্দর",
        "shundor" to "সুন্দর",
        "thik" to "ঠিক",
        "ase" to "আছে",
        "ache" to "আছে",
        "nai" to "নাই",
        "na" to "না",
        "ha" to "হ্যাঁ",
        "hae" to "হ্যাঁ",
        "keno" to "কেন",
        "kothay" to "কোথায়",
        "kokhon" to "কখন",
        "koto" to "কত",
        "bhai" to "ভাই",
        "vai" to "ভাই",
        "apu" to "আপু",
        "bondhu" to "বন্ধু",
        "help" to "হেল্প",
        "open" to "ওপেন",
        "khule" to "খুলে",
        "kholo" to "খোলো",
        "bondho" to "বন্ধ",
        "lekho" to "লেখো",
        "likho" to "লিখো",
        "pathao" to "পাঠাও",
        "call" to "কল",
        "message" to "মেসেজ",
        "gan" to "গান",
        "gaan" to "গান",
        "chobi" to "ছবি",
        "somoy" to "সময়",
        "abohawa" to "আবহাওয়া",
        "bristi" to "বৃষ্টি"
    )

    private val VOWEL_INDEPENDENT = mapOf(
        'a' to "আ",
        'e' to "এ",
        'i' to "ই",
        'o' to "ও",
        'u' to "উ"
    )

    private val VOWEL_KAR = mapOf(
        'a' to "া",
        'e' to "ে",
        'i' to "ি",
        'o' to "ো",
        'u' to "ু"
    )

    private val CONSONANTS = mapOf(
        'b' to "ব",
        'c' to "ক",
        'd' to "দ",
        'f' to "ফ",
        'g' to "গ",
        'h' to "হ",
        'j' to "জ",
        'k' to "ক",
        'l' to "ল",
        'm' to "ম",
        'n' to "ন",
        'p' to "প",
        'q' to "ক",
        'r' to "র",
        's' to "স",
        't' to "ত",
        'v' to "ভ",
        'w' to "ও",
        'x' to "ক্স",
        'y' to "য়",
        'z' to "জ"
    )

    fun containsBanglaScript(text: String): Boolean =
        text.any { it in '\u0980'..'\u09FF' }

    fun containsLatinLetters(text: String): Boolean =
        text.any { it in 'a'..'z' || it in 'A'..'Z' }

    /**
     * Converts Latin/Banglish text to Bangla Unicode script word by word,
     * preserving code identifiers, URLs, emails, and existing Bangla text.
     */
    fun transliterateBanglishToBangla(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty() || containsBanglaScript(trimmed) && !containsLatinLetters(trimmed)) {
            return trimmed
        }

        val tokenRegex = Regex("[A-Za-z]+|[^A-Za-z]+")
        return tokenRegex.findAll(trimmed).joinToString("") { match ->
            val token = match.value
            if (!token.first().isLetter() || token.first() !in 'A'..'z') {
                token
            } else {
                transliterateWord(token)
            }
        }
    }

    private fun transliterateWord(word: String): String {
        val lower = word.lowercase()
        WORD_PHRASE_DICT[lower]?.let { return it }
        if (lower.startsWith("http") || lower.contains("www")) return word

        val out = StringBuilder()
        var i = 0
        var prevWasConsonant = false

        while (i < lower.length) {
            val remaining = lower.substring(i)
            val multi = MULTIGRAPH_MAP.entries.firstOrNull { remaining.startsWith(it.key) }
            if (multi != null) {
                val value = multi.value
                val isVowelCluster = multi.key in setOf("aa", "ee", "oo", "oi", "ou", "ai")
                if (isVowelCluster && !prevWasConsonant) {
                    out.append(
                        when (multi.key) {
                            "aa" -> "আ"
                            "ee" -> "ঈ"
                            "oo" -> "উ"
                            "oi" -> "ঐ"
                            "ou" -> "ঔ"
                            "ai" -> "আই"
                            else -> value
                        }
                    )
                    prevWasConsonant = false
                } else {
                    out.append(value)
                    prevWasConsonant = !isVowelCluster && multi.key != "ng"
                }
                i += multi.key.length
                continue
            }

            val ch = lower[i]
            when {
                ch in VOWEL_INDEPENDENT -> {
                    out.append(if (prevWasConsonant) VOWEL_KAR[ch] else VOWEL_INDEPENDENT[ch])
                    prevWasConsonant = false
                }
                ch in CONSONANTS -> {
                    out.append(CONSONANTS[ch])
                    prevWasConsonant = true
                }
                else -> {
                    out.append(ch)
                    prevWasConsonant = false
                }
            }
            i++
        }
        return out.toString()
    }

    fun formatUserPromptWithPhoneticHint(
        rawUserInput: String,
        phoneticBanglaEnabled: Boolean
    ): Pair<String, String?> {
        val clean = rawUserInput.trim()
        if (!phoneticBanglaEnabled || clean.isBlank()) return clean to null
        if (!containsLatinLetters(clean)) return clean to null
        val transliterated = transliterateBanglishToBangla(clean)
        return if (transliterated != clean) {
            transliterated to clean
        } else {
            clean to null
        }
    }

    fun buildLanguageDirective(
        phoneticBanglaEnabled: Boolean,
        autoVoiceSpeechEnabled: Boolean
    ): String = buildString {
        if (phoneticBanglaEnabled) {
            appendLine(
                "PHONETIC BANGLA MODE IS ACTIVE: Treat English or Banglish phonetic input from the user as Bengali intent. " +
                    "Write your main assistant reply in natural, clear Bangla script (বাংলা), keeping only code snippets or technical terms in English when needed."
            )
        }
        if (autoVoiceSpeechEnabled) {
            appendLine(
                "AUTO VOICE SPEECH MODE IS ACTIVE: Detect the user's spoken/written language automatically (Bangla, English, Hindi, or Banglish -> natural Bangla) and keep spoken phrasing smooth and conversational."
            )
        }
    }.trim()
}
