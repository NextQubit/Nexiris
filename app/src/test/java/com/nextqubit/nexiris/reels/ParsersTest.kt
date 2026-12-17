package com.nextqubit.nexiris.reels

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Synthetic screens shaped like real Instagram / YouTube captures (made-up names and text,
 * real view ids and positions), so the parsers are checked without storing anyone's feed.
 */
class ParsersTest {

    private fun n(id: String?, cls: String, text: String? = null, desc: String? = null, b: List<Int>, checked: Boolean = false) =
        ScreenNode(id, cls, text, desc, clickable = true, bounds = Box(b[0], b[1], b[2], b[3]), checked = checked)

    private val igNav = listOf(
        n("feed_tab", "FrameLayout", desc = "Home", b = listOf(63, 2193, 253, 2319)),
        n("clips_tab", "FrameLayout", desc = "Reels", b = listOf(253, 2193, 444, 2319)),
    )

    private fun igReel(
        user: String,
        caption: String,
        audio: String? = null,
        sponsored: Boolean = false,
        ai: Boolean = false,
        top: Int = 173,
        bottom: Int = 2182,
    ): List<ScreenNode> {
        val y = bottom - 286 // author row sits near the bottom of the page
        return listOfNotNull(
            n("clips_media_component", "ViewGroup", desc = "Reel by $user. Double tap to play or pause.", b = listOf(0, top, 1080, bottom)),
            n("clips_video_container", "FrameLayout", desc = (if (sponsored) "Sponsored " else "") + "Reel by $user. Double tap to play or pause.", b = listOf(0, top + 194, 1080, bottom - 195)),
            n("clips_author_info_component", "ViewGroup", b = listOf(42, y, 943, y + 162)),
            n("clips_author_profile_pic", "Button", desc = "Profile picture of $user", b = listOf(52, y + 41, 147, y + 136)),
            n("clips_author_username", "Button", text = "$user, Verified", b = listOf(157, y + 24, 486, y + 72)),
            audio?.let { n(null, "Button", desc = it, b = listOf(157, y + 80, 580, y + 118)) },
            if (ai) n(null, "ViewGroup", desc = "AI content", b = listOf(157, y + 120, 400, y + 150)) else null,
            n("inline_follow_button", "TextView", text = "Follow", b = listOf(502, y + 51, 679, y + 127)),
            n("clips_caption_component", "ViewGroup", b = listOf(42, y + 146, 943, y + 220)),
            n(null, "ViewGroup", desc = "$caption …", b = listOf(42, y + 157, 943, y + 220)),
            n("comment_count", "Button", text = "Comment number is 8. View comments", b = listOf(943, y - 120, 1059, y - 58)),
            if (sponsored) n(null, "Button", desc = "Shop now", b = listOf(42, y - 100, 357, y - 16)) else null,
            if (sponsored) n(null, "ViewGroup", text = "Ad", b = listOf(981, bottom - 77, 1020, bottom - 34)) else null,
        )
    }

    @Test fun instagramReel() {
        val f = InstagramParser.parse(igReel("space_facts", "What if a star exploded tonight? #space", "Some Band · Golden Song") + igNav)!!
        assertEquals("Instagram Reels", f.surface)
        assertEquals("space_facts", f.creator)
        assertEquals("What if a star exploded tonight? #space", f.caption)
        assertEquals("Some Band · Golden Song", f.audio)
        assertEquals(listOf("#space"), f.hashtags)
        assertNull(f.adLabel)
        assertNull(f.cta)
        assertFalse(f.aiContent)
    }

    @Test fun instagramAd() {
        val f = InstagramParser.parse(igReel("shirt_brand", "Classic shirts, 50% off", sponsored = true) + igNav)!!
        assertEquals("shirt_brand", f.creator)
        assertTrue(f.isAd)
        assertEquals("Shop now", f.cta)
        assertEquals("Buy / shop", AdClassifier.formatFor(f.cta))
    }

    @Test fun instagramIgnoresTheNextReelPeekingIn() {
        // Main reel fills most of the screen; the next one (an ad) peeks in at the bottom.
        val screen = igReel("main_user", "Main caption", top = 173, bottom = 1976) +
            igReel("next_brand", "Next caption", sponsored = true, top = 1976, bottom = 2182) + igNav
        val f = InstagramParser.parse(screen)!!
        assertEquals("main_user", f.creator)
        assertEquals("Main caption", f.caption)
        assertFalse(f.isAd)
    }

    @Test fun instagramAiContentAndRemixAudio() {
        val f = InstagramParser.parse(igReel("cat_memes", "Gym problems #meme", "A · Song One  |  B · Song Two", ai = true))!!
        assertTrue(f.aiContent)
        assertEquals("A · Song One", f.audio)
    }

    @Test fun instagramOffReels() {
        assertNull(InstagramParser.parse(igNav))
    }

    private val ytPage = n("reel_player_page_container", "FrameLayout", b = listOf(0, 173, 1080, 2203))

    @Test fun youtubeShortWithProductTag() {
        val f = YouTubeParser.parse(
            listOf(
                ytPage,
                n(null, "Button", desc = "View product", b = listOf(21, 1487, 420, 1758)),
                n(null, "Button", desc = "Go to channel @kitchen_gal", b = listOf(42, 1858, 126, 1942)),
                n(null, "Button", desc = "@kitchen_gal", b = listOf(147, 1858, 403, 1942)),
                n(null, "Button", desc = "Subscribe to @kitchen_gal.", b = listOf(403, 1858, 609, 1942)),
                n(null, "View", desc = "Best kitchen tool set #kitchenhacks​ #amazonfinds​", b = listOf(42, 1964, 912, 2011)),
                n(null, "View", desc = "Earns commission", b = listOf(42, 2022, 912, 2065)),
                n(null, "Button", desc = "Old Song · Two Singers", b = listOf(42, 2092, 907, 2155)),
                n(null, "Button", desc = "View 6 comments", b = listOf(912, 1402, 1080, 1560)),
            )
        )!!
        assertEquals("YouTube Shorts", f.surface)
        assertEquals("kitchen_gal", f.creator)
        assertEquals("Best kitchen tool set #kitchenhacks #amazonfinds", f.caption)
        assertEquals("Old Song · Two Singers", f.audio)
        assertEquals(listOf("#kitchenhacks", "#amazonfinds"), f.hashtags)
        assertEquals(ReelFrame.AD_AFFILIATE, f.adLabel)
        assertFalse(f.isAd)
        assertNull("Subscribe isn't an ad CTA", f.cta)
    }

    @Test fun youtubeLive() {
        val f = YouTubeParser.parse(
            listOf(
                ytPage,
                n(null, "ViewGroup", text = "LIVE", b = listOf(68, 1950, 121, 1980)),
                n(null, "ViewGroup", text = "@quiz_teacher", b = listOf(168, 1877, 500, 1982)),
                n(null, "ViewGroup", text = "History revision marathon | MCQ practice", b = listOf(42, 1993, 1038, 2087)),
                n(null, "ViewGroup", desc = "20 watching", b = listOf(42, 2109, 1038, 2160)),
            )
        )!!
        assertEquals("YouTube Live", f.surface)
        assertEquals("quiz_teacher", f.creator)
        assertEquals("History revision marathon | MCQ practice", f.caption)
    }

    @Test fun youtubeSearchWithTimeBarIsNotShorts() {
        val searchScreen = listOf(
            n("reel_time_bar", "View", b = listOf(0, 2100, 1080, 2110)),
            n("search_edit_text", "EditText", text = "some search", b = listOf(150, 180, 900, 290)),
        )
        assertNull(YouTubeParser.parse(searchScreen))
    }

    @Test fun youtubeEmptyFeedHasNoKey() {
        val f = YouTubeParser.parse(
            listOf(ytPage, n(null, "TextView", text = "Your watch history is off", b = listOf(42, 1000, 1038, 1100)))
        )!!
        assertNull(f.key)
    }

    @Test fun instagramFollowLikeAndAiProfile() {
        val y = 2182 - 286
        val f = InstagramParser.parse(
            igReel("ai_persona", "Morning routine") + listOf(
                n(null, "ViewGroup", desc = "AI-generated profile", b = listOf(157, y + 120, 400, y + 150)),
                n("like_button", "Button", desc = "Like", b = listOf(943, 1000, 1059, 1100), checked = true),
                n("save_button", "Button", desc = "Save", b = listOf(943, 1300, 1059, 1400)),
            )
        )!!
        assertTrue(f.aiProfile)
        assertTrue(f.liked)
        assertFalse(f.saved)
        assertEquals(0, f.following) // the inline "Follow" button is showing
    }

    @Test fun instagramSheetsAreOverlays() {
        val comments = listOf(
            n("bottom_sheet_container", "FrameLayout", b = listOf(0, 600, 1080, 2400)),
            n("comment_composer_parent_updated", "ViewGroup", b = listOf(0, 2200, 1080, 2400)),
        )
        val share = listOf(n("direct_private_share_recipients_recycler_view", "RecyclerView", b = listOf(0, 900, 1080, 2400)))
        assertNull(InstagramParser.parse(comments))
        assertEquals(Overlay.COMMENTS, InstagramParser.overlay(comments))
        assertEquals(Overlay.SHARE, InstagramParser.overlay(share))
        assertNull(InstagramParser.overlay(igNav))
    }

    @Test fun youtubeSubscribeAndLike() {
        val f = YouTubeParser.parse(
            listOf(
                ytPage,
                n(null, "Button", desc = "@chan", b = listOf(147, 1858, 403, 1942)),
                n(null, "Button", desc = "Subscribe to @chan.", b = listOf(403, 1858, 609, 1942)),
                n(null, "RadioButton", desc = "like this video along with 5 other people", b = listOf(912, 900, 1080, 1050), checked = true),
            )
        )!!
        assertEquals(0, f.following)
        assertTrue(f.liked)
    }
}
