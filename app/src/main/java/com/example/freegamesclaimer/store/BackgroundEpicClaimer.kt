package com.example.freegamesclaimer.store

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Claims one Epic game in an off-screen WebView that shares the sign-in made in the app.
 * Callers must first check that the person lets the app accept Epic's terms.
 * Anything it cannot finish comes back as a step the caller hands to the person.
 */
class BackgroundEpicClaimer {
    @SuppressLint("SetJavaScriptEnabled")
    suspend fun claim(context: Context, url: String): ClaimStep = withContext(Dispatchers.Main) {
        val view = WebView(context.applicationContext)
        try {
            view.settings.javaScriptEnabled = true
            view.settings.domStorageEnabled = true
            view.settings.userAgentString = USER_AGENT
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(view, true)
            view.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (!request.isForMainFrame) return false
                    val host = request.url.host?.lowercase().orEmpty()
                    return host != "epicgames.com" && !host.endsWith(".epicgames.com")
                }
            }
            // The page needs a real size to lay out its buttons, even though nobody sees it.
            view.measure(
                View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(HEIGHT, View.MeasureSpec.EXACTLY)
            )
            view.layout(0, 0, WIDTH, HEIGHT)
            view.onResume()
            view.loadUrl(url)

            var last = ClaimStep("WAITING", "page did not load")
            withTimeoutOrNull(TIMEOUT_MS) {
                while (true) {
                    delay(STEP_MS)
                    last = step(view)
                    if (last.final) break
                }
            }
            CookieManager.getInstance().flush()
            last
        } finally {
            view.stopLoading()
            view.destroy()
        }
    }

    private suspend fun step(view: WebView): ClaimStep = suspendCancellableCoroutine { result ->
        ClaimScript.step(view, "epic", AutoAccept(epic = true, gog = false)) { if (result.isActive) result.resume(it) }
    }

    private companion object {
        const val WIDTH = 1080
        const val HEIGHT = 2200
        const val STEP_MS = 1200L
        // Recorded claims took 20 to 75 seconds, most of it Epic's invisible captcha check.
        const val TIMEOUT_MS = 180_000L
    }
}
