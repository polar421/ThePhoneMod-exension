package dev.thephonemod.browser.impl;

import dev.thephonemod.browser.api.Engine;
import dev.thephonemod.browser.api.Wire;
import java.awt.Rectangle;
import java.io.DataInputStream;
import java.io.File;
import java.io.IOException;
import java.net.Socket;
import java.nio.IntBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileChannel.MapMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class Host {
    private final Wire wire;
    private final CefEngine engine = new CefEngine();
    private final Path frames;
    private final Map<Integer, Open> open = new ConcurrentHashMap<>();
    private final Map<Integer, BiConsumer<Boolean, List<String>>> asked = new ConcurrentHashMap<>();
    private final AtomicInteger questions = new AtomicInteger();

    private Host(Wire wire, Path frames) {
        this.wire = wire;
        this.frames = frames;
    }

    public static void main(String[] a) throws Exception {
        DataInputStream game = new DataInputStream(System.in);
        int port = game.readInt();
        String word = game.readUTF();
        System.setOut(System.err);
        Thread leash = new Thread(() -> {
            try {
                while (game.read() >= 0) {
                }
            } catch (IOException ignored) {
            }

            Runtime.getRuntime().halt(0);
        }, "leash");
        leash.setDaemon(true);
        leash.start();
        Host h = new Host(new Wire(new Socket(Wire.here(), port)), Path.of(a[2]));
        h.wire.send(word, 0);
        try {
            h.engine.switches.putAll(switches(a[3].equals("safe")));
            h.engine.start(new File(a[0]), new File(a[1]), s -> h.wire.send("log", 0, s));
        } catch (Throwable t) {
            t.printStackTrace();
            h.wire.send("failed", 0, t.getMessage() == null ? t.toString() : t.getMessage());
            Runtime.getRuntime().halt(1);
        }

        h.wire.send("ready", 0);
        Thread news = new Thread(h::watch, "news");
        news.setDaemon(true);
        news.start();
        try {
            h.listen();
        } finally {
            Runtime.getRuntime().halt(0);
        }
    }

    private static Map<String, String> switches(boolean safe) {
        if (!System.getProperty("os.name", "").toLowerCase().contains("linux")) {
            return safe ? Map.of("disable-gpu", "") : Map.of();
        }

        String display = System.getenv("DISPLAY");
        if (safe) {
            return Map.of("ozone-platform", "headless", "password-store", "basic", "disable-gpu", "", "disable-gpu-compositing", "");
        }

        return Map.of("ozone-platform", display == null || display.isEmpty() ? "headless" : "x11", "password-store", "basic");
    }

    private void watch() {
        try {
            while (true) {
                Thread.sleep(30L);
                this.open.values().forEach(Open::tell);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void listen() throws IOException {
        while (true) {
            String what = this.wire.in.readUTF();
            int id = this.wire.in.readInt();
            switch (what) {
                case "open" -> {
                    String url = this.wire.text();
                    String referrer = this.wire.text();
                    int w = this.wire.in.readInt();
                    int h = this.wire.in.readInt();
                    Open o = new Open(id);
                    o.page = this.engine.open(url, referrer, w, h, o::paint);
                    this.open.put(id, o);
                }
                case "tab" -> {
                    int w = this.wire.in.readInt();
                    int h = this.wire.in.readInt();
                    double scale = this.wire.in.readDouble();
                    boolean secret = this.wire.in.readBoolean();
                    Open o = new Open(id);
                    this.open.put(id, o);
                    o.page = this.engine.tab(w, h, scale, secret, o::paint, o);
                }
                case "answer" -> {
                    boolean ok = this.wire.in.readBoolean();
                    List<String> said = this.wire.texts();
                    BiConsumer<Boolean, List<String>> q = this.asked.remove(id);
                    if (q != null) {
                        q.accept(ok, said);
                    }
                }
                case "forget" -> this.engine.forgetSecrets();
                case "stop" -> {
                    try {
                        this.engine.stop();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }

                    return;
                }
                default -> this.forPage(what, this.open.get(id));
            }
        }
    }

    private void forPage(String what, Open o) throws IOException {
        if (o == null) {
            o = new Open(-1);
        }

        Engine.Page p = o.page;
        switch (what) {
            case "seen" -> o.seen();
            case "navigate" -> {
                int turn = this.wire.in.readInt();
                String url = this.wire.text();
                String referrer = this.wire.text();
                o.with(x -> x.navigate(url, referrer));
                o.turn = turn;
            }
            case "view" -> {
                int w = this.wire.in.readInt();
                int h = this.wire.in.readInt();
                double scale = this.wire.in.readDouble();
                o.with(x -> {
                    if (scale > 0.0) {
                        ((Engine.Tab)x).view(w, h, scale);
                    } else {
                        x.resize(w, h);
                    }
                });
            }
            case "call" -> {
                int id = this.wire.in.readInt();
                String method = this.wire.text();
                String args = this.wire.text();
                if (p instanceof Engine.Tab t) {
                    t.call(method, args, id < 0 ? null : r -> this.wire.send("result", id, r));
                } else {
                    this.wire.send("result", id, (Object)null);
                }
            }
            case "script" -> {
                String js = this.wire.text();
                o.with(x -> x.script(js));
            }
            case "preload" -> {
                String js = this.wire.text();
                o.with(x -> x.preload(js));
            }
            case "zoom" -> {
                double level = this.wire.in.readDouble();
                o.with(x -> x.zoom(level));
            }
            case "focus" -> {
                boolean on = this.wire.in.readBoolean();
                o.with(x -> x.focus(on));
            }
            case "hidden" -> {
                boolean on = this.wire.in.readBoolean();
                o.with(x -> x.hidden(on));
            }
            case "click", "press", "drag", "release" -> {
                int x = this.wire.in.readInt();
                int y = this.wire.in.readInt();
                o.with(q -> {
                    switch (what) {
                        case "click" -> q.click(x, y);
                        case "press" -> q.press(x, y);
                        case "drag" -> q.drag(x, y);
                        default -> q.release(x, y);
                    }
                });
            }
            case "back" -> o.with(Engine.Page::back);
            case "forward" -> o.with(Engine.Page::forward);
            case "reload" -> o.with(Engine.Page::reload);
            case "stopLoading" -> o.with(Engine.Page::stopLoading);
            case "repaint" -> o.with(Engine.Page::repaint);
            case "close" -> {
                this.open.remove(o.id);
                o.with(Engine.Page::close);
            }
            default -> throw new IOException("the game said " + what);
        }
    }

    private final class Open implements Engine.Events {
        final int id;
        volatile Engine.Page page;
        volatile int turn;
        private List<Object> told;
        private IntBuffer shared;
        private String file;
        private boolean busy;
        private int[] late = new int[0];
        private int lateW;
        private int lateH;

        Open(int id) {
            this.id = id;
        }

        void with(Consumer<Engine.Page> what) {
            Engine.Page p = this.page;
            if (p != null) {
                try {
                    what.accept(p);
                } catch (RuntimeException e) {
                    e.printStackTrace();
                }
            }
        }

        void tell() {
            Engine.Page p = this.page;
            if (p == null) {
                return;
            }

            int turn = this.turn;
            Rectangle menu = Host.this.engine.menu(p);
            List<Object> now = Arrays.asList(
                turn, p.title(), p.report(), p.address(), p.url(), p.loadError(), p.loading(), p.canGoBack(), p.canGoForward(),
                menu != null, menu == null ? 0 : menu.x, menu == null ? 0 : menu.y, menu == null ? 0 : menu.width, menu == null ? 0 : menu.height
            );
            synchronized (this) {
                if (!now.equals(this.told)) {
                    this.told = now;
                    Host.this.wire.send("state", this.id, now.toArray());
                }
            }
        }

        private final Object picture = new Object();

        void paint(int[] argb, int w, int h) {
            synchronized (this.picture) {
                if (!this.busy) {
                    this.show(argb, w, h);
                    return;
                }

                int n = w * h;
                if (this.late.length != n) {
                    this.late = new int[n];
                }

                System.arraycopy(argb, 0, this.late, 0, n);
                this.lateW = w;
                this.lateH = h;
            }
        }

        void seen() {
            synchronized (this.picture) {
                this.busy = false;
                if (this.lateW > 0) {
                    int w = this.lateW;
                    this.lateW = 0;
                    this.show(this.late, w, this.lateH);
                }
            }
        }

        private void show(int[] argb, int w, int h) {
            int n = w * h;
            try {
                if (this.shared == null || this.shared.capacity() < n) {
                    Path f = Files.createTempFile(Host.this.frames, "thephonemod", ".frame");
                    try (FileChannel c = FileChannel.open(f, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
                        this.shared = c.map(MapMode.READ_WRITE, 0L, n * 4L).asIntBuffer();
                    }

                    this.file = f.toString();
                }
            } catch (IOException e) {
                e.printStackTrace();
                return;
            }

            this.shared.clear().put(argb, 0, n);
            this.busy = Host.this.wire.send("frame", this.id, this.file, this.shared.capacity(), w, h);
        }

        private int ask(BiConsumer<Boolean, List<String>> then) {
            int q = Host.this.questions.incrementAndGet();
            Host.this.asked.put(q, then);
            return q;
        }

        private void say(String what, Object... parts) {
            this.tell();
            Host.this.wire.send(what, this.id, parts);
        }

        @Override
        public void ready() {
            this.say("created");
        }

        @Override
        public void message(String str) {
            this.say("message", str);
        }

        @Override
        public void started(String url) {
            this.say("started", url);
        }

        @Override
        public void address(String url) {
            this.say("address", url);
        }

        @Override
        public void popup(String url, boolean asked) {
            this.say("popup", url, asked);
        }

        @Override
        public void dialog(int kind, String from, String msg, String preset, BiConsumer<Boolean, String> ans) {
            this.say("dialog", this.ask((ok, s) -> ans.accept(ok, s == null ? null : s.get(0))), kind, from, msg, preset);
        }

        @Override
        public void dialogGone() {
            this.say("dialogGone");
        }

        @Override
        public void fullscreen(boolean on) {
            this.say("fullscreen", on);
        }

        @Override
        public void download(String url, String name, String typ, long sz, Consumer<String> resp) {
            this.say("download", this.ask((ok, s) -> resp.accept(s == null ? null : s.get(0))), url, name, typ, sz);
        }

        @Override
        public void downloading(int id, String url, String where, long done, long sz, int st) {
            this.say("downloading", id, url, where, done, sz, st);
        }

        @Override
        public void files(boolean many, List<String> kinds, Consumer<List<String>> answer) {
            this.say("files", this.ask((ok, s) -> answer.accept(s)), many, kinds);
        }

        @Override
        public void signIn(String host, String realm, BiConsumer<String, String> resp) {
            this.say("signIn", this.ask((ok, s) -> resp.accept(s == null ? null : s.get(0), s == null ? null : s.get(1))), host, realm);
        }

        @Override
        public void crashed() {
            this.say("crashed");
        }

        @Override
        public void closed() {
            this.say("closed");
        }

        @Override
        public void news(String name, String what) {
            Host.this.wire.send("news", this.id, name, what);
        }
    }
}
