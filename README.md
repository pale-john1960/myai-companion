# MyAI Companion

> Working name — final name not decided yet.

Your AI friend, always with you: a native Android chat app where you create
**personas** — characters with their own personality, tone, and system
prompt — and connect each one to the AI model *you* choose: a local
on-device model (`.litertlm`, via LiteRT-LM) or, in later phases, a cloud
API. Chat · Explore · Create · Be inspired.

## Features (v0.1)
- **Personas, decoupled from models** — many personas can share one model;
  any persona can be re-pointed at another model. Personality tweaker is
  shared between the creation flow and the AI Profile editor.
- **Scenarios** — General Chat, Companion, AI Storyteller, and AI Game
  Maker (scene descriptions with tappable choice chips, or type your own action).
- **Beautiful themes** — Sakura Night (default), Sakura Light, Midnight,
  Forest, Ocean, Sunset. Not just light/dark.
- **Unicode + RTL/LTR chat** — per-message automatic direction detection
  (Persian/Arabic/Hebrew render right-to-left), per-chat override.
- **Capability-driven UI** — attach/mic/image controls appear only when the
  linked model supports them; friendly notices instead of dead ends.
- **AI Memory** — optional, user-controlled saved memories per persona,
  with add/delete/reset/export.
- **Private by design** — local-first; chats and memories stay on-device.
- **Demo engine included** — the whole app is explorable before you add a
  real model; replies are clearly pre-written samples.

## Build
Requires JDK 17 and the Android SDK (platform 35, build-tools 35).

```bash
./gradlew :app:assembleDebug        # debug APK in app/build/outputs/apk/debug/
./gradlew :app:testDebugUnitTest    # unit tests
```

`minSdk 26` (Android 8.0) — LiteRT-LM's practical floor and a good reach
trade-off; `compileSdk/targetSdk 35`.

## Documentation
- [Plan](docs/PLAN.md) — screens, phases, milestones
- [Architecture](docs/ARCHITECTURE.md) — layers, entities, engine interface
- [How it works](docs/HOW_IT_WORKS.md) — plain-language explainer
- [Edge Gallery analysis](docs/EDGE_GALLERY_ANALYSIS.md) — what we learned
  from Google's on-device AI showcase app
- [Edge Gallery technical guide](docs/EDGE_GALLERY_TECHNICAL_GUIDE.md) —
  implementation guide for building a Gallery-like app: LiteRT-LM model
  loading, features, tool calling, and internet access via tools/MCP,
  written to be followed by human or AI-agent implementers
- [Licenses](docs/LICENSES.md) — copyright & license record (read this)
- [DEVLOG](DEVLOG.md) — running development log; **read first if returning
  to this project after a break**

## Copyright & Licenses
All code in this repository is **original work**. Google AI Edge Gallery
(Apache 2.0) was used as an *architectural reference only* — no code,
layouts, strings, icons, or assets were copied; the LiteRT-LM library is
used (in later phases) as a normal Maven dependency, its intended use.
**Model weights are never bundled**: users supply their own model files,
each governed by its own license (e.g. Gemma Terms, Llama Community
License), which users accept where they obtain the model. Provider and
model names (Gemma, Llama, Claude, Gemini, OpenAI…) are used nominatively
only, to identify what the user configures — no logos, no endorsement
implied. Full record: [docs/LICENSES.md](docs/LICENSES.md).
