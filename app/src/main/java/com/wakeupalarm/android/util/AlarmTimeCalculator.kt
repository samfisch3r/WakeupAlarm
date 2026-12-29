package com.wakeupalarm.android.util

import com.wakeupalarm.android.data.Alarm
import com.wakeupalarm.android.data.Settings
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

data class NextAlarmInfo(
    val targetDateTime: LocalDateTime,
    val totalMinutesUntil: Long,
)

object AlarmTimeCalculator {

    /**
     * Converts a Material 3 DatePicker UTC-midnight epoch millisecond timestamp
     * into a calendar [LocalDate] without local timezone shifting.
     */
    fun utcMillisToLocalDate(utcMillis: Long): LocalDate {
        return Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()
    }

    /**
     * Returns true if vacation mode is active with a valid start..end date range
     * and [date] falls inclusively within it.
     */
    fun isDateInVacation(date: LocalDate, settings: Settings): Boolean {
        if (!settings.vacationModeEnabled) return false
        val startMillis = settings.vacationStartDate ?: return false
        val endMillis = settings.vacationEndDate ?: return false
        val startDate = utcMillisToLocalDate(startMillis)
        val endDate = utcMillisToLocalDate(endMillis)
        if (endDate.isBefore(startDate)) return false
        return !date.isBefore(startDate) && !date.isAfter(endDate)
    }

    /**
     * Calculates the next local trigger date/time for [alarm] relative to [now],
     * respecting repeat days and vacation mode.
     *
     * Returns `null` if [alarm] is a one-time alarm whose trigger date falls within
     * an active vacation period.
     */
    fun calculateNextTriggerTime(
        alarm: Alarm,
        settings: Settings,
        now: LocalDateTime = LocalDateTime.now(),
    ): LocalDateTime? {
        val alarmLocalTime = LocalTime.of(alarm.hour, alarm.minute)
        var target = LocalDateTime.of(now.toLocalDate(), alarmLocalTime)

        if (!target.isAfter(now)) {
            target = target.plusDays(1)
        }

        if (alarm.repeatDays.isNotEmpty()) {
            target = findNextRepeatDay(target, alarm.repeatDays)
            if (isDateInVacation(target.toLocalDate(), settings)) {
                val endDate = utcMillisToLocalDate(settings.vacationEndDate!!)
                target = findNextRepeatDay(
                    LocalDateTime.of(endDate.plusDays(1), alarmLocalTime),
                    alarm.repeatDays,
                )
            }
        } else if (isDateInVacation(target.toLocalDate(), settings)) {
            return null
        }

        return target
    }

    /**
     * Finds the soonest upcoming [NextAlarmInfo] among enabled [alarms].
     */
    fun calculateNextAlarmInfo(
        alarms: List<Alarm>,
        settings: Settings,
        now: LocalDateTime = LocalDateTime.now(),
    ): NextAlarmInfo? {
        val nextTarget = alarms
            .asSequence()
            .filter { it.isEnabled }
            .mapNotNull { calculateNextTriggerTime(it, settings, now) }
            .minOrNull()
            ?: return null

        val totalMinutes = Duration.between(now, nextTarget).toMinutes().coerceAtLeast(0L)
        return NextAlarmInfo(
            targetDateTime = nextTarget,
            totalMinutesUntil = totalMinutes,
        )
    }

    /**
     * Advances [startTime] by whole days until its day of week is in [repeatDays]
     * (1 = Monday .. 7 = Sunday, matching [java.time.DayOfWeek.getValue]).
     */
    fun findNextRepeatDay(startTime: LocalDateTime, repeatDays: Set<Int>): LocalDateTime {
        val validDays = repeatDays.filter { it in 1..7 }.toSet()
        if (validDays.isEmpty()) return startTime

        var current = startTime
        repeat(7) {
            if (current.dayOfWeek.value in validDays) return current
            current = current.plusDays(1)
        }
        return current
    }
}
