package dev.thephonemod.call;

import dev.thephonemod.Config;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.media.CameraFeed;
import dev.thephonemod.media.Images;
import dev.thephonemod.media.Room;
import dev.thephonemod.proto.Proto;
import dev.thephonemod.video.codec.HdVideo;
import dev.thephonemod.video.codec.VideoKit;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;

public final class CallVideo {
    // jpeg pictures start with 0xFF, phones without HD video skip these
    private static final byte MARK = 'H';
    private static final byte PICTURE = 0;
    private static final byte HELLO = 1;
    private static final byte AGAIN = 2;
    private static final int HEAD = 7;
    private static final int BIGGEST = 500_000;

    private static final Map<UUID, Peer> peers = new ConcurrentHashMap<>();
    private static final ExecutorService reader = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "The Phone Mod HD call");
        t.setDaemon(true);
        return t;
    });
    private static final AtomicInteger waiting = new AtomicInteger();
    private static VideoKit.Encoder encoder;
    private static int width;
    private static int height;
    private static int rate;
    private static long bits;
    private static long madeAt;
    private static int seq;
    private static volatile boolean wantKey;
    private static long lastKey;
    private static long lastHello;
    private static volatile boolean broken;

    private CallVideo() {
    }

    private static final class Peer {
        volatile int most;
        VideoKit.Decoder decoder;
        int next = -1;
        long asked;
        long shown;
    }

    static void begin() {
        broken = false;
        lastHello = 0L;
        HdVideo.prepare();
        HdVideo.inCall(true);
    }

    static void end() {
        for (UUID id : peers.keySet()) {
            left(id);
        }

        CameraFeed.call.execute(CallVideo::closeEncoder);
        HdVideo.inCall(false);
    }

    static void left(UUID id) {
        Peer p = peers.remove(id);
        if (p != null) {
            reader.execute(() -> {
                if (p.decoder != null) {
                    p.decoder.close();
                    p.decoder = null;
                }
            });
        }
    }

    static void tick() {
        long now = System.currentTimeMillis();
        if (HdVideo.kit() != null && now - lastHello > 2000L) {
            hello(now);
        }
    }

    private static void hello(long now) {
        lastHello = now;
        int most = Runtime.getRuntime().availableProcessors() >= 8 ? 3840 : 1920;
        note(new byte[]{MARK, HELLO, 1, (byte)(most >> 8), (byte)most});
    }

    private static void note(byte[] what) {
        ThePhoneMod.relay.send((byte)9, Proto.w().l(ThePhoneMod.calls.callId()).b(what).done());
    }

    public static boolean sending() {
        CallManager calls = ThePhoneMod.calls;
        if (calls.state() != CallManager.State.ACTIVE || !calls.video() || broken || HdVideo.kit() == null) {
            return false;
        }

        Map<UUID, String> all = calls.participants();
        for (UUID id : all.keySet()) {
            Peer p = peers.get(id);
            if (p == null || p.most == 0) {
                return false;
            }
        }

        return !all.isEmpty();
    }

    public static Config.VideoQuality size() {
        Config.VideoQuality q = ThePhoneMod.calls.effectiveQuality();
        int most = 3840;
        for (Peer p : peers.values()) {
            most = p.most > 0 ? Math.min(most, p.most) : most;
        }

        VideoKit kit = HdVideo.kit();
        if (kit != null && !kit.hardware()) {
            most = Math.min(most, Runtime.getRuntime().availableProcessors() >= 8 ? 1280 : 960);
        }

        while (q.hdHeight > most && q.ordinal() > 0) {
            q = Config.VideoQuality.values()[q.ordinal() - 1];
        }

        return Room.fit(VideoPace.hdSize(q));
    }

    public static int fps() {
        VideoKit kit = HdVideo.kit();
        // relays before 1.1.4 drop everything over 40 a second
        int most = Math.min(ThePhoneMod.relay.videoRate - 4, kit != null && kit.hardware() ? 60 : 30);
        return Math.max(10, Math.min(Math.min(most, Config.videoFps), VideoPace.hdFps()));
    }

    public static void picture(ByteBuffer px, int w, int h, long call, boolean wide) {
        VideoKit kit = HdVideo.kit();
        if (kit == null || broken || ThePhoneMod.calls.callId() != call) {
            return;
        }

        try {
            Config.VideoQuality q = wide ? Config.VideoQuality.ULTRA : size();
            q = wide ? Room.fit(VideoPace.hdSize(q)) : q;
            int tw = wide ? q.hdHeight : q.hdWidth;
            int th = wide ? q.hdWidth : q.hdHeight;
            if (h < th * 0.8F) {
                float k = (float)h / th;
                tw = Math.max(320, Math.round(tw * k)) & ~15;
                th = Math.max(320, Math.round(th * k)) & ~15;
            }

            long want = VideoPace.hdBits();
            int fps = fps();
            long now = System.currentTimeMillis();
            boolean off = want < bits * 0.72 || want > bits * 1.5 && now - madeAt > 3000L || want > bits * 1.1 && now - madeAt > 12000L || Math.abs(fps - rate) > 14 && now - madeAt > 3000L;
            if (encoder == null || tw != width || th != height || off) {
                closeEncoder();
                encoder = kit.encoder(tw, th, fps, want);
                width = tw;
                height = th;
                rate = fps;
                bits = want;
                madeAt = now;
                wantKey = true;
            }

            boolean key = wantKey && now - lastKey > 250L;
            byte[] data = encoder.encode(px, w, h, true, key);
            if (key) {
                wantKey = false;
                lastKey = now;
            }

            if (data == null || data.length > BIGGEST) {
                wantKey |= data != null;
                return;
            }

            byte[] out = new byte[HEAD + data.length];
            out[0] = MARK;
            out[1] = PICTURE;
            out[2] = (byte)(key ? 1 : 0);
            int n = seq++;
            out[3] = (byte)(n >> 24);
            out[4] = (byte)(n >> 16);
            out[5] = (byte)(n >> 8);
            out[6] = (byte)n;
            System.arraycopy(data, 0, out, HEAD, data.length);
            VideoPace.sentHd(out.length);
            if (!ThePhoneMod.relay.sendHd(Proto.w().l(call).b(out).done())) {
                wantKey = true;
            }
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            broken = true;
            closeEncoder();
            ThePhoneMod.LOG.warn("The Phone Mod: HD video stopped, going on with the simple video", e);
        }
    }

    private static void closeEncoder() {
        if (encoder != null) {
            encoder.close();
            encoder = null;
        }
    }

    static boolean received(UUID from, byte[] data) {
        if (data.length < 3 || data[0] != MARK) {
            return false;
        }

        switch (data[1]) {
            case HELLO -> {
                if (data.length >= 5) {
                    Peer p = peers.computeIfAbsent(from, k -> new Peer());
                    boolean first = p.most == 0;
                    p.most = Math.max(640, (data[3] & 0xFF) << 8 | data[4] & 0xFF);
                    if (first) {
                        wantKey = true;
                        lastHello = Math.min(lastHello, System.currentTimeMillis() - 1800L);
                    }
                }
            }
            case AGAIN -> wantKey = true;
            case PICTURE -> {
                if (data.length > HEAD) {
                    waiting.incrementAndGet();
                    reader.execute(() -> {
                        try {
                            read(from, data);
                        } catch (IOException | RuntimeException e) {
                            ThePhoneMod.LOG.debug("The Phone Mod: an HD picture couldn't be read", e);
                        } finally {
                            waiting.decrementAndGet();
                        }
                    });
                }
            }
            default -> {
            }
        }

        return true;
    }

    private static void read(UUID from, byte[] data) throws IOException {
        VideoKit kit = HdVideo.kit();
        CallManager calls = ThePhoneMod.calls;
        if (kit == null || !calls.participants().containsKey(from)) {
            return;
        }

        Peer p = peers.computeIfAbsent(from, k -> new Peer());
        boolean key = data[2] == 1;
        int n = (data[3] & 0xFF) << 24 | (data[4] & 0xFF) << 16 | (data[5] & 0xFF) << 8 | data[6] & 0xFF;
        if (!key && (n != p.next || waiting.get() > 40)) {
            p.next = -1;
            askAgain(p);
            return;
        }

        if (p.decoder == null) {
            p.decoder = kit.decoder();
        }

        p.next = n + 1;
        byte[] h264 = new byte[data.length - HEAD];
        System.arraycopy(data, HEAD, h264, 0, h264.length);
        if (!p.decoder.decode(h264)) {
            p.next = -1;
            askAgain(p);
        } else if (waiting.get() <= 3 || System.currentTimeMillis() - p.shown > 200L) {
            p.shown = System.currentTimeMillis();
            show(calls.view(from), p.decoder);
            calls.sawVideo(from);
        }
    }

    private static void askAgain(Peer p) {
        long now = System.currentTimeMillis();
        if (now - p.asked > 300L) {
            p.asked = now;
            note(new byte[]{MARK, AGAIN, 1});
        }
    }

    private static void show(Images.LiveTexture on, VideoKit.Decoder d) {
        int w = d.width();
        int h = d.height();
        int room = Math.max(480, Minecraft.getInstance().getWindow().getHeight());
        float k = Math.min(1.0F, (float)room / h);
        int tw = Math.round(w * k) & ~1;
        int th = Math.round(h * k) & ~1;
        ByteBuffer to = on.room(tw, th);
        d.picture(to, tw, th);
        on.showRaw(to, tw, th);
    }

    public static String describe() {
        return encoder == null ? "simple" : width + "x" + height + " " + rate + " fps " + bits / 1000L + " kbit/s";
    }
}
