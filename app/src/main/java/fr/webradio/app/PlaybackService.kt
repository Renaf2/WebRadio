package fr.webradio.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * Service de lecture : garde la radio active écran éteint ou app en arrière-plan,
 * et affiche la notification de contrôle (lecture / pause).
 */
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var alarmTone: Ringtone? = null
    private val handler = Handler(Looper.getMainLooper())
    private val sleepStop = Runnable {
        mediaSession?.player?.pause()
        SleepTimer.endsAt = 0L
    }

    // --- Reconnexion automatique des radios (coupure réseau, changement Wi-Fi / 4G) ---
    private var retries = 0
    private val retry = Runnable {
        val p = mediaSession?.player ?: return@Runnable
        if (p.currentMediaItem != null && p.playWhenReady) p.prepare()
    }

    // --- Réveil en douceur : le volume monte de 0 à 100 % en FADE_STEPS secondes ---
    private var fadeStep = 0
    private val fade = object : Runnable {
        override fun run() {
            val p = mediaSession?.player ?: return
            fadeStep++
            p.volume = (fadeStep / FADE_STEPS.toFloat()).coerceAtMost(1f)
            if (fadeStep < FADE_STEPS) handler.postDelayed(this, 1000L)
        }
    }

    private var alarmUrl = ""
    private var alarmHeard = false // la radio du réveil a réellement démarré

    companion object {
        const val ACTION_ALARM = "fr.webradio.app.PLAY_ALARM"
        const val ACTION_SLEEP = "fr.webradio.app.SLEEP_TIMER"
        const val ACTION_SNOOZE = "fr.webradio.app.ALARM_SNOOZE"
        const val ACTION_STOP_ALARM = "fr.webradio.app.ALARM_STOP"
        private const val ALARM_ACTIONS_ID = 4242
        private const val ALARM_CHANNEL = "webradio_alarm"
        private const val FADE_STEPS = 30
        private val RETRY_DELAYS = longArrayOf(2_000, 4_000, 8_000, 15_000, 30_000, 30_000, 30_000, 30_000)
    }

    private fun stopAlarmSound() {
        handler.removeCallbacks(fade)
        alarmTone?.stop()
        alarmTone = null
        alarmHeard = false
        alarmUrl = ""
        try {
            getSystemService(NotificationManager::class.java).cancel(ALARM_ACTIONS_ID)
        } catch (e: Exception) {
            // rien
        }
    }

    /** Relève le volume « médias » s'il est trop bas pour entendre le réveil (jamais baissé). */
    private fun ensureAudible() {
        try {
            val am = getSystemService(android.media.AudioManager::class.java)
            val max = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
            val min = (max * 0.4f).toInt().coerceAtLeast(1)
            if (am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) < min) {
                am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, min, 0)
            }
        } catch (e: Exception) {
            // réglage refusé : on laisse le volume tel quel
        }
    }

    /** Notification « Répéter / Arrêter » du réveil (distincte de celle de lecture, qui n'a pas ces boutons). */
    private fun showAlarmActions(name: String, url: String) {
        try {
            val nm = getSystemService(NotificationManager::class.java)
            if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(ALARM_CHANNEL) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(ALARM_CHANNEL, "Réveil radio", NotificationManager.IMPORTANCE_LOW),
                )
            }
            fun action(code: Int, act: String) = android.app.PendingIntent.getService(
                this, code,
                Intent(this, PlaybackService::class.java).setAction(act)
                    .putExtra("name", name).putExtra("url", url),
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
            )
            val n = NotificationCompat.Builder(this, ALARM_CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Réveil radio")
                .setContentText(name)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setOngoing(true)
                .setTimeoutAfter(2 * 60 * 60 * 1000L)
                .addAction(0, "Répéter ${AlarmScheduler.SNOOZE_MINUTES} min", action(20, ACTION_SNOOZE))
                .addAction(0, "Arrêter", action(21, ACTION_STOP_ALARM))
                .build()
            nm.notify(ALARM_ACTIONS_ID, n)
        } catch (e: Exception) {
            // notification refusée : le réveil joue quand même
        }
    }

    /** Lancement par le réveil : joue la radio choisie ; si le flux échoue, sonnerie d'alarme du téléphone. */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_SLEEP) {
            // Minuteur de sommeil : 0 minute = annuler
            handler.removeCallbacks(sleepStop)
            val minutes = intent.getIntExtra("minutes", 0)
            if (minutes > 0) {
                handler.postDelayed(sleepStop, minutes * 60_000L)
                SleepTimer.endsAt = System.currentTimeMillis() + minutes * 60_000L
            } else {
                SleepTimer.endsAt = 0L
            }
        }
        val act = intent?.action
        if (act == ACTION_SNOOZE || act == ACTION_STOP_ALARM) {
            val name = intent?.getStringExtra("name").orEmpty()
            val url = intent?.getStringExtra("url").orEmpty()
            mediaSession?.player?.pause()
            mediaSession?.player?.volume = 1f
            stopAlarmSound()
            if (act == ACTION_SNOOZE && url.startsWith("http")) {
                AlarmScheduler.snooze(this, name, url)
            }
        }
        if (intent?.action == ACTION_ALARM) {
            val url = intent.getStringExtra("url").orEmpty()
            val name = intent.getStringExtra("name").orEmpty().ifBlank { "Radio" }
            alarmUrl = url
            // Obligatoire dans les 5 secondes après startForegroundService, même si le lien est invalide
            showAlarmNotification(name)
            if (url.startsWith("https://") || url.startsWith("http://")) {
                mediaSession?.player?.let { player ->
                    handler.removeCallbacks(fade)
                    val gentle = AlarmStore(this).gentle
                    if (gentle) {
                        ensureAudible()
                        player.volume = 0.05f
                        fadeStep = 0
                        handler.postDelayed(fade, 1000L)
                    } else {
                        player.volume = 1f
                    }
                    showAlarmActions(name, url)
                    player.shuffleModeEnabled = false
                    player.repeatMode = androidx.media3.common.Player.REPEAT_MODE_OFF
                    player.setMediaItem(
                        MediaItem.Builder()
                            .setMediaId(url)
                            .setUri(url)
                            .setMediaMetadata(MediaMetadata.Builder().setTitle(name).build())
                            .build(),
                    )
                    player.prepare()
                    player.playWhenReady = true
                    val fallback = object : Player.Listener {
                        override fun onPlayerError(error: PlaybackException) {
                            player.removeListener(this)
                            playAlarmTone()
                        }

                        override fun onIsPlayingChanged(isPlaying: Boolean) {
                            if (isPlaying) player.removeListener(this)
                        }
                    }
                    player.addListener(fallback)
                }
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    // Notification de premier plan (obligatoire quand le service est lancé par une alarme) ;
    // même identifiant que celle de Media3, qui la remplace dès que la lecture démarre.
    private fun showAlarmNotification(name: String) {
        try {
            val channel = DefaultMediaNotificationProvider.DEFAULT_CHANNEL_ID
            if (Build.VERSION.SDK_INT >= 26) {
                val nm = getSystemService(NotificationManager::class.java)
                if (nm.getNotificationChannel(channel) == null) {
                    nm.createNotificationChannel(
                        NotificationChannel(channel, "Lecture", NotificationManager.IMPORTANCE_LOW),
                    )
                }
            }
            val notification = NotificationCompat.Builder(this, channel)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("Réveil radio")
                .setContentText(name)
                .setOngoing(true)
                .build()
            ServiceCompat.startForeground(
                this,
                DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID,
                notification,
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0,
            )
        } catch (e: Exception) {
            // le système a refusé : la lecture sera tentée quand même
        }
    }

    private fun playAlarmTone() {
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            alarmTone = RingtoneManager.getRingtone(this, uri)?.also {
                it.audioAttributes = android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                    .build()
                it.play()
            }
        } catch (e: Exception) {
            // pas de sonnerie disponible
        }
    }

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true) // pause si on débranche le casque
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                val item = player.currentMediaItem ?: return
                if (item.mediaId.startsWith("content:")) return // morceau local : pas de reconnexion
                val retriable = when (error.errorCode) {
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                    PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                    PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                    PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW,
                    -> true
                    else -> false
                }
                if (!retriable || !player.playWhenReady || retries >= RETRY_DELAYS.size) return
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) player.seekToDefaultPosition()
                handler.removeCallbacks(retry)
                handler.postDelayed(retry, RETRY_DELAYS[retries++])
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    retries = 0
                    if (alarmUrl.isNotEmpty()) alarmHeard = true
                } else if (alarmHeard && !player.playWhenReady) {
                    // le réveil est arrêté (pause depuis la notification, etc.) : on retire « Répéter / Arrêter »
                    player.volume = 1f
                    stopAlarmSound()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                handler.removeCallbacks(retry)
                retries = 0
            }
        })
        mediaSession = MediaSession.Builder(this, player).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Si la radio ne joue pas, on arrête le service quand l'app est fermée.
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(sleepStop)
        handler.removeCallbacks(retry)
        handler.removeCallbacks(fade)
        SleepTimer.endsAt = 0L
        alarmTone?.stop()
        alarmTone = null
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }
}
