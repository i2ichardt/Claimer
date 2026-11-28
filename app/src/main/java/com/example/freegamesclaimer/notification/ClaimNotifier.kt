package com.example.freegamesclaimer.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.freegamesclaimer.R
import com.example.freegamesclaimer.ui.EscalationActivity

object ClaimNotifier {
    const val CHANNEL_ID = "claim_escalation"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Claim help",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Opens the store page when a silent claim needs you"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun postEscalation(context: Context, storeId: String, url: String) {
        ensureChannel(context)
        val open = Intent(context, EscalationActivity::class.java).apply {
            putExtra(EscalationActivity.EXTRA_STORE, storeId)
            putExtra(EscalationActivity.EXTRA_URL, url)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val pending = PendingIntent.getActivity(
            context,
            storeId.hashCode(),
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_claim)
            .setContentTitle(storeLabel(storeId) + " needs you")
            .setContentText("Tap to finish this claim on your phone")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(storeId.hashCode(), notification)
        } catch (_: SecurityException) {
            // Notification permission not granted yet.
        }
    }

    fun storeLabel(storeId: String): String = when (storeId) {
        "epic" -> "Epic Games Store"
        "steam" -> "Steam"
        "gog" -> "GOG"
        "prime" -> "Prime Gaming"
        else -> storeId
    }
}
