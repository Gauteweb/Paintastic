package app.paintastic.ui

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.paintastic.R
import app.paintastic.data.Analysis
import app.paintastic.data.PainEntry
import app.paintastic.data.Settings
import java.time.LocalDate

/** KI-appene vi kjenner. De må også stå under `<queries>` i manifestet, ellers skjuler Android dem for oss. */
enum class AiApp(val label: String, val packageName: String) {
    CLAUDE("Claude", "com.anthropic.claude"),
    MISTRAL("Mistral", "ai.mistral.chat"),
    CHATGPT("ChatGPT", "com.openai.chatgpt"),
    GEMINI("Gemini", "com.google.android.apps.bard"),
    COPILOT("Copilot", "com.microsoft.copilot"),
    PERPLEXITY("Perplexity", "ai.perplexity.app.android"),
}

private enum class Question(@StringRes val label: Int, @StringRes val prompt: Int?) {
    PATTERNS(R.string.ask_patterns, R.string.ask_patterns_prompt),
    DOCTOR(R.string.ask_doctor, R.string.ask_doctor_prompt),
    OWN(R.string.ask_own, null),
}

private fun sendText(text: String? = null) = Intent(Intent.ACTION_SEND).setType("text/plain").apply { if (text != null) putExtra(Intent.EXTRA_TEXT, text) }

/** De av [AiApp] som er installert og tar imot tekst, med siden teksten skal til. Den som ble brukt sist, står først. */
private fun installedAiApps(context: Context): List<Pair<AiApp, ComponentName>> = AiApp.entries.mapNotNull { app ->
    context.packageManager.queryIntentActivities(sendText().setPackage(app.packageName), 0).firstOrNull()
        ?.let { app to ComponentName(it.activityInfo.packageName, it.activityInfo.name) }
}.sortedByDescending { it.first.name == Settings.aiApp }

/** Lager et spørsmål om registreringene og gir det til en KI-app brukeren velger. Paintastic sender ingenting selv. */
@Composable
fun AskScreen(entries: List<PainEntry>, analysis: Analysis, today: LocalDate, onClose: () -> Unit) {
    val context = LocalContext.current
    val locale = appLocale()
    var question by rememberSaveable { mutableStateOf(Question.PATTERNS) }
    var own by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf(false) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    val apps = remember { installedAiApps(context) }
    val names = SymptomNames.visible.associateWith { it.displayName() }
    val asked = question.prompt?.let { stringResource(it) } ?: own
    val text = remember(asked, notes, entries, analysis, names) { askText(asked, entries, analysis, today, names, notes, context.resources, locale) }
    val ready = asked.isNotBlank()
    BackHandler(onBack = onClose)

    fun start(intent: Intent) = try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, R.string.ask_failed, Toast.LENGTH_LONG).show()
        false
    } catch (e: SecurityException) { // appen er endret og tar ikke lenger imot tekst utenfra
        Toast.makeText(context, R.string.ask_failed, Toast.LENGTH_LONG).show()
        false
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = { PTopBar(stringResource(R.string.ask_button)) },
    ) { pad ->
        Column(
            Modifier.padding(pad).consumeWindowInsets(pad).imePadding().fillMaxSize()
                .verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Panel {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(stringResource(R.string.ask_what))
                    Question.entries.forEach { q -> Choice(stringResource(q.label), q == question) { question = q } }
                    if (question == Question.OWN) {
                        OutlinedTextField(
                            value = own,
                            onValueChange = { own = it.take(1000) },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text(stringResource(R.string.ask_own_hint)) },
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            maxLines = 5,
                            shape = RectangleShape,
                            colors = ptFieldColors(),
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = notes, role = Role.Switch) { notes = it },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.report_notes), color = PT.Text, modifier = Modifier.weight(1f))
                        Switch(checked = notes, onCheckedChange = null)
                    }
                }
            }
            Panel {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(stringResource(R.string.ask_preview))
                    Text(
                        text, color = PT.FgText, fontSize = 13.sp, lineHeight = 18.sp,
                        maxLines = if (showAll) Int.MAX_VALUE else 8, overflow = TextOverflow.Ellipsis,
                    )
                    PButton(
                        stringResource(if (showAll) R.string.ask_show_less else R.string.ask_show_all), { showAll = !showAll }, Modifier.fillMaxWidth(),
                        icon = if (showAll) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, compact = true,
                    )
                }
            }
            Panel {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(stringResource(R.string.ask_where))
                    Text(stringResource(R.string.ask_privacy), color = PT.FgText)
                    if (apps.isEmpty()) Text(stringResource(R.string.ask_none), color = PT.Text)
                    apps.forEachIndexed { i, (app, target) ->
                        PButton(
                            stringResource(R.string.ask_app, app.label),
                            onClick = { if (start(sendText(text).setComponent(target))) Settings.aiApp = app.name },
                            modifier = Modifier.fillMaxWidth(), enabled = ready, filled = i == 0,
                        )
                    }
                    PButton(
                        stringResource(R.string.ask_other), { start(Intent.createChooser(sendText(text), null)) },
                        Modifier.fillMaxWidth(), enabled = ready,
                    )
                }
            }
            PButton(stringResource(R.string.close), onClose, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .border(1.dp, if (selected) PT.Border else PT.Border.copy(alpha = 0.35f))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = PT.Text, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
        if (selected) Icon(Icons.Filled.Check, null, tint = PT.TopBarText, modifier = Modifier.size(22.dp))
    }
}
