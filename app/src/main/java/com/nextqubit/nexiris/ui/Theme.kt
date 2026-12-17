package com.nextqubit.nexiris.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.absoluteValue

/** Nexiris brand: teal (primary), violet (secondary), coral (tertiary). */
private val LightColors = lightColorScheme(
    primary = Color(0xFF006A7A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFA6EEFF),
    onPrimaryContainer = Color(0xFF001F26),
    secondary = Color(0xFF5E4DB2),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE5DEFF),
    onSecondaryContainer = Color(0xFF1A0063),
    tertiary = Color(0xFFA43C1F),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDBD1),
    onTertiaryContainer = Color(0xFF3B0900),
    background = Color(0xFFF5F9FA),
    surface = Color(0xFFF5F9FA),
    surfaceContainerLow = Color(0xFFEFF5F7),
    surfaceContainer = Color(0xFFE8F0F3),
    surfaceContainerHigh = Color(0xFFE1EBEE),
    surfaceContainerHighest = Color(0xFFD8E4E8),
    surfaceVariant = Color(0xFFDBE4E7),
    onSurfaceVariant = Color(0xFF3F484B),
    outline = Color(0xFF6F797B),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7FD6E8),
    onPrimary = Color(0xFF00363F),
    primaryContainer = Color(0xFF004E5B),
    onPrimaryContainer = Color(0xFFA6EEFF),
    secondary = Color(0xFFC8BFFF),
    onSecondary = Color(0xFF2E1A82),
    secondaryContainer = Color(0xFF453499),
    onSecondaryContainer = Color(0xFFE5DEFF),
    tertiary = Color(0xFFFFB59F),
    onTertiary = Color(0xFF5E1606),
    tertiaryContainer = Color(0xFF832A0E),
    onTertiaryContainer = Color(0xFFFFDBD1),
    background = Color(0xFF0C1316),
    surface = Color(0xFF0C1316),
    surfaceContainerLow = Color(0xFF131C1F),
    surfaceContainer = Color(0xFF172125),
    surfaceContainerHigh = Color(0xFF1F2A2E),
    surfaceContainerHighest = Color(0xFF293539),
    surfaceVariant = Color(0xFF3F484B),
    onSurfaceVariant = Color(0xFFBFC8CB),
)

/** Fixed accents for sections and the tab headers (vivid in both light and dark). */
object Accents {
    val media = Color(0xFF00A3B8)
    val screen = Color(0xFF7C5CE6)
    val ads = Color(0xFFF2703F)
    val mic = Color(0xFFE5484D)
    val camera = Color(0xFFF5A524)
    val data = Color(0xFF3E7BFA)
    val engage = Color(0xFFE0457B)
    val follow = Color(0xFF22A06B)

    val overviewHero = listOf(Color(0xFF00838F), Color(0xFF5E35B1))
    val reelsHero = listOf(Color(0xFF6A1B9A), Color(0xFFE65100))
    val privacyHero = listOf(Color(0xFFB71C1C), Color(0xFFEF6C00))
}

/** One stable colour per topic, so a topic looks the same everywhere. */
object TopicColors {
    private val byTopic = mapOf(
        "Comedy & memes" to Color(0xFFFFB300),
        "Cricket & sports" to Color(0xFF43A047),
        "Cars & bikes" to Color(0xFFF4511E),
        "Food" to Color(0xFFD81B60),
        "Fitness & health" to Color(0xFF00ACC1),
        "Tech & gadgets" to Color(0xFF1E88E5),
        "Money & business" to Color(0xFF7CB342),
        "Music & dance" to Color(0xFF8E24AA),
        "Movies & TV" to Color(0xFF5E35B1),
        "News & politics" to Color(0xFF607D8B),
        "Gaming" to Color(0xFF3949AB),
        "Travel & nature" to Color(0xFF00897B),
        "Fashion & beauty" to Color(0xFFEC407A),
        "Learning & facts" to Color(0xFF039BE5),
        "Pets & animals" to Color(0xFF8D6E63),
        "Relationships" to Color(0xFFE53935),
        "Shopping & deals" to Color(0xFFFB8C00),
        "Spiritual & astrology" to Color(0xFFAB47BC),
        "Other" to Color(0xFF9E9E9E),
    )
    private val fallback = byTopic.values.toList()

    fun of(topic: String): Color = byTopic[topic] ?: fallback[topic.hashCode().absoluteValue % fallback.size]

    /** For avatars and anything keyed by a name. */
    fun forName(name: String?): Color = fallback[(name?.hashCode() ?: 0).absoluteValue % (fallback.size - 1)]
}

private val NexirisShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

private val base = Typography()
private val NexirisType = Typography(
    displayMedium = base.displayMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
)

@Composable
fun NexirisTheme(useWallpaperColors: Boolean = false, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colors = when {
        useWallpaperColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> DarkColors
        else -> LightColors
    }
    MaterialTheme(colorScheme = colors, shapes = NexirisShapes, typography = NexirisType, content = content)
}
