package dev.thephonemod.media;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.compat.Gpu;
import dev.thephonemod.video.codec.HdVideo;
import dev.thephonemod.video.codec.VideoKit;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;

public final class CameraFeed {
    private static final int MAX_IN_FLIGHT = 3;
    private static final ArrayDeque<Gpu.Pixels> buffers = new ArrayDeque<>();
    static final ExecutorService worker = thread("camera");
    public static final ExecutorService film = thread("camera recording");
    public static final ExecutorService call = thread("camera call");
    private static final int[] RECIPROCALS = new int[17];
    private static long bufferSize;
    private static volatile int inFlight;
    private static volatile long epoch;
    private static long lastGrab;
    private static int counted;
    private static long countStart;
    private static volatile int fps;
    private static boolean broken;
    private static VideoKit.Shrinker shrinker;

    static {
        for (int n = 1; n < RECIPROCALS.length; n++) {
            RECIPROCALS[n] = (65536 + n - 1) / n;
        }
    }

    private CameraFeed() {
    }

    private static ExecutorService thread(String name) {
        return Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "The Phone Mod " + name);
            t.setDaemon(true);
            return t;
        });
    }

    public interface Taker {
        void take(Shot s) throws Exception;
    }

    public record Sink(Executor on, Taker to) {
    }

    public static final class Shot {
        public final ByteBuffer px;
        public final int w;
        public final int h;
        private final AtomicInteger uses;
        private final Runnable done;

        private Shot(ByteBuffer px, int w, int h, int uses, Runnable done) {
            this.px = px;
            this.w = w;
            this.h = h;
            this.uses = new AtomicInteger(uses);
            this.done = done;
        }

        private void finished() {
            if (this.uses.decrementAndGet() == 0) {
                Minecraft.getInstance().execute(this.done);
            }
        }

        int[] argb(int ow, int oh) throws IOException {
            VideoKit kit = HdVideo.kit();
            if (kit != null) {
                ByteBuffer small = VideoKit.room(ow, oh);
                this.shrink(kit, small, ow, oh);
                int[] out = new int[ow * oh];
                small.asIntBuffer().get(out);
                for (int i = 0; i < out.length; i++) {
                    int c = out[i];
                    out[i] = 0xFF000000 | c & 0xFF00 | (c & 0xFF) << 16 | c >> 16 & 0xFF;
                }

                return out;
            }

            int[] all = new int[this.w * this.h];
            this.px.duplicate().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(all);
            return scale(all, this.w, this.h, ow, oh);
        }

        void show(Images.LiveTexture on, int ow, int oh) throws IOException {
            VideoKit kit = HdVideo.kit();
            if (kit == null) {
                on.setArgb(this.argb(ow, oh), ow, oh);
            } else {
                ByteBuffer to = on.room(ow, oh);
                this.shrink(kit, to, ow, oh);

                // the sky comes without alpha
                for (int i = 3; i < ow * oh * 4; i += 4) {
                    to.put(i, (byte)-1);
                }

                on.showRaw(to, ow, oh);
            }
        }

        private void shrink(VideoKit kit, ByteBuffer to, int ow, int oh) throws IOException {
            if (shrinker == null) {
                shrinker = kit.shrinker();
            }

            shrinker.shrink(this.px, this.w, this.h, true, to, ow, oh);
        }
    }

    public static void flush() {
        epoch++;
    }

    public static int fps() {
        return System.nanoTime() - countStart > 2_000_000_000L ? 0 : fps;
    }

    public static boolean busy() {
        if (inFlight > 0 && System.currentTimeMillis() - lastGrab > 3000L) {
            inFlight = 0;
            epoch++;
        }

        return broken || inFlight >= MAX_IN_FLIGHT;
    }

    public static boolean broken() {
        return broken;
    }

    public static void rest() {
        if (inFlight == 0 && !buffers.isEmpty()) {
            for (Gpu.Pixels b : buffers) {
                b.close();
            }

            buffers.clear();
        }
    }

    public static int[] crop(RenderTarget target, float aspect, float zoom) {
        int cw = Math.min(target.width, Math.round(target.height * aspect));
        int ch = Math.min(target.height, Math.round(cw / aspect));
        int w = Math.round(cw / Math.max(1.0F, zoom)) & ~1;
        int h = Math.round(ch / Math.max(1.0F, zoom)) & ~1;
        return w < 8 || h < 8 ? null : new int[]{(target.width - w) / 2, (target.height - h) / 2, w, h};
    }

    public static void grab(RenderTarget target, float aspect, float zoom, List<Sink> sinks) {
        if (!Gpu.exists(target)) {
            return;
        }

        if (!Gpu.readable(target)) {
            broken = true;
            ThePhoneMod.LOG.warn("The Phone Mod: the live camera can't read this screen format");
            return;
        }

        long now = System.nanoTime();
        counted++;
        if (now - countStart >= 1_000_000_000L) {
            fps = Math.round(counted * 1.0E9F / (now - countStart));
            counted = 0;
            countStart = now;
        }

        int[] c = crop(target, aspect, zoom);
        if (c == null || sinks.isEmpty()) {
            return;
        }

        int w = c[2];
        int h = c[3];
        long bytes = w * h * 4L;
        Gpu.Pixels buf = buffer(Gpu.room(target, bytes + VideoKit.SPARE));
        if (buf == null) {
            return;
        }

        long e = epoch;
        inFlight++;
        lastGrab = System.currentTimeMillis();

        try {
            buf.copy(target, 0L, c[0], c[1], w, h, () -> {
                if (e != epoch || buf.closed()) {
                    drop(buf, e);
                    return;
                }

                try {
                    Shot s = new Shot(buf.open(bytes), w, h, sinks.size(), () -> {
                        if (!buf.closed()) {
                            buf.done();
                        }

                        drop(buf, e);
                    });
                    for (Sink k : sinks) {
                        k.on.execute(() -> deliver(s, k, e));
                    }
                } catch (Throwable t) {
                    ThePhoneMod.LOG.debug("The Phone Mod: a camera frame couldn't be read", t);
                    drop(buf, e);
                }
            });
        } catch (Throwable t) {
            drop(buf, e);
            broken = true;
            ThePhoneMod.LOG.warn("The Phone Mod: the live camera stopped working", t);
        }
    }

    private static void deliver(Shot s, Sink k, long e) {
        try {
            if (e == epoch) {
                k.to.take(s);
            }
        } catch (Throwable t) {
            ThePhoneMod.LOG.debug("The Phone Mod: a camera frame couldn't be used", t);
        } finally {
            s.finished();
        }
    }

    private static Gpu.Pixels buffer(long sz) {
        if (sz != bufferSize) {
            for (Gpu.Pixels b : buffers) {
                b.close();
            }

            buffers.clear();
            bufferSize = sz;
        }

        Gpu.Pixels b = buffers.pollFirst();
        if (b != null && !b.closed()) {
            return b;
        }

        try {
            return new Gpu.Pixels("The Phone Mod camera", sz);
        } catch (Throwable t) {
            return null;
        }
    }

    private static void drop(Gpu.Pixels b, long e) {
        inFlight = Math.max(0, inFlight - 1);
        if (!b.closed()) {
            if (e == epoch && b.size() == bufferSize && buffers.size() < MAX_IN_FLIGHT) {
                buffers.addLast(b);
            } else {
                b.close();
            }
        }
    }

    static int[] scale(int[] src, int sw, int sh, int ow, int oh) {
        int[] out = new int[ow * oh];
        int[] columns = new int[ow * 4];
        int[] widths = new int[ow];

        for (int x = 0; x < ow; x++) {
            int start = (int)((long)x * sw / ow);
            int span = Math.max(1, (int)((long)(x + 1) * sw / ow) - start);
            int cnt = widths[x] = Math.min(4, span);

            for (int i = 0; i < cnt; i++) {
                columns[x * 4 + i] = start + (2 * i + 1) * span / (2 * cnt);
            }
        }

        int[] rows = new int[4];

        for (int y = 0; y < oh; y++) {
            int start = (int)((long)y * sh / oh);
            int span = Math.max(1, (int)((long)(y + 1) * sh / oh) - start);
            int height = Math.min(4, span);

            for (int i = 0; i < height; i++) {
                rows[i] = (sh - 1 - start - (2 * i + 1) * span / (2 * height)) * sw;
            }

            int off = y * ow;

            for (int x = 0; x < ow; x++) {
                int column = x * 4;
                int wid = widths[x];
                int redBlue = 0;
                int green = 0;

                for (int sy = 0; sy < height; sy++) {
                    int row = rows[sy];

                    for (int sx = 0; sx < wid; sx++) {
                        int c = src[row + columns[column + sx]];
                        redBlue += c & 0x00FF00FF;
                        green += c >>> 8 & 0xFF;
                    }
                }

                int reciprocal = RECIPROCALS[height * wid];
                int r = (redBlue & 0xFFFF) * reciprocal >>> 16;
                int g = green * reciprocal >>> 16;
                int b = (redBlue >>> 16) * reciprocal >>> 16;
                out[off + x] = 0xFF000000 | r << 16 | g << 8 | b;
            }
        }

        return out;
    }
}
