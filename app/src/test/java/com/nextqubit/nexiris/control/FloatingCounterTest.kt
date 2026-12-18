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

    @Test fun unitsPerApp() {
        assertEquals("0:00 · 1 Short", FloatingCounter.Display(0, 1, null, unit = "Shorts").text())
        val c = FloatingCounter()
        assertEquals("posts", c.onFrame("com.reddit.frontpage", "a", null, 0).unit)
        assertEquals("0:01 · 2 posts · Ad", c.onFrame("com.reddit.frontpage", "b", "Ad", 1_000, isAd = true).text())
    }

    @Test fun orbLevels() {
        val min = 60_000L
        assertEquals(FloatingCounter.Level.CALM, FloatingCounter.levelFor(10 * min, 30 * min, 10 * min))
        assertEquals(FloatingCounter.Level.WARM, FloatingCounter.levelFor(21 * min, 30 * min, 1 * min))
        assertEquals(FloatingCounter.Level.TIRED, FloatingCounter.levelFor(30 * min, 30 * min, 1 * min))
        // No limit set: by session length
        assertEquals(FloatingCounter.Level.CALM, FloatingCounter.levelFor(0, 0, 14 * min))
        assertEquals(FloatingCounter.Level.WARM, FloatingCounter.levelFor(0, 0, 15 * min))
        assertEquals(FloatingCounter.Level.TIRED, FloatingCounter.levelFor(0, 0, 30 * min))
    }
}
