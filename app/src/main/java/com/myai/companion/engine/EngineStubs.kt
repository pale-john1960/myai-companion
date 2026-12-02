package com.myai.companion.engine

import com.myai.companion.domain.AiModel
import com.myai.companion.domain.AppError
import com.myai.companion.domain.AppResult
import com.myai.companion.domain.ModelCapabilities
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Validates a local model file for the Add Model "Test Model" action.
 *  Pure JVM (java.io.File) so it is unit-testable. */
object ModelFileValidator {
    val SUPPORTED_EXTENSIONS = listOf(".litertlm", ".task")

    fun validate(path: String): AppResult<File> {
        val trimmed = path.trim()
        if (trimmed.isEmpty()) {
            return AppResult.Err(AppError.Validation("Enter or pick a model file path first."))
        }
        val file = File(trimmed)
        if (!file.exists() || !file.isFile) return AppResult.Err(AppError.ModelNotFound(trimmed))
        val lower = trimmed.lowercase()
        if (SUPPORTED_EXTENSIONS.none { lower.endsWith(it) }) {
            return AppResult.Err(
                AppError.ModelInvalid("expected a .litertlm or .task file.")
            )
        }
        if (file.length() == 0L) return AppResult.Err(AppError.ModelInvalid("the file is empty."))
        return AppResult.Ok(file)
    }
}

/**
 * On-device engine — Phase 1 integration point.
 *
 * When the LiteRT-LM dependency is added
 * (`com.google.ai.edge.litertlm:litertlm-android`, Apache 2.0, via Maven —
 * see docs/LICENSES.md), this class maps 1:1 onto its verified API:
 *
 *   val config = EngineConfig(
 *       modelPath = model.localPath,
 *       backend = when (model.gpuLayers) { "CPU" -> Backend.CPU(); else -> Backend.GPU() },
 *       visionBackend = if (caps.visionInput) Backend.GPU() else null,
 *       audioBackend = if (caps.speechInput) Backend.CPU() else null,
 *       maxNumTokens = model.contextSize,
 *   )
 *   val engine = Engine(config); engine.initialize()
 *   val conversation = engine.createConversation(ConversationConfig(
 *       samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = 0.8),
 *       systemInstruction = Contents.of(Content.Text(request.systemPrompt)),
 *   ))
 *   conversation.sendMessageAsync(Contents.of(Content.Text(text)), MessageCallback…)
 *       -> bridge onMessage/onDone/onError into the Flow below (callbackFlow).
 *
 * One Engine per loaded model; one Conversation per chat; switching persona
 * closes the conversation and creates a new one on the same engine.
 * Until then, [load] reports EngineNotReady and the app uses [FakeEngine].
 */
class LiteRtLmEngine : InferenceEngine {
    override val id: String = "litertlm"

    override fun capabilities(model: AiModel?): ModelCapabilities =
        model?.capabilities ?: ModelCapabilities()

    override suspend fun load(model: AiModel?): AppResult<Unit> {
        val path = model?.localPath
            ?: return AppResult.Err(AppError.EngineNotReady())
        val validation = ModelFileValidator.validate(path)
        if (validation is AppResult.Err) return validation
        // File is valid, but the LiteRT-LM runtime is not linked yet (Phase 1).
        return AppResult.Err(AppError.EngineNotReady())
    }

    override fun generate(request: GenerateRequest): Flow<GenerateChunk> = flow {
        emit(GenerateChunk.Error("On-device inference arrives in Phase 1 — the demo engine is active for now."))
        emit(GenerateChunk.Done)
    }

    override suspend fun unload() = Unit
}

/**
 * Cloud API engine — Phase 3 integration point. One adapter per provider
 * family (OpenAI-compatible first, then Anthropic and Gemini) will implement
 * this same contract; API keys must live in Keystore-backed storage, never
 * in the Room database in plaintext.
 */
class ApiEngine : InferenceEngine {
    override val id: String = "api"

    override fun capabilities(model: AiModel?): ModelCapabilities =
        model?.capabilities ?: ModelCapabilities()

    override suspend fun load(model: AiModel?): AppResult<Unit> =
        AppResult.Err(AppError.EngineNotReady())

    override fun generate(request: GenerateRequest): Flow<GenerateChunk> = flow {
        emit(GenerateChunk.Error("Cloud API engines arrive in Phase 3 — the demo engine is active for now."))
        emit(GenerateChunk.Done)
    }

    override suspend fun unload() = Unit
}
