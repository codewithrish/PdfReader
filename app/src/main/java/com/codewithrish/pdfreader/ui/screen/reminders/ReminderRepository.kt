package com.codewithrish.pdfreader.ui.screen.reminders

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.dataStoreFile
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private object ReminderSerializer : Serializer<ReminderData> {
    override val defaultValue = ReminderData()

    override suspend fun readFrom(input: InputStream): ReminderData = try {
        Json.decodeFromString(input.readBytes().decodeToString())
    } catch (error: SerializationException) {
        throw CorruptionException("Could not read reminders.", error)
    }

    override suspend fun writeTo(t: ReminderData, output: OutputStream) {
        output.write(Json.encodeToString(t).encodeToByteArray())
    }
}

@Singleton
internal class ReminderRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val alarms: ReminderAlarms,
) {
    private val store = DataStoreFactory.create(ReminderSerializer) { context.dataStoreFile("reminders.json") }
    private val mutex = Mutex()
    val data = store.data

    suspend fun save(reminder: Reminder): Boolean = update(reminder.id) { old, data ->
        val listId = reminder.listId.takeIf { id -> data.lists.any { it.id == id } } ?: InboxId
        val updated = reminder.copy(listId = listId, completedAt = old?.completedAt, deletedAt = old?.deletedAt)
        if (old != null && old.dueAt == updated.dueAt && old.repeat == updated.repeat) {
            updated.copy(notifiedAt = old.notifiedAt, snoozedUntil = old.snoozedUntil)
        } else {
            updated.copy(notifiedAt = null, snoozedUntil = null)
        }
    }

    suspend fun toggleDone(id: String, expectedAlert: Long? = null): Boolean = update(id) { old, _ ->
        when {
            old == null || old.deletedAt != null || (expectedAlert != null && (!old.active || old.alertAt != expectedAlert)) -> old
            old.completedAt != null -> old.copy(completedAt = null, notifiedAt = old.alertAt)
            else -> old.markDone(System.currentTimeMillis())
        }
    }

    suspend fun flag(id: String): Boolean = update(id) { old, _ -> old?.copy(flagged = !old.flagged) }

    suspend fun snooze(id: String, expectedAlert: Long? = null): Boolean = update(id) { old, _ ->
        if (old?.active == true && old.alertAt != null && (expectedAlert == null || old.alertAt == expectedAlert)) {
            old.copy(snoozedUntil = System.currentTimeMillis() + 10 * 60_000, notifiedAt = null)
        } else old
    }

    suspend fun trash(id: String): Boolean = update(id) { old, _ ->
        old?.copy(deletedAt = System.currentTimeMillis(), snoozedUntil = null)
    }

    suspend fun recover(id: String): Boolean = update(id) { old, _ ->
        old?.copy(deletedAt = null)
    }

    suspend fun remove(id: String): Boolean = update(id) { old, _ -> old?.takeIf { it.deletedAt == null } }

    suspend fun saveList(list: ReminderList) {
        store.updateData { data ->
            val current = data.lists.find { it.id == list.id }
            data.copy(lists = if (current == null) data.lists + list else data.lists.map { if (it.id == list.id) list else it })
        }
    }

    suspend fun removeList(id: String) {
        store.updateData { data ->
            data.copy(
                lists = data.lists.filterNot { it.id == id },
                reminders = data.reminders.map { if (it.listId == id) it.copy(listId = InboxId) else it },
            )
        }
    }

    suspend fun reschedule() = mutex.withLock {
        store.data.first().reminders.forEach(alarms::schedule)
    }

    suspend fun deliver(id: String, expectedAlert: Long) = mutex.withLock {
        val reminder = store.data.first().reminders.firstOrNull { it.id == id } ?: return@withLock
        if (!reminder.active || reminder.alertAt != expectedAlert || reminder.notifiedAt == expectedAlert) return@withLock
        if (expectedAlert > System.currentTimeMillis()) {
            alarms.schedule(reminder)
        } else if (alarms.notify(reminder, expectedAlert)) {
            store.updateData { data ->
                data.copy(reminders = data.reminders.map {
                    if (it.id == id) it.copy(notifiedAt = expectedAlert) else it
                })
            }
        }
    }

    private suspend fun update(id: String, transform: (Reminder?, ReminderData) -> Reminder?): Boolean = mutex.withLock {
        var before: Reminder? = null
        var after: Reminder? = null
        store.updateData { data ->
            before = data.reminders.firstOrNull { it.id == id }
            after = transform(before, data)
            if (before == after) data else data.replace(before, after)
        }
        if (before == after) return@withLock false
        if (before?.active != after?.active || before?.alertAt != after?.alertAt || before?.title != after?.title) {
            alarms.dismiss(id)
            val updated = after
            if (updated == null) alarms.cancel(id) else alarms.schedule(updated)
        }
        true
    }

    private fun ReminderData.replace(old: Reminder?, updated: Reminder?): ReminderData =
        copy(reminders = when {
            old == null && updated != null -> reminders + updated
            updated == null -> reminders.filterNot { it.id == old?.id }
            else -> reminders.map { if (it.id == old?.id) updated else it }
        })
}
