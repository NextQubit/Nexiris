package com.nextqubit.nexiris.reels

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReelTrackerTest {
    private var n = 0
    private val tracker = ReelTracker(newId = { "v${n++}" })

    private fun reel(creator: String, caption: String = "caption of $creator") =
        ReelFrame("Instagram Reels", creator, caption, null, emptyList(), null, null)

    private val ig = "com.instagram.android"

    @Test fun consecutiveReelsAreSeparateViews() {
        tracker.onFrame(ig, reel("a"), 0)
        val saved = tracker.onFrame(ig, reel("b"), 5_000)
        assertEquals(1, saved.size)
        assertEquals("v0", saved[0].id)
        assertEquals(5_000, saved[0].dwellMs)
    }

    @Test fun commentsSheetKeepsTheReelOpenAndCountsOnce() {
        tracker.onFrame(ig, reel("a"), 0)
        tracker.onOverlay(Overlay.COMMENTS) // reel hidden under the sheet: no close
        tracker.onFrame(ig, reel("a"), 20_000) // sheet closed, same reel
        val saved = tracker.onFrame(ig, reel("b"), 30_000)
        assertEquals(1, saved.size)
        assertEquals(30_000, saved[0].dwellMs)
        assertTrue(saved[0].commentsOpened)
    }

    @Test fun quickTripAwayResumesTheSameView() {
        tracker.onFrame(ig, reel("a"), 0)
        val first = tracker.onLeave(10_000) // e.g. opened a DM
        tracker.onFrame(ig, reel("a"), 25_000) // back within a minute
        val second = tracker.onLeave(30_000)
        assertEquals(first[0].id, second[0].id) // same row, updated
        assertEquals(15_000, second[0].dwellMs) // 10 s + 5 s; the 15 s away doesn't count
        assertFalse(second[0].swipedBack)
    }

    @Test fun swipingBackMarksTheOlderReelOnly() {
        tracker.onFrame(ig, reel("older"), 0)
        tracker.onFrame(ig, reel("newer"), 5_000)
        val leavingNewer = tracker.onFrame(ig, reel("older"), 8_000) // swipe back
        assertFalse(leavingNewer.single().swipedBack)
        val leavingOlder = tracker.onFrame(ig, reel("newer"), 12_000) // forward again
        assertTrue(leavingOlder.single().swipedBack)
        assertEquals("v0", leavingOlder.single().id)
        assertEquals(9_000, leavingOlder.single().dwellMs) // 5 s + 4 s
        val leavingNewerAgain = tracker.onLeave(15_000)
        assertEquals("v1", leavingNewerAgain.single().id)
        assertFalse(leavingNewerAgain.single().swipedBack)
    }

    @Test fun afterAMinuteItIsANewView() {
        tracker.onFrame(ig, reel("a"), 0)
        tracker.onLeave(5_000)
        tracker.onFrame(ig, reel("a"), 5_000 + ReelTracker.RESUME_MS + 1)
        val saved = tracker.onLeave(5_000 + ReelTracker.RESUME_MS + 3_000)
        assertEquals("v1", saved.single().id)
    }

    @Test fun flicksAreNotSaved() {
        tracker.onFrame(ig, reel("a"), 0)
        assertTrue(tracker.onFrame(ig, reel("b"), 100).isEmpty())
    }
}
