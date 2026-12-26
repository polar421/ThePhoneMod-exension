package dev.phonelink.autoplay;

import dev.thephonemod.compat.PhoneFonts;
import dev.thephonemod.ui.Gfx;

/** Draws and handles the Autoplay toggle button in the phone status bar. */
public final class AutoPlayButton {
    private static final int WIDTH = 36;
    private static final int HEIGHT = 10;
    private static int x1;
    private static int y1;
    private static int x2;
    private static int y2;
    private static boolean visible;

    private AutoPlayButton() {
    }

    public static void draw(Gfx g, int x0, int y0, int W, int H) {
        int sx = x0 + 5;
        int sy = y0 + 5;
        int sw = W - 10;
        int bx = sx + sw - WIDTH - 3;
        int by = sy + 1;
        boolean on = AutoPlay.enabled();
        roundRect(g, bx, by, WIDTH, HEIGHT, 5, on ? -13318311 : -13882317);
        String label = "AUTO " + (on ? "ON" : "OFF");
        int tw = PhoneFonts.get().width(label);
        float scale = Math.min(0.7F, (float) (WIDTH - 4) / Math.max(1, tw));
        int tx = bx + Math.round((WIDTH - tw * scale) / 2.0F);
        int ty = by + Math.round((HEIGHT - 8.0F * scale) / 2.0F);
        g.textScaled(label, tx, ty, scale, -1);
        x1 = bx;
        y1 = by;
        x2 = bx + WIDTH;
        y2 = by + HEIGHT;
        visible = true;
    }

    public static boolean contains(double mx, double my) {
        return visible && mx >= x1 && mx < x2 && my >= y1 && my < y2;
    }

    public static boolean click(double mx, double my, int button) {
        if (button == 0 && contains(mx, my)) {
            AutoPlay.toggle();
            return true;
        }
        return false;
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
