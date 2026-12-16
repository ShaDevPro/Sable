package com.dualphone.app.core.designsystem

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.dualphone.app.R
import com.dualphone.app.core.common.ThemeMode
import com.dualphone.app.core.common.resolveDarkTheme

val Ink = Color(0xFF111111)
val Paper = Color(0xFFFFFFFF)
val Deep = Color(0xFF080808)
val Graphite = Color(0xFF141414)
val Ash = Color(0xFF222222)
val Mist = Color(0xFFC9C9C9)
val Stone = Color(0xFF4A4A4A)
val Line = Color(0xFFE6E6E6)
val Cloud = Color(0xFFF4F4F4)
val AttentionRed = Color(0xFFB3261E)

private val DarkScheme = darkColorScheme(
    primary = Paper,
    onPrimary = Deep,
    primaryContainer = Ash,
    onPrimaryContainer = Paper,
    secondary = Mist,
    onSecondary = Deep,
    secondaryContainer = Graphite,
    onSecondaryContainer = Paper,
    tertiary = Mist,
    onTertiary = Deep,
    background = Deep,
    onBackground = Paper,
    surface = Deep,
    onSurface = Paper,
    surfaceVariant = Graphite,
    onSurfaceVariant = Mist,
    surfaceContainerLowest = Deep,
    surfaceContainerLow = Color(0xFF101010),
    surfaceContainer = Graphite,
    surfaceContainerHigh = Color(0xFF1C1C1C),
    surfaceContainerHighest = Ash,
    outline = Color(0xFF3A3A3A),
    outlineVariant = Color(0xFF2A2A2A),
    error = Color(0xFFB3261E),
    onError = Paper,
    errorContainer = Ash,
    onErrorContainer = Paper,
    inverseSurface = Paper,
    inverseOnSurface = Ink,
)

private val LightScheme = lightColorScheme(
    primary = Ink,
    onPrimary = Paper,
    primaryContainer = Color(0xFFE8E8E8),
    onPrimaryContainer = Ink,
    secondary = Stone,
    onSecondary = Paper,
    secondaryContainer = Cloud,
    onSecondaryContainer = Ink,
    tertiary = Stone,
    onTertiary = Paper,
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Cloud,
    onSurfaceVariant = Stone,
    surfaceContainerLowest = Paper,
    surfaceContainerLow = Color(0xFFFAFAFA),
    surfaceContainer = Cloud,
    surfaceContainerHigh = Color(0xFFEFEFEF),
    surfaceContainerHighest = Color(0xFFE7E7E7),
    outline = Color(0xFFD0D0D0),
    outlineVariant = Line,
    error = Color(0xFFB3261E),
    onError = Paper,
    errorContainer = Color(0xFFF0F0F0),
    onErrorContainer = Ink,
    inverseSurface = Ink,
    inverseOnSurface = Paper,
)

private val PlusJakartaFamily = FontFamily(
    Font(R.font.jakarta_regular, FontWeight.Normal),
    Font(R.font.jakarta_medium, FontWeight.Medium),
    Font(R.font.jakarta_semibold, FontWeight.SemiBold),
    Font(R.font.jakarta_bold, FontWeight.Bold),
)

private val ReadexArabicFamily = FontFamily(
    Font(R.font.readex_regular, FontWeight.Normal),
    Font(R.font.readex_medium, FontWeight.Medium),
    Font(R.font.readex_semibold, FontWeight.SemiBold),
    Font(R.font.readex_bold, FontWeight.Bold),
)

private fun dualPhoneTypography(arabicLocale: Boolean): Typography {
    val family = if (arabicLocale) ReadexArabicFamily else PlusJakartaFamily
    return Typography(
        displayLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = 48.sp, letterSpacing = (-0.8).sp, fontFeatureSettings = "tnum"),
        headlineMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, letterSpacing = (-0.4).sp),
        titleLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 22.sp),
        titleMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Medium, fontSize = 16.sp, fontFeatureSettings = "tnum"),
        bodyLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = 16.sp),
        bodyMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = 14.sp, fontFeatureSettings = "tnum"),
        bodySmall = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = 12.sp, fontFeatureSettings = "tnum"),
        labelLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Medium, fontSize = 13.sp, letterSpacing = 0.4.sp, fontFeatureSettings = "tnum"),
        labelMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Medium, fontSize = 12.sp, fontFeatureSettings = "tnum"),
        labelSmall = TextStyle(fontFamily = family, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.6.sp, fontFeatureSettings = "tnum"),
    )
}

@Composable
fun DualPhoneTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = resolveDarkTheme(mode, isSystemInDarkTheme())
    val scheme = if (dark) DarkScheme else LightScheme
    val arabic = LocalLayoutDirection.current == LayoutDirection.Rtl
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context.findActivity() ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(activity.window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialTheme(colorScheme = scheme, typography = dualPhoneTypography(arabic), content = content)
}

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
