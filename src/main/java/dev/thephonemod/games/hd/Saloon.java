package dev.thephonemod.games.hd;

// The room both card games are played in: a wall of books behind a table seen from above
final class Saloon {
    private static final float FAR = 22;

    private Saloon() {
    }

    // one block is this many phone pixels wide at the seats, and the point y blocks up is drawn at the height midY
    static void begin(Canvas c, Scene3D s, float block, float y, float midY) {
        float pitch = 0.1F;
        s.begin(c, (float)Math.toDegrees(2 * Math.atan(Stage.W / block / 2 / FAR)), midY / Stage.H, 0xFF000000, 900, 1000);
        s.camera(0, y + FAR * (float)Math.sin(pitch), -FAR * (float)Math.cos(pitch), 0, pitch, 0);
        Scene3D.Tex wood = Mc.block("dark_oak_planks"), log = Mc.block("dark_oak_log"), top = Mc.block("dark_oak_log_top"), books = Mc.block("bookshelf");
        int wide = (int)Math.ceil(Stage.W / block / 2) + 1;
        for (int x = -wide; x <= wide; x++) {
            boolean post = Math.floorMod(x, 3) == 0;
            for (int h = 0; h < 6; h++) {
                if (post) s.box(top, log, top, 0.62F, Scene3D.NORMAL, x - 0.5F, h, 1.3F, x + 0.5F, h + 1, 2.3F, 16);
                else s.cube(wood, h == 1 || h == 2 ? books : wood, wood, 0.66F, x - 0.5F, h, 1.5F);
            }
        }
    }

    static void lanterns(Scene3D s, float x, float y) {
        for (int i = -1; i <= 1; i += 2) {
            Props.chain(s, 0.8F, i * x, y, y + 4, 0.9F);
            Props.lantern(s, "lantern", i * x, y, 0.9F);
        }
    }

    static void table(Canvas c, String cloth, float y) {
        Scene3D.Tex wood = Mc.block("dark_oak_planks");
        float w = Stage.W, h = Stage.H;
        c.tile(Mc.block(cloth), 0, y, w, h - y, 16);
        c.rect(0, y, w, h - y, 0x28000000);
        c.tile(wood, 0, y, w, 7, 16);
        c.tile(wood, 0, y, 4, h - y, 16);
        c.tile(wood, w - 4, y, 4, h - y, 16);
        c.rect(0, y, w, 1, 0x30FFFFFF);
        c.rect(4, y + 7, w - 8, 2, 0x50000000);
        c.rect(4, y + 7, 1, h - y, 0x40000000);
        c.rect(w - 5, y + 7, 1, h - y, 0x40000000);
    }

    // words woven into the cloth
    static void print(Canvas c, String s, float y, float size) {
        c.text(s, (Stage.W - c.textWidth(s, size)) / 2, y, size, 0x60FFFFFF, false);
    }

    static void tag(Canvas c, String s, float midX, float y, int col) {
        float w = c.textWidth(s, 7) + 6;
        c.rect(midX - w / 2, y, w, 11, 0xB0000000);
        c.textMid(s, midX, y + 2, 7, col);
    }
}
