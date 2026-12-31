package dev.thephonemod.games;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

// One round against the dealer. The chips are only for playing, they are never phone coins.
public final class BlackjackGame {
    public static final int DEALER_STANDS = 17;
    private static final int MOST_HANDS = 3;

    public enum Phase {
        PLAY,
        DEALER,
        DONE
    }

    public enum Result {
        BLACKJACK("Blackjack!"),
        WIN("You win"),
        PUSH("Push"),
        LOSE("Dealer wins"),
        BUST("Bust");

        public final String text;

        Result(String text) {
            this.text = text;
        }
    }

    public static final class Hand {
        public final List<Integer> cards = new ArrayList<>();
        public int bet;
        public boolean doubled;
        public boolean stood;
        public boolean fromSplit;
        public Result result;

        public int total() {
            return BlackjackGame.total(this.cards);
        }
    }

    private final Deck deck;
    public final List<Integer> dealer = new ArrayList<>();
    public final List<Hand> hands = new ArrayList<>();
    public final int bet;
    public int at;
    public Phase phase = Phase.PLAY;
    // chips that went onto the table and chips that came back
    public int paid;
    public int back;

    public BlackjackGame(Deck deck, int bet) {
        this.deck = deck;
        this.bet = bet;
        this.paid = bet;
        Hand h = new Hand();
        h.bet = bet;
        this.hands.add(h);
        h.cards.add(deck.draw());
        this.dealer.add(deck.draw());
        h.cards.add(deck.draw());
        this.dealer.add(deck.draw());
        // the dealer looks for a blackjack first
        if (blackjack(h) || total(this.dealer) == 21) {
            this.finish();
        }
    }

    public static int worth(int card) {
        int r = Deck.rank(card);
        return r == 12 ? 11 : Math.min(10, r + 2);
    }

    public static int total(List<Integer> cards) {
        int sum = 0;
        int aces = 0;
        for (int c : cards) {
            sum += worth(c);
            aces += Deck.rank(c) == 12 ? 1 : 0;
        }

        while (sum > 21 && aces-- > 0) {
            sum -= 10;
        }

        return sum;
    }

    // an ace still counts as 11
    public static boolean soft(List<Integer> cards) {
        int hard = 0;
        boolean ace = false;
        for (int c : cards) {
            hard += Deck.rank(c) == 12 ? 1 : worth(c);
            ace |= Deck.rank(c) == 12;
        }

        return ace && hard + 10 <= 21;
    }

    private static boolean blackjack(Hand h) {
        return h.cards.size() == 2 && !h.fromSplit && h.total() == 21;
    }

    public Hand hand() {
        return this.hands.get(Math.min(this.at, this.hands.size() - 1));
    }

    public boolean canDouble(int chips) {
        return this.phase == Phase.PLAY && this.hand().cards.size() == 2 && chips >= this.hand().bet;
    }

    public boolean canSplit(int chips) {
        Hand h = this.hand();
        return this.phase == Phase.PLAY && h.cards.size() == 2 && this.hands.size() < MOST_HANDS && chips >= h.bet && worth(h.cards.get(0)) == worth(h.cards.get(1));
    }

    public void hit() {
        if (this.phase == Phase.PLAY) {
            this.hand().cards.add(this.deck.draw());
            this.check();
        }
    }

    public void stand() {
        if (this.phase == Phase.PLAY) {
            this.hand().stood = true;
            this.check();
        }
    }

    // both cost the same again; the caller takes it off the player's chips
    public int doubleDown() {
        Hand h = this.hand();
        int more = h.bet;
        this.paid += more;
        h.bet += more;
        h.doubled = h.stood = true;
        h.cards.add(this.deck.draw());
        this.check();
        return more;
    }

    public int split() {
        Hand h = this.hand();
        boolean aces = Deck.rank(h.cards.get(0)) == 12;
        Hand n = new Hand();
        n.bet = h.bet;
        n.fromSplit = h.fromSplit = true;
        n.cards.add(h.cards.remove(1));
        h.cards.add(this.deck.draw());
        n.cards.add(this.deck.draw());
        // split aces get one card each
        n.stood = h.stood = aces;
        this.hands.add(this.at + 1, n);
        this.paid += n.bet;
        this.check();
        return n.bet;
    }

    private void check() {
        while (this.at < this.hands.size()) {
            Hand h = this.hands.get(this.at);
            if (!h.stood && h.total() < 21) {
                return;
            }

            this.at++;
        }

        for (Hand h : this.hands) {
            if (h.total() <= 21) {
                this.phase = Phase.DEALER;
                return;
            }
        }

        this.finish();
    }

    // one card at a time, so that it can be watched
    public void dealerStep() {
        if (this.phase != Phase.DEALER) {
            return;
        }

        if (total(this.dealer) < DEALER_STANDS) {
            this.dealer.add(this.deck.draw());
        } else {
            this.finish();
        }
    }

    private void finish() {
        this.phase = Phase.DONE;
        int d = total(this.dealer);
        boolean natural = this.dealer.size() == 2 && d == 21;
        for (Hand h : this.hands) {
            int t = h.total();
            if (t > 21) {
                h.result = Result.BUST;
            } else if (blackjack(h) && !natural) {
                h.result = Result.BLACKJACK;
            } else if (natural && !blackjack(h)) {
                h.result = Result.LOSE;
            } else {
                h.result = d > 21 || t > d ? Result.WIN : t == d ? Result.PUSH : Result.LOSE;
            }

            this.back += switch (h.result) {
                case BLACKJACK -> h.bet * 5 / 2;
                case WIN -> h.bet * 2;
                case PUSH -> h.bet;
                default -> 0;
            };
        }
    }

    public static Deck shoe(Random random) {
        return new Deck(random, 6);
    }
}
