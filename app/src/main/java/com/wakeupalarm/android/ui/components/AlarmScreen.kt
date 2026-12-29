package com.wakeupalarm.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wakeupalarm.android.R
import com.wakeupalarm.android.data.Alarm

@Composable
fun AlarmScreen(
    alarm: Alarm?,
    nextAlarmText: String? = null,
    maxSnoozes: Int,
    onDismiss: () -> Unit,
    onSnooze: () -> Unit,
) {
    val canSnooze = alarm?.let { it.currentSnoozeCount < maxSnoozes } ?: true
    val snoozeCount = alarm?.currentSnoozeCount ?: 0

    val contentColor = if (canSnooze) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(0.88f)
                .fillMaxWidth()
                .then(
                    if (canSnooze) Modifier.clickable { onSnooze() } else Modifier,
                )
                .background(
                    if (canSnooze) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                )
                .statusBarsPadding()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = if (canSnooze) {
                        stringResource(R.string.btn_snooze)
                    } else {
                        stringResource(R.string.label_no_more_snoozes)
                    },
                    style = MaterialTheme.typography.displayLarge,
                    textAlign = TextAlign.Center,
                    color = if (canSnooze) contentColor else MaterialTheme.colorScheme.error,
                )
                if (canSnooze) {
                    Text(
                        text = stringResource(R.string.label_snooze_count, snoozeCount, maxSnoozes),
                        style = MaterialTheme.typography.bodyLarge,
                        color = contentColor.copy(alpha = 0.7f),
                    )
                    Text(
                        text = stringResource(R.string.label_tap_to_snooze),
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.5f),
                    )
                }

                if (!nextAlarmText.isNullOrEmpty()) {
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        text = stringResource(R.string.label_next_alarm_prefix, nextAlarmText),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = contentColor.copy(alpha = 0.8f),
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(0.12f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .clickable { onDismiss() }
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.btn_dismiss),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}
