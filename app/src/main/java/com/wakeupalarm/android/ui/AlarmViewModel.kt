package com.wakeupalarm.android.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wakeupalarm.android.data.Alarm
import com.wakeupalarm.android.data.AlarmDatabase
import com.wakeupalarm.android.data.AlarmRepository
import com.wakeupalarm.android.data.Settings
import com.wakeupalarm.android.service.AlarmService
import com.wakeupalarm.android.util.AlarmScheduler
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AlarmViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: AlarmRepository
    val allAlarms: StateFlow<List<Alarm>>
    val settings: StateFlow<Settings>
    private val scheduler: AlarmScheduler

    init {
        val alarmDao = AlarmDatabase.getInstance(application).alarmDao()
        repository = AlarmRepository(alarmDao)
        allAlarms = repository.allAlarms.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList(),
        )
        settings = repository.settings
            .map { it ?: Settings() }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = Settings(),
            )
        scheduler = AlarmScheduler(application)
    }

    fun updateSettings(newSettings: Settings) {
        viewModelScope.launch {
            repository.updateSettings(newSettings)
            val alarms = repository.allAlarms.firstOrNull() ?: emptyList()
            alarms.forEach { alarm ->
                if (alarm.isEnabled) {
                    scheduler.schedule(alarm, newSettings)
                }
            }
        }
    }

    fun addAlarm(alarm: Alarm) {
        viewModelScope.launch {
            val id = repository.insertAlarm(alarm)
            if (alarm.isEnabled) {
                scheduler.schedule(alarm.copy(id = id.toInt()))
            }
        }
    }

    fun toggleAlarm(alarm: Alarm) {
        viewModelScope.launch {
            val isEnabling = !alarm.isEnabled
            val updated = alarm.copy(
                isEnabled = isEnabling,
                currentSnoozeCount = 0,
            )
            repository.updateAlarm(updated)
            if (updated.isEnabled) {
                scheduler.schedule(updated)
            } else {
                scheduler.cancel(updated)
                stopServiceIfRinging(alarm.id)
            }
        }
    }

    fun updateAlarm(alarm: Alarm) {
        viewModelScope.launch {
            val updated = alarm.copy(currentSnoozeCount = 0)
            repository.updateAlarm(updated)
            if (updated.isEnabled) {
                scheduler.schedule(updated)
            } else {
                scheduler.cancel(updated)
                stopServiceIfRinging(alarm.id)
            }
        }
    }

    fun deleteAlarm(alarm: Alarm) {
        viewModelScope.launch {
            repository.deleteAlarm(alarm)
            scheduler.cancel(alarm)
            stopServiceIfRinging(alarm.id)
        }
    }

    private fun stopServiceIfRinging(alarmId: Int) {
        if (AlarmService.activeAlarmId.value == alarmId) {
            val app = getApplication<Application>()
            app.stopService(Intent(app, AlarmService::class.java))
        }
    }
}
