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
            if (AppGraph.repo.autoClaimEnabled()) {
                AppGraph.engine.run(applicationContext)
            } else {
                AppGraph.engine.discoverOnly()
            }
            if (AppGraph.repo.priceAlertsEnabled()) {
                val minPct = AppGraph.repo.notifySalesMinDiscountPercent()
                val sales = AppGraph.engine.searchSales()
                val notable = sales.filter { (it.discountPercent ?: 0) >= minPct || it.free }
                if (notable.isNotEmpty()) {
                    ClaimNotifier.postPriceAlert(applicationContext, notable.size, notable.first().title)
                }
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
