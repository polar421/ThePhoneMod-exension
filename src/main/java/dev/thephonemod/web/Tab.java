package dev.thephonemod.web;

import com.google.gson.JsonObject;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.games.Rewards;
import dev.thephonemod.media.Images;
import dev.thephonemod.media.WebCamera;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;

public final class Tab implements WebPage.Host {
    private static int ids;

    public final int id = ++ids;
    public final boolean secret;
    final boolean discord;
    public volatile String url = "";
    public volatile String title = "";
    public WebPage page;
    public final Images.LiveTexture picture;
    public final Images.LiveTexture small;
    public volatile boolean painted;
    public volatile long paints;
    public long seen = System.currentTimeMillis();
    public Tab from;
    public volatile boolean full;
    public volatile boolean crashed;
    public volatile WebPage.Pick pick;
    public final Deque<Ask> asks = new ArrayDeque<>();
    public List<String> fileKinds;
    public boolean manyFiles;
    public Consumer<List<String>> files;
    String typed;
    private boolean triedSearch;
    double returnTo;
    private String visited = "";
    private int[] last;
    private int lastW;
    private int lastH;
    private long wrongSince;
    private final Map<String, Shot> shots = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Shot> e) {
            if (this.size() > 6) {
                e.getValue().texture.clear();
                return true;
            }

            return false;
        }
    };
    private volatile String shownUrl = "";
    private final List<Visit> past = new ArrayList<>();
    private int here = -1;
    private int base;
    private int mine;
    private boolean fresh = true;
    private WebPage.Spot spot;
    private volatile int wentBy;
    private long wentAt;
    private int crashes;
    long touchedAt;
    boolean micAllowed;
    private boolean cameraAllowed;
    volatile int micState;
    public volatile String[] shared;
    public volatile String videoTrouble = "";
    private final Map<String, Popup> popups = new HashMap<>();
    private Popup link;
    JsonObject form;

    public static final class Shot {
        public final Images.LiveTexture texture = new Images.LiveTexture("thephonemod/safari_shot_" + ++ids, true);
    }

    public static final class Visit {
        String key;
        public String url;
        public String title;
        double y;

        Visit(String key, String url, String title) {
            this.key = key;
            this.url = url;
            this.title = title == null ? "" : title;
        }
    }

    public enum Kind {
        ALERT,
        CONFIRM,
        PROMPT,
        SIGN_IN,
        DOWNLOAD,
        POPUP,
        MIC,
        CAMERA
    }

    public static final class Ask {
        public final Kind kind;
        public final String title;
        public final String message;
        public final String preset;
        private final Consumer<String[]> answer;
        private boolean done;

        Ask(Kind kind, String title, String msg, String preset, Consumer<String[]> resp) {
            this.kind = kind;
            this.title = title;
            this.message = msg;
            this.preset = preset == null ? "" : preset;
            this.answer = resp;
        }

        void answer(String[] with) {
            if (!this.done) {
                this.done = true;
                this.answer.accept(with);
            }
        }
    }

    Tab(boolean secret) {
        this(secret, false);
    }

    Tab(boolean secret, boolean discord) {
        this.secret = secret;
        this.discord = discord;
        this.picture = new Images.LiveTexture("thephonemod/safari_" + this.id, true);
        this.small = new Images.LiveTexture("thephonemod/safari_small_" + this.id, true);
    }

    public boolean blank() {
        return this.url.isEmpty();
    }

    public String name() {
        return this.blank() ? "Start Page" : this.title == null || this.title.isBlank() ? Address.shown(this.url) : this.title;
    }

    private static void game(Runnable r) {
        Minecraft.getInstance().execute(r);
    }

    public Ask asking() {
        return this.asks.peek();
    }

    public void answer(String[] with) {
        Ask a = this.asks.poll();
        if (a != null) {
            a.answer(with);
        }
    }

    @Override
    public void picture(int[] argb, int w, int height) {
        synchronized (this.small) {
            this.last = argb;
            this.lastW = w;
            this.lastH = height;
        }

        this.picture.setArgb(argb, w, height);
        this.painted = true;
        this.paints++;
    }

    void checkSize(double wide, double high, long now) {
        if (this.page == null || !this.painted || Math.abs(this.lastW - wide) < 3.0 && Math.abs(this.lastH - high) < 3.0) {
            this.wrongSince = 0L;
        } else if (this.wrongSince == 0L) {
            this.wrongSince = now;
        } else if (now - this.wrongSince > 90L) {
            this.wrongSince = now;
            this.page.repaint();
        }
    }

    private void half(Images.LiveTexture into) {
        synchronized (this.small) {
            int[] px = this.last;
            if (px == null || !this.painted) {
                return;
            }

            int w = this.lastW / 2;
            int h = this.lastH / 2;
            int[] out = new int[w * h];

            for (int y = 0; y < h; y++) {
                int a = y * 2 * this.lastW;
                int b = a + this.lastW;

                for (int x = 0; x < w; x++) {
                    int p = px[a + x * 2];
                    int q = px[a + x * 2 + 1];
                    int r = px[b + x * 2];
                    int s = px[b + x * 2 + 1];
                    out[y * w + x] = 0xFF000000
                        | ((p & 0xFF00FF) + (q & 0xFF00FF) + (r & 0xFF00FF) + (s & 0xFF00FF) >>> 2) & 0xFF00FF
                        | ((p & 0xFF00) + (q & 0xFF00) + (r & 0xFF00) + (s & 0xFF00) >>> 2) & 0xFF00;
                }
            }

            into.setArgb(out, w, h);
        }
    }

    public void touchedNow() {
        this.touchedAt = System.currentTimeMillis();
    }

    public void snap() {
        if (!this.blank()) {
            this.half(this.small);
        }
    }

    public Images.LiveTexture shot(String url) {
        Shot s = this.shots.get(Address.plain(url));
        return s != null && s.texture.prepare() ? s.texture : null;
    }

    void forgetPictures() {
        this.picture.clear();
        this.small.clear();
        this.shots.values().forEach(s -> s.texture.clear());
        this.shots.clear();
        this.painted = false;
        synchronized (this.small) {
            this.last = null;
        }
    }

    public void go(String to) {
        this.touchedAt = System.currentTimeMillis();
        this.typed = null;
        this.triedSearch = false;
        this.start(to);
    }

    void goTyped(String to, String typed) {
        this.go(to);
        this.typed = typed;
    }

    private void start(String to) {
        this.url = to;
        this.title = "";
        this.crashed = false;
        this.full = false;
        this.pick = null;
        this.returnTo = 0.0;
        this.dropAsks();
        if (this.page != null) {
            this.page.load(to);
        } else {
            this.cut(this.here + 1);
            this.past.add(new Visit(null, to, ""));
            this.here = this.past.size() - 1;
        }

        Safari.tabsChanged();
    }

    private void cut(int sz) {
        while (this.past.size() > Math.max(0, sz)) {
            this.past.remove(this.past.size() - 1);
        }
    }

    void began() {
        if (this.past.isEmpty()) {
            this.past.add(new Visit(null, this.url, this.title));
            this.here = 0;
        }

        this.base = Math.max(0, this.here);
        this.mine = 1;
        this.fresh = true;
        this.spot = null;
    }

    private void arrived(WebPage.Spot s) {
        this.spot = s;
        int at = -1;

        for (int i = this.base; i < this.past.size() && i < this.base + this.mine; i++) {
            if (s.key().equals(this.past.get(i).key) && (at < 0 || Math.abs(i - this.here) < Math.abs(at - this.here))) {
                at = i;
            }
        }

        if (at < 0 && this.fresh && s.count() <= 1) {
            at = this.base;
        } else if (at < 0) {
            at = s.count() >= 50 ? this.here + 1 : Math.max(this.base, this.base + s.count() - 1);
            this.cut(at);

            while (this.past.size() < at) {
                Visit v = this.past.get(this.past.size() - 1);
                this.past.add(new Visit(v.key, v.url, v.title));
            }

            this.past.add(new Visit(s.key(), s.url(), ""));
            this.mine = this.past.size() - this.base;
            int over = this.mine - 50;
            if (over > 0) {
                this.base += over;
                this.mine -= over;
            }

            if (this.past.size() > 120) {
                this.past.remove(0);
                this.base--;
                at--;
            }
        }

        this.fresh = false;
        this.here = at;
        Visit v = this.past.get(at);
        v.key = s.key();
        v.url = s.url();
    }

    private int next(boolean back) {
        if (this.page != null && (back ? this.page.canGoBack() : this.page.canGoForward())) {
            int i = this.here + (back ? -1 : 1);
            return i < this.past.size() ? i : -1;
        }

        int i = this.page == null ? this.here + (back ? -1 : 1) : back ? this.base - 1 : this.base + this.mine;
        return i < this.past.size() ? i : -1;
    }

    public boolean canGo(boolean back) {
        return this.next(back) >= 0 || this.page != null && (back ? this.page.canGoBack() : this.page.canGoForward());
    }

    public void go(boolean back) {
        this.touchedNow();
        if (this.page != null && (back ? this.page.canGoBack() : this.page.canGoForward())) {
            this.wentBy = back ? -1 : 1;
            this.wentAt = System.currentTimeMillis();
            if (back) {
                this.page.back();
            } else {
                this.page.forward();
            }
        } else {
            int i = this.next(back);
            if (i >= 0) {
                this.goTo(this.past.get(i));
            }
        }
    }

    public Visit peek(boolean back) {
        int i = this.next(back);
        return i < 0 ? null : this.past.get(i);
    }

    public List<Visit> visits(boolean back) {
        List<Visit> l = new ArrayList<>();
        Visit last = this.here >= 0 && this.here < this.past.size() ? this.past.get(this.here) : null;

        for (int i = this.here + (back ? -1 : 1); i >= 0 && i < this.past.size(); i += back ? -1 : 1) {
            Visit v = this.past.get(i);
            if (last == null || v.key == null || !v.key.equals(last.key)) {
                l.add(v);
            }

            last = v;
        }

        return l;
    }

    public void goTo(Visit v) {
        int i = this.past.indexOf(v);
        if (i < 0 || i == this.here) {
            return;
        }

        this.touchedNow();
        if (this.page != null && i >= this.base && i < this.base + this.mine) {
            this.page.jump(i - this.here);
            return;
        }

        WebPage p = this.page;
        this.dropAsks();
        this.page = null;
        this.crashed = false;
        this.typed = null;
        this.here = i;
        this.url = v.url;
        this.title = v.title;
        this.returnTo = v.y;
        this.micState = 0;
        if (p != null) {
            p.close();
        }

        Safari.tabsChanged();
    }

    void forgetPast() {
        Visit v = this.here >= 0 && this.here < this.past.size() ? this.past.get(this.here) : null;
        this.past.clear();
        this.here = -1;
        if (v != null) {
            this.past.add(v);
            this.here = 0;
        }

        this.sleep();
        this.shots.values().forEach(s -> s.texture.clear());
        this.shots.clear();
    }

    List<String[]> keepPast() {
        List<String[]> l = new ArrayList<>();

        for (int i = Math.max(0, this.here - 20); i < this.past.size() && i <= this.here + 10; i++) {
            Visit v = this.past.get(i);
            l.add(new String[]{v.url, v.title, String.valueOf(Math.round(v.y)), i == this.here ? "1" : ""});
        }

        return l;
    }

    void takePast(List<String[]> l) {
        for (String[] v : l) {
            if (v != null && v.length == 4 && v[0] != null && (Address.web(v[0]) || "1".equals(v[3]))) {
                Visit x = new Visit(null, v[0], v[1]);
                try {
                    x.y = Double.parseDouble(v[2]);
                } catch (RuntimeException ignored) {
                }

                this.past.add(x);
                if ("1".equals(v[3])) {
                    this.here = this.past.size() - 1;
                }
            }
        }

        if (this.here < 0 || !this.past.get(this.here).url.equals(this.url)) {
            this.past.clear();
            this.here = -1;
        }
    }

    private void dropAsks() {
        while (!this.asks.isEmpty()) {
            this.answer(null);
        }

        if (this.files != null) {
            Consumer<List<String>> f = this.files;
            this.files = null;
            f.accept(null);
        }
    }

    public void reload() {
        this.crashed = false;
        if (this.page != null) {
            if (this.page.error() != null || !this.page.started) {
                this.page.load(this.url);
            } else {
                this.page.reload();
            }
        }
    }

    void follow() {
        WebPage p = this.page;
        if (p == null) {
            return;
        }

        String error = p.error();
        WebPage.Spot s = p.spot;
        if (s != null && !s.equals(this.spot) && !s.url().isEmpty()) {
            this.arrived(s);
            this.wentBy = 0;
            Safari.tabsChanged();
        } else if (this.wentBy != 0 && p.loading()) {
            this.wentBy = 0;
        } else if (this.wentBy != 0 && System.currentTimeMillis() - this.wentAt > 350L) {
            p.jump(this.wentBy);
            this.wentBy = 0;
        }

        if (error != null && !p.url.isEmpty()) {
            this.url = p.url;
        }

        if (error != null && this.typed != null && !this.triedSearch) {
            this.triedSearch = true;
            String t = this.typed;
            if (error.contains("NAME_NOT_RESOLVED") && !Address.web(t) && !t.contains("/")) {
                this.start(Address.searchFor(t));
                return;
            }

            if ((error.contains("CONNECTION_REFUSED") || error.contains("SSL_PROTOCOL") || error.contains("CONNECTION_CLOSED")) && this.url.startsWith("https://") && !Address.web(t)) {
                this.start("http://" + this.url.substring(8));
                return;
            }
        }

        if (p.started && error == null && !p.url.isEmpty()) {
            boolean moved = !p.url.equals(this.url);
            boolean named = !p.title.equals(this.title);
            this.url = p.url;
            this.title = p.title;
            if (this.here >= 0 && this.here < this.past.size()) {
                Visit v = this.past.get(this.here);
                if (v.url.equals(this.url)) {
                    v.title = this.title;
                    v.y = p.scrollY;
                }
            }

            if (moved && this.link != null) {
                this.link.moved(this.url);
            }

            if (moved || named) {
                Safari.tabsChanged();
            }

            if (Address.web(this.url) && !this.visited.equals(this.url)) {
                this.visited = this.url;
                if (!this.discord) {
                    Rewards.count("pages");
                }

                if (this.keeps()) {
                    WebStore.visit(this.url, this.title);
                }

                this.settle();
            } else if (named && this.keeps()) {
                WebStore.titled(this.url, this.title);
            }

            if (!p.icon.isEmpty() && p.stage.equals("complete")) {
                SiteIcons.found(this.url, p.icon, this.keeps());
            }

            if (this.returnTo > 0.0 && p.scrollMax >= this.returnTo && !p.stage.equals("loading")) {
                p.ask("scrollTo(0," + this.returnTo + ")", null);
                this.returnTo = 0.0;
            }
        }
    }

    void settle() {
        if (this.page != null) {
            this.page.zoom(WebStore.zoom(Address.host(this.url)));
        }
    }

    @Override
    public void started(String to) {
        String before = this.shownUrl;
        this.shownUrl = to;
        this.wentBy = 0;
        if (Address.web(before) && this.painted && !Address.same(before, to)) {
            Shot s = new Shot();
            this.half(s.texture);
            game(() -> {
                Shot old = this.shots.put(Address.plain(before), s);
                if (old != null) {
                    old.texture.clear();
                }
            });
        }

        game(() -> {
            this.full = false;
            this.pick = null;
            this.micAllowed = false;
            WebCamera.stop(this.page);
            this.videoTrouble = "";
            this.popups.values().removeIf(p -> p.tab == null);
        });
    }

    boolean linked() {
        return this.link != null || this.popups.values().stream().anyMatch(p -> p.tab != null);
    }

    void unlink() {
        if (this.link != null) {
            this.link.closed();
            this.link = null;
        }
    }

    JsonObject opened() {
        if (this.link != null) {
            return this.link.about();
        }

        return this.from == null ? null : new JsonObject();
    }

    @Override
    public void window(JsonObject o) {
        game(() -> {
            String id = o.get("id").getAsString();
            if (this.link != null && this.link.id.equals(id)) {
                this.link.heard(this, o);
                return;
            }

            Popup p = this.popups.get(id);
            switch (o.get("k").getAsString()) {
                case "open" -> {
                    if (p == null && this.page != null && this.popups.size() < 40) {
                        p = new Popup(this, this.page, o);
                        this.popups.put(id, p);
                        if (o.has("url")) {
                            this.openWindow(p, o);
                        }
                    }
                }
                case "go" -> {
                    if (p != null) {
                        this.openWindow(p, o);
                    }
                }
                case "message" -> {
                    if (p != null && p.tab != null && p.tab.page != null && !p.lone) {
                        p.tab.page.tell(o);
                    }
                }
                case "close" -> {
                    if (p != null && p.tab != null) {
                        Safari.close(p.tab);
                    } else if (id.isEmpty() && this.from != null) {
                        Safari.close(this);
                    }
                }
                case "focus" -> {
                    if (p != null) {
                        Safari.show(p.tab);
                    }
                }
                default -> {
                }
            }
        });
    }

    void forget(Popup p) {
        this.popups.remove(p.id);
    }

    private static boolean opens(String to) {
        return Address.web(to) || to.startsWith("data:") || to.startsWith("blob:") || to.startsWith("file:");
    }

    private void openWindow(Popup p, JsonObject o) {
        String to = o.get("url").getAsString();
        JsonObject f = o.has("fields") ? o : null;
        if (!opens(to)) {
            p.closed();
            return;
        }

        if (p.tab != null) {
            Tab t = p.tab;
            if (f != null && t.page != null) {
                t.page.close();
                t.page = null;
            }

            t.form = f;
            t.go(to);
            Safari.show(t);
            return;
        }

        this.askPopup(to, p.asked, () -> {
            Tab t = Safari.open("", this, this.secret, false);
            t.link = p;
            t.form = f;
            p.tab = t;
            t.go(to);
            Safari.show(t);
        }, p::closed);
    }

    private void askPopup(String to, boolean asked, Runnable yes, Runnable no) {
        if (asked || System.currentTimeMillis() - this.touchedAt < 1200L || !Safari.blockPopups()) {
            yes.run();
        } else if (this.asks.stream().noneMatch(a -> a.kind == Kind.POPUP)) {
            this.asks.add(new Ask(Kind.POPUP, "This site is attempting to open a pop-up window", Address.shown(to), null, a -> (a != null ? yes : no).run()));
        } else {
            no.run();
        }
    }

    @Override
    public void video(String trouble) {
        this.videoTrouble = trouble;
    }

    @Override
    public void closed() {
        game(() -> {
            if (this.page != null) {
                this.page = null;
                this.crashed = true;
                this.dropAsks();
                if (this.from != null) {
                    Safari.close(this);
                }
            }
        });
    }

    @Override
    public void popup(String to, boolean asked) {
        game(() -> {
            if (to.matches("(?i)(mailto|tel|sms):.*")) {
                if ((asked || System.currentTimeMillis() - this.touchedAt < 1200L) && this.asks.isEmpty()) {
                    this.asks.add(new Ask(Kind.POPUP, "Open this link outside of Minecraft?", to.replaceFirst("[?].*", ""), null, a -> {
                        if (a != null) {
                            Compat.openUrl(to);
                        }
                    }));
                }
            } else if (opens(to)) {
                this.askPopup(to, asked, () -> Safari.open(to, this, this.secret, true), () -> {
                });
            }
        });
    }

    @Override
    public void dialog(int kind, String from, String message, String preset, BiConsumer<Boolean, String> answer) {
        game(() -> this.asks.addFirst(
            new Ask(
                kind == 0 ? Kind.ALERT : kind == 1 ? Kind.CONFIRM : Kind.PROMPT, Address.shown(from), message, preset, a -> answer.accept(a != null, a == null || a.length == 0 ? null : a[0])
            )
        ));
    }

    @Override
    public void dialogGone() {
        game(() -> this.asks.removeIf(a -> a.done || a.kind == Kind.ALERT && this.page == null));
    }

    @Override
    public void fullscreen(boolean on) {
        game(() -> this.full = on);
    }

    @Override
    public void download(String from, String name, String typ, long size, Consumer<String> answer) {
        game(() -> {
            boolean empty = this.page != null && !this.page.started;
            String site = Address.shown(this.from != null && empty ? this.from.url : this.url);
            Tab where = this;
            if (empty && this.from != null && Safari.all().contains(this.from)) {
                where = this.from;
                Safari.show(this.from);
            }

            String clean = Downloads.clean(name);
            where.asks.add(new Ask(Kind.DOWNLOAD, "Do you want to download “" + clean + "” on “" + site + "”?", Downloads.size(size), clean, a -> {
                if (a != null) {
                    answer.accept(Downloads.start(from, clean, size));
                } else {
                    answer.accept(null);
                }

                if (empty && this.from != null) {
                    Downloads.closeAfter(this, a == null);
                }
            }));
        });
    }

    @Override
    public void downloading(int id, String from, String path, long done, long size, int state) {
        game(() -> Downloads.progress(id, from, path, done, size, state));
    }

    @Override
    public void files(boolean many, List<String> kinds, Consumer<List<String>> answer) {
        game(() -> {
            this.dropAsks();
            this.manyFiles = many;
            this.fileKinds = kinds;
            this.files = answer;
        });
    }

    @Override
    public void signIn(String host, String to, BiConsumer<String, String> answer) {
        game(() -> this.asks.add(
            new Ask(Kind.SIGN_IN, "Log in to " + host, to.startsWith("https:") ? "Your login information will be sent securely." : "Your password will be sent unencrypted.", null, a -> answer.accept(a == null ? null : a[0], a == null ? null : a[1]))
        ));
    }

    @Override
    public void pick(WebPage.Pick p) {
        this.pick = p;
    }

    @Override
    public void share(String link, String text, String name) {
        if (System.currentTimeMillis() - this.touchedAt < 5000L) {
            this.shared = new String[]{link, text, name};
        }
    }

    @Override
    public void mic(int st) {
        game(() -> {
            this.micState = st;
            if (st != 1) {
                return;
            }

            String h = Address.fullHost(this.url);
            Boolean known = WebStore.mic(h);
            if (known != null) {
                this.micAnswer(known);
            } else if (this.asks.stream().noneMatch(a -> a.kind == Kind.MIC)) {
                this.asks.add(new Ask(Kind.MIC, "“" + Address.shown(this.url) + "” Would Like to Access the Microphone", "", null, a -> {
                    if (!this.secret) {
                        WebStore.mic(h, a != null);
                    }

                    this.micAnswer(a != null);
                }));
            }
        });
    }

    private void micAnswer(boolean yes) {
        if (this.page != null) {
            this.micAllowed = yes;
            this.page.script("window.__plmic&&__plmic." + (yes ? "ok" : "no") + "()");
        }
    }

    // 0 off, 1 asking, 2 on, and 4 more for the back camera
    @Override
    public void camera(int st) {
        game(() -> {
            WebPage p = this.page;
            if (p == null || !this.discord) {
                return;
            }

            boolean back = st > 4;
            int now = st % 4;
            if (now == 0) {
                WebCamera.stop(p);
            } else if (now == 2) {
                WebCamera.start(p, back);
            } else if (this.cameraAllowed) {
                p.script("window.__plcam&&__plcam.ok()");
            } else if (this.asks.stream().noneMatch(a -> a.kind == Kind.CAMERA)) {
                this.asks.add(new Ask(Kind.CAMERA, "“Discord” Would Like to Access the Camera", "The call sees your Minecraft character, never a real camera.", null, a -> {
                    this.cameraAllowed = a != null;
                    p.script("window.__plcam&&__plcam." + (a != null ? "ok" : "no") + "()");
                }));
            }
        });
    }

    boolean calling() {
        return this.discord && (this.micState == 2 || WebCamera.on());
    }

    private boolean keeps() {
        return !this.secret && !this.discord;
    }

    @Override
    public void crashed() {
        game(() -> {
            this.dropAsks();
            WebPage p = this.page;
            this.page = null;
            if (p != null) {
                WebCamera.stop(p);
                p.close();
            }

            this.crashed = ++this.crashes > 1;
            this.micState = 0;
        });
    }

    void sleep() {
        WebPage p = this.page;
        if (p != null) {
            WebCamera.stop(p);
            this.snap();
            this.returnTo = p.scrollY;
            this.dropAsks();
            this.page = null;
            this.full = false;
            this.pick = null;
            this.micState = 0;
            p.close();
        }
    }

    void close() {
        this.sleep();
        this.forgetPictures();
    }
}
