package fr.webradio.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp

/** Pictogrammes originaux (style plat) dessinés en code, choisis selon le genre de la station. */
enum class Glyph {
    MIC, NOTE, VINYL, BOLT, WAVE, GLOBE, HEADPHONES, STAR, HEART, ANTENNA,
    SAX, GUITAR, VIOLIN, TURNTABLE, CASSETTE, BOOMBOX, NEWSPAPER, SUN, MOON, PIANO, RADIO,
}

/**
 * Couleur principale de chaque station (valeurs approximatives, à ajuster librement).
 * Les stations absentes de la liste reçoivent une couleur vive dérivée de leur nom.
 */
private fun brandColor(station: Station): Color? = when {
    station.id == "france_inter" -> Color(0xFFE2001A)
    station.id == "franceinfo" -> Color(0xFFD50000)
    station.id == "france_culture" -> Color(0xFF7B1FA2)
    station.id == "france_musique" || station.id.startsWith("fm_") -> Color(0xFFD81B60)
    station.id.startsWith("fip") -> Color(0xFFE91E8C)
    station.id == "rtl" || station.id == "rtl2" -> Color(0xFFE30613)
    station.id == "nrj" -> Color(0xFFD50000)
    station.id == "cherie_fm" -> Color(0xFFEC407A)
    station.id == "europe1" || station.id == "rmc" -> Color(0xFF1565C0)
    station.id == "skyrock" -> Color(0xFF455A64)
    station.id.startsWith("bbc_") -> Color(0xFFC62828)
    station.id.startsWith("soma_") -> Color(0xFF2E7D32)
    station.id == "radio_paradise" -> Color(0xFF00897B)
    station.id == "kexp" -> Color(0xFFF9A825)
    station.id.startsWith("dlf") -> Color(0xFF1976D2)
    station.id.startsWith("rts_") || station.id.startsWith("swiss_") -> Color(0xFFD32F2F)
    station.id.startsWith("abc_") -> Color(0xFF00838F)
    else -> null
}

internal fun stationColor(station: Station): Color {
    val h = station.name.hashCode() and 0x7fffffff
    return brandColor(station) ?: Color.hsv((h % 360).toFloat(), 0.70f, 0.85f)
}

/** Couleur d'accent lisible sur fond sombre comme clair. */
internal fun accentOf(station: Station): Color {
    val c = stationColor(station)
    return if (c.luminance() < 0.12f) lerp(c, Color.White, 0.45f) else c
}

private val GLYPH_RULES: List<Pair<Regex, Glyph>> = listOf(
    Regex("world|monde|international|global|mundo") to Glyph.GLOBE,
    Regex("jazz|swing|bebop") to Glyph.SAX,
    Regex("classique|classical|symph|opera|orchestr|swiss classic|abc classic|bbc radio 3|rai radio 3") to Glyph.VIOLIN,
    Regex("piano") to Glyph.PIANO,
    Regex("nostalgie|oldies|retro|vintage|ann[ée]es|npo radio 5|\\b(60|70|80|90)s?\\b") to Glyph.CASSETTE,
    Regex("hip|rap|urban|mouv|skyrock|rnb|r&b|couleur 3") to Glyph.BOOMBOX,
    Regex("rock|indie|alternative|blues|country|folk|triple j|double j|fm4|kexp|ouï|oui fm|classic 21") to Glyph.GUITAR,
    Regex("metal|punk|grunge|hard") to Glyph.BOLT,
    Regex("[eé]lectro|dance|techno|house|club|edm|trance|\\bdj\\b|\\bnova\\b|\\bfun\\b") to Glyph.TURNTABLE,
    Regex("ambient|drone|deep space|lush|chill|lounge|night|nuit|relax|sleep") to Glyph.MOON,
    Regex("reggae|latin|salsa|tropic|summer|soleil|\\bska\\b") to Glyph.SUN,
    Regex("groove|soul|vinyl|6 music|disque|^fip fip$") to Glyph.VINYL,
    Regex("chérie|cherie|love|romant|amour") to Glyph.HEART,
    Regex("hits|pop|top|chart|nrj|rire|virgin|bbc radio 1|radio 2") to Glyph.STAR,
    Regex("info|news|actu|business|journal") to Glyph.NEWSPAPER,
    Regex("musique|concert") to Glyph.NOTE,
    Regex("culture|talk|parole|national|inter|europe 1|rmc|rtl|funk|sveriges|première|premiere|vivacit|radio 4|radio 1|ö1") to Glyph.MIC,
    Regex("paradise|wfmu|moe|meuh") to Glyph.HEADPHONES,
)

private val DEFAULT_GLYPHS = listOf(
    Glyph.RADIO, Glyph.HEADPHONES, Glyph.NOTE, Glyph.ANTENNA, Glyph.VINYL, Glyph.WAVE, Glyph.STAR,
)

internal fun glyphFor(station: Station): Glyph {
    val key = (station.name + " " + station.id).lowercase()
    GLYPH_RULES.firstOrNull { it.first.containsMatchIn(key) }?.let { return it.second }
    val h = station.name.hashCode() and 0x7fffffff
    return DEFAULT_GLYPHS[h % DEFAULT_GLYPHS.size]
}

/**
 * Tuile « app » moderne dessinée entièrement en code (aucune image, aucun réseau) :
 * carré arrondi à la couleur de la station (léger dégradé et ombre douce) et
 * pictogramme plat net, avec une touche d'accent. Sur une tuile claire, le pictogramme passe en bleu nuit.
 */
@Composable
fun CartoonBadge(station: Station, size: Dp) {
    val base = stationColor(station)
    val glyph = remember(station.id, station.name) { glyphFor(station) }
    val light = base.luminance() > 0.45f
    val fg = if (light) Color(0xFF1E1B4B) else Color.White
    val acc = if (light) Color.White else Color(0xFFFFD54F)
    val cut = lerp(base, Color.Black, 0.10f)
    val shape = RoundedCornerShape(size * 0.26f)

    Box(
        modifier = Modifier
            .size(size)
            .shadow(size * 0.05f, shape)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(lerp(base, Color.White, 0.14f), lerp(base, Color.Black, 0.10f)),
                ),
            )
            .drawBehind {
                val w = this.size.minDimension
                val gb = w * 0.64f
                val off = (w - gb) / 2f
                translate(off, off) { drawGlyph(glyph, gb, fg, acc, cut) }
            },
    ) {}
}

private fun DrawScope.drawGlyph(g: Glyph, b: Float, fg: Color, acc: Color, cut: Color) {
    fun pt(x: Float, y: Float) = Offset(x * b, y * b)

    fun fillP(p: Path, c: Color) {
        drawPath(p, c)
    }

    fun strokeP(p: Path, w: Float, c: Color) {
        drawPath(p, c, style = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }

    fun disc(x: Float, y: Float, r: Float, c: Color) {
        drawCircle(c, radius = r * b, center = pt(x, y))
    }

    fun ring(x: Float, y: Float, r: Float, w: Float, c: Color) {
        drawCircle(c, radius = r * b, center = pt(x, y), style = Stroke(width = w * b))
    }

    when (g) {
        Glyph.MIC -> {
            fillP(Path().apply {
                addRoundRect(RoundRect(Rect(0.350f * b, 0.040f * b, 0.650f * b, 0.540f * b), CornerRadius(0.150f * b)))
            }, fg)
            strokeP(Path().apply {
                moveTo(0.370f * b, 0.170f * b)
                lineTo(0.630f * b, 0.170f * b)
            }, 0.022f * b, cut)
            strokeP(Path().apply {
                moveTo(0.370f * b, 0.270f * b)
                lineTo(0.630f * b, 0.270f * b)
            }, 0.022f * b, cut)
            strokeP(Path().apply {
                moveTo(0.370f * b, 0.370f * b)
                lineTo(0.630f * b, 0.370f * b)
            }, 0.022f * b, cut)
            strokeP(Path().apply {
                moveTo(0.370f * b, 0.470f * b)
                lineTo(0.630f * b, 0.470f * b)
            }, 0.022f * b, cut)
            strokeP(Path().apply {
                moveTo(0.220f * b, 0.400f * b)
                cubicTo(0.220f * b, 0.740f * b, 0.780f * b, 0.740f * b, 0.780f * b, 0.400f * b)
            }, 0.060f * b, fg)
            strokeP(Path().apply {
                moveTo(0.500f * b, 0.680f * b)
                lineTo(0.500f * b, 0.860f * b)
            }, 0.060f * b, fg)
            strokeP(Path().apply {
                moveTo(0.320f * b, 0.890f * b)
                lineTo(0.680f * b, 0.890f * b)
            }, 0.060f * b, fg)
        }

        Glyph.NOTE -> {
            strokeP(Path().apply {
                moveTo(0.390f * b, 0.700f * b)
                lineTo(0.390f * b, 0.200f * b)
            }, 0.060f * b, fg)
            strokeP(Path().apply {
                moveTo(0.830f * b, 0.600f * b)
                lineTo(0.830f * b, 0.100f * b)
            }, 0.060f * b, fg)
            fillP(Path().apply {
                moveTo(0.360f * b, 0.200f * b)
                lineTo(0.860f * b, 0.080f * b)
                lineTo(0.860f * b, 0.260f * b)
                lineTo(0.360f * b, 0.380f * b)
                close()
            }, acc)
            fillP(Path().apply {
                addOval(Rect(0.120f * b, 0.600f * b, 0.420f * b, 0.840f * b))
            }, fg)
            fillP(Path().apply {
                addOval(Rect(0.560f * b, 0.500f * b, 0.860f * b, 0.740f * b))
            }, fg)
        }

        Glyph.VINYL -> {
            disc(0.500f, 0.500f, 0.440f, fg)
            ring(0.500f, 0.500f, 0.340f, 0.014f, cut)
            ring(0.500f, 0.500f, 0.260f, 0.014f, cut)
            disc(0.500f, 0.500f, 0.150f, acc)
            disc(0.500f, 0.500f, 0.030f, cut)
        }

        Glyph.BOLT -> {
            fillP(Path().apply {
                moveTo(0.620f * b, 0.040f * b)
                lineTo(0.220f * b, 0.560f * b)
                lineTo(0.460f * b, 0.560f * b)
                lineTo(0.380f * b, 0.960f * b)
                lineTo(0.800f * b, 0.380f * b)
                lineTo(0.550f * b, 0.380f * b)
                close()
            }, fg)
        }

        Glyph.WAVE -> {
            strokeP(Path().apply {
                moveTo(0.100f * b, 0.390f * b)
                lineTo(0.100f * b, 0.610f * b)
            }, 0.075f * b, fg)
            strokeP(Path().apply {
                moveTo(0.233f * b, 0.270f * b)
                lineTo(0.233f * b, 0.730f * b)
            }, 0.075f * b, fg)
            strokeP(Path().apply {
                moveTo(0.367f * b, 0.130f * b)
                lineTo(0.367f * b, 0.870f * b)
            }, 0.075f * b, fg)
            strokeP(Path().apply {
                moveTo(0.500f * b, 0.250f * b)
                lineTo(0.500f * b, 0.750f * b)
            }, 0.075f * b, fg)
            strokeP(Path().apply {
                moveTo(0.633f * b, 0.040f * b)
                lineTo(0.633f * b, 0.960f * b)
            }, 0.075f * b, acc)
            strokeP(Path().apply {
                moveTo(0.766f * b, 0.250f * b)
                lineTo(0.766f * b, 0.750f * b)
            }, 0.075f * b, fg)
            strokeP(Path().apply {
                moveTo(0.900f * b, 0.350f * b)
                lineTo(0.900f * b, 0.650f * b)
            }, 0.075f * b, fg)
        }

        Glyph.GLOBE -> {
            disc(0.500f, 0.500f, 0.430f, fg)
            strokeP(Path().apply {
                addOval(Rect(0.330f * b, 0.080f * b, 0.670f * b, 0.920f * b))
            }, 0.030f * b, cut)
            strokeP(Path().apply {
                moveTo(0.080f * b, 0.500f * b)
                lineTo(0.920f * b, 0.500f * b)
            }, 0.030f * b, cut)
            strokeP(Path().apply {
                moveTo(0.150f * b, 0.300f * b)
                lineTo(0.850f * b, 0.300f * b)
            }, 0.030f * b, cut)
            strokeP(Path().apply {
                moveTo(0.150f * b, 0.700f * b)
                lineTo(0.850f * b, 0.700f * b)
            }, 0.030f * b, cut)
            disc(0.740f, 0.270f, 0.060f, acc)
        }

        Glyph.HEADPHONES -> {
            strokeP(Path().apply {
                moveTo(0.200f * b, 0.620f * b)
                cubicTo(0.200f * b, 0.060f * b, 0.800f * b, 0.060f * b, 0.800f * b, 0.620f * b)
            }, 0.090f * b, fg)
            fillP(Path().apply {
                addRoundRect(RoundRect(Rect(0.070f * b, 0.520f * b, 0.310f * b, 0.900f * b), CornerRadius(0.100f * b)))
            }, fg)
            fillP(Path().apply {
                addRoundRect(RoundRect(Rect(0.690f * b, 0.520f * b, 0.930f * b, 0.900f * b), CornerRadius(0.100f * b)))
            }, fg)
            fillP(Path().apply {
                addRoundRect(RoundRect(Rect(0.150f * b, 0.600f * b, 0.250f * b, 0.820f * b), CornerRadius(0.050f * b)))
            }, acc)
            fillP(Path().apply {
                addRoundRect(RoundRect(Rect(0.750f * b, 0.600f * b, 0.850f * b, 0.820f * b), CornerRadius(0.050f * b)))
            }, acc)
        }

        Glyph.STAR -> {
            fillP(Path().apply {
                moveTo(0.500f * b, 0.070f * b)
                lineTo(0.618f * b, 0.378f * b)
                lineTo(0.947f * b, 0.395f * b)
                lineTo(0.690f * b, 0.602f * b)
                lineTo(0.776f * b, 0.920f * b)
                lineTo(0.500f * b, 0.740f * b)
                lineTo(0.224f * b, 0.920f * b)
                lineTo(0.310f * b, 0.602f * b)
                lineTo(0.053f * b, 0.395f * b)
                lineTo(0.382f * b, 0.378f * b)
                close()
            }, fg)
            fillP(Path().apply {
                moveTo(0.500f * b, 0.330f * b)
                lineTo(0.553f * b, 0.467f * b)
                lineTo(0.700f * b, 0.475f * b)
                lineTo(0.586f * b, 0.568f * b)
                lineTo(0.623f * b, 0.710f * b)
                lineTo(0.500f * b, 0.630f * b)
                lineTo(0.377f * b, 0.710f * b)
                lineTo(0.414f * b, 0.568f * b)
                lineTo(0.300f * b, 0.475f * b)
                lineTo(0.447f * b, 0.467f * b)
                close()
            }, acc)
        }

        Glyph.HEART -> {
            fillP(Path().apply {
                moveTo(0.500f * b, 0.900f * b)
                cubicTo(0.100f * b, 0.620f * b, 0.000f * b, 0.350f * b, 0.180f * b, 0.200f * b)
                cubicTo(0.320f * b, 0.080f * b, 0.470f * b, 0.140f * b, 0.500f * b, 0.280f * b)
                cubicTo(0.530f * b, 0.140f * b, 0.680f * b, 0.080f * b, 0.820f * b, 0.200f * b)
                cubicTo(1.000f * b, 0.350f * b, 0.900f * b, 0.620f * b, 0.500f * b, 0.900f * b)
                close()
            }, fg)
            strokeP(Path().apply {
                moveTo(0.220f * b, 0.500f * b)
                lineTo(0.380f * b, 0.500f * b)
                lineTo(0.450f * b, 0.360f * b)
                lineTo(0.540f * b, 0.660f * b)
                lineTo(0.610f * b, 0.500f * b)
                lineTo(0.780f * b, 0.500f * b)
            }, 0.040f * b, cut)
        }

        Glyph.ANTENNA -> {
            strokeP(Path().apply {
                moveTo(0.500f * b, 0.300f * b)
                lineTo(0.330f * b, 0.920f * b)
            }, 0.050f * b, fg)
            strokeP(Path().apply {
                moveTo(0.500f * b, 0.300f * b)
                lineTo(0.670f * b, 0.920f * b)
            }, 0.050f * b, fg)
            strokeP(Path().apply {
                moveTo(0.410f * b, 0.660f * b)
                lineTo(0.590f * b, 0.660f * b)
            }, 0.035f * b, fg)
            strokeP(Path().apply {
                moveTo(0.370f * b, 0.800f * b)
                lineTo(0.630f * b, 0.800f * b)
            }, 0.035f * b, fg)
            strokeP(Path().apply {
                arcTo(Rect((0.500f - 0.200f) * b, (0.270f - 0.200f) * b, (0.500f + 0.200f) * b, (0.270f + 0.200f) * b), 135.0f, 90.0f, true)
            }, 0.050f * b, fg)
            strokeP(Path().apply {
                arcTo(Rect((0.500f - 0.200f) * b, (0.270f - 0.200f) * b, (0.500f + 0.200f) * b, (0.270f + 0.200f) * b), -45.0f, 90.0f, true)
            }, 0.050f * b, fg)
            strokeP(Path().apply {
                arcTo(Rect((0.500f - 0.340f) * b, (0.270f - 0.340f) * b, (0.500f + 0.340f) * b, (0.270f + 0.340f) * b), 135.0f, 90.0f, true)
            }, 0.050f * b, fg.copy(alpha = 0.55f))
            strokeP(Path().apply {
                arcTo(Rect((0.500f - 0.340f) * b, (0.270f - 0.340f) * b, (0.500f + 0.340f) * b, (0.270f + 0.340f) * b), -45.0f, 90.0f, true)
            }, 0.050f * b, fg.copy(alpha = 0.55f))
            disc(0.500f, 0.270f, 0.070f, acc)
        }

        Glyph.SAX -> {
            strokeP(Path().apply {
                moveTo(0.140f * b, 0.070f * b)
                lineTo(0.360f * b, 0.130f * b)
            }, 0.070f * b, fg)
            strokeP(Path().apply {
                moveTo(0.360f * b, 0.130f * b)
                cubicTo(0.550f * b, 0.130f * b, 0.570f * b, 0.220f * b, 0.570f * b, 0.340f * b)
                lineTo(0.570f * b, 0.680f * b)
                cubicTo(0.570f * b, 0.900f * b, 0.800f * b, 0.900f * b, 0.840f * b, 0.720f * b)
            }, 0.160f * b, fg)
            fillP(Path().apply {
                moveTo(0.700f * b, 0.660f * b)
                cubicTo(0.740f * b, 0.520f * b, 0.880f * b, 0.440f * b, 0.980f * b, 0.460f * b)
                cubicTo(0.990f * b, 0.600f * b, 0.960f * b, 0.760f * b, 0.820f * b, 0.860f * b)
                close()
            }, fg)
            disc(0.570f, 0.300f, 0.035f, acc)
            disc(0.570f, 0.430f, 0.035f, acc)
            disc(0.570f, 0.560f, 0.035f, acc)
        }

        Glyph.GUITAR -> {
            strokeP(Path().apply {
                moveTo(0.460f * b, 0.560f * b)
                lineTo(0.800f * b, 0.220f * b)
            }, 0.090f * b, fg)
            strokeP(Path().apply {
                moveTo(0.800f * b, 0.220f * b)
                lineTo(0.910f * b, 0.110f * b)
            }, 0.150f * b, fg)
            disc(0.280f, 0.720f, 0.220f, fg)
            disc(0.430f, 0.590f, 0.160f, fg)
            strokeP(Path().apply {
                moveTo(0.480f * b, 0.540f * b)
                lineTo(0.820f * b, 0.200f * b)
            }, 0.020f * b, cut)
            disc(0.290f, 0.710f, 0.060f, cut)
            fillP(Path().apply {
                addRoundRect(RoundRect(Rect(0.360f * b, 0.520f * b, 0.500f * b, 0.580f * b), CornerRadius(0.010f * b)))
            }, cut)
            strokeP(Path().apply {
                moveTo(0.200f * b, 0.840f * b)
                lineTo(0.360f * b, 0.680f * b)
            }, 0.030f * b, acc)
        }

        Glyph.VIOLIN -> {
            strokeP(Path().apply {
                moveTo(0.500f * b, 0.280f * b)
                lineTo(0.500f * b, 0.080f * b)
            }, 0.060f * b, fg)
            disc(0.500f, 0.400f, 0.170f, fg)
            disc(0.500f, 0.660f, 0.220f, fg)
            disc(0.500f, 0.070f, 0.050f, fg)
            strokeP(Path().apply {
                moveTo(0.500f * b, 0.260f * b)
                lineTo(0.500f * b, 0.800f * b)
            }, 0.015f * b, cut)
            strokeP(Path().apply {
                moveTo(0.380f * b, 0.540f * b)
                cubicTo(0.360f * b, 0.620f * b, 0.360f * b, 0.700f * b, 0.390f * b, 0.780f * b)
            }, 0.028f * b, cut)
            strokeP(Path().apply {
                moveTo(0.620f * b, 0.540f * b)
                cubicTo(0.640f * b, 0.620f * b, 0.640f * b, 0.700f * b, 0.610f * b, 0.780f * b)
            }, 0.028f * b, cut)
            strokeP(Path().apply {
                moveTo(0.430f * b, 0.720f * b)
                lineTo(0.570f * b, 0.720f * b)
            }, 0.035f * b, acc)
        }

        Glyph.TURNTABLE -> {
            fillP(Path().apply {
                addRoundRect(RoundRect(Rect(0.060f * b, 0.200f * b, 0.940f * b, 0.840f * b), CornerRadius(0.080f * b)))
            }, fg)
            disc(0.400f, 0.520f, 0.240f, cut)
            disc(0.400f, 0.520f, 0.090f, acc)
            disc(0.400f, 0.520f, 0.020f, fg)
            strokeP(Path().apply {
                moveTo(0.820f * b, 0.300f * b)
                lineTo(0.620f * b, 0.580f * b)
            }, 0.035f * b, cut)
            disc(0.820f, 0.300f, 0.060f, acc)
            disc(0.840f, 0.740f, 0.025f, cut)
            disc(0.740f, 0.740f, 0.025f, cut)
        }

        Glyph.CASSETTE -> {
            fillP(Path().apply {
                addRoundRect(RoundRect(Rect(0.050f * b, 0.180f * b, 0.950f * b, 0.820f * b), CornerRadius(0.070f * b)))
            }, fg)
            fillP(Path().apply {
                addRoundRect(RoundRect(Rect(0.170f * b, 0.280f * b, 0.830f * b, 0.580f * b), CornerRadius(0.050f * b)))
            }, cut)
            disc(0.360f, 0.430f, 0.080f, fg)
            disc(0.640f, 0.430f, 0.080f, fg)
            disc(0.360f, 0.430f, 0.025f, cut)
            disc(0.640f, 0.430f, 0.025f, cut)
            fillP(Path().apply {
                moveTo(0.250f * b, 0.820f * b)
                lineTo(0.310f * b, 0.660f * b)
                lineTo(0.690f * b, 0.660f * b)
                lineTo(0.750f * b, 0.820f * b)
                close()
            }, cut)
            disc(0.410f, 0.740f, 0.022f, fg)
            disc(0.590f, 0.740f, 0.022f, fg)
        }

        Glyph.BOOMBOX -> {
            strokeP(Path().apply {
                moveTo(0.220f * b, 0.300f * b)
                lineTo(0.220f * b, 0.120f * b)
                lineTo(0.780f * b, 0.120f * b)
                lineTo(0.780f * b, 0.300f * b)
            }, 0.050f * b, fg)
            fillP(Path().apply {
                addRoundRect(RoundRect(Rect(0.040f * b, 0.280f * b, 0.960f * b, 0.860f * b), CornerRadius(0.080f * b)))
            }, fg)
            disc(0.240f, 0.600f, 0.150f, cut)
            disc(0.240f, 0.600f, 0.055f, fg)
            disc(0.760f, 0.600f, 0.150f, cut)
            disc(0.760f, 0.600f, 0.055f, fg)
            fillP(Path().apply {
                addRoundRect(RoundRect(Rect(0.420f * b, 0.400f * b, 0.580f * b, 0.500f * b), CornerRadius(0.020f * b)))
            }, acc)
            disc(0.460f, 0.660f, 0.022f, cut)
            disc(0.540f, 0.660f, 0.022f, cut)
        }

        Glyph.NEWSPAPER -> {
            fillP(Path().apply {
                addRoundRect(RoundRect(Rect(0.140f * b, 0.120f * b, 0.860f * b, 0.880f * b), CornerRadius(0.050f * b)))
            }, fg)
            fillP(Path().apply {
                addRoundRect(RoundRect(Rect(0.220f * b, 0.200f * b, 0.780f * b, 0.340f * b), CornerRadius(0.020f * b)))
            }, acc)
            fillP(Path().apply {
                addRoundRect(RoundRect(Rect(0.580f * b, 0.420f * b, 0.780f * b, 0.660f * b), CornerRadius(0.020f * b)))
            }, cut)
            strokeP(Path().apply {
                moveTo(0.220f * b, 0.460f * b)
                lineTo(0.500f * b, 0.460f * b)
            }, 0.035f * b, cut)
            strokeP(Path().apply {
                moveTo(0.220f * b, 0.560f * b)
                lineTo(0.500f * b, 0.560f * b)
            }, 0.035f * b, cut)
            strokeP(Path().apply {
                moveTo(0.220f * b, 0.660f * b)
                lineTo(0.500f * b, 0.660f * b)
            }, 0.035f * b, cut)
            strokeP(Path().apply {
                moveTo(0.220f * b, 0.780f * b)
                lineTo(0.780f * b, 0.780f * b)
            }, 0.035f * b, cut)
        }

        Glyph.SUN -> {
            strokeP(Path().apply {
                moveTo(0.810f * b, 0.500f * b)
                lineTo(0.950f * b, 0.500f * b)
            }, 0.060f * b, fg)
            strokeP(Path().apply {
                moveTo(0.719f * b, 0.719f * b)
                lineTo(0.818f * b, 0.818f * b)
            }, 0.060f * b, fg)
            strokeP(Path().apply {
                moveTo(0.500f * b, 0.810f * b)
                lineTo(0.500f * b, 0.950f * b)
            }, 0.060f * b, fg)
            strokeP(Path().apply {
                moveTo(0.281f * b, 0.719f * b)
                lineTo(0.182f * b, 0.818f * b)
            }, 0.060f * b, fg)
            strokeP(Path().apply {
                moveTo(0.190f * b, 0.500f * b)
                lineTo(0.050f * b, 0.500f * b)
            }, 0.060f * b, fg)
            strokeP(Path().apply {
                moveTo(0.281f * b, 0.281f * b)
                lineTo(0.182f * b, 0.182f * b)
            }, 0.060f * b, fg)
            strokeP(Path().apply {
                moveTo(0.500f * b, 0.190f * b)
                lineTo(0.500f * b, 0.050f * b)
            }, 0.060f * b, fg)
            strokeP(Path().apply {
                moveTo(0.719f * b, 0.281f * b)
                lineTo(0.818f * b, 0.182f * b)
            }, 0.060f * b, fg)
            disc(0.500f, 0.500f, 0.210f, acc)
        }

        Glyph.MOON -> {
            fillP(Path().apply {
                moveTo(0.600f * b, 0.080f * b)
                cubicTo(0.260f * b, 0.120f * b, 0.080f * b, 0.480f * b, 0.260f * b, 0.740f * b)
                cubicTo(0.420f * b, 0.960f * b, 0.740f * b, 0.940f * b, 0.900f * b, 0.700f * b)
                cubicTo(0.620f * b, 0.760f * b, 0.440f * b, 0.440f * b, 0.600f * b, 0.080f * b)
                close()
            }, fg)
            disc(0.800f, 0.220f, 0.045f, acc)
            disc(0.680f, 0.380f, 0.030f, acc)
        }

        Glyph.PIANO -> {
            fillP(Path().apply {
                addRoundRect(RoundRect(Rect(0.060f * b, 0.200f * b, 0.940f * b, 0.820f * b), CornerRadius(0.060f * b)))
            }, fg)
            strokeP(Path().apply {
                moveTo(0.186f * b, 0.500f * b)
                lineTo(0.186f * b, 0.820f * b)
            }, 0.020f * b, cut)
            strokeP(Path().apply {
                moveTo(0.311f * b, 0.500f * b)
                lineTo(0.311f * b, 0.820f * b)
            }, 0.020f * b, cut)
            strokeP(Path().apply {
                moveTo(0.437f * b, 0.500f * b)
                lineTo(0.437f * b, 0.820f * b)
            }, 0.020f * b, cut)
            strokeP(Path().apply {
                moveTo(0.563f * b, 0.500f * b)
                lineTo(0.563f * b, 0.820f * b)
            }, 0.020f * b, cut)
            strokeP(Path().apply {
                moveTo(0.689f * b, 0.500f * b)
                lineTo(0.689f * b, 0.820f * b)
            }, 0.020f * b, cut)
            strokeP(Path().apply {
                moveTo(0.814f * b, 0.500f * b)
                lineTo(0.814f * b, 0.820f * b)
            }, 0.020f * b, cut)
            fillP(Path().apply {
                addRoundRect(RoundRect(Rect(0.146f * b, 0.200f * b, 0.226f * b, 0.560f * b), CornerRadius(0.012f * b)))
            }, cut)
            fillP(Path().apply {
                addRoundRect(RoundRect(Rect(0.271f * b, 0.200f * b, 0.351f * b, 0.560f * b), CornerRadius(0.012f * b)))
            }, cut)
            fillP(Path().apply {
                addRoundRect(RoundRect(Rect(0.523f * b, 0.200f * b, 0.603f * b, 0.560f * b), CornerRadius(0.012f * b)))
            }, cut)
            fillP(Path().apply {
                addRoundRect(RoundRect(Rect(0.649f * b, 0.200f * b, 0.729f * b, 0.560f * b), CornerRadius(0.012f * b)))
            }, cut)
            fillP(Path().apply {
                addRoundRect(RoundRect(Rect(0.774f * b, 0.200f * b, 0.854f * b, 0.560f * b), CornerRadius(0.012f * b)))
            }, cut)
        }

        Glyph.RADIO -> {
            strokeP(Path().apply {
                moveTo(0.700f * b, 0.300f * b)
                lineTo(0.860f * b, 0.080f * b)
            }, 0.030f * b, fg)
            fillP(Path().apply {
                addRoundRect(RoundRect(Rect(0.060f * b, 0.300f * b, 0.940f * b, 0.840f * b), CornerRadius(0.090f * b)))
            }, fg)
            disc(0.320f, 0.580f, 0.160f, cut)
            disc(0.320f, 0.580f, 0.070f, fg)
            disc(0.720f, 0.500f, 0.080f, acc)
            disc(0.720f, 0.720f, 0.050f, cut)
            strokeP(Path().apply {
                moveTo(0.580f * b, 0.380f * b)
                lineTo(0.860f * b, 0.380f * b)
            }, 0.030f * b, cut)
        }

    }
}
