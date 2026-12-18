package com.nextqubit.nexiris.reels

import com.nextqubit.nexiris.data.AiTopicRow

/**
 * The question asked of on-device AI (Gemini Nano) for reels keywords left in "Other", and how its
 * answer is read back. Pure, so it's unit-tested without a model.
 */
object AiTopicPrompt {

    /** Reels of one creator (or one reel with no creator), asked about together. */
    data class Group(val packageName: String, val creator: String?, val rows: List<AiTopicRow>)

    fun group(rows: List<AiTopicRow>): List<Group> {
        val (withCreator, without) = rows.partition { it.creator != null }
        return withCreator.groupBy { it.packageName to it.creator!! }.map { (k, v) -> Group(k.first, k.second, v) } +
            without.map { Group(it.packageName, null, listOf(it)) }
    }

    /** Groups with nothing to go on are not worth asking about. */
    fun hasText(g: Group): Boolean =
        g.rows.any { !it.caption.isNullOrBlank() || it.hashtags.isNotBlank() || !it.audio.isNullOrBlank() }

    fun build(g: Group, topics: List<String> = TopicClassifier.names): String {
        val app = if (g.packageName.contains("youtube")) "YouTube Shorts" else "Instagram Reels"
        val captions = g.rows.mapNotNull { it.caption?.trim()?.takeIf(String::isNotEmpty) }.distinct().take(3)
        val tags = g.rows.flatMap { it.hashtags.split(' ') }.filter { it.startsWith("#") }.distinct().take(10)
        val songs = g.rows.mapNotNull { it.audio?.trim()?.takeIf(String::isNotEmpty) }.distinct().take(2)
        return buildString {
            appendLine("You sort short videos from $app into one topic.")
            appendLine("Captions may be in English, Hindi or Hinglish.")
            appendLine()
            appendLine("Topics: ${topics.joinToString("; ")}; ${TopicClassifier.OTHER}")
            appendLine()
            g.creator?.let { appendLine("Creator: $it") }
            captions.forEachIndexed { i, c -> appendLine("Caption ${i + 1}: ${c.take(300)}") }
            if (tags.isNotEmpty()) appendLine("Hashtags: ${tags.joinToString(" ")}")
            if (songs.isNotEmpty()) appendLine("Song: ${songs.joinToString(" / ")}")
            appendLine()
            append("Answer with exactly one topic from the list, written exactly as in the list. ")
            append("If none fits or you can't tell, answer ${TopicClassifier.OTHER}.")
        }
    }

    /** The topic named in the answer, or Other when it names none (or more than one). */
    fun parse(answer: String?, topics: List<String> = TopicClassifier.names): String {
        val a = answer?.lowercase()?.trim()?.trim('.', '"', '*', ' ', '\n') ?: return TopicClassifier.OTHER
        topics.firstOrNull { it.lowercase() == a }?.let { return it }
        val named = topics.filter { a.contains(it.lowercase()) }
        if (named.size == 1) return named.single()
        // "Travel" for "Travel & nature": a unique match on the topic's first word.
        val byWord = topics.filter { t ->
            val first = t.lowercase().substringBefore(' ')
            Regex("\\b${Regex.escape(first)}\\b").containsMatchIn(a)
        }
        return byWord.singleOrNull() ?: TopicClassifier.OTHER
    }
}
