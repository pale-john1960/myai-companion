# Project Status — what's done, what isn't

Single source of truth for progress, requested by the owner (2026-12-03)
after finding that v0.1 shipped UI with stub engines. Legend:
✅ done · 🟡 partial · ❌ not done. Every ✅ was true of the code at the
commit that last updated this file — if in doubt, trust the code, then
fix this file.

_Last updated: 2026-12-03 (real engines + complete model UI)._

## Core promise: load a model and actually talk to it
- ✅ LiteRT-LM dependency wired (`litertlm-android:0.18.1`, API verified
  against the shipped AAR, not documentation alone)
- ✅ On-device engine: validates and loads a real `.litertlm` file,
  GPU→CPU fallback, engine cached between turns, unload frees it
- ✅ Chat talks to the loaded model, streaming, with full history
- ✅ System prompt reaches the model natively (`systemInstruction`) —
  the original reason this app exists (MediaPipe `.task` couldn't)
- ✅ Cloud chat for real: OpenAI-compatible streaming engine
  (OpenAI/OpenRouter/LM Studio/Ollama-style endpoints)
- 🟡 Anthropic + Gemini: config can be saved; chats return an explicit
  "adapter not implemented yet" error — adapters not written
- ❌ Model download from inside the app (Hugging Face / WorkManager)
- ❌ Vision input messages (image attach → model) — engine can enable a
  vision backend from the capability flag, but no UI sends images yet
- ❌ Voice input/output, file upload sending, web access, tool calling —
  capability flags exist and gate the composer UI; the actions behind
  the buttons are not implemented (buttons say so in-app)
- ❌ Benchmarks (tokens/sec), persistent conversation/KV-cache reuse

## Model management UI (owner request, 2026-12-03)
- ✅ Add model: local (path + SAF picker, context size, backend) and
  API (base URL, model name, API key)
- ✅ Edit model: same screen, prefilled, from Model Manager → Edit
- ✅ Full configuration: context size, backend Auto/GPU/CPU, sampler
  (temperature / top-K / top-P — actually used by both engines),
  capability switches (vision, image-gen, speech in/out, files, web,
  tools — actually drive composer buttons and engine backends)
- ✅ Test Model: real file validation (exists, extension, size) for
  local; configuration completeness check for API
- ✅ Load / Unload buttons + engine status line + per-model "Loaded"
  badge in Model Manager; load also happens automatically on first chat
- ✅ Delete with an in-use guard (personas linked to the model block it)
- ✅ Clear error when a SAF `content://` URI is used where the native
  engine needs an absolute file path
- 🟡 API keys stored in the local Room record — Keystore-backed storage
  is the planned hardening (Phase 3 note in PLAN.md)

## Personas, prompts, scenarios
- ✅ Personas linked to a chosen model; many personas can share one
  model; a persona can be re-pointed to another model
- ✅ Personality tweaker in BOTH persona creation and AI Profile
  (one shared component), including avatar picker (15 bundled portraits)
- ✅ Global system prompt (Settings) + per-persona system prompt,
  composed with scenario prompt and persona memories at send time
- ✅ Default scenarios: General, Companion, AI Storyteller (with story
  image rendering), AI Game Maker (scene + tappable choice chips +
  free text; choices parsed from real model output too)
- ✅ Multiple chats per persona, chat list, rename/delete chats

## Chat experience
- ✅ Streaming replies, stop generation, message copy
- ✅ Unicode with per-message RTL/LTR auto-detection + per-chat override
- ✅ Capability-driven composer (buttons appear only when the linked
  model supports them)
- ✅ Chat header shows the REAL engine in use (On-device / API / Demo)
- ❌ Chat search, message editing/regeneration, export chat

## Themes & artwork
- ✅ 8 themes (more than light/dark), original bundled artwork,
  15 persona portraits — all project-generated, zero third-party assets

## Platform, architecture, quality
- ✅ Room + DataStore persistence; domain layer is pure Kotlin
  (KMP-ready for the future web version)
- ✅ Structured errors (`AppError`/`AppResult`) surfaced to the user;
  real failures are never silently replaced by demo replies
- ✅ Unit tests for core logic (direction, prompt composition, demo
  engine, file validation, game-choice parser)
- 🟡 First full Gradle build + on-device run: owner's machine (he
  builds and tests himself and reports issues); Room generation with
  the newest columns is the known watch item
- ❌ Import/export of data (format documented in PLAN; export-memories
  copies to clipboard only)
- ❌ API keys in Keystore (see above), TTS/STT, web version

## Process commitments
- ✅ Copyright: original code/artwork only, permissive-license
  dependencies, models never bundled (see docs/LICENSES.md)
- ✅ DEVLOG maintained as the resume log for future sessions
- ✅ Small, descriptive commits; owner reviews all code
