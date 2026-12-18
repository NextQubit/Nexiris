package com.nextqubit.nexiris.reels

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Capture mode: records how Reels/Shorts screens are laid out (view ids, labels, text),
 * so the parsers can be tuned to this phone and these app versions. Text only, no images.
 * Files live in the app's private storage until shared.
 */
class CaptureStore(context: Context) {
    private val prefs = context.getSharedPreferences("reels", Context.MODE_PRIVATE)
    private val dir = File(context.filesDir, "captures").apply { mkdirs() }
    private val file = File(dir, "nexiris-capture.txt")
    private var lastSignature = 0
    private var recorded = -1

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) = prefs.edit { putBoolean(KEY_ENABLED, value) }

    val captureFile: File get() = file

    /** Screens to record before stopping; 0 = until you switch capture off. */
    var limit: Int
        get() = prefs.getInt(KEY_LIMIT, DEFAULT_LIMIT)
        set(value) = prefs.edit { putInt(KEY_LIMIT, value) }

    val sizeBytes: Long get() = if (file.exists()) file.length() else 0L

    private fun full(): Boolean = limit in 1..count()

    @Synchronized
    fun count(): Int {
        if (recorded < 0) recorded = if (file.exists()) file.useLines { it.count() } else 0
        return recorded
    }

    @Synchronized
    fun clear() {
        file.delete()
        lastSignature = 0
        recorded = 0
    }

    /**
     * Appends one screen, skipping it when nothing changed since the last one.
     * Off the Reels/Shorts viewer (frame == null) only layout ids are kept, never text,
     * so things like DMs or comments elsewhere in the app are not recorded.
     */
    /**
     * For an app Nexiris can't read yet. Text is kept only on screens that hold a video player,
     * where the reel's details are; everywhere else (chats, inbox, posts) only layout names.
     */
    @Synchronized
    fun recordUnknownApp(packageName: String, rawNodes: List<ScreenNode>) {
        val video = rawNodes.any { n ->
            listOfNotNull(n.id, n.cls).any { s -> VIDEO_HINTS.any { s.contains(it, ignoreCase = true) } }
        }
        write(packageName, if (video) rawNodes else rawNodes.map { it.copy(text = null, desc = null) }, null)
    }

    @Synchronized
    fun record(packageName: String, rawNodes: List<ScreenNode>, frame: ReelFrame?) {
        val nodes = if (frame != null) rawNodes else rawNodes.map { it.copy(text = null, desc = null) }
        write(packageName, nodes, frame)
    }

    private fun write(packageName: String, nodes: List<ScreenNode>, frame: ReelFrame?) {
        val signature = nodes.hashCode()
        if (signature == lastSignature || full()) return
        lastSignature = signature

        val json = JSONObject()
            .put("t", System.currentTimeMillis())
            .put("pkg", packageName)
            .put("parsed", frame?.let {
                JSONObject()
                    .put("surface", it.surface)
                    .put("creator", it.creator)
                    .put("caption", it.caption)
                    .put("audio", it.audio)
                    .put("ad", it.adLabel)
                    .put("cta", it.cta)
            } ?: JSONObject.NULL)
            .put("nodes", JSONArray().apply {
                nodes.forEach { n ->
                    put(
                        JSONObject()
                            .put("id", n.id ?: JSONObject.NULL)
                            .put("cls", n.cls?.substringAfterLast('.') ?: JSONObject.NULL)
                            .put("text", n.text ?: JSONObject.NULL)
                            .put("desc", n.desc ?: JSONObject.NULL)
                            .put("click", n.clickable)
                            .put("on", n.checked)
                            .put("b", JSONArray(listOf(n.bounds.left, n.bounds.top, n.bounds.right, n.bounds.bottom)))
                    )
                }
            })
        file.appendText(json.toString() + "\n")
        recorded++
    }

    companion object {
        private const val KEY_ENABLED = "capture_enabled"
        private const val KEY_LIMIT = "capture_limit"
        const val DEFAULT_LIMIT = 400

        /** Apps recorded by capture only, to learn their layout before a reader exists. None right now. */
        val CAPTURE_ONLY: Set<String> = emptySet()
        private val VIDEO_HINTS = listOf("video", "player", "exoplayer", "surface")
        val LIMIT_OPTIONS = listOf(400, 1000, 2000, 0)
    }
}
