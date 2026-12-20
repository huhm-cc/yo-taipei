package cc.huhm.yotaipei.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import cc.huhm.yotaipei.t
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** 裁切結果：比例座標（相對原圖寬／高），交給 cropImageDataUrl */
data class CropRect(val left: Float, val top: Float, val size: Float)

@OptIn(ExperimentalEncodingApi::class, ExperimentalResourceApi::class)
private fun decodeDataUrl(dataUrl: String): ImageBitmap? = runCatching {
    Base64.decode(dataUrl.substringAfter("base64,")).decodeToImageBitmap()
}.getOrNull()

/**
 * 頭像裁切：拖曳移動、雙指或滑桿縮放，框內就是頭像。
 */
@Composable
fun AvatarCropper(dataUrl: String, onCancel: () -> Unit, onDone: (CropRect) -> Unit) {
    val c = Yo.colors
    val bmp = remember(dataUrl) { decodeDataUrl(dataUrl) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var ox by remember { mutableFloatStateOf(Float.NaN) }
    var oy by remember { mutableFloatStateOf(Float.NaN) }
    var viewPx by remember { mutableStateOf(0f) }

    DialogFrame(t("調整頭像", "Adjust photo"), onCancel) {
        if (bmp == null) {
            Text(t("這張圖片讀不出來，換一張試試", "Couldn't read this image"), style = Yo.type.body, color = c.bad)
            return@DialogFrame
        }
        val iw = bmp.width.toFloat()
        val ih = bmp.height.toFloat()

        fun scaleFor(v: Float) = v / min(iw, ih) * zoom
        fun clamp(v: Float) {
            val s = scaleFor(v)
            val dw = iw * s
            val dh = ih * s
            if (ox.isNaN()) { ox = (v - dw) / 2; oy = (v - dh) / 2 }
            ox = ox.coerceIn(v - dw, 0f)
            oy = oy.coerceIn(v - dh, 0f)
        }

        Box(
            Modifier.widthIn(max = 320.dp).fillMaxWidth().aspectRatio(1f).clipToBounds().background(Color.Black)
                .onSizeChanged { sz -> viewPx = sz.width.toFloat(); clamp(viewPx) }
                .pointerInput(bmp) {
                    detectTransformGestures { centroid, pan, gestureZoom, _ ->
                        val v = size.width.toFloat()
                        val old = scaleFor(v)
                        zoom = (zoom * gestureZoom).coerceIn(1f, 5f)
                        val new = scaleFor(v)
                        // 以手指中心縮放
                        ox = centroid.x - (centroid.x - ox) * (new / old) + pan.x
                        oy = centroid.y - (centroid.y - oy) * (new / old) + pan.y
                        clamp(v)
                    }
                },
        ) {
            Canvas(Modifier.fillMaxWidth().aspectRatio(1f)) {
                val v = size.width
                if (ox.isNaN()) return@Canvas
                val s = scaleFor(v)
                drawImage(
                    bmp,
                    dstOffset = IntOffset(ox.roundToInt(), oy.roundToInt()),
                    dstSize = IntSize((iw * s).roundToInt(), (ih * s).roundToInt()),
                    filterQuality = FilterQuality.Medium,
                )
                // 九宮格輔助線與外框
                val third = v / 3
                for (i in 1..2) {
                    drawLine(Color.White.copy(alpha = 0.5f), Offset(third * i, 0f), Offset(third * i, v), 1f)
                    drawLine(Color.White.copy(alpha = 0.5f), Offset(0f, third * i), Offset(v, third * i), 1f)
                }
                drawRect(Color.White, Offset.Zero, Size(v, v), style = Stroke(4f))
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(t("縮放", "Zoom"), style = Yo.type.small, color = c.textSecondary)
            Spacer(Modifier.width(8.dp))
            Slider(
                value = zoom,
                onValueChange = { nz ->
                    val v = viewPx
                    if (v > 0f) {
                        // 以畫面中心縮放
                        val old = scaleFor(v)
                        zoom = nz
                        val new = scaleFor(v)
                        ox = v / 2 - (v / 2 - ox) * (new / old)
                        oy = v / 2 - (v / 2 - oy) * (new / old)
                        clamp(v)
                    } else zoom = nz
                },
                valueRange = 1f..5f,
                colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent, inactiveTrackColor = c.surfaceAlt),
                modifier = Modifier.weight(1f),
            )
        }
        Text(t("拖曳移動，雙指或滑桿放大縮小", "Drag to move, pinch or slide to zoom"), style = Yo.type.small, color = c.textMuted)
        Spacer(Modifier.height(16.dp))
        Row {
            SecondaryButton(t("取消", "Cancel"), onCancel, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            PrimaryButton(t("使用", "Use"), {
                val v = viewPx
                if (v > 0f) {
                    val s = scaleFor(v)
                    val left = (-ox / s) / iw
                    val top = (-oy / s) / ih
                    val sizeFrac = (v / s) / iw
                    onDone(CropRect(max(0f, left), max(0f, top), min(sizeFrac, min(1f, ih / iw))))
                }
            }, Modifier.weight(1f))
        }
    }
}
