package app.paintastic.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/** Hvor mange registreringer hver plage har én dag. */
data class DayCount(val date: LocalDate, val counts: Map<Symptom, Int>) {
    val total: Int get() = counts.values.sum()
}

/** En periode som vises i en graf. */
data class Period(val first: LocalDate, val last: LocalDate) {
    val days: List<LocalDate> get() = generateSequence(first) { it.plusDays(1) }.takeWhile { it <= last }.toList()
    operator fun contains(date: LocalDate) = date in first..last

    companion object {
        /** Uken (mandag–søndag) [offset] uker fra uken [today] er i. */
        fun week(today: LocalDate, offset: Int): Period {
            val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(offset.toLong())
            return Period(monday, monday.plusDays(6))
        }

        fun month(today: LocalDate, offset: Int): Period {
            val month = YearMonth.from(today).plusMonths(offset.toLong())
            return Period(month.atDay(1), month.atEndOfMonth())
        }
    }
}

/** Alle dagene i [period], også de uten registreringer. */
fun countPerDay(entries: List<PainEntry>, period: Period): List<DayCount> {
    val byDate = entries.groupBy { it.date }
    return period.days.map { day ->
        val today = byDate[day].orEmpty()
        DayCount(day, Symptom.entries.associateWith { s -> today.count { s in it.symptoms } })
    }
}
