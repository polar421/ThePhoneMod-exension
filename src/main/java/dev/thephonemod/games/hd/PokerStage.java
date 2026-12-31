package dev.thephonemod.games.hd;

import dev.thephonemod.games.Bets;
import dev.thephonemod.games.PokerBot;
import dev.thephonemod.games.PokerGame;
import dev.thephonemod.games.PokerGame.Did;
import dev.thephonemod.games.PokerGame.Phase;
import dev.thephonemod.games.PokerGame.Seat;
import dev.thephonemod.games.PokerHand;
import java.util.Random;

public final class PokerStage extends Stage {
    public record Result(int place, int hands) {
    }

    private static final float EDGE = 91, BOARD_Y = 140, HAND_Y = 183, SLIDE_Y = 226, LOW = 246;
    private static final float[] BUTTON_X = {6, 49, 92};
    private static final int[] BUY_INS = {0, 25, 100, 500};
    private static final int TIMES = 4;
    private static final String[][] RANKS = {
        {"Royal flush", "A0", "K0", "Q0", "J0", "10 0"}, {"Straight flush", "9 1", "8 1", "7 1", "6 1", "5 1"}, {"Four of a kind", "7 0", "7 1", "7 2", "7 3"},
        {"Full house", "J0", "J1", "J2", "4 3", "4 0"}, {"Flush", "K3", "10 3", "8 3", "5 3", "2 3"}, {"Straight", "8 0", "7 3", "6 1", "5 2", "4 0"},
        {"Three of a kind", "Q1", "Q2", "Q3"}, {"Two pair", "A0", "A3", "9 1", "9 2"}, {"Pair", "10 1", "10 2"}, {"High card", "A2"}
    };

    private final Scene3D s = new Scene3D();
    private final Random random = new Random();
    private final float[] lit = new float[PokerGame.SEATS], hop = new float[PokerGame.SEATS];
    private PokerGame game;
    private float wait, dealt, sayFor, boardFor;
    private int raise, coins, boardWas, handWas, buyIn;
    private boolean paid, sliding, help, told;
    private String say = "", more = "";

    public PokerStage(Phone phone) {
        super(phone);
    }

    public PokerGame game() {
        return this.game;
    }

    public void start(long seed) {
        this.game = new PokerGame(seed);
        this.paid = this.told = this.sliding = false;
        this.overFor = this.sayFor = 0;
        this.handWas = this.coins = 0;
        this.hand();
    }

    private void hand() {
        this.handWas = this.game.hand;
        this.dealt = 0;
        this.boardWas = 0;
        this.boardFor = 0;
        this.told = false;
        this.sayFor = 0;
        this.wait = 1.1F;
        this.phone.sound("turn");
        this.raise = this.game.leastRaise(0);
    }

    @Override
    public String disc() {
        return "mellohi";
    }

    @Override
    public Bets.Round round() {
        Bets.Offer offer = new Bets.Offer("Win the whole table", TIMES);
        PokerGame g = this.game;
        if (g == null) return Bets.Round.menu("Poker", offer);
        return Bets.Round.of("Poker", g, true, !g.over() ? null : g.place() == 1 ? Bets.End.WON : Bets.End.LOST, 0, offer);
    }

    @Override
    public boolean busy() {
        return this.game != null && !this.game.over();
    }

    private boolean mine() {
        return this.game != null && this.game.phase == Phase.BET && this.game.turn == 0 && this.wait <= 0;
    }

    // nothing left to decide in this hand
    private boolean watching() {
        Seat me = this.game.seats[0];
        return me.folded || this.game.phase == Phase.PAID;
    }

    // ---- touch and keys ----

    private boolean canRaise() {
        return this.mine() && this.game.canRaise(0);
    }

    private void slideTo(float x) {
        int least = this.game.leastRaise(0), most = this.game.mostRaise(0);
        float t = Math.max(0, Math.min(1, (x - 10) / 120));
        // finer at the low end, where most raises are
        int by = Math.round((most - least) * t * t / this.unit()) * this.unit();
        int was = this.raise;
        this.raise = t > 0.985F ? most : Math.min(most, least + by);
        if (was != this.raise) this.phone.note("hat", 1.6F, 0.12F);
    }

    private int unit() {
        return Math.max(PokerGame.UNIT, this.game.big() / 2 / PokerGame.UNIT * PokerGame.UNIT);
    }

    private float slid() {
        int least = this.game.leastRaise(0), most = this.game.mostRaise(0);
        return most <= least ? 1 : (float)Math.sqrt(Math.max(0, Math.min(1, (this.raise - least) / (float)(most - least))));
    }

    @Override
    public void press(float x, float y) {
        this.sliding = !this.help && this.canRaise() && in(x, y, 4, SLIDE_Y - 2, 132, 18);
        if (this.sliding) this.slideTo(x);
    }

    @Override
    public void drag(float x, float y) {
        if (this.sliding && this.canRaise()) this.slideTo(x);
    }

    @Override
    public void wheel(float amount) {
        if (this.canRaise() && amount != 0) this.step(amount > 0 ? 1 : -1);
    }

    private void step(int by) {
        this.raise = Math.max(this.game.leastRaise(0), Math.min(this.game.mostRaise(0), this.raise + by * this.game.big()));
    }

    @Override
    public void release(float x, float y) {
        boolean slid = this.sliding;
        this.sliding = false;
        if (slid) return;
        if (this.help) {
            this.help = false;
            this.phone.sound("tap");
            return;
        }
        if (onMusic(x, y)) {
            switchMusic(this.phone, this.disc());
            return;
        }
        PokerGame g = this.game;
        if (g == null) {
            if (onBack(x, y)) this.phone.back();
            else if (in(x, y, 20, 190, 100, 22)) this.sit();
            else if (in(x, y, 20, 218, 100, 22)) this.showHelp();
            for (int i = 0; i < BUY_INS.length; i++) {
                if (!in(x, y, 9 + i * 31, 172, 29, 15)) continue;
                this.buyIn = BUY_INS[i];
                this.phone.sound("chips");
            }
            return;
        }
        if (g.over() && this.overFor > 0) {
            int b = this.resultsTap(x, y);
            if (b > 0) this.phone.sound("tap");
            if (b == 1) this.sit();
            if (b == 2) this.game = null;
            return;
        }
        if (onBack(x, y)) {
            this.phone.back();
        } else if (in(x, y, 98, HAND_Y + 6, 38, 24)) {
            this.showHelp();
        } else if (this.watching()) {
            if (y > SLIDE_Y) this.skip();
        } else if (this.mine() && y >= LOW - 1 && y < LOW + 24) {
            if (x < 48) this.fold();
            else if (x < 91) this.call();
            else this.raise();
        }
    }

    private void sit() {
        this.phone.sound("tap");
        if (this.buyIn > 0 && !this.phone.buyIn("Poker", this.buyIn)) {
            this.phone.toast(this.phone.winnable() > 0 ? "Not enough coins" : "The house is out of coins until tomorrow");
            this.game = null;
            return;
        }
        this.start(System.nanoTime());
    }

    private void showHelp() {
        this.help = true;
        this.phone.sound("tap");
    }

    // straight to the next hand
    private void skip() {
        PokerGame g = this.game;
        int hand = g.hand;
        for (int i = 0; i < 200 && g.hand == hand && !g.over(); i++) {
            switch (g.phase) {
                case BET -> PokerBot.move(g, this.random);
                case NEXT -> g.next();
                default -> g.nextHand();
            }
        }
        this.phone.sound("tap");
        if (!g.over()) this.hand();
    }

    @Override
    public boolean key(int code) {
        PokerGame g = this.game;
        if (this.help) {
            this.help = false;
            return true;
        }
        if (g == null || g.over()) {
            if (code != SPACE || g != null && this.overFor < 1.5F) return false;
            this.sit();
            return true;
        }
        if (this.watching()) {
            if (code != SPACE) return false;
            this.skip();
            return true;
        }
        if (!this.mine()) return code == SPACE;
        switch (code) {
            case SPACE -> this.call();
            case F -> this.fold();
            case R -> this.raise();
            case LEFT, A -> this.step(-1);
            case RIGHT, D -> this.step(1);
            default -> {
                return false;
            }
        }
        return true;
    }

    private void fold() {
        this.game.fold();
        this.phone.sound("turn");
        this.wait = 0.5F;
    }

    private void call() {
        this.game.call();
        this.heard(this.game.seats[0]);
        this.wait = 0.5F;
    }

    private void raise() {
        if (!this.canRaise()) return;
        this.game.raise(this.raise);
        this.heard(this.game.seats[0]);
        this.wait = 0.6F;
    }

    private void heard(Seat s) {
        switch (s.did) {
            case CHECK -> this.phone.note("basedrum", 1.7F, 0.35F);
            case ALL_IN -> this.phone.sound("great");
            case FOLD -> this.phone.sound("turn");
            default -> this.phone.sound("chips");
        }
    }

    // ---- what happens on its own ----

    private void tick(float dt) {
        PokerGame g = this.game;
        this.dealt += dt;
        this.boardFor += dt;
        this.sayFor -= dt;
        for (int i = 0; i < PokerGame.SEATS; i++) {
            boolean on = g.phase == Phase.BET && g.turn == i;
            this.lit[i] += ((on ? 1 : 0) - this.lit[i]) * Math.min(1, dt * 12);
            this.hop[i] = Math.max(0, this.hop[i] - dt);
        }
        if (g.over()) {
            this.overFor += dt;
            if (!this.paid) {
                this.paid = true;
                this.coins = this.phone.finished(new Result(g.place(), g.hand));
                this.phone.sound(g.place() == 1 ? "win" : "bad");
            }
            return;
        }
        this.wait -= dt;
        if (this.wait > 0) return;
        switch (g.phase) {
            case BET -> {
                if (g.turn == 0) {
                    this.wait = 0;
                    if (!this.sliding) this.raise = Math.max(g.leastRaise(0), Math.min(g.mostRaise(0), this.raise));
                    return;
                }
                Seat s = g.seats[g.turn];
                PokerBot.move(g, this.random);
                this.heard(s);
                this.wait = s.did == Did.FOLD ? 0.45F : 0.65F + this.random.nextFloat() * 0.3F;
                if (g.phase == Phase.BET && g.turn == 0) {
                    this.wait = 0.15F;
                    this.raise = g.leastRaise(0);
                    if (!g.seats[0].folded) this.phone.note("pling", 1.4F, 0.2F);
                }
            }
            case NEXT -> {
                boolean run = g.open;
                g.next();
                if (g.phase == Phase.PAID) {
                    this.won();
                    return;
                }
                this.boardWas = g.board.size() == 3 ? 0 : g.board.size() - 1;
                this.boardFor = 0;
                this.raise = g.leastRaise(0);
                this.phone.sound("turn");
                this.wait = run ? 1.5F : 0.9F;
            }
            case PAID -> {
                if (!this.told) {
                    this.won();
                    return;
                }
                g.nextHand();
                if (!g.over()) this.hand();
            }
            default -> {
            }
        }
    }

    private void won() {
        PokerGame g = this.game;
        this.told = true;
        int winners = 0, best = 0;
        for (int i = 0; i < PokerGame.SEATS; i++) {
            Seat s = g.seats[i];
            if (s.won == 0) continue;
            this.hop[i] = 2;
            if (s.won > g.seats[best].won || g.seats[best].won == 0) best = i;
        }
        // small side pots are not worth a word
        for (Seat s : g.seats) winners += s.won > 0 && s.score == g.seats[best].score ? 1 : 0;
        Seat w = g.seats[best];
        this.say = winners > 1 ? "Split pot" : (best == 0 ? "You win " : w.bot.title + " wins ") + Cards.money(w.won);
        this.more = g.open && w.score >= 0 ? PokerHand.name(w.score) : "";
        this.sayFor = 60;
        this.wait = g.open ? 4 : 1.8F;
        if (g.seats[0].won > 0) this.phone.sound(g.seats[0].won >= g.big() * 10 ? "win" : "good");
        else this.phone.sound("chips");
    }

    // ---- drawing ----

    @Override
    public void draw(Canvas c, float dt, boolean running) {
        if (!running || this.help) dt = 0;
        this.time += dt;
        PokerGame g = this.game;
        if (g == null) {
            this.menu(c);
        } else {
            if (dt > 0) this.tick(dt);
            this.room(c, g);
            Saloon.table(c, "green_wool", EDGE);
            this.others(c, g);
            this.middle(c, g);
            this.me(c, g);
            if (!g.over()) this.controls(c, g);
            this.backButton(c);
            this.musicButton(c);
            String b = "Blinds " + g.big() / 2 + "/" + g.big();
            Saloon.tag(c, b, W / 2F, 17, 0xFFFFFFFF);
            if (g.over()) {
                int p = g.place();
                String place = p == 1 ? "1st" : p == 2 ? "2nd" : p == 3 ? "3rd" : p + "th";
                if (this.overFor > 0.7F) c.rect(0, 0, W, H, 0xA0000000);
                this.results(c, p == 1 ? "You win!" : "You're out", p == 1, null, false, "Wins: " + this.phone.get("poker.wins"), p == 1 ? "You took everyone's chips" : "You finished " + place + " of " + PokerGame.SEATS, this.coins, "Play again");
            }
        }
        if (this.help) this.ranks(c);
        else if (!running && this.busy()) paused(c);
    }

    private static final String[] TEX = {
        null, "entity/piglin/piglin", "entity/witch|entity/witch/witch", "entity/creeper/creeper", "entity/skeleton/skeleton", "entity/illager/pillager"
    };

    private static void mob(Scene3D s, PokerBot.Kind k, Mob.Act a, float light) {
        Scene3D.Tex t = k == PokerBot.Kind.VILLAGER ? Mc.layers("entity/villager/villager", "entity/villager/type/plains", "entity/villager/profession/toolsmith") : Mc.tex(TEX[k.ordinal()]);
        Mob.draw(s, k.name().toLowerCase(java.util.Locale.ROOT), t, a, light);
    }

    private static float seatX(int i) {
        return 18.5F + (i - 1) * 34.3F;
    }

    private void room(Canvas c, PokerGame g) {
        Scene3D s = this.s;
        float block = 32;
        Saloon.begin(c, s, block, 1.6F, 55);
        Saloon.lanterns(s, 1.07F, 2.72F);
        for (int i = 1; i < PokerGame.SEATS; i++) {
            Seat p = g.seats[i];
            if (p.out) continue;
            Mob.Act a = new Mob.Act();
            a.time = this.time + i * 3.7F;
            a.headYaw = (float)Math.sin(a.time * 0.7F) * 0.14F - (seatX(i) - W / 2F) * 0.004F;
            a.headPitch = p.folded ? 0.45F : this.lit[i] * 0.28F;
            float up = this.hop[i] > 0 ? Math.abs((float)Math.sin(this.hop[i] * 6)) * 0.14F : 0;
            // the short ones get something to stand on
            float lift = p.bot == PokerBot.Kind.CREEPER ? 0.25F : p.bot == PokerBot.Kind.WITCH ? -0.1F : 0;
            s.push().move((seatX(i) - W / 2F) / block, up + lift, 0.1F).scale(0.93F);
            mob(s, p.bot, a, p.folded ? 0.62F : 1);
            s.pop();
        }
        s.end();
    }

    private void others(Canvas c, PokerGame g) {
        for (int i = 1; i < PokerGame.SEATS; i++) {
            Seat p = g.seats[i];
            float x = seatX(i);
            if (p.playing()) {
                float in = Math.max(0, Math.min(1, (this.dealt - i * 0.12F) * 4));
                if (g.open) {
                    // everyone shows, side by side as far as they fit
                    for (int k = 0; k < 2; k++) Cards.draw(c, p.cards[k], x - 17 + k * 13.5F, 62, true, 1);
                } else if (in > 0) {
                    float y = 70 + (1 - in) * 60;
                    for (int k = 0; k < 2; k++) c.pic(Cards.tex(-1, true), x - 11 + k * 8, y, 14, 20);
                }
            }
            this.plate(c, g, i, x, EDGE + 1);
            this.bet(c, p, x, EDGE + 21, g);
        }
    }

    private void plate(Canvas c, PokerGame g, int i, float x, float y) {
        Seat p = g.seats[i];
        boolean on = g.phase == Phase.BET && g.turn == i;
        c.rect(x - 16.5F, y, 33, 18, on ? Ui.GOLD : 0xFF000000);
        c.rect(x - 15.5F, y + 1, 31, 16, 0xFF2B2B2B);
        int col = p.out ? 0xFF707070 : p.won > 0 && this.told ? Ui.GREEN : p.folded ? Ui.GREY : 0xFFFFFFFF;
        c.textMid(i == 0 ? "You" : p.bot.title, x, y + 3, 4.67F, col);
        c.textMid(p.out ? "Out" : Cards.money(p.chips), x, y + 10.5F, 4.67F, p.out ? 0xFF707070 : Ui.GOLD);
        if (g.button == i && !p.out) {
            c.rect(x + 11, y - 4, 8, 9, 0xFF000000);
            c.tile(Mc.block("quartz_block_bottom"), x + 12, y - 3, 6, 7, 16);
            c.text("D", x + 13.3F, y - 1.6F, 4.67F, 0xFF202020, false);
        }
    }

    private void bet(Canvas c, Seat p, float x, float y, PokerGame g) {
        if (p.out || g.phase == Phase.PAID && this.told) return;
        if (p.did != Did.NOTHING) c.textMid(p.did.text, x, y, 4.67F, p.did == Did.FOLD ? 0xFFB0B0B0 : p.did == Did.ALL_IN ? Ui.RED : 0xFFFFFFFF);
        if (p.bet > 0) {
            String m = Cards.money(p.bet);
            float w = c.textWidth(m, 4.67F) + 9, left = x - w / 2;
            c.pic(Mc.item(Cards.MONEY[p.bet >= 500 ? 3 : p.bet >= 100 ? 2 : p.bet >= 25 ? 1 : 0]), left - 1, y + 5, 9, 9);
            c.text(m, left + 9, y + 7.5F, 4.67F, Ui.GOLD);
        }
    }

    private void middle(Canvas c, PokerGame g) {
        float x0 = W / 2F - (Cards.SMALL_W * 5 + 12) / 2F;
        for (int i = 0; i < 5; i++) {
            float x = x0 + i * (Cards.SMALL_W + 3);
            c.rect(x, BOARD_Y, Cards.SMALL_W, Cards.SMALL_H, 0x24000000);
            if (i >= g.board.size()) continue;
            float t = i < this.boardWas ? 1 : Math.max(0, Math.min(1, this.boardFor * 3.2F - (i - this.boardWas) * 0.45F));
            if (t > 0) Cards.draw(c, g.board.get(i), x, BOARD_Y - (1 - t) * 10, true, t);
        }
        if (this.sayFor > 0) {
            // over the empty places, or under the pot
            c.rect(5, BOARD_Y - 15, W - 10, 13, 0xA0000000);
            c.textMid(this.say, W / 2F, BOARD_Y - 12, c.textWidth(this.say, 7) < W - 14 ? 7 : 4.67F, g.seats[0].won > 0 ? Ui.GOLD : 0xFFFFFFFF);
            if (!this.more.isEmpty()) c.textMid(this.more, W / 2F, BOARD_Y + Cards.SMALL_H + 3.5F, 7, Ui.GOLD);
            return;
        }
        String pot = "Pot " + Cards.money(g.pot());
        float w = c.textWidth(pot, 7);
        Cards.pile(c, g.pot(), W / 2F - w / 2 - 4, BOARD_Y - 1, 10, 4);
        c.text(pot, W / 2F - w / 2 + 7, BOARD_Y - 10, 7, 0xFFFFFFFF);
    }

    private void me(Canvas c, PokerGame g) {
        Seat me = g.seats[0];
        this.plate(c, g, 0, 22, HAND_Y + 1);
        this.bet(c, me, 22, HAND_Y + 21, g);
        for (int k = 0; k < 2 && !me.out; k++) {
            float t = Math.max(0, Math.min(1, (this.dealt - 0.35F - k * 0.16F) * 3.2F));
            if (t <= 0) continue;
            float x = W / 2F - Cards.W - 1 + k * (Cards.W + 2);
            Cards.draw(c, me.cards[k], x, HAND_Y + (1 - t) * -30, false, t);
            if (me.folded) c.rect(x, HAND_Y, Cards.W, Cards.H, 0x90000000);
        }
        Ui.button(c, 99, HAND_Y + 7, 36, 18, "Ranks", this.hot(99, HAND_Y + 7, 36, 18));
        if (this.sayFor <= 0 && !me.folded && !me.out && this.dealt > 0.9F) {
            int score = PokerHand.score(java.util.List.of(me.cards[0], me.cards[1]), g.board);
            c.textMid(PokerHand.name(score), W / 2F, BOARD_Y + Cards.SMALL_H + 3.5F, 7, PokerHand.kind(score) > 0 ? Ui.GREEN : 0xFFE0E0E0);
        }
    }

    private void controls(Canvas c, PokerGame g) {
        if (this.watching()) {
            Ui.button(c, 20, LOW, 100, 22, "Next hand", this.hot(20, LOW, 100, 22));
            return;
        }
        boolean on = this.mine(), can = this.canRaise();
        int call = g.phase == Phase.BET ? g.toCall(0) : 0;
        if (can) {
            c.slices(Mc.tex("gui/sprites/widget/slider"), 200, 6, SLIDE_Y, 128, 14, 3);
            float k = this.slid(), x = 6 + k * 120;
            c.slices(Mc.tex(this.sliding || this.hot(6, SLIDE_Y, 128, 14) ? "gui/sprites/widget/slider_handle_highlighted" : "gui/sprites/widget/slider_handle"), 8, x, SLIDE_Y, 8, 14, 3);
            String s = this.raise >= g.mostRaise(0) ? "All in: " + Cards.money(this.raise) : (g.current == 0 ? "Bet " : "Raise to ") + Cards.money(this.raise);
            c.textMid(s, W / 2F, SLIDE_Y + 3.5F, 7, 0xFFFFFFFF);
        }
        String[] top = {"Fold", call == 0 ? "Check" : "Call", !can ? "Raise" : this.raise >= g.mostRaise(0) ? "All in" : g.current == 0 ? "Bet" : "Raise"};
        String[] low = {null, call == 0 ? null : Cards.money(call), can ? Cards.money(this.raise) : null};
        for (int i = 0; i < 3; i++) {
            boolean ok = i < 2 ? on : can;
            Ui.button(c, BUTTON_X[i], LOW, 42, 22, low[i] == null ? top[i] : null, this.hot(BUTTON_X[i], LOW, 42, 22), ok);
            if (low[i] == null) continue;
            c.textMid(top[i], BUTTON_X[i] + 21, LOW + 4, 7, ok ? 0xFFFFFFFF : Ui.GREY);
            c.textMid(low[i], BUTTON_X[i] + 21, LOW + 13.5F, 4.67F, ok ? Ui.GOLD : Ui.GREY);
        }
    }

    private void menu(Canvas c) {
        Scene3D s = this.s;
        Saloon.begin(c, s, 40, 1.5F, 118);
        Saloon.lanterns(s, 1.15F, 2.7F);
        PokerBot.Kind[] who = {PokerBot.Kind.CREEPER, PokerBot.Kind.VILLAGER, PokerBot.Kind.PIGLIN};
        for (int i = 0; i < 3; i++) {
            Mob.Act a = new Mob.Act();
            a.time = this.time + i * 2.9F;
            a.headYaw = (1 - i) * 0.25F + (float)Math.sin(a.time * 0.7F) * 0.12F;
            a.headPitch = 0.12F;
            s.push().move((i - 1) * 1.08F, i == 0 ? 0.2F : 0, 0.1F).scale(0.93F);
            mob(s, who[i], a, 1);
            s.pop();
        }
        s.end();
        Saloon.table(c, "green_wool", 154);
        c.textMid("Poker", W / 2F, 40, 14, 0xFFFFFFFF);
        c.textMid("Win everyone's chips", W / 2F, 58, 7, Ui.GOLD);
        int[] royal = {12, 11, 10, 9, 8};
        for (int i = 0; i < 5; i++) Cards.draw(c, 13 + royal[i], 14 + i * 23, 142 - (i == 2 ? 3 : i == 1 || i == 3 ? 2 : 0), true, 1);
        for (int i = 0; i < BUY_INS.length; i++) {
            float x = 9 + i * 31;
            boolean on = this.buyIn == BUY_INS[i];
            if (on) c.rect(x - 1, 171, 31, 17, Ui.GOLD);
            Ui.button(c, x, 172, 29, 15, BUY_INS[i] == 0 ? "Free" : String.valueOf(BUY_INS[i]), this.hot(x, 172, 29, 15), BUY_INS[i] <= this.phone.coins());
        }
        Ui.button(c, 20, 190, 100, 22, this.buyIn == 0 ? "Sit down" : "Pay " + this.buyIn + " coins", this.hot(20, 190, 100, 22));
        Ui.button(c, 20, 218, 100, 22, "Hand ranks", this.hot(20, 218, 100, 22));
        c.textMid("Wins: " + this.phone.get("poker.wins"), W / 2F, 249, 7, Ui.GOLD);
        c.textMid(this.buyIn == 0 ? "Free table, nothing to lose" : "Win the table and get " + Cards.money(this.buyIn + Math.min(this.buyIn * (TIMES - 1), this.phone.winnable())) + " coins", W / 2F, 262, 4.67F, 0xFFFFFFFF);
        this.backButton(c);
        this.musicButton(c);
    }

    // which hand beats which, best first
    private void ranks(Canvas c) {
        c.rect(0, 0, W, H, 0xA0101010);
        Ui.window(c, 4, 38, W - 8, 224);
        c.text("Best hand first", 11, 45, 7, Ui.INK, false);
        for (int i = 0; i < RANKS.length; i++) {
            float y = 57 + i * 20;
            String[] r = RANKS[i];
            c.text(r[0], 11, y + 6, 4.67F, Ui.INK, false);
            for (int k = 1; k < r.length; k++) {
                float x = 66 + (k - 1) * 13.3F;
                int suit = r[k].charAt(r[k].length() - 1) - '0', col = suit % 2 == 1 ? 0xFFC4241C : 0xFF202020;
                c.rect(x, y, 12.5F, 18, 0xFF6E675C);
                c.tile(Mc.block("quartz_block_bottom"), x + 0.7F, y + 0.7F, 11.1F, 16.6F, 16);
                c.textMidInk(r[k].substring(0, r[k].length() - 1).trim(), x + 6.2F, y + 2.4F, col);
                Cards.suit(c, suit, x + 2.2F, y + 8.4F, 8, col);
            }
        }
    }
}
