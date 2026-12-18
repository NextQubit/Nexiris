package com.nextqubit.nexiris.control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LimitEngineTest {
    private val engine = LimitEngine()
    private val min = LimitEngine.MIN
    private val reels = "Instagram Reels"

    private fun check(now: Long, usedMs: Long, limitMin: Int = 30, bedtime: Boolean = false, sessionMs: Long = 0, zombie: Boolean = true) =
        engine.check(reels, now, usedMs, limitMin, bedtime, bedtimeLimitMin = 10, sessionMs = sessionMs, zombieEnabled = zombie)

    @Test fun noNudgeUnderTheLimit() {
        assertNull(check(now = 0, usedMs = 29 * min))
    }

    @Test fun limitThenSnoozeFiveMinutes() {
        val n = check(now = 0, usedMs = 30 * min)!!
        assertEquals(NudgeKind.LIMIT, n.kind)
        engine.onShown(n, now = 0)
        assertNull(check(now = 4 * min, usedMs = 34 * min)) // continued: quiet for 5 min
        assertEquals(NudgeKind.LIMIT, check(now = 5 * min, usedMs = 35 * min)!!.kind) // then again
    }

    @Test fun noLimitMeansNoLimitNudge() {
        assertNull(check(now = 0, usedMs = 500 * min, limitMin = 0))
    }

    @Test fun eightQuickSkipsIsZombieScrolling() {
        repeat(7) { engine.onReelFinished(1_000, isAd = false) }
        assertNull(check(now = 0, usedMs = 0, limitMin = 0))
        engine.onReelFinished(1_500, isAd = false)
        val n = check(now = 0, usedMs = 0, limitMin = 0)!!
        assertEquals(NudgeKind.ZOMBIE, n.kind)
        assertEquals(8, n.streak)
        engine.onShown(n, now = 0)
        assertEquals(0, engine.currentSkipStreak)
    }

    @Test fun adsAndRealWatchesAffectTheStreakCorrectly() {
        repeat(5) { engine.onReelFinished(1_000, isAd = false) }
        engine.onReelFinished(500, isAd = true) // ads don't count either way
        assertEquals(5, engine.currentSkipStreak)
        engine.onReelFinished(10_000, isAd = false) // actually watched one
        assertEquals(0, engine.currentSkipStreak)
    }

    @Test fun zombieNudgeCanBeTurnedOff() {
        repeat(10) { engine.onReelFinished(1_000, isAd = false) }
        assertNull(check(now = 0, usedMs = 0, limitMin = 0, zombie = false))
    }

    @Test fun bedtimeUsesItsOwnSessionLimit() {
        val n = check(now = 0, usedMs = 5 * min, limitMin = 60, bedtime = true, sessionMs = 10 * min)!!
        assertEquals(NudgeKind.BEDTIME, n.kind)
    }
}
