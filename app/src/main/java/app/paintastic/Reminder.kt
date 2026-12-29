package app.paintastic

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.paintastic.data.PainEntry
import app.paintastic.data.Settings
import app.paintastic.ui.withAppLocale
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * Den daglige påminnelsen. Android husker bare én alarm om gangen for oss, så neste dag settes opp når
 * dagens går av. Alarmen er ikke nøyaktig på minuttet, for det krever en egen tillatelse og er ikke nødvendig her.
 */
object Reminder {
    private const val CHANNEL = "reminder"
    private const val ID = 1

    /** Setter opp neste påminnelse ut fra innstillingene, eller fjerner den når den er slått av. */
    fun schedule(context: Context, now: ZonedDateTime = ZonedDateTime.now()) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(
            context, 0, Intent(context, ReminderReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (Settings.reminderOn) {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next(now, Settings.reminderTime).toInstant().toEpochMilli(), intent)
        } else {
            alarms.cancel(intent)
        }
    }

    /** Neste gang klokken er [time]: i dag hvis det ikke er passert, ellers i morgen. */
    fun next(now: ZonedDateTime, time: LocalTime): ZonedDateTime {
        val today = now.toLocalDate().atTime(time).atZone(now.zone)
        return if (today > now) today else now.toLocalDate().plusDays(1).atTime(time).atZone(now.zone)
    }

    /** Unødvendig når dagen alt har en registrering. Rett etter midnatt gjelder det dagen som nettopp er over. */
    fun needed(entries: List<PainEntry>, now: LocalDateTime): Boolean {
        val day = now.minusHours(4).toLocalDate()
        return entries.none { it.date >= day }
    }

    fun allowed(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    @SuppressLint("MissingPermission") // sjekkes av allowed()
    fun show(context: Context) {
        if (!allowed(context)) return
        val texts = context.withAppLocale()
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, texts.getString(R.string.reminder_title), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(texts.getString(R.string.reminder_notification_title))
            .setContentText(texts.getString(R.string.reminder_notification_text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(ID, notification)
    }
}

/** Får alarmen, og beskjed når telefonen har startet, appen er oppdatert eller klokken er endret. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Alarmen har ingen action; alle systemmeldingene har det
        if (intent.action == null && Settings.reminderOn) {
            val entries = (context.applicationContext as PaintasticApp).store.entries.value
            if (Reminder.needed(entries, LocalDateTime.now())) Reminder.show(context)
        }
        Reminder.schedule(context)
    }
}
