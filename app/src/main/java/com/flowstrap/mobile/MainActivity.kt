package com.flowstrap.mobile

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.flowstrap.mobile.ui.FlowstrapApp
import com.flowstrap.mobile.di.AppContainer
import com.flowstrap.mobile.i18n.AppLocales

class MainActivity : ComponentActivity() {

    private var pendingSharedUrl by mutableStateOf<String?>(null)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocales.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppContainer.initialize(applicationContext)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIncomingIntent(intent)

        setContent {
            FlowstrapApp(
                sharedUrl = pendingSharedUrl,
                onSharedUrlHandled = { pendingSharedUrl = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        if (intent.type?.startsWith("text/") != true) return

        val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        if (sharedText.isEmpty()) return

        val extracted = extractRobloxLinkOrPlaceId(sharedText)
        if (extracted != null) {
            pendingSharedUrl = extracted
        }
    }

    private fun extractRobloxLinkOrPlaceId(text: String): String? {
        val urlRegex = Regex("""(https?://[^\s]*roblox\.com[^\s]*|https?://ro\.blox\.com[^\s]*|roblox://[^\s]+)""", RegexOption.IGNORE_CASE)
        urlRegex.find(text)?.value?.let { return it }

        val placeIdRegex = Regex("""\b\d{6,15}\b""")
        return placeIdRegex.find(text)?.value
    }
}
