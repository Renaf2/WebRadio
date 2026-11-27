package fr.webradio.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Onglet « Monde » : tous les pays de l'annuaire ouvert radio-browser.info.
 * Désactivé tant que l'utilisateur ne l'a pas activé (aucune requête réseau avant cela).
 */
@Composable
fun WorldTab(
    store: StationStore,
    currentUrl: String?,
    isPlaying: Boolean,
    bottomPadding: androidx.compose.ui.unit.Dp,
    favorites: List<Station>,
    onToggleFavorite: (Station) -> Unit,
    onPlay: (Station) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val enabled = AppSettings.directory
    val allowHttp = AppSettings.allowHttp
    var countries by remember { mutableStateOf<List<DirCountry>?>(null) }
    var selected by remember { mutableStateOf<DirCountry?>(null) }
    var stations by remember { mutableStateOf<List<Station>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current.applicationContext

    fun loadCountries() {
        loading = true
        error = null
        scope.launch {
            try {
                countries = withContext(Dispatchers.IO) { Directory.countries() }
            } catch (e: Exception) {
                error = "Annuaire injoignable. Vérifiez votre connexion."
            }
            loading = false
        }
    }

    fun loadStations(c: DirCountry) {
        selected = c
        stations = null
        loading = true
        error = null
        scope.launch {
            try {
                stations = withContext(Dispatchers.IO) { Directory.stations(c.code, allowHttp) }
                if (LogoSettings.enabled) stations?.let { LogoIndex.learn(it) }
            } catch (e: Exception) {
                error = "Impossible de charger les stations de ce pays."
            }
            loading = false
        }
    }

    LaunchedEffect(enabled) {
        if (enabled && countries == null) loadCountries()
    }

    if (!enabled) {
        // ----- Écran d'activation -----
        Column(
            modifier = Modifier.fillMaxSize().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        ) {
            CartoonBadge(Station("Monde", "", ""), 104.dp)
            Text(
                "Les radios du monde entier",
                color = colors.onBackground,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                "Cette section utilise l'annuaire ouvert et gratuit radio-browser.info. " +
                    "Il est désactivé : l'app ne contacte que les radios que vous écoutez. " +
                    "Vous pouvez l'activer dans les Paramètres, où tout est expliqué.",
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onOpenSettings,
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Ouvrir les paramètres") }
        }
    } else if (selected == null) {
        // ----- Liste des pays -----
        val list = countries.orEmpty().filter { it.name.contains(query.trim(), ignoreCase = true) }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Rechercher un pays") },
                    singleLine = true,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (loading) {
                item { Text("Chargement…", color = colors.onSurfaceVariant, modifier = Modifier.padding(8.dp)) }
            }
            error?.let { message ->
                item {
                    Column {
                        Text(message, color = colors.error)
                        TextButton(onClick = { loadCountries() }) { Text("Réessayer") }
                    }
                }
            }
            items(list, key = { it.code }) { c ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(2.dp, RoundedCornerShape(20.dp))
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.surfaceVariant)
                        .clickable { loadStations(c) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(flagEmoji(c.code), fontSize = 28.sp)
                    Spacer(Modifier.width(14.dp))
                    Text(
                        c.name,
                        modifier = Modifier.weight(1f),
                        color = colors.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                    )
                    Text(
                        "${c.count}",
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(colors.primaryContainer)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        color = colors.onPrimaryContainer,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    } else {
        // ----- Stations d'un pays -----
        val country = selected!!
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.padding(start = 8.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = {
                    selected = null
                    stations = null
                    error = null
                }) { Text("← Pays") }
                Text(
                    "${flagEmoji(country.code)}  ${country.name}",
                    color = colors.onBackground,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                )
            }
            if (loading) {
                Text("Chargement…", color = colors.onSurfaceVariant, modifier = Modifier.padding(16.dp))
            }
            error?.let { message ->
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(message, color = colors.error)
                    TextButton(onClick = { loadStations(country) }) { Text("Réessayer") }
                }
            }
            if (!loading && error == null && stations?.isEmpty() == true) {
                Text(
                    "Aucune station compatible pour ce pays. Essayez d'inclure les flux http dans la liste des pays.",
                    modifier = Modifier.padding(16.dp),
                    color = colors.onSurfaceVariant,
                )
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomPadding),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(stations.orEmpty(), key = { i, s -> "$i|${s.url}" }) { _, st ->
                    StationCard(
                        station = st,
                        selected = st.url == currentUrl,
                        playing = isPlaying,
                        subtitle = null,
                        onClick = { onPlay(st) },
                        favorite = favorites.any { it.url == st.url },
                        onToggleFavorite = { onToggleFavorite(st) },
                    )
                }
            }
        }
    }
}
