package com.example.freegamesclaimer.store

import com.example.freegamesclaimer.data.FreeOffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * GOG giveaway claiming is tied to a specific product/session flow.
 * The old generic /giveaway/claim GET could return HTTP 200 without claiming anything.
 * Until a supported, verifiable product-specific endpoint is available, use the
 * official product page in the browser and never record an HTTP response as ownership.
 */
class GogClaimer {
    suspend fun claim(offer: FreeOffer, cookies: Map<String, String>): Result<String> = withContext(Dispatchers.IO) {
        if (cookies.isEmpty()) Result.failure(IllegalStateException("GOG session missing"))
        else Result.failure(IllegalStateException("GOG requires browser confirmation for ${offer.title}"))
    }
}
