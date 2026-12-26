package com.example.freegamesclaimer.store

import com.example.freegamesclaimer.data.FreeOffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

class GogLoginRequiredException : IllegalStateException("GOG session expired; sign in to GOG again")

/**
 * Claims the GOG homepage giveaway the way GOG's own "Add to library" button does:
 * POST /giveaway/claim, then GET /giveaway/status. An HTTP success from any other page
 * proves nothing, so a claim only counts when GOG reports isClaimed = true.
 *
 * Pressing that button also accepts marketing emails from GOG and its partners, so callers
 * must check the user's setting first.
 */
class GogClaimer(private val http: StoreHttp = UrlConnectionHttp) {

    suspend fun claim(offer: FreeOffer, cookies: Map<String, String>): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (cookies.isEmpty()) throw GogLoginRequiredException()
            val cookie = cookies.toHeader()

            val home = http.send("GET", GOG_HOME)
            check(home.code in 200..299) { "GOG homepage returned HTTP ${home.code}" }
            val giveaway = parseGogGiveaway(home.body)
                ?: error("GOG has no homepage giveaway right now")
            check(giveaway.slug == gogSlug(offer.url)) {
                "GOG's current giveaway is ${giveaway.title}, not ${offer.title}"
            }

            if (isClaimed(cookie)) return@runCatching "${giveaway.title} was already claimed on GOG"

            val headers = mutableMapOf("Cookie" to cookie, "Content-Type" to "application/json")
            accessToken(cookie)?.let { headers["Authorization"] = "Bearer $it" }
            val claim = http.send("POST", "https://www.gog.com/giveaway/claim", headers, "{}")
            if (claim.code == 401 || claim.code == 403) throw GogLoginRequiredException()
            // 409 means "Already claimed"; the status check below decides either way.
            check(claim.code in 200..299 || claim.code == 409) { "GOG claim failed (HTTP ${claim.code})" }

            check(isClaimed(cookie)) { "GOG did not confirm the claim" }
            "GOG confirmed ${giveaway.title} was claimed"
        }
    }

    private fun isClaimed(cookie: String): Boolean {
        val status = http.send("GET", "https://www.gog.com/giveaway/status", mapOf("Cookie" to cookie))
        if (status.code == 401 || status.code == 403) throw GogLoginRequiredException()
        check(status.code in 200..299) { "GOG claim status returned HTTP ${status.code}" }
        return JSONObject(status.body).optBoolean("isClaimed", false)
    }

    /** GOG's page sends this short-lived token with the claim. It is used once and never stored. */
    private fun accessToken(cookie: String): String? = runCatching {
        val account = http.send("GET", "https://menu.gog.com/v1/account/basic", mapOf("Cookie" to cookie))
        JSONObject(account.body).optString("accessToken").ifBlank { null }
    }.getOrNull()
}
