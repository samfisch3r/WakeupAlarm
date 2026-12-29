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
import kotlinx.coroutines.flow.firstOrNull
import java.time.ZoneId

class AlarmScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    suspend fun schedule(alarm: Alarm, timeInMillis: Long? = null) {
        val settings = if (timeInMillis == null) {
            val db = AlarmDatabase.getInstance(context)
            db.alarmDao().getSettings().firstOrNull() ?: Settings()
        } else {
            Settings()
        }
        schedule(alarm, settings, timeInMillis)
    }

    fun schedule(alarm: Alarm, settings: Settings, timeInMillis: Long? = null) {
        val scheduledTime = timeInMillis ?: run {
            val nextTime = AlarmTimeCalculator.calculateNextTriggerTime(alarm, settings)
            if (nextTime == null) {
                cancel(alarm)
                return
            }
            nextTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = alarmTriggerAction(alarm.id)
            putExtra(EXTRA_ALARM_ID, alarm.id)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            alarm.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val showIntent = Intent(context, MainActivity::class.java)
        val showPendingIntent = PendingIntent.getActivity(
            context,
            alarm.id,
            showIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        try {
            val clockInfo = AlarmManager.AlarmClockInfo(scheduledTime, showPendingIntent)
            alarmManager?.setAlarmClock(clockInfo, pendingIntent)
        } catch (e: SecurityException) {
            e.printStackTrace()
            try {
                alarmManager?.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    scheduledTime,
                    pendingIntent,
                )
            } catch (ex: Exception) {
                ex.printStackTrace()
            }
        }
    }

    fun cancel(alarm: Alarm) {
        cancel(alarm.id)
    }

    fun cancel(alarmId: Int) {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = alarmTriggerAction(alarmId)
            putExtra(EXTRA_ALARM_ID, alarmId)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            alarmId,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pendingIntent != null) {
            alarmManager?.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    companion object {
        const val EXTRA_ALARM_ID = "ALARM_ID"

        fun alarmTriggerAction(alarmId: Int): String =
            "com.wakeupalarm.android.ALARM_TRIGGER_$alarmId"
    }
}
