package cc.huhm.yotaipei.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import cc.huhm.yotaipei.data.Api
import cc.huhm.yotaipei.t
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan

/** 地圖上的標記；count > 1 = 這個位置有好幾家（畫成數字） */
data class MapMarker(
    val id: String,
    val lat: Double,
    val lng: Double,
    val label: String,
    val color: Color? = null,
    val onClick: (() -> Unit)? = null,
    /** 第二行小字，例如地址 */
    val sub: String? = null,
    val count: Int = 1,
)

/** 目前看到的範圍 */
data class MapViewport(val lat: Double, val lng: Double, val zoom: Float, val radiusM: Int, val south: Double, val west: Double, val north: Double, val east: Double)

private const val MIN_ZOOM = 11f
private const val MAX_ZOOM = 18f

/** 經緯度 ↔ 世界座標（0..1） */
private fun worldX(lng: Double) = (lng + 180.0) / 360.0
private fun worldY(lat: Double): Double {
    val r = lat * PI / 180.0
    return (1.0 - ln(tan(r) + 1.0 / cos(r)) / PI) / 2.0
}
private fun lngOf(x: Double) = x * 360.0 - 180.0
private fun latOf(y: Double) = atan(sinh(PI * (1 - 2 * y))) * 180.0 / PI

/**
 * 地圖鏡頭：中心點用世界座標記，和縮放無關。
 * 只在畫圖和事件裡讀取，拖曳時不會讓整個畫面重組。
 */
private class MapCamera(lat: Double, lng: Double, z: Float) {
    var x by mutableStateOf(worldX(lng))
    var y by mutableStateOf(worldY(lat))
    var zoom by mutableStateOf(z)
    /** 使用者自己動過地圖之後，中心點參數變了也不再把地圖拉回去 */
    var touched = false

    /** 整個世界在目前縮放下有幾個畫面點 */
    fun span(tilePx: Float, z: Float = zoom): Double = tilePx * 2.0.pow(z.toDouble() - 1.0)
    fun moveTo(lat: Double, lng: Double) { x = worldX(lng); y = worldY(lat) }
    fun pan(dx: Float, dy: Float, tilePx: Float) { val s = span(tilePx); x -= dx / s; y = (y - dy / s).coerceIn(0.0, 1.0); touched = true }
    /** 以 focus（畫面座標）為中心縮放，手指底下的地點不會跑掉 */
    fun zoomTo(z: Float, focus: Offset, w: Float, h: Float, tilePx: Float) {
        val nz = z.coerceIn(MIN_ZOOM, MAX_ZOOM)
        if (nz == zoom) return
        val a = span(tilePx); val b = span(tilePx, nz)
        x += (focus.x - w / 2) * (1 / a - 1 / b)
        y += (focus.y - h / 2) * (1 / a - 1 / b)
        zoom = nz
        touched = true
    }
    fun screen(wx: Double, wy: Double, w: Float, h: Float, tilePx: Float): Offset {
        val s = span(tilePx)
        return Offset(((wx - x) * s + w / 2).toFloat(), ((wy - y) * s + h / 2).toFloat())
    }
}

/** 圖磚記憶體快取：最多留 180 張（約 45 MB），超過就丟掉最舊、而且不在畫面上的 */
private object TileCache {
    val bitmaps = mutableStateMapOf<String, ImageBitmap>()
    private val order = ArrayDeque<String>()
    fun put(url: String, bmp: ImageBitmap, keep: Set<String>) {
        if (url !in bitmaps) order.addLast(url)
        bitmaps[url] = bmp
        while (order.size > 180) {
            val i = order.indexOfFirst { it !in keep }
            if (i < 0) break
            bitmaps.remove(order.removeAt(i))
        }
    }
}

private data class Tile(val z: Int, val x: Int, val y: Int) {
    val url: String get() { val n = 1 shl z; return "/api/tiles/$z/${((x % n) + n) % n}/$y.png" }
}

/** 疊在一起的圖釘合成一個 */
private class Pin(val wx: Double, val wy: Double, val items: List<MapMarker>) {
    val count: Int = items.sumOf { it.count }
    val single: MapMarker? = items.singleOrNull()?.takeIf { it.count == 1 }
}

private fun groupPins(markers: List<MapMarker>, cell: Double, solo: String?): List<Pin> {
    if (cell <= 0.0) return markers.map { Pin(worldX(it.lng), worldY(it.lat), listOf(it)) }
    val out = ArrayList<Pin>()
    val groups = LinkedHashMap<Pair<Long, Long>, MutableList<MapMarker>>()
    for (m in markers) {
        if (m.id == solo) { out += Pin(worldX(m.lng), worldY(m.lat), listOf(m)); continue }
        groups.getOrPut(floor(worldX(m.lng) / cell).toLong() to floor(worldY(m.lat) / cell).toLong()) { mutableListOf() }.add(m)
    }
    for (g in groups.values) {
        val n = g.sumOf { it.count }.toDouble()
        out += Pin(worldX(g.sumOf { it.lng * it.count } / n), worldY(g.sumOf { it.lat * it.count } / n), g)
    }
    return out
}

/** 復古一點的色調：降低飽和、偏暖 */
private val MAP_TONE = ColorFilter.colorMatrix(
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
 * 復古風地圖：用低一級的 OpenStreetMap 圖磚放大兩倍、不做平滑。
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
    /** 地圖移動或縮放停下來後回報看到的範圍 */
    onViewport: ((MapViewport) -> Unit)? = null,
    /** 數字變了就把地圖移回 centerLat／centerLng（例如按「我的位置」） */
    recenter: Int = 0,
    /** 把靠太近的圖釘合成一個數字 */
    cluster: Boolean = false,
    /** 有給的話，點圖釘時由外面顯示店家卡片，不在地圖上跳小標籤 */
    selectedId: String? = null,
    onSelect: ((MapMarker?) -> Unit)? = null,
    /** 已經放到最大還是疊在一起時 */
    onStack: ((List<MapMarker>) -> Unit)? = null,
) {
    val c = Yo.colors
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val tilePx = with(density) { 256.dp.toPx() }
    val cam = remember { MapCamera(centerLat, centerLng, zoom.toFloat().coerceIn(MIN_ZOOM, MAX_ZOOM)) }
    var lastRecenter by remember { mutableStateOf(recenter) }
    LaunchedEffect(centerLat, centerLng, recenter) {
        if (recenter != lastRecenter || !cam.touched) {
            cam.moveTo(centerLat, centerLng)
            cam.touched = false
        }
        lastRecenter = recenter
    }
    var own by remember { mutableStateOf<String?>(null) }
    val selected = if (onSelect != null) selectedId else own

    BoxWithConstraints(modifier.clip(PixelCard).background(c.surfaceAlt).border(2.dp, c.ink, PixelCard)) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()

        // 看得到的圖磚：只有真的換了圖磚才會重新下載
        val tiles by remember(w, h, tilePx) {
            derivedStateOf {
                val z = (cam.zoom.roundToInt() - 1).coerceAtLeast(3)
                val n = 1 shl z
                val size = cam.span(tilePx) / n
                val left = cam.x * n - w / 2 / size
                val top = cam.y * n - h / 2 / size
                buildList {
                    for (ty in floor(top).toInt()..floor(top + h / size).toInt()) for (tx in floor(left).toInt()..floor(left + w / size).toInt()) {
                        if (ty in 0 until n) add(Tile(z, tx, ty))
                    }
                }
            }
        }
        LaunchedEffect(tiles) {
            val keep = tiles.mapTo(HashSet()) { it.url }
            // 中間的先下載
            val mx = tiles.sumOf { it.x } / tiles.size.coerceAtLeast(1).toDouble()
            val my = tiles.sumOf { it.y } / tiles.size.coerceAtLeast(1).toDouble()
            val ordered = tiles.sortedBy { (it.x - mx) * (it.x - mx) + (it.y - my) * (it.y - my) }.map { it.url }
            val gate = Semaphore(6)
            // 沒抓到的圖磚隔幾秒再試，不會一次失敗就永遠空白
            for (round in 0 until 6) {
                val missing = keep.filter { it !in TileCache.bitmaps }
                if (missing.isEmpty()) break
                if (round > 0) delay(2_000L * round)
                coroutineScope {
                    ordered.filter { it in missing }.forEach { url ->
                        launch {
                            gate.withPermit {
                                try {
                                    TileCache.put(url, api.imageBytes(url).decodeToImageBitmap(), keep)
                                } catch (e: CancellationException) { throw e } catch (_: Throwable) { }
                            }
                        }
                    }
                }
            }
        }

        // 縮放每半級重新分組一次
        val bucket by remember { derivedStateOf { (cam.zoom * 2).roundToInt() / 2f } }
        val pins = remember(markers, bucket, cluster, selected, tilePx) {
            val cellDp = if (!cluster) 0 else if (bucket >= 18f) 12 else if (bucket >= 17f) 30 else 46
            groupPins(markers, with(density) { cellDp.dp.toPx() } / cam.span(tilePx, bucket), selected)
        }
        val pinsState = rememberUpdatedState(pins)
        val viewportCb = rememberUpdatedState(onViewport)
        val selectCb = rememberUpdatedState(onSelect)
        val stackCb = rememberUpdatedState(onStack)
        val selectedState = rememberUpdatedState(selected)

        LaunchedEffect(w, h, tilePx) {
            if (w <= 0f || h <= 0f) return@LaunchedEffect
            snapshotFlow { Triple(cam.x, cam.y, cam.zoom) }.collectLatest { (x, y, z) ->
                val cb = viewportCb.value ?: return@collectLatest
                delay(300)
                val s = cam.span(tilePx, z)
                val lat = latOf(y)
                val mPerPx = 40_075_016.7 * cos(lat * PI / 180) / s
                cb(
                    MapViewport(
                        lat, lngOf(x), z, (sqrt((w * w + h * h).toDouble()) / 2 * mPerPx).toInt(),
                        latOf(y + h / 2 / s), lngOf(x - w / 2 / s), latOf(y - h / 2 / s), lngOf(x + w / 2 / s),
                    ),
                )
            }
        }

        fun glide(target: Float, focus: Offset) {
            scope.launch { animate(cam.zoom, target.coerceIn(MIN_ZOOM, MAX_ZOOM), animationSpec = tween(180)) { v, _ -> cam.zoomTo(v, focus, w, h, tilePx) } }
        }

        val hit = with(density) { 26.dp.toPx() }
        val measurer = rememberTextMeasurer(64)
        val countStyle = Yo.type.label
        Canvas(
            Modifier.fillMaxSize()
                .pointerInput(tilePx) {
                    // 單指拖曳移動、雙指跟著手指縮放
                    detectTransformGestures { centroid, pan, zoomChange, _ ->
                        cam.pan(pan.x, pan.y, tilePx)
                        if (zoomChange != 1f && zoomChange > 0f) cam.zoomTo(cam.zoom + (ln(zoomChange) / ln(2f)), centroid, size.width.toFloat(), size.height.toFloat(), tilePx)
                    }
                }
                .pointerInput(tilePx) {
                    // 滑鼠滾輪：以游標為中心縮放（網頁版）
                    awaitPointerEventScope {
                        while (true) {
                            val ev = awaitPointerEvent()
                            if (ev.type == PointerEventType.Scroll) {
                                val ch = ev.changes.firstOrNull() ?: continue
                                val dz = (-ch.scrollDelta.y * 0.35f).coerceIn(-0.6f, 0.6f)
                                cam.zoomTo(cam.zoom + dz, ch.position, size.width.toFloat(), size.height.toFloat(), tilePx)
                                ev.changes.forEach { it.consume() }
                            }
                        }
                    }
                }
                .pointerInput(tilePx) {
                    detectTapGestures(
                        onDoubleTap = { p -> glide(floor(cam.zoom + 1.01f), p) },
                        onTap = { p ->
                            val sw = size.width.toFloat(); val sh = size.height.toFloat()
                            val near = pinsState.value.minByOrNull { (cam.screen(it.wx, it.wy, sw, sh, tilePx) - p).getDistance() }
                            val ok = near != null && (cam.screen(near.wx, near.wy, sw, sh, tilePx) - p).getDistance() < hit
                            val one = near?.single
                            when {
                                near == null || !ok -> { own = null; selectCb.value?.invoke(null) }
                                one == null -> if (cam.zoom >= MAX_ZOOM - 0.1f) stackCb.value?.invoke(near.items) else glide(cam.zoom + 1.5f, cam.screen(near.wx, near.wy, sw, sh, tilePx))
                                selectCb.value != null -> selectCb.value?.invoke(one)
                                selectedState.value == one.id -> one.onClick?.invoke()
                                else -> own = one.id
                            }
                        },
                    )
                },
        ) {
            val sw = size.width; val sh = size.height
            for (tl in tiles) {
                val n = 1 shl tl.z
                val ts = cam.span(tilePx) / n
                val dx = ((tl.x - cam.x * n) * ts + sw / 2).toFloat()
                val dy = ((tl.y - cam.y * n) * ts + sh / 2).toFloat()
                val at = IntOffset(floor(dx).toInt(), floor(dy).toInt())
                val dst = IntSize(ts.roundToInt() + 2, ts.roundToInt() + 2)
                val bmp = TileCache.bitmaps[tl.url]
                if (bmp != null) {
                    drawImage(bmp, dstOffset = at, dstSize = dst, filterQuality = FilterQuality.None, colorFilter = MAP_TONE)
                } else {
                    // 還沒下載好：先用上一級的圖磚放大頂著，縮放時不會閃白
                    for (k in 1..3) {
                        val up = TileCache.bitmaps[Tile(tl.z - k, tl.x shr k, tl.y shr k).url] ?: continue
                        val part = up.width shr k
                        drawImage(
                            up, srcOffset = IntOffset((tl.x - ((tl.x shr k) shl k)) * part, (tl.y - ((tl.y shr k) shl k)) * part), srcSize = IntSize(part, part),
                            dstOffset = at, dstSize = dst, filterQuality = FilterQuality.None, colorFilter = MAP_TONE,
                        )
                        break
                    }
                }
            }
            val cell = 3.dp.toPx()
            // 軌跡：一格一格的點
            if (track.size >= 2) {
                track.zipWithNext().forEach { (a, b) ->
                    val p = cam.screen(worldX(a.second), worldY(a.first), sw, sh, tilePx)
                    val q = cam.screen(worldX(b.second), worldY(b.first), sw, sh, tilePx)
                    val steps = ((q - p).getDistance() / cell).toInt().coerceIn(1, 400)
                    for (i in 0..steps) {
                        val f = i / steps.toFloat()
                        val x = floor((p.x + (q.x - p.x) * f) / cell) * cell
                        val y = floor((p.y + (q.y - p.y) * f) / cell) * cell
                        drawRect(c.accent, Offset(x, y), Size(cell, cell))
                    }
                }
            }
            val pad = 40.dp.toPx()
            var top: Pair<Offset, MapMarker>? = null
            for (pin in pins) {
                val p = cam.screen(pin.wx, pin.wy, sw, sh, tilePx)
                if (p.x < -pad || p.y < -pad || p.x > sw + pad || p.y > sh + pad) continue
                val one = pin.single
                if (one == null) countBadge(p, pin.count, c.accent, c.accentText, c.ink, measurer, countStyle)
                else if (one.id == selected) top = p to one
                else pixelPin(p, one.color ?: c.accent, c.ink, cell, false)
            }
            top?.let { (p, m) -> pixelPin(p, m.color ?: c.accent, c.ink, cell, true) }
            me?.let { (la, ln) ->
                val p = cam.screen(worldX(ln), worldY(la), sw, sh, tilePx)
                drawRect(Color.White, Offset(p.x - cell * 2, p.y - cell * 2), Size(cell * 4, cell * 4))
                drawRect(Color(0xFF2E75B6), Offset(p.x - cell * 1.5f, p.y - cell * 1.5f), Size(cell * 3, cell * 3))
            }
        }

        // 被選到的標記名稱（外面沒有自己的卡片時）
        val sel = if (onSelect == null) markers.firstOrNull { it.id == own } else null
        if (sel != null) {
            val up = with(density) { (if (sel.sub != null) 84.dp else 64.dp).toPx() }
            val half = with(density) { 60.dp.toPx() }
            val edge = with(density) { 4.dp.toPx() }
            Box(
                Modifier.offset {
                    val p = cam.screen(worldX(sel.lng), worldY(sel.lat), w, h, tilePx)
                    IntOffset((p.x - half).coerceAtLeast(edge).roundToInt(), (p.y - up).coerceAtLeast(edge).roundToInt())
                }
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
            MapButton(Icons.Outlined.Add, t("放大", "Zoom in")) { glide(floor(cam.zoom + 1.01f), Offset(w / 2, h / 2)) }
            MapButton(Icons.Outlined.Remove, t("縮小", "Zoom out")) { glide(floor(cam.zoom - 0.01f), Offset(w / 2, h / 2)) }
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

/** 這裡有幾家：方塊裡寫數字 */
private fun DrawScope.countBadge(p: Offset, n: Int, fill: Color, text: Color, ink: Color, measurer: TextMeasurer, style: TextStyle) {
    val label = if (n >= 1000) "${n / 1000}.${(n % 1000) / 100}k" else "$n"
    val tl = measurer.measure(label, style)
    val pad = 6.dp.toPx()
    val b = 2.dp.toPx()
    val bh = tl.size.height + pad
    val bw = maxOf(tl.size.width + pad * 2, bh)
    val at = Offset(p.x - bw / 2, p.y - bh / 2)
    // 缺角方塊：上下左右各縮一格
    drawRect(ink, Offset(at.x + b, at.y), Size(bw - b * 2, bh))
    drawRect(ink, Offset(at.x, at.y + b), Size(bw, bh - b * 2))
    drawRect(fill, Offset(at.x + b, at.y + b), Size(bw - b * 2, bh - b * 2))
    drawText(tl, color = text, topLeft = Offset(p.x - tl.size.width / 2f, p.y - tl.size.height / 2f))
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
