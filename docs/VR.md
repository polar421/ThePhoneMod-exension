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
| The Phone Mod host | 1.5.0+26.3 (pinned JAR SHA-256 `74801e2714a89596cbb8ae00ccb8bea1472399b7df45f8eb4229e8363c6a8057`) |
| Visor API (compileOnly) | `maven.modrinth:visor:0.6.1+mc26.3-fabric:api` |
| Visor runtime | 0.6.1+mc26.3-fabric |
| VisorEssentials | 0.6.1+mc26.3-fabric |

No Visor or VisorEssentials classes are bundled in The Phone Mod Extension JAR.

## Installation

1. Install The Phone Mod (`the-phone-mod-1.5.0+26.3.jar`) and Fabric API for Minecraft 26.3.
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
  Visor Settings under Addons -> ThePhoneMod-extension -> VR Settings.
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
is static and cached; only the transform changes per frame. The target is rendered at the shared
Display Quality resolution (Low, Medium, High default, Ultra or Custom, 1:2 aspect) and both eyes
sample the same single target texture. See [DISPLAY_QUALITY.md](DISPLAY_QUALITY.md).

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
  with the phone transform. The ring sits the desktop 0.6P distance outside the VR case edge, and
  the pendant gets the desktop outward hang tilt (from its width and bead length) plus outward-only
  sway, so the full charm stays outside the phone body. Each charm follows the phone's position and
  rotation and does not clip into the body.
- **Tops** (`PhoneVrRuntime.computeHeadMatrix` + `VrPhoneMath.headToView`): the desktop
  `Cosmetics.topperShape` quads, scaled to the avatar head (0.5 blocks) and attached to the tracked
  HMD pose with an independent transform from the phone. They follow head rotation in all VR world
  passes and use each camera pose for correct left/right eye stereo. They stay visible in camera
  previews and photos, like the phone, so they do not flicker and the avatar in photos wears them.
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
- **World lighting**: the phone body, fallback/Style case, clear shell, glass glare, charms and
  Tops are scaled by the world light level sampled from the local player, matching the desktop
  hand phone's world-lit body. A dark floor keeps the silhouette visible. The self-lit display is
  not dimmed by world light (only the Screen brightness slider and auto-dim apply to it).
- **Rendering**: all cosmetics are vertex-coloured quads submitted through Visor's
  `McVertexBuilder` with depth test/write enabled, culling disabled, and the same world pass as
  the phone, so they appear in both eyes in actual gameplay. Case geometry is built once and only
  vertex colours are rewritten. Charm and topper vertex buffers are cached and reused: they are
  rebuilt only when the equipped item or its custom colours change, or (for animated charms and
  toppers) the 60 Hz animation frame changes. Static toppers rebuild
  only on item/colour changes. No new textures or GPU resources are allocated.

## Touchscreen interaction

**Direct Touch** is the default interaction mode. The non-holding hand physically touches the
front display; no laser pointer is used. The same touch pipeline feeds The Phone Mod UI.

- **Real fingertip**: when `Fingertip hand tracking` is on and Visor reports a real hand skeleton
  (`VRHandDataSource.HAND`), the tracked index fingertip (`INDEX_TIP`) position is the touch point.
  Its tracked joint radius controls contact distance.
- **Controller tip emulation**: when no hand skeleton is available (controller tracking), a
  simulated fingertip sits `PhoneVrTouch.CONTROLLER_TIP_OFFSET` (75 mm) forward of the controller
  aim pose along its facing direction. Physical contact with the screen presses and slides; the
  trigger is not required and no ray is cast. This is controller-tip emulation, not individual
  finger tracking.
- **Accurate screen surface**: `PhoneVrTouch.contact` inverts the current phone-to-view matrix and
  tests the fingertip against the actual front display rectangle in phone-local space. It rejects
  the back glass, rear camera module, side frame/buttons, bezel and anything not near the glass.
  Tip radius and contact depth are converted from view-space metres into phone scale, so the
  surface stays aligned while the phone moves, rotates, scales, or switches hands. A held contact
  gets a small edge/depth hysteresis so jitter does not release and re-press (duplicate clicks).
- **Touch events**: contact start calls `PhoneUi.mouseClicked`, contact movement calls
  `PhoneUi.mouseDragged`, and contact loss calls `PhoneUi.mouseReleased` with the last screen
  position. This is the same event path as the desktop mouse, so buttons, drags, sliders, games,
  scribble/pixel apps, dialog confirmations and lists work without a separate VR UI. Single tap
  activates on contact; double tap, long press and swipe follow The Phone Mod's own press/swipe
  timers because the contact stays held and moves normally. Release with a clear vertical drag
  that the host UI does not consume is converted into `PhoneUi.mouseScrolled` so long pages scroll
  by swiping. On release or when contact is lost, the touch ends cleanly.
- **Touch feedback**: the touch cursor (draw ring) hovers only when the tip is near the front
  screen; it becomes a filled ring when contact is accepted, and a short ripple expands from the
  accepted point. Keyboard keys highlight while pressed. Haptics are optional (`Haptic feedback`)
  and use the `Haptic strength` amplitude slider; touch still works with haptics off. Every
  accepted touch wakes the display and resets the idle timer.
- **Interaction modes** (Visor Settings, no restart needed): `Direct Touch` uses physical contact
  only. `Controller Ray` uses the aim ray plus trigger. `Hybrid` prefers direct touch, and falls
  back to the controller ray only while the touching hand is not near the screen. The existing
  `Direct touch interaction` and `Controller ray interaction` toggles still enable or disable
  each input path inside the selected mode.
- **Two-hand interaction**: the opposite hand touches by default while the holding hand holds the
  phone. `Holding hand can touch` (default off) also allows the holding hand's fingertip/controller
  tip to touch the screen. Touches never change the phone transform and the holding-hand camera
  trigger still works as the shutter; in `Auto` controller bindings the holding hand never starts
  touch when the option is off.
- **Pointer dot / keyboard**: the pointer, touch ripple and virtual keyboard are painted by
  `PhoneVrOverlayMixin` through The Phone Mod's own `Gfx` inside `PhoneUi.renderOnPhone`, so they
  are part of the display texture and stay pixel-aligned with the 3D screen from every angle.
- **Camera shutter**: while the phone screen is awake and the camera app is open, the holding
  hand's trigger works like the on-screen shutter button. In photo mode it takes a photo; in
  video mode it starts or stops recording. Each press is one action.
- **Camera preview, photos and touch**: the camera app preview uses only PhoneLink's nested
  camera pass, so it does not alternate with normal world frames (no flicker), and the extension
  no longer takes its own preview screenshots. The 3D phone, case, charm and top stay visible in
  previews and photos, so the phone does not flicker and appears in photos. Dragging on the rear
  camera viewfinder aims the VR camera pass with a yaw/pitch offset (the normal mouse-look cannot
  turn a tracked headset view); the offset resets when the camera app closes or switches to
  selfie. Camera buttons (shutter, flip, zoom, back, gallery) remain normal direct-touch controls.
- **Text entry**: when a text field is focused (`PhoneUi.isTyping()`), an on-screen
  QWERTY/symbol keyboard covers the lower 44% of the display. Direct touch taps keys with the
  same contact/release pipeline; keys call `PhoneUi.charTyped` and `PhoneUi.keyPressed`
  (backspace 42, enter 40, hide/defocus 41). Backspace repeats on hold; sliding to another key
  while held does not press it until release.
- **Scrolling**: direct swipe as described above; in ray/hybrid pointing modes the interacting
  hand's Visor scroll action (thumbstick by default) also calls `PhoneUi.mouseScrolled`.
- **Other Visor interfaces**: if a Visor overlay currently has focus on the touching hand, the
  runtime clears that focus and skips phone touch for that frame, preventing double activation.
  If a Minecraft screen is open, phone input is disabled.
- **Reposition mode**: while active, touching/dragging on the screen changes grip X/Y offsets and
  the scroll action changes grip depth Z; saving happens on release.
- **Safety**: losing fingertip/controller tracking, a controller disconnect, switching hands or
  modes, stowing the phone, or leaving VR ends an active touch and clears held keys and ripples.
  Only one contact is tracked at a time (no multi-touch).

The entire The Phone Mod UI runs unchanged on the display: Contacts, Messages, Notifications, Games
(Chess, Rhythm, Blitz, Purrzle, Stacker, Connect 4, Cards, arcade and other host games), Settings,
Auto Play (status-bar toggle), Auto Redo / redo pause (Purrzle panel), game statistics, and
confirmations. Host automation logic is reused, not reimplemented, and `Compat.phoneOpen()` is
bridged to VR phone-open state while a VR session is active.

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

VR controller bindings are configurable in Visor Settings → Addons → ThePhoneMod-extension → VR Settings → Hand & Controller. Each action cycles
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

All VR settings are in Visor Settings → Addons → ThePhoneMod-extension → VR Settings (tabs
Phone Positioning, Hand & Controller, Touchscreen Interaction, Camera, Display, Display Quality,
VR Performance):

- **Phone Positioning**: phone scale, grip offset X/Y/Z, grip rotation X/Y/Z, reset grip
  position/rotation/scale.
- **Hand & Controller**: enable VR phone, holding hand (left default), show holding hand while
  open, and per-action controller bindings for the active profile (summon, put away, switch
  hand, reposition, reset position, open/close).
- **Touchscreen Interaction**: interaction mode (Direct Touch default, Controller Ray, Hybrid),
  holding hand can touch, controller ray interaction, direct touch interaction, fingertip hand
  tracking, haptic feedback, ray sensitivity, haptic strength.
- **Camera**: rear camera head tracking and selfie camera phone tracking. Turning rear head
  tracking off mounts the rear camera on the phone. Turning selfie phone tracking off keeps
  the selfie camera on the headset view.
- **Display**: phone appearance, fallback case, auto-dim idle timeout (0–120 s, 0 = off),
  display behavior.
- **Display Quality**: shared flat/VR resolution preset (Low / Medium / High / Ultra / Custom),
  render scale, filtering (linear/nearest), 2x SSAA, brightness (0.25–1.0), resolution mode
  (stable/dynamic) and custom size. Changes save at once without restart.
- **VR Performance**: camera pass rate, camera preview rate (the preview updates at the lower
  of the two rates), suspend VisorEssentials inventory while held.

Summon and put-away animation settings are not present: the Summon Animations feature was removed
from the extension. The fixed summon/stow motion is part of the existing phone behavior.

All VR settings use `PhoneVrConfig` as the single source. The in-phone Extension Settings page
keeps non-VR settings (Auto Play, Auto Redo, Score Privacy, Navigator Settings, Debug Logging)
and the shared Display Quality page, which edits the same `screen.*` fields as VR Settings; other
VR settings remain in Visor Settings. Preferences are saved atomically with owner-only
permissions to `config/phonelink-extension/vr.properties` and loaded at startup, so existing VR
configuration files remain compatible. "Reset all defaults" restores every VR setting.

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
- Display texture is rendered once per frame into The Phone Mod's existing `PhoneScreenTexture`
  at the shared Display Quality target size; both VR eyes sample the same texture, and the UV
  rectangle covers the complete 1:2 target. Target resizes are debounced and happen only on
  setting/target changes.
- Haptics are optional short click pulses on press/key/control actions.
- On VR session shutdown/stow, transient state is cleared, the display flag is released,
  VisorEssentials is restored, and `VrBridge` phone-open/active flags are cleared.
- When VR is not active, all VR classes stay unloaded and desktop The Phone Mod is unchanged.

## Testing configurations

- **A — Desktop, no Visor**: build and desktop regression tests run without Visor; VR hook does
  not load; The Phone Mod UI and extension panels behave as before. *(Automated checks passed; live
  desktop client not launched in this environment.)*
- **B — Visor**: intended flow is summon, hold left/right, rotate wrist, tap/drag/swipe with
  direct fingertip or controller-tip touch, scroll lists, type on the keyboard, switch between
  Direct Touch/Controller Ray/Hybrid, test haptic strength, and use all settings.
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
./gradlew clean build vrTest purrzleTest navigatorTest securityTest extSettingsTest chessTest
```

`chessTest` needs Stockfish. Set `PHONELINK_STOCKFISH` to the Stockfish executable path if it is
not on PATH.

## Troubleshooting

- **Phone never appears**: confirm Visor is installed and the VR session is `ACTIVE`/`FOCUSED`;
  bind Summon in Visor Settings → Addons → ThePhoneMod-extension → VR Settings → Hand & Controller or press `V` while VR is
  active. Check the log for `The Phone Mod VR integration could not start` or
  `VisorEssentials inventory suspension unavailable`.
- **Phone orientation looks off in a headset**: adjust Grip rotation/offset in the Hand tab or
  hold Reposition and drag on the screen / scroll for depth.
- **Cannot type**: tap a text field first so `PhoneUi.isTyping()` is true; the in-phone
  keyboard then appears on the lower display.
- **VisorEssentials inventory missing while phone is held**: expected when suspension is on; put
  the phone away or disable the suspension option.
- **Touch does not register**: confirm `Interaction mode` is `Direct Touch` or `Hybrid`, direct
  touch is enabled, and the touching hand is the non-holding hand (or enable `Holding hand can
  touch`). For tracked fingers, enable `Fingertip hand tracking`; with controllers, bring the
  controller's forward tip to the display without pressing the trigger.
- **Binding does nothing**: the default may not exist on your controller profile; pick a button
  from the Hand & Controller tab.
- **Desktop phone changed**: VR behavior only activates during an active Visor session; leave VR
  or put the phone away to restore desktop behavior.

## Known limitations

- **The opaque screen/backing fix is unverified in a real VR session.** Flat mode was
  verified in-game and the VR rendering path was updated with an opaque backing, shared
  background color, host-matching UVs and disabled blending on the live screen; see
  [SCREEN_FIX.md](SCREEN_FIX.md). No OpenXR runtime or headset was available here, so VR
  before/after screenshots and in-headset checks could not be taken.
- **No physical OpenXR headset was available in this environment.** Real in-game VR testing
  (holding, wrist rotation, controller binding verification, frame timing, haptics, direct touch,
  VisorEssentials coexistence) was **not** performed and is not claimed. Only compilation, API
  verification against Visor/VisorEssentials 0.6.1 sources, and automated pure-Java tests were run.
- Default grip pose/rotation values and default controller bindings are best-effort estimates for
  typical controller aim poses and may need tuning on real hardware; all are configurable.
- Direct finger interaction depends on Visor reporting a hand-tracking skeleton
  (`VRHandDataSource.HAND`) and a tracked `INDEX_TIP`. Controller-only setups use controller-tip
  emulation (a simulated point 75 mm ahead of the aim pose); this is not individual finger
  tracking, and the offset is fixed/approximate for different controller models.
- Direct touch tracks one contact at a time (no multi-touch or pinch). Double-tap and long-press
  actions are whatever The Phone Mod's own UI implements for those press timings; the extension
  forwards the touch down/move/up events rather than defining separate app gestures.
- Text entry uses an in-phone keyboard; Visor's system keyboard screen is not used.
- Scroll through `PhoneUi.mouseScrolled` depends on the host screen's own use of wheel events;
  drag gestures remain available in the host UI.
- No physical drop mechanic is implemented; the phone is always recoverable via Summon.
- VisorEssentials compatibility relies on its public overlay ID `"inventory"`; if a future
  VisorEssentials changes it, suspension is skipped with a log warning and core phone behavior
  still works.
