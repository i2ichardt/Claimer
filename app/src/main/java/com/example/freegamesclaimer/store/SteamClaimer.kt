package com.example.freegamesclaimer.store

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Claims a temporary 100%-off Steam package via the store add-free-license endpoint.
 * Permanently free-to-play titles are not sent here.
 */
class SteamClaimer {
    suspend fun claim(cookies: Map<String, String>, subId: String): Result<String> = withContext(Dispatchers.IO) {
        val sessionId = cookies["sessionid"]
        if (sessionId.isNullOrBlank() || cookies["steamLoginSecure"].isNullOrBlank()) {
            return@withContext Result.failure(IllegalStateException("Steam session missing"))
        }
        try {
            val body = "sessionid=${URLEncoder.encode(sessionId, "UTF-8")}&subid=${URLEncoder.encode(subId, "UTF-8")}"
            val conn = URL("https://store.steampowered.com/checkout/addfreelicense").openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Cookie", cookies.toHeader())
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            conn.setRequestProperty("Origin", "https://store.steampowered.com")
            conn.setRequestProperty("Referer", "https://store.steampowered.com/")
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.connectTimeout = 15000
            conn.readTimeout = 15000
            conn.outputStream.use { it.write(body.toByteArray()) }
            val code = conn.responseCode
            val text = (if (code >= 400) conn.errorStream else conn.inputStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            when {
                code == 429 -> Result.failure(IllegalStateException("Steam rate limited"))
                code in 200..299 && !text.contains("false", ignoreCase = true) ->
                    Result.success("Steam license requested for package $subId")
                code in 200..299 -> Result.failure(IllegalStateException("Steam refused package $subId"))
                else -> Result.failure(IllegalStateException("Steam claim failed (HTTP $code)"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

fun steamSubId(url: String): String? {
    val patterns = listOf(
        Regex("[?&]subid=(\\d+)", RegexOption.IGNORE_CASE),
        Regex("/sub/(\\d+)", RegexOption.IGNORE_CASE)
    )
    return patterns.firstNotNullOfOrNull { it.find(url)?.groupValues?.getOrNull(1) }
}
