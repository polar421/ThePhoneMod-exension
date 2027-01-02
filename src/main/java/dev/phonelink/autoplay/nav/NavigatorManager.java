package dev.phonelink.autoplay.nav;

import dev.phonelink.autoplay.DebugLog;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.ui.NavigatorInput;
import dev.thephonemod.compat.PhoneSounds;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Client-side runtime for the Navigator. All world access happens on the client tick; screen
 * drawing only reads cached values. Waypoints live only in extension files.
 */
public final class NavigatorManager {
    // Live world snapshot (cached; updated on client ticks, never read from the world while drawing).
    static boolean hasWorld;
    static String worldKey = "";
    static List<NavigatorWaypoint> waypoints = new ArrayList<>();
    static String snapshotDim = "";
    static double exactX;
    static double exactY;
    static double exactZ;
    static int px;
    static int py;
    static int pz;
    static float yaw;
    static float heading;
    static int headingDeg;
    static String facingName = "";
    static String facingShort = "";
    static String facingLine = "";
    static String headingLine = "";
    static String coordX = "0";
    static String coordY = "0";
    static String coordZ = "0";
    static String coordLine = "0, 0, 0";
    static String biomeName = "—";
    static String dimensionName = "—";
    static String timeText = "—";
    static String dayText = "—";
    static String timeLine = "—";
    static long clockTotal;

    // Active navigation.
    static String activeId;
    static boolean navCrossDim;
    static boolean navArrived;
    static boolean arrivalNotified;
    static double navHorizontal = -1.0;
    static double navVertical;
    static double nav3d = -1.0;
    static float navBearing;
    static float navRel;
    static String navDistText = "";
    static String navHorizText = "";
    static String navVertText = "";
    static String nav3dText = "";
    static String navDirectionText = "";
    static String lastArrivalId;
    static String lastArrivalName;
    static String lastArrivalDim = "";
    static int lastArrivalX;
    static int lastArrivalY;
    static int lastArrivalZ;
    static long lastArrivalAt;

    static boolean deathDataUnavailable;

    private static boolean initDone;
    private static long ticks;
    private static Object lastLevelRef;
    private static ResourceKey<Level> lastDimKey;
    private static String lastDimStr = "";
    private static boolean wasAlive;
    private static boolean lastAliveValid;
    private static double lastAliveX;
    private static double lastAliveY;
    private static double lastAliveZ;
    private static String lastAliveDim = "";
    private static String lastAliveWorld = "";

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
            .withZone(ZoneId.systemDefault());

    private NavigatorManager() {
    }

    public static void init() {
        if (initDone) {
            return;
        }
        initDone = true;
        try {
            NavigatorConfig.load(settingsFile());
        } catch (Throwable ignored) {
        }
        DebugLog.log("EXT-NAV", "Navigator initialized radius=" + NavigatorConfig.arrivalRadius
                + " sound=" + NavigatorConfig.soundOn + " autoStop=" + NavigatorConfig.autoStop
                + " miniCompass=" + NavigatorConfig.miniCompass);
    }

    static Path baseDir() {
        try {
            return FabricLoader.getInstance().getConfigDir().resolve("phonelink-extension").resolve("navigator");
        } catch (Throwable t) {
            return null;
        }
    }

    static Path settingsFile() {
        Path dir = baseDir();
        return dir == null ? null : dir.resolve("settings.properties");
    }

    /** Saves Navigator settings after an edit in Extension Settings. */
    public static boolean saveSettings() {
        boolean ok = NavigatorConfig.save(settingsFile());
        DebugLog.log("EXT-NAV", "saveSettings ok=" + ok + " radius=" + NavigatorConfig.arrivalRadius
                + " sound=" + NavigatorConfig.soundOn + " autoStop=" + NavigatorConfig.autoStop
                + " miniCompass=" + NavigatorConfig.miniCompass);
        return ok;
    }

    static Path worldFile(String key) {
        Path dir = baseDir();
        return dir == null || key == null || key.isEmpty() ? null : dir.resolve("world-" + key + ".txt");
    }

    static Path backupsDir() {
        Path dir = baseDir();
        return dir == null ? null : dir.resolve("backups");
    }

    static String serverStamp() {
        return STAMP.format(Instant.now());
    }

    public static void tick(Minecraft mc) {
        if (!initDone) {
            init();
        }
        try {
            ticks++;
            if (mc == null || mc.level == null || mc.player == null) {
                if (hasWorld) {
                    leaveWorld();
                }
                lastLevelRef = null;
                lastDimKey = null;
                return;
            }
            if (lastLevelRef != mc.level || worldKey.isEmpty()) {
                lastLevelRef = mc.level;
                worldKey = computeWorldKey(mc);
                lastDimKey = null;
                lastDimStr = "";
            }
            if (!hasWorld || !worldKey.equals(activeWorldKey)) {
                enterWorld(worldKey);
            }
            LocalPlayer p = mc.player;
            Level level = mc.level;

            ResourceKey<Level> dk = level.dimension();
            if (!dk.equals(lastDimKey)) {
                lastDimKey = dk;
                lastDimStr = dk.identifier().toString();
            }

            boolean alive = !p.isDeadOrDying() && p.getHealth() > 0.0F;
            if (alive) {
                double lx = p.getX();
                double ly = p.getY();
                double lz = p.getZ();
                if (Double.isFinite(lx) && Double.isFinite(ly) && Double.isFinite(lz) && !lastDimStr.isEmpty()) {
                    lastAliveX = lx;
                    lastAliveY = ly;
                    lastAliveZ = lz;
                    lastAliveDim = lastDimStr;
                    lastAliveWorld = worldKey;
                    lastAliveValid = true;
                } else {
                    lastAliveValid = false;
                }
                wasAlive = true;
            } else if (wasAlive) {
                wasAlive = false;
                if (lastAliveValid && worldKey.equals(lastAliveWorld)) {
                    recordDeath();
                } else {
                    deathDataUnavailable = true;
                }
            }

            if (ticks % 2 == 0) {
                updateMovement(level, p);
            }
            if (ticks % 10 == 0) {
                updateSlow(mc, level, p);
            }
            if (ticks % 2 == 0) {
                updateNavigation();
            }
            if (ticks % 20 == 0) {
                NavigatorUiState.onSecond();
            }
        } catch (Throwable ignored) {
        }
    }

    private static String activeWorldKey = "";

    private static String computeWorldKey(Minecraft mc) {
        String source;
        boolean single;
        try {
            single = mc.hasSingleplayerServer();
            if (single) {
                var srv = mc.getSingleplayerServer();
                String name = "";
                String folder = "";
                if (srv != null) {
                    try {
                        name = srv.getWorldData().getLevelName();
                    } catch (Throwable ignored) {
                    }
                    try {
                        Path root = srv.getWorldPath(LevelResource.ROOT);
                        if (root != null && root.getFileName() != null) {
                            folder = root.getFileName().toString();
                        }
                    } catch (Throwable ignored) {
                    }
                }
                source = "singleplayer|" + (name == null ? "" : name) + "|" + folder;
            } else {
                ServerData server = mc.getCurrentServer();
                String address = server == null || server.ip == null ? "lan-or-realm" : server.ip.trim().toLowerCase(Locale.ROOT);
                source = "server|" + address;
            }
        } catch (Throwable t) {
            single = false;
            source = "unknown";
        }
        return NavigatorStore.worldKey(single, source);
    }

    private static void enterWorld(String key) {
        activeWorldKey = key == null ? "" : key;
        hasWorld = true;
        worldKey = activeWorldKey;
        Path file = worldFile(activeWorldKey);
        List<NavigatorWaypoint> loaded = NavigatorStore.load(file);
        waypoints = new ArrayList<>(loaded);
        DebugLog.log("EXT-NAV", "Entered world key=" + activeWorldKey + " waypoints=" + waypoints.size());
        activeId = null;
        clearNavigationCache();
        lastArrivalId = null;
        lastArrivalName = null;
        lastArrivalAt = 0L;
        lastArrivalDim = "";
        deathDataUnavailable = false;
        wasAlive = false;
        lastAliveValid = false;
        lastAliveWorld = "";
        snapshotDim = "";
        biomeName = "—";
        dimensionName = "—";
        timeText = "—";
        dayText = "—";
        timeLine = "—";
        clearInputFocus();
        NavigatorUiState.onWorldChanged();
    }

    private static void clearInputFocus() {
        try {
            Object ui = ThePhoneMod.ui();
            if (ui != null) {
                NavigatorInput.clear(ui);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void leaveWorld() {
        DebugLog.log("EXT-NAV", "Left world key=" + activeWorldKey);
        hasWorld = false;
        activeWorldKey = "";
        worldKey = "";
        waypoints = new ArrayList<>();
        activeId = null;
        clearNavigationCache();
        lastArrivalId = null;
        lastArrivalName = null;
        lastArrivalAt = 0L;
        deathDataUnavailable = false;
        wasAlive = false;
        lastAliveValid = false;
        lastAliveWorld = "";
        lastDimKey = null;
        lastDimStr = "";
        snapshotDim = "";
        exactX = 0.0;
        exactY = 0.0;
        exactZ = 0.0;
        px = 0;
        py = 0;
        pz = 0;
        yaw = 0.0F;
        heading = 0.0F;
        headingDeg = 0;
        facingName = "";
        facingShort = "";
        facingLine = "—";
        headingLine = "—";
        coordX = "—";
        coordY = "—";
        coordZ = "—";
        coordLine = "—";
        biomeName = "—";
        dimensionName = "—";
        timeText = "—";
        dayText = "—";
        timeLine = "—";
        clearInputFocus();
        NavigatorUiState.onWorldChanged();
    }

    private static void clearNavigationCache() {
        navCrossDim = false;
        navArrived = false;
        arrivalNotified = false;
        navHorizontal = -1.0;
        navVertical = 0.0;
        nav3d = -1.0;
        navBearing = 0.0F;
        navRel = 0.0F;
        navDistText = "";
        navHorizText = "";
        navVertText = "";
        nav3dText = "";
        navDirectionText = "";
    }

    private static void updateMovement(Level level, LocalPlayer p) {
        exactX = p.getX();
        exactY = p.getY();
        exactZ = p.getZ();
        int nx = floorToInt(exactX, NavigatorWaypoint.MAX_COORD);
        int ny = floorToInt(exactY, NavigatorWaypoint.MAX_Y);
        int nz = floorToInt(exactZ, NavigatorWaypoint.MAX_COORD);
        if (nx != px || ny != py || nz != pz) {
            px = nx;
            py = ny;
            pz = nz;
            coordX = Integer.toString(px);
            coordY = Integer.toString(py);
            coordZ = Integer.toString(pz);
            coordLine = px + ", " + py + ", " + pz;
        }
        yaw = p.getYRot();
        heading = NavigatorMath.headingFromYaw(yaw);
        int rounded = Math.round(heading) % 360;
        if (rounded < 0) {
            rounded += 360;
        }
        String dirName = NavigatorMath.directionName(heading);
        if (rounded != headingDeg || !dirName.equals(facingName)) {
            headingDeg = rounded;
            facingName = dirName;
            facingShort = NavigatorMath.directionShort(heading);
            facingLine = facingName + " (" + headingDeg + "°)";
            headingLine = "Heading " + headingDeg + "° · " + facingName;
        }
        String dim = lastDimStr;
        if (!dim.equals(snapshotDim)) {
            snapshotDim = dim;
            dimensionName = NavigatorMath.dimensionDisplayName(dim);
            updateSlow(Minecraft.getInstance(), level, p);
        }
        if (px < -30_000_000 || px > 30_000_000 || pz < -30_000_000 || pz > 30_000_000) {
            // Keep stored waypoint captures in the valid range.
            px = Math.max(-NavigatorWaypoint.MAX_COORD, Math.min(NavigatorWaypoint.MAX_COORD, px));
        }
    }

    private static int floorToInt(double value, int limit) {
        if (!Double.isFinite(value)) {
            return 0;
        }
        double f = Math.floor(value);
        if (f > limit) {
            return limit;
        }
        if (f < -limit) {
            return -limit;
        }
        return (int) f;
    }

    private static void updateSlow(Minecraft mc, Level level, LocalPlayer p) {
        try {
            String biome = level.getBiome(p.blockPosition()).unwrapKey()
                    .map(k -> k.identifier().getPath()).orElse("");
            if (!biome.isEmpty()) {
                biomeName = prettyBiome(biome);
            } else {
                biomeName = "Unknown";
            }
        } catch (Throwable t) {
            biomeName = "Unknown";
        }
        try {
            long total = Compat.worldClock();
            clockTotal = total;
            long t = Math.floorMod(total, 24000L);
            int h = (int) ((t / 1000L + 6L) % 24L);
            int m = (int) (t % 1000L * 60L / 1000L);
            String time = String.format(Locale.ROOT, "%02d:%02d", h, m);
            String day = "Day " + (Math.floorDiv(total, 24000L) + 1L);
            if (!time.equals(timeText) || !day.equals(dayText)) {
                timeText = time;
                dayText = day;
                timeLine = day + " · " + time;
            }
        } catch (Throwable t) {
            // Time not available on this client/world: keep a safe placeholder.
            timeText = "—";
            dayText = "—";
            timeLine = "—";
        }
        if (!snapshotDim.isEmpty()) {
            dimensionName = NavigatorMath.dimensionDisplayName(snapshotDim);
        }
    }

    private static String prettyBiome(String path) {
        StringBuilder b = new StringBuilder(path.length());
        boolean start = true;
        for (int i = 0; i < path.length(); i++) {
            char c = path.charAt(i);
            if (c == '_' || c == '/' || c == '-') {
                if (b.length() > 0 && b.charAt(b.length() - 1) != ' ') {
                    b.append(' ');
                }
                start = true;
            } else if (start) {
                b.append(Character.toUpperCase(c));
                start = false;
            } else {
                b.append(c);
            }
        }
        return b.toString();
    }

    private static void updateNavigation() {
        NavigatorWaypoint w = active();
        if (w == null) {
            clearNavigationCache();
            return;
        }
        if (!hasWorld || !w.dimension.equals(snapshotDim)) {
            navCrossDim = true;
            navArrived = false;
            navHorizontal = -1.0;
            nav3d = -1.0;
            navVertical = 0.0;
            navDistText = "";
            navHorizText = "";
            navVertText = "";
            nav3dText = "";
            navDirectionText = "";
            return;
        }
        navCrossDim = false;
        double tx = w.x + 0.5;
        double tz = w.z + 0.5;
        double dx = tx - exactX;
        double dz = tz - exactZ;
        double dy = w.y - exactY;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        double total = Math.sqrt(horizontal * horizontal + dy * dy);
        navHorizontal = horizontal;
        navVertical = dy;
        nav3d = total;
        navBearing = NavigatorMath.bearingDegrees(exactX, exactZ, tx, tz);
        navRel = NavigatorMath.relativeBearing(navBearing, heading);
        String dir = NavigatorMath.directionName(navBearing);
        navDistText = NavigatorMath.formatBlocks(horizontal);
        navHorizText = NavigatorMath.formatBlocks(horizontal);
        navVertText = NavigatorMath.formatVertical(dy);
        nav3dText = NavigatorMath.formatBlocks(total);
        navDirectionText = dir + " (" + Math.round(navBearing) % 360 + "°)";
        int radius = NavigatorConfig.arrivalRadius;
        if (NavigatorMath.arrived(total, radius)) {
            if (!arrivalNotified) {
                fireArrival(w);
            }
        } else if (total > radius + 2.0) {
            navArrived = false;
            arrivalNotified = false;
        }
    }

    private static void fireArrival(NavigatorWaypoint w) {
        DebugLog.log("EXT-NAV", "Arrived at " + w.name + " (" + w.x + ", " + w.y + ", " + w.z + ")");
        navArrived = true;
        arrivalNotified = true;
        lastArrivalId = w.id;
        lastArrivalName = w.name;
        lastArrivalDim = w.dimension;
        lastArrivalX = w.x;
        lastArrivalY = w.y;
        lastArrivalZ = w.z;
        lastArrivalAt = System.currentTimeMillis();
        toast("Arrived at " + w.name);
        if (NavigatorConfig.soundOn) {
            try {
                PhoneSounds.play(PhoneSounds.Kind.NOTIFY);
            } catch (Throwable ignored) {
            }
        }
        if (NavigatorConfig.autoStop) {
            activeId = null;
            navArrived = false;
            arrivalNotified = false;
            navHorizontal = -1.0;
            nav3d = -1.0;
        }
    }

    private static void recordDeath() {
        int x = floorToInt(lastAliveX, NavigatorWaypoint.MAX_COORD);
        int y = floorToInt(lastAliveY, NavigatorWaypoint.MAX_Y);
        int z = floorToInt(lastAliveZ, NavigatorWaypoint.MAX_COORD);
        if (lastAliveDim.isEmpty() || !NavigatorStore.validDimension(lastAliveDim)) {
            deathDataUnavailable = true;
            return;
        }
        NavigatorWaypoint death = NavigatorWaypoints.deathWaypoint(waypoints);
        if (death == null) {
            death = new NavigatorWaypoint(NavigatorStore.newId(), "Last Death", NavigatorIcons.id(NavigatorIcons.DEATH_ICON),
                    NavigatorIcons.COLORS[0], x, y, z, lastAliveDim, false, true);
            if (waypoints.size() < NavigatorStore.MAX_WAYPOINTS) {
                waypoints.add(death);
            }
        } else {
            death.name = "Last Death";
            death.icon = NavigatorIcons.id(NavigatorIcons.DEATH_ICON);
            death.color = NavigatorIcons.COLORS[0];
            death.x = x;
            death.y = y;
            death.z = z;
            death.dimension = lastAliveDim;
            death.death = true;
        }
        deathDataUnavailable = false;
        saveWorld();
        NavigatorUiState.markDirty();
        DebugLog.log("EXT-NAV", "Last Death saved at " + x + ", " + y + ", " + z + " dim=" + lastAliveDim);
        toast("Last Death saved");
    }

    private static void toast(String text) {
        try {
            if (ThePhoneMod.ui() != null) {
                ThePhoneMod.ui().toast(text);
            }
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------ waypoint operations

    static NavigatorWaypoint active() {
        if (activeId == null) {
            return null;
        }
        return NavigatorWaypoints.findById(waypoints, activeId);
    }

    static NavigatorWaypoint byId(String id) {
        return NavigatorWaypoints.findById(waypoints, id);
    }

    static NavigatorWaypoint death() {
        return NavigatorWaypoints.deathWaypoint(waypoints);
    }

    public static boolean saveWorld() {
        if (!hasWorld) {
            return false;
        }
        Path file = worldFile(worldKey);
        return file != null && NavigatorStore.save(file, waypoints);
    }

    public static boolean addWaypoint(String name, String icon, int color, int x, int y, int z, String dimension) {
        if (!hasWorld || waypoints.size() >= NavigatorStore.MAX_WAYPOINTS) {
            return false;
        }
        String clean = NavigatorWaypoint.cleanName(name);
        if (clean.isEmpty()) {
            clean = "Waypoint";
        }
        NavigatorWaypoint w = new NavigatorWaypoint(NavigatorStore.newId(), clean, NavigatorWaypoint.defaultIcon(icon),
                NavigatorWaypoint.defaultColor(color), clampX(x), clampY(y), clampX(z),
                NavigatorStore.validDimension(dimension) ? dimension : snapshotDim, false, false);
        waypoints.add(w);
        boolean ok = saveWorld();
        NavigatorUiState.markDirty();
        DebugLog.log("EXT-NAV", "Add waypoint " + w.name + " ok=" + ok);
        return ok;
    }

    public static boolean updateWaypoint(String id, String name, String icon, int color) {
        NavigatorWaypoint w = byId(id);
        if (w == null) {
            return false;
        }
        String clean = NavigatorWaypoint.cleanName(name);
        if (!clean.isEmpty()) {
            w.name = clean;
        }
        w.icon = NavigatorWaypoint.defaultIcon(icon);
        w.color = NavigatorWaypoint.defaultColor(color);
        boolean ok = saveWorld();
        NavigatorUiState.markDirty();
        DebugLog.log("EXT-NAV", "Update waypoint " + w.name + " ok=" + ok);
        return ok;
    }

    public static boolean deleteWaypoint(String id) {
        NavigatorWaypoint w = byId(id);
        if (w == null) {
            return false;
        }
        waypoints.remove(w);
        DebugLog.log("EXT-NAV", "Delete waypoint " + w.name);
        if (id.equals(activeId)) {
            activeId = null;
            clearNavigationCache();
            lastArrivalId = null;
            lastArrivalName = null;
        }
        boolean ok = saveWorld();
        NavigatorUiState.markDirty();
        return ok;
    }

    public static boolean toggleFavorite(String id) {
        NavigatorWaypoint w = byId(id);
        if (w == null) {
            return false;
        }
        w.favorite = !w.favorite;
        boolean ok = saveWorld();
        NavigatorUiState.markDirty();
        return ok;
    }

    public static void setActive(String id) {
        NavigatorWaypoint w = byId(id);
        if (w == null) {
            activeId = null;
            clearNavigationCache();
            return;
        }
        DebugLog.log("EXT-NAV", "Navigate to " + w.name + " (" + w.x + ", " + w.y + ", " + w.z + ")");
        activeId = id;
        navArrived = false;
        arrivalNotified = false;
        lastArrivalId = null;
        lastArrivalName = null;
        lastArrivalAt = 0L;
        navCrossDim = false;
        updateNavigation();
    }

    public static void stopNavigation() {
        DebugLog.log("EXT-NAV", "Navigation stopped");
        activeId = null;
        clearNavigationCache();
        lastArrivalId = null;
        lastArrivalName = null;
        lastArrivalAt = 0L;
    }

    public static boolean clearLastDeath() {
        boolean removed = false;
        for (int i = waypoints.size() - 1; i >= 0; i--) {
            if (waypoints.get(i).death) {
                NavigatorWaypoint w = waypoints.remove(i);
                if (w.id.equals(activeId)) {
                    activeId = null;
                    clearNavigationCache();
                    lastArrivalId = null;
                    lastArrivalName = null;
                }
                removed = true;
            }
        }
        deathDataUnavailable = false;
        boolean ok = removed ? saveWorld() : true;
        NavigatorUiState.markDirty();
        return ok;
    }

    public static String exportBackup() {
        if (!hasWorld) {
            return null;
        }
        return NavigatorStore.exportBackup(backupsDir(), worldKey, serverStamp(), waypoints);
    }

    public static int importBackup(String fileName) {
        if (!hasWorld) {
            return -1;
        }
        List<NavigatorWaypoint> loaded = NavigatorStore.loadBackup(backupsDir(), fileName);
        if (loaded == null) {
            return -2;
        }
        waypoints = new ArrayList<>(loaded);
        activeId = null;
        clearNavigationCache();
        lastArrivalId = null;
        lastArrivalName = null;
        lastArrivalAt = 0L;
        boolean ok = saveWorld();
        NavigatorUiState.markDirty();
        return ok ? loaded.size() : -3;
    }

    private static int clampX(int v) {
        return Math.max(-NavigatorWaypoint.MAX_COORD, Math.min(NavigatorWaypoint.MAX_COORD, v));
    }

    private static int clampY(int v) {
        return Math.max(-NavigatorWaypoint.MAX_Y, Math.min(NavigatorWaypoint.MAX_Y, v));
    }
}
