package com.example.freegamesclaimer.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.freegamesclaimer.AppGraph

class DailyAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AppGraph.init(context)
        WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<DailyNotifyWorker>().build())
        WorkScheduler.scheduleDaily(context)
    }
}
