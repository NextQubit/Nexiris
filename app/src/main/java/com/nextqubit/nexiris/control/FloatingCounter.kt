package com.nextqubit.nexiris.control

/**
 * The floating counter's numbers: time and items (reels, Shorts, posts) in this scrolling
 * session, and what the item on screen is. A session ends after [gapMs] with nothing on screen,
 * the same rule as the rest of the app. Pure, so it's unit-tested; [CounterBubble] draws it.
 */
class FloatingCounter(private val gapMs: Long = 3 * 60_000L) {

    /** How the orb looks: calm, getting long, past your limit. */
    enum class Level { CALM, WARM, TIRED }

    data class Display(
        val elapsedMs: Long,
        val reels: Int,
        val label: String?,
        val unit: String = "reels",
        val isAd: Boolean = false,
        val level: Level = Level.CALM,
    ) {
        /** "4:07" or "1:01:05" */
        fun time(): String {
            val s = elapsedMs / 1000
            return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
        }

        /** "reels", or "reel" for one. */
        fun unitText(): String = if (reels == 1) unit.removeSuffix("s") else unit

        /** "4:07 · 27 reels · Comedy & memes" (also the accessibility description). */
        fun text(): String = listOfNotNull(time(), "$reels ${unitText()}", label).joinToString(" · ")
    }

    private var startedAt = 0L
    private var lastAt = 0L
    private var packageName: String? = null
    private val seen = LinkedHashSet<String>()
    private var label: String? = null
    private var unit = "reels"
    private var isAd = false
    private var level = Level.CALM

    /** An item is on screen. [key] tells items apart; [label] is its type ("Ad", a topic). */
    fun onFrame(
        packageName: String,
        key: String,
        label: String?,
        now: Long,
        isAd: Boolean = false,
        level: Level = Level.CALM,
    ): Display {
        if (this.packageName != packageName || now - lastAt > gapMs) {
            startedAt = now
            seen.clear()
            this.packageName = packageName
            unit = unitFor(packageName)
        }
        lastAt = now
        seen.add(key)
        this.label = label
        this.isAd = isAd
        this.level = level
        return display(now)
    }

    fun display(now: Long): Display =
        Display((now - startedAt).coerceAtLeast(0), seen.size, label, unit, isAd, level)

    companion object {
        fun unitFor(packageName: String): String = when (packageName) {
            "com.google.android.youtube" -> "Shorts"
            "com.reddit.frontpage" -> "posts"
            else -> "reels"
        }

        /**
         * With a daily limit: warm from 70% of it, tired at the limit.
         * Without one: warm after 15 minutes in one session, tired after 30.
         */
        fun levelFor(usedTodayMs: Long, limitMs: Long, sessionMs: Long): Level = if (limitMs > 0) {
            when {
                usedTodayMs >= limitMs -> Level.TIRED
                usedTodayMs * 10 >= limitMs * 7 -> Level.WARM
                else -> Level.CALM
            }
        } else {
            when {
                sessionMs >= 30 * 60_000L -> Level.TIRED
                sessionMs >= 15 * 60_000L -> Level.WARM
                else -> Level.CALM
            }
        }
    }
}
