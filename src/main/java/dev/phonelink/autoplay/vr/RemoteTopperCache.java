package dev.phonelink.autoplay.vr;

import dev.thephonemod.games.Cosmetics;
import dev.thephonemod.games.PhoneVrCosmeticAccess;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Vertex cache for Tops (head cosmetics) worn by other VR players. Each player gets one reused
 * vertex buffer and one rebuild gate; data comes from the player's synced The Phone Mod look
 * ({@code look.topper()}), and is rebuilt only when the equipped item, its colours or (for
 * animated toppers) the 60 Hz animation frame changes.
 */
public final class RemoteTopperCache {
    private static final int MAX_PLAYERS = 64;

    private final Map<UUID, Entry> entries = new HashMap<>();
    private long frame = Long.MIN_VALUE;
    private long mark;
    private float time;

    public static final class Entry {
        public final UUID playerId;
        final CosmeticQuadBuffer buffer = new CosmeticQuadBuffer();
        final CosmeticFrameCache cache = new CosmeticFrameCache();
        boolean hasTopper;
        long seen;

        Entry(UUID playerId) {
            this.playerId = playerId;
        }

        public boolean hasTopper() {
            return hasTopper;
        }

        public float[] vertices() {
            return buffer.data();
        }

        public int length() {
            return hasTopper ? buffer.length() : 0;
        }
    }

    /** Starts a render frame for the cache. Repeated calls with the same frame id do nothing. */
    public void beginFrame(long frameId, float timeSeconds) {
        if (frameId == frame) {
            return;
        }
        frame = frameId;
        time = timeSeconds;
        mark++;
    }

    /**
     * Updates one remote player's topper from the synced look. Pass a null item when the player
     * has no synced topper (this removes the entry and releases its buffer).
     */
    public Entry update(UUID playerId, Cosmetics.Item topper) {
        if (playerId == null) {
            return null;
        }
        Entry entry = entries.get(playerId);
        if (topper == null) {
            if (entry != null) {
                entry.buffer.clear();
                entry.cache.invalidate();
                entries.remove(playerId);
            }
            return null;
        }
        if (entry == null) {
            if (entries.size() >= MAX_PLAYERS) {
                return null;
            }
            entry = new Entry(playerId);
            entries.put(playerId, entry);
        }
        entry.seen = mark;
        boolean animated = PhoneCosmetics.topperAnimated(topper.shape());
        String key = topper.id() + ":" + topper.color() + ":" + topper.accent();
        if (entry.cache.needsRebuild(animated, key, 0, time)) {
            List<Cosmetics.Quad> quads = new ArrayList<>();
            PhoneVrCosmeticAccess.topperShape(quads, topper, PhoneCosmetics.TOPPER_BASE_Y, time);
            entry.buffer.set(quads, PhoneCosmetics.HEAD_SCALE, 0.0F);
        }
        entry.hasTopper = true;
        return entry;
    }

    /** Removes entries for players that were not updated this frame (for example after leaving). */
    public void endFrame() {
        if (entries.isEmpty()) {
            return;
        }
        Iterator<Entry> it = entries.values().iterator();
        while (it.hasNext()) {
            Entry entry = it.next();
            if (entry.seen != mark) {
                it.remove();
            }
        }
    }

    public Iterable<Entry> entries() {
        return entries.values();
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    public int size() {
        return entries.size();
    }

    public void clear() {
        entries.clear();
        frame = Long.MIN_VALUE;
    }
}
