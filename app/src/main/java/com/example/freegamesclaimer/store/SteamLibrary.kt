package com.example.freegamesclaimer.store

import com.example.freegamesclaimer.data.FreeOffer
import org.json.JSONObject

sealed interface SteamEligibility {
    data object Claimable : SteamEligibility
    data object AlreadyOwned : SteamEligibility
    data class NeedsBaseGame(val baseGame: String) : SteamEligibility
    /** Steam lists no owned games, which is what it answers once the session has expired. */
    data object SignedOut : SteamEligibility
}

/**
 * Steam refuses free DLC when the account does not own its base game, so check before claiming.
 * Make one per claim run: the owned list is fetched once and then reused.
 */
class SteamLibrary(private val cookies: Map<String, String>, private val http: StoreHttp = UrlConnectionHttp) {
    private val ownedApps: Set<String> by lazy {
        runCatching {
            // The timestamp avoids a cached list from before the last claim.
            val url = "https://store.steampowered.com/dynamicstore/userdata/?t=${System.currentTimeMillis()}"
            val apps = JSONObject(http.send("GET", url, mapOf("Cookie" to cookies.toHeader())).body).getJSONArray("rgOwnedApps")
            (0 until apps.length()).map { apps.get(it).toString() }.toSet()
        }.getOrDefault(emptySet())
    }

    private val baseGames = mutableMapOf<String, BaseGame?>()

    fun check(appId: String): SteamEligibility {
        if (appId in ownedApps) return SteamEligibility.AlreadyOwned
        val base = baseGameOf(appId) ?: return SteamEligibility.Claimable
        return when {
            ownedApps.isEmpty() -> SteamEligibility.SignedOut
            base.appId in ownedApps -> SteamEligibility.Claimable
            else -> SteamEligibility.NeedsBaseGame(base.name)
        }
    }

    /** Adds what the Offers list shows for DLC. Other offers come back unchanged. */
    fun describe(offer: FreeOffer): FreeOffer {
        val appId = steamAppId(offer.url) ?: return offer
        val base = baseGameOf(appId) ?: return offer
        return offer.copy(dlcFor = base.name, missingBaseGame = check(appId) is SteamEligibility.NeedsBaseGame)
    }

    private data class BaseGame(val appId: String, val name: String)

    /** The game a DLC belongs to, or null when the app is not DLC. */
    private fun baseGameOf(appId: String): BaseGame? {
        // containsKey, because "not DLC" is remembered as null.
        if (!baseGames.containsKey(appId)) baseGames[appId] = lookUpBaseGame(appId)
        return baseGames[appId]
    }

    private fun lookUpBaseGame(appId: String): BaseGame? = runCatching {
        val body = http.send("GET", "https://store.steampowered.com/api/appdetails?appids=$appId&filters=basic&cc=us&l=en").body
        val data = JSONObject(body).getJSONObject(appId).getJSONObject("data")
        if (data.optString("type") != "dlc") return null
        val game = data.optJSONObject("fullgame")
        BaseGame(game?.optString("appid").orEmpty(), game?.optString("name").orEmpty().ifBlank { "its base game" })
    }.getOrNull()
}

fun steamAppId(url: String): String? = Regex("/app/(\\d+)").find(url)?.groupValues?.get(1)
