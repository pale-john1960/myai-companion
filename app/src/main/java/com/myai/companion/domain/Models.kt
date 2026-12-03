package com.myai.companion.domain

/** Pure-Kotlin domain model. No Android imports: this layer is KMP-ready
 *  so it can be shared with a future web version. */

enum class ModelSource { LOCAL, OPENAI_COMPATIBLE, ANTHROPIC, GEMINI, OTHER_API }

data class ModelCapabilities(
    val text: Boolean = true,
    val visionInput: Boolean = false,
    val imageGeneration: Boolean = false,
    val speechInput: Boolean = false,
    val speechOutput: Boolean = false,
    val fileUpload: Boolean = false,
    val webAccess: Boolean = false,
    val tools: Boolean = false,
)

data class AiModel(
    val id: Long = 0,
    val name: String,
    val source: ModelSource = ModelSource.LOCAL,
    val localPath: String? = null,
    val baseUrl: String? = null,
    val remoteModelName: String? = null,
    /** API key for cloud providers. NOTE: stored in the local Room database
     *  in v0.1 (on-device only, never sent anywhere except the provider);
     *  moving it to Keystore-backed storage is a planned hardening step. */
    val apiKey: String? = null,
    val contextSize: Int = 8192,
    val gpuLayers: String = "Auto",
    /** Sampling configuration, editable per model in Add/Edit Model. */
    val temperature: Double = 0.8,
    val topK: Int = 40,
    val topP: Double = 0.95,
    val capabilities: ModelCapabilities = ModelCapabilities(),
    val createdAt: Long = System.currentTimeMillis(),
)

data class Persona(
    val id: Long = 0,
    val name: String,
    val tagline: String = "",
    val description: String = "",
    val personalityTraits: List<String> = emptyList(),
    val tone: String = "Warm & Friendly",
    val systemPrompt: String = "",
    val scenarioId: String = Scenario.GENERAL_ID,
    val modelId: Long? = null,
    val avatarColor: Int = 0,
    /** Bundled artwork file name under `assets/artwork/avatars/`, or null to
     *  fall back to the coloured initial avatar. */
    val avatarAsset: String? = null,
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

enum class ChatDirection { AUTO, LTR, RTL }

data class Chat(
    val id: Long = 0,
    val personaId: Long,
    val title: String,
    val directionOverride: ChatDirection = ChatDirection.AUTO,
    val pinned: Boolean = false,
    val favorite: Boolean = false,
    val lastMessageAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
)

enum class MessageRole { USER, ASSISTANT, SYSTEM_NOTICE }

data class Message(
    val id: Long = 0,
    val chatId: Long,
    val role: MessageRole,
    val text: String,
    val choices: List<String> = emptyList(),
    val imagePlaceholder: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

data class MemoryItem(
    val id: Long = 0,
    val personaId: Long? = null,
    val text: String,
    val createdAt: Long = System.currentTimeMillis(),
)

data class Scenario(
    val id: String,
    val title: String,
    val tagline: String,
    val framingPrompt: String,
    val openingLine: String? = null,
) {
    companion object {
        const val GENERAL_ID = "general"
        const val COMPANION_ID = "companion"
        const val STORYTELLER_ID = "storyteller"
        const val GAME_MAKER_ID = "game_maker"

        val ALL: List<Scenario> = listOf(
            Scenario(
                GENERAL_ID, "General Chat", "Ask anything, brainstorm, get help",
                "You are a helpful, clear and honest assistant.",
            ),
            Scenario(
                COMPANION_ID, "Companion", "A warm friend who listens and chats",
                "You are a warm, supportive companion. Be present, kind and curious; " +
                    "remember what the user shares and refer back to it naturally.",
                openingLine = "Hi there — I'm really glad you're here. How has your day been going?",
            ),
            Scenario(
                STORYTELLER_ID, "AI Storyteller", "An unfolding story, told together",
                "You are a storyteller. Tell a vivid, original story in short instalments. " +
                    "End each instalment on a gentle hook and continue when the user asks.",
                openingLine = "Once upon a time, in a valley where the river ran silver under " +
                    "the moon, a young mapmaker found a door in the hollow of an old oak — " +
                    "a door that had not been there the day before… Shall I go on?",
            ),
            Scenario(
                GAME_MAKER_ID, "AI Game Maker", "A narrative adventure — you choose the path",
                "You run a narrative adventure game. Describe each scene in 2-4 sentences, " +
                    "then offer 2-4 short choices. Accept tapped choices or free-form actions.",
                openingLine = "You wake on the deck of a small airship drifting above a sea of " +
                    "clouds. The captain is missing, the wheel is turning slowly on its own, " +
                    "and a brass key lies at your feet. What do you do?",
            ),
        )

        fun byId(id: String): Scenario = ALL.firstOrNull { it.id == id } ?: ALL.first()
    }
}

val TONES = listOf(
    "Warm & Friendly", "Calm & Gentle", "Playful & Witty", "Serious & Thoughtful",
    "Cheerful & Energetic", "Professional & Concise",
)

val SUGGESTED_TRAITS = listOf(
    "Kind", "Supportive", "Curious", "Creative", "Patient", "Honest",
    "Humorous", "Wise", "Adventurous", "Empathetic",
)

/** One selectable bundled avatar portrait. [file] is the file name inside
 *  `assets/artwork/avatars/`; [label] is the persona it was designed for. */
data class AvatarOption(val file: String, val label: String)

/** The 15 bundled persona portraits (5 female, 5 male, 5 AI entities),
 *  all original artwork generated for this project — see ASSETS.md. */
val AVATAR_OPTIONS: List<AvatarOption> = listOf(
    AvatarOption("girl_luna_sakura.webp", "Luna — Sakura Storyteller"),
    AvatarOption("girl_aiko_moon_poet.webp", "Aiko — Moon Poet"),
    AvatarOption("girl_yara_persian.webp", "Yara — Persian Night"),
    AvatarOption("girl_nova_cyber.webp", "Nova — Cyber Oracle"),
    AvatarOption("girl_ember_forest.webp", "Ember — Forest Healer"),
    AvatarOption("boy_kian_persian_scholar.webp", "Kian — Persian Scholar"),
    AvatarOption("boy_ren_night_guardian.webp", "Ren — Night Guardian"),
    AvatarOption("boy_dante_tech_librarian.webp", "Dante — Tech Librarian"),
    AvatarOption("boy_orion_space_dreamer.webp", "Orion — Space Dreamer"),
    AvatarOption("boy_ash_nature_guide.webp", "Ash — Nature Guide"),
    AvatarOption("ai_neon_cat_spirit.webp", "Neon — Cat Spirit"),
    AvatarOption("ai_android_muse.webp", "Aura — Android Muse"),
    AvatarOption("ai_owl_oracle.webp", "Oracle — Owl Oracle"),
    AvatarOption("ai_fox_spirit.webp", "Vega — Fox Spirit"),
    AvatarOption("ai_cosmic_star_child.webp", "Stella — Cosmic Star Child"),
)
