package fr.webradio.app

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/** Réglage du thème : clair par défaut, bascule sombre depuis l'en-tête (mémorisé). */
object ThemeSettings {
    var dark by mutableStateOf(false)
}

/**
 * Thème de l'app : « clair » lumineux (fond blanc bleuté, accent indigo) par défaut,
 * ou « nuit violette » en option.
 */
@Composable
fun WebRadioTheme(content: @Composable () -> Unit) {
    val dark = ThemeSettings.dark

    // Icônes de la barre d'état et de navigation lisibles dans les deux thèmes
    val activity = LocalContext.current as? ComponentActivity
    SideEffect {
        val style = SystemBarStyle.auto(
            android.graphics.Color.TRANSPARENT,
            android.graphics.Color.TRANSPARENT,
        ) { dark }
        activity?.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    val scheme = if (dark) {
        darkColorScheme(
            primary = Color(0xFF8C84FF),
            onPrimary = Color(0xFF16103F),
            primaryContainer = Color(0xFF2B2760),
            onPrimaryContainer = Color(0xFFE4E3FF),
            secondary = Color(0xFFFFB074),
            onSecondary = Color(0xFF3A1900),
            tertiary = Color(0xFF4ECDC4),
            background = Color(0xFF120E24),
            onBackground = Color(0xFFF3EEFF),
            surface = Color(0xFF1B1635),
            onSurface = Color(0xFFF3EEFF),
            surfaceVariant = Color(0xFF262047),
            onSurfaceVariant = Color(0xFFB9B0D9),
            error = Color(0xFFFF8A80),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF5B4BFF),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFE4E3FF),
            onPrimaryContainer = Color(0xFF1A1550),
            secondary = Color(0xFFFF8A3D),
            onSecondary = Color.White,
            tertiary = Color(0xFF14B8A6),
            background = Color(0xFFF5F6FB),
            onBackground = Color(0xFF16162B),
            surface = Color.White,
            onSurface = Color(0xFF16162B),
            surfaceVariant = Color.White,
            onSurfaceVariant = Color(0xFF6A6A85),
            error = Color(0xFFD93025),
        )
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
