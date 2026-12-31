package com.twofold.app.ui.components

import androidx.annotation.StringRes
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density

/**
 * Helpers that keep the layout intact when the phone's text size is set very large (accessibility).
 * Found by testing at 200% text size: tab names broke in the middle of words, and the labels of
 * segmented buttons overflowed their boxes.
 */

/** The label of a segmented button: always one line, shortened with "…" instead of wrapping and breaking the button. */
@Composable
fun SegmentLabel(@StringRes label: Int) {
    Text(text = stringResource(label), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** The same for a label that is already a string. */
@Composable
fun SegmentLabel(label: String) {
    Text(text = label, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/**
 * Runs [content] with the text size capped at [max] times normal. Used for the bottom tab names, which have a fixed
 * small width (Material guidance caps these too); everything else still grows to the full size the person chose.
 */
@Composable
fun CappedFontScale(max: Float = 1.3f, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val capped = Density(density = density.density, fontScale = minOf(density.fontScale, max))
    CompositionLocalProvider(LocalDensity provides capped, content = content)
}
