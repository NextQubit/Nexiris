package com.nextqubit.nexiris.reels

import com.nextqubit.nexiris.data.ReelView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class AlgorithmAnalyzerTest {
    private val zone = ZoneOffset.UTC
    private var t = LocalDateTime.of(2026, 12, 17, 9, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private var id = 0

    /** Appends one reel right after the previous one (same session). */
    private fun r(
        topic: String,
        dwell: Long = 4_000,
        creator: String = "c_$topic",
        ad: Boolean = false,
        liked: Boolean = false,
        comments: Boolean = false,
    ): ReelView {
        val v = ReelView(
            id = "r${id++}", packageName = "ig", surface = "Instagram Reels", creator = creator, caption = null,
            audio = null, hashtags = "", topic = topic, isAd = ad, adLabel = null, adCta = null,
            adFormat = null, adCategory = null, startedAt = t, endedAt = t + dwell, dwellMs = dwell,
            liked = liked, commentsOpened = comments,
        )
        t += dwell
        return v
    }

    @Test fun likesPullTheirTopicInMoreThanLingering() {
        val views = buildList {
            repeat(10) { add(r("Food")) }
            // A like on cricket: the next 10 reels are half cricket.
            add(r("Cricket & sports", liked = true))
            repeat(5) { add(r("Cricket & sports")); add(r("Food")) }
            // Three more likes with the same effect, so the result is "confident".
            repeat(3) {
                add(r("Cricket & sports", liked = true))
                repeat(5) { add(r("Cricket & sports")); add(r("Food")) }
            }
            // A long linger on Travel that the feed ignores.
            add(r("Travel & nature", dwell = 40_000))
            repeat(10) { add(r("Food")) }
        }
        val report = AlgorithmAnalyzer.analyze(views, zone)
        val liking = report.signals.first { it.signal == AlgorithmAnalyzer.LIKED }
        val lingering = report.signals.first { it.signal == AlgorithmAnalyzer.LINGERED }
        assertTrue(liking.confident)
        assertTrue(liking.lift > 1.0)
        assertEquals(0.0, lingering.afterShare, 1e-9) // travel never came back
        assertEquals(AlgorithmAnalyzer.LIKED, report.signals.first().signal)
    }

    @Test fun retentionRescueAfterSkipStreaks() {
        val views = buildList {
            // What you actually watch: your favourites.
            repeat(20) { add(r("Cars & bikes", dwell = 20_000, creator = "fav")) }
            repeat(20) { add(r("Food", dwell = 20_000)) }
            repeat(20) { add(r("Gaming", dwell = 20_000)) }
            repeat(3) {
                repeat(4) { add(r("News & politics", dwell = 1_000, creator = "n$id")) } // skip ×4
                add(r("Cars & bikes", dwell = 15_000, creator = "fav")) // ...and here's a favourite
                repeat(10) { add(r("News & politics", dwell = 5_000, creator = "n$id")) }
            }
        }
        val rescue = AlgorithmAnalyzer.analyze(views, zone).rescue!!
        assertEquals(3, rescue.streaks)
        assertEquals(1.0, rescue.favouriteAfter, 1e-9)
        assertTrue(rescue.ratio > 1.3)
    }

    @Test fun adCadenceAndPushedCreators() {
        val views = buildList {
            repeat(10) {
                repeat(4) { add(r("Food", creator = "chef")) }
                add(r("Fashion & beauty", ad = true, creator = "brand"))
            }
            repeat(4) { add(r("Comedy & memes", dwell = 800, creator = "meme_page")) } // always skipped
        }
        val report = AlgorithmAnalyzer.analyze(views, zone)
        val ads = report.ads!!
        assertEquals(10, ads.ads)
        assertEquals(5.0, ads.medianGap!!, 1e-9)
        assertEquals("meme_page", report.pushed.single().creator)
    }

    @Test fun pictureShowsWhatIsServedVsWatched() {
        val views = buildList {
            repeat(30) { add(r("Fashion & beauty", dwell = 1_000)) } // served a lot, barely watched
            repeat(20) { add(r("Cars & bikes", dwell = 30_000)) } // served less, watched a lot
        }
        val report = AlgorithmAnalyzer.analyze(views, zone)
        val fashion = report.picture.first { it.topic == "Fashion & beauty" }
        assertEquals(0.6, fashion.feedShare, 1e-9)
        assertTrue(fashion.attentionShare < 0.1)
        assertTrue(report.headlines.any { it.contains("Fashion & beauty") })
    }

    @Test fun notEnoughDataMeansNoHeadlines() {
        val views = List(10) { r("Food") }
        assertTrue(AlgorithmAnalyzer.analyze(views, zone).headlines.isEmpty())
    }
}
