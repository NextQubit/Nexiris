package com.nextqubit.nexiris.reels

import com.nextqubit.nexiris.data.ReelView
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.ln
import kotlin.math.roundToInt

/** How much a kind of action pulls its topic into the next reels. */
data class SignalResponse(val signal: String, val count: Int, val afterShare: Double, val baselineShare: Double) {
    val lift: Double get() = if (baselineShare > 0) afterShare / baselineShare else 0.0
    val confident: Boolean get() = count >= 3
}

/** Average share of the signalled topic in a window after the signal. */
data class MemoryPoint(val label: String, val share: Double, val samples: Int)

/** After a streak of skips: how often the next reel is one of your favourites, vs normally. */
data class RetentionRescue(val streaks: Int, val favouriteAfter: Double, val favouriteNormally: Double) {
    val ratio: Double get() = if (favouriteNormally > 0) favouriteAfter / favouriteNormally else 0.0
}

/** Feed make-up at a depth into a session (reel 1–20, 21–50, 51+). */
data class DepthBucket(val label: String, val reels: Int, val adRate: Double, val newCreatorShare: Double, val favouriteTopicShare: Double)

data class AdTiming(val ads: Int, val reels: Int, val medianGap: Double?, val adSoonAfterSignal: Double?, val adSoonNormally: Double) {
    val oneAdEvery: Int? get() = if (ads == 0) null else (reels.toDouble() / ads).roundToInt().coerceAtLeast(1)
}

data class ExploreDay(val day: LocalDate, val reels: Int, val newCreatorShare: Double, val newTopicShare: Double)

/** [diversity] 0 = one topic only, 1 = evenly spread across all topics. */
data class DiversityDay(val day: LocalDate, val reels: Int, val diversity: Double, val top3Share: Double)

data class PushedCreator(val creator: String, val shown: Int, val skipRate: Double)

/** What the feed serves (share of reels) vs where your attention goes (share of watch time). */
data class TopicGap(val topic: String, val feedShare: Double, val attentionShare: Double) {
    val gap: Double get() = feedShare - attentionShare
}

data class AlgorithmReport(
    val reels: Int = 0,
    val days: Int = 0,
    val signals: List<SignalResponse> = emptyList(),
    val memory: List<MemoryPoint> = emptyList(),
    val memoryBaseline: Double = 0.0,
    val rescue: RetentionRescue? = null,
    val depth: List<DepthBucket> = emptyList(),
    val ads: AdTiming? = null,
    val explore: List<ExploreDay> = emptyList(),
    val diversity: List<DiversityDay> = emptyList(),
    val pushed: List<PushedCreator> = emptyList(),
    val picture: List<TopicGap> = emptyList(),
    val headlines: List<String> = emptyList(),
) {
    val enoughData: Boolean get() = reels >= AlgorithmAnalyzer.MIN_REELS
}

/**
 * Observes how a feed responds to you. We can't see the algorithm, only what it serves and how
 * that changes after what you do, so every number here is a pattern, not proof.
 * Pure functions over one app's reels; unit-tested.
 */
object AlgorithmAnalyzer {
    const val MIN_REELS = 40
    private const val WINDOW = 20
    private const val MIN_WINDOW = 5
    private const val SKIP_MS = 2_000L
    private const val RESCUE_STREAK = 4
    private const val OTHER = TopicClassifier.OTHER

    const val LIKED = "Liking"
    const val SAVED = "Saving"
    const val COMMENTS = "Opening comments"
    const val SHARED = "Sharing"
    const val SWIPED_BACK = "Swiping back"
    const val LINGERED = "Lingering"

    fun analyze(views: List<ReelView>, zone: ZoneId = ZoneId.systemDefault()): AlgorithmReport {
        val all = views.sortedBy { it.startedAt }
        val organic = all.filter { !it.isAd }
        if (organic.isEmpty()) return AlgorithmReport()

        val sessions = FeedAnalyzer.sessionsOf(all)
        val baseline = topicShares(organic)
        val attention = attentionShares(organic)
        val favouriteTopics = attention.filterKeys { it != OTHER }.entries.sortedByDescending { it.value }.take(3).map { it.key }.toSet()
        val favouriteCreators = organic.filter { it.creator != null }.groupBy { it.creator!! }
            .mapValues { (_, l) -> l.sumOf { it.dwellMs } }.entries.sortedByDescending { it.value }.take(5).map { it.key }.toSet()
        fun isFavourite(v: ReelView) = v.topic in favouriteTopics || v.creator in favouriteCreators

        val signalEvents = signalEvents(sessions, organic)

        val report = AlgorithmReport(
            reels = organic.size,
            days = organic.map { day(it, zone) }.distinct().size,
            signals = signalResponses(signalEvents, sessions, baseline),
            memory = memory(signalEvents, sessions, organic, zone),
            memoryBaseline = signalEvents.map { baseline[it.reel.topic] ?: 0.0 }.average().takeIf { !it.isNaN() } ?: 0.0,
            rescue = rescue(sessions, organic, ::isFavourite),
            depth = depth(sessions, favouriteTopics),
            ads = adTiming(sessions, signalEvents, all),
            explore = explore(organic, attention, zone),
            diversity = diversity(organic, zone),
            pushed = pushed(organic),
            picture = picture(organic),
        )
        return report.copy(headlines = headlines(report))
    }

    // ---- signals ------------------------------------------------------------------------------

    internal data class SignalEvent(val reel: ReelView, val kinds: List<String>, val sessionIndex: Int, val indexInSession: Int)

    /** Every organic, topic-known reel you engaged with or lingered on, with what you did. */
    internal fun signalEvents(sessions: List<List<ReelView>>, organic: List<ReelView>): List<SignalEvent> {
        val medianByApp = organic.groupBy { it.packageName }.mapValues { (_, l) -> median(l.map { it.dwellMs }) }
        val out = mutableListOf<SignalEvent>()
        sessions.forEachIndexed { s, session ->
            session.filter { !it.isAd }.forEachIndexed { i, v ->
                if (v.topic == OTHER) return@forEachIndexed
                val kinds = buildList {
                    if (v.liked) add(LIKED)
                    if (v.saved) add(SAVED)
                    if (v.commentsOpened) add(COMMENTS)
                    if (v.shareOpened) add(SHARED)
                    if (v.swipedBack) add(SWIPED_BACK)
                    val threshold = maxOf(2 * (medianByApp[v.packageName] ?: 0L), FeedAnalyzer.LINGER_MIN_MS)
                    if (v.dwellMs >= threshold) add(LINGERED)
                }
                if (kinds.isNotEmpty()) out += SignalEvent(v, kinds, s, i)
            }
        }
        return out
    }

    private fun after(sessions: List<List<ReelView>>, e: SignalEvent): List<ReelView> =
        sessions[e.sessionIndex].filter { !it.isAd }.drop(e.indexInSession + 1).take(WINDOW)

    /**
     * For each kind of action: of the next [WINDOW] organic reels in that sitting, the share with the
     * same topic, against that topic's usual share. One reel can carry several kinds (liked + lingered).
     */
    private fun signalResponses(
        events: List<SignalEvent>,
        sessions: List<List<ReelView>>,
        baseline: Map<String, Double>,
    ): List<SignalResponse> {
        class Acc(var n: Int = 0, var after: Double = 0.0, var base: Double = 0.0)
        val acc = LinkedHashMap<String, Acc>()
        for (e in events) {
            val window = after(sessions, e)
            if (window.size < MIN_WINDOW) continue
            val share = window.count { it.topic == e.reel.topic }.toDouble() / window.size
            val b = baseline[e.reel.topic] ?: 0.0
            for (k in e.kinds) {
                val a = acc.getOrPut(k) { Acc() }
                a.n++
                a.after += share
                a.base += b
            }
        }
        return acc.map { (k, a) -> SignalResponse(k, a.n, a.after / a.n, a.base / a.n) }
            .sortedWith(compareByDescending<SignalResponse> { it.confident }.thenByDescending { it.lift })
    }

    // ---- the rest ------------------------------------------------------------------------------

    private fun memory(events: List<SignalEvent>, sessions: List<List<ReelView>>, organic: List<ReelView>, zone: ZoneId): List<MemoryPoint> {
        val position = organic.withIndex().associate { it.value.id to it.index }
        val buckets = linkedMapOf("Next 1–5" to mutableListOf<Double>(), "6–20" to mutableListOf(), "21–50" to mutableListOf(),
            "Next session" to mutableListOf(), "Next day" to mutableListOf())
        fun shareOf(list: List<ReelView>, topic: String) = list.count { it.topic == topic }.toDouble() / list.size

        for (e in events) {
            val p = position[e.reel.id] ?: continue
            val topic = e.reel.topic
            val same = e.reel.packageName
            val next = organic.drop(p + 1).filter { it.packageName == same }
            next.take(5).takeIf { it.size >= 3 }?.let { buckets.getValue("Next 1–5") += shareOf(it, topic) }
            next.drop(5).take(15).takeIf { it.size >= 5 }?.let { buckets.getValue("6–20") += shareOf(it, topic) }
            next.drop(20).take(30).takeIf { it.size >= 10 }?.let { buckets.getValue("21–50") += shareOf(it, topic) }
            sessions.drop(e.sessionIndex + 1).firstOrNull { s -> s.any { it.packageName == same } }
                ?.filter { !it.isAd }?.take(WINDOW)?.takeIf { it.size >= MIN_WINDOW }
                ?.let { buckets.getValue("Next session") += shareOf(it, topic) }
            val nextDay = day(e.reel, zone).plusDays(1)
            next.filter { day(it, zone) == nextDay }.take(30).takeIf { it.size >= 10 }
                ?.let { buckets.getValue("Next day") += shareOf(it, topic) }
        }
        return buckets.map { (label, shares) -> MemoryPoint(label, if (shares.isEmpty()) 0.0 else shares.average(), shares.size) }
    }

    private fun rescue(sessions: List<List<ReelView>>, organic: List<ReelView>, isFavourite: (ReelView) -> Boolean): RetentionRescue? {
        var streaks = 0
        var hits = 0
        for (session in sessions) {
            val reels = session.filter { !it.isAd }
            var run = 0
            for (i in reels.indices) {
                if (reels[i].dwellMs < SKIP_MS) {
                    run++
                    continue
                }
                if (run >= RESCUE_STREAK) {
                    streaks++
                    if (isFavourite(reels[i])) hits++
                }
                run = 0
            }
        }
        if (streaks == 0) return null
        return RetentionRescue(streaks, hits.toDouble() / streaks, organic.count(isFavourite).toDouble() / organic.size)
    }

    private fun depth(sessions: List<List<ReelView>>, favouriteTopics: Set<String>): List<DepthBucket> {
        val seenCreators = HashSet<String>()
        val rows = mutableListOf<Pair<Int, ReelView>>() // (bucket, reel) with "new creator" decided in time order
        val isNew = HashMap<String, Boolean>()
        for (session in sessions) {
            session.forEachIndexed { i, v ->
                val bucket = when { i < 20 -> 0; i < 50 -> 1; else -> 2 }
                rows += bucket to v
                if (!v.isAd && v.creator != null) isNew[v.id] = seenCreators.add(v.creator)
            }
        }
        val labels = listOf("Reels 1–20", "21–50", "51+")
        return (0..2).mapNotNull { b ->
            val inBucket = rows.filter { it.first == b }.map { it.second }
            if (inBucket.size < 10) return@mapNotNull null
            val org = inBucket.filter { !it.isAd }
            DepthBucket(
                label = labels[b],
                reels = inBucket.size,
                adRate = inBucket.count { it.isAd }.toDouble() / inBucket.size,
                newCreatorShare = if (org.isEmpty()) 0.0 else org.count { isNew[it.id] == true }.toDouble() / org.size,
                favouriteTopicShare = if (org.isEmpty()) 0.0 else org.count { it.topic in favouriteTopics }.toDouble() / org.size,
            )
        }
    }

    private fun adTiming(sessions: List<List<ReelView>>, events: List<SignalEvent>, all: List<ReelView>): AdTiming? {
        val ads = all.count { it.isAd }
        if (all.isEmpty()) return null
        val gaps = mutableListOf<Int>()
        var soonAfterAny = 0
        var organicCount = 0
        for (session in sessions) {
            var last = -1
            session.forEachIndexed { i, v ->
                if (v.isAd) {
                    if (last >= 0) gaps += i - last
                    last = i
                } else {
                    organicCount++
                    if (session.drop(i + 1).take(3).any { it.isAd }) soonAfterAny++
                }
            }
        }
        val signalIds = events.map { it.reel.id }.toSet()
        var signalled = 0
        var soonAfterSignal = 0
        for (session in sessions) {
            session.forEachIndexed { i, v ->
                if (v.id in signalIds) {
                    signalled++
                    if (session.drop(i + 1).take(3).any { it.isAd }) soonAfterSignal++
                }
            }
        }
        return AdTiming(
            ads = ads,
            reels = all.size,
            medianGap = if (gaps.isEmpty()) null else median(gaps.map { it.toLong() }).toDouble(),
            adSoonAfterSignal = if (signalled < 3) null else soonAfterSignal.toDouble() / signalled,
            adSoonNormally = if (organicCount == 0) 0.0 else soonAfterAny.toDouble() / organicCount,
        )
    }

    private fun explore(organic: List<ReelView>, attention: Map<String, Double>, zone: ZoneId): List<ExploreDay> {
        val top5 = attention.filterKeys { it != OTHER }.entries.sortedByDescending { it.value }.take(5).map { it.key }.toSet()
        val seen = HashSet<String>()
        val newCreator = organic.associate { v -> v.id to (v.creator != null && seen.add(v.creator)) }
        return organic.groupBy { day(it, zone) }.toSortedMap().map { (d, list) ->
            val known = list.filter { it.topic != OTHER }
            ExploreDay(
                day = d,
                reels = list.size,
                newCreatorShare = list.count { newCreator[it.id] == true }.toDouble() / list.size,
                newTopicShare = if (known.isEmpty()) 0.0 else known.count { it.topic !in top5 }.toDouble() / known.size,
            )
        }
    }

    private fun diversity(organic: List<ReelView>, zone: ZoneId): List<DiversityDay> {
        val maxEntropy = ln(TopicClassifier.names.size.toDouble())
        return organic.groupBy { day(it, zone) }.toSortedMap().mapNotNull { (d, list) ->
            val known = list.filter { it.topic != OTHER }
            if (known.size < 10) return@mapNotNull null
            val shares = known.groupingBy { it.topic }.eachCount().values.map { it.toDouble() / known.size }
            val entropy = -shares.sumOf { it * ln(it) }
            DiversityDay(d, known.size, (entropy / maxEntropy).coerceIn(0.0, 1.0), shares.sortedDescending().take(3).sum())
        }
    }

    private fun pushed(organic: List<ReelView>): List<PushedCreator> =
        organic.filter { it.creator != null }.groupBy { it.creator!! }
            .map { (c, l) -> PushedCreator(c, l.size, l.count { it.dwellMs < SKIP_MS }.toDouble() / l.size) }
            .filter { it.shown >= 3 && it.skipRate >= 0.8 }
            .sortedByDescending { it.shown }
            .take(8)

    private fun picture(organic: List<ReelView>): List<TopicGap> {
        val known = organic.filter { it.topic != OTHER }
        if (known.isEmpty()) return emptyList()
        val feed = topicShares(known)
        val att = attentionShares(known)
        return feed.keys.map { TopicGap(it, feed[it] ?: 0.0, att[it] ?: 0.0) }.sortedByDescending { kotlin.math.abs(it.gap) }
    }

    private fun headlines(r: AlgorithmReport): List<String> {
        if (!r.enoughData) return emptyList()
        val out = mutableListOf<String>()
        r.signals.firstOrNull { it.confident && it.lift >= 1.3 }?.let {
            out += "Responds most to ${it.signal.lowercase()}: that topic shows up %.1f× more in your next reels".format(it.lift)
        }
        r.rescue?.takeIf { it.streaks >= 3 && it.ratio >= 1.3 }?.let {
            out += "After a run of skips, your next reel is a favourite %.1f× more often than usual".format(it.ratio)
        }
        r.ads?.oneAdEvery?.let { every ->
            val deep = r.depth.lastOrNull()
            val first = r.depth.firstOrNull()
            val rising = deep != null && first != null && deep !== first && deep.adRate > first.adRate * 1.3 && deep.adRate > 0
            out += if (rising) "About 1 ad every $every reels, rising to 1 in ${(1 / deep!!.adRate).roundToInt()} deep into a session"
            else "About 1 ad every $every reels"
        }
        r.picture.firstOrNull { it.gap >= 0.05 }?.let {
            out += "Shows you more ${it.topic} than you watch (${pct(it.feedShare)} of feed, ${pct(it.attentionShare)} of your time)"
        }
        if (r.diversity.size >= 3) {
            val first = r.diversity.first().top3Share
            val last = r.diversity.last().top3Share
            if (last - first >= 0.1) out += "Your feed is narrowing: top 3 topics went from ${pct(first)} to ${pct(last)}"
        }
        return out.take(4)
    }

    // ---- helpers -------------------------------------------------------------------------------

    private fun pct(x: Double) = "${(x * 100).roundToInt()}%"

    private fun day(v: ReelView, zone: ZoneId): LocalDate = Instant.ofEpochMilli(v.startedAt).atZone(zone).toLocalDate()

    private fun topicShares(list: List<ReelView>): Map<String, Double> =
        list.groupingBy { it.topic }.eachCount().mapValues { it.value.toDouble() / list.size }

    private fun attentionShares(list: List<ReelView>): Map<String, Double> {
        val total = list.sumOf { it.dwellMs }.coerceAtLeast(1)
        return list.groupBy { it.topic }.mapValues { (_, l) -> l.sumOf { it.dwellMs }.toDouble() / total }
    }

    private fun median(values: List<Long>): Long {
        if (values.isEmpty()) return 0
        val s = values.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
    }
}
