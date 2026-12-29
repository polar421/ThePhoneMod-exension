package dev.thephonemod.games.hd;

import java.util.List;

public final class ChessTable {
    public static final int NOTHING = -1, BACK = 100, LEFT = 101, RIGHT = 102, CANCEL = 103, PROMOTE = 110;
    private static final int W = Stage.W;
    private static final float X = 6, Y = 58, CELL = 16, BUTTONS = 234;
    private static final int[] CHOICES = {5, 4, 3, 2};

    public record Look(String title, String top, String bottom, int[] board, boolean flip, int pick, List<Integer> targets, int from, int to, int moves, int check,
                       String status, int statusColor, String left, String right, int promoting) {
    }

    private final ChessView view = new ChessView();
    private Look last;
    private float mouseX = -1, mouseY = -1;

    public void hover(float x, float y) {
        this.mouseX = x;
        this.mouseY = y;
    }

    private boolean hot(float x, float y, float w, float h) {
        return Stage.in(this.mouseX, this.mouseY, x, y, w, h);
    }

    public void draw(Canvas c, Look l, float dt) {
        this.last = l;
        c.tile(Mc.block("dirt"), 0, 0, W, Stage.H, 16);
        c.rect(0, 0, W, Stage.H, 0xA0000000);
        Ui.button(c, 3, 16, 16, 16, null, this.hot(3, 16, 16, 16));
        c.pic(Mc.tex("gui/sprites/widget/page_backward"), 4, 20, 14, 8);
        c.textMid(l.title, W / 2F + 8, 21, c.textWidth(l.title, 7) < W - 26 ? 7 : 4.67F, 0xFFFFFFFF);
        boolean topWhite = l.flip;
        this.side(c, l, l.top, topWhite, 40);
        this.view.draw(c, X, Y, CELL, l.board, l.flip, l.pick, l.targets, l.from, l.to, l.moves, l.check, dt);
        this.side(c, l, l.bottom, !topWhite, Y + CELL * 8 + 10);
        c.textMid(l.status, W / 2F, 217, c.textWidth(l.status, 7) < W - 6 ? 7 : 4.67F, l.statusColor);
        if (l.right == null) {
            Ui.button(c, 20, BUTTONS, 100, 20, l.left, this.hot(20, BUTTONS, 100, 20));
        } else {
            Ui.button(c, 5, BUTTONS, 63, 20, l.left, this.hot(5, BUTTONS, 63, 20));
            Ui.button(c, 72, BUTTONS, 63, 20, l.right, this.hot(72, BUTTONS, 63, 20));
        }
        if (l.promoting != 0) {
            c.rect(0, 0, W, Stage.H, 0x90000000);
            Ui.window(c, 13, 96, 114, 48);
            c.text("Promote to", 20, 103, 7, Ui.INK, false);
            for (int i = 0; i < 4; i++) {
                float x = 20 + i * 25;
                Ui.slot(c, x, 114, 22);
                if (this.hot(x, 114, 22, 22)) c.rect(x + 1, 115, 20, 20, 0x80FFFFFF);
                ChessView.piece(c, l.promoting * CHOICES[i], x + 3, 117, 16);
            }
        }
    }

    private void side(Canvas c, Look l, String name, boolean white, float y) {
        int[] worth = {0, 1, 3, 3, 5, 9, 0};
        int ahead = 0;
        for (int p : l.board) ahead += p > 0 == white ? worth[Math.abs(p)] : -worth[Math.abs(p)];
        float size = c.textWidth(name, 7) < 52 ? 7 : 4.67F;
        c.text(name, 3, y + (7 - size) / 2, size, 0xFFFFFFFF);
        float x = 6 + c.textWidth(name, size);
        if (ahead > 0) c.text("+" + ahead, x + 2, y, 7, Ui.GREEN);
        ChessView.lost(c, l.board, !white, 76, y - 1, 8);
    }

    public int tapped(float x, float y) {
        Look l = this.last;
        if (l == null) return NOTHING;
        if (l.promoting != 0) {
            for (int i = 0; i < 4; i++) if (Stage.in(x, y, 20 + i * 25, 112, 24, 26)) return PROMOTE + CHOICES[i];
            return CANCEL;
        }
        if (Stage.onBack(x, y)) return BACK;
        if (y >= BUTTONS - 1 && y < BUTTONS + 22) return l.right == null ? x >= 20 && x < 120 ? LEFT : NOTHING : x < 70 ? LEFT : RIGHT;
        int col = (int)Math.floor((x - X) / CELL), row = (int)Math.floor((y - Y) / CELL);
        if (col < 0 || row < 0 || col > 7 || row > 7) return NOTHING;
        return l.flip ? row * 8 + 7 - col : (7 - row) * 8 + col;
    }
}
