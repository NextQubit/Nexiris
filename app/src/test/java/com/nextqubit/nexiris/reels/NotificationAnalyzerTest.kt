package com.nextqubit.nexiris.reels

import com.nextqubit.nexiris.data.NotificationRecord
import com.nextqubit.nexiris.data.ReelView
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class NotificationAnalyzerTest {
    private val zone = ZoneOffset.UTC
    private val ig = "com.instagram.android"
    private var id = 0

    private fun at(h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, 17, h, m).toInstant(zone).toEpochMilli()

    private fun n(
        posted: Long,
        channel: String?,
        category: String? = null,
        reason: Int? = null,
        removedAt: Long? = null,
        screenOn: Boolean = true,
        pkg: String = ig,
    ) = NotificationRecord(
        id = "k${id++}|$posted", packageName = pkg, channelId = channel?.lowercase()?.replace(' ', '_'),
        channelName = channel, category = category, postedAt = posted, screenOn = screenOn,
        removedAt = removedAt, removalReason = reason,
    )

    private fun reels(start: Long, count: Int, dwell: Long = 10_000L): List<ReelView> = List(count) { i ->
        val s = start + i * dwell
        ReelView(
            id = "r${id++}", packageName = ig, surface = "Instagram Reels", creator = "c", caption = null,
            audio = null, hashtags = "", topic = "Other", isAd = false, adLabel = null, adCta = null,
            adFormat = null, adCategory = null, startedAt = s, endedAt = s + dwell, dwellMs = dwell,
        )
    }

    @Test fun kindsComeFromChannelAndCategoryOnly() {
        assertEquals(NotificationKind.MESSAGES, NotificationAnalyzer.kindOf(n(0, "Direct messages")))
        assertEquals(NotificationKind.MESSAGES, NotificationAnalyzer.kindOf(n(0, null, category = "msg")))
        assertEquals(NotificationKind.ACTIVITY, NotificationAnalyzer.kindOf(n(0, "Likes")))
        assertEquals(NotificationKind.ACTIVITY, NotificationAnalyzer.kindOf(n(0, "Comments")))
        assertEquals(NotificationKind.SUGGESTIONS, NotificationAnalyzer.kindOf(n(0, "Suggested reels")))
        assertEquals(NotificationKind.SUGGESTIONS, NotificationAnalyzer.kindOf(n(0, "Live videos")))
        assertEquals(NotificationKind.PROMOTIONS, NotificationAnalyzer.kindOf(n(0, "Offers and deals")))
        assertEquals(NotificationKind.OTHER, NotificationAnalyzer.kindOf(n(0, "Miscellaneous")))
    }

    @Test fun tapFollowedByAReelsSessionIsAPullIn() {
        val records = listOf(
            n(at(21), "Suggested reels", reason = NotificationAnalyzer.REASON_CLICK, removedAt = at(21, 1)),
            n(at(22), "Direct messages", reason = NotificationAnalyzer.REASON_CLICK, removedAt = at(22, 0)),
            n(at(23), "Likes", reason = 2, removedAt = at(23, 5)),
        )
        // 30 reels start 30 s after the first tap; nothing follows the message tap.
        val r = NotificationAnalyzer.analyze(records, reels(at(21, 1) + 30_000, 30), days = 1, zone = zone)
        assertEquals(1, r.pullIns)
        assertEquals(300_000L, r.pullInMs)
        val top = r.channels.first()
        assertEquals("Suggested reels", top.channelName)
        assertEquals(300_000L, top.ledToMs)
        assertEquals(1, r.apps.single().swiped)
        assertEquals(2, r.apps.single().tapped)
    }

    @Test fun aReelsSessionLongAfterTheTapIsNotAPullIn() {
        val records = listOf(n(at(9), "Suggested reels", reason = NotificationAnalyzer.REASON_CLICK, removedAt = at(9)))
        val r = NotificationAnalyzer.analyze(records, reels(at(9, 10), 10), days = 1, zone = zone)
        assertEquals(0, r.pullIns)
    }

    @Test fun countsNightScreenOffAndBaitShare() {
        val records = listOf(
            n(at(23, 30), "Suggested reels", screenOn = false),
            n(at(2), "Offers and deals", screenOn = false, pkg = "com.shop"),
            n(at(12), "Direct messages"),
            n(at(13), "Likes"),
        )
        val r = NotificationAnalyzer.analyze(records, emptyList(), days = 2, zone = zone)
        assertEquals(4, r.total)
        assertEquals(2, r.perDay)
        assertEquals(2, r.night)
        assertEquals(2, r.whileScreenOff)
        assertEquals(0.5, r.baitShare, 0.001)
        assertEquals(1, r.byHour[23])
    }
}
