package com.myai.companion.domain

enum class ResolvedDirection { LTR, RTL }

/**
 * Per-message direction detection: scan for the first "strong" directional
 * character. Arabic, Persian, Hebrew and related blocks are RTL; Latin and
 * most other scripts are LTR. Digits and punctuation are neutral and skipped.
 * A per-chat [ChatDirection] override wins over detection.
 */
object TextDirectionDetector {
    fun detect(text: String): ResolvedDirection {
        for (ch in text) {
            when (Character.getDirectionality(ch)) {
                Character.DIRECTIONALITY_RIGHT_TO_LEFT,
                Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC,
                -> return ResolvedDirection.RTL

                Character.DIRECTIONALITY_LEFT_TO_RIGHT -> return ResolvedDirection.LTR
            }
        }
        return ResolvedDirection.LTR
    }

    fun resolve(text: String, override: ChatDirection): ResolvedDirection = when (override) {
        ChatDirection.LTR -> ResolvedDirection.LTR
        ChatDirection.RTL -> ResolvedDirection.RTL
        ChatDirection.AUTO -> detect(text)
    }
}

/** Composes the effective system prompt in a documented, testable order:
 *  global prompt first, then the scenario framing, then the persona's own
 *  prompt, then (optionally) saved memories. Empty parts are skipped. */
object PromptComposer {
    fun compose(
        globalPrompt: String,
        scenario: Scenario,
        persona: Persona,
        memories: List<String> = emptyList(),
    ): String {
        val parts = mutableListOf<String>()
        if (globalPrompt.isNotBlank()) parts += globalPrompt.trim()
        parts += scenario.framingPrompt
        if (persona.systemPrompt.isNotBlank()) parts += persona.systemPrompt.trim()
        if (persona.description.isNotBlank()) {
            parts += "About you: ${persona.description.trim()}"
        }
        if (persona.personalityTraits.isNotEmpty()) {
            parts += "Your personality: ${persona.personalityTraits.joinToString(", ")}. " +
                "Your tone is ${persona.tone.lowercase()}."
        }
        if (memories.isNotEmpty()) {
            parts += "Things you remember about the user:\n" +
                memories.joinToString("\n") { "- $it" }
        }
        return parts.joinToString(separator = "\n\n")
    }
}
