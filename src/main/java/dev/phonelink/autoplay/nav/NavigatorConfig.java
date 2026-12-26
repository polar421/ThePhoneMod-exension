package dev.phonelink.autoplay.nav;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Properties;

/** Navigator-only settings. Stored in the extension's own folder; never touches host config. */
public final class NavigatorConfig {
    public static final int MIN_RADIUS = 1;
    public static final int MAX_RADIUS = 64;
    public static final int DEFAULT_RADIUS = 4;

    public static int arrivalRadius = DEFAULT_RADIUS;
    public static boolean soundOn = true;
    public static boolean autoStop = false;
    public static boolean miniCompass = true;

    private static final long MAX_BYTES = 32L * 1024L;

    private NavigatorConfig() {
    }

    public static int clampRadius(int radius) {
        return Math.max(MIN_RADIUS, Math.min(MAX_RADIUS, radius));
    }

    public static void apply(Properties p) {
        int radius = DEFAULT_RADIUS;
        try {
            radius = Integer.parseInt(p.getProperty("arrivalRadius", Integer.toString(DEFAULT_RADIUS)).trim());
        } catch (NumberFormatException ignored) {
        }
        arrivalRadius = clampRadius(radius);
        soundOn = bool(p, "sound", true);
        autoStop = bool(p, "autoStop", false);
        miniCompass = bool(p, "miniCompass", true);
    }

    private static boolean bool(Properties p, String key, boolean fallback) {
        String v = p.getProperty(key);
        if (v == null) {
            return fallback;
        }
        v = v.trim().toLowerCase(java.util.Locale.ROOT);
        if ("true".equals(v) || "on".equals(v) || "1".equals(v)) {
            return true;
        }
        if ("false".equals(v) || "off".equals(v) || "0".equals(v)) {
            return false;
        }
        return fallback;
    }

    public static Properties toProperties() {
        Properties p = new Properties();
        p.setProperty("arrivalRadius", Integer.toString(clampRadius(arrivalRadius)));
        p.setProperty("sound", Boolean.toString(soundOn));
        p.setProperty("autoStop", Boolean.toString(autoStop));
        p.setProperty("miniCompass", Boolean.toString(miniCompass));
        return p;
    }

    public static void load(Path file) {
        if (file == null) {
            return;
        }
        try {
            if (!Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
                save(file);
                return;
            }
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > MAX_BYTES) {
                return;
            }
            Properties p = new Properties();
            try (InputStream in = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
                p.load(in);
            }
            apply(p);
        } catch (IOException | IllegalArgumentException ignored) {
        }
    }

    public static boolean save(Path file) {
        if (file == null) {
            return false;
        }
        try {
            if (Files.isSymbolicLink(file)) {
                return false;
            }
            Path parent = file.getParent();
            if (parent == null) {
                return false;
            }
            Files.createDirectories(parent);
            Path tmp = Files.createTempFile(parent, "navigator-settings-", ".tmp");
            try {
                restrict(tmp);
                try (OutputStream out = Files.newOutputStream(tmp, StandardOpenOption.TRUNCATE_EXISTING)) {
                    toProperties().store(out, "The Phone Mod Extension Navigator settings");
                }
                try {
                    Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(tmp);
            }
            return true;
        } catch (IOException | SecurityException e) {
            return false;
        }
    }

    public static String encode() {
        Properties p = toProperties();
        StringBuilder b = new StringBuilder();
        b.append("arrivalRadius=").append(p.getProperty("arrivalRadius")).append('\n');
        b.append("sound=").append(p.getProperty("sound")).append('\n');
        b.append("autoStop=").append(p.getProperty("autoStop")).append('\n');
        b.append("miniCompass=").append(p.getProperty("miniCompass")).append('\n');
        return b.toString();
    }

    public static void decode(String text) {
        Properties p = new Properties();
        try {
            p.load(new java.io.StringReader(text == null ? "" : text));
        } catch (IOException ignored) {
        }
        apply(p);
    }

    private static void restrict(Path path) {
        try {
            Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rw-------"));
        } catch (IOException | UnsupportedOperationException ignored) {
        }
    }

    static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
