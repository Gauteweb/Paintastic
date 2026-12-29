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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import app.paintastic.R
import app.paintastic.data.Analysis
import app.paintastic.data.PainEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.time.LocalDate

/** Byttes ut i testene, der Androids PDF-motor ikke finnes. */
internal var writePdf: (Report, OutputStream) -> Unit = Report::writePdf

/** Rapporter som åpnes eller deles, ligger her til neste blir laget. */
fun reportFolder(context: Context) = File(context.cacheDir, "reports")

/** Lager en PDF av perioden som vises, og lar brukeren åpne, dele eller lagre den. */
@Composable
fun ReportButton(entries: List<PainEntry>, analysis: Analysis, today: LocalDate) {
    val context = LocalContext.current
    val scope = LocalLifecycleOwner.current.lifecycleScope
    val locale = appLocale()
    var asking by rememberSaveable { mutableStateOf(false) }
    var notes by rememberSaveable { mutableStateOf(true) }
    // Rapporten som nettopp er lagret, mens det spørres om den skal åpnes
    var savedReport by rememberSaveable { mutableStateOf<Uri?>(null) }
    val name = "Paintastic-${analysis.from}-$today.pdf"
    val symptoms = SymptomNames.visible.associateWith { it.displayName() to SymptomColors[it].onLight.toArgb() }
    fun report() = Report(entries, analysis, today, symptoms, notes, context.resources, locale)
    fun say(message: Int) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) scope.launch {
            try {
                withContext(Dispatchers.IO) { context.write(uri) { writePdf(report(), it) } }
                savedReport = uri
            } catch (e: IOException) {
                say(R.string.report_failed)
            }
        }
    }
    /** Åpner i PDF-leseren som er valgt som standard. Finnes det flere og ingen er valgt, spør Android. */
    fun view(uri: Uri) = try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
        )
    } catch (e: ActivityNotFoundException) {
        say(R.string.report_no_reader)
    }

    /** Lager rapporten i appens egen mappe. Andre apper får bare lese den når de får adressen herfra. */
    suspend fun create(): Uri = withContext(Dispatchers.IO) {
        val folder = reportFolder(context)
        folder.deleteRecursively() // bare den siste rapporten blir liggende
        folder.mkdirs()
        val file = File(folder, name)
        file.outputStream().use { writePdf(report(), it) }
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }

    fun open() = scope.launch {
        try {
            view(create())
        } catch (e: IOException) {
            say(R.string.report_failed)
        }
    }

    fun share() = scope.launch {
        try {
            val uri = create()
            val send = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            send.clipData = ClipData.newRawUri(null, uri)
            context.startActivity(Intent.createChooser(send, null))
        } catch (e: IOException) {
            say(R.string.report_failed)
        } catch (e: ActivityNotFoundException) {
            say(R.string.report_failed)
        }
    }

    PButton(stringResource(R.string.report_button), { asking = true }, Modifier.fillMaxWidth(), icon = Icons.Filled.Description)
    savedReport?.let { uri ->
        PDialog(
            title = stringResource(R.string.report_saved),
            confirm = stringResource(R.string.report_open),
            onConfirm = { savedReport = null; view(uri) },
            onDismiss = { savedReport = null },
            dismiss = stringResource(R.string.close),
        ) { Text(stringResource(R.string.report_open_question), color = PT.Text) }
    }
    if (asking) {
        PDialog(
            title = stringResource(R.string.report_title),
            confirm = stringResource(R.string.report_share),
            onConfirm = { asking = false; share() },
            onDismiss = { asking = false },
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.report_info), color = PT.Text)
                Text("${analysis.from.fullText(locale)} – ${today.fullText(locale)}", color = PT.Text)
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = notes, role = Role.Switch) { notes = it },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.report_notes), color = PT.Text, modifier = Modifier.weight(1f))
                    Switch(checked = notes, onCheckedChange = null)
                }
                PButton(stringResource(R.string.report_open), { asking = false; open() }, Modifier.fillMaxWidth(), filled = true)
                PButton(stringResource(R.string.report_save), { asking = false; save.launch(name) }, Modifier.fillMaxWidth())
            }
        }
    }
}
