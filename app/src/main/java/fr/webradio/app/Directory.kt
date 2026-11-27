package fr.webradio.app

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.text.Collator
import java.util.Locale
import org.json.JSONArray

data class DirCountry(val code: String, val name: String, val count: Int)

fun flagEmoji(code: String): String =
    if (code.length != 2) "" else
        String(Character.toChars(0x1F1E6 + (code[0].uppercaseChar() - 'A'))) +
            String(Character.toChars(0x1F1E6 + (code[1].uppercaseChar() - 'A')))

/**
 * Client minimal de l'annuaire ouvert et gratuit radio-browser.info (sans clé, sans compte, sans pub).
 * Il n'est utilisé que si l'utilisateur active l'onglet « Monde ».
 * Seules les requêtes « liste des pays » et « stations du pays X » sont envoyées
 * (le serveur voit donc votre adresse IP et le pays demandé, rien d'autre).
 */
object Directory {

    private val SERVERS = listOf(
        "https://de1.api.radio-browser.info",
        "https://de2.api.radio-browser.info",
        "https://nl1.api.radio-browser.info",
        "https://at1.api.radio-browser.info",
    )

    private fun get(path: String): String {
        var last: Exception? = null
        for (server in SERVERS) {
            try {
                val c = URL(server + path).openConnection() as HttpURLConnection
                c.connectTimeout = 8000
                c.readTimeout = 20000
                c.setRequestProperty("User-Agent", "WebRadio/1.0 (open-source Android app)")
                if (c.responseCode in 200..299) {
                    return c.inputStream.bufferedReader().use { it.readText() }
                }
                c.disconnect()
            } catch (e: Exception) {
                last = e
            }
        }
        throw last ?: IOException("Annuaire indisponible")
    }

    /** Liste des pays (noms en français), triés par ordre alphabétique. */
    fun countries(): List<DirCountry> {
        val arr = JSONArray(get("/json/countries"))
        val collator = Collator.getInstance(Locale.FRENCH)
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.getJSONObject(i)
            val code = o.optString("iso_3166_1").uppercase()
            val count = o.optInt("stationcount", 0)
            if (code.length != 2 || count <= 0) return@mapNotNull null
            val french = Locale("", code).getDisplayCountry(Locale.FRENCH)
            val name = if (french.isBlank() || french == code) o.optString("name", code) else french
            DirCountry(code, name, count)
        }.sortedWith { a, b -> collator.compare(a.name, b.name) }
    }

    private val MARKS = Regex("\\p{M}+")
    private val NOT_ALNUM = Regex("[^\\p{L}\\p{N}]")
    private val foldMemo = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val normMemo = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** Pour la recherche : minuscules, sans accents ni ponctuation (les autres alphabets sont gardés). */
    internal fun fold(s: String): String {
        if (foldMemo.size > 5000) foldMemo.clear()
        return foldMemo.getOrPut(s) {
            java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD)
                .replace(MARKS, "")
                .replace(NOT_ALNUM, "")
        }
    }

    /** Nom « comparable » d'une station : comme [fold], sans suffixe « officiel », « france » ou « fr ». */
    internal fun norm(s: String): String {
        if (normMemo.size > 5000) normMemo.clear()
        return normMemo.getOrPut(s) { fold(s).removeSuffix("officiel").removeSuffix("france").removeSuffix("fr") }
    }

    /**
     * Adresses de flux à jour pour UNE station, par ordre de popularité (« Réparer le lien »).
     * Seules les stations dont le nom correspond exactement sont gardées. Requête envoyée :
     * le nom de la station (et son pays), rien d'autre.
     */
    fun alternatives(name: String, cc: String, allowHttp: Boolean): List<String> {
        val q = java.net.URLEncoder.encode(name, "UTF-8")
        val country = if (cc.length == 2) "&countrycode=$cc" else ""
        val arr = JSONArray(
            get("/json/stations/search?name=$q$country&hidebroken=true&order=clickcount&reverse=true&limit=30")
        )
        val wanted = norm(name)
        val out = ArrayList<String>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (norm(o.optString("name")) != wanted) continue
            val url = o.optString("url_resolved").ifBlank { o.optString("url") }.trim()
            if (url.startsWith("https://") || (allowHttp && url.startsWith("http://"))) out.add(url)
        }
        return out.distinct()
    }

    /** Stations les plus écoutées d'un pays. Par défaut seuls les flux https sont gardés. */
    fun stations(code: String, allowHttp: Boolean): List<Station> {
        val arr = JSONArray(
            get("/json/stations/bycountrycodeexact/$code?hidebroken=true&order=clickcount&reverse=true&limit=400")
        )
        val out = ArrayList<Station>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val name = o.optString("name").trim()
            val url = o.optString("url_resolved").ifBlank { o.optString("url") }.trim()
            val ok = url.startsWith("https://") || (allowHttp && url.startsWith("http://"))
            val logo = o.optString("favicon").trim().takeIf { it.startsWith("https://") } ?: ""
            if (name.isNotBlank() && ok) out.add(Station(name, url, "", code, logo = logo))
        }
        return out.distinctBy { it.url }.take(200)
    }
}
