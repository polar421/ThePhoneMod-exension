# Phone display screen fix (flat and VR)

This change is entirely inside The Phone Mod Extension. The pinned host JAR
`libs/the-phone-mod-1.5.0+26.3.jar` and the host source were not changed.

## Root cause

### Flat mode (first-person hand phone and third-person phone)

- The host `PhoneMesh` body makes a screen opening whose recessed screen face is at
  `z = 0.0322`, behind the raised front bezel rim at `z = 0.0405`.
- Some walls of that recess are backface-culled. From some view angles, a 1–2 pixel
  line of sight passes between the bezel rim and the screen face, so the world sky or
  terrain shows through around the screen edge. This is the seam visible at the left and
  bottom edges of the before screenshot below.
- The host `Gpu.clear` also cleared the phone render target to transparent black
  `(0, 0, 0, 0)`. The normal UI fills the target with opaque dark `0xFF0B0B0F`, but any
  pixel not filled by a UI frame (during clears, fades or redraws) could carry alpha and
  show the world through the screen.
- The 15-pixel dark ring around the UI is intentional host `PhoneUi.drawFrame` padding
  inside the screen texture. It is not transparent clear.

### VR mode (Visor physical handheld phone)

- The VR screen was submitted with alpha blending enabled over an off-screen quad.
  Combined with the host's transparent target clear, any transparent or not-yet-written
  target pixel could blend the world into the display.
- The extension's VR UV edge used a floating-point calculation that could differ by one
  screen pixel from the host `PhoneScreenTexture` formula
  `(int)(uiSize * guiScale) / targetSize`.
- The VR off state relied on the off-screen quad only; it had no separate opaque backing
  behind the whole display opening.

## Fix

### Full-bleed physical phone UI

- The host `PhoneUi.drawFrame` draws the phone UI inside a 5-logical-pixel dark inset
  (`sx = x + 5`, `sw = W - 10`). That inset is inside the screen texture, so it stayed
  visible as dark bars around the scaled UI.
- `AutoPlayPhoneUiMixin` wraps `PhoneUi.drawFrame` only while `onPhone` is true (the physical
  flat/VR phone screen). It passes the frame with zero inset, so `sx/sy/sw/sh` and every
  host/extension layout and hitbox fill the full screen. The on-screen HUD phone and all
  other draw modes keep their original padding.
- `PhoneUiBaseInvoker` exposes the host `onPhone` flag for that check.
- Verified in an isolated 1.2.3 instance at 1600x900, GUI scale 3: the home screen, Settings,
  Extension Settings and Display Quality pages fill the screen opening edge-to-edge with no
  dark bars, and clicks on icons, rows and sliders still align.

### Shared display settings

`src/main/java/dev/phonelink/autoplay/screen/PhoneDisplay.java`

- Defines the single opaque screen background `0xFF0B0B0F` (RGB 11/255, 11/255, 15/255),
  shared by flat and VR mode.
- Defines the logical phone layout aspect (0.5) and the host UI frame padding constant.
- Provides `u1`/`v1` helpers that match the host integer-pixel truncation formula and
  clamp the result to `[0, 1]`.

### Flat mode

- `FlatScreenGeometry.java` builds a static 9-quad backing:
  - screen rectangle `±0.1875 × ±0.375`,
  - side/top/bottom strips that extend `0.020` under the bezel rim,
  - four diagonal corner fills of `0.012`,
  - all at `z = 0.03275`, above the recessed face (`0.0322`) and below the live screen
    quad (`0.03325`) and bezel rim (`0.0405`).
  - Outer extents stay inside the host body silhouette (`±0.21875 × ±0.40625`).
- `FlatScreenBacking.java` caches the static vertex array, custom geometry renderer and
  opaque clear color. It submits the backing with entity-solid rendering, full light,
  color `0xFF0B0B0F` and normal `+Z`. It also clears the phone render target to opaque
  dark with depth `1.0`.
- `FlatPhoneScreenMixin.java` injects at `HEAD` of the host
  `PhoneScreenTexture.drawQuad(PoseStack, SubmitNodeCollector)` (first-person hand) and
  `drawScreenQuads(PoseStack, SubmitNodeCollector, List)` (third-person), so both flat
  display paths get the opaque backing.
- `GpuClearMixin.java` replaces the host `Gpu.clear(RenderTarget)` with the opaque dark
  clear. The host only calls this clear from `PhoneScreenTexture`.

The host screen quad, its UV rectangle, the logical UI layout, mouse coordinates and
keyboard input were not changed and are not cropped or scaled. Pixels outside the
backing stay hidden under the host bezel/body.

### VR mode

- `PhoneVrRenderer.java` now draws an opaque dark backing at `PhoneSpec.SCREEN_Z` with
  depth writes disabled, then the existing dark off-screen quad when the phone is off or
  the screen is not ready, then the live screen quad with alpha blending disabled. The
  glass reflection is drawn over it afterwards as before.
- The backing and off-screen colors come from `PhoneDisplay`.
- `PhoneVrRuntime.java` computes `u1`/`v1` with the shared host-matching helpers and
  marks the screen not ready if either UV edge is zero.
- Phone-to-view transforms, pose math, touch/finger mapping, and keyboard coordinates
  are unchanged. The physical screen dimensions and UV bounds are unchanged.

### Resources and performance

- No new framebuffer is created. The existing host phone target is reused.
- Flat backing geometry, renderer reference and clear color are static/cached; no
  per-frame vertex arrays or allocations are created.
- VR backing/off-screen/screen quads reuse the existing immediate builder and static
  vertex data; no per-frame geometry arrays are allocated.

## Modified and added files

| File | Change |
| --- | --- |
| `src/main/java/dev/phonelink/autoplay/screen/PhoneDisplay.java` | New shared opaque background, aspect/padding constants, host-matching UV helpers. |
| `src/main/java/dev/phonelink/autoplay/screen/FlatScreenGeometry.java` | New static 9-quad flat backing geometry and `covers` test helper. |
| `src/main/java/dev/phonelink/autoplay/screen/FlatScreenBacking.java` | New cached backing submitter and opaque target clear. |
| `src/main/java/dev/phonelink/autoplay/mixin/FlatPhoneScreenMixin.java` | New mixin adding backing to flat hand and third-person screen draws. |
| `src/main/java/dev/phonelink/autoplay/mixin/GpuClearMixin.java` | New mixin making the host phone target clear opaque. |
| `src/main/java/dev/phonelink/autoplay/vr/PhoneVrRenderer.java` | Added opaque backing, disabled blend on live screen, shared background colors. |
| `src/main/java/dev/phonelink/autoplay/vr/PhoneVrRuntime.java` | Shared host-matching UV edge calculation and zero-edge guard. |
| `src/main/resources/phonelink_autoplay.mixins.json` | Registered `FlatPhoneScreenMixin` and `GpuClearMixin`. |
| `src/test/java/dev/phonelink/autoplay/vr/PhoneVrTest.java` | Added `testDisplayMapping`: opaque background, host UV formula, resolution scaling, clamping, backing bounds/depth and coverage. |
| `docs/SCREEN_FIX.md`, `docs/images/flat-*.png` | This document and screenshots. |

## Screenshots

### Flat mode — before and after

Before (attached user screenshot): the world sky/grass is visible as a thin seam at the
left and bottom edges of the screen opening, next to the bezel.

![Flat mode before](images/flat-before.png)

After (actual in-game screenshot, 1280×720, Sunny case, bobbers top, coin charm, home
screen): the same edges are fully opaque and aligned with the bezel.

![Flat mode after](images/flat-after.png)

Additional flat-mode in-game screenshots:

- [Custom gradient case, heart charm and antenna top](images/flat-after-custom-gradient.png)
- [Custom solid-colour case, coin charm and bobbers top](images/flat-after-custom-color.png)
- [Red bumper case, heart charm and antenna top](images/flat-after-case-red.png)
- [Third-person camera phone view](images/flat-after-thirdperson.png)
- [Lock screen at a portrait window size](images/flat-after-lock-screen.png)
- [Style app and extension "Buy all" button](images/flat-after-style.png)

### VR mode — before and after

**No VR before/after screenshots are available.** No OpenXR runtime or headset is
available in this environment, so an actual VR session could not be started. See
[Remaining limitations](#remaining-limitations). No VR screenshot was fabricated or
simulated.

## Verification performed

### Automated checks

```bash
./gradlew build vrTest extSettingsTest --console=plain
```

- Build: `BUILD SUCCESSFUL`.
- `PhoneVrTest`: 126969 checks passed, including the new display mapping/backing tests.
- `extSettingsTest`: 73 checks passed.
- The build's pinned host JAR SHA-256 check passed for
  `71713964dc7d77da79f9fc80f9b4e7552463a05aa23ce16550e721d8dec68f0a`.

### Flat mode — actual in-game checks

A temporary isolated Prism Launcher instance was used so the user's instances were not
changed. It contained only Minecraft 26.3, Fabric Loader 0.20.1, Fabric API 0.169.0, the
pinned The Phone Mod 1.2.4 JAR and the new extension JAR. Screenshots were saved by
Minecraft's own F2 screenshot key.

Observed in-game:

- Flat mode loaded without mixin or mod loading errors. Both new flat mixins applied.
- First-person held phone and third-person phone screens rendered opaque, with no world
  seam visible at the screen edges in any tested screenshot.
- Opening and lowering/stowing the phone with `K` and `Escape`, lock screen after idle,
  swipe-up wake/unlock, and reopening the phone all worked.
- Mouse clicks opened apps, buttons and the Style page; dragging/swiping switched home
  pages; the in-phone keyboard received `TestUser` in Contacts.
- Third-person camera (`F5`) showed the opaque screen quad correctly.
- Window sizes 854×480, 1280×720 and 900×1037 were tested; the screen stayed aligned,
  opaque and crisp, with logical UI layout unchanged.
- Default no-case phone, `case_sunny` (stripes), `case_custom_fade` (custom gradient),
  `case_custom` (custom solid colours from `itemColors`), and `case_red` (bumper) were
  launched and captured.
- `charm_coin`, `charm_heart`, `top_bobbers` and `top_antenna` were displayed and followed
  the phone as expected.
- Host `the-phone-mod.properties` changes (owned/equipped/colours) persisted across game
  restarts; extension config files were present and unchanged by the display fix.
- No errors were logged by the extension during these runs.

### VR mode checks performed

- Code changes were compiled against the pinned host JAR and Visor API.
- Pure-Java tests cover shared background color, host-matching UV calculation and
  clamping, backing vertex bounds/depth, and coverage of the screen center, bezel margins
  and corners.
- No actual VR session was run (no OpenXR runtime or headset).

## Remaining limitations

- **VR is not verified in an actual headset.** No OpenXR runtime manifest
  (`~/.config/openxr/1` is empty), no running VR runtime/headset process and no
  headset device were found. A WiVRn server Flatpak is installed but has no headset or
  active runtime. Therefore Visor, Visor with VisorEssentials, left/right hand holding,
  both-eye rendering, movement/rotation, direct touch/finger mapping, summon/stow,
  haptics and VR frame timing were not run in-game. The VR screen fix is implemented and
  unit-tested, but remains **unverified in a real VR session**.
- **VR before/after screenshots could not be taken** for the same reason.
- **Not every phone case was launched individually.** Five representative display
  states were checked in-game: no case, `case_sunny`, `case_custom_fade`, `case_custom`
  and `case_red`. Other cases use the same host screen opening and the same extension
  backing geometry; their visual check is still pending.
- **Flat verification used the Vulkan backend selected by Minecraft 26.3 on this
  machine's XWayland setup.** OpenGL flat rendering was not separately run here because
  OpenGL context creation failed on XWayland and the game selected Vulkan. The flat
  backing uses the shared render system/SubmitNodeCollector path rather than a
  backend-specific transform.
- Resizing the window while running on the Vulkan X11 backend logged a
  `SurfaceException: Failed to present image, swapchain out of date` once; the window
  recovered on the next frame and the screenshot succeeded. This comes from the test
  environment's Vulkan swapchain during live resize, not from the extension.
