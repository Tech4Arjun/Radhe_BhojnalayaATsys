package com.tech4arjun.messattendance

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

class Palette(
    val key: String, val label: String,
    val lPrimary: Long, val lContainer: Long, val lOnContainer: Long,
    val dPrimary: Long, val dOnPrimary: Long, val dContainer: Long, val dOnContainer: Long
)

val palettes = listOf(
    Palette("PURPLE", "Purple", 0xFF6650A4, 0xFFEADDFF, 0xFF21005D, 0xFFD0BCFF, 0xFF381E72, 0xFF4F378B, 0xFFEADDFF),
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
            secondaryContainer = Color(p.dContainer), onSecondaryContainer = Color(p.dOnContainer)
        )
    } else {
        lightColorScheme(
            primary = Color(p.lPrimary), onPrimary = Color.White,
            primaryContainer = Color(p.lContainer), onPrimaryContainer = Color(p.lOnContainer),
            secondary = Color(p.lPrimary),
            secondaryContainer = Color(p.lContainer), onSecondaryContainer = Color(p.lOnContainer)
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
    MaterialTheme(colorScheme = colorSchemeFor(ThemeState.palette, dark), content = content)
}
