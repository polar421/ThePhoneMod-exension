package dev.phonelink.autoplay.extsettings;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.AutoPlayConfig;
import dev.phonelink.autoplay.ScorePrivacyConfig;
import dev.phonelink.autoplay.nav.NavigatorConfig;
import dev.phonelink.autoplay.nav.NavigatorManager;
import dev.phonelink.autoplay.vr.PhoneVrConfig;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.compat.PhoneFonts;
import dev.thephonemod.ui.Gfx;
import net.fabricmc.loader.api.FabricLoader;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Extension Settings page shown inside the host Settings app. It edits the extension's own
 * existing config fields and saves through their normal save methods.
 */
public final class ExtensionSettingsUi {
    static final int PAGE_ROOT = 0;
    static final int PAGE_AUTO = 1;
    static final int PAGE_REDO = 2;
    static final int PAGE_PRIVACY = 3;
    static final int PAGE_VR = 4;
    static final int PAGE_LOOK = 5;
    static final int PAGE_NAV = 6;
    static final int PAGE_COUNT = 7;

    private static final int ACT_NONE = 0;
    private static final int ACT_BACK = 1;
    private static final int ACT_TOGGLE_AUTO = 10;
    private static final int ACT_TOGGLE_REDO = 11;
    private static final int ACT_CYCLE_PAUSE = 12;
    private static final int ACT_RESET_STATS = 13;
    private static final int ACT_CONFIRM_RESET = 14;
    private static final int ACT_CANCEL_DIALOG = 15;
    private static final int ACT_PRIVACY_TOGGLE = 16;
    private static final int ACT_VR_ENABLED = 20;
    private static final int ACT_VR_HAND = 21;
    private static final int ACT_VR_RESET_POS = 22;
    private static final int ACT_VR_RAY = 23;
    private static final int ACT_VR_DIRECT = 24;
    private static final int ACT_VR_HANDTRACK = 25;
    private static final int ACT_VR_HAPTICS = 26;
    private static final int ACT_VR_SUSPEND = 27;
    private static final int ACT_VR_SHOWHAND = 28;
    private static final int ACT_VR_DISPLAY = 29;
    private static final int ACT_VR_APPEARANCE = 30;
    private static final int ACT_VR_CASE = 31;
    private static final int ACT_NAV_SOUND = 40;
    private static final int ACT_NAV_AUTOSTOP = 41;
    private static final int ACT_NAV_MINICOMPASS = 42;
    private static final int ACT_SCROLL_UP = 60;
    private static final int ACT_SCROLL_DOWN = 61;
    private static final int ACT_PAGE_BASE = 100; // + page id

    static final int SL_CHESS_THINK = 500;
    static final int SL_CHESS_DEPTH = 501;
    static final int SL_KEYBEAT_RATE = 502;
    static final int SL_ADDALL = 503;
    private static final int SL_VR_SCALE = 504;
    private static final int SL_GRIP_X = 505;
    private static final int SL_GRIP_Y = 506;
    private static final int SL_GRIP_Z = 507;
    private static final int SL_ROT_X = 508;
    private static final int SL_ROT_Y = 509;
    private static final int SL_ROT_Z = 510;
    private static final int SL_SENSITIVITY = 511;
    private static final int SL_AUTODIM = 512;
    private static final int SL_BRIGHTNESS = 513;
    static final int SL_NAV_RADIUS = 514;
    static final int SL_LAST = 514;
    private static final int SL_MINUS = 1000;
    private static final int SL_PLUS = 2000;

    private static final int CARD = 0xFF1C1C22;
    private static final int CARD2 = 0xFF282830;
    private static final int CARD3 = 0xFF202027;
    private static final int LINE = 0xFF2A2A32;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int MUTED = 0xFF9A9AA4;
    private static final int DIM = 0xFF6E6E78;
    private static final int BLUE = 0xFF2F7CF6;
    private static final int GREEN = 0xFF34C759;
    private static final int RED = 0xFFFF3B30;
    private static final int AMBER = 0xFFFF9F43;
    private static final int PURPLE = 0xFFAF52DE;
    private static final int ORANGE = 0xFFFF9F0A;
    private static final int TEAL = 0xFF30B0C7;
    private static final int SCROLL_ROW = 14;

    private static final int MAX_HITS = 128;
    private static final int[] HX1 = new int[MAX_HITS];
    private static final int[] HY1 = new int[MAX_HITS];
    private static final int[] HX2 = new int[MAX_HITS];
    private static final int[] HY2 = new int[MAX_HITS];
    private static final int[] HCODE = new int[MAX_HITS];
    private static int hitCount;

    private static boolean open;
    private static int page = PAGE_ROOT;
    private static int scroll;
    private static int scrollMax;
    private static int confirmKind; // 0 = none, 1 = reset Auto Redo stats

    private static int sx;
    private static int sy;
    private static int sw;
    private static int sh;
    private static int viewTop;
    private static int viewBottom;
    private static boolean clipped;

    private ExtensionSettingsUi() {
    }

    // ------------------------------------------------------------------ public entry points

    public static boolean isOpen() {
        return open;
    }

    public static void open() {
        open = true;
        page = PAGE_ROOT;
        scroll = 0;
        scrollMax = 0;
        confirmKind = 0;
        hitCount = 0;
    }

    public static void close() {
        open = false;
        page = PAGE_ROOT;
        scroll = 0;
        scrollMax = 0;
        confirmKind = 0;
        hitCount = 0;
    }

    static int currentPage() {
        return page;
    }

    static void openPage(int target) {
        if (target < 0 || target >= PAGE_COUNT) {
            return;
        }
        page = target;
        scroll = 0;
        scrollMax = 0;
        confirmKind = 0;
    }

    /** Returns to the parent page, or closes the page at the root. */
    public static void back() {
        if (confirmKind != 0) {
            confirmKind = 0;
            return;
        }
        if (page != PAGE_ROOT) {
            page = PAGE_ROOT;
            scroll = 0;
            scrollMax = 0;
        } else {
            close();
        }
    }

    public static void scroll(double amount) {
        if (!open || scrollMax <= 0 || amount == 0.0) {
            return;
        }
        int dir = amount > 0.0 ? -1 : 1;
        scroll = clamp(scroll + dir * 34, 0, scrollMax);
    }

    public static void click(double mx, double my) {
        if (!open) {
            return;
        }
        int code = ACT_NONE;
        for (int i = hitCount - 1; i >= 0; i--) {
            if (mx >= HX1[i] && mx < HX2[i] && my >= HY1[i] && my < HY2[i]) {
                code = HCODE[i];
                break;
            }
        }
        if (confirmKind != 0) {
            if (code == ACT_CONFIRM_RESET) {
                resetStats();
                confirmKind = 0;
            } else if (code == ACT_CANCEL_DIALOG) {
                confirmKind = 0;
            }
            return;
        }
        if (code == ACT_NONE) {
            return;
        }
        handle(code, mx);
    }

    // ------------------------------------------------------------------ drawing

    public static void draw(Gfx g, Object ui, int x, int y, int w, int h) {
        sx = x;
        sy = y;
        sw = w;
        sh = h;
        hitCount = 0;
        clipped = false;
        int hb = header(g, title());
        beginScroll(g, hb);
        int cx = sx + 4;
        int cw = sw - 8;
        int cy = viewTop - scroll;
        cy = switch (page) {
            case PAGE_AUTO -> drawAutoPlay(g, cx, cy, cw);
            case PAGE_REDO -> drawAutoRedo(g, cx, cy, cw);
            case PAGE_PRIVACY -> drawPrivacy(g, cx, cy, cw);
            case PAGE_VR -> drawVr(g, cx, cy, cw);
            case PAGE_LOOK -> drawAppearance(g, cx, cy, cw);
            case PAGE_NAV -> drawNavigator(g, cx, cy, cw);
            default -> drawRoot(g, cx, cy, cw);
        };
        endScroll(g, cy);
        if (confirmKind != 0) {
            drawConfirm(g);
        }
    }

    private static String title() {
        return switch (page) {
            case PAGE_AUTO -> "Auto Play";
            case PAGE_REDO -> "Auto Redo";
            case PAGE_PRIVACY -> "Score Privacy";
            case PAGE_VR -> "VR Settings";
            case PAGE_LOOK -> "Phone Appearance";
            case PAGE_NAV -> "Navigator Settings";
            default -> "Extension Settings";
        };
    }

    private static int drawRoot(Gfx g, int x, int y, int w) {
        y = note(g, x + 2, y, w - 4,
                "Settings for The Phone Mod Extension only. The Phone Mod's own settings stay in their pages.",
                MUTED) + 3;
        y = pageRow(g, x, y, w, "Auto Play", "Enable Auto Play and game settings", BLUE, "A", PAGE_AUTO);
        y = pageRow(g, x, y, w, "Auto Redo", "Next game, pause and run stats", GREEN, "R", PAGE_REDO);
        y = pageRow(g, x, y, w, "Score Privacy", "Block scores and uploads", AMBER, "S", PAGE_PRIVACY);
        y = pageRow(g, x, y, w, "VR Settings", "Hand, input and display", PURPLE, "V", PAGE_VR);
        y = pageRow(g, x, y, w, "Phone Appearance", "Finish, case and brightness", ORANGE, "P", PAGE_LOOK);
        y = pageRow(g, x, y, w, "Navigator Settings", "Radius, arrival and compass", TEAL, "N", PAGE_NAV);
        y = note(g, x + 2, y + 2, w - 4, "Changes save at once. Open a section to edit its settings.", DIM) + 4;
        return y;
    }

    private static int drawAutoPlay(Gfx g, int x, int y, int w) {
        boolean on = AutoPlayConfig.enabled;
        roundRect(g, x, y, w, 30, 5, CARD);
        leftFit(g, "Auto Play " + (on ? "ON" : "OFF"), x + 5, y + 4, w - 10, 0.68F, on ? GREEN : MUTED);
        note(g, x + 5, y + 14, w - 10,
                on ? "Scores, coins and stats are blocked." : "Scores and coins save normally.", MUTED);
        y += 34;
        y = toggleRow(g, x, y, w, "Auto Play", on, ACT_TOGGLE_AUTO);
        y = note(g, x + 2, y, w - 4,
                "Plays supported bot games. Applies to all supported games. There are no per-game switches.",
                DIM) + 4;
        y = section(g, x, y, w, "GAME SETTINGS");
        y = sliderRow(g, x, y, w, "Chess think", " ms", SL_CHESS_THINK);
        y = sliderRow(g, x, y, w, "Chess depth", "", SL_CHESS_DEPTH);
        y = sliderRow(g, x, y, w, "Keybeat rate", "x", SL_KEYBEAT_RATE);
        y = sliderRow(g, x, y, w, "Add all limit", "", SL_ADDALL);
        y = note(g, x + 2, y, w - 4, "Stored in config/phonelink-autoplay.properties. Changes apply at once.", DIM) + 4;
        return y;
    }

    private static int drawAutoRedo(Gfx g, int x, int y, int w) {
        y = toggleRow(g, x, y, w, "Auto Redo", AutoPlayConfig.autoRedo, ACT_TOGGLE_REDO);
        y = note(g, x + 2, y, w - 4,
                "Solves the next Purrzle puzzle when one finishes. Retry behavior is not separate.", DIM) + 3;
        y = cycleRow(g, x, y, w, "Pause between", pauseLabel(AutoPlayConfig.redoPauseMs), ACT_CYCLE_PAUSE);
        y = note(g, x + 2, y, w - 4, "Waits after a solved puzzle before the next game.", DIM) + 4;
        y = section(g, x, y, w, "RUN STATISTICS");
        int lines = 8;
        roundRect(g, x, y, w, 15 + lines * 12, 5, CARD);
        label(g, "AUTO REDO RUNS", x + 5, y + 3, w - 10);
        int ly = y + 14;
        ly = statLine(g, x, ly, w, "Puzzles started", Long.toString(AutoPlayConfig.puzzlesStarted));
        ly = statLine(g, x, ly, w, "Solved", Long.toString(AutoPlayConfig.puzzlesSolved));
        ly = statLine(g, x, ly, w, "Failed", Long.toString(AutoPlayConfig.puzzlesFailed));
        long avg = AutoPlayConfig.puzzlesSolved > 0
                ? AutoPlayConfig.totalSolveMs / AutoPlayConfig.puzzlesSolved : -1L;
        ly = statLine(g, x, ly, w, "Average solve", avg >= 0 ? formatMs(avg) : "-");
        String[] levels = {"Best MINI", "Best EASY", "Best MEDIUM", "Best HARD"};
        for (int i = 0; i < levels.length; i++) {
            long best = i < AutoPlayConfig.bestMs.length ? AutoPlayConfig.bestMs[i] : -1L;
            ly = statLine(g, x, ly, w, levels[i], best >= 0 ? formatMs(best) : "-");
        }
        y += 15 + lines * 12 + 4;
        y = buttonRow(g, x, y, w, "Reset statistics", 0xFF4A1F1F, 0xFFFFB4B4, ACT_RESET_STATS);
        y = note(g, x + 2, y, w - 4, "Clears the run counts and best times above.", DIM) + 4;
        return y;
    }

    private static int drawPrivacy(Gfx g, int x, int y, int w) {
        boolean auto = AutoPlayConfig.enabled;
        boolean priv = ScorePrivacyConfig.blockScores;
        String state;
        int color;
        if (auto) {
            state = "Blocked by Auto Play";
            color = AMBER;
        } else if (priv) {
            state = "Blocked by Score Privacy";
            color = AMBER;
        } else {
            state = "Scores allowed";
            color = GREEN;
        }
        roundRect(g, x, y, w, 30, 5, CARD);
        leftFit(g, state, x + 5, y + 4, w - 10, 0.66F, color);
        note(g, x + 5, y + 14, w - 10, "Best scores, stats, coins and uploads.", MUTED);
        y += 34;
        y = toggleRow(g, x, y, w, "Block scores", priv, ACT_PRIVACY_TOGGLE);
        y = note(g, x + 2, y, w - 4,
                "Blocks best scores, stats, coins and Keybeat uploads in the gated games.", MUTED) + 3;
        y = note(g, x + 2, y, w - 4,
                "Per-game choices are not available. The extension does not edit local scores saved by The Phone Mod.",
                DIM) + 2;
        y = note(g, x + 2, y, w - 4,
                "Online scores cannot be deleted by this extension, because the server has no delete option for it.",
                DIM) + 4;
        return y;
    }

    private static int drawVr(Gfx g, int x, int y, int w) {
        boolean addon = FabricLoader.getInstance().isModLoaded("visor");
        y = note(g, x + 2, y, w - 4, "Visor VR addon: " + (addon ? "detected" : "not detected"), DIM) + 2;
        y = toggleRow(g, x, y, w, "VR phone", PhoneVrConfig.enabled, ACT_VR_ENABLED);
        y = note(g, x + 2, y, w - 4, "OFF hides the 3D phone and ignores summon.", DIM) + 3;
        y = cycleRow(g, x, y, w, "Holding hand",
                PhoneVrConfig.hand == PhoneVrConfig.HandSide.LEFT ? "Left" : "Right", ACT_VR_HAND);
        y = sliderRow(g, x, y, w, "Phone scale", "x", SL_VR_SCALE);
        y = section(g, x, y, w, "HOLDING POSITION");
        y = sliderRow(g, x, y, w, "Position X", "", SL_GRIP_X);
        y = sliderRow(g, x, y, w, "Position Y", "", SL_GRIP_Y);
        y = sliderRow(g, x, y, w, "Position Z", "", SL_GRIP_Z);
        y = note(g, x + 2, y, w - 4, "Right hand mirrors X by itself.", DIM) + 2;
        y = buttonRow(g, x, y, w, "Reset position", CARD2, WHITE, ACT_VR_RESET_POS);
        y = section(g, x, y, w, "HOLDING ROTATION");
        y = sliderRow(g, x, y, w, "Rotation X", "", SL_ROT_X);
        y = sliderRow(g, x, y, w, "Rotation Y", "", SL_ROT_Y);
        y = sliderRow(g, x, y, w, "Rotation Z", "", SL_ROT_Z);
        y = section(g, x, y, w, "TOUCH AND CONTROLLERS");
        y = toggleRow(g, x, y, w, "Controller ray", PhoneVrConfig.rayInteraction, ACT_VR_RAY);
        y = note(g, x + 2, y, w - 4, "Point and click with the controller ray.", DIM) + 1;
        y = toggleRow(g, x, y, w, "Direct touch", PhoneVrConfig.directInteraction, ACT_VR_DIRECT);
        y = note(g, x + 2, y, w - 4, "Touch the screen with the controller or finger.", DIM) + 1;
        y = toggleRow(g, x, y, w, "Hand tracking", PhoneVrConfig.handTracking, ACT_VR_HANDTRACK);
        y = note(g, x + 2, y, w - 4, "Finger pointer follows your hand.", DIM) + 1;
        y = toggleRow(g, x, y, w, "Haptics", PhoneVrConfig.haptics, ACT_VR_HAPTICS);
        y = note(g, x + 2, y, w - 4, "Short vibration feedback on interactions.", DIM) + 2;
        y = sliderRow(g, x, y, w, "Sensitivity", "", SL_SENSITIVITY);
        y = section(g, x, y, w, "VR PERFORMANCE");
        y = toggleRow(g, x, y, w, "Suspend offhand", PhoneVrConfig.suspendOffhandInventory, ACT_VR_SUSPEND);
        y = note(g, x + 2, y, w - 4, "Hides the offhand inventory while the phone is open.", DIM) + 1;
        y = toggleRow(g, x, y, w, "Show hand", PhoneVrConfig.showHoldingHand, ACT_VR_SHOWHAND);
        y = note(g, x + 2, y, w - 4, "Show your holding hand while the phone is open.", DIM) + 2;
        y = sliderRow(g, x, y, w, "Auto-dim", "", SL_AUTODIM);
        y = cycleRow(g, x, y, w, "Display", PhoneVrConfig.displayBehavior.label, ACT_VR_DISPLAY);
        y = note(g, x + 2, y, w - 4,
                "Stored in config/phonelink-extension/vr.properties. Changes apply at once.", DIM) + 4;
        return y;
    }

    private static int drawAppearance(Gfx g, int x, int y, int w) {
        y = section(g, x, y, w, "FINISH AND CASE");
        y = cycleRow(g, x, y, w, "Phone finish", PhoneVrConfig.appearance.label, ACT_VR_APPEARANCE);
        y = cycleRow(g, x, y, w, "Fallback case", PhoneVrConfig.caseStyle.label, ACT_VR_CASE);
        y = note(g, x + 2, y, w - 4, "An equipped Style case replaces the fallback case.", DIM) + 3;
        y = section(g, x, y, w, "SCREEN");
        y = sliderRow(g, x, y, w, "Brightness", "", SL_BRIGHTNESS);
        y = cycleRow(g, x, y, w, "Display", PhoneVrConfig.displayBehavior.label, ACT_VR_DISPLAY);
        y = note(g, x + 2, y, w - 4,
                "The VR phone uses this finish, case and brightness. Auto-dim is in VR Settings.", DIM) + 3;
        y = note(g, x + 2, y, w - 4,
                "Summon and put-away animation settings are not present: the Summon Animations feature was removed from the extension.",
                DIM) + 4;
        return y;
    }

    private static int drawNavigator(Gfx g, int x, int y, int w) {
        y = sliderRow(g, x, y, w, "Arrival radius", "", SL_NAV_RADIUS);
        y = toggleRow(g, x, y, w, "Arrival sound", NavigatorConfig.soundOn, ACT_NAV_SOUND);
        y = note(g, x + 2, y, w - 4, "Play a sound when you reach a waypoint.", DIM) + 1;
        y = toggleRow(g, x, y, w, "Stop on arrival", NavigatorConfig.autoStop, ACT_NAV_AUTOSTOP);
        y = note(g, x + 2, y, w - 4, "End navigation at the target.", DIM) + 1;
        y = toggleRow(g, x, y, w, "Mini compass", NavigatorConfig.miniCompass, ACT_NAV_MINICOMPASS);
        y = note(g, x + 2, y, w - 4, "Show the small compass on the Navigator main screen.", DIM) + 3;
        y = note(g, x + 2, y, w - 4,
                "Stored in config/phonelink-extension/navigator/settings.properties. Changes apply at once.",
                DIM) + 2;
        y = note(g, x + 2, y, w - 4,
                "Waypoints, sorting, backups and the converter stay in the Navigator app. Coordinate display, compass style and distance unit choices are not implemented.",
                DIM) + 4;
        return y;
    }

    private static int pageRow(Gfx g, int x, int y, int w, String title, String desc, int color,
                               String glyph, int targetPage) {
        roundRect(g, x, y, w, 29, 5, CARD);
        roundRect(g, x + 4, y + 7, 15, 15, 4, color);
        centerFit(g, glyph, x + 11, y + 10, 12, 0.72F, WHITE);
        leftFit(g, title, x + 23, y + 4, w - 38, 0.78F, WHITE);
        leftFit(g, desc, x + 23, y + 15, w - 38, 0.56F, MUTED);
        g.textScaled("›", x + w - 11, y + 9, 0.85F, MUTED);
        addHitClipped(ACT_PAGE_BASE + targetPage, x, y, x + w, y + 29);
        return y + 32;
    }

    private static int section(Gfx g, int x, int y, int w, String title) {
        label(g, title, x + 2, y, w - 4);
        return y + 10;
    }

    private static int toggleRow(Gfx g, int x, int y, int w, String title, boolean on, int code) {
        roundRect(g, x, y, w, 20, 5, CARD);
        leftFit(g, title, x + 5, y + 5, w - 48, 0.78F, WHITE);
        String state = on ? "ON" : "OFF";
        g.textScaled(state, x + w - 5 - tw(state) * 0.68F, y + 5, 0.68F, on ? GREEN : MUTED);
        addHitClipped(code, x, y, x + w, y + 20);
        return y + 23;
    }

    private static int cycleRow(Gfx g, int x, int y, int w, String title, String value, int code) {
        roundRect(g, x, y, w, 20, 5, CARD);
        int room = Math.max(24, w - 48);
        float sc = Math.min(0.66F, (float) room / Math.max(1, tw(value)));
        sc = Math.max(0.5F, sc);
        String shown = ellipsize(value, (int) (room / sc));
        leftFit(g, title, x + 5, y + 5, w - 12 - (int) (tw(shown) * sc), 0.78F, WHITE);
        g.textScaled(shown, x + w - 5 - tw(shown) * sc, y + 5, sc, BLUE);
        addHitClipped(code, x, y, x + w, y + 20);
        return y + 23;
    }

    private static int sliderRow(Gfx g, int x, int y, int w, String title, String unit, int sid) {
        double min = sliderMin(sid);
        double max = sliderMax(sid);
        double val = sliderValue(sid);
        float frac = (float) clamp((val - min) / Math.max(1e-9, max - min), 0.0, 1.0);
        String valueText = sliderText(sid);
        roundRect(g, x, y, w, 34, 5, CARD);
        leftFit(g, title, x + 5, y + 4, w - 58, 0.74F, WHITE);
        int room = Math.max(24, (int) (w * 0.45F));
        float sc = Math.min(0.66F, (float) room / Math.max(1, tw(valueText)));
        sc = Math.max(0.5F, sc);
        String shown = ellipsize(valueText, (int) (room / sc));
        g.textScaled(shown, x + w - 5 - tw(shown) * sc, y + 4, sc, BLUE);
        int bx1 = x + 20;
        int bx2 = x + w - 20;
        int ty = y + 22;
        int px = bx1 + (int) Math.round((bx2 - bx1 - 1) * frac);
        roundRect(g, bx1, ty, bx2 - bx1, 4, 2, 0xFF2A2A32);
        if (px > bx1 + 1) {
            roundRect(g, bx1, ty, px - bx1, 4, 2, BLUE);
        }
        circle(g, px, ty + 2, 3, WHITE);
        roundRect(g, x + 4, y + 15, 15, 16, 4, CARD2);
        centerFit(g, "-", x + 11, y + 19, 11, 0.78F, WHITE);
        roundRect(g, x + w - 19, y + 15, 15, 16, 4, CARD2);
        centerFit(g, "+", x + w - 11, y + 19, 11, 0.78F, WHITE);
        addHitClipped(sid, bx1 - 2, y + 16, bx2 + 2, y + 30);
        addHitClipped(sid + SL_MINUS, x + 4, y + 15, x + 19, y + 31);
        addHitClipped(sid + SL_PLUS, x + w - 19, y + 15, x + w - 4, y + 31);
        return y + 37;
    }

    private static int buttonRow(Gfx g, int x, int y, int w, String text, int bg, int fg, int code) {
        roundRect(g, x, y, w, 19, 5, bg);
        centerFit(g, text, x + w / 2, y + 5, w - 6, 0.74F, fg);
        addHitClipped(code, x, y, x + w, y + 19);
        return y + 22;
    }

    private static int statLine(Gfx g, int x, int y, int w, String label, String value) {
        leftFit(g, label, x + 5, y, w - 62, 0.62F, MUTED);
        int room = Math.max(24, (int) (w * 0.45F));
        float sc = Math.min(0.62F, (float) room / Math.max(1, tw(value)));
        sc = Math.max(0.5F, sc);
        String shown = ellipsize(value, (int) (room / sc));
        g.textScaled(shown, x + w - 5 - tw(shown) * sc, y, sc, WHITE);
        return y + 12;
    }

    private static int note(Gfx g, int x, int y, int w, String text, int color) {
        if (w <= 0) {
            return y;
        }
        float sc = 0.58F;
        List<String> lines = wrap(text, (int) (w / sc), 4);
        int lineH = 8;
        for (String line : lines) {
            leftFit(g, line, x, y, w, sc, color);
            y += lineH;
        }
        return y + 1;
    }

    private static int header(Gfx g, String title) {
        int y = sy + 15;
        g.textScaled("<", sx + 7, y + 2, 0.95F, BLUE);
        addHit(ACT_BACK, sx, y - 1, sx + 20, y + 15);
        int room = sw - 25;
        int cx = sx + 21 + room / 2;
        centerFit(g, "§l" + title, cx, y + 2, room, 0.85F, WHITE);
        g.fill(sx, y + 15, sx + sw, y + 16, LINE);
        return y + 16;
    }

    private static void drawConfirm(Gfx g) {
        g.fill(sx, sy + 14, sx + sw, sy + sh - 9, 0xB0000000);
        int w = Math.min(sw - 16, 132);
        int h = 78;
        int x = sx + (sw - w) / 2;
        int y = sy + (sh - h) / 2 - 8;
        roundRect(g, x, y, w, h, 7, 0xFF22222B);
        centerFit(g, "Reset statistics?", x + w / 2, y + 7, w - 12, 0.72F, WHITE);
        String[] lines = wrap("Clear Auto Redo run counts and best times? This cannot be undone.",
                (int) ((w - 12) / 0.52F), 3).toArray(new String[0]);
        float ty = y + 21;
        for (String line : lines) {
            centerFit(g, line, x + w / 2, Math.round(ty), w - 12, 0.52F, MUTED);
            ty += 8;
        }
        int bw = (w - 18) / 2;
        roundRect(g, x + 6, y + h - 23, bw, 17, 5, CARD2);
        centerFit(g, "Cancel", x + 6 + bw / 2, y + h - 19, bw - 4, 0.62F, WHITE);
        addHit(ACT_CANCEL_DIALOG, x + 6, y + h - 23, x + 6 + bw, y + h - 6);
        roundRect(g, x + 12 + bw, y + h - 23, bw, 17, 5, RED);
        centerFit(g, "Reset", x + 12 + bw + bw / 2, y + h - 19, bw - 4, 0.62F, WHITE);
        addHit(ACT_CONFIRM_RESET, x + 12 + bw, y + h - 23, x + 12 + bw * 2, y + h - 6);
    }

    // ------------------------------------------------------------------ actions

    private static void handle(int code, double mx) {
        if (code == ACT_BACK) {
            back();
            return;
        }
        if (code == ACT_SCROLL_UP) {
            scroll = Math.max(0, scroll - 44);
            return;
        }
        if (code == ACT_SCROLL_DOWN) {
            scroll = Math.min(scrollMax, scroll + 44);
            return;
        }
        if (code >= ACT_PAGE_BASE && code < ACT_PAGE_BASE + PAGE_COUNT) {
            openPage(code - ACT_PAGE_BASE);
            return;
        }
        if (code >= SL_CHESS_THINK && code <= SL_LAST) {
            double bx1 = sx + 24;
            double bx2 = sx + sw - 24;
            double f = clamp((mx - bx1) / Math.max(1.0, bx2 - bx1), 0.0, 1.0);
            double min = sliderMin(code);
            double max = sliderMax(code);
            double step = sliderStep(code);
            double raw = min + f * (max - min);
            double val = min + Math.round((raw - min) / step) * step;
            setSliderValue(code, round(val));
            return;
        }
        if (code >= SL_CHESS_THINK + SL_MINUS && code <= SL_LAST + SL_MINUS
                || code >= SL_CHESS_THINK + SL_PLUS && code <= SL_LAST + SL_PLUS) {
            boolean plus = code >= SL_CHESS_THINK + SL_PLUS;
            int sid = code - (plus ? SL_PLUS : SL_MINUS);
            if (sid < SL_CHESS_THINK || sid > SL_LAST) {
                return;
            }
            double min = sliderMin(sid);
            double max = sliderMax(sid);
            double step = sliderStep(sid);
            double cur = sliderValue(sid);
            double next = round(clamp(cur + (plus ? step : -step), min, max));
            next = min + Math.round((next - min) / step) * step;
            setSliderValue(sid, round(clamp(next, min, max)));
            return;
        }
        switch (code) {
            case ACT_TOGGLE_AUTO -> AutoPlay.toggle();
            case ACT_TOGGLE_REDO -> AutoPlay.toggleAutoRedo();
            case ACT_CYCLE_PAUSE -> AutoPlay.cycleRedoPause();
            case ACT_RESET_STATS -> confirmKind = 1;
            case ACT_CANCEL_DIALOG -> confirmKind = 0;
            case ACT_PRIVACY_TOGGLE -> {
                ScorePrivacyConfig.blockScores = !ScorePrivacyConfig.blockScores;
                ScorePrivacyConfig.save();
                toast("Score Privacy " + (ScorePrivacyConfig.blockScores ? "ON" : "OFF"));
            }
            case ACT_VR_ENABLED -> {
                PhoneVrConfig.enabled = !PhoneVrConfig.enabled;
                PhoneVrConfig.save();
                toast("VR phone " + (PhoneVrConfig.enabled ? "ON" : "OFF"));
            }
            case ACT_VR_HAND -> {
                PhoneVrConfig.hand = PhoneVrConfig.hand.opposite();
                PhoneVrConfig.save();
                toast("Holding hand: " + (PhoneVrConfig.hand == PhoneVrConfig.HandSide.LEFT ? "Left" : "Right"));
            }
            case ACT_VR_RESET_POS -> {
                PhoneVrConfig.resetPosition();
                toast("Holding position reset");
            }
            case ACT_VR_RAY -> setVrSwitch(ACT_VR_RAY, "Controller ray");
            case ACT_VR_DIRECT -> setVrSwitch(ACT_VR_DIRECT, "Direct touch");
            case ACT_VR_HANDTRACK -> setVrSwitch(ACT_VR_HANDTRACK, "Hand tracking");
            case ACT_VR_HAPTICS -> setVrSwitch(ACT_VR_HAPTICS, "Haptics");
            case ACT_VR_SUSPEND -> setVrSwitch(ACT_VR_SUSPEND, "Suspend offhand");
            case ACT_VR_SHOWHAND -> setVrSwitch(ACT_VR_SHOWHAND, "Show hand");
            case ACT_VR_DISPLAY -> {
                PhoneVrConfig.DisplayBehavior[] vals = PhoneVrConfig.DisplayBehavior.values();
                PhoneVrConfig.displayBehavior = vals[(PhoneVrConfig.displayBehavior.ordinal() + 1) % vals.length];
                PhoneVrConfig.save();
            }
            case ACT_VR_APPEARANCE -> {
                PhoneVrConfig.PhoneAppearance[] vals = PhoneVrConfig.PhoneAppearance.values();
                PhoneVrConfig.appearance = vals[(PhoneVrConfig.appearance.ordinal() + 1) % vals.length];
                PhoneVrConfig.save();
            }
            case ACT_VR_CASE -> {
                PhoneVrConfig.CaseStyle[] vals = PhoneVrConfig.CaseStyle.values();
                PhoneVrConfig.caseStyle = vals[(PhoneVrConfig.caseStyle.ordinal() + 1) % vals.length];
                PhoneVrConfig.save();
            }
            case ACT_NAV_SOUND -> {
                NavigatorConfig.soundOn = !NavigatorConfig.soundOn;
                NavigatorManager.saveSettings();
            }
            case ACT_NAV_AUTOSTOP -> {
                NavigatorConfig.autoStop = !NavigatorConfig.autoStop;
                NavigatorManager.saveSettings();
            }
            case ACT_NAV_MINICOMPASS -> {
                NavigatorConfig.miniCompass = !NavigatorConfig.miniCompass;
                NavigatorManager.saveSettings();
            }
            default -> {
            }
        }
    }

    private static void setVrSwitch(int code, String title) {
        boolean on;
        if (code == ACT_VR_RAY) {
            PhoneVrConfig.rayInteraction = !PhoneVrConfig.rayInteraction;
            on = PhoneVrConfig.rayInteraction;
        } else if (code == ACT_VR_DIRECT) {
            PhoneVrConfig.directInteraction = !PhoneVrConfig.directInteraction;
            on = PhoneVrConfig.directInteraction;
        } else if (code == ACT_VR_HANDTRACK) {
            PhoneVrConfig.handTracking = !PhoneVrConfig.handTracking;
            on = PhoneVrConfig.handTracking;
        } else if (code == ACT_VR_HAPTICS) {
            PhoneVrConfig.haptics = !PhoneVrConfig.haptics;
            on = PhoneVrConfig.haptics;
        } else if (code == ACT_VR_SUSPEND) {
            PhoneVrConfig.suspendOffhandInventory = !PhoneVrConfig.suspendOffhandInventory;
            on = PhoneVrConfig.suspendOffhandInventory;
        } else {
            PhoneVrConfig.showHoldingHand = !PhoneVrConfig.showHoldingHand;
            on = PhoneVrConfig.showHoldingHand;
        }
        PhoneVrConfig.save();
        toast(title + " " + (on ? "ON" : "OFF"));
    }

    private static void resetStats() {
        AutoPlayConfig.puzzlesStarted = 0L;
        AutoPlayConfig.puzzlesSolved = 0L;
        AutoPlayConfig.puzzlesFailed = 0L;
        AutoPlayConfig.totalSolveMs = 0L;
        Arrays.fill(AutoPlayConfig.bestMs, -1L);
        AutoPlayConfig.save();
        toast("Auto Redo statistics reset");
    }

    // ------------------------------------------------------------------ slider specs

    private static double sliderMin(int sid) {
        return switch (sid) {
            case SL_CHESS_THINK -> 100.0;
            case SL_CHESS_DEPTH -> 4.0;
            case SL_KEYBEAT_RATE -> 1.0;
            case SL_ADDALL -> 1.0;
            case SL_VR_SCALE -> 0.5;
            case SL_GRIP_X, SL_GRIP_Y, SL_GRIP_Z -> -0.10;
            case SL_ROT_X, SL_ROT_Y, SL_ROT_Z -> -90.0;
            case SL_SENSITIVITY -> 0.4;
            case SL_AUTODIM -> 0.0;
            case SL_BRIGHTNESS -> 0.25;
            case SL_NAV_RADIUS -> 1.0;
            default -> 0.0;
        };
    }

    private static double sliderMax(int sid) {
        return switch (sid) {
            case SL_CHESS_THINK -> 5000.0;
            case SL_CHESS_DEPTH -> 30.0;
            case SL_KEYBEAT_RATE -> 100.0;
            case SL_ADDALL -> 200.0;
            case SL_VR_SCALE -> 3.0;
            case SL_GRIP_X, SL_GRIP_Y, SL_GRIP_Z -> 0.10;
            case SL_ROT_X, SL_ROT_Y, SL_ROT_Z -> 90.0;
            case SL_SENSITIVITY -> 2.5;
            case SL_AUTODIM -> 120.0;
            case SL_BRIGHTNESS -> 1.0;
            case SL_NAV_RADIUS -> 64.0;
            default -> 1.0;
        };
    }

    private static double sliderStep(int sid) {
        return switch (sid) {
            case SL_CHESS_THINK -> 50.0;
            case SL_CHESS_DEPTH, SL_KEYBEAT_RATE, SL_ADDALL -> 1.0;
            case SL_VR_SCALE, SL_BRIGHTNESS -> 0.05;
            case SL_GRIP_X, SL_GRIP_Y, SL_GRIP_Z -> 0.005;
            case SL_ROT_X, SL_ROT_Y, SL_ROT_Z, SL_NAV_RADIUS -> 1.0;
            case SL_SENSITIVITY -> 0.1;
            case SL_AUTODIM -> 5.0;
            default -> 1.0;
        };
    }

    private static double sliderValue(int sid) {
        return switch (sid) {
            case SL_CHESS_THINK -> AutoPlayConfig.chessThinkMs;
            case SL_CHESS_DEPTH -> AutoPlayConfig.chessDepth;
            case SL_KEYBEAT_RATE -> AutoPlayConfig.rhythmRate;
            case SL_ADDALL -> AutoPlayConfig.addAllLimit;
            case SL_VR_SCALE -> PhoneVrConfig.scale;
            case SL_GRIP_X -> PhoneVrConfig.gripOffsetX;
            case SL_GRIP_Y -> PhoneVrConfig.gripOffsetY;
            case SL_GRIP_Z -> PhoneVrConfig.gripOffsetZ;
            case SL_ROT_X -> PhoneVrConfig.gripRotX;
            case SL_ROT_Y -> PhoneVrConfig.gripRotY;
            case SL_ROT_Z -> PhoneVrConfig.gripRotZ;
            case SL_SENSITIVITY -> PhoneVrConfig.sensitivity;
            case SL_AUTODIM -> PhoneVrConfig.autoDimSeconds;
            case SL_BRIGHTNESS -> PhoneVrConfig.brightness;
            case SL_NAV_RADIUS -> NavigatorConfig.arrivalRadius;
            default -> 0.0;
        };
    }

    private static String sliderText(int sid) {
        double v = sliderValue(sid);
        return switch (sid) {
            case SL_CHESS_THINK -> Math.round(v) + " ms";
            case SL_CHESS_DEPTH -> Integer.toString((int) Math.round(v));
            case SL_KEYBEAT_RATE -> Math.round(v) + "x";
            case SL_ADDALL -> Integer.toString((int) Math.round(v));
            case SL_VR_SCALE -> String.format(Locale.ROOT, "%.2f", v);
            case SL_GRIP_X, SL_GRIP_Y, SL_GRIP_Z -> String.format(Locale.ROOT, "%+.3f", v);
            case SL_ROT_X, SL_ROT_Y, SL_ROT_Z -> Math.round(v) + "°";
            case SL_SENSITIVITY -> String.format(Locale.ROOT, "%.1f", v);
            case SL_AUTODIM -> v <= 0.0 ? "Off" : Math.round(v) + " s";
            case SL_BRIGHTNESS -> Math.round(v * 100.0) + "%";
            case SL_NAV_RADIUS -> Math.round(v) + " blocks";
            default -> "";
        };
    }

    static void setSliderValue(int sid, double v) {
        switch (sid) {
            case SL_CHESS_THINK -> {
                AutoPlayConfig.chessThinkMs = (int) Math.round(clamp(v, 100.0, 5000.0));
                AutoPlayConfig.save();
            }
            case SL_CHESS_DEPTH -> {
                AutoPlayConfig.chessDepth = (int) Math.round(clamp(v, 4.0, 30.0));
                AutoPlayConfig.save();
            }
            case SL_KEYBEAT_RATE -> {
                AutoPlayConfig.rhythmRate = AutoPlay.clampRhythmRate((int) Math.round(v));
                AutoPlayConfig.save();
            }
            case SL_ADDALL -> {
                AutoPlayConfig.addAllLimit = (int) Math.round(clamp(v, 1.0, 200.0));
                AutoPlayConfig.save();
            }
            case SL_VR_SCALE -> {
                PhoneVrConfig.scale = (float) round(clamp(v, 0.5, 3.0));
                PhoneVrConfig.save();
            }
            case SL_GRIP_X -> {
                PhoneVrConfig.gripOffsetX = (float) round(clamp(v, -0.10, 0.10));
                PhoneVrConfig.save();
            }
            case SL_GRIP_Y -> {
                PhoneVrConfig.gripOffsetY = (float) round(clamp(v, -0.10, 0.10));
                PhoneVrConfig.save();
            }
            case SL_GRIP_Z -> {
                PhoneVrConfig.gripOffsetZ = (float) round(clamp(v, -0.10, 0.10));
                PhoneVrConfig.save();
            }
            case SL_ROT_X -> {
                PhoneVrConfig.gripRotX = (float) round(clamp(v, -90.0, 90.0));
                PhoneVrConfig.save();
            }
            case SL_ROT_Y -> {
                PhoneVrConfig.gripRotY = (float) round(clamp(v, -90.0, 90.0));
                PhoneVrConfig.save();
            }
            case SL_ROT_Z -> {
                PhoneVrConfig.gripRotZ = (float) round(clamp(v, -90.0, 90.0));
                PhoneVrConfig.save();
            }
            case SL_SENSITIVITY -> {
                PhoneVrConfig.sensitivity = (float) round(clamp(v, 0.4, 2.5));
                PhoneVrConfig.save();
            }
            case SL_AUTODIM -> {
                PhoneVrConfig.autoDimSeconds = (int) Math.round(clamp(v, 0.0, 120.0));
                PhoneVrConfig.save();
            }
            case SL_BRIGHTNESS -> {
                PhoneVrConfig.brightness = (float) round(clamp(v, 0.25, 1.0));
                PhoneVrConfig.save();
            }
            case SL_NAV_RADIUS -> {
                NavigatorConfig.arrivalRadius = NavigatorConfig.clampRadius((int) Math.round(v));
                NavigatorManager.saveSettings();
            }
            default -> {
            }
        }
    }

    // ------------------------------------------------------------------ shared helpers

    private static void beginScroll(Gfx g, int headerBottom) {
        if (scroll < 0) {
            scroll = 0;
        }
        if (scroll > scrollMax) {
            scroll = scrollMax;
        }
        viewTop = headerBottom + 3;
        int contentLimit = sy + sh - 10;
        viewBottom = contentLimit - SCROLL_ROW - 1;
        clipped = true;
        g.scissor(sx, viewTop, sx + sw, viewBottom);
    }

    private static void endScroll(Gfx g, int y) {
        g.endScissor();
        clipped = false;
        int viewHeight = Math.max(1, viewBottom - viewTop);
        int contentHeight = y + scroll - viewTop;
        scrollMax = Math.max(0, contentHeight - viewHeight);
        if (scroll > scrollMax) {
            scroll = scrollMax;
        }
        if (scrollMax > 0) {
            drawScrollButtons(g);
        } else if (page == PAGE_ROOT) {
            label(g, "EXTENSION SETTINGS", sx + 6, viewBottom + 2, sw - 12);
        }
    }

    private static void drawScrollButtons(Gfx g) {
        int y = viewBottom + 2;
        int h = SCROLL_ROW - 2;
        int w = (sw - 14) / 2;
        boolean up = scroll > 0;
        boolean down = scroll < scrollMax;
        roundRect(g, sx + 4, y, w, h, 4, up ? BLUE : CARD2);
        centerFit(g, "Up", sx + 4 + w / 2, y + 2, w - 4, 0.6F, up ? WHITE : DIM);
        addHit(ACT_SCROLL_UP, sx + 4, y, sx + 4 + w, y + h);
        roundRect(g, sx + sw - 4 - w, y, w, h, 4, down ? BLUE : CARD2);
        centerFit(g, "Down", sx + sw - 4 - w / 2, y + 2, w - 4, 0.6F, down ? WHITE : DIM);
        addHit(ACT_SCROLL_DOWN, sx + sw - 4 - w, y, sx + sw - 4, y + h);
    }

    private static void addHit(int code, int x1, int y1, int x2, int y2) {
        if (hitCount >= MAX_HITS || x2 <= x1 || y2 <= y1) {
            return;
        }
        HX1[hitCount] = x1;
        HY1[hitCount] = y1;
        HX2[hitCount] = x2;
        HY2[hitCount] = y2;
        HCODE[hitCount] = code;
        hitCount++;
    }

    private static void addHitClipped(int code, int x1, int y1, int x2, int y2) {
        if (!clipped) {
            addHit(code, x1, y1, x2, y2);
            return;
        }
        if (y2 <= viewTop || y1 >= viewBottom || x2 <= sx || x1 >= sx + sw) {
            return;
        }
        addHit(code, Math.max(sx, x1), Math.max(viewTop, y1), Math.min(sx + sw, x2), Math.min(viewBottom, y2));
    }

    private static String pauseLabel(int ms) {
        if (ms <= 0) {
            return "0 ms";
        }
        if (ms % 1000 == 0) {
            return (ms / 1000) + " s";
        }
        return ms + " ms";
    }

    private static String formatMs(long ms) {
        if (ms < 1000L) {
            return ms + "ms";
        }
        return String.format(Locale.ROOT, "%.1fs", ms / 1000.0);
    }

    private static void toast(String text) {
        try {
            if (ThePhoneMod.ui() != null) {
                ThePhoneMod.ui().toast(text);
            }
        } catch (Throwable ignored) {
        }
    }

    private static double round(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }

    private static int tw(String s) {
        return s == null ? 0 : PhoneFonts.get().width(s);
    }

    private static String ellipsize(String s, int maxW) {
        if (s == null || maxW <= 0) {
            return "";
        }
        if (tw(s) <= maxW) {
            return s;
        }
        String dots = "...";
        int room = maxW - tw(dots);
        if (room <= 0) {
            return "";
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (tw(b.toString() + c) > room) {
                break;
            }
            b.append(c);
        }
        return b + dots;
    }

    private static void centerFit(Gfx g, String s, int cx, int y, int maxW, float maxScale, int color) {
        if (s == null || s.isEmpty() || maxW <= 0) {
            return;
        }
        int w = tw(s);
        float sc = Math.min(maxScale, (float) maxW / Math.max(1, w));
        String shown = s;
        if (sc < 0.5F) {
            sc = 0.5F;
            shown = ellipsize(s, (int) (maxW / sc));
        }
        g.textScaled(shown, cx - tw(shown) * sc / 2.0F, y, sc, color);
    }

    private static void leftFit(Gfx g, String s, int x, int y, int maxW, float maxScale, int color) {
        if (s == null || s.isEmpty() || maxW <= 0) {
            return;
        }
        int w = tw(s);
        float sc = Math.min(maxScale, (float) maxW / Math.max(1, w));
        String shown = s;
        if (sc < 0.5F) {
            sc = 0.5F;
            shown = ellipsize(s, (int) (maxW / sc));
        }
        g.textScaled(shown, x, y, sc, color);
    }

    private static void label(Gfx g, String s, int x, int y, int maxW) {
        leftFit(g, s, x, y, maxW, 0.58F, MUTED);
    }

    private static void roundRect(Gfx g, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0) {
            return;
        }
        int rr = Math.min(r, Math.min(w, h) / 2);
        if (rr <= 0) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        g.fill(x, y + rr, x + w, y + h - rr, color);
        for (int i = 0; i < rr; i++) {
            double dy = rr - i - 0.5;
            int inset = (int) Math.round(rr - Math.sqrt(Math.max(0.0, rr * rr - dy * dy)));
            g.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
            g.fill(x + inset, y + h - 1 - i, x + w - inset, y + h - i, color);
        }
    }

    private static void circle(Gfx g, int cx, int cy, int r, int color) {
        if (r <= 0) {
            return;
        }
        int r2 = r * r;
        for (int dy = -r; dy <= r; dy++) {
            int span = (int) Math.sqrt(Math.max(0, r2 - dy * dy));
            g.fill(cx - span, cy + dy, cx + span + 1, cy + dy + 1, color);
        }
    }

    private static List<String> wrap(String text, int maxWidth, int maxLines) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            return out;
        }
        String[] words = text.split("\\s+");
        StringBuilder line = new StringBuilder();
        for (String word : words) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (tw(candidate) <= maxWidth) {
                line.setLength(0);
                line.append(candidate);
                continue;
            }
            if (line.length() > 0) {
                out.add(line.toString());
                line.setLength(0);
                if (out.size() >= maxLines) {
                    break;
                }
            }
            line.append(word);
        }
        if (line.length() > 0 && out.size() < maxLines) {
            out.add(line.toString());
        }
        return out;
    }
}
