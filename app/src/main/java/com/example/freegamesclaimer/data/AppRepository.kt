package com.example.freegamesclaimer.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * On-device catalog, claim history, and external key vault.
 * No account data leaves the phone.
 */
class AppRepository(context: Context) {
    private val dir = File(context.filesDir, "claimer").apply { mkdirs() }
    private val lock = Any()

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
                isMobile = o.optBoolean("isMobile")
            )
        }
    }

    fun addLog(entry: ClaimLogEntry) = synchronized(lock) {
        val current = logs().toMutableList()
        current.add(0, entry.copy(id = System.currentTimeMillis()))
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
                detail = if (o.isNull("detail")) null else o.optString("detail")
            )
        }
    }

    fun alreadyClaimed(offerId: String): Boolean =
        logs().any { it.offerId == offerId && it.outcome == "CLAIMED" }

    fun addKey(key: ExternalKey) = synchronized(lock) {
        val current = keys().toMutableList()
        current.add(0, key.copy(id = System.currentTimeMillis()))
        writeKeys(current)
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

    fun checkIntervalHours(): Long = synchronized(lock) {
        read("prefs.txt")?.toLongOrNull() ?: 6L
    }

    fun setCheckIntervalHours(hours: Long) = synchronized(lock) {
        write("prefs.txt", hours.coerceIn(1L, 24L).toString())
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
