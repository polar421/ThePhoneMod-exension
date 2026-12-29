package dev.thephonemod.games.hd;

import dev.thephonemod.games.ConnectFour;

public final class FourTable {
    public static final int NOTHING = -1, BACK = 100, BUTTON = 101;
    private static final int W = Stage.W;
    private static final float X = 7, TOP = 62, CELL = 18, LOW = TOP + CELL * 7, BUTTON_Y = LOW + 42;

    public record Look(String title, String status, int statusColor, int who, ConnectFour game, boolean mine, String button) {
    }

    public final FourView view = new FourView();
    private Look last;
    private float mouseX = -1, mouseY = -1;

    public void hover(float x, float y) {
        this.mouseX = x;
        this.mouseY = y;
    }

    private static int column(float x, float y) {
        return y < TOP - 8 || y > LOW + 8 || x < 2 || x > W - 2 ? -1 : Math.max(0, Math.min(6, (int)((x - X) / CELL)));
    }

    public void draw(Canvas c, Look l, float dt) {
        this.last = l;
        c.tile(Mc.block("dirt"), 0, 0, W, Stage.H, 16);
        c.rect(0, 0, W, Stage.H, 0xA0000000);
        Ui.button(c, 3, 16, 16, 16, null, Stage.in(this.mouseX, this.mouseY, 3, 16, 16, 16));
        c.pic(Mc.tex("gui/sprites/widget/page_backward"), 4, 20, 14, 8);
        c.textMid(l.title, W / 2F + 8, 21, c.textWidth(l.title, 7) < W - 26 ? 7 : 4.67F, 0xFFFFFFFF);
        this.view.draw(c, X, TOP, CELL, l.game, l.mine ? column(this.mouseX, this.mouseY) : -1, l.mine ? l.game.turn : 0, dt);
        float size = c.textWidth(l.status, 7) < W - 26 ? 7 : 4.67F, w = c.textWidth(l.status, size) + (l.who > 0 ? 14 : 0), x = W / 2F - w / 2, y = LOW + 18;
        if (l.who > 0) {
            FourView.disc(c, x, y - 2, 10, l.who, 1);
            x += 14;
        }
        c.text(l.status, x, y + (7 - size) / 2, size, l.statusColor);
        if (l.button != null) Ui.button(c, 20, BUTTON_Y, 100, 20, l.button, Stage.in(this.mouseX, this.mouseY, 20, BUTTON_Y, 100, 20));
    }

    public int tapped(float x, float y) {
        if (this.last == null) return NOTHING;
        if (Stage.onBack(x, y)) return BACK;
        if (this.last.button != null && Stage.in(x, y, 20, BUTTON_Y, 100, 21)) return BUTTON;
        return this.last.mine ? column(x, y) : NOTHING;
    }
}
