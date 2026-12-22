package cc.huhm.yotaipei.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Stop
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.huhm.yotaipei.AppState
import cc.huhm.yotaipei.Route
import cc.huhm.yotaipei.data.AppRelease
import cc.huhm.yotaipei.data.UP_OP_HOME
import cc.huhm.yotaipei.data.UpChannel
import cc.huhm.yotaipei.data.UpSegment
import cc.huhm.yotaipei.downloadAndInstall
import cc.huhm.yotaipei.nowMillis
import cc.huhm.yotaipei.openExternalUrl
import cc.huhm.yotaipei.radioLatencyMs
import cc.huhm.yotaipei.t
import cc.huhm.yotaipei.ui.DialogFrame
import cc.huhm.yotaipei.ui.ErrorState
import cc.huhm.yotaipei.ui.Hairline
import cc.huhm.yotaipei.ui.Icon
import cc.huhm.yotaipei.ui.Loading
import cc.huhm.yotaipei.ui.PixelCard
import cc.huhm.yotaipei.ui.PixelSmall
import cc.huhm.yotaipei.ui.PrimaryButton
import cc.huhm.yotaipei.ui.SecondaryButton
import cc.huhm.yotaipei.ui.SectionHeader
import cc.huhm.yotaipei.ui.Tag
import cc.huhm.yotaipei.ui.Yo
import cc.huhm.yotaipei.ui.YoCard
import kotlinx.coroutines.delay

// ======================= 新版本 =======================

@Composable
fun UpdateDialog(app: AppState, r: AppRelease) {
    val c = Yo.colors
    var progress by remember { mutableStateOf<Int?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    DialogFrame(t("有新版本 ${r.version}", "Version ${r.version} is available"), onDismiss = { if (progress == null) app.dialog = null }) {
        val notes = r.notes.lines().map { it.trim() }
            .filter { it.startsWith("- ") }
            .map { "· " + it.removePrefix("- ").replace("**", "") }
            .take(6)
        Text(t("目前版本 ${cc.huhm.yotaipei.appVersionName()}", "You have ${cc.huhm.yotaipei.appVersionName()}"), style = Yo.type.small, color = c.textMuted)
        Spacer(Modifier.height(8.dp))
        Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            notes.forEach { Text(it, style = Yo.type.small, color = c.textSecondary) }
        }
        Spacer(Modifier.height(12.dp))
        val p = progress
        if (p != null) {
            Box(Modifier.fillMaxWidth().height(12.dp).clip(PixelSmall).background(c.surfaceAlt)) {
                Box(Modifier.fillMaxWidth(p / 100f).height(12.dp).background(c.accent))
            }
            Spacer(Modifier.height(4.dp))
            Text(if (p >= 100) t("下載完成，請在安裝畫面按「更新」", "Downloaded — tap Update on the install screen") else t("下載中 $p%", "Downloading $p%"), style = Yo.type.small, color = c.textSecondary)
        }
        error?.let { Text(it, style = Yo.type.small, color = c.bad) }
        Spacer(Modifier.height(8.dp))
        PrimaryButton(if (p == null) t("一鍵更新", "Update now") else t("下載中…", "Downloading…"), {
            val url = r.apkUrl ?: return@PrimaryButton
            progress = 0; error = null
            downloadAndInstall(url, r.version, { progress = it }) { ok, msg ->
                if (!ok) { error = msg ?: app.tr("更新失敗，可以到下載頁手動安裝", "Update failed"); progress = null }
            }
        }, Modifier.fillMaxWidth(), enabled = p == null)
        if (p == null) {
            Spacer(Modifier.height(6.dp))
            Text(
                t("這個版本先不要", "Skip this version"),
                style = Yo.type.small, color = c.textMuted,
                modifier = Modifier.clickable { app.session.put("skip_version", r.version); app.dialog = null }.padding(6.dp),
            )
        }
    }
}

// ======================= UPop Radio =======================

/** ISO 8601（UTC）轉毫秒，例如 2026-12-20T11:30:12.000Z */
fun isoToMillis(s: String): Long? {
    val m = Regex("""^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2}):(\d{2})(?:\.(\d{1,3}))?Z$""").find(s) ?: return null
    val g = m.groupValues
    var y = g[1].toLong(); val mo = g[2].toLong(); val d = g[3].toLong()
    // days from civil（Howard Hinnant）
    y -= if (mo <= 2) 1 else 0
    val era = (if (y >= 0) y else y - 399) / 400
    val yoe = y - era * 400
    val doy = (153 * (mo + (if (mo > 2) -3 else 9)) + 2) / 5 + d - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    val days = era * 146097 + doe - 719468
    val ms = g[7].padEnd(3, '0').ifEmpty { "0" }.toLong()
    return ((days * 24 + g[4].toLong()) * 60 + g[5].toLong()) * 60_000 + g[6].toLong() * 1000 + ms
}

/** 依伺服器時間算出現在唸到哪一句 */
fun currentCue(seg: UpSegment?, serverNow: Long): String? {
    val s = seg ?: return null
    val start = isoToMillis(s.startAt) ?: return null
    val off = serverNow - start
    if (off < 0 || off > s.durationMs + 2000) return null
    return s.cues.firstOrNull { off >= it.startMs && off < it.endMs }?.text
}

/** App 層：播放中每 10 秒更新節目、每 0.3 秒更新字幕 */
@Composable
fun RadioTicker(app: AppState) {
    val ch = app.radioChannel ?: return
    var serverOffset by remember(ch.id) { mutableStateOf(0L) }
    var next by remember(ch.id) { mutableStateOf<UpSegment?>(null) }
    // 最近看過的段落：聲音比伺服器慢，字幕要從「正在聽到的那一段」找
    val seen = remember(ch.id) { mutableListOf<UpSegment>() }
    fun rememberSeg(seg: UpSegment?) { if (seg != null && seen.none { it.id == seg.id }) { seen.add(seg); if (seen.size > 8) seen.removeAt(0) } }
    LaunchedEffect(ch.id) {
        while (true) {
            run {
                try {
                    val r = app.api.upopChannelNow(ch.id)
                    if (r.serverTime > 0) serverOffset = r.serverTime - nowMillis()
                    rememberSeg(r.segment); rememberSeg(r.next)
                    if (app.radioSegment == null && r.segment != null) app.radioSegment = r.segment
                    next = r.next
                    // 音樂時段：伺服器沒有語音，改播音樂串流；結束後切回電台
                    if (!ch.officialStream) {
                        val music = r.segment?.takeIf { it.kind == "music" }?.sources?.firstOrNull { it.url.isNotBlank() }?.url
                        if (music != null) {
                            app.switchRadioSource(if (music.startsWith("/")) cc.huhm.yotaipei.data.UPOP + music else music, false)
                            app.api.upopPing(ch.id)
                        } else {
                            app.switchRadioSource(ch.stream, ch.streamFormat == "hls")
                        }
                    }
                } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Throwable) { }
            }
            delay(10_000)
        }
    }
    // 通知與鎖定畫面顯示現在的節目
    LaunchedEffect(ch.id, app.radioSegment?.id) { cc.huhm.yotaipei.radioSetInfo(ch.name, app.radioSegment?.title?.takeIf { it.isNotBlank() } ?: "UPop Radio") }
    // 睡眠定時
    LaunchedEffect(app.radioSleepAt) {
        val at = app.radioSleepAt ?: return@LaunchedEffect
        while (nowMillis() < at) delay((at - nowMillis()).coerceIn(200, 15_000))
        app.stopRadio()
        app.toast(app.tr("睡眠定時到了，電台已停止", "Sleep timer: radio stopped"))
    }
    LaunchedEffect(ch.id) {
        while (true) {
            // 最準：播放器回報「現在播到節目時間的哪一刻」（HLS PROGRAM-DATE-TIME）
            // 拿不到（例如音樂串流）才用伺服器時間減掉延遲估算
            val t = cc.huhm.yotaipei.radioProgramTimeMs() ?: (nowMillis() + serverOffset - (radioLatencyMs() ?: 8_000L))
            val seg = seen.lastOrNull { (isoToMillis(it.startAt) ?: Long.MAX_VALUE) <= t } ?: app.radioSegment
            if (seg != null && seg.id != app.radioSegment?.id) app.radioSegment = seg
            app.radioCaption = currentCue(seg, t)
            delay(if (app.visible) 150 else 2_000)
        }
    }
}

private fun typeLabel(type: String, lang: String): String = when (type) {
    "news" -> "新聞"
    "road" -> "路況"
    "life" -> "生活"
    "promo" -> "推廣"
    "relay" -> "電台直播"
    else -> type
} + if (lang == "en") " · English" else ""

@Composable
fun RadioScreen(app: AppState) {
    val c = Yo.colors
    var data by remember { mutableStateOf<List<UpChannel>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(reload) {
        while (true) {
            try { data = app.api.upopNow().channels; error = null } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { if (data == null) error = app.errorText(e) }
            delay(30_000)
        }
    }
    ScrollPage {
        YoCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Radio, null, Modifier.size(22.dp), tint = c.accent)
                Spacer(Modifier.width(8.dp))
                Text("UPop Radio", style = Yo.type.title, color = c.text)
            }
            Spacer(Modifier.height(4.dp))
            Text(t("24 小時的台灣新聞、科技、路況與生活頻道，還有各家電台直播。", "24/7 Taiwan news, tech, traffic and live stations."), style = Yo.type.small, color = c.textSecondary)
        }
        NowPlayingCard(app)
        when {
            error != null -> ErrorState(error ?: "", onRetry = { error = null; reload++ })
            data == null -> Loading()
            else -> {
                val groups = data!!.groupBy { if (it.officialStream) "relay" else it.lang }
                listOf("zh-TW" to t("中文頻道", "Chinese"), "en" to t("英文頻道", "English"), "relay" to t("電台直播", "Live stations")).forEach { (key, title) ->
                    val list = groups[key].orEmpty()
                    if (list.isEmpty()) return@forEach
                    SectionHeader(title)
                    Column {
                        list.forEach { ch ->
                            val playing = app.radioChannel?.id == ch.id
                            Row(
                                Modifier.fillMaxWidth().clickable { if (playing) app.stopRadio() else app.playRadio(ch) }.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(32.dp).clip(PixelSmall).background(if (playing) c.accent else c.surfaceAlt), contentAlignment = Alignment.Center) {
                                    Icon(if (playing) Icons.Outlined.Stop else Icons.Outlined.PlayArrow, null, Modifier.size(18.dp), tint = if (playing) c.accentText else c.textSecondary)
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(ch.name, style = Yo.type.bodyStrong, color = c.text)
                                    Text(
                                        ch.segment?.title ?: if (ch.officialStream) t("官方直播", "Official live stream") else t("休息中，按下播放就會開始", "Resting — press play to start"),
                                        style = Yo.type.small, color = c.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Tag(typeLabel(ch.type, ch.lang))
                            }
                            Hairline(Modifier.padding(start = 58.dp))
                        }
                    }
                }
            }
        }
        Text(
            t("節目由 UPop Radio 提供。新聞為 AI 改寫，請以原始來源為準；電台直播的聲音版權屬於各電台。", "Provided by UPop Radio. News is rewritten by AI — check the original sources."),
            style = Yo.type.label, color = c.textMuted, modifier = Modifier.padding(horizontal = 16.dp),
        )
        Text(
            t("前往 UPop Radio 網站", "Visit UPop Radio"), style = Yo.type.small, color = c.accent,
            modifier = Modifier.padding(horizontal = 16.dp).clickable { openExternalUrl(UP_OP_HOME) },
        )
    }
}

@Composable
private fun NowPlayingCard(app: AppState) {
    val c = Yo.colors
    val ch = app.radioChannel ?: return
    val seg = app.radioSegment
    YoCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(ch.name, style = Yo.type.bodyStrong, color = c.text, modifier = Modifier.weight(1f))
            Text(
                when (app.radioState) { "playing" -> t("播放中", "Playing"); "buffering" -> t("連線中…", "Connecting…"); "error" -> t("連不上，再按一次試試", "Can't connect"); "paused" -> t("已暫停", "Paused"); else -> "" },
                style = Yo.type.label, color = if (app.radioState == "error") c.bad else c.textMuted,
            )
        }
        Spacer(Modifier.height(8.dp))
        if (seg != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (seg.kind == "news" || seg.kind == "digest" || seg.kind == "replay") { Tag(t("AI 改寫", "AI rewrite")); Spacer(Modifier.width(6.dp)) }
                Text(seg.title, style = Yo.type.small, color = c.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(8.dp))
        }
        Text(
            app.radioCaption ?: seg?.displayText?.takeIf { it.isNotBlank() } ?: if (ch.officialStream) t("正在播放電台直播", "Live radio") else t("頻道剛醒來，新節目大約半分鐘後開始", "The channel is waking up…"),
            style = Yo.type.heading, color = c.text,
        )
        if (seg != null && seg.sources.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(t("原始來源", "Sources"), style = Yo.type.label, color = c.textMuted)
            seg.sources.take(4).forEach { src ->
                Text(src.name.ifBlank { src.url }, style = Yo.type.small, color = c.accent, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.clickable { openExternalUrl(src.url) }.padding(vertical = 2.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // 從通知或耳機按了暫停、或連線失敗：接回現場直播
            if (app.radioState == "paused" || app.radioState == "error") PrimaryButton(t("繼續", "Resume"), { app.playRadio(ch) }, icon = Icons.Outlined.PlayArrow)
            SecondaryButton(t("停止", "Stop"), { app.stopRadio() }, icon = Icons.Outlined.Stop)
            ch.link?.let { l -> SecondaryButton(t("電台官網", "Station site"), { openExternalUrl(l) }) }
        }
        Spacer(Modifier.height(10.dp))
        val at = app.radioSleepAt
        Text(if (at != null) t("睡眠定時：${cc.huhm.yotaipei.clockText(at)} 停止", "Stops at ${cc.huhm.yotaipei.clockText(at)}") else t("睡眠定時", "Sleep timer"), style = Yo.type.label, color = c.textMuted)
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(15, 30, 60).forEach { m -> cc.huhm.yotaipei.ui.Chip(t("$m 分", "$m min"), false, { app.radioSleepAt = nowMillis() + m * 60_000L }) }
            if (at != null) cc.huhm.yotaipei.ui.Chip(t("取消", "Off"), false, { app.radioSleepAt = null })
        }
    }
}

/** 其他頁面底部的迷你播放列 */
@Composable
fun RadioMiniBar(app: AppState, modifier: Modifier = Modifier) {
    val c = Yo.colors
    val ch = app.radioChannel ?: return
    Row(
        modifier.fillMaxWidth().clip(PixelCard).background(c.surface).clickable { app.navigate(Route.Radio) }.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Radio, null, Modifier.size(18.dp), tint = c.accent)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(ch.name, style = Yo.type.label, color = c.textMuted, maxLines = 1)
            Text(app.radioCaption ?: app.radioSegment?.title ?: ch.name, style = Yo.type.small, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.size(32.dp).clickable { app.stopRadio() }, contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Close, t("關閉電台", "Stop radio"), Modifier.size(18.dp), tint = c.textSecondary)
        }
    }
}
