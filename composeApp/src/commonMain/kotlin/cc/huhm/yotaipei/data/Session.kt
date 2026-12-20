package cc.huhm.yotaipei.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cc.huhm.yotaipei.KeyValueStore
import cc.huhm.yotaipei.Lang
import cc.huhm.yotaipei.defaultApiBase
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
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
    var dark by mutableStateOf(store.get(KEY_DARK) == "1")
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

    fun updateDark(value: Boolean) {
        dark = value
        store.put(KEY_DARK, if (value) "1" else "0")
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
        const val KEY_LAT = "last_lat"
        const val KEY_LNG = "last_lng"
        const val KEY_SAVED = "saved_accounts"
    }
}
