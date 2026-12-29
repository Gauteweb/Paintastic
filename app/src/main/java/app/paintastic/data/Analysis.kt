package app.paintastic.data

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.temporal.ChronoUnit.DAYS

/** Deler av døgnet, samme grenser som hurtigvalgene i skjemaet. */
enum class PartOfDay {
    NIGHT, MORNING, AFTERNOON, EVENING;

    companion object {
        fun of(entry: PainEntry): PartOfDay = entries[entry.start.hour / 6]
    }
}

/** Færre registreringer enn dette er for lite til å si noe om et mønster. */
const val MIN_FOR_PATTERN = 5

/** Hva registreringene i en periode forteller. Alle tellinger er registreringer, om ikke annet står. */
data class Analysis(
    /** Første dag analysen dekker. */
    val from: LocalDate,
    /** Dagene perioden dekker, tidligst fra første registrering, så tiden før appen ble tatt i bruk ikke teller som frisk. */
    val observedDays: Int,
    val painDays: Int,
    val total: Int,
    /** null-nøkkelen er «ikke oppgitt». */
    val byMeal: Map<Meal?, Int>,
    val mealBySymptom: Map<Symptom, Map<Meal?, Int>>,
    val byPart: Map<PartOfDay, Int>,
    /** Dager med vondt per ukedag. */
    val painDaysByWeekday: Map<DayOfWeek, Int>,
    val averageDuration: Duration?,
    /** Lengste sammenhengende rekke dager uten vondt. */
    val longestBreak: Int,
    val daysSinceLast: Int?,
    /** Registreringer med mer enn én plage samtidig. */
    val combined: Int,
    /** Dager med vondt i den like lange perioden rett før, eller null når den ikke er dekket helt. */
    val previousPainDays: Int?,
) {
    val mealGiven: Int get() = (byMeal[Meal.BEFORE] ?: 0) + (byMeal[Meal.AFTER] ?: 0)

    /** Måltidsvalget som skiller seg tydelig ut (minst to av tre), eller null. */
    val clearMeal: Meal?
        get() = Meal.entries.firstOrNull { mealGiven >= MIN_FOR_PATTERN && (byMeal[it] ?: 0) * 3 >= mealGiven * 2 }

    /** Delen av døgnet der mer enn halvparten begynte, eller null. */
    val clearPart: PartOfDay?
        get() = PartOfDay.entries.firstOrNull { total >= MIN_FOR_PATTERN && (byPart[it] ?: 0) * 2 > total }
}

/** Analyserer de siste [days] dagene til og med [today], eller alt når [days] er null. Null uten registreringer. */
fun analyse(all: List<PainEntry>, today: LocalDate, days: Int?): Analysis? {
    val entries = all.filter { it.date <= today }
    val first = entries.minOfOrNull { it.date } ?: return null
    val periodStart = days?.let { today.minusDays(it - 1L) }
    val from = if (periodStart != null && periodStart > first) periodStart else first
    val shown = entries.filter { it.date >= from }
    val painDates = shown.map { it.date }.toSortedSet()
    val observed = generateSequence(from) { it.plusDays(1) }.takeWhile { it <= today }.toList()

    var run = 0
    val longest = observed.maxOf { day -> run = if (day in painDates) 0 else run + 1; run }

    val previous = periodStart?.let { start ->
        val previousStart = start.minusDays(days.toLong())
        if (first > previousStart) null
        else entries.filter { it.date >= previousStart && it.date < start }.distinctBy { it.date }.size
    }

    fun meals(list: List<PainEntry>) = (Meal.entries + null).associateWith { m -> list.count { it.meal == m } }
    return Analysis(
        from = from,
        observedDays = observed.size,
        painDays = painDates.size,
        total = shown.size,
        byMeal = meals(shown),
        mealBySymptom = Symptom.entries.associateWith { s -> meals(shown.filter { s in it.symptoms }) },
        byPart = PartOfDay.entries.associateWith { p -> shown.count { PartOfDay.of(it) == p } },
        painDaysByWeekday = DayOfWeek.entries.associateWith { d -> painDates.count { it.dayOfWeek == d } },
        averageDuration = shown.takeIf { it.isNotEmpty() }?.map { it.duration.toMinutes() }?.average()?.let { Duration.ofMinutes(Math.round(it)) },
        longestBreak = longest,
        daysSinceLast = entries.maxOf { it.date }.let { DAYS.between(it, today).toInt() },
        combined = shown.count { it.symptoms.size > 1 },
        previousPainDays = previous,
    )
}

/** Fra start til slutt, også over midnatt. */
val PainEntry.duration: Duration
    get() = Duration.between(start, end).let { if (it.isNegative) it.plusDays(1) else it }
