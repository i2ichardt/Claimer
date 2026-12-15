package com.example.freegamesclaimer.store

import com.example.freegamesclaimer.data.FreeOffer
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

fun isOfficialStoreUrl(url: String): Boolean {
    val host = hostOf(url)
    return when (host) {
        "store.epicgames.com" -> {
            val path = url.substringAfter("store.epicgames.com", "").lowercase()
            val slug = when {
                path.contains("/p/") -> path.substringAfter("/p/").substringBefore("/").substringBefore("?")
                path.contains("/bundles/") -> path.substringAfter("/bundles/").substringBefore("/").substringBefore("?")
                else -> ""
            }
            slug.isNotBlank() && slug != "home" && slug != "[]" && !slug.matches(Regex("[0-9a-f]{20,}"))
        }
        "store.steampowered.com" -> Regex("/app/\\d+").containsMatchIn(url)
        "www.gog.com", "gog.com" -> url.contains("/game/")
        "gaming.amazon.com", "luna.amazon.com" -> true
        else -> false
    }
}

fun cleanGiveawayTitle(raw: String): String {
    return raw
        .replace(Regex("\\([^)]*\\)"), " ")
        .replace(Regex("(?i)\\b(steam|epic|gog|prime)\\b"), " ")
        .replace(Regex("(?i)\\b(key|giveaway|gift|free)\\b"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
}

/** True only when Steam currently lists a 100% discount, not a free-to-play title. */
fun verifySteamFree(title: String): FreeOffer? {
    val query = cleanGiveawayTitle(title)
    if (query.length < 3) return null
    val encoded = URLEncoder.encode(query, "UTF-8")
    val text = httpGet("https://store.steampowered.com/api/storesearch/?term=$encoded&l=english&cc=US") ?: return null
    val items = JSONObject(text).optJSONArray("items") ?: return null
    for (i in 0 until items.length()) {
        val item = items.optJSONObject(i) ?: continue
        val name = item.optString("name")
        if (!titlesMatch(query, name)) continue
        val price = item.optJSONObject("price") ?: continue
        val initial = price.optInt("initial", 0)
        val finalPrice = price.optInt("final", -1)
        if (initial <= 0 || finalPrice != 0) continue
        val id = item.optInt("id", 0)
        if (id == 0) continue
        return FreeOffer(
            id = "steam-$id",
            title = name,
            store = "steam",
            url = "https://store.steampowered.com/app/$id/",
            free = true,
            discountPercent = 100,
            priceLabel = "Free"
        )
    }
    return null
}

/** True only when GOG's catalog price is $0 right now. */
fun verifyGogFree(title: String): FreeOffer? {
    val query = cleanGiveawayTitle(title)
    if (query.length < 3) return null
    val encoded = URLEncoder.encode(query, "UTF-8")
    val text = httpGet(
        "https://catalog.gog.com/v1/catalog?limit=8&query=$encoded&countryCode=US&currencyCode=USD&locale=en-US&productType=in:game"
    ) ?: return null
    val products = JSONObject(text).optJSONArray("products") ?: return null
    for (i in 0 until products.length()) {
        val product = products.optJSONObject(i) ?: continue
        val name = product.optString("title")
        if (!titlesMatch(query, name)) continue
        val price = product.optJSONObject("price") ?: continue
        val amount = price.optJSONObject("finalMoney")?.optString("amount")
            ?: price.optString("final")
            ?: price.optJSONObject("finalMoney")?.optDouble("amount")?.toString()
        if (!isZeroMoney(amount) && !price.optBoolean("isFree", false)) continue
        val slug = product.optString("slug")
        if (slug.isBlank()) continue
        return FreeOffer(
            id = "gog-" + product.optString("id", slug),
            title = name,
            store = "gog",
            url = "https://www.gog.com/en/game/$slug",
            free = true,
            discountPercent = 100,
            priceLabel = "Free"
        )
    }
    return null
}

fun verifySteamAppFree(appId: String): Boolean {
    if (appId.toIntOrNull() == null) return false
    val text = httpGet("https://store.steampowered.com/api/appdetails?appids=$appId&cc=us&filters=price_overview") ?: return false
    val price = JSONObject(text)
        .optJSONObject(appId)
        ?.optJSONObject("data")
        ?.optJSONObject("price_overview")
        ?: return false
    return price.optInt("initial", 0) > 0 && price.optInt("final", -1) == 0
}

private fun titlesMatch(query: String, name: String): Boolean {
    val a = query.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
    val b = name.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
    if (a.isBlank() || b.isBlank()) return false
    return a == b || b.startsWith(a) || a.startsWith(b)
}

private fun isZeroMoney(raw: String?): Boolean {
    if (raw.isNullOrBlank()) return false
    val digits = raw.filter { it.isDigit() || it == '.' }
    return digits.toDoubleOrNull() == 0.0
}

private fun httpGet(url: String): String? {
    return try {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.setRequestProperty("User-Agent", USER_AGENT)
        conn.setRequestProperty("Accept", "application/json")
        conn.connectTimeout = 15000
        conn.readTimeout = 15000
        val stream = if (conn.responseCode >= 400) conn.errorStream else conn.inputStream
        stream?.bufferedReader()?.use { it.readText() }
    } catch (_: Exception) {
        null
    }
}
