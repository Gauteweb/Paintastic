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
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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

/** Så mange av de siste registreringene viser historikken først, og så mange til for hvert trykk på «Vis flere». */
private const val HISTORY_FIRST = 10
private const val HISTORY_MORE = 20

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
    val medicines = remember(entries) { recentMedicines(entries) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var historyCount by rememberSaveable { mutableIntStateOf(HISTORY_FIRST) }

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

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (update != null) item { UpdateBanner(update) }
        item {
            EntryForm(form, today, medicines) {
                PButton(
                    stringResource(R.string.save),
                    onClick = {
                        val entry = form.applyTo(PainEntry(form.date, form.start, form.end, form.chosen))
                        if (change(R.string.saved) { onAdd(entry) }) {
                            form.clear()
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
                onClick = { showHistory = !showHistory; historyCount = HISTORY_FIRST },
                modifier = Modifier.fillMaxWidth(),
                icon = if (showHistory) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
            )
        }
        if (showHistory && entries.isEmpty()) {
            item { Panel { Text(stringResource(R.string.recent_empty), color = PT.Text, modifier = Modifier.padding(12.dp)) } }
        }
        if (showHistory) items(entries.take(historyCount), key = { it.id }) { entry ->
            EntryRow(entry) { EntryActions(entry, onEdit, onDelete) }
        }
        if (showHistory && entries.size > historyCount) item {
            PButton(stringResource(R.string.history_more), { historyCount += HISTORY_MORE }, Modifier.fillMaxWidth(), icon = Icons.Filled.ExpandMore)
        }
    }
}
