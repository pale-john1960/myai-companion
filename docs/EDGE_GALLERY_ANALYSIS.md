# Google AI Edge Gallery — Analysis (2026-12-03)

Studied from a shallow clone of https://github.com/google-ai-edge/gallery
(Android app under `Android/src`). **No Gallery source code, layouts, strings,
icons, or assets were copied into this project** — this document is our own
summary, written for architectural reference only. See `docs/LICENSES.md`.

## License (verified)
- Gallery's `LICENSE` file is the **Apache License, Version 2.0** (badge in its
  README agrees). Our project policy is stricter than Apache 2.0 requires:
  all code here is original; we only consume the public LiteRT-LM library as a
  normal Maven dependency, which is its intended use.

## What Gallery is
An experimental showcase app for running open LLMs fully on-device:
model discovery/download from Hugging Face, chat, "Ask Image", audio
transcription, prompt lab, agent skills/tools, benchmarking. Android 12+
(minSdk 31 in its current build), Kotlin + Jetpack Compose + Hilt.

## Architecture (patterns we note, in our own words)
- Single `:app` module, package `com.google.ai.edge.gallery`, layered roughly as:
  `ui/<task>/` screens + ViewModels per task (llmchat, llmsingleturn, …),
  `data/` repositories (DataStore-backed settings, a download repository,
  a model allowlist parsed from JSON), `worker/` WorkManager download workers,
  `di/` Hilt modules.
- Models are described by an allowlist JSON (`model_allowlist.json`): name,
  Hugging Face repo id (`modelId`), file name (`modelFile`), size, estimated
  peak memory, default sampler config (topK/topP/temperature/maxTokens),
  supported accelerators, task types, and capability flags (e.g. image support).
- Downloads run through WorkManager with resumable temp files, free-space
  checks, and Hugging Face OAuth (AppAuth) for gated models. Downloaded files
  live in app-private storage. Supported model file extensions (verified in
  its `ModelUtils`): **`.litertlm` and `.task`**.

## LiteRT-LM inference API surface (verified names)
Maven artifact (from Gallery's version catalog):
`com.google.ai.edge.litertlm:litertlm-android:0.18.1`

Key types in package `com.google.ai.edge.litertlm`:
- `Engine` — created from `EngineConfig`, then `engine.initialize()`, `engine.close()`.
- `EngineConfig(modelPath, backend, visionBackend, audioBackend, maxNumTokens, cacheDir)`
  - `backend: Backend` — `Backend.CPU()`, `Backend.GPU()`, `Backend.NPU(nativeLibraryDir)`.
  - Vision backend must be GPU for Gemma 3n-class models; audio backend CPU (per Gallery comments).
- `engine.createConversation(ConversationConfig)` → `Conversation`.
- `ConversationConfig(samplerConfig, systemInstruction, tools, initialMessages)`
  - **`systemInstruction: Contents?` — native system prompt IS supported.**
    This is the crucial difference from the old MediaPipe/`.task` LLM Inference
    API, which had no native system-prompt slot (prompts had to be smuggled
    into the first user turn). LiteRT-LM takes it as a first-class config field.
  - `SamplerConfig(topK, topP: Double, temperature: Double)` (null on NPU/TPU backends).
  - `tools: List<ToolProvider>` — function/tool calling is built in
    (`Tool`, `ToolSet`, `ToolManager`, `@Tool`/`@ToolParam`-style declarations).
- `Conversation.sendMessage(String)` → `Message` (blocking, single result).
- `Conversation.sendMessageAsync(Contents, MessageCallback)` — streaming:
  `MessageCallback.onMessage(Message)` per chunk (text via `message.toString()`,
  optional "thought" channel via `message.channels`), `onDone()`, `onError(Throwable)`.
  Cancellation surfaces as `CancellationException` after `cancelProcess()`.
- Content model: `Content`, `Contents.of(...)`, `Content.Text(...)`, `Message`, `Role`.
  Multimodal input (image/audio content parts) rides in `Contents`.
- `ModelInfo.from(path)` → `ModelInfo.Llm` can probe a file (e.g.
  `hasSpeculativeDecodingSupport()`); useful for a "Test Model" check.
- `ExperimentalApi` / `ExperimentalFlags` gate benchmark, speculative-decoding
  and constrained-decoding flags — avoid depending on these in v0.1.

## Permissions Gallery declares (for reference)
INTERNET, RECORD_AUDIO, CAMERA, READ_MEDIA_IMAGES/VIDEO, POST_NOTIFICATIONS,
FOREGROUND_SERVICE(_DATA_SYNC), WAKE_LOCK, ACCESS_NETWORK_STATE, plus
Firebase/GCM-related ones we do **not** need. Our app starts minimal:
INTERNET only (needed later for API providers / model downloads), adding
RECORD_AUDIO etc. only when the matching feature lands.

## Model formats & flow
- Current format: **`.litertlm`** (LiteRT-LM bundle). Legacy: `.task` (MediaPipe bundle).
- Flow: pick from allowlist or import a local file/URL → download via
  WorkManager (HF token if gated) → store on device → build `EngineConfig`
  with the file path → `Engine.initialize()` → `createConversation` per chat
  (conversation reset = close old `Conversation`, create a new one on the
  same `Engine`; the KV cache starts empty).

## What we reuse vs. write ourselves
- Reuse (as a library, intended use): LiteRT-LM via Maven — planned, gated
  behind our own `InferenceEngine` interface; see `docs/ARCHITECTURE.md`.
- Patterns we adopt in original code: engine-per-model / conversation-per-chat
  lifecycle, allowlist-style model metadata, capability flags driving UI,
  WorkManager-style resumable downloads (future), sampler config per model.
- Not reused: any Gallery source file, UI, string, icon, or asset. Our UI is
  an original implementation of the user's own reference mockup.
