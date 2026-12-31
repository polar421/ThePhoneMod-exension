package dev.thephonemod.media;

import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.browser.api.Engine;
import dev.thephonemod.browser.api.Wire;
import dev.thephonemod.compat.Loader;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.IntBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileChannel.MapMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

final class FarEngine implements Engine {
    private static final String[] API = {"Engine", "Engine$Events", "Engine$FrameSink", "Engine$Page", "Engine$Tab", "Wire"};
    private final Path root;
    private final boolean careful;
    private final Runnable lost;
    private final Map<Integer, FarPage> pages = new ConcurrentHashMap<>();
    private final Map<Integer, Consumer<String>> calls = new ConcurrentHashMap<>();
    private final AtomicInteger ids = new AtomicInteger();
    private Process process;
    private Wire wire;
    private volatile boolean stopping;
    private volatile boolean dead;

    FarEngine(Path root, boolean careful, Runnable lost) {
        this.root = root;
        this.careful = careful;
        this.lost = lost;
    }

    @Override
    public void start(File dir, File cache, Consumer<String> log) throws Exception {
        try {
            this.launch(dir, cache, this.careful, log);
        } catch (IOException e) {
            log.accept(e.getMessage() + ", trying once more without the graphics card");
            this.launch(dir, cache, true, log);
        }

        Thread reader = new Thread(this::read, "The Phone Mod browser news");
        reader.setDaemon(true);
        reader.start();
    }

    private void launch(File dir, File cache, boolean safe, Consumer<String> log) throws IOException {
        Path jar = this.root.resolve("browser-process.jar");
        pack(jar);
        String java = System.getProperty("java.home");
        ProcessBuilder b = new ProcessBuilder(
            Path.of(java, "bin", "java").toString(), "-Xmx512m", "-Djava.awt.headless=true", "--enable-native-access=ALL-UNNAMED", "-cp", jar.toString(),
            "dev.thephonemod.browser.impl.Host", dir.getAbsolutePath(), cache.getAbsolutePath(), this.frames().toString(), safe ? "safe" : "normal"
        );
        if (linux()) {
            Map<String, String> env = b.environment();
            String libs = dir.getAbsolutePath() + ":" + java + "/lib:" + java + "/lib/server";
            env.merge("LD_LIBRARY_PATH", libs, (old, ours) -> ours + ":" + old);
            env.put("LD_PRELOAD", new File(dir, "libcef.so").getAbsolutePath());
        }

        b.redirectErrorStream(true).redirectOutput(this.root.resolve("browser-process.log").toFile());
        String word = Long.toHexString(new SecureRandom().nextLong());
        try (ServerSocket door = new ServerSocket(0, 4, Wire.here())) {
            this.process = b.start();
            DataOutputStream to = new DataOutputStream(this.process.getOutputStream());
            to.writeInt(door.getLocalPort());
            to.writeUTF(word);
            to.flush();
            Socket s = this.meet(door, word);
            s.setSoTimeout(60000);
            while (true) {
                String what = this.wire.in.readUTF();
                this.wire.in.readInt();
                if (what.equals("ready")) {
                    break;
                }

                String said = this.wire.text();
                if (what.equals("failed")) {
                    throw new IOException(said);
                }

                log.accept(said);
            }

            s.setSoTimeout(0);
        } catch (IOException e) {
            if (this.process == null) {
                throw e;
            }

            String why = e.getMessage();
            if (!this.ended()) {
                this.process.destroyForcibly();
            } else if (e instanceof java.io.EOFException || why == null || why.startsWith("Connection")) {
                why = "Chromium closed while starting (code " + this.process.exitValue() + ")";
            }

            throw new IOException(why, e);
        }
    }

    private boolean ended() {
        try {
            return this.process.waitFor(2L, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private Socket meet(ServerSocket door, String word) throws IOException {
        door.setSoTimeout(250);
        for (int i = 0; i < 120; i++) {
            try {
                Socket s = door.accept();
                s.setSoTimeout(2000);
                Wire w = new Wire(s);
                if (w.in.readUTF().equals(word)) {
                    w.in.readInt();
                    this.wire = w;
                    return s;
                }

                s.close();
            } catch (SocketTimeoutException e) {
                if (!this.process.isAlive()) {
                    throw new IOException("Chromium closed while starting (code " + this.process.exitValue() + ")");
                }
            }
        }

        throw new IOException("Chromium took too long to start");
    }

    boolean alive() {
        return !this.dead;
    }

    private static boolean linux() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("linux");
    }

    private Path frames() throws IOException {
        Path memory = Path.of("/dev/shm");
        if (linux() && Files.isWritable(memory)) {
            return memory;
        }

        Path here = this.root.resolve("frames");
        Files.createDirectories(here);
        return here;
    }

    private static void pack(Path jar) throws IOException {
        Set<String> had = new HashSet<>();
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar))) {
            for (String c : API) {
                String name = "dev/thephonemod/browser/api/" + c + ".class";
                try (InputStream in = Loader.class.getResourceAsStream("/" + name)) {
                    out.putNextEntry(new ZipEntry(name));
                    in.transferTo(out);
                }
            }

            for (String n : new String[]{"thephonemod-browser", "jcef-api-146.0.10"}) {
                try (ZipInputStream in = new ZipInputStream(Loader.class.getResourceAsStream("/META-INF/jars/" + n + ".jar"))) {
                    for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                        if (e.getName().endsWith(".class") && had.add(e.getName())) {
                            out.putNextEntry(new ZipEntry(e.getName()));
                            in.transferTo(out);
                        }
                    }
                }
            }
        }
    }

    private void read() {
        try {
            while (true) {
                this.take(this.wire.in.readUTF(), this.wire.in.readInt());
            }
        } catch (IOException e) {
            this.dead = true;
            if (!this.stopping) {
                ThePhoneMod.LOG.warn("The Phone Mod: the browser's process ended ({}), see browser-process.log", this.ended() ? this.process.exitValue() : e);
                this.lost.run();
            }

            List<FarPage> were = new ArrayList<>(this.pages.values());
            this.pages.clear();
            this.calls.values().forEach(c -> c.accept(null));
            this.calls.clear();
            if (!this.stopping) {
                were.forEach(FarPage::cutOff);
            }
        }
    }

    private void take(String what, int id) throws IOException {
        Wire w = this.wire;
        if (what.equals("log")) {
            ThePhoneMod.LOG.info("The Phone Mod browser: {}", w.text());
            return;
        }

        if (what.equals("result")) {
            String s = w.text();
            Consumer<String> c = this.calls.remove(id);
            if (c != null) {
                c.accept(s);
            }

            return;
        }

        FarPage p = this.pages.get(id);
        if (p == null) {
            p = new FarPage(id, null, null);
        }

        Engine.Events e = p.events;
        Runnable tell = null;
        switch (what) {
            case "state" -> p.state(w);
            case "frame" -> p.frame(w.text(), w.in.readInt(), w.in.readInt(), w.in.readInt());
            case "created" -> tell = () -> e.ready();
            case "message" -> {
                String s = w.text();
                tell = () -> e.message(s);
            }
            case "started" -> {
                String s = w.text();
                tell = () -> e.started(s);
            }
            case "address" -> {
                String s = w.text();
                tell = () -> e.address(s);
            }
            case "popup" -> {
                String s = w.text();
                boolean asked = w.in.readBoolean();
                tell = () -> e.popup(s, asked);
            }
            case "dialog" -> {
                int q = w.in.readInt();
                int kind = w.in.readInt();
                String from = w.text();
                String msg = w.text();
                String preset = w.text();
                tell = () -> e.dialog(kind, from, msg, preset, (ok, s) -> this.answer(q, ok, s));
            }
            case "dialogGone" -> tell = () -> e.dialogGone();
            case "fullscreen" -> {
                boolean on = w.in.readBoolean();
                tell = () -> e.fullscreen(on);
            }
            case "download" -> {
                int q = w.in.readInt();
                String url = w.text();
                String name = w.text();
                String type = w.text();
                long size = w.in.readLong();
                tell = () -> e.download(url, name, type, size, s -> this.answer(q, true, s));
            }
            case "downloading" -> {
                int n = w.in.readInt();
                String url = w.text();
                String where = w.text();
                long done = w.in.readLong();
                long size = w.in.readLong();
                int st = w.in.readInt();
                tell = () -> e.downloading(n, url, where, done, size, st);
            }
            case "files" -> {
                int q = w.in.readInt();
                boolean many = w.in.readBoolean();
                List<String> kinds = w.texts();
                tell = () -> e.files(many, kinds, l -> this.wire.send("answer", q, true, l == null ? null : new ArrayList<>(l)));
            }
            case "signIn" -> {
                int q = w.in.readInt();
                String host = w.text();
                String realm = w.text();
                BiConsumer<String, String> then = (user, password) -> this.answer(q, true, user, password);
                tell = () -> e.signIn(host, realm, then);
            }
            case "crashed" -> tell = () -> e.crashed();
            case "closed" -> tell = () -> e.closed();
            case "news" -> {
                String name = w.text();
                String s = w.text();
                tell = () -> e.news(name, s);
            }
            default -> throw new IOException("the browser said " + what);
        }

        if (tell != null && e != null) {
            try {
                tell.run();
            } catch (RuntimeException x) {
                ThePhoneMod.LOG.warn("The Phone Mod browser: a page's news got lost", x);
            }
        }
    }

    private void answer(int q, boolean ok, String... said) {
        List<String> all = new ArrayList<>();
        for (String s : said) {
            all.add(s);
        }

        this.wire.send("answer", q, ok, all);
    }

    @Override
    public void stop() throws InterruptedException {
        this.stopping = true;
        this.wire.send("stop", 0);
        if (!this.process.waitFor(3L, TimeUnit.SECONDS)) {
            this.process.destroyForcibly();
        }
    }

    @Override
    public Engine.Page open(String url, String referrer, int w, int hgt, FrameSink frms) {
        FarPage p = this.page(frms, null);
        this.wire.send("open", p.id, url, referrer, w, hgt);
        return p;
    }

    @Override
    public Engine.Tab tab(int width, int height, double scale, boolean secret, FrameSink frms, Engine.Events events) {
        FarPage p = this.page(frms, events);
        this.wire.send("tab", p.id, width, height, scale, secret);
        return p;
    }

    private FarPage page(FrameSink frms, Engine.Events events) {
        FarPage p = new FarPage(this.ids.incrementAndGet(), frms, events);
        this.pages.put(p.id, p);
        return p;
    }

    @Override
    public void forgetSecrets() {
        this.wire.send("forget", 0);
    }

    @Override
    public String debug() {
        return "own process, pages=" + this.pages.size();
    }

    private final class FarPage implements Engine.Tab {
        final int id;
        final Engine.Events events;
        private final FrameSink sink;
        private volatile String title;
        private volatile String report;
        private volatile String address;
        private volatile String url;
        private volatile String error;
        private volatile boolean loading;
        private volatile boolean canGoBack;
        private volatile boolean canGoForward;
        private volatile int[] menu;
        private int turn;
        private String file;
        private IntBuffer shared;
        private int[] pixels = new int[0];

        FarPage(int id, FrameSink sink, Engine.Events events) {
            this.id = id;
            this.sink = sink;
            this.events = events;
        }

        private void send(String what, Object... parts) {
            FarEngine.this.wire.send(what, this.id, parts);
        }

        void cutOff() {
            this.error = "the browser stopped";
            this.loading = false;
            if (this.events != null) {
                this.events.crashed();
            }
        }

        synchronized void state(Wire w) throws IOException {
            boolean old = w.in.readInt() != this.turn;
            String title = w.text();
            String report = w.text();
            this.address = w.text();
            this.url = w.text();
            this.error = w.text();
            this.loading = w.in.readBoolean();
            this.canGoBack = w.in.readBoolean();
            this.canGoForward = w.in.readBoolean();
            int[] box = {w.in.readBoolean() ? 1 : 0, w.in.readInt(), w.in.readInt(), w.in.readInt(), w.in.readInt()};
            this.menu = box[0] == 1 ? box : null;
            if (!old) {
                this.title = title;
                this.report = report;
            }
        }

        void frame(String from, int room, int w, int h) throws IOException {
            if (!from.equals(this.file)) {
                Path f = Path.of(from);
                try (FileChannel c = FileChannel.open(f, StandardOpenOption.READ)) {
                    this.shared = c.map(MapMode.READ_ONLY, 0L, room * 4L).asIntBuffer();
                }

                this.file = from;
                if (linux()) {
                    Files.deleteIfExists(f);
                } else {
                    f.toFile().deleteOnExit();
                }
            }

            if (this.pixels.length != w * h) {
                this.pixels = new int[w * h];
            }

            this.shared.clear().get(this.pixels);
            this.send("seen");
            if (this.sink != null) {
                this.sink.frame(this.pixels, w, h);
            }
        }

        @Override
        public boolean gone() {
            return FarEngine.this.dead;
        }

        @Override
        public synchronized void navigate(String url, String referrer) {
            this.title = null;
            this.report = null;
            this.send("navigate", ++this.turn, url, referrer);
        }

        @Override
        public void close() {
            FarEngine.this.pages.remove(this.id);
            this.send("close");
        }

        @Override
        public void call(String method, String args, Consumer<String> then) {
            int q = then == null ? -1 : FarEngine.this.ids.incrementAndGet();
            if (then != null) {
                FarEngine.this.calls.put(q, then);
            }

            if (!FarEngine.this.wire.send("call", this.id, q, method, args) && then != null && FarEngine.this.calls.remove(q) != null) {
                then.accept(null);
            }
        }

        @Override
        public boolean menuAt(int x, int y) {
            int[] m = this.menu;
            return m != null && (x < 0 || x >= m[1] && x < m[1] + m[3] && y >= m[2] && y < m[2] + m[4]);
        }

        @Override
        public void view(int width, int h, double scale) {
            this.send("view", width, h, scale);
        }

        @Override
        public void resize(int w, int h) {
            this.send("view", w, h, 0.0);
        }

        @Override
        public void script(String js) {
            this.send("script", js);
        }

        @Override
        public void preload(String js) {
            this.send("preload", js);
        }

        @Override
        public void zoom(double lvl) {
            this.send("zoom", lvl);
        }

        @Override
        public void focus(boolean on) {
            this.send("focus", on);
        }

        @Override
        public void hidden(boolean hidden) {
            this.send("hidden", hidden);
        }

        @Override
        public void click(int x, int y) {
            this.send("click", x, y);
        }

        @Override
        public void press(int x, int y) {
            this.send("press", x, y);
        }

        @Override
        public void drag(int x, int y) {
            this.send("drag", x, y);
        }

        @Override
        public void release(int x, int y) {
            this.send("release", x, y);
        }

        @Override
        public void back() {
            this.send("back");
        }

        @Override
        public void forward() {
            this.send("forward");
        }

        @Override
        public void reload() {
            this.error = null;
            this.send("reload");
        }

        @Override
        public void stopLoading() {
            this.send("stopLoading");
        }

        @Override
        public void repaint() {
            this.send("repaint");
        }

        @Override
        public String report() {
            return this.report;
        }

        @Override
        public String title() {
            return this.title;
        }

        @Override
        public String url() {
            return this.url;
        }

        @Override
        public String address() {
            return this.address;
        }

        @Override
        public String loadError() {
            return this.error;
        }

        @Override
        public boolean loading() {
            return this.loading;
        }

        @Override
        public boolean canGoBack() {
            return this.canGoBack;
        }

        @Override
        public boolean canGoForward() {
            return this.canGoForward;
        }
    }
}
