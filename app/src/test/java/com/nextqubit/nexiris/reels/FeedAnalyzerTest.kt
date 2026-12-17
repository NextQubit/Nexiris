package com.nextqubit.nexiris.reels

import com.nextqubit.nexiris.data.ReelView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class FeedAnalyzerTest {
    private val zone: ZoneId = ZoneOffset.UTC
    private var nextId = 0

    /** A run of reels back to back, starting at [startHour], each with the given topic and dwell. */
    private fun run(startHour: Int, vararg reels: Pair<String, Long>, pkg: String = "ig", ad: Boolean = false): List<ReelView> {
        var t = LocalDateTime.of(2026, 12, 16, startHour, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        return reels.map { (topic, dwell) ->
            val v = ReelView(
                id = "r${nextId++}", packageName = pkg, surface = "Instagram Reels", creator = "c", caption = null,
                audio = null, hashtags = "", topic = topic, isAd = ad, adLabel = null, adCta = null, adFormat = null,
                adCategory = null, startedAt = t, endedAt = t + dwell, dwellMs = dwell,
            )
            t += dwell
            v
        }
    }

    private fun repeat(topic: String, dwell: Long, n: Int) = Array(n) { topic to dwell }

    @Test fun sessionsSplitOnGapsAndApps() {
        val a = run(10, *repeat("Food", 5_000, 3))
        val b = run(11, *repeat("Food", 5_000, 2)) // an hour later: new session
        val c = run(11, *repeat("Food", 5_000, 1), pkg = "yt").map { it.copy(startedAt = b.last().endedAt + 1_000, endedAt = b.last().endedAt + 6_000) }
        val insights = FeedAnalyzer.analyze(a + b + c, zone)
        assertEquals(3, insights.sessions.size)
        assertEquals(listOf(3, 2, 1), insights.sessions.map { it.reels })
    }

    @Test fun lateNightAndRabbitHole() {
        val late = run(23, *repeat("Comedy & memes", 25_000, 50)) // ~21 min after 23:00
        val s = FeedAnalyzer.analyze(late, zone).sessions.single()
        assertTrue(s.lateNight)
        assertTrue(s.rabbitHole)
    }

    @Test fun skipRate() {
        val views = run(9, "Food" to 1_000L, "Food" to 1_500L, "Food" to 8_000L, "Food" to 9_000L)
        val insights = FeedAnalyzer.analyze(views, zone)
        assertEquals(0.5, insights.skipRate, 1e-9)
        assertEquals(0.5, insights.skipsByTopic.single().skipRate, 1e-9)
    }

    @Test fun feedLearnsAfterALinger() {
        // Typical reel ~4s. One 40s cricket reel, then the next 20 contain 6 cricket reels.
        val before = run(10, *repeat("Food", 4_000, 30))
        val linger = run(10, "Cricket & sports" to 40_000L).map { it.copy(startedAt = before.last().endedAt, endedAt = before.last().endedAt + 40_000) }
        val afterTopics = listOf("Food", "Food", "Cricket & sports") + List(4) { "Cricket & sports" } + List(12) { "Food" } + "Cricket & sports"
        var t = linger.last().endedAt
        val after = afterTopics.map { topic ->
            run(10, topic to 4_000L).single().copy(startedAt = t, endedAt = t + 4_000).also { t += 4_000 }
        }
        val learning = FeedAnalyzer.analyze(before + linger + after, zone).learning.single()
        assertEquals("Cricket & sports", learning.topic)
        assertEquals(1, learning.lingers)
        assertEquals(6.0 / 20, learning.afterShare, 1e-9)
        assertEquals(3.0, learning.avgReelsToRepeat!!, 1e-9)
        // Cricket is 7 of 51 organic reels overall, so the feed served it ~2.2x more after the linger.
        assertEquals(7.0 / 51, learning.baselineShare, 1e-9)
        assertTrue(learning.lift > 2.0)
    }

    @Test fun otherTopicIsNotCountedAsLearning() {
        val views = run(10, *repeat("Food", 4_000, 10)) + run(10, TopicClassifier.OTHER to 60_000L) +
            run(10, *repeat("Food", 4_000, 10))
        assertTrue(FeedAnalyzer.analyze(views, zone).learning.isEmpty())
    }

    @Test fun aLikeCountsAsASignalEvenWhenQuick() {
        val before = run(10, *repeat("Food", 4_000, 10))
        val liked = run(10, "Gaming" to 3_000L).map { it.copy(startedAt = before.last().endedAt, endedAt = before.last().endedAt + 3_000, liked = true) }
        var t = liked.last().endedAt
        val after = (List(3) { "Gaming" } + List(7) { "Food" }).map { topic ->
            run(10, topic to 4_000L).single().copy(startedAt = t, endedAt = t + 4_000).also { t += 4_000 }
        }
        val learning = FeedAnalyzer.analyze(before + liked + after, zone).learning.single()
        assertEquals("Gaming", learning.topic)
        assertEquals(1.0, learning.avgReelsToRepeat!!, 1e-9)
    }
}
