package dev.phonelink.autoplay.vr;

import java.util.ArrayList;
import java.util.List;

/**
 * Virtual on-screen QWERTY keyboard. Coordinates are normalized display coordinates with y=0 at
 * the top of the screen, matching PhoneUi pixel layout. No allocations are made while typing.
 * <p>
 * The layout is built in "display width units" (screen width = 1, screen height = 2, because the
 * display is 1:2). The same gap value is used on both axes in those units, so horizontal and
 * vertical gaps are equal on screen, and every letter key has the same width.
 */
public final class PhoneVrKeyboard {
    public static final int ACTION_CHAR = 0;
    public static final int ACTION_BACKSPACE = 1;
    public static final int ACTION_ENTER = 2;
    public static final int ACTION_SPACE = 3;
    public static final int ACTION_HIDE = 4;
    public static final int ACTION_CAPS = 5;
    public static final int ACTION_LAYER = 6;

    /** Keyboard occupies the bottom 44% of the display. */
    public static final float PANEL_TOP = 0.56F;
    public static final float PANEL_BOTTOM = 1.0F;

    // Layout metrics in display width units (1.0 = screen width, 2.0 = screen height).
    private static final float MARGIN_X = 0.028F;
    private static final float GAP = 0.014F;
    private static final float KEY_WIDTH = (1.0F - 2.0F * MARGIN_X - 9.0F * GAP) / 10.0F;
    private static final float ROW_HEIGHT = 0.160F;
    private static final float WIDE = 1.5F * KEY_WIDTH;
    private static final float HIDE_WIDTH = 2.0F * KEY_WIDTH + GAP;
    // Vertical margins are computed so the four rows fill the panel evenly.
    private static final float TOP_MARGIN = (0.88F - 4.0F * ROW_HEIGHT - 3.0F * GAP) * 0.5F;

    // Normalized (y 0..1) values for rendering and hit tests.
    private static final float KEY_H = ROW_HEIGHT * 0.5F;
    private static final float ROW_STEP_Y = (ROW_HEIGHT + GAP) * 0.5F;
    private static final float FIRST_ROW_Y = PANEL_TOP + TOP_MARGIN * 0.5F;
    private static final float EDGE_HALF_GAP = GAP * 0.5F;

    public static final List<Key> LETTERS = buildLayout(false);
    public static final List<Key> SYMBOLS = buildLayout(true);

    private PhoneVrKeyboard() {
    }

    public static final class Key {
        public final String id;
        public final String label;
        public final float x;
        public final float y;
        public final float w;
        public final float h;
        public final int action;
        public final char ch;
        public final int keyCode;
        public final boolean symbolLayer;

        Key(String id, String label, float x, float y, float w, float h,
            int action, char ch, int keyCode, boolean symbolLayer) {
            this.id = id;
            this.label = label;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.action = action;
            this.ch = ch;
            this.keyCode = keyCode;
            this.symbolLayer = symbolLayer;
        }

        public boolean contains(float nx, float ny) {
            return nx >= x && nx <= x + w && ny >= y && ny <= y + h;
        }
    }

    /** X position of a normal-width key in column {@code slot} (0..9). */
    private static float colX(float slot) {
        return MARGIN_X + slot * (KEY_WIDTH + GAP);
    }

    private static List<Key> buildLayout(boolean symbols) {
        List<Key> keys = new ArrayList<>();
        float y0 = FIRST_ROW_Y;
        float y1 = y0 + ROW_STEP_Y;
        float y2 = y1 + ROW_STEP_Y;
        float y3 = y2 + ROW_STEP_Y;

        // Row 1: ten equal keys across the full width.
        addRow(keys, symbols ? "1234567890" : "qwertyuiop", MARGIN_X, y0, symbols);

        // Row 2: nine keys plus a full-size backspace key on the right.
        addRow(keys, symbols ? "-_:;()@#" : "asdfghjkl", MARGIN_X, y1, symbols);
        keys.add(new Key("backspace", "DEL", colX(9), y1, KEY_WIDTH, KEY_H,
                ACTION_BACKSPACE, '\0', 42, symbols));

        // Row 3: wide keys on both edges, seven equal keys in the middle.
        float row3X = MARGIN_X + EDGE_HALF_GAP;
        if (symbols) {
            keys.add(new Key("layer", "ABC", row3X, y2, WIDE, KEY_H, ACTION_LAYER, '\0', 0, true));
            addRow(keys, "!?/*+='", row3X + WIDE + GAP, y2, true);
            addKey(keys, "dot", ".", 1.0F - MARGIN_X - EDGE_HALF_GAP - WIDE, y2, WIDE, ACTION_CHAR, '.', true);
        } else {
            keys.add(new Key("caps", "Aa", row3X, y2, WIDE, KEY_H, ACTION_CAPS, '\0', 0, false));
            addRow(keys, "zxcvbnm", row3X + WIDE + GAP, y2, false);
            keys.add(new Key("layer", "123", 1.0F - MARGIN_X - EDGE_HALF_GAP - WIDE, y2, WIDE, KEY_H,
                    ACTION_LAYER, '\0', 0, false));
        }

        // Row 4: hide, space and done.
        float spaceX = MARGIN_X + HIDE_WIDTH + GAP;
        float spaceW = 1.0F - 2.0F * MARGIN_X - 2.0F * HIDE_WIDTH - 2.0F * GAP;
        keys.add(new Key("hide", "HIDE", MARGIN_X, y3, HIDE_WIDTH, KEY_H, ACTION_HIDE, '\0', 41, symbols));
        keys.add(new Key("space", "space", spaceX, y3, spaceW, KEY_H, ACTION_SPACE, ' ', 44, symbols));
        keys.add(new Key("enter", "DONE", 1.0F - MARGIN_X - HIDE_WIDTH, y3, HIDE_WIDTH, KEY_H,
                ACTION_ENTER, '\0', 40, symbols));
        return List.copyOf(keys);
    }

    private static void addKey(List<Key> keys, String id, String label, float x, float y, float w,
                               int action, char ch, boolean symbols) {
        keys.add(new Key(id, label, x, y, w, KEY_H, action, ch, 0, symbols));
    }

    private static void addRow(List<Key> keys, String chars, float startX, float y, boolean symbols) {
        for (int i = 0; i < chars.length(); i++) {
            char c = chars.charAt(i);
            float x = startX + i * (KEY_WIDTH + GAP);
            String id = (symbols ? "sym_" : "key_") + c;
            keys.add(new Key(id, String.valueOf(c), x, y, KEY_WIDTH, KEY_H, ACTION_CHAR, c, 0, symbols));
        }
    }

    public static List<Key> keys(boolean symbolsLayer) {
        return symbolsLayer ? SYMBOLS : LETTERS;
    }

    /** Returns the key under normalized coordinates, or null. */
    public static Key hit(boolean symbolsLayer, float nx, float ny) {
        for (Key k : keys(symbolsLayer)) {
            if (k.contains(nx, ny)) {
                return k;
            }
        }
        return null;
    }

    /** Resolves a key into the exact action passed to PhoneUi. */
    public static char character(Key key, boolean caps) {
        char c = key.ch;
        if (caps && c >= 'a' && c <= 'z') {
            return Character.toUpperCase(c);
        }
        return c;
    }
}
