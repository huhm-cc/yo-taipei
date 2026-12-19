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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.coroutines.cancellation.CancellationException

// ======================================================================
//  天氣優惠：12 區像素氣象看板、在地優惠券、8-bit 集章徽章、免費廣告刊登
// ======================================================================

class DealsModel(private val app: AppState) {
    var section by mutableStateOf(0) // 0 天氣 1 優惠券 2 徽章 3 免費刊登
    var coupons by mutableStateOf<List<Coupon>?>(null)
    var couponError by mutableStateOf<String?>(null)
    var badges by mutableStateOf<BadgeList?>(null)
    var badgeError by mutableStateOf<String?>(null)
    var liveAds by mutableStateOf<List<Ad>?>(null)
    var myAds by mutableStateOf<List<Ad>?>(null)
    var redeeming by mutableStateOf<String?>(null)

    fun loadCoupons() {
        app.launch {
            try {
                coupons = app.api.coupons().items
                couponError = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                couponError = app.errorText(e)
            }
        }
    }

    fun loadBadges() {
        app.launch {
            try {
                badges = app.api.badges()
                badgeError = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                badgeError = app.errorText(e)
            }
        }
    }

    fun loadLiveAds() {
        app.launch {
            try {
                liveAds = app.api.ads(limit = 30, track = false).items
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                liveAds = emptyList()
            }
        }
    }

    fun loadMyAds() {
        app.runSafe { myAds = app.api.myAds().items }
    }

    fun redeem(coupon: Coupon) {
        if (redeeming != null) return
        redeeming = coupon.id
        app.launch {
            try {
                val r = app.api.redeem(coupon.id)
                coupons = coupons?.map { if (it.id == coupon.id) it.copy(redeemed = true, code = r.code, redeemedAt = r.redeemedAt, stock = if (r.alreadyRedeemed) it.stock else it.stock - 1) else it }
                val updated = coupons?.firstOrNull { it.id == coupon.id } ?: coupon.copy(code = r.code, redeemed = true)
                app.showDialog { BarcodeDialog(app, updated) }
                val badge = r.badgeUnlocked
                if (badge != null) {
                    app.toast(app.s.badgeUnlockedToast(districtName(badge, app.session.lang)))
                    loadBadges()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                app.toast(app.errorText(e))
            } finally {
                redeeming = null
            }
        }
    }
}

@Composable
fun DealsScreen(app: AppState, wide: Boolean) {
    val m = app.deals
    val s = Yo.s
    LaunchedEffect(m.section) {
        val section = m.section
        if (section == 0 && app.weather == null) app.loadWeather()
        if (section == 1) m.loadCoupons()
        if (section == 2) m.loadBadges()
        if (section == 3) m.loadLiveAds()
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = if (wide) 1100.dp else 760.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PixelTabs(listOf(s.weatherBoard, s.coupons, s.badges, s.freeAds), m.section, { m.section = it })
            when (m.section) {
                0 -> WeatherBoard(app, wide)
                1 -> CouponSection(app)
                2 -> BadgeSection(app)
                else -> AdsSection(app)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

// ---------------- 氣象看板 ----------------
@Composable
private fun WeatherBoard(app: AppState, wide: Boolean) {
    val s = Yo.s
    val c = Yo.colors
    val lang = Yo.lang
    val data = app.weather
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(s.cwaTitle, style = Yo.type.title, color = c.text)
            if (data != null) {
                val src = when {
                    data.source == "demo" -> s.demoWeather
                    data.stale -> s.staleWeather(formatDateTime(data.updatedAt))
                    else -> s.updatedAt(formatDateTime(data.updatedAt))
                }
                Text(src, style = Yo.type.label, color = if (data.source == "demo" || data.stale) c.danger else c.textMuted)
            }
        }
        PixelIconButton(PixelIcons.Refresh, { app.loadWeather() }, size = 36.dp, enabled = !app.weatherLoading)
    }
    val err = app.weatherError
    if (err != null && data == null) ErrorBox(err, onRetry = { app.loadWeather() })
    if (data == null && err == null) LoadingBox()
    if (data != null) {
        if (data.rainAlert.isNotEmpty()) {
            MascotBubble(s.rainPrompt(data.rainAlert.joinToString(if (lang == Lang.ZH) "、" else ", ") { districtName(it, lang) })) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PixelButton(s.showIndoor, { app.explore.showIndoorPlan(); app.selectTab(Tab.Explore) }, small = true, color = c.success)
                    PixelButton(s.planRainyDay, { app.planner.interests = app.planner.interests + "rainy"; app.selectTab(Tab.Planner) }, small = true, icon = PixelIcons.Ai)
                }
            }
        }
        val cols = if (wide) 4 else 2
        val ordered = DISTRICT_IDS.mapNotNull { id -> data.items.firstOrNull { it.districtId == id } }
        ordered.chunked(cols).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { w ->
                    PixelPanel(Modifier.weight(1f), padding = PaddingValues(8.dp), onClick = { app.push(Route.WeatherDetail(w.districtId)) }, fill = if ((w.pop ?: 0) >= 60) c.surfaceAlt else c.surface) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                            Text(districtName(w.districtId, lang), style = Yo.type.bodySmall, color = c.text, maxLines = 1)
                            WeatherAnim(w.category, size = 52.dp)
                            Text(formatTemp(w.temperature), style = Yo.type.display, color = c.text)
                            Text(weatherText(w.weatherCode, w.weatherDesc, w.weatherDescEn, lang), style = Yo.type.label, color = c.textMuted, maxLines = 2, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PixelIcon(PixelIcons.Rain, size = 12.dp, tint = c.primary)
                                Spacer(Modifier.width(3.dp))
                                Text(if (w.pop != null) "${w.pop}%" else "--", style = Yo.type.displaySmall, color = if ((w.pop ?: 0) >= 60) c.danger else c.text)
                            }
                        }
                    }
                }
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Text(s.cwaCredit, style = Yo.type.label, color = c.textMuted)
    }
}

@Composable
fun WeatherDetailScreen(app: AppState, districtId: String) {
    val s = Yo.s
    val c = Yo.colors
    val lang = Yo.lang
    val w = app.weatherFor(districtId)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 760.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (w == null) {
                LoadingBox()
            } else {
            PixelPanel(Modifier.fillMaxWidth(), fill = c.surfaceAlt) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WeatherAnim(w.category, size = 96.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(districtName(districtId, lang), style = Yo.type.headline, color = c.text)
                        Text(weatherText(w.weatherCode, w.weatherDesc, w.weatherDescEn, lang), style = Yo.type.body, color = c.text)
                        Text(formatTemp(w.temperature), style = Yo.type.displayLarge, color = c.text)
                    }
                }
            }
            PixelPanel(Modifier.fillMaxWidth()) {
                Column {
                    KeyValueRow(PixelIcons.Rain, s.precipitation, w.pop?.let { "$it%" } ?: "--")
                    KeyValueRow(PixelIcons.Sun, s.feelsLike, formatTemp(w.apparentTemperature))
                    KeyValueRow(PixelIcons.Globe, s.humidity, w.humidity?.let { "$it%" } ?: "--")
                    KeyValueRow(PixelIcons.Star, s.comfort, listOfNotNull(w.comfortIndex?.toString(), w.comfortDesc).joinToString(" · ").ifBlank { "--" })
                    KeyValueRow(PixelIcons.Swap, s.wind, w.windSpeed?.let { "${formatOneDecimal(it)} m/s" } ?: "--")
                    val obs = w.obsTemperature
                    if (obs != null) {
                        KeyValueRow(PixelIcons.Pin, s.observation, "${formatTemp(obs)} · ${w.obsStation.orEmpty()} · ${w.obsTime.orEmpty().replace('T', ' ').take(16)}")
                    }
                }
            }
            SectionHeader(s.forecast3h, icon = PixelIcons.Clock)
            w.forecast.forEach { f ->
                Row(
                    Modifier.fillMaxWidth().background(c.surface).padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(isoToTaipeiLabel(f.start), style = Yo.type.mono, color = c.text, modifier = Modifier.width(110.dp))
                    WeatherAnim(f.category ?: "cloudy", size = 32.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(weatherText(f.weatherCode, f.weatherDesc, f.weatherDescEn, lang), style = Yo.type.bodySmall, color = c.text, modifier = Modifier.weight(1f), maxLines = 2)
                    Column(horizontalAlignment = Alignment.End) {
                        Text(formatTemp(f.temperature), style = Yo.type.displaySmall, color = c.text)
                        Text(if (f.pop != null) "${f.pop}%" else "--", style = Yo.type.displaySmall, color = if ((f.pop ?: 0) >= 60) c.danger else c.primary)
                    }
                }
            }
            Text(s.cwaCredit, style = Yo.type.label, color = c.textMuted)
            }
        }
    }
}

// ---------------- 優惠券 ----------------
@Composable
private fun CouponSection(app: AppState) {
    val m = app.deals
    val s = Yo.s
    val c = Yo.colors
    val lang = Yo.lang
    MascotBubble(s.couponIntro)
    val err = m.couponError
    val list = m.coupons
    when {
        err != null && list == null -> ErrorBox(err, onRetry = { m.loadCoupons() })
        list == null -> LoadingBox()
        list.isEmpty() -> EmptyBox(s.noCoupons)
        else -> list.forEach { cp ->
            PixelPanel(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp), fill = if (cp.redeemed) c.surfaceAlt else c.surface) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(84.dp).height(104.dp).background(if (cp.redeemed) c.textMuted else c.accent), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            PixelIcon(PixelIcons.Ticket, size = 24.dp, tint = c.onAccent)
                            Spacer(Modifier.height(4.dp))
                            Text(cp.discountLabel, style = Yo.type.display, color = c.onAccent, textAlign = TextAlign.Center)
                        }
                    }
                    Column(Modifier.weight(1f).padding(10.dp)) {
                        Text(localized(cp.merchantZh, cp.merchantEn, lang), style = Yo.type.label, color = c.textMuted, maxLines = 1)
                        Text(localized(cp.titleZh, cp.titleEn, lang), style = Yo.type.title, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(localized(cp.descZh, cp.descEn, lang), style = Yo.type.bodySmall, color = c.textMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PixelTag(districtName(cp.districtId, lang), color = c.surfaceAlt)
                            Spacer(Modifier.width(4.dp))
                            Text(s.validUntil(cp.validUntil) + " · " + s.stockLeft(cp.stock), style = Yo.type.label, color = c.textMuted, modifier = Modifier.weight(1f), maxLines = 1)
                        }
                        Spacer(Modifier.height(6.dp))
                        if (cp.redeemed) {
                            PixelButton(s.showBarcode, { app.showDialog { BarcodeDialog(app, cp) } }, small = true, color = c.success, icon = PixelIcons.Ticket)
                        } else {
                            PixelButton(
                                if (m.redeeming == cp.id) s.redeeming else s.redeem,
                                {
                                    app.showDialog {
                                        ConfirmDialog(s.redeem, s.redeemConfirm(localized(cp.titleZh, cp.titleEn, lang)), s.redeem, onConfirm = { m.redeem(cp) }, onDismiss = { app.closeDialog() })
                                    }
                                },
                                small = true,
                                enabled = m.redeeming == null && cp.stock > 0,
                                color = c.accent,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BarcodeDialog(app: AppState, coupon: Coupon) {
    val s = Yo.s
    val c = Yo.colors
    val lang = Yo.lang
    PixelDialogFrame(s.redeemBarcode, onDismiss = { app.closeDialog() }) {
        Text(localized(coupon.merchantZh, coupon.merchantEn, lang), style = Yo.type.bodySmall, color = c.textMuted)
        Text(localized(coupon.titleZh, coupon.titleEn, lang), style = Yo.type.title, color = c.text)
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().background(c.border).padding(3.dp)) {
            Code39Barcode(coupon.code ?: "YT-0000", Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(10.dp))
        Text(s.showToStaff, style = Yo.type.bodySmall, color = c.text)
        val at = coupon.redeemedAt
        if (at != null) Text(s.redeemedAt(formatDateTime(at)), style = Yo.type.label, color = c.textMuted)
    }
}

// ---------------- 徽章 ----------------
@Composable
private fun BadgeSection(app: AppState) {
    val m = app.deals
    val s = Yo.s
    val c = Yo.colors
    val lang = Yo.lang
    val data = m.badges
    val err = m.badgeError
    MascotBubble(s.badgeIntro)
    when {
        err != null && data == null -> ErrorBox(err, onRetry = { m.loadBadges() })
        data == null -> LoadingBox()
        else -> {
            PixelPanel(Modifier.fillMaxWidth(), fill = c.surfaceAlt) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelSprite(PixelArt.Badge, size = 40.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(s.badgeProgress(data.unlockedCount, data.total), style = Yo.type.title, color = c.text, modifier = Modifier.weight(1f))
                    Text("${data.unlockedCount}/${data.total}", style = Yo.type.display, color = c.accent)
                }
            }
            data.items.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { b ->
                        PixelPanel(Modifier.weight(1f), padding = PaddingValues(6.dp), fill = if (b.unlocked) c.surface else c.surfaceAlt) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                Box(contentAlignment = Alignment.Center) {
                                    val medal = if (b.unlocked) districtColor(b.districtId) else c.textMuted
                                    PixelSprite(
                                        PixelArt.Badge,
                                        size = 56.dp,
                                        overrides = if (b.unlocked) mapOf('M' to medal) else mapOf('M' to medal, 'R' to c.textMuted, 'L' to c.surfaceAlt, 'D' to c.textMuted),
                                        alpha = if (b.unlocked) 1f else 0.6f,
                                    )
                                    Text(
                                        districtName(b.districtId, Lang.ZH).take(1),
                                        style = Yo.type.body,
                                        color = if (b.unlocked) DayColors.text else c.surface,
                                        modifier = Modifier.padding(top = 18.dp),
                                    )
                                }
                                Text(districtShortName(b.districtId, lang), style = Yo.type.label, color = c.text, maxLines = 1)
                                Text(if (b.unlocked) s.badgeSource(b.source) else s.locked, style = Yo.type.label, color = c.textMuted, maxLines = 1)
                            }
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Text(s.badgeHint, style = Yo.type.label, color = c.textMuted)
        }
    }
}

@Composable
fun BadgeUnlockedDialog(app: AppState, districtId: String) {
    val s = Yo.s
    val c = Yo.colors
    val lang = Yo.lang
    PixelDialogFrame(s.badgeUnlockedTitle, onDismiss = { app.closeDialog() }) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center) {
                PixelSprite(PixelArt.Badge, size = 120.dp, overrides = mapOf('M' to districtColor(districtId)))
                Text(districtName(districtId, Lang.ZH).take(1), style = Yo.type.headline, color = DayColors.text, modifier = Modifier.padding(top = 36.dp))
            }
            Spacer(Modifier.height(8.dp))
            Text(s.badgeUnlockedToast(districtName(districtId, lang)), style = Yo.type.title, color = c.text, textAlign = TextAlign.Center)
            Spacer(Modifier.height(10.dp))
            PixelButton(s.viewBadges, {
                app.closeDialog()
                app.selectTab(Tab.Deals)
                app.deals.section = 2
            }, small = true, icon = PixelIcons.Medal)
        }
    }
}

// ---------------- 免費廣告刊登 ----------------
@Composable
private fun AdsSection(app: AppState) {
    val m = app.deals
    val s = Yo.s
    val c = Yo.colors
    PixelPanel(Modifier.fillMaxWidth(), fill = c.surfaceAlt) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PixelIcon(PixelIcons.Megaphone, size = 28.dp, tint = c.accent)
                Spacer(Modifier.width(8.dp))
                Text(s.freeAdTitle, style = Yo.type.headline, color = c.text)
            }
            Text(s.freeAdIntro, style = Yo.type.body, color = c.text)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PixelButton(s.submitAd, { app.push(Route.AdSubmit) }, color = c.accent, icon = PixelIcons.Plus)
                PixelButton(s.myAds, { app.push(Route.MyAds) }, color = c.surface, contentColor = c.text, icon = PixelIcons.User)
                if (app.session.adminToken.isNotBlank()) PixelButton(s.adminReview, { app.push(Route.AdAdmin) }, color = c.warning, contentColor = DayColors.text, icon = PixelIcons.Check)
            }
        }
    }
    SectionHeader(s.liveAds, icon = PixelIcons.Star)
    val ads = m.liveAds
    when {
        ads == null -> LoadingBox()
        ads.isEmpty() -> EmptyBox(s.noAdsYet)
        else -> ads.forEach { ad -> SponsoredCard(app, ad) }
    }
}

@Composable
fun AdSubmitScreen(app: AppState) {
    val s = Yo.s
    val c = Yo.colors
    val lang = Yo.lang
    var merchant by remember { mutableStateOf("") }
    var district by remember { mutableStateOf("zhongzheng") }
    var category by remember { mutableStateOf("food") }
    var headline by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var offer by remember { mutableStateOf("") }
    var imageUrl by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var planDays by remember { mutableStateOf(14) }
    var agree by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var uploading by remember { mutableStateOf(false) }
    val picker = rememberImagePicker { dataUrl ->
        if (dataUrl != null) {
            uploading = true
            app.runSafe {
                try {
                    imageUrl = app.api.upload(dataUrl).url
                } finally {
                    uploading = false
                }
            }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 760.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MascotBubble(s.adSubmitIntro)
            PixelTextField(merchant, { merchant = it }, label = s.merchantName + " *", maxLength = 40)
            Text(s.chooseDistrict, style = Yo.type.bodySmall, color = c.textMuted)
            ChoiceChips(DISTRICT_IDS, district, { districtName(it, lang) }, { district = it })
            Text(s.adCategoryLabel, style = Yo.type.bodySmall, color = c.textMuted)
            ChoiceChips(listOf("food", "stay", "shop", "experience", "event", "service"), category, { s.adCategory(it) }, { category = it }, color = c.primary)
            PixelTextField(headline, { headline = it }, label = s.adHeadline + " *", placeholder = s.adHeadlineHint, maxLength = 40)
            PixelTextField(description, { description = it }, label = s.adDescription + " *", placeholder = s.adDescriptionHint, singleLine = false, minLines = 4, maxLength = 300)
            PixelTextField(offer, { offer = it }, label = s.adOffer, placeholder = s.adOfferHint, maxLength = 60)
            Row(verticalAlignment = Alignment.Bottom) {
                PixelTextField(imageUrl, { imageUrl = it }, modifier = Modifier.weight(1f), label = s.photo, placeholder = s.imageUrlHint, maxLength = 500)
                Spacer(Modifier.width(8.dp))
                PixelButton(if (uploading) s.uploading else s.upload, { if (!uploading) picker() }, small = true, icon = PixelIcons.Image, enabled = !uploading)
            }
            if (imageUrl.isNotBlank()) RemoteImage(imageUrl, app.api, Modifier.fillMaxWidth().height(160.dp))
            PixelTextField(link, { link = it }, label = s.adLink, placeholder = "https://", maxLength = 500)
            PixelTextField(phone, { phone = it }, label = s.adPhone, placeholder = "02-1234-5678", maxLength = 20)
            PixelTextField(email, { email = it }, label = s.adEmail + " *", placeholder = "shop@example.com", maxLength = 200)
            Text(s.adPlan, style = Yo.type.bodySmall, color = c.textMuted)
            ChoiceChips(listOf(7, 14, 30), planDays, { s.daysCount(it) }, { planDays = it }, color = c.success)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(28.dp).pixelFrame(if (agree) c.success else c.surface, c.border, null, 2.dp, 0.dp).clickable { agree = !agree },
                    contentAlignment = Alignment.Center,
                ) {
                    if (agree) PixelIcon(PixelIcons.Check, size = 16.dp, tint = c.onAccent)
                }
                Spacer(Modifier.width(8.dp))
                Text(s.adTerms, style = Yo.type.label, color = c.text, modifier = Modifier.weight(1f))
            }
            PixelButton(
                if (sending) s.publishing else s.submitAdFree,
                {
                    if (merchant.isBlank() || headline.isBlank() || description.isBlank() || email.isBlank()) {
                        app.toast(app.s.fillRequired)
                        return@PixelButton
                    }
                    if (!agree) {
                        app.toast(app.s.agreeTermsFirst)
                        return@PixelButton
                    }
                    if (sending) return@PixelButton
                    sending = true
                    app.runSafe {
                        try {
                            val ad = app.api.submitAd(
                                NewAd(
                                    merchantName = merchant.trim(),
                                    districtId = district,
                                    category = category,
                                    headline = headline.trim(),
                                    description = description.trim(),
                                    imageUrl = imageUrl.trim().ifEmpty { null },
                                    linkUrl = link.trim().ifEmpty { null },
                                    phone = phone.trim().ifEmpty { null },
                                    offerText = offer.trim().ifEmpty { null },
                                    contactEmail = email.trim(),
                                    planDays = planDays,
                                ),
                            )
                            app.deals.myAds = listOf(ad) + app.deals.myAds.orEmpty()
                            if (ad.status == "approved") app.loadHomeAds()
                            app.back()
                            app.showDialog {
                                PixelDialogFrame(app.s.adSubmittedTitle, onDismiss = { app.closeDialog() }) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Mascot(size = 56.dp)
                                        Spacer(Modifier.width(8.dp))
                                        Text(if (ad.status == "approved") Yo.s.adLiveNow else Yo.s.adPendingReview, style = Yo.type.body, color = Yo.colors.text)
                                    }
                                }
                            }
                        } finally {
                            sending = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                color = c.accent,
                enabled = !sending,
                icon = PixelIcons.Megaphone,
            )
        }
    }
}

@Composable
fun MyAdsScreen(app: AppState) {
    val m = app.deals
    val s = Yo.s
    val c = Yo.colors
    val lang = Yo.lang
    LaunchedEffect(Unit) { m.loadMyAds() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 760.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PixelButton(s.submitAd, { app.push(Route.AdSubmit) }, color = c.accent, icon = PixelIcons.Plus)
            val list = m.myAds
            when {
                list == null -> LoadingBox()
                list.isEmpty() -> EmptyBox(s.noMyAds)
                else -> list.forEach { ad ->
                    PixelPanel(Modifier.fillMaxWidth(), padding = PaddingValues(10.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(ad.headline, style = Yo.type.title, color = c.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                PixelTag(s.adStatus(ad.status), color = adStatusColor(ad.status))
                            }
                            Text("${ad.merchantName} · ${districtName(ad.districtId, lang)} · ${s.adCategory(ad.category)}", style = Yo.type.label, color = c.textMuted)
                            val start = ad.startsAt
                            val end = ad.endsAt
                            if (start != null && end != null) Text(s.adPeriod(formatDate(start), formatDate(end)), style = Yo.type.label, color = c.text)
                            else Text(s.adPlanDays(ad.planDays), style = Yo.type.label, color = c.text)
                            Text(s.adStats(ad.impressions, ad.clicks), style = Yo.type.label, color = c.textMuted)
                            val note = ad.reviewNote
                            if (!note.isNullOrBlank()) Text(s.reviewNote(note), style = Yo.type.label, color = c.accent)
                            if (ad.status == "pending" || ad.status == "approved") {
                                PixelButton(s.withdrawAd, {
                                    app.showDialog {
                                        ConfirmDialog(s.withdrawAd, s.withdrawAdConfirm, s.withdrawAd, onConfirm = {
                                            app.runSafe {
                                                app.api.withdrawAd(ad.id)
                                                m.myAds = m.myAds?.map { if (it.id == ad.id) it.copy(status = "withdrawn") else it }
                                                app.loadHomeAds()
                                            }
                                        }, onDismiss = { app.closeDialog() }, danger = true)
                                    }
                                }, small = true, color = c.surface, contentColor = c.danger, icon = PixelIcons.Trash)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun adStatusColor(status: String) = when (status) {
    "approved" -> Yo.colors.success
    "pending" -> Yo.colors.warning
    "rejected" -> Yo.colors.danger
    else -> Yo.colors.surfaceAlt
}

@Composable
fun AdAdminScreen(app: AppState) {
    val s = Yo.s
    val c = Yo.colors
    val lang = Yo.lang
    var status by remember { mutableStateOf("pending") }
    var list by remember { mutableStateOf<List<Ad>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var notes by remember { mutableStateOf(mapOf<String, String>()) }
    LaunchedEffect(status) {
        list = null
        error = null
        try {
            list = app.api.adminAds(status).items
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            error = app.errorText(e)
            list = emptyList()
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 860.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MascotBubble(s.adminIntro)
            ChoiceChips(listOf("pending", "approved", "rejected", "withdrawn"), status, { s.adStatus(it) }, { status = it }, color = c.warning)
            val err = error
            if (err != null) ErrorBox(err)
            val items = list
            when {
                items == null -> LoadingBox()
                items.isEmpty() -> EmptyBox(s.noAdsInQueue)
                else -> items.forEach { ad ->
                    PixelPanel(Modifier.fillMaxWidth(), padding = PaddingValues(10.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(ad.headline, style = Yo.type.title, color = c.text)
                            Text("${ad.merchantName} · ${districtName(ad.districtId, lang)} · ${s.adCategory(ad.category)} · ${s.daysCount(ad.planDays)}", style = Yo.type.label, color = c.textMuted)
                            Text(ad.description, style = Yo.type.bodySmall, color = c.text)
                            Text(listOfNotNull(ad.offerText, ad.linkUrl, ad.phone, ad.contactEmail).joinToString(" · "), style = Yo.type.label, color = c.primary)
                            Text(s.submittedAt(formatDateTime(ad.createdAt)), style = Yo.type.label, color = c.textMuted)
                            if (status == "pending") {
                                PixelTextField(notes[ad.id].orEmpty(), { v -> notes = notes + (ad.id to v) }, placeholder = s.reviewNoteHint, maxLength = 200)
                                Row {
                                    PixelButton(s.approve, {
                                        app.runSafe {
                                            app.api.reviewAd(ad.id, "approve", notes[ad.id])
                                            list = list?.filter { it.id != ad.id }
                                            app.toast(app.s.approved)
                                            app.loadHomeAds()
                                        }
                                    }, small = true, color = c.success, icon = PixelIcons.Check)
                                    Spacer(Modifier.width(8.dp))
                                    PixelButton(s.reject, {
                                        app.runSafe {
                                            app.api.reviewAd(ad.id, "reject", notes[ad.id])
                                            list = list?.filter { it.id != ad.id }
                                            app.toast(app.s.rejected)
                                        }
                                    }, small = true, color = c.danger, icon = PixelIcons.Close)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
