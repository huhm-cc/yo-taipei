package cc.huhm.yotaipei.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.unit.dp
import cc.huhm.yotaipei.AppState
import cc.huhm.yotaipei.Route
import cc.huhm.yotaipei.data.AdminThread
import cc.huhm.yotaipei.data.AdminUser
import cc.huhm.yotaipei.data.SupportTicket
import cc.huhm.yotaipei.dateText
import cc.huhm.yotaipei.lang
import cc.huhm.yotaipei.relativeTime
import cc.huhm.yotaipei.t
import cc.huhm.yotaipei.ui.Chip
import cc.huhm.yotaipei.ui.ChipRow
import cc.huhm.yotaipei.ui.DialogFrame
import cc.huhm.yotaipei.ui.EmptyState
import cc.huhm.yotaipei.ui.ErrorState
import cc.huhm.yotaipei.ui.Field
import cc.huhm.yotaipei.ui.Loading
import cc.huhm.yotaipei.ui.NameWithBadge
import cc.huhm.yotaipei.ui.PrimaryButton
import cc.huhm.yotaipei.ui.SecondaryButton
import cc.huhm.yotaipei.ui.SectionHeader
import cc.huhm.yotaipei.ui.Tag
import cc.huhm.yotaipei.ui.TextAction
import cc.huhm.yotaipei.ui.Yo
import cc.huhm.yotaipei.ui.YoCard
import kotlinx.coroutines.delay

private val SECTIONS = listOf("overview", "reports", "threads", "users", "broadcast", "support", "add", "edits", "quality", "audit")

@Composable
fun AdminScreen(app: AppState, section: String) {
    if (app.account?.isAdmin != true) {
        EmptyState(t("需要管理員權限", "Admins only"))
        return
    }
    val current = section.takeIf { it in SECTIONS } ?: "overview"
    val go: (String) -> Unit = { s ->
        if (app.stack.isNotEmpty()) app.stack[app.stack.lastIndex] = Route.Admin(s) else app.navigate(Route.Admin(s))
    }
    Column(Modifier.fillMaxSize()) {
        ChipRow(Modifier.padding(vertical = 8.dp)) {
            listOf(
                "overview" to t("總覽", "Overview"), "reports" to t("檢舉", "Reports"), "threads" to t("串文", "Threads"),
                "users" to t("會員", "Members"), "broadcast" to t("公告推播", "Announce"), "support" to t("客服", "Support"), "add" to t("新增地點", "Add place"), "edits" to t("建議修改", "Edits"), "quality" to t("資料品質", "Data quality"), "audit" to t("管理紀錄", "Audit log"),
            ).forEach { (id, label) -> Chip(label, current == id, { go(id) }) }
        }
        when (current) {
            "reports" -> AdminThreads(app, "reported")
            "threads" -> AdminThreads(app, "recent")
            "users" -> AdminUsers(app)
            "broadcast" -> AdminBroadcast(app)
            "support" -> AdminSupport(app)
            "audit" -> AdminAudit(app)
            "add" -> AdminAddPlace(app)
            "edits" -> AdminEdits(app)
            "quality" -> AdminQuality(app)
            else -> AdminOverviewPane(app, go)
        }
    }
}

@Composable
private fun AdminOverviewPane(app: AppState, go: (String) -> Unit) {
    val c = Yo.colors
    val h = rememberLoad(app, "admin-overview") { app.api.adminOverview() }
    Loaded(h) { o ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard(t("待處理檢舉", "Open reports"), o.openReports, Modifier.weight(1f), highlight = o.openReports > 0) { go("reports") }
                StatCard(t("待回覆客服", "Open tickets"), o.openTickets, Modifier.weight(1f), highlight = o.openTickets > 0) { go("support") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard(t("待審刊登", "Pending listings"), o.pendingAds, Modifier.weight(1f), highlight = o.pendingAds > 0) { app.navigate(Route.AdAdmin) }
                StatCard(t("建議修改", "Suggested edits"), o.pendingEdits, Modifier.weight(1f), highlight = o.pendingEdits > 0) { go("edits") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard(t("會員", "Members"), o.accounts, Modifier.weight(1f), sub = t("今天 +${o.newAccounts}", "+${o.newAccounts} today")) { go("users") }
                StatCard(t("串文", "Threads"), o.threads, Modifier.weight(1f), sub = t("今天 +${o.newThreads}", "+${o.newThreads} today")) { go("threads") }
            }
            Text(t("已隱藏 ${o.hidden} 則 · 停權 ${o.banned} 人 · 推播裝置 ${o.pushSubs} 台", "${o.hidden} hidden · ${o.banned} suspended · ${o.pushSubs} push devices"), style = Yo.type.small, color = c.textMuted)
        }
    }
}

/** 會員建議的修改：對照新舊內容，核准後馬上生效，每週匯入也不會蓋掉 */
@Composable
private fun AdminEdits(app: AppState) {
    val c = Yo.colors
    val l = lang()
    var version by remember { mutableStateOf(0) }
    val h = rememberLoad(app, "edits", version) { app.api.adminEdits() }
    val names = mapOf("name" to t("店名", "Name"), "address" to t("地址", "Address"), "hours" to t("營業時間", "Hours"), "phone" to t("電話", "Phone"), "website" to t("網站", "Website"))
    Loaded(h) { r ->
        if (r.items.isEmpty()) EmptyState(t("沒有待確認的修改", "No pending edits"))
        else LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(r.items, key = { it.id }) { e ->
                YoCard(Modifier.fillMaxWidth(), onClick = { app.navigate(Route.PlaceDetail(e.placeId)) }) {
                    Text(e.placeName, style = Yo.type.bodyStrong, color = c.text)
                    Text("${names[e.field] ?: e.field} · @${e.username} · ${relativeTime(e.createdAt, l)}", style = Yo.type.small, color = c.textMuted)
                    Spacer(Modifier.height(8.dp))
                    Text(t("原本：", "Was: ") + (e.oldValue ?: t("（空白）", "(empty)")), style = Yo.type.small, color = c.textSecondary)
                    Text(t("改成：", "New: ") + e.value, style = Yo.type.body, color = c.text)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryButton(t("採用", "Accept"), { app.act { app.api.adminReviewEdit(e.id, true); version++ } }, Modifier.weight(1f))
                        SecondaryButton(t("不採用", "Reject"), { app.act { app.api.adminReviewEdit(e.id, false); version++ } }, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: Int, modifier: Modifier, highlight: Boolean = false, sub: String? = null, onClick: () -> Unit) {
    val c = Yo.colors
    YoCard(modifier, onClick = onClick) {
        Text(label, style = Yo.type.small, color = c.textSecondary)
        Text("$value", style = Yo.type.number, color = if (highlight) c.accent else c.text)
        if (sub != null) Text(sub, style = Yo.type.label, color = c.textMuted)
    }
}

@Composable
private fun AdminThreads(app: AppState, initial: String) {
    var filter by remember(initial) { mutableStateOf(initial) }
    var q by remember { mutableStateOf("") }
    var debounced by remember { mutableStateOf("") }
    var version by remember { mutableStateOf(0) }
    LaunchedEffect(q) { delay(350); debounced = q.trim() }
    val h = rememberLoad(app, filter, debounced, version) { app.api.adminThreads(filter, debounced.ifEmpty { null }) }
    Column(Modifier.fillMaxSize()) {
        if (initial != "reported") {
            ChipRow {
                listOf("recent" to t("最新", "Latest"), "reported" to t("被檢舉", "Reported"), "hidden" to t("已隱藏", "Hidden"))
                    .forEach { (id, label) -> Chip(label, filter == id, { filter = id }) }
            }
            Field(q, { q = it }, null, t("搜尋內容或使用者", "Search text or user"), Modifier.padding(16.dp), leading = Icons.Outlined.Search)
        }
        val items = h.data?.items
        when {
            items == null && h.error != null -> ErrorState(h.error ?: "", onRetry = { h.reload() })
            items == null -> Loading()
            items.isEmpty() -> EmptyState(if (filter == "reported") t("沒有待處理的檢舉", "No open reports") else t("沒有串文", "No threads"))
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(items, key = { it.id }) { th -> AdminThreadCard(app, th, reported = filter == "reported") { version++ } }
            }
        }
    }
}

@Composable
private fun AdminThreadCard(app: AppState, th: AdminThread, reported: Boolean, onDone: () -> Unit) {
    val c = Yo.colors
    val l = lang()
    YoCard(Modifier.fillMaxWidth(), onClick = { app.navigate(Route.ThreadDetail(th.id)) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NameWithBadge(th.author.displayName, th.author.verified, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(6.dp))
            Text("@${th.author.username} · ${relativeTime(th.createdAt, l)}", style = Yo.type.small, color = c.textMuted, maxLines = 1)
        }
        Spacer(Modifier.height(6.dp))
        Text(th.content.ifBlank { t("（只有圖片）", "(image only)") }, style = Yo.type.body, color = if (th.hidden) c.textMuted else c.text, maxLines = 6)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (th.hidden) Tag(t("已隱藏", "Hidden"), tone = c.textMuted)
            if (th.author.banned) Tag(t("作者停權", "Author suspended"), tone = c.bad)
            if (th.openReports > 0) Tag(t("檢舉 ${th.openReports}", "${th.openReports} reports"), tone = c.bad)
            th.reasons.forEach { Tag(reasonText(it)) }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (th.hidden) {
                SecondaryButton(t("取消隱藏", "Unhide"), { app.act { app.api.adminModerate(th.id, "unhide"); onDone() } }, Modifier.weight(1f))
            } else {
                PrimaryButton(t("隱藏", "Hide"), { app.act { app.api.adminModerate(th.id, "hide"); app.toast(app.tr("已隱藏並通知作者", "Hidden; author notified")); onDone() } }, Modifier.weight(1f))
            }
            if (reported) SecondaryButton(t("不處理", "Dismiss"), { app.act { app.api.adminModerate(th.id, "dismiss"); onDone() } }, Modifier.weight(1f))
            SecondaryButton(t("刪除", "Delete"), {
                app.dialog = {
                    DialogFrame(t("刪除這則串文？", "Delete this thread?"), { app.dialog = null }) {
                        Text(t("刪除後無法復原。", "This can't be undone."), style = Yo.type.body, color = c.textSecondary)
                        Spacer(Modifier.height(16.dp))
                        PrimaryButton(t("刪除", "Delete"), { app.dialog = null; app.act { app.api.deleteThread(th.id); onDone() } }, Modifier.fillMaxWidth())
                    }
                }
            }, Modifier.weight(1f), danger = true)
        }
    }
}

@Composable
private fun reasonText(r: String) = when (r) {
    "spam" -> t("垃圾訊息", "Spam")
    "harassment" -> t("騷擾", "Harassment")
    "false" -> t("不實", "False info")
    "illegal" -> t("違法", "Illegal")
    else -> t("其他", "Other")
}

@Composable
private fun AdminUsers(app: AppState) {
    var filter by remember { mutableStateOf("all") }
    var q by remember { mutableStateOf("") }
    var debounced by remember { mutableStateOf("") }
    var version by remember { mutableStateOf(0) }
    LaunchedEffect(q) { delay(350); debounced = q.trim() }
    val h = rememberLoad(app, filter, debounced, version) { app.api.adminUsers(debounced.ifEmpty { null }, filter) }
    Column(Modifier.fillMaxSize()) {
        ChipRow {
            listOf("all" to t("全部", "All"), "verified" to t("藍勾勾", "Verified"), "admin" to t("管理員", "Admins"), "banned" to t("停權", "Suspended"))
                .forEach { (id, label) -> Chip(label, filter == id, { filter = id }) }
        }
        Field(q, { q = it }, null, t("搜尋名稱或 Email", "Search name or email"), Modifier.padding(16.dp), leading = Icons.Outlined.Search)
        val items = h.data?.items
        when {
            items == null && h.error != null -> ErrorState(h.error ?: "", onRetry = { h.reload() })
            items == null -> Loading()
            items.isEmpty() -> EmptyState(t("沒有符合的會員", "No members found"))
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(items, key = { it.id }) { u -> AdminUserCard(app, u) { version++ } }
            }
        }
    }
}

@Composable
private fun AdminUserCard(app: AppState, u: AdminUser, onDone: () -> Unit) {
    val c = Yo.colors
    val iAmOfficial = app.account?.username.equals(OFFICIAL_USERNAME, ignoreCase = true)
    YoCard(Modifier.fillMaxWidth(), onClick = { app.navigate(Route.Profile(u.username)) }) {
        NameWithBadge(u.displayName, u.verified)
        Text("@${u.username} · ${u.email}", style = Yo.type.small, color = c.textMuted, maxLines = 1)
        Text(t("${u.posts} 則串文 · ${dateText(u.createdAt)} 加入", "${u.posts} threads · joined ${dateText(u.createdAt)}"), style = Yo.type.small, color = c.textMuted)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (u.official) Tag(t("官方", "Official"), tone = c.accent)
            if (u.isAdmin) Tag(t("管理員", "Admin"), tone = c.accent)
            if (u.banned) Tag(t("停權中", "Suspended"), tone = c.bad)
        }
        if (!u.official && u.id != app.account?.id) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(if (u.verified) t("取消藍勾", "Unverify") else t("給藍勾", "Verify"), {
                    app.act { app.api.adminUpdateUser(u.id, verified = !u.verified); onDone() }
                }, Modifier.weight(1f))
                SecondaryButton(if (u.banned) t("解除停權", "Unsuspend") else t("停權", "Suspend"), {
                    if (u.banned) app.act { app.api.adminUpdateUser(u.id, banned = false); onDone() }
                    else app.dialog = {
                        DialogFrame(t("停權 @${u.username}？", "Suspend @${u.username}?"), { app.dialog = null }) {
                            Text(t("對方會被登出、無法登入，串文也會從動態中消失。之後可以解除。", "They'll be signed out, can't sign in and their threads disappear. You can undo this."), style = Yo.type.body, color = c.textSecondary)
                            Spacer(Modifier.height(16.dp))
                            PrimaryButton(t("停權", "Suspend"), { app.dialog = null; app.act { app.api.adminUpdateUser(u.id, banned = true); onDone() } }, Modifier.fillMaxWidth())
                        }
                    }
                }, Modifier.weight(1f), danger = !u.banned)
            }
            if (iAmOfficial) {
                TextAction(if (u.isAdmin) t("移除管理員", "Remove admin") else t("設為管理員", "Make admin"), {
                    app.act { app.api.adminUpdateUser(u.id, admin = !u.isAdmin); onDone() }
                }, color = c.textSecondary)
            }
        }
    }
}

@Composable
private fun AdminBroadcast(app: AppState) {
    val c = Yo.colors
    var zhTitle by remember { mutableStateOf("") }
    var zhBody by remember { mutableStateOf("") }
    var enTitle by remember { mutableStateOf("") }
    var enBody by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    // editing：正在修改哪一則已發出的公告；null 就是寫新的
    var editing by remember { mutableStateOf<String?>(null) }
    var version by remember { mutableStateOf(0) }
    val sent = rememberLoad(app, "admin-broadcasts", version) { app.api.adminBroadcasts() }
    val scroll = rememberScrollState()
    fun clear() { zhTitle = ""; zhBody = ""; enTitle = ""; enBody = ""; url = ""; editing = null }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (editing != null) {
            Text(t("正在修改已發出的公告。會員通知裡的內容會直接換掉，不會再推播一次。", "Editing a sent announcement. It's replaced in everyone's notifications without another push."), style = Yo.type.small, color = c.accent)
        } else Text(t("以 @yo.taipei 發送公告：寫進每位會員的通知，並推播到所有開啟推播的裝置。", "Send an announcement as @yo.taipei: it goes to everyone's notifications and every device with push on."), style = Yo.type.small, color = c.textSecondary)
        Field(zhTitle, { zhTitle = it }, t("中文標題", "Chinese title"), t("例如：週末豪雨特報", "e.g. Heavy rain this weekend"))
        Field(zhBody, { zhBody = it }, t("中文內容", "Chinese message"), "", singleLine = false, minLines = 3)
        Text("${zhBody.trim().length} / 2000", style = Yo.type.small, color = if (zhBody.trim().length > 2000) c.bad else c.textMuted)
        Field(enTitle, { enTitle = it }, t("英文標題（選填）", "English title (optional)"), "")
        Field(enBody, { enBody = it }, t("英文內容（選填）", "English message (optional)"), "", singleLine = false, minLines = 2)
        Field(url, { url = it }, t("點開後的頁面（選填）", "Open page (optional)"), "/rain")
        PrimaryButton(if (editing != null) t("儲存修改", "Save changes") else t("發送", "Send"), {
            val id = editing
            app.dialog = {
                DialogFrame(if (id != null) t("更新這則公告？", "Update this announcement?") else t("發送公告？", "Send announcement?"), { app.dialog = null }) {
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                        Text(zhTitle, style = Yo.type.heading)
                        Text(zhBody, style = Yo.type.body, color = c.textSecondary)
                    }
                    Spacer(Modifier.height(16.dp))
                    PrimaryButton(if (id != null) t("確定更新", "Update") else t("確定發送", "Send now"), {
                        app.dialog = null
                        busy = true
                        app.act {
                            try {
                                val en1 = enTitle.trim().ifEmpty { null }
                                val en2 = enBody.trim().ifEmpty { null }
                                val link = url.trim().ifEmpty { null }
                                if (id != null) {
                                    app.api.adminEditBroadcast(id, zhTitle.trim(), zhBody.trim(), en1, en2, link)
                                    app.toast(app.tr("公告已更新", "Announcement updated"))
                                } else {
                                    val r = app.api.adminBroadcast(zhTitle.trim(), zhBody.trim(), en1, en2, link)
                                    app.toast(app.tr("已發送，推播到 ${r.devices} 台裝置", "Sent to ${r.devices} devices"))
                                }
                                clear()
                                version++
                            } finally { busy = false }
                        }
                    }, Modifier.fillMaxWidth())
                }
            }
        }, Modifier.fillMaxWidth(), enabled = zhTitle.isNotBlank() && zhBody.isNotBlank() && zhBody.trim().length <= 2000, loading = busy)
        if (editing != null) SecondaryButton(t("取消修改", "Cancel"), { clear() }, Modifier.fillMaxWidth())

        val items = sent.data?.items.orEmpty()
        if (items.isNotEmpty()) {
            Text(t("發過的公告", "Sent announcements"), style = Yo.type.heading, color = c.text, modifier = Modifier.padding(top = 12.dp))
            items.forEach { b ->
                YoCard(Modifier.fillMaxWidth()) {
                    Text(b.zhTitle, style = Yo.type.bodyStrong, color = c.text)
                    Text("${relativeTime(b.createdAt, lang())} · " + t("${b.seen} / ${b.members} 人看過", "Seen by ${b.seen} of ${b.members}"), style = Yo.type.small, color = c.textMuted)
                    Text(b.zhBody, style = Yo.type.body, color = c.textSecondary, maxLines = 3, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Spacer(Modifier.height(8.dp))
                    TextAction(t("修改", "Edit"), {
                        zhTitle = b.zhTitle; zhBody = b.zhBody; enTitle = b.enTitle; enBody = b.enBody; url = b.url; editing = b.id
                        app.act { scroll.scrollTo(0) }
                    })
                }
            }
        }
    }
}

@Composable
private fun AdminSupport(app: AppState) {
    var status by remember { mutableStateOf("open") }
    var version by remember { mutableStateOf(0) }
    val h = rememberLoad(app, status, version) { app.api.adminTickets(status) }
    Column(Modifier.fillMaxSize()) {
        ChipRow {
            Chip(t("待回覆", "Open"), status == "open", { status = "open" })
            Chip(t("已結案", "Closed"), status == "closed", { status = "closed" })
        }
        val items = h.data?.items
        when {
            items == null && h.error != null -> ErrorState(h.error ?: "", onRetry = { h.reload() })
            items == null -> Loading()
            items.isEmpty() -> EmptyState(t("沒有客服單", "No tickets"))
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(items, key = { it.id }) { tk -> TicketCard(app, tk) { version++ } }
            }
        }
    }
}

@Composable
private fun TicketCard(app: AppState, tk: SupportTicket, onDone: () -> Unit) {
    val c = Yo.colors
    var reply by remember(tk.id) { mutableStateOf(tk.reply ?: "") }
    YoCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Tag(tk.topic)
            Spacer(Modifier.width(8.dp))
            Text("${tk.email} · ${dateText(tk.createdAt)}", style = Yo.type.small, color = c.textMuted, maxLines = 1)
        }
        Spacer(Modifier.height(6.dp))
        Text(tk.message, style = Yo.type.body, color = c.text)
        Spacer(Modifier.height(8.dp))
        Field(reply, { reply = it }, null, t("回覆內容（會通知對方）", "Reply (the member is notified)"), singleLine = false, minLines = 2)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton(t("回覆並結案", "Reply & close"), { app.act { app.api.adminAnswerTicket(tk.id, reply.trim().ifEmpty { null }, "closed"); onDone() } }, Modifier.weight(1f), enabled = reply.isNotBlank())
            if (tk.status == "open") SecondaryButton(t("直接結案", "Close"), { app.act { app.api.adminAnswerTicket(tk.id, null, "closed"); onDone() } }, Modifier.weight(1f))
            else SecondaryButton(t("重新開啟", "Reopen"), { app.act { app.api.adminAnswerTicket(tk.id, null, "open"); onDone() } }, Modifier.weight(1f))
        }
    }
}


/** 管理動作紀錄：誰在什麼時候做了什麼 */
@Composable
private fun AdminAudit(app: AppState) {
    val c = Yo.colors
    val h = rememberLoad(app, "audit") { app.api.adminAudit() }
    Loaded(h) { d: cc.huhm.yotaipei.data.AuditList ->
        if (d.items.isEmpty()) cc.huhm.yotaipei.ui.EmptyState(t("還沒有管理紀錄", "No admin actions yet"))
        else androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize()) {
            items(d.items.size) { i ->
                val r = d.items[i]
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text("@${r.username} · ${cc.huhm.yotaipei.relativeTime(r.at, cc.huhm.yotaipei.lang())}", style = Yo.type.label, color = c.textMuted)
                    Text(r.action + (r.target?.let { " → $it" } ?: ""), style = Yo.type.small, color = c.text)
                }
                cc.huhm.yotaipei.ui.Hairline(Modifier.padding(start = 16.dp))
            }
        }
    }
}


/** 資料品質：一眼看出哪些資料要補 */
@Composable
private fun AdminQuality(app: AppState) {
    val c = Yo.colors
    var reload by remember { mutableStateOf(0) }
    val h = rememberLoad(app, "quality", reload) { app.api.adminQuality() }
    Loaded(h) { q: cc.huhm.yotaipei.data.DataQuality ->
        ScrollPage {
            fun pct(n: Int, total: Int) = if (total == 0) "0%" else "${(n * 1000 / total) / 10.0}%"
            SectionHeader(t("收錄地點 ${q.places.total} 個", "${q.places.total} listed places"))
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatCard(t("缺座標", "No coords"), q.places.noCoords, Modifier.weight(1f)) {}
                StatCard(t("缺地址", "No address"), q.places.noAddress, Modifier.weight(1f)) {}
                StatCard(t("只有路名", "Street only"), q.places.approxAddress, Modifier.weight(1f)) {}
            }
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatCard(t("缺營業時間", "No hours"), q.places.noHours, Modifier.weight(1f)) {}
                StatCard(t("一年沒更新", "Stale >1y"), q.places.stale, Modifier.weight(1f)) {}
                StatCard(t("已歇業", "Closed"), q.places.closed, Modifier.weight(1f)) {}
            }
            SectionHeader(t("商家資料庫 ${q.shops.total} 家", "${q.shops.total} shops"))
            Text(
                t("缺地址 ${q.shops.noAddress}（${pct(q.shops.noAddress, q.shops.total)}）· 只有路名 ${q.shops.approxAddress} · 已歇業 ${q.shops.closed}\n附近區域 ${q.cells.total} 格，待抓 ${q.cells.queued} 格 · 最後更新 ${if (q.shops.lastUpdate > 0) cc.huhm.yotaipei.relativeTime(q.shops.lastUpdate, cc.huhm.yotaipei.lang()) else "—"}",
                  "No address ${q.shops.noAddress} · street only ${q.shops.approxAddress} · closed ${q.shops.closed}\nCells ${q.cells.total}, queued ${q.cells.queued}"),
                style = Yo.type.small, color = c.textSecondary, modifier = Modifier.padding(horizontal = 16.dp),
            )
            SectionHeader(t("「這家店不在了」待處理 ${q.goneReports.size}", "Closure reports ${q.goneReports.size}"))
            q.goneReports.forEach { g ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable { app.navigate(Route.PlaceDetail(g.id)) }) {
                        Text(g.name, style = Yo.type.bodyStrong, color = c.text)
                        Text(t("${g.reporters} 人回報 · ", "${g.reporters} reports · ") + cc.huhm.yotaipei.relativeTime(g.at, cc.huhm.yotaipei.lang()), style = Yo.type.label, color = c.textMuted)
                    }
                    SecondaryButton(t("確認歇業", "Mark closed"), { app.act { app.api.adminSetClosed(g.id, true); app.toast(app.tr("已拿掉", "Removed")); reload++ } })
                }
            }
            if (q.duplicates.isNotEmpty()) {
                SectionHeader(t("可能重複 ${q.duplicates.size}", "Possible duplicates ${q.duplicates.size}"))
                q.duplicates.forEach { d ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(d.name, style = Yo.type.small, color = c.text, modifier = Modifier.weight(1f).clickable { app.navigate(Route.PlaceDetail(d.a)) })
                        SecondaryButton(t("隱藏其中一筆", "Hide one"), { app.act { app.api.adminSetClosed(d.b, true); app.toast(app.tr("已隱藏重複的那筆", "Hidden")); reload++ } })
                    }
                }
            }
            listOf(t("缺座標的地點", "Missing coordinates") to q.missingCoords, t("缺地址的地點", "Missing address") to q.missingAddress).forEach { (title, list) ->
                if (list.isEmpty()) return@forEach
                SectionHeader(title)
                list.forEach { r ->
                    Text(r.name, style = Yo.type.small, color = c.accent, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).clickable { app.navigate(Route.PlaceDetail(r.id)) })
                }
            }
        }
    }
}
