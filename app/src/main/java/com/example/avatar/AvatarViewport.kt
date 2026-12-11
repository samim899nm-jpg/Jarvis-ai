package com.example.avatar

import android.app.ActivityManager
import android.content.Context
import android.graphics.PixelFormat
import android.opengl.GLSurfaceView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.AvatarAppearanceConfig
import com.example.model.AvatarQualityMode
import com.example.model.AvatarState
import com.example.ui.theme.LocalJarvisTheme

@Composable
fun AvatarViewport(
    avatarState: AvatarState,
    lipSyncLevel: Float,
    appearance: AvatarAppearanceConfig,
    modifier: Modifier = Modifier,
    isFullscreen: Boolean = false,
    onToggleFullscreen: (() -> Unit)? = null,
    onAvatarTapped: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val theme = LocalJarvisTheme.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val supportsGles3 = remember {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        (am?.deviceConfigurationInfo?.reqGlEsVersion ?: 0) >= 0x30000
    }

    val renderer = remember { JarvisAvatarGlRenderer(context) }
    val glView = remember {
        if (supportsGles3) {
            GLSurfaceView(context).apply {
                setEGLContextClientVersion(3)
                setEGLConfigChooser(8, 8, 8, 8, 16, 0)
                holder.setFormat(PixelFormat.TRANSLUCENT)
                setZOrderOnTop(false)
                setRenderer(renderer)
                renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
            }
        } else null
    }

    LaunchedEffect(avatarState, lipSyncLevel, appearance, theme.primaryNeon) {
        renderer.avatarState = avatarState
        renderer.lipSyncLevel = lipSyncLevel
        renderer.appearance = appearance
        renderer.neonColorRgb = Triple(
            theme.primaryNeon.red,
            theme.primaryNeon.green,
            theme.primaryNeon.blue
        )
    }

    DisposableEffect(lifecycleOwner, glView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glView?.onResume()
                Lifecycle.Event.ON_PAUSE -> glView?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glView?.onPause()
        }
    }

    Box(
        modifier = modifier
            .pointerInput(glView) {
                detectTransformGestures { _, pan, zoom, _ ->
                    renderer.userYawDeg = (renderer.userYawDeg + pan.x * 0.25f).coerceIn(-65f, 65f)
                    renderer.userPitchDeg = (renderer.userPitchDeg + pan.y * 0.20f).coerceIn(-25f, 25f)
                    renderer.zoomFactor = (renderer.zoomFactor * zoom).coerceIn(0.7f, 1.85f)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        renderer.triggerGreeting()
                        onAvatarTapped?.invoke()
                    },
                    onDoubleTap = {
                        renderer.resetCamera()
                    }
                )
            }
    ) {
        if (appearance.showBackdropAura) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width * 0.5f, size.height * 0.52f)
                val r = size.minDimension * 0.44f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            theme.primaryNeon.copy(alpha = 0.24f * appearance.hologramIntensity),
                            theme.secondaryNeon.copy(alpha = 0.09f),
                            Color.Transparent
                        ),
                        center = c,
                        radius = r * 1.25f
                    ),
                    radius = r * 1.25f,
                    center = c
                )
                if (appearance.qualityMode != AvatarQualityMode.LOW) {
                    drawCircle(
                        color = theme.primaryNeon.copy(alpha = 0.28f),
                        radius = r * 0.88f,
                        center = c,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }
            }
        }

        if (glView != null) {
            AndroidView(
                factory = { glView },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "OpenGL ES 3.0 unavailable on this device. Showing holographic HUD mode.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Top HUD overlay controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = theme.glassTint.copy(alpha = 0.72f),
                shape = MaterialTheme.shapes.small
            ) {
                Text(
                    text = "AVATAR // ${avatarState.label.uppercase()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = theme.primaryNeon,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { renderer.resetCamera() },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("avatar_reset_camera_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.CenterFocusStrong,
                        contentDescription = "Reset 3D avatar camera",
                        tint = theme.primaryNeon
                    )
                }
                if (onToggleFullscreen != null) {
                    IconButton(
                        onClick = onToggleFullscreen,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("avatar_fullscreen_btn")
                    ) {
                        Icon(
                            imageVector = if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                            contentDescription = if (isFullscreen) "Exit fullscreen avatar" else "Fullscreen avatar",
                            tint = theme.primaryNeon
                        )
                    }
                }
            }
        }
    }
}
