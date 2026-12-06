package com.wakeupalarm.android.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.wakeupalarm.android.MainActivity
import com.wakeupalarm.android.data.Alarm
import com.wakeupalarm.android.data.AlarmDatabase
import com.wakeupalarm.android.data.Settings
import com.wakeupalarm.android.receiver.AlarmReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runBlocking
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class AlarmScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    fun schedule(alarm: Alarm, timeInMillis: Long? = null) {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = "com.wakeupalarm.android.ALARM_TRIGGER_${alarm.id}"
            putExtra("ALARM_ID", alarm.id)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            alarm.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val showIntent = Intent(context, MainActivity::class.java)
        val showPendingIntent = PendingIntent.getActivity(
            context,
            alarm.id,
            showIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val scheduledTime = timeInMillis ?: calculateNextTime(alarm)

        try {
            val clockInfo = AlarmManager.AlarmClockInfo(scheduledTime, showPendingIntent)
            alarmManager?.setAlarmClock(clockInfo, pendingIntent)
        } catch (e: SecurityException) {
            e.printStackTrace()
            try {
                alarmManager?.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    scheduledTime,
                    pendingIntent
                )
            } catch (ex: Exception) {
                ex.printStackTrace()
            }
        }
    }

    private fun calculateNextTime(alarm: Alarm): Long {
        val db = AlarmDatabase.getInstance(context)
        val settings = runBlocking(Dispatchers.IO) {
            db.alarmDao().getSettings().firstOrNull() ?: Settings()
        }

        val now = LocalDateTime.now()
        var alarmTime = LocalDateTime.of(now.toLocalDate(), LocalTime.of(alarm.hour, alarm.minute))

        if (alarmTime.isBefore(now) || alarmTime.isEqual(now)) {
            alarmTime = alarmTime.plusDays(1)
        }

        if (alarm.repeatDays.isNotEmpty()) {
            alarmTime = findNextRepeatDay(alarmTime, alarm.repeatDays)

            if (settings.vacationModeEnabled) {
                val startMs = settings.vacationStartDate ?: 0L
                val endMs = (settings.vacationEndDate ?: 0L) + 86_399_999L
                var alarmMs = alarmTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

                while (alarmMs in startMs..endMs) {
                    alarmTime = findNextRepeatDay(alarmTime.plusDays(1), alarm.repeatDays)
                    alarmMs = alarmTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                }
            }
        }
        
        return alarmTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    private fun findNextRepeatDay(startTime: LocalDateTime, repeatDays: Set<Int>): LocalDateTime {
        var current = startTime
        // repeatDays: 1=Mon, ..., 7=Sun (matching java.time.DayOfWeek)
        while (!repeatDays.contains(current.dayOfWeek.value)) {
            current = current.plusDays(1)
        }
        return current
    }

    fun cancel(alarm: Alarm) {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = "com.wakeupalarm.android.ALARM_TRIGGER_${alarm.id}"
            putExtra("ALARM_ID", alarm.id)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            alarm.id,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager?.cancel(pendingIntent)
        }
    }
}
