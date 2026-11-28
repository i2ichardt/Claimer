package com.example.freegamesclaimer.store

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** Authenticated GET against GOG's public giveaway claim endpoint. */
class GogClaimer {
    suspend fun claim(cookies: Map<String, String>): Result<String> = withContext(Dispatchers.IO) {
        if (cookies.isEmpty()) return@withContext Result.failure(IllegalStateException("GOG session missing"))
        try {
            val conn = URL("https://www.gog.com/giveaway/claim").openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("Cookie", cookies.toHeader())
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Accept", "text/html,application/json")
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            val code = conn.responseCode
            when (code) {
                in 200..399 -> Result.success("GOG claim accepted (HTTP $code)")
                401, 403 -> Result.failure(IllegalStateException("GOG session expired (HTTP $code)"))
                else -> Result.failure(IllegalStateException("GOG claim failed (HTTP $code)"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

internal const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) FreeGamesClaimer/0.1"

internal fun Map<String, String>.toHeader(): String =
    entries.joinToString("; ") { "${it.key}=${it.value}" }
