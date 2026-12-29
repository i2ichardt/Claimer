package com.example.freegamesclaimer.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.freegamesclaimer.AppGraph
import com.example.freegamesclaimer.notification.ClaimNotifier

class ClaimWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            AppGraph.init(applicationContext)
            val quiet = AppGraph.repo.dailyNotifyEnabled()
            if (AppGraph.repo.autoClaimEnabled()) {
                val summary = AppGraph.engine.run(applicationContext, notify = !quiet)
                if (quiet && summary.claimed > 0) AppGraph.repo.addQuietClaims(summary.claimed)
            } else {
                AppGraph.engine.discoverOnly()
            }
            if (!quiet && AppGraph.repo.priceAlertsEnabled()) {
                val minPct = AppGraph.repo.notifySalesMinDiscountPercent()
                val sales = AppGraph.engine.searchSales()
                val notable = sales.filter { (it.discountPercent ?: 0) >= minPct || it.free }
                if (notable.isNotEmpty()) {
                    ClaimNotifier.postPriceAlert(applicationContext, notable.size, notable.first().title)
                }
            }
            Result.success()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Result.retry()
        }
    }
}
