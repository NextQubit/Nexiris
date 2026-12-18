package com.nextqubit.nexiris.reels

/**
 * Notices when an app changes its screens and Nexiris stops recognising Reels, Shorts or posts
 * in it. Pure, so it's unit-tested; [ReaderHealthStore] keeps the numbers between restarts.
 *
 * "Looks broken" = Nexiris has read a lot of screens in that app ([MIN_SCREENS]) without
 * recognising a single item for [QUIET_MS], or its reader keeps failing with errors.
 */
data class ReaderStats(
    val screensSinceItem: Int = 0,
    val lastItemAt: Long = 0,
    val errorsSinceItem: Int = 0,
) {
    fun onItem(now: Long) = ReaderStats(0, now, 0)
    fun onScreenWithoutItem() = copy(screensSinceItem = screensSinceItem + 1)
    fun onError() = copy(errorsSinceItem = errorsSinceItem + 1)

    fun looksBroken(now: Long): Boolean =
        errorsSinceItem >= MAX_ERRORS ||
            (screensSinceItem >= MIN_SCREENS && now - lastItemAt >= QUIET_MS)

    companion object {
        const val MIN_SCREENS = 1_500
        const val QUIET_MS = 2 * 24 * 60 * 60_000L
        const val MAX_ERRORS = 20
    }
}
