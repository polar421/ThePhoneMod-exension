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

/**
 * Extension score privacy preference. Stored in the extension folder; it never edits host config.
 * When ON, the extension's existing score gates block best scores, stats, coins and uploads.
 */
public final class ScorePrivacyConfig {
    private static final long MAX_BYTES = 16L * 1024L;

    public static boolean blockScores = false;

    private ScorePrivacyConfig() {
    }

    private static Path file() {
        try {
            return FabricLoader.getInstance().getConfigDir()
                    .resolve("phonelink-extension")
                    .resolve("score-privacy.properties");
        } catch (Throwable t) {
            return null;
        }
    }

    public static void apply(Properties p) {
        String v = p.getProperty("blockScores");
        if (v == null) {
            blockScores = false;
            return;
        }
        v = v.trim().toLowerCase(java.util.Locale.ROOT);
        if ("true".equals(v) || "on".equals(v) || "1".equals(v)) {
            blockScores = true;
        } else if ("false".equals(v) || "off".equals(v) || "0".equals(v)) {
            blockScores = false;
        } else {
            blockScores = false;
        }
    }

    public static Properties toProperties() {
        Properties p = new Properties();
        p.setProperty("blockScores", Boolean.toString(blockScores));
        return p;
    }

    public static void load() {
        blockScores = false;
        loadFrom(file());
    }

    public static void loadFrom(Path path) {
        if (path == null) {
            return;
        }
        try {
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
                    || Files.isSymbolicLink(path) || Files.size(path) > MAX_BYTES) {
                return;
            }
            Properties p = new Properties();
            try (InputStream in = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) {
                p.load(in);
            }
            apply(p);
        } catch (IOException | IllegalArgumentException ignored) {
        }
    }

    public static void save() {
        saveTo(file());
    }

    public static boolean saveTo(Path path) {
        if (path == null) {
            return false;
        }
        try {
            if (Files.isSymbolicLink(path)) {
                return false;
            }
            Path parent = path.getParent();
            if (parent == null) {
                return false;
            }
            Files.createDirectories(parent);
            Path tmp = Files.createTempFile(parent, "score-privacy-", ".tmp");
            try {
                restrict(tmp);
                try (OutputStream out = Files.newOutputStream(tmp)) {
                    toProperties().store(out, "The Phone Mod Extension score privacy settings");
                }
                try {
                    Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(tmp);
            }
            return true;
        } catch (IOException | SecurityException e) {
            return false;
        }
    }

    public static void resetDefaults() {
        blockScores = false;
    }

    private static void restrict(Path path) {
        try {
            Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rw-------"));
        } catch (IOException | UnsupportedOperationException ignored) {
        }
    }
}
