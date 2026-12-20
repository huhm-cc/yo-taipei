package cc.huhm.yotaipei

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cc.huhm.yotaipei.data.Account
import cc.huhm.yotaipei.data.AccountStats
import cc.huhm.yotaipei.data.Api
import cc.huhm.yotaipei.data.ApiException
import cc.huhm.yotaipei.data.Meta
import cc.huhm.yotaipei.data.Session
import cc.huhm.yotaipei.data.WeatherResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

enum class Tab { Explore, Threads, Transit, Essentials, Me }

sealed class Route {
    data class PlaceDetail(val id: String) : Route()
    data class PlaceList(val titleZh: String, val titleEn: String, val params: Map<String, String>) : Route()
    data object Themes : Route()
    data object Wheel : Route()
    data object Gacha : Route()
    data object Magazine : Route()
    data class Article(val id: String) : Route()
    data object NightMarkets : Route()
    data class NightMarket(val id: String) : Route()
    data object Rain : Route()
    data object Planner : Route()
    data class ThreadDetail(val id: String) : Route()
    data class Compose(val parentId: String? = null, val quoteId: String? = null, val preview: String? = null) : Route()
    data class Profile(val username: String) : Route()
    data class Facility(val type: String) : Route()
    data object Sos : Route()
    data object HelpCard : Route()
    data object Shopping : Route()
    data object Departure : Route()
    data object Alarm : Route()
    data object Favorites : Route()
    data object TripMap : Route()
    data object Itineraries : Route()
    data object Settings : Route()
    data object EditProfile : Route()
    data class Legal(val privacy: Boolean) : Route()
    data object AdSubmit : Route()
    data object MyAds : Route()
    data object AdAdmin : Route()
    data object About : Route()
    data object Download : Route()
    data object MapView : Route()
    data object Changelog : Route()
    data object Support : Route()
    data object Notifications : Route()
    data class Admin(val section: String = "overview") : Route()
    data object Nearby : Route()
    data object Radio : Route()
    data class Plan(val placeId: String?, val name: String? = null, val lat: Double? = null, val lng: Double? = null) : Route()
}

class AppState(val session: Session, val api: Api, val scope: CoroutineScope) {
    var account by mutableStateOf<Account?>(null)
    var stats by mutableStateOf(AccountStats())
    var meta by mutableStateOf<Meta?>(null)
    var weather by mutableStateOf<WeatherResponse?>(null)
    var tab by mutableStateOf(Tab.Explore)
    val stack = mutableStateListOf<Route>()
    var toastMessage by mutableStateOf<String?>(null)
    var dialog by mutableStateOf<(@Composable () -> Unit)?>(null)
    var locating by mutableStateOf(false)
    var unread by mutableStateOf(0)
    /** 附近商店（開著 App 時每分鐘更新） */
    var nearby by mutableStateOf<cc.huhm.yotaipei.data.NearbyShops?>(null)
    var nearbyLoading by mutableStateOf(false)
    /** 最新一次定位（不限大台北） */
    var liveLoc by mutableStateOf<Pair<Double, Double>?>(null)
    /** 使用者拒絕定位後就不再每分鐘跳出詢問 */
    var autoLocate = true
    private var lastNearbyAt = 0L
    /** 探索頁篩選（與網址同步）；version 變了代表是從網址帶進來的 */
    var explore by mutableStateOf(ExploreFilters())
    var exploreVersion by mutableStateOf(0)
    /** 登入後要開的網址（例如未登入時打開 /toilet） */
    var pendingPath: String? = null

    /** 由 App 注入的定位啟動器 */
    var locate: (() -> Unit)? = null
    private val locationWaiters = mutableListOf<(Pair<Double, Double>?) -> Unit>()

    val lat: Double? get() = session.lastLat
    val lng: Double? get() = session.lastLng
    val lang: Lang get() = session.lang

    init {
        session.accountJson?.let { raw -> account = runCatching { api.json.decodeFromString(Account.serializer(), raw) }.getOrNull() }
        api.onUnauthorized = { signOutLocal() }
    }

    fun tr(zh: String, en: String) = if (session.lang == Lang.ZH) zh else en

    fun navigate(route: Route) { stack.add(route) }

    fun back(): Boolean {
        if (dialog != null) { dialog = null; return true }
        if (stack.isNotEmpty()) { stack.removeAt(stack.lastIndex); return true }
        if (tab != Tab.Explore) { tab = Tab.Explore; return true }
        return false
    }

    /** 依網址打開畫面；回傳是否認得這個網址 */
    fun openPath(path: String?): Boolean {
        val target = Routes.parse(path) ?: return false
        tab = target.tab
        stack.clear()
        target.route?.let { stack.add(it) }
        val ex = target.explore ?: if (target.tab == Tab.Explore && target.route == null) ExploreFilters() else null
        if (ex != null && ex != explore) { explore = ex; exploreVersion++ }
        return true
    }

    fun refreshUnread() {
        if (!session.loggedIn) return
        scope.launch { runCatching { api.notifications(nowMillis() - 1) }.onSuccess { unread = it.unread } }
    }

    fun selectTab(t: Tab) {
        stack.clear()
        tab = t
    }

    fun toast(msg: String) { toastMessage = msg }

    fun errorText(e: Throwable): String = (e as? ApiException)?.message ?: e.message ?: tr("發生錯誤", "Something went wrong")

    /** 執行 API，錯誤顯示提示 */
    fun act(block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                toast(errorText(e))
                reportError(e)
            }
        }
    }

    /** 非 API 錯誤（程式例外）回報給後端，方便修 bug */
    fun reportError(e: Throwable) {
        if (e is cc.huhm.yotaipei.data.ApiException) return
        val msg = (e::class.simpleName ?: "Error") + ": " + (e.message ?: "") + "\n" + e.stackTraceToString().take(1500)
        scope.launch {
            runCatching {
                api.logError(if (platformIsWeb()) "web" else "android", appVersionName(), Routes.pathOf(tab, stack.lastOrNull(), explore), msg)
            }
        }
    }

    fun onSignedIn(acc: Account, token: String) {
        session.updateToken(token)
        updateAccount(acc)
        stack.clear()
        tab = Tab.Explore
        val p = pendingPath
        pendingPath = null
        if (p != null) openPath(p)
        refreshBasics()
    }

    fun updateAccount(acc: Account) {
        account = acc
        session.accountJson = api.json.encodeToString(Account.serializer(), acc)
        if (session.token.isNotBlank()) session.rememberAccount(cc.huhm.yotaipei.data.SavedAccount(acc.id, acc.username, acc.displayName, acc.avatarUrl, session.token))
    }

    /** 背景更新位置（Android 常駐通知；位置只存在手機） */
    var bgLocation by mutableStateOf(session.get("bg_location") != "0")
    fun updateBgLocation(v: Boolean) { bgLocation = v; session.put("bg_location", if (v) "1" else "0") }

    // ---------------- UPop Radio ----------------
    var radioChannel by mutableStateOf<cc.huhm.yotaipei.data.UpChannel?>(null)
    var radioState by mutableStateOf("idle")
    var radioSegment by mutableStateOf<cc.huhm.yotaipei.data.UpSegment?>(null)
    var radioCaption by mutableStateOf<String?>(null)

    /** 目前實際在播的網址（音樂時段會換成音樂串流） */
    var radioSourceUrl: String? = null

    fun playRadio(ch: cc.huhm.yotaipei.data.UpChannel) {
        radioChannel = ch
        radioSegment = ch.segment
        radioCaption = null
        radioState = "buffering"
        radioSourceUrl = ch.stream
        radioPlay(ch.stream, ch.streamFormat == "hls") { st -> radioState = st }
    }

    /** 切換播放來源（同一個就不動） */
    fun switchRadioSource(url: String, hls: Boolean) {
        if (radioChannel == null || radioSourceUrl == url) return
        radioSourceUrl = url
        radioPlay(url, hls) { st -> radioState = st }
    }

    fun stopRadio() {
        radioStop()
        radioChannel = null
        radioSegment = null
        radioCaption = null
        radioSourceUrl = null
        radioState = "idle"
    }

    // ---------------- 新版本偵測 ----------------
    var latestRelease by mutableStateOf<cc.huhm.yotaipei.data.AppRelease?>(null)

    /** 只比較主要版本號（1.2.0），測試版的 -build.N 不算新 */
    fun isNewer(latest: String, current: String): Boolean {
        fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 } + listOf(0, 0, 0)
        val a = parts(latest); val b = parts(current)
        for (i in 0..2) { if (a[i] != b[i]) return a[i] > b[i] }
        return false
    }

    fun updateAvailable(): cc.huhm.yotaipei.data.AppRelease? {
        val r = latestRelease ?: return null
        if (platformIsWeb() || r.apkUrl == null) return null
        return r.takeIf { isNewer(it.version, appVersionName()) }
    }

    /** 檢查新版；manual = 使用者自己按「檢查更新」 */
    fun checkUpdate(manual: Boolean = false, show: (cc.huhm.yotaipei.data.AppRelease) -> Unit) {
        if (platformIsWeb()) { if (manual) toast(tr("網頁版永遠是最新版本", "The web version is always up to date")); return }
        scope.launch {
            try {
                latestRelease = api.appLatest()
                val r = updateAvailable()
                when {
                    r != null && (manual || session.get("skip_version") != r.version) -> show(r)
                    manual -> toast(tr("已經是最新版本（${appVersionName()}）", "You're up to date"))
                }
            } catch (e: CancellationException) { throw e } catch (e: Throwable) { if (manual) toast(errorText(e)) }
        }
    }

    /** 切換到本機記住的另一個帳號 */
    fun switchAccount(a: cc.huhm.yotaipei.data.SavedAccount) {
        session.updateToken(a.token)
        session.accountJson = null
        account = null
        stack.clear()
        dialog = null
        tab = Tab.Explore
        unread = 0
        scope.launch {
            try {
                val me = api.me()
                updateAccount(me.account)
                stats = me.stats
                toast(tr("已切換到 @${me.account.username}", "Switched to @${me.account.username}"))
                refreshBasics()
            } catch (e: CancellationException) { throw e } catch (e: Throwable) {
                // 登入已失效：從清單移除並回到登入畫面
                session.forgetAccount(a.id)
                toast(tr("@${a.username} 的登入已過期，請重新登入", "Please sign in to @${a.username} again"))
            }
        }
    }

    /** 新增帳號：保留其他已登入帳號，回到登入畫面 */
    fun addAccount() {
        session.updateToken(null)
        session.accountJson = null
        account = null
        stack.clear()
        dialog = null
        tab = Tab.Explore
    }

    fun signOutLocal() {
        session.updateToken(null)
        session.accountJson = null
        account = null
        stack.clear()
        dialog = null
        tab = Tab.Explore
    }

    fun signOut() {
        scope.launch {
            val id = account?.id
            runCatching { api.logout() }
            if (id != null) session.forgetAccount(id)
            signOutLocal()
        }
    }

    fun refreshBasics() {
        if (!session.loggedIn) return
        scope.launch { runCatching { api.me() }.onSuccess { updateAccount(it.account); stats = it.stats } }
        scope.launch { runCatching { api.meta() }.onSuccess { meta = it } }
        loadWeather()
    }

    fun loadWeather() {
        scope.launch { runCatching { api.weather() }.onSuccess { weather = it } }
    }

    /** 要求定位；有結果時回呼（拒絕時回傳上次位置或 null） */
    fun requestLocation(onResult: (Pair<Double, Double>?) -> Unit = {}) {
        val launcher = locate
        if (launcher == null) { onResult(currentLocation()); return }
        locationWaiters.add(onResult)
        if (!locating) {
            locating = true
            launcher()
        }
    }

    fun onLocation(result: Pair<Double, Double>?) {
        locating = false
        if (result != null) liveLoc = result
        if (result != null) {
            val (la, ln) = result
            // 只接受大台北附近的座標，避免定位錯誤導致排序異常
            if (la in 24.6..25.4 && ln in 121.2..122.0) session.updateLocation(la, ln)
        }
        val waiters = locationWaiters.toList()
        locationWaiters.clear()
        waiters.forEach { it(currentLocation()) }
    }

    private var liveAt = 0L
    private var savedAt = 0L

    /** 持續定位的每一筆更新（只留在本機） */
    fun onLiveLocation(la: Double, ln: Double) {
        liveLoc = la to ln
        liveAt = nowMillis()
        // 本機記一下，方便下次打開時先用；不會上傳
        if (liveAt - savedAt > 60_000 && la in 24.6..25.4 && ln in 121.2..122.0) { savedAt = liveAt; session.updateLocation(la, ln) }
    }

    /** 取得位置並更新附近商店；force = 使用者手動要求 */
    fun tickNearby(force: Boolean = false) {
        if (!autoLocate && !force) return
        val live = liveLoc
        if (!force && live != null && nowMillis() - liveAt < 120_000) { refreshNearby(live); return }
        requestLocation { _ ->
            val loc = liveLoc
            if (loc == null) { if (!force) autoLocate = false; return@requestLocation }
            autoLocate = true
            refreshNearby(loc)
        }
    }

    fun refreshNearby(loc: Pair<Double, Double>) {
        if (nearbyLoading && nowMillis() - lastNearbyAt < 20_000) return
        lastNearbyAt = nowMillis()
        nearbyLoading = true
        scope.launch {
            try {
                var r = api.nearbyShops(loc.first, loc.second, 600)
                nearby = r
                // 第一次到新區域時，背景還在抓資料：稍後再補一次
                if (r.pending || (r.fetched > 0 && r.total < 5)) {
                    kotlinx.coroutines.delay(8_000)
                    r = api.nearbyShops(loc.first, loc.second, 600)
                    nearby = r
                }
            } catch (e: CancellationException) { throw e } catch (_: Throwable) { }
            nearbyLoading = false
        }
    }

    fun currentLocation(): Pair<Double, Double>? {
        val la = session.lastLat
        val ln = session.lastLng
        return if (la != null && ln != null) la to ln else null
    }

    /** 依目前位置推算行政區 */
    fun nearestDistrict(): String? {
        val loc = currentLocation() ?: return null
        val list = meta?.districts ?: return null
        return list.filter { it.lat != null && it.lng != null }.minByOrNull {
            val dl = it.lat!! - loc.first
            val dn = it.lng!! - loc.second
            dl * dl + dn * dn
        }?.id
    }
}
