package com.tendaf6.manager.automation

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tendaf6.manager.TendaF6App
import java.util.concurrent.TimeUnit

/**
 * Budget-router-safe background checker (default every 15 minutes).
 * Sends at most 1 lightweight getQos (~1.8 KB) call only when connected to the home Wi-Fi subnet,
 * alerts on unknown devices, then immediately logs out to free the router's 4-admin slot.
 */
class UnknownDeviceWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? TendaF6App ?: return Result.success()
        val repo = app.repository
        val settings = app.preferences.getSettings()
        if (!settings.unknownDeviceAlerts) return Result.success()

        val creds = repo.credentialStore.load() ?: return Result.success()
        if (!repo.wifiGuard.isOnSameSubnetAs(creds.host)) {
            return Result.success()
        }

        return try {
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
                    context = applicationContext,
                    mac = dev.macUpper,
                    displayName = dev.displayName,
                    ip = dev.qosListIP,
                )
            }
            Result.success()
        } catch (_: Exception) {
            // Never retry aggressively on a budget router
            Result.success()
        } finally {
            runCatching { repo.api.logout() }
        }
    }

    companion object {
        const val WORK_NAME = "tenda_unknown_device_safe_check"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.UNMETERED)
                .build()
            val req = PeriodicWorkRequestBuilder<UnknownDeviceWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req,
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
