package app.paintastic

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.click
import androidx.compose.ui.test.percentOffset
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performTextReplacement
import app.paintastic.data.Background
import app.paintastic.data.EntryStore
import app.paintastic.data.Meal
import app.paintastic.data.PainEntry
import app.paintastic.data.Symptom
import app.paintastic.ui.AppTheme
import app.paintastic.ui.PT
import app.paintastic.ui.PaintasticRoot
import app.paintastic.ui.PainColor
import app.paintastic.ui.SymptomColors
import app.paintastic.ui.SymptomNames
import app.paintastic.ui.saveNames
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Går gjennom appen slik brukeren gjør, og tegner skjermbilder til app/build/screenshots. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "nb-rNO-w411dp-h891dp-xxhdpi")
class ScreenTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val tmp = TemporaryFolder()

    private val now = LocalDateTime.parse("2026-12-29T15:20")
    private val store by lazy { EntryStore(File(tmp.root, "entries.json")) }

    @Before fun theme() { PT.choice = AppTheme.PINK_DARK.id; PT.background = null; SymptomNames.load(); SymptomColors.load() }

    private fun show() = compose.setContent { PaintasticRoot(store) { now } }
    private fun shot(name: String) {
        compose.waitForIdle()
        captureScreenRoboImage("build/screenshots/$name.png")
    }

    private fun sample() {
        val all = Symptom.entries
        for (back in listOf(0, 1, 1, 1, 4, 6, 9, 13, 13, 20, 26)) {
            store.add(
                PainEntry(
                    now.toLocalDate().minusDays(back.toLong()), LocalTime.of(8 + back % 5, 0), LocalTime.of(14, 30),
                    if (back % 4 == 1) setOf(all[0], all[2]) else setOf(all[back % 3]),
                ),
            )
        }
    }

    @Test fun `registrerer flere plager og sletter igjen`() {
        show()
        compose.onNodeWithText("Lagre").assertIsNotEnabled()
        compose.onNodeWithText("Hodet").performClick()
        compose.onNodeWithText("Kvalme").performClick()
        compose.onNodeWithText("I går").performClick()
        compose.onNodeWithText("Morgen").performClick()
        // Valgfritt: et nytt trykk fjerner valget
        compose.onNodeWithText("Før måltid").performScrollTo().performClick()
        compose.onNodeWithText("Før måltid").performScrollTo().performClick()
        compose.onNodeWithText("Etter måltid").performScrollTo().performClick()
        compose.onAllNodes(hasSetTextAction())[0].performScrollTo().performTextInput("Spiste pizza sent kvelden før ")
        compose.onNodeWithText("Lagre").performScrollTo()
        shot("registrer")
        compose.onNodeWithText("Lagre").assertIsEnabled().performClick()
        compose.waitForIdle()

        val saved = store.entries.value.single()
        assertEquals(LocalDate.parse("2026-12-28"), saved.date)
        assertEquals(LocalTime.of(6, 0), saved.start)
        assertEquals(LocalTime.of(12, 0), saved.end)
        assertEquals(setOf(Symptom.HEAD, Symptom.NAUSEA), saved.symptoms)
        assertEquals(Meal.AFTER, saved.meal)
        assertEquals("Spiste pizza sent kvelden før", saved.note)
        compose.onNodeWithText("For eksempel hva du spiste").assertExists() // feltet er tømt

        // Historikken er skjult til man ber om den
        fun scrollTo(what: SemanticsMatcher) = compose.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(what)
        scrollTo(hasText("Vis historikk"))
        compose.onNodeWithContentDescription("Slett").assertDoesNotExist()
        shot("historikk-skjult")
        compose.onNodeWithText("Vis historikk").performClick()
        scrollTo(hasContentDescription("Slett"))
        shot("historikk-vist")
        compose.onNodeWithText("Skjul historikk").performClick()
        compose.onNodeWithContentDescription("Slett").assertDoesNotExist()
        compose.onNodeWithText("Vis historikk").performClick()
        scrollTo(hasContentDescription("Slett"))

        compose.onNodeWithContentDescription("Slett").performClick()
        shot("slett")
        compose.onNodeWithText("Slett").performClick()
        compose.waitForIdle()
        assertTrue(store.entries.value.isEmpty())
        compose.onNodeWithText("Ingenting registrert ennå.").assertExists()
    }

    @Test fun `forslaget er den siste timen`() {
        show()
        compose.onNodeWithText("Fra 14:00").assertIsDisplayed().performClick()
        shot("klokke")
        compose.onNodeWithText("Avbryt").performClick()
        compose.onNodeWithText("Tirsdag 29. desember").performClick()
        compose.onNodeWithText("Velg dato").assertIsDisplayed()
        shot("dato")
    }

    @Test fun `rosa uten bakgrunnsbilde er standard`() {
        Robolectric.buildActivity(MainActivity::class.java).setup().use {
            assertEquals(AppTheme.PINK, PT.theme)
            assertEquals(null, PT.background)
        }
        sample(); show()
        compose.onNode(hasText("Hodet") and isToggleable()).performClick()
        shot("rosa-registrer")
        compose.onNodeWithText("Uke").performClick()
        shot("rosa-uke")
        compose.onNodeWithContentDescription("Velg tema").performClick()
        shot("rosa-tema")
    }

    private val defaults = listOf("Hodet", "Vondt i magen", "Kvalme", "", "")

    @Test fun `innstillingene fra start til slutt`() {
        PT.choice = AppTheme.PINK.id
        show()
        box("Kvalme").performClick()
        fun open() = compose.onNodeWithContentDescription("Innstillinger").performClick()
        fun field(i: Int) = compose.onAllNodes(hasSetTextAction())[i]

        open()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(5)
        compose.onNodeWithText("Versjon ${BuildConfig.VERSION_NAME}").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Utviklet av Gaute Holmin").performScrollTo().assertIsDisplayed()
        field(0).performTextReplacement("Migrene")
        compose.onNodeWithText("Avbryt").performClick()
        box("Hodet").assertExists() // avbryt endrer ingenting

        open()
        field(0).performTextReplacement("")
        field(1).performTextReplacement(" Magekrampe ")
        field(3).performTextReplacement("x".repeat(50))
        shot("innstillinger")
        compose.onNodeWithText("Lagre").performClick()
        compose.onAllNodes(isToggleable()).assertCountEquals(4) // tre plager og «bare medisin»
        box("Hodet").assertDoesNotExist()
        box("Magekrampe").assertExists()
        box("x".repeat(30)).assertExists()
        box("Kvalme").assertIsOn() // det som var fylt ut, er beholdt

        open()
        for (i in 0..4) field(i).performTextReplacement(" ")
        compose.onNodeWithText("Minst én plage må ha et navn.").assertExists()
        compose.onNodeWithText("Lagre").assertIsNotEnabled()
    }

    @Test fun `velger farge, og to plager faar aldri samme`() {
        PT.choice = AppTheme.PINK.id
        sample(); show()
        fun open() = compose.onNodeWithContentDescription("Innstillinger").performClick()
        fun pick(from: String, to: String) {
            compose.onNodeWithContentDescription("Velg farge, nå $from").performScrollTo().performClick()
            compose.onNodeWithContentDescription(to).performScrollTo().performClick()
        }
        fun colors() = Symptom.entries.map { SymptomColors[it] }
        val standard = PainColor.entries.take(5)
        assertEquals(standard, colors())

        open()
        pick("oransje", "Rød")
        compose.onNodeWithText("Avbryt").performScrollTo().performClick()
        assertEquals(standard, colors())

        open()
        pick("oransje", "Blå") // bytter med Vondt i magen
        pick("turkis", "Gul")
        compose.onNodeWithContentDescription("Velg farge, nå gul").performClick()
        shot("farger")
        compose.onNodeWithText("Lagre").performScrollTo().performClick()
        val expected = listOf(PainColor.BLUE, PainColor.ORANGE, PainColor.YELLOW, PainColor.VIOLET, PainColor.MAGENTA)
        assertEquals(expected, colors())
        SymptomColors.load() // som etter omstart
        assertEquals(expected, colors())
        compose.onNodeWithText("Uke").performClick()
        shot("farger-uke")
    }

    private fun box(text: String) = compose.onNode(hasText(text) and isToggleable())

    @Test fun `egne navn vises overalt`() {
        sample(); show()
        compose.onNodeWithContentDescription("Innstillinger").assertIsDisplayed()
        compose.onAllNodes(isToggleable()).assertCountEquals(4) // tre plager og «bare medisin»
        compose.runOnIdle { saveNames(listOf(" Migrene ") + defaults.drop(1), defaults) }
        box("Migrene").assertExists()
        compose.runOnIdle { SymptomNames.load() } // som etter omstart
        box("Migrene").assertExists()
        compose.onNodeWithText("Uke").performClick()
        compose.onNodeWithContentDescription("Migrene 3", substring = true).assertExists()
    }

    @Test fun `tomt navn skjuler plagen uten aa slette noe`() {
        sample(); show()
        val before = store.entries.value
        box("Hodet").performClick()
        compose.runOnIdle { saveNames(listOf(" ") + defaults.drop(1), defaults) }
        compose.runOnIdle { SymptomNames.load() }
        box("Hodet").assertDoesNotExist()
        compose.onNodeWithText("Lagre").assertIsNotEnabled() // det avkryssede er skjult
        compose.onNodeWithText("Uke").performClick()
        compose.onNodeWithContentDescription("Mandag 28. desember: Kvalme 3").assertExists()
        compose.onNodeWithText("Vondt 1 av 2 dager").assertExists() // tirsdag hadde bare Hodet
        compose.onNodeWithText("Hodet").assertDoesNotExist()
        compose.onNodeWithText("Analyse").performClick()
        compose.onNodeWithText("Hodet").assertDoesNotExist()
        assertEquals(before, store.entries.value)

        compose.runOnIdle { saveNames(defaults, defaults) }
        compose.onNodeWithText("Uke").performClick()
        compose.onNodeWithText("Vondt 2 av 2 dager").assertExists()
    }

    @Test fun `fem plager kan registreres og vises`() {
        PT.choice = AppTheme.PINK.id
        show()
        compose.runOnIdle { saveNames(defaults.take(3) + listOf("Rygg", "Nakke"), defaults) }
        for (n in listOf("Hodet", "Vondt i magen", "Kvalme", "Rygg", "Nakke")) box(n).performClick()
        shot("fem-registrer")
        compose.onNodeWithText("Lagre").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(Symptom.entries.toSet(), store.entries.value.single().symptoms)
        assertEquals(store.entries.value, EntryStore(File(tmp.root, "entries.json")).entries.value)
        compose.onNodeWithText("Uke").performClick()
        shot("fem-uke")
        PT.choice = AppTheme.DARK.id
        shot("fem-uke-mork")
    }

    @Test fun `analysen er tom uten registreringer`() {
        show()
        compose.onNodeWithText("Analyse").performClick()
        compose.onNodeWithText("Her kommer det en analyse når du har registrert noe.").assertIsDisplayed()
    }

    @Test fun `analyse av maaltid og tid`() {
        PT.choice = AppTheme.PINK.id
        for ((i, back) in listOf(0, 2, 3, 7, 9, 12, 16, 21, 25, 29).withIndex()) {
            store.add(
                PainEntry(
                    now.toLocalDate().minusDays(back.toLong()), LocalTime.of(if (i < 6) 19 else 9, 0), LocalTime.of(if (i < 6) 22 else 10, 30),
                    if (i % 3 == 0) setOf(Symptom.HEAD, Symptom.NAUSEA) else setOf(Symptom.STOMACH),
                    when { i == 9 -> null; i < 7 -> Meal.AFTER; else -> Meal.BEFORE },
                ),
            )
        }
        show()
        compose.onNodeWithText("Analyse").performClick()
        compose.onNodeWithText("Du hadde vondt 10 av 30 dager.").assertIsDisplayed()
        compose.onNodeWithText("Det kom oftest etter måltid: 7 av 9 ganger.").assertIsDisplayed()
        compose.onNodeWithText("Det begynte oftest om kvelden: 6 av 10 ganger.").assertIsDisplayed()
        shot("analyse")
        compose.onNodeWithText("Lengste pause uten vondt").performScrollTo()
        compose.onNodeWithText("Analysen bygger", substring = true).performScrollTo()
        shot("analyse-nederst")
        PT.choice = AppTheme.PINK_DARK.id
        shot("analyse-mork")
    }

    @Test fun `automatisk og fjernede temaer folger telefonen`() {
        for (id in listOf(AppTheme.AUTO, "purple", "light", "standard")) {
            assertEquals(AppTheme.PINK_DARK, AppTheme.resolve(id, systemDark = true))
            assertEquals(AppTheme.PINK, AppTheme.resolve(id, systemDark = false))
        }
        sample(); show()
        shot("morkrosa-registrer")
        compose.onNodeWithText("Uke").performClick()
        shot("morkrosa-uke")
        compose.onNodeWithContentDescription("Velg tema").performClick()
        for (removed in listOf("Grønn", "Lys", "Lilla")) compose.onNodeWithText(removed).assertDoesNotExist()
        shot("morkrosa-tema")
    }

    private fun photo(name: String, w: Int, h: Int): Uri {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(b).drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), intArrayOf(-0x1, -0xffff01, -0x1000000, -0x100), null, Shader.TileMode.CLAMP) })
        val f = File(tmp.root, name)
        f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return Uri.fromFile(f)
    }

    @Test fun `bakgrunnsbilde kopieres, forminskes og kan fjernes`() {
        assertEquals(null, Background.load())
        val saved = Background.save(photo("stort.jpg", 3000, 4000))
        assertEquals(1800 to 2400, saved.width to saved.height)
        File(tmp.root, "stort.jpg").delete() // originalen trengs ikke lenger
        assertEquals(2400, Background.load()!!.height)

        // Et ødelagt bilde gir feil, og det gamle beholdes
        val broken = File(tmp.root, "feil.jpg").apply { writeText("ikke et bilde") }
        assertThrows(IOException::class.java) { Background.save(Uri.fromFile(broken)) }
        assertEquals(2400, Background.load()!!.height)

        PT.choice = AppTheme.PINK.id
        PT.background = Background.load()!!.asImageBitmap()
        sample(); show()
        compose.onNodeWithText("Uke").performClick()
        shot("bakgrunn-rosa")
        PT.choice = AppTheme.PINK_DARK.id
        shot("bakgrunn-morkrosa")
        compose.onNodeWithContentDescription("Velg tema").performClick()
        compose.onNodeWithText("Bytt bilde").performScrollTo().assertIsDisplayed()
        shot("bakgrunn-tema")
        compose.onNodeWithText("Fjern bilde").performClick()
        compose.onNodeWithText("Fjern bilde").assertDoesNotExist()
        compose.onNodeWithText("Velg bilde").assertIsDisplayed()
        assertEquals(null, PT.background)
        assertEquals(null, Background.load())
    }

    /** Skjermbildene i README.md: engelsk, med oppdiktede registreringer. */
    @Test @Config(qualifiers = "en-rUS-w411dp-h891dp-xxhdpi") fun `skjermbilder til README`() {
        PT.choice = AppTheme.PINK.id
        for ((i, back) in listOf(0, 1, 1, 4, 6, 7, 9, 12, 13, 16, 20, 21, 25, 27).withIndex()) {
            val evening = i % 3 != 2
            store.add(
                PainEntry(
                    now.toLocalDate().minusDays(back.toLong()), LocalTime.of(if (evening) 18 else 9, 0), LocalTime.of(if (evening) 20 else 11, 30),
                    when (i % 4) { 0 -> setOf(Symptom.HEAD); 1 -> setOf(Symptom.STOMACH, Symptom.NAUSEA); 2 -> setOf(Symptom.HEAD, Symptom.NAUSEA); else -> setOf(Symptom.STOMACH) },
                    if (i % 5 == 4) Meal.BEFORE else Meal.AFTER, strength = app.paintastic.data.Strength.entries[i % 3],
                ),
            )
        }
        show()
        compose.onNode(hasText("Head") and isToggleable()).performClick()
        shot("readme-1")
        compose.onNodeWithText("Month").performClick()
        shot("readme-2")
        compose.onNodeWithText("Analysis").performClick()
        shot("readme-3")
        PT.choice = AppTheme.PINK_DARK.id
        compose.onNodeWithText("Month").performClick()
        shot("readme-4")
    }

    @Test fun `ukegraf med blaing`() {
        sample(); show()
        compose.onNodeWithText("Uke").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Uke 53").assertIsDisplayed()
        compose.onNodeWithText("Vondt 2 av 2 dager").assertIsDisplayed()
        shot("uke")
        // Uten valgt dag vises ingen registreringer
        compose.onNodeWithText("08:00–14:30").assertDoesNotExist()
        compose.onNodeWithText("Trykk på en dag i grafen for å se registreringene.").assertIsDisplayed()
        // Tirsdag er søyle to av sju
        compose.onNodeWithContentDescription("Hodet 3", substring = true).performTouchInput { click(percentOffset(0.27f, 0.5f)) }
        compose.onNodeWithText("08:00–14:30").assertIsDisplayed()
        shot("uke-tirsdag")
        // Midt i grafen er torsdag, som er tom
        compose.onNodeWithContentDescription("Hodet 3", substring = true).performClick()
        compose.onNodeWithText("Torsdag 31. desember").assertIsDisplayed()
        compose.onNodeWithText("Ingenting registrert denne dagen.").assertIsDisplayed()
        shot("uke-valgt-dag")
        compose.onNodeWithText("Lukk").performClick()
        compose.onNodeWithText("Torsdag 31. desember").assertDoesNotExist()
        compose.onNodeWithContentDescription("Forrige").performClick()
        compose.onNodeWithText("Uke 52").assertIsDisplayed()
        shot("uke-forrige")
    }

    @Test fun `maanedsgraf i rosa og blaatt tema`() {
        sample(); show()
        compose.onNodeWithText("Måned").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Desember 2026").assertIsDisplayed()
        shot("maaned")
        PT.choice = AppTheme.BLUE.id
        shot("maaned-blaa")
        compose.onNodeWithContentDescription("Velg tema").performClick()
        compose.onNodeWithText("Blå").assertIsDisplayed()
        compose.onNodeWithText("Rosa Lys").assertIsDisplayed()
        shot("tema")
    }
}
