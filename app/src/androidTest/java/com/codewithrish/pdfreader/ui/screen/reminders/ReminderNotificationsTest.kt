package com.codewithrish.pdfreader.ui.screen.reminders

import android.app.NotificationManager
import android.service.notification.StatusBarNotification
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.codewithrish.pdfreader.MainActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReminderNotificationsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun timedNotificationOpensTheMatchingReminderAndItsActionsUpdateStoredState() {
        val app = compose.activity
        val alarms = ReminderAlarms(app.applicationContext)
        assumeTrue("Precise alerts and notifications must be enabled on the test emulator.", alarms.canUseExact() && alarms.notificationsEnabled())
        val repository = app.reminderRepository
        val manager = app.getSystemService(NotificationManager::class.java)
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Reminders")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Reminders").performClick()
        compose.onNodeWithText("Search reminders").assertIsDisplayed()
        val due = System.currentTimeMillis() + 7_000
        val snooze = Reminder(title = "QA reminder to snooze", dueAt = due)
        val complete = Reminder(title = "QA reminder to complete", dueAt = due)
        try {
            runBlocking {
                repository.save(snooze)
                repository.save(complete)
            }
            val snoozeAlert = awaitNotification(manager, snooze.id)
            val doneAlert = awaitNotification(manager, complete.id)

            compose.runOnIdle { snoozeAlert.notification.contentIntent.send() }
            compose.waitUntil(15_000) {
                compose.onAllNodes(hasText("Edit reminder")).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText(snooze.title).assertIsDisplayed()
            compose.onNodeWithText(complete.title).assertDoesNotExist()

            val snoozeTime = System.currentTimeMillis()
            snoozeAlert.notification.actions.single { it.title.toString() == "Snooze 10 min" }.actionIntent.send()
            doneAlert.notification.actions.single { it.title.toString() == "Done" }.actionIntent.send()
            val state = runBlocking {
                withTimeout(10_000) {
                    repository.data.first { data ->
                        data.reminders.any { it.id == snooze.id && it.snoozedUntil != null } &&
                            data.reminders.any { it.id == complete.id && it.completedAt != null }
                    }
                }
            }
            val snoozed = state.reminders.single { it.id == snooze.id }
            val done = state.reminders.single { it.id == complete.id }
            assertTrue(snoozed.active && checkNotNull(snoozed.alertAt) in (snoozeTime + 598_000)..(snoozeTime + 610_000))
            assertFalse(done.active)
            compose.waitUntil(5_000) {
                manager.activeNotifications.none { it.tag == complete.id || it.tag == snooze.id }
            }
        } finally {
            runBlocking {
                for (fixture in listOf(snooze, complete)) {
                    repository.trash(fixture.id)
                    repository.remove(fixture.id)
                }
            }
        }
    }

    private fun awaitNotification(manager: NotificationManager, id: String): StatusBarNotification = runBlocking {
        withTimeout(35_000) {
            var result = manager.activeNotifications.firstOrNull { it.tag == id }
            while (result == null) {
                delay(250)
                result = manager.activeNotifications.firstOrNull { it.tag == id }
            }
            result
        }
    }
}
