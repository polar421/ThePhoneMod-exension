package dev.phonelink.autoplay;

import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.compat.PhoneFonts;
import dev.thephonemod.ui.Gfx;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Adds an Add button to each row of the All players list. */
public final class PlayerAddOverlay {
    private record Entry(int x1, int y1, int x2, int y2, UUID id, String name, int state) {
    }

    private static final List<Entry> ENTRIES = new ArrayList<>();
    private static final Map<UUID, Long> PENDING = new HashMap<>();

    private PlayerAddOverlay() {
    }

    public static void reset() {
        ENTRIES.clear();
    }

    public static boolean isPending(UUID id) {
        if (id == null) {
            return false;
        }
        if (DirectoryAddAll.isSent(id)) {
            return true;
        }
        Long until = PENDING.get(id);
        if (until == null) {
            return false;
        }
        if (System.currentTimeMillis() >= until) {
            PENDING.remove(id);
            return false;
        }
        return true;
    }

    public static void add(int x1, int y1, int x2, int y2, UUID id, String name, int state) {
        ENTRIES.add(new Entry(x1, y1, x2, y2, id, name, state));
    }

    public static boolean contains(double mx, double my) {
        if (!Compat.phoneOpen()) {
            return false;
        }
        for (int i = ENTRIES.size() - 1; i >= 0; i--) {
            Entry e = ENTRIES.get(i);
            if (inside(mx, my, e)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isBlocked(Map<UUID, String> blocked, UUID id) {
        return blocked != null && blocked.containsKey(id);
    }

    public static boolean click(double mx, double my, int button) {
        if (button != 0 || !Compat.phoneOpen()) {
            return false;
        }
        for (int i = ENTRIES.size() - 1; i >= 0; i--) {
            Entry e = ENTRIES.get(i);
            if (inside(mx, my, e)) {
                if (ThePhoneMod.data != null && isBlocked(ThePhoneMod.data.blocked, e.id())) {
                    return true;
                }
                if (!isPending(e.id())) {
                    PENDING.put(e.id(), System.currentTimeMillis() + 5000L);
                    boolean online = ThePhoneMod.relay != null && ThePhoneMod.relay.online();
                    if (online) {
                        DirectoryAddAll.markSent(e.id());
                    }
                    DebugLog.log("EXT-ADDALL", "Player Add clicked: " + e.name() + " state=" + e.state());
                    ThePhoneMod.addContact(e.id());
                    if (online && ThePhoneMod.ui() != null) {
                        ThePhoneMod.ui().toast(e.state() == 2
                                ? "You and " + e.name() + " are now contacts"
                                : "Request sent to " + e.name());
                    }
                }
                return true;
            }
        }
        return false;
    }

    public static void drawAdd(Gfx g, int x, int y, int w, int h, boolean pending) {
        roundRect(g, x, y, w, h, 3, pending ? -13882317 : -13665034);
        String label = pending ? "Sent" : "Add";
        int tw = PhoneFonts.get().width(label);
        float scale = Math.min(0.55F, (float) (w - 4) / Math.max(1, tw));
        g.textScaled(label, x + (w - tw * scale) / 2.0F, y + Math.round((h - 8.0F * scale) / 2.0F), scale, -1);
    }

    private static boolean inside(double mx, double my, Entry e) {
        return mx >= e.x1() && mx < e.x2() && my >= e.y1() && my < e.y2();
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
