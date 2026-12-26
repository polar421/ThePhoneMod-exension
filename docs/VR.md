# The Phone Mod VR: Handheld Smartphone for Visor

The Phone Mod Extension adds a physical 3D smartphone to Minecraft VR using **Visor** 0.6.1's
official addon API. The phone is attached to a tracked hand, renders in world space, and runs the
existing The Phone Mod phone interface on its physical display. **VisorEssentials** is supported when
installed, but both mods are optional.

## Versions

| Component | Version |
| --- | --- |
| Minecraft | 26.3 (Fabric) |
| Java | 25 |
| Fabric Loader | 0.20.1 built/tested (mod declares >=0.17.0) |
| Fabric API | 0.162.0+26.3 |
| The Phone Mod host | 1.2.2+26.3 |
| Visor API (compileOnly) | `maven.modrinth:visor:0.6.1+mc26.3-fabric:api` |
| Visor runtime | 0.6.1+mc26.3-fabric |
| VisorEssentials | 0.6.1+mc26.3-fabric |

No Visor or VisorEssentials classes are bundled in The Phone Mod Extension JAR.

## Installation

1. Install The Phone Mod (`the-phone-mod-1.2.2+26.3.jar`) and Fabric API for Minecraft 26.3.
2. Put `phonelink-extension-1.0.0.jar` in the instance `mods` folder.
3. Optionally install Visor and/or VisorEssentials.
4. Launch the game. With Visor absent, The Phone Mod works exactly as a desktop mod; with Visor
   installed but VR inactive, desktop behavior is unchanged.

## Visor integration

- `PhoneVrHook` checks `FabricLoader.isModLoaded("visor")` at client init and only then loads
  `PhoneVrBootstrap` reflectively. `PhoneVrBootstrap` calls `VisorAPI.registerAddon(...)`.
- `PhoneVrAddon` implements `VisorAddon` with ID `phonelink_vr`, mod ID `phonelink_autoplay`.
  In `onAddonLoad()` it registers a `VREventListener` and sets up the runtime.
- Events used: `SessionStateChangedVREvent`, `RenderFrameStartedVREvent`, and
  `RenderPipelineStageVREvent` (`RenderPipelineStage.AFTER_TRANSLUCENT`,
  `RenderPhase.VR_WORLD`, `VRRenderPass.worldUpdater()` for per-frame updates).
- Rendering uses `McVertexBuilder`, `McGlState`, `McShaders.Core.POSITION_COLOR`,
  `McShaders.Core.POSITION_TEX_COLOR`, `PrimitiveTopology.QUADS`, and Visor's
  `com.mojang.renderpearl` vertex formats.
- Player data comes from `VisorAPI.client().getVRLocalPlayer().getPoseData(PlayerPoseType.RENDER)`
  (camera pose, body hand pose, hands skeleton, world scale), `getRawHands()`,
  `getInputManager()` profile/action APIs, `getGuiManager()` overlay and cursor managers.
- Settings are exposed through `VisorAddon.createAddonSettingsScreen(backScreen)` and appear in
  Visor Settings under Addons.
- No mixins are made into Visor internals. The Phone Mod mixins only bridge the host mod
  (`Compat.phoneOpen`, `Compat.openPhone`, `HandPhone.enabled`) and paint the VR overlay into
  The Phone Mod's own display texture.

## Physical 3D smartphone

`PhoneSpec` defines hand-sized dimensions in metres: 72.4 mm wide, 148.8 mm tall, 8.4 mm thick
(plus camera/button protrusions), with a 67.2 × 134.4 mm (1:2) display inside 2.6/7.2 mm bezels.
Local space: +X right, +Y up, +Z out of the screen.

`PhoneModel` procedurally bakes optimized geometry once per appearance/case pair:

- Rounded metal frame band with chamfered, shaded side rim.
- Front glass with black bezel and subtle diagonal glass reflections.
- Rear matte glass panel with ring emblem and subtle leaf accent.
- Camera plateau and raised step with three multi-layer lenses (metal ring, black barrel, glass,
  inner lens, glints), flash, and depth sensor.
- Side power button, action button, volume up/down buttons.
- Bottom USB-C port, speaker grilles, and recessed detail.
- Appearance palettes: Titanium Grey, Graphite, Silver, Midnight Blue, Rose Gold.
- Case styles: none, clear (translucent shell), black, navy, leather brown; cases have their
  own button covers and a raised front lip around the bezel.

The live display is rendered into The Phone Mod's existing `PhoneScreenTexture` and mapped onto the
front glass quad; the display is not a HUD, overlay, wrist menu, or camera-facing panel. The mesh
is static and cached; only the transform changes per frame.

## Controller attachment

`PhoneVrRuntime.computePhoneMatrix` builds the phone-to-view matrix from the rendered body hand
pose (the same pose Visor uses to draw the visible hand/controller):

1. Camera rotation (`cameraPose.getRotation().transpose()`).
2. Hand position relative to the camera pose.
3. Hand pose local rotation (`handPose.getRotation().invert().transpose()`), then world scale.
4. Grip offset (X/Y/Z), rotation (X/Y/Z), and phone scale from `PhoneVrConfig`.
5. Summon/stow animation: the phone slides up into the grip, rotates and scales in; stowing
   reverses this while fading the display off.

Default holding hand is **left**; switching to the right mirrors grip offset X and rotation Y/Z.
Because the pose comes from the visible hand, controller or hand models stay aligned. Grip values
are approximate defaults and are adjustable in VR settings or with Reposition mode.

## Style cosmetics (Cases, Charms, Tops, Goals)

The Style app on the physical phone is The Phone Mod's own UI, drawn on the display texture, so all
four tabs (Cases, Charms, Tops, Goals), prices, owned/equipped indicators, purchase confirmation,
colour editor, gradients and scroll/touch input work unchanged in VR. Cosmetics are read from
The Phone Mod's `Cases`, `CaseDesign`, `Cosmetics` and `Config` data through `PhoneLooks.mine()`, so
equip state, ownership, coins, goal unlocks and custom colours are shared with desktop Minecraft
and saved by The Phone Mod.

- **Cases** (`CosmeticCaseMesh` + `PhoneCosmetics`): a procedural shell wraps the physical phone.
  Its colours come from The Phone Mod's `PhoneArt.back(finish, design, px, py, ms)` painter for the
  worn `CaseDesign` and finish, mapped from the desktop 14 x 26 design grid onto the shell pattern
  grid (u 0..6, v 0..12); side borders use the design trim/main colour. All case designs, stickers,
  glow, trims, custom colours and animated patterns match desktop. The shell keeps the display,
  camera cut-out, hardware buttons and USB-C port visible and updates immediately when a case is
  equipped or its design changes. Geometry is built once; each frame only vertex colours are
  rewritten. An equipped Style case replaces the local "Fallback case" setting (the settings screen
  option is used only when no Style case is worn).
- **Charms** (`PhoneCosmetics`): the desktop `PhoneMesh.charm(item, strap, second)` bead and charm
  quads (up to two charms, all shapes including signature head charms, strap colours, sway
  animation and animated colours), scaled from the desktop screen width to the VR phone and drawn
  with the phone transform. Each charm hangs from the VR case edge, follows the phone's position
  and rotation, and does not clip into the body.
- **Tops** (`PhoneVrRuntime.computeHeadMatrix` + `VrPhoneMath.headToView`): the desktop
  `Cosmetics.topperShape` quads, scaled to the avatar head (0.5 blocks) and attached to the tracked
  HMD pose with an independent transform from the phone. They follow head rotation in all VR world
  passes and use each camera pose for correct left/right eye stereo. The rear clean-camera pass
  hides them (like the phone); the selfie pass keeps them so the avatar in photos wears them.
- **Other VR players' Tops** (`RemoteTopperCache` + `PhoneVrRuntime.renderRemoteTops`): every
  visible remote `VRRemotePlayer` wears their own synced The Phone Mod top. The item comes from
  `PhoneLooks.lookFor(uuid)` (the same synced look desktop uses for phones), and placement comes
  from that player's tracked head pose (`getPoseData(RENDER).getHmd()` world position and rotation,
  plus their world scale), independent from the local player's transform. Each remote player has
  one reused vertex buffer; like local Tops, data rebuilds only when the item, its colours or (for
  animated shapes) the 60 Hz animation frame changes, and entries are removed when the player
  leaves or has no synced top. Remote Tops render in every VR world pass, including camera passes.
- **Goals**: the Goals tab and its progress/rewards are The Phone Mod's own. Goal-unlocked cosmetics
  (crown, halo, gold case, neon, sword, trophy, world heart) render through the same paths.
- **Rendering**: all cosmetics are vertex-coloured quads submitted through Visor's
  `McVertexBuilder` with depth test/write enabled, culling disabled, and the same world pass as
  the phone, so they appear in both eyes in actual gameplay. Case geometry is built once and only
  vertex colours are rewritten. Charm and topper vertex buffers are cached and reused: they are
  rebuilt only when the equipped item or its custom colours change, or (for animated charms and
  toppers) the 60 Hz animation frame changes. Static toppers rebuild
  only on item/colour changes. No new textures or GPU resources are allocated.

## Touchscreen interaction

- **Ray interaction** (default on): the non-holding hand's aim pose casts a ray; an intersection
  with the display plane is converted to normalized screen coordinates and then to The Phone Mod
  `PhoneUi` pixel coordinates. Trigger presses call `mouseClicked`, held movement calls
  `mouseDragged`, and release calls `mouseReleased`, so buttons, drags, games, and sliders work.
- **Direct interaction** (default on, hand tracking): when Visor reports a real hand skeleton
  (`VRHandDataSource.HAND`), the non-holding index fingertip can touch the screen plane. A
  fingertip within the screen bounds controls the pointer; closeness to the glass presses.
- **Pointer dot / keyboard**: the pointer and virtual keyboard are painted by
  `PhoneVrOverlayMixin` through The Phone Mod's own `Gfx` inside `PhoneUi.renderOnPhone`, so they are
  part of the display texture and stay pixel-aligned with the 3D screen from every angle.
- **Camera shutter**: while the phone screen is awake and the camera app is open, the holding
  hand's trigger works like the on-screen shutter button. In photo mode it takes a photo; in
  video mode it starts or stops recording. Each press is one action.
- **Text entry**: when a text field is focused (`PhoneUi.isTyping()`), an on-screen
  QWERTY/symbol keyboard covers the lower 44% of the display. Keys call `PhoneUi.charTyped` and
  `PhoneUi.keyPressed` (backspace 42, enter 40, hide/defocus 41). Backspace repeats on hold.
- **Scrolling**: the interacting hand's Visor scroll action (thumbstick by default) calls
  `PhoneUi.mouseScrolled` while pointing at the display; drag gestures also reach PhoneUi.
- **Other Visor interfaces**: if a Visor overlay currently has focus on the interacting hand, the
  runtime clears that focus and skips phone touch for that frame, preventing double activation.
  If a Minecraft screen is open, phone input is disabled.
- **Reposition mode**: while active, dragging on the screen changes grip X/Y offsets and the
  scroll action changes grip depth Z; saving happens on release.

The entire The Phone Mod UI runs unchanged on the display: Contacts, Messages, Notifications, Games
(Chess, Rhythm, Blitz, Purrzle, Stacker, Connect 4, Cards, arcade and other host games), Settings,
Auto Play (status-bar toggle), Auto Redo / redo pause (Purrzle panel), Score Privacy and Manage My
Scores (extension panels), game statistics, and confirmations. Host privacy/automation logic is
reused, not reimplemented, and `Compat.phoneOpen()` is bridged to VR phone-open state while a VR
session is active.

## Summon, stow, and controls

While the VR session is active and focused:

- **Summon** wakes the phone and animates it into the holding hand.
- **Put away** dims the display, disables touch, releases captured input, defocuses text entry,
  and animates the phone out. The phone can always be summoned again; there is no drop mechanic
  that can lose it.
- **Switch hand**, **Reposition**, and **Reset position** update the attachment immediately and
  persist to config.

Desktop key mappings appear only when Visor is installed, under the "The Phone Mod VR" category and
only act while a VR session is active:

| Action | Desktop key |
| --- | --- |
| Summon phone | `V` |
| Put away phone | `B` |
| Switch holding hand | `H` |
| Toggle reposition mode | `G` |
| Reset phone position | `R` |

VR controller bindings are configurable in The Phone Mod VR Settings → Controls. Each action cycles
through the button IDs of the active controller profile, plus `Auto` which resolves to a profile
default. Defaults (best effort; rebind if your controller layout differs):

| Profile | Summon | Put away | Switch hand | Reposition | Reset |
| --- | --- | --- | --- | --- | --- |
| Oculus Touch | `button.x` | `button.a` | `button.thumbrest.touch.left` | `button.thumbrest.touch.right` | `button.y` |
| Valve Index | `button.a.left` | `button.a.right` | `button.grip.left` | `button.grip.right` | `button.trigger.click.left` |
| Steam Frame | `button.dpad.left` | `button.dpad.right` | `button.trigger.click.left` | `button.trigger.click.right` | `button.view` |
| HTC Vive | `button.trigger.click.left` | `button.trigger.click.right` | `button.menu.left` | `button.menu.right` | `button.system.left` |
| Vive Cosmos | `button.x` | `button.a` | `button.menu` | `button.shoulder.left` | `button.shoulder.right` |
| HP Mixed Reality | `button.x` | `button.a` | `button.menu.left` | `button.menu.right` | `button.grip.left` |
| Windows Motion | `button.menu.right` | `button.menu.left` | `button.trackpad.touch.right` | `button.trackpad.touch.left` | `button.grip.right` |

## Customization

Settings are in Visor Settings → Addons → The Phone Mod VR (tabs Hand, Display, Input, Controls):

- **Hand**: holding hand (left default), phone scale, grip offset X/Y/Z, grip rotation X/Y/Z,
  reset grip position/rotation/scale.
- **Display**: phone appearance, case, screen brightness (0.25–1.0), auto-dim idle timeout
  (0–120 s, 0 = off), display behavior.
- **Input**: controller ray interaction, direct interaction, hand-tracking finger pointer,
  haptic feedback, interaction sensitivity, suspend VisorEssentials inventory while held.
- **Controls**: per-action controller bindings for the active profile.

Preferences are saved atomically with owner-only permissions to
`config/phonelink-extension/vr.properties` and loaded at startup. "Reset all defaults" restores
every setting.

## VisorEssentials compatibility

VisorEssentials remains optional. When installed:

- While the phone is held and **Suspend VisorEssentials inventory while held** is enabled
  (default), the runtime looks up VisorEssentials' public inventory overlay through
  `VROverlayManager.getOverlay("inventory")` and temporarily calls `setEnabled(false)` on it
  (saving whether it was enabled), and clears Visor cursor focus on both hands.
- When the phone is put away, switched off, or the VR session ends, the overlay is re-enabled if
  it was previously enabled, restoring normal offhand inventory behavior.
- The phone's touch input is suppressed whenever another Visor overlay has cursor focus, and
  clears focus from the interacting hand while touching the phone, so inventory controls and
  phone buttons do not activate together.
- If the option is turned off, VisorEssentials is left untouched; focus arbitration still
  prevents simultaneous activation.
- VisorEssentials bow controls, dragged-item overlay, container overlay, and other addons are not
  modified. No new Visor overlay and no false interaction indicator are created; the phone pointer
  is drawn only on its own display.

## Rendering and performance

- Geometry is baked once per appearance/case and cached; no per-frame mesh rebuilds.
- Per-frame scratch matrices/vectors are reused; pointer sampling does not allocate hit objects.
- Display texture is rendered into The Phone Mod's existing `PhoneScreenTexture`, with its existing
  renderer/state; UV rectangle is computed from the actual target size.
- Haptics are optional short click pulses on press/key/control actions.
- On VR session shutdown/stow, transient state is cleared, the display flag is released,
  VisorEssentials is restored, and `VrBridge` phone-open/active flags are cleared.
- When VR is not active, all VR classes stay unloaded and desktop The Phone Mod is unchanged.

## Testing configurations

- **A — Desktop, no Visor**: build and desktop regression tests run without Visor; VR hook does
  not load; The Phone Mod UI and extension panels behave as before. *(Automated checks passed; live
  desktop client not launched in this environment.)*
- **B — Visor**: intended flow is summon, hold left/right, rotate wrist, interact with ray/direct
  input, keyboard, scrolling, games, Auto Play/Auto Redo, Score Privacy, and all settings.
  *(Not executed on an OpenXR headset here; compile/API checks and unit tests passed.)*
- **C — Visor + VisorEssentials**: intended flow is phone plus offhand inventory suspension,
  focus arbitration, overlay indicator behavior, bow compatibility, and no controller conflicts.
  *(Inventory overlay id and public enable/disable API verified in VisorEssentials 0.6.1 source;
  not executed on a headset.)*
- **D — Visor installed, VR inactive**: VR hook loads the addon, no frame/render events activate
  the phone, `VrBridge.isVrSessionActive()` stays false, desktop behavior remains. *(Automated
  bridge/config checks passed; full client lifecycle not exercised here.)*

Automated commands:

```bash
./gradlew build vrTest purrzleTest securityTest chessTest scorePrivacyTest
```

## Troubleshooting

- **Phone never appears**: confirm Visor is installed and the VR session is `ACTIVE`/`FOCUSED`;
  bind Summon in Visor Settings → Addons → The Phone Mod VR → Controls or press `V` while VR is
  active. Check the log for `The Phone Mod VR integration could not start` or
  `VisorEssentials inventory suspension unavailable`.
- **Phone orientation looks off in a headset**: adjust Grip rotation/offset in the Hand tab or
  hold Reposition and drag on the screen / scroll for depth.
- **Cannot type**: tap a text field first so `PhoneUi.isTyping()` is true; the in-phone
  keyboard then appears on the lower display.
- **VisorEssentials inventory missing while phone is held**: expected when suspension is on; put
  the phone away or disable the suspension option.
- **Binding does nothing**: the default may not exist on your controller profile; pick a button
  from the Controls tab.
- **Desktop phone changed**: VR behavior only activates during an active Visor session; leave VR
  or put the phone away to restore desktop behavior.

## Known limitations

- **No physical OpenXR headset was available in this environment.** Real in-game VR testing
  (holding, wrist rotation, controller binding verification, frame timing, haptics, direct touch,
  VisorEssentials coexistence) was **not** performed and is not claimed. Only compilation, API
  verification against Visor/VisorEssentials 0.6.1 sources, and automated pure-Java tests were run.
- Default grip pose/rotation values and default controller bindings are best-effort estimates for
  typical controller aim poses and may need tuning on real hardware; all are configurable.
- Direct finger interaction depends on Visor reporting a hand-tracking skeleton
  (`VRHandDataSource.HAND`); controller-only setups use ray interaction only.
- Text entry uses an in-phone keyboard; Visor's system keyboard screen is not used.
- Scroll through `PhoneUi.mouseScrolled` depends on the host screen's own use of wheel events;
  drag gestures remain available in the host UI.
- No physical drop mechanic is implemented; the phone is always recoverable via Summon.
- VisorEssentials compatibility relies on its public overlay ID `"inventory"`; if a future
  VisorEssentials changes it, suspension is skipped with a log warning and core phone behavior
  still works.
