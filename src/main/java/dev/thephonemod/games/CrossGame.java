package dev.thephonemod.games;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

// Hop across roads, rails and rivers. Rows go up from 0, columns from -SIDE to SIDE.
public final class CrossGame {
    public static final int SIDE = 4;
    public static final int WIDE = 9;
    public static final float HOP = 0.13F;
    public static final float TRAIN = 17.0F;
    private static final float TRAIN_SPEED = 30.0F;
    private static final float WARN = 1.1F;

    public enum Ground {
        GRASS,
        ROAD,
        RAIL,
        RIVER,
        PADS
    }

    public enum End {
        CAR,
        TRAIN,
        WATER,
        CARRIED,
        PHANTOM
    }

    public enum Event {
        HOP,
        BUMP,
        SPLASH,
        EMERALD,
        BELL,
        TRAIN,
        END
    }

    public static final class Row {
        public final int number;
        public final Ground ground;
        public int dir = 1;
        public float speed;
        public float round;
        // cars or logs: where each one started, how long it is and what it looks like
        public float[] at = {};
        public float[] length = {};
        public int[] look = {};
        // trees and rocks on grass, pads on still water
        public final boolean[] full = new boolean[WIDE * 2 + 1];
        public int emerald = 99;
        private float every;
        private float phase;

        Row(int number, Ground ground) {
            this.number = number;
            this.ground = ground;
        }

        public boolean full(int col) {
            return Math.abs(col) > WIDE || this.full[col + WIDE];
        }

        public float where(int i, float time) {
            float x = this.at[i] + this.dir * this.speed * time;
            return x - (float)Math.floor(x / this.round + 0.5F) * this.round;
        }

        // the front of the train, 99 while there is none
        public float train(float time) {
            float t = (time + this.phase) % this.every;
            float x = -26 + (t - WARN) * TRAIN_SPEED;
            return t < WARN || x > 26 + TRAIN ? 99 : x * this.dir;
        }

        public boolean bell(float time) {
            float t = (time + this.phase) % this.every;
            return t < WARN + (52 + TRAIN) / TRAIN_SPEED;
        }
    }

    private final Random random;
    private final List<Row> rows = new ArrayList<>();
    private final List<Event> events = new ArrayList<>();
    private int first = -12;
    private int path;
    private int band;
    private Ground kind = Ground.GRASS;
    private int lastDir = 1;
    private float time;
    private float x;
    private int row;
    private float fromX;
    private int fromRow;
    private float hop = 1;
    private int log = -1;
    private float logAt;
    private int score;
    private int emeralds;
    private int nextX;
    private int nextRow;
    private boolean queued;
    private boolean started;
    private End end;
    private float camera;
    private int faceX;
    private int faceRow = 1;
    private boolean rang;

    public CrossGame(long seed) {
        this.random = new Random(seed);
        while (this.first + this.rows.size() < 34) {
            this.grow();
        }
    }

    // rows

    private void grow() {
        int n = this.first + this.rows.size();
        if (n > 3 && this.band <= 0) {
            this.pick(n);
        }

        this.band--;
        Row r = new Row(n, n <= 3 ? Ground.GRASS : this.kind);
        float hard = Math.min(1, n / 260.0F);
        switch (r.ground) {
            case GRASS -> this.grass(r);
            case ROAD -> {
                r.dir = this.random.nextInt(3) == 0 ? this.lastDir : -this.lastDir;
                r.speed = (1.3F + this.random.nextFloat() * 1.9F) * (1 + hard * 0.75F);
                this.fill(r, 1.7F, 2.7F, 3.0F - hard * 0.7F, 6.4F - hard * 2.0F);
            }
            case RIVER -> {
                r.dir = -this.lastDir;
                r.speed = (0.75F + this.random.nextFloat() * 0.85F) * (1 + hard * 0.6F);
                this.fill(r, 2, 4, 1.5F + hard * 0.4F, 2.8F + hard * 0.5F);
            }
            case RAIL -> {
                r.dir = this.random.nextBoolean() ? 1 : -1;
                r.every = 5.5F + this.random.nextFloat() * 4.5F - hard * 1.5F;
                r.phase = this.random.nextFloat() * r.every;
            }
            case PADS -> {
                int to = this.wander();
                for (int c = -SIDE; c <= SIDE; c++) {
                    r.full[c + WIDE] = between(c, this.path, to) || this.random.nextInt(4) == 0;
                }

                this.path = to;
                this.wayOn(r, true);
            }
        }

        this.lastDir = r.dir;
        if (n > 4 && r.ground != Ground.RIVER && this.random.nextInt(5) == 0) {
            int c = this.random.nextInt(SIDE * 2 + 1) - SIDE;
            if (r.ground == Ground.PADS == r.full(c)) {
                r.emerald = c;
            }
        }

        this.rows.add(r);
    }

    private void pick(int n) {
        Ground was = this.kind;
        int most = n < 40 ? 2 : n < 120 ? 3 : 4;
        if (was != Ground.GRASS && this.random.nextInt(10) < 8) {
            this.kind = Ground.GRASS;
            this.band = 1 + this.random.nextInt(2);
            return;
        }

        int r = this.random.nextInt(20);
        this.kind = n < 7 || r < 10 ? Ground.ROAD : r < 15 ? Ground.RIVER : r < 17 ? Ground.PADS : Ground.RAIL;
        if (this.kind == was) {
            this.kind = was == Ground.ROAD ? Ground.RAIL : Ground.ROAD;
        }

        this.band = switch (this.kind) {
            case ROAD -> 1 + this.random.nextInt(most + 1);
            case RIVER -> 1 + this.random.nextInt(most);
            case RAIL -> 1 + (n > 60 && this.random.nextInt(3) == 0 ? 1 : 0);
            default -> 1;
        };
    }

    private int wander() {
        return Math.max(-SIDE, Math.min(SIDE, this.path + this.random.nextInt(3) - 1));
    }

    private static boolean between(int c, int a, int b) {
        return c >= Math.min(a, b) && c <= Math.max(a, b);
    }

    // one way through always stays open
    private void grass(Row r) {
        int to = this.wander();
        for (int c = -WIDE; c <= WIDE; c++) {
            boolean out = Math.abs(c) > SIDE;
            boolean on = out ? this.random.nextInt(10) < 7 : this.random.nextInt(100) < 22;
            if (r.number < 0 && r.number > -4 && !out) {
                on = this.random.nextInt(3) == 0;
            } else if (r.number <= -4) {
                on = this.random.nextInt(5) > 0;
            }

            if (r.number >= -2 && r.number <= 2 && Math.abs(c) < 3) {
                on = false;
            }

            r.full[c + WIDE] = on && !between(c, this.path, to);
        }

        this.path = to;
        this.wayOn(r, false);
    }

    // wherever you stand on the row before, there is a way on
    private void wayOn(Row r, boolean on) {
        Row was = this.row(r.number - 1);
        int from = 99;
        boolean open = false;
        for (int c = -SIDE; c <= SIDE + 1 && was != null && r.number > 0; c++) {
            boolean stand = c <= SIDE && (was.ground == Ground.GRASS ? !was.full(c) : was.ground != Ground.PADS || was.full(c));
            if (stand) {
                from = Math.min(from, c);
                open |= r.full(c) == on;
            } else if (from < 99) {
                if (!open) {
                    r.full[from + this.random.nextInt(c - from) + WIDE] = on;
                }

                from = 99;
                open = false;
            }
        }
    }

    private void fill(Row r, float shortest, float longest, float least, float most) {
        List<float[]> all = new ArrayList<>();
        float x = 0;
        while (x < 21 || all.size() < 2) {
            float len = shortest == 2 ? 2 + this.random.nextInt(3) : this.random.nextInt(4) == 0 ? longest : shortest;
            all.add(new float[]{x + len / 2, len});
            x += len + least + this.random.nextFloat() * (most - least);
        }

        r.round = x;
        r.at = new float[all.size()];
        r.length = new float[all.size()];
        r.look = new int[all.size()];
        for (int i = 0; i < r.at.length; i++) {
            r.at[i] = all.get(i)[0];
            r.length[i] = Math.min(longest, all.get(i)[1]);
            r.look[i] = this.random.nextInt(1000);
        }
    }

    public Row row(int n) {
        int i = n - this.first;
        return i < 0 || i >= this.rows.size() ? null : this.rows.get(i);
    }

    // moving

    public void move(int dx, int dr) {
        this.started = true;
        if (this.end != null) {
            return;
        }

        if (this.hop < 1) {
            this.queued = this.hop > 0.35F;
            this.nextX = dx;
            this.nextRow = dr;
            return;
        }

        this.faceX = dx;
        this.faceRow = dr;
        float to = this.x + dx;
        Row r = this.row(this.row + dr);
        if (r == null) {
            return;
        }

        if (r.ground != Ground.RIVER || this.row(this.row).ground != Ground.RIVER) {
            to = Math.round(to);
        }

        if (Math.abs(to) > SIDE + 0.5F || r.ground == Ground.GRASS && r.full(Math.round(to))) {
            this.events.add(Event.BUMP);
            return;
        }

        this.fromX = this.x;
        this.fromRow = this.row;
        this.x = to;
        this.row += dr;
        this.hop = 0;
        this.log = -1;
        this.events.add(Event.HOP);
    }

    public void update(float dt) {
        while (dt > 0) {
            float step = Math.min(dt, 0.008F);
            this.step(step);
            dt -= step;
        }
    }

    private void step(float dt) {
        this.time += dt;
        if (!this.started) {
            this.camera = 0;
            return;
        }

        if (this.end != null) {
            return;
        }

        float want = this.row - 0.6F;
        this.camera += dt * (0.32F + Math.min(0.4F, this.score / 500.0F));
        if (want > this.camera) {
            this.camera += (want - this.camera) * Math.min(1, dt * 4.5F);
        }

        Row r = this.row(this.row);
        if (this.hop < 1) {
            this.hop = Math.min(1, this.hop + dt / HOP);
            if (this.hop >= 1) {
                this.land(r);
            }
        } else if (this.log >= 0) {
            this.x = r.where(this.log, this.time) + this.logAt;
            if (Math.abs(this.x) > SIDE + 1.7F) {
                this.die(End.CARRIED);
            }
        }

        if (this.end == null) {
            this.danger();
        }

        this.bell();
        if (this.end == null && this.row < this.camera - 4.2F) {
            this.die(End.PHANTOM);
        }

        while (this.first + this.rows.size() < this.row + 34) {
            this.grow();
        }

        while (this.first < this.row - 26) {
            this.rows.remove(0);
            this.first++;
        }
    }

    private void land(Row r) {
        this.score = Math.max(this.score, this.row);
        if (r.ground == Ground.RIVER) {
            float best = 0.42F;
            for (int i = 0; i < r.at.length; i++) {
                float off = this.x - r.where(i, this.time);
                float over = Math.abs(off) - r.length[i] / 2 + 0.1F;
                if (over < best) {
                    best = over;
                    this.log = i;
                    float edge = r.length[i] / 2 - 0.5F;
                    this.logAt = Math.max(-edge, Math.min(edge, Math.round(off + edge) - edge));
                }
            }

            if (this.log < 0) {
                this.die(End.WATER);
                return;
            }
        } else if (r.ground == Ground.PADS && !r.full(Math.round(this.x))) {
            this.die(End.WATER);
            return;
        }

        if (r.emerald == Math.round(this.x)) {
            r.emerald = 99;
            this.emeralds++;
            this.events.add(Event.EMERALD);
        }

        if (this.queued) {
            this.queued = false;
            this.move(this.nextX, this.nextRow);
        }
    }

    private void danger() {
        Row r = this.row(this.hop < 0.5F ? this.fromRow : this.row);
        float px = this.exactX();
        if (r.ground == Ground.ROAD) {
            for (int i = 0; i < r.at.length; i++) {
                if (Math.abs(px - r.where(i, this.time)) < r.length[i] / 2 + 0.24F) {
                    this.die(End.CAR);
                    return;
                }
            }
        } else if (r.ground == Ground.RAIL) {
            float t = r.train(this.time);
            if (t < 90 && (t - px) * r.dir > -0.3F && (t - px) * r.dir < TRAIN) {
                this.die(End.TRAIN);
            }
        }
    }

    private void bell() {
        boolean on = false;
        for (int n = this.row - 1; n < this.row + 8; n++) {
            Row r = this.row(n);
            on |= r != null && r.ground == Ground.RAIL && r.bell(this.time);
        }

        if (on && !this.rang) {
            this.events.add(Event.BELL);
        }

        this.rang = on;
    }

    private void die(End why) {
        this.end = why;
        this.queued = false;
        if (why == End.WATER) {
            this.events.add(Event.SPLASH);
        }

        this.events.add(Event.END);
    }

    public List<Event> takeEvents() {
        List<Event> all = new ArrayList<>(this.events);
        this.events.clear();
        return all;
    }

    public void begin() {
        this.started = true;
    }

    public boolean started() {
        return this.started;
    }

    public boolean over() {
        return this.end != null;
    }

    public End end() {
        return this.end;
    }

    public int score() {
        return this.score;
    }

    public int emeralds() {
        return this.emeralds;
    }

    public float time() {
        return this.time;
    }

    public float camera() {
        return this.camera;
    }

    // 0 to 1 while in the air, 1 on the ground
    public float hop() {
        return this.hop;
    }

    public float exactX() {
        return this.hop >= 1 ? this.x : this.fromX + (this.x - this.fromX) * this.hop;
    }

    public float exactRow() {
        return this.hop >= 1 ? this.row : this.fromRow + (this.row - this.fromRow) * this.hop;
    }

    public int row() {
        return this.row;
    }

    public int fromRow() {
        return this.fromRow;
    }

    public int faceX() {
        return this.faceX;
    }

    public int faceRow() {
        return this.faceRow;
    }

    // how close the phantom is, 1 when it strikes
    public float phantom() {
        return Math.max(0, Math.min(1, (this.camera - this.row - 1.2F) / 3.0F));
    }
}
