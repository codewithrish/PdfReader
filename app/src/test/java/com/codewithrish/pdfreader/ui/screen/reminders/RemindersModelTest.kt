package com.codewithrish.pdfreader.ui.screen.reminders

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class RemindersModelTest {
    private val utc = ZoneOffset.UTC

    @Test
    fun monthlyRemindersRetainTheChosenDayAfterShortMonths() {
        val start = time("2027-01-31T09:00")
        val january = Reminder(title = "Rent").withSchedule(start, RepeatRule.MONTHLY, utc)
        val february = january.markDone(start, utc)
        val march = february.markDone(time("2027-02-28T09:00"), utc)
        assertEquals(time("2027-02-28T09:00"), february.dueAt)
        assertEquals(time("2027-03-31T09:00"), march.dueAt)
        assertNull(march.completedAt)
    }

    @Test
    fun repeatingCompletionSkipsMissedOccurrencesAndResetsSubtasks() {
        val start = time("2027-01-01T09:00")
        val reminder = Reminder(steps = listOf(ReminderStep(title = "Read", complete = true)))
            .withSchedule(start, RepeatRule.WEEKLY, utc)
            .copy(snoozedUntil = time("2027-03-01T12:00"))
        val updated = reminder.markDone(time("2027-03-12T15:00"), utc)
        assertEquals(time("2027-03-19T09:00"), updated.dueAt)
        assertNull(updated.snoozedUntil)
        assertFalse(updated.steps.single().complete)
    }

    @Test
    fun daylightSavingAdjustmentDoesNotChangeSubsequentLocalTime() {
        val zone = ZoneId.of("America/New_York")
        val start = time("2027-03-13T02:30", zone)
        val sunday = Reminder().withSchedule(start, RepeatRule.DAILY, zone).markDone(start, zone)
        assertEquals(time("2027-03-14T03:30", zone), sunday.dueAt)
        val monday = sunday.markDone(time("2027-03-14T03:30", zone), zone)
        assertEquals(time("2027-03-15T02:30", zone), monday.dueAt)
    }

    @Test
    fun smartViewsCountOverdueAndExcludeCompletedOrDeletedTasks() {
        val day = LocalDate.parse("2027-04-19")
        val reminder = Reminder(title = "Review", tags = listOf("Work"), flagged = true, dueAt = time("2027-04-18T10:00"))
        assertTrue(ReminderView.TODAY.accepts(reminder, day, utc))
        assertTrue(ReminderView.SCHEDULED.accepts(reminder, day, utc))
        assertTrue(ReminderView.FLAGGED.accepts(reminder, day, utc))
        assertTrue(reminder.matches("work"))
        val completed = reminder.markDone(time("2027-04-19T10:00"), utc)
        assertFalse(ReminderView.TODAY.accepts(completed, day, utc))
        assertTrue(ReminderView.COMPLETED.accepts(completed, day, utc))
        val deleted = completed.copy(deletedAt = time("2027-04-19T10:01"))
        assertFalse(ReminderView.COMPLETED.accepts(deleted, day, utc))
        assertTrue(ReminderView.DELETED.accepts(deleted, day, utc))
        assertEquals(deleted, Json.decodeFromString<Reminder>(Json.encodeToString(deleted)))
    }

    private fun time(text: String, zone: ZoneId = utc) =
        LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()
}
