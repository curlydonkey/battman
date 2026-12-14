package com.example.batterymonitor.ui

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

/** Fixed hues for charge/drain so they read the same whatever the wallpaper colours are. */
val ChargeColor = Color(0xFF2E9E6B)
val DrainColor = Color(0xFFE0703C)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1B6B50),
    secondary = Color(0xFF4C6358),
    tertiary = Color(0xFF3D6373),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7FD8B0),
    secondary = Color(0xFFB3CCBE),
    tertiary = Color(0xFFA5CCDF),
)

@Composable
fun BatteryTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val colors = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        dark -> DarkColors
        else -> LightColors
    }
    MaterialTheme(colorScheme = colors, content = content)
}
