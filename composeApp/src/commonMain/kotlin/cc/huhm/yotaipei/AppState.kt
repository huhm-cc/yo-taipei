package cc.huhm.yotaipei

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** 底部 5 格掌機導覽 */
enum class Tab { Explore, Feed, Planner, Transit, Deals }

/** 子頁面 */
sealed class Route {
    data class SpotDetail(val id: String) : Route()
    data object Favorites : Route()
    data class PostDetail(val id: String) : Route()
    data class ComposePost(val spotId: String? = null, val districtId: String? = null) : Route()
    data class WeatherDetail(val districtId: String) : Route()
    data object AdSubmit : Route()
    data object MyAds : Route()
    data object AdAdmin : Route()
    data object Settings : Route()
}

/** 全域 App 狀態：導覽、共用資料（Meta、氣象、景點清單、首頁廣告）與各頁面狀態 */
class AppState(val session: Session, val api: YoApi, private val scope: CoroutineScope) {
    var tab by mutableStateOf(Tab.Explore)
        private set
    val stack = mutableStateListOf<Route>()

    var meta by mutableStateOf<Meta?>(null)
    var weather by mutableStateOf<WeatherResponse?>(null)
    var weatherLoading by mutableStateOf(false)
    var weatherError by mutableStateOf<String?>(null)
    var allSpots by mutableStateOf<List<Spot>>(emptyList())
    var homeAds by mutableStateOf<List<Ad>>(emptyList())

    var toastMessage by mutableStateOf<String?>(null)
    var dialog by mutableStateOf<(@Composable () -> Unit)?>(null)
    var phoneFrame by mutableStateOf(false)

    val s: Strings get() = stringsFor(session.lang)

    val explore = ExploreModel(this)
    val feed = FeedModel(this)
    val planner = PlannerModel(this)
    val transit = TransitModel(this)
    val deals = DealsModel(this)

    fun selectTab(t: Tab) {
        tab = t
        stack.clear()
        dialog = null
    }

    fun push(route: Route) {
        stack.add(route)
    }

    fun back(): Boolean {
        if (dialog != null) {
            dialog = null
            return true
        }
        if (stack.isNotEmpty()) {
            stack.removeAt(stack.lastIndex)
            return true
        }
        return false
    }

    fun toast(message: String) {
        toastMessage = message
    }

    fun showDialog(content: @Composable () -> Unit) {
        dialog = content
    }

    fun closeDialog() {
        dialog = null
    }

    fun launch(block: suspend CoroutineScope.() -> Unit): Job = scope.launch(block = block)

    fun errorText(e: Throwable): String = when (e) {
        is ApiException -> e.message ?: s.genericError
        else -> s.genericError
    }

    /** 包裝 API 呼叫：失敗時以 toast 提示 */
    fun runSafe(block: suspend CoroutineScope.() -> Unit): Job = launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            toast(errorText(e))
        }
    }

    fun refreshBasics() {
        loadMeta()
        loadWeather()
        loadAllSpots()
        loadHomeAds()
    }

    fun loadMeta() = launch {
        try {
            meta = api.meta()
        } catch (e: CancellationException) {
            throw e
        } catch (ignored: Throwable) {
        }
    }

    fun loadWeather() = launch {
        weatherLoading = true
        weatherError = null
        try {
            weather = api.weather()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            weatherError = errorText(e)
        } finally {
            weatherLoading = false
        }
    }

    fun loadAllSpots() = launch {
        try {
            allSpots = api.spots().items
        } catch (e: CancellationException) {
            throw e
        } catch (ignored: Throwable) {
        }
    }

    fun loadHomeAds() = launch {
        try {
            homeAds = api.ads(limit = 6).items
        } catch (e: CancellationException) {
            throw e
        } catch (ignored: Throwable) {
        }
    }

    fun weatherFor(districtId: String?): DistrictWeather? =
        weather?.items?.firstOrNull { it.districtId == (districtId ?: "zhongzheng") }

    val weatherMap: Map<String, DistrictWeather>
        get() = weather?.items?.associateBy { it.districtId } ?: emptyMap()

    fun spotById(id: String?): Spot? = if (id == null) null else allSpots.firstOrNull { it.id == id }

    /** 點擊廣告：記錄點擊並顯示詳細資訊 */
    fun openAd(ad: Ad) {
        launch {
            try {
                api.clickAd(ad.id)
            } catch (e: CancellationException) {
                throw e
            } catch (ignored: Throwable) {
            }
        }
        showDialog { AdDetailDialog(this, ad) }
    }

    /** 顯示徽章解鎖慶祝 */
    fun celebrateBadge(districtId: String) {
        showDialog { BadgeUnlockedDialog(this, districtId) }
        deals.loadBadges()
    }
}
