package cc.huhm.yotaipei

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

enum class Lang(val code: String) { ZH("zh"), EN("en") }

val LocalLang = staticCompositionLocalOf { Lang.ZH }

/** 介面文字：直接寫中英兩種 */
@Composable
@ReadOnlyComposable
fun t(zh: String, en: String): String = if (LocalLang.current == Lang.ZH) zh else en

fun Lang.pick(zh: String, en: String?): String = if (this == Lang.EN && !en.isNullOrBlank()) en else zh

@Composable
@ReadOnlyComposable
fun lang(): Lang = LocalLang.current

val DISTRICTS = listOf(
    "zhongzheng" to ("中正區" to "Zhongzheng"),
    "datong" to ("大同區" to "Datong"),
    "zhongshan" to ("中山區" to "Zhongshan"),
    "songshan" to ("松山區" to "Songshan"),
    "daan" to ("大安區" to "Da'an"),
    "wanhua" to ("萬華區" to "Wanhua"),
    "xinyi" to ("信義區" to "Xinyi"),
    "shilin" to ("士林區" to "Shilin"),
    "beitou" to ("北投區" to "Beitou"),
    "neihu" to ("內湖區" to "Neihu"),
    "nangang" to ("南港區" to "Nangang"),
    "wenshan" to ("文山區" to "Wenshan"),
)

fun districtName(id: String?, lang: Lang): String {
    val d = DISTRICTS.firstOrNull { it.first == id }?.second ?: return ""
    return if (lang == Lang.ZH) d.first else d.second
}

private val CATEGORY_NAMES = mapOf(
    "attraction" to ("景點" to "Sight"), "museum" to ("博物館" to "Museum"), "gallery" to ("藝廊" to "Gallery"),
    "landmark" to ("地標" to "Landmark"), "park" to ("公園步道" to "Park & trail"), "temple" to ("廟宇" to "Temple"),
    "hotel" to ("飯店" to "Hotel"), "hostel" to ("青年旅舍" to "Hostel"), "restaurant" to ("餐廳" to "Restaurant"),
    "cafe" to ("咖啡館" to "Café"), "fastfood" to ("速食" to "Fast food"), "drink" to ("飲料" to "Drinks"),
    "bakery" to ("烘焙" to "Bakery"), "bar" to ("酒吧" to "Bar"), "dessert" to ("甜點" to "Dessert"),
    "food" to ("小吃" to "Food"), "nightmarket" to ("夜市" to "Night market"), "stall" to ("夜市攤位" to "Stall"),
    "convenience" to ("便利商店" to "Convenience store"), "supermarket" to ("超市" to "Supermarket"),
    "pharmacy" to ("藥局" to "Pharmacy"), "drugstore" to ("藥妝" to "Drugstore"), "bank" to ("銀行" to "Bank"),
    "library" to ("圖書館" to "Library"), "bookstore" to ("書店" to "Bookstore"), "clinic" to ("診所" to "Clinic"),
    "cinema" to ("電影院" to "Cinema"), "mall" to ("百貨商場" to "Mall"), "market" to ("市場" to "Market"), "shop" to ("商店" to "Shop"),
)

fun categoryName(c: String, lang: Lang): String {
    val p = CATEGORY_NAMES[c] ?: return c
    return if (lang == Lang.ZH) p.first else p.second
}

private val TAG_NAMES = mapOf(
    "wifi" to ("Wi-Fi" to "Wi-Fi"), "takeaway" to ("外帶" to "Takeaway"), "delivery" to ("外送" to "Delivery"),
    "accessible" to ("無障礙" to "Accessible"), "kids" to ("親子友善" to "Kid friendly"), "indoor" to ("室內" to "Indoor"),
    "24h" to ("24 小時" to "24 hours"), "tax_refund" to ("可退稅" to "Tax refund"), "cash_only" to ("只收現金" to "Cash only"),
    "mobile_pay" to ("行動支付" to "Mobile pay"), "queue_online" to ("線上抽號碼牌" to "Online queue"),
    "queue_onsite" to ("現場候位" to "On-site queue"), "vegetarian" to ("素食" to "Vegetarian"), "heritage" to ("老建築" to "Heritage"),
    "view" to ("景觀" to "Views"), "trail" to ("步道" to "Trail"), "nightmarket" to ("夜市" to "Night market"),
    "art" to ("藝文" to "Art"), "shopping" to ("購物" to "Shopping"), "romantic" to ("約會" to "Date spot"), "family" to ("家庭" to "Family"),
    "food" to ("美食" to "Food"),
)

fun tagName(tag: String, lang: Lang): String {
    val p = TAG_NAMES[tag] ?: return tag
    return if (lang == Lang.ZH) p.first else p.second
}

fun budgetText(b: Int?, lang: Lang): String? = when (b) {
    null -> null
    0 -> if (lang == Lang.ZH) "免費" else "Free"
    1 -> "$"
    2 -> "$$"
    3 -> "$$$"
    else -> "$$$$"
}

fun distanceText(m: Int?, lang: Lang): String? {
    if (m == null) return null
    return if (m < 1000) "$m m" else {
        val km = (m / 100) / 10.0
        "$km km"
    }
}

/** 台北時間 */
data class TaipeiTime(val year: Int, val month: Int, val day: Int, val hour: Int, val minute: Int, val weekday: Int)

fun taipeiTime(ms: Long): TaipeiTime {
    val t = ms + 8 * 3600_000L
    val days = floorDiv(t, 86_400_000L)
    val rem = t - days * 86_400_000L
    val hour = (rem / 3_600_000L).toInt()
    val minute = ((rem % 3_600_000L) / 60_000L).toInt()
    // 1970-01-01 是星期四
    val weekday = (((days % 7) + 7 + 4) % 7).toInt()
    // civil from days（Howard Hinnant）
    val z = days + 719468
    val era = floorDiv(z, 146097)
    val doe = z - era * 146097
    val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
    val y = yoe + era * 400
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = (doy - (153 * mp + 2) / 5 + 1).toInt()
    val m = (if (mp < 10) mp + 3 else mp - 9).toInt()
    return TaipeiTime((if (m <= 2) y + 1 else y).toInt(), m, d, hour, minute, weekday)
}

private fun floorDiv(a: Long, b: Long): Long {
    val q = a / b
    return if ((a % b != 0L) && ((a < 0) != (b < 0))) q - 1 else q
}

fun pad2(n: Int) = if (n < 10) "0$n" else "$n"

fun clockText(ms: Long): String { val t = taipeiTime(ms); return "${pad2(t.hour)}:${pad2(t.minute)}" }

fun dateText(ms: Long): String { val t = taipeiTime(ms); return "${t.year}/${pad2(t.month)}/${pad2(t.day)}" }

/** 台北時間的某日 00:00 */
fun taipeiDayStart(ms: Long): Long {
    val t = ms + 8 * 3600_000L
    return floorDiv(t, 86_400_000L) * 86_400_000L - 8 * 3600_000L
}

fun relativeTime(ms: Long, lang: Lang): String {
    val diff = (nowMillis() - ms).coerceAtLeast(0)
    val min = diff / 60_000
    return when {
        min < 1 -> if (lang == Lang.ZH) "剛剛" else "now"
        min < 60 -> if (lang == Lang.ZH) "${min} 分鐘" else "${min}m"
        min < 60 * 24 -> if (lang == Lang.ZH) "${min / 60} 小時" else "${min / 60}h"
        min < 60 * 24 * 7 -> if (lang == Lang.ZH) "${min / 1440} 天" else "${min / 1440}d"
        else -> dateText(ms)
    }
}

fun formatTemp(v: Double?): String = if (v == null) "—" else "${kotlin.math.round(v).toInt()}°"
