package dev.thephonemod.video.codec;

import dev.thephonemod.Config;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.compat.Loader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import net.minecraft.client.Minecraft;

public final class HdVideo {
    private static final String FROM = "https://repo1.maven.org/maven2/org/bytedeco/";
    private static final String FFMPEG = "ffmpeg/8.1.2-1.5.14/ffmpeg-8.1.2-1.5.14";
    private static final String JAVACPP = "javacpp/1.5.14/javacpp-1.5.14";

    private record Part(String name, String sha1, int size) {
    }

    private static final List<Part> SHARED = List.of(
        new Part(FFMPEG, "aa9ecb3aa09bacc005808f37a29059f69b713669", 289137),
        new Part(JAVACPP, "a8d26044bdb5b50917a36922875814750e582d95", 543106)
    );
    private static final Map<String, List<Part>> OWN = Map.of(
        "windows-x86_64", own("windows-x86_64", "d84fe6debb37938661264be921425c4b81136c0b", 30441678, "ae82695fc501e0cb0439eecd0053f9dbc672ab2f", 2031831),
        "linux-x86_64", own("linux-x86_64", "c0dde01ef96cf51ec71e33a1e1a285e23cef4ba0", 26915834, "c680537786a2dd853a5cc79a40232b527d88da4a", 47603),
        "linux-arm64", own("linux-arm64", "d8bbe76e9147ecbaba69e821ffdd2f2706b79e65", 26304735, "76405f9e4f4ec5a19eefc6b2ac28784fb02d9801", 42779),
        "macosx-arm64", own("macosx-arm64", "818279ea8f1523ed01136c3871609d90e96042ba", 20582183, "0eb5dd2b2e46451331aa9fdc2c8a35a9dd2af769", 38712),
        "macosx-x86_64", own("macosx-x86_64", "b1c0050ee1baa56617e9707df2bda9a2eaf41db9", 23977215, "da447091fa8f6f43e09b3d122838d19d20e9e094", 39995)
    );
    private static final ExecutorService THREAD = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "The Phone Mod HD video");
        t.setDaemon(true);
        return t;
    });

    private enum State {
        IDLE, DOWNLOADING, STARTING, READY, FAILED
    }

    private static volatile State state = State.IDLE;
    private static volatile VideoKit kit;
    private static volatile int percent;
    private static volatile long failedAt;

    private HdVideo() {
    }

    private static List<Part> own(String p, String ffmpeg, int ffmpegSize, String javacpp, int javacppSize) {
        return List.of(new Part(FFMPEG + "-" + p, ffmpeg, ffmpegSize), new Part(JAVACPP + "-" + p, javacpp, javacppSize));
    }

    private static String platform() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        String o = os.contains("win") ? "windows" : os.contains("mac") ? "macosx" : os.contains("linux") ? "linux" : "other";
        return o + "-" + (arch.equals("aarch64") || arch.equals("arm64") ? "arm64" : "x86_64");
    }

    public static boolean possible() {
        return OWN.containsKey(platform());
    }

    public static boolean on() {
        return possible() && Config.flag("video.hd", true);
    }

    public static VideoKit kit() {
        return on() ? kit : null;
    }

    public static int megabytes() {
        int n = 0;
        for (Part p : OWN.getOrDefault(platform(), List.of())) {
            n += p.size;
        }

        return Math.round(n / 1_000_000.0F);
    }

    public static String status() {
        return switch (state) {
            case DOWNLOADING -> "Getting HD video " + percent + "%";
            case STARTING -> "Starting HD video...";
            default -> null;
        };
    }

    public static Path folder() {
        return Loader.game().resolve("the-phone-mod-video");
    }

    public static void prepare() {
        if (on() && (state == State.IDLE || state == State.FAILED && System.currentTimeMillis() - failedAt > 300_000L)) {
            boolean here = Files.isRegularFile(folder().resolve(".installed"));
            state = here ? State.STARTING : State.DOWNLOADING;
            percent = 0;
            if (!here) {
                ThePhoneMod.ui().toast("Getting HD video ready (" + megabytes() + " MB, only once)");
            }

            THREAD.execute(HdVideo::load);
        }
    }

    public static void warmUp() {
        if (Files.isRegularFile(folder().resolve(".installed"))) {
            prepare();
        }
    }

    private static void load() {
        try {
            Path dir = folder();
            Files.createDirectories(dir);
            List<Part> parts = new ArrayList<>(SHARED);
            parts.addAll(OWN.get(platform()));
            List<URL> urls = new ArrayList<>();
            boolean fresh = false;
            long all = 0L;
            for (Part p : parts) {
                all += p.size;
            }

            long had = 0L;
            for (Part p : parts) {
                Path f = dir.resolve(p.name.substring(p.name.lastIndexOf('/') + 1) + ".jar");
                if (!Files.isRegularFile(f) || Files.size(f) != p.size) {
                    state = State.DOWNLOADING;
                    download(p, f, had, all);
                    fresh = true;
                }

                had += p.size;
                urls.add(f.toUri().toURL());
            }

            state = State.STARTING;
            kit = start(urls, dir);
            Files.writeString(dir.resolve(".installed"), FFMPEG);
            state = State.READY;
            ThePhoneMod.LOG.info("The Phone Mod: HD video is ready ({})", kit.encoderName());
            if (fresh) {
                Minecraft.getInstance().execute(() -> ThePhoneMod.ui().toast("HD video is ready"));
            }
        } catch (Throwable t) {
            ThePhoneMod.LOG.warn("The Phone Mod: HD video isn't available, using the simple video", t);
            failedAt = System.currentTimeMillis();
            state = State.FAILED;
        }
    }

    private static VideoKit start(List<URL> jars, Path dir) throws Exception {
        String[] names = {"org.bytedeco.javacpp.cachedir", "org.bytedeco.javacpp.maxbytes", "org.bytedeco.javacpp.maxphysicalbytes"};
        String[] mine = {dir.resolve("natives").toString(), "0", "0"};
        String[] was = new String[names.length];
        for (int i = 0; i < names.length; i++) {
            was[i] = System.getProperty(names[i]);
            System.setProperty(names[i], mine[i]);
        }

        try {
            KitClasses c = new KitClasses(jars.toArray(URL[]::new), HdVideo.class.getClassLoader());
            return (VideoKit)c.loadClass("dev.thephonemod.ffmpeg.FfKit").getConstructor(boolean.class).newInstance(careful(dir));
        } finally {
            for (int i = 0; i < names.length; i++) {
                if (was[i] == null) {
                    System.clearProperty(names[i]);
                } else {
                    System.setProperty(names[i], was[i]);
                }
            }
        }
    }

    // the game ended by itself in the middle of a call: leave the graphics card's encoder alone from now on
    private static boolean careful(Path dir) throws IOException {
        Path call = dir.resolve(".in-call");
        Path avoid = dir.resolve(".no-graphics-card");
        if (Files.exists(call)) {
            long began = Files.getLastModifiedTime(call).toMillis();
            Files.delete(call);
            try (Stream<Path> all = Files.list(Loader.game())) {
                for (Path p : all.filter(f -> f.getFileName().toString().startsWith("hs_err_pid")).toList()) {
                    if (Files.getLastModifiedTime(p).toMillis() > began && !outOfMemory(p)) {
                        Files.writeString(avoid, p.getFileName().toString());
                        ThePhoneMod.LOG.info("The Phone Mod: the last video call ended in a crash, using the processor for video now");
                    }
                }
            }
        }

        return Files.exists(avoid);
    }

    private static boolean outOfMemory(Path log) throws IOException {
        try (InputStream in = Files.newInputStream(log)) {
            return new String(in.readNBytes(4000), StandardCharsets.ISO_8859_1).contains("insufficient memory");
        }
    }

    public static void inCall(boolean on) {
        THREAD.execute(() -> {
            try {
                Path call = folder().resolve(".in-call");
                if (!on) {
                    Files.deleteIfExists(call);
                } else if (kit != null && kit.hardware()) {
                    Files.writeString(call, kit.encoderName());
                }
            } catch (IOException e) {
                ThePhoneMod.LOG.debug("The Phone Mod: couldn't note the video call", e);
            }
        });
    }

    private static void download(Part p, Path to, long had, long all) throws Exception {
        HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(20L)).build();
        HttpResponse<InputStream> res = http.send(
            HttpRequest.newBuilder(URI.create(FROM + p.name + ".jar")).header("User-Agent", "The Phone Mod").build(), HttpResponse.BodyHandlers.ofInputStream()
        );
        Path part = to.resolveSibling(to.getFileName() + ".part");
        MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
        try (InputStream in = res.body(); OutputStream out = Files.newOutputStream(part)) {
            if (res.statusCode() != 200) {
                throw new IOException("download failed: HTTP " + res.statusCode());
            }

            byte[] buf = new byte[65536];
            long done = 0L;
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                sha1.update(buf, 0, n);
                done += n;
                percent = (int)Math.min(99L, (had + done) * 100L / all);
            }
        }

        if (!HexFormat.of().formatHex(sha1.digest()).equals(p.sha1)) {
            Files.deleteIfExists(part);
            throw new IOException("the download of " + to.getFileName() + " is damaged");
        }

        Files.move(part, to, StandardCopyOption.REPLACE_EXISTING);
    }

    private static final class KitClasses extends URLClassLoader {
        private final Map<String, byte[]> own = new HashMap<>();

        KitClasses(URL[] jars, ClassLoader parent) throws IOException {
            super("phone video", jars, parent);

            try (InputStream in = HdVideo.class.getResourceAsStream("/META-INF/jars/thephonemod-video.jar")) {
                if (in == null) {
                    throw new IOException("the video part is missing from the mod");
                }

                ZipInputStream zip = new ZipInputStream(in);
                for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                    if (e.getName().endsWith(".class")) {
                        ByteArrayOutputStream b = new ByteArrayOutputStream();
                        zip.transferTo(b);
                        this.own.put(e.getName().replace('/', '.').substring(0, e.getName().length() - 6), b.toByteArray());
                    }
                }
            }
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.startsWith("org.bytedeco.") && !name.startsWith("dev.thephonemod.ffmpeg.")) {
                return super.loadClass(name, resolve);
            }

            synchronized (this.getClassLoadingLock(name)) {
                Class<?> c = this.findLoadedClass(name);
                if (c == null) {
                    byte[] b = this.own.remove(name);
                    c = b == null ? this.findClass(name) : this.defineClass(name, b, 0, b.length);
                }

                if (resolve) {
                    this.resolveClass(c);
                }

                return c;
            }
        }

        @Override
        public URL getResource(String name) {
            URL u = name.startsWith("org/bytedeco/") ? this.findResource(name) : null;
            return u != null ? u : super.getResource(name);
        }

        // Flashback comes with an FFmpeg of its own, theirs must not be mixed with ours
        @Override
        public Enumeration<URL> getResources(String name) throws IOException {
            return name.startsWith("org/bytedeco/") ? this.findResources(name) : super.getResources(name);
        }
    }
}
