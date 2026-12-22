package cc.huhm.yotaipei.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.huhm.yotaipei.AppState
import cc.huhm.yotaipei.Lang
import cc.huhm.yotaipei.Route
import cc.huhm.yotaipei.budgetText
import cc.huhm.yotaipei.categoryName
import cc.huhm.yotaipei.data.Place
import cc.huhm.yotaipei.distanceText
import cc.huhm.yotaipei.districtName
import cc.huhm.yotaipei.lang
import cc.huhm.yotaipei.openExternalUrl
import cc.huhm.yotaipei.pick
import cc.huhm.yotaipei.t
import cc.huhm.yotaipei.tagName
import cc.huhm.yotaipei.ui.ErrorState
import cc.huhm.yotaipei.ui.LineBadge
import cc.huhm.yotaipei.ui.Loading
import cc.huhm.yotaipei.ui.StatusDot
import cc.huhm.yotaipei.ui.Tag
import cc.huhm.yotaipei.ui.Yo
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** 簡單的資料載入狀態 */
class LoadHandle<T> {
    var data by mutableStateOf<T?>(null)
    var error by mutableStateOf<String?>(null)
    var loading by mutableStateOf(true)
    var runner: () -> Unit = {}
    internal var job: kotlinx.coroutines.Job? = null
    fun reload() = runner()
}

/**
 * sticky：條件改變時先留著舊內容，新的到了再換（不會整頁閃回「載入中」）
 * cacheKey：離開這頁再回來時，5 分鐘內直接用上次的內容，捲動位置才接得上
 */
@Composable
fun <T> rememberLoad(app: AppState, vararg keys: Any?, sticky: Boolean = false, cacheKey: String? = null, loader: suspend () -> T): LoadHandle<T> {
    val scope = rememberCoroutineScope()
    val handle = if (sticky) remember { LoadHandle<T>() } else remember(*keys) { LoadHandle<T>() }
    val latest by androidx.compose.runtime.rememberUpdatedState(cacheKey)
    if (handle.data == null && cacheKey != null) {
        @Suppress("UNCHECKED_CAST")
        (app.cached(cacheKey, 5 * 60_000L) as? T)?.let { handle.data = it; handle.loading = false }
    }
    handle.runner = {
        handle.job?.cancel()
        handle.job = scope.launch {
            handle.loading = true
            handle.error = null
            try {
                val v = loader()
                handle.data = v
                val k = latest
                if (k != null && v != null) app.cachePut(k, v)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                handle.error = app.errorText(e)
            }
            handle.loading = false
        }
    }
    LaunchedEffect(*keys) {
        @Suppress("UNCHECKED_CAST")
        val hit = cacheKey?.let { app.cached(it, 5 * 60_000L) } as? T
        if (hit != null) { handle.job?.cancel(); handle.data = hit; handle.error = null; handle.loading = false } else handle.reload()
    }
    return handle
}

/** 載入中／錯誤／內容 */
@Composable
fun <T> Loaded(handle: LoadHandle<T>, content: @Composable (T) -> Unit) {
    val d = handle.data
    when {
        d != null -> content(d)
        handle.error != null -> ErrorState(handle.error ?: "", onRetry = { handle.reload() })
        else -> Loading()
    }
}

@Composable
fun ScrollPage(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content,
    )
}

/**
 * 地圖連結一律用「店名＋地址」搜尋，讓 Google 地圖直接打開那個真實地點（營業時間、評論、導航），
 * 而不是丟一個座標點。只有完全沒有名稱時才退回座標。
 */
fun mapUrl(lat: Double?, lng: Double?, name: String): String {
    // 地址裡的「（附近）」「附近」是給人看的，拿去搜尋會找不到
    val text = name.replace("（附近）", "").trim().removeSuffix("附近").replace(Regex("\\s+"), " ").trim()
    if (text.isEmpty()) {
        return if (lat != null && lng != null) "https://www.google.com/maps/search/?api=1&query=$lat,$lng" else "https://www.google.com/maps"
    }
    // 已經寫了縣市（新北、基隆、桃園…）就不要再加「台北」，不然會被帶去錯的地方
    val hasCity = Regex("[臺台新]北|基隆|桃園|宜蘭|新竹|[市縣].{1,3}[區鄉鎮市]|Taipei|Keelung|Taoyuan", RegexOption.IGNORE_CASE).containsMatchIn(text)
    val outside = lat != null && lng != null && (lat !in 24.95..25.22 || lng !in 121.44..121.67)
    val q = if (hasCity || outside) text else "$text 台北"
    return "https://www.google.com/maps/search/?api=1&query=" + q.encodeQuery()
}

fun openMap(lat: Double?, lng: Double?, name: String) = openExternalUrl(mapUrl(lat, lng, name))

fun String.encodeQuery(): String = buildString {
    for (b in this@encodeQuery.encodeToByteArray()) {
        val c = b.toInt() and 0xFF
        val ch = c.toChar()
        if (c < 128 && (ch.isLetterOrDigit() || ch == '-' || ch == '_' || ch == '.')) append(ch)
        else { append('%'); append("0123456789ABCDEF"[c shr 4]); append("0123456789ABCDEF"[c and 15]) }
    }
}

fun telUrl(phone: String): String = "tel:" + phone.filter { it.isDigit() || it == '+' }

@Composable
fun placeName(p: Place): String = lang().pick(p.name, p.nameEn)

private val WEEKDAY_ZH = listOf("日", "一", "二", "三", "四", "五", "六")
private val WEEKDAY_EN = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

/** 「營業中 · 22:00 打烊」「休息中 · 明天 11:30 開門」 */
fun openText(p: Place, l: Lang): String = when (p.openNow) {
    true -> when {
        p.openUntil == null -> l.pick("營業中", "Open")
        p.closingSoon -> l.pick("快打烊了，到 ${p.openUntil}", "Closing soon, ${p.openUntil}")
        else -> l.pick("營業中，到 ${p.openUntil}", "Open until ${p.openUntil}")
    }
    false -> {
        val at = p.opensAt
        val d = p.opensInDays
        if (at == null || d == null) l.pick("休息中", "Closed") else {
            val wd = (cc.huhm.yotaipei.taipeiTime(cc.huhm.yotaipei.nowMillis()).weekday + d) % 7
            val day = when (d) { 0 -> ""; 1 -> l.pick("明天 ", "tomorrow "); else -> l.pick("週${WEEKDAY_ZH[wd]} ", "${WEEKDAY_EN[wd]} ") }
            l.pick("休息中，$day$at 開門", "Closed, opens $day$at")
        }
    }
    null -> l.pick("營業時間未知", "Hours unknown")
}

@Composable
fun openColor(p: Place): androidx.compose.ui.graphics.Color {
    val c = Yo.colors
    return when { p.openNow == true && p.closingSoon -> c.warn; p.openNow == true -> c.good; else -> c.textMuted }
}

/** 讓一群點剛好放進畫面的縮放等級；span = 經緯度最大跨度 */
fun zoomFor(span: Double): Int = when { span > 0.12 -> 12; span > 0.06 -> 13; span > 0.03 -> 14; span > 0.012 -> 15; else -> 16 }

/** 地點清單列 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaceRow(app: AppState, p: Place, modifier: Modifier = Modifier) {
    val c = Yo.colors
    val l = lang()
    Column(
        modifier
            .fillMaxWidth()
            .clickable { app.navigate(Route.PlaceDetail(p.id)) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(placeName(p), style = Yo.type.bodyStrong, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            val d = distanceText(p.distanceM, l)
            if (d != null) Text(d, style = Yo.type.small, color = c.textMuted)
        }
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (p.closed) {
                Text(t("已歇業", "Closed for good") + " · ", style = Yo.type.small, color = c.bad)
            } else if (p.openNow != null) {
                StatusDot(p.openNow)
                Spacer(Modifier.width(6.dp))
                Text(openText(p, l), style = Yo.type.small, color = openColor(p), maxLines = 1)
                Text(" · ", style = Yo.type.small, color = c.textMuted)
            }
            val meta = listOfNotNull(
                if (l == cc.huhm.yotaipei.Lang.ZH && p.typeLabel.isNotBlank()) p.typeLabel else categoryName(p.category, l),
                districtName(p.districtId, l).takeIf { it.isNotEmpty() },
                budgetText(p.budget, l),
            ).joinToString(" · ")
            Text(meta, style = Yo.type.small, color = c.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
        Text(
            p.address ?: t("地址查詢中", "Address loading"),
            style = Yo.type.small, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        val mrt = p.mrt
        val shownTags = p.tags.filter { it in setOf("accessible", "kids", "24h", "tax_refund", "cash_only", "mobile_pay", "queue_online", "vegetarian", "wifi") }.take(3)
        if (mrt != null || shownTags.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (mrt != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        mrt.lineIds.take(2).forEach { LineBadge(it); Spacer(Modifier.width(4.dp)) }
                        Text(l.pick(mrt.nameZh, mrt.nameEn) + " " + (distanceText(mrt.distanceM, l) ?: ""), style = Yo.type.label, color = c.textSecondary)
                    }
                }
                shownTags.forEach { Tag(tagName(it, l)) }
            }
        }
    }
}

@Composable
fun facilityTitle(type: String): String = when (type) {
    "toilet" -> t("公廁", "Restrooms")
    "water" -> t("飲水機", "Water fountains")
    "nursing" -> t("哺集乳室", "Nursing rooms")
    "elevator" -> t("無障礙電梯", "Accessible elevators")
    "locker" -> t("置物櫃", "Lockers")
    "pharmacy" -> t("藥局", "Pharmacies")
    "hospital" -> t("醫院與外語門診", "Hospitals")
    "police" -> t("派出所", "Police stations")
    else -> type
}

@Composable
fun BodyText(text: String, modifier: Modifier = Modifier) {
    Text(text, style = Yo.type.body, color = Yo.colors.textSecondary, modifier = modifier.padding(horizontal = 16.dp))
}

fun Lang.flag(zh: String, en: String) = if (this == Lang.ZH) zh else en


/**
 * 資料來源與更新時間，例如「交通部 TDX · 12 秒前更新」。
 * live = false：即時資料取不到；failed = true：最近一次更新失敗，畫面上是舊資料。
 */
@androidx.compose.runtime.Composable
fun DataStamp(source: String, updatedAt: Long, modifier: Modifier = Modifier, live: Boolean = true, failed: Boolean = false, staleAfterMs: Long = 10 * 60_000L) {
    val c = cc.huhm.yotaipei.ui.Yo.colors
    var now by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(cc.huhm.yotaipei.nowMillis()) }
    androidx.compose.runtime.LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(10_000); now = cc.huhm.yotaipei.nowMillis() } }
    val age = if (updatedAt > 0) ((now - updatedAt) / 1000).coerceAtLeast(0) else -1
    val ago = when {
        age < 0 -> ""
        age < 60 -> t("$age 秒前更新", "updated ${age}s ago")
        age < 3600 -> t("${age / 60} 分鐘前更新", "updated ${age / 60} min ago")
        else -> t("${age / 3600} 小時前更新", "updated ${age / 3600} h ago")
    }
    val stale = age >= 0 && age * 1000 > staleAfterMs
    val (text, color) = when {
        !live -> t("即時資料暫時取不到，以下不是即時資訊", "Live data unavailable — this is not real-time") to c.warn
        failed -> (t("更新失敗，顯示的是", "Update failed — showing data ") + ago.removeSuffix("更新").removeSuffix("updated ") + t("的資料", "")) to c.warn
        stale -> (t("資料可能已過時 · ", "May be out of date · ") + ago) to c.warn
        else -> ago to c.textMuted
    }
    androidx.compose.material3.Text(
        t("來源：", "Source: ") + source + if (text.isNotBlank()) " · $text" else "",
        style = cc.huhm.yotaipei.ui.Yo.type.label, color = color, modifier = modifier,
    )
}
