package app.paintastic.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import app.paintastic.R
import app.paintastic.data.AvailableUpdate

/** «Oppdatering tilgjengelig» øverst på første fane. Åpner utgivelsen på GitHub. */
@Composable
fun UpdateBanner(update: AvailableUpdate) {
    val links = LocalUriHandler.current
    Panel(
        Modifier.clickable(role = Role.Button) { runCatching { links.openUri(update.url) } }, // kan mangle nettleser
        borderColor = PT.TopBarText,
    ) {
        Row(Modifier.padding(12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Icon(Icons.Filled.SystemUpdate, null, tint = PT.TopBarText, modifier = Modifier.size(20.dp))
            Text(
                stringResource(R.string.update_available), color = PT.TopBarText, fontWeight = FontWeight.Bold,
                textDecoration = TextDecoration.Underline, modifier = Modifier.weight(1f),
            )
            Text(update.version, color = PT.Text)
        }
    }
}
