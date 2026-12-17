package com.nextqubit.nexiris.ui

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import com.nextqubit.nexiris.privacy.formatBytes
import com.nextqubit.nexiris.util.formatDuration
import com.nextqubit.nexiris.util.formatTimestamp

private fun kindColor(kind: String): Color = when (kind) {
    PrivacyUiState.KIND_MIC -> Accents.mic
    PrivacyUiState.KIND_CAMERA -> Accents.camera
    PrivacyUiState.KIND_MUTED -> Color(0xFF9E9E9E)
    else -> Accents.data // audio capture that isn't the microphone
}

private fun kindBadge(kind: String): String = when (kind) {
    PrivacyUiState.KIND_MIC -> "MIC"
    PrivacyUiState.KIND_CAMERA -> "CAM"
    PrivacyUiState.KIND_MUTED -> "MUTED"
    else -> "AUDIO"
}

internal fun LazyListScope.privacyTab(
    privacy: PrivacyUiState,
    data: DataUiState,
    range: StatsRange,
    mediaAccess: Boolean,
    usageAccess: Boolean,
) {
    item {
        HeroCard(
            label = if (range == StatsRange.TODAY) "Data used in the background today" else "Background data, last 7 days",
            value = if (data.loading) "…" else formatBytes(data.backgroundTotal),
            caption = if (data.total > 0) "of ${formatBytes(data.total)} in total" else null,
            pills = listOf(
                "${privacy.micCount}" to "real mic",
                "${privacy.cameraCount}" to "camera",
                "${privacy.screenOffCount}" to "screen off",
            ),
            gradient = Accents.privacyHero,
        )
    }

    item {
        SectionCard(
            "Microphone & camera",
            "Android doesn't say which app recorded, so each entry shows the app on screen. MIC = a real " +
                "microphone; AUDIO = audio capture that isn't the mic (e.g. of what's playing). Use while the " +
                "screen was OFF is the one to look into.",
            accent = Accents.mic,
        ) {
            if (!mediaAccess) {
                EmptyHint("Needs Media access (setup card): the mic/camera monitor runs inside that service.")
            } else if (privacy.events.isEmpty()) {
                EmptyHint("No mic or camera use recorded in this range.")
            }
            if (privacy.captureCount > 0) {
                Text(
                    "${plural(privacy.captureCount, "audio capture")} weren't the microphone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            privacy.events.take(30).forEach { e ->
                val where = when {
                    !e.screenOn -> "Screen OFF"
                    e.appLabel != null -> "While ${e.appLabel} was open"
                    else -> PrivacyUiState.IDLE
                }
                ItemRow(
                    avatarSeed = e.appLabel ?: e.sensor,
                    title = where,
                    subtitle = listOfNotNull(e.kind, e.hint, formatTimestamp(e.startedAt)).joinToString(" · "),
                    trailing = e.durationMs?.let(::formatDuration) ?: "in use",
                    badge = if (!e.screenOn) "! ${kindBadge(e.kind)}" else kindBadge(e.kind),
                    badgeColor = if (!e.screenOn) Color(0xFFD32F2F) else kindColor(e.kind),
                    avatarColor = kindColor(e.kind),
                )
            }
        }
    }

    if (privacy.byApp.isNotEmpty()) {
        item {
            SectionCard("By app on screen", accent = Accents.camera) {
                val max = privacy.byApp.maxOf { it.times }.coerceAtLeast(1)
                privacy.byApp.forEach {
                    BarRow(
                        "${it.appLabel} · ${it.kind.lowercase()}",
                        "${it.times}× · ${formatDuration(it.totalMs)}",
                        it.times.toFloat() / max,
                        kindColor(it.kind),
                    )
                }
            }
        }
    }

    item {
        SectionCard(
            "Background data by app",
            "Data an app used while you weren't using it (Android's own per-app accounting)",
            accent = Accents.data,
        ) {
            when {
                !usageAccess -> EmptyHint("Needs Usage access (setup card).")
                data.loading -> EmptyHint("Loading…")
                data.apps.isEmpty() -> EmptyHint("No data use recorded in this range.")
            }
            val shown = data.apps.filter { it.backgroundBytes > 0 }.take(15)
            val max = shown.maxOfOrNull { it.backgroundBytes }?.coerceAtLeast(1) ?: 1
            shown.forEach { a ->
                BarRow(
                    a.label,
                    "${formatBytes(a.backgroundBytes)} bg · ${formatBytes(a.totalBytes)}",
                    a.backgroundBytes.toFloat() / max,
                    TopicColors.forName(a.label),
                )
            }
        }
    }
}
