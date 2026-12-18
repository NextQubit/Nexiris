package com.nextqubit.nexiris.reels

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/** Screen rectangle. Our own type (not android.graphics.Rect) so parsers run in plain JVM tests. */
data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val height: Int get() = bottom - top

    fun contains(other: Box, tolerance: Int = 4): Boolean =
        other.left >= left - tolerance && other.top >= top - tolerance &&
            other.right <= right + tolerance && other.bottom <= bottom + tolerance
}

/** A flattened, visible piece of the screen. */
data class ScreenNode(
    val id: String?, // resource name without the "package:id/" prefix
    val cls: String?, // simple class name, e.g. "Button"
    val text: String?,
    val desc: String?,
    val clickable: Boolean,
    val bounds: Box,
    /** Toggle state (isChecked || isSelected): a liked heart, a saved bookmark. */
    val checked: Boolean = false,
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
    val adLabel: String?, // AD_SPONSORED, AD_PAID_PARTNERSHIP or AD_AFFILIATE
    val cta: String?,
    val aiContent: Boolean = false,
    val aiProfile: Boolean = false,
    val liked: Boolean = false,
    val saved: Boolean = false,
    /** ReelView.FOLLOW_* */
    val following: Int = -1,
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
     * Apps fill a reel's details in over a few hundred ms and sometimes drop them for a
     * frame, so a frame that only adds or omits details is still the same reel.
     */
    fun isSameReelAs(other: ReelFrame): Boolean {
        if (key == other.key) return true
        fun compatible(a: String?, b: String?) = a == null || b == null || a == b
        return creator != null && creator == other.creator &&
            compatible(caption?.take(80), other.caption?.take(80)) && compatible(audio, other.audio)
    }

    fun mergedWith(newer: ReelFrame) = ReelFrame(
        surface = surface,
        creator = creator ?: newer.creator,
        caption = caption ?: newer.caption,
        audio = audio ?: newer.audio,
        hashtags = (hashtags + newer.hashtags).distinct(),
        adLabel = adLabel ?: newer.adLabel,
        cta = cta ?: newer.cta,
        aiContent = aiContent || newer.aiContent,
        aiProfile = aiProfile || newer.aiProfile,
        liked = liked || newer.liked,
        saved = saved || newer.saved,
        following = if (newer.following != -1) newer.following else following,
    )

    companion object {
        const val AD_SPONSORED = "Sponsored"
        const val AD_PAID_PARTNERSHIP = "Paid partnership"
        const val AD_AFFILIATE = "Affiliate"
    }
}

/** A sheet opened on top of the current reel: you're still on that reel, engaging with it. */
enum class Overlay { COMMENTS, SHARE }

interface ReelParser {
    val packageName: String
    val displayName: String
    fun parse(nodes: List<ScreenNode>): ReelFrame? // null = not on a reels surface

    /** When [parse] returns null: is a comments/share sheet covering the reel? */
    fun overlay(nodes: List<ScreenNode>): Overlay? = null
}

object ScreenReader {
    private const val MAX_NODES = 700

    fun collect(root: AccessibilityNodeInfo): List<ScreenNode> {
        val out = ArrayList<ScreenNode>(128)
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        val rect = Rect()
        stack.addLast(root)
        while (stack.isNotEmpty() && out.size < MAX_NODES) {
            val node = stack.removeLast()
            if (!node.isVisibleToUser) continue
            node.getBoundsInScreen(rect)
            val text = node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            val desc = node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            val id = node.viewIdResourceName?.substringAfter(":id/")
            if (text != null || desc != null || id != null) {
                out += ScreenNode(
                    id = id,
                    cls = node.className?.toString()?.substringAfterLast('.'),
                    text = text,
                    desc = desc,
                    clickable = node.isClickable,
                    bounds = Box(rect.left, rect.top, rect.right, rect.bottom),
                    checked = node.isChecked || node.isSelected,
                )
            }
            for (i in node.childCount - 1 downTo 0) node.getChild(i)?.let(stack::addLast)
        }
        return out
    }
}

/** Helpers shared by the app-specific parsers. */
internal object Heuristics {
    private val hashtagRegex = Regex("#[\\p{L}\\p{M}\\p{N}_]+")
    private val avatarPrefix = Regex(
        "^(profile picture of|profile photo of|avatar of|go to channel)(\\s+|$)",
        RegexOption.IGNORE_CASE,
    )
    private val avatarSuffix = Regex("('s)?\\s+(profile picture|profile photo|avatar)$", RegexOption.IGNORE_CASE)
    private val verifiedSuffix = Regex(",\\s*verified$", RegexOption.IGNORE_CASE)
    private val counter = Regex("^[\\d.,]+\\s*\\p{L}?$")
    private val notCaptions = setOf("see more", "more", "… more", "show more", "less")

    /** The reel page that fills most of the screen; the next/previous one may peek in. */
    fun mainPage(nodes: List<ScreenNode>, vararg pageIds: String): ScreenNode? =
        nodes.filter { it.id in pageIds }.maxByOrNull { it.bounds.height }

    fun within(nodes: List<ScreenNode>, page: ScreenNode): List<ScreenNode> =
        nodes.filter { page.bounds.contains(it.bounds) }

    /** "Profile picture of alice" → "alice"; "@alice" → "alice"; "a and b" (collab) → "a". */
    fun cleanCreator(raw: String?): String? = raw
        ?.trim()
        ?.replace(avatarPrefix, "")
        ?.replace(avatarSuffix, "")
        ?.replace(verifiedSuffix, "")
        ?.substringBefore(" and ")
        ?.trim()
        ?.removePrefix("@")
        ?.trim()
        ?.takeIf { it.isNotEmpty() }

    /** Drops Instagram's "…" truncation marker and invisible characters. */
    fun cleanCaption(raw: String?): String? = raw
        ?.replace("​", "")
        ?.trim()
        ?.removeSuffix("…")
        ?.trim()
        ?.takeIf { it.isNotEmpty() && it.lowercase() !in notCaptions }

    /** "A · Song  |  B · Song 2" (a remix of several tracks) → first track. */
    fun cleanAudio(raw: String?): String? = raw?.substringBefore("  |  ")?.trim()?.takeIf { it.isNotEmpty() }

    fun isCounter(s: String) = counter.matches(s)

    fun adLabel(labels: List<String>): String? = when {
        labels.any { l ->
            val x = l.lowercase()
            x == "ad" || x == "sponsored" || x.startsWith("sponsored ") || x.startsWith("sponsored·")
        } -> ReelFrame.AD_SPONSORED
        labels.any { it.contains("paid partnership", ignoreCase = true) } -> ReelFrame.AD_PAID_PARTNERSHIP
        else -> null
    }

    /** Call-to-action button text; only meaningful on ads ("Subscribe" on a normal Short isn't one). */
    fun cta(labels: List<String>): String? =
        labels.firstOrNull { it.length <= 30 && it.lowercase().trim() in AdClassifier.knownCtas }

    fun hashtags(vararg texts: String?): List<String> =
        texts.filterNotNull().flatMap { t -> hashtagRegex.findAll(t).map { it.value.lowercase() } }.distinct()
}

/**
 * Instagram Reels ("clips" internally). Layout learned from a device capture:
 * - page: clips_media_component, desc "[Sponsored ]Reel by <user>. Double tap to play or pause."
 * - creator: clips_author_username ("user" or "user, Verified"); collabs read "a and b"
 * - audio / "AI content": unnamed nodes inside clips_author_info_component
 * - caption: unnamed node inside clips_caption_component, truncated with "…"
 * - ads: an "Ad" badge on the page, plus a CTA button like "Shop now"
 */
object InstagramParser : ReelParser {
    override val packageName = "com.instagram.android"
    override val displayName = "Instagram"
    private val reelBy = Regex("^(Sponsored )?Reel by (.+?)\\. Double tap", RegexOption.IGNORE_CASE)

    override fun parse(nodes: List<ScreenNode>): ReelFrame? {
        val page = Heuristics.mainPage(nodes, "clips_media_component") ?: return null
        val scoped = Heuristics.within(nodes, page)
        val labels = scoped.mapNotNull { it.label }

        var sponsoredByDesc = false
        var reelByCreator: String? = null
        for (n in scoped) {
            val m = n.desc?.let(reelBy::find) ?: continue
            reelByCreator = reelByCreator ?: m.groupValues[2]
            if (m.groupValues[1].isNotEmpty()) sponsoredByDesc = true
        }

        val username = scoped.firstOrNull { it.id == "clips_author_username" }?.label
        val creator = Heuristics.cleanCreator(username ?: reelByCreator)

        val captionBox = scoped.firstOrNull { it.id == "clips_caption_component" }?.bounds
        val caption = captionBox?.let { box ->
            scoped.firstNotNullOfOrNull { n ->
                if (n.id == null && box.contains(n.bounds)) Heuristics.cleanCaption(n.label) else null
            }
        }

        val authorBoxes = scoped.filter { it.id == "clips_author_info_component" }.map { it.bounds }
        var audio: String? = null
        var aiContent = false
        var aiProfile = false
        for (n in scoped) {
            val l = n.label ?: continue
            if (n.id != null || authorBoxes.none { it.contains(n.bounds) }) continue
            when {
                l.equals("AI content", ignoreCase = true) -> aiContent = true
                l.equals("AI-generated profile", ignoreCase = true) -> aiProfile = true
                audio == null && (" · " in l || l.contains("original audio", ignoreCase = true)) ->
                    audio = Heuristics.cleanAudio(l)
            }
        }

        val adLabel = if (sponsoredByDesc) ReelFrame.AD_SPONSORED else Heuristics.adLabel(labels)
        return ReelFrame(
            surface = "Instagram Reels",
            creator = creator,
            caption = caption,
            audio = audio,
            hashtags = Heuristics.hashtags(caption),
            adLabel = adLabel,
            cta = if (adLabel == ReelFrame.AD_SPONSORED) Heuristics.cta(labels) else null,
            aiContent = aiContent,
            aiProfile = aiProfile,
            liked = scoped.any { it.id == "like_button" && (it.checked || it.desc.isOneOf("Liked", "Unlike")) },
            saved = scoped.any { it.id == "save_button" && (it.checked || it.desc.isOneOf("Saved", "Remove", "Remove from saved")) },
            following = followState(scoped),
        )
    }

    /**
     * Instagram shows an inline "Follow" button only for accounts you don't follow.
     * "Following" means you do; no button tells us nothing for sure.
     */
    private fun followState(scoped: List<ScreenNode>): Int {
        val button = scoped.firstOrNull { it.id == "inline_follow_button" } ?: return -1
        return when {
            button.text.equals("Follow", ignoreCase = true) -> 0
            button.text.equals("Following", ignoreCase = true) -> 1
            else -> -1
        }
    }

    override fun overlay(nodes: List<ScreenNode>): Overlay? {
        val ids = nodes.mapNotNullTo(HashSet()) { it.id }
        return when {
            ids.any { it.startsWith("comment_composer") || it.startsWith("layout_comment_thread") } -> Overlay.COMMENTS
            ids.any { it.startsWith("direct_private_share") || it.startsWith("direct_share_sheet") } -> Overlay.SHARE
            else -> null
        }
    }
}

/**
 * YouTube Shorts. Layout learned from a device capture:
 * - page: reel_player_page_container (reel_time_bar alone also shows up in search, so it isn't used)
 * - creator: a node labelled "@handle"; caption and the "Artist · Song" button sit below it
 * - live streams in the Shorts feed carry a "LIVE" badge
 * - affiliate product tags: "View product" / "Earns commission"
 */
object YouTubeParser : ReelParser {
    override val packageName = "com.google.android.youtube"
    override val displayName = "YouTube"
    private val skip = setOf("earns commission", "tap to watch live", "live", "view product", "show more")

    override fun parse(nodes: List<ScreenNode>): ReelFrame? {
        val page = Heuristics.mainPage(nodes, "reel_player_page_container") ?: return null
        val scoped = Heuristics.within(nodes, page)
        val labels = scoped.mapNotNull { it.label }

        val creatorNode = scoped.firstOrNull { n ->
            n.label?.let { it.startsWith("@") && ' ' !in it && it.length <= 40 } == true
        }
        val creator = Heuristics.cleanCreator(creatorNode?.label)
            ?: Heuristics.cleanCreator(labels.firstOrNull { it.startsWith("Go to channel", ignoreCase = true) })

        var caption: String? = null
        var audio: String? = null
        if (creatorNode != null) {
            scoped
                .filter { it.id == null && it.label != null && it.bounds.top >= creatorNode.bounds.bottom - 6 && it.bounds.left <= 70 }
                .sortedBy { it.bounds.top }
                .forEach { n ->
                    val l = n.label!!
                    when {
                        l.lowercase() in skip || l.endsWith("watching") || Heuristics.isCounter(l) -> Unit
                        n.cls == "Button" && " · " in l -> if (audio == null) audio = Heuristics.cleanAudio(l)
                        caption == null -> caption = Heuristics.cleanCaption(l)
                    }
                }
        }

        val live = labels.any { it == "LIVE" }
        val affiliate = labels.any { it.equals("Earns commission", true) || it.equals("View product", true) }
        val adLabel = Heuristics.adLabel(labels) ?: if (affiliate) ReelFrame.AD_AFFILIATE else null

        return ReelFrame(
            surface = if (live) "YouTube Live" else "YouTube Shorts",
            creator = creator,
            caption = caption,
            audio = audio,
            hashtags = Heuristics.hashtags(caption),
            adLabel = adLabel,
            cta = if (adLabel == ReelFrame.AD_SPONSORED) Heuristics.cta(labels) else null,
            liked = scoped.any { it.checked && it.label?.startsWith("like this video", ignoreCase = true) == true },
            saved = scoped.any { it.checked && it.label.isOneOf("Save", "Saved") },
            following = when {
                labels.any { it.startsWith("Subscribe to", ignoreCase = true) } -> 0
                labels.any { it.startsWith("Unsubscribe", ignoreCase = true) || it.equals("Subscribed", ignoreCase = true) } -> 1
                else -> -1
            },
        )
    }
}

/**
 * Reddit. Layout learned from a device capture (Compose, so most nodes are plain Views):
 * - home/subreddit feed: each post is one node whose desc reads
 *   "From <subreddit>, Posted 3 hours ago, <title>, [Video|Image gallery|Image|Link], 14 upvotes, 2 comments, ..."
 *   Ads read "From <advertiser>, Promoted post, <title>, Video, ...". The post nearest the middle
 *   of the feed is the one you're looking at, so scrolling counts each post once.
 * - full-screen player: fbp_screen; content_video_view desc "Video, ..." or "Image, ...";
 *   header desc "r slash <subreddit>"; title desc "Post title, <title>".
 * The subreddit is used as the "creator", so topics, the AI and "Sort these yourself" all work on it.
 */
object RedditParser : ReelParser {
    override val packageName = "com.reddit.frontpage"
    override val displayName = "Reddit"

    const val FEED_VIDEO = "Reddit · video posts"
    const val FEED_IMAGE = "Reddit · image posts"
    const val FEED_TEXT = "Reddit · text & link posts"
    const val FULL_SCREEN = "Reddit · full screen"

    private val head = Regex("^From (.+?), (Posted [^,]*?ago|Promoted post), (.*)$", RegexOption.DOT_MATCHES_ALL)
    private val tailCount = Regex(",\\s*(Reposted \\d[\\d,.]*\\s*\\p{L}*\\s*times?|\\d[\\d,.]*\\s*\\p{L}?\\s*(upvotes?|votes?|comments?)|Vote|Upvote)\\s*$", RegexOption.IGNORE_CASE)
    private val typeTail = Regex(",\\s*(Video|Image gallery|Image|Gallery|GIF|Link)\\s*$", RegexOption.IGNORE_CASE)

    /** One feed post read from its description. */
    data class FeedPost(val subreddit: String, val title: String?, val kind: String, val promoted: Boolean)

    fun parsePostDesc(desc: String): FeedPost? {
        val m = head.find(desc.trim()) ?: return null
        var rest = m.groupValues[3]
        while (true) {
            val t = tailCount.find(rest) ?: break
            rest = rest.substring(0, t.range.first)
        }
        val type = typeTail.find(rest)
        val kind = when (type?.groupValues?.get(1)?.lowercase()) {
            "video", "gif" -> FEED_VIDEO
            "image gallery", "image", "gallery" -> FEED_IMAGE
            else -> FEED_TEXT
        }
        if (type != null) rest = rest.substring(0, type.range.first)
        return FeedPost(
            subreddit = m.groupValues[1].trim(),
            title = Heuristics.cleanCaption(rest),
            kind = kind,
            promoted = m.groupValues[2].startsWith("Promoted"),
        )
    }

    override fun parse(nodes: List<ScreenNode>): ReelFrame? =
        if (nodes.any { it.id == "fbp_screen" }) fullScreen(nodes) else feed(nodes)

    private fun fullScreen(nodes: List<ScreenNode>): ReelFrame? {
        val page = Heuristics.mainPage(nodes, "content_video_view") ?: return null
        val scoped = Heuristics.within(nodes, page)
        val sub = nodes.firstNotNullOfOrNull { n ->
            n.desc?.takeIf { it.startsWith("r slash ", ignoreCase = true) }?.substring(8)?.trim()
        }
        val title = scoped.firstNotNullOfOrNull { n ->
            n.desc?.takeIf { it.startsWith("Post title, ") }?.removePrefix("Post title, ")
        }
        val body = scoped.firstNotNullOfOrNull { n ->
            n.desc?.takeIf { it.startsWith("Post body, ") }?.removePrefix("Post body, ")
        }
        val labels = scoped.mapNotNull { it.label }
        val promoted = labels.any { it.equals("Promoted", true) || it.contains("Promoted post", true) }
        val caption = Heuristics.cleanCaption(listOfNotNull(title, body?.take(200)).joinToString(". ").ifEmpty { null })
        return ReelFrame(
            surface = FULL_SCREEN,
            creator = sub?.let { "r/$it" },
            caption = caption,
            audio = null,
            hashtags = Heuristics.hashtags(caption),
            adLabel = if (promoted) ReelFrame.AD_SPONSORED else null,
            cta = if (promoted) Heuristics.cta(labels) else null,
        )
    }

    private fun feed(nodes: List<ScreenNode>): ReelFrame? {
        if (nodes.none { it.id == "post_unit" || it.id == "promoted_post_unit" }) return null
        val posts = nodes.mapNotNull { n -> n.desc?.let(::parsePostDesc)?.let { n to it } }
        if (posts.isEmpty()) return null
        val area = nodes.firstOrNull { it.id == "feed_lazy_column" }?.bounds
            ?: Box(0, 0, 0, posts.maxOf { it.first.bounds.bottom })
        val middle = (area.top + area.bottom) / 2
        val (_, post) = posts.firstOrNull { (n, _) -> n.bounds.top <= middle && n.bounds.bottom >= middle }
            ?: posts.maxBy { it.first.bounds.height }
        return ReelFrame(
            surface = post.kind,
            creator = if (post.promoted) post.subreddit else "r/${post.subreddit}",
            caption = post.title,
            audio = null,
            hashtags = Heuristics.hashtags(post.title),
            adLabel = if (post.promoted) ReelFrame.AD_SPONSORED else null,
            cta = null,
        )
    }
}

private fun String?.isOneOf(vararg options: String) = this != null && options.any { equals(it, ignoreCase = true) }

object ReelParsers {
    val all: List<ReelParser> = listOf(InstagramParser, YouTubeParser, RedditParser)
    private val byPackage = all.associateBy { it.packageName }

    fun forPackage(pkg: String?): ReelParser? = pkg?.let(byPackage::get)
}
