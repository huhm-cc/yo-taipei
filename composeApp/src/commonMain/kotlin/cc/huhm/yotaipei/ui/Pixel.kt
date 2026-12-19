package cc.huhm.yotaipei

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// ======================================================================
//  像素繪圖工具：階梯直角框、硬邊陰影、抖動紋理、像素階梯漸層
// ======================================================================

/** 畫「缺角」矩形：四個角各缺 step 大小的方塊，形成 16-bit 階梯直角 */
fun DrawScope.drawNotchedRect(color: Color, x: Float, y: Float, w: Float, h: Float, step: Float) {
    if (w <= 0f || h <= 0f) return
    val s = step.coerceAtMost(minOf(w, h) / 2f)
    drawRect(color, Offset(x + s, y), Size(w - 2 * s, h))
    drawRect(color, Offset(x, y + s), Size(w, h - 2 * s))
}

/**
 * 9-slice 階梯像素框：硬邊陰影 → 深色外框 → 內部填色。
 * 所有角都是 0.dp 銳利直角搭配 1 格階梯缺角（不使用圓角、軟陰影或漸層）。
 */
fun Modifier.pixelFrame(
    fill: Color,
    border: Color,
    shadow: Color?,
    borderWidth: Dp = 3.dp,
    shadowOffset: Dp = 4.dp,
): Modifier = this.drawBehind {
    val b = borderWidth.toPx()
    val s = shadowOffset.toPx()
    val w = size.width
    val h = size.height
    if (shadow != null && s > 0.5f) drawNotchedRect(shadow, s, s, w, h, b)
    drawNotchedRect(border, 0f, 0f, w, h, b)
    drawRect(fill, Offset(b, b), Size(w - 2 * b, h - 2 * b))
    // 左上高光 1 格，營造掌機按鍵的立體感
    val hl = if (fill.luminanceApprox() > 0.5f) Color.White.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.10f)
    drawRect(hl, Offset(b, b), Size((w - 2 * b).coerceAtLeast(0f), (b * 0.67f)))
}

/** 簡單亮度估算（避免依賴 luminance() 的版本差異） */
fun Color.luminanceApprox(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

/** 1-bit 抖動（dithering）點陣背景，點陣只在尺寸改變時重算 */
fun Modifier.ditherBackground(base: Color, dot: Color, cell: Dp = 2.dp, spacing: Int = 4): Modifier = this.drawWithCache {
    val c = cell.toPx().coerceAtLeast(1f)
    val step = c * spacing
    val path = Path()
    var y = 0f
    var row = 0
    while (y < size.height) {
        var x = if (row % 2 == 0) 0f else step / 2f
        while (x < size.width) {
            path.addRect(Rect(x, y, x + c, y + c))
            x += step
        }
        y += step / 2f
        row++
    }
    onDrawBehind {
        drawRect(base)
        drawPath(path, dot)
    }
}

/** 像素階梯漸層：純色條帶由上往下，越往下越窄，條帶交界加上抖動點 */
fun DrawScope.drawSteppedBands(colors: List<Color>, cell: Float) {
    if (colors.isEmpty()) return
    val total = size.height
    // 條帶高度依比例 4:3:2:1...
    val weights = colors.indices.map { (colors.size - it).toFloat() }
    val sum = weights.sum()
    var y = 0f
    colors.forEachIndexed { i, color ->
        val h = if (i == colors.lastIndex) total - y else (total * weights[i] / sum)
        drawRect(color, Offset(0f, y), Size(size.width, h))
        // 交界處的 2×2 抖動
        if (i < colors.lastIndex) {
            val next = colors[i + 1]
            var x = 0f
            var k = 0
            val edge = y + h - cell
            while (x < size.width) {
                if (k % 2 == 0) drawRect(next, Offset(x, edge), Size(cell, cell))
                x += cell
                k++
            }
        }
        y += h
    }
}

/** 天際線像素橫幅（日間晴空 / 夜間燈火），含原創像素台北 101 剪影 */
@Composable
fun PixelSkyline(modifier: Modifier = Modifier, height: Dp = 96.dp, tick: Int = 0) {
    val c = Yo.colors
    Box(modifier.fillMaxWidth().height(height)) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val cell = (size.height / 24f).coerceAtLeast(2f)
            drawSteppedBands(listOf(c.skyTop, c.skyMid, c.skyLow), cell)
            val cols = (size.width / cell).toInt() + 1
            // 雲或星星
            if (!c.isDark) {
                val cloud = Color(0xFFFFFCF3)
                for (k in 0 until 3) {
                    val cx = ((k * 23 + tick / 2) % (cols + 12)) - 6
                    val cy = 3 + k * 4
                    for (dx in 0 until 6) drawRect(cloud, Offset((cx + dx) * cell, cy * cell), Size(cell, cell))
                    for (dx in 1 until 5) drawRect(cloud, Offset((cx + dx) * cell, (cy - 1) * cell), Size(cell, cell))
                }
            } else {
                val star = Color(0xFFF3E7D0)
                for (k in 0 until cols step 7) {
                    val on = (k + tick) % 3 != 0
                    if (on) drawRect(star, Offset(k * cell, ((k * 5) % 9 + 1) * cell), Size(cell, cell))
                }
            }
            // 城市剪影
            val ground = if (c.isDark) Color(0xFF0C0B0A) else Color(0xFF22201E)
            val windowOn = if (c.isDark) Color(0xFFF08A24) else Color(0xFFE8A817)
            val rowsTotal = (size.height / cell).toInt()
            var x = 0
            var seed = 7
            while (x < cols) {
                seed = (seed * 37 + 11) % 101
                val w = 3 + seed % 4
                val h = 5 + seed % 9
                for (dx in 0 until w) for (dy in 0 until h) {
                    drawRect(ground, Offset((x + dx) * cell, (rowsTotal - dy - 1) * cell), Size(cell + 0.5f, cell + 0.5f))
                }
                // 窗戶
                for (dy in 2 until h - 1 step 2) for (dx in 1 until w - 1 step 2) {
                    if ((dx + dy + seed + tick / 4) % 3 == 0) {
                        drawRect(windowOn, Offset((x + dx) * cell, (rowsTotal - dy - 1) * cell), Size(cell, cell))
                    }
                }
                x += w + 1
            }
            // 台北 101 剪影（置中偏右）
            val bx = (cols * 0.68f).toInt()
            val tower = listOf(0 to 22, 1 to 21, 2 to 21, 3 to 22)
            for ((dx, h) in tower) for (dy in 0 until h) {
                drawRect(ground, Offset((bx + dx) * cell, (rowsTotal - dy - 1) * cell), Size(cell + 0.5f, cell + 0.5f))
            }
            for (seg in 0 until 5) {
                val y0 = rowsTotal - 6 - seg * 3
                drawRect(ground, Offset((bx - 1) * cell, y0 * cell), Size(cell * 6, cell))
                drawRect(windowOn, Offset((bx + 1) * cell, (y0 + 1) * cell), Size(cell, cell))
            }
            for (dy in 0 until 4) drawRect(ground, Offset((bx + 1) * cell, (rowsTotal - 23 - dy) * cell), Size(cell, cell))
            if (tick % 2 == 0) drawRect(c.accent, Offset((bx + 1) * cell, (rowsTotal - 27) * cell), Size(cell, cell))
        }
    }
}

/** 像素分隔線（虛線方塊） */
@Composable
fun PixelDivider(modifier: Modifier = Modifier, color: Color = Yo.colors.border) {
    Box(
        modifier.fillMaxWidth().height(4.dp).drawBehind {
            val cell = 4.dp.toPx()
            var x = 0f
            var i = 0
            while (x < size.width) {
                if (i % 2 == 0) drawRect(color, Offset(x, 0f), Size(cell, cell / 2))
                x += cell
                i++
            }
        },
    )
}
