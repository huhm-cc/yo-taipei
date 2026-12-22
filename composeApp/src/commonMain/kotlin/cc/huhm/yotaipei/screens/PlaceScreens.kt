package cc.huhm.yotaipei.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Edit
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
        androidx.compose.runtime.LaunchedEffect(p.id) {
            cc.huhm.yotaipei.setPageTitle(p.name)
            app.session.visited(cc.huhm.yotaipei.data.RecentPlace(p.id, p.name, listOfNotNull(p.typeLabel.takeIf { it.isNotBlank() }, p.address).joinToString(" · ").take(60)))
        }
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
                    val shut = rep.openToday == false
                    StatusDot(if (shut) false else p.openNow)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (shut) t("今天有人回報沒開", "Reported closed today") else openText(p, l),
                        style = Yo.type.small, color = if (shut) c.warn else openColor(p),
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
                SecondaryButton(t("分享", "Share"), {
                    app.share(listOfNotNull(p.name, p.address, "https://yotp.huhm.cc" + cc.huhm.yotaipei.Routes.pathOf(app.tab, Route.PlaceDetail(p.id))).joinToString("\n"))
                }, icon = Icons.Outlined.Share)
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
                if (p.week != null) WeekHours(p) else p.hours?.let { KeyValue(t("營業時間", "Hours"), if (l == Lang.EN) p.infoText("hoursEn") ?: it else it) }
                val transport = if (l == Lang.EN) p.infoText("transportEn") else p.infoText("transportZh")
                if (transport != null) KeyValue(t("交通", "Getting there"), transport)
                p.phone?.let { KeyValue(t("電話", "Phone"), it) }
                p.infoText("rooms")?.let { KeyValue(t("房間數", "Rooms"), it) }
                p.infoText("cuisine")?.let { cuisineText(it, l) }?.let { KeyValue(t("料理", "Cuisine"), it) }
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
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                p.phone?.let { phone -> SecondaryButton(t("撥打", "Call"), { openExternalUrl(telUrl(phone)) }, icon = Icons.Outlined.Phone) }
                p.website?.let { url -> SecondaryButton(t("網站", "Website"), { openExternalUrl(url) }, icon = Icons.Outlined.Language) }
                SecondaryButton(t("資料有誤", "Fix info"), { app.dialog = { SuggestEditDialog(app, p) } }, icon = Icons.Outlined.Edit)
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
                        Column(Modifier.fillMaxWidth().clickable { app.navigate(Route.ThreadDetail(th.id)) }.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Text("${th.displayName} · ${relativeTime(th.createdAt, l)}", style = Yo.type.label, color = c.textMuted)
                            Text(th.content, style = Yo.type.body, color = c.text)
                        }
                        Hairline(Modifier.padding(start = 16.dp))
                    }
                }
            }
            Row(Modifier.padding(horizontal = 16.dp)) {
                PrimaryButton(t("在這裡發串文", "Post about this place"), { app.navigate(Route.Compose(preview = "@place:" + p.name, placeId = p.id)) }, Modifier.fillMaxWidth())
            }
            Text(
                t("資料來源：", "Source: ") + when (p.source) {
                    "osm" -> "OpenStreetMap"
                    "wikidata" -> "Wikidata"
                    "community" -> t("使用者新增", "Added by users")
                    "link" -> t("使用者分享的地圖連結", "Shared map link")
                    else -> t("遊台北編輯整理", "YoTaipei editors")
                } + (p.checkedAt?.let { t(" · 資料日期 ", " · Data as of ") + cc.huhm.yotaipei.dateText(it) } ?: ""),
                style = Yo.type.label, color = c.textMuted, modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}

/** 一週的營業時間，今天的那一行加粗；預設只顯示今天，點一下展開 */
@Composable
private fun WeekHours(p: cc.huhm.yotaipei.data.Place) {
    val c = Yo.colors
    val l = lang()
    var open by remember(p.id) { mutableStateOf(false) }
    val week = p.week ?: return
    // week 從週一開始；weekday 0 = 週日
    val today = (cc.huhm.yotaipei.taipeiTime(cc.huhm.yotaipei.nowMillis()).weekday + 6) % 7
    val names = if (l == Lang.EN) listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun") else listOf("週一", "週二", "週三", "週四", "週五", "週六", "週日")
    Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 4.dp)) {
        Text(t("營業時間", "Hours"), style = Yo.type.small, color = c.textMuted, modifier = Modifier.width(88.dp))
        Column(Modifier.weight(1f)) {
            for (i in 0..6) {
                if (!open && i != today) continue
                val h = week.getOrNull(i)
                Text(
                    names[i] + "  " + when { h == null -> t("沒有資料", "No data"); h.isEmpty() -> t("公休", "Closed"); h == "24h" -> t("24 小時", "24 hours"); else -> h },
                    style = if (i == today) Yo.type.bodyStrong else Yo.type.small, color = if (i == today) c.text else c.textSecondary,
                )
            }
            Text(if (open) t("收起", "Show less") else t("看一整週", "Show all week"), style = Yo.type.label, color = c.accent)
            // 原文有特別說明（最後入場、各店不同…）時一起顯示
            val raw = if (l == Lang.EN) p.infoText("hoursEn") ?: p.hours else p.hours
            if (open && raw != null && raw.any { it in '\u4e00'..'\u9fa5' }) Text(raw, style = Yo.type.label, color = c.textMuted)
        }
    }
}

private val EDIT_FIELDS = listOf(
    "hours" to ("營業時間" to "Hours"), "address" to ("地址" to "Address"), "phone" to ("電話" to "Phone"), "name" to ("店名" to "Name"), "website" to ("網站" to "Website"),
)

@Composable
private fun SuggestEditDialog(app: AppState, p: cc.huhm.yotaipei.data.Place) {
    val c = Yo.colors
    val l = lang()
    fun current(f: String) = when (f) { "hours" -> p.hours; "address" -> p.address; "phone" -> p.phone; "name" -> p.name; else -> p.website }.orEmpty()
    var field by remember { mutableStateOf("hours") }
    var value by remember { mutableStateOf(current("hours")) }
    var busy by remember { mutableStateOf(false) }
    DialogFrame(t("哪裡寫錯了？", "What's wrong?"), { app.dialog = null }) {
        cc.huhm.yotaipei.ui.ChipRow { EDIT_FIELDS.forEach { (id, n) -> Chip(l.pick(n.first, n.second), field == id, { field = id; value = current(id) }) } }
        Spacer(Modifier.height(12.dp))
        Field(value, { value = it.take(200) }, null, when (field) { "hours" -> "10:00-22:00（週一休）"; "website" -> "https://"; else -> "" }, singleLine = false, minLines = 2)
        Spacer(Modifier.height(4.dp))
        Text(t("改成正確的內容再送出，官方確認後就會更新。店不在了請用下面的「這家店不在了」。", "Edit it to the correct info. We'll update it after a quick review."), style = Yo.type.label, color = c.textMuted)
        Spacer(Modifier.height(12.dp))
        PrimaryButton(t("送出", "Send"), {
            busy = true
            app.act {
                try {
                    val r = app.api.suggestEdit(p.id, field, value.trim())
                    app.dialog = null
                    app.toast(if (r.applied) app.tr("已更新", "Updated") else app.tr("謝謝！確認後就會更新", "Thanks! We'll review it"))
                } finally { busy = false }
            }
        }, Modifier.fillMaxWidth(), enabled = value.isNotBlank() && value.trim() != current(field).trim(), loading = busy)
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

/** OpenStreetMap 的料理種類是英文代碼（breakfast;noodle），中文介面換成中文；沒對到的不顯示代碼 */
private val CUISINE_ZH = mapOf(
    "chinese" to "中式", "taiwanese" to "台灣菜", "japanese" to "日式", "korean" to "韓式", "thai" to "泰式", "vietnamese" to "越南菜",
    "indian" to "印度菜", "italian" to "義式", "french" to "法式", "american" to "美式", "mexican" to "墨西哥菜", "western" to "西式",
    "asian" to "亞洲菜", "international" to "各國料理", "hong_kong" to "港式", "cantonese" to "粵菜", "sichuan" to "川菜", "hakka" to "客家菜",
    "indonesian" to "印尼菜", "malaysian" to "馬來西亞菜", "singaporean" to "新加坡菜", "spanish" to "西班牙菜", "german" to "德式", "turkish" to "土耳其菜",
    "mediterranean" to "地中海菜", "middle_eastern" to "中東菜", "burmese" to "緬甸菜", "european" to "歐式", "breakfast" to "早餐", "brunch" to "早午餐",
    "burger" to "漢堡", "pizza" to "披薩", "pasta" to "義大利麵", "sandwich" to "三明治", "steak_house" to "牛排", "steak" to "牛排",
    "chicken" to "雞肉料理", "fried_chicken" to "炸雞", "seafood" to "海鮮", "fish" to "魚料理", "noodle" to "麵食", "noodles" to "麵食",
    "beef_noodle" to "牛肉麵", "beef_noodle_soup" to "牛肉麵", "ramen" to "拉麵", "udon" to "烏龍麵", "soba" to "蕎麥麵", "sushi" to "壽司",
    "donburi" to "丼飯", "curry" to "咖哩", "tonkatsu" to "豬排", "tempura" to "天婦羅", "yakiniku" to "燒肉", "yakitori" to "串燒",
    "teppanyaki" to "鐵板燒", "izakaya" to "居酒屋", "okonomiyaki" to "大阪燒", "takoyaki" to "章魚燒", "barbecue" to "燒烤", "bbq" to "燒烤",
    "grill" to "燒烤", "hotpot" to "火鍋", "hot_pot" to "火鍋", "shabu-shabu" to "涮涮鍋", "dumpling" to "水餃", "dumplings" to "水餃",
    "dim_sum" to "港式點心", "buffet" to "吃到飽", "rice" to "飯類", "fried_rice" to "炒飯", "bento" to "便當", "lunch_box" to "便當",
    "soup" to "湯品", "congee" to "粥", "porridge" to "粥", "goose" to "鵝肉", "duck" to "鴨肉", "pork" to "豬肉料理",
    "beef" to "牛肉料理", "lamb" to "羊肉料理", "mutton" to "羊肉料理", "tofu" to "豆腐", "stinky_tofu" to "臭豆腐", "oyster" to "蚵仔料理",
    "vegetarian" to "素食", "vegan" to "全素", "salad" to "沙拉", "local" to "在地小吃", "regional" to "在地料理", "snack" to "小吃",
    "street_food" to "小吃", "fast_food" to "速食", "kebab" to "沙威瑪", "coffee_shop" to "咖啡", "coffee" to "咖啡", "tea" to "茶飲",
    "bubble_tea" to "手搖飲", "juice" to "果汁", "dessert" to "甜點", "cake" to "蛋糕", "ice_cream" to "冰淇淋", "shaved_ice" to "剉冰",
    "donut" to "甜甜圈", "waffle" to "鬆餅", "pancake" to "鬆餅", "crepe" to "可麗餅", "bakery" to "烘焙", "bagel" to "貝果",
    "bread" to "麵包", "egg_roll" to "蛋餅", "diner" to "簡餐", "fusion" to "創意料理", "bar" to "酒吧", "beer" to "啤酒",
)

private fun cuisineText(raw: String, l: Lang): String? {
    val parts = raw.split(';', ',').map { it.trim() }.filter { it.isNotEmpty() }
    val out = if (l == Lang.ZH) {
        parts.mapNotNull { k -> if (k.any { it.code > 0x2E80 }) k else CUISINE_ZH[k.lowercase().replace(' ', '_')] }
    } else {
        parts.map { it.replace('_', ' ') }
    }
    return out.distinct().joinToString(if (l == Lang.ZH) "、" else ", ").ifBlank { null }
}
