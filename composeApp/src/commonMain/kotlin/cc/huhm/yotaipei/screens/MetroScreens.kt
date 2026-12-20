package cc.huhm.yotaipei.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Search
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import cc.huhm.yotaipei.AppState
import cc.huhm.yotaipei.Route
import cc.huhm.yotaipei.appVersionName
import cc.huhm.yotaipei.dateText
import cc.huhm.yotaipei.openExternalUrl
import cc.huhm.yotaipei.platformIsWeb
import cc.huhm.yotaipei.t
import cc.huhm.yotaipei.ui.Chip
import cc.huhm.yotaipei.ui.ChipRow
import cc.huhm.yotaipei.ui.EmptyState
import cc.huhm.yotaipei.ui.ErrorState
import cc.huhm.yotaipei.ui.Field
import cc.huhm.yotaipei.ui.Hairline
import cc.huhm.yotaipei.ui.Loading
import cc.huhm.yotaipei.ui.PixelSmall
import cc.huhm.yotaipei.ui.PrimaryButton
import cc.huhm.yotaipei.ui.SecondaryButton
import cc.huhm.yotaipei.ui.SkylineBanner
import cc.huhm.yotaipei.ui.Tag
import cc.huhm.yotaipei.ui.Yo
import cc.huhm.yotaipei.ui.YoCard
import kotlinx.coroutines.delay

// ======================================================================
//  下載
// ======================================================================
@Composable
fun DownloadScreen(app: AppState) {
    val c = Yo.colors
    val h = rememberLoad(app, "latest") { app.api.appLatest() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SkylineBanner(height = 96.dp)
        Text(t("把遊台北帶著走", "Take YoTaipei with you"), style = Yo.type.display, color = c.text)
        Text(t("Android 下載 APK 安裝；iPhone 和電腦把網頁版加到主畫面，一樣能收推播。", "Install the APK on Android. On iPhone or desktop, add the web app to your home screen — push works there too."), style = Yo.type.body, color = c.textSecondary)

        YoCard(Modifier.fillMaxWidth()) {
            Text("Android", style = Yo.type.heading, color = c.text)
            Spacer(Modifier.height(8.dp))
            val rel = h.data
            when {
                rel == null && h.error != null -> Text(t("暫時讀不到最新版本", "Couldn't load the latest version"), style = Yo.type.small, color = c.textMuted)
                rel == null -> Text(t("讀取中…", "Loading…"), style = Yo.type.small, color = c.textMuted)
                else -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Tag("v${rel.version}", tone = c.accent)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            listOfNotNull(
                                rel.publishedAt.takeIf { it > 0 }?.let { dateText(it) },
                                rel.apkSize.takeIf { it > 0 }?.let { "${(it / 1024 / 1024)} MB" },
                            ).joinToString(" · "),
                            style = Yo.type.small, color = c.textMuted,
                        )
                    }
                    if (!platformIsWeb()) {
                        Spacer(Modifier.height(6.dp))
                        val current = appVersionName()
                        Text(
                            if (current.removePrefix("v") == rel.version) t("你已經是最新版", "You're up to date")
                            else t("你目前是 $current，可以更新", "You have $current — an update is available"),
                            style = Yo.type.small, color = if (current.removePrefix("v") == rel.version) c.good else c.accent,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            PrimaryButton(t("下載 APK", "Download APK"), {
                openExternalUrl(h.data?.apkUrl ?: h.data?.releaseUrl ?: "https://github.com/huhm-cc/yo-taipei/releases/latest")
            }, Modifier.fillMaxWidth(), icon = Icons.Outlined.Download)
            Spacer(Modifier.height(12.dp))
            Steps(
                listOf(
                    t("下載後點開 APK", "Open the APK after downloading"),
                    t("第一次安裝時允許「安裝不明來源的應用程式」", "Allow installing apps from this source the first time"),
                    t("安裝完成後登入，到設定開啟通知", "Sign in, then turn on notifications in Settings"),
                ),
            )
            TextActionRow(t("所有版本", "All releases")) { openExternalUrl(h.data?.releaseUrl ?: "https://github.com/huhm-cc/yo-taipei/releases") }
        }

        YoCard(Modifier.fillMaxWidth()) {
            Text("iPhone / iPad", style = Yo.type.heading, color = c.text)
            Spacer(Modifier.height(8.dp))
            Steps(
                listOf(
                    t("用 Safari 打開 yotp.huhm.cc", "Open yotp.huhm.cc in Safari"),
                    t("點下方「分享」→「加入主畫面」", "Tap Share → Add to Home Screen"),
                    t("從主畫面打開，到通知頁開啟推播", "Open it from the home screen and turn on push in Notifications"),
                ),
            )
        }

        YoCard(Modifier.fillMaxWidth()) {
            Text(t("電腦", "Desktop"), style = Yo.type.heading, color = c.text)
            Spacer(Modifier.height(8.dp))
            Steps(
                listOf(
                    t("用 Chrome 或 Edge 打開 yotp.huhm.cc", "Open yotp.huhm.cc in Chrome or Edge"),
                    t("網址列右邊的「安裝」圖示 → 安裝", "Click the install icon in the address bar"),
                ),
            )
            if (!platformIsWeb()) {
                Spacer(Modifier.height(8.dp))
                SecondaryButton(t("開啟網頁版", "Open the web app"), { openExternalUrl("https://yotp.huhm.cc") }, Modifier.fillMaxWidth())
            }
        }
        Text(t("App 和網頁版都免費，沒有廣告追蹤。", "Free on every platform, no ad tracking."), style = Yo.type.small, color = c.textMuted)
    }
}

@Composable
private fun Steps(lines: List<String>) {
    val c = Yo.colors
    lines.forEachIndexed { i, s ->
        Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.size(22.dp).clip(PixelSmall).background(c.surfaceAlt).border(2.dp, c.ink, PixelSmall), contentAlignment = Alignment.Center) {
                Text("${i + 1}", style = Yo.type.label, color = c.text)
            }
            Spacer(Modifier.width(10.dp))
            Text(s, style = Yo.type.body, color = c.textSecondary, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun TextActionRow(label: String, onClick: () -> Unit) {
    cc.huhm.yotaipei.ui.TextAction(label, onClick, color = Yo.colors.textSecondary)
}

// ======================================================================
//  捷運即時（台北捷運公司資料，經歐噴轉接）
// ======================================================================
@Composable
fun MetroScreen(app: AppState, tab: String) {
    val c = Yo.colors
    val current = tab.takeIf { it in setOf("arrivals", "crowding", "lost") } ?: "arrivals"
    val go: (String) -> Unit = { s -> if (app.stack.isNotEmpty()) app.stack[app.stack.lastIndex] = Route.Metro(s) }
    Column(Modifier.fillMaxSize()) {
        ChipRow(Modifier.padding(vertical = 8.dp)) {
            Chip(t("全線到站", "Arrivals"), current == "arrivals", { go("arrivals") })
            Chip(t("車廂擁擠度", "Car crowding"), current == "crowding", { go("crowding") })
            Chip(t("遺失物", "Lost items"), current == "lost", { go("lost") })
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (app.meta?.features?.metro == false) EmptyState(t("捷運即時資料尚未開放", "Live metro data isn't available yet"))
            else when (current) {
                "crowding" -> CrowdingPane(app)
                "lost" -> LostPane(app)
                else -> ArrivalsPane(app)
            }
        }
        Text(t("資料來源：臺北捷運公司（經歐噴資料庫轉接）", "Source: Taipei Metro via OpenFun"), style = Yo.type.label, color = c.textMuted, modifier = Modifier.padding(16.dp))
    }
}

@Composable
private fun ArrivalsPane(app: AppState) {
    val c = Yo.colors
    var q by remember { mutableStateOf("台北車站") }
    var debounced by remember { mutableStateOf("台北車站") }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(q) { delay(400); debounced = q.trim() }
    LaunchedEffect(Unit) { while (true) { delay(15_000); tick++ } }
    val h = rememberLoad(app, debounced, tick) { app.api.metroArrivals(debounced.ifEmpty { null }) }
    Column(Modifier.fillMaxSize()) {
        Field(q, { q = it }, null, t("車站名稱，例如 忠孝復興", "Station, e.g. Zhongxiao Fuxing"), Modifier.padding(horizontal = 16.dp), leading = Icons.Outlined.Search)
        val items = h.data?.items
        when {
            items == null && h.error != null -> ErrorState(h.error ?: "", onRetry = { h.reload() })
            items == null -> Loading()
            items.isEmpty() -> EmptyState(t("找不到這個車站的列車", "No trains found for this station"))
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
                items(items) { a ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(t("往 ", "To ") + a.destination.removeSuffix("站"), style = Yo.type.bodyStrong, color = c.text)
                            Text(a.station, style = Yo.type.small, color = c.textMuted)
                        }
                        val s = a.seconds
                        Text(
                            when {
                                s == null -> a.countdown
                                s <= 30 -> t("進站", "Arriving")
                                else -> "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
                            },
                            style = Yo.type.title,
                            color = if (s != null && s <= 60) c.accent else c.text,
                        )
                    }
                    Hairline(Modifier.padding(start = 16.dp))
                }
            }
        }
    }
}

private fun crowdColor(level: Double): Color = when {
    level <= 1.0 -> Color(0xFF3E8E5A)
    level <= 2.0 -> Color(0xFFE8A817)
    level <= 3.0 -> Color(0xFFE07A2E)
    else -> Color(0xFFB83A2E)
}

@Composable
private fun CrowdingPane(app: AppState) {
    val c = Yo.colors
    var line by remember { mutableStateOf("bannan") }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); tick++ } }
    val h = rememberLoad(app, line, tick) { app.api.metroCrowding(line) }
    Column(Modifier.fillMaxSize()) {
        ChipRow {
            Chip(t("板南線", "Bannan"), line == "bannan", { line = "bannan" })
            Chip(t("文湖線", "Wenhu"), line == "wenhu", { line = "wenhu" })
            Chip(t("其他高運量", "Other lines"), line == "heavy", { line = "heavy" })
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(1.0 to t("舒適", "Comfy"), 2.0 to t("普通", "OK"), 3.0 to t("擁擠", "Busy"), 4.0 to t("很擠", "Packed")).forEach { (lv, label) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).background(crowdColor(lv)))
                    Spacer(Modifier.width(4.dp))
                    Text(label, style = Yo.type.label, color = c.textSecondary)
                }
            }
        }
        val items = h.data?.items
        when {
            items == null && h.error != null -> ErrorState(h.error ?: "", onRetry = { h.reload() })
            items == null -> Loading()
            items.isEmpty() -> EmptyState(t("目前沒有擁擠度資料", "No crowding data right now"))
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(items) { tr ->
                    YoCard(Modifier.fillMaxWidth(), padding = 12.dp) {
                        Text(listOf(tr.station, tr.direction.takeIf { it.isNotBlank() }?.let { t("往 ", "to ") + it }).filterNotNull().joinToString(" · ").ifBlank { t("列車 ", "Train ") + tr.train }, style = Yo.type.bodyStrong, color = c.text)
                        if (tr.train.isNotBlank()) Text(t("車次 ", "Train ") + tr.train, style = Yo.type.small, color = c.textMuted)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            tr.cars.forEachIndexed { i, lv ->
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(Modifier.fillMaxWidth().height(20.dp).clip(PixelSmall).background(crowdColor(lv)).border(2.dp, c.ink, PixelSmall))
                                    Text("${i + 1}", style = Yo.type.label, color = c.textMuted)
                                }
                            }
                        }
                        val best = tr.cars.withIndex().minByOrNull { it.value }
                        if (best != null && tr.cars.any { it >= 3.0 }) {
                            Spacer(Modifier.height(6.dp))
                            Text(t("第 ${best.index + 1} 節比較空", "Car ${best.index + 1} has the most room"), style = Yo.type.small, color = c.good)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LostPane(app: AppState) {
    val c = Yo.colors
    var q by remember { mutableStateOf("") }
    var debounced by remember { mutableStateOf("") }
    LaunchedEffect(q) { delay(400); debounced = q.trim() }
    val h = rememberLoad(app, debounced) { app.api.metroLostItems(debounced.ifEmpty { null }) }
    Column(Modifier.fillMaxSize()) {
        Field(q, { q = it }, null, t("物品或車站，例如 雨傘、悠遊卡", "Item or station, e.g. umbrella"), Modifier.padding(horizontal = 16.dp), leading = Icons.Outlined.Search)
        val items = h.data?.items
        when {
            items == null && h.error != null -> ErrorState(h.error ?: "", onRetry = { h.reload() })
            items == null -> Loading()
            items.isEmpty() -> EmptyState(t("沒有符合的遺失物", "No matching items"))
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
                items(items) { item ->
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text(item.name, style = Yo.type.bodyStrong, color = c.text)
                        Text(listOf(item.station, item.date).filter { s -> s.isNotBlank() }.joinToString(" · "), style = Yo.type.small, color = c.textMuted)
                        if (item.note.isNotBlank()) Text(item.note, style = Yo.type.small, color = c.textSecondary)
                    }
                    Hairline(Modifier.padding(start = 16.dp))
                }
                item {
                    Text(t("領取請洽捷運遺失物中心（台北車站）或 1999 轉捷運。", "Claim items at the Metro Lost & Found center at Taipei Main Station."), style = Yo.type.small, color = c.textMuted, modifier = Modifier.padding(16.dp))
                }
            }
        }
    }
}

// ======================================================================
//  像素地圖：附近的店家景點（/map）
// ======================================================================
@Composable
fun MapScreen(app: AppState) {
    val c = Yo.colors
    val loc = app.currentLocation()
    var grp by remember { mutableStateOf<String?>(null) }
    val center = loc ?: (25.0478 to 121.5170) // 沒有定位時以台北車站為中心
    val params = buildMap<String, String?> {
        put("lat", center.first.toString())
        put("lng", center.second.toString())
        put("radius", "2500")
        put("limit", "120")
        grp?.let { put("grp", it) }
    }
    val h = rememberLoad(app, params) { app.api.places(params) }
    LaunchedEffect(Unit) { if (loc == null) app.requestLocation() }
    Column(Modifier.fillMaxSize()) {
        ChipRow(Modifier.padding(vertical = 8.dp)) {
            Chip(t("全部", "All"), grp == null, { grp = null })
            Chip(t("美食", "Food"), grp == "food", { grp = "food" })
            Chip(t("景點", "Sights"), grp == "sight", { grp = "sight" })
            Chip(t("購物", "Shopping"), grp == "shop", { grp = "shop" })
            Chip(t("住宿", "Stay"), grp == "stay", { grp = "stay" })
        }
        val items = h.data?.items.orEmpty().filter { it.lat != null && it.lng != null }
        Box(Modifier.weight(1f).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            cc.huhm.yotaipei.ui.PixelMap(
                app.api, center.first, center.second,
                items.map { p -> cc.huhm.yotaipei.ui.MapMarker(p.id, p.lat!!, p.lng!!, p.name, onClick = { app.navigate(Route.PlaceDetail(p.id)) }) },
                Modifier.fillMaxSize(),
                zoom = 16,
                me = loc,
                onLocate = { app.requestLocation() },
            )
            if (h.loading) Text(t("載入中…", "Loading…"), style = Yo.type.small, color = c.textSecondary, modifier = Modifier.align(Alignment.TopStart).padding(12.dp))
        }
    }
}
