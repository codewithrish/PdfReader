package com.codewithrish.pdfreader.ui.screen.reminders

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.codewithrish.pdfreader.core.analytics.AnalyticsHelper
import com.codewithrish.pdfreader.core.analytics.GrowthEvent
import com.codewithrish.pdfreader.core.analytics.NonFatal
import com.codewithrish.pdfreader.core.analytics.track
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

@HiltViewModel
internal class RemindersViewModel @Inject constructor(
    private val repository: ReminderRepository,
    private val alarms: ReminderAlarms,
    private val analytics: AnalyticsHelper,
) : ViewModel() {
    private val state = MutableStateFlow<ReminderData?>(null)
    val data = state.asStateFlow()
    private val feedback = MutableStateFlow<String?>(null)
    val messages = feedback.asStateFlow()
    private val working = MutableStateFlow(false)
    val busy = working.asStateFlow()

    init {
        viewModelScope.launch {
            repository.data.catch { error ->
                NonFatal.report("reminders_read", error)
                notice("Couldn’t load reminders.")
            }.collect { state.value = it }
        }
    }

    fun exactAllowed() = alarms.canUseExact()
    fun notificationsAllowed() = alarms.notificationsEnabled()

    fun refresh() {
        viewModelScope.launch {
            safely("reminders_reschedule", "Couldn’t schedule reminder alerts.") { repository.reschedule() }
        }
    }

    fun save(reminder: Reminder, isNew: Boolean, afterSave: () -> Unit) =
        mutate("reminder_save", "Couldn’t save the reminder.") {
            if (repository.save(reminder) && isNew) analytics.track(GrowthEvent.REMINDER_CREATE)
            afterSave()
        }

    fun complete(reminder: Reminder) = mutate("reminder_complete", "Couldn’t update the reminder.") {
        if (repository.toggleDone(reminder.id) && reminder.active) {
            analytics.track(GrowthEvent.REMINDER_COMPLETE)
            if (reminder.repeat != RepeatRule.NONE) notice("Next occurrence scheduled.")
        }
    }

    fun snooze(reminder: Reminder) = mutate("reminder_snooze", "Couldn’t snooze the reminder.") {
        if (repository.snooze(reminder.id)) {
            analytics.track(GrowthEvent.REMINDER_SNOOZE)
            notice("Snoozed for 10 minutes.")
        }
    }

    fun flag(reminder: Reminder) = mutate("reminder_flag", "Couldn’t update the flag.") { repository.flag(reminder.id) }

    fun trash(reminder: Reminder, after: () -> Unit) = mutate("reminder_trash", "Couldn’t delete the reminder.") {
        repository.trash(reminder.id)
        after()
    }

    fun recover(reminder: Reminder) = mutate("reminder_recover", "Couldn’t recover the reminder.") { repository.recover(reminder.id) }

    fun remove(reminder: Reminder) = mutate("reminder_remove", "Couldn’t remove the reminder.") { repository.remove(reminder.id) }

    fun saveList(list: ReminderList, after: () -> Unit) = mutate("reminder_list_save", "Couldn’t save the list.") {
        repository.saveList(list)
        after()
    }

    fun removeList(id: String, after: () -> Unit) = mutate("reminder_list_remove", "Couldn’t delete the list.") {
        repository.removeList(id)
        after()
    }

    fun notice(text: String) { feedback.value = text }

    fun clearNotice(text: String) { if (feedback.value == text) feedback.value = null }

    private fun mutate(operation: String, fallback: String, action: suspend () -> Unit) {
        if (!working.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                safely(operation, fallback, action)
            } finally {
                working.value = false
            }
        }
    }

    private suspend fun safely(operation: String, fallback: String, action: suspend () -> Unit) {
        try {
            action()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            NonFatal.report(operation, error)
            notice(fallback)
        }
    }
}
