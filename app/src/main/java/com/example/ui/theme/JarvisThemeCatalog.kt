package com.example.ui.theme

import androidx.compose.ui.graphics.Color

enum class ThemeScheduleMode(val label: String) {
    MANUAL("Manual Selection"),
    AUTO_ROTATE("Auto-Rotate Every 30s"),
    RANDOM_ON_START("Random on Launch"),
    DAY_NIGHT_SCHEDULE("Day / Night Schedule")
}

data class JarvisThemeSpec(
    val id: String,
    val name: String,
    val category: String,
    val primaryNeon: Color,
    val secondaryNeon: Color,
    val tertiaryNeon: Color,
    val bgTop: Color,
    val bgBottom: Color,
    val glassTint: Color,
    val borderAlpha: Float = 0.55f,
    val glowStrength: Float = 0.85f,
    val defaultParticlePresetId: String = "NEURAL_WEB",
    val animationSpeed: Float = 1.0f
)

object JarvisThemeCatalog {

    val allThemes: List<JarvisThemeSpec> = listOf(
        JarvisThemeSpec(
            id = "neon_obsidian",
            name = "Neon Obsidian",
            category = "Stark & Cyber",
            primaryNeon = Color(0xFF39FF14),
            secondaryNeon = Color(0xFF00FFA3),
            tertiaryNeon = Color(0xFFB6FF00),
            bgTop = Color(0xFF000000),
            bgBottom = Color(0xFF03140A),
            glassTint = Color(0xFF071E11),
            glowStrength = 0.95f,
            defaultParticlePresetId = "NEURAL_WEB"
        ),
        JarvisThemeSpec(
            id = "cyber_blue",
            name = "Cyber Blue",
            category = "Stark & Cyber",
            primaryNeon = Color(0xFF00E5FF),
            secondaryNeon = Color(0xFF2979FF),
            tertiaryNeon = Color(0xFF1DE9B6),
            bgTop = Color(0xFF040914),
            bgBottom = Color(0xFF0A1628),
            glassTint = Color(0xFF0E1D33),
            defaultParticlePresetId = "NEURAL_WEB"
        ),
        JarvisThemeSpec(
            id = "stark_gold",
            name = "Stark Gold",
            category = "Stark & Cyber",
            primaryNeon = Color(0xFFFFC400),
            secondaryNeon = Color(0xFFFF5252),
            tertiaryNeon = Color(0xFF00E5FF),
            bgTop = Color(0xFF120B05),
            bgBottom = Color(0xFF21120A),
            glassTint = Color(0xFF26170D),
            defaultParticlePresetId = "ARC_REACTOR_EMBERS"
        ),
        JarvisThemeSpec(
            id = "arc_reactor_cyan",
            name = "Arc Reactor Cyan",
            category = "Stark & Cyber",
            primaryNeon = Color(0xFF40F9FF),
            secondaryNeon = Color(0xFF00B0FF),
            tertiaryNeon = Color(0xFFA7FFEB),
            bgTop = Color(0xFF030D14),
            bgBottom = Color(0xFF072130),
            glassTint = Color(0xFF0B293B),
            glowStrength = 1.0f,
            defaultParticlePresetId = "ORBITING_RINGS"
        ),
        JarvisThemeSpec(
            id = "holo_magenta",
            name = "Holo Magenta",
            category = "Prismatic & Synth",
            primaryNeon = Color(0xFFFF2CF7),
            secondaryNeon = Color(0xFF7C4DFF),
            tertiaryNeon = Color(0xFF00E5FF),
            bgTop = Color(0xFF14051A),
            bgBottom = Color(0xFF230A30),
            glassTint = Color(0xFF291038),
            defaultParticlePresetId = "PRISM_SHARDS"
        ),
        JarvisThemeSpec(
            id = "emerald_matrix",
            name = "Emerald Matrix",
            category = "Stark & Cyber",
            primaryNeon = Color(0xFF00FF87),
            secondaryNeon = Color(0xFF1DE9B6),
            tertiaryNeon = Color(0xFF69F0AE),
            bgTop = Color(0xFF031009),
            bgBottom = Color(0xFF072114),
            glassTint = Color(0xFF0B291A),
            defaultParticlePresetId = "MATRIX_RAIN"
        ),
        JarvisThemeSpec(
            id = "solar_flare",
            name = "Solar Flare",
            category = "Cosmic & Aurora",
            primaryNeon = Color(0xFFFF7A00),
            secondaryNeon = Color(0xFFFFD600),
            tertiaryNeon = Color(0xFFFF3D00),
            bgTop = Color(0xFF150803),
            bgBottom = Color(0xFF281006),
            glassTint = Color(0xFF2F150A),
            defaultParticlePresetId = "SOLAR_FLARE_ARCS"
        ),
        JarvisThemeSpec(
            id = "arctic_ice",
            name = "Arctic Ice",
            category = "Cosmic & Aurora",
            primaryNeon = Color(0xFF80F5FF),
            secondaryNeon = Color(0xFFB3E5FC),
            tertiaryNeon = Color(0xFF40C4FF),
            bgTop = Color(0xFF06111A),
            bgBottom = Color(0xFF0F2536),
            glassTint = Color(0xFF132D40),
            defaultParticlePresetId = "CYBER_SNOW"
        ),
        JarvisThemeSpec(
            id = "crimson_fury",
            name = "Crimson Fury",
            category = "Tactical & Monochrome",
            primaryNeon = Color(0xFFFF2E4C),
            secondaryNeon = Color(0xFFFF6E40),
            tertiaryNeon = Color(0xFFFFC107),
            bgTop = Color(0xFF160408),
            bgBottom = Color(0xFF2A0811),
            glassTint = Color(0xFF330C16),
            defaultParticlePresetId = "LASER_SCAN_LINES"
        ),
        JarvisThemeSpec(
            id = "quantum_violet",
            name = "Quantum Violet",
            category = "Cosmic & Aurora",
            primaryNeon = Color(0xFFB388FF),
            secondaryNeon = Color(0xFF651FFF),
            tertiaryNeon = Color(0xFF18FFFF),
            bgTop = Color(0xFF0B051A),
            bgBottom = Color(0xFF180C36),
            glassTint = Color(0xFF1E1140),
            defaultParticlePresetId = "QUANTUM_DUST"
        ),
        JarvisThemeSpec(
            id = "deep_ocean",
            name = "Deep Ocean",
            category = "Cosmic & Aurora",
            primaryNeon = Color(0xFF00D2FF),
            secondaryNeon = Color(0xFF3A7BD5),
            tertiaryNeon = Color(0xFF64FFDA),
            bgTop = Color(0xFF020C17),
            bgBottom = Color(0xFF051C33),
            glassTint = Color(0xFF09233D),
            defaultParticlePresetId = "SONIC_RIPPLES"
        ),
        JarvisThemeSpec(
            id = "midnight_indigo",
            name = "Midnight Indigo",
            category = "Tactical & Monochrome",
            primaryNeon = Color(0xFF6C8CFF),
            secondaryNeon = Color(0xFF536DFE),
            tertiaryNeon = Color(0xFF40C4FF),
            bgTop = Color(0xFF050716),
            bgBottom = Color(0xFF0C1233),
            glassTint = Color(0xFF111840),
            defaultParticlePresetId = "STAR_FIELD"
        ),
        JarvisThemeSpec(
            id = "plasma_pink",
            name = "Plasma Pink",
            category = "Prismatic & Synth",
            primaryNeon = Color(0xFFFF4D9D),
            secondaryNeon = Color(0xFFFF80AB),
            tertiaryNeon = Color(0xFF7C4DFF),
            bgTop = Color(0xFF170512),
            bgBottom = Color(0xFF2E0A24),
            glassTint = Color(0xFF360E2B),
            defaultParticlePresetId = "PLASMA_SPARKS"
        ),
        JarvisThemeSpec(
            id = "hyper_lime",
            name = "Hyper Lime",
            category = "Prismatic & Synth",
            primaryNeon = Color(0xFFB2FF59),
            secondaryNeon = Color(0xFF00E676),
            tertiaryNeon = Color(0xFF00E5FF),
            bgTop = Color(0xFF071204),
            bgBottom = Color(0xFF102409),
            glassTint = Color(0xFF152E0D),
            defaultParticlePresetId = "CIRCUIT_TRACES"
        ),
        JarvisThemeSpec(
            id = "neon_sunset",
            name = "Neon Sunset",
            category = "Prismatic & Synth",
            primaryNeon = Color(0xFFFF6D00),
            secondaryNeon = Color(0xFFFF2CF7),
            tertiaryNeon = Color(0xFFFFD740),
            bgTop = Color(0xFF180814),
            bgBottom = Color(0xFF2E1220),
            glassTint = Color(0xFF381628),
            defaultParticlePresetId = "AURORA_RIBBONS"
        ),
        JarvisThemeSpec(
            id = "obsidian_gold",
            name = "Obsidian Gold",
            category = "Tactical & Monochrome",
            primaryNeon = Color(0xFFFFD54F),
            secondaryNeon = Color(0xFFFFAB00),
            tertiaryNeon = Color(0xFF80D8FF),
            bgTop = Color(0xFF08080A),
            bgBottom = Color(0xFF151412),
            glassTint = Color(0xFF1C1A16),
            defaultParticlePresetId = "DIAMOND_LATTICE"
        ),
        JarvisThemeSpec(
            id = "cobalt_pulse",
            name = "Cobalt Pulse",
            category = "Stark & Cyber",
            primaryNeon = Color(0xFF448AFF),
            secondaryNeon = Color(0xFF00E5FF),
            tertiaryNeon = Color(0xFF82B1FF),
            bgTop = Color(0xFF040919),
            bgBottom = Color(0xFF0A193B),
            glassTint = Color(0xFF0E2047),
            defaultParticlePresetId = "RADAR_WAVES"
        ),
        JarvisThemeSpec(
            id = "aurora_borealis",
            name = "Aurora Borealis",
            category = "Cosmic & Aurora",
            primaryNeon = Color(0xFF38F9D7),
            secondaryNeon = Color(0xFF43E97B),
            tertiaryNeon = Color(0xFF7F53AC),
            bgTop = Color(0xFF041216),
            bgBottom = Color(0xFF09242E),
            glassTint = Color(0xFF0D2E38),
            defaultParticlePresetId = "AURORA_RIBBONS"
        ),
        JarvisThemeSpec(
            id = "ruby_laser",
            name = "Ruby Laser",
            category = "Tactical & Monochrome",
            primaryNeon = Color(0xFFFF1744),
            secondaryNeon = Color(0xFFFF5252),
            tertiaryNeon = Color(0xFFEA80FC),
            bgTop = Color(0xFF140309),
            bgBottom = Color(0xFF290714),
            glassTint = Color(0xFF300B19),
            defaultParticlePresetId = "METEOR_SHOWER"
        ),
        JarvisThemeSpec(
            id = "titanium_silver",
            name = "Titanium Silver",
            category = "Tactical & Monochrome",
            primaryNeon = Color(0xFFD8E6F5),
            secondaryNeon = Color(0xFF90CAF9),
            tertiaryNeon = Color(0xFF80DEEA),
            bgTop = Color(0xFF0A0D12),
            bgBottom = Color(0xFF171E26),
            glassTint = Color(0xFF1E2630),
            defaultParticlePresetId = "HOLO_HEX_GRID"
        ),
        JarvisThemeSpec(
            id = "electric_teal",
            name = "Electric Teal",
            category = "Stark & Cyber",
            primaryNeon = Color(0xFF00F5D4),
            secondaryNeon = Color(0xFF00BBF9),
            tertiaryNeon = Color(0xFFFEE440),
            bgTop = Color(0xFF031112),
            bgBottom = Color(0xFF082426),
            glassTint = Color(0xFF0C2E30),
            defaultParticlePresetId = "ENERGY_ORBS"
        ),
        JarvisThemeSpec(
            id = "cosmic_purple",
            name = "Cosmic Purple",
            category = "Cosmic & Aurora",
            primaryNeon = Color(0xFFD500F9),
            secondaryNeon = Color(0xFF651FFF),
            tertiaryNeon = Color(0xFF00E5FF),
            bgTop = Color(0xFF0D0417),
            bgBottom = Color(0xFF1D0933),
            glassTint = Color(0xFF240D3D),
            defaultParticlePresetId = "INFINITY_GALAXY"
        ),
        JarvisThemeSpec(
            id = "volt_yellow",
            name = "Volt Yellow",
            category = "Prismatic & Synth",
            primaryNeon = Color(0xFFEEFF41),
            secondaryNeon = Color(0xFFFFD600),
            tertiaryNeon = Color(0xFF00E5FF),
            bgTop = Color(0xFF101204),
            bgBottom = Color(0xFF202408),
            glassTint = Color(0xFF272B0C),
            defaultParticlePresetId = "DATA_PILLARS"
        ),
        JarvisThemeSpec(
            id = "infrared_red",
            name = "Infrared Red",
            category = "Tactical & Monochrome",
            primaryNeon = Color(0xFFFF3D00),
            secondaryNeon = Color(0xFFFF9100),
            tertiaryNeon = Color(0xFFFF1744),
            bgTop = Color(0xFF140502),
            bgBottom = Color(0xFF290A04),
            glassTint = Color(0xFF330E06),
            defaultParticlePresetId = "HEARTBEAT_PULSE"
        ),
        JarvisThemeSpec(
            id = "glacier_mint",
            name = "Glacier Mint",
            category = "Cosmic & Aurora",
            primaryNeon = Color(0xFF64FFDA),
            secondaryNeon = Color(0xFF18FFFF),
            tertiaryNeon = Color(0xFFB2DFDB),
            bgTop = Color(0xFF041211),
            bgBottom = Color(0xFF092623),
            glassTint = Color(0xFF0E302C),
            defaultParticlePresetId = "CYBER_FIREFLIES"
        ),
        JarvisThemeSpec(
            id = "onyx_emerald",
            name = "Onyx Emerald",
            category = "Tactical & Monochrome",
            primaryNeon = Color(0xFF1DE9B6),
            secondaryNeon = Color(0xFF00BFA5),
            tertiaryNeon = Color(0xFF80CBC4),
            bgTop = Color(0xFF050A09),
            bgBottom = Color(0xFF0D1A17),
            glassTint = Color(0xFF12211E),
            defaultParticlePresetId = "SHIELD_HEXAGONS"
        ),
        JarvisThemeSpec(
            id = "sakura_neon",
            name = "Sakura Neon",
            category = "Prismatic & Synth",
            primaryNeon = Color(0xFFFF80AB),
            secondaryNeon = Color(0xFFFFB2C8),
            tertiaryNeon = Color(0xFF80D8FF),
            bgTop = Color(0xFF160810),
            bgBottom = Color(0xFF2B1020),
            glassTint = Color(0xFF331426),
            defaultParticlePresetId = "NEON_BOKEH"
        ),
        JarvisThemeSpec(
            id = "amber_reactor",
            name = "Amber Reactor",
            category = "Stark & Cyber",
            primaryNeon = Color(0xFFFFAB00),
            secondaryNeon = Color(0xFFFF6D00),
            tertiaryNeon = Color(0xFF00E5FF),
            bgTop = Color(0xFF120B03),
            bgBottom = Color(0xFF261706),
            glassTint = Color(0xFF2E1C09),
            defaultParticlePresetId = "ARC_REACTOR_EMBERS"
        ),
        JarvisThemeSpec(
            id = "prism_rainbow",
            name = "Prism Rainbow",
            category = "Prismatic & Synth",
            primaryNeon = Color(0xFF00E5FF),
            secondaryNeon = Color(0xFFFF4081),
            tertiaryNeon = Color(0xFFFFEA00),
            bgTop = Color(0xFF090914),
            bgBottom = Color(0xFF16132B),
            glassTint = Color(0xFF1D1838),
            defaultParticlePresetId = "PRISM_SHARDS"
        ),
        JarvisThemeSpec(
            id = "starlight_white",
            name = "Starlight White",
            category = "Tactical & Monochrome",
            primaryNeon = Color(0xFFF0F8FF),
            secondaryNeon = Color(0xFF80D8FF),
            tertiaryNeon = Color(0xFFB3E5FC),
            bgTop = Color(0xFF070A10),
            bgBottom = Color(0xFF121824),
            glassTint = Color(0xFF192130),
            defaultParticlePresetId = "CONSTELLATION_MESH"
        ),
        JarvisThemeSpec(
            id = "ultraviolet_haze",
            name = "Ultraviolet Haze",
            category = "Cosmic & Aurora",
            primaryNeon = Color(0xFF9C4DFF),
            secondaryNeon = Color(0xFFE040FB),
            tertiaryNeon = Color(0xFF00E5FF),
            bgTop = Color(0xFF0B0417),
            bgBottom = Color(0xFF190A33),
            glassTint = Color(0xFF210E40),
            defaultParticlePresetId = "VORTEX_SPIRAL"
        ),
        JarvisThemeSpec(
            id = "cyberpunk_coral",
            name = "Cyberpunk Coral",
            category = "Prismatic & Synth",
            primaryNeon = Color(0xFFFF5E7E),
            secondaryNeon = Color(0xFF00F5D4),
            tertiaryNeon = Color(0xFFFFD166),
            bgTop = Color(0xFF140710),
            bgBottom = Color(0xFF260F20),
            glassTint = Color(0xFF2E1328),
            defaultParticlePresetId = "WARP_TUNNEL"
        ),
        JarvisThemeSpec(
            id = "stealth_graphite",
            name = "Stealth Graphite",
            category = "Tactical & Monochrome",
            primaryNeon = Color(0xFF90A4AE),
            secondaryNeon = Color(0xFF4FC3F7),
            tertiaryNeon = Color(0xFF80CBC4),
            bgTop = Color(0xFF07090B),
            bgBottom = Color(0xFF11161A),
            glassTint = Color(0xFF181E24),
            defaultParticlePresetId = "NANOBOT_SWARM"
        ),
        JarvisThemeSpec(
            id = "bioluminescent",
            name = "Bioluminescent",
            category = "Cosmic & Aurora",
            primaryNeon = Color(0xFF00F0FF),
            secondaryNeon = Color(0xFF00FF9D),
            tertiaryNeon = Color(0xFF7B61FF),
            bgTop = Color(0xFF020C14),
            bgBottom = Color(0xFF051D2E),
            glassTint = Color(0xFF08263B),
            defaultParticlePresetId = "MAGNETIC_FLUX"
        ),
        JarvisThemeSpec(
            id = "phantom_blue",
            name = "Phantom Blue",
            category = "Stark & Cyber",
            primaryNeon = Color(0xFF38BDF8),
            secondaryNeon = Color(0xFF818CF8),
            tertiaryNeon = Color(0xFF2DD4BF),
            bgTop = Color(0xFF040914),
            bgBottom = Color(0xFF0B162C),
            glassTint = Color(0xFF101F3B),
            defaultParticlePresetId = "BINARY_STREAMS"
        ),
        JarvisThemeSpec(
            id = "crystal_rose",
            name = "Crystal Rose",
            category = "Prismatic & Synth",
            primaryNeon = Color(0xFFFB7185),
            secondaryNeon = Color(0xFFF472B6),
            tertiaryNeon = Color(0xFFA78BFA),
            bgTop = Color(0xFF14060D),
            bgBottom = Color(0xFF260D1A),
            glassTint = Color(0xFF301222),
            defaultParticlePresetId = "COMET_ORBITS"
        ),
        JarvisThemeSpec(
            id = "infinity_neon",
            name = "Infinity Neon",
            category = "Prismatic & Synth",
            primaryNeon = Color(0xFF00FFFF),
            secondaryNeon = Color(0xFFFF00FF),
            tertiaryNeon = Color(0xFF39FF14),
            bgTop = Color(0xFF070514),
            bgBottom = Color(0xFF120B2B),
            glassTint = Color(0xFF181038),
            glowStrength = 1.0f,
            defaultParticlePresetId = "INFINITY_GALAXY"
        )
    )

    val categories: List<String> = allThemes.map { it.category }.distinct()

    fun findById(id: String): JarvisThemeSpec =
        allThemes.firstOrNull { it.id == id } ?: allThemes.first()

    fun buildCustomTheme(
        primaryArgb: Long,
        secondaryArgb: Long,
        bgArgb: Long,
        borderAlpha: Float,
        glowStrength: Float
    ): JarvisThemeSpec {
        val baseBg = Color(bgArgb)
        return JarvisThemeSpec(
            id = "custom",
            name = "Custom Neon",
            category = "Custom",
            primaryNeon = Color(primaryArgb),
            secondaryNeon = Color(secondaryArgb),
            tertiaryNeon = Color(primaryArgb).copy(alpha = 0.85f),
            bgTop = baseBg,
            bgBottom = Color(
                red = (baseBg.red * 1.45f).coerceAtMost(0.24f),
                green = (baseBg.green * 1.45f).coerceAtMost(0.24f),
                blue = (baseBg.blue * 1.45f).coerceAtMost(0.28f),
                alpha = 1f
            ),
            glassTint = Color(
                red = (baseBg.red * 1.6f + 0.03f).coerceAtMost(0.28f),
                green = (baseBg.green * 1.6f + 0.03f).coerceAtMost(0.28f),
                blue = (baseBg.blue * 1.6f + 0.05f).coerceAtMost(0.34f),
                alpha = 1f
            ),
            borderAlpha = borderAlpha.coerceIn(0.2f, 1f),
            glowStrength = glowStrength.coerceIn(0.2f, 1.2f),
            defaultParticlePresetId = "ENERGY_ORBS"
        )
    }
}
