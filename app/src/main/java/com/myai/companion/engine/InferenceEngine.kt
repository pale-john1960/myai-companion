package com.myai.companion.engine

import com.myai.companion.domain.AiModel
import com.myai.companion.domain.AppResult
import com.myai.companion.domain.ModelCapabilities
import kotlinx.coroutines.flow.Flow

data class Turn(val isUser: Boolean, val text: String)

data class GenerateRequest(
    val model: AiModel?,
    val systemPrompt: String,
    val history: List<Turn>,
    val userText: String,
    val scenarioId: String,
)

/** One streamed piece of a reply. [Choices] is how the Game Maker scenario
 *  delivers tappable options without fragile text parsing. */
sealed class GenerateChunk {
    data class Text(val text: String) : GenerateChunk()
    data class Choices(val choices: List<String>) : GenerateChunk()
    data class Error(val message: String) : GenerateChunk()
    data object Done : GenerateChunk()
}

/**
 * The one contract every brain implements: the built-in demo engine, the
 * on-device LiteRT-LM engine, and future cloud API adapters.
 */
interface InferenceEngine {
    val id: String
    fun capabilities(model: AiModel?): ModelCapabilities
    suspend fun load(model: AiModel?): AppResult<Unit>
    fun generate(request: GenerateRequest): Flow<GenerateChunk>
    suspend fun unload()
}
