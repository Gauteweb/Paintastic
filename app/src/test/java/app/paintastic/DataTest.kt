package app.paintastic

import app.paintastic.data.EntryStore
import app.paintastic.data.Meal
import app.paintastic.data.PainEntry
import app.paintastic.data.Period
import app.paintastic.data.Symptom.HEAD
import app.paintastic.data.Symptom.NAUSEA
import app.paintastic.data.Symptom.STOMACH
import app.paintastic.data.countPerDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

class DataTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun entry(date: String, vararg s: app.paintastic.data.Symptom, from: String = "10:00", to: String = "12:00") =
        PainEntry(LocalDate.parse(date), LocalTime.parse(from), LocalTime.parse(to), s.toSet())

    @Test fun `uken gaar fra mandag til sondag, ogsaa over nyttaar`() {
        val week = Period.week(LocalDate.parse("2026-12-29"), 0)
        assertEquals(LocalDate.parse("2026-12-28"), week.first)
        assertEquals(LocalDate.parse("2027-01-03"), week.last)
        assertEquals(7, week.days.size)
        assertEquals(LocalDate.parse("2026-12-21"), Period.week(LocalDate.parse("2026-12-27"), 0).first)
    }

    @Test fun `forrige maaned fra 31 mars er hele februar`() {
        val feb = Period.month(LocalDate.parse("2027-03-31"), -1)
        assertEquals(LocalDate.parse("2027-02-01"), feb.first)
        assertEquals(LocalDate.parse("2027-02-28"), feb.last)
    }

    @Test fun `teller hver plage per dag og bare i perioden`() {
        val list = listOf(
            entry("2026-12-28", HEAD, NAUSEA), entry("2026-12-28", HEAD),
            entry("2026-12-30", STOMACH), entry("2026-12-27", STOMACH),
        )
        val days = countPerDay(list, Period.week(LocalDate.parse("2026-12-29"), 0))
        assertEquals(mapOf(HEAD to 2, NAUSEA to 1), days[0].counts.filterValues { it > 0 })
        assertEquals(0, days[1].total)
        assertEquals(1, days[2].total)
        assertEquals(4, days.sumOf { it.total })
    }

    @Test fun `lagrer, sorterer, leser igjen og sletter`() {
        val file = File(tmp.root, "e.json")
        val store = EntryStore(file)
        val old = entry("2026-12-01", HEAD)
        val new = entry("2026-12-02", STOMACH, NAUSEA, from = "23:00", to = "01:00")
        store.add(new); store.add(old)
        assertEquals(listOf(new, old), EntryStore(file).entries.value)
        store.delete(new.id)
        assertEquals(listOf(old), EntryStore(file).entries.value)
    }

    @Test fun `leser registreringer fra for maaltid fantes`() {
        val file = File(tmp.root, "e.json")
        file.writeText("""[{"date":"2026-12-29","start":"10:00","end":"12:00","symptoms":["HEAD"],"id":"a"}]""")
        val store = EntryStore(file)
        assertEquals(null, store.entries.value.single().meal)
        assertEquals("", store.entries.value.single().note)
        val new = entry("2026-12-30", NAUSEA).copy(meal = Meal.AFTER, note = "Pizza 🍕\n«sent»")
        store.add(new)
        assertEquals(new, EntryStore(file).entries.value.first())
        assertEquals(listOf(Meal.AFTER, null), EntryStore(file).entries.value.map { it.meal })
    }

    @Test fun `uleselig fil tas vare paa`() {
        val file = File(tmp.root, "e.json").apply { writeText("[{ødelagt") }
        val store = EntryStore(file)
        assertTrue(store.entries.value.isEmpty())
        store.add(entry("2026-12-01", HEAD))
        assertEquals("[{ødelagt", tmp.root.listFiles()!!.single { "uleselig" in it.name }.readText())
    }
}
