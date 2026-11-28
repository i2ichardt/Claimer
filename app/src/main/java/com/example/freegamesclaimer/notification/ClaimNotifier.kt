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
import com.example.freegamesclaimer.MainActivity

object ClaimNotifier {
    const val CHANNEL_ID = "claim_escalation"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Claim help",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Opens the official store page when a claim needs your confirmation"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun postNeedsYou(context: Context, count: Int) {
        ensureChannel(context)
        val open = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            42,
            open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_claim)
            .setContentTitle(if (count == 1) "1 free game needs a tap" else "$count free games need a tap")
            .setContentText("Open the app to complete your free claims")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "Open each official store page, complete the free claim, then confirm it in the app."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(42, notification)
        } catch (_: SecurityException) {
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
