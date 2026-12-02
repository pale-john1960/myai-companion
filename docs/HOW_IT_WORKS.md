# How MyAI Companion Works (plain language)

## What it is
MyAI Companion lets you chat with AI characters — **personas** — that you
create and shape yourself. A persona has a name, a personality (pick traits
like *Kind* or *Curious*, or invent your own), a tone of voice, a short
description, and private instructions (a "system prompt") that steer how it
behaves. Each persona is connected to an **AI model** — the actual brain —
and you can connect many personas to the same model, or move a persona to a
different model whenever you like.

## Where the AI runs
- **On your phone (local models).** Pick a model file you already have
  (a `.litertlm` file) and the app runs it entirely on your device using
  Google's LiteRT-LM runtime — the same technology family behind the
  Google AI Edge Gallery. Chats never leave your phone, and it works
  offline. Model files are **yours**: the app doesn't bundle or download
  any model by itself in this version, and every model has its own license
  from its creator, which you accept where you download it.
- **Demo brain (built in).** Until you add a real model, a built-in
  demonstration engine answers instead, so you can explore every screen.
  Its replies are pre-written and clearly not a real AI.
- **Cloud APIs (coming later).** The app is designed so OpenAI-compatible,
  Anthropic, and Gemini APIs can be plugged in later, per persona.

## Things you can do
- **Chat** in any language — including right-to-left scripts such as
  Persian, Arabic, and Hebrew; each message automatically displays in the
  correct direction.
- **Pick a scenario**: General Chat, Companion, **AI Storyteller** (it
  tells you an ongoing story), or **AI Game Maker** (it describes a scene
  and gives you choices — tap one, or type your own action).
- **Teach it about you**: the Memory screen stores small facts you choose
  to save; personas can use them to feel more personal. You can view,
  delete, reset, or export memories at any time, and turn memory off.
- **Make it yours**: six colour themes, notification and privacy controls,
  and a global system prompt that applies to every persona, on top of each
  persona's own prompt.
- **Only see what your model can do**: if a model can't take photos, hear
  voice, or make images, those buttons simply don't appear.

## Privacy
Local chats, personas, and memories are stored only in the app's private
storage on your device. Privacy Mode in Settings is the first step toward
extra protections (e.g. hiding chat previews). Nothing is sent anywhere by
the demo engine.
