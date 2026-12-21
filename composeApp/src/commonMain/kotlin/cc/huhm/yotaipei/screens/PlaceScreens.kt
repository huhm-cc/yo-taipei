package cc.huhm.yotaipei.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cc.huhm.yotaipei.AppState
import cc.huhm.yotaipei.Lang
import cc.huhm.yotaipei.Route
import cc.huhm.yotaipei.budgetText
import cc.huhm.yotaipei.categoryName
import cc.huhm.yotaipei.data.PlaceDetail
import cc.huhm.yotaipei.data.ReportSummary
import cc.huhm.yotaipei.dateText
import cc.huhm.yotaipei.distanceText
import cc.huhm.yotaipei.districtName
import cc.huhm.yotaipei.lang
import cc.huhm.yotaipei.openExternalUrl
import cc.huhm.yotaipei.pick
import cc.huhm.yotaipei.relativeTime
import cc.huhm.yotaipei.shareText
import cc.huhm.yotaipei.speak
import cc.huhm.yotaipei.stopSpeaking
import cc.huhm.yotaipei.t
import cc.huhm.yotaipei.tagName
import cc.huhm.yotaipei.ui.Chip
import cc.huhm.yotaipei.ui.DialogFrame
import cc.huhm.yotaipei.ui.Field
import cc.huhm.yotaipei.ui.Hairline
import cc.huhm.yotaipei.ui.KeyValue
import cc.huhm.yotaipei.ui.LineBadge
import cc.huhm.yotaipei.ui.PrimaryButton
import cc.huhm.yotaipei.ui.SecondaryButton
import cc.huhm.yotaipei.ui.SectionHeader
import cc.huhm.yotaipei.ui.StatusDot
import cc.huhm.yotaipei.ui.Tag
import cc.huhm.yotaipei.ui.Yo
import cc.huhm.yotaipei.ui.YoCard

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaceDetailScreen(app: AppState, id: String) {
    val loc = app.currentLocation()
    val h = rememberLoad(app, id) { app.api.place(id, loc?.first, loc?.second) }
    var favorite by remember(id) { mutableStateOf<Boolean?>(null) }
    var reports by remember(id) { mutableStateOf<ReportSummary?>(null) }
    var speaking by remember { mutableStateOf(false) }
    Loaded(h) { d: PlaceDetail ->
        val p = d.place
        val c = Yo.colors
        val l = lang()
        val fav = favorite ?: d.favorite
        val rep = reports ?: d.reports
        ScrollPage {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                if (p.closed) {
                    Text(t("這家店已歇業，不會再出現在清單和地圖上", "This place has closed for good"), style = Yo.type.small, color = c.bad)
                    Spacer(Modifier.height(4.dp))
                }
                Text(placeName(p), style = Yo.type.display, color = c.text)
                if (l == Lang.ZH && !p.nameEn.isNullOrBlank()) Text(p.nameEn, style = Yo.type.small, color = c.textMuted)
                Spacer(Modifier.height(6.dp))
                val meta = listOfNotNull(
                    categoryName(p.category, l), districtName(p.districtId, l).takeIf { it.isNotEmpty() },
                    budgetText(p.budget, l), distanceText(p.distanceM, l),
                ).joinToString(" · ")
                Text(meta, style = Yo.type.small, color = c.textSecondary)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val openToday = rep.openToday
                    val open = if (openToday == false) false else p.openNow
                    StatusDot(open)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        when (open) {
                            true -> t("營業中", "Open now")
                            false -> if (openToday == false) t("今天有人回報沒開", "Reported closed today") else t("目前休息", "Closed now")
                            null -> t("營業時間未知", "Hours unknown")
                        },
                        style = Yo.type.small, color = if (open == true) c.good else c.textSecondary,
                    )
                }
            }
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(if (fav) t("已收藏", "Saved") else t("收藏", "Save"), {
                    app.act { favorite = app.api.favorite(p.id, !fav).favorite }
                }, icon = if (fav) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder)
                SecondaryButton(t("打卡", "Check in"), {
                    app.act {
                        val r = app.api.checkin(p.id, null, null, null)
                        app.toast(if (r.duplicate) app.tr("一小時內已打過卡", "Already checked in this hour") else app.tr("已打卡", "Checked in"))
                    }
                }, icon = Icons.Outlined.Place)
                if (p.lat != null && p.lng != null) PrimaryButton(t("規劃", "Directions"), { app.navigate(Route.Plan(p.id, p.name, p.lat, p.lng)) }, icon = Icons.Outlined.Directions)
                SecondaryButton(t("地圖", "Map"), { openMap(p.lat, p.lng, p.name + " " + (p.address ?: "")) }, icon = Icons.Outlined.Map)
                SecondaryButton(t("分享", "Share"), { shareText("${p.name}\n${p.address ?: ""}\n${mapUrl(p.lat, p.lng, p.name + " " + (p.address ?: ""))}") }, icon = Icons.Outlined.Share)
            }
            val plat = p.lat
            val plng = p.lng
            if (plat != null && plng != null) {
                cc.huhm.yotaipei.ui.PixelMap(
                    app.api, plat, plng,
                    listOf(cc.huhm.yotaipei.ui.MapMarker(p.id, plat, plng, p.name, onClick = { openMap(plat, plng, p.name + " " + (p.address ?: "")) })),
                    Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(200.dp),
                    zoom = 17,
                )
            }
            val desc = l.pick(p.descZh, p.descEn)
            val spokenName = placeName(p)
            if (desc.isNotBlank()) {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text(desc, style = Yo.type.body, color = c.textSecondary)
                    Spacer(Modifier.height(4.dp))
                    SecondaryButton(if (speaking) t("停止朗讀", "Stop") else t("語音導覽", "Listen"), {
                        if (speaking) { stopSpeaking(); speaking = false } else {
                            speak(spokenName + "。" + desc, if (l == Lang.ZH) "zh-TW" else "en-US"); speaking = true
                        }
                    }, icon = Icons.AutoMirrored.Outlined.VolumeUp)
                }
            }
            YoCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                p.address?.let { KeyValue(t("地址", "Address"), if (l == Lang.EN) p.infoText("addressEn") ?: it else it) }
                p.hours?.let { KeyValue(t("營業時間", "Hours"), if (l == Lang.EN) p.infoText("hoursEn") ?: it else it) }
                val transport = if (l == Lang.EN) p.infoText("transportEn") else p.infoText("transportZh")
                if (transport != null) KeyValue(t("交通", "Getting there"), transport)
                p.phone?.let { KeyValue(t("電話", "Phone"), it) }
                p.infoText("rooms")?.let { KeyValue(t("房間數", "Rooms"), it) }
                p.infoText("cuisine")?.let { KeyValue(t("料理", "Cuisine"), it) }
                p.infoText("note")?.let { KeyValue(t("備註", "Note"), it) }
                p.area?.let { KeyValue(t("商圈", "Area"), l.pick(it.nameZh, it.nameEn)) }
                val mrt = p.mrt
                if (mrt != null) {
                    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(t("捷運", "MRT"), style = Yo.type.small, color = c.textMuted, modifier = Modifier.width(88.dp))
                        mrt.lineIds.forEach { LineBadge(it); Spacer(Modifier.width(4.dp)) }
                        Text(l.pick(mrt.nameZh, mrt.nameEn) + " · " + (distanceText(mrt.distanceM, l) ?: ""), style = Yo.type.small, color = c.text)
                    }
                }
            }
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                p.phone?.let { phone -> SecondaryButton(t("撥打", "Call"), { openExternalUrl(telUrl(phone)) }, icon = Icons.Outlined.Phone) }
                p.website?.let { url -> SecondaryButton(t("網站", "Website"), { openExternalUrl(url) }, icon = Icons.Outlined.Language) }
            }
            if (p.tags.isNotEmpty()) {
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    p.tags.forEach { Tag(tagName(it, l)) }
                }
            }
            ReportsSection(app, p.id, rep) { reports = it }
            if (d.threads.isNotEmpty()) {
                SectionHeader(t("大家怎麼說", "What people say"))
                Column {
                    d.threads.forEach { th ->
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Text("${th.displayName} · ${relativeTime(th.createdAt, l)}", style = Yo.type.label, color = c.textMuted)
                            Text(th.content, style = Yo.type.body, color = c.text)
                        }
                        Hairline(Modifier.padding(start = 16.dp))
                    }
                }
            }
            Row(Modifier.padding(horizontal = 16.dp)) {
                PrimaryButton(t("在這裡發串文", "Post about this place"), { app.navigate(Route.Compose(preview = "@place:" + p.name)) }, Modifier.fillMaxWidth())
            }
            Text(
                t("資料來源：", "Source: ") + when (p.source) {
                    "osm" -> "OpenStreetMap"
                    "wikidata" -> "Wikidata"
                    "community" -> t("使用者新增", "Added by users")
                    "link" -> t("使用者分享的地圖連結", "Shared map link")
                    else -> t("遊台北編輯整理", "YoTaipei editors")
                } + (p.checkedAt?.let { t(" · 最後確認 ", " · Last checked ") + cc.huhm.yotaipei.dateText(it) } ?: ""),
                style = Yo.type.label, color = c.textMuted, modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}

private data class ReportKind(val kind: String, val zh: String, val en: String)

private val REPORT_KINDS = listOf(
    ReportKind("open", "今天有開", "Open today"),
    ReportKind("closed", "今天沒開", "Closed today"),
    ReportKind("queue_long", "排很久", "Long queue"),
    ReportKind("queue_short", "不用排", "No queue"),
    ReportKind("cash_only", "只收現金", "Cash only"),
    ReportKind("mobile_pay", "可行動支付", "Mobile pay"),
    ReportKind("queue_online", "線上抽號碼牌", "Online queue"),
    ReportKind("queue_onsite", "現場候位", "On-site queue"),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportsSection(app: AppState, placeId: String, rep: ReportSummary, onUpdate: (ReportSummary) -> Unit) {
    val c = Yo.colors
    val l = lang()
    SectionHeader(t("現場回報", "Live reports"))
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val parts = buildList {
            if (rep.openReports + rep.closedReports > 0) add(l.pick("今天 ${rep.openReports} 人說有開、${rep.closedReports} 人說沒開", "Today: ${rep.openReports} say open, ${rep.closedReports} say closed"))
            when (rep.queue) {
                "long" -> add(l.pick("最近兩小時回報排隊很久", "Long queue reported in the last 2 hours"))
                "short" -> add(l.pick("最近兩小時回報不用排", "No queue reported in the last 2 hours"))
            }
        }
        if (parts.isEmpty()) Text(t("今天還沒有人回報", "No reports today yet"), style = Yo.type.small, color = c.textMuted)
        parts.forEach { Text(it, style = Yo.type.small, color = c.textSecondary) }
        rep.closureNote?.let { n ->
            Text(t("公休／營業時間異動：", "Schedule change: ") + (n.note ?: "") + "（${dateText(n.at)}）", style = Yo.type.small, color = c.warn)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            REPORT_KINDS.forEach { k ->
                Chip(l.pick(k.zh, k.en), false, {
                    app.act {
                        val r = app.api.report(placeId, k.kind, null)
                        onUpdate(r.reports)
                        app.toast(app.tr("謝謝回報", "Thanks for the report"))
                    }
                })
            }
            Chip(t("公休異動", "Schedule change"), false, {
                app.dialog = { ClosureDialog(app, placeId, onUpdate) }
            })
            Chip(t("這家店不在了", "Closed for good"), false, {
                app.act {
                    val r = app.api.report(placeId, "gone", null)
                    onUpdate(r.reports)
                    app.toast(
                        if (r.closed) app.tr("已從清單和地圖拿掉，謝謝你", "Removed from lists and the map. Thanks!")
                        else app.tr("謝謝回報，再有一個人確認就會拿掉", "Thanks — one more report and it will be removed"),
                    )
                }
            })
        }
    }
}

@Composable
private fun ClosureDialog(app: AppState, placeId: String, onUpdate: (ReportSummary) -> Unit) {
    var note by remember { mutableStateOf("") }
    DialogFrame(t("公休或營業時間異動", "Closure or hours change"), { app.dialog = null }) {
        Field(note, { note = it.take(120) }, null, t("例如：本週三公休、改到 20:00 打烊", "e.g. closed this Wednesday, closes at 20:00"), singleLine = false, minLines = 2)
        Spacer(Modifier.height(12.dp))
        PrimaryButton(t("送出", "Submit"), {
            app.act {
                val r = app.api.report(placeId, "closure", note.trim())
                onUpdate(r.reports)
                app.dialog = null
                app.toast(app.tr("謝謝回報", "Thanks for the report"))
            }
        }, Modifier.fillMaxWidth(), enabled = note.isNotBlank())
    }
}
