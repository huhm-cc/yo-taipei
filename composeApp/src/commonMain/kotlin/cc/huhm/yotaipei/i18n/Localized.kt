package cc.huhm.yotaipei

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

// ======================================================================
//  行政區名稱、天氣現象詞彙、日期時間格式（皆支援 zh-TW / en）
// ======================================================================

private val DISTRICT_NAMES: Map<String, Pair<String, String>> = mapOf(
    "zhongzheng" to ("中正區" to "Zhongzheng Dist."),
    "datong" to ("大同區" to "Datong Dist."),
    "zhongshan" to ("中山區" to "Zhongshan Dist."),
    "songshan" to ("松山區" to "Songshan Dist."),
    "daan" to ("大安區" to "Da'an Dist."),
    "wanhua" to ("萬華區" to "Wanhua Dist."),
    "xinyi" to ("信義區" to "Xinyi Dist."),
    "shilin" to ("士林區" to "Shilin Dist."),
    "beitou" to ("北投區" to "Beitou Dist."),
    "neihu" to ("內湖區" to "Neihu Dist."),
    "nangang" to ("南港區" to "Nangang Dist."),
    "wenshan" to ("文山區" to "Wenshan Dist."),
)

/** 例：信義區 / Xinyi Dist. */
fun districtName(id: String, lang: Lang): String {
    val pair = DISTRICT_NAMES[id] ?: return id
    return if (lang == Lang.ZH) pair.first else pair.second
}

/** 依語系挑選伺服器回傳的中英欄位（缺英文時退回中文） */
fun localized(zh: String, en: String, lang: Lang): String =
    if (lang == Lang.EN && en.isNotBlank()) en else zh.ifBlank { en }

fun localizedOrNull(zh: String?, en: String?, lang: Lang): String? {
    val z = zh.orEmpty()
    val e = en.orEmpty()
    if (z.isBlank() && e.isBlank()) return null
    return localized(z, e, lang)
}

/** 中央氣象署天氣現象代碼 01~42 中英對照（前端備援，伺服器也會提供） */
private val WEATHER_VOCAB: Map<String, Pair<String, String>> = mapOf(
    "01" to ("晴" to "Sunny"),
    "02" to ("晴時多雲" to "Sunny with Some Clouds"),
    "03" to ("多雲時晴" to "Partly Cloudy"),
    "04" to ("多雲" to "Cloudy"),
    "05" to ("多雲時陰" to "Cloudy to Overcast"),
    "06" to ("陰時多雲" to "Overcast with Clouds"),
    "07" to ("陰" to "Overcast"),
    "08" to ("多雲短暫雨" to "Cloudy with Brief Rain"),
    "09" to ("多雲時陰短暫雨" to "Cloudy to Overcast with Brief Rain"),
    "10" to ("陰時多雲短暫雨" to "Overcast with Brief Rain"),
    "11" to ("短暫雨" to "Brief Rain"),
    "12" to ("多雲時陰有雨" to "Cloudy to Overcast with Rain"),
    "13" to ("陰時多雲有雨" to "Overcast with Rain"),
    "14" to ("陰有雨" to "Overcast and Rainy"),
    "15" to ("多雲陣雨或雷雨" to "Cloudy with Showers or Thunderstorms"),
    "16" to ("多雲時陰陣雨或雷雨" to "Cloudy to Overcast with Thunderstorms"),
    "17" to ("陰時多雲陣雨或雷雨" to "Overcast with Showers or Thunderstorms"),
    "18" to ("陰有陣雨或雷雨" to "Overcast with Thunderstorms"),
    "19" to ("晴午後多雲局部雨" to "Sunny, Local Afternoon Rain"),
    "20" to ("多雲午後局部雨" to "Cloudy, Local Afternoon Rain"),
    "21" to ("晴午後局部雷陣雨" to "Sunny with Afternoon Thundershower"),
    "22" to ("多雲午後局部雷陣雨" to "Cloudy with Afternoon Thundershower"),
    "23" to ("多雲局部陣雨或霰" to "Cloudy with Local Showers or Graupel"),
    "24" to ("晴有霧" to "Sunny with Fog"),
    "25" to ("晴時多雲有霧" to "Partly Sunny with Fog"),
    "26" to ("多雲時晴有霧" to "Partly Cloudy with Fog"),
    "27" to ("多雲有霧" to "Cloudy with Fog"),
    "28" to ("陰有霧" to "Overcast with Fog"),
    "29" to ("多雲局部雨" to "Cloudy with Local Rain"),
    "30" to ("多雲時陰局部雨" to "Cloudy to Overcast with Local Rain"),
    "31" to ("多雲有霧有局部雨" to "Cloudy, Fog and Local Rain"),
    "32" to ("多雲時陰有霧有局部雨" to "Overcast, Fog and Local Rain"),
    "33" to ("多雲局部陣雨或雷雨" to "Cloudy with Local Thunderstorms"),
    "34" to ("多雲時陰局部陣雨或雷雨" to "Overcast with Local Thunderstorms"),
    "35" to ("多雲有陣雨或雷雨有霧" to "Cloudy, Thunderstorms and Fog"),
    "36" to ("多雲時陰有陣雨或雷雨有霧" to "Overcast, Thunderstorms and Fog"),
    "37" to ("多雲局部雨或雪有霧" to "Cloudy, Local Rain or Snow, Fog"),
    "38" to ("短暫陣雨有霧" to "Brief Showers with Fog"),
    "39" to ("有雨有霧" to "Rain with Fog"),
    "41" to ("有雷雨有霧" to "Thunderstorms with Fog"),
    "42" to ("下雪" to "Snow"),
)

/** 天氣現象：例「午後雷陣雨 / Afternoon Thundershower」 */
fun weatherText(code: String?, zh: String?, en: String?, lang: Lang): String {
    val vocab = code?.let { WEATHER_VOCAB[it.padStart(2, '0')] }
    return if (lang == Lang.ZH) {
        zh?.takeIf { it.isNotBlank() } ?: vocab?.first ?: "--"
    } else {
        en?.takeIf { it.isNotBlank() } ?: vocab?.second ?: zh ?: "--"
    }
}

fun formatTemp(t: Double?): String = if (t == null) "--°" else "${t.roundToInt()}°C"

fun formatOneDecimal(v: Double): String {
    val r = (v * 10).roundToLong()
    val sign = if (r < 0) "-" else ""
    val a = abs(r)
    return "$sign${a / 10}.${a % 10}"
}

// ---------------- 台北時間（UTC+8，台灣無日光節約） ----------------
private const val TAIPEI_OFFSET_MS = 8 * 3600_000L

private fun pad2(n: Int) = if (n < 10) "0$n" else n.toString()

/** epoch 毫秒 → 台北時間 (年, 月, 日, 時, 分) */
fun taipeiParts(ms: Long): IntArray {
    val local = ms + TAIPEI_OFFSET_MS
    val days = floorDiv(local, 86_400_000L)
    val msOfDay = local - days * 86_400_000L
    val (y, m, d) = civilFromDays(days)
    val hour = (msOfDay / 3_600_000L).toInt()
    val minute = ((msOfDay % 3_600_000L) / 60_000L).toInt()
    return intArrayOf(y, m, d, hour, minute)
}

fun taipeiHour(ms: Long): Int = taipeiParts(ms)[3]

fun formatDate(ms: Long): String {
    if (ms <= 0) return "--"
    val p = taipeiParts(ms)
    return "${p[0]}-${pad2(p[1])}-${pad2(p[2])}"
}

fun formatDateTime(ms: Long): String {
    if (ms <= 0) return "--"
    val p = taipeiParts(ms)
    return "${p[0]}-${pad2(p[1])}-${pad2(p[2])} ${pad2(p[3])}:${pad2(p[4])}"
}

fun relativeTime(ms: Long, s: Strings): String {
    if (ms <= 0) return ""
    val diff = nowMillis() - ms
    return when {
        diff < 60_000L -> s.justNow
        diff < 3_600_000L -> s.minutesAgo((diff / 60_000L).toInt())
        diff < 86_400_000L -> s.hoursAgo((diff / 3_600_000L).toInt())
        diff < 7 * 86_400_000L -> s.daysAgo((diff / 86_400_000L).toInt())
        else -> formatDate(ms)
    }
}

/** ISO 8601（含 Z 或 ±hh:mm）→ 「12/19 21:00」台北時間 */
fun isoToTaipeiLabel(iso: String): String {
    val ms = parseIsoMillis(iso) ?: return iso.take(16).replace('T', ' ')
    val p = taipeiParts(ms)
    return "${pad2(p[1])}/${pad2(p[2])} ${pad2(p[3])}:${pad2(p[4])}"
}

fun parseIsoMillis(iso: String): Long? {
    val m = Regex("""^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2})(?::(\d{2})(?:\.\d+)?)?(Z|[+-]\d{2}:?\d{2})?$""").find(iso.trim()) ?: return null
    val g = m.groupValues
    val y = g[1].toInt()
    val mo = g[2].toInt()
    val d = g[3].toInt()
    val h = g[4].toInt()
    val mi = g[5].toInt()
    val sec = g[6].toIntOrNull() ?: 0
    val tz = g[7]
    val offsetMs = when {
        tz.isEmpty() -> TAIPEI_OFFSET_MS
        tz == "Z" -> 0L
        else -> {
            val sign = if (tz[0] == '-') -1 else 1
            val digits = tz.substring(1).replace(":", "")
            sign * (digits.substring(0, 2).toLong() * 3_600_000L + digits.substring(2, 4).toLong() * 60_000L)
        }
    }
    val days = daysFromCivil(y, mo, d)
    return days * 86_400_000L + h * 3_600_000L + mi * 60_000L + sec * 1000L - offsetMs
}

private fun floorDiv(a: Long, b: Long): Long {
    val q = a / b
    return if ((a % b != 0L) && ((a < 0) != (b < 0))) q - 1 else q
}

/** Howard Hinnant 的 days_from_civil 演算法 */
private fun daysFromCivil(y0: Int, m: Int, d: Int): Long {
    val y = (if (m <= 2) y0 - 1 else y0).toLong()
    val era = (if (y >= 0) y else y - 399) / 400
    val yoe = y - era * 400
    val mp = (m + 9) % 12
    val doy = (153 * mp + 2) / 5 + d - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    return era * 146097 + doe - 719468
}

private fun civilFromDays(z0: Long): Triple<Int, Int, Int> {
    val z = z0 + 719468
    val era = (if (z >= 0) z else z - 146096) / 146097
    val doe = z - era * 146097
    val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
    val y = yoe + era * 400
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = doy - (153 * mp + 2) / 5 + 1
    val m = if (mp < 10) mp + 3 else mp - 9
    return Triple((if (m <= 2) y + 1 else y).toInt(), m.toInt(), d.toInt())
}
