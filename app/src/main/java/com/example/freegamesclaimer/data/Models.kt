package com.example.freegamesclaimer.data

data class FreeOffer(
    val id: String,
    val title: String,
    val store: String,
    val url: String,
    val worthUsd: Double? = null,
    val expiresAt: String? = null,
    val isMobile: Boolean = false
)

data class ClaimLogEntry(
    val id: Long,
    val offerId: String,
    val title: String,
    val store: String,
    val timestamp: Long,
    val outcome: String,
    val detail: String? = null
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

data class StoreLink(
    val id: String,
    val name: String,
    val loginUrl: String,
    val connected: Boolean
)

interface DiscoveryService {
    suspend fun discoverOffers(): List<FreeOffer>
}
