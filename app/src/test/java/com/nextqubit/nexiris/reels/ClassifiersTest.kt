package com.nextqubit.nexiris.reels

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClassifiersTest {

    @Test fun topicFromHashtags() {
        assertEquals("Cricket & sports", TopicClassifier.classify("What a finish #cricket #ipl"))
        assertEquals("Cars & bikes", TopicClassifier.classify("Sunday ride on the #himalayan450 #royalenfield"))
        assertEquals("Food", TopicClassifier.classify("Best street food in Delhi #foodie"))
    }

    @Test fun shortKeywordsNeedWholeWords() {
        // "ai" must not match inside "said"; "goal" must not match "couplegoals".
        assertEquals(TopicClassifier.OTHER, TopicClassifier.classify("she said hello"))
        assertEquals("Relationships", TopicClassifier.classify("#couplegoals forever"))
    }

    @Test fun blankIsOther() {
        assertEquals(TopicClassifier.OTHER, TopicClassifier.classify(""))
    }

    @Test fun adFormatFromCta() {
        assertEquals("App install", AdClassifier.formatFor("Install now"))
        assertEquals("Shopping", AdClassifier.formatFor("Shop now"))
        assertEquals("Lead / sign-up", AdClassifier.formatFor("Apply now"))
        assertEquals("Awareness / traffic", AdClassifier.formatFor("Learn more"))
        assertEquals("Unknown", AdClassifier.formatFor(null))
    }

    @Test fun adCategory() {
        assertEquals("Finance & loans", AdClassifier.categoryFor("Instant personal loan in 5 minutes"))
        assertEquals("General", AdClassifier.categoryFor("Something new"))
    }

    private fun frame(creator: String?, caption: String?, audio: String? = null) =
        ReelFrame("Instagram Reels", creator, caption, audio, emptyList(), null, null)

    @Test fun detailsFillingInIsSameReel() {
        val early = frame("alice", null)
        val later = frame("alice", "my caption", "Original audio")
        assertTrue(early.isSameReelAs(later))
        assertEquals("my caption", early.mergedWith(later).caption)
    }

    @Test fun differentCreatorOrCaptionIsNewReel() {
        assertFalse(frame("alice", "a").isSameReelAs(frame("bob", "a")))
        assertFalse(frame("alice", "a").isSameReelAs(frame("alice", "b")))
    }

    @Test fun noDetailsMeansNoKey() {
        assertEquals(null, frame(null, null).key)
    }

    @Test fun creatorCleanup() {
        assertEquals("pixel_.stream", Heuristics.cleanCreator("Profile picture of pixel_.stream"))
        assertEquals("alice", Heuristics.cleanCreator("@alice"))
        assertEquals("bob", Heuristics.cleanCreator("bob's profile picture"))
        assertEquals(null, Heuristics.cleanCreator("Profile picture of "))
    }
}
