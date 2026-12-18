package com.nextqubit.nexiris.reels

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import com.nextqubit.nexiris.container
import com.nextqubit.nexiris.crashLog
import com.nextqubit.nexiris.control.SoftControl
import com.nextqubit.nexiris.data.ReelView
import com.nextqubit.nexiris.tracking.Incognito
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Reads Reels/Shorts screens in the apps you switched on, and nothing else. Events from other
 * apps are dropped on arrival, apart from noticing that you switched away (which ends the
 * current reel). Nothing leaves the phone.
 */
class ReelsAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private val io = CoroutineScope(
        SupervisorJob() + Dispatchers.IO.limitedParallelism(1) +
            CoroutineExceptionHandler { _, t -> crashLog.caught("background work", t) },
    )
    private val dao by lazy { container.database.reelDao() }
    private val capture by lazy { container.captureStore }
    private val trackedApps by lazy { container.trackedApps }
    private val health by lazy { container.readerHealth }
    private val tracker = ReelTracker()
    private var processScheduled = false
    private val control by lazy {
        SoftControl(this, container.settings, dao, container.database.wellbeingDao(), io)
    }

    private val processRunnable = Runnable {
        processScheduled = false
        // An app update can change its screens in ways a reader didn't expect. A failed read is
        // logged and skipped; it never takes the service (or the app) down.
        try {
            process()
        } catch (t: Throwable) {
            crashLog.caught("reading screen", t)
            lastPkg?.let(health::onError)
        }
    }
    private var lastPkg: String? = null

    /** Re-checks the screen now and then while a reel is open, in case no events arrive. */
    private val tick = object : Runnable {
        override fun run() {
            if (tracker.hasOpenReel) scheduleProcess()
            handler.postDelayed(this, TICK_MS)
        }
    }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            leave(System.currentTimeMillis(), screenOff = true)
        }
    }

    override fun onServiceConnected() {
        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED, // system broadcasts still arrive
        )
        handler.postDelayed(tick, TICK_MS)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        if (ReelParsers.forPackage(pkg) != null && trackedApps.isEnabled(pkg)) {
            scheduleProcess()
        } else if (pkg in CaptureStore.CAPTURE_ONLY && capture.enabled) {
            scheduleCaptureOnly()
        } else if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && !isOverlay(pkg)) {
            // Switched to some other app: the reel on screen is over (it can still resume).
            leave(System.currentTimeMillis(), screenOff = false)
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        leave(System.currentTimeMillis(), screenOff = true)
        control.release()
        runCatching { unregisterReceiver(screenOffReceiver) }
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
        io.cancel()
    }

    private var captureOnlyScheduled = false

    /** Apps Nexiris can't read yet: with capture on, record their screens so a reader can be written. */
    private fun scheduleCaptureOnly() {
        if (captureOnlyScheduled) return
        captureOnlyScheduled = true
        handler.postDelayed({
            captureOnlyScheduled = false
            val root = rootInActiveWindow ?: return@postDelayed
            val pkg = root.packageName?.toString() ?: return@postDelayed
            if (pkg !in CaptureStore.CAPTURE_ONLY || !capture.enabled) return@postDelayed
            runCatching { ScreenReader.collect(root) }
                .onSuccess { nodes -> io.launch { runCatching { capture.recordUnknownApp(pkg, nodes) } } }
                .onFailure { crashLog.caught("capture", it) }
        }, DEBOUNCE_MS)
    }

    private fun scheduleProcess() {
        if (processScheduled) return
        processScheduled = true
        handler.postDelayed(processRunnable, DEBOUNCE_MS)
    }

    private fun process() {
        val now = System.currentTimeMillis()
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString()
        // Only apps you switched on are read; any other app just ends the current reel.
        val parser = ReelParsers.forPackage(pkg)?.takeIf { trackedApps.isEnabled(it.packageName) }
        if (parser == null || pkg == null) {
            if (pkg != null && !isOverlay(pkg)) leave(now, screenOff = false)
            return
        }

        lastPkg = pkg
        val nodes = ScreenReader.collect(root)
        if (pkg == Incognito.YOUTUBE) Incognito.onYouTubeScreen(nodes, now)
        if (Incognito.isActive(pkg, now)) {
            // Incognito: nothing is saved or captured. The reel on screen, if any, ends here.
            leave(now, screenOff = false)
            return
        }
        val frame = parser.parse(nodes)
        if (frame?.key != null) health.onItem(pkg, now) else health.onScreenWithoutItem(pkg)
        if (capture.enabled) io.launch { runCatching { capture.record(pkg, nodes, frame) } }

        when {
            frame == null -> {
                // A comments/share sheet over the reel keeps it open; anything else ends it.
                val overlay = parser.overlay(nodes)
                if (overlay != null) tracker.onOverlay(overlay) else leave(now, screenOff = false)
            }
            frame.key == null -> Unit // on Reels, details not loaded yet
            else -> {
                save(tracker.onFrame(pkg, frame, now))
                control.onReelFrame(pkg, frame, now, tracker.unsavedMs(now))
            }
        }
    }

    private fun leave(now: Long, screenOff: Boolean) {
        val wasOnReel = tracker.hasOpenReel
        save(tracker.onLeave(now))
        control.onLeftFeed()
        if (wasOnReel) control.onLeave(now, screenOff)
    }

    private fun save(reels: List<TrackedReel>) {
        for (r in reels) {
            io.launch {
                try {
                    dao.upsert(toView(r))
                } catch (t: Throwable) {
                    crashLog.caught("saving a reel", t)
                }
            }
        }
        control.onReelsSaved(reels)
    }

    /** Topic: your choice for this creator, else keywords, else the creator's usual topic. */
    private suspend fun toView(r: TrackedReel): ReelView {
        val f = r.frame
        val text = listOfNotNull(f.caption, f.creator, f.hashtags.joinToString(" ")).joinToString(" ")
        val topic = f.creator?.let { dao.creatorTopic(r.packageName, it) }
            ?: TopicClassifier.classify(text, f.creator, f.audio).takeIf { it != TopicClassifier.OTHER }
            ?: f.creator?.let { dao.dominantTopic(r.packageName, it) }
            ?: TopicClassifier.OTHER
        return ReelView(
            id = r.id,
            packageName = r.packageName,
            surface = f.surface,
            creator = f.creator,
            caption = f.caption,
            audio = f.audio,
            hashtags = f.hashtags.joinToString(" "),
            topic = topic,
            isAd = f.isAd,
            adLabel = f.adLabel,
            adCta = f.cta.takeIf { f.isAd },
            adFormat = if (f.isAd) AdClassifier.formatFor(f.cta) else null,
            adCategory = if (f.isAd) AdClassifier.categoryFor(text) else null,
            startedAt = r.startedAt,
            endedAt = r.endedAt,
            dwellMs = r.dwellMs,
            aiContent = f.aiContent,
            liked = f.liked,
            saved = f.saved,
            commentsOpened = r.commentsOpened,
            shareOpened = r.shareOpened,
            swipedBack = r.swipedBack,
            following = f.following,
            aiProfile = f.aiProfile,
        )
    }

    /** Keyboards and the system UI pop over apps without you actually leaving them. */
    private fun isOverlay(pkg: String): Boolean =
        pkg == "com.android.systemui" || pkg == packageName ||
            pkg.contains("inputmethod") || pkg.contains("keyboard") ||
            pkg.contains("honeyboard") || pkg.contains("swiftkey")

    private companion object {
        const val DEBOUNCE_MS = 250L
        const val TICK_MS = 5_000L
    }
}
