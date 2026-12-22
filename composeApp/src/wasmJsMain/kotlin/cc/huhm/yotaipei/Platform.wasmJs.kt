package cc.huhm.yotaipei

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import cc.huhm.yotaipei.res.Res
import cc.huhm.yotaipei.res.noto_sans_kr_regular
import cc.huhm.yotaipei.res.cubic_11
import org.jetbrains.compose.resources.Font

// ---------------- Kotlin/Wasm ↔ JavaScript 互通 ----------------
private fun jsNow(): Double = js("Date.now()")

private fun jsOrigin(): String = js("(window.location && window.location.origin) ? window.location.origin : ''")

private fun jsQueryParam(name: String): String? =
    js("(function (n) { try { return new URLSearchParams(window.location.search).get(n); } catch (e) { return null; } })(name)")

private fun jsOpen(url: String): Unit = js("{ try { if (url.indexOf('tel:') === 0) { window.location.href = url; } else { window.open(url, '_blank', 'noopener'); } } catch (e) { window.location.href = url; } }")

private fun lsGet(key: String): String? =
    js("(function (k) { try { return window.localStorage.getItem(k); } catch (e) { return null; } })(key)")

private fun lsSet(key: String, value: String): Unit = js("{ try { window.localStorage.setItem(key, value); } catch (e) { } }")

private fun lsRemove(key: String): Unit = js("{ try { window.localStorage.removeItem(key); } catch (e) { } }")

private fun jsShare(text: String): Boolean = js(
    """(function (s) {
    try {
        if (navigator.share) { navigator.share({ text: s }).catch(function () {}); return true; }
        if (navigator.clipboard) { navigator.clipboard.writeText(s); }
    } catch (e) { }
    return false;
})(text)"""
)

private fun jsSpeak(text: String, lang: String): Unit = js(
    """{
    try {
        if (window.speechSynthesis) {
            window.speechSynthesis.cancel();
            var u = new SpeechSynthesisUtterance(text);
            u.lang = lang;
            u.rate = 1.0;
            window.speechSynthesis.speak(u);
        }
    } catch (e) { }
}"""
)

private fun jsStopSpeak(): Unit = js("{ try { if (window.speechSynthesis) window.speechSynthesis.cancel(); } catch (e) { } }")

private fun jsAlert(title: String, body: String): Unit = js(
    """{
    try { if (navigator.vibrate) navigator.vibrate([400, 200, 400, 200, 600]); } catch (e) { }
    try {
        if (window.Notification) {
            if (Notification.permission === 'granted') { new Notification(title, { body: body }); }
            else if (Notification.permission !== 'denied') {
                Notification.requestPermission().then(function (p) { if (p === 'granted') new Notification(title, { body: body }); });
            }
        }
    } catch (e) { }
}"""
)

/** 回傳 "lat,lng" 或空字串（失敗） */
private fun jsLocate(callback: (String) -> Unit): Unit = js(
    """{
    try {
        if (!navigator.geolocation) { callback(''); }
        else navigator.geolocation.getCurrentPosition(
            function (p) { callback(p.coords.latitude + ',' + p.coords.longitude); },
            function () { callback(''); },
            { enableHighAccuracy: false, timeout: 12000, maximumAge: 300000 }
        );
    } catch (e) { callback(''); }
}"""
)

/** 開啟檔案選擇器 → 以 canvas 縮圖到 1024px → JPEG data URL（取消時回傳空字串） */
private fun jsPickImage(maxSide: Int, square: Boolean, maxChars: Int, callback: (String) -> Unit): Unit = js(
    """{
    const input = document.createElement('input');
    input.type = 'file';
    input.accept = 'image/*';
    input.style.display = 'none';
    document.body.appendChild(input);
    input.addEventListener('change', () => {
        const file = input.files && input.files[0];
        input.remove();
        if (!file) { callback(''); return; }
        const url = URL.createObjectURL(file);
        const img = new Image();
        img.onload = () => {
            const max = maxSide;
            // 頭像：先裁中間的正方形
            const side = Math.min(img.naturalWidth, img.naturalHeight);
            const sx = square ? Math.round((img.naturalWidth - side) / 2) : 0;
            const sy = square ? Math.round((img.naturalHeight - side) / 2) : 0;
            const sw = square ? side : img.naturalWidth;
            const sh = square ? side : img.naturalHeight;
            const scale = Math.min(1, max / Math.max(sw, sh));
            const w = Math.max(1, Math.round(sw * scale));
            const h = Math.max(1, Math.round(sh * scale));
            const canvas = document.createElement('canvas');
            canvas.width = w;
            canvas.height = h;
            canvas.getContext('2d').drawImage(img, sx, sy, sw, sh, 0, 0, w, h);
            URL.revokeObjectURL(url);
            let q = 0.85;
            let data = canvas.toDataURL('image/jpeg', q);
            while (data.length > maxChars && q > 0.3) { q -= 0.15; data = canvas.toDataURL('image/jpeg', q); }
            callback(data);
        };
        img.onerror = () => { URL.revokeObjectURL(url); callback(''); };
        img.src = url;
    });
    input.click();
}"""
)

actual fun platformIsWeb(): Boolean = true

actual fun defaultApiBase(): String {
    val origin = jsOrigin()
    // ?api= 只給本機開發用。正式網站不能讓網址指定 API，否則別人給的連結就能騙走登入資訊
    if (origin.startsWith("http://localhost") || origin.startsWith("http://127.0.0.1")) {
        val fromQuery = jsQueryParam("api")
        if (!fromQuery.isNullOrBlank()) return fromQuery.trimEnd('/')
    }
    return if (origin.startsWith("http")) origin else "https://yotaipei.pages.dev"
}

actual fun nowMillis(): Long = jsNow().toLong()

actual fun openExternalUrl(url: String) = jsOpen(url)

actual fun appVersionName(): String = "web"

actual fun startupParam(name: String): String? = jsQueryParam(name)?.takeIf { it.isNotBlank() }

actual fun shareText(text: String): Boolean = jsShare(text)

actual fun speak(text: String, lang: String) = jsSpeak(text, lang)

actual fun stopSpeaking() = jsStopSpeak()

actual fun alertUser(title: String, body: String) = jsAlert(title, body)

private class LocalStorageStore : KeyValueStore {
    override fun get(key: String): String? = lsGet("yotaipei.$key")
    override fun put(key: String, value: String) = lsSet("yotaipei.$key", value)
    override fun remove(key: String) = lsRemove("yotaipei.$key")
}

actual fun createKeyValueStore(): KeyValueStore = LocalStorageStore()

@Composable
actual fun rememberImagePicker(onResult: (String?) -> Unit): () -> Unit {
    val callback = rememberUpdatedState(onResult)
    return remember<() -> Unit> { { jsPickImage(1024, false, 800000) { data -> callback.value(data.ifEmpty { null }) } } }
}

@Composable
actual fun rememberAvatarPicker(onResult: (String?) -> Unit): () -> Unit {
    val callback = rememberUpdatedState(onResult)
    return remember<() -> Unit> { { jsPickImage(512, true, 270000) { data -> callback.value(data.ifEmpty { null }) } } }
}

@Composable
actual fun rememberLocationRequester(onResult: (Pair<Double, Double>?) -> Unit): () -> Unit {
    val callback = rememberUpdatedState(onResult)
    return remember<() -> Unit> {
        {
            jsLocate { raw ->
                val parts = raw.split(',')
                val lat = parts.getOrNull(0)?.toDoubleOrNull()
                val lng = parts.getOrNull(1)?.toDoubleOrNull()
                callback.value(if (lat != null && lng != null) lat to lng else null)
            }
        }
    }
}

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // Web 版使用畫面上的返回按鈕
}

@Composable
actual fun appFontFamily(): FontFamily = FontFamily(Font(Res.font.cubic_11, FontWeight.Normal))

@Composable
actual fun koreanFontFamily(): FontFamily = FontFamily(Font(Res.font.noto_sans_kr_regular, FontWeight.Normal))

// ---------------- 網址路由 ----------------
private fun jsPathname(): String = js("window.location.pathname + window.location.search")

private fun jsSetPath(path: String, replace: Boolean) {
    js("(function (p, r) { try { if (window.location.pathname + window.location.search === p) return; var keep = new URLSearchParams(window.location.search).get('trip'); if (keep && p.indexOf('?') < 0) return; if (r) history.replaceState(null, '', p); else history.pushState(null, '', p); } catch (e) { } })(path, replace)")
}

private fun jsOnPopState(cb: (String) -> Unit) {
    js("window.addEventListener('popstate', function () { cb(window.location.pathname + window.location.search); })")
}

actual fun currentPath(): String? = jsPathname()

actual fun setPath(path: String, replace: Boolean) = jsSetPath(path, replace)

private fun jsSetTitle(title: String) { js("document.title = title") }

actual fun setPageTitle(title: String) = jsSetTitle(title + "｜遊台北")

actual fun onPathChanged(listener: (String) -> Unit) = jsOnPopState(listener)

// ---------------- Web Push ----------------
private fun jsPushSupported(): Boolean =
    js("('serviceWorker' in navigator) && ('PushManager' in window) && ('Notification' in window)")

private fun jsPushStatus(cb: (String) -> Unit) {
    js("""(function (cb) {
        try {
            if (!('serviceWorker' in navigator) || !('PushManager' in window) || !('Notification' in window)) { cb('unsupported'); return; }
            if (Notification.permission === 'denied') { cb('denied'); return; }
            navigator.serviceWorker.getRegistration().then(function (reg) {
                if (!reg) { cb('off'); return; }
                reg.pushManager.getSubscription().then(function (s) { cb(s && Notification.permission === 'granted' ? 'on' : 'off'); }).catch(function () { cb('off'); });
            }).catch(function () { cb('off'); });
        } catch (e) { cb('unsupported'); }
    })(cb)""")
}

private fun jsPushEnable(key: String, cb: (String) -> Unit) {
    js("""(function (key, cb) {
        try {
            var b = key.replace(/-/g, '+').replace(/_/g, '/');
            while (b.length % 4) b += '=';
            var raw = atob(b);
            var arr = new Uint8Array(raw.length);
            for (var i = 0; i < raw.length; i++) arr[i] = raw.charCodeAt(i);
            Notification.requestPermission().then(function (p) {
                if (p !== 'granted') { cb(''); return; }
                navigator.serviceWorker.register('/sw.js').then(function () { return navigator.serviceWorker.ready; }).then(function (reg) {
                    return reg.pushManager.getSubscription().then(function (old) {
                        return old || reg.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: arr });
                    });
                }).then(function (s) { cb(JSON.stringify(s)); }).catch(function () { cb(''); });
            }).catch(function () { cb(''); });
        } catch (e) { cb(''); }
    })(key, cb)""")
}

private fun jsPushDisable(cb: (String) -> Unit) {
    js("""(function (cb) {
        try {
            navigator.serviceWorker.getRegistration().then(function (reg) {
                if (!reg) { cb(''); return; }
                reg.pushManager.getSubscription().then(function (s) {
                    if (!s) { cb(''); return; }
                    var ep = s.endpoint;
                    s.unsubscribe().then(function () { cb(ep); }).catch(function () { cb(ep); });
                });
            }).catch(function () { cb(''); });
        } catch (e) { cb(''); }
    })(cb)""")
}

private object WebPush : PushController {
    override val supported: Boolean get() = jsPushSupported()
    override fun status(cb: (String) -> Unit) = jsPushStatus(cb)
    override fun enable(vapidKey: String, cb: (String?) -> Unit) = jsPushEnable(vapidKey) { cb(it.ifEmpty { null }) }
    override fun disable(cb: (String?) -> Unit) = jsPushDisable { cb(it.ifEmpty { null }) }
}

@Composable
actual fun rememberPushController(): PushController = WebPush

// ---------------- Cloudflare Turnstile（隱藏式） ----------------
private fun jsTurnstile(key: String, cb: (String) -> Unit) {
    js("""(function (key, cb) {
        function run() {
            try {
                var el = document.getElementById('ts-box');
                if (!el) { el = document.createElement('div'); el.id = 'ts-box'; el.style.position = 'fixed'; el.style.left = '0'; el.style.bottom = '0'; el.style.zIndex = '-1'; document.body.appendChild(el); }
                if (window.__tsId !== undefined) { try { turnstile.remove(window.__tsId); } catch (e) { } }
                var done = false;
                var timer = setTimeout(function () { if (!done) { done = true; cb(''); } }, 15000);
                window.__tsId = turnstile.render(el, {
                    sitekey: key,
                    callback: function (tok) { if (!done) { done = true; clearTimeout(timer); cb(tok); } },
                    'error-callback': function () { if (!done) { done = true; clearTimeout(timer); cb(''); } }
                });
            } catch (e) { cb(''); }
        }
        if (window.turnstile) run();
        else {
            var s = document.createElement('script');
            s.src = 'https://challenges.cloudflare.com/turnstile/v0/api.js?render=explicit';
            s.async = true;
            s.onload = run;
            s.onerror = function () { cb(''); };
            document.head.appendChild(s);
        }
    })(key, cb)""")
}

actual fun requestHumanToken(siteKey: String, cb: (String?) -> Unit) = jsTurnstile(siteKey) { cb(it.ifEmpty { null }) }


// ---------------- 頭像裁切 ----------------
private fun jsCrop(dataUrl: String, l: Double, t: Double, s: Double, out: Int, cb: (String) -> Unit) {
    js("""(function (dataUrl, l, t, s, out, cb) {
        try {
            var img = new Image();
            img.onload = function () {
                try {
                    var w = img.naturalWidth, h = img.naturalHeight;
                    var side = s * w;
                    var sx = Math.max(0, Math.min(w - side, l * w));
                    var sy = Math.max(0, Math.min(h - side, t * h));
                    var c = document.createElement('canvas');
                    c.width = out; c.height = out;
                    var g = c.getContext('2d');
                    g.imageSmoothingQuality = 'high';
                    g.drawImage(img, sx, sy, side, side, 0, 0, out, out);
                    var q = 0.88, d = c.toDataURL('image/jpeg', q);
                    while (d.length > 270000 && q > 0.3) { q -= 0.1; d = c.toDataURL('image/jpeg', q); }
                    cb(d);
                } catch (e) { cb(''); }
            };
            img.onerror = function () { cb(''); };
            img.src = dataUrl;
        } catch (e) { cb(''); }
    })(dataUrl, l, t, s, out, cb)""")
}

actual fun cropImageDataUrl(dataUrl: String, left: Float, top: Float, size: Float, outPx: Int, cb: (String?) -> Unit) =
    jsCrop(dataUrl, left.toDouble(), top.toDouble(), size.toDouble(), outPx) { cb(it.ifEmpty { null }) }

// ---------------- 即時位置（只存在瀏覽器） ----------------
private fun jsWatchStart(cb: (String) -> Unit): Int = js(
    """(function (cb) {
    try {
        if (!navigator.geolocation) return -1;
        return navigator.geolocation.watchPosition(
            function (p) { cb(p.coords.latitude + ',' + p.coords.longitude); },
            function () { },
            { enableHighAccuracy: true, maximumAge: 3000, timeout: 20000 });
    } catch (e) { return -1; }
})(cb)""",
)

private fun jsWatchStop(id: Int): Unit = js("{ try { if (id >= 0 && navigator.geolocation) navigator.geolocation.clearWatch(id); } catch (e) { } }")

@Composable
actual fun LocationWatcher(enabled: Boolean, onUpdate: (Double, Double) -> Unit) {
    val cb = rememberUpdatedState(onUpdate)
    androidx.compose.runtime.DisposableEffect(enabled) {
        if (!enabled) return@DisposableEffect onDispose { }
        val id = jsWatchStart { raw ->
            val parts = raw.split(',')
            val la = parts.getOrNull(0)?.toDoubleOrNull()
            val ln = parts.getOrNull(1)?.toDoubleOrNull()
            if (la != null && ln != null) cb.value(la, ln)
        }
        onDispose { jsWatchStop(id) }
    }
}

actual fun setBackgroundLocation(enabled: Boolean) {}
actual fun backgroundLocationSupported(): Boolean = false
actual fun backgroundLastLocation(): Pair<Double, Double>? = null

actual fun downloadAndInstall(url: String, version: String, onProgress: (Int) -> Unit, onDone: (Boolean, String?) -> Unit) {
    jsOpen(url)
    onDone(true, null)
}

// ---------------- 電台（hls.js 從 CDN 載入） ----------------
private fun jsRadioPlay(url: String, hls: Boolean, cb: (String) -> Unit): Unit = js(
    """{
    try {
        var w = window;
        w.__yoRadioGen = (w.__yoRadioGen || 0) + 1;
        var gen = w.__yoRadioGen;
        if (w.__yoHls) { try { w.__yoHls.destroy(); } catch (e) { } w.__yoHls = null; }
        var a = w.__yoAudio;
        if (!a) { a = new Audio(); a.preload = 'none'; w.__yoAudio = a; }
        var tries = 0;
        var retry = function (fn) {
            // 頻道剛醒來時播放清單是空的：等幾秒再試
            if (gen !== w.__yoRadioGen) return;
            tries++;
            if (tries > 15) { cb('error'); return; }
            cb('buffering');
            setTimeout(function () { if (gen === w.__yoRadioGen) fn(); }, 4000);
        };
        a.onplaying = function () { if (gen === w.__yoRadioGen) { tries = 0; cb('playing'); } };
        a.onwaiting = function () { if (gen === w.__yoRadioGen) cb('buffering'); };
        a.onpause = function () { };
        cb('buffering');
        var start = function () { var p = a.play(); if (p && p.catch) p.catch(function () { }); };
        var plain = function () {
            a.onerror = function () { retry(plain); };
            a.src = url; a.load(); start();
        };
        if (!hls) { plain(); return; }
        var go = function () {
            if (gen !== w.__yoRadioGen) return;
            if (!w.Hls || !w.Hls.isSupported()) { plain(); return; }
            a.onerror = null;
            var h = new w.Hls({ liveSyncDurationCount: 2, manifestLoadingMaxRetry: 10, levelLoadingMaxRetry: 10, manifestLoadingRetryDelay: 3000, levelLoadingRetryDelay: 3000 });
            w.__yoHls = h;
            h.on(w.Hls.Events.MANIFEST_PARSED, function () { start(); });
            h.on(w.Hls.Events.ERROR, function (ev, data) {
                if (!data || !data.fatal) return;
                try { h.destroy(); } catch (e) { }
                if (w.__yoHls === h) w.__yoHls = null;
                retry(go);
            });
            h.loadSource(url); h.attachMedia(a);
            start();
        };
        if (w.Hls) { go(); return; }
        var s = document.createElement('script');
        s.src = 'https://cdn.jsdelivr.net/npm/hls.js@1.5.17/dist/hls.min.js';
        s.onload = go; s.onerror = plain;
        document.head.appendChild(s);
    } catch (e) { cb('error'); }
}""",
)

private fun jsRadioStop(): Unit = js(
    """{ try { var w = window; w.__yoRadioGen = (w.__yoRadioGen || 0) + 1; if (w.__yoHls) { w.__yoHls.destroy(); w.__yoHls = null; } if (w.__yoAudio) { w.__yoAudio.pause(); w.__yoAudio.removeAttribute('src'); w.__yoAudio.load(); } } catch (e) { } }""",
)

private fun jsRadioLatency(): Double = js(
    "(function () { try { var h = window.__yoHls; if (h && typeof h.latency === 'number' && isFinite(h.latency)) return h.latency * 1000; return -1; } catch (e) { return -1; } })()",
)

actual fun radioPlay(url: String, hls: Boolean, onState: (String) -> Unit) = jsRadioPlay(url, hls, onState)
actual fun radioStop() = jsRadioStop()
private fun jsRadioProgramTime(): Double = js(
    "(function () { try { var h = window.__yoHls; var d = h && h.playingDate; if (d && !isNaN(d.getTime())) return d.getTime(); return -1; } catch (e) { return -1; } })()",
)

actual fun radioProgramTimeMs(): Long? = jsRadioProgramTime().let { if (it < 0) null else it.toLong() }

actual fun radioLatencyMs(): Long? = jsRadioLatency().let { if (it < 0) null else it.toLong() }

// ---------------- 分頁有沒有在前景 ----------------
private fun jsWatchVisibility(cb: (Boolean) -> Unit): Unit = js(
    "{ document.addEventListener('visibilitychange', function () { cb(document.visibilityState === 'visible'); }); }",
)

private val pageVisible = androidx.compose.runtime.mutableStateOf(true)
private var visibilityHooked = false

@Composable
actual fun rememberAppVisible(): androidx.compose.runtime.State<Boolean> {
    if (!visibilityHooked) {
        visibilityHooked = true
        jsWatchVisibility { pageVisible.value = it }
    }
    return pageVisible
}

private fun jsRadioInfo(title: String, subtitle: String): Unit = js(
    """{
    try {
        if ('mediaSession' in navigator && window.MediaMetadata) {
            navigator.mediaSession.metadata = new MediaMetadata({ title: title, artist: subtitle, album: 'UPop Radio', artwork: [{ src: '/icon-512.png', sizes: '512x512', type: 'image/png' }] });
        }
    } catch (e) { }
}""",
)

actual fun radioSetInfo(title: String, subtitle: String) = jsRadioInfo(title, subtitle)
