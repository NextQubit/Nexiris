package com.nextqubit.nexiris.reels

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Synthetic Reddit screens shaped like a real capture (real view ids and positions, made-up posts). */
class RedditParserTest {

    private fun n(id: String?, desc: String? = null, text: String? = null, b: List<Int>) =
        ScreenNode(id, "View", text, desc, clickable = false, bounds = Box(b[0], b[1], b[2], b[3]))

    private val feedChrome = listOf(
        n("home_screen_surface", b = listOf(0, 173, 1080, 2424)),
        n("feed_lazy_column", b = listOf(0, 173, 1080, 2424)),
    )

    @Test fun readsPostDescriptions() {
        val p = RedditParser.parsePostDesc(
            "From bangalorebikes, Posted 2 days ago, Don't cheap out on riding gear, Image gallery, 284 upvotes, 19 comments, Reposted 0 times",
        )!!
        assertEquals("bangalorebikes", p.subreddit)
        assertEquals("Don't cheap out on riding gear", p.title)
        assertEquals(RedditParser.FEED_IMAGE, p.kind)
        assertFalse(p.promoted)

        val text = RedditParser.parsePostDesc("From pixelfans, Posted 23 hours ago, iPhone, Samsung, or Pixel next?, 1.2k upvotes, 412 comments, Reposted 1 time")!!
        assertEquals("iPhone, Samsung, or Pixel next?", text.title) // commas inside the title survive
        assertEquals(RedditParser.FEED_TEXT, text.kind)

        val ad = RedditParser.parsePostDesc("From some_brand, Promoted post, Learn cloud for free, Video, 0 upvotes, 0 comments")!!
        assertTrue(ad.promoted)
        assertEquals("some_brand", ad.subreddit)
        assertEquals(RedditParser.FEED_VIDEO, ad.kind)
        assertEquals("Learn cloud for free", ad.title)

        assertNull(RedditParser.parsePostDesc("Upvote"))
    }

    @Test fun feedPicksThePostInTheMiddle() {
        val nodes = feedChrome + listOf(
            n("post_unit", b = listOf(0, 110, 1080, 625)),
            n(null, desc = "From cricketfans, Posted 6 hours ago, What a finish, Image gallery, 78 upvotes, 63 comments, Reposted 0 times", b = listOf(0, 173, 1080, 625)),
            n("post_unit", b = listOf(0, 628, 1080, 2256)),
            n(null, desc = "From royalenfield, Posted 16 hours ago, New Himalayan in black, Video, 14 upvotes, 2 comments, Reposted 0 times", b = listOf(0, 628, 1080, 2256)),
            n("promoted_post_unit", b = listOf(0, 2259, 1080, 2424)),
            n(null, desc = "From some_brand, Promoted post, Buy this, Video, 0 upvotes, 0 comments", b = listOf(0, 2259, 1080, 2424)),
        )
        val f = RedditParser.parse(nodes)!!
        assertEquals("r/royalenfield", f.creator)
        assertEquals("New Himalayan in black", f.caption)
        assertEquals(RedditParser.FEED_VIDEO, f.surface)
        assertFalse(f.isAd)
    }

    @Test fun promotedPostIsAnAd() {
        val nodes = feedChrome + listOf(
            n("promoted_post_unit", b = listOf(0, 173, 1080, 2424)),
            n(null, desc = "From some_brand, Promoted post, Buy this, Video, 0 upvotes, 0 comments", b = listOf(0, 173, 1080, 2424)),
        )
        val f = RedditParser.parse(nodes)!!
        assertTrue(f.isAd)
        assertEquals("some_brand", f.creator)
    }

    @Test fun fullScreenVideo() {
        val nodes = listOf(
            n("fbp_screen", b = listOf(0, 0, 1080, 2424)),
            n("content_video_view", desc = "Video, overlays visible", b = listOf(0, 0, 1080, 2150)),
            n("fbp_video", b = listOf(0, 0, 1080, 2150)),
            n(null, desc = "u/someone", b = listOf(121, 1813, 332, 1855)),
            n(null, desc = "Post title, Traffic jam at the junction", b = listOf(42, 1845, 520, 1900)),
            n(null, desc = "Post body, Took 40 minutes", b = listOf(42, 1900, 635, 2026)),
            n(null, desc = "This post has 596 votes", b = listOf(974, 1365, 1028, 1403)),
            n(null, desc = "r slash Bengaluru", b = listOf(384, 184, 696, 310)),
        )
        val f = RedditParser.parse(nodes)!!
        assertEquals(RedditParser.FULL_SCREEN, f.surface)
        assertEquals("r/Bengaluru", f.creator)
        assertEquals("Traffic jam at the junction. Took 40 minutes", f.caption)
        assertFalse(f.isAd)
    }

    @Test fun otherRedditScreensAreNotItems() {
        assertNull(RedditParser.parse(listOf(n("bottom_nav", b = listOf(0, 2200, 1080, 2424)))))
        assertNull(RedditParser.parse(feedChrome + n("post_unit", b = listOf(0, 173, 1080, 900))))
    }
}
