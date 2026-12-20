package cc.huhm.yotaipei

import android.Manifest
import android.annotation.SuppressLint
import android.app.DownloadManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.io.File

private fun hasLoc(ctx: Context): Boolean =
    ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

// ---------------- 即時位置 ----------------
@SuppressLint("MissingPermission")
@Composable
actual fun LocationWatcher(enabled: Boolean, onUpdate: (Double, Double) -> Unit) {
    val ctx = LocalContext.current
    val cb = rememberUpdatedState(onUpdate)
    DisposableEffect(enabled) {
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        if (!enabled || lm == null || !hasLoc(ctx)) return@DisposableEffect onDispose { }
        var best: Location? = null
        val listener = object : LocationListener {
            override fun onLocationChanged(l: Location) {
                // GPS 比網路定位準；網路定位只在沒有新 GPS 時採用
                val b = best
                if (b != null && b.provider == LocationManager.GPS_PROVIDER && l.provider != LocationManager.GPS_PROVIDER && l.time - b.time < 20_000) return
                best = l
                cb.value(l.latitude, l.longitude)
            }
            @Deprecated("old API") override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
            override fun onProviderEnabled(p: String) {}
            override fun onProviderDisabled(p: String) {}
        }
        val providers = lm.getProviders(true)
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            if (p in providers) runCatching { lm.requestLocationUpdates(p, 2_000L, 2f, listener, Looper.getMainLooper()) }
        }
        onDispose { runCatching { lm.removeUpdates(listener) } }
    }
}

// ---------------- 背景位置（前景服務，只存在手機） ----------------
private fun prefs() = AndroidApp.context.getSharedPreferences("yotaipei", Context.MODE_PRIVATE)

actual fun backgroundLocationSupported(): Boolean = true

actual fun backgroundLastLocation(): Pair<Double, Double>? {
    val p = prefs()
    val la = p.getString("bg_lat", null)?.toDoubleOrNull() ?: return null
    val ln = p.getString("bg_lng", null)?.toDoubleOrNull() ?: return null
    return la to ln
}

actual fun setBackgroundLocation(enabled: Boolean) {
    val ctx = AndroidApp.context
    val i = Intent(ctx, LocationService::class.java)
    if (!enabled) { runCatching { ctx.stopService(i) }; return }
    if (!hasLoc(ctx)) return
    runCatching { ContextCompat.startForegroundService(ctx, i) }
}

class LocationService : Service() {
    private var lm: LocationManager? = null
    private val listener = object : LocationListener {
        override fun onLocationChanged(l: Location) {
            prefs().edit().putString("bg_lat", l.latitude.toString()).putString("bg_lng", l.longitude.toString()).putLong("bg_at", l.time).apply()
        }
        @Deprecated("old API") override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
        override fun onProviderEnabled(p: String) {}
        override fun onProviderDisabled(p: String) {}
    }

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("MissingPermission")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("location", "位置更新", NotificationManager.IMPORTANCE_MIN))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n: Notification = NotificationCompat.Builder(this, "location")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("遊台北正在更新你的位置")
            .setContentText("位置只存在這支手機，不會上傳。可在「我的 → 設定」關閉")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(open)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(42, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION) else startForeground(42, n)
        } catch (e: Throwable) { stopSelf(); return START_NOT_STICKY }
        if (!hasLoc(this)) { stopSelf(); return START_NOT_STICKY }
        if (lm == null) {
            lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            val providers = lm?.getProviders(true).orEmpty()
            for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
                if (p in providers) runCatching { lm?.requestLocationUpdates(p, 30_000L, 20f, listener, Looper.getMainLooper()) }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        runCatching { lm?.removeUpdates(listener) }
        super.onDestroy()
    }
}

// ---------------- 下載並安裝新版 ----------------
actual fun downloadAndInstall(url: String, version: String, onProgress: (Int) -> Unit, onDone: (Boolean, String?) -> Unit) {
    val ctx = AndroidApp.context
    val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
    if (dm == null) { openExternalUrl(url); onDone(false, null); return }
    val name = "YoTaipei-v$version.apk"
    val dir = ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
    val file = File(dir, name)
    if (file.exists()) file.delete()
    val id = try {
        dm.enqueue(
            DownloadManager.Request(Uri.parse(url))
                .setTitle("遊台北 $version")
                .setDescription("正在下載新版")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationInExternalFilesDir(ctx, Environment.DIRECTORY_DOWNLOADS, name),
        )
    } catch (e: Throwable) { openExternalUrl(url); onDone(false, e.message); return }
    val handler = Handler(Looper.getMainLooper())
    val poll = object : Runnable {
        override fun run() {
            val c = runCatching { dm.query(DownloadManager.Query().setFilterById(id)) }.getOrNull()
            if (c == null || !c.moveToFirst()) { c?.close(); onDone(false, "下載失敗"); return }
            val status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
            c.close()
            when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    onProgress(100)
                    val ok = installApk(ctx, file)
                    onDone(ok, if (ok) null else "無法開啟安裝畫面")
                }
                DownloadManager.STATUS_FAILED -> onDone(false, "下載失敗，請稍後再試")
                else -> {
                    if (total > 0) onProgress(((done * 100) / total).toInt().coerceIn(0, 99))
                    handler.postDelayed(this, 500)
                }
            }
        }
    }
    handler.post(poll)
}

private fun installApk(ctx: Context, file: File): Boolean = runCatching {
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
    val i = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    ctx.startActivity(i)
    true
}.getOrDefault(false)

// ---------------- 電台播放 ----------------
@SuppressLint("StaticFieldLeak")
private var player: ExoPlayer? = null

private var radioGen = 0

actual fun radioPlay(url: String, hls: Boolean, onState: (String) -> Unit) {
    val ctx = AndroidApp.context
    radioStop()
    val gen = ++radioGen
    val p = ExoPlayer.Builder(ctx).build().also { player = it }
    val handler = Handler(Looper.getMainLooper())
    var tries = 0
    val item = MediaItem.Builder().setUri(url).apply { if (hls) setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8) }.build()
    p.addListener(object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            if (gen != radioGen) return
            onState(when (state) { Player.STATE_BUFFERING -> "buffering"; Player.STATE_READY -> "playing"; Player.STATE_ENDED -> "buffering"; else -> "idle" })
            if (state == Player.STATE_READY) tries = 0
        }
        override fun onPlayerError(error: PlaybackException) {
            if (gen != radioGen) return
            // 頻道剛醒來時播放清單是空的：等幾秒重試
            tries++
            if (tries > 15) { onState("error"); return }
            onState("buffering")
            handler.postDelayed({ if (gen == radioGen && player === p) { p.setMediaItem(item); p.prepare(); p.playWhenReady = true } }, 4000)
        }
    })
    p.setMediaItem(item)
    p.prepare()
    p.playWhenReady = true
}

actual fun radioStop() {
    radioGen++
    player?.let { it.stop(); it.release() }
    player = null
}

actual fun radioProgramTimeMs(): Long? {
    val p = player ?: return null
    val tl = p.currentTimeline
    if (tl.isEmpty) return null
    val w = androidx.media3.common.Timeline.Window()
    tl.getWindow(p.currentMediaItemIndex, w)
    if (w.windowStartTimeMs == androidx.media3.common.C.TIME_UNSET) return null
    return w.windowStartTimeMs + p.currentPosition
}

actual fun radioLatencyMs(): Long? {
    val p = player ?: return null
    val off = p.currentLiveOffset
    return if (off == androidx.media3.common.C.TIME_UNSET) null else off
}
