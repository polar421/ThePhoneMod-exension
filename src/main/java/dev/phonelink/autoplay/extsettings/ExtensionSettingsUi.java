package dev.phonelink.autoplay.extsettings;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.AutoPlayConfig;
import dev.phonelink.autoplay.DebugLog;
import dev.phonelink.autoplay.ScorePrivacyConfig;
import dev.phonelink.autoplay.nav.NavigatorConfig;
import dev.phonelink.autoplay.nav.NavigatorManager;
import dev.phonelink.autoplay.screen.DisplayQuality;
import dev.phonelink.autoplay.vr.PhoneVrConfig;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.compat.PhoneFonts;
import dev.thephonemod.ui.Gfx;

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
    static final int PAGE_NAV = 4;
    static final int PAGE_DEBUG = 5;
    static final int PAGE_DISPLAY = 6;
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
    private static final int ACT_DEBUG_TOGGLE = 17;
    private static final int ACT_DISPLAY_PRESET = 18;
    private static final int ACT_DISPLAY_FILTER = 19;
    private static final int ACT_DISPLAY_AA = 20;
    private static final int ACT_DISPLAY_MODE = 21;
    private static final int ACT_DISPLAY_RESET = 22;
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
    static final int SL_NAV_RADIUS = 504;
    static final int SL_DISPLAY_SCALE = 505;
    static final int SL_DISPLAY_BRIGHTNESS = 506;
    static final int SL_DISPLAY_CUSTOM_W = 507;
    static final int SL_DISPLAY_CUSTOM_H = 508;
    static final int SL_LAST = 508;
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
        DebugLog.log("EXT-SETTINGS", "Extension Settings opened");
    }

    public static void close() {
        if (open) {
            DebugLog.log("EXT-SETTINGS", "Extension Settings closed");
        }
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
        DebugLog.log("EXT-SETTINGS", "Opened page " + target);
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
            DebugLog.log("EXT-SETTINGS", "Back to root page");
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
            case PAGE_NAV -> drawNavigator(g, cx, cy, cw);
            case PAGE_DEBUG -> drawDebug(g, cx, cy, cw);
            case PAGE_DISPLAY -> drawDisplayQuality(g, cx, cy, cw);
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
            case PAGE_NAV -> "Navigator Settings";
            case PAGE_DEBUG -> "Debug Logging";
            case PAGE_DISPLAY -> "Display Quality";
            default -> "Extension Settings";
        };
    }

    private static int drawRoot(Gfx g, int x, int y, int w) {
        y = note(g, x + 2, y, w - 4,
                "Extension settings only. The Phone Mod's own settings stay in their pages.",
                MUTED) + 2;
        y = pageRow(g, x, y, w, "Auto Play", "Enable Auto Play and game settings", BLUE, "A", PAGE_AUTO);
        y = pageRow(g, x, y, w, "Auto Redo", "Next game, pause and run stats", GREEN, "R", PAGE_REDO);
        y = pageRow(g, x, y, w, "Score Privacy", "Block scores and uploads", AMBER, "S", PAGE_PRIVACY);
        y = pageRow(g, x, y, w, "Navigator Settings", "Radius, arrival and compass", TEAL, "N", PAGE_NAV);
        y = pageRow(g, x, y, w, "Display Quality", "Resolution, filtering, brightness", ORANGE, "Q", PAGE_DISPLAY);
        y = pageRow(g, x, y, w, "Debug Logging", "Log Phone Mod and extension actions", PURPLE, "D", PAGE_DEBUG);
        y = note(g, x + 2, y + 1, w - 4, "Open a section to edit. Changes save at once.", DIM) + 2;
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

    private static int drawDebug(Gfx g, int x, int y, int w) {
        boolean on = DebugLog.enabled;
        roundRect(g, x, y, w, 30, 5, CARD);
        leftFit(g, "Debug Logging " + (on ? "ON" : "OFF"), x + 5, y + 4, w - 10, 0.68F, on ? GREEN : MUTED);
        note(g, x + 5, y + 14, w - 10,
                on ? "Phone Mod and extension actions are being logged." : "No debug lines are written.", MUTED);
        y += 34;
        y = toggleRow(g, x, y, w, "Debug Logging", on, ACT_DEBUG_TOGGLE);
        y = note(g, x + 2, y, w - 4,
                "Writes logs/" + DebugLog.LOG_FILE_NAME + " and logs/latest.log.", DIM) + 2;
        y = note(g, x + 2, y, w - 4,
                "Logs Phone Mod input, apps, camera, relay, contacts and hand phone actions, plus extension settings, autoplay, Navigator and VR actions.",
                DIM) + 2;
        y = note(g, x + 2, y, w - 4,
                "Also raises the Phone Mod and extension logger levels to TRACE. Turn it off after testing.",
                DIM) + 4;
        return y;
    }

    private static int drawDisplayQuality(Gfx g, int x, int y, int w) {
        y = note(g, x + 2, y, w - 4,
                "Shared flat and VR phone display settings. Changes save at once.", MUTED) + 2;
        y = cycleRow(g, x, y, w, "Resolution",
                DisplayQuality.presetValueLabel(PhoneVrConfig.displayResolution), ACT_DISPLAY_PRESET);
        y = sliderRow(g, x, y, w, "Render scale", "", SL_DISPLAY_SCALE);
        String filter = PhoneVrConfig.displayFilter == null
                ? "" : PhoneVrConfig.displayFilter.label;
        y = cycleRow(g, x, y, w, "Filtering", filter, ACT_DISPLAY_FILTER);
        String aa = PhoneVrConfig.displayAntiAliasing == null
                ? "" : PhoneVrConfig.displayAntiAliasing.label;
        y = cycleRow(g, x, y, w, "Anti-aliasing", aa, ACT_DISPLAY_AA);
        y = sliderRow(g, x, y, w, "Brightness", "", SL_DISPLAY_BRIGHTNESS);
        String mode = PhoneVrConfig.displayResolutionMode == null
                ? "" : PhoneVrConfig.displayResolutionMode.label;
        y = cycleRow(g, x, y, w, "Resolution mode", mode, ACT_DISPLAY_MODE);
        y = section(g, x, y, w, "CUSTOM RESOLUTION");
        y = sliderRow(g, x, y, w, "Custom width", "", SL_DISPLAY_CUSTOM_W);
        y = sliderRow(g, x, y, w, "Custom height", "", SL_DISPLAY_CUSTOM_H);
        int[] target = DisplayQuality.effectiveTarget();
        y = note(g, x + 2, y, w - 4,
                "Target: " + target[0] + " x " + target[1] + " (1:2 aspect).", DIM) + 1;
        y = note(g, x + 2, y, w - 4,
                "Custom sizes adjust to the phone's 1:2 aspect. Set Resolution to Custom to use them.",
                DIM) + 2;
        y = buttonRow(g, x, y, w, "Reset display defaults", CARD2, WHITE, ACT_DISPLAY_RESET);
        y = note(g, x + 2, y, w - 4,
                "Saved in config/phonelink-extension/vr.properties and shared by flat and VR mode.",
                DIM) + 2;
        return y;
    }

    private static int pageRow(Gfx g, int x, int y, int w, String title, String desc, int color,
                               String glyph, int targetPage) {
        roundRect(g, x, y, w, 22, 5, CARD);
        roundRect(g, x + 4, y + 4, 13, 13, 4, color);
        centerFit(g, glyph, x + 10, y + 7, 11, 0.66F, WHITE);
        leftFit(g, title, x + 22, y + 2, w - 36, 0.72F, WHITE);
        leftFit(g, desc, x + 22, y + 12, w - 36, 0.52F, MUTED);
        g.textScaled("›", x + w - 11, y + 6, 0.72F, MUTED);
        addHitClipped(ACT_PAGE_BASE + targetPage, x, y, x + w, y + 22);
        return y + 24;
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
            case ACT_RESET_STATS -> {
                DebugLog.log("EXT-SETTINGS", "Reset statistics confirmation opened");
                confirmKind = 1;
            }
            case ACT_CANCEL_DIALOG -> confirmKind = 0;
            case ACT_PRIVACY_TOGGLE -> {
                ScorePrivacyConfig.blockScores = !ScorePrivacyConfig.blockScores;
                ScorePrivacyConfig.save();
                DebugLog.log("EXT-SETTINGS", "Score Privacy " + (ScorePrivacyConfig.blockScores ? "ON" : "OFF"));
                toast("Score Privacy " + (ScorePrivacyConfig.blockScores ? "ON" : "OFF"));
            }
            case ACT_DEBUG_TOGGLE -> {
                DebugLog.toggle();
                toast("Debug Logging " + (DebugLog.enabled ? "ON" : "OFF"));
            }
            case ACT_NAV_SOUND -> {
                NavigatorConfig.soundOn = !NavigatorConfig.soundOn;
                NavigatorManager.saveSettings();
                DebugLog.log("EXT-SETTINGS", "Navigator arrival sound " + (NavigatorConfig.soundOn ? "ON" : "OFF"));
            }
            case ACT_NAV_AUTOSTOP -> {
                NavigatorConfig.autoStop = !NavigatorConfig.autoStop;
                NavigatorManager.saveSettings();
                DebugLog.log("EXT-SETTINGS", "Navigator stop on arrival " + (NavigatorConfig.autoStop ? "ON" : "OFF"));
            }
            case ACT_NAV_MINICOMPASS -> {
                NavigatorConfig.miniCompass = !NavigatorConfig.miniCompass;
                NavigatorManager.saveSettings();
                DebugLog.log("EXT-SETTINGS", "Navigator mini compass " + (NavigatorConfig.miniCompass ? "ON" : "OFF"));
            }
            case ACT_DISPLAY_PRESET -> cycleDisplayPreset();
            case ACT_DISPLAY_FILTER -> {
                PhoneVrConfig.DisplayFilter[] values = PhoneVrConfig.DisplayFilter.values();
                int next = ((PhoneVrConfig.displayFilter == null ? 0
                        : PhoneVrConfig.displayFilter.ordinal()) + 1) % values.length;
                PhoneVrConfig.displayFilter = values[next];
                PhoneVrConfig.save();
                DebugLog.log("EXT-SETTINGS", "Display filter " + PhoneVrConfig.displayFilter);
            }
            case ACT_DISPLAY_AA -> {
                PhoneVrConfig.DisplayAntiAliasing[] values = PhoneVrConfig.DisplayAntiAliasing.values();
                int next = ((PhoneVrConfig.displayAntiAliasing == null ? 0
                        : PhoneVrConfig.displayAntiAliasing.ordinal()) + 1) % values.length;
                PhoneVrConfig.displayAntiAliasing = values[next];
                PhoneVrConfig.save();
                DebugLog.log("EXT-SETTINGS", "Display anti-aliasing " + PhoneVrConfig.displayAntiAliasing);
            }
            case ACT_DISPLAY_MODE -> {
                PhoneVrConfig.DisplayResolutionMode[] values = PhoneVrConfig.DisplayResolutionMode.values();
                int next = ((PhoneVrConfig.displayResolutionMode == null ? 0
                        : PhoneVrConfig.displayResolutionMode.ordinal()) + 1) % values.length;
                PhoneVrConfig.displayResolutionMode = values[next];
                PhoneVrConfig.save();
                DebugLog.log("EXT-SETTINGS", "Display resolution mode " + PhoneVrConfig.displayResolutionMode);
            }
            case ACT_DISPLAY_RESET -> {
                PhoneVrConfig.resetDisplayDefaults();
                PhoneVrConfig.save();
                toast("Display defaults restored");
            }
            default -> {
            }
        }
    }

    private static void cycleDisplayPreset() {
        PhoneVrConfig.DisplayResolution[] values = PhoneVrConfig.DisplayResolution.values();
        int next = ((PhoneVrConfig.displayResolution == null ? 0
                : PhoneVrConfig.displayResolution.ordinal()) + 1) % values.length;
        PhoneVrConfig.displayResolution = values[next];
        PhoneVrConfig.save();
        DebugLog.log("EXT-SETTINGS", "Display resolution " + PhoneVrConfig.displayResolution);
        toast("Resolution: " + PhoneVrConfig.displayResolution.label);
    }

    private static void resetStats() {
        DebugLog.log("EXT-SETTINGS", "Auto Redo statistics reset");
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
            case SL_NAV_RADIUS -> 1.0;
            case SL_DISPLAY_SCALE -> 50.0;
            case SL_DISPLAY_BRIGHTNESS -> 25.0;
            case SL_DISPLAY_CUSTOM_W -> 256.0;
            case SL_DISPLAY_CUSTOM_H -> 512.0;
            default -> 0.0;
        };
    }

    private static double sliderMax(int sid) {
        return switch (sid) {
            case SL_CHESS_THINK -> 5000.0;
            case SL_CHESS_DEPTH -> 30.0;
            case SL_KEYBEAT_RATE -> 100.0;
            case SL_ADDALL -> 200.0;
            case SL_NAV_RADIUS -> 64.0;
            case SL_DISPLAY_SCALE -> 200.0;
            case SL_DISPLAY_BRIGHTNESS -> 100.0;
            case SL_DISPLAY_CUSTOM_W -> 1280.0;
            case SL_DISPLAY_CUSTOM_H -> 2560.0;
            default -> 1.0;
        };
    }

    private static double sliderStep(int sid) {
        return switch (sid) {
            case SL_CHESS_THINK -> 50.0;
            case SL_CHESS_DEPTH, SL_KEYBEAT_RATE, SL_ADDALL -> 1.0;
            case SL_NAV_RADIUS -> 1.0;
            case SL_DISPLAY_SCALE, SL_DISPLAY_BRIGHTNESS -> 5.0;
            case SL_DISPLAY_CUSTOM_W -> 8.0;
            case SL_DISPLAY_CUSTOM_H -> 16.0;
            default -> 1.0;
        };
    }

    private static double sliderValue(int sid) {
        return switch (sid) {
            case SL_CHESS_THINK -> AutoPlayConfig.chessThinkMs;
            case SL_CHESS_DEPTH -> AutoPlayConfig.chessDepth;
            case SL_KEYBEAT_RATE -> AutoPlayConfig.rhythmRate;
            case SL_ADDALL -> AutoPlayConfig.addAllLimit;
            case SL_NAV_RADIUS -> NavigatorConfig.arrivalRadius;
            case SL_DISPLAY_SCALE -> PhoneVrConfig.displayRenderScale * 100.0;
            case SL_DISPLAY_BRIGHTNESS -> PhoneVrConfig.brightness * 100.0;
            case SL_DISPLAY_CUSTOM_W -> PhoneVrConfig.displayCustomWidth;
            case SL_DISPLAY_CUSTOM_H -> PhoneVrConfig.displayCustomHeight;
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
            case SL_NAV_RADIUS -> Math.round(v) + " blocks";
            case SL_DISPLAY_SCALE, SL_DISPLAY_BRIGHTNESS -> Math.round(v) + "%";
            case SL_DISPLAY_CUSTOM_W, SL_DISPLAY_CUSTOM_H -> Math.round(v) + " px";
            default -> "";
        };
    }

    static void setSliderValue(int sid, double v) {
        DebugLog.log("EXT-SETTINGS", "Slider " + sid + " set to " + round(v));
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
            case SL_NAV_RADIUS -> {
                NavigatorConfig.arrivalRadius = NavigatorConfig.clampRadius((int) Math.round(v));
                NavigatorManager.saveSettings();
            }
            case SL_DISPLAY_SCALE -> {
                PhoneVrConfig.displayRenderScale = (float) clamp(Math.round(v / 5.0) * 5.0, 50.0, 200.0) / 100.0F;
                PhoneVrConfig.save();
            }
            case SL_DISPLAY_BRIGHTNESS -> {
                PhoneVrConfig.brightness = (float) clamp(Math.round(v / 5.0) * 5.0, 25.0, 100.0) / 100.0F;
                PhoneVrConfig.save();
            }
            case SL_DISPLAY_CUSTOM_W -> {
                PhoneVrConfig.displayCustomWidth = (int) clamp(Math.round(v / 8.0) * 8.0, 256.0, 1280.0);
                PhoneVrConfig.save();
            }
            case SL_DISPLAY_CUSTOM_H -> {
                PhoneVrConfig.displayCustomHeight = (int) clamp(Math.round(v / 16.0) * 16.0, 512.0, 2560.0);
                PhoneVrConfig.save();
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
