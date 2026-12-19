package cc.huhm.yotaipei

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** 台北市 12 行政區（顯示順序） */
val DISTRICT_IDS = listOf("zhongzheng", "datong", "zhongshan", "songshan", "daan", "wanhua", "xinyi", "shilin", "beitou", "neihu", "nangang", "wenshan")

/**
 * 原創像素台北地圖（20 × 22 格，北方在上）。
 * B 北投、S 士林、N 內湖、G 南港、O 松山、X 信義、Z 中山、D 大同、W 萬華、C 中正、A 大安、M 文山
 */
private val MAP_ROWS = listOf(
    "....BBBBSSSSS.......",
    "...BBBBBSSSSSS......",
    "..BBBBBBSSSSSSS.....",
    "..BBBBBBSSSSSSSS....",
    "...BBBBBSSSSSSSNN...",
    "....BBBSSSSSSSNNNN..",
    ".....BBSSSSSSNNNNNN.",
    "......DZZZZZONNNNNN.",
    ".....DDZZZZZOOONNNG.",
    ".....DDZZZZZOOOGGGG.",
    "....WDDZZZZZXXXGGGGG",
    "....WWCCZZAAXXXGGGGG",
    "...WWWCCCAAAXXXXGGG.",
    "...WWWCCCAAAXXXXGG..",
    "....WWCCAAAAXXXX....",
    ".....WCCMAAAMXX.....",
    "......MMMMMMMM......",
    "......MMMMMMMMM.....",
    ".....MMMMMMMMMM.....",
    "......MMMMMMMMM.....",
    ".......MMMMMMM......",
    ".........MMMM.......",
)
private const val MAP_COLS = 20

private val MAP_KEY = mapOf(
    'B' to "beitou", 'S' to "shilin", 'N' to "neihu", 'G' to "nangang", 'O' to "songshan", 'X' to "xinyi",
    'Z' to "zhongshan", 'D' to "datong", 'W' to "wanhua", 'C' to "zhongzheng", 'A' to "daan", 'M' to "wenshan",
)

/** 相鄰區域不同色的四色配置 */
private fun districtColorKey(id: String): Int = when (id) {
    "beitou", "daan", "nangang" -> 0
    "shilin", "xinyi", "zhongzheng" -> 1
    "neihu", "zhongshan", "wanhua" -> 2
    else -> 3 // songshan, datong, wenshan
}

private val CENTROIDS: Map<String, Pair<Float, Float>> by lazy {
    val acc = HashMap<String, Triple<Float, Float, Int>>()
    MAP_ROWS.forEachIndexed { r, row ->
        row.forEachIndexed { c, ch ->
            val id = MAP_KEY[ch] ?: return@forEachIndexed
            val (sx, sy, n) = acc[id] ?: Triple(0f, 0f, 0)
            acc[id] = Triple(sx + c + 0.5f, sy + r + 0.5f, n + 1)
        }
    }
    acc.mapValues { (_, v) -> (v.first / v.third) to (v.second / v.third) }
}

private val LANDMARKS: Map<String, Sprite> by lazy {
    mapOf(
        "xinyi" to PixelArt.Tower101,
        "wanhua" to PixelArt.RedHouse,
        "zhongzheng" to PixelArt.NorthGate,
        "wenshan" to PixelArt.Gondola,
        "beitou" to PixelArt.Onsen,
        "shilin" to PixelArt.Mountain,
        "neihu" to PixelArt.Park,
        "songshan" to PixelArt.Lantern,
    )
}

fun districtAt(col: Int, row: Int): String? {
    if (row !in MAP_ROWS.indices || col !in 0 until MAP_COLS) return null
    return MAP_KEY[MAP_ROWS[row][col]]
}

@Composable
fun TaipeiPixelMap(
    selected: String?,
    onSelect: (String?) -> Unit,
    weather: Map<String, DistrictWeather>,
    modifier: Modifier = Modifier,
) {
    val c = Yo.colors
    val lang = Yo.lang
    val labelStyle = Yo.type.label.copy(fontSize = 11.sp, color = c.text)
    val tempStyle = Yo.type.displaySmall.copy(fontSize = 7.sp, color = c.text)
    val textMeasurer = rememberTextMeasurer()
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentSelected by rememberUpdatedState(selected)
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(400)
            frame = (frame + 1) % 8
        }
    }
    val palette = listOf(c.mapGreen, c.mapGold, c.mapBrick, c.mapSky)

    Canvas(
        modifier
            .fillMaxWidth()
            .aspectRatio(MAP_COLS / MAP_ROWS.size.toFloat())
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    val cell = minOf(size.width / MAP_COLS.toFloat(), size.height / MAP_ROWS.size.toFloat())
                    val ox = (size.width - cell * MAP_COLS) / 2f
                    val oy = (size.height - cell * MAP_ROWS.size) / 2f
                    val col = ((pos.x - ox) / cell).toInt()
                    val row = ((pos.y - oy) / cell).toInt()
                    val id = districtAt(col, row)
                    currentOnSelect(if (id == null || id == currentSelected) null else id)
                }
            },
    ) {
        val cell = minOf(size.width / MAP_COLS, size.height / MAP_ROWS.size)
        val ox = (size.width - cell * MAP_COLS) / 2f
        val oy = (size.height - cell * MAP_ROWS.size) / 2f
        val line = (cell * 0.14f).coerceAtLeast(1.5f)

        // 背景：河流與外圍的抖動點
        for (r in MAP_ROWS.indices) for (col in 0 until MAP_COLS) {
            if (MAP_KEY[MAP_ROWS[r][col]] == null && (r + col) % 2 == 0) {
                drawRect(c.water.copy(alpha = 0.55f), Offset(ox + col * cell + cell * 0.35f, oy + r * cell + cell * 0.35f), Size(cell * 0.3f, cell * 0.3f))
            }
        }
        // 區塊
        for (r in MAP_ROWS.indices) for (col in 0 until MAP_COLS) {
            val id = MAP_KEY[MAP_ROWS[r][col]] ?: continue
            val base = palette[districtColorKey(id)]
            val isSel = id == selected
            val color = when {
                isSel -> if (frame % 2 == 0) c.surface else c.warning
                selected != null -> base.copy(alpha = 0.55f)
                else -> base
            }
            drawRect(color, Offset(ox + col * cell, oy + r * cell), Size(cell + 0.5f, cell + 0.5f))
            // 抖動紋理：每區右下角一點
            if ((r + col) % 3 == 0) drawRect(Color.Black.copy(alpha = 0.12f), Offset(ox + col * cell + cell * 0.6f, oy + r * cell + cell * 0.6f), Size(cell * 0.2f, cell * 0.2f))
        }
        // 區界線
        for (r in MAP_ROWS.indices) for (col in 0 until MAP_COLS) {
            val id = MAP_KEY[MAP_ROWS[r][col]] ?: continue
            val x = ox + col * cell
            val y = oy + r * cell
            if (districtAt(col + 1, r) != id) drawRect(c.border, Offset(x + cell - line / 2f, y), Size(line, cell + line / 2f))
            if (districtAt(col - 1, r) != id) drawRect(c.border, Offset(x - line / 2f, y), Size(line, cell + line / 2f))
            if (districtAt(col, r + 1) != id) drawRect(c.border, Offset(x, y + cell - line / 2f), Size(cell + line / 2f, line))
            if (districtAt(col, r - 1) != id) drawRect(c.border, Offset(x, y - line / 2f), Size(cell + line / 2f, line))
        }
        // 地標
        LANDMARKS.forEach { (id, sprite) ->
            val (cx, cy) = CENTROIDS[id] ?: return@forEach
            val h = if (sprite.height > 16) cell * 2.6f else cell * 1.8f
            val w = h * sprite.width / sprite.height
            val left = ox + cx * cell - w / 2f
            val top = oy + (cy - 1.0f) * cell - h * 0.75f
            val px = w / sprite.width
            for (yy in 0 until sprite.height) {
                val row = sprite.rows[yy]
                for (xx in row.indices) {
                    val ch = row[xx]
                    if (ch == '.') continue
                    val col = sprite.palette[ch] ?: Color(0xFF22201E)
                    drawRect(col, Offset(left + xx * px, top + yy * px), Size(px + 0.3f, px + 0.3f))
                }
            }
        }
        // 文字標籤（區名＋氣溫）
        CENTROIDS.forEach { (id, pos) ->
            val name = districtShortName(id, lang)
            val layout = textMeasurer.measure(name, labelStyle)
            val x = ox + pos.first * cell - layout.size.width / 2f
            val y = oy + pos.second * cell - layout.size.height / 2f + cell * 0.35f
            drawRect(c.surface.copy(alpha = 0.85f), Offset(x - 3f, y - 1f), Size(layout.size.width + 6f, layout.size.height + 2f))
            drawText(layout, topLeft = Offset(x, y))
            val t = weather[id]?.temperature
            if (t != null) {
                val tl = textMeasurer.measure("${t.roundToInt()}°", tempStyle)
                val tx = ox + pos.first * cell - tl.size.width / 2f
                val ty = y + layout.size.height + 2f
                drawRect(c.text, Offset(tx - 2f, ty - 1f), Size(tl.size.width + 4f, tl.size.height + 2f))
                drawText(textMeasurer.measure("${t.roundToInt()}°", tempStyle.copy(color = c.bg)), topLeft = Offset(tx, ty))
            }
        }
    }
}

/** 地圖用簡短區名：信義 / Xinyi */
fun districtShortName(id: String, lang: Lang): String {
    val full = districtName(id, lang)
    return if (lang == Lang.ZH) full.removeSuffix("區") else full.removeSuffix(" Dist.")
}
