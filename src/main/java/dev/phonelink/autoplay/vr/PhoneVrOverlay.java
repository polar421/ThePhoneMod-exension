package dev.phonelink.autoplay.vr;

import dev.thephonemod.compat.PhoneFonts;
import dev.thephonemod.ui.Gfx;

/**
 * Visor-free state for the in-screen virtual keyboard and touch pointer. The VR runtime updates
 * this each frame; PhoneUi's render mixin paints it directly into the phone display texture, so it
 * stays perfectly glued to the screen surface without any extra 3D text rendering.
 */
public final class PhoneVrOverlay {
    public volatile boolean active;
    public volatile boolean keyboardVisible;
    public volatile boolean symbols;
    public volatile boolean caps;
    public volatile String pressedKey = "";
    public volatile float pointerNx;
    public volatile float pointerNy;
    public volatile boolean pointerVisible;
    public volatile boolean pointerDown;
    public volatile boolean pointerDirect;
    public volatile float touchPulse;
    public volatile float pulseNx;
    public volatile float pulseNy;

    public void clear() {
        active = false;
        keyboardVisible = false;
        symbols = false;
        caps = false;
        pressedKey = "";
        pointerVisible = false;
        pointerDown = false;
        pointerDirect = false;
        touchPulse = 0.0F;
        pulseNx = 0.0F;
        pulseNy = 0.0F;
    }

    /** Starts the short screen ripple at an accepted touch position. */
    public void triggerPulse(float nx, float ny) {
        pulseNx = Math.max(-1.0F, Math.min(1.0F, nx));
        pulseNy = Math.max(-1.0F, Math.min(1.0F, ny));
        touchPulse = 1.0F;
    }

    /** Fades the touch ripple over time. Called once per frame with frame delta seconds. */
    public void tick(float dt) {
        if (touchPulse > 0.0F) {
            touchPulse = Math.max(0.0F, touchPulse - Math.max(0.0F, dt) * 5.0F);
        }
    }

    public static void paint(Gfx g, int width, int height) {
        PhoneVrOverlay o = VrBridge.overlay();
        if (o == null || !o.active) {
            return;
        }
        if (o.keyboardVisible) {
            paintKeyboard(g, width, height, o);
        }
        if (o.pointerVisible) {
            int px = Math.round((o.pointerNx + 1.0F) * 0.5F * width);
            int py = Math.round((1.0F - o.pointerNy) * 0.5F * height);
            if (o.touchPulse > 0.0F) {
                int ppx = Math.round((o.pulseNx + 1.0F) * 0.5F * width);
                int ppy = Math.round((1.0F - o.pulseNy) * 0.5F * height);
                int radius = 5 + Math.round((1.0F - o.touchPulse) * 11.0F);
                int alpha = Math.max(0, Math.min(255, Math.round(o.touchPulse * 120.0F)));
                circle(g, ppx, ppy, radius, (alpha << 24) | 0x7FB6FF);
            }
            if (o.pointerDirect) {
                int r = o.pointerDown ? 5 : 4;
                circle(g, px, py, r + 1, 0xCC000000);
                circle(g, px, py, r, o.pointerDown ? 0xFF7FB6FF : 0xCCFFFFFF);
                circle(g, px, py, Math.max(1, r - 2), o.pointerDown ? 0xFFFFFFFF : 0x99222A36);
            } else {
                int r = o.pointerDown ? 5 : 4;
                int outer = o.pointerDown ? 0xCC7FB6FF : 0xCC000000;
                circle(g, px, py, r, outer);
                circle(g, px, py, Math.max(1, r - 2), 0xFFFFFFFF);
            }
        }
    }

    private static void paintKeyboard(Gfx g, int w, int h, PhoneVrOverlay o) {
        int top = Math.round(PhoneVrKeyboard.PANEL_TOP * h);
        g.fill(0, top, w, h, 0xE6161B24);
        g.fill(0, top, w, top + 1, 0xFF3A4354);
        for (PhoneVrKeyboard.Key k : PhoneVrKeyboard.keys(o.symbols)) {
            int x0 = Math.round(k.x * w);
            int y0 = Math.round(k.y * h);
            int x1 = Math.round((k.x + k.w) * w);
            int y1 = Math.round((k.y + k.h) * h);
            if (x1 <= x0 || y1 <= y0) {
                continue;
            }
            boolean special = k.action != PhoneVrKeyboard.ACTION_CHAR && k.action != PhoneVrKeyboard.ACTION_SPACE;
            boolean pressed = o.pressedKey.equals(k.id);
            boolean on = (k.action == PhoneVrKeyboard.ACTION_CAPS && o.caps)
                    || (k.action == PhoneVrKeyboard.ACTION_LAYER);
            int fill = pressed ? 0xFF4C8DFF : (special ? 0xFF343D4D : (on ? 0xFF3D6FB8 : 0xFF262D3A));
            int border = pressed ? 0xFF9CC4FF : 0xFF4A5568;
            g.fill(x0, y0, x1, y1, border);
            g.fill(x0 + 1, y0 + 1, x1 - 1, y1 - 1, fill);
            String label = k.action == PhoneVrKeyboard.ACTION_CHAR && o.caps
                    ? String.valueOf(PhoneVrKeyboard.character(k, true)) : k.label;
            int tw = PhoneFonts.get().width(label);
            float scale = Math.min(0.92F, Math.max(0.55F, (k.w * w - 3.0F) / Math.max(1, tw)));
            float th = 8.0F * scale;
            float tx = x0 + ((x1 - x0) - tw * scale) * 0.5F;
            float ty = y0 + ((y1 - y0) - th) * 0.5F;
            g.textScaled(label, Math.round(tx), Math.round(ty), scale, pressed ? 0xFF0D1626 : 0xFFE9EEF7);
        }
    }

    private static void circle(Gfx g, int cx, int cy, int radius, int color) {
        int r2 = radius * radius;
        for (int dy = -radius; dy <= radius; dy++) {
            int span = (int) Math.sqrt(Math.max(0, r2 - dy * dy));
            g.fill(cx - span, cy + dy, cx + span + 1, cy + dy + 1, color);
        }
    }

    PhoneVrOverlay() {
    }
}
