package com.twofold.app.ui.components

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlin.random.Random

private const val PIECES = 26
private const val DURATION_MS = 1800

private data class Piece(
    val startX: Float, // 0..1 of the width
    val drift: Float, // sideways travel, -0.15..0.15 of the width
    val delay: Float, // 0..0.35 of the animation
    val size: Float, // dp-ish scale 0..1
    val spin: Float, // degrees per full fall
    val colorIndex: Int,
    val heart: Boolean,
)

/**
 * A short shower of hearts and dots for a happy moment (something got done).
 *
 * Draws nothing at rest. Each time [trigger] changes to a non-null value it plays once for about 1.8 seconds, gives a
 * gentle haptic tap, and is skipped (no animation, haptic still given) when the user has turned animations off.
 * It never takes touches, so it can sit on top of a screen.
 */
@Composable
fun CelebrationOverlay(trigger: Any?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val progress = remember { Animatable(1f) }
    val pieces = remember(trigger) { List(PIECES) { randomPiece() } }

    LaunchedEffect(trigger) {
        if (trigger == null) return@LaunchedEffect
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        val animationsOff = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
        if (animationsOff) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(DURATION_MS, easing = LinearEasing))
    }

    val palette = listOf(
        androidx.compose.material3.MaterialTheme.colorScheme.primary,
        androidx.compose.material3.MaterialTheme.colorScheme.secondary,
        androidx.compose.material3.MaterialTheme.colorScheme.tertiary,
        androidx.compose.material3.MaterialTheme.colorScheme.primaryContainer,
    )

    Box(modifier = modifier.fillMaxSize().clearAndSetSemantics { }.testTag("celebration")) {
        if (progress.value < 1f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val t = progress.value
                pieces.forEach { piece ->
                    val local = ((t - piece.delay) / (1f - piece.delay)).coerceIn(0f, 1f)
                    if (local <= 0f || local >= 1f) return@forEach
                    val x = (piece.startX + piece.drift * local) * size.width
                    // Start a little above the top edge and fall past the middle of the screen.
                    val y = (-0.05f + 0.85f * local) * size.height
                    val alpha = if (local > 0.7f) (1f - local) / 0.3f else 1f
                    val color = palette[piece.colorIndex % palette.size].copy(alpha = alpha)
                    val radius = (6f + 8f * piece.size) * density
                    rotate(piece.spin * local, pivot = Offset(x, y)) {
                        if (piece.heart) drawHeart(Offset(x, y), radius, color) else drawCircle(color, radius / 2.2f, Offset(x, y))
                    }
                }
            }
        }
    }
}

private fun randomPiece() = Piece(
    startX = Random.nextFloat(),
    drift = Random.nextFloat() * 0.3f - 0.15f,
    delay = Random.nextFloat() * 0.35f,
    size = Random.nextFloat(),
    spin = Random.nextFloat() * 360f - 180f,
    colorIndex = Random.nextInt(4),
    heart = Random.nextFloat() < 0.6f,
)

internal fun DrawScope.drawHeart(center: Offset, radius: Float, color: Color) {
    val path = Path().apply {
        val w = radius
        moveTo(center.x, center.y + w * 0.9f)
        cubicTo(center.x - w * 1.6f, center.y - w * 0.1f, center.x - w * 0.7f, center.y - w * 1.2f, center.x, center.y - w * 0.4f)
        cubicTo(center.x + w * 0.7f, center.y - w * 1.2f, center.x + w * 1.6f, center.y - w * 0.1f, center.x, center.y + w * 0.9f)
        close()
    }
    drawPath(path, color)
}
