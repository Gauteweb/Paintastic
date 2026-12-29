package app.paintastic.ui

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val Norwegian: Locale = Locale.forLanguageTag("nb-NO")

/** Britisk engelsk: uken begynner på mandag, som i ukegrafen. */
private val English: Locale = Locale.UK

/** Norsk (bokmål) når telefonens førstespråk er norsk, også nynorsk. Ellers engelsk. */
fun appLocaleFor(config: Configuration): Locale =
    if (config.locales[0].language in setOf("nb", "nn", "no")) Norwegian else English

/**
 * Setter språket for hele aktiviteten. Uten dette kunne Android valgt norsk for en som har
 * for eksempel tysk først og norsk lenger ned i språklisten.
 */
fun Context.withAppLocale(): Context {
    val config = Configuration(resources.configuration)
    config.setLocale(appLocaleFor(config))
    return createConfigurationContext(config)
}

@Composable
@ReadOnlyComposable
fun appLocale(): Locale = appLocaleFor(LocalConfiguration.current)

private fun LocalDate.text(locale: Locale, norwegian: String, english: String): String =
    format(DateTimeFormatter.ofPattern(if (locale == Norwegian) norwegian else english, locale)).capitalized(locale)

fun String.capitalized(locale: Locale): String = replaceFirstChar { it.titlecase(locale) }

/** «Tirsdag 29. desember» / «Tuesday 29 December» */
fun LocalDate.dayText(locale: Locale): String = text(locale, "EEEE d. MMMM", "EEEE d MMMM")

/** «29. des.» / «29 Dec» */
fun LocalDate.shortText(locale: Locale): String = text(locale, "d. MMM", "d MMM")

/** «29. des. 2026» / «29 Dec 2026» */
fun LocalDate.fullText(locale: Locale): String = text(locale, "d. MMM yyyy", "d MMM yyyy")

/** «Desember 2026» / «December 2026» */
fun LocalDate.monthText(locale: Locale): String = text(locale, "LLLL yyyy", "LLLL yyyy")
