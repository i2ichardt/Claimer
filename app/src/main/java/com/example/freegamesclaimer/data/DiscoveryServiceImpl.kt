package com.example.freegamesclaimer.data

import android.util.Xml
import com.example.freegamesclaimer.store.GOG_GIVEAWAY_ID_PREFIX
import com.example.freegamesclaimer.store.GOG_HOME
import com.example.freegamesclaimer.store.parseGogGiveaway
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL

/**
 * Free offers come from giveaway feeds. Sale lists are a separate, on-demand search
 * and are never claimed.
 */
class DiscoveryServiceImpl : DiscoveryService {
    override suspend fun discoverOffers(): List<FreeOffer> = discoverOffers {}

    suspend fun discoverOffers(onProgress: (String) -> Unit): List<FreeOffer> = withContext(Dispatchers.IO) {
        val enabled = try { com.example.freegamesclaimer.AppGraph.repo.enabledStores() } catch (_: Exception) { setOf("epic", "steam", "gog", "prime") }
        val filterPrime = try { com.example.freegamesclaimer.AppGraph.repo.filterPrimeLinkedEnabled() } catch (_: Exception) { false }
        val hasEpicOrSteam = try { com.example.freegamesclaimer.AppGraph.vault.hasSession("epic") || com.example.freegamesclaimer.AppGraph.vault.hasSession("steam") } catch (_: Exception) { false }

        val offers = mutableListOf<FreeOffer>()
        if ("epic" in enabled) {
            onProgress("Querying Epic Games Store for free offers...")
            offers += fetchEpicPromotions()
        }
        if ("steam" in enabled) {
            onProgress("Querying Steam for free offers...")
            offers += fetchSteamFree()
        }
        if ("gog" in enabled) {
            onProgress("Querying GOG for free offers...")
            offers += fetchGogGiveaway()
            offers += fetchGogFree()
        }
        if ("prime" in enabled) {
            onProgress("Querying Prime Gaming...")
            val primeOffers = fetchPrimeOffers()
            offers += if (filterPrime && !hasEpicOrSteam) {
                primeOffers.filter { offer -> !needsLinkedStore(offer.title) }
            } else {
                primeOffers
            }
        }
        onProgress("Checking community giveaway feeds...")
        offers += fetchGamerPowerOffers()
        offers
            .filter { offer ->
                offer.store in enabled &&
                    offer.free && (
                    offer.url.contains("store.epicgames.com") ||
                        offer.url.startsWith("https://store.steampowered.com/app/") ||
                        offer.url.contains("gog.com/en/game/") ||
                        offer.url.contains("gog.com/game/") ||
                        (offer.store == "prime" && offer.url.startsWith("https://luna.amazon.com/claims/"))
                    ) && com.example.freegamesclaimer.store.isOfficialStoreUrl(offer.url)
            }
            .distinctBy { "${it.store}:${it.id}" }
            // The same giveaway often appears in both the store's own feed and GamerPower.
            .distinctBy { it.url.lowercase() }
    }

    suspend fun searchSales(): List<FreeOffer> = searchSales {}

    suspend fun searchSales(onProgress: (String) -> Unit): List<FreeOffer> = withContext(Dispatchers.IO) {
        val enabled = try { com.example.freegamesclaimer.AppGraph.repo.enabledStores() } catch (_: Exception) { setOf("epic", "steam", "gog", "prime") }
        val sales = mutableListOf<FreeOffer>()
        if ("steam" in enabled) {
            onProgress("Querying Steam specials...")
            sales += fetchSteamSpecials()
        }
        if ("gog" in enabled) {
            onProgress("Querying GOG deals...")
            sales += fetchGogDeals()
        }
        sales
            .filter { !it.free }
            .distinctBy { "${it.store}:${it.title.lowercase()}" }
    }

    /**
     * Prime Gaming has no supported public offers API. Use the Prime-specific
     * LootScraper Atom feed for discovery, but only retain entries whose claim URL
     * is an official Amazon Luna claims page. No key-site links enter the catalog.
     */
    private fun fetchPrimeOffers(): List<FreeOffer> {
        return try {
            val noEpic = try { com.example.freegamesclaimer.AppGraph.repo.noEpicPrimeLinked() } catch (_: Exception) { false }
            val noSteam = try { com.example.freegamesclaimer.AppGraph.repo.noSteamPrimeLinked() } catch (_: Exception) { false }
            val noGog = try { com.example.freegamesclaimer.AppGraph.repo.noGogPrimeLinked() } catch (_: Exception) { false }

            val xml = httpGet("https://feed.eikowagenknecht.com/lootscraper_amazon_game.xml")
            val parser = Xml.newPullParser()
            parser.setInput(xml.byteInputStream(Charsets.UTF_8), "UTF-8")
            val found = mutableListOf<FreeOffer>()
            var title = ""
            var externalId = ""
            var claimUrl = ""
            var imageUrl = ""
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    when (parser.name.lowercase()) {
                        "entry" -> { title = ""; externalId = ""; claimUrl = ""; imageUrl = "" }
                        "title" -> title = parser.nextText().trim()
                        "id" -> externalId = parser.nextText().trim()
                        // Atom XHTML content is nested markup, so inspect its image element
                        // instead of calling nextText() on the content node.
                        "img" -> {
                            val candidate = parser.getAttributeValue(null, "src")
                            if (!candidate.isNullOrBlank()) imageUrl = candidate
                        }
                        "thumbnail", "image" -> {
                            val candidate = parser.getAttributeValue(null, "url") ?: parser.getAttributeValue(null, "href")
                            if (!candidate.isNullOrBlank()) imageUrl = candidate
                        }
                        "link" -> {
                            val href = parser.getAttributeValue(null, "href")?.trim().orEmpty()
                            val host = runCatching { java.net.URL(href).host.lowercase() }.getOrDefault("")
                            if (host == "luna.amazon.com" || host == "gaming.amazon.com" || host.endsWith(".amazon.com")) {
                                claimUrl = href
                            }
                        }
                    }
                } else if (event == XmlPullParser.END_TAG && parser.name.equals("entry", true)) {
                    val host = runCatching { java.net.URL(claimUrl).host.lowercase() }.getOrDefault("")
                    val isPrimeHost = host == "luna.amazon.com" || host == "gaming.amazon.com" || host.endsWith(".amazon.com")
                    if (title.isNotBlank() && isPrimeHost && claimUrl.isNotBlank()) {
                        val cleanTitle = title.substringAfter(" - ", title).trim()
                        val lower = (cleanTitle + " " + claimUrl).lowercase()
                        val reqEpic = lower.contains("epic")
                        val reqSteam = lower.contains("steam")
                        val reqGog = lower.contains("gog")
                        val skip = (noEpic && reqEpic) || (noSteam && reqSteam) || (noGog && reqGog)

                        if (!skip) {
                            val stableId = externalId.ifBlank { claimUrl }
                            val artCandidate = imageUrl.trim().replace("&amp;", "&")
                            val art = when {
                                artCandidate.startsWith("//") -> "https:$artCandidate"
                                artCandidate.startsWith("https://", true) -> artCandidate
                                else -> null
                            }
                            found.add(FreeOffer(
                                id = "prime-" + stableId.hashCode().toUInt().toString(16),
                                title = cleanTitle,
                                store = "prime",
                                url = claimUrl,
                                free = true,
                                priceLabel = "Included with Prime",
                                imageUrl = art
                            ))
                        }
                    }
                }
                event = parser.next()
            }
            found.distinctBy { it.id }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun needsLinkedStore(title: String): Boolean {
        return Regex("""\b(epic|steam|ubisoft|origin)\b""", RegexOption.IGNORE_CASE).containsMatchIn(title)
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
                val title = el.optString("title").trim()
                if (title.isBlank() || title.contains("Mystery Game", ignoreCase = true) || title == "[]") {
                    return@mapNotNull null
                }
                if (!isFreeNow(el)) return@mapNotNull null

                val slug = extractEpicSlug(el) ?: return@mapNotNull null

                val categories = el.optJSONArray("categories")?.toString().orEmpty()
                val priceObj = el.optJSONObject("price")?.optJSONObject("totalPrice")
                val original = priceObj?.optInt("originalPrice", 0) ?: 0
                val worthUsd = if (original > 0) original / 100.0 else null

                FreeOffer(
                    id = "epic-" + el.optString("id", slug),
                    title = title,
                    store = "epic",
                    url = "https://store.epicgames.com/en-US/p/$slug",
                    worthUsd = worthUsd,
                    isMobile = categories.contains("EG_MOBILE"),
                    free = true,
                    discountPercent = 100,
                    priceLabel = "Free",
                    imageUrl = epicImage(el)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun extractEpicSlug(element: JSONObject): String? {
        val candidates = mutableListOf<String?>()

        candidates.add(
            element.optJSONObject("catalogNs")
                ?.optJSONArray("mappings")
                ?.optJSONObject(0)
                ?.optString("pageSlug")
        )

        candidates.add(
            element.optJSONArray("offerMappings")
                ?.optJSONObject(0)
                ?.optString("pageSlug")
        )

        element.optJSONArray("customAttributes")?.let { attrs ->
            for (i in 0 until attrs.length()) {
                val attr = attrs.optJSONObject(i) ?: continue
                val key = attr.optString("key")
                if (key == "com.epicgames.app.productSlug" || key == "productSlug" || key == "pageSlug") {
                    candidates.add(attr.optString("value"))
                }
            }
        }

        candidates.add(element.optString("productSlug"))
        candidates.add(element.optString("urlSlug"))

        for (candidate in candidates) {
            if (candidate.isNullOrBlank()) continue
            val clean = candidate.trim().substringBefore("/").substringBefore("?").lowercase()
            if (clean.isNotBlank() && clean != "home" && clean != "[]" && clean != "null") {
                return clean
            }
        }

        val titleSlug = element.optString("title")
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
        return titleSlug.ifBlank { null }
    }

    private fun epicImage(element: JSONObject): String? {
        val images = element.optJSONArray("keyImages") ?: return null
        var fallback: String? = null
        for (i in 0 until images.length()) {
            val image = images.optJSONObject(i) ?: continue
            val url = image.optString("url")
            val full = if (url.startsWith("//")) "https:$url" else url
            if (!full.startsWith("http")) continue
            val type = image.optString("type")
            if (type == "OfferImageTall" || type == "Thumbnail") return full
            if (fallback == null) fallback = full
        }
        return fallback
    }

    private fun fetchSteamFree(): List<FreeOffer> {
        return try {
            val text = httpGet(
                "https://store.steampowered.com/search/results/?start=0&count=100&infinite=1&specials=1&sort_by=Price_ASC&cc=us&l=english"
            )
            val html = JSONObject(text).optString("results_html")
            parseSteamSearch(html)
                .filter { it.free && it.discountPercent == 100 }
                .map { offer ->
                    val appId = Regex("""/app/(\d+)""").find(offer.url)?.groupValues?.getOrNull(1)
                    offer.copy(packageId = appId?.let(::resolveSteamPackageId))
                }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /** The homepage banner giveaway is not in GOG's catalog feed, where it keeps its normal price. */
    private fun fetchGogGiveaway(): List<FreeOffer> = try {
        listOfNotNull(parseGogGiveaway(httpGet(GOG_HOME))?.let { giveaway ->
            FreeOffer(
                id = GOG_GIVEAWAY_ID_PREFIX + giveaway.slug,
                title = giveaway.title,
                store = "gog",
                url = giveaway.url,
                expiresAt = giveaway.endsAt,
                free = true,
                discountPercent = 100,
                priceLabel = "Free"
            )
        })
    } catch (_: Exception) {
        emptyList()
    }

    private fun fetchGogFree(): List<FreeOffer> {
        return try {
            val text = httpGet(
                "https://catalog.gog.com/v1/catalog?countryCode=US&currencyCode=USD&limit=40&locale=en-US&order=desc:discount&productType=in:game&discounted=eq:true"
            )
            val products = JSONObject(text).optJSONArray("products") ?: return emptyList()
            (0 until products.length()).mapNotNull { i ->
                val product = products.optJSONObject(i) ?: return@mapNotNull null
                val title = product.optString("title").trim()
                if (title.isBlank() || title.contains("demo", ignoreCase = true)) return@mapNotNull null
                val slug = product.optString("slug").trim()
                if (slug.isBlank()) return@mapNotNull null
                val price = product.optJSONObject("price") ?: return@mapNotNull null

                val finalAmount = price.optJSONObject("finalMoney")?.optString("amount")?.toDoubleOrNull()
                    ?: price.optString("final").toDoubleOrNull()
                    ?: price.optDouble("finalMoney", -1.0).takeIf { it >= 0 }
                val baseAmount = price.optJSONObject("baseMoney")?.optString("amount")?.toDoubleOrNull()
                    ?: price.optString("base").toDoubleOrNull()
                    ?: price.optDouble("baseMoney", -1.0).takeIf { it >= 0 }
                val discountPct = price.optInt("discountPercentage", -1)
                    .takeIf { it >= 0 }
                    ?: price.optString("discount").toIntOrNull()
                    ?: if (finalAmount == 0.0 && baseAmount != null && baseAmount > 0.0) 100 else null

                val isFree = finalAmount == 0.0 || discountPct == 100 || price.optBoolean("isFree", false)
                if (!isFree) return@mapNotNull null

                FreeOffer(
                    id = "gog-" + product.optString("id", slug),
                    title = title,
                    store = "gog",
                    url = "https://www.gog.com/en/game/$slug",
                    worthUsd = baseAmount?.takeIf { it > 0.0 },
                    free = true,
                    discountPercent = 100,
                    priceLabel = "Free",
                    imageUrl = product.optString("coverHorizontal").ifBlank { null }
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Steam search exposes an app ID, not the package ID required by addfreelicense.
     * Resolve only unambiguous single-package apps; unresolved apps go to browser review.
     */
    private fun resolveSteamPackageId(appId: String): String? {
        return try {
            val text = httpGet("https://store.steampowered.com/api/appdetails?appids=$appId&cc=us&l=en")
            val root = JSONObject(text).optJSONObject(appId) ?: return null
            if (!root.optBoolean("success")) return null
            val packages = root.optJSONObject("data")?.optJSONArray("packages") ?: return null
            if (packages.length() != 1) return null
            packages.opt(0)?.toString()?.takeIf { it.toLongOrNull() != null }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchSteamSpecials(): List<FreeOffer> {
        return try {
            val text = httpGet(
                "https://store.steampowered.com/search/results/?query=&start=0&count=50&specials=1&infinite=1&cc=us"
            )
            val html = JSONObject(text).optString("results_html")
            parseSteamSearch(html)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseSteamSearch(html: String): List<FreeOffer> {
        if (!html.contains("data-ds-appid")) return emptyList()
        return html.split("data-ds-appid=").drop(1).mapNotNull { chunk ->
            val appId = chunk.substringAfter("\"").substringBefore("\"")
            if (appId.toIntOrNull() == null) return@mapNotNull null
            val title = Regex("""class="title">([^<]+)</span>""")
                .find(chunk)?.groupValues?.getOrNull(1)
                ?.let(::unescape)
                ?.trim()
                .orEmpty()
            if (title.isBlank()) return@mapNotNull null
            val discount = Regex("""data-discount="(-?\d+)"""").find(chunk)?.groupValues?.getOrNull(1)?.replace("-", "")?.toIntOrNull()
            val cents = Regex("""data-price-final="(\d+)"""").find(chunk)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val original = Regex("""discount_original_price">\$([0-9,.]+)""")
                .find(chunk)?.groupValues?.getOrNull(1)?.replace(",", "")?.toDoubleOrNull()
            val image = Regex("""<img src="(https:[^"]+)"""").find(chunk)?.groupValues?.getOrNull(1)
            val free = (discount == 100) || (cents == 0 && discount != null && discount > 0)
            val price = when {
                free -> "Free"
                cents == null -> null
                else -> "$" + "%.2f".format(cents / 100.0)
            }
            FreeOffer(
                id = "steam-$appId",
                title = title,
                store = "steam",
                url = "https://store.steampowered.com/app/$appId/",
                free = free,
                discountPercent = discount,
                priceLabel = price,
                worthUsd = if (original != null && (cents == null || original > cents / 100.0 + 0.05)) original else null,
                imageUrl = image ?: "https://shared.fastly.steamstatic.com/store_item_assets/steam/apps/$appId/capsule_231x87.jpg"
            )
        }
    }

    fun parseSteamDbRows(rows: List<SteamDbRow>): List<FreeOffer> {
        return rows.mapNotNull { row ->
            val appId = Regex("""/app/(\d+)""").find(row.href)?.groupValues?.getOrNull(1) ?: return@mapNotNull null
            val title = row.title.trim()
            if (title.isBlank()) return@mapNotNull null
            val discount = Regex("""(\d+)\s*%""").find(row.discount)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val free = discount == 100 || row.price.contains("0.00") || row.price.equals("free", true)
            FreeOffer(
                id = "steamdb-$appId",
                title = title,
                store = "steam",
                url = "https://store.steampowered.com/app/$appId/",
                free = free,
                discountPercent = discount,
                priceLabel = if (free) "Free" else row.price.ifBlank { discount?.let { "-$it%" } },
                imageUrl = "https://shared.fastly.steamstatic.com/store_item_assets/steam/apps/$appId/capsule_231x87.jpg"
            )
        }
    }

    private fun fetchGogDeals(): List<FreeOffer> {
        return try {
            val text = httpGet(
                "https://catalog.gog.com/v1/catalog?countryCode=US&currencyCode=USD&limit=40&locale=en-US&order=desc:trending&productType=in:game&discounted=eq:true"
            )
            val products = JSONObject(text).optJSONArray("products") ?: return emptyList()
            (0 until products.length()).mapNotNull { i ->
                val p = products.optJSONObject(i) ?: return@mapNotNull null
                val title = p.optString("title").ifBlank { return@mapNotNull null }
                val slug = p.optString("slug")
                val price = p.optJSONObject("price")
                val finalAmount = price?.optJSONObject("finalMoney")?.optString("amount")?.toDoubleOrNull()
                val baseAmount = price?.optJSONObject("baseMoney")?.optString("amount")?.toDoubleOrNull()
                val discount = price?.optString("discount")?.toIntOrNull()
                    ?: price?.optInt("discountPercentage", -1)?.takeIf { it >= 0 }
                val free = finalAmount == 0.0 || discount == 100
                if (free || finalAmount == null) return@mapNotNull null
                FreeOffer(
                    id = "gog-sale-" + p.optString("id", slug),
                    title = title,
                    store = "gog",
                    url = if (slug.isBlank()) "https://www.gog.com/en" else "https://www.gog.com/en/game/$slug",
                    free = false,
                    discountPercent = discount,
                    priceLabel = "$" + "%.2f".format(finalAmount),
                    worthUsd = baseAmount,
                    imageUrl = p.optString("coverHorizontal").ifBlank { null }
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun isFreeNow(element: JSONObject): Boolean {
        val priceObj = element.optJSONObject("price")?.optJSONObject("totalPrice")
        val discountPrice = priceObj?.optInt("discountPrice", -1) ?: -1

        // If discountPrice > 0, it's paid right now
        if (discountPrice > 0) return false

        val promotions = element.optJSONObject("promotions") ?: return discountPrice == 0
        val promoGroups = promotions.optJSONArray("promotionalOffers")

        // If promotionalOffers is empty but upcomingPromotionalOffers has items, verify it's not purely upcoming
        if (promoGroups == null || promoGroups.length() == 0) {
            val upcomingGroups = promotions.optJSONArray("upcomingPromotionalOffers")
            if (upcomingGroups != null && upcomingGroups.length() > 0) {
                var isUpcomingOnly = false
                for (i in 0 until upcomingGroups.length()) {
                    val group = upcomingGroups.optJSONObject(i) ?: continue
                    val offers = group.optJSONArray("promotionalOffers") ?: continue
                    if (offers.length() > 0) {
                        isUpcomingOnly = true
                        break
                    }
                }
                if (isUpcomingOnly && discountPrice != 0) return false
            }
            return discountPrice == 0
        }

        val now = java.time.Instant.now()
        for (i in 0 until promoGroups.length()) {
            val group = promoGroups.optJSONObject(i) ?: continue
            val offers = group.optJSONArray("promotionalOffers") ?: continue
            for (j in 0 until offers.length()) {
                val promotion = offers.optJSONObject(j) ?: continue
                val startStr = promotion.optString("startDate")
                val endStr = promotion.optString("endDate")
                val start = runCatching { java.time.Instant.parse(startStr) }.getOrNull()
                val end = runCatching { java.time.Instant.parse(endStr) }.getOrNull()
                if (start != null && end != null) {
                    if (!now.isBefore(start) && now.isBefore(end)) {
                        val discountSetting = promotion.optJSONObject("discountSetting")
                        val discountPercentage = discountSetting?.optInt("discountPercentage", -1) ?: -1
                        if (discountPercentage == 0 || discountPercentage == 100 || discountPrice == 0) {
                            return true
                        }
                    }
                }
            }
        }

        return discountPrice == 0
    }

    private fun unescape(value: String): String {
        val amp = "&" + "amp;"
        val apos = "&" + "#39;"
        val quot = "&" + "quot;"
        return value.replace(amp, "&").replace(apos, "'").replace(quot, "\"").replace("\\/", "/")
    }

    private fun httpGet(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) FreeGamesClaimer/0.1.1")
        conn.setRequestProperty("Accept", "application/json,application/atom+xml,application/xml,text/html,*/*")
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        val stream = if (conn.responseCode >= 400) conn.errorStream else conn.inputStream
        return stream.bufferedReader().use { it.readText() }
    }

    private fun fetchGamerPowerOffers(): List<FreeOffer> {
        return try {
            val text = httpGet("https://www.gamerpower.com/api/filter?platform=epic-games-store+steam+gog&type=game")
            val array = JSONArray(text)
            (0 until array.length()).mapNotNull { i ->
                val obj = array.optJSONObject(i) ?: return@mapNotNull null
                val rawTitle = obj.optString("title")
                if (rawTitle.isBlank()) return@mapNotNull null
                val openUrl = obj.optString("open_giveaway_url")
                if (openUrl.isBlank()) return@mapNotNull null
                val platforms = obj.optString("platforms").lowercase()
                val worthStr = obj.optString("worth")
                val worthUsd = worthStr.filter { it.isDigit() || it == '.' }.toDoubleOrNull()
                val image = obj.optString("image").ifBlank { obj.optString("thumbnail") }.ifBlank { null }

                val resolvedUrl = runCatching {
                    val conn = URL(openUrl).openConnection() as HttpURLConnection
                    conn.instanceFollowRedirects = true
                    conn.requestMethod = "GET"
                    conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) FreeGamesClaimer/0.1.1")
                    conn.connectTimeout = 5000
                    conn.readTimeout = 5000
                    conn.connect()
                    val html = conn.inputStream.bufferedReader().use { it.readText() }
                    val canonical = Regex("""<link\s+rel=["']canonical["']\s+href=["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(html)?.groupValues?.getOrNull(1)
                        ?: Regex("""<meta\s+property=["']og:url["']\s+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE).find(html)?.groupValues?.getOrNull(1)
                    canonical ?: conn.url.toString()
                }.getOrDefault(openUrl)

                val store = when {
                    resolvedUrl.contains("gog.com") || platforms.contains("gog") -> "gog"
                    resolvedUrl.contains("steampowered.com") || platforms.contains("steam") -> "steam"
                    resolvedUrl.contains("epicgames.com") || platforms.contains("epic") -> "epic"
                    else -> return@mapNotNull null
                }

                val cleanUrl = when (store) {
                    "gog" -> {
                        val slug = resolvedUrl.substringAfter("/game/", "").substringBefore("/").substringBefore("?")
                        if (slug.isNotBlank()) "https://www.gog.com/en/game/$slug" else resolvedUrl
                    }
                    "steam" -> {
                        val appId = Regex("""/app/(\d+)""").find(resolvedUrl)?.groupValues?.getOrNull(1)
                        if (appId != null) "https://store.steampowered.com/app/$appId/" else resolvedUrl
                    }
                    "epic" -> {
                        val path = resolvedUrl.substringAfter("store.epicgames.com", "").lowercase()
                        val slug = when {
                            path.contains("/p/") -> path.substringAfter("/p/").substringBefore("/").substringBefore("?")
                            path.contains("/bundles/") -> path.substringAfter("/bundles/").substringBefore("/").substringBefore("?")
                            else -> ""
                        }
                        if (slug.isNotBlank() && slug != "home" && slug != "[]") "https://store.epicgames.com/en-US/p/$slug" else resolvedUrl
                    }
                    else -> resolvedUrl
                }

                val title = cleanGiveawayTitle(rawTitle)
                if (title.isBlank()) return@mapNotNull null

                val stableId = obj.optString("id")
                FreeOffer(
                    id = "gp-$store-$stableId",
                    title = title,
                    store = store,
                    url = cleanUrl,
                    free = true,
                    discountPercent = 100,
                    priceLabel = "Free",
                    worthUsd = worthUsd,
                    imageUrl = image
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun cleanGiveawayTitle(raw: String): String {
        return raw
            .replace(Regex("\\([^)]*\\)"), " ")
            .replace(Regex("(?i)\\b(steam|epic|gog|prime)\\b"), " ")
            .replace(Regex("(?i)\\b(key|giveaway|gift|free)\\b"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}

data class SteamDbRow(val title: String, val href: String, val discount: String, val price: String)
