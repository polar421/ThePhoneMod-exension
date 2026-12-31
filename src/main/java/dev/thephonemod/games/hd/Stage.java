package dev.thephonemod.games.hd;

import dev.thephonemod.games.Bets;

public abstract class Stage {
    public static final int W = 140, H = 290;

    public interface Phone {
        int get(String key);

        void set(String key, int value);

        int finished(Object game);

        void sound(String name);

        default void note(String instrument, float pitch, float volume) {
        }

        default boolean held() {
            return false;
        }

        void toast(String text);

        void back();

        // phone coins, the ones cases cost
        int coins();

        int winnable();

        void stake(int coins);

        void payOut(int staked, int back);

        boolean buyIn(String game, int coins);

        Skin skin();
    }

    public static final int A = 4, D = 7, F = 9, R = 21, S = 22, W_KEY = 26, M = 16, SPACE = 44, RIGHT = 79, LEFT = 80, DOWN = 81, UP = 82;

    protected final Phone phone;
    protected float time;
    protected float overFor;
    protected float mouseX = -1, mouseY = -1;

    protected Stage(Phone phone) {
        this.phone = phone;
    }

    public abstract void draw(Canvas c, float dt, boolean running);

    public abstract boolean busy();

    public Bets.Round round() {
        return null;
    }

    public void press(float x, float y) {
    }

    public void drag(float x, float y) {
    }

    public void release(float x, float y) {
    }

    public void second(float x, float y) {
    }

    public void wheel(float amount) {
    }

    public void hover(float x, float y) {
        this.mouseX = x;
        this.mouseY = y;
    }

    public boolean key(int code) {
        return false;
    }

    protected static boolean in(float x, float y, float x0, float y0, float w, float h) {
        return x >= x0 && x < x0 + w && y >= y0 && y < y0 + h;
    }

    protected boolean hot(float x, float y, float w, float h) {
        return in(this.mouseX, this.mouseY, x, y, w, h);
    }

    protected void backButton(Canvas c) {
        Ui.button(c, 3, 16, 16, 16, null, this.hot(3, 16, 16, 16));
        c.pic(Mc.tex("gui/sprites/widget/page_backward"), 4, 20, 14, 8);
    }

    protected static boolean onBack(float x, float y) {
        return in(x, y, 0, 13, 22, 22);
    }

    public String disc() {
        return null;
    }

    public static boolean musicOn(Phone phone) {
        return phone.get("music.off") == 0;
    }

    public static void switchMusic(Phone phone, String disc) {
        boolean on = !musicOn(phone);
        phone.set("music.off", on ? 0 : 1);
        phone.sound("tap");
        StringBuilder name = new StringBuilder();
        for (String word : known(disc).split("_")) name.append(' ').append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        phone.toast(on ? "Music on:" + name : "Music off");
    }

    private static String known(String names) {
        String[] all = names.split("\\|");
        for (String n : all) {
            if (Mc.has("item/music_disc_" + n)) return n;
        }
        return all[0];
    }

    static void musicButton(Canvas c, String disc, boolean on, float x, float y, boolean hot) {
        Ui.button(c, x, y, 16, 16, null, hot);
        c.pic(Mc.item("music_disc_" + known(disc)), x, y, 16, 16);
        if (!on) c.pic(Mc.item("barrier"), x, y, 16, 16);
    }

    protected void musicButton(Canvas c) {
        musicButton(c, this.disc(), musicOn(this.phone), W - 19, 16, this.hot(W - 19, 16, 16, 16));
    }

    protected static boolean onMusic(float x, float y) {
        return in(x, y, W - 22, 13, 22, 22);
    }

    private static final float BUTTONS = 172;

    protected void results(Canvas c, String title, boolean won, String score, boolean record, String below, String line, int coins, String again) {
        if (this.overFor < 0.7F) return;
        c.rect(0, 0, W, H, won ? 0xB0101010 : 0x60500000, won ? 0xC0101010 : 0xA0803030);
        float mid = W / 2F;
        c.textMid(title, mid, 84, c.textWidth(title, 14) < W - 8 ? 14 : 9.33F, 0xFFFFFFFF);
        if (score != null) {
            String s = "Score: ";
            float w = c.textWidth(s + score, 7), x = mid - w / 2;
            c.text(s, x, 108, 7, 0xFFFFFFFF);
            c.text(score, x + c.textWidth(s, 7) + 4, 108, 7, Ui.GOLD);
        }
        c.textMid(record ? "New best!" : below, mid, 121, 7, record ? Ui.GREEN : Ui.GREY);
        c.textMid(line, mid, 137, c.textWidth(line, 7) < W - 8 ? 7 : 4.67F, 0xFFFFFFFF);
        if (coins > 0) {
            String s = "+" + coins + (coins == 1 ? " coin" : " coins");
            float w = c.textWidth(s, 7) + 13, x = mid - w / 2;
            c.pic(Mc.item("gold_nugget"), x - 2, 147, 12, 12);
            c.text(s, x + 12, 150, 7, Ui.GOLD);
        }
        boolean on = this.overFor > 1.5F;
        Ui.button(c, 20, BUTTONS, 100, 20, again, this.hot(20, BUTTONS, 100, 20), on);
        Ui.button(c, 20, BUTTONS + 24, 100, 20, "Done", this.hot(20, BUTTONS + 24, 100, 20), on);
        if (this.disc() != null) this.musicButton(c);
    }

    protected void results(Canvas c, String title, boolean won, int score, int best, String line, int coins) {
        this.results(c, title, won, String.format("%,d", score), score > 0 && score >= best, "Best: " + String.format("%,d", best), line, coins, "Play again");
    }

    protected int resultsTap(float x, float y) {
        if (this.overFor < 1.5F || x < 20 || x > 120) return 0;
        return y >= BUTTONS && y < BUTTONS + 22 ? 1 : y >= BUTTONS + 22 && y < BUTTONS + 46 ? 2 : 0;
    }

    protected static void paused(Canvas c) {
        c.rect(0, 0, W, H, 0xA0101010);
        c.textMid("Game paused", W / 2F, H / 2F - 6, 7, 0xFFFFFFFF);
    }

    protected static int sky(float up, float night) {
        int day = Canvas.mix(0xFFC0D8FF, 0xFF78A7FF, Math.min(1, up * 1.6F)), dark = Canvas.mix(0xFF0B0D18, 0xFF04050C, up);
        return Canvas.mix(day, dark, night);
    }

    protected static void skyFill(Canvas c, float horizon, float night) {
        for (int y = 0; y < c.h; y++) java.util.Arrays.fill(c.px, y * c.w, (y + 1) * c.w, sky(Math.max(0, 1 - y / (c.k * horizon)), night));
    }

    protected static void sun(Canvas c, float x, float y, float size, boolean moon) {
        Scene3D.Tex t = moon ? Mc.has("environment/celestial/moon/full_moon") ? Mc.tex("environment/celestial/moon/full_moon") : Mc.part("environment/moon_phases", 128, 0, 0, 32, 32) : Mc.tex("environment/celestial/sun|environment/sun");
        int x0 = Math.round((x - size / 2) * c.k), y0 = Math.round((y - size / 2) * c.k), n = Math.round(size * c.k);
        for (int j = Math.max(0, -y0); j < n && y0 + j < c.h; j++) {
            for (int i = Math.max(0, -x0); i < n && x0 + i < c.w; i++) {
                int col = t.px()[j * t.h() / n * t.w() + i * t.w() / n], at = (y0 + j) * c.w + x0 + i, o = c.px[at];
                int r = Math.min(255, (o >> 16 & 255) + (col >> 16 & 255)), g = Math.min(255, (o >> 8 & 255) + (col >> 8 & 255)), b = Math.min(255, (o & 255) + (col & 255));
                c.px[at] = 0xFF000000 | r << 16 | g << 8 | b;
            }
        }
    }
}
