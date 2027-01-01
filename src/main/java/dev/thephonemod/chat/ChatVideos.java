package dev.thephonemod.chat;

import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.media.Images;
import dev.thephonemod.media.MediaVolume;
import dev.thephonemod.media.Photos;
import dev.thephonemod.net.Mine;
import dev.thephonemod.video.Clip;
import dev.thephonemod.video.Mp4;
import dev.thephonemod.video.Sound;
import dev.thephonemod.video.SoundPlayer;
import dev.thephonemod.video.codec.HdVideo;
import dev.thephonemod.video.codec.VideoKit;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;
import net.minecraft.client.Minecraft;

public final class ChatVideos {
    private static final long MINE_BITS = 8_000_000L;
    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss");
    private static final ExecutorService work = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "The Phone Mod chat video");
        t.setDaemon(true);
        return t;
    });
    private static final ExecutorService exports = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "The Phone Mod video export");
        t.setDaemon(true);
        return t;
    });
    private static final ExecutorService sends = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "The Phone Mod video send");
        t.setDaemon(true);
        return t;
    });
    private static final ExecutorService films = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "The Phone Mod video playback");
        t.setDaemon(true);
        return t;
    });
    public static volatile Path lastSaved;
    public static volatile long lastSaveMs;
    public static volatile long lastPrepareMs;
    public static volatile String lastChatFile = "";
    public static volatile Mp4.ChatVideo lastChatVideo;
    private static final Map<String, Images.LiveTexture> thumbs = new LinkedHashMap<>(16, 0.75F, true);
    private static final Map<String, Boolean> thumbFailed = new HashMap<>();
    private static int texCounter;
    private static Player playing;

    private ChatVideos() {
    }

    public static void saveRemux(byte[] mp4, short[] pcm, Consumer<Path> done, Consumer<String> failed) {
        exports.execute(() -> {
            try {
                long t0 = System.currentTimeMillis();
                Path f = writeSaved(Mp4.remuxWithPcm(mp4, pcm));
                lastSaveMs = System.currentTimeMillis() - t0;
                Minecraft.getInstance().execute(() -> done.accept(f));
            } catch (Throwable e) {
                ThePhoneMod.LOG.warn("The Phone Mod: couldn't save a video", e);
                Minecraft.getInstance().execute(() -> failed.accept("Couldn't save the video"));
            }
        });
    }

    public static Path videosDir() {
        return Photos.dir().resolve("videos");
    }

    public static boolean isVideoFile(String rel) {
        return rel != null && rel.toLowerCase(Locale.ROOT).endsWith(".mp4");
    }

    public static void saveMp4(List<int[]> frms, short[] pcm, Consumer<Path> done, Consumer<String> failed) {
        work.execute(() -> {
            try {
                byte[] mp4 = Mp4.withPcm(frms, pcm);
                Path f = writeSaved(mp4);
                Minecraft.getInstance().execute(() -> done.accept(f));
            } catch (Throwable e) {
                ThePhoneMod.LOG.warn("The Phone Mod: couldn't save a video", e);
                Minecraft.getInstance().execute(() -> failed.accept("Couldn't save the video"));
            }
        });
    }

    public static void saveMp4(Clip clip, short[] pcm, IntConsumer prog, Consumer<Path> done, Consumer<String> failed) {
        exports.execute(() -> {
            try {
                long t0 = System.currentTimeMillis();
                byte[] mp4 = Mp4.withPcm(clip, pcm, prog == null ? null : (d, t) -> {
                    int pc = (int)(d * 100L / Math.max(1, t));
                    Minecraft.getInstance().execute(() -> prog.accept(pc));
                    return true;
                });
                Path f = writeSaved(mp4);
                lastSaveMs = System.currentTimeMillis() - t0;
                Minecraft.getInstance().execute(() -> done.accept(f));
            } catch (Throwable e) {
                ThePhoneMod.LOG.warn("The Phone Mod: couldn't save a video", e);
                Minecraft.getInstance().execute(() -> failed.accept("Couldn't save the video"));
            }
        });
    }

    public static void saveHd(Clip clip, Clip.Edit edit, short[] pcm, IntConsumer prog, Consumer<Path> done, Consumer<String> failed) {
        exports.execute(() -> {
            Path pictures = null;
            Path whole = null;

            try {
                long t0 = System.currentTimeMillis();
                VideoKit kit = HdVideo.kit();
                Files.createDirectories(videosDir());
                whole = videosDir().resolve("saving.tmp");
                boolean same = upright(kit, clip.hd) && edit.start() == 0 && edit.end() >= clip.frames.size() && edit.speed() == 1.0F && !edit.reverse()
                    && edit.filter() == Clip.Filter.NONE && edit.caption().isBlank();
                if (!same) {
                    pictures = videosDir().resolve("editing.tmp");
                    redraw(kit, clip, edit, pictures, 0, 0L, pc -> {
                        if (prog != null) {
                            Minecraft.getInstance().execute(() -> prog.accept(pc));
                        }

                        return true;
                    });
                }

                kit.addSound(same ? clip.hd : pictures, pcm, whole);
                Path f = freeName();
                Files.move(whole, f);
                Photos.refresh();
                lastSaved = f;
                lastSaveMs = System.currentTimeMillis() - t0;
                Minecraft.getInstance().execute(() -> done.accept(f));
            } catch (Throwable e) {
                ThePhoneMod.LOG.warn("The Phone Mod: couldn't save an HD video", e);
                Minecraft.getInstance().execute(() -> failed.accept("Couldn't save the video"));
            } finally {
                forget(pictures);
                forget(whole);
            }
        });
    }

    private static void forget(Path p) {
        try {
            if (p != null) {
                Files.deleteIfExists(p);
            }
        } catch (IOException ignored) {
        }
    }

    public static void saveFilm(Path film, short[] pcm, Consumer<Path> done, Consumer<String> failed) {
        exports.execute(() -> {
            Path whole = videosDir().resolve("saving.tmp");
            try {
                Files.createDirectories(videosDir());
                HdVideo.kit().addSound(film, pcm, whole);
                Path f = freeName();
                Files.move(whole, f);
                Photos.refresh();
                lastSaved = f;
                Minecraft.getInstance().execute(() -> done.accept(f));
            } catch (Throwable e) {
                ThePhoneMod.LOG.warn("The Phone Mod: couldn't save a Mine video", e);
                Minecraft.getInstance().execute(() -> failed.accept("Couldn't save the video"));
            } finally {
                forget(whole);
            }
        });
    }

    public static Redrawn forMine(Clip clip, Clip.Edit e, Path to, long bits, IntPredicate prog) throws IOException {
        return redraw(HdVideo.kit(), clip, e, to, Mine.HD_H, bits, prog);
    }

    private static boolean upright(VideoKit kit, Path film) throws IOException {
        try (VideoKit.Film f = kit.open(film)) {
            return Math.abs(f.width() * 16 - f.height() * 9) < 64;
        }
    }

    private static Redrawn redraw(VideoKit kit, Clip clip, Clip.Edit e, Path to, int most, long room, IntPredicate prog) throws IOException {
        try (VideoKit.Film film = kit.open(clip.hd)) {
            boolean wide = film.width() * 16L > film.height() * 9L;
            int h = wide ? film.height() : film.width() * 16 / 9;
            if (most > 0) {
                h = Math.min(h, most);
            }

            h &= ~1;
            int w = Math.round(h * 9 / 16.0F) & ~1;
            int fw = wide ? Math.max(w, Math.round((float)film.width() * h / film.height()) & ~1) : w;
            int fh = wide ? h : Math.max(h, Math.round((float)film.height() * w / film.width()) & ~1);
            boolean cut = fw > w || fh > h;
            int fps = film.fps();
            if (room > 0L && fps > 30 && room < w * (long)h * fps / 18L) {
                fps = Math.max(24, fps / 2);
            }

            double from = (double)e.start() / clip.fps;
            double secs = (double)(Math.min(e.end(), clip.frames.size()) - e.start()) / clip.fps / e.speed();
            int n = (int)Math.max(1L, Math.min((most > 0 ? 60L : Integer.MAX_VALUE) * fps, Math.round(secs * fps)));
            boolean plain = !cut && e.filter() == Clip.Filter.NONE && e.caption().isBlank();
            int[] words = e.caption().isBlank() ? null : Clip.captionLayer(e.caption(), w, h).getRGB(0, 0, w, h, null, 0, w);
            ByteBuffer px = VideoKit.room(fw, fh);
            int[] in = plain ? null : new int[w * h];
            int[] out = plain ? null : new int[w * h];
            long bits = Math.min(60_000_000L, (long)w * h * fps / 5L);
            if (room > 0L) {
                bits = Math.min(bits, Math.min(room, MINE_BITS * w * h / (Mine.HD_W * Mine.HD_H) * (fps > 30 ? 3 : 2) / 2L));
            }

            try (VideoKit.Movie m = kit.movie(to, w, h, fps, bits)) {
                for (int i = 0; i < n; i++) {
                    int k = e.reverse() ? n - 1 - i : i;
                    film.read((int)((from + (double)k / fps * e.speed()) * film.fps()), px, fw, fh);
                    if (plain) {
                        m.add(px, w, h, false, i);
                    } else {
                        Clip.argb(px, fw, (fw - w) / 2, (fh - h) / 2, in, w, h);
                        Clip.filterInto(in, out, e.filter());
                        if (words != null) {
                            Clip.blend(out, words);
                        }

                        m.add(out, i);
                    }

                    if (i % 10 == 0 && !prog.test(i * 100 / n)) {
                        throw new Mp4.Cancelled();
                    }
                }

                m.finish();
            }

            return new Redrawn(w, h, fps, n, bits);
        }
    }

    public record Redrawn(int w, int h, int fps, int frames, long bits) {
    }

    public static void saveChatVideo(String rel, Consumer<Path> done, Consumer<String> failed) {
        work.execute(() -> {
            try {
                byte[] bytes = Files.readAllBytes(Photos.resolve(rel));
                Sound s = Mp4.soundOf(bytes);
                byte[] out;
                if (s != null && s.hasTrack()) {
                    Clip c = Mp4.decodeChecked(bytes);
                    out = Mp4.withPcm(c.frames, s.pcm);
                } else {
                    out = bytes;
                }

                Path f = writeSaved(out);
                Minecraft.getInstance().execute(() -> done.accept(f));
            } catch (Throwable e) {
                ThePhoneMod.LOG.warn("The Phone Mod: couldn't save a chat video", e);
                Minecraft.getInstance().execute(() -> failed.accept("Couldn't save the video"));
            }
        });
    }

    private static Path writeSaved(byte[] mp4) throws IOException {
        Path f = freeName();
        Files.write(f, mp4, StandardOpenOption.CREATE_NEW);
        Photos.refresh();
        lastSaved = f;
        return f;
    }

    private static Path freeName() throws IOException {
        Path dir = videosDir();
        Files.createDirectories(dir);
        String base = "PL_" + LocalDateTime.now().format(NAME);
        Path f = dir.resolve(base + ".mp4");

        for (int i = 2; Files.exists(f); i++) {
            f = dir.resolve(base + "_" + i + ".mp4");
        }

        return f;
    }

    public static void prepare(List<int[]> frames, Sound sound, Consumer<Ready> done, Consumer<String> failed) {
        work.execute(() -> {
            try {
                Mp4.ChatVideo v = Mp4.forChat(frames, sound, 524288);
                String rel = store(v.bytes());
                lastChatVideo = v;
                lastChatFile = rel;
                Ready r = new Ready(rel, Rich.videoText(v.seconds()), v);
                Minecraft.getInstance().execute(() -> done.accept(r));
            } catch (Throwable e) {
                ThePhoneMod.LOG.warn("The Phone Mod: couldn't make a video for a chat", e);
                Minecraft.getInstance().execute(() -> failed.accept("That video is too detailed to send. Try trimming it."));
            }
        });
    }

    public static void prepare(Clip clip, Sound sound, Consumer<Ready> done, Consumer<String> failed) {
        sends.execute(() -> {
            try {
                long t0 = System.currentTimeMillis();
                Mp4.ChatVideo v = Mp4.forChat(clip, sound, 524288);
                lastPrepareMs = System.currentTimeMillis() - t0;
                String rel = store(v.bytes());
                lastChatVideo = v;
                lastChatFile = rel;
                Ready r = new Ready(rel, Rich.videoText(v.seconds()), v);
                Minecraft.getInstance().execute(() -> done.accept(r));
            } catch (Throwable e) {
                ThePhoneMod.LOG.warn("The Phone Mod: couldn't make a video for a chat", e);
                Minecraft.getInstance().execute(() -> failed.accept("That video is too detailed to send. Try trimming it."));
            }
        });
    }

    public static String store(byte[] mp4) throws IOException {
        Path d = Photos.dir().resolve("chat");
        Files.createDirectories(d);
        String rel = "chat/" + UUID.randomUUID().toString().replace("-", "") + ".mp4";
        Files.write(Photos.resolve(rel), mp4, StandardOpenOption.CREATE_NEW);
        return rel;
    }

    public static String saveReceived(byte[] mp4) {
        if (Mp4.looksLikeMp4(mp4) && mp4.length <= 524288) {
            try {
                return store(mp4);
            } catch (IOException e) {
                ThePhoneMod.LOG.warn("Ignored a received video: {}", e.getMessage());
                return "";
            }
        } else {
            return "";
        }
    }

    public static byte[] forSending(String rel) throws IOException {
        byte[] b = Files.readAllBytes(Photos.resolve(rel));
        if (b.length > 524288) {
            throw new IOException("video too big to send");
        } else {
            return b;
        }
    }

    public static Images.LiveTexture thumb(String rel) {
        Images.LiveTexture t = thumbs.get(rel);
        if (t != null) {
            return t.prepare() ? t : null;
        }

        if (thumbFailed.containsKey(rel)) {
            return null;
        }

        Images.LiveTexture tex = new Images.LiveTexture("chatvideo/t" + texCounter++, true);
        thumbs.put(rel, tex);

        while (thumbs.size() > 24) {
            Iterator<Entry<String, Images.LiveTexture>> it = thumbs.entrySet().iterator();
            it.next().getValue().clear();
            it.remove();
        }

        work.execute(() -> {
            try {
                VideoKit kit = HdVideo.kit();
                if (kit != null) {
                    try (VideoKit.Film f = kit.open(Photos.resolve(rel))) {
                        int h = 320;
                        int w = Math.max(16, h * f.width() / Math.max(1, f.height())) & ~1;
                        ByteBuffer px = tex.room(w, h);
                        f.read(0, px, w, h);
                        tex.showRaw(px, w, h);
                        return;
                    }
                }

                tex.setArgb(Mp4.firstFrame(Files.readAllBytes(Photos.resolve(rel))), 144, 256);
            } catch (Throwable e) {
                Minecraft.getInstance().execute(() -> thumbFailed.put(rel, true));
            }
        });
        return null;
    }

    public static boolean thumbFailed(String rel) {
        return thumbFailed.containsKey(rel);
    }

    public static Player play(byte[] mp4) {
        stop();
        Player p = new Player("");
        playing = p;
        work.execute(() -> {
            try {
                Clip c = Mp4.decodeChecked(mp4);
                p.sound = Mp4.soundOf(mp4);
                p.frames = c.frames;
            } catch (Throwable e) {
                ThePhoneMod.LOG.info("The Phone Mod: couldn't play a snap: {}", e.toString());
                p.failed = true;
            }
        });
        return p;
    }

    public static Player play(String rel) {
        stop();
        Player p = new Player(rel);
        playing = p;
        work.execute(() -> {
            try {
                byte[] b = Files.readAllBytes(Photos.resolve(rel));
                Clip c = Mp4.decodeChecked(b);
                Sound s = Mp4.soundOf(b);
                if (s == null) {
                    try {
                        Clip withTrack = Clip.fromFile(Photos.resolve(rel));
                        s = withTrack.sound;
                    } catch (Exception ignored) {
                    }
                }

                p.sound = s;
                p.frames = c.frames;
            } catch (Throwable e) {
                ThePhoneMod.LOG.info("The Phone Mod: couldn't play a chat video: {}", e.toString());
                p.failed = true;
            }
        });
        return p;
    }

    public static Player playSaved(String rel) {
        stop();
        Player p = new Player(rel);
        playing = p;
        work.execute(() -> {
            try {
                VideoKit kit = HdVideo.kit();
                if (kit != null) {
                    VideoKit.Film f = kit.open(Photos.resolve(rel));
                    short[] pcm = f.sound(600);
                    if (pcm != null) {
                        Sound s = new Sound();
                        s.pcm = pcm;
                        p.sound = s;
                    }

                    p.use(f);
                    return;
                }

                Clip c = Clip.fromFile(Photos.resolve(rel), Clip.BIG);
                p.w = c.w;
                p.h = c.h;
                p.fps = c.fps;
                p.clip = c;
                p.sound = c.sound;
                p.frames = c.frames;
            } catch (Throwable e) {
                ThePhoneMod.LOG.info("The Phone Mod: couldn't play {}: {}", rel, e.toString());
                p.failed = true;
            }
        });
        return p;
    }

    public static void stop() {
        if (playing != null) {
            playing.close();
            playing = null;
        }

        SoundPlayer.stop();
    }

    public static void showInFolder(Path file) {
        Compat.openUrl(file.getParent().toUri().toString());
    }

    public static void open(Path file) {
        Compat.openUrl(file.toUri().toString());
    }

    public static final class Player {
        public final String file;
        public final Images.LiveTexture texture = new Images.LiveTexture("chatvideo/play", true);
        public volatile List<int[]> frames;
        public volatile Sound sound;
        public volatile boolean failed;
        public volatile Clip clip;
        public volatile int w = 144;
        public volatile int h = 256;
        volatile int fps = 12;
        public boolean paused;
        private int shown = -1;
        private long startedAt;
        private VideoKit.Film film;
        private volatile int count;
        private volatile boolean reading;
        private boolean closed;
        public volatile int opening = -1;

        Player(String file) {
            this.file = file;
        }

        private synchronized void use(VideoKit.Film f) {
            if (this.closed) {
                f.close();
            } else {
                this.film = f;
                this.w = f.width();
                this.h = f.height();
                this.fps = f.fps();
                this.count = f.frames();
            }
        }

        private void close() {
            this.texture.clear();
            synchronized (this) {
                this.closed = true;
            }

            films.execute(() -> {
                if (this.film != null) {
                    this.film.close();
                }
            });
        }

        public boolean ready() {
            return this.count > 0 || this.frames != null;
        }

        public boolean canEdit() {
            return this.clip != null || this.count > 0;
        }

        public void edit(Consumer<Clip> then) {
            if (this.clip != null) {
                then.accept(this.clip);
            } else if (this.count > 0 && this.opening < 0) {
                this.opening = 0;
                work.execute(() -> {
                    try {
                        Clip c = Clip.fromFilm(Photos.resolve(this.file), Clip.offered(), pc -> this.opening = pc);
                        Minecraft.getInstance().execute(() -> {
                            this.clip = c;
                            if (playing == this) {
                                then.accept(c);
                            }
                        });
                    } catch (Throwable e) {
                        ThePhoneMod.LOG.warn("The Phone Mod: couldn't open a video to edit", e);
                    } finally {
                        this.opening = -1;
                    }
                });
            }
        }

        private void read(int i) {
            this.reading = true;
            films.execute(() -> {
                try {
                    if (!this.closed) {
                        int room = Math.max(480, Minecraft.getInstance().getWindow().getHeight());
                        float k = Math.min(1.0F, (float)room / this.h);
                        int tw = Math.max(16, Math.round(this.w * k)) & ~1;
                        int th = Math.max(16, Math.round(this.h * k)) & ~1;
                        ByteBuffer px = this.texture.room(tw, th);
                        this.film.read(i, px, tw, th);
                        this.texture.showRaw(px, tw, th);
                    }
                } catch (IOException | RuntimeException e) {
                    this.failed = true;
                } finally {
                    this.reading = false;
                }
            });
        }

        public boolean prepare(boolean muted) {
            if (this.count > 0) {
                int i = this.moment(this.count, muted);
                if (i != this.shown && !this.reading) {
                    this.shown = i;
                    this.read(i);
                }

                return this.texture.prepare();
            }

            List<int[]> f = this.frames;
            if (f != null && !f.isEmpty()) {
                int i = this.moment(f.size(), muted);
                if (i != this.shown) {
                    this.shown = i;
                    this.texture.setArgb((int[])f.get(i).clone(), this.w, this.h);
                }

                return this.texture.prepare();
            } else {
                return false;
            }
        }

        private int moment(int all, boolean muted) {
            long now = System.currentTimeMillis();
            if (this.startedAt == 0L) {
                this.startedAt = now;
            }

            if (this.paused) {
                this.startedAt = now - Math.max(0, this.shown) * 1000L / this.fps;
            }

            Sound snd = this.sound;
            if (snd != null && !muted) {
                long len = all * 1000L / this.fps;
                SoundPlayer.drive(
                    this,
                    snd,
                    this.paused ? Math.max(0, this.shown) * 1000L / this.fps : (now - this.startedAt) % len,
                    len,
                    !this.paused,
                    MediaVolume.level()
                );
            }

            return (int)((now - this.startedAt) * this.fps / 1000L % all);
        }

        private int size() {
            List<int[]> f = this.frames;
            return this.count > 0 ? this.count : f == null ? 0 : f.size();
        }

        public float progress() {
            int n = this.size();
            return n > 0 ? (float)Math.max(0, this.shown) / n : 0.0F;
        }

        public float seconds() {
            return this.size() / (float)this.fps;
        }
    }

    public record Ready(String file, String text, Mp4.ChatVideo video) {
    }
}
