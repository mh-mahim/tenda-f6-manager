package com.tendaf6.manager.automation

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.tendaf6.manager.TendaF6App
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Opt-in foreground service for faster (~60s) unknown-device detection while at home.
 * Disabled by default; automatically sleeps when the phone leaves the home Wi-Fi subnet.
 */
class ActiveGuardService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loopJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val notif = NotificationHelper.buildGuardNotification(this, "Monitoring home Wi-Fi (every 60s)")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NotificationHelper.GUARD_NOTIFICATION_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(NotificationHelper.GUARD_NOTIFICATION_ID, notif)
        }
        startLoop()
        return START_STICKY
    }

    private fun startLoop() {
        if (loopJob?.isActive == true) return
        loopJob = scope.launch {
            val app = applicationContext as TendaF6App
            val repo = app.repository
            while (isActive) {
                val settings = app.preferences.getSettings()
                val creds = repo.credentialStore.load()
                if (creds != null && settings.unknownDeviceAlerts && repo.wifiGuard.isOnSameSubnetAs(creds.host)) {
                    runCatching {
                        repo.api.sessionManager.updateCredentials(creds)
                        val qos = repo.api.getQos(userInitiated = false)
                        val unknown = repo.syncKnownDevices(qos, trustNewDevices = false)
                        for (dev in unknown) {
                            repo.logEvent(
                                category = "UNKNOWN_DEVICE",
                                title = "Unknown device detected",
                                detail = "${dev.displayName} (${dev.qosListIP} • ${dev.macUpper})",
                                mac = dev.macUpper,
                            )
                            NotificationHelper.showUnknownDeviceAlert(
                                context = this@ActiveGuardService,
                                mac = dev.macUpper,
                                displayName = dev.displayName,
                                ip = dev.qosListIP,
                            )
                        }
                    }
                }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val POLL_INTERVAL_MS = 60_000L
        const val ACTION_STOP = "com.tendaf6.manager.STOP_ACTIVE_GUARD"

        fun start(context: Context) {
            val intent = Intent(context, ActiveGuardService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ActiveGuardService::class.java))
        }
    }
}
