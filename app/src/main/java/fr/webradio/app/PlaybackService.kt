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

    companion object {
        const val ACTION_ALARM = "fr.webradio.app.PLAY_ALARM"
        const val ACTION_SLEEP = "fr.webradio.app.SLEEP_TIMER"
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
        if (intent?.action == ACTION_ALARM) {
            val url = intent.getStringExtra("url").orEmpty()
            val name = intent.getStringExtra("name").orEmpty().ifBlank { "Radio" }
            // Obligatoire dans les 5 secondes après startForegroundService, même si le lien est invalide
            showAlarmNotification(name)
            if (url.startsWith("https://") || url.startsWith("http://")) {
                mediaSession?.player?.let { player ->
                    player.volume = 1f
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
