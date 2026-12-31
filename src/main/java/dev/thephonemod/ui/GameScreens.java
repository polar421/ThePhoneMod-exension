package dev.thephonemod.ui;

import dev.thephonemod.Config;
import dev.thephonemod.games.Battle;
import dev.thephonemod.games.BeatHop;
import dev.thephonemod.games.CardsOnline;
import dev.thephonemod.games.ChessOnline;
import dev.thephonemod.games.Digger;
import dev.thephonemod.games.FourOnline;
import dev.thephonemod.games.SiegeGame;
import dev.thephonemod.games.Sketch;

abstract class GameScreens extends StackerScreens {
    static final int HOME_TOP = 66;
    static final int HOME_ROW_GAP = 17;
    private static final String[] GAME_NAMES = new String[]{
        "Blocks",
        "Stacker",
        "Snake",
        "Chicken Flap",
        "Mine Dash",
        "Mob Siege",
        "Chess",
        "Gem Digger",
        "Beat Hop",
        "Creeper Sweeper",
        "Connect Four",
        "Sketch",
        "Purrzle",
        "Keybeat",
        "Tower Tussle",
        "Pool",
        "Jaywalker",
        "Blackjack",
        "Poker"
    };
    private static final PhoneUiBase.App[] GAME_APPS = new PhoneUiBase.App[]{
        PhoneUiBase.App.BLOCKS,
        PhoneUiBase.App.STACKER,
        PhoneUiBase.App.SNAKE,
        PhoneUiBase.App.FLAP,
        PhoneUiBase.App.RUN,
        PhoneUiBase.App.SIEGE,
        PhoneUiBase.App.CHESS,
        PhoneUiBase.App.DIGGER,
        PhoneUiBase.App.HOP,
        PhoneUiBase.App.SWEEPER,
        PhoneUiBase.App.CONNECT4,
        PhoneUiBase.App.SKETCH,
        PhoneUiBase.App.PURRZLE,
        PhoneUiBase.App.RHYTHM,
        PhoneUiBase.App.CARDS,
        PhoneUiBase.App.POOL,
        PhoneUiBase.App.JAYWALK,
        PhoneUiBase.App.BLACKJACK,
        PhoneUiBase.App.POKER
    };
    static final int[] GAME_COLORS = new int[]{
        0xFFAF52DE,
        0xFFFF375F,
        0xFF2E9E4F,
        0xFF4FB3F0,
        0xFF8A5A2B,
        0xFF5C6B7A,
        0xFF6B4A2B,
        0xFF1F8A8A,
        0xFFE0457B,
        0xFF3E9B3A,
        0xFF1E5FD8,
        0xFF00A86B,
        0xFFE0913A,
        0xFF7B4FE0,
        0xFF2E7DA8,
        0xFF0E7C86,
        0xFF5B9A3C,
        0xFF24262E,
        0xFFB3261E
    };
    float iconFade = 1.0F;

    private static String[] gameGlyph(int i) {
        return switch (i) {
            case 0 -> Icons.BLOCKS;
            case 1 -> Icons.STACKER;
            case 2 -> Icons.SNAKE;
            case 3 -> Icons.CHICKEN;
            case 4 -> Icons.CART;
            default -> Icons.SIEGE;
            case 6 -> Icons.KNIGHT;
            case 7 -> Icons.GEM;
            case 8 -> Icons.HOP;
            case 9 -> Icons.CREEPER;
            case 10 -> Icons.GRID;
            case 11 -> Icons.NOTE;
            case 12 -> Icons.CAT;
            case 13 -> Icons.KEYS4;
            case 14 -> Icons.CARDS;
            case 15 -> Icons.POOL;
            case 16 -> Icons.ROAD;
            case 17 -> Icons.JACK;
            case 18 -> Icons.SPADE;
        };
    }

    int faded(int c) {
        return this.iconFade >= 1.0F ? c : Math.round((c >>> 24) * this.iconFade) << 24 | c & 16777215;
    }

    void appIcon(Gfx g, int x, int y, int size, int col) {
        roundRect(g, x, y + 1, size, size, 8, this.faded(lerpColor(col, 0xFF000000, 0.45F)));
        roundRect(g, x, y, size, size, 8, this.faded(col));
        roundRect(g, x + 2, y + 1, size - 4, size / 2 - 1, 6, this.faded(536870911));
        g.fill(x + 3, y + 1, x + size - 3, y + 2, this.faded(872415231));
    }

    void drawFolderIcon(Gfx g, int x, int y, int size) {
        roundRect(g, x, y, size, size, 8, this.faded(1442840575));
        roundRect(g, x + 1, y + 1, size - 2, size - 2, 7, this.faded(857743400));
        int m = Math.max(2, size / 10);
        int cell = (size - m * 3) / 2;

        for (int i = 0; i < 4; i++) {
            int cx = x + m + i % 2 * (cell + m);
            int cy = y + m + i / 2 * (cell + m);
            int k = i == 3 ? 4 : (i == 2 ? 3 : i);
            roundRect(g, cx, cy, cell, cell, 3, this.faded(GAME_COLORS[k]));
            Icons.centered(g, gameGlyph(k), cx + cell / 2.0F, cy + cell / 2.0F, Math.max(4, Math.round(cell * 0.7F)), this.faded(-1));
        }
    }

    void drawGames(Gfx g) {
        int top0 = this.header(g, "Games", true);
        int bottom = this.sy + this.sh - 10;
        g.scissor(this.sx, top0, this.sx + this.sw, bottom);
        int fh = this.hits.size();
        int top = top0 - this.scroll;
        int icon = Math.min(30, (this.sw - 40) / 3);
        int gap = (this.sw - icon * 3) / 4;
        int gameRows = (GAME_NAMES.length + 2) / 3;
        roundRect(g, this.sx + 4, top + 2, this.sw - 8, gameRows * (icon + 17) + 14, 10, 587202559);

        for (int i = 0; i < GAME_NAMES.length; i++) {
            int col = i % 3;
            int row = i / 3;
            int x = this.sx + gap + col * (icon + gap);
            int y = top + 9 + row * (icon + 17);
            this.appIcon(g, x, y, icon, GAME_COLORS[i]);
            Icons.centered(g, gameGlyph(i), x + icon / 2.0F, y + icon / 2.0F, Math.round(icon * 0.6F), -1);
            String n = GAME_NAMES[i];
            this.centeredScaled(g, n, x + icon / 2, y + icon + 3, Math.min(0.75F, (float)(icon + gap - 2) / Math.max(1, this.font().width(n))), -1);
            PhoneUiBase.App dest = GAME_APPS[i];
            this.hit(x - 2, y - 2, x + icon + 2, y + icon + 12, () -> this.go(dest));
            if (dest == PhoneUiBase.App.CHESS && !ChessOnline.invites.isEmpty()) {
                circle(g, x + icon - 2, y + 2, 6, 0xFFFF3B30);
                this.centeredScaled(g, String.valueOf(Math.min(9, ChessOnline.invites.size())), x + icon - 2, y - 1, 0.75F, -1);
            }

            int partyInvites = dest == PhoneUiBase.App.CONNECT4
                ? FourOnline.invites.size()
                : (dest == PhoneUiBase.App.SKETCH ? Sketch.invites.size() : (dest == PhoneUiBase.App.CARDS ? CardsOnline.invites.size() : 0));
            if (partyInvites > 0) {
                circle(g, x + icon - 2, y + 2, 6, 0xFFFF3B30);
                this.centeredScaled(g, String.valueOf(Math.min(9, partyInvites)), x + icon - 2, y - 1, 0.75F, -1);
            }

            if (dest == PhoneUiBase.App.STACKER && !Battle.invites.isEmpty()) {
                circle(g, x + icon - 2, y + 2, 6, 0xFFFF3B30);
                this.centeredScaled(g, String.valueOf(Math.min(9, Battle.invites.size())), x + icon - 2, y - 1, 0.75F, -1);
            }
        }

        int y = top + gameRows * (icon + 17) + 24;
        g.textScaled("§lBests", this.sx + 8, y, 0.8F, -1);
        y += 11;
        String[][] bests = new String[][]{
            {"Blocks", String.valueOf(Config.blocksBest)},
            {"Snake", String.valueOf(Config.snakeBest)},
            {"Chicken Flap", String.valueOf(Config.flapBest)},
            {"Mine Dash", String.valueOf(Config.runBest)},
            {"Mob Siege", siegeProgress()},
            {"Chess wins", String.valueOf(Config.chessWins)},
            {"Gems dug", Digger.format(Digger.total)},
            {"Beat Hop levels", Config.hopDone() + "/" + BeatHop.LEVELS.size()},
            {"Sweeper best (easy)", sweeperTime(Config.sweeperEasy)},
            {"Tower Tussle wins", String.valueOf(Config.gameInt("cards.wins", 0))},
            {"Pool wins", String.valueOf(Config.gameInt("pool.wins", 0))},
            {"Jaywalker", String.valueOf(Config.gameInt("cross", 0))},
            {"Most Blackjack chips", String.valueOf(Config.gameInt("blackjack", 0))},
            {"Poker wins", String.valueOf(Config.gameInt("poker.wins", 0))}
        };

        for (String[] b : bests) {
            g.textScaled(b[0], this.sx + 10, y, 0.7F, 0xFF9A9AA4);
            g.textScaled(b[1], this.sx + this.sw - 10 - this.font().width(b[1]) * 0.7F, y, 0.7F, 0xFFFFD54F);
            y += 9;
        }

        g.textScaled("Coins: " + Config.coins, this.sx + 10, y + 3, 0.7F, 0xFFFFD54F);
        g.textScaled("Tap Bet at the top of a game to bet them", this.sx + 10, y + 12, 0.55F, 0xFF9A9AA4);
        y += 22;
        g.endScissor();
        int content = y + this.scroll - top0;
        this.scroll = Math.max(0, Math.min(this.scroll, content - (bottom - top0)));
        this.clipHits(fh, top0, bottom);
        if (content > bottom - top0) {
            int track = bottom - top0;
            int bar = Math.max(12, track * track / content);
            int by = top0 + (track - bar) * this.scroll / Math.max(1, content - track);
            g.fill(this.sx + this.sw - 3, by, this.sx + this.sw - 1, by + bar, 1442840575);
        }
    }

    private static String siegeProgress() {
        int beaten = 0;

        for (int s : Config.siegeStars) {
            if (s > 0) {
                beaten++;
            }
        }

        return beaten + "/" + SiegeGame.LEVELS.size() + " cleared";
    }

    private static String sweeperTime(int tenths) {
        return tenths <= 0 ? "-" : tenths / 10 + "." + tenths % 10 + "s";
    }

    boolean gameActive() {
        return this.stackerActive() || this.stageActive() || this.arcadeActive();
    }

    boolean arcadeActive() {
        return false;
    }
}
