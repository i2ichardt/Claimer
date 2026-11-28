package com.example.freegamesclaimer.store

import android.content.Context
import com.example.freegamesclaimer.data.AppRepository
import com.example.freegamesclaimer.data.ClaimLogEntry
import com.example.freegamesclaimer.data.DiscoveryServiceImpl
import com.example.freegamesclaimer.data.FreeOffer
import com.example.freegamesclaimer.data.PendingAction
import com.example.freegamesclaimer.notification.ClaimNotifier
import com.example.freegamesclaimer.vault.SecureVault

data class ClaimRunSummary(
    val discovered: Int,
    val claimed: Int,
    val escalated: Int,
    val skipped: Int,
    val firstAction: PendingAction? = null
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
        val offers = discovery.discoverOffers().filter { it.free && isOfficialStoreUrl(it.url) }
        repo.saveOffers(offers)
        repo.savePending(emptyList())
        val giveaways = offers.filter { it.store == "epic" && (it.worthUsd ?: 0.0) > 0.0 }
        val paid = repo.sales().filter { !it.free }
        repo.saveSales((giveaways + paid).distinctBy { it.url })
        return offers
    }

    suspend fun searchSales(steamDb: List<FreeOffer> = emptyList()): List<FreeOffer> {
        val sales = (discovery.searchSales() + steamDb).filter { !it.free }
        val freeFromSales = steamDb.filter { offer ->
            offer.free &&
                isOfficialStoreUrl(offer.url) &&
                verifySteamAppFree(offer.url.substringAfter("/app/", "").substringBefore("/"))
        }
        if (freeFromSales.isNotEmpty()) {
            repo.saveOffers((repo.offers() + freeFromSales).distinctBy { "${it.store}:${it.title.lowercase()}" })
        }
        val giveaways = repo.offers().filter { it.store == "epic" && it.free && (it.worthUsd ?: 0.0) > 0.0 }
        repo.saveSales((giveaways + sales).distinctBy { it.url })
        return sales
    }

    suspend fun run(context: Context): ClaimRunSummary {
        val offers = discoverOnly()
        var claimed = 0
        var escalated = 0
        var skipped = 0
        val escalations = mutableListOf<PendingAction>()

        for (raw in offers) {
            if (!isOfficialStoreUrl(raw.url)) {
                skipped++
                continue
            }
            val offer = raw
            if (repo.alreadyClaimed(offer.id, offer.title, offer.store, offer.url)) {
                skipped++
                continue
            }
            when (offer.store) {
                "gog" -> if (claimGog(offer)) claimed++ else {
                    escalated++
                    escalations.add(PendingAction("gog", offer.title, offer.url.ifBlank { "https://www.gog.com/giveaway/claim" }))
                }
                "steam" -> when (claimSteam(offer)) {
                    SteamResult.CLAIMED -> claimed++
                    SteamResult.SKIPPED -> skipped++
                    SteamResult.ESCALATE -> {
                        escalated++
                        escalations.add(PendingAction("steam", offer.title, offer.url))
                    }
                }
                "epic" -> {
                    escalated++
                    escalations.add(PendingAction("epic", offer.title, offer.url))
                }
                "prime" -> {
                    escalated++
                    log(offer, "NEEDS_BROWSER", "Open Prime Gaming and claim the key")
                    escalations.add(PendingAction("prime", offer.title, "https://luna.amazon.com/claims/home"))
                }
                else -> skipped++
            }
        }

        val pending = escalations.distinctBy { it.url }
        repo.savePending(pending)
        if (pending.isNotEmpty()) {
            ClaimNotifier.postNeedsYou(context, pending.size)
        }
        return ClaimRunSummary(offers.size, claimed, escalated, skipped, pending.firstOrNull())
    }

    private suspend fun claimGog(offer: FreeOffer): Boolean {
        val cookies = vault.loadCookies("gog")
        if (cookies.isEmpty()) {
            log(offer, "NEEDS_LOGIN", "Sign in to GOG, then open this page")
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
            val detail = when {
                cookies.isEmpty() -> "Sign in to Steam, then the free button is pressed for you"
                else -> "The free button is pressed unless a captcha appears"
            }
            val outcome = if (cookies.isEmpty()) "NEEDS_LOGIN" else "NEEDS_BROWSER"
            log(offer, outcome, detail)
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
                detail = detail,
                url = offer.url
            )
        )
    }
}
