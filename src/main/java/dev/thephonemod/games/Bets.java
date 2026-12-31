package dev.thephonemod.games;

import dev.thephonemod.Config;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.compat.PlaySounds;
import dev.thephonemod.net.RelayClient;
import java.time.LocalDate;
import java.util.List;

// Phone coins only. One bet at a time, paid when it starts and settled by the game itself.
public final class Bets {
    public static final int[] STAKES = {10, 25, 50, 100, 250, 500};
    public static final int DAY_LIMIT = 2500;

    private static Bet bet;
    private static String last = "";
    private static boolean lastWon;
    private static long lastAt;

    private Bets() {
    }

    public enum End {
        WON,
        LOST,
        DRAW
    }

    public enum Rule {
        WIN,
        REACH,
        OVER,
        UNDER
    }

    public record Offer(String text, double times, Rule rule, long goal) {
        public Offer(String text, double times) {
            this(text, times, Rule.WIN, 0);
        }

        public String odds() {
            return this.times <= 0 ? "" : "x" + (this.times == (int)this.times ? String.valueOf((int)this.times) : String.valueOf(this.times));
        }
    }

    // end stays null while the game is being played, game is null on the menus
    public record Round(String name, Object game, boolean started, End end, long score, boolean online, List<Offer> offers) {
        public static Round menu(String name, Offer... offers) {
            return new Round(name, null, false, null, 0, false, List.of(offers));
        }

        public static Round of(String name, Object game, boolean started, End end, long score, Offer... offers) {
            return new Round(name, game, started, end, score, false, List.of(offers));
        }

        public Round withFriend() {
            return new Round(this.name, this.game, this.started, this.end, this.score, true, this.offers);
        }

        public boolean open() {
            return !this.offers.isEmpty() && (this.game == null || !this.started || this.end != null);
        }
    }

    public static final class Bet {
        public final String name;
        public final int stake;
        public final int pick;
        public Offer offer;
        Object game;
        boolean online;

        Bet(String name, int stake, int pick) {
            this.name = name;
            this.stake = stake;
            this.pick = pick;
        }

        public boolean riding() {
            return this.game != null;
        }
    }

    public static Offer[] reach(String unit, int best, int easy, int medium, int hard) {
        long a = round(Math.max(easy, best * 0.4));
        long b = round(Math.max(medium, best * 0.7));
        long c = Math.max(hard, best);
        return new Offer[]{
            new Offer(String.format("%,d ", a) + unit, 1.5, Rule.REACH, a),
            new Offer(String.format("%,d ", b) + unit, 2.5, Rule.REACH, b),
            new Offer(String.format("%,d ", c) + unit, 5, Rule.REACH, c)
        };
    }

    private static long round(double v) {
        long step = v >= 10000 ? 500 : v >= 1000 ? 50 : v >= 100 ? 10 : 1;
        return Math.round(v / step) * step;
    }

    public static Bet current() {
        return bet;
    }

    public static boolean on(Object game) {
        return bet != null && bet.game != null && bet.game.equals(game);
    }

    public static int pays(int stake, double times) {
        int profit = (int)Math.round(stake * (times - 1));
        return stake + Math.min(profit, left());
    }

    public static int left() {
        return Math.max(0, DAY_LIMIT - (Config.num("bets.day", 0) == today() ? Config.num("bets.today", 0) : 0));
    }

    private static int today() {
        return (int)LocalDate.now().toEpochDay();
    }

    public static boolean place(String name, int stake, int pick) {
        if (bet != null && bet.riding() || stake <= 0 || stake > Config.coins) {
            return false;
        }

        bet = new Bet(name, stake, pick);
        return true;
    }

    public static void cancel() {
        if (bet != null && !bet.riding()) {
            bet = null;
        }
    }

    public static void tick(Round r) {
        if (bet == null || r == null || !bet.name.equals(r.name)) {
            return;
        }

        if (!bet.riding()) {
            if (r.game != null && r.started && r.end == null && !r.offers.isEmpty()) {
                begin(r);
            }

            return;
        }

        if (!bet.game.equals(r.game)) {
            settle(bet.online && ThePhoneMod.relay.status != RelayClient.Status.ONLINE ? End.DRAW : End.LOST);
        } else if (bet.offer.rule == Rule.REACH && r.score >= bet.offer.goal) {
            settle(End.WON);
        } else if (r.end != null) {
            settle(switch (bet.offer.rule) {
                case WIN -> r.end;
                case REACH -> End.LOST;
                case OVER -> r.end == End.WON && r.score >= bet.offer.goal ? End.WON : End.LOST;
                case UNDER -> r.end == End.WON && r.score <= bet.offer.goal ? End.WON : End.LOST;
            });
        }
    }

    private static void begin(Round r) {
        if (Config.coins < bet.stake) {
            bet = null;
            ThePhoneMod.ui().toast("Not enough coins for that bet");
            return;
        }

        bet.game = r.game;
        bet.online = r.online;
        bet.offer = r.offers.get(Math.min(bet.pick, r.offers.size() - 1));
        Rewards.spend(bet.stake);
    }

    private static void settle(End end) {
        Bet b = bet;
        bet = null;
        int back = end == End.WON ? pays(b.stake, b.offer.times) : end == End.DRAW ? b.stake : 0;
        int profit = back - b.stake;
        payOut(b.stake, back);
        last = profit > 0 ? "+" + profit : String.valueOf(profit);
        lastWon = end == End.WON;
        lastAt = System.currentTimeMillis();
        switch (end) {
            case WON -> {
                PlaySounds.play("win");
                ThePhoneMod.ui().toast("Bet won! +" + profit);
            }
            case LOST -> ThePhoneMod.ui().toast("Bet lost, -" + b.stake);
            case DRAW -> ThePhoneMod.ui().toast("No winner, coins back");
        }
    }

    public static void payOut(int staked, int back) {
        int profit = back - staked;
        Config.coins += back;
        if (profit > 0) {
            Config.hold("bets.today", DAY_LIMIT - left() + profit);
            Config.hold("bets.day", today());
            Config.hold("bets.won", Config.num("bets.won", 0) + profit);
        } else if (profit < 0) {
            Config.hold("bets.lost", Config.num("bets.lost", 0) - profit);
        }

        Config.save();
    }

    public static String result() {
        return System.currentTimeMillis() - lastAt < 5000L ? last : null;
    }

    public static boolean lastWon() {
        return lastWon;
    }
}
