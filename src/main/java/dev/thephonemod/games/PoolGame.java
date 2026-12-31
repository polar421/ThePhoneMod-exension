package dev.thephonemod.games;

import java.util.Random;

// 8-ball: put away all solids or all stripes and then the 8
public final class PoolGame {
    public enum Phase {
        AIM,
        ROLL,
        OVER
    }

    public final PoolTable table = new PoolTable();
    public final Random random;
    public Phase phase = Phase.AIM;
    public int turn;
    // 1 solids, 2 stripes, 0 while nobody has a kind yet
    public final int[] kind = new int[2];
    public int winner = -1;
    public boolean handy = true;
    public boolean breaking = true;
    public boolean foul;
    public String said = "";
    public int shots;
    private boolean onEight;

    public PoolGame(long seed) {
        this.random = new Random(seed);
        this.table.rack(this.random);
    }

    public static int kindOf(int ball) {
        return ball == 0 || ball == 8 ? 0 : ball < 8 ? 1 : 2;
    }

    public int left(int kind) {
        int n = 0;
        for (int i = 1; i < 16; i++) {
            if (!this.table.in[i] && kindOf(i) == kind) {
                n++;
            }
        }

        return n;
    }

    public boolean onEight(int player) {
        return this.kind[player] != 0 && this.left(this.kind[player]) == 0;
    }

    // may this ball be hit first right now
    public boolean legal(int ball) {
        if (ball <= 0 || this.table.in[ball]) {
            return false;
        }

        return this.breaking || (this.onEight(this.turn) ? ball == 8 : ball != 8 && (this.kind[this.turn] == 0 || kindOf(ball) == this.kind[this.turn]));
    }

    // on the break the cue ball stays behind the line
    public boolean place(float x, float y) {
        x = Math.max(PoolTable.R, Math.min(PoolTable.W - PoolTable.R, x));
        y = Math.max(this.breaking ? PoolTable.HEAD : PoolTable.R, Math.min(PoolTable.H - PoolTable.R, y));
        if (!this.handy || this.phase != Phase.AIM || !this.table.free(0, x, y)) {
            return false;
        }

        this.table.x[0] = x;
        this.table.y[0] = y;
        return true;
    }

    public void shoot(float angle, float power, float side, float top) {
        if (this.phase != Phase.AIM || power <= 0) {
            return;
        }

        this.onEight = this.onEight(this.turn);
        this.foul = false;
        this.handy = false;
        this.said = "";
        this.shots++;
        this.table.shoot(angle, Math.min(1, power), side, top);
        this.phase = Phase.ROLL;
    }

    public void update(float seconds) {
        if (this.phase != Phase.ROLL) {
            return;
        }

        this.table.run(seconds);
        if (!this.table.moving()) {
            this.judge();
        }
    }

    // what is wrong with the shot that just ended, or null
    static String wrong(PoolTable t, boolean breaking, int mine, boolean onEight) {
        if (t.fell.contains(0)) {
            return "Cue ball in the pocket";
        }

        if (t.firstHit == 0) {
            return "No ball was hit";
        }

        if (breaking) {
            return null;
        }

        if (onEight ? t.firstHit != 8 : t.firstHit == 8) {
            return onEight ? "The 8 had to be hit first" : "The 8 was hit first";
        }

        if (!onEight && mine != 0 && kindOf(t.firstHit) != mine) {
            return "Wrong ball hit first";
        }

        return t.fell.isEmpty() && !t.railAfter ? "No ball reached a cushion" : null;
    }

    private void judge() {
        PoolTable t = this.table;
        int me = this.turn;
        String wrong = wrong(t, this.breaking, this.kind[me], this.onEight);
        this.foul = wrong != null;
        if (t.fell.contains(8)) {
            if (this.breaking) {
                t.spot(8);
            } else {
                this.winner = this.onEight && !this.foul ? me : 1 - me;
                this.said = this.winner == me ? "The 8 is in" : this.onEight ? "Foul on the 8" : "The 8 went in too early";
                this.phase = Phase.OVER;
                return;
            }
        }

        boolean again = false;
        for (int b : t.fell) {
            int k = kindOf(b);
            if (k == 0) {
                continue;
            }

            if (this.kind[me] == 0 && !this.breaking && !this.foul) {
                this.kind[me] = k;
                this.kind[1 - me] = 3 - k;
            }

            again |= this.kind[me] == 0 || this.kind[me] == k;
        }

        if (t.fell.contains(0)) {
            t.spot(0);
        }

        this.breaking = false;
        if (this.foul) {
            this.said = wrong;
        }

        if (this.foul || !again) {
            this.turn = 1 - me;
            this.handy = this.foul;
        }

        this.phase = Phase.AIM;
    }
}
