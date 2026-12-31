package dev.thephonemod.games.hd;

import dev.thephonemod.games.Bets;
import dev.thephonemod.games.BlackjackGame;
import dev.thephonemod.games.BlackjackGame.Phase;
import dev.thephonemod.games.Deck;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class BlackjackStage extends Stage {
    public record Result(boolean won, boolean natural, int chips) {
    }

    // a card on its way to its place
    private static final class Shown {
        final int card;
        float x = 116, y = 88, flip;
        boolean there;

        Shown(int card) {
            this.card = card;
        }
    }

    private static final int START = 1000, MOST = 999_999_999, MOST_BET = 50_000_000, MOST_COINS = 1000;
    private static final float EDGE = 94, DEALER_Y = 108, HAND_Y = 170, LOW = 230;

    private final Scene3D s = new Scene3D();
    private final Random random = new Random();
    private final Deck shoe = BlackjackGame.shoe(this.random);
    private final List<Shown> dealer = new ArrayList<>();
    private final List<List<Shown>> hands = new ArrayList<>();
    private BlackjackGame game;
    private int bet, last, coins;
    private float wait, paidFor, nod, shake, lookDown, sayFor;
    private boolean paid, real;
    private String say = "";
    private int sayColor;

    public BlackjackStage(Phone phone) {
        super(phone);
        if (this.chips() < Cards.WORTH[0]) this.chips(START);
        this.real = phone.get("blackjack.coins") == 1 && phone.coins() >= Cards.WORTH[0];
        this.bet = Math.min(this.real ? 25 : 50, this.most());
    }

    public BlackjackGame game() {
        return this.game;
    }

    public int chips() {
        return this.real ? this.phone.coins() : this.phone.get("blackjack.chips");
    }

    private int most() {
        return Math.min(this.real ? MOST_COINS : MOST_BET, this.chips()) / Cards.WORTH[0] * Cards.WORTH[0];
    }

    private void pay(int n) {
        if (this.real) this.phone.stake(n);
        else this.chips(this.chips() - n);
    }

    // free chips or phone coins
    private void swap() {
        this.real = !this.real;
        this.phone.set("blackjack.coins", this.real ? 1 : 0);
        this.bet = Math.min(this.real ? 25 : 50, this.most());
        this.phone.sound("chips");
        this.tell(this.real ? "Playing for coins" : "Playing for free", Ui.GOLD);
    }

    private boolean onSwap(float x, float y) {
        return in(x, y, W - 58, 33, 53, 15);
    }

    private void chips(int n) {
        n = Math.min(n, MOST);
        this.phone.set("blackjack.chips", n);
        if (n > this.phone.get("blackjack")) this.phone.set("blackjack", n);
    }

    // between two hands, time to bet
    private boolean betting() {
        return this.game == null || this.paid && this.paidFor > 0.9F;
    }

    private boolean mine() {
        return this.game != null && this.game.phase == Phase.PLAY && this.still();
    }

    private boolean still() {
        if (this.missing() != null) return false;
        for (Shown c : this.dealer) if (!c.there) return false;
        for (List<Shown> h : this.hands) for (Shown c : h) if (!c.there) return false;
        return true;
    }

    @Override
    public Bets.Round round() {
        BlackjackGame g = this.game;
        Bets.Offer[] offer = this.real ? new Bets.Offer[0] : new Bets.Offer[]{new Bets.Offer("Beat the dealer in the next hand", 2)};
        if (g == null) return Bets.Round.menu("Blackjack", offer);
        Bets.End end = !this.paid ? null : g.back > g.paid ? Bets.End.WON : g.back == g.paid ? Bets.End.DRAW : Bets.End.LOST;
        return Bets.Round.of("Blackjack", g, true, end, 0, offer);
    }

    @Override
    public boolean busy() {
        return !this.betting();
    }

    // ---- touch and keys ----

    private static float moneyX(int i) {
        return 7.5F + i * 25;
    }

    @Override
    public void release(float x, float y) {
        if (onBack(x, y)) {
            this.phone.back();
            return;
        }
        if (this.betting()) {
            if (this.onSwap(x, y)) {
                this.swap();
                return;
            }
            if (this.chips() < Cards.WORTH[0]) {
                if (in(x, y, 20, LOW + 6, 100, 20)) this.refill();
                return;
            }
            for (int i = 0; i < Cards.WORTH.length; i++) if (in(x, y, moneyX(i), LOW, 25, 25)) this.add(Cards.WORTH[i]);
            if (in(x, y, 8, LOW + 30, 40, 20)) this.clear();
            if (in(x, y, 52, LOW + 30, 80, 20)) this.deal();
        } else if (this.mine() && y >= LOW - 1 && y < LOW + 46) {
            int b = (x < 70 ? 0 : 1) + (y < LOW + 22 ? 0 : 2);
            switch (b) {
                case 0 -> this.hit();
                case 1 -> this.stand();
                case 2 -> this.twice();
                default -> this.split();
            }
        }
    }

    @Override
    public void second(float x, float y) {
        // take one back
        for (int i = 0; i < Cards.WORTH.length && this.betting(); i++) {
            if (in(x, y, moneyX(i), LOW, 25, 25) && this.bet >= Cards.WORTH[i]) {
                this.bet -= Cards.WORTH[i];
                this.phone.sound("tap");
            }
        }
    }

    @Override
    public boolean key(int code) {
        boolean go = code == SPACE || code == UP || code == W_KEY;
        if (this.betting()) {
            if (!go) return false;
            if (this.chips() < Cards.WORTH[0]) this.refill();
            else this.deal();
            return true;
        }
        if (!this.mine()) return go;
        if (go) this.hit();
        else if (code == S || code == DOWN) this.stand();
        else if (code == D || code == RIGHT) this.twice();
        else if (code == F || code == LEFT) this.split();
        else return false;
        return true;
    }

    private void refill() {
        if (this.real) {
            this.swap();
            return;
        }
        this.chips(START);
        this.bet = 50;
        this.phone.sound("great");
        this.tell("On the house!", Ui.GREEN);
    }

    private void add(int n) {
        if (this.bet + n > this.most()) {
            this.tell(this.bet + n > this.chips() ? this.real ? "Not enough coins" : "Not enough chips" : "That's the most you can bet", Ui.RED);
            this.phone.note("bass", 0.8F, 0.4F);
            return;
        }
        this.bet += n;
        this.phone.sound("chips");
    }

    private void clear() {
        this.bet = 0;
        this.phone.sound("tap");
    }

    private void deal() {
        this.bet = Math.min(this.bet, this.most());
        if (this.real && this.phone.winnable() == 0) {
            this.tell("The house is out of coins today", Ui.RED);
            return;
        }
        if (this.bet < Cards.WORTH[0]) {
            this.tell("Bet something first", Ui.RED);
            return;
        }
        if (this.shoe.left() < 90) this.shoe.shuffle();
        this.last = this.bet;
        this.pay(this.bet);
        this.game = new BlackjackGame(this.shoe, this.bet);
        this.dealer.clear();
        this.hands.clear();
        this.hands.add(new ArrayList<>());
        this.paid = false;
        this.wait = this.paidFor = this.sayFor = 0;
        this.coins = 0;
        this.phone.sound("chips");
    }

    private void hit() {
        this.game.hit();
        this.phone.sound("tap");
    }

    private void stand() {
        this.game.stand();
        this.phone.sound("tap");
        this.wait = 0.2F;
    }

    private void twice() {
        if (!this.game.canDouble(this.chips())) return;
        this.pay(this.game.doubleDown());
        this.phone.sound("chips");
    }

    private void split() {
        if (!this.game.canSplit(this.chips())) return;
        int at = this.game.at;
        this.pay(this.game.split());
        List<Shown> n = new ArrayList<>();
        n.add(this.hands.get(at).remove(1));
        this.hands.add(at + 1, n);
        this.phone.sound("chips");
    }

    private void tell(String s, int col) {
        this.say = s;
        this.sayColor = col;
        this.sayFor = 2.2F;
    }

    // ---- what happens on its own ----

    // the pile the next card has to go to, null when all are out
    private List<Shown> missing() {
        BlackjackGame g = this.game;
        if (g == null) return null;
        for (int i = 0; i < 24; i++) {
            for (int h = 0; h < this.hands.size(); h++) if (this.hands.get(h).size() == i && g.hands.get(h).cards.size() > i) return this.hands.get(h);
            if (this.dealer.size() == i && g.dealer.size() > i) return this.dealer;
        }
        return null;
    }

    private void step(float dt) {
        BlackjackGame g = this.game;
        this.wait -= dt;
        this.sayFor -= dt;
        this.nod = Math.max(0, this.nod - dt);
        this.shake = Math.max(0, this.shake - dt);
        List<Shown> to = this.missing();
        if (to != null && this.wait <= 0) {
            List<Integer> from = to == this.dealer ? g.dealer : g.hands.get(this.hands.indexOf(to)).cards;
            to.add(new Shown(from.get(to.size())));
            this.wait = 0.24F;
            this.lookDown = 0.5F;
            this.phone.sound("turn");
        }
        this.lookDown = Math.max(0, this.lookDown - dt);
        if (g == null) return;
        if (this.paid) {
            this.paidFor += dt;
            return;
        }
        if (to != null || !this.still() || this.wait > 0) return;
        if (g.phase == Phase.DEALER && this.hidden() < 0) {
            g.dealerStep();
            this.wait = 0.45F;
        } else if (g.phase == Phase.DONE && this.hidden() < 0) {
            this.settle();
        }
    }

    // the dealer's second card stays face down until it is their turn
    private int hidden() {
        if (this.dealer.size() < 2) return -1;
        boolean show = this.game.phase != Phase.PLAY && this.missing() == null;
        return show && this.dealer.get(1).flip >= 1 ? -1 : 1;
    }

    private void settle() {
        BlackjackGame g = this.game;
        this.paid = true;
        this.paidFor = 0;
        if (this.real) this.phone.payOut(g.paid, g.back);
        else this.chips(this.chips() + g.back);
        int net = g.back - g.paid;
        boolean natural = g.hands.get(0).result == BlackjackGame.Result.BLACKJACK;
        this.coins = this.phone.finished(new Result(net > 0, natural, net));
        String more = net > 0 ? " +" + Cards.money(net) : "";
        String what = g.hands.size() == 1 ? g.hands.get(0).result.text : net > 0 ? "You win" : net < 0 ? "Dealer wins" : "Push";
        this.tell(what + more, net > 0 ? Ui.GOLD : net < 0 ? Ui.RED : 0xFFFFFFFF);
        this.sayFor = 60;
        if (natural) this.phone.sound("win");
        else if (net > 0) this.phone.sound("good");
        else if (net < 0) this.phone.note("bass", 0.7F, 0.5F);
        else this.phone.sound("tap");
        if (net > 0) this.nod = 1.2F;
        if (net < 0) this.shake = 1.2F;
        this.bet = Math.min(this.last, this.most());
    }

    // ---- drawing ----

    @Override
    public void draw(Canvas c, float dt, boolean running) {
        if (!running) dt = 0;
        this.time += dt;
        if (dt > 0) this.step(dt);
        this.room(c);
        Saloon.table(c, "green_wool", EDGE);
        if (this.game == null) {
            Saloon.print(c, "Blackjack pays 3 to 2", 121, 7);
            Saloon.print(c, "Dealer stands on 17", 133, 7);
            Saloon.print(c, "Get closer to 21 than the dealer", 184, 4.67F);
            Saloon.print(c, "without going over", 192, 4.67F);
        } else if (!this.paid || this.hands.size() == 1) {
            Saloon.print(c, "Dealer stands on 17", 148, 4.67F);
        }
        this.cards(c, dt);
        this.low(c);
        if (this.sayFor > 0) {
            float w = c.textWidth(this.say, 9.33F);
            c.textMid(this.say, W / 2F, 155, w < W - 12 ? 9.33F : 7, this.sayColor);
        }
        this.backButton(c);
        String chips = Cards.money(this.chips());
        float w = c.textWidth(chips, 7) + 20;
        c.rect(W - 5 - w, 17, w, 14, 0xB0000000);
        c.pic(Mc.item(this.real ? "gold_nugget" : "gold_ingot"), W - 4 - w, 18, 12, 12);
        c.text(chips, W - 8 - c.textWidth(chips, 7), 20.5F, 7, Ui.GOLD);
        if (this.betting()) Ui.button(c, W - 58, 33, 53, 15, this.real ? "Use chips" : "Bet coins", this.hot(W - 58, 33, 53, 15));
        if (!running && this.busy()) paused(c);
    }

    private void room(Canvas c) {
        Scene3D s = this.s;
        Saloon.begin(c, s, 46, 1.62F, 57);
        Saloon.lanterns(s, 1.02F, 2.45F);
        Mob.Act a = new Mob.Act();
        a.time = this.time;
        a.headYaw = this.shake > 0 ? (float)Math.sin(this.shake * 16) * 0.35F : (float)Math.sin(this.time * 0.6F) * 0.12F;
        a.headPitch = this.nod > 0 ? Math.abs((float)Math.sin(this.nod * 8)) * 0.3F : this.lookDown > 0 || this.mine() ? 0.22F : 0.02F;
        s.push().move(0, 0, 0.1F).scale(0.94F);
        Mob.draw(s, "villager", Mc.layers("entity/villager/villager", "entity/villager/type/plains", "entity/villager/profession/librarian"), a, 1);
        s.pop();
        s.end();
    }

    private void slide(Canvas c, Shown card, float x, float y, float dt, boolean up, boolean small) {
        float k = 1 - (float)Math.exp(-dt * 16);
        card.x += (x - card.x) * k;
        card.y += (y - card.y) * k;
        if (Math.abs(x - card.x) + Math.abs(y - card.y) < 1) {
            card.x = x;
            card.y = y;
            card.there = true;
        }
        if (up) card.flip = Math.min(1, card.flip + dt * 4.5F);
        Cards.draw(c, card.card, card.x, card.y, small, card.flip);
    }

    private void cards(Canvas c, float dt) {
        BlackjackGame g = this.game;
        if (g == null) return;
        int n = Math.max(2, this.dealer.size());
        float gap = Math.min(Cards.W + 2, 66F / (n - 1)), x = W / 2F - (gap * (n - 1) + Cards.W) / 2;
        boolean reveal = g.phase != Phase.PLAY && this.dealer.size() > 1 && this.missing() != this.dealer && this.handsOut();
        for (int i = 0; i < this.dealer.size(); i++) this.slide(c, this.dealer.get(i), x + i * gap, DEALER_Y, dt, i != 1 || reveal, false);
        List<Integer> open = new ArrayList<>();
        for (Shown d : this.dealer) if (d.there && d.flip > 0.5F) open.add(d.card);
        if (!open.isEmpty()) Saloon.tag(c, String.valueOf(BlackjackGame.total(open)), x + gap * (n - 1) + Cards.W + 11, DEALER_Y + 12, 0xFFFFFFFF);

        int count = this.hands.size();
        boolean small = count > 2;
        for (int h = 0; h < count; h++) {
            List<Shown> hand = this.hands.get(h);
            BlackjackGame.Hand real = g.hands.get(h);
            boolean now = this.mine() && h == g.at;
            float mid = count == 1 ? W / 2F : 8 + 124F / count * (h + 0.5F), cw = small ? Cards.SMALL_W : Cards.W, ch = small ? Cards.SMALL_H : Cards.H;
            int k = Math.max(2, hand.size());
            float off = Math.min(count == 1 ? cw + 2 : small ? 10 : 14, (count == 1 ? 52 : 124F / count - cw - 4) / (k - 1));
            float left = mid - (off * (k - 1) + cw) / 2, y = HAND_Y + Cards.H - ch;
            if (now && count > 1) c.rect(left - 2, y - 2, off * (k - 1) + cw + 4, ch + 4, Ui.GOLD);
            for (int i = 0; i < hand.size(); i++) this.slide(c, hand.get(i), left + i * off, y, dt, true, small);
            List<Integer> seen = new ArrayList<>();
            for (Shown d : hand) if (d.there) seen.add(d.card);
            if (seen.isEmpty()) continue;
            int t = BlackjackGame.total(seen);
            boolean soft = BlackjackGame.soft(seen) && t < 21 && now;
            String total = soft ? t - 10 + "/" + t : String.valueOf(t);
            int col = t > 21 ? Ui.RED : t == 21 ? Ui.GOLD : 0xFFFFFFFF;
            if (count == 1) {
                Saloon.tag(c, total, left + off * (k - 1) + cw + (soft ? 15 : 11), HAND_Y + 12, col);
                Cards.pile(c, real.bet, 19, HAND_Y + 23, 14, 6);
                c.textMid(Cards.money(real.bet), 19, HAND_Y + 25, 7, 0xFFFFFFFF);
            } else {
                Saloon.tag(c, total, mid, HAND_Y + Cards.H + 1, col);
                String b = this.paid && real.result != null ? real.result.text : Cards.money(real.bet);
                c.textMid(b, mid, HAND_Y + Cards.H + 13.5F, 4.67F, this.paid ? Ui.GOLD : 0xFFFFFFFF);
            }
        }
        if (this.paid && this.coins > 0) {
            String t = "+" + this.coins + (this.real ? " bonus" : " coins");
            float w = c.textWidth(t, 7) + 13;
            float y = count == 1 ? 211 : 146;
            c.pic(Mc.item("gold_nugget"), W / 2F - w / 2 - 2, y - 2, 11, 11);
            c.text(t, W / 2F - w / 2 + 11, y, 7, Ui.GOLD);
        }
    }

    private boolean handsOut() {
        for (int h = 0; h < this.hands.size(); h++) if (this.hands.get(h).size() < this.game.hands.get(h).cards.size()) return false;
        return true;
    }

    private void low(Canvas c) {
        int chips = this.chips();
        if (this.betting()) {
            if (chips < Cards.WORTH[0]) {
                c.textMid(this.real ? "You're out of coins" : "You're out of chips", W / 2F, LOW - 6, 7, 0xFFFFFFFF);
                Ui.button(c, 20, LOW + 6, 100, 20, this.real ? "Play with chips" : "Free refill", this.hot(20, LOW + 6, 100, 20));
                return;
            }
            for (int i = 0; i < Cards.WORTH.length; i++) {
                float x = moneyX(i);
                boolean can = this.bet + Cards.WORTH[i] <= chips;
                Ui.slot(c, x, LOW, 25);
                if (can && this.hot(x, LOW, 25, 25)) c.rect(x + 1, LOW + 1, 23, 23, 0x80FFFFFF);
                c.pic(Mc.item(Cards.MONEY[i]), x + 5, LOW + 1, 15, 15, can ? 1 : 0.35F);
                String w = String.valueOf(Cards.WORTH[i]);
                c.textMid(w, x + 12.5F, LOW + 16, c.textWidth(w, 7) < 23 ? 7 : 4.67F, can ? 0xFFFFFFFF : Ui.GREY);
            }
            Ui.button(c, 8, LOW + 30, 40, 20, "Clear", this.hot(8, LOW + 30, 40, 20), this.bet > 0);
            Ui.button(c, 52, LOW + 30, 80, 20, this.bet > 0 ? "Bet " + Cards.money(this.bet) : "Place a bet", this.hot(52, LOW + 30, 80, 20), this.bet > 0);
            return;
        }
        BlackjackGame g = this.game;
        boolean on = this.mine();
        String[] names = {"Hit", "Stand", "Double", "Split"};
        for (int i = 0; i < 4; i++) {
            float x = i % 2 == 0 ? 8 : 71, y = LOW + i / 2 * 23;
            boolean can = on && (i < 2 || (i == 2 ? g.canDouble(chips) : g.canSplit(chips)));
            Ui.button(c, x, y, 61, 21, names[i], this.hot(x, y, 61, 21), can);
        }
    }
}
