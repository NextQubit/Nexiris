package com.nextqubit.nexiris.control

import org.junit.Assert.assertEquals
import org.junit.Test

class FloatingCounterTest {
    private val ig = "com.instagram.android"

    @Test fun countsDistinctReelsAndTime() {
        val c = FloatingCounter(gapMs = 180_000)
        c.onFrame(ig, "a", "Comedy & memes", 0)
        c.onFrame(ig, "a", "Comedy & memes", 5_000) // same reel, new frame
        val d = c.onFrame(ig, "b", "Ad", 247_000 - 180_000)
        assertEquals(2, d.reels)
        assertEquals("1:07 · 2 reels · Ad", d.text())
    }

    @Test fun newSessionAfterAGapOrAnotherApp() {
        val c = FloatingCounter(gapMs = 180_000)
        c.onFrame(ig, "a", null, 0)
        assertEquals(1, c.onFrame(ig, "b", null, 200_000).reels) // gap > 3 min
        assertEquals(1, c.onFrame("com.google.android.youtube", "c", null, 201_000).reels)
    }

    @Test fun textWithoutLabelAndOverAnHour() {
        assertEquals("1:01:05 · 1 reel", FloatingCounter.Display(3_665_000, 1, null).text())
    }
}
