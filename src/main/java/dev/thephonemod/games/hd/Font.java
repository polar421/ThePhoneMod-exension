package dev.thephonemod.games.hd;

final class Font {
    private static Scene3D.Tex sheet;
    private static final int[] WIDE = new int[256];

    private Font() {
    }

    private static Scene3D.Tex sheet() {
        Scene3D.Tex t = Mc.tex("font/ascii");
        if (t != sheet) {
            sheet = t;
            int cell = t.w() / 16;
            for (int ch = 0; ch < 256; ch++) {
                int last = -1;
                for (int x = cell - 1; x >= 0 && last < 0; x--) {
                    for (int y = 0; y < cell; y++) {
                        int i = (ch / 16 * cell + y) * t.w() + ch % 16 * cell + x;
                        if (i < t.px().length && t.px()[i] >>> 24 > 0) last = x;
                    }
                }
                WIDE[ch] = ch == ' ' ? 4 : Math.round((last + 1) * 8F / cell) + 1;
            }
        }
        return t;
    }

    static int width(String s) {
        sheet();
        int w = 0;
        for (int i = 0; i < s.length(); i++) w += WIDE[code(s.charAt(i))];
        return Math.max(0, w - 1);
    }

    private static int code(char c) {
        return c < 256 ? c : '?';
    }

    static void draw(Canvas c, String text, int x, int y, int s, int col) {
        Scene3D.Tex t = sheet();
        int cell = t.w() / 16, al = col >>> 24;
        for (int n = 0; n < text.length(); n++) {
            int ch = code(text.charAt(n)), wide = WIDE[ch] * s;
            if (ch != ' ') {
                for (int j = 0; j < 8 * s; j++) {
                    int sy = ch / 16 * cell + j * cell / (8 * s);
                    for (int i = 0; i < wide; i++) {
                        int at = sy * t.w() + ch % 16 * cell + i * cell / (8 * s);
                        if (i < 8 * s && at < t.px().length && t.px()[at] >>> 24 > 127) c.dotAt(x + i, y + j, col, al);
                    }
                }
            }
            x += wide;
        }
    }
}
