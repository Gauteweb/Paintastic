package app.paintastic.ui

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

/** Én registrering: dag, tidsrom og hva som gjorde vondt. */
@Composable
fun EntryRow(entry: PainEntry, trailing: @Composable () -> Unit = {}) {
    Panel {
        Row(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(entry.date.dayText(appLocale()), color = PT.Text, fontWeight = FontWeight.Bold)
                Text("${entry.start.clockText()}–${entry.end.clockText()}", color = PT.FgText)
                entry.meal?.let { Text(stringResource(it.label), color = PT.FgText) }
                entry.symptoms.sorted().forEach { s ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Swatch(s, 10.dp)
                        Text(s.displayName(), color = PT.Text, modifier = Modifier.padding(start = 8.dp))
                    }
                }
                if (entry.note.isNotEmpty()) {
                    Text(entry.note, color = PT.Text, fontStyle = FontStyle.Italic, modifier = Modifier.padding(top = 4.dp))
                }
            }
            trailing()
        }
    }
}

/** Dialog i samme stil som i Feditastic: skarpe hjørner og tynn kant. */
@Composable
fun PDialog(
    title: String,
    confirm: String,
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
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm, color = PT.Link) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismiss, color = PT.Link) } },
    )
}
