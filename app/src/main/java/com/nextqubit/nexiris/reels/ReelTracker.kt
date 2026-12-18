package com.nextqubit.nexiris.reels

import java.util.UUID

/** One reel view as the tracker sees it; saved (and re-saved, same id) whenever it closes. */
data class TrackedReel(
    val id: String,
    val packageName: String,
    val frame: ReelFrame,
    val startedAt: Long,
    val endedAt: Long,
    val dwellMs: Long,
    val commentsOpened: Boolean,
    val shareOpened: Boolean,
    val swipedBack: Boolean,
)

/**
 * Turns a stream of screen readings into reel views. Pure logic, no Android, so it is unit-tested.
 *
 * - A reel that comes back within [RESUME_MS] (after a comments sheet, a quick trip to another app,
 *   or swiping back) continues its earlier view instead of being counted again.
 * - Returning to an *older* reel than the one you just left is a swipe-back: a strong interest signal.
 * - Comments / share sheets keep the reel open; reading comments counts as time on that reel.
 */
class ReelTracker(private val newId: () -> String = { UUID.randomUUID().toString() }) {

    private class Open(
        val id: String,
        val packageName: String,
        var frame: ReelFrame,
        val startedAt: Long,
        var accumulatedMs: Long,
        var segmentStart: Long,
        var commentsOpened: Boolean = false,
        var shareOpened: Boolean = false,
        var swipedBack: Boolean = false,
        var closedAt: Long = 0,
    ) {
        fun snapshot(now: Long) = TrackedReel(
            id = id,
            packageName = packageName,
            frame = frame,
            startedAt = startedAt,
            endedAt = now,
            dwellMs = accumulatedMs + (now - segmentStart),
            commentsOpened = commentsOpened,
            shareOpened = shareOpened,
            swipedBack = swipedBack,
        )
    }

    private var current: Open? = null
    private val recent = ArrayDeque<Open>() // most recently closed first

    val hasOpenReel: Boolean get() = current != null

    /** Surface of the reel on screen, if any. */
    val openSurface: String? get() = current?.frame?.surface

    /** Time on the current reel not yet saved (earlier segments of a resumed reel are already saved). */
    fun unsavedMs(now: Long): Long = current?.let { now - it.segmentStart } ?: 0

    /** A reel is on screen. Returns views to save (the one that just closed, if any). */
    fun onFrame(packageName: String, frame: ReelFrame, now: Long): List<TrackedReel> {
        val open = current
        if (open != null && open.packageName == packageName && open.frame.isSameReelAs(frame)) {
            open.frame = open.frame.mergedWith(frame)
            return emptyList()
        }
        val hadOpen = open != null
        val out = close(now)
        val left = if (hadOpen) recent.firstOrNull() else null // the reel we just swiped away from

        val match = recent.firstOrNull {
            it.packageName == packageName && now - it.closedAt <= RESUME_MS && it.frame.isSameReelAs(frame)
        }
        current = if (match != null) {
            recent.remove(match)
            match.accumulatedMs += match.closedAt - match.segmentStart
            match.segmentStart = now
            match.frame = match.frame.mergedWith(frame)
            if (left != null && left !== match && match.startedAt < left.startedAt) match.swipedBack = true
            match
        } else {
            Open(newId(), packageName, frame, startedAt = now, accumulatedMs = 0, segmentStart = now)
        }
        return out
    }

    /** A comments or share sheet covers the current reel: keep it open, note the engagement. */
    fun onOverlay(overlay: Overlay) {
        val open = current ?: return
        when (overlay) {
            Overlay.COMMENTS -> open.commentsOpened = true
            Overlay.SHARE -> open.shareOpened = true
        }
    }

    /** Left the reels feed (other screen, other app, screen off). */
    fun onLeave(now: Long): List<TrackedReel> = close(now)

    private fun close(now: Long): List<TrackedReel> {
        val open = current ?: return emptyList()
        current = null
        val snap = open.snapshot(now)
        // Keep the running total so a resumed view continues from here.
        open.accumulatedMs = snap.dwellMs
        open.segmentStart = now
        open.closedAt = now
        recent.addFirst(open)
        while (recent.size > MAX_RECENT) recent.removeLast()
        return if (snap.dwellMs >= MIN_DWELL_MS) listOf(snap) else emptyList()
    }

    companion object {
        const val RESUME_MS = 60_000L
        const val MIN_DWELL_MS = 300L
        private const val MAX_RECENT = 4
    }
}
