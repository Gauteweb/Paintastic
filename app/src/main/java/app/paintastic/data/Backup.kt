package app.paintastic.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import java.time.DateTimeException

/** Innholdet i en sikkerhetskopi. Feltnavnene ligger i filer brukerne har lagret, så de må ikke endres. */
@Serializable
data class Backup(
    val app: String,
    val version: Int,
    val entries: List<PainEntry>,
    /** Bare brukerens egne navn; tomt navn = skjult, som i [Settings]. */
    val names: Map<Symptom, String> = emptyMap(),
    val colors: Map<Symptom, String> = emptyMap(),
) {
    /** Om plagen var i bruk da kopien ble laget. */
    fun shows(symptom: Symptom): Boolean = names[symptom]?.isNotEmpty() ?: (symptom.label != null)

    fun encode(): String = json.encodeToString(this)

    companion object {
        private const val APP = "paintastic"
        private const val VERSION = 1
        const val MAX_BYTES = 20_000_000
        private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

        fun of(entries: List<PainEntry>, names: Map<Symptom, String>, colors: Map<Symptom, String>) =
            Backup(APP, VERSION, entries, names, colors)

        /** Kaster [IOException] når teksten ikke er en sikkerhetskopi denne versjonen forstår. */
        fun decode(text: String): Backup {
            val backup = try {
                json.decodeFromString<Backup>(text)
            } catch (e: IllegalArgumentException) {
                throw IOException(e)
            } catch (e: DateTimeException) {
                throw IOException(e)
            }
            if (backup.app != APP || backup.version > VERSION) throw IOException("${backup.app} ${backup.version}")
            // Listene i appen tåler ikke to registreringer med samme id
            return backup.copy(entries = backup.entries.filter { it.symptoms.isNotEmpty() || it.onlyMedicine }.distinctBy { it.id })
        }
    }
}

/** Det i [incoming] som mangler på telefonen, eller som er endret senere enn det som ligger der. */
fun newerThan(current: List<PainEntry>, incoming: List<PainEntry>): List<PainEntry> {
    val byId = current.associateBy { it.id }
    return incoming.filter { e -> byId[e.id]?.let { e.edited > it.edited } ?: true }
}
