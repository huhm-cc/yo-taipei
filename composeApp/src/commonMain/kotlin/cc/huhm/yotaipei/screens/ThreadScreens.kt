package cc.huhm.yotaipei.screens

import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.Flag
import cc.huhm.yotaipei.ui.PixelSmall
import cc.huhm.yotaipei.ui.DialogFrame
import androidx.compose.ui.graphics.Color
import cc.huhm.yotaipei.ui.NameWithBadge
import cc.huhm.yotaipei.ui.PixelCard
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VisibilityOff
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.huhm.yotaipei.AppState
import cc.huhm.yotaipei.Route
import cc.huhm.yotaipei.data.ThreadPost
import cc.huhm.yotaipei.lang
import cc.huhm.yotaipei.rememberImagePicker
import cc.huhm.yotaipei.relativeTime
import cc.huhm.yotaipei.t
import cc.huhm.yotaipei.ui.Avatar
import cc.huhm.yotaipei.ui.ControlShape
import cc.huhm.yotaipei.ui.EmptyState
import cc.huhm.yotaipei.ui.ErrorState
import cc.huhm.yotaipei.ui.Field
import cc.huhm.yotaipei.ui.Hairline
import cc.huhm.yotaipei.ui.IconAction
import cc.huhm.yotaipei.ui.Loading
import cc.huhm.yotaipei.ui.PrimaryButton
import cc.huhm.yotaipei.ui.RemoteImage
import cc.huhm.yotaipei.ui.Segmented
import cc.huhm.yotaipei.ui.SecondaryButton
import cc.huhm.yotaipei.ui.Yo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 串文動態牆（最新／追蹤中）；內容放在 AppState，看完貼文按返回還在原本的位置 */
@Composable
fun FeedScreen(app: AppState) {
    var feed by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("foryou") }
    val fc = app.feeds.getValue(feed)
    val items = fc.items
    var version by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(fc.loadedAt == 0L) }
    var error by remember { mutableStateOf<String?>(null) }
    var moreError by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var fresh by remember(feed) { mutableStateOf(0) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()

    LaunchedEffect(feed, version) {
        if (version == 0 && fc.loadedAt > 0 && cc.huhm.yotaipei.nowMillis() - fc.loadedAt < 5 * 60_000L) { loading = false; return@LaunchedEffect }
        loading = true
        error = null
        try {
            val r = app.api.threads(feed, null)
            fc.items.clear(); fc.items.addAll(r.items); fc.next = r.nextBefore
            fc.loadedAt = cc.huhm.yotaipei.nowMillis()
            fresh = 0
            moreError = false
        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) {
            error = app.errorText(e)
            if (items.isNotEmpty()) app.toast(app.errorText(e))
        }
        loading = false
    }
    // 每分鐘看一下有沒有新貼文，有的話在上面提示，不會自己把畫面推走
    LaunchedEffect(feed, app.visible) {
        while (app.visible) {
            delay(60_000)
            val seen = items.mapTo(HashSet()) { it.feedId ?: it.id }
            if (seen.isEmpty()) continue
            try { fresh = app.api.threads(feed, null).items.count { (it.feedId ?: it.id) !in seen && !it.mine } } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Throwable) { }
        }
    }
    val c = Yo.colors
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val refresh: () -> Unit = { version++; scope.launch { listState.scrollToItem(0) } }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = listState) {
            item(key = "head") {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t("動態", "Threads"), style = Yo.type.display, color = c.text, modifier = Modifier.weight(1f))
                    IconAction(Icons.Outlined.Refresh, t("重新整理", "Refresh"), { refresh() })
                    IconAction(Icons.Outlined.Search, t("找人", "Find people"), { searching = !searching })
                    Box {
                        IconAction(Icons.Outlined.Notifications, t("通知", "Notifications"), { app.navigate(Route.Notifications) })
                        if (app.unread > 0) {
                            Box(
                                Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 4.dp).clip(PixelSmall).background(c.accent).padding(horizontal = 4.dp),
                            ) { Text(if (app.unread > 99) "99+" else "${app.unread}", style = Yo.type.label, color = c.accentText) }
                        }
                    }
                }
                if (searching) UserSearch(app)
                Segmented(listOf("foryou" to t("最新", "Latest"), "following" to t("追蹤中", "Following")), feed, { feed = it; version = 0; moreError = false }, Modifier.padding(16.dp).fillMaxWidth())
                ComposePrompt(app)
                Hairline()
                if (loading && items.isNotEmpty()) Text(t("更新中…", "Updating…"), style = Yo.type.label, color = c.textMuted, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            }
            when {
                loading && items.isEmpty() -> item { Loading() }
                error != null && items.isEmpty() -> item { ErrorState(error ?: "", onRetry = { version++ }) }
                items.isEmpty() -> item { EmptyState(if (feed == "following") t("追蹤一些人，他們的串文會出現在這裡", "Follow people to see their threads here") else t("還沒有串文，寫第一則吧", "No threads yet — start one")) }
                else -> {
                    items(items, key = { it.feedId ?: it.id }) { post ->
                        ThreadCard(
                            app, post,
                            // 同一則貼文可能同時以原文和轉發出現，一起更新
                            onChanged = { u -> for (i in items.indices) if (items[i].id == u.id) items[i] = u.copy(repostedBy = items[i].repostedBy, feedId = items[i].feedId) },
                            onDeleted = { items.removeAll { x -> x.id == post.id } },
                        )
                        Hairline()
                    }
                    val more = fc.next
                    if (more != null) item(key = "more") {
                        if (moreError) ErrorState(t("載入失敗", "Couldn't load more"), onRetry = { moreError = false })
                        else {
                            LaunchedEffect(feed, more) {
                                try {
                                    val r = app.api.threads(feed, more)
                                    val seen = items.mapTo(HashSet()) { it.feedId ?: it.id }
                                    items.addAll(r.items.filter { (it.feedId ?: it.id) !in seen })
                                    fc.next = r.nextBefore
                                } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Throwable) { moreError = true }
                            }
                            Loading()
                        }
                    }
                }
            }
        }
        if (fresh > 0) {
            Text(
                t("有 $fresh 則新貼文，點一下更新", "$fresh new — tap to refresh"), style = Yo.type.small, color = c.accentText,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp).clip(ControlShape).background(c.accent).clickable { refresh() }.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
        Box(
            Modifier.align(Alignment.BottomEnd).padding(16.dp).size(52.dp).clip(PixelCard).background(c.primaryButton).clickable { app.navigate(Route.Compose()) },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.Add, t("新串文", "New thread"), tint = c.primaryButtonText) }
    }
}

@Composable
private fun UserSearch(app: AppState) {
    var q by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(listOf<cc.huhm.yotaipei.data.UserRef>()) }
    LaunchedEffect(q) {
        delay(300)
        results = if (q.isBlank()) emptyList() else runCatching { app.api.searchUsers(q.trim()).items }.getOrDefault(emptyList())
    }
    Column(Modifier.padding(horizontal = 16.dp)) {
        Field(q, { q = it }, null, t("搜尋使用者", "Search people"), leading = Icons.Outlined.Search)
        results.forEach { r ->
            Row(Modifier.fillMaxWidth().clickable { app.navigate(Route.Profile(r.username)) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(r.displayName, 32.dp, r.avatarUrl)
                Spacer(Modifier.width(10.dp))
                Column { NameWithBadge(r.displayName, r.verified); Text("@${r.username}", style = Yo.type.small, color = Yo.colors.textMuted) }
            }
        }
    }
}

@Composable
private fun ComposePrompt(app: AppState) {
    val acc = app.account
    Row(
        Modifier.fillMaxWidth().clickable { app.navigate(Route.Compose()) }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(acc?.displayName ?: "?", url = acc?.avatarUrl)
        Spacer(Modifier.width(12.dp))
        Text(t("分享你在台北的發現…", "Share something from Taipei…"), style = Yo.type.body, color = Yo.colors.textMuted)
    }
}

/** 單則串文（左側頭像＋連接線，像 Threads） */
@Composable
fun ThreadCard(
    app: AppState,
    post: ThreadPost,
    onChanged: (ThreadPost) -> Unit = {},
    onDeleted: () -> Unit = {},
    showLine: Boolean = false,
    compact: Boolean = false,
) {
    val c = Yo.colors
    val l = lang()
    Column(Modifier.fillMaxWidth().clickable { app.navigate(Route.ThreadDetail(post.id)) }.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
        post.repostedBy?.let { r ->
            Row(Modifier.padding(start = 28.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Repeat, null, Modifier.size(14.dp), tint = c.textMuted)
                Spacer(Modifier.width(4.dp))
                Text(t("${r.displayName} 轉發了", "${r.displayName} reposted"), style = Yo.type.label, color = c.textMuted)
            }
        }
        Row {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.clickable { app.navigate(Route.Profile(post.author.username)) }) { Avatar(post.author.displayName, if (compact) 28.dp else 36.dp, post.author.avatarUrl) }
                if (showLine) Box(Modifier.padding(top = 4.dp).width(2.dp).heightIn(min = 24.dp).fillMaxHeight().background(c.line))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NameWithBadge(post.author.displayName, post.author.verified, modifier = Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(6.dp))
                    Text("@${post.author.username} · ${relativeTime(post.createdAt, l)}", style = Yo.type.small, color = c.textMuted, maxLines = 1)
                }
                if (post.hidden) {
                    Text(if (post.deleted) t("這則串文已刪除", "This thread was deleted") else t("這則串文已被隱藏", "This thread was hidden"), style = Yo.type.body, color = c.textMuted)
                } else {
                    if (post.content.isNotBlank()) Text(post.content, style = Yo.type.body, color = c.text)
                    val img = post.imageUrl
                    if (img != null) {
                        Spacer(Modifier.height(8.dp))
                        RemoteImage(img, app.api, Modifier.fillMaxWidth().height(220.dp).clip(PixelCard))
                    }
                    val place = post.place
                    if (place != null) {
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.clip(ControlShape).clickable { app.navigate(Route.PlaceDetail(place.id)) }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Place, null, Modifier.size(14.dp), tint = c.accent)
                            Spacer(Modifier.width(4.dp))
                            Text(place.name, style = Yo.type.small, color = c.accent)
                        }
                    } else if (!post.placeText.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.clip(ControlShape).clickable { openMap(null, null, post.placeText) }, verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Place, null, Modifier.size(14.dp), tint = c.textMuted)
                            Spacer(Modifier.width(4.dp))
                            Text(post.placeText, style = Yo.type.small, color = c.textSecondary)
                        }
                    }
                    val q = post.quote
                    if (q != null) {
                        Spacer(Modifier.height(8.dp))
                        Column(
                            Modifier.fillMaxWidth().clip(PixelCard).border(2.dp, c.ink.copy(alpha = 0.5f), PixelCard)
                                .clickable { app.navigate(Route.ThreadDetail(q.id)) }.padding(12.dp),
                        ) {
                            NameWithBadge("${q.author.displayName} @${q.author.username}", q.author.verified, Yo.type.small, c.textMuted)
                            Text(if (q.deleted) t("這則串文已刪除", "Deleted") else if (q.hidden) t("這則串文已被隱藏", "Hidden") else q.content, style = Yo.type.body, color = c.text, maxLines = 4, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                ThreadActions(app, post, onChanged, onDeleted)
            }
        }
    }
}

@Composable
private fun ThreadActions(app: AppState, post: ThreadPost, onChanged: (ThreadPost) -> Unit, onDeleted: () -> Unit) {
    val c = Yo.colors
    Row(Modifier.padding(top = 2.dp, bottom = 4.dp).height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        CountAction(if (post.likedByMe) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder, post.likeCount, if (post.likedByMe) c.accent else c.textSecondary) {
            app.act { val r = app.api.like(post.id); onChanged(post.copy(likedByMe = r.liked, likeCount = r.likeCount)) }
        }
        CountAction(Icons.Outlined.ChatBubbleOutline, post.replyCount, c.textSecondary) { app.navigate(Route.Compose(parentId = post.id, preview = post.content.take(80))) }
        CountAction(Icons.Outlined.Repeat, post.repostCount, if (post.repostedByMe) c.good else c.textSecondary) {
            app.act { val r = app.api.repost(post.id); onChanged(post.copy(repostedByMe = r.reposted, repostCount = r.repostCount)) }
        }
        CountAction(Icons.Outlined.FormatQuote, null, c.textSecondary) { app.navigate(Route.Compose(quoteId = post.id, preview = post.content.take(80))) }
        Spacer(Modifier.weight(1f))
        if (post.mine) {
            IconAction(Icons.Outlined.Delete, t("刪除", "Delete"), { app.dialog = { DeleteThreadDialog(app, post.id, onDeleted) } }, tint = c.textMuted)
        } else {
            if (app.account?.isAdmin == true) {
                IconAction(if (post.hidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff, if (post.hidden) t("取消隱藏", "Unhide") else t("隱藏", "Hide"), {
                    app.act {
                        app.api.adminModerate(post.id, if (post.hidden) "unhide" else "hide")
                        onChanged(post.copy(hidden = !post.hidden))
                        app.toast(if (post.hidden) app.tr("已取消隱藏", "Visible again") else app.tr("已隱藏，並通知作者", "Hidden and the author was notified"))
                    }
                }, tint = c.textMuted)
                IconAction(Icons.Outlined.Delete, t("刪除", "Delete"), { app.dialog = { DeleteThreadDialog(app, post.id, onDeleted) } }, tint = c.textMuted)
            }
            IconAction(Icons.Outlined.Flag, t("檢舉", "Report"), { app.dialog = { ReportDialog(app, post.id) } }, tint = c.textMuted)
        }
    }
}

@Composable
private fun DeleteThreadDialog(app: AppState, id: String, onDeleted: () -> Unit) {
    var busy by remember { mutableStateOf(false) }
    DialogFrame(t("刪除這則串文？", "Delete this thread?"), { app.dialog = null }) {
        Text(t("刪除後無法復原。", "This can't be undone."), style = Yo.type.body, color = Yo.colors.textSecondary)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            SecondaryButton(t("取消", "Cancel"), { app.dialog = null }, Modifier.weight(1f))
            PrimaryButton(t("刪除", "Delete"), {
                busy = true
                app.act {
                    try {
                        app.api.deleteThread(id)
                        app.dialog = null
                        // 動態牆裡的同一則也拿掉
                        app.feeds.values.forEach { f -> f.items.removeAll { it.id == id } }
                        onDeleted()
                        app.toast(app.tr("已刪除", "Deleted"))
                    } finally { busy = false }
                }
            }, Modifier.weight(1f), loading = busy)
        }
    }
}

@Composable
private fun ReportDialog(app: AppState, threadId: String) {
    val reasons = listOf(
        "spam" to t("垃圾訊息或廣告", "Spam or ads"),
        "harassment" to t("騷擾或仇恨", "Harassment or hate"),
        "false" to t("不實資訊", "False information"),
        "illegal" to t("違法內容", "Illegal content"),
        "other" to t("其他", "Something else"),
    )
    var picked by remember { mutableStateOf("spam") }
    var note by remember { mutableStateOf("") }
    DialogFrame(t("檢舉串文", "Report thread"), { app.dialog = null }) {
        reasons.forEach { (id, label) ->
            Row(Modifier.fillMaxWidth().clickable { picked = id }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(16.dp).clip(PixelSmall).background(if (picked == id) Yo.colors.accent else Yo.colors.surfaceAlt).border(2.dp, Yo.colors.ink, PixelSmall))
                Spacer(Modifier.width(10.dp))
                Text(label, style = Yo.type.body)
            }
        }
        Field(note, { note = it }, null, t("補充說明（選填）", "Details (optional)"), Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(16.dp))
        PrimaryButton(t("送出", "Send"), {
            app.dialog = null
            app.act { app.api.reportThread(threadId, picked, note.trim().ifEmpty { null }); app.toast(app.tr("已收到檢舉，官方會盡快處理", "Thanks, we'll review it soon")) }
        }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun CountAction(icon: androidx.compose.ui.graphics.vector.ImageVector, count: Int?, tint: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Row(Modifier.clip(PixelCard).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(18.dp), tint = tint)
        if (count != null && count > 0) {
            Spacer(Modifier.width(4.dp))
            Text("$count", style = Yo.type.small, color = Yo.colors.textSecondary)
        }
    }
}

@Composable
fun ThreadDetailScreen(app: AppState, id: String) {
    var version by remember { mutableStateOf(0) }
    val h = rememberLoad(app, id, version) { app.api.thread(id) }
    // 按讚、轉發只改那一則，不用整頁重抓（不會跳回最上面）
    val patch: (ThreadPost) -> Unit = { u ->
        h.data?.let { d ->
            h.data = d.copy(
                thread = if (d.thread.id == u.id) u else d.thread,
                ancestors = d.ancestors.map { if (it.id == u.id) u else it },
                replies = d.replies.map { r -> if (r.id == u.id) u.copy(firstReply = r.firstReply) else if (r.firstReply?.id == u.id) r.copy(firstReply = u) else r },
            )
        }
        app.feeds.values.forEach { f -> for (i in f.items.indices) if (f.items[i].id == u.id) f.items[i] = u.copy(repostedBy = f.items[i].repostedBy, feedId = f.items[i].feedId, firstReply = null) }
    }
    Loaded(h) { d ->
        LazyColumn(Modifier.fillMaxSize()) {
            items(d.ancestors, key = { "a-" + it.id }) { a -> ThreadCard(app, a, showLine = true, onChanged = patch, onDeleted = { version++ }) }
            item {
                ThreadCard(app, d.thread, onChanged = patch, onDeleted = { app.back() })
                Hairline()
                Row(Modifier.fillMaxWidth().clickable { app.navigate(Route.Compose(parentId = d.thread.id, preview = d.thread.content.take(80))) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(app.account?.displayName ?: "?", 28.dp, app.account?.avatarUrl)
                    Spacer(Modifier.width(10.dp))
                    Text(t("回覆 ${d.thread.author.displayName}…", "Reply to ${d.thread.author.displayName}…"), style = Yo.type.body, color = Yo.colors.textMuted)
                }
                Hairline()
            }
            if (d.replies.isEmpty()) item { EmptyState(t("還沒有回覆", "No replies yet")) }
            items(d.replies, key = { "r-" + it.id }) { r ->
                val child = r.firstReply
                ThreadCard(app, r, showLine = child != null, onChanged = patch, onDeleted = { version++ })
                if (child != null) {
                    ThreadCard(app, child, compact = true, onChanged = patch, onDeleted = { version++ })
                    if (r.replyCount > 1) {
                        Text(
                            t("查看其他 ${r.replyCount - 1} 則回覆", "View ${r.replyCount - 1} more replies"),
                            style = Yo.type.small, color = Yo.colors.accent,
                            modifier = Modifier.clickable { app.navigate(Route.ThreadDetail(r.id)) }.padding(start = 64.dp, bottom = 12.dp),
                        )
                    }
                }
                Hairline()
            }
        }
    }
}

@Composable
fun ComposeScreen(app: AppState, parentId: String?, quoteId: String?, preview: String?, presetPlaceId: String? = null) {
    val c = Yo.colors
    val presetPlace = preview?.takeIf { it.startsWith("@place:") }?.removePrefix("@place:")
    var content by remember { mutableStateOf("") }
    var placeText by remember { mutableStateOf(presetPlace ?: "") }
    var imageUrl by remember { mutableStateOf<String?>(null) }
    var uploading by remember { mutableStateOf(false) }
    var posting by remember { mutableStateOf(false) }
    // 從清單選的地點記住編號，任何一家店都能準確標到
    var placeId by remember { mutableStateOf(presetPlaceId) }
    var pickedName by remember { mutableStateOf(presetPlace) }
    var suggestions by remember { mutableStateOf(listOf<cc.huhm.yotaipei.data.PlaceSuggestion>()) }
    val picker = rememberImagePicker { data ->
        if (data != null) {
            uploading = true
            app.act {
                try { imageUrl = app.api.upload(data).url } finally { uploading = false }
            }
        }
    }
    LaunchedEffect(placeText) {
        delay(250)
        suggestions = if (placeText.isBlank() || placeText == pickedName) emptyList() else {
            val loc = app.currentLocation()
            try { app.api.suggest(placeText.trim(), loc?.first, loc?.second).items } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Throwable) { emptyList() }
        }
    }
    ScrollPage(Modifier.padding(top = 8.dp)) {
        if (preview != null && presetPlace == null) {
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(PixelCard).border(2.dp, c.ink.copy(alpha = 0.5f), PixelCard).padding(12.dp)) {
                Text(if (parentId != null) t("回覆", "Replying to") else t("引用", "Quoting"), style = Yo.type.label, color = c.textMuted)
                Text(preview, style = Yo.type.small, color = c.textSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(Modifier.padding(horizontal = 16.dp)) {
            Avatar(app.account?.displayName ?: "?", url = app.account?.avatarUrl)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(app.account?.displayName ?: "", style = Yo.type.bodyStrong)
                Field(content, { content = it.take(500) }, null, if (parentId != null) t("寫下回覆…", "Write a reply…") else t("有什麼新鮮事？", "What's new?"), singleLine = false, minLines = 4)
                Text("${content.length}/500", style = Yo.type.label, color = c.textMuted, modifier = Modifier.align(Alignment.End).padding(top = 4.dp))
            }
        }
        val img = imageUrl
        if (img != null) {
            Box(Modifier.padding(horizontal = 16.dp)) {
                RemoteImage(img, app.api, Modifier.fillMaxWidth().height(200.dp).clip(PixelCard))
                IconAction(Icons.Outlined.Close, t("移除", "Remove"), { imageUrl = null }, Modifier.align(Alignment.TopEnd))
            }
        }
        Column(Modifier.padding(horizontal = 16.dp)) {
            Field(placeText, { placeText = it.take(120); if (placeText != pickedName) placeId = null }, t("地點（店名或地址，可不填）", "Place (name or address, optional)"), t("例如：鼎泰豐 信義店", "e.g. Din Tai Fung Xinyi"), leading = Icons.Outlined.Place)
            if (placeId != null) Text(t("已選這家店，貼文會連到它的頁面", "Linked to this place"), style = Yo.type.label, color = c.good, modifier = Modifier.padding(top = 4.dp))
            suggestions.take(8).forEach { sg ->
                Column(Modifier.fillMaxWidth().clickable { placeId = sg.id; pickedName = sg.name; placeText = sg.name; suggestions = emptyList() }.padding(vertical = 8.dp)) {
                    Text(sg.name, style = Yo.type.body)
                    if (!sg.address.isNullOrBlank()) Text(sg.address, style = Yo.type.small, color = c.textMuted, maxLines = 1)
                }
            }
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SecondaryButton(if (uploading) t("上傳中…", "Uploading…") else t("圖片", "Photo"), { picker() }, enabled = !uploading, icon = Icons.Outlined.Image)
            Spacer(Modifier.weight(1f))
            PrimaryButton(t("發佈", "Post"), {
                posting = true
                app.act {
                    try {
                        val r = app.api.postThread(content.trim(), imageUrl, placeText.trim().ifEmpty { null }, parentId, quoteId, placeId)
                        val m = r.matchedPlace
                        app.toast(if (m != null) app.tr("已發佈，地點對應到「${m.name}」", "Posted — linked to ${m.name}") else app.tr("已發佈", "Posted"))
                        app.feeds.values.forEach { it.loadedAt = 0 } // 回到動態時重新載入，看得到自己剛發的
                        app.back()
                        if (parentId == null && quoteId == null) app.selectTab(cc.huhm.yotaipei.Tab.Threads)
                    } finally { posting = false }
                }
            }, enabled = (content.isNotBlank() || imageUrl != null) && !uploading, loading = posting)
        }
    }
}

@Composable
fun ProfileScreen(app: AppState, username: String) {
    var tab by remember { mutableStateOf("threads") }
    var version by remember { mutableStateOf(0) }
    val h = rememberLoad(app, username, tab, version) { app.api.profile(username, tab) }
    var moreError by remember(username, tab, version) { mutableStateOf(false) }
    val patch: (ThreadPost) -> Unit = { u -> h.data?.let { d -> h.data = d.copy(items = d.items.map { if (it.id == u.id) u.copy(repostedBy = it.repostedBy, feedId = it.feedId) else it }) } }
    val follow: () -> Unit = { app.act { val r = app.api.follow(username); h.data?.let { d -> h.data = d.copy(profile = d.profile.copy(followedByMe = r.following, followers = r.followers)) }; app.feeds["following"]?.loadedAt = 0 } }
    val c = Yo.colors
    Loaded(h) { d ->
        val p = d.profile
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            NameWithBadge(p.displayName, p.verified, Yo.type.display, c.text)
                            Text("@${p.username}", style = Yo.type.body, color = c.textSecondary)
                            if (p.verified) Text(if (p.username.equals("yo.taipei", true)) t("遊台北官方帳號", "Official YoTaipei account") else t("已認證帳號", "Verified account"), style = Yo.type.small, color = Color(0xFF2E75B6))
                            if (p.banned) Text(t("已停權", "Suspended"), style = Yo.type.small, color = c.bad)
                        }
                        if (p.username.equals("yo.taipei", true) && p.avatarUrl == null) cc.huhm.yotaipei.ui.LogoMark(64.dp)
                        else Avatar(p.displayName, 64.dp, p.avatarUrl)
                    }
                    if (p.bio.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(p.bio, style = Yo.type.body) }
                    val meta = listOfNotNull(p.location, p.website)
                    if (meta.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            p.location?.let { loc ->
                                Icon(Icons.Outlined.Place, null, Modifier.size(14.dp), tint = c.textMuted)
                                Text(loc, style = Yo.type.small, color = c.textMuted)
                                Spacer(Modifier.width(12.dp))
                            }
                            p.website?.let { w ->
                                Icon(Icons.Outlined.Link, null, Modifier.size(14.dp), tint = c.textMuted)
                                Text(
                                    w.removePrefix("https://").removePrefix("http://").trimEnd('/'),
                                    style = Yo.type.small, color = c.accent, maxLines = 1,
                                    modifier = Modifier.clickable { cc.huhm.yotaipei.openExternalUrl(w) },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(t("${p.followers} 位粉絲 · 追蹤 ${p.following} 人", "${p.followers} followers · ${p.following} following"), style = Yo.type.small, color = c.textMuted)
                    Spacer(Modifier.height(12.dp))
                    if (p.isMe) {
                        SecondaryButton(t("編輯個人資料", "Edit profile"), { app.navigate(Route.EditProfile) }, Modifier.fillMaxWidth())
                    } else if (p.followedByMe) {
                        SecondaryButton(t("追蹤中", "Following"), follow, Modifier.fillMaxWidth())
                    } else {
                        PrimaryButton(t("追蹤", "Follow"), follow, Modifier.fillMaxWidth())
                    }
                }
                Segmented(listOf("threads" to t("串文", "Threads"), "replies" to t("回覆", "Replies")), tab, { tab = it }, Modifier.padding(horizontal = 16.dp).fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Hairline()
            }
            if (d.items.isEmpty()) item { EmptyState(t("還沒有內容", "Nothing yet")) }
            items(d.items, key = { it.feedId ?: it.id }) { post ->
                ThreadCard(app, post, onChanged = patch, onDeleted = { h.data?.let { x -> h.data = x.copy(items = x.items.filter { it.id != post.id }) } })
                Hairline()
            }
            val more = d.nextBefore
            if (more != null) item(key = "more") {
                if (moreError) ErrorState(t("載入失敗", "Couldn't load more"), onRetry = { moreError = false })
                else {
                    LaunchedEffect(more) {
                        try {
                            val r = app.api.profile(username, tab, more)
                            h.data?.let { x ->
                                val seen = x.items.mapTo(HashSet()) { it.feedId ?: it.id }
                                h.data = x.copy(items = x.items + r.items.filter { (it.feedId ?: it.id) !in seen }, nextBefore = r.nextBefore)
                            }
                        } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Throwable) { moreError = true }
                    }
                    Loading()
                }
            }
        }
    }
}
