package app.paintastic.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/** Registreringene, nyeste først, i en liten JSON-fil i appens private mappe. */
class EntryStore(private val file: File) {
    private val state = MutableStateFlow(load())
    val entries: StateFlow<List<PainEntry>> = state

    /** Kaster [IOException] hvis filen ikke kan skrives; listen er da uendret. */
    fun add(entry: PainEntry) = replace(state.value + entry)

    /** Legger til [changed], og bytter ut dem som har samme id. */
    fun put(changed: List<PainEntry>) {
        val ids = changed.mapTo(mutableSetOf()) { it.id }
        replace(state.value.filterNot { it.id in ids } + changed)
    }

    fun delete(id: String) = replace(state.value.filterNot { it.id == id })

    /** Sletter alt, også uleselige filer som er tatt vare på. Kaster [IOException] hvis noe blir liggende. */
    fun deleteAll() {
        replace(emptyList())
        val left = file.absoluteFile.parentFile?.listFiles { f -> f.name.startsWith(file.name) }.orEmpty()
        left.forEach { if (!it.delete()) throw IOException("${it.name} ble ikke slettet") }
    }

    private fun replace(list: List<PainEntry>) {
        val sorted = list.newestFirst()
        // Skriv til en egen fil og bytt den inn, så et avbrudd aldri gir en halv fil
        val tmp = File(file.path + ".tmp")
        tmp.writeText(Json.encodeToString(sorted))
        Files.move(tmp.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        state.value = sorted
    }

    private fun load(): List<PainEntry> {
        if (!file.exists()) return emptyList()
        return try {
            Json.decodeFromString<List<PainEntry>>(file.readText()).newestFirst()
        } catch (e: IllegalArgumentException) {
            keepUnreadable()
        } catch (e: java.time.DateTimeException) {
            keepUnreadable()
        }
    }

    /** Ta vare på en uleselig fil i stedet for å skrive over den ved neste lagring. */
    private fun keepUnreadable(): List<PainEntry> {
        file.renameTo(File("${file.path}.uleselig-${System.currentTimeMillis()}"))
        return emptyList()
    }

    private fun List<PainEntry>.newestFirst() = sortedWith(compareByDescending<PainEntry> { it.date }.thenByDescending { it.start })
}
