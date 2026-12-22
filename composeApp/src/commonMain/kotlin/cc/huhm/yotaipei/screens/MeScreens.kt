package cc.huhm.yotaipei.screens

import cc.huhm.yotaipei.ui.TextAction
import cc.huhm.yotaipei.ui.NameWithBadge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.huhm.yotaipei.AppState
import cc.huhm.yotaipei.Lang
import cc.huhm.yotaipei.Route
import cc.huhm.yotaipei.appVersionName
import cc.huhm.yotaipei.clockText
import cc.huhm.yotaipei.data.Checkin
import cc.huhm.yotaipei.data.Plan
import cc.huhm.yotaipei.dateText
import cc.huhm.yotaipei.districtName
import cc.huhm.yotaipei.lang
import cc.huhm.yotaipei.nowMillis
import cc.huhm.yotaipei.openExternalUrl
import cc.huhm.yotaipei.pick
import cc.huhm.yotaipei.platformIsWeb
import cc.huhm.yotaipei.shareText
import cc.huhm.yotaipei.t
import cc.huhm.yotaipei.taipeiDayStart
import cc.huhm.yotaipei.ui.Avatar
import cc.huhm.yotaipei.ui.Chip
import cc.huhm.yotaipei.ui.ChipRow
import cc.huhm.yotaipei.ui.DialogFrame
import cc.huhm.yotaipei.ui.EmptyState
import cc.huhm.yotaipei.ui.Field
import cc.huhm.yotaipei.ui.Hairline
import cc.huhm.yotaipei.ui.ListRow
import cc.huhm.yotaipei.ui.PrimaryButton
import cc.huhm.yotaipei.ui.SecondaryButton
import cc.huhm.yotaipei.ui.SectionHeader
import cc.huhm.yotaipei.ui.Segmented
import cc.huhm.yotaipei.ui.Tag
import cc.huhm.yotaipei.ui.Yo
import cc.huhm.yotaipei.ui.YoCard

@Composable
fun MeScreen(app: AppState) {
    val acc = app.account
    val c = Yo.colors
    val s = app.stats
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                NameWithBadge(acc?.displayName ?: "", acc?.verified == true, Yo.type.display, c.text)
                Text("@${acc?.username ?: ""}", style = Yo.type.body, color = c.textSecondary)
            }
            Avatar(acc?.displayName ?: "?", 64.dp, acc?.avatarUrl)
        }
        if (!acc?.bio.isNullOrBlank()) Text(acc?.bio ?: "", style = Yo.type.body, modifier = Modifier.padding(horizontal = 16.dp))
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Stat(s.posts, t("串文", "Threads"))
            Stat(s.followers, t("粉絲", "Followers"))
            Stat(s.following, t("追蹤", "Following"))
            Stat(s.checkins, t("打卡", "Check-ins"))
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(t("編輯個人資料", "Edit profile"), { app.navigate(Route.EditProfile) }, Modifier.weight(1f))
            SecondaryButton(t("我的串文", "My threads"), { acc?.let { app.navigate(Route.Profile(it.username)) } }, Modifier.weight(1f))
        }
        Spacer(Modifier.height(16.dp))
        Hairline()
        ListRow(t("通知", "Notifications"), subtitle = if (app.unread > 0) t("${app.unread} 則未讀", "${app.unread} unread") else null, onClick = { app.navigate(Route.Notifications) })
        Hairline(Modifier.padding(start = 16.dp))
        if (acc?.isAdmin == true) {
            ListRow(t("管理後台", "Admin"), subtitle = t("檢舉、串文、會員、公告推播、客服", "Reports, threads, members, announcements, support"), onClick = { app.navigate(Route.Admin()) })
            Hairline(Modifier.padding(start = 16.dp))
        }
        ListRow(t("收藏的地點", "Saved places"), subtitle = t("${s.favorites} 個", "${s.favorites}"), onClick = { app.navigate(Route.Favorites) })
        Hairline(Modifier.padding(start = 16.dp))
        ListRow(t("移動軌跡與打卡地圖", "Trip map"), subtitle = t("產生旅程卡片分享到社群", "Make a shareable trip card"), onClick = { app.navigate(Route.TripMap) })
        Hairline(Modifier.padding(start = 16.dp))
        ListRow(t("我的 AI 行程", "My AI itineraries"), onClick = { app.navigate(Route.Itineraries) })
        Hairline(Modifier.padding(start = 16.dp))
        if (platformIsWeb()) {
            ListRow(t("免費刊登店家廣告", "List your business for free"), subtitle = t("審核通過後顯示在探索頁", "Shown on Explore after review"), onClick = { app.navigate(Route.AdSubmit) })
            Hairline(Modifier.padding(start = 16.dp))
            ListRow(t("我的刊登", "My listings"), onClick = { app.navigate(Route.MyAds) })
            Hairline(Modifier.padding(start = 16.dp))
            if (acc?.isAdmin == true) {
                ListRow(t("刊登審核", "Review listings"), onClick = { app.navigate(Route.AdAdmin) })
                Hairline(Modifier.padding(start = 16.dp))
            }
        }
        ListRow(t("設定", "Settings"), onClick = { app.navigate(Route.Settings) })
        Hairline(Modifier.padding(start = 16.dp))
        ListRow(t("隱私權政策", "Privacy policy"), onClick = { app.navigate(Route.Legal(true)) })
        Hairline(Modifier.padding(start = 16.dp))
        ListRow(t("服務條款", "Terms of service"), onClick = { app.navigate(Route.Legal(false)) })
        Hairline(Modifier.padding(start = 16.dp))
        ListRow(t("客服中心", "Support"), onClick = { app.navigate(Route.Support) })
        Hairline(Modifier.padding(start = 16.dp))
        ListRow(t("下載 App", "Get the app"), onClick = { app.navigate(Route.Download) })
        Hairline(Modifier.padding(start = 16.dp))
        ListRow(t("關於遊台北", "About YoTaipei"), onClick = { app.navigate(Route.About) })
        Hairline(Modifier.padding(start = 16.dp))
        ListRow(t("更新紀錄", "Changelog"), subtitle = "v${CHANGELOG.first().version}", onClick = { app.navigate(Route.Changelog) })
        Hairline()
    }
}

@Composable
private fun Stat(n: Int, label: String) {
    Column {
        Text("$n", style = Yo.type.title, color = Yo.colors.text)
        Text(label, style = Yo.type.small, color = Yo.colors.textMuted)
    }
}

@Composable
fun EditProfileScreen(app: AppState) {
    val c = Yo.colors
    val acc = app.account
    var name by remember { mutableStateOf(acc?.displayName ?: "") }
    var bio by remember { mutableStateOf(acc?.bio ?: "") }
    var location by remember { mutableStateOf(acc?.location ?: "") }
    var website by remember { mutableStateOf(acc?.website ?: "") }
    var avatar by remember { mutableStateOf(acc?.avatarUrl) }
    var uploading by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    // 選圖 → 裁切／縮放 → 壓縮成 512px → 上傳
    val picker = cc.huhm.yotaipei.rememberImagePicker { data ->
        if (data != null) {
            app.dialog = {
                cc.huhm.yotaipei.ui.AvatarCropper(data, onCancel = { app.dialog = null }) { rect ->
                    app.dialog = null
                    uploading = true
                    cc.huhm.yotaipei.cropImageDataUrl(data, rect.left, rect.top, rect.size, 512) { cropped ->
                        if (cropped == null) {
                            uploading = false
                            app.toast(app.tr("裁切失敗，換一張試試", "Couldn't crop this image"))
                        } else app.act {
                            try { avatar = app.api.upload(cropped).url } finally { uploading = false }
                        }
                    }
                }
            }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(name.ifBlank { acc?.username ?: "?" }, 80.dp, avatar)
            Spacer(Modifier.width(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(if (uploading) t("上傳中…", "Uploading…") else t("更換頭像", "Change photo"), { if (!uploading) picker() })
                if (avatar != null) TextAction(t("移除頭像", "Remove photo"), { avatar = null }, color = c.textSecondary)
            }
        }
        Text(t("選好照片後可以拖曳、縮放調整範圍，太大的檔案會自動壓縮。", "After picking a photo you can drag and zoom to frame it; large files are compressed automatically."), style = Yo.type.small, color = c.textMuted)
        Field(name, { name = it.take(30) }, t("顯示名稱", "Display name"))
        Text("@${acc?.username ?: ""}", style = Yo.type.small, color = c.textMuted)
        Field(bio, { bio = it.take(160) }, t("自我介紹", "Bio"), t("說說你自己，最多 160 字", "A little about you"), singleLine = false, minLines = 3)
        Field(location, { location = it.take(30) }, t("所在地", "Location"), t("例如：大安區", "e.g. Da'an"))
        Field(website, { website = it.take(200) }, t("個人網站", "Website"), "https://", keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri)
        PrimaryButton(t("儲存", "Save"), {
            busy = true
            app.act {
                try {
                    val r = app.api.updateProfile(name.trim(), bio.trim(), location.trim(), website.trim(), avatar)
                    app.updateAccount(r.account); app.stats = r.stats
                    app.toast(app.tr("已儲存", "Saved"))
                    app.back()
                } finally { busy = false }
            }
        }, Modifier.fillMaxWidth(), enabled = name.isNotBlank() && !uploading, loading = busy)
    }
}

@Composable
fun SettingsScreen(app: AppState) {
    val c = Yo.colors
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SectionHeader(t("語言", "Language"), Modifier.padding(top = 12.dp))
        Segmented(listOf("zh" to "中文", "en" to "English"), app.session.lang.code, {
            val l = if (it == "en") Lang.EN else Lang.ZH
            app.session.updateLang(l)
            app.act { app.api.updateMe(null, null, l.code) }
        }, Modifier.padding(horizontal = 16.dp).fillMaxWidth())
        SectionHeader(t("外觀", "Appearance"))
        Segmented(listOf("system" to t("跟著系統", "System"), "light" to t("淺色", "Light"), "dark" to t("深色", "Dark")), app.session.theme, { app.session.updateTheme(it) }, Modifier.padding(horizontal = 16.dp).fillMaxWidth())
        SectionHeader(t("帳號", "Account"))
        Column {
            ListRow(
                t("Email", "Email"),
                subtitle = (app.account?.email ?: "") + if (app.account?.emailVerified == true) t("（已確認）", " (confirmed)") else t("（尚未確認，點這裡重寄確認信）", " (not confirmed — tap to resend)"),
                onClick = if (app.account?.emailVerified == true) null else ({
                    app.act {
                        val r = app.api.resendVerify()
                        app.toast(
                            when {
                                r.already -> app.tr("Email 已經確認過了", "Already confirmed")
                                r.mail -> app.tr("確認信已寄出，請到信箱收信", "Confirmation email sent")
                                else -> app.tr("寄信服務還沒開通", "Email isn't set up yet")
                            },
                        )
                    }
                }),
            )
            Hairline(Modifier.padding(start = 16.dp))
            ListRow(t("變更密碼", "Change password"), onClick = { app.dialog = { PasswordDialog(app) } })
            Hairline(Modifier.padding(start = 16.dp))
            ListRow(t("位置", "Location"), subtitle = if (app.currentLocation() != null) t("已取得目前位置", "Location available") else t("尚未取得", "Not available"), onClick = { app.requestLocation { app.toast(if (it != null) app.tr("位置已更新", "Location updated") else app.tr("無法取得位置", "Location unavailable")) } })
            Hairline(Modifier.padding(start = 16.dp))
            PushSettingRow(app)
            Hairline(Modifier.padding(start = 16.dp))
            if (cc.huhm.yotaipei.backgroundLocationSupported()) {
                ListRow(
                    t("背景更新位置", "Update location in background"),
                    subtitle = (if (app.bgLocation) t("開啟", "On") else t("關閉", "Off")) + t(" · 位置只存在這支手機，不會上傳", " · stays on this phone, never uploaded"),
                    onClick = { app.updateBgLocation(!app.bgLocation) },
                )
                Hairline(Modifier.padding(start = 16.dp))
                ListRow(
                    t("檢查更新", "Check for updates"),
                    subtitle = t("目前版本 ", "Current version ") + cc.huhm.yotaipei.appVersionName(),
                    onClick = { app.checkUpdate(manual = true) { r -> app.dialog = { UpdateDialog(app, r) } } },
                )
                Hairline(Modifier.padding(start = 16.dp))
            }
            ListRow(t("登入中的裝置", "Signed-in devices"), subtitle = t("看看有誰登入，可以遠端登出", "See where you're signed in"), onClick = { app.dialog = { DevicesDialog(app) } })
            Hairline(Modifier.padding(start = 16.dp))
            if (app.session.recentPlaces.isNotEmpty() || app.session.recentSearches.isNotEmpty()) {
                ListRow(t("清除最近看過與搜尋", "Clear recent places & searches"), subtitle = t("只存在這台裝置", "Stored on this device only"), onClick = { app.session.clearRecents(); app.toast(app.tr("已清除", "Cleared")) })
                Hairline(Modifier.padding(start = 16.dp))
            }
            ListRow(t("切換帳號", "Switch account"), subtitle = t("目前：@${app.account?.username ?: ""}", "Now: @${app.account?.username ?: ""}"), onClick = { app.dialog = { AccountSwitcherDialog(app) } })
            Hairline(Modifier.padding(start = 16.dp))
            ListRow(t("登出", "Sign out"), onClick = { app.signOut() })
            Hairline(Modifier.padding(start = 16.dp))
        }
        Column(Modifier.padding(horizontal = 16.dp)) {
            SecondaryButton(t("刪除帳號", "Delete account"), { app.dialog = { DeleteAccountDialog(app) } }, Modifier.fillMaxWidth(), danger = true)
            Spacer(Modifier.height(8.dp))
            Text(t("會永久刪除你的帳號、串文、打卡、收藏與其他資料", "Permanently deletes your account, threads, check-ins, saved places and other data"), style = Yo.type.small, color = c.textMuted)
        }
        Text(t("版本 ", "Version ") + appVersionName(), style = Yo.type.label, color = c.textMuted, modifier = Modifier.padding(horizontal = 16.dp))
    }
}

/** 登入中的裝置：看到不認得的可以單獨登出，或一次登出其他全部 */
@Composable
private fun DevicesDialog(app: AppState) {
    val c = Yo.colors
    var version by remember { mutableStateOf(0) }
    val h = rememberLoad(app, "devices", version) { app.api.sessions() }
    DialogFrame(t("登入中的裝置", "Signed-in devices"), { app.dialog = null }) {
        Loaded(h) { list ->
            Column {
                Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
                    list.items.forEach { d ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(d.device, style = Yo.type.bodyStrong, color = c.text)
                                Text(
                                    if (d.current) t("這台裝置", "This device") else t("最後使用 ${dateText(d.lastSeen)} ${clockText(d.lastSeen)}", "Last active ${dateText(d.lastSeen)} ${clockText(d.lastSeen)}"),
                                    style = Yo.type.small, color = if (d.current) c.good else c.textMuted,
                                )
                            }
                            if (!d.current) TextAction(t("登出", "Sign out"), { app.act { app.api.endSession(d.id); version++ } })
                        }
                        Hairline()
                    }
                }
                if (list.items.size > 1) {
                    Spacer(Modifier.height(12.dp))
                    SecondaryButton(t("登出其他所有裝置", "Sign out everywhere else"), { app.act { app.api.endSession("others"); version++; app.toast(app.tr("其他裝置都已登出", "Other devices signed out")) } }, Modifier.fillMaxWidth(), danger = true)
                }
            }
        }
    }
}

@Composable
private fun PasswordDialog(app: AppState) {
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    DialogFrame(t("變更密碼", "Change password"), { app.dialog = null }) {
        Field(old, { old = it }, t("目前的密碼", "Current password"), password = true)
        Spacer(Modifier.height(8.dp))
        Field(new, { new = it }, t("新密碼（至少 8 個字元）", "New password (8+ characters)"), password = true)
        Spacer(Modifier.height(12.dp))
        PrimaryButton(t("變更", "Change"), {
            app.act {
                app.api.changePassword(old, new)
                app.dialog = null
                app.toast(app.tr("密碼已變更，其他裝置已登出", "Password changed; other devices signed out"))
            }
        }, Modifier.fillMaxWidth(), enabled = old.isNotEmpty() && new.length >= 8)
    }
}

@Composable
private fun DeleteAccountDialog(app: AppState) {
    var pw by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    DialogFrame(t("刪除帳號", "Delete account"), { app.dialog = null }) {
        Text(t("這會永久刪除你的帳號與所有資料，無法復原。請輸入密碼確認。", "This permanently deletes your account and all its data. It can't be undone. Enter your password to confirm."), style = Yo.type.body, color = Yo.colors.textSecondary)
        Spacer(Modifier.height(12.dp))
        Field(pw, { pw = it }, t("密碼", "Password"), password = true)
        Spacer(Modifier.height(12.dp))
        SecondaryButton(t("永久刪除", "Delete permanently"), {
            busy = true
            app.act {
                try {
                    app.api.deleteAccount(pw)
                    app.dialog = null
                    app.signOutLocal()
                    app.toast(app.tr("帳號已刪除", "Account deleted"))
                } finally { busy = false }
            }
        }, Modifier.fillMaxWidth(), enabled = pw.isNotEmpty() && !busy, danger = true)
    }
}

// ---------------- 移動軌跡與打卡地圖 ----------------
@Composable
fun TripMapScreen(app: AppState) {
    val l = lang()
    val c = Yo.colors
    var range by remember { mutableStateOf("today") }
    var version by remember { mutableStateOf(0) }
    val now = nowMillis()
    val from = when (range) {
        "today" -> taipeiDayStart(now)
        "3d" -> taipeiDayStart(now) - 2 * 86_400_000L
        "7d" -> taipeiDayStart(now) - 6 * 86_400_000L
        else -> 0L
    }
    val h = rememberLoad(app, range, version) { app.api.checkins(from, null) }
    var title by remember { mutableStateOf(app.tr("我的台北旅程", "My Taipei trip")) }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ChipRow(Modifier.padding(top = 8.dp)) {
            listOf("today" to t("今天", "Today"), "3d" to t("近 3 天", "3 days"), "7d" to t("近 7 天", "7 days"), "all" to t("全部", "All")).forEach { (id, label) ->
                Chip(label, range == id, { range = id })
            }
        }
        Loaded(h) { r ->
            val pts = r.items
            if (pts.isEmpty()) {
                EmptyState(t("這段時間還沒有打卡，到地點頁按「打卡」就會記錄", "No check-ins yet — tap Check in on a place page"))
            } else {
                YoCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    TrackCanvas(pts)
                    Spacer(Modifier.height(8.dp))
                    Text(t("${pts.size} 個地點", "${pts.size} places"), style = Yo.type.bodyStrong, color = c.text)
                }
                Column {
                    pts.forEachIndexed { i, p ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${i + 1}", style = Yo.type.bodyStrong, color = c.accent, modifier = Modifier.width(28.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.label, style = Yo.type.body, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(dateText(p.createdAt) + " " + clockText(p.createdAt), style = Yo.type.small, color = c.textMuted)
                            }
                            Text(t("移除", "Remove"), style = Yo.type.small, color = c.textMuted, modifier = Modifier.tap { app.act { app.api.deleteCheckin(p.id); version++ } }.padding(8.dp))
                        }
                        Hairline(Modifier.padding(start = 44.dp))
                    }
                }
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(title, { title = it.take(30) }, t("旅程名稱", "Trip title"))
                    PrimaryButton(t("產生旅程卡片並分享", "Make & share trip card"), {
                        busy = true
                        app.act {
                            try {
                                val first = pts.minOf { it.createdAt }
                                val last = pts.maxOf { it.createdAt }
                                val trip = app.api.createTrip(title.trim().ifEmpty { app.tr("我的台北旅程", "My Taipei trip") }, first, last + 1)
                                app.share("${trip.title}\n${trip.shareUrl}")
                                openExternalUrl(trip.cardUrl)
                            } finally { busy = false }
                        }
                    }, Modifier.fillMaxWidth(), loading = busy)
                    Text(t("卡片是 1080×1350 的圖片，可直接存到相簿或貼到社群", "The card is a 1080×1350 image you can save or post"), style = Yo.type.small, color = c.textMuted)
                }
            }
        }
        val trips = rememberLoad(app, "trips", version) { app.api.trips() }
        trips.data?.items?.takeIf { it.isNotEmpty() }?.let { list ->
            SectionHeader(t("分享過的旅程", "Shared trips"))
            Column {
                list.forEach { tr ->
                    ListRow(tr.title, subtitle = dateText(tr.from), onClick = { openExternalUrl(tr.cardUrl) }, trailing = {
                        SecondaryButton(t("分享", "Share"), { app.share("${tr.title}\n${tr.shareUrl}") })
                    })
                    Hairline(Modifier.padding(start = 16.dp))
                }
            }
        }
    }
}

@Composable
fun TrackCanvas(pts: List<Checkin>) {
    val c = Yo.colors
    val geo = pts.filter { it.lat != null && it.lng != null }
    if (geo.isEmpty()) return
    val minLat = geo.minOf { it.lat!! }; val maxLat = geo.maxOf { it.lat!! }
    val minLng = geo.minOf { it.lng!! }; val maxLng = geo.maxOf { it.lng!! }
    val accent = c.accent
    val dot = c.text
    val base = c.surfaceAlt
    Canvas(Modifier.fillMaxWidth().aspectRatio(1.2f)) {
        drawRoundRect(base, cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()))
        val pad = 28.dp.toPx()
        val spanLat = (maxLat - minLat).coerceAtLeast(0.004)
        val spanLng = (maxLng - minLng).coerceAtLeast(0.004)
        val scale = minOf((size.width - pad * 2) / (spanLng * 0.906), (size.height - pad * 2) / spanLat)
        val cx = size.width / 2; val cy = size.height / 2
        val midLat = (minLat + maxLat) / 2; val midLng = (minLng + maxLng) / 2
        fun pos(p: Checkin) = Offset((cx + (p.lng!! - midLng) * 0.906 * scale).toFloat(), (cy - (p.lat!! - midLat) * scale).toFloat())
        val path = Path()
        geo.forEachIndexed { i, p -> val o = pos(p); if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
        drawPath(path, accent, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f, 14f))))
        geo.forEachIndexed { i, p ->
            val o = pos(p)
            drawCircle(base, 9.dp.toPx(), o)
            drawCircle(if (i == geo.lastIndex) accent else dot, 6.dp.toPx(), o)
        }
    }
}

private fun Modifier.tap(onClick: () -> Unit): Modifier = this.clickable(onClick = onClick)

@Composable
fun TripPublicScreen(app: AppState, id: String) {
    val h = rememberLoad(app, id) { app.api.trip(id) }
    val c = Yo.colors
    Loaded(h) { trip ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(trip.title, style = Yo.type.display, color = c.text)
            Text("${trip.author} · ${dateText(trip.from)}", style = Yo.type.small, color = c.textMuted)
            YoCard(Modifier.fillMaxWidth()) { TrackCanvas(trip.points.mapIndexed { i, p -> Checkin("$i", null, p.label, p.lat, p.lng, p.at) }) }
            trip.points.forEachIndexed { i, p -> Text("${i + 1}. ${p.label}", style = Yo.type.body, color = c.text) }
            PrimaryButton(t("註冊遊台北，記錄你的旅程", "Join YoTaipei to map your own trip"), { openExternalUrl(app.session.apiBase) }, Modifier.fillMaxWidth())
        }
    }
}

// ---------------- AI 行程 ----------------
private val INTERESTS = listOf(
    "heritage" to ("老台北" to "Old Taipei"), "nightmarket" to ("夜市" to "Night markets"), "trail" to ("步道" to "Trails"),
    "food" to ("美食" to "Food"), "art" to ("藝文" to "Art"), "shopping" to ("購物" to "Shopping"), "view" to ("夜景" to "Views"), "rainy" to ("雨天備案" to "Rainy-day plan"),
)

@Composable
fun PlannerScreen(app: AppState) {
    val l = lang()
    val c = Yo.colors
    var days by remember { mutableStateOf(1) }
    var companion by remember { mutableStateOf("solo") }
    var interests by remember { mutableStateOf(setOf("food", "heritage")) }
    var plan by remember { mutableStateOf<Plan?>(null) }
    var busy by remember { mutableStateOf(false) }
    var accessible by remember { mutableStateOf(false) }
    var startDay by remember { mutableStateOf("tomorrow") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(t("天數", "Days"), style = Yo.type.label, color = c.textSecondary, modifier = Modifier.padding(start = 16.dp, top = 12.dp))
        Segmented((1..5).map { "$it" to t("$it 天", "$it d") }, "$days", { days = it.toInt() }, Modifier.padding(horizontal = 16.dp).fillMaxWidth())
        Text(t("和誰去", "With"), style = Yo.type.label, color = c.textSecondary, modifier = Modifier.padding(start = 16.dp))
        Segmented(listOf("solo" to t("自己", "Solo"), "couple" to t("情侶", "Couple"), "family" to t("家庭", "Family"), "friends" to t("朋友", "Friends"), "senior" to t("長輩", "Seniors")), companion, { companion = it }, Modifier.padding(horizontal = 16.dp).fillMaxWidth())
        Text(t("想玩什麼", "Interests"), style = Yo.type.label, color = c.textSecondary, modifier = Modifier.padding(start = 16.dp))
        ChipRow { INTERESTS.forEach { (id, n) -> Chip(l.pick(n.first, n.second), id in interests, { interests = if (id in interests) interests - id else interests + id }) } }
        Text(t("哪天出發、其他需求", "When & needs"), style = Yo.type.label, color = c.textSecondary, modifier = Modifier.padding(start = 16.dp))
        ChipRow {
            Chip(t("今天", "Today"), startDay == "today", { startDay = "today" })
            Chip(t("明天", "Tomorrow"), startDay == "tomorrow", { startDay = "tomorrow" })
            Chip(t("輪椅／無障礙", "Wheelchair / step-free"), accessible, { accessible = !accessible })
        }
        PrimaryButton(t("產生行程", "Generate"), {
            busy = true
            val day = dateText(nowMillis() + if (startDay == "tomorrow") 86_400_000L else 0L).replace('/', '-')
            app.act { try { plan = app.api.generatePlan(days, companion, interests.toList(), accessible, day) } finally { busy = false } }
        }, Modifier.padding(horizontal = 16.dp).fillMaxWidth(), loading = busy)
        val p = plan
        if (p != null) {
            Text(l.pick(p.summaryZh, p.summaryEn), style = Yo.type.body, color = c.textSecondary, modifier = Modifier.padding(horizontal = 16.dp))
            p.days.forEach { d ->
                SectionHeader(t("第 ${d.day} 天", "Day ${d.day}") + " · " + l.pick(d.titleZh, d.titleEn))
                d.walkMeters?.let { wm ->
                    Text(
                        t("今天步行約 ${if (wm >= 1000) "${wm / 100 / 10.0} 公里" else "$wm 公尺"}（上限 ${(d.walkLimit ?: 0) / 1000.0} 公里，超過的路段改搭車）", "About ${wm} m of walking today"),
                        style = Yo.type.label, color = c.textMuted, modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                PlanDayMap(app, d)
                Column {
                    d.items.forEach { it0 ->
                        if (it0.travelMode != null) {
                            Text(
                                (if (it0.travelMode == "walk") t("↓ 步行約 ${it0.travelMin} 分", "↓ Walk ~${it0.travelMin} min") + (it0.travelMeters?.let { t("（$it 公尺）", " ($it m)") } ?: "")
                                else t("↓ 搭捷運／公車約 ${it0.travelMin} 分", "↓ MRT/bus ~${it0.travelMin} min")),
                                style = Yo.type.label, color = c.textMuted, modifier = Modifier.padding(start = 72.dp, top = 2.dp),
                            )
                        }
                        Row(Modifier.fillMaxWidth().then(if (it0.spotId != null) Modifier.tap { app.navigate(Route.PlaceDetail(it0.spotId)) } else Modifier).padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Text(it0.time, style = Yo.type.bodyStrong, color = c.text, modifier = Modifier.width(56.dp))
                            Column(Modifier.weight(1f)) {
                                Text(l.pick(it0.nameZh, it0.nameEn), style = Yo.type.body, color = c.text)
                                Text(listOf(districtName(it0.districtId, l), l.pick(it0.noteZh, it0.noteEn)).filter { it.isNotBlank() }.joinToString(" · "), style = Yo.type.small, color = c.textMuted)
                                it0.warnZh?.let { Text(l.pick(it, it0.warnEn), style = Yo.type.small, color = c.warn) }
                                if (it0.hoursUnknown) Text(t("營業時間未知，出發前請確認", "Opening hours unknown"), style = Yo.type.label, color = c.textMuted)
                            }
                            if (it0.indoor) Tag(t("室內", "Indoor"))
                        }
                    }
                }
            }
            Text(if (p.source == "nvidia") t("由 NVIDIA Nemotron 規劃", "Planned with NVIDIA Nemotron") else t("依規則規劃", "Rule-based plan"), style = Yo.type.label, color = c.textMuted, modifier = Modifier.padding(horizontal = 16.dp))
            Text(
                l.pick(p.disclaimerZh.ifBlank { "時間與交通是估算的，出發前請再確認營業時間、公休日與即時交通。" }, p.disclaimerEn.ifBlank { "Times are estimates — check hours and live transit before you go." }),
                style = Yo.type.label, color = c.warn, modifier = Modifier.padding(horizontal = 16.dp),
            )
            SecondaryButton(t("儲存行程", "Save itinerary"), {
                app.act {
                    app.api.saveItinerary(l.pick("${days} 天台北行程", "${days}-day Taipei plan"), companion, interests.toList(), p)
                    app.toast(app.tr("已儲存", "Saved"))
                }
            }, Modifier.padding(horizontal = 16.dp).fillMaxWidth())
        }
    }
}

/** 當天的路線畫在地圖上，照順序連起來 */
@Composable
private fun PlanDayMap(app: AppState, d: cc.huhm.yotaipei.data.PlanDay) {
    val l = lang()
    val stops = d.items.filter { it.lat != null && it.lng != null }
    if (stops.size < 2) return
    val pts = stops.map { it.lat!! to it.lng!! }
    val lat = (pts.minOf { it.first } + pts.maxOf { it.first }) / 2
    val lng = (pts.minOf { it.second } + pts.maxOf { it.second }) / 2
    cc.huhm.yotaipei.ui.PixelMap(
        app.api, lat, lng,
        stops.mapIndexed { i, x -> cc.huhm.yotaipei.ui.MapMarker("$i-${x.spotId}", x.lat!!, x.lng!!, "${i + 1}. ${l.pick(x.nameZh, x.nameEn)}", sub = x.time, onClick = x.spotId?.let { id -> { app.navigate(Route.PlaceDetail(id)) } }) },
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().height(220.dp),
        zoom = zoomFor(maxOf(pts.maxOf { it.first } - pts.minOf { it.first }, pts.maxOf { it.second } - pts.minOf { it.second })), track = pts,
    )
}

@Composable
private fun ItineraryDialog(app: AppState, it0: cc.huhm.yotaipei.data.SavedItinerary) {
    val l = lang()
    val c = Yo.colors
    DialogFrame(it0.title, { app.dialog = null }) {
        Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
            it0.plan.days.forEach { d ->
                Text(t("第 ${d.day} 天", "Day ${d.day}"), style = Yo.type.bodyStrong)
                PlanDayMap(app, d)
                d.items.forEach { x ->
                    Text(
                        "${x.time}  ${l.pick(x.nameZh, x.nameEn)}", style = Yo.type.body, color = if (x.spotId != null) c.accent else c.textSecondary,
                        modifier = Modifier.fillMaxWidth().then(if (x.spotId != null) Modifier.tap { app.dialog = null; app.navigate(Route.PlaceDetail(x.spotId)) } else Modifier).padding(vertical = 4.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        SecondaryButton(t("分享行程", "Share"), {
            app.share(it0.title + "\n" + it0.plan.days.joinToString("\n") { d -> app.tr("第 ${d.day} 天", "Day ${d.day}") + "\n" + d.items.joinToString("\n") { x -> "${x.time} ${l.pick(x.nameZh, x.nameEn)}" } })
        }, Modifier.fillMaxWidth())
    }
}

@Composable
fun ItinerariesScreen(app: AppState) {
    var version by remember { mutableStateOf(0) }
    val h = rememberLoad(app, "its", version) { app.api.itineraries() }
    val l = lang()
    Loaded(h) { list ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            if (list.items.isEmpty()) EmptyState(t("還沒有儲存的行程", "No saved itineraries"))
            list.items.forEach { it0 ->
                ListRow(it0.title, subtitle = dateText(it0.updatedAt), onClick = { app.dialog = { ItineraryDialog(app, it0) } }, trailing = {
                    SecondaryButton(t("刪除", "Delete"), {
                        app.dialog = {
                            DialogFrame(t("刪除「${it0.title}」？", "Delete ${it0.title}?"), { app.dialog = null }) {
                                Text(t("刪除後無法復原。", "This can't be undone."), style = Yo.type.body, color = Yo.colors.textSecondary)
                                Spacer(Modifier.height(16.dp))
                                PrimaryButton(t("刪除", "Delete"), { app.dialog = null; app.act { app.api.deleteItinerary(it0.id); version++ } }, Modifier.fillMaxWidth())
                            }
                        }
                    })
                })
                Hairline(Modifier.padding(start = 16.dp))
            }
        }
    }
}

// ---------------- 免費刊登（只在網頁版） ----------------
private val AD_CATEGORIES = listOf("food" to ("美食" to "Food"), "stay" to ("住宿" to "Stay"), "shop" to ("購物" to "Shopping"), "experience" to ("體驗" to "Experience"), "event" to ("活動" to "Event"), "service" to ("服務" to "Service"))

@Composable
fun AdSubmitScreen(app: AppState) {
    val l = lang()
    val c = Yo.colors
    var merchant by remember { mutableStateOf("") }
    var district by remember { mutableStateOf(app.nearestDistrict() ?: "zhongzheng") }
    var category by remember { mutableStateOf("food") }
    var headline by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var offer by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var email by remember { mutableStateOf(app.account?.email ?: "") }
    var days by remember { mutableStateOf(14) }
    var busy by remember { mutableStateOf(false) }
    if (!platformIsWeb()) {
        EmptyState(t("請到遊台北網站刊登", "Please list your business on the YoTaipei website"))
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(t("審核通過後會在探索頁的地點列表中顯示，標示為「贊助」，完全免費。", "After review your listing appears on Explore marked Sponsored. It's free."), style = Yo.type.body, color = c.textSecondary)
        Field(merchant, { merchant = it.take(40) }, t("店家名稱", "Business name"))
        Text(t("行政區", "District"), style = Yo.type.label, color = c.textSecondary)
        ChipRow(Modifier.padding(horizontal = 0.dp)) { cc.huhm.yotaipei.DISTRICTS.forEach { (id, _) -> Chip(districtName(id, l), district == id, { district = id }) } }
        Text(t("類別", "Category"), style = Yo.type.label, color = c.textSecondary)
        ChipRow { AD_CATEGORIES.forEach { (id, n) -> Chip(l.pick(n.first, n.second), category == id, { category = id }) } }
        Field(headline, { headline = it.take(40) }, t("標題（4–40 字）", "Headline (4–40 chars)"))
        Field(description, { description = it.take(300) }, t("內容（10–300 字）", "Description (10–300 chars)"), singleLine = false, minLines = 3)
        Field(offer, { offer = it.take(60) }, t("優惠（可不填）", "Offer (optional)"))
        Field(address, { address = it.take(120) }, t("地址（可不填）", "Address (optional)"))
        Field(link, { link = it.take(500) }, t("網站連結（可不填）", "Website (optional)"), "https://", keyboardType = KeyboardType.Uri)
        Field(phone, { phone = it.take(20) }, t("電話（可不填）", "Phone (optional)"), keyboardType = KeyboardType.Phone)
        Field(email, { email = it.take(200) }, t("聯絡 Email", "Contact email"), keyboardType = KeyboardType.Email)
        Text(t("刊登天數", "Duration"), style = Yo.type.label, color = c.textSecondary)
        Segmented(listOf("7" to t("7 天", "7 days"), "14" to t("14 天", "14 days"), "30" to t("30 天", "30 days")), "$days", { days = it.toInt() }, Modifier.fillMaxWidth())
        PrimaryButton(t("送出審核", "Submit for review"), {
            busy = true
            app.act {
                try {
                    app.api.submitAd(mapOf(
                        "merchantName" to merchant.trim(), "districtId" to district, "category" to category, "headline" to headline.trim(),
                        "description" to description.trim(), "offerText" to offer.trim().ifEmpty { null }, "linkUrl" to link.trim().ifEmpty { null },
                        "phone" to phone.trim().ifEmpty { null }, "address" to address.trim().ifEmpty { null }, "contactEmail" to email.trim(), "planDays" to days,
                    ))
                    app.toast(app.tr("已送出，審核通過後就會上線", "Submitted — it goes live after review"))
                    app.back()
                    app.navigate(Route.MyAds)
                } finally { busy = false }
            }
        }, Modifier.fillMaxWidth(), enabled = merchant.length >= 2 && headline.length >= 4 && description.length >= 10 && email.contains("@"), loading = busy)
    }
}

@Composable
fun MyAdsScreen(app: AppState) {
    var version by remember { mutableStateOf(0) }
    val h = rememberLoad(app, "myads", version) { app.api.myAds() }
    val c = Yo.colors
    Loaded(h) { list ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            if (list.items.isEmpty()) EmptyState(t("還沒有刊登", "No listings yet"))
            list.items.forEach { ad ->
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(ad.headline, style = Yo.type.bodyStrong, color = c.text, modifier = Modifier.weight(1f))
                        Tag(adStatus(ad.status))
                    }
                    Text(ad.merchantName, style = Yo.type.small, color = c.textSecondary)
                    Text(t("曝光 ${ad.impressions} · 點擊 ${ad.clicks}", "${ad.impressions} views · ${ad.clicks} clicks"), style = Yo.type.small, color = c.textMuted)
                    ad.reviewNote?.let { Text(it, style = Yo.type.small, color = c.warn) }
                    if (ad.status == "pending" || ad.status == "approved") {
                        Spacer(Modifier.height(8.dp))
                        SecondaryButton(t("下架", "Withdraw"), { app.act { app.api.withdrawAd(ad.id); version++ } })
                    }
                }
                Hairline()
            }
        }
    }
}

@Composable
private fun adStatus(s: String): String = when (s) {
    "pending" -> t("審核中", "In review")
    "approved" -> t("上線中", "Live")
    "rejected" -> t("未通過", "Rejected")
    "withdrawn" -> t("已下架", "Withdrawn")
    else -> s
}

@Composable
fun AdAdminScreen(app: AppState) {
    var status by remember { mutableStateOf("pending") }
    var version by remember { mutableStateOf(0) }
    val h = rememberLoad(app, status, version) { app.api.adminAds(status) }
    val c = Yo.colors
    Column(Modifier.fillMaxSize()) {
        Segmented(listOf("pending" to t("待審", "Pending"), "approved" to t("上線", "Live"), "rejected" to t("退回", "Rejected")), status, { status = it }, Modifier.padding(16.dp).fillMaxWidth())
        Loaded(h) { list ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                if (list.items.isEmpty()) EmptyState(t("沒有資料", "Nothing here"))
                list.items.forEach { ad ->
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${ad.merchantName} · ${ad.headline}", style = Yo.type.bodyStrong, color = c.text)
                        Text(ad.description, style = Yo.type.small, color = c.textSecondary)
                        Text(listOfNotNull(ad.contactEmail, ad.phone, ad.linkUrl, ad.address).joinToString(" · "), style = Yo.type.label, color = c.textMuted)
                        if (status == "pending") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PrimaryButton(t("核准", "Approve"), { app.act { app.api.reviewAd(ad.id, true, null); version++ } })
                                SecondaryButton(t("退回", "Reject"), { app.act { app.api.reviewAd(ad.id, false, null); version++ } }, danger = true)
                            }
                        }
                    }
                    Hairline()
                }
            }
        }
    }
}


/** 切換帳號：本機記住的帳號一鍵切換，或新增另一個帳號 */
@Composable
fun AccountSwitcherDialog(app: AppState) {
    val c = Yo.colors
    val current = app.account?.id
    cc.huhm.yotaipei.ui.DialogFrame(t("切換帳號", "Switch account"), onDismiss = { app.dialog = null }) {
        app.session.savedAccounts.forEach { a ->
            Row(
                Modifier.fillMaxWidth().clickable(enabled = a.id != current) { app.switchAccount(a) }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                cc.huhm.yotaipei.ui.Avatar(a.displayName, 36.dp, a.avatarUrl)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(a.displayName, style = Yo.type.bodyStrong, color = c.text)
                    Text("@" + a.username, style = Yo.type.small, color = c.textMuted)
                }
                if (a.id == current) Text(t("使用中", "Current"), style = Yo.type.label, color = c.good)
                else Text(t("移除", "Remove"), style = Yo.type.label, color = c.textMuted, modifier = Modifier.clickable { app.session.forgetAccount(a.id) }.padding(6.dp))
            }
            cc.huhm.yotaipei.ui.Hairline()
        }
        Spacer(Modifier.height(12.dp))
        cc.huhm.yotaipei.ui.SecondaryButton(t("新增其他帳號", "Add another account"), { app.addAccount() }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(4.dp))
        Text(t("帳號只記在這台裝置上，登出的帳號會從清單移除。", "Accounts are remembered on this device only."), style = Yo.type.label, color = c.textMuted)
    }
}
