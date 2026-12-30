package com.example.ai

import com.example.data.local.ConversationMessageEntity
import com.example.data.local.ConversationSessionEntity
import com.example.data.local.JarvisMemoryEntity
import com.example.model.AssistantLanguage
import java.util.Calendar
import java.util.Locale

data class ExtractedMemory(
    val category: String,
    val content: String
)

data class ProactiveGreeting(
    val title: String,
    val question: String,
    val subtitle: String,
    val suggestions: List<String>
)

/**
 * Handles permanent cross-conversation memory extraction, relevant past-chat recall,
 * smart page naming, and human-like proactive greetings.
 */
object MemoryAndGreetingEngine {

    private val STOP_WORDS = setOf(
        "the", "and", "for", "that", "this", "with", "have", "from", "what", "when", "where",
        "your", "about", "into", "just", "like", "know", "want", "need", "help", "please",
        "tell", "make", "give", "show", "amar", "ami", "tumi", "tomar", "koro", "kore", "eta",
        "ota", "ki", "kemon", "achis", "ache", "hobe", "korte", "parbe", "bolo", "bol"
    )

    private val MEMORY_PATTERNS: List<Pair<Regex, String>> = listOf(
        Regex("""(?i)\b(?:remember(?:\s+that)?|don'?t\s+forget(?:\s+that)?|note\s+that|keep\s+in\s+mind(?:\s+that)?)\s+(.{6,200})""") to "fact",
        Regex("""(?i)(?:mone\s+rakh(?:o|bi|be|un)?(?:\s+je)?|bhul(?:o|bi|be)?\s+na(?:\s+je)?|মনে\s+রাখ(?:ো|বি|বে|বেন)?(?:\s+যে)?|ভুলো\s+না(?:\s+যে)?)\s+(.{5,200})""") to "fact",
        Regex("""(?i)\b(?:my\s+name\s+is|call\s+me|i\s+am\s+called)\s+([A-Za-z\u0980-\u09FF][A-Za-z\u0980-\u09FF\s'-]{1,40})""") to "profile",
        Regex("""(?i)(?:amar\s+nam|আমার\s+নাম)\s+([A-Za-z\u0980-\u09FF][A-Za-z\u0980-\u09FF\s'-]{1,40})""") to "profile",
        Regex("""(?i)\b(?:i\s+(?:live|stay)\s+in|i'?m\s+from|my\s+city\s+is)\s+(.{3,80})""") to "profile",
        Regex("""(?i)(?:ami\s+.{2,30}\s+thaki|আমি\s+.{2,30}\s+থাকি)""") to "profile",
        Regex("""(?i)\b(?:i\s+(?:love|like|prefer|enjoy|hate|dislike)|my\s+favorite\s+.+?\s+is)\s+(.{3,140})""") to "preference",
        Regex("""(?i)\b(?:i\s+am\s+working\s+on|i'?m\s+building|my\s+project\s+is|my\s+goal\s+is|i\s+want\s+to\s+(?:learn|build|become))\s+(.{4,160})""") to "project",
        Regex("""(?i)(?:ami\s+ekta\s+.{4,120}\s+(?:banacchi|korchi|shikhchi))""") to "project",
        Regex("""(?i)\b(?:always\s+reply\s+in|always\s+respond\s+in|speak\s+to\s+me\s+in|from\s+now\s+on)\s+(.{4,140})""") to "preference"
    )

    fun extractMemoriesFromUserMessage(rawMessage: String): List<ExtractedMemory> {
        val text = rawMessage.trim().replace(Regex("\\s+"), " ")
        if (text.length < 6) return emptyList()

        val found = mutableListOf<ExtractedMemory>()
        for ((regex, category) in MEMORY_PATTERNS) {
            val match = regex.find(text) ?: continue
            val captured = if (match.groupValues.size > 1 && match.groupValues[1].isNotBlank()) {
                match.groupValues[1]
            } else {
                match.value
            }
            val cleaned = cleanFact(captured)
            if (cleaned.length >= 4) {
                val formatted = when (category) {
                    "profile" -> if (regex.pattern.contains("name", true) || regex.pattern.contains("nam", true) || regex.pattern.contains("নাম")) {
                        "User's name is $cleaned"
                    } else text.take(180)
                    else -> text.take(200)
                }
                if (found.none { it.content.equals(formatted, ignoreCase = true) }) {
                    found.add(ExtractedMemory(category = category, content = formatted))
                }
            }
        }

        // Also capture Bengali preference/goal statements without English regex anchors
        val lower = text.lowercase(Locale.ROOT)
        if (found.isEmpty() && (
                lower.contains("পছন্দ করি") ||
                    lower.contains("আমার প্রজেক্ট") ||
                    lower.contains("আমার লক্ষ্য") ||
                    lower.contains("pochondo") ||
                    lower.contains("proyojon")
                )
        ) {
            found.add(ExtractedMemory(category = "preference", content = text.take(200)))
        }
        return found.take(3)
    }

    private fun cleanFact(raw: String): String =
        raw.trim().trimEnd('.', ',', '!', '?', ';', ':').take(180)

    fun isDuplicateMemory(existing: List<JarvisMemoryEntity>, candidate: String): Boolean {
        val norm = normalize(candidate)
        if (norm.length < 4) return true
        return existing.any { item ->
            val eNorm = normalize(item.content)
            eNorm == norm || eNorm.contains(norm) || norm.contains(eNorm)
        }
    }

    private fun normalize(s: String): String =
        s.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9\\u0980-\\u09FF\\s]"), "").replace(Regex("\\s+"), " ").trim()

    /**
     * Builds compact cross-conversation memory context injected into every AI request
     * so Jarvis remembers permanent user facts and past discussions across all pages.
     */
    fun buildMemoryContext(
        memories: List<JarvisMemoryEntity>,
        currentSessionId: Long,
        recentAllMessages: List<ConversationMessageEntity>,
        currentPrompt: String,
        maxChars: Int = 2600
    ): String {
        val sb = StringBuilder()

        if (memories.isNotEmpty()) {
            sb.appendLine("Permanent Memory (things you always remember about the user):")
            for (m in memories.take(40)) {
                val line = "- [${m.category}] ${m.content.trim()}"
                if (sb.length + line.length > maxChars / 2) break
                sb.appendLine(line)
            }
        }

        val otherMessages = recentAllMessages
            .filter { it.sessionId != currentSessionId && !it.isError && it.content.isNotBlank() }

        if (otherMessages.isNotEmpty()) {
            val promptTokens = extractKeywords(currentPrompt)
            val scored = otherMessages
                .mapIndexed { idx, msg ->
                    val msgTokens = extractKeywords(msg.content)
                    val overlap = if (promptTokens.isEmpty()) 0 else promptTokens.intersect(msgTokens).size
                    val recencyBonus = (otherMessages.size - idx).toFloat() / otherMessages.size.toFloat()
                    Triple(msg, overlap, overlap * 3f + recencyBonus)
                }
                .sortedByDescending { it.third }
                .take(8)
                .map { it.first }
                .sortedBy { it.timestamp }

            if (scored.isNotEmpty()) {
                sb.appendLine("Relevant Earlier Conversations (across other chat pages):")
                for (m in scored) {
                    val who = if (m.role == "user") "User" else "You"
                    val snippet = m.content.replace(Regex("\\s+"), " ").take(200)
                    val line = "- $who: $snippet"
                    if (sb.length + line.length > maxChars) break
                    sb.appendLine(line)
                }
            }
        }

        return sb.toString().trim()
    }

    private fun extractKeywords(text: String): Set<String> =
        text.lowercase(Locale.ROOT)
            .split(Regex("[^a-z0-9\\u0980-\\u09FF]+"))
            .filter { it.length >= 3 && it !in STOP_WORDS }
            .toSet()

    /**
     * Generates a smart, concise auto-title for a newly started chat page from its first prompt.
     */
    fun generateSmartSessionTitle(firstUserPrompt: String, fallback: String = "New Chat"): String {
        val cleaned = firstUserPrompt
            .replace(Regex("\\[Attachment:.*?]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (cleaned.isBlank()) return fallback
        val withoutFillers = cleaned
            .replace(Regex("(?i)^(?:(?:hey|hi|hello|jarvis|please|can you|could you|tell me|explain|amar|ami|ekta|akta)[,\\s]+)+"), "")
            .trim()
            .ifBlank { cleaned }
        val words = withoutFillers.split(" ").take(6).joinToString(" ")
        val capped = if (words.length > 38) words.take(35).trimEnd() + "..." else words
        return capped.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
    }

    /**
     * Generates a warm, human-like proactive greeting whenever the user opens the app
     * or starts a fresh chat page.
     */
    fun generateProactiveGreeting(
        userName: String,
        language: AssistantLanguage,
        recentSessions: List<ConversationSessionEntity>,
        memories: List<JarvisMemoryEntity>,
        nowMs: Long = System.currentTimeMillis(),
        seed: Int = (nowMs / 30_000L).toInt()
    ): ProactiveGreeting {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val cleanName = userName.trim().takeIf { it.isNotBlank() && !it.equals("Commander", true) }
        val memoryName = memories.firstOrNull {
            it.category == "profile" && it.content.startsWith("User's name is ", ignoreCase = true)
        }?.content?.removePrefix("User's name is ")?.trim()
        val displayName = cleanName ?: memoryName

        val useBengali = language == AssistantLanguage.BENGALI ||
            (language == AssistantLanguage.AUTO && (
                memories.any { containsBengali(it.content) } ||
                    recentSessions.any { containsBengali(it.title) }
                ))

        val lastTopic = recentSessions
            .firstOrNull {
                val t = it.title.trim()
                t.isNotBlank() && !t.startsWith("New Chat", ignoreCase = true)
            }?.title?.trim()

        val lastProjectMemory = memories.firstOrNull { it.category == "project" || it.category == "goal" }?.content
        val timeGreeting = if (useBengali) {
            when (hour) {
                in 5..11 -> "গুড মর্নিং"
                in 12..16 -> "গুড আফটারনুন"
                in 17..20 -> "গুড ইভিনিং"
                else -> "হ্যালো"
            }
        } else {
            when (hour) {
                in 5..11 -> "Good morning"
                in 12..16 -> "Good afternoon"
                in 17..20 -> "Good evening"
                else -> "Hey there"
            }
        }

        val nameSuffix = if (!displayName.isNullOrBlank()) ", $displayName" else ""
        val title = "$timeGreeting$nameSuffix"

        val questions = if (useBengali) {
            buildList {
                if (!lastTopic.isNullOrBlank()) {
                    add("আগের \"$lastTopic\" আলোচনাটা কি আবার এগিয়ে নেব, নাকি নতুন কিছু শুরু করবে?")
                }
                if (!lastProjectMemory.isNullOrBlank()) {
                    add("তোমার \"$lastProjectMemory\" নিয়ে কোনো সাহায্য লাগবে আজকে?")
                }
                add("আজকের দিনটা কেমন যাচ্ছে? মন খুলে বলো, কী নিয়ে কথা বলবে!")
                add("কোনো নতুন আইডিয়া, কোডিং, বা প্ল্যান মাথায় আছে? একসাথে ভাবতে পারি।")
                add("তুমি চাইলে আজ কোনো কাজ গুছিয়ে দিতে পারি বা কোনো প্রশ্ন থাকলে জিজ্ঞেস করো।")
            }
        } else {
            buildList {
                if (!lastTopic.isNullOrBlank()) {
                    add("Want to pick up where we left off on \"$lastTopic\", or explore something new?")
                }
                if (!lastProjectMemory.isNullOrBlank()) {
                    add("How is it going with \"$lastProjectMemory\"? Need a hand with the next step?")
                }
                add("How's your day going? What's on your mind right now?")
                add("Thinking about a new project, idea, or problem we can crack together?")
                add("Anything you'd like me to plan, write, code, or look up for you today?")
            }
        }

        val chosenIdx = kotlin.math.abs(seed) % questions.size
        val question = questions[chosenIdx]

        val subtitle = if (useBengali) {
            if (memories.isNotEmpty()) "তোমার ${memories.size}টি জরুরি তথ্য ও আগের সব কথা আমার মনে আছে।"
            else "যা কথা হবে সব আমি মনে রাখব। যত খুশি চ্যাট পেজ খুলে নাও।"
        } else {
            if (memories.isNotEmpty()) "I remember ${memories.size} saved details and all our past chats."
            else "Everything we discuss stays remembered across every chat page."
        }

        val suggestions = if (useBengali) {
            buildList {
                if (!lastTopic.isNullOrBlank()) add("\"$lastTopic\" নিয়ে আবার আলোচনা করো")
                add("আজকের জন্য একটা স্মার্ট প্ল্যান বানাও")
                add("আমাকে একটা নতুন আইডিয়া দাও")
                add("কোডিংয়ে একটা সাহায্য লাগবে")
            }.take(3)
        } else {
            buildList {
                if (!lastTopic.isNullOrBlank()) add("Continue \"$lastTopic\"")
                add("Help me plan my day")
                add("Brainstorm a creative idea")
                add("Help me write or debug code")
            }.take(3)
        }

        return ProactiveGreeting(
            title = title,
            question = question,
            subtitle = subtitle,
            suggestions = suggestions
        )
    }

    private fun containsBengali(text: String): Boolean =
        text.any { it in '\u0980'..'\u09FF' }
}
