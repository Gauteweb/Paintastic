package app.paintastic

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.paintastic.data.PainEntry
import app.paintastic.data.Settings
import app.paintastic.data.Symptom
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "nb-rNO-w411dp-h891dp-xxhdpi")
class ReminderTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val alarms get() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
    private val notifications get() = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications
    private fun receive(action: String?) = ReminderReceiver().onReceive(app, Intent(action))
    private fun alarmTime() = Instant.ofEpochMilli(alarms.single().triggerAtTime).atZone(ZoneId.systemDefault()).toLocalTime()

    @Test fun `neste paaminnelse er i dag eller i morgen, ogsaa over sommertid`() {
        val oslo = ZoneId.of("Europe/Oslo")
        fun next(now: String, time: String) = Reminder.next(ZonedDateTime.of(java.time.LocalDateTime.parse(now), oslo), LocalTime.parse(time)).toString()
        assertEquals("2026-12-29T20:00+01:00[Europe/Oslo]", next("2026-12-29T19:59", "20:00"))
        assertEquals("2026-12-30T20:00+01:00[Europe/Oslo]", next("2026-12-29T20:00", "20:00"))
        assertEquals("2027-01-01T07:30+01:00[Europe/Oslo]", next("2026-12-31T22:00", "07:30"))
        assertEquals("2027-03-28T20:00+02:00[Europe/Oslo]", next("2027-03-27T21:00", "20:00")) // klokken stilles natten imellom
    }

    @Test fun `slaas paa i innstillingene og gir varsel hver dag`() {
        assertTrue(alarms.isEmpty())
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        compose.onNodeWithContentDescription("Innstillinger").performClick()
        compose.onNode(hasText("Minn meg på å registrere") and isToggleable()).performScrollTo().assertIsOff().performClick()
        compose.onNodeWithText("Klokken 20:00").performScrollTo().performClick()
        compose.onNodeWithText("Påminnelse klokken").assertIsDisplayed()
        compose.onNodeWithText("OK").performClick()
        compose.onNodeWithText("Utviklet av Gaute Holmin").performScrollTo()
        compose.waitForIdle()
        captureScreenRoboImage("build/screenshots/paaminnelse.png")
        assertTrue(alarms.isEmpty()) // gjelder først når man lagrer
        compose.onNodeWithText("Lagre").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(LocalTime.of(20, 0), alarmTime())

        receive(null)
        val n = notifications.single()
        assertEquals("Har du hatt vondt i dag?", n.extras.getString("android.title"))
        assertEquals(LocalTime.of(20, 0), alarmTime()) // neste dag er satt opp

        // En dag som alt er registrert, gir ikke noe nytt varsel, men neste dag er fortsatt satt opp
        app.getSystemService(NotificationManager::class.java).cancelAll()
        val entry = PainEntry(java.time.LocalDate.now(), LocalTime.of(1, 0), LocalTime.of(2, 0), setOf(Symptom.HEAD))
        compose.runOnIdle { (app as PaintasticApp).store.add(entry) }
        receive(null)
        assertTrue(notifications.isEmpty())
        assertEquals(LocalTime.of(20, 0), alarmTime())

        // Slå av igjen
        compose.onNodeWithContentDescription("Innstillinger").performClick()
        compose.onNode(hasText("Minn meg på å registrere") and isToggleable()).performScrollTo().performClick()
        compose.onNodeWithText("Lagre").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(alarms.isEmpty())
    }

    @Test fun `settes opp igjen etter omstart uten aa varsle`() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Settings.reminderOn = true
        Settings.reminderTime = LocalTime.of(7, 15)
        for (action in listOf(Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED)) receive(action)
        assertEquals(LocalTime.of(7, 15), alarmTime())
        assertTrue(notifications.isEmpty())
        val receivers = app.packageManager.queryBroadcastReceivers(Intent(Intent.ACTION_BOOT_COMPLETED).setPackage(app.packageName), 0)
        assertEquals(1, receivers.size)
    }

    @Test fun `sier fra naar telefonen ikke tillater varsler`() {
        shadowOf(app.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(false)
        compose.onNodeWithContentDescription("Innstillinger").performClick()
        compose.onNode(hasText("Minn meg på å registrere") and isToggleable()).performScrollTo().performClick()
        compose.onNodeWithText("Åpne varselinnstillinger").performScrollTo().assertIsDisplayed()
        Settings.reminderOn = true
        receive(null) // skal ikke krasje
        assertTrue(notifications.isEmpty())
    }
}
