package cc.huhm.yotaipei

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

// ======================================================================
//  原創 16×16 / 12×12 像素圖示與台北地標（全部以字元點陣定義，Canvas 逐格繪製）
//  '.' 透明、'#' 使用 tint（目前文字色），其餘字元查調色盤
// ======================================================================

class Sprite(val rows: List<String>, val palette: Map<Char, Color> = emptyMap()) {
    val width: Int = rows.maxOf { it.length }
    val height: Int = rows.size
}

private val K = Color(0xFF22201E)

private fun sp(palette: Map<Char, Color>, vararg rows: String) = Sprite(rows.toList(), palette)
private fun ic(vararg rows: String) = Sprite(rows.toList())

fun DrawScope.drawSprite(
    sprite: Sprite,
    tint: Color,
    overrides: Map<Char, Color> = emptyMap(),
    alpha: Float = 1f,
    offsetCellsX: Int = 0,
    offsetCellsY: Int = 0,
) {
    val px = minOf(size.width / sprite.width, size.height / sprite.height)
    if (px <= 0f) return
    val ox = (size.width - px * sprite.width) / 2f + offsetCellsX * px
    val oy = (size.height - px * sprite.height) / 2f + offsetCellsY * px
    for (y in 0 until sprite.height) {
        val row = sprite.rows[y]
        for (x in row.indices) {
            val ch = row[x]
            if (ch == '.' || ch == ' ') continue
            val color = overrides[ch] ?: if (ch == '#') tint else sprite.palette[ch] ?: K
            drawRect(color.copy(alpha = color.alpha * alpha), Offset(ox + x * px, oy + y * px), Size(px + 0.35f, px + 0.35f))
        }
    }
}

@Composable
fun PixelSprite(
    sprite: Sprite,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    tint: Color = LocalContentColor.current,
    overrides: Map<Char, Color> = emptyMap(),
    alpha: Float = 1f,
) {
    Canvas(modifier.size(size)) { drawSprite(sprite, tint, overrides, alpha) }
}

@Composable
fun PixelIcon(icon: Sprite, modifier: Modifier = Modifier, size: Dp = 20.dp, tint: Color = LocalContentColor.current) {
    PixelSprite(icon, modifier, size, tint)
}

// ---------------------------------------------------------------------
//  單色 12×12 介面圖示
// ---------------------------------------------------------------------
object PixelIcons {
    val Map = ic(
        "....####....",
        "...######...",
        "..###..###..",
        "..###..###..",
        "...######...",
        "....####....",
        ".....##.....",
        ".##.....##..",
        "#..##.##..#.",
        "#....#....#.",
        "############",
        "............",
    )
    val Feed = ic(
        "############",
        "#..........#",
        "#.##.......#",
        "#.##....#..#",
        "#......###.#",
        "#..#..######",
        "#.###.######",
        "############",
        "#..........#",
        "#..........#",
        "############",
        "............",
    )
    val Ai = ic(
        ".....##.....",
        ".....##.....",
        "..########..",
        ".#........#.",
        ".#.##..##.#.",
        ".#.##..##.#.",
        "##........##",
        "##.######.##",
        ".#........#.",
        "..########..",
        "...#....#...",
        "..###..###..",
    )
    val Train = ic(
        "..########..",
        ".#........#.",
        ".#.##..##.#.",
        ".#.##..##.#.",
        ".#........#.",
        ".##########.",
        ".#.#....#.#.",
        ".#........#.",
        "..########..",
        "...#....#...",
        "..#......#..",
        ".#........#.",
    )
    val Ticket = ic(
        "............",
        "............",
        "############",
        "#....#.....#",
        "#.##.......#",
        "..##.#.###..",
        "..##.#.###..",
        "#.##.......#",
        "#....#.....#",
        "############",
        "............",
        "............",
    )
    val Heart = ic(
        "............",
        "..##....##..",
        ".####..####.",
        "############",
        "############",
        "############",
        ".##########.",
        "..########..",
        "...######...",
        "....####....",
        ".....##.....",
        "............",
    )
    val HeartOutline = ic(
        "............",
        "..##....##..",
        ".#..#..#..#.",
        "#....##....#",
        "#..........#",
        "#..........#",
        ".#........#.",
        "..#......#..",
        "...#....#...",
        "....#..#....",
        ".....##.....",
        "............",
    )
    val Comment = ic(
        "............",
        ".##########.",
        "#..........#",
        "#.########.#",
        "#..........#",
        "#.######...#",
        "#..........#",
        ".##########.",
        "..##........",
        ".#..........",
        "............",
        "............",
    )
    val Pin = ic(
        "...######...",
        "..##....##..",
        ".##..##..##.",
        ".##.####.##.",
        ".##..##..##.",
        "..##....##..",
        "...##..##...",
        "....####....",
        ".....##.....",
        "............",
        "..########..",
        "............",
    )
    val Clock = ic(
        "...######...",
        "..#......#..",
        ".#...#....#.",
        "#....#.....#",
        "#....#.....#",
        "#....####..#",
        "#..........#",
        "#..........#",
        ".#........#.",
        "..#......#..",
        "...######...",
        "............",
    )
    val Bus = ic(
        ".##########.",
        "#..........#",
        "#.###..###.#",
        "#.###..###.#",
        "#..........#",
        "############",
        "#..........#",
        "#.##....##.#",
        "#..........#",
        "############",
        ".##......##.",
        "............",
    )
    val Bike = ic(
        "............",
        "........##..",
        "....#....#..",
        "....#####...",
        "...#....#...",
        ".###...###..",
        "#...#.#...#.",
        "#...###...#.",
        "#...#.#...#.",
        ".###...###..",
        "............",
        "............",
    )
    val Search = ic(
        "..####......",
        ".#....#.....",
        "#......#....",
        "#......#....",
        "#......#....",
        ".#....#.....",
        "..####.#....",
        ".......##...",
        "........##..",
        ".........##.",
        "..........##",
        "............",
    )
    val Gear = ic(
        ".....##.....",
        "..#.####.#..",
        ".##########.",
        "..###..###..",
        ".###....###.",
        "####....####",
        "####....####",
        ".###....###.",
        "..###..###..",
        ".##########.",
        "..#.####.#..",
        ".....##.....",
    )
    val Globe = ic(
        "...######...",
        "..#..##..#..",
        ".#..#..#..#.",
        "#...#..#...#",
        "############",
        "#...#..#...#",
        "#...#..#...#",
        "############",
        "#...#..#...#",
        ".#..#..#..#.",
        "..#..##..#..",
        "...######...",
    )
    val Sun = ic(
        ".....##.....",
        ".#...##...#.",
        "..#......#..",
        "....####....",
        "...######...",
        "##.######.##",
        "##.######.##",
        "...######...",
        "....####....",
        "..#......#..",
        ".#...##...#.",
        ".....##.....",
    )
    val Moon = ic(
        "....####....",
        "..###.......",
        ".###........",
        ".##.........",
        "###.........",
        "###.........",
        "###.........",
        "###........#",
        ".###......##",
        ".#####..###.",
        "..########..",
        "....####....",
    )
    val Plus = ic(
        "............",
        "............",
        ".....##.....",
        ".....##.....",
        ".....##.....",
        ".##########.",
        ".##########.",
        ".....##.....",
        ".....##.....",
        ".....##.....",
        "............",
        "............",
    )
    val Back = ic(
        "............",
        "............",
        "....#.......",
        "...##.......",
        "..###.......",
        ".##########.",
        ".##########.",
        "..###.......",
        "...##.......",
        "....#.......",
        "............",
        "............",
    )
    val Close = ic(
        "............",
        ".##......##.",
        ".###....###.",
        "..###..###..",
        "...######...",
        "....####....",
        "....####....",
        "...######...",
        "..###..###..",
        ".###....###.",
        ".##......##.",
        "............",
    )
    val Up = ic(
        "............",
        "............",
        ".....##.....",
        "....####....",
        "...######...",
        "..########..",
        ".##########.",
        ".....##.....",
        ".....##.....",
        ".....##.....",
        "............",
        "............",
    )
    val Down = ic(
        "............",
        "............",
        ".....##.....",
        ".....##.....",
        ".....##.....",
        ".##########.",
        "..########..",
        "...######...",
        "....####....",
        ".....##.....",
        "............",
        "............",
    )
    val Swap = ic(
        "............",
        "........#...",
        "........##..",
        ".##########.",
        "........##..",
        "........#...",
        "...#........",
        "..##........",
        ".##########.",
        "..##........",
        "...#........",
        "............",
    )
    val Trash = ic(
        "....####....",
        ".##########.",
        "............",
        "..########..",
        "..#.#..#.#..",
        "..#.#..#.#..",
        "..#.#..#.#..",
        "..#.#..#.#..",
        "..#.#..#.#..",
        "..########..",
        "............",
        "............",
    )
    val Megaphone = ic(
        ".........##.",
        ".......##.#.",
        "...####...#.",
        "####......#.",
        "#.#.......#.",
        "#.#.......#.",
        "####......#.",
        "...####...#.",
        "...#.#.##.#.",
        "...###...##.",
        "............",
        "............",
    )
    val Check = ic(
        "............",
        "............",
        "............",
        "..........##",
        ".........##.",
        "........##..",
        ".##....##...",
        "..##..##....",
        "...####.....",
        "....##......",
        "............",
        "............",
    )
    val Star = ic(
        ".....##.....",
        ".....##.....",
        "....####....",
        "############",
        ".##########.",
        "..########..",
        "...######...",
        "..########..",
        "..###..###..",
        ".##......##.",
        ".#........#.",
        "............",
    )
    val Medal = ic(
        ".##......##.",
        "..##....##..",
        "...##..##...",
        "....####....",
        "...######...",
        "..##....##..",
        ".##..##..##.",
        ".##.####.##.",
        ".##..##..##.",
        "..##....##..",
        "...######...",
        "....####....",
    )
    val Phone = ic(
        "..########..",
        ".#........#.",
        ".#.######.#.",
        ".#.#....#.#.",
        ".#.#....#.#.",
        ".#.#....#.#.",
        ".#.#....#.#.",
        ".#.######.#.",
        ".#........#.",
        ".#...##...#.",
        ".#........#.",
        "..########..",
    )
    val Refresh = ic(
        "....####....",
        "..##....##.#",
        ".#........##",
        ".#.......###",
        "#...........",
        "#...........",
        "...........#",
        "...........#",
        "###.......#.",
        "##........#.",
        "#.##....##..",
        "....####....",
    )
    val Image = ic(
        "............",
        "############",
        "#..........#",
        "#.##.......#",
        "#.##.......#",
        "#.......#..#",
        "#......###.#",
        "#..#..######",
        "#.###.######",
        "############",
        "............",
        "............",
    )
    val Flag = ic(
        ".#..........",
        ".########...",
        ".#########..",
        ".##########.",
        ".#########..",
        ".########...",
        ".#..........",
        ".#..........",
        ".#..........",
        ".#..........",
        "###.........",
        "............",
    )
    val User = ic(
        "....####....",
        "...######...",
        "...######...",
        "...######...",
        "....####....",
        "............",
        "..########..",
        ".##########.",
        "############",
        "############",
        "############",
        "............",
    )
    val Rain = ic(
        "....####....",
        "..########..",
        ".##########.",
        "############",
        "............",
        ".#...#...#..",
        "#...#...#...",
        "............",
        "...#...#...#",
        "..#...#...#.",
        "............",
        "............",
    )
}

// ---------------------------------------------------------------------
//  彩色 16×16 景點 / 分類圖示與地標
// ---------------------------------------------------------------------
object PixelArt {
    private val W = Color(0xFFFFF8E7)
    private val Paper = Color(0xFFF7F3E8)
    private val Gold = Color(0xFFE8A817)
    private val Brick = Color(0xFFC85A32)
    private val Green = Color(0xFF3E8E5A)
    private val LightGreen = Color(0xFF7DBE6E)
    private val Red = Color(0xFFD94136)
    private val Orange = Color(0xFFF08A24)
    private val Sky = Color(0xFF5B95C9)
    private val SkyLight = Color(0xFF9CC3E4)
    private val Stone = Color(0xFFE9DFC9)
    private val Wood = Color(0xFF8B5A2B)
    private val Dark = Color(0xFF4E3B30)

    /** 像素台北導遊小夥伴「包仔」：戴探險帽的小籠包 */
    val Mascot = sp(
        mapOf('W' to W, 'S' to Color(0xFFE6D9BF), 'H' to Gold, 'B' to Brick, 'P' to Color(0xFFF2A08A)),
        "................",
        ".....KKKKKK.....",
        "....KHHHHHHK....",
        "....KHHHHHHK....",
        "..KKKBBBBBBKKK..",
        ".KHHHHHHHHHHHHK.",
        "..KKKKKKKKKKKK..",
        "..KWWWWWWWWWWK..",
        ".KWWKWWWWWWKWWK.",
        ".KWWKWWWWWWKWWK.",
        ".KWPWWWKKWWWPWK.",
        ".KWWWWWWWWWWWWK.",
        ".KSWWWWWWWWWWSK.",
        "..KSSWWWWWWSSK..",
        "...KKKKKKKKKK...",
        "................",
    )
    val MascotBlink = sp(
        Mascot.palette,
        "................",
        ".....KKKKKK.....",
        "....KHHHHHHK....",
        "....KHHHHHHK....",
        "..KKKBBBBBBKKK..",
        ".KHHHHHHHHHHHHK.",
        "..KKKKKKKKKKKK..",
        "..KWWWWWWWWWWK..",
        ".KWWWWWWWWWWWWK.",
        ".KWWKWWWWWWKWWK.",
        ".KWPWWWKKWWWPWK.",
        ".KWWWWWWWWWWWWK.",
        ".KSWWWWWWWWWWSK.",
        "..KSSWWWWWWSSK..",
        "...KKKKKKKKKK...",
        "................",
    )

    val Tower101 = sp(
        mapOf('G' to Color(0xFF5FA88A), 'L' to Color(0xFFA8D5BF), 'Y' to Gold),
        ".......KK.......",
        ".......KK.......",
        ".......KK.......",
        "......KYYK......",
        "......KGGK......",
        ".....KGLGGK.....",
        ".....KKKKKK.....",
        ".....KGLGGK.....",
        "....KGGLGGGK....",
        "....KKKKKKKK....",
        ".....KGLGGK.....",
        "....KGGLGGGK....",
        "....KKKKKKKK....",
        ".....KGLGGK.....",
        "....KGGLGGGK....",
        "....KKKKKKKK....",
        ".....KGLGGK.....",
        "....KGGLGGGK....",
        "....KKKKKKKK....",
        "....KGGLGGGK....",
        "...KGGGLLGGGK...",
        "...KGGGLLGGGK...",
        "..KKKKKKKKKKKK..",
        "................",
    )

    val NorthGate = sp(
        mapOf('R' to Color(0xFF5A4336), 'O' to Brick, 'S' to Color(0xFFB9AE9A)),
        "................",
        "....KKKKKKKK....",
        "..KKRRRRRRRRKK..",
        ".KRRRRRRRRRRRRK.",
        "KKKKKKKKKKKKKKKK",
        "..KOOOOOOOOOOK..",
        "..KOKKOOOOKKOK..",
        "..KOOOOOOOOOOK..",
        ".KKKKKKKKKKKKKK.",
        ".KSSSSSSSSSSSSK.",
        ".KSSSSKKKKSSSSK.",
        ".KSSSK....KSSSK.",
        ".KSSSK....KSSSK.",
        ".KSSSK....KSSSK.",
        ".KKKKK....KKKKK.",
        "................",
    )

    val RedHouse = sp(
        mapOf('B' to Brick, 'D' to Color(0xFF9A3F22), 'W' to Paper, 'R' to Color(0xFF6B2E1A)),
        "................",
        ".......KK.......",
        "......KRRK......",
        ".....KRRRRK.....",
        "....KKKKKKKK....",
        "....KBWBBWBK....",
        "....KBBBBBBK....",
        "..KKKKKKKKKKKK..",
        "..KBDBBDDBBDBK..",
        "..KBWBBWWBBWBK..",
        "..KBWBBWWBBWBK..",
        "..KBDBBBBBBDBK..",
        "..KBBBBKKBBBBK..",
        "..KBBBBKKBBBBK..",
        ".KKKKKKKKKKKKKK.",
        "................",
    )

    val Gondola = sp(
        mapOf('G' to Green, 'W' to Paper, 'T' to LightGreen, 'D' to Green),
        "KK..............",
        "..KK............",
        "....KK..........",
        "......KK........",
        "........KK......",
        ".......K..KK....",
        "......KKK...KK..",
        ".....KGGGK....KK",
        "....KGWWWGK.....",
        "....KGWWWGK.....",
        "....KGGGGGK.....",
        ".....KKKKK......",
        "................",
        ".TT.........TT..",
        "TTTT.......TTTTT",
        "TDTTTTTTTTTTTDTT",
    )

    val Temple = sp(
        mapOf('R' to Red, 'Y' to Gold, 'W' to Paper, 'S' to Stone),
        "................",
        ".K............K.",
        ".KK..KKKKKK..KK.",
        "..KRRRRRRRRRRK..",
        ".KKKKKKKKKKKKKK.",
        "...KYYYYYYYYK...",
        "...KRRRRRRRRK...",
        "...KRWWRRWWRK...",
        "...KRWWRRWWRK...",
        "...KRRRKKRRRK...",
        "..KKRRRKKRRRKK..",
        ".KSSSSSSSSSSSSK.",
        ".KKKKKKKKKKKKKK.",
        "................",
        "................",
        "................",
    )

    val Museum = sp(
        mapOf('S' to Stone),
        "................",
        ".......KK.......",
        ".....KKSSKK.....",
        "...KKSSSSSSKK...",
        ".KKSSSSSSSSSSKK.",
        ".KKKKKKKKKKKKKK.",
        "..KSSKKSSKKSSK..",
        "..KSSKKSSKKSSK..",
        "..KSSKKSSKKSSK..",
        "..KSSKKSSKKSSK..",
        "..KSSKKSSKKSSK..",
        ".KKKKKKKKKKKKKK.",
        "KSSSSSSSSSSSSSSK",
        "KKKKKKKKKKKKKKKK",
        "................",
        "................",
    )

    val Park = sp(
        mapOf('G' to Green, 'L' to LightGreen, 'T' to Wood),
        "................",
        "......KKKK......",
        "....KKGGGGKK....",
        "...KGGGLGGGGK...",
        "..KGGLGGGGLGGK..",
        "..KGGGGGGGGGGK..",
        "..KGLGGGGGGLGK..",
        "...KGGGGLGGGK...",
        "....KKGGGGKK....",
        "......KTTK......",
        "......KTTK......",
        "......KTTK......",
        "....KKKTTKKK....",
        "..KKLLLLLLLLKK..",
        "..KKKKKKKKKKKK..",
        "................",
    )

    val Mountain = sp(
        mapOf('G' to Green, 'L' to LightGreen, 'W' to Paper),
        "................",
        "................",
        "................",
        ".....KK.........",
        "....KWWK........",
        "...KWWGGK..KK...",
        "...KGGGGGKKGGK..",
        "..KGGLGGGGKGGGK.",
        "..KGGGGGLGGGGGK.",
        ".KGLGGGGGGGLGGGK",
        ".KGGGGGGGGGGGGGK",
        "KGGGGLGGGGGGGLGK",
        "KKKKKKKKKKKKKKKK",
        "................",
        "................",
        "................",
    )

    val Lantern = sp(
        mapOf('R' to Red, 'Y' to Gold, 'O' to Orange),
        ".......KK.......",
        ".......KK.......",
        ".....KKKKKK.....",
        "....KYYYYYYK....",
        "...KRRRRRRRRK...",
        "..KRRORRRRORRK..",
        "..KRRRRRRRRRRK..",
        "..KRRORRRRORRK..",
        "..KRRRRRRRRRRK..",
        "...KRRRRRRRRK...",
        "....KYYYYYYK....",
        ".....KKKKKK.....",
        ".......YY.......",
        "......Y..Y......",
        ".......YY.......",
        "................",
    )

    val Noodle = sp(
        mapOf('Y' to Gold, 'W' to W, 'R' to Brick),
        "................",
        "....K..K........",
        ".....K..K.......",
        "......K..K......",
        ".......K..K.....",
        "..KKKKKKKKKKKK..",
        ".KYWYWYWYWYWYWK.",
        ".KRRRRRRRRRRRRK.",
        "..KRRWRRRRWRRK..",
        "...KRRRRRRRRK...",
        "....KKKKKKKK....",
        ".....KKKKKK.....",
        "................",
        "................",
        "................",
        "................",
    )

    val Bao = sp(
        mapOf('W' to W, 'S' to Color(0xFFE6D9BF), 'T' to Color(0xFFC9A36A), 'D' to Color(0xFF8B6A3B)),
        "................",
        "................",
        ".......KK.......",
        "......KWWK......",
        "....KKWWWWKK....",
        "...KWWSWWSWWK...",
        "..KWWWWWWWWWWK..",
        "..KWWWWWWWWWWK..",
        "..KSWWWWWWWWSK..",
        "...KKKKKKKKKK...",
        ".KTTTTTTTTTTTTK.",
        ".KTDTTDTTDTTDTK.",
        ".KTTTTTTTTTTTTK.",
        ".KKKKKKKKKKKKKK.",
        "................",
        "................",
    )

    val Tea = sp(
        mapOf('G' to Color(0xFF7FA650), 'W' to W, 'S' to Color(0xFF9B9184)),
        "................",
        ".....S..S.......",
        "......S..S......",
        ".....S..S.......",
        "................",
        "..KKKKKKKKKK....",
        "..KGGGGGGGGKKK..",
        "..KWWWWWWWWK.K..",
        "..KWWWWWWWWK.K..",
        "..KWWWWWWWWKKK..",
        "...KWWWWWWK.....",
        "....KKKKKK......",
        ".KKKKKKKKKKKK...",
        "................",
        "................",
        "................",
    )

    val Hotel = sp(
        mapOf('B' to Color(0xFFD98C3A), 'W' to Paper),
        "................",
        "...KKKKKKKKKK...",
        "...KBBBBBBBBK...",
        "...KBWBWWBWBK...",
        "...KBBBBBBBBK...",
        "...KBWBWWBWBK...",
        "...KBBBBBBBBK...",
        "...KBWBWWBWBK...",
        "...KBBBBBBBBK...",
        "...KBBBKKBBBK...",
        "...KBBBKKBBBK...",
        ".KKKKKKKKKKKKKK.",
        "................",
        "................",
        "................",
        "................",
    )

    val Bridge = sp(
        mapOf('R' to Red, '~' to Sky),
        "................",
        "................",
        "................",
        "................",
        ".....KKKKKK.....",
        "...KKRRRRRRKK...",
        "..KRRKKKKKKRRK..",
        ".KRK........KRK.",
        "KKKKKKKKKKKKKKKK",
        "KRRRRRRRRRRRRRRK",
        "KKKKKKKKKKKKKKKK",
        ".KRK........KRK.",
        ".KRK~~~~~~~~KRK.",
        "~~~~~~~~~~~~~~~~",
        "................",
        "................",
    )

    val Street = sp(
        mapOf('B' to Color(0xFFE9C9A0), 'W' to Paper, 'R' to Red, 'D' to Dark),
        "................",
        "..KKKKKKKKKKKK..",
        "..KBBBBBBBBBBK..",
        "..KBWWBBBBWWBK..",
        "..KBWWBBBBWWBK..",
        "..KBBBBBBBBBBK..",
        ".KKKKKKKKKKKKKK.",
        ".KRWRWRWRWRWRWK.",
        "..KKKKKKKKKKKK..",
        "..KBBDDDDDDBBK..",
        "..KBBDDDDDDBBK..",
        "..KBBDDDDDDBBK..",
        ".KKKKKKKKKKKKKK.",
        "................",
        "................",
        "................",
    )

    val Onsen = sp(
        mapOf('S' to Color(0xFF9B9184), 'W' to SkyLight, 'O' to Orange),
        "................",
        "...S...S...S....",
        "..S...S...S.....",
        "...S...S...S....",
        "..S...S...S.....",
        "...S...S...S....",
        "................",
        "..KKKKKKKKKKKK..",
        ".KWWWWWWWWWWWWK.",
        ".KWWOWWWWWOWWWK.",
        "..KWWWWWWWWWWK..",
        "...KKKKKKKKKK...",
        "................",
        "................",
        "................",
        "................",
    )

    val Panda = sp(
        mapOf('W' to W),
        "................",
        "..KKK......KKK..",
        ".KKKKWWWWWWKKKK.",
        ".KKWWWWWWWWWWKK.",
        "..KWWWWWWWWWWK..",
        ".KWWKKWWWWKKWWK.",
        ".KWKKWKWWKWKKWK.",
        ".KWKKKWWWWKKKWK.",
        ".KWWWWWKKWWWWWK.",
        ".KWWWWWWWWWWWWK.",
        "..KWWWKWWKWWWK..",
        "...KWWWKKWWWK...",
        "....KKKKKKKK....",
        "................",
        "................",
        "................",
    )

    val Music = sp(
        mapOf('M' to Brick),
        "................",
        "......MMMMMMMM..",
        "......MMMMMMMM..",
        "......M......M..",
        "......M......M..",
        "......M......M..",
        "......M......M..",
        "......M......M..",
        "...MMMM...MMMM..",
        "..MMMMM..MMMMM..",
        "..MMMMM..MMMMM..",
        "...MMM....MMM...",
        "................",
        "................",
        "................",
        "................",
    )

    val Library = sp(
        mapOf('W' to W, 'G' to Green),
        "................",
        "................",
        ".KKKKKKKKKKKKKK.",
        ".KWWWWWKKWWWWWK.",
        ".KWKKKWKKWKKKWK.",
        ".KWWWWWKKWWWWWK.",
        ".KWKKKWKKWKKKWK.",
        ".KWWWWWKKWWWWWK.",
        ".KWKKKWKKWKKKWK.",
        ".KWWWWWKKWWWWWK.",
        ".KKKKKKKKKKKKKK.",
        "..KGGGGGGGGGGK..",
        "..KKKKKKKKKKKK..",
        "................",
        "................",
        "................",
    )

    val Arena = sp(
        mapOf('W' to Stone, 'B' to Color(0xFFD98C3A)),
        "................",
        "................",
        "................",
        ".....KKKKKK.....",
        "...KKWWWWWWKK...",
        "..KWWWWWWWWWWK..",
        ".KWWWWWWWWWWWWK.",
        "KKKKKKKKKKKKKKKK",
        "KBBBBBBBBBBBBBBK",
        "KBWWBBWWBBWWBBBK",
        "KBBBBBBBBBBBBBBK",
        "KKKKKKKKKKKKKKKK",
        "................",
        "................",
        "................",
        "................",
    )

    val Flower = sp(
        mapOf('P' to Color(0xFFF2A08A), 'Y' to Gold, 'G' to Green),
        "................",
        "......KKKK......",
        ".....KPPPPK.....",
        "...KKKPPPPKKK...",
        "..KPPKPYYPKPPK..",
        "..KPPPYYYYPPPK..",
        "...KKKPYYPKKK...",
        ".....KPPPPK.....",
        "......KKKK......",
        ".......GK.......",
        "....KK.GK.KK....",
        "...KGGKGKKGGK...",
        "....KKGGGKK.....",
        ".......GG.......",
        "................",
        "................",
    )

    val Art = sp(
        mapOf('Y' to Gold, 'L' to SkyLight, 'O' to Orange, 'G' to Green),
        "................",
        ".KKKKKKKKKKKKKK.",
        ".KYYYYYYYYYYYYK.",
        ".KYKKKKKKKKKKYK.",
        ".KYKLLLLLLLLKYK.",
        ".KYKLLLLLOLLKYK.",
        ".KYKLLGLLLLLKYK.",
        ".KYKLGGGLLGLKYK.",
        ".KYKGGGGGGGGKYK.",
        ".KYKKKKKKKKKKYK.",
        ".KYYYYYYYYYYYYK.",
        ".KKKKKKKKKKKKKK.",
        "................",
        "................",
        "................",
        "................",
    )

    val Pin = sp(
        mapOf('R' to Red, 'W' to Paper),
        "................",
        ".....KKKKKK.....",
        "....KRRRRRRK....",
        "...KRRWWWWRRK...",
        "...KRWWWWWWRK...",
        "...KRWWWWWWRK...",
        "...KRRWWWWRRK...",
        "....KRRRRRRK....",
        ".....KRRRRK.....",
        "......KRRK......",
        ".......KK.......",
        "................",
        "................",
        "................",
        "................",
        "................",
    )

    val Wharf = sp(
        mapOf('W' to Paper, 'R' to Brick, '~' to Sky),
        "................",
        "................",
        "................",
        "................",
        ".......K........",
        ".......KW.......",
        ".......KWW......",
        ".......KWWW.....",
        ".......KWWWW....",
        ".......K........",
        "..KKKKKKKKKKKK..",
        "...KRRRRRRRRK...",
        "....KKKKKKKK....",
        "~~~~~~~~~~~~~~~~",
        "................",
        "................",
    )

    val BubbleTea = sp(
        mapOf('W' to W, 'T' to Color(0xFFD9B38C), 'D' to Color(0xFF3B2A20)),
        ".........KK.....",
        "........KK......",
        ".......KK.......",
        "..KKKKKKKKKKKK..",
        "..KWWWWKKWWWWK..",
        "...KTTTKKTTTK...",
        "...KTTTTTTTTK...",
        "...KTTTTTTTTK...",
        "...KTTTTTTTTK...",
        "....KTTTTTTK....",
        "....KTDTDTDK....",
        "....KDTDTDTK....",
        "....KTDTDTDK....",
        ".....KKKKKK.....",
        "................",
        "................",
    )

    /** 行政區紀念徽章（M = 區域色、L = 高光、D = 陰影、R = 緞帶） */
    val Badge = sp(
        mapOf('M' to Gold, 'L' to Color(0xFFFFF1B8), 'D' to Color(0xFFB07F0F), 'R' to Red),
        "..RR........RR..",
        "..RRR......RRR..",
        "...RRR....RRR...",
        "....RRR..RRR....",
        ".....RRRRRR.....",
        ".....KKKKKK.....",
        "...KKMMMMMMKK...",
        "..KMMMMMMMMMMK..",
        ".KMMLMMMMMMMMMK.",
        ".KMLMMMMMMMMMMK.",
        ".KMMMMMMMMMMMMK.",
        ".KMMMMMMMMMMMMK.",
        ".KMMMMMMMMMMMDK.",
        "..KMMMMMMMMMDK..",
        "...KKMMMMMMKK...",
        ".....KKKKKK.....",
    )

    // ---------------- 天氣 ----------------
    val SunA = sp(
        mapOf('Y' to Gold, 'O' to Orange),
        "................",
        ".......YY.......",
        "..Y....YY....Y..",
        "...Y........Y...",
        "......OOOO......",
        ".....OYYYYO.....",
        "....OYYYYYYO....",
        "YY..OYYYYYYO..YY",
        "YY..OYYYYYYO..YY",
        "....OYYYYYYO....",
        ".....OYYYYO.....",
        "......OOOO......",
        "...Y........Y...",
        "..Y....YY....Y..",
        ".......YY.......",
        "................",
    )
    val SunB = sp(
        mapOf('Y' to Gold, 'O' to Orange),
        ".......YY.......",
        ".......YY.......",
        "................",
        "................",
        "......OOOO......",
        ".....OYYYYO.....",
        "....OYYYYYYO....",
        "YYY.OYYYYYYO.YYY",
        "YYY.OYYYYYYO.YYY",
        "....OYYYYYYO....",
        ".....OYYYYO.....",
        "......OOOO......",
        "................",
        "................",
        ".......YY.......",
        ".......YY.......",
    )
    val Cloud = sp(
        mapOf('W' to Color(0xFFFFFCF3), 'S' to Color(0xFFC9C0AE)),
        "................",
        "................",
        "................",
        "......KKKK......",
        "....KKWWWWKK....",
        "...KWWWWWWWWK...",
        ".KKWWWWWWWWWWKK.",
        "KWWWWWWWWWWWWWWK",
        "KWWWWWWWWWWWWWSK",
        "KSWWWWWWWWWWWSSK",
        ".KKKKKKKKKKKKKK.",
        "................",
        "................",
        "................",
        "................",
        "................",
    )
    val Bolt = sp(
        mapOf('Y' to Gold),
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "........YY......",
        ".......YY.......",
        "......YYYY......",
        "........YY......",
        ".......YY.......",
        "......Y.........",
    )

    fun forSpotIcon(icon: String): Sprite = when (icon) {
        "tower101" -> Tower101
        "gate" -> NorthGate
        "redhouse" -> RedHouse
        "gondola" -> Gondola
        "temple" -> Temple
        "museum", "landmark" -> Museum
        "park" -> Park
        "mountain" -> Mountain
        "nightmarket" -> Lantern
        "noodle" -> Noodle
        "bao" -> Bao
        "tea" -> Tea
        "hotel" -> Hotel
        "bridge" -> Bridge
        "street" -> Street
        "onsen" -> Onsen
        "zoo" -> Panda
        "music" -> Music
        "library" -> Library
        "arena" -> Arena
        "flower" -> Flower
        "art" -> Art
        "wharf" -> Wharf
        else -> Pin
    }

    fun forCategory(category: String): Sprite = when (category) {
        "food" -> Noodle
        "stay" -> Hotel
        "event" -> Lantern
        else -> Museum
    }
}

/** 會眨眼、上下彈跳的包仔 */
@Composable
fun Mascot(modifier: Modifier = Modifier, size: Dp = 48.dp, bounce: Boolean = true) {
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(320)
            frame = (frame + 1) % 16
        }
    }
    val sprite = if (frame == 7) PixelArt.MascotBlink else PixelArt.Mascot
    val dy = if (bounce && frame % 4 < 2) -1 else 0
    Canvas(modifier.size(size)) { drawSprite(sprite, Color.Unspecified, offsetCellsY = dy) }
}

/** 貼文用像素心情貼紙 */
@Composable
fun Sticker(id: String?, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val tint = Yo.colors.primary
    Canvas(modifier.size(size)) {
        when (id) {
            "bao_love" -> {
                drawSprite(PixelArt.Mascot, tint)
                // 右上角像素愛心
                val s = this.size.width / 16f
                val red = Color(0xFFD94136)
                listOf(11 to 0, 13 to 0, 10 to 1, 11 to 1, 12 to 1, 13 to 1, 14 to 1, 11 to 2, 12 to 2, 13 to 2, 12 to 3).forEach { (x, y) ->
                    drawRect(red, Offset(x * s, y * s), Size(s + 0.35f, s + 0.35f))
                }
            }
            "bao_rain" -> {
                drawSprite(PixelArt.Mascot, tint)
                val s = this.size.width / 16f
                val drop = Color(0xFF5B95C9)
                listOf(1 to 2, 14 to 4, 2 to 9, 13 to 11).forEach { (x, y) ->
                    drawRect(drop, Offset(x * s, y * s), Size(s, s * 2))
                }
            }
            "bao_wow" -> {
                drawSprite(PixelArt.Mascot, tint)
                val s = this.size.width / 16f
                drawRect(Color(0xFFE8A817), Offset(14 * s, 0f), Size(s, s * 3))
                drawRect(Color(0xFFE8A817), Offset(14 * s, 4 * s), Size(s, s))
            }
            "bubble_tea" -> drawSprite(PixelArt.BubbleTea, tint)
            "pepper_bun" -> drawSprite(PixelArt.Bao, tint, overrides = mapOf('W' to Color(0xFFD9A45B), 'S' to Color(0xFFA8742F)))
            "tower101" -> drawSprite(PixelArt.Tower101, tint)
            "lantern" -> drawSprite(PixelArt.Lantern, tint)
            "train" -> drawSprite(PixelIcons.Train, Color(0xFFD8262F))
            "bike" -> drawSprite(PixelIcons.Bike, Color(0xFFE8A817))
            "mountain" -> drawSprite(PixelArt.Mountain, tint)
            "star" -> drawSprite(PixelIcons.Star, Color(0xFFE8A817))
            else -> drawSprite(PixelArt.Mascot, tint)
        }
    }
}

/** 依天氣分類播放的 4 格像素動畫（晴 / 多雲 / 雨 / 雷 / 霧 / 雪） */
@Composable
fun WeatherAnim(category: String, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(category) {
        while (true) {
            delay(260)
            frame = (frame + 1) % 8
        }
    }
    val darkCloud = mapOf('W' to Color(0xFF9B9184), 'S' to Color(0xFF6B6258))
    Canvas(modifier.size(size)) {
        val s = this.size.width / 16f
        when (category) {
            "sunny" -> drawSprite(if (frame % 4 < 2) PixelArt.SunA else PixelArt.SunB, Color.Unspecified)
            "partly" -> {
                drawSprite(if (frame % 4 < 2) PixelArt.SunA else PixelArt.SunB, Color.Unspecified, offsetCellsX = 3, offsetCellsY = -3)
                drawSprite(PixelArt.Cloud, Color.Unspecified, offsetCellsX = -2 + (frame / 4), offsetCellsY = 3)
            }
            "cloudy" -> drawSprite(PixelArt.Cloud, Color.Unspecified, offsetCellsX = if (frame % 4 < 2) 0 else 1)
            "rain", "thunder" -> {
                drawSprite(PixelArt.Cloud, Color.Unspecified, overrides = darkCloud, offsetCellsY = -2)
                val drop = Color(0xFF5B95C9)
                for (k in 0 until 4) {
                    val x = 2 + k * 4
                    val y = 9 + ((frame + k * 2) % 6)
                    drawRect(drop, Offset(x * s, y * s), Size(s, s * 1.6f))
                }
                if (category == "thunder" && (frame == 1 || frame == 2 || frame == 6)) drawSprite(PixelArt.Bolt, Color.Unspecified, offsetCellsY = -1)
            }
            "snow" -> {
                drawSprite(PixelArt.Cloud, Color.Unspecified, offsetCellsY = -2)
                for (k in 0 until 4) {
                    val x = 2 + k * 4 + (if ((frame + k) % 4 < 2) 0 else 1)
                    val y = 9 + ((frame / 2 + k) % 6)
                    drawRect(Color(0xFFFFFCF3), Offset(x * s, y * s), Size(s, s))
                }
            }
            "fog" -> {
                drawSprite(PixelArt.Cloud, Color.Unspecified, offsetCellsY = -3)
                val fogColor = Color(0xFFB9AE9A)
                for (band in 0 until 3) {
                    val y = 9 + band * 2
                    val shift = (frame + band * 3) % 4
                    var x = -shift
                    while (x < 16) {
                        drawRect(fogColor, Offset(x.coerceAtLeast(0) * s, y * s), Size(s * 3, s))
                        x += 5
                    }
                }
            }
            else -> drawSprite(PixelArt.Cloud, Color.Unspecified)
        }
    }
}
