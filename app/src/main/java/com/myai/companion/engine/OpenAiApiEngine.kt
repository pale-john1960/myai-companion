package com.myai.companion.engine

import com.myai.companion.domain.AiModel
import com.myai.companion.domain.AppError
import com.myai.companion.domain.AppResult
import com.myai.companion.domain.ModelCapabilities
import com.myai.companion.domain.Scenario
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import org.json.JSONArray
import org.json.JSONObject

/**
 * Real cloud inference for OpenAI-compatible providers
 * (`POST {baseUrl}/chat/completions`, streamed via server-sent events).
 * Works for the "OpenAI Compatible API" and "Other API" sources — which
 * covers OpenAI itself plus the many compatible gateways (OpenRouter,
 * Together, local servers such as LM Studio / Ollama's OpenAI endpoint…).
 *
 * No third-party HTTP/JSON dependencies: HttpURLConnection + Android's
 * built-in org.json. The API key comes from the model record and is only
 * ever sent to that model's own base URL.
 *
 * Anthropic and Gemini use different wire formats; until their adapters
 * land, the router returns an explicit "not implemented yet" error for
 * them instead of pretending to answer.
 */
class OpenAiApiEngine : InferenceEngine {
    override val id: String = "openai-compatible"

    override fun capabilities(model: AiModel?): ModelCapabilities =
        (model?.capabilities ?: ModelCapabilities()).copy(text = true)

    override suspend fun load(model: AiModel?): AppResult<Unit> {
        val m = model ?: return AppResult.Err(AppError.EngineNotReady())
        if (m.baseUrl.isNullOrBlank()) {
            return AppResult.Err(AppError.Validation("This API model has no base URL yet. Edit it in Model Manager."))
        }
        if (m.remoteModelName.isNullOrBlank()) {
            return AppResult.Err(AppError.Validation("This API model has no model name yet. Edit it in Model Manager."))
        }
        return AppResult.Ok(Unit)
    }

    override fun generate(request: GenerateRequest): Flow<GenerateChunk> = flow {
        val model = request.model
        if (model == null) {
            emit(GenerateChunk.Error("This persona isn't linked to an API model yet."))
            emit(GenerateChunk.Done)
            return@flow
        }
        when (val ready = load(model)) {
            is AppResult.Err -> {
                emit(GenerateChunk.Error(ready.error.userMessage))
                emit(GenerateChunk.Done)
                return@flow
            }
            is AppResult.Ok -> Unit
        }

        val endpoint = model.baseUrl!!.trimEnd('/') + "/chat/completions"
        val body = JSONObject().apply {
            put("model", model.remoteModelName)
            put("stream", true)
            put("temperature", model.temperature)
            put("messages", JSONArray().apply {
                if (request.systemPrompt.isNotBlank()) {
                    put(JSONObject().put("role", "system").put("content", request.systemPrompt))
                }
                // History ends with the current user turn (the ViewModel
                // stores it before generating) — drop it; it is appended
                // explicitly below.
                val history = request.history.let { all ->
                    if (all.isNotEmpty() && all.last().isUser && all.last().text == request.userText) {
                        all.dropLast(1)
                    } else {
                        all
                    }
                }
                history.forEach { turn ->
                    put(
                        JSONObject()
                            .put("role", if (turn.isUser) "user" else "assistant")
                            .put("content", turn.text)
                    )
                }
                put(JSONObject().put("role", "user").put("content", request.userText))
            })
        }

        var connection: HttpURLConnection? = null
        try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 20_000
                readTimeout = 120_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                if (!model.apiKey.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer ${model.apiKey}")
                }
            }
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code !in 200..299) {
                val errorBody = runCatching {
                    connection.errorStream?.bufferedReader()?.readText()?.take(300)
                }.getOrNull()
                emit(
                    GenerateChunk.Error(
                        "The provider returned HTTP $code." +
                            if (!errorBody.isNullOrBlank()) " $errorBody" else ""
                    )
                )
                emit(GenerateChunk.Done)
                return@flow
            }
            // Server-sent events: lines of "data: {json}" ending with [DONE].
            // Each chunk carries a delta; we accumulate to full text, matching
            // the streaming contract the UI expects.
            val full = StringBuilder()
            BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val data = line!!.trim()
                    if (!data.startsWith("data:")) continue
                    val payload = data.removePrefix("data:").trim()
                    if (payload == "[DONE]") break
                    val delta = runCatching {
                        JSONObject(payload)
                            .optJSONArray("choices")
                            ?.optJSONObject(0)
                            ?.optJSONObject("delta")
                            ?.optString("content", "")
                    }.getOrNull() ?: continue
                    if (delta.isNotEmpty()) {
                        full.append(delta)
                        emit(GenerateChunk.Text(full.toString()))
                    }
                }
            }
            val text = full.toString()
            if (text.isBlank()) {
                emit(GenerateChunk.Error("The provider returned an empty reply."))
            } else if (request.scenarioId == Scenario.GAME_MAKER_ID) {
                val parsed = GameChoiceParser.parse(text)
                if (parsed.choices.isNotEmpty()) {
                    if (parsed.cleanedText != text) emit(GenerateChunk.Text(parsed.cleanedText))
                    emit(GenerateChunk.Choices(parsed.choices))
                }
            }
            emit(GenerateChunk.Done)
        } catch (e: Exception) {
            emit(GenerateChunk.Error("API request failed: ${e.message ?: e.javaClass.simpleName}"))
            emit(GenerateChunk.Done)
        } finally {
            connection?.disconnect()
        }
    }.flowOn(Dispatchers.IO)

    override suspend fun unload() = Unit
}
