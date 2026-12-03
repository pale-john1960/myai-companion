package com.myai.companion

import com.myai.companion.domain.ChatDirection
import com.myai.companion.domain.Persona
import com.myai.companion.domain.PromptComposer
import com.myai.companion.domain.ResolvedDirection
import com.myai.companion.domain.Scenario
import com.myai.companion.domain.TextDirectionDetector
import com.myai.companion.engine.FakeEngine
import com.myai.companion.engine.GameChoiceParser
import com.myai.companion.engine.GenerateRequest
import com.myai.companion.engine.ModelFileValidator
import com.myai.companion.domain.AppResult
import java.io.File
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreLogicTest {

    @Test
    fun `game choice parser lifts a trailing choices block`() {
        val parsed = GameChoiceParser.parse(
            "You stand at a crossroads as dusk falls.\n\nChoices:\n- Take the forest path\n- Follow the river\n- Make camp here"
        )
        assertEquals(listOf("Take the forest path", "Follow the river", "Make camp here"), parsed.choices)
        assertEquals("You stand at a crossroads as dusk falls.", parsed.cleanedText)
    }

    @Test
    fun `game choice parser leaves plain prose untouched`() {
        val text = "A short reply.\n- just one item, not choices"
        val parsed = GameChoiceParser.parse(text)
        assertTrue(parsed.choices.isEmpty())
        assertEquals(text, parsed.cleanedText)
    }

    @Test
    fun `english text is LTR`() {
        assertEquals(ResolvedDirection.LTR, TextDirectionDetector.detect("Hello, how are you?"))
    }

    @Test
    fun `persian text is RTL`() {
        assertEquals(ResolvedDirection.RTL, TextDirectionDetector.detect("سلام، چطوری؟"))
    }

    @Test
    fun `hebrew text is RTL and override wins`() {
        assertEquals(ResolvedDirection.RTL, TextDirectionDetector.detect("שלום עולם"))
        assertEquals(
            ResolvedDirection.LTR,
            TextDirectionDetector.resolve("שלום", ChatDirection.LTR),
        )
        assertEquals(
            ResolvedDirection.RTL,
            TextDirectionDetector.resolve("hello", ChatDirection.RTL),
        )
    }

    @Test
    fun `leading neutrals are skipped`() {
        assertEquals(ResolvedDirection.RTL, TextDirectionDetector.detect("... سلام"))
        assertEquals(ResolvedDirection.LTR, TextDirectionDetector.detect("123 hello"))
    }

    @Test
    fun `prompt composition order is global then scenario then persona then memories`() {
        val persona = Persona(
            name = "Luna",
            systemPrompt = "PERSONA_PROMPT",
            description = "desc",
            personalityTraits = listOf("Kind"),
        )
        val composed = PromptComposer.compose(
            globalPrompt = "GLOBAL_PROMPT",
            scenario = Scenario.byId(Scenario.GENERAL_ID),
            persona = persona,
            memories = listOf("likes tea"),
        )
        val globalIdx = composed.indexOf("GLOBAL_PROMPT")
        val personaIdx = composed.indexOf("PERSONA_PROMPT")
        val memoryIdx = composed.indexOf("likes tea")
        assertTrue(globalIdx in 0 until personaIdx)
        assertTrue(personaIdx < memoryIdx)
    }

    @Test
    fun `fake engine storyteller continues a story`() = runBlocking {
        val engine = FakeEngine()
        val chunks = engine.generate(
            GenerateRequest(null, "", emptyList(), "tell me a story", Scenario.STORYTELLER_ID)
        ).toList()
        assertTrue(chunks.isNotEmpty())
    }

    @Test
    fun `fake engine game maker returns choices`() {
        val engine = FakeEngine()
        val reply = engine.replyFor(
            GenerateRequest(
                null, "",
                listOf(com.myai.companion.engine.Turn(false, "opening")),
                "I pick up the key", Scenario.GAME_MAKER_ID,
            )
        )
        assertTrue(reply.text.isNotBlank())
        assertEquals(3, reply.choices.size)
    }

    @Test
    fun `model validator rejects empty and wrong extension`() {
        assertTrue(ModelFileValidator.validate("") is AppResult.Err)
        assertTrue(ModelFileValidator.validate("/no/such/file.litertlm") is AppResult.Err)
        val txt = File.createTempFile("model", ".txt")
        try {
            assertTrue(ModelFileValidator.validate(txt.absolutePath) is AppResult.Err)
        } finally {
            txt.delete()
        }
    }

    @Test
    fun `model validator accepts a real litertlm file`() {
        val file = File.createTempFile("model", ".litertlm")
        try {
            file.writeBytes(byteArrayOf(1, 2, 3))
            assertTrue(ModelFileValidator.validate(file.absolutePath) is AppResult.Ok)
        } finally {
            file.delete()
        }
    }
}
