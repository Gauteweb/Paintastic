package app.paintastic.ui

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.paintastic.R
import app.paintastic.data.Analysis
import app.paintastic.data.Helped
import app.paintastic.data.MIN_FOR_PATTERN
import app.paintastic.data.MedicineUse
import app.paintastic.data.OFTEN_MEDICINE_DAYS
import app.paintastic.data.Strength
import app.paintastic.data.Meal
import app.paintastic.data.PainEntry
import app.paintastic.data.PartOfDay
import app.paintastic.data.analyse
import java.time.Duration
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

private enum class Span(@StringRes val label: Int, val days: Int?) {
    MONTH(R.string.span_30, 30),
    QUARTER(R.string.span_90, 90),
    ALL(R.string.span_all, null),
}

val PartOfDay.label: Int
    get() = when (this) {
        PartOfDay.NIGHT -> R.string.preset_night
        PartOfDay.MORNING -> R.string.preset_morning
        PartOfDay.AFTERNOON -> R.string.part_afternoon
        PartOfDay.EVENING -> R.string.preset_evening
    }

@Composable
fun AnalysisScreen(entries: List<PainEntry>, today: LocalDate, onAsk: (days: Int?) -> Unit) {
    var span by rememberSaveable { mutableStateOf(Span.MONTH) }
    val locale = appLocale()
    val res = LocalContext.current.resources
    val a = remember(entries, today, span) { analyse(entries, today, span.days) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Span.entries.forEach { s ->
                PButton(stringResource(s.label), { span = s }, Modifier.weight(1f), filled = s == span, compact = true)
            }
        }
        if (a == null) {
            Card(stringResource(R.string.analysis_summary)) { Line(stringResource(R.string.analysis_empty)) }
            return@Column
        }
        Card(stringResource(R.string.analysis_summary)) { findings(a, res, locale).forEach { Line(it) } }
        if (a.total == 0 && a.medicineDays == 0) return@Column

        ReportButton(entries.filter { it.date in a.from..today }, a, today)
        PButton(stringResource(R.string.ask_button), { onAsk(span.days) }, Modifier.fillMaxWidth(), icon = Icons.Filled.AutoAwesome)

        if (a.total > 0) {
            Card(stringResource(R.string.analysis_meal), stringResource(R.string.analysis_unit_entries)) {
                Bars(
                    Meal.entries.map { stringResource(it.label) to (a.byMeal[it] ?: 0) } +
                        (stringResource(R.string.meal_unknown) to (a.byMeal[null] ?: 0)),
                )
                SymptomNames.visible.forEach { s ->
                    val m = a.mealBySymptom.getValue(s)
                    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                        Swatch(s)
                        Text(s.displayName(), color = PT.Text, modifier = Modifier.padding(horizontal = 8.dp).weight(1f))
                        Text(stringResource(R.string.meal_split, m[Meal.BEFORE] ?: 0, m[Meal.AFTER] ?: 0), color = PT.Text)
                    }
                }
            }
        }
        if (a.strengthGiven > 0) {
            Card(stringResource(R.string.strength_title), stringResource(R.string.analysis_unit_entries)) {
                Bars(Strength.entries.map { stringResource(it.label) to (a.byStrength[it] ?: 0) } + (stringResource(R.string.meal_unknown) to (a.byStrength[null] ?: 0)))
            }
        }
        if (a.medicines.isNotEmpty()) {
            Card(stringResource(R.string.medicine_title), if (a.byHelped.values.sum() > 0) stringResource(R.string.medicine_helped_unit) else null) {
                if (a.byHelped.values.sum() > 0) Bars(Helped.entries.map { stringResource(it.label) to (a.byHelped[it] ?: 0) } + (stringResource(R.string.meal_unknown) to (a.byHelped[null] ?: 0)))
                a.medicines.forEach { Fact(it.name, it.text(res)) }
                if (a.medicineDaysLastMonth >= OFTEN_MEDICINE_DAYS) Line(stringResource(R.string.medicine_often, a.medicineDaysLastMonth))
            }
        }
        if (a.total > 0) {
            Card(stringResource(R.string.analysis_part), stringResource(R.string.analysis_unit_start)) {
                Bars(PartOfDay.entries.map { stringResource(it.label) to (a.byPart[it] ?: 0) })
            }
            Card(stringResource(R.string.analysis_weekday), stringResource(R.string.analysis_unit_days)) {
                Bars(a.painDaysByWeekday.map { (d, n) -> d.getDisplayName(TextStyle.FULL, locale).capitalized(locale) to n })
            }
            Card(stringResource(R.string.analysis_more)) {
                a.averageDuration?.let { Fact(stringResource(R.string.fact_duration), it.text(res)) }
                Fact(stringResource(R.string.fact_combined), stringResource(R.string.x_of_y, a.combined, a.total))
                Fact(stringResource(R.string.fact_break), pluralStringResource(R.plurals.days, a.longestBreak, a.longestBreak))
                a.daysSinceLast?.let {
                    Fact(stringResource(R.string.fact_since), if (it == 0) stringResource(R.string.today) else pluralStringResource(R.plurals.days_ago, it, it))
                }
            }
        }
        Text(stringResource(R.string.analysis_note), color = PT.FgText, fontSize = 13.sp, modifier = Modifier.background(PT.Fg.copy(alpha = PT.PanelAlpha)).padding(12.dp))
    }
}

/** Det viktigste i hele setninger. Mønstre nevnes bare når det er nok å bygge på. [advice]: ta med råd om hva som bør oppgis. */
fun findings(a: Analysis, res: Resources, locale: Locale, advice: Boolean = true): List<String> = buildList {
    add(res.getString(R.string.find_days, a.painDays, a.observedDays))
    if (a.observedDays >= 14 && a.painDays > 0) {
        add(res.getString(R.string.find_per_week, String.format(locale, "%.1f", a.painDays * 7.0 / a.observedDays)))
    }
    a.previousPainDays?.let { before ->
        add(
            when {
                a.painDays > before -> res.getString(R.string.find_more, before)
                a.painDays < before -> res.getString(R.string.find_fewer, before)
                else -> res.getString(R.string.find_same)
            },
        )
    }
    if (a.strengthGiven >= MIN_FOR_PATTERN) add(res.getString(R.string.find_strong, a.byStrength[Strength.STRONG] ?: 0, a.strengthGiven))
    a.previousStrongDays?.let { add(res.getString(R.string.find_strong_before, a.strongDays, it)) }
    if (a.medicineDays > 0) add(res.getString(R.string.find_medicine, a.medicineDays, a.observedDays))
    val clear = a.clearMeal
    if (a.total > 0 && (advice || a.mealGiven >= MIN_FOR_PATTERN)) add(
        when {
            a.mealGiven < MIN_FOR_PATTERN -> res.getString(R.string.find_meal_few, MIN_FOR_PATTERN, a.mealGiven)
            clear == Meal.BEFORE -> res.getString(R.string.find_meal_before, a.byMeal[clear] ?: 0, a.mealGiven)
            clear == Meal.AFTER -> res.getString(R.string.find_meal_after, a.byMeal[clear] ?: 0, a.mealGiven)
            else -> res.getString(R.string.find_meal_even, a.byMeal[Meal.BEFORE] ?: 0, a.byMeal[Meal.AFTER] ?: 0)
        },
    )
    a.clearPart?.let { part ->
        val text = when (part) {
            PartOfDay.NIGHT -> R.string.find_night
            PartOfDay.MORNING -> R.string.find_morning
            PartOfDay.AFTERNOON -> R.string.find_afternoon
            PartOfDay.EVENING -> R.string.find_evening
        }
        add(res.getString(text, a.byPart[part] ?: 0, a.total))
    }
}

/** «8 dager, hjalp 5 av 7 ganger» */
fun MedicineUse.text(res: Resources): String {
    val used = res.getQuantityString(R.plurals.days, days, days)
    return if (answered == 0) used else res.getString(R.string.medicine_use, used, helped, answered)
}

@Composable
private fun Card(title: String, unit: String? = null, content: @Composable () -> Unit) {
    Panel {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SectionTitle(title)
            if (unit != null) Text(unit, color = PT.Muted, fontSize = 13.sp)
            content()
        }
    }
}

@Composable
private fun Line(text: String) = Text(text, color = PT.Text)

@Composable
private fun Fact(label: String, value: String) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Text(label, color = PT.Text, modifier = Modifier.weight(1f).padding(end = 8.dp))
        Text(value, color = PT.Text, fontWeight = FontWeight.Bold)
    }
}

/** Liggende søyler med navn foran og tallet bak. Én farge, for navnet står ved hver søyle. */
@Composable
private fun Bars(rows: List<Pair<String, Int>>) {
    val max = maxOf(1, rows.maxOf { it.second })
    rows.forEach { (label, n) ->
        Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = PT.Text, maxLines = 1, modifier = Modifier.width(116.dp))
            Box(Modifier.weight(1f)) {
                if (n > 0) Box(Modifier.fillMaxWidth(n.toFloat() / max).height(14.dp).background(PT.Link))
            }
            Text(n.toString(), color = PT.Text, textAlign = TextAlign.End, modifier = Modifier.width(36.dp))
        }
    }
}

fun Duration.text(res: Resources): String {
    val h = toHours().toInt()
    val m = (toMinutes() % 60).toInt()
    return when {
        h == 0 -> res.getString(R.string.duration_m, m)
        m == 0 -> res.getString(R.string.duration_h, h)
        else -> res.getString(R.string.duration_hm, h, m)
    }
}
