package cc.huhm.yotaipei.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.huhm.yotaipei.AppState
import cc.huhm.yotaipei.Lang
import cc.huhm.yotaipei.Route
import cc.huhm.yotaipei.categoryName
import cc.huhm.yotaipei.data.Place
import cc.huhm.yotaipei.distanceText
import cc.huhm.yotaipei.districtName
import cc.huhm.yotaipei.lang
import cc.huhm.yotaipei.pick
import cc.huhm.yotaipei.relativeTime
import cc.huhm.yotaipei.speak
import cc.huhm.yotaipei.stopSpeaking
import cc.huhm.yotaipei.t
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
import cc.huhm.yotaipei.ui.StatusDot
import cc.huhm.yotaipei.ui.Tag
import cc.huhm.yotaipei.ui.Yo
import cc.huhm.yotaipei.ui.YoCard
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// ---------------- 懶人包 ----------------
@Composable
fun ThemesScreen(app: AppState) {
    val h = rememberLoad(app, "themes") { app.api.themes() }
    val l = lang()
    Loaded(h) { list ->
        LazyColumn(Modifier.fillMaxSize()) {
            items(list.items, key = { it.id }) { th ->
                ListRow(
                    l.pick(th.titleZh, th.titleEn),
                    subtitle = t("${th.count} 個地點", "${th.count} places"),
                    onClick = { app.navigate(Route.PlaceList(th.titleZh, th.titleEn, mapOf("theme" to th.id))) },
                )
                Hairline(Modifier.padding(start = 16.dp))
            }
        }
    }
}

private val WHEEL_SOURCES = listOf(
    Triple("food", "吃什麼", "Eat"),
    Triple("sight", "去哪玩", "Go"),
    Triple("cafes", "咖啡", "Coffee"),
    Triple("rainy", "室內", "Indoor"),
)

private fun wheelParams(src: String): Map<String, String> = when (src) {
    "food" -> mapOf("grp" to "food")
    "sight" -> mapOf("grp" to "sight")
    else -> mapOf("theme" to src)
}

// ---------------- 轉盤 ----------------
@Composable
fun WheelScreen(app: AppState) {
    val l = lang()
    var src by remember { mutableStateOf("food") }
    var seed by remember { mutableStateOf(0) }
    val loc = app.currentLocation()
    val h = rememberLoad(app, src, seed) {
        app.api.randomPlaces(wheelParams(src) + mapOf("count" to "8") + (if (loc != null) mapOf("lat" to loc.first.toString(), "lng" to loc.second.toString(), "radius" to "2000") else emptyMap()))
    }
    val rotation = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<Place?>(null) }
    val c = Yo.colors
    ScrollPage {
        ChipRow(Modifier.padding(top = 8.dp)) {
            WHEEL_SOURCES.forEach { (id, zh, en) -> Chip(l.pick(zh, en), src == id, { src = id; result = null }) }
        }
        Loaded(h) { list ->
            val items = list.items
            if (items.isEmpty()) {
                EmptyState(t("附近沒有合適的地點", "Nothing nearby"))
            } else {
                val n = items.size
                val palette = listOf(c.surfaceAlt, c.surface)
                Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.widthIn(max = 360.dp).fillMaxWidth().aspectRatio(1f)) {
                        Canvas(Modifier.fillMaxSize().rotate(rotation.value)) {
                            val sweep = 360f / n
                            for (i in 0 until n) {
                                drawArc(palette[i % 2], -90f + i * sweep, sweep, true)
                                drawArc(c.line.copy(alpha = 0.3f), -90f + i * sweep, sweep, true, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                            }
                            drawCircle(c.accent, 10.dp.toPx())
                        }
                        // 名稱標籤
                        BoxWithConstraints(Modifier.fillMaxSize().rotate(rotation.value), contentAlignment = Alignment.Center) {
                            val radius = maxWidth * 0.32f
                            items.forEachIndexed { i, p ->
                                val angle = ((-90f + (i + 0.5f) * 360f / n) * PI / 180.0)
                                Text(
                                    placeName(p).take(6),
                                    style = Yo.type.label,
                                    color = c.text,
                                    maxLines = 1,
                                    modifier = Modifier.offset(x = radius * cos(angle).toFloat(), y = radius * sin(angle).toFloat()),
                                )
                            }
                        }
                        // 指針
                        Canvas(Modifier.fillMaxWidth().height(20.dp).align(Alignment.TopCenter)) {
                            val path = Path().apply {
                                moveTo(size.width / 2 - 10.dp.toPx(), 0f)
                                lineTo(size.width / 2 + 10.dp.toPx(), 0f)
                                lineTo(size.width / 2, size.height)
                                close()
                            }
                            drawPath(path, c.accent)
                        }
                    }
                }
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrimaryButton(t("轉一下", "Spin"), {
                        result = null
                        scope.launch {
                            val target = Random.nextInt(n)
                            val sweep = 360f / n
                            val stopAt = 360f * 5 + (360f - (target + 0.5f) * sweep)
                            rotation.snapTo(rotation.value % 360f)
                            rotation.animateTo(rotation.value + stopAt - (rotation.value % 360f), tween(2600, easing = FastOutSlowInEasing))
                            result = items[target]
                        }
                    }, Modifier.weight(1f))
                    SecondaryButton(t("換一批", "Reshuffle"), { seed++; result = null })
                }
                val r = result
                if (r != null) {
                    YoCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), onClick = { app.navigate(Route.PlaceDetail(r.id)) }) {
                        Text(t("就去這裡", "Go here"), style = Yo.type.label, color = c.accent)
                        Text(placeName(r), style = Yo.type.title, color = c.text)
                        Text(
                            listOfNotNull(categoryName(r.category, l), districtName(r.districtId, l), distanceText(r.distanceM, l)).filter { it.isNotEmpty() }.joinToString(" · "),
                            style = Yo.type.small, color = c.textSecondary,
                        )
                    }
                }
            }
        }
    }
}

// ---------------- 抽卡 ----------------
@Composable
fun GachaScreen(app: AppState) {
    val l = lang()
    var src by remember { mutableStateOf("sight") }
    var drawn by remember { mutableStateOf<Place?>(null) }
    var count by remember { mutableStateOf(0) }
    val flip = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val c = Yo.colors
    ScrollPage {
        ChipRow(Modifier.padding(top = 8.dp)) {
            WHEEL_SOURCES.forEach { (id, zh, en) -> Chip(l.pick(zh, en), src == id, { src = id; drawn = null }) }
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 32.dp), contentAlignment = Alignment.Center) {
            val p = drawn
            Column(
                Modifier
                    .widthIn(max = 320.dp)
                    .fillMaxWidth()
                    .aspectRatio(0.68f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (p == null) c.text else c.surface)
                    .border(1.dp, c.line, RoundedCornerShape(20.dp))
                    .padding(24.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                if (p == null) {
                    Text(t("下一站", "Next stop"), style = Yo.type.label, color = c.bg.copy(alpha = 0.7f))
                    Text(t("抽一張\n決定接下來\n去哪裡", "Draw a card\nto pick\nwhere next"), style = Yo.type.display, color = c.bg)
                    Text("#${count + 1}", style = Yo.type.label, color = c.bg.copy(alpha = 0.6f))
                } else {
                    Column {
                        Text(categoryName(p.category, l), style = Yo.type.label, color = c.accent)
                        Spacer(Modifier.height(8.dp))
                        Text(placeName(p), style = Yo.type.display, color = c.text, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    Text(l.pick(p.descZh, p.descEn).ifBlank { p.address ?: "" }, style = Yo.type.small, color = c.textSecondary, maxLines = 5, overflow = TextOverflow.Ellipsis)
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusDot(p.openNow)
                            Spacer(Modifier.width(6.dp))
                            Text(listOfNotNull(districtName(p.districtId, l), distanceText(p.distanceM, l)).filter { it.isNotEmpty() }.joinToString(" · "), style = Yo.type.small, color = c.textMuted)
                        }
                    }
                }
            }
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton(if (drawn == null) t("抽卡", "Draw") else t("再抽一張", "Draw again"), {
                app.act {
                    val loc = app.currentLocation()
                    val r = app.api.randomPlaces(wheelParams(src) + mapOf("count" to "1") + (if (loc != null) mapOf("lat" to loc.first.toString(), "lng" to loc.second.toString(), "radius" to "3000") else emptyMap()))
                    flip.snapTo(0f)
                    drawn = r.items.firstOrNull()
                    count++
                    scope.launch { flip.animateTo(1f, tween(300)) }
                    if (drawn == null) app.toast(app.tr("附近沒有合適的地點", "Nothing nearby"))
                }
            }, Modifier.weight(1f))
            drawn?.let { p -> SecondaryButton(t("看詳情", "Details"), { app.navigate(Route.PlaceDetail(p.id)) }) }
        }
    }
}

// ---------------- 城市誌 ----------------
@Composable
fun MagazineScreen(app: AppState) {
    val h = rememberLoad(app, "mag") { app.api.magazine() }
    val l = lang()
    val c = Yo.colors
    Loaded(h) { list ->
        LazyColumn(Modifier.fillMaxSize()) {
            items(list.items, key = { it.id }) { a ->
                Column(Modifier.fillMaxWidth().clickable { app.navigate(Route.Article(a.id)) }.padding(16.dp)) {
                    Text(districtName(a.district, l), style = Yo.type.label, color = c.textMuted)
                    Text(l.pick(a.titleZh, a.titleEn), style = Yo.type.title, color = c.text)
                    Spacer(Modifier.height(4.dp))
                    Text(l.pick(a.excerptZh, a.excerptEn) + "…", style = Yo.type.small, color = c.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Hairline(Modifier.padding(start = 16.dp))
            }
        }
    }
}

@Composable
fun ArticleScreen(app: AppState, id: String) {
    val h = rememberLoad(app, id) { app.api.article(id) }
    val l = lang()
    val c = Yo.colors
    var speaking by remember { mutableStateOf(false) }
    DisposableEffect(id) { onDispose { stopSpeaking() } }
    Loaded(h) { a ->
        val body = l.pick(a.bodyZh, a.bodyEn)
        ScrollPage {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(districtName(a.district, l), style = Yo.type.label, color = c.textMuted)
                Text(l.pick(a.titleZh, a.titleEn), style = Yo.type.display, color = c.text)
            }
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(if (speaking) t("停止", "Stop") else t("語音導覽", "Listen"), {
                    if (speaking) { stopSpeaking(); speaking = false } else {
                        speak(l.pick(a.titleZh, a.titleEn) + "。" + body, if (l == Lang.ZH) "zh-TW" else "en-US"); speaking = true
                    }
                }, icon = if (speaking) Icons.Outlined.Stop else Icons.AutoMirrored.Outlined.VolumeUp)
                SecondaryButton(t("地圖", "Map"), { openMap(a.lat, a.lng, l.pick(a.titleZh, a.titleEn)) })
            }
            Text(body, style = Yo.type.body.copy(lineHeight = Yo.type.body.lineHeight * 1.15f), color = c.text, modifier = Modifier.padding(horizontal = 16.dp))
            if (a.places.isNotEmpty()) {
                SectionHeader(t("文中提到", "Places in this story"))
                Column { a.places.forEach { PlaceRow(app, it); Hairline(Modifier.padding(start = 16.dp)) } }
            }
        }
    }
}

// ---------------- 夜市 ----------------
@Composable
fun NightMarketsScreen(app: AppState) {
    val loc = app.currentLocation()
    val h = rememberLoad(app, "nm", loc) { app.api.nightMarkets(loc?.first, loc?.second) }
    val l = lang()
    Loaded(h) { list ->
        LazyColumn(Modifier.fillMaxSize()) {
            items(list.items, key = { it.id }) { m ->
                ListRow(
                    l.pick(m.nameZh, m.nameEn),
                    subtitle = listOfNotNull(m.hours, m.mrt, distanceText(m.distanceM, l), t("${m.stallCount} 攤", "${m.stallCount} stalls")).joinToString(" · "),
                    onClick = { app.navigate(Route.NightMarket(m.id)) },
                )
                Hairline(Modifier.padding(start = 16.dp))
            }
        }
    }
}

@Composable
fun NightMarketScreen(app: AppState, id: String) {
    var version by remember { mutableStateOf(0) }
    val h = rememberLoad(app, id, version) { app.api.nightMarket(id) }
    val l = lang()
    val c = Yo.colors
    Loaded(h) { d ->
        val m = d.market
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Column(Modifier.padding(16.dp)) {
                    Text(l.pick(m.nameZh, m.nameEn), style = Yo.type.display, color = c.text)
                    Text(listOf(m.hours, m.mrt).joinToString(" · "), style = Yo.type.small, color = c.textSecondary)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton(t("地圖", "Map"), { openMap(m.lat, m.lng, m.nameZh) })
                        SecondaryButton(t("新增攤位", "Add a stall"), { app.dialog = { AddStallDialog(app, m.id) { version++ } } })
                    }
                }
            }
            if (d.hotspots.isNotEmpty()) item {
                YoCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    Text(t("排隊熱區", "Queue hotspots"), style = Yo.type.label, color = c.accent)
                    Text(d.hotspots.joinToString("、") { it.name }, style = Yo.type.body, color = c.text)
                    Text(t("近兩小時回報排很久", "Long queues reported in the last 2 hours"), style = Yo.type.small, color = c.textMuted)
                }
                Spacer(Modifier.height(8.dp))
            }
            item { SectionHeader(t("必吃攤位", "Must-eat stalls")) }
            if (d.stalls.isEmpty()) item { EmptyState(t("還沒有攤位資料，新增第一個吧", "No stalls yet — add the first one")) }
            items(d.stalls, key = { it.id }) { s ->
                Column(Modifier.fillMaxWidth().clickable { app.navigate(Route.PlaceDetail(s.id)) }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(placeName(s), style = Yo.type.bodyStrong, color = c.text, modifier = Modifier.weight(1f))
                        val st = s.status
                        if (st?.queue == "long") Tag(t("排很久", "Long queue"), tone = c.warn)
                        if (st?.queue == "short") Tag(t("不用排", "No queue"), tone = c.good)
                    }
                    if (s.descZh.isNotBlank()) Text(s.descZh, style = Yo.type.small, color = c.textSecondary)
                    val st = s.status
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(st?.openToday)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when (st?.openToday) {
                                true -> t("今天有人回報有開", "Reported open today")
                                false -> t("今天有人回報沒開", "Reported closed today")
                                null -> t("今天還沒有回報", "No reports today")
                            } + (st?.lastAt?.let { " · " + relativeTime(it, l) } ?: ""),
                            style = Yo.type.small, color = c.textMuted,
                        )
                    }
                }
                Hairline(Modifier.padding(start = 16.dp))
            }
        }
    }
}

@Composable
private fun AddStallDialog(app: AppState, marketId: String, onDone: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    DialogFrame(t("新增攤位", "Add a stall"), { app.dialog = null }) {
        Field(name, { name = it.take(60) }, t("攤名", "Stall name"))
        Spacer(Modifier.height(8.dp))
        Field(note, { note = it.take(120) }, t("招牌品項", "Signature item"))
        Spacer(Modifier.height(12.dp))
        PrimaryButton(t("新增", "Add"), {
            app.act {
                app.api.addPlace(name.trim(), marketId, note.trim().ifEmpty { null })
                app.dialog = null
                onDone()
                app.toast(app.tr("已新增", "Added"))
            }
        }, Modifier.fillMaxWidth(), enabled = name.trim().length >= 2)
    }
}

// ---------------- 雨天改道 ----------------
@Composable
fun RainScreen(app: AppState) {
    val loc = app.currentLocation()
    val h = rememberLoad(app, "rain", loc) { app.api.rain(loc?.first, loc?.second) }
    val l = lang()
    val c = Yo.colors
    Loaded(h) { r ->
        LazyColumn(Modifier.fillMaxSize()) {
            item { SectionHeader(t("不淋雨的路線", "Stay dry routes"), Modifier.padding(top = 12.dp)) }
            items(r.shelters, key = { it.id }) { s ->
                ListRow(
                    l.pick(s.nameZh, s.nameEn),
                    subtitle = l.pick(s.noteZh, s.noteEn) + (distanceText(s.distanceM, l)?.let { " · $it" } ?: ""),
                    onClick = { openMap(s.lat, s.lng, s.nameZh) },
                    trailing = { Tag(when (s.kind) { "underground" -> t("地下街", "Underground"); "skywalk" -> t("空橋", "Skywalk"); else -> t("商場", "Mall") }) },
                )
                Hairline(Modifier.padding(start = 16.dp))
            }
            item {
                Text(
                    t("沿街的騎樓多半相連，過馬路時留意積水與車輛。", "Arcade sidewalks (qilou) are mostly connected — watch for puddles and traffic when crossing."),
                    style = Yo.type.small, color = c.textMuted, modifier = Modifier.padding(16.dp),
                )
            }
            item { SectionHeader(t("附近室內去處", "Indoor places nearby")) }
            items(r.places, key = { "rp-" + it.id }) { p ->
                PlaceRow(app, p)
                Hairline(Modifier.padding(start = 16.dp))
            }
        }
    }
}
