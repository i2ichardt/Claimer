package com.example.freegamesclaimer.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import androidx.core.content.ContextCompat
import com.example.freegamesclaimer.AppGraph
import com.example.freegamesclaimer.data.ClaimLogEntry
import com.example.freegamesclaimer.data.ExternalKey
import com.example.freegamesclaimer.data.FreeOffer
import com.example.freegamesclaimer.data.PendingAction
import com.example.freegamesclaimer.data.SteamDbScraper
import com.example.freegamesclaimer.notification.ClaimNotifier
import com.example.freegamesclaimer.worker.WorkScheduler
import com.example.freegamesclaimer.BuildConfig
import com.example.freegamesclaimer.update.AppUpdater
import com.example.freegamesclaimer.update.ClaimReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

private data class StoreDef(val id: String, val name: String, val loginUrl: String)

private val STORES = listOf(
    StoreDef("epic", "Epic Games Store", "https://www.epicgames.com/id/login"),
    StoreDef("steam", "Steam", "https://store.steampowered.com/login/"),
    StoreDef("gog", "GOG", "https://www.gog.com/en"),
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
    var offers by remember { mutableStateOf(AppGraph.repo.offers().filter { it.free }) }
    var sales by remember { mutableStateOf(AppGraph.repo.sales()) }
    var pending by remember { mutableStateOf(AppGraph.repo.pending()) }
    var logs by remember { mutableStateOf(AppGraph.repo.logs()) }
    var keys by remember { mutableStateOf(AppGraph.repo.keys()) }
    var connected by remember { mutableStateOf(STORES.associate { it.id to AppGraph.vault.hasSession(it.id) }) }
    var login by remember { mutableStateOf<StoreDef?>(null) }
    var interval by remember { mutableStateOf(AppGraph.repo.checkIntervalHours()) }

    val notifyPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    fun refresh() {
        offers = AppGraph.repo.offers().filter { it.free }
        sales = AppGraph.repo.sales()
        pending = AppGraph.repo.pending()
        logs = AppGraph.repo.logs()
        keys = AppGraph.repo.keys()
        connected = STORES.associate { it.id to AppGraph.vault.hasSession(it.id) }
    }

    LaunchedEffect(Unit) {
        AppGraph.repo.keepOfficialOnly()
        refresh()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Scaffold(
        containerColor = Color(0xFF0B0F1A),
        contentColor = Color.White,
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF0F1526)) {
                listOf("Offers", "Stores", "Activity", "Logins", "Settings").forEachIndexed { index, label ->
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
            Text("Free Games Claimer", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
            Text(status, style = MaterialTheme.typography.bodySmall, color = Color(0xFFCBD5E1))
            if (busy) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                0 -> OffersTab(
                    offers = offers,
                    sales = sales,
                    pending = pending,
                    busy = busy,
                    onDiscover = {
                        scope.launch {
                            busy = true
                            status = "Looking for free games only"
                            val found = AppGraph.engine.discoverOnly()
                            refresh()
                            status = "${found.size} free on Epic, Steam, or GOG"
                            busy = false
                        }
                    },
                    onSearchSales = {
                        scope.launch {
                            busy = true
                            status = "Searching Steam, SteamDB, and GOG sales"
                            val fromDb = try {
                                SteamDbScraper(context).scrape()
                            } catch (_: Exception) {
                                emptyList()
                            }
                            val found = AppGraph.engine.searchSales(fromDb)
                            refresh()
                            status = "${found.size} paid sales. Claim now ignores these."
                            busy = false
                        }
                    },
                    onClaim = {
                        scope.launch {
                            busy = true
                            status = "Claiming free games"
                            val summary = AppGraph.engine.run(context)
                            val actions = AppGraph.repo.pending()
                            refresh()
                            val next = actions.firstOrNull()
                            status = when {
                                next == null -> "Claimed ${summary.claimed}. Nothing else is free right now."
                                !AppGraph.vault.hasSession(next.store) && next.store in setOf("gog", "epic") ->
                                    "Sign in to ${ClaimNotifier.storeLabel(next.store)}, then claim again."
                                else -> "Claiming ${actions.size} free game(s)."
                            }
                            busy = false
                            if (next != null && AppGraph.vault.hasSession(next.store) || next != null && next.store == "steam") {
                                context.startActivity(
                                    Intent(context, EscalationActivity::class.java).apply {
                                        putExtra(EscalationActivity.EXTRA_STORE, next.store)
                                        putExtra(EscalationActivity.EXTRA_URL, next.url)
                                        putExtra(EscalationActivity.EXTRA_TITLE, next.title)
                                        putStringArrayListExtra(EscalationActivity.EXTRA_URLS, ArrayList(actions.map { it.url }))
                                        putStringArrayListExtra(EscalationActivity.EXTRA_TITLES, ArrayList(actions.map { it.title }))
                                        putStringArrayListExtra(EscalationActivity.EXTRA_STORES, ArrayList(actions.map { it.store }))
                                    }
                                )
                            } else if (next != null) {
                                login = STORES.find { it.id == next.store }
                            }
                        }
                    },
                    onOpen = { action ->
                        context.startActivity(
                            Intent(context, EscalationActivity::class.java).apply {
                                putExtra(EscalationActivity.EXTRA_STORE, action.store)
                                putExtra(EscalationActivity.EXTRA_URL, action.url)
                            }
                        )
                    }
                )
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
                2 -> ActivityTab(
                    logs = logs.distinctBy { it.offerId },
                    onOpen = { entry ->
                        val url = entry.url
                        if (entry.outcome == "NEEDS_LOGIN" || url.isNullOrBlank()) {
                            login = STORES.find { it.id == entry.store }
                        } else {
                            context.startActivity(
                                Intent(context, EscalationActivity::class.java).apply {
                                    putExtra(EscalationActivity.EXTRA_STORE, entry.store)
                                    putExtra(EscalationActivity.EXTRA_URL, url)
                                }
                            )
                        }
                    }
                )
                3 -> KeysTab(keys, onAdd = { key ->
                    AppGraph.repo.addKey(key)
                    refresh()
                }, onCopy = { code ->
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("redeem code", code))
                    status = "Code copied"
                })
                else -> SettingsTab(
                    busy = busy,
                    onUpdate = {
                        scope.launch {
                            busy = true
                            status = "Checking GitHub"
                            try {
                                val installed = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
                                val newer = withContext(Dispatchers.IO) { AppUpdater.findNewer(BuildConfig.VERSION_NAME) }
                                if (newer == null) {
                                    status = "Installed $installed. That is the latest build."
                                } else {
                                    status = "Installed $installed. Downloading ${newer.version}."
                                    val file = withContext(Dispatchers.IO) { AppUpdater.download(context, newer.downloadUrl) }
                                    status = "Confirm the install prompt for ${newer.version}."
                                    AppUpdater.install(context, file)
                                }
                            } catch (e: Exception) {
                                status = e.message ?: "Update failed"
                            }
                            busy = false
                        }
                    },
                    onCopyLog = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("claim report", ClaimReport.read(context)))
                        status = "Error log copied"
                    }
                )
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
}

@Composable
private fun OffersTab(
    offers: List<FreeOffer>,
    sales: List<FreeOffer>,
    pending: List<PendingAction>,
    busy: Boolean,
    onDiscover: () -> Unit,
    onSearchSales: () -> Unit,
    onClaim: () -> Unit,
    onOpen: (PendingAction) -> Unit
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onDiscover,
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6D28D9))
                ) { Text("Find free") }
                Button(
                    onClick = onClaim,
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF34D399), contentColor = Color(0xFF042F2E))
                ) { Text("Claim now", fontWeight = FontWeight.Bold) }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onSearchSales, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text("Search stores for sales")
            }
        }
        if (pending.isNotEmpty()) {
            item {
                Spacer(Modifier.height(12.dp))
                Text("Needs you", style = MaterialTheme.typography.titleMedium)
                Text("Press Open checkout. That is the tap.", style = MaterialTheme.typography.bodySmall)
            }
            itemsIndexed(pending, key = { index, action -> "pending-$index-${action.url}" }) { _, action ->
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        Text(action.title, style = MaterialTheme.typography.titleSmall)
                        Text(ClaimNotifier.storeLabel(action.store), style = MaterialTheme.typography.bodySmall)
                        Button(onClick = { onOpen(action) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Open checkout")
                        }
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(12.dp))
            Text("Free", style = MaterialTheme.typography.titleMedium)
        }
        if (offers.isEmpty()) {
            item { Text("No free games cached. Find free checks Epic, Steam, and GOG for a $0 price.") }
        }
        itemsIndexed(offers, key = { index, offer -> "free-$index-${offer.id}" }) { _, offer ->
            OfferRow(offer)
        }
        if (sales.isNotEmpty()) {
            item {
                Spacer(Modifier.height(12.dp))
                Text("Sales and Epic giveaways", style = MaterialTheme.typography.titleMedium)
            }
            itemsIndexed(sales, key = { index, offer -> "sale-$index-${offer.id}" }) { _, offer ->
                OfferRow(offer)
            }
        }
    }
}

@Composable
private fun OfferRow(offer: FreeOffer) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF141B2D)),
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AsyncImage(
                model = offer.imageUrl,
                contentDescription = offer.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(96.dp)
                    .height(64.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF1E293B))
            )
            Column(Modifier.weight(1f)) {
                Text(offer.title, color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                Text(
                    listOfNotNull(
                        ClaimNotifier.storeLabel(offer.store),
                        offer.worthUsd?.let { "normally $" + "%.2f".format(it) }
                    ).joinToString(" · "),
                    color = Color(0xFF94A3B8),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Text(
                if (offer.free) "Free" else (offer.priceLabel ?: "Sale"),
                color = if (offer.free) Color(0xFF042F2E) else Color(0xFFFCD34D),
                fontWeight = FontWeight.Black,
                modifier = Modifier
                    .background(if (offer.free) Color(0xFF34D399) else Color(0x33F59E0B), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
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
    LazyColumn(Modifier.fillMaxSize()) {
        items(STORES, key = { it.id }) { store ->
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
private fun SettingsTab(busy: Boolean, onUpdate: () -> Unit, onCopyLog: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("Installed ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Button(onClick = onUpdate, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text("Update from GitHub")
        }
        Spacer(Modifier.height(16.dp))
        Text("Error log", style = MaterialTheme.typography.titleMedium)
        Text("Copy this and paste it if a claim fails.", style = MaterialTheme.typography.bodySmall)
        Text(ClaimReport.read(context), style = MaterialTheme.typography.bodySmall)
        Button(onClick = onCopyLog, modifier = Modifier.padding(vertical = 8.dp)) { Text("Copy error log") }
    }
}

@Composable
private fun ActivityTab(logs: List<ClaimLogEntry>, onOpen: (ClaimLogEntry) -> Unit) {
    if (logs.isEmpty()) {
        Text("Claims, skips, and failures show up here.")
        return
    }
    val format = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    LazyColumn(Modifier.fillMaxSize()) {
        itemsIndexed(logs, key = { index, entry -> "log-$index-${entry.id}" }) { _, entry ->
            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text(entry.title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${outcomeLabel(entry.outcome)} · ${ClaimNotifier.storeLabel(entry.store)} · ${format.format(Date(entry.timestamp))}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (!entry.detail.isNullOrBlank()) {
                        Text(entry.detail, style = MaterialTheme.typography.bodySmall)
                    }
                    val canOpen = !entry.url.isNullOrBlank() || entry.outcome == "NEEDS_LOGIN"
                    if (canOpen) {
                        Button(onClick = { onOpen(entry) }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (entry.outcome == "NEEDS_LOGIN") "Sign in" else "Open page")
                        }
                    }
                }
            }
        }
    }
}

private fun outcomeLabel(outcome: String): String = when (outcome) {
    "NEEDS_BROWSER" -> "Needs a tap"
    "NEEDS_LOGIN" -> "Needs sign-in"
    "CLAIMED" -> "Claimed"
    "FAILED" -> "Failed"
    "RATE_LIMITED" -> "Paused"
    else -> outcome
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
    Column(Modifier.fillMaxSize()) {
    Text("Saved redeem codes. Store sign-in stays on the Stores tab.", style = MaterialTheme.typography.bodySmall)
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
    LazyColumn(Modifier.weight(1f)) {
        itemsIndexed(keys, key = { index, key -> "key-$index-${key.id}" }) { _, key ->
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
}
