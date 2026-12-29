package app.paintastic

import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.paintastic.data.PainEntry
import app.paintastic.data.Symptom
import app.paintastic.ui.appLocaleFor
import app.paintastic.ui.dayText
import app.paintastic.ui.shortText
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalTime

/** Starter hele appen med ulike språk på telefonen. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class LanguageTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String) {
        compose.waitForIdle()
        captureScreenRoboImage("build/screenshots/$name.png")
    }

    /** Skjemaet foreslår den siste timen, så rett etter midnatt er det dagen før. */
    private fun suggestedDay() = java.time.LocalDateTime.now().minusHours(1).toLocalDate()

    private fun english() {
        val store = (compose.activity.application as PaintasticApp).store
        compose.runOnIdle { store.add(PainEntry(LocalDate.now(), LocalTime.of(8, 0), LocalTime.of(9, 30), setOf(Symptom.HEAD, Symptom.STOMACH))) }
        compose.onNodeWithText("What hurts?").assertIsDisplayed()
        shot("en-log")
        compose.onNodeWithText(suggestedDay().dayText(java.util.Locale.UK)).performClick()
        shot("en-date")
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Week").performClick()
        compose.onNodeWithText("Mon").assertDoesNotExist() // tegnes i grafen, ikke som tekst
        shot("en-week")
        compose.onNodeWithText("Analysis").performClick()
        compose.onNodeWithText("You had pain on 1 of 1 days.").assertIsDisplayed()
        shot("en-analysis")
        compose.onNodeWithContentDescription("Settings").performClick()
        compose.onNodeWithText("Version ${BuildConfig.VERSION_NAME}").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Developed by Gaute Holmin").performScrollTo().assertIsDisplayed()
        shot("en-settings")
        compose.onNodeWithText("Developed by Gaute Holmin").performClick()
        compose.waitForIdle()
        assertEquals("https://github.com/Gauteweb/Paintastic", shadowOf(compose.activity).nextStartedActivity.dataString)
    }

    @Test @Config(qualifiers = "en-rUS-w411dp-h891dp-xxhdpi") fun `engelsk telefon gir engelsk`() = english()

    @Test @Config(qualifiers = "de-rDE-w411dp-h891dp-xxhdpi") fun `tysk telefon gir engelsk`() = english()

    @Test @Config(qualifiers = "nn-rNO-w411dp-h891dp-xxhdpi") fun `nynorsk telefon gir norsk`() {
        compose.onNodeWithText("Hva slags vondt?").assertIsDisplayed()
        compose.onNodeWithText(suggestedDay().dayText(java.util.Locale.forLanguageTag("nb-NO"))).assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w411dp-h891dp-xxhdpi") fun `forstespraaket bestemmer`() {
        fun locale(tags: String) = appLocaleFor(Configuration().apply { setLocales(LocaleList.forLanguageTags(tags)) }).toLanguageTag()
        assertEquals("nb-NO", locale("nb-NO,en-US"))
        assertEquals("nb-NO", locale("no,en-US"))
        assertEquals("en-GB", locale("de-DE,nb-NO"))
        assertEquals("en-GB", locale("sv-SE"))
        val day = LocalDate.parse("2026-12-29")
        assertEquals("Tuesday 29 December", day.dayText(java.util.Locale.UK))
        assertEquals("29 Dec", day.shortText(java.util.Locale.UK))
        assertEquals("Tirsdag 29. desember", day.dayText(java.util.Locale.forLanguageTag("nb-NO")))
    }
}
