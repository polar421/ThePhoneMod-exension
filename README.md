# The Phone Mod Extension

An extension mod for [The Phone Mod](https://github.com/thephonemod/ThePhoneMod). It does not replace The Phone Mod. It adds extra features to it:

- **Auto Play**: buttons and AI helpers for phone games (Chess, Purrzle, Snake, Connect 4, Stacker and others). Auto Play only plays against the phone bot, never against other players.
- **Purrzle tools**: the Purrzle panel with Auto Redo and redo pause.
- **Score tools**: the Score Privacy panel and Manage My Scores.
- **Extra buttons**: "Buy all" in the Style Phone finishes list and the New case finishes list, and add-all buttons in lists.
- **VR phone** (optional, needs Visor): a physical 3D phone in Minecraft VR. You hold it in your hand, touch the screen, type on a phone keyboard, and your Style cases, charms and tops show in VR. See [docs/VR.md](docs/VR.md).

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

- **The Phone Mod Extension**: made by polar421.
- **The Phone Mod** (host mod): made by kagaries, nickklips, reking and javadawg.
- **Visor and VisorEssentials** (optional VR support): made by the Visor team (vmstudio).
- **Stockfish** (optional chess engine for Chess Auto Play): made by the Stockfish developers. The extension uses it when it is installed on your computer.
- **Fabric Loader and Fabric API**: made by FabricMC.
- **Minecraft**: made by Mojang Studios and Microsoft.
