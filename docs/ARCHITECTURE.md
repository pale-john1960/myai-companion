# Architecture

Clean, layered, deliberately lean (single `:app` module in v0.1; packages
enforce the layers). Domain code is pure Kotlin — no Android imports — so it
can be lifted into Kotlin Multiplatform for the future web version.

```
ui/ (Compose screens, ViewModels, theme)
  -> domain/ (entities, use cases, AppError/AppResult)   [pure Kotlin]
    -> data/ (Room DAOs/entities, DataStore, repositories)
    -> engine/ (InferenceEngine implementations)
```

## Packages (`com.myai.companion`)
- `domain/` — `Models.kt` (entities + enums), `Errors.kt`, `TextDirection.kt`,
  `PromptComposer.kt` (effective system prompt), `Scenarios.kt`.
- `data/` — `AppDatabase.kt` (Room), `Daos.kt`, `Entities.kt` (Room rows +
  mappers), `Repositories.kt`, `SettingsStore.kt` (DataStore), `Seed.kt`.
- `engine/` — `InferenceEngine.kt` (interface + capability + chunk types),
  `FakeEngine.kt` (default, scenario-aware), `LiteRtLmEngine.kt`
  (integration-point stub with exact LiteRT-LM call sequence documented),
  `ApiEngine.kt` (provider adapter stub), `ModelFileValidator.kt`.
- `ui/` — `MainActivity.kt`, `AppNav.kt`, `AppViewModel.kt`,
  `theme/Theme.kt` (6 themes), `components/` (avatar, tweaker, chips),
  `screens/` (one file per screen).
- `di/` — `AppContainer.kt`: hand-rolled dependency container (no Hilt in
  v0.1 — fewer moving parts, faster builds; revisit if the graph grows).

## Entities
- **AiModel**(id, name, source: LOCAL/OPENAI_COMPATIBLE/ANTHROPIC/GEMINI/OTHER_API,
  localPath?, baseUrl?, remoteModelName?, contextSize, gpuLayers ("Auto"/"CPU"/"GPU"),
  capabilities: ModelCapabilities, createdAt)
- **Persona**(id, name, tagline, description, personalityTraits: List<String>,
  tone, systemPrompt, scenarioId, modelId → AiModel, avatarColor: Int,
  isFavorite, createdAt)
- **Chat**(id, personaId, title, directionOverride: AUTO/LTR/RTL,
  pinned, favorite, lastMessageAt, createdAt)
- **Message**(id, chatId, role: USER/ASSISTANT/SYSTEM_NOTICE, text,
  choices: List<String> (game), imagePlaceholder: Boolean, createdAt)
- **MemoryItem**(id, personaId? (null = global), text, createdAt)
- **AppSettings** (DataStore): themeId, globalSystemPrompt, memoryEnabled,
  languageTag, autoSaveChats, notificationsEnabled, soundEnabled,
  vibrationEnabled, privacyMode, welcomeSeen.
- **Scenario**(id, title, tagline, framingPrompt, openingLine?) — code-defined
  catalogue: general, companion, storyteller, game_maker.

Relationships: AiModel 1—n Persona; Persona 1—n Chat; Chat 1—n Message;
Persona 1—n MemoryItem. Deleting a model that personas use is blocked in
the repository (returns `AppError.ModelInUse`) — the UI re-points personas
instead of orphaning them.

## InferenceEngine
```kotlin
interface InferenceEngine {
    val id: String
    fun capabilities(model: AiModel): ModelCapabilities
    suspend fun load(model: AiModel): AppResult<Unit>
    fun generate(request: GenerateRequest): Flow<GenerateChunk> // Text / Choices / Done / Error
    suspend fun unload()
}
data class GenerateRequest(
    val model: AiModel, val systemPrompt: String,
    val history: List<Turn>, val userText: String, val scenarioId: String,
)
```
- `FakeEngine` — deterministic, offline, streams word-by-word with a small
  delay; scenario-aware (story continuation, game scene + `choices` chunk).
- `LiteRtLmEngine` (Phase 1) — maps 1:1 onto the verified LiteRT-LM API:
  `Engine(EngineConfig(modelPath, backend, visionBackend, audioBackend,
  maxNumTokens = contextSize))` → `initialize()` → per chat
  `engine.createConversation(ConversationConfig(samplerConfig,
  systemInstruction = Contents.of(Content.Text(systemPrompt)), tools))` →
  `conversation.sendMessageAsync(Contents, MessageCallback)` bridged to a
  `callbackFlow`. One Engine per loaded model, one Conversation per chat;
  persona/model switch = close conversation, create a new one.
- `ApiEngine` (Phase 3) — one adapter per provider family behind the same
  interface; API keys never leave Keystore-backed storage.

## Theming
`AppTheme` enum → `ThemeSpec(colorScheme, gradientStart, gradientEnd,
accentGold?)`. `MyAiTheme(themeId)` wraps Material3. Screens use
`MaterialTheme.colorScheme` + the spec's gradient for hero areas only.

## Errors & threading
- `sealed class AppError` + `sealed class AppResult<out T>` (Ok/Err).
- All DB/engine work on `Dispatchers.IO`; streaming on `Dispatchers.Default`;
  UI state via `StateFlow`. No blocking calls on the main thread.
- ViewModels expose one-off events (snackbar) via a `SharedFlow<String>`.

## Persistence notes
Room DB `myai.db`, version 1, `fallbackToDestructiveMigration` acceptable
pre-1.0 only (flagged in DEVLOG). Lists (traits, choices, capabilities)
are stored as JSON-ish delimited strings via small converters in `data/`
to keep the schema simple and export-friendly.
