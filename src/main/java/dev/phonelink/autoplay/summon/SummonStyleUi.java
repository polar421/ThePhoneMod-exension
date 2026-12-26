package dev.phonelink.autoplay.summon;

import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.compat.PhoneFonts;
import dev.thephonemod.games.CaseDesign;
import dev.thephonemod.games.Cases;
import dev.thephonemod.games.Cosmetics;
import dev.thephonemod.ui.Gfx;

/**
 * "Summon Animations" category page drawn inside the host Style app.
 *
 * <p>Shows the equipped summon style and put-away style, the list of styles with name,
 * description, equipped indicator, Preview and Equip actions, and an interactive preview. The
 * preview uses its own sampler and a dedicated {@link SummonPose}; it never touches the VR
 * runtime phone state, so previewing cannot summon or put away the real phone. The preview
 * shows the currently equipped Style case colour and charm colour, so cosmetics can be compared
 * during the motion.</p>
 */
public final class SummonStyleUi {
    private static final int CARD = 0xFF1C1C22;
    private static final int CARD2 = 0xFF282830;
    private static final int LINE = 0xFF2A2A32;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int MUTED = 0xFF9A9AA4;
    private static final int DIM = 0xFF6E6E78;
    private static final int BLUE = 0xFF2F7CF6;
    private static final int GREEN = 0xFF34C759;
    private static final int GOLD = 0xFFFFB800;
    private static final int SCROLL_ROW = 13;

    private static final int ACT_NONE = 0;
    private static final int ACT_CLOSE = 1;
    private static final int ACT_TAB_SUMMON = 2;
    private static final int ACT_TAB_STOW = 3;
    private static final int ACT_SCROLL_UP = 4;
    private static final int ACT_SCROLL_DOWN = 5;
    private static final int ACT_ROW_BASE = 10;
    private static final int ACT_EQUIP_BASE = 30;

    private static final int MAX_HITS = 64;
    private static final int[] HX1 = new int[MAX_HITS];
    private static final int[] HY1 = new int[MAX_HITS];
    private static final int[] HX2 = new int[MAX_HITS];
    private static final int[] HY2 = new int[MAX_HITS];
    private static final int[] HCODE = new int[MAX_HITS];
    private static final int[] HARG = new int[MAX_HITS];
    private static int hitCount;

    private static boolean open;
    private static int tab;
    private static SummonStyle previewSummon = SummonStyle.CLASSIC_PULL;
    private static StowStyle previewStow = StowStyle.CLASSIC_STOW;
    private static long previewStartMs;
    private static int scroll;
    private static int scrollMax;

    // Entry button rect (Style header).
    private static int entryX1;
    private static int entryY1;
    private static int entryX2;
    private static int entryY2;

    private static int sx;
    private static int sy;
    private static int sw;
    private static int sh;
    private static int viewTop;
    private static int viewBottom;
    private static boolean clipped;

    // Dedicated preview sample; never shared with the VR runtime phone.
    private static final SummonPose PREVIEW_POSE = new SummonPose();

    private SummonStyleUi() {
    }

    // ------------------------------------------------------------------ state

    public static boolean isOpen() {
        return open;
    }

    public static void open() {
        open = true;
        tab = 0;
        scroll = 0;
        previewSummon = SummonConfig.summonStyle;
        previewStow = SummonConfig.stowStyle;
        previewStartMs = System.currentTimeMillis();
    }

    public static void close() {
        open = false;
        hitCount = 0;
    }

    public static void scroll(double amount) {
        if (scrollMax > 0 && amount != 0.0) {
            int dir = amount > 0.0 ? -1 : 1;
            scroll = clamp(scroll + dir * 26, 0, scrollMax);
        }
    }

    // ------------------------------------------------------------------ entry button

    /** Draws the small "Summon" category button in the Style header, right of the title. */
    public static void drawEntry(Gfx g, int x, int y, int w, int h) {
        int bw = Math.min(48, Math.max(36, w / 3));
        int bh = 12;
        int bx = x + w - bw - 4;
        int by = y + 17;
        entryX1 = bx;
        entryY1 = by;
        entryX2 = bx + bw;
        entryY2 = by + bh;
        roundRect(g, bx, by, bw, bh, 6, GOLD);
        centerFit(g, "Summon", bx + bw / 2, by + 3, bw - 4, 0.55F, 0xFF1A1400);
    }

    public static boolean clickEntry(double mx, double my) {
        if (mx >= entryX1 && mx < entryX2 && my >= entryY1 && my < entryY2) {
            open();
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ page

    public static void draw(Gfx g, Object ui, int x, int y, int w, int h) {
        sx = x;
        sy = y;
        sw = w;
        sh = h;
        hitCount = 0;
        clipped = false;

        int hb = header(g, "Summon Animations");
        int tw = (sw - 10) / 2;
        tabButton(g, sx + 4, hb + 2, tw, 14, "Summon", tab == 0, ACT_TAB_SUMMON);
        tabButton(g, sx + 6 + tw, hb + 2, tw, 14, "Put away", tab == 1, ACT_TAB_STOW);

        beginScroll(g, hb + 18);
        int cx = sx + 4;
        int cw = sw - 8;
        int cy = contentY();
        drawPreviewCard(g, cx, cy, cw);
        cy += 75;

        leftFit(g, "Tap a style to preview. Equip to use it.", cx + 1, cy, cw - 2, 0.46F, DIM);
        cy += 9;

        if (tab == 0) {
            SummonStyle[] values = SummonStyle.values();
            for (int i = 0; i < values.length; i++) {
                drawRow(g, cx, cy, cw, values[i].label, values[i].description,
                        values[i] == previewSummon, values[i] == SummonConfig.summonStyle, i);
                cy += 25;
            }
        } else {
            StowStyle[] values = StowStyle.values();
            for (int i = 0; i < values.length; i++) {
                drawRow(g, cx, cy, cw, values[i].label, values[i].description,
                        values[i] == previewStow, values[i] == SummonConfig.stowStyle, i);
                cy += 25;
            }
        }
        endScroll(g, cy);
    }

    private static void drawPreviewCard(Gfx g, int x, int y, int w) {
        int h = 72;
        roundRect(g, x, y, w, h, 6, CARD);
        roundRect(g, x + 1, y + 1, w - 2, h - 2, 5, 0xFF17171C);

        // Preview progress loops with a short hold at the end.
        long now = System.currentTimeMillis();
        float elapsed = Math.max(0L, now - previewStartMs) / 1000.0F;
        float dur = tab == 0
                ? SummonAnimator.effectiveSummonDuration(previewSummon)
                : SummonAnimator.effectiveStowDuration(previewStow);
        if (!(dur > 0.001F)) {
            dur = 0.001F;
        }
        float hold = 0.8F;
        float t = (elapsed % (dur + hold)) / dur;
        if (t < 0.0F) {
            t = 0.0F;
        } else if (t > 1.0F) {
            t = 1.0F;
        }
        if (tab == 0) {
            SummonAnimator.sampleSummon(previewSummon, t, PREVIEW_POSE);
        } else {
            SummonAnimator.sampleStow(previewStow, t, PREVIEW_POSE);
        }

        int bg = 0xFF17171C;
        int baseCx = x + 27;
        int baseCy = y + 41;
        float px = baseCx + PREVIEW_POSE.dx * 170.0F;
        float py = baseCy + PREVIEW_POSE.dy * 130.0F;
        float yaw = (float) Math.cos(Math.toRadians(PREVIEW_POSE.rotY));
        float pitch = (float) Math.cos(Math.toRadians(PREVIEW_POSE.rotX));
        float s = PREVIEW_POSE.scaleMul;
        float hw = Math.max(2.0F, 9.5F * s * Math.max(0.16F, Math.abs(yaw)));
        float hh = Math.max(3.0F, 19.0F * s * Math.max(0.16F, Math.abs(pitch)));
        float alpha = clamp01(PREVIEW_POSE.alpha);
        int caseCol = caseColor();
        int screenCol = blend(0xFF0B0C10, 0xFF2F7CF6, clamp01(PREVIEW_POSE.screen));

        // Subtle effect glow frame behind the phone body.
        float fx = clamp01(PREVIEW_POSE.effect);
        if (fx > 0.01F) {
            int swell = 2 + Math.round(3.0F * (1.0F - fx));
            int glow = blend(bg, 0xFF7FD4FF, 0.55F * fx * alpha);
            int rx1 = Math.round(px - hw) - swell;
            int ry1 = Math.round(py - hh) - swell;
            int rx2 = Math.round(px + hw) + swell;
            int ry2 = Math.round(py + hh) + swell;
            g.fill(rx1, ry1, rx2, ry1 + 1, glow);
            g.fill(rx1, ry2 - 1, rx2, ry2, glow);
            g.fill(rx1, ry1, rx1 + 1, ry2, glow);
            g.fill(rx2 - 1, ry1, rx2, ry2, glow);
        }

        int bx1 = Math.round(px - hw);
        int by1 = Math.round(py - hh);
        int bx2 = Math.round(px + hw);
        int by2 = Math.round(py + hh);
        int body = blend(bg, caseCol, alpha);
        roundRect(g, bx1, by1, Math.max(1, bx2 - bx1), Math.max(1, by2 - by1), Math.min(4, Math.max(1, Math.round(hw / 2.0F))), body);
        int inset = Math.max(1, Math.round(Math.min(hw, hh) * 0.22F));
        if (bx2 - bx1 > 2 * inset + 1 && by2 - by1 > 2 * inset + 1) {
            roundRect(g, bx1 + inset, by1 + inset, bx2 - bx1 - 2 * inset, by2 - by1 - 2 * inset,
                    Math.min(2, inset), blend(body, screenCol, alpha));
        }

        // Equipped charm follows the phone position and fades with it.
        int charm = charmColor();
        if (charm != 0 && alpha > 0.02F) {
            int chx = bx1 - 3;
            int chy = Math.round(py + hh * 0.25F);
            g.fill(chx, by1 + Math.round(hh * 0.55F), chx + 1, chy, blend(bg, 0xFFB8BCC4, alpha));
            circle(g, chx, chy + 2, 2, blend(bg, charm, alpha));
        }

        // Text column.
        String name = tab == 0 ? previewSummon.label : previewStow.label;
        String desc = tab == 0 ? previewSummon.description : previewStow.description;
        int tx = x + 50;
        int twMax = w - 54;
        leftFit(g, name, tx, y + 5, twMax, 0.64F, WHITE);
        String[] lines = wrap(desc, (int) (twMax / 0.46F), 3);
        float ly = y + 16;
        for (String line : lines) {
            leftFit(g, line, tx, Math.round(ly), twMax, 0.46F, MUTED);
            ly += 8.5F;
        }
        String equipped = "Equipped: " + (tab == 0 ? SummonConfig.summonStyle.label : SummonConfig.stowStyle.label);
        leftFit(g, equipped, tx, y + h - 12, twMax, 0.48F, GREEN);

        // Tap the preview card to replay it.
        addHit(ACT_NONE, 0, x, y, x + w, y + h);
        addHit(ACT_NONE, 0, x, y, x + w, y + h);
    }

    private static void drawRow(Gfx g, int x, int y, int w, String label, String desc,
                                boolean previewed, boolean equipped, int index) {
        int h = 23;
        roundRect(g, x, y, w, h, 5, previewed ? 0xFF1F2B40 : CARD);
        if (previewed) {
            g.fill(x, y + 3, x + 2, y + h - 3, BLUE);
        }
        int btnW = 36;
        int textW = w - btnW - 14;
        leftFit(g, label, x + 6, y + 3, textW, 0.62F, WHITE);
        leftFit(g, desc, x + 6, y + 13, textW, 0.45F, previewed ? 0xFFB8D4FF : MUTED);

        int bx = x + w - btnW - 3;
        int by = y + 4;
        int bh = 15;
        if (equipped) {
            roundRect(g, bx, by, btnW, bh, 4, 0xFF1E4630);
            centerFit(g, "Equipped", bx + btnW / 2, by + 4, btnW - 3, 0.46F, GREEN);
        } else {
            roundRect(g, bx, by, btnW, bh, 4, BLUE);
            centerFit(g, "Equip", bx + btnW / 2, by + 4, btnW - 4, 0.56F, WHITE);
        }
        addHitClipped(ACT_ROW_BASE + index, index, x, y, x + w, y + h);
        addHitClipped(ACT_EQUIP_BASE + index, index, bx, by, bx + btnW, by + bh);
    }

    private static void tabButton(Gfx g, int x, int y, int w, int h, String text, boolean active, int code) {
        roundRect(g, x, y, w, h, 5, active ? BLUE : CARD2);
        centerFit(g, text, x + w / 2, y + 3, w - 4, 0.62F, active ? WHITE : MUTED);
        addHit(code, 0, x, y, x + w, y + h);
    }

    // ------------------------------------------------------------------ input

    public static boolean click(double mx, double my) {
        if (!open) {
            return false;
        }
        if (mx < sx || mx >= sx + sw || my < sy + 14 || my >= sy + sh - 9) {
            return false;
        }
        int code = ACT_NONE;
        int arg = 0;
        for (int i = hitCount - 1; i >= 0; i--) {
            if (mx >= HX1[i] && mx < HX2[i] && my >= HY1[i] && my < HY2[i]) {
                code = HCODE[i];
                arg = HARG[i];
                break;
            }
        }
        if (code == ACT_NONE) {
            // Tap inside the preview card replays it; other empty taps are swallowed.
            if (previewRectHit(mx, my)) {
                previewStartMs = System.currentTimeMillis();
            }
            return true;
        }
        handle(code, arg);
        return true;
    }

    private static boolean previewRectHit(double mx, double my) {
        // The preview card is the first content block below the tab row.
        return mx >= sx + 4 && mx < sx + sw - 4 && my >= viewTop - scroll && my < viewTop - scroll + 72;
    }

    private static void handle(int code, int arg) {
        if (code == ACT_CLOSE) {
            close();
            return;
        }
        if (code == ACT_TAB_SUMMON) {
            tab = 0;
            scroll = 0;
            previewSummon = SummonConfig.summonStyle;
            previewStartMs = System.currentTimeMillis();
            return;
        }
        if (code == ACT_TAB_STOW) {
            tab = 1;
            scroll = 0;
            previewStow = SummonConfig.stowStyle;
            previewStartMs = System.currentTimeMillis();
            return;
        }
        if (code == ACT_SCROLL_UP) {
            scroll = Math.max(0, scroll - 34);
            return;
        }
        if (code == ACT_SCROLL_DOWN) {
            scroll = Math.min(scrollMax, scroll + 34);
            return;
        }
        if (code >= ACT_ROW_BASE && code < ACT_EQUIP_BASE) {
            selectPreview(arg);
        } else if (code >= ACT_EQUIP_BASE && code < ACT_EQUIP_BASE + 16) {
            equip(arg);
        }
    }

    private static void selectPreview(int index) {
        if (tab == 0) {
            SummonStyle[] values = SummonStyle.values();
            if (index >= 0 && index < values.length) {
                previewSummon = values[index];
            }
        } else {
            StowStyle[] values = StowStyle.values();
            if (index >= 0 && index < values.length) {
                previewStow = values[index];
            }
        }
        previewStartMs = System.currentTimeMillis();
    }

    private static void equip(int index) {
        if (tab == 0) {
            SummonStyle[] values = SummonStyle.values();
            if (index < 0 || index >= values.length) {
                return;
            }
            SummonConfig.setSummonStyle(values[index]);
            previewSummon = values[index];
            toast("Summon animation: " + values[index].label);
        } else {
            StowStyle[] values = StowStyle.values();
            if (index < 0 || index >= values.length) {
                return;
            }
            SummonConfig.setStowStyle(values[index]);
            previewStow = values[index];
            toast("Put-away animation: " + values[index].label);
        }
        previewStartMs = System.currentTimeMillis();
    }

    // ------------------------------------------------------------------ drawing helpers

    private static int header(Gfx g, String title) {
        int y = sy + 15;
        g.textScaled("<", sx + 7, y + 2, 0.95F, BLUE);
        addHit(ACT_CLOSE, 0, sx, y - 1, sx + 20, y + 15);
        centerFit(g, "§l" + title, sx + sw / 2, y + 2, sw - 24, 0.72F, WHITE);
        g.fill(sx, y + 15, sx + sw, y + 16, LINE);
        return y + 16;
    }

    private static void beginScroll(Gfx g, int headerBottom) {
        scroll = clamp(scroll, 0, Math.max(0, scrollMax));
        viewTop = headerBottom + 2;
        int contentLimit = sy + sh - 10;
        viewBottom = contentLimit - SCROLL_ROW - 1;
        clipped = true;
        g.scissor(sx, viewTop, sx + sw, viewBottom);
    }

    private static int contentY() {
        return viewTop - scroll;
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
            int by = viewBottom + 2;
            int bh = SCROLL_ROW - 2;
            int bw = (sw - 14) / 2;
            boolean up = scroll > 0;
            boolean down = scroll < scrollMax;
            button(g, sx + 4, by, bw, bh, "Up", up ? BLUE : CARD2, up ? WHITE : DIM, ACT_SCROLL_UP);
            button(g, sx + sw - 4 - bw, by, bw, bh, "Down", down ? BLUE : CARD2, down ? WHITE : DIM, ACT_SCROLL_DOWN);
        }
    }

    private static void button(Gfx g, int x, int y, int w, int h, String text, int bg, int fg, int code) {
        roundRect(g, x, y, w, h, Math.min(5, h / 2), bg);
        centerFit(g, text, x + w / 2, y + Math.max(1, (h - 8) / 2), w - 4, 0.6F, fg);
        addHit(code, 0, x, y, x + w, y + h);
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
        float sc = Math.min(maxScale, (float) maxW / Math.max(1, tw(s)));
        String shown = s;
        if (sc < 0.42F) {
            sc = 0.42F;
            shown = ellipsize(s, (int) (maxW / sc));
        }
        g.textScaled(shown, cx - tw(shown) * sc / 2.0F, y, sc, color);
    }

    private static void leftFit(Gfx g, String s, int x, int y, int maxW, float maxScale, int color) {
        if (s == null || s.isEmpty() || maxW <= 0) {
            return;
        }
        float sc = Math.min(maxScale, (float) maxW / Math.max(1, tw(s)));
        String shown = s;
        if (sc < 0.42F) {
            sc = 0.42F;
            shown = ellipsize(s, (int) (maxW / sc));
        }
        g.textScaled(shown, x, y, sc, color);
    }

    private static String[] wrap(String text, int maxWidth, int maxLines) {
        java.util.ArrayList<String> lines = new java.util.ArrayList<>();
        if (text == null || text.isEmpty()) {
            return new String[0];
        }
        String[] words = text.split(" ");
        StringBuilder line = new StringBuilder();
        for (String word : words) {
            String trial = line.length() == 0 ? word : line + " " + word;
            if (tw(trial) <= maxWidth || line.length() == 0) {
                line.setLength(0);
                line.append(trial);
            } else {
                lines.add(line.toString());
                line.setLength(0);
                line.append(word);
                if (lines.size() >= maxLines) {
                    break;
                }
            }
        }
        if (line.length() > 0 && lines.size() < maxLines) {
            lines.add(line.toString());
        }
        return lines.toArray(new String[0]);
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

    private static void addHit(int code, int arg, int x1, int y1, int x2, int y2) {
        if (hitCount >= MAX_HITS || x2 <= x1 || y2 <= y1) {
            return;
        }
        HX1[hitCount] = x1;
        HY1[hitCount] = y1;
        HX2[hitCount] = x2;
        HY2[hitCount] = y2;
        HCODE[hitCount] = code;
        HARG[hitCount] = arg;
        hitCount++;
    }

    private static void addHitClipped(int code, int arg, int x1, int y1, int x2, int y2) {
        if (!clipped) {
            addHit(code, arg, x1, y1, x2, y2);
            return;
        }
        if (y2 <= viewTop || y1 >= viewBottom || x2 <= sx || x1 >= sx + sw) {
            return;
        }
        addHit(code, arg, Math.max(x1, sx), Math.max(y1, viewTop), Math.min(x2, sx + sw), Math.min(y2, viewBottom));
    }

    // ------------------------------------------------------------------ equipped cosmetics colours

    private static int caseColor() {
        try {
            CaseDesign d = Cases.worn();
            if (d != null) {
                String m = d.trim().isEmpty() ? d.main() : d.trim();
                return CaseDesign.average(m) | 0xFF000000;
            }
            return CaseDesign.average(Cases.finish()) | 0xFF000000;
        } catch (Throwable t) {
            return 0xFF3A3F4B;
        }
    }

    private static int charmColor() {
        try {
            Cosmetics.Item c = Cosmetics.equipped(Cosmetics.Slot.CHARM);
            return c == null ? 0 : c.color() | 0xFF000000;
        } catch (Throwable t) {
            return 0;
        }
    }

    private static int blend(int bg, int fg, float a) {
        float k = clamp01(a);
        int r = Math.round(((fg >> 16) & 0xFF) * k + ((bg >> 16) & 0xFF) * (1.0F - k));
        int gr = Math.round(((fg >> 8) & 0xFF) * k + ((bg >> 8) & 0xFF) * (1.0F - k));
        int b = Math.round((fg & 0xFF) * k + (bg & 0xFF) * (1.0F - k));
        return 0xFF000000 | (Math.max(0, Math.min(255, r)) << 16)
                | (Math.max(0, Math.min(255, gr)) << 8) | Math.max(0, Math.min(255, b));
    }

    private static void toast(String text) {
        try {
            if (ThePhoneMod.ui() != null) {
                ThePhoneMod.ui().toast(text);
            }
        } catch (Throwable ignored) {
        }
    }

    private static float clamp01(float v) {
        return Math.max(0.0F, Math.min(1.0F, v));
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
