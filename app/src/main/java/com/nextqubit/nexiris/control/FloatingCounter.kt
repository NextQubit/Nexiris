package com.nextqubit.nexiris.control

/**
 * The floating counter's numbers: time and reels in this scrolling session, and what the reel on
 * screen is. A session ends after [gapMs] with no reel, the same rule as the rest of the app.
 * Pure, so it's unit-tested; [SoftControl] draws it.
 */
class FloatingCounter(private val gapMs: Long = 3 * 60_000L) {
    data class Display(val elapsedMs: Long, val reels: Int, val label: String?) {
        /** "4:07 · 27 reels · Comedy & memes" */
        fun text(): String {
            val s = elapsedMs / 1000
            val time = if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
            val count = if (reels == 1) "1 reel" else "$reels reels"
            return listOfNotNull(time, count, label).joinToString(" · ")
        }
    }

    private var startedAt = 0L
    private var lastAt = 0L
    private var packageName: String? = null
    private val seen = LinkedHashSet<String>()
    private var label: String? = null

    /** A reel frame is on screen. [key] tells reels apart; [label] is its type ("Ad", a topic). */
    fun onFrame(packageName: String, key: String, label: String?, now: Long): Display {
        if (this.packageName != packageName || now - lastAt > gapMs) {
            startedAt = now
            seen.clear()
            this.packageName = packageName
        }
        lastAt = now
        seen.add(key)
        this.label = label
        return display(now)
    }

    fun display(now: Long): Display = Display((now - startedAt).coerceAtLeast(0), seen.size, label)
}
