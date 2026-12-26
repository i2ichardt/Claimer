package com.example.freegamesclaimer.store

import com.example.freegamesclaimer.data.FreeOffer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GogClaimerTest {
    // Trimmed from GOG's homepage on 2026-12-26.
    private val home = """
        <div _ngcontent-x="" id="giveaway" data-sid="5fc1" selenium-id="giveawaySection"><div class="giveaway">
        <a _ngcontent-x="" class="giveaway__overlay-link" href="https://www.gog.com/en/game/memoria" selenium-id="giveawayOverlayLink"></a>
        <img loading="lazy" alt="Memoria giveaway"></div></div>
        <script>{"body":{"properties":{"endDate":"2026-12-28T16:00:59.000+02:00","product":{"id":"1207659803","title":"Memoria","slug":"memoria"}}}}</script>
    """.trimIndent()
    private val memoria = FreeOffer("gog-giveaway-memoria", "Memoria", "gog", "https://www.gog.com/en/game/memoria", free = true)
    private val session = mapOf("gog-al" to "x")

    private class FakeGog(
        val home: String,
        var claimed: Boolean = false,
        val signedIn: Boolean = true,
        val claimCode: Int = 201,
        val grants: Boolean = true
    ) : StoreHttp {
        val calls = mutableListOf<String>()
        override fun send(method: String, url: String, headers: Map<String, String>, body: String?): StoreResponse {
            calls += "$method $url"
            return when {
                url == GOG_HOME -> StoreResponse(200, home)
                url.endsWith("/account/basic") -> StoreResponse(200, """{"accessToken":"t"}""")
                !signedIn -> StoreResponse(401, """{"message":"Unauthorized"}""")
                url.endsWith("/giveaway/status") -> StoreResponse(200, """{"isClaimed":$claimed}""")
                url.endsWith("/giveaway/claim") && method == "POST" -> {
                    if (grants) claimed = true
                    StoreResponse(claimCode, "{}")
                }
                else -> StoreResponse(404, "")
            }
        }
        val posted get() = calls.any { it.startsWith("POST") }
    }

    private fun claim(gog: FakeGog, offer: FreeOffer = memoria, cookies: Map<String, String> = session) =
        runBlocking { GogClaimer(gog).claim(offer, cookies) }

    @Test fun readsBannerGiveaway() {
        assertEquals(GogGiveaway("memoria", "Memoria", "1207659803", "2026-12-28T16:00:59.000+02:00"), parseGogGiveaway(home))
        assertNull(parseGogGiveaway("<html>no banner</html>"))
    }

    @Test fun claimsWhenStatusConfirms() = assertTrue(claim(FakeGog(home)).isSuccess)

    @Test fun alreadyClaimedDoesNotClaimAgain() {
        val gog = FakeGog(home, claimed = true)
        assertTrue(claim(gog).isSuccess)
        assertFalse(gog.posted)
    }

    @Test fun successCodeWithoutConfirmationIsNotAClaim() = assertTrue(claim(FakeGog(home, grants = false)).isFailure)

    @Test fun expiredSessionAsksForLogin() {
        assertTrue(claim(FakeGog(home, signedIn = false)).exceptionOrNull() is GogLoginRequiredException)
        assertTrue(claim(FakeGog(home), cookies = emptyMap()).exceptionOrNull() is GogLoginRequiredException)
    }

    @Test fun neverClaimsADifferentGame() {
        val gog = FakeGog(home)
        assertTrue(claim(gog, memoria.copy(url = "https://www.gog.com/en/game/dead_age_2")).isFailure)
        assertFalse(gog.posted)
    }
}
