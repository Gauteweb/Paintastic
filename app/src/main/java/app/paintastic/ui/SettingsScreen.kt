package app.paintastic.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.paintastic.BuildConfig
import app.paintastic.R
import app.paintastic.Reminder
import app.paintastic.data.EntryStore
import app.paintastic.data.Settings
import app.paintastic.data.Symptom
import java.time.LocalTime
import android.provider.Settings as AndroidSettings

const val MAX_NAME = 30

/** Brukerens egne navn på plagene. Compose-tilstand, så alle skjermer oppdateres med en gang. */
object SymptomNames {
    private val own = mutableStateMapOf<Symptom, String>()

    fun load() {
        own.clear()
        Symptom.entries.forEach { s -> Settings.symptomName(s)?.let { own[s] = it } }
    }

    operator fun get(symptom: Symptom): String? = own[symptom]

    /** Plagene som er i bruk: de med et navn. */
    val visible: List<Symptom>
        get() = Symptom.entries.filter { s -> own[s]?.isNotEmpty() ?: (s.label != null) }

    /** null = tilbake til standardnavnet, tom = skjul plagen. */
    operator fun set(symptom: Symptom, name: String?) {
        if (name == null) own.remove(symptom) else own[symptom] = name
        Settings.saveSymptomName(symptom, name)
    }
}

/** Standardnavnet, tomt for de ekstra plagene. */
@Composable
private fun Symptom.defaultName(): String = label?.let { stringResource(it) }.orEmpty()

/** Navnet som vises: brukerens eget, ellers standardnavnet. Tomt når plagen er skjult. */
@Composable
fun Symptom.displayName(): String = SymptomNames[this] ?: defaultName()

/** Lagrer navnene i samme rekkefølge som [Symptom.entries]. Et tomt navn skjuler plagen. */
fun saveNames(names: List<String>, defaults: List<String>) {
    Symptom.entries.forEachIndexed { i, s ->
        SymptomNames[s] = names[i].trim().takeIf { it != defaults[i] }
    }
}

/** Egen side i stedet for en dialog, så feltene og knappene får plass også når tastaturet er oppe. */
@Composable
fun SettingsScreen(store: EntryStore, onClose: () -> Unit, onErased: () -> Unit) {
    val defaults = Symptom.entries.map { it.defaultName() }
    val current = Symptom.entries.map { it.displayName() }
    var names by rememberSaveable { mutableStateOf(ArrayList(current)) }
    var colors by rememberSaveable { mutableStateOf(ArrayList(Symptom.entries.map { SymptomColors[it] })) }
    // Plagen som fargene vises for, -1 = ingen
    var choosing by rememberSaveable { mutableIntStateOf(-1) }
    val focus = LocalFocusManager.current
    val anyName = names.any { it.isNotBlank() }
    var remind by rememberSaveable { mutableStateOf(Settings.reminderOn) }
    var remindAt by rememberSaveable { mutableStateOf(Settings.reminderTime) }
    val context = LocalContext.current
    BackHandler(onBack = onClose)

    Scaffold(
        containerColor = Color.Transparent,
        topBar = { PTopBar(stringResource(R.string.settings_title)) },
    ) { pad ->
        Column(
            Modifier.padding(pad).consumeWindowInsets(pad).imePadding().fillMaxSize()
                .verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Panel {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle(stringResource(R.string.settings_names))
                    Text(stringResource(R.string.settings_names_info), color = PT.FgText)
                    Symptom.entries.forEachIndexed { i, _ ->
                        OutlinedTextField(
                            value = names[i],
                            onValueChange = { new -> names = ArrayList(names).also { it[i] = new.take(MAX_NAME) } },
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = {
                                ColorButton(colors[i]) {
                                    focus.clearFocus() // tastaturet ville dekket fargene
                                    choosing = if (choosing == i) -1 else i
                                }
                            },
                            placeholder = { Text(stringResource(R.string.settings_hidden)) },
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            singleLine = true,
                            shape = RectangleShape,
                            colors = ptFieldColors(),
                        )
                        if (choosing == i) {
                            ColorPalette(colors[i]) {
                                colors = ArrayList(colors.choosing(i, it))
                                choosing = -1
                            }
                        }
                    }
                    if (!anyName) Text(stringResource(R.string.settings_need_one), color = PT.Text)
                }
            }
            ReminderPanel(remind, remindAt, onSwitch = { remind = it }, onTime = { remindAt = it })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PButton(stringResource(R.string.cancel), onClose, Modifier.weight(1f))
                PButton(
                    stringResource(R.string.save),
                    onClick = {
                        saveNames(names, defaults)
                        SymptomColors.save(colors)
                        Settings.reminderOn = remind
                        Settings.reminderTime = remindAt
                        Reminder.schedule(context.applicationContext)
                        onClose()
                    },
                    modifier = Modifier.weight(1f), enabled = anyName, filled = true,
                )
            }
            BackupPanel(store, onRestored = onClose, onErased = onErased)
            About()
        }
    }
}

@Composable
private fun ReminderPanel(on: Boolean, time: LocalTime, onSwitch: (Boolean) -> Unit, onTime: (LocalTime) -> Unit) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(Reminder.allowed(context)) }
    // Kan være endret i telefonens innstillinger siden sist
    LifecycleResumeEffect(Unit) {
        allowed = Reminder.allowed(context)
        onPauseOrDispose { }
    }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = Reminder.allowed(context)
    }
    var pickTime by rememberSaveable { mutableStateOf(false) }
    if (pickTime) TimeDialog(R.string.reminder_time_title, time, { onTime(it); pickTime = false }) { pickTime = false }

    Panel {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle(stringResource(R.string.reminder_title))
            Row(
                Modifier.fillMaxWidth().toggleable(value = on, role = Role.Switch) {
                    onSwitch(it)
                    if (it && !allowed && Build.VERSION.SDK_INT >= 33) askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.reminder_switch), color = PT.Text, modifier = Modifier.weight(1f))
                Switch(checked = on, onCheckedChange = null)
            }
            if (on) {
                Text(stringResource(R.string.reminder_info), color = PT.FgText)
                PButton(
                    stringResource(R.string.reminder_time, time.clockText()), { pickTime = true }, Modifier.fillMaxWidth(),
                    icon = Icons.Filled.Schedule,
                )
                if (!allowed) {
                    Text(stringResource(R.string.reminder_blocked), color = PT.Text)
                    PButton(
                        stringResource(R.string.reminder_open_settings),
                        onClick = {
                            context.startActivity(
                                Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName),
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

private const val SOURCE_URL = "https://github.com/Gauteweb/Paintastic"

/** Versjon og utvikler, under innstillingene. Utvikleren er en lenke til GitHub. */
@Composable
private fun About() {
    val links = LocalUriHandler.current
    Column(
        Modifier.fillMaxWidth()
            .background(if (PT.background != null) PT.Fg.copy(alpha = PT.PanelAlpha) else Color.Transparent)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.version, BuildConfig.VERSION_NAME), color = PT.FgText)
        Text(
            stringResource(R.string.developed_by), color = PT.FgText, textDecoration = TextDecoration.Underline,
            modifier = Modifier
                .clickable(role = Role.Button) { runCatching { links.openUri(SOURCE_URL) } } // kan mangle nettleser
                .padding(horizontal = 12.dp, vertical = 12.dp),
        )
    }
}

/** Fargeruten foran navnet. Trykk viser fargene man kan velge. */
@Composable
private fun ColorButton(current: PainColor, onClick: () -> Unit) {
    val description = stringResource(R.string.choose_color, stringResource(current.label).lowercase(appLocale()))
    IconButton(onClick, Modifier.semantics { contentDescription = description }) {
        Box(Modifier.size(24.dp).background(current.color).border(1.dp, PT.Text))
    }
}

@Composable
private fun ColorPalette(current: PainColor, onPick: (PainColor) -> Unit) {
    PainColor.entries.chunked(5).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { c ->
                val name = stringResource(c.label)
                Box(
                    Modifier.weight(1f).height(48.dp).background(c.color)
                        .border(if (c == current) 2.dp else 1.dp, if (c == current) PT.Text else PT.Border)
                        .selectable(selected = c == current, role = Role.RadioButton) { onPick(c) }
                        .semantics { contentDescription = name },
                    contentAlignment = Alignment.Center,
                ) {
                    if (c == current) Icon(Icons.Filled.Check, null, tint = if (c.color.luminance() > 0.3f) Color.Black else Color.White)
                }
            }
        }
    }
}
