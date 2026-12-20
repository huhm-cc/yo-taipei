package cc.huhm.yotaipei.screens

import cc.huhm.yotaipei.ui.DialogFrame
import androidx.compose.foundation.horizontalScroll
import cc.huhm.yotaipei.ui.SkylineBanner
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import cc.huhm.yotaipei.AppState
import cc.huhm.yotaipei.Lang
import cc.huhm.yotaipei.t
import cc.huhm.yotaipei.ui.Field
import cc.huhm.yotaipei.ui.IconAction
import cc.huhm.yotaipei.ui.PrimaryButton
import cc.huhm.yotaipei.ui.Segmented
import cc.huhm.yotaipei.ui.TextAction
import cc.huhm.yotaipei.ui.Yo
import kotlinx.coroutines.launch

@Composable
fun AuthScreen(app: AppState, mode: String = "register", onMode: (String) -> Unit = {}, onOpen: (String) -> Unit = {}) {
    var legal by remember { mutableStateOf<Boolean?>(null) }
    val showLegal = legal
    if (showLegal != null) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconAction(Icons.AutoMirrored.Outlined.ArrowBack, t("返回", "Back"), { legal = null }, tint = Yo.colors.text)
                Text(if (showLegal) t("隱私權政策", "Privacy policy") else t("服務條款", "Terms of service"), style = Yo.type.heading)
            }
            LegalScreen(showLegal)
        }
        return
    }
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val c = Yo.colors

    fun submit() {
        error = null
        busy = true
        scope.launch {
            try {
                val r = if (mode == "register") {
                    val key = app.meta?.features?.turnstileSiteKey ?: runCatching { app.api.meta().features.turnstileSiteKey }.getOrNull()
                    app.api.register(email.trim(), username.trim(), password, cc.huhm.yotaipei.humanToken(key))
                } else app.api.login(email.trim(), password)
                app.onSignedIn(r.account, r.token)
            } catch (e: Throwable) {
                error = app.errorText(e)
            }
            busy = false
        }
    }

    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("遊台北", "YoTaipei"), style = Yo.type.display, color = c.text, modifier = Modifier.weight(1f))
                TextAction(if (app.lang == Lang.ZH) "English" else "中文", { app.session.updateLang(if (app.lang == Lang.ZH) Lang.EN else Lang.ZH) }, color = c.textSecondary)
            }
            Text(t("找店、看捷運、雨天改道、和在地人聊台北", "Find places, check the MRT, dodge the rain and talk Taipei with locals"), style = Yo.type.body, color = c.textSecondary)
            SkylineBanner(height = 88.dp)
            Spacer(Modifier.height(4.dp))
            Segmented(
                listOf("register" to t("註冊", "Sign up"), "login" to t("登入", "Sign in")),
                mode,
                { onMode(it); error = null },
                Modifier.fillMaxWidth(),
            )
            if (mode == "register") {
                Field(email, { email = it }, t("Email", "Email"), "name@example.com", keyboardType = KeyboardType.Email)
                Field(username, { username = it.filter { ch -> ch.isLetterOrDigit() || ch == '_' || ch == '.' }.take(24) }, t("使用者名稱", "Username"), t("英文、數字、底線，3–24 字", "Letters, numbers, _ — 3 to 24"))
                Field(password, { password = it }, t("密碼", "Password"), t("至少 8 個字元", "At least 8 characters"), password = true)
            } else {
                Field(email, { email = it }, t("Email 或使用者名稱", "Email or username"), "", keyboardType = KeyboardType.Email)
                Field(password, { password = it }, t("密碼", "Password"), "", password = true)
            }
            val err = error
            if (err != null) Text(err, style = Yo.type.small, color = c.bad)
            val ready = if (mode == "register") email.contains("@") && username.length >= 3 && password.length >= 8 else email.isNotBlank() && password.isNotBlank()
            PrimaryButton(if (mode == "register") t("建立帳號", "Create account") else t("登入", "Sign in"), { submit() }, Modifier.fillMaxWidth(), enabled = ready, loading = busy)
            if (mode == "register") {
                Text(t("建立帳號即表示你同意服務條款與隱私權政策。", "By creating an account you agree to the Terms and the Privacy policy."), style = Yo.type.small, color = c.textMuted)
            } else {
                TextAction(t("忘記密碼？", "Forgot password?"), { app.dialog = { ForgotDialog(app, email) } }, color = c.textSecondary)
            }
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                TextAction(t("服務條款", "Terms"), { onOpen("/terms") }, color = c.textSecondary)
                TextAction(t("隱私權", "Privacy"), { onOpen("/privacy") }, color = c.textSecondary)
                TextAction(t("客服", "Support"), { onOpen("/support") }, color = c.textSecondary)
                TextAction(t("關於", "About"), { onOpen("/about") }, color = c.textSecondary)
                TextAction(t("更新紀錄", "Changelog"), { onOpen("/changelog") }, color = c.textSecondary)
            }
        }
    }
}

@Composable
fun LegalScreen(privacy: Boolean) {
    val sections = if (privacy) privacySections() else termsSections()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(t("最後更新：2026 年 12 月 20 日（v2.2）", "Last updated: December 20, 2026 (v2.2)"), style = Yo.type.small, color = Yo.colors.textMuted)
        for ((title, body) in sections) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, style = Yo.type.heading, color = Yo.colors.text)
                Text(body, style = Yo.type.body, color = Yo.colors.textSecondary)
            }
        }
    }
}

@Composable
private fun privacySections(): List<Pair<String, String>> = listOf(
    t("我們收集的資料", "What we collect") to t(
        "註冊時的 Email、使用者名稱與密碼（密碼只以加鹽雜湊儲存，我們看不到原文）；你主動發佈的串文、回覆、圖片、打卡、收藏、店家回報與免費刊登內容；以及使用定位功能時傳送的座標。",
        "Your email, username and password at sign-up (passwords are stored only as salted hashes); the threads, replies, images, check-ins, saved places, place reports and free listings you post; and coordinates when you use location features.",
    ),
    t("定位", "Location") to t(
        "定位只在你允許後使用，用來排序附近的店家、設施與天氣。座標只隨當次查詢送出，除非你選擇打卡，否則不會保存在你的帳號中。",
        "Location is used only after you allow it, to sort nearby places, facilities and weather. Coordinates are sent with each query and are not stored on your account unless you check in.",
    ),
    t("資料用途", "How we use it") to t(
        "提供登入、顯示你的內容、產生行程與旅程卡片、防止濫用。我們不販售個人資料，也不投放第三方追蹤廣告。",
        "To sign you in, show your content, build itineraries and trip cards, and prevent abuse. We don't sell personal data or run third-party tracking ads.",
    ),
    t("第三方服務", "Third-party services") to t(
        "資料存放於 Turso 資料庫，網站與 API 由 Cloudflare 提供。天氣、交通與設施資料來自中央氣象署、交通部 TDX 與臺北市資料大平臺；AI 行程會把你選擇的條件（不含個人資料）送到 NVIDIA 模型服務。",
        "Data is stored in a Turso database and served by Cloudflare. Weather, transit and facility data come from the Central Weather Administration, MOTC TDX and Data.Taipei. AI itineraries send your chosen options (no personal data) to NVIDIA's model service.",
    ),
    t("公開內容", "Public content") to t(
        "串文、回覆、使用者名稱與顯示名稱是公開的；分享旅程卡片後，持有連結的人都能看到該段打卡地點。",
        "Threads, replies, usernames and display names are public. Once you share a trip card, anyone with the link can see those check-ins.",
    ),
    t("刪除帳號", "Deleting your account") to t(
        "在「我的 → 設定 → 刪除帳號」輸入密碼即可永久刪除帳號，以及你的串文、回覆、按讚、追蹤、打卡、收藏、行程、回報與刊登。刪除後無法復原。",
        "Go to Me → Settings → Delete account and enter your password to permanently delete your account and your threads, replies, likes, follows, check-ins, saved places, itineraries, reports and listings. This can't be undone.",
    ),
    t("通知與推播", "Notifications and push") to t(
        "開啟推播後，我們會保存瀏覽器提供的推播位址與加密金鑰（網頁版），或在 Android 上定期向伺服器查詢新通知。推播內容只包含通知文字，關閉推播或刪除帳號時會一併刪除訂閱。",
        "When you turn on push, we store the push address and encryption keys your browser provides (web), or the Android app checks our server for new notifications. Push messages only contain the notification text. Turning push off or deleting your account removes the subscription.",
    ),
    t("防機器人與寄信", "Bot protection and email") to t(
        "網頁版註冊與重設密碼時使用 Cloudflare Turnstile 確認你不是機器人（不會追蹤你瀏覽其他網站）。重設密碼與 Email 確認信透過寄信服務寄出，只用於帳號安全。",
        "On the web, sign-up and password reset use Cloudflare Turnstile to check you're human (it doesn't track you across sites). Password reset and confirmation emails are sent through an email service and used only for account security.",
    ),
    t("地圖", "Maps") to t(
        "App 內地圖使用 OpenStreetMap 圖磚，經遊台北伺服器轉送，不會把你的位置傳給第三方。",
        "In-app maps use OpenStreetMap tiles relayed by our server; your location isn't sent to third parties.",
    ),
    t("檢舉與客服", "Reports and support") to t(
        "你送出的檢舉與客服內容只有官方帳號 @yo.taipei 與管理員看得到，用來處理社群問題與回覆你。",
        "Reports and support requests are only visible to the official @yo.taipei account and admins, and are used to handle community issues and reply to you.",
    ),
    t("聯絡我們", "Contact") to t("對隱私有任何問題，請到 /support 客服中心聯絡我們。", "For privacy questions, contact us at /support."),
)

@Composable
private fun termsSections(): List<Pair<String, String>> = listOf(
    t("服務內容", "The service") to t(
        "遊台北提供台北市的店家景點資料、即時交通與天氣、生活設施查詢、社群串文與免費刊登。資料來自開放資料與使用者回報，可能有延遲或錯誤，請以現場與官方公告為準。",
        "YoTaipei offers Taipei places, live transit and weather, facility search, community threads and free listings. Data comes from open data and user reports and may be delayed or wrong — always check on site and with official notices.",
    ),
    t("帳號", "Your account") to t(
        "請使用你本人可收信的 Email 註冊並妥善保管密碼。一個人請勿建立多個帳號來灌票或洗版。",
        "Register with an email you own and keep your password safe. Don't create multiple accounts to spam or game reports.",
    ),
    t("發文規範", "Posting rules") to t(
        "禁止違法、騷擾、仇恨、色情、詐騙、賭博與未經同意公開他人個資的內容。違規內容可能被隱藏，嚴重者停權。",
        "No illegal, harassing, hateful, sexual, scam or gambling content, and no sharing other people's personal data. Violating content may be hidden and accounts suspended.",
    ),
    t("店家回報與免費刊登", "Reports and free listings") to t(
        "回報營業、排隊或付款方式時請依實際狀況。免費刊登需經審核，刊登者須對內容真實性負責，平台可拒絕或下架。",
        "Report opening, queues and payment truthfully. Free listings are reviewed; advertisers are responsible for their content and we may reject or remove it.",
    ),
    t("緊急狀況", "Emergencies") to t(
        "求助功能提供電話與資訊，無法取代 110、119 等緊急服務。遇到緊急狀況請直接撥打。",
        "The help features provide numbers and information and do not replace emergency services. Call 110 or 119 directly in an emergency.",
    ),
    t("責任限制", "Liability") to t(
        "依現況提供服務，對因資料錯誤、服務中斷或第三方內容造成的損失，在法律允許範圍內不負賠償責任。",
        "The service is provided as is. To the extent permitted by law we are not liable for losses from data errors, outages or third-party content.",
    ),
    t("條款更新", "Changes") to t("條款更新時會在此頁公告，繼續使用即表示同意更新後的條款。", "We'll post changes on this page; continuing to use the service means you accept them."),
)


@Composable
private fun ForgotDialog(app: AppState, initial: String) {
    var email by remember { mutableStateOf(initial.takeIf { it.contains("@") } ?: "") }
    var busy by remember { mutableStateOf(false) }
    DialogFrame(t("重設密碼", "Reset password"), { app.dialog = null }) {
        Text(t("輸入註冊用的 Email，我們會寄一封重設密碼的信給你（30 分鐘內有效）。", "Enter your sign-up email and we'll send a reset link (valid for 30 minutes)."), style = Yo.type.body, color = Yo.colors.textSecondary)
        Spacer(Modifier.height(12.dp))
        Field(email, { email = it }, "Email", "name@example.com", keyboardType = androidx.compose.ui.text.input.KeyboardType.Email)
        Spacer(Modifier.height(16.dp))
        PrimaryButton(t("寄送重設信", "Send reset link"), {
            busy = true
            app.act {
                try {
                    val key = app.meta?.features?.turnstileSiteKey ?: runCatching { app.api.meta().features.turnstileSiteKey }.getOrNull()
                    val r = app.api.forgotPassword(email.trim(), cc.huhm.yotaipei.humanToken(key))
                    app.dialog = null
                    app.toast(if (r.mail) app.tr("如果這個 Email 有註冊，重設信已寄出，請到信箱收信", "If that email is registered, a reset link is on its way") else app.tr("寄信服務還沒開通，請到客服中心聯絡我們", "Email isn't set up yet — please contact support"))
                } finally { busy = false }
            }
        }, Modifier.fillMaxWidth(), enabled = email.contains("@"), loading = busy)
    }
}

/** 從信中的連結打開：/reset-password?token=… */
@Composable
fun ResetPasswordScreen(app: AppState, token: String, onDone: () -> Unit) {
    val c = Yo.colors
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(t("設定新密碼", "Set a new password"), style = Yo.type.display, color = c.text)
        Field(pw, { pw = it }, t("新密碼", "New password"), t("至少 8 個字元", "At least 8 characters"), password = true)
        Field(pw2, { pw2 = it }, t("再輸入一次", "Repeat"), "", password = true)
        if (pw2.isNotEmpty() && pw != pw2) Text(t("兩次輸入的密碼不同", "Passwords don't match"), style = Yo.type.small, color = c.bad)
        PrimaryButton(t("儲存新密碼", "Save"), {
            busy = true
            app.act {
                try {
                    app.api.resetPassword(token, pw)
                    app.toast(app.tr("密碼已更新，請用新密碼登入", "Password updated. Sign in with your new password"))
                    onDone()
                } finally { busy = false }
            }
        }, Modifier.fillMaxWidth(), enabled = pw.length >= 8 && pw == pw2, loading = busy)
    }
}

/** 從信中的連結打開：/verify-email?token=… */
@Composable
fun VerifyEmailScreen(app: AppState, token: String, onDone: () -> Unit) {
    val c = Yo.colors
    var state by remember { mutableStateOf("loading") }
    androidx.compose.runtime.LaunchedEffect(token) {
        state = runCatching { app.api.verifyEmail(token) }.fold({ "ok" }, { "fail" })
        if (state == "ok") app.account?.let { app.updateAccount(it.copy(emailVerified = true)) }
    }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            when (state) {
                "ok" -> t("Email 已確認", "Email confirmed")
                "fail" -> t("連結無效或已過期", "This link is invalid or expired")
                else -> t("確認中…", "Confirming…")
            },
            style = Yo.type.display, color = c.text,
        )
        if (state != "loading") PrimaryButton(t("繼續", "Continue"), onDone, Modifier.fillMaxWidth())
    }
}
