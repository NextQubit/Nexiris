package com.nextqubit.nexiris.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nextqubit.nexiris.data.CreatorRef
import com.nextqubit.nexiris.data.EngagementTotals
import com.nextqubit.nexiris.data.LabelCount
import com.nextqubit.nexiris.reels.FeedAnalyzer
import com.nextqubit.nexiris.reels.FeedInsights
import com.nextqubit.nexiris.reels.TrackedApps
import com.nextqubit.nexiris.util.formatDuration
import com.nextqubit.nexiris.util.formatTimestamp
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** A creator to assign a topic to (opens the picker). */
data class TeachTarget(val packageName: String, val creator: String)

internal fun LazyListScope.reelsTab(
    reels: ReelsUiState,
    engagement: EngagementTotals?,
    unsorted: List<CreatorRef>,
    trackedApps: List<TrackedApps.Entry>,
    onTrackedChange: (String, Boolean) -> Unit,
    onTeach: (TeachTarget) -> Unit,
    range: StatsRange,
    reelsEnabled: Boolean,
) {
    if (!reelsEnabled) {
        item { EmptyHint("Turn on \"Reels tracking\" in the setup card above to start counting Reels and Shorts.") }
    }
    item { TrackedAppsCard(trackedApps, onTrackedChange) }

    item {
        HeroCard(
            label = if (range == StatsRange.TODAY) "Reels, Shorts & posts today" else "Reels, Shorts & posts, last 7 days",
            value = reels.totalReels.toString(),
            caption = if (reels.totalReels > 0) "${formatDuration(reels.totalMs)} in short-video feeds" else null,
            pills = listOf(
                "${reels.avgSecondsPerReel}s" to "avg per reel",
                "${reels.totalAds}" to "ads · ${reels.adSharePercent}%",
                "${reels.totalAiContent}" to "AI-labelled",
            ),
            gradient = Accents.reelsHero,
        )
    }

    if (reels.bySurface.isNotEmpty()) {
        item {
            SectionCard("By app", accent = Accents.media) {
                val max = reels.bySurface.maxOf { it.reels }.coerceAtLeast(1)
                reels.bySurface.forEach { s ->
                    val color = if (s.surface.startsWith("Instagram")) Color(0xFFE1306C) else Color(0xFFFF0033)
                    BarRow(s.surface, "${s.reels} · ${formatDuration(s.totalMs)}", s.reels.toFloat() / max, color)
                }
            }
        }
    }

    if (engagement != null && (engagement.followKnown > 0 || engagement.anyEngagement)) {
        item { FeedSourceCard(engagement) }
    }

    item {
        SectionCard("What you watch", "Topics from captions, hashtags and creators", accent = Accents.screen) {
            countBars(reels.topics, "No reels yet.", colorFor = { TopicColors.of(it.label) }) {
                "${it.count} · ${formatDuration(it.totalMs)}"
            }
        }
    }

    if (unsorted.isNotEmpty()) {
        item {
            SectionCard(
                "Sort these yourself",
                "Tap a creator to pick their topic. All their reels, past and future, follow. " +
                    "This only changes the app on your phone. Nothing is sent anywhere.",
                accent = TopicColors.of("Other"),
            ) {
                unsorted.forEach { c ->
                    ItemRow(
                        avatarSeed = c.creator,
                        title = creatorLabel(c.creator),
                        subtitle = plural(c.reels, "reel") + " in Other",
                        trailing = formatDuration(c.totalMs),
                        onClick = { onTeach(TeachTarget(c.packageName, c.creator)) },
                    )
                }
            }
        }
    }

    item {
        SectionCard("Top creators", "By time spent · tap to set a topic", accent = Accents.engage) {
            if (reels.topCreators.isEmpty()) EmptyHint("No creators yet.")
            reels.topCreators.forEach {
                ItemRow(
                    avatarSeed = it.label,
                    title = creatorLabel(it.label),
                    subtitle = plural(it.count, "reel"),
                    trailing = formatDuration(it.totalMs),
                    onClick = { onTeach(TeachTarget(it.packageName, it.label)) },
                )
            }
        }
    }

    if (reels.hashtags.isNotEmpty()) {
        item {
            SectionCard("Top hashtags", accent = Accents.screen) {
                val max = reels.hashtags.maxOf { it.second }.coerceAtLeast(1)
                reels.hashtags.forEach { (tag, count) ->
                    BarRow(tag, "$count", count.toFloat() / max, TopicColors.forName(tag))
                }
            }
        }
    }

    item {
        SectionCard(
            "Ads",
            if (reels.totalPromos > 0) "Plus ${plural(reels.totalPromos, "creator promo")} (paid partnerships, product links)" else null,
            accent = Accents.ads,
        ) {
            if (reels.totalAds == 0) {
                EmptyHint("No ads yet. Ads carry a \"Sponsored\" or \"Ad\" label.")
            } else {
                SubHeader("Ad type (from its button)")
                countBars(reels.adFormats, "", colorFor = { Accents.ads }) { "${it.count}" }
                SubHeader("What they sell")
                countBars(reels.adCategories, "", colorFor = { TopicColors.of(it.label) }) { "${it.count}" }
                if (reels.topAdvertisers.isNotEmpty()) {
                    SubHeader("Advertisers")
                    reels.topAdvertisers.forEach {
                        ItemRow(it.label, creatorLabel(it.label), plural(it.count, "ad"), formatDuration(it.totalMs), badge = "AD")
                    }
                }
            }
        }
    }

    item {
        SectionCard("Recently scrolled", accent = Accents.media) {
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
}

private val EngagementTotals.anyEngagement: Boolean
    get() = liked + saved + commentsOpened + shareOpened + swipedBack > 0

@Composable
private fun FeedSourceCard(e: EngagementTotals) {
    SectionCard("Who fills your feed", "Organic reels only (ads excluded)", accent = Accents.follow) {
        if (e.followKnown > 0) {
            val pct = e.notFollowing * 100 / e.followKnown
            BarRow(
                "From accounts you don't follow",
                "$pct% (${e.notFollowing} of ${e.followKnown})",
                pct / 100f,
                Accents.follow,
            )
        }
        if (e.aiProfile > 0) {
            Text(
                "${plural(e.aiProfile, "reel")} from AI-generated profiles",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        SubHeader("What you engaged with")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MiniStat("${e.liked}", "liked", Modifier.weight(1f), Color(0xFFE53935))
            MiniStat("${e.saved}", "saved", Modifier.weight(1f), Color(0xFFFB8C00))
            MiniStat("${e.commentsOpened}", "comments", Modifier.weight(1f), Color(0xFF1E88E5))
            MiniStat("${e.shareOpened}", "shared", Modifier.weight(1f), Color(0xFF43A047))
            MiniStat("${e.swipedBack}", "swiped back", Modifier.weight(1f), Color(0xFF8E24AA))
        }
    }
}

@Composable
private fun TrackedAppsCard(apps: List<TrackedApps.Entry>, onChange: (String, Boolean) -> Unit) {
    SectionCard(
        "Apps Nexiris may read",
        "Reels reading only happens in apps switched on here. Everything stays on this phone.",
        accent = Accents.follow,
    ) {
        apps.forEach { app ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(app.name, style = MaterialTheme.typography.titleSmall)
                    Text(
                        when {
                            !app.installed -> "Not installed"
                            app.enabled -> "Reading its Reels, Shorts or posts screens"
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

internal fun LazyListScope.feedPatterns(insights: FeedInsights) {
    if (insights.sessions.isEmpty()) return

    item {
        SectionCard(
            "Topics it picked up on",
            "After you linger (2× your usual time) or engage (like, save, comments, share, swipe back), " +
                "what share of the next ${FeedAnalyzer.WINDOW} reels were the same topic, vs normal",
            accent = Accents.engage,
        ) {
            if (insights.learning.isEmpty()) {
                EmptyHint("Not enough signals yet. Patterns show up after a few longer views or likes.")
            }
            insights.learning.take(6).forEach { t ->
                val after = (t.afterShare * 100).roundToInt()
                val base = (t.baselineShare * 100).roundToInt()
                val lift = if (t.baselineShare > 0) "%.1f×".format(t.lift) else "new"
                BarRow(t.topic, "$base% → $after%  ($lift)", t.afterShare.toFloat(), TopicColors.of(t.topic))
                Text(
                    plural(t.lingers, "signal") +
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
                        TopicColors.of(d.topic),
                    )
                }
            }
        }
    }

    item {
        SectionCard("Sessions", "A session ends after 3 minutes without a reel", accent = Accents.screen) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniStat("${insights.sessions.size}", "sessions", Modifier.weight(1f), Accents.screen)
                MiniStat(formatDuration(insights.avgSessionMs), "average", Modifier.weight(1f), Accents.media)
                MiniStat("${insights.rabbitHoles}", "rabbit holes", Modifier.weight(1f), Accents.ads)
                MiniStat("${insights.lateNightSessions}", "late night", Modifier.weight(1f), Accents.data)
            }
            insights.longestSession?.let { s ->
                Text(
                    "Longest: ${formatDuration(s.totalMs)} and ${plural(s.reels, "reel")} on ${s.surface}, " +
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
            accent = Accents.ads,
        ) {
            if (insights.skipsByTopic.isEmpty()) EmptyHint("Needs a few more reels per topic.")
            insights.skipsByTopic.take(8).forEach { t ->
                BarRow(
                    t.topic,
                    "${(t.skipRate * 100).roundToInt()}% skipped · avg ${formatDuration(t.avgDwellMs)}",
                    t.skipRate.toFloat(),
                    TopicColors.of(t.topic),
                )
            }
        }
    }
}

@Composable
internal fun MiniStat(value: String, label: String, modifier: Modifier = Modifier, color: Color) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun SubHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
internal fun countBars(
    rows: List<LabelCount>,
    empty: String,
    colorFor: (LabelCount) -> Color,
    trailing: (LabelCount) -> String,
) {
    if (rows.isEmpty()) {
        if (empty.isNotEmpty()) EmptyHint(empty)
        return
    }
    val max = rows.maxOf { it.count }.coerceAtLeast(1)
    rows.forEach { BarRow(it.label, trailing(it), it.count.toFloat() / max, colorFor(it)) }
}
