@file:OptIn(ExperimentalLayoutApi::class)

package cc.huhm.yotaipei

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlin.coroutines.cancellation.CancellationException

// ======================================================================
//  台北玩家動態牆：像素拍立得卡片、篩選、按讚、留言、發文
// ======================================================================

class FeedModel(private val app: AppState) {
    var district by mutableStateOf<String?>(null)
    var tag by mutableStateOf<String?>(null)
    var posts by mutableStateOf<List<Post>>(emptyList())
    var nextCursor by mutableStateOf<String?>(null)
    var loading by mutableStateOf(false)
    var loadingMore by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var loadedOnce by mutableStateOf(false)
    private var job: Job? = null
    private var token = 0

    fun refresh() {
        job?.cancel()
        val my = ++token
        job = app.launch {
            loading = true
            error = null
            try {
                val page = app.api.posts(district = district, tag = tag)
                posts = page.items
                nextCursor = page.nextCursor
                loadedOnce = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (my == token) error = app.errorText(e)
            } finally {
                if (my == token) loading = false
            }
        }
    }

    fun loadMore() {
        val cursor = nextCursor ?: return
        if (loadingMore || loading) return
        loadingMore = true
        app.launch {
            try {
                val page = app.api.posts(district = district, tag = tag, before = cursor)
                posts = posts + page.items.filter { p -> posts.none { it.id == p.id } }
                nextCursor = page.nextCursor
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                app.toast(app.errorText(e))
            } finally {
                loadingMore = false
            }
        }
    }

    fun toggleLike(post: Post) {
        // 先樂觀更新，再以伺服器結果校正
        posts = posts.map { if (it.id == post.id) it.copy(liked = !post.liked, likeCount = post.likeCount + if (post.liked) -1 else 1) else it }
        app.launch {
            try {
                val r = app.api.toggleLike(post.id)
                posts = posts.map { if (it.id == post.id) it.copy(liked = r.liked, likeCount = r.likeCount) else it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                posts = posts.map { if (it.id == post.id) post else it }
                app.toast(app.errorText(e))
            }
        }
    }

    fun replace(post: Post) {
        posts = posts.map { if (it.id == post.id) post else it }
    }

    fun remove(id: String) {
        posts = posts.filter { it.id != id }
    }

    fun prepend(post: Post) {
        posts = listOf(post) + posts.filter { it.id != post.id }
    }
}

@Composable
fun FeedScreen(app: AppState, wide: Boolean) {
    val m = app.feed
    val s = Yo.s
    val c = Yo.colors
    val lang = Yo.lang
    LaunchedEffect(Unit) { if (!m.loadedOnce) m.refresh() }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Column(Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                    MascotBubble(s.feedIntro)
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item { PixelChip(s.allDistricts, m.district == null, { m.district = null; m.refresh() }) }
                        items(DISTRICT_IDS) { id -> PixelChip(districtName(id, lang), m.district == id, { m.district = id; m.refresh() }) }
                    }
                    Spacer(Modifier.height(6.dp))
                    val tags = listOf<String?>(null, "checkin", "food", "avoid", "traffic", "weather")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        tags.forEach { t ->
                            PixelChip(if (t == null) s.allTags else s.postTag(t), m.tag == t, { m.tag = t; m.refresh() }, color = if (t == null) c.accent else postTagColor(t))
                        }
                    }
                }
            }
            when {
                m.loading && m.posts.isEmpty() -> item { LoadingBox() }
                m.error != null && m.posts.isEmpty() -> item { ErrorBox(m.error ?: "", onRetry = { m.refresh() }) }
                m.posts.isEmpty() -> item { EmptyBox(Yo.s.noPosts) }
                else -> {
                    val ads = app.homeAds
                    itemsIndexed(m.posts, key = { _, p -> p.id }) { index, post ->
                        Column(Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
                            PostCard(app, post, onOpen = { app.push(Route.PostDetail(post.id)) }, onLike = { m.toggleLike(post) })
                            // 每 5 篇插入一則免費刊登的在地廣告
                            if (ads.isNotEmpty() && index % 5 == 4) {
                                Spacer(Modifier.height(10.dp))
                                SponsoredCard(app, ads[(index / 5) % ads.size])
                            }
                        }
                        if (index == m.posts.lastIndex && m.nextCursor != null) {
                            LaunchedEffect(m.posts.size) { m.loadMore() }
                        }
                    }
                    if (m.loadingMore) item { LoadingBox(Yo.s.loadingMore) }
                }
            }
        }
        // 發文按鈕
        Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.BottomEnd) {
            PixelButton(s.newPost, { app.push(Route.ComposePost()) }, color = c.accent, icon = PixelIcons.Plus)
        }
    }
}

@Composable
fun postTagColor(tag: String) = when (tag) {
    "checkin" -> Yo.colors.success
    "food" -> Yo.colors.warning
    "avoid" -> Yo.colors.danger
    "traffic" -> Yo.colors.primary
    else -> Yo.colors.accent
}

/** 像素拍立得貼文卡 */
@Composable
fun PostCard(app: AppState, post: Post, onOpen: () -> Unit, onLike: () -> Unit, expanded: Boolean = false) {
    val c = Yo.colors
    val s = Yo.s
    val lang = Yo.lang
    PixelPanel(Modifier.fillMaxWidth(), fill = c.surface, onClick = if (expanded) null else onOpen, padding = PaddingValues(10.dp)) {
        Column {
            // 拍立得相片區
            val img = post.imageUrl
            Box(
                Modifier.fillMaxWidth().aspectRatio(if (img.isNullOrBlank()) 2.2f else 4f / 3f).background(c.border).padding(3.dp),
            ) {
                if (!img.isNullOrBlank()) {
                    RemoteImage(img, app.api, Modifier.fillMaxSize())
                } else {
                    Box(
                        Modifier.fillMaxSize().ditherBackground(districtColor(post.districtId), c.border.copy(alpha = 0.16f), 3.dp, 5),
                        contentAlignment = Alignment.Center,
                    ) {
                        Sticker(post.sticker, size = 84.dp)
                    }
                }
                Box(Modifier.fillMaxSize().padding(6.dp), contentAlignment = Alignment.TopStart) {
                    PixelTag(s.postTag(post.tag), color = postTagColor(post.tag))
                }
                if (!img.isNullOrBlank() && post.sticker != null) {
                    Box(Modifier.fillMaxSize().padding(6.dp), contentAlignment = Alignment.BottomEnd) {
                        Sticker(post.sticker, size = 44.dp)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(post.title, style = Yo.type.title, color = c.text, maxLines = if (expanded) 5 else 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text(post.content, style = Yo.type.body, color = c.text, maxLines = if (expanded) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PixelTag(districtName(post.districtId, lang), color = c.surfaceAlt)
                val spotName = localizedOrNull(post.spotNameZh, post.spotNameEn, lang)
                val spotId = post.spotId
                if (spotName != null && spotId != null) {
                    Box(Modifier.clickable { app.push(Route.SpotDetail(spotId)) }) {
                        PixelTag("@ $spotName", color = c.warning)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelSprite(PixelArt.Mascot, size = 20.dp)
                Spacer(Modifier.width(6.dp))
                Column(Modifier.weight(1f)) {
                    Text(post.nickname, style = Yo.type.bodySmall, color = c.text, maxLines = 1)
                    Text(relativeTime(post.createdAt, s), style = Yo.type.label, color = c.textMuted)
                }
                Row(
                    Modifier.clickable(onClick = onLike).padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PixelIcon(if (post.liked) PixelIcons.Heart else PixelIcons.HeartOutline, size = 18.dp, tint = c.accent)
                    Spacer(Modifier.width(4.dp))
                    Text(post.likeCount.toString(), style = Yo.type.display, color = c.text)
                }
                Row(
                    Modifier.clickable(onClick = onOpen).padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PixelIcon(PixelIcons.Comment, size = 18.dp, tint = c.text)
                    Spacer(Modifier.width(4.dp))
                    Text(post.commentCount.toString(), style = Yo.type.display, color = c.text)
                }
            }
        }
    }
}

@Composable
fun SponsoredCard(app: AppState, ad: Ad) {
    val c = Yo.colors
    val s = Yo.s
    PixelPanel(Modifier.fillMaxWidth(), fill = c.surfaceAlt, onClick = { app.openAd(ad) }, padding = PaddingValues(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).background(c.warning), contentAlignment = Alignment.Center) {
                Text("AD", style = Yo.type.display, color = c.text)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("${s.sponsored} · ${ad.merchantName}", style = Yo.type.label, color = c.textMuted, maxLines = 1)
                Text(ad.headline, style = Yo.type.title, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(ad.description, style = Yo.type.bodySmall, color = c.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun districtColor(id: String) = when (id) {
    "beitou", "daan", "nangang" -> Yo.colors.mapGreen
    "shilin", "xinyi", "zhongzheng" -> Yo.colors.mapGold
    "neihu", "zhongshan", "wanhua" -> Yo.colors.mapBrick
    else -> Yo.colors.mapSky
}

// ---------------------------------------------------------------------
//  貼文詳情 + 留言
// ---------------------------------------------------------------------
@Composable
fun PostDetailScreen(app: AppState, id: String) {
    val s = Yo.s
    val c = Yo.colors
    var post by remember(id) { mutableStateOf<Post?>(null) }
    var comments by remember(id) { mutableStateOf<List<Comment>>(emptyList()) }
    var error by remember(id) { mutableStateOf<String?>(null) }
    var input by remember(id) { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(id, reload) {
        error = null
        try {
            post = app.api.post(id)
            comments = app.api.comments(id).items
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            error = app.errorText(e)
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
            val p = post
            when {
                error != null -> ErrorBox(error ?: "", onRetry = { reload++ })
                p == null -> LoadingBox()
                else -> {
                    PostCard(app, p, onOpen = {}, onLike = {
                        app.runSafe {
                            val r = app.api.toggleLike(p.id)
                            val updated = p.copy(liked = r.liked, likeCount = r.likeCount)
                            post = updated
                            app.feed.replace(updated)
                        }
                    }, expanded = true)
                    if (p.isMine) {
                        Spacer(Modifier.height(6.dp))
                        PixelButton(s.deletePost, {
                            app.showDialog {
                                ConfirmDialog(s.deletePost, s.deletePostConfirm, s.delete, onConfirm = {
                                    app.runSafe {
                                        app.api.deletePost(p.id)
                                        app.feed.remove(p.id)
                                        app.toast(app.s.deleted)
                                        app.back()
                                    }
                                }, onDismiss = { app.closeDialog() }, danger = true)
                            }
                        }, small = true, color = c.danger, icon = PixelIcons.Trash)
                    }
                    Spacer(Modifier.height(12.dp))
                    SectionHeader(s.commentsTitle(comments.size), icon = PixelIcons.Comment)
                    if (comments.isEmpty()) Text(s.noComments, style = Yo.type.bodySmall, color = c.textMuted, modifier = Modifier.padding(8.dp))
                    comments.forEach { cm ->
                        PixelPanel(Modifier.fillMaxWidth().padding(bottom = 6.dp), fill = c.surface, padding = PaddingValues(8.dp), shadowOffset = 2.dp) {
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(cm.nickname, style = Yo.type.bodySmall, color = c.accent, modifier = Modifier.weight(1f))
                                    Text(relativeTime(cm.createdAt, s), style = Yo.type.label, color = c.textMuted)
                                    if (cm.isMine) {
                                        Spacer(Modifier.width(6.dp))
                                        Box(Modifier.clickable {
                                            app.runSafe {
                                                app.api.deleteComment(cm.id)
                                                comments = comments.filter { it.id != cm.id }
                                                val np = p.copy(commentCount = comments.size)
                                                post = np
                                                app.feed.replace(np)
                                            }
                                        }.padding(4.dp)) {
                                            PixelIcon(PixelIcons.Trash, size = 14.dp, tint = c.danger)
                                        }
                                    }
                                }
                                Text(cm.content, style = Yo.type.body, color = c.text)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    PixelTextField(input, { input = it }, placeholder = s.writeComment, singleLine = false, minLines = 2, maxLength = 500)
                    Spacer(Modifier.height(6.dp))
                    PixelButton(s.send, {
                        val text = input.trim()
                        if (text.isEmpty() || sending) return@PixelButton
                        sending = true
                        app.runSafe {
                            try {
                                val cm = app.api.addComment(p.id, text)
                                comments = comments + cm
                                input = ""
                                val np = p.copy(commentCount = comments.size)
                                post = np
                                app.feed.replace(np)
                            } finally {
                                sending = false
                            }
                        }
                    }, enabled = !sending && input.isNotBlank(), icon = PixelIcons.Comment)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------
//  發布新貼文
// ---------------------------------------------------------------------
@Composable
fun ComposePostScreen(app: AppState, initialSpotId: String?, initialDistrict: String?) {
    val s = Yo.s
    val c = Yo.colors
    val lang = Yo.lang
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var district by remember { mutableStateOf(initialDistrict ?: app.feed.district ?: "zhongzheng") }
    var tag by remember { mutableStateOf("checkin") }
    var sticker by remember { mutableStateOf<String?>("bao_happy") }
    var imageUrl by remember { mutableStateOf("") }
    var spotId by remember { mutableStateOf(initialSpotId) }
    var uploading by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }

    val picker = rememberImagePicker { dataUrl ->
        if (dataUrl != null) {
            uploading = true
            app.runSafe {
                try {
                    val r = app.api.upload(dataUrl)
                    imageUrl = r.url
                    app.toast(app.s.uploadDone)
                } finally {
                    uploading = false
                }
            }
        }
    }
    val stickers = app.meta?.stickers?.takeIf { it.isNotEmpty() }
        ?: listOf("bao_happy", "bao_love", "bao_rain", "bao_wow", "bubble_tea", "pepper_bun", "tower101", "lantern", "train", "bike", "mountain", "star")
    val spotsInDistrict = app.allSpots.filter { it.districtId == district }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 760.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MascotBubble(s.composeIntro)
            PixelTextField(title, { title = it }, label = s.postTitle, placeholder = s.postTitleHint, maxLength = 60)
            PixelTextField(content, { content = it }, label = s.postContent, placeholder = s.postContentHint, singleLine = false, minLines = 4, maxLength = 2000)

            Text(s.chooseDistrict, style = Yo.type.bodySmall, color = c.textMuted)
            ChoiceChips(DISTRICT_IDS, district, { districtName(it, lang) }, { district = it; if (app.spotById(spotId)?.districtId != it) spotId = null })

            Text(s.chooseTag, style = Yo.type.bodySmall, color = c.textMuted)
            ChoiceChips(listOf("checkin", "food", "avoid", "traffic", "weather"), tag, { s.postTag(it) }, { tag = it }, color = c.primary)

            Text(s.chooseSticker, style = Yo.type.bodySmall, color = c.textMuted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PixelChip(s.noSticker, sticker == null, { sticker = null })
                stickers.forEach { st ->
                    Box(
                        Modifier
                            .size(52.dp)
                            .pixelFrame(if (sticker == st) c.warning else c.surface, c.border, null, 2.dp, 0.dp)
                            .clickable { sticker = st },
                        contentAlignment = Alignment.Center,
                    ) {
                        Sticker(st, size = 40.dp)
                    }
                }
            }

            Text(s.photo, style = Yo.type.bodySmall, color = c.textMuted)
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelTextField(imageUrl, { imageUrl = it }, modifier = Modifier.weight(1f), placeholder = s.imageUrlHint, keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri, maxLength = 500)
                Spacer(Modifier.width(8.dp))
                PixelButton(if (uploading) s.uploading else s.upload, { if (!uploading) picker() }, small = true, icon = PixelIcons.Image, enabled = !uploading)
            }
            if (imageUrl.isNotBlank()) {
                RemoteImage(imageUrl, app.api, Modifier.fillMaxWidth().height(180.dp))
            }

            Text(s.relatedSpot, style = Yo.type.bodySmall, color = c.textMuted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PixelChip(s.noSpot, spotId == null, { spotId = null })
                spotsInDistrict.forEach { sp ->
                    PixelChip(localized(sp.nameZh, sp.nameEn, lang), spotId == sp.id, { spotId = sp.id }, color = c.warning)
                }
            }

            Spacer(Modifier.height(4.dp))
            PixelButton(
                if (sending) s.publishing else s.publish,
                {
                    if (title.isBlank() || content.isBlank()) {
                        app.toast(app.s.fillTitleAndContent)
                        return@PixelButton
                    }
                    if (sending) return@PixelButton
                    sending = true
                    app.runSafe {
                        try {
                            val created = app.api.createPost(
                                NewPost(
                                    title = title.trim(),
                                    content = content.trim(),
                                    districtId = district,
                                    tag = tag,
                                    sticker = sticker,
                                    imageUrl = imageUrl.trim().ifEmpty { null },
                                    spotId = spotId,
                                ),
                            )
                            app.feed.prepend(created)
                            app.toast(app.s.published)
                            app.back()
                        } finally {
                            sending = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                color = c.accent,
                enabled = !sending,
                icon = PixelIcons.Check,
            )
        }
    }
}
