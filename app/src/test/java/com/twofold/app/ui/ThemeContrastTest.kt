package com.twofold.app.ui

import androidx.compose.ui.graphics.Color
import com.twofold.app.domain.model.Greeting
import com.twofold.app.ui.theme.DarkBackground
import com.twofold.app.ui.theme.DarkOnBackground
import com.twofold.app.ui.theme.DarkOnPrimary
import com.twofold.app.ui.theme.DarkOnPrimaryContainer
import com.twofold.app.ui.theme.DarkOnSecondaryContainer
import com.twofold.app.ui.theme.DarkOnSurfaceVariant
import com.twofold.app.ui.theme.DarkOnTertiaryContainer
import com.twofold.app.ui.theme.DarkPrimary
import com.twofold.app.ui.theme.DarkPrimaryContainer
import com.twofold.app.ui.theme.DarkSecondary
import com.twofold.app.ui.theme.DarkSecondaryContainer
import com.twofold.app.ui.theme.DarkSurfaceContainerHigh
import com.twofold.app.ui.theme.DarkTertiaryContainer
import com.twofold.app.ui.theme.LightBackground
import com.twofold.app.ui.theme.LightOnBackground
import com.twofold.app.ui.theme.LightOnPrimary
import com.twofold.app.ui.theme.LightOnPrimaryContainer
import com.twofold.app.ui.theme.LightOnSecondaryContainer
import com.twofold.app.ui.theme.LightOnSurfaceVariant
import com.twofold.app.ui.theme.LightOnTertiaryContainer
import com.twofold.app.ui.theme.LightPrimary
import com.twofold.app.ui.theme.LightPrimaryContainer
import com.twofold.app.ui.theme.LightSecondary
import com.twofold.app.ui.theme.LightSecondaryContainer
import com.twofold.app.ui.theme.LightSurfaceContainerHigh
import com.twofold.app.ui.theme.LightTertiaryContainer
import com.twofold.app.ui.theme.timeOfDayWash
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/** The romantic palette must stay readable: text pairs need the WCAG AA ratio of 4.5 (large headings 3.0 or more). */
class ThemeContrastTest {
    private fun channel(value: Float): Double {
        val v = value.toDouble()
        return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(c: Color): Double = 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)

    private fun ratio(a: Color, b: Color): Double {
        val l1 = luminance(a)
        val l2 = luminance(b)
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    private fun assertReadable(name: String, text: Color, background: Color, min: Double = 4.5) {
        val r = ratio(text, background)
        assertTrue("$name has contrast $r, needs $min", r >= min)
    }

    @Test
    fun lightSchemeTextIsReadable() {
        assertReadable("on primary", LightOnPrimary, LightPrimary)
        assertReadable("on primary container", LightOnPrimaryContainer, LightPrimaryContainer)
        assertReadable("on secondary container", LightOnSecondaryContainer, LightSecondaryContainer)
        assertReadable("on tertiary container", LightOnTertiaryContainer, LightTertiaryContainer)
        assertReadable("body text", LightOnBackground, LightBackground)
        assertReadable("secondary text on cards", LightOnSurfaceVariant, LightSurfaceContainerHigh)
        assertReadable("rose headings", LightPrimary, LightBackground)
        assertReadable("gold labels", LightSecondary, LightBackground)
    }

    @Test
    fun darkSchemeTextIsReadable() {
        assertReadable("on primary", DarkOnPrimary, DarkPrimary)
        assertReadable("on primary container", DarkOnPrimaryContainer, DarkPrimaryContainer)
        assertReadable("on secondary container", DarkOnSecondaryContainer, DarkSecondaryContainer)
        assertReadable("on tertiary container", DarkOnTertiaryContainer, DarkTertiaryContainer)
        assertReadable("body text", DarkOnBackground, DarkBackground)
        assertReadable("secondary text on cards", DarkOnSurfaceVariant, DarkSurfaceContainerHigh)
        assertReadable("rose headings", DarkPrimary, DarkBackground)
        assertReadable("gold labels", DarkSecondary, DarkBackground)
    }

    @Test
    fun theHeadingStaysReadableOnEveryTimeOfDayWash() {
        for (greeting in Greeting.entries) {
            val (lightA, lightB) = timeOfDayWash(greeting, dark = false)
            val (darkA, darkB) = timeOfDayWash(greeting, dark = true)
            assertReadable("light heading on $greeting", LightPrimary, lightA, 4.5)
            assertReadable("light heading on $greeting", LightPrimary, lightB, 4.5)
            assertReadable("light body on $greeting", LightOnBackground, lightA)
            assertReadable("dark heading on $greeting", DarkPrimary, darkA, 4.5)
            assertReadable("dark heading on $greeting", DarkPrimary, darkB, 4.5)
            assertReadable("dark body on $greeting", DarkOnBackground, darkB)
        }
    }

    @Test
    fun eachTimeOfDayHasItsOwnWash() {
        val light = Greeting.entries.map { timeOfDayWash(it, dark = false) }
        val dark = Greeting.entries.map { timeOfDayWash(it, dark = true) }
        assertTrue(light.toSet().size == Greeting.entries.size)
        assertTrue(dark.toSet().size == Greeting.entries.size)
        assertNotEquals(light, dark)
    }
}
