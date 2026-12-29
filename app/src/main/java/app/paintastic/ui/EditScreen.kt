package app.paintastic.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.paintastic.R
import app.paintastic.data.PainEntry
import java.io.IOException
import java.time.LocalDate

/** Endre en registrering, på en egen side så det som er fylt ut i «Registrer», ikke blandes inn. */
@Composable
fun EditScreen(entry: PainEntry, today: LocalDate, onSave: (PainEntry) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val form = rememberEntryForm(entry.id, entry)
    BackHandler(onBack = onClose)
    Scaffold(
        containerColor = Color.Transparent,
        topBar = { PTopBar(stringResource(R.string.edit_title)) },
    ) { pad ->
        Box(
            Modifier.padding(pad).consumeWindowInsets(pad).imePadding().fillMaxSize()
                .verticalScroll(rememberScrollState()).padding(12.dp),
        ) {
            EntryForm(form, today) {
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PButton(stringResource(R.string.cancel), onClose, Modifier.weight(1f))
                    PButton(
                        stringResource(R.string.save),
                        onClick = {
                            // Skjulte plager vises ikke i skjemaet, men skal ikke forsvinne av den grunn
                            val hidden = entry.symptoms - SymptomNames.visible.toSet()
                            val changed = entry.copy(
                                date = form.date, start = form.start, end = form.end, symptoms = form.chosen + hidden,
                                meal = form.meal, note = form.note.trim(), edited = System.currentTimeMillis(),
                            )
                            try {
                                onSave(changed)
                                Toast.makeText(context, R.string.saved, Toast.LENGTH_SHORT).show()
                                onClose()
                            } catch (e: IOException) {
                                Toast.makeText(context, R.string.save_failed, Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f), enabled = form.valid, filled = true,
                    )
                }
            }
        }
    }
}

@Composable
fun EditButton(onClick: () -> Unit) {
    IconButton(onClick) { Icon(Icons.Filled.Edit, stringResource(R.string.edit), tint = PT.Link) }
}
