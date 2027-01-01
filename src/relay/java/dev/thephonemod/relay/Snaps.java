package dev.thephonemod.relay;

import dev.thephonemod.proto.Mp4Check;
import dev.thephonemod.proto.Proto;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Stream;

final class Snaps {
    static final byte SEND = -111;
    static final byte VIEW = -112;
    static final byte SNAPS = -114;
    static final byte MEDIA = -115;
    private static final int TEXT = 0;
    private static final int PHOTO = 1;
    private static final int VIDEO = 2;
    private static final long LASTS_MS = 86400000L;
    private static final long UNOPENED_MS = 30L * LASTS_MS;
    private static final int MOST_RECIPIENTS = 20;
    private static final int MOST_WAITING = 1000;
    private static final long MOST_BYTES = 64L << 20;
    private static final int PAGE = 100;
    private final RelayCore relay;
    private final Map<Long, Item> items = new LinkedHashMap<>();
    private long bytes;
    private boolean dirty;

    private static final class Item {
        long id;
        UUID from;
        UUID to;
        long sent;
        long time;
        long viewed;
        int kind;
        int size;
        String text;

        boolean between(UUID a, UUID b) {
            return this.from.equals(a) && this.to.equals(b) || this.from.equals(b) && this.to.equals(a);
        }

        boolean over(long now) {
            return this.viewed > 0L ? now - this.viewed >= LASTS_MS : now - this.time >= UNOPENED_MS;
        }
    }

    Snaps(RelayCore relay) {
        this.relay = relay;
    }

    private Path file(String name) {
        return this.relay.dataFile.toAbsolutePath().resolveSibling(name);
    }

    private Path media(long id) {
        return this.file("phonelink-snaps").resolve(String.format("%016x", id));
    }

    void load() {
        synchronized (this.relay) {
            Path f = this.file("phonelink-snaps.txt");

            try {
                if (Files.exists(f)) {
                    for (String line : Files.readAllLines(f, StandardCharsets.UTF_8)) {
                        this.read(line.split("\t", -1));
                    }
                }

                this.cleanFolder();
            } catch (IOException e) {
                RelayCore.log("Couldn't read " + f.getFileName() + ": " + e);
            }
        }
    }

    private void read(String[] p) {
        try {
            if (p[0].equals("snap")) {
                Item i = new Item();
                i.id = Long.parseLong(p[1]);
                i.from = UUID.fromString(p[2]);
                i.to = UUID.fromString(p[3]);
                i.sent = Long.parseLong(p[4]);
                i.time = Long.parseLong(p[5]);
                i.viewed = Long.parseLong(p[6]);
                i.kind = Integer.parseInt(p[7]);
                i.size = Integer.parseInt(p[8]);
                i.text = new String(Base64.getDecoder().decode(p[9]), StandardCharsets.UTF_8);
                if (i.kind == TEXT || Files.exists(this.media(i.id))) {
                    this.items.put(i.id, i);
                    this.bytes += i.size;
                }
            }
        } catch (RuntimeException e) {
            RelayCore.log("Skipped a bad line about a snap");
        }
    }

    private void cleanFolder() throws IOException {
        Path dir = this.file("phonelink-snaps");
        if (Files.isDirectory(dir)) {
            List<Path> left;
            try (Stream<Path> s = Files.list(dir)) {
                left = s.filter(p -> p.getFileName().toString().matches("[0-9a-f]{16}")).toList();
            }

            for (Path p : left) {
                if (!this.items.containsKey(Long.parseUnsignedLong(p.getFileName().toString(), 16))) {
                    Files.deleteIfExists(p);
                }
            }
        }
    }

    void save() {
        synchronized (this.relay) {
            long now = System.currentTimeMillis();
            this.remove(i -> i.over(now));
            if (!this.dirty) {
                return;
            }

            StringBuilder b = new StringBuilder();

            for (Item i : this.items.values()) {
                b.append("snap\t").append(i.id).append('\t').append(i.from).append('\t').append(i.to).append('\t').append(i.sent).append('\t').append(i.time);
                b.append('\t').append(i.viewed).append('\t').append(i.kind).append('\t').append(i.size).append('\t');
                b.append(Base64.getEncoder().encodeToString(i.text.getBytes(StandardCharsets.UTF_8))).append('\n');
            }

            Path f = this.file("phonelink-snaps.txt");
            Path tmp = this.file("phonelink-snaps.txt.tmp");

            try {
                Files.writeString(tmp, b.toString(), StandardCharsets.UTF_8);
                Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
                this.dirty = false;
            } catch (IOException e) {
                RelayCore.log("Couldn't save " + f.getFileName() + ": " + e);
            }
        }
    }

    void arrived(RelayCore.Session s) {
        s.send(SNAPS, Proto.w().i(1).done());
        List<Item> mine = new ArrayList<>();

        for (Item i : this.items.values()) {
            if (i.from.equals(s.id) || i.to.equals(s.id)) {
                mine.add(i);
            }
        }

        for (int at = 0; at < mine.size(); at += PAGE) {
            this.show(s, mine.subList(at, Math.min(mine.size(), at + PAGE)), false);
        }
    }

    private void show(RelayCore.Session s, List<Item> list, boolean fresh) {
        long now = System.currentTimeMillis();
        Proto.Writer w = Proto.w().i(2).z(fresh).i(list.size());

        for (Item i : list) {
            boolean out = i.from.equals(s.id);
            w.l(i.id).u(out ? i.to : i.from).z(out).l(i.sent).l(now - i.time);
            w.l(i.viewed == 0L ? -1L : Math.max(0L, i.viewed + LASTS_MS - now)).i(i.kind).s(i.text);
        }

        s.send(SNAPS, w.done());
    }

    private void tell(UUID who, Item i, boolean fresh) {
        RelayCore.Session s = this.relay.online.get(who);
        if (s != null && s.snaps) {
            this.show(s, List.of(i), fresh);
        }
    }

    void send(RelayCore.Session s, Proto.Reader r) throws IOException {
        int n = r.i();
        if (s.id == null || n < 1 || n > MOST_RECIPIENTS) {
            return;
        }

        Set<UUID> to = new LinkedHashSet<>();

        for (int i = 0; i < n; i++) {
            to.add(r.u());
        }

        long sent = r.l();
        int kind = r.i();
        String text = r.s().strip();
        byte[] media = r.b();
        String no = this.problem(s, kind, text, media);
        if (no == null) {
            no = this.keep(s, to, sent, kind, text.length() > 500 ? text.substring(0, 500) : text, media);
        }

        if (no != null) {
            s.send(SNAPS, Proto.w().i(4).l(sent).s(no).done());
        }
    }

    private String problem(RelayCore.Session s, int kind, String text, byte[] media) {
        if (kind == TEXT) {
            if (text.isEmpty() || media.length > 0) {
                return "That message is empty.";
            }

            return s.texts.take(1.0) ? null : "You're sending messages too fast. Wait a moment.";
        }

        if (kind != PHOTO && kind != VIDEO || media.length > Proto.MAX_IMAGE) {
            return "That snap is too big.";
        }

        if (!s.imageBytes.take(Math.max(1000, media.length))) {
            return "You're sending snaps too fast. Wait a moment.";
        }

        if (kind == PHOTO ? !RelaySocial.looksLikeImage(media) : Mp4Check.problem(media, 720, 1280) != null) {
            return "That snap can't be sent.";
        }

        return this.relay instanceof RelaySocial social ? social.photoBlocked(s, media, "snap") : null;
    }

    private String keep(RelayCore.Session s, Set<UUID> to, long sent, int kind, String text, byte[] media) {
        synchronized (this.relay) {
            String no = "You can only send to your Snap friends.";
            boolean any = false;

            for (UUID who : to) {
                if (!this.relay.snapFriends.friends(s.id, who)) {
                    continue;
                }

                Item same = this.find(s.id, who, sent);
                if (same != null) {
                    this.tell(s.id, same, false);
                    any = true;
                } else if (!this.room(who, media.length)) {
                    no = "Their Snap is full. Try again once they've opened some.";
                } else {
                    Item i = new Item();
                    i.id = this.freeId();
                    i.from = s.id;
                    i.to = who;
                    i.sent = sent;
                    i.time = System.currentTimeMillis();
                    i.kind = kind;
                    i.size = media.length;
                    i.text = this.relay instanceof RelaySocial social ? social.filteredBetween(text, List.of(s.id, who)) : text;
                    if (media.length > 0 && !this.store(i.id, media)) {
                        return "The relay couldn't keep that snap.";
                    }

                    this.items.put(i.id, i);
                    this.bytes += i.size;
                    this.dirty = true;
                    any = true;
                    this.tell(who, i, true);
                    this.tell(s.id, i, false);
                }
            }

            return any ? null : no;
        }
    }

    private boolean store(long id, byte[] media) {
        try {
            Path f = this.media(id);
            Files.createDirectories(f.getParent());
            Files.write(f, media);
            return true;
        } catch (IOException e) {
            RelayCore.log("Couldn't keep a snap: " + e);
            return false;
        }
    }

    private long freeId() {
        long id = UUID.randomUUID().getMostSignificantBits();
        return this.items.containsKey(id) ? this.freeId() : id;
    }

    private Item find(UUID from, UUID to, long sent) {
        for (Item i : this.items.values()) {
            if (i.sent == sent && i.from.equals(from) && i.to.equals(to)) {
                return i;
            }
        }

        return null;
    }

    private boolean room(UUID who, int size) {
        int waiting = 0;
        long theirs = size;

        for (Item i : this.items.values()) {
            if (i.to.equals(who)) {
                waiting += i.viewed == 0L ? 1 : 0;
                theirs += i.size;
            }
        }

        return waiting < MOST_WAITING && theirs <= MOST_BYTES && this.bytes + size <= this.relay.storeBudget;
    }

    void view(RelayCore.Session s, Proto.Reader r) throws IOException {
        int n = r.i();
        if (s.id == null || n < 1 || n > PAGE || !s.actions.take(1.0)) {
            return;
        }

        synchronized (this.relay) {
            for (int k = 0; k < n; k++) {
                Item i = this.items.get(r.l());
                if (i == null || !i.to.equals(s.id)) {
                    continue;
                }

                if (i.viewed == 0L) {
                    i.viewed = System.currentTimeMillis();
                    this.dirty = true;
                    this.tell(i.to, i, false);
                    this.tell(i.from, i, false);
                }

                if (n == 1 && i.kind != TEXT) {
                    s.send(MEDIA, Proto.w().l(i.id).b(this.bytesOf(i.id)).done());
                }
            }
        }
    }

    private byte[] bytesOf(long id) {
        try {
            return Files.readAllBytes(this.media(id));
        } catch (IOException e) {
            return new byte[0];
        }
    }

    void forget(UUID a, UUID b) {
        this.remove(i -> i.between(a, b));
    }

    private void remove(Predicate<Item> which) {
        List<Item> gone = this.items.values().stream().filter(which).toList();

        for (Item i : gone) {
            this.items.remove(i.id);
            this.bytes -= i.size;
            this.dirty = true;

            try {
                Files.deleteIfExists(this.media(i.id));
            } catch (IOException e) {
                RelayCore.log("Couldn't delete a snap: " + e);
            }

            byte[] p = Proto.w().i(3).i(1).l(i.id).done();

            for (UUID who : List.of(i.from, i.to)) {
                RelayCore.Session s = this.relay.online.get(who);
                if (s != null && s.snaps) {
                    s.send(SNAPS, p);
                }
            }
        }
    }
}
