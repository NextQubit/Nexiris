package com.nextqubit.nexiris.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** A rounded, tonal card holding one section, with a coloured accent next to its title. */
@Composable
fun SectionCard(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth().animateContentSize(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier
                        .padding(top = 3.dp)
                        .size(width = 6.dp, height = 20.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(accent),
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    if (subtitle != null) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            content()
        }
    }
}

/** The big number at the top of a tab, on a vivid gradient. */
@Composable
fun HeroCard(
    label: String,
    value: String,
    caption: String?,
    pills: List<Pair<String, String>>,
    gradient: List<Color> = Accents.overviewHero,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(Brush.linearGradient(gradient))
            .padding(24.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.9f))
            Text(value, style = MaterialTheme.typography.displayMedium, color = Color.White)
            if (caption != null) {
                Text(caption, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.9f))
            }
            if (pills.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pills.forEach { (v, l) -> StatPill(v, l, Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun StatPill(value: String, label: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = MaterialTheme.shapes.medium, color = Color.White.copy(alpha = 0.18f)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Label, value, and an animated rounded bar underneath. */
@Composable
fun BarRow(
    label: String,
    trailing: String,
    fraction: Float,
    color: Color = MaterialTheme.colorScheme.primary,
    onClick: (() -> Unit)? = null,
) {
    val animated by animateFloatAsState(fraction.coerceIn(0.03f, 1f), label = "bar")
    Column(
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(8.dp))
            Text(
                label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(8.dp))
            Text(trailing, style = MaterialTheme.typography.labelLarge)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(color.copy(alpha = 0.16f)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(animated)
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(color),
            )
        }
    }
}

/** Avatar initial, two lines of text, value on the right; an optional coloured badge. */
@Composable
fun ItemRow(
    avatarSeed: String?,
    title: String,
    subtitle: String,
    trailing: String,
    badge: String? = null,
    badgeColor: Color = Accents.ads,
    avatarColor: Color? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(avatarSeed, avatarColor)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (badge != null) {
                    Badge(badge, badgeColor)
                    Spacer(Modifier.width(6.dp))
                }
                Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(trailing, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun Badge(text: String, color: Color = Accents.ads) {
    Surface(shape = RoundedCornerShape(6.dp), color = color) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
        )
    }
}

@Composable
private fun Avatar(seed: String?, color: Color?) {
    val bg = color ?: TopicColors.forName(seed)
    Box(Modifier.size(40.dp).clip(CircleShape).background(bg.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
        Text(
            seed?.trimStart('@', '_', '.')?.firstOrNull()?.uppercase() ?: "♪",
            style = MaterialTheme.typography.titleMedium,
            color = bg,
        )
    }
}

@Composable
fun EmptyHint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** "@handle" for handles, plain text for display names with spaces (e.g. YouTube channel names). */
fun creatorLabel(creator: String): String = if (' ' in creator) creator else "@$creator"

fun plural(n: Int, one: String, many: String = one + "s") = "$n ${if (n == 1) one else many}"

/** A progress ring for a daily soft limit. Turns coral once past the limit. */
@Composable
fun LimitRingView(ring: LimitRing, modifier: Modifier = Modifier) {
    val over = ring.limitMs > 0 && ring.usedMs >= ring.limitMs
    val color = if (over) Accents.ads else if (ring.label.startsWith("Instagram")) Color(0xFFE1306C) else Color(0xFFFF0033)
    val track = color.copy(alpha = 0.16f)
    val sweep by animateFloatAsState(ring.fraction.coerceAtMost(1f) * 360f, label = "ring")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.size(112.dp)) {
                val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = 12.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawArc(track, startAngle = -90f, sweepAngle = 360f, useCenter = false, style = stroke)
                if (ring.limitMs > 0) drawArc(color, startAngle = -90f, sweepAngle = sweep, useCenter = false, style = stroke)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(com.nextqubit.nexiris.util.formatDuration(ring.usedMs), style = MaterialTheme.typography.titleLarge)
                Text(
                    if (ring.limitMs > 0) "of ${com.nextqubit.nexiris.util.formatDuration(ring.limitMs)}" else "no limit",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(ring.label, style = MaterialTheme.typography.labelLarge)
    }
}
