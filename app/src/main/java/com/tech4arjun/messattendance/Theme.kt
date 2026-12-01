package com.tech4arjun.messattendance

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

val AccentTeal = Color(0xFF5BA9A0)
val AccentYellow = Color(0xFFF4BE4B)
val AccentPink = Color(0xFFF2506E)

class Palette(
    val key: String, val label: String,
    val lPrimary: Long, val lContainer: Long, val lOnContainer: Long,
    val dPrimary: Long, val dOnPrimary: Long, val dContainer: Long, val dOnContainer: Long
)

val palettes = listOf(
    Palette("PURPLE", "Purple", 0xFF8E86D0, 0xFFE9E7FA, 0xFF2D2A5E, 0xFFB9B3EA, 0xFF2D2A5E, 0xFF4A4580, 0xFFE9E7FA),
    Palette("GREEN", "Green", 0xFF2E7D32, 0xFFC8E6C9, 0xFF00210B, 0xFF81C784, 0xFF00390F, 0xFF1B5E20, 0xFFC8E6C9),
    Palette("BLUE", "Blue", 0xFF1565C0, 0xFFD3E4FF, 0xFF001C3B, 0xFF90CAF9, 0xFF003063, 0xFF0D47A1, 0xFFD3E4FF),
    Palette("ORANGE", "Orange", 0xFFE65100, 0xFFFFDBC8, 0xFF380D00, 0xFFFFAB91, 0xFF5F1500, 0xFFBF360C, 0xFFFFDBC8),
    Palette("TEAL", "Teal", 0xFF00796B, 0xFFB2DFDB, 0xFF00201C, 0xFF80CBC4, 0xFF003731, 0xFF004D40, 0xFFB2DFDB),
    Palette("PINK", "Pink", 0xFFC2185B, 0xFFFFD9E3, 0xFF3E001D, 0xFFF48FB1, 0xFF5F0030, 0xFF880E4F, 0xFFFFD9E3)
)

object ThemeState {
    var mode by mutableStateOf("SYSTEM")      // SYSTEM, LIGHT, DARK
    var palette by mutableStateOf("PURPLE")

    fun load(ctx: Context) {
        val p = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
        mode = p.getString("mode", "SYSTEM") ?: "SYSTEM"
        palette = p.getString("palette", "PURPLE") ?: "PURPLE"
    }

    fun save(ctx: Context) {
        ctx.getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
            .putString("mode", mode).putString("palette", palette).apply()
    }
}

fun colorSchemeFor(key: String, dark: Boolean): ColorScheme {
    val p = palettes.firstOrNull { it.key == key } ?: palettes[0]
    return if (dark) {
        darkColorScheme(
            primary = Color(p.dPrimary), onPrimary = Color(p.dOnPrimary),
            primaryContainer = Color(p.dContainer), onPrimaryContainer = Color(p.dOnContainer),
            secondary = Color(p.dPrimary),
            secondaryContainer = Color(p.dContainer), onSecondaryContainer = Color(p.dOnContainer),
            background = Color(0xFF14141A), onBackground = Color(0xFFE8E8F2),
            surface = Color(0xFF1F1F28), onSurface = Color(0xFFE8E8F2),
            surfaceVariant = Color(0xFF2B2B36), onSurfaceVariant = Color(0xFFA9A9BE),
            surfaceContainer = Color(0xFF24242E), surfaceContainerHigh = Color(0xFF2A2A34),
            surfaceContainerHighest = Color(0xFF30303C),
            outline = Color(0xFF6B6B80), outlineVariant = Color(0xFF3A3A48)
        )
    } else {
        lightColorScheme(
            primary = Color(p.lPrimary), onPrimary = Color.White,
            primaryContainer = Color(p.lContainer), onPrimaryContainer = Color(p.lOnContainer),
            secondary = Color(p.lPrimary),
            secondaryContainer = Color(p.lContainer), onSecondaryContainer = Color(p.lOnContainer),
            background = Color(0xFFF6F6FA), onBackground = Color(0xFF2B2B3A),
            surface = Color.White, onSurface = Color(0xFF2B2B3A),
            surfaceVariant = Color(0xFFEFEFF7), onSurfaceVariant = Color(0xFF8A8AA3),
            surfaceContainer = Color.White, surfaceContainerHigh = Color.White,
            surfaceContainerHighest = Color(0xFFEFEFF7),
            outline = Color(0xFFB9B9CC), outlineVariant = Color(0xFFE2E2EE)
        )
    }
}

private fun Context.findActivity(): Activity? {
    var c: Context = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

private val appTypography = Typography(
    labelLarge = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
)

private val appShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp)
)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = when (ThemeState.mode) {
        "DARK" -> true
        "LIGHT" -> false
        else -> isSystemInDarkTheme()
    }
    val view = LocalView.current
    SideEffect {
        val window = view.context.findActivity()?.window
        if (window != null) {
            val ctrl = WindowCompat.getInsetsController(window, view)
            ctrl.isAppearanceLightStatusBars = !dark
            ctrl.isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialTheme(
        colorScheme = colorSchemeFor(ThemeState.palette, dark),
        typography = appTypography,
        shapes = appShapes,
        content = content
    )
}
