package ru.osnova.academy.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import ru.osnova.academy.R

// Цвета из фирменного стиля сайта (public/assets/css/brand.css).
object Brand {
    val Ink = Color(0xFF0A0A0A)
    val Chalk = Color(0xFFF3F3F1)
    val Line = Color(0xFFE3E3E1)
    val Muted = Color(0xFF666660)
    val Red = Color(0xFFE9130E)
    val RedDeep = Color(0xFFB80D09)
    val OkBg = Color(0xFFE9F6EB)
    val OkText = Color(0xFF1F6B33)
    val WarnBg = Color(0xFFFBEEC7)
    val WarnText = Color(0xFF7A5A0A)
    val BadBg = Color(0xFFF6DCD8)
    val BadText = Color(0xFF96291C)
    val InfoBg = Color(0xFFDCE9F6)
    val InfoText = Color(0xFF1E4D7B)
}

val DisplayFont = FontFamily(Font(R.font.cc_ultimatum))

private val colors = lightColorScheme(
    primary = Brand.Red,
    onPrimary = Color.White,
    primaryContainer = Brand.BadBg,
    onPrimaryContainer = Brand.RedDeep,
    secondary = Brand.Ink,
    onSecondary = Color.White,
    secondaryContainer = Brand.Chalk,
    onSecondaryContainer = Brand.Ink,
    background = Color.White,
    onBackground = Brand.Ink,
    surface = Color.White,
    onSurface = Brand.Ink,
    surfaceVariant = Brand.Chalk,
    onSurfaceVariant = Brand.Muted,
    surfaceContainer = Brand.Chalk,
    outline = Brand.Line,
    outlineVariant = Brand.Line,
    error = Brand.RedDeep,
)

private val base = Typography()
private val typography = base.copy(
    headlineSmall = TextStyle(fontFamily = DisplayFont, fontSize = 22.sp, letterSpacing = 0.5.sp),
    titleLarge = TextStyle(fontFamily = DisplayFont, fontSize = 20.sp, letterSpacing = 0.5.sp),
)

@Composable
fun OsnovaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}
