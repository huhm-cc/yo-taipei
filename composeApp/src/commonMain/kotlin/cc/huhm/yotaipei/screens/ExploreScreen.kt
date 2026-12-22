package cc.huhm.yotaipei.screens

import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material.icons.outlined.Explore
import cc.huhm.yotaipei.ui.SkylineBanner
import cc.huhm.yotaipei.ui.PixelCard
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Store
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.BeachAccess
import androidx.compose.material.icons.outlined.Autorenew
import cc.huhm.yotaipei.ui.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.huhm.yotaipei.AppState
import cc.huhm.yotaipei.Route
import cc.huhm.yotaipei.data.Ad
import cc.huhm.yotaipei.data.CrowdResponse
import cc.huhm.yotaipei.data.Weather
import cc.huhm.yotaipei.districtName
import cc.huhm.yotaipei.formatTemp
import cc.huhm.yotaipei.lang
import cc.huhm.yotaipei.openExternalUrl
import cc.huhm.yotaipei.pick
import cc.huhm.yotaipei.t
import cc.huhm.yotaipei.ui.Chip
import cc.huhm.yotaipei.ui.ChipRow
import cc.huhm.yotaipei.ui.EmptyState
import cc.huhm.yotaipei.ui.ErrorState
import cc.huhm.yotaipei.ui.Field
import cc.huhm.yotaipei.ui.Hairline
import cc.huhm.yotaipei.ui.SectionHeader
import cc.huhm.yotaipei.ui.LineColors
import cc.huhm.yotaipei.ui.Loading
import cc.huhm.yotaipei.ui.Tag
import cc.huhm.yotaipei.ui.TextAction
import cc.huhm.yotaipei.ui.Yo
import cc.huhm.yotaipei.ui.YoCard
import kotlinx.coroutines.delay

private data class Filter(val id: String, val zh: String, val en: String, val params: Map<String, String>)

private val FILTERS = listOf(
    Filter("open", "營業中", "Open now", mapOf("openNow" to "1")),
    Filter("food", "美食", "Food", mapOf("grp" to "food")),
    Filter("sight", "景點", "Sights", mapOf("grp" to "sight")),
    Filter("stay", "住宿", "Stay", mapOf("grp" to "stay")),
    Filter("shop", "購物", "Shopping", mapOf("grp" to "shop")),
    Filter("cheap", "平價", "Budget", mapOf("budgetMax" to "1")),
    Filter("accessible", "無障礙", "Accessible", mapOf("tags" to "accessible")),
    Filter("kids", "親子", "Kids", mapOf("tags" to "kids")),
    Filter("tax", "可退稅", "Tax refund", mapOf("tags" to "tax_refund")),
)

@Composable
fun ExploreScreen(app: AppState) {
    val l = lang()
    val v = app.exploreVersion
    val start = app.explore
    var query by remember(v) { mutableStateOf(start.q) }
    val selected = remember(v) { mutableStateListOf<String>().also { it.addAll(start.filters.filter { id -> FILTERS.any { f -> f.id == id } }) } }
    var area by remember(v) { mutableStateOf(start.area) }
    var line by remember(v) { mutableStateOf(start.line) }
    var nearby by remember { mutableStateOf(app.currentLocation() != null) }
    var debounced by remember(v) { mutableStateOf(start.q) }
    LaunchedEffect(query) { delay(350); debounced = query.trim() }
    // 打完停一下才記成「最近搜尋」
    LaunchedEffect(debounced) { if (debounced.length >= 2) { delay(1500); app.session.searched(debounced) } }
    // 篩選寫回 AppState，網址列會變成 /places?area=…&line=…
    val selectedKey = selected.joinToString(",")
    LaunchedEffect(debounced, selectedKey, area, line) {
        app.explore = cc.huhm.yotaipei.ExploreFilters(debounced, selected.toList(), area, line)
    }

    val loc = app.currentLocation()
    val params = buildMap {
        put("limit", "40")
        if (debounced.isNotEmpty()) put("q", debounced)
        FILTERS.filter { it.id in selected }.forEach { f ->
            f.params.forEach { (k, v) -> put(k, if (k == "tags" && containsKey("tags")) "${get("tags")},$v" else v) }
        }
        area?.let { put("area", it) }
        line?.let { put("line", it) }
        // 位置取到約 100 公尺：走幾步路不用整份清單重抓
        if (nearby && loc != null) { put("lat", round3(loc.first)); put("lng", round3(loc.second)) }
    }
    val listKey = "explore|$params"
    val places = rememberLoad(app, params, sticky = true, cacheKey = listKey) { app.api.places(params) }
    var moreError by remember(params) { mutableStateOf(false) }
    val district = app.nearestDistrict()
    val crowd = rememberLoad(app, district, sticky = true) { app.api.crowd(loc?.first, loc?.second) }
    val ads = rememberLoad(app, district) { app.api.ads(district) }

    LazyColumn(Modifier.fillMaxSize()) {
        // 搜尋時把天氣、工具收起來，結果直接接在搜尋框下面
        item(key = "now") { if (query.isBlank()) NowCard(app, district, crowd.data) else Spacer(Modifier.height(1.dp)) }
        item(key = "search") {
            Spacer(Modifier.height(16.dp))
            Field(query, { query = it }, null, t("搜尋店家、景點、地址", "Search places or addresses"), Modifier.padding(horizontal = 16.dp), leading = Icons.Outlined.Search)
            if (query.isBlank() && app.session.recentSearches.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                ChipRow { app.session.recentSearches.take(6).forEach { s -> Chip(s, false, { query = s; debounced = s }) } }
            }
            Spacer(Modifier.height(16.dp))
            if (query.isBlank()) {
                ToolsGrid(app)
                Spacer(Modifier.height(20.dp))
                RecentStrip(app)
                NearbyStrip(app)
            }
        }
        item {
            ChipRow {
                Chip(t("附近", "Nearby"), nearby && loc != null, {
                    if (loc == null) app.requestLocation { r -> if (r != null) nearby = true else app.toast(app.tr("無法取得位置", "Location unavailable")) } else nearby = !nearby
                }, dot = null)
                FILTERS.forEach { f ->
                    Chip(l.pick(f.zh, f.en), f.id in selected, { if (f.id in selected) selected.remove(f.id) else selected.add(f.id) })
                }
            }
            Spacer(Modifier.height(8.dp))
            val areas = app.meta?.areas.orEmpty()
            if (areas.isNotEmpty()) {
                ChipRow {
                    areas.forEach { a -> Chip(l.pick(a.nameZh, a.nameEn), area == a.id, { area = if (area == a.id) null else a.id }) }
                }
                Spacer(Modifier.height(8.dp))
            }
            val lines = app.meta?.metroLines.orEmpty()
            if (lines.isNotEmpty()) {
                ChipRow {
                    lines.forEach { m -> Chip(l.pick(m.nameZh, m.nameEn), line == m.id, { line = if (line == m.id) null else m.id }, dot = LineColors.of(m.id)) }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        val list = places.data
        when {
            list != null -> {
                item {
                    Text(
                        t("${list.total} 個地點", "${list.total} places"),
                        style = Yo.type.small, color = Yo.colors.textMuted,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                if (list.items.isEmpty()) item { EmptyState(t("沒有符合的地點，換個條件試試", "Nothing matches — try other filters")) }
                val adList = ads.data?.items.orEmpty()
                list.items.forEachIndexed { i, p ->
                    item(key = "p-${p.id}") {
                        PlaceRow(app, p)
                        Hairline(Modifier.padding(start = 16.dp))
                    }
                    if (i == 4 && adList.isNotEmpty()) item(key = "ad-0") { AdRow(app, adList[0]) }
                }
                // 捲到底自動載入下一頁
                if (list.items.size < list.total) item(key = "more-${list.items.size}") {
                    if (moreError) ErrorState(t("載入失敗", "Couldn't load more"), onRetry = { moreError = false })
                    else {
                        LaunchedEffect(listKey, list.items.size) {
                            try {
                                val r = app.api.places(params + ("offset" to list.items.size.toString()))
                                val ids = list.items.mapTo(HashSet()) { it.id }
                                val merged = list.copy(items = list.items + r.items.filter { it.id !in ids }, total = if (r.items.isEmpty()) list.items.size else r.total)
                                if (places.data === list) { places.data = merged; app.cachePut(listKey, merged) }
                            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Throwable) { moreError = true }
                        }
                        Loading()
                    }
                }
            }
            places.error != null -> item { ErrorState(places.error ?: "", onRetry = { places.reload() }) }
            else -> item { Loading() }
        }
    }
}

@Composable
private fun NowCard(app: AppState, district: String?, crowd: CrowdResponse?) {
    val c = Yo.colors
    val l = lang()
    val items = app.weather?.items.orEmpty()
    val w: Weather? = items.firstOrNull { it.districtId == (district ?: "zhongzheng") } ?: items.firstOrNull()
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (w != null) districtName(w.districtId, l) else t("台北", "Taipei"),
                    style = Yo.type.small, color = c.textMuted,
                )
                Text(t("今天的台北", "Taipei today"), style = Yo.type.display, color = c.text)
            }
            if (district == null) {
                TextAction(t("定位", "Locate"), { app.requestLocation { if (it == null) app.toast(app.tr("無法取得位置，請允許定位權限", "Allow location access to see nearby places")) } }, color = c.textSecondary)
            }
        }
        Spacer(Modifier.height(12.dp))
        SkylineBanner()
        Spacer(Modifier.height(16.dp))
        YoCard(Modifier.fillMaxWidth()) {
            if (w == null) {
                Text(t("天氣資料更新中", "Weather is updating"), style = Yo.type.body, color = c.textMuted)
            } else {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(formatTemp(w.obsTemperature ?: w.temperature), style = Yo.type.number, color = c.text)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(l.pick(w.weatherDesc ?: "", w.weatherDescEn), style = Yo.type.bodyStrong, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            t("降雨機率 ${w.pop ?: 0}% · 體感 ${formatTemp(w.apparentTemperature)}", "Rain ${w.pop ?: 0}% · feels ${formatTemp(w.apparentTemperature)}"),
                            style = Yo.type.small, color = c.textSecondary,
                        )
                    }
                }
                if (w.forecast.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    RainBars(w)
                }
                Spacer(Modifier.height(6.dp))
                DataStamp(t("中央氣象署", "Central Weather Administration"), app.weather?.updatedAt ?: 0, staleAfterMs = 60 * 60_000L)
            }
        }
        val rainy = (w?.pop ?: 0) >= 60 || (w?.obsRainMm ?: 0.0) > 0.0 || crowd?.rainy == true
        if (rainy) {
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().clip(PixelCard).background(c.accentSoft).clickable { app.navigate(Route.Rain) }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.BeachAccess, null, Modifier.size(20.dp), tint = c.accent)
                Spacer(Modifier.width(10.dp))
                Text(t("可能會下雨，看附近的地下街、騎樓與室內景點", "Rain likely — see nearby underground malls and indoor spots"), style = Yo.type.small, color = c.text, modifier = Modifier.weight(1f))
            }
        }
        val tips = crowd?.tips.orEmpty().filter { it.action != "rain" }
        if (tips.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            tips.forEach { tip ->
                Text("· " + l.pick(tip.zh, tip.en), style = Yo.type.small, color = c.textSecondary, modifier = Modifier.padding(vertical = 2.dp))
            }
            val busy = crowd?.parking.orEmpty().take(3)
            if (busy.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    t("附近停車場：", "Nearby car parks: ") + busy.joinToString("、") { "${l.pick(it.nameZh, it.nameEn)} ${it.occupancy}%" },
                    style = Yo.type.label, color = c.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 一天的降雨機率長條：唯一用顏色的地方 */
@Composable
private fun RainBars(w: Weather) {
    val c = Yo.colors
    val slots = w.forecast.take(8)
    val accent = c.accent
    val base = c.surfaceAlt
    Column {
        Canvas(Modifier.fillMaxWidth().height(44.dp)) {
            val n = slots.size.coerceAtLeast(1)
            val gap = 6.dp.toPx()
            val bw = (size.width - gap * (n - 1)) / n
            slots.forEachIndexed { i, s ->
                val x = i * (bw + gap)
                drawRoundRect(base, Offset(x, 0f), Size(bw, size.height), CornerRadius(6.dp.toPx()))
                val p = ((s.pop ?: 0).coerceIn(0, 100)) / 100f
                if (p > 0f) {
                    val h = size.height * p
                    drawRoundRect(accent.copy(alpha = 0.35f + 0.65f * p), Offset(x, size.height - h), Size(bw, h), CornerRadius(6.dp.toPx()))
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth()) {
            slots.forEach { s ->
                val hour = s.start.drop(11).take(2).toIntOrNull()
                val label = if (hour != null) "${(hour + 8) % 24}" else ""
                Text(label, style = Yo.type.label, color = c.textMuted, modifier = Modifier.weight(1f))
            }
        }
    }
}

private fun round3(v: Double): String = (kotlin.math.round(v * 1000) / 1000).toString()

/** 最近看過的地點（只存在這台裝置） */
@Composable
private fun RecentStrip(app: AppState) {
    val c = Yo.colors
    val list = app.session.recentPlaces
    if (list.isEmpty()) return
    SectionHeader(t("最近看過", "Recently viewed"), action = t("清除", "Clear"), onAction = { app.session.clearRecents() })
    ChipRow {
        list.take(10).forEach { r ->
            Column(
                Modifier.width(150.dp).clip(PixelCard).background(c.surface).clickable { app.navigate(Route.PlaceDetail(r.id)) }.padding(10.dp),
            ) {
                Text(r.name, style = Yo.type.small, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(r.sub, style = Yo.type.label, color = c.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    Spacer(Modifier.height(16.dp))
}

/** 首頁「你附近」：每分鐘跟著位置更新 */
@Composable
private fun NearbyStrip(app: AppState) {
    val c = Yo.colors
    val n = app.nearby ?: return
    val items = n.items.take(5)
    if (items.isEmpty()) return
    SectionHeader(t("你附近的店", "Shops near you"), action = t("看全部 ${n.total}", "All ${n.total}"), onAction = { app.navigate(Route.Nearby) })
    Column {
        items.forEach { p -> PlaceRow(app, p); Hairline(Modifier.padding(start = 16.dp)) }
    }
    Spacer(Modifier.height(16.dp))
}

private data class Tool(val icon: ImageVector, val zh: String, val en: String, val route: Route)

@Composable
private fun ToolsGrid(app: AppState) {
    val c = Yo.colors
    val l = lang()
    val tools = listOf(
        Tool(Icons.Outlined.Explore, "地圖", "Map", Route.MapView),
        Tool(Icons.Outlined.Storefront, "附近商店", "Nearby shops", Route.Nearby),
        Tool(Icons.Outlined.Radio, "電台", "Radio", Route.Radio),
        Tool(Icons.Outlined.Collections, "懶人包", "Collections", Route.Themes),
        Tool(Icons.Outlined.Autorenew, "轉盤", "Spin", Route.Wheel),
        Tool(Icons.Outlined.Casino, "抽卡", "Draw", Route.Gacha),
        Tool(Icons.AutoMirrored.Outlined.MenuBook, "城市誌", "City notes", Route.Magazine),
        Tool(Icons.Outlined.Store, "夜市", "Night markets", Route.NightMarkets),
        Tool(Icons.Outlined.Map, "AI 行程", "AI plan", Route.Planner),
        Tool(Icons.Outlined.BeachAccess, "雨天", "Rain plan", Route.Rain),
        Tool(Icons.Outlined.MyLocation, "附近設施", "Facilities", Route.Facility("toilet")),
        Tool(Icons.Outlined.Download, "下載 App", "Get the app", Route.Download),
    )
    Column(Modifier.padding(horizontal = 12.dp)) {
        tools.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { tool ->
                    Column(
                        Modifier.weight(1f).clip(PixelCard).clickable { app.navigate(tool.route) }.padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.size(44.dp).clip(PixelCard).background(c.surface), contentAlignment = Alignment.Center) {
                            Icon(tool.icon, null, Modifier.size(20.dp), tint = c.textSecondary)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(l.pick(tool.zh, tool.en), style = Yo.type.label, color = c.textSecondary, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun AdRow(app: AppState, ad: Ad) {
    val c = Yo.colors
    Column(
        Modifier
            .fillMaxWidth()
            .clickable {
                app.act {
                    app.api.clickAd(ad.id)
                    ad.linkUrl?.let { openExternalUrl(it) }
                }
            }
            .background(c.surface)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(ad.merchantName, style = Yo.type.bodyStrong, color = c.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Tag(t("贊助", "Sponsored"))
        }
        Text(ad.headline, style = Yo.type.small, color = c.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (!ad.offerText.isNullOrBlank()) Text(ad.offerText, style = Yo.type.small, color = c.accent)
    }
    Hairline()
}

@Composable
fun PlaceListScreen(app: AppState, base: Map<String, String>) {
    val loc = app.currentLocation()
    val params = base + (if (loc != null) mapOf("lat" to round3(loc.first), "lng" to round3(loc.second)) else emptyMap()) + mapOf("limit" to "100")
    val h = rememberLoad(app, params, sticky = true, cacheKey = "list|$params") { app.api.places(params) }
    Loaded(h) { list ->
        LazyColumn(Modifier.fillMaxSize()) {
            item { Text(t("${list.total} 個地點", "${list.total} places"), style = Yo.type.small, color = Yo.colors.textMuted, modifier = Modifier.padding(16.dp)) }
            if (list.items.isEmpty()) item { EmptyState(t("目前沒有資料", "Nothing here yet")) }
            items(list.items, key = { it.id }) { p ->
                PlaceRow(app, p)
                Hairline(Modifier.padding(start = 16.dp))
            }
        }
    }
}

/** 收藏：可以照加入時間或距離排，也可以直接在地圖上看 */
@Composable
fun FavoritesScreen(app: AppState) {
    val loc = app.currentLocation()
    val h = rememberLoad(app, "fav") { app.api.favorites(loc?.first, loc?.second) }
    var sort by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("new") }
    var asMap by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    Loaded(h) { list ->
        if (list.items.isEmpty()) { EmptyState(t("還沒有收藏的地點，在店家頁按「收藏」就會出現在這裡", "No saved places yet")); return@Loaded }
        val shown = if (sort == "near") list.items.sortedBy { it.distanceM ?: Int.MAX_VALUE } else list.items
        Column(Modifier.fillMaxSize()) {
            ChipRow(Modifier.padding(vertical = 8.dp)) {
                Chip(t("最近收藏", "Newest"), sort == "new", { sort = "new" })
                if (loc != null) Chip(t("離我最近", "Nearest"), sort == "near", { sort = "near" })
                Chip(t("地圖", "Map"), asMap, { asMap = !asMap })
            }
            val geo = shown.filter { it.lat != null && it.lng != null && !it.closed }
            if (asMap && geo.isNotEmpty()) {
                val lat = (geo.minOf { it.lat!! } + geo.maxOf { it.lat!! }) / 2
                val lng = (geo.minOf { it.lng!! } + geo.maxOf { it.lng!! }) / 2
                val span = maxOf(geo.maxOf { it.lat!! } - geo.minOf { it.lat!! }, geo.maxOf { it.lng!! } - geo.minOf { it.lng!! })
                cc.huhm.yotaipei.ui.PixelMap(
                    app.api, lat, lng,
                    remember(geo) { geo.map { p -> cc.huhm.yotaipei.ui.MapMarker(p.id, p.lat!!, p.lng!!, p.name, onClick = { app.navigate(Route.PlaceDetail(p.id)) }, sub = p.address) } },
                    Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    zoom = cc.huhm.yotaipei.screens.zoomFor(span), me = app.liveLoc ?: loc, cluster = true,
                )
            } else LazyColumn(Modifier.fillMaxSize()) {
                items(shown, key = { it.id }) { p ->
                    PlaceRow(app, p)
                    Hairline(Modifier.padding(start = 16.dp))
                }
            }
        }
    }
}
