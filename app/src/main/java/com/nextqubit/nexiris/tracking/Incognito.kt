package com.nextqubit.nexiris.tracking

import com.nextqubit.nexiris.reels.ScreenNode

/**
 * Remembers when YouTube is in incognito, so nothing watched there is saved: not in the media log,
 * not as Shorts, and not in captures.
 *
 * Android doesn't tell other apps about incognito, so the Reels reader spots it on screen (an
 * "Incognito" label, button or view). YouTube itself leaves incognito after 90 minutes away from
 * the app, so the state ends 90 minutes after YouTube was last on screen, or as soon as a YouTube
 * screen shows the "turn off incognito" result. Erring this way only ever drops data, never keeps it.
 *
 * Both services run in the app's one process, so a plain in-memory object is shared between them.
 */
object Incognito {
    const val YOUTUBE = "com.google.android.youtube"
    private const val TIMEOUT_MS = 90 * 60_000L

    @Volatile private var active = false
    @Volatile private var lastSeenOnScreen = 0L

    /** Called for every YouTube screen the Reels reader looks at. */
    fun onYouTubeScreen(nodes: List<ScreenNode>, now: Long) {
        lastSeenOnScreen = now
        when {
            nodes.any(::turnedOff) -> active = false
            nodes.any(::isMarker) -> active = true
        }
    }

    fun isActive(packageName: String, now: Long = System.currentTimeMillis()): Boolean {
        if (packageName != YOUTUBE || !active) return false
        if (now - lastSeenOnScreen > TIMEOUT_MS) active = false
        return active
    }

    internal fun reset() {
        active = false
        lastSeenOnScreen = 0L
    }

    private fun ScreenNode.all() = listOfNotNull(id, text, desc).joinToString(" ").lowercase()

    /** "Turn on Incognito" in the normal account menu is an offer, not the state. */
    internal fun isMarker(n: ScreenNode): Boolean {
        val s = n.all()
        return "incognito" in s && "turn on" !in s
    }

    internal fun turnedOff(n: ScreenNode): Boolean {
        val s = n.all()
        return "incognito" in s && ("turned off" in s || "you're no longer" in s || "you’re no longer" in s)
    }
}
