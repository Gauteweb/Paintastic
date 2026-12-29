package app.paintastic.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.Color
import app.paintastic.R
import app.paintastic.data.Settings
import app.paintastic.data.Symptom

/**
 * Fargene man kan velge mellom, i en variant for lyse og en for mørke temaer. Navnene lagres, så de må ikke endres.
 * De fem første er standard, i samme rekkefølge som [Symptom.entries], og er kontrollert mot hverandre
 * for fargeblindhet. De andre kan være vanskeligere å skille fra hverandre.
 */
enum class PainColor(@StringRes val label: Int, private val onLight: Color, private val onDark: Color) {
    ORANGE(R.string.color_orange, Color(0xFFF47230), Color(0xFFE76624)),
    BLUE(R.string.color_blue, Color(0xFF257DE0), Color(0xFF338CED)),
    TURQUOISE(R.string.color_turquoise, Color(0xFF00B894), Color(0xFF00A888)),
    VIOLET(R.string.color_violet, Color(0xFF5A34C0), Color(0xFF7D4FD6)),
    MAGENTA(R.string.color_magenta, Color(0xFFB02A80), Color(0xFFC23A8F)),
    YELLOW(R.string.color_yellow, Color(0xFFF2A600), Color(0xFFD28E05)),
    GREEN(R.string.color_green, Color(0xFF008A17), Color(0xFF0AAC23)),
    RED(R.string.color_red, Color(0xFFD0282C), Color(0xFFE5484D)),
    PINK(R.string.color_pink, Color(0xFFEE7FAC), Color(0xFFF08DB5)),
    BROWN(R.string.color_brown, Color(0xFF8A5A2B), Color(0xFFA9743F)),
    ;

    val color: Color get() = if (PT.theme.colors.light) onLight else onDark
}

/** Fargen til hver plage. Compose-tilstand, så grafer og lister tegnes på nytt når den endres. */
object SymptomColors {
    private val own = mutableStateMapOf<Symptom, PainColor>()

    fun load() {
        own.clear()
        Symptom.entries.forEach { s ->
            PainColor.entries.firstOrNull { it.name == Settings.symptomColor(s) }?.let { own[s] = it }
        }
    }

    operator fun get(symptom: Symptom): PainColor = own[symptom] ?: PainColor.entries[symptom.ordinal]

    /** Lagrer fargene i samme rekkefølge som [Symptom.entries]. */
    fun save(colors: List<PainColor>) = Symptom.entries.forEachIndexed { i, s ->
        own[s] = colors[i]
        Settings.saveSymptomColor(s, colors[i].name)
    }
}

/** Gir plage nummer [index] fargen [color]. Har en annen plage den fra før, bytter de to farge. */
fun List<PainColor>.choosing(index: Int, color: PainColor): List<PainColor> =
    mapIndexed { i, c -> if (i == index) color else if (c == color) this[index] else c }

val Symptom.color: Color get() = SymptomColors[this].color
