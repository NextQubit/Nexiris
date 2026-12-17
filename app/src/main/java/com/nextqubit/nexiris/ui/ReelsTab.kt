package com.nextqubit.nexiris.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.nextqubit.nexiris.data.LabelCount
import com.nextqubit.nexiris.reels.CaptureStore
import com.nextqubit.nexiris.reels.FeedAnalyzer
import com.nextqubit.nexiris.reels.FeedInsights
import com.nextqubit.nexiris.reels.TrackedApps
import com.nextqubit.nexiris.util.formatDuration
import com.nextqubit.nexiris.util.formatTimestamp
import java.io.File
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

internal fun LazyListScope.reelsTab(
    reels: ReelsUiState,
    insights: FeedInsights,
    trackedApps: List<TrackedApps.Entry>,
    onTrackedChange: (String, Boolean) -> Unit,
    range: StatsRange,
    reelsEnabled: Boolean,
    capture: CaptureState,
    onCaptureChange: (Boolean) -> Unit,
    onClearCapture: () -> Unit,
    captureFile: () -> File,
) {
    if (!reelsEnabled) {
        item { EmptyHint("Turn on \"Reels tracking\" in the setup card above to start counting Reels and Shorts.") }
    }
    item { TrackedAppsCard(trackedApps, onTrackedChange) }

    item {
        HeroCard(
            label = if (range == StatsRange.TODAY) "Reels scrolled today" else "Reels scrolled, last 7 days",
            value = reels.totalReels.toString(),
            caption = if (reels.totalReels > 0) "${formatDuration(reels.totalMs)} in short-video feeds" else null,
            pills = listOf(
                "${reels.avgSecondsPerReel}s" to "avg per reel",
                (if (reels.totalAds == 0) "0" else "${reels.totalAds} · ${reels.adSharePercent}%") to "ads",
                reels.totalAiContent.toString() to "AI-labelled",
            ),
        )
    }

    if (reels.bySurface.isNotEmpty()) {
        item {
            SectionCard("By app") {
                val max = reels.bySurface.maxOf { it.reels }.coerceAtLeast(1)
                reels.bySurface.forEach { s ->
                    BarRow(
                        s.surface,
                        "${s.reels} · ${formatDuration(s.totalMs)}",
                        s.reels.toFloat() / max,
                    )
                }
            }
        }
    }

    feedPatterns(insights)

    item {
        SectionCard("What you watch", "Topics guessed from captions and hashtags") {
            countBars(reels.topics, "No reels yet.") { "${it.count} · ${formatDuration(it.totalMs)}" }
        }
    }

    item {
        SectionCard("Top creators", "By time spent") {
            if (reels.topCreators.isEmpty()) EmptyHint("No creators yet.")
            reels.topCreators.forEach {
                ItemRow(it.label, "@${it.label}", "${it.count} reels", formatDuration(it.totalMs))
            }
        }
    }

    if (reels.hashtags.isNotEmpty()) {
        item {
            SectionCard("Top hashtags") {
                val max = reels.hashtags.maxOf { it.second }.coerceAtLeast(1)
                reels.hashtags.forEach { (tag, count) ->
                    BarRow(tag, "$count", count.toFloat() / max, MaterialTheme.colorScheme.secondary)
                }
            }
        }
    }

    item {
        SectionCard(
            "Ads",
            if (reels.totalPromos > 0) "Plus ${reels.totalPromos} creator promos (paid partnerships, product links)" else null,
        ) {
            if (reels.totalAds == 0) {
                EmptyHint("No ads yet. Ads carry a \"Sponsored\" or \"Ad\" label.")
            } else {
                SubHeader("Type (from the ad's button)")
                countBars(reels.adFormats, "", MaterialTheme.colorScheme.tertiary) { "${it.count}" }
                SubHeader("What they sell")
                countBars(reels.adCategories, "", MaterialTheme.colorScheme.tertiary) { "${it.count}" }
                if (reels.topAdvertisers.isNotEmpty()) {
                    SubHeader("Advertisers")
                    reels.topAdvertisers.forEach {
                        ItemRow(it.label, "@${it.label}", "${it.count} ads", formatDuration(it.totalMs), badge = "AD")
                    }
                }
            }
        }
    }

    item {
        SectionCard("Recently scrolled") {
            if (reels.recent.isEmpty()) EmptyHint("Nothing yet.")
            reels.recent.forEach { r ->
                ItemRow(
                    avatarSeed = r.creator,
                    title = r.title,
                    subtitle = "${r.subtitle} · ${formatTimestamp(r.at)}",
                    trailing = formatDuration(r.dwellMs),
                    badge = if (r.isAd) "AD" else null,
                )
            }
        }
    }

    item { CaptureCard(capture, onCaptureChange, onClearCapture, captureFile) }
}

@Composable
private fun TrackedAppsCard(apps: List<TrackedApps.Entry>, onChange: (String, Boolean) -> Unit) {
    SectionCard(
        "Apps Nexiris may read",
        "Reels reading only happens in apps switched on here. Everything stays on this phone.",
    ) {
        apps.forEach { app ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(app.name, style = MaterialTheme.typography.titleSmall)
                    Text(
                        when {
                            !app.installed -> "Not installed"
                            app.enabled -> "Reading Reels/Shorts screens"
                            else -> "Off: nothing is read"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = app.enabled,
                    enabled = app.installed || app.enabled,
                    onCheckedChange = { onChange(app.packageName, it) },
                )
            }
        }
    }
}

private fun LazyListScope.feedPatterns(insights: FeedInsights) {
    if (insights.sessions.isEmpty()) return

    item {
        SectionCard(
            "How fast your feed learns",
            "After you linger on a reel (2× your usual time), what share of the next " +
                "${FeedAnalyzer.WINDOW} reels were the same topic, compared with normal",
        ) {
            if (insights.learning.isEmpty()) {
                EmptyHint("Not enough lingering yet. Patterns show up after a few longer views.")
            }
            insights.learning.take(6).forEach { t ->
                val after = (t.afterShare * 100).roundToInt()
                val base = (t.baselineShare * 100).roundToInt()
                val lift = if (t.baselineShare > 0) "%.1f×".format(t.lift) else "new"
                BarRow(
                    label = t.topic,
                    trailing = "$base% → $after%  ($lift)",
                    fraction = t.afterShare.toFloat(),
                    color = MaterialTheme.colorScheme.tertiary,
                )
                Text(
                    "${t.lingers} linger${if (t.lingers == 1) "" else "s"}" +
                        (t.avgReelsToRepeat?.let { " · next one after ~${it.roundToInt()} swipes" } ?: " · didn't come back"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (insights.topTopicByDay.size > 1) {
                SubHeader("Top topic each day")
                insights.topTopicByDay.forEach { d ->
                    BarRow(
                        "${d.day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())} · ${d.topic}",
                        "${(d.share * 100).roundToInt()}% of ${d.reels}",
                        d.share.toFloat(),
                        MaterialTheme.colorScheme.secondary,
                    )
                }
            }
        }
    }

    item {
        SectionCard("Sessions", "A session ends after 3 minutes without a reel") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniStat("${insights.sessions.size}", "sessions", Modifier.weight(1f))
                MiniStat(formatDuration(insights.avgSessionMs), "average", Modifier.weight(1f))
                MiniStat("${insights.rabbitHoles}", "rabbit holes", Modifier.weight(1f))
                MiniStat("${insights.lateNightSessions}", "late night", Modifier.weight(1f))
            }
            insights.longestSession?.let { s ->
                Text(
                    "Longest: ${formatDuration(s.totalMs)} and ${s.reels} reels on ${s.surface}, " +
                        "from ${formatTimestamp(s.startedAt)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(
                "Rabbit hole = 20+ minutes or 60+ reels in one go. Late night = started 11 pm–5 am.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    item {
        SectionCard(
            "Skips",
            "${(insights.skipRate * 100).roundToInt()}% of reels swiped away within 2 seconds",
        ) {
            if (insights.skipsByTopic.isEmpty()) EmptyHint("Needs a few more reels per topic.")
            insights.skipsByTopic.take(8).forEach { t ->
                BarRow(
                    t.topic,
                    "${(t.skipRate * 100).roundToInt()}% skipped · avg ${formatDuration(t.avgDwellMs)}",
                    t.skipRate.toFloat(),
                    MaterialTheme.colorScheme.secondary,
                )
            }
        }
    }
}

@Composable
private fun MiniStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SubHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun countBars(
    rows: List<LabelCount>,
    empty: String,
    color: Color = MaterialTheme.colorScheme.primary,
    trailing: (LabelCount) -> String,
) {
    if (rows.isEmpty()) {
        if (empty.isNotEmpty()) EmptyHint(empty)
        return
    }
    val max = rows.maxOf { it.count }.coerceAtLeast(1)
    rows.forEach { BarRow(it.label, trailing(it), it.count.toFloat() / max, color) }
}

@Composable
private fun CaptureCard(
    capture: CaptureState,
    onCaptureChange: (Boolean) -> Unit,
    onClear: () -> Unit,
    captureFile: () -> File,
) {
    val context = LocalContext.current
    SectionCard(
        "Capture mode",
        "For tuning detection. Records Reels/Shorts screen labels as text, no images. " +
            "Elsewhere in those apps only layout names are kept.",
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AssistChip(
                onClick = {},
                label = { Text("${capture.screens} / ${CaptureStore.MAX_SCREENS} screens") },
            )
            Spacer(Modifier.weight(1f))
            Switch(checked = capture.enabled, onCheckedChange = onCaptureChange)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                enabled = capture.screens > 0,
                onClick = { shareCapture(context, captureFile()) },
            ) { Text("Share capture") }
            TextButton(enabled = capture.screens > 0, onClick = onClear) { Text("Clear") }
        }
    }
}

private fun shareCapture(context: Context, file: File) {
    if (!file.exists()) return
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, "Nexiris capture")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, "Share capture").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
