package com.tendaf6.manager.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.tendaf6.manager.TendaF6App
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Handles 1-tap Trust and Block buttons directly from an Unknown Device notification. */
class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val mac = intent.getStringExtra(NotificationHelper.EXTRA_MAC) ?: return
        val name = intent.getStringExtra(NotificationHelper.EXTRA_DEVICE_NAME) ?: mac
        val notifId = intent.getIntExtra(NotificationHelper.EXTRA_NOTIFICATION_ID, 0)
        val app = context.applicationContext as? TendaF6App ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    NotificationHelper.ACTION_TRUST_DEVICE -> {
                        app.repository.trustDevice(mac, true)
                        app.repository.logEvent("ADMIN", "Device Trusted", "Marked $name ($mac) as trusted.", mac)
                    }
                    NotificationHelper.ACTION_BLOCK_DEVICE -> {
                        val creds = app.repository.credentialStore.load()
                        if (creds != null && app.repository.wifiGuard.isOnSameSubnetAs(creds.host)) {
                            app.repository.api.sessionManager.updateCredentials(creds)
                            app.repository.applyDeviceUpdate(targetMac = mac, blocked = true)
                            runCatching { app.repository.api.logout() }
                            NotificationHelper.showScheduleNotification(
                                context,
                                "Device Blocked",
                                "$name ($mac) has been blocked.",
                            )
                        } else {
                            NotificationHelper.showScheduleNotification(
                                context,
                                "Could not block $name",
                                "Connect to your home Wi-Fi and retry from the app.",
                            )
                        }
                    }
                }
                if (notifId != 0) {
                    NotificationManagerCompat.from(context).cancel(notifId)
                }
            } catch (e: Exception) {
                NotificationHelper.showScheduleNotification(
                    context,
                    "Action failed for $name",
                    e.message ?: "Router unreachable.",
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
