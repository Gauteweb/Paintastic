package app.paintastic.ui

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
import app.paintastic.data.Period
import app.paintastic.data.countPerDay
import java.time.LocalDate
import java.time.format.TextStyle as DateTextStyle
import java.time.temporal.IsoFields

enum class ChartKind { WEEK, MONTH }

/** Uke- eller månedsgraf, med oppsummering. Registreringene vises bare for en valgt dag. */
@Composable
fun ChartScreen(entries: List<PainEntry>, today: LocalDate, kind: ChartKind, onEdit: (String) -> Unit) {
    // 0 = nå, -1 = forrige uke/måned osv.
    var offset by rememberSaveable { mutableIntStateOf(0) }
    val period = when (kind) {
        ChartKind.WEEK -> Period.week(today, offset)
        ChartKind.MONTH -> Period.month(today, offset)
    }
    var selected by rememberSaveable(period.first) { mutableStateOf<LocalDate?>(null) }
    val days = remember(entries, period) { countPerDay(entries, period) }
    val shown = entries.filter { it.date == selected }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Panel {
                PeriodHeader(kind, period, canGoForward = offset < 0, onMove = { offset += it })
                Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.chart_caption), color = PT.Muted, fontSize = 13.sp)
                    PainChart(days, kind, selected, onSelect = { selected = if (selected == it) null else it })
                    Summary(days, today)
                }
            }
        }
        if (selected != null) {
            item {
                Panel {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            SectionTitle(selected!!.dayText(appLocale()))
                            if (shown.isEmpty()) Text(stringResource(R.string.day_empty), color = PT.Text)
                        }
                        PButton(stringResource(R.string.close), { selected = null }, compact = true)
                    }
                }
            }
        } else {
            val text = if (days.all { it.total == 0 }) R.string.period_empty else R.string.day_hint
            item { Panel { Text(stringResource(text), color = PT.Text, modifier = Modifier.padding(12.dp)) } }
        }
        items(shown, key = { it.id }) { e -> EntryRow(e) { EditButton { onEdit(e.id) } } }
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
private fun Summary(days: List<DayCount>, today: LocalDate) {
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
    }
}

/** Stablede søyler, én per dag. Trykk på en dag for å se bare den i listen under. */
@Composable
private fun PainChart(days: List<DayCount>, kind: ChartKind, selected: LocalDate?, onSelect: (LocalDate) -> Unit) {
    val locale = appLocale()
    val measurer = rememberTextMeasurer()
    val axis = TextStyle(color = PT.FgText, fontSize = 12.sp)
    val names = SymptomNames.visible.associateWith { it.displayName() }
    val description = days.filter { it.total > 0 }.joinToString(". ") { day ->
        day.date.dayText(locale) + ": " + day.counts.filterValues { it > 0 }.entries.joinToString { "${names[it.key]} ${it.value}" }
    }.ifEmpty { stringResource(R.string.period_empty) }

    val step = maxOf(1, (days.maxOf { it.total } + 3) / 4)
    val top = step * 4
    val axisWidth = 24.dp

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(200.dp)
            .semantics { contentDescription = description }
            .pointerInput(days) {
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
            val text = measurer.measure(value.toString(), axis)
            drawText(text, topLeft = Offset(left - text.size.width - 6.dp.toPx(), y - text.size.height / 2f))
        }
        days.forEachIndexed { i, day ->
            val center = left + (i + 0.5f) * slot
            var y = plotBottom
            var below = 0f // luft mot delen under, men ikke mot nullinjen
            SymptomNames.visible.forEach { s ->
                val h = (day.counts[s] ?: 0) * unit
                if (h > 0) {
                    // Litt luft mellom delene i stedet for strek rundt dem
                    drawRect(s.color, Offset(center - bar / 2, y - h), Size(bar, h - below))
                    y -= h
                    below = gap
                }
            }
            if (kind == ChartKind.WEEK && day.total > 0) {
                val text = measurer.measure(day.total.toString(), axis.copy(fontWeight = FontWeight.Bold))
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
