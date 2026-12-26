package dev.phonelink.autoplay.summon;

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

/**
 * Persisted Summon Animations preferences: selected summon style, selected put-away style and the
 * tuning values for each side. Stored next to the VR settings in
 * {@code config/phonelink-extension/summon.properties}. No Visor dependencies, so it loads and
 * can be tested on desktop installs.
 */
public final class SummonConfig {
    private static final long MAX_CONFIG_BYTES = 64L * 1024L;

    // Selected styles (the equipped animations).
    public static SummonStyle summonStyle = SummonStyle.CLASSIC_PULL;
    public static StowStyle stowStyle = StowStyle.CLASSIC_STOW;

    // Summon tuning.
    public static float summonSpeed = 1.0F;
    public static float summonDuration = 1.0F;
    public static float summonDistance = 1.0F;
    public static float summonRotation = 1.0F;

    // Put-away tuning.
    public static float stowSpeed = 1.0F;
    public static float stowDuration = 1.0F;
    public static float stowDistance = 1.0F;
    public static float stowRotation = 1.0F;

    // Shared tuning.
    public static float smoothing = 0.6F;
    public static float wakeTiming = 0.7F;
    public static float shutdownTiming = 0.6F;
    public static float effectIntensity = 0.5F;
    public static boolean effectsEnabled = true;
    public static boolean reducedMotion = false;

    public static final float MIN_SPEED = 0.5F;
    public static final float MAX_SPEED = 2.0F;
    public static final float MIN_DURATION = 0.5F;
    public static final float MAX_DURATION = 2.0F;
    public static final float MIN_DISTANCE = 0.2F;
    public static final float MAX_DISTANCE = 2.0F;
    public static final float MIN_ROTATION = 0.0F;
    public static final float MAX_ROTATION = 1.5F;

    private SummonConfig() {
    }

    private static Path file() {
        try {
            return FabricLoader.getInstance().getConfigDir()
                    .resolve("phonelink-extension")
                    .resolve("summon.properties");
        } catch (Throwable t) {
            return null;
        }
    }

    public static void load() {
        resetDefaults();
        Path path = file();
        loadFrom(path);
    }

    /** Loads from an explicit path. Used by tests and by {@link #load()}. */
    static void loadFrom(Path path) {
        resetDefaults();
        try {
            if (path == null || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
                    || Files.isSymbolicLink(path) || Files.size(path) > MAX_CONFIG_BYTES) {
                return;
            }
            Properties p = new Properties();
            try (InputStream in = Files.newInputStream(path)) {
                p.load(in);
            }
            apply(p);
        } catch (Throwable ignored) {
            resetDefaults();
        }
    }

    public static void resetDefaults() {
        summonStyle = SummonStyle.CLASSIC_PULL;
        stowStyle = StowStyle.CLASSIC_STOW;
        summonSpeed = 1.0F;
        summonDuration = 1.0F;
        summonDistance = 1.0F;
        summonRotation = 1.0F;
        stowSpeed = 1.0F;
        stowDuration = 1.0F;
        stowDistance = 1.0F;
        stowRotation = 1.0F;
        smoothing = 0.6F;
        wakeTiming = 0.7F;
        shutdownTiming = 0.6F;
        effectIntensity = 0.5F;
        effectsEnabled = true;
        reducedMotion = false;
    }

    public static void save() {
        saveTo(file());
    }

    static void saveTo(Path path) {
        try {
            if (path == null || Files.isSymbolicLink(path)) {
                return;
            }
            Path parent = path.getParent();
            if (parent == null) {
                return;
            }
            Files.createDirectories(parent);
            Properties p = toProperties();
            Path tmp = Files.createTempFile(parent, "phonelink-summon-", ".tmp");
            try {
                restrictOwnerOnly(tmp);
                try (OutputStream out = Files.newOutputStream(tmp)) {
                    p.store(out, "The Phone Mod Summon Animations settings");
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

    public static Properties toProperties() {
        Properties p = new Properties();
        p.setProperty("summon.style", summonStyle.name());
        p.setProperty("stow.style", stowStyle.name());
        p.setProperty("summon.speed", fmt(summonSpeed));
        p.setProperty("summon.duration", fmt(summonDuration));
        p.setProperty("summon.distance", fmt(summonDistance));
        p.setProperty("summon.rotation", fmt(summonRotation));
        p.setProperty("stow.speed", fmt(stowSpeed));
        p.setProperty("stow.duration", fmt(stowDuration));
        p.setProperty("stow.distance", fmt(stowDistance));
        p.setProperty("stow.rotation", fmt(stowRotation));
        p.setProperty("smoothing", fmt(smoothing));
        p.setProperty("wake.timing", fmt(wakeTiming));
        p.setProperty("shutdown.timing", fmt(shutdownTiming));
        p.setProperty("effect.intensity", fmt(effectIntensity));
        p.setProperty("effects.enabled", Boolean.toString(effectsEnabled));
        p.setProperty("reduced.motion", Boolean.toString(reducedMotion));
        return p;
    }

    public static void apply(Properties p) {
        resetDefaults();
        summonStyle = SummonStyle.fromId(p.getProperty("summon.style"));
        stowStyle = StowStyle.fromId(p.getProperty("stow.style"));
        summonSpeed = clampFloat(p, "summon.speed", 1.0F, MIN_SPEED, MAX_SPEED);
        summonDuration = clampFloat(p, "summon.duration", 1.0F, MIN_DURATION, MAX_DURATION);
        summonDistance = clampFloat(p, "summon.distance", 1.0F, MIN_DISTANCE, MAX_DISTANCE);
        summonRotation = clampFloat(p, "summon.rotation", 1.0F, MIN_ROTATION, MAX_ROTATION);
        stowSpeed = clampFloat(p, "stow.speed", 1.0F, MIN_SPEED, MAX_SPEED);
        stowDuration = clampFloat(p, "stow.duration", 1.0F, MIN_DURATION, MAX_DURATION);
        stowDistance = clampFloat(p, "stow.distance", 1.0F, MIN_DISTANCE, MAX_DISTANCE);
        stowRotation = clampFloat(p, "stow.rotation", 1.0F, MIN_ROTATION, MAX_ROTATION);
        smoothing = clampFloat(p, "smoothing", 0.6F, 0.0F, 1.0F);
        wakeTiming = clampFloat(p, "wake.timing", 0.7F, 0.0F, 1.0F);
        shutdownTiming = clampFloat(p, "shutdown.timing", 0.6F, 0.05F, 1.0F);
        effectIntensity = clampFloat(p, "effect.intensity", 0.5F, 0.0F, 1.0F);
        effectsEnabled = parseBool(p, "effects.enabled", true);
        reducedMotion = parseBool(p, "reduced.motion", false);
    }

    public static void setSummonStyle(SummonStyle style) {
        if (style != null) {
            summonStyle = style;
            save();
        }
    }

    public static void setStowStyle(StowStyle style) {
        if (style != null) {
            stowStyle = style;
            save();
        }
    }

    private static String fmt(float value) {
        return Float.toString(value);
    }

    private static float clampFloat(Properties p, String key, float fallback, float min, float max) {
        String v = p.getProperty(key);
        if (v == null) {
            return fallback;
        }
        try {
            float f = Float.parseFloat(v.trim());
            if (!Float.isFinite(f)) {
                return fallback;
            }
            return Math.max(min, Math.min(max, f));
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static boolean parseBool(Properties p, String key, boolean fallback) {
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
}
