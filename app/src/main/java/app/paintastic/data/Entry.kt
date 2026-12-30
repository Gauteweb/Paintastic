package app.paintastic.data

import androidx.annotation.StringRes
import app.paintastic.R
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

/** Navnene lagres i filen, så de må ikke endres. */
enum class Symptom(
    /** Standardnavnet, eller null for de ekstra plagene, som er skjult til brukeren gir dem et navn. */
    @StringRes val label: Int?,
) {
    HEAD(R.string.symptom_head),
    STOMACH(R.string.symptom_stomach),
    NAUSEA(R.string.symptom_nausea),
    EXTRA1(null),
    EXTRA2(null),
}

/** Om det kom før eller etter et måltid. Navnene lagres i filen, så de må ikke endres. */
enum class Meal(@StringRes val label: Int) {
    BEFORE(R.string.meal_before),
    AFTER(R.string.meal_after),
}

/** Navnene lagres i filen, så de må ikke endres. Rekkefølgen er fra svakest til sterkest. */
enum class Strength(@StringRes val label: Int) {
    MILD(R.string.strength_mild),
    MODERATE(R.string.strength_moderate),
    STRONG(R.string.strength_strong),
}

/** Om medisinen hjalp. Navnene lagres i filen, så de må ikke endres. */
enum class Helped(@StringRes val label: Int, @StringRes val text: Int) {
    YES(R.string.helped_yes, R.string.helped_yes_text),
    SOME(R.string.helped_some, R.string.helped_some_text),
    NO(R.string.helped_no, R.string.helped_no_text),
}

/** Registreringene med bare plagene i [visible]. De som da ikke har noen igjen, utelates, men ikke de som er bare medisin. */
fun List<PainEntry>.onlyShowing(visible: List<Symptom>): List<PainEntry> = mapNotNull { e ->
    if (e.onlyMedicine) return@mapNotNull e
    val left = e.symptoms.filterTo(mutableSetOf()) { it in visible }
    if (left.isEmpty()) null else e.copy(symptoms = left)
}

/** Én registrering. Er [end] før [start], slutter den dagen etter. Den regnes til dagen den startet. */
@Serializable
data class PainEntry(
    @Serializable(DateSerializer::class) val date: LocalDate,
    @Serializable(TimeSerializer::class) val start: LocalTime,
    @Serializable(TimeSerializer::class) val end: LocalTime,
    /** Tom når det bare ble tatt medisin, uten å ha vondt. Da er [start] og [end] like. */
    val symptoms: Set<Symptom>,
    /** null = ikke oppgitt, også for registreringer fra før valget fantes. */
    val meal: Meal? = null,
    /** Fritekst, tom når ikke noe er skrevet. */
    val note: String = "",
    /** null = ikke oppgitt. */
    val strength: Strength? = null,
    /** Hva som ble tatt, tom når ikke noe er oppgitt. */
    val medicine: String = "",
    val helped: Helped? = null,
    /** Når den sist ble endret (millisekunder), 0 = aldri. Avgjør hvilken som er nyest når en sikkerhetskopi hentes inn. */
    val edited: Long = 0,
    val id: String = UUID.randomUUID().toString(),
) {
    /** Medisin tatt uten å ha vondt. Teller ikke som smerte noe sted. */
    val onlyMedicine: Boolean get() = symptoms.isEmpty() && medicine.isNotEmpty()
}

object DateSerializer : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("LocalDate", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}

object TimeSerializer : KSerializer<LocalTime> {
    override val descriptor = PrimitiveSerialDescriptor("LocalTime", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalTime) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalTime = LocalTime.parse(decoder.decodeString())
}
