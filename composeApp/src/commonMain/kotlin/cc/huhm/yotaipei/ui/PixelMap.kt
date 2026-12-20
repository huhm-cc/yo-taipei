package cc.huhm.yotaipei.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import cc.huhm.yotaipei.data.Api
import cc.huhm.yotaipei.t
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan
import kotlin.math.cos

/** 地圖上的標記 */
data class MapMarker(
    val id: String,
    val lat: Double,
    val lng: Double,
    val label: String,
    val color: Color? = null,
    val onClick: (() -> Unit)? = null,
    /** 第二行小字，例如地址 */
    val sub: String? = null,
)

private const val MIN_ZOOM = 12
private const val MAX_ZOOM = 18

/** 經緯度 → 圖磚座標（0..2^z） */
private fun lngToX(lng: Double, z: Int) = (lng + 180.0) / 360.0 * 2.0.pow(z)
private fun latToY(lat: Double, z: Int): Double {
    val r = lat * PI / 180.0
    return (1.0 - ln(tan(r) + 1.0 / cos(r)) / PI) / 2.0 * 2.0.pow(z)
}
private fun xToLng(x: Double, z: Int) = x / 2.0.pow(z) * 360.0 - 180.0
private fun yToLat(y: Double, z: Int) = atan(sinh(PI * (1 - 2 * y / 2.0.pow(z)))) * 180.0 / PI

/** 復古一點的色調：降低飽和、偏暖 */
private val PIXEL_TONE = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            0.80f, 0.15f, 0.05f, 0f, 8f,
            0.10f, 0.80f, 0.10f, 0f, 4f,
            0.05f, 0.15f, 0.70f, 0f, -6f,
            0f, 0f, 0f, 1f, 0f,
        ),
    ),
)

/**
 * 像素風地圖：用低一級的 OpenStreetMap 圖磚放大兩倍、不做平滑，看起來像 16-bit 地圖。
 * 圖磚經 /api/tiles 代理並在 Cloudflare 快取。
 */
@OptIn(ExperimentalResourceApi::class)
@Composable
fun PixelMap(
    api: Api,
    centerLat: Double,
    centerLng: Double,
    markers: List<MapMarker>,
    modifier: Modifier = Modifier,
    zoom: Int = 16,
    track: List<Pair<Double, Double>> = emptyList(),
    me: Pair<Double, Double>? = null,
    onLocate: (() -> Unit)? = null,
    /** 地圖移動或縮放後回報中心點、縮放與可視半徑（公尺） */
    onViewport: ((lat: Double, lng: Double, zoom: Int, radiusM: Int) -> Unit)? = null,
    /** 數字變了就把地圖移回 centerLat／centerLng（例如按「我的位置」） */
    recenter: Int = 0,
) {
    val c = Yo.colors
    var z by remember { mutableStateOf(zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)) }
    // 中心點（以目前縮放的圖磚座標表示）
    var cx by remember(centerLat, centerLng, recenter) { mutableStateOf(lngToX(centerLng, z - 1)) }
    var cy by remember(centerLat, centerLng, recenter) { mutableStateOf(latToY(centerLat, z - 1)) }
    var selected by remember { mutableStateOf<String?>(null) }
    val density = LocalDensity.current
    val tilePx = with(density) { 256.dp.toPx() }

    fun setZoom(nz: Int) {
        val n = nz.coerceIn(MIN_ZOOM, MAX_ZOOM)
        if (n == z) return
        val lat = yToLat(cy, z - 1)
        val lng = xToLng(cx, z - 1)
        z = n
        cx = lngToX(lng, z - 1)
        cy = latToY(lat, z - 1)
    }

    BoxWithConstraints(modifier.clip(PixelCard).background(c.surfaceAlt).border(2.dp, c.ink, PixelCard)) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val tz = z - 1
        val left = cx - w / 2 / tilePx
        val top = cy - h / 2 / tilePx
        val x0 = floor(left).toInt()
        val y0 = floor(top).toInt()
        val x1 = floor(left + w / tilePx).toInt()
        val y1 = floor(top + h / tilePx).toInt()
        val tiles = buildList { for (ty in y0..y1) for (tx in x0..x1) add(tx to ty) }

        // 下載可見範圍的圖磚（只在可見圖磚改變時才重新安排，拖曳時不會一直重啟）
        val tileUrls = run {
            val max = 1 shl tz
            tiles.filter { it.second in 0 until max }.map { (tx, ty) -> "/api/tiles/$tz/${((tx % max) + max) % max}/$ty.png" }
        }
        LaunchedEffect(tileUrls) {
            kotlinx.coroutines.coroutineScope {
                tileUrls.filter { ImageMemoryCache.bitmaps[it] == null && ImageMemoryCache.failed[it] != true }.forEach { url ->
                    launch {
                        try {
                            ImageMemoryCache.bitmaps[url] = api.imageBytes(url).decodeToImageBitmap()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            ImageMemoryCache.failed[url] = true
                        }
                    }
                }
            }
        }

        fun toScreen(lat: Double, lng: Double): Offset =
            Offset(((lngToX(lng, tz) - left) * tilePx).toFloat(), ((latToY(lat, tz) - top) * tilePx).toFloat())

        val markerHit = with(density) { 24.dp.toPx() }
        // 只畫畫面內（含一點邊界）的標記
        val pad = with(density) { 40.dp.toPx() }
        val visible = markers.filter { m -> val p = toScreen(m.lat, m.lng); p.x > -pad && p.y > -pad && p.x < w + pad && p.y < h + pad }
        val tapState = androidx.compose.runtime.rememberUpdatedState(visible to { la: Double, ln: Double -> toScreen(la, ln) })
        val viewportCb = androidx.compose.runtime.rememberUpdatedState(onViewport)
        LaunchedEffect(w) {
            androidx.compose.runtime.snapshotFlow { Triple(cx, cy, z) }
                .collect { (x, y, zz) ->
                    val cb = viewportCb.value ?: return@collect
                    kotlinx.coroutines.delay(350)
                    val lat = yToLat(y, zz - 1)
                    val lng = xToLng(x, zz - 1)
                    // 可視範圍對角線一半，換算成公尺
                    val mPerPx = 156543.03 * kotlin.math.cos(lat * kotlin.math.PI / 180) / (1 shl (zz - 1)) / (tilePx / 256f)
                    val r = (kotlin.math.sqrt((w * w + h * h).toDouble()) / 2 * mPerPx).toInt()
                    cb(lat, lng, zz, r)
                }
        }
        var pinch by remember { mutableStateOf(1f) }
        Canvas(
            Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    // 單指拖曳移動、雙指縮放
                    detectTransformGestures { _, pan, zoomChange, _ ->
                        cx -= pan.x / tilePx
                        cy -= pan.y / tilePx
                        if (zoomChange != 1f) {
                            pinch *= zoomChange
                            if (pinch > 1.45f) { setZoom(z + 1); pinch = 1f }
                            if (pinch < 0.7f) { setZoom(z - 1); pinch = 1f }
                        }
                    }
                }
                .pointerInput(Unit) {
                    // 滑鼠滾輪縮放（網頁版）
                    awaitPointerEventScope {
                        var acc = 0f
                        while (true) {
                            val ev = awaitPointerEvent()
                            if (ev.type == androidx.compose.ui.input.pointer.PointerEventType.Scroll) {
                                acc += ev.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                if (acc <= -1f) { setZoom(z + 1); acc = 0f }
                                if (acc >= 1f) { setZoom(z - 1); acc = 0f }
                                ev.changes.forEach { it.consume() }
                            }
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { setZoom(z + 1) },
                        onTap = { p ->
                            val (list, ts) = tapState.value
                            val hit = list.minByOrNull { (ts(it.lat, it.lng) - p).getDistance() }
                            if (hit != null && (ts(hit.lat, hit.lng) - p).getDistance() < markerHit) {
                                if (selected == hit.id) hit.onClick?.invoke() else selected = hit.id
                            } else selected = null
                        },
                    )
                },
        ) {
            val max = 1 shl tz
            for ((tx, ty) in tiles) {
                if (ty !in 0 until max) continue
                val url = "/api/tiles/$tz/${((tx % max) + max) % max}/$ty.png"
                val bmp = ImageMemoryCache.bitmaps[url] ?: continue
                val dx = ((tx - left) * tilePx).toFloat()
                val dy = ((ty - top) * tilePx).toFloat()
                drawImage(
                    bmp,
                    dstOffset = IntOffset(dx.roundToInt(), dy.roundToInt()),
                    dstSize = IntSize(tilePx.roundToInt() + 1, tilePx.roundToInt() + 1),
                    filterQuality = FilterQuality.None,
                    colorFilter = PIXEL_TONE,
                )
            }
            val cell = 3.dp.toPx()
            // 軌跡：一格一格的點
            if (track.size >= 2) {
                track.zipWithNext().forEach { (a, b) ->
                    val p = toScreen(a.first, a.second)
                    val q = toScreen(b.first, b.second)
                    val steps = ((q - p).getDistance() / cell).toInt().coerceIn(1, 400)
                    for (i in 0..steps) {
                        val t = i / steps.toFloat()
                        val x = floor((p.x + (q.x - p.x) * t) / cell) * cell
                        val y = floor((p.y + (q.y - p.y) * t) / cell) * cell
                        drawRect(c.accent, Offset(x, y), Size(cell, cell))
                    }
                }
            }
            visible.forEach { m -> pixelPin(toScreen(m.lat, m.lng), m.color ?: c.accent, c.ink, cell, m.id == selected) }
            me?.let { (la, ln) ->
                val p = toScreen(la, ln)
                drawRect(Color.White, Offset(p.x - cell * 2, p.y - cell * 2), Size(cell * 4, cell * 4))
                drawRect(Color(0xFF2E75B6), Offset(p.x - cell * 1.5f, p.y - cell * 1.5f), Size(cell * 3, cell * 3))
            }
        }

        // 被選到的標記名稱
        val sel = markers.firstOrNull { it.id == selected }
        if (sel != null) {
            val p = toScreen(sel.lat, sel.lng)
            val px = with(density) { p.x.toDp() }
            val py = with(density) { p.y.toDp() }
            Box(
                Modifier.padding(start = (px - 60.dp).coerceAtLeast(4.dp), top = (py - if (sel.sub != null) 84.dp else 64.dp).coerceAtLeast(4.dp))
                    .widthIn(max = 240.dp)
                    .hardShadow(PixelSmall, c.shadow, 2.dp).clip(PixelSmall).background(c.surface).border(2.dp, c.ink, PixelSmall)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Column {
                    Text(sel.label, style = Yo.type.small, color = c.text, maxLines = 1)
                    sel.sub?.let { Text(it, style = Yo.type.label, color = c.textSecondary, maxLines = 2) }
                    if (sel.onClick != null) Text(t("再點一下打開", "Tap again to open"), style = Yo.type.label, color = c.textMuted)
                }
            }
        }

        Column(Modifier.align(Alignment.TopEnd).padding(8.dp)) {
            MapButton(Icons.Outlined.Add, t("放大", "Zoom in")) { setZoom(z + 1) }
            MapButton(Icons.Outlined.Remove, t("縮小", "Zoom out")) { setZoom(z - 1) }
            if (onLocate != null) MapButton(Icons.Outlined.MyLocation, t("我的位置", "My location"), onLocate)
        }
        Text(
            "© OpenStreetMap",
            style = Yo.type.label,
            color = c.textSecondary,
            modifier = Modifier.align(Alignment.BottomEnd).background(c.surface.copy(alpha = 0.8f)).padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun MapButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val c = Yo.colors
    Box(
        Modifier.padding(bottom = 6.dp).size(36.dp).hardShadow(PixelSmall, c.shadow, 2.dp).clip(PixelSmall).background(c.surface).border(2.dp, c.ink, PixelSmall)
            .pointerInput(onClick) { detectTapGestures { onClick() } },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(18.dp), tint = c.text) }
}

/** 16-bit 風格的地圖釘 */
private fun DrawScope.pixelPin(p: Offset, color: Color, ink: Color, cell: Float, big: Boolean) {
    val s = if (big) cell * 1.4f else cell
    val shape = listOf(
        ".xxx.",
        "xooox",
        "xooox",
        "xooox",
        ".xox.",
        "..x..",
    )
    val ox = p.x - s * 2.5f
    val oy = p.y - s * 6f
    shape.forEachIndexed { y, row ->
        row.forEachIndexed { x, ch ->
            val col = when (ch) { 'x' -> ink; 'o' -> color; else -> null }
            if (col != null) drawRect(col, Offset(ox + x * s, oy + y * s), Size(s + 0.5f, s + 0.5f))
        }
    }
    drawRect(Color.White, Offset(ox + 2 * s, oy + 2 * s), Size(s, s))
}
