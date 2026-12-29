package app.paintastic

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.paintastic.data.Background
import app.paintastic.data.Settings
import app.paintastic.ui.AppTheme
import app.paintastic.ui.FontSize
import app.paintastic.ui.PT
import app.paintastic.ui.PaintasticRoot
import app.paintastic.ui.SymptomColors
import app.paintastic.ui.SymptomNames
import app.paintastic.ui.withAppLocale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(newBase.withAppLocale())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PT.choice = Settings.theme ?: AppTheme.DEFAULT
        PT.fontSize = FontSize.fromId(Settings.fontSize)
        if (PT.background == null) {
            lifecycleScope.launch {
                withContext(Dispatchers.IO) { Background.load() }?.let { PT.background = it.asImageBitmap() }
            }
        }
        SymptomNames.load()
        SymptomColors.load()
        PT.systemDark = resources.configuration.isNightModeActiveCompat()
        val app = application as PaintasticApp
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) { app.updates.checkIfDue() }
        }

        setContent {
            // Følger telefonens lyse/mørke modus når temaet er «Automatisk»
            val systemDark = isSystemInDarkTheme()
            SideEffect { PT.systemDark = systemDark }
            val light = PT.theme.colors.light
            LaunchedEffect(light) {
                val style = if (light) {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                } else {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            val update by app.updates.update.collectAsStateWithLifecycle()
            PaintasticRoot(app.store, update = update)
        }
    }

    private fun android.content.res.Configuration.isNightModeActiveCompat() =
        (uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
}
