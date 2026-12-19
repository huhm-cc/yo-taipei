package cc.huhm.yotaipei

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

// ---------------- Kotlin/Wasm ↔ JavaScript 互通 ----------------
private fun jsNow(): Double = js("Date.now()")

private fun jsOrigin(): String = js("(window.location && window.location.origin) ? window.location.origin : ''")

private fun jsQueryParam(name: String): String? =
    js("(function (n) { try { return new URLSearchParams(window.location.search).get(n); } catch (e) { return null; } })(name)")

private fun jsUserAgent(): String = js("navigator.userAgent || ''")

private fun jsOpen(url: String): Unit = js("{ try { window.open(url, '_blank', 'noopener'); } catch (e) { window.location.href = url; } }")

private fun lsGet(key: String): String? =
    js("(function (k) { try { return window.localStorage.getItem(k); } catch (e) { return null; } })(key)")

private fun lsSet(key: String, value: String): Unit = js("{ try { window.localStorage.setItem(key, value); } catch (e) { } }")

private fun lsRemove(key: String): Unit = js("{ try { window.localStorage.removeItem(key); } catch (e) { } }")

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

actual fun platformName(): String = "Web"

actual fun platformIsWeb(): Boolean = true

actual fun defaultApiBase(): String {
    // 可用 ?api=https://xxx.pages.dev 覆寫（本機開發時很方便）
    val fromQuery = jsQueryParam("api")
    if (!fromQuery.isNullOrBlank()) return fromQuery.trimEnd('/')
    val origin = jsOrigin()
    return if (origin.startsWith("http")) origin else "https://yotaipei.pages.dev"
}

actual fun nowMillis(): Long = jsNow().toLong()

actual fun openExternalUrl(url: String) = jsOpen(url)

actual fun appVersionName(): String = "1.0.0-web"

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
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // Web 版使用畫面上的返回按鈕
}

@Suppress("unused")
internal fun userAgent(): String = jsUserAgent()
