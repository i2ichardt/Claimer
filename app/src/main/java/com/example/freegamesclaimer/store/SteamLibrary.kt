package com.example.freegamesclaimer.store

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

    fun check(appId: String): SteamEligibility {
        if (appId in ownedApps) return SteamEligibility.AlreadyOwned
        val base = baseGameOf(appId) ?: return SteamEligibility.Claimable
        return when {
            ownedApps.isEmpty() -> SteamEligibility.SignedOut
            base.first in ownedApps -> SteamEligibility.Claimable
            else -> SteamEligibility.NeedsBaseGame(base.second)
        }
    }

    /** App id and name of the game a DLC belongs to, or null when the app is not DLC. */
    private fun baseGameOf(appId: String): Pair<String, String>? = runCatching {
        val body = http.send("GET", "https://store.steampowered.com/api/appdetails?appids=$appId&filters=basic&cc=us&l=en").body
        val data = JSONObject(body).getJSONObject(appId).getJSONObject("data")
        if (data.optString("type") != "dlc") return null
        val game = data.optJSONObject("fullgame")
        val name = game?.optString("name").orEmpty().ifBlank { "its base game" }
        game?.optString("appid").orEmpty() to name
    }.getOrNull()
}
