package app.paintastic.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.time.LocalTime

/** Utseendevalgene og egne navn, lagret på telefonen. */
object Settings {
    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    }

    /** Tilbake til slik appen var da den ble installert. */
    fun clear() = prefs.edit { clear() }

    var theme: String?
        get() = prefs.getString("theme", null)
        set(value) = prefs.edit { putString("theme", value) }

    var fontSize: String?
        get() = prefs.getString("fontSize", null)
        set(value) = prefs.edit { putString("fontSize", value) }

    fun symptomName(symptom: Symptom): String? = prefs.getString("name_${symptom.name}", null)

    /** KI-appen som ble brukt sist. */
    var aiApp: String?
        get() = prefs.getString("aiApp", null)
        set(value) = prefs.edit { putString("aiApp", value) }

    var reminderOn: Boolean
        get() = prefs.getBoolean("reminderOn", false)
        set(value) = prefs.edit { putBoolean("reminderOn", value) }

    var reminderTime: LocalTime
        get() = prefs.getString("reminderTime", null)?.let(LocalTime::parse) ?: LocalTime.of(20, 0)
        set(value) = prefs.edit { putString("reminderTime", value.toString()) }

    fun symptomColor(symptom: Symptom): String? = prefs.getString("color_${symptom.name}", null)

    fun saveSymptomColor(symptom: Symptom, color: String) = prefs.edit { putString("color_${symptom.name}", color) }

    /** null = standardnavnet, tom = skjult. */
    fun saveSymptomName(symptom: Symptom, name: String?) = prefs.edit { putString("name_${symptom.name}", name) }
}
