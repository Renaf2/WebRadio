package fr.webradio.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Réglage « Afficher les logos des stations » (désactivé par défaut). */
object LogoSettings {
    var enabled by mutableStateOf(false)
}

/**
 * Charge le logo fourni par la station elle-même (adresse indiquée dans l'annuaire),
 * uniquement si l'utilisateur a activé l'option. Chaque logo est téléchargé une seule fois,
 * puis gardé dans le cache de l'app (effaçable depuis l'onglet Monde).
 * Aucun service tiers : la requête part vers le site de la radio, comme son flux audio.
 */
object LogoLoader {
    private val memory = LruCache<String, Bitmap>(64)
    private val failed = HashSet<String>()

    fun load(context: Context, url: String): Bitmap? {
        if (!url.startsWith("https://")) return null
        memory.get(url)?.let { return it }
        synchronized(failed) { if (url in failed) return null }

        val dir = File(context.cacheDir, "logos").apply { mkdirs() }
        val file = File(dir, sha256(url))
        if (!file.exists() && !download(url, file)) {
            synchronized(failed) { failed.add(url) }
            return null
        }
        val bmp = decode(file)
        if (bmp == null) {
            file.delete()
            synchronized(failed) { failed.add(url) }
            return null
        }
        memory.put(url, bmp)
        return bmp
    }

    fun clear(context: Context) {
        memory.evictAll()
        synchronized(failed) { failed.clear() }
        File(context.cacheDir, "logos").deleteRecursively()
    }

    private fun download(url: String, target: File): Boolean = try {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 6000
        c.readTimeout = 8000
        c.setRequestProperty("User-Agent", "WebRadio/1.0")
        if (c.responseCode !in 200..299) {
            c.disconnect()
            false
        } else {
            val tmp = File(target.parentFile, target.name + ".tmp")
            var total = 0
            c.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(8192)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_BYTES) throw java.io.IOException("trop gros")
                        out.write(buf, 0, n)
                    }
                }
            }
            tmp.renameTo(target)
        }
    } catch (e: Exception) {
        false
    }

    private fun decode(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 512) sample *= 2
        return BitmapFactory.decodeFile(
            file.path,
            BitmapFactory.Options().apply { inSampleSize = sample },
        )
    }

    private fun sha256(s: String): String =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray())
            .joinToString("") { "%02x".format(it) }

    private const val MAX_BYTES = 1_000_000
}

/** Logo distant sur fond blanc arrondi ; affiche [fallback] tant qu'il n'est pas disponible. */
@Composable
fun RemoteLogo(url: String, name: String, size: Dp, fallback: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    val bitmap by produceState<Bitmap?>(null, url) {
        value = withContext(Dispatchers.IO) { LogoLoader.load(context, url) }
    }
    val b = bitmap
    if (b != null) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(size * 0.2f))
                .background(Color.White)
                .padding(size * 0.08f),
        ) {
            Image(
                bitmap = b.asImageBitmap(),
                contentDescription = name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
    } else {
        fallback()
    }
}


/**
 * Mémoire locale « nom de station -> adresse du logo », alimentée par l'annuaire quand on le consulte.
 * Elle permet d'afficher les logos aussi dans les onglets des pays et les favoris, sans nouvelle requête.
 * Stockée uniquement sur l'appareil ; vidée avec « Vider le cache des logos ».
 */
object LogoIndex {
    private var prefs: android.content.SharedPreferences? = null
    private val map = HashMap<String, String>()
    private var version by androidx.compose.runtime.mutableStateOf(0)

    fun init(context: android.content.Context) {
        if (prefs != null) return
        val p = context.getSharedPreferences("logo_index", android.content.Context.MODE_PRIVATE)
        prefs = p
        p.all.forEach { (k, v) -> if (v is String) map[k] = v }
    }

    private fun key(name: String, cc: String) = Directory.norm(name) + "|" + cc.uppercase()

    /** Retient les logos des stations de l'annuaire (https uniquement, déjà filtrés). */
    fun learn(list: List<Station>) {
        val p = prefs ?: return
        val ed = p.edit()
        var changed = false
        for (s in list) {
            if (s.logo.isEmpty() || map.size > 4000) continue
            for (k in listOf(key(s.name, s.cc), key(s.name, ""))) {
                if (map[k] == null) {
                    map[k] = s.logo
                    ed.putString(k, s.logo)
                    changed = true
                }
            }
        }
        if (changed) {
            ed.apply()
            version++
        }
    }

    fun lookup(name: String, cc: String): String {
        @Suppress("UNUSED_VARIABLE") val v = version // fait se redessiner l'écran quand de nouveaux logos arrivent
        return map[key(name, cc)] ?: map[key(name, "")] ?: ""
    }

    fun clear() {
        prefs?.edit()?.clear()?.apply()
        map.clear()
        version++
    }
}
