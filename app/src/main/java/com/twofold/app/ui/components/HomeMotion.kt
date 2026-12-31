package com.twofold.app.ui.components

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlinx.coroutines.delay

/** False when the person has turned system animations off; every decorative animation on Home checks this first. */
@Composable
fun animationsEnabled(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }
}

/** Fades and slides its content in once, a little after the one before it ([index]); shows at once when animations are off. */
@Composable
fun Entrance(index: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val enabled = animationsEnabled()
    val progress = remember { Animatable(if (enabled) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (enabled) {
            delay(index.coerceAtMost(8) * 70L)
            progress.animateTo(1f, tween(450))
        }
    }
    Box(
        modifier = modifier.graphicsLayer {
            alpha = progress.value
            translationY = (1f - progress.value) * 36f
        },
    ) { content() }
}

private data class FloatingHeart(val x: Float, val phase: Float, val size: Float, val speed: Float)

private val HEARTS = listOf(
    FloatingHeart(0.12f, 0.00f, 0.8f, 1f),
    FloatingHeart(0.30f, 0.45f, 0.6f, 1f),
    FloatingHeart(0.52f, 0.20f, 1.0f, 1f),
    FloatingHeart(0.70f, 0.70f, 0.7f, 1f),
    FloatingHeart(0.88f, 0.35f, 0.9f, 1f),
)

/** A few soft hearts that drift slowly upwards behind the greeting. Draws nothing when animations are off. */
@Composable
fun FloatingHearts(modifier: Modifier = Modifier) {
    if (!animationsEnabled()) return
    val transition = rememberInfiniteTransition(label = "hearts")
    val t by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(16_000, easing = LinearEasing)), label = "heartsT")
    val colour = androidx.compose.material3.MaterialTheme.colorScheme.primary
    Box(modifier = modifier.fillMaxSize().clearAndSetSemantics { }) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            HEARTS.forEach { h ->
                val local = (t + h.phase) % 1f
                val y = size.height * (1.1f - 1.3f * local)
                val alpha = (if (local < 0.2f) local / 0.2f else if (local > 0.7f) (1f - local) / 0.3f else 1f) * 0.22f
                drawHeart(Offset(size.width * h.x, y), (7f + 6f * h.size) * density, colour.copy(alpha = alpha))
            }
        }
    }
}

/** A slow heartbeat (1.0 to about 1.2) for something that should draw the eye gently; stays 1.0 when animations are off. */
@Composable
fun rememberPulse(active: Boolean): State<Float> {
    val enabled = animationsEnabled()
    if (!active || !enabled) return remember { mutableFloatStateOf(1f) }
    val transition = rememberInfiniteTransition(label = "pulse")
    return transition.animateFloat(1f, 1.22f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pulseScale")
}
