package com.nextqubit.nexiris.reels

import com.nextqubit.nexiris.data.CreatorTopic
import com.nextqubit.nexiris.data.ReelTopicRow
import org.junit.Assert.assertEquals
import org.junit.Test

class TopicResolverTest {
    private val ig = "com.instagram.android"
    private fun row(id: String, creator: String?, caption: String?, topic: String = "Other", ad: Boolean = false) =
        ReelTopicRow(id, ig, creator, caption, ad, topic, "")

    @Test fun creatorMemoryFillsVagueCaptions() {
        val rows = listOf(
            row("1", "bike_guy", "Weekend ride #royalenfield #himalayan"),
            row("2", "bike_guy", "Superscooty😍"),
            row("3", "someone", "🤡"),
        )
        val updates = TopicResolver.resolve(rows, emptyList()).associateBy { it.id }
        assertEquals("Cars & bikes", updates["1"]!!.topic)
        assertEquals("Cars & bikes", updates["2"]!!.topic) // learned from the creator's other reel
        assertEquals(null, updates["3"]) // stays Other: nothing changed, no update
    }

    @Test fun yourChoiceWinsOverEverything() {
        val rows = listOf(row("1", "chef", "Best street food #foodie"), row("2", "chef", "lol"))
        val updates = TopicResolver.resolve(rows, listOf(CreatorTopic(ig, "chef", "Comedy & memes", 0)))
        assertEquals(listOf("Comedy & memes", "Comedy & memes"), updates.sortedBy { it.id }.map { it.topic })
    }

    @Test fun hashtagsAreReExtracted() {
        val rows = listOf(ReelTopicRow("1", ig, "x", "यात्रा #ऋषिकेश", false, "Other", "#ऋष"))
        assertEquals("#ऋषिकेश", TopicResolver.resolve(rows, emptyList()).single().hashtags)
    }
}
