package com.example.freegamesclaimer.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Clean-room discovery against public feeds.
 * GamerPower attribution is required by their terms.
 */
class DiscoveryServiceImpl : DiscoveryService {
    override suspend fun discoverOffers(): List<FreeOffer> = withContext(Dispatchers.IO) {
        val offers = mutableListOf<FreeOffer>()
        offers += fetchGamerPower()
        offers += fetchEpicPromotions()
        offers.distinctBy { "${it.store}:${it.title.lowercase()}" }
    }

    private fun fetchGamerPower(): List<FreeOffer> {
        return try {
            val text = httpGet(
                "https://www.gamerpower.com/api/filter?platform=epic-games-store+steam+gog&type=game"
            )
            val arr = JSONArray(text)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val platforms = o.optString("platforms")
                FreeOffer(
                    id = o.opt("id")?.toString() ?: return@mapNotNull null,
                    title = o.optString("title").ifBlank { return@mapNotNull null },
                    store = storeFromPlatforms(platforms),
                    url = o.optString("open_giveaway_url"),
                    worthUsd = parseWorth(o.optString("worth")),
                    expiresAt = o.optString("end_date").ifBlank { null }
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun fetchEpicPromotions(): List<FreeOffer> {
        return try {
            val text = httpGet(
                "https://store-site-backend-static-ipv4.ak.epicgames.com/freeGamesPromotions?locale=en-US&country=US"
            )
            val elements = JSONObject(text)
                .getJSONObject("data")
                .getJSONObject("Catalog")
                .getJSONObject("searchStore")
                .getJSONArray("elements")
            (0 until elements.length()).mapNotNull { i ->
                val el = elements.optJSONObject(i) ?: return@mapNotNull null
                if (!isFreeNow(el)) return@mapNotNull null
                val slug = el.optString("urlSlug")
                val categories = el.optJSONArray("categories")?.toString().orEmpty()
                FreeOffer(
                    id = "epic-" + el.optString("id"),
                    title = el.optString("title").ifBlank { return@mapNotNull null },
                    store = "epic",
                    url = if (slug.isNotBlank()) "https://store.epicgames.com/p/$slug" else "https://store.epicgames.com/free-games",
                    worthUsd = priceUsd(el),
                    isMobile = categories.contains("EG_MOBILE")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun isFreeNow(element: JSONObject): Boolean {
        val promotions = element.optJSONObject("promotions") ?: return false
        val groups = promotions.optJSONArray("promotionalOffers") ?: return false
        for (i in 0 until groups.length()) {
            val inner = groups.optJSONObject(i)?.optJSONArray("promotionalOffers") ?: continue
            for (j in 0 until inner.length()) {
                val discount = inner.optJSONObject(j)
                    ?.optJSONObject("discountSetting")
                    ?.optInt("discountPercentage", -1) ?: -1
                if (discount == 0 || discount == 100) return true
            }
        }
        return false
    }

    private fun priceUsd(element: JSONObject): Double? {
        val total = element.optJSONObject("price")?.optJSONObject("totalPrice") ?: return null
        val original = total.optInt("originalPrice", 0)
        return if (original > 0) original / 100.0 else null
    }

    private fun parseWorth(raw: String): Double? {
        val digits = raw.filter { it.isDigit() || it == '.' }
        return digits.toDoubleOrNull()
    }

    private fun storeFromPlatforms(platforms: String): String {
        val p = platforms.lowercase()
        return when {
            "epic" in p -> "epic"
            "steam" in p -> "steam"
            "gog" in p -> "gog"
            "prime" in p || "amazon" in p -> "prime"
            else -> "other"
        }
    }

    private fun httpGet(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.setRequestProperty("User-Agent", "FreeGamesClaimer/0.1 (Android)")
        conn.setRequestProperty("Accept", "application/json")
        conn.connectTimeout = 15000
        conn.readTimeout = 15000
        conn.inputStream.bufferedReader().use { return it.readText() }
    }
}
