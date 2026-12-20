package cc.huhm.yotaipei.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.min

/**
 * 階梯直角：四個角用 [steps] 格方塊做出 16-bit 的缺角，取代所有圓角。
 */
class PixelShape(private val step: Dp, private val steps: Int = 1) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return Outline.Rectangle(size.toRect())
        val n = steps.coerceAtLeast(1)
        val s = with(density) { step.toPx() }.coerceAtMost(min(w, h) / (2f * n))
        val corner = ArrayList<Offset>()
        // 左上角：由左邊 (0, n·s) 走階梯到上邊 (n·s, 0)
        for (i in 0 until n) {
            corner += Offset(i * s, (n - i) * s)
            corner += Offset(i * s, (n - i - 1) * s)
        }
        corner += Offset(n * s, 0f)
        val path = Path()
        var first = true
        fun add(p: Offset) {
            if (first) { path.moveTo(p.x, p.y); first = false } else path.lineTo(p.x, p.y)
        }
        corner.forEach { add(it) }                                // 左上
        corner.forEach { add(Offset(w - it.y, it.x)) }            // 右上
        corner.forEach { add(Offset(w - it.x, h - it.y)) }        // 右下
        corner.forEach { add(Offset(it.y, h - it.x)) }            // 左下
        path.close()
        return Outline.Generic(path)
    }

    private fun Size.toRect() = androidx.compose.ui.geometry.Rect(Offset.Zero, this)
}

val PixelCard = PixelShape(4.dp)
val PixelControl = PixelShape(3.dp)
val PixelSmall = PixelShape(2.dp)
val PixelRound = PixelShape(3.dp, 3)

/** 硬邊陰影：同形狀往右下平移，不模糊。放在 clip 之前。 */
fun Modifier.hardShadow(shape: Shape, color: Color, offset: Dp = 4.dp): Modifier = this.drawBehind {
    val o = offset.toPx()
    val outline = shape.createOutline(size, layoutDirection, this)
    translate(o, o) { drawOutline(outline, color) }
}

/** 向量圖示 → 16×16 點陣：先畫 64×64 再 4×4 取覆蓋率，得到銳利的像素格 */
private object PixelIconCache {
    val grids = HashMap<ImageVector, BooleanArray>()
}

private const val GRID = 16
private const val SUPER = 4

@Composable
fun Icon(icon: ImageVector, contentDescription: String?, modifier: Modifier = Modifier, tint: Color = androidx.compose.material3.LocalContentColor.current) {
    val painter = rememberVectorPainter(icon)
    val grid = remember(icon) {
        PixelIconCache.grids.getOrPut(icon) {
            val px = GRID * SUPER
            val bmp = ImageBitmap(px, px)
            val canvas = androidx.compose.ui.graphics.Canvas(bmp)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, Size(px.toFloat(), px.toFloat())) {
                with(painter) { draw(Size(px.toFloat(), px.toFloat()), colorFilter = ColorFilter.tint(Color.Black)) }
            }
            val buf = IntArray(px * px)
            bmp.readPixels(buf, 0, 0, px, px)
            BooleanArray(GRID * GRID) { idx ->
                val gx = idx % GRID
                val gy = idx / GRID
                var sum = 0
                for (dy in 0 until SUPER) for (dx in 0 until SUPER) {
                    sum += (buf[(gy * SUPER + dy) * px + gx * SUPER + dx] ushr 24) and 0xFF
                }
                sum / (SUPER * SUPER) > 92
            }
        }
    }
    val sem = if (contentDescription != null) Modifier.semantics { this.contentDescription = contentDescription } else Modifier
    Canvas(modifier.size(24.dp).then(sem)) {
        val cell = min(size.width, size.height) / GRID
        val ox = (size.width - cell * GRID) / 2f
        val oy = (size.height - cell * GRID) / 2f
        for (i in grid.indices) {
            if (grid[i]) drawRect(tint, Offset(ox + (i % GRID) * cell, oy + (i / GRID) * cell), Size(cell + 0.4f, cell + 0.4f))
        }
    }
}

/** 天際線橫幅：日間晴空／夜間燈火，含台北 101 剪影 */
@Composable
fun PixelSkyline(modifier: Modifier = Modifier, height: Dp = 72.dp, tick: Int = 0) {
    val c = Yo.colors
    Box(modifier.fillMaxWidth().height(height)) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val cell = (size.height / 24f).coerceAtLeast(2f)
            val bands = listOf(c.skyTop, c.skyMid, c.skyLow)
            var y = 0f
            bands.forEachIndexed { i, color ->
                val bh = if (i == bands.lastIndex) size.height - y else size.height * (3 - i) / 6f
                drawRect(color, Offset(0f, y), Size(size.width, bh))
                if (i < bands.lastIndex) {
                    var x = 0f
                    var k = 0
                    while (x < size.width) {
                        if (k % 2 == 0) drawRect(bands[i + 1], Offset(x, y + bh - cell), Size(cell, cell))
                        x += cell; k++
                    }
                }
                y += bh
            }
            val cols = (size.width / cell).toInt() + 1
            val rows = (size.height / cell).toInt()
            if (!c.dark) {
                val cloud = Color(0xFFFFFCF3)
                for (k in 0 until 3) {
                    val cx = ((k * 23 + tick / 2) % (cols + 12)) - 6
                    val cy = 3 + k * 4
                    for (dx in 0 until 6) drawRect(cloud, Offset((cx + dx) * cell, cy * cell), Size(cell, cell))
                    for (dx in 1 until 5) drawRect(cloud, Offset((cx + dx) * cell, (cy - 1) * cell), Size(cell, cell))
                }
            } else {
                val star = Color(0xFFF3E7D0)
                for (k in 0 until cols step 7) if ((k + tick) % 3 != 0) drawRect(star, Offset(k * cell, ((k * 5) % 9 + 1) * cell), Size(cell, cell))
            }
            val ground = if (c.dark) Color(0xFF0C0B0A) else Color(0xFF22201E)
            val lit = if (c.dark) Color(0xFFF08A24) else Color(0xFFE8A817)
            var x = 0
            var seed = 7
            while (x < cols) {
                seed = (seed * 37 + 11) % 101
                val bw = 3 + seed % 4
                val bh = 4 + seed % 8
                for (dx in 0 until bw) for (dy in 0 until bh) drawRect(ground, Offset((x + dx) * cell, (rows - dy - 1) * cell), Size(cell + 0.5f, cell + 0.5f))
                for (dy in 2 until bh - 1 step 2) for (dx in 1 until bw - 1 step 2) {
                    if ((dx + dy + seed + tick / 4) % 3 == 0) drawRect(lit, Offset((x + dx) * cell, (rows - dy - 1) * cell), Size(cell, cell))
                }
                x += bw + 1
            }
            val bx = (cols * 0.7f).toInt()
            for ((dx, th) in listOf(0 to 19, 1 to 18, 2 to 18, 3 to 19)) for (dy in 0 until th) {
                drawRect(ground, Offset((bx + dx) * cell, (rows - dy - 1) * cell), Size(cell + 0.5f, cell + 0.5f))
            }
            for (seg in 0 until 4) {
                val y0 = rows - 6 - seg * 3
                drawRect(ground, Offset((bx - 1) * cell, y0 * cell), Size(cell * 6, cell))
                drawRect(lit, Offset((bx + 1) * cell, (y0 + 1) * cell), Size(cell, cell))
            }
            for (dy in 0 until 3) drawRect(ground, Offset((bx + 1) * cell, (rows - 20 - dy) * cell), Size(cell, cell))
            if (tick % 2 == 0) drawRect(c.accent, Offset((bx + 1) * cell, (rows - 23) * cell), Size(cell, cell))
        }
    }
}

/** 像素虛線分隔 */
@Composable
fun PixelDivider(modifier: Modifier = Modifier, color: Color = Yo.colors.ink.copy(alpha = 0.35f)) {
    Box(
        modifier.fillMaxWidth().height(2.dp).drawBehind {
            val cell = 4.dp.toPx()
            var x = 0f
            var i = 0
            while (x < size.width) {
                if (i % 2 == 0) drawRect(color, Offset(x, 0f), Size(cell, size.height))
                x += cell; i++
            }
        },
    )
}

/** 帶框與硬邊陰影的天際線橫幅，雲與窗燈會慢慢動 */
@Composable
fun SkylineBanner(modifier: Modifier = Modifier, height: Dp = 72.dp) {
    val c = Yo.colors
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) { kotlinx.coroutines.delay(700); tick++ }
    }
    Box(
        modifier.fillMaxWidth()
            .hardShadow(PixelCard, c.shadow, 4.dp)
            .clip(PixelCard),
    ) {
        PixelSkyline(height = height, tick = tick)
        Box(Modifier.matchParentSize().border(2.dp, c.ink, PixelCard))
    }
}

private val BADGE = listOf(
    "..11111..",
    ".1111111.",
    "111111121",
    "111111211",
    "121112111",
    "112121111",
    ".1121111.",
    ".1111111.",
    "..11111..",
)

/** 藍勾勾：官方與認證帳號 */
@Composable
fun VerifiedBadge(size: Dp = 14.dp, modifier: Modifier = Modifier) {
    val blue = Color(0xFF2E75B6)
    val white = Color(0xFFFFFCF3)
    Canvas(modifier.size(size).semantics { contentDescription = "verified" }) {
        val cell = this.size.minDimension / 9f
        BADGE.forEachIndexed { y, row ->
            row.forEachIndexed { x, ch ->
                val col = when (ch) { '1' -> blue; '2' -> white; else -> null }
                if (col != null) drawRect(col, Offset(x * cell, y * cell), Size(cell + 0.4f, cell + 0.4f))
            }
        }
    }
}

/** 名字＋藍勾勾 */
@Composable
fun NameWithBadge(
    name: String,
    verified: Boolean,
    style: androidx.compose.ui.text.TextStyle = Yo.type.bodyStrong,
    color: Color = Yo.colors.text,
    modifier: Modifier = Modifier,
) {
    androidx.compose.foundation.layout.Row(modifier, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        androidx.compose.material3.Text(
            name, style = style, color = color, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (verified) {
            androidx.compose.foundation.layout.Spacer(Modifier.size(4.dp))
            VerifiedBadge(if (style.fontSize.value >= 24f) 20.dp else 14.dp)
        }
    }
}


private val LOGO = listOf(
    "...kkkkkkkkkkkkkkkkkk...",
    "..krrrrrrrryrrrrrrrrrk..",
    ".krrrrrrrrrkrrrrrrrrrrk.",
    "krrrrrrrrrrkkrrrrrrrrrrk",
    "krrrrrrrrrrkkrrrrrcrrrrk",
    "krrrrrrrrrrkkrrrrcccrrrk",
    "krrrrrrrrrkkkkrrcccccrrk",
    "krrrrcrrrkkyykkrrrrrrrrk",
    "krrrcccrrrkkkkrrrrrrrrrk",
    "krrcccccrkkyykkrrrrrrrrk",
    "krrrrrrrrrkkkkrrrrrrrrrk",
    "krrrrrrrrkkyykkrrrrrrrrk",
    "krrrrrrrrrkkkkrrrrrrrrrk",
    "krrrrrrrrkkyykkrrrrrrrrk",
    "krrrrrrrrrkkkkrrrrrrrrrk",
    "krrrrrrrrkkyykkrrrrrrrrk",
    "krrrrrrrrrkkkkrrrrrrrrrk",
    "krrrrrrrrkkkkkkrrrrrrrrk",
    "krrcccccrkkkkkkrcccccrrk",
    "kcccccccccccccccccccccck",
    "kcccccccccccccccccccccck",
    ".kcccccccccccccccccccck.",
    "..kcccccccccccccccccck..",
    "...kkkkkkkkkkkkkkkkkk...",
)

/** 遊台北 logo：像素台北 101（磚紅底、炭黑框） */
@Composable
fun LogoMark(size: Dp = 32.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size).semantics { contentDescription = "遊台北" }) {
        val cell = this.size.minDimension / 24f
        LOGO.forEachIndexed { y, row ->
            row.forEachIndexed { x, ch ->
                val col = when (ch) {
                    'r' -> Color(0xFFC85A32)
                    'k' -> Color(0xFF22201E)
                    'c' -> Color(0xFFFFFCF3)
                    'y' -> Color(0xFFE8A817)
                    else -> null
                }
                if (col != null) drawRect(col, Offset(x * cell, y * cell), Size(cell + 0.4f, cell + 0.4f))
            }
        }
    }
}

/** logo＋「遊台北」字樣 */
@Composable
fun LogoLockup(size: Dp = 32.dp, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.Row(modifier, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        LogoMark(size)
        androidx.compose.foundation.layout.Spacer(Modifier.size(10.dp))
        androidx.compose.material3.Text("遊台北", style = if (size >= 48.dp) Yo.type.display else Yo.type.title, color = Yo.colors.text)
    }
}
