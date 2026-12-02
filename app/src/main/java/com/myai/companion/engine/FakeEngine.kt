package com.myai.companion.engine

import com.myai.companion.domain.AiModel
import com.myai.companion.domain.AppResult
import com.myai.companion.domain.ModelCapabilities
import com.myai.companion.domain.Scenario
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Deterministic, offline demo engine. Implements the real [InferenceEngine]
 * contract (streaming, scenario awareness, structured choices) so the whole
 * app is explorable before any real model is added, and so UI/ViewModel
 * tests can run without a multi-GB model file. Replies are original,
 * pre-written sample text — clearly a demo, never presented as a real LLM.
 */
class FakeEngine : InferenceEngine {
    override val id: String = "demo"

    override fun capabilities(model: AiModel?): ModelCapabilities =
        ModelCapabilities(text = true)

    override suspend fun load(model: AiModel?): AppResult<Unit> = AppResult.Ok(Unit)

    override suspend fun unload() = Unit

    override fun generate(request: GenerateRequest): Flow<GenerateChunk> = flow {
        val reply = replyFor(request)
        // Stream word-by-word so the chat UI's streaming path is exercised.
        val words = reply.text.split(" ")
        val buffer = StringBuilder()
        for ((index, word) in words.withIndex()) {
            if (index > 0) buffer.append(' ')
            buffer.append(word)
            emit(GenerateChunk.Text(buffer.toString()))
            delay(18)
        }
        if (reply.choices.isNotEmpty()) emit(GenerateChunk.Choices(reply.choices))
        emit(GenerateChunk.Done)
    }

    internal data class Reply(val text: String, val choices: List<String> = emptyList())

    internal fun replyFor(request: GenerateRequest): Reply {
        val input = request.userText.trim()
        return when (request.scenarioId) {
            Scenario.STORYTELLER_ID -> storyReply(request)
            Scenario.GAME_MAKER_ID -> gameReply(request)
            Scenario.COMPANION_ID -> Reply(
                "Thank you for sharing that with me. " +
                    "I'm here, and I'm listening — tell me a little more about \"$input\" " +
                    "and how it made you feel."
            )
            else -> Reply(
                "Here's a demo reply about \"$input\". " +
                    "Once you add a real model in Model Manager, this persona will answer " +
                    "with that model instead — everything else stays exactly the same."
            )
        }
    }

    private fun storyReply(request: GenerateRequest): Reply {
        val turns = request.history.count { !it.isUser }
        return if (turns <= 1) {
            Reply(
                "The mapmaker turned the small brass handle — and the door in the oak " +
                    "opened onto a staircase spiralling down into warm, golden light, " +
                    "with the faint sound of a river far below. She took a breath, " +
                    "lifted her lantern, and stepped inside…"
            )
        } else {
            Reply(
                "Halfway down, the staircase ended at a landing where fireflies drifted " +
                    "like slow sparks. On the wall, someone had carved a single sentence: " +
                    "\"Every map is a promise.\" Below it, two paths led on into the dark…"
            )
        }
    }

    private fun gameReply(request: GenerateRequest): Reply {
        val step = request.history.count { !it.isUser }
        return when (step % 3) {
            1 -> Reply(
                "You pocket the brass key. The wheel creaks as the airship banks gently " +
                    "toward a lighthouse floating among the clouds, its lamp blinking in " +
                    "a slow, deliberate pattern — almost like a signal.",
                choices = listOf("Steer toward the lighthouse", "Search the captain's cabin", "Climb the mast to look around"),
            )
            2 -> Reply(
                "The wind picks up, carrying the smell of rain. Below the clouds you glimpse " +
                    "dark water and the pale shapes of sails. A gull lands on the rail, " +
                    "watches you with one bright eye, and drops a tiny rolled-up chart.",
                choices = listOf("Unroll the chart", "Offer the gull a biscuit", "Ring the ship's bell"),
            )
            else -> Reply(
                "Whatever you chose, the airship hums approvingly — or perhaps that's just " +
                    "the wind in the rigging. Ahead, the clouds thin, and the adventure " +
                    "opens up like the first page of a brand-new book.",
                choices = listOf("Sail onward", "Check the brass key again", "Rest until dawn"),
            )
        }
    }
}
