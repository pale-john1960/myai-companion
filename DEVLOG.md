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

### Space / token discipline
- Edge Gallery was shallow-cloned to `/tmp` (36 MB), analysed, and is NOT
  part of this repo; delete it after the session if space is needed.
- No model files were downloaded. Build outputs are gitignored.
