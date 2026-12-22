package cc.huhm.yotaipei.screens

import cc.huhm.yotaipei.ui.PixelCard
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Accessible
import androidx.compose.material.icons.outlined.ChildFriendly
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.AccessibleForward
import androidx.compose.material.icons.outlined.LocalDrink
import androidx.compose.material.icons.outlined.LocalHospital
import androidx.compose.material.icons.outlined.LocalPharmacy
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.PanTool
import androidx.compose.material.icons.outlined.Wc
import cc.huhm.yotaipei.ui.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.huhm.yotaipei.AppState
import cc.huhm.yotaipei.Lang
import cc.huhm.yotaipei.Route
import cc.huhm.yotaipei.data.HelpPhrase
import cc.huhm.yotaipei.distanceText
import cc.huhm.yotaipei.districtName
import cc.huhm.yotaipei.koreanFontFamily
import cc.huhm.yotaipei.lang
import cc.huhm.yotaipei.openExternalUrl
import cc.huhm.yotaipei.pick
import cc.huhm.yotaipei.t
import cc.huhm.yotaipei.ui.Chip
import cc.huhm.yotaipei.ui.ChipRow
import cc.huhm.yotaipei.ui.EmptyState
import cc.huhm.yotaipei.ui.Field
import cc.huhm.yotaipei.ui.Hairline
import cc.huhm.yotaipei.ui.ListRow
import cc.huhm.yotaipei.ui.SecondaryButton
import cc.huhm.yotaipei.ui.SectionHeader
import cc.huhm.yotaipei.ui.Segmented
import cc.huhm.yotaipei.ui.StatusDot
import cc.huhm.yotaipei.ui.Tag
import cc.huhm.yotaipei.ui.Yo
import cc.huhm.yotaipei.ui.YoCard

private data class Essential(val type: String, val icon: ImageVector, val zh: String, val en: String)

private val FACILITIES = listOf(
    Essential("toilet", Icons.Outlined.Wc, "公廁", "Restrooms"),
    Essential("nursing", Icons.Outlined.ChildFriendly, "哺乳室", "Nursing rooms"),
    Essential("elevator", Icons.Outlined.AccessibleForward, "無障礙電梯", "Elevators"),
    Essential("water", Icons.Outlined.LocalDrink, "飲水機", "Water"),
    Essential("locker", Icons.Outlined.Work, "置物櫃", "Lockers"),
    Essential("pharmacy", Icons.Outlined.LocalPharmacy, "藥局", "Pharmacies"),
    Essential("hospital", Icons.Outlined.LocalHospital, "外語醫院", "Hospitals"),
    Essential("police", Icons.Outlined.Security, "派出所", "Police"),
)

@Composable
fun EssentialsScreen(app: AppState) {
    val c = Yo.colors
    val l = lang()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(t("便利", "Essentials"), style = Yo.type.display, color = c.text, modifier = Modifier.padding(start = 16.dp, top = 12.dp))
        // 求助大字卡放最上面，緊急時一眼找到
        Row(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(PixelCard).background(c.text).clickable { app.navigate(Route.HelpCard) }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(t("求助大字卡", "Help card"), style = Yo.type.title, color = c.bg)
                Text(t("給司機或店員看，中英日韓", "Show it to a driver or clerk — 4 languages"), style = Yo.type.small, color = c.bg.copy(alpha = 0.7f))
            }
            Icon(Icons.Outlined.PanTool, null, Modifier.size(28.dp), tint = c.bg)
        }
        Text(t("一鍵找附近", "Nearby, one tap"), style = Yo.type.heading, color = c.text, modifier = Modifier.padding(horizontal = 16.dp))
        Column(Modifier.padding(horizontal = 12.dp)) {
            FACILITIES.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { e ->
                        Column(
                            Modifier.weight(1f).clip(PixelCard).clickable { app.navigate(Route.Facility(e.type)) }.padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.size(48.dp).clip(PixelCard).background(c.surface), contentAlignment = Alignment.Center) {
                                Icon(e.icon, null, Modifier.size(22.dp), tint = c.textSecondary)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(l.pick(e.zh, e.en), style = Yo.type.label, color = c.textSecondary, maxLines = 1)
                        }
                    }
                }
            }
        }
        Column {
            ListRow(t("緊急電話與失物協尋", "Emergency numbers & lost items"), icon = Icons.Outlined.Phone, onClick = { app.navigate(Route.Sos) })
            Hairline(Modifier.padding(start = 48.dp))
            ListRow(t("退稅與伴手禮", "Tax refund & souvenirs"), icon = Icons.Outlined.Receipt, onClick = { app.navigate(Route.Shopping) })
            Hairline(Modifier.padding(start = 48.dp))
            ListRow(t("輪椅友善的地點", "Wheelchair-friendly places"), icon = Icons.Outlined.Accessible, onClick = { app.navigate(Route.PlaceList("輪椅友善", "Wheelchair friendly", mapOf("tags" to "accessible"))) })
            Hairline(Modifier.padding(start = 48.dp))
            ListRow(t("伴手禮店", "Souvenir shops"), icon = Icons.Outlined.CardGiftcard, onClick = { app.navigate(Route.Shopping) })
        }
    }
}

@Composable
fun FacilityScreen(app: AppState, initial: String) {
    val l = lang()
    val c = Yo.colors
    var type by remember { mutableStateOf(initial) }
    var accessible by remember { mutableStateOf(false) }
    var family by remember { mutableStateOf(false) }
    var openNow by remember { mutableStateOf(false) }
    var asMap by remember { mutableStateOf(false) }
    val loc = app.currentLocation()
    val extra = buildMap {
        if (type == "toilet" && accessible) put("accessible", "1")
        if (type == "toilet" && family) put("family", "1")
        if (openNow) put("openNow", "1")
        put("limit", "40")
    }
    val h = rememberLoad(app, type, loc, extra) { app.api.facilities(type, loc?.first, loc?.second, extra) }
    Column(Modifier.fillMaxSize()) {
        ChipRow(Modifier.padding(top = 8.dp)) {
            FACILITIES.forEach { e -> Chip(l.pick(e.zh, e.en), type == e.type, { type = e.type }) }
        }
        Spacer(Modifier.height(8.dp))
        ChipRow {
            if (loc == null) Chip(t("使用目前位置", "Use my location"), false, { app.requestLocation() })
            Chip(t("地圖", "Map"), asMap, { asMap = !asMap })
            Chip(t("現在有開", "Open now"), openNow, { openNow = !openNow })
            if (type == "toilet") {
                Chip(t("無障礙廁所", "Accessible"), accessible, { accessible = !accessible })
                Chip(t("親子廁所", "Family"), family, { family = !family })
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f)) {
            Loaded(h) { r ->
                val withGeo = r.items.filter { it.lat != null && it.lng != null }
                if (asMap && withGeo.isNotEmpty()) {
                    val first = withGeo.first()
                    cc.huhm.yotaipei.ui.PixelMap(
                        app.api,
                        loc?.first ?: first.lat!!, loc?.second ?: first.lng!!,
                        withGeo.map { f -> cc.huhm.yotaipei.ui.MapMarker(f.id, f.lat!!, f.lng!!, f.name, onClick = { openMap(f.lat, f.lng, f.name + " " + (f.address ?: "")) }) },
                        Modifier.fillMaxSize().padding(16.dp),
                        zoom = 16,
                        me = loc,
                        onLocate = { app.requestLocation() },
                        cluster = true,
                    )
                } else LazyColumn(Modifier.fillMaxSize()) {
                    if (asMap) item { Text(t("這類設施的資料沒有座標，只能用清單看", "These don't have coordinates, showing the list"), style = Yo.type.small, color = c.textMuted, modifier = Modifier.padding(16.dp)) }
                    r.note?.let { n -> item { Text(n, style = Yo.type.small, color = c.textSecondary, modifier = Modifier.padding(16.dp)) } }
                    if (r.items.isEmpty() && r.note == null) item { EmptyState(t("附近沒有找到", "Nothing found nearby")) }
                    items(r.items, key = { it.id }) { f ->
                        Column(Modifier.fillMaxWidth().clickable { openMap(f.lat, f.lng, f.name + " " + (f.address ?: "")) }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(if (l == Lang.EN && !f.nameEn.isNullOrBlank()) f.nameEn else f.name, style = Yo.type.bodyStrong, color = c.text, modifier = Modifier.weight(1f))
                                distanceText(f.distanceM, l)?.let { Text(it, style = Yo.type.small, color = c.textMuted) }
                            }
                            val sub = listOfNotNull(f.address, f.district?.let { districtName(it, l) }?.takeIf { f.distanceM == null && it.isNotEmpty() }).joinToString(" · ")
                            if (sub.isNotBlank()) Text(sub, style = Yo.type.small, color = c.textSecondary)
                            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (f.hours != null) {
                                    StatusDot(f.openNow)
                                    Text(f.hours, style = Yo.type.label, color = c.textMuted, maxLines = 1)
                                }
                                f.infoText("accessible")?.let { Tag(t("無障礙 $it", "Accessible $it")) }
                                f.infoText("family")?.let { Tag(t("親子 $it", "Family $it")) }
                                f.infoText("spot")?.let { Tag(it) }
                                if (f.infoText("h24") == "true") Tag(t("24 小時", "24h"))
                            }
                            val phone = f.infoText("phone")
                            if (phone != null) {
                                Text(phone, style = Yo.type.small, color = c.accent, modifier = Modifier.clickable { openExternalUrl(telUrl(phone)) }.padding(top = 4.dp))
                            }
                        }
                        Hairline(Modifier.padding(start = 16.dp))
                    }
                    r.source?.takeIf { it.isNotBlank() }?.let { s -> item { Text(t("資料來源：", "Source: ") + s, style = Yo.type.label, color = c.textMuted, modifier = Modifier.padding(16.dp)) } }
                }
            }
        }
    }
}

@Composable
fun SosScreen(app: AppState) {
    val h = rememberLoad(app, "sos") { app.api.sos() }
    val l = lang()
    val c = Yo.colors
    Loaded(h) { s ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionHeader(t("緊急電話", "Emergency numbers"), Modifier.padding(top = 12.dp))
            s.numbers.forEach { n ->
                ListRow(l.pick(n.labelZh, n.labelEn), subtitle = n.number, icon = Icons.Outlined.Phone, iconTint = c.accent, onClick = { openExternalUrl("tel:" + n.number) })
                Hairline(Modifier.padding(start = 48.dp))
            }
            SectionHeader(t("失物協尋", "Lost something"))
            s.lostFound.forEach { f ->
                Column(Modifier.fillMaxWidth().clickable(enabled = f.phone.isNotBlank()) { openExternalUrl(telUrl(f.phone)) }.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(l.pick(f.titleZh, f.titleEn), style = Yo.type.bodyStrong, color = c.text)
                    Text(l.pick(f.bodyZh, f.bodyEn), style = Yo.type.small, color = c.textSecondary)
                }
            }
            SectionHeader(t("外語友善醫院", "Hospitals with foreign-language help"))
            s.hospitals.forEach { hsp ->
                ListRow(
                    l.pick(hsp.nameZh, hsp.nameEn),
                    subtitle = hsp.address + " · " + hsp.phone,
                    icon = Icons.Outlined.LocalHospital,
                    onClick = { openExternalUrl(telUrl(hsp.phone)) },
                    trailing = { SecondaryButton(t("地圖", "Map"), { openMap(hsp.lat, hsp.lng, hsp.nameZh) }) },
                )
                Hairline(Modifier.padding(start = 48.dp))
            }
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(t("附近藥局", "Pharmacies"), { app.navigate(Route.Facility("pharmacy")) }, icon = Icons.Outlined.LocalPharmacy)
                SecondaryButton(t("附近派出所", "Police"), { app.navigate(Route.Facility("police")) }, icon = Icons.Outlined.Security)
            }
            Text(t("緊急狀況請直接撥 110 或 119", "In an emergency call 110 or 119 directly"), style = Yo.type.small, color = c.textMuted, modifier = Modifier.padding(horizontal = 16.dp))
        }
    }
}

@Composable
fun HelpCardScreen(app: AppState) {
    val h = rememberLoad(app, "sos") { app.api.sos() }
    var phraseId by remember { mutableStateOf("hospital") }
    var target by remember { mutableStateOf("zh") }
    var address by remember { mutableStateOf(app.session.get("help_address") ?: "") }
    val l = lang()
    val c = Yo.colors
    val korean = koreanFontFamily()
    Loaded(h) { s ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Segmented(listOf("zh" to "中文", "en" to "English", "ja" to "日本語", "ko" to "한국어"), target, { target = it }, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).fillMaxWidth())
            ChipRow { s.phrases.forEach { p -> Chip(l.pick(p.zh, p.en), phraseId == p.id, { phraseId = p.id }) } }
            val p: HelpPhrase? = s.phrases.firstOrNull { it.id == phraseId }
            if (p != null) {
                val text = when (target) { "en" -> p.en; "ja" -> p.ja; "ko" -> p.ko; else -> p.zh }
                Column(
                    Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(PixelCard).background(c.surface).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text,
                        style = Yo.type.display.copy(fontSize = 40.sp, lineHeight = 52.sp, fontWeight = FontWeight.Medium, fontFamily = if (target == "ko") korean else Yo.type.display.fontFamily ?: FontFamily.Default),
                        color = c.text,
                        textAlign = TextAlign.Center,
                    )
                    if (address.isNotBlank() && (phraseId == "lost" || phraseId == "taxi")) {
                        Spacer(Modifier.height(16.dp))
                        Text(address, style = Yo.type.display.copy(fontSize = 34.sp, lineHeight = 44.sp), color = c.accent, textAlign = TextAlign.Center)
                    }
                    if (target != "zh") {
                        Spacer(Modifier.height(16.dp))
                        Text(p.zh, style = Yo.type.title, color = c.textSecondary, textAlign = TextAlign.Center)
                    }
                }
            }
            if (phraseId == "lost" || phraseId == "taxi") {
                Field(address, { address = it.take(80); app.session.put("help_address", address) }, t("要去的地址或飯店名稱", "Address or hotel name"), t("例如：台北市中正區忠孝西路一段38號", "e.g. 38 Zhongxiao W. Rd. Sec. 1"), Modifier.padding(horizontal = 16.dp))
            }
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(t("撥 119", "Call 119"), { openExternalUrl("tel:119") }, Modifier.weight(1f), danger = true)
                SecondaryButton(t("撥 110", "Call 110"), { openExternalUrl("tel:110") }, Modifier.weight(1f), danger = true)
            }
        }
    }
}

@Composable
fun ShoppingScreen(app: AppState) {
    val h = rememberLoad(app, "shopping") { app.api.shopping() }
    val l = lang()
    val c = Yo.colors
    var tab by remember { mutableStateOf("refund") }
    Loaded(h) { s ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Segmented(listOf("refund" to t("退稅", "Tax refund"), "souvenir" to t("伴手禮", "Souvenirs")), tab, { tab = it }, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).fillMaxWidth())
            if (tab == "refund") {
                YoCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    (if (l == Lang.ZH) s.taxRefund.stepsZh else s.taxRefund.stepsEn).forEachIndexed { i, step ->
                        Row(Modifier.padding(vertical = 6.dp)) {
                            Text("${i + 1}", style = Yo.type.bodyStrong, color = c.accent, modifier = Modifier.width(24.dp))
                            Text(step, style = Yo.type.body, color = c.text, modifier = Modifier.weight(1f))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(l.pick(s.taxRefund.noteZh, s.taxRefund.noteEn), style = Yo.type.small, color = c.textMuted)
                }
                if (s.taxRefund.link.isNotBlank()) SecondaryButton(t("查詢退稅特約商店", "Find tax-refund stores"), { openExternalUrl(s.taxRefund.link) }, Modifier.padding(horizontal = 16.dp))
                SectionHeader(t("可退稅的百貨商場", "Department stores with tax refund"))
                Column { s.stores.forEach { PlaceRow(app, it); Hairline(Modifier.padding(start = 16.dp)) } }
            } else {
                s.souvenirs.forEach { sv ->
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text(l.pick(sv.nameZh, sv.nameEn), style = Yo.type.bodyStrong, color = c.text)
                        Text(l.pick(sv.storageZh, sv.storageEn) + " · " + l.pick(sv.shelfZh, sv.shelfEn), style = Yo.type.small, color = c.textSecondary)
                        if (sv.tipZh.isNotBlank()) Text(l.pick(sv.tipZh, sv.tipEn), style = Yo.type.small, color = c.warn)
                    }
                    Hairline(Modifier.padding(start = 16.dp))
                }
                if (s.souvenirShops.isNotEmpty()) {
                    SectionHeader(t("可以買的地方", "Where to buy"))
                    Column { s.souvenirShops.forEach { PlaceRow(app, it); Hairline(Modifier.padding(start = 16.dp)) } }
                }
                Text(t("保存期限以包裝標示為準；入境其他國家前請查詢當地檢疫規定。", "Shelf life follows the package label; check your destination's import rules before flying."), style = Yo.type.small, color = c.textMuted, modifier = Modifier.padding(horizontal = 16.dp))
            }
        }
    }
}

