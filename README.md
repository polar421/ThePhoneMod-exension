# The Phone Mod Extension

An extension mod for [The Phone Mod](https://github.com/thephonemod/ThePhoneMod). It does not replace The Phone Mod. It adds extra features to it:

- **Auto Play**: buttons and AI helpers for phone games (Chess, Purrzle, Snake, Connect 4, Stacker and others). Auto Play only plays against the phone bot, never against other players.
- **Purrzle tools**: the Purrzle panel with Auto Redo and redo pause.
- **Extra buttons**: "Buy all" in the Style Phone finishes list and the New case finishes list, and add-all buttons in lists.
- **Navigator**: a compass and waypoint app for the phone. It shows your position, facing, biome, dimension and game time. It saves waypoints, guides you to them, converts Overworld and Nether coordinates, and marks your last death place.
- **Summon Animations**: choose how your physical VR phone arrives in your hand and how it goes away. Pick a summon style and a put-away style separately, preview them in Style, and tune speed, distance, rotation, timing and comfort.
- **VR phone** (optional, needs Visor): a physical 3D phone in Minecraft VR. You hold it in your hand, touch the screen, type on a phone keyboard, and your Style cases, charms and tops show in VR. See [docs/VR.md](docs/VR.md).

## Navigator app

Find the **Navigator** app on the phone home screen. Its icon is a compass.

Main screen:

- Your X, Y and Z position, facing, biome, dimension and game time and day.
- A live compass with N, S, E, W, intermediate marks, your heading and the waypoint bearing.
- **Add Waypoint**: saves your current position and dimension. You can set a name, icon and color.
- **Waypoints**: your waypoint list. Tap a waypoint to navigate to it. You can edit, delete (with a question first), mark a favorite, sort by name or distance, and search by name.
- **Last Death**: after you die, the app saves a Death waypoint at the place where you died. You can navigate to it or clear it. If the app has no death data, it says so.
- **Converter**: converts Overworld and Nether coordinates (8:1). The result is an estimate only. The app also shows the Y reference. You can copy the result.
- **Backups**: export a backup text file, or import a backup file.
- **Settings**: set the arrival radius (1 to 64 blocks, default 4), arrival sound on or off, auto-stop on or off, and the small compass on or off.

When you are inside the arrival radius, the app shows an arrival note and a message. If the waypoint is in another dimension, the app shows a warning and hides the distance.

Storage:

- The app keeps data in `config/phonelink-extension/navigator/`.
- Each world or server has its own file. The file name is a short hash, not the world name or the server address.
- Settings are in `settings.properties`. Backups are in the `backups/` folder.
- The app does not upload data. It does not change The Phone Mod config or score data.
- Saves are atomic. A broken file is moved to `.corrupt` and not used.
- Limits: 500 waypoints per world, 512 KiB per file.

Controls: tap, mouse click, scroll wheel, and the phone keyboard. In VR, use your finger or the phone ray on the 3D phone screen. The keyboard opens in the phone, not on a floating screen.

## Summon Animations (VR phone)

Open the **Style** app on the phone. Tap **Summon** in the top-right corner to open the **Summon Animations** category. The Style tabs (Cases, Phone, Charms, Tops) stay the same.

The category has two tabs:

- **Summon**: Classic Pull, Quick Pull, Flip Reveal, Slide In, Materialize, Instant.
- **Put away**: Classic Stow, Quick Stow, Flip Away, Slide Away, Power Down, Instant Put-Away.

You can select a summon style and a put-away style independently. Each row shows the name, the description and an **Equipped** mark. Tap a row to preview it. Tap **Equip** to use it. The preview loops the selected animation on a phone shape with your equipped Style case colour and charm colour. The preview uses its own sampler and never summons or puts away the real phone.

Settings are in the Visor settings page **The Phone Mod VR Settings > Summon**:

- Summon and put-away styles.
- Speed, duration, movement distance and rotation intensity for summon and for put-away, separately.
- Movement smoothing (blend between linear and eased motion).
- Screen wake timing and screen shut-off timing.
- Visual effect intensity, and a switch to turn decorative effects off.
- **Reduced motion**: less movement and rotation, and no glow effects.
- **Instant** styles: attach or hide the phone with no transition.

How it works:

- The animation moves the real 3D phone model. The phone matrix, display, Style case shell and charms all use the same transform, so they stay aligned and keep their real size.
- The phone follows the tracked hand every frame. If tracking is lost, the animation pauses and the phone stays at the last tracked hand pose. When tracking returns, the animation continues.
- If you press summon during put-away, or put-away during summon, the same animation plays backwards from the current pose. The phone does not jump.
- Touch, ray and keyboard input work only while the phone is fully held. Input is released safely at the start of put-away.
- The animation does not move the player's head or the VR camera.
- The settings file is `config/phonelink-extension/summon.properties`.
- No new inventory or ownership is added. The category uses the existing Style cosmetics and equip system. Summon styles are free to pick.

## Auto Play and scores

Auto Play does not work against other players. It is skipped in Chess pass and play, Chess online, Connect Four pass and play, Connect Four online, Tower Tussle online matches and Stacker Battle. The phone shows "Auto Play skipped: playing another player".

While Auto Play is ON, you cannot earn score or coins. Games save no best scores, wins, stats or game goals. They also give no coins, and Keybeat does not upload to the leaderboard. The phone shows "Auto Play ON: score not saved".

## Downloads

| Your Minecraft | File |
| --- | --- |
| 26.3 | `phonelink-extension-1.0.0.jar` |
| 26.2 | Coming soon |
| 1.21.11 | Coming soon |
| 1.21.1 (NeoForge, no Fabric API needed) | Coming soon |

26.2, 1.21.11 and 1.21.1 (NeoForge) will be worked on soon. For now, the extension only works on 26.3.

## Requirements

- Minecraft 26.3 (Fabric)
- Java 25
- Fabric Loader 0.17.0 or newer
- Fabric API
- **The Phone Mod 1.2.2** for Minecraft 26.3 (`the-phone-mod-1.2.2+26.3.jar`)
- Visor 0.6.1 or newer, optional, for the VR phone

## Build

The pinned host JAR `libs/the-phone-mod-1.2.2+26.3.jar` is in this repository. The build checks its SHA-256 before it compiles.

```bash
./gradlew build
```

On Windows, use `gradlew.bat build`.

The mod JAR is written to `build/libs/phonelink-extension-1.0.0.jar`.

## Install

1. Close Minecraft.
2. Install The Phone Mod 1.2.2 for Minecraft 26.3 and Fabric API in your instance.
3. Put `phonelink-extension-1.0.0.jar` in your instance `mods` folder.
4. Optional: put Visor and VisorEssentials in the `mods` folder too, if you want the VR phone.
5. Start the game.

The extension works on desktop without Visor. The VR phone starts only when a Visor VR session is active.

## Credits

- **The Phone Mod** (host mod): made by kagaries, nickklips, reking and javadawg.
- **Visor and VisorEssentials** (optional VR support): made by the Visor team (vmstudio).
- **Stockfish** (optional chess engine for Chess Auto Play): made by the Stockfish developers. The extension uses it when it is installed on your computer.
