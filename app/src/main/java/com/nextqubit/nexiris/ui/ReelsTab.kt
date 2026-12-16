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
import com.nextqubit.nexiris.util.formatDuration
import com.nextqubit.nexiris.util.formatTimestamp
import java.io.File

internal fun LazyListScope.reelsTab(
    reels: ReelsUiState,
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
