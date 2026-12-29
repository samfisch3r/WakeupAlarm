package com.wakeupalarm.android

import android.app.KeyguardManager
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wakeupalarm.android.receiver.AlarmReceiver
import com.wakeupalarm.android.service.AlarmService
import com.wakeupalarm.android.ui.AlarmViewModel
import com.wakeupalarm.android.ui.components.AlarmScreen
import com.wakeupalarm.android.ui.components.formatNextAlarmInfo
import com.wakeupalarm.android.ui.components.rememberCurrentDateTime
import com.wakeupalarm.android.ui.theme.WakeupAlarmTheme
import com.wakeupalarm.android.util.AlarmScheduler
import com.wakeupalarm.android.util.AlarmTimeCalculator

class AlarmActivity : ComponentActivity() {
    private var currentAlarmId by mutableIntStateOf(-1)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setupLockScreenFlags()

        currentAlarmId = intent.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, -1)

        setContent {
            WakeupAlarmTheme {
                val viewModel: AlarmViewModel = viewModel()
                val alarms by viewModel.allAlarms.collectAsStateWithLifecycle()
                val settings by viewModel.settings.collectAsStateWithLifecycle()
                val currentDateTime by rememberCurrentDateTime()

                LaunchedEffect(Unit) {
                    AlarmService.dismissUiEvent.collect {
                        finish()
                    }
                }

                val alarmId = currentAlarmId
                val alarm = remember(alarms, alarmId) { alarms.find { it.id == alarmId } }
                val otherAlarms = remember(alarms, alarmId) { alarms.filter { it.id != alarmId } }
                val nextAlarmInfo = remember(otherAlarms, settings, currentDateTime) {
                    AlarmTimeCalculator.calculateNextAlarmInfo(otherAlarms, settings, currentDateTime)
                }
                val nextAlarmText = nextAlarmInfo?.let { formatNextAlarmInfo(it, currentDateTime) }

                AlarmScreen(
                    alarm = alarm,
                    nextAlarmText = nextAlarmText,
                    maxSnoozes = settings.defaultMaxSnoozes,
                    onDismiss = {
                        val dismissIntent = Intent(this, AlarmReceiver::class.java).apply {
                            action = AlarmReceiver.ACTION_DISMISS
                            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                        }
                        sendBroadcast(dismissIntent)
                        finish()
                    },
                    onSnooze = {
                        val snoozeIntent = Intent(this, AlarmReceiver::class.java).apply {
                            action = AlarmReceiver.ACTION_SNOOZE
                            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                        }
                        sendBroadcast(snoozeIntent)
                        finish()
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val newAlarmId = intent.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, -1)
        if (newAlarmId != -1) {
            currentAlarmId = newAlarmId
        }
    }

    private fun setupLockScreenFlags() {
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        val keyguardManager = getSystemService(KeyguardManager::class.java)
        keyguardManager?.requestDismissKeyguard(this, null)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}
