package cc.huhm.yotaipei

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.random.Random

/** 使用者偏好與匿名裝置身分（存在本機） */
class Session(private val store: KeyValueStore) {
    val userId: String
    val userKey: String

    var lang by mutableStateOf(Lang.ZH)
        private set
    var dark by mutableStateOf(false)
        private set
    var apiBaseOverride by mutableStateOf("")
        private set
    var adminToken by mutableStateOf("")
        private set
    var nickname by mutableStateOf("")
        private set
    var rainPromptDismissedAt by mutableStateOf(0L)
        private set

    init {
        userId = store.get(KEY_ID) ?: ("yt-" + randomHex(20)).also { store.put(KEY_ID, it) }
        userKey = store.get(KEY_SECRET) ?: randomHex(40).also { store.put(KEY_SECRET, it) }
        lang = if (store.get(KEY_LANG) == Lang.EN.code) Lang.EN else Lang.ZH
        dark = store.get(KEY_DARK) == "1"
        apiBaseOverride = store.get(KEY_API).orEmpty()
        adminToken = store.get(KEY_ADMIN).orEmpty()
        nickname = store.get(KEY_NICK).orEmpty()
        rainPromptDismissedAt = store.get(KEY_RAIN)?.toLongOrNull() ?: 0L
    }

    val apiBase: String
        get() = apiBaseOverride.trim().ifEmpty { defaultApiBase() }.trimEnd('/')

    fun updateLang(value: Lang) {
        lang = value
        store.put(KEY_LANG, value.code)
    }

    fun updateDark(value: Boolean) {
        dark = value
        store.put(KEY_DARK, if (value) "1" else "0")
    }

    fun updateApiBase(value: String) {
        apiBaseOverride = value.trim()
        if (apiBaseOverride.isEmpty()) store.remove(KEY_API) else store.put(KEY_API, apiBaseOverride)
    }

    fun updateAdminToken(value: String) {
        adminToken = value.trim()
        if (adminToken.isEmpty()) store.remove(KEY_ADMIN) else store.put(KEY_ADMIN, adminToken)
    }

    fun updateNickname(value: String) {
        nickname = value
        store.put(KEY_NICK, value)
    }

    fun dismissRainPrompt() {
        rainPromptDismissedAt = nowMillis()
        store.put(KEY_RAIN, rainPromptDismissedAt.toString())
    }

    private companion object {
        const val KEY_ID = "user_id"
        const val KEY_SECRET = "user_key"
        const val KEY_LANG = "lang"
        const val KEY_DARK = "dark"
        const val KEY_API = "api_base"
        const val KEY_ADMIN = "admin_token"
        const val KEY_NICK = "nickname"
        const val KEY_RAIN = "rain_prompt"

        fun randomHex(length: Int): String {
            val chars = "0123456789abcdef"
            val r = Random(nowMillis() xor Random.nextLong())
            return buildString { repeat(length) { append(chars[r.nextInt(chars.length)]) } }
        }
    }
}
