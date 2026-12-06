package fr.webradio.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/**
 * [id] sert à retrouver le logo : si un fichier `app/src/main/res/drawable-nodpi/logo_<id>.png`
 * existe, il est affiché ; sinon l'app affiche une pastille colorée avec les initiales.
 * [cc] est le code pays ISO (FR, GB, US...) ; vide pour les stations ajoutées par l'utilisateur.
 */
data class Station(
    val name: String,
    val url: String,
    val id: String = "",
    val cc: String = "",
    val custom: Boolean = false,
    val logo: String = "", // adresse https du logo fournie par la station (annuaire), optionnel
)

/** Réglages observables par l'interface (valeurs enregistrées par [StationStore]). */
object AppSettings {
    var directory by androidx.compose.runtime.mutableStateOf(false)
    var allowHttp by androidx.compose.runtime.mutableStateOf(false)
}

/** Un onglet = un pays. [code] vide = onglet « Mes stations ». */
data class CountryTab(val code: String, val label: String) {
    val flag: String
        get() = if (code.length != 2) "" else
            String(Character.toChars(0x1F1E6 + (code[0] - 'A'))) +
                String(Character.toChars(0x1F1E6 + (code[1] - 'A')))
}

/** Ordre des onglets. Pour ajouter un pays : une ligne ici + ses stations dans DEFAULT_STATIONS. */
val TABS = listOf(
    CountryTab("FAV", "⭐ Favoris"),
    CountryTab("FR", "France"),
    CountryTab("GB", "Royaume-Uni"),
    CountryTab("US", "États-Unis"),
    CountryTab("DE", "Allemagne"),
    CountryTab("CH", "Suisse"),
    CountryTab("BE", "Belgique"),
    CountryTab("NL", "Pays-Bas"),
    CountryTab("IT", "Italie"),
    CountryTab("AT", "Autriche"),
    CountryTab("SE", "Suède"),
    CountryTab("AU", "Australie"),
    CountryTab("JP", "Japon"),
    CountryTab("WORLD", "🌍 Monde"),
    CountryTab("", "Mes stations"),
)

/**
 * Stations par défaut (flux publics) + stations ajoutées par l'utilisateur.
 * Les stations ajoutées sont stockées uniquement sur l'appareil (SharedPreferences),
 * rien n'est jamais envoyé à un serveur.
 *
 * Les URL de flux peuvent changer avec le temps : si une station ne fonctionne plus,
 * modifiez simplement son URL ci-dessous.
 */
class StationStore(context: Context) {

    private val prefs = context.getSharedPreferences("custom_stations", Context.MODE_PRIVATE)

    private val settings = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Annuaire mondial (onglet Monde) : désactivé par défaut. */
    fun directoryEnabled(): Boolean = settings.getBoolean("directory", false)
    fun setDirectoryEnabled(v: Boolean) {
        settings.edit().putBoolean("directory", v).apply()
        AppSettings.directory = v
    }

    /** Inclure les flux http non chiffrés dans l'annuaire : désactivé par défaut. */
    fun allowHttp(): Boolean = settings.getBoolean("allow_http", false)
    fun setAllowHttp(v: Boolean) {
        settings.edit().putBoolean("allow_http", v).apply()
        AppSettings.allowHttp = v
    }

    /** Thème sombre : désactivé par défaut (thème clair). */
    fun darkTheme(): Boolean = settings.getBoolean("dark", false)
    fun setDarkTheme(v: Boolean) {
        settings.edit().putBoolean("dark", v).apply()
        ThemeSettings.dark = v
    }

    /** Afficher les logos fournis par les stations : désactivé par défaut. */
    fun logosEnabled(): Boolean = settings.getBoolean("logos", false)
    fun setLogosEnabled(v: Boolean) {
        settings.edit().putBoolean("logos", v).apply()
        LogoSettings.enabled = v
    }

    // ----- Favoris : stockés uniquement sur l'appareil -----
    private val favPrefs = context.getSharedPreferences("favorites", Context.MODE_PRIVATE)

    fun favorites(): List<Station> {
        val arr = JSONArray(favPrefs.getString("list", "[]") ?: "[]")
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Station(
                name = o.getString("name"),
                url = o.getString("url"),
                id = o.optString("id"),
                cc = o.optString("cc"),
                custom = o.optBoolean("custom"),
                logo = o.optString("logo"),
            ).fixed()
        }
    }

    fun toggleFavorite(station: Station) {
        val current = favorites()
        val next = if (current.any { it.url == station.url }) {
            current.filter { it.url != station.url }
        } else {
            current + station
        }
        saveFavorites(next)
    }

    /** Déplace un favori vers le haut (-1) ou le bas (+1). */
    fun moveFavorite(url: String, delta: Int) {
        val l = favorites().toMutableList()
        val i = l.indexOfFirst { it.url == url }
        val j = i + delta
        if (i < 0 || j < 0 || j >= l.size) return
        l.add(j, l.removeAt(i))
        saveFavorites(l)
    }

    /** Trie les favoris par ordre alphabétique. */
    fun sortFavorites() = saveFavorites(favorites().sortedBy { Directory.fold(it.name) })

    private fun saveFavorites(list: List<Station>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("name", it.name).put("url", it.url).put("id", it.id)
                    .put("cc", it.cc).put("custom", it.custom).put("logo", it.logo),
            )
        }
        favPrefs.edit().putString("list", arr.toString()).apply()
    }

    // ----- Liens réparés (« Réparer le lien ») : ancienne adresse -> adresse à jour, sur l'appareil -----
    private val repairPrefs = context.getSharedPreferences("repairs", Context.MODE_PRIVATE)

    private fun resolve(url: String): String {
        var u = url
        repeat(5) { u = repairPrefs.getString(u, null) ?: return u }
        return u
    }

    fun saveRepair(oldUrl: String, newUrl: String) {
        if (oldUrl != newUrl) repairPrefs.edit().putString(oldUrl, newUrl).apply()
    }

    private fun Station.fixed() = copy(url = resolve(url))

    fun all(): List<Station> = DEFAULT_STATIONS.map { it.fixed() } + custom()

    private fun custom(): List<Station> {
        val raw = prefs.getString(KEY, "[]") ?: "[]"
        val arr = JSONArray(raw)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Station(o.getString("name"), o.getString("url"), custom = true)
        }
    }

    fun add(name: String, url: String) {
        val list = custom() + Station(name.trim(), url.trim(), custom = true)
        save(list)
    }

    fun remove(url: String) {
        save(custom().filter { it.url != url })
        saveFavorites(favorites().filter { it.url != url })
    }

    private fun save(list: List<Station>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("name", it.name).put("url", it.url))
        }
        prefs.edit().putString(KEY, arr.toString()).apply()
    }

    // ----- Sauvegarde / restauration : fichier choisi par l'utilisateur, rien ne quitte l'appareil -----

    fun exportJson(alarm: AlarmStore): String {
        val repairs = JSONObject()
        repairPrefs.all.forEach { (k, v) -> if (v is String) repairs.put(k, v) }
        return JSONObject()
            .put("app", "WebRadio")
            .put("version", 1)
            .put("favorites", JSONArray(favPrefs.getString("list", "[]") ?: "[]"))
            .put("custom", JSONArray(prefs.getString(KEY, "[]") ?: "[]"))
            .put("repairs", repairs)
            .put(
                "settings",
                JSONObject().put("dark", darkTheme()).put("directory", directoryEnabled())
                    .put("allowHttp", allowHttp()).put("logos", logosEnabled()),
            )
            .put(
                "alarm",
                JSONObject().put("enabled", alarm.enabled).put("hour", alarm.hour).put("minute", alarm.minute)
                    .put("days", alarm.days).put("name", alarm.stationName).put("url", alarm.stationUrl)
                    .put("gentle", alarm.gentle),
            )
            .toString(2)
    }

    /** Remplace favoris, stations perso, réglages et réveil par ceux du fichier. false si le fichier n'est pas une sauvegarde WebRadio. */
    fun importJson(text: String, alarm: AlarmStore): Boolean {
        val o = try {
            JSONObject(text)
        } catch (e: Exception) {
            return false
        }
        if (o.optString("app") != "WebRadio") return false

        fun okUrl(u: String) = u.length in 10..2000 && (u.startsWith("https://") || u.startsWith("http://"))

        val favs = ArrayList<Station>()
        o.optJSONArray("favorites")?.let { a ->
            for (i in 0 until a.length()) {
                val x = a.optJSONObject(i) ?: continue
                val name = x.optString("name").trim().take(120)
                val url = x.optString("url").trim()
                if (name.isEmpty() || !okUrl(url)) continue
                favs.add(
                    Station(
                        name, url, x.optString("id").take(60), x.optString("cc").take(2),
                        x.optBoolean("custom"), x.optString("logo").takeIf { it.startsWith("https://") } ?: "",
                    ),
                )
            }
        }
        val customs = ArrayList<Station>()
        o.optJSONArray("custom")?.let { a ->
            for (i in 0 until a.length()) {
                val x = a.optJSONObject(i) ?: continue
                val name = x.optString("name").trim().take(120)
                val url = x.optString("url").trim()
                if (name.isNotEmpty() && okUrl(url) && url.startsWith("https://")) {
                    customs.add(Station(name, url, custom = true))
                }
            }
        }
        saveFavorites(favs.distinctBy { it.url }.take(2000))
        save(customs.distinctBy { it.url }.take(2000))

        val rep = repairPrefs.edit().clear()
        o.optJSONObject("repairs")?.let { r ->
            r.keys().forEach { k ->
                val v = r.optString(k)
                if (okUrl(k) && okUrl(v)) rep.putString(k, v)
            }
        }
        rep.apply()

        o.optJSONObject("settings")?.let { s ->
            if (s.has("dark")) setDarkTheme(s.optBoolean("dark"))
            if (s.has("directory")) setDirectoryEnabled(s.optBoolean("directory"))
            if (s.has("allowHttp")) setAllowHttp(s.optBoolean("allowHttp"))
            if (s.has("logos")) setLogosEnabled(s.optBoolean("logos"))
        }
        o.optJSONObject("alarm")?.let { a ->
            val url = a.optString("url").trim()
            alarm.hour = a.optInt("hour", 7).coerceIn(0, 23)
            alarm.minute = a.optInt("minute", 0).coerceIn(0, 59)
            alarm.days = a.optInt("days", 0).coerceIn(0, 127)
            alarm.stationName = a.optString("name").take(120)
            alarm.stationUrl = if (okUrl(url)) url else ""
            alarm.gentle = a.optBoolean("gentle", true)
            alarm.enabled = a.optBoolean("enabled", false) && alarm.stationUrl.isNotBlank()
        }
        return true
    }

    companion object {
        private const val KEY = "list"

        private const val RF = "https://icecast.radiofrance.fr/"
        private const val NRJ = "https://scdn.nrjaudio.fm/adwz1/fr/"
        private const val BBC = "https://stream.live.vc.bbcmedia.co.uk/"
        private const val SRG = "https://stream.srg-ssr.ch/m/"
        private const val RTBF = "https://radios.rtbf.be/"
        private const val NPO = "https://icecast.omroep.nl/"
        private const val RAI = "https://icestreaming.rai.it/"
        private const val ORF = "https://orf-live.ors-shoutcast.at/"
        private const val SR = "https://http-live.sr.se/"
        private const val ABC = "https://live-radio01.mediahubaustralia.com/"

        private fun s(cc: String, name: String, url: String, id: String) =
            Station(name, url, id, cc)

        val DEFAULT_STATIONS = listOf(
            // ===== France : Radio France =====
            s("FR", "France Inter", RF + "franceinter-midfi.mp3", "france_inter"),
            s("FR", "franceinfo", RF + "franceinfo-midfi.mp3", "franceinfo"),
            s("FR", "France Culture", RF + "franceculture-midfi.mp3", "france_culture"),
            s("FR", "France Musique", RF + "francemusique-midfi.mp3", "france_musique"),
            s("FR", "France Musique Classique Plus", RF + "francemusiqueclassiqueplus-midfi.mp3", "fm_classique_plus"),
            s("FR", "France Musique La Jazz", RF + "francemusiquelajazz-midfi.mp3", "fm_jazz"),
            s("FR", "Mouv'", RF + "mouv-midfi.mp3", "mouv"),
            s("FR", "FIP", RF + "fip-midfi.mp3", "fip"),
            s("FR", "FIP Rock", RF + "fiprock-midfi.mp3", "fip_rock"),
            s("FR", "FIP Jazz", RF + "fipjazz-midfi.mp3", "fip_jazz"),
            s("FR", "FIP Groove", RF + "fipgroove-midfi.mp3", "fip_groove"),
            s("FR", "FIP Monde", RF + "fipworld-midfi.mp3", "fip_world"),
            s("FR", "FIP Électro", RF + "fipelectro-midfi.mp3", "fip_electro"),
            s("FR", "FIP Reggae", RF + "fipreggae-midfi.mp3", "fip_reggae"),
            s("FR", "FIP Nouveautés", RF + "fipnouveautes-midfi.mp3", "fip_nouveautes"),
            // ===== France : généralistes et musicales =====
            s("FR", "RTL", "https://streaming.radio.rtl.fr/rtl-1-44-128", "rtl"),
            s("FR", "RTL2", "https://streaming.radio.rtl2.fr/rtl2-1-44-128", "rtl2"),
            s("FR", "Fun Radio", "https://live.m6radio.quortex.io/webpHJPXnXrN7B6J7Q8mcqmxP/groupfun/national/long/index.m3u8", "fun_radio"),
            s("FR", "Europe 1", "https://stream.europe1.fr/europe1.mp3", "europe1"),
            s("FR", "RMC", "https://audio.bfmtv.com/rmcradio_128.mp3", "rmc"),
            s("FR", "BFM Business", "https://audio.bfmtv.com/bfmbusiness_128.mp3", "bfm_business"),
            s("FR", "Skyrock", "https://icecast.skyrock.net/s/natio_mp3_128k", "skyrock"),
            s("FR", "NRJ", "https://streaming.nrjaudio.fm/oumvmk8fnozc?origine=fluxradios", "nrj"),
            s("FR", "Nostalgie", NRJ + "30601/mp3_128.mp3", "nostalgie"),
            s("FR", "Chérie FM", "https://streaming.nrjaudio.fm/ou2n2epw5hs7", "cherie_fm"),
            s("FR", "Rire & Chansons", NRJ + "30401/mp3_128.mp3", "rire_chansons"),
            s("FR", "Radio Nova", "https://novazz.ice.infomaniak.ch/novazz-128.mp3", "nova"),
            s("FR", "Radio Classique", "https://radioclassique.ice.infomaniak.ch/radioclassique-high.mp3", "radio_classique"),
            s("FR", "Jazz Radio", "https://jazzradio.ice.infomaniak.ch/jazzradio-high.mp3", "jazz_radio"),
            s("FR", "TSF Jazz", "https://tsfjazz.ice.infomaniak.ch/tsfjazz-high.mp3", "tsf_jazz"),
            s("FR", "Radio Meuh", "https://radiomeuh.ice.infomaniak.ch/radiomeuh-128.mp3", "radio_meuh"),
            s("FR", "Ouï FM", "https://ouifm.ice.infomaniak.ch/ouifm-high.mp3", "oui_fm"),

            // ===== Royaume-Uni (BBC : certaines chaînes nationales sont limitées au Royaume-Uni) =====
            s("GB", "BBC World Service", BBC + "bbc_world_service", "bbc_world_service"),
            s("GB", "BBC Radio 1", BBC + "bbc_radio_one", "bbc_radio_1"),
            s("GB", "BBC Radio 2", BBC + "bbc_radio_two", "bbc_radio_2"),
            s("GB", "BBC Radio 3", BBC + "bbc_radio_three", "bbc_radio_3"),
            s("GB", "BBC Radio 4", BBC + "bbc_radio_fourfm", "bbc_radio_4"),
            s("GB", "BBC Radio 6 Music", BBC + "bbc_6music", "bbc_6music"),

            // ===== États-Unis (radios indépendantes, écoute gratuite) =====
            s("US", "SomaFM - Groove Salad", "https://ice1.somafm.com/groovesalad-128-mp3", "soma_groove_salad"),
            s("US", "SomaFM - Secret Agent", "https://ice1.somafm.com/secretagent-128-mp3", "soma_secret_agent"),
            s("US", "SomaFM - Drone Zone", "https://ice1.somafm.com/dronezone-128-mp3", "soma_drone_zone"),
            s("US", "SomaFM - Deep Space One", "https://ice1.somafm.com/deepspaceone-128-mp3", "soma_deep_space"),
            s("US", "SomaFM - Lush", "https://ice1.somafm.com/lush-128-mp3", "soma_lush"),
            s("US", "Radio Paradise", "https://stream.radioparadise.com/mp3-192", "radio_paradise"),
            s("US", "KEXP Seattle", "https://kexp.streamguys1.com/kexp160.aac", "kexp"),
            s("US", "WFMU", "https://stream0.wfmu.org/freeform-128k", "wfmu"),

            // ===== Allemagne =====
            s("DE", "Deutschlandfunk", "https://st01.sslstream.dlf.de/dlf/01/128/mp3/stream.mp3", "dlf"),
            s("DE", "Deutschlandfunk Kultur", "https://st02.sslstream.dlf.de/dlf/02/128/mp3/stream.mp3", "dlf_kultur"),
            s("DE", "Deutschlandfunk Nova", "https://st03.sslstream.dlf.de/dlf/03/128/mp3/stream.mp3", "dlf_nova"),

            // ===== Suisse (SRG SSR) =====
            s("CH", "RTS La Première", SRG + "la-1ere/mp3_128", "rts_la_premiere"),
            s("CH", "RTS Couleur 3", SRG + "couleur3/mp3_128", "rts_couleur3"),
            s("CH", "Radio Swiss Classic", SRG + "rsc_fr/mp3_128", "swiss_classic"),
            s("CH", "Radio Swiss Jazz", SRG + "rsj/mp3_128", "swiss_jazz"),
            s("CH", "Radio Swiss Pop", SRG + "rsp/mp3_128", "swiss_pop"),

            // ===== Belgique (RTBF) =====
            s("BE", "La Première", RTBF + "lapremiere-128.mp3", "rtbf_premiere"),
            s("BE", "VivaCité", RTBF + "vivacite-128.mp3", "rtbf_vivacite"),
            s("BE", "Pure FM", RTBF + "pure-128.mp3", "rtbf_pure"),
            s("BE", "Classic 21", RTBF + "classic21-128.mp3", "rtbf_classic21"),

            // ===== Pays-Bas (NPO) =====
            s("NL", "NPO Radio 1", NPO + "radio1-bb-mp3", "npo_radio1"),
            s("NL", "NPO Radio 2", NPO + "radio2-bb-mp3", "npo_radio2"),
            s("NL", "NPO Radio 4 (classique)", NPO + "radio4-bb-mp3", "npo_radio4"),
            s("NL", "NPO Radio 5", NPO + "radio5-bb-mp3", "npo_radio5"),

            // ===== Italie (RAI) =====
            s("IT", "Rai Radio 1", RAI + "1.mp3", "rai_radio1"),
            s("IT", "Rai Radio 2", RAI + "2.mp3", "rai_radio2"),
            s("IT", "Rai Radio 3", RAI + "3.mp3", "rai_radio3"),

            // ===== Autriche (ORF) =====
            s("AT", "Ö1", ORF + "oe1-q2a", "orf_oe1"),
            s("AT", "FM4", ORF + "fm4-q2a", "orf_fm4"),

            // ===== Suède (Sveriges Radio) =====
            s("SE", "Sveriges Radio P1", SR + "p1-mp3-192", "sr_p1"),
            s("SE", "Sveriges Radio P2", SR + "p2-mp3-192", "sr_p2"),
            s("SE", "Sveriges Radio P3", SR + "p3-mp3-192", "sr_p3"),

            // ===== Australie (ABC) =====
            s("AU", "triple j", ABC + "2TJW/mp3/", "abc_triple_j"),
            s("AU", "Double J", ABC + "DJDW/mp3/", "abc_double_j"),
            s("AU", "ABC Classic", ABC + "2FMW/mp3/", "abc_classic"),
            s("AU", "ABC Jazz", ABC + "JAZW/mp3/", "abc_jazz"),
            s("AU", "ABC Radio National", ABC + "2RNW/mp3/", "abc_radio_national"),

            // ===== Japon =====
            s("JP", "LISTEN.moe (J-Pop)", "https://listen.moe/stream", "listen_moe"),
        )
    }
}
