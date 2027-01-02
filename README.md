# The Phone Mod Extension

An extension mod for [The Phone Mod](https://github.com/thephonemod/ThePhoneMod). It does not replace The Phone Mod. It adds extra features to it:

- **Auto Play**: buttons and AI helpers for phone games (Chess, Purrzle, Snake, Connect 4, Stacker and others). Auto Play only plays against the phone bot, never against other players.
- **Purrzle tools**: the Purrzle panel with Auto Redo and redo pause.
- **Extra buttons**: "Buy all" in the Style Phone finishes list and the New case finishes list, and add-all buttons in lists.
- **Navigator**: a compass and waypoint app for the phone. It shows your position, facing, biome, dimension and game time. It saves waypoints, guides you to them, converts Overworld and Nether coordinates, and marks your last death place.
- **VR phone** (optional, needs Visor): a physical 3D phone in Minecraft VR. You hold it in your hand, touch the screen, type on a phone keyboard, and your Style cases, charms and tops show in VR. See [docs/VR.md](docs/VR.md).
- **Opaque phone display fix**: flat and VR screen backing, host-matching UVs and opaque clear. See [docs/SCREEN_FIX.md](docs/SCREEN_FIX.md) for root cause, screenshots, tests and limitations.
- **Display Quality**: shared flat/VR high-resolution phone display with Low, Medium, High (default), Ultra and Custom presets, render scale, filtering, 2x SSAA, brightness, dynamic resolution and stable mode. See [docs/DISPLAY_QUALITY.md](docs/DISPLAY_QUALITY.md).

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

## Extension Settings

Open the phone **Settings** app and scroll to the **Extension Settings** row (purple gear icon). It opens a page inside the phone Settings menu with these sections:

- **Auto Play**: Auto Play switch, status, Chess think time, Chess depth, Keybeat rate and Add all limit.
- **Auto Redo**: Auto Redo switch, pause between games, run statistics and a confirmed Reset statistics action.
- **Score Privacy**: Block scores switch (blocks best scores, stats, coins and Keybeat uploads in gated games), score status and on-screen notes about limits.
- **Navigator Settings**: arrival radius, arrival sound, stop on arrival and mini compass.
- **Display Quality**: resolution preset (Low / Medium / High / Ultra / Custom), render scale, filtering, anti-aliasing, brightness, resolution mode and custom size. Shared with VR Settings; see [docs/DISPLAY_QUALITY.md](docs/DISPLAY_QUALITY.md).
- **Debug Logging**: logs The Phone Mod and extension actions to `logs/phonelink-extension-debug.log` and `logs/latest.log`. It also raises the Phone Mod and extension logger levels to TRACE. Turn it off after testing.

Each section is its own page. Tap the back arrow on the phone or press Backspace/Escape to return to Extension Settings. At the root, back returns to the Phone Mod Settings list. All changes save at once in the extension's own config files. The extension does not edit The Phone Mod settings. Display Quality is shared with **Visor Settings → Addons → ThePhoneMod-extension → VR Settings → Display Quality**; other VR settings remain in Visor Settings (see [docs/VR.md](docs/VR.md)).

## Auto Play and scores

Auto Play does not work against other players. It is skipped in Chess pass and play, Chess online, Connect Four pass and play, Connect Four online, Tower Tussle online matches and Stacker Battle. The phone shows "Auto Play skipped: playing another player".

While Auto Play or Score Privacy is ON, you cannot earn score or coins. Games save no best scores, wins, stats or game goals. They also give no coins, and Keybeat does not upload to the leaderboard. The phone shows "Auto Play ON: score not saved".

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
- **The Phone Mod 1.5.0** for Minecraft 26.3 (`the-phone-mod-1.5.0+26.3.jar`)
- Visor 0.6.1 or newer, optional, for the VR phone

This extension build (version `1.0.0`) requires The Phone Mod **1.5.0** for Minecraft 26.3. The extension version and the host mod version are separate numbers.

## Build

The pinned host JAR `libs/the-phone-mod-1.5.0+26.3.jar` is in this repository. It is the official The Phone Mod 1.5.0 release asset for Minecraft 26.3. The build checks its SHA-256 before it compiles:

```text
74801e2714a89596cbb8ae00ccb8bea1472399b7df45f8eb4229e8363c6a8057
```

```bash
./gradlew build
```

On Windows, use `gradlew.bat build`.

The mod JAR is written to `build/libs/phonelink-extension-1.0.0.jar`.

Full test suite (Chess tests need Stockfish; set `PHONELINK_STOCKFISH` if it is not on your PATH):

```bash
./gradlew clean build vrTest purrzleTest navigatorTest securityTest extSettingsTest chessTest
```

## Install

1. Close Minecraft.
2. Install The Phone Mod 1.5.0 for Minecraft 26.3 and Fabric API in your instance.
3. Put `phonelink-extension-1.0.0.jar` in your instance `mods` folder.
4. Optional: put Visor and VisorEssentials in the `mods` folder too, if you want the VR phone.
5. Start the game.

The extension works on desktop without Visor. The VR phone starts only when a Visor VR session is active.

## Credits

- **The Phone Mod** (host mod): made by kagaries, nickklips, reking and javadawg.
- **Visor and VisorEssentials** (optional VR support): made by the Visor team (vmstudio).
- **Stockfish** (optional chess engine for Chess Auto Play): made by the Stockfish developers. The extension uses it when it is installed on your computer.
