package com.example.freegamesclaimer.worker

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.*
import com.example.freegamesclaimer.AppGraph
import java.util.concurrent.TimeUnit

object WorkScheduler {
    private const val UNIQUE_NAME = "free_games_claim_periodic"
    private const val ALARM_REQUEST = 91

    fun schedule(context: Context, intervalHours: Long = 6) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<ClaimWorker>(intervalHours, TimeUnit.HOURS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
        scheduleDaily(context)
    }

    fun scheduleDaily(context: Context) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = alarmIntent(context)
        if (!AppGraph.repo.dailyNotifyEnabled()) {
            alarm.cancel(pending)
            return
        }
        val trigger = System.currentTimeMillis() +
            NotifyClock.millisUntil(AppGraph.repo.notifyHour(), AppGraph.repo.notifyMinute())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending)
        } else {
            alarm.set(AlarmManager.RTC_WAKEUP, trigger, pending)
        }
    }

    private fun alarmIntent(context: Context): PendingIntent {
        val intent = Intent(context, DailyAlarmReceiver::class.java)
        return PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun runNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<ClaimWorker>().build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "free_games_claim_now",
            ExistingWorkPolicy.KEEP,
            request
        )
    }
}
