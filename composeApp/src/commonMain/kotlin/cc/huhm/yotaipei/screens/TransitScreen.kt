@file:OptIn(ExperimentalLayoutApi::class)

package cc.huhm.yotaipei

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.coroutines.cancellation.CancellationException

// ======================================================================
//  即時交通：台北捷運、公車預估到站、YouBike 2.0 像素電力格
// ======================================================================

class TransitModel(private val app: AppState) {
    var mode by mutableStateOf(0) // 0 捷運 1 公車 2 YouBike
    var metro by mutableStateOf<MetroResponse?>(null)
    var metroError by mutableStateOf<String?>(null)
    var lineFilter by mutableStateOf<String?>(null)

    var busRoute by mutableStateOf("307")
    var bus by mutableStateOf<BusResponse?>(null)
    var busError by mutableStateOf<String?>(null)
    var busLoading by mutableStateOf(false)
    var busDirection by mutableStateOf(0)

    var bikeDistrict by mutableStateOf("zhongzheng")
    var bikeQuery by mutableStateOf("")
    var bikes by mutableStateOf<YouBikeResponse?>(null)
    var bikeError by mutableStateOf<String?>(null)
    var bikeLoading by mutableStateOf(false)
    var bikeSortByAvailable by mutableStateOf(true)

    fun loadMetro() {
        app.launch {
            try {
                metro = app.api.metro()
                metroError = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                metroError = app.errorText(e)
            }
        }
    }

    fun loadBus() {
        val route = busRoute.trim()
        if (route.isEmpty()) return
        busLoading = true
        app.launch {
            try {
                bus = app.api.bus(route)
                busError = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                busError = app.errorText(e)
            } finally {
                busLoading = false
            }
        }
    }

    fun loadBikes() {
        bikeLoading = true
        app.launch {
            try {
                bikes = app.api.youbike(bikeDistrict, bikeQuery.trim().ifEmpty { null })
                bikeError = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                bikeError = app.errorText(e)
            } finally {
                bikeLoading = false
            }
        }
    }
}

@Composable
fun TransitScreen(app: AppState, wide: Boolean) {
    val m = app.transit
    val s = Yo.s
    // 每 30 秒自動更新目前頁籤
    LaunchedEffect(m.mode) {
        while (true) {
            when (m.mode) {
                0 -> m.loadMetro()
                1 -> if (m.bus != null) m.loadBus()
                else -> m.loadBikes()
            }
            delay(30_000)
        }
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Column(Modifier.widthIn(max = 860.dp).fillMaxWidth()) {
                PixelTabs(listOf(s.metro, s.bus, s.youbike), m.mode, { m.mode = it })
                Spacer(Modifier.height(4.dp))
                Text(s.autoRefresh, style = Yo.type.label, color = Yo.colors.textMuted)
            }
        }
        when (m.mode) {
            0 -> metroSection(app)
            1 -> busSection(app)
            else -> bikeSection(app)
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.metroSection(app: AppState) {
    val m = app.transit
    val data = m.metro
    item {
        Column(Modifier.widthIn(max = 860.dp).fillMaxWidth()) {
            val s = Yo.s
            val c = Yo.colors
            val lang = Yo.lang
            SectionHeader(s.metroLines, icon = PixelIcons.Train, action = { PixelIconButton(PixelIcons.Refresh, { m.loadMetro() }, size = 34.dp) })
            val err = m.metroError
            if (err != null) ErrorBox(err, onRetry = { m.loadMetro() })
            val lines = data?.lines ?: app.meta?.metroLines?.map { MetroLine(it.id, it.nameZh, it.nameEn, it.color) }.orEmpty()
            if (data == null && err == null) LoadingBox()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                lines.forEach { line ->
                    val lc = MetroColors.forLine(line.id)
                    PixelPanel(Modifier.widthIn(min = 150.dp), padding = PaddingValues(8.dp), onClick = { m.lineFilter = if (m.lineFilter == line.id) null else line.id }, fill = if (m.lineFilter == line.id) c.surfaceAlt else c.surface) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(width = 10.dp, height = 36.dp).background(lc))
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(line.id, style = Yo.type.display, color = lc)
                                    Spacer(Modifier.width(6.dp))
                                    Text(localized(line.nameZh, line.nameEn, lang), style = Yo.type.bodySmall, color = c.text)
                                }
                                val statusColor = when (line.status) {
                                    "normal" -> c.success
                                    "alert" -> c.danger
                                    else -> c.textMuted
                                }
                                Text(s.lineStatus(line.status), style = Yo.type.label, color = statusColor)
                            }
                        }
                    }
                }
            }
            val alertMsgs = lines.filter { it.status == "alert" }
            alertMsgs.forEach { line ->
                Spacer(Modifier.height(6.dp))
                PixelPanel(Modifier.fillMaxWidth(), fill = c.surfaceAlt, padding = PaddingValues(8.dp)) {
                    Text("${line.id} · ${localized(line.messageZh.orEmpty(), line.messageEn.orEmpty(), lang)}", style = Yo.type.bodySmall, color = c.danger)
                }
            }
            val msg = localizedOrNull(data?.messageZh, data?.messageEn, lang)
            if (msg != null) {
                Spacer(Modifier.height(6.dp))
                MascotBubble(msg)
            }
            Spacer(Modifier.height(8.dp))
            SectionHeader(s.liveTrains, icon = PixelIcons.Clock)
        }
    }
    val board = data?.board.orEmpty().filter { m.lineFilter == null || it.lineId == m.lineFilter }
    if (data != null && board.isEmpty()) item { EmptyBox(Yo.s.noLiveTrains) }
    items(board.take(120)) { b ->
        val c = Yo.colors
        val lang = Yo.lang
        Row(
            Modifier.widthIn(max = 860.dp).fillMaxWidth().background(c.surface).padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(width = 6.dp, height = 28.dp).background(MetroColors.forLine(b.lineId)))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(localized(b.stationZh, b.stationEn, lang), style = Yo.type.body, color = c.text)
                Text("${Yo.s.toward} ${localized(b.destinationZh, b.destinationEn, lang)}", style = Yo.type.label, color = c.textMuted)
            }
            Text(
                when (val eta = b.etaMin) {
                    null -> "--"
                    0 -> Yo.s.arriving
                    else -> Yo.s.minutesShort(eta ?: 0)
                },
                style = Yo.type.mono,
                color = if (b.etaMin == 0) c.accent else c.text,
            )
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.busSection(app: AppState) {
    val m = app.transit
    item {
        Column(Modifier.widthIn(max = 860.dp).fillMaxWidth()) {
            val s = Yo.s
            val c = Yo.colors
            val lang = Yo.lang
            SectionHeader(s.busEta, icon = PixelIcons.Bus)
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelTextField(m.busRoute, { m.busRoute = it }, modifier = Modifier.weight(1f), placeholder = s.busRouteHint, imeAction = ImeAction.Search, onImeAction = { m.loadBus() }, leadingIcon = PixelIcons.Search, maxLength = 20)
                Spacer(Modifier.width(8.dp))
                PixelButton(s.search, { m.loadBus() }, small = true, enabled = !m.busLoading)
            }
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("307", "262", "299", "紅30", "285", "棕9").forEach { r ->
                    PixelChip(r, m.busRoute == r, { m.busRoute = r; m.loadBus() }, color = c.primary)
                }
            }
            val err = m.busError
            if (err != null) {
                Spacer(Modifier.height(6.dp))
                ErrorBox(err, onRetry = { m.loadBus() })
            }
            if (m.busLoading && m.bus == null) LoadingBox()
            val data = m.bus
            val msg = localizedOrNull(data?.messageZh, data?.messageEn, lang)
            if (msg != null) {
                Spacer(Modifier.height(6.dp))
                MascotBubble(msg)
            }
            if (data != null && data.items.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                val dirs = data.items.map { it.direction }.distinct().sorted()
                if (dirs.size > 1) {
                    PixelTabs(dirs.map { s.direction(it) }, dirs.indexOf(m.busDirection).coerceAtLeast(0), { m.busDirection = dirs[it] })
                }
            }
        }
    }
    val data = m.bus
    val rows = data?.items.orEmpty().filter { it.direction == m.busDirection || data?.items.orEmpty().none { x -> x.direction == m.busDirection } }
    items(rows) { e ->
        val c = Yo.colors
        val s = Yo.s
        val lang = Yo.lang
        Row(
            Modifier.widthIn(max = 860.dp).fillMaxWidth().background(c.surface).padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(10.dp).background(c.primary))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(localized(e.stopZh, e.stopEn, lang), style = Yo.type.body, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val plate = e.plate
                if (plate != null) Text(plate, style = Yo.type.label, color = c.textMuted)
            }
            val eta = e.etaSec
            val (label, color) = when {
                eta == null -> (localized(e.statusZh, e.statusEn, lang).ifBlank { "--" }) to c.textMuted
                eta < 60 -> s.arriving to c.accent
                eta < 180 -> s.minutesShort(eta / 60) to c.warning
                else -> s.minutesShort(eta / 60) to c.text
            }
            Box(Modifier.background(c.border).padding(2.dp).background(c.surfaceAlt).padding(horizontal = 6.dp, vertical = 2.dp)) {
                Text(label, style = Yo.type.mono, color = color)
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.bikeSection(app: AppState) {
    val m = app.transit
    item {
        Column(Modifier.widthIn(max = 860.dp).fillMaxWidth()) {
            val s = Yo.s
            val c = Yo.colors
            val lang = Yo.lang
            SectionHeader(s.youbikeTitle, icon = PixelIcons.Bike, action = { PixelIconButton(PixelIcons.Refresh, { m.loadBikes() }, size = 34.dp) })
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(DISTRICT_IDS) { id -> PixelChip(districtName(id, lang), m.bikeDistrict == id, { m.bikeDistrict = id; m.loadBikes() }, color = c.warning) }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelTextField(m.bikeQuery, { m.bikeQuery = it }, modifier = Modifier.weight(1f), placeholder = s.searchStation, imeAction = ImeAction.Search, onImeAction = { m.loadBikes() }, leadingIcon = PixelIcons.Search, maxLength = 30)
                Spacer(Modifier.width(8.dp))
                PixelChip(s.sortByBikes, m.bikeSortByAvailable, { m.bikeSortByAvailable = !m.bikeSortByAvailable }, color = c.success)
            }
            val err = m.bikeError
            if (err != null) {
                Spacer(Modifier.height(6.dp))
                ErrorBox(err, onRetry = { m.loadBikes() })
            }
            if (m.bikeLoading && m.bikes == null) LoadingBox()
            Spacer(Modifier.height(4.dp))
            Text(s.youbikeLegend, style = Yo.type.label, color = c.textMuted)
        }
    }
    val list = m.bikes?.items.orEmpty().let { l -> if (m.bikeSortByAvailable) l.sortedByDescending { it.rent } else l }
    if (m.bikes != null && list.isEmpty()) item { EmptyBox(Yo.s.noStations) }
    items(list) { st ->
        val c = Yo.colors
        val s = Yo.s
        val lang = Yo.lang
        PixelPanel(Modifier.widthIn(max = 860.dp).fillMaxWidth(), padding = PaddingValues(8.dp), shadowOffset = 3.dp, onClick = {
            if (st.lat != 0.0) openExternalUrl("https://www.google.com/maps/search/?api=1&query=${st.lat},${st.lng}")
        }) {
            Column {
                Text(localized(st.nameZh, st.nameEn, lang), style = Yo.type.body, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(st.addressZh, style = Yo.type.label, color = c.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelIcon(PixelIcons.Bike, size = 14.dp, tint = c.text)
                    Spacer(Modifier.width(4.dp))
                    BatteryBar(st.rent, st.total)
                    Spacer(Modifier.width(6.dp))
                    Text(s.bikesAvailable(st.rent), style = Yo.type.bodySmall, color = c.text, modifier = Modifier.weight(1f))
                    Text(s.docksAvailable(st.ret), style = Yo.type.bodySmall, color = c.textMuted)
                }
            }
        }
    }
}
