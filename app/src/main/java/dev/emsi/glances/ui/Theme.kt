package dev.emsi.glances.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle

@Immutable
data class StatusColors(val ok: Color, val warning: Color)

object StatusPalette {
    val okLight = Color(0xFF1B7A35)
    val okDark = Color(0xFF7BD88F)
    val warningLight = Color(0xFF995700)
    val warningDark = Color(0xFFF2B65A)
}

private val LightStatus = StatusColors(ok = StatusPalette.okLight, warning = StatusPalette.warningLight)
private val DarkStatus = StatusColors(ok = StatusPalette.okDark, warning = StatusPalette.warningDark)

val LocalStatusColors = staticCompositionLocalOf { LightStatus }

fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

@Composable
fun GlancesTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val colors = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    CompositionLocalProvider(LocalStatusColors provides if (dark) DarkStatus else LightStatus) {
        MaterialTheme(colorScheme = colors, content = content)
    }
}
