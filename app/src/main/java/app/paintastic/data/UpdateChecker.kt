package app.paintastic.data

import android.content.SharedPreferences
import androidx.core.content.edit
import app.paintastic.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** En nyere utgivelse på GitHub enn den som er installert. */
data class AvailableUpdate(val version: String, val url: String)

@Serializable
private data class GitHubRelease(
    @SerialName("tag_name") val tag: String = "",
    @SerialName("html_url") val url: String = "",
)

/**
 * Ser etter ny utgivelse på GitHub: når appen starter, og ellers høyst én gang i døgnet. Som i Feditastic.
 * Dette er det eneste appen bruker internett til, og ingenting om brukeren eller registreringene sendes.
 */
class UpdateChecker(
    private val prefs: SharedPreferences,
    private val enabled: Boolean = BuildConfig.UPDATE_CHECK,
    private val current: String = BuildConfig.VERSION_NAME,
    private val fetch: () -> String = ::fetchLatest,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val _update = MutableStateFlow(stored())
    val update: StateFlow<AvailableUpdate?> = _update.asStateFlow()
    private var checkedThisRun = false

    /** Feil, som manglende nett, ignoreres: da vises det vi visste fra før. */
    suspend fun checkIfDue(now: Long = System.currentTimeMillis()) {
        if (!enabled || (checkedThisRun && now - prefs.getLong("checkedAt", 0) < DAY_MS)) return
        checkedThisRun = true
        try {
            val release = withContext(Dispatchers.IO) { json.decodeFromString<GitHubRelease>(fetch()) }
            prefs.edit {
                putLong("checkedAt", now)
                putString("version", release.tag)
                putString("url", release.url)
            }
            _update.value = stored()
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
        } catch (_: IllegalArgumentException) { // uventet svar
        }
    }

    private fun stored(): AvailableUpdate? {
        if (!enabled) return null
        val version = prefs.getString("version", null) ?: return null
        val url = prefs.getString("url", null)?.takeIf { it.startsWith(RELEASES) } ?: return null
        return if (isNewer(version, current)) AvailableUpdate(version.removePrefix("v"), url) else null
    }

    companion object {
        private const val RELEASES = "https://github.com/Gauteweb/Paintastic/releases/"
        private const val DAY_MS = 24 * 60 * 60 * 1000L

        /** «v1.10» > «1.9»? Sammenligner tallene ett og ett; manglende tall regnes som 0. */
        fun isNewer(candidate: String, current: String): Boolean {
            fun parts(v: String) = v.trim().removePrefix("v").split('.', '-', '+').map { it.toIntOrNull() ?: 0 }
            val a = parts(candidate)
            val b = parts(current)
            for (i in 0 until maxOf(a.size, b.size)) {
                val diff = a.getOrElse(i) { 0 } compareTo b.getOrElse(i) { 0 }
                if (diff != 0) return diff > 0
            }
            return false
        }
    }
}

/** GitHub svarer med siste utgivelse som verken er kladd eller forhåndsversjon. */
private fun fetchLatest(): String {
    val connection = URL("https://api.github.com/repos/Gauteweb/Paintastic/releases/latest").openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", "Paintastic/${BuildConfig.VERSION_NAME}")
        if (connection.responseCode != 200) throw IOException("HTTP ${connection.responseCode}")
        return connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}
