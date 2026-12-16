package com.nextqubit.nexiris.reels

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/** A flattened, visible piece of the screen. */
data class ScreenNode(
    val id: String?, // resource name without the "package:id/" prefix
    val cls: String?,
    val text: String?,
    val desc: String?,
    val clickable: Boolean,
    val bounds: Rect,
) {
    val label: String? get() = text ?: desc
}

/** What's on screen for one reel/short at one moment. */
data class ReelFrame(
    val surface: String,
    val creator: String?,
    val caption: String?,
    val audio: String?,
    val hashtags: List<String>,
    val adLabel: String?, // "Sponsored" or "Paid partnership"
    val cta: String?,
) {
    val isAd: Boolean get() = adLabel == AD_SPONSORED

    /** Identity of the item; null when there's nothing to tell reels apart by. */
    val key: String?
        get() = if (creator == null && caption == null && audio == null) {
            null
        } else {
            listOf(creator.orEmpty(), caption?.take(80).orEmpty(), audio.orEmpty()).joinToString("|")
        }

    /**
     * Apps fill a reel's details in over a few hundred ms (caption first, audio later),
     * so a frame that only adds details to the current one is the same reel.
     */
    fun isSameReelAs(other: ReelFrame): Boolean {
        if (key == other.key) return true
        fun compatible(a: String?, b: String?) = a == null || b == null || a == b
        return creator != null && creator == other.creator &&
            compatible(caption, other.caption) && compatible(audio, other.audio)
    }

    fun mergedWith(newer: ReelFrame) = ReelFrame(
        surface = surface,
        creator = creator ?: newer.creator,
        caption = caption ?: newer.caption,
        audio = audio ?: newer.audio,
        hashtags = (hashtags + newer.hashtags).distinct(),
        adLabel = adLabel ?: newer.adLabel,
        cta = cta ?: newer.cta,
    )

    companion object {
        const val AD_SPONSORED = "Sponsored"
        const val AD_PAID_PARTNERSHIP = "Paid partnership"
    }
}

interface ReelParser {
    val packageName: String
    fun parse(nodes: List<ScreenNode>): ReelFrame? // null = not on a reels surface
}

object ScreenReader {
    private const val MAX_NODES = 700

    fun collect(root: AccessibilityNodeInfo): List<ScreenNode> {
        val out = ArrayList<ScreenNode>(128)
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.addLast(root)
        while (stack.isNotEmpty() && out.size < MAX_NODES) {
            val node = stack.removeLast()
            if (!node.isVisibleToUser) continue
            val bounds = Rect().also(node::getBoundsInScreen)
            val text = node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            val desc = node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            val id = node.viewIdResourceName?.substringAfter(":id/")
            if (text != null || desc != null || id != null) {
                out += ScreenNode(id, node.className?.toString(), text, desc, node.isClickable, bounds)
            }
            for (i in node.childCount - 1 downTo 0) node.getChild(i)?.let(stack::addLast)
        }
        return out
    }
}

/** Helpers shared by the app-specific parsers. */
internal object Heuristics {
    private val counterRegex = Regex("^[\\d.,]+\\s*[KkMmBbLl]?$|^[\\d.,]+\\s*(lakh|cr|crore)$", RegexOption.IGNORE_CASE)
    private val hashtagRegex = Regex("#[\\p{L}\\p{N}_]+")
    private val uiWords = setOf(
        "like", "comment", "comments", "share", "send", "remix", "follow", "following", "more",
        "subscribe", "subscribed", "save", "reels", "shorts", "home", "search", "profile",
        "dislike", "audio", "original audio", "back", "camera", "create", "subscriptions",
        "you", "explore", "messages", "notifications", "mute", "unmute", "pause", "play",
    )

    fun idHas(node: ScreenNode, vararg parts: String): Boolean {
        val id = node.id ?: return false
        return parts.any { id.contains(it, ignoreCase = true) }
    }

    fun firstLabel(nodes: List<ScreenNode>, vararg idParts: String): String? =
        nodes.firstOrNull { idHas(it, *idParts) && it.label != null }?.label

    fun adLabel(nodes: List<ScreenNode>): String? {
        for (n in nodes) {
            for (s in listOfNotNull(n.text, n.desc)) {
                val l = s.lowercase()
                if (l == "sponsored" || l.startsWith("sponsored ·") || l.startsWith("sponsored•") ||
                    l == "ad" || l.startsWith("ad ·") || l.startsWith("ad•")
                ) return ReelFrame.AD_SPONSORED
                if (l.contains("paid partnership")) return ReelFrame.AD_PAID_PARTNERSHIP
            }
        }
        return null
    }

    fun cta(nodes: List<ScreenNode>): String? = nodes.firstNotNullOfOrNull { n ->
        listOfNotNull(n.text, n.desc).firstOrNull { s ->
            s.length <= 30 && AdClassifier.knownCtas.any { cta ->
                s.equals(cta, ignoreCase = true) || s.lowercase().startsWith("$cta ")
            }
        }
    }

    private val avatarPrefix = Regex("^(profile picture of|profile photo of|avatar of|go to channel)(\\s+|$)", RegexOption.IGNORE_CASE)
    private val avatarSuffix = Regex("('s)?\\s+(profile picture|profile photo|avatar)$", RegexOption.IGNORE_CASE)

    /** "Profile picture of alice" → "alice"; "@alice" → "alice". */
    fun cleanCreator(raw: String?): String? = raw
        ?.trim()
        ?.replace(avatarPrefix, "")
        ?.replace(avatarSuffix, "")
        ?.removePrefix("@")
        ?.trim()
        ?.takeIf { it.isNotEmpty() }

    fun handleCreator(nodes: List<ScreenNode>): String? =
        nodes.firstNotNullOfOrNull { n -> n.text?.takeIf { it.startsWith("@") && it.length in 3..40 && ' ' !in it } }
            ?.removePrefix("@")

    fun isContentText(s: String): Boolean {
        val l = s.lowercase()
        return s.length >= 4 && !counterRegex.matches(s) && l !in uiWords && !l.startsWith("@")
    }

    /** The longest piece of non-UI text: on reels screens that is nearly always the caption. */
    fun longestText(nodes: List<ScreenNode>, exclude: Set<String?>): String? =
        nodes.mapNotNull { it.text }
            .filter { isContentText(it) && it !in exclude && it.length >= 12 }
            .maxByOrNull { it.length }

    fun hashtags(vararg texts: String?): List<String> =
        texts.filterNotNull().flatMap { t -> hashtagRegex.findAll(t).map { it.value.lowercase() } }.distinct()
}

/**
 * Instagram calls Reels "clips" internally; the Reels viewer's views have ids like
 * clips_viewer_view_pager, clips_author_username, clips_caption...
 * These are best guesses until tuned with a capture from the device.
 */
object InstagramParser : ReelParser {
    override val packageName = "com.instagram.android"
    private val reelByRegex = Regex("^Reel by ([^.,·]+)", RegexOption.IGNORE_CASE)

    override fun parse(nodes: List<ScreenNode>): ReelFrame? {
        val onReels = nodes.any { Heuristics.idHas(it, "clips_viewer", "clips_video", "clips_media", "clips_ufi") } ||
            nodes.any { n -> n.desc?.let(reelByRegex::containsMatchIn) == true }
        if (!onReels) return null

        val creator = Heuristics.firstLabel(nodes, "clips_author_username", "author_username", "clips_author")
            ?: nodes.firstNotNullOfOrNull { n -> n.desc?.let { reelByRegex.find(it)?.groupValues?.get(1)?.trim() } }
            ?: Heuristics.firstLabel(nodes, "username")
            ?: Heuristics.handleCreator(nodes)
        val audio = Heuristics.firstLabel(nodes, "clips_audio", "audio_attribution", "music_attribution")
            ?: nodes.firstNotNullOfOrNull { n -> n.label?.takeIf { it.contains("original audio", ignoreCase = true) } }
        val caption = Heuristics.firstLabel(nodes, "clips_caption", "caption")
            ?: Heuristics.longestText(nodes, setOf(creator, audio))

        return ReelFrame(
            surface = "Instagram Reels",
            creator = Heuristics.cleanCreator(creator),
            caption = caption,
            audio = audio,
            hashtags = Heuristics.hashtags(caption),
            adLabel = Heuristics.adLabel(nodes),
            cta = Heuristics.cta(nodes),
        )
    }
}

/** YouTube's Shorts player uses "reel" ids: reel_recycler, reel_player_page_container, ... */
object YouTubeParser : ReelParser {
    override val packageName = "com.google.android.youtube"

    override fun parse(nodes: List<ScreenNode>): ReelFrame? {
        val onShorts = nodes.any { Heuristics.idHas(it, "reel_", "shorts_player", "shorts_video") }
        if (!onShorts) return null

        val creator = Heuristics.handleCreator(nodes)
            ?: Heuristics.firstLabel(nodes, "reel_channel_name", "channel_name", "reel_channel")
        val audio = Heuristics.firstLabel(nodes, "reel_sound", "sound_metadata", "music")
            ?: nodes.firstNotNullOfOrNull { n -> n.label?.takeIf { it.contains("original sound", ignoreCase = true) } }
        val caption = Heuristics.firstLabel(nodes, "reel_multi_format_title", "reel_title", "shorts_title")
            ?: Heuristics.longestText(nodes, setOf(creator, audio))

        return ReelFrame(
            surface = "YouTube Shorts",
            creator = Heuristics.cleanCreator(creator),
            caption = caption,
            audio = audio,
            hashtags = Heuristics.hashtags(caption),
            adLabel = Heuristics.adLabel(nodes),
            cta = Heuristics.cta(nodes),
        )
    }
}

object ReelParsers {
    val all: List<ReelParser> = listOf(InstagramParser, YouTubeParser)
    private val byPackage = all.associateBy { it.packageName }

    fun forPackage(pkg: String?): ReelParser? = pkg?.let(byPackage::get)
}
