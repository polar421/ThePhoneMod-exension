package dev.phonelink.autoplay;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Properties;

public final class AutoPlayConfig {
    private static final String[] LEVELS = {"MINI", "EASY", "MEDIUM", "HARD"};
    private static final long MAX_CONFIG_BYTES = 64L * 1024L;
    public static boolean enabled = false;
    public static boolean autoRedo = true;
    public static int redoPauseMs = 0;
    public static long puzzlesStarted = 0;
    public static long puzzlesSolved = 0;
    public static long puzzlesFailed = 0;
    public static long totalSolveMs = 0;
    public static final long[] bestMs = {-1L, -1L, -1L, -1L};
    public static int chessThinkMs = 700;
    public static int chessDepth = 20;
    public static int rhythmRate = 1;
    public static int addAllLimit = 50;

    private AutoPlayConfig() {
    }

    private static Path file() {
        try {
            return FabricLoader.getInstance().getConfigDir().resolve("phonelink-autoplay.properties");
        } catch (Throwable t) {
            return null;
        }
    }

    static boolean isSafeRegularFile(Path path) {
        try {
            if (path == null || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
                return false;
            }
            long size = Files.size(path);
            return size >= 0L && size <= MAX_CONFIG_BYTES;
        } catch (IOException | SecurityException e) {
            return false;
        }
    }

    public static void apply(Properties p) {
        enabled = bool(p, "enabled", false);
        autoRedo = bool(p, "autoRedo", true);
        redoPauseMs = (int) Math.max(0L, Math.min(Integer.MAX_VALUE, number(p, "redoPauseMs", 0L)));
        puzzlesStarted = Math.max(0L, number(p, "puzzlesStarted", 0L));
        puzzlesSolved = Math.max(0L, number(p, "puzzlesSolved", 0L));
        puzzlesFailed = Math.max(0L, number(p, "puzzlesFailed", 0L));
        totalSolveMs = Math.max(0L, number(p, "totalSolveMs", 0L));
        chessThinkMs = (int) Math.max(100L, Math.min(5000L, number(p, "chessThinkMs", 700L)));
        chessDepth = (int) Math.max(4L, Math.min(30L, number(p, "chessDepth", 20L)));
        rhythmRate = AutoPlay.clampRhythmRate((int) Math.max(0L, Math.min(1000L, number(p, "rhythmRate", 1L))));
        addAllLimit = (int) Math.max(1L, Math.min(1000L, number(p, "addAllLimit", 50L)));
        for (int i = 0; i < LEVELS.length; i++) {
            bestMs[i] = number(p, "best." + LEVELS[i], -1L);
            if (bestMs[i] < 0L) {
                bestMs[i] = -1L;
            }
        }
    }

    public static void load() {
        Path path = file();
        if (path == null) {
            return;
        }
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
            enabled = false;
            save();
            return;
        }
        if (!isSafeRegularFile(path)) {
            enabled = false;
            return;
        }
        try (InputStream in = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
            Properties p = new Properties();
            p.load(in);
            apply(p);
        } catch (IOException | IllegalArgumentException e) {
            enabled = false;
        }
    }

    static Properties toProperties() {
        Properties p = new Properties();
        p.setProperty("enabled", Boolean.toString(enabled));
        p.setProperty("autoRedo", Boolean.toString(autoRedo));
        p.setProperty("redoPauseMs", Integer.toString(redoPauseMs));
        p.setProperty("puzzlesStarted", Long.toString(puzzlesStarted));
        p.setProperty("puzzlesSolved", Long.toString(puzzlesSolved));
        p.setProperty("puzzlesFailed", Long.toString(puzzlesFailed));
        p.setProperty("totalSolveMs", Long.toString(totalSolveMs));
        p.setProperty("chessThinkMs", Integer.toString(chessThinkMs));
        p.setProperty("chessDepth", Integer.toString(chessDepth));
        p.setProperty("rhythmRate", Integer.toString(rhythmRate));
        p.setProperty("addAllLimit", Integer.toString(addAllLimit));
        for (int i = 0; i < LEVELS.length; i++) {
            p.setProperty("best." + LEVELS[i], Long.toString(bestMs[i]));
        }
        return p;
    }

    public static void save() {
        try {
            Path path = file();
            if (path == null || Files.isSymbolicLink(path)) {
                return;
            }
            Path parent = path.getParent();
            if (parent == null) {
                return;
            }
            Files.createDirectories(parent);
            Properties p = toProperties();
            Path tmp = Files.createTempFile(parent, "phonelink-autoplay-", ".tmp");
            try {
                restrictOwnerOnly(tmp);
                try (OutputStream out = Files.newOutputStream(tmp)) {
                    p.store(out, "The Phone Mod Extension settings");
                }
                try {
                    Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(tmp);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void restrictOwnerOnly(Path path) {
        try {
            Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rw-------"));
        } catch (IOException | UnsupportedOperationException ignored) {
        }
    }

    private static boolean bool(Properties p, String key, boolean fallback) {
        String v = p.getProperty(key);
        if (v == null) {
            return fallback;
        }
        v = v.trim();
        if ("true".equalsIgnoreCase(v)) {
            return true;
        }
        if ("false".equalsIgnoreCase(v)) {
            return false;
        }
        return fallback;
    }

    private static long number(Properties p, String key, long fallback) {
        String v = p.getProperty(key);
        if (v == null) {
            return fallback;
        }
        try {
            return Long.parseLong(v.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
