package dev.phonelink.autoplay;

import dev.thephonemod.compat.PhoneFonts;
import dev.thephonemod.games.CatGrid;
import dev.thephonemod.ui.Gfx;

import java.util.Locale;

/** Compact Purrzle control and statistics panel. */
public final class PurrzlePanel {
    private static boolean visible;
    private static boolean menuVisible;
    private static boolean expanded;
    private static int cx1;
    private static int cy1;
    private static int cx2;
    private static int cy2;
    private static int tx1;
    private static int ty1;
    private static int tx2;
    private static int ty2;
    private static int ax1;
    private static int ay1;
    private static int ax2;
    private static int ay2;
    private static int rx1;
    private static int ry1;
    private static int rx2;
    private static int ry2;
    private static int px1;
    private static int py1;
    private static int px2;
    private static int py2;

    private PurrzlePanel() {
    }

    public static void reset() {
        visible = false;
        menuVisible = false;
    }

    public static boolean contains(double mx, double my) {
        if (!dev.thephonemod.compat.Compat.phoneOpen()) {
            return false;
        }
        if (menuVisible && inside(mx, my, tx1, ty1, tx2, ty2)) {
            return true;
        }
        if (!visible) {
            return false;
        }
        return inside(mx, my, cx1, cy1, cx2, cy2)
                || inside(mx, my, ax1, ay1, ax2, ay2)
                || inside(mx, my, rx1, ry1, rx2, ry2)
                || inside(mx, my, px1, py1, px2, py2);
    }

    public static boolean click(double mx, double my, int button) {
        if (button != 0 || !dev.thephonemod.compat.Compat.phoneOpen()) {
            return false;
        }
        if (menuVisible && inside(mx, my, tx1, ty1, tx2, ty2)) {
            expanded = !expanded;
            return true;
        }
        if (!visible) {
            return false;
        }
        if (inside(mx, my, ax1, ay1, ax2, ay2)) {
            AutoPlay.toggle();
            return true;
        }
        if (inside(mx, my, rx1, ry1, rx2, ry2)) {
            AutoPlay.toggleAutoRedo();
            return true;
        }
        if (inside(mx, my, px1, py1, px2, py2)) {
            AutoPlay.cycleRedoPause();
            return true;
        }
        return inside(mx, my, cx1, cy1, cx2, cy2);
    }

    public static void draw(Gfx g, int sx, int sy, int sw, int sh, CatGrid p, long nowMs) {
        int x = sx + 4;
        int w = sw - 8;
        int y0;
        if (sh >= 270) {
            y0 = sy + sh - 62;
        } else {
            int mw = 24;
            int mh = 9;
            int mx = sx + sw - mw - 2;
            int my = sy + 16;
            button(g, mx, my, mw, mh, expanded ? "CLOSE" : "MENU",
                    expanded ? -14013902 : (AutoPlay.enabled() ? -13318311 : -13882317));
            tx1 = mx;
            ty1 = my;
            tx2 = mx + mw;
            ty2 = my + mh;
            menuVisible = true;
            if (!expanded) {
                visible = false;
                return;
            }
            y0 = sy + (sh - 26) / 2;
        }

        roundRect(g, x, y0 - 1, w, 25, 4, -14935006);
        cx1 = x;
        cy1 = y0 - 1;
        cx2 = x + w;
        cy2 = y0 + 24;

        int bx = sx + 6;
        int bw = sw - 12;
        int gap = 2;
        int each = (bw - gap * 2) / 3;
        int wPause = bw - gap * 2 - each * 2;
        int btnY = y0 + 1;
        int btnH = 10;
        boolean ap = AutoPlay.enabled();
        boolean ar = AutoPlayConfig.autoRedo;

        button(g, bx, btnY, each, btnH, "AUTO " + (ap ? "ON" : "OFF"), ap ? -13318311 : -13882317);
        ax1 = bx;
        ay1 = btnY;
        ax2 = bx + each;
        ay2 = btnY + btnH;

        int rx = bx + each + gap;
        button(g, rx, btnY, each, btnH, "REDO " + (ar ? "ON" : "OFF"), ar ? -13318311 : -13882317);
        rx1 = rx;
        ry1 = btnY;
        rx2 = rx + each;
        ry2 = btnY + btnH;

        int qx = rx + each + gap;
        button(g, qx, btnY, wPause, btnH, "P " + pauseLabel(AutoPlayConfig.redoPauseMs), -14013902);
        px1 = qx;
        py1 = btnY;
        px2 = qx + wPause;
        py2 = btnY + btnH;

        int cx = sx + sw / 2;
        String level = p == null ? "--" : p.level.label;
        long current = PurrzleAutoPlay.completionTimeMs(p, nowMs);
        long best = -1L;
        if (p != null) {
            int ord = p.level.ordinal();
            if (ord >= 0 && ord < AutoPlayConfig.bestMs.length) {
                best = AutoPlayConfig.bestMs[ord];
            }
        }
        String row1 = level + "  Run " + PurrzleAutoPlay.runCount() + "  Now " + time(current) + "  Best " + time(best);
        scaledCentered(g, row1, cx, y0 + 13, 0.5F, bw, -1);

        long solved = AutoPlayConfig.puzzlesSolved;
        long avg = solved > 0L ? AutoPlayConfig.totalSolveMs / solved : -1L;
        String row2 = "Puz " + AutoPlayConfig.puzzlesStarted
                + "  OK " + solved
                + "  Fail " + AutoPlayConfig.puzzlesFailed
                + "  Avg " + time(avg)
                + "  Sum " + totalTime(AutoPlayConfig.totalSolveMs);
        scaledCentered(g, row2, cx, y0 + 19, 0.45F, bw, -3355444);
        visible = true;
    }

    private static void button(Gfx g, int x, int y, int w, int h, String label, int bg) {
        roundRect(g, x, y, w, h, 3, bg);
        int tw = PhoneFonts.get().width(label);
        float scale = Math.min(0.62F, (float) (w - 4) / Math.max(1, tw));
        g.textScaled(label, x + (w - tw * scale) / 2.0F, y + Math.round((h - 8.0F * scale) / 2.0F), scale, -1);
    }

    private static void scaledCentered(Gfx g, String s, int cx, int y, float maxScale, int maxW, int color) {
        int tw = PhoneFonts.get().width(s);
        float scale = Math.min(maxScale, (float) maxW / Math.max(1, tw));
        g.textScaled(s, cx - tw * scale / 2.0F, y, scale, color);
    }

    private static String pauseLabel(int ms) {
        if (ms <= 0) {
            return "0ms";
        }
        if (ms % 1000 == 0) {
            return (ms / 1000) + "s";
        }
        return ms + "ms";
    }

    private static String time(long ms) {
        if (ms < 0L) {
            return "--";
        }
        if (ms < 1000L) {
            return ms + "ms";
        }
        if (ms < 60000L) {
            return String.format(Locale.ROOT, "%.2fs", ms / 1000.0);
        }
        return String.format(Locale.ROOT, "%dm%02ds", ms / 60000L, (ms / 1000L) % 60L);
    }

    private static String totalTime(long ms) {
        if (ms < 0L) {
            return "--";
        }
        if (ms < 60000L) {
            return String.format(Locale.ROOT, "%.1fs", ms / 1000.0);
        }
        return String.format(Locale.ROOT, "%dm%02ds", ms / 60000L, (ms / 1000L) % 60L);
    }

    private static boolean inside(double mx, double my, int x1, int y1, int x2, int y2) {
        return mx >= x1 && mx < x2 && my >= y1 && my < y2;
    }

    private static void roundRect(Gfx g, int x, int y, int w, int h, int r, int color) {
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
}
