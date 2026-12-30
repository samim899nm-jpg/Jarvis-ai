package com.example.ui.screens

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.AiOrbState
import com.example.model.AnimationQuality
import com.example.ui.components.V3StatusPill
import com.example.ui.orb.JarvisAiOrb
import com.example.ui.theme.LocalJarvisPalette
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    quality: AnimationQuality = AnimationQuality.BALANCED,
    onFinished: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val context = LocalContext.current
    val animatorScale = remember {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }.getOrDefault(1f)
    }

    val fadeAlpha = remember { Animatable(if (animatorScale == 0f) 1f else 0f) }
    val scaleFactor = remember { Animatable(if (animatorScale == 0f) 1f else 0.86f) }

    LaunchedEffect(animatorScale) {
        if (animatorScale == 0f) {
            onFinished()
            return@LaunchedEffect
        }
        fadeAlpha.animateTo(1f, tween(durationMillis = 420, easing = FastOutSlowInEasing))
        scaleFactor.animateTo(1f, tween(durationMillis = 360, easing = FastOutSlowInEasing))
        delay(450L)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .testTag("splash_screen_root")
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .alpha(fadeAlpha.value)
                .scale(scaleFactor.value),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            V3StatusPill(
                label = "SYSTEMS ONLINE",
                color = palette.accentCyan
            )
            Spacer(Modifier.height(22.dp))
            JarvisAiOrb(
                state = AiOrbState.CONNECTING,
                audioLevel = 0.35f,
                quality = quality,
                size = 196.dp,
                modifier = Modifier.testTag("splash_orb")
            )
            Spacer(Modifier.height(24.dp))
            Text(
                text = "JARVIS 5.0",
                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                color = palette.textPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Holographic Neural Companion & Device Control",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
                textAlign = TextAlign.Center
            )
        }

        TextButton(
            onClick = onFinished,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp)
                .testTag("splash_skip_button")
        ) {
            Text("Continue", color = palette.silver)
        }
    }
}
