package com.example.utils

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R

object ShopNotificationHelper {
    const val CHANNEL_ID = "mr_shop_alerts"
    private val recentlyNotifiedKeys = LinkedHashMap<String, Long>(64, 0.75f, true)

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.channel_alerts_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.channel_alerts_desc)
            }
            manager.createNotificationChannel(channel)
        }
    }

    @Synchronized
    fun clearKey(dedupKey: String) {
        recentlyNotifiedKeys.remove(dedupKey)
    }

    @Synchronized
    fun notifyOnce(
        context: Context,
        dedupKey: String,
        title: String,
        message: String,
        cooldownMs: Long = 10 * 60 * 1000L
    ) {
        val now = System.currentTimeMillis()
        val lastSent = recentlyNotifiedKeys[dedupKey]
        if (lastSent != null && (now - lastSent) < cooldownMs) {
            return
        }
        recentlyNotifiedKeys[dedupKey] = now
        if (recentlyNotifiedKeys.size > 100) {
            val firstKey = recentlyNotifiedKeys.keys.firstOrNull()
            if (firstKey != null) recentlyNotifiedKeys.remove(firstKey)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(dedupKey.hashCode(), notification)
        }
    }
}
