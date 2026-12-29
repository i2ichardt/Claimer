package com.example.freegamesclaimer.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.freegamesclaimer.AppGraph
import com.example.freegamesclaimer.notification.ClaimNotifier

class DailyNotifyWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            AppGraph.init(applicationContext)
            val summary = if (AppGraph.repo.autoClaimEnabled()) {
                AppGraph.engine.run(applicationContext, notify = false)
            } else {
                AppGraph.engine.discoverOnly()
                null
            }
            val lines = mutableListOf<String>()
            val claimedNow = summary?.claimed ?: 0
            val claimedEarlier = AppGraph.repo.quietClaims()
            val claimed = claimedNow + claimedEarlier
            if (claimed > 0) {
                lines += if (claimed == 1) "1 free game was added to your library." else "$claimed free games were added to your library."
            }
            val pending = AppGraph.repo.pending()
            if (AppGraph.repo.notifyFreeTapEnabled() && pending.isNotEmpty()) {
                val names = pending.take(3).joinToString(", ") { it.title }
                lines += if (pending.size == 1) "Needs a tap: $names" else "${pending.size} need a tap, including $names"
            }
            if (AppGraph.repo.priceAlertsEnabled()) {
                val minPct = AppGraph.repo.notifySalesMinDiscountPercent()
                val notable = runCatching { AppGraph.engine.searchSales() }.getOrDefault(emptyList())
                    .filter { (it.discountPercent ?: 0) >= minPct }
                if (notable.isNotEmpty()) {
                    lines += "${notable.size} deals at $minPct% off or more. ${notable.first().title} is one of them."
                }
            }
            if (lines.isNotEmpty()) ClaimNotifier.postDaily(applicationContext, lines.joinToString("\n"))
            AppGraph.repo.takeQuietClaims()
            Result.success()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Result.retry()
        }
    }
}
