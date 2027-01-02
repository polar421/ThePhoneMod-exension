package dev.phonelink.autoplay.ai;

import dev.thephonemod.games.BeatHop;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class BeatHopAI {
    /** How far ahead the planner looks, in game ticks (1.6 s). */
    private static final int HORIZON_TICKS = 384;
    private static final int WIDTH = 96;
    /** Re-plan after this many rendered frames. */
    private static final int REPLAN_FRAMES = 1;

    private static BeatHop lastGame;
    private static boolean[] plan;
    private static int planStartTick;
    private static int lastCallTicks = -1;
    private static double ticksAverage = 4.0;
    private static int ticksPerFrame = 4;
    private static int planTpf = 4;

    private BeatHopAI() {
    }

    public static boolean shouldHold(BeatHop g) {
        if (g.dead || g.won) {
            lastGame = null;
            plan = null;
            lastCallTicks = -1;
            return false;
        }
        if (g != lastGame) {
            lastGame = g;
            plan = null;
            planStartTick = g.ticks;
            lastCallTicks = g.ticks;
            ticksAverage = 4.0;
            ticksPerFrame = 4;
        }
        // Estimate how many physics ticks this game runs per rendered frame.
        if (lastCallTicks >= 0) {
            int obs = g.ticks - lastCallTicks;
            if (obs >= 1 && obs <= 12) {
                ticksAverage += (obs - ticksAverage) * 0.35;
                ticksPerFrame = Math.max(1, Math.min(8, (int) Math.round(ticksAverage)));
            }
        }
        lastCallTicks = g.ticks;

        int tpf = Math.max(1, Math.min(8, ticksPerFrame));
        int elapsed = g.ticks - planStartTick;
        int idx = plan == null ? Integer.MAX_VALUE : Math.max(0, (elapsed + tpf / 2) / tpf);
        if (plan == null || planTpf != tpf || elapsed < 0 || idx >= REPLAN_FRAMES || idx >= plan.length) {
            boolean[] found = search(g, tpf);
            if (found == null) {
                plan = null;
                return fallback(g);
            }
            plan = found;
            planTpf = tpf;
            planStartTick = g.ticks;
            return plan[0];
        }
        return plan[Math.min(idx, plan.length - 1)];
    }

    private static boolean[] search(BeatHop start, int tpf) {
        int horizonFrames = Math.max(8, (HORIZON_TICKS + tpf - 1) / tpf);
        List<Node> beam = new ArrayList<>();
        beam.add(new Node(start.copy(), null, false));
        Set<String> seen = new HashSet<>();
        for (int f = 0; f < horizonFrames; f++) {
            List<Node> next = new ArrayList<>();
            seen.clear();
            for (Node n : beam) {
                for (int a = 0; a < 2; a++) {
                    boolean hold = a == 1;
                    BeatHop c = n.st.copy();
                    boolean dead = false;
                    for (int k = 0; k < tpf; k++) {
                        c.step(hold);
                        if (c.dead) {
                            dead = true;
                            break;
                        }
                        if (c.won) {
                            return path(n, hold);
                        }
                    }
                    if (dead) {
                        continue;
                    }
                    String key = stateKey(c);
                    if (!seen.add(key)) {
                        continue;
                    }
                    next.add(new Node(c, n, hold));
                }
            }
            if (next.isEmpty()) {
                // Every line dies inside the horizon: follow the one that lasted longest.
                return planFrom(beam.get(0), REPLAN_FRAMES);
            }
            next.sort((x, y) -> {
                int s = Float.compare(score(y.st), score(x.st));
                if (s != 0) {
                    return s;
                }
                // Prefer being on the ground when otherwise tied (keeps jumps available).
                return Boolean.compare(y.st.onGround, x.st.onGround);
            });
            beam = new ArrayList<>(next.subList(0, Math.min(WIDTH, next.size())));
        }
        // No state reached the end: use the best surviving one.
        return planFrom(beam.get(0), REPLAN_FRAMES);
    }

    /** Frame actions when a state reaches the goal: the winning frame plus its ancestors. */
    private static boolean[] path(Node parent, boolean lastAction) {
        List<Boolean> acts = new ArrayList<>();
        acts.add(lastAction);
        for (Node n = parent; n != null && n.parent != null; n = n.parent) {
            acts.add(n.action);
        }
        return toArray(acts, -1);
    }

    /** Rebuilds frame actions from the node chain (the root node holds no real action). */
    private static boolean[] planFrom(Node last, int fixedLength) {
        List<Boolean> acts = new ArrayList<>();
        for (Node n = last; n != null && n.parent != null; n = n.parent) {
            acts.add(n.action);
        }
        if (acts.isEmpty()) {
            acts.add(Boolean.FALSE);
        }
        return toArray(acts, fixedLength);
    }

    private static boolean[] toArray(List<Boolean> acts, int fixedLength) {
        int len = fixedLength > 0 ? fixedLength : acts.size();
        boolean[] out = new boolean[len];
        int first = acts.size() - 1;
        for (int i = 0; i < len; i++) {
            int ai = first - i;
            out[i] = ai >= 0 ? acts.get(ai) : acts.get(acts.size() - 1);
        }
        return out;
    }

    private static float score(BeatHop g) {
        // Progress first, then strongly prefer being on the ground (more options).
        return g.x + (g.onGround ? 0.8F : 0.0F) - Math.min(2.5F, Math.max(0.0F, g.y)) * 0.01F;
    }

    /** Local copy of the host state key removed in 1.2.3, built from public BeatHop fields. */
    private static String stateKey(BeatHop c) {
        return c.ticks + "|" + Math.round(c.x * 1000.0F) + "|" + Math.round(c.y * 1000.0F)
                + "|" + Math.round(c.vy * 100.0F) + "|" + c.gravity + "|" + c.onGround
                + "|" + Math.round(c.speedMul * 1000.0F);
    }

    private static boolean fallback(BeatHop g) {
        double[] holdScore = simulate(g, true);
        double[] idleScore = simulate(g, false);
        if (holdScore[0] > idleScore[0] + 1e-6) {
            return true;
        }
        if (idleScore[0] > holdScore[0] + 1e-6) {
            return false;
        }
        return holdScore[1] > idleScore[1];
    }

    private static double[] simulate(BeatHop g, boolean hold) {
        BeatHop c = g.copy();
        int survived = 0;
        for (int i = 0; i < 160; i++) {
            c.step(hold);
            if (c.dead) {
                return new double[]{i, c.x, -1000.0};
            }
            survived = i + 1;
            if (c.won) {
                return new double[]{HORIZON_TICKS + 5, c.x + 100.0, 0.0};
            }
        }
        return new double[]{survived, c.x, c.y * 0.01 + (c.onGround ? 0.0 : 0.05)};
    }

    private static final class Node {
        final BeatHop st;
        final Node parent;
        final boolean action;

        Node(BeatHop st, Node parent, boolean action) {
            this.st = st;
            this.parent = parent;
            this.action = action;
        }
    }
}
