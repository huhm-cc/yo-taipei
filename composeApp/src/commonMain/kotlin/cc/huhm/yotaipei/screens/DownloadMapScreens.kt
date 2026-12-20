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
//  像素地圖：附近的店家景點（/map）
// ======================================================================
@Composable
fun MapScreen(app: AppState) {
    val c = Yo.colors
    val me = app.liveLoc ?: app.currentLocation()
    // 起始中心：目前位置，沒有就台北車站；之後使用者自己拖曳，地圖不會被拉回來
    var start by remember { mutableStateOf(me ?: (25.0478 to 121.5170)) }
    var hadMe by remember { mutableStateOf(me != null) }
    var recenter by remember { mutableStateOf(0) }
    var view by remember { mutableStateOf(Triple(start.first, start.second, 900)) }
    var grp by remember { mutableStateOf<String?>(null) }
    var data by remember { mutableStateOf<cc.huhm.yotaipei.data.NearbyShops?>(null) }
    var loading by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (me == null) app.tickNearby(force = true) }
    // 第一次拿到定位時移到自己的位置
    LaunchedEffect(me) {
        if (me != null && !hadMe) { hadMe = true; start = me; recenter++ }
    }
    LaunchedEffect(view, grp) {
        loading = true
        try {
            data = app.api.nearbyShops(view.first, view.second, view.third.coerceIn(200, 4000), grp, limit = 400)
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Throwable) { }
        loading = false
    }
    Column(Modifier.fillMaxSize()) {
        ChipRow(Modifier.padding(vertical = 8.dp)) {
            Chip(t("全部", "All"), grp == null, { grp = null })
            Chip(t("美食", "Food"), grp == "food", { grp = "food" })
            Chip(t("購物", "Shopping"), grp == "shop", { grp = "shop" })
            Chip(t("生活服務", "Services"), grp == "service", { grp = "service" })
            Chip(t("景點", "Sights"), grp == "sight", { grp = "sight" })
            Chip(t("住宿", "Stay"), grp == "stay", { grp = "stay" })
        }
        val items = data?.items.orEmpty().filter { it.lat != null && it.lng != null }
        Box(Modifier.weight(1f).fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            cc.huhm.yotaipei.ui.PixelMap(
                app.api, start.first, start.second,
                items.map { p -> cc.huhm.yotaipei.ui.MapMarker(p.id, p.lat!!, p.lng!!, p.name, onClick = { app.navigate(Route.PlaceDetail(p.id)) }, sub = p.address ?: t("地址查詢中，點進去看", "Address loading — open for details")) },
                Modifier.fillMaxSize(),
                zoom = 17,
                me = me,
                onLocate = {
                    val m = app.liveLoc ?: app.currentLocation()
                    if (m != null) { start = m; recenter++ } else app.tickNearby(force = true)
                },
                onViewport = { la, ln, _, r -> view = Triple(la, ln, r) },
                recenter = recenter,
            )
            val d = data
            Text(
                when {
                    loading -> t("載入中…", "Loading…")
                    d == null -> ""
                    d.pending && d.total == 0 -> t("這一帶的店家收集中，幾分鐘後再來看", "Collecting shops here")
                    d.total > items.size -> t("顯示最近的 ${items.size} 家（共 ${d.total} 家，放大看更多）", "Showing ${items.size} of ${d.total}")
                    else -> t("這個範圍有 ${d.total} 家", "${d.total} places here")
                },
                style = Yo.type.small, color = c.textSecondary,
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp).background(c.surface.copy(alpha = 0.9f)).padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}
