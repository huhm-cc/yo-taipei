package cc.huhm.yotaipei.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cc.huhm.yotaipei.AppState
import cc.huhm.yotaipei.Route
import cc.huhm.yotaipei.t
import cc.huhm.yotaipei.ui.Chip
import cc.huhm.yotaipei.ui.ChipRow
import cc.huhm.yotaipei.ui.DialogFrame
import cc.huhm.yotaipei.ui.Field
import cc.huhm.yotaipei.ui.PixelMap
import cc.huhm.yotaipei.ui.PrimaryButton
import cc.huhm.yotaipei.ui.SecondaryButton
import cc.huhm.yotaipei.ui.Yo
import kotlin.math.abs

/** 要和後端 shops.js 的 PLACE_TYPES 一致 */
private val PLACE_TYPES = listOf(
    Triple("restaurant", "餐廳", "Restaurant"), Triple("snack", "小吃", "Street food"), Triple("cafe", "咖啡館", "Cafe"), Triple("drink", "手搖飲", "Drinks"),
    Triple("dessert", "甜點", "Dessert"), Triple("bakery", "烘焙", "Bakery"), Triple("bar", "酒吧", "Bar"),
    Triple("attraction", "景點", "Attraction"), Triple("temple", "寺廟", "Temple"), Triple("park", "公園", "Park"), Triple("museum", "博物館", "Museum"), Triple("gallery", "藝廊", "Gallery"),
    Triple("hotel", "飯店", "Hotel"), Triple("hostel", "民宿", "Guesthouse"),
    Triple("shop", "商店", "Shop"), Triple("convenience", "便利商店", "Convenience"), Triple("mall", "百貨公司", "Mall"), Triple("bookstore", "書店", "Bookstore"), Triple("market", "市場", "Market"),
    Triple("service", "服務據點", "Service"), Triple("pharmacy", "藥局", "Pharmacy"), Triple("clinic", "診所", "Clinic"),
)

/** 管理員手動新增地點：送出就寫進資料庫 */
@Composable
internal fun AdminAddPlace(app: AppState) {
    var form by remember { mutableStateOf(0) }
    // 新增完換一張空白表單
    key(form) { AddPlaceForm(app) { form++ } }
}

@Composable
private fun AddPlaceForm(app: AppState, onSaved: () -> Unit) {
    val c = Yo.colors
    var name by remember { mutableStateOf("") }
    var nameEn by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var hours by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var website by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    // center：地圖要移到哪裡；point：十字目前對準的位置，沒選過就是 null
    var center by remember { mutableStateOf(app.currentLocation() ?: (25.0478 to 121.5170)) }
    var recenter by remember { mutableStateOf(0) }
    var point by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var locating by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    fun moveTo(p: Pair<Double, Double>) { center = p; point = p; recenter++ }

    fun save(force: Boolean) {
        val p = point ?: return
        if (saving) return
        saving = true
        app.act {
            try {
                val fields = mapOf("name" to name, "nameEn" to nameEn, "type" to type, "address" to address, "hours" to hours, "phone" to phone, "website" to website, "desc" to desc)
                val r = app.api.adminCreatePlace(fields, p.first, p.second, force)
                val dup = r.duplicate
                val id = r.id
                if (dup != null) {
                    app.dialog = {
                        DialogFrame(t("附近已經有同名的地點", "A place with this name is already here"), { app.dialog = null }) {
                            Text(dup.name, style = Yo.type.bodyStrong, color = Yo.colors.text)
                            dup.address?.let { Text(it, style = Yo.type.small, color = Yo.colors.textSecondary) }
                            Spacer(Modifier.height(16.dp))
                            PrimaryButton(t("看現有的", "Open it"), { app.dialog = null; app.navigate(Route.PlaceDetail(dup.id)) }, Modifier.fillMaxWidth())
                            Spacer(Modifier.height(8.dp))
                            SecondaryButton(t("還是要新增", "Add anyway"), { app.dialog = null; save(true) }, Modifier.fillMaxWidth())
                        }
                    }
                } else if (id != null) {
                    app.toast(
                        if (r.hoursUnreadable) app.tr("已新增；營業時間看不懂，會照原文顯示", "Added. Hours couldn't be read, so they're shown as typed")
                        else app.tr("已新增到資料庫", "Added to the database"),
                    )
                    onSaved()
                    app.navigate(Route.PlaceDetail(id))
                }
            } finally { saving = false }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Field(name, { name = it }, t("名稱", "Name"), t("例如：阿姨麵店", "e.g. Auntie's Noodles"))
        Column {
            Text(t("類型", "Type"), style = Yo.type.label, color = c.textSecondary)
            ChipRow(Modifier.padding(top = 6.dp)) {
                PLACE_TYPES.forEach { (id, zh, en) -> Chip(t(zh, en), type == id, { type = id }) }
            }
        }
        Field(address, { address = it }, t("地址或地圖連結", "Address or map link"), t("例如：臺北市大安區永康街1號", "e.g. No. 1, Yongkang St"))
        SecondaryButton(if (locating) t("尋找中…", "Finding…") else t("在地圖上找到這裡", "Find on map"), {
            if (!locating && address.isNotBlank()) {
                locating = true
                app.act {
                    try {
                        val r = app.api.adminLocate(address.trim())
                        moveTo(r.lat to r.lng)
                        if (address.contains("://")) address = r.address ?: ""
                        r.name?.let { if (name.isBlank()) name = it }
                        if (r.approx) app.toast(app.tr("只找到這條路，請把十字對準正確位置", "Only the street was found. Move the map to the exact spot"))
                    } finally { locating = false }
                }
            }
        }, Modifier.fillMaxWidth())
        Column {
            Text(t("位置", "Location"), style = Yo.type.label, color = c.textSecondary)
            Text(
                if (point == null) t("拖曳地圖，把十字對準這個地點", "Drag the map to put the cross on the place") else t("已選好位置，可以再拖曳微調", "Location set. Drag to fine-tune"),
                style = Yo.type.small, color = if (point == null) c.accent else c.textMuted,
            )
            Spacer(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(280.dp)) {
                PixelMap(
                    app.api, center.first, center.second, emptyList(), Modifier.fillMaxSize(), zoom = 17, recenter = recenter,
                    me = app.currentLocation(),
                    onLocate = { app.currentLocation()?.let { moveTo(it) } },
                    onViewport = { v ->
                        // 地圖剛打開也會回報一次，真的移動過才算選好
                        if (point != null || abs(v.lat - center.first) > 0.00003 || abs(v.lng - center.second) > 0.00003) point = v.lat to v.lng
                    },
                )
                Box(Modifier.align(Alignment.Center).size(width = 28.dp, height = 4.dp).background(c.accent))
                Box(Modifier.align(Alignment.Center).size(width = 4.dp, height = 28.dp).background(c.accent))
            }
        }
        Field(hours, { hours = it }, t("營業時間（選填）", "Hours (optional)"), t("例如：週一公休 11:00-20:00", "e.g. Mo-Su 11:00-20:00"))
        Field(phone, { phone = it }, t("電話（選填）", "Phone (optional)"), "")
        Field(website, { website = it }, t("網站（選填）", "Website (optional)"), "https://")
        Field(nameEn, { nameEn = it }, t("英文名稱（選填）", "English name (optional)"), "")
        Field(desc, { desc = it }, t("介紹（選填）", "Description (optional)"), "", singleLine = false, minLines = 3)
        PrimaryButton(t("新增地點", "Add place"), { save(false) }, Modifier.fillMaxWidth(), enabled = name.isNotBlank() && type.isNotEmpty() && point != null && !address.contains("://"), loading = saving)
    }
}
