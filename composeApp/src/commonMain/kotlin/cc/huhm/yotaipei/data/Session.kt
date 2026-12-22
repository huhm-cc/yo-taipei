package cc.huhm.yotaipei.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cc.huhm.yotaipei.KeyValueStore
import cc.huhm.yotaipei.Lang
import cc.huhm.yotaipei.defaultApiBase
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** 本機記住的其他帳號（切換帳號用） */
@Serializable
data class SavedAccount(val id: String, val username: String, val displayName: String, val avatarUrl: String? = null, val token: String)

/** 登入狀態與偏好（存在本機） */
class Session(private val store: KeyValueStore) {
    var token by mutableStateOf(store.get(KEY_TOKEN).orEmpty())
        private set
    var lang by mutableStateOf(if (store.get(KEY_LANG) == "en") Lang.EN else Lang.ZH)
        private set
    /** system（跟著手機或電腦）／light／dark；以前選過深色或淺色的照舊 */
    var theme by mutableStateOf(store.get(KEY_THEME) ?: when (store.get(KEY_DARK)) { "1" -> "dark"; "0" -> "light"; else -> "system" })
        private set
    var lastLat by mutableStateOf(store.get(KEY_LAT)?.toDoubleOrNull())
        private set
    var lastLng by mutableStateOf(store.get(KEY_LNG)?.toDoubleOrNull())
        private set
    var accountJson: String?
        get() = store.get(KEY_ACCOUNT)
        set(value) { if (value == null) store.remove(KEY_ACCOUNT) else store.put(KEY_ACCOUNT, value) }

    val apiBase: String get() = defaultApiBase().trimEnd('/')

    private val savedJson = Json { ignoreUnknownKeys = true }
    var savedAccounts by mutableStateOf(
        runCatching { savedJson.decodeFromString(ListSerializer(SavedAccount.serializer()), store.get(KEY_SAVED) ?: "[]") }.getOrDefault(emptyList()),
    )
        private set

    fun rememberAccount(a: SavedAccount) {
        savedAccounts = listOf(a) + savedAccounts.filter { it.id != a.id }.take(9)
        store.put(KEY_SAVED, savedJson.encodeToString(ListSerializer(SavedAccount.serializer()), savedAccounts))
    }

    fun forgetAccount(id: String) {
        savedAccounts = savedAccounts.filter { it.id != id }
        store.put(KEY_SAVED, savedJson.encodeToString(ListSerializer(SavedAccount.serializer()), savedAccounts))
    }

    val loggedIn: Boolean get() = token.isNotBlank()

    fun updateToken(value: String?) {
        token = value.orEmpty()
        if (value.isNullOrBlank()) store.remove(KEY_TOKEN) else store.put(KEY_TOKEN, value)
    }

    fun updateLang(value: Lang) {
        lang = value
        store.put(KEY_LANG, value.code)
    }

    fun updateTheme(value: String) {
        theme = value
        store.put(KEY_THEME, value)
    }

    // ---------------- 只存在這台裝置：最近看過、最近搜尋、常用地點 ----------------
    var recentPlaces by mutableStateOf(load("recent_places", ListSerializer(RecentPlace.serializer())))
        private set
    var recentSearches by mutableStateOf(load("recent_searches", ListSerializer(String.serializer())))
        private set
    var spots by mutableStateOf(load("spots", ListSerializer(NamedSpot.serializer())))
        private set

    private fun <T> load(key: String, s: kotlinx.serialization.KSerializer<List<T>>): List<T> =
        runCatching { savedJson.decodeFromString(s, store.get("x.$key") ?: "[]") }.getOrDefault(emptyList())

    fun visited(p: RecentPlace) {
        if (recentPlaces.firstOrNull() == p) return
        recentPlaces = (listOf(p) + recentPlaces.filter { it.id != p.id }).take(20)
        put("recent_places", savedJson.encodeToString(ListSerializer(RecentPlace.serializer()), recentPlaces))
    }

    fun searched(q: String) {
        val s = q.trim()
        if (s.length < 2) return
        // 「鼎」「鼎泰」「鼎泰豐」只留最後打完的那個
        recentSearches = (listOf(s) + recentSearches.filter { it != s && !s.startsWith(it) }).take(8)
        put("recent_searches", savedJson.encodeToString(ListSerializer(String.serializer()), recentSearches))
    }

    fun clearRecents() {
        recentPlaces = emptyList()
        recentSearches = emptyList()
        store.remove("x.recent_places")
        store.remove("x.recent_searches")
    }

    /** 家、公司等常用地點；spot = null 代表刪除 */
    fun saveSpot(label: String, spot: NamedSpot?) {
        spots = spots.filter { it.label != label } + listOfNotNull(spot)
        put("spots", savedJson.encodeToString(ListSerializer(NamedSpot.serializer()), spots))
    }

    fun updateLocation(lat: Double, lng: Double) {
        lastLat = lat
        lastLng = lng
        store.put(KEY_LAT, lat.toString())
        store.put(KEY_LNG, lng.toString())
    }

    fun get(key: String): String? = store.get("x.$key")
    fun put(key: String, value: String) = store.put("x.$key", value)

    private companion object {
        const val KEY_TOKEN = "session_token"
        const val KEY_ACCOUNT = "account_json"
        const val KEY_LANG = "lang"
        const val KEY_DARK = "dark"
        const val KEY_THEME = "theme"
        const val KEY_LAT = "last_lat"
        const val KEY_LNG = "last_lng"
        const val KEY_SAVED = "saved_accounts"
    }
}
