package cc.huhm.yotaipei.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Shield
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
import cc.huhm.yotaipei.Lang
import cc.huhm.yotaipei.Route
import cc.huhm.yotaipei.appVersionName
import cc.huhm.yotaipei.data.AppNotification
import cc.huhm.yotaipei.dateText
import cc.huhm.yotaipei.lang
import cc.huhm.yotaipei.openExternalUrl
import cc.huhm.yotaipei.platformIsWeb
import cc.huhm.yotaipei.relativeTime
import cc.huhm.yotaipei.rememberPushController
import cc.huhm.yotaipei.t
import cc.huhm.yotaipei.ui.Avatar
import cc.huhm.yotaipei.ui.Chip
import cc.huhm.yotaipei.ui.ChipRow
import cc.huhm.yotaipei.ui.EmptyState
import cc.huhm.yotaipei.ui.Field
import cc.huhm.yotaipei.ui.Hairline
import cc.huhm.yotaipei.ui.Icon
import cc.huhm.yotaipei.ui.IconAction
import cc.huhm.yotaipei.ui.ListRow
import cc.huhm.yotaipei.ui.NameWithBadge
import cc.huhm.yotaipei.ui.PixelDivider
import cc.huhm.yotaipei.ui.PixelSmall
import cc.huhm.yotaipei.ui.PrimaryButton
import cc.huhm.yotaipei.ui.SecondaryButton
import cc.huhm.yotaipei.ui.SectionHeader
import cc.huhm.yotaipei.ui.SkylineBanner
import cc.huhm.yotaipei.ui.Tag
import cc.huhm.yotaipei.ui.VerifiedBadge
import cc.huhm.yotaipei.ui.Yo
import cc.huhm.yotaipei.ui.YoCard

const val OFFICIAL_USERNAME = "yo.taipei"

// ======================================================================
//  更新紀錄
// ======================================================================
data class ChangeEntry(val version: String, val date: String, val titleZh: String, val titleEn: String, val itemsZh: List<String>, val itemsEn: List<String>)

val CHANGELOG = listOf(
    ChangeEntry(
        "1.3.1", "2026-12-25", "管理員可以新增地點", "Admins can add places",
        listOf(
            "管理後台可以手動新增地點，存好馬上寫進資料庫",
            "新增時可以用地址、地圖連結或拖曳地圖選位置，附近有同名地點會提醒",
        ),
        listOf(
            "Admins can add places by hand, saved right away",
            "Pick the spot by address, map link or dragging the map, with a duplicate check",
        ),
    ),
    ChangeEntry(
        "1.3.0", "2026-12-22", "地圖、交通與店家資料大升級", "Better map, transit and place data",
        listOf(
            "地圖縮小時圖釘會合併成數字，可以在地圖上搜尋，點圖釘就有店家卡片，還能只看現在有開的店",
            "公車可以看附近站牌與到站時間，並加入新北公車與新北 YouBike",
            "捷運站顯示今天的首末班車",
            "下車提醒換到別的頁面也會繼續",
            "電台可以在背景播放，也能設定睡眠定時",
            "店家顯示一週營業時間與幾點打烊，更多地址補上門牌",
            "發現資料有誤可以建議修改",
            "設定裡可以查看登入中的裝置並遠端登出",
            "AI 行程最多 5 天，可以看地圖與分享",
            "深色模式可以跟著系統",
            "修正地圖一直顯示收集中、公車站序、營業時間判讀、照片轉向與分享連結等問題",
        ),
        listOf(
            "Map: grouped pins, search, place cards and an open-now filter",
            "Nearby bus stops with arrivals, plus New Taipei buses and YouBike",
            "First and last trains for each MRT station",
            "The stop alarm keeps running across pages",
            "Radio plays in the background, with a sleep timer",
            "Weekly opening hours, closing times and more street numbers",
            "Suggest a correction when a place is wrong",
            "See signed-in devices and sign them out remotely",
            "AI itineraries up to 5 days, with map and sharing",
            "Dark mode can follow your system",
            "Fixes for the map, bus stop order, opening hours, photo rotation and share links",
        ),
    ),
    ChangeEntry(
        "1.2.2", "2026-12-21", "更可靠的資料與行程", "More reliable data and plans",
        listOf(
            "AI 行程會對照營業時間，店休自動換成附近有開的地點",
            "行程每站之間顯示步行或搭車時間，每天步行有上限",
            "行程新增「長輩」與「輪椅／無障礙」選項",
            "捷運、公車、YouBike、天氣都標示資料來源與更新時間，資料過時或取不到會提醒",
            "地圖拖曳更順暢",
            "管理後台新增資料品質與管理紀錄",
        ),
        listOf(
            "Itineraries respect opening hours and swap in open places nearby",
            "Travel time between stops and daily walking limits",
            "New seniors and step-free options",
            "Source and last-updated time on transit and weather, with stale-data warnings",
            "Smoother map dragging",
            "Admin: data quality and audit log",
        ),
    ),
    ChangeEntry(
        "1.2.1", "2026-12-20", "電台、地圖與帳號切換", "Radio, map and account switching",
        listOf(
            "地圖與清單上的店家都會顯示地址",
            "已經歇業的店不會再出現，也可以回報「這家店不在了」",
            "電台字幕跟著實際播出的聲音走，不再延遲",
            "官方帳號 @yo.taipei、@founder 顯示藍勾勾",
            "新增 UPop Radio：18 個新聞、科技、路況與電台直播頻道，播放時有即時字幕與原始來源",
            "地圖可以直接拖曳、雙指或滾輪縮放，範圍內所有店家都會標出來",
            "地圖上的「我的位置」會跟著你即時移動；位置只存在這支手機",
            "Android 有新版本時自動通知，一鍵下載並安裝",
            "可以同時登入多個帳號，在設定裡一鍵切換",
        ),
        listOf(
            "Addresses for every shop on the map and in lists",
            "Closed shops are hidden; report a place that's gone",
            "Radio captions now follow the audio you hear",
            "Official accounts show a blue check",
            "New UPop Radio with live captions and sources",
            "Pan and pinch/scroll to zoom the map; every shop in view is shown",
            "Your location dot moves in real time and stays on your device",
            "Android: automatic update check with one-tap install",
            "Switch between multiple accounts in Settings",
        ),
    ),
    ChangeEntry(
        "1.1.0", "2026-12-20", "附近商店與交通規劃", "Nearby shops and directions",
        listOf(
            "新增「附近商店」：開著 App 每分鐘跟著位置更新身邊的店",
            "搜尋找得到大台北幾乎所有店家，找不到的也會自動補進資料庫",
            "貼上 Google 地圖、Apple 地圖或 OpenStreetMap 的分享連結，自動抓店名、地址和位置",
            "地點頁新增「規劃」：顯示每一段轉乘、路線、站名、幾號出口出站、出站後步行路線與時間",
        ),
        listOf(
            "New Nearby shops: updates every minute while the app is open",
            "Search almost any shop in Greater Taipei",
            "Paste a Google Maps, Apple Maps or OpenStreetMap link to add a place",
            "New Directions on every place: transfers, lines, stations, exits and walking after you leave the station",
        ),
    ),
    ChangeEntry(
        "1.0.0", "2026-12-20", "正式版", "First official release",
        listOf(
            "遊台北第一個正式版，網頁版與 Android 同步上線",
            "頭像可以拖曳、縮放裁切，大檔案自動壓縮",
            "修正：上傳頭像時出現「頭像圖片不正確」",
            "之前的測試版更新內容整理在下方",
        ),
        listOf(
            "The first official release of YoTaipei on web and Android",
            "Drag and zoom to crop your profile photo; large files are compressed automatically",
            "Fixed: \"invalid avatar image\" when uploading a photo",
            "Earlier beta updates are listed below",
        ),
    ),
    ChangeEntry(
        "0.8", "2026-12-20", "新 logo 與個人資料", "New logo and profiles",
        listOf(
            "遊台北有了自己的像素 logo：磚紅底上的台北 101",
            "個人資料可以換頭像，加上所在地與個人網站，串文、通知都會顯示頭像",
            "動態網址改為 /posts，舊連結會自動轉過去",
            "移除捷運即時頁",
        ),
        listOf(
            "A new pixel logo: Taipei 101 on brick red",
            "Profiles now have photos, location and website; photos show on posts and notifications",
            "The feed moved to /posts; old links redirect",
            "Removed the metro live page",
        ),
    ),
    ChangeEntry(
        "0.7", "2026-12-20", "像素地圖、忘記密碼與更安全", "Pixel map, password reset and safety",
        listOf(
            "新增像素風地圖 /map：附近店家景點、公廁等設施都能在地圖上看，店家頁也有小地圖",
            "按「地圖」會用店名＋地址直接打開 Google 地圖上的真實地點",
            "忘記密碼可以寄信重設，註冊後可確認 Email",
            "網頁版註冊加上 Cloudflare Turnstile 防機器人，發文有頻率限制",
            "串文圖片改存 Cloudflare，上限提高到 5MB",
            "沒有網路時也能看求助卡、緊急資訊、設施與收藏",
        ),
        listOf(
            "New pixel map at /map: nearby places and facilities on a map, plus a mini map on each place",
            "Map buttons open the real place in Google Maps by name and address",
            "Reset your password by email; confirm your email after signing up",
            "Cloudflare Turnstile on web sign-up and rate limits on posting",
            "Thread images now stored on Cloudflare, up to 5MB",
            "Help card, emergency info, facilities and saved places work offline",
        ),
    ),
    ChangeEntry(
        "0.6", "2026-12-20", "下載頁", "Download page",
        listOf(
            "新增 /download 下載頁：Android APK、iPhone 與電腦安裝方式，Android 會提示是否有新版",
        ),
        listOf(
            "New /download page with the Android APK and install steps for iPhone and desktop; Android shows when an update is available",
        ),
    ),
    ChangeEntry(
        "0.5", "2026-12-20", "正式網域與搜尋", "New domain and search",
        listOf(
            "正式網址改為 yotp.huhm.cc，舊網址會自動轉過來",
            "每個店家、夜市、城市誌與設施頁都有自己的標題與說明，Google 搜尋得到",
            "探索頁的篩選也有網址，例如 /places?area=ximen&line=BL，可以直接分享",
            "回覆與引用的網址會帶上原串文",
        ),
        listOf(
            "The site now lives at yotp.huhm.cc; the old address redirects",
            "Every place, night market, article and facility page has its own title and description for Google",
            "Explore filters have links too, like /places?area=ximen&line=BL",
            "Reply and quote links include the original thread",
        ),
    ),
    ChangeEntry(
        "0.4", "2026-12-20", "官方帳號、通知與獨立網址", "Official account, notifications and links",
        listOf(
            "官方帳號 @yo.taipei 上線，官方與認證帳號會顯示藍勾勾",
            "串文可以檢舉；官方可隱藏、刪除串文，管理會員與認證",
            "新增通知中心：回覆、按讚、轉發、引用、追蹤與官方公告",
            "網頁版可安裝到主畫面（PWA），並支援推播通知；Android 版會在背景檢查新通知",
            "每個頁面都有自己的網址，例如 /toilet、/posts、/support、/about、/changelog",
            "新增客服中心、關於頁與這份更新紀錄",
        ),
        listOf(
            "The official @yo.taipei account is live; official and verified accounts show a blue check",
            "Threads can be reported; the official team can hide or delete threads and manage members",
            "Notifications for replies, likes, reposts, quotes, follows and announcements",
            "Install the web app to your home screen (PWA) with push notifications; Android checks for new activity in the background",
            "Every page has its own link, like /toilet, /support, /about and /changelog",
            "New support center, about page and this changelog",
        ),
    ),
    ChangeEntry(
        "0.3", "2026-12-20", "全平台像素風", "Pixel look everywhere",
        listOf("全部文字改用俐方體 11 號", "階梯直角框、硬邊陰影與點陣圖示", "首頁與登入頁的台北天際線，夜間模式是夜市燈火"),
        listOf("Cubic 11 pixel font everywhere", "Stepped corners, hard shadows and pixel icons", "Taipei skyline on Explore and sign-in, night-market colors in dark mode"),
    ),
    ChangeEntry(
        "0.2", "2026-12-20", "帳號、店家資料庫與串文", "Accounts, places and threads",
        listOf(
            "Email＋使用者名稱＋密碼註冊，可刪除帳號",
            "585 筆台北店家景點，營業中、商圈、捷運線、預算與無障礙篩選",
            "類 Threads 的串文，輸入店名或地址自動比對店家",
            "捷運到站倒數、公車、YouBike、下車提醒、出境規劃",
            "公廁、飲水機、哺乳室、電梯、藥局一鍵找，求助大字卡",
            "夜市攤位、雨天改道、退稅與伴手禮、打卡軌跡分享卡",
        ),
        listOf(
            "Sign up with email, username and password; delete your account anytime",
            "585 Taipei places with open-now, area, MRT line, budget and accessibility filters",
            "Threads-style posts that match the shop or address you type",
            "MRT countdowns, buses, YouBike, stop alarm and departure planner",
            "One tap for toilets, water, nursing rooms, elevators and pharmacies, plus a help card",
            "Night-market stalls, rain plans, tax refund and souvenirs, shareable trip cards",
        ),
    ),
    ChangeEntry(
        "0.1", "2026-12-19", "第一版", "First release",
        listOf("探索 12 區景點美食住宿", "AI 行程（NVIDIA Nemotron）", "中央氣象署天氣每 10 分鐘更新", "店家免費刊登"),
        listOf("Explore 12 districts", "AI itineraries (NVIDIA Nemotron)", "CWA weather every 10 minutes", "Free business listings"),
    ),
)

@Composable
fun ChangelogScreen() {
    val c = Yo.colors
    val l = lang()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Text(t("目前版本 ", "Current build ") + appVersionName(), style = Yo.type.small, color = c.textMuted)
        }
        items(CHANGELOG, key = { it.version }) { e ->
            YoCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Tag(if (e.version.startsWith("0.")) t("測試版 ", "Beta ") + e.version else "v${e.version}", tone = if (e.version.startsWith("0.")) c.textMuted else c.accent)
                    Spacer(Modifier.width(8.dp))
                    Text(e.date, style = Yo.type.small, color = c.textMuted)
                }
                Spacer(Modifier.height(8.dp))
                Text(if (l == Lang.EN) e.titleEn else e.titleZh, style = Yo.type.title, color = c.text)
                Spacer(Modifier.height(8.dp))
                (if (l == Lang.EN) e.itemsEn else e.itemsZh).forEach { line ->
                    Row(Modifier.padding(vertical = 3.dp)) {
                        Box(Modifier.padding(top = 8.dp).size(6.dp).background(c.accent))
                        Spacer(Modifier.width(10.dp))
                        Text(line, style = Yo.type.body, color = c.textSecondary)
                    }
                }
            }
        }
    }
}

// ======================================================================
//  關於
// ======================================================================
@Composable
fun AboutScreen(app: AppState) {
    val c = Yo.colors
    val loggedIn = app.session.loggedIn
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SkylineBanner(height = 96.dp)
        Text(t("遊台北", "YoTaipei"), style = Yo.type.display, color = c.text)
        Text(
            t(
                "給在台北生活和旅行的人：找店、看捷運公車到站、下雨時改走室內、一鍵找廁所與求助資訊，也能和在地人用串文聊台北。資料來自台北市開放資料、交通部 TDX、中央氣象署與使用者回報。",
                "For people living in or visiting Taipei: find places, check MRT and bus arrivals, stay dry when it rains, find toilets and help fast, and talk Taipei with locals. Data comes from Taipei open data, MOTC TDX, the Central Weather Administration and community reports.",
            ),
            style = Yo.type.body, color = c.textSecondary,
        )
        YoCard(Modifier.fillMaxWidth(), onClick = if (loggedIn) ({ app.navigate(Route.Profile(OFFICIAL_USERNAME)) }) else null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                cc.huhm.yotaipei.ui.LogoMark(44.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    NameWithBadge("遊台北 YoTaipei", true)
                    Text("@$OFFICIAL_USERNAME", style = Yo.type.small, color = c.textMuted)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(t("官方帳號：公告、活動與社群管理", "Official account: announcements, events and moderation"), style = Yo.type.small, color = c.textSecondary)
        }
        if (platformIsWeb()) {
            YoCard(Modifier.fillMaxWidth()) {
                Text(t("加到主畫面", "Add to home screen"), style = Yo.type.heading, color = c.text)
                Spacer(Modifier.height(4.dp))
                Text(
                    t("iPhone：Safari 分享 → 加入主畫面。Android：Chrome 選單 → 安裝應用程式。安裝後就能收到推播。",
                        "iPhone: Safari Share → Add to Home Screen. Android: Chrome menu → Install app. Push notifications work after installing."),
                    style = Yo.type.small, color = c.textSecondary,
                )
            }
        } else {
            SecondaryButton(t("開啟網頁版", "Open the web version"), { openExternalUrl("https://yotp.huhm.cc") }, Modifier.fillMaxWidth())
        }
        Column {
            ListRow(t("下載 App", "Get the app"), onClick = { app.openOrPublic("/download") })
            Hairline()
            ListRow(t("更新紀錄", "Changelog"), subtitle = "v${CHANGELOG.first().version}", onClick = { app.openOrPublic("/changelog") })
            Hairline()
            ListRow(t("客服中心", "Support"), onClick = { app.openOrPublic("/support") })
            Hairline()
            ListRow(t("隱私權政策", "Privacy policy"), onClick = { app.openOrPublic("/privacy") })
            Hairline()
            ListRow(t("服務條款", "Terms of service"), onClick = { app.openOrPublic("/terms") })
            Hairline()
            ListRow(t("原始碼", "Source code"), subtitle = "github.com/huhm-cc/yo-taipei", onClick = { openExternalUrl("https://github.com/huhm-cc/yo-taipei") })
        }
        Text(t("版本 ", "Version ") + appVersionName(), style = Yo.type.label, color = c.textMuted)
    }
}

/** 未登入時的公開頁面切換 */
var publicNavigator: ((String) -> Unit)? = null

fun AppState.openOrPublic(path: String) {
    if (session.loggedIn) openPathPush(path) else publicNavigator?.invoke(path)
}

private fun AppState.openPathPush(path: String) {
    val target = cc.huhm.yotaipei.Routes.parse(path) ?: return
    target.route?.let { navigate(it) }
}

@Composable
fun PublicShell(app: AppState, path: String, onClose: () -> Unit, onOpen: (String) -> Unit) {
    val c = Yo.colors
    LaunchedEffect(Unit) { publicNavigator = onOpen }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconAction(Icons.AutoMirrored.Outlined.ArrowBack, t("返回", "Back"), onClose, tint = c.text)
            Text(
                when (path) {
                    "/about" -> t("關於遊台北", "About")
                    "/download" -> t("下載 App", "Get the app")
                    "/changelog" -> t("更新紀錄", "Changelog")
                    "/support" -> t("客服中心", "Support")
                    "/privacy" -> t("隱私權政策", "Privacy policy")
                    else -> t("服務條款", "Terms of service")
                },
                style = Yo.type.heading, modifier = Modifier.weight(1f),
            )
            cc.huhm.yotaipei.ui.TextAction(t("登入", "Sign in"), onClose)
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = 760.dp).fillMaxSize()) {
                when (path) {
                    "/about" -> AboutScreen(app)
                    "/download" -> DownloadScreen(app)
                    "/changelog" -> ChangelogScreen()
                    "/support" -> SupportScreen(app)
                    "/privacy" -> LegalScreen(true)
                    else -> LegalScreen(false)
                }
            }
        }
    }
}

// ======================================================================
//  客服中心
// ======================================================================
private val FAQ = listOf(
    Triple("忘記密碼怎麼辦？", "Forgot your password?", "請用下方表單選「帳號」並留下註冊 Email，我們會協助你重設。" to "Use the form below, pick “Account” and leave your sign-up email. We'll help you reset it."),
    Triple("店家資料錯了或歇業了", "A place is wrong or closed", "在店家頁按「回報」選歇業或營業中，或在這裡留言告訴我們。" to "Open the place and tap Report, or tell us here."),
    Triple("怎麼收到通知？", "How do I get notifications?", "到「通知」或「設定」開啟推播。iPhone 需要先把網頁加到主畫面。" to "Turn on push in Notifications or Settings. On iPhone, add the site to your home screen first."),
    Triple("怎麼刪除帳號？", "How do I delete my account?", "設定 → 刪除帳號，輸入密碼後會永久刪除所有資料。" to "Settings → Delete account. Everything is removed permanently."),
    Triple("想刊登店家", "List my business", "網頁版「我的」→ 免費刊登，審核通過後會顯示在探索頁。" to "On the web, Me → Free listing. It shows on Explore after review."),
)

@Composable
fun SupportScreen(app: AppState) {
    val c = Yo.colors
    val l = lang()
    val loggedIn = app.session.loggedIn
    var email by remember { mutableStateOf(app.account?.email ?: "") }
    var topic by remember { mutableStateOf("bug") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(0) }
    var open by remember { mutableStateOf<Int?>(null) }
    val mine = if (loggedIn) rememberLoad(app, sent) { app.api.myTickets() } else null
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(t("常見問題", "FAQ"), Modifier.padding(top = 12.dp))
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FAQ.forEachIndexed { i, (zh, en, a) ->
                YoCard(Modifier.fillMaxWidth(), onClick = { open = if (open == i) null else i }, padding = 12.dp) {
                    Text(if (l == Lang.EN) en else zh, style = Yo.type.bodyStrong, color = c.text)
                    if (open == i) {
                        Spacer(Modifier.height(6.dp))
                        Text(if (l == Lang.EN) a.second else a.first, style = Yo.type.body, color = c.textSecondary)
                    }
                }
            }
        }
        SectionHeader(t("聯絡我們", "Contact us"))
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ChipRow(Modifier.padding(horizontal = 0.dp)) {
                listOf(
                    "bug" to t("問題回報", "Bug"), "account" to t("帳號", "Account"), "place" to t("店家資料", "Places"),
                    "ads" to t("刊登", "Listings"), "privacy" to t("隱私", "Privacy"), "other" to t("其他", "Other"),
                ).forEach { (id, label) -> Chip(label, topic == id, { topic = id }) }
            }
            Field(email, { email = it }, "Email", "name@example.com", keyboardType = androidx.compose.ui.text.input.KeyboardType.Email)
            Field(message, { message = it }, t("內容", "Message"), t("描述你遇到的狀況", "What happened?"), singleLine = false, minLines = 4)
            PrimaryButton(t("送出", "Send"), {
                busy = true
                app.act {
                    try {
                        app.api.createTicket(email.trim(), topic, message.trim())
                        message = ""
                        sent++
                        app.toast(app.tr("已送出，我們會用 Email 或通知回覆你", "Sent. We'll reply by email or notification"))
                    } finally { busy = false }
                }
            }, Modifier.fillMaxWidth(), enabled = email.contains("@") && message.trim().length >= 5, loading = busy)
        }
        if (mine != null) {
            val items = mine.data?.items.orEmpty()
            if (items.isNotEmpty()) {
                SectionHeader(t("我的客服紀錄", "My requests"))
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items.forEach { tk ->
                        YoCard(Modifier.fillMaxWidth(), padding = 12.dp) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Tag(if (tk.status == "open") t("處理中", "Open") else t("已回覆", "Answered"), tone = if (tk.status == "open") c.warn else c.good)
                                Spacer(Modifier.width(8.dp))
                                Text(dateText(tk.createdAt), style = Yo.type.small, color = c.textMuted)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(tk.message, style = Yo.type.body, color = c.text)
                            tk.reply?.let {
                                Spacer(Modifier.height(8.dp))
                                PixelDivider()
                                Spacer(Modifier.height(8.dp))
                                NameWithBadge(t("遊台北客服", "YoTaipei support"), true, Yo.type.small, c.textSecondary)
                                Text(it, style = Yo.type.body, color = c.textSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ======================================================================
//  通知
// ======================================================================
@Composable
fun rememberPushToggle(app: AppState): Pair<String, () -> Unit> {
    val push = rememberPushController()
    var status by remember { mutableStateOf("off") }
    var version by remember { mutableStateOf(0) }
    LaunchedEffect(version) { push.status { status = it } }
    val toggle: () -> Unit = {
        when (status) {
            "on" -> push.disable { ep ->
                if (ep != null) app.act { app.api.pushUnsubscribe(ep) }
                version++
                app.toast(app.tr("已關閉推播", "Push turned off"))
            }
            "unsupported" -> app.toast(app.tr("這個瀏覽器不支援推播；iPhone 請先加到主畫面", "This browser can't receive push. On iPhone, add to home screen first"))
            "denied" -> app.toast(app.tr("通知權限被封鎖，請到瀏覽器或系統設定開啟", "Notifications are blocked. Allow them in browser or system settings"))
            else -> app.act {
                val key = if (platformIsWeb()) app.api.pushKey().publicKey else ""
                push.enable(key) { result ->
                    when {
                        result == null -> app.toast(app.tr("沒有取得通知權限", "Notification permission wasn't granted"))
                        result == "local" -> app.toast(app.tr("已開啟通知", "Notifications on"))
                        else -> app.act { app.api.pushSubscribe(result); app.toast(app.tr("已開啟推播", "Push notifications on")) }
                    }
                    version++
                }
            }
        }
    }
    return status to toggle
}

@Composable
fun PushSettingRow(app: AppState) {
    val (status, toggle) = rememberPushToggle(app)
    ListRow(
        t("推播通知", "Push notifications"),
        subtitle = when (status) {
            "on" -> t("已開啟", "On")
            "denied" -> t("權限被封鎖", "Blocked")
            "unsupported" -> t("此瀏覽器不支援", "Not supported here")
            else -> t("已關閉", "Off")
        },
        icon = Icons.Outlined.Notifications,
        onClick = toggle,
    )
}

@Composable
fun NotificationsScreen(app: AppState) {
    val c = Yo.colors
    val l = lang()
    val h = rememberLoad(app, "notifications") { app.api.notifications() }
    LaunchedEffect(h.data) {
        if ((h.data?.unread ?: 0) > 0) runCatching { app.api.markNotificationsRead() }.onSuccess { app.unread = 0 }
    }
    val (status, toggle) = rememberPushToggle(app)
    LazyColumn(Modifier.fillMaxSize()) {
        if (status != "on") item {
            YoCard(Modifier.padding(16.dp).fillMaxWidth()) {
                Text(t("開啟推播，有人回覆或官方公告時馬上知道", "Turn on push to hear about replies and announcements"), style = Yo.type.body, color = c.text)
                Spacer(Modifier.height(12.dp))
                PrimaryButton(t("開啟推播", "Turn on push"), toggle, Modifier.fillMaxWidth(), icon = Icons.Outlined.Notifications)
            }
        }
        val items = h.data?.items
        when {
            items == null && h.error != null -> item { cc.huhm.yotaipei.ui.ErrorState(h.error ?: "", onRetry = { h.reload() }) }
            items == null -> item { cc.huhm.yotaipei.ui.Loading() }
            items.isEmpty() -> item { EmptyState(t("還沒有通知", "No notifications yet")) }
            else -> items(items, key = { it.id }) { n ->
                NotificationRow(app, n, l)
                Hairline()
            }
        }
    }
}

@Composable
private fun NotificationRow(app: AppState, n: AppNotification, l: Lang) {
    val c = Yo.colors
    val icon = when (n.kind) {
        "reply" -> Icons.Outlined.ChatBubbleOutline
        "like" -> Icons.Outlined.Favorite
        "repost" -> Icons.Outlined.Repeat
        "quote" -> Icons.Outlined.FormatQuote
        "follow" -> Icons.Outlined.PersonAdd
        "broadcast" -> Icons.Outlined.Campaign
        else -> Icons.Outlined.Shield
    }
    val tint = when (n.kind) { "like" -> c.accent; "broadcast" -> Color(0xFF2E75B6); "follow" -> c.good; else -> c.textSecondary }
    Row(
        Modifier.fillMaxWidth()
            .background(if (n.read) Color.Transparent else c.accentSoft.copy(alpha = 0.5f))
            .clickable {
                when {
                    // 公告與系統通知：打開全文，有附頁面的再從裡面前往
                    n.kind == "broadcast" || n.kind == "mod" -> app.dialog = {
                        cc.huhm.yotaipei.ui.DialogFrame(if (l == Lang.EN) n.titleEn else n.titleZh, { app.dialog = null }) {
                            Text(relativeTime(n.createdAt, l), style = Yo.type.small, color = Yo.colors.textMuted)
                            Spacer(Modifier.height(12.dp))
                            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                                Text(if (l == Lang.EN) n.bodyEn else n.bodyZh, style = Yo.type.body, color = Yo.colors.text)
                            }
                            Spacer(Modifier.height(16.dp))
                            if (n.url != null) {
                                PrimaryButton(t("前往看看", "Take me there"), { app.dialog = null; app.openPathPushPublic(n.url) }, Modifier.fillMaxWidth())
                                Spacer(Modifier.height(8.dp))
                            }
                            SecondaryButton(t("關閉", "Close"), { app.dialog = null }, Modifier.fillMaxWidth())
                        }
                    }
                    n.url != null -> app.openPathPushPublic(n.url)
                    n.threadId != null -> app.navigate(Route.ThreadDetail(n.threadId))
                    n.actor != null -> app.navigate(Route.Profile(n.actor.username))
                }
            }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box {
            if (n.actor != null) Avatar(n.actor.displayName, 40.dp, n.actor.avatarUrl)
            else Box(Modifier.size(40.dp).clip(PixelSmall).background(c.surfaceAlt), contentAlignment = Alignment.Center) { VerifiedBadge(20.dp) }
            Box(Modifier.align(Alignment.BottomEnd).size(18.dp).clip(PixelSmall).background(c.surface), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(14.dp), tint = tint)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            if (n.actor != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NameWithBadge(n.actor.displayName, n.actor.verified, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(6.dp))
                    Text(relativeTime(n.createdAt, l), style = Yo.type.small, color = c.textMuted)
                }
                Text(if (l == Lang.EN) n.bodyEn else n.bodyZh, style = Yo.type.body, color = c.textSecondary)
                n.snippet?.takeIf { it.isNotBlank() }?.let { Text(it, style = Yo.type.small, color = c.textMuted, maxLines = 2) }
            } else {
                Text(if (l == Lang.EN) n.titleEn else n.titleZh, style = Yo.type.bodyStrong, color = c.text)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NameWithBadge(t("遊台北", "YoTaipei"), true, style = Yo.type.small, color = c.textMuted, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(6.dp))
                    Text(relativeTime(n.createdAt, l), style = Yo.type.small, color = c.textMuted)
                }
                Spacer(Modifier.height(4.dp))
                var cut by remember(n.id) { mutableStateOf(false) }
                Text(
                    if (l == Lang.EN) n.bodyEn else n.bodyZh, style = Yo.type.body, color = c.textSecondary, maxLines = 4,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, onTextLayout = { cut = it.hasVisualOverflow },
                )
                if (cut) Text(t("看全文", "Read more"), style = Yo.type.small, color = c.accent, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

private fun AppState.openPathPushPublic(path: String) {
    val target = cc.huhm.yotaipei.Routes.parse(path) ?: return
    val r = target.route
    if (r != null) navigate(r) else selectTab(target.tab)
}
