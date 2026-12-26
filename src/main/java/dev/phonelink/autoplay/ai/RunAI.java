package dev.phonelink.autoplay.ai;

import dev.thephonemod.games.RunGame;

public final class RunAI {
    public static final int NONE = -1;
    public static final int LEFT = 0;
    public static final int RIGHT = 1;
    public static final int JUMP = 2;
    public static final int SLIDE = 3;
    public static final int START = 4;

    private RunAI() {
    }

    public static int decide(RunGame g) {
        if (g.over()) {
            return NONE;
        }
        if (!g.started()) {
            return START;
        }
        float speed = g.speed();
        int lane = g.lane();
        float laneX = g.laneX();

        int targetLane = chooseLane(g);
        int act = avoidInLane(g, lane, laneX, speed);
        if (act != NONE) {
            return act;
        }
        if (laneX == lane) {
            act = avoidInLane(g, targetLane, targetLane, speed);
        }
        if (targetLane > lane) {
            return RIGHT;
        }
        if (targetLane < lane) {
            return LEFT;
        }
        return NONE;
    }

    private static int avoidInLane(RunGame g, int lane, float laneX, float speed) {
        for (RunGame.Thing t : g.things()) {
            if (t.gone || t.lane != lane) {
                continue;
            }
            float z = t.z;
            if (z < -0.7F) {
                continue;
            }
            if (t.kind == RunGame.Kind.FENCE) {
                if (z <= speed * 0.46F + 0.8F && g.height() < 0.5F) {
                    return JUMP;
                }
            } else if (t.kind == RunGame.Kind.BEAM) {
                if (z <= speed * 0.5F + 0.8F && !g.sliding()) {
                    return SLIDE;
                }
            }
        }
        return NONE;
    }

    private static int chooseLane(RunGame g) {
        int bestLane = g.lane();
        float bestScore = -Float.MAX_VALUE;
        for (int l = -1; l <= 1; l++) {
            float nearestObstacle = 1000.0F;
            int emeralds = 0;
            for (RunGame.Thing t : g.things()) {
                if (t.gone || t.lane != l || t.z < -0.7F) {
                    continue;
                }
                if (t.kind == RunGame.Kind.FENCE || t.kind == RunGame.Kind.BEAM || t.kind == RunGame.Kind.CART) {
                    nearestObstacle = Math.min(nearestObstacle, t.z);
                } else if (t.z < 40.0F) {
                    emeralds++;
                }
            }
            float score = Math.min(nearestObstacle, 60.0F);
            if (emeralds > 0 && nearestObstacle > 12.0F) {
                score += 1.5F * emeralds;
            }
            if (l == g.lane()) {
                score += 0.4F;
            }
            if (score > bestScore) {
                bestScore = score;
                bestLane = l;
            }
        }
        return bestLane;
    }
}
