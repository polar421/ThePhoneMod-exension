package dev.thephonemod.games;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class RunGame {
    public static final float JUMP_MS = 640.0F;
    public static final float SLIDE_MS = 620.0F;
    public static final float AHEAD = 78.0F;
    public static final float ZONE = 420.0F;
    public static final float GLIDE_HEIGHT = 3.1F;
    private static final float START_SPEED = 11.5F;
    private static final float MAX_SPEED = 29.0F;
    private static final float REACH = 0.62F;
    private final Random random;
    private final List<Thing> things = new ArrayList<>();
    private final List<Event> events = new ArrayList<>();
    private int lane;
    private int fromLane;
    private int emeralds;
    private int chain;
    private float laneX;
    private float distance;
    private float points;
    private float nextSpawn = 24.0F;
    private int open;
    private int rows;
    private float air;
    private boolean flip;
    private long jumpT = -1L;
    private long slideT = -1L;
    private boolean slideNext;
    private long elapsed;
    private long safe;
    private long stumble;
    private final float[] power = new float[Power.values().length];
    private boolean shield;
    private boolean started;
    private boolean over;
    private Kind hit;

    public RunGame(long seed) {
        this.random = new Random(seed);
    }

    public float speed() {
        return Math.min(MAX_SPEED, START_SPEED + this.distance / 85.0F) * (this.stumble > 2600L ? 0.72F : 1.0F);
    }

    public void begin() {
        this.started = true;
    }

    public void move(int dir) {
        if (!this.over) {
            this.started = true;
            int to = Math.max(-1, Math.min(1, this.lane + dir));
            if (to != this.lane) {
                this.fromLane = this.lane;
                this.lane = to;
                this.say(Event.Type.MOVE, dir, 0);
            }
        }
    }

    public void jump() {
        if (!this.over) {
            this.started = true;
            if (this.jumpT < 0L && !this.gliding()) {
                this.jumpT = 0L;
                this.slideT = -1L;
                this.flip = this.random.nextInt(3) == 0;
                this.say(Event.Type.JUMP, 0, 0);
            }
        }
    }

    public void slide() {
        if (!this.over) {
            this.started = true;
            if (this.gliding()) {
                return;
            }

            if (this.jumpT >= 0L) {
                this.jumpT = Math.max(this.jumpT, (long)(JUMP_MS * 0.8F));
                this.slideNext = true;
            } else {
                this.slideT = 0L;
            }

            this.say(Event.Type.SLIDE, 0, 0);
        }
    }

    public void update(long dtMs) {
        if (!this.over && this.started) {
            long left = dtMs;

            while (left > 0L && !this.over) {
                long step = Math.min(8L, left);
                left -= step;
                this.step(step);
            }
        }
    }

    private void step(long ms) {
        float dt = ms / 1000.0F;
        this.elapsed += ms;
        this.safe = Math.max(0L, this.safe - ms);
        this.stumble = Math.max(0L, this.stumble - ms);
        float sp = this.speed();
        this.distance += sp * dt;
        this.points += sp * dt * this.multiplier();
        float side = Math.min(Math.abs(this.lane - this.laneX), dt * (8.0F + sp * 0.12F));
        this.laneX += Math.signum(this.lane - this.laneX) * side;
        if (this.jumpT >= 0L && (this.jumpT += ms) >= JUMP_MS) {
            this.jumpT = -1L;
            this.say(Event.Type.LAND, 0, 0);
            if (this.slideNext) {
                this.slideT = 0L;
            }

            this.slideNext = false;
        }

        if (this.slideT >= 0L && (this.slideT += ms) >= SLIDE_MS) {
            this.slideT = -1L;
        }

        for (int i = 0; i < this.power.length; i++) {
            float was = this.power[i];
            this.power[i] = Math.max(0.0F, was - dt);
            if (i == Power.GLIDE.ordinal() && was > 0.0F && this.power[i] == 0.0F) {
                this.safe = 1100L;
            }
        }

        this.air += ((this.gliding() ? GLIDE_HEIGHT : 0.0F) - this.air) * Math.min(1.0F, dt * 4.5F);
        if (!this.gliding() && this.air < 0.03F) {
            this.air = 0.0F;
        }

        for (Thing t : List.copyOf(this.things)) {
            t.z -= sp * dt;
            if (t.kind == Kind.CART && t.z < 55.0F) {
                t.z -= 5.5F * dt;
            }

            if (!t.gone && t.kind.pickup) {
                this.tryTake(t, dt, sp);
            } else if (!t.gone && Math.abs(t.z) < (t.kind == Kind.PIT ? 1.1F : REACH)) {
                this.meet(t);
                if (this.over) {
                    return;
                }
            }
        }

        this.things.removeIf(t -> t.z < -5.0F);
        this.nextSpawn -= sp * dt;
        if (this.nextSpawn <= 0.0F) {
            this.spawnRow();
        }
    }

    private void tryTake(Thing t, float dt, float sp) {
        boolean pull = t.kind == Kind.EMERALD && this.left(Power.MAGNET) > 0.0F && t.z < 11.0F && t.z > -1.0F;
        if (pull) {
            float k = Math.min(1.0F, dt * 9.0F);
            t.x += (this.laneX - t.x) * k;
            t.y += (this.height() + 0.7F - t.y) * k;
            t.z -= sp * dt * 0.5F;
        }

        if (t.z < 0.75F && t.z > -0.75F && Math.abs(t.x - this.laneX) < 0.5F && Math.abs(t.y - this.height() - 0.75F) < 1.05F) {
            t.gone = true;
            switch (t.kind) {
                case EMERALD:
                    this.emeralds++;
                    this.chain++;
                    this.points += 10.0F * this.multiplier();
                    break;
                case MAGNET:
                    this.power[Power.MAGNET.ordinal()] = 9.0F;
                    break;
                case DOUBLE:
                    this.power[Power.DOUBLE.ordinal()] = 10.0F;
                    break;
                case SHIELD:
                    this.shield = true;
                    break;
                case GLIDE:
                    this.power[Power.GLIDE.ordinal()] = 6.0F;
                    this.jumpT = this.slideT = -1L;
                    this.skyTrail();
                    break;
                default:
                    break;
            }

            this.events.add(new Event(Event.Type.TAKE, t.kind, t.x, t.y, t.z));
        }
    }

    private void meet(Thing t) {
        float apart = Math.abs(t.lane - this.laneX);
        if (apart > 0.56F || this.air > 0.8F) {
            return;
        }

        boolean clear = switch (t.kind) {
            case FENCE -> this.height() > 0.5F;
            case BEAM -> this.sliding();
            case PIT -> this.height() > 0.12F;
            default -> false;
        };
        if (clear) {
            if (!t.passed && t.z < 0.0F) {
                t.passed = true;
                this.points += 5.0F * this.multiplier();
            }

            return;
        }

        if (this.safe > 0L) {
            return;
        }

        if (this.shield) {
            this.shield = false;
            this.safe = 1200L;
            t.gone = t.kind != Kind.PIT;
            this.events.add(new Event(Event.Type.BREAK, t.kind, t.lane, 0.6F, t.z));
        } else if (t.kind != Kind.PIT && apart > 0.3F && t.lane == this.lane && this.lane != this.fromLane && this.stumble == 0L) {
            this.lane = this.fromLane;
            this.stumble = 3400L;
            this.safe = 350L;
            this.chain = 0;
            this.events.add(new Event(Event.Type.STUMBLE, t.kind, t.lane, 0.8F, t.z));
        } else {
            this.over = true;
            this.hit = t.kind;
            this.events.add(new Event(Event.Type.CRASH, t.kind, t.lane, 0.8F, t.z));
        }
    }

    private void say(Event.Type type, float x, float y) {
        this.events.add(new Event(type, null, x, y, 0.0F));
    }

    private void add(Kind k, int lane, float y, float z) {
        this.things.add(new Thing(k, lane, y, z));
    }

    private void spawnRow() {
        float z = (float)Math.ceil(this.distance + AHEAD) + 0.5F - this.distance;
        int step = this.random.nextInt(3) - 1;
        this.open = Math.max(-1, Math.min(1, this.open + step));
        this.rows++;
        float hard = Math.min(1.0F, this.distance / 1400.0F);
        boolean wall = this.rows > 5 && this.random.nextFloat() < 0.12F + 0.16F * hard;
        Kind across = this.random.nextBoolean() ? Kind.FENCE : Kind.BEAM;

        for (int l = -1; l <= 1; l++) {
            if (wall) {
                this.add(l == this.open ? across : this.solid(hard), l, 0.0F, z);
            } else if (l != this.open && this.random.nextFloat() < 0.62F + 0.3F * hard) {
                float roll = this.random.nextFloat();
                Kind k = roll < 0.26F ? Kind.FENCE : (roll < 0.46F ? Kind.BEAM : (roll < 0.62F ? Kind.PIT : this.solid(hard)));
                this.add(k, l, 0.0F, k == Kind.CART ? z + 7.0F : z);
            }
        }

        if (this.rows % 9 == 4) {
            Kind[] gifts = new Kind[]{Kind.MAGNET, Kind.SHIELD, Kind.GLIDE, Kind.DOUBLE};
            this.add(gifts[this.random.nextInt(gifts.length)], this.open, 0.9F, z - 6.0F);
        } else if (wall && across == Kind.FENCE) {
            for (int i = 0; i < 7; i++) {
                float t = i / 6.0F;
                this.add(Kind.EMERALD, this.open, 0.7F + 6.0F * t * (1.0F - t), z + (t - 0.5F) * 9.0F);
            }
        } else if (this.random.nextInt(4) != 0) {
            for (int i = 0; i < 6; i++) {
                this.add(Kind.EMERALD, this.open, wall ? 0.45F : 0.7F, z - 5.0F + i * 1.7F);
            }
        }

        this.nextSpawn = Math.max(12.5F, 19.0F - this.distance / 260.0F) + this.random.nextFloat() * 5.0F + this.speed() * 0.12F;
    }

    private Kind solid(float hard) {
        return this.distance > 90.0F && this.random.nextFloat() < 0.35F + 0.2F * hard ? Kind.CART : Kind.CRATES;
    }

    private void skyTrail() {
        int l = this.lane;

        for (int i = 0; i < 44; i++) {
            if (i % 9 == 8) {
                l = Math.max(-1, Math.min(1, l + (this.random.nextBoolean() ? 1 : -1)));
            }

            float z = 12.0F + i * 1.9F;
            if (z < this.speed() * 5.6F) {
                this.add(Kind.EMERALD, l, GLIDE_HEIGHT + 0.75F, z);
            }
        }
    }

    public int multiplier() {
        return Math.min(5, 1 + this.chain / 30) * (this.left(Power.DOUBLE) > 0.0F ? 2 : 1);
    }

    public float chainPart() {
        return this.chain >= 120 ? 1.0F : this.chain % 30 / 30.0F;
    }

    public float left(Power p) {
        return this.power[p.ordinal()];
    }

    public boolean gliding() {
        return this.left(Power.GLIDE) > 0.0F;
    }

    public boolean shielded() {
        return this.shield;
    }

    public boolean flashing() {
        return this.safe > 0L && !this.over;
    }

    public float danger() {
        return this.over ? 1.0F : Math.min(1.0F, this.stumble / 1500.0F);
    }

    public float height() {
        float t = this.jumpT / JUMP_MS;
        return this.air + (this.jumpT < 0L ? 0.0F : 6.4F * t * (1.0F - t));
    }

    public float jumpPart() {
        return this.jumpT < 0L ? -1.0F : this.jumpT / JUMP_MS;
    }

    public boolean flips() {
        return this.flip;
    }

    public float slidePart() {
        return this.slideT < 0L ? -1.0F : this.slideT / SLIDE_MS;
    }

    public boolean sliding() {
        return this.slideT >= 0L;
    }

    public List<Thing> things() {
        return this.things;
    }

    public List<Event> takeEvents() {
        List<Event> e = new ArrayList<>(this.events);
        this.events.clear();
        return e;
    }

    public float laneX() {
        return this.laneX;
    }

    public int lane() {
        return this.lane;
    }

    public int emeralds() {
        return this.emeralds;
    }

    public int distance() {
        return (int)this.distance;
    }

    public float exactDistance() {
        return this.distance;
    }

    public int score() {
        return (int)this.points;
    }

    public long elapsed() {
        return this.elapsed;
    }

    public boolean started() {
        return this.started;
    }

    public boolean over() {
        return this.over;
    }

    public Kind hitBy() {
        return this.hit;
    }

    public enum Power {
        MAGNET,
        DOUBLE,
        GLIDE;
    }

    public enum Kind {
        FENCE(false),
        BEAM(false),
        CART(false),
        CRATES(false),
        PIT(false),
        EMERALD(true),
        MAGNET(true),
        SHIELD(true),
        GLIDE(true),
        DOUBLE(true);

        public final boolean pickup;

        Kind(boolean pickup) {
            this.pickup = pickup;
        }
    }

    public record Event(Type type, Kind kind, float x, float y, float z) {
        public enum Type {
            MOVE,
            JUMP,
            SLIDE,
            LAND,
            TAKE,
            BREAK,
            STUMBLE,
            CRASH;
        }
    }

    public static final class Thing {
        public final Kind kind;
        public final int lane;
        public float x;
        public float y;
        public float z;
        public boolean gone;
        boolean passed;

        Thing(Kind kind, int lane, float y, float z) {
            this.kind = kind;
            this.lane = lane;
            this.x = lane;
            this.y = y;
            this.z = z;
        }
    }
}
