package dev.thephonemod.video;

import dev.thephonemod.Config;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.call.AudioIO;
import dev.thephonemod.media.CameraFeed;
import dev.thephonemod.video.codec.HdVideo;
import dev.thephonemod.video.codec.VideoKit;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.sound.sampled.TargetDataLine;

public final class Recorder {
    public static final int MAX_SECONDS = 600;
    private static final long ROOM = 500_000_000L;
    private static volatile boolean on;
    private static long started;
    private static long lastFrame;
    private static final Object lock = new Object();
    private static volatile Clip.Spec spec = Clip.SMALL;
    private static FrameStore frames = new FrameStore(144, 256);
    private static final List<Sound.Event> events = new ArrayList<>();
    private static volatile boolean gameSound;
    private static volatile boolean micSound;
    private static volatile short[] micPcm;
    private static volatile int micLength;
    private static volatile Thread micThread;
    public static volatile String micError;
    public static volatile Clip last;
    public static final String[] SIZES = {"720p", "1080p", "4K"};
    private static final int[] HEIGHTS = {1280, 1920, 3840};
    private static final int[] RATES = {60, 60, 30};
    private static final long[] BITS = {12_000_000L, 24_000_000L, 55_000_000L};
    private static volatile VideoKit.Movie movie;
    private static Path movieFile;
    private static int hdHeight;
    private static int hdFps;
    private static long lastHd;
    private static long begun;

    private Recorder() {
    }

    public static boolean recording() {
        return on;
    }

    public static void start() {
        start(false, false);
    }

    public static Clip.Spec spec() {
        return on ? spec : Clip.offered();
    }

    public static int sizeChosen() {
        return Math.max(0, Math.min(SIZES.length - 1, Config.num("camera.video", 1)));
    }

    private static int sizeUsed() {
        VideoKit kit = HdVideo.kit();
        return kit != null && !kit.hardware() ? 0 : sizeChosen();
    }

    public static String quality() {
        if (HdVideo.kit() == null) {
            return HdVideo.status();
        }

        return SIZES[sizeUsed()] + " " + rate(sizeUsed()) + " fps";
    }

    private static int rate(int size) {
        return HdVideo.kit() != null && !HdVideo.kit().hardware() ? 30 : RATES[size];
    }

    public static int hdHeight() {
        return movie != null ? hdHeight : 0;
    }

    public static int fps() {
        return movie != null ? hdFps : spec().fps();
    }

    public static boolean hdDue() {
        long now = System.nanoTime();
        if (!on || movie == null || now - lastHd < 1_000_000_000L / hdFps - 3_000_000L) {
            return false;
        }

        lastHd = now;
        return true;
    }

    public static void addHd(ByteBuffer px, int w, int h) {
        VideoKit.Movie m = movie;
        if (m != null && on) {
            try {
                m.add(px, w, h, true, (System.nanoTime() - begun) * hdFps / 1_000_000_000L);
            } catch (IOException | RuntimeException e) {
                ThePhoneMod.LOG.warn("The Phone Mod: HD recording stopped", e);
                movie = null;
                m.close();
            }
        }
    }

    private static Path emptyFolder() {
        Path dir = HdVideo.folder().resolve("recording");
        if (Files.isDirectory(dir)) {
            try (DirectoryStream<Path> old = Files.newDirectoryStream(dir)) {
                for (Path p : old) {
                    Files.deleteIfExists(p);
                }
            } catch (IOException ignored) {
            }
        }

        return dir;
    }

    private static boolean diskFull() {
        try {
            return Files.getFileStore(HdVideo.folder()).getUsableSpace() < ROOM;
        } catch (IOException e) {
            return false;
        }
    }

    private static void startMovie(Path dir) {
        movie = null;
        VideoKit kit = HdVideo.kit();
        if (kit == null) {
            return;
        }

        try {
            Files.createDirectories(dir);
            int size = sizeUsed();
            if (Files.getFileStore(dir).getUsableSpace() < 1_500_000_000L) {
                ThePhoneMod.ui().toast("Your disk is almost full, so this video won't be HD");
                return;
            }

            hdHeight = HEIGHTS[size];
            hdFps = rate(size);
            movieFile = dir.resolve(System.currentTimeMillis() + ".mp4");
            movie = kit.movie(movieFile, hdHeight * 9 / 16, hdHeight, hdFps, BITS[size]);
        } catch (IOException | RuntimeException e) {
            ThePhoneMod.LOG.warn("The Phone Mod: couldn't start an HD recording", e);
        }
    }

    private static Path endMovie() {
        VideoKit.Movie m = movie;
        if (m == null) {
            return null;
        }

        try {
            CameraFeed.film.submit(() -> {
                movie = null;
                m.finish();
                return null;
            }).get();
            return movieFile;
        } catch (Exception e) {
            ThePhoneMod.LOG.warn("The Phone Mod: couldn't finish an HD recording", e);
            movie = null;
            m.close();
            return null;
        }
    }

    public static int width() {
        return spec.w();
    }

    public static int height() {
        return spec.h();
    }

    public static void start(boolean game, boolean mic) {
        start(game, mic, Clip.offered(), true);
    }

    public static void start(boolean game, boolean mic, Clip.Spec sp, boolean hd) {
        Path dir = emptyFolder();
        synchronized (lock) {
            spec = sp;
            frames = FrameStore.onDisk(sp.w(), sp.h(), dir.resolve("frames.tmp"));
            events.clear();
        }

        gameSound = game;
        micSound = mic;
        micPcm = null;
        micLength = 0;
        micError = null;
        if (hd) {
            startMovie(dir);
        }

        started = System.currentTimeMillis();
        begun = System.nanoTime();
        lastFrame = 0L;
        lastHd = 0L;
        last = null;
        on = true;
        if (mic) {
            Thread t = new Thread(Recorder::micLoop, "The Phone Mod video mic");
            t.setDaemon(true);
            micThread = t;
            t.start();
        }
    }

    private static void micLoop() {
        short[] pcm = new short[48000 * 61];
        int most = 48000 * (MAX_SECONDS + 1);
        micPcm = pcm;
        long t0 = started;

        try (TargetDataLine ln = AudioIO.openMic48()) {
            int at = (int)Math.min(pcm.length, (System.currentTimeMillis() - t0) * 48000L / 1000L);
            byte[] buf = new byte[1920];

            while (on && started == t0 && at < most) {
                if (at + 960 > pcm.length) {
                    pcm = Arrays.copyOf(pcm, Math.min(most, pcm.length * 2));
                    micPcm = pcm;
                }

                int read = 0;

                while (read < buf.length) {
                    read += Math.max(0, ln.read(buf, read, buf.length - read));
                }

                int n = Math.min(960, pcm.length - at);

                for (int i = 0; i < n; i++) {
                    pcm[at + i] = (short)(buf[2 * i] & 0xFF | buf[2 * i + 1] << 8);
                }

                at += n;
                micLength = at;
            }
        } catch (Exception e) {
            micError = "Microphone unavailable";
            ThePhoneMod.LOG.info("The Phone Mod: no microphone for the video: {}", e.toString());
        }
    }

    public static Clip stop() {
        boolean was = on;
        on = false;
        return !was && last != null ? last : finish();
    }

    private static Clip finish() {
        Thread t = micThread;
        micThread = null;
        if (t != null) {
            try {
                t.join(400L);
            } catch (InterruptedException ignored) {
            }
        }

        Path hd = endMovie();
        synchronized (lock) {
            if (frames.isEmpty()) {
                return null;
            }

            Clip.Spec sp = spec;
            Clip c = new Clip(frames, sp.w(), sp.h(), sp.fps());
            Sound s = new Sound();
            s.events.addAll(events);
            short[] mic = micPcm;
            if (mic != null && micLength > 0) {
                int len = (int)Math.min(micLength, c.frames.size() * 48000L / sp.fps());
                s.pcm = Arrays.copyOf(mic, len);
            }

            c.sound = s.empty() ? null : s;
            c.hd = hd;
            c.hdSize = hd == null ? null : quality();
            frames = new FrameStore(sp.w(), sp.h());
            events.clear();
            last = c;
            return c;
        }
    }

    public static float seconds() {
        return on ? (float)(System.currentTimeMillis() - started) / 1000.0F : 0.0F;
    }

    public static int maxSeconds() {
        return MAX_SECONDS;
    }

    public static boolean wantsGameSound() {
        return on && gameSound;
    }

    public static void addEvent(String id, String source, float volume, float pitch, float right, float up, float forward, boolean relative) {
        if (wantsGameSound()) {
            int ms = (int)(System.currentTimeMillis() - started);
            synchronized (lock) {
                if (events.size() < 50 * MAX_SECONDS) {
                    events.add(new Sound.Event(ms, id, source, volume, pitch, right, up, forward, relative));
                }
            }
        }
    }

    public static boolean due() {
        return on && System.currentTimeMillis() - lastFrame >= 1000 / spec.fps() - 5;
    }

    public static void markRequested() {
        lastFrame = System.currentTimeMillis();
    }

    public static void add(int[] px) {
        if (on) {
            Clip.Spec sp = spec;
            if (px.length == sp.w() * sp.h()) {
                boolean full;
                synchronized (lock) {
                    int max = MAX_SECONDS * sp.fps();
                    int want = Math.min(max, (int)((System.currentTimeMillis() - started) * sp.fps() / 1000L) + 1);
                    if (frames.size() >= max) {
                        return;
                    }

                    frames.add(px);

                    while (frames.size() < want) {
                        frames.repeatLast();
                    }

                    full = frames.size() >= max || frames.size() % 100 == 0 && diskFull();
                }

                if (full) {
                    on = false;
                    finish();
                }
            }
        }
    }
}
