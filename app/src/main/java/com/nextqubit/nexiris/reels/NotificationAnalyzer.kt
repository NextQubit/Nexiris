package com.nextqubit.nexiris.reels

import android.app.Notification
import com.nextqubit.nexiris.data.NotificationRecord
import com.nextqubit.nexiris.data.ReelView
import java.time.Instant
import java.time.ZoneId

/** What a notification is for, judged from its channel and category (never its text). */
enum class NotificationKind(val label: String) {
    MESSAGES("Messages & calls"),
    ACTIVITY("Activity on your stuff"),
    SUGGESTIONS("Suggestions & bait"),
    PROMOTIONS("Promotions"),
    OTHER("Other"),
}

data class AppNotifications(
    val packageName: String,
    val count: Int,
    val tapped: Int,
    val swiped: Int,
    val night: Int,
    val byKind: Map<NotificationKind, Int>,
)

data class ChannelStats(
    val packageName: String,
    val channelId: String?,
    val channelName: String,
    val kind: NotificationKind,
    val count: Int,
    val tapped: Int,
    /** Reels/Shorts time that followed tapping this channel's notifications. */
    val ledToMs: Long,
)

data class NotificationReport(
    val total: Int = 0,
    val days: Int = 1,
    val apps: List<AppNotifications> = emptyList(),
    val channels: List<ChannelStats> = emptyList(),
    val byHour: IntArray = IntArray(24),
    val night: Int = 0,
    val whileScreenOff: Int = 0,
    val pullIns: Int = 0,
    val pullInMs: Long = 0,
) {
    val perDay: Int get() = total / days.coerceAtLeast(1)
    val baitShare: Double
        get() = if (total == 0) 0.0 else apps.sumOf { (it.byKind[NotificationKind.SUGGESTIONS] ?: 0) + (it.byKind[NotificationKind.PROMOTIONS] ?: 0) }.toDouble() / total
}

/** Pure analysis of the content-free notification log; unit-tested. */
object NotificationAnalyzer {
    const val REASON_CLICK = 1
    private val SWIPED = setOf(2, 3) // REASON_CANCEL, REASON_CANCEL_ALL
    private const val PULL_IN_WINDOW_MS = 2 * 60_000L

    private fun has(text: String, vararg words: String) = words.any { Regex("\\b$it").containsMatchIn(text) }

    fun kindOf(r: NotificationRecord): NotificationKind {
        val text = "${r.channelName.orEmpty()} ${r.channelId.orEmpty()}".lowercase().replace('_', ' ')
        return when {
            r.category in setOf(Notification.CATEGORY_MESSAGE, Notification.CATEGORY_CALL, Notification.CATEGORY_EMAIL) ||
                has(text, "message", "chat", "direct", "dm", "inbox", "call", "conversation") -> NotificationKind.MESSAGES
            r.category == Notification.CATEGORY_PROMO ||
                has(text, "promo", "offer", "deal", "sale", "discount", "marketing", "coupon", "cashback", "shopping") -> NotificationKind.PROMOTIONS
            has(text, "like", "comment", "follow", "mention", "tag", "repl", "reaction", "subscriber") -> NotificationKind.ACTIVITY
            r.category == Notification.CATEGORY_RECOMMENDATION ||
                has(text, "suggest", "recommend", "for you", "trending", "popular", "new post", "live", "stor", "reel",
                    "short", "upload", "highlight", "remind", "you might", "explore", "digest", "update") -> NotificationKind.SUGGESTIONS
            r.category == Notification.CATEGORY_SOCIAL -> NotificationKind.ACTIVITY
            else -> NotificationKind.OTHER
        }
    }

    fun analyze(records: List<NotificationRecord>, reels: List<ReelView>, days: Int, zone: ZoneId = ZoneId.systemDefault()): NotificationReport {
        if (records.isEmpty()) return NotificationReport(days = days)
        fun hour(t: Long) = Instant.ofEpochMilli(t).atZone(zone).hour
        fun isNight(t: Long) = hour(t).let { it >= 23 || it < 6 }

        // Feed sessions, to see which taps pulled you into Reels/Shorts.
        val sessions = FeedAnalyzer.sessionsOf(reels.sortedBy { it.startedAt })
            .map { s -> Triple(s.first().packageName, s.first().startedAt, s.sumOf { it.dwellMs }) }
        val ledTo = HashMap<String, Long>() // record id -> session ms
        for (r in records) {
            val tapAt = r.removedAt ?: continue
            if (r.removalReason != REASON_CLICK) continue
            sessions.firstOrNull { (pkg, start, _) -> pkg == r.packageName && start >= tapAt - 5_000 && start - tapAt <= PULL_IN_WINDOW_MS }
                ?.let { ledTo[r.id] = it.third }
        }

        val byHour = IntArray(24).also { a -> records.forEach { a[hour(it.postedAt)]++ } }
        return NotificationReport(
            total = records.size,
            days = days,
            apps = records.groupBy { it.packageName }.map { (pkg, l) ->
                AppNotifications(
                    packageName = pkg,
                    count = l.size,
                    tapped = l.count { it.removalReason == REASON_CLICK },
                    swiped = l.count { it.removalReason in SWIPED },
                    night = l.count { isNight(it.postedAt) },
                    byKind = l.groupingBy { kindOf(it) }.eachCount(),
                )
            }.sortedByDescending { it.count },
            channels = records.groupBy { it.packageName to (it.channelId ?: it.channelName ?: "default") }.map { (key, l) ->
                ChannelStats(
                    packageName = key.first,
                    channelId = l.first().channelId,
                    channelName = l.first().channelName ?: l.first().channelId ?: "Notifications",
                    kind = kindOf(l.first()),
                    count = l.size,
                    tapped = l.count { it.removalReason == REASON_CLICK },
                    ledToMs = l.sumOf { ledTo[it.id] ?: 0L },
                )
            }.sortedWith(compareByDescending<ChannelStats> { it.ledToMs }.thenByDescending { it.count }).take(12),
            byHour = byHour,
            night = records.count { isNight(it.postedAt) },
            whileScreenOff = records.count { !it.screenOn },
            pullIns = ledTo.size,
            pullInMs = ledTo.values.sum(),
        )
    }
}
