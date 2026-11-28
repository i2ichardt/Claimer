package com.example.freegamesclaimer.store

import android.content.Context
import com.example.freegamesclaimer.data.AppRepository
import com.example.freegamesclaimer.data.ClaimLogEntry
import com.example.freegamesclaimer.data.DiscoveryServiceImpl
import com.example.freegamesclaimer.data.FreeOffer
import com.example.freegamesclaimer.notification.ClaimNotifier
import com.example.freegamesclaimer.vault.SecureVault

data class ClaimRunSummary(
    val discovered: Int,
    val claimed: Int,
    val escalated: Int,
    val skipped: Int
)

/**
 * Tier 1 tries a silent HTTP claim. Anything that needs a human
 * (captcha, missing package id, expired session) becomes a Tier 2 notification.
 */
class ClaimEngine(
    private val repo: AppRepository,
    private val vault: SecureVault,
    private val discovery: DiscoveryServiceImpl = DiscoveryServiceImpl(),
    private val gog: GogClaimer = GogClaimer(),
    private val steam: SteamClaimer = SteamClaimer()
) {
    suspend fun discoverOnly(): List<FreeOffer> {
        val offers = discovery.discoverOffers()
        repo.saveOffers(offers)
        return offers
    }

    suspend fun run(context: Context): ClaimRunSummary {
        val offers = discoverOnly()
        var claimed = 0
        var escalated = 0
        var skipped = 0
        val escalations = linkedMapOf<String, String>()

        for (offer in offers) {
            if (offer.store == "other" || offer.url.isBlank()) {
                skipped++
                continue
            }
            if (repo.alreadyClaimed(offer.id)) {
                skipped++
                continue
            }
            when (offer.store) {
                "gog" -> if (claimGog(offer)) claimed++ else {
                    escalated++
                    escalations.putIfAbsent("gog", offer.url.ifBlank { "https://www.gog.com/giveaway/claim" })
                }
                "steam" -> when (claimSteam(offer)) {
                    SteamResult.CLAIMED -> claimed++
                    SteamResult.SKIPPED -> skipped++
                    SteamResult.ESCALATE -> {
                        escalated++
                        escalations.putIfAbsent("steam", offer.url)
                    }
                }
                "epic" -> {
                    escalated++
                    log(offer, "NEEDS_BROWSER", "Epic checkout usually needs a captcha on this device")
                    escalations.putIfAbsent("epic", offer.url.ifBlank { "https://store.epicgames.com/free-games" })
                }
                "prime" -> {
                    escalated++
                    log(offer, "NEEDS_BROWSER", "Prime keys are claimed on the Luna claims page")
                    escalations.putIfAbsent("prime", "https://luna.amazon.com/claims/home")
                }
                else -> skipped++
            }
        }

        escalations.forEach { (store, url) ->
            ClaimNotifier.postEscalation(context, store, url)
        }
        return ClaimRunSummary(offers.size, claimed, escalated, skipped)
    }

    private suspend fun claimGog(offer: FreeOffer): Boolean {
        val cookies = vault.loadCookies("gog")
        if (cookies.isEmpty()) {
            log(offer, "NEEDS_LOGIN", "Connect GOG first")
            return false
        }
        val result = gog.claim(cookies)
        return if (result.isSuccess) {
            log(offer, "CLAIMED", result.getOrNull())
            true
        } else {
            log(offer, "FAILED", result.exceptionOrNull()?.message)
            false
        }
    }

    private enum class SteamResult { CLAIMED, SKIPPED, ESCALATE }

    private suspend fun claimSteam(offer: FreeOffer): SteamResult {
        val subId = steamSubId(offer.url)
        val cookies = vault.loadCookies("steam")
        if (subId == null || cookies.isEmpty()) {
            log(offer, "NEEDS_BROWSER", if (subId == null) "No Steam package id in the offer URL" else "Connect Steam first")
            return SteamResult.ESCALATE
        }
        if (repo.steamActivationsInWindow() >= 25) {
            log(offer, "RATE_LIMITED", "Paused under the 25 activations / 90 minutes cap")
            return SteamResult.SKIPPED
        }
        val result = steam.claim(cookies, subId)
        return if (result.isSuccess) {
            repo.noteSteamActivation()
            log(offer, "CLAIMED", result.getOrNull())
            SteamResult.CLAIMED
        } else {
            log(offer, "FAILED", result.exceptionOrNull()?.message)
            SteamResult.ESCALATE
        }
    }

    private fun log(offer: FreeOffer, outcome: String, detail: String?) {
        repo.addLog(
            ClaimLogEntry(
                id = 0L,
                offerId = offer.id,
                title = offer.title,
                store = offer.store,
                timestamp = System.currentTimeMillis(),
                outcome = outcome,
                detail = detail
            )
        )
    }
}
