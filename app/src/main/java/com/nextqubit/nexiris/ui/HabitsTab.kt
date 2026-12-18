package com.nextqubit.nexiris.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nextqubit.nexiris.privacy.formatBytes
import com.nextqubit.nexiris.reels.HabitReport
import com.nextqubit.nexiris.reels.HeatmapRow
import com.nextqubit.nexiris.reels.NotificationKind
import com.nextqubit.nexiris.util.formatDuration
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private val grey = Color(0xFF9E9E9E)

private fun hourLabel(h: Int): String = when {
    h == 0 -> "12 am"
    h < 12 -> "$h am"
    h == 12 -> "12 pm"
    else -> "${h - 12} pm"
}

private fun dayLabel(row: HeatmapRow) = row.day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())

// ---- Habits ---------------------------------------------------------------------------------

internal fun LazyListScope.habitsView(app: String, h: HabitReport, cost: DataCost?) {
    val appName = if (app == YOUTUBE) "YouTube" else "Instagram"
    val feed = if (app == YOUTUBE) "Shorts" else "Reels"
    val total = h.heatmap.sumOf { r -> r.msByHour.sum() }

    item {
        HeroCard(
            label = "When you scroll $feed",
            value = h.peakHour?.let { "${hourLabel(it)}–${hourLabel((it + 1) % 24)}" } ?: "Not enough yet",
            caption = h.peakHour?.let { "Your peak hour: about ${formatDuration(h.peakAvgMsPerDay)} a day, of ${formatDuration(total / 7)} a day in all" }
                ?: "Scroll as you normally would; this fills in over a few days.",
            pills = emptyList(),
            gradient = Accents.reelsHero,
        )
    }

    if (total > 0) {
        item {
            SectionCard("Peak hours", "Minutes of $feed by hour, last 7 days. Darker = more.", accent = Accents.engage) {
                Heatmap(h.heatmap)
            }
        }
    }

    if (h.mornings.isNotEmpty() || h.pickupsPerDay.any { it.second > 0 }) {
        item {
            SectionCard("Unlock → first reel", "From your first unlock after 4 am to your first $feed", accent = Accents.screen) {
                val withReel = h.mornings.mapNotNull { it.minutesToFirstReel }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniStat(
                        h.quickMorningShare?.let { "${h.mornings.count { (it.minutesToFirstReel ?: Long.MAX_VALUE) <= 15 }}/${h.mornings.size}" } ?: "–",
                        "days within 15 min",
                        Modifier.weight(1f),
                        Accents.ads,
                    )
                    MiniStat(
                        withReel.sorted().let { if (it.isEmpty()) "–" else formatDuration(it[it.size / 2] * 60_000) },
                        "typical wait",
                        Modifier.weight(1f),
                        Accents.screen,
                    )
                    val pickups = h.pickupsPerDay.filter { it.second > 0 }
                    MiniStat(
                        if (pickups.isEmpty()) "–" else "${pickups.sumOf { it.second } / pickups.size}",
                        "pickups a day",
                        Modifier.weight(1f),
                        Accents.follow,
                    )
                }
                h.mornings.forEach { m ->
                    val mins = m.minutesToFirstReel
                    BarRow(
                        m.day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                        mins?.let { if (it < 1) "right away" else "after ${formatDuration(it * 60_000)}" } ?: "no $feed that day",
                        // A full bar = straight to the feed; an empty one = held off all day.
                        mins?.let { (1f - it / 240f).coerceIn(0.05f, 1f) } ?: 0f,
                        if (mins != null && mins <= 15) Accents.ads else grey,
                    )
                }
                val max = h.pickupsPerDay.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
                if (h.pickupsPerDay.any { it.second > 0 }) {
                    SubHeader("Pickups (unlocks) per day")
                    h.pickupsPerDay.forEach { (day, n) ->
                        BarRow(day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()), "$n", n.toFloat() / max, Accents.follow)
                    }
                }
            }
        }
    }

    if (h.fatigue.size >= 2) {
        item {
            SectionCard("Fatigue curve", "Time per reel by how deep into a session you are", accent = Accents.ads) {
                val max = h.fatigue.maxOf { it.avgDwellMs }.coerceAtLeast(1)
                h.fatigue.forEach { f ->
                    BarRow(
                        f.label,
                        "${"%.1f".format(f.avgDwellMs / 1000.0)} s · ${pct(f.skipRate)} skipped",
                        f.avgDwellMs.toFloat() / max,
                        Accents.ads,
                    )
                }
                val first = h.fatigue.first()
                val last = h.fatigue.last()
                if (last.avgDwellMs < first.avgDwellMs * 0.6) {
                    Text(
                        "Deep in a session you give each reel ${((1 - last.avgDwellMs.toDouble() / first.avgDwellMs) * 100).roundToInt()}% less time: " +
                            "you're mostly flicking, not watching.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }

    if (h.zombieStreaksPerDay.any { it.second > 0 }) {
        item {
            SectionCard("Zombie scrolling", "Runs of 8+ reels each skipped in under 2 s", accent = Accents.mic) {
                val max = h.zombieStreaksPerDay.maxOf { it.second }.coerceAtLeast(1)
                h.zombieStreaksPerDay.forEach { (day, n) ->
                    BarRow(day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()), plural(n, "run"), n.toFloat() / max, Accents.mic)
                }
            }
        }
    }

    if (h.songs.isNotEmpty()) {
        item {
            SectionCard("$feed → your playlist", "Songs you met in $feed, then played yourself", accent = Accents.media) {
                h.songs.take(8).forEach { s ->
                    ItemRow(
                        s.song,
                        s.song,
                        listOfNotNull(s.artist, "seen in ${plural(s.reelsSeen, "reel")}").joinToString(" · "),
                        "${s.plays}× played",
                    )
                }
            }
        }
    }

    if (h.moodByTime.isNotEmpty()) {
        item {
            SectionCard("Mood by time of day", "How you said you felt after a session", accent = Accents.follow) {
                h.moodByTime.forEach { m ->
                    val face = when {
                        m.avgMood > 0.3 -> "🙂"
                        m.avgMood < -0.3 -> "🙁"
                        else -> "😐"
                    }
                    BarRow(
                        "$face ${m.label}",
                        plural(m.sessions, "session"),
                        ((m.avgMood + 1) / 2).toFloat(),
                        if (m.avgMood < -0.3) Accents.mic else Accents.follow,
                    )
                }
            }
        }
    }

    cost?.let { c ->
        item {
            SectionCard("Data cost of scrolling", "$appName's data use, last 7 days, spread over the ${c.reels} reels you saw", accent = Accents.data) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniStat(formatBytes(c.perReel), "per reel", Modifier.weight(1f), Accents.data)
                    MiniStat(formatBytes(c.totalBytes), "in all", Modifier.weight(1f), Accents.screen)
                    MiniStat(formatBytes(c.mobileBytes), "on mobile data", Modifier.weight(1f), Accents.ads)
                }
                if (c.backgroundBytes > 0) {
                    Text(
                        "${formatBytes(c.backgroundBytes)} of it was in the background, mostly preloading what you'd see next. " +
                            "Covers everything $appName did, not only $feed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun Heatmap(rows: List<HeatmapRow>) {
    val max = rows.maxOf { r -> r.msByHour.max() }.coerceAtLeast(1)
    val base = Accents.engage
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        rows.forEach { row ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(dayLabel(row), style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(34.dp))
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    row.msByHour.forEach { ms ->
                        val a = if (ms == 0L) 0.07f else 0.2f + 0.8f * (ms.toFloat() / max)
                        Box(
                            Modifier
                                .weight(1f)
                                .height(14.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(base.copy(alpha = a)),
                        )
                    }
                }
            }
        }
        Row(Modifier.padding(start = 34.dp)) {
            listOf("12a", "6a", "12p", "6p").forEach {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            }
        }
    }
}

// ---- Notifications --------------------------------------------------------------------------

private fun kindColor(k: NotificationKind) = when (k) {
    NotificationKind.MESSAGES -> Accents.follow
    NotificationKind.ACTIVITY -> Accents.screen
    NotificationKind.SUGGESTIONS -> Accents.ads
    NotificationKind.PROMOTIONS -> Accents.camera
    NotificationKind.OTHER -> grey
}

internal fun LazyListScope.notificationsView(
    state: NotificationUiState,
    onOpenChannel: (packageName: String, channelId: String?) -> Unit,
) {
    val r = state.report

    item {
        HeroCard(
            label = "Notifications a day",
            value = if (r.total == 0) "Listening…" else "${r.perDay}",
            caption = if (r.total == 0) {
                "Nexiris counts notifications from now on: which app, which channel, and whether you tapped. " +
                    "It never reads or keeps what they say."
            } else {
                "${pct(r.baitShare)} were suggestions or promotions, not people. Only which app and channel is kept, never the text."
            },
            pills = emptyList(),
            gradient = Accents.privacyHero,
        )
    }
    if (r.total == 0) return

    if (r.pullIns > 0) {
        item {
            SectionCard("Pulled back in", "Taps on a notification that led straight into Reels or Shorts", accent = Accents.ads) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniStat("${r.pullIns}", "times", Modifier.weight(1f), Accents.ads)
                    MiniStat(formatDuration(r.pullInMs), "scrolling after", Modifier.weight(1f), Accents.engage)
                    MiniStat(formatDuration(r.pullInMs / r.pullIns), "each time", Modifier.weight(1f), Accents.screen)
                }
            }
        }
    }

    item {
        SectionCard("Who sends what", "Messages vs bait, by app", accent = Accents.screen) {
            val max = r.apps.maxOf { it.count }.coerceAtLeast(1)
            r.apps.take(8).forEach { a ->
                BarRow(
                    state.label(a.packageName),
                    "${a.count} · ${pct(a.tapped.toDouble() / a.count)} tapped",
                    a.count.toFloat() / max,
                    kindColor(a.byKind.maxByOrNull { it.value }?.key ?: NotificationKind.OTHER),
                )
                KindStrip(a.byKind, a.count)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NotificationKind.entries.forEach { k ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(8.dp).height(8.dp).clip(RoundedCornerShape(2.dp)).background(kindColor(k)))
                        Text(" ${k.label.substringBefore(' ')}", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }

    val switchOff = r.channels.filter { it.kind == NotificationKind.SUGGESTIONS || it.kind == NotificationKind.PROMOTIONS || it.ledToMs > 0 }
    if (switchOff.isNotEmpty()) {
        item {
            SectionCard(
                "Worth switching off",
                "Bait channels, most costly first. Tap one to open its setting and turn it off.",
                accent = Accents.mic,
            ) {
                switchOff.take(8).forEach { c ->
                    ItemRow(
                        avatarSeed = state.label(c.packageName),
                        title = c.channelName,
                        subtitle = listOfNotNull(
                            state.label(c.packageName),
                            c.kind.label,
                            if (c.ledToMs > 0) "led to ${formatDuration(c.ledToMs)} scrolling" else null,
                        ).joinToString(" · "),
                        trailing = "${c.count}× · ${c.tapped} tapped",
                        avatarColor = kindColor(c.kind),
                        onClick = { onOpenChannel(c.packageName, c.channelId) },
                    )
                }
            }
        }
    }

    item {
        SectionCard("When they arrive", "By hour of day", accent = Accents.camera) {
            HourBars(r.byHour)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniStat("${r.night}", "at night (11 pm–6 am)", Modifier.weight(1f), Accents.mic)
                MiniStat("${r.whileScreenOff}", "woke a locked phone", Modifier.weight(1f), Accents.camera)
            }
        }
    }

    item {
        Text(
            "Nexiris keeps only the app, the channel name, the time, and whether you tapped or swiped it away. " +
                "Titles and text are never read into storage.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun KindStrip(byKind: Map<NotificationKind, Int>, total: Int) {
    Row(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))) {
        NotificationKind.entries.forEach { k ->
            val n = byKind[k] ?: 0
            if (n > 0) Box(Modifier.weight(n.toFloat() / total).fillMaxHeight().background(kindColor(k)))
        }
    }
}

@Composable
private fun HourBars(byHour: IntArray) {
    val max = byHour.max().coerceAtLeast(1)
    Column {
        Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            byHour.forEachIndexed { h, n ->
                val night = h >= 23 || h < 6
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight((n.toFloat() / max).coerceAtLeast(0.03f))
                        .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                        .background(if (night) Accents.mic else Accents.camera),
                )
            }
        }
        Row {
            listOf("12a", "6a", "12p", "6p").forEach {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            }
        }
    }
}
