package fr.webradio.app

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.max
import kotlin.math.min

/** Un morceau de la bibliothèque locale. [src] = dossier d'origine (vide si ajouté fichier par fichier). */
data class Track(
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val no: Int,
    val durationMs: Long,
    val src: String = "",
) {
    fun toMediaItem(): MediaItem =
        MediaItem.Builder()
            .setMediaId(uri)
            .setUri(Uri.parse(uri))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist.ifBlank { null })
                    .setAlbumTitle(album.ifBlank { null })
                    .build(),
            )
            .build()
}

/**
 * Bibliothèque musicale locale. Les morceaux sont choisis par l'utilisateur avec le sélecteur de fichiers
 * d'Android (dossier ou fichiers) : l'app n'a aucune permission de stockage et ne voit que ce qu'on lui donne.
 * Rien ne quitte l'appareil ; la liste (titres, artistes, durées) est gardée dans un fichier privé de l'app.
 */
object MusicLibrary {
    var tracks by mutableStateOf<List<Track>>(emptyList())
        private set
    var folders by mutableStateOf<List<String>>(emptyList())
        private set

    /** Message de progression pendant l'analyse, null sinon. */
    var status by mutableStateOf<String?>(null)
        private set

    private var appContext: Context? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var busy = false

    // Formats lus par le lecteur d'Android/ExoPlayer (WMA et AIFF ne le sont pas)
    private val AUDIO_EXT = setOf("mp3", "m4a", "aac", "flac", "ogg", "oga", "opus", "wav", "amr", "mka", "webm")

    private fun file() = File(appContext!!.filesDir, "music_library.json")

    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        scope.launch {
            try {
                val f = file()
                if (!f.exists()) return@launch
                val o = JSONObject(f.readText())
                val fl = o.optJSONArray("folders") ?: JSONArray()
                val tl = o.optJSONArray("tracks") ?: JSONArray()
                folders = (0 until fl.length()).map { fl.getString(it) }
                tracks = (0 until tl.length()).map {
                    val t = tl.getJSONObject(it)
                    Track(
                        uri = t.getString("u"),
                        title = t.optString("t"),
                        artist = t.optString("a"),
                        album = t.optString("al"),
                        no = t.optInt("n"),
                        durationMs = t.optLong("d"),
                        src = t.optString("s"),
                    )
                }
            } catch (e: Exception) {
                // fichier illisible : bibliothèque vide, à reconstruire
            }
        }
    }

    private fun save() {
        try {
            val arr = JSONArray()
            tracks.forEach {
                arr.put(
                    JSONObject().put("u", it.uri).put("t", it.title).put("a", it.artist)
                        .put("al", it.album).put("n", it.no).put("d", it.durationMs).put("s", it.src),
                )
            }
            file().writeText(JSONObject().put("folders", JSONArray(folders)).put("tracks", arr).toString())
        } catch (e: Exception) {
            // espace insuffisant : la liste sera reconstruite au prochain ajout
        }
    }

    private fun keepAccess(uri: Uri) {
        try {
            appContext?.contentResolver?.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: Exception) {
            // certains fournisseurs ne permettent pas l'accès durable : le morceau marchera tant que l'app tourne
        }
    }

    fun addFolder(uri: Uri) {
        if (uri.toString() in folders) return
        keepAccess(uri)
        folders = folders + uri.toString()
        refresh()
    }

    fun addFiles(uris: List<Uri>) {
        uris.forEach { keepAccess(it) }
        refresh(uris)
    }

    /** Relit les dossiers (nouveaux morceaux, morceaux supprimés) et ajoute les fichiers donnés. */
    fun refresh(extraFiles: List<Uri> = emptyList()) {
        val ctx = appContext ?: return
        if (busy) return
        busy = true
        status = "Analyse de la musique…"
        scope.launch {
            try {
                val known = tracks.associateBy { it.uri }
                val result = LinkedHashMap<String, Track>()
                var done = 0

                fun add(uri: Uri, name: String?, src: String) {
                    val key = uri.toString()
                    if (key in result) return
                    result[key] = known[key]?.copy(src = src) ?: readTrack(ctx, uri, name, src)
                    done++
                    if (done % 10 == 0) status = "Analyse de la musique… $done morceaux"
                }

                // fichiers ajoutés un par un (déjà connus + nouveaux)
                tracks.filter { it.src.isEmpty() }.forEach { add(Uri.parse(it.uri), null, "") }
                extraFiles.forEach { add(it, null, "") }
                // dossiers
                for (f in folders) {
                    for ((u, n) in listFolder(ctx, Uri.parse(f))) add(u, n, f)
                }

                tracks = result.values.sortedWith(
                    compareBy<Track>({ Directory.fold(it.artist) }, { Directory.fold(it.album) }, { it.no }, { Directory.fold(it.title) }),
                )
                save()
            } catch (e: Exception) {
                // on garde la liste précédente
            } finally {
                status = null
                busy = false
            }
        }
    }

    /** Oublie toute la bibliothèque et rend les accès aux dossiers / fichiers. */
    fun clear() {
        val ctx = appContext ?: return
        scope.launch {
            try {
                ctx.contentResolver.persistedUriPermissions.forEach {
                    try {
                        ctx.contentResolver.releasePersistableUriPermission(it.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    } catch (e: Exception) {
                        // déjà rendu
                    }
                }
                file().delete()
            } catch (e: Exception) {
                // rien
            }
            tracks = emptyList()
            folders = emptyList()
        }
    }

    private fun listFolder(ctx: Context, tree: Uri): List<Pair<Uri, String>> {
        val out = ArrayList<Pair<Uri, String>>()
        val stack = ArrayDeque<String>()
        try {
            stack.add(DocumentsContract.getTreeDocumentId(tree))
        } catch (e: Exception) {
            return out
        }
        while (stack.isNotEmpty() && out.size < 20000) {
            val docId = stack.removeLast()
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
            try {
                ctx.contentResolver.query(
                    children,
                    arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE,
                    ),
                    null, null, null,
                )?.use { c ->
                    while (c.moveToNext()) {
                        val id = c.getString(0) ?: continue
                        val name = c.getString(1) ?: ""
                        val mime = c.getString(2) ?: ""
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            stack.add(id)
                        } else if (name.substringAfterLast('.', "").lowercase() in AUDIO_EXT) {
                            out.add(DocumentsContract.buildDocumentUriUsingTree(tree, id) to name)
                        }
                    }
                }
            } catch (e: Exception) {
                // dossier illisible : on passe au suivant
            }
        }
        return out
    }

    private fun displayName(ctx: Context, uri: Uri): String? = try {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    } catch (e: Exception) {
        null
    }

    private fun readTrack(ctx: Context, uri: Uri, name: String?, src: String): Track {
        var title = ""
        var artist = ""
        var album = ""
        var no = 0
        var dur = 0L
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(ctx, uri)
            title = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE).orEmpty()
            artist = (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?: r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)).orEmpty()
            album = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty()
            no = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
                ?.substringBefore('/')?.trim()?.toIntOrNull() ?: 0
            dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (e: Exception) {
            // fichier sans étiquettes : on utilisera son nom
        } finally {
            try {
                r.release()
            } catch (e: Exception) {
                // rien
            }
        }
        if (title.isBlank()) {
            title = (name ?: displayName(ctx, uri) ?: "Morceau").substringBeforeLast('.')
        }
        return Track(uri.toString(), title.trim(), artist.trim(), album.trim(), no, dur, src)
    }
}

private val TRACK_COLORS = listOf(
    Color(0xFF6C63FF), Color(0xFFEF5DA8), Color(0xFF00A896),
    Color(0xFFF4A261), Color(0xFF4D96FF), Color(0xFFE76F51),
)

private fun fmtTime(ms: Long): String {
    val s = max(0L, ms) / 1000
    return String.format("%d:%02d", s / 60, s % 60)
}

/** Lance la lecture de [list] à partir de l'indice [index] (file limitée à 1000 morceaux autour du choix). */
private fun playFrom(player: Player, list: List<Track>, index: Int, startMs: Long = 0L) {
    val from = max(0, index - 200)
    val sub = list.subList(from, min(list.size, from + 1000))
    player.setMediaItems(sub.map { it.toMediaItem() }, index - from, startMs)
    player.prepare()
    player.play()
}

@Composable
private fun Pill(text: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Text(
        text,
        color = colors.onPrimaryContainer,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(colors.primaryContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    )
}

@Composable
private fun SkipIcon(next: Boolean, tint: Color, dimen: Dp = 26.dp) {
    Canvas(Modifier.size(dimen)) {
        val w = size.width
        val h = size.height
        val tri = Path().apply {
            if (next) {
                moveTo(w * 0.12f, h * 0.15f); lineTo(w * 0.72f, h * 0.5f); lineTo(w * 0.12f, h * 0.85f)
            } else {
                moveTo(w * 0.88f, h * 0.15f); lineTo(w * 0.28f, h * 0.5f); lineTo(w * 0.88f, h * 0.85f)
            }
            close()
        }
        drawPath(tri, tint)
        drawRect(tint, Offset(if (next) w * 0.78f else w * 0.12f, h * 0.15f), Size(w * 0.10f, h * 0.70f))
    }
}

/** Lecteur détaillé : titre, barre de progression, précédent / lecture / suivant, aléatoire, répétition. */
@Composable
private fun NowPlayingCard(player: Player, playing: Boolean, currentUrl: String) {
    val colors = MaterialTheme.colorScheme
    var pos by remember { mutableStateOf(0L) }
    var dur by remember { mutableStateOf(0L) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    var shuffle by remember { mutableStateOf(player.shuffleModeEnabled) }
    var repeat by remember { mutableStateOf(player.repeatMode) }
    var title by remember { mutableStateOf(player.mediaMetadata.title?.toString().orEmpty()) }
    var artist by remember { mutableStateOf(player.mediaMetadata.artist?.toString().orEmpty()) }

    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                shuffle = shuffleModeEnabled
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                repeat = repeatMode
            }

            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                title = mediaMetadata.title?.toString().orEmpty()
                artist = mediaMetadata.artist?.toString().orEmpty()
            }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }

    LaunchedEffect(playing, currentUrl) {
        while (true) {
            pos = player.currentPosition
            dur = player.duration.takeIf { it > 0 } ?: 0L
            if (!playing) break
            delay(500)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(3.dp, RoundedCornerShape(26.dp))
            .clip(RoundedCornerShape(26.dp))
            .background(colors.surfaceVariant)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            title,
            fontWeight = FontWeight.Black,
            fontSize = 20.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        if (artist.isNotBlank()) {
            Text(
                artist,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(8.dp))
        Slider(
            value = dragging ?: min(pos, max(dur, 1L)).toFloat(),
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let {
                    player.seekTo(it.toLong())
                    pos = it.toLong()
                }
                dragging = null
            },
            valueRange = 0f..max(dur, 1L).toFloat(),
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(fmtTime((dragging ?: pos.toFloat()).toLong()), style = MaterialTheme.typography.bodySmall)
            Text(fmtTime(dur), style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "🔀",
                fontSize = 22.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (shuffle) colors.primaryContainer else Color.Transparent)
                    .clickable { player.shuffleModeEnabled = !shuffle }
                    .padding(10.dp),
            )
            Box(
                modifier = Modifier.size(48.dp).clip(CircleShape).clickable { player.seekToPreviousMediaItem() },
                contentAlignment = Alignment.Center,
            ) { SkipIcon(next = false, tint = colors.onSurface) }
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(colors.primary)
                    .clickable { if (player.isPlaying) player.pause() else player.play() },
                contentAlignment = Alignment.Center,
            ) { PlayPauseIcon(playing, colors.onPrimary, 30.dp) }
            Box(
                modifier = Modifier.size(48.dp).clip(CircleShape).clickable { player.seekToNextMediaItem() },
                contentAlignment = Alignment.Center,
            ) { SkipIcon(next = true, tint = colors.onSurface) }
            Text(
                if (repeat == Player.REPEAT_MODE_ONE) "🔂" else "🔁",
                fontSize = 22.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (repeat != Player.REPEAT_MODE_OFF) colors.primaryContainer else Color.Transparent)
                    .clickable {
                        player.repeatMode = when (repeat) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                            else -> Player.REPEAT_MODE_OFF
                        }
                    }
                    .padding(10.dp),
            )
        }
    }
}

@Composable
private fun TrackRow(t: Track, selected: Boolean, playing: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    val tint = TRACK_COLORS[((t.artist + t.album).hashCode() and 0x7fffffff) % TRACK_COLORS.size]
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(2.dp, shape)
            .clip(shape)
            .background(if (selected) colors.primaryContainer else colors.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(tint),
            contentAlignment = Alignment.Center,
        ) {
            if (selected && playing) {
                EqualizerBars(Color.White, Modifier.size(width = 18.dp, height = 16.dp))
            } else {
                Text("♪", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                t.title,
                fontWeight = FontWeight.Bold,
                color = if (selected) colors.primary else colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = listOf(t.artist, t.album).filter { it.isNotBlank() }.joinToString(" · ")
            if (sub.isNotEmpty()) {
                Text(
                    sub,
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (t.durationMs > 0) {
            Spacer(Modifier.width(8.dp))
            Text(fmtTime(t.durationMs), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Onglet « Musique » : bibliothèque locale (dossiers ou fichiers choisis) et lecteur. */
@Composable
fun MusicTab(player: Player?, currentUrl: String?, isPlaying: Boolean, bottomPadding: Dp) {
    val colors = MaterialTheme.colorScheme
    val tracks = MusicLibrary.tracks
    val status = MusicLibrary.status
    var query by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    val q = Directory.fold(query)
    val shown = remember(tracks, q) {
        if (q.isEmpty()) tracks
        else tracks.filter { Directory.fold(it.title + it.artist + it.album).contains(q) }
    }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) MusicLibrary.addFolder(uri)
    }
    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) MusicLibrary.addFiles(uris)
    }

    val musicPlaying = currentUrl != null && currentUrl.startsWith("content:")

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (musicPlaying && player != null && currentUrl != null) {
            item { NowPlayingCard(player, isPlaying, currentUrl) }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!musicPlaying && player != null) {
                    Resume.trackUri()?.let { uri ->
                        val t = tracks.firstOrNull { it.uri == uri }
                        if (t != null) {
                            Pill("▶ Reprendre « ${t.title.take(24)} »") {
                                playFrom(player, tracks, tracks.indexOf(t), Resume.trackPosition())
                            }
                        }
                    }
                }
                Pill("📁 Ajouter un dossier") { pickFolder.launch(null) }
                Pill("🎵 Ajouter des fichiers") { pickFiles.launch(arrayOf("audio/*")) }
                if (tracks.isNotEmpty() && player != null) {
                    Pill("🔀 Tout en aléatoire") {
                        player.shuffleModeEnabled = true
                        playFrom(player, tracks.shuffled(), 0)
                    }
                }
                if (MusicLibrary.folders.isNotEmpty()) Pill("↻ Réanalyser") { MusicLibrary.refresh() }
                if (tracks.isNotEmpty()) Pill("🗑 Vider") { confirmClear = true }
            }
        }

        if (status != null) {
            item {
                Text(status, color = colors.primary, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(4.dp))
            }
        }

        if (tracks.isEmpty() && status == null) {
            item {
                Text(
                    "Écoutez la musique de votre téléphone.\n\n" +
                        "Choisissez un dossier (tous ses sous-dossiers sont lus) ou des fichiers. " +
                        "Formats : MP3, AAC / M4A, FLAC, OGG, Opus, WAV, AMR, MKA, WebM audio. " +
                        "WMA et AIFF ne sont pas lus par Android.\n\n" +
                        "Tout reste sur l'appareil : l'app n'a aucune permission de stockage, elle ne voit que " +
                        "ce que vous lui donnez, et rien n'est envoyé.",
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(8.dp),
                )
            }
        }

        if (tracks.size > 8 || query.isNotEmpty()) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Rechercher un titre, un artiste, un album") },
                    singleLine = true,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (tracks.isNotEmpty()) {
            item {
                Text(
                    "${shown.size} morceau" + if (shown.size > 1) "x" else "",
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }

        items(shown, key = { it.uri }) { t ->
            TrackRow(t, selected = t.uri == currentUrl, playing = isPlaying) {
                val p = player ?: return@TrackRow
                if (t.uri == currentUrl) {
                    if (p.isPlaying) p.pause() else p.play()
                } else {
                    playFrom(p, shown, shown.indexOf(t))
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Vider la bibliothèque ?") },
            text = {
                Text(
                    "La liste est effacée et l'app perd l'accès à vos dossiers et fichiers. " +
                        "Vos fichiers musicaux, eux, ne sont pas touchés.",
                )
            },
            confirmButton = {
                Button(onClick = {
                    player?.let { if (musicPlaying) it.pause() }
                    MusicLibrary.clear()
                    confirmClear = false
                }) { Text("Vider") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Annuler") } },
        )
    }
}
