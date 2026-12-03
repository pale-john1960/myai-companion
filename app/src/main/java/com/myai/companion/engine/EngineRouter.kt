package com.myai.companion.engine

import android.content.Context
import com.myai.companion.domain.AiModel
import com.myai.companion.domain.AppError
import com.myai.companion.domain.AppResult
import com.myai.companion.domain.ModelCapabilities
import com.myai.companion.domain.ModelSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Routes each request to the real engine for the persona's linked model:
 *
 * - No model, or the built-in demo model record → [FakeEngine]
 *   (clearly-labelled demo replies; the chat header says "Demo engine").
 * - LOCAL model with a real file path → [LiteRtLmEngine] (on-device).
 *   Load/inference failures are surfaced as errors — never silently
 *   replaced by demo replies.
 * - OPENAI_COMPATIBLE / OTHER_API → [OpenAiApiEngine] (streaming).
 * - ANTHROPIC / GEMINI → explicit "adapter not implemented yet" error
 *   until their wire formats land; again, no silent demo fallback.
 */
class EngineRouter(context: Context) : InferenceEngine {
    override val id: String = "router"

    private val fake = FakeEngine()
    private val liteRt = LiteRtLmEngine(context)
    private val openAi = OpenAiApiEngine()

    /** Human-readable engine label for a model, for status UI. */
    fun labelFor(model: AiModel?): String = when {
        model == null -> "Demo engine"
        model.source == ModelSource.LOCAL && !model.localPath.isNullOrBlank() ->
            "On-device · ${model.name}"
        model.source == ModelSource.LOCAL -> "Demo engine"
        model.source == ModelSource.OPENAI_COMPATIBLE || model.source == ModelSource.OTHER_API ->
            "API · ${model.name}"
        else -> "${model.name} (adapter pending)"
    }

    fun loadedModelName(): String? = liteRt.loadedModelName

    private fun engineFor(model: AiModel?): InferenceEngine = when {
        model == null -> fake
        model.source == ModelSource.LOCAL ->
            if (model.localPath.isNullOrBlank()) fake else liteRt
        model.source == ModelSource.OPENAI_COMPATIBLE ||
            model.source == ModelSource.OTHER_API -> openAi
        else -> PendingApiEngine(model.source)
    }

    override fun capabilities(model: AiModel?): ModelCapabilities =
        engineFor(model).capabilities(model)

    override suspend fun load(model: AiModel?): AppResult<Unit> =
        engineFor(model).load(model)

    override fun generate(request: GenerateRequest): Flow<GenerateChunk> =
        engineFor(request.model).generate(request)

    override suspend fun unload() {
        liteRt.unload()
    }
}

/** Placeholder for provider families whose wire format is not wired yet.
 *  It only ever reports that fact — it never fabricates replies. */
private class PendingApiEngine(private val source: ModelSource) : InferenceEngine {
    override val id: String = "pending-api"

    override fun capabilities(model: AiModel?): ModelCapabilities =
        (model?.capabilities ?: ModelCapabilities()).copy(text = true)

    override suspend fun load(model: AiModel?): AppResult<Unit> = AppResult.Err(
        AppError.EngineNotReady()
    )

    override fun generate(request: GenerateRequest): Flow<GenerateChunk> = flow {
        emit(
            GenerateChunk.Error(
                "The $source adapter isn't implemented yet. " +
                    "For now, link this persona to a local .litertlm model or an " +
                    "OpenAI-compatible API model."
            )
        )
        emit(GenerateChunk.Done)
    }

    override suspend fun unload() = Unit
}
