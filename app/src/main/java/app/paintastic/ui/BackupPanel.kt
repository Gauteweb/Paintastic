package app.paintastic.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import app.paintastic.R
import app.paintastic.Reminder
import app.paintastic.data.Background
import app.paintastic.data.Backup
import app.paintastic.data.EntryStore
import app.paintastic.data.PainEntry
import app.paintastic.data.Settings
import app.paintastic.data.Symptom
import app.paintastic.data.newerThan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.LocalDate

private const val DRIVE = "com.google.android.apps.docs"

/** Kopien som sist ble gitt til Google Disk. Den må ligge her til Disk har lest den. */
fun backupFolder(context: Context) = File(context.cacheDir, "backup")

private fun driveIntent() = Intent(Intent.ACTION_SEND).setType("application/json").setPackage(DRIVE)

/** Lagre alt til en fil brukeren selv plasserer, og hente det inn igjen. Telefonens filvelger gjør at det ikke trengs tillatelser. */
@Composable
fun BackupPanel(store: EntryStore, onRestored: () -> Unit, onErased: () -> Unit) {
    val context = LocalContext.current
    val scope = LocalLifecycleOwner.current.lifecycleScope
    var found by remember { mutableStateOf<Backup?>(null) }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val text = currentBackup(store).encode()
            val message = try {
                withContext(Dispatchers.IO) { context.write(uri) { it.write(text.toByteArray()) } }
                R.string.backup_saved
            } catch (e: IOException) {
                R.string.save_failed
            }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }
    val fileName = "Paintastic-${LocalDate.now()}.json"
    val hasDrive = remember { context.packageManager.queryIntentActivities(driveIntent(), 0).isNotEmpty() }
    var choosing by rememberSaveable { mutableStateOf(false) }

    /** Åpner opplastingen i Disk-appen. Den sier selv fra når filen er lastet opp; vi får ikke vite det. */
    fun toDrive() = scope.launch {
        val text = currentBackup(store).encode()
        try {
            val uri = withContext(Dispatchers.IO) {
                val folder = backupFolder(context)
                folder.deleteRecursively() // bare den siste kopien blir liggende
                folder.mkdirs()
                val file = File(folder, fileName)
                file.writeText(text)
                FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            }
            val send = driveIntent().putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, fileName)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = ClipData.newRawUri(null, uri)
            context.startActivity(send)
        } catch (e: IOException) {
            Toast.makeText(context, R.string.save_failed, Toast.LENGTH_LONG).show()
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, R.string.save_failed, Toast.LENGTH_LONG).show()
        }
    }

    if (choosing) {
        PDialog(title = stringResource(R.string.backup_where), confirm = null, onConfirm = {}, onDismiss = { choosing = false }) {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                PButton(stringResource(R.string.backup_phone), { choosing = false; save.launch(fileName) }, Modifier.fillMaxWidth(), icon = Icons.Filled.PhoneAndroid)
                PButton(stringResource(R.string.backup_drive), { choosing = false; toDrive() }, Modifier.fillMaxWidth(), icon = Icons.Filled.CloudUpload)
                Text(stringResource(R.string.backup_drive_info), color = PT.FgText)
            }
        }
    }

    // Alle filtyper: noen lagringstjenester kjenner ikke igjen JSON
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                val backup = withContext(Dispatchers.IO) { Backup.decode(context.readText(uri)) }
                if (newerThan(store.entries.value, backup.entries).isEmpty()) {
                    Toast.makeText(context, R.string.restore_nothing, Toast.LENGTH_LONG).show()
                } else {
                    found = backup
                }
            } catch (e: IOException) {
                Toast.makeText(context, R.string.restore_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    found?.let { backup ->
        val changes = newerThan(store.entries.value, backup.entries)
        PDialog(
            title = stringResource(R.string.restore_title),
            confirm = stringResource(R.string.restore_confirm),
            onConfirm = {
                found = null
                try {
                    restore(store, backup, changes)
                    Toast.makeText(context, context.resources.getQuantityString(R.plurals.restored, changes.size, changes.size), Toast.LENGTH_LONG).show()
                    onRestored()
                } catch (e: IOException) {
                    Toast.makeText(context, R.string.save_failed, Toast.LENGTH_LONG).show()
                }
            },
            onDismiss = { found = null },
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(pluralStringResource(R.plurals.restore_count, changes.size, changes.size), color = PT.Text)
                Text(stringResource(R.string.restore_keeps), color = PT.Text)
                if (store.entries.value.isNotEmpty()) {
                    changes.flatMapTo(sortedSetOf()) { it.symptoms }.filter { s ->
                        s in SymptomNames.visible && backup.shows(s) && backup.names[s] != SymptomNames[s]
                    }.forEach { s ->
                        val theirs = backup.names[s] ?: s.label?.let { stringResource(it) }.orEmpty()
                        Text(stringResource(R.string.restore_renamed, theirs, s.displayName()), color = PT.Text)
                    }
                }
            }
        }
    }

    var erasing by rememberSaveable { mutableStateOf(false) }
    if (erasing) {
        PDialog(
            title = stringResource(R.string.erase_title),
            confirm = stringResource(R.string.erase_confirm),
            onConfirm = {
                erasing = false
                try {
                    eraseAll(context, store)
                    Toast.makeText(context, R.string.erase_done, Toast.LENGTH_LONG).show()
                    onErased()
                } catch (e: IOException) {
                    Toast.makeText(context, R.string.erase_failed, Toast.LENGTH_LONG).show()
                }
            },
            onDismiss = { erasing = false },
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.erase_info), color = PT.Text)
                Text(stringResource(R.string.erase_backup), color = PT.Text)
            }
        }
    }

    Panel {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle(stringResource(R.string.backup_title))
            Text(stringResource(R.string.backup_info), color = PT.FgText)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PButton(stringResource(R.string.backup_save), { if (hasDrive) choosing = true else save.launch(fileName) }, Modifier.weight(1f))
                PButton(stringResource(R.string.backup_open), { open.launch(arrayOf("*/*")) }, Modifier.weight(1f))
            }
            PButton(stringResource(R.string.erase_button), { erasing = true }, Modifier.fillMaxWidth(), icon = Icons.Filled.Delete)
        }
    }
}

/** Sletter alt appen har lagret, så den er som nyinstallert. */
fun eraseAll(context: Context, store: EntryStore) {
    store.deleteAll()
    Settings.clear()
    Background.delete()
    reportFolder(context).deleteRecursively()
    backupFolder(context).deleteRecursively()
    PT.background = null
    PT.choice = AppTheme.DEFAULT
    PT.fontSize = FontSize.fromId(null)
    SymptomNames.load()
    SymptomColors.load()
    Reminder.schedule(context.applicationContext) // er slått av nå, så dette fjerner den
}

fun currentBackup(store: EntryStore): Backup = Backup.of(
    store.entries.value,
    names = Symptom.entries.mapNotNull { s -> SymptomNames[s]?.let { s to it } }.toMap(),
    colors = Symptom.entries.associateWith { SymptomColors[it].name },
)

/**
 * Legger [changes] fra kopien inn blant det som er på telefonen. Navn og farger tas med når telefonen er tom,
 * ellers beholdes telefonens egne; bare plager som ellers ville vært usynlige, får navnet fra kopien.
 */
fun restore(store: EntryStore, backup: Backup, changes: List<PainEntry>) {
    val fresh = store.entries.value.isEmpty()
    store.put(changes)
    val used = changes.flatMapTo(mutableSetOf()) { it.symptoms }
    val visible = SymptomNames.visible
    Symptom.entries.forEach { s ->
        if (fresh || (s in used && s !in visible && backup.shows(s))) SymptomNames[s] = backup.names[s]?.trim()?.take(MAX_NAME)
    }
    if (fresh) {
        val colors = Symptom.entries.map { s -> PainColor.entries.firstOrNull { it.name == backup.colors[s] } ?: SymptomColors[s] }
        if (colors.distinct().size == colors.size) SymptomColors.save(colors)
    }
}

/** Skriver til en fil brukeren har valgt. Alle feil blir [IOException]. */
fun Context.write(uri: Uri, block: (java.io.OutputStream) -> Unit) = try {
    // "wt" tømmer filen først, så en lengre fil fra før ikke blir liggende igjen på slutten
    (contentResolver.openOutputStream(uri, "wt") ?: throw IOException("$uri")).use(block)
} catch (e: SecurityException) {
    throw IOException(e)
}

private fun Context.readText(uri: Uri): String = try {
    (contentResolver.openInputStream(uri) ?: throw IOException("$uri")).use { input ->
        val bytes = ByteArray(Backup.MAX_BYTES + 1)
        var size = 0
        while (size < bytes.size) {
            val n = input.read(bytes, size, bytes.size - size)
            if (n < 0) break
            size += n
        }
        if (size > Backup.MAX_BYTES) throw IOException("for stor")
        String(bytes, 0, size)
    }
} catch (e: SecurityException) {
    throw IOException(e)
}
