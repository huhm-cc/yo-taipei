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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.coroutines.cancellation.CancellationException

// ======================================================================
//  AI 智慧行程規劃（NVIDIA Nemotron 3.5 Lightning / 內建規則引擎備援）
// ======================================================================

class PlannerModel(private val app: AppState) {
    var days by mutableStateOf(1)
    var companion by mutableStateOf("solo")
    var interests by mutableStateOf(setOf("heritage", "nightmarket"))
    var generating by mutableStateOf(false)
    var plan by mutableStateOf<Plan?>(null)
    var dayIndex by mutableStateOf(0)
    var error by mutableStateOf<String?>(null)
    var title by mutableStateOf("")
    var editingId by mutableStateOf<String?>(null)
    var saving by mutableStateOf(false)
    var saved by mutableStateOf<List<Itinerary>>(emptyList())
    var savedLoaded by mutableStateOf(false)

    fun toggleInterest(i: String) {
        interests = if (interests.contains(i)) interests - i else interests + i
    }

    fun generate() {
        if (generating) return
        generating = true
        error = null
        app.launch {
            try {
                val p = app.api.generatePlan(PlanRequest(days, companion, interests.toList(), app.session.lang.code))
                plan = p
                dayIndex = 0
                editingId = null
                title = defaultTitle()
                val reason = p.fallbackReason
                if (reason != null) app.toast(reason)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                error = app.errorText(e)
            } finally {
                generating = false
            }
        }
    }

    private fun defaultTitle(): String {
        val s = app.s
        return s.defaultTripTitle(days, s.companion(companion))
    }

    private fun updateDay(dayIdx: Int, transform: (List<PlanItem>) -> List<PlanItem>) {
        val p = plan ?: return
        val newDays = p.days.mapIndexed { i, d ->
            if (i != dayIdx) d else {
                val times = d.items.map { it.time }.sorted()
                val items = transform(d.items)
                // 重新排序後沿用原本的時段
                d.copy(items = items.mapIndexed { k, item -> item.copy(time = times.getOrElse(k) { item.time }) })
            }
        }
        plan = p.copy(days = newDays)
    }

    fun move(dayIdx: Int, itemIdx: Int, delta: Int) = updateDay(dayIdx) { items ->
        val target = itemIdx + delta
        if (target !in items.indices) items else items.toMutableList().also {
            val tmp = it[itemIdx]
            it[itemIdx] = it[target]
            it[target] = tmp
        }
    }

    fun remove(dayIdx: Int, itemIdx: Int) = updateDay(dayIdx) { items -> items.filterIndexed { i, _ -> i != itemIdx } }

    fun replace(dayIdx: Int, itemIdx: Int, spot: Spot) = updateDay(dayIdx) { items ->
        items.mapIndexed { i, item ->
            if (i != itemIdx) item else item.copy(
                spotId = spot.id,
                nameZh = spot.nameZh,
                nameEn = spot.nameEn,
                districtId = spot.districtId,
                category = spot.category,
                indoor = spot.indoor,
                noteZh = "手動替換",
                noteEn = "Replaced manually",
            )
        }
    }

    fun loadSaved() {
        app.launch {
            try {
                saved = app.api.itineraries().items
                savedLoaded = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                savedLoaded = true
            }
        }
    }

    fun save() {
        val p = plan ?: return
        if (saving) return
        saving = true
        app.launch {
            try {
                val t = title.trim().ifEmpty { defaultTitle() }
                val id = editingId
                val result = if (id != null) app.api.updateItinerary(id, UpdateItinerary(t, p))
                else app.api.saveItinerary(SaveItinerary(t, companion, interests.toList(), p))
                editingId = result.id
                saved = listOf(result) + saved.filter { it.id != result.id }
                app.toast(app.s.itinerarySaved)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                app.toast(app.errorText(e))
            } finally {
                saving = false
            }
        }
    }

    fun open(it: Itinerary) {
        plan = it.plan
        title = it.title
        editingId = it.id
        days = it.days.coerceIn(1, 5)
        companion = it.companion
        interests = it.interests.toSet()
        dayIndex = 0
    }

    fun delete(it: Itinerary) {
        app.runSafe {
            app.api.deleteItinerary(it.id)
            saved = saved.filter { x -> x.id != it.id }
            if (editingId == it.id) editingId = null
            app.toast(app.s.deleted)
        }
    }
}

@Composable
fun PlannerScreen(app: AppState, wide: Boolean) {
    val m = app.planner
    val s = Yo.s
    val c = Yo.colors
    val lang = Yo.lang
    LaunchedEffect(Unit) { if (!m.savedLoaded) m.loadSaved() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = if (wide) 980.dp else 760.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // 介紹＋模型狀態
                val features = app.meta?.features
                MascotBubble(s.plannerIntro) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PixelTag(
                            if (features?.ai == true) "NVIDIA ${prettyModel(features?.aiModel.orEmpty())}" else s.ruleEngine,
                            color = if (features?.ai == true) c.success else c.surfaceAlt,
                        )
                    }
                }
                val avgPop = app.weather?.items?.mapNotNull { it.pop }?.takeIf { it.isNotEmpty() }?.average()?.toInt()
                if (avgPop != null && avgPop >= 60) {
                    PixelPanel(Modifier.fillMaxWidth(), fill = c.surfaceAlt, padding = PaddingValues(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            WeatherAnim("rain", size = 32.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(s.plannerRainNotice(avgPop), style = Yo.type.bodySmall, color = c.text)
                        }
                    }
                }
                PixelPanel(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(s.tripDays, style = Yo.type.body, color = c.text, modifier = Modifier.weight(1f))
                            PixelStepper(m.days, { m.days = it }, 1, 5, if (lang == Lang.ZH) " 天" else "d")
                        }
                        Text(s.companionLabel, style = Yo.type.bodySmall, color = c.textMuted)
                        ChoiceChips(listOf("solo", "couple", "family", "friends"), m.companion, { s.companion(it) }, { m.companion = it }, color = c.primary)
                        Text(s.interestsLabel, style = Yo.type.bodySmall, color = c.textMuted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("heritage", "nightmarket", "trail", "rainy", "food", "art", "shopping", "view").forEach { i ->
                                PixelChip(s.interest(i), m.interests.contains(i), { m.toggleInterest(i) }, color = if (i == "rainy") c.success else c.accent)
                            }
                        }
                        PixelButton(
                            if (m.generating) s.generating else s.generatePlan,
                            { m.generate() },
                            modifier = Modifier.fillMaxWidth(),
                            color = c.accent,
                            enabled = !m.generating,
                            icon = PixelIcons.Ai,
                        )
                    }
                }
                val err = m.error
                if (err != null) ErrorBox(err, onRetry = { m.generate() })

                val plan = m.plan
                if (plan != null) PlanView(app, plan)

                SectionHeader(s.myItineraries, icon = PixelIcons.Clock)
                if (m.saved.isEmpty()) Text(s.noItineraries, style = Yo.type.bodySmall, color = c.textMuted)
                m.saved.forEach { itin ->
                    PixelPanel(Modifier.fillMaxWidth(), onClick = { m.open(itin) }, padding = PaddingValues(10.dp), fill = if (m.editingId == itin.id) c.surfaceAlt else c.surface) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PixelSprite(if (itin.source == "nvidia") PixelArt.Tower101 else PixelArt.Lantern, size = 32.dp)
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(itin.title, style = Yo.type.body, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${s.daysCount(itin.days)} · ${s.companion(itin.companion)} · ${formatDate(itin.updatedAt)}", style = Yo.type.label, color = c.textMuted)
                            }
                            Box(Modifier.size(36.dp).clickable {
                                app.showDialog {
                                    ConfirmDialog(s.deleteItinerary, s.deleteItineraryConfirm(itin.title), s.delete, onConfirm = { m.delete(itin) }, onDismiss = { app.closeDialog() }, danger = true)
                                }
                            }, contentAlignment = Alignment.Center) {
                                PixelIcon(PixelIcons.Trash, size = 18.dp, tint = c.danger)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
        if (m.generating) {
            Box(Modifier.fillMaxSize().background(c.scrim), contentAlignment = Alignment.Center) {
                PixelPanel(fill = c.surface) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        LoadingBox(s.aiThinking)
                        Text(s.aiThinkingHint, style = Yo.type.label, color = c.textMuted)
                    }
                }
            }
        }
    }
}

private fun prettyModel(model: String): String =
    model.substringAfter('/').replace("-", " ").split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercaseChar() } }

@Composable
private fun PlanView(app: AppState, plan: Plan) {
    val m = app.planner
    val s = Yo.s
    val c = Yo.colors
    val lang = Yo.lang
    PixelPanel(Modifier.fillMaxWidth(), fill = c.surface) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.yourPlan, style = Yo.type.title, color = c.text, modifier = Modifier.weight(1f))
                PixelTag(if (plan.source == "nvidia") "AI · Nemotron" else s.ruleEngine, color = if (plan.source == "nvidia") c.success else c.surfaceAlt)
            }
            val summary = localized(plan.summaryZh, plan.summaryEn, lang)
            if (summary.isNotBlank()) Text(summary, style = Yo.type.bodySmall, color = c.textMuted)
            if (plan.days.size > 1) {
                PixelTabs(plan.days.map { s.dayN(it.day) }, m.dayIndex.coerceIn(0, plan.days.lastIndex), { m.dayIndex = it })
            }
            val dayIdx = m.dayIndex.coerceIn(0, (plan.days.size - 1).coerceAtLeast(0))
            val day = plan.days.getOrNull(dayIdx)
            if (day != null) {
                val dayTitle = localized(day.titleZh, day.titleEn, lang)
                if (dayTitle.isNotBlank()) Text(dayTitle, style = Yo.type.body, color = c.accent)
                day.items.forEachIndexed { idx, item -> TimelineItem(app, dayIdx, idx, item, day.items.size) }
            }
            PixelDivider()
            PixelTextField(m.title, { m.title = it }, label = s.itineraryName, maxLength = 40)
            PixelButton(if (m.editingId != null) s.updateItinerary else s.saveItinerary, { m.save() }, modifier = Modifier.fillMaxWidth(), enabled = !m.saving, icon = PixelIcons.Check, color = c.success)
        }
    }
}

@Composable
private fun TimelineItem(app: AppState, dayIdx: Int, idx: Int, item: PlanItem, count: Int) {
    val m = app.planner
    val s = Yo.s
    val c = Yo.colors
    val lang = Yo.lang
    Row(Modifier.fillMaxWidth()) {
        // 時間軸
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(64.dp)) {
            Box(Modifier.background(c.border).padding(2.dp).background(c.warning).padding(horizontal = 4.dp, vertical = 2.dp)) {
                Text(item.time, style = Yo.type.mono, color = DayColors.text)
            }
            if (idx < count - 1) Box(Modifier.width(4.dp).height(64.dp).background(c.border))
        }
        Spacer(Modifier.width(6.dp))
        PixelPanel(Modifier.weight(1f).padding(bottom = 6.dp), fill = c.surfaceAlt, padding = PaddingValues(8.dp), shadowOffset = 3.dp, onClick = item.spotId?.let { id -> { app.push(Route.SpotDetail(id)) } }) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val sp = app.spotById(item.spotId)
                    PixelSprite(if (sp != null) PixelArt.forSpotIcon(sp.icon) else PixelArt.forCategory(item.category), size = 28.dp)
                    Spacer(Modifier.width(6.dp))
                    Column(Modifier.weight(1f)) {
                        Text(localized(item.nameZh, item.nameEn, lang), style = Yo.type.body, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            buildString {
                                append(districtName(item.districtId, lang))
                                if (item.durationMin > 0) append(" · ").append(s.minutes(item.durationMin))
                                if (item.indoor) append(" · ").append(s.indoor)
                            },
                            style = Yo.type.label,
                            color = c.textMuted,
                        )
                    }
                }
                val note = localized(item.noteZh, item.noteEn, lang)
                if (note.isNotBlank()) Text(note, style = Yo.type.bodySmall, color = c.text)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    MiniAction(PixelIcons.Up, idx > 0) { m.move(dayIdx, idx, -1) }
                    MiniAction(PixelIcons.Down, idx < count - 1) { m.move(dayIdx, idx, 1) }
                    MiniAction(PixelIcons.Swap, true) {
                        app.showDialog { ReplaceSpotDialog(app, dayIdx, idx, item) }
                    }
                    MiniAction(PixelIcons.Trash, count > 1) { m.remove(dayIdx, idx) }
                }
            }
        }
    }
}

@Composable
private fun MiniAction(icon: Sprite, enabled: Boolean, onClick: () -> Unit) {
    PixelIconButton(icon, onClick, size = 30.dp, enabled = enabled)
}

@Composable
private fun ReplaceSpotDialog(app: AppState, dayIdx: Int, idx: Int, item: PlanItem) {
    val s = Yo.s
    val c = Yo.colors
    val lang = Yo.lang
    val used = app.planner.plan?.days?.flatMap { d -> d.items.mapNotNull { it.spotId } }?.toSet().orEmpty()
    val candidates = app.allSpots
        .filter { it.category == item.category && it.id !in used }
        .sortedWith(compareBy<Spot> { if (it.districtId == item.districtId) 0 else 1 }.thenByDescending { it.rating })
        .take(30)
    PixelDialogFrame(s.replaceSpot, onDismiss = { app.closeDialog() }) {
        Text(s.replaceSpotHint, style = Yo.type.bodySmall, color = c.textMuted)
        Spacer(Modifier.height(8.dp))
        if (candidates.isEmpty()) Text(s.noSpots, style = Yo.type.bodySmall, color = c.textMuted)
        candidates.forEach { sp ->
            Row(
                Modifier.fillMaxWidth().clickable {
                    app.planner.replace(dayIdx, idx, sp)
                    app.closeDialog()
                }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PixelSprite(PixelArt.forSpotIcon(sp.icon), size = 28.dp)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(localized(sp.nameZh, sp.nameEn, lang), style = Yo.type.body, color = c.text)
                    Text(districtName(sp.districtId, lang) + if (sp.indoor) " · ${s.indoor}" else "", style = Yo.type.label, color = c.textMuted)
                }
            }
            PixelDivider(color = c.surfaceAlt)
        }
    }
}
