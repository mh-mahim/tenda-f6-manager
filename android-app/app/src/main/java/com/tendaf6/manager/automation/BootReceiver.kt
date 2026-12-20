package com.tendaf6.manager.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tendaf6.manager.TendaF6App
import com.tendaf6.manager.data.GuardMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext as? TendaF6App ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val enabledSchedules = app.database.customScheduleDao().getEnabled()
                enabledSchedules.forEach { ScheduleManager.scheduleAlarm(context, it) }
                val settings = app.preferences.getSettings()
                if (settings.guardMode == GuardMode.SAFE_15M && settings.unknownDeviceAlerts) {
                    UnknownDeviceWorker.schedule(context)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
