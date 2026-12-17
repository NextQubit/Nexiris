package com.nextqubit.nexiris.control

/** Why a pause screen should appear. */
enum class NudgeKind { LIMIT, BEDTIME, ZOMBIE }

data class Nudge(val kind: NudgeKind, val surface: String, val usedMs: Long, val limitMs: Long, val streak: Int = 0)

/**
 * Decides when to show a soft-block pause. Pure logic (no Android), unit-tested.
 * Soft only: "Continue" always works; it just snoozes that nudge for a while.
 */
class LimitEngine {
    private val snoozedUntil = HashMap<String, Long>() // "kind|surface" -> time
    private var skipStreak = 0

    val currentSkipStreak: Int get() = skipStreak

    /** Feed each finished organic reel in; a run of quick skips is "zombie scrolling". */
    fun onReelFinished(dwellMs: Long, isAd: Boolean) {
        if (isAd) return
        skipStreak = if (dwellMs < SKIP_MS) skipStreak + 1 else 0
    }

    /**
     * @param usedTodayMs time on this surface today, including the reel on screen now
     * @param limitMin the day's limit for this surface (0 = none)
     * @param bedtime whether bedtime is on right now, with its per-session limit
     */
    fun check(
        surface: String,
        now: Long,
        usedTodayMs: Long,
        limitMin: Int,
        bedtime: Boolean,
        bedtimeLimitMin: Int,
        sessionMs: Long,
        zombieEnabled: Boolean,
    ): Nudge? {
        if (bedtime && bedtimeLimitMin > 0) {
            val limit = bedtimeLimitMin * MIN
            if (sessionMs >= limit && ready(NudgeKind.BEDTIME, surface, now)) {
                return Nudge(NudgeKind.BEDTIME, surface, sessionMs, limit)
            }
        }
        if (limitMin > 0) {
            val limit = limitMin * MIN
            if (usedTodayMs >= limit && ready(NudgeKind.LIMIT, surface, now)) {
                return Nudge(NudgeKind.LIMIT, surface, usedTodayMs, limit)
            }
        }
        if (zombieEnabled && skipStreak >= ZOMBIE_STREAK && ready(NudgeKind.ZOMBIE, surface, now)) {
            return Nudge(NudgeKind.ZOMBIE, surface, usedTodayMs, 0, skipStreak)
        }
        return null
    }

    /** The pause was shown; whatever you chose, don't show this kind again for a while. */
    fun onShown(nudge: Nudge, now: Long) {
        if (nudge.kind == NudgeKind.ZOMBIE) skipStreak = 0
        snoozedUntil[key(nudge.kind, nudge.surface)] = now + when (nudge.kind) {
            NudgeKind.ZOMBIE -> ZOMBIE_SNOOZE_MS
            else -> CONTINUE_SNOOZE_MS
        }
    }

    private fun ready(kind: NudgeKind, surface: String, now: Long) =
        now >= (snoozedUntil[key(kind, surface)] ?: 0L)

    private fun key(kind: NudgeKind, surface: String) = "$kind|$surface"

    companion object {
        const val MIN = 60_000L
        const val SKIP_MS = 2_000L
        const val ZOMBIE_STREAK = 8
        const val CONTINUE_SNOOZE_MS = 5 * MIN
        const val ZOMBIE_SNOOZE_MS = 10 * MIN
    }
}
