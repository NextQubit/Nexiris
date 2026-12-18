package com.nextqubit.nexiris.ui

import android.os.Build
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
    val brokenReaders by viewModel.brokenReaders.collectAsStateWithLifecycle()
    val range by viewModel.range.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val reels by viewModel.reels.collectAsStateWithLifecycle()
    val algorithm by viewModel.algorithm.collectAsStateWithLifecycle()
    val weekPatterns by viewModel.weekPatterns.collectAsStateWithLifecycle()
    val wellbeing by viewModel.wellbeing.collectAsStateWithLifecycle()
    val insightsApp by viewModel.insightsApp.collectAsStateWithLifecycle()
    val insightsView by viewModel.insightsView.collectAsStateWithLifecycle()
    val habits by viewModel.habits.collectAsStateWithLifecycle()
    val dataCost by viewModel.dataCost.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val limits by viewModel.limits.collectAsStateWithLifecycle()
    val engagement by viewModel.engagement.collectAsStateWithLifecycle()
    val unsorted by viewModel.unsortedCreators.collectAsStateWithLifecycle()
    val privacy by viewModel.privacy.collectAsStateWithLifecycle()
    val data by viewModel.data.collectAsStateWithLifecycle()
    val trackedApps by viewModel.trackedApps.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var teaching by remember { mutableStateOf<TeachTarget?>(null) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }
    BackHandler(enabled = showSettings) { showSettings = false }

    teaching?.let { target ->
        TopicPickerDialog(
            creator = target.creator,
            onPick = { topic ->
                viewModel.teach(target.packageName, target.creator, topic)
                teaching = null
            },
            onDismiss = { teaching = null },
        )
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(if (showSettings) "Settings" else listOf("Your day", "Reels & Shorts", "Insights", "Privacy")[tab]) },
                navigationIcon = {
                    if (showSettings) {
                        IconButton(onClick = { showSettings = false }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    if (!showSettings) {
                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Filled.Settings, contentDescription = "Settings")
                        }
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = {
            if (!showSettings) NavigationBar {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    colors = navColors(Accents.media),
                    icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                    label = { Text("Overview") },
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    colors = navColors(Accents.ads),
                    icon = { Icon(Icons.Filled.PlayArrow, contentDescription = null) },
                    label = { Text("Reels") },
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    colors = navColors(Accents.engage),
                    icon = { Icon(Icons.Filled.Star, contentDescription = null) },
                    label = { Text("Insights") },
                )
                NavigationBarItem(
                    selected = tab == 3,
                    onClick = { tab = 3 },
                    colors = navColors(Accents.mic),
                    icon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                    label = { Text("Privacy") },
                )
            }
        },
    ) { padding ->
        if (showSettings) {
            SettingsContent(viewModel, padding)
        } else AnimatedContent(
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
                brokenReaders.forEach { app ->
                    item(key = "broken-${app.packageName}") {
                        ReaderWarningCard(app.name, onDismiss = { viewModel.dismissReaderWarning(app.packageName) }) {
                            showSettings = true
                        }
                    }
                }
                if (current != 2) item { RangeSelector(range, viewModel::setRange) }
                when (current) {
                    0 -> overviewTab(stats, range, limits) { showSettings = true }
                    2 -> insightsTab(
                        view = insightsView,
                        onView = viewModel::setInsightsView,
                        app = insightsApp,
                        onApp = viewModel::setInsightsApp,
                        report = algorithm,
                        patterns = weekPatterns,
                        wellbeing = wellbeing,
                        habits = habits,
                        dataCost = dataCost,
                        notifications = notifications,
                        onOpenChannel = { pkg, channel -> openChannelSettings(context, pkg, channel) },
                    )
                    3 -> privacyTab(privacy, data, range, permissions.mediaAccess, permissions.usageAccess)
                    else -> reelsTab(
                        reels = reels,
                        engagement = engagement,
                        unsorted = unsorted,
                        trackedApps = trackedApps,
                        onTrackedChange = viewModel::setTracked,
                        onTeach = { teaching = it },
                        range = range,
                        reelsEnabled = permissions.reelsAccess,
                    )
                }
            }
        }
    }
}

@Composable
private fun navColors(accent: Color) = NavigationBarItemDefaults.colors(
    selectedIconColor = Color.White,
    indicatorColor = accent,
    selectedTextColor = accent,
)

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

private fun LazyListScope.overviewTab(
    stats: StatsUiState,
    range: StatsRange,
    limits: List<LimitRing>,
    onSetLimits: () -> Unit,
) {
    item {
        HeroCard(
            label = if (range == StatsRange.TODAY) "Screen time today" else "Screen time, last 7 days",
            value = formatDuration(stats.screenTotalMs),
            caption = null,
            pills = listOf(
                formatDuration(stats.mediaTotalMs) to "media played",
                (stats.screenByApp.firstOrNull()?.label ?: "–") to "top app",
            ),
            gradient = Accents.overviewHero,
        )
    }
    if (limits.isNotEmpty()) {
        item {
            SectionCard("Limits today", accent = Accents.ads) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    limits.forEach { LimitRingView(it) }
                }
                if (limits.all { it.limitMs == 0L }) {
                    TextButton(onClick = onSetLimits) { Text("Set daily limits") }
                }
            }
        }
    }
    item {
        SectionCard("Media by app", "Time something was actually playing", accent = Accents.media) {
            if (stats.mediaByApp.isEmpty()) EmptyHint("Nothing played yet in this range.")
            val max = stats.mediaByApp.maxOfOrNull { it.totalMs }?.coerceAtLeast(1) ?: 1
            stats.mediaByApp.forEach {
                BarRow(it.label, formatDuration(it.totalMs), it.totalMs.toFloat() / max, TopicColors.forName(it.label))
            }
        }
    }
    item {
        SectionCard("Most played", "Songs, videos and episodes", accent = Accents.engage) {
            if (stats.topTitles.isEmpty()) EmptyHint("Play something in Spotify, YouTube or any media app.")
            stats.topTitles.forEach { row ->
                val plays = if (row.plays > 1) " · ${row.plays}×" else ""
                ItemRow(row.subtitle, row.title, row.subtitle, formatDuration(row.totalMs) + plays)
            }
        }
    }
    item {
        SectionCard("Screen time by app", accent = Accents.screen) {
            if (stats.screenByApp.isEmpty()) EmptyHint("No app usage recorded yet.")
            val max = stats.screenByApp.maxOfOrNull { it.totalMs }?.coerceAtLeast(1) ?: 1
            stats.screenByApp.forEach {
                BarRow(it.label, formatDuration(it.totalMs), it.totalMs.toFloat() / max, TopicColors.forName(it.label))
            }
        }
    }
    item {
        SectionCard("Recently played", accent = Accents.media) {
            if (stats.recent.isEmpty()) EmptyHint("Nothing yet.")
            stats.recent.forEach { row ->
                ItemRow(row.subtitle, row.title, "${row.subtitle} · ${formatTimestamp(row.at)}", formatDuration(row.playedMs))
            }
        }
    }
}

/** Shown when an app seems to have changed its screens and Nexiris stopped recognising them. */
@Composable
private fun ReaderWarningCard(appName: String, onDismiss: () -> Unit, onOpenSettings: () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("$appName counting may have stopped", style = MaterialTheme.typography.titleMedium)
            Text(
                "Nexiris hasn't recognised anything in $appName for a while, though you've used it. " +
                    "$appName may have changed how its screens look after an update. " +
                    "Sharing a crash report from Settings helps fix it.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onOpenSettings) { Text("Open Settings") }
                TextButton(onClick = onDismiss) { Text("It's fine, hide this") }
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
            PermissionRow("Reels tracking", "Accessibility: count Reels, Shorts, Reddit posts and ads", permissions.reelsAccess) {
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

/** Opens Android's setting for one app's notification channel, or the app's notification page. */
private fun openChannelSettings(context: android.content.Context, packageName: String, channelId: String?) {
    val appPage = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)
    val intent = if (channelId != null) {
        android.content.Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)
            .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, channelId)
    } else {
        appPage
    }
    runCatching { context.startActivity(intent) }
        .onFailure { runCatching { context.startActivity(appPage) } }
}
