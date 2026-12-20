package com.tendaf6.manager.automation

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.tendaf6.manager.MainActivity
import com.tendaf6.manager.R

object NotificationHelper {
    const val CHANNEL_ALERTS = "unknown_device_alerts"
    const val CHANNEL_GUARD = "active_home_guard"
    const val CHANNEL_SCHEDULES = "router_schedules"

    const val ACTION_TRUST_DEVICE = "com.tendaf6.manager.ACTION_TRUST_DEVICE"
    const val ACTION_BLOCK_DEVICE = "com.tendaf6.manager.ACTION_BLOCK_DEVICE"
    const val EXTRA_MAC = "extra_mac"
    const val EXTRA_DEVICE_NAME = "extra_device_name"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

    const val GUARD_NOTIFICATION_ID = 9001

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val alerts = NotificationChannel(
            CHANNEL_ALERTS,
            "Unknown Device Alerts",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Alerts when a new unrecognized device connects to your Tenda F6 router."
        }
        val guard = NotificationChannel(
            CHANNEL_GUARD,
            "Active Home Guard",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Shows status while Active Home Guard monitors your router every 60s."
        }
        val schedules = NotificationChannel(
            CHANNEL_SCHEDULES,
            "Scheduled Automation",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Notifications when scheduled router tasks run or are skipped."
        }
        nm.createNotificationChannels(listOf(alerts, guard, schedules))
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showUnknownDeviceAlert(
        context: Context,
        mac: String,
        displayName: String,
        ip: String,
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val notifId = mac.hashCode() and 0x7FFFFFFF

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val trustIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_TRUST_DEVICE
            putExtra(EXTRA_MAC, mac)
            putExtra(EXTRA_DEVICE_NAME, displayName)
            putExtra(EXTRA_NOTIFICATION_ID, notifId)
        }
        val trustPending = PendingIntent.getBroadcast(
            context,
            notifId + 1,
            trustIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val blockIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_BLOCK_DEVICE
            putExtra(EXTRA_MAC, mac)
            putExtra(EXTRA_DEVICE_NAME, displayName)
            putExtra(EXTRA_NOTIFICATION_ID, notifId)
        }
        val blockPending = PendingIntent.getBroadcast(
            context,
            notifId + 2,
            blockIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("New device connected: $displayName")
            .setContentText("$ip • $mac")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("$displayName joined your Tenda F6 Wi-Fi.\nIP: $ip\nMAC: $mac")
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openPending)
            .setAutoCancel(true)
            .addAction(0, "Trust", trustPending)
            .addAction(0, "Block", blockPending)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
    }

    fun showScheduleNotification(context: Context, title: String, text: String) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val notifId = (title.hashCode() and 0x7FFFFFFF)
        val notification = NotificationCompat.Builder(context, CHANNEL_SCHEDULES)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(notifId, notification)
        }
    }

    fun buildGuardNotification(context: Context, statusText: String): Notification {
        ensureChannels(context)
        val openIntent = Intent(context, MainActivity::class.java)
        val openPending = PendingIntent.getActivity(
            context,
            GUARD_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL_GUARD)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Tenda F6 Active Guard")
            .setContentText(statusText)
            .setContentIntent(openPending)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }
}
