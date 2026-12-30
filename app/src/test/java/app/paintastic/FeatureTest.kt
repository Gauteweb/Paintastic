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
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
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
import app.paintastic.data.Settings
import app.paintastic.data.Helped
import app.paintastic.data.Strength
import app.paintastic.data.Symptom
import app.paintastic.data.analyse
import app.paintastic.data.newerThan
import app.paintastic.ui.AiApp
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

    @Before fun setup() {
        PT.choice = AppTheme.PINK.id; PT.background = null; SymptomNames.load(); SymptomColors.load()
        // FileProvider husker mappene i en statisk variabel, men hver test har sin egen
        androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.get(null).let { (it as MutableMap<*, *>).clear() }
    }

    private fun entry(back: Long = 0, vararg s: Symptom = arrayOf(Symptom.HEAD), id: String = "e$back", note: String = "", edited: Long = 0, meal: Meal? = null, hour: Int = 9) =
        PainEntry(today.minusDays(back), LocalTime.of(hour, 0), LocalTime.of(hour + 2, 30), s.toSet(), meal, note, edited = edited, id = id)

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
        compose.onAllNodes(hasSetTextAction())[0].performScrollTo().performTextReplacement(" Te ")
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

    @Test fun `sikkerhetskopi til telefonen eller Google Disk`() {
        store.add(entry(0, note = "min"))
        val uri = Uri.parse("content://test/kopi.json")
        val out = java.io.ByteArrayOutputStream()
        shadowOf(compose.activity.contentResolver).registerOutputStream(uri, out)
        val drive = android.content.ComponentName("com.google.android.apps.docs", "Upload")
        shadowOf(compose.activity.packageManager).run {
            addActivityIfNotPresent(drive)
            addIntentFilterForActivity(drive, android.content.IntentFilter(Intent.ACTION_SEND).apply { addCategory(Intent.CATEGORY_DEFAULT); addDataType("application/json") })
        }
        show(uri)
        compose.onNodeWithContentDescription("Innstillinger").performClick()
        compose.onNodeWithText("Lagre kopi").performScrollTo().performClick()
        shot("kopi-valg")
        compose.onNodeWithText("På telefonen").performClick()
        waitForToast("Sikkerhetskopien er lagret")
        assertEquals(store.entries.value, Backup.decode(out.toString()).entries)

        compose.onNodeWithText("Lagre kopi").performScrollTo().performClick()
        compose.onNodeWithText("Google Disk").performClick()
        var sent: Intent? = null
        compose.waitUntil(10_000) { compose.waitForIdle(); sent = shadowOf(compose.activity).nextStartedActivity; sent != null }
        assertEquals("com.google.android.apps.docs", sent!!.`package`)
        assertTrue(sent!!.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        assertEquals(sent!!.clipData!!.getItemAt(0).uri.lastPathSegment, app.paintastic.ui.backupFolder(compose.activity).list()!!.single())
        assertEquals(store.entries.value, Backup.decode(app.paintastic.ui.backupFolder(compose.activity).listFiles()!!.single().readText()).entries)
        compose.runOnIdle { app.paintastic.ui.eraseAll(compose.activity, store) }
        assertFalse(app.paintastic.ui.backupFolder(compose.activity).exists())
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
            ).copy(strength = Strength.entries.getOrNull(i % 4), medicine = listOf("", "Paracet 1 g", "Ibux 400 mg").getOrElse(i % 3) { "" }, helped = Helped.entries.getOrNull(i % 4))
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
        save("rapport-en", pages(sampleReport(30, 1, 1)).also { assertTrue(it.size <= 2) })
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

    private fun openReportDialog() {
        app.paintastic.ui.writePdf = { _, out -> out.write("%PDF".toByteArray()) }
        store.add(entry(0))
        compose.onNodeWithText("Analyse").performClick()
        compose.onNodeWithText("Lag rapport (PDF)").performScrollTo().performClick()
    }

    private fun nextActivity(): Intent {
        var intent: Intent? = null
        compose.waitUntil(10_000) { compose.waitForIdle(); intent = shadowOf(compose.activity).nextStartedActivity; intent != null }
        return intent!!
    }

    private fun assertViews(uri: String, intent: Intent) {
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("application/pdf", intent.type)
        assertEquals(uri, intent.dataString)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test fun `rapporten aapnes i pdf-leseren`() {
        show(); openReportDialog()
        shot("rapport-dialog")
        compose.onNodeWithText("Åpne").performClick()
        assertViews("content://app.paintastic.files/reports/Paintastic-2026-12-29-2026-12-29.pdf", nextActivity())
    }

    @Test fun `lagret rapport kan aapnes, og det sies fra uten pdf-leser`() {
        val uri = Uri.parse("content://test/rapport.pdf")
        val out = java.io.ByteArrayOutputStream()
        shadowOf(compose.activity.contentResolver).registerOutputStream(uri, out)
        show(uri); openReportDialog()
        compose.onNodeWithText("Lagre som fil").performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Rapporten er lagret")).fetchSemanticsNodes().isNotEmpty() }
        shot("rapport-lagret")
        assertEquals("%PDF", out.toString())
        compose.onNodeWithText("Åpne").performClick()
        assertViews(uri.toString(), nextActivity())

        shadowOf(compose.activity.application).checkActivities(true) // som uten noen PDF-leser
        compose.onNodeWithText("Lag rapport (PDF)").performScrollTo().performClick()
        compose.onNodeWithText("Åpne").performClick()
        waitForToast("Fant ingen app som kan åpne PDF-filer.")
    }

    private fun install(app: AiApp) {
        val pm = shadowOf(compose.activity.packageManager)
        val page = android.content.ComponentName(app.packageName, app.packageName + ".Share")
        pm.addActivityIfNotPresent(page)
        pm.addIntentFilterForActivity(page, android.content.IntentFilter(Intent.ACTION_SEND).apply { addCategory(Intent.CATEGORY_DEFAULT); addDataType("text/plain") })
    }

    @Test fun `spor ki viser og deler noyaktig samme tekst`() {
        install(AiApp.CLAUDE); install(AiApp.MISTRAL)
        store.put(listOf(entry(0, note = "Hemmelig\nnotat", meal = Meal.AFTER), entry(2, Symptom.STOMACH, Symptom.EXTRA1), entry(45, id = "gammel")))
        show()
        compose.onNodeWithText("Analyse").performClick()
        compose.onNodeWithText("Spør KI").performScrollTo().performClick()
        compose.onNodeWithText("Spør ChatGPT").assertDoesNotExist()
        shot("spor-ki")
        compose.onNodeWithText("Vis alt").performScrollTo().performClick()
        shot("spor-ki-alt")
        compose.onNodeWithText("Spør Mistral").performScrollTo()
        shot("spor-ki-nederst")
        compose.onNodeWithText("Spør Mistral").performClick()
        val sent = nextActivity()
        assertEquals("ai.mistral.chat", sent.component!!.packageName)
        val text = sent.getStringExtra(Intent.EXTRA_TEXT)!!
        compose.onNodeWithText(text).assertExists() // det som vises, er det som deles
        assertTrue(text, text.contains("2026-12-29 tir. 09:00–11:30; Hodet; Etter måltid"))
        assertTrue(text, text.contains("2026-12-27 søn. 09:00–11:30; Vondt i magen\n") || text.endsWith("Vondt i magen"))
        assertTrue(text, text.contains("- Hodet: 1 dag (før eller etter måltid: 0 før, 1 etter)"))
        for (missing in listOf("Hemmelig", "2026-11-14", "EXTRA", "null")) assertFalse(missing, text.contains(missing))

        // Notatene bare når man ber om det, og eget spørsmål må fylles ut
        compose.onNode(hasText("Ta med notatene") and isToggleable()).performScrollTo().performClick()
        compose.onNodeWithText("Eget spørsmål").performScrollTo().performClick()
        compose.onNodeWithText("Spør Mistral").assertIsNotEnabled()
        compose.onAllNodes(hasSetTextAction())[0].performTextReplacement("Når er det verst?")
        compose.onNodeWithText("Andre apper").performScrollTo().performClick()
        val other = nextActivity().getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!.getStringExtra(Intent.EXTRA_TEXT)!!
        assertTrue(other, other.startsWith("Når er det verst?") && other.contains("Notat: Hemmelig notat"))

        // Husker den som ble brukt sist
        assertEquals("MISTRAL", Settings.aiApp)
        compose.onNodeWithText("Lukk").performScrollTo().performClick()
        compose.onNodeWithText("Du hadde vondt 2 av 30 dager.").assertExists()
    }

    @Test fun `spor ki uten kjente apper, og med svaert mange registreringer`() {
        store.put((0L until 900L).map { entry(it, note = "Et notat som er omtrent så langt som dette") })
        show()
        compose.onNodeWithText("Analyse").performClick()
        compose.onNodeWithText("Alt").performClick()
        compose.onNodeWithText("Spør KI").performScrollTo().performClick()
        compose.onNodeWithText("Fant ingen av KI-appene Paintastic kjenner på telefonen.").performScrollTo().assertIsDisplayed()
        compose.onNode(hasText("Ta med notatene") and isToggleable()).performScrollTo().performClick()
        compose.onNodeWithText("Andre apper").performScrollTo().performClick()
        val text = nextActivity().getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!.getStringExtra(Intent.EXTRA_TEXT)!!
        assertTrue("${text.length}", text.length in 25_000..33_000)
        assertTrue(text.contains(Regex("Registreringer \\(de \\d+ nyeste av 900\\):\n2026-12-29")))
    }

    @Test fun `alle kjente ki-apper staar i manifestet`() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        for (app in AiApp.entries) assertTrue(app.label, manifest.contains("<package android:name=\"${app.packageName}\" />"))
    }

    @Test fun `sletter alle data etter bekreftelse`() {
        val file = File(tmp.root, "entries.json")
        store.put(listOf(entry(0, note = "Hemmelig"), entry(3, Symptom.EXTRA1)))
        File(tmp.root, "entries.json.uleselig-1").writeText("gammelt")
        val report = File(compose.activity.cacheDir, "reports/x.pdf").apply { parentFile!!.mkdirs(); writeText("x") }
        val image = File(compose.activity.filesDir, "background.jpg").apply { writeText("x") }
        SymptomNames[Symptom.EXTRA1] = "Rygg"; SymptomColors.save(PainColor.entries.take(5).reversed())
        Settings.theme = AppTheme.DARK.id; PT.choice = AppTheme.DARK.id; Settings.reminderOn = true
        show()
        compose.onAllNodes(hasSetTextAction())[0].performScrollTo().performTextReplacement("Ikke lagret")
        fun ask() {
            compose.onNodeWithContentDescription("Innstillinger").performClick()
            compose.onNodeWithText("Slett alle data").performScrollTo().performClick()
        }
        ask()
        compose.onNodeWithText("Slette alle data?").assertIsDisplayed()
        shot("slett-alt")
        compose.onNode(hasText("Avbryt") and hasAnyAncestor(isDialog())).performClick()
        assertEquals(2, store.entries.value.size)
        assertTrue(Settings.reminderOn)

        compose.onNodeWithText("Avbryt").performScrollTo().performClick()
        ask()
        compose.onNodeWithText("Slett alt").performClick()
        compose.waitForIdle()
        assertEquals("Alle data er slettet", ShadowToast.getTextOfLatestToast())
        assertTrue(store.entries.value.isEmpty())
        assertTrue(EntryStore(file).entries.value.isEmpty())
        assertEquals(emptyList<String>(), tmp.root.list()!!.toList())
        assertFalse(report.exists()); assertFalse(image.exists())
        assertEquals(listOf(Symptom.HEAD, Symptom.STOMACH, Symptom.NAUSEA), SymptomNames.visible)
        assertEquals(PainColor.ORANGE, SymptomColors[Symptom.HEAD])
        assertEquals(AppTheme.PINK, PT.theme)
        assertNull(Settings.theme); assertFalse(Settings.reminderOn)
        compose.onNodeWithText("Ikke lagret").assertDoesNotExist()
        compose.onNodeWithText("Hva slags vondt?").assertExists()
        store.add(entry(1)) // virker som vanlig etterpå
        assertEquals(1, EntryStore(file).entries.value.size)
    }

    @Test fun `styrke og medisin registreres, vises og kan endres`() {
        store.add(entry(3).copy(medicine = "Ibux", helped = Helped.NO))
        show()
        compose.onNode(hasText("Hodet") and isToggleable()).performClick()
        compose.onNodeWithText("Sterk").performClick()
        compose.onNodeWithText("Hjalp det?").assertDoesNotExist()
        compose.onNodeWithText("Lagre").performScrollTo()
        compose.onNodeWithText("Ibux").performClick() // forslag fra sist
        compose.onNodeWithText("Litt").performScrollTo().performClick()
        shot("styrke-medisin")
        compose.onNodeWithText("Lagre").performScrollTo().performClick()
        compose.waitForIdle()
        val saved = store.entries.value.first()
        assertEquals(Triple(Strength.STRONG, "Ibux", Helped.SOME), Triple(saved.strength, saved.medicine, saved.helped))
        assertEquals(store.entries.value, EntryStore(File(tmp.root, "entries.json")).entries.value)
        assertEquals(store.entries.value, Backup.decode(currentBackup(store).encode()).entries)
        compose.onNodeWithText("Hjalp det?").assertDoesNotExist() // skjemaet er tømt

        compose.onNodeWithText("Uke").performClick()
        compose.onNodeWithText("Sterke smerter").assertExists()
        compose.onNodeWithText("Styrke").performClick()
        compose.onNodeWithContentDescription("Tirsdag 29. desember: Sterk").performTouchInput { click(percentOffset(0.35f, 0.5f)) }
        compose.onNodeWithText("Medisin: Ibux (hjalp litt)").assertExists()
        shot("styrke-uke")
        compose.onNodeWithContentDescription("Endre").performClick()
        compose.onAllNodes(hasSetTextAction()).onLast().performScrollTo().performTextReplacement(" ")
        compose.onNodeWithText("Sterk").performScrollTo().performClick() // fjerner valget
        compose.onNodeWithText("Lagre").performScrollTo().performClick()
        compose.waitForIdle()
        val changed = store.entries.value.first()
        assertEquals(Triple(null, "", null), Triple(changed.strength, changed.medicine, changed.helped))
    }

    @Test fun `medisin uten vondt registreres og teller ikke som vondt`() {
        show()
        compose.onNode(hasText("Hodet") and isToggleable()).performClick()
        compose.onNodeWithText("Sterk").performClick()
        compose.onNodeWithText("Ikke vondt, bare medisin").performClick()
        compose.onNodeWithText("Hvor sterkt? (valgfritt)").assertDoesNotExist()
        compose.onNodeWithText("Lagre").performScrollTo().assertIsNotEnabled()
        compose.onAllNodes(hasSetTextAction()).onLast().performScrollTo().performTextReplacement("Paracet")
        compose.onNodeWithText("Hjalp det?").assertDoesNotExist()
        shot("bare-medisin")
        compose.onNodeWithText("Lagre").performScrollTo().performClick()
        compose.waitForIdle()
        val saved = store.entries.value.single()
        assertTrue(saved.onlyMedicine)
        assertEquals(saved.start, saved.end)
        assertNull(saved.strength)
        assertEquals(listOf(saved), EntryStore(File(tmp.root, "entries.json")).entries.value)
        assertEquals(listOf(saved), Backup.decode(currentBackup(store).encode()).entries)

        compose.onNodeWithText("Uke").performClick()
        compose.onNodeWithText("Vondt 0 av 2 dager").assertExists()
        compose.onNodeWithText("Analyse").performClick()
        compose.onNodeWithText("Du hadde vondt 0 av 1 dager.").assertExists()
        compose.onNodeWithText("Du tok medisin 1 av 1 dager.").assertExists()
        shot("bare-medisin-analyse")
        compose.onNodeWithText("Spør KI").performScrollTo().performClick()
        compose.onNodeWithText("14:00; Ikke vondt; Medisin: Paracet", substring = true).assertExists()
    }

    @Test fun `grafen kan vise bare medisin`() {
        store.put(listOf(
            entry(0, id = "vondt"), entry(0, id = "pille", hour = 12).copy(symptoms = emptySet(), medicine = "Ibux", end = LocalTime.of(12, 0)),
            entry(1).copy(medicine = "Paracet"), entry(7),
        ))
        show()
        compose.onNodeWithText("Uke").performClick()
        compose.onNode(hasText("Medisin") and hasClickAction()).performClick()
        compose.onNodeWithText("Medisin 2 av 2 dager").assertExists()
        compose.onNodeWithText("Hodet").assertDoesNotExist()
        compose.onNodeWithContentDescription("Mandag 28. desember: Paracet. Tirsdag 29. desember: Ibux").performTouchInput { click(percentOffset(0.27f, 0.5f)) }
        compose.onNodeWithText("Medisin: Ibux").assertExists()
        compose.onNodeWithText("Hodet").assertDoesNotExist() // vondt uten medisin er ikke med
        shot("medisin-uke")
        compose.onNodeWithContentDescription("Forrige").performClick()
        compose.onAllNodesWithText("Ingen medisin registrert i denne perioden.").onFirst().assertExists()
        compose.onNodeWithText("Antall").performClick()
        compose.onNodeWithText("Vondt 1 av 7 dager").assertExists()
    }

    @Test fun `bare medisin holdes utenfor smertetallene`() {
        val pill = entry(0).copy(symptoms = emptySet(), medicine = "Paracet", end = LocalTime.of(9, 0))
        val a = analyse(listOf(pill, entry(3).copy(medicine = "Paracet", helped = Helped.YES)), today, 30)!!
        assertEquals(listOf(1, 1, 3, 3), listOf(a.painDays, a.total, a.daysSinceLast, a.longestBreak))
        assertEquals(150L, a.averageDuration!!.toMinutes())
        assertEquals(2, a.medicineDays)
        assertEquals(1, a.byHelped.values.sum())
        assertNull(analyse(listOf(pill), today, 30)!!.daysSinceLast)
    }

    @Test fun `historikken viser ti og saa flere`() {
        store.put((0L until 35L).map { entry(it, note = "nr $it.") })
        show()
        val list = compose.onAllNodes(hasScrollToNodeAction()).onLast()
        fun has(i: Int) = runCatching { list.performScrollToNode(hasText("nr $i.")) }.isSuccess
        fun tap(text: String) { list.performScrollToNode(hasText(text)); compose.onNodeWithText(text).performClick() }
        tap("Vis historikk")
        assertTrue(has(9)); assertFalse(has(10))
        list.performScrollToNode(hasText("Vis flere")); shot("historikk-flere")
        tap("Vis flere")
        assertTrue(has(29)); assertFalse(has(30))
        tap("Vis flere")
        assertTrue(has(34)); assertFalse(runCatching { list.performScrollToNode(hasText("Vis flere")) }.isSuccess)
        tap("Skjul historikk"); tap("Vis historikk")
        assertTrue(has(9)); assertFalse(has(10))
    }

    @Test fun `kan slette fra ukegrafen`() {
        store.add(entry(0)); show()
        compose.onNodeWithText("Uke").performClick()
        compose.onNodeWithContentDescription("Tirsdag 29. desember", substring = true).performTouchInput { click(percentOffset(0.27f, 0.5f)) }
        compose.onNodeWithContentDescription("Slett").performScrollTo().performClick()
        compose.onNodeWithText("Avbryt").performClick()
        assertEquals(1, store.entries.value.size)
        compose.onNodeWithContentDescription("Slett").performClick()
        compose.onNodeWithText("Slett").performClick()
        compose.waitForIdle()
        assertTrue(store.entries.value.isEmpty())
        compose.onNodeWithText("Ingenting registrert denne dagen.").assertExists()
    }

    @Test fun `infoknappen forklarer appen`() {
        show()
        compose.onNodeWithContentDescription("Om appen").performClick()
        compose.onNodeWithText("Hva kan du bruke Paintastic til?").assertIsDisplayed()
        shot("info")
        compose.onNodeWithText("Dine data").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Lukk").performClick()
        compose.onNodeWithText("Dine data").assertDoesNotExist()
    }

    @Test fun `analyse av styrke og medisin`() {
        val list = (0L until 60L step 2).map { back ->
            entry(back).copy(
                strength = if (back < 30) (if (back % 10 == 0L) Strength.STRONG else Strength.MILD) else if (back % 4 == 0L) Strength.STRONG else null,
                medicine = if (back % 4 == 0L) "Paracet" else if (back == 2L) "paracet" else "", helped = if (back == 0L) Helped.NO else if (back % 8 == 0L) Helped.YES else null,
            )
        } + entry(60)
        store.put(list)
        val a = analyse(store.entries.value, today, 30)!!
        assertEquals(3, a.strongDays)
        assertEquals(7, a.previousStrongDays)
        assertEquals(9, a.medicineDays)
        assertEquals(listOf(app.paintastic.data.MedicineUse("Paracet", 9, 3, 4)), a.medicines)
        assertNull(analyse(listOf(entry(0), entry(60)), today, 30)!!.previousStrongDays)
        store.add(entry(1, id = "ny").copy(medicine = "Ibux"))
        show()
        compose.onNodeWithText("Analyse").performClick()
        compose.onNodeWithText("Dager med sterke smerter: 3, mot 7 i perioden før.").assertExists()
        compose.onNodeWithText("Du tok medisin 10 av 30 dager.").assertExists()
        compose.onNodeWithText("Du har notert medisin 10 av de siste 30 dagene.", substring = true).performScrollTo().assertIsDisplayed()
        shot("analyse-medisin")
        compose.onNodeWithText("Måned").performClick()
        compose.onNodeWithText("Styrke").performClick()
        shot("styrke-maaned")
        compose.onNodeWithText("Analyse").performClick()
        compose.onNodeWithText("Spør KI").performScrollTo().performClick()
        compose.onNodeWithText("Styrke: Sterk; Medisin: Paracet (hjalp ikke)", substring = true).assertExists()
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
