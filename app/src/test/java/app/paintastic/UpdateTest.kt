package app.paintastic

import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.paintastic.data.AvailableUpdate
import app.paintastic.data.EntryStore
import app.paintastic.data.UpdateChecker
import app.paintastic.data.UpdateChecker.Companion.isNewer
import app.paintastic.ui.PaintasticRoot
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.IOException

@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "nb-rNO-w411dp-h891dp-xxhdpi")
class UpdateTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val folder = TemporaryFolder()

    private val prefs get() = RuntimeEnvironment.getApplication().getSharedPreferences("test", Context.MODE_PRIVATE)
    private val page = "https://github.com/Gauteweb/Paintastic/releases/tag/v1.4"
    private fun answer(tag: String, url: String = page) = """{"tag_name":"$tag","html_url":"$url","draft":false,"assets":[{"id":1}]}"""
    private fun checker(current: String = "1.3", enabled: Boolean = true, fetch: () -> String) = UpdateChecker(prefs, enabled, current, fetch)

    @Test fun `sammenligner versjoner som tall`() {
        for ((new, old) in listOf("v1.3" to "1.2", "v1.10" to "1.9", "2.0" to "1.10.4", "v1.2.1" to "1.2")) assertTrue("$new > $old", isNewer(new, old))
        for ((new, old) in listOf("v1.2" to "1.2", "v1.2" to "1.2.0", "v1.1" to "1.2", "v1.9" to "1.10", "" to "1.2")) assertFalse("$new > $old", isNewer(new, old))
    }

    @Test fun `finner ny versjon og husker den uten nett, til den er installert`() = runBlocking {
        val c = checker { answer("v1.4") }
        assertNull(c.update.value)
        c.checkIfDue()
        assertEquals(AvailableUpdate("1.4", page), c.update.value)

        val offline = checker { throw IOException("uten nett") }
        offline.checkIfDue()
        assertEquals("1.4", offline.update.value?.version)
        assertNull(checker(current = "1.4") { "" }.update.value)
    }

    @Test fun `spor hoyst en gang i dognet mens appen er i gang`() = runBlocking {
        var asked = 0
        val c = checker { asked++; answer("v1.3") }
        val day = 24 * 60 * 60 * 1000L
        c.checkIfDue(day * 100); c.checkIfDue(day * 100 + 1000)
        assertEquals(1, asked)
        c.checkIfDue(day * 101 + 1)
        assertEquals(2, asked)
        assertNull(c.update.value)
    }

    @Test fun `taaler rare svar, og spor ikke naar det er slaatt av`() = runBlocking {
        for (text in listOf("", "<html>", "{}", "[]", answer("v9", "https://example.com/x.apk"))) {
            val c = checker { text }
            c.checkIfDue()
            assertNull(text, c.update.value)
        }
        checker(enabled = false) { error("skal ikke spørre") }.checkIfDue()
    }

    @Test fun `varselet vises og aapner utgivelsen`() {
        compose.setContent { PaintasticRoot(EntryStore(folder.root.resolve("e.json")), update = AvailableUpdate("1.4", page)) }
        compose.onNodeWithText("Oppdatering tilgjengelig").assertIsDisplayed()
        compose.waitForIdle()
        captureScreenRoboImage("build/screenshots/oppdatering.png")
        compose.onNodeWithText("Oppdatering tilgjengelig").performClick()
        compose.waitForIdle()
        val opened = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, opened.action)
        assertEquals(page, opened.dataString)
    }
}
