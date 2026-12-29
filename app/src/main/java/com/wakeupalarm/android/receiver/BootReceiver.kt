package com.wakeupalarm.android.receiver

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.wakeupalarm.android.data.AlarmDatabase
import com.wakeupalarm.android.data.Settings
import com.wakeupalarm.android.util.AlarmScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in RESCHEDULE_ACTIONS) {
            val pendingResult = goAsync()
            val scheduler = AlarmScheduler(context)
            val db = AlarmDatabase.getInstance(context)

            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val settings = db.alarmDao().getSettings().firstOrNull() ?: Settings()
                    val alarms = db.alarmDao().getAllAlarms().first()
                    alarms.forEach { alarm ->
                        if (alarm.isEnabled) {
                            scheduler.schedule(alarm, settings)
                        }
                    }
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    companion object {
        private val RESCHEDULE_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
        )
    }
}
