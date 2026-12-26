package dev.phonelink.autoplay.nav;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Local waypoint storage. Pure Java so the persistence, corruption handling and export/import can be
 * tested without Minecraft. Files are private to the extension and never include server addresses.
 */
public final class NavigatorStore {
    public static final String HEADER = "PHONELINK-NAVIGATOR 1";
    public static final int MAX_WAYPOINTS = 500;
    public static final long MAX_FILE_BYTES = 512L * 1024L;

    private NavigatorStore() {
    }

    /** Stable, non-reversible world key. Server addresses are hashed and never stored in clear text. */
    public static String worldKey(boolean singleplayer, String source) {
        String prefix = singleplayer ? "sp" : "mp";
        String hash = sha256Hex(prefix + "|" + (source == null ? "" : source));
        return prefix + "-" + hash.substring(0, 16);
    }

    public static String safeWorldKey(String key) {
        if (key == null) {
            return "unknown";
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < key.length() && b.length() < 32; i++) {
            char c = key.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '-') {
                b.append(c);
            }
        }
        return b.length() == 0 ? "unknown" : b.toString();
    }

    public static boolean safeStamp(String stamp) {
        if (stamp == null || stamp.isEmpty() || stamp.length() > 32) {
            return false;
        }
        for (int i = 0; i < stamp.length(); i++) {
            char c = stamp.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '-' || c == '_';
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    private static String sha256Hex(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder(bytes.length * 2);
            for (byte value : bytes) {
                b.append(String.format(Locale.ROOT, "%02x", value & 0xFF));
            }
            return b.toString();
        } catch (Exception e) {
            return "0000000000000000";
        }
    }

    public static String encode(List<NavigatorWaypoint> waypoints) {
        StringBuilder b = new StringBuilder();
        b.append(HEADER).append('\n');
        if (waypoints != null) {
            int count = 0;
            for (NavigatorWaypoint w : waypoints) {
                if (w == null || count >= MAX_WAYPOINTS) {
                    break;
                }
                count++;
                b.append("W|")
                        .append(w.id).append('|')
                        .append(encodeName(w.name)).append('|')
                        .append(w.icon).append('|')
                        .append(String.format(Locale.ROOT, "%06x", w.color & 0xFFFFFF)).append('|')
                        .append(w.x).append('|')
                        .append(w.y).append('|')
                        .append(w.z).append('|')
                        .append(w.dimension).append('|')
                        .append(w.favorite ? '1' : '0').append('|')
                        .append(w.death ? '1' : '0').append('\n');
            }
        }
        return b.toString();
    }

    private static String encodeName(String name) {
        String clean = NavigatorWaypoint.cleanName(name);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(clean.getBytes(StandardCharsets.UTF_8));
    }

    private static String decodeName(String encoded) {
        try {
            byte[] bytes = Base64.getUrlDecoder().decode(encoded);
            return NavigatorWaypoint.cleanName(new String(bytes, StandardCharsets.UTF_8));
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    public static final class Decoded {
        public final List<NavigatorWaypoint> waypoints;
        public final boolean corrupt;
        public final int badLines;

        Decoded(List<NavigatorWaypoint> waypoints, boolean corrupt, int badLines) {
            this.waypoints = waypoints;
            this.corrupt = corrupt;
            this.badLines = badLines;
        }
    }

    public static Decoded decode(String text) {
        List<NavigatorWaypoint> out = new ArrayList<>();
        if (text == null) {
            return new Decoded(out, true, 0);
        }
        String[] lines = text.split("\\r?\\n", -1);
        int start = 0;
        while (start < lines.length && lines[start].trim().isEmpty()) {
            start++;
        }
        if (start >= lines.length || !HEADER.equals(lines[start].trim())) {
            return new Decoded(out, true, 0);
        }
        int bad = 0;
        boolean hasDeath = false;
        Set<String> seen = new HashSet<>();
        for (int i = start + 1; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) {
                continue;
            }
            NavigatorWaypoint w = parseLine(line);
            if (w == null || !seen.add(w.id) || out.size() >= MAX_WAYPOINTS) {
                bad++;
                continue;
            }
            if (w.death) {
                if (hasDeath) {
                    bad++;
                    continue;
                }
                hasDeath = true;
            }
            out.add(w);
        }
        boolean corrupt = out.isEmpty() && bad > 0;
        if (corrupt) {
            out.clear();
        }
        return new Decoded(out, corrupt, bad);
    }

    private static NavigatorWaypoint parseLine(String line) {
        String[] f = line.split("\\|", -1);
        if (f.length != 11 || !"W".equals(f[0])) {
            return null;
        }
        String id = f[1];
        if (id.isEmpty() || id.length() > 40) {
            return null;
        }
        for (int i = 0; i < id.length(); i++) {
            char c = id.charAt(i);
            if (!(Character.isLetterOrDigit(c) || c == '-' || c == '_')) {
                return null;
            }
        }
        String name = decodeName(f[2]);
        if (name.isEmpty()) {
            return null;
        }
        if (!NavigatorIcons.valid(f[3])) {
            return null;
        }
        int color;
        try {
            if (f[4].length() != 6) {
                return null;
            }
            color = Integer.parseInt(f[4], 16) & 0xFFFFFF;
        } catch (NumberFormatException e) {
            return null;
        }
        int x;
        int y;
        int z;
        try {
            x = Integer.parseInt(f[5]);
            y = Integer.parseInt(f[6]);
            z = Integer.parseInt(f[7]);
        } catch (NumberFormatException e) {
            return null;
        }
        if (Math.abs(x) > NavigatorWaypoint.MAX_COORD || Math.abs(z) > NavigatorWaypoint.MAX_COORD
                || Math.abs(y) > NavigatorWaypoint.MAX_Y) {
            return null;
        }
        String dimension = f[8];
        if (!validDimension(dimension)) {
            return null;
        }
        boolean favorite = "1".equals(f[9]);
        boolean death = "1".equals(f[10]);
        if (!"0".equals(f[9]) && !favorite) {
            return null;
        }
        if (!"0".equals(f[10]) && !death) {
            return null;
        }
        return new NavigatorWaypoint(id, name, f[3], color, x, y, z, dimension, favorite, death);
    }

    public static boolean validDimension(String dimension) {
        if (dimension == null || dimension.isEmpty() || dimension.length() > 80) {
            return false;
        }
        int split = dimension.indexOf(':');
        if (split <= 0 || split >= dimension.length() - 1) {
            return false;
        }
        for (int i = 0; i < dimension.length(); i++) {
            char c = dimension.charAt(i);
            if (c == ':') {
                continue;
            }
            boolean ok = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '_' || c == '-' || c == '.' || c == '/';
            if (!ok) {
                return false;
            }
        }
        return true;
    }

    private static boolean safeFile(Path path, long maxBytes) {
        try {
            return path != null && Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
                    && Files.size(path) >= 0L && Files.size(path) <= maxBytes;
        } catch (IOException | SecurityException e) {
            return false;
        }
    }

    public static List<NavigatorWaypoint> load(Path file) {
        if (file == null) {
            return new ArrayList<>();
        }
        try {
            if (!Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
                return new ArrayList<>();
            }
            if (!safeFile(file, MAX_FILE_BYTES)) {
                quarantine(file);
                return new ArrayList<>();
            }
            String text = Files.readString(file, StandardCharsets.UTF_8);
            Decoded decoded = decode(text);
            if (decoded.corrupt) {
                quarantine(file);
                return new ArrayList<>();
            }
            return new ArrayList<>(decoded.waypoints);
        } catch (IOException | SecurityException | IllegalArgumentException e) {
            quarantine(file);
            return new ArrayList<>();
        }
    }

    private static void quarantine(Path file) {
        try {
            if (file == null || !Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
                return;
            }
            Path target = file.resolveSibling(file.getFileName().toString() + ".corrupt");
            Files.move(file, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | SecurityException ignored) {
        }
    }

    public static boolean save(Path file, List<NavigatorWaypoint> waypoints) {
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
            Path tmp = Files.createTempFile(parent, "navigator-", ".tmp");
            try {
                restrict(tmp);
                Files.writeString(tmp, encode(waypoints), StandardCharsets.UTF_8);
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

    private static void restrict(Path path) {
        try {
            Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rw-------"));
        } catch (IOException | UnsupportedOperationException ignored) {
        }
    }

    public static String newId() {
        return UUID.randomUUID().toString();
    }

    public static String exportBackup(Path backupsDir, String worldKey, String stamp, List<NavigatorWaypoint> waypoints) {
        if (backupsDir == null || !safeStamp(stamp)) {
            return null;
        }
        String name = "nav-backup-" + safeWorldKey(worldKey) + "-" + stamp + ".txt";
        Path file = backupsDir.resolve(name);
        return save(file, waypoints) ? name : null;
    }

    public static List<String> listBackups(Path backupsDir) {
        List<String> names = new ArrayList<>();
        if (backupsDir == null) {
            return names;
        }
        try {
            if (!Files.isDirectory(backupsDir, LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(backupsDir)) {
                return names;
            }
            List<Path> files = new ArrayList<>();
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(backupsDir)) {
                for (Path p : stream) {
                    String n = p.getFileName().toString();
                    if (n.startsWith("nav-backup-") && n.endsWith(".txt")
                            && !Files.isSymbolicLink(p) && Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)) {
                        files.add(p);
                    }
                }
            }
            files.sort(Comparator.comparing((Path p) -> {
                try {
                    FileTime t = Files.getLastModifiedTime(p, LinkOption.NOFOLLOW_LINKS);
                    return t.toMillis();
                } catch (IOException e) {
                    return 0L;
                }
            }).reversed().thenComparing(p -> p.getFileName().toString(), Comparator.reverseOrder()));
            for (Path p : files) {
                if (names.size() >= 50) {
                    break;
                }
                names.add(p.getFileName().toString());
            }
        } catch (IOException | SecurityException ignored) {
        }
        return names;
    }

    public static List<NavigatorWaypoint> loadBackup(Path backupsDir, String fileName) {
        if (backupsDir == null || fileName == null || fileName.isEmpty() || fileName.length() > 120
                || fileName.contains("/") || fileName.contains("\\") || fileName.contains("..")
                || !fileName.startsWith("nav-backup-") || !fileName.endsWith(".txt")) {
            return null;
        }
        try {
            Path dir = backupsDir.toAbsolutePath().normalize();
            Path file = dir.resolve(fileName).normalize();
            if (file.getParent() == null || !file.getParent().equals(dir)) {
                return null;
            }
            if (!safeFile(file, MAX_FILE_BYTES)) {
                return null;
            }
            Decoded decoded = decode(Files.readString(file, StandardCharsets.UTF_8));
            return decoded.corrupt ? null : new ArrayList<>(decoded.waypoints);
        } catch (IOException | SecurityException | IllegalArgumentException e) {
            return null;
        }
    }

    /** Helper for tests and callers that already hold a string. */
    public static Decoded decodeReader(Reader reader) throws IOException {
        StringBuilder b = new StringBuilder();
        char[] buf = new char[2048];
        int n;
        while ((n = reader.read(buf)) >= 0 && b.length() < MAX_FILE_BYTES * 2) {
            b.append(buf, 0, n);
        }
        return decode(b.toString());
    }

    static Decoded decodeStringReader(String text) {
        try {
            return decodeReader(new StringReader(text));
        } catch (IOException e) {
            return new Decoded(new ArrayList<>(), true, 0);
        }
    }
}
