package com.example.freegamesclaimer.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.freegamesclaimer.AppGraph

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        AppGraph.init(context)
        WorkScheduler.schedule(context, AppGraph.repo.checkIntervalHours())
        WorkScheduler.scheduleDaily(context)
    }
}
