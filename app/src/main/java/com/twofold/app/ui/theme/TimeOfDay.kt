package com.twofold.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.twofold.app.domain.model.Greeting

/**
 * The two colours of the soft wash behind the Home greeting: peach and gold in the morning, blush in the afternoon,
 * lavender and rose at dusk. Kept pale (light) or deep (dark) so the heading and text on top stay readable.
 */
fun timeOfDayWash(greeting: Greeting, dark: Boolean): Pair<Color, Color> = if (dark) {
    when (greeting) {
        Greeting.MORNING -> Color(0xFF4A3322) to Color(0xFF5A2A3C)
        Greeting.AFTERNOON -> Color(0xFF53263A) to Color(0xFF3F2A44)
        Greeting.EVENING -> Color(0xFF2E2150) to Color(0xFF4A2040)
    }
} else {
    when (greeting) {
        Greeting.MORNING -> Color(0xFFFFE9C9) to Color(0xFFFFD9E2)
        Greeting.AFTERNOON -> Color(0xFFFFDDE6) to Color(0xFFFFEFD2)
        Greeting.EVENING -> Color(0xFFF0E2FA) to Color(0xFFFFDAE4)
    }
}

@Composable
fun timeOfDayBrush(greeting: Greeting): Brush {
    val (start, end) = timeOfDayWash(greeting, isSystemInDarkTheme())
    return Brush.linearGradient(listOf(start, end))
}
