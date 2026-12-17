package com.nextqubit.nexiris.reels

import com.nextqubit.nexiris.data.ReelView
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** One sitting in a short-video feed: reels with no gap longer than [FeedAnalyzer.SESSION_GAP_MS]. */
data class FeedSession(
    val surface: String,
    val startedAt: Long,
    val endedAt: Long,
    val reels: Int,
    val totalMs: Long,
    val lateNight: Boolean,
    val rabbitHole: Boolean,
)

/**
 * How the feed reacted after you lingered on a topic: of the next reels in that sitting,
 * what share were the same topic ([afterShare]) compared with that topic's usual share
 * ([baselineShare]), and how many swipes until the first one ([avgReelsToRepeat]).
 */
data class TopicLearning(
    val topic: String,
    val lingers: Int,
    val baselineShare: Double,
    val afterShare: Double,
    val avgReelsToRepeat: Double?,
) {
    val lift: Double get() = if (baselineShare > 0) afterShare / baselineShare else 0.0
}

data class TopicSkips(val topic: String, val reels: Int, val skipRate: Double, val avgDwellMs: Long)

data class DayTopic(val day: LocalDate, val topic: String, val share: Double, val reels: Int)

data class FeedInsights(
    val sessions: List<FeedSession> = emptyList(),
    val skipRate: Double = 0.0,
    val skipsByTopic: List<TopicSkips> = emptyList(),
    val learning: List<TopicLearning> = emptyList(),
    val topTopicByDay: List<DayTopic> = emptyList(),
) {
    val longestSession: FeedSession? get() = sessions.maxByOrNull { it.totalMs }
    val lateNightSessions: Int get() = sessions.count { it.lateNight }
    val rabbitHoles: Int get() = sessions.count { it.rabbitHole }
    val avgSessionMs: Long get() = if (sessions.isEmpty()) 0 else sessions.sumOf { it.totalMs } / sessions.size
}

/**
 * Turns the raw list of reels into patterns. Everything here is a plain function of the data,
 * so it runs in unit tests and the numbers can be checked by hand.
 */
object FeedAnalyzer {
    const val SESSION_GAP_MS = 3 * 60_000L
    const val SKIP_MS = 2_000L
    const val LINGER_MIN_MS = 12_000L
    const val WINDOW = 20
    private const val MIN_WINDOW = 5
    private const val RABBIT_HOLE_MS = 20 * 60_000L
    private const val RABBIT_HOLE_REELS = 60

    fun analyze(views: List<ReelView>, zone: ZoneId = ZoneId.systemDefault()): FeedInsights {
        if (views.isEmpty()) return FeedInsights()
        val sorted = views.sortedBy { it.startedAt }
        val sessions = sessionsOf(sorted)
        val organic = sorted.filter { !it.isAd }

        return FeedInsights(
            sessions = sessions.map { it.toSession(zone) },
            skipRate = if (organic.isEmpty()) 0.0 else organic.count { it.dwellMs < SKIP_MS }.toDouble() / organic.size,
            skipsByTopic = skipsByTopic(organic),
            learning = learning(sessions, organic),
            topTopicByDay = topTopicByDay(organic, zone),
        )
    }

    /** Splits into sittings: same app, and no gap longer than [SESSION_GAP_MS] between reels. */
    internal fun sessionsOf(sorted: List<ReelView>): List<List<ReelView>> {
        val out = mutableListOf<MutableList<ReelView>>()
        for (v in sorted) {
            val current = out.lastOrNull()
            val last = current?.last()
            if (last != null && last.packageName == v.packageName && v.startedAt - last.endedAt <= SESSION_GAP_MS) {
                current += v
            } else {
                out += mutableListOf(v)
            }
        }
        return out
    }

    private fun List<ReelView>.toSession(zone: ZoneId): FeedSession {
        val start = first().startedAt
        val end = last().endedAt
        val hour = Instant.ofEpochMilli(start).atZone(zone).hour
        val total = sumOf { it.dwellMs }
        return FeedSession(
            surface = first().surface,
            startedAt = start,
            endedAt = end,
            reels = size,
            totalMs = total,
            lateNight = hour >= 23 || hour < 5,
            rabbitHole = total >= RABBIT_HOLE_MS || size >= RABBIT_HOLE_REELS,
        )
    }

    private fun skipsByTopic(organic: List<ReelView>): List<TopicSkips> =
        organic.groupBy { it.topic }
            .filter { it.value.size >= 3 }
            .map { (topic, list) ->
                TopicSkips(
                    topic = topic,
                    reels = list.size,
                    skipRate = list.count { it.dwellMs < SKIP_MS }.toDouble() / list.size,
                    avgDwellMs = list.sumOf { it.dwellMs } / list.size,
                )
            }
            .sortedByDescending { it.skipRate }

    /**
     * A "signal" is a reel you stayed on at least twice as long as your typical reel in that app
     * (and at least [LINGER_MIN_MS]), or engaged with: liked, saved, opened comments, opened the
     * share sheet, or swiped back to. For each one we look at the next [WINDOW] organic reels in
     * the same sitting. "Other" is left out: it says nothing about what the feed learned.
     */
    internal fun learning(sessions: List<List<ReelView>>, organic: List<ReelView>): List<TopicLearning> {
        if (organic.isEmpty()) return emptyList()
        val baseline = organic.groupingBy { it.topic }.eachCount().mapValues { it.value.toDouble() / organic.size }
        val medianByApp = organic.groupBy { it.packageName }.mapValues { (_, l) -> median(l.map { it.dwellMs }) }

        data class Hit(val afterShare: Double, val reelsToRepeat: Int?)
        val hits = mutableMapOf<String, MutableList<Hit>>()

        for (session in sessions) {
            val reels = session.filter { !it.isAd }
            reels.forEachIndexed { i, v ->
                if (v.topic == TopicClassifier.OTHER) return@forEachIndexed
                val threshold = maxOf(2 * (medianByApp[v.packageName] ?: 0L), LINGER_MIN_MS)
                if (v.dwellMs < threshold && !v.engaged) return@forEachIndexed
                val window = reels.drop(i + 1).take(WINDOW)
                if (window.size < MIN_WINDOW) return@forEachIndexed
                val same = window.count { it.topic == v.topic }
                val first = window.indexOfFirst { it.topic == v.topic }.takeIf { it >= 0 }?.plus(1)
                hits.getOrPut(v.topic) { mutableListOf() } += Hit(same.toDouble() / window.size, first)
            }
        }

        return hits.map { (topic, list) ->
            val repeats = list.mapNotNull { it.reelsToRepeat }
            TopicLearning(
                topic = topic,
                lingers = list.size,
                baselineShare = baseline[topic] ?: 0.0,
                afterShare = list.map { it.afterShare }.average(),
                avgReelsToRepeat = if (repeats.isEmpty()) null else repeats.average(),
            )
        }.sortedByDescending { it.lingers }
    }

    private fun topTopicByDay(organic: List<ReelView>, zone: ZoneId): List<DayTopic> =
        organic.groupBy { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() }
            .toSortedMap()
            .mapNotNull { (day, list) ->
                val counts = list.filter { it.topic != TopicClassifier.OTHER }.groupingBy { it.topic }.eachCount()
                val top = counts.maxByOrNull { it.value } ?: return@mapNotNull null
                DayTopic(day, top.key, top.value.toDouble() / list.size, list.size)
            }

    private fun median(values: List<Long>): Long {
        if (values.isEmpty()) return 0
        val s = values.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
    }
}
