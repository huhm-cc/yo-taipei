package cc.huhm.yotaipei

import androidx.compose.ui.draw.drawBehind
import cc.huhm.yotaipei.ui.PixelControl
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Train
import cc.huhm.yotaipei.ui.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.huhm.yotaipei.data.Api
import cc.huhm.yotaipei.data.Session
import cc.huhm.yotaipei.screens.*
import cc.huhm.yotaipei.ui.Hairline
import cc.huhm.yotaipei.ui.IconAction
import cc.huhm.yotaipei.ui.ToastHost
import cc.huhm.yotaipei.ui.Yo
import cc.huhm.yotaipei.ui.YoTheme
import kotlinx.coroutines.delay

@Composable
fun App() {
    val store = remember { createKeyValueStore() }
    val session = remember { Session(store) }
    val api = remember { Api(session) }
    val scope = rememberCoroutineScope()
    val app = remember { AppState(session, api, scope) }
    val locate = rememberLocationRequester { app.onLocation(it) }
    app.locate = locate
    val sharedTrip = remember { startupParam("trip") }
    val startRaw = remember { currentPath() }
    val startPath = remember { Routes.normalize(startRaw) }
    // 未登入時：公開頁面（關於、更新紀錄、客服、條款）或登入／註冊
    var publicPath by remember { mutableStateOf(startPath.takeIf { it in Routes.PUBLIC && it != "/signin" && it != "/signup" }) }
    var authMode by remember { mutableStateOf(if (startPath == "/signin" || startPath == "/reset-password") "login" else "register") }
    // 信件連結：/reset-password?token=… 與 /verify-email?token=…
    var tokenPage by remember {
        mutableStateOf(
            Routes.queryOf(startRaw)["token"]?.let { tk ->
                when (startPath) { "/reset-password" -> "reset" to tk; "/verify-email" -> "verify" to tk; else -> null }
            },
        )
    }

    // 第一次依網址打開畫面之前，不要把網址列改掉（否則會被蓋成首頁）
    var routed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (session.loggedIn) {
            app.openPath(startRaw)
        } else if (startPath != "/" && startPath !in Routes.PUBLIC && Routes.parse(startRaw) != null) {
            app.pendingPath = startRaw
            authMode = "login"
        }
        onPathChanged { p ->
            val path = Routes.normalize(p)
            if (session.loggedIn) {
                app.openPath(p)
            } else {
                publicPath = path.takeIf { it in Routes.PUBLIC && it != "/signin" && it != "/signup" }
                if (path == "/signin") authMode = "login"
                if (path == "/signup") authMode = "register"
            }
        }
        routed = true
    }

    // 網址列跟著畫面走
    val top = app.stack.lastOrNull()
    LaunchedEffect(routed, session.loggedIn, app.tab, top, publicPath, authMode, app.explore, tokenPage) {
        if (!routed || tokenPage != null) return@LaunchedEffect
        val path = when {
            sharedTrip != null && !session.loggedIn -> return@LaunchedEffect
            session.loggedIn -> Routes.pathOf(app.tab, top, app.explore)
            publicPath != null -> publicPath!!
            else -> if (authMode == "login") "/signin" else "/signup"
        }
        setPath(path, replace = false)
    }
    // 切到背景（或別的分頁）就停止輪詢，回來時馬上補一次
    val visible by rememberAppVisible()
    LaunchedEffect(visible) { app.visible = visible }

    LaunchedEffect(session.token, visible) {
        while (session.loggedIn && visible) {
            app.refreshUnread()
            delay(60_000L)
        }
    }

    LaunchedEffect(session.token) {
        if (session.loggedIn) {
            app.refreshBasics()
            // 新版本自動偵測（Android）
            app.checkUpdate { r -> app.dialog = { cc.huhm.yotaipei.screens.UpdateDialog(app, r) } }
        }
    }
    LaunchedEffect(session.token, visible) {
        // 自動定位：登入後取得位置，並在開著 App 時每分鐘更新附近商店
        while (session.loggedIn && visible) {
            val wait = 60_000L - app.nearbyAgeMs()
            if (wait <= 0) { app.tickNearby(); delay(60_000L) } else delay(wait)
        }
    }
    // 即時位置：拿到第一次定位（代表有權限）後持續追蹤，只留在本機。背景時交給常駐服務，除非正在等下車
    val tracking = session.loggedIn && app.liveLoc != null
    LocationWatcher(tracking && (visible || app.alarm != null)) { la, ln -> app.onLiveLocation(la, ln) }
    cc.huhm.yotaipei.screens.AlarmTicker(app)
    val bgOn = app.bgLocation
    LaunchedEffect(tracking, bgOn) { if (backgroundLocationSupported()) setBackgroundLocation(tracking && bgOn) }
    cc.huhm.yotaipei.screens.RadioTicker(app)
    LaunchedEffect(Unit) {
        while (true) {
            delay(6 * 3600_000L)
            if (session.loggedIn) app.checkUpdate { r -> if (app.dialog == null) app.dialog = { cc.huhm.yotaipei.screens.UpdateDialog(app, r) } }
        }
    }
    LaunchedEffect(visible) {
        while (visible) {
            val age = nowMillis() - (app.weather?.updatedAt ?: 0L)
            if (session.loggedIn && app.weather != null && age > 20 * 60_000L) app.loadWeather()
            delay(10 * 60_000L)
        }
    }
    val dark = when (session.theme) { "dark" -> true; "light" -> false; else -> androidx.compose.foundation.isSystemInDarkTheme() }

    androidx.compose.runtime.CompositionLocalProvider(cc.huhm.yotaipei.ui.LocalApi provides app.api) {
    YoTheme(dark = dark, lang = session.lang) {
        PlatformBackHandler(enabled = app.stack.isNotEmpty() || app.dialog != null || app.tab != Tab.Explore) { app.back() }
        val c = Yo.colors
        Box(Modifier.fillMaxSize().background(c.bg).windowInsetsPadding(WindowInsets.safeDrawing)) {
            when {
                sharedTrip != null && !session.loggedIn -> TripPublicScreen(app, sharedTrip)
                tokenPage != null -> {
                    val (kind, tk) = tokenPage!!
                    if (kind == "reset") ResetPasswordScreen(app, tk) { tokenPage = null; authMode = "login"; setPath("/signin", replace = true) }
                    else VerifyEmailScreen(app, tk) { tokenPage = null; setPath("/", replace = true) }
                }
                !session.loggedIn && publicPath != null -> PublicShell(app, publicPath!!, onClose = { publicPath = null }, onOpen = { publicPath = it })
                !session.loggedIn -> {
                    AuthScreen(app, authMode, onMode = { authMode = it }, onOpen = { publicPath = it })
                    if (session.savedAccounts.isNotEmpty()) {
                        Row(
                            Modifier.align(Alignment.TopCenter).padding(8.dp).clip(cc.huhm.yotaipei.ui.PixelSmall).background(c.surface)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(t("回到：", "Back to: "), style = Yo.type.small, color = c.textMuted)
                            session.savedAccounts.take(3).forEach { a ->
                                Text("@" + a.username, style = Yo.type.small, color = c.accent, modifier = Modifier.clickable { app.switchAccount(a) }.padding(horizontal = 6.dp, vertical = 4.dp))
                            }
                        }
                    }
                }
                else -> MainShell(app)
            }
            app.dialog?.invoke()
            ToastHost(app.toastMessage, onDone = { app.toastMessage = null }, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 72.dp))
        }
    }
    }
}

private data class NavItem(val tab: Tab, val icon: ImageVector, val zh: String, val en: String)

private val NAV = listOf(
    NavItem(Tab.Explore, Icons.Outlined.Explore, "探索", "Explore"),
    NavItem(Tab.Threads, Icons.Outlined.Forum, "動態", "Threads"),
    NavItem(Tab.Transit, Icons.Outlined.Train, "交通", "Transit"),
    NavItem(Tab.Essentials, Icons.Outlined.Apps, "便利", "Essentials"),
    NavItem(Tab.Me, Icons.Outlined.Person, "我的", "Me"),
)

/** 分頁標題跟著畫面換；第一次打開時用伺服器給的標題 */
@Composable
private fun PageTitle(app: AppState) {
    val top = app.stack.lastOrNull()
    val nav = NAV.first { it.tab == app.tab }
    val title = if (top != null) routeTitle(app, top) else t(nav.zh, nav.en)
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(top, title) {
        // 地點頁自己會換成店名
        if (opened && top !is Route.PlaceDetail) setPageTitle(title)
        opened = true
    }
}

@Composable
private fun MainShell(app: AppState) {
    PageTitle(app)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 840.dp
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                SideNav(app)
                Box(Modifier.width(1.dp).fillMaxHeight().background(Yo.colors.line))
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                    Column(Modifier.widthIn(max = 760.dp).fillMaxSize()) {
                        RouteBar(app)
                        Box(Modifier.weight(1f).fillMaxWidth()) { ContentHost(app) }
                        if (app.stack.lastOrNull() != Route.Alarm) cc.huhm.yotaipei.screens.AlarmMiniBar(app, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                        if (app.stack.lastOrNull() != Route.Radio) cc.huhm.yotaipei.screens.RadioMiniBar(app, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                RouteBar(app)
                Box(Modifier.weight(1f).fillMaxWidth()) { ContentHost(app) }
                if (app.stack.lastOrNull() != Route.Alarm) cc.huhm.yotaipei.screens.AlarmMiniBar(app, Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                if (app.stack.lastOrNull() != Route.Radio) cc.huhm.yotaipei.screens.RadioMiniBar(app, Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                BottomNav(app)
            }
        }
    }
}

@Composable
private fun RouteBar(app: AppState) {
    val route = app.stack.lastOrNull() ?: return
    Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconAction(Icons.AutoMirrored.Outlined.ArrowBack, t("返回", "Back"), { app.back() }, tint = Yo.colors.text)
        Text(routeTitle(app, route), style = Yo.type.heading, color = Yo.colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun SideNav(app: AppState) {
    val c = Yo.colors
    Column(Modifier.width(240.dp).fillMaxHeight().padding(12.dp)) {
        cc.huhm.yotaipei.ui.LogoLockup(28.dp, Modifier.padding(horizontal = 12.dp, vertical = 16.dp))
        for (item in NAV) {
            val on = app.tab == item.tab
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(PixelControl)
                    .background(if (on) c.accent else c.bg)
                    .clickable { app.selectTab(item.tab) }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(item.icon, null, Modifier.size(18.dp), tint = if (on) c.accentText else c.textSecondary)
                Spacer(Modifier.width(10.dp))
                Text(if (app.lang == Lang.ZH) item.zh else item.en, style = Yo.type.body, color = if (on) c.accentText else c.textSecondary)
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
private fun BottomNav(app: AppState) {
    val c = Yo.colors
    Row(Modifier.fillMaxWidth().height(60.dp).background(c.surface).drawBehind { drawRect(c.ink, size = androidx.compose.ui.geometry.Size(size.width, 2.dp.toPx())) }, horizontalArrangement = Arrangement.SpaceAround) {
        for (item in NAV) {
            val on = app.tab == item.tab && app.stack.isEmpty()
            Column(
                Modifier.weight(1f).fillMaxHeight().clickable { app.selectTab(item.tab) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(item.icon, null, Modifier.size(22.dp), tint = if (on) c.accent else c.textMuted)
                Spacer(Modifier.height(2.dp))
                Text(if (app.lang == Lang.ZH) item.zh else item.en, style = Yo.type.label, color = if (on) c.text else c.textMuted)
            }
        }
    }
}

@Composable
private fun ContentHost(app: AppState) {
    val route = app.stack.lastOrNull()
    // 每一頁記住自己的捲動位置：從地點頁按返回，會回到清單原本的地方
    val holder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val screen = if (route == null) "tab:${app.tab}" else Routes.pathOf(app.tab, route)
    remember(screen, app.stack.size) { if (app.freshScreens.remove(screen)) holder.removeState(screen) }
    key(screen) { holder.SaveableStateProvider(screen) {
        if (route == null) {
            when (app.tab) {
                Tab.Explore -> ExploreScreen(app)
                Tab.Threads -> FeedScreen(app)
                Tab.Transit -> TransitScreen(app)
                Tab.Essentials -> EssentialsScreen(app)
                Tab.Me -> MeScreen(app)
            }
        } else {
            when (route) {
                is Route.PlaceDetail -> PlaceDetailScreen(app, route.id)
                is Route.PlaceList -> PlaceListScreen(app, route.params)
                Route.Themes -> ThemesScreen(app)
                Route.Wheel -> WheelScreen(app)
                Route.Gacha -> GachaScreen(app)
                Route.Magazine -> MagazineScreen(app)
                is Route.Article -> ArticleScreen(app, route.id)
                Route.NightMarkets -> NightMarketsScreen(app)
                is Route.NightMarket -> NightMarketScreen(app, route.id)
                Route.Rain -> RainScreen(app)
                Route.Planner -> PlannerScreen(app)
                is Route.ThreadDetail -> ThreadDetailScreen(app, route.id)
                is Route.Compose -> ComposeScreen(app, route.parentId, route.quoteId, route.preview, route.placeId)
                is Route.Profile -> ProfileScreen(app, route.username)
                is Route.Facility -> FacilityScreen(app, route.type)
                Route.Sos -> SosScreen(app)
                Route.HelpCard -> HelpCardScreen(app)
                Route.Shopping -> ShoppingScreen(app)
                Route.Departure -> DepartureScreen(app)
                Route.Alarm -> AlarmScreen(app)
                Route.Favorites -> FavoritesScreen(app)
                Route.TripMap -> TripMapScreen(app)
                Route.Itineraries -> ItinerariesScreen(app)
                Route.Settings -> SettingsScreen(app)
                Route.EditProfile -> EditProfileScreen(app)
                is Route.Legal -> LegalScreen(route.privacy)
                Route.AdSubmit -> AdSubmitScreen(app)
                Route.MyAds -> MyAdsScreen(app)
                Route.AdAdmin -> AdAdminScreen(app)
                Route.About -> AboutScreen(app)
                Route.Download -> DownloadScreen(app)
                Route.MapView -> MapScreen(app)
                Route.Nearby -> cc.huhm.yotaipei.screens.NearbyScreen(app)
                Route.Radio -> cc.huhm.yotaipei.screens.RadioScreen(app)
                is Route.Plan -> cc.huhm.yotaipei.screens.RoutePlanScreen(app, route)
                Route.Changelog -> ChangelogScreen()
                Route.Support -> SupportScreen(app)
                Route.Notifications -> NotificationsScreen(app)
                is Route.Admin -> AdminScreen(app, route.section)
            }
        }
    } }
}

@Composable
private fun routeTitle(app: AppState, route: Route): String = when (route) {
    is Route.PlaceDetail -> t("地點", "Place")
    is Route.PlaceList -> if (route.titleZh.isNotBlank()) t(route.titleZh, route.titleEn) else placeListTitle(app, route.params)
    Route.Themes -> t("懶人包", "Collections")
    Route.Wheel -> t("轉盤", "Spin")
    Route.Gacha -> t("抽一張", "Draw a card")
    Route.Magazine -> t("城市誌", "City notes")
    is Route.Article -> t("城市誌", "City notes")
    Route.NightMarkets -> t("夜市", "Night markets")
    is Route.NightMarket -> t("夜市", "Night market")
    Route.Rain -> t("下雨了", "Rain plan")
    Route.Planner -> t("AI 行程", "AI itinerary")
    is Route.ThreadDetail -> t("串文", "Thread")
    is Route.Compose -> if (route.parentId != null) t("回覆", "Reply") else t("新串文", "New thread")
    is Route.Profile -> "@${route.username}"
    is Route.Facility -> facilityTitle(route.type)
    Route.Sos -> t("求助", "Help")
    Route.HelpCard -> t("求助大字卡", "Help card")
    Route.Shopping -> t("退稅與伴手禮", "Tax refund & souvenirs")
    Route.Departure -> t("出境規劃", "Departure planner")
    Route.Alarm -> t("下車提醒", "Stop alarm")
    Route.Favorites -> t("收藏", "Saved")
    Route.TripMap -> t("移動軌跡", "Trip map")
    Route.Itineraries -> t("我的行程", "My itineraries")
    Route.Settings -> t("設定", "Settings")
    Route.EditProfile -> t("編輯個人資料", "Edit profile")
    is Route.Legal -> if (route.privacy) t("隱私權政策", "Privacy policy") else t("服務條款", "Terms of service")
    Route.AdSubmit -> t("免費刊登", "Free listing")
    Route.MyAds -> t("我的刊登", "My listings")
    Route.AdAdmin -> t("刊登審核", "Review listings")
    Route.About -> t("關於遊台北", "About")
    Route.Download -> t("下載 App", "Get the app")
    Route.MapView -> t("地圖", "Map")
    Route.Nearby -> t("附近商店", "Nearby shops")
    Route.Radio -> "UPop Radio"
    is Route.Plan -> t("交通規劃", "Directions")
    Route.Changelog -> t("更新紀錄", "Changelog")
    Route.Support -> t("客服中心", "Support")
    Route.Notifications -> t("通知", "Notifications")
    is Route.Admin -> t("管理後台", "Admin")
}

@Composable
private fun placeListTitle(app: AppState, params: Map<String, String>): String {
    val meta = app.meta
    params["theme"]?.let { id -> meta?.themes?.firstOrNull { it.id == id }?.let { return t(it.titleZh, it.titleEn) } }
    params["district"]?.let { return districtName(it, lang()) }
    if (params["tags"]?.contains("accessible") == true) return t("輪椅友善", "Wheelchair friendly")
    if (params["tags"]?.contains("kids") == true) return t("親子友善", "Kid friendly")
    return t("店家景點", "Places")
}
