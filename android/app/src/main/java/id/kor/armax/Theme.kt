package id.kor.armax

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import android.app.Activity
import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/** Pasangan warna (terang untuk mode gelap, pekat untuk mode terang dan kartu saldo). */
val Accents = listOf(
    Color(0xFFA78BFA) to Color(0xFF6D28D9),
    Color(0xFFA3E635) to Color(0xFF4D7C0F),
    Color(0xFFFB923C) to Color(0xFFC2410C),
    Color(0xFFF472B6) to Color(0xFFBE185D),
    Color(0xFF60A5FA) to Color(0xFF1D4ED8),
    Color(0xFF2DD4BF) to Color(0xFF0F766E),
    Color(0xFFF87171) to Color(0xFFB91C1C),
    Color(0xFFFACC15) to Color(0xFF854D0E),
)

object Look {
    var theme by mutableStateOf(1)
        private set
    var accent by mutableStateOf(2)
        private set

    var lang by mutableStateOf(0)
        private set
    var dynamic by mutableStateOf(false)
        private set
    var lite by mutableStateOf(false)
        private set

    fun setLite(c: Context, v: Boolean) {
        lite = v
        prefs(c).edit().putBoolean("lite", v).apply()
    }

    fun setLang(c: Context, v: Int) {
        lang = v
        prefs(c).edit().putInt("language", v).apply()
    }

    fun setDynamic(c: Context, v: Boolean) {
        dynamic = v
        prefs(c).edit().putBoolean("dynamic", v).apply()
    }

    fun load(c: Context) {
        lang = prefs(c).getInt("language", 0).coerceIn(Languages.indices)
        dynamic = prefs(c).getBoolean("dynamic", false)
        lite = prefs(c).getBoolean("lite", false)
        theme = prefs(c).getInt("theme", 1)
        accent = prefs(c).getInt("accent", 2).coerceIn(Accents.indices)
    }

    fun setTheme(c: Context, v: Int) {
        theme = v
        prefs(c).edit().putInt("theme", v).apply()
    }

    fun setAccent(c: Context, v: Int) {
        accent = v
        setDynamic(c, false)
        prefs(c).edit().putInt("accent", v).apply()
    }
}

val BigNumberStyle = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 30.sp)
val MidNumberStyle = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)

@Composable
fun ArmaxTheme(content: @Composable () -> Unit) {
    val dark = when (if (Look.lite) 1 else Look.theme) {
        1, 3 -> true
        2 -> false
        else -> isSystemInDarkTheme()
    }
    val pair = Accents[if (Look.lite) 2 else Look.accent]
    val base = if (dark) {
        darkColorScheme(
            primary = pair.first,
            primaryContainer = lerp(pair.second, Color.Black, 0.2f),
            onPrimaryContainer = Color.White,
            tertiaryContainer = lerp(pair.second, Color.Black, 0.55f),
            onTertiaryContainer = Color.White,
            onSecondaryContainer = Color.White,
            onPrimary = Color(0xFF111014),
            secondaryContainer = lerp(pair.second, Color.Black, 0.4f),
            secondary = Color(0xFF34D399),
            background = Color(0xFF09090B),
            onBackground = Color(0xFFF4F4F5),
            surface = Color(0xFF18181B),
            onSurface = Color(0xFFF4F4F5),
            surfaceVariant = Color(0xFF27272A),
            onSurfaceVariant = Color(0xFFA1A1AA),
            outline = Color(0xFF3F3F46),
            error = Color(0xFFFB7185),
        )
    } else {
        lightColorScheme(
            primary = pair.second,
            primaryContainer = lerp(pair.first, Color.White, 0.6f),
            onPrimaryContainer = Color(0xFF111014),
            tertiaryContainer = lerp(pair.first, Color.White, 0.8f),
            onTertiaryContainer = Color(0xFF111014),
            onSecondaryContainer = Color(0xFF111014),
            onPrimary = Color.White,
            secondaryContainer = lerp(pair.first, Color.White, 0.7f),
            secondary = Color(0xFF047857),
            background = Color(0xFFFAFAFA),
            onBackground = Color(0xFF18181B),
            surface = Color.White,
            onSurface = Color(0xFF18181B),
            surfaceVariant = Color(0xFFF0F0F2),
            onSurfaceVariant = Color(0xFF52525B),
            outline = Color(0xFFD4D4D8),
            error = Color(0xFFBE123C),
        )
    }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val you = if (Look.dynamic && !Look.lite && android.os.Build.VERSION.SDK_INT >= 31) {
        if (dark) androidx.compose.material3.dynamicDarkColorScheme(ctx) else androidx.compose.material3.dynamicLightColorScheme(ctx)
    } else base
    val colors = if (Look.theme == 3 && !Look.lite) you.copy(background = Color.Black, surface = Color(0xFF0D0D0F)) else you
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        window.statusBarColor = colors.background.toArgb()
        window.navigationBarColor = colors.surface.toArgb()
        val bars = WindowCompat.getInsetsController(window, view)
        bars.isAppearanceLightStatusBars = !dark
        bars.isAppearanceLightNavigationBars = !dark
    }
    val r = { n: Int -> androidx.compose.foundation.shape.RoundedCornerShape(n.dp) }
    MaterialTheme(colorScheme = fade(colors), shapes = androidx.compose.material3.Shapes(r(8), r(12), r(20), r(28), r(36)), content = content)
}

/** Pergantian tema/warna memudar, tidak meloncat. */
@Composable
private fun fade(s: ColorScheme): ColorScheme {
    @Composable
    fun a(c: Color) = animateColorAsState(c, tween(450), label = "theme").value
    return s.copy(
        primary = a(s.primary), onPrimary = a(s.onPrimary),
        primaryContainer = a(s.primaryContainer), onPrimaryContainer = a(s.onPrimaryContainer),
        tertiaryContainer = a(s.tertiaryContainer), onTertiaryContainer = a(s.onTertiaryContainer),
        background = a(s.background), onBackground = a(s.onBackground),
        surface = a(s.surface), onSurface = a(s.onSurface),
        surfaceVariant = a(s.surfaceVariant), onSurfaceVariant = a(s.onSurfaceVariant),
    )
}
