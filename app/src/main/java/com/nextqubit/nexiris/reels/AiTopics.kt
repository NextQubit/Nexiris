package com.nextqubit.nexiris.reels

import android.util.Log
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import com.nextqubit.nexiris.data.ReelDao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What on-device AI topic sorting is doing, for Settings. */
data class AiTopicsState(
    val phase: Phase = Phase.Off,
    val sorted: Int = 0,
    val waiting: Int = 0,
    val note: String? = null,
) {
    enum class Phase { Off, Checking, Unsupported, Downloading, Sorting, Done, Paused }
}

/**
 * Sorts reels that keywords left in "Other" with Gemini Nano, the model Android keeps on the phone
 * (AICore). Nothing is sent anywhere: the app has no internet access, and the model runs locally.
 *
 * Android only lets apps use the model while they're on screen, so this runs while Nexiris is open
 * and stops when you leave; it picks up where it left off next time.
 */
class AiTopics(private val dao: ReelDao) {
    private val _state = MutableStateFlow(AiTopicsState())
    val state: StateFlow<AiTopicsState> = _state.asStateFlow()

    private val model by lazy { Generation.getClient() }

    fun off() {
        _state.value = AiTopicsState(AiTopicsState.Phase.Off)
    }

    /** Runs until everything waiting is sorted, or the caller is cancelled (app left). */
    suspend fun runWhileOpen() {
        try {
            set(AiTopicsState.Phase.Checking)
            when (model.checkStatus()) {
                FeatureStatus.UNAVAILABLE -> {
                    set(AiTopicsState.Phase.Unsupported, "Gemini Nano isn't available on this phone.")
                    return
                }
                FeatureStatus.DOWNLOADABLE, FeatureStatus.DOWNLOADING -> {
                    set(AiTopicsState.Phase.Downloading, "Android is getting the on-device model ready.")
                    var ok = false
                    model.download().collect { s ->
                        when (s) {
                            is DownloadStatus.DownloadCompleted -> ok = true
                            is DownloadStatus.DownloadFailed -> set(AiTopicsState.Phase.Paused, "Model download failed. It retries next time.")
                            else -> Unit
                        }
                    }
                    if (!ok) return
                }
                else -> Unit
            }
            sortAll()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "AI topics stopped", e)
            set(AiTopicsState.Phase.Paused, "Stopped: ${e.message ?: e.javaClass.simpleName}. It retries next time.")
        }
    }

    private suspend fun sortAll() {
        while (true) {
            val batch = dao.awaitingAi(BATCH)
            if (batch.isEmpty()) break
            set(AiTopicsState.Phase.Sorting)
            for (g in AiTopicPrompt.group(batch)) {
                val topic = if (AiTopicPrompt.hasText(g)) ask(AiTopicPrompt.build(g)) else TopicClassifier.OTHER
                if (g.creator != null) dao.setAiTopicForCreator(g.packageName, g.creator, topic)
                else g.rows.forEach { dao.setAiTopic(it.id, topic) }
                set(AiTopicsState.Phase.Sorting)
            }
        }
        set(AiTopicsState.Phase.Done)
    }

    private suspend fun ask(prompt: String): String {
        val response = model.generateContent(
            generateContentRequest(TextPart(prompt)) {
                temperature = 0f
                topK = 1
                candidateCount = 1
            },
        )
        return AiTopicPrompt.parse(response.candidates.firstOrNull()?.text)
    }

    private suspend fun set(phase: AiTopicsState.Phase, note: String? = null) {
        _state.value = AiTopicsState(phase, dao.aiSortedCount(), dao.awaitingAiCount(), note)
    }

    private companion object {
        const val TAG = "AiTopics"
        const val BATCH = 40
    }
}
