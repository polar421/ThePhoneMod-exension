package dev.thephonemod.ui;

import dev.thephonemod.Config;
import dev.thephonemod.HandPhone;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.compat.Discs;
import dev.thephonemod.compat.GamePictures;
import dev.thephonemod.compat.PlaySounds;
import dev.thephonemod.games.BeatHop;
import dev.thephonemod.games.Bets;
import dev.thephonemod.games.BlockGame;
import dev.thephonemod.games.CatGrid;
import dev.thephonemod.games.CrossGame;
import dev.thephonemod.games.FlapGame;
import dev.thephonemod.games.Rewards;
import dev.thephonemod.games.RunGame;
import dev.thephonemod.games.SiegeGame;
import dev.thephonemod.games.SnakeGame;
import dev.thephonemod.games.Sweeper;
import dev.thephonemod.games.hd.BattleView;
import dev.thephonemod.games.hd.BlackjackStage;
import dev.thephonemod.games.hd.BlocksStage;
import dev.thephonemod.games.hd.Canvas;
import dev.thephonemod.games.hd.CatStage;
import dev.thephonemod.games.hd.CrossStage;
import dev.thephonemod.games.hd.DiggerStage;
import dev.thephonemod.games.hd.FlapStage;
import dev.thephonemod.games.hd.HopStage;
import dev.thephonemod.games.hd.Mc;
import dev.thephonemod.games.hd.PokerStage;
import dev.thephonemod.games.hd.PoolStage;
import dev.thephonemod.games.hd.RunStage;
import dev.thephonemod.games.hd.SiegeStage;
import dev.thephonemod.games.hd.Skin;
import dev.thephonemod.games.hd.SnakeStage;
import dev.thephonemod.games.hd.Stage;
import dev.thephonemod.games.hd.SweeperStage;
import dev.thephonemod.media.Images;
import dev.thephonemod.media.Skins;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;

abstract class StageScreens extends DiscordScreens {
    interface Touch {
        default void press(float x, float y) {
        }

        default void drag(float x, float y) {
        }

        default void release(float x, float y) {
        }

        default void second(float x, float y) {
        }
    }

    interface Painter {
        void paint(Canvas c, float dt);
    }

    private static final long FRAME_NANOS = 7500000L;
    private static final int MAX_PICTURES = 160;
    private static final int STATUS = 14;
    private static final Images.LiveTexture SHARP = new Images.LiveTexture("games/screen", false);
    private static final Images.LiveTexture SMOOTH = new Images.LiveTexture("games/screen_smooth", true);
    private static final Map<String, Picture> PICTURES = new LinkedHashMap<>(64, 0.75F, true);
    private static Canvas canvas;
    private static int pictureCount;
    private final Map<PhoneUiBase.App, Stage> stages = new EnumMap<>(PhoneUiBase.App.class);
    private PhoneUiBase.App paintedApp;
    private long paintedAt;
    private float paintMs;
    private boolean slow;
    private int viewK = 2;
    private boolean viewCut;
    private float viewX;
    private float viewY;
    private float viewW = 1.0F;
    private float viewH = 1.0F;
    private Touch touching;
    private Touch touchNow;
    final Stage.Phone gamePhone = new GamePhone();

    private static final class Picture {
        Images.LiveTexture tex;
        int age;
        int scale;
    }

    private Stage newStage(PhoneUiBase.App a) {
        return switch (a) {
            case BLOCKS -> new BlocksStage(this.gamePhone);
            case SNAKE -> new SnakeStage(this.gamePhone);
            case FLAP -> new FlapStage(this.gamePhone);
            case RUN -> new RunStage(this.gamePhone);
            case SIEGE -> new SiegeStage(this.gamePhone);
            case SWEEPER -> new SweeperStage(this.gamePhone);
            case DIGGER -> new DiggerStage(this.gamePhone);
            case HOP -> new HopStage(this.gamePhone);
            case PURRZLE -> new CatStage(this.gamePhone);
            case POOL -> new PoolStage(this.gamePhone);
            case JAYWALK -> new CrossStage(this.gamePhone);
            case BLACKJACK -> new BlackjackStage(this.gamePhone);
            case POKER -> new PokerStage(this.gamePhone);
            default -> null;
        };
    }

    private Stage stage(PhoneUiBase.App a) {
        Stage s = this.stages.get(a);
        if (s == null) {
            GamePictures.check();
            s = this.newStage(a);
            if (s != null) {
                this.stages.put(a, s);
            }
        }

        return s;
    }

    void drawStage(Gfx g) {
        GamePictures.check();
        Stage s = this.stage(this.app);
        if (this.touching != null && !this.leftHeld) {
            this.touching = null;
        }

        float[] m = this.mouseOnScreen();
        if (this.touching == null) {
            s.hover(m == null ? -1.0F : m[0], m == null ? -1.0F : m[1]);
        }

        this.disc(s.disc());
        this.paint(g, (c, dt) -> s.draw(c, dt, Compat.phoneOpen()));
        this.touch(new Touch() {
            @Override
            public void press(float x, float y) {
                s.hover(x, y);
                s.press(x, y);
            }

            @Override
            public void drag(float x, float y) {
                s.hover(x, y);
                s.drag(x, y);
            }

            @Override
            public void release(float x, float y) {
                s.release(x, y);
            }

            @Override
            public void second(float x, float y) {
                s.second(x, y);
            }
        });
    }

    @Override
    Bets.Round round() {
        Stage s = this.stages.get(this.app);
        return s == null ? super.round() : s.round();
    }

    void disc(String names) {
        if (names != null && Compat.phoneOpen() && Stage.musicOn(this.gamePhone)) {
            Discs.play(names);
        }
    }

    boolean stageKey(int key) {
        Stage s = this.stages.get(this.app);
        String disc = s != null ? s.disc() : this.app == PhoneUiBase.App.CARDS_PLAY ? BattleView.DISC : null;
        if (key == Stage.M && disc != null && !ThePhoneMod.isOpenKey(key)) {
            Stage.switchMusic(this.gamePhone, disc);
            return true;
        }

        return s != null && s.key(key);
    }

    boolean stageWheel(double amount) {
        Stage s = this.stages.get(this.app);
        if (s == null) {
            return false;
        }

        s.wheel((float)amount);
        return true;
    }

    boolean stageActive() {
        Stage s = this.stages.get(this.app);
        return s != null && Compat.phoneOpen() && s.busy();
    }

    boolean onGameScreen() {
        return this.touchNow != null && this.paintedApp == this.app;
    }

    private static int guiScale() {
        return Math.max(1, (int)Minecraft.getInstance().getWindow().getGuiScale());
    }

    private void place() {
        int gui = guiScale();
        float s = Math.min((float)this.sw / Stage.W, (float)(this.sh - STATUS) / (Stage.H - STATUS));
        int k = Math.max(2, Math.min(4, Math.round(s * gui)));
        if (gui > 4 && gui % 2 == 0 && s > 0.98F) {
            k = gui / 2;
        }

        if (this.slow) {
            k = 2;
        }

        this.viewK = k;
        int wide = Stage.W * k / gui - this.sw;
        int tall = Stage.H * k / gui - this.sh;
        this.viewCut = k == gui && wide >= 0 && wide <= 3 && tall >= 0 && tall <= 6;
        if (this.viewCut) {
            this.viewX = this.sx - wide * k / 2 / (float)k;
            this.viewY = this.sy;
            this.viewW = this.viewH = 1.0F;
        } else {
            this.viewX = this.sx;
            this.viewW = (float)this.sw / Stage.W;
            this.viewH = s;
            this.viewY = this.sy + this.sh - Stage.H * s;
        }
    }

    private float screenX(double x) {
        return (float)(x - this.viewX) / this.viewW;
    }

    private float screenY(double y) {
        return (float)(y - this.viewY) / this.viewH;
    }

    void paint(Gfx g, Painter p) {
        GamePictures.check();
        long now = System.nanoTime();
        boolean fresh = this.paintedApp != this.app;
        this.place();
        int k = this.viewK;
        if (canvas == null || canvas.k != k) {
            canvas = new Canvas(Stage.W, Stage.H, k);
            fresh = true;
        }

        boolean exact = this.viewCut || this.viewW == 1.0F && this.viewH == 1.0F && guiScale() % k == 0;
        Images.LiveTexture tex = exact ? SHARP : SMOOTH;
        if (fresh || now - this.paintedAt >= FRAME_NANOS || tex.width != canvas.w) {
            float dt = fresh ? 0.0F : Math.min(0.1F, (now - this.paintedAt) / 1.0E9F);
            this.paintedApp = this.app;
            this.paintedAt = now;
            canvas.reset();
            p.paint(canvas, dt);
            tex.show(canvas.px, canvas.w, canvas.h);
            float ms = (System.nanoTime() - now) / 1000000.0F;
            this.paintMs += (Math.min(ms, 60.0F) - this.paintMs) * 0.02F;
            if (this.paintMs > 11.0F) {
                this.slow = true;
            }
        }

        int w = tex.width;
        int h = tex.height;
        LightGfx.raw(g, () -> {
            if (this.viewCut) {
                g.image(tex.id, this.sx, this.sy, this.sw, this.sh, (w - this.sw * k) / 2, 0, this.sw * k, this.sh * k, w, h);
            } else {
                if (this.viewY > this.sy) {
                    g.stamp(tex.id, this.sx, this.sy, this.sw, this.viewY - this.sy + 0.5F, 0, 0, w, 1, w, h, -1);
                }

                g.stamp(tex.id, this.sx, this.viewY, this.sw, Stage.H * this.viewH, 0, 0, w, h, w, h, -1);
            }
        });
    }

    void picture(Gfx g, String key, int x, int y, int w, int h, Consumer<Canvas> painter) {
        GamePictures.check();
        int k = Math.max(2, Math.min(4, guiScale()));
        String name = key + "@" + w + "x" + h;
        Picture p = PICTURES.get(name);
        if (p == null || p.age != Mc.age() || p.scale != k) {
            if (p == null) {
                p = new Picture();
                p.tex = new Images.LiveTexture("games/picture_" + pictureCount++, false, true);
                PICTURES.put(name, p);
                if (PICTURES.size() > MAX_PICTURES) {
                    var oldest = PICTURES.values().iterator();
                    oldest.next().tex.clear();
                    oldest.remove();
                }
            }

            p.age = Mc.age();
            p.scale = k;
            Canvas c = new Canvas(w, h, k);
            painter.accept(c);
            p.tex.show(c.px, c.w, c.h);
        }

        Images.LiveTexture t = p.tex;
        LightGfx.raw(g, () -> g.image(t.id, x, y, w, h, 0, 0, t.width, t.height, t.width, t.height));
    }

    private float[] toScreen(double mx, double my) {
        float x = (float)mx;
        float y = (float)my;
        if (HandPhone.handMode() && !this.flatOverlay()) {
            float[] p = HandPhone.toPhone(mx, my);
            if (p == null) {
                return null;
            }

            x = p[0];
            y = p[1];
        }

        return new float[]{this.screenX(x), this.screenY(y)};
    }

    float[] mouseOnScreen() {
        float[] p = this.lastMouseX < 0 || !Compat.phoneOpen() ? null : this.toScreen(this.lastMouseX + 0.5, this.lastMouseY + 0.5);
        return p == null || p[0] < 0.0F || p[1] < 0.0F || p[0] >= Stage.W || p[1] >= Stage.H ? null : p;
    }

    void touch(Touch t) {
        this.touchNow = t;
        this.hitButton(this.sx, this.sy, this.sx + this.sw, this.sy + this.sh, 0, () -> {
            this.touching = t;
            t.press(this.screenX(this.clickX), this.screenY(this.clickY));
        });
        this.hitButton(
            this.sx, this.sy, this.sx + this.sw, this.sy + this.sh, 1,
            () -> t.second(this.screenX(this.clickX), this.screenY(this.clickY))
        );
    }

    boolean touchDrag(double mx, double my) {
        if (this.touching == null) {
            return false;
        }

        float[] p = this.toScreen(mx, my);
        if (p != null) {
            this.touching.drag(p[0], p[1]);
        }

        return true;
    }

    boolean touchRelease(double mx, double my) {
        Touch t = this.touching;
        if (t == null) {
            return false;
        }

        this.touching = null;
        float[] p = this.toScreen(mx, my);
        if (p == null) {
            p = new float[]{-1.0F, -1.0F};
        }

        t.release(p[0], p[1]);
        return true;
    }

    boolean jumpHeld() {
        return Compat.keyDown(44) || Compat.keyDown(82) || Compat.keyDown(26) || this.leftHeld;
    }

    @Override
    void onLeave(PhoneUiBase.App from) {
        super.onLeave(from);
        this.touching = null;
        this.touchNow = null;
        this.paintedApp = null;
    }

    private final class GamePhone implements Stage.Phone {
        private static int at(String key) {
            return Integer.parseInt(key.substring(key.lastIndexOf('.') + 1));
        }

        @Override
        public int get(String key) {
            return switch (key) {
                case "run" -> Config.runBest;
                case "flap" -> Config.flapBest;
                case "snake" -> Config.snakeBest;
                case "blocks" -> Config.blocksBest;
                case "sweeper" -> Config.sweeperLevel;
                case "sweeper.0" -> Config.sweeperEasy;
                case "sweeper.1" -> Config.sweeperMedium;
                case "sweeper.2" -> Config.sweeperHard;
                case "siege.open" -> Config.siegeUnlocked;
                case "purrzle.level" -> Config.gameInt(key, 1);
                default -> key.startsWith("siege.stars.") ? Config.siegeStars[at(key)] : key.startsWith("hop.") ? Config.hopBest[at(key)] : Config.gameInt(key, 0);
            };
        }

        @Override
        public void set(String key, int value) {
            if (key.equals("lines")) {
                Rewards.onBlocksLines(value);
                return;
            }

            if (key.equals("sweeper")) {
                Config.sweeperLevel = value;
            } else if (key.startsWith("hop.")) {
                Config.hopBest[at(key)] = value;
            } else {
                Config.setGameInt(key, value);
            }

            Config.save();
        }

        @Override
        public int coins() {
            return Config.coins;
        }

        @Override
        public int winnable() {
            return Bets.left();
        }

        @Override
        public void stake(int coins) {
            Rewards.spend(coins);
        }

        @Override
        public void payOut(int staked, int back) {
            Bets.payOut(staked, back);
        }

        @Override
        public boolean buyIn(String game, int coins) {
            Bets.cancel();
            return coins == 0 || Bets.left() > 0 && Bets.place(game, coins, 0);
        }

        @Override
        public int finished(Object game) {
            if (game instanceof RunGame r) {
                return Rewards.runOver(r);
            } else if (game instanceof FlapGame f) {
                return Rewards.flapOver(f);
            } else if (game instanceof SnakeGame s) {
                return Rewards.snakeOver(s);
            } else if (game instanceof SiegeGame s) {
                return Rewards.siegeOver(s);
            } else if (game instanceof BlockGame b) {
                Config.blocksBest = Math.max(Config.blocksBest, b.score());
                return Rewards.blocksOver(b.score());
            } else if (game instanceof Sweeper s) {
                return this.swept(s);
            } else if (game instanceof BeatHop h) {
                int coins = BeatHop.reward(BeatHop.LEVELS.indexOf(h.level));
                Rewards.earn(coins);
                return coins;
            } else if (game instanceof CatGrid p) {
                Config.setGameInt("purrzle.solved", Config.gameInt("purrzle.solved", 0) + 1);
                int coins = p.coins();
                Rewards.earn(coins);
                Config.save();
                return coins;
            } else if (game instanceof PoolStage.Result r) {
                return Rewards.poolOver(r.won(), r.skill());
            } else if (game instanceof CrossGame c) {
                return Rewards.crossOver(c);
            } else if (game instanceof BlackjackStage.Result r) {
                return Rewards.blackjackOver(r.won(), r.natural(), this.get("blackjack"));
            } else if (game instanceof PokerStage.Result r) {
                return Rewards.pokerOver(r.place());
            }

            return 0;
        }

        private int swept(Sweeper s) {
            int tenths = Math.max(1, Math.round(s.seconds(System.currentTimeMillis()) * 10.0F));
            int best = this.get("sweeper." + s.level.ordinal());
            if (best == 0 || tenths < best) {
                switch (s.level) {
                    case EASY -> Config.sweeperEasy = tenths;
                    case MEDIUM -> Config.sweeperMedium = tenths;
                    case HARD -> Config.sweeperHard = tenths;
                }
            }

            Rewards.earn(s.level.coins);
            Config.save();
            return s.level.coins;
        }

        @Override
        public void sound(String name) {
            PlaySounds.play(name);
        }

        @Override
        public void note(String instrument, float pitch, float volume) {
            PlaySounds.note(instrument, pitch, volume);
        }

        @Override
        public boolean held() {
            return StageScreens.this.jumpHeld();
        }

        @Override
        public void toast(String text) {
            StageScreens.this.toast(text);
        }

        @Override
        public void back() {
            StageScreens.this.goBack();
        }

        @Override
        public Skin skin() {
            return Skins.mine();
        }
    }
}
