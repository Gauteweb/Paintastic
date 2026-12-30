package app.paintastic.ui

import java.io.IOException
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.Icons
import android.widget.Toast
import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.paintastic.R
import app.paintastic.data.PainEntry
import app.paintastic.data.Symptom
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ClockFormat = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

fun LocalTime.clockText(): String = format(ClockFormat)

@Composable
fun Swatch(symptom: Symptom, size: Dp = 12.dp) {
    Box(Modifier.size(size).background(symptom.color))
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, color = PT.TopBarText, fontWeight = FontWeight.Bold, modifier = modifier)
}

/** «09:00–11:30», eller bare klokkeslettet for medisin uten vondt. */
fun PainEntry.timeText(): String = if (onlyMedicine) start.clockText() else "${start.clockText()}–${end.clockText()}"

/** «Medisin: Paracet (hjalp litt)», eller null når ikke noe er oppgitt. */
fun PainEntry.medicineText(res: Resources): String? = when {
    medicine.isEmpty() -> null
    helped == null -> res.getString(R.string.medicine_line, medicine)
    else -> res.getString(R.string.medicine_line_helped, medicine, res.getString(helped.text))
}

/** Knappene for å endre og slette [entry]. Sletting må bekreftes. */
@Composable
fun EntryActions(entry: PainEntry, onEdit: (String) -> Unit, onDelete: (String) -> Unit) {
    val context = LocalContext.current
    var deleting by rememberSaveable(entry.id) { mutableStateOf(false) }
    EditButton { onEdit(entry.id) }
    IconButton(onClick = { deleting = true }) {
        Icon(Icons.Filled.Delete, stringResource(R.string.delete), tint = PT.Link)
    }
    if (deleting) {
        PDialog(
            title = stringResource(R.string.delete_title),
            confirm = stringResource(R.string.delete),
            onConfirm = {
                deleting = false
                try {
                    onDelete(entry.id)
                } catch (e: IOException) {
                    Toast.makeText(context, R.string.save_failed, Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { deleting = false },
        ) { EntryRow(entry) }
    }
}

/** Én registrering: dag, tidsrom og hva som gjorde vondt. */
@Composable
fun EntryRow(entry: PainEntry, trailing: @Composable () -> Unit = {}) {
    Panel {
        Row(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(entry.date.dayText(appLocale()), color = PT.Text, fontWeight = FontWeight.Bold)
                Text(entry.timeText(), color = PT.FgText)
                if (entry.onlyMedicine) Text(stringResource(R.string.no_pain), color = PT.FgText)
                entry.strength?.let { Text(stringResource(R.string.strength_line, stringResource(it.label)), color = PT.FgText) }
                entry.meal?.let { Text(stringResource(it.label), color = PT.FgText) }
                entry.symptoms.sorted().forEach { s ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Swatch(s, 10.dp)
                        Text(s.displayName(), color = PT.Text, modifier = Modifier.padding(start = 8.dp))
                    }
                }
                entry.medicineText(LocalContext.current.resources)?.let { Text(it, color = PT.Text, modifier = Modifier.padding(top = 4.dp)) }
                if (entry.note.isNotEmpty()) {
                    Text(entry.note, color = PT.Text, fontStyle = FontStyle.Italic, modifier = Modifier.padding(top = 4.dp))
                }
            }
            trailing()
        }
    }
}

/** Dialog i samme stil som i Feditastic: skarpe hjørner og tynn kant. Uten [confirm] ligger valgene i [content]. */
@Composable
fun PDialog(
    title: String,
    confirm: String?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismiss: String = stringResource(R.string.cancel),
    content: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.border(1.dp, PT.Border),
        containerColor = PT.Fg,
        title = { Text(title, color = PT.TopBarText, fontWeight = FontWeight.Bold) },
        text = content,
        confirmButton = { if (confirm != null) TextButton(onClick = onConfirm) { Text(confirm, color = PT.Link) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismiss, color = PT.Link) } },
    )
}
