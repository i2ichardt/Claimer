package com.example.freegamesclaimer.store

import android.content.Context
import com.example.freegamesclaimer.data.AppRepository
import com.example.freegamesclaimer.data.ClaimLogEntry
import com.example.freegamesclaimer.data.DiscoveryServiceImpl
import com.example.freegamesclaimer.data.FreeOffer
import com.example.freegamesclaimer.data.PendingAction
import com.example.freegamesclaimer.notification.ClaimNotifier
import com.example.freegamesclaimer.vault.SecureVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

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
    private val steam: SteamClaimer = SteamClaimer(),
    private val epic: BackgroundEpicClaimer = BackgroundEpicClaimer()
) {
    private val runMutex = Mutex()

    suspend fun discoverOnly(
        library: SteamLibrary = SteamLibrary(steamCookies()),
        onProgress: (String) -> Unit = {}
    ): List<FreeOffer> {
        val offers = discovery.discoverOffers(onProgress).filter { it.free && isOfficialStoreUrl(it.url) }
            .distinctBy { "${it.store}:${it.id}" }
            .let { found -> withContext(Dispatchers.IO) { found.map { if (it.store == "steam") library.describe(it) else it } } }
        repo.saveOffers(offers)
        // A catalog refresh must not discard actions the user has not completed.
        val giveaways = offers.filter { it.store == "epic" && it.free }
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
        val giveaways = repo.offers().filter { it.store == "epic" && it.free }
        repo.saveSales((giveaways + sales).distinctBy { it.url })
        return sales
    }

    suspend fun run(context: Context, notify: Boolean = true, onProgress: (String) -> Unit = {}): ClaimRunSummary = runMutex.withLock {
        val steamLibrary = SteamLibrary(steamCookies())
        val offers = discoverOnly(steamLibrary, onProgress)
        // Android stops background work after 10 minutes and one Epic claim can take three.
        val epicDeadline = System.currentTimeMillis() + 5 * 60_000L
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
                log(offer, "NEEDS_LOGIN", "Sign in on the Logins tab to claim this")
                escalated++
                escalations.add(PendingAction(offer.store, offer.title, offer.url, offer.id))
                continue
            }
            when (offer.store) {
                "gog" -> {
                    if (claimGog(offer)) claimed++ else {
                        escalated++
                        escalations.add(PendingAction("gog", offer.title, offer.url, offer.id))
                    }
                }
                "steam" -> when (claimSteam(offer, steamLibrary)) {
                    SteamResult.CLAIMED -> claimed++
                    SteamResult.SKIPPED -> skipped++
                    SteamResult.ESCALATE -> {
                        escalated++
                        escalations.add(PendingAction("steam", offer.title, offer.url, offer.id))
                    }
                }
                "epic" -> {
                    onProgress("Claiming ${offer.title} on Epic...")
                    if (claimEpic(context, offer, epicDeadline)) claimed++ else {
                        escalated++
                        escalations.add(PendingAction("epic", offer.title, offer.url, offer.id))
                    }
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
        if (notify && pending.isNotEmpty() && repo.notifyFreeTapEnabled()) ClaimNotifier.postNeedsYou(context, pending.size)
        ClaimRunSummary(offers.size, claimed, escalated, skipped, pending.firstOrNull())
    }

    private suspend fun claimEpic(context: Context, offer: FreeOffer, deadline: Long): Boolean {
        if (!repo.epicAutoAcceptEnabled()) {
            log(offer, "NEEDS_BROWSER", "Auto-accepting Epic's terms is off; claim this one yourself")
            return false
        }
        if (System.currentTimeMillis() > deadline) {
            log(offer, "NEEDS_BROWSER", "Ran out of time in this check; the next one tries again")
            return false
        }
        val step = runCatching { epic.claim(context, offer.url) }.getOrElse {
            if (it is kotlinx.coroutines.CancellationException) throw it
            ClaimStep("WAITING", it.message ?: "browser failed")
        }
        val (outcome, detail) = when (step.state) {
            "OWNED" -> "CLAIMED" to "Epic shows the game in your library"
            "LOGIN" -> "NEEDS_LOGIN" to "Sign in to Epic again"
            "CAPTCHA" -> "NEEDS_BROWSER" to "Epic asked for a captcha"
            "PAID" -> "NEEDS_BROWSER" to "Stopped: ${step.detail}"
            else -> "NEEDS_BROWSER" to "Epic claim did not finish (${step.detail})"
        }
        log(offer, outcome, detail)
        return outcome == "CLAIMED"
    }

    /** The WebView keeps refreshing its cookies, so prefer them over the copy saved at sign-in. */
    private fun sessionCookies(storeId: String, url: String): Map<String, String> {
        val live = runCatching { android.webkit.CookieManager.getInstance().getCookie(url) }.getOrNull().orEmpty()
            .split(';').map { it.trim() }.filter { it.contains('=') }
            .associate { it.substringBefore('=') to it.substringAfter('=') }
        return vault.loadCookies(storeId, hostOf(url)) + live
    }

    private suspend fun claimGog(offer: FreeOffer): Boolean {
        if (!repo.gogAutoAcceptEnabled()) {
            log(offer, "NEEDS_BROWSER", "Auto-accepting GOG's marketing emails is off; claim this one yourself")
            return false
        }
        val result = gog.claim(offer, sessionCookies("gog", GOG_HOME))
        if (result.isSuccess) {
            log(offer, "CLAIMED", result.getOrNull())
            return true
        }
        val error = result.exceptionOrNull()
        log(offer, if (error is GogLoginRequiredException) "NEEDS_LOGIN" else "NEEDS_BROWSER", error?.message)
        return false
    }

    private fun steamCookies() = sessionCookies("steam", "https://store.steampowered.com/")

    private enum class SteamResult { CLAIMED, SKIPPED, ESCALATE }

    private suspend fun claimSteam(offer: FreeOffer, library: SteamLibrary): SteamResult {
        val subId = offer.packageId ?: steamSubId(offer.url)
        val cookies = steamCookies()
        val appId = steamAppId(offer.url)
        if (appId != null && cookies.isNotEmpty()) {
            when (val eligibility = withContext(Dispatchers.IO) { library.check(appId) }) {
                SteamEligibility.Claimable -> Unit
                SteamEligibility.AlreadyOwned -> {
                    log(offer, "CLAIMED", "Already in your Steam library")
                    return SteamResult.SKIPPED
                }
                is SteamEligibility.NeedsBaseGame -> {
                    // Not marked ineligible: it becomes claimable if the person gets the base game.
                    log(offer, "NEEDS_BASE_GAME", "Skipped: Steam only gives this DLC to owners of ${eligibility.baseGame}")
                    return SteamResult.SKIPPED
                }
                SteamEligibility.SignedOut -> {
                    log(offer, "NEEDS_LOGIN", "Sign in to Steam again, so the app can check whether you own this DLC's base game")
                    return SteamResult.ESCALATE
                }
            }
        }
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
