package com.tendaf6.manager.automation

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.tendaf6.manager.data.CustomScheduleEntity
import java.util.Calendar

object ScheduleManager {

    const val EXTRA_SCHEDULE_ID = "extra_schedule_id"

    fun computeNextTriggerMs(
        hour: Int,
        minute: Int,
        daysMask: Int,
        nowMs: Long = System.currentTimeMillis(),
    ): Long? {
        if (daysMask == 0) return null
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        for (offset in 0..7) {
            val candidate = (cal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, offset)
                set(Calendar.HOUR_OF_DAY, hour)
                set(Calendar.MINUTE, minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (candidate.timeInMillis <= nowMs) continue
            // Calendar.MONDAY=2 .. SUNDAY=1 -> map to bit Mon=0..Sun=6
            val bit = when (candidate.get(Calendar.DAY_OF_WEEK)) {
                Calendar.MONDAY -> 0
                Calendar.TUESDAY -> 1
                Calendar.WEDNESDAY -> 2
                Calendar.THURSDAY -> 3
                Calendar.FRIDAY -> 4
                Calendar.SATURDAY -> 5
                else -> 6
            }
            if ((daysMask and (1 shl bit)) != 0) {
                return candidate.timeInMillis
            }
        }
        return null
    }

    fun scheduleAlarm(context: Context, schedule: CustomScheduleEntity) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (!schedule.enabled) {
            cancelAlarm(context, schedule.id)
            return
        }
        val nextMs = computeNextTriggerMs(schedule.hour, schedule.minute, schedule.daysMask) ?: return
        val intent = Intent(context, ScheduleAlarmReceiver::class.java).apply {
            putExtra(EXTRA_SCHEDULE_ID, schedule.id)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            schedule.id.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextMs, pi)
    }

    fun cancelAlarm(context: Context, scheduleId: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ScheduleAlarmReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            scheduleId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        am.cancel(pi)
    }
}
