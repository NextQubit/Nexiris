package com.nextqubit.nexiris.reels

import android.content.Context
import androidx.core.content.edit
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nextqubit.nexiris.container
import com.nextqubit.nexiris.data.CreatorTopic
import com.nextqubit.nexiris.data.ReelTopicRow

data class TopicUpdate(val id: String, val topic: String, val hashtags: String)

/**
 * Decides every reel's topic, in this order:
 * 1. the topic you chose for its creator ("teach it"),
 * 2. keywords in its caption, creator name and hashtags (then its song, if it names one),
 * 3. the topic on-device AI picked for it, if that's switched on,
 * 4. its creator's usual topic ("creator memory": most common keyword or AI topic of their other reels).
 * Pure function of the data, so the whole history can be re-sorted whenever the rules improve.
 */
object TopicResolver {

    fun resolve(rows: List<ReelTopicRow>, overrides: List<CreatorTopic>): List<TopicUpdate> {
        val chosen = overrides.associate { (it.packageName to it.creator) to it.topic }

        val prepared = rows.map { r ->
            val tags = if (r.caption != null) Heuristics.hashtags(r.caption).joinToString(" ") else r.hashtags
            val text = listOfNotNull(r.caption, r.creator, tags).joinToString(" ")
            val keyword = TopicClassifier.classify(text, r.creator, r.audio)
            val found = if (keyword == TopicClassifier.OTHER) r.aiTopic ?: keyword else keyword
            Triple(r, tags, found)
        }

        val memory: Map<Pair<String, String>, String> = prepared
            .filter { (r, _, kw) -> !r.isAd && r.creator != null && kw != TopicClassifier.OTHER }
            .groupBy({ (r, _, _) -> r.packageName to r.creator!! }, { it.third })
            .mapValues { (_, topics) -> topics.groupingBy { it }.eachCount().maxBy { it.value }.key }

        return prepared.mapNotNull { (r, tags, kw) ->
            val key = r.creator?.let { r.packageName to it }
            val topic = key?.let(chosen::get)
                ?: kw.takeIf { it != TopicClassifier.OTHER }
                ?: key?.let(memory::get)
                ?: TopicClassifier.OTHER
            if (topic == r.topic && tags == r.hashtags) null else TopicUpdate(r.id, topic, tags)
        }
    }
}

/** Re-sorts all stored reels. Runs after an update that improves the rules, and after "teach it". */
class RetopicWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val dao = applicationContext.container.database.reelDao()
        val updates = TopicResolver.resolve(dao.topicRows(), dao.creatorTopics())
        updates.forEach { dao.updateTopic(it.id, it.topic, it.hashtags) }
        return Result.success()
    }

    companion object {
        /** Bump when topic or hashtag rules change, so existing history is re-sorted once. */
        private const val RULES_VERSION = 2

        fun enqueue(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                "retopic",
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<RetopicWorker>().build(),
            )
        }

        fun enqueueIfRulesChanged(context: Context) {
            val prefs = context.getSharedPreferences("topics", Context.MODE_PRIVATE)
            if (prefs.getInt("rules_version", 0) < RULES_VERSION) {
                enqueue(context)
                prefs.edit { putInt("rules_version", RULES_VERSION) }
            }
        }
    }
}
