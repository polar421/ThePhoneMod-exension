# Phone display quality (flat and VR)

This upgrade is entirely inside The Phone Mod Extension. The pinned host JAR
`libs/the-phone-mod-1.5.0+26.3.jar` and the host source were not changed.
Host JAR SHA-256: `74801e2714a89596cbb8ae00ccb8bea1472399b7df45f8eb4229e8363c6a8057`.

![Display presets, left to right: Low, Medium, High, Ultra](images/display-quality-presets.jpg)

## Original resolution

The host `PhoneScreenTexture` always sized its render target to the complete Minecraft window.
The host UI was drawn into a small region at the top-left of that target, and the screen quad
showed only the `u1`/`v1` part.

- **Original flat resolution:** full window target, for example `1280 x 720` at a `1280 x 720`
  window. In that window at GUI scale 3 the logical UI was `112 x 224` and the real UI pixels
  used on screen were `336 x 672` (225,792 pixels). UI content was not rendered at
  `1280 x 720`; that was only the target size around it.
- **Original VR resolution:** the same host target and the same UI region
  (`336 x 672` at a `1280 x 720` window, GUI scale 3). VR sampled that region of the shared target.
- The host camera preview is a separate nested camera pass and framebuffer. It never used the
  main phone target resolution.

## New resolution levels

All levels keep the phone's real 1:2 aspect. The suggested 3:5 widths were kept and the height
was doubled to 1:2. Default is **High**.

| Level | Render target | Pixels | RGBA8 color | RGBA8 + D32 |
| --- | ---: | ---: | ---: | ---: |
| Low | `384 x 768` | 294,912 | 1.18 MB | 2.36 MB |
| Medium | `576 x 1152` | 663,552 | 2.65 MB | 5.31 MB |
| High (default) | `768 x 1536` | 1,179,648 | 4.72 MB | 9.44 MB |
| Ultra | `1152 x 2304` | 2,654,208 | 10.62 MB | 21.23 MB |
| Custom | largest 1:2 inside requested box | up to cap | up to cap | up to cap |

- Custom width: 256–1280, custom height: 512–2560, step-rounded by the settings sliders.
- Hard target cap: `1600 x 3200`; minimum width 160.
- Render scale: 50–200%; 2x SSAA: optional. Both multiply the selected target before the cap.
  For example, High with 2x SSAA is `1536 x 3072` (37.75 MB); Ultra with 2x SSAA is capped at
  `1600 x 3200` (40.96 MB).
- At the test setup (`1280 x 720`, GUI scale 3), High has **5.22x** the original UI pixels and
  Ultra has **11.75x**. The UI is drawn again at the selected target size; the old texture is not
  stretched.

## How the rendering works

- `FlatPhoneScreenMixin` wraps the host `PhoneScreenTexture.render(...)` method. The host still
  owns its target, renderer and UI callback. The extension changes the two target-sizing calls
  to the selected target size, sets the logical UI pose so the UI fills the 1:2 target, and
  restores normal window state in `finally`.
- Host window queries (`getWidth`, `getHeight`, `getGuiScale`, `getGuiScaledWidth/Height`) keep
  their real values for host UI code. A small mixin on `GuiGraphicsExtractor.ScissorStack`
  widens only the initial scissor bound to the scaled projection, so the high-resolution UI is
  not clipped and host scissor rules still apply.
- `DisplayGfx` gives host/extension UI code the original logical UI size and coordinates while
  forwarding every draw call through the scaled base pose. Logical UI coordinates, physical
  screen size, mesh, hitboxes and input mapping are unchanged.
- Flat and VR both go through the same host render method, so both use one shared target and
  the same settings. VR's `u1`/`v1` full-target UVs show the complete 1:2 UI; both eyes share the
  same texture, so the screen UI is not rendered twice.
- `PhoneVrRenderer` keeps the shared texture path and its existing brightness factor. Display
  brightness is one black-alpha overlay painted into the shared UI texture, so flat and VR
  brightness agree.
- The host target is resized in place only when the selected target changes (preset, render
  scale, AA, dynamic scale). Resizes are debounced 250 ms to avoid thrashing while dragging a
  slider. No extra framebuffer is created for SSAA; the larger target is sampled with linear
  filtering at the screen quad.
- Filtering is applied to the host phone texture through `TargetTextureMixin` on
  `AbstractTexture`: `LINEAR` clamp-to-edge (Smooth) or `NEAREST` clamp-to-edge (Crisp).
- There are no per-frame allocation arrays in the render path: the frame context and wrapper
  are reused, and target sizing uses scalar math.

## Settings

One authoritative set is stored in `config/phonelink-extension/vr.properties`:

- `screen.resolution` = `LOW`, `MEDIUM`, `HIGH`, `ULTRA`, `CUSTOM`
- `screen.customWidth`, `screen.customHeight`
- `screen.renderScale`
- `screen.filter` = `LINEAR`, `NEAREST`
- `screen.antiAliasing` = `OFF`, `SSAA_2X`
- `screen.resolutionMode` = `STABLE`, `DYNAMIC`
- `screen.brightness` (shared with VR brightness)

Flat: **Phone Settings → Extension Settings → Display Quality**.
VR: **Visor → Addons → ThePhoneMod-extension → VR Settings → Display Quality**.
Both pages edit the same config fields and save at once. Changes apply without a restart.

Dynamic resolution uses a 2 second window: above 18 ms average frame time it lowers scale by
0.1 to a minimum of 0.5; below 14 ms it raises scale by 0.1 to 1.0. Stable-quality mode keeps
the full selected target. Physical phone dimensions and touch coordinates never change.

![Display Quality page](images/display-quality-settings.jpg)

## Keyboard and camera preview

- **Keyboard:** flat text entry uses the physical keyboard. The phone receives normal key/char
  events; `TestUser` was typed into Contacts and displayed correctly. The VR phone keyboard
  overlay is drawn by the extension in the same phone UI consumer/target, so it receives the
  same selected target resolution and remains aligned with the same logical key hitboxes.
- **Camera preview:** the host camera app viewfinder uses the host's nested camera pass and its
  existing framebuffer. This change does not start another camera pass or add camera work when
  the camera app is closed. The camera UI overlay (shutter, zoom chips, mode label) uses the
  high-resolution phone target. Existing VR Performance camera pass/preview FPS settings remain
  independent. No separate camera resolution setting was added.

## Flat verification (Minecraft 26.3, Vulkan, no Visor installed)

Test instance: Fabric Loader + Fabric API + The Phone Mod 1.2.4 + this extension only.

- `1280 x 720`, GUI scale 3: default High created `768 x 1536` (log: `ui=112x224`).
  Low, Medium, High and Ultra live updates created `384 x 768`, `576 x 1152`, `768 x 1536` and
  `1152 x 2304`.
- Render scale 105% and 110% on Ultra created `1210 x 2420` and `1267 x 2534`.
- 2x SSAA on Ultra created the capped `1600 x 3200`.
- Custom preset with custom width 616 and render scale 110% created `678 x 1356` (1:2).
- Filtering switched Smooth linear ↔ Crisp nearest; brightness changed 90% → 80%; dynamic and
  stable mode toggled; reset display defaults restored High `768 x 1536`, 100%, linear, AA off,
  90% brightness, stable, custom `768 x 1536`.
- Settings survived a full game restart: Ultra, 110%, nearest, dynamic, 80%, custom 616 loaded
  and the first phone render logged `1267 x 2534`.
- `1600 x 900`, GUI scale 2: logical UI `150 x 300`, High target `768 x 1536`; unlock screen and
  full home grid displayed without clipping or wrong aspect. With GUI scale 4 requested,
  Minecraft used effective scale 3 (`ui=142x284`); High still filled the phone correctly.
- Mouse clicks on app icons and settings rows, wheel scrolling, slider track and +/− buttons,
  swipe-to-unlock, physical keyboard text entry, and the Camera app all worked. No host JAR
  changes and no Visor dependency.
- After the scissor-bound and window-query fix, screenshots show the complete UI at all four
  presets and both tested window/GUI-scale combinations.

![Flat home screen at High, 1280x720 GUI scale 3](images/display-quality-flat-high.jpg)

![Flat home screen at 1600x900 GUI scale 2](images/display-quality-flat-gui2.jpg)

## GPU, memory and performance notes

- Old target bytes = window width × window height × 8 (RGBA8 + D32). At `1280 x 720` that is
  7.37 MB; at `1600 x 900` it is 11.52 MB. The old UI only used `336 x 672` or `300 x 600`
  pixels inside it.
- New target bytes = target width × target height × 8. High is 9.44 MB (1.28x the old
  `1280 x 720` target, but 0.82x the old `1600 x 900` target); Ultra is 21.23 MB (2.88x the old
  `1280 x 720` target).
- The UI is rendered once per frame into one shared target, for flat and for both VR eyes.
  There is no duplicate screen render. The camera pass is unchanged.
- Target resizing and texture sampler changes happen only on setting/target change, not every
  frame. The host target is resized in place by its existing GPU resize path.
- **Not measured:** a controlled GPU/CPU frame-time profile and VR frame-time stability were
  not captured in this environment. Flat play was smooth in the tests, but the 60 Hz cap and
  window-limited test scene are not a substitute for a profiler comparison.
- **Dynamic resolution:** the mode toggle and saved state were tested. In the flat test the
  frame interval stayed in the 14–18 ms dead band at 60 Hz, so no downscale event was triggered;
  the down/up logic is covered by shared math/tests, not by an observed slow-frame downscale.

## VR verification and limitations

- **No actual headset test was possible here** (no OpenXR runtime/HMD). VR was built and unit
  tested, and the shared host `PhoneScreenTexture.render` path is the same one verified in flat
  mode, but VR stereo output, close-up readability, direct-touch accuracy, controller input,
  VR keyboard visuals, camera preview in VR, and VR frame stability were **not** viewed in a
  headset.
- AA is 2x supersampling by a larger target plus linear sampling, not a multisampled framebuffer.
- Color handling stays in the host's existing RGBA8 pipeline; no HDR or explicit color-space
  conversion was added. Brightness is a black-alpha overlay.
- Custom sizes are snapped to 1:2; custom width/height sliders use 8/16 px steps.
- The host camera preview resolution is still controlled by the host and its existing VR
  Performance preview/pass FPS settings; no new camera-resolution option was added.

## Files

Created:
- `src/main/java/dev/phonelink/autoplay/screen/DisplayQuality.java`
- `src/main/java/dev/phonelink/autoplay/screen/DisplayGfx.java`
- `src/main/java/dev/phonelink/autoplay/screen/PhoneDisplayRender.java`
- `src/main/java/dev/phonelink/autoplay/screen/DisplayTextureAccessor.java`
- `src/main/java/dev/phonelink/autoplay/mixin/ScissorStackMixin.java`
- `src/main/java/dev/phonelink/autoplay/mixin/TargetTextureMixin.java`
- `docs/DISPLAY_QUALITY.md`
- `docs/images/display-quality-*.jpg`

Modified:
- `src/main/java/dev/phonelink/autoplay/mixin/FlatPhoneScreenMixin.java`
- `src/main/java/dev/phonelink/autoplay/vr/PhoneVrConfig.java`
- `src/main/java/dev/phonelink/autoplay/vr/PhoneVrRuntime.java`
- `src/main/java/dev/phonelink/autoplay/vr/PhoneVrSettingsScreen.java`
- `src/main/java/dev/phonelink/autoplay/extsettings/ExtensionSettingsUi.java`
- `src/main/resources/phonelink_autoplay.mixins.json`
- `src/test/java/dev/phonelink/autoplay/vr/PhoneVrTest.java`
- `src/test/java/dev/phonelink/autoplay/extsettings/ExtensionSettingsTest.java`
- `README.md`, `docs/VR.md`

## Build and automated tests

```text
./gradlew build vrTest extSettingsTest --console=plain
BUILD SUCCESSFUL
PhoneVrTest: 127007 checks passed
ALL EXTENSION SETTINGS TESTS PASSED (84 checks)
```

Extension JAR: `build/libs/phonelink-extension-1.0.0.jar`
SHA-256: `e1bfe7c6fb453f4e48ddfc71392bb5987eeb2706e8425f6d32406d97e608ee3e`.

Host JAR SHA-256 check passed and stayed
`74801e2714a89596cbb8ae00ccb8bea1472399b7df45f8eb4229e8363c6a8057`.
