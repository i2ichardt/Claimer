package com.example.freegamesclaimer.data

import kotlinx.serialization.Serializable

@Serializable
data class FreeOffer(
    val id: String,
    val title: String,
    val store: String,
    val url: String,
    val worthUsd: Double? = null,
    val expiresAt: String? = null,
    val isMobile: Boolean = false
)

interface DiscoveryService {
    suspend fun discoverOffers(): List<FreeOffer>
}