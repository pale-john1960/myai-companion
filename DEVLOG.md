# DEVLOG — MyAI Companion

**If you are returning to this project after a break, read this file first**,
then `docs/PLAN.md` and `docs/ARCHITECTURE.md`. Newest entries at the bottom
of each section. Log every decision, every improvement beyond the spec
(with rationale), and every limitation — future agents depend on this.

## Resume instructions
1. Read this file + `docs/PLAN.md` + `docs/LICENSES.md` (license rules are hard requirements).
2. Build: `./gradlew :app:assembleDebug` (JDK 17, Android SDK platform 35).
   In the Muse VM: `JAVA_HOME=~/jdk-17`, `ANDROID_HOME=~/Android/Sdk`,
   Gradle 8.11.1 wrapper, run with `--no-daemon` (daemon/client handshake
   was unreliable in this VM historically).
3. Default engine is `FakeEngine` — the app is fully demoable with no model file.
4. Next planned work = Phase 1 in `docs/PLAN.md` (real LiteRT-LM engine).

## 2026-12-03 — Project start, analysis, docs, v0.1 build

### Decisions
- **Kotlin + Jetpack Compose + Material3**, single `:app` module, packages
  enforce clean layers. Hand-rolled `AppContainer` instead of Hilt:
  fewer dependencies, faster cold builds, graph is small. Revisit if it grows.
- **minSdk 26**: LiteRT-LM-class runtimes effectively need a modern device;
  26 (Android 8.0) keeps reach wide without legacy drag. compileSdk/targetSdk 35
  (SDK available in the build VM).
- **Room + DataStore** for persistence (chats/personas/memories in Room;
  settings in DataStore preferences).
- **FakeEngine is the default engine**, not a throwaway: it implements the
  real `InferenceEngine` contract (streaming `Flow`, scenario awareness,
  choice chips), so the LiteRT-LM and API engines slot in without UI changes.
- **LiteRT-LM Maven dependency NOT added in v0.1.** Rationale: it pulls large
  native libraries, and its API is still `ExperimentalApi`-adjacent; the
  integration points and exact call sequence are documented in
  `engine/LiteRtLmEngine.kt` + `docs/EDGE_GALLERY_ANALYSIS.md`. Phase 1 adds
  it behind the interface. (If it resolves cleanly later, this changes.)
- Seed personas use generic fictional names from the owner's mockup
  (Luna, Aiko, Tech Helper, Dreamer, Nature Guide) with **original** sample
  text written for this project; seed memories are generic invented examples.

### Edge Gallery findings (summary — full detail in docs/EDGE_GALLERY_ANALYSIS.md)
- License verified from its LICENSE file: **Apache 2.0**. Policy here is
  stricter: study only, zero code/assets copied.
- LiteRT-LM artifact: `com.google.ai.edge.litertlm:litertlm-android:0.18.1`.
- API: `Engine(EngineConfig(modelPath, backend, visionBackend, audioBackend,
  maxNumTokens, cacheDir))` → `initialize()` → `createConversation(
  ConversationConfig(samplerConfig, systemInstruction, tools, initialMessages))`
  → `sendMessageAsync(Contents, MessageCallback)` for streaming.
- **Native system prompt confirmed**: `ConversationConfig.systemInstruction`
  — the key upgrade over the old MediaPipe `.task` API.
- Model files: `.litertlm` (current) and `.task` (legacy); downloads via
  WorkManager from Hugging Face with OAuth for gated models.

### Copyright compliance (hard requirement)
- All code/UI/text in this repo is original. Reference image used as a
  layout template only — no artwork, avatars, logo, or story text extracted
  or reproduced; placeholders are Compose gradients + initial avatars.
- v0.1 ships **zero external assets and zero bundled fonts** (system fonts).
- Dependencies are permissive-only (Apache 2.0 / MIT / BSD); no GPL/AGPL.
- Models are never bundled/downloaded into the repo; users supply their own
  under their own model licenses. Provider names used nominatively, no logos.
- Full record + rules for future additions: `docs/LICENSES.md`.

### Improvements beyond the original spec (each with rationale)
- **Per-message RTL/LTR auto-detection + per-chat override field** — spec
  asked for RTL/LTR support; auto-detection makes mixed-language chats
  (e.g. English + Persian in one thread) readable without user effort.
- **Capability-driven composer** — spec said integrate features "if the
  model supports them"; making capabilities data (`ModelCapabilities`)
  means Fake/LiteRT/API engines all drive the same UI logic, and
  unsupported actions produce friendly notices instead of dead buttons.
- **Global + persona system-prompt composition** (`PromptComposer`) —
  spec mentioned both global and individual prompts; composing them in a
  documented order (global first) makes behaviour predictable and testable.
- **Model-in-use delete guard** in the repository — prevents orphaned
  personas, a crash/UX trap the spec didn't mention.
- **Game Maker choices as a structured chunk type**, not parsed text —
  chips stay reliable even when a future real model is verbose; a text
  parsing convention can be layered on later.
- **Six full themes from day one** (spec: "various, not just light/dark") —
  themes are cheap `ColorScheme` + gradient specs, so breadth costs little.

### Known limitations (v0.1)
- No real on-device inference yet (FakeEngine only) — Phase 1.
- API provider records can be created but have no engine yet — Phase 3.
- Import/Export is a stub (memories export to clipboard); full JSON
  file export/import is Phase 2.
- Avatar/background "pickers" choose colours/gradients, not image files —
  deliberate (zero-asset policy); SAF image picking is a Phase 2 option.
- Room uses destructive migration (acceptable pre-1.0 only).
- No emulator in the build VM: verification = successful `assembleDebug`
  + unit tests + code-level smoke review. First on-device run should
  follow the smoke checklist in `docs/PLAN.md` testing section spirit:
  welcome → chats → open each scenario → persona create/edit → add/test
  model (valid + invalid path) → memory add/delete → theme switch → RTL
  message (paste a Persian sentence) renders right-aligned.

### Build verification (2026-12-03) — READ THIS, GRADLE IS BLOCKED IN THE VM
- **`./gradlew assembleDebug` could NOT be run in the Muse VM.** Root cause
  found and proven: the sandbox permission **Direct network protocols →
  other_tcp = Deny** intercepts raw TCP from Java processes (a test Java
  socket client literally received the text "muse: Other TCP connections
  is turned off for this assistant…" inside the socket). The Gradle client
  talks to its daemon over loopback TCP, so every Gradle invocation fails
  with "Could not receive a message from the daemon" — daemon starts fine,
  client can never connect. **Fix: the user opens Muse Settings →
  Permissions → Direct network protocols and switches other_tcp from Deny
  to Ask, then any agent can run the normal Gradle build.** Do not waste
  time re-diagnosing the daemon; this is the whole story.
- Because of that, verification was done manually with the standalone
  Kotlin 2.0.21 compiler + the official Compose compiler plugin, against
  android.jar (API 35) and the real Maven/Google-Maven artifacts of every
  dependency in `gradle/libs.versions.toml`:
  - **Full app source (all 15 Kotlin files): compiles with 0 errors.**
  - **Unit tests: 9/9 pass** (direction detection incl. Persian/Hebrew,
    prompt composition order, FakeEngine story/game behaviour incl.
    choices, model-file validation).
  - This process caught and fixed 3 real bugs before any Gradle build:
    `appTry` now takes a `suspend` block; clickable `Card` argument order
    in CompanionsScreen; `FlowRow` opt-ins + a smart-cast fix in Chat.
  - NOT verified: Room's kapt generation + APK packaging. Standalone kapt
    hit a known stub bug (`BottomType cannot be cast to ArrayType`) even
    with `correctErrorTypes=true`; Gradle's kapt integration is the
    supported path and is expected to work once other_tcp is allowed.
    First Gradle run checklist: `assembleDebug`, then
    `testDebugUnitTest`, then install the APK and smoke-test per PLAN.md.
- The Gradle wrapper files (`gradlew`, `gradle-wrapper.jar`) were fetched
  from the official Gradle v8.11.1 source repo (Apache 2.0) because the
  `gradle wrapper` task itself needs the daemon.

### Space / token discipline
- Edge Gallery was shallow-cloned to `/tmp` (36 MB), analysed, and is NOT
  part of this repo; delete it after the session if space is needed.
- No model files were downloaded. Build outputs are gitignored.

- Commit identity fix (2026-12-03): the first four commits used `muse@users.noreply.github.com`, which GitHub resolves to an unrelated existing account named "muse". History was rewritten to the project-local identity `Muse Agent <muse-agent@pale-john1960.local>` — a non-routable local address that GitHub cannot attribute to any account — and force-pushed. Future commits must use this identity; never use a `@users.noreply.github.com` address unless it belongs to the repository owner account.

## 2026-12-03 — Artwork integration (v0.1 code-complete)
- Owner approved generating the artwork after all (earlier zero-asset
  placeholder policy superseded for artwork only; all pieces are original
  and generated for this project — see `assets-source/ASSETS.md` and
  `docs/LICENSES.md` update below).
- Bundled into `app/src/main/assets/artwork/` (~6.5 MB WebP): 5 theme
  backgrounds, neon-cat logo, Luna portrait, Storyteller forest scene,
  and 15 persona avatar crops under `artwork/avatars/`.
- New `ui/components/Artwork.kt`: dependency-free asset bitmap loader
  (IO decode, per-path remember) + `PersonaAvatar` (portrait with
  initial-avatar fallback).
- Themes: `ThemeSpec.backgroundAsset` added; **improvement beyond the
  original plan** — two extra themes, `Persian Night` and
  `Persian Garden`, for 8 themes total, matching the new Persian artwork.
- Personas: `Persona.avatarAsset` + Room column (schema v1, fresh installs
  only — no released installs exist yet); avatar picker (15 portraits +
  "initial" option) added to the shared personality tweaker, so it appears
  in both creation and AI Profile; seed data expanded from 5 to **15
  companions**, one per portrait, each with traits/tone/scenario and,
  where fitting, its own system prompt.
- Welcome screen now shows the theme artwork + logo; chat screen shows
  faint theme artwork behind messages; Storyteller image messages render
  the forest artwork instead of a gradient block.
- Build/test handoff: the owner will clone, build and test on his own
  machine and report issues. First-build checklist from the earlier
  entry still applies (Room/kapt generation is the main unverified area;
  watch for it in the first Gradle run).

## 2026-12-03 — Real inference engines (owner feedback: "no logic to load a model")
- Owner review was correct: v0.1's `LiteRtLmEngine`/`ApiEngine` were stubs
  returning "not ready", and `AppViewModel` hardcoded `FakeEngine`, so the
  app could never actually load or talk to a model. Fixed properly:
- API verification before coding: read the official LiteRT-LM Android docs
  AND downloaded the real `litertlm-android-0.18.1` AAR from Google Maven
  and inspected its class signatures with `javap` (Engine/EngineConfig/
  Conversation/ConversationConfig/SamplerConfig/Contents/Message/Backend)
  — the code below matches the shipped 0.18.1 API exactly, not blog posts.
- `LiteRtLmEngine` is now real: file validation (incl. a clear error for
  SAF `content://` URIs, which the native engine cannot open), Engine
  creation with GPU→CPU one-time fallback, vision/audio backends from the
  model's capability flags, `cacheDir` for faster reloads, native
  `systemInstruction`, history as `initialMessages`, streaming via the
  Flow form of `sendMessageAsync` (cumulative Message text extraction
  from `Content.Text` parts). Engine is cached per model file; switching
  models closes the old one. Conversations are per-request (isolation
  over KV-cache speed — revisit if replies feel slow).
- `EngineRouter` replaces the hardcoded demo engine in the ViewModel:
  local model → LiteRT-LM, OpenAI-compatible/Other API → new real
  `OpenAiApiEngine` (streaming SSE chat completions, HttpURLConnection +
  org.json, no new dependencies), Anthropic/Gemini → explicit
  pending-adapter error. Real-model failures surface as errors — the demo
  engine no longer silently impersonates a real model.
- `AiModel.apiKey` added (Room column; local-only storage noted as a
  hardening TODO — move to Keystore-backed storage) + API-key field in
  Add Model. Model Manager gained a real **Load** button and an engine
  status line; the chat header now shows the actual engine label
  ("On-device · <model>", "API · <model>", "Demo engine").
- Game Maker with real models: `GameChoiceParser` lifts a trailing
  choices list from model text into structured choice chips (unit tests
  added). Manifest gained the GPU backend's `uses-native-library`
  entries per the LiteRT-LM docs.
- NOT verified here (owner builds/tests himself): first Gradle build with
  the new AAR (native .so packaging, Room generation for the two new
  columns) and on-device inference with a real .litertlm file.

## 2026-12-03 — Complete model UI + STATUS.md (owner request)
- Owner asked for: (1) the complete UI to handle a model with its
  configuration and load it, (2) ability to talk + set system prompt,
  (3) a full checklist of everything planned, marked done/not done.
- Model config completed: AiModel gained temperature/topK/topP (Room
  columns; LiteRtLmEngine's SamplerConfig and the API engine's request
  body now use them instead of hardcoded values). Add Model became
  Add/Edit Model (route model/{modelId}, prefilled, state keyed on the
  loaded record so Room's first emission doesn't blank the form):
  source, path/picker with a content:// warning, context, backend
  Auto/GPU/CPU, sampler fields, capability switches (vision/image-gen/
  speech in/out/files/web/tools — they drive composer gating and the
  LiteRT vision/audio backends), API url/name/key. Test Model now also
  validates API configurations.
- Model Manager: Edit action per model, per-model Loaded badge,
  Unload action, config summary line (context/backend/sampler).
  ViewModel gained unloadModels()/loadedModelName().
- System prompts were already functional (global in Settings,
  per-persona in the shared tweaker, composed into the native
  systemInstruction) — now also listed explicitly in STATUS.
- docs/STATUS.md created: the full requested/planned checklist with
  ✅/🟡/❌ per item, including honest partials (Anthropic/Gemini
  adapters, voice/files/web actions behind capability buttons, model
  download, Keystore keys, owner's first build still pending).
