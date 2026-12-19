package cc.huhm.yotaipei.ui

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import cc.huhm.yotaipei.Lang
import cc.huhm.yotaipei.LocalLang
import cc.huhm.yotaipei.appFontFamily

// 方向：台北雨後的街——騎樓磁磚的灰、招牌的朱紅、捷運路線色。介面保持安靜，顏色留給路線與天氣。
@Immutable
data class YoColors(
    val bg: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val line: Color,
    val text: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentText: Color,
    val accentSoft: Color,
    val primaryButton: Color,
    val primaryButtonText: Color,
    val good: Color,
    val warn: Color,
    val bad: Color,
    val scrim: Color,
    val dark: Boolean,
)

val LightColors = YoColors(
    bg = Color(0xFFF7F5F2),
    surface = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFEFECE7),
    line = Color(0x141C1917),
    text = Color(0xFF1C1917),
    textSecondary = Color(0xFF57534E),
    textMuted = Color(0xFF8A847D),
    accent = Color(0xFFB93815),
    accentText = Color(0xFFFFFFFF),
    accentSoft = Color(0xFFF7E6DF),
    primaryButton = Color(0xFFB93815),
    primaryButtonText = Color(0xFFFFFFFF),
    good = Color(0xFF2F7D4F),
    warn = Color(0xFFA16207),
    bad = Color(0xFFB42318),
    scrim = Color(0x66000000),
    dark = false,
)

val DarkColors = YoColors(
    bg = Color(0xFF141312),
    surface = Color(0xFF1C1B19),
    surfaceAlt = Color(0xFF262421),
    line = Color(0x1AF5F3EF),
    text = Color(0xFFF2EFEA),
    textSecondary = Color(0xFFB9B2A9),
    textMuted = Color(0xFF8A847D),
    accent = Color(0xFFF08A5D),
    accentText = Color(0xFF1C1917),
    accentSoft = Color(0xFF3A2620),
    primaryButton = Color(0xFFF2EFEA),
    primaryButtonText = Color(0xFF1C1917),
    good = Color(0xFF6CC08B),
    warn = Color(0xFFE0B252),
    bad = Color(0xFFF2836B),
    scrim = Color(0x99000000),
    dark = true,
)

/** 捷運路線色（簽名細節：路線色條） */
object LineColors {
    fun of(id: String?): Color = when (id) {
        "BR" -> Color(0xFFB5822F)
        "R" -> Color(0xFFD8262F)
        "G" -> Color(0xFF12895A)
        "O" -> Color(0xFFF5A623)
        "BL" -> Color(0xFF1F6FC2)
        "Y" -> Color(0xFFE8C516)
        else -> Color(0xFF8A847D)
    }
}

@Immutable
data class YoType(
    val display: TextStyle,
    val title: TextStyle,
    val heading: TextStyle,
    val body: TextStyle,
    val bodyStrong: TextStyle,
    val small: TextStyle,
    val label: TextStyle,
    val number: TextStyle,
)

fun buildType(family: FontFamily) = YoType(
    display = TextStyle(fontFamily = family, fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.Medium),
    title = TextStyle(fontFamily = family, fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium),
    heading = TextStyle(fontFamily = family, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
    body = TextStyle(fontFamily = family, fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal),
    bodyStrong = TextStyle(fontFamily = family, fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
    small = TextStyle(fontFamily = family, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal),
    label = TextStyle(fontFamily = family, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    number = TextStyle(fontFamily = family, fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.Medium),
)

val LocalYoColors = staticCompositionLocalOf { LightColors }
val LocalYoType = staticCompositionLocalOf { buildType(FontFamily.Default) }

object Yo {
    val colors: YoColors
        @Composable @ReadOnlyComposable get() = LocalYoColors.current
    val type: YoType
        @Composable @ReadOnlyComposable get() = LocalYoType.current
}

@Composable
fun YoTheme(dark: Boolean, lang: Lang, content: @Composable () -> Unit) {
    val colors = if (dark) DarkColors else LightColors
    val type = buildType(appFontFamily())
    val scheme = if (dark) {
        darkColorScheme(primary = colors.accent, background = colors.bg, surface = colors.surface, onSurface = colors.text, onBackground = colors.text)
    } else {
        lightColorScheme(primary = colors.accent, background = colors.bg, surface = colors.surface, onSurface = colors.text, onBackground = colors.text)
    }
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(
            LocalYoColors provides colors,
            LocalYoType provides type,
            LocalLang provides lang,
            LocalTextStyle provides type.body,
            LocalContentColor provides colors.text,
        ) { content() }
    }
}
