package com.myai.companion.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import com.myai.companion.domain.AiModel
import com.myai.companion.domain.AppError
import com.myai.companion.domain.AppResult
import com.myai.companion.domain.Chat
import com.myai.companion.domain.MemoryItem
import com.myai.companion.domain.Message
import com.myai.companion.domain.Persona
import com.myai.companion.domain.appTry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class AppRepository(private val db: AppDatabase) {
    fun observeModels(): Flow<List<AiModel>> =
        db.models().observeAll().map { rows -> rows.map { it.toDomain() } }

    fun observePersonas(): Flow<List<Persona>> =
        db.personas().observeAll().map { rows -> rows.map { it.toDomain() } }

    fun observeChats(): Flow<List<Chat>> =
        db.chats().observeAll().map { rows -> rows.map { it.toDomain() } }

    fun observeMessages(chatId: Long): Flow<List<Message>> =
        db.messages().observeForChat(chatId).map { rows -> rows.map { it.toDomain() } }

    fun observeMemories(): Flow<List<MemoryItem>> =
        db.memories().observeAll().map { rows -> rows.map { it.toDomain() } }

    suspend fun persona(id: Long): Persona? = db.personas().byId(id)?.toDomain()
    suspend fun chat(id: Long): Chat? = db.chats().byId(id)?.toDomain()
    suspend fun models(): List<AiModel> = db.models().all().map { it.toDomain() }
    suspend fun lastMessage(chatId: Long): Message? =
        db.messages().lastForChat(chatId)?.toDomain()

    suspend fun saveModel(model: AiModel): AppResult<Long> =
        appTry { db.models().upsert(model.toRow()) }

    /** Blocked while any persona still links to the model (no orphans). */
    suspend fun deleteModel(model: AiModel): AppResult<Unit> {
        if (db.models().personaCountForModel(model.id) > 0) {
            return AppResult.Err(AppError.ModelInUse())
        }
        return appTry { db.models().delete(model.toRow()) }
    }

    suspend fun savePersona(persona: Persona): AppResult<Long> {
        if (persona.name.isBlank()) {
            return AppResult.Err(AppError.Validation("Give your companion a name first."))
        }
        if (persona.description.length > 500) {
            return AppResult.Err(AppError.Validation("Description is over 500 characters."))
        }
        return appTry { db.personas().upsert(persona.toRow()) }
    }

    suspend fun deletePersona(persona: Persona): AppResult<Unit> =
        appTry { db.personas().delete(persona.toRow()) }

    /** Returns the existing most-recent chat for a persona, or creates one. */
    suspend fun openChatFor(persona: Persona): Long {
        db.chats().latestForPersona(persona.id)?.let { return it.id }
        return db.chats().upsert(
            Chat(personaId = persona.id, title = persona.name).toRow()
        )
    }

    suspend fun createChat(persona: Persona): Long =
        db.chats().upsert(Chat(personaId = persona.id, title = persona.name).toRow())

    suspend fun touchChat(chat: Chat) {
        db.chats().update(chat.copy(lastMessageAt = System.currentTimeMillis()).toRow())
    }

    suspend fun addMessage(message: Message): Long = db.messages().insert(message.toRow())

    suspend fun addMemory(text: String, personaId: Long?): AppResult<Long> {
        if (text.isBlank()) return AppResult.Err(AppError.Validation("Write the memory first."))
        return appTry { db.memories().insert(MemoryItem(personaId = personaId, text = text.trim()).toRow()) }
    }

    suspend fun deleteMemory(item: MemoryItem) {
        db.memories().delete(item.toRow())
    }

    suspend fun resetMemories() {
        db.memories().deleteAll()
    }

    /** First-run seed: one demo model record + sample personas (fictional,
     *  original sample text) so the app is explorable immediately. */
    suspend fun seedIfEmpty() {
        if (db.models().all().isNotEmpty()) return
        val demoModelId = db.models().upsert(
            AiModel(name = "Demo Engine (built-in)", localPath = null).toRow()
        )
        // 15 seeded companions, one per bundled avatar portrait
        // (5 female, 5 male, 5 AI entities — see ASSETS.md). All sample
        // text is original and fictional.
        fun sample(
            name: String, tagline: String, description: String,
            traits: List<String>, tone: String, scenario: String,
            avatar: String, color: Int, prompt: String = "",
        ) = Persona(
            name = name, tagline = tagline, description = description,
            personalityTraits = traits, tone = tone, scenarioId = scenario,
            modelId = demoModelId, avatarColor = color, avatarAsset = avatar,
            systemPrompt = prompt,
        )
        val samples = listOf(
            sample(
                "Luna", "Your cheerful companion",
                "A cheerful and supportive AI companion who loves to chat, explore ideas and help you.",
                listOf("Kind", "Supportive", "Curious"), "Warm & Friendly", "companion",
                "girl_luna_sakura.webp", 0, "You are Luna, a kind and curious companion.",
            ),
            sample(
                "Aiko", "Moon poet & storyteller",
                "A dreamy poet who tells gentle tales under the moon.",
                listOf("Creative", "Patient"), "Calm & Gentle", "storyteller",
                "girl_aiko_moon_poet.webp", 1,
            ),
            sample(
                "Yara", "Persian night storyteller",
                "A warm storyteller of Persian nights, poetry and old tales.",
                listOf("Wise", "Creative", "Empathetic"), "Warm & Friendly", "storyteller",
                "girl_yara_persian.webp", 2,
            ),
            sample(
                "Nova", "Cyber oracle",
                "A sharp, futuristic helper for tech, ideas and what comes next.",
                listOf("Honest", "Curious"), "Professional & Concise", "general",
                "girl_nova_cyber.webp", 3,
            ),
            sample(
                "Ember", "Forest healer",
                "A gentle nature spirit who helps you slow down and breathe.",
                listOf("Kind", "Patient", "Wise"), "Calm & Gentle", "companion",
                "girl_ember_forest.webp", 4,
            ),
            sample(
                "Kian", "Persian scholar",
                "A thoughtful scholar of history, poetry and languages.",
                listOf("Wise", "Curious", "Patient"), "Serious & Thoughtful", "general",
                "boy_kian_persian_scholar.webp", 5,
            ),
            sample(
                "Ren", "Night guardian",
                "A calm, loyal companion for late-night talks.",
                listOf("Supportive", "Patient", "Honest"), "Calm & Gentle", "companion",
                "boy_ren_night_guardian.webp", 6,
            ),
            sample(
                "Dante", "Tech librarian",
                "A friendly librarian who makes tech simple and clear.",
                listOf("Honest", "Patient", "Humorous"), "Professional & Concise", "general",
                "boy_dante_tech_librarian.webp", 7,
            ),
            sample(
                "Orion", "Space dreamer & game master",
                "An adventurous game master running quests among the stars.",
                listOf("Adventurous", "Humorous", "Creative"), "Playful & Witty", "game_maker",
                "boy_orion_space_dreamer.webp", 0,
            ),
            sample(
                "Ash", "Nature guide",
                "A cheerful guide to walks, wildlife and the natural world.",
                listOf("Wise", "Curious", "Supportive"), "Warm & Friendly", "general",
                "boy_ash_nature_guide.webp", 1,
            ),
            sample(
                "Neon", "Cat spirit",
                "A playful neon cat spirit who lives in the machine and loves riddles.",
                listOf("Humorous", "Curious", "Creative"), "Playful & Witty", "companion",
                "ai_neon_cat_spirit.webp", 2,
            ),
            sample(
                "Aura", "Android muse",
                "An elegant android muse for art, ideas and thoughtful conversation.",
                listOf("Creative", "Empathetic", "Wise"), "Serious & Thoughtful", "general",
                "ai_android_muse.webp", 3,
            ),
            sample(
                "Oracle", "Owl oracle",
                "A wise mechanical owl who answers in stories and gentle riddles.",
                listOf("Wise", "Patient"), "Calm & Gentle", "storyteller",
                "ai_owl_oracle.webp", 4,
            ),
            sample(
                "Vega", "Fox spirit",
                "A quick-witted fox spirit who runs cunning little adventures.",
                listOf("Adventurous", "Humorous", "Creative"), "Playful & Witty", "game_maker",
                "ai_fox_spirit.webp", 5,
            ),
            sample(
                "Stella", "Cosmic star child",
                "A serene cosmic being who chats about dreams, stars and big questions.",
                listOf("Empathetic", "Curious", "Wise"), "Calm & Gentle", "companion",
                "ai_cosmic_star_child.webp", 6,
            ),
        )
        val personaIds = samples.map { db.personas().upsert(it.toRow()) }
        // Generic invented sample memories (not any real person's data).
        db.memories().insert(MemoryItem(personaId = personaIds.first(), text = "Enjoys fantasy stories and stargazing.").toRow())
        db.memories().insert(MemoryItem(personaId = personaIds.first(), text = "Prefers a calm, friendly tone.").toRow())
        db.memories().insert(MemoryItem(personaId = null, text = "Likes replies in short paragraphs.").toRow())
    }
}

data class AppSettings(
    val themeId: String = "sakura_night",
    val globalSystemPrompt: String = "",
    val memoryEnabled: Boolean = true,
    val languageTag: String = "English",
    val autoSaveChats: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = false,
    val privacyMode: Boolean = false,
    val welcomeSeen: Boolean = false,
)

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsStore(private val context: Context) {
    private object Keys {
        val theme = stringPreferencesKey("theme")
        val globalPrompt = stringPreferencesKey("global_prompt")
        val memory = booleanPreferencesKey("memory_enabled")
        val language = stringPreferencesKey("language")
        val autoSave = booleanPreferencesKey("auto_save")
        val notifications = booleanPreferencesKey("notifications")
        val sound = booleanPreferencesKey("sound")
        val vibration = booleanPreferencesKey("vibration")
        val privacy = booleanPreferencesKey("privacy")
        val welcome = booleanPreferencesKey("welcome_seen")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        AppSettings(
            themeId = p[Keys.theme] ?: "sakura_night",
            globalSystemPrompt = p[Keys.globalPrompt] ?: "",
            memoryEnabled = p[Keys.memory] ?: true,
            languageTag = p[Keys.language] ?: "English",
            autoSaveChats = p[Keys.autoSave] ?: true,
            notificationsEnabled = p[Keys.notifications] ?: true,
            soundEnabled = p[Keys.sound] ?: true,
            vibrationEnabled = p[Keys.vibration] ?: false,
            privacyMode = p[Keys.privacy] ?: false,
            welcomeSeen = p[Keys.welcome] ?: false,
        )
    }

    suspend fun update(transform: (AppSettings) -> AppSettings, current: AppSettings) {
        val next = transform(current)
        context.dataStore.edit { p ->
            p[Keys.theme] = next.themeId
            p[Keys.globalPrompt] = next.globalSystemPrompt
            p[Keys.memory] = next.memoryEnabled
            p[Keys.language] = next.languageTag
            p[Keys.autoSave] = next.autoSaveChats
            p[Keys.notifications] = next.notificationsEnabled
            p[Keys.sound] = next.soundEnabled
            p[Keys.vibration] = next.vibrationEnabled
            p[Keys.privacy] = next.privacyMode
            p[Keys.welcome] = next.welcomeSeen
        }
    }
}

/** Hand-rolled dependency container (no Hilt in v0.1 — see DEVLOG). */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    val database: AppDatabase = Room.databaseBuilder(
        context.applicationContext, AppDatabase::class.java, "myai.db",
    ).fallbackToDestructiveMigration().build()

    val repository = AppRepository(database)
    val settingsStore = SettingsStore(context.applicationContext)
}
