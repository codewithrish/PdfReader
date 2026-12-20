package com.codewithrish.pdfreader.ui.screen.reminders

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlinx.serialization.Serializable

internal const val InboxId = "inbox"

@Serializable
internal enum class RepeatRule(val title: String) {
    NONE("Never"), DAILY("Daily"), WEEKLY("Weekly"), MONTHLY("Monthly")
}

@Serializable
internal data class ReminderStep(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val complete: Boolean = false,
)

@Serializable
internal data class Reminder(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val details: String = "",
    val listId: String = InboxId,
    val tags: List<String> = emptyList(),
    val flagged: Boolean = false,
    val dueAt: Long? = null,
    val repeat: RepeatRule = RepeatRule.NONE,
    val repeatDay: Int? = null,
    val repeatMinute: Int? = null,
    val steps: List<ReminderStep> = emptyList(),
    val completedAt: Long? = null,
    val deletedAt: Long? = null,
    val snoozedUntil: Long? = null,
    val notifiedAt: Long? = null,
) {
    val alertAt get() = snoozedUntil ?: dueAt
    val active get() = completedAt == null && deletedAt == null

    fun matches(query: String): Boolean =
        title.contains(query, ignoreCase = true) || details.contains(query, ignoreCase = true) ||
            tags.any { it.contains(query, ignoreCase = true) } || steps.any { it.title.contains(query, ignoreCase = true) }

    fun withSchedule(time: Long?, rule: RepeatRule, zone: ZoneId = ZoneId.systemDefault()): Reminder {
        if (dueAt == time && repeat == rule) return this
        val due = time?.let { Instant.ofEpochMilli(it).atZone(zone) }
        return copy(
            dueAt = time,
            repeat = if (due == null) RepeatRule.NONE else rule,
            repeatDay = due?.dayOfMonth,
            repeatMinute = due?.let { it.hour * 60 + it.minute },
            snoozedUntil = null,
            notifiedAt = null,
        )
    }

    fun markDone(now: Long, zone: ZoneId = ZoneId.systemDefault()): Reminder {
        val scheduled = dueAt
        if (repeat == RepeatRule.NONE || scheduled == null) {
            return copy(completedAt = now, snoozedUntil = null, notifiedAt = null)
        }
        val first = Instant.ofEpochMilli(scheduled).atZone(zone)
        val start = first.toLocalDate()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val time = repeatMinute?.let { LocalTime.of(it / 60, it % 60) } ?: first.toLocalTime()
        val days = ChronoUnit.DAYS.between(start, today)
        val firstMonth = YearMonth.from(start)
        val currentMonth = YearMonth.from(today)
        val elapsed = when (repeat) {
            RepeatRule.NONE, RepeatRule.DAILY -> days
            RepeatRule.WEEKLY -> days / 7
            RepeatRule.MONTHLY -> ChronoUnit.MONTHS.between(firstMonth, currentMonth)
        }.coerceAtLeast(1L)
        val anchorDay = repeatDay ?: start.dayOfMonth

        fun occurrence(offset: Long): Long {
            val date = when (repeat) {
                RepeatRule.NONE, RepeatRule.DAILY -> start.plusDays(offset)
                RepeatRule.WEEKLY -> start.plusWeeks(offset)
                RepeatRule.MONTHLY -> firstMonth.plusMonths(offset).let { it.atDay(anchorDay.coerceAtMost(it.lengthOfMonth())) }
            }
            return date.atTime(time).atZone(zone).toInstant().toEpochMilli()
        }

        val candidate = occurrence(elapsed)
        return copy(
            dueAt = if (candidate > now) candidate else occurrence(elapsed + 1),
            steps = steps.map { it.copy(complete = false) },
            snoozedUntil = null,
            notifiedAt = null,
        )
    }
}

@Serializable
internal data class ReminderList(val id: String = UUID.randomUUID().toString(), val title: String)

@Serializable
internal data class ReminderData(
    val reminders: List<Reminder> = emptyList(),
    val lists: List<ReminderList> = emptyList(),
) {
    fun listName(id: String) = lists.firstOrNull { it.id == id }?.title ?: "Inbox"
}

internal enum class ReminderView(val title: String) {
    TODAY("Today"), SCHEDULED("Scheduled"), ALL("All"), FLAGGED("Flagged"), COMPLETED("Completed"), DELETED("Recently deleted");

    fun accepts(reminder: Reminder, day: LocalDate, zone: ZoneId): Boolean = when (this) {
        TODAY -> reminder.active && reminder.alertAt?.let {
            Instant.ofEpochMilli(it).atZone(zone).toLocalDate() <= day
        } == true
        SCHEDULED -> reminder.active && reminder.alertAt != null
        ALL -> reminder.active
        FLAGGED -> reminder.active && reminder.flagged
        COMPLETED -> reminder.deletedAt == null && reminder.completedAt != null
        DELETED -> reminder.deletedAt != null
    }
}
