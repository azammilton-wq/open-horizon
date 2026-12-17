package dev.horizon.mobile.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

// Horizon's purple (crates/horizon-theme) for devices without Material You (Android 11 and older).
private val HorizonDark = darkColorScheme(
    primary = Color(0xFFC4B8FF),
    onPrimary = Color(0xFF2A1A78),
    primaryContainer = Color(0xFF41309A),
    onPrimaryContainer = Color(0xFFE5DEFF),
    secondary = Color(0xFFF0A98A),
    onSecondary = Color(0xFF4E2412),
    background = Color(0xFF0A0820),
    onBackground = Color(0xFFE6E1F5),
    surface = Color(0xFF0A0820),
    onSurface = Color(0xFFE6E1F5),
    surfaceVariant = Color(0xFF2A2547),
    onSurfaceVariant = Color(0xFFCAC3E3),
    surfaceContainerLow = Color(0xFF12102C),
    surfaceContainer = Color(0xFF181536),
    surfaceContainerHigh = Color(0xFF221E42),
    outlineVariant = Color(0xFF3B3560),
)

private val HorizonLight = lightColorScheme(
    primary = Color(0xFF5A45C8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE5DEFF),
    onPrimaryContainer = Color(0xFF1D0E6B),
    secondary = Color(0xFF9A4A2B),
)

@Composable
fun HorizonTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> HorizonDark
        else -> HorizonLight
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
