package com.nextqubit.nexiris.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nextqubit.nexiris.data.SessionNote
import com.nextqubit.nexiris.reels.AlgorithmAnalyzer
import com.nextqubit.nexiris.reels.AlgorithmReport
import com.nextqubit.nexiris.reels.FeedInsights
import com.nextqubit.nexiris.reels.HabitReport
import com.nextqubit.nexiris.util.formatDuration
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

internal fun pct(x: Double) = "${(x * 100).roundToInt()}%"

internal fun LazyListScope.insightsTab(
    view: InsightsView,
    onView: (InsightsView) -> Unit,
    app: String,
    onApp: (String) -> Unit,
    report: AlgorithmReport,
    patterns: FeedInsights,
    wellbeing: WellbeingUiState,
    habits: HabitReport,
    dataCost: DataCost?,
    notifications: NotificationUiState,
    onOpenChannel: (packageName: String, channelId: String?) -> Unit,
) {
    item { ViewSwitch(view, onView) }

    if (view != InsightsView.NOTIFICATIONS) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = app == INSTAGRAM, onClick = { onApp(INSTAGRAM) }, label = { Text("Instagram") })
                FilterChip(selected = app == YOUTUBE, onClick = { onApp(YOUTUBE) }, label = { Text("YouTube") })
                FilterChip(selected = app == REDDIT, onClick = { onApp(REDDIT) }, label = { Text("Reddit") })
                Text(
                    "7 days",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp, start = 4.dp),
                )
            }
        }
    }

    when (view) {
        InsightsView.ALGORITHM -> algorithmView(app, report, patterns, wellbeing)
        InsightsView.HABITS -> habitsView(app, habits, dataCost)
        InsightsView.NOTIFICATIONS -> notificationsView(notifications, onOpenChannel)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ViewSwitch(view: InsightsView, onView: (InsightsView) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        InsightsView.entries.forEachIndexed { i, v ->
            SegmentedButton(
                selected = view == v,
                onClick = { onView(v) },
                shape = SegmentedButtonDefaults.itemShape(i, InsightsView.entries.size),
                icon = {},
            ) { Text(v.label, maxLines = 1) }
        }
    }
}

private fun LazyListScope.algorithmView(
    app: String,
    report: AlgorithmReport,
    patterns: FeedInsights,
    wellbeing: WellbeingUiState,
) {
    val appName = feedAppName(app)

    item {
        HeroCard(
            label = "How $appName treats you",
            value = if (report.enoughData) "${report.reels} reels" else "${report.reels} / ${AlgorithmAnalyzer.MIN_REELS}",
            caption = if (report.enoughData) {
                if (report.headlines.isEmpty()) "No strong patterns yet. They sharpen over a few days." else null
            } else {
                "Patterns need at least ${AlgorithmAnalyzer.MIN_REELS} reels; most settle after 3–7 days of normal scrolling."
            },
            pills = emptyList(),
            gradient = Accents.reelsHero,
        )
    }

    if (report.headlines.isNotEmpty()) {
        item {
            SectionCard("In short", accent = Accents.engage) {
                report.headlines.forEach { Text("• $it", style = MaterialTheme.typography.bodyLarge) }
            }
        }
    }

    if (report.signals.isNotEmpty()) {
        item {
            SectionCard(
                "What it listens to",
                "How much each of your actions pulls that topic into your next 20 reels (1.0× = no change)",
                accent = Accents.engage,
            ) {
                val max = report.signals.maxOf { it.lift }.coerceAtLeast(1.0)
                report.signals.forEach { s ->
                    BarRow(
                        s.signal + if (s.confident) "" else " (few samples)",
                        "%.1f× · %d".format(s.lift, s.count),
                        (s.lift / max).toFloat(),
                        if (s.confident) Accents.engage else Color(0xFF9E9E9E),
                    )
                }
            }
        }
    }

    if (report.memory.any { it.samples > 0 }) {
        item {
            SectionCard(
                "How long it remembers",
                "Share of the topic you signalled, over time. Normally it's ${pct(report.memoryBaseline)}.",
                accent = Accents.screen,
            ) {
                report.memory.filter { it.samples > 0 }.forEach { m ->
                    BarRow(m.label, pct(m.share), m.share.toFloat(), if (m.share > report.memoryBaseline * 1.2) Accents.screen else Color(0xFF9E9E9E))
                }
            }
        }
    }

    report.rescue?.let { r ->
        item {
            SectionCard(
                "When you're about to leave",
                "After ${r.streaks} runs of 4+ quick skips: how often the next reel was one of your favourites",
                accent = Accents.ads,
            ) {
                BarRow("Right after a skip streak", pct(r.favouriteAfter), r.favouriteAfter.toFloat(), Accents.ads)
                BarRow("Normally", pct(r.favouriteNormally), r.favouriteNormally.toFloat(), Color(0xFF9E9E9E))
                if (r.streaks >= 3 && r.ratio >= 1.3) {
                    Text(
                        "Looks like retention rescue: it reaches for your favourites when you're losing interest.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
    }

    if (report.depth.isNotEmpty() || report.ads != null) {
        item {
            SectionCard("Deeper into a session", "How the feed changes the longer you scroll", accent = Accents.media) {
                report.depth.forEach { d ->
                    SubHeader("${d.label} (${d.reels})")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniStat(if (d.adRate > 0) "1 in ${(1 / d.adRate).roundToInt()}" else "none", "ads", Modifier.weight(1f), Accents.ads)
                        MiniStat(pct(d.newCreatorShare), "new creators", Modifier.weight(1f), Accents.follow)
                        MiniStat(pct(d.favouriteTopicShare), "favourite topics", Modifier.weight(1f), Accents.screen)
                    }
                }
                report.ads?.let { a ->
                    SubHeader("Ads")
                    Text(
                        listOfNotNull(
                            a.oneAdEvery?.let { "About 1 ad every $it reels" },
                            a.medianGap?.let { "usually ${it.roundToInt()} reels apart" },
                        ).joinToString(", ").ifEmpty { "No ads seen." },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    a.adSoonAfterSignal?.let { soon ->
                        BarRow("Ad within 3 reels of you showing interest", pct(soon), soon.toFloat(), Accents.ads)
                        BarRow("Ad within 3 reels, normally", pct(a.adSoonNormally), a.adSoonNormally.toFloat(), Color(0xFF9E9E9E))
                    }
                }
            }
        }
    }

    if (report.picture.isNotEmpty()) {
        item {
            SectionCard("Its picture of you", "Share of your feed vs share of your watch time, by topic", accent = Accents.camera) {
                val over = report.picture.filter { it.gap >= 0.05 }.take(4)
                val under = report.picture.filter { it.gap <= -0.05 }.take(4)
                if (over.isNotEmpty()) {
                    SubHeader("Pushed more than you watch")
                    over.forEach { BarRow(it.topic, "feed ${pct(it.feedShare)} · you ${pct(it.attentionShare)}", it.feedShare.toFloat(), TopicColors.of(it.topic)) }
                }
                if (under.isNotEmpty()) {
                    SubHeader("You watch more than it serves")
                    under.forEach { BarRow(it.topic, "feed ${pct(it.feedShare)} · you ${pct(it.attentionShare)}", it.attentionShare.toFloat(), TopicColors.of(it.topic)) }
                }
                if (over.isEmpty() && under.isEmpty()) EmptyHint("Your feed matches what you watch quite closely.")
            }
        }
    }

    if (report.diversity.isNotEmpty() || report.explore.isNotEmpty()) {
        item {
            SectionCard("Variety", "How spread out your feed is, and how much is new to you", accent = Accents.follow) {
                report.diversity.forEach { d ->
                    BarRow(
                        "${d.day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())} · variety",
                        "top 3 topics ${pct(d.top3Share)}",
                        d.diversity.toFloat(),
                        Accents.follow,
                    )
                }
                if (report.explore.isNotEmpty()) {
                    SubHeader("New creators each day")
                    report.explore.forEach { e ->
                        BarRow(
                            e.day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                            "${pct(e.newCreatorShare)} new · ${pct(e.newTopicShare)} outside your top topics",
                            e.newCreatorShare.toFloat(),
                            Accents.media,
                        )
                    }
                }
            }
        }
    }

    if (report.pushed.isNotEmpty()) {
        item {
            SectionCard("Creators it keeps pushing", "Shown 3+ times, skipped 80%+ of the time", accent = Accents.ads) {
                report.pushed.forEach {
                    ItemRow(it.creator, creatorLabel(it.creator), "shown ${it.shown}×", "${pct(it.skipRate)} skipped")
                }
            }
        }
    }

    item { WellbeingCard(wellbeing) }

    feedPatterns(patterns)

    item {
        Text(
            "These are patterns in what $appName showed you and how it changed after what you did. " +
                "They're strong hints about how the algorithm treats you, not proof.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun WellbeingCard(w: WellbeingUiState) {
    if (w.nudgesShown == 0 && w.intentions.isEmpty() && w.moodCounts == Triple(0, 0, 0)) return
    SectionCard("You and your limits", "7 days", accent = Accents.follow) {
        if (w.nudgesShown > 0) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniStat("${w.nudgesShown}", "pauses shown", Modifier.weight(1f), Accents.screen)
                MiniStat("${w.nudgesClosed}", "you closed", Modifier.weight(1f), Accents.follow)
                MiniStat("${w.zombieNudges}", "zombie nudges", Modifier.weight(1f), Accents.ads)
            }
        }
        val (better, same, worse) = w.moodCounts
        if (better + same + worse > 0) {
            SubHeader("How you felt after sessions")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniStat("$better", "🙂 better", Modifier.weight(1f), Color(0xFF43A047))
                MiniStat("$same", "😐 same", Modifier.weight(1f), Color(0xFF9E9E9E))
                MiniStat("$worse", "🙁 worse", Modifier.weight(1f), Color(0xFFE53935))
            }
            w.moodByTopic.take(5).forEach { t ->
                val face = when {
                    t.avgMood > 0.3 -> "🙂"
                    t.avgMood < -0.3 -> "🙁"
                    else -> "😐"
                }
                BarRow("$face ${t.topic}", "${t.sessions} sessions", ((t.avgMood + 1) / 2).toFloat(), TopicColors.of(t.topic))
            }
        }
        if (w.intentions.isNotEmpty()) {
            SubHeader("Why you opened it vs how long you stayed")
            val max = w.intentions.maxOf { it.avgMs }.coerceAtLeast(1)
            w.intentions.forEach {
                BarRow(it.intention, "avg ${formatDuration(it.avgMs)} · ${it.sessions}×", it.avgMs.toFloat() / max, Accents.screen)
            }
        }
        if (w.intentions.isEmpty() && SessionNote.INTENTIONS.isNotEmpty()) {
            Text(
                "Turn on the intention prompt in Settings → Limits to see why you open Reels.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
