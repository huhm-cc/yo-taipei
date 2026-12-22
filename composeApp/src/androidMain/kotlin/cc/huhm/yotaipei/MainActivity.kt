package cc.huhm.yotaipei

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        AndroidApp.context = applicationContext
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) AndroidApp.pendingPath = pathFrom(intent)
        setContent { App() }
    }

    override fun onStart() {
        super.onStart()
        AndroidApp.visible.value = true
    }

    override fun onStop() {
        super.onStop()
        AndroidApp.visible.value = false
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pathFrom(intent)?.let { AndroidApp.deliverPath(it) }
    }

    /** 通知帶的 path，或 https://yotp.huhm.cc/... 連結的路徑 */
    private fun pathFrom(intent: Intent?): String? {
        if (intent == null) return null
        intent.getStringExtra("path")?.let { return it }
        val data = intent.data ?: return null
        return data.path?.takeIf { it.isNotBlank() }?.let { p -> data.encodedQuery?.let { "$p?$it" } ?: p }
    }
}
