package app.paintastic.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.paintastic.R
import app.paintastic.data.DayCount
import app.paintastic.data.PainEntry
import app.paintastic.data.Strength
import app.paintastic.data.Period
import app.paintastic.data.countPerDay
import app.paintastic.data.medicines
import java.time.LocalDate
import java.time.format.TextStyle as DateTextStyle
import java.time.temporal.IsoFields

/** Hva søylene viser. */
private enum class ChartView(@StringRes val label: Int, @StringRes val caption: Int) {
    COUNT(R.string.chart_count, R.string.chart_caption),
    STRENGTH(R.string.strength_title, R.string.chart_strength_caption),
    MEDICINE(R.string.medicine_title, R.string.chart_medicine_caption),
}

enum class ChartKind { WEEK, MONTH }

/** Uke- eller månedsgraf, med oppsummering. Registreringene vises bare for en valgt dag. */
@Composable
fun ChartScreen(entries: List<PainEntry>, today: LocalDate, kind: ChartKind, onEdit: (String) -> Unit, onDelete: (String) -> Unit) {
    // 0 = nå, -1 = forrige uke/måned osv.
    var offset by rememberSaveable { mutableIntStateOf(0) }
    val period = when (kind) {
        ChartKind.WEEK -> Period.week(today, offset)
        ChartKind.MONTH -> Period.month(today, offset)
    }
    var selected by rememberSaveable(period.first) { mutableStateOf<LocalDate?>(null) }
    val days = remember(entries, period) { countPerDay(entries, period) }
    var chosen by rememberSaveable { mutableStateOf(ChartView.COUNT) }
    // Valgene vises først når det er noe å vise
    val views = ChartView.entries.filter { v ->
        when (v) {
            ChartView.COUNT -> true
            ChartView.STRENGTH -> entries.any { it.strength != null }
            ChartView.MEDICINE -> entries.any { it.medicine.isNotEmpty() }
        }
    }
    val view = chosen.takeIf { it in views } ?: ChartView.COUNT
    val onlyMedicine = view == ChartView.MEDICINE
    val relevant = if (onlyMedicine) entries.filter { it.medicine.isNotEmpty() } else entries
    val shown = relevant.filter { it.date == selected }
    val inPeriod = relevant.filter { it.date in period }
    val taken = if (onlyMedicine) inPeriod.groupBy({ it.date }, { it.medicine }) else null
    val strongest = if (view == ChartView.STRENGTH) inPeriod.filterNot { it.onlyMedicine }.groupBy { it.date }.mapValues { (_, day) -> day.mapNotNull { it.strength }.maxOrNull() } else null

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Panel {
                PeriodHeader(kind, period, canGoForward = offset < 0, onMove = { offset += it })
                Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (views.size > 1) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            views.forEach { v -> PButton(stringResource(v.label), { chosen = v }, Modifier.weight(1f), filled = v == view, compact = true) }
                        }
                    }
                    Text(stringResource(view.caption), color = PT.Muted, fontSize = 13.sp)
                    PainChart(days, kind, selected, strongest, taken, onSelect = { selected = if (selected == it) null else it })
                    if (onlyMedicine) MedicineSummary(days, inPeriod, today) else Summary(days, inPeriod, today)
                }
            }
        }
        if (selected != null) {
            item {
                Panel {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            SectionTitle(selected!!.dayText(appLocale()))
                            if (shown.isEmpty()) Text(stringResource(if (onlyMedicine) R.string.day_no_medicine else R.string.day_empty), color = PT.Text)
                        }
                        PButton(stringResource(R.string.close), { selected = null }, compact = true)
                    }
                }
            }
        } else {
            val text = if (inPeriod.isNotEmpty()) R.string.day_hint else if (onlyMedicine) R.string.period_no_medicine else R.string.day_hint
            item { Panel { Text(stringResource(text), color = PT.Text, modifier = Modifier.padding(12.dp)) } }
        }
        items(shown, key = { it.id }) { e -> EntryRow(e) { EntryActions(e, onEdit, onDelete) } }
    }
}

@Composable
private fun PeriodHeader(kind: ChartKind, period: Period, canGoForward: Boolean, onMove: (Int) -> Unit) {
    val locale = appLocale()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onMove(-1) }) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.previous), tint = PT.Link)
        }
        Column(Modifier.weight(1f).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            when (kind) {
                ChartKind.WEEK -> {
                    SectionTitle(stringResource(R.string.week_title, period.first.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)))
                    Text(
                        "${period.first.shortText(locale)} – ${period.last.shortText(locale)}",
                        color = PT.FgText, fontSize = 13.sp, textAlign = TextAlign.Center,
                    )
                }
                ChartKind.MONTH -> SectionTitle(period.first.monthText(locale))
            }
        }
        IconButton(onClick = { onMove(1) }, enabled = canGoForward) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next), tint = PT.Link,
                modifier = Modifier.alpha(if (canGoForward) 1f else 0.3f),
            )
        }
    }
}

/** Fargeforklaring og antall dager med hver plage. */
@Composable
private fun Summary(days: List<DayCount>, entries: List<PainEntry>, today: LocalDate) {
    val passed = days.count { it.date <= today }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(R.string.days_with_pain, days.count { it.total > 0 }, passed),
            color = PT.Text, fontWeight = FontWeight.Bold,
        )
        SymptomNames.visible.forEach { s ->
            val n = days.count { (it.counts[s] ?: 0) > 0 }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Swatch(s)
                Text(s.displayName(), color = PT.Text, modifier = Modifier.padding(start = 8.dp).weight(1f))
                Text(pluralStringResource(R.plurals.days, n, n), color = PT.Text)
            }
        }
        for ((label, n) in listOf(
            R.string.strong_days to entries.filter { it.strength == Strength.STRONG }.distinctBy { it.date }.size,
            R.string.medicine_title to entries.filter { it.medicine.isNotEmpty() }.distinctBy { it.date }.size,
        )) {
            if (n > 0) Row {
                Text(stringResource(label), color = PT.Text, modifier = Modifier.weight(1f))
                Text(pluralStringResource(R.plurals.days, n, n), color = PT.Text)
            }
        }
    }
}

/** Antall dager med medisin, i alt og for hver av dem. */
@Composable
private fun MedicineSummary(days: List<DayCount>, entries: List<PainEntry>, today: LocalDate) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(R.string.days_with_medicine, entries.distinctBy { it.date }.size, days.count { it.date <= today }),
            color = PT.Text, fontWeight = FontWeight.Bold,
        )
        entries.medicines().sortedByDescending { it.days }.forEach { m ->
            Row {
                Text(m.name, color = PT.Text, modifier = Modifier.weight(1f).padding(end = 8.dp))
                Text(pluralStringResource(R.plurals.days, m.days, m.days), color = PT.Text)
            }
        }
    }
}

/** Stablede søyler, én per dag, eller den sterkeste smerten hver dag når [strongest] er satt, eller medisinene hver dag når [taken] er satt. Trykk på en dag for å se bare den i listen under. */
@Composable
private fun PainChart(days: List<DayCount>, kind: ChartKind, selected: LocalDate?, strongest: Map<LocalDate, Strength?>?, taken: Map<LocalDate, List<String>>?, onSelect: (LocalDate) -> Unit) {
    val locale = appLocale()
    val measurer = rememberTextMeasurer()
    val axis = TextStyle(color = PT.FgText, fontSize = 12.sp)
    val names = SymptomNames.visible.associateWith { it.displayName() }
    val strengths = Strength.entries.associateWith { stringResource(it.label) }
    val unknown = stringResource(R.string.meal_unknown)
    fun DayCount.shownTotal() = if (taken != null) taken[date].orEmpty().size else total
    val description = days.filter { it.shownTotal() > 0 }.joinToString(". ") { day ->
        day.date.dayText(locale) + ": " + if (taken != null) taken.getValue(day.date).joinToString() else if (strongest != null) strengths[strongest[day.date]] ?: unknown else day.counts.filterValues { it > 0 }.entries.joinToString { "${names[it.key]} ${it.value}" }
    }.ifEmpty { stringResource(if (taken != null) R.string.period_no_medicine else R.string.period_empty) }

    val step = if (strongest != null) 1 else maxOf(1, (days.maxOf { it.shownTotal() } + 3) / 4)
    val top = if (strongest != null) Strength.entries.size else step * 4
    val axisWidth = if (strongest != null) 60.dp else 24.dp

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(200.dp)
            .semantics { contentDescription = description }
            .pointerInput(days, axisWidth) {
                detectTapGestures { pos ->
                    val slot = (size.width - axisWidth.toPx()) / days.size
                    val index = ((pos.x - axisWidth.toPx()) / slot).toInt()
                    if (pos.x >= axisWidth.toPx()) days.getOrNull(index)?.let { onSelect(it.date) }
                }
            },
    ) {
        val left = axisWidth.toPx()
        val labelHeight = measurer.measure("0", axis).size.height
        val plotTop = labelHeight + 4.dp.toPx()
        val plotBottom = size.height - labelHeight - 6.dp.toPx()
        val unit = (plotBottom - plotTop) / top
        val slot = (size.width - left) / days.size
        val bar = minOf(24.dp.toPx(), slot * 0.7f)
        val gap = 2.dp.toPx()

        days.indexOfFirst { it.date == selected }.takeIf { it >= 0 }?.let { i ->
            drawRect(PT.PressedBg, Offset(left + i * slot, 0f), Size(slot, size.height))
        }
        for (value in 0..top step step) {
            val y = plotBottom - value * unit
            drawLine(PT.Border.copy(alpha = if (value == 0) 0.8f else 0.25f), Offset(left, y), Offset(size.width, y), 1.dp.toPx())
            val label = if (strongest == null) value.toString() else if (value == 0) "" else strengths.getValue(Strength.entries[value - 1])
            val text = measurer.measure(label, axis)
            drawText(text, topLeft = Offset(left - text.size.width - 6.dp.toPx(), y - text.size.height / 2f))
        }
        days.forEachIndexed { i, day ->
            val center = left + (i + 0.5f) * slot
            var y = plotBottom
            var below = 0f // luft mot delen under, men ikke mot nullinjen
            if (strongest != null && day.date in strongest) {
                val h = strongest[day.date]?.let { (it.ordinal + 1) * unit } ?: 3.dp.toPx()
                drawRect(if (strongest[day.date] == null) PT.Muted else PT.Link, Offset(center - bar / 2, y - h), Size(bar, h))
            }
            if (taken != null) {
                val h = day.shownTotal() * unit
                if (h > 0) drawRect(PT.Link, Offset(center - bar / 2, y - h), Size(bar, h))
                y -= h
            } else if (strongest == null) SymptomNames.visible.forEach { s ->
                val h = (day.counts[s] ?: 0) * unit
                if (h > 0) {
                    // Litt luft mellom delene i stedet for strek rundt dem
                    drawRect(s.color, Offset(center - bar / 2, y - h), Size(bar, h - below))
                    y -= h
                    below = gap
                }
            }
            if (kind == ChartKind.WEEK && strongest == null && day.shownTotal() > 0) {
                val text = measurer.measure(day.shownTotal().toString(), axis.copy(fontWeight = FontWeight.Bold))
                drawText(text, topLeft = Offset(center - text.size.width / 2f, y - text.size.height - 2.dp.toPx()))
            }
            val label = when (kind) {
                ChartKind.WEEK -> day.date.dayOfWeek.getDisplayName(DateTextStyle.SHORT, locale).trimEnd('.')
                ChartKind.MONTH -> day.date.dayOfMonth.takeIf { it % 7 == 1 }?.toString()
            }
            if (label != null) {
                val text = measurer.measure(label, axis)
                drawText(text, topLeft = Offset(center - text.size.width / 2f, size.height - text.size.height))
            }
        }
    }
}
