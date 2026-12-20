package com.tendaf6.manager.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tendaf6.manager.TendaF6App
import com.tendaf6.manager.data.ScheduleActionType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ScheduleAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val scheduleId = intent.getLongExtra(ScheduleManager.EXTRA_SCHEDULE_ID, -1L)
        if (scheduleId <= 0L) return
        val app = context.applicationContext as? TendaF6App ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val schedule = app.database.customScheduleDao().getById(scheduleId) ?: return@launch
                if (!schedule.enabled) return@launch

                val creds = app.repository.credentialStore.load()
                if (creds == null || !app.repository.wifiGuard.isOnSameSubnetAs(creds.host)) {
                    app.repository.logEvent(
                        category = "SCHEDULE",
                        title = "Skipped: ${schedule.label}",
                        detail = "Phone was not connected to home Wi-Fi.",
                    )
                } else {
                    app.repository.api.sessionManager.updateCredentials(creds)
                    when (runCatching { ScheduleActionType.valueOf(schedule.actionType) }.getOrNull()) {
                        ScheduleActionType.REBOOT -> app.repository.api.reboot()
                        ScheduleActionType.WIFI_OFF -> app.repository.api.toggleMasterWifi(false)
                        ScheduleActionType.WIFI_ON -> app.repository.api.toggleMasterWifi(true)
                        ScheduleActionType.FAIR_MODE -> app.repository.applyFairMode()
                        ScheduleActionType.UNLIMITED_MODE -> app.repository.applyUnlimitedMode()
                        null -> {}
                    }
                    app.repository.logEvent(
                        category = "SCHEDULE",
                        title = "Executed: ${schedule.label}",
                        detail = "Action ${schedule.actionType} ran successfully.",
                    )
                    NotificationHelper.showScheduleNotification(
                        context,
                        "Schedule Ran: ${schedule.label}",
                        "Completed ${schedule.actionType.replace('_', ' ').lowercase()}.",
                    )
                    runCatching { app.repository.api.logout() }
                }

                // Re-arm for next occurrence
                ScheduleManager.scheduleAlarm(context, schedule)
            } catch (e: Exception) {
                app.repository.logEvent(
                    category = "SCHEDULE",
                    title = "Schedule failed",
                    detail = e.message ?: "Router error",
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
