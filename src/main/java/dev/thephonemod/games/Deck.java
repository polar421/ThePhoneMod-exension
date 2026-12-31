package dev.thephonemod.games;

import java.util.Random;

// Cards are 0 to 51: suit * 13 + rank, ranks from the 2 up to the ace
public final class Deck {
    public static final int SPADES = 0;
    public static final int HEARTS = 1;
    public static final int CLUBS = 2;
    public static final int DIAMONDS = 3;
    private static final String[] NAMES = {"2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K", "A"};
    private final int[] cards;
    private final Random random;
    private int next;

    public Deck(Random random, int packs) {
        this.random = random;
        this.cards = new int[packs * 52];
        for (int i = 0; i < this.cards.length; i++) {
            this.cards[i] = i % 52;
        }

        this.shuffle();
    }

    public void shuffle() {
        for (int i = this.cards.length - 1; i > 0; i--) {
            int j = this.random.nextInt(i + 1);
            int t = this.cards[i];
            this.cards[i] = this.cards[j];
            this.cards[j] = t;
        }

        this.next = 0;
    }

    public int left() {
        return this.cards.length - this.next;
    }

    public int draw() {
        if (this.next == this.cards.length) {
            this.shuffle();
        }

        return this.cards[this.next++];
    }

    public static int suit(int card) {
        return card / 13;
    }

    // 0 for a 2 up to 12 for an ace
    public static int rank(int card) {
        return card % 13;
    }

    public static boolean red(int card) {
        return suit(card) % 2 == 1;
    }

    public static String name(int card) {
        return NAMES[rank(card)];
    }
}
