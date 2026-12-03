package com.myai.companion.engine

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.SamplerConfig
import com.myai.companion.domain.AiModel
import com.myai.companion.domain.AppError
import com.myai.companion.domain.AppResult
import com.myai.companion.domain.ModelCapabilities
import com.myai.companion.domain.Scenario
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Real on-device inference via LiteRT-LM
 * (`com.google.ai.edge.litertlm:litertlm-android`, Apache 2.0).
 *
 * Lifecycle, mirroring the official LiteRT-LM docs and the Edge Gallery
 * pattern: one [Engine] per loaded model file (kept alive between turns —
 * `initialize()` can take seconds), one [Conversation] per generate call,
 * seeded with the composed system prompt as the native `systemInstruction`
 * and the chat history as `initialMessages`. Creating the conversation per
 * request keeps chats/personas fully isolated; the cost is a KV-cache
 * rebuild per turn, accepted for v0.1 correctness over speed.
 *
 * Streaming: `sendMessageAsync(String)` returns a Flow of cumulative
 * [Message]s; each emission is re-emitted as [GenerateChunk.Text] with the
 * full text so far, exactly like the demo engine's contract.
 *
 * Backend: the model's GPU-layer setting chooses GPU ("Auto"/"GPU") or
 * CPU; a GPU initialisation failure falls back to CPU once, because GPU
 * support varies by device.
 */
class LiteRtLmEngine(context: Context) : InferenceEngine {
    override val id: String = "litertlm"

    private val appContext = context.applicationContext
    private val mutex = Mutex()
    private var engine: Engine? = null
    private var loadedPath: String? = null

    /** File name of the currently loaded model, for UI status. */
    @Volatile
    var loadedModelName: String? = null
        private set

    override fun capabilities(model: AiModel?): ModelCapabilities =
        (model?.capabilities ?: ModelCapabilities()).copy(text = true)

    override suspend fun load(model: AiModel?): AppResult<Unit> {
        val local = model ?: return AppResult.Err(AppError.EngineNotReady())
        val path = local.localPath?.trim()
            ?: return AppResult.Err(AppError.EngineNotReady())
        if (path.startsWith("content://")) {
            return AppResult.Err(
                AppError.ModelInvalid(
                    "that entry is a content picker URI. The on-device engine needs a real " +
                        "file path — type the model's absolute path (e.g. /storage/emulated/0/models/model.litertlm)."
                )
            )
        }
        val validation = ModelFileValidator.validate(path)
        if (validation is AppResult.Err) return validation
        return try {
            ensureEngine(local, path)
            AppResult.Ok(Unit)
        } catch (e: Exception) {
            AppResult.Err(
                AppError.InferenceFailed("Could not load the model: ${e.message ?: e.javaClass.simpleName}")
            )
        }
    }

    /** Returns the live engine for [path], (re)creating it if needed. */
    private suspend fun ensureEngine(model: AiModel, path: String): Engine = mutex.withLock {
        engine?.let { existing ->
            if (loadedPath == path && existing.isInitialized) return@withLock existing
            runCatching { existing.close() }
            engine = null
            loadedPath = null
            loadedModelName = null
        }
        val created = withContext(Dispatchers.Default) {
            createEngine(model, path, useGpu = model.gpuLayers != "CPU")
        }
        engine = created
        loadedPath = path
        loadedModelName = model.name
        created
    }

    private fun createEngine(model: AiModel, path: String, useGpu: Boolean): Engine {
        fun build(backend: Backend): Engine {
            val config = EngineConfig(
                modelPath = path,
                backend = backend,
                visionBackend = if (model.capabilities.visionInput) Backend.GPU() else null,
                audioBackend = if (model.capabilities.speechInput) Backend.CPU() else null,
                maxNumTokens = model.contextSize,
                cacheDir = appContext.cacheDir.absolutePath,
            )
            return Engine(config).also { it.initialize() }
        }
        return if (useGpu) {
            try {
                build(Backend.GPU())
            } catch (gpuError: Exception) {
                // GPU is not available/working on every device — one CPU retry.
                build(Backend.CPU())
            }
        } else {
            build(Backend.CPU())
        }
    }

    override fun generate(request: GenerateRequest): Flow<GenerateChunk> = flow {
        val model = request.model
        val path = model?.localPath?.trim()
        if (model == null || path.isNullOrEmpty()) {
            emit(GenerateChunk.Error("This persona isn't linked to a local model file yet. Add one in Model Manager."))
            emit(GenerateChunk.Done)
            return@flow
        }
        when (val loaded = load(model)) {
            is AppResult.Err -> {
                emit(GenerateChunk.Error(loaded.error.userMessage))
                emit(GenerateChunk.Done)
                return@flow
            }
            is AppResult.Ok -> Unit
        }
        val liveEngine = engine
        if (liveEngine == null) {
            emit(GenerateChunk.Error("The model engine is not ready. Try loading the model again from Model Manager."))
            emit(GenerateChunk.Done)
            return@flow
        }

        var conversation: Conversation? = null
        try {
            conversation = withContext(Dispatchers.Default) {
                liveEngine.createConversation(
                    ConversationConfig(
                        systemInstruction = Contents.of(request.systemPrompt),
                        initialMessages = historyMessages(request),
                        samplerConfig = SamplerConfig(
                            topK = model.topK,
                            topP = model.topP,
                            temperature = model.temperature,
                        ),
                    )
                )
            }
            var fullText = ""
            conversation.sendMessageAsync(request.userText).collect { message ->
                val text = message.extractText()
                if (text.isNotBlank()) {
                    fullText = text
                    emit(GenerateChunk.Text(text))
                }
            }
            if (request.scenarioId == Scenario.GAME_MAKER_ID && fullText.isNotBlank()) {
                val parsed = GameChoiceParser.parse(fullText)
                if (parsed.choices.isNotEmpty()) {
                    if (parsed.cleanedText != fullText) emit(GenerateChunk.Text(parsed.cleanedText))
                    emit(GenerateChunk.Choices(parsed.choices))
                }
            }
            if (fullText.isBlank()) {
                emit(GenerateChunk.Error("The model returned an empty reply. Try again, or check the model and context size."))
            }
            emit(GenerateChunk.Done)
        } catch (e: CancellationException) {
            runCatching { conversation?.cancelProcess() }
            throw e
        } catch (e: Exception) {
            emit(GenerateChunk.Error("On-device inference failed: ${e.message ?: e.javaClass.simpleName}"))
            emit(GenerateChunk.Done)
        } finally {
            runCatching { conversation?.close() }
        }
    }.flowOn(Dispatchers.Default)

    /** Chat history as LiteRT-LM initial messages. The current user turn is
     *  excluded (it is sent via sendMessageAsync); ViewModel history ends
     *  with that same turn, so it is dropped when it matches. */
    private fun historyMessages(request: GenerateRequest): List<Message> {
        val history = request.history.let { all ->
            if (all.isNotEmpty() && all.last().isUser && all.last().text == request.userText) {
                all.dropLast(1)
            } else {
                all
            }
        }
        return history.filter { it.text.isNotBlank() }.map { turn ->
            if (turn.isUser) Message.user(turn.text) else Message.model(turn.text)
        }
    }

    override suspend fun unload() {
        mutex.withLock {
            runCatching { engine?.close() }
            engine = null
            loadedPath = null
            loadedModelName = null
        }
    }
}

/** Text of a LiteRT-LM message: its Text content parts joined together. */
internal fun Message.extractText(): String {
    val fromParts = contents.contents
        .filterIsInstance<Content.Text>()
        .joinToString("") { it.text }
    return fromParts.ifBlank { toString() }
}

/**
 * Game Maker choice extraction for real models. The scenario prompt asks
 * the model to end with short options; this parser recognises a trailing
 * block of list items (optionally under a "Choices:" / "What do you do?"
 * header) and lifts 2–4 of them into structured choices, removing the
 * block from the displayed text. Pure Kotlin — unit-testable.
 */
object GameChoiceParser {
    private val itemRegex = Regex("""^\s*(?:[-•*]|\d{1,2}[.)])\s+(.{2,80})$""")
    private val headerRegex = Regex("""^\s*(choices?|options?|what do you do\??)\s*:?\s*$""", RegexOption.IGNORE_CASE)

    data class Parsed(val cleanedText: String, val choices: List<String>)

    fun parse(text: String): Parsed {
        val lines = text.trim().lines()
        // Collect the trailing run of list items.
        var start = lines.size
        while (start > 0 && itemRegex.matches(lines[start - 1])) start--
        val items = lines.subList(start, lines.size)
            .mapNotNull { itemRegex.matchEntire(it)?.groupValues?.get(1)?.trim() }
            .filter { it.isNotEmpty() }
        if (items.size !in 2..4) return Parsed(text, emptyList())
        var bodyEnd = start
        if (bodyEnd > 0 && headerRegex.matches(lines[bodyEnd - 1])) bodyEnd--
        val cleaned = lines.subList(0, bodyEnd).joinToString("\n").trim()
        if (cleaned.isEmpty()) return Parsed(text, emptyList())
        return Parsed(cleaned, items)
    }
}
