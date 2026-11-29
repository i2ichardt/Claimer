package com.example.freegamesclaimer.store

import android.content.Context
import com.example.freegamesclaimer.data.AppRepository
import com.example.freegamesclaimer.data.ClaimLogEntry
import com.example.freegamesclaimer.data.DiscoveryServiceImpl
import com.example.freegamesclaimer.data.FreeOffer
import com.example.freegamesclaimer.data.PendingAction
import com.example.freegamesclaimer.notification.ClaimNotifier
import com.example.freegamesclaimer.vault.SecureVault
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ClaimRunSummary(
    val discovered: Int,
    val claimed: Int,
    val escalated: Int,
    val skipped: Int,
    val firstAction: PendingAction? = null
)

/**
 * Claims only offers from official store pages. Ambiguous or browser-only flows
 * remain pending and are never reported as claimed until ownership is confirmed.
 */
class ClaimEngine(
    private val repo: AppRepository,
    private val vault: SecureVault,
    private val discovery: DiscoveryServiceImpl = DiscoveryServiceImpl(),
    private val gog: GogClaimer = GogClaimer(),
    private val steam: SteamClaimer = SteamClaimer()
) {
    private val runMutex = Mutex()

    suspend fun discoverOnly(onProgress: (String) -> Unit = {}): List<FreeOffer> {
        val offers = discovery.discoverOffers(onProgress).filter { it.free && isOfficialStoreUrl(it.url) }
            .distinctBy { "${it.store}:${it.id}" }
        repo.saveOffers(offers)
        // A catalog refresh must not discard actions the user has not completed.
        val giveaways = offers.filter { it.store == "epic" && (it.worthUsd ?: 0.0) > 0.0 }
        val paid = repo.sales().filter { !it.free }
        repo.saveSales((giveaways + paid).distinctBy { it.url })
        return offers
    }

    suspend fun searchSales(steamDb: List<FreeOffer> = emptyList(), onProgress: (String) -> Unit = {}): List<FreeOffer> {
        val sales = (discovery.searchSales(onProgress) + steamDb).filter { !it.free }
        val freeFromSales = steamDb.filter { offer ->
            offer.free && isOfficialStoreUrl(offer.url) &&
                verifySteamAppFree(offer.url.substringAfter("/app/", "").substringBefore("/"))
        }
        if (freeFromSales.isNotEmpty()) {
            repo.saveOffers((repo.offers() + freeFromSales).distinctBy { "${it.store}:${it.id}" })
        }
        val giveaways = repo.offers().filter { it.store == "epic" && it.free && (it.worthUsd ?: 0.0) > 0.0 }
        repo.saveSales((giveaways + sales).distinctBy { it.url })
        return sales
    }

    suspend fun run(context: Context, onProgress: (String) -> Unit = {}): ClaimRunSummary = runMutex.withLock {
        val offers = discoverOnly(onProgress)
        var claimed = 0
        var escalated = 0
        var skipped = 0
        val escalations = mutableListOf<PendingAction>()

        for (offer in offers) {
            if (!isOfficialStoreUrl(offer.url) || repo.alreadyClaimed(offer.id, offer.title, offer.store, offer.url)) {
                skipped++
                continue
            }
            val hasAccount = when (offer.store) {
                "steam" -> true
                else -> vault.hasSession(offer.store)
            }
            if (!hasAccount) {
                skipped++
                continue
            }
            when (offer.store) {
                "gog" -> {
                    if (claimGog(offer)) claimed++ else {
                        escalated++
                        escalations.add(PendingAction("gog", offer.title, offer.url, offer.id))
                    }
                }
                "steam" -> when (claimSteam(offer)) {
                    SteamResult.CLAIMED -> claimed++
                    SteamResult.SKIPPED -> skipped++
                    SteamResult.ESCALATE -> {
                        escalated++
                        escalations.add(PendingAction("steam", offer.title, offer.url, offer.id))
                    }
                }
                "epic" -> {
                    escalated++
                    log(offer, "NEEDS_BROWSER", "Complete the free checkout in the official Epic Games Store page")
                    escalations.add(PendingAction("epic", offer.title, offer.url, offer.id))
                }
                "prime" -> {
                    escalated++
                    log(offer, "NEEDS_BROWSER", "Complete the Prime Gaming claim for this specific offer")
                    val target = offer.url.ifBlank { "https://gaming.amazon.com/" }
                    escalations.add(PendingAction("prime", offer.title, target, offer.id))
                }
                else -> skipped++
            }
        }

        val pending = escalations.distinctBy { "${it.store}:${it.offerId.ifBlank { it.url }}" }
        repo.savePending(pending)
        if (pending.isNotEmpty() && repo.notifyFreeTapEnabled()) ClaimNotifier.postNeedsYou(context, pending.size)
        ClaimRunSummary(offers.size, claimed, escalated, skipped, pending.firstOrNull())
    }

    private suspend fun claimGog(offer: FreeOffer): Boolean {
        val cookies = vault.loadCookies("gog", "www.gog.com")
        val result = gog.claim(offer, cookies)
        if (result.isSuccess) {
            log(offer, "CLAIMED", result.getOrNull())
            return true
        }
        val outcome = if (cookies.isEmpty()) "NEEDS_LOGIN" else "NEEDS_BROWSER"
        log(offer, outcome, result.exceptionOrNull()?.message)
        return false
    }

    private enum class SteamResult { CLAIMED, SKIPPED, ESCALATE }

    private suspend fun claimSteam(offer: FreeOffer): SteamResult {
        val subId = offer.packageId ?: steamSubId(offer.url)
        val cookies = vault.loadCookies("steam", "store.steampowered.com")
        if (subId == null || cookies.isEmpty()) {
            val detail = when {
                cookies.isEmpty() -> "Sign in to Steam, then complete the claim in the browser"
                else -> "Steam package ID could not be resolved safely; complete the claim in the browser"
            }
            log(offer, if (cookies.isEmpty()) "NEEDS_LOGIN" else "NEEDS_BROWSER", detail)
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
            val error = result.exceptionOrNull()
            if (error is SteamRateLimitedException) {
                log(offer, "RATE_LIMITED", error.message)
                SteamResult.SKIPPED
            } else {
                log(offer, "NEEDS_BROWSER", error?.message)
                SteamResult.ESCALATE
            }
        }
    }

    private fun log(offer: FreeOffer, outcome: String, detail: String?) {
        repo.addLog(ClaimLogEntry(
            id = 0L, offerId = offer.id, title = offer.title, store = offer.store,
            timestamp = System.currentTimeMillis(), outcome = outcome, detail = detail, url = offer.url
        ))
    }
}
