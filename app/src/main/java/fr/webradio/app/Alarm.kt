package fr.webradio.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import java.util.Calendar

/**
 * Réveil radio. Tout reste sur l'appareil : heure, jours et station sont dans les préférences de l'app,
 * et l'alarme est programmée auprès d'Android (AlarmManager.setAlarmClock, avec l'autorisation « alarmes et rappels »).
 * Rien n'est envoyé à qui que ce soit ; seul le flux de la radio choisie est ouvert à l'heure dite.
 */
class AlarmStore(context: Context) {
    private val prefs = context.getSharedPreferences("alarm", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        set(v) = prefs.edit().putBoolean("enabled", v).apply()

    var hour: Int
        get() = prefs.getInt("hour", 7)
        set(v) = prefs.edit().putInt("hour", v).apply()

    var minute: Int
        get() = prefs.getInt("minute", 0)
        set(v) = prefs.edit().putInt("minute", v).apply()

    /** Jours de répétition : bit 0 = lundi ... bit 6 = dimanche. 0 = une seule fois (prochaine occurrence). */
    var days: Int
        get() = prefs.getInt("days", 0)
        set(v) = prefs.edit().putInt("days", v).apply()

    var stationName: String
        get() = prefs.getString("name", "") ?: ""
        set(v) = prefs.edit().putString("name", v).apply()

    var stationUrl: String
        get() = prefs.getString("url", "") ?: ""
        set(v) = prefs.edit().putString("url", v).apply()

    /** Réveil en douceur : volume qui monte en 30 s, et volume média relevé s'il est trop bas. */
    var gentle: Boolean
        get() = prefs.getBoolean("gentle", true)
        set(v) = prefs.edit().putBoolean("gentle", v).apply()
}

object AlarmScheduler {
    const val ACTION_FIRE = "fr.webradio.app.ALARM_FIRE"
    const val ACTION_SNOOZE_FIRE = "fr.webradio.app.ALARM_SNOOZE_FIRE"
    const val SNOOZE_MINUTES = 10

    /** Prochain déclenchement (millisecondes), ou -1 si le réveil est désactivé ou sans station. */
    fun nextTrigger(store: AlarmStore, now: Calendar = Calendar.getInstance()): Long {
        if (!store.enabled || store.stationUrl.isBlank()) return -1
        for (offset in 0..7) {
            val c = now.clone() as Calendar
            c.add(Calendar.DAY_OF_YEAR, offset)
            c.set(Calendar.HOUR_OF_DAY, store.hour)
            c.set(Calendar.MINUTE, store.minute)
            c.set(Calendar.SECOND, 0)
            c.set(Calendar.MILLISECOND, 0)
            val bit = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7 // lundi = 0
            val dayOk = store.days == 0 || (store.days shr bit) and 1 == 1
            if (dayOk && c.timeInMillis > now.timeInMillis) return c.timeInMillis
        }
        return -1
    }

    private fun firePending(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, 1,
            Intent(context, AlarmReceiver::class.java).setAction(ACTION_FIRE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun showPending(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 2, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun cancel(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(firePending(context))
    }

    /** (Re)programme le réveil selon les réglages enregistrés ; l'annule s'il est désactivé. */
    fun schedule(context: Context) {
        cancel(context)
        val t = nextTrigger(AlarmStore(context))
        if (t < 0) return
        setExact(context, t, firePending(context))
    }

    private fun setExact(context: Context, t: Long, pi: PendingIntent) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        try {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(t, showPending(context)), pi)
        } catch (e: SecurityException) {
            // Alarme exacte refusée par le système : on se rabat sur une alarme moins précise (quelques minutes
            // de décalage possibles) plutôt que de planter.
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi)
            } catch (e2: Exception) {
                // rien de plus possible
            }
        }
    }

    /** « Répéter » : relance la même radio dans [minutes] minutes (alarme distincte du réveil principal). */
    fun snooze(context: Context, name: String, url: String, minutes: Int = SNOOZE_MINUTES) {
        val pi = PendingIntent.getBroadcast(
            context, 3,
            Intent(context, AlarmReceiver::class.java)
                .setAction(ACTION_SNOOZE_FIRE)
                .putExtra("name", name)
                .putExtra("url", url),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        setExact(context, System.currentTimeMillis() + minutes * 60_000L, pi)
    }

    /** Lance la radio choisie (utilisé à l'heure du réveil et par « Tester maintenant »). */
    fun startPlayback(context: Context, name: String, url: String) {
        val i = Intent(context, PlaybackService::class.java)
            .setAction(PlaybackService.ACTION_ALARM)
            .putExtra("name", name)
            .putExtra("url", url)
        try {
            ContextCompat.startForegroundService(context, i)
        } catch (e: Exception) {
            // démarrage en arrière-plan refusé par le système : rien de plus à faire ici
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            AlarmScheduler.ACTION_FIRE -> {
                val store = AlarmStore(context)
                if (store.enabled && store.stationUrl.isNotBlank()) {
                    AlarmScheduler.startPlayback(context, store.stationName, store.stationUrl)
                    if (store.days == 0) store.enabled = false // réveil « une fois » : terminé
                }
                AlarmScheduler.schedule(context) // prochaine occurrence si répétition
            }
            AlarmScheduler.ACTION_SNOOZE_FIRE -> {
                val url = intent.getStringExtra("url").orEmpty()
                if (url.isNotBlank()) {
                    AlarmScheduler.startPlayback(context, intent.getStringExtra("name").orEmpty(), url)
                }
            }
            // Android efface les alarmes au redémarrage / après une mise à jour de l'app
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> AlarmScheduler.schedule(context)
        }
    }
}
