package com.example.model

enum class AssistantPersonality(
    val id: String,
    val label: String,
    val description: String,
    val systemPromptDirective: String
) {
    PROFESSIONAL(
        id = "professional",
        label = "Executive",
        description = "Poised, clear, articulate, and reliable personal assistant.",
        systemPromptDirective = "You are JARVIS, a poised, intelligent, polite female AI assistant. Communicate clearly, concisely, and warmly without robotic filler."
    ),
    WARM_COMPANION(
        id = "warm",
        label = "Warm & Natural",
        description = "Conversational, empathetic, and encouraging daily assistant.",
        systemPromptDirective = "You are JARVIS, a warm, empathetic, approachable female AI assistant. Respond naturally and supportively."
    ),
    CONCISE_TACTICAL(
        id = "tactical",
        label = "Concise",
        description = "Direct, structured answers optimized for fast voice briefings.",
        systemPromptDirective = "You are JARVIS in concise briefing mode: sharp, accurate, direct, and easy to follow."
    ),
    CODING_MENTOR(
        id = "coding",
        label = "Engineering",
        description = "Deep technical rigor for architecture, debugging, and clean code.",
        systemPromptDirective = "You are JARVIS, a senior female software engineer. Explain architecture cleanly, write production-ready code, and note edge cases."
    );

    companion object {
        fun fromId(id: String): AssistantPersonality =
            entries.firstOrNull { it.id == id } ?: PROFESSIONAL
    }
}

enum class AssistantLanguage(
    val id: String,
    val label: String,
    val bcp47: String
) {
    AUTO("auto", "Auto (En / Bn / Hi)", "en-US"),
    ENGLISH("en", "English", "en-US"),
    BENGALI("bn", "Bengali (Bangla)", "bn-BD"),
    HINDI("hi", "Hindi", "hi-IN");

    companion object {
        fun fromId(id: String): AssistantLanguage =
            entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class AiOrbState(val label: String) {
    IDLE("Ready"),
    LISTENING("Listening"),
    THINKING("Thinking"),
    SPEAKING("Speaking"),
    ERROR("Attention"),
    CONNECTING("Connecting")
}

enum class AnimationQuality(val id: String, val label: String, val particleCount: Int, val targetFps: Int) {
    HIGH("high", "High (60 FPS)", 28, 60),
    BALANCED("balanced", "Balanced", 16, 40),
    LOW("low", "Low-RAM Lite", 8, 24);

    companion object {
        fun fromId(id: String): AnimationQuality =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: BALANCED
    }
}

enum class ThemeMode(val id: String, val label: String) {
    DARK("dark", "Dark"),
    LIGHT("light", "Light"),
    SYSTEM("system", "System");

    companion object {
        fun fromId(id: String): ThemeMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: DARK
    }
}

enum class AccentPreset(val id: String, val label: String, val primaryHex: Long, val secondaryHex: Long) {
    EMERALD("emerald", "Emerald", 0xFF10B981, 0xFF22D3EE),
    SOFT_GREEN("soft_green", "Mint Emerald", 0xFF34D399, 0xFF10B981),
    CYAN("cyan", "Ocean Cyan", 0xFF06B6D4, 0xFF34D399),
    GRAPHITE("graphite", "Pure Graphite", 0xFF94A3B8, 0xFF10B981);

    companion object {
        fun fromId(id: String): AccentPreset =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: EMERALD
    }
}

enum class JarvisToolId(
    val id: String,
    val title: String,
    val subtitle: String,
    val promptTemplate: String
) {
    GENERAL_ASSISTANT(
        "general",
        "General Assistant",
        "Everyday answers, planning, and reasoning",
        ""
    ),
    AI_WRITING(
        "writing",
        "AI Writing",
        "Emails, essays, reports, and polished copy",
        "Write a well-structured, natural, publication-ready piece about: "
    ),
    CODE_ASSISTANT(
        "coding",
        "Code Assistant",
        "Multi-language IDE, debug, and HTML preview",
        "Write clean, well-commented code and explain how it works: "
    ),
    TRANSLATOR(
        "translator",
        "Translator",
        "Natural Bengali, Hindi, English & global translation",
        "Translate accurately while preserving tone and meaning (detect source language and translate clearly): "
    ),
    TEXT_SUMMARIZER(
        "summarizer",
        "Text Summarizer",
        "Key points, action items, and executive briefs",
        "Summarize the core ideas into clear bullet points and key takeaways:\n\n"
    ),
    DOCUMENT_ANALYZER(
        "document",
        "Document Analyzer",
        "Inspect text files, code, logs, and notes",
        "Analyze this document thoroughly, extract key facts, risks, and action items:\n\n"
    ),
    IMAGE_UNDERSTANDING(
        "vision",
        "Image Understanding",
        "Camera & gallery visual reasoning and OCR",
        "Inspect the attached image in detail, read any visible text, and answer: "
    ),
    STUDY_ASSISTANT(
        "study",
        "Study Assistant",
        "Concept breakdowns, step-by-step tutoring & quizzes",
        "Teach me this topic step-by-step with intuitive examples and a quick check question: "
    ),
    QA_EXPERT(
        "qa",
        "Question & Answer",
        "Fast, direct factual explanations",
        "Answer clearly, verify assumptions, and keep it concise: "
    ),
    BRAINSTORMING(
        "brainstorm",
        "Idea Brainstorming",
        "Product concepts, names, workflows & strategy",
        "Generate diverse, practical, original ideas with pros and next steps for: "
    ),
    WEB_BROWSER(
        "browser",
        "Web Assistant",
        "Open websites, read pages, and summarize articles",
        ""
    );

    companion object {
        fun fromId(id: String): JarvisToolId =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: GENERAL_ASSISTANT
    }
}
