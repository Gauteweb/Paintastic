package app.paintastic

import app.paintastic.data.Meal
import app.paintastic.data.PainEntry
import app.paintastic.data.PartOfDay
import app.paintastic.data.Symptom
import app.paintastic.data.Symptom.HEAD
import app.paintastic.data.Symptom.NAUSEA
import app.paintastic.data.analyse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime

class AnalysisTest {
    private val today = LocalDate.parse("2026-12-29") // tirsdag

    private fun entry(back: Long, from: String = "10:00", to: String = "12:00", meal: Meal? = null, s: Set<Symptom> = setOf(HEAD)) =
        PainEntry(today.minusDays(back), LocalTime.parse(from), LocalTime.parse(to), s, meal)

    @Test fun `ingen registreringer gir ingen analyse`() = assertNull(analyse(emptyList(), today, 30))

    @Test fun `dager for forste registrering teller ikke som friske`() {
        val a = analyse(listOf(entry(9), entry(9), entry(2)), today, 30)!!
        assertEquals(10, a.observedDays)
        assertEquals(2, a.painDays)
        assertEquals(3, a.total)
        assertEquals(6, a.longestBreak)
        assertEquals(2, a.daysSinceLast)
        assertNull(a.previousPainDays)
    }

    @Test fun `perioden er noyaktig 30 dager og sammenlignes med de 30 for`() {
        val list = listOf(entry(0), entry(29), entry(30), entry(31), entry(59), entry(60))
        val a = analyse(list, today, 30)!!
        assertEquals(30, a.observedDays)
        assertEquals(2, a.painDays)
        assertEquals(3, a.previousPainDays)
        assertEquals(61, analyse(list, today, null)!!.observedDays)
        assertNull(analyse(list.dropLast(2), today, 30)!!.previousPainDays) // forrige periode ikke dekket
    }

    @Test fun `tom periode med eldre registreringer`() {
        val a = analyse(listOf(entry(50)), today, 30)!!
        assertEquals(0, a.painDays)
        assertEquals(30, a.longestBreak)
        assertEquals(50, a.daysSinceLast)
        assertNull(a.averageDuration)
        assertNull(a.clearMeal)
    }

    @Test fun `maaltid telles samlet og per plage`() {
        val a = analyse(
            listOf(entry(0, meal = Meal.AFTER, s = setOf(HEAD, NAUSEA)), entry(1, meal = Meal.BEFORE), entry(2)), today, 30,
        )!!
        assertEquals(mapOf(Meal.BEFORE to 1, Meal.AFTER to 1, null to 1), a.byMeal)
        assertEquals(mapOf(Meal.BEFORE to 0, Meal.AFTER to 1, null to 0), a.mealBySymptom[NAUSEA])
        assertEquals(1, a.combined)
    }

    @Test fun `monster krever nok registreringer og tydelig flertall`() {
        fun meal(after: Int, before: Int) = analyse(
            List(after) { entry(it.toLong(), meal = Meal.AFTER) } + List(before) { entry(it.toLong(), meal = Meal.BEFORE) }, today, 30,
        )!!.clearMeal
        assertNull(meal(4, 0))
        assertEquals(Meal.AFTER, meal(5, 0))
        assertEquals(Meal.AFTER, meal(4, 2))
        assertNull(meal(3, 2))
        assertEquals(Meal.BEFORE, meal(1, 5))
    }

    @Test fun `tid paa dognet, ukedag og varighet over midnatt`() {
        val a = analyse(
            listOf(entry(0, "18:00", "00:00"), entry(1, "23:00", "01:00"), entry(7, "05:59", "06:59"), entry(8, "06:00", "09:00"), entry(8, "20:00", "23:00")),
            today, 30,
        )!!
        assertEquals(mapOf(PartOfDay.NIGHT to 1, PartOfDay.MORNING to 1, PartOfDay.AFTERNOON to 0, PartOfDay.EVENING to 3), a.byPart)
        assertEquals(PartOfDay.EVENING, a.clearPart)
        assertEquals(2, a.painDaysByWeekday[DayOfWeek.TUESDAY])
        assertEquals(2, a.painDaysByWeekday[DayOfWeek.MONDAY])
        assertEquals(Duration.ofHours(3), a.averageDuration)
    }
}
