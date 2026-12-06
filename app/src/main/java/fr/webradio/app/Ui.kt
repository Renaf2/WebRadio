package fr.webradio.app

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/** « 🇫🇷 France » à partir d'un code pays ; null si pas de pays. */
internal fun countryLabel(cc: String): String? {
    if (cc.length != 2) return null
    val name = Locale("", cc).getDisplayCountry(Locale.FRENCH)
    return "${flagEmoji(cc)} ${if (name.isBlank()) cc else name}"
}

/** En-tête : titre, slogan, bouton « ajouter une station » et accès aux paramètres. */
@Composable
fun Header(musicMode: Boolean, onSwitchMode: () -> Unit, onAdd: () -> Unit, onSettings: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 20.dp, end = 10.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .pointerInput(Unit) {
                    var dx = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { dx = 0f },
                        onDragEnd = { if (kotlin.math.abs(dx) > 60f) onSwitchMode() },
                    ) { _, d -> dx += d }
                },
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    if (musicMode) "Musique" else "WebRadio",
                    color = colors.onBackground,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    if (musicMode) "WebRadio" else "Musique",
                    color = colors.primary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier
                        .padding(bottom = 5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(colors.primaryContainer)
                        .clickable(onClick = onSwitchMode)
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                )
            }
            Text(
                if (musicMode) "Votre musique · sur l'appareil · sans traceur" else "Radios du monde · sans pub · sans traceur",
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (!musicMode) Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(colors.primary)
                .clickable(onClick = onAdd),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Add, contentDescription = "Ajouter une station", tint = colors.onPrimary)
        }
        Spacer(Modifier.width(4.dp))
        IconButton(onClick = onSettings) {
            Icon(Icons.Default.Settings, contentDescription = "Paramètres", tint = colors.onBackground)
        }
    }
}

/** Pays sous forme de « pastilles » à faire défiler. */
@Composable
fun CountryChips(selected: Int, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(TABS) { i, t ->
            val sel = i == selected
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (sel) colors.primary else colors.primaryContainer)
                    .clickable { onSelect(i) }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (t.flag.isNotEmpty()) {
                    Text(t.flag, fontSize = 16.sp)
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    t.label,
                    color = if (sel) colors.onPrimary else colors.onPrimaryContainer,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 14.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Carte d'une station : logo, nom, pays, état de lecture animé. */
@Composable
fun StationCard(
    station: Station,
    selected: Boolean,
    playing: Boolean,
    subtitle: String?,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null,
    favorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val accent = accentOf(station)
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(2.dp, shape)
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.16f) else colors.surfaceVariant)
            .then(if (selected) Modifier.border(2.dp, accent, shape) else Modifier)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StationLogo(station, 54.dp)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                station.name,
                color = colors.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (selected) {
                Text(
                    if (playing) "En lecture" else "En pause",
                    color = accent,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )
            } else if (subtitle != null) {
                Text(
                    subtitle,
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                )
            }
        }
        if (selected && playing) {
            EqualizerBars(accent)
            Spacer(Modifier.width(6.dp))
        }
        if (onMoveUp != null || onMoveDown != null) {
            Column {
                IconButton(onClick = { onMoveUp?.invoke() }, enabled = onMoveUp != null, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Monter", tint = colors.onSurfaceVariant)
                }
                IconButton(onClick = { onMoveDown?.invoke() }, enabled = onMoveDown != null, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Descendre", tint = colors.onSurfaceVariant)
                }
            }
        }
        if (onToggleFavorite != null) {
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = if (favorite) "Retirer des favoris" else "Ajouter aux favoris",
                    tint = if (favorite) colors.primary else colors.onSurfaceVariant,
                )
            }
        }
        if (onDelete != null) {
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Supprimer", tint = colors.onSurfaceVariant)
            }
        }
    }
}

/** Trois barres qui dansent pendant la lecture. */
@Composable
fun EqualizerBars(color: Color, modifier: Modifier = Modifier.size(width = 24.dp, height = 20.dp)) {
    val transition = rememberInfiniteTransition(label = "equalizer")
    val a by transition.animateFloat(
        initialValue = 0.25f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "a",
    )
    val b by transition.animateFloat(
        initialValue = 0.25f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(580, easing = LinearEasing), RepeatMode.Reverse),
        label = "b",
    )
    val c by transition.animateFloat(
        initialValue = 0.25f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(340, easing = LinearEasing), RepeatMode.Reverse),
        label = "c",
    )
    Canvas(modifier) {
        val bar = this.size.width / 5f
        val values = floatArrayOf(a, b, c)
        for (i in values.indices) {
            val hh = this.size.height * values[i]
            drawRoundRect(
                color = color,
                topLeft = Offset(i * 2f * bar, this.size.height - hh),
                size = Size(bar, hh),
                cornerRadius = CornerRadius(bar / 2f),
            )
        }
    }
}

/** Icône lecture / pause dessinée en code. */
@Composable
fun PlayPauseIcon(playing: Boolean, tint: Color, size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        if (playing) {
            val bw = w * 0.22f
            drawRoundRect(tint, Offset(w * 0.20f, h * 0.16f), Size(bw, h * 0.68f), CornerRadius(bw / 2f))
            drawRoundRect(tint, Offset(w * 0.58f, h * 0.16f), Size(bw, h * 0.68f), CornerRadius(bw / 2f))
        } else {
            val p = Path().apply {
                moveTo(w * 0.28f, h * 0.16f)
                lineTo(w * 0.28f, h * 0.84f)
                lineTo(w * 0.84f, h * 0.50f)
                close()
            }
            drawPath(p, tint)
            drawPath(p, tint, style = Stroke(width = w * 0.08f, join = StrokeJoin.Round))
        }
    }
}

/** Lecteur flottant en bas : dégradé à la couleur de la station, gros bouton lecture/pause. */
@Composable
fun MiniPlayer(
    station: Station,
    playing: Boolean,
    error: String?,
    nowPlaying: String? = null,
    favorite: Boolean,
    onToggleFavorite: () -> Unit,
    onToggle: () -> Unit,
    onRepair: (() -> Unit)? = null,
    sleepLabel: String? = null,
    onSleep: (() -> Unit)? = null,
    showFavorite: Boolean = true,
) {
    val accent = accentOf(station)
    val shape = RoundedCornerShape(30.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(12.dp, shape)
                .clip(shape)
                .background(
                    Brush.horizontalGradient(
                        listOf(lerp(accent, Color.Black, 0.40f), lerp(accent, Color.Black, 0.72f)),
                    ),
                )
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StationLogo(station, 54.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    station.name,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (playing && error == null) {
                        EqualizerBars(Color.White, Modifier.size(width = 14.dp, height = 12.dp))
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        error ?: (if (playing) nowPlaying else null) ?: if (playing) "En lecture" else "En pause",
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (onSleep != null) {
                Text(
                    sleepLabel ?: "⏱",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.22f))
                        .clickable(onClick = onSleep)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                )
                Spacer(Modifier.width(4.dp))
            }
            if (error != null && onRepair != null) {
                Text(
                    "Réparer",
                    color = lerp(accent, Color.Black, 0.55f),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White)
                        .clickable(onClick = onRepair)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
            if (showFavorite) IconButton(onClick = onToggleFavorite) {
                Icon(
                    if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = if (favorite) "Retirer des favoris" else "Ajouter aux favoris",
                    tint = Color.White,
                )
            }
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center,
            ) {
                PlayPauseIcon(playing, lerp(accent, Color.Black, 0.55f), 28.dp)
            }
        }
    }
}

/** Message quand une liste est vide, avec un badge illustré. */
@Composable
fun EmptyState(title: String, text: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CartoonBadge(Station("Talk", "", ""), 96.dp)
        Text(
            title,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            textAlign = TextAlign.Center,
        )
        Text(
            text,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** Minuteur de sommeil : durée au choix, ou annulation du minuteur en cours. */
@Composable
fun SleepDialog(active: Boolean, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Fermer") } },
        title = { Text("Minuteur de sommeil", fontWeight = FontWeight.Black) },
        text = {
            Column {
                Text(
                    "La radio s'arrêtera toute seule après la durée choisie.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                listOf(15, 30, 45, 60, 90).forEach { m ->
                    Text(
                        "$m minutes",
                        modifier = Modifier.fillMaxWidth().clickable { onPick(m) }.padding(vertical = 12.dp),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (active) {
                    Text(
                        "Annuler le minuteur",
                        modifier = Modifier.fillMaxWidth().clickable { onPick(0) }.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        },
    )
}
