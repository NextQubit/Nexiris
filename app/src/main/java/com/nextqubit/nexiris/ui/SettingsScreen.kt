package com.nextqubit.nexiris.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nextqubit.nexiris.BuildConfigInfo
import com.nextqubit.nexiris.reels.AiTopicsState
import com.nextqubit.nexiris.reels.CaptureStore
import com.nextqubit.nexiris.reels.TopicClassifier
import com.nextqubit.nexiris.util.AppSettings
import java.io.File

@Composable
fun SettingsContent(viewModel: HomeViewModel, padding: PaddingValues) {
    val lock by viewModel.settings.lockEnabled.collectAsStateWithLifecycle()
    val retention by viewModel.settings.retentionDays.collectAsStateWithLifecycle()
    val wallpaper by viewModel.settings.wallpaperColors.collectAsStateWithLifecycle()
    val capture by viewModel.capture.collectAsStateWithLifecycle()
    val aiOn by viewModel.aiTopicsOn.collectAsStateWithLifecycle()
    val aiState by viewModel.aiTopicsState.collectAsStateWithLifecycle()
    var confirmDelete by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<Pair<String, String>?>(null) } // title to text
    val crashEntries by viewModel.crashEntries.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val reelsLimit by viewModel.settings.reelsLimit.flow.collectAsStateWithLifecycle()
    val shortsLimit by viewModel.settings.shortsLimit.flow.collectAsStateWithLifecycle()
    val zombie by viewModel.settings.zombieNudge.flow.collectAsStateWithLifecycle()
    val floatingCounter by viewModel.settings.floatingCounter.flow.collectAsStateWithLifecycle()
    val intention by viewModel.settings.intentionPrompt.flow.collectAsStateWithLifecycle()
    val mood by viewModel.settings.moodCheckIn.flow.collectAsStateWithLifecycle()
    val bedtime by viewModel.settings.bedtime.flow.collectAsStateWithLifecycle()
    val bedtimeStart by viewModel.settings.bedtimeStartHour.flow.collectAsStateWithLifecycle()
    val bedtimeLimit by viewModel.settings.bedtimeLimit.flow.collectAsStateWithLifecycle()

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
        item {
            SectionCard(
                "Limits",
                "Soft only: a pause screen appears, and Continue always works. Needs Reels tracking on.",
                accent = Accents.ads,
            ) {
                ChipRow("Instagram Reels per day", AppSettings.LIMIT_OPTIONS, reelsLimit, { AppSettings.limitLabel(it) }) {
                    viewModel.settings.reelsLimit.set(it)
                }
                ChipRow("YouTube Shorts per day", AppSettings.LIMIT_OPTIONS, shortsLimit, { AppSettings.limitLabel(it) }) {
                    viewModel.settings.shortsLimit.set(it)
                }
                SwitchRow(
                    "Floating counter",
                    "While you scroll: time, number of reels, and whether this one is an ad or which topic.",
                    floatingCounter,
                ) { viewModel.settings.floatingCounter.set(it) }
                SwitchRow(
                    "Zombie-scroll nudge",
                    "Pause when you skip 8 reels in a row without watching.",
                    zombie,
                ) { viewModel.settings.zombieNudge.set(it) }
                SwitchRow(
                    "Ask why I'm here",
                    "A one-tap question when a Reels session starts.",
                    intention,
                ) { viewModel.settings.intentionPrompt.set(it) }
                SwitchRow(
                    "How did that feel?",
                    "A one-tap check-in after sessions of 3+ minutes.",
                    mood,
                ) { viewModel.settings.moodCheckIn.set(it) }
                SwitchRow(
                    "Bedtime",
                    "From the time below until 6 am, pause after a shorter time per session.",
                    bedtime,
                ) { viewModel.settings.bedtime.set(it) }
                if (bedtime) {
                    ChipRow("Starts at", AppSettings.BEDTIME_OPTIONS, bedtimeStart, { h -> if (h == 0) "12 am" else "${h - 12} pm" }) {
                        viewModel.settings.bedtimeStartHour.set(it)
                    }
                    ChipRow("Pause after", listOf(5, 10, 15, 20), bedtimeLimit, { "${it}m" }) {
                        viewModel.settings.bedtimeLimit.set(it)
                    }
                }
            }
        }
        item {
            SectionCard("Privacy & security", accent = Accents.follow) {
                SwitchRow(
                    "App lock",
                    "Ask for fingerprint or your screen lock when opening Nexiris, and hide it in Recents.",
                    lock,
                    viewModel::setLock,
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Keep history for", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppSettings.RETENTION_OPTIONS.forEach { days ->
                            FilterChip(
                                selected = retention == days,
                                onClick = { viewModel.setRetention(days) },
                                label = { Text(if (days == 0) "Forever" else if (days == 365) "1 yr" else "${days}d") },
                            )
                        }
                    }
                    Text(
                        "Older history is deleted automatically, once a day.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(
                    onClick = { confirmDelete = true },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Delete everything") }
            }
        }
        item {
            SectionCard("Appearance", accent = Accents.screen) {
                SwitchRow(
                    "Use wallpaper colours",
                    "Off: Nexiris colours. On: colours from your wallpaper (Android 12+).",
                    wallpaper,
                    viewModel::setWallpaperColors,
                )
            }
        }
        item { AiTopicsCard(aiOn, aiState, viewModel::setAiTopics) }
        item {
            CaptureCard(capture, viewModel::setCapture, viewModel::setCaptureLimit, viewModel::clearCapture) {
                viewModel.captureFile
            }
        }
        item {
            HelpImproveCard(
                crashEntries = crashEntries,
                onCrash = { viewModel.crashReport { report = "Crash report" to it } },
                onUsage = { viewModel.usageReport { report = "Usage report" to it } },
                onClearLog = viewModel::clearCrashLog,
            )
        }
        item {
            Text(
                "Nexiris ${BuildConfigInfo.versionName(context)} · everything stays on this phone; " +
                    "the app has no internet access.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }

    report?.let { (title, text) ->
        ReportPreviewDialog(title, text, onDismiss = { report = null }) {
            report = null
            shareText(context, "Nexiris ${title.lowercase()}", text)
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete everything?") },
            text = {
                Text(
                    "All recorded media, screen time, reels, topics you set, mic/camera history and the capture " +
                        "file are deleted from this phone. This can't be undone. Settings and app switches are kept.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.deleteEverything()
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ChipRow(title: String, options: List<Int>, selected: Int, label: (Int) -> String, onPick: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            options.forEach { o ->
                FilterChip(selected = selected == o, onClick = { onPick(o) }, label = { Text(label(o)) })
            }
        }
    }
}

@Composable
private fun SwitchRow(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun AiTopicsCard(on: Boolean, state: AiTopicsState, onChange: (Boolean) -> Unit) {
    SectionCard(
        "Smarter topics",
        "Uses Gemini Nano, the AI built into your phone, to sort reels that keywords leave in Other. " +
            "It runs on the phone only while Nexiris is open. Nothing is sent anywhere.",
        accent = Accents.engage,
    ) {
        SwitchRow("Sort with on-device AI", aiStatusLine(on, state), on, onChange)
        state.note?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun aiStatusLine(on: Boolean, s: AiTopicsState): String = when {
    !on -> "Off"
    s.phase == AiTopicsState.Phase.Unsupported -> "Not available on this phone"
    s.phase == AiTopicsState.Phase.Checking -> "Checking…"
    s.phase == AiTopicsState.Phase.Downloading -> "Getting the model ready…"
    s.phase == AiTopicsState.Phase.Sorting -> "Sorting… ${s.sorted} sorted, ${s.waiting} to go"
    s.phase == AiTopicsState.Phase.Paused -> "Paused · ${s.sorted} sorted so far"
    else -> "Up to date · ${s.sorted} reels sorted by AI"
}

@Composable
private fun CaptureCard(
    capture: CaptureState,
    onCaptureChange: (Boolean) -> Unit,
    onLimit: (Int) -> Unit,
    onClear: () -> Unit,
    captureFile: () -> File,
) {
    val context = LocalContext.current
    SectionCard(
        "Capture mode",
        "For tuning detection. Records Reels, Shorts and Reddit screen labels as text, no images. " +
            "Elsewhere in those apps only layout names are kept.",
        accent = Accents.camera,
    ) {
        val of = if (capture.limit == 0) "" else " / ${capture.limit}"
        SwitchRow(
            "Capture",
            "${capture.screens}$of screens recorded · ${"%.1f".format(capture.bytes / 1_048_576.0)} MB",
            capture.enabled,
            onCaptureChange,
        )
        ChipRow("Stop after", CaptureStore.LIMIT_OPTIONS, capture.limit, { if (it == 0) "Until I stop" else "$it screens" }, onLimit)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                enabled = capture.screens > 0,
                onClick = { shareCapture(context, captureFile()) },
            ) { Text("Share capture") }
            TextButton(enabled = capture.screens > 0, onClick = onClear) { Text("Clear") }
        }
    }
}

@Composable
private fun HelpImproveCard(crashEntries: Int, onCrash: () -> Unit, onUsage: () -> Unit, onClearLog: () -> Unit) {
    SectionCard(
        "Help improve Nexiris",
        "Nothing is ever sent by itself. You see the full report first, then pick where it goes " +
            "(email, WhatsApp, Drive...).",
        accent = Accents.data,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Crash report", style = MaterialTheme.typography.titleSmall)
            Text(
                if (crashEntries == 0) "No errors recorded." else "${plural(crashEntries, "error")} recorded on this phone.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = onCrash) { Text("Share crash report") }
            TextButton(enabled = crashEntries > 0, onClick = onClearLog) { Text("Clear") }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Usage report", style = MaterialTheme.typography.titleSmall)
            Text(
                "Totals for the last 7 days: counts, time, ads and topics. Never captions, titles, " +
                    "creators, subreddits or hashtags.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FilledTonalButton(onClick = onUsage) { Text("Share usage report") }
    }
}

@Composable
private fun ReportPreviewDialog(title: String, text: String, onDismiss: () -> Unit, onShare: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "This is everything that will be shared:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Text(text, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
            }
        },
        confirmButton = { TextButton(onClick = onShare) { Text("Share") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun shareText(context: Context, subject: String, text: String) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, subject)
        .putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, subject).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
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

/** Shown instead of everything else while the app lock is on and not yet unlocked. */
@Composable
fun LockScreen(onUnlock: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(
                Modifier.size(88.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(40.dp),
                )
            }
            Text("Nexiris is locked", style = MaterialTheme.typography.titleLarge)
            Button(onClick = onUnlock) { Text("Unlock") }
        }
    }
}

/** "Teach it": pick the topic for a creator. */
@Composable
fun TopicPickerDialog(creator: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Topic for ${creatorLabel(creator)}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "All their reels, past and future, will use this topic.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                TopicClassifier.names.forEach { topic ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onPick(topic) }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(14.dp).clip(CircleShape).background(TopicColors.of(topic)))
                        Spacer(Modifier.width(12.dp))
                        Text(topic, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
