package dev.phonelink.autoplay;

import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.compat.PhoneFonts;
import dev.thephonemod.net.Directory;
import dev.thephonemod.ui.Gfx;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Adds an Add all button to the All players list and sends requests in a slow, stoppable queue. */
public final class DirectoryAddAll {
    private static final long SEND_INTERVAL_MS = 100L;
    private static final long LOAD_INTERVAL_MS = 150L;
    private static final long TOAST_INTERVAL_MS = 1000L;
    private static final long CONFIRM_TIMEOUT_MS = 6000L;

    private record Target(UUID id, String name, int state) {
    }

    private static final Deque<Target> QUEUE = new ArrayDeque<>();
    private static final Set<UUID> SENT = new HashSet<>();
    private static final Set<UUID> SEEN = new HashSet<>();

    private static boolean visible;
    private static int x1;
    private static int y1;
    private static int x2;
    private static int y2;

    private static boolean active;
    private static String jobFilter = "";
    private static int scanFrom;
    private static int sent;
    private static long nextSendAt;
    private static long nextLoadAt;
    private static long lastToastAt;
    private static boolean confirmPending;
    private static long confirmUntil;

    private DirectoryAddAll() {
    }

    public static void reset() {
        visible = false;
    }

    public static void markSent(UUID id) {
        SENT.add(id);
    }

    public static boolean isSent(UUID id) {
        return SENT.contains(id);
    }

    public static void drawButton(Gfx g, int sx, int sy, int sw) {
        int w = 40;
        int h = 10;
        int x = sx + sw - w - 2;
        int y = sy + 51;
        long now = System.currentTimeMillis();
        if (confirmPending && now >= confirmUntil) {
            confirmPending = false;
        }
        int bg = active ? -50384 : (confirmPending ? -14013902 : -13665034);
        roundRect(g, x, y, w, h, 3, bg);
        String label = active ? "Stop" : (confirmPending ? "Confirm?" : "Add all");
        int tw = PhoneFonts.get().width(label);
        float scale = Math.min(0.55F, (float) (w - 4) / Math.max(1, tw));
        g.textScaled(label, x + (w - tw * scale) / 2.0F, y + Math.round((h - 8.0F * scale) / 2.0F), scale, -1);
        x1 = x;
        y1 = y;
        x2 = x + w;
        y2 = y + h;
        visible = true;
    }

    public static boolean contains(double mx, double my) {
        return visible && Compat.phoneOpen() && inside(mx, my, x1, y1, x2, y2);
    }

    public static boolean click(double mx, double my, int button) {
        if (button != 0 || !visible || !Compat.phoneOpen()) {
            return false;
        }
        if (inside(mx, my, x1, y1, x2, y2)) {
            long now = System.currentTimeMillis();
            if (active) {
                stopByUser();
            } else if (confirmPending && now < confirmUntil) {
                confirmPending = false;
                startAddAll();
            } else {
                confirmPending = true;
                confirmUntil = now + CONFIRM_TIMEOUT_MS;
                toast("Click Confirm to add up to " + AutoPlayConfig.addAllLimit + " players");
            }
            return true;
        }
        return false;
    }

    private static void stopByUser() {
        active = false;
        QUEUE.clear();
        SEEN.clear();
        DebugLog.log("EXT-ADDALL", "Stopped by user");
        if (ThePhoneMod.ui() != null) {
            ThePhoneMod.ui().toast("Stopped adding players");
        }
    }

    private static void startAddAll() {
        active = true;
        jobFilter = Directory.filter == null ? "" : Directory.filter;
        QUEUE.clear();
        SEEN.clear();
        scanFrom = 0;
        sent = 0;
        lastToastAt = 0L;
        nextSendAt = System.currentTimeMillis();
        nextLoadAt = nextSendAt;
        scanPlayers();
        DebugLog.log("EXT-ADDALL", "Start add all limit=" + AutoPlayConfig.addAllLimit);
        if (QUEUE.isEmpty() && Directory.players.size() >= Directory.matching && !Directory.loading) {
            active = false;
            toast("No players to add");
            return;
        }
        toast("Adding up to " + AutoPlayConfig.addAllLimit + " players...");
    }

    public static void tick() {
        long now = System.currentTimeMillis();
        if (!active) {
            if (confirmPending && now >= confirmUntil) {
                confirmPending = false;
            }
            return;
        }
        try {
            Object ui = ThePhoneMod.ui();
            String app = ui == null ? "" : MixinReflect.enumName(ui, "app");
            String filter = Directory.filter == null ? "" : Directory.filter;
            if (ui == null || !Compat.phoneOpen() || !"PLAYERS".equals(app) || !filter.equals(jobFilter)) {
                stop();
                return;
            }
            if (ThePhoneMod.relay == null || !ThePhoneMod.relay.online()) {
                stop();
                return;
            }
            if (Directory.players.size() < scanFrom) {
                scanFrom = 0;
                SEEN.clear();
                QUEUE.clear();
            }
            scanPlayers();
            if (Directory.players.size() < Directory.matching && !Directory.loading && now >= nextLoadAt) {
                Directory.more();
                nextLoadAt = now + LOAD_INTERVAL_MS;
            }
            if (now >= nextSendAt && !QUEUE.isEmpty()) {
                if (sent >= AutoPlayConfig.addAllLimit) {
                    active = false;
                    QUEUE.clear();
                    SEEN.clear();
                    toast("Add limit reached: " + sent + " sent");
                    return;
                }
                Target t = QUEUE.poll();
                nextSendAt = now + SEND_INTERVAL_MS;
                if (eligible(t.id())) {
                    ThePhoneMod.addContact(t.id());
                    SENT.add(t.id());
                    sent++;
                    DebugLog.log("EXT-ADDALL", "Sent contact request " + sent + "/" + AutoPlayConfig.addAllLimit + " to " + t.name());
                }
            }
            boolean loaded = Directory.players.size() >= Directory.matching && !Directory.loading;
            if (loaded && QUEUE.isEmpty() && scanFrom >= Directory.players.size()) {
                active = false;
                DebugLog.log("EXT-ADDALL", "Finished sent=" + sent);
                toast(sent == 0 ? "No players to add" : "Sent " + sent + " contact request" + (sent == 1 ? "" : "s"));
                return;
            }
            if (sent >= AutoPlayConfig.addAllLimit && QUEUE.isEmpty()) {
                active = false;
                toast("Add limit reached: " + sent + " sent");
                return;
            }
            if (now - lastToastAt >= TOAST_INTERVAL_MS) {
                lastToastAt = now;
                toast("Adding players: " + sent + " sent");
            }
        } catch (Throwable t) {
            stop();
        }
    }

    private static void scanPlayers() {
        while (scanFrom < Directory.players.size()) {
            Directory.Player p = Directory.players.get(scanFrom++);
            if (!SEEN.add(p.id())) {
                continue;
            }
            if (eligible(p.id())) {
                dev.thephonemod.PhoneData.Contact c = ThePhoneMod.data.contacts.get(p.id());
                QUEUE.add(new Target(p.id(), p.name(), c == null ? 0 : c.state));
            }
        }
    }

    private static boolean eligible(UUID id) {
        if (SENT.contains(id)) {
            return false;
        }
        if (ThePhoneMod.data.blocked.containsKey(id)) {
            return false;
        }
        dev.thephonemod.PhoneData.Contact c = ThePhoneMod.data.contacts.get(id);
        return c == null || (!c.mutual() && c.state != 1);
    }

    private static void stop() {
        active = false;
        QUEUE.clear();
        SEEN.clear();
    }

    private static void toast(String text) {
        if (ThePhoneMod.ui() != null) {
            ThePhoneMod.ui().toast(text);
        }
    }

    private static boolean inside(double mx, double my, int a, int b, int c, int d) {
        return mx >= a && mx < c && my >= b && my < d;
    }

    private static void roundRect(Gfx g, int x, int y, int w, int h, int r, int color) {
        int rr = Math.min(r, Math.min(w, h) / 2);
        if (rr <= 0) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        g.fill(x, y + rr, x + w, y + h - rr, color);
        for (int i = 0; i < rr; i++) {
            double dy = rr - i - 0.5;
            int inset = (int) Math.round(rr - Math.sqrt(Math.max(0.0, rr * rr - dy * dy)));
            g.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
            g.fill(x + inset, y + h - 1 - i, x + w - inset, y + h - i, color);
        }
    }
}
