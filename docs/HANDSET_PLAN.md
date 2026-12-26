# Handset — Design Plan for a New Mod

Working name: **Handset**. Mod ID: `handset`. This is a plan only. No code is written yet.

Handset is a new, standalone mod. It replaces the shut-down PhoneLink host mod and its
extension. It does not depend on PhoneLink, and it does not patch PhoneLink classes.

## Goals

- One self-contained phone mod for Minecraft 26.3 (Fabric, Java 25).
- A physical 3D smartphone in desktop and Visor VR.
- More robust than PhoneLink: clean layers, safe data, guarded optional features, and tests
  that run without a game client.
- No copy of PhoneLink code, textures, or assets. All code and art are new.
- Visor and VisorEssentials stay optional. The mod never loads Visor classes when Visor is
  not installed.

## Non-goals for version 1

- No port to older Minecraft versions.
- No server-side gameplay features.
- No replacement for Visor's system keyboard or VisorEssentials inventory.
- No online account system owned by Handset. It can reuse public relay endpoints only if
  their terms allow it.

## Architecture

Four layers, each in its own package. A layer only calls the layer below it.

| Layer | Package | Role |
| --- | --- | --- |
| Core | `handset.core` | Data model, state machine, phone logic, no Minecraft classes |
| Data | `handset.data` | Config, contacts, messages, scores, atomic saves, migration |
| UI | `handset.ui` | Phone screens drawn with `Gfx`; works on desktop and on the 3D screen |
| Platform | `handset.mc` | Minecraft glue, key binds, networking, desktop host screen |
| VR | `handset.vr` | Optional Visor addon, 3D model, hand attach, ray and finger input |

Key rules:

- `core` and `data` have no Minecraft imports. Tests run them on plain Java.
- `ui` draws to an abstract phone canvas. Desktop and VR use the same screens.
- `vr` is loaded only through a guarded hook when `FabricLoader.isModLoaded("visor")` is true.
- One public entry point per feature. No cross-layer reflection except the Visor hook.
- A failed optional feature logs one warning and turns itself off. It must not stop the mod.

## Features

### Version 1

- Phone open/close, home screen, app grid, status bar, notifications, settings.
- Contacts, messages, call log (local, no real calls).
- Games: rebuild the small set that can be tested the fastest first, then add more.
- Auto Play and Auto Redo for Purrzle and Chess, with an immediate stop.
- Score Privacy: local score list, clear and manage, no upload without consent.
- Physical 3D phone in Visor VR: hold left/right, summon, stow, reposition, ray input,
  direct finger input, on-phone keyboard, scroll, haptics.
- Desktop phone screen and key bindings. VR keys exist only when Visor is present.

### Later

- More games, themes, and case styles.
- Import of scores and settings from PhoneLink data files, if the file formats are public.
- Optional relay or multiplayer messaging, behind an opt-in switch.

## Robustness plan

These points fix the weak spots found in the PhoneLink extension work.

1. **No host patching.** PhoneLink needed mixins into the host and a pinned JAR. Handset owns
   its UI, so there are no mixins into another phone mod.
2. **Safe data.** All files are written to a temp file, synced, then renamed over the old file.
   Invalid config falls back to defaults and keeps a `.bad` copy. Limits on file size and list
   counts prevent memory blowups from bad input.
3. **Clear state machine.** Phone states: Closed, Opening, Open, Typing, Reposition, Closing.
   Every transition is allowed or rejected in one place. Stale open flags cannot activate the
   phone, as with the old `VrBridge` fix.
4. **Fault isolation.** Each addon feature (game, auto play, VR, online score) has its own
   enable flag and try/catch at the boundary. A crash in one game does not close the phone.
5. **Input arbitration.** One focus owner at a time. Phone input is skipped while a Minecraft
   screen is open or a Visor overlay has cursor focus. VisorEssentials inventory is paused
   only while the phone is held, then restored.
6. **Performance limits.** Geometry baked once and cached. No per-frame allocations in the
   VR loop. Screen texture redraws only when the phone screen changes. Caps on message
   history, contact count, and score list.
7. **Deterministic tests.** Pure-Java tests for core, data, UI layout, and VR math. A fake
   clock and fake save directory. A test task per layer, plus one full `check` task.
8. **Optional Visor, verified twice.** Automated checks confirm the VR classes are not touched
   without Visor. Live tests with Visor removed and with Visor present but VR inactive run
   before release.
9. **Version checks.** Mod declares `depends` on Fabric API and Minecraft only. Visor and
   VisorEssentials are `suggests`. An unknown Visor API version disables only the VR layer.

## VR design notes

Carry over the parts that already work in the current extension:

- Visor addon registered through the official API; no mixins into Visor internals.
- Render after translucents in `RenderPhase.VR_WORLD`, update only on the world updater pass.
- Hand pose taken from the rendered body hand pose, with grip offset, rotation, and scale.
- Touch mapped from ray and finger to phone pixel space; keyboard drawn on the phone display.
- Phone never drops. Summon always works. On session end, clear all transient state.

New in Handset:

- Split the VR runtime into pose, input, render, and settings classes that can be tested
  without Visor loaded. Visor classes sit behind one adapter.
- Store grip presets per controller profile instead of one set of guessed defaults.

## Milestones

| Step | Output | Check |
| --- | --- | --- |
| 1. Skeleton | Gradle project, mod entry, config, data save/load | Build and data tests |
| 2. Core + UI | State machine, phone screens, desktop host screen | Core and UI tests, live desktop run |
| 3. Games + tools | Games, Auto Play, Auto Redo, Score Privacy | Per-feature tests, old regression cases ported |
| 4. VR | Visor addon, model, attach, input, keyboard | Build, VR tests, live run with Visor installed |
| 5. Polish | Settings screen, docs, configs A–D, performance pass | Full check and live runs |

Each step ends with a working build. No step depends on a feature that is not finished.

## Test configurations

- **A — Desktop, no Visor**: desktop phone and all features work; zero Visor classes load.
- **B — Visor**: VR hold, input, keyboard, games; checked on a real headset when one is
  available. Until then, report it as unverified.
- **C — Visor + VisorEssentials**: inventory pause and focus arbitration.
- **D — Visor installed, VR inactive**: addon loads, phone stays closed, desktop unchanged.

## Open items

- Confirm the name `Handset` and ID `handset` are free. If taken, pick a new name before
  the first release.
- Decide whether to read PhoneLink score files for import. This needs the public file format.
- Decide if online scores stay. If yes, use a documented public endpoint with user consent.
- A real OpenXR headset is still needed for real VR checks.
