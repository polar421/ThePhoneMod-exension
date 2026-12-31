package dev.thephonemod.games;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

// Texas Hold'em, no limit, until one of the five has all the chips. Seat 0 is the player.
// The chips stay at the table, a buy-in in coins is a bet on winning it.
public final class PokerGame {
    public static final int SEATS = 5;
    public static final int CHIPS = 1000;
    public static final int UNIT = 5;
    private static final int[] BLINDS = {20, 30, 50, 80, 120, 200, 300, 500, 800, 1200, 2000};
    private static final int HANDS_A_LEVEL = 5;

    public enum Phase {
        BET,
        NEXT,
        PAID,
        OVER
    }

    public enum Did {
        NOTHING(""),
        SMALL("Small"),
        BIG("Big"),
        FOLD("Fold"),
        CHECK("Check"),
        CALL("Call"),
        BET("Bet"),
        RAISE("Raise"),
        ALL_IN("All in");

        public final String text;

        Did(String text) {
            this.text = text;
        }
    }

    public static final class Seat {
        public PokerBot.Kind bot;
        public final int[] cards = new int[2];
        public int chips = CHIPS;
        // on the table in this round of betting, and in the whole hand
        public int bet;
        public int in;
        public int won;
        public int score = -1;
        public boolean folded;
        public boolean out;
        public Did did = Did.NOTHING;
        public int place;
        private boolean acted;

        public boolean playing() {
            return !this.out && !this.folded;
        }
    }

    private final Random random;
    private final Deck deck;
    public final Seat[] seats = new Seat[SEATS];
    public final List<Integer> board = new ArrayList<>();
    public Phase phase = Phase.BET;
    public int button;
    public int turn;
    public int hand;
    // what everyone has to match, and by how much it has to go up at least
    public int current;
    private int step;
    public int raises;
    // everyone left shows their cards
    public boolean open;

    public PokerGame(long seed) {
        this.random = new Random(seed);
        this.deck = new Deck(this.random, 1);
        List<PokerBot.Kind> bots = new ArrayList<>(List.of(PokerBot.Kind.values()));
        for (int i = 0; i < SEATS; i++) {
            this.seats[i] = new Seat();
            if (i > 0) {
                this.seats[i].bot = bots.remove(this.random.nextInt(bots.size()));
            }
        }

        this.button = this.random.nextInt(SEATS);
        this.deal();
    }

    public int big() {
        return BLINDS[Math.min(BLINDS.length - 1, (this.hand - 1) / HANDS_A_LEVEL)];
    }

    public int left() {
        int n = 0;
        for (Seat s : this.seats) {
            n += s.out ? 0 : 1;
        }

        return n;
    }

    private int playing() {
        int n = 0;
        for (Seat s : this.seats) {
            n += s.playing() ? 1 : 0;
        }

        return n;
    }

    // still in the hand with chips to bet
    private int able() {
        int n = 0;
        for (Seat s : this.seats) {
            n += s.playing() && s.chips > 0 ? 1 : 0;
        }

        return n;
    }

    public int pot() {
        int sum = 0;
        for (Seat s : this.seats) {
            sum += s.in;
        }

        return sum;
    }

    private int after(int seat) {
        do {
            seat = (seat + 1) % SEATS;
        } while (this.seats[seat].out);
        return seat;
    }

    private void deal() {
        this.hand++;
        this.deck.shuffle();
        this.board.clear();
        this.open = false;
        for (Seat s : this.seats) {
            s.bet = s.in = s.won = 0;
            s.score = -1;
            s.folded = s.acted = false;
            s.did = Did.NOTHING;
        }

        this.button = this.after(this.button);
        for (int i = 0; i < 2; i++) {
            for (Seat s : this.seats) {
                if (!s.out) {
                    s.cards[i] = this.deck.draw();
                }
            }
        }

        // with two left the button pays the small blind
        int small = this.left() == 2 ? this.button : this.after(this.button);
        int big = this.after(small);
        this.pay(this.seats[small], this.big() / 2 / UNIT * UNIT);
        this.seats[small].did = Did.SMALL;
        this.pay(this.seats[big], this.big());
        this.seats[big].did = Did.BIG;
        this.current = this.step = this.big();
        this.raises = 0;
        this.turn = big;
        this.go();
    }

    private void pay(Seat s, int chips) {
        chips = Math.min(chips, s.chips);
        s.chips -= chips;
        s.bet += chips;
        s.in += chips;
    }

    // betting

    public int toCall(int seat) {
        Seat s = this.seats[seat];
        return Math.min(s.chips, Math.max(0, this.current - s.bet));
    }

    public boolean canRaise(int seat) {
        Seat s = this.seats[seat];
        return !s.acted && s.chips > this.current - s.bet && this.able() > 1;
    }

    public int leastRaise(int seat) {
        return Math.min(this.mostRaise(seat), this.current + this.step);
    }

    public int mostRaise(int seat) {
        return this.seats[seat].bet + this.seats[seat].chips;
    }

    public void fold() {
        Seat s = this.seats[this.turn];
        s.folded = true;
        s.did = Did.FOLD;
        this.go();
    }

    // a check when there is nothing to call
    public void call() {
        Seat s = this.seats[this.turn];
        int more = this.toCall(this.turn);
        this.pay(s, more);
        s.acted = true;
        s.did = more == 0 ? Did.CHECK : s.chips == 0 ? Did.ALL_IN : Did.CALL;
        this.go();
    }

    public void raise(int to) {
        if (!this.canRaise(this.turn)) {
            this.call();
            return;
        }

        Seat s = this.seats[this.turn];
        to = Math.max(this.leastRaise(this.turn), Math.min(this.mostRaise(this.turn), to / UNIT * UNIT));
        int by = to - this.current;
        this.pay(s, to - s.bet);
        s.did = s.chips == 0 ? Did.ALL_IN : this.current == 0 ? Did.BET : Did.RAISE;
        this.current = to;
        this.raises++;
        // going all in for less than a full raise doesn't let the others raise again
        if (by >= this.step) {
            this.step = by;
            for (Seat o : this.seats) {
                o.acted = false;
            }
        }

        s.acted = true;
        this.go();
    }

    private void go() {
        if (this.playing() == 1) {
            this.giveBack();
            for (Seat s : this.seats) {
                if (s.playing()) {
                    s.won = this.pot();
                    s.chips += s.won;
                }
            }

            this.phase = Phase.PAID;
            return;
        }

        if (this.find(this.turn)) {
            this.phase = Phase.BET;
            return;
        }

        this.giveBack();
        this.open = this.able() < 2;
        this.phase = Phase.NEXT;
    }

    private boolean find(int from) {
        boolean more = this.able() > 1;
        for (int i = 1; i <= SEATS; i++) {
            Seat s = this.seats[(from + i) % SEATS];
            if (s.playing() && s.chips > 0 && (s.bet < (more ? this.current : this.others(s)) || !s.acted && more)) {
                this.turn = (from + i) % SEATS;
                return true;
            }
        }

        this.turn = -1;
        return false;
    }

    // the most anyone else still in the hand has bet
    private int others(Seat me) {
        int most = 0;
        for (Seat s : this.seats) {
            most = s != me && s.playing() ? Math.max(most, s.bet) : most;
        }

        return most;
    }

    // what nobody could or wanted to match
    private void giveBack() {
        Seat top = null;
        int second = 0;
        for (Seat s : this.seats) {
            if (top == null || s.in > top.in) {
                second = top == null ? 0 : top.in;
                top = s;
            } else {
                second = Math.max(second, s.in);
            }
        }

        int back = top.in - second;
        top.in -= back;
        top.bet = Math.max(0, top.bet - back);
        top.chips += back;
    }

    // the next cards on the table, or the end of the hand
    public void next() {
        if (this.phase != Phase.NEXT) {
            return;
        }

        if (this.board.size() == 5) {
            this.showdown();
            return;
        }

        for (Seat s : this.seats) {
            s.bet = 0;
            s.acted = false;
            if (s.did != Did.FOLD && s.did != Did.ALL_IN) {
                s.did = Did.NOTHING;
            }
        }

        for (int i = this.board.isEmpty() ? 3 : 1; i > 0; i--) {
            this.board.add(this.deck.draw());
        }

        this.current = 0;
        this.step = this.big();
        this.raises = 0;
        this.phase = this.able() > 1 && this.find(this.button) ? Phase.BET : Phase.NEXT;
    }

    private void showdown() {
        this.open = true;
        for (Seat s : this.seats) {
            s.bet = 0;
            if (s.playing()) {
                s.score = this.score(s);
            }
        }

        // whoever put in less can only win that much from each of the others
        int done = 0;
        while (true) {
            int level = Integer.MAX_VALUE;
            for (Seat s : this.seats) {
                if (s.playing() && s.in > done) {
                    level = Math.min(level, s.in);
                }
            }

            if (level == Integer.MAX_VALUE) {
                break;
            }

            int pot = 0;
            int best = -1;
            int winners = 0;
            for (Seat s : this.seats) {
                pot += Math.max(0, Math.min(s.in, level) - done);
                if (s.playing() && s.in >= level) {
                    winners = s.score > best ? 1 : s.score == best ? winners + 1 : winners;
                    best = Math.max(best, s.score);
                }
            }

            int each = pot / winners / UNIT * UNIT;
            int rest = pot - each * winners;
            for (int i = 1; i <= SEATS; i++) {
                Seat s = this.seats[(this.button + i) % SEATS];
                if (s.playing() && s.in >= level && s.score == best) {
                    int odd = Math.min(rest, UNIT);
                    rest -= odd;
                    s.won += each + odd;
                }
            }

            done = level;
        }

        for (Seat s : this.seats) {
            s.chips += s.won;
        }

        this.phase = Phase.PAID;
    }

    public int score(Seat s) {
        return PokerHand.score(List.of(s.cards[0], s.cards[1]), this.board);
    }

    public void nextHand() {
        if (this.phase != Phase.PAID) {
            return;
        }

        int before = this.left();
        int gone = 0;
        for (Seat s : this.seats) {
            gone += !s.out && s.chips == 0 ? 1 : 0;
        }

        for (Seat s : this.seats) {
            if (!s.out && s.chips == 0) {
                s.out = true;
                s.place = before - gone + 1;
            }
        }

        if (this.seats[0].out || this.left() == 1) {
            this.phase = Phase.OVER;
            if (!this.seats[0].out) {
                this.seats[0].place = 1;
            }

            return;
        }

        this.deal();
    }

    public boolean over() {
        return this.phase == Phase.OVER;
    }

    public int place() {
        return this.seats[0].place;
    }
}
