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
import com.nextqubit.nexiris.data.ReelView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Watches Instagram Reels and YouTube Shorts only. Events from every other app are
 * dropped on arrival, apart from noticing that you switched away (which ends the
 * current reel). Nothing is read from other apps and nothing leaves the phone.
 */
class ReelsAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val dao by lazy { container.database.reelDao() }
    private val capture by lazy { container.captureStore }
    private val trackedApps by lazy { container.trackedApps }

    private var current: ReelFrame? = null
    private var currentPackage: String? = null
    private var currentStartedAt = 0L
    private var processScheduled = false

    private val processRunnable = Runnable {
        processScheduled = false
        process()
    }

    /** Re-checks the screen now and then while a reel is open, in case no events arrive. */
    private val tick = object : Runnable {
        override fun run() {
            if (current != null) scheduleProcess()
            handler.postDelayed(this, TICK_MS)
        }
    }

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            closeCurrent(System.currentTimeMillis())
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
        } else if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && !isOverlay(pkg)) {
            // Switched to some other app: the reel on screen is over.
            closeCurrent(System.currentTimeMillis())
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        closeCurrent(System.currentTimeMillis())
        runCatching { unregisterReceiver(screenOffReceiver) }
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
        io.cancel()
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
            if (pkg != null && !isOverlay(pkg)) closeCurrent(now)
            return
        }

        val nodes = ScreenReader.collect(root)
        val frame = parser.parse(nodes)
        if (capture.enabled) {
            io.launch { capture.record(pkg, nodes, frame) }
        }

        if (frame == null) {
            closeCurrent(now) // in the app, but not on Reels/Shorts
            return
        }
        if (frame.key == null) return // on Reels but details not loaded yet

        val open = current
        if (open != null && currentPackage == pkg && open.isSameReelAs(frame)) {
            current = open.mergedWith(frame)
        } else {
            closeCurrent(now)
            current = frame
            currentPackage = pkg
            currentStartedAt = now
        }
    }

    private fun closeCurrent(now: Long) {
        val frame = current ?: return
        val pkg = currentPackage ?: return
        val started = currentStartedAt
        current = null
        currentPackage = null

        val dwell = now - started
        if (dwell < MIN_DWELL_MS) return // flicked past without it really showing

        val text = listOfNotNull(frame.caption, frame.creator, frame.hashtags.joinToString(" ")).joinToString(" ")
        val view = ReelView(
            id = UUID.randomUUID().toString(),
            packageName = pkg,
            surface = frame.surface,
            creator = frame.creator,
            caption = frame.caption,
            audio = frame.audio,
            hashtags = frame.hashtags.joinToString(" "),
            topic = TopicClassifier.classify(text),
            isAd = frame.isAd,
            adLabel = frame.adLabel,
            adCta = frame.cta.takeIf { frame.isAd },
            adFormat = if (frame.isAd) AdClassifier.formatFor(frame.cta) else null,
            adCategory = if (frame.isAd) AdClassifier.categoryFor(text) else null,
            startedAt = started,
            endedAt = now,
            dwellMs = dwell,
            aiContent = frame.aiContent,
        )
        io.launch { dao.upsert(view) }
    }

    /** Keyboards and the system UI pop over apps without you actually leaving them. */
    private fun isOverlay(pkg: String): Boolean =
        pkg == "com.android.systemui" || pkg == packageName ||
            pkg.contains("inputmethod") || pkg.contains("keyboard") ||
            pkg.contains("honeyboard") || pkg.contains("swiftkey")

    private companion object {
        const val DEBOUNCE_MS = 250L
        const val TICK_MS = 5_000L
        const val MIN_DWELL_MS = 300L
    }
}
