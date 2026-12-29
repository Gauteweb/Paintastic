package app.paintastic

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.percentOffset
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.core.app.ActivityOptionsCompat
import app.paintastic.data.Backup
import app.paintastic.data.EntryStore
import app.paintastic.data.Meal
import app.paintastic.data.PainEntry
import app.paintastic.data.Symptom
import app.paintastic.data.analyse
import app.paintastic.data.newerThan
import app.paintastic.ui.AppTheme
import app.paintastic.ui.PAGE_HEIGHT
import app.paintastic.ui.PAGE_WIDTH
import app.paintastic.ui.PT
import app.paintastic.ui.PainColor
import app.paintastic.ui.PaintasticRoot
import app.paintastic.ui.Report
import app.paintastic.ui.SymptomColors
import app.paintastic.ui.SymptomNames
import app.paintastic.ui.currentBackup
import app.paintastic.ui.restore
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale

/** Endring, sikkerhetskopi, rapport og når påminnelsen trengs. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "nb-rNO-w411dp-h891dp-xxhdpi")
class FeatureTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @get:Rule val tmp = TemporaryFolder()

    private val now = LocalDateTime.parse("2026-12-29T15:20")
    private val today = now.toLocalDate()
    private val store by lazy { EntryStore(File(tmp.root, "entries.json")) }

    @Before fun setup() { PT.choice = AppTheme.PINK.id; PT.background = null; SymptomNames.load(); SymptomColors.load() }

    private fun entry(back: Long = 0, vararg s: Symptom = arrayOf(Symptom.HEAD), id: String = "e$back", note: String = "", edited: Long = 0, meal: Meal? = null, hour: Int = 9) =
        PainEntry(today.minusDays(back), LocalTime.of(hour, 0), LocalTime.of(hour + 2, 30), s.toSet(), meal, note, edited, id)

    private fun shot(name: String) { compose.waitForIdle(); captureScreenRoboImage("build/screenshots/$name.png") }

    /** Svarer med [uri] når appen åpner telefonens filvelger. */
    private fun show(uri: Uri? = null) {
        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                    dispatchResult(requestCode, uri)
                }
            }
        }
        compose.setContent { CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) { PaintasticRoot(store) { now } } }
    }

    private fun waitForToast(text: String) = compose.waitUntil(10_000) { compose.waitForIdle(); shadowOf(android.os.Looper.getMainLooper()).idle(); ShadowToast.getTextOfLatestToast() == text }

    @Test fun `endrer en registrering og beholder skjulte plager`() {
        val original = entry(1, Symptom.HEAD, Symptom.EXTRA1, note = "Kaffe", meal = Meal.BEFORE)
        store.put(listOf(original, entry(0, Symptom.NAUSEA)))
        show()
        compose.onNode(hasText("Kvalme") and isToggleable()).performClick()
        val list = compose.onAllNodes(hasScrollToNodeAction()).onLast()
        list.performScrollToNode(hasText("Vis historikk")); compose.onNodeWithText("Vis historikk").performClick()
        list.performScrollToNode(hasText("Kaffe"))
        shot("historikk-endre")
        compose.onAllNodes(hasContentDescription("Endre")).onLast().performClick()

        compose.onNodeWithText("Endre registrering").assertIsDisplayed()
        compose.onNodeWithText("Fra 09:00").assertExists()
        val head = compose.onNode(hasText("Hodet") and isToggleable()).assertIsOn()
        head.performClick()
        compose.onNodeWithText("Lagre").assertIsNotEnabled()
        compose.onNode(hasText("Vondt i magen") and isToggleable()).performClick()
        compose.onNodeWithText("Morgen").performScrollTo().performClick()
        compose.onNodeWithText("Før måltid").performScrollTo().performClick()
        compose.onNode(hasSetTextAction()).performScrollTo().performTextReplacement(" Te ")
        shot("endre")
        compose.onNodeWithText("Lagre").performScrollTo().performClick()
        compose.waitForIdle()

        val changed = store.entries.value.single { it.id == original.id }
        assertTrue(changed.edited > 0)
        assertEquals(original.copy(start = LocalTime.of(6, 0), end = LocalTime.of(12, 0), symptoms = setOf(Symptom.STOMACH, Symptom.EXTRA1), meal = null, note = "Te", edited = changed.edited), changed)
        assertEquals(2, store.entries.value.size)
        assertEquals(store.entries.value, EntryStore(File(tmp.root, "entries.json")).entries.value)
        // Det som var fylt ut i Registrer, er der fortsatt
        compose.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hasText("Hva slags vondt?"))
        compose.onNode(hasText("Kvalme") and isToggleable()).assertIsOn()
    }

    @Test fun `kan endre fra uken, og avbryt endrer ingenting`() {
        store.add(entry(0)); show()
        compose.onNodeWithText("Uke").performClick()
        compose.onNodeWithContentDescription("Hodet 1", substring = true).performTouchInput { click(percentOffset(0.27f, 0.5f)) }
        compose.onNodeWithContentDescription("Endre").performClick()
        compose.onNode(hasText("Kvalme") and isToggleable()).performClick()
        compose.onNodeWithText("Avbryt").performScrollTo().performClick()
        assertEquals(entry(0), store.entries.value.single())
        compose.onNodeWithText("Uke 53").assertIsDisplayed()
    }

    @Test fun `sikkerhetskopi til fil og inn paa en tom telefon`() {
        val file = File(tmp.root, "kopi.json"); val uri = Uri.fromFile(file)
        store.put(listOf(entry(0, Symptom.HEAD, note = "Pizza 🍕\n«sent»"), entry(3, Symptom.EXTRA1, meal = Meal.AFTER, edited = 5)))
        SymptomNames[Symptom.EXTRA1] = "Rygg"; SymptomNames[Symptom.NAUSEA] = ""
        SymptomColors.save(listOf(PainColor.RED, PainColor.BLUE, PainColor.TURQUOISE, PainColor.VIOLET, PainColor.MAGENTA))
        val before = store.entries.value
        val out = java.io.ByteArrayOutputStream()
        shadowOf(compose.activity.contentResolver).registerOutputStream(uri, out)
        show(uri)
        compose.onNodeWithContentDescription("Innstillinger").performClick()
        compose.onNodeWithText("Lagre kopi").performScrollTo().performClick()
        waitForToast("Sikkerhetskopien er lagret")
        shot("sikkerhetskopi")

        // Som på en ny telefon
        compose.runOnIdle {
            before.forEach { store.delete(it.id) }
            Symptom.entries.forEach { SymptomNames[it] = null }
            SymptomColors.save(PainColor.entries.take(5))
        }
        shadowOf(compose.activity.contentResolver).registerInputStream(uri, out.toByteArray().inputStream())
        compose.onNodeWithText("Hent inn").performScrollTo().performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(isDialog()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("2 nye eller endrede registreringer blir lagt til.").assertIsDisplayed()
        shot("hent-inn")
        compose.onNode(hasText("Hent inn") and hasAnyAncestor(isDialog())).performClick()
        compose.waitForIdle()
        assertEquals("Hentet inn 2 registreringer", ShadowToast.getTextOfLatestToast())
        assertEquals(before, store.entries.value)
        assertEquals(listOf(Symptom.HEAD, Symptom.STOMACH, Symptom.EXTRA1), SymptomNames.visible)
        assertEquals("Rygg", SymptomNames[Symptom.EXTRA1])
        assertEquals(PainColor.RED, SymptomColors[Symptom.HEAD])
    }

    @Test fun `gjenoppretting sletter aldri og velger den nyeste`() {
        store.put(listOf(entry(0, id = "a", note = "ny", edited = 20), entry(1, id = "b", note = "gammel"), entry(2, id = "c")))
        SymptomNames[Symptom.HEAD] = "Migrene"
        val backup = Backup.of(
            listOf(entry(0, id = "a", note = "eldre", edited = 10), entry(1, id = "b", note = "endret", edited = 10), entry(5, Symptom.EXTRA2, id = "d")),
            names = mapOf(Symptom.HEAD to "Hode", Symptom.EXTRA2 to "Nakke", Symptom.EXTRA1 to "Rygg"), colors = emptyMap(),
        )
        restore(store, backup, newerThan(store.entries.value, backup.entries))
        assertEquals(mapOf("a" to "ny", "b" to "endret", "c" to "", "d" to ""), store.entries.value.associate { it.id to it.note })
        assertEquals("Migrene", SymptomNames[Symptom.HEAD]) // telefonens eget navn beholdes
        assertEquals("Nakke", SymptomNames[Symptom.EXTRA2]) // ville ellers vært usynlig
        assertNull(SymptomNames[Symptom.EXTRA1])
        assertTrue(newerThan(store.entries.value, currentBackup(store).entries).isEmpty())
    }

    @Test fun `andre filer avvises uten aa endre noe`() {
        val good = Backup.of(listOf(entry(0)), emptyMap(), emptyMap()).encode()
        assertEquals(listOf(entry(0)), Backup.decode(good).entries)
        assertEquals(1, Backup.decode(good.replace("\"version\": 1", "\"version\": 1, \"nytt\": true")).entries.size)
        val bad = listOf("", "hei", "[]", "{}", good.replace("paintastic", "annet"), good.replace("\"version\": 1", "\"version\": 2"), good.replace("09:00", "29:00"), good.replace("HEAD", "KNEE"))
        for (text in bad) assertThrows(text, IOException::class.java) { Backup.decode(text) }

        store.add(entry(1))
        val uri = Uri.parse("content://test/x")
        shadowOf(compose.activity.contentResolver).registerInputStream(uri, "%PDF-1.4".byteInputStream())
        show(uri)
        compose.onNodeWithContentDescription("Innstillinger").performClick()
        compose.onNodeWithText("Hent inn").performScrollTo().performClick()
        waitForToast("Kunne ikke lese filen. Er det en sikkerhetskopi fra Paintastic?")
        assertEquals(listOf(entry(1)), store.entries.value)
    }

    private fun sampleReport(days: Int?, count: Int, every: Long, notes: Boolean = true, long: Boolean = false): Report {
        val all = (0 until count).map { i ->
            entry(
                i * every, *when (i % 3) { 0 -> arrayOf(Symptom.HEAD); 1 -> arrayOf(Symptom.STOMACH, Symptom.NAUSEA); else -> Symptom.entries.toTypedArray() },
                hour = if (i % 4 == 0) 9 else 19, meal = if (i % 5 == 0) null else if (i % 5 == 1) Meal.BEFORE else Meal.AFTER,
                note = if (long && i == 3) "Et veldig langt notat. ".repeat(500) else if (i % 4 == 0) "Oppdiktet notat om hva jeg spiste og hvor lite jeg sov natten før, som går over mer enn én linje i rapporten." else "",
            )
        }
        val a = analyse(all, today, days)!!
        val names = listOf("Hodet", "Vondt i magen", "Kvalme", "Rygg", "En plage med et langt navn her")
        return Report(all.filter { it.date >= a.from }, a, today, Symptom.entries.associateWith { names[it.ordinal] to PainColor.entries[it.ordinal].onLight.let { c -> Color.argb(c.alpha, c.red, c.green, c.blue) } }, notes, compose.activity.resources, Locale.forLanguageTag("nb-NO"))
    }

    private fun pages(report: Report): List<Bitmap> = buildList {
        report.draw {
            val b = Bitmap.createBitmap(PAGE_WIDTH * 2, PAGE_HEIGHT * 2, Bitmap.Config.ARGB_8888).also { add(it) }
            Canvas(b).apply { drawColor(Color.WHITE); scale(2f, 2f) }
        }
    }

    @Test fun `rapporten faar plass paa sidene`() {
        fun save(name: String, list: List<Bitmap>) = list.take(3).forEachIndexed { i, b -> File("build/screenshots").mkdirs(); File("build/screenshots/$name-${i + 1}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        save("rapport-30", pages(sampleReport(30, 14, 2)))
        save("rapport-90", pages(sampleReport(90, 40, 2)).also { assertTrue(it.size in 2..5) })
        save("rapport-alt", pages(sampleReport(null, 120, 5)))
        val without = pages(sampleReport(30, 14, 2, long = true, notes = false)).size
        assertTrue(pages(sampleReport(30, 14, 2, long = true)).size > without + 1) // et langt notat går over flere sider
        assertEquals(1, pages(sampleReport(30, 1, 1)).size)
    }

    @Test fun `rapporten deles som pdf`() {
        app.paintastic.ui.writePdf = { report, out -> report.draw { Canvas(Bitmap.createBitmap(PAGE_WIDTH, PAGE_HEIGHT, Bitmap.Config.ARGB_8888)) }; out.write("%PDF".toByteArray()) }
        store.add(entry(0)); show()
        compose.onNodeWithText("Analyse").performClick()
        compose.onNodeWithText("Lag rapport (PDF)").performScrollTo().performClick()
        shot("rapport-dialog")
        compose.onNodeWithText("Del").performClick()
        var chooser: Intent? = null
        compose.waitUntil(10_000) { compose.waitForIdle(); chooser = shadowOf(compose.activity).nextStartedActivity; chooser != null }
        val send = chooser!!.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals("application/pdf", send.type)
        assertEquals("content://app.paintastic.files/reports/Paintastic-2026-12-29-2026-12-29.pdf", send.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java).toString())
        assertEquals("%PDF", File(compose.activity.cacheDir, "reports/Paintastic-2026-12-29-2026-12-29.pdf").readText())
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test fun `ingen paaminnelse naar dagen er registrert`() {
        fun needed(time: String, vararg back: Long) = Reminder.needed(back.map { entry(it) }, LocalDateTime.parse("2026-12-29T$time"))
        assertTrue(needed("20:00"))
        assertTrue(needed("20:00", 1, 2))
        assertFalse(needed("20:00", 0, 1))
        assertFalse(needed("00:30", 1)) // gjelder dagen som nettopp er over
        assertTrue(needed("00:30", 2))
        assertTrue(needed("07:00", 1))
    }
}
