package dev.thephonemod.net;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.thephonemod.Config;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.compat.Gpu;
import dev.thephonemod.media.Images;
import dev.thephonemod.media.RenderQuirks;
import dev.thephonemod.proto.Proto;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

public final class NearbyScreens {
    private static final byte SCREEN = -22;
    private static final byte WATCH = -23;
    private static final int PRIVATE = 1;
    private static final int PICTURE = 2;
    private static final int TURNED = 4;
    private static final int WIDE = 200;
    private static final int MOST = 45000;
    private static final long PAUSE = 120L;
    private static final double NEAR = 16.0;
    private static final Map<UUID, Seen> seen = new ConcurrentHashMap<>();
    private static final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "The Phone Mod nearby screens");
        t.setDaemon(true);
        return t;
    });
    private static Set<UUID> watching = Set.of();
    private static volatile int watchers;
    private static volatile int turn;
    private static int told;
    private static boolean open;
    private static volatile boolean sideways;
    private static boolean busy;
    private static long nextGrab;
    private static long ownWanted;
    private static long lastLook;
    private static int[] sent;
    private static Gpu.Pixels buffer;
    private static int names;

    private NearbyScreens() {
    }

    public static final class Seen {
        private final Images.LiveTexture picture = new Images.LiveTexture("nearby_screen/" + names++, true);
        private volatile int kind;
        private volatile boolean turned;
        private volatile long gone;

        public Object texture() {
            return this.kind == PICTURE && this.picture.width > 0 ? this.picture.id : null;
        }

        public boolean turned() {
            return this.turned;
        }

        public boolean hidden() {
            return this.kind == PRIVATE;
        }
    }

    public static Seen of(UUID who) {
        return who == null || !Config.seeScreens ? null : seen.get(who);
    }

    public static boolean watched() {
        return watchers > 0 && Config.shareScreen && PhoneLooks.myPhoneOut();
    }

    // your own phone in third person
    public static void wantOwn() {
        ownWanted = System.currentTimeMillis();
    }

    public static boolean needsDrawing() {
        long now = System.currentTimeMillis();
        return Compat.phoneOpen() && (now - ownWanted < 300L || watched() && now >= nextGrab && !busy);
    }

    public static void drawn(boolean canShow, boolean turned) {
        open = canShow;
        sideways = turned;
        if (!watched()) {
            return;
        }

        if (!canShow && told != PRIVATE) {
            say(PRIVATE);
        }
    }

    private static void say(int kind) {
        told = kind;
        sent = null;
        turn++;
        worker.execute(() -> send(kind, new byte[0]));
    }

    private static void send(int kind, byte[] jpeg) {
        ThePhoneMod.relay.send(SCREEN, Proto.w().i(kind).b(jpeg).done());
    }

    public static void grab(RenderTarget from, int w, int h, boolean bottomFirst) {
        long now = System.currentTimeMillis();
        if (!open || busy || now < nextGrab || !watched() || !Gpu.readable(from)) {
            return;
        }

        int pw = Math.min(w, from.width);
        int ph = Math.min(h, from.height);
        if (pw < 8 || ph < 8) {
            return;
        }

        nextGrab = now + PAUSE;
        int mine = turn;
        try {
            long bytes = Gpu.room(from, 4L * pw * ph);
            if (buffer == null || buffer.closed() || buffer.size() != bytes) {
                if (buffer != null && !buffer.closed()) {
                    buffer.close();
                }

                buffer = new Gpu.Pixels("thephonemod nearby screen", bytes);
            }

            busy = true;
            Gpu.Pixels b = buffer;
            b.copy(from, 0L, 0, bottomFirst ? from.height - ph : 0, pw, ph, () -> {
                busy = false;
                if (mine == turn && !b.closed()) {
                    int[] px = b.read(pw * ph);
                    worker.execute(() -> pack(px, pw, ph, bottomFirst, mine));
                }
            });
        } catch (RuntimeException e) {
            busy = false;
            nextGrab = now + 10000L;
            ThePhoneMod.LOG.warn("Couldn't read the phone screen for players nearby: {}", e.toString());
        }
    }

    private static void pack(int[] px, int w, int h, boolean bottomFirst, int mine) {
        int ow = Math.min(WIDE, w);
        int oh = Math.round((float)h * ow / w);
        int[] small = new int[ow * oh];

        for (int y = 0; y < oh; y++) {
            int y0 = y * h / oh;
            int y1 = Math.max(y0 + 1, (y + 1) * h / oh);
            for (int x = 0; x < ow; x++) {
                int x0 = x * w / ow;
                int x1 = Math.max(x0 + 1, (x + 1) * w / ow);
                int r = 0;
                int g = 0;
                int b = 0;
                for (int sy = y0; sy < y1; sy++) {
                    int row = (bottomFirst ? h - 1 - sy : sy) * w;
                    for (int sx = x0; sx < x1; sx++) {
                        int c = px[row + sx];
                        r += c & 0xFF;
                        g += c >> 8 & 0xFF;
                        b += c >> 16 & 0xFF;
                    }
                }

                int n = (y1 - y0) * (x1 - x0);
                small[y * ow + x] = r / n << 16 | g / n << 8 | b / n;
            }
        }

        if (mine != turn || Arrays.equals(small, sent)) {
            return;
        }

        try {
            BufferedImage img = new BufferedImage(ow, oh, BufferedImage.TYPE_INT_RGB);
            img.setRGB(0, 0, ow, oh, small, 0, ow);
            byte[] jpeg = Images.jpeg(img, 0.7F);
            if (jpeg.length > MOST) {
                jpeg = Images.jpeg(img, 0.4F);
            }

            if (jpeg.length <= MOST && mine == turn) {
                sent = small;
                told = PICTURE;
                send(sideways ? PICTURE | TURNED : PICTURE, jpeg);
                nextGrab = Math.max(nextGrab, System.currentTimeMillis() + jpeg.length / 100L);
            }
        } catch (IOException e) {
            ThePhoneMod.LOG.debug("nearby screen", e);
        }
    }

    public static void tick() {
        if (!ThePhoneMod.relay.online() || ThePhoneMod.relay.videoRate <= 40) {
            return;
        }

        if (told != 0 && !watched()) {
            say(0);
        }

        long now = System.currentTimeMillis();
        if (now - lastLook < 700L) {
            return;
        }

        lastLook = now;
        Set<UUID> near = Config.seeScreens ? near() : Set.of();
        if (!near.equals(watching)) {
            watching = near;
            Proto.Writer w = Proto.w().i(near.size());
            near.forEach(w::u);
            ThePhoneMod.relay.send(WATCH, w.done());
        }

        for (Map.Entry<UUID, Seen> e : seen.entrySet()) {
            Seen s = e.getValue();
            if (near.contains(e.getKey())) {
                s.gone = 0L;
            } else if (s.gone == 0L) {
                s.gone = now;
            } else if (now - s.gone > 5000L) {
                seen.remove(e.getKey());
                s.picture.clear();
            }
        }
    }

    private static Set<UUID> near() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return Set.of();
        }

        List<Player> all = new ArrayList<>();
        for (Player p : mc.level.players()) {
            if (p != mc.player && PhoneLooks.lookFor(p.getUUID()) != null && p.distanceToSqr(mc.player) < NEAR * NEAR) {
                all.add(p);
            }
        }

        all.sort(Comparator.comparingDouble(p -> p.distanceToSqr(mc.player)));
        Set<UUID> out = new HashSet<>();
        for (Player p : all.subList(0, Math.min(6, all.size()))) {
            out.add(p.getUUID());
        }

        return out;
    }

    public static void prepare() {
        for (Seen s : seen.values()) {
            s.picture.prepare();
        }
    }

    public static void onWatchers(Proto.Reader r) throws IOException {
        int n = r.i();
        if (n > watchers) {
            sent = null;
            nextGrab = 0L;
        }

        watchers = n;
    }

    public static void onScreen(Proto.Reader r) throws IOException {
        UUID who = r.u();
        Proto.Reader in = new Proto.Frame((byte)0, r.b()).reader();
        int kind = in.i();
        byte[] jpeg = in.b();
        if (!watching.contains(who)) {
            return;
        }

        Seen s = seen.computeIfAbsent(who, k -> new Seen());
        if ((kind & PICTURE) == 0) {
            worker.execute(() -> s.kind = kind);
        } else {
            worker.execute(() -> {
                try {
                    s.picture.set(Images.decode(jpeg, 512, 1024));
                    s.turned = (kind & TURNED) != 0;
                    s.kind = PICTURE;
                } catch (IOException | RuntimeException e) {
                    ThePhoneMod.LOG.debug("nearby screen", e);
                }
            });
        }
    }

    public static void onRelayReady() {
        watching = Set.of();
        watchers = 0;
        told = 0;
        turn++;
    }
}
