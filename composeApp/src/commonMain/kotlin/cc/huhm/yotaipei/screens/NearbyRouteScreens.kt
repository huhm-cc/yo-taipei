package cc.huhm.yotaipei.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.DirectionsBike
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.DirectionsSubway
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material.icons.outlined.TransferWithinAStation
import cc.huhm.yotaipei.ui.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import cc.huhm.yotaipei.AppState
import cc.huhm.yotaipei.Route
import cc.huhm.yotaipei.data.Place
import cc.huhm.yotaipei.data.RoutePlan
import cc.huhm.yotaipei.data.RouteStep
import cc.huhm.yotaipei.data.TransitRoute
import cc.huhm.yotaipei.nowMillis
import cc.huhm.yotaipei.t
import cc.huhm.yotaipei.ui.Chip
import cc.huhm.yotaipei.ui.ChipRow
import cc.huhm.yotaipei.ui.DialogFrame
import cc.huhm.yotaipei.ui.EmptyState
import cc.huhm.yotaipei.ui.ErrorState
import cc.huhm.yotaipei.ui.Field
import cc.huhm.yotaipei.ui.Hairline
import cc.huhm.yotaipei.ui.Loading
import cc.huhm.yotaipei.ui.MapMarker
import cc.huhm.yotaipei.ui.PixelCard
import cc.huhm.yotaipei.ui.PixelMap
import cc.huhm.yotaipei.ui.PixelSmall
import cc.huhm.yotaipei.ui.PrimaryButton
import cc.huhm.yotaipei.ui.SecondaryButton
import cc.huhm.yotaipei.ui.Segmented
import cc.huhm.yotaipei.ui.Yo
import cc.huhm.yotaipei.ui.YoCard
import kotlinx.coroutines.delay

// ======================= 附近商店 =======================

private val NEARBY_GROUPS = listOf(
    null to ("全部" to "All"), "food" to ("美食" to "Food"), "shop" to ("購物" to "Shops"),
    "service" to ("生活服務" to "Services"), "sight" to ("景點" to "Sights"), "stay" to ("住宿" to "Stay"),
)

@Composable
fun NearbyScreen(app: AppState) {
    val c = Yo.colors
    var grp by remember { mutableStateOf<String?>(null) }
    var openOnly by remember { mutableStateOf(false) }
    var recenter by remember { mutableStateOf(0) }
    var q by remember { mutableStateOf("") }
    var view by remember { mutableStateOf("list") }
    var searchResults by remember { mutableStateOf<List<Place>?>(null) }
    var searching by remember { mutableStateOf(false) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    val loc = app.liveLoc ?: app.currentLocation()

    LaunchedEffect(Unit) {
        // 進到這頁就馬上更新一次（之後由 App 每分鐘更新）
        app.autoLocate = true
        app.tickNearby(force = true)
        while (true) { delay(10_000); tick++ }
    }
    LaunchedEffect(q) {
        val s = q.trim()
        if (s.isEmpty()) { searchResults = null; searchError = null; return@LaunchedEffect }
        delay(450)
        searching = true
        searchError = null
        try {
            searchResults = app.api.searchShops(s, loc?.first, loc?.second).items
            app.session.searched(s)
        } catch (e: Throwable) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            searchError = app.errorText(e)
        }
        searching = false
    }

    val nearby = app.nearby
    val base: List<Place> = searchResults ?: nearby?.items.orEmpty()
    val items = base.filter { (grp == null || it.grp == grp) && (!openOnly || it.openNow == true) }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(q, { q = it }, placeholder = t("搜尋任何店家，例如：鼎泰豐、全聯、咖啡", "Search any shop"), leading = Icons.Outlined.Search, modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                val status = when {
                    searchResults != null -> t("找到 ${items.size} 家", "${items.size} found")
                    loc == null -> t("開啟定位就能看到你附近的店", "Turn on location to see shops near you")
                    nearby == null -> t("正在找附近的店…", "Finding shops nearby…")
                    else -> {
                        val sec = ((nowMillis() - nearby.updatedAt) / 1000).coerceAtLeast(0) + tick * 0
                        val ago = if (sec < 60) t("剛剛更新", "Just updated") else t("${sec / 60} 分鐘前更新", "Updated ${sec / 60} min ago")
                        if (nearby.pending) t("這一帶第一次有人來，正在收集店家，幾分鐘後會自動補上", "Collecting shops around here")
                        else t("半徑 ${nearby.radius} 公尺內 ${nearby.total} 家 · $ago · 每分鐘自動更新", "${nearby.total} within ${nearby.radius} m · $ago")
                    }
                }
                Text(status, style = Yo.type.small, color = c.textSecondary, modifier = Modifier.weight(1f))
                if (app.nearbyLoading || searching) Text(t("更新中", "Updating"), style = Yo.type.label, color = c.textMuted)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                SecondaryButton(t("貼上地圖連結", "Paste map link"), { app.dialog = { MapLinkDialog(app) } }, icon = Icons.Outlined.Link)
                if (loc == null) SecondaryButton(t("開啟定位", "Use location"), { app.autoLocate = true; app.tickNearby(force = true) }, icon = Icons.Outlined.MyLocation)
                Spacer(Modifier.weight(1f))
                Segmented(listOf("list" to t("清單", "List"), "map" to t("地圖", "Map")), view, { view = it })
            }
        }
        ChipRow(Modifier.padding(bottom = 8.dp)) {
            Chip(t("現在有開", "Open now"), openOnly, { openOnly = !openOnly })
            NEARBY_GROUPS.forEach { (id, n) -> Chip(t(n.first, n.second), grp == id, { grp = id }) }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                searchError != null -> ErrorState(searchError ?: "")
                items.isEmpty() && (searching || (nearby == null && loc != null && searchResults == null)) -> Loading()
                items.isEmpty() -> EmptyState(
                    if (searchResults != null) t("找不到這家店，可以試試貼上地圖連結", "Not found. Try pasting a map link")
                    else if (nearby?.pending == true) t("正在收集這一帶的店家，幾分鐘後會自動出現", "Collecting shops around here. Check back in a few minutes")
                    else if (openOnly) t("附近沒有確定營業中的店", "Nothing confirmed open nearby")
                    else t("這附近沒有店家", "No shops nearby"),
                )
                view == "map" -> {
                    val center = loc ?: items.first().let { (it.lat ?: 25.0478) to (it.lng ?: 121.517) }
                    PixelMap(
                        app.api, center.first, center.second,
                        items.filter { it.lat != null && it.lng != null }.take(150).map { p -> MapMarker(p.id, p.lat!!, p.lng!!, p.name, onClick = { app.navigate(Route.PlaceDetail(p.id)) }, sub = p.address) },
                        Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                        zoom = 17, me = loc, onLocate = { app.tickNearby(force = true); recenter++ }, recenter = recenter, cluster = true,
                    )
                }
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(items, key = { it.id }) { p ->
                        PlaceRow(app, p)
                        Hairline(Modifier.padding(start = 16.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun MapLinkDialog(app: AppState) {
    val c = Yo.colors
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    DialogFrame(t("貼上地圖連結", "Paste a map link"), onDismiss = { app.dialog = null }) {
        Text(
            t("在 Google 地圖、Apple 地圖或 OpenStreetMap 打開店家，按「分享」複製連結貼到這裡，就會自動抓到店名、地址和位置。", "Share a place from Google Maps, Apple Maps or OpenStreetMap and paste the link here."),
            style = Yo.type.small, color = c.textSecondary,
        )
        Spacer(Modifier.height(8.dp))
        Field(text, { text = it }, placeholder = "https://maps.app.goo.gl/…", singleLine = false, minLines = 2, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(12.dp))
        PrimaryButton(t("解析並加入", "Add place"), {
            busy = true
            app.act {
                try {
                    val r = app.api.placeFromLink(text)
                    app.dialog = null
                    app.toast(
                        when (r.matched) {
                            "created" -> app.tr("已新增「${r.place.name}」", "Added ${r.place.name}")
                            else -> app.tr("找到「${r.place.name}」", "Found ${r.place.name}")
                        },
                    )
                    app.navigate(Route.PlaceDetail(r.place.id))
                } finally { busy = false }
            }
        }, Modifier.fillMaxWidth(), enabled = text.isNotBlank(), loading = busy)
    }
}

// ======================= 交通規劃 =======================

private data class Origin(val name: String, val lat: Double, val lng: Double, val mine: Boolean)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoutePlanScreen(app: AppState, target: Route.Plan) {
    val c = Yo.colors
    // 目的地：有 id 時先載入地點
    var dest by remember(target) { mutableStateOf(if (target.lat != null && target.lng != null) Triple(target.name ?: "目的地", target.lat, target.lng) else null) }
    var destError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(target) {
        if (dest == null && target.placeId != null) {
            try {
                val p = app.api.place(target.placeId, null, null).place
                if (p.lat != null && p.lng != null) dest = Triple(p.name, p.lat, p.lng) else destError = app.tr("這個地點沒有位置資料", "This place has no location")
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                destError = app.errorText(e)
            }
        }
    }
    var origin by remember { mutableStateOf<Origin?>(null) }
    var locFailed by remember { mutableStateOf(false) }
    var departAt by remember { mutableStateOf("") }
    var plan by remember { mutableStateOf<RoutePlan?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(0) }
    var runId by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        val l = app.liveLoc ?: app.currentLocation()
        if (l != null) origin = Origin(app.tr("目前位置", "My location"), l.first, l.second, true)
        app.requestLocation { r ->
            val live = app.liveLoc ?: r
            if (live != null) { if (origin == null || origin?.mine == true) origin = Origin(app.tr("目前位置", "My location"), live.first, live.second, true) } else if (origin == null) locFailed = true
        }
    }
    LaunchedEffect(origin, dest, runId) {
        val o = origin ?: return@LaunchedEffect
        val d = dest ?: return@LaunchedEffect
        loading = true; error = null
        try {
            plan = app.api.planRoute(o.lat, o.lng, o.name, d.second, d.third, d.first, departAt.trim().takeIf { Regex("^\\d{1,2}:\\d{2}$").matches(it) })
            selected = 0
        } catch (e: Throwable) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            plan = null
            error = app.errorText(e)
        }
        loading = false
    }

    ScrollPage {
        YoCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
            EndpointRow(t("出發", "From"), origin?.name ?: if (locFailed) t("還沒有位置，請選擇出發地", "Choose a starting point") else t("定位中…", "Locating…"), c.good)
            Row(Modifier.padding(start = 34.dp, top = 2.dp, bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(t("換出發地", "Change"), style = Yo.type.small, color = c.accent, modifier = Modifier.clickable {
                    app.dialog = { SpotPickerDialog(app, app.tr("選擇出發地", "Choose a starting point")) { n, la, ln -> origin = Origin(n, la, ln, false) } }
                })
                Text(t("用目前位置", "Use my location"), style = Yo.type.small, color = c.accent, modifier = Modifier.clickable {
                    app.requestLocation { r -> val live = app.liveLoc ?: r; if (live != null) origin = Origin(app.tr("目前位置", "My location"), live.first, live.second, true) else app.toast(app.tr("無法取得位置", "Location unavailable")) }
                })
                // 去程看完直接看回程
                Text(t("對調", "Swap"), style = Yo.type.small, color = c.accent, modifier = Modifier.clickable {
                    val o = origin; val d = dest
                    if (o != null && d != null) { origin = Origin(d.first, d.second, d.third, false); dest = Triple(if (o.mine) app.tr("我的位置", "My location") else o.name, o.lat, o.lng) }
                })
            }
            EndpointRow(t("抵達", "To"), dest?.first ?: destError ?: t("載入中…", "Loading…"), c.bad)
            Text(t("換目的地", "Change"), style = Yo.type.small, color = c.accent, modifier = Modifier.padding(start = 34.dp).clickable {
                app.dialog = { SpotPickerDialog(app, app.tr("選擇目的地", "Choose a destination")) { n, la, ln -> destError = null; dest = Triple(n, la, ln) } }
            })
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(departAt, { departAt = it }, placeholder = t("現在（或 18:30）", "Now (or 18:30)"), modifier = Modifier.weight(1f))
                SecondaryButton(t("重新規劃", "Re-plan"), { runId++ })
            }
        }
        when {
            destError != null -> ErrorState(destError ?: "")
            origin == null && locFailed -> EmptyState(t("請開啟定位，或按「換出發地」選一個起點", "Turn on location or choose a starting point"))
            loading -> Loading()
            error != null -> Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ErrorState(error ?: "", onRetry = { runId++ })
                dest?.let { d ->
                    SecondaryButton(t("改用 Google 地圖規劃", "Open in Google Maps"), {
                        cc.huhm.yotaipei.openExternalUrl("https://www.google.com/maps/dir/?api=1&travelmode=transit&destination=" + (d.first + " 台北").encodeQuery())
                    }, icon = Icons.Outlined.Map)
                }
            }
            plan != null -> {
                val routes = plan!!.routes
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(t("${routes.size} 種走法，點一下看詳細路線", "${routes.size} options"), style = Yo.type.small, color = c.textSecondary)
                    if (plan!!.estimated) Text(t("時間為估算，公車到站請以站牌或「交通」頁為準", "Times are estimates. Check live arrivals in Transit"), style = Yo.type.small, color = c.textMuted)
                    routes.forEachIndexed { i, r -> RouteSummaryCard(r, i == selected) { selected = i } }
                }
                routes.getOrNull(selected)?.let { r ->
                    RouteMap(app, plan!!, r)
                    RouteTimeline(r)
                }
            }
        }
        Text(t("路線資料：交通部 TDX 運輸資料流通服務", "Route data: MOTC TDX"), style = Yo.type.label, color = c.textMuted, modifier = Modifier.padding(horizontal = 16.dp))
    }
}

@Composable
private fun EndpointRow(label: String, value: String, dot: Color) {
    val c = Yo.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(PixelSmall).background(dot))
        Spacer(Modifier.width(8.dp))
        Text(label, style = Yo.type.label, color = c.textMuted, modifier = Modifier.width(40.dp))
        Text(value, style = Yo.type.bodyStrong, color = c.text, maxLines = 2)
    }
}

/** 選地點：常用地點（家、公司）、最近看過的、或搜尋；常用地點只存在這台裝置 */
@Composable
private fun SpotPickerDialog(app: AppState, title: String, onPick: (String, Double, Double) -> Unit) {
    val c = Yo.colors
    var q by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    // 正在設定哪一個常用地點（null = 一般選擇）
    var saving by remember { mutableStateOf<String?>(null) }
    val labels = listOf("home" to t("家", "Home"), "work" to t("公司", "Work"), "stay" to t("住宿", "Hotel"))
    LaunchedEffect(q) {
        if (q.isBlank()) { results = emptyList(); return@LaunchedEffect }
        delay(400)
        busy = true
        results = (try { app.api.searchShops(q.trim(), app.lat, app.lng).items } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Throwable) { emptyList<Place>() }).filter { it.lat != null && it.lng != null }
        busy = false
    }
    DialogFrame(saving?.let { id -> t("把哪裡設成「${labels.first { it.first == id }.second}」？", "Set ${labels.first { it.first == id }.second}") } ?: title, onDismiss = { app.dialog = null }) {
        if (saving == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                labels.forEach { (id, name) ->
                    val s = app.session.spots.firstOrNull { it.label == id }
                    Chip(if (s != null) name else "+ $name", false, { if (s != null) { app.dialog = null; onPick(s.name, s.lat, s.lng) } else saving = id })
                }
            }
            app.session.spots.forEach { s ->
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${labels.firstOrNull { it.first == s.label }?.second ?: s.label}：${s.name}", style = Yo.type.label, color = c.textMuted, modifier = Modifier.weight(1f), maxLines = 1)
                    Text(t("更換", "Change"), style = Yo.type.label, color = c.accent, modifier = Modifier.clickable { saving = s.label }.padding(4.dp))
                    Text(t("移除", "Remove"), style = Yo.type.label, color = c.textMuted, modifier = Modifier.clickable { app.session.saveSpot(s.label, null) }.padding(4.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Field(q, { q = it }, placeholder = t("輸入地點或店名，例如：台北車站", "Place or shop name"), leading = Icons.Outlined.Search, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        if (busy) Text(t("搜尋中…", "Searching…"), style = Yo.type.small, color = c.textMuted)
        Column(Modifier.heightIn(max = 300.dp).fillMaxWidth()) {
            LazyColumn {
                items(results.take(20), key = { it.id }) { p ->
                    Column(Modifier.fillMaxWidth().clickable {
                        val la = p.lat; val ln = p.lng
                        if (la != null && ln != null) {
                            val id = saving
                            if (id != null) { app.session.saveSpot(id, cc.huhm.yotaipei.data.NamedSpot(id, p.name, la, ln)); saving = null; q = "" } else { app.dialog = null; onPick(p.name, la, ln) }
                        }
                    }.padding(vertical = 8.dp)) {
                        Text(p.name, style = Yo.type.bodyStrong, color = c.text)
                        p.address?.let { Text(it, style = Yo.type.small, color = c.textMuted, maxLines = 1) }
                    }
                    Hairline()
                }
            }
        }
        if (saving != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val here = app.liveLoc ?: app.currentLocation()
                if (here != null) SecondaryButton(t("用現在的位置", "Use where I am"), {
                    val id = saving
                    if (id != null) app.session.saveSpot(id, cc.huhm.yotaipei.data.NamedSpot(id, labels.first { it.first == id }.second, here.first, here.second))
                    saving = null
                })
                SecondaryButton(t("返回", "Back"), { saving = null })
            }
        }
    }
}

private fun modeIcon(mode: String?): ImageVector = when (mode) {
    "metro", "lrt" -> Icons.Outlined.DirectionsSubway
    "train", "hsr" -> Icons.Outlined.Train
    "bike" -> Icons.Outlined.DirectionsBike
    "walk" -> Icons.AutoMirrored.Outlined.DirectionsWalk
    else -> Icons.Outlined.DirectionsBus
}

private fun parseColor(hex: String?, fallback: Color): Color {
    val h = hex?.removePrefix("#") ?: return fallback
    val v = h.toLongOrNull(16) ?: return fallback
    return if (h.length == 6) Color(0xFF000000 or v) else fallback
}

private fun walkText(m: Int): String = if (m >= 1000) "${(m / 100) / 10.0} 公里" else "$m 公尺"

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RouteSummaryCard(r: TransitRoute, selected: Boolean, onClick: () -> Unit) {
    val c = Yo.colors
    Column(
        Modifier.fillMaxWidth().clip(PixelCard).background(if (selected) c.accentSoft else c.surface).clickable(onClick = onClick).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t("${r.minutes} 分鐘", "${r.minutes} min"), style = Yo.type.title, color = c.text)
            Spacer(Modifier.width(8.dp))
            Text("${r.start} – ${r.end}", style = Yo.type.small, color = c.textSecondary, modifier = Modifier.weight(1f))
            r.fare?.let { Text("$$it", style = Yo.type.bodyStrong, color = c.text) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            r.steps.forEachIndexed { i, s ->
                if (s.kind == "station") return@forEachIndexed
                if (i > 0) Text("›", style = Yo.type.small, color = c.textMuted)
                if (s.kind == "ride") {
                    val col = parseColor(s.color, c.accent)
                    Row(Modifier.clip(PixelSmall).background(col).padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(modeIcon(s.mode), null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(3.dp))
                        Text(s.line ?: s.modeZh ?: "", style = Yo.type.label, color = Color.White)
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(modeIcon("walk"), null, tint = c.textSecondary, modifier = Modifier.size(14.dp))
                        Text("${s.minutes}", style = Yo.type.label, color = c.textSecondary)
                    }
                }
            }
        }
        Text(
            t("轉乘 ${r.transfers} 次 · 步行 ${walkText(r.walkMeters)}", "${r.transfers} transfers · walk ${r.walkMeters} m"),
            style = Yo.type.small, color = c.textMuted,
        )
    }
}

@Composable
private fun RouteMap(app: AppState, plan: RoutePlan, r: TransitRoute) {
    val pts = buildList {
        plan.from.lat?.let { la -> plan.from.lng?.let { add(la to it) } }
        r.steps.forEach { s ->
            s.from.lat?.let { la -> s.from.lng?.let { add(la to it) } }
            s.stops.forEach { st -> st.lat?.let { la -> st.lng?.let { add(la to it) } } }
            s.to.lat?.let { la -> s.to.lng?.let { add(la to it) } }
        }
        plan.to.lat?.let { la -> plan.to.lng?.let { add(la to it) } }
    }
    if (pts.size < 2) return
    val markers = buildList {
        val f = pts.first(); val l = pts.last()
        add(MapMarker("from", f.first, f.second, plan.from.name ?: "出發", color = Yo.colors.good))
        r.steps.filter { it.kind == "ride" }.forEach { s ->
            s.from.lat?.let { la -> s.from.lng?.let { add(MapMarker("b-" + s.from.name + la, la, it, (s.from.name ?: "") + " 上車")) } }
            s.to.lat?.let { la -> s.to.lng?.let { add(MapMarker("a-" + s.to.name + la, la, it, (s.to.name ?: "") + " 下車")) } }
        }
        add(MapMarker("to", l.first, l.second, plan.to.name ?: "目的地", color = Yo.colors.bad))
    }
    val lat = (pts.minOf { it.first } + pts.maxOf { it.first }) / 2
    val lng = (pts.minOf { it.second } + pts.maxOf { it.second }) / 2
    val zoom = zoomFor(maxOf(pts.maxOf { it.first } - pts.minOf { it.first }, pts.maxOf { it.second } - pts.minOf { it.second }))
    PixelMap(app.api, lat, lng, markers, Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(240.dp), zoom = zoom, track = pts, me = app.liveLoc)
}

@Composable
private fun RouteTimeline(r: TransitRoute) {
    val c = Yo.colors
    YoCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
        r.steps.forEachIndexed { i, s -> StepRow(s, last = i == r.steps.lastIndex) }
    }
}

@Composable
private fun StepRow(s: RouteStep, last: Boolean) {
    val c = Yo.colors
    var open by remember(s) { mutableStateOf(false) }
    val barColor = when (s.kind) { "ride" -> parseColor(s.color, c.accent); "walk" -> c.line; else -> c.textMuted }
    Row(Modifier.fillMaxWidth()) {
        // 左側時間軸
        Column(Modifier.width(44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(s.from.time ?: "", style = Yo.type.label, color = c.textMuted)
            Box(Modifier.size(26.dp).clip(PixelSmall).background(if (s.kind == "ride") barColor else c.surfaceAlt), contentAlignment = Alignment.Center) {
                Icon(
                    when (s.kind) { "ride" -> modeIcon(s.mode); "station" -> Icons.Outlined.TransferWithinAStation; else -> modeIcon("walk") },
                    null, tint = if (s.kind == "ride") Color.White else c.textSecondary, modifier = Modifier.size(16.dp),
                )
            }
            if (!last) Box(Modifier.width(if (s.kind == "ride") 6.dp else 2.dp).heightIn(min = 28.dp).fillMaxHeight().background(barColor))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f).padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            when (s.kind) {
                "ride" -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.clip(PixelSmall).background(barColor).padding(horizontal = 6.dp, vertical = 2.dp)) {
                            Text(s.line ?: s.modeZh ?: "", style = Yo.type.label, color = Color.White)
                        }
                        Spacer(Modifier.width(6.dp))
                        s.headsign?.let { Text(t("往 $it", "To $it"), style = Yo.type.small, color = c.textSecondary) }
                    }
                    Text(t("${s.from.name} 上車", "Board at ${s.from.name}"), style = Yo.type.bodyStrong, color = c.text)
                    Text(
                        t("坐 ${s.stopCount} 站 · ${s.minutes} 分鐘", "${s.stopCount} stops · ${s.minutes} min") + if (s.stops.isNotEmpty()) t(if (open) " · 收起" else " · 看經過的站", if (open) " · Hide" else " · Show stops") else "",
                        style = Yo.type.small, color = c.accent,
                        modifier = if (s.stops.isNotEmpty()) Modifier.clickable { open = !open } else Modifier,
                    )
                    if (open) s.stops.forEach { st ->
                        Text("· ${st.name ?: ""}  ${st.time ?: ""}", style = Yo.type.small, color = c.textSecondary)
                    }
                    Text(t("${s.to.name} 下車（${s.to.time ?: ""}）", "Get off at ${s.to.name}"), style = Yo.type.bodyStrong, color = c.text)
                }
                "station" -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (s.sub == "exit" && s.exit != null) {
                            Box(Modifier.clip(PixelSmall).background(c.warn).padding(horizontal = 6.dp, vertical = 2.dp)) {
                                Text(t("${s.exit} 號出口", "Exit ${s.exit}"), style = Yo.type.label, color = Color(0xFF1C1917))
                            }
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(s.text, style = Yo.type.body, color = c.text)
                    }
                    Text(t("約 ${s.minutes} 分鐘", "About ${s.minutes} min"), style = Yo.type.small, color = c.textMuted)
                }
                else -> {
                    Text(s.text, style = Yo.type.body, color = c.text)
                }
            }
        }
    }
    if (last) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(s.to.time ?: "", style = Yo.type.label, color = c.textMuted, modifier = Modifier.width(44.dp))
            Spacer(Modifier.width(10.dp))
            Text(t("抵達 ${s.to.name ?: ""}", "Arrive at ${s.to.name ?: ""}"), style = Yo.type.bodyStrong, color = c.text)
        }
    }
}
