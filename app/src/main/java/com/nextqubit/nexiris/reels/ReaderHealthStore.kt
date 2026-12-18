package com.nextqubit.nexiris.reels

import android.content.Context
import androidx.core.content.edit

/** Keeps [ReaderStats] per app. Counts are held in memory and written now and then. */
class ReaderHealthStore(context: Context) {
    private val prefs = context.getSharedPreferences("reader_health", Context.MODE_PRIVATE)
    private val stats = HashMap<String, ReaderStats>()
    private var unsaved = 0

    @Synchronized
    fun get(pkg: String): ReaderStats = stats.getOrPut(pkg) {
        ReaderStats(
            screensSinceItem = prefs.getInt("$pkg.screens", 0),
            lastItemAt = prefs.getLong("$pkg.last", 0),
            errorsSinceItem = prefs.getInt("$pkg.errors", 0),
        )
    }

    @Synchronized
    fun onItem(pkg: String, now: Long) {
        val before = get(pkg)
        stats[pkg] = before.onItem(now)
        // Saved right away the first time after a quiet spell (clears a warning), else now and then.
        if (before.screensSinceItem > 0 || before.errorsSinceItem > 0 || now - before.lastItemAt > 60_000) save(pkg)
    }

    @Synchronized
    fun onScreenWithoutItem(pkg: String) {
        stats[pkg] = get(pkg).onScreenWithoutItem()
        if (++unsaved >= 25) save(pkg)
    }

    @Synchronized
    fun onError(pkg: String) {
        stats[pkg] = get(pkg).onError()
        save(pkg)
    }

    /** Apps (of [packages]) whose reader looks broken. */
    @Synchronized
    fun broken(packages: Collection<String>, now: Long): List<String> =
        packages.filter { get(it).looksBroken(now) }

    @Synchronized
    fun reset(pkg: String) {
        stats[pkg] = ReaderStats(lastItemAt = System.currentTimeMillis())
        save(pkg)
    }

    private fun save(pkg: String) {
        unsaved = 0
        val s = stats[pkg] ?: return
        prefs.edit {
            putInt("$pkg.screens", s.screensSinceItem)
            putLong("$pkg.last", s.lastItemAt)
            putInt("$pkg.errors", s.errorsSinceItem)
        }
    }
}
