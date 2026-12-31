package dev.thephonemod.net;

import dev.thephonemod.Config;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.call.CallManager;
import dev.thephonemod.chat.ChatVideos;
import dev.thephonemod.media.Images;
import dev.thephonemod.media.MediaVolume;
import dev.thephonemod.proto.Mp4Check;
import dev.thephonemod.proto.Proto;
import dev.thephonemod.video.Clip;
import dev.thephonemod.video.Mp4;
import dev.thephonemod.video.Sound;
import dev.thephonemod.video.SoundPlayer;
import dev.thephonemod.video.VideoStream;
import dev.thephonemod.video.codec.HdVideo;
import dev.thephonemod.video.codec.VideoKit;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;

public final class Mine {
    public static final int HD_W = 1080;
    public static final int HD_H = 1920;
    public static final List<Post> feed = new ArrayList<>();
    public static boolean loading;
    public static boolean more;
    public static boolean loaded;
    public static UUID feedAuthor = Proto.NO_ONE;
    public static volatile String posting = "";
    public static volatile String postError = "";
    public static long lastPosted;
    private static volatile boolean bigOffered;
    public static volatile int bigMaxBytes;
    public static volatile int bigMaxSeconds;
    public static volatile int hdMaxBytes;
    public static volatile long lastEncodeMs;
    public static volatile long lastEncodeBytes;
    public static volatile long lastUploadMs;
    public static volatile long lastSoundBytes;
    public static volatile int uploadPercent = -1;
    public static volatile int encodePercent = -1;
    public static volatile int uploadChunks;
    public static volatile int maxInFlight;
    public static volatile String lastPostKind = "";
    private static final ExecutorService work = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "The Phone Mod Mine video");
        t.setDaemon(true);
        return t;
    });
    private static final ExecutorService exports = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "The Phone Mod Mine export");
        t.setDaemon(true);
        return t;
    });
    private static final ExecutorService posts = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "The Phone Mod Mine post");
        t.setDaemon(true);
        return t;
    });
    private static final Map<Long, Playing> players = new LinkedHashMap<Long, Playing>(8, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Entry<Long, Playing> e) {
            if (this.size() > 3) {
                e.getValue().release();
                return true;
            } else {
                return false;
            }
        }
    };
    private static volatile Upload upload;
    private static volatile boolean encoding;
    private static volatile boolean cancelEncode;
    private static boolean swept;
    private static final ExecutorService films = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "The Phone Mod Mine player");
        t.setDaemon(true);
        return t;
    });

    private Mine() {
    }

    public static boolean bigOffered() {
        return bigOffered;
    }

    public static void onServices(int maxBytes, int maxSeconds) {
        bigMaxBytes = maxBytes;
        bigMaxSeconds = maxSeconds;
        bigOffered = maxBytes >= 1000000 && maxSeconds > 20;
        if (bigOffered) {
            ThePhoneMod.relay.send((byte)-20, new byte[]{1});
        }
    }

    public static void onRelayLost() {
        bigOffered = false;
        hdMaxBytes = 0;
        Upload u = upload;
        if (u != null) {
            u.fail("Lost the connection to the relay while uploading. Try posting again.");
        } else if (!encoding && !posting.isEmpty()) {
            finishPosting("Lost the connection to the relay. Try posting again.");
        }
    }

    public static void refresh() {
        feed.clear();
        loaded = false;
        more = false;
        loadMore();
    }

    public static void showAuthor(UUID who) {
        feedAuthor = who;
        refresh();
    }

    private static long askedAt;

    public static void loadMore() {
        if ((!loading || System.currentTimeMillis() - askedAt > 10000L) && ThePhoneMod.relay.online()) {
            loading = true;
            askedAt = System.currentTimeMillis();
            long before = feed.isEmpty() ? 0L : feed.get(feed.size() - 1).id;
            ThePhoneMod.relay.send((byte)59, Proto.w().l(before).i(10).u(feedAuthor).done());
        }
    }

    public static void onFeed(Proto.Reader r) throws IOException {
        int n = r.i();
        List<Post> got = new ArrayList<>();

        for (int i = 0; i < n; i++) {
            got.add(new Post(r.l(), r.u(), r.s(), r.s(), r.l(), r.i(), r.z(), r.i(), r.b()));
        }

        boolean m = r.z();
        Minecraft.getInstance().execute(() -> {
            for (Post p : got) {
                if (find(p.id) == null) {
                    feed.add(p);
                }
            }

            more = m;
            loading = false;
            loaded = true;
        });
    }

    public static Post find(long id) {
        for (Post p : feed) {
            if (p.id == id) {
                return p;
            }
        }

        return null;
    }

    public static Images.LiveTexture thumb(Post p) {
        if (p.thumb == null && p.thumbJpeg.length > 0) {
            p.thumb = new Images.LiveTexture("mine/t" + p.id, true);
            Images.LiveTexture t = p.thumb;
            work.execute(() -> {
                try {
                    t.set(ImageIO.read(new ByteArrayInputStream(p.thumbJpeg)));
                } catch (Exception ignored) {
                }
            });
        }

        return p.thumb;
    }

    public static void like(Post p) {
        p.liked = !p.liked;
        p.likes = p.likes + (p.liked ? 1 : -1);
        ThePhoneMod.relay.send((byte)61, Proto.w().l(p.id).z(p.liked).done());
    }

    public static void onLikes(long id, int likes, boolean mine) {
        Post p = find(id);
        if (p != null) {
            p.likes = likes;
            p.liked = mine;
        }
    }

    public static void delete(Post p) {
        ThePhoneMod.relay.send((byte)62, Proto.w().l(p.id).done());
    }

    public static void onDeleted(long id) {
        feed.removeIf(p -> p.id == id);
        Playing pl;
        synchronized (players) {
            pl = players.remove(id);
        }

        if (pl != null) {
            pl.release();
        }
    }

    public static Playing player(long id) {
        boolean ask = false;
        int from = 0;
        long now = System.currentTimeMillis();
        Playing p;
        synchronized (players) {
            p = players.get(id);
            if (p == null) {
                p = new Playing(id);
                players.put(id, p);
                Post post = find(id);
                if (post != null) {
                    post.views++;
                }

                ask = true;
            } else if (!p.ready() && p.file == null && !p.failed && ThePhoneMod.relay.online() && now - Math.max(p.lastPart, p.askedAt) > (p.parts ? 4000 : 10000)) {
                ask = true;
                from = p.received;
            }

            if (ask) {
                p.askedAt = now;
            }
        }

        if (ask) {
            ThePhoneMod.relay.send((byte)60, from > 0 ? Proto.w().l(id).i(from).done() : Proto.w().l(id).done());
        }

        return p;
    }

    private static Playing playing(long id) {
        synchronized (players) {
            for (Entry<Long, Playing> e : players.entrySet()) {
                if (e.getKey() == id) {
                    return e.getValue();
                }
            }

            return null;
        }
    }

    public static void onVideo(long id, byte[] mp4, byte[] soundBytes) {
        Playing p = playing(id);
        if (p != null) {
            p.lastPart = System.currentTimeMillis();
            if (mp4.length == 0) {
                p.failed = true;
            } else {
                start(p, mp4, soundBytes);
            }
        }
    }

    public static void onVideoPart(Proto.Reader r) throws IOException {
        long id = r.l();
        int total = r.i();
        int snd = r.i();
        int off = r.i();
        byte[] b = r.b();
        Playing p = playing(id);
        if (p != null && !p.ready() && p.file == null) {
            if (total > 0 && total <= Math.max(6500000, hdMaxBytes) && snd >= 0 && snd < total && off >= 0 && b.length <= total - off) {
                byte[] whole;
                synchronized (p) {
                    if (p.buf == null || p.buf.length != total) {
                        p.buf = new byte[total];
                        p.received = 0;
                    }

                    p.parts = true;
                    p.total = total;
                    p.soundBytes = snd;
                    p.lastPart = System.currentTimeMillis();
                    if (off > p.received) {
                        return;
                    }

                    System.arraycopy(b, 0, p.buf, off, b.length);
                    p.received = Math.max(p.received, off + b.length);
                    if (p.received < total) {
                        return;
                    }

                    whole = p.buf;
                    p.buf = null;
                }

                byte[] sound = Arrays.copyOfRange(whole, total - snd, total);
                start(p, snd == 0 ? whole : Arrays.copyOf(whole, total - snd), sound);
            } else {
                p.failed = true;
            }
        }
    }

    private static void start(Playing target, byte[] mp4, byte[] soundBytes) {
        work.execute(() -> {
            try {
                if (soundBytes.length > 0) {
                    try {
                        target.sound = Sound.decode(soundBytes, true);
                    } catch (Exception e) {
                        ThePhoneMod.LOG.info("The Phone Mod: a Mine video's sound couldn't be read: {}", e.toString());
                    }
                }

                String bad = Mp4Check.problem(mp4, HD_W, HD_H);
                if (bad != null) {
                    throw new IOException(bad);
                }

                boolean hd = mp4.length > 6500000 || Mp4Check.problem(mp4, 720, 1280) != null;
                if (hd) {
                    HdVideo.prepare();
                }

                if (HdVideo.kit() == null && !(hd && HdVideo.status() != null)) {
                    target.stream = VideoStream.open(mp4);
                } else {
                    Path f = Files.createTempFile(folder(), "mine", ".mp4");
                    Files.write(f, mp4);
                    target.arrived(f);
                }
            } catch (Exception e) {
                ThePhoneMod.LOG.info("The Phone Mod: couldn't play a Mine video: {}", e.toString());
                target.failed = true;
            }
        });
    }

    private static Path folder() throws IOException {
        Path dir = HdVideo.folder().resolve("mine");
        Files.createDirectories(dir);
        if (!swept) {
            swept = true;
            try (DirectoryStream<Path> old = Files.newDirectoryStream(dir, "mine*.mp4")) {
                for (Path p : old) {
                    if (System.currentTimeMillis() - Files.getLastModifiedTime(p).toMillis() > 86_400_000L) {
                        Files.deleteIfExists(p);
                    }
                }
            }
        }

        return dir;
    }

    public static void clipOf(Playing pl, Consumer<Clip> done, Consumer<String> failed) {
        clipOf(pl, false, done, failed);
    }

    public static void saveOf(Playing pl, Consumer<Path> done, Consumer<String> failed) {
        byte[] mp4 = pl.mp4();
        Sound snd = pl.sound;
        if (pl.film != null) {
            ChatVideos.saveFilm(pl.file, snd == null ? null : snd.pcm, done, failed);
        } else if (mp4 == null) {
            clipOf(pl, false, c -> ChatVideos.saveMp4(c, c.sound == null ? null : c.sound.pcm, null, done, failed), failed);
        } else {
            ChatVideos.saveRemux(mp4, snd == null ? null : snd.pcm, done, failed);
        }
    }

    public static void clipOf(Playing pl, boolean small, Consumer<Clip> done, Consumer<String> failed) {
        List<int[]> f = pl.frames;
        Sound snd = pl.sound;
        if (f != null) {
            Clip c = new Clip(f, pl.listW, pl.listH, pl.listFps);
            c.sound = snd;
            done.accept(c);
        } else if (pl.film != null) {
            exports.execute(() -> {
                try {
                    Clip c = Clip.fromFilm(pl.file, small ? Clip.SMALL : Clip.BIG, pc -> {
                    });
                    c.sound = snd;
                    c.hd = null;
                    Minecraft.getInstance().execute(() -> done.accept(c));
                } catch (Exception e) {
                    Minecraft.getInstance().execute(() -> failed.accept("Couldn't read that video"));
                }
            });
        } else {
            byte[] mp4 = pl.mp4();
            if (mp4 == null) {
                failed.accept("Still loading...");
            } else {
                int w = pl.videoWidth();
                int h = pl.videoHeight();
                int fps = pl.fps();
                exports.execute(
                    () -> {
                        try {
                            String bad = Mp4Check.problem(mp4, HD_W, HD_H);
                            if (bad != null) {
                                throw new IOException(bad);
                            }

                            Clip.Spec spec = small || w <= 144 && fps <= 12
                                ? Clip.SMALL
                                : new Clip.Spec(Math.min(w, 288), Math.min(h, 512), Math.min(fps, 30), 61, 6000000);
                            Clip c = Clip.fromBytes(mp4, spec);
                            c.sound = snd;
                            Minecraft.getInstance().execute(() -> done.accept(c));
                        } catch (Exception e) {
                            Minecraft.getInstance().execute(() -> failed.accept("Couldn't read that video"));
                        }
                    }
                );
            }
        }
    }

    public static boolean canCancel() {
        Upload u = upload;
        return encoding || u != null && u.sending;
    }

    public static void cancelPost() {
        Upload u = upload;
        if (encoding) {
            cancelEncode = true;
        }

        if (u != null && u.sending) {
            u.cancel();
            ThePhoneMod.relay.send((byte)-19, Proto.w().l(u.id).done());
        }

        posting = "";
        postError = "";
        encodePercent = -1;
        uploadPercent = -1;
    }

    public static void onUploadAck(long id, int received) {
        Upload u = upload;
        if (u != null && u.id == id) {
            u.ack(received);
        }
    }

    public static void post(Clip clip, Clip.Edit edit, String cap) {
        post(clip, edit, cap, true);
    }

    public static void post(Clip clip, Clip.Edit edit, String cap, boolean withSound) {
        if (!ThePhoneMod.relay.online()) {
            postError = ThePhoneMod.noService();
        } else {
            posting = "Making your video...";
            postError = "";
            encodePercent = -1;
            uploadPercent = -1;
            cancelEncode = false;
            encoding = true;
            boolean soundOk = withSound && clip.sound != null && Google.soundsOffered;
            posts.execute(() -> {
                try {
                    Clip.Edit part = clip.shortened(edit);
                    if (hdMaxBytes > 0 && clip.hd != null && Files.exists(clip.hd) && HdVideo.kit() != null) {
                        postHd(clip, part, soundOk ? clip.soundFor(part) : null, cap);
                        return;
                    }

                    Clip rendered = clip.rendered(part);
                    Sound edited = soundOk ? clip.soundFor(part) : null;
                    if (edited != null && edited.events.size() > 3000) {
                        edited.events.subList(3000, edited.events.size()).clear();
                    }

                    if (bigOffered()) {
                        postBig(rendered, edited, cap);
                    } else {
                        postSmall(rendered, edited, cap);
                    }
                } catch (Mp4.Cancelled c) {
                    encoding = false;
                } catch (Exception e) {
                    encoding = false;
                    ThePhoneMod.LOG.warn("The Phone Mod: couldn't make a Mine video", e);
                    finishPosting("Couldn't make the video");
                }
            });
        }
    }

    private static void postSmall(Clip rendered, Sound edited, String cap) throws Exception {
        Clip small = rendered.withSound(edited).toSpec(Clip.SMALL);
        long t0 = System.currentTimeMillis();
        byte[] mp4 = Mp4.encode(small, 0, 1, null, (d, t) -> !cancelEncode);
        lastEncodeMs = System.currentTimeMillis() - t0;
        lastEncodeBytes = mp4.length;
        encoding = false;
        if (!cancelEncode) {
            byte[] sound = new byte[0];
            if (small.sound != null && !small.sound.empty()) {
                sound = small.sound.encodeFitting(250000);
            }

            if (sound.length > 250000) {
                sound = new byte[0];
            }

            lastSoundBytes = sound.length;
            lastPostKind = "small " + small.w + "x" + small.h + " " + small.frames.size() + " frames";
            byte[] snd = sound;
            if (mp4.length > 900000) {
                finishPosting("That video is too detailed to post. Try trimming it shorter.");
            } else {
                Minecraft.getInstance().execute(() -> {
                    posting = "Checking and posting...";
                    ThePhoneMod.relay.send((byte)58, snd.length > 0 ? Proto.w().s(cap).b(mp4).b(snd).done() : Proto.w().s(cap).b(mp4).done());
                });
            }
        }
    }

    private static byte[] soundBytes(Sound edited) throws Exception {
        byte[] sound = edited == null || edited.empty() ? new byte[0] : edited.encodeFitting(600000);
        if (sound.length > 600000) {
            sound = new byte[0];
        }

        lastSoundBytes = sound.length;
        return sound;
    }

    private static boolean preparing(int percent) {
        encodePercent = percent;
        if (!cancelEncode) {
            posting = "Preparing " + percent + "%";
        }

        return !cancelEncode;
    }

    private static void postHd(Clip clip, Clip.Edit part, Sound edited, String cap) throws Exception {
        if (edited != null && edited.events.size() > 3000) {
            edited.events.subList(3000, edited.events.size()).clear();
        }

        byte[] sound = soundBytes(edited);
        int most = hdMaxBytes - sound.length;
        long t0 = System.currentTimeMillis();
        Path f = Files.createTempFile(folder(), "mine", ".mp4");
        try {
            preparing(0);
            ChatVideos.Redrawn made = null;
            long bits = (long)(most * 8L * 0.93 / Math.max(1.0F, part.seconds(clip.fps)));
            for (int i = 0; i < 3; i++) {
                made = ChatVideos.forMine(clip, part, f, bits, Mine::preparing);
                long size = Files.size(f);
                if (size <= most) {
                    break;
                }

                bits = (long)(Math.min(bits, made.bits()) * 0.9 * most / size);
            }

            if (Files.size(f) > most) {
                throw new IOException("still too big");
            }

            byte[] mp4 = Files.readAllBytes(f);
            lastEncodeMs = System.currentTimeMillis() - t0;
            lastEncodeBytes = mp4.length;
            lastPostKind = "hd " + made.w() + "x" + made.h() + "@" + made.fps() + " " + made.frames() + " frames";
            encodePercent = -1;
            encoding = false;
            if (!cancelEncode) {
                upload(mp4, sound, cap, (int)Math.ceil((double)made.frames() / made.fps()), made.w(), made.h());
            }
        } finally {
            Files.deleteIfExists(f);
        }
    }

    private static void postBig(Clip rendered, Sound edited, String cap) throws Exception {
        byte[] sound = soundBytes(edited);
        Clip c = rendered.toSpec(
            Clip.BIG.w() >= rendered.w
                ? new Clip.Spec(rendered.w, rendered.h, Math.min(rendered.fps, Clip.BIG.fps()), Clip.BIG.maxSeconds(), Clip.BIG.maxBytes())
                : Clip.BIG
        );
        int max = c.big() ? Math.min(6000000, bigMaxBytes) - sound.length : 855000;
        lastPostKind = "big " + c.w + "x" + c.h + "@" + c.fps + " " + c.frames.size() + " frames";
        long t0 = System.currentTimeMillis();
        posting = "Preparing 0%";
        byte[] mp4 = Mp4.encodeTarget(c, max, (d, t) -> preparing((int)(d * 100L / Math.max(1, t))));
        lastEncodeMs = System.currentTimeMillis() - t0;
        lastEncodeBytes = mp4.length;
        encodePercent = -1;
        encoding = false;
        if (!cancelEncode) {
            upload(mp4, sound, cap, (int)Math.ceil(c.seconds()), c.w, c.h);
        }
    }

    private static void upload(byte[] mp4, byte[] sound, String cap, int seconds, int w, int h) {
        byte[] data = new byte[mp4.length + sound.length];
        System.arraycopy(mp4, 0, data, 0, mp4.length);
        System.arraycopy(sound, 0, data, mp4.length, sound.length);
        Upload u = new Upload(new Random().nextLong() & Long.MAX_VALUE, data);
        upload = u;
        u.sending = true;
        uploadChunks = 0;
        maxInFlight = 0;

        try {
            try {
                long u0 = System.currentTimeMillis();
                uploadPercent = 0;
                posting = "Uploading 0%";
                ThePhoneMod.relay
                    .send((byte)-16, Proto.w().l(u.id).s(cap).i(data.length).i(sound.length).i(seconds).i(w).i(h).done());
                if (!u.await(() -> u.acked >= 0, 20000L)) {
                    uploadFailed(u, "The relay didn't take the video. Try again.");
                    return;
                }

                int sent = 0;

                while (sent < data.length) {
                    int window = (ThePhoneMod.calls.state() != CallManager.State.NONE ? 1 : 4) * 65536;
                    int at = sent;
                    if (!u.await(() -> at - u.acked < window, 30000L)) {
                        uploadFailed(u, "The upload stalled. Try posting again.");
                        return;
                    }

                    int len = Math.min(65536, data.length - sent);
                    ThePhoneMod.relay.send((byte)-17, Proto.w().l(u.id).i(sent).b(Arrays.copyOfRange(data, sent, sent + len)).done());
                    sent += len;
                    uploadChunks++;
                    maxInFlight = Math.max(maxInFlight, sent - Math.max(0, u.acked));
                    int pc = (int)(Math.max(0, u.acked) * 100L / data.length);
                    uploadPercent = pc;
                    if (!u.cancelled) {
                        posting = "Uploading " + pc + "%";
                    }
                }

                if (!u.await(() -> u.acked >= data.length, 60000L)) {
                    uploadFailed(u, "The upload stalled. Try posting again.");
                    return;
                }

                uploadPercent = 100;
                lastUploadMs = System.currentTimeMillis() - u0;
                u.sending = false;
                ThePhoneMod.relay.send((byte)-18, Proto.w().l(u.id).done());
                posting = "Checking and posting...";
            } catch (InterruptedException e) {
                uploadFailed(u, "The upload stopped.");
            }
        } finally {
            u.sending = false;
            if (upload == u) {
                upload = null;
            }
        }
    }

    private static void uploadFailed(Upload u, String why) {
        uploadPercent = -1;
        if (!u.cancelled) {
            String msg = u.failure != null
                ? u.failure
                : (!ThePhoneMod.relay.online() ? "Lost the connection to the relay while uploading. Try posting again." : why);
            if (u.failure == null && ThePhoneMod.relay.online()) {
                ThePhoneMod.relay.send((byte)-19, Proto.w().l(u.id).done());
            }

            finishPosting(msg);
        }
    }

    private static void finishPosting(String err) {
        Minecraft.getInstance().execute(() -> {
            posting = "";
            postError = err;
        });
    }

    public static void onPosted(long id) {
        posting = "";
        postError = "";
        uploadPercent = -1;
        lastPosted = id;
        dev.thephonemod.games.Rewards.count("mine_posts");
        feedAuthor = Proto.NO_ONE;
        refresh();
        ThePhoneMod.ui().onMinePosted(id);
    }

    public static boolean onError(String msg) {
        Upload u = upload;
        if (u != null) {
            u.fail(msg);
        }

        if (posting.isEmpty()) {
            return false;
        }

        posting = "";
        postError = msg;
        uploadPercent = -1;
        ThePhoneMod.ui().toast(msg);
        return true;
    }

    public static final class Playing {
        public final long id;
        public final Images.LiveTexture texture;
        volatile List<int[]> frames;
        volatile int listW = 144;
        volatile int listH = 256;
        volatile int listFps = 12;
        volatile VideoStream stream;
        public volatile Sound sound;
        public volatile boolean failed;
        volatile byte[] buf;
        volatile int total;
        volatile int soundBytes;
        volatile int received;
        volatile long lastPart;
        volatile long askedAt;
        volatile boolean parts;
        private volatile long shown = -1L;
        private long startedAt;
        volatile Path file;
        volatile VideoKit.Film film;
        private volatile boolean opening;
        private volatile boolean reading;
        private boolean closed;

        Playing(long id) {
            this.id = id;
            this.texture = new Images.LiveTexture("mine/v" + id, true);
        }

        void release() {
            VideoStream st = this.stream;
            if (st != null) {
                st.stop();
            }

            this.texture.clear();
            this.closed = true;
            films.execute(() -> {
                try {
                    if (this.film != null) {
                        this.film.close();
                    }

                    if (this.file != null) {
                        Files.deleteIfExists(this.file);
                    }
                } catch (IOException ignored) {
                }
            });
        }

        void arrived(Path f) {
            this.file = f;
            films.execute(() -> {
                if (this.closed) {
                    try {
                        Files.deleteIfExists(f);
                    } catch (IOException ignored) {
                    }
                }
            });
        }

        private void open() {
            if (this.opening || HdVideo.kit() == null && HdVideo.status() != null) {
                return;
            }

            this.opening = true;
            films.execute(() -> {
                try {
                    if (this.closed) {
                        return;
                    }

                    VideoKit kit = HdVideo.kit();
                    if (kit != null) {
                        this.film = kit.open(this.file);
                    } else {
                        this.stream = VideoStream.open(Files.readAllBytes(this.file));
                    }
                } catch (Exception e) {
                    ThePhoneMod.LOG.info("The Phone Mod: couldn't play a Mine video: {}", e.toString());
                    this.failed = true;
                }
            });
        }

        private void read(VideoKit.Film f, long at) {
            this.reading = true;
            films.execute(() -> {
                try {
                    if (!this.closed) {
                        int h = Math.min(f.height(), Math.max(480, Minecraft.getInstance().getWindow().getHeight())) & ~1;
                        int w = Math.max(16, f.width() * h / f.height()) & ~1;
                        ByteBuffer px = this.texture.room(w, h);
                        f.read((int)(at % f.frames()), px, w, h);
                        this.texture.showRaw(px, w, h);
                        this.shown = at;
                    }
                } catch (IOException | RuntimeException e) {
                    this.failed = true;
                } finally {
                    this.reading = false;
                }
            });
        }

        public String waiting() {
            return this.file != null && this.film == null && this.stream == null ? HdVideo.status() : null;
        }

        public int fps() {
            VideoStream st = this.stream;
            VideoKit.Film m = this.film;
            return m != null ? m.fps() : st != null ? st.fps : this.listFps;
        }

        public int count() {
            VideoStream st = this.stream;
            VideoKit.Film m = this.film;
            if (m != null) {
                return m.frames();
            }

            if (st != null) {
                return st.count;
            }

            List<int[]> f = this.frames;
            return f == null ? 0 : f.size();
        }

        public int videoWidth() {
            VideoStream st = this.stream;
            VideoKit.Film m = this.film;
            return m != null ? m.width() : st != null ? st.w : this.listW;
        }

        public int videoHeight() {
            VideoStream st = this.stream;
            VideoKit.Film m = this.film;
            return m != null ? m.height() : st != null ? st.h : this.listH;
        }

        public boolean prepare(boolean paused) {
            VideoStream st = this.stream;
            List<int[]> f = this.frames;
            VideoKit.Film m = this.film;
            if (this.file != null && m == null && st == null && !this.failed) {
                this.open();
            }

            if (m != null || st != null || f != null && !f.isEmpty()) {
                if (st != null && st.failed && this.shown < 0L) {
                    this.failed = true;
                    return false;
                }

                int fps = this.fps();
                long now = System.currentTimeMillis();
                if (this.startedAt == 0L) {
                    this.startedAt = now;
                }

                if (paused) {
                    this.startedAt = now - Math.max(0L, this.shown) * 1000L / fps;
                }

                long want = (now - this.startedAt) * fps / 1000L;
                if (m != null) {
                    if (this.shown < 0L) {
                        this.startedAt = now;
                        want = 0L;
                    }

                    if (want != this.shown && !this.reading) {
                        this.read(m, want);
                    }
                } else if (st != null) {
                    VideoStream.Frame fr = st.take(want);
                    if (fr != null) {
                        this.shown = fr.seq();
                        this.texture.setArgb(fr.px(), st.w, st.h);
                    } else if (!paused && want > this.shown + 1L) {
                        this.startedAt = now - (this.shown + 1L) * 1000L / fps;
                    }
                } else {
                    long i = want % f.size();
                    if (i != this.shown) {
                        this.shown = i;
                        this.texture.setArgb(f.get((int)i), this.listW, this.listH);
                    }
                }

                int cnt = this.count();
                Sound snd = this.sound;
                if (snd != null && !Config.mineMuted && cnt > 0 && this.shown >= 0L) {
                    long len = cnt * 1000L / fps;
                    SoundPlayer.drive(
                        this,
                        snd,
                        paused ? Math.max(0L, this.shown) % cnt * 1000L / fps : (now - this.startedAt) % len,
                        len,
                        !paused,
                        MediaVolume.level()
                    );
                }

                return this.shown >= 0L && this.texture.prepare();
            } else {
                return false;
            }
        }

        public boolean ready() {
            return this.frames != null || this.stream != null || this.film != null;
        }

        public List<int[]> frames() {
            return this.frames;
        }

        public byte[] mp4() {
            VideoStream st = this.stream;
            return st == null ? null : st.mp4;
        }

        public float progress() {
            int cnt = this.count();
            return cnt <= 0 ? 0.0F : (float)(Math.max(0L, this.shown) % cnt) / cnt;
        }

        public float download() {
            int t = this.total;
            return t <= 0 ? -1.0F : (float)this.received / t;
        }

        public boolean big() {
            return this.parts;
        }
    }

    public static final class Post {
        public final long id;
        public final UUID author;
        public final String name;
        public final String caption;
        public final long time;
        public int likes;
        public int views;
        public boolean liked;
        final byte[] thumbJpeg;
        Images.LiveTexture thumb;

        Post(long id, UUID author, String name, String cap, long time, int likes, boolean liked, int views, byte[] thumb) {
            this.id = id;
            this.author = author;
            this.name = name;
            this.caption = cap;
            this.time = time;
            this.likes = likes;
            this.liked = liked;
            this.views = views;
            this.thumbJpeg = thumb;
        }
    }

    static final class Upload {
        final long id;
        final byte[] data;
        volatile int acked = -1;
        volatile String failure;
        volatile boolean cancelled;
        volatile boolean sending;

        Upload(long id, byte[] dat) {
            this.id = id;
            this.data = dat;
        }

        synchronized void ack(int n) {
            this.acked = Math.max(this.acked, n);
            this.notifyAll();
        }

        synchronized void fail(String why) {
            if (this.failure == null) {
                this.failure = why;
            }

            this.notifyAll();
        }

        synchronized void cancel() {
            this.cancelled = true;
            this.notifyAll();
        }

        boolean stopped() {
            return this.cancelled || this.failure != null || !ThePhoneMod.relay.online();
        }

        synchronized boolean await(BooleanSupplier until, long ms) throws InterruptedException {
            long end = System.currentTimeMillis() + ms;

            while (!until.getAsBoolean() && !this.stopped()) {
                long left = end - System.currentTimeMillis();
                if (left <= 0L) {
                    return false;
                }

                this.wait(Math.min(left, 250L));
            }

            return until.getAsBoolean() && !this.stopped();
        }
    }
}
