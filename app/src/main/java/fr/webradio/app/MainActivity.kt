package fr.webradio.app

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import kotlinx.coroutines.delay
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.Icons
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture

class MainActivity : ComponentActivity() {

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private val controllerState = mutableStateOf<MediaController?>(null)

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* rien à faire */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Android 13+ : permission pour afficher la notification de lecture
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        val store = StationStore(applicationContext)
        LogoIndex.init(applicationContext)
        MusicLibrary.init(applicationContext)
        Resume.init(applicationContext)
        AppSettings.directory = store.directoryEnabled()
        AppSettings.allowHttp = store.allowHttp()
        LogoSettings.enabled = store.logosEnabled()
        ThemeSettings.dark = store.darkTheme()

        setContent {
            WebRadioTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    RadioApp(player = controllerState.value, store = store)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        future.addListener(
            { controllerState.value = runCatching { future.get() }.getOrNull() },
            ContextCompat.getMainExecutor(this),
        )
        controllerFuture = future
    }

    override fun onStop() {
        // on retient où en est le morceau en cours, pour le reprendre à la réouverture
        controllerState.value?.let { p ->
            p.currentMediaItem?.let { if (it.mediaId.startsWith("content:")) Resume.saveTrack(it.mediaId, p.currentPosition) }
        }
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controllerState.value = null
        super.onStop()
    }
}

/** Titre en cours envoyé par la radio dans son flux (métadonnées ICY), s'il y en a un. */
private fun songTitle(p: Player): String? {
    val station = p.currentMediaItem?.mediaMetadata?.title?.toString()?.trim()
    if (p.currentMediaItem?.mediaId?.startsWith("content:") == true) {
        return p.mediaMetadata.artist?.toString()?.trim()?.takeIf { it.isNotEmpty() }
    }
    val title = p.mediaMetadata.title?.toString()?.trim()
    return title?.takeIf { it.isNotEmpty() && it != station }
}

@Composable
fun RadioApp(player: Player?, store: StationStore) {
    var stations by remember { mutableStateOf(store.all()) }
    var currentUrl by remember { mutableStateOf<String?>(null) }
    var currentStation by remember { mutableStateOf<Station?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var musicMode by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var nowPlaying by remember { mutableStateOf<String?>(null) } // « Artiste - Titre » envoyé par la radio (ICY)
    var query by remember { mutableStateOf("") }
    var showSleep by remember { mutableStateOf(false) }
    var tick by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(SleepTimer.endsAt) {
        while (SleepTimer.endsAt > 0) {
            tick = System.currentTimeMillis()
            delay(10_000)
        }
    }
    val appContext = LocalContext.current.applicationContext
    fun setSleep(minutes: Int) {
        try {
            appContext.startService(
                Intent(appContext, PlaybackService::class.java)
                    .setAction(PlaybackService.ACTION_SLEEP)
                    .putExtra("minutes", minutes),
            )
        } catch (e: Exception) {
            // service non démarrable : on ignore
        }
    }
    val sleepLabel = SleepTimer.endsAt.takeIf { it > 0 }?.let {
        "⏱ ${maxOf(1L, (it - tick + 59_999) / 60_000)} min"
    }
    var showAdd by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var favorites by remember { mutableStateOf(store.favorites()) }
    val favUrls = remember(favorites) { favorites.mapTo(HashSet()) { it.url } }
    // « Réparer le lien » : (ancienne adresse, nouvelle adresse) en cours d'essai
    var pendingRepair by remember { mutableStateOf<Pair<String, String>?>(null) }
    var repairing by remember { mutableStateOf(false) }
    val triedLinks = remember { mutableMapOf<String, MutableSet<String>>() }
    val scope = rememberCoroutineScope()
    // On ouvre sur « Favoris » s'il y en a, sinon sur « France »
    var tab by remember { mutableStateOf(if (store.favorites().isEmpty()) 1 else 0) }
    // Stations de l'annuaire affichées à la suite de celles de l'onglet (si l'annuaire est activé)
    val dirCache = remember { mutableStateMapOf<String, List<Station>>() }
    val dirOn = AppSettings.directory
    LaunchedEffect(AppSettings.allowHttp) { dirCache.clear() }
    LaunchedEffect(tab) { query = "" }
    LaunchedEffect(tab, AppSettings.directory, AppSettings.allowHttp) {
        val c = TABS[tab].code
        if (dirOn && c.length == 2 && dirCache[c] == null) {
            try {
                val list = withContext(Dispatchers.IO) { Directory.stations(c, AppSettings.allowHttp) }
                dirCache[c] = list
                if (LogoSettings.enabled) LogoIndex.learn(list)
            } catch (e: Exception) {
                // pas de réseau : on garde la liste intégrée
            }
        }
    }

    DisposableEffect(player) {
        if (player == null) {
            onDispose { }
        } else {
            val listener = object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    isPlaying = playing
                    player.currentMediaItem?.let { item ->
                        if (item.mediaId.startsWith("content:")) {
                            if (!playing) Resume.saveTrack(item.mediaId, player.currentPosition)
                        } else if (playing) {
                            Resume.saveRadio(
                                item.mediaMetadata.title?.toString() ?: "Radio",
                                item.mediaId,
                                currentStation?.takeIf { it.url == item.mediaId }?.cc ?: "",
                            )
                        }
                    }
                    if (playing) {
                        error = null
                        // Le lien de remplacement fonctionne : on le garde sur l'appareil
                        pendingRepair?.let { (old, new) ->
                            if (new == currentUrl) {
                                store.saveRepair(old, new)
                                pendingRepair = null
                                stations = store.all()
                                favorites = store.favorites()
                            }
                        }
                    }
                }

                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    currentUrl = mediaItem?.mediaId
                    nowPlaying = songTitle(player)
                    if (mediaItem != null && mediaItem.mediaId.startsWith("content:")) Resume.saveTrack(mediaItem.mediaId, 0L)
                }

                override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                    nowPlaying = songTitle(player)
                }

                override fun onPlayerError(e: PlaybackException) {
                    if (player.currentMediaItem?.mediaId?.startsWith("content:") == true) {
                        error = "Fichier illisible"
                        // morceau suivant s'il y en a un
                        if (player.hasNextMediaItem()) {
                            player.seekToNextMediaItem()
                            player.prepare()
                            player.play()
                        }
                    } else {
                        error = "Flux indisponible"
                    }
                }
            }
            player.addListener(listener)
            isPlaying = player.isPlaying
            currentUrl = player.currentMediaItem?.mediaId
            nowPlaying = songTitle(player)
            onDispose { player.removeListener(listener) }
        }
    }

    // À la réouverture, on affiche la dernière radio écoutée (sans la lancer) ; « lecture » la démarre.
    LaunchedEffect(player) {
        if (player != null && player.currentMediaItem == null && currentUrl == null) {
            Resume.radio()?.let {
                currentStation = it
                currentUrl = it.url
            }
        }
    }

    fun play(station: Station) {
        val p = player ?: return
        error = null
        if (currentUrl == station.url && p.currentMediaItem != null) {
            if (p.isPlaying) p.pause() else {
                if (p.playbackState == Player.STATE_IDLE) p.prepare()
                p.play()
            }
            return
        }
        val item = MediaItem.Builder()
            .setMediaId(station.url)
            .setUri(station.url)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(station.name).build())
            .build()
        p.shuffleModeEnabled = false
        p.repeatMode = Player.REPEAT_MODE_OFF
        p.setMediaItem(item)
        p.prepare()
        p.play()
        currentUrl = station.url
        currentStation = station
    }

    fun toggle() {
        val p = player ?: return
        if (p.currentMediaItem == null) {
            // radio retrouvée à la réouverture, pas encore chargée dans le lecteur
            currentStation?.let { play(it) }
            return
        }
        if (p.isPlaying) {
            p.pause()
        } else {
            error = null
            if (p.playbackState == Player.STATE_IDLE) p.prepare()
            p.play()
        }
    }

    fun toggleFavorite(s: Station) {
        store.toggleFavorite(s)
        favorites = store.favorites()
    }

    // Station affichée dans le lecteur : celle lancée, sinon retrouvée dans la liste,
    // sinon reconstruite depuis le lecteur (ex. retour dans l'app pendant la lecture).
    val current: Station? = currentStation?.takeIf { it.url == currentUrl }
        ?: stations.firstOrNull { it.url == currentUrl }
        ?: currentUrl?.let { Station(player?.currentMediaItem?.mediaMetadata?.title?.toString() ?: "Radio", it) }

    /** Cherche dans l'annuaire un lien à jour pour la station en cours (si l'annuaire est activé). */
    fun repair() {
        val st = current ?: return
        if (repairing) return
        repairing = true
        error = "Recherche sur radio-browser.info…"
        scope.launch {
            val found = try {
                withContext(Dispatchers.IO) { Directory.alternatives(st.name, st.cc, AppSettings.allowHttp) }
            } catch (e: Exception) {
                null
            }
            repairing = false
            if (found == null) {
                error = "Annuaire injoignable, réessayez"
                return@launch
            }
            val done = triedLinks.getOrPut(st.name) { mutableSetOf() }
            done.add(st.url)
            val next = found.firstOrNull { it !in done }
            if (next == null) {
                error = "Aucun autre lien trouvé"
                return@launch
            }
            done.add(next)
            val original = pendingRepair?.takeIf { it.second == st.url }?.first ?: st.url
            pendingRepair = original to next
            play(st.copy(url = next))
        }
    }

    val colors = MaterialTheme.colorScheme
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val listBottom = if (current != null) 16.dp else navBottom + 16.dp

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = colors.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (current != null) {
                MiniPlayer(
                    station = current,
                    playing = isPlaying,
                    error = error,
                    nowPlaying = nowPlaying,
                    favorite = current.url in favUrls,
                    showFavorite = !current.url.startsWith("content:"),
                    onToggleFavorite = { toggleFavorite(current) },
                    onToggle = { toggle() },
                    onRepair = if (current.url.startsWith("content:")) null else ({ repair() }),
                    sleepLabel = sleepLabel,
                    onSleep = { showSleep = true },
                )
            }
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            Column(
                modifier = Modifier.background(
                    Brush.verticalGradient(
                        listOf(colors.primaryContainer.copy(alpha = 0.65f), Color.Transparent),
                    ),
                ),
            ) {
                Header(
                    musicMode = musicMode,
                    onSwitchMode = { musicMode = !musicMode },
                    onAdd = { showAdd = true },
                    onSettings = { showSettings = true },
                )
                if (!musicMode) CountryChips(selected = tab, onSelect = { tab = it })
                Spacer(Modifier.height(10.dp))
            }

            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                if (musicMode) {
                    MusicTab(
                        player = player,
                        currentUrl = currentUrl,
                        isPlaying = isPlaying,
                        bottomPadding = listBottom,
                    )
                } else if (TABS[tab].code == "WORLD") {
                    WorldTab(
                        store = store,
                        currentUrl = currentUrl,
                        isPlaying = isPlaying,
                        bottomPadding = listBottom,
                        favorites = favorites,
                        onToggleFavorite = { toggleFavorite(it) },
                        onPlay = { play(it) },
                        onOpenSettings = { showSettings = true },
                    )
                } else {
                    val isFav = TABS[tab].code == "FAV"
                    val code = TABS[tab].code
                    val isCountry = !isFav && code.length == 2
                    val dirList = dirCache[code]
                    val q = Directory.fold(query)
                    val searching = q.isNotEmpty()
                    val dirAll = dirCache.toMap()
                    // Listes recalculées seulement quand leurs données changent (pas à chaque redessin)
                    val shown = remember(code, isFav, favorites, stations, dirList, dirOn, q, dirAll) {
                        if (searching) {
                            // Recherche : dans toutes les listes connues (favoris, onglets, annuaire déjà chargé)
                            (favorites + stations + dirAll.values.flatten())
                                .distinctBy { it.url }
                                .filter { Directory.fold(it.name).contains(q) }
                                .take(100)
                        } else {
                            val base = if (isFav) favorites else stations.filter { it.cc == code }
                            if (isCountry && dirOn) {
                                val known = base.map { Directory.norm(it.name) }.toSet()
                                base + dirList.orEmpty().filter { Directory.norm(it.name) !in known }.take(100)
                            } else base
                        }
                    }
                    if (shown.isEmpty()) {
                        if (searching) {
                            EmptyState(
                                title = "Aucun résultat",
                                text = "Essayez un autre nom. La recherche porte sur vos favoris, vos onglets et les pays déjà chargés.",
                            )
                        } else if (isFav) {
                            EmptyState(
                                title = "Pas encore de favoris",
                                text = "Touchez le cœur d'une station, ou celui du lecteur en bas, pour la retrouver ici.",
                            )
                        } else {
                            EmptyState(
                                title = "Rien ici pour l'instant",
                                text = "Appuyez sur le bouton + en haut pour ajouter la radio de votre choix (lien https du flux).",
                            )
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = listBottom),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (shown.isNotEmpty() || searching) {
                            item {
                                OutlinedTextField(
                                    value = query,
                                    onValueChange = { query = it },
                                    placeholder = { Text("Rechercher une radio") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(50),
                                    trailingIcon = if (query.isNotEmpty()) {
                                        {
                                            IconButton(onClick = { query = "" }) {
                                                Icon(Icons.Default.Close, contentDescription = "Effacer")
                                            }
                                        }
                                    } else null,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        if (isFav && !searching && shown.size > 1) {
                            item {
                                TextButton(onClick = {
                                    store.sortFavorites()
                                    favorites = store.favorites()
                                }) { Text("Trier de A à Z") }
                            }
                        }
                        itemsIndexed(shown, key = { i, s -> "$i|${s.url}" }) { idx, station ->
                            StationCard(
                                station = station,
                                selected = station.url == currentUrl,
                                playing = isPlaying,
                                subtitle = countryLabel(station.cc),
                                onClick = { play(station) },
                                favorite = station.url in favUrls,
                                onToggleFavorite = { toggleFavorite(station) },
                                onMoveUp = if (isFav && !searching && idx > 0) {
                                    {
                                        store.moveFavorite(station.url, -1)
                                        favorites = store.favorites()
                                    }
                                } else null,
                                onMoveDown = if (isFav && !searching && idx < shown.lastIndex) {
                                    {
                                        store.moveFavorite(station.url, 1)
                                        favorites = store.favorites()
                                    }
                                } else null,
                                onDelete = if (station.custom && !isFav) {
                                    {
                                        store.remove(station.url)
                                        stations = store.all()
                                        favorites = store.favorites()
                                    }
                                } else null,
                            )
                        }
                        if (!searching && isCountry && !dirOn) {
                            item {
                                Text(
                                    "Pour voir beaucoup plus de radios de ce pays, activez l'annuaire mondial dans les Paramètres (⚙️).",
                                    color = colors.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        } else if (!searching && isCountry && dirCache[code] == null) {
                            item {
                                Text(
                                    "Chargement d'autres stations…",
                                    color = colors.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }


    if (showSettings) {
        SettingsScreen(
            store = store,
            onBack = {
                showSettings = false
                stations = store.all() // une restauration a pu changer les listes
                favorites = store.favorites()
            },
        )
    }
    }

    if (showSleep) {
        SleepDialog(
            active = SleepTimer.endsAt > 0,
            onPick = { minutes ->
                setSleep(minutes)
                showSleep = false
            },
            onDismiss = { showSleep = false },
        )
    }

    if (showAdd) {
        AddStationDialog(
            onDismiss = { showAdd = false },
            onAdd = { name, url ->
                store.add(name, url)
                stations = store.all()
                tab = TABS.lastIndex // onglet « Mes stations »
                showAdd = false
            },
        )
    }
}

@Composable
fun AddStationDialog(onDismiss: () -> Unit, onAdd: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("https://") }
    val valid = name.isNotBlank() && url.trim().startsWith("https://") && url.trim().length > 10

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text("Ajouter une station") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nom") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL du flux (https)") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(name, url) }, enabled = valid) { Text("Ajouter") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        },
    )
}

/**
 * Logo de la station :
 * - si `res/drawable-nodpi/logo_<id>.png` existe, il est affiché ;
 * - sinon, si l'option « logos des stations » est activée et que la station en fournit un, il est affiché ;
 * - sinon, illustration BD originale dessinée en code (voir Cartoon.kt).
 */
@Composable
fun StationLogo(station: Station, size: Dp = 44.dp) {
    val context = LocalContext.current
    val resId = remember(station.id) {
        if (station.id.isEmpty()) 0
        else context.resources.getIdentifier("logo_${station.id}", "drawable", context.packageName)
    }
    if (resId != 0) {
        Image(
            painter = painterResource(resId),
            contentDescription = station.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(size).clip(CircleShape),
        )
    } else {
        val remote = if (!LogoSettings.enabled) "" else station.logo.ifEmpty { LogoIndex.lookup(station.name, station.cc) }
        if (remote.isNotEmpty()) {
            RemoteLogo(remote, station.name, size) { CartoonBadge(station, size) }
        } else {
            CartoonBadge(station, size)
        }
    }
}
