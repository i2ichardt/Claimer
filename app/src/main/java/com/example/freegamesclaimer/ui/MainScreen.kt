package com.example.freegamesclaimer.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.freegamesclaimer.data.DiscoveryServiceImpl
import com.example.freegamesclaimer.data.FreeOffer
import com.example.freegamesclaimer.store.Store
import kotlinx.coroutines.launch

@Composable
fun MainScreen() {
    val stores = listOf(
        Store("Epic Games Store", "https://www.epicgames.com/id/login"),
        Store("Steam", "https://store.steampowered.com/login/"),
        Store("GOG", "https://www.gog.com/auth"),
        Store("Amazon Prime Gaming", "https://luna.amazon.com/")
    )
    var selectedStore by remember { mutableStateOf<Store?>(null) }
    var status by remember { mutableStateOf("Ready. Connect stores, then enable background claiming.") }
    var offers by remember { mutableStateOf<List<FreeOffer>>(emptyList()) }
    val scope = rememberCoroutineScope()
    val discovery = remember { DiscoveryServiceImpl() }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Free Games Claimer", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(4.dp))
        Text(status, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                scope.launch {
                    status = "Discovering offers..."
                    offers = discovery.discoverOffers()
                    status = "Found ${offers.size} offers. Attribution: GamerPower.com"
                }
            }) { Text("Discover Now") }
            Button(onClick = { status = "Manual claim triggered (Phase 1 scaffold)." }) {
                Text("Claim Now")
            }
        }

        Spacer(Modifier.height(12.dp))
        Text("Stores", style = MaterialTheme.typography.titleMedium)
        LazyColumn(modifier = Modifier.weight(0.4f)) {
            items(stores) { store ->
                Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(store.name, style = MaterialTheme.typography.titleSmall)
                            Text("Tap Login to capture session cookies", style = MaterialTheme.typography.bodySmall)
                        }
                        Button(onClick = { selectedStore = store }) { Text("Login") }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Text("Discovered Offers (${offers.size})", style = MaterialTheme.typography.titleMedium)
        LazyColumn(modifier = Modifier.weight(0.6f)) {
            items(offers) { offer ->
                ListItem(
                    headlineContent = { Text(offer.title) },
                    supportingContent = { Text("${offer.store} • ${offer.worthUsd?.let { "$$it" } ?: ""}") },
                    trailingContent = { Text(offer.expiresAt?.take(10) ?: "") }
                )
            }
        }
    }

    selectedStore?.let { store ->
        LoginWebViewDialog(
            store = store,
            onDismiss = { selectedStore = null },
            onSessionCaptured = { cookies ->
                status = "Session captured for ${store.name} (${cookies.size} cookies)"
                selectedStore = null
            }
        )
    }
}