package com.wakeupalarm.android.ui.components

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.provider.OpenableColumns
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.wakeupalarm.android.R
import com.wakeupalarm.android.data.Settings
import com.wakeupalarm.android.util.AlarmTimeCalculator
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val VacationDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM dd, yyyy")

@Composable
fun SettingsDialog(
    settings: Settings,
    pickedMusicUri: String?,
    onConsumePickedMusic: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (Settings) -> Unit,
    onPickMusic: () -> Unit,
) {
    val context = LocalContext.current
    var snoozeMinutes by remember { mutableIntStateOf(settings.defaultSnoozeMinutes) }
    var maxSnoozes by remember { mutableIntStateOf(settings.defaultMaxSnoozes) }
    var gradualIncreaseSeconds by remember { mutableIntStateOf(settings.gradualIncreaseSeconds) }
    val startVolumeState = remember {
        SliderState(
            value = settings.startVolume.toFloat(),
            steps = 99,
            trackRange = 0f..100f,
        )
    }
    val targetVolumeState = remember {
        SliderState(
            value = settings.globalVolume.toFloat(),
            steps = 99,
            trackRange = 0f..100f,
        )
    }
    var globalVibrate by remember { mutableStateOf(settings.globalVibrate) }
    var vacationEnabled by remember { mutableStateOf(settings.vacationModeEnabled) }
    var vacationStart by remember { mutableStateOf(settings.vacationStartDate) }
    var vacationEnd by remember { mutableStateOf(settings.vacationEndDate) }
    var customMusicUri by remember { mutableStateOf(settings.globalMusicUri) }

    LaunchedEffect(pickedMusicUri) {
        if (pickedMusicUri != null) {
            customMusicUri = pickedMusicUri
            onConsumePickedMusic()
        }
    }

    var previewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPreviewPlaying by remember { mutableStateOf(false) }

    fun releasePreviewPlayer() {
        try {
            if (previewPlayer?.isPlaying == true) {
                previewPlayer?.stop()
            }
        } catch (_: IllegalStateException) {
            // Ignore if already stopped or completed.
        }
        try {
            previewPlayer?.release()
        } catch (_: Exception) {
            // Ignore release errors.
        }
        previewPlayer = null
        isPreviewPlaying = false
    }

    val fileName = remember(customMusicUri) {
        getFileNameFromUri(context, customMusicUri)
    }

    DisposableEffect(Unit) {
        onDispose {
            releasePreviewPlayer()
        }
    }

    var activePicker by remember { mutableStateOf<String?>(null) }
    var showStartDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = {
            releasePreviewPlayer()
            onDismiss()
        },
        title = { Text(stringResource(R.string.dialog_global_settings)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.label_start_volume),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = stringResource(R.string.label_volume_percent, startVolumeState.value.roundToInt()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    state = startVolumeState,
                    onValueChange = { newValue ->
                        startVolumeState.value = newValue
                        if (startVolumeState.value > targetVolumeState.value) {
                            targetVolumeState.value = startVolumeState.value
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.label_target_volume),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = stringResource(R.string.label_volume_percent, targetVolumeState.value.roundToInt()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    state = targetVolumeState,
                    onValueChange = { newValue ->
                        targetVolumeState.value = newValue
                        if (targetVolumeState.value < startVolumeState.value) {
                            startVolumeState.value = targetVolumeState.value
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.label_vibrate_on_alarm),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Switch(checked = globalVibrate, onCheckedChange = { globalVibrate = it })
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { activePicker = if (activePicker == "snooze") null else "snooze" }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.label_snooze), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = stringResource(R.string.label_snooze_mins, snoozeMinutes),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.End,
                    )
                }
                if (activePicker == "snooze") {
                    WheelPicker(
                        items = (1..60).toList(),
                        initialValue = snoozeMinutes,
                        onValueChange = { snoozeMinutes = it },
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { activePicker = if (activePicker == "max") null else "max" }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.label_max_snoozes), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = maxSnoozes.toString(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.End,
                    )
                }
                if (activePicker == "max") {
                    WheelPicker(
                        items = (1..20).toList(),
                        initialValue = maxSnoozes,
                        onValueChange = { maxSnoozes = it },
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { activePicker = if (activePicker == "gradual") null else "gradual" }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.label_gradual_increase), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = stringResource(R.string.label_gradual_increase_secs, gradualIncreaseSeconds),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.End,
                    )
                }
                if (activePicker == "gradual") {
                    WheelPicker(
                        items = ((0..300) step 5).toList(),
                        initialValue = gradualIncreaseSeconds,
                        onValueChange = { gradualIncreaseSeconds = it },
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        releasePreviewPlayer()
                        onPickMusic()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (customMusicUri == null) {
                            stringResource(R.string.action_pick_sound)
                        } else {
                            stringResource(R.string.action_change_sound)
                        },
                    )
                }

                val selectedUri = customMusicUri
                if (selectedUri != null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = stringResource(
                                    R.string.label_selected_sound,
                                    fileName ?: stringResource(R.string.label_custom_audio),
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        if (isPreviewPlaying) {
                                            releasePreviewPlayer()
                                        } else {
                                            try {
                                                releasePreviewPlayer()
                                                previewPlayer = MediaPlayer().apply {
                                                    setAudioAttributes(
                                                        AudioAttributes.Builder()
                                                            .setUsage(AudioAttributes.USAGE_MEDIA)
                                                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                                            .build(),
                                                    )
                                                    setDataSource(context, selectedUri.toUri())
                                                    prepare()
                                                    start()
                                                    setOnCompletionListener {
                                                        isPreviewPlaying = false
                                                    }
                                                }
                                                isPreviewPlaying = true
                                            } catch (e: Exception) {
                                                e.printStackTrace()
                                                releasePreviewPlayer()
                                            }
                                        }
                                    },
                                ) {
                                    Text(
                                        if (isPreviewPlaying) {
                                            stringResource(R.string.action_stop_preview)
                                        } else {
                                            stringResource(R.string.action_preview_sound)
                                        },
                                    )
                                }

                                TextButton(
                                    onClick = {
                                        releasePreviewPlayer()
                                        customMusicUri = null
                                    },
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_reset_sound),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(stringResource(R.string.label_vacation_mode), style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = vacationEnabled, onCheckedChange = { vacationEnabled = it })
                }

                if (vacationEnabled) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showStartDatePicker = true },
                            modifier = Modifier.weight(1f),
                        ) {
                            val startText = vacationStart?.let {
                                AlarmTimeCalculator.utcMillisToLocalDate(it).format(VacationDateFormatter)
                            } ?: stringResource(R.string.label_start_date)
                            Text(startText, style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = { showEndDatePicker = true },
                            modifier = Modifier.weight(1f),
                        ) {
                            val endText = vacationEnd?.let {
                                AlarmTimeCalculator.utcMillisToLocalDate(it).format(VacationDateFormatter)
                            } ?: stringResource(R.string.label_end_date)
                            Text(endText, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    releasePreviewPlayer()
                    onConfirm(
                        settings.copy(
                            defaultSnoozeMinutes = snoozeMinutes,
                            defaultMaxSnoozes = maxSnoozes,
                            gradualIncreaseSeconds = gradualIncreaseSeconds,
                            startVolume = startVolumeState.value.roundToInt(),
                            globalVolume = targetVolumeState.value.roundToInt(),
                            globalVibrate = globalVibrate,
                            vacationModeEnabled = vacationEnabled,
                            vacationStartDate = vacationStart,
                            vacationEndDate = vacationEnd,
                            globalMusicUri = customMusicUri,
                        ),
                    )
                },
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    releasePreviewPlayer()
                    onDismiss()
                },
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )

    if (showStartDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = vacationStart)
        DatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selected = datePickerState.selectedDateMillis
                        vacationStart = selected
                        val currentEnd = vacationEnd
                        if (selected != null && (currentEnd == null || currentEnd < selected)) {
                            vacationEnd = selected
                        }
                        showStartDatePicker = false
                    },
                ) {
                    Text(stringResource(R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showStartDatePicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showEndDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = vacationEnd ?: vacationStart)
        DatePickerDialog(
            onDismissRequest = { showEndDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selected = datePickerState.selectedDateMillis
                        vacationEnd = selected
                        val currentStart = vacationStart
                        if (selected != null && (currentStart == null || currentStart > selected)) {
                            vacationStart = selected
                        }
                        showEndDatePicker = false
                    },
                ) {
                    Text(stringResource(R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEndDatePicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

fun getFileNameFromUri(context: Context, uriString: String?): String? {
    if (uriString.isNullOrEmpty()) return null
    val uri = uriString.toUri()
    var fileName: String? = null
    if (uri.scheme == "content") {
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val columnIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (columnIndex != -1) {
                        fileName = cursor.getString(columnIndex)
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
    if (fileName == null) {
        fileName = uri.path?.substringAfterLast('/')
    }
    return fileName
}
