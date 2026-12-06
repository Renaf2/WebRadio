package fr.webradio.app

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import kotlin.math.abs
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Surface
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val GITHUB_URL = "https://github.com/Renaf2/WebRadio"

/** Titre de section + carte blanche arrondie qui regroupe les réglages liés. */
@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column {
        Text(
            title.uppercase(),
            color = colors.primary,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(start = 8.dp, bottom = 6.dp),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(2.dp, RoundedCornerShape(20.dp))
                .clip(RoundedCornerShape(20.dp))
                .background(colors.surfaceVariant)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) { content() }
    }
}

@Composable
private fun SettingRow(
    title: String,
    explanation: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.Top) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(2.dp))
            Text(
                explanation,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** Écran Paramètres : apparence, sources et confidentialité, logos, à propos. */
@Composable
fun SettingsScreen(store: StationStore, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var logoProgress by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) } // relit le réveil affiché après une restauration
    val version = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = colors.onBackground)
            }
            Text(
                "Paramètres",
                color = colors.onBackground,
                fontSize = 24.sp,
                fontWeight = FontWeight.Black,
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                "Par défaut, l'app ne contacte que les radios que vous écoutez. " +
                    "Chaque option ci-dessous est désactivée au départ et dit ce qui est envoyé, et à qui.",
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 8.dp),
            )

            Section("Apparence") {
                SettingRow(
                    title = "Thème sombre",
                    explanation = "Remplace le thème clair par une « nuit violette », plus reposante le soir.",
                    checked = ThemeSettings.dark,
                    onChange = { store.setDarkTheme(it) },
                )
            }

            Section("Sources et confidentialité") {
                SettingRow(
                    title = "Annuaire mondial",
                    explanation = "Active l'onglet 🌍 Monde et ajoute plus de radios dans les onglets des pays. " +
                        "Utilise l'annuaire ouvert radio-browser.info, sans compte ni pub. Ce service voit " +
                        "votre adresse IP et le pays demandé, rien d'autre. Le bouton « Réparer » du lecteur " +
                        "marche sans cette option : il n'interroge l'annuaire que lorsque vous le touchez " +
                        "(nom et pays de la station seulement).",
                    checked = AppSettings.directory,
                    onChange = { store.setDirectoryEnabled(it) },
                )
                SettingRow(
                    title = "Inclure les flux http",
                    explanation = "Plus de radios, surtout des petites ou anciennes, mais leur flux n'est pas " +
                        "chiffré : il peut être vu sur le réseau (Wi-Fi public, par exemple). Aucune donnée " +
                        "personnelle n'est concernée, l'app ne fait que recevoir de l'audio. " +
                        "S'applique à l'annuaire et au bouton « Réparer ».",
                    checked = AppSettings.allowHttp,
                    onChange = { store.setAllowHttp(it) },
                )
            }

            Section("Logos des stations") {
                SettingRow(
                    title = "Afficher les logos",
                    explanation = "Affiche le logo publié par chaque radio. Il est téléchargé une seule fois " +
                        "depuis le site de la radio (jamais un service tiers), puis gardé sur l'appareil. " +
                        "Désactivé : une pastille dessinée par l'app. Les logos restent la propriété de leurs radios.",
                    checked = LogoSettings.enabled,
                    onChange = { store.setLogosEnabled(it) },
                )
                if (LogoSettings.enabled) {
                    Column {
                        if (AppSettings.directory) {
                            TextButton(
                                enabled = logoProgress == null,
                                onClick = {
                                    scope.launch {
                                        val codes = TABS.map { it.code }.filter { it.length == 2 }
                                        codes.forEachIndexed { i, code ->
                                            logoProgress = "Logos : ${i + 1}/${codes.size}…"
                                            try {
                                                val list = withContext(Dispatchers.IO) {
                                                    Directory.stations(code, AppSettings.allowHttp)
                                                }
                                                LogoIndex.learn(list)
                                            } catch (e: Exception) {
                                                // pays ignoré, on continue
                                            }
                                        }
                                        logoProgress = null
                                    }
                                },
                            ) { Text(logoProgress ?: "Récupérer les logos de mes onglets") }
                        }
                        TextButton(onClick = {
                            LogoLoader.clear(context.applicationContext)
                            LogoIndex.clear()
                        }) { Text("Vider le cache des logos") }
                    }
                }
            }

            androidx.compose.runtime.key(reload) { AlarmSection(store) }

            BackupSection(store, onRestored = { reload++ })

            Section("À propos") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Image(
                        painter = painterResource(R.drawable.about_image),
                        contentDescription = "Image de l'auteur",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(160.dp).clip(RoundedCornerShape(24.dp)),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("WebRadio", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                    if (version.isNotBlank()) {
                        Text("Version $version", style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Radios du monde en streaming.\nSans publicité, sans traceur, sans envoi de données.",
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = { uriHandler.openUri(GITHUB_URL) }) {
                        Text("github.com/Renaf2/WebRadio", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** Lit un flux en refusant les fichiers de plus de 2 Mo (une sauvegarde WebRadio est toute petite). */
private fun readCapped(input: java.io.InputStream): String {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(8192)
    var total = 0
    while (true) {
        val n = input.read(buf)
        if (n < 0) break
        total += n
        if (total > 2_000_000) throw java.io.IOException("fichier trop gros")
        out.write(buf, 0, n)
    }
    return out.toString("UTF-8")
}

/** Sauvegarde / restauration : un fichier .json que l'utilisateur place où il veut (aucun envoi, aucun cloud). */
@Composable
private fun BackupSection(store: StationStore, onRestored: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val app = LocalContext.current.applicationContext
    var message by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<String?>(null) }

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            message = try {
                app.contentResolver.openOutputStream(uri)?.use {
                    it.write(store.exportJson(AlarmStore(app)).toByteArray(Charsets.UTF_8))
                }
                "Sauvegarde enregistrée."
            } catch (e: Exception) {
                "Échec de l'enregistrement."
            }
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val text = app.contentResolver.openInputStream(uri)?.use { readCapped(it) }
                if (text == null) message = "Fichier illisible." else pending = text
            } catch (e: Exception) {
                message = "Fichier illisible."
            }
        }
    }

    Section("Sauvegarde") {
        Text(
            "Enregistrez vos favoris, vos stations ajoutées, vos réglages et votre réveil dans un fichier, " +
                "pour les retrouver sur un autre téléphone ou après une réinstallation. " +
                "Le fichier reste là où vous le placez : l'app n'envoie rien nulle part.",
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { export.launch("webradio-sauvegarde.json") }) { Text("Enregistrer") }
            FilledTonalButton(onClick = { restore.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) {
                Text("Restaurer")
            }
        }
        message?.let { Text(it, color = colors.primary, fontWeight = FontWeight.SemiBold) }
    }

    pending?.let { text ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Restaurer la sauvegarde ?", fontWeight = FontWeight.Black) },
            text = { Text("Vos favoris, stations ajoutées, réglages et réveil actuels seront remplacés par ceux du fichier.") },
            confirmButton = {
                Button(onClick = {
                    val ok = store.importJson(text, AlarmStore(app))
                    AlarmScheduler.schedule(app)
                    message = if (ok) "Sauvegarde restaurée." else "Ce fichier n'est pas une sauvegarde WebRadio."
                    if (ok) onRestored()
                    pending = null
                }) { Text("Restaurer") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Annuler") } },
        )
    }
}

private val DAY_LABELS = listOf("L", "M", "M", "J", "V", "S", "D")

/** Réveil radio : heure, jours, station. Tout est enregistré sur l'appareil. */
@Composable
private fun AlarmSection(store: StationStore) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val app = context.applicationContext
    val alarm = remember { AlarmStore(app) }
    var enabled by remember { mutableStateOf(alarm.enabled) }
    var hour by remember { mutableStateOf(alarm.hour) }
    var minute by remember { mutableStateOf(alarm.minute) }
    var days by remember { mutableStateOf(alarm.days) }
    var stationName by remember { mutableStateOf(alarm.stationName) }
    var stationUrl by remember { mutableStateOf(alarm.stationUrl) }
    var gentle by remember { mutableStateOf(alarm.gentle) }
    var picking by remember { mutableStateOf(false) }
    var pickingTime by remember { mutableStateOf(false) }
    var enableAfterPick by remember { mutableStateOf(false) }

    fun apply() {
        alarm.enabled = enabled
        alarm.hour = hour
        alarm.minute = minute
        alarm.days = days
        alarm.stationName = stationName
        alarm.stationUrl = stationUrl
        AlarmScheduler.schedule(app)
    }

    val next = if (enabled) AlarmScheduler.nextTrigger(alarm) else -1L

    Section("Réveil radio") {
        SettingRow(
            title = "Se réveiller en musique",
            explanation = "À l'heure choisie, l'app lance la radio de votre choix, même écran éteint ou app fermée. " +
                "Tout reste sur l'appareil, rien n'est envoyé : seul le flux de la radio est ouvert. " +
                "Si le flux ne répond pas, la sonnerie d'alarme du téléphone prend le relais. " +
                "Une notification propose « Répéter 10 min » et « Arrêter ».",
            checked = enabled,
            onChange = { on ->
                if (on && stationUrl.isBlank()) {
                    enableAfterPick = true
                    picking = true
                } else {
                    enabled = on
                    apply()
                }
            },
        )

        // Heure
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Heure", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
            TextButton(onClick = { pickingTime = true }) {
                Text(String.format("%02d:%02d", hour, minute), fontSize = 22.sp, fontWeight = FontWeight.Black)
            }
        }

        // Jours
        Column {
            Text("Répéter", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                DAY_LABELS.forEachIndexed { i, label ->
                    val on = (days shr i) and 1 == 1
                    Text(
                        label,
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (on) colors.primary else colors.primaryContainer)
                            .clickable {
                                days = days xor (1 shl i)
                                apply()
                            }
                            .padding(vertical = 10.dp),
                        textAlign = TextAlign.Center,
                        fontWeight = FontWeight.Bold,
                        color = if (on) colors.onPrimary else colors.onPrimaryContainer,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                if (days == 0) "Aucun jour choisi : une seule fois, à la prochaine occurrence de l'heure."
                else "Se répète les jours sélectionnés.",
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        // Station
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Radio", fontWeight = FontWeight.Bold)
                Text(
                    stationName.ifBlank { "Aucune radio choisie" },
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            TextButton(onClick = { picking = true }) { Text("Choisir") }
        }

        SettingRow(
            title = "Réveil en douceur",
            explanation = "Le volume monte progressivement pendant 30 secondes. Si le volume des médias est très bas, " +
                "il est relevé pour que vous entendiez bien le réveil (il n'est jamais baissé).",
            checked = gentle,
            onChange = { gentle = it; alarm.gentle = it },
        )

        if (next > 0) {
            Text(
                "Prochain réveil : " +
                    java.text.SimpleDateFormat("EEEE d MMMM 'à' HH:mm", java.util.Locale.FRENCH).format(java.util.Date(next)),
                color = colors.primary,
                fontWeight = FontWeight.Bold,
            )
        }

        if (stationUrl.isNotBlank()) {
            TextButton(onClick = { AlarmScheduler.startPlayback(app, stationName, stationUrl) }) {
                Text("Écouter la radio choisie maintenant")
            }
        }

        Text(
            "Le volume est celui des médias du téléphone. Sur certains téléphones (Xiaomi, Huawei, Samsung…), " +
                "autorisez l'app à démarrer automatiquement et retirez-la de l'économie de batterie, " +
                "sinon Android peut bloquer le réveil.",
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }

    if (pickingTime) {
        TimeDialog(
            hour = hour,
            minute = minute,
            onConfirm = { h, m ->
                hour = h
                minute = m
                pickingTime = false
                apply()
            },
            onDismiss = { pickingTime = false },
        )
    }

    if (picking) {
        val favs = store.favorites()
        val list = (favs + store.all()).distinctBy { it.url }
        AlertDialog(
            onDismissRequest = { picking = false; enableAfterPick = false },
            confirmButton = {
                TextButton(onClick = { picking = false; enableAfterPick = false }) { Text("Annuler") }
            },
            title = { Text("Radio du réveil", fontWeight = FontWeight.Black) },
            text = {
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    items(list, key = { it.url }) { st ->
                        val fav = favs.any { it.url == st.url }
                        Text(
                            (if (fav) "♥ " else "") + st.name,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    stationName = st.name
                                    stationUrl = st.url
                                    if (enableAfterPick) enabled = true
                                    enableAfterPick = false
                                    picking = false
                                    apply()
                                }
                                .padding(vertical = 12.dp),
                        )
                    }
                }
            },
        )
    }
}

private val WHEEL_ITEM = 56.dp

/** Une roue verticale à défilement infini (heures ou minutes) : la valeur du centre est la valeur choisie. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Wheel(count: Int, initial: Int, label: String, onValue: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val itemPx = with(LocalDensity.current) { WHEEL_ITEM.toPx() }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = count * 100 + initial)
    val fling = rememberSnapFlingBehavior(lazyListState = state)
    val selected by remember {
        derivedStateOf { state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > itemPx / 2) 1 else 0 }
    }
    val scope = rememberCoroutineScope()
    LaunchedEffect(state) { snapshotFlow { selected }.collect { onValue(it % count) } }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontWeight = FontWeight.Bold, color = colors.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        LazyColumn(
            state = state,
            flingBehavior = fling,
            contentPadding = PaddingValues(vertical = WHEEL_ITEM * 2),
            modifier = Modifier.height(WHEEL_ITEM * 5).width(96.dp),
        ) {
            items(count * 200) { i ->
                val d = abs(i - selected)
                Box(
                    modifier = Modifier
                        .height(WHEEL_ITEM)
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { scope.launch { state.animateScrollToItem(i) } },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        String.format("%02d", i % count),
                        fontSize = when (d) { 0 -> 44.sp; 1 -> 36.sp; else -> 32.sp },
                        color = colors.onSurface.copy(
                            alpha = when (d) { 0 -> 1f; 1 -> 0.35f; 2 -> 0.15f; else -> 0f },
                        ),
                    )
                }
            }
        }
    }
}

private fun untilText(h: Int, m: Int): String {
    val now = java.util.Calendar.getInstance()
    var diff = (h * 60 + m) - (now.get(java.util.Calendar.HOUR_OF_DAY) * 60 + now.get(java.util.Calendar.MINUTE))
    if (diff <= 0) diff += 24 * 60
    val hh = diff / 60
    val mm = diff % 60
    return "Sonne dans " + (if (hh > 0) "$hh h " else "") + "$mm min"
}

/** Choix de l'heure : deux roues (heures, minutes) à faire défiler, en 24 h. */
@Composable
private fun TimeDialog(hour: Int, minute: Int, onConfirm: (Int, Int) -> Unit, onDismiss: () -> Unit) {
    var h by remember { mutableStateOf(hour) }
    var m by remember { mutableStateOf(minute) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Heure du réveil", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    untilText(h, m),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                    Wheel(count = 24, initial = hour, label = "H") { h = it }
                    Wheel(count = 60, initial = minute, label = "M") { m = it }
                }
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("Annuler") }
                    Button(onClick = { onConfirm(h, m) }, modifier = Modifier.weight(1f)) { Text("Terminé") }
                }
            }
        }
    }
}
