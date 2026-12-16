package com.nextqubit.nexiris.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.nextqubit.nexiris.data.LabelCount
import com.nextqubit.nexiris.reels.CaptureStore
import com.nextqubit.nexiris.util.formatDuration
import com.nextqubit.nexiris.util.formatTimestamp
import java.io.File

internal fun LazyListScope.reelsContent(
    reels: ReelsUiState,
    reelsEnabled: Boolean,
    capture: CaptureState,
    onCaptureChange: (Boolean) -> Unit,
    onClearCapture: () -> Unit,
    captureFile: () -> File,
) {
    if (!reelsEnabled) {
        item {
            EmptyHint("Turn on \"Reels tracking\" in the setup card above to start counting Reels and Shorts.")
        }
    }

    item {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SummaryTile("Reels scrolled", reels.totalReels.toString(), Modifier.weight(1f))
            SummaryTile("Time in Reels", formatDuration(reels.totalMs), Modifier.weight(1f))
        }
    }
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SummaryTile("Avg per reel", "${reels.avgSecondsPerReel}s", Modifier.weight(1f))
            SummaryTile(
                "Ads seen",
                if (reels.totalAds == 0) "0" else "${reels.totalAds} (${reels.adSharePercent}%)",
                Modifier.weight(1f),
            )
        }
    }

    if (reels.bySurface.isNotEmpty()) {
        item { SectionHeader("By app") }
        items(reels.bySurface) { s ->
            ListRow(s.surface, "${s.reels} reels · ${s.ads} ads", formatDuration(s.totalMs))
        }
    }

    countSection("What you watch (topics)", reels.topics, "No reels yet.") { "${it.count} · ${formatDuration(it.totalMs)}" }
    countSection("Top creators", reels.topCreators, "No creators yet.", prefix = "@") {
        "${it.count} · ${formatDuration(it.totalMs)}"
    }

    item { SectionHeader("Top hashtags") }
    if (reels.hashtags.isEmpty()) {
        item { EmptyHint("No hashtags yet.") }
    } else {
        val max = reels.hashtags.maxOf { it.second }.coerceAtLeast(1)
        items(reels.hashtags) { (tag, count) -> LabelBar(tag, "$count", count.toFloat() / max) }
    }

    item { SectionHeader("Ads") }
    if (reels.totalAds == 0) {
        item { EmptyHint("No ads detected yet. Ads show a \"Sponsored\" label in Reels and Shorts.") }
    } else {
        countSection("Ad type (from its button)", reels.adFormats, "", small = true) { "${it.count}" }
        countSection("What the ads sell", reels.adCategories, "", header = true, small = true) { "${it.count}" }
        countSection("Top advertisers", reels.topAdvertisers, "", header = true, small = true, prefix = "@") { "${it.count}" }
    }

    item { SectionHeader("Recently scrolled") }
    if (reels.recent.isEmpty()) {
        item { EmptyHint("Nothing yet.") }
    } else {
        items(reels.recent) { r ->
            ListRow(
                title = (if (r.isAd) "AD · " else "") + r.title,
                subtitle = "${r.subtitle} · ${formatTimestamp(r.at)}",
                trailing = formatDuration(r.dwellMs),
            )
        }
    }

    item { CaptureCard(capture, onCaptureChange, onClearCapture, captureFile) }
}

private fun LazyListScope.countSection(
    title: String,
    rows: List<LabelCount>,
    empty: String,
    header: Boolean = true,
    small: Boolean = false,
    prefix: String = "",
    trailing: (LabelCount) -> String,
) {
    if (header) {
        item {
            if (small) {
                Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
            } else {
                SectionHeader(title)
            }
        }
    }
    if (rows.isEmpty()) {
        if (empty.isNotEmpty()) item { EmptyHint(empty) }
        return
    }
    val max = rows.maxOf { it.count }.coerceAtLeast(1)
    items(rows) { row -> LabelBar(prefix + row.label, trailing(row), row.count.toFloat() / max) }
}

@Composable
private fun LabelBar(label: String, trailing: String, fraction: Float) {
    Column {
        Row {
            Text(label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(8.dp))
            Text(trailing, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(MaterialTheme.colorScheme.secondary),
            )
        }
    }
}

@Composable
private fun CaptureCard(
    capture: CaptureState,
    onCaptureChange: (Boolean) -> Unit,
    onClear: () -> Unit,
    captureFile: () -> File,
) {
    val context = LocalContext.current
    Card(Modifier.padding(top = 16.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Capture mode", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "For tuning detection. Records the layout and labels of Reels/Shorts screens " +
                            "as text (no images). Elsewhere in those apps only layout names are kept.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(checked = capture.enabled, onCheckedChange = onCaptureChange)
            }
            Text(
                "${capture.screens} / ${CaptureStore.MAX_SCREENS} screens recorded",
                style = MaterialTheme.typography.bodyMedium,
                color = if (capture.enabled) MaterialTheme.colorScheme.primary else Color.Unspecified,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    enabled = capture.screens > 0,
                    onClick = { shareCapture(context, captureFile()) },
                ) { Text("Share capture") }
                TextButton(enabled = capture.screens > 0, onClick = onClear) { Text("Clear") }
            }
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
