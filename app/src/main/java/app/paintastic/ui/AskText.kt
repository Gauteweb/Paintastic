package app.paintastic.ui

import android.content.res.Resources
import app.paintastic.R
import app.paintastic.data.Analysis
import app.paintastic.data.Meal
import app.paintastic.data.PainEntry
import app.paintastic.data.PartOfDay
import app.paintastic.data.Strength
import app.paintastic.data.Symptom
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Så mye plass registreringene får. Holder teksten godt under det Android kan sende mellom apper. */
private const val MAX_ENTRIES_LENGTH = 30_000

/**
 * Teksten som deles med en KI-app: spørsmålet, rammene for svaret, tallene fra analysen og registreringene.
 * [names] er plagene som er i bruk. Notatene er bare med når [notes] er satt.
 */
fun askText(
    question: String, entries: List<PainEntry>, a: Analysis, today: LocalDate, names: Map<Symptom, String>,
    notes: Boolean, res: Resources, locale: Locale,
): String = buildString {
    appendLine(question.trim())
    appendLine()
    appendLine(res.getString(R.string.ask_rules))
    appendLine()
    appendLine("${res.getString(R.string.ask_period)}: ${a.from.fullText(locale)} – ${today.fullText(locale)}")
    appendLine()

    appendLine("${res.getString(R.string.analysis_summary)}:")
    findings(a, res, locale, advice = false).forEach { appendLine("- $it") }
    a.averageDuration?.let { appendLine("- ${res.getString(R.string.fact_duration)}: ${it.text(res)}") }
    names.forEach { (s, name) ->
        val days = entries.filter { s in it.symptoms }.distinctBy { it.date }.size
        val meals = a.mealBySymptom.getValue(s)
        appendLine("- $name: ${res.getQuantityString(R.plurals.days, days, days)} (${res.getString(R.string.analysis_meal).lowercase(locale)}: ${res.getString(R.string.meal_split, meals[Meal.BEFORE] ?: 0, meals[Meal.AFTER] ?: 0)})")
    }
    if (a.strengthGiven > 0) {
        val given = Strength.entries.joinToString { "${res.getString(it.label)} ${a.byStrength[it] ?: 0}" }
        appendLine("- ${res.getString(R.string.strength_title)}: $given, ${res.getString(R.string.meal_unknown)} ${a.byStrength[null] ?: 0}")
    }
    a.medicines.forEach { appendLine("- ${res.getString(R.string.medicine_line, it.name)}: ${it.text(res)}") }
    appendLine("- ${res.getString(R.string.analysis_part)}: " + PartOfDay.entries.joinToString { "${res.getString(it.label)} ${a.byPart[it] ?: 0}" })
    appendLine("- ${res.getString(R.string.analysis_weekday)}: " + a.painDaysByWeekday.entries.joinToString { (d, n) -> "${d.getDisplayName(TextStyle.FULL, locale)} $n" })
    appendLine()

    val lines = entries.sortedWith(compareByDescending<PainEntry> { it.date }.thenByDescending { it.start }).map { e ->
        listOfNotNull(
            "${e.date} ${e.date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)} ${e.timeText()}",
            if (e.onlyMedicine) res.getString(R.string.no_pain) else e.symptoms.sorted().mapNotNull { names[it] }.joinToString(),
            e.strength?.let { res.getString(R.string.strength_line, res.getString(it.label)) },
            e.meal?.let { res.getString(it.label) },
            e.medicineText(res),
            e.note.takeIf { notes && it.isNotEmpty() }?.let { "${res.getString(R.string.ask_note)}: ${it.replace(Regex("\\s+"), " ")}" },
        ).joinToString("; ")
    }
    var length = 0
    val fits = lines.takeWhile { length += it.length + 1; length <= MAX_ENTRIES_LENGTH }
    append(res.getString(R.string.report_entries))
    if (fits.size < lines.size) append(" (${res.getString(R.string.ask_latest, fits.size, lines.size)})")
    appendLine(":")
    fits.forEach { appendLine(it) }
}.trimEnd()
