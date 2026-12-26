package dev.phonelink.autoplay.ai;

import dev.thephonemod.games.Digger;

public final class DiggerAI {
    private static long lastTap;
    private static long lastBuy;

    private DiggerAI() {
    }

    public static void step(long now) {
        Digger.open();
        if (now - lastTap >= 90L) {
            lastTap = now;
            Digger.tap();
        }
        if (Digger.luckyUntil != 0L) {
            Digger.catchLucky();
        }
        if (now - lastBuy >= 400L) {
            lastBuy = now;
            if (Digger.relicsToGain() > 0L) {
                Digger.descend();
                return;
            }
            if (Digger.buyHeart()) {
                return;
            }
            if (Digger.buyPick()) {
                return;
            }
            // Buy the most expensive miner we can afford.
            for (int i = Digger.MINERS.length - 1; i >= 0; i--) {
                if (Digger.cost(i) <= Digger.gems) {
                    Digger.buy(i);
                    break;
                }
            }
        }
    }
}
