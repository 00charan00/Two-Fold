package com.twofold.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.twofold.app.R

/**
 * Shows the one-colour launcher icon the way Android's themed icons draw it: a single tint on a round plate. Open this
 * file in Android Studio's preview to check the drawing after changing `ic_launcher_monochrome.xml`.
 */
@Preview(name = "Themed icon (light)", showBackground = true, backgroundColor = 0xFFFFFFFF)
@Composable
fun ThemedLauncherIconLightPreview() {
    Box(modifier = Modifier.size(160.dp).background(Color(0xFFE8DEF8), CircleShape), contentAlignment = Alignment.Center) {
        Icon(
            painter = painterResource(R.drawable.ic_launcher_monochrome),
            contentDescription = null,
            tint = Color(0xFF4A2B6B),
            modifier = Modifier.size(160.dp),
        )
    }
}

@Preview(name = "Themed icon (dark)", showBackground = true, backgroundColor = 0xFF000000)
@Composable
fun ThemedLauncherIconDarkPreview() {
    Box(modifier = Modifier.size(160.dp).background(Color(0xFF4A4458), CircleShape), contentAlignment = Alignment.Center) {
        Icon(
            painter = painterResource(R.drawable.ic_launcher_monochrome),
            contentDescription = null,
            tint = Color(0xFFEADDFF),
            modifier = Modifier.size(160.dp),
        )
    }
}
