package com.example.freegamesclaimer.data

data class FreeOffer(
    val id: String,
    val title: String,
    val store: String,
    val url: String,
    val worthUsd: Double? = null,
    val expiresAt: String? = null,
    val isMobile: Boolean = false,
    val free: Boolean = false,
    val discountPercent: Int? = null,
    val priceLabel: String? = null,
    val imageUrl: String? = null,
    val packageId: String? = null
)

data class ClaimLogEntry(
    val id: Long,
    val offerId: String,
    val title: String,
    val store: String,
    val timestamp: Long,
    val outcome: String,
    val detail: String? = null,
    val url: String? = null
)

data class PendingAction(
    val store: String,
    val title: String,
    val url: String,
    val offerId: String = ""
)

data class ExternalKey(
    val id: Long,
    val sourceStore: String,
    val targetStore: String,
    val gameTitle: String,
    val redeemCode: String,
    val redeemUrl: String,
    val status: String = "PENDING"
)

interface DiscoveryService {
    suspend fun discoverOffers(): List<FreeOffer>
}
