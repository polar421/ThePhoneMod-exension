package dev.thephonemod.ui;

import dev.thephonemod.Config;
import dev.thephonemod.PhoneData;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.compat.PlaySounds;
import dev.thephonemod.games.Battle;
import dev.thephonemod.games.Bets;
import dev.thephonemod.games.Rewards;
import dev.thephonemod.games.StackerGame;
import dev.thephonemod.games.hd.StackerView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;

abstract class StackerScreens extends StageScreens {
    private StackerGame stacker;
    private StackerGame.Mode stackerMode = StackerGame.Mode.SPRINT;
    long stackerNanos;
    private long stackerCountdown;
    private final boolean[] stackerHeld = new boolean[Config.STACKER_ACTIONS.length];
    private int stackerDir;
    private long stackerDasTime;
    private long stackerArrTime;
    private float stackerSoftAcc;
    private int stackerClearsSeen;
    private int stackerPiecesSeen;
    private StackerGame stackerPaid;
    private int stackerCoins;
    private final StackerView stackerView = new StackerView(this.gamePhone);
    private final Set<UUID> battlePicks = new LinkedHashSet<>();

    private StackerGame currentStacker() {
        return Battle.started && Battle.game != null ? Battle.game : this.stacker;
    }

    @Override
    Bets.Round round() {
        if (this.app != PhoneUiBase.App.STACKER && this.app != PhoneUiBase.App.STACKER_PLAY) {
            return super.round();
        }

        boolean battle = Battle.started && Battle.game != null;
        if (this.app == PhoneUiBase.App.STACKER && !battle) {
            return Bets.Round.menu(
                "Stacker",
                new Bets.Offer("Sprint in 5:00, Blitz 8,000, Marathon 30 lines", 1.5),
                new Bets.Offer("Sprint in 3:00, Blitz 16,000, Marathon 60 lines", 2.5),
                new Bets.Offer("Sprint in 2:00, Blitz 30,000, Marathon 100 lines", 5)
            );
        }

        StackerGame g = this.currentStacker();
        if (g == null) {
            return null;
        }

        Bets.End end = !g.over() ? null : g.won() ? Bets.End.WON : Bets.End.LOST;
        if (battle) {
            if (end == Bets.End.LOST && String.valueOf(g.endReason()).contains("connection")) {
                end = Bets.End.DRAW;
            }

            double times = Math.max(2, Math.min(4, Battle.playersAtStart));
            return Bets.Round.of("Stacker", g, true, end, 0, new Bets.Offer("Win the battle", times)).withFriend();
        }

        return switch (g.mode) {
            case SPRINT -> Bets.Round.of("Stacker", g, true, end, g.elapsed(), sprint(5, 1.5), sprint(3, 2.5), sprint(2, 5));
            case BLITZ -> Bets.Round.of("Stacker", g, true, end, g.score(), blitz(8000, 1.5), blitz(16000, 2.5), blitz(30000, 5));
            default -> Bets.Round.of("Stacker", g, true, end, g.lines(), lines(30, 1.5), lines(60, 2.5), lines(100, 5));
        };
    }

    private static Bets.Offer sprint(int minutes, double times) {
        return new Bets.Offer("Finish under " + minutes + ":00", times, Bets.Rule.UNDER, minutes * 60000L);
    }

    private static Bets.Offer blitz(int points, double times) {
        return new Bets.Offer(String.format("%,d points", points), times, Bets.Rule.REACH, points);
    }

    private static Bets.Offer lines(int count, double times) {
        return new Bets.Offer(count + " lines", times, Bets.Rule.REACH, count);
    }

    boolean stackerActive() {
        if (this.app == PhoneUiBase.App.STACKER_PLAY && Compat.phoneOpen()) {
            StackerGame g = this.currentStacker();
            return g != null && !g.over();
        } else {
            return false;
        }
    }

    public void onBattleStarted() {
        this.stackerCountdown = 2000L;
        this.stackerNanos = 0L;
        this.stackerClearsSeen = 0;
        this.stackerPiecesSeen = 0;
        Arrays.fill(this.stackerHeld, true);
        if (Compat.phoneOpen() && this.app != PhoneUiBase.App.STACKER_PLAY) {
            this.go(PhoneUiBase.App.STACKER_PLAY);
        }

        ThePhoneMod.playClick(1.2F);
    }

    private void startSolo(StackerGame.Mode mode) {
        this.stackerMode = mode;
        this.stacker = new StackerGame(mode, System.nanoTime());
        this.stackerCountdown = 1500L;
        this.stackerNanos = 0L;
        this.stackerClearsSeen = 0;
        this.stackerPiecesSeen = 0;
        Arrays.fill(this.stackerHeld, true);
        if (this.app != PhoneUiBase.App.STACKER_PLAY) {
            this.go(PhoneUiBase.App.STACKER_PLAY);
        }
    }

    void drawStacker(Gfx g) {
        int top = this.header(g, "Stacker", true);
        int y = top + 6;
        int bx = this.sx + 6;
        int bw = this.sw - 12;
        if (Battle.inRoom()) {
            this.button(
                g,
                bx,
                y,
                bw,
                18,
                Battle.started ? "Back to the battle" : "Battle lobby",
                0xFFFF375F,
                -1,
                () -> this.go(Battle.started ? PhoneUiBase.App.STACKER_PLAY : PhoneUiBase.App.STACKER_BATTLE)
            );
            y += 24;
        }

        for (StackerGame.Mode m : new StackerGame.Mode[]{StackerGame.Mode.SPRINT, StackerGame.Mode.BLITZ, StackerGame.Mode.MARATHON}) {
            roundRect(g, bx, y, bw, 32, 7, 0xFF1C1C22);
            g.text("§l" + m.title, bx + 6, y + 5, -1);
            g.textScaled(m.blurb, bx + 6, y + 17, 0.65F, 0xFF9A9AA4);

            String best = switch (m) {
                case SPRINT -> Config.stackerSprintBest == 0 ? "" : fmtTime(Config.stackerSprintBest);
                case BLITZ -> Config.stackerBlitzBest == 0 ? "" : String.format("%,d", Config.stackerBlitzBest);
                case MARATHON -> Config.stackerMarathonBest == 0 ? "" : String.format("%,d", Config.stackerMarathonBest);
                default -> "";
            };
            if (!best.isEmpty()) {
                g.textScaled("BEST", bx + bw - 6 - this.font().width("BEST") * 0.6F, y + 6, 0.6F, 0xFF5E5E68);
                g.textScaled(best, bx + bw - 6 - this.font().width(best) * 0.75F, y + 15, 0.75F, 0xFFFFD54F);
            }

            this.hit(bx, y, bx + bw, y + 32, () -> this.startSolo(m));
            y += 36;
        }

        int invites = Battle.invites.size();
        this.button(
            g,
            bx,
            y,
            bw,
            18,
            invites > 0 ? "Battle (" + invites + " invite" + (invites == 1 ? "" : "s") + ")" : "Battle friends",
            0xFFFF375F,
            -1,
            () -> this.go(PhoneUiBase.App.STACKER_BATTLE)
        );
        y += 22;
        this.button(g, bx, y, bw, 16, "Controls", 0xFF3A3A42, -1, () -> this.go(PhoneUiBase.App.STACKER_KEYS));
        y += 22;
        g.textScaled("Wins: " + Config.stackerWins + "   Lines: " + String.format("%,d", Config.stackerLines), bx, y, 0.65F, 0xFF5E5E68);
        g.textScaled("Coins: " + Config.coins + " - spend them in Style", bx, y + 8, 0.65F, 0xFF5E5E68);
    }

    private static String fmtTime(long ms) {
        return String.format("%d:%02d.%03d", ms / 60000L, ms / 1000L % 60L, ms % 1000L);
    }

    void drawStackerKeys(Gfx g) {
        int top = this.header(g, "Controls", true);
        int bot = this.sy + this.sh - 10;
        g.scissor(this.sx, top, this.sx + this.sw, bot);
        int firstHit = this.hits.size();
        int y = top + 4 - this.scroll;
        String hint = this.bindingAction >= 0 ? "Press a key - Backspace clears, Esc cancels" : "Tap a key to change it";
        this.centeredScaled(
            g, hint, this.sx + this.sw / 2, y, Math.min(0.6F, (float)(this.sw - 6) / this.font().width(hint)), this.bindingAction >= 0 ? 0xFFFFD54F : 0xFF5E5E68
        );
        y += 10;
        int kw = (this.sw - 70) / 2;

        for (int a = 0; a < Config.STACKER_ACTIONS.length; a++) {
            g.textScaled(Config.STACKER_ACTIONS[a], this.sx + 6, y + 4, 0.7F, -1);

            for (int k = 0; k < 2; k++) {
                int slot = a * 2 + k;
                int x = this.sx + this.sw - 4 - (2 - k) * (kw + 3);
                boolean waiting = this.bindingAction == slot;
                int key = Config.stackerKeys[slot];
                roundRect(g, x, y, kw, 13, 5, waiting ? 0xFF4A3F10 : 0xFF26262C);
                String name = waiting ? "..." : (key == 0 ? "-" : shortKeyName(key));
                float ks = Math.min(0.7F, (float)(kw - 3) / Math.max(1, this.font().width(name)));
                this.centeredScaled(
                    g,
                    ks < 0.45F ? this.ellipsize(name, (int)((kw - 3) / 0.45F)) : name,
                    x + kw / 2,
                    y + 3 + (ks < 0.7F ? 1 : 0),
                    Math.max(0.45F, ks),
                    key == 0 && !waiting ? 0xFF5E5E68 : -1
                );
                this.hit(x, y, x + kw, y + 13, () -> this.bindingAction = slot);
            }

            y += 16;
        }

        y += 4;
        y = this.toggle(g, y, "Repeat delay (DAS)", Config.stackerDas + " ms", () -> {
            int[] steps = new int[]{50, 83, 117, 133, 167, 200, 250, 300};
            Config.stackerDas = nextStep(steps, Config.stackerDas);
        });
        y = this.toggle(g, y, "Repeat speed (ARR)", Config.stackerArr == 0 ? "Instant" : Config.stackerArr + " ms", () -> {
            int[] steps = new int[]{0, 17, 33, 50, 83};
            Config.stackerArr = nextStep(steps, Config.stackerArr);
        });
        y = this.toggle(g, y, "Soft drop speed", Config.stackerSdf >= 41 ? "Instant" : Config.stackerSdf + "x", () -> {
            int[] steps = new int[]{5, 10, 20, 40, 41};
            Config.stackerSdf = nextStep(steps, Config.stackerSdf);
        });
        this.button(g, this.sx + 6, y + 4, this.sw - 12, 14, "Use WASD layout", 0xFF3A3A42, -1, () -> {
            System.arraycopy(Config.STACKER_WASD_KEYS, 0, Config.stackerKeys, 0, Config.stackerKeys.length);
            Config.save();
            this.toast("WASD controls");
        });
        y += 18;
        this.button(g, this.sx + 6, y + 4, this.sw - 12, 14, "Reset to defaults", 0xFF3A3A42, -1, () -> {
            System.arraycopy(Config.STACKER_DEFAULT_KEYS, 0, Config.stackerKeys, 0, Config.stackerKeys.length);
            Config.stackerDas = 167;
            Config.stackerArr = 33;
            Config.stackerSdf = 20;
            Config.save();
            this.toast("Default controls");
        });
        y += 22;
        g.endScissor();
        int cont = y + this.scroll - top;
        this.scroll = Math.min(this.scroll, Math.max(0, cont - (bot - top)));
        int bt = top;
        this.clipHits(firstHit, bt, bot);
    }

    static String shortKeyName(int key) {
        String n = Compat.keyName(key);
        n = n.replace(" Arrow", "").replace("Arrow ", "");
        n = n.replace("Left ", "L ").replace("Right ", "R ");
        return n.replace("Control", "Ctrl").replace("Backspace", "Bksp").replace("Keypad ", "Num ");
    }

    private static int nextStep(int[] steps, int now) {
        for (int s : steps) {
            if (s > now) {
                return s;
            }
        }

        return steps[0];
    }

    void drawStackerBattle(Gfx g) {
        int top = this.header(g, "Battle", true);
        int btm = this.sy + this.sh - 10;
        int y = top + 5;
        int bx = this.sx + 6;
        int bw = this.sw - 12;
        if (Battle.started) {
            this.go(PhoneUiBase.App.STACKER_PLAY);
        } else if (Battle.inRoom()) {
            boolean host = Battle.isHost();
            g.textScaled("IN THIS BATTLE (" + Battle.members.size() + "/8)", bx, y, 0.7F, 0xFF9A9AA4);
            y += 10;

            for (Entry<UUID, String> e : Battle.members.entrySet()) {
                this.avatar(g, e.getKey(), e.getValue(), bx + 8, y + 8, 7);
                this.fitText(g, e.getValue() + (e.getKey().equals(Battle.host) ? "  (host)" : ""), bx + 20, y + 4, bw - 22, -1);
                y += 18;
            }

            y += 4;
            if (host) {
                this.button(
                    g,
                    bx,
                    y,
                    bw,
                    18,
                    Battle.members.size() >= 2 ? "Start!" : "Waiting for players...",
                    Battle.members.size() >= 2 ? 0xFF34C759 : 0xFF2C2C33,
                    -1,
                    Battle::start
                );
                y += 22;
                g.textScaled("INVITE MORE", bx, y, 0.7F, 0xFF9A9AA4);
                y += 10;

                for (PhoneData.Contact c : ThePhoneMod.data.sortedContacts()) {
                    if (c.online && !Battle.members.containsKey(c.id) && y <= btm - 18) {
                        this.avatar(g, c.id, c.shown(), bx + 8, y + 8, 7);
                        this.fitText(g, c.shown(), bx + 20, y + 4, bw - 62, 0xFFCFCFD6);
                        this.button(g, bx + bw - 38, y + 1, 38, 14, "Invite", 0xFF2F7CF6, -1, () -> {
                            Battle.invite(List.of(c.id));
                            this.toast("Invited " + c.shown());
                        });
                        y += 18;
                    }
                }
            } else {
                this.centeredScaled(g, "Waiting for the host to start...", this.sx + this.sw / 2, y + 2, 0.75F, 0xFF9A9AA4);
                y += 14;
            }

            this.button(g, bx, Math.min(y + 4, btm - 18), bw, 14, "Leave", 0xFF3A3A42, 0xFFFF6961, () -> {
                Battle.leave();
                this.goBack();
            });
        } else {
            List<Battle.Invite> inv = List.copyOf(Battle.invites);
            if (!inv.isEmpty()) {
                g.textScaled("INVITES", bx, y, 0.7F, 0xFFFF6B8A);
                y += 10;

                for (Battle.Invite i : inv) {
                    this.avatar(g, i.from(), i.name(), bx + 8, y + 9, 8);
                    this.fitText(g, i.name(), bx + 20, y + 5, bw - 80, -1);
                    this.button(g, bx + bw - 58, y + 2, 34, 14, "Join", 0xFF34C759, -1, () -> Battle.join(i));
                    this.iconButton(g, Icons.CLOSE, bx + bw - 9, y + 9, 8, 0xFF9A9AA4, () -> Battle.decline(i));
                    y += 20;
                }

                y += 4;
            }

            g.textScaled("PICK FRIENDS TO BATTLE (ONLINE)", bx, y, 0.7F, 0xFF9A9AA4);
            y += 10;
            int shown = 0;

            for (PhoneData.Contact c : ThePhoneMod.data.sortedContacts()) {
                if (c.online) {
                    if (y > btm - 40) {
                        break;
                    }

                    boolean on = this.battlePicks.contains(c.id);
                    roundRect(g, bx, y, bw, 18, 6, on ? 0xFF1F2B40 : 0xFF1C1C22);
                    this.avatar(g, c.id, c.shown(), bx + 9, y + 9, 7);
                    this.fitText(g, c.shown(), bx + 20, y + 5, bw - 36, -1);
                    circle(g, bx + bw - 9, y + 9, 5, on ? 0xFF2F7CF6 : 0xFF3A3A42);
                    this.hit(bx, y, bx + bw, y + 18, () -> {
                        if (!this.battlePicks.remove(c.id) && this.battlePicks.size() < 7) {
                            this.battlePicks.add(c.id);
                        }
                    });
                    y += 21;
                    shown++;
                }
            }

            if (shown == 0) {
                for (String l : this.wrap("None of your contacts are online right now. Battles are with your contacts on The Phone Mod.", (int)(bw / 0.7F))) {
                    g.textScaled(l, bx, y, 0.7F, 0xFF5E5E68);
                    y += 8;
                }
            }

            this.battlePicks.removeIf(id -> {
                PhoneData.Contact c = ThePhoneMod.data.contacts.get(id);
                return c == null || !c.online;
            });
            if (!this.battlePicks.isEmpty()) {
                this.button(g, bx, btm - 18, bw, 16, "Invite " + this.battlePicks.size() + " to battle", 0xFFFF375F, -1, () -> {
                    Battle.create(new ArrayList<>(this.battlePicks));
                    this.battlePicks.clear();
                });
            }
        }
    }

    private void stackerInput(StackerGame game, long dt) {
        boolean[] down = new boolean[this.stackerHeld.length];
        boolean[] pressed = new boolean[this.stackerHeld.length];

        for (int a = 0; a < down.length; a++) {
            down[a] = Compat.keyDown(Config.stackerKeys[a * 2]) || Compat.keyDown(Config.stackerKeys[a * 2 + 1]);
            pressed[a] = down[a] && !this.stackerHeld[a];
            this.stackerHeld[a] = down[a];
        }

        if (pressed[8] && !Battle.started) {
            this.startSolo(this.stackerMode);
        } else if (this.stackerCountdown <= 0L && !game.over()) {
            if (pressed[0]) {
                this.stackerDir = -1;
                game.move(-1);
                this.stackerDasTime = 0L;
                this.stackerArrTime = 0L;
            } else if (pressed[1]) {
                this.stackerDir = 1;
                game.move(1);
                this.stackerDasTime = 0L;
                this.stackerArrTime = 0L;
            }

            if (this.stackerDir == -1 && !down[0]) {
                this.stackerDir = down[1] ? 1 : 0;
            }

            if (this.stackerDir == 1 && !down[1]) {
                this.stackerDir = down[0] ? -1 : 0;
            }

            if (this.stackerDir != 0 && !pressed[0] && !pressed[1]) {
                this.stackerDasTime += dt;
                if (this.stackerDasTime >= Config.stackerDas) {
                    if (Config.stackerArr == 0) {
                        while (game.move(this.stackerDir)) {
                        }
                    } else {
                        this.stackerArrTime += dt;

                        while (this.stackerArrTime >= Config.stackerArr) {
                            this.stackerArrTime = this.stackerArrTime - Config.stackerArr;
                            game.move(this.stackerDir);
                        }
                    }
                }
            }

            if (pressed[4]) {
                game.rotate(1);
            }

            if (pressed[5]) {
                game.rotate(-1);
            }

            if (pressed[6]) {
                game.rotate(2);
            }

            if (pressed[7]) {
                game.holdPiece();
            }

            if (down[2]) {
                if (Config.stackerSdf >= 41) {
                    game.softDrop(40);
                } else {
                    this.stackerSoftAcc = this.stackerSoftAcc + (float)(dt * Config.stackerSdf) / (float)Math.max(1L, game.gravityMs());
                    int rows = (int)this.stackerSoftAcc;
                    if (rows > 0) {
                        this.stackerSoftAcc -= rows;
                        game.softDrop(rows);
                    }
                }
            } else {
                this.stackerSoftAcc = 0.0F;
            }

            if (pressed[3]) {
                game.hardDrop();
            }
        }
    }

    void afterStackerUpdate(StackerGame game) {
        List<StackerGame.Clear> clears = game.clears();

        while (this.stackerClearsSeen < clears.size()) {
            StackerGame.Clear c = clears.get(this.stackerClearsSeen++);
            Rewards.onClear(c, game);
            if (c.lines() > 0) {
                ThePhoneMod.playClick(c.lines() < 4 && !c.tspin() ? 1.5F : 1.9F);
            }
        }

        if (game.pieces() != this.stackerPiecesSeen) {
            this.stackerPiecesSeen = game.pieces();
            Battle.boardChanged();
        }

        if (game == Battle.game) {
            Battle.tick();
        } else if (game.over() && this.stackerPaid != game) {
            this.stackerPaid = game;
            this.stackerCoins = Rewards.stackerOver(game);
        }
    }

    void drawStackerPlay(Gfx g) {
        StackerGame game = this.currentStacker();
        if (game == null) {
            this.goBack();
            return;
        }

        long now = System.nanoTime();
        long dt = this.stackerNanos == 0L ? 0L : Math.min(100L, (now - this.stackerNanos) / 1000000L);
        this.stackerNanos = now;
        if (Compat.phoneOpen()) {
            this.stackerInput(game, dt);
            game = this.currentStacker();
            if (this.stackerCountdown > 0L) {
                this.stackerCountdown -= dt;
            } else {
                game.update(dt);
            }

            this.afterStackerUpdate(game);
        } else {
            this.stackerNanos = 0L;
        }

        StackerGame shown = game;
        boolean best = switch (shown.mode) {
            case SPRINT -> shown.won() && Config.stackerSprintBest == shown.elapsed();
            case BLITZ -> Config.stackerBlitzBest == shown.score() && shown.score() > 0L;
            case MARATHON -> Config.stackerMarathonBest == shown.score() && shown.score() > 0L;
            default -> false;
        };
        this.stackerView.show(shown, shown == Battle.game ? battleNow() : null, Math.max(0L, this.stackerCountdown) / 1000.0F, best, this.stackerCoins);
        float[] m = this.mouseOnScreen();
        this.stackerView.hover(m == null ? -1.0F : m[0], m == null ? -1.0F : m[1]);
        this.paint(g, (canvas, t) -> this.stackerView.draw(canvas, t, Compat.phoneOpen()));
        this.touch(new StageScreens.Touch() {
            @Override
            public void press(float x, float y) {
                StackerScreens.this.stackerTapped(shown, StackerScreens.this.stackerView.tapped(x, y));
            }
        });
    }

    private void stackerTapped(StackerGame game, int what) {
        if (what == 0) {
            return;
        }

        PlaySounds.play("tap");
        if (what == 2) {
            this.startSolo(game.mode);
        } else if (what == 3 && game == Battle.game) {
            Battle.leave();
            this.onLeave(this.app);
            this.back.clear();
            this.back.push(PhoneUiBase.App.HOME);
            this.app = PhoneUiBase.App.STACKER;
        } else {
            this.goBack();
        }
    }

    private static StackerView.Battle battleNow() {
        List<StackerView.Rival> rivals = new ArrayList<>();
        boolean allDone = true;
        String winner = null;

        for (Battle.Opponent o : Battle.opponents.values()) {
            rivals.add(new StackerView.Rival(o.name, o.rows, o.incoming, o.out));
            allDone &= o.out;
            if (o.place == 1) {
                winner = o.name;
            }
        }

        return new StackerView.Battle(rivals, Battle.myPlace, Battle.playersAtStart, allDone ? (winner == null ? "" : winner) : winner);
    }
}
