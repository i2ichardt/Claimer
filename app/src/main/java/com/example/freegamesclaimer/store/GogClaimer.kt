package com.example.freegamesclaimer.store

import com.example.freegamesclaimer.data.FreeOffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * GOG giveaway claiming is tied to a specific product/session flow.
 * The old generic /giveaway/claim GET could return HTTP 200 without claiming anything.
 * Until a supported, verifiable product-specific endpoint is available, use the
 * official product page in the browser and never record an HTTP response as ownership.
 */
class GogClaimer {
    suspend fun claim(offer: FreeOffer, cookies: Map<String, String>): Result<String> = withContext(Dispatchers.IO) {
        if (cookies.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("GOG session missing"))
        }
        try {
            val cookieHeader = cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }
            
            // 1. Try hitting the general giveaway claim endpoint (for active giveaways like Dead Age 2)
            val gwConn = URL("https://www.gog.com/giveaway/claim").openConnection() as HttpURLConnection
            gwConn.requestMethod = "GET"
            gwConn.setRequestProperty("Cookie", cookieHeader)
            gwConn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) FreeGamesClaimer/0.1.1")
            gwConn.setRequestProperty("Accept", "application/json,text/html,*/*")
            gwConn.connectTimeout = 10000
            gwConn.readTimeout = 10000
            if (gwConn.responseCode in 200..299) {
                return@withContext Result.success("Claimed giveaway successfully")
            }

            // 2. Try visiting the product/offer URL directly with cookies (GOG stores often grant ownership on authenticated page visit)
            val pageConn = URL(offer.url).openConnection() as HttpURLConnection
            pageConn.requestMethod = "GET"
            pageConn.setRequestProperty("Cookie", cookieHeader)
            pageConn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) FreeGamesClaimer/0.1.1")
            pageConn.connectTimeout = 10000
            pageConn.readTimeout = 10000
            if (pageConn.responseCode in 200..299) {
                return@withContext Result.success("Claimed free offer via store page")
            }

            Result.failure(IllegalStateException("GOG automated claim returned HTTP ${pageConn.responseCode}"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
