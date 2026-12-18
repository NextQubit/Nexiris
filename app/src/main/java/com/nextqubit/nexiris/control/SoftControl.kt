package com.nextqubit.nexiris.control

import android.accessibilityservice.AccessibilityService
import com.nextqubit.nexiris.data.NudgeEvent
import com.nextqubit.nexiris.data.ReelDao
import com.nextqubit.nexiris.data.SessionNote
import com.nextqubit.nexiris.data.WellbeingDao
import com.nextqubit.nexiris.reels.TrackedReel
import com.nextqubit.nexiris.util.AppSettings
import com.nextqubit.nexiris.util.formatDuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/**
 * Soft limits, the zombie-scroll nudge, bedtime, and the intention / mood prompts.
 * Runs inside the Reels Accessibility service; all methods are called on the main thread.
 */
class SoftControl(
    private val service: AccessibilityService,
    private val settings: AppSettings,
    private val reelDao: ReelDao,
    private val wellbeing: WellbeingDao,
    private val io: CoroutineScope,
) {
    private val overlays = OverlayController(service)
    private val engine = LimitEngine()

    private var savedToday: Map<String, Long> = emptyMap()
    private var savedTodayFrom = 0L

    private var note: SessionNote? = null
    private var lastReelAt = 0L
    private var askedMood = false

    /** A reel is on screen. [unsavedMs] is the part of the current reel not saved yet. */
    fun onReelFrame(packageName: String, surface: String, now: Long, unsavedMs: Long) {
        startOrContinueSession(packageName, surface, now)
        if (overlays.isPauseShowing) return
        refreshTodayIfStale(now)

        val used = (savedToday[surface] ?: 0L) + unsavedMs
        val nudge = engine.check(
            surface = surface,
            now = now,
            usedTodayMs = used,
            limitMin = settings.limitFor(surface),
            bedtime = settings.isBedtime(),
            bedtimeLimitMin = settings.bedtimeLimit.value,
            sessionMs = now - (note?.startedAt ?: now),
            zombieEnabled = settings.zombieNudge.value,
        ) ?: return
        show(nudge, now)
    }

    /** Reels were saved: update the skip streak and today's totals. */
    fun onReelsSaved(reels: List<TrackedReel>) {
        reels.forEach { engine.onReelFinished(it.dwellMs, it.frame.isAd) }
        if (reels.isNotEmpty()) refreshToday()
    }

    /** Left the Reels/Shorts feed. Asks how it felt if the session was long enough. */
    fun onLeave(now: Long, screenOff: Boolean) {
        val n = note ?: return
        val updated = n.copy(endedAt = now)
        note = updated
        save(updated)
        if (!screenOff && !askedMood && settings.moodCheckIn.value && now - n.startedAt >= MOOD_MIN_SESSION_MS) {
            askedMood = true
            overlays.showChoices("How do you feel after that?", listOf("🙂  Better", "😐  Same", "🙁  Worse")) { i ->
                val mood = when (i) { 0 -> 1; 1 -> 0; else -> -1 }
                note?.takeIf { it.id == updated.id }?.let { note = it.copy(mood = mood) }
                save(updated.copy(mood = mood))
            }
        }
    }

    fun release() = overlays.dismissAll()

    private fun startOrContinueSession(packageName: String, surface: String, now: Long) {
        val n = note
        if (n == null || now - lastReelAt > SESSION_GAP_MS || n.packageName != packageName) {
            n?.let { save(it.copy(endedAt = it.endedAt ?: lastReelAt)) }
            val fresh = SessionNote(UUID.randomUUID().toString(), packageName, surface, now, null, null, null)
            note = fresh
            askedMood = false
            save(fresh)
            if (settings.intentionPrompt.value) {
                overlays.showChoices("Why are you here?", SessionNote.INTENTIONS) { i ->
                    val withIntention = (note?.takeIf { it.id == fresh.id } ?: fresh).copy(intention = SessionNote.INTENTIONS[i])
                    if (note?.id == fresh.id) note = withIntention
                    save(withIntention)
                }
            }
        }
        lastReelAt = now
    }

    private fun show(nudge: Nudge, now: Long) {
        engine.onShown(nudge, now)
        val event = NudgeEvent(UUID.randomUUID().toString(), nudge.kind.name.lowercase(), nudge.surface, now, null)
        io.launch { wellbeing.upsertNudge(event) }
        val (title, message) = when (nudge.kind) {
            NudgeKind.LIMIT -> "Time's up for ${nudge.surface}" to
                "${formatDuration(nudge.usedMs)} today. Your limit is ${formatDuration(nudge.limitMs)}."
            NudgeKind.BEDTIME -> "It's bedtime" to
                "${formatDuration(nudge.usedMs)} of ${nudge.surface} this session."
            NudgeKind.ZOMBIE -> "Still enjoying this?" to
                "You skipped ${nudge.streak} reels in a row without watching."
        }
        overlays.showPause(
            title = title,
            message = message,
            onContinue = { io.launch { wellbeing.upsertNudge(event.copy(choice = NudgeEvent.CHOICE_CONTINUE)) } },
            onClose = {
                io.launch { wellbeing.upsertNudge(event.copy(choice = NudgeEvent.CHOICE_CLOSE)) }
                service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            },
        )
    }

    private fun save(n: SessionNote) {
        io.launch { wellbeing.upsertNote(n) }
    }

    private fun refreshTodayIfStale(now: Long) {
        if (todayStart() != savedTodayFrom || now - lastRefresh > REFRESH_MS) refreshToday()
    }

    private var lastRefresh = 0L

    /** Re-reads today's saved time per surface (queued after pending writes on the same serial scope). */
    private fun refreshToday() {
        val from = todayStart()
        lastRefresh = System.currentTimeMillis()
        io.launch {
            val totals = reelDao.surfaceTimes(from).associate { it.surface to it.totalMs }
            withContext(Dispatchers.Main) {
                savedToday = totals
                savedTodayFrom = from
            }
        }
    }

    private fun todayStart(): Long =
        LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private companion object {
        const val SESSION_GAP_MS = 3 * 60_000L
        const val MOOD_MIN_SESSION_MS = 3 * 60_000L
        const val REFRESH_MS = 60_000L
    }
}
