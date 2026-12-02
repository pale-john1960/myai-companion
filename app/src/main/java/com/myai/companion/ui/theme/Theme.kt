package com.myai.companion.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** A theme is a full Material3 colour scheme plus a hero gradient pair and
 *  an optional bundled background artwork (file name under
 *  `assets/artwork/`). Eight themes ship — far beyond a basic light/dark
 *  toggle. The gradient remains as the fallback while artwork loads and
 *  for themes without artwork. */
data class ThemeSpec(
    val id: String,
    val displayName: String,
    val scheme: ColorScheme,
    val gradientStart: Color,
    val gradientEnd: Color,
    val gold: Color,
    val backgroundAsset: String? = null,
)

private val Gold = Color(0xFFF2C879)

val THEMES: List<ThemeSpec> = listOf(
    ThemeSpec(
        "sakura_night", "Sakura Night",
        darkColorScheme(
            primary = Color(0xFFB388FF), secondary = Color(0xFFF48FB1), tertiary = Gold,
            background = Color(0xFF14102B), surface = Color(0xFF1E1838),
            surfaceVariant = Color(0xFF2A2149), onBackground = Color(0xFFF3EEFF),
            onSurface = Color(0xFFF3EEFF),
        ),
        Color(0xFF1B1440), Color(0xFF4A235A), Gold,
        backgroundAsset = "welcome_sakura_night.webp",
    ),
    ThemeSpec(
        "persian_night", "Persian Night",
        darkColorScheme(
            primary = Color(0xFF4DD0E1), secondary = Color(0xFF80CBC4), tertiary = Gold,
            background = Color(0xFF071A26), surface = Color(0xFF0C2837),
            surfaceVariant = Color(0xFF14394C), onBackground = Color(0xFFE8F6F3),
            onSurface = Color(0xFFE8F6F3),
        ),
        Color(0xFF06222E), Color(0xFF0E5566), Gold,
        backgroundAsset = "theme_persian_night.webp",
    ),
    ThemeSpec(
        "persian_garden", "Persian Garden",
        lightColorScheme(
            primary = Color(0xFF00838F), secondary = Color(0xFF43A047), tertiary = Color(0xFFB8860B),
            background = Color(0xFFF4FAF3), surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFDFF0E4),
        ),
        Color(0xFFE3F2E6), Color(0xFFB2DFDB), Color(0xFFB8860B),
        backgroundAsset = "theme_persian_garden.webp",
    ),
    ThemeSpec(
        "sakura_light", "Sakura Light",
        lightColorScheme(
            primary = Color(0xFF7E57C2), secondary = Color(0xFFEC407A), tertiary = Color(0xFFB8860B),
            background = Color(0xFFFFF7FB), surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFF6E4F0),
        ),
        Color(0xFFFCE4F3), Color(0xFFE1D5F7), Color(0xFFB8860B),
    ),
    ThemeSpec(
        "midnight", "Midnight",
        darkColorScheme(
            primary = Color(0xFF8E9BFF), secondary = Color(0xFF5E6BD6), tertiary = Color(0xFFB0BEC5),
            background = Color(0xFF06070D), surface = Color(0xFF10121E),
            surfaceVariant = Color(0xFF1A1E30), onBackground = Color(0xFFE6E9FF),
            onSurface = Color(0xFFE6E9FF),
        ),
        Color(0xFF05060F), Color(0xFF232A52), Color(0xFF90A4AE),
    ),
    ThemeSpec(
        "forest", "Forest",
        darkColorScheme(
            primary = Color(0xFF81C784), secondary = Color(0xFFA5D6A7), tertiary = Color(0xFFFFE082),
            background = Color(0xFF0C1A12), surface = Color(0xFF14261B),
            surfaceVariant = Color(0xFF1E3627), onBackground = Color(0xFFEAF5EC),
            onSurface = Color(0xFFEAF5EC),
        ),
        Color(0xFF0A1F14), Color(0xFF2E5A3C), Color(0xFFFFE082),
        backgroundAsset = "story_forest_bridge.webp",
    ),
    ThemeSpec(
        "ocean", "Ocean",
        darkColorScheme(
            primary = Color(0xFF4FC3F7), secondary = Color(0xFF4DB6AC), tertiary = Color(0xFFFFD54F),
            background = Color(0xFF071826), surface = Color(0xFF0D2438),
            surfaceVariant = Color(0xFF16334D), onBackground = Color(0xFFE8F4FC),
            onSurface = Color(0xFFE8F4FC),
        ),
        Color(0xFF062033), Color(0xFF11607E), Color(0xFFFFD54F),
        backgroundAsset = "theme_midnight_ocean.webp",
    ),
    ThemeSpec(
        "sunset", "Sunset",
        darkColorScheme(
            primary = Color(0xFFFFAB91), secondary = Color(0xFFF48FB1), tertiary = Gold,
            background = Color(0xFF22101F), surface = Color(0xFF31182C),
            surfaceVariant = Color(0xFF452239), onBackground = Color(0xFFFFF0E8),
            onSurface = Color(0xFFFFF0E8),
        ),
        Color(0xFF2B1030), Color(0xFF7A2E4D), Gold,
        backgroundAsset = "theme_sunset_desert.webp",
    ),
)

fun themeById(id: String): ThemeSpec = THEMES.firstOrNull { it.id == id } ?: THEMES.first()

val LocalThemeSpec = staticCompositionLocalOf { THEMES.first() }

/** Original avatar palette (colour + initial letter — no image assets). */
val AVATAR_COLORS: List<Color> = listOf(
    Color(0xFF7E57C2), Color(0xFFEC407A), Color(0xFF26A69A), Color(0xFFFFA726),
    Color(0xFF42A5F5), Color(0xFFAB47BC), Color(0xFF66BB6A), Color(0xFFEF5350),
)

fun avatarColor(index: Int): Color = AVATAR_COLORS[((index % AVATAR_COLORS.size) + AVATAR_COLORS.size) % AVATAR_COLORS.size]

@Composable
fun MyAiTheme(themeId: String, content: @Composable () -> Unit) {
    val spec = themeById(themeId)
    CompositionLocalProvider(LocalThemeSpec provides spec) {
        MaterialTheme(colorScheme = spec.scheme, content = content)
    }
}
