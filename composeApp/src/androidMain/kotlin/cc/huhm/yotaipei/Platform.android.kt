package cc.huhm.yotaipei

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.io.ByteArrayOutputStream
import java.util.Locale

/** 由 MainActivity 設定的 Application Context */
@SuppressLint("StaticFieldLeak")
object AndroidApp {
    lateinit var context: Context
    /** App 有沒有在前景（MainActivity 更新） */
    val visible = androidx.compose.runtime.mutableStateOf(true)
    var pendingPath: String? = null
    private var pathListener: ((String) -> Unit)? = null
    fun setPathListener(l: (String) -> Unit) { pathListener = l }
    fun deliverPath(path: String) {
        val l = pathListener
        if (l != null) l(path) else pendingPath = path
    }
}

actual fun platformIsWeb(): Boolean = false

actual fun defaultApiBase(): String = BuildConfig.API_BASE

actual fun nowMillis(): Long = System.currentTimeMillis()

actual fun appVersionName(): String = BuildConfig.APP_VERSION

actual fun startupParam(name: String): String? = null

actual fun openExternalUrl(url: String) {
    runCatching {
        val action = if (url.startsWith("tel:")) Intent.ACTION_DIAL else Intent.ACTION_VIEW
        val intent = Intent(action, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        AndroidApp.context.startActivity(intent)
    }
}

actual fun shareText(text: String): Boolean {
    runCatching {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        AndroidApp.context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    return true
}

@Composable
actual fun rememberAppVisible(): androidx.compose.runtime.State<Boolean> = AndroidApp.visible

// ---------------- 語音導覽 ----------------
private object Speech {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: Pair<String, String>? = null

    fun speak(text: String, lang: String) {
        val engine = tts
        if (engine == null) {
            pending = text to lang
            tts = TextToSpeech(AndroidApp.context) { status ->
                ready = status == TextToSpeech.SUCCESS
                pending?.let { (t, l) -> if (ready) say(t, l) }
                pending = null
            }
            return
        }
        if (ready) say(text, lang) else pending = text to lang
    }

    private fun say(text: String, lang: String) {
        val engine = tts ?: return
        engine.language = if (lang.startsWith("zh")) Locale.TAIWAN else Locale.US
        // TTS 單次長度有限，切段朗讀
        val chunks = text.chunked(TextToSpeech.getMaxSpeechInputLength().coerceAtMost(3000))
        chunks.forEachIndexed { i, c -> engine.speak(c, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "yt-$i") }
    }

    fun stop() { tts?.stop() }
}

actual fun speak(text: String, lang: String) = Speech.speak(text, lang)

actual fun stopSpeaking() = Speech.stop()

// ---------------- 下車提醒 ----------------
@Suppress("DEPRECATION")
actual fun alertUser(title: String, body: String) {
    val ctx = AndroidApp.context
    runCatching {
        val vibrator = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        if (Build.VERSION.SDK_INT >= 26) vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400, 200, 600), -1))
        else vibrator?.vibrate(1200)
    }
    runCatching {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel("alarm", "下車提醒", NotificationManager.IMPORTANCE_HIGH))
        }
        val n = NotificationCompat.Builder(ctx, "alarm")
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(1001, n)
    }
}

private class PrefsStore(context: Context) : KeyValueStore {
    private val prefs = context.getSharedPreferences("yotaipei", Context.MODE_PRIVATE)
    override fun get(key: String): String? = prefs.getString(key, null)
    override fun put(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }
    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }
}

actual fun createKeyValueStore(): KeyValueStore = PrefsStore(AndroidApp.context)

@Composable
actual fun rememberImagePicker(onResult: (String?) -> Unit): () -> Unit {
    val context = LocalContext.current
    val callback = rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) {
            callback.value(null)
        } else {
            callback.value(runCatching { encodeImageAsDataUrl(context, uri) }.getOrNull())
        }
    }
    return { launcher.launch("image/*") }
}

@Composable
actual fun rememberAvatarPicker(onResult: (String?) -> Unit): () -> Unit {
    val context = LocalContext.current
    val callback = rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        callback.value(if (uri == null) null else runCatching { encodeImageAsDataUrl(context, uri, 512f, true, 200_000) }.getOrNull())
    }
    return { launcher.launch("image/*") }
}

/** 手機拍的照片常常是「橫著存、附註要轉幾度」：照 EXIF 轉正，不然上傳後會躺著 */
private fun upright(bmp: Bitmap, bytes: ByteArray): Bitmap {
    val o = runCatching {
        android.media.ExifInterface(java.io.ByteArrayInputStream(bytes)).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL)
    }.getOrDefault(android.media.ExifInterface.ORIENTATION_NORMAL)
    val m = android.graphics.Matrix()
    when (o) {
        android.media.ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
        android.media.ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
        android.media.ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
        android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
        android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
        android.media.ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
        android.media.ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
        else -> return bmp
    }
    return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
}

/** 讀取相簿圖片 → 縮到 1024px 內 → JPEG 壓縮到約 600KB 以下 → data URL */
private fun encodeImageAsDataUrl(context: Context, uri: Uri, maxSideArg: Float = 1024f, square: Boolean = false, maxBytes: Int = 600_000): String? {
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / sample > 2048 || bounds.outHeight / sample > 2048) sample *= 2
    val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })?.let { upright(it, bytes) } ?: return null
    val decoded = if (square) {
        val side = minOf(raw.width, raw.height)
        Bitmap.createBitmap(raw, (raw.width - side) / 2, (raw.height - side) / 2, side, side)
    } else raw
    val maxSide = maxSideArg
    val scale = minOf(1f, maxSide / maxOf(decoded.width, decoded.height))
    val bitmap = if (scale < 1f) {
        Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt().coerceAtLeast(1), (decoded.height * scale).toInt().coerceAtLeast(1), true)
    } else {
        decoded
    }
    var quality = 85
    var out: ByteArray
    do {
        val bos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, bos)
        out = bos.toByteArray()
        quality -= 15
    } while (out.size > maxBytes && quality >= 25)
    return "data:image/jpeg;base64," + Base64.encodeToString(out, Base64.NO_WRAP)
}

// ---------------- 定位 ----------------
private fun hasLocationPermission(ctx: Context): Boolean =
    ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

@SuppressLint("MissingPermission")
private fun fetchLocation(ctx: Context, done: (Pair<Double, Double>?) -> Unit) {
    val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    if (lm == null || !hasLocationPermission(ctx)) { done(null); return }
    try {
        val providers = lm.getProviders(true)
        val last: Location? = providers.mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }.maxByOrNull { it.time }
        if (last != null && System.currentTimeMillis() - last.time < 5 * 60_000) {
            done(last.latitude to last.longitude); return
        }
        val provider = when {
            providers.contains(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            providers.contains(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            else -> null
        }
        if (provider == null) { done(last?.let { it.latitude to it.longitude }); return }
        if (Build.VERSION.SDK_INT >= 30) {
            lm.getCurrentLocation(provider, null, ContextCompat.getMainExecutor(ctx)) { loc ->
                val l = loc ?: last
                done(l?.let { it.latitude to it.longitude })
            }
        } else {
            @Suppress("DEPRECATION")
            lm.requestSingleUpdate(provider, { loc -> done(loc.latitude to loc.longitude) }, Looper.getMainLooper())
        }
    } catch (e: Throwable) {
        done(null)
    }
}

@Composable
actual fun rememberLocationRequester(onResult: (Pair<Double, Double>?) -> Unit): () -> Unit {
    val context = LocalContext.current
    val callback = rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants.values.any { it }) fetchLocation(context) { callback.value(it) } else callback.value(null)
    }
    return remember {
        {
            if (hasLocationPermission(context)) fetchLocation(context) { callback.value(it) }
            else launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}

@Composable
actual fun appFontFamily(): FontFamily = FontFamily.Default

@Composable
actual fun koreanFontFamily(): FontFamily = FontFamily.Default


// ---------------- 路徑（通知／連結） ----------------
actual fun currentPath(): String? = AndroidApp.pendingPath.also { AndroidApp.pendingPath = null }

actual fun setPath(path: String, replace: Boolean) {}

actual fun setPageTitle(title: String) {}

actual fun onPathChanged(listener: (String) -> Unit) = AndroidApp.setPathListener(listener)

// ---------------- 通知（本機通知＋WorkManager 每 15 分鐘檢查） ----------------
private const val PUSH_PREF = "push_enabled"
private const val WORK_NAME = "yotaipei-notifications"

private fun pushPrefs() = AndroidApp.context.getSharedPreferences("yotaipei", Context.MODE_PRIVATE)

private fun notificationsAllowed(ctx: Context): Boolean =
    Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

private fun schedulePolling(ctx: Context) {
    val req = androidx.work.PeriodicWorkRequestBuilder<NotificationWorker>(15, java.util.concurrent.TimeUnit.MINUTES)
        .setConstraints(androidx.work.Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build())
        .build()
    androidx.work.WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(WORK_NAME, androidx.work.ExistingPeriodicWorkPolicy.UPDATE, req)
}

@Composable
actual fun rememberPushController(): PushController {
    val pending = remember { arrayOfNulls<(String?) -> Unit>(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val cb = pending[0]
        pending[0] = null
        if (granted) {
            pushPrefs().edit().putString(PUSH_PREF, "1").apply()
            schedulePolling(AndroidApp.context)
            cb?.invoke("local")
        } else cb?.invoke(null)
    }
    return remember {
        object : PushController {
            override val supported: Boolean = true
            override fun status(cb: (String) -> Unit) {
                val ctx = AndroidApp.context
                cb(if (pushPrefs().getString(PUSH_PREF, null) == "1" && notificationsAllowed(ctx)) "on" else "off")
            }
            override fun enable(vapidKey: String, cb: (String?) -> Unit) {
                val ctx = AndroidApp.context
                if (notificationsAllowed(ctx)) {
                    pushPrefs().edit().putString(PUSH_PREF, "1").apply()
                    schedulePolling(ctx)
                    cb("local")
                } else {
                    pending[0] = cb
                    launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            override fun disable(cb: (String?) -> Unit) {
                pushPrefs().edit().remove(PUSH_PREF).apply()
                androidx.work.WorkManager.getInstance(AndroidApp.context).cancelUniqueWork(WORK_NAME)
                cb(null)
            }
        }
    }
}

/** 背景檢查新通知並顯示（App 沒開時也會跑，最短間隔 15 分鐘） */
class NotificationWorker(ctx: Context, params: androidx.work.WorkerParameters) : androidx.work.CoroutineWorker(ctx, params) {
    override suspend fun doWork(): androidx.work.ListenableWorker.Result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val prefs = applicationContext.getSharedPreferences("yotaipei", Context.MODE_PRIVATE)
        val token = prefs.getString("session_token", null)
        if (token.isNullOrBlank() || prefs.getString(PUSH_PREF, null) != "1") return@withContext androidx.work.ListenableWorker.Result.success()
        val since = prefs.getString("notify_since", null)?.toLongOrNull() ?: (System.currentTimeMillis() - 3600_000L)
        val en = prefs.getString("lang", null) == "en"
        try {
            val conn = java.net.URL("${BuildConfig.API_BASE.trimEnd('/')}/api/notifications?since=$since").openConnection() as java.net.HttpURLConnection
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            if (conn.responseCode != 200) return@withContext androidx.work.ListenableWorker.Result.success()
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val items = org.json.JSONObject(body).optJSONArray("items") ?: org.json.JSONArray()
            var newest = since
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("social", if (en) "Activity" else "動態通知", NotificationManager.IMPORTANCE_DEFAULT))
            for (i in (items.length() - 1) downTo 0) {
                val n = items.getJSONObject(i)
                val created = n.optLong("createdAt")
                if (created > newest) newest = created
                if (n.optBoolean("read") || !notificationsAllowed(applicationContext)) continue
                val title = n.optString(if (en) "titleEn" else "titleZh")
                val text = n.optString(if (en) "bodyEn" else "bodyZh")
                val path = n.optString("url").takeIf { it.isNotBlank() && it != "null" }
                    ?: n.optString("threadId").takeIf { it.isNotBlank() && it != "null" }?.let { "/post/$it" } ?: "/notifications"
                val intent = Intent(applicationContext, MainActivity::class.java).putExtra("path", path).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                val pi = android.app.PendingIntent.getActivity(applicationContext, n.optString("id").hashCode(), intent, android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
                val notif = NotificationCompat.Builder(applicationContext, "social")
                    .setSmallIcon(R.drawable.ic_notify)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .build()
                nm.notify(n.optString("id").hashCode(), notif)
            }
            prefs.edit().putString("notify_since", newest.toString()).apply()
            androidx.work.ListenableWorker.Result.success()
        } catch (e: Exception) {
            androidx.work.ListenableWorker.Result.retry()
        }
    }
}

actual fun requestHumanToken(siteKey: String, cb: (String?) -> Unit) = cb(null)


actual fun cropImageDataUrl(dataUrl: String, left: Float, top: Float, size: Float, outPx: Int, cb: (String?) -> Unit) {
    val result = runCatching {
        val b64 = dataUrl.substringAfter("base64,")
        val bytes = Base64.decode(b64, Base64.DEFAULT)
        val src = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching null
        val side = (size * src.width).toInt().coerceIn(1, minOf(src.width, src.height))
        val x = (left * src.width).toInt().coerceIn(0, src.width - side)
        val y = (top * src.height).toInt().coerceIn(0, src.height - side)
        val cropped = Bitmap.createBitmap(src, x, y, side, side)
        val scaled = Bitmap.createScaledBitmap(cropped, outPx, outPx, true)
        var q = 88
        var out: ByteArray
        do {
            val bos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, q, bos)
            out = bos.toByteArray()
            q -= 10
        } while (out.size > 200_000 && q >= 30)
        "data:image/jpeg;base64," + Base64.encodeToString(out, Base64.NO_WRAP)
    }.getOrNull()
    cb(result)
}
