package dev.thephonemod.tools;

import dev.thephonemod.Config;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.call.CallManager;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.games.Bets;
import dev.thephonemod.games.Sketch;
import dev.thephonemod.net.Presence;
import io.github.jaredmdobson.concentus.OpusDecoder;
import io.github.jaredmdobson.concentus.OpusException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;

public final class Announcer {
    public enum Line {
        CALLING("Calling"),
        TEXTING("Texting"),
        DUEL("Duel"),
        UPDATE("Update"),
        VICTORY("Victory"),
        DEFEAT("Defeat");

        public final String title;

        Line(String title) {
            this.title = title;
        }
    }

    public record Pack(String id, String name, int... takes) {
        public boolean has(Line l) {
            return this.takes[l.ordinal()] > 0;
        }
    }

    public static final List<Pack> PACKS = List.of(
        new Pack("patrick", "PatrickTheLol", 3, 3, 4, 1, 0, 0),
        new Pack("reking", "reking", 3, 3, 3, 4, 1, 1),
        new Pack("kreekcraft", "KreekCraft", 2, 2, 2, 2, 2, 2)
    );
    private static final int RATE = 48000;
    private static final long RING_GAP = 1200L;
    private static final Map<String, short[]> LOADED = new ConcurrentHashMap<>();
    private static final int[] last = new int[Line.values().length];
    private static final ExecutorService player = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "The Phone Mod announcer");
        t.setDaemon(true);
        return t;
    });
    private static Clip clip;
    private static volatile int turn;
    private static volatile long busyUntil;
    private static Line talking;
    private static boolean ringing;
    private static Object match;
    private static boolean sketchOver;

    private Announcer() {
    }

    public static Pack on() {
        String id = Config.opt("announcer", "");
        for (Pack p : PACKS) {
            if (p.id.equals(id)) {
                return p;
            }
        }

        return null;
    }

    public static void use(Pack p) {
        stop();
        Config.put("announcer", p == null ? "" : p.id);
    }

    private static boolean busy() {
        return System.currentTimeMillis() < busyUntil;
    }

    public static boolean say(Line l) {
        Pack p = on();
        if (p == null || !p.has(l)) {
            return false;
        }

        if (!ringing && (!busy() || l != Line.TEXTING && talking == Line.TEXTING)) {
            start(p, l);
        }

        return true;
    }

    public static void update(String version) {
        if (Config.notifications && !Presence.dnd() && !Config.opt("announcer.update", "").equals(version) && say(Line.UPDATE)) {
            Config.put("announcer.update", version);
        }
    }

    public static void preview(Pack p, Line l) {
        if (!ringing) {
            start(p, l);
        }
    }

    public static boolean ring(boolean now) {
        Pack p = now ? on() : null;
        if (p == null) {
            if (ringing) {
                ringing = false;
                stop();
            }

            return false;
        }

        if (!ringing || System.currentTimeMillis() > busyUntil + RING_GAP) {
            ringing = true;
            start(p, Line.CALLING);
        }

        return true;
    }

    public static void follow(Bets.Round r) {
        if (r != null && r.online() && r.game() != null) {
            if (r.end() == null) {
                match = r.game();
            } else if (r.game().equals(match)) {
                match = null;
                result(r.end());
            }
        }

        boolean over = Sketch.gameOver && Sketch.players.size() > 1;
        if (over && !sketchOver && !Sketch.leaders().isEmpty()) {
            result(Sketch.leaders().contains(Compat.myId()) ? Bets.End.WON : Bets.End.LOST);
        }

        sketchOver = over;
    }

    private static void result(Bets.End end) {
        if (end != Bets.End.DRAW) {
            say(end == Bets.End.WON ? Line.VICTORY : Line.DEFEAT);
        }
    }

    public static void stop() {
        turn++;
        busyUntil = 0L;
        player.execute(Announcer::close);
    }

    private static void close() {
        if (clip != null) {
            clip.stop();
            clip.close();
            clip = null;
        }
    }

    private static void start(Pack p, Line l) {
        int n = p.takes[l.ordinal()];
        int take = 1 + ThreadLocalRandom.current().nextInt(n);
        if (n > 1 && take == last[l.ordinal()]) {
            take = take % n + 1;
        }

        last[l.ordinal()] = take;
        talking = l;
        int mine = ++turn;
        busyUntil = System.currentTimeMillis() + 500L;
        String file = p.id + "/" + l.name().toLowerCase(java.util.Locale.ROOT) + "_" + take;
        boolean quiet = l != Line.CALLING && ThePhoneMod.calls.state() == CallManager.State.ACTIVE;
        float vol = Config.num("announcer.volume", 80) / 100.0F * Minecraft.getInstance().options.getSoundSourceVolume(SoundSource.MASTER) * (quiet ? 0.5F : 1.0F);
        player.execute(() -> play(file, vol, mine));
    }

    private static void play(String file, float vol, int mine) {
        try {
            short[] pcm = LOADED.get(file);
            if (pcm == null) {
                try (InputStream in = Announcer.class.getResourceAsStream("/assets/thephonemod/announcer/" + file + ".opus")) {
                    pcm = read(in.readAllBytes());
                    LOADED.put(file, pcm);
                }
            }

            close();
            if (mine != turn) {
                return;
            }

            byte[] out = new byte[pcm.length * 2];
            for (int i = 0; i < pcm.length; i++) {
                int v = Math.round(pcm[i] * vol);
                out[2 * i] = (byte)v;
                out[2 * i + 1] = (byte)(v >> 8);
            }

            clip = AudioSystem.getClip();
            clip.open(new AudioFormat(RATE, 16, 1, true, false), out, 0, out.length);
            busyUntil = System.currentTimeMillis() + pcm.length * 1000L / RATE;
            clip.start();
            if (mine != turn) {
                close();
            }
        } catch (Exception e) {
            ThePhoneMod.LOG.warn("The Phone Mod: couldn't play the announcer line {}", file, e);
        }
    }

    static short[] read(byte[] ogg) throws IOException, OpusException {
        OpusDecoder opus = new OpusDecoder(RATE, 1);
        ByteArrayOutputStream packet = new ByteArrayOutputStream();
        short[] pcm = new short[RATE * 8];
        short[] part = new short[5760];
        int have = 0;
        int skip = 0;
        int count = 0;
        long end = 0L;
        for (int at = 0; at + 27 <= ogg.length; ) {
            int parts = ogg[at + 26] & 0xFF;
            int from = at + 27 + parts;
            end = 0L;
            for (int i = 7; i >= 0; i--) {
                end = end << 8 | ogg[at + 6 + i] & 0xFF;
            }

            for (int i = 0; i < parts; i++) {
                int n = ogg[at + 27 + i] & 0xFF;
                packet.write(ogg, from, n);
                from += n;
                if (n < 255) {
                    byte[] p = packet.toByteArray();
                    packet.reset();
                    if (count == 0) {
                        skip = p[10] & 0xFF | (p[11] & 0xFF) << 8;
                    } else if (count > 1) {
                        int got = opus.decode(p, 0, p.length, part, 0, part.length, false);
                        if (have + got > pcm.length) {
                            pcm = Arrays.copyOf(pcm, pcm.length * 2);
                        }

                        System.arraycopy(part, 0, pcm, have, got);
                        have += got;
                    }

                    count++;
                }
            }

            at = from;
        }

        return Arrays.copyOfRange(pcm, skip, (int)Math.max(skip, Math.min(have, end)));
    }
}
