package app.paintastic.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.paintastic.R

/** Kort innføring i hva appen kan brukes til, én del for hver fane. */
@Composable
fun InfoDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.border(1.dp, PT.Border),
        containerColor = PT.Fg,
        title = { Text(stringResource(R.string.info_title), color = PT.TopBarText, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for ((title, text) in listOf(
                    R.string.tab_register to R.string.info_register,
                    R.string.info_charts_title to R.string.info_charts,
                    R.string.tab_analysis to R.string.info_analysis,
                    R.string.settings_button to R.string.info_settings,
                    R.string.info_privacy_title to R.string.info_privacy,
                )) {
                    Column {
                        SectionTitle(stringResource(title))
                        Text(stringResource(text), color = PT.Text)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close), color = PT.Link) } },
    )
}
