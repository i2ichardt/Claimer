package com.example.freegamesclaimer.store

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Claims a temporary 100%-off Steam package via the store add-free-license endpoint.
 * A 2xx response alone is not proof of success: Steam must return an explicit success flag.
 */
class SteamRateLimitedException : IllegalStateException("Steam rate limited")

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
            val text = (if (code >= 400) conn.errorStream else conn.inputStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code == 429) return@withContext Result.failure(SteamRateLimitedException())
            if (code !in 200..299) return@withContext Result.failure(IllegalStateException("Steam claim failed (HTTP $code)"))
            val response = try { JSONObject(text) } catch (_: Exception) {
                return@withContext Result.failure(IllegalStateException("Steam returned an unrecognized response; ownership was not confirmed"))
            }
            val success = when (val value = response.opt("success")) {
                is Number -> value.toInt() == 1
                is Boolean -> value
                else -> false
            }
            if (success) Result.success("Steam confirmed package $subId was added")
            else Result.failure(IllegalStateException("Steam did not confirm package $subId (result: ${response.opt("purchase_result_details") ?: response.opt("success")})"))
        } catch (e: Exception) { Result.failure(e) }
    }
}

fun steamSubId(url: String): String? {
    val patterns = listOf(
        Regex("[?&]subid=(\\d+)", RegexOption.IGNORE_CASE),
        Regex("/sub/(\\d+)", RegexOption.IGNORE_CASE)
    )
    return patterns.firstNotNullOfOrNull { it.find(url)?.groupValues?.getOrNull(1) }
}
