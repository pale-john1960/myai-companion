# Building an App Like Google AI Edge Gallery — Technical Guide

**Audience:** A human developer *or* an AI coding agent implementing the app from scratch.
**Language / stack verdict:** **Kotlin** (see §2). Java is possible but is the wrong tool for this job.
**Runtime:** LiteRT-LM (`com.google.ai.edge.litertlm`) on Android.
**Reference app:** Google AI Edge Gallery (`google-ai-edge/gallery`, Apache 2.0).
**Companion project this guide was distilled from:** MyAI Companion — a Kotlin/Compose local-LLM chat app built after studying Gallery's architecture.

> **Copyright / study rule (read first, agent):** Gallery is Apache 2.0, but the working policy for Ali's projects is stricter: **study architecture and APIs only — write all code original, copy no Gallery source, layouts, strings, or assets, and never bundle a model file in the repo or APK.** Models are user-supplied / user-downloaded under their own licences. This guide follows that rule: every snippet below is written from the *public LiteRT-LM API documentation*, not copied from Gallery source.

> **Version pinning (agent: do not improvise this):**
> - Verified working in a real project: `litertlm-android:0.18.1`, API signatures checked against the actual AAR (`Engine`, `EngineConfig`, `Conversation`, `ConversationConfig`, `SamplerConfig`, `Contents`, `Message`, `Backend`).
> - Google's docs show `latest.release` in examples. **Never ship `latest.release`** — pin an exact version, build, and only then consider upgrading. Newer versions exist; an upgrade is a deliberate, tested step, not a default.
> - Kotlin metadata warning: `litertlm-android` 0.17.0–0.18.1 carry Kotlin 2.4.0 metadata, so the consuming module needs **Kotlin 2.3+** (a 2.2.x compiler fails with "incompatible version of Kotlin" errors). If you must stay on Kotlin 2.2, use `litertlm-android:0.16.1` instead. Check this *before* writing inference code — it is the #1 first-build failure.

---

## 1. What Edge Gallery actually is

Gallery is not "a chatbot app". It is a **showcase + model manager + inference harness** for on-device LLMs:

| Gallery feature | What it really is, technically |
|---|---|
| **AI Chat** | Multi-turn `Conversation` over a loaded LiteRT-LM engine, streamed to a Compose UI, history persisted locally |
| **Prompt Lab** | Single-turn generation: one `Conversation` (or one-shot send), often lower temperature, no long history — for summarise / rewrite / extract style tasks |
| **Ask Image** | Multimodal message: `Content.ImageFile` / `ImageBytes` + text, requires a vision-capable model *and* a `visionBackend` on the engine |
| **Audio / voice** | `Content.AudioBytes` / `AudioFile` input (audio-capable model + `audioBackend`); speech-in via Android speech APIs, speech-out via TTS — those two are app code, not the model |
| **Model Manager** | A remote **allowlist JSON** (model id, file, size, capabilities, default sampler config, supported tasks, accelerators) + download/import/delete/switch |
| **Benchmark** | Timed prefill/decode runs against the loaded engine on the user's real hardware; results are device-specific, never trust a published number for your device |
| **Agent Skills** (newer Gallery) | Toggleable skill folders (`SKILL.md` + optional scripts/resources) whose instructions/tools are injected for a chat |
| **MCP support** (newer Gallery, experimental, Android) | The app acts as an **MCP client over Streamable HTTP**: it fetches a remote MCP server's tool schemas, injects them into the on-device model's context, the model decides calls locally, the app executes them against the server (see §10) |

Key mental model: **the model file + LiteRT-LM engine do inference, entirely offline. Everything else — UI, downloads, persistence, tools, internet — is ordinary Android app code you write.** Most failed clones fail because they blur that line.

---

## 2. Kotlin vs Java — the verdict

**Use Kotlin. Do not build this in Java.** Reasons, in order of how much pain they save:

1. **The LiteRT-LM API is Kotlin-first.** Official docs, samples, and the Gallery app itself are Kotlin. The streaming API returns a Kotlin **`Flow<Message>`**; the tool API uses Kotlin **annotations + reflection over Kotlin functions** (`@Tool`, `@ToolParam` on a `ToolSet`). In Java you lose the Flow form (you're left with callbacks), coroutines, and idiomatic tool definitions.
2. **Jetpack Compose is Kotlin-only in practice.** Gallery's UI, and any modern Android UI, is Compose. Java forces you back to Views/XML.
3. **Coroutines are load-bearing here.** Model load takes seconds, generation is a long stream, downloads are background work. Kotlin coroutines + `StateFlow` are the intended tools; Java threads/executors will work but every sample you read must be translated.
4. **Null safety matters.** Model paths, tool arguments, and partial streamed messages are all nullable-heavy surfaces.

Java is only reasonable if the app is a thin Java shell that *calls* a Kotlin inference module — i.e. Kotlin still does the work. **Agent instruction: create the project as Kotlin + Compose from step 1. Do not "start in Java and port later".**

Recommended stack (all permissive licences):

```
UI          Jetpack Compose + Material 3, single Activity
Language    Kotlin 2.3+ (see version note above), Coroutines + Flow
DI          Hilt (or manual DI for a small app — pick one, stay consistent)
Inference   com.google.ai.edge.litertlm:litertlm-android:0.18.1 (pinned)
Storage     Room (chats, messages, models) + DataStore (settings, prompts)
Downloads   WorkManager + OkHttp (resumable, foreground notification)
Networking  OkHttp / Retrofit (tools, MCP, optional cloud APIs only)
Images      Coil (chat attachments, avatars)
```

---

## 3. Architecture

Keep the engine behind an interface. This is the single most valuable design decision — it lets you add a cloud engine, a fake engine for UI tests, and swap LiteRT-LM versions without touching the UI.

```
┌─────────────────────────────────────────────────────┐
│ UI (Compose)  Chat / PromptLab / AskImage / Models  │
│               Benchmark / Settings / Tool approval  │
├─────────────────────────────────────────────────────┤
│ ViewModels    StateFlow<UiState>, intents, no       │
│               Android-framework or LiteRT-LM types  │
├─────────────────────────────────────────────────────┤
│ Domain        InferenceEngine (interface)           │
│               EngineRouter (local vs cloud)         │
│               ToolRegistry, ChatRepository          │
├──────────────┬──────────────────┬───────────────────┤
│ LiteRtLm-    │ CloudApiEngine   │ Tool executors    │
│ Engine       │ (optional,       │ (Kotlin code:     │
│ (only place  │  OpenAI-compat.  │  web, calendar…)  │
│  LiteRT-LM   │  streaming)      │                   │
│  is imported)│                  │                   │
├──────────────┴──────────────────┴───────────────────┤
│ Data  Room DB · DataStore · Model files on disk     │
│       WorkManager download worker · Allowlist repo  │
└─────────────────────────────────────────────────────┘
```

Rules (agent: treat as invariants):

- **One engine owner.** Exactly one class owns the `Engine` and the active `Conversation`. All create / stream / cancel / close operations are serialised through a single-thread executor or a `Mutex`. LiteRT-LM does **not** tolerate concurrent conversations on one engine — violating this causes `FAILED_PRECONDITION` errors or native crashes.
- **No silent fallbacks.** If the local engine fails, surface the real error. Never quietly substitute a fake/demo engine — a UI shell that pretends to chat is a defect, not a fallback.
- **UI never touches a model file path directly.** It goes through the model repository, which validates the file (see §5).

Suggested `InferenceEngine` contract:

```kotlin
interface InferenceEngine {
    val state: StateFlow<EngineState>          // Idle / Loading / Ready / Generating / Error
    suspend fun load(model: AiModel)            // validates, builds Engine, initialize() off main thread
    suspend fun unload()                        // close conversation, then engine — exactly once
    fun generate(request: GenerateRequest): Flow<GenerateEvent>  // Token(text) / ToolCall / Done / Error
    suspend fun cancel()
}

data class GenerateRequest(
    val systemPrompt: String?,
    val history: List<ChatMessage>,             // prior turns, oldest → newest
    val userContent: List<ContentPart>,         // text + optional image/audio parts
    val sampler: SamplerSettings,               // temperature / topK / topP
    val toolsEnabled: Boolean,
)
```

---

## 4. Project setup

### 4.1 Gradle

```kotlin
// app/build.gradle.kts
android {
    defaultConfig {
        minSdk = 24            // litertlm-android 0.18.x declares minSdk 24
        // Models are 0.5–4+ GB. The APK itself stays small: models are
        // downloaded to filesDir / externalFilesDir, NEVER put in assets/.
    }
}

dependencies {
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.18.1") // PINNED
    implementation("androidx.work:work-runtime-ktx:<version>")
    implementation("com.squareup.okhttp3:okhttp:<version>")
    // Compose BOM, Room, DataStore, Hilt, Coil — normal current versions
}
```

Use a version catalog (`libs.versions.toml`) so the LiteRT-LM pin lives in exactly one place.

### 4.2 AndroidManifest

```xml
<!-- Downloads, tools, MCP, optional cloud engine. Inference itself needs NONE of these. -->
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_DATA_SYNC" />
<!-- Only if you offer in-app camera capture for Ask Image -->
<uses-permission android:name="android.permission.CAMERA" />

<application ...>
    <!-- REQUIRED for the GPU backend; without these, GPU init fails on many devices -->
    <uses-native-library android:name="libvndksupport.so" android:required="false" />
    <uses-native-library android:name="libOpenCL.so" android:required="false" />
</application>
```

---

## 5. Models: format, registry, download, storage

### 5.1 Format

- Current format: **`.litertlm`** — one file per model (weights + tokenizer + chat template).
- Legacy format: `.task` (MediaPipe LLM Inference API era, e.g. old Gemma 3n builds). **Do not build new work on `.task`** — among other limits it does not support a native system prompt; `.litertlm` + LiteRT-LM does (§7). Support `.task` only if you deliberately maintain a legacy MediaPipe path.
- Source: Hugging Face, `litert-community` and model authors' orgs. Verified starter models:

| Model | File | Approx. size | Notes |
|---|---|---|---|
| Gemma 4 E2B (IT) | `gemma-4-E2B-it.litertlm` | ~2.6 GB | **Start here.** Multimodal, 32K-class context, tool-capable |
| Gemma 4 E4B (IT) | `gemma-4-E4B-it.litertlm` | ~3.7 GB | Better quality / tool use, needs a stronger phone |
| Qwen3 0.6B / 4B (Instruct) | `*.litertlm` | ~0.6 GB / ~2.5 GB | Small one is ideal for CI-style smoke tests |

### 5.2 The allowlist (model registry)

Do not hard-code models in Kotlin. Ship/fetch a JSON registry, exactly as Gallery does conceptually:

```json
{
  "models": [
    {
      "id": "litert-community/gemma-4-E2B-it-litert-lm",
      "displayName": "Gemma 4 E2B",
      "fileName": "gemma-4-E2B-it.litertlm",
      "downloadUrl": "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
      "sizeBytes": 2642000000,
      "sha256": "<fill from the HF repo>",
      "gated": false,
      "capabilities": { "vision": true, "audio": true, "tools": true },
      "tasks": ["chat", "prompt_lab", "ask_image"],
      "accelerators": ["gpu", "cpu"],
      "defaultSampler": { "temperature": 0.8, "topK": 40, "topP": 0.95 },
      "maxContextTokens": 8192
    }
  ]
}
```

The UI enables features **from `capabilities`** — e.g. hide/disable Ask Image for a text-only model instead of letting it fail at runtime.

### 5.3 Downloading (WorkManager)

Models are multi-GB: a plain coroutine download will be killed. Use WorkManager, as Gallery does:

1. `DownloadRepository.downloadModel(model)` enqueues a `OneTimeWorkRequest` (constraints: unmetered network optional, battery-not-low optional — ask, don't assume).
2. `DownloadWorker : CoroutineWorker` downloads to `fileName + ".tmp"`:
   - **Resume:** if the `.tmp` file exists, send `Range: bytes=<existingLength>-` and append.
   - **Foreground:** call `setForeground()` with a progress notification; report progress via `setProgress()` (throttle to ~every 500 ms).
   - **Gated models:** Hugging Face OAuth (AppAuth) or a user-supplied HF token, sent as `Authorization: Bearer …`. Store tokens in encrypted storage / Keystore — never in plain DataStore, never in the repo.
   - **On success:** verify size (and SHA-256 if the registry has it), then rename `.tmp` → final name atomically.
   - **On failure:** keep the `.tmp` for resume, expose a typed error + Retry action. Never mark a partial file as "downloaded".
3. UI observes WorkManager progress by request id and renders `ModelDownloadStatus`: `NOT_DOWNLOADED / DOWNLOADING(pct) / DOWNLOADED / ERROR / IMPORTED`.

**Import path:** also let the user pick a local `.litertlm` they already have. Copy it into your app's model directory (or record its path, see the trap below) and register it with `IMPORTED` status.

> ⚠️ **The `content://` trap (verified in a real build):** an Android file-picker returns a `content://` URI. **The native LiteRT-LM engine cannot open `content://` — it needs a real filesystem path.** Either copy the picked file into your model dir and use that absolute path, or require/display an absolute path like `/storage/emulated/0/models/gemma-4-E2B-it.litertlm`. Detect the `content://` case and show a clear message; do not pass it to `EngineConfig` and let it fail cryptically.

### 5.4 Storage location

- Preferred: `context.getExternalFilesDir("models")` or `filesDir/models` — app-private, no broad storage permission needed, deleted on uninstall (tell the user that).
- Never in `assets/`, never in the APK/AAB, never committed to git (add `*.litertlm` and `*.task` to `.gitignore`).

---

## 6. Loading a model — the Engine lifecycle

```kotlin
import com.google.ai.edge.litertlm.*

class LiteRtLmEngine(private val appContext: Context) : InferenceEngine {

    private val mutex = Mutex()                 // serialises ALL engine/conversation ops
    private var engine: Engine? = null
    private var loadedModelId: String? = null

    override suspend fun load(model: AiModel) = mutex.withLock {
        // 1. Validate BEFORE constructing anything
        require(!model.path.startsWith("content://")) {
            "Model must be an absolute file path, not a content:// URI"
        }
        val file = File(model.path)
        check(file.exists() && file.length() > 0) { "Model file not found: ${model.path}" }

        // 2. Same model already loaded? Nothing to do.
        if (engine != null && loadedModelId == model.id) return@withLock

        unloadLocked()                          // close previous engine exactly once

        // 3. Try GPU first (if the model/device allow it), fall back ONCE to CPU
        engine = try {
            buildAndInit(model, backend = Backend.GPU())
        } catch (gpuError: Exception) {
            if (model.backendPref == BackendPref.GPU_ONLY) throw gpuError
            buildAndInit(model, backend = Backend.CPU())
        }
        loadedModelId = model.id
    }

    private suspend fun buildAndInit(model: AiModel, backend: Backend): Engine {
        val config = EngineConfig(
            modelPath = model.path,             // absolute path, see §5.3 trap
            backend = backend,
            visionBackend = if (model.capabilities.vision) Backend.GPU() else null,
            audioBackend = if (model.capabilities.audio) Backend.CPU() else null,
            cacheDir = appContext.cacheDir.absolutePath,  // faster 2nd load
            // maxNumTokens = model.maxContextTokens,     // if you cap context here
        )
        val newEngine = Engine(config)
        // initialize() blocks for seconds (up to ~10s): background dispatcher ONLY
        withContext(Dispatchers.IO) { newEngine.initialize() }
        return newEngine  // store ONLY after initialize() succeeds —
                          // close() on a failed-init engine throws IllegalStateException
    }

    override suspend fun unload() = mutex.withLock { unloadLocked() }

    private fun unloadLocked() {
        engine?.let { runCatching { it.close() } }  // close ONCE; a 2nd close throws
        engine = null
        loadedModelId = null
    }
}
```

Lifecycle rules (agent: these are all real failure modes, not style):

1. `initialize()` off the main thread, always. Show a real "Loading model…" state — first load is seconds, not milliseconds.
2. Store the `Engine` reference **only after** `initialize()` returns. Closing an engine whose init threw, or closing twice, throws `IllegalStateException`.
3. One engine at a time. Switching models = close old → build new. Do not keep two multi-GB models resident.
4. `cacheDir` noticeably speeds up repeat loads. Always set it.
5. GPU → CPU fallback happens **once, at load time**, and the UI should say which backend actually ended up active.
6. NPU is a third option (`Backend.NPU(nativeLibraryDir = context.applicationInfo.nativeLibraryDir)`) but is vendor-specific — treat it as experimental, behind the same fallback chain: NPU → GPU → CPU.
7. Optional speed-up: Multi-Token Prediction via `ExperimentalFlags.enableSpeculativeDecoding = true` (set *before* `initialize()`, `@OptIn(ExperimentalApi::class)`) — recommended by Google for GPU backends; benchmark before/after on the target device, don't assume.

---

## 7. Conversation: system prompt, history, sampler, streaming

This is the upgrade that matters most vs the old MediaPipe era: **`.litertlm` supports a native system instruction.** Use it — never fake a system prompt by prepending it to the first user message.

```kotlin
val conversationConfig = ConversationConfig(
    systemInstruction = Contents.of(systemPrompt),          // native, per persona/chat
    initialMessages = history.map { msg ->                  // prior turns only
        if (msg.role == Role.USER) Message.user(msg.text) else Message.model(msg.text)
    },
    samplerConfig = SamplerConfig(
        topK = sampler.topK,
        topP = sampler.topP,                                // Double
        temperature = sampler.temperature,                  // Double
    ),
    // tools = listOf(tool(myToolSet)),                    // see §9
    // automaticToolCalling = true,                       // default; see §9.3
    // thinkingConfig = ThinkingConfig(enableThinking = true, thinkingTokenBudget = 1024),
)
```

Generation, streamed (the only form a chat UI should use):

```kotlin
fun generate(request: GenerateRequest): Flow<GenerateEvent> = flow {
    mutex.withLock { /* engine must already be loaded; error clearly if not */ }
    val conversation = engine!!.createConversation(buildConfig(request))
    try {
        var lastText = ""
        conversation.sendMessageAsync(buildContents(request))   // Flow<Message>
            .collect { message ->
                val full = message.toString()                   // streamed Messages are CUMULATIVE
                val delta = full.removePrefix(lastText)         // emit only the new chunk
                lastText = full
                if (delta.isNotEmpty()) emit(GenerateEvent.Token(delta))
            }
        emit(GenerateEvent.Done(lastText))
    } catch (e: Exception) {
        emit(GenerateEvent.Error(e))                            // LiteRtLmJniException etc. — surface it
    } finally {
        runCatching { conversation.close() }                    // conversations are per-request here
    }
}
```

Design decisions, stated explicitly so an agent doesn't re-litigate them:

- **Conversation-per-request vs long-lived conversation:** creating a fresh `Conversation` per send, seeded with `initialMessages` = persisted history + `systemInstruction` = current persona prompt, gives you chat/persona isolation and lets the user edit history, system prompt, or sampler mid-chat and have it take effect on the next message. It costs some KV-cache reuse. A long-lived conversation per chat is faster for rapid back-and-forth but makes edits messy. **Default: per-request for a chat app; long-lived only for a Prompt Lab / benchmark loop.** Pick one per feature and document it in code.
- **Cumulative streaming:** the Flow emits progressively longer `Message`s, not deltas. Diff against the previous emission (as above) before appending to the UI bubble, or you'll duplicate text.
- **History & context limits:** the model's context is finite (check the registry value, e.g. 8K–32K). When persisted history approaches it, truncate oldest turns first or summarise them into the system instruction. Never just let the native layer overflow-error.
- **Cancellation:** cancelling the collecting coroutine stops UI updates; also call `conversation.close()` (in `finally`) so the native side is released. Don't reuse a cancelled conversation.
- **Thinking models:** if the model supports it, `ThinkingConfig` routes reasoning to a separate `thought` channel (`response.channels["thought"]`) — render it collapsed/separately, never mixed into the answer text.
- **Sampler defaults:** chat ≈ `temperature 0.8, topK 40, topP 0.95`; extraction/Prompt Lab ≈ `0.2–0.4`; tool calling ≈ greedy-ish (`temperature 0.0–0.3, topK 1`) for reliable call syntax. Expose all three per model in the Add/Edit Model UI and **actually pass them through** — hard-coded sampler values behind a pretty UI is a known defect pattern.

### The three send forms (know all three, use the Flow)

| API | Behaviour | Use for |
|---|---|---|
| `sendMessage(contents): Message` | Blocking, complete reply | Tests, one-shot Prompt Lab, manual tool loop (§9.3) |
| `sendMessageAsync(contents, callback)` | Callback streaming | Java interop, non-coroutine code |
| `sendMessageAsync(contents): Flow<Message>` | Coroutine streaming | **All Compose UI** |

---

## 8. Feature recipes

### 8.1 AI Chat
§6 + §7 as-is. Persist every completed turn to Room (chat id, role, text, timestamps, model id). Restore = reload history into `initialMessages`. Support stop-generation, regenerate (resend with last user turn), and per-chat system prompt override: `effectivePrompt = personaPrompt.ifBlank { globalPrompt }`.

### 8.2 Prompt Lab
One-shot: create conversation with an empty/minimal system instruction, `sendMessage()` or a single collected Flow, discard the conversation. Provide task templates (summarise, rewrite, extract JSON) as *system-instruction + user-template* pairs. Show latency + token counts if available.

### 8.3 Ask Image (vision)
Requires: model capability `vision == true` **and** engine built with `visionBackend != null` (§6) — if the user switches to a vision model, the engine must be **rebuilt**, backends are an `EngineConfig` property, not a conversation property.

```kotlin
val contents = Contents.of(
    Content.ImageFile(imagePath),               // or Content.ImageBytes(bytes)
    Content.Text("Describe this image. What is the text on the sign?")
)
conversation.sendMessageAsync(contents).collect { /* stream as usual */ }
```

Downscale large photos before sending (e.g. max ~1024–1568 px on the long edge, JPEG) — full-resolution camera images waste prefill time and memory. Copy a picker `content://` image into `cacheDir` first so you have a real path for `ImageFile`.

### 8.4 Audio in / speech out
- Audio *understanding*: `Content.AudioBytes(bytes)` / `Content.AudioFile(path)`, model capability `audio == true`, engine `audioBackend != null`.
- Speech *input* (dictation): Android `SpeechRecognizer` → text → normal text message. App code.
- Speech *output*: Android TTS reading the completed (or streaming) reply. App code. Neither dictation nor TTS is a LiteRT-LM feature — don't go looking for it in the API.

### 8.5 Benchmark
For a fixed prompt set: record time-to-first-token (first Flow emission), total time, and output length → approximate decode tok/s; run a warm-up generation first and discard it. Present per-device results with the backend actually used (GPU/CPU) labelled. Never compare across devices without labelling both.

---

## 9. Tool calling (the model's hands)

Tool calling is built into LiteRT-LM. The model does not execute anything — it *emits a structured call*, LiteRT-LM (or your code) executes your Kotlin function, the result goes back to the model, and the model writes the final answer.

> **Model capability gate:** tool calling only works reliably on models trained for it (Gemma 4 family, FunctionGemma). A model that wasn't will ignore tools or emit malformed calls. Gate the Tools UI on the registry's `capabilities.tools`, and use near-greedy sampling for tool turns (§7).

### 9.1 Defining tools with Kotlin functions (preferred)

```kotlin
import com.google.ai.edge.litertlm.Tool
import com.google.ai.edge.litertlm.ToolParam
import com.google.ai.edge.litertlm.ToolSet

class DeviceToolSet(private val context: Context) : ToolSet {

    @Tool(description = "Get the current time in a timezone, e.g. Asia/Tehran")
    fun currentTime(
        @ToolParam(description = "IANA timezone id") zone: String = "UTC",
    ): Map<String, Any> {
        val now = java.time.ZonedDateTime.now(java.time.ZoneId.of(zone))
        return mapOf("zone" to zone, "iso" to now.toString())
    }
}
```

- Parameter types: `String`, `Int`, `Boolean`, `Float`, `Double`, or `List<…>` of those. Nullable = optional; a default value = optional with default. Put the default *in the description text too*.
- Return types: `Map`/`List`/primitives become JSON for the model. Prefer `Map<String, Any>` for structured results.
- The schema is generated from your annotations — write descriptions like API docs, the model only knows what the description says.

### 9.2 Defining tools with an OpenAPI spec (when you need control)

Implement `OpenApiTool`: `getToolDescriptionJsonString()` returns the JSON schema, `execute(paramsJsonString): String` parses the args JSON and returns a result JSON string. Use this for dynamically-loaded tools (e.g. MCP tools, §10.2) where there is no Kotlin function at compile time.

### 9.3 Registering, automatic vs manual execution

```kotlin
val conversation = engine.createConversation(
    ConversationConfig(
        tools = listOf(tool(DeviceToolSet(context)), tool(WebToolSet(httpClient))),
        automaticToolCalling = true,   // default
    )
)
```

- **Automatic (default):** LiteRT-LM executes the tool and feeds the result back itself; your Flow just receives the final answer. Right choice for safe, local, read-only tools.
- **Manual (`automaticToolCalling = false`):** the reply `Message` arrives with `toolCalls` populated and `OpenApiTool.execute()` is *not* called. You inspect/approve/execute, then reply with `Message.tool(Contents.of(Content.ToolResponse(name, resultJson)))` and send again. **Mandatory for anything consequential** — sending messages, spending money, deleting data, or any internet write (§10): show the user the tool name + arguments and get approval first.

---

## 10. Internet access — how a local model "uses the internet"

**The fact to internalise: the model itself has no internet. Ever.** Inference is offline. Internet enters only through **code you write around the model**, in exactly four ways:

| # | Mechanism | Internet used for | Who decides |
|---|---|---|---|
| 1 | Model download (§5.3) | Fetching the `.litertlm` file itself | User (taps Download) |
| 2 | **Native tools** (§9) whose Kotlin body calls an API | Web search, weather, fetch-a-URL, maps, … | Model proposes, your code executes |
| 3 | **MCP client** (§10.2) | Calling tools hosted on a remote MCP server | Model proposes, app proxies to server |
| 4 | Cloud engine fallback | Sending the whole prompt to e.g. an OpenAI-compatible API | User (selects a cloud model) |

If a requirement says "the local model should browse the web", it means #2 or #3. Implement #2 first — it's ~100 lines and fully under your control.

### 10.1 Native web tool (recommended first implementation)

```kotlin
class WebToolSet(private val http: OkHttpClient) : ToolSet {

    @Tool(description = "Search the web for current information. Returns titles, snippets and URLs. Use for anything that may have changed after training, or that you do not know.")
    fun webSearch(
        @ToolParam(description = "Search query, in the language of the topic") query: String,
    ): Map<String, Any> {
        // Call a REAL search API with a key from secure storage — e.g. Brave / Tavily / Serper.
        // Do NOT scrape a search engine's HTML; it breaks and may violate its terms.
        val results = SearchApiClient(http).search(query, maxResults = 5)
        return mapOf(
            "query" to query,
            "results" to results.map { mapOf("title" to it.title, "url" to it.url, "snippet" to it.snippet) },
        )
    }

    @Tool(description = "Fetch and read the main text of a web page by URL. Use after web_search to read a result in full.")
    fun fetchUrl(
        @ToolParam(description = "Full https URL to read") url: String,
    ): Map<String, Any> {
        require(url.startsWith("https://")) { "Only https URLs are allowed" }
        val html = HttpFetcher(http).get(url)                    // timeouts: 10s connect / 20s read
        val text = HtmlToText.extractMainText(html)
        return mapOf("url" to url, "text" to text.take(8_000))   // TRUNCATE: context is precious
    }
}
```

Internet-tool rules (agent: all mandatory):

1. **HTTPS only.** Android blocks cleartext by default anyway; keep it that way (this is also why Gallery's MCP needs an HTTPS URL — even for a server on the same machine, via a tunnel).
2. **Keys in Keystore/encrypted storage**, injected at runtime. Never hard-code an API key, never commit one.
3. **Truncate everything** you return to the model (search: ~5 results, snippets only; fetch: ~4–8K chars). A raw web page will blow the context window and destroy answer quality.
4. **Timeouts + typed errors.** A failed search returns a result map like `{"error": "network_unavailable"}` so the model can tell the user, instead of throwing through the conversation.
5. **Citations:** return URLs in the tool result and instruct in the system prompt: *"When you use web_search results, cite the URL for each claim."* The model can't cite what you didn't give it.
6. **Approval for writes:** read-only search/fetch can run automatically; anything that posts, sends, buys, or deletes goes through manual tool calling (§9.3) + a user approval UI showing the exact arguments.
7. **Privacy copy:** the moment a tool fires, data leaves the device. Say so in the UI ("This chat can use the web — searches are sent to <provider>"). The offline promise applies to inference, not to tools the user enabled.
8. Set `INTERNET` permission, obviously — and note it is *only* needed for §5.3/§10, never for inference.

### 10.2 MCP client (Gallery's approach, experimental)

Model Context Protocol lets the app import tools from an external server instead of hand-writing each one:

```
App (MCP client) ──HTTPS, Streamable HTTP──► MCP server (your PC / cloud)
   │  1. POST initialize, then tools/list                     ▲
   │  2. Convert each tool's JSON schema → OpenApiTool        │ tools/call
   │  3. Register tools in ConversationConfig                 │
   │  4. Model (on-device) decides a call → app sends ────────┘
   │  5. Server result → ToolResponse → model writes the answer
```

Implementation outline for your own app:

1. Settings UI: user adds a server URL (`https://…/mcp`), optional auth header (store like an API key) or OAuth.
2. Client: JSON-RPC over Streamable HTTP — `initialize`, then `tools/list`. Cache the tool list per server; refresh on reconnect.
3. Wrap each remote tool as a dynamic `OpenApiTool` (§9.2): description JSON = the server's schema; `execute()` = a `tools/call` POST, returning the server's result as JSON.
4. Register enabled servers' tools in `ConversationConfig.tools`, preferably with **manual** tool calling so the user approves calls to a third-party server.
5. Examples that exist in the wild for Gallery: DuckDuckGo web search MCP, web-fetch MCP, Google Maps / Workspace MCPs. Expect flakiness from free search backends — surface errors, allow retry.

Choose **native tools** when the set of integrations is small and fixed (simpler, offline-schema, no server to run). Choose **MCP** when you want user-extensible integrations without shipping app updates.

### 10.3 Agent Skills (optional, Gallery-style)

A skill = a folder with a `SKILL.md` (name, description, instructions, optional tool/JS declarations). The app lists skills, the user toggles them per chat, and enabled skills' instructions are merged into the system instruction (and their declared tools registered). This is a *prompt-packaging* feature, not a runtime feature — implement it last, as data, after §9 works.

### 10.4 Cloud engine (optional escape hatch)

An OpenAI-compatible streaming client (OkHttp + SSE parsing) behind the same `InferenceEngine` interface, selected by `EngineRouter` when the chosen model is a cloud model. Keep it visibly distinct in the UI (cloud icon, "prompts leave this device") and store its API key in Keystore. Anthropic/Gemini native APIs need their own adapters — return an explicit "adapter not implemented" error rather than pretending OpenAI-compat covers them.

---

## 11. Persistence

**Room:**
- `ModelEntity` — registry fields + local path + download status + sampler defaults + capabilities.
- `ChatEntity` — id, title, persona/model id, system prompt snapshot, created/updated.
- `MessageEntity` — chat id, role, text, attachments (image/audio paths), tool-call info, timestamps.

**DataStore:** global system prompt, theme, last-used model, backend preference, MCP server list (URLs only — secrets in Keystore).

**Chat history restore** = read `MessageEntity`s → `initialMessages` (§7). Persist a turn only when generation completes (or persist the partial with an "interrupted" flag) — never lose the user's own message on a crash.

---

## 12. Performance & device reality

- Load time ~seconds–10s; prefill is the expensive phase for long histories/images; decode speed varies wildly by device/backend. Benchmark on the *target* phone (§8.5).
- RAM: the phone needs roughly the model size + KV cache + app. A 3.7 GB model on a 6 GB phone is a bad time — offer the smaller model first.
- Thermal throttling is real in long generations: expect decode to slow over minutes. Nothing to code around except not re-prefilling huge histories every turn (§7 trade-off).
- Keep generation on `Dispatchers.IO`/a dedicated executor; keep the UI thread for UI. A blocked main thread during `initialize()` is an ANR, not a slow load.

---

## 13. Build order for an implementing agent

Do these in order. Each phase has an acceptance test — **do not proceed past a failing phase, and do not report a phase done from code inspection alone; it must build and run.**

| Phase | Work | Acceptance test |
|---|---|---|
| 0 | Kotlin + Compose project, version catalog, LiteRT-LM pinned, manifest (§4) | `./gradlew assembleDebug` succeeds with the LiteRT-LM import present |
| 1 | Model file on device manually (`adb push` a small model, e.g. Qwen3 0.6B, to the models dir) | File visible at an absolute path on the device |
| 2 | `LiteRtLmEngine.load()` + one hardcoded conversation, logcat output only | Real streamed reply from the real model in logcat; GPU→CPU fallback demonstrably works (force a GPU failure) |
| 3 | Chat UI over the `InferenceEngine` interface, streaming bubbles, stop button | Two-turn conversation where turn 2 demonstrably remembers turn 1 |
| 4 | Room persistence + history restore + system prompt (global + per-chat) | Kill and relaunch mid-chat-history; set a system prompt ("You are a pirate") and show the behaviour change |
| 5 | Model Manager: allowlist, WorkManager download with resume + progress, import, delete, switch | Download the 2.6 GB E2B over Wi-Fi, kill the app mid-download, resume completes; switch models and chat |
| 6 | Sampler + backend settings in Add/Edit Model, wired through to `SamplerConfig`/`EngineConfig` | Changing temperature visibly changes output style; backend label shows the backend actually in use |
| 7 | Prompt Lab + Ask Image (capability-gated) | Ask Image answers a question about a real photo with a vision model, and is disabled for a text-only model |
| 8 | Tools: one local tool (e.g. current time), automatic mode | Asking the time produces a tool call and a correct answer |
| 9 | Internet: `web_search` + `fetch_url` tools (§10.1), citations in system prompt | Ask a post-training-cutoff question; answer contains facts from results **with URLs**; airplane-mode run fails gracefully with the typed error |
| 10 | Manual tool approval + (optional) MCP client + (optional) cloud engine | A write-action tool shows an approval dialog with exact arguments before executing |

**Definition of done for the whole app:** a fresh clone builds with one Gradle command, a first-time user can download E2B inside the app, chat with a custom system prompt, ask about a photo, and ask a current-events question that is answered via the web tool with citations — all demonstrated on a real device, not asserted.

---

## 14. Troubleshooting

| Symptom | Likely cause | Fix |
|---|---|---|
| "Incompatible version of Kotlin" on LiteRT-LM classes | Library metadata 2.4.0 vs Kotlin ≤2.2 compiler | Kotlin 2.3+, or pin `litertlm-android:0.16.1` (§0 note) |
| Engine init fails instantly with a file error | `content://` URI or relative path passed as `modelPath` | Absolute filesystem path only (§5.3); copy picker files into the models dir |
| GPU init fails / native crash on load | Missing `uses-native-library` entries, or device OpenCL issue | Add both manifest entries (§4.2); ensure GPU→CPU fallback (§6) catches it |
| `IllegalStateException` on close | Double-close, or closing an engine whose `initialize()` threw | Store engine only after successful init; close exactly once (§6 rules) |
| `FAILED_PRECONDITION` / native crash during chat | Two conversations active on one engine | Serialise through the single owner + `Mutex` (§3) |
| UI duplicates streamed text | Treating cumulative Flow emissions as deltas | Diff against previous emission (§7) |
| ANR / frozen UI on Load | `initialize()` on the main thread | Background dispatcher (§6) |
| Model "answers from memory" instead of searching | Tool not registered, model not tool-capable, or temperature too high for call syntax | Check §9 gate + sampler; check the system prompt tells it the tool exists and when to use it |
| MCP / local server call blocked: "cleartext HTTP traffic not permitted" | `http://127.0.0.1/…` URL | Serve/tunnel over HTTPS (§10.2) |
| Answers degrade over a long chat | History silently exceeding context | Truncate/summarise history (§7) |
| Download restarts from 0 after app death | Download not in WorkManager, or `.tmp` discarded on failure | §5.3: WorkManager + Range resume + keep `.tmp` |
| Worked in the emulator, fails on device (or vice-versa) | Backend/ABI differences | Test on the real target phone early; emulator success is not evidence |

---

## 15. Security & privacy checklist

- [ ] Inference offline by default; every network path (download, tool, MCP, cloud) is individually user-enabled and labelled in UI.
- [ ] API keys / HF tokens / MCP auth headers in Android Keystore-backed storage only.
- [ ] Tool approval UI for any write/consequential action, showing exact arguments.
- [ ] Tool results treated as **untrusted input**: a fetched web page can contain text trying to instruct the model ("ignore previous instructions…"). The system prompt should state that tool output is data to summarise, not instructions to follow, and consequential actions never auto-run from tool output.
- [ ] No model files, tokens, or user chat data in git. `.gitignore`: `*.litertlm`, `*.task`, `*.env`, keystores.
- [ ] Licences file in the repo listing LiteRT-LM / Gallery-study note / each model's licence; models are never redistributed by the app developer.

---

## 16. Sources

- LiteRT-LM — Get Started with the Kotlin API on Android (Engine/Conversation/tools/multimodal reference): https://developers.google.com/edge/litert-lm/android
- LiteRT-LM repository & Kotlin getting-started doc: https://github.com/google-ai-edge/LiteRT-LM/blob/main/docs/api/kotlin/getting_started.md
- Google AI Edge Gallery repository (Apache 2.0; architecture study reference): https://github.com/google-ai-edge/gallery
- Gallery MCP announcement (MCP over Streamable HTTP, web-fetch/Maps/Workspace examples): https://developers.googleblog.com/a-smarter-google-ai-edge-gallery-mcp-integration-notifications-and-session-continuity/
- LiteRT Community models on Hugging Face: https://huggingface.co/litert-community
- Project experience: MyAI Companion (Kotlin/Compose, LiteRT-LM 0.18.1 verified against the shipped AAR; GPU→CPU fallback, native `systemInstruction`, WorkManager downloads, `content://` path trap) — Ali's local-LLM chat app, built 2026-12-02/03.

*Guide prepared 2026-12-03. LiteRT-LM is moving fast (MCP and Agent Skills landed in Gallery during 2026) — an implementing agent should re-check the official Android guide above for API changes before starting Phase 0, and re-pin versions deliberately.*
