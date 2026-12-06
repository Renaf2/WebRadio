package fr.webradio.app

import android.content.Context
import android.content.SharedPreferences

/**
 * Mémorise, sur l'appareil seulement, la dernière radio et le dernier morceau écoutés,
 * pour les proposer à la réouverture de l'app. Rien n'est envoyé.
 */
object Resume {
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs == null) prefs = context.applicationContext.getSharedPreferences("resume", Context.MODE_PRIVATE)
    }

    fun saveRadio(name: String, url: String, cc: String) {
        prefs?.edit()?.putString("r_name", name)?.putString("r_url", url)?.putString("r_cc", cc)?.apply()
    }

    fun radio(): Station? {
        val p = prefs ?: return null
        val url = p.getString("r_url", null) ?: return null
        if (!url.startsWith("https://") && !url.startsWith("http://")) return null
        return Station(p.getString("r_name", "Radio") ?: "Radio", url, cc = p.getString("r_cc", "") ?: "")
    }

    fun saveTrack(uri: String, positionMs: Long) {
        prefs?.edit()?.putString("t_uri", uri)?.putLong("t_pos", positionMs.coerceAtLeast(0L))?.apply()
    }

    fun trackUri(): String? = prefs?.getString("t_uri", null)

    fun trackPosition(): Long = prefs?.getLong("t_pos", 0L) ?: 0L
}
