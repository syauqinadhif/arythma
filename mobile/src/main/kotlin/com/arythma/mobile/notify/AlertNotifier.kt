package com.arythma.mobile.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.arythma.mobile.MainActivity
import com.arythma.mobile.R
import com.arythma.shared.log.ArLog
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AlertNotifier @Inject constructor(@ApplicationContext private val context: Context) {
    fun show(alert: Alert) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) {
            ArLog.w(SCOPE, "notifications disabled; ${alert.tag} not shown")
            return
        }
        ensureChannel()
        val open = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_ROUTE, alert.route)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            context,
            alert.tag.hashCode(),
            open,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_pulse)
            .setContentTitle(context.getString(alert.title))
            .setContentText(context.getString(alert.body))
            .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(alert.body)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(alert.tag, ID, notification)
        } catch (e: SecurityException) {
            ArLog.w(SCOPE, "notify refused: ${e.message}")
        }
    }

    private fun ensureChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.alert_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply { description = context.getString(R.string.alert_channel_description) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private companion object {
        const val SCOPE = "notify"
        const val CHANNEL_ID = "arythma_alerts"
        const val ID = 1
    }
}
