package dev.thephonemod.relay;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Stream;

// Adds everything from another relay's folder (old-relay) to this one. What this relay already has wins.
final class OldRelay {
    static final String FOLDER = "old-relay";
    private static final int SOCIAL = 1347179313;

    private OldRelay() {
    }

    static void bring(RelayCore relay, Path here) {
        Path old = here.resolve(FOLDER);
        if (!Files.isDirectory(old)) {
            return;
        }

        try {
            List<Path> parts;

            try (Stream<Path> s = Files.list(old)) {
                parts = s.filter(f -> f.getFileName().toString().matches("phonelink-relay.*\\.dat")).sorted().toList();
            }

            if (!parts.isEmpty() && Files.exists(relay.dataFile)) {
                Files.copy(relay.dataFile, here.resolve("phonelink-relay.before-old.dat"), StandardCopyOption.REPLACE_EXISTING);
            }

            for (Path data : parts) {
                RelayServer from = new RelayServer(0, true, data, old.resolve("none.key"), 0, old.resolve("updates"));
                RelayCore.log(relay.take(from));
                Files.move(data, old.resolve(data.getFileName() + ".taken"));
            }

            int videos = move(old, here, "phonelink-mine");
            int pictures = move(old, here, "phonelink-blog-images");
            int emoji = move(old, here, "phonelink-emoji");
            lists(old, here);
            social(old.resolve("phonelink-social.dat"), here.resolve("phonelink-social.dat"));
            Files.move(old, here.resolve(FOLDER + "-done-" + System.currentTimeMillis()));
            RelayCore.log("Moved " + videos + " Mine files, " + pictures + " blog pictures and " + emoji + " emoji files from the old relay");
        } catch (IOException | RuntimeException e) {
            RelayCore.log("Couldn't bring everything from " + old + ", it will try again at the next start: " + e);
        }
    }

    private static void lists(Path old, Path here) throws IOException {
        merge(old, here, "phonelink-mine/index.txt", l -> l.split("\t")[0], (a, b) -> a);
        merge(old, here, "phonelink-mine/index-big.txt", l -> l.split("\t")[0], (a, b) -> a);
        merge(old, here, "phonelink-rhythm.txt", l -> first(l, 2), OldRelay::better);
        merge(old, here, "phonelink-cosmetics.txt", l -> first(l, 1), OldRelay::items);
        merge(old, here, "phonelink-live.txt", l -> first(l, 3), (a, b) -> a);
        merge(old, here, "phonelink-unlisted.txt", l -> l, (a, b) -> a);
        merge(old, here, "phonelink-blocked-names.txt", l -> l, (a, b) -> a);
        merge(old, here, "phonelink-blocked-ips.txt", l -> l, (a, b) -> a);
    }

    private static String first(String line, int words) {
        String[] p = line.split(" ");
        return String.join(" ", List.of(p).subList(0, Math.min(words, p.length)));
    }

    private static String better(String a, String b) {
        return Integer.parseInt(b.split(" ")[2]) > Integer.parseInt(a.split(" ")[2]) ? b : a;
    }

    private static String items(String a, String b) {
        String[] p = a.split("\\s+");
        String[] q = b.split("\\s+");
        if (p.length < 3 || q.length < 3) {
            return p.length < 3 ? b : a;
        }

        Set<String> all = new TreeSet<>(List.of(p[2].split(",")));
        all.addAll(List.of(q[2].split(",")));
        return p[0] + " " + p[1] + " " + String.join(",", all);
    }

    private static void merge(Path old, Path here, String name, Function<String, String> key, java.util.function.BinaryOperator<String> both) throws IOException {
        Path from = old.resolve(name);
        Path to = here.resolve(name);
        if (!Files.exists(from)) {
            return;
        }

        List<String> notes = new ArrayList<>();
        Map<String, String> lines = new LinkedHashMap<>();

        for (Path f : List.of(to, from)) {
            if (!Files.exists(f)) {
                continue;
            }

            for (String l : Files.readAllLines(f, StandardCharsets.UTF_8)) {
                if (l.startsWith("#")) {
                    if (f == to || !Files.exists(to)) {
                        notes.add(l);
                    }
                } else if (!l.isBlank()) {
                    lines.merge(key.apply(l), l, both);
                }
            }
        }

        notes.addAll(lines.values());
        Files.createDirectories(to.getParent());
        Path tmp = to.resolveSibling(to.getFileName() + ".tmp");
        Files.write(tmp, notes, StandardCharsets.UTF_8);
        Files.move(tmp, to, StandardCopyOption.REPLACE_EXISTING);
    }

    private static int move(Path old, Path here, String name) throws IOException {
        Path from = old.resolve(name);
        Path to = here.resolve(name);
        if (!Files.isDirectory(from)) {
            return 0;
        }

        Files.createDirectories(to);
        List<Path> files;

        try (Stream<Path> s = Files.list(from)) {
            files = s.filter(f -> !f.getFileName().toString().startsWith("index")).toList();
        }

        int n = 0;

        for (Path f : files) {
            Path t = to.resolve(f.getFileName());
            if (!Files.exists(t)) {
                Files.move(f, t);
                n++;
            }
        }

        return n;
    }

    // Follows, profile cards and comments under Mine videos
    private static void social(Path from, Path to) throws IOException {
        if (!Files.exists(from)) {
            return;
        }

        Social s = new Social();
        s.read(from);
        if (Files.exists(to)) {
            s.read(to);
        }

        Path tmp = to.resolveSibling(to.getFileName() + ".tmp");
        s.write(tmp);
        Files.move(tmp, to, StandardCopyOption.REPLACE_EXISTING);
    }

    private static UUID id(DataInputStream in) throws IOException {
        return new UUID(in.readLong(), in.readLong());
    }

    private static void id(DataOutputStream out, UUID u) throws IOException {
        out.writeLong(u.getMostSignificantBits());
        out.writeLong(u.getLeastSignificantBits());
    }

    private record Card(String bio, String pronouns, int color, String link) {
    }

    private record Comment(UUID author, long time, String text) {
    }

    private static final class Social {
        final Map<UUID, Set<UUID>> follows = new HashMap<>();
        final Map<UUID, Card> cards = new HashMap<>();
        final Map<Long, Map<Long, Comment>> comments = new HashMap<>();
        final Map<Long, Map<Long, Long>> parents = new HashMap<>();
        final Map<UUID, Long> seen = new HashMap<>();

        void read(Path f) throws IOException {
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(f)))) {
                if (in.readInt() != SOCIAL) {
                    throw new IOException(f + " isn't a social file");
                }

                for (int n = in.readInt(); n > 0; n--) {
                    Set<UUID> set = this.follows.computeIfAbsent(id(in), k -> new LinkedHashSet<>());

                    for (int m = in.readInt(); m > 0; m--) {
                        set.add(id(in));
                    }
                }

                for (int n = in.readInt(); n > 0; n--) {
                    this.cards.put(id(in), new Card(in.readUTF(), in.readUTF(), in.readInt(), in.readUTF()));
                }

                for (int n = in.readInt(); n > 0; n--) {
                    Map<Long, Comment> list = this.comments.computeIfAbsent(in.readLong(), k -> new java.util.TreeMap<>());

                    for (int m = in.readInt(); m > 0; m--) {
                        list.put(in.readLong(), new Comment(id(in), in.readLong(), in.readUTF()));
                    }
                }

                for (int n = in.readInt(); n > 0; n--) {
                    this.seen.merge(id(in), in.readLong(), Math::min);
                }

                try {
                    for (int n = in.readInt(); n > 0; n--) {
                        this.parents.computeIfAbsent(in.readLong(), k -> new HashMap<>()).put(in.readLong(), in.readLong());
                    }
                } catch (EOFException ignored) {
                }
            }
        }

        void write(Path f) throws IOException {
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(f)))) {
                out.writeInt(SOCIAL);
                out.writeInt(this.follows.size());

                for (Map.Entry<UUID, Set<UUID>> e : this.follows.entrySet()) {
                    id(out, e.getKey());
                    out.writeInt(e.getValue().size());

                    for (UUID u : e.getValue()) {
                        id(out, u);
                    }
                }

                out.writeInt(this.cards.size());

                for (Map.Entry<UUID, Card> e : this.cards.entrySet()) {
                    id(out, e.getKey());
                    out.writeUTF(e.getValue().bio());
                    out.writeUTF(e.getValue().pronouns());
                    out.writeInt(e.getValue().color());
                    out.writeUTF(e.getValue().link());
                }

                out.writeInt(this.comments.size());

                for (Map.Entry<Long, Map<Long, Comment>> e : this.comments.entrySet()) {
                    out.writeLong(e.getKey());
                    out.writeInt(e.getValue().size());

                    for (Map.Entry<Long, Comment> c : e.getValue().entrySet()) {
                        out.writeLong(c.getKey());
                        id(out, c.getValue().author());
                        out.writeLong(c.getValue().time());
                        out.writeUTF(c.getValue().text());
                    }
                }

                out.writeInt(this.seen.size());

                for (Map.Entry<UUID, Long> e : this.seen.entrySet()) {
                    id(out, e.getKey());
                    out.writeLong(e.getValue());
                }

                List<long[]> replies = new ArrayList<>();
                this.parents.forEach((v, of) -> of.forEach((c, p) -> replies.add(new long[]{v, c, p})));
                out.writeInt(replies.size());

                for (long[] r : replies) {
                    out.writeLong(r[0]);
                    out.writeLong(r[1]);
                    out.writeLong(r[2]);
                }
            }
        }
    }
}
