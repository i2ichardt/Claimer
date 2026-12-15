@file:Suppress("ComposableCallWithoutComposePlugin")

package com.example.freegamesclaimer.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.freegamesclaimer.AppGraph
import com.example.freegamesclaimer.data.ClaimLogEntry
import com.example.freegamesclaimer.update.ClaimReport

/** Presses Get, then Add to Library, on the official store page. */
class EscalationActivity : ComponentActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private val pages = mutableListOf<WebView>()
    private var generation = 0
    private var attempts = 0
    private var queueIndex = 0
    private var urls = listOf<String>()
    private var titles = listOf<String>()
    private var stores = listOf<String>()
    private var offerIds = listOf<String>()
    private var mainPage: WebView? = null
    private var status by mutableStateOf("Complete the store claim. Only the safe library step may be automated.")

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppGraph.init(this)
        val storeId = intent.getStringExtra(EXTRA_STORE) ?: "epic"
        urls = intent.getStringArrayListExtra(EXTRA_URLS)
            ?: listOf(intent.getStringExtra(EXTRA_URL) ?: "https://store.epicgames.com/en-US/free-games")
        titles = intent.getStringArrayListExtra(EXTRA_TITLES)
            ?: listOf(intent.getStringExtra(EXTRA_TITLE) ?: "Free game")
        stores = intent.getStringArrayListExtra(EXTRA_STORES) ?: List(urls.size) { storeId }
        offerIds = intent.getStringArrayListExtra(EXTRA_IDS) ?: List(urls.size) { "" }
        setContent {
            Box(Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        val root = FrameLayout(context)
                        val popupHost = FrameLayout(context)
                        val chrome = object : WebChromeClient() {
                            override fun onCreateWindow(
                                view: WebView,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: android.os.Message
                            ): Boolean {
                                val popup = buildPage(this)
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
                        val main = buildPage(chrome)
                        mainPage = main
                        root.addView(main, FrameLayout.LayoutParams(MATCH, MATCH))
                        root.addView(popupHost, FrameLayout.LayoutParams(MATCH, MATCH))
                        main.loadUrl(urls.first())
                        root
                    }
                )

                // Circle themed back button overlay and sleek action pills at the top
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Circle-themed back button overlay to return to app interface
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0xDD0F172A))
                            .border(1.dp, Color(0x4464748B), CircleShape)
                            .clickable { finish() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "←",
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    // Compact, non-obnoxious action pills
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color(0xDD0F172A))
                                .border(1.dp, Color(0x5534D399), RoundedCornerShape(20.dp))
                                .clickable { confirmCurrentClaim() }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("✓", color = Color(0xFF34D399), fontWeight = FontWeight.Black, fontSize = 13.sp)
                            Text("Claimed", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color(0xDD0F172A))
                                .border(1.dp, Color(0x44EF4444), RoundedCornerShape(20.dp))
                                .clickable { markCurrentIneligible() }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("🚫", fontSize = 11.sp)
                            Text("Not Eligible", color = Color(0xFFFCA5A5), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color(0xDD0F172A))
                                .border(1.dp, Color(0x4464748B), RoundedCornerShape(20.dp))
                            .clickable {
                                saveCookies(stores.getOrElse(queueIndex) { storeId }, urls.getOrElse(queueIndex) { "" })
                                finish()
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Save & Exit", color = Color(0xFFCBD5E1), fontWeight = FontWeight.Medium, fontSize = 12.sp)
                        }
                    }
                }

                // Non-intrusive floating status banner at bottom
                if (status.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 14.dp, start = 16.dp, end = 16.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xEE0F172A))
                            .border(1.dp, Color(0x336366F1), RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            status,
                            color = Color(0xFFCBD5E1),
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun buildPage(chrome: WebChromeClient): WebView {
        return WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.setSupportMultipleWindows(true)
            settings.userAgentString = CHROME_MOBILE
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webChromeClient = chrome
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val host = request.url.host?.lowercase().orEmpty()
                    val allowed = listOf(
                        "epicgames.com", "steampowered.com", "steamcommunity.com",
                        "gog.com", "amazon.com", "amazon.co.uk"
                    ).any { host == it || host.endsWith(".$it") }
                    if (!allowed) {
                        status = "Blocked navigation to an unrelated site: $host"
                        return true
                    }
                    return false
                }

                override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                    super.onPageFinished(view, finishedUrl)
                    if (view != null) arm(view)
                }
            }
            pages.add(this)
        }
    }

    private fun arm(view: WebView) {
        val gen = ++generation
        attempts = 0
        handler.postDelayed({ tick(view, gen) }, 900)
    }

    private fun tick(view: WebView, gen: Int) {
        if (gen != generation || view.parent == null && !pages.contains(view)) return
        view.evaluateJavascript(CLICK_SCRIPT) { raw ->
            if (gen != generation) return@evaluateJavascript
            val statusLine = raw?.trim()?.trim('"')?.replace("\\\"", "\"") ?: "WAITING"
            handle(view, gen, statusLine)
        }
    }

    private fun handle(view: WebView, gen: Int, statusLine: String) {
        val pageTitle = view.title?.substringBefore("|")?.substringBefore("-")?.trim().orEmpty()
        val given = titles.getOrElse(queueIndex) { "" }
        val title = when {
            given.isNotBlank() && !given.equals("Free game", true) -> given
            pageTitle.length > 2 && !pageTitle.contains("Epic Games", true) -> pageTitle
            else -> "Free game"
        }
        val url = urls.getOrElse(queueIndex) { "" }
        val store = stores.getOrElse(queueIndex) { "epic" }
        when {
            statusLine.startsWith("OWNED") -> {
                status = "$title is already in the library."
                AppGraph.repo.addLog(
                    ClaimLogEntry(0L, offerIds.getOrElse(queueIndex) { url }, title, store, System.currentTimeMillis(), "CLAIMED", "Ownership confirmed in store page", url)
                )
                AppGraph.repo.removePending(offerIds.getOrElse(queueIndex) { "" })
                advance()
            }
            statusLine.startsWith("CAPTCHA") -> {
                status = "Captcha on $title. Finish it, then claim again."
                ClaimReport.append(this, title, url, statusLine)
            }
            statusLine.startsWith("CLICKED:add to library") -> {
                status = "Clicked Add to Library for $title"
                attempts++
                handler.postDelayed({ tick(view, gen) }, 1500)
            }
            attempts >= 8 -> {
                status = "Waiting for you to finish the claim for $title. Tap I claimed this game after the store confirms it."
                ClaimReport.append(this, title, url, "manual claim required: $statusLine")
            }
            else -> {
                attempts++
                handler.postDelayed({ tick(view, gen) }, 1200)
            }
        }
    }

    private fun confirmCurrentClaim() {
        if (queueIndex >= urls.size) return
        val url = urls[queueIndex]
        val title = titles.getOrElse(queueIndex) { "Free game" }
        val store = stores.getOrElse(queueIndex) { "epic" }
        val offerId = offerIds.getOrElse(queueIndex) { "" }
        AppGraph.repo.addLog(
            ClaimLogEntry(0L, offerId.ifBlank { url }, title, store, System.currentTimeMillis(), "CLAIMED", "User confirmed claim in store", url)
        )
        AppGraph.repo.removePending(offerId)
        status = "$title marked as claimed."
        advance()
    }

    private fun markCurrentIneligible() {
        if (queueIndex >= urls.size) return
        val url = urls[queueIndex]
        val title = titles.getOrElse(queueIndex) { "Free game" }
        val store = stores.getOrElse(queueIndex) { "epic" }
        val offerId = offerIds.getOrElse(queueIndex) { "" }
        AppGraph.repo.markIneligible(offerId.ifBlank { url }, title, store, url)
        AppGraph.repo.removePending(offerId)
        status = "$title marked as Not Eligible."
        advance()
    }

    private fun advance() {
        queueIndex++
        if (queueIndex >= urls.size) {
            status = "Finished the free games in this run."
            return
        }
        generation++
        status = "Opening ${titles.getOrElse(queueIndex) { "the next game" }}"
        mainPage?.loadUrl(urls[queueIndex])
    }

    private fun saveCookies(storeId: String, url: String) {
        val raw = CookieManager.getInstance().getCookie(url).orEmpty()
        val host = runCatching { android.net.Uri.parse(url).host?.lowercase().orEmpty() }.getOrDefault("")
        val map = raw.split(';').map { it.trim() }.filter { it.contains('=') }.associate {
            val parts = it.split('=', limit = 2)
            "$host::${parts[0]}" to parts.getOrElse(1) { "" }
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
        const val EXTRA_TITLE = "title"
        const val EXTRA_URLS = "urls"
        const val EXTRA_TITLES = "titles"
        const val EXTRA_STORES = "stores"
        const val EXTRA_IDS = "offer_ids"
        private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        private const val CHROME_MOBILE =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        private val CLICK_SCRIPT = """
            (function(){
              var html = document.body ? document.body.innerHTML : '';
              var visible = document.body ? document.body.innerText.toLowerCase() : '';
              if (/hcaptcha|arkoselabs|recaptcha|captcha-widget|verify you are human/i.test(html)) return 'CAPTCHA';
              var nodes = document.querySelectorAll('button, [role="button"]');
              var seen = [];
              function label(node){ return (node.innerText || node.getAttribute('aria-label') || '').replace(/\s+/g, ' ').trim().toLowerCase(); }
              for (var own = 0; own < nodes.length; own++) {
                var ownedLabel = label(nodes[own]);
                if (ownedLabel === 'in library' || ownedLabel === 'owned') return 'OWNED';
              }
              var order = ['add to library'];
              for (var i = 0; i < nodes.length; i++) {
                var text = label(nodes[i]);
                if (text) seen.push(text);
              }
              for (var j = 0; j < order.length; j++) {
                for (var k = 0; k < nodes.length; k++) {
                  var text = label(nodes[k]);
                  if (!text || nodes[k].disabled || nodes[k].getAttribute('aria-disabled') === 'true') continue;
                  if (text === order[j]) {
                    nodes[k].click();
                    return 'CLICKED:' + order[j] + ' buttons=' + seen.slice(0, 8).join(' | ');
                  }
                }
              }
              return 'WAITING buttons=' + seen.slice(0, 8).join(' | ');
            })();
        """.trimIndent()
    }
}
