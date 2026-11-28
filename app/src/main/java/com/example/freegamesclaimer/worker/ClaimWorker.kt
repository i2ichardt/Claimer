package com.example.freegamesclaimer.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.freegamesclaimer.AppGraph

class ClaimWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            AppGraph.init(applicationContext)
            AppGraph.engine.run(applicationContext)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
