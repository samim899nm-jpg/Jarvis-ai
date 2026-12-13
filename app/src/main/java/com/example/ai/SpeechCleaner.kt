package com.example.ai

import java.util.regex.Matcher
import java.util.regex.Pattern

/**
 * Cleans AI markdown, LaTeX math, and code blocks before passing text to Android TextToSpeech.
 */
object SpeechCleaner {
    private val BENGALI = Pattern.compile("[\\u0980-\\u09FF]")
    private val FRAC = Pattern.compile("\\\\d?frac\\s*\\{([^{}]*)\\}\\s*\\{([^{}]*)\\}")
    private val SQRT = Pattern.compile("\\\\sqrt\\s*\\{([^{}]*)\\}")
    private val POW_BRACE = Pattern.compile("\\^\\s*\\{([^{}]*)\\}")
    private val POW_PLAIN = Pattern.compile("\\^\\s*([A-Za-z0-9.]+)")
    private val SLASH = Pattern.compile("(?<=[0-9A-Za-z)])\\s*/\\s*(?=[0-9A-Za-z(])")
    private val LABEL = Pattern.compile("(?m)^\\s*(STEP|ANSWER)\\s*:\\s*")
    private val STRAY = Pattern.compile(
        "(?i)\\b(d?frac|bracket|first bracket|second bracket|third bracket)\\b" +
            "|ফার্স্ট ব্র্যাকেট|সেকেন্ড ব্র্যাকেট|থার্ড ব্র্যাকেট|ব্র্যাকেট|ফ্র্যাক ইজ/টু|ফ্র্যাক|ইজ/টু"
    )

    fun forSpeech(input: String?): String {
        if (input.isNullOrBlank()) return ""
        val bn = BENGALI.matcher(input).find()
        val over = if (bn) " ভাগ " else " over "
        val power = if (bn) " ঘাত " else " to the power "
        val root = if (bn) " বর্গমূল " else " square root of "

        var t = input
        t = t.replace(Regex("```[\\s\\S]*?```"), " ")
        t = t.replace("$$", " ").replace("$", " ")
        t = t.replace("\\[", " ").replace("\\]", " ").replace("\\(", " ").replace("\\)", " ")
        t = LABEL.matcher(t).replaceAll("")

        repeat(4) {
            t = FRAC.matcher(t).replaceAll(" $1$over$2 ")
        }

        t = SQRT.matcher(t).replaceAll("$root$1 ")
        t = t.replace("√", root)
        t = POW_BRACE.matcher(t).replaceAll("$power$1 ")
        t = POW_PLAIN.matcher(t).replaceAll("$power$1 ")
        t = t.replace("²", if (bn) " বর্গ " else " squared ")
            .replace("³", if (bn) " ঘন " else " cubed ")

        t = SLASH.matcher(t).replaceAll(over)

        t = cmd(t, "times", " times ")
        t = cmd(t, "cdot", " times ")
        t = cmd(t, "div", " divided by ")
        t = cmd(t, "pm", " plus or minus ")
        t = cmd(t, "leq", " less than or equal to ")
        t = cmd(t, "le", " less than or equal to ")
        t = cmd(t, "geq", " greater than or equal to ")
        t = cmd(t, "ge", " greater than or equal to ")
        t = cmd(t, "neq", " not equal to ")
        t = cmd(t, "approx", " approximately ")
        t = cmd(t, "infty", " infinity ")
        t = cmd(t, "pi", " pi ")
        t = cmd(t, "theta", " theta ")

        t = t.replace("\\\\", " ")
        t = t.replace(Regex("\\\\[A-Za-z]+"), " ")
        t = t.replace(Regex("\\\\[,;:! ]"), " ")

        t = t.replace("×", " times ")
            .replace("÷", " divided by ")
            .replace("−", " minus ")
            .replace("=", " equals ")
            .replace("≠", " not equal to ")
            .replace("≤", " less than or equal to ")
            .replace("≥", " greater than or equal to ")
            .replace("%", " percent ")
            .replace("+", " plus ")

        t = t.replace(Regex("https?://\\S+"), if (bn) " লিংক " else " link ")
        t = t.replace(Regex("[*#`_>{}\\[\\]()<>|~]"), " ")
        t = STRAY.matcher(t).replaceAll(" ")
        return t.replace(Regex("\\s+"), " ").trim()
    }

    /**
     * Splits cleaned speech text into natural sentence-sized chunks so Gemini AI Voice starts
     * speaking quickly while maintaining expressive intonation across paragraphs.
     */
    fun splitNaturalChunks(text: String, maxChunkChars: Int = 360): List<String> {
        val clean = text.trim()
        if (clean.isEmpty()) return emptyList()
        if (clean.length <= maxChunkChars) return listOf(clean)

        val sentences = clean.split(Regex("(?<=[.!?।\\n])\\s+"))
        val chunks = mutableListOf<String>()
        val current = StringBuilder()

        for (rawSentence in sentences) {
            val s = rawSentence.trim()
            if (s.isEmpty()) continue
            if (s.length > maxChunkChars) {
                if (current.isNotEmpty()) {
                    chunks += current.toString().trim()
                    current.clear()
                }
                var idx = 0
                while (idx < s.length) {
                    val end = minOf(idx + maxChunkChars, s.length)
                    val breakAt = if (end < s.length) {
                        s.lastIndexOf(' ', end).takeIf { it > idx + 40 } ?: end
                    } else end
                    chunks += s.substring(idx, breakAt).trim()
                    idx = breakAt
                    while (idx < s.length && s[idx] == ' ') idx++
                }
                continue
            }
            if (current.isNotEmpty() && current.length + 1 + s.length > maxChunkChars) {
                chunks += current.toString().trim()
                current.clear()
            }
            if (current.isNotEmpty()) current.append(' ')
            current.append(s)
        }
        if (current.isNotEmpty()) {
            chunks += current.toString().trim()
        }
        return chunks
    }

    private fun cmd(t: String, name: String, rep: String): String {
        return t.replace(Regex("\\\\$name(?![A-Za-z])"), Matcher.quoteReplacement(rep))
    }
}
