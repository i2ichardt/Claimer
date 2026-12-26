package com.example.freegamesclaimer.store

import com.example.freegamesclaimer.data.FreeOffer
import org.junit.Assert.assertEquals
import org.junit.Test

class SteamLibraryTest {
    // Shapes taken from Steam's live answers on 2026-12-26.
    private fun steam(vararg owned: Int) = StoreHttp { _, url, _, _ ->
        StoreResponse(200, when {
            "userdata" in url -> """{"rgOwnedPackages":[],"rgOwnedApps":[${owned.joinToString(",")}]}"""
            "appids=378648" in url -> """{"378648":{"success":true,"data":{"type":"dlc","name":"Blood and Wine","fullgame":{"appid":"292030","name":"The Witcher 3"}}}}"""
            "appids=292030" in url -> """{"292030":{"success":true,"data":{"type":"game","name":"The Witcher 3"}}}"""
            else -> """{"1":{"success":false}}"""
        })
    }
    private fun check(appId: String, vararg owned: Int) = SteamLibrary(mapOf("sessionid" to "x"), steam(*owned)).check(appId)

    @Test fun skipsDlcWithoutBaseGame() =
        assertEquals(SteamEligibility.NeedsBaseGame("The Witcher 3"), check("378648", 10))

    @Test fun claimsDlcWithBaseGame() = assertEquals(SteamEligibility.Claimable, check("378648", 10, 292030))

    @Test fun claimsNormalGames() {
        assertEquals(SteamEligibility.Claimable, check("292030", 10))
        assertEquals(SteamEligibility.Claimable, check("292030"))
    }

    @Test fun doesNotClaimOwnedAppsAgain() = assertEquals(SteamEligibility.AlreadyOwned, check("378648", 378648))

    @Test fun expiredSessionAsksForLoginOnDlc() = assertEquals(SteamEligibility.SignedOut, check("378648"))

    @Test fun unknownAppsKeepTheOldBehaviour() = assertEquals(SteamEligibility.Claimable, check("999", 10))

    private fun describe(appId: String, vararg owned: Int) = SteamLibrary(mapOf("sessionid" to "x"), steam(*owned))
        .describe(FreeOffer("steam-$appId", "Offer", "steam", "https://store.steampowered.com/app/$appId/", free = true))
        .let { it.dlcFor to it.missingBaseGame }

    @Test fun offersListShowsDlcAndEligibility() {
        assertEquals("The Witcher 3" to true, describe("378648", 10))
        assertEquals("The Witcher 3" to false, describe("378648", 292030))
        assertEquals("The Witcher 3" to false, describe("378648"))
        assertEquals(null to false, describe("292030", 10))
    }
}
