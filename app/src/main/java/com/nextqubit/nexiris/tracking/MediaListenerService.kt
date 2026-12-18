package com.nextqubit.nexiris.tracking

import android.app.Notification
import android.content.ComponentName
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.nextqubit.nexiris.container
import com.nextqubit.nexiris.data.NotificationRecord
import com.nextqubit.nexiris.data.PlaybackEntry
import com.nextqubit.nexiris.privacy.SensorMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Being an enabled notification listener is what lets an app read every active
 * MediaSession on the device. We don't look at notifications at all; we follow the media
 * sessions (Spotify, YouTube, YT Music, podcast apps, ...) and log what plays and for how long.
 *
 * Every callback runs on the main thread, so the tracking state needs no locking.
 * Database writes go to [scope], a serial queue on the IO dispatcher.
 */
class MediaListenerService : NotificationListenerService() {

    private val handler = Handler(Looper.getMainLooper())
    // One-at-a-time writer, so an older running total can never land after a newer one.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val dao by lazy { container.database.playbackDao() }
    private val tracked = HashMap<MediaSession.Token, TrackedSession>()
    private val notificationDao by lazy { container.database.notificationDao() }
    private val power by lazy { getSystemService(PowerManager::class.java) }
    /** notification key -> first post time, for notifications still showing. */
    private val liveNotifications = HashMap<String, Long>()
    private var sessionManager: MediaSessionManager? = null

    // This listener is kept alive by Android, so it also hosts the mic/camera monitor.
    private val sensorMonitor by lazy {
        SensorMonitor(this, container.database.sensorDao(), scope, handler)
    }

    private val sessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            onSessionsChanged(controllers.orEmpty())
        }

    /** Writes running totals every so often, so a killed process loses at most this much. */
    private val flushTick = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            tracked.values.forEach { it.flush(now) }
            handler.postDelayed(this, FLUSH_INTERVAL_MS)
        }
    }

    override fun onListenerConnected() {
        val manager = getSystemService(MediaSessionManager::class.java)
        sessionManager = manager
        val me = ComponentName(this, MediaListenerService::class.java)
        manager.addOnActiveSessionsChangedListener(sessionsListener, me, handler)
        onSessionsChanged(manager.getActiveSessions(me))
        handler.removeCallbacks(flushTick)
        handler.postDelayed(flushTick, FLUSH_INTERVAL_MS)
        sensorMonitor.start()
    }

    // ---- Notification audit (content-free: never reads title or text) ----

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification
        val persistent = sbn.isOngoing ||
            n.flags and Notification.FLAG_GROUP_SUMMARY != 0 ||
            n.flags and Notification.FLAG_FOREGROUND_SERVICE != 0
        if (persistent) return
        if (liveNotifications.containsKey(sbn.key)) return // an update of one already counted
        liveNotifications[sbn.key] = sbn.postTime

        val ranking = Ranking()
        val channel = if (rankingMap.getRanking(sbn.key, ranking)) ranking.channel else null
        val record = NotificationRecord(
            id = "${sbn.key}|${sbn.postTime}",
            packageName = sbn.packageName,
            channelId = channel?.id,
            channelName = channel?.name?.toString(),
            category = n.category,
            postedAt = sbn.postTime,
            screenOn = power.isInteractive,
            removedAt = null,
            removalReason = null,
        )
        scope.launch { notificationDao.upsert(record) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification, rankingMap: RankingMap, reason: Int) {
        if (sbn.packageName == packageName) return
        val firstPost = liveNotifications.remove(sbn.key)
        val now = System.currentTimeMillis()
        scope.launch {
            val record = firstPost?.let { notificationDao.byId("${sbn.key}|$it") } ?: notificationDao.openByKey(sbn.key)
            record?.let { notificationDao.upsert(it.copy(removedAt = now, removalReason = reason)) }
        }
    }

    override fun onListenerDisconnected() {
        stopTracking()
        // Ask the system to bind us again (e.g. after an OEM battery manager killed us).
        requestRebind(ComponentName(this, MediaListenerService::class.java))
    }

    override fun onDestroy() {
        stopTracking()
        super.onDestroy()
        // Note: cancelling here could drop the very last write; acceptable for a logger.
        scope.cancel()
    }

    private fun stopTracking() {
        sensorMonitor.stop()
        sessionManager?.removeOnActiveSessionsChangedListener(sessionsListener)
        sessionManager = null
        handler.removeCallbacks(flushTick)
        val now = System.currentTimeMillis()
        tracked.values.forEach { it.release(now) }
        tracked.clear()
    }

    private fun onSessionsChanged(controllers: List<MediaController>) {
        val now = System.currentTimeMillis()
        val active = controllers.associateBy { it.sessionToken }

        (tracked.keys - active.keys).forEach { token -> tracked.remove(token)?.release(now) }

        for ((token, controller) in active) {
            if (token in tracked || controller.packageName == packageName) continue
            tracked[token] = TrackedSession(controller).also { it.start() }
        }
    }

    private fun persist(entry: PlaybackEntry) {
        if (entry.playedMs <= 0) return
        // Watched in YouTube incognito: not saved. Anything saved for this item earlier is removed.
        if (Incognito.isActive(entry.packageName)) {
            scope.launch { dao.deleteById(entry.id) }
            return
        }
        scope.launch { dao.upsert(entry) }
    }

    private inner class TrackedSession(private val controller: MediaController) :
        MediaController.Callback() {

        private var current: PlaybackEntry? = null
        private var playingSince: Long? = null

        fun start() {
            controller.registerCallback(this, handler)
            onMetadataChanged(controller.metadata)
            onPlaybackStateChanged(controller.playbackState)
        }

        fun release(now: Long) {
            controller.unregisterCallback(this)
            flush(now)
            current = null
            playingSince = null
        }

        /** Adds the time played since the last flush to the current item and saves it. */
        fun flush(now: Long) {
            val since = playingSince ?: return
            playingSince = now
            val item = current ?: return
            val updated = item.copy(
                playedMs = item.playedMs + (now - since).coerceAtLeast(0),
                lastUpdatedAt = now,
            )
            current = updated
            persist(updated)
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            val title = metadata.text(MediaMetadata.METADATA_KEY_TITLE)
                ?: metadata.text(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            val artist = metadata.text(MediaMetadata.METADATA_KEY_ARTIST)
                ?: metadata.text(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?: metadata.text(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            val album = metadata.text(MediaMetadata.METADATA_KEY_ALBUM)
            val duration = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.takeIf { it > 0 }

            val item = current
            if (item != null && item.title == title && item.artist == artist) {
                // Same item; apps often fill in details (like duration) a moment later.
                if (duration != null && item.mediaDurationMs != duration) {
                    current = item.copy(mediaDurationMs = duration, album = album ?: item.album)
                }
                return
            }

            // A new item: close the old one, then start counting the new one from now.
            val now = System.currentTimeMillis()
            flush(now)
            current = title?.let {
                PlaybackEntry(
                    id = UUID.randomUUID().toString(),
                    packageName = controller.packageName,
                    title = it,
                    artist = artist,
                    album = album,
                    mediaDurationMs = duration,
                    startedAt = now,
                    lastUpdatedAt = now,
                    playedMs = 0,
                )
            }
            if (playingSince != null) playingSince = now
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            val now = System.currentTimeMillis()
            val playing = state?.state == PlaybackState.STATE_PLAYING
            if (playing && playingSince == null) {
                playingSince = now
            } else if (!playing && playingSince != null) {
                flush(now)
                playingSince = null
            }
        }

        override fun onSessionDestroyed() {
            val now = System.currentTimeMillis()
            tracked.remove(controller.sessionToken)
            release(now)
        }
    }

    private fun MediaMetadata?.text(key: String): String? =
        this?.getText(key)?.toString()?.trim()?.takeIf { it.isNotEmpty() }

    private companion object {
        const val FLUSH_INTERVAL_MS = 30_000L
    }
}
