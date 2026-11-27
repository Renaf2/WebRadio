package fr.webradio.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Minuteur de sommeil : moment (en ms) où la radio s'arrêtera, 0 si aucun minuteur. Géré par PlaybackService. */
object SleepTimer {
    var endsAt by mutableStateOf(0L)
}
