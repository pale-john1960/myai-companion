package com.myai.companion.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.myai.companion.data.AppContainer
import com.myai.companion.data.AppSettings
import com.myai.companion.domain.AiModel
import com.myai.companion.domain.AppResult
import com.myai.companion.domain.Chat
import com.myai.companion.domain.MemoryItem
import com.myai.companion.domain.Message
import com.myai.companion.domain.MessageRole
import com.myai.companion.domain.Persona
import com.myai.companion.domain.PromptComposer
import com.myai.companion.domain.Scenario
import com.myai.companion.engine.EngineRouter
import com.myai.companion.engine.GenerateChunk
import com.myai.companion.engine.GenerateRequest
import com.myai.companion.engine.InferenceEngine
import com.myai.companion.engine.Turn
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppViewModel(private val container: AppContainer) : ViewModel() {
    private val repo = container.repository
    private val router = EngineRouter(container.appContext)
    private val engine: InferenceEngine = router

    private val _engineStatus = MutableStateFlow("Demo engine")
    val engineStatus: StateFlow<String> = _engineStatus

    val settings: StateFlow<AppSettings> = container.settingsStore.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val personas: StateFlow<List<Persona>> = repo.observePersonas()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val models: StateFlow<List<AiModel>> = repo.observeModels()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val chats: StateFlow<List<Chat>> = repo.observeChats()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val memories: StateFlow<List<MemoryItem>> = repo.observeMemories()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _messages = MutableStateFlow<List<Message>>(emptyList())
    val messages: StateFlow<List<Message>> = _messages

    private val _streamingText = MutableStateFlow<String?>(null)
    val streamingText: StateFlow<String?> = _streamingText

    private val _generating = MutableStateFlow(false)
    val generating: StateFlow<Boolean> = _generating

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events: SharedFlow<String> = _events

    private var generationJob: Job? = null
    private var activeChatId: Long? = null

    init {
        viewModelScope.launch { repo.seedIfEmpty() }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            container.settingsStore.update(transform, settings.value)
        }
    }

    // --- Chats & messages -------------------------------------------------

    fun openChat(chatId: Long) {
        activeChatId = chatId
        viewModelScope.launch {
            repo.observeMessages(chatId).collect { _messages.value = it }
        }
    }

    fun openChatForPersona(persona: Persona, onReady: (Long) -> Unit) {
        viewModelScope.launch {
            val chatId = repo.openChatFor(persona)
            maybeAddOpening(persona, chatId)
            onReady(chatId)
        }
    }

    fun newChatForPersona(persona: Persona, onReady: (Long) -> Unit) {
        viewModelScope.launch {
            val chatId = repo.createChat(persona)
            maybeAddOpening(persona, chatId)
            onReady(chatId)
        }
    }

    /** Scenario opening line (companion/story/game) as the first message. */
    private suspend fun maybeAddOpening(persona: Persona, chatId: Long) {
        val existing = repo.lastMessage(chatId)
        val opening = Scenario.byId(persona.scenarioId).openingLine
        if (existing == null && opening != null) {
            val choices = if (persona.scenarioId == Scenario.GAME_MAKER_ID) {
                listOf("Pick up the brass key", "Call out for the captain", "Look over the rail")
            } else {
                emptyList()
            }
            repo.addMessage(
                Message(chatId = chatId, role = MessageRole.ASSISTANT, text = opening, choices = choices)
            )
        }
    }

    fun sendMessage(chatId: Long, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || _generating.value) return
        viewModelScope.launch {
            val persona = currentPersona(chatId) ?: return@launch
            repo.addMessage(Message(chatId = chatId, role = MessageRole.USER, text = trimmed))
            repo.chat(chatId)?.let { repo.touchChat(it) }
            generateReply(chatId, persona, trimmed)
        }
    }

    fun chooseOption(chatId: Long, choice: String) = sendMessage(chatId, choice)

    private suspend fun currentPersona(chatId: Long): Persona? {
        val chat = repo.chat(chatId) ?: return null
        return repo.persona(chat.personaId)
    }

    private fun generateReply(chatId: Long, persona: Persona, userText: String) {
        generationJob?.cancel()
        _generating.value = true
        _streamingText.value = ""
        generationJob = viewModelScope.launch {
            try {
                val model = models.value.firstOrNull { it.id == persona.modelId }
                _engineStatus.value = router.labelFor(model)
                val memoryTexts = if (settings.value.memoryEnabled) {
                    memories.value
                        .filter { it.personaId == null || it.personaId == persona.id }
                        .map { it.text }
                } else {
                    emptyList()
                }
                val systemPrompt = PromptComposer.compose(
                    globalPrompt = settings.value.globalSystemPrompt,
                    scenario = Scenario.byId(persona.scenarioId),
                    persona = persona,
                    memories = memoryTexts,
                )
                val history = _messages.value.map {
                    Turn(isUser = it.role == MessageRole.USER, text = it.text)
                }
                var finalText = ""
                var choices: List<String> = emptyList()
                var error: String? = null
                engine.generate(
                    GenerateRequest(model, systemPrompt, history, userText, persona.scenarioId)
                ).collect { chunk ->
                    when (chunk) {
                        is GenerateChunk.Text -> {
                            finalText = chunk.text
                            _streamingText.value = chunk.text
                        }
                        is GenerateChunk.Choices -> choices = chunk.choices
                        is GenerateChunk.Error -> error = chunk.message
                        GenerateChunk.Done -> Unit
                    }
                }
                if (error != null) {
                    repo.addMessage(
                        Message(chatId = chatId, role = MessageRole.SYSTEM_NOTICE, text = error!!)
                    )
                } else if (finalText.isNotBlank()) {
                    repo.addMessage(
                        Message(
                            chatId = chatId, role = MessageRole.ASSISTANT,
                            text = finalText, choices = choices,
                            imagePlaceholder = model?.capabilities?.imageGeneration == true &&
                                persona.scenarioId == Scenario.STORYTELLER_ID,
                        )
                    )
                }
            } catch (e: Exception) {
                repo.addMessage(
                    Message(
                        chatId = chatId, role = MessageRole.SYSTEM_NOTICE,
                        text = "Something went wrong while generating a reply. Please try again.",
                    )
                )
            } finally {
                _generating.value = false
                _streamingText.value = null
            }
        }
    }

    fun stopGenerating() {
        generationJob?.cancel()
        _generating.value = false
        _streamingText.value = null
    }

    fun capabilitiesFor(persona: Persona?) = engine.capabilities(
        models.value.firstOrNull { it.id == persona?.modelId }
    )

    /** Label of the engine that will actually answer for this persona. */
    fun engineLabelFor(persona: Persona?): String =
        router.labelFor(models.value.firstOrNull { it.id == persona?.modelId })

    fun loadedModelName(): String? = router.loadedModelName()

    /** Unload the on-device engine, freeing the model's memory. */
    fun unloadModels() {
        viewModelScope.launch {
            router.unload()
            _engineStatus.value = "Demo engine"
            _events.emit("Model unloaded.")
        }
    }

    /** Explicitly load the persona's/linked model (LiteRT-LM initialise can
     *  take several seconds) so the first chat reply isn't slow, and so the
     *  user gets a clear success/failure in Model Manager. */
    fun loadModel(model: AiModel) {
        viewModelScope.launch {
            _engineStatus.value = "Loading ${model.name}…"
            when (val result = router.load(model)) {
                is AppResult.Ok -> {
                    _engineStatus.value = router.labelFor(model)
                    _events.emit("${model.name} loaded and ready.")
                }
                is AppResult.Err -> {
                    _engineStatus.value = "Demo engine"
                    _events.emit(result.error.userMessage)
                }
            }
        }
    }

    // --- Personas / models / memories -------------------------------------

    fun savePersona(persona: Persona, onDone: (Long) -> Unit = {}) {
        viewModelScope.launch {
            when (val result = repo.savePersona(persona)) {
                is AppResult.Ok -> onDone(result.value)
                is AppResult.Err -> _events.emit(result.error.userMessage)
            }
        }
    }

    fun saveModel(model: AiModel, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            when (val result = repo.saveModel(model)) {
                is AppResult.Ok -> {
                    _events.emit("Model saved.")
                    onDone()
                }
                is AppResult.Err -> _events.emit(result.error.userMessage)
            }
        }
    }

    fun deleteModel(model: AiModel) {
        viewModelScope.launch {
            when (val result = repo.deleteModel(model)) {
                is AppResult.Ok -> _events.emit("Model deleted.")
                is AppResult.Err -> _events.emit(result.error.userMessage)
            }
        }
    }

    fun addMemory(text: String, personaId: Long? = null) {
        viewModelScope.launch {
            when (val result = repo.addMemory(text, personaId)) {
                is AppResult.Ok -> _events.emit("Memory saved.")
                is AppResult.Err -> _events.emit(result.error.userMessage)
            }
        }
    }

    fun deleteMemory(item: MemoryItem) {
        viewModelScope.launch { repo.deleteMemory(item) }
    }

    fun resetMemories() {
        viewModelScope.launch {
            repo.resetMemories()
            _events.emit("All memories cleared.")
        }
    }

    suspend fun exportMemoriesText(): String {
        val items = memories.first()
        return items.joinToString("\n") { "- ${it.text}" }
            .ifEmpty { "No saved memories." }
    }

    fun notify(message: String) {
        viewModelScope.launch { _events.emit(message) }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = AppViewModel(container) as T
    }
}
