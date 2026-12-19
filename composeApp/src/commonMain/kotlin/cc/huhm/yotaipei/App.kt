package cc.huhm.yotaipei

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * 遊台北 YoTaipei — Web（Kotlin/Wasm）與 Android 共用的根元件
 */
@Composable
fun App() {
    val store = remember { createKeyValueStore() }
    val session = remember { Session(store) }
    val api = remember { YoApi(session) }
    val scope = rememberCoroutineScope()
    val app = remember { AppState(session, api, scope) }

    LaunchedEffect(Unit) { app.refreshBasics() }
    // 後端 Cron 每 10 分鐘同步 CWA，前端也每 10 分鐘重新讀取快取
    LaunchedEffect(Unit) {
        while (true) {
            delay(10 * 60_000L)
            app.loadWeather()
        }
    }

    YoTheme(dark = session.dark, lang = session.lang) {
        PlatformBackHandler(enabled = app.stack.isNotEmpty() || app.dialog != null) { app.back() }
        val c = Yo.colors
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .background(c.bg)
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            val wide = maxWidth >= 840.dp
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    SideNav(app)
                    Box(Modifier.weight(1f).fillMaxHeight().ditherBackground(c.bg, c.dither, 2.dp, 6)) {
                        if (app.phoneFrame) PhoneFrame { CompactShell(app) } else WideShell(app)
                    }
                }
            } else {
                CompactShell(app)
            }
            val dialog = app.dialog
            if (dialog != null) dialog()
            ToastHost(app.toastMessage, onDone = { app.toastMessage = null }, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 72.dp))
        }
    }
}

@Composable
private fun CompactShell(app: AppState) {
    Column(Modifier.fillMaxSize().background(Yo.colors.bg)) {
        TopBar(app, compact = true)
        Box(Modifier.weight(1f).fillMaxWidth()) { ContentHost(app, wide = false) }
        BottomNav(app)
    }
}

@Composable
private fun WideShell(app: AppState) {
    Column(Modifier.fillMaxSize()) {
        TopBar(app, compact = false)
        Box(Modifier.weight(1f).fillMaxWidth()) { ContentHost(app, wide = true) }
    }
}

@Composable
private fun ContentHost(app: AppState, wide: Boolean) {
    val route = app.stack.lastOrNull()
    key(app.stack.size, route, app.tab) {
        if (route == null) {
            when (app.tab) {
                Tab.Explore -> ExploreScreen(app, wide)
                Tab.Feed -> FeedScreen(app, wide)
                Tab.Planner -> PlannerScreen(app, wide)
                Tab.Transit -> TransitScreen(app, wide)
                Tab.Deals -> DealsScreen(app, wide)
            }
        } else {
            when (route) {
                is Route.SpotDetail -> SpotDetailScreen(app, route.id)
                Route.Favorites -> FavoritesScreen(app)
                is Route.PostDetail -> PostDetailScreen(app, route.id)
                is Route.ComposePost -> ComposePostScreen(app, route.spotId, route.districtId)
                is Route.WeatherDetail -> WeatherDetailScreen(app, route.districtId)
                Route.AdSubmit -> AdSubmitScreen(app)
                Route.MyAds -> MyAdsScreen(app)
                Route.AdAdmin -> AdAdminScreen(app)
                Route.Settings -> SettingsScreen(app)
            }
        }
    }
}

@Composable
private fun routeTitle(route: Route): String {
    val s = Yo.s
    return when (route) {
        is Route.SpotDetail -> s.spotDetail
        Route.Favorites -> s.myFavorites
        is Route.PostDetail -> s.postDetail
        is Route.ComposePost -> s.newPost
        is Route.WeatherDetail -> s.weatherDetail
        Route.AdSubmit -> s.submitAd
        Route.MyAds -> s.myAds
        Route.AdAdmin -> s.adminReview
        Route.Settings -> s.settings
    }
}

@Composable
private fun tabTitle(tab: Tab): String {
    val s = Yo.s
    return when (tab) {
        Tab.Explore -> s.tabExplore
        Tab.Feed -> s.tabFeed
        Tab.Planner -> s.tabPlanner
        Tab.Transit -> s.tabTransit
        Tab.Deals -> s.tabDeals
    }
}

private fun tabIcon(tab: Tab): Sprite = when (tab) {
    Tab.Explore -> PixelIcons.Map
    Tab.Feed -> PixelIcons.Feed
    Tab.Planner -> PixelIcons.Ai
    Tab.Transit -> PixelIcons.Train
    Tab.Deals -> PixelIcons.Ticket
}

@Composable
private fun TopBar(app: AppState, compact: Boolean) {
    val c = Yo.colors
    val route = app.stack.lastOrNull()
    Row(
        Modifier
            .fillMaxWidth()
            .background(c.border)
            .padding(bottom = 3.dp)
            .background(c.surface)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (route != null) {
            PixelIconButton(PixelIcons.Back, { app.back() }, size = 36.dp)
            Spacer(Modifier.width(8.dp))
            Text(routeTitle(route), style = Yo.type.title, color = c.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else if (compact) {
            Logo(Modifier.weight(1f))
        } else {
            Text(tabTitle(app.tab), style = Yo.type.headline, color = c.text, modifier = Modifier.weight(1f))
        }
        // 即時切換語言（無須重啟）
        Box(
            Modifier
                .padding(end = 6.dp)
                .pixelFrame(c.warning, c.border, null, 2.dp, 0.dp)
                .clickable { app.session.updateLang(if (app.session.lang == Lang.ZH) Lang.EN else Lang.ZH) }
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Text(if (app.session.lang == Lang.ZH) "EN" else "中文", style = if (app.session.lang == Lang.ZH) Yo.type.display else Yo.type.bodySmall, color = DayColors.text)
        }
        PixelIconButton(if (c.isDark) PixelIcons.Sun else PixelIcons.Moon, { app.session.updateDark(!app.session.dark) }, size = 36.dp, tint = if (c.isDark) c.warning else c.text)
        if (compact && route != Route.Settings) {
            Spacer(Modifier.width(2.dp))
            PixelIconButton(PixelIcons.Gear, { app.push(Route.Settings) }, size = 36.dp)
        }
    }
}

@Composable
private fun Logo(modifier: Modifier = Modifier) {
    val c = Yo.colors
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Mascot(size = 36.dp)
        Spacer(Modifier.width(6.dp))
        Column {
            Text("遊台北", style = Yo.type.title, color = c.text)
            Text("YoTaipei", style = Yo.type.displaySmall, color = c.accent)
        }
    }
}

/** 手機直式：掌機式底部 5 格像素導覽列 */
@Composable
private fun BottomNav(app: AppState) {
    val c = Yo.colors
    Row(
        Modifier
            .fillMaxWidth()
            .background(c.border)
            .padding(top = 3.dp)
            .background(c.surfaceAlt)
            .padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        Tab.entries.forEach { t ->
            val selected = app.tab == t && app.stack.isEmpty()
            Box(
                Modifier
                    .weight(1f)
                    .padding(2.dp)
                    .then(if (selected) Modifier.pixelFrame(c.accent, c.border, c.shadow, 2.dp, 2.dp) else Modifier)
                    .clickable { app.selectTab(t) }
                    .padding(vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    PixelIcon(tabIcon(t), size = 20.dp, tint = if (selected) c.onAccent else c.text)
                    Spacer(Modifier.height(2.dp))
                    Text(tabTitle(t), style = Yo.type.label, color = if (selected) c.onAccent else c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** 網頁寬螢幕：左側像素側邊導覽列 */
@Composable
private fun SideNav(app: AppState) {
    val c = Yo.colors
    val s = Yo.s
    Column(
        Modifier
            .width(232.dp)
            .fillMaxHeight()
            .background(c.border)
            .padding(end = 3.dp)
            .background(c.surfaceAlt)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PixelPanel(Modifier.fillMaxWidth(), fill = c.surface, padding = PaddingValues(8.dp)) { Logo() }
        Spacer(Modifier.height(4.dp))
        Tab.entries.forEach { t ->
            val selected = app.tab == t && app.stack.isEmpty()
            PixelPanel(
                Modifier.fillMaxWidth(),
                fill = if (selected) c.accent else c.surface,
                padding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                shadowOffset = if (selected) 2.dp else 4.dp,
                onClick = { app.selectTab(t) },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelIcon(tabIcon(t), size = 20.dp, tint = if (selected) c.onAccent else c.text)
                    Spacer(Modifier.width(10.dp))
                    Text(tabTitle(t), style = Yo.type.body, color = if (selected) c.onAccent else c.text)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        PixelChip(if (app.phoneFrame) s.exitPhonePreview else s.phonePreview, app.phoneFrame, { app.phoneFrame = !app.phoneFrame }, icon = PixelIcons.Phone, color = c.primary)
        PixelChip(s.settings, app.stack.lastOrNull() == Route.Settings, { app.push(Route.Settings) }, icon = PixelIcons.Gear)
        Text(s.footerCredit, style = Yo.type.label, color = c.textMuted)
    }
}

/** 網頁版「手機模擬視框」預覽 */
@Composable
private fun PhoneFrame(content: @Composable () -> Unit) {
    val c = Yo.colors
    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .width(400.dp)
                .fillMaxHeight()
                .pixelFrame(c.border, c.border, c.shadow, 4.dp, 6.dp)
                .padding(start = 10.dp, end = 10.dp, top = 22.dp, bottom = 22.dp),
        ) {
            Box(Modifier.fillMaxSize().background(c.bg)) { content() }
        }
        Box(Modifier.width(400.dp).fillMaxHeight().padding(top = 8.dp), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.size(width = 64.dp, height = 6.dp).background(c.textMuted))
        }
    }
}
