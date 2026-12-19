@file:OptIn(ExperimentalLayoutApi::class, ExperimentalResourceApi::class)

package cc.huhm.yotaipei

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap

// ======================================================================
//  Compose 像素元件：卡片、按鈕、晶片、輸入框、條碼、電量格…
// ======================================================================

/** 像素卡片（直角 + 階梯缺角 + 硬邊陰影） */
@Composable
fun PixelPanel(
    modifier: Modifier = Modifier,
    fill: Color = Yo.colors.surface,
    border: Color = Yo.colors.border,
    shadow: Color? = Yo.colors.shadow,
    borderWidth: Dp = 3.dp,
    shadowOffset: Dp = 4.dp,
    padding: PaddingValues = PaddingValues(12.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press = if (pressed && onClick != null) 2.dp else 0.dp
    val clickMod = if (onClick != null) Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick) else Modifier
    Box(
        modifier
            .padding(end = shadowOffset, bottom = shadowOffset)
            .offset(x = press, y = press)
            .pixelFrame(fill, border, shadow, borderWidth, (shadowOffset - press).coerceAtLeast(0.dp))
            .then(clickMod)
            .padding(borderWidth)
            .padding(padding),
    ) {
        CompositionLocalProvider(LocalContentColor provides if (fill.luminanceApprox() > 0.45f) DayColors.text else NightColors.text) {
            content()
        }
    }
}

/** 掌機風按鈕：點擊時整顆下沉 2.dp，陰影縮短 */
@Composable
fun PixelButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Yo.colors.primary,
    contentColor: Color = Yo.colors.onAccent,
    enabled: Boolean = true,
    small: Boolean = false,
    icon: Sprite? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shadowOffset = if (small) 3.dp else 4.dp
    val press = if (pressed && enabled) 2.dp else 0.dp
    val fill = if (enabled) color else Yo.colors.surfaceAlt
    val fg = if (enabled) contentColor else Yo.colors.textMuted
    Box(
        modifier
            .padding(end = shadowOffset, bottom = shadowOffset)
            .offset(x = press, y = press)
            .pixelFrame(fill, Yo.colors.border, Yo.colors.shadow, if (small) 2.dp else 3.dp, shadowOffset - press)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = if (small) 10.dp else 16.dp, vertical = if (small) 6.dp else 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (icon != null) {
                PixelIcon(icon, size = if (small) 14.dp else 18.dp, tint = fg)
                if (text.isNotEmpty()) Spacer(Modifier.width(6.dp))
            }
            if (text.isNotEmpty()) {
                Text(text, style = if (small) Yo.type.bodySmall else Yo.type.body, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** 正方形像素圖示按鈕 */
@Composable
fun PixelIconButton(
    icon: Sprite,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Yo.colors.surface,
    tint: Color = Yo.colors.text,
    size: Dp = 40.dp,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press = if (pressed && enabled) 2.dp else 0.dp
    Box(
        modifier
            .padding(end = 3.dp, bottom = 3.dp)
            .offset(x = press, y = press)
            .size(size)
            .pixelFrame(if (enabled) color else Yo.colors.surfaceAlt, Yo.colors.border, Yo.colors.shadow, 2.dp, 3.dp - press)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        PixelIcon(icon, size = size * 0.5f, tint = if (enabled) tint else Yo.colors.textMuted)
    }
}

/** 可選取的像素晶片（篩選用） */
@Composable
fun PixelChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Yo.colors.accent,
    icon: Sprite? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    val fill = if (selected) color else Yo.colors.surface
    val fg = if (selected) Yo.colors.onAccent else Yo.colors.text
    Box(
        modifier
            .padding(end = 2.dp, bottom = 2.dp)
            .pixelFrame(fill, Yo.colors.border, if (selected) null else Yo.colors.shadow, 2.dp, 2.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(4.dp))
            }
            if (icon != null) {
                PixelIcon(icon, size = 14.dp, tint = fg)
                Spacer(Modifier.width(4.dp))
            }
            Text(text, style = Yo.type.bodySmall, color = fg, maxLines = 1)
        }
    }
}

/** 小標籤（不可點） */
@Composable
fun PixelTag(text: String, color: Color = Yo.colors.surfaceAlt, textColor: Color? = null, modifier: Modifier = Modifier) {
    val fg = textColor ?: if (color.luminanceApprox() > 0.45f) DayColors.text else NightColors.text
    Box(
        modifier
            .background(Yo.colors.border)
            .padding(2.dp)
            .background(color)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(text, style = Yo.type.label, color = fg, maxLines = 1)
    }
}

/** 像素輸入框 */
@Composable
fun PixelTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = "",
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLength: Int = 500,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Default,
    onImeAction: (() -> Unit)? = null,
    leadingIcon: Sprite? = null,
) {
    val c = Yo.colors
    Column(modifier) {
        if (label != null) {
            Text(label, style = Yo.type.bodySmall, color = c.textMuted)
            Spacer(Modifier.height(4.dp))
        }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(end = 2.dp, bottom = 2.dp)
                .pixelFrame(c.surface, c.border, null, 2.dp, 0.dp)
                .padding(horizontal = 10.dp, vertical = 9.dp),
        ) {
            Row(verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top) {
                if (leadingIcon != null) {
                    PixelIcon(leadingIcon, size = 16.dp, tint = c.textMuted)
                    Spacer(Modifier.width(8.dp))
                }
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(placeholder, style = Yo.type.body, color = c.textMuted.copy(alpha = 0.7f))
                    BasicTextField(
                        value = value,
                        onValueChange = { if (it.length <= maxLength) onValueChange(it) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = if (singleLine) 22.dp else (22 * minLines).dp),
                        singleLine = singleLine,
                        textStyle = Yo.type.body.copy(color = c.text),
                        cursorBrush = SolidColor(c.accent),
                        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
                        keyboardActions = KeyboardActions(onAny = { onImeAction?.invoke() }),
                    )
                }
            }
        }
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, icon: Sprite? = null, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(Yo.colors.accent))
        Spacer(Modifier.width(8.dp))
        if (icon != null) {
            PixelIcon(icon, size = 18.dp, tint = Yo.colors.text)
            Spacer(Modifier.width(6.dp))
        }
        Text(title, style = Yo.type.title, color = Yo.colors.text, modifier = Modifier.weight(1f))
        if (action != null) action()
    }
}

/** 由多個晶片組成的單選列 */
@Composable
fun <T> ChoiceChips(
    options: List<T>,
    selected: T?,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Yo.colors.accent,
) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { o -> PixelChip(label(o), selected == o, { onSelect(o) }, color = color) }
    }
}

/** 頁籤（像素切換鈕） */
@Composable
fun PixelTabs(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = Yo.colors
    Row(
        modifier
            .fillMaxWidth()
            .padding(end = 3.dp, bottom = 3.dp)
            .pixelFrame(c.surfaceAlt, c.border, c.shadow, 2.dp, 3.dp)
            .padding(4.dp),
    ) {
        options.forEachIndexed { i, label ->
            val sel = i == selectedIndex
            Box(
                Modifier
                    .weight(1f)
                    .background(if (sel) c.primary else Color.Transparent)
                    .clickable { onSelect(i) }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = Yo.type.bodySmall, color = if (sel) c.onAccent else c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
fun LoadingBox(text: String = Yo.s.loading, modifier: Modifier = Modifier) {
    var dots by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(350)
            dots = (dots + 1) % 4
        }
    }
    Column(modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Mascot(size = 56.dp)
        Spacer(Modifier.height(8.dp))
        Text(text + ".".repeat(dots), style = Yo.type.body, color = Yo.colors.textMuted)
    }
}

@Composable
fun ErrorBox(message: String, onRetry: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    PixelPanel(modifier.fillMaxWidth(), fill = Yo.colors.surface) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            PixelSprite(PixelArt.MascotBlink, size = 44.dp)
            Spacer(Modifier.height(6.dp))
            Text(message, style = Yo.type.bodySmall, color = Yo.colors.danger, textAlign = TextAlign.Center)
            if (onRetry != null) {
                Spacer(Modifier.height(8.dp))
                PixelButton(Yo.s.retry, onRetry, small = true, icon = PixelIcons.Refresh)
            }
        }
    }
}

@Composable
fun EmptyBox(text: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        PixelSprite(PixelArt.Mascot, size = 44.dp, alpha = 0.7f)
        Spacer(Modifier.height(6.dp))
        Text(text, style = Yo.type.bodySmall, color = Yo.colors.textMuted, textAlign = TextAlign.Center)
    }
}

/** YouBike 像素電力格：filled / total，10 格 */
@Composable
fun BatteryBar(value: Int, total: Int, modifier: Modifier = Modifier, cells: Int = 10) {
    val c = Yo.colors
    val ratio = if (total <= 0) 0f else value.toFloat() / total
    val filled = when {
        value <= 0 -> 0
        else -> (ratio * cells).toInt().coerceIn(1, cells)
    }
    val color = when {
        ratio >= 0.5f -> c.success
        ratio >= 0.2f -> c.warning
        else -> c.danger
    }
    Row(modifier.height(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .background(c.border)
                .padding(2.dp)
                .background(c.surfaceAlt)
                .padding(1.dp),
            horizontalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            repeat(cells) { i ->
                Box(Modifier.size(width = 7.dp, height = 10.dp).background(if (i < filled) color else c.surfaceAlt))
            }
        }
        Box(Modifier.size(width = 3.dp, height = 7.dp).background(c.border))
    }
}

// ---------------------------------------------------------------------
//  像素核銷條碼（真正可掃描的 Code 39）
// ---------------------------------------------------------------------
private val CODE39 = mapOf(
    '0' to "000110100", '1' to "100100001", '2' to "001100001", '3' to "101100000", '4' to "000110001",
    '5' to "100110000", '6' to "001110000", '7' to "000100101", '8' to "100100100", '9' to "001100100",
    'A' to "100001001", 'B' to "001001001", 'C' to "101001000", 'D' to "000011001", 'E' to "100011000",
    'F' to "001011000", 'G' to "000001101", 'H' to "100001100", 'I' to "001001100", 'J' to "000011100",
    'K' to "100000011", 'L' to "001000011", 'M' to "101000010", 'N' to "000010011", 'O' to "100010010",
    'P' to "001010010", 'Q' to "000000111", 'R' to "100000110", 'S' to "001000110", 'T' to "000010110",
    'U' to "110000001", 'V' to "011000001", 'W' to "111000000", 'X' to "010010001", 'Y' to "110010000",
    'Z' to "011010000", '-' to "010000101", '*' to "010010100",
)

/** 將文字轉成 Code 39 的模組序列（true = 黑條），窄 = 1、寬 = 3 */
fun code39Modules(text: String): List<Boolean> {
    val out = ArrayList<Boolean>()
    val full = "*" + text.uppercase().filter { CODE39.containsKey(it) && it != '*' } + "*"
    full.forEachIndexed { idx, ch ->
        val pattern = CODE39.getValue(ch)
        pattern.forEachIndexed { i, w ->
            val bar = i % 2 == 0
            repeat(if (w == '1') 3 else 1) { out.add(bar) }
        }
        if (idx < full.lastIndex) out.add(false) // 字元間隔
    }
    return out
}

@Composable
fun Code39Barcode(code: String, modifier: Modifier = Modifier, height: Dp = 72.dp) {
    val modules = remember(code) { code39Modules(code) }
    Column(
        modifier
            .background(Color.White)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val unit = size.width / modules.size
            modules.forEachIndexed { i, bar ->
                if (bar) drawRect(Color.Black, Offset(i * unit, 0f), Size(unit + 0.3f, size.height))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(code, style = Yo.type.mono, color = Color.Black)
    }
}

// ---------------------------------------------------------------------
//  遠端圖片（以 Ktor 下載後解碼，含記憶體快取）
// ---------------------------------------------------------------------
object ImageMemoryCache {
    val bitmaps = mutableStateMapOf<String, ImageBitmap>()
    val failed = mutableStateMapOf<String, Boolean>()
}

@Composable
fun RemoteImage(url: String, api: YoApi, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    val cached = ImageMemoryCache.bitmaps[url]
    val failed = ImageMemoryCache.failed[url] == true
    LaunchedEffect(url) {
        if (ImageMemoryCache.bitmaps[url] == null && ImageMemoryCache.failed[url] != true) {
            try {
                val bytes = api.imageBytes(url)
                ImageMemoryCache.bitmaps[url] = bytes.decodeToImageBitmap()
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Throwable) {
                ImageMemoryCache.failed[url] = true
            }
        }
    }
    Box(modifier.clipToBounds().background(Yo.colors.surfaceAlt), contentAlignment = Alignment.Center) {
        when {
            cached != null -> Image(bitmap = cached, contentDescription = null, contentScale = contentScale, modifier = Modifier.fillMaxSize())
            failed -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PixelIcon(PixelIcons.Image, size = 28.dp, tint = Yo.colors.textMuted)
                Text(Yo.s.imageLoadFailed, style = Yo.type.label, color = Yo.colors.textMuted)
            }
            else -> PixelIcon(PixelIcons.Image, size = 28.dp, tint = Yo.colors.textMuted)
        }
    }
}

// ---------------------------------------------------------------------
//  對話框與提示
// ---------------------------------------------------------------------
@Composable
fun PixelDialogFrame(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val c = Yo.colors
    Box(
        Modifier
            .fillMaxSize()
            .background(c.scrim)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        PixelPanel(
            Modifier
                .padding(20.dp)
                .widthIn(max = 460.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
            fill = c.surface,
            padding = PaddingValues(0.dp),
        ) {
            Column {
                Row(
                    Modifier.fillMaxWidth().background(c.primary).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(title, style = Yo.type.title, color = c.onAccent, modifier = Modifier.weight(1f), maxLines = 2)
                    Box(Modifier.size(28.dp).clickable(onClick = onDismiss), contentAlignment = Alignment.Center) {
                        PixelIcon(PixelIcons.Close, size = 16.dp, tint = c.onAccent)
                    }
                }
                Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()).padding(14.dp)) {
                    CompositionLocalProvider(LocalContentColor provides c.text) { content() }
                }
            }
        }
    }
}

@Composable
fun ConfirmDialog(title: String, message: String, confirmText: String, onConfirm: () -> Unit, onDismiss: () -> Unit, danger: Boolean = false) {
    PixelDialogFrame(title, onDismiss) {
        Text(message, style = Yo.type.body, color = Yo.colors.text)
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            PixelButton(Yo.s.cancel, onDismiss, color = Yo.colors.surface, contentColor = Yo.colors.text, small = true)
            Spacer(Modifier.width(8.dp))
            PixelButton(confirmText, { onConfirm(); onDismiss() }, color = if (danger) Yo.colors.danger else Yo.colors.primary, small = true)
        }
    }
}

@Composable
fun ToastHost(message: String?, onDone: () -> Unit, modifier: Modifier = Modifier) {
    if (message == null) return
    LaunchedEffect(message) {
        delay(2600)
        onDone()
    }
    Box(modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.BottomCenter) {
        PixelPanel(fill = Yo.colors.text, border = Yo.colors.border, padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelSprite(PixelArt.Mascot, size = 24.dp)
                Spacer(Modifier.width(8.dp))
                Text(message, style = Yo.type.bodySmall, color = Yo.colors.bg)
            }
        }
    }
}

/** 包仔對話泡泡 */
@Composable
fun MascotBubble(text: String, modifier: Modifier = Modifier, actions: (@Composable () -> Unit)? = null) {
    val c = Yo.colors
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Mascot(size = 52.dp)
        Spacer(Modifier.width(6.dp))
        PixelPanel(Modifier.weight(1f), fill = c.surface, padding = PaddingValues(10.dp)) {
            Column {
                Text(text, style = Yo.type.bodySmall, color = c.text)
                if (actions != null) {
                    Spacer(Modifier.height(8.dp))
                    actions()
                }
            }
        }
    }
}

/** 數字步進器 */
@Composable
fun PixelStepper(value: Int, onChange: (Int) -> Unit, min: Int, max: Int, suffix: String = "") {
    Row(verticalAlignment = Alignment.CenterVertically) {
        PixelIconButton(PixelIcons.Down, { if (value > min) onChange(value - 1) }, size = 34.dp, enabled = value > min)
        Spacer(Modifier.width(8.dp))
        Text("$value$suffix", style = Yo.type.title, color = Yo.colors.text, modifier = Modifier.widthIn(min = 56.dp), textAlign = TextAlign.Center)
        Spacer(Modifier.width(8.dp))
        PixelIconButton(PixelIcons.Up, { if (value < max) onChange(value + 1) }, size = 34.dp, enabled = value < max)
    }
}

@Composable
fun KeyValueRow(icon: Sprite, label: String, value: String, modifier: Modifier = Modifier) {
    if (value.isBlank()) return
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
        PixelIcon(icon, size = 16.dp, tint = Yo.colors.accent, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = Yo.type.label, color = Yo.colors.textMuted)
            Text(value, style = Yo.type.body, color = Yo.colors.text)
        }
    }
}

/** 共用文字樣式包裝 */
@Composable
fun BodyText(text: String, modifier: Modifier = Modifier, color: Color = Yo.colors.text, style: TextStyle = Yo.type.body, maxLines: Int = Int.MAX_VALUE) {
    Text(text, modifier = modifier, color = color, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}
