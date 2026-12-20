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
import cc.huhm.yotaipei.res.Res
import cc.huhm.yotaipei.res.cubic_11
import org.jetbrains.compose.resources.Font

// 方向：16-bit 掌機裡的台北——米白紙、炭黑描邊、硬邊陰影、招牌磚紅；夜間是夜市燈火。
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
    val ink: Color,
    val shadow: Color,
    val skyTop: Color,
    val skyMid: Color,
    val skyLow: Color,
)

val LightColors = YoColors(
    bg = Color(0xFFF7F3E8),
    surface = Color(0xFFFFFCF3),
    surfaceAlt = Color(0xFFEFE7D3),
    line = Color(0x3322201E),
    text = Color(0xFF22201E),
    textSecondary = Color(0xFF5A5148),
    textMuted = Color(0xFF8C8273),
    accent = Color(0xFFC85A32),
    accentText = Color(0xFFFFFCF3),
    accentSoft = Color(0xFFF6DCCF),
    primaryButton = Color(0xFFC85A32),
    primaryButtonText = Color(0xFFFFFCF3),
    good = Color(0xFF3E8E5A),
    warn = Color(0xFFB7791F),
    bad = Color(0xFFB83A2E),
    scrim = Color(0x8822201E),
    dark = false,
    ink = Color(0xFF22201E),
    shadow = Color(0xFF22201E),
    skyTop = Color(0xFF8FC6E8),
    skyMid = Color(0xFFB9DDF0),
    skyLow = Color(0xFFF4E3B5),
)

val DarkColors = YoColors(
    bg = Color(0xFF17140F),
    surface = Color(0xFF231F19),
    surfaceAlt = Color(0xFF2E2820),
    line = Color(0x40F3E7D0),
    text = Color(0xFFF3E7D0),
    textSecondary = Color(0xFFC8B89A),
    textMuted = Color(0xFF8F806A),
    accent = Color(0xFFF08A24),
    accentText = Color(0xFF17140F),
    accentSoft = Color(0xFF3A2A18),
    primaryButton = Color(0xFFF08A24),
    primaryButtonText = Color(0xFF17140F),
    good = Color(0xFF6CC08B),
    warn = Color(0xFFE8B84A),
    bad = Color(0xFFF2836B),
    scrim = Color(0xAA000000),
    dark = true,
    ink = Color(0xFF5C4E3C),
    shadow = Color(0xFF000000),
    skyTop = Color(0xFF10202E),
    skyMid = Color(0xFF1C2E3A),
    skyLow = Color(0xFF3A2E22),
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
    display = TextStyle(fontFamily = family, fontSize = 30.sp, lineHeight = 38.sp, fontWeight = FontWeight.Normal),
    title = TextStyle(fontFamily = family, fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Normal),
    heading = TextStyle(fontFamily = family, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal),
    body = TextStyle(fontFamily = family, fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal),
    bodyStrong = TextStyle(fontFamily = family, fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal),
    small = TextStyle(fontFamily = family, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal),
    label = TextStyle(fontFamily = family, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal),
    number = TextStyle(fontFamily = family, fontSize = 33.sp, lineHeight = 38.sp, fontWeight = FontWeight.Normal),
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
    val type = buildType(FontFamily(Font(Res.font.cubic_11, FontWeight.Normal)))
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
