package com.wakeupalarm.android

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.wakeupalarm.android.data.Alarm
import com.wakeupalarm.android.ui.AlarmViewModel
import com.wakeupalarm.android.ui.components.AlarmListScreen
import com.wakeupalarm.android.ui.theme.WakeupAlarmTheme

class MainActivity : ComponentActivity() {
    @SuppressLint("BatteryLife")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            WakeupAlarmTheme {
                val viewModel: AlarmViewModel = viewModel()
                val alarms by viewModel.allAlarms.collectAsStateWithLifecycle()
                val settings by viewModel.settings.collectAsStateWithLifecycle()

                var showBatteryDialog by rememberSaveable { mutableStateOf(value = false) }
                var batteryPromptDismissed by rememberSaveable { mutableStateOf(value = false) }
                var showAlarmPermissionDialog by rememberSaveable { mutableStateOf(value = false) }
                var alarmPermissionDismissed by rememberSaveable { mutableStateOf(value = false) }
                var pickedMusicUri by rememberSaveable { mutableStateOf<String?>(null) }

                val lifecycleOwner = LocalLifecycleOwner.current
                val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsStateWithLifecycle()

                LaunchedEffect(lifecycleState) {
                    if (lifecycleState == Lifecycle.State.RESUMED) {
                        val pm = getSystemService(PowerManager::class.java)
                        showBatteryDialog = !batteryPromptDismissed &&
                            (pm != null) &&
                            (!pm.isIgnoringBatteryOptimizations(packageName))

                        val alarmManager = getSystemService(AlarmManager::class.java)
                        showAlarmPermissionDialog = !alarmPermissionDismissed &&
                            (alarmManager != null) &&
                            (!alarmManager.canScheduleExactAlarms())
                    }
                }

                if (showBatteryDialog) {
                    AlertDialog(
                        onDismissRequest = {
                            showBatteryDialog = false
                            batteryPromptDismissed = true
                        },
                        title = { Text(stringResource(R.string.dialog_battery_title)) },
                        text = { Text(stringResource(R.string.dialog_battery_message)) },
                        confirmButton = {
                            Button(
                                onClick = {
                                    showBatteryDialog = false
                                    try {
                                        val intent = Intent(
                                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                            "package:$packageName".toUri(),
                                        )
                                        startActivity(intent)
                                    } catch (_: Exception) {
                                        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                        startActivity(intent)
                                    }
                                },
                            ) {
                                Text(stringResource(R.string.action_go_to_settings))
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = {
                                    showBatteryDialog = false
                                    batteryPromptDismissed = true
                                },
                            ) {
                                Text(stringResource(R.string.action_later))
                            }
                        },
                    )
                }

                if (showAlarmPermissionDialog) {
                    AlertDialog(
                        onDismissRequest = {
                            showAlarmPermissionDialog = false
                            alarmPermissionDismissed = true
                        },
                        title = { Text(stringResource(R.string.dialog_alarm_permission_title)) },
                        text = { Text(stringResource(R.string.dialog_alarm_permission_message)) },
                        confirmButton = {
                            Button(
                                onClick = {
                                    showAlarmPermissionDialog = false
                                    val intent = Intent(
                                        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                        "package:$packageName".toUri(),
                                    )
                                    startActivity(intent)
                                },
                            ) {
                                Text(stringResource(R.string.action_grant_permission))
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = {
                                    showAlarmPermissionDialog = false
                                    alarmPermissionDismissed = true
                                },
                            ) {
                                Text(stringResource(R.string.action_later))
                            }
                        },
                    )
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission(),
                ) { }

                LaunchedEffect(Unit) {
                    if (
                        ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.POST_NOTIFICATIONS,
                        ) != PackageManager.PERMISSION_GRANTED
                    ) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }

                val musicPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                ) { uri: Uri? ->
                    uri?.let { selectedUri ->
                        try {
                            contentResolver.takePersistableUriPermission(
                                selectedUri,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION,
                            )
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                        pickedMusicUri = selectedUri.toString()
                    }
                }

                AlarmListScreen(
                    alarms = alarms,
                    settings = settings,
                    pickedMusicUri = pickedMusicUri,
                    onConsumePickedMusic = { pickedMusicUri = null },
                    onAddAlarm = {
                        viewModel.addAlarm(Alarm(hour = 8, minute = 0))
                    },
                    onToggleAlarm = { viewModel.toggleAlarm(it) },
                    onDeleteAlarm = { viewModel.deleteAlarm(it) },
                    onUpdateAlarm = { viewModel.updateAlarm(it) },
                    onPickMusic = {
                        musicPickerLauncher.launch(arrayOf("audio/*", "application/ogg"))
                    },
                    onUpdateSettings = { viewModel.updateSettings(it) },
                )
            }
        }
    }
}
