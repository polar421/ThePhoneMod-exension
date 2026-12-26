package dev.phonelink.autoplay.ai;

import dev.thephonemod.games.SiegeGame;

public final class SiegeAI {
    // Tower build order that works on all six maps: TNT, TNT, Frost, Archer, TNT, TNT, Frost, TNT.
    private static final SiegeGame.TowerType[] BUILD_ORDER = {
            SiegeGame.TowerType.TNT,
            SiegeGame.TowerType.TNT,
            SiegeGame.TowerType.FROST,
            SiegeGame.TowerType.ARCHER,
            SiegeGame.TowerType.TNT,
            SiegeGame.TowerType.TNT,
            SiegeGame.TowerType.FROST,
            SiegeGame.TowerType.TNT
    };

    private SiegeAI() {
    }

    public static void step(SiegeGame g) {
        if (g.over()) {
            return;
        }
        if (!g.fast()) {
            g.toggleFast();
        }
        int count = g.towers().size();
        if (count < BUILD_ORDER.length) {
            SiegeGame.TowerType type = BUILD_ORDER[count];
            if (g.emeralds() >= type.cost) {
                int[] spot = findSpot(g, type);
                if (spot != null) {
                    g.build(type, spot[0], spot[1]);
                }
            }
        } else {
            SiegeGame.Tower cheapest = null;
            int bestCost = Integer.MAX_VALUE;
            for (SiegeGame.Tower t : g.towers()) {
                int cost = t.upgradeCost();
                if (cost > 0 && cost <= g.emeralds() && cost < bestCost) {
                    bestCost = cost;
                    cheapest = t;
                }
            }
            if (cheapest != null) {
                g.upgrade(cheapest);
            }
        }
        if (!g.waveRunning() && !g.towers().isEmpty()) {
            g.startWave();
        }
    }

    /** Picks the free cell that adds the most new path coverage for this tower type. */
    private static int[] findSpot(SiegeGame g, SiegeGame.TowerType type) {
        float range = type.range + 0.35F;
        int bestC = -1;
        int bestR = -1;
        double bestScore = -1.0;
        for (int c = 0; c < SiegeGame.COLS; c++) {
            for (int r = 0; r < SiegeGame.ROWS; r++) {
                if (!g.canBuild(c, r)) {
                    continue;
                }
                double score = 0.0;
                for (int pc = 0; pc < SiegeGame.COLS; pc++) {
                    for (int pr = 0; pr < SiegeGame.ROWS; pr++) {
                        if (!g.isPath(pc, pr)) {
                            continue;
                        }
                        double dx = (pc + 0.5) - (c + 0.5);
                        double dy = (pr + 0.5) - (r + 0.5);
                        if (dx * dx + dy * dy > range * range) {
                            continue;
                        }
                        int cover = 0;
                        for (SiegeGame.Tower t : g.towers()) {
                            float tr = t.type.range + 0.35F;
                            double tdx = (pc + 0.5) - (t.col + 0.5);
                            double tdy = (pr + 0.5) - (t.row + 0.5);
                            if (tdx * tdx + tdy * tdy <= tr * tr) {
                                cover++;
                            }
                        }
                        score += 1.0 / (1.0 + cover);
                    }
                }
                if (score > bestScore) {
                    bestScore = score;
                    bestC = c;
                    bestR = r;
                }
            }
        }
        return bestC >= 0 ? new int[]{bestC, bestR} : null;
    }
}
