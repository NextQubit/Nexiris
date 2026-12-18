package com.nextqubit.nexiris.reels

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderHealthTest {
    private val day = 24 * 60 * 60_000L

    @Test fun manyScreensAndNothingForTwoDaysLooksBroken() {
        var s = ReaderStats().onItem(0)
        repeat(ReaderStats.MIN_SCREENS) { s = s.onScreenWithoutItem() }
        assertFalse(s.looksBroken(day)) // not quiet long enough
        assertTrue(s.looksBroken(2 * day))
        assertFalse(s.onItem(2 * day).looksBroken(2 * day)) // one recognised item clears it
    }

    @Test fun littleUseIsNotBroken() {
        var s = ReaderStats().onItem(0)
        repeat(50) { s = s.onScreenWithoutItem() }
        assertFalse(s.looksBroken(10 * day))
    }

    @Test fun repeatedErrorsLookBroken() {
        var s = ReaderStats().onItem(0)
        repeat(ReaderStats.MAX_ERRORS) { s = s.onError() }
        assertTrue(s.looksBroken(1))
    }
}
