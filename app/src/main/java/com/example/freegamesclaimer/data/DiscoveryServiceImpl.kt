package com.example.freegamesclaimer.data

import com.example.freegamesclaimer.data.FreeOffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Clean-room discovery using public GamerPower and Epic endpoints.
 * Attribution to GamerPower.com is required by their ToS.
 */
class DiscoveryServiceImpl : DiscoveryService {
    override suspend fun discoverOffers(): List<FreeOffer> = withContext(Dispatchers.IO) {
        val offers = mutableListOf<FreeOffer>()
        offers += fetchGamerPower()
        offers += fetchEpicPromotions()
        offers
    }

    private fun fetchGamerPower(): List<FreeOffer> {
        return try {
            val url = URL("https://www.gamerpower.com/api/filter?platform=epic-games-store+steam+gog&type=game")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.setRequestProperty("User-Agent", "FreeGamesClaimer/0.1")
            conn.connectTimeout = 10000
            val text = conn.inputStream.bufferedReader().readText()
            val arr = org.json.JSONArray(text)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                FreeOffer(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    store = o.optString("platforms", "unknown"),
                    url = o.optString("open_giveaway_url"),
                    worthUsd = o.optDouble("worth", 0.0).takeIf { it > 0 },
                    expiresAt = o.optString("end_date")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun fetchEpicPromotions(): List<FreeOffer> {
        return try {
            val url = URL("https://store-site-backend-static-ipv4.ak.epicgames.com/freeGamesPromotions?locale=en-US&country=US")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.setRequestProperty("User-Agent", "FreeGamesClaimer/0.1")
            conn.connectTimeout = 10000
            val text = conn.inputStream.bufferedReader().readText()
            val root = JSONObject(text)
            val elements = root.getJSONObject("data")
                .getJSONObject("Catalog")
                .getJSONObject("searchStore")
                .getJSONArray("elements")
            (0 until elements.length()).mapNotNull { i ->
                val el = elements.getJSONObject(i)
                val promotions = el.optJSONObject("promotions")
                val promotionalOffers = promotions?.optJSONArray("promotionalOffers")
                if (promotionalOffers == null || promotionalOffers.length() == 0) return@mapNotNull null
                FreeOffer(
                    id = el.optString("id"),
                    title = el.optString("title"),
                    store = "Epic Games Store",
                    url = "https://store.epicgames.com/p/${el.optString("urlSlug", "")}",
                    isMobile = el.optJSONArray("categories")?.toString()?.contains("EG_MOBILE") == true
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}