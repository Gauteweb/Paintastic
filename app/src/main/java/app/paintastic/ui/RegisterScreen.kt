package app.paintastic.ui

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.paintastic.R
import app.paintastic.data.AvailableUpdate
import app.paintastic.data.Meal
import app.paintastic.data.PainEntry
import app.paintastic.data.Symptom
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

private enum class Preset(@StringRes val label: Int, val start: LocalTime, val end: LocalTime) {
    NIGHT(R.string.preset_night, LocalTime.of(0, 0), LocalTime.of(6, 0)),
    MORNING(R.string.preset_morning, LocalTime.of(6, 0), LocalTime.of(12, 0)),
    AFTERNOON(R.string.preset_afternoon, LocalTime.of(12, 0), LocalTime.of(18, 0)),
    EVENING(R.string.preset_evening, LocalTime.of(18, 0), LocalTime.of(0, 0)),
}

private enum class Picker { DATE, START, END }

@Composable
fun RegisterScreen(
    entries: List<PainEntry>,
    today: LocalDate,
    update: AvailableUpdate?,
    clock: () -> LocalDateTime,
    onAdd: (PainEntry) -> Unit,
    onDelete: (String) -> Unit,
) {
    val context = LocalContext.current
    // Forslag: den siste timen. Nullstilles når det blir en ny dag.
    val suggested = rememberSaveable(today) { clock().truncatedTo(ChronoUnit.HOURS).minusHours(1) }
    var date by rememberSaveable(today) { mutableStateOf(suggested.toLocalDate()) }
    var start by rememberSaveable(today) { mutableStateOf(suggested.toLocalTime()) }
    var end by rememberSaveable(today) { mutableStateOf(suggested.toLocalTime().plusHours(1)) }
    var symptoms by rememberSaveable(today) { mutableStateOf(arrayListOf<Symptom>()) }
    var meal by rememberSaveable(today) { mutableStateOf<Meal?>(null) }
    var note by rememberSaveable(today) { mutableStateOf("") }
    val focus = LocalFocusManager.current
    // En plage kan bli skjult i innstillingene mens den er krysset av
    val chosen = symptoms.filter { it in SymptomNames.visible }.toSet()
    var picker by rememberSaveable { mutableStateOf<Picker?>(null) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var deleteId by rememberSaveable { mutableStateOf<String?>(null) }

    /** Kjører en endring i lageret og sier fra om det gikk bra. */
    fun change(success: Int?, action: () -> Unit): Boolean {
        val message = try {
            action()
            success
        } catch (e: IOException) {
            R.string.save_failed
        }
        message?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
        return message == success
    }

    when (picker) {
        Picker.DATE -> DateDialog(date, today, onPick = { date = it; picker = null }, onDismiss = { picker = null })
        Picker.START -> TimeDialog(R.string.time_from_title, start, { start = it; picker = null }) { picker = null }
        Picker.END -> TimeDialog(R.string.time_to_title, end, { end = it; picker = null }) { picker = null }
        null -> Unit
    }
    entries.firstOrNull { it.id == deleteId }?.let { entry ->
        PDialog(
            title = stringResource(R.string.delete_title),
            confirm = stringResource(R.string.delete),
            onConfirm = { change(null) { onDelete(entry.id) }; deleteId = null },
            onDismiss = { deleteId = null },
        ) { EntryRow(entry) }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (update != null) item { UpdateBanner(update) }
        item {
            Panel {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(stringResource(R.string.what_hurts))
                    SymptomNames.visible.forEach { s ->
                        SymptomBox(s, s in symptoms) { on ->
                            symptoms = ArrayList(if (on) symptoms + s else symptoms - s)
                        }
                    }

                    SectionTitle(stringResource(R.string.which_day), Modifier.padding(top = 8.dp))
                    PButton(date.dayText(appLocale()), { picker = Picker.DATE }, Modifier.fillMaxWidth(), icon = Icons.Filled.CalendarMonth)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PButton(stringResource(R.string.today), { date = today }, Modifier.weight(1f), filled = date == today)
                        PButton(
                            stringResource(R.string.yesterday), { date = today.minusDays(1) }, Modifier.weight(1f),
                            filled = date == today.minusDays(1),
                        )
                    }

                    SectionTitle(stringResource(R.string.which_time), Modifier.padding(top = 8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PButton(stringResource(R.string.time_from, start.clockText()), { picker = Picker.START }, Modifier.weight(1f), icon = Icons.Filled.Schedule)
                        PButton(stringResource(R.string.time_to, end.clockText()), { picker = Picker.END }, Modifier.weight(1f), icon = Icons.Filled.Schedule)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Preset.entries.forEach { p ->
                            PButton(
                                stringResource(p.label), { start = p.start; end = p.end }, Modifier.weight(1f),
                                filled = start == p.start && end == p.end, compact = true,
                            )
                        }
                    }
                    if (start == end) {
                        Text(stringResource(R.string.same_time), color = PT.Text)
                    } else if (end < start && end != LocalTime.MIDNIGHT) {
                        Text(stringResource(R.string.next_day), color = PT.Muted)
                    }

                    SectionTitle(stringResource(R.string.which_meal), Modifier.padding(top = 8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Meal.entries.forEach { m ->
                            // Nytt trykk på det valgte fjerner valget
                            PButton(
                                stringResource(m.label), { meal = if (meal == m) null else m }, Modifier.weight(1f),
                                filled = meal == m,
                            )
                        }
                    }

                    SectionTitle(stringResource(R.string.note_title), Modifier.padding(top = 8.dp))
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(stringResource(R.string.note_hint)) },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        maxLines = 5,
                        shape = RectangleShape,
                        colors = ptFieldColors(),
                    )

                    PButton(
                        stringResource(R.string.save),
                        onClick = {
                            val entry = PainEntry(date, start, end, chosen, meal, note.trim())
                            if (change(R.string.saved) { onAdd(entry) }) {
                                symptoms = arrayListOf()
                                meal = null
                                note = ""
                                focus.clearFocus()
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        enabled = chosen.isNotEmpty() && start != end,
                        filled = true,
                    )
                }
            }
        }
        item {
            PButton(
                stringResource(if (showHistory) R.string.history_hide else R.string.history_show),
                onClick = { showHistory = !showHistory },
                modifier = Modifier.fillMaxWidth(),
                icon = if (showHistory) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
            )
        }
        if (showHistory && entries.isEmpty()) {
            item { Panel { Text(stringResource(R.string.recent_empty), color = PT.Text, modifier = Modifier.padding(12.dp)) } }
        }
        if (showHistory) items(entries, key = { it.id }) { entry ->
            EntryRow(entry) {
                IconButton(onClick = { deleteId = entry.id }) {
                    Icon(Icons.Filled.Delete, stringResource(R.string.delete), tint = PT.Link)
                }
            }
        }
    }
}

/** Avkrysning i Feditastic-stil: ramme som blir tydelig, og en hake, når den er valgt. */
@Composable
private fun SymptomBox(symptom: Symptom, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .border(1.dp, if (checked) PT.Border else PT.Border.copy(alpha = 0.35f))
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Swatch(symptom, 14.dp)
        Text(
            symptom.displayName(), color = PT.Text,
            fontWeight = if (checked) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        if (checked) Icon(Icons.Filled.Check, null, tint = PT.TopBarText, modifier = Modifier.size(22.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateDialog(date: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    // Datovelgeren regner i UTC-millisekunder
    fun LocalDate.millis() = atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
    val locale = appLocale()
    val state = remember { DatePickerState(
        locale = locale,
        initialSelectedDateMillis = date.millis(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= today.millis()
            override fun isSelectableYear(year: Int) = year <= today.year
        },
    ) }
    DatePickerDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.border(1.dp, PT.Border),
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                },
                enabled = state.selectedDateMillis != null,
            ) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) { DatePicker(state, showModeToggle = false) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(@StringRes title: Int, time: LocalTime, onPick: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(time.hour, time.minute, is24Hour = true)
    PDialog(
        title = stringResource(title),
        confirm = stringResource(R.string.ok),
        onConfirm = { onPick(LocalTime.of(state.hour, state.minute)) },
        onDismiss = onDismiss,
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            TimePicker(state)
        }
    }
}
