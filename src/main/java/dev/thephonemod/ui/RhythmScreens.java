package dev.thephonemod.ui;

import dev.thephonemod.Config;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.compat.PlaySounds;
import dev.thephonemod.games.Bets;
import dev.thephonemod.games.Rewards;
import dev.thephonemod.games.Rhythm;
import dev.thephonemod.games.hd.KeybeatView;
import dev.thephonemod.media.SongPlayer;
import dev.thephonemod.net.RhythmBoard;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;

abstract class RhythmScreens extends AdminScreens {
    static final int RHYTHM_COLOR = 0xFF7B4FE0;
    private static final int[] DIFF_COLORS = new int[]{0xFF7EE0FF, 0xFF7CFC9A, -8090, 0xFFFFC04D, 0xFFFF8A4D, 0xFFFF6B6B, 0xFFE05BFF, 0xFFB388FF};
    private static final Map<String, short[]> SONG_CACHE = new LinkedHashMap<String, short[]>(4, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Entry<String, short[]> e) {
            return this.size() > 2;
        }
    };
    Rhythm.Song rhythmSong;
    String rhythmBoardSong;
    private Rhythm.Chart rhythmChart;
    public Rhythm.Play rhythmPlay;
    private SongPlayer rhythmPlayer;
    private CompletableFuture<short[]> rhythmLoading;
    private final boolean[] laneDown = new boolean[4];
    private final double[] laneFlash = new double[4];
    private final KeybeatView keybeatView = new KeybeatView();
    private int laneTouched = -1;
    private boolean rhythmResults;
    private static final Bets.Offer[] KEYBEAT_BETS = {
        new Bets.Offer("Clear the next song", 1.3),
        new Bets.Offer("Clear it with 90% accuracy", 2, Bets.Rule.OVER, 9000),
        new Bets.Offer("Clear it with 97% accuracy", 4, Bets.Rule.OVER, 9700)
    };
    private boolean rhythmNewBest;
    private boolean rhythmSent;
    private boolean rhythmStoppedEarly;
    private int rhythmCoins;
    private double rhythmClock;
    public double rhythmAutoOffset = Double.NaN;

    private static int speed() {
        return Math.max(1, Math.min(15, Config.gameInt("keybeat.speed", 7)));
    }

    static float keybeatVolume() {
        return Math.max(0, Math.min(100, Config.gameInt("keybeat.volume", 100))) / 100.0F;
    }

    private static int offsetMs() {
        return Math.max(-300, Math.min(300, Config.gameInt("keybeat.offset", 0)));
    }

    @Override
    Bets.Round round() {
        if (this.app == PhoneUiBase.App.RHYTHM) {
            return noFail() ? null : Bets.Round.menu("Keybeat", KEYBEAT_BETS);
        }

        Rhythm.Play p = this.app == PhoneUiBase.App.RHYTHM_PLAY ? this.rhythmPlay : null;
        if (p == null) {
            return super.round();
        }

        if (p.noFail) {
            return null;
        }

        boolean cleared = !p.failed && !this.rhythmStoppedEarly && p.judged() >= p.chart.judgements();
        Bets.End end = !this.rhythmResults ? null : cleared ? Bets.End.WON : Bets.End.LOST;
        return Bets.Round.of("Keybeat", p, true, end, (long)(p.accuracy() * 100), KEYBEAT_BETS);
    }

    private static boolean noFail() {
        return Config.gameInt("keybeat.nofail", 0) == 1;
    }

    static int[] rhythmBest(String song) {
        String v = Config.games.get("keybeat.best." + song);
        if (v == null) {
            return null;
        }

        String[] p = v.split(",");
        if (p.length != 6) {
            return null;
        }

        int[] out = new int[6];

        try {
            for (int i = 0; i < 6; i++) {
                out[i] = Integer.parseInt(p[i].trim());
            }

            return out;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    boolean arcadeActive() {
        return this.app == PhoneUiBase.App.RHYTHM_PLAY && this.rhythmPlay != null && !this.rhythmResults || super.arcadeActive();
    }

    void drawRhythmMenu(Gfx g) {
        this.stopRhythm();
        int top = this.header(g, "Keybeat", true);
        int btm = this.sy + this.sh - 34;
        g.scissor(this.sx, top, this.sx + this.sw, btm);
        int firstHit = this.hits.size();
        int y = top + 4 - this.scroll;
        int vol = Math.round(keybeatVolume() * 100.0F);
        y = this.slider(
            g,
            y,
            "keybeat.volume",
            "Music volume",
            vol == 0 ? "Muted" : vol + "%",
            keybeatVolume(),
            false,
            v -> Config.setGameInt("keybeat.volume", Math.round(v * 20.0F) * 5),
            null,
            null
        );

        for (int i = 0; i < Rhythm.SONGS.size(); i++) {
            Rhythm.Song s = Rhythm.SONGS.get(i);
            int h = 28;
            int dc = DIFF_COLORS[s.level() - 1];
            roundRect(g, this.sx + 4, y, this.sw - 8, h, 6, 0xFF1C1C22);
            g.fill(this.sx + 4, y + 3, this.sx + 6, y + h - 3, dc);
            g.textScaled("§l" + s.name(), this.sx + 10, y + 4, 0.75F, -1);
            int bx = this.sx + this.sw - 24;
            g.textScaled(this.ellipsize(s.mood() + " · " + s.bpm() + " BPM", (int)((bx - this.sx - 40) / 0.5F)), this.sx + 10, y + 13, 0.5F, 0xFF9A9AA4);
            g.textScaled(s.difficulty(), this.sx + 10, y + 20, 0.55F, dc);
            int[] best = rhythmBest(s.id());
            if (best != null) {
                String gr = Rhythm.grade(best[1], best[2], best[3], best[4]);
                this.centeredScaled(g, "§l" + gr, bx - 11, y + 12, 0.9F, Rhythm.gradeColor(gr));
                String sc = String.format("%,d", best[0]);
                g.textScaled(sc, this.sx + this.sw * 0.55F - this.font().width(sc) * 0.25F, y + 20, 0.5F, 0xFF9A9AA4);
            } else {
                this.centeredScaled(g, "New", bx - 11, y + 13, 0.5F, 0xFF9E9EAA);
            }

            roundRect(g, bx, y + 7, 18, 14, 4, 0xFF34303F);
            Icons.centered(g, Icons.TROPHY, bx + 9, y + 14, 9.0F, 0xFFFFC300);
            this.hit(bx, y + 5, bx + 18, y + 23, () -> this.openRhythmBoard(s.id()));
            this.hit(this.sx + 4, y, bx - 2, y + h, () -> this.startRhythm(s));
            y += h + 4;
        }

        g.endScissor();
        int cont = y + this.scroll - top;
        this.scroll = Math.min(this.scroll, Math.max(0, cont - (btm - top)));
        this.clipHits(firstHit, top, btm);
        int r1 = this.sy + this.sh - 31;
        int bw = 10;
        int half = (this.sw - 12) / 2;
        this.button(g, this.sx + 6, r1, bw, 11, "-", 0xFF2A2A32, -1, () -> this.setRhythm("keybeat.speed", speed() - 1));
        this.centeredScaled(g, "Speed " + speed(), this.sx + 6 + half / 2, r1 + 3, 0.55F, -1);
        this.button(g, this.sx + 6 + half - bw - 2, r1, bw, 11, "+", 0xFF2A2A32, -1, () -> this.setRhythm("keybeat.speed", speed() + 1));
        int ox = this.sx + 6 + half + 2;
        this.button(g, ox, r1, bw, 11, "-", 0xFF2A2A32, -1, () -> this.setRhythm("keybeat.offset", offsetMs() - 10));
        this.centeredScaled(g, (offsetMs() >= 0 ? "+" : "") + offsetMs() + "ms", ox + half / 2, r1 + 3, 0.55F, -1);
        this.button(g, ox + half - bw - 2, r1, bw, 11, "+", 0xFF2A2A32, -1, () -> this.setRhythm("keybeat.offset", offsetMs() + 10));
        int r2 = r1 + 14;
        this.button(
            g,
            this.sx + 6,
            r2,
            (this.sw - 14) / 2,
            11,
            noFail() ? "No fail: on" : "No fail: off",
            noFail() ? 0xFF4A3A20 : 0xFF2A2A32,
            noFail() ? 0xFFFFD54F : 0xFF9A9AA4,
            () -> this.setRhythm("keybeat.nofail", noFail() ? 0 : 1)
        );
        int kx = this.sx + 8 + (this.sw - 14) / 2;
        int kw = this.sw - 14 - (this.sw - 14) / 2;
        String keys = laneKeyName(0) + " " + laneKeyName(1) + " " + laneKeyName(2) + " " + laneKeyName(3);
        if (this.font().width("Keys: " + keys) * 0.5F <= kw - 4) {
            keys = "Keys: " + keys;
        }

        roundRect(g, kx, r2, kw, 11, 4, 0xFF2A2A32);
        this.centeredScaled(g, keys, kx + kw / 2, r2 + 3, Math.min(0.55F, (float)(kw - 4) / Math.max(1, this.font().width(keys))), -1);
        this.hit(kx, r2, kx + kw, r2 + 11, () -> this.go(PhoneUiBase.App.RHYTHM_KEYS));
    }

    static String laneKeyName(int lane) {
        String n = StackerScreens.shortKeyName(Config.keybeatKeys[lane]);
        return n.length() == 1 ? n.toUpperCase(Locale.ROOT) : n;
    }

    void drawRhythmKeys(Gfx g) {
        int top = this.header(g, "Keys", true);
        int y = top + 5;
        String hint = this.bindingAction >= 0 ? "Press a key for lane " + (this.bindingAction + 1) + " - Esc cancels" : "Tap a lane to change its key";
        this.centeredScaled(
            g, hint, this.sx + this.sw / 2, y, Math.min(0.6F, (float)(this.sw - 6) / this.font().width(hint)), this.bindingAction >= 0 ? 0xFFFFD54F : 0xFF5E5E68
        );
        y += 12;
        int lw = Math.min(24, (this.sw - 16) / 4);
        int fx = this.sx + (this.sw - lw * 4) / 2;

        for (int l = 0; l < 4; l++) {
            int x = fx + l * lw + 1;
            int slot = l;
            boolean waiting = this.bindingAction == l;
            roundRect(g, x, y, lw - 2, 34, 3, waiting ? 0xFF4A3F10 : 0xFF1C1A26);
            this.centeredScaled(g, "Lane " + (l + 1), x + (lw - 2) / 2, y + 4, 0.45F, 0xFF9A9AA4);
            String kn = waiting ? "..." : laneKeyName(l);
            roundRect(g, x + 1, y + 16, lw - 4, 14, 3, waiting ? 0xFFFFD54F : 0xFF6F64A8);
            this.centeredScaled(
                g, kn, x + (lw - 2) / 2, y + 20, Math.max(0.4F, Math.min(0.7F, (float)(lw - 7) / Math.max(1, this.font().width(kn)))), waiting ? 0xFF101018 : -1
            );
            this.hit(x, y, x + lw - 2, y + 34, () -> this.bindingAction = this.bindingAction == slot ? -1 : slot);
        }

        y += 42;
        String note = "Taking another lane's key swaps the two";
        this.centeredScaled(g, note, this.sx + this.sw / 2, y, Math.min(0.55F, (float)(this.sw - 10) / this.font().width(note)), 0xFF5E5E68);
        y += 12;
        boolean isDefault = Arrays.equals(Config.keybeatKeys, Config.KEYBEAT_DEFAULT_KEYS);
        this.button(g, this.sx + 6, y, this.sw - 12, 14, "Reset to D F J K", isDefault ? 0xFF26262C : 0xFF3A3A42, isDefault ? 0xFF5E5E68 : -1, () -> {
            System.arraycopy(Config.KEYBEAT_DEFAULT_KEYS, 0, Config.keybeatKeys, 0, Config.keybeatKeys.length);
            this.bindingAction = -1;
            Config.save();
            this.toast("Keys: D F J K");
        });
    }

    void rhythmBind(int key) {
        int lane = this.bindingAction;
        this.bindingAction = -1;
        if (lane >= 0 && lane < Config.keybeatKeys.length && key != 41 && key > 0) {
            int[] k = Config.keybeatKeys;

            for (int i = 0; i < k.length; i++) {
                if (i != lane && k[i] == key) {
                    k[i] = k[lane];
                }
            }

            k[lane] = key;
            Config.save();
        }
    }

    private void setRhythm(String key, int v) {
        Config.setGameInt(key, v);
        Config.setGameInt(key, key.endsWith("speed") ? speed() : (key.endsWith("offset") ? offsetMs() : v));
        Config.save();
    }

    void startRhythm(Rhythm.Song s) {
        this.stopRhythm();
        this.rhythmSong = s;
        this.rhythmChart = Rhythm.chart(s);
        this.rhythmPlay = new Rhythm.Play(this.rhythmChart, noFail());
        this.rhythmResults = false;
        this.rhythmNewBest = false;
        this.rhythmSent = false;
        this.rhythmStoppedEarly = false;
        this.rhythmCoins = 0;
        this.rhythmClock = 0.0;
        Arrays.fill(this.laneDown, false);
        Arrays.fill(this.laneFlash, -9.0);
        short[] cached;
        synchronized (SONG_CACHE) {
            cached = SONG_CACHE.get(s.id());
        }

        this.rhythmLoading = cached != null ? CompletableFuture.completedFuture(cached) : CompletableFuture.supplyAsync(() -> {
            short[] pcm = Rhythm.render(s);
            synchronized (SONG_CACHE) {
                SONG_CACHE.put(s.id(), pcm);
                return pcm;
            }
        });
        RhythmBoard.request(s.id());
        if (this.app != PhoneUiBase.App.RHYTHM_PLAY) {
            this.go(PhoneUiBase.App.RHYTHM_PLAY);
        }
    }

    private void stopRhythm() {
        if (this.rhythmPlayer != null) {
            this.rhythmPlayer.stop();
        }

        this.rhythmPlayer = null;
    }

    private double rhythmNow() {
        return this.rhythmPlayer == null ? 0.0 : this.rhythmPlayer.clock() - offsetMs() / 1000.0;
    }

    boolean rhythmKey(int key) {
        if (this.app == PhoneUiBase.App.RHYTHM_PLAY && this.rhythmPlay != null && !this.rhythmResults && this.rhythmPlayer != null) {
            int l = laneFor(key);
            if (l < 0) {
                return false;
            }

            if (!this.laneDown[l]) {
                this.lanePress(l);
            }

            return true;
        } else {
            return false;
        }
    }

    static int laneFor(int key) {
        for (int l = 0; l < 4; l++) {
            if (key == Config.keybeatKeys[l]) {
                return l;
            }
        }

        return -1;
    }

    private void lanePress(int l) {
        this.laneDown[l] = true;
        double t = this.rhythmNow();
        this.laneFlash[l] = t;
        this.rhythmPlay.press(l, t);
    }

    void drawRhythmPlay(Gfx g) {
        if (this.rhythmSong == null || this.rhythmPlay == null) {
            this.goBack();
        } else if (this.rhythmResults) {
            this.drawRhythmResults(g);
        } else {
            Rhythm.Play p = this.rhythmPlay;
            if (this.rhythmPlayer == null) {
                g.fill(this.sx, this.sy, this.sx + this.sw, this.sy + this.sh, 0xFF0D0B14);
                if (this.rhythmLoading == null || !this.rhythmLoading.isDone()) {
                    this.centeredScaled(g, "Composing " + this.rhythmSong.name() + "...", this.sx + this.sw / 2, this.sy + this.sh / 2 - 4, 0.75F, -1);
                    return;
                }

                short[] pcm = this.rhythmLoading.getNow(null);
                if (pcm == null) {
                    this.toast("Couldn't make that song");
                    this.goBack();
                    return;
                }

                this.rhythmPlayer = new SongPlayer(pcm, 44100);
                this.rhythmPlayer.gain = keybeatVolume();
                this.rhythmPlayer.start();
            }

            if (!this.rhythmPlayer.playing() && !p.done()) {
                this.rhythmStoppedEarly = true;
                this.finishRhythm();
                return;
            }

            double t = this.rhythmNow();
            this.rhythmClock = t;
            boolean auto = !Double.isNaN(this.rhythmAutoOffset);
            if (auto) {
                this.autoPlay(t);
            } else {
                for (int l = 0; l < 4; l++) {
                    boolean down = Compat.keyDown(Config.keybeatKeys[l]) || l == this.laneTouched;
                    if (down && !this.laneDown[l]) {
                        this.lanePress(l);
                    }

                    if (!down && this.laneDown[l]) {
                        this.laneDown[l] = false;
                        p.release(l, t);
                    }
                }
            }

            p.update(t);
            String[] keys = new String[4];

            for (int l = 0; l < 4; l++) {
                keys[l] = laneKeyName(l);
            }

            this.paint(g, (canvas, dt) -> this.keybeatView.draw(canvas, p, t, (70 + speed() * 22) / 20.0F, this.laneDown, this.laneFlash, keys, dt));
            this.touch(new StageScreens.Touch() {
                @Override
                public void press(float x, float y) {
                    if (RhythmScreens.this.keybeatView.onExit(x, y)) {
                        PlaySounds.play("tap");
                        RhythmScreens.this.goBack();
                        return;
                    }

                    int l = RhythmScreens.this.keybeatView.lane(x, y);
                    if (l >= 0 && !RhythmScreens.this.laneDown[l]) {
                        RhythmScreens.this.laneTouched = l;
                        RhythmScreens.this.lanePress(l);
                    }
                }

                @Override
                public void release(float x, float y) {
                    RhythmScreens.this.laneTouched = -1;
                }
            });
            if (!Minecraft.getInstance().mouseHandler.isLeftPressed()) {
                this.laneTouched = -1;
            }

            if (p.failed || p.done() && t > this.rhythmChart.last() + 1.2) {
                this.finishRhythm();
            }
        }
    }

    private void autoPlay(double t) {
        Rhythm.Chart c = this.rhythmChart;
        Rhythm.Play p = this.rhythmPlay;

        for (int i = 0; i < c.notes() && !(c.time()[i] > t + 0.2); i++) {
            int l = c.lane()[i];
            if (p.head[i] == 0 && t >= c.time()[i] + this.rhythmAutoOffset) {
                this.laneDown[l] = true;
                this.laneFlash[l] = t;
                p.press(l, c.time()[i] + this.rhythmAutoOffset);
            }

            if (p.holding[l] == i && t >= c.end()[i]) {
            }
        }

        for (int l = 0; l < 4; l++) {
            if (this.laneDown[l] && p.holding[l] < 0 && t - this.laneFlash[l] > 0.08) {
                this.laneDown[l] = false;
            }
        }
    }

    private void finishRhythm() {
        this.stopRhythm();
        this.rhythmResults = true;
        Rhythm.Play p = this.rhythmPlay;
        boolean cleared = !p.failed && !this.rhythmStoppedEarly && p.judged() >= p.chart.judgements();
        if (!cleared) {
            ThePhoneMod.playClick(0.5F);
        } else {
            int[] best = rhythmBest(this.rhythmSong.id());
            int score = p.score();
            String grade = Rhythm.grade(p.perfect, p.great, p.good, p.miss);
            if (!p.noFail && (best == null || score > best[0])) {
                this.rhythmNewBest = true;
                Config.games
                    .put("keybeat.best." + this.rhythmSong.id(), score + "," + p.perfect + "," + p.great + "," + p.good + "," + p.miss + "," + p.maxCombo);
                this.rhythmCoins = best == null ? Rhythm.coins(this.rhythmSong, grade) : Math.max(5, Rhythm.coins(this.rhythmSong, grade) / 2);
                Rewards.earn(this.rhythmCoins);
            }

            Config.setGameInt("keybeat.clears", Config.gameInt("keybeat.clears", 0) + 1);
            Config.save();
            if (!p.noFail) {
                this.rhythmSent = RhythmBoard.submit(this.rhythmSong.id(), p.perfect, p.great, p.good, p.miss, p.maxCombo);
            }

            ThePhoneMod.playMessage();
        }
    }

    private void drawRhythmResults(Gfx g) {
        Rhythm.Play p = this.rhythmPlay;
        Rhythm.Song s = this.rhythmSong;
        int top = this.header(g, s.name(), true);
        boolean cleared = !p.failed && !this.rhythmStoppedEarly && p.judged() >= p.chart.judgements();
        int y = top + 6;
        if (!cleared) {
            this.centeredScaled(g, "§l" + (this.rhythmStoppedEarly ? "Stopped" : "Failed"), this.sx + this.sw / 2, y + 6, 1.6F, 0xFFFF6B6B);
            this.centeredScaled(
                g,
                this.rhythmStoppedEarly ? "The song stopped when the phone was put away" : "Too many misses. Try No fail to practise.",
                this.sx + this.sw / 2,
                y + 26,
                0.55F,
                0xFF9A9AA4
            );
            this.centeredScaled(
                g,
                String.format("Got %d%% of the way", (int)Math.round(100.0 * Math.min(1.0, this.rhythmClock / (p.chart.last() + 0.01)))),
                this.sx + this.sw / 2,
                y + 36,
                0.6F,
                -1
            );
            y += 52;
        } else {
            String gr = Rhythm.grade(p.perfect, p.great, p.good, p.miss);
            this.centeredScaled(g, "§l" + gr, this.sx + this.sw / 2, y + 2, 2.4F, Rhythm.gradeColor(gr));
            y += 26;
            this.centeredScaled(g, "§l" + String.format("%,d", p.score()), this.sx + this.sw / 2, y, 1.0F, -1);
            y += 11;
            this.centeredScaled(g, String.format("%.2f%% · best combo %d", p.accuracy(), p.maxCombo), this.sx + this.sw / 2, y, 0.6F, 0xFF9A9AA4);
            y += 9;
            if (this.rhythmNewBest) {
                this.centeredScaled(g, "New best!" + (this.rhythmCoins > 0 ? " +" + this.rhythmCoins + " coins" : ""), this.sx + this.sw / 2, y, 0.6F, 0xFFFFD54F);
            } else if (p.noFail) {
                this.centeredScaled(g, "No fail: not counted", this.sx + this.sw / 2, y, 0.55F, 0xFFFFD54F);
            }

            y += 11;
        }

        String[] nameList = new String[]{"Perfect", "Great", "Good", "Miss"};
        int[] counts = new int[]{p.perfect, p.great, p.good, p.miss};
        int[] cols = new int[]{0xFF9EF0FF, 0xFF7CFC9A, -8090, 0xFFFF6B6B};
        int cw = (this.sw - 12) / 4;

        for (int i = 0; i < 4; i++) {
            int x = this.sx + 6 + i * cw;
            roundRect(g, x + 1, y, cw - 2, 20, 4, 0xFF1C1C22);
            this.centeredScaled(g, String.valueOf(counts[i]), x + cw / 2, y + 3, 0.75F, cols[i]);
            this.centeredScaled(g, nameList[i], x + cw / 2, y + 12, 0.5F, 0xFF9A9AA4);
        }

        y += 25;
        RhythmBoard.Board b = RhythmBoard.boards.get(s.id());
        if (cleared && !p.noFail) {
            String line;
            if (!RhythmBoard.offered) {
                line = ThePhoneMod.relay.online() ? "This relay doesn't keep Keybeat boards" : "Not connected: score kept on this phone";
            } else if (b != null && this.rhythmSent) {
                line = b.yourRank() > 0 ? "Online: #" + b.yourRank() + " on " + s.name() : "Online: not placed yet";
            } else {
                line = "Sending your score...";
            }

            this.centeredScaled(g, line, this.sx + this.sw / 2, y, 0.6F, -1);
        }

        y += 12;
        int bw = (this.sw - 16) / 3;
        this.button(g, this.sx + 6, this.sy + this.sh - 20, bw, 13, "Retry", 0xFF7B4FE0, -1, () -> this.startRhythm(s));
        this.button(g, this.sx + 8 + bw, this.sy + this.sh - 20, bw, 13, "Board", 0xFF34303F, -1, () -> this.openRhythmBoard(s.id()));
        this.button(g, this.sx + 10 + 2 * bw, this.sy + this.sh - 20, bw, 13, "Songs", 0xFF2A2A32, -1, this::goBack);
    }

    @Override
    void onLeave(PhoneUiBase.App from) {
        super.onLeave(from);
        if (from == PhoneUiBase.App.RHYTHM_PLAY) {
            this.stopRhythm();
        }
    }

    void openRhythmBoard(String song) {
        this.rhythmBoardSong = song;
        this.scroll = 0;
        RhythmBoard.request(song);
        this.go(PhoneUiBase.App.RHYTHM_BOARD);
    }

    void drawRhythmBoard(Gfx g) {
        Rhythm.Song s = Rhythm.song(this.rhythmBoardSong);
        if (s == null) {
            this.goBack();
        } else {
            int top = this.header(g, s.name(), true);
            this.centeredScaled(g, s.difficulty() + " · " + s.bpm() + " BPM · best clears", this.sx + this.sw / 2, top + 2, 0.55F, DIFF_COLORS[s.level() - 1]);
            top += 11;
            RhythmBoard.Board b = RhythmBoard.boards.get(s.id());
            if (!RhythmBoard.available()) {
                this.centeredScaled(
                    g,
                    ThePhoneMod.relay.online() ? "This relay doesn't keep Keybeat boards" : "Not connected to a relay",
                    this.sx + this.sw / 2,
                    top + 30,
                    0.65F,
                    0xFF9A9AA4
                );
                int[] best = rhythmBest(s.id());
                if (best != null) {
                    this.centeredScaled(g, "Your best here: " + String.format("%,d", best[0]), this.sx + this.sw / 2, top + 42, 0.6F, -1);
                }
            } else if (b == null) {
                this.centeredScaled(g, "Loading...", this.sx + this.sw / 2, top + 30, 0.65F, 0xFF9A9AA4);
            } else {
                boolean pin = b.yourRank() > 0
                    && b.you() != null
                    && ((b.yourRank() - 1) * 17 + 15 > this.sy + this.sh - 12 - (top + 2) || this.scroll > 0 || b.yourRank() > b.top().size());
                int yEnd = this.sy + this.sh - (pin ? 30 : 12);
                g.scissor(this.sx, top, this.sx + this.sw, yEnd);
                int firstHit = this.hits.size();
                int y = top + 2 - this.scroll;
                if (b.top().isEmpty()) {
                    this.centeredScaled(g, "Nobody has cleared this yet. Be the first!", this.sx + this.sw / 2, y + 20, 0.6F, 0xFF9A9AA4);
                }

                UUID me = Compat.myId();

                for (int i = 0; i < b.top().size(); i++) {
                    RhythmBoard.Entry e = b.top().get(i);
                    this.drawBoardRow(g, i + 1, e, y, e.id().equals(me));
                    y += 17;
                }

                g.endScissor();
                int cont = y + this.scroll - top;
                this.scroll = Math.min(this.scroll, Math.max(0, cont - (yEnd - top)));
                this.clipHits(firstHit, top, yEnd);
                if (pin) {
                    this.drawBoardRow(g, b.yourRank(), b.you(), this.sy + this.sh - 27, true);
                }

                this.centeredScaled(g, "Same score: whoever got it first is higher", this.sx + this.sw / 2, this.sy + this.sh - 9, 0.5F, 0xFF9A9AA4);
            }
        }
    }

    private void drawBoardRow(Gfx g, int rank, RhythmBoard.Entry e, int y, boolean me) {
        roundRect(g, this.sx + 4, y, this.sw - 8, 15, 4, me ? 0xFF2E2650 : 0xFF1C1C22);
        int rc = rank == 1 ? 0xFFFFD54F : (rank == 2 ? 0xFFCFD8DC : (rank == 3 ? 0xFFE0A070 : 0xFF9A9AA4));
        this.centeredScaled(g, "§l" + rank, this.sx + 12, y + 4, rank > 99 ? 0.5F : 0.7F, rc);
        String gr = Rhythm.grade(e.perfect(), e.great(), e.good(), e.miss());
        g.textScaled(this.ellipsize(e.name(), (int)((this.sw - 46) / 0.6F)), this.sx + 21, y + 2, 0.6F, -1);
        g.textScaled(
            String.format("%,d · %.2f%% · %dx", e.score(), Rhythm.accuracy(e.perfect(), e.great(), e.good(), e.miss()), e.maxCombo()),
            this.sx + 21,
            y + 9,
            0.45F,
            0xFFB8B8C8
        );
        this.centeredScaled(g, "§l" + gr, this.sx + this.sw - 13, y + 4, 0.7F, Rhythm.gradeColor(gr));
    }
}
