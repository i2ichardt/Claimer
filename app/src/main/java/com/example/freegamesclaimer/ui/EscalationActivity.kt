package com.example.freegamesclaimer.ui

import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.freegamesclaimer.AppGraph
import com.example.freegamesclaimer.notification.ClaimNotifier
import com.example.freegamesclaimer.ui.theme.FreeGamesClaimerTheme

/** Tier 2: the user finishes captcha, OTP, or checkout on their own device. */
class EscalationActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppGraph.init(this)
        val storeId = intent.getStringExtra(EXTRA_STORE) ?: "epic"
        val url = intent.getStringExtra(EXTRA_URL) ?: "https://store.epicgames.com/free-games"
        setContent {
            FreeGamesClaimerTheme {
                val label = remember(storeId) { ClaimNotifier.storeLabel(storeId) }
                Column(Modifier.fillMaxSize()) {
                    Text(
                        "Finish the $label claim, then save the session.",
                        modifier = Modifier.padding(16.dp)
                    )
                    Button(
                        onClick = {
                            saveCookies(storeId, url)
                            finish()
                        },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                    ) { Text("Save session and close") }
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { context ->
                            WebView(context).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                webViewClient = WebViewClient()
                                loadUrl(url)
                            }
                        }
                    )
                }
            }
        }
    }

    private fun saveCookies(storeId: String, url: String) {
        val raw = CookieManager.getInstance().getCookie(url).orEmpty()
        val map = raw.split(';')
            .map { it.trim() }
            .filter { it.contains('=') }
            .associate {
                val parts = it.split('=', limit = 2)
                parts[0] to parts.getOrElse(1) { "" }
            }
        if (map.isNotEmpty()) AppGraph.vault.saveCookies(storeId, map)
    }

    companion object {
        const val EXTRA_STORE = "store"
        const val EXTRA_URL = "url"
    }
}
