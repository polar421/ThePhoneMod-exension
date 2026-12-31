package dev.thephonemod.relay;

import dev.thephonemod.proto.Mp4Check;
import dev.thephonemod.proto.Proto;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import javax.imageio.ImageIO;
import org.jcodec.api.FrameGrab;
import org.jcodec.common.DemuxerTrackMeta;
import org.jcodec.common.io.ByteBufferSeekableByteChannel;
import org.jcodec.common.model.Picture;
import org.jcodec.scale.AWTUtil;

abstract class RelayMine extends RelayLive {
    static final int MAX_VIDEOS = 600;
    static final int MAX_PER_AUTHOR = 40;
    static final int MAX_UPLOADS = 6;
    static final int MAX_SENDERS = 64;
    static final long UPLOAD_IDLE_MS = 120000L;
    static final long SEND_BACKLOG = 262144L;
    static final int BIG_BYTES = 6500000;
    static final int HD_BYTES = 40000000;
    static final int HD_W = 1080;
    static final int HD_H = 1920;
    private final List<MineVideo> mine = new ArrayList<>();
    private boolean mineLoaded;
    private final Map<UUID, RelayCore.RateLimit> minePosts = new ConcurrentHashMap<>();
    private final ExecutorService mineChecks = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "The Phone Mod Mine checks");
        t.setDaemon(true);
        return t;
    });
    private final Map<RelayCore.Session, Upload> uploads = new ConcurrentHashMap<>();
    private final AtomicInteger mineSenders = new AtomicInteger();
    private final AtomicLong mineSendTokens = new AtomicLong();

    RelayMine(int port, boolean onlineMode, Path dataFile, Path keyFile, int historyDays, Path updatesDir) {
        super(port, onlineMode, dataFile, keyFile, historyDays, updatesDir);
    }

    private Path mineDir() {
        return this.dataFile.toAbsolutePath().resolveSibling("phonelink-mine");
    }

    private synchronized void loadMine() {
        if (!this.mineLoaded) {
            this.mineLoaded = true;
            this.readIndex(this.mineDir().resolve("index.txt"), false, false);
            this.readIndex(this.mineDir().resolve("index-big.txt"), true, false);
            this.readIndex(this.mineDir().resolve("index-hd.txt"), true, true);
            this.dropUnfinished();
            this.mine.sort(Comparator.comparingLong(vx -> vx.id));

            for (MineVideo v : this.mine) {
                v.bytes = this.filesSize(v.id);
            }

            if (this.trimMine()) {
                this.saveMine();
            }
        }
    }

    private void readIndex(Path f, boolean big, boolean hd) {
        try {
            if (!Files.exists(f)) {
                return;
            }

            for (String line : Files.readAllLines(f, StandardCharsets.UTF_8)) {
                String[] p = line.split("\t", -1);
                if (p.length >= 6) {
                    try {
                        MineVideo v = new MineVideo(
                            Long.parseLong(p[0]), UUID.fromString(p[1]), Long.parseLong(p[2]), new String(Base64.getDecoder().decode(p[5]), StandardCharsets.UTF_8)
                        );
                        v.views = Integer.parseInt(p[3]);

                        for (String u : p[4].split(",")) {
                            if (!u.isEmpty()) {
                                v.likes.add(UUID.fromString(u));
                            }
                        }

                        v.big = big;
                        v.hd = hd;
                        if (this.findMine(v.id) == null) {
                            this.mine.add(v);
                        }
                    } catch (RuntimeException bad) {
                        log("Skipped a bad line in " + f.getFileName());
                    }
                }
            }
        } catch (Exception e) {
            log("Couldn't read Mine's video list " + f.getFileName() + ": " + e.getMessage());
        }
    }

    private long filesSize(long id) {
        long n = 0L;

        for (String ext : new String[]{".mp4", ".jpg", ".snd"}) {
            try {
                Path f = this.mineDir().resolve(id + ext);
                if (Files.exists(f)) {
                    n += Files.size(f);
                }
            } catch (IOException var10) {
            }
        }

        return n;
    }

    private static String line(MineVideo v) {
        StringBuilder likes = new StringBuilder();

        for (UUID u : v.likes) {
            likes.append(likes.isEmpty() ? "" : ",").append(u);
        }

        return v.id
            + "\t"
            + v.author
            + "\t"
            + v.time
            + "\t"
            + v.views
            + "\t"
            + likes
            + "\t"
            + Base64.getEncoder().encodeToString(v.caption.getBytes(StandardCharsets.UTF_8))
            + "\n";
    }

    private synchronized void saveMine() {
        StringBuilder small = new StringBuilder();
        StringBuilder big = new StringBuilder();
        StringBuilder hd = new StringBuilder();

        for (MineVideo v : this.mine) {
            (v.hd ? hd : v.big ? big : small).append(line(v));
        }

        try {
            Files.createDirectories(this.mineDir());
            this.writeIndex("index.txt", small.toString());
            if (big.length() > 0 || Files.exists(this.mineDir().resolve("index-big.txt"))) {
                this.writeIndex("index-big.txt", big.toString());
            }

            if (hd.length() > 0 || Files.exists(this.mineDir().resolve("index-hd.txt"))) {
                this.writeIndex("index-hd.txt", hd.toString());
            }
        } catch (IOException e) {
            log("Couldn't save Mine's video list: " + e.getMessage());
        }
    }

    private void writeIndex(String name, String text) throws IOException {
        Path tmp = this.mineDir().resolve(name + ".tmp");
        Files.writeString(tmp, text, StandardCharsets.UTF_8);
        Files.move(tmp, this.mineDir().resolve(name), StandardCopyOption.REPLACE_EXISTING);
    }

    synchronized long mineStorageUsed() {
        long n = 0L;

        for (MineVideo v : this.mine) {
            n += v.bytes;
        }

        return n;
    }

    private boolean trimMine() {
        boolean changed;
        for (changed = false; this.mine.size() > 600; changed = true) {
            this.dropFiles(this.mine.remove(0).id);
        }

        long used = this.mineStorageUsed();

        for (long budget = this.mineStorageBytes; used > budget && this.mine.size() > 1; changed = true) {
            MineVideo old = this.oldest();
            this.mine.remove(old);
            used -= old.bytes;
            this.dropFiles(old.id);
            log("Mine storage is over " + (budget >> 20) + " MB; removed the oldest video " + old.id);
        }

        return changed;
    }

    // HD videos take the most room, so they go before the small ones do
    private MineVideo oldest() {
        for (MineVideo v : this.mine.subList(0, this.mine.size() - 1)) {
            if (v.hd) {
                return v;
            }
        }

        return this.mine.get(0);
    }

    private MineVideo findMine(long id) {
        for (MineVideo v : this.mine) {
            if (v.id == id) {
                return v;
            }
        }

        return null;
    }

    private void dropFiles(long id) {
        try {
            Files.deleteIfExists(this.mineDir().resolve(id + ".mp4"));
            Files.deleteIfExists(this.mineDir().resolve(id + ".jpg"));
            Files.deleteIfExists(this.mineDir().resolve(id + ".snd"));
        } catch (IOException var4) {
        }
    }

    private void dropUnfinished() {
        try (DirectoryStream<Path> left = Files.newDirectoryStream(this.mineDir(), "upload-*.tmp")) {
            for (Path p : left) {
                Files.deleteIfExists(p);
            }
        } catch (IOException e) {
        }
    }

    static boolean looksLikeSound(byte[] b) {
        return b.length >= 11 && b.length <= 250000 && b[0] == 80 && b[1] == 83 && b[2] == 1;
    }

    void minePost(RelayCore.Session s, String caption, byte[] mp4, byte[] sound) {
        this.loadMine();
        if (sound.length > 0 && !looksLikeSound(sound)) {
            this.error(s, "That video's sound couldn't be read.");
        } else {
            String cap = this.filtered(RelaySocial.clean(caption, 150, false));
            if (mp4.length == 0 || mp4.length > 900000) {
                this.error(s, "That video is too big for Mine.");
            } else if (!this.minePosts.computeIfAbsent(s.id, k -> new RelayCore.RateLimit(0.016666666666666666, 3.0)).take(1.0)) {
                this.error(s, "You're posting too fast. Try again in a minute.");
            } else {
                this.mineChecks.execute(() -> this.checkAndStore(s, cap, mp4, null, sound, false));
            }
        }
    }

    private void checkAndStore(RelayCore.Session s, String cap, byte[] mp4, Path file, byte[] sound, boolean bigLimits) {
        byte[] thumb;
        Checked c;
        try {
            c = needsHd(mp4) ? checkHd(mp4) : check(mp4, bigLimits);
            if (c.problem != null) {
                this.error(s, c.problem);
                return;
            }

            for (byte[] frame : c.samples) {
                if (this.photoBlocked(s, frame, "Mine video") != null) {
                    this.error(s, "That video was blocked by the relay's safety check.");
                    return;
                }
            }

            thumb = c.samples.get(0);
        } catch (Exception e) {
            this.error(s, "The relay couldn't read that video.");
            return;
        }

        boolean hd = c.hd;
        boolean big = hd || mp4.length > 900000 || sound.length > 250000 || c.seconds > 21.0 || c.frames > 1260;
        MineVideo v;
        synchronized (this) {
            long id = Math.max(System.currentTimeMillis(), this.mine.isEmpty() ? 0L : this.mine.get(this.mine.size() - 1).id + 1L);
            v = new MineVideo(id, s.id, System.currentTimeMillis(), cap);
            v.big = big;
            v.hd = hd;

            try {
                Files.createDirectories(this.mineDir());
                if (file == null) {
                    Files.write(this.mineDir().resolve(id + ".mp4"), mp4);
                } else {
                    Files.move(file, this.mineDir().resolve(id + ".mp4"));
                }


                Files.write(this.mineDir().resolve(id + ".jpg"), thumb);
                if (sound.length > 0) {
                    Files.write(this.mineDir().resolve(id + ".snd"), sound);
                }
            } catch (IOException e) {
                this.dropFiles(id);
                this.error(s, "The relay couldn't save that video.");
                return;
            }

            v.bytes = (long)mp4.length + thumb.length + sound.length;
            this.mine.add(v);
            int theirs = 0;

            for (MineVideo m : this.mine) {
                if (m.author.equals(s.id)) {
                    theirs++;
                }
            }

            Iterator<MineVideo> it = this.mine.iterator();

            while (it.hasNext() && theirs > 40) {
                MineVideo old = it.next();
                if (old.author.equals(s.id)) {
                    it.remove();
                    this.dropFiles(old.id);
                    theirs--;
                }
            }

            this.trimMine();
            this.saveMine();
        }

        log(
            s.name
                + " posted a Mine video (id "
                + v.id
                + ", "
                + mp4.length / 1024
                + " KB, "
                + c.width
                + "x"
                + c.height
                + ", "
                + String.format(Locale.ROOT, "%.1f", c.seconds)
                + " s"
                + (hd ? ", HD: phones from before 1.4.0 don't see it" : big ? ", big: only newer phones see it" : "")
                + ")"
        );
        s.send((byte)122, Proto.w().l(v.id).done());
    }

    private void dropUpload(RelayCore.Session s, Upload u) {
        if (u != null && this.uploads.remove(s, u)) {
            u.drop();
        }
    }

    private void sweepUploads() {
        long now = System.currentTimeMillis();
        for (Map.Entry<RelayCore.Session, Upload> e : this.uploads.entrySet()) {
            if (e.getKey().closed || now - e.getValue().last > 120000L) {
                this.dropUpload(e.getKey(), e.getValue());
            }
        }
    }

    void mineUploadBegin(RelayCore.Session s, long uploadId, String caption, int total, int soundBytes, int seconds, int w, int h) {
        this.loadMine();
        this.sweepUploads();
        this.dropUpload(s, this.uploads.get(s));
        if (total <= 0 || total > (s.hdMine ? HD_BYTES : BIG_BYTES) || soundBytes < 0 || soundBytes > 600000 || soundBytes >= total) {
            this.error(s, "That video is too big for Mine.");
        } else if (seconds <= 61 && w > 0 && h > 0 && w <= (s.hdMine ? HD_W : 288) && h <= (s.hdMine ? HD_H : 512)) {
            if (this.uploads.size() >= 6) {
                this.error(s, "The relay is busy taking other videos. Try again in a minute.");
            } else if (!this.minePosts.computeIfAbsent(s.id, k -> new RelayCore.RateLimit(0.016666666666666666, 3.0)).take(1.0)) {
                this.error(s, "You're posting too fast. Try again in a minute.");
            } else {
                String cap = this.filtered(RelaySocial.clean(caption, 150, false));

                try {
                    Files.createDirectories(this.mineDir());
                    Path tmp = this.mineDir().resolve("upload-" + this.mineSendTokens.incrementAndGet() + ".tmp");
                    this.uploads.put(s, new Upload(uploadId, cap, total, soundBytes, tmp));
                    s.send((byte)-79, Proto.w().l(uploadId).i(0).done());
                } catch (IOException e) {
                    this.error(s, "The relay couldn't save that video.");
                }
            }
        } else {
            this.error(s, "Mine videos can be up to 60 seconds at " + (s.hdMine ? "1080x1920." : "288x512."));
        }
    }

    void mineUploadChunk(RelayCore.Session s, long uploadId, int offset, byte[] bytes) {
        Upload u = this.uploads.get(s);
        if (u != null && u.id == uploadId) {
            if (offset == u.received && bytes.length != 0 && bytes.length <= 262144 && bytes.length <= u.total - offset) {
                try {
                    u.add(bytes);
                    s.send((byte)-79, Proto.w().l(uploadId).i(u.received).done());
                } catch (IOException e) {
                    this.dropUpload(s, u);
                    this.error(s, "The relay couldn't save that video.");
                }
            } else {
                this.dropUpload(s, u);
                this.error(s, "The video didn't upload properly. Try posting it again.");
            }
        }
    }

    void mineUploadEnd(RelayCore.Session s, long uploadId) {
        Upload u = this.uploads.get(s);
        if (u != null && u.id == uploadId) {
            this.uploads.remove(s, u);
            byte[] sound = u.sound;
            if (u.received != u.total) {
                u.drop();
                this.error(s, "The video didn't upload properly. Try posting it again.");
            } else if (sound.length > 0 && (sound.length < 11 || sound[0] != 80 || sound[1] != 83 || sound[2] != 1)) {
                u.drop();
                this.error(s, "That video's sound couldn't be read.");
            } else {
                this.mineChecks.execute(() -> {
                    try {
                        u.out.close();
                        this.checkAndStore(s, u.caption, Files.readAllBytes(u.file), u.file, sound, true);
                    } catch (IOException e) {
                        this.error(s, "The relay couldn't save that video.");
                    } finally {
                        u.drop();
                    }
                });
            }
        }
    }

    void mineUploadCancel(RelayCore.Session s, long uploadId) {
        Upload u = this.uploads.get(s);
        if (u != null && u.id == uploadId) {
            this.dropUpload(s, u);
        }
    }

    @Override
    void onDisconnect(RelayCore.Session s) {
        super.onDisconnect(s);
        this.dropUpload(s, this.uploads.get(s));
        s.mineSending = 0L;
    }

    @Override
    String photoBlocked(RelayCore.Session from, byte[] image, String where) {
        boolean mp4 = image.length > 12
            && image[4] == 102
            && image[5] == 116
            && image[6] == 121
            && image[7] == 112
            && (where.equals("message") || where.equals("group message"));
        if (!mp4) {
            return super.photoBlocked(from, image, where);
        }

        if (!this.photoCheckOn()) {
            return null;
        }

        try {
            Checked c = check(image);
            if (c.problem != null) {
                return c.problem;
            }

            List<byte[]> s = c.samples;

            for (byte[] frame : new LinkedHashSet<>(List.of(s.get(0), s.get(s.size() / 2), s.get(s.size() - 1)))) {
                if (super.photoBlocked(from, frame, where + " video") != null) {
                    return "That video was blocked by the relay's safety check.";
                }
            }

            return null;
        } catch (Exception e) {
            return "The relay couldn't read that video.";
        }
    }

    private static Checked check(byte[] mp4) throws Exception {
        return check(mp4, false);
    }

    private static Checked check(byte[] mp4, boolean big) throws Exception {
        String bad = Mp4Check.problem(mp4, 720, 1280);
        if (bad != null) {
            return new Checked(bad.startsWith("video too large") ? "That video is too large." : "That video can't be posted.");
        }

        FrameGrab grab = FrameGrab.createFrameGrab(new ByteBufferSeekableByteChannel(ByteBuffer.wrap(mp4), mp4.length));
        DemuxerTrackMeta meta = grab.getVideoTrack().getMeta();
        double seconds = meta == null ? 0.0 : meta.getTotalDuration();
        int total = meta == null ? 0 : meta.getTotalFrames();
        int maxSeconds = big ? 61 : 21;
        int maxFrames = big ? 1830 : 1260;
        if (seconds > maxSeconds) {
            return new Checked("Mine videos can be up to " + (big ? 60 : 20) + " seconds.");
        }

        if (total > 0 && total <= maxFrames) {
            if (big && seconds > 0.0 && total / seconds > 31.0) {
                return new Checked("That video can't be posted.");
            }

            int every = Math.max(1, total / 6);
            List<byte[]> samples = new ArrayList<>();
            int i = 0;
            int w = 0;
            int h = 0;

            Picture p;
            while ((p = grab.getNativeFrame()) != null) {
                if (p.getWidth() <= 720 && p.getHeight() <= 1280) {
                    if (!big || p.getCroppedWidth() <= 288 && p.getCroppedHeight() <= 512) {
                        w = Math.max(w, p.getCroppedWidth());
                        h = Math.max(h, p.getCroppedHeight());
                        if (i % every == 0 || i == total - 1) {
                            BufferedImage img = AWTUtil.toBufferedImage(p);
                            ByteArrayOutputStream b = new ByteArrayOutputStream();
                            ImageIO.write(img, "jpg", b);
                            samples.add(b.toByteArray());
                        }

                        if (++i > maxFrames) {
                            return new Checked("That video can't be posted.");
                        }
                        continue;
                    }

                    return new Checked("That video is too large.");
                }

                return new Checked("That video is too large.");
            }

            return samples.isEmpty() ? new Checked("That video has no pictures.") : new Checked(null, samples, seconds, i, w, h, false);
        } else {
            return new Checked("That video can't be posted.");
        }
    }

    private static boolean needsHd(byte[] mp4) {
        return mp4.length > BIG_BYTES || Mp4Check.problem(mp4, 720, 1280) != null;
    }

    // looks at a few pictures only, reading a whole minute of 1080p would keep a small server busy for too long
    private static Checked checkHd(byte[] mp4) throws Exception {
        String bad = Mp4Check.problem(mp4, HD_W, HD_H);
        if (bad != null) {
            return new Checked(bad.startsWith("video too large") ? "That video is too large." : "That video can't be posted.");
        }

        FrameGrab grab = FrameGrab.createFrameGrab(new ByteBufferSeekableByteChannel(ByteBuffer.wrap(mp4), mp4.length));
        DemuxerTrackMeta meta = grab.getVideoTrack().getMeta();
        double seconds = meta.getTotalDuration();
        int total = meta.getTotalFrames();
        if (seconds > 61.0) {
            return new Checked("Mine videos can be up to 60 seconds.");
        }

        if (total <= 0 || total > 3660 || seconds <= 0.0 || total / seconds > 61.0) {
            return new Checked("That video can't be posted.");
        }

        List<byte[]> samples = new ArrayList<>();
        int w = 0;
        int h = 0;

        for (int i = 0; i < 6; i++) {
            grab.seekToFrameSloppy(i * (total - 1) / 5);
            Picture p = grab.getNativeFrame();
            if (p == null) {
                continue;
            }

            if (p.getWidth() > HD_W + 8 || p.getHeight() > HD_H + 8) {
                return new Checked("That video is too large.");
            }

            w = Math.max(w, p.getCroppedWidth());
            h = Math.max(h, p.getCroppedHeight());
            samples.add(smaller(AWTUtil.toBufferedImage(p)));
        }

        return samples.isEmpty() ? new Checked("That video has no pictures.") : new Checked(null, samples, seconds, total, w, h, true);
    }

    private static byte[] smaller(BufferedImage img) throws IOException {
        int h = Math.min(768, img.getHeight());
        int w = Math.max(1, img.getWidth() * h / img.getHeight());
        BufferedImage to = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = to.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(img, 0, 0, w, h, null);
        g.dispose();
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        ImageIO.write(to, "jpg", b);
        return b.toByteArray();
    }

    void mineFeed(RelayCore.Session s, long before, int max, UUID author) {
        this.loadMine();
        max = Math.max(1, Math.min(max, 20));
        List<MineVideo> page = new ArrayList<>();
        boolean more = false;
        Map<UUID, String> names = new HashMap<>();
        synchronized (this) {
            for (int i = this.mine.size() - 1; i >= 0; i--) {
                MineVideo v = this.mine.get(i);
                if ((before == 0L || v.id < before) && (!v.big || s.bigMine) && (!v.hd || s.hdMine) && this.authorShown(s.id, v.author, author) && !this.blockedEither(s.id, v.author)) {
                    if (page.size() == max) {
                        more = true;
                        break;
                    }

                    page.add(v);
                    names.put(v.author, this.idToName.getOrDefault(v.author, "?"));
                }
            }
        }

        Proto.Writer w = Proto.w().i(page.size());

        for (MineVideo v : page) {
            byte[] thumb;
            try {
                thumb = Files.readAllBytes(this.mineDir().resolve(v.id + ".jpg"));
            } catch (IOException e) {
                thumb = new byte[0];
            }

            synchronized (this) {
                w.l(v.id).u(v.author).s(names.get(v.author)).s(v.caption).l(v.time).i(v.likes.size()).z(v.likes.contains(s.id)).i(v.views).b(thumb);
            }
        }

        s.send((byte)118, w.z(more).done());
    }

    void mineGet(RelayCore.Session s, long id, int from) {
        this.loadMine();
        byte[] mp4 = new byte[0];
        byte[] sound = new byte[0];
        boolean sendBig = false;
        synchronized (this) {
            MineVideo v = this.findMine(id);
            if (v != null && !this.blockedEither(s.id, v.author) && (!v.big || s.bigMine) && (!v.hd || s.hdMine)) {
                if (v.big) {
                    sendBig = true;
                    if (from <= 0) {
                        v.views++;
                    }
                } else {
                    try {
                        mp4 = Files.readAllBytes(this.mineDir().resolve(id + ".mp4"));
                        Path snd = this.mineDir().resolve(id + ".snd");
                        if (Files.exists(snd)) {
                            sound = Files.readAllBytes(snd);
                        }

                        v.views++;
                    } catch (IOException var12) {
                    }
                }
            }
        }

        if (!sendBig || !this.sendBigVideo(s, id, Math.max(0, from))) {
            s.send((byte)119, Proto.w().l(id).b(mp4).b(sound).done());
        }
    }

    private boolean sendBigVideo(RelayCore.Session s, long id, int from) {
        if (this.mineSenders.incrementAndGet() > 64) {
            this.mineSenders.decrementAndGet();
            return false;
        } else {
            long token = this.mineSendTokens.incrementAndGet();
            s.mineSending = token;
            RelayCore.spawn("relay-mine-video", () -> {
                try {
                    try {
                        Path mp4 = this.mineDir().resolve(id + ".mp4");
                        Path sf = this.mineDir().resolve(id + ".snd");
                        byte[] snd = Files.exists(sf) ? Files.readAllBytes(sf) : new byte[0];

                        try (RandomAccessFile in = new RandomAccessFile(mp4.toFile(), "r")) {
                            int video = (int)in.length();
                            int total = video + snd.length;
                            int off = Math.min(from, total - 1) / 65536 * 65536;
                            in.seek(Math.min(off, video));

                            for (; off < total; off += 65536) {
                                while (!s.closed && s.mineSending == token && (s.outboxBytes.get() > SEND_BACKLOG || s.outbox.size() > 64)) {
                                    Thread.sleep(10L);
                                }

                                if (s.closed || s.mineSending != token) {
                                    return;
                                }

                                byte[] part = new byte[Math.min(total - off, 65536)];
                                int fromFile = Math.max(0, Math.min(part.length, video - off));
                                in.readFully(part, 0, fromFile);
                                if (fromFile < part.length) {
                                    System.arraycopy(snd, off + fromFile - video, part, fromFile, part.length - fromFile);
                                }

                                s.send((byte)-80, Proto.w().l(id).i(total).i(snd.length).i(off).b(part).done());
                            }
                        }

                        return;
                    } catch (IOException e) {
                        if (s.mineSending == token) {
                            s.send((byte)119, Proto.w().l(id).b(new byte[0]).b(new byte[0]).done());
                            return;
                        }
                    } catch (InterruptedException var18) {
                    }
                } finally {
                    this.mineSenders.decrementAndGet();
                }
            });
            return true;
        }
    }

    void mineLike(RelayCore.Session s, long id, boolean on) {
        this.loadMine();
        int n;
        boolean mineNow;
        synchronized (this) {
            MineVideo v = this.findMine(id);
            if (v == null || this.blockedEither(s.id, v.author)) {
                return;
            }

            if (on) {
                v.likes.add(s.id);
            } else {
                v.likes.remove(s.id);
            }

            n = v.likes.size();
            mineNow = v.likes.contains(s.id);
            this.saveMine();
        }

        s.send((byte)120, Proto.w().l(id).i(n).z(mineNow).done());
    }

    void mineDelete(RelayCore.Session s, long id) {
        this.loadMine();
        synchronized (this) {
            MineVideo v = this.findMine(id);
            if (v == null || s != null && !v.author.equals(s.id)) {
                return;
            }

            this.mine.remove(v);
            this.saveMine();
        }

        this.dropFiles(id);
        this.onMineDeleted(id);
        byte[] gone = Proto.w().l(id).done();

        for (RelayCore.Session o : this.online.values()) {
            o.send((byte)121, gone);
        }
    }

    int deleteMineBy(UUID author) {
        this.loadMine();
        List<Long> ids = new ArrayList<>();
        synchronized (this) {
            for (MineVideo v : this.mine) {
                if (v.author.equals(author)) {
                    ids.add(v.id);
                }
            }
        }

        for (long id : ids) {
            this.mineDelete(null, id);
        }

        return ids.size();
    }

    void mineCommand(String arg) {
        this.loadMine();
        if (arg.toLowerCase(Locale.ROOT).startsWith("delete ")) {
            try {
                long id = Long.parseLong(arg.substring(7).strip());
                boolean had;
                synchronized (this) {
                    had = this.findMine(id) != null;
                }

                this.mineDelete(null, id);
                log(had ? "Deleted Mine video " + id : "No Mine video " + id);
            } catch (NumberFormatException e) {
                log("Usage: mine delete <id>");
            }
        } else {
            synchronized (this) {
                int bigs = 0;

                for (MineVideo v : this.mine) {
                    if (v.big) {
                        bigs++;
                    }
                }

                log(
                    this.mine.size()
                        + " Mine videos ("
                        + bigs
                        + " big), "
                        + (this.mineStorageUsed() >> 20)
                        + " MB of "
                        + (this.mineStorageBytes >> 20)
                        + " MB"
                        + (this.mine.isEmpty() ? "" : "; newest:")
                );

                for (int i = this.mine.size() - 1; i >= Math.max(0, this.mine.size() - 10); i--) {
                    MineVideo v = this.mine.get(i);
                    log(
                        "  "
                            + v.id
                            + "  "
                            + this.idToName.getOrDefault(v.author, v.author.toString())
                            + ": \""
                            + v.caption
                            + "\" ("
                            + v.likes.size()
                            + " likes, "
                            + v.views
                            + " views, "
                            + v.bytes / 1024L
                            + " KB"
                            + (v.big ? ", big" : "")
                            + ")"
                    );
                }
            }
        }
    }

    void onMineDeleted(long id) {
    }

    synchronized UUID mineAuthor(long id) {
        this.loadMine();
        MineVideo v = this.findMine(id);
        return v == null ? null : v.author;
    }

    synchronized int mineCount(UUID author) {
        this.loadMine();
        int n = 0;

        for (MineVideo v : this.mine) {
            if (v.author.equals(author)) {
                n++;
            }
        }

        return n;
    }

    synchronized String mineCopy(long id, UUID author) {
        this.loadMine();
        MineVideo v = this.findMine(id);
        return v != null && v.author.equals(author) ? "Mine video " + id + " captioned \"" + v.caption + "\"" : null;
    }

    private record Checked(String problem, List<byte[]> samples, double seconds, int frames, int width, int height, boolean hd) {
        Checked(String problem) {
            this(problem, List.of(), 0.0, 0, 0, 0, false);
        }
    }

    static final class MineVideo {
        final long id;
        final UUID author;
        final long time;
        final String caption;
        final Set<UUID> likes = new LinkedHashSet<>();
        int views;
        boolean big;
        boolean hd;
        long bytes;

        MineVideo(long id, UUID author, long time, String caption) {
            this.id = id;
            this.author = author;
            this.time = time;
            this.caption = caption;
        }
    }

    static final class Upload {
        final long id;
        final String caption;
        final int total;
        final byte[] sound;
        final Path file;
        final OutputStream out;
        int received;
        long last = System.currentTimeMillis();

        Upload(long id, String caption, int total, int sound, Path file) throws IOException {
            this.id = id;
            this.caption = caption;
            this.total = total;
            this.sound = new byte[sound];
            this.file = file;
            this.out = Files.newOutputStream(file);
        }

        void add(byte[] b) throws IOException {
            int video = this.total - this.sound.length;
            int n = Math.max(0, Math.min(b.length, video - this.received));
            this.out.write(b, 0, n);
            System.arraycopy(b, n, this.sound, Math.max(0, this.received - video), b.length - n);
            this.received += b.length;
            this.last = System.currentTimeMillis();
        }

        void drop() {
            try {
                this.out.close();
                Files.deleteIfExists(this.file);
            } catch (IOException e) {
            }
        }
    }
}
