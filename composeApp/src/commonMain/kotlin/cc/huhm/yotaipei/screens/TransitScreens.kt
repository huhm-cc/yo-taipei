package cc.huhm.yotaipei.screens

import androidx.compose.material.icons.outlined.Train
import cc.huhm.yotaipei.ui.PixelSmall
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Refresh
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.huhm.yotaipei.AppState
import cc.huhm.yotaipei.Lang
import cc.huhm.yotaipei.Route
import cc.huhm.yotaipei.alertUser
import cc.huhm.yotaipei.data.BusEta
import cc.huhm.yotaipei.data.DeparturePlan
import cc.huhm.yotaipei.data.LineWithStations
import cc.huhm.yotaipei.data.StationBoard
import cc.huhm.yotaipei.distanceText
import cc.huhm.yotaipei.lang
import cc.huhm.yotaipei.nowMillis
import cc.huhm.yotaipei.pad2
import cc.huhm.yotaipei.pick
import cc.huhm.yotaipei.t
import cc.huhm.yotaipei.taipeiTime
import cc.huhm.yotaipei.ui.Chip
import cc.huhm.yotaipei.ui.ChipRow
import cc.huhm.yotaipei.ui.EmptyState
import cc.huhm.yotaipei.ui.ErrorState
import cc.huhm.yotaipei.ui.Field
import cc.huhm.yotaipei.ui.Hairline
import cc.huhm.yotaipei.ui.Icon
import cc.huhm.yotaipei.ui.IconAction
import cc.huhm.yotaipei.ui.LineBadge
import cc.huhm.yotaipei.ui.LineColors
import cc.huhm.yotaipei.ui.ListRow
import cc.huhm.yotaipei.ui.Loading
import cc.huhm.yotaipei.ui.PrimaryButton
import cc.huhm.yotaipei.ui.SecondaryButton
import cc.huhm.yotaipei.ui.SectionHeader
import cc.huhm.yotaipei.ui.Segmented
import cc.huhm.yotaipei.ui.Yo
import cc.huhm.yotaipei.ui.YoCard
import kotlinx.coroutines.delay

@Composable
fun TransitScreen(app: AppState) {
    var mode by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("mrt") }
    val c = Yo.colors
    Column(Modifier.fillMaxSize()) {
        Text(t("交通", "Transit"), style = Yo.type.display, color = c.text, modifier = Modifier.padding(start = 16.dp, top = 12.dp))
        Segmented(
            listOf("mrt" to t("捷運", "MRT"), "bus" to t("公車", "Bus"), "bike" to "YouBike"),
            mode, { mode = it }, Modifier.padding(16.dp).fillMaxWidth(),
        )
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(t("下車提醒", "Stop alarm"), { app.navigate(Route.Alarm) }, Modifier.weight(1f), icon = Icons.Outlined.NotificationsActive)
            SecondaryButton(t("出境規劃", "To the airport"), { app.navigate(Route.Departure) }, Modifier.weight(1f), icon = Icons.Outlined.Flight)
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (mode) {
                "mrt" -> MetroPane(app)
                "bus" -> BusPane(app)
                else -> BikePane(app)
            }
        }
    }
}

@Composable
private fun MetroPane(app: AppState) {
    val l = lang()
    val c = Yo.colors
    val lines = rememberLoad(app, "lines") { app.api.lines() }
    var station by remember { mutableStateOf(app.session.get("station") ?: "") }
    var lineId by remember { mutableStateOf("BL") }
    var tick by remember { mutableStateOf(0) }
    var board by remember { mutableStateOf<StationBoard?>(null) }
    var boardError by remember { mutableStateOf<String?>(null) }
    // 自動選最近的車站
    LaunchedEffect(lines.data, app.currentLocation()) {
        val loc = app.currentLocation()
        val all = lines.data?.lines.orEmpty()
        if (station.isBlank() && loc != null) {
            val nearest = all.flatMap { ln -> ln.stations.map { it to ln.id } }.filter { it.first.lat != null }
                .minByOrNull { (s, _) -> val a = s.lat!! - loc.first; val b = s.lng!! - loc.second; a * a + b * b }
            if (nearest != null) { station = nearest.first.nameZh; lineId = nearest.second }
        }
    }
    // 上次看的車站不在板南線時，路線也要跟著切過去
    LaunchedEffect(lines.data) {
        val all = lines.data?.lines.orEmpty()
        if (station.isNotBlank() && all.firstOrNull { it.id == lineId }?.stations?.none { it.nameZh == station } == true) {
            all.firstOrNull { ln -> ln.stations.any { it.nameZh == station } }?.let { lineId = it.id }
        }
    }
    // 換站時先清掉，不要讓上一站的到站時間掛在新站名下面
    LaunchedEffect(station) { board = null; boardError = null }
    LaunchedEffect(station, tick) {
        if (station.isBlank()) return@LaunchedEffect
        while (true) {
            try { board = app.api.station(station); boardError = null } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { boardError = app.errorText(e) }
            do { delay(30_000) } while (!app.visible)
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        val all = lines.data?.lines.orEmpty()
        if (lines.loading && all.isEmpty()) Loading()
        ChipRow {
            all.forEach { ln -> Chip(l.pick(ln.nameZh, ln.nameEn), lineId == ln.id, { lineId = ln.id }, dot = LineColors.of(ln.id)) }
        }
        Spacer(Modifier.height(8.dp))
        val ln: LineWithStations? = all.firstOrNull { it.id == lineId }
        if (ln != null) {
            ChipRow {
                ln.stations.forEach { s -> Chip(l.pick(s.nameZh, s.nameEn), station == s.nameZh, { station = s.nameZh; app.session.put("station", s.nameZh) }) }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (station.isBlank()) {
            EmptyState(t("選一個車站看列車到站倒數", "Pick a station to see arrivals"))
        } else {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (l == Lang.ZH) "${station}站" else station, style = Yo.type.title, color = c.text, modifier = Modifier.weight(1f))
                IconAction(Icons.Outlined.Refresh, t("重新整理", "Refresh"), { tick++ })
            }
            val b = board
            val err = boardError
            when {
                b == null && err != null -> ErrorState(err, onRetry = { tick++ })
                b == null -> Loading()
                b.board.isEmpty() -> EmptyState(l.pick(b.messageZh ?: "目前沒有列車資訊", b.messageEn ?: "No live train info right now"))
                else -> Column {
                    b.board.sortedBy { it.etaMin ?: 99 }.forEach { e ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(4.dp).height(36.dp).clip(cc.huhm.yotaipei.ui.PixelSmall).background(LineColors.of(e.lineId)))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(t("往 ", "To ") + l.pick(e.destinationZh, e.destinationEn), style = Yo.type.bodyStrong, color = c.text)
                                Text(all.firstOrNull { it.id == e.lineId }?.let { l.pick(it.nameZh, it.nameEn) } ?: e.lineId, style = Yo.type.small, color = c.textMuted)
                            }
                            Text(
                                when (val m = e.etaMin) { null -> "—"; 0 -> t("進站", "Arriving"); else -> t("$m 分", "$m min") },
                                style = Yo.type.title, color = if (e.etaMin == 0) c.accent else c.text,
                            )
                        }
                        Hairline(Modifier.padding(start = 32.dp))
                    }
                    DataStamp(t("交通部 TDX（每 30 秒更新）", "MOTC TDX (every 30 s)"), b.updatedAt, Modifier.padding(16.dp), live = b.source != "static", failed = err != null || b.failed, staleAfterMs = 3 * 60_000L)
                }
            }
            FirstLastCard(app, station)
            val alerts = b?.lines.orEmpty().filter { it.status == "alert" }
            alerts.forEach { a ->
                YoCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LineBadge(a.id)
                        Spacer(Modifier.width(8.dp))
                        Text(l.pick(a.messageZh ?: "", a.messageEn), style = Yo.type.small, color = c.warn)
                    }
                }
            }
        }
    }
}

/** 首末班車：晚上最怕錯過，末班車快到時用警示色 */
@Composable
private fun FirstLastCard(app: AppState, station: String) {
    val c = Yo.colors
    val l = lang()
    val h = rememberLoad(app, "fl", station, cacheKey = "fl|$station") { app.api.firstLast(station) }
    val items = h.data?.items.orEmpty()
    if (items.isEmpty()) return
    val now = taipeiTime(nowMillis())
    val nowMin = now.hour * 60 + now.minute
    YoCard(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth()) {
        Text(t("今天的首末班車", "First and last trains today"), style = Yo.type.bodyStrong, color = c.text)
        Spacer(Modifier.height(6.dp))
        items.forEach { x ->
            val lm = x.last.split(':').let { (it.getOrNull(0)?.toIntOrNull() ?: 0) * 60 + (it.getOrNull(1)?.toIntOrNull() ?: 0) }
            // 過了半夜的末班車（00:30）算在今天晚上
            val left = ((if (lm < 240) lm + 1440 else lm) - (if (nowMin < 240) nowMin + 1440 else nowMin))
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                if (x.line.isNotBlank()) { LineBadge(x.line); Spacer(Modifier.width(8.dp)) }
                Text(t("往 ", "To ") + l.pick(x.toZh, x.toEn), style = Yo.type.small, color = c.textSecondary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(x.first, style = Yo.type.small, color = c.textMuted)
                Text(" – ", style = Yo.type.small, color = c.textMuted)
                Text(x.last, style = Yo.type.bodyStrong, color = if (left in 0..60) c.warn else c.text)
            }
        }
    }
}

@Composable
private fun etaText(sec: Int?, zh: String, en: String): String {
    val l = lang()
    return when {
        sec == null -> l.pick(zh.ifBlank { "—" }, en)
        sec < 60 -> t("進站中", "Arriving")
        else -> t("${sec / 60} 分", "${sec / 60} min")
    }
}

@Composable
private fun BusPane(app: AppState) {
    var view by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("near") }
    var route by remember { mutableStateOf(app.session.get("bus") ?: "") }
    Column(Modifier.fillMaxSize()) {
        ChipRow(Modifier.padding(bottom = 8.dp)) {
            Chip(t("附近站牌", "Stops near me"), view == "near", { view = "near" })
            Chip(t("查路線", "By route"), view == "route", { view = "route" })
        }
        if (view == "near") BusNearPane(app) { r -> route = r; app.session.put("bus", r); view = "route" } else BusRoutePane(app, route) { r -> route = r; app.session.put("bus", r) }
    }
}

/** 附近站牌：不用知道要搭幾號，直接看身邊的站牌有什麼車、幾分鐘到 */
@Composable
private fun BusNearPane(app: AppState, onRoute: (String) -> Unit) {
    val c = Yo.colors
    val l = lang()
    val loc = app.liveLoc ?: app.currentLocation()
    // 走了約 100 公尺才重查
    val spot = loc?.let { kotlin.math.round(it.first * 1000) to kotlin.math.round(it.second * 1000) }
    var data by remember { mutableStateOf<cc.huhm.yotaipei.data.BusNear?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    val here by androidx.compose.runtime.rememberUpdatedState(loc)
    LaunchedEffect(spot, tick) {
        if (spot == null) return@LaunchedEffect
        while (true) {
            val p = here
            if (p != null) {
                try { data = app.api.busNear(p.first, p.second); error = null } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { error = app.errorText(e) }
            }
            do { delay(35_000) } while (!app.visible)
        }
    }
    val d = data
    when {
        loc == null -> Column { EmptyState(t("開啟定位就能看到身邊的公車站牌", "Turn on location to see bus stops near you")); TextActionRow(t("開啟定位", "Use my location")) { app.requestLocation() } }
        d == null && error != null -> ErrorState(error ?: "", onRetry = { tick++ })
        d == null -> Loading()
        d.stops.isEmpty() -> EmptyState(l.pick(d.messageZh ?: "附近沒有公車站牌", d.messageEn))
        else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            DataStamp(t("交通部 TDX", "MOTC TDX"), d.updatedAt, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), live = d.source == "tdx", failed = d.failed || error != null, staleAfterMs = 3 * 60_000L)
            d.stops.forEach { s ->
                Row(Modifier.fillMaxWidth().clickable { openMap(s.lat, s.lng, s.name + " 公車站") }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(l.pick(s.name, s.nameEn), style = Yo.type.heading, color = c.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(distanceText(s.distanceM, l) ?: "", style = Yo.type.small, color = c.textMuted)
                }
                s.routes.forEach { r ->
                    Row(Modifier.fillMaxWidth().clickable { onRoute(r.route) }.padding(start = 28.dp, end = 16.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(r.route, style = Yo.type.bodyStrong, color = c.text, modifier = Modifier.width(84.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (r.toZh.isBlank()) "" else t("往 ", "To ") + l.pick(r.toZh, r.toEn), style = Yo.type.small, color = c.textMuted, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(etaText(r.etaSec, r.statusZh, r.statusEn), style = Yo.type.bodyStrong, color = if (r.etaSec != null && r.etaSec < 180) c.accent else c.textSecondary)
                    }
                }
                Hairline()
            }
        }
    }
}

@Composable
private fun BusRoutePane(app: AppState, route: String, onRoute: (String) -> Unit) {
    val l = lang()
    val c = Yo.colors
    var query by remember(route) { mutableStateOf(route) }
    var data by remember(route) { mutableStateOf<BusEta?>(null) }
    var error by remember(route) { mutableStateOf<String?>(null) }
    var dir by remember(route) { mutableStateOf(0) }
    LaunchedEffect(route) {
        if (route.isBlank()) return@LaunchedEffect
        while (true) {
            try { data = app.api.bus(route); error = null } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { error = app.errorText(e) }
            if (data?.items?.isEmpty() == true) break // 查無路線就不用一直重查
            do { delay(30_000) } while (!app.visible)
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Field(query, { query = it.take(12) }, null, t("路線，例如 307、橘1", "Route, e.g. 307"), Modifier.weight(1f), leading = Icons.Outlined.Search)
            Spacer(Modifier.width(8.dp))
            PrimaryButton(t("查詢", "Go"), { onRoute(query.trim()) })
        }
        Spacer(Modifier.height(12.dp))
        val d = data
        when {
            route.isBlank() -> EmptyState(t("輸入公車路線看到站時間，台北市和新北市都可以查", "Enter a route to see arrivals (Taipei and New Taipei)"))
            d == null && error != null -> ErrorState(error ?: "")
            d == null -> Loading()
            d.items.isEmpty() -> {
                EmptyState(l.pick(d.messageZh ?: "查無資料", d.messageEn))
                if (d.similar.isNotEmpty()) ChipRow { d.similar.forEach { r -> Chip(r, false, { onRoute(r) }) } }
            }
            else -> {
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(d.route, style = Yo.type.title, color = c.text)
                    Spacer(Modifier.width(8.dp))
                    d.cityZh?.let { Text(l.pick(it, d.cityEn), style = Yo.type.small, color = c.textMuted) }
                }
                DataStamp(t("交通部 TDX（每 30 秒更新）", "MOTC TDX (every 30 s)"), d.updatedAt, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), live = d.source != "static", failed = error != null || d.failed, staleAfterMs = 3 * 60_000L)
                val dirs = d.items.map { it.direction }.distinct().sorted()
                val shown = if (dir in dirs) dir else dirs.first()
                if (dirs.size > 1) {
                    Segmented(dirs.map { x ->
                        val to = d.headsigns.firstOrNull { it.direction == x }
                        x.toString() to (if (to != null) t("往 ${to.zh.take(8)}", "To ${to.en.take(14)}") else if (x == 0) t("去程", "Outbound") else t("返程", "Inbound"))
                    }, shown.toString(), { dir = it.toInt() }, Modifier.padding(horizontal = 16.dp).fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                }
                d.items.filter { it.direction == shown }.forEachIndexed { i, s ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", style = Yo.type.label, color = c.textMuted, modifier = Modifier.width(28.dp))
                        Text(l.pick(s.stopZh, s.stopEn), style = Yo.type.body, color = c.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            etaText(s.etaSec, s.statusZh, s.statusEn), style = Yo.type.bodyStrong,
                            color = if (s.etaSec != null && s.etaSec < 180) c.accent else c.textSecondary,
                        )
                    }
                    Hairline(Modifier.padding(start = 44.dp))
                }
            }
        }
    }
}

@Composable
private fun BikePane(app: AppState) {
    val l = lang()
    val c = Yo.colors
    val loc = app.currentLocation()
    var q by remember { mutableStateOf("") }
    var debounced by remember { mutableStateOf("") }
    LaunchedEffect(q) { delay(350); debounced = q.trim() }
    val spot = loc?.let { kotlin.math.round(it.first * 1000) to kotlin.math.round(it.second * 1000) }
    val h = rememberLoad(app, spot, debounced, sticky = true) { app.api.youbike(loc?.first, loc?.second, debounced.ifEmpty { null }) }
    // 車位一直在變：開著這頁就每分鐘更新
    LaunchedEffect(Unit) { while (true) { delay(60_000); if (app.visible) h.reload() } }
    Column(Modifier.fillMaxSize()) {
        Field(q, { q = it }, null, t("站名或地址", "Station or address"), Modifier.padding(horizontal = 16.dp), leading = Icons.Outlined.Search)
        if (loc == null) TextActionRow(t("使用目前位置找最近的站", "Use my location")) { app.requestLocation() }
        Box(Modifier.weight(1f)) {
            Loaded(h) { r ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    DataStamp(t("台北市、新北市開放資料 YouBike", "Taipei & New Taipei open data · YouBike"), r.updatedAt, Modifier.padding(horizontal = 16.dp, vertical = 4.dp), failed = r.failed && r.items.isEmpty(), staleAfterMs = 10 * 60_000L)
                    if (r.items.isEmpty()) EmptyState(t("找不到站點", "No stations found"))
                    r.items.take(40).forEach { s ->
                        ListRow(
                            l.pick(s.nameZh, s.nameEn),
                            subtitle = listOfNotNull(s.addressZh.takeIf { l == Lang.ZH }, distanceText(s.distanceM, l)).joinToString(" · "),
                            onClick = { openMap(s.lat, s.lng, (if (s.nameZh.contains("YouBike", true)) s.nameZh else "YouBike " + s.nameZh) + " " + s.addressZh) },
                            trailing = {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(t("可借 ${s.rent}", "Bikes ${s.rent}"), style = Yo.type.bodyStrong, color = if (s.rent == 0) c.bad else c.text)
                                    Text(t("可還 ${s.ret}", "Docks ${s.ret}"), style = Yo.type.small, color = c.textMuted)
                                }
                            },
                        )
                        Hairline(Modifier.padding(start = 16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun TextActionRow(text: String, onClick: () -> Unit) {
    Text(text, style = Yo.type.small, color = Yo.colors.accent, modifier = Modifier.clickable(onClick = onClick).padding(16.dp))
}

// ---------------- 下車提醒 ----------------
/** App 層：提醒開著時每 5 秒檢查一次，切到別的頁面也會繼續 */
@Composable
fun AlarmTicker(app: AppState) {
    val a = app.alarm ?: return
    LaunchedEffect(a.startedAt, a.to) {
        var asked = 0L
        while (true) {
            val cur = app.alarm ?: break
            val now = nowMillis()
            val run = now - cur.startedAt
            val loc = app.liveLoc ?: app.currentLocation()
            val near = if (cur.lat != null && cur.lng != null && loc != null) {
                val dy = (cur.lat - loc.first) * 111_000
                val dx = (cur.lng - loc.second) * 101_000
                dy * dy + dx * dx < 600.0 * 600.0
            } else false
            // 剛上車的一分鐘內不算（起站可能就在目的站旁邊）
            if (!cur.warned && run > 60_000 && (cur.left(now) <= 1 || near)) {
                app.alarm = cur.copy(warned = true)
                alertUser(app.tr("快到站了", "Almost there"), app.tr("下一站就是 ${cur.to}，準備下車", "${cur.to} is next — get ready to get off"))
            }
            // 到站五分鐘後自動關掉
            if (run > cur.stops * cur.perStopMs + 5 * 60_000L) { app.alarm = null; break }
            if (now - asked > 20_000) { asked = now; app.requestLocation() }
            delay(5_000)
        }
    }
}

/** 其他頁面底部的提醒列 */
@Composable
fun AlarmMiniBar(app: AppState, modifier: Modifier = Modifier) {
    val c = Yo.colors
    val a = app.alarm ?: return
    var now by remember { mutableStateOf(nowMillis()) }
    LaunchedEffect(a.startedAt) { while (true) { now = nowMillis(); delay(5_000) } }
    val left = a.left(now)
    Row(
        modifier.fillMaxWidth().clip(cc.huhm.yotaipei.ui.PixelCard).background(if (a.warned) c.accent else c.surface).clickable { app.navigate(Route.Alarm) }.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.NotificationsActive, null, Modifier.size(18.dp), tint = if (a.warned) c.accentText else c.accent)
        Spacer(Modifier.width(8.dp))
        Text(
            if (a.warned) t("準備在 ${a.to} 下車", "Get off at ${a.to}") else t("到 ${a.to} 約還有 $left 站", "About $left stops to ${a.to}"),
            style = Yo.type.small, color = if (a.warned) c.accentText else c.text, modifier = Modifier.weight(1f), maxLines = 1,
        )
        Text(t("關掉", "Stop"), style = Yo.type.small, color = if (a.warned) c.accentText else c.textMuted, modifier = Modifier.clickable { app.alarm = null }.padding(6.dp))
    }
}

@Composable
fun AlarmScreen(app: AppState) {
    val l = lang()
    val c = Yo.colors
    val lines = rememberLoad(app, "lines", cacheKey = "metro-lines") { app.api.lines() }
    var lineId by remember { mutableStateOf("BL") }
    var from by remember { mutableStateOf<String?>(null) }
    var to by remember { mutableStateOf<String?>(null) }
    var now by remember { mutableStateOf(nowMillis()) }
    LaunchedEffect(app.alarm != null) { while (app.alarm != null) { now = nowMillis(); delay(5_000) } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val all = lines.data?.lines.orEmpty()
        if (lines.loading && all.isEmpty()) Loading()
        if (all.isEmpty() && lines.error != null) ErrorState(lines.error ?: "", onRetry = { lines.reload() })
        val armed = app.alarm
        if (armed != null) {
            val left = armed.left(now)
            YoCard(Modifier.padding(16.dp).fillMaxWidth()) {
                Text(t("提醒已開啟", "Alarm on"), style = Yo.type.label, color = c.accent)
                Text("${armed.from} → ${armed.to}", style = Yo.type.title, color = c.text)
                Spacer(Modifier.height(8.dp))
                Text(if (left > 0) t("約還有 $left 站", "About $left stops to go") else t("應該到站了", "You should be there"), style = Yo.type.number, color = c.text)
                Text(t("可以離開這一頁做別的事，快到時會通知你。以每站 2.5 分鐘估算，接近目的站時也會用定位提醒。", "Feel free to use other pages — we'll alert you. Estimated at 2.5 min per stop, plus location near the stop."), style = Yo.type.small, color = c.textMuted)
                Spacer(Modifier.height(12.dp))
                SecondaryButton(t("取消提醒", "Cancel alarm"), { app.alarm = null }, Modifier.fillMaxWidth())
            }
        } else {
            Text(t("選擇路線", "Line"), style = Yo.type.label, color = c.textSecondary, modifier = Modifier.padding(start = 16.dp, top = 12.dp))
            ChipRow { all.forEach { ln -> Chip(l.pick(ln.nameZh, ln.nameEn), lineId == ln.id, { lineId = ln.id; from = null; to = null }, dot = LineColors.of(ln.id)) } }
            val ln = all.firstOrNull { it.id == lineId }
            if (ln != null) {
                Text(t("上車站", "From"), style = Yo.type.label, color = c.textSecondary, modifier = Modifier.padding(start = 16.dp))
                ChipRow { ln.stations.forEach { s -> Chip(l.pick(s.nameZh, s.nameEn), from == s.nameZh, { from = s.nameZh }) } }
                Text(t("下車站", "To"), style = Yo.type.label, color = c.textSecondary, modifier = Modifier.padding(start = 16.dp))
                ChipRow { ln.stations.forEach { s -> Chip(l.pick(s.nameZh, s.nameEn), to == s.nameZh, { to = s.nameZh }) } }
                val fi = ln.stations.indexOfFirst { it.nameZh == from }
                val ti = ln.stations.indexOfFirst { it.nameZh == to }
                val count = if (fi >= 0 && ti >= 0) kotlin.math.abs(ti - fi) else 0
                if (count > 0) {
                    Text(t("共 $count 站，約 ${count * 5 / 2} 分鐘", "$count stops, about ${count * 5 / 2} min"), style = Yo.type.body, color = c.text, modifier = Modifier.padding(horizontal = 16.dp))
                }
                PrimaryButton(t("開始提醒", "Start alarm"), {
                    val target = ln.stations[ti]
                    app.alarm = cc.huhm.yotaipei.RideAlarm(from ?: "", target.nameZh, count, nowMillis(), target.lat, target.lng)
                    app.requestLocation()
                }, Modifier.padding(horizontal = 16.dp).fillMaxWidth(), enabled = count > 0)
                Text(t("保持 App 開啟；Android 會跳出通知並震動", "Keep the app open; Android shows a notification and vibrates"), style = Yo.type.small, color = c.textMuted, modifier = Modifier.padding(horizontal = 16.dp))
            }
        }
    }
}

// ---------------- 出境規劃 ----------------
@Composable
fun DepartureScreen(app: AppState) {
    val l = lang()
    val c = Yo.colors
    val tomorrow = taipeiTime(nowMillis() + 86_400_000L)
    var flight by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("${tomorrow.year}-${pad2(tomorrow.month)}-${pad2(tomorrow.day)}") }
    var time by remember { mutableStateOf("") }
    var airport by remember { mutableStateOf("TPE") }
    var intown by remember { mutableStateOf(true) }
    var plan by remember { mutableStateOf<DeparturePlan?>(null) }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Field(flight, { flight = it.uppercase().take(8) }, t("班機號碼（今天或明天的航班）", "Flight number (today or tomorrow)"), "CI100", leading = Icons.Outlined.Flight)
        Text(t("或直接輸入起飛時間", "Or enter the departure time"), style = Yo.type.small, color = c.textMuted)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(date, { date = it.take(10) }, t("日期", "Date"), "2026-12-21", Modifier.weight(1f))
            Field(time, { time = it.take(5) }, t("時間", "Time"), "15:30", Modifier.weight(1f))
        }
        Segmented(listOf("TPE" to t("桃園機場", "Taoyuan TPE"), "TSA" to t("松山機場", "Songshan TSA")), airport, { airport = it }, Modifier.fillMaxWidth())
        if (airport == "TPE") {
            Row(Modifier.clickable { intown = !intown }, verticalAlignment = Alignment.CenterVertically) {
                Chip(if (intown) t("要預辦登機", "Use in-town check-in") else t("不預辦登機", "No in-town check-in"), intown, { intown = !intown })
            }
        }
        PrimaryButton(t("幫我排時間", "Plan it"), {
            busy = true
            app.act {
                try {
                    val loc = app.currentLocation()
                    plan = app.api.departure(flight.trim().ifEmpty { null }, if (time.isNotBlank()) "$date $time" else null, airport, intown, loc?.first, loc?.second)
                } finally { busy = false }
            }
        }, Modifier.fillMaxWidth(), enabled = flight.isNotBlank() || time.length >= 4, loading = busy)
        val p = plan
        if (p != null) {
            YoCard(Modifier.fillMaxWidth()) {
                Text(t("最晚出發", "Leave by"), style = Yo.type.label, color = c.accent)
                Text(p.leaveByText, style = Yo.type.number, color = c.text)
                p.flight?.let { f ->
                    Text(
                        listOfNotNull(f.flight, f.destination.takeIf { it.isNotBlank() }?.let { "→ $it" }, f.terminal?.let { t("第 $it 航廈", "Terminal $it") }, f.remark.takeIf { it.isNotBlank() }).joinToString(" · "),
                        style = Yo.type.small, color = c.textSecondary,
                    )
                }
                Spacer(Modifier.height(12.dp))
                p.steps.forEach { s ->
                    Row(Modifier.padding(vertical = 6.dp)) {
                        Text(s.time, style = Yo.type.bodyStrong, color = c.text, modifier = Modifier.width(56.dp))
                        Text(l.pick(s.zh, s.en), style = Yo.type.body, color = c.textSecondary, modifier = Modifier.weight(1f))
                    }
                }
                p.notes.forEach { n -> Text("· " + l.pick(n.zh, n.en), style = Yo.type.small, color = c.warn) }
            }
            if (p.airport == "TPE") {
                SectionHeader(t("市區預辦登機", "In-town check-in"), Modifier.padding(top = 4.dp))
                p.intown.stations.forEach { s -> Text("${l.pick(s.nameZh, s.nameEn)}  ${s.open}–${s.close}", style = Yo.type.small, color = c.text) }
                (if (l == Lang.ZH) p.intown.rulesZh else p.intown.rulesEn).forEach { r -> Text("· $r", style = Yo.type.small, color = c.textSecondary) }
            }
        }
    }
}
