package app.paintastic.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.paintastic.R
import app.paintastic.data.AvailableUpdate
import app.paintastic.data.EntryStore
import app.paintastic.data.analyse
import app.paintastic.data.onlyShowing
import kotlinx.coroutines.launch
import java.time.LocalDateTime

private enum class Tab(@StringRes val label: Int, val icon: ImageVector) {
    REGISTER(R.string.tab_register, Icons.Filled.Edit),
    WEEK(R.string.tab_week, Icons.Filled.BarChart),
    MONTH(R.string.tab_month, Icons.Filled.CalendarMonth),
    ANALYSIS(R.string.tab_analysis, Icons.Filled.Insights),
}

@Composable
fun PaintasticRoot(store: EntryStore, update: AvailableUpdate? = null, clock: () -> LocalDateTime = LocalDateTime::now) {
    PaintasticTheme {
        Box(Modifier.fillMaxSize().background(PT.Bg)) {
            PT.background?.let { image ->
                Image(
                    bitmap = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                // Slør i temaets farge, så teksten er lesbar på alle slags bilder
                Box(Modifier.fillMaxSize().background(PT.Overlay))
            }
            var showSettings by rememberSaveable { mutableStateOf(false) }
            // Tar vare på fanen og det som er fylt ut i skjemaet mens innstillingene vises
            val saved = rememberSaveableStateHolder()
            var editId by rememberSaveable { mutableStateOf<String?>(null) }
            // Hele registreringen, også plager som er skjult nå
            val editing = editId?.let { id -> store.entries.collectAsStateWithLifecycle().value.firstOrNull { it.id == id } }
            // Perioden det spørres om: antall dager, 0 = alt, null = siden er ikke åpen
            var askDays by rememberSaveable { mutableStateOf<Int?>(null) }
            val asking = askDays?.let { days ->
                val entries = store.entries.collectAsStateWithLifecycle().value.onlyShowing(SymptomNames.visible)
                val today = clock().toLocalDate()
                analyse(entries, today, days.takeIf { it > 0 })?.let { a -> entries.filter { it.date in a.from..today } to a }
            }
            if (showSettings) {
                SettingsScreen(
                    store,
                    onClose = { showSettings = false },
                    // Heller ikke det som er fylt ut, men ikke lagret, skal bli liggende
                    onErased = { saved.removeState("main"); showSettings = false },
                )
            } else if (asking != null) {
                AskScreen(asking.first, asking.second, clock().toLocalDate(), onClose = { askDays = null })
            } else if (editing != null) {
                EditScreen(editing, clock().toLocalDate(), recentMedicines(store.entries.value), onSave = { store.put(listOf(it)) }, onClose = { editId = null })
            } else {
                saved.SaveableStateProvider("main") { MainScaffold(store, update, clock, onSettings = { showSettings = true }, onEdit = { editId = it }, onAsk = { askDays = it ?: 0 }) }
            }
        }
    }
}

/** Toppfeltet, likt på alle sider. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PTopBar(title: String, actions: @Composable RowScope.() -> Unit = {}) {
    Column {
        TopAppBar(
            title = { Text(title, color = PT.TopBarText, fontWeight = FontWeight.Bold) },
            actions = actions,
            colors = TopAppBarDefaults.topAppBarColors(containerColor = PT.TopBar),
        )
        HorizontalDivider(color = PT.Border)
    }
}

@Composable
private fun MainScaffold(store: EntryStore, update: AvailableUpdate?, clock: () -> LocalDateTime, onSettings: () -> Unit, onEdit: (String) -> Unit, onAsk: (Int?) -> Unit) {
    val all by store.entries.collectAsStateWithLifecycle()
    // Skjulte plager vises ingen steder, men ligger fortsatt i lageret
    val visible = SymptomNames.visible
    val entries = remember(all, visible) { all.onlyShowing(visible) }
    val pager = rememberPagerState { Tab.entries.size }
    val scope = rememberCoroutineScope()
    var showThemes by rememberSaveable { mutableStateOf(false) }
    var showInfo by rememberSaveable { mutableStateOf(false) }
    // Oppdateres når appen hentes fram igjen, så «i dag» stemmer også neste dag
    var today by remember { mutableStateOf(clock().toLocalDate()) }
    LifecycleResumeEffect(Unit) {
        today = clock().toLocalDate()
        onPauseOrDispose { }
    }

    if (showInfo) InfoDialog(onDismiss = { showInfo = false })
    if (showThemes) ThemePickerDialog(onDismiss = { showThemes = false })

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            PTopBar(stringResource(R.string.app_name)) {
                IconButton(onClick = { showInfo = true }) {
                    Icon(Icons.AutoMirrored.Filled.HelpOutline, stringResource(R.string.info_button), tint = PT.TopBarText)
                }
                IconButton(onClick = { showThemes = true }) {
                    Icon(Icons.Filled.Palette, stringResource(R.string.theme_button), tint = PT.TopBarText)
                }
                IconButton(onClick = onSettings) {
                    Icon(Icons.Filled.Settings, stringResource(R.string.settings_button), tint = PT.TopBarText)
                }
            }
        },
        bottomBar = {
            Column(Modifier.fillMaxWidth().background(PT.TopBar)) {
                HorizontalDivider(color = PT.Border)
                Row(Modifier.fillMaxWidth().navigationBarsPadding()) {
                    Tab.entries.forEach { tab ->
                        NavItem(tab, selected = pager.targetPage == tab.ordinal) {
                            scope.launch { pager.animateScrollToPage(tab.ordinal) }
                        }
                    }
                }
            }
        },
    ) { pad ->
        // imePadding: innholdet krymper når tastaturet er oppe, så notatfeltet kan rulles fram
        // Sveip til siden bytter fane, som i Feditastic
        HorizontalPager(pager, Modifier.padding(pad).consumeWindowInsets(pad).imePadding().fillMaxSize()) { page ->
            when (Tab.entries[page]) {
                Tab.REGISTER -> RegisterScreen(entries, today, update, clock, onAdd = store::add, onDelete = store::delete, onEdit = onEdit)
                Tab.WEEK -> ChartScreen(entries, today, ChartKind.WEEK, onEdit, store::delete)
                Tab.MONTH -> ChartScreen(entries, today, ChartKind.MONTH, onEdit, store::delete)
                Tab.ANALYSIS -> AnalysisScreen(entries, today, onAsk)
            }
        }
    }
}

@Composable
private fun RowScope.NavItem(tab: Tab, selected: Boolean, onClick: () -> Unit) {
    val tint = if (selected) PT.NavActive else PT.Link
    Column(
        Modifier
            .weight(1f)
            .heightIn(min = 58.dp)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(tab.icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        Text(
            stringResource(tab.label), color = tint, fontSize = 12.sp, maxLines = 1,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}
