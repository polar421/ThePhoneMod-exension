package dev.thephonemod.games;

import java.util.Random;

// Plays its hand out against random cards a few hundred times to see how good it is.
// It only knows its own cards and those on the table.
public final class PokerBot {
    public enum Kind {
        VILLAGER("Villager", -0.05F, 0.2F, 0.03F),
        PIGLIN("Piglin", 0.06F, 0.7F, 0.1F),
        WITCH("Witch", 0.01F, 0.5F, 0.17F),
        CREEPER("Creeper", 0.05F, 0.95F, 0.12F),
        SKELETON("Skeleton", -0.02F, 0.6F, 0.05F),
        PILLAGER("Pillager", 0.02F, 0.8F, 0.07F);

        public final String title;
        // how much it plays, how hard it bets and how often it lies
        private final float loose;
        private final float bold;
        private final float bluff;

        Kind(String title, float loose, float bold, float bluff) {
            this.title = title;
            this.loose = loose;
            this.bold = bold;
            this.bluff = bluff;
        }
    }

    private static final int TRIES = 350;

    private PokerBot() {
    }

    public static void move(PokerGame g, Random random) {
        PokerGame.Seat s = g.seats[g.turn];
        Kind k = s.bot;
        int others = 0;
        for (PokerGame.Seat o : g.seats) {
            others += o != s && o.playing() ? 1 : 0;
        }

        float good = chance(g, g.turn, random);
        float fair = 1.0F / (others + 1);
        // 0 is an average hand, 1 can't lose
        float edge = (good - fair) / (1 - fair);
        int call = g.toCall(g.turn);
        int pot = g.pot();
        boolean early = g.board.isEmpty();
        boolean lie = random.nextFloat() < k.bluff;
        if (call == 0) {
            if (g.canRaise(g.turn) && (edge > 0.34F - 0.2F * k.bold + random.nextFloat() * 0.12F || lie && others < 3)) {
                bet(g, s, Math.max(g.big(), Math.round(pot * (0.4F + 0.4F * Math.max(0, edge) + random.nextFloat() * 0.25F))), edge);
            } else {
                g.call();
            }

            return;
        }

        float price = (float)call / (pot + call);
        if (early && call <= g.big() * 2) {
            price *= 0.78F;
        }

        float big = call > s.chips * 0.35F ? 0.05F : 0;
        if (good + k.loose < price + big + 0.06F) {
            if (lie && others < 3 && g.canRaise(g.turn) && call < s.chips / 6 && g.raises < 2) {
                bet(g, s, Math.round(pot * 0.7F), 0);
            } else {
                g.fold();
            }
        } else if (g.canRaise(g.turn) && (edge > 0.42F - 0.2F * k.bold + 0.13F * g.raises + random.nextFloat() * 0.15F || edge > 0.8F)) {
            bet(g, s, Math.round((pot + call) * (0.5F + random.nextFloat() * 0.4F)), edge);
        } else {
            g.call();
        }
    }

    private static void bet(PokerGame g, PokerGame.Seat s, int by, float edge) {
        int to = g.current + Math.max(g.big(), by);
        // most of it is as good as all of it
        if (to - s.bet > s.chips * 0.55F) {
            if (edge < 0.3F) {
                g.call();
                return;
            }

            to = g.mostRaise(g.turn);
        }

        int round = g.big() >= 100 ? 50 : g.big() >= 40 ? 20 : 10;
        g.raise(to == g.mostRaise(g.turn) ? to : Math.round((float)to / round) * round);
    }

    // the part of the pot this hand should win
    public static float chance(PokerGame g, int seat, Random random) {
        int[] rest = new int[52];
        int n = 0;
        PokerGame.Seat me = g.seats[seat];
        for (int c = 0; c < 52; c++) {
            if (c != me.cards[0] && c != me.cards[1] && !g.board.contains(c)) {
                rest[n++] = c;
            }
        }

        int have = g.board.size();
        int[] mine = new int[7];
        int[] his = new int[7];
        for (int i = 0; i < have; i++) {
            mine[i] = his[i] = g.board.get(i);
        }

        mine[5] = me.cards[0];
        mine[6] = me.cards[1];
        float sum = 0;
        for (int t = 0; t < TRIES; t++) {
            int at = 0;
            for (int i = have; i < 5; i++) {
                mine[i] = his[i] = take(rest, n, at++, random);
            }

            int score = PokerHand.score(mine, 7);
            int same = 1;
            boolean lost = false;
            for (int i = 0; i < PokerGame.SEATS && !lost; i++) {
                PokerGame.Seat o = g.seats[i];
                if (i == seat || !o.playing()) {
                    continue;
                }

                his[5] = take(rest, n, at++, random);
                his[6] = take(rest, n, at++, random);
                // whoever bets a lot tends to have something
                if (o.in > g.big() * 2) {
                    int a = take(rest, n, at++, random);
                    int b = take(rest, n, at++, random);
                    if (strength(a, b) > strength(his[5], his[6])) {
                        his[5] = a;
                        his[6] = b;
                    }
                }

                int other = PokerHand.score(his, 7);
                lost = other > score;
                same += other == score ? 1 : 0;
            }

            sum += lost ? 0 : 1.0F / same;
        }

        return sum / TRIES;
    }

    private static int take(int[] rest, int n, int at, Random random) {
        int i = at + random.nextInt(n - at);
        int c = rest[i];
        rest[i] = rest[at];
        rest[at] = c;
        return c;
    }

    private static int strength(int a, int b) {
        int x = Math.max(a % 13, b % 13);
        int y = Math.min(a % 13, b % 13);
        return x == y ? 30 + x * 3 : x * 2 + y + (a / 13 == b / 13 ? 3 : 0) + (x - y < 3 ? 2 : 0);
    }
}
