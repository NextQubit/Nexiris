package com.nextqubit.nexiris.reels

import com.nextqubit.nexiris.data.AiTopicRow
import com.nextqubit.nexiris.data.CreatorTopic
import com.nextqubit.nexiris.data.ReelTopicRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiTopicPromptTest {
    private val ig = "com.instagram.android"
    private fun row(id: String, creator: String?, caption: String?, tags: String = "", audio: String? = null) =
        AiTopicRow(id, ig, creator, caption, tags, audio)

    @Test fun readsTheTopicBack() {
        assertEquals("Travel & nature", AiTopicPrompt.parse("Travel & nature"))
        assertEquals("Travel & nature", AiTopicPrompt.parse("  travel & nature.\n"))
        assertEquals("Travel & nature", AiTopicPrompt.parse("Topic: **Travel & Nature**"))
        assertEquals("Travel & nature", AiTopicPrompt.parse("Travel"))
        assertEquals("Other", AiTopicPrompt.parse("Other"))
        assertEquals("Other", AiTopicPrompt.parse("I'm not sure"))
        assertEquals("Other", AiTopicPrompt.parse(null))
        // Two topics named: no guess.
        assertEquals("Other", AiTopicPrompt.parse("Food or Travel & nature"))
    }

    @Test fun groupsByCreator() {
        val groups = AiTopicPrompt.group(listOf(row("1", "a", "x"), row("2", "a", "y"), row("3", null, "z")))
        assertEquals(2, groups.size)
        assertEquals(2, groups.first { it.creator == "a" }.rows.size)
    }

    @Test fun promptHasTheDetailsAndTheList() {
        val g = AiTopicPrompt.group(listOf(row("1", "hill.walker", "पहाड़ों में पहली बर्फ", "#weekend", "Someone · Original audio"))).single()
        val p = AiTopicPrompt.build(g)
        assertTrue(p.contains("Creator: hill.walker"))
        assertTrue(p.contains("पहाड़ों में पहली बर्फ"))
        assertTrue(p.contains("#weekend"))
        assertTrue(p.contains("Travel & nature"))
        assertTrue(AiTopicPrompt.hasText(g))
        assertFalse(AiTopicPrompt.hasText(AiTopicPrompt.group(listOf(row("2", "b", null))).single()))
    }

    @Test fun resolverUsesAiTopicButYourChoiceWins() {
        val rows = listOf(
            ReelTopicRow("1", ig, "snowfan", "पहली बर्फ", false, "Other", "", aiTopic = "Travel & nature"),
            ReelTopicRow("2", ig, "snowfan", "😍", false, "Other", ""),
            ReelTopicRow("3", ig, "chef", "hmm", false, "Other", "", aiTopic = "Food"),
        )
        val updates = TopicResolver.resolve(rows, listOf(CreatorTopic(ig, "chef", "Comedy & memes", 0)))
            .associateBy { it.id }
        assertEquals("Travel & nature", updates["1"]!!.topic)
        assertEquals("Travel & nature", updates["2"]!!.topic) // creator memory from the AI's pick
        assertEquals("Comedy & memes", updates["3"]!!.topic)
    }
}
