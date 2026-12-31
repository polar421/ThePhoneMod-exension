package dev.thephonemod.games;

import java.util.List;

// The best five of up to seven cards as one number, higher is better
public final class PokerHand {
    private static final String[] NAMES = {
        "High card", "Pair", "Two pair", "Three of a kind", "Straight", "Flush", "Full house", "Four of a kind", "Straight flush"
    };
    private static final String[] RANKS = {"2", "3", "4", "5", "6", "7", "8", "9", "10", "Jack", "Queen", "King", "Ace"};

    private PokerHand() {
    }

    public static int score(int[] cards, int n) {
        int[] count = new int[13];
        int[] suits = new int[4];
        int[] bits = new int[4];
        int all = 0;
        for (int i = 0; i < n; i++) {
            int r = cards[i] % 13;
            int s = cards[i] / 13;
            count[r]++;
            suits[s]++;
            bits[s] |= 1 << r;
            all |= 1 << r;
        }

        for (int s = 0; s < 4; s++) {
            if (suits[s] >= 5) {
                int run = straight(bits[s]);
                // a full house or four of a kind can not come with a flush in seven cards
                return run >= 0 ? make(8, run, 0, 0, 0, 0) : five(5, bits[s]);
            }
        }

        int four = -1;
        int three = -1;
        int pair = -1;
        int low = -1;
        for (int r = 12; r >= 0; r--) {
            if (count[r] == 4) {
                four = r;
            } else if (count[r] == 3 && three < 0) {
                three = r;
            } else if (count[r] >= 2) {
                if (pair < 0) {
                    pair = r;
                } else if (low < 0) {
                    low = r;
                }
            }
        }

        if (four >= 0) {
            return make(7, four, best(all, four, -1), 0, 0, 0);
        }

        if (three >= 0 && pair >= 0) {
            return make(6, three, pair, 0, 0, 0);
        }

        int run = straight(all);
        if (run >= 0) {
            return make(4, run, 0, 0, 0, 0);
        }

        if (three >= 0) {
            int a = best(all, three, -1);
            return make(3, three, a, best(all, three, a), 0, 0);
        }

        if (low >= 0) {
            return make(2, pair, low, best(all, pair, low), 0, 0);
        }

        if (pair >= 0) {
            int a = best(all, pair, -1);
            int b = best(all, pair, a);
            int c = -1;
            for (int r = b - 1; r >= 0 && c < 0; r--) {
                if (r != pair && (all >> r & 1) != 0) {
                    c = r;
                }
            }

            return make(1, pair, a, b, Math.max(0, c), 0);
        }

        return five(0, all);
    }

    private static int five(int kind, int bits) {
        int[] top = new int[5];
        int n = 0;
        for (int r = 12; r >= 0 && n < 5; r--) {
            if ((bits >> r & 1) != 0) {
                top[n++] = r;
            }
        }

        return make(kind, top[0], top[1], top[2], top[3], top[4]);
    }

    private static int best(int bits, int notA, int notB) {
        for (int r = 12; r >= 0; r--) {
            if (r != notA && r != notB && (bits >> r & 1) != 0) {
                return r;
            }
        }

        return 0;
    }

    // the highest card of a straight, or -1; the ace also goes below the 2
    private static int straight(int bits) {
        for (int r = 12; r >= 4; r--) {
            if ((bits >> r - 4 & 31) == 31) {
                return r;
            }
        }

        return (bits & 0x100F) == 0x100F ? 3 : -1;
    }

    private static int make(int kind, int a, int b, int c, int d, int e) {
        return kind << 20 | a << 16 | b << 12 | c << 8 | d << 4 | e;
    }

    public static int score(List<Integer> hole, List<Integer> board) {
        int[] all = new int[hole.size() + board.size()];
        int n = 0;
        for (int c : hole) {
            all[n++] = c;
        }

        for (int c : board) {
            all[n++] = c;
        }

        return score(all, n);
    }

    public static int kind(int score) {
        return score >> 20;
    }

    public static String name(int score) {
        int kind = kind(score);
        int top = score >> 16 & 15;
        return switch (kind) {
            case 0 -> RANKS[top] + " high";
            case 1 -> "Pair of " + plural(top);
            case 8 -> top == 12 ? "Royal flush" : NAMES[8];
            default -> NAMES[kind];
        };
    }

    private static String plural(int rank) {
        return RANKS[rank] + (rank == 4 ? "es" : "s");
    }
}
