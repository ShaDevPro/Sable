package app.sable.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.sable.R

private val Ink = Color(0xFF141414)
private val Paper = Color(0xFFF6F5F2)
private val White = Color(0xFFFFFFFF)
private val Mist = Color(0xFFE7E4DE)
private val Ash = Color(0xFF5E5A54)
private val Line = Color(0xFFD9D6D0)
private val Danger = Color(0xFF8E3B3B)
private val SentBubbleLight = Color(0xFFD5CFC4)
private val ReceivedBubbleLight = Color(0xFFECEAE6)
private val SentBubbleDark = Color(0xFF54504B)
private val ReceivedBubbleDark = Color(0xFF252525)

val SableColors = lightColorScheme(
    primary = Ink,
    onPrimary = White,
    secondary = Color(0xFF2C2B29),
    onSecondary = White,
    tertiary = Ash,
    onTertiary = White,
    background = Paper,
    onBackground = Ink,
    surface = White,
    onSurface = Ink,
    surfaceVariant = Mist,
    onSurfaceVariant = Ash,
    outline = Line,
    outlineVariant = Line,
    error = Danger,
    onError = White,
    primaryContainer = Ink,
    onPrimaryContainer = White,
    secondaryContainer = Mist,
    onSecondaryContainer = Ink,
)

val SableDarkColors = darkColorScheme(
    primary = Color(0xFFEDEDED),
    onPrimary = Color(0xFF1A1A1A),
    secondary = Color(0xFFD5D2CD),
    onSecondary = Color(0xFF1A1A1A),
    tertiary = Color(0xFFB0ACA6),
    onTertiary = Color(0xFF1A1A1A),
    background = Color(0xFF121212),
    onBackground = Color(0xFFEDEDED),
    surface = Color(0xFF1C1C1C),
    onSurface = Color(0xFFEDEDED),
    surfaceVariant = Color(0xFF2A2A2A),
    onSurfaceVariant = Color(0xFFB0ACA6),
    outline = Color(0xFF3A3A3A),
    outlineVariant = Color(0xFF3A3A3A),
    error = Color(0xFFE08080),
    onError = Color(0xFF1A1A1A),
    primaryContainer = Color(0xFFEDEDED),
    onPrimaryContainer = Color(0xFF1A1A1A),
    secondaryContainer = Color(0xFF2A2A2A),
    onSecondaryContainer = Color(0xFFEDEDED),
)

/** Bulle des messages envoyés, adaptée au thème courant. */
val SentMessageBubble: Color
    @Composable get() = if (isSystemInDarkTheme()) SentBubbleDark else SentBubbleLight

/** Bulle des messages reçus, adaptée au thème courant. */
val ReceivedMessageBubble: Color
    @Composable get() = if (isSystemInDarkTheme()) ReceivedBubbleDark else ReceivedBubbleLight

/** Texte des messages envoyés, contrasté selon la luminosité de la bulle dans chaque thème. */
val SentMessageText: Color
    @Composable get() = if (isSystemInDarkTheme()) White else Ink

val InterFamily = FontFamily(
    Font(R.font.jakarta_regular, FontWeight.Normal),
    Font(R.font.jakarta_medium, FontWeight.Medium),
    Font(R.font.jakarta_semibold, FontWeight.SemiBold),
    Font(R.font.jakarta_bold, FontWeight.Bold),
)

val ArabicFamily = FontFamily(
    Font(R.font.readex_regular, FontWeight.Normal),
    Font(R.font.readex_medium, FontWeight.Medium),
    Font(R.font.readex_semibold, FontWeight.SemiBold),
    Font(R.font.readex_bold, FontWeight.Bold),
)

fun fontFor(text: String, arabicLocale: Boolean): FontFamily {
    val arabic = arabicLocale || text.any { it in '\u0600'..'\u06FF' }
    return if (arabic) ArabicFamily else InterFamily
}

@Composable
fun sableTypography(arabicLocale: Boolean): Typography {
    val family = if (arabicLocale) ArabicFamily else InterFamily
    return Typography(
        displaySmall = TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 36.sp, letterSpacing = (-0.8).sp),
        headlineMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, letterSpacing = (-0.4).sp),
        titleLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.SemiBold, fontSize = 22.sp),
        titleMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Medium, fontSize = 16.sp),
        bodyLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 22.sp),
        bodyMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
        labelLarge = TextStyle(fontFamily = family, fontWeight = FontWeight.Medium, fontSize = 14.sp),
        labelMedium = TextStyle(fontFamily = family, fontWeight = FontWeight.Medium, fontSize = 12.sp, fontFeatureSettings = "tnum"),
        labelSmall = TextStyle(fontFamily = family, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.4.sp, fontFeatureSettings = "tnum"),
    )
}

@Composable
fun SableTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val arabic = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    MaterialTheme(
        colorScheme = if (darkTheme) SableDarkColors else SableColors,
        typography = sableTypography(arabic),
        content = content,
    )
}
