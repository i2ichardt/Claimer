package com.example.freegamesclaimer.data

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * SteamDB blocks plain HTTP with a bot check, so the on-demand search loads the
 * sales page in a WebView and reads the table after it renders.
 */
class SteamDbScraper(private val context: Context) {
    @SuppressLint("SetJavaScriptEnabled")
    suspend fun scrape(): List<FreeOffer> = suspendCancellableCoroutine { cont ->
        val handler = Handler(Looper.getMainLooper())
        val done = AtomicBoolean(false)
        handler.post {
            val webView = WebView(context)
            fun finish(offers: List<FreeOffer>) {
                if (!done.compareAndSet(false, true)) return
                webView.stopLoading()
                webView.destroy()
                if (cont.isActive) cont.resume(offers)
            }
            cont.invokeOnCancellation { handler.post { finish(emptyList()) } }
            handler.postDelayed({ finish(emptyList()) }, 18_000)
            webView.settings.javaScriptEnabled = true
            webView.settings.domStorageEnabled = true
            webView.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    view?.evaluateJavascript(EXTRACT_JS) { raw ->
                        finish(DiscoveryServiceImpl().parseSteamDbRows(parseRows(raw)))
                    }
                }
            }
            webView.loadUrl("https://steamdb.info/sales/")
        }
    }

    private fun parseRows(raw: String?): List<SteamDbRow> {
        if (raw.isNullOrBlank() || raw == "null") return emptyList()
        val json = raw.trim().removeSurrounding("\"").replace("\\\"", "\"").replace("\\\\", "\\")
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                SteamDbRow(
                    title = o.optString("title"),
                    href = o.optString("href"),
                    discount = o.optString("discount"),
                    price = o.optString("price")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        private val EXTRACT_JS = """
            (function() {
              var rows = [];
              var links = document.querySelectorAll('a[href*="/app/"]');
              for (var i = 0; i < links.length && rows.length < 60; i++) {
                var a = links[i];
                var title = (a.innerText || '').trim();
                if (!title || title.length < 2) continue;
                var row = a.closest('tr') || a.parentElement;
                var text = row ? row.innerText : '';
                var pct = (text.match(/-?\d+%/) || [''])[0];
                var price = (text.match(/\$\d[\d,.]*/) || [''])[0];
                rows.push({title: title, href: a.href || a.getAttribute('href'), discount: pct, price: price});
              }
              return JSON.stringify(rows);
            })()
        """.trimIndent()
    }
}
