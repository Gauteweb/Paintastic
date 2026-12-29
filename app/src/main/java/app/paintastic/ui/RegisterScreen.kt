package app.paintastic.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.paintastic.R
import app.paintastic.data.AvailableUpdate
import app.paintastic.data.PainEntry
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

@Composable
fun RegisterScreen(
    entries: List<PainEntry>,
    today: LocalDate,
    update: AvailableUpdate?,
    clock: () -> LocalDateTime,
    onAdd: (PainEntry) -> Unit,
    onDelete: (String) -> Unit,
    onEdit: (String) -> Unit,
) {
    val context = LocalContext.current
    // Forslag: den siste timen. Nullstilles når det blir en ny dag.
    val suggested = rememberSaveable(today) { clock().truncatedTo(ChronoUnit.HOURS).minusHours(1) }
    val form = rememberEntryForm(
        today, PainEntry(suggested.toLocalDate(), suggested.toLocalTime(), suggested.toLocalTime().plusHours(1), emptySet(), id = ""),
    )
    val focus = LocalFocusManager.current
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
            EntryForm(form, today) {
                PButton(
                    stringResource(R.string.save),
                    onClick = {
                        val entry = PainEntry(form.date, form.start, form.end, form.chosen, form.meal, form.note.trim())
                        if (change(R.string.saved) { onAdd(entry) }) {
                            form.symptoms = arrayListOf()
                            form.meal = null
                            form.note = ""
                            focus.clearFocus()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    enabled = form.valid,
                    filled = true,
                )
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
                EditButton { onEdit(entry.id) }
                IconButton(onClick = { deleteId = entry.id }) {
                    Icon(Icons.Filled.Delete, stringResource(R.string.delete), tint = PT.Link)
                }
            }
        }
    }
}
