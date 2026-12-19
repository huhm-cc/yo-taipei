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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt

// ======================================================================
//  探索首頁：互動像素台北地圖 + 景點 / 美食 / 住宿 / 活動圖鑑
// ======================================================================

class ExploreModel(private val app: AppState) {
    var district by mutableStateOf<String?>(null)
    var category by mutableStateOf("all") // all / attraction / food / stay / event
    var query by mutableStateOf("")
    var indoorOnly by mutableStateOf(false)
    var spots by mutableStateOf<List<Spot>>(emptyList())
    var events by mutableStateOf<List<EventItem>>(emptyList())
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var loadedOnce by mutableStateOf(false)
    private var job: Job? = null
    private var token = 0

    fun load() {
        job?.cancel()
        val my = ++token
        job = app.launch {
            loading = true
            error = null
            try {
                if (category == "event") {
                    events = app.api.events(district).items
                } else {
                    spots = app.api.spots(
                        district = district,
                        category = category.takeIf { it != "all" },
                        q = query.trim().ifEmpty { null },
                        indoor = indoorOnly,
                    ).items
                }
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

    fun selectDistrict(id: String?) {
        district = id
        load()
    }

    fun toggleFavorite(spot: Spot) {
        app.runSafe {
            val r = if (spot.isFavorite) app.api.removeFavorite(spot.id) else app.api.addFavorite(spot.id)
            spots = spots.map { if (it.id == spot.id) it.copy(isFavorite = r.isFavorite) else it }
            app.toast(if (r.isFavorite) app.s.addedToFavorites else app.s.removedFromFavorites)
        }
    }

    fun showIndoorPlan() {
        indoorOnly = true
        category = "attraction"
        load()
    }
}

@Composable
fun ExploreScreen(app: AppState, wide: Boolean) {
    val m = app.explore
    LaunchedEffect(Unit) { if (!m.loadedOnce) m.load() }
    LaunchedEffect(m.query) {
        if (m.loadedOnce) {
            delay(400)
            m.load()
        }
    }
    if (wide) {
        Row(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.width(440.dp).fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
                item { ExploreHeader(app) }
                item { Spacer(Modifier.height(12.dp)); MapSection(app) }
            }
            LazyColumn(Modifier.weight(1f).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { AdBanner(app) }
                item { ExploreFilters(app) }
                exploreResults(app)
            }
        }
    } else {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 0.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { ExploreHeader(app) }
            item { AdBanner(app) }
            item { MapSection(app) }
            item { ExploreFilters(app) }
            exploreResults(app)
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.exploreResults(app: AppState) {
    val m = app.explore
    when {
        m.loading && ((m.category == "event" && m.events.isEmpty()) || (m.category != "event" && m.spots.isEmpty())) -> item { LoadingBox() }
        m.error != null -> item { ErrorBox(m.error ?: "", onRetry = { m.load() }) }
        m.category == "event" -> {
            if (m.events.isEmpty()) item { EmptyBox(Yo.s.noEvents) }
            items(m.events, key = { it.id }) { ev -> EventCard(ev) }
        }
        else -> {
            if (m.spots.isEmpty()) item { EmptyBox(Yo.s.noSpots) }
            items(m.spots, key = { it.id }) { spot ->
                SpotCard(spot, onClick = { app.push(Route.SpotDetail(spot.id)) }, onFavorite = { m.toggleFavorite(spot) })
            }
        }
    }
}

@Composable
private fun ExploreHeader(app: AppState) {
    val s = Yo.s
    val lang = Yo.lang
    val c = Yo.colors
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(500)
            tick++
        }
    }
    Column(Modifier.fillMaxWidth()) {
        PixelSkyline(height = 88.dp, tick = tick)
        Spacer(Modifier.height(8.dp))
        val w = app.weatherFor(app.explore.district)
        val districtLabel = districtName(w?.districtId ?: (app.explore.district ?: "zhongzheng"), lang)
        val greeting = s.greeting(taipeiHour(nowMillis()))
        val weatherLine = if (w != null) {
            s.weatherLine(districtLabel, w.temperature?.roundToInt(), weatherText(w.weatherCode, w.weatherDesc, w.weatherDescEn, lang), w.pop)
        } else s.weatherLoadingLine
        MascotBubble("$greeting $weatherLine")
        val rainy = app.weather?.rainAlert.orEmpty()
        val dismissedRecently = nowMillis() - app.session.rainPromptDismissedAt < 3 * 3600_000L
        if (rainy.isNotEmpty() && !dismissedRecently) {
            Spacer(Modifier.height(8.dp))
            PixelPanel(Modifier.fillMaxWidth(), fill = c.surfaceAlt) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        WeatherAnim("rain", size = 36.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            s.rainPrompt(rainy.take(4).joinToString(if (lang == Lang.ZH) "、" else ", ") { districtName(it, lang) }),
                            style = Yo.type.bodySmall,
                            color = c.text,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PixelButton(s.showIndoor, { app.explore.showIndoorPlan(); app.session.dismissRainPrompt() }, small = true, color = c.success)
                        PixelButton(s.planRainyDay, {
                            app.planner.interests = app.planner.interests + "rainy"
                            app.session.dismissRainPrompt()
                            app.selectTab(Tab.Planner)
                        }, small = true, icon = PixelIcons.Ai)
                        PixelButton(s.noThanks, { app.session.dismissRainPrompt() }, small = true, color = c.surface, contentColor = c.text)
                    }
                }
            }
        }
    }
}

@Composable
private fun MapSection(app: AppState) {
    val s = Yo.s
    val lang = Yo.lang
    val c = Yo.colors
    val m = app.explore
    Column(Modifier.fillMaxWidth()) {
        SectionHeader(s.pixelMapTitle, icon = PixelIcons.Map, action = {
            if (m.district != null) PixelButton(s.allDistricts, { m.selectDistrict(null) }, small = true, color = c.surface, contentColor = c.text)
        })
        PixelPanel(Modifier.fillMaxWidth(), fill = c.surfaceAlt, padding = PaddingValues(6.dp)) {
            TaipeiPixelMap(selected = m.district, onSelect = { m.selectDistrict(it) }, weather = app.weatherMap)
        }
        Spacer(Modifier.height(4.dp))
        Text(s.mapHint, style = Yo.type.label, color = c.textMuted)
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item { PixelChip(s.allDistricts, m.district == null, { m.selectDistrict(null) }) }
            items(DISTRICT_IDS) { id -> PixelChip(districtName(id, lang), m.district == id, { m.selectDistrict(id) }) }
        }
    }
}

@Composable
private fun ExploreFilters(app: AppState) {
    val s = Yo.s
    val c = Yo.colors
    val m = app.explore
    Column(Modifier.fillMaxWidth()) {
        SectionHeader(
            if (m.district == null) s.allTaipei else districtName(m.district ?: "", Yo.lang),
            icon = PixelIcons.Pin,
            action = { PixelIconButton(PixelIcons.Heart, { app.push(Route.Favorites) }, tint = c.accent, size = 36.dp) },
        )
        val cats = listOf("all", "attraction", "food", "stay", "event")
        PixelTabs(cats.map { s.category(it) }, cats.indexOf(m.category).coerceAtLeast(0), { i -> m.category = cats[i]; m.load() })
        if (m.category != "event") {
            Spacer(Modifier.height(8.dp))
            PixelTextField(m.query, { m.query = it }, placeholder = s.searchSpots, leadingIcon = PixelIcons.Search)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelChip(s.rainyBackup, m.indoorOnly, { m.indoorOnly = !m.indoorOnly; m.load() }, color = c.success, icon = PixelIcons.Rain)
                Spacer(Modifier.width(8.dp))
                Text(s.resultsCount(m.spots.size), style = Yo.type.label, color = c.textMuted)
            }
        }
    }
}

@Composable
fun SpotCard(spot: Spot, onClick: () -> Unit, onFavorite: (() -> Unit)?) {
    val c = Yo.colors
    val lang = Yo.lang
    val s = Yo.s
    PixelPanel(Modifier.fillMaxWidth(), onClick = onClick, padding = PaddingValues(10.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.size(56.dp).background(c.surfaceAlt), contentAlignment = Alignment.Center) {
                PixelSprite(PixelArt.forSpotIcon(spot.icon), size = 44.dp)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(localized(spot.nameZh, spot.nameEn, lang), style = Yo.type.title, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PixelTag(districtName(spot.districtId, lang), color = c.surfaceAlt)
                    PixelTag(s.category(spot.category), color = categoryColor(spot.category))
                    if (spot.indoor) PixelTag(s.indoor, color = c.success)
                    spot.tags.filter { it != "indoor" }.take(2).forEach { PixelTag(s.spotTag(it), color = c.surface) }
                }
                Spacer(Modifier.height(4.dp))
                Text(localized(spot.descZh, spot.descEn, lang), style = Yo.type.bodySmall, color = c.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelIcon(PixelIcons.Star, size = 12.dp, tint = c.warning)
                    Spacer(Modifier.width(4.dp))
                    Text(formatOneDecimal(spot.rating), style = Yo.type.displaySmall, color = c.text)
                    if (spot.priceLevel > 0) {
                        Spacer(Modifier.width(8.dp))
                        Text("\$".repeat(spot.priceLevel), style = Yo.type.displaySmall, color = c.success)
                    }
                }
            }
            if (onFavorite != null) {
                Box(Modifier.size(36.dp).clickable(onClick = onFavorite), contentAlignment = Alignment.Center) {
                    PixelIcon(if (spot.isFavorite) PixelIcons.Heart else PixelIcons.HeartOutline, size = 22.dp, tint = c.accent)
                }
            }
        }
    }
}

@Composable
fun categoryColor(category: String): Color = when (category) {
    "food" -> Yo.colors.warning
    "stay" -> Yo.colors.primary
    "event" -> Yo.colors.accent
    else -> Yo.colors.success
}

@Composable
fun EventCard(ev: EventItem) {
    val c = Yo.colors
    val lang = Yo.lang
    PixelPanel(Modifier.fillMaxWidth(), padding = PaddingValues(10.dp)) {
        Row {
            Box(Modifier.size(56.dp).background(c.surfaceAlt), contentAlignment = Alignment.Center) {
                PixelSprite(PixelArt.Lantern, size = 44.dp)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(localized(ev.titleZh, ev.titleEn, lang), style = Yo.type.title, color = c.text)
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelIcon(PixelIcons.Flag, size = 12.dp, tint = c.accent)
                    Spacer(Modifier.width(4.dp))
                    Text("${ev.startDate} ~ ${ev.endDate}", style = Yo.type.mono, color = c.text)
                }
                Text("${districtName(ev.districtId, lang)} · ${localized(ev.venueZh, ev.venueEn, lang)}", style = Yo.type.bodySmall, color = c.textMuted)
                Spacer(Modifier.height(4.dp))
                Text(localized(ev.descZh, ev.descEn, lang), style = Yo.type.bodySmall, color = c.text)
            }
        }
    }
}

// ---------------------------------------------------------------------
//  免費廣告橫幅（輪播）
// ---------------------------------------------------------------------
@Composable
fun AdBanner(app: AppState, modifier: Modifier = Modifier) {
    val s = Yo.s
    val c = Yo.colors
    val ads = app.homeAds
    var index by remember { mutableIntStateOf(0) }
    LaunchedEffect(ads.size) {
        while (ads.size > 1) {
            delay(5000)
            index = (index + 1) % ads.size
        }
    }
    Column(modifier.fillMaxWidth()) {
        if (ads.isEmpty()) {
            PixelPanel(Modifier.fillMaxWidth(), fill = c.surfaceAlt, onClick = { app.push(Route.AdSubmit) }, padding = PaddingValues(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelIcon(PixelIcons.Megaphone, size = 26.dp, tint = c.accent)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.freeAdTitle, style = Yo.type.title, color = c.text)
                        Text(s.freeAdPitch, style = Yo.type.bodySmall, color = c.textMuted)
                    }
                }
            }
        } else {
        val ad = ads[index.coerceIn(0, ads.lastIndex)]
        PixelPanel(Modifier.fillMaxWidth(), fill = c.surface, onClick = { app.openAd(ad) }, padding = PaddingValues(0.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(64.dp).height(76.dp).background(categoryColor(adCategoryAsSpot(ad.category))), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("AD", style = Yo.type.display, color = c.onAccent)
                        Spacer(Modifier.height(4.dp))
                        PixelIcon(PixelIcons.Megaphone, size = 20.dp, tint = c.onAccent)
                    }
                }
                Column(Modifier.weight(1f).padding(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(ad.merchantName, style = Yo.type.bodySmall, color = c.textMuted, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        PixelTag(districtName(ad.districtId, Yo.lang), color = c.surfaceAlt)
                    }
                    Text(ad.headline, style = Yo.type.title, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val offer = ad.offerText
                    if (!offer.isNullOrBlank()) Text(offer, style = Yo.type.bodySmall, color = c.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            ads.indices.forEach { i ->
                Box(Modifier.padding(end = 4.dp).size(if (i == index) 10.dp else 6.dp).background(if (i == index) c.accent else c.textMuted))
            }
            Spacer(Modifier.weight(1f))
            Text(
                s.postFreeAd,
                style = Yo.type.label,
                color = c.primary,
                modifier = Modifier.clickable { app.push(Route.AdSubmit) }.padding(4.dp),
            )
        }
        }
    }
}

fun adCategoryAsSpot(cat: String): String = when (cat) {
    "food" -> "food"
    "stay" -> "stay"
    "event" -> "event"
    else -> "attraction"
}

@Composable
fun AdDetailDialog(app: AppState, ad: Ad) {
    val s = Yo.s
    val c = Yo.colors
    PixelDialogFrame(ad.merchantName, onDismiss = { app.closeDialog() }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PixelTag(s.sponsored, color = c.warning)
            Spacer(Modifier.width(6.dp))
            PixelTag(districtName(ad.districtId, Yo.lang), color = c.surfaceAlt)
            Spacer(Modifier.width(6.dp))
            PixelTag(s.adCategory(ad.category), color = c.surface)
        }
        Spacer(Modifier.height(8.dp))
        val img = ad.imageUrl
        if (!img.isNullOrBlank()) {
            RemoteImage(img, app.api, Modifier.fillMaxWidth().height(160.dp))
            Spacer(Modifier.height(8.dp))
        }
        Text(ad.headline, style = Yo.type.title, color = c.text)
        Spacer(Modifier.height(4.dp))
        Text(ad.description, style = Yo.type.body, color = c.text)
        val offer = ad.offerText
        if (!offer.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            PixelPanel(Modifier.fillMaxWidth(), fill = c.surfaceAlt, padding = PaddingValues(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelIcon(PixelIcons.Ticket, size = 18.dp, tint = c.accent)
                    Spacer(Modifier.width(6.dp))
                    Text(offer, style = Yo.type.body, color = c.accent)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val link = ad.linkUrl
            if (!link.isNullOrBlank()) PixelButton(s.openWebsite, { openExternalUrl(link) }, small = true, icon = PixelIcons.Globe)
            val phone = ad.phone
            if (!phone.isNullOrBlank()) PixelButton(phone, { openExternalUrl("tel:" + phone.filter { it.isDigit() || it == '+' }) }, small = true, color = c.success)
            PixelButton(s.postFreeAd, { app.closeDialog(); app.push(Route.AdSubmit) }, small = true, color = c.surface, contentColor = c.text, icon = PixelIcons.Megaphone)
        }
        Spacer(Modifier.height(6.dp))
        Text(s.adDisclaimer, style = Yo.type.label, color = c.textMuted)
    }
}

// ---------------------------------------------------------------------
//  我的收藏夾
// ---------------------------------------------------------------------
@Composable
fun FavoritesScreen(app: AppState) {
    val s = Yo.s
    var favItems by remember { mutableStateOf<List<Spot>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) {
        error = null
        try {
            favItems = app.api.favorites().items
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            error = app.errorText(e)
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { MascotBubble(s.favoritesIntro) }
        val list = favItems
        when {
            error != null -> item { ErrorBox(error ?: "", onRetry = { reload++ }) }
            list == null -> item { LoadingBox() }
            list.isEmpty() -> item { EmptyBox(s.noFavorites) }
            else -> items(list, key = { it.id }) { spot ->
                SpotCard(spot, onClick = { app.push(Route.SpotDetail(spot.id)) }, onFavorite = {
                    app.runSafe {
                        app.api.removeFavorite(spot.id)
                        favItems = favItems?.filter { it.id != spot.id }
                        app.toast(app.s.removedFromFavorites)
                    }
                })
            }
        }
    }
}
