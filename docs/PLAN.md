# MyAI Companion — Plan

Working name only (final name undecided). Native Android app: chat with
on-device LLMs (LiteRT-LM) and, later, cloud AI APIs, through rich,
customisable **personas**. UI follows the owner's reference mockup
(8 screens) — re-implemented originally; see `docs/LICENSES.md`.

## Core concepts
- **AiModel** — a runnable model: local file (`.litertlm`) or an API provider
  config. Has capability flags (below), context size, GPU-layer/backend choice.
- **Persona** — a character: name, avatar (bundled portrait, with colour + initial fallback),
  personality chips, tone, description, **its own system prompt**, scenario,
  and a **link to exactly one AiModel**.
  - Many personas can share one model (e.g. five personas on one Gemma model).
  - A persona can be re-pointed at a different model at any time.
  - Effective system prompt = global system prompt (Settings) + persona
    system prompt, concatenated in that order; either may be empty.
- **Personality tweaker** — one reusable editor component used in **both**
  places the owner asked for: (a) the persona-creation flow, and (b) the
  AI Profile screen for an existing persona. Same fields, same validation.

## Reference screens → implementation map
| # | Mockup screen | Route | v0.1 status |
|---|---|---|---|
| 1 | Welcome / onboarding | `welcome` | ✅ theme artwork hero + bundled neon-cat logo, Get Started / Settings |
| 2 | Chat (persona header, bubbles, inline image, composer) | `chat/{chatId}` | ✅ bubbles, streaming fake replies, choice chips, RTL/LTR, capability-gated composer |
| 3 | AI Profile (avatar, name, personality chips, description 0/500, tone, avatar/background pickers) | `persona/{id}` (edit) | ✅ tweaker component; avatar = 15-portrait picker + colour swatches fallback |
| 4 | Add Model (source radios, path, context, GPU layer, Test Model) | `model/add` | ✅ all five sources; Test validates file; license note shown |
| 5 | Chats list (All/Favorites/Pinned tabs, search, bottom nav) | `chats` | ✅ tabs + search + bottom nav + centre "new" button |
| 6 | Settings (General, Notifications, Privacy & Data) | `settings` | ✅ theme picker, language, auto-save, toggles, privacy mode, clear data |
| 7 | AI Memory (enable toggle, saved memories, add, reset/export) | `memory` | ✅ CRUD + export-to-clipboard stub |
| 8 | Drawer (New Chat, My Companions, Model Manager, Memory, Settings, Import/Export, About) | drawer on chats/chat | ✅ all entries navigate; About shows version + license note |

Extra screens: Persona creation flow (`persona/new`), Model Manager
(`models`), Explore/Scenarios picker (from bottom nav / new-chat flow).

## Default scenarios
1. **General Chat** — no extra framing; global+persona prompts only.
2. **Companion** — warm, supportive framing; remembers memory items.
3. **AI Storyteller** — opens with the start of an original short tale and
   continues it turn by turn, ending turns with a gentle hook.
4. **AI Game Maker** — narrative adventure: the AI describes a scene, then
   offers **2–4 choice chips**; the user taps a chip *or* types a free-form
   action. Engine responses carry structured choices: the demo engine
   emits them natively; real engines' trailing choice lists are parsed
   into the same structured form (`GameChoiceParser`).

## Themes (beyond light/dark)
`Sakura Night` (default — deep indigo, sakura pink, gold accent, from the
mockup's mood), `Persian Night` (turquoise + gold on deep indigo),
`Persian Garden` (light emerald + turquoise), `Sakura Light`,
`Midnight` (near-black + violet), `Forest` (deep green + moss + cream),
`Ocean` (deep blue + teal), `Sunset` (plum + amber/gold). A theme = a full
Material3 `ColorScheme` + a hero gradient pair + bundled background
artwork (most themes). Theme is chosen in Settings, persisted in
DataStore, applied at the root composable; artwork also tints the
welcome screen (full) and chat screen (faint, behind messages).

## Chat text: Unicode, RTL/LTR
- Full Unicode throughout (Room stores UTF-8 text as-is).
- **Auto direction per message**: if the first strong-directional characters
  are Arabic/Persian/Hebrew-range, the bubble renders RTL (right-aligned,
  `Directionality.Rtl`); otherwise LTR. A per-chat override
  (Auto / Force LTR / Force RTL) lives in chat settings (data field in v0.1,
  menu entry planned).
- Composer is a standard Material3 text field — IME, emoji, and bidi input
  come from the platform.

## Capability-driven UI
`ModelCapabilities(text, visionInput, imageGeneration, speechInput,
speechOutput, fileUpload, webAccess, tools)`:
- Composer shows attach / mic / camera buttons **only** if the linked model
  supports them; generated-image messages render an image placeholder card
  only for image-generation models.
- Asking for an unsupported thing yields a friendly in-chat notice, never a
  crash or a dead button.
- FakeEngine advertises text (+ choices) only; the LiteRT-LM engine maps
  the model's capability flags onto vision/audio backends at load time;
  API engines map provider features.

## Models & providers (architecture ready, UI present)
- Local: file picked with the system picker (SAF) or a typed path; context
  size (1024–32768), GPU layers/backend (Auto/CPU/GPU), **Test Model**
  validates existence + extension (+ `ModelInfo` probe once LiteRT-LM lands).
  Add Model screen shows: *"Models are supplied by you and governed by
  their own licenses — check the model's license before importing."*
- API sources listed exactly as in the mockup — Local Model,
  OpenAI-Compatible API, Anthropic Claude, Google Gemini, Other API —
  stored as model records with base-URL/model-name fields; engines land in
  Phase 3 behind the same `InferenceEngine` interface. Names are used
  nominatively only; no provider logos (see LICENSES.md).

## Memory system
Per-persona (with a global enable toggle): short saved facts the user adds
or approves; injected into the system prompt context when enabled.
v0.1: manual add/delete, list, reset-all, export (JSON to clipboard/share
sheet later). Auto-extraction from chats is a later phase, always opt-in.

## Import / Export
Chats + personas + memories as a single JSON file (share sheet / SAF).
v0.1: export-memories stub + format documented; full implementation Phase 2.

## Error handling strategy
- `AppError` sealed type (ModelNotFound, ModelInvalid, EngineNotReady,
  InferenceFailed, Storage, Network, Unknown) + `AppResult<T>` wrapper.
- Repositories and engines never throw across the UI boundary; ViewModels
  turn errors into snackbar text / in-chat error bubbles with **Retry**.
- Empty model path, missing file, wrong extension, empty message, oversized
  description (>500 chars) are all validated with friendly messages.
- Generation runs on `Dispatchers.IO`/Default; cancellation is cooperative
  (Stop button cancels the flow collection).

## Future web version
Domain layer (entities, use cases, engine interface, scenario logic) is
**pure Kotlin with no Android imports**, so it can move to Kotlin Multiplatform
and be shared with a future browser app for small web LLMs (e.g. WebGPU
runtimes). Android-only code (Room, DataStore, Compose, LiteRT-LM) stays in
`data/`/`engine/`/`ui/` adapters.

## Phases & milestones
- **Phase 0 (this delivery) — v0.1**: docs + plan, full Compose UI for all
  8 mockup screens, Room/DataStore persistence, FakeEngine (scenario-aware,
  streaming, choices), themes, RTL/LTR, capability-gated UI, unit tests,
  debug APK builds. ✅ criteria: `assembleDebug` passes, tests pass.
- **Phase 1 — real local inference**: ✅ DONE (2026-12-03) — LiteRT-LM
  0.18.1 Maven dep wired into a real `LiteRtLmEngine` (load, GPU→CPU
  fallback, native system prompt, history, streaming), behind an
  `EngineRouter`. Still to come in this phase: model download (WorkManager
  + Hugging Face, gated-model auth), benchmark-lite (tokens/sec), vision
  input for capable models.
- **Phase 2 — depth**: full import/export, memory auto-extraction (opt-in),
  TTS/STT via platform engines, image-generation message rendering, chat
  search, pinned/favourite polish.
- **Phase 3 — cloud APIs**: OpenAI-compatible engine ✅ DONE early
  (2026-12-03, streaming chat completions; covers many providers).
  Remaining: Anthropic and Gemini adapters (currently an explicit
  "adapter pending" error, never a fake reply); per-provider capability
  mapping; move API keys from the local Room record to Android
  Keystore-backed storage.
- **Phase 4 — web**: KMP extraction + small-model web client.

## Testing
Unit tests for: direction detection, effective-system-prompt composition,
FakeEngine scenario behaviour (story opening, game choices), model-file
validation, error mapping. UI is verified by compilation + manual smoke
checklist in DEVLOG (no emulator available in the build VM).
