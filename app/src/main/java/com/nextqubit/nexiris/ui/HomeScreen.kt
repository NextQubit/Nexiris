package com.nextqubit.nexiris.ui

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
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
    val insights by viewModel.insights.collectAsStateWithLifecycle()
    val privacy by viewModel.privacy.collectAsStateWithLifecycle()
    val data by viewModel.data.collectAsStateWithLifecycle()
    val trackedApps by viewModel.trackedApps.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(listOf("Your day", "Reels & Shorts", "Privacy")[tab]) },
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                    label = { Text("Overview") },
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = { Icon(Icons.Filled.PlayArrow, contentDescription = null) },
                    label = { Text("Reels") },
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    icon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                    label = { Text("Privacy") },
                )
            }
        },
    ) { padding ->
        AnimatedContent(
            targetState = tab,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "tab",
        ) { current ->
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = padding.calculateTopPadding() + 4.dp,
                    bottom = padding.calculateBottomPadding() + 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (!permissions.allDone) item { SetupCard(permissions) }
                item { RangeSelector(range, viewModel::setRange) }
                when (current) {
                    0 -> overviewTab(stats, range)
                    2 -> privacyTab(privacy, data, range, permissions.mediaAccess, permissions.usageAccess)
                    else -> reelsTab(
                        reels = reels,
                        insights = insights,
                        trackedApps = trackedApps,
                        onTrackedChange = viewModel::setTracked,
                        range = range,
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RangeSelector(range: StatsRange, onChange: (StatsRange) -> Unit) {
    val options = StatsRange.entries
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, option ->
            SegmentedButton(
                selected = option == range,
                onClick = { onChange(option) },
                shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
            ) { Text(option.label) }
        }
    }
}

private fun LazyListScope.overviewTab(stats: StatsUiState, range: StatsRange) {
    item {
        HeroCard(
            label = if (range == StatsRange.TODAY) "Screen time today" else "Screen time, last 7 days",
            value = formatDuration(stats.screenTotalMs),
            caption = null,
            pills = listOf(
                formatDuration(stats.mediaTotalMs) to "media played",
                (stats.screenByApp.firstOrNull()?.label ?: "–") to "top app",
            ),
        )
    }
    item {
        SectionCard("Media by app", "Time something was actually playing") {
            if (stats.mediaByApp.isEmpty()) EmptyHint("Nothing played yet in this range.")
            val max = stats.mediaByApp.maxOfOrNull { it.totalMs }?.coerceAtLeast(1) ?: 1
            stats.mediaByApp.forEach { BarRow(it.label, formatDuration(it.totalMs), it.totalMs.toFloat() / max) }
        }
    }
    item {
        SectionCard("Most played", "Songs, videos and episodes") {
            if (stats.topTitles.isEmpty()) EmptyHint("Play something in Spotify, YouTube or any media app.")
            stats.topTitles.forEach { row ->
                val plays = if (row.plays > 1) " · ${row.plays}×" else ""
                ItemRow(row.subtitle, row.title, row.subtitle, formatDuration(row.totalMs) + plays)
            }
        }
    }
    item {
        SectionCard("Screen time by app") {
            if (stats.screenByApp.isEmpty()) EmptyHint("No app usage recorded yet.")
            val max = stats.screenByApp.maxOfOrNull { it.totalMs }?.coerceAtLeast(1) ?: 1
            stats.screenByApp.forEach {
                BarRow(it.label, formatDuration(it.totalMs), it.totalMs.toFloat() / max, MaterialTheme.colorScheme.secondary)
            }
        }
    }
    item {
        SectionCard("Recently played") {
            if (stats.recent.isEmpty()) EmptyHint("Nothing yet.")
            stats.recent.forEach { row ->
                ItemRow(row.subtitle, row.title, "${row.subtitle} · ${formatTimestamp(row.at)}", formatDuration(row.playedMs))
            }
        }
    }
}

@Composable
private fun SetupCard(permissions: PermissionState) {
    val context = LocalContext.current
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Finish setup", style = MaterialTheme.typography.titleLarge)
            PermissionRow("Media access", "See what's playing (notification access)", permissions.mediaAccess) {
                Permissions.openNotificationListenerSettings(context)
            }
            PermissionRow("Usage access", "Per-app screen time", permissions.usageAccess) {
                Permissions.openUsageAccessSettings(context)
            }
            PermissionRow("Reels tracking", "Accessibility: count Reels, Shorts and ads", permissions.reelsAccess) {
                Permissions.openReelsAccessibilitySettings(context)
            }
            PermissionRow("Unrestricted battery", "Keep tracking alive in the background", permissions.batteryUnrestricted) {
                Permissions.requestBatteryUnrestricted(context)
            }
            if ((!permissions.mediaAccess || !permissions.reelsAccess) &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            ) {
                Text(
                    "Switch greyed out or \"Restricted setting\"? Try once, then App info → ⋮ → Allow restricted settings.",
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
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.width(8.dp))
        if (granted) {
            Icon(Icons.Filled.CheckCircle, contentDescription = "On", tint = MaterialTheme.colorScheme.primary)
        } else {
            FilledTonalButton(onClick = onGrant) { Text("Allow") }
        }
    }
}
