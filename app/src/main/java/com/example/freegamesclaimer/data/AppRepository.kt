package com.example.freegamesclaimer.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicLong

/**
 * On-device catalog, claim history, and external key vault.
 * No account data leaves the phone.
 */
class AppRepository(context: Context) {
    private val dir = File(context.filesDir, "claimer").apply { mkdirs() }
    private val lock = Any()
    private val logIds = AtomicLong(System.currentTimeMillis() * 1000)

    fun saveOffers(offers: List<FreeOffer>) = synchronized(lock) {
        write("offers.json", JSONArray().apply {
            offers.forEach { o ->
                put(JSONObject().apply {
                    put("id", o.id)
                    put("title", o.title)
                    put("store", o.store)
                    put("url", o.url)
                    put("worthUsd", o.worthUsd ?: JSONObject.NULL)
                    put("expiresAt", o.expiresAt ?: JSONObject.NULL)
                    put("isMobile", o.isMobile)
                    put("free", o.free)
                    put("discountPercent", o.discountPercent ?: JSONObject.NULL)
                    put("priceLabel", o.priceLabel ?: JSONObject.NULL)
                    put("imageUrl", o.imageUrl ?: JSONObject.NULL)
                    put("packageId", o.packageId ?: JSONObject.NULL)
                    put("dlcFor", o.dlcFor ?: JSONObject.NULL)
                    put("missingBaseGame", o.missingBaseGame)
                })
            }
        }.toString())
    }

    fun offers(): List<FreeOffer> = synchronized(lock) {
        val text = read("offers.json") ?: return emptyList()
        val arr = JSONArray(text)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            FreeOffer(
                id = o.optString("id"),
                title = o.optString("title"),
                store = o.optString("store"),
                url = o.optString("url"),
                worthUsd = if (o.isNull("worthUsd")) null else o.optDouble("worthUsd"),
                expiresAt = if (o.isNull("expiresAt")) null else o.optString("expiresAt"),
                isMobile = o.optBoolean("isMobile"),
                free = o.optBoolean("free", false),
                discountPercent = if (o.isNull("discountPercent")) null else o.optInt("discountPercent"),
                priceLabel = if (o.isNull("priceLabel")) null else o.optString("priceLabel"),
                imageUrl = if (o.isNull("imageUrl")) null else o.optString("imageUrl").ifBlank { null },
                packageId = if (o.isNull("packageId")) null else o.optString("packageId").ifBlank { null },
                dlcFor = if (o.isNull("dlcFor")) null else o.optString("dlcFor").ifBlank { null },
                missingBaseGame = o.optBoolean("missingBaseGame", false)
            )
        }
    }

    fun addLog(entry: ClaimLogEntry) = synchronized(lock) {
        val current = logs()
            .filterNot { it.offerId == entry.offerId && it.outcome != "CLAIMED" }
            .toMutableList()
        current.add(0, entry.copy(id = logIds.incrementAndGet()))
        write("logs.json", JSONArray().apply {
            current.take(200).forEach { e ->
                put(JSONObject().apply {
                    put("id", e.id)
                    put("offerId", e.offerId)
                    put("title", e.title)
                    put("store", e.store)
                    put("timestamp", e.timestamp)
                    put("outcome", e.outcome)
                    put("detail", e.detail ?: JSONObject.NULL)
                    put("url", e.url ?: JSONObject.NULL)
                })
            }
        }.toString())
    }

    fun logs(): List<ClaimLogEntry> = synchronized(lock) {
        val text = read("logs.json") ?: return emptyList()
        val arr = JSONArray(text)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            ClaimLogEntry(
                id = o.optLong("id"),
                offerId = o.optString("offerId"),
                title = o.optString("title"),
                store = o.optString("store"),
                timestamp = o.optLong("timestamp"),
                outcome = o.optString("outcome"),
                detail = if (o.isNull("detail")) null else o.optString("detail"),
                url = if (o.isNull("url")) null else o.optString("url").ifBlank { null }
            )
        }
    }

    fun alreadyClaimed(offerId: String, title: String = "", store: String = "", url: String = ""): Boolean =
        logs().any { (it.outcome == "CLAIMED" || it.outcome == "INELIGIBLE" || it.outcome == "NOT_ELIGIBLE") && sameGame(it, offerId, title, url, store) }

    fun markIneligible(offerId: String, title: String = "", store: String = "", url: String = "") = synchronized(lock) {
        val entry = ClaimLogEntry(
            id = 0L,
            offerId = offerId,
            title = title,
            store = store,
            timestamp = System.currentTimeMillis(),
            outcome = "INELIGIBLE",
            detail = "Marked as not eligible by user",
            url = url
        )
        addLog(entry)
        val current = ineligibleSet().toMutableSet()
        val key = gameKey(url) ?: gameKey(offerId) ?: title.lowercase().trim()
        if (key.isNotBlank()) {
            current.add(key)
            write("ineligible.txt", current.joinToString(","))
        }
    }

    fun isIneligible(offerId: String, title: String = "", store: String = "", url: String = ""): Boolean = synchronized(lock) {
        val key = gameKey(url) ?: gameKey(offerId) ?: title.lowercase().trim()
        if (key.isBlank()) return false
        val set = ineligibleSet()
        if (set.contains(key)) return true
        return logs().any { (it.outcome == "INELIGIBLE" || it.outcome == "NOT_ELIGIBLE") && sameGame(it, offerId, title, url, store) }
    }

    private fun ineligibleSet(): Set<String> {
        val text = read("ineligible.txt") ?: return emptySet()
        return text.split(",").filter { it.isNotBlank() }.toSet()
    }

    fun reconcileClaims(offers: List<FreeOffer>) = synchronized(lock) {
        val named = logs().map { entry ->
            val known = offers.firstOrNull { sameGame(entry, it.id, it.title, it.url) }
                ?: offers.filter { it.store == "epic" && it.free }.singleOrNull()
                ?.takeIf { entry.title.equals("Free game", true) }
            if (known != null && (entry.title.equals("Free game", true) || entry.title.isBlank())) {
                entry.copy(title = known.title, store = known.store)
            } else entry
        }
        val owned = named.filter { it.outcome == "CLAIMED" }
        val kept = named.filter { entry ->
            entry.outcome == "CLAIMED" || owned.none { sameGame(it, entry.offerId, entry.title, entry.url.orEmpty()) }
        }.distinctBy { "${it.outcome}:${gameKey(it.url) ?: it.title.lowercase()}" }
        write("logs.json", JSONArray().apply {
            kept.forEach { e ->
                put(JSONObject().apply {
                    put("id", e.id)
                    put("offerId", e.offerId)
                    put("title", e.title)
                    put("store", e.store)
                    put("timestamp", e.timestamp)
                    put("outcome", e.outcome)
                    put("detail", e.detail ?: JSONObject.NULL)
                    put("url", e.url ?: JSONObject.NULL)
                })
            }
        }.toString())
    }

    private fun sameGame(entry: ClaimLogEntry, offerId: String, title: String, url: String, store: String = ""): Boolean {
        if (entry.offerId.isNotBlank() && entry.offerId == offerId) return true
        val left = gameKey(entry.url) ?: gameKey(entry.offerId)
        val right = gameKey(url) ?: gameKey(offerId)
        if (left != null && left == right) return true
        val entryTitle = entry.title.trim()
        return title.isNotBlank() &&
            (entry.store.isBlank() || store.isBlank() || entry.store.equals(store, true)) &&
            !entryTitle.equals("Free game", true) &&
            entryTitle.equals(title, ignoreCase = true)
    }

    private fun gameKey(url: String?): String? {
        if (url.isNullOrBlank()) return null
        Regex("""/app/(\d+)""").find(url)?.groupValues?.getOrNull(1)?.let { return "app:$it" }
        val epic = url.substringAfter("/p/", "").substringBefore("/").substringBefore("?").lowercase()
        if (epic.isNotBlank() && url.contains("epicgames.com")) return "epic:$epic"
        val gog = url.substringAfter("/game/", "").substringBefore("/").substringBefore("?").lowercase()
        if (gog.isNotBlank() && url.contains("gog.com")) return "gog:$gog"
        return null
    }

    fun addKey(key: ExternalKey) = synchronized(lock) {
        val current = keys().toMutableList()
        current.add(0, key.copy(id = System.currentTimeMillis()))
        writeKeys(current)
    }

    fun removeKey(id: Long) = synchronized(lock) {
        writeKeys(keys().filterNot { it.id == id })
    }

    fun priceAlertsEnabled(): Boolean = synchronized(lock) {
        read("price_alerts.txt")?.toBooleanStrictOrNull() ?: false
    }

    fun setPriceAlertsEnabled(enabled: Boolean) = synchronized(lock) {
        write("price_alerts.txt", enabled.toString())
    }

    fun autoClaimEnabled(): Boolean = synchronized(lock) {
        read("auto_claim.txt")?.toBooleanStrictOrNull() ?: true
    }

    fun setAutoClaimEnabled(enabled: Boolean) = synchronized(lock) {
        write("auto_claim.txt", enabled.toString())
    }

    fun keys(): List<ExternalKey> = synchronized(lock) {
        val text = read("keys.json") ?: return emptyList()
        val arr = JSONArray(text)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            ExternalKey(
                id = o.optLong("id"),
                sourceStore = o.optString("sourceStore"),
                targetStore = o.optString("targetStore"),
                gameTitle = o.optString("gameTitle"),
                redeemCode = o.optString("redeemCode"),
                redeemUrl = o.optString("redeemUrl"),
                status = o.optString("status", "PENDING")
            )
        }
    }

    fun saveSales(offers: List<FreeOffer>) = synchronized(lock) {
        write("sales.json", encodeOffers(offers))
    }

    fun sales(): List<FreeOffer> = synchronized(lock) {
        decodeOffers(read("sales.json"))
    }

    fun savePending(actions: List<PendingAction>) = synchronized(lock) {
        write("pending.json", JSONArray().apply {
            actions.forEach { a ->
                put(JSONObject().apply {
                    put("store", a.store)
                    put("title", a.title)
                    put("url", a.url)
                    put("offerId", a.offerId)
                })
            }
        }.toString())
    }

    fun pending(): List<PendingAction> = synchronized(lock) {
        val text = read("pending.json") ?: return emptyList()
        val arr = JSONArray(text)
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val url = o.optString("url")
            if (url.isBlank()) return@mapNotNull null
            PendingAction(o.optString("store"), o.optString("title"), url, o.optString("offerId"))
        }
    }

    fun removePending(offerId: String) = synchronized(lock) {
        if (offerId.isBlank()) return@synchronized
        savePending(pending().filterNot { it.offerId == offerId })
    }

    fun keepOfficialOnly() = synchronized(lock) {
        saveOffers(offers().filter { officialStore(it.url) })
        savePending(pending().filter { officialStore(it.url) })
        val kept = logs().filter { officialStore(it.url.orEmpty()) }
        write("logs.json", JSONArray().apply {
            kept.forEach { e ->
                put(JSONObject().apply {
                    put("id", e.id)
                    put("offerId", e.offerId)
                    put("title", e.title)
                    put("store", e.store)
                    put("timestamp", e.timestamp)
                    put("outcome", e.outcome)
                    put("detail", e.detail ?: JSONObject.NULL)
                    put("url", e.url ?: JSONObject.NULL)
                })
            }
        }.toString())
    }

    private fun officialStore(url: String): Boolean {
        val host = try {
            java.net.URI(url).host?.lowercase().orEmpty()
        } catch (_: Exception) {
            return false
        }
        return when (host) {
            "store.epicgames.com" -> {
                val slug = url.substringAfter("/en-US/p/", "")
                slug.isNotBlank() && !slug.matches(Regex("[0-9a-f]{20,}.*"))
            }
            "store.steampowered.com" -> Regex("/app/\\d+").containsMatchIn(url)
            "www.gog.com" -> url.contains("/game/")
            "gaming.amazon.com", "luna.amazon.com" -> url.contains("/detail/") || url.contains("/claims/")
            else -> false
        }
    }

    private fun encodeOffers(offers: List<FreeOffer>): String = JSONArray().apply {
        offers.forEach { o ->
            put(JSONObject().apply {
                put("id", o.id)
                put("title", o.title)
                put("store", o.store)
                put("url", o.url)
                put("worthUsd", o.worthUsd ?: JSONObject.NULL)
                put("expiresAt", o.expiresAt ?: JSONObject.NULL)
                put("isMobile", o.isMobile)
                put("free", o.free)
                put("discountPercent", o.discountPercent ?: JSONObject.NULL)
                put("priceLabel", o.priceLabel ?: JSONObject.NULL)
                put("imageUrl", o.imageUrl ?: JSONObject.NULL)
                put("packageId", o.packageId ?: JSONObject.NULL)
                put("dlcFor", o.dlcFor ?: JSONObject.NULL)
                put("missingBaseGame", o.missingBaseGame)
            })
        }
    }.toString()

    private fun decodeOffers(text: String?): List<FreeOffer> {
        if (text.isNullOrBlank()) return emptyList()
        val arr = JSONArray(text)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            FreeOffer(
                id = o.optString("id"),
                title = o.optString("title"),
                store = o.optString("store"),
                url = o.optString("url"),
                worthUsd = if (o.isNull("worthUsd")) null else o.optDouble("worthUsd"),
                expiresAt = if (o.isNull("expiresAt")) null else o.optString("expiresAt"),
                isMobile = o.optBoolean("isMobile"),
                free = o.optBoolean("free", false),
                discountPercent = if (o.isNull("discountPercent")) null else o.optInt("discountPercent"),
                priceLabel = if (o.isNull("priceLabel")) null else o.optString("priceLabel"),
                imageUrl = if (o.isNull("imageUrl")) null else o.optString("imageUrl").ifBlank { null },
                dlcFor = if (o.isNull("dlcFor")) null else o.optString("dlcFor").ifBlank { null },
                missingBaseGame = o.optBoolean("missingBaseGame", false)
            )
        }
    }

    fun checkIntervalHours(): Long = synchronized(lock) {
        read("prefs.txt")?.toLongOrNull() ?: 6L
    }

    fun setCheckIntervalHours(hours: Long) = synchronized(lock) {
        write("prefs.txt", hours.coerceIn(1L, 24L).toString())
    }

    fun salesMinDiscountPercent(): Int = synchronized(lock) {
        read("sales_min_discount.txt")?.toIntOrNull() ?: 0
    }

    fun setSalesMinDiscountPercent(pct: Int) = synchronized(lock) {
        write("sales_min_discount.txt", pct.toString())
    }

    fun notifySalesMinDiscountPercent(): Int = synchronized(lock) {
        read("notify_sales_discount.txt")?.toIntOrNull() ?: 50
    }

    fun setNotifySalesMinDiscountPercent(pct: Int) = synchronized(lock) {
        write("notify_sales_discount.txt", pct.toString())
    }

    fun notifyFreeTapEnabled(): Boolean = synchronized(lock) {
        read("notify_free_tap.txt")?.toBooleanStrictOrNull() ?: true
    }

    fun setNotifyFreeTapEnabled(enabled: Boolean) = synchronized(lock) {
        write("notify_free_tap.txt", enabled.toString())
    }

    fun dailyNotifyEnabled(): Boolean = synchronized(lock) {
        read("daily_notify.txt")?.toBooleanStrictOrNull() ?: true
    }

    fun setDailyNotifyEnabled(enabled: Boolean) = synchronized(lock) {
        write("daily_notify.txt", enabled.toString())
    }

    fun notifyHour(): Int = synchronized(lock) {
        read("notify_hour.txt")?.toIntOrNull()?.coerceIn(0, 23) ?: 9
    }

    fun notifyMinute(): Int = synchronized(lock) {
        read("notify_minute.txt")?.toIntOrNull()?.coerceIn(0, 59) ?: 0
    }

    fun setNotifyTime(hour: Int, minute: Int) = synchronized(lock) {
        write("notify_hour.txt", hour.coerceIn(0, 23).toString())
        write("notify_minute.txt", minute.coerceIn(0, 59).toString())
    }

    fun addQuietClaims(count: Int) = synchronized(lock) {
        if (count <= 0) return
        val current = read("quiet_claims.txt")?.toIntOrNull() ?: 0
        write("quiet_claims.txt", (current + count).toString())
    }

    fun quietClaims(): Int = synchronized(lock) {
        read("quiet_claims.txt")?.toIntOrNull() ?: 0
    }

    fun takeQuietClaims(): Int = synchronized(lock) {
        val current = read("quiet_claims.txt")?.toIntOrNull() ?: 0
        write("quiet_claims.txt", "0")
        current
    }

    /** Claiming on Epic also confirms the person is over 18 and accepts each game's EULA. */
    fun epicAutoAcceptEnabled(): Boolean = synchronized(lock) {
        read("epic_auto_accept.txt")?.toBooleanStrictOrNull() ?: true
    }

    fun setEpicAutoAcceptEnabled(enabled: Boolean) = synchronized(lock) {
        write("epic_auto_accept.txt", enabled.toString())
    }

    /** Claiming a GOG giveaway also accepts marketing emails from GOG and its partners. */
    fun gogAutoAcceptEnabled(): Boolean = synchronized(lock) {
        read("gog_auto_accept.txt")?.toBooleanStrictOrNull() ?: true
    }

    fun setGogAutoAcceptEnabled(enabled: Boolean) = synchronized(lock) {
        write("gog_auto_accept.txt", enabled.toString())
    }

    fun filterPrimeLinkedEnabled(): Boolean = synchronized(lock) {
        read("filter_prime_linked.txt")?.toBooleanStrictOrNull() ?: false
    }

    fun setFilterPrimeLinkedEnabled(enabled: Boolean) = synchronized(lock) {
        write("filter_prime_linked.txt", enabled.toString())
    }

    fun noEpicPrimeLinked(): Boolean = synchronized(lock) {
        read("no_epic_prime.txt")?.toBooleanStrictOrNull() ?: false
    }

    fun setNoEpicPrimeLinked(enabled: Boolean) = synchronized(lock) {
        write("no_epic_prime.txt", enabled.toString())
    }

    fun noSteamPrimeLinked(): Boolean = synchronized(lock) {
        read("no_steam_prime.txt")?.toBooleanStrictOrNull() ?: false
    }

    fun setNoSteamPrimeLinked(enabled: Boolean) = synchronized(lock) {
        write("no_steam_prime.txt", enabled.toString())
    }

    fun noGogPrimeLinked(): Boolean = synchronized(lock) {
        read("no_gog_prime.txt")?.toBooleanStrictOrNull() ?: false
    }

    fun setNoGogPrimeLinked(enabled: Boolean) = synchronized(lock) {
        write("no_gog_prime.txt", enabled.toString())
    }

    fun enabledStores(): Set<String> = synchronized(lock) {
        val text = read("enabled_stores.txt")
        if (text == null) setOf("epic", "steam", "gog", "prime")
        else text.split(",").filter { it.isNotBlank() }.toSet()
    }

    fun setEnabledStores(stores: Set<String>) = synchronized(lock) {
        write("enabled_stores.txt", stores.joinToString(","))
    }

    fun noteSteamActivation(now: Long = System.currentTimeMillis()) = synchronized(lock) {
        val recent = steamActivations().filter { now - it < 90 * 60 * 1000L }.toMutableList()
        recent.add(now)
        write("steam-activations.txt", recent.joinToString(","))
    }

    fun steamActivationsInWindow(now: Long = System.currentTimeMillis()): Int =
        steamActivations().count { now - it < 90 * 60 * 1000L }

    private fun steamActivations(): List<Long> {
        val text = read("steam-activations.txt") ?: return emptyList()
        return text.split(",").mapNotNull { it.toLongOrNull() }
    }

    private fun writeKeys(keys: List<ExternalKey>) {
        write("keys.json", JSONArray().apply {
            keys.forEach { k ->
                put(JSONObject().apply {
                    put("id", k.id)
                    put("sourceStore", k.sourceStore)
                    put("targetStore", k.targetStore)
                    put("gameTitle", k.gameTitle)
                    put("redeemCode", k.redeemCode)
                    put("redeemUrl", k.redeemUrl)
                    put("status", k.status)
                })
            }
        }.toString())
    }

    private fun write(name: String, text: String) {
        File(dir, name).writeText(text)
    }

    private fun read(name: String): String? {
        val file = File(dir, name)
        return if (file.exists()) file.readText() else null
    }
}
