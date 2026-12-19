package cc.huhm.yotaipei

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import cc.huhm.yotaipei.res.Res
import cc.huhm.yotaipei.res.noto_sans_kr_regular
import cc.huhm.yotaipei.res.noto_sans_tc_medium
import cc.huhm.yotaipei.res.noto_sans_tc_regular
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

private fun jsShare(text: String): Unit = js(
    """{
    try {
        if (navigator.share) { navigator.share({ text: text }).catch(function () {}); }
        else if (navigator.clipboard) { navigator.clipboard.writeText(text); }
    } catch (e) { }
}"""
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
private fun jsPickImage(callback: (String) -> Unit): Unit = js(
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
            const max = 1024;
            const scale = Math.min(1, max / Math.max(img.naturalWidth, img.naturalHeight));
            const w = Math.max(1, Math.round(img.naturalWidth * scale));
            const h = Math.max(1, Math.round(img.naturalHeight * scale));
            const canvas = document.createElement('canvas');
            canvas.width = w;
            canvas.height = h;
            canvas.getContext('2d').drawImage(img, 0, 0, w, h);
            URL.revokeObjectURL(url);
            let q = 0.85;
            let data = canvas.toDataURL('image/jpeg', q);
            while (data.length > 800000 && q > 0.3) { q -= 0.15; data = canvas.toDataURL('image/jpeg', q); }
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
    val fromQuery = jsQueryParam("api")
    if (!fromQuery.isNullOrBlank()) return fromQuery.trimEnd('/')
    val origin = jsOrigin()
    return if (origin.startsWith("http")) origin else "https://yotaipei.pages.dev"
}

actual fun nowMillis(): Long = jsNow().toLong()

actual fun openExternalUrl(url: String) = jsOpen(url)

actual fun appVersionName(): String = "web"

actual fun startupParam(name: String): String? = jsQueryParam(name)?.takeIf { it.isNotBlank() }

actual fun shareText(text: String) = jsShare(text)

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
    return remember<() -> Unit> { { jsPickImage { data -> callback.value(data.ifEmpty { null }) } } }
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
actual fun appFontFamily(): FontFamily = FontFamily(
    Font(Res.font.noto_sans_tc_regular, FontWeight.Normal),
    Font(Res.font.noto_sans_tc_medium, FontWeight.Medium),
    Font(Res.font.noto_sans_tc_medium, FontWeight.SemiBold),
)

@Composable
actual fun koreanFontFamily(): FontFamily = FontFamily(Font(Res.font.noto_sans_kr_regular, FontWeight.Normal))
