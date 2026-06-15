package com.example.llmchat.ui.theme

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// Minimalist palette: muted indigo accent, soft tonal surfaces, no harsh contrast.
private val LightColors = lightColorScheme(
    primary = Color(0xFF4F5BD5),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE3E5FF),   // user bubble (soft)
    onPrimaryContainer = Color(0xFF181A40),
    secondary = Color(0xFF5C616E),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE3E5FF),   // selected chip / drawer item
    onSecondaryContainer = Color(0xFF181A40),
    background = Color(0xFFF7F7FA),
    onBackground = Color(0xFF1A1B1E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1A1B1E),
    surfaceVariant = Color(0xFFEDEEF3),       // assistant bubble (soft)
    onSurfaceVariant = Color(0xFF45474E),
    outline = Color(0xFFD6D8DF),
    outlineVariant = Color(0xFFE6E7EC),
    error = Color(0xFFB3261E),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB4BBFF),
    onPrimary = Color(0xFF1B1E45),
    primaryContainer = Color(0xFF333764),     // user bubble (soft)
    onPrimaryContainer = Color(0xFFE2E3FF),
    secondary = Color(0xFFAFB3BF),
    onSecondary = Color(0xFF2A2D33),
    secondaryContainer = Color(0xFF333764),    // selected chip / drawer item
    onSecondaryContainer = Color(0xFFE2E3FF),
    background = Color(0xFF111316),
    onBackground = Color(0xFFE4E2E6),
    surface = Color(0xFF181A1D),
    onSurface = Color(0xFFE4E2E6),
    surfaceVariant = Color(0xFF26282D),        // assistant bubble (soft)
    onSurfaceVariant = Color(0xFFC5C6CE),
    outline = Color(0xFF3A3D43),
    outlineVariant = Color(0xFF2A2C31),
    error = Color(0xFFF2B8B5),
)

/**
 * App theme driven purely by an explicit user choice ([darkTheme]) — the system
 * dark-mode setting is intentionally ignored. Key colors are animated so the whole
 * UI cross-fades smoothly when the user flips the toggle.
 */
@Composable
fun LLMchatTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    val target = if (darkTheme) DarkColors else LightColors

    // Keep the system status/navigation bar icons legible against the app
    // background: dark icons in light mode, light icons in dark mode. Reacts to
    // every theme toggle since `darkTheme` is read inside the SideEffect.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = animatedColorScheme(target),
        typography = Typography(),
        content = content,
    )
}

@Composable
private fun animatedColorScheme(target: ColorScheme): ColorScheme {
    val spec = tween<Color>(durationMillis = 350)

    @Composable
    fun anim(color: Color): Color =
        animateColorAsState(targetValue = color, animationSpec = spec, label = "themeColor").value

    return target.copy(
        primary = anim(target.primary),
        onPrimary = anim(target.onPrimary),
        primaryContainer = anim(target.primaryContainer),
        onPrimaryContainer = anim(target.onPrimaryContainer),
        secondary = anim(target.secondary),
        secondaryContainer = anim(target.secondaryContainer),
        onSecondaryContainer = anim(target.onSecondaryContainer),
        background = anim(target.background),
        onBackground = anim(target.onBackground),
        surface = anim(target.surface),
        onSurface = anim(target.onSurface),
        surfaceVariant = anim(target.surfaceVariant),
        onSurfaceVariant = anim(target.onSurfaceVariant),
        outline = anim(target.outline),
        outlineVariant = anim(target.outlineVariant),
        error = anim(target.error),
    )
}
