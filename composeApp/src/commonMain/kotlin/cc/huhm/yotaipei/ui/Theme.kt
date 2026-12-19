package cc.huhm.yotaipei

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import cc.huhm.yotaipei.res.Res
import cc.huhm.yotaipei.res.cubic_11
import cc.huhm.yotaipei.res.press_start_2p
import cc.huhm.yotaipei.res.vt323
import org.jetbrains.compose.resources.Font

// ======================================================================
//  16-bit 像素風色票（全部為純色，嚴禁藍紫漸層 / 霓虹粉紫 / 玻璃擬態）
// ======================================================================
@Immutable
data class YoColors(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceAlt: Color,
    val border: Color,
    val shadow: Color,
    val text: Color,
    val textMuted: Color,
    val onAccent: Color,
    val primary: Color,
    val accent: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val skyTop: Color,
    val skyMid: Color,
    val skyLow: Color,
    val dither: Color,
    val water: Color,
    val mapGreen: Color,
    val mapGold: Color,
    val mapBrick: Color,
    val mapSky: Color,
    val scrim: Color,
)

/** 日間：台北晴空 */
val DayColors = YoColors(
    isDark = false,
    bg = Color(0xFFF7F3E8),
    surface = Color(0xFFFFFCF3),
    surfaceAlt = Color(0xFFEDE4CF),
    border = Color(0xFF22201E),
    shadow = Color(0xFF22201E),
    text = Color(0xFF22201E),
    textMuted = Color(0xFF6E6457),
    onAccent = Color(0xFFFFFCF3),
    primary = Color(0xFF2E75B6),
    accent = Color(0xFFC85A32),
    success = Color(0xFF3E8E5A),
    warning = Color(0xFFE8A817),
    danger = Color(0xFFB8381F),
    skyTop = Color(0xFF2E75B6),
    skyMid = Color(0xFF5B95C9),
    skyLow = Color(0xFF9CC0DD),
    dither = Color(0xFFE6DCC5),
    water = Color(0xFF8DB8DE),
    mapGreen = Color(0xFF3E8E5A),
    mapGold = Color(0xFFE8A817),
    mapBrick = Color(0xFFC85A32),
    mapSky = Color(0xFF2E75B6),
    scrim = Color(0xAA22201E),
)

/** 夜間：台北夜市燈火（禁止藍底配紫色） */
val NightColors = YoColors(
    isDark = true,
    bg = Color(0xFF181816),
    surface = Color(0xFF262522),
    surfaceAlt = Color(0xFF383631),
    border = Color(0xFF0C0B0A),
    shadow = Color(0xFF000000),
    text = Color(0xFFF3E7D0),
    textMuted = Color(0xFFB5A890),
    onAccent = Color(0xFF181816),
    primary = Color(0xFFF08A24),
    accent = Color(0xFFD94136),
    success = Color(0xFF4CC488),
    warning = Color(0xFFF08A24),
    danger = Color(0xFFD94136),
    skyTop = Color(0xFF181816),
    skyMid = Color(0xFF262522),
    skyLow = Color(0xFF383631),
    dither = Color(0xFF22211E),
    water = Color(0xFF2F3A33),
    mapGreen = Color(0xFF4CC488),
    mapGold = Color(0xFFF08A24),
    mapBrick = Color(0xFFD94136),
    mapSky = Color(0xFF6B6356),
    scrim = Color(0xCC000000),
)

/** 台北捷運路線色（復古 16-bit 飽和色） */
object MetroColors {
    val Brown = Color(0xFFB5822F)
    val Red = Color(0xFFD8262F)
    val Green = Color(0xFF12895A)
    val Orange = Color(0xFFF5A623)
    val Blue = Color(0xFF1F6FC2)
    val Yellow = Color(0xFFE8C516)

    fun forLine(id: String): Color = when (id.uppercase()) {
        "BR" -> Brown
        "R" -> Red
        "G" -> Green
        "O" -> Orange
        "BL" -> Blue
        "Y" -> Yellow
        else -> Color(0xFF8E877A)
    }
}

fun parseHexColor(hex: String, fallback: Color = Color(0xFF8E877A)): Color {
    val h = hex.removePrefix("#")
    val v = h.toLongOrNull(16) ?: return fallback
    return when (h.length) {
        6 -> Color(0xFF000000 or v)
        8 -> Color(v)
        else -> fallback
    }
}

@Immutable
class YoType(
    val pixel: FontFamily,
    val press: FontFamily,
    val terminal: FontFamily,
    val body: TextStyle,
    val bodySmall: TextStyle,
    val label: TextStyle,
    val title: TextStyle,
    val headline: TextStyle,
    val display: TextStyle,
    val displaySmall: TextStyle,
    val displayLarge: TextStyle,
    val mono: TextStyle,
    val monoLarge: TextStyle,
)

private fun buildType(pixel: FontFamily, press: FontFamily, terminal: FontFamily) = YoType(
    pixel = pixel,
    press = press,
    terminal = terminal,
    body = TextStyle(fontFamily = pixel, fontSize = 15.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = pixel, fontSize = 13.sp, lineHeight = 19.sp),
    label = TextStyle(fontFamily = pixel, fontSize = 12.sp, lineHeight = 16.sp),
    title = TextStyle(fontFamily = pixel, fontSize = 18.sp, lineHeight = 25.sp),
    headline = TextStyle(fontFamily = pixel, fontSize = 22.sp, lineHeight = 30.sp),
    display = TextStyle(fontFamily = press, fontSize = 13.sp, lineHeight = 18.sp),
    displaySmall = TextStyle(fontFamily = press, fontSize = 9.sp, lineHeight = 13.sp),
    displayLarge = TextStyle(fontFamily = press, fontSize = 22.sp, lineHeight = 28.sp),
    mono = TextStyle(fontFamily = terminal, fontSize = 20.sp, lineHeight = 22.sp),
    monoLarge = TextStyle(fontFamily = terminal, fontSize = 34.sp, lineHeight = 36.sp),
)

val LocalYoColors = staticCompositionLocalOf { DayColors }
val LocalYoType = staticCompositionLocalOf<YoType> { error("YoTheme 未初始化") }

object Yo {
    val colors: YoColors
        @Composable @ReadOnlyComposable get() = LocalYoColors.current
    val type: YoType
        @Composable @ReadOnlyComposable get() = LocalYoType.current
    val s: Strings
        @Composable @ReadOnlyComposable get() = LocalStrings.current
    val lang: Lang
        @Composable @ReadOnlyComposable get() = LocalLang.current
}

@Composable
fun YoTheme(dark: Boolean, lang: Lang, content: @Composable () -> Unit) {
    val colors = if (dark) NightColors else DayColors
    // 中文點陣字：俐方體 11 號（Cubic 11）；英數：Press Start 2P / VT323
    val pixel = FontFamily(Font(Res.font.cubic_11))
    val press = FontFamily(Font(Res.font.press_start_2p))
    val terminal = FontFamily(Font(Res.font.vt323))
    val type = remember(pixel, press, terminal) { buildType(pixel, press, terminal) }
    val scheme = if (dark) {
        darkColorScheme(primary = colors.primary, secondary = colors.accent, background = colors.bg, surface = colors.surface, onPrimary = colors.onAccent, onBackground = colors.text, onSurface = colors.text)
    } else {
        lightColorScheme(primary = colors.primary, secondary = colors.accent, background = colors.bg, surface = colors.surface, onPrimary = colors.onAccent, onBackground = colors.text, onSurface = colors.text)
    }
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(
            LocalYoColors provides colors,
            LocalYoType provides type,
            LocalLang provides lang,
            LocalStrings provides stringsFor(lang),
            LocalTextStyle provides type.body,
            LocalContentColor provides colors.text,
        ) {
            content()
        }
    }
}
