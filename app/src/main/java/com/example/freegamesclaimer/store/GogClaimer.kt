package com.example.freegamesclaimer.store

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Clean-room GOG claimer based on public endpoint behavior.
 * Uses authenticated cookies (gog-al / gog_us) captured via WebView.
 */
class GogClaimer {
    suspend fun claim(cookies: Map<String, String>): Result<String> = withContext(Dispatchers.IO) {
        try {
            val cookieHeader = cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }
            val url = URL("https://www.gog.com/giveaway/claim")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.setRequestProperty("Cookie", cookieHeader)
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android)")
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            val code = conn.responseCode
            if (code in 200..299) {
                Result.success("GOG claim request succeeded (HTTP $code). Verify in library.")
            } else {
                Result.failure(Exception("GOG claim failed: HTTP $code"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}