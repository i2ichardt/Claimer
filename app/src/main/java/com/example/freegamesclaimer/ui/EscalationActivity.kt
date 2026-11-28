package com.example.freegamesclaimer.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.freegamesclaimer.AppGraph
import com.example.freegamesclaimer.notification.ClaimNotifier
import com.example.freegamesclaimer.ui.theme.FreeGamesClaimerTheme

/**
 * Official store checkout. Epic's Get button opens a second window; that window
 * is kept on screen so the confirm dialog is usable, and the free button is
 * clicked until a captcha appears.
 */
class EscalationActivity : ComponentActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private val pages = mutableListOf<WebView>()

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppGraph.init(this)
        val storeId = intent.getStringExtra(EXTRA_STORE) ?: "epic"
        val url = intent.getStringExtra(EXTRA_URL) ?: "https://store.epicgames.com/free-games"
        setContent {
            FreeGamesClaimerTheme {
                val label = remember(storeId) { ClaimNotifier.storeLabel(storeId) }
                var status by remember { mutableStateOf("Pressing the free button unless a captcha shows.") }
                Column(Modifier.fillMaxSize()) {
                    Text(status, modifier = Modifier.padding(16.dp))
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
                            val root = FrameLayout(context)
                            val popupHost = FrameLayout(context)
                            val bridge = object {
                                @JavascriptInterface
                                fun onCaptcha() {
                                    handler.post { status = "Captcha on screen. Finish that yourself." }
                                }
                            }
                            val chrome = object : WebChromeClient() {
                                override fun onCreateWindow(
                                    view: WebView,
                                    isDialog: Boolean,
                                    isUserGesture: Boolean,
                                    resultMsg: android.os.Message
                                ): Boolean {
                                    val popup = buildPage(bridge, this)
                                    val transport = resultMsg.obj as WebView.WebViewTransport
                                    transport.webView = popup
                                    resultMsg.sendToTarget()
                                    popupHost.addView(
                                        popup,
                                        FrameLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                    )
                                    return true
                                }

                                override fun onCloseWindow(window: WebView) {
                                    popupHost.removeView(window)
                                    pages.remove(window)
                                    window.destroy()
                                }
                            }
                            val main = buildPage(bridge, chrome)
                            root.addView(
                                main,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            )
                            root.addView(
                                popupHost,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            )
                            main.loadUrl(url)
                            root
                        }
                    )
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun buildPage(bridge: Any, chrome: WebChromeClient): WebView {
        return WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.setSupportMultipleWindows(true)
            settings.userAgentString = CHROME_MOBILE
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            addJavascriptInterface(bridge, "Claimer")
            webChromeClient = chrome
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    view.loadUrl(request.url.toString())
                    return true
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    scheduleClicks(view)
                }
            }
            pages.add(this)
        }
    }

    private fun scheduleClicks(view: WebView?) {
        if (view == null) return
        repeat(6) { attempt ->
            handler.postDelayed({
                if (view.parent != null || pages.contains(view)) {
                    view.evaluateJavascript(CLICK_FREE_BUTTON, null)
                }
            }, 800L + attempt * 1500L)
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

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        pages.forEach { it.destroy() }
        pages.clear()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_STORE = "store"
        const val EXTRA_URL = "url"
        private const val CHROME_MOBILE =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        private val CLICK_FREE_BUTTON = """
            (function(){
              var body = document.body ? document.body.innerHTML : '';
              if (/hcaptcha|arkoselabs|recaptcha|captcha-widget|verify you are human/i.test(body)) {
                if (window.Claimer) Claimer.onCaptcha();
                return;
              }
              var nodes = document.querySelectorAll('button, [role="button"]');
              var labels = ['get', 'get for free', 'add to library', 'continue', 'place order', 'confirm', 'claim'];
              for (var i = 0; i < nodes.length; i++) {
                var text = (nodes[i].innerText || '').replace(/\s+/g, ' ').trim().toLowerCase();
                if (!text || text.indexOf('buy') === 0 || text.indexOf('wishlist') >= 0) continue;
                for (var j = 0; j < labels.length; j++) {
                  if (text === labels[j] || text.indexOf(labels[j] + ' ') === 0) {
                    nodes[i].click();
                    return;
                  }
                }
              }
            })();
        """.trimIndent()
    }
}
