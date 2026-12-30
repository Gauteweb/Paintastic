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

/** Bruken av én medisin. [helped] er de gangene den hjalp eller hjalp litt, av [answered] der det er oppgitt. */
data class MedicineUse(val name: String, val days: Int, val helped: Int, val answered: Int)

/** Medisinene fra [this], den sist brukte først. Stor og liten bokstav regnes som samme medisin. */
fun List<PainEntry>.medicines(): List<MedicineUse> = filter { it.medicine.isNotEmpty() }
    .sortedWith(compareByDescending<PainEntry> { it.date }.thenByDescending { it.start })
    .groupBy { it.medicine.lowercase() }.values
    .map { uses ->
        MedicineUse(
            name = uses.first().medicine, days = uses.distinctBy { it.date }.size,
            helped = uses.count { it.helped == Helped.YES || it.helped == Helped.SOME }, answered = uses.count { it.helped != null },
        )
    }

/** Fra så mange dager med medisin i måneden vises rådet om hyppig bruk. */
const val OFTEN_MEDICINE_DAYS = 10

/** Hva registreringene i en periode forteller. Alle tellinger er registreringer med vondt, om ikke annet står. */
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
    /** null-nøkkelen er «ikke oppgitt». */
    val byStrength: Map<Strength?, Int>,
    val strongDays: Int,
    /** Som [previousPainDays], og bare når styrken er oppgitt ofte nok i begge periodene til å sammenligne. */
    val previousStrongDays: Int?,
    /** Også dager med bare medisin, som i [medicineDaysLastMonth] og [medicines]. */
    val medicineDays: Int,
    /** Alltid de siste 30 dagene, uansett periode. */
    val medicineDaysLastMonth: Int,
    /** Om medisinen hjalp, bare registreringer med både vondt og medisin. */
    val byHelped: Map<Helped?, Int>,
    /** Mest brukt først. */
    val medicines: List<MedicineUse>,
) {
    val strengthGiven: Int get() = byStrength.filterKeys { it != null }.values.sum()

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
    val taken = entries.filter { it.date >= from }
    val pain = entries.filterNot { it.onlyMedicine }
    val shown = pain.filter { it.date >= from }
    val painDates = shown.map { it.date }.toSortedSet()
    val observed = generateSequence(from) { it.plusDays(1) }.takeWhile { it <= today }.toList()

    var run = 0
    val longest = observed.maxOf { day -> run = if (day in painDates) 0 else run + 1; run }

    val previous = periodStart?.let { start ->
        val previousStart = start.minusDays(days.toLong())
        if (first > previousStart) null else pain.filter { it.date >= previousStart && it.date < start }
    }
    fun List<PainEntry>.days(which: (PainEntry) -> Boolean = { true }) = filter(which).distinctBy { it.date }.size
    fun List<PainEntry>.strengthKnown() = count { it.strength != null } >= MIN_FOR_PATTERN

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
        daysSinceLast = pain.maxOfOrNull { it.date }?.let { DAYS.between(it, today).toInt() },
        combined = shown.count { it.symptoms.size > 1 },
        previousPainDays = previous?.days(),
        byStrength = (Strength.entries + null).associateWith { s -> shown.count { it.strength == s } },
        strongDays = shown.days { it.strength == Strength.STRONG },
        previousStrongDays = previous?.takeIf { it.strengthKnown() && shown.strengthKnown() }?.days { it.strength == Strength.STRONG },
        medicineDays = taken.days { it.medicine.isNotEmpty() },
        medicineDaysLastMonth = entries.days { it.medicine.isNotEmpty() && it.date > today.minusDays(30) },
        byHelped = (Helped.entries + null).associateWith { h -> shown.count { it.medicine.isNotEmpty() && it.helped == h } },
        medicines = taken.medicines().sortedByDescending { it.days },
    )
}

/** Fra start til slutt, også over midnatt. */
val PainEntry.duration: Duration
    get() = Duration.between(start, end).let { if (it.isNegative) it.plusDays(1) else it }
