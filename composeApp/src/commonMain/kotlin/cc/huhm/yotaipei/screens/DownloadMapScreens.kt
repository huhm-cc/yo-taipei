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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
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
import cc.huhm.yotaipei.ui.ListRow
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
//  像素地圖：附近的店家景點（/map）
// ======================================================================

private val MAP_GROUPS = listOf(
    null to ("全部" to "All"), "food" to ("美食" to "Food"), "shop" to ("購物" to "Shopping"),
    "service" to ("生活服務" to "Services"), "sight" to ("景點" to "Sights"), "stay" to ("住宿" to "Stay"),
)

/** 地圖：縮小時每一區顯示家數，放大後顯示每一家；點圖釘在下面出現店家卡片 */
@Composable
fun MapScreen(app: AppState) {
    val c = Yo.colors
    val l = cc.huhm.yotaipei.lang()
    val me = app.liveLoc ?: app.currentLocation()
    // 起始中心：上次離開時的位置 → 目前位置 → 台北車站；之後使用者自己拖曳，地圖不會被拉回來
    val last = remember { app.mapView }
    var start by remember { mutableStateOf(last?.let { it.lat to it.lng } ?: me ?: (25.0478 to 121.5170)) }
    var hadMe by remember { mutableStateOf(me != null || last != null) }
    var recenter by remember { mutableStateOf(0) }
    var view by remember { mutableStateOf<cc.huhm.yotaipei.ui.MapViewport?>(null) }
    var grp by remember { mutableStateOf<String?>(null) }
    var openOnly by remember { mutableStateOf(false) }
    var shops by remember { mutableStateOf<List<cc.huhm.yotaipei.data.Place>>(emptyList()) }
    var clusters by remember { mutableStateOf<List<cc.huhm.yotaipei.data.ShopCluster>?>(null) }
    var total by remember { mutableStateOf(0) }
    var pending by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf<cc.huhm.yotaipei.data.Place?>(null) }
    var pickedId by remember { mutableStateOf<String?>(null) }
    var stack by remember { mutableStateOf<List<cc.huhm.yotaipei.ui.MapMarker>>(emptyList()) }
    var q by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<cc.huhm.yotaipei.data.Place>?>(null) }

    LaunchedEffect(Unit) { if (me == null) app.tickNearby(force = true) }
    // 第一次拿到定位時移到自己的位置
    LaunchedEffect(me) {
        if (me != null && !hadMe) { hadMe = true; start = me; recenter++ }
    }
    LaunchedEffect(view, grp, openOnly) {
        val v = view ?: return@LaunchedEffect
        app.mapView = v
        loading = true
        error = null
        try {
            if (v.zoom >= 16.6f || openOnly) {
                val r = app.api.nearbyShops(v.lat, v.lng, v.radiusM.coerceIn(150, 4000), grp, limit = 500, open = openOnly, lite = true)
                // 後端用圓形範圍查，家數只算畫面上看得到的
                val inView = r.items.count { p -> p.lat != null && p.lng != null && p.lat in v.south..v.north && p.lng in v.west..v.east }
                shops = r.items; clusters = null; total = if (r.items.size < r.total) maxOf(inView, r.total * inView / r.items.size.coerceAtLeast(1)) else inView; pending = r.pending
            } else {
                val r = app.api.shopClusters(v.south, v.west, v.north, v.east, kotlin.math.round(v.zoom).toInt(), grp)
                clusters = r.items; shops = emptyList(); total = r.total; pending = false
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { error = app.errorText(e) }
        loading = false
    }
    LaunchedEffect(q) {
        val s = q.trim()
        if (s.isEmpty()) { found = null; return@LaunchedEffect }
        kotlinx.coroutines.delay(400)
        try {
            found = app.api.searchShops(s, view?.lat ?: start.first, view?.lng ?: start.second).items.filter { it.lat != null && it.lng != null }.take(20)
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { app.toast(app.errorText(e)) }
    }
    // 只有一家的格子只帶了編號：點了再抓店家資料
    LaunchedEffect(pickedId) {
        val id = pickedId
        if (id == null) { picked = null; return@LaunchedEffect }
        if (picked?.id == id) return@LaunchedEffect
        picked = shops.firstOrNull { it.id == id }
        if (picked == null) {
            try { picked = app.api.place(id, me?.first, me?.second).place } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { pickedId = null; app.toast(app.errorText(e)) }
        }
    }

    Column(Modifier.fillMaxSize()) {
        cc.huhm.yotaipei.ui.Field(
            q, { q = it }, placeholder = t("在地圖上找店家或地點", "Find a place on the map"), leading = androidx.compose.material.icons.Icons.Outlined.Search,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp).fillMaxWidth(),
        )
        ChipRow(Modifier.padding(vertical = 8.dp)) {
            Chip(t("現在有開", "Open now"), openOnly, { openOnly = !openOnly })
            MAP_GROUPS.forEach { (id, n) -> Chip(t(n.first, n.second), grp == id, { grp = id }) }
        }
        val markers = remember(shops, clusters, picked) {
            val base = clusters?.map { k -> cc.huhm.yotaipei.ui.MapMarker(k.id ?: "g${k.lat},${k.lng}", k.lat, k.lng, k.name ?: "", count = k.count) }
                ?: shops.filter { it.lat != null && it.lng != null }.map { p -> cc.huhm.yotaipei.ui.MapMarker(p.id, p.lat!!, p.lng!!, p.name, sub = p.address) }
            val sel = picked
            // 從搜尋選的店可能不在這批資料裡，補上去才看得到圖釘
            if (sel?.lat != null && sel.lng != null && base.none { it.id == sel.id }) base + cc.huhm.yotaipei.ui.MapMarker(sel.id, sel.lat, sel.lng, sel.name, sub = sel.address) else base
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
            cc.huhm.yotaipei.ui.PixelMap(
                app.api, start.first, start.second, markers,
                Modifier.fillMaxSize(),
                zoom = last?.zoom?.let { kotlin.math.round(it).toInt() } ?: 17,
                me = me,
                onLocate = {
                    val m = app.liveLoc ?: app.currentLocation()
                    if (m != null) { start = m; recenter++ } else app.tickNearby(force = true)
                },
                onViewport = { view = it },
                recenter = recenter,
                cluster = true,
                selectedId = pickedId,
                onSelect = { m -> pickedId = m?.id; stack = emptyList() },
                onStack = { stack = it; pickedId = null },
            )
            Text(
                when {
                    error != null -> error ?: ""
                    loading && total == 0 -> t("載入中…", "Loading…")
                    pending -> t("這一帶第一次有人來，正在收集店家，幾分鐘後就會出現", "Collecting shops here — check back in a few minutes")
                    total == 0 && view != null -> if (openOnly) t("這個範圍沒有確定營業中的店", "Nothing confirmed open here") else t("這個範圍沒有店家", "No places here")
                    openOnly -> t("這個範圍 $total 家營業中", "$total open here")
                    else -> t("這個範圍有 $total 家", "$total places here")
                },
                style = Yo.type.small, color = if (error != null) c.bad else c.textSecondary,
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp).background(c.surface.copy(alpha = 0.9f)).padding(horizontal = 6.dp, vertical = 2.dp),
            )
            // 搜尋結果
            val res = found
            if (res != null) {
                Column(
                    Modifier.align(Alignment.TopCenter).fillMaxWidth().heightIn(max = 320.dp).clip(cc.huhm.yotaipei.ui.PixelCard).background(c.surface)
                        .border(2.dp, c.ink, cc.huhm.yotaipei.ui.PixelCard).verticalScroll(rememberScrollState()),
                ) {
                    if (res.isEmpty()) Text(t("找不到「${q.trim()}」", "Nothing found"), style = Yo.type.small, color = c.textMuted, modifier = Modifier.padding(16.dp))
                    res.forEach { p ->
                        ListRow(p.name, subtitle = listOfNotNull(cc.huhm.yotaipei.distanceText(p.distanceM, l), p.address).joinToString(" · "), onClick = {
                            app.session.searched(q)
                            q = ""; found = null
                            picked = p; pickedId = p.id
                            start = p.lat!! to p.lng!!; recenter++
                        })
                        Hairline(Modifier.padding(start = 16.dp))
                    }
                }
            }
            // 店家卡片
            val p = picked
            if (p != null && pickedId != null) {
                YoCard(Modifier.align(Alignment.BottomCenter).padding(8.dp).fillMaxWidth(), padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(placeName(p), style = Yo.type.bodyStrong, color = c.text, maxLines = 2)
                            Text(
                                listOfNotNull(p.typeLabel.takeIf { it.isNotBlank() }, cc.huhm.yotaipei.distanceText(p.distanceM, l)).joinToString(" · "),
                                style = Yo.type.small, color = c.textMuted, maxLines = 1,
                            )
                            if (p.openNow != null) Text(openText(p, l), style = Yo.type.small, color = openColor(p))
                            p.address?.let { Text(it, style = Yo.type.small, color = c.textSecondary, maxLines = 2) }
                        }
                        cc.huhm.yotaipei.ui.IconAction(androidx.compose.material.icons.Icons.Outlined.Close, t("關閉", "Close"), { pickedId = null })
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        cc.huhm.yotaipei.ui.PrimaryButton(t("看詳細", "Details"), { app.navigate(Route.PlaceDetail(p.id)) }, Modifier.weight(1f))
                        cc.huhm.yotaipei.ui.SecondaryButton(t("怎麼去", "Directions"), { app.navigate(Route.Plan(p.id, p.name, p.lat, p.lng)) }, Modifier.weight(1f))
                    }
                }
            } else if (stack.isNotEmpty()) {
                // 同一棟樓好幾家：列出來選
                Column(
                    Modifier.align(Alignment.BottomCenter).padding(8.dp).fillMaxWidth().heightIn(max = 260.dp).clip(cc.huhm.yotaipei.ui.PixelCard).background(c.surface)
                        .border(2.dp, c.ink, cc.huhm.yotaipei.ui.PixelCard).verticalScroll(rememberScrollState()),
                ) {
                    Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(t("這裡有 ${stack.size} 家", "${stack.size} places here"), style = Yo.type.bodyStrong, color = c.text, modifier = Modifier.weight(1f))
                        cc.huhm.yotaipei.ui.IconAction(androidx.compose.material.icons.Icons.Outlined.Close, t("關閉", "Close"), { stack = emptyList() })
                    }
                    stack.forEach { m ->
                        ListRow(m.label, subtitle = m.sub, onClick = { app.navigate(Route.PlaceDetail(m.id)) })
                        Hairline(Modifier.padding(start = 16.dp))
                    }
                }
            }
        }
    }
}
