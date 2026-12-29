package com.wakeupalarm.android.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.res.stringResource
import com.wakeupalarm.android.R
import com.wakeupalarm.android.util.NextAlarmInfo
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.time.Duration.Companion.seconds

private val TimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val MonthDayFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM dd")

@Composable
fun rememberCurrentDateTime(): State<LocalDateTime> {
    return produceState(initialValue = LocalDateTime.now()) {
        while (true) {
            val now = LocalDateTime.now()
            value = now
            val secondsUntilNextMinute = (60 - now.second).coerceAtLeast(1)
            delay(secondsUntilNextMinute.seconds)
        }
    }
}

@Composable
fun formatNextAlarmInfo(
    info: NextAlarmInfo,
    now: LocalDateTime = LocalDateTime.now(),
): String {
    val target = info.targetDateTime
    val timeFormatted = target.format(TimeFormatter)

    val dayText = when (target.toLocalDate()) {
        now.toLocalDate() -> stringResource(R.string.day_today)
        now.toLocalDate().plusDays(1) -> stringResource(R.string.day_tomorrow)
        else -> {
            val dayOfWeek = target.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
            "$dayOfWeek, ${target.format(MonthDayFormatter)}"
        }
    }

    val totalMinutes = info.totalMinutesUntil
    val hours = totalMinutes / 60
    val mins = totalMinutes % 60

    val remainingText = when {
        hours >= 48 -> stringResource(R.string.remaining_days, hours / 24)
        hours >= 24 -> stringResource(R.string.remaining_day_single)
        hours > 0 && mins > 0 -> stringResource(R.string.remaining_hours_mins, hours, mins)
        hours > 0 -> stringResource(R.string.remaining_hours, hours)
        mins > 0 -> stringResource(R.string.remaining_mins, mins)
        else -> stringResource(R.string.remaining_less_than_min)
    }

    return stringResource(R.string.next_alarm_format, dayText, timeFormatted, remainingText)
}
