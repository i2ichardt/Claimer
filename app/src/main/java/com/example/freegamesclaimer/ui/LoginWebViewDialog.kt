package com.example.freegamesclaimer.ui

import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import android.graphics.drawable.ColorDrawable

@Composable
fun LoginWebViewDialog(
    storeName: String,
    loginUrl: String,
    onDismiss: () -> Unit,
    onSessionCaptured: (Map<String, String>) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val view = LocalView.current
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window
            window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            window?.setBackgroundDrawable(ColorDrawable(0xFF0B0F1A.toInt()))
        }
        Column(Modifier.fillMaxSize().background(Color(0xFF0B0F1A))) {
            Text(
                "Sign in to $storeName, then save. The password is not stored.",
                color = Color.White,
                modifier = Modifier.padding(16.dp)
            )
            Button(
                onClick = {
                    val hosts = listOf(loginUrl, "https://www.gog.com", "https://auth.gog.com", "https://login.gog.com")
                    val map = hosts.flatMap { host ->
                        CookieManager.getInstance().getCookie(host).orEmpty().split(';')
                    }.map { it.trim() }.filter { it.contains('=') }.associate {
                        val parts = it.split('=', limit = 2)
                        parts[0] to parts.getOrElse(1) { "" }
                    }
                    if (map.isNotEmpty()) onSessionCaptured(map) else onDismiss()
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            ) { Text("Save session") }
            TextButton(onClick = onDismiss, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text("Close")
            }
            AndroidView(
                modifier = Modifier.fillMaxWidth().weight(1f),
                factory = { context ->
                    WebView(context).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        settings.userAgentString =
                            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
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
