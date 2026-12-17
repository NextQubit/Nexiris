package com.nextqubit.nexiris.ui

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import com.nextqubit.nexiris.data.SensorEvent
import com.nextqubit.nexiris.privacy.formatBytes
import com.nextqubit.nexiris.util.formatDuration
import com.nextqubit.nexiris.util.formatTimestamp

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
                "${privacy.micCount}" to "mic uses",
                "${privacy.cameraCount}" to "camera uses",
                "${privacy.screenOffCount}" to "screen off",
            ),
        )
    }

    item {
        SectionCard(
            "Microphone & camera",
            "Android doesn't reveal which app recorded, so each entry shows the app that was on screen. " +
                "Use while the screen was OFF is the one to look into.",
        ) {
            if (!mediaAccess) {
                EmptyHint("Needs Media access (setup card): the mic/camera monitor runs inside that service.")
            } else if (privacy.events.isEmpty()) {
                EmptyHint("No mic or camera use recorded in this range.")
            }
            privacy.events.take(30).forEach { e ->
                val where = when {
                    !e.screenOn -> "Screen OFF"
                    e.appLabel != null -> "While ${e.appLabel} was open"
                    else -> "App unknown"
                }
                ItemRow(
                    avatarSeed = e.appLabel ?: e.sensor,
                    title = where,
                    subtitle = "${e.sensor} · ${formatTimestamp(e.startedAt)}",
                    trailing = e.durationMs?.let(::formatDuration) ?: "in use",
                    badge = when {
                        !e.screenOn -> "!"
                        e.sensor == SensorEvent.MICROPHONE -> "MIC"
                        else -> "CAM"
                    },
                )
            }
        }
    }

    if (privacy.byApp.isNotEmpty()) {
        item {
            SectionCard("Mic & camera by app on screen") {
                val max = privacy.byApp.maxOf { it.times }.coerceAtLeast(1)
                privacy.byApp.forEach {
                    BarRow(
                        "${it.appLabel} · ${it.sensor.lowercase()}",
                        "${it.times}× · ${formatDuration(it.totalMs)}",
                        it.times.toFloat() / max,
                        MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
        }
    }

    item {
        SectionCard(
            "Background data by app",
            "Data an app used while you weren't using it (Android's own per-app accounting)",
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
                    MaterialTheme.colorScheme.secondary,
                )
            }
        }
    }
}
