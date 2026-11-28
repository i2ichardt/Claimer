package com.example.freegamesclaimer.ui

import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import com.example.freegamesclaimer.store.Store

@Composable
fun LoginWebViewDialog(
    store: Store,
    onDismiss: () -> Unit,
    onSessionCaptured: (Map<String, String>) -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            // Capture cookies after login pages
                            val cookieManager = CookieManager.getInstance()
                            val cookies = cookieManager.getCookie(url ?: store.loginUrl)
                            if (!cookies.isNullOrBlank()) {
                                val cookieMap = cookies.split(";").associate {
                                    val parts = it.trim().split("=", limit = 2)
                                    parts[0] to (parts.getOrNull(1) ?: "")
                                }
                                onSessionCaptured(cookieMap)
                            }
                        }
                    }
                    loadUrl(store.loginUrl)
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}