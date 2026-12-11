package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.JarvisUserPreferences
import com.example.ui.components.NeonGlassCard
import com.example.ui.components.ParticlePreset
import com.example.ui.components.ParticleQualityTier
import com.example.ui.theme.JarvisThemeCatalog
import com.example.ui.theme.LocalJarvisTheme
import com.example.ui.theme.ThemeScheduleMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeStudioScreen(
    prefs: JarvisUserPreferences,
    onSelectTheme: (themeId: String, syncedParticleId: String?) -> Unit,
    onSetScheduleMode: (ThemeScheduleMode) -> Unit,
    onSaveCustomTheme: (primary: Long, secondary: Long, bg: Long, border: Float, glow: Float) -> Unit,
    onUpdateParticleSettings: (
        presetId: String?,
        enabled: Boolean?,
        quality: ParticleQualityTier?,
        density: Float?,
        speed: Float?
    ) -> Unit
) {
    val activeTheme = LocalJarvisTheme.current
    var selectedCategory by remember { mutableStateOf("All") }
    var customPrimary by remember(prefs.customThemePrimary) { mutableLongStateOf(prefs.customThemePrimary) }
    var customSecondary by remember(prefs.customThemeSecondary) { mutableLongStateOf(prefs.customThemeSecondary) }
    var customBorder by remember(prefs.customThemeBorderAlpha) { mutableFloatStateOf(prefs.customThemeBorderAlpha) }
    var customGlow by remember(prefs.customThemeGlow) { mutableFloatStateOf(prefs.customThemeGlow) }

    val filteredThemes = remember(selectedCategory) {
        if (selectedCategory == "All") JarvisThemeCatalog.allThemes
        else JarvisThemeCatalog.allThemes.filter { it.category == selectedCategory }
    }

    val neonSwatchPalette = remember {
        listOf(
            0xFF00E5FFL, 0xFFFFC400L, 0xFF00FF87L, 0xFFFF2CF7L,
            0xFFFF5252L, 0xFF7C4DFFL, 0xFF38BDF8L, 0xFFEEFF41L
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        NeonGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Palette, contentDescription = null, tint = activeTheme.primaryNeon)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("Theme & Particle Studio", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "${JarvisThemeCatalog.allThemes.size} Neon Themes • ${ParticlePreset.entries.size} Particle Presets",
                            style = MaterialTheme.typography.labelSmall,
                            color = activeTheme.primaryNeon
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        val pick = JarvisThemeCatalog.allThemes.random()
                        onSelectTheme(pick.id, pick.defaultParticlePresetId)
                    }
                ) {
                    Icon(Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Random")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text("Theme Schedule Mode", style = MaterialTheme.typography.labelMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ThemeScheduleMode.entries.forEach { mode ->
                    FilterChip(
                        selected = prefs.themeScheduleMode == mode,
                        onClick = { onSetScheduleMode(mode) },
                        label = { Text(mode.label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (listOf("All") + JarvisThemeCatalog.categories).forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat) }
                    )
                }
            }
        }

        // 36 Animated Neon Themes Grid
        NeonGlassCard {
            Text("Animated Neon Themes (${filteredThemes.size})", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                filteredThemes.forEach { spec ->
                    val isSelected = prefs.themeId == spec.id
                    Surface(
                        modifier = Modifier
                            .width(156.dp)
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onSelectTheme(spec.id, spec.defaultParticlePresetId) },
                        color = spec.glassTint.copy(alpha = 0.85f),
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) spec.primaryNeon else spec.primaryNeon.copy(alpha = 0.35f)
                        )
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(Modifier.size(14.dp).clip(CircleShape).background(spec.primaryNeon))
                                Box(Modifier.size(14.dp).clip(CircleShape).background(spec.secondaryNeon))
                                Box(Modifier.size(14.dp).clip(CircleShape).background(spec.tertiaryNeon))
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = spec.name,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                            Text(
                                text = spec.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = spec.primaryNeon,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // 32 Procedural Particle Engine Presets
        NeonGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = activeTheme.primaryNeon)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Particle Engine (${ParticlePreset.entries.size} Presets)", style = MaterialTheme.typography.titleMedium)
                }
                Switch(
                    checked = prefs.particleEnabled,
                    onCheckedChange = { onUpdateParticleSettings(null, it, null, null, null) }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text("Performance Quality Tier (Battery & 2GB RAM Friendly)", style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ParticleQualityTier.entries.forEach { q ->
                    FilterChip(
                        selected = prefs.particleQuality == q,
                        onClick = { onUpdateParticleSettings(null, null, q, null, null) },
                        label = { Text(q.label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text("Particle Density: ${(prefs.particleDensity * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = prefs.particleDensity,
                onValueChange = { onUpdateParticleSettings(null, null, null, it, null) },
                valueRange = 0.25f..1.35f
            )
            Text("Animation Speed: ${"%.2f".format(prefs.particleSpeed)}x", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = prefs.particleSpeed,
                onValueChange = { onUpdateParticleSettings(null, null, null, null, it) },
                valueRange = 0.3f..2.0f
            )

            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ParticlePreset.entries.forEach { p ->
                    FilterChip(
                        selected = prefs.particlePresetId == p.id,
                        onClick = { onUpdateParticleSettings(p.id, true, null, null, null) },
                        label = { Text(p.label) }
                    )
                }
            }
        }

        // Custom Theme Creator
        NeonGlassCard {
            Text("Custom Saved Neon Theme", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            Text("Primary Neon Accent", style = MaterialTheme.typography.labelMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                neonSwatchPalette.forEach { argb ->
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .clickable { customPrimary = argb }
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text("Secondary Neon Accent", style = MaterialTheme.typography.labelMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                neonSwatchPalette.forEach { argb ->
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .clickable { customSecondary = argb }
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text("Glass Border Opacity: ${(customBorder * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
            Slider(value = customBorder, onValueChange = { customBorder = it }, valueRange = 0.2f..1.0f)
            Text("Glow Intensity: ${(customGlow * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
            Slider(value = customGlow, onValueChange = { customGlow = it }, valueRange = 0.25f..1.2f)
            Button(
                onClick = {
                    onSaveCustomTheme(customPrimary, customSecondary, 0xFF050A14L, customBorder, customGlow)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save & Activate Custom Theme")
            }
        }
    }
}
