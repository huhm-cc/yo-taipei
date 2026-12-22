package cc.huhm.yotaipei.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cc.huhm.yotaipei.data.Api
import cc.huhm.yotaipei.t
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap

val CardShape: androidx.compose.ui.graphics.Shape = PixelCard
val ControlShape: androidx.compose.ui.graphics.Shape = PixelControl

@Composable
fun YoCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Yo.colors
    Column(
        modifier
            .hardShadow(CardShape, c.shadow, 4.dp)
            .clip(CardShape)
            .background(c.surface)
            .border(2.dp, c.ink, CardShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
) {
    val c = Yo.colors
    val active = enabled && !loading
    Row(
        modifier
            .heightIn(min = 44.dp)
            .hardShadow(ControlShape, if (active) c.shadow else Color.Transparent, 3.dp)
            .clip(ControlShape)
            .background(if (active) c.primaryButton else c.surfaceAlt)
            .border(2.dp, if (active) c.ink else c.line, ControlShape)
            .clickable(enabled = active, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(16.dp), color = c.textSecondary, strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
        } else if (icon != null) {
            Icon(icon, null, Modifier.size(18.dp), tint = if (active) c.primaryButtonText else c.textMuted)
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = Yo.type.bodyStrong, color = if (active) c.primaryButtonText else c.textMuted, maxLines = 1)
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    danger: Boolean = false,
) {
    val c = Yo.colors
    val color = if (danger) c.bad else c.text
    Row(
        modifier
            .heightIn(min = 44.dp)
            .hardShadow(ControlShape, if (enabled) c.shadow else Color.Transparent, 3.dp)
            .clip(ControlShape)
            .background(c.surface)
            .border(2.dp, if (danger) c.bad else if (enabled) c.ink else c.line, ControlShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(18.dp), tint = if (enabled) color else c.textMuted)
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = Yo.type.bodyStrong, color = if (enabled) color else c.textMuted, maxLines = 1)
    }
}

@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Yo.colors.accent) {
    Text(
        text,
        style = Yo.type.bodyStrong,
        color = color,
        modifier = modifier.clip(ControlShape).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp),
    )
}

@Composable
fun IconAction(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = Yo.colors.textSecondary, enabled: Boolean = true) {
    Box(
        modifier.size(40.dp).clip(PixelRound).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, Modifier.size(20.dp), tint = if (enabled) tint else Yo.colors.textMuted.copy(alpha = 0.5f))
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, dot: Color? = null) {
    val c = Yo.colors
    Row(
        modifier
            .height(32.dp)
            .clip(PixelControl)
            .background(if (selected) c.text else c.surface)
            .border(2.dp, if (selected) c.text else c.ink.copy(alpha = 0.55f), PixelControl)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) {
            Box(Modifier.size(8.dp).clip(PixelRound).background(dot))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = Yo.type.small, color = if (selected) c.bg else c.textSecondary, maxLines = 1)
    }
}

@Composable
fun ChipRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
fun Tag(text: String, modifier: Modifier = Modifier, tone: Color? = null) {
    val c = Yo.colors
    val color = tone ?: c.textSecondary
    Text(
        text,
        style = Yo.type.label,
        color = color,
        maxLines = 1,
        modifier = modifier
            .clip(PixelSmall)
            .background(if (tone != null) tone.copy(alpha = 0.1f) else c.surfaceAlt)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** 簽名細節：捷運路線色條 */
@Composable
fun LineBadge(lineId: String, modifier: Modifier = Modifier) {
    Box(
        modifier.height(18.dp).widthIn(min = 26.dp).clip(PixelSmall).background(LineColors.of(lineId)).padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(lineId, style = Yo.type.label, color = if (lineId == "Y" || lineId == "O") Color(0xFF1C1917) else Color.White, maxLines = 1)
    }
}

@Composable
fun Field(
    value: String,
    onValueChange: (String) -> Unit,
    label: String? = null,
    placeholder: String = "",
    modifier: Modifier = Modifier,
    password: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    minLines: Int = 1,
    leading: ImageVector? = null,
) {
    val c = Yo.colors
    Column(modifier) {
        if (label != null) {
            Text(label, style = Yo.type.label, color = c.textSecondary)
            Spacer(Modifier.height(6.dp))
        }
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .clip(ControlShape)
                .background(c.surface)
                .border(2.dp, c.ink, ControlShape)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
        ) {
            if (leading != null) {
                Icon(leading, null, Modifier.size(18.dp), tint = c.textMuted)
                Spacer(Modifier.width(8.dp))
            }
            Box(Modifier.weight(1f)) {
                if (value.isEmpty() && placeholder.isNotEmpty()) Text(placeholder, style = Yo.type.body, color = c.textMuted)
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = singleLine,
                    minLines = minLines,
                    textStyle = Yo.type.body.copy(color = c.text),
                    cursorBrush = SolidColor(c.accent),
                    visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
                    keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboardType),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            // 搜尋框：一鍵清空
            if (leading != null && singleLine && !password && value.isNotEmpty()) {
                Icon(
                    Icons.Outlined.Close, t("清除", "Clear"),
                    Modifier.clickable { onValueChange("") }.padding(start = 8.dp).size(18.dp), tint = c.textMuted,
                )
            }
        }
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = Yo.type.heading, color = Yo.colors.text, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) TextAction(action, onAction)
    }
}

@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = Yo.colors.textSecondary,
    trailing: @Composable (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val c = Yo.colors
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(20.dp), tint = iconTint)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = Yo.type.body, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) Text(subtitle, style = Yo.type.small, color = c.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        }
    }
}

@Composable
fun Hairline(modifier: Modifier = Modifier) {
    PixelDivider(modifier)
}

@Composable
fun Avatar(name: String, size: Dp = 36.dp, url: String? = null) {
    val c = Yo.colors
    val api = LocalApi.current
    if (!url.isNullOrBlank() && api != null) {
        RemoteImage(url, api, Modifier.size(size).clip(PixelRound).border(2.dp, c.ink, PixelRound))
        return
    }
    val letter = name.trim().take(1).uppercase().ifEmpty { "?" }
    val hue = (name.hashCode() and 0x7fffffff) % 5
    val bg = listOf(Color(0xFFE7DED3), Color(0xFFDCE5DE), Color(0xFFE3DCE6), Color(0xFFDDE2EA), Color(0xFFEADBD5))[hue]
    Box(Modifier.size(size).clip(PixelRound).background(if (c.dark) bg.copy(alpha = 0.25f) else bg), contentAlignment = Alignment.Center) {
        Text(letter, style = if (size > 48.dp) Yo.type.title else Yo.type.bodyStrong, color = c.text)
    }
}

@Composable
fun Loading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(24.dp), color = Yo.colors.textMuted, strokeWidth = 2.dp)
    }
}

@Composable
fun ErrorState(message: String, onRetry: (() -> Unit)? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, style = Yo.type.body, color = Yo.colors.textSecondary, textAlign = TextAlign.Center)
        if (onRetry != null) {
            Spacer(Modifier.height(12.dp))
            SecondaryButton(t("重試", "Retry"), onRetry)
        }
    }
}

@Composable
fun EmptyState(message: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 24.dp), contentAlignment = Alignment.Center) {
        Text(message, style = Yo.type.body, color = Yo.colors.textMuted, textAlign = TextAlign.Center)
    }
}

@Composable
fun KeyValue(label: String, value: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, style = Yo.type.small, color = Yo.colors.textMuted, modifier = Modifier.width(88.dp))
        Text(value, style = Yo.type.small, color = Yo.colors.text, modifier = Modifier.weight(1f))
    }
}

@Composable
fun Segmented(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = Yo.colors
    Row(modifier.clip(ControlShape).background(c.surfaceAlt).border(2.dp, c.ink, ControlShape).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for ((id, label) in options) {
            val on = id == selected
            Box(
                Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(PixelControl)
                    .background(if (on) c.accent else Color.Transparent)
                    .clickable { onSelect(id) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = Yo.type.small, color = if (on) c.accentText else c.textSecondary, maxLines = 1)
            }
        }
    }
}

@Composable
fun ToastHost(message: String?, onDone: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(message) {
        if (message != null) {
            delay(2600)
            onDone()
        }
    }
    AnimatedVisibility(visible = message != null, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        Box(
            Modifier
                .padding(16.dp)
                .widthIn(max = 420.dp)
                .clip(ControlShape)
                .background(Yo.colors.text)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(message.orEmpty(), style = Yo.type.small, color = Yo.colors.bg)
        }
    }
}

@Composable
fun DialogFrame(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = Yo.colors
    Box(
        Modifier
            .fillMaxSize()
            .background(c.scrim)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(24.dp)
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .hardShadow(CardShape, c.shadow, 6.dp)
                .clip(CardShape)
                .background(c.surface)
                .border(2.dp, c.ink, CardShape)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(20.dp),
        ) {
            Text(title, style = Yo.type.title, color = c.text)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

/** 讓頭像等元件能下載圖片 */
val LocalApi = androidx.compose.runtime.staticCompositionLocalOf<Api?> { null }

object ImageMemoryCache {
    val bitmaps = mutableStateMapOf<String, ImageBitmap>()
    val failed = mutableStateMapOf<String, Boolean>()
    private val order = ArrayDeque<String>()

    /** 最多留 80 張照片，超過就丟掉最早的 */
    fun put(url: String, bmp: ImageBitmap) {
        if (url !in bitmaps) order.addLast(url)
        bitmaps[url] = bmp
        while (order.size > 80) bitmaps.remove(order.removeFirst())
    }
}

@OptIn(ExperimentalResourceApi::class)
@Composable
fun RemoteImage(url: String, api: Api, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    val cached = ImageMemoryCache.bitmaps[url]
    val failed = ImageMemoryCache.failed[url] == true
    LaunchedEffect(url, failed) {
        if (ImageMemoryCache.bitmaps[url] == null && !failed) {
            try {
                val bytes = api.imageBytes(url)
                ImageMemoryCache.put(url, bytes.decodeToImageBitmap())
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
            failed -> Text(
                t("圖片載入失敗，點一下重試", "Couldn't load — tap to retry"), style = Yo.type.label, color = Yo.colors.textMuted,
                modifier = Modifier.clickable { ImageMemoryCache.failed.remove(url) }.padding(8.dp),
            )
            else -> {}
        }
    }
}

/** 文字段落（長文用） */
@Composable
fun Paragraph(text: String, modifier: Modifier = Modifier) {
    Text(text, style = Yo.type.body, color = Yo.colors.textSecondary, modifier = modifier)
}

@Composable
fun ScreenTitle(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp)) {
        Text(title, style = Yo.type.display, color = Yo.colors.text)
        if (subtitle != null) Text(subtitle, style = Yo.type.small, color = Yo.colors.textMuted)
    }
}

@Composable
fun StatusDot(open: Boolean?, modifier: Modifier = Modifier) {
    val c = Yo.colors
    val color = when (open) { true -> c.good; false -> c.bad; null -> c.textMuted }
    Box(modifier.size(8.dp).clip(PixelRound).background(color))
}

@Composable
fun OutlineBox(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.clip(CardShape).border(BorderStroke(2.dp, Yo.colors.ink.copy(alpha = 0.4f)), CardShape).padding(12.dp), content = content)
}
