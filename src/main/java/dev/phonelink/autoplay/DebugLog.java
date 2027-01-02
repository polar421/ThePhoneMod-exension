package dev.phonelink.autoplay;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Properties;

/**
 * Opt-in debug logging for The Phone Mod Extension and The Phone Mod.
 * <p>
 * When ON, every logged line is written to {@code logs/phonelink-extension-debug.log} and to the
 * normal {@code logs/latest.log} through the {@code phonelink_autoplay} logger. The Phone Mod's own
 * logger ({@code The Phone Mod}) and the extension logger are also raised to TRACE level so the
 * host mod's own diagnostic messages are included.
 */
public final class DebugLog {
    public static final String LOG_FILE_NAME = "phonelink-extension-debug.log";
    private static final Logger LOG = LoggerFactory.getLogger("phonelink_autoplay");
    private static final Object LOCK = new Object();
    private static final long MAX_CONFIG_BYTES = 16L * 1024L;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss.SSS", Locale.ROOT);
    private static final String[] RAISED_LOGGERS = {"The Phone Mod", "phonelink_autoplay"};

    public static volatile boolean enabled = false;
    private static boolean fileResetPending = true;

    private DebugLog() {
    }

    // ------------------------------------------------------------------ config

    private static Path configFile() {
        try {
            return FabricLoader.getInstance().getConfigDir()
                    .resolve("phonelink-extension")
                    .resolve("debug-logging.properties");
        } catch (Throwable t) {
            return null;
        }
    }

    private static Path logFile() {
        try {
            return FabricLoader.getInstance().getGameDir().resolve("logs").resolve(LOG_FILE_NAME);
        } catch (Throwable t) {
            return null;
        }
    }

    public static void apply(Properties p) {
        String v = p.getProperty("enabled");
        if (v == null) {
            enabled = false;
            return;
        }
        v = v.trim().toLowerCase(Locale.ROOT);
        if ("true".equals(v) || "on".equals(v) || "1".equals(v)) {
            enabled = true;
        } else {
            enabled = false;
        }
    }

    public static Properties toProperties() {
        Properties p = new Properties();
        p.setProperty("enabled", Boolean.toString(enabled));
        return p;
    }

    public static void resetDefaults() {
        enabled = false;
        fileResetPending = true;
    }

    public static void load() {
        resetDefaults();
        loadFrom(configFile());
        applyLogLevels(enabled);
        if (enabled) {
            resetLogFile();
            writeLine("DEBUG", "Debug logging ON (loaded from config)");
        }
    }

    public static void loadFrom(Path path) {
        if (path == null) {
            return;
        }
        try {
            if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
                    || Files.isSymbolicLink(path) || Files.size(path) > MAX_CONFIG_BYTES) {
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
        saveTo(configFile());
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
            Path tmp = Files.createTempFile(parent, "debug-logging-", ".tmp");
            try {
                restrict(tmp);
                try (OutputStream out = Files.newOutputStream(tmp, StandardOpenOption.TRUNCATE_EXISTING)) {
                    toProperties().store(out, "The Phone Mod Extension debug logging settings");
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

    private static void restrict(Path path) {
        try {
            Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rw-------"));
        } catch (IOException | UnsupportedOperationException ignored) {
        }
    }

    // ------------------------------------------------------------------ runtime switch

    public static void toggle() {
        setEnabled(!enabled);
    }

    public static void setEnabled(boolean on) {
        boolean changed;
        synchronized (LOCK) {
            changed = enabled != on;
            if (!on && enabled) {
                writeLineLocked("DEBUG", "Debug logging OFF");
            }
            enabled = on;
        }
        if (!changed) {
            return;
        }
        save();
        applyLogLevels(on);
        if (on) {
            resetLogFile();
            log("DEBUG", "Debug logging ON");
        }
    }

    private static void resetLogFile() {
        synchronized (LOCK) {
            Path path = logFile();
            if (path == null) {
                fileResetPending = true;
                return;
            }
            try {
                Path parent = path.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                String header = "=== The Phone Mod Extension debug log started " + LocalTime.now().format(TIME) + " ===\n";
                Files.writeString(path, header, StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
                fileResetPending = false;
            } catch (Throwable t) {
                fileResetPending = true;
            }
        }
    }

    private static void applyLogLevels(boolean on) {
        try {
            Class<?> configurator = Class.forName("org.apache.logging.log4j.core.config.Configurator");
            Class<?> levelClass = Class.forName("org.apache.logging.log4j.Level");
            Object level = levelClass.getField(on ? "TRACE" : "INFO").get(null);
            java.lang.reflect.Method setLevel = configurator.getMethod("setLevel", String.class, levelClass);
            for (String name : RAISED_LOGGERS) {
                setLevel.invoke(null, name, level);
            }
        } catch (Throwable ignored) {
            // Log4j core is not always present in test or custom launchers; file logging still works.
        }
    }

    // ------------------------------------------------------------------ logging

    /**
     * Writes one debug line when debug logging is ON. Safe to call from any thread and from
     * mixins; it never throws.
     */
    public static void log(String tag, String message) {
        if (!enabled) {
            return;
        }
        synchronized (LOCK) {
            writeLineLocked(tag == null ? "EXT" : tag, message == null ? "" : message);
        }
    }

    private static void writeLine(String tag, String message) {
        if (!enabled) {
            return;
        }
        synchronized (LOCK) {
            writeLineLocked(tag == null ? "EXT" : tag, message == null ? "" : message);
        }
    }

    private static void writeLineLocked(String tag, String message) {
        String line = "[" + LocalTime.now().format(TIME) + "] [" + tag + "] " + message + "\n";
        try {
            LOG.info("[debug][{}] {}", tag, message);
        } catch (Throwable ignored) {
        }
        Path path = logFile();
        if (path == null) {
            return;
        }
        try {
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            if (fileResetPending) {
                Files.writeString(path, "=== The Phone Mod Extension debug log ===\n", StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
                fileResetPending = false;
            }
            Files.writeString(path, line, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND, StandardOpenOption.WRITE);
        } catch (Throwable ignored) {
        }
    }
}
