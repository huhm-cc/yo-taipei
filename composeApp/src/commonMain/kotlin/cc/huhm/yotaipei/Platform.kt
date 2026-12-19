package cc.huhm.yotaipei

import androidx.compose.runtime.Composable

/** 簡單的鍵值儲存（Android = SharedPreferences、Web = localStorage） */
interface KeyValueStore {
    fun get(key: String): String?
    fun put(key: String, value: String)
    fun remove(key: String)
}

/** 平台名稱，例如 Android / Web */
expect fun platformName(): String

expect fun platformIsWeb(): Boolean

/** 預設 API 位址：Android 由 Gradle 設定、Web 使用目前網域 */
expect fun defaultApiBase(): String

expect fun nowMillis(): Long

expect fun openExternalUrl(url: String)

expect fun appVersionName(): String

expect fun createKeyValueStore(): KeyValueStore

/**
 * 選擇圖片並回傳 data URL（已縮圖壓縮），取消則回傳 null。
 * 回傳值是啟動選圖器的函式。
 */
@Composable
expect fun rememberImagePicker(onResult: (String?) -> Unit): () -> Unit

/** Android 返回鍵；Web 不處理 */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)
