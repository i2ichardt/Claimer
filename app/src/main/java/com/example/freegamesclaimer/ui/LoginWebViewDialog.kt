package com.example.freegamesclaimer.ui

import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
fun LoginWebViewDialog(
    storeName: String,
    loginUrl: String,
    onDismiss: () -> Unit,
    onSessionCaptured: (Map<String, String>) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                Text(
                    "Sign in to $storeName, then save. The password is not stored.",
                    modifier = Modifier.padding(16.dp)
                )
                Button(
                    onClick = {
                        val raw = CookieManager.getInstance().getCookie(loginUrl).orEmpty()
                        val map = raw.split(';')
                            .map { it.trim() }
                            .filter { it.contains('=') }
                            .associate {
                                val parts = it.split('=', limit = 2)
                                parts[0] to parts.getOrElse(1) { "" }
                            }
                        if (map.isNotEmpty()) onSessionCaptured(map) else onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                ) { Text("Save session") }
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            webViewClient = WebViewClient()
                            loadUrl(loginUrl)
                        }
                    }
                )
            }
        }
    }
}
