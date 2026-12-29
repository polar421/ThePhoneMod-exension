package dev.thephonemod.games.hd;

public final class Ui {
    public static final int INK = 0xFF404040, GOLD = 0xFFFFFF55, GREEN = 0xFF80FF20, GREY = 0xFFA0A0A0, WHITE = 0xFFFFFFFF, RED = 0xFFFF5555, AQUA = 0xFF55FFFF;

    private Ui() {
    }

    public static void button(Canvas c, float x, float y, float w, float h, String s, boolean hot) {
        button(c, x, y, w, h, s, hot, true);
    }

    public static void button(Canvas c, float x, float y, float w, float h, String s, boolean hot, boolean on) {
        c.slices(Mc.tex(!on ? "gui/sprites/widget/button_disabled" : hot ? "gui/sprites/widget/button_highlighted" : "gui/sprites/widget/button"), 200, x, y, w, h, 3);
        if (s == null) return;
        float size = c.textWidth(s, 7) <= w - 6 ? 7 : 4.67F;
        c.textMid(s, x + w / 2, y + (h - size) / 2 + (size == 7 ? 0 : 0.3F), size, on ? WHITE : GREY);
    }

    public static void window(Canvas c, float x, float y, float w, float h) {
        c.rect(x + 4, y + 4, w - 8, h - 8, Mc.part("gui/container/generic_54", 256, 5, 5, 1, 1).px()[0]);
        Scene3D.Tex l = Mc.part("gui/container/generic_54", 256, 0, 4, 4, 1), r = Mc.part("gui/container/generic_54", 256, 172, 4, 4, 1);
        Scene3D.Tex top = Mc.part("gui/container/generic_54", 256, 4, 0, 1, 4), low = Mc.part("gui/container/generic_54", 256, 4, 218, 1, 4);
        c.pic(l, x, y + 4, 4, h - 8);
        c.pic(r, x + w - 4, y + 4, 4, h - 8);
        c.pic(top, x + 4, y, w - 8, 4);
        c.pic(low, x + 4, y + h - 4, w - 8, 4);
        c.pic(Mc.part("gui/container/generic_54", 256, 0, 0, 4, 4), x, y, 4, 4);
        c.pic(Mc.part("gui/container/generic_54", 256, 172, 0, 4, 4), x + w - 4, y, 4, 4);
        c.pic(Mc.part("gui/container/generic_54", 256, 0, 218, 4, 4), x, y + h - 4, 4, 4);
        c.pic(Mc.part("gui/container/generic_54", 256, 172, 218, 4, 4), x + w - 4, y + h - 4, 4, 4);
    }

    public static void slot(Canvas c, float x, float y, float size) {
        c.slices(Mc.tex("gui/sprites/container/slot"), 18, x, y, size, size, 1);
    }

    public static void well(Canvas c, float x, float y, float w, float h) {
        c.slices(Mc.tex("gui/sprites/container/slot"), 18, x, y, w, h, 1);
    }

    public static void tooltip(Canvas c, float x, float y, float w, float h) {
        c.rect(x + 1, y, w - 2, h, 0xF0100010);
        c.rect(x, y + 1, w, h - 2, 0xF0100010);
        c.rect(x + 1, y + 1, w - 2, 1, 0xFF28007F);
        c.rect(x + 1, y + h - 2, w - 2, 1, 0xFF1B0050);
        c.rect(x + 1, y + 2, 1, h - 4, 0xFF25006E);
        c.rect(x + w - 2, y + 2, 1, h - 4, 0xFF25006E);
    }

    public static void shade(Canvas c, float x, float y, float w, float h) {
        c.rect(x, y, w, h, 0x80000000);
    }

    public static void bossBar(Canvas c, String col, float x, float y, float w, float part) {
        bar(c, "gui/sprites/boss_bar/" + col + "_background", "gui/sprites/boss_bar/" + col + "_progress", x, y, w, part);
    }

    public static void xpBar(Canvas c, float x, float y, float w, float part) {
        bar(c, "gui/sprites/hud/experience_bar_background", "gui/sprites/hud/experience_bar_progress", x, y, w, part);
    }

    private static void bar(Canvas c, String back, String front, float x, float y, float w, float part) {
        c.slices(Mc.tex(back), 182, x, y, w, 5, 2);
        float full = Math.round(w * Math.max(0, Math.min(1, part)));
        if (full <= 0) return;
        c.clip(x, y, full, 5);
        c.slices(Mc.tex(front), 182, x, y, w, 5, 2);
        c.noClip();
    }

    public static void hearts(Canvas c, float x, float y, int half, int most) {
        for (int i = 0; i < most; i++) {
            c.pic(Mc.tex("gui/sprites/hud/heart/container"), x + i * 8, y, 9, 9);
            if (half > i * 2) c.pic(Mc.tex(half == i * 2 + 1 ? "gui/sprites/hud/heart/half" : "gui/sprites/hud/heart/full"), x + i * 8, y, 9, 9);
        }
    }

    public static void item(Canvas c, String name, float x, float y, float size) {
        c.pic(Mc.item(name), x, y, size, size);
    }

    public static void toast(Canvas c, float x, float y, float w, Scene3D.Tex icon, String top, String low) {
        c.slices(Mc.tex("gui/sprites/toast/advancement"), 160, x, y, w, 32, 4);
        c.pic(icon, x + 8, y + 8, 16, 16);
        c.text(top, x + 29, y + 7, c.textWidth(top, 7) < w - 34 ? 7 : 4.67F, GOLD, false);
        c.text(low, x + 29, y + 18, c.textWidth(low, 7) < w - 34 ? 7 : 4.67F, WHITE, false);
    }

    public static void blockItem(Canvas c, Scene3D.Tex top, Scene3D.Tex side, float x, float y, float size) {
        float u = size / 16;
        c.leaned(top, x + 1.1F * u, y + 4 * u, 6.9F * u, -3.45F * u, 6.9F * u, 3.45F * u, 1);
        c.leaned(side, x + 1.1F * u, y + 4 * u, 6.9F * u, 3.45F * u, 0, 8.1F * u, 0.8F);
        c.leaned(side, x + 8 * u, y + 7.45F * u, 6.9F * u, -3.45F * u, 0, 8.1F * u, 0.6F);
    }
}
