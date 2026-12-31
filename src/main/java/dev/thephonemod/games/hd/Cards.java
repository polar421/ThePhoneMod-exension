package dev.thephonemod.games.hd;

import dev.thephonemod.games.Deck;

// Playing cards out of the game's own letters and suits, and the ingots people bet with
final class Cards {
    static final int W = 26, H = 36, SMALL_W = 20, SMALL_H = 28;
    static final int[] WORTH = {5, 25, 100, 500, 1000};
    static final String[] MONEY = {"copper_ingot", "iron_ingot", "gold_ingot", "emerald", "diamond"};
    private static final int RED = 0xFFC4241C, BLACK = 0xFF202020, EDGE = 0xFF6E675C;
    // where spades, hearts, clubs and diamonds are in the font
    private static final int[] SUIT_X = {13, 15, 14, 0}, SUIT_Y = {17, 17, 17, 18};
    private static final Scene3D.Tex[] MADE = new Scene3D.Tex[106];
    private static int age = -1;

    private Cards() {
    }

    static int ink(int card) {
        return Deck.red(card) ? RED : BLACK;
    }

    static void suit(Canvas c, int suit, float x, float y, float size, int col) {
        if (suit == 2) {
            club(c, x, y, size / 8, col);
            return;
        }

        Scene3D.Tex t = Mc.part("font/nonlatin_european", 128, SUIT_X[suit] * 8, SUIT_Y[suit] * 8, 8, 8);
        c.tint(col);
        c.pic(t, x, y, size, size);
        c.tint(0xFFFFFFFF);
    }

    // the font's club looks too much like its spade
    private static void club(Canvas c, float x, float y, float s, int col) {
        c.rect(x + 2.5F * s, y, 2 * s, 3 * s, col);
        c.rect(x + 2 * s, y + 0.5F * s, 3 * s, 2 * s, col);
        for (int i = 0; i < 2; i++) {
            c.rect(x + (0.5F + i * 4) * s, y + 3 * s, 2 * s, 3 * s, col);
            c.rect(x + i * 4 * s, y + 3.5F * s, 3 * s, 2 * s, col);
        }
        c.rect(x + 3 * s, y + 3 * s, s, 4 * s, col);
        c.rect(x + 2 * s, y + 7 * s, 3 * s, s, col);
    }

    private static Canvas paper(int w, int h) {
        Canvas c = new Canvas(w, h, 1);
        c.rect(1, 0, w - 2, h, EDGE);
        c.rect(0, 1, w, h - 2, EDGE);
        c.tile(Mc.block("quartz_block_bottom"), 1, 1, w - 2, h - 2, 16);
        return c;
    }

    private static Scene3D.Tex face(int card, boolean small) {
        int w = small ? SMALL_W : W, h = small ? SMALL_H : H, col = ink(card), rank = Deck.rank(card), suit = Deck.suit(card);
        Canvas c = paper(w, h);
        c.text(Deck.name(card), 3, 3, 7, col, false);
        if (small) {
            suit(c, suit, 2, 11, 16, col);
            return new Scene3D.Tex(c.px, w, h);
        }
        suit(c, suit, w - 10, 3, 8, col);
        if (rank >= 9 && rank < 12) {
            // a villager, Alex and Steve with a golden helmet
            Scene3D.Tex t = rank == 9 ? Mc.part("entity/villager/villager", 64, 8, 8, 8, 10) : Mc.part(rank == 10 ? "entity/player/wide/alex" : "entity/player/wide/steve", 64, 8, 8, 8, 8);
            int tall = rank == 9 ? 20 : 16, y = rank == 9 ? 13 : 16;
            c.rect(4, y - 1, 18, tall + 2, col);
            c.pic(t, 5, y, 16, tall);
            if (rank == 9) c.pic(Mc.part("entity/villager/villager", 64, 26, 2, 2, 4), 11, y + 14, 4, 6);
            if (rank == 11) c.pic(Mc.part("entity/equipment/humanoid/gold|models/armor/gold_layer_1", 64, 8, 8, 8, 8), 5, y, 16, 16);
        } else {
            suit(c, suit, 5, 14, 16, col);
        }
        return new Scene3D.Tex(c.px, w, h);
    }

    private static Scene3D.Tex back(boolean small) {
        int w = small ? SMALL_W : W, h = small ? SMALL_H : H;
        Canvas c = paper(w, h);
        c.tile(Mc.block("red_glazed_terracotta"), 2, 2, w - 4, h - 4, 16, (w - 20) / 2F, (h - 20) / 2F);
        return new Scene3D.Tex(c.px, w, h);
    }

    static Scene3D.Tex tex(int card, boolean small) {
        if (age != Mc.age()) {
            java.util.Arrays.fill(MADE, null);
            age = Mc.age();
        }
        int i = (card < 0 ? 52 : card) + (small ? 53 : 0);
        if (MADE[i] == null) MADE[i] = card < 0 ? back(small) : face(card, small);
        return MADE[i];
    }

    // flip goes from 0, face down, to 1
    static void draw(Canvas c, int card, float x, float y, boolean small, float flip) {
        float w = small ? SMALL_W : W, h = small ? SMALL_H : H, wide = w * Math.max(0.04F, Math.abs((float)Math.cos(flip * Math.PI)));
        x += (w - wide) / 2;
        c.rect(x + 1, y + 1.4F, wide, h, 0x50000000);
        c.pic(tex(flip < 0.5F ? -1 : card, small), x, y, wide, h);
    }

    // a heap of ingots that is worth this much
    static void pile(Canvas c, int chips, float x, float y, float size, int most) {
        int[] all = new int[most];
        int n = 0;
        for (int i = WORTH.length - 1; i >= 0; i--) {
            for (int k = chips / WORTH[i]; k > 0 && n < most; k--) all[n++] = i;
            chips %= WORTH[i];
        }
        int per = n > 4 ? 3 : 2;
        for (int row = (n - 1) / per; row >= 0; row--) {
            int in = Math.min(per, n - row * per);
            for (int k = 0; k < in; k++) {
                c.pic(Mc.item(MONEY[all[row * per + k]]), x - size / 2 + (k - (in - 1) / 2F) * size * 0.55F, y - size - row * size * 0.32F, size, size);
            }
        }
    }

    static String money(int chips) {
        return String.format(java.util.Locale.ROOT, "%,d", chips);
    }
}
