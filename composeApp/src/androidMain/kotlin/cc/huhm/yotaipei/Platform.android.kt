package cc.huhm.yotaipei

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import java.io.ByteArrayOutputStream

/** 由 MainActivity 設定的 Application Context */
@SuppressLint("StaticFieldLeak")
object AndroidApp {
    lateinit var context: Context
}

actual fun platformName(): String = "Android ${android.os.Build.VERSION.RELEASE}"

actual fun platformIsWeb(): Boolean = false

actual fun defaultApiBase(): String = BuildConfig.API_BASE

actual fun nowMillis(): Long = System.currentTimeMillis()

actual fun appVersionName(): String = BuildConfig.APP_VERSION

actual fun openExternalUrl(url: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        AndroidApp.context.startActivity(intent)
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

/** 讀取相簿圖片 → 縮到 1024px 內 → JPEG 壓縮到約 600KB 以下 → data URL */
private fun encodeImageAsDataUrl(context: Context, uri: Uri): String? {
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / sample > 2048 || bounds.outHeight / sample > 2048) sample *= 2
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    val maxSide = 1024f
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
    } while (out.size > 600_000 && quality >= 25)
    return "data:image/jpeg;base64," + Base64.encodeToString(out, Base64.NO_WRAP)
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}
