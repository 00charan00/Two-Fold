package com.twofold.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * A medicine capsule lying at an angle: two rounded halves with a thin gap between them. The Material icon set has a pill
 * bottle but no capsule, so this one is drawn here. It is a plain single-colour shape, so it takes the person's colour like
 * every other calendar icon.
 */
val CapsuleIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Capsule",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        group(rotate = -45f, pivotX = 12f, pivotY = 12f) {
            // Left half
            path(fill = SolidColor(Color.Black)) {
                moveTo(6f, 8f)
                lineTo(11.25f, 8f)
                lineTo(11.25f, 16f)
                lineTo(6f, 16f)
                arcTo(4f, 4f, 0f, false, true, 6f, 8f)
                close()
            }
            // Right half
            path(fill = SolidColor(Color.Black)) {
                moveTo(12.75f, 8f)
                lineTo(18f, 8f)
                arcTo(4f, 4f, 0f, false, true, 18f, 16f)
                lineTo(12.75f, 16f)
                close()
            }
        }
    }.build()
}
