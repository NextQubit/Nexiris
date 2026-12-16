package com.nextqubit.nexiris.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nextqubit.nexiris.util.PermissionState
import com.nextqubit.nexiris.util.Permissions
import com.nextqubit.nexiris.util.formatDuration
import com.nextqubit.nexiris.util.formatTimestamp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(viewModel: HomeViewModel = viewModel()) {
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val range by viewModel.range.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val reels by viewModel.reels.collectAsStateWithLifecycle()
    val capture by viewModel.capture.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(title = { Text("Nexiris") })
                TabRow(selectedTabIndex = tab) {
                    listOf("Overview", "Reels").forEachIndexed { i, title ->
                        Tab(selected = tab == i, onClick = { tab = i }, text = { Text(title) })
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = padding.calculateTopPadding() + 12.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!permissions.allDone) {
                item { SetupCard(permissions) }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatsRange.entries.forEach { option ->
                        FilterChip(
                            selected = option == range,
                            onClick = { viewModel.setRange(option) },
                            label = { Text(option.label) },
                        )
                    }
                }
            }

            if (tab == 0) {
                overviewContent(stats)
            } else {
                reelsContent(
                    reels = reels,
                    reelsEnabled = permissions.reelsAccess,
                    capture = capture,
                    onCaptureChange = viewModel::setCapture,
                    onClearCapture = viewModel::clearCapture,
                    captureFile = { viewModel.captureFile },
                )
            }
        }
    }
}

private fun LazyListScope.overviewContent(stats: StatsUiState) {
    item {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SummaryTile("Media played", formatDuration(stats.mediaTotalMs), Modifier.weight(1f))
            SummaryTile("Screen time", formatDuration(stats.screenTotalMs), Modifier.weight(1f))
        }
    }
    barSection("Media by app", stats.mediaByApp, "Nothing played yet in this range.")
    titleSection(stats.topTitles)
    barSection("Screen time by app", stats.screenByApp, "No app usage recorded yet.")
    recentSection(stats.recent)
}

@Composable
private fun SetupCard(permissions: PermissionState) {
    val context = LocalContext.current
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Finish setup", style = MaterialTheme.typography.titleMedium)
            PermissionRow(
                title = "Media access",
                detail = "Notification access, used only to see what's playing",
                granted = permissions.mediaAccess,
            ) { Permissions.openNotificationListenerSettings(context) }
            PermissionRow(
                title = "Usage access",
                detail = "Per-app screen time",
                granted = permissions.usageAccess,
            ) { Permissions.openUsageAccessSettings(context) }
            PermissionRow(
                title = "Reels tracking (optional)",
                detail = "Accessibility: counts Reels/Shorts, creators and ads",
                granted = permissions.reelsAccess,
            ) { Permissions.openReelsAccessibilitySettings(context) }
            PermissionRow(
                title = "Unrestricted battery",
                detail = "Stops the phone from killing tracking in the background",
                granted = permissions.batteryUnrestricted,
            ) { Permissions.requestBatteryUnrestricted(context) }

            if ((!permissions.mediaAccess || !permissions.reelsAccess) &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            ) {
                Text(
                    "Switch greyed out or \"Restricted setting\"? Try it once, then " +
                        "App info → ⋮ menu → Allow restricted settings.",
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton(onClick = { Permissions.openAppInfo(context) }) { Text("Open App info") }
            }
        }
    }
}

@Composable
private fun PermissionRow(title: String, detail: String, granted: Boolean, onGrant: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
        if (granted) {
            Text("✓ On", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
        } else {
            FilledTonalButton(onClick = onGrant) { Text("Allow") }
        }
    }
}

@Composable
internal fun SummaryTile(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier) {
        Column(Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.headlineMedium)
        }
    }
}

@Composable
internal fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 12.dp),
    )
}

@Composable
internal fun EmptyHint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline)
}

private fun LazyListScope.barSection(title: String, rows: List<AppTime>, empty: String) {
    item { SectionHeader(title) }
    if (rows.isEmpty()) {
        item { EmptyHint(empty) }
        return
    }
    val max = rows.maxOf { it.totalMs }.coerceAtLeast(1)
    items(rows) { row -> BarRow(row.label, row.totalMs, row.totalMs.toFloat() / max) }
}

@Composable
internal fun BarRow(label: String, totalMs: Long, fraction: Float) {
    Column {
        Row {
            Text(
                label,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(8.dp))
            Text(formatDuration(totalMs), fontWeight = FontWeight.Medium)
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
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

private fun LazyListScope.titleSection(rows: List<TitleRow>) {
    item { SectionHeader("Most played") }
    if (rows.isEmpty()) {
        item { EmptyHint("Play something in Spotify, YouTube or any media app.") }
        return
    }
    items(rows) { row ->
        val plays = if (row.plays > 1) " · ${row.plays}×" else ""
        ListRow(row.title, row.subtitle, formatDuration(row.totalMs) + plays)
    }
}

private fun LazyListScope.recentSection(rows: List<RecentRow>) {
    item { SectionHeader("Recently played") }
    if (rows.isEmpty()) {
        item { EmptyHint("Nothing yet.") }
        return
    }
    items(rows) { row ->
        ListRow(row.title, "${row.subtitle} · ${formatTimestamp(row.at)}", formatDuration(row.playedMs))
    }
}

@Composable
internal fun ListRow(title: String, subtitle: String, trailing: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(trailing, style = MaterialTheme.typography.bodyMedium)
    }
}
