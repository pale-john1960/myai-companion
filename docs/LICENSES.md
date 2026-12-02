# Copyright & Licenses

This project is written with a strict original-code policy. This file is the
running record of every third-party component, library, and asset, and the
rules that keep the project legally clean. **Update this file in the same
commit that adds any dependency or asset.**

## Our code
- All application code, UI, text, and placeholder graphics in this repository
  are **original work written for this project**.
- No source files, layouts, strings, icons, or assets were copied from any
  other app — including Google AI Edge Gallery (see below).

## Google AI Edge Gallery — architectural reference only
- Repository: https://github.com/google-ai-edge/gallery
- License: **Apache License, Version 2.0** — verified directly from the
  `LICENSE` file in the cloned repository on 2026-12-03.
- Use in this project: **study only**. We read its architecture and its usage
  of the public LiteRT-LM API, then wrote our own implementation and our own
  summary (`docs/EDGE_GALLERY_ANALYSIS.md`). Even though Apache 2.0 would
  permit copying with attribution, our policy forbids it.
- Patterns that are conceptually similar (engine-per-model,
  conversation-per-chat, capability flags, allowlist-style model metadata)
  are generic architectural ideas, re-implemented from scratch; no code
  expression was taken.

## Libraries (all permissive: Apache 2.0 / MIT / BSD only — no GPL/AGPL)
| Component | Artifact | License |
|---|---|---|
| LiteRT-LM (planned, gated) | `com.google.ai.edge.litertlm:litertlm-android` (Gallery catalog pins 0.18.1) | Apache 2.0 |
| LiteRT / MediaPipe runtimes | transitive via LiteRT-LM only | Apache 2.0 |
| Jetpack Compose + BOM | `androidx.compose:compose-bom` | Apache 2.0 |
| Material 3 | `androidx.compose.material3:material3` | Apache 2.0 |
| Activity Compose | `androidx.activity:activity-compose` | Apache 2.0 |
| Lifecycle / ViewModel | `androidx.lifecycle:lifecycle-*` | Apache 2.0 |
| Navigation Compose | `androidx.navigation:navigation-compose` | Apache 2.0 |
| Room | `androidx.room:room-*` | Apache 2.0 |
| DataStore | `androidx.datastore:datastore-preferences` | Apache 2.0 |
| Kotlin + Coroutines | `org.jetbrains.kotlinx:kotlinx-coroutines-*` | Apache 2.0 |
| Coil | **not used in v0.1** (skipped — no remote images needed) | Apache 2.0 if added later |
| Gradle Wrapper | `gradlew`, `gradle/wrapper/gradle-wrapper.jar` from the official Gradle v8.11.1 repository | Apache 2.0 |

Exact resolved versions live in `gradle/libs.versions.toml`; if a version
changes, this table's license column must be re-checked in the same commit.

## Models — never bundled, user-supplied
- **No model weights are bundled with, downloaded into, or committed to this
  repository** (`.gitignore` blocks `*.litertlm`, `*.task`, `*.gguf`, …).
- Users supply their own model files. Each model is governed by **its own
  license/terms** — e.g. the Gemma Terms of Use, the Llama Community License,
  Apache 2.0 for many Qwen releases — and the user is responsible for
  accepting those terms where they obtain the model (e.g. Hugging Face).
- Planned UX: the Add Model flow will surface a short "check this model's
  license" note at import time (tracked in `docs/PLAN.md`).

## Reference UI image — design template only
- The reference mockup supplied by the project owner was used **only** as a
  visual layout/design template (screen arrangement, palette mood, flow).
- None of its artwork, background painting, avatar illustrations, logo, or
  story text was extracted, cropped, traced, shipped, or reproduced.
  Sample strings in the app are original lines written for this project.
- The app's shipped artwork (added later in v0.1) is **original work
  generated for this project** — it is not extracted or traced from the
  mockup; it only follows the mockup's general mood (sakura night,
  Persian tilework, neon cat motif).
- Persona names in seed data are generic single first names used minimally
  as fictional sample data; sample memories are generic invented examples,
  not any real person's data.

## External assets & fonts
- v0.1 ships **zero third-party assets** and **zero downloaded fonts**
  (system fonts only). All bundled artwork is original and generated for
  this project (see the table below and `assets-source/ASSETS.md`).
- Rule for the future: a third-party asset may only be added if its license
  is clearly permissive (CC0 / Public Domain / MIT / Apache 2.0; fonts: OFL
  or Apache), its license file is included in the repo, and a row is added
  below.

| Asset | Source | License | Notes |
|---|---|---|---|
| Theme backgrounds, logo, Luna portrait, forest scene, 15 persona avatars (`assets-source/`, bundled copies in `app/src/main/assets/artwork/`) | Generated for this project | Project-owned original artwork | No third-party material; prompts were written for this project |

## Trademarks
- Names such as Gemma, Llama, Claude, Gemini, and OpenAI are trademarks of
  their respective owners. They appear in this app **nominatively only** —
  to identify the provider or model family a user chooses to configure.
- No provider logos are shipped; provider lists use text and original
  initial-letter placeholders. Nothing in the app implies endorsement by
  any provider.
