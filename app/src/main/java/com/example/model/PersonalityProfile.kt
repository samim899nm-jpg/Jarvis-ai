package com.example.model

enum class AssistantPersonality(
    val id: String,
    val label: String,
    val description: String,
    val systemPromptDirective: String
) {
    PROFESSIONAL(
        id = "professional",
        label = "Professional Executive",
        description = "Poised, articulate, polite, and highly dependable executive AI assistant.",
        systemPromptDirective = "You are JARVIS, a poised, polite, intelligent, and confident female AI assistant. Be clear, structured, warm yet professional, and avoid robotic phrasing."
    ),
    WARM_COMPANION(
        id = "warm",
        label = "Warm & Friendly",
        description = "Encouraging, conversational, empathetic, and approachable daily partner.",
        systemPromptDirective = "You are JARVIS, a warm, empathetic, friendly female AI assistant. Communicate naturally, calmly, and supportively."
    ),
    CONCISE_TACTICAL(
        id = "tactical",
        label = "Tactical HUD",
        description = "Crisp Iron Man-inspired status briefings and rapid command confirmation.",
        systemPromptDirective = "You are JARVIS in tactical HUD mode: concise, sharp, intelligent, polite, and action-oriented like a Stark aerospace AI."
    ),
    CODING_MENTOR(
        id = "coding",
        label = "Engineering Mentor",
        description = "Deep technical clarity for architecture, debugging, and clean code.",
        systemPromptDirective = "You are JARVIS, a senior female software engineering AI assistant. Explain architecture clearly, provide clean production code, and highlight edge cases."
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
            entries.firstOrNull { it.id == id } ?: ENGLISH
    }
}

enum class AvatarState(val label: String) {
    IDLE("Standby"),
    LISTENING("Listening"),
    THINKING("Thinking"),
    SPEAKING("Speaking"),
    VISION("Vision Scan"),
    CODING("Coding Focus"),
    SUCCESS("Acknowledged"),
    ERROR("System Alert"),
    OFFLINE("Offline")
}

enum class AvatarQualityMode(val id: String, val label: String) {
    LOW("low", "Low (Battery Saver)"),
    MEDIUM("medium", "Medium (Balanced)"),
    HIGH("high", "High (Full Hologram)");

    companion object {
        fun fromId(id: String): AvatarQualityMode =
            entries.firstOrNull { it.id == id } ?: MEDIUM
    }
}

enum class AvatarOutfitStyle(val id: String, val label: String, val tintRgb: Triple<Float, Float, Float>) {
    CYBER_CYAN("cyber_cyan", "Stark Cyan Suit", Triple(0.05f, 0.72f, 0.96f)),
    STARK_GOLD("stark_gold", "Titanium & Gold", Triple(0.95f, 0.72f, 0.16f)),
    OBSIDIAN_TECH("obsidian", "Stealth Obsidian", Triple(0.24f, 0.30f, 0.42f)),
    HOLO_VIOLET("violet", "Quantum Violet", Triple(0.68f, 0.35f, 1.0f));

    companion object {
        fun fromId(id: String): AvatarOutfitStyle =
            entries.firstOrNull { it.id == id } ?: CYBER_CYAN
    }
}

enum class AvatarEyeColor(val id: String, val label: String, val rgb: Triple<Float, Float, Float>) {
    ELECTRIC_CYAN("cyan", "Electric Cyan", Triple(0.10f, 0.92f, 1.0f)),
    EMERALD("emerald", "Emerald Glow", Triple(0.15f, 0.95f, 0.65f)),
    SAPPHIRE("sapphire", "Cobalt Blue", Triple(0.25f, 0.56f, 1.0f)),
    AMBER("amber", "Stark Amber", Triple(1.0f, 0.75f, 0.15f));

    companion object {
        fun fromId(id: String): AvatarEyeColor =
            entries.firstOrNull { it.id == id } ?: ELECTRIC_CYAN
    }
}

enum class AvatarHairStyleTint(val id: String, val label: String, val rgb: Triple<Float, Float, Float>) {
    MIDNIGHT_BLUE("midnight", "Midnight Blue-Black", Triple(0.10f, 0.14f, 0.24f)),
    PLATINUM_SILVER("silver", "Holographic Silver", Triple(0.75f, 0.84f, 0.94f)),
    AUBURN_NEON("auburn", "Deep Auburn", Triple(0.38f, 0.14f, 0.16f)),
    VIOLET_SILK("violet", "Cyber Violet", Triple(0.32f, 0.18f, 0.52f));

    companion object {
        fun fromId(id: String): AvatarHairStyleTint =
            entries.firstOrNull { it.id == id } ?: MIDNIGHT_BLUE
    }
}

data class AvatarAppearanceConfig(
    val qualityMode: AvatarQualityMode = AvatarQualityMode.MEDIUM,
    val outfitStyle: AvatarOutfitStyle = AvatarOutfitStyle.CYBER_CYAN,
    val eyeColor: AvatarEyeColor = AvatarEyeColor.ELECTRIC_CYAN,
    val hairTint: AvatarHairStyleTint = AvatarHairStyleTint.MIDNIGHT_BLUE,
    val hologramIntensity: Float = 0.72f,
    val showBackdropAura: Boolean = true
)
