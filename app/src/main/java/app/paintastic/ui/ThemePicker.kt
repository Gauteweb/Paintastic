package app.paintastic.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import app.paintastic.data.Background
import app.paintastic.data.Settings
import app.paintastic.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** Velg fargetema. Temaet tas i bruk med en gang og huskes. */
@Composable
fun ThemePickerDialog(onDismiss: () -> Unit) {
    val pickBackground = backgroundPicker()
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.border(1.dp, PT.Border),
        containerColor = PT.Fg,
        title = {
            Text(stringResource(R.string.theme_title), color = PT.TopBarText, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeRow(
                    label = stringResource(R.string.theme_auto),
                    active = PT.choice !in AppTheme.entries.map { it.id },
                    onClick = { choose(AppTheme.AUTO) },
                ) {
                    // Mørk over lys: følger telefonen
                    Column {
                        ThemeSwatch(AppTheme.PINK_DARK.colors)
                        ThemeSwatch(AppTheme.PINK.colors)
                    }
                }
                AppTheme.entries.forEach { theme ->
                    ThemeRow(
                        label = stringResource(theme.label),
                        active = theme.id == PT.choice,
                        onClick = { choose(theme.id) },
                    ) { ThemeSwatch(theme.colors) }
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.background_title), color = PT.TopBarText, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val hasImage = PT.background != null
                    PButton(
                        stringResource(if (hasImage) R.string.background_change else R.string.background_choose),
                        onClick = pickBackground, modifier = Modifier.weight(1f), compact = true,
                    )
                    if (hasImage) {
                        PButton(
                            stringResource(R.string.background_remove),
                            onClick = { Background.delete(); PT.background = null },
                            modifier = Modifier.weight(1f), compact = true,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.font_title), color = PT.TopBarText, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FontSize.entries.forEach { size ->
                        OptionBox(stringResource(size.label), size == PT.fontSize) { chooseFont(size) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close), color = PT.Link)
            }
        },
    )
}

/** Ett av flere likestilte valg på rad, med tydeligere kant og fet tekst når det er valgt. */
@Composable
private fun RowScope.OptionBox(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .weight(1f)
            .border(1.dp, if (active) PT.Border else PT.Border.copy(alpha = 0.35f))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = PT.Text, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
    }
}

/** Åpner telefonens bildevelger. Den gir appen bare det ene bildet, så det trengs ingen tillatelse. */
@Composable
private fun backgroundPicker(): () -> Unit {
    val context = LocalContext.current
    val scope = LocalLifecycleOwner.current.lifecycleScope
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    PT.background = withContext(Dispatchers.IO) { Background.save(uri) }.asImageBitmap()
                } catch (e: IOException) {
                    Toast.makeText(context, R.string.background_failed, Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

private fun chooseFont(size: FontSize) {
    PT.fontSize = size
    Settings.fontSize = size.id
}

private fun choose(id: String) {
    PT.choice = id
    Settings.theme = id
}

@Composable
private fun ThemeRow(label: String, active: Boolean, onClick: () -> Unit, swatch: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .border(1.dp, if (active) PT.Border else PT.Border.copy(alpha = 0.35f))
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        swatch()
        Spacer(Modifier.width(12.dp))
        Text(
            label, color = PT.Text,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        if (active) {
            Icon(Icons.Filled.Check, null, tint = PT.TopBarText, modifier = Modifier.size(22.dp))
        }
    }
}

/** Liten forhåndsvisning av et tema: bakgrunn med en flate, en knapp og overskriftsfargen. */
@Composable
private fun ThemeSwatch(c: PtColors) {
    Row(
        Modifier
            .background(c.bg)
            .border(1.dp, c.border)
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Dot(c.fg, c.border)
        Dot(c.link, c.border)
        Dot(c.topBarText, c.border)
    }
}

@Composable
private fun Dot(fill: Color, border: Color) {
    Box(Modifier.size(14.dp).background(fill).border(1.dp, border))
}
