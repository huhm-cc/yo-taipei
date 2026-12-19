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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.coroutines.cancellation.CancellationException

@Composable
fun SpotDetailScreen(app: AppState, id: String) {
    val s = Yo.s
    val c = Yo.colors
    val lang = Yo.lang
    var spot by remember(id) { mutableStateOf<Spot?>(null) }
    var related by remember(id) { mutableStateOf<List<Post>>(emptyList()) }
    var error by remember(id) { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(id, reload) {
        error = null
        try {
            spot = app.api.spot(id)
            related = app.api.posts(spot = id).items.take(5)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            error = app.errorText(e)
        }
    }

    val sp = spot
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 760.dp).fillMaxWidth()) {
            when {
                error != null -> ErrorBox(error ?: "", onRetry = { reload++ })
                sp == null -> LoadingBox()
                else -> {
                    // 頂部圖鑑卡
                    PixelPanel(Modifier.fillMaxWidth(), fill = c.surfaceAlt, padding = PaddingValues(0.dp)) {
                        Column {
                            Box(
                                Modifier.fillMaxWidth().height(150.dp).ditherBackground(categoryColor(sp.category), c.border.copy(alpha = 0.18f), 3.dp, 5),
                                contentAlignment = Alignment.Center,
                            ) {
                                PixelSprite(PixelArt.forSpotIcon(sp.icon), size = 112.dp)
                            }
                            Column(Modifier.padding(12.dp)) {
                                Text(localized(sp.nameZh, sp.nameEn, lang), style = Yo.type.headline, color = c.text)
                                if (lang == Lang.ZH) Text(sp.nameEn, style = Yo.type.bodySmall, color = c.textMuted)
                                else Text(sp.nameZh, style = Yo.type.bodySmall, color = c.textMuted)
                                Spacer(Modifier.height(6.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    PixelTag(districtName(sp.districtId, lang), color = c.surface)
                                    PixelTag(s.category(sp.category), color = categoryColor(sp.category))
                                    if (sp.indoor) PixelTag(s.indoor, color = c.success)
                                    sp.tags.filter { it != "indoor" }.forEach { PixelTag(s.spotTag(it), color = c.surface) }
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    PixelIcon(PixelIcons.Star, size = 14.dp, tint = c.warning)
                                    Spacer(Modifier.width(4.dp))
                                    Text(formatOneDecimal(sp.rating), style = Yo.type.display, color = c.text)
                                    Spacer(Modifier.width(12.dp))
                                    val st = sp.stats
                                    if (st != null) Text(s.spotStats(st.checkins, st.favorites, st.posts), style = Yo.type.label, color = c.textMuted)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    // 動作列
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PixelButton(
                            if (sp.isFavorite) s.favorited else s.addFavorite,
                            {
                                app.runSafe {
                                    val r = if (sp.isFavorite) app.api.removeFavorite(sp.id) else app.api.addFavorite(sp.id)
                                    spot = sp.copy(isFavorite = r.isFavorite)
                                    app.explore.spots = app.explore.spots.map { if (it.id == sp.id) it.copy(isFavorite = r.isFavorite) else it }
                                    app.toast(if (r.isFavorite) app.s.addedToFavorites else app.s.removedFromFavorites)
                                }
                            },
                            color = if (sp.isFavorite) c.accent else c.surface,
                            contentColor = if (sp.isFavorite) c.onAccent else c.text,
                            icon = if (sp.isFavorite) PixelIcons.Heart else PixelIcons.HeartOutline,
                            small = true,
                        )
                        PixelButton(
                            if (sp.checkedIn) s.checkedInToday else s.checkIn,
                            {
                                if (busy) return@PixelButton
                                busy = true
                                app.runSafe {
                                    try {
                                        val r = app.api.checkin(sp.id)
                                        spot = sp.copy(checkedIn = true)
                                        if (r.alreadyToday) app.toast(app.s.alreadyCheckedIn)
                                        else app.toast(app.s.checkInSuccess)
                                        val badge = r.badgeUnlocked
                                        if (badge != null) app.celebrateBadge(badge)
                                    } finally {
                                        busy = false
                                    }
                                }
                            },
                            color = c.success,
                            icon = PixelIcons.Check,
                            small = true,
                            enabled = !sp.checkedIn,
                        )
                        PixelButton(s.writePost, { app.push(Route.ComposePost(sp.id, sp.districtId)) }, small = true, icon = PixelIcons.Feed)
                        if (sp.lat != null && sp.lng != null) {
                            PixelButton(s.openMap, { openExternalUrl("https://www.google.com/maps/search/?api=1&query=${sp.lat},${sp.lng}") }, small = true, color = c.warning, contentColor = c.text, icon = PixelIcons.Map)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    PixelPanel(Modifier.fillMaxWidth()) {
                        Column {
                            Text(localized(sp.descZh, sp.descEn, lang), style = Yo.type.body, color = c.text)
                            Spacer(Modifier.height(8.dp))
                            PixelDivider()
                            Spacer(Modifier.height(6.dp))
                            KeyValueRow(PixelIcons.Pin, s.address, localized(sp.addressZh, sp.addressEn, lang))
                            KeyValueRow(PixelIcons.Clock, s.openingHours, localized(sp.hoursZh, sp.hoursEn, lang))
                            KeyValueRow(PixelIcons.Train, s.transport, localized(sp.transportZh, sp.transportEn, lang))
                            Spacer(Modifier.height(4.dp))
                            Text(s.hoursDisclaimer, style = Yo.type.label, color = c.textMuted)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    // 當地天氣
                    val w = app.weatherFor(sp.districtId)
                    if (w != null) {
                        PixelPanel(Modifier.fillMaxWidth(), fill = c.surfaceAlt, onClick = { app.push(Route.WeatherDetail(sp.districtId)) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                WeatherAnim(w.category, size = 44.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(s.weatherNow(districtName(sp.districtId, lang)), style = Yo.type.bodySmall, color = c.textMuted)
                                    Text(weatherText(w.weatherCode, w.weatherDesc, w.weatherDescEn, lang), style = Yo.type.body, color = c.text)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(formatTemp(w.temperature), style = Yo.type.display, color = c.text)
                                    Text(s.popShort(w.pop), style = Yo.type.label, color = c.textMuted)
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    SectionHeader(s.relatedPosts, icon = PixelIcons.Feed)
                    if (related.isEmpty()) {
                        Text(s.noRelatedPosts, style = Yo.type.bodySmall, color = c.textMuted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(8.dp))
                    }
                    related.forEach { p ->
                        PostCard(app, p, onOpen = { app.push(Route.PostDetail(p.id)) }, onLike = {
                            app.runSafe {
                                val r = app.api.toggleLike(p.id)
                                related = related.map { if (it.id == p.id) it.copy(liked = r.liked, likeCount = r.likeCount) else it }
                            }
                        })
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}
