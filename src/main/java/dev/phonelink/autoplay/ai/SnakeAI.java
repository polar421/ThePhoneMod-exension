package dev.phonelink.autoplay.ai;

import dev.thephonemod.games.SnakeGame;

import java.util.ArrayDeque;

public final class SnakeAI {
    private static final int W = SnakeGame.W;
    private static final int H = SnakeGame.H;
    private static final int[] DX = {0, 1, 0, -1};
    private static final int[] DY = {-1, 0, 1, 0};

    private SnakeAI() {
    }

    public static int decide(SnakeGame game) {
        if (game.over()) {
            return -1;
        }
        int head = game.head();
        int dir = game.direction();
        boolean[] body = new boolean[W * H];
        int len = 0;
        int tail = head;
        for (int c : game.body()) {
            body[c] = true;
            tail = c;
            len++;
        }
        boolean tailMoves = len > 1;

        int apple = game.apple();
        int gold = game.gold();
        int target = apple;
        if (apple < 0) {
            target = gold;
        } else if (gold >= 0) {
            int da = pathLen(head, apple, body, tail, tailMoves);
            int dg = pathLen(head, gold, body, tail, tailMoves);
            if (dg >= 0 && (da < 0 || dg <= da + 2)) {
                target = gold;
            }
        }
        if (target >= 0) {
            int d = stepToward(head, target, body, tail, tailMoves, dir);
            if (d >= 0) {
                return d;
            }
        }
        return safeDir(head, body, tail, tailMoves, dir);
    }

    /** BFS from the target backwards to every free cell (the head cell itself is allowed). */
    private static int[] distToTarget(int target, int head, boolean[] body, int tail, boolean tailMoves) {
        int[] dist = new int[W * H];
        java.util.Arrays.fill(dist, -1);
        ArrayDeque<Integer> q = new ArrayDeque<>();
        dist[target] = 0;
        q.add(target);
        while (!q.isEmpty()) {
            int c = q.poll();
            int x = c % W;
            int y = c / W;
            int d = dist[c];
            for (int k = 0; k < 4; k++) {
                int nx = x + DX[k];
                int ny = y + DY[k];
                if (nx < 0 || ny < 0 || nx >= W || ny >= H) {
                    continue;
                }
                int n = ny * W + nx;
                if (dist[n] >= 0) {
                    continue;
                }
                if (body[n] && n != head && !(tailMoves && n == tail)) {
                    continue;
                }
                dist[n] = d + 1;
                q.add(n);
            }
        }
        return dist;
    }

    private static int pathLen(int head, int target, boolean[] body, int tail, boolean tailMoves) {
        if (target < 0) {
            return -1;
        }
        int[] dist = distToTarget(target, head, body, tail, tailMoves);
        return dist[head];
    }

    private static int stepToward(int head, int target, boolean[] body, int tail, boolean tailMoves, int dir) {
        int[] dist = distToTarget(target, head, body, tail, tailMoves);
        if (dist[head] < 0) {
            return -1;
        }
        int best = -1;
        int bestDist = Integer.MAX_VALUE;
        int x = head % W;
        int y = head / W;
        for (int k = 0; k < 4; k++) {
            if (k == (dir + 2) % 4) {
                continue;
            }
            int nx = x + DX[k];
            int ny = y + DY[k];
            if (nx < 0 || ny < 0 || nx >= W || ny >= H) {
                continue;
            }
            int n = ny * W + nx;
            if (body[n] && !(tailMoves && n == tail)) {
                continue;
            }
            if (dist[n] >= 0 && dist[n] < bestDist) {
                bestDist = dist[n];
                best = k;
            }
        }
        return best;
    }

    private static int safeDir(int head, boolean[] body, int tail, boolean tailMoves, int dir) {
        int best = -1;
        int bestSpace = -1;
        int x = head % W;
        int y = head / W;
        for (int k = 0; k < 4; k++) {
            if (k == (dir + 2) % 4) {
                continue;
            }
            int nx = x + DX[k];
            int ny = y + DY[k];
            if (nx < 0 || ny < 0 || nx >= W || ny >= H) {
                continue;
            }
            int n = ny * W + nx;
            if (body[n] && !(tailMoves && n == tail)) {
                continue;
            }
            boolean[] nb = body.clone();
            if (tailMoves) {
                nb[tail] = false;
            }
            nb[n] = true;
            int space = flood(n, nb);
            if (space > bestSpace) {
                bestSpace = space;
                best = k;
            }
        }
        return best;
    }

    private static int flood(int start, boolean[] blocked) {
        boolean[] seen = new boolean[W * H];
        ArrayDeque<Integer> q = new ArrayDeque<>();
        seen[start] = true;
        q.add(start);
        int count = 0;
        while (!q.isEmpty()) {
            int c = q.poll();
            count++;
            int x = c % W;
            int y = c / W;
            for (int k = 0; k < 4; k++) {
                int nx = x + DX[k];
                int ny = y + DY[k];
                if (nx < 0 || ny < 0 || nx >= W || ny >= H) {
                    continue;
                }
                int n = ny * W + nx;
                if (!seen[n] && !blocked[n]) {
                    seen[n] = true;
                    q.add(n);
                }
            }
        }
        return count;
    }
}
