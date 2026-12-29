package com.wakeupalarm.android.util

import com.wakeupalarm.android.data.Alarm
import com.wakeupalarm.android.data.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class AlarmTimeCalculatorTest {

    private fun utcMidnight2026(month: Int, day: Int): Long {
        return LocalDate.of(2026, month, day)
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
    }

    @Test
    fun oneTimeAlarmLaterToday_schedulesToday() {
        val now = LocalDateTime.of(2026, 5, 10, 7, 30) // Sunday
        val alarm = Alarm(id = 1, hour = 8, minute = 0)
        val result = AlarmTimeCalculator.calculateNextTriggerTime(alarm, Settings(), now)

        assertEquals(LocalDateTime.of(2026, 5, 10, 8, 0), result)
    }

    @Test
    fun oneTimeAlarmAlreadyPassedOrEqual_schedulesTomorrow() {
        val now = LocalDateTime.of(2026, 5, 10, 8, 0)
        val alarm = Alarm(id = 1, hour = 8, minute = 0)
        val result = AlarmTimeCalculator.calculateNextTriggerTime(alarm, Settings(), now)

        assertEquals(LocalDateTime.of(2026, 5, 11, 8, 0), result)
    }

    @Test
    fun repeatingAlarm_advancesToNextMatchingWeekday() {
        // 2026-05-10 is Sunday (dayOfWeek = 7). Repeat on Wed (3) and Fri (5).
        val now = LocalDateTime.of(2026, 5, 10, 9, 0)
        val alarm = Alarm(id = 1, hour = 7, minute = 0, repeatDays = setOf(3, 5))
        val result = AlarmTimeCalculator.calculateNextTriggerTime(alarm, Settings(), now)

        // Next Wednesday is 2026-05-13
        assertEquals(LocalDateTime.of(2026, 5, 13, 7, 0), result)
    }

    @Test
    fun repeatingAlarmDuringVacation_skipsToFirstMatchingDayAfterVacation() {
        // 2026-05-11 is Monday (1). Vacation covers Mon May 11 .. Fri May 15.
        val now = LocalDateTime.of(2026, 5, 10, 22, 0)
        val settings = Settings(
            vacationModeEnabled = true,
            vacationStartDate = utcMidnight2026(5, 11),
            vacationEndDate = utcMidnight2026(5, 15),
        )
        // Weekday alarm (Mon-Fri)
        val alarm = Alarm(id = 1, hour = 7, minute = 0, repeatDays = setOf(1, 2, 3, 4, 5))
        val result = AlarmTimeCalculator.calculateNextTriggerTime(alarm, settings, now)

        // Next weekday after Fri May 15 is Mon May 18
        assertEquals(LocalDateTime.of(2026, 5, 18, 7, 0), result)
    }

    @Test
    fun oneTimeAlarmDuringVacation_returnsNull() {
        val now = LocalDateTime.of(2026, 5, 10, 22, 0)
        val settings = Settings(
            vacationModeEnabled = true,
            vacationStartDate = utcMidnight2026(5, 11),
            vacationEndDate = utcMidnight2026(5, 15),
        )
        val alarm = Alarm(id = 1, hour = 7, minute = 0)
        val result = AlarmTimeCalculator.calculateNextTriggerTime(alarm, settings, now)

        assertNull(result)
    }

    @Test
    fun vacationWithMissingStartOrEndDate_isNotActive() {
        val date = LocalDate.of(2026, 5, 12)
        val missingStart = Settings(
            vacationModeEnabled = true,
            vacationStartDate = null,
            vacationEndDate = utcMidnight2026(5, 15),
        )
        val missingEnd = Settings(
            vacationModeEnabled = true,
            vacationStartDate = utcMidnight2026(5, 11),
            vacationEndDate = null,
        )
        val invertedRange = Settings(
            vacationModeEnabled = true,
            vacationStartDate = utcMidnight2026(5, 15),
            vacationEndDate = utcMidnight2026(5, 11),
        )

        assertFalse(AlarmTimeCalculator.isDateInVacation(date, missingStart))
        assertFalse(AlarmTimeCalculator.isDateInVacation(date, missingEnd))
        assertFalse(AlarmTimeCalculator.isDateInVacation(date, invertedRange))
    }

    @Test
    fun utcMillisToLocalDate_preservesCalendarDate() {
        val millis = utcMidnight2026(12, 29)
        assertEquals(LocalDate.of(2026, 12, 29), AlarmTimeCalculator.utcMillisToLocalDate(millis))
        assertTrue(
            AlarmTimeCalculator.isDateInVacation(
                LocalDate.of(2026, 12, 29),
                Settings(
                    vacationModeEnabled = true,
                    vacationStartDate = millis,
                    vacationEndDate = millis,
                ),
            ),
        )
    }

    @Test
    fun calculateNextAlarmInfo_picksSoonestEnabledAlarm() {
        val now = LocalDateTime.of(2026, 5, 10, 6, 0)
        val alarms = listOf(
            Alarm(id = 1, hour = 9, minute = 0, isEnabled = true),
            Alarm(id = 2, hour = 6, minute = 30, isEnabled = false),
            Alarm(id = 3, hour = 7, minute = 15, isEnabled = true),
        )

        val info = AlarmTimeCalculator.calculateNextAlarmInfo(alarms, Settings(), now)
        assertEquals(LocalDateTime.of(2026, 5, 10, 7, 15), info?.targetDateTime)
        assertEquals(75L, info?.totalMinutesUntil)
    }

    @Test
    fun findNextRepeatDay_ignoresInvalidDayNumbersWithoutLooping() {
        val start = LocalDateTime.of(2026, 5, 10, 8, 0)
        val result = AlarmTimeCalculator.findNextRepeatDay(start, setOf(0, 8, -1))
        assertEquals(start, result)
    }
}
