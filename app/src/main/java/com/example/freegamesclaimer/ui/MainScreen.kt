package com.example.freegamesclaimer.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.freegamesclaimer.AppGraph
import com.example.freegamesclaimer.data.ClaimLogEntry
import com.example.freegamesclaimer.data.ExternalKey
import com.example.freegamesclaimer.data.FreeOffer
import com.example.freegamesclaimer.notification.ClaimNotifier
import com.example.freegamesclaimer.worker.WorkScheduler
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

private data class StoreDef(val id: String, val name: String, val loginUrl: String)

private val STORES = listOf(
    StoreDef("epic", "Epic Games Store", "https://www.epicgames.com/id/login"),
    StoreDef("steam", "Steam", "https://store.steampowered.com/login/"),
    StoreDef("gog", "GOG", "https://auth.gog.com/auth"),
    StoreDef("prime", "Prime Gaming", "https://luna.amazon.com/")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("Connect a store, then claim. Sessions stay on this phone.") }
    var busy by remember { mutableStateOf(false) }
    var offers by remember { mutableStateOf(AppGraph.repo.offers()) }
    var logs by remember { mutableStateOf(AppGraph.repo.logs()) }
    var keys by remember { mutableStateOf(AppGraph.repo.keys()) }
    var connected by remember { mutableStateOf(STORES.associate { it.id to AppGraph.vault.hasSession(it.id) }) }
    var login by remember { mutableStateOf<StoreDef?>(null) }
    var interval by remember { mutableStateOf(AppGraph.repo.checkIntervalHours()) }

    val notifyPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun refresh() {
        offers = AppGraph.repo.offers()
        logs = AppGraph.repo.logs()
        keys = AppGraph.repo.keys()
        connected = STORES.associate { it.id to AppGraph.vault.hasSession(it.id) }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                listOf("Offers", "Stores", "Activity", "Keys").forEachIndexed { index, label ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = { tab = index },
                        icon = {},
                        label = { Text(label) }
                    )
                }
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            Text("Free Games Claimer", style = MaterialTheme.typography.headlineSmall)
            Text(status, style = MaterialTheme.typography.bodySmall)
            if (busy) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(8.dp))
            when (tab) {
                0 -> OffersTab(offers, busy, onDiscover = {
                    scope.launch {
                        busy = true
                        status = "Checking GamerPower and Epic…"
                        val found = AppGraph.engine.discoverOnly()
                        refresh()
                        status = "Found ${found.size} offers. Data via GamerPower.com"
                        busy = false
                    }
                }, onClaim = {
                    busy = true
                    status = "Claiming in the background"
                    WorkScheduler.runNow(context)
                    busy = false
                })
                1 -> StoresTab(
                    connected = connected,
                    interval = interval,
                    onInterval = { hours ->
                        interval = hours
                        AppGraph.repo.setCheckIntervalHours(hours)
                        WorkScheduler.schedule(context, hours)
                        status = "Background check every $hours h"
                    },
                    onLogin = { login = it },
                    onDisconnect = { store ->
                        AppGraph.vault.clear(store.id)
                        refresh()
                        status = "${store.name} session removed"
                    }
                )
                2 -> ActivityTab(logs)
                else -> KeysTab(keys, onAdd = { key ->
                    AppGraph.repo.addKey(key)
                    refresh()
                }, onCopy = { code ->
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("redeem code", code))
                    status = "Code copied"
                })
            }
        }
    }

    login?.let { store ->
        LoginWebViewDialog(
            storeName = store.name,
            loginUrl = store.loginUrl,
            onDismiss = { login = null },
            onSessionCaptured = { cookies ->
                AppGraph.vault.saveCookies(store.id, cookies)
                login = null
                refresh()
                status = "${store.name} session saved (${cookies.size} cookies)"
            }
        )
    }
}

@Composable
private fun OffersTab(
    offers: List<FreeOffer>,
    busy: Boolean,
    onDiscover: () -> Unit,
    onClaim: () -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onDiscover, enabled = !busy) { Text("Find games") }
        Button(onClick = onClaim, enabled = !busy) { Text("Claim now") }
    }
    Spacer(Modifier.height(8.dp))
    if (offers.isEmpty()) {
        Text("No offers cached yet. Find games pulls the current free list.")
        return
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        items(offers, key = { it.id + it.store }) { offer ->
            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(offer.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        listOfNotNull(
                            ClaimNotifier.storeLabel(offer.store),
                            offer.worthUsd?.let { "$" + "%.2f".format(it) },
                            offer.expiresAt?.take(16),
                            if (offer.isMobile) "Mobile" else null
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StoresTab(
    connected: Map<String, Boolean>,
    interval: Long,
    onInterval: (Long) -> Unit,
    onLogin: (StoreDef) -> Unit,
    onDisconnect: (StoreDef) -> Unit
) {
    Text("Background check", style = MaterialTheme.typography.titleMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(1L, 6L, 12L, 24L).forEach { hours ->
            FilterChip(
                selected = interval == hours,
                onClick = { onInterval(hours) },
                label = { Text("${hours}h") }
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    LazyColumn {
        items(STORES) { store ->
            val on = connected[store.id] == true
            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(store.name, style = MaterialTheme.typography.titleMedium)
                    Text(if (on) "Session saved" else "Not connected", style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onLogin(store) }) { Text(if (on) "Refresh" else "Sign in") }
                        if (on) {
                            OutlinedButton(onClick = { onDisconnect(store) }) { Text("Forget") }
                        }
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(8.dp))
            Text(
                "Automating claims can break a store's terms. Use a secondary account. Epic and Prime usually need a tap because of captchas.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun ActivityTab(logs: List<ClaimLogEntry>) {
    if (logs.isEmpty()) {
        Text("Claims, skips, and failures show up here.")
        return
    }
    val format = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    LazyColumn {
        items(logs, key = { it.id }) { entry ->
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Text(entry.title, style = MaterialTheme.typography.titleSmall)
                Text(
                    "${entry.outcome} · ${ClaimNotifier.storeLabel(entry.store)} · ${format.format(Date(entry.timestamp))}",
                    style = MaterialTheme.typography.bodySmall
                )
                if (!entry.detail.isNullOrBlank()) {
                    Text(entry.detail, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun KeysTab(
    keys: List<ExternalKey>,
    onAdd: (ExternalKey) -> Unit,
    onCopy: (String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    Text("Prime codes that cannot be redeemed automatically.", style = MaterialTheme.typography.bodySmall)
    OutlinedTextField(title, { title = it }, label = { Text("Game") }, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(code, { code = it }, label = { Text("Code") }, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(url, { url = it }, label = { Text("Redeem URL") }, modifier = Modifier.fillMaxWidth())
    Button(
        onClick = {
            if (title.isBlank() || code.isBlank()) return@Button
            onAdd(
                ExternalKey(
                    id = 0L,
                    sourceStore = "prime",
                    targetStore = "manual",
                    gameTitle = title.trim(),
                    redeemCode = code.trim(),
                    redeemUrl = url.trim()
                )
            )
            title = ""
            code = ""
            url = ""
        },
        modifier = Modifier.padding(vertical = 8.dp)
    ) { Text("Save key") }
    LazyColumn {
        items(keys, key = { it.id }) { key ->
            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(key.gameTitle, style = MaterialTheme.typography.titleSmall)
                    Text(key.redeemCode, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { onCopy(key.redeemCode) }) { Text("Copy code") }
                }
            }
        }
    }
}
