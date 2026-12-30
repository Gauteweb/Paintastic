package app.paintastic.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.paintastic.R
import app.paintastic.data.Helped
import app.paintastic.data.Meal
import app.paintastic.data.PainEntry
import app.paintastic.data.Strength
import app.paintastic.data.Symptom
import app.paintastic.data.medicines
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

private enum class Preset(@StringRes val label: Int, val start: LocalTime, val end: LocalTime) {
    NIGHT(R.string.preset_night, LocalTime.of(0, 0), LocalTime.of(6, 0)),
    MORNING(R.string.preset_morning, LocalTime.of(6, 0), LocalTime.of(12, 0)),
    AFTERNOON(R.string.preset_afternoon, LocalTime.of(12, 0), LocalTime.of(18, 0)),
    EVENING(R.string.preset_evening, LocalTime.of(18, 0), LocalTime.of(0, 0)),
}

private enum class Picker { DATE, START, END }

private const val MAX_MEDICINE = 60

/** Navnene på de siste medisinene som er brukt. */
fun recentMedicines(entries: List<PainEntry>): List<String> = entries.medicines().take(4).map { it.name }

/** Det som er fylt ut i skjemaet. */
class EntryFormState(
    date: MutableState<LocalDate>, start: MutableState<LocalTime>, end: MutableState<LocalTime>,
    symptoms: MutableState<ArrayList<Symptom>>, meal: MutableState<Meal?>, note: MutableState<String>,
    strength: MutableState<Strength?>, medicine: MutableState<String>, helped: MutableState<Helped?>,
    onlyMedicine: MutableState<Boolean>,
) {
    var date by date
    var start by start
    var end by end
    var symptoms by symptoms
    var meal by meal
    var note by note
    var strength by strength
    var medicine by medicine
    var helped by helped

    /** Medisin uten å ha vondt. Da gjelder bare dag, ett klokkeslett, notat og medisin. */
    var onlyMedicine by onlyMedicine

    /** [entry] med det som er fylt ut her. */
    fun applyTo(entry: PainEntry) = entry.copy(
        date = date, start = start, end = if (onlyMedicine) start else end, symptoms = chosen,
        meal = meal.takeUnless { onlyMedicine }, note = note.trim(), strength = strength.takeUnless { onlyMedicine },
        medicine = medicine.trim(), helped = helped.takeIf { medicine.isNotBlank() && !onlyMedicine },
    )

    /** Tømmer skjemaet etter lagring. Dag og tidsrom blir stående. */
    fun clear() {
        symptoms = arrayListOf()
        meal = null
        note = ""
        strength = null
        medicine = ""
        helped = null
        onlyMedicine = false
    }

    /** En plage kan bli skjult i innstillingene mens den er krysset av. */
    val chosen: Set<Symptom> get() = if (onlyMedicine) emptySet() else symptoms.filter { it in SymptomNames.visible }.toSet()
    val valid: Boolean get() = if (onlyMedicine) medicine.isNotBlank() else chosen.isNotEmpty() && start != end
}

/** Husker skjemaet, og starter på nytt fra [initial] når [key] endres. */
@Composable
fun rememberEntryForm(key: Any, initial: PainEntry) = EntryFormState(
    rememberSaveable(key) { mutableStateOf(initial.date) },
    rememberSaveable(key) { mutableStateOf(initial.start) },
    rememberSaveable(key) { mutableStateOf(initial.end) },
    rememberSaveable(key) { mutableStateOf(ArrayList(initial.symptoms)) },
    rememberSaveable(key) { mutableStateOf(initial.meal) },
    rememberSaveable(key) { mutableStateOf(initial.note) },
    rememberSaveable(key) { mutableStateOf(initial.strength) },
    rememberSaveable(key) { mutableStateOf(initial.medicine) },
    rememberSaveable(key) { mutableStateOf(initial.helped) },
    rememberSaveable(key) { mutableStateOf(initial.onlyMedicine) },
)

/** Feltene i en registrering, både for en ny og når en gammel endres. [medicines] er forslag, [buttons] kommer nederst. */
@Composable
fun EntryForm(form: EntryFormState, today: LocalDate, medicines: List<String>, buttons: @Composable () -> Unit) {
    var picker by rememberSaveable { mutableStateOf<Picker?>(null) }
    when (picker) {
        Picker.DATE -> DateDialog(form.date, today, onPick = { form.date = it; picker = null }, onDismiss = { picker = null })
        Picker.START -> TimeDialog(if (form.onlyMedicine) R.string.medicine_when else R.string.time_from_title, form.start, { form.start = it; picker = null }) { picker = null }
        Picker.END -> TimeDialog(R.string.time_to_title, form.end, { form.end = it; picker = null }) { picker = null }
        null -> Unit
    }
    Panel {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Tar imot fokus når appen åpnes. Ellers får notatfeltet det, og skjemaet ruller ned dit
            SectionTitle(stringResource(R.string.what_hurts), Modifier.focusTarget())
            SymptomNames.visible.forEach { s ->
                CheckRow(s.displayName(), s in form.symptoms, s) { on ->
                    form.symptoms = ArrayList(if (on) form.symptoms + s else form.symptoms - s)
                    if (on) form.onlyMedicine = false
                }
            }
            CheckRow(stringResource(R.string.only_medicine), form.onlyMedicine) { on ->
                form.onlyMedicine = on
                if (on) form.symptoms = arrayListOf()
            }

            if (!form.onlyMedicine) {
                SectionTitle(stringResource(R.string.which_strength), Modifier.padding(top = 8.dp))
                Options(Strength.entries, form.strength, { it.label }) { form.strength = it }
            }

            SectionTitle(stringResource(R.string.which_day), Modifier.padding(top = 8.dp))
            PButton(form.date.dayText(appLocale()), { picker = Picker.DATE }, Modifier.fillMaxWidth(), icon = Icons.Filled.CalendarMonth)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PButton(stringResource(R.string.today), { form.date = today }, Modifier.weight(1f), filled = form.date == today)
                PButton(
                    stringResource(R.string.yesterday), { form.date = today.minusDays(1) }, Modifier.weight(1f),
                    filled = form.date == today.minusDays(1),
                )
            }

            if (form.onlyMedicine) {
                SectionTitle(stringResource(R.string.medicine_when), Modifier.padding(top = 8.dp))
                PButton(form.start.clockText(), { picker = Picker.START }, Modifier.fillMaxWidth(), icon = Icons.Filled.Schedule)
            } else {
                SectionTitle(stringResource(R.string.which_time), Modifier.padding(top = 8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PButton(stringResource(R.string.time_from, form.start.clockText()), { picker = Picker.START }, Modifier.weight(1f), icon = Icons.Filled.Schedule)
                    PButton(stringResource(R.string.time_to, form.end.clockText()), { picker = Picker.END }, Modifier.weight(1f), icon = Icons.Filled.Schedule)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Preset.entries.forEach { p ->
                        PButton(
                            stringResource(p.label), { form.start = p.start; form.end = p.end }, Modifier.weight(1f),
                            filled = form.start == p.start && form.end == p.end, compact = true,
                        )
                    }
                }
                if (form.start == form.end) {
                    Text(stringResource(R.string.same_time), color = PT.Text)
                } else if (form.end < form.start && form.end != LocalTime.MIDNIGHT) {
                    Text(stringResource(R.string.next_day), color = PT.Muted)
                }

                SectionTitle(stringResource(R.string.which_meal), Modifier.padding(top = 8.dp))
                Options(Meal.entries, form.meal, { it.label }) { form.meal = it }
            }

            SectionTitle(stringResource(R.string.note_title), Modifier.padding(top = 8.dp))
            OutlinedTextField(
                value = form.note,
                onValueChange = { form.note = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.note_hint)) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                maxLines = 5,
                shape = RectangleShape,
                colors = ptFieldColors(),
            )

            SectionTitle(stringResource(if (form.onlyMedicine) R.string.which_medicine_required else R.string.which_medicine), Modifier.padding(top = 8.dp))
            OutlinedTextField(
                value = form.medicine,
                onValueChange = { form.medicine = it.take(MAX_MEDICINE) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.medicine_hint)) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                singleLine = true,
                shape = RectangleShape,
                colors = ptFieldColors(),
            )
            // De siste som er brukt, så man slipper å skrive det samme hver gang
            val suggestions = medicines.filter { it != form.medicine }
            if (suggestions.isNotEmpty() && form.medicine.isBlank()) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    suggestions.forEach { m -> PButton(m, { form.medicine = m }, compact = true) }
                }
            }
            if (form.medicine.isNotBlank() && !form.onlyMedicine) {
                Text(stringResource(R.string.did_help), color = PT.Text)
                Options(Helped.entries, form.helped, { it.label }) { form.helped = it }
            }

            buttons()
        }
    }
}

/** Valgfrie knapper på rad. Nytt trykk på det valgte fjerner valget. */
@Composable
private fun <T> Options(all: List<T>, chosen: T?, label: (T) -> Int, onChoose: (T?) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        all.forEach { o -> PButton(stringResource(label(o)), { onChoose(if (chosen == o) null else o) }, Modifier.weight(1f), filled = chosen == o) }
    }
}

/** Avkrysning i Feditastic-stil: ramme som blir tydelig, og en hake, når den er valgt. Fargen til [symptom] vises foran. */
@Composable
private fun CheckRow(label: String, checked: Boolean, symptom: Symptom? = null, onChange: (Boolean) -> Unit) {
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
        if (symptom != null) Swatch(symptom, 14.dp)
        Text(
            label, color = PT.Text,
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
