@file:Suppress("ComposableCallWithoutComposePlugin", "UsePropertyAccessSyntax")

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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import androidx.compose.ui.tooling.preview.Preview
import com.example.freegamesclaimer.ui.theme.FreeGamesClaimerTheme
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
    StoreDef("prime", "Prime Gaming", "https://gaming.amazon.com/"),
)

@Composable
fun MainScreen() {
    val isPreview = LocalInspectionMode.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("Connect a store, then claim. Sessions stay on this phone.") }
    var busy by remember { mutableStateOf(false) }
    var offers by remember {
        mutableStateOf(
            if (isPreview) listOf(
                FreeOffer(id = "1", title = "Grand Theft Auto V", store = "epic", url = "https://epicgames.com", free = true, imageUrl = "", expiresAt = "2024-12-31", worthUsd = 29.99),
                FreeOffer(id = "2", title = "Death Stranding", store = "epic", url = "https://epicgames.com", free = true, imageUrl = "", expiresAt = "2024-12-31", worthUsd = 39.99)
            ) else AppGraph.repo.offers().filter { it.free }
        )
    }
    var sales by remember { mutableStateOf(if (isPreview) emptyList() else AppGraph.repo.sales()) }
    var pending by remember { mutableStateOf(if (isPreview) emptyList() else AppGraph.repo.pending()) }
    var logs by remember { mutableStateOf(if (isPreview) emptyList() else AppGraph.repo.logs()) }
    var keys by remember { mutableStateOf(if (isPreview) emptyList() else AppGraph.repo.keys()) }
    var connected by remember { mutableStateOf(if (isPreview) mapOf("epic" to true, "steam" to false) else STORES.associate { it.id to AppGraph.vault.hasSession(it.id) }) }
    var login by remember { mutableStateOf<StoreDef?>(null) }
    var interval by remember { mutableLongStateOf(if (isPreview) 12L else AppGraph.repo.checkIntervalHours()) }

    fun refresh() {
        if (isPreview) return
        offers = AppGraph.repo.offers().filter { it.free }
        sales = AppGraph.repo.sales()
        AppGraph.repo.reconcileClaims(offers + sales)
        pending = AppGraph.repo.pending()
        logs = AppGraph.repo.logs()
        keys = AppGraph.repo.keys()
        connected = STORES.associate { it.id to AppGraph.vault.hasSession(it.id) }
    }

    val escalationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        refresh()
    }

    val notifyPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (!isPreview) {
            AppGraph.repo.keepOfficialOnly()
            AppGraph.repo.reconcileClaims(AppGraph.repo.offers() + AppGraph.repo.sales())
            refresh()
            if (Build.VERSION.SDK_INT >= 33 &&
                (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED)
            ) {
                notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    Scaffold(
        containerColor = Color(0xFF0B0F1A),
        contentColor = Color.White,
        bottomBar = { ClaimerNav(selected = tab, onSelect = { tab = it }) }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (tab != 0 && status.isNotBlank()) {
                Text(
                    status,
                    color = Color(0xFF67E8F9),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                0 -> OffersTab(
                    offers = offers,
                    sales = sales,
                    status = status,
                    busy = busy,
                    onDiscover = {
                        scope.launch {
                            busy = true
                            status = "Querying stores for free games..."
                            try {
                                val found = AppGraph.engine.discoverOnly { step ->
                                    status = step
                                }
                                refresh()
                                val storesFound = found.groupBy { ClaimNotifier.storeLabel(it.store) }
                                    .entries.joinToString(", ") { "${it.value.size} ${it.key}" }
                                status = if (found.isEmpty()) "No current free offers found" else "Found ${found.size}: $storesFound"
                                android.widget.Toast.makeText(context, if (found.isEmpty()) "Catalog checked: No new free offers" else "Catalog updated! Found ${found.size} free games", android.widget.Toast.LENGTH_SHORT).show()
                            } catch (e: Exception) {
                                status = e.message ?: "Discovery failed"
                                android.widget.Toast.makeText(context, "Discovery failed: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                            } finally {
                                busy = false
                            }
                        }
                    },
                    onSearchSales = {
                        scope.launch {
                            busy = true
                            status = "Querying Steam and GOG sales..."
                            try {
                                val fromDb = try {
                                    status = "Querying SteamDB sales..."
                                    SteamDbScraper(context).scrape()
                                } catch (_: Exception) {
                                    emptyList()
                                }
                                status = "Processing store deals..."
                                val found = AppGraph.engine.searchSales(fromDb) { step ->
                                    status = step
                                }
                                refresh()
                                status = "${found.size} paid sales found."
                            } catch (e: Exception) {
                                status = e.message ?: "Sale search failed"
                            } finally {
                                busy = false
                            }
                        }
                    },
                    onClaim = {
                        scope.launch {
                            busy = true
                            status = "Claiming free games..."
                            try {
                                val summary = AppGraph.engine.run(context) { step ->
                                    status = step
                                }
                                val actions = AppGraph.repo.pending()
                                refresh()
                                val next = actions.firstOrNull()
                                status = when {
                                    next == null -> "Claimed ${summary.claimed}. Nothing else is free right now."
                                    !AppGraph.vault.hasSession(next.store) && next.store in setOf("gog", "epic") ->
                                        "Sign in to ${ClaimNotifier.storeLabel(next.store)}, then claim again."
                                    else -> "Opening ${ClaimNotifier.storeLabel(next.store)} to finish ${actions.size} claim(s)."
                                }
                                if (next != null && (AppGraph.vault.hasSession(next.store) || next.store in setOf("steam", "prime"))) {
                                    escalationLauncher.launch(
                                        Intent(context, EscalationActivity::class.java).apply {
                                            putExtra(EscalationActivity.EXTRA_STORE, next.store)
                                            putExtra(EscalationActivity.EXTRA_URL, next.url)
                                            putExtra(EscalationActivity.EXTRA_TITLE, next.title)
                                            putStringArrayListExtra(EscalationActivity.EXTRA_URLS, ArrayList(actions.map { it.url }))
                                            putStringArrayListExtra(EscalationActivity.EXTRA_TITLES, ArrayList(actions.map { it.title }))
                                            putStringArrayListExtra(EscalationActivity.EXTRA_STORES, ArrayList(actions.map { it.store }))
                                            putStringArrayListExtra(EscalationActivity.EXTRA_IDS, ArrayList(actions.map { it.offerId }))
                                        }
                                    )
                                } else if (next != null) {
                                    login = STORES.find { it.id == next.store }
                                }
                            } catch (e: Exception) {
                                status = e.message ?: "Claim run failed"
                            } finally {
                                busy = false
                            }
                        }
                    },
                    onOpen = { action ->
                        escalationLauncher.launch(
                            Intent(context, EscalationActivity::class.java).apply {
                                putExtra(EscalationActivity.EXTRA_STORE, action.store)
                                putExtra(EscalationActivity.EXTRA_URL, action.url)
                                putExtra(EscalationActivity.EXTRA_TITLE, action.title)
                                putStringArrayListExtra(EscalationActivity.EXTRA_IDS, arrayListOf(action.offerId))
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
                            escalationLauncher.launch(
                                Intent(context, EscalationActivity::class.java).apply {
                                    putExtra(EscalationActivity.EXTRA_STORE, entry.store)
                                    putExtra(EscalationActivity.EXTRA_URL, url)
                                    putExtra(EscalationActivity.EXTRA_TITLE, entry.title)
                                    if (entry.outcome != "CLAIMED") {
                                        putStringArrayListExtra(EscalationActivity.EXTRA_IDS, arrayListOf(entry.offerId))
                                    }
                                }
                            )
                        }
                    }
                )
                3 -> KeysTab(
                    keys = keys,
                    onAdd = { key ->
                        AppGraph.repo.addKey(key)
                        refresh()
                        status = "Key saved to vault"
                    },
                    onDelete = { keyId ->
                        AppGraph.repo.removeKey(keyId)
                        refresh()
                        status = "Key removed"
                    },
                    onCopy = { code ->
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("redeem code", code))
                        status = "Code copied"
                    },
                    onOpenUrl = { store, url ->
                        escalationLauncher.launch(
                            Intent(context, EscalationActivity::class.java).apply {
                                putExtra(EscalationActivity.EXTRA_STORE, store)
                                putExtra(EscalationActivity.EXTRA_URL, url)
                            }
                        )
                    }
                )
                else -> SettingsTab(
                    busy = busy,
                    onStatus = { status = it },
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
    status: String,
    busy: Boolean,
    onDiscover: () -> Unit,
    onSearchSales: () -> Unit,
    onClaim: () -> Unit,
    onOpen: (PendingAction) -> Unit
) {
    val isInspectionMode = LocalInspectionMode.current
    var query by remember { mutableStateOf("") }
    var storeFilter by remember { mutableStateOf("all") }
    fun matches(offer: FreeOffer) =
        (storeFilter == "all" || offer.store == storeFilter) &&
            (query.isBlank() || offer.title.contains(query, true)) &&
            (isInspectionMode || offer.store in AppGraph.repo.enabledStores())
    val free = offers.filter(::matches)
    val minSalesPct = if (isInspectionMode) 0 else AppGraph.repo.salesMinDiscountPercent()
    val listed = sales.filter(::matches)
    val deals = listed.filter { (it.discountPercent ?: 0) >= minSalesPct || it.free }
    fun isIneligible(offer: FreeOffer) = offer.missingBaseGame ||
        !isInspectionMode && AppGraph.repo.isIneligible(offer.id, offer.title, offer.store, offer.url)
    fun isOwned(offer: FreeOffer) = !isInspectionMode && AppGraph.repo.alreadyClaimed(offer.id, offer.title, offer.store, offer.url)

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Spacer(Modifier.height(8.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF1E1B4B), Color(0xFF4338CA), Color(0xFF0F172A))))
                    .padding(16.dp)
            ) {
                Text("Local Vault  ·  Sessions stay on this phone", color = Mint, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text("Free Games & Sales", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black)
                Text(status, color = Color(0xFF67E8F9), fontSize = 12.sp)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GradientButton("Refresh free", listOf(Color(0xFF7C3AED), Color(0xFF4F46E5)), Modifier.weight(1f), !busy, onDiscover)
                    GradientButton("Find sales", listOf(Color(0xFF2563EB), Color(0xFF0D9488)), Modifier.weight(1f), !busy, onSearchSales)
                    GradientButton("Claim all", listOf(Mint, Color(0xFF22D3EE)), Modifier.weight(1f), !busy, onClaim, Color(0xFF042F2E))
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search games...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF22D3EE),
                    unfocusedBorderColor = Color(0xFF6366F1),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = Color.White
                )
            )
            Spacer(Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState())
            ) {
                listOf("all" to "All", "epic" to "Epic", "steam" to "Steam", "gog" to "GOG", "prime" to "Prime").forEach { (id, label) ->
                    val on = storeFilter == id
                    Text(
                        label,
                        color = if (on) Color.White else Muted,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (on) Brush.horizontalGradient(listOf(Color(0xFF7C3AED), Color(0xFFD946EF))) else Brush.horizontalGradient(listOf(CardInk, CardInk)))
                            .clickable { storeFilter = id }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Free section (All free games under "Free")
        item {
            SectionTitle("Free", badge = free.size.toString())
        }
        if (free.isNotEmpty()) {
            itemsIndexed(free, key = { _, offer -> "free-${offer.store}-${offer.id}" }) { _, offer ->
                SaleRow(offer, isOwned(offer), isIneligible(offer)) {
                    onOpen(PendingAction(offer.store, offer.title, offer.url, offer.id))
                }
            }
        } else {
            item {
                Text("No free games yet. Tap Refresh free to check the official stores.", color = Muted, fontSize = 13.sp)
            }
        }

        // Sales section
        if (deals.isNotEmpty()) {
            item {
                Spacer(Modifier.height(8.dp))
                SectionTitle("Sales", badge = deals.size.toString(), trailing = "Live Deals")
            }
            itemsIndexed(deals, key = { index, offer -> "sale-$index-${offer.id}" }) { _, offer ->
                SaleRow(offer, isOwned(offer), isIneligible(offer)) {
                    onOpen(PendingAction(offer.store, offer.title, offer.url, offer.id))
                }
            }
        } else if (listed.isNotEmpty()) {
            item {
                Spacer(Modifier.height(8.dp))
                SectionTitle("Sales")
                Text("No deals at $minSalesPct% or more. Lower Sales Visible Minimum in Settings.", color = Muted, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun StoresTab(
    connected: Map<String, Boolean>,
    interval: Long,
    onInterval: (Long) -> Unit,
    onLogin: (StoreDef) -> Unit,
    onDisconnect: (StoreDef) -> Unit
) {
    val marks = mapOf(
        "epic" to ("EP" to Color(0xFF7C3AED)),
        "steam" to ("ST" to Color(0xFF2563EB)),
        "gog" to ("GO" to Color(0xFFDB2777)),
        "prime" to ("PR" to Color(0xFF0D9488))
    )
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF312E81), Color(0xFF6D28D9))))
                    .padding(16.dp)
            ) {
                Text("Logins", color = Color.White, fontWeight = FontWeight.Black, fontSize = 26.sp)
                Text("Link accounts locally. Credentials never leave your phone.", color = Color(0xFFCBD5E1), fontSize = 13.sp)
            }
            Spacer(Modifier.height(8.dp))
            Text("Background check", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text("Also looks for free games every few hours. The daily alert time is in Settings.", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(6L, 12L, 24L).forEach { hours ->
                    Text(
                        "${hours}h",
                        color = if (interval == hours) Color.White else Muted,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (interval == hours) Color(0xFF7C3AED) else CardInk)
                            .clickable { onInterval(hours) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
        items(STORES, key = { it.id }) { store ->
            val on = connected[store.id] == true
            val mark = marks[store.id] ?: ("?" to Color.Gray)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(CardInk)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(mark.second),
                    contentAlignment = Alignment.Center
                ) { Text(mark.first, color = Color.White, fontWeight = FontWeight.Black) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(store.name, color = Color.White, fontWeight = FontWeight.Bold)
                    Text(if (on) "Linked on this phone" else "Tap to link locally", color = Muted, fontSize = 12.sp)
                }
                Text(
                    if (on) "Disconnect" else "Connect",
                    color = if (on) Mint else Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (on) Color(0x2234D399) else Color(0xFF7C3AED))
                        .clickable { if (on) onDisconnect(store) else onLogin(store) }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsTab(
    busy: Boolean,
    onUpdate: () -> Unit,
    onCopyLog: () -> Unit,
    onStatus: (String) -> Unit
) {
    val isInspectionMode = LocalInspectionMode.current
    val context = LocalContext.current
    var autoClaim by remember { mutableStateOf(!isInspectionMode && AppGraph.repo.autoClaimEnabled()) }
    var priceAlerts by remember { mutableStateOf(!isInspectionMode && AppGraph.repo.priceAlertsEnabled()) }
    var notifyFreeTap by remember { mutableStateOf(!isInspectionMode && AppGraph.repo.notifyFreeTapEnabled()) }
    var epicAutoAccept by remember { mutableStateOf(!isInspectionMode && AppGraph.repo.epicAutoAcceptEnabled()) }
    var gogAutoAccept by remember { mutableStateOf(!isInspectionMode && AppGraph.repo.gogAutoAcceptEnabled()) }
    var filterPrimeLinked by remember { mutableStateOf(!isInspectionMode && AppGraph.repo.filterPrimeLinkedEnabled()) }
    var noEpicPrime by remember { mutableStateOf(!isInspectionMode && AppGraph.repo.noEpicPrimeLinked()) }
    var noSteamPrime by remember { mutableStateOf(!isInspectionMode && AppGraph.repo.noSteamPrimeLinked()) }
    var noGogPrime by remember { mutableStateOf(!isInspectionMode && AppGraph.repo.noGogPrimeLinked()) }
    var salesMinDiscount by remember { mutableStateOf(if (isInspectionMode) 0 else AppGraph.repo.salesMinDiscountPercent()) }
    var notifySalesDiscount by remember { mutableStateOf(if (isInspectionMode) 50 else AppGraph.repo.notifySalesMinDiscountPercent()) }
    var enabledStores by remember { mutableStateOf(if (isInspectionMode) setOf("epic", "steam", "gog", "prime") else AppGraph.repo.enabledStores()) }
    var dailyNotify by remember { mutableStateOf(isInspectionMode || AppGraph.repo.dailyNotifyEnabled()) }
    var notifyHour by remember { mutableIntStateOf(if (isInspectionMode) 9 else AppGraph.repo.notifyHour()) }
    var notifyMinute by remember { mutableIntStateOf(if (isInspectionMode) 0 else AppGraph.repo.notifyMinute()) }
    var pickTime by remember { mutableStateOf(false) }
    val notificationsOn = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF0F172A), Color(0xFF1E3A8A))))
                    .padding(16.dp)
            ) {
                Text("App Settings", color = Color.White, fontWeight = FontWeight.Black, fontSize = 26.sp)
                Text("Customize stores, filters, notifications, and auto-claiming", color = Muted, fontSize = 13.sp)
            }
            Spacer(Modifier.height(10.dp))
        }

        item {
            Text("Notifications", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            if (!notificationsOn && !isInspectionMode) {
                Text(
                    "Notifications are off. Open system settings",
                    color = Color(0xFF67E8F9),
                    fontSize = 12.sp,
                    modifier = Modifier.clickable {
                        context.startActivity(
                            Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        )
                    }.padding(vertical = 4.dp)
                )
            }
            SettingRow(
                "Daily alert",
                "Checks the stores and sends one notification at the time you pick. The phone may deliver it a few minutes late while asleep.",
                dailyNotify
            ) {
                dailyNotify = it
                if (!isInspectionMode) {
                    AppGraph.repo.setDailyNotifyEnabled(it)
                    WorkScheduler.scheduleDaily(context)
                    onStatus(if (it) "Daily alert at ${clockLabel(notifyHour, notifyMinute)}" else "Daily alert off. Background checks still run.")
                }
            }
            Text(
                clockLabel(notifyHour, notifyMinute),
                color = if (dailyNotify) Color.White else Muted,
                fontWeight = FontWeight.Black,
                fontSize = 28.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(CardInk)
                    .clickable(enabled = dailyNotify) { pickTime = true }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
            if (pickTime) {
                val picker = rememberTimePickerState(notifyHour, notifyMinute, false)
                AlertDialog(
                    onDismissRequest = { pickTime = false },
                    confirmButton = {
                        TextButton(onClick = {
                            notifyHour = picker.hour
                            notifyMinute = picker.minute
                            pickTime = false
                            if (!isInspectionMode) {
                                AppGraph.repo.setNotifyTime(picker.hour, picker.minute)
                                WorkScheduler.scheduleDaily(context)
                                onStatus("Daily alert at ${clockLabel(picker.hour, picker.minute)}")
                            }
                        }) { Text("Save") }
                    },
                    dismissButton = { TextButton(onClick = { pickTime = false }) { Text("Cancel") } },
                    title = { Text("Notification time") },
                    text = { TimePicker(picker) }
                )
            }
            Spacer(Modifier.height(14.dp))
            Text("Active Game Stores", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(vertical = 4.dp))
            Text("Select stores to show in lists and query when finding games", color = Muted, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("epic" to "Epic", "steam" to "Steam", "gog" to "GOG", "prime" to "Prime").forEach { (id, label) ->
                    val on = id in enabledStores
                    Text(
                        label,
                        color = if (on) Color.White else Muted,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (on) Color(0xFF7C3AED) else CardInk)
                            .clickable {
                                val updated = if (on) enabledStores - id else enabledStores + id
                                if (updated.isNotEmpty()) {
                                    enabledStores = updated
                                    if (!isInspectionMode) AppGraph.repo.setEnabledStores(updated)
                                } else {
                                    onStatus("Keep at least one store on")
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        item {
            SettingRow("Run claims on the schedule", "Claims free games during the background check and the daily alert. Epic's free games usually change on Thursday.", autoClaim) {
                autoClaim = it
                AppGraph.repo.setAutoClaimEnabled(it)
            }
            Text("What the daily alert includes", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
            SettingRow("Price drop alerts", "Include deals at or above the discount below", priceAlerts) {
                priceAlerts = it
                AppGraph.repo.setPriceAlertsEnabled(it)
            }
            SettingRow("Games that need a tap", "Include free games the app could not finish by itself", notifyFreeTap) {
                notifyFreeTap = it
                AppGraph.repo.setNotifyFreeTapEnabled(it)
            }
            SettingRow("Epic: auto-accept 18+ and license", "Each claim confirms you are over 18 and accepts the game's license. Turn off to press the buttons yourself.", epicAutoAccept) {
                epicAutoAccept = it
                AppGraph.repo.setEpicAutoAcceptEnabled(it)
            }
            SettingRow("Auto-Claim GOG Giveaways", "Each claim agrees to marketing emails from GOG and its partners. Turn off to claim GOG giveaways yourself.", gogAutoAccept) {
                gogAutoAccept = it
                AppGraph.repo.setGogAutoAcceptEnabled(it)
            }
            SettingRow("Filter Prime Linked Accounts", "Hide Prime games requiring linked Epic/Steam accounts if unlinked", filterPrimeLinked) {
                filterPrimeLinked = it
                AppGraph.repo.setFilterPrimeLinkedEnabled(it)
            }
            SettingRow("No Epic Account Linked to Prime", "Auto-hide Prime games requiring a linked Epic Games account", noEpicPrime) {
                noEpicPrime = it
                AppGraph.repo.setNoEpicPrimeLinked(it)
            }
            SettingRow("No Steam Account Linked to Prime", "Auto-hide Prime games requiring a linked Steam account", noSteamPrime) {
                noSteamPrime = it
                AppGraph.repo.setNoSteamPrimeLinked(it)
            }
            SettingRow("No GOG Account Linked to Prime", "Auto-hide Prime games requiring a linked GOG account", noGogPrime) {
                noGogPrime = it
                AppGraph.repo.setNoGogPrimeLinked(it)
            }
            Spacer(Modifier.height(10.dp))
            Text("Sales Visible Minimum Discount", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 25, 50, 75, 90).forEach { pct ->
                    val on = salesMinDiscount == pct
                    Text(
                        if (pct == 0) "Any" else "$pct%+",
                        color = if (on) Color.White else Muted,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (on) Color(0xFF2563EB) else CardInk)
                            .clickable {
                                salesMinDiscount = pct
                                AppGraph.repo.setSalesMinDiscountPercent(pct)
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("Sales Notification Minimum Discount", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 25, 50, 75, 90).forEach { pct ->
                    val on = notifySalesDiscount == pct
                    Text(
                        if (pct == 0) "Any" else "$pct%+",
                        color = if (on) Color.White else Muted,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (on) Color(0xFF0D9488) else CardInk)
                            .clickable {
                                notifySalesDiscount = pct
                                AppGraph.repo.setNotifySalesMinDiscountPercent(pct)
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("Installed ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", color = Muted, fontSize = 12.sp)
            Button(onClick = onUpdate, enabled = !busy, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) { Text("Update from GitHub") }
            Text("Error log", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
            Text(ClaimReport.read(context), color = Muted, fontSize = 11.sp)
            Button(onClick = onCopyLog, modifier = Modifier.padding(vertical = 8.dp)) { Text("Copy error log") }
        }
    }
}

private fun clockLabel(hour: Int, minute: Int): String {
    val calendar = java.util.Calendar.getInstance().apply {
        set(java.util.Calendar.HOUR_OF_DAY, hour)
        set(java.util.Calendar.MINUTE, minute)
    }
    return DateFormat.getTimeInstance(DateFormat.SHORT).format(calendar.time)
}

@Composable
private fun SettingRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(18.dp)).background(CardInk).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontWeight = FontWeight.Bold)
            Text(detail, color = Muted, fontSize = 12.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ActivityTab(logs: List<ClaimLogEntry>, onOpen: (ClaimLogEntry) -> Unit) {
    val format = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    val saved = logs.filter { it.outcome == "CLAIMED" }.distinctBy { it.title }.size
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF064E3B), Color(0xFF0F172A))))
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Claim Activity", color = Color.White, fontWeight = FontWeight.Black, fontSize = 22.sp)
                    Text("Your on-device claim history", color = Muted, fontSize = 12.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("CLAIMED", color = Color(0xFF34D399), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(saved.toString(), color = Color(0xFF34D399), fontWeight = FontWeight.Black, fontSize = 28.sp)
                }
            }
            if (logs.isEmpty()) {
                Text("Claims show up here after you run Claim now.", color = Muted, modifier = Modifier.padding(top = 12.dp))
            }
        }
        itemsIndexed(logs, key = { index, entry -> "log-$index-${entry.id}" }) { _, entry ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(CardInk)
                    .clickable { onOpen(entry) }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(entry.title, color = Color.White, fontWeight = FontWeight.Bold)
                    Text(
                        "${ClaimNotifier.storeLabel(entry.store)} · ${outcomeLabel(entry.outcome)} · ${format.format(Date(entry.timestamp))}",
                        color = Muted,
                        fontSize = 12.sp
                    )
                }
                Text(
                    outcomeLabel(entry.outcome),
                    color = if (entry.outcome == "CLAIMED") Color(0xFF34D399) else Color(0xFF67E8F9),
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (entry.outcome == "CLAIMED") Color(0x2234D399) else Color(0x2222D3EE))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

private fun outcomeLabel(outcome: String): String = when (outcome) {
    "NEEDS_BROWSER" -> "Needs a tap"
    "NEEDS_LOGIN" -> "Needs sign-in"
    "CLAIMED" -> "Claimed"
    "INELIGIBLE", "NOT_ELIGIBLE" -> "Not Eligible"
    "FAILED" -> "Failed"
    "NEEDS_BASE_GAME" -> "Needs base game"
    "RATE_LIMITED" -> "Paused"
    else -> outcome
}

@Composable
private fun KeysTab(
    keys: List<ExternalKey>,
    onAdd: (ExternalKey) -> Unit,
    onDelete: (Long) -> Unit,
    onCopy: (String) -> Unit,
    onOpenUrl: (String, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var selectedStore by remember { mutableStateOf("gog") }
    var url by remember { mutableStateOf("https://www.gog.com/redeem") }
    var showAddCard by remember { mutableStateOf(false) }

    val storePresets = listOf(
        "gog" to ("GOG" to "https://www.gog.com/redeem"),
        "steam" to ("Steam" to "https://store.steampowered.com/account/registerkey"),
        "epic" to ("Epic" to "https://store.epicgames.com/redeem"),
        "prime" to ("Prime" to "https://gaming.amazon.com/"),
        "other" to ("Other" to "")
    )

    LazyColumn(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF1E1B4B), Color(0xFF4338CA))))
                    .padding(16.dp)
            ) {
                Text("Game Keys Vault", color = Color.White, fontWeight = FontWeight.Black, fontSize = 24.sp)
                Text(
                    "Store and easily redeem activation codes from Prime Gaming, bundles, and giveaways.",
                    color = Color(0xFFCBD5E1),
                    fontSize = 13.sp
                )
            }
            Spacer(Modifier.height(10.dp))

            // Explainer Card for new users
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF10182A))
                    .border(1.dp, Color(0x336366F1), RoundedCornerShape(18.dp))
                    .padding(14.dp)
            ) {
                Text("💡 What are Game Keys?", color = Color(0xFF67E8F9), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Some promotions (especially Prime Gaming and game bundles) give you a 16-25 character activation code instead of linking directly.\n\n" +
                    "• Step 1: Copy your key from Prime Gaming or your email.\n" +
                    "• Step 2: Save it here to keep track of your unredeemed games.\n" +
                    "• Step 3: Tap 'Redeem' on any key to open the official store and activate it!",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            }
            Spacer(Modifier.height(12.dp))

            // Toggle Add Form Button / Card
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (showAddCard) Color(0xFF4338CA) else CardInk)
                    .clickable { showAddCard = !showAddCard }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    if (showAddCard) "▲ Hide Add Form" else "＋ Add New Game Key",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Text(
                    if (showAddCard) "" else "Tap to enter a code",
                    color = Muted,
                    fontSize = 12.sp
                )
            }

            if (showAddCard) {
                Spacer(Modifier.height(8.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(CardInk)
                        .padding(14.dp)
                ) {
                    Text("Select Platform / Store:", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        storePresets.forEach { (id, preset) ->
                            val selected = selectedStore == id
                            Text(
                                preset.first,
                                color = if (selected) Color.White else Muted,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) Color(0xFF6366F1) else Color(0xFF1E293B))
                                    .clickable {
                                        selectedStore = id
                                        if (preset.second.isNotBlank()) {
                                            url = preset.second
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Game Title") },
                        placeholder = { Text("e.g. Fallout 76, Doom Eternal") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it },
                        label = { Text("Activation Code") },
                        placeholder = { Text("e.g. ABCD-1234-EFGH-5678") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("Store Redemption URL") },
                        placeholder = { Text("Auto-filled by platform select") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            if (title.isBlank() || code.isBlank()) return@Button
                            onAdd(
                                ExternalKey(
                                    id = 0L,
                                    sourceStore = "manual",
                                    targetStore = selectedStore,
                                    gameTitle = title.trim(),
                                    redeemCode = code.trim(),
                                    redeemUrl = url.trim()
                                )
                            )
                            title = ""
                            code = ""
                            showAddCard = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save Key to Vault")
                    }
                }
            }

            SectionTitle(
                "Your Saved Keys",
                badge = keys.size.toString(),
                trailing = if (keys.isEmpty()) null else "Tap code to copy"
            )
        }

        if (keys.isEmpty()) {
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(CardInk)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("🎮 No Game Keys Saved", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Got a redeem code from Prime Gaming or a giveaway? Tap '＋ Add New Game Key' above to save it.",
                        color = Muted,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        itemsIndexed(keys, key = { index, key -> "key-$index-${key.id}" }) { _, key ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(CardInk)
                    .padding(14.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        StoreChip(key.targetStore.ifBlank { key.sourceStore })
                        Spacer(Modifier.height(4.dp))
                        Text(key.gameTitle, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Text(
                        "✕",
                        color = Muted,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onDelete(key.id) }
                            .padding(8.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0F172A))
                        .clickable { onCopy(key.redeemCode) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        key.redeemCode,
                        color = Color(0xFF67E8F9),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Text("Copy", color = Mint, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                if (key.redeemUrl.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Redeem in Store →",
                        color = Color(0xFF22D3EE),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clickable { onOpenUrl(key.targetStore.ifBlank { key.sourceStore }, key.redeemUrl) }
                            .padding(vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun MainScreenPreview() {
    FreeGamesClaimerTheme {
        MainScreen()
    }
}
