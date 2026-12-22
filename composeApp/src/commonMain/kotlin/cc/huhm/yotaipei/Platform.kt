package cc.huhm.yotaipei

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily

/** 簡單的鍵值儲存（Android = SharedPreferences、Web = localStorage） */
interface KeyValueStore {
    fun get(key: String): String?
    fun put(key: String, value: String)
    fun remove(key: String)
}

expect fun platformIsWeb(): Boolean

/** 預設 API 位址：Android 由 Gradle 設定、Web 使用目前網域 */
expect fun defaultApiBase(): String

expect fun nowMillis(): Long

expect fun openExternalUrl(url: String)

expect fun appVersionName(): String

expect fun createKeyValueStore(): KeyValueStore

/** 分享文字或連結；回傳 false = 沒有分享面板，已改成複製到剪貼簿 */
expect fun shareText(text: String): Boolean

/** 朗讀（語音導覽）；lang = "zh-TW" / "en-US" */
expect fun speak(text: String, lang: String)

expect fun stopSpeaking()

/** 震動＋系統通知（下車提醒用） */
expect fun alertUser(title: String, body: String)

/** 網址參數（Web 用，Android 回傳 null） */
expect fun startupParam(name: String): String?

/** 選擇圖片並回傳 data URL（已縮圖壓縮），取消則回傳 null */
@Composable
expect fun rememberImagePicker(onResult: (String?) -> Unit): () -> Unit

/** 頭像用：裁成正方形、縮到 512px、自動壓縮到 200KB 左右 */
@Composable
expect fun rememberAvatarPicker(onResult: (String?) -> Unit): () -> Unit

/**
 * 從 data URL 裁出正方形並壓縮：left/top 是佔原圖寬／高的比例，size 是正方形邊長佔原圖寬的比例。
 * 回傳 JPEG data URL（約 200KB 以內）；失敗回傳 null。
 */
expect fun cropImageDataUrl(dataUrl: String, left: Float, top: Float, size: Float, outPx: Int, cb: (String?) -> Unit)

/** 取得目前位置；結果 (lat, lng) 或 null（拒絕／失敗） */
@Composable
expect fun rememberLocationRequester(onResult: (Pair<Double, Double>?) -> Unit): () -> Unit

/** Android 返回鍵；Web 不處理 */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

/** 介面字型：Android 用系統字型；Web 用打包的思源黑體 */
@Composable
expect fun appFontFamily(): FontFamily

/** 韓文字型（求助卡），Android 用系統字型 */
@Composable
expect fun koreanFontFamily(): FontFamily

/** 網址路徑：Web 是瀏覽器網址；Android 是通知或連結帶進來的路徑（讀一次就清掉） */
expect fun currentPath(): String?

/** 更新網址列（Web）；Android 不處理 */
expect fun setPath(path: String, replace: Boolean)

/** 瀏覽器分頁的標題（Web）；Android 不處理 */
expect fun setPageTitle(title: String)

/** 瀏覽器上一頁／下一頁；Android 是通知點進來時 */
expect fun onPathChanged(listener: (String) -> Unit)

/** 推播：Web 用 Push API（需 service worker）；Android 用本機通知＋背景定期檢查 */
interface PushController {
    val supported: Boolean
    /** "on" / "off" / "denied" / "unsupported" */
    fun status(cb: (String) -> Unit)
    /** 成功：Web 回傳訂閱 JSON、Android 回傳 "local"；失敗或拒絕回傳 null */
    fun enable(vapidKey: String, cb: (String?) -> Unit)
    /** Web 回傳取消的 endpoint */
    fun disable(cb: (String?) -> Unit)
}

@Composable
expect fun rememberPushController(): PushController

/** Cloudflare Turnstile（只有網頁版）；Android 直接回傳 null */
expect fun requestHumanToken(siteKey: String, cb: (String?) -> Unit)

suspend fun humanToken(siteKey: String?): String? {
    if (siteKey.isNullOrBlank() || !platformIsWeb()) return null
    return kotlinx.coroutines.suspendCancellableCoroutine { cont ->
        requestHumanToken(siteKey) { token -> if (cont.isActive) cont.resumeWith(Result.success(token)) }
    }
}

/** 持續追蹤位置（只留在本機，不上傳）；enabled 為 false 時停止 */
@Composable
expect fun LocationWatcher(enabled: Boolean, onUpdate: (Double, Double) -> Unit)

/** Android：App 退到背景時也繼續更新位置（常駐通知，位置只存在手機） */
expect fun setBackgroundLocation(enabled: Boolean)
expect fun backgroundLocationSupported(): Boolean
/** 背景期間最後一次的位置（只存在本機） */
expect fun backgroundLastLocation(): Pair<Double, Double>?

/** 下載新版並開啟安裝畫面（Android）；網頁版直接開連結。progress 0..100 */
expect fun downloadAndInstall(url: String, version: String, onProgress: (Int) -> Unit, onDone: (Boolean, String?) -> Unit)

/** 電台播放：HLS 或一般串流 */
expect fun radioPlay(url: String, hls: Boolean, onState: (String) -> Unit)
expect fun radioStop()
/** 播放器落後直播多少毫秒（字幕對齊用），不知道就回 null */
expect fun radioLatencyMs(): Long?
/** 目前播到的節目時間（HLS 的 PROGRAM-DATE-TIME，毫秒）；字幕用這個對齊最準 */
expect fun radioProgramTimeMs(): Long?

/** App 或分頁現在有沒有在畫面上（背景時停止輪詢，省電省流量） */
@Composable
expect fun rememberAppVisible(): androidx.compose.runtime.State<Boolean>

/** 系統播放控制（通知、鎖定畫面）上顯示的頻道與節目名稱 */
expect fun radioSetInfo(title: String, subtitle: String)
