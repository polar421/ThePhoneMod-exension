package dev.thephonemod.relay;

import dev.thephonemod.proto.Proto;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

final class SnapFriends {
    static final byte FRIEND = -110;
    static final byte FRIENDS = -113;
    private static final int MOST_FRIENDS = 1000;
    private static final String NOT_FOUND = "That player isn't on The Phone Mod.";
    private final RelayCore relay;
    private final Map<UUID, Set<UUID>> added = new HashMap<>();
    private boolean dirty;

    SnapFriends(RelayCore relay) {
        this.relay = relay;
    }

    private Path file() {
        return this.relay.dataFile.toAbsolutePath().resolveSibling("phonelink-snap.txt");
    }

    void load() {
        synchronized (this.relay) {
            Path f = this.file();

            try {
                if (Files.exists(f)) {
                    for (String line : Files.readAllLines(f, StandardCharsets.UTF_8)) {
                        this.read(line.split("\t"));
                    }
                }
            } catch (IOException e) {
                RelayCore.log("Couldn't read " + f.getFileName() + ": " + e);
            }
        }
    }

    private void read(String[] p) {
        try {
            if (p[0].equals("friend")) {
                this.added.computeIfAbsent(UUID.fromString(p[1]), k -> new HashSet<>()).add(UUID.fromString(p[2]));
            }
        } catch (RuntimeException e) {
            RelayCore.log("Skipped a bad line about Snap friends");
        }
    }

    void save() {
        synchronized (this.relay) {
            if (!this.dirty) {
                return;
            }

            StringBuilder b = new StringBuilder();
            this.added.forEach((who, others) -> others.forEach(o -> b.append("friend\t").append(who).append('\t').append(o).append('\n')));
            Path f = this.file();
            Path tmp = f.resolveSibling(f.getFileName() + ".tmp");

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
        synchronized (this.relay) {
            if (s.snaps) {
                return;
            }

            s.snaps = true;
            Set<UUID> others = new LinkedHashSet<>(this.added.getOrDefault(s.id, Set.of()));
            this.added.forEach((who, theirs) -> {
                if (theirs.contains(s.id)) {
                    others.add(who);
                }
            });
            others.removeIf(o -> this.state(s.id, o) == Proto.CONTACT_NONE);
            Proto.Writer w = Proto.w().i(1).i(others.size());

            for (UUID o : others) {
                this.person(w, s.id, o);
            }

            s.send(FRIENDS, w.done());

            for (UUID o : others) {
                this.picture(s, o);
            }

            this.relay.snaps.arrived(s);
        }
    }

    void change(RelayCore.Session s, Proto.Reader r) throws IOException {
        if (s.id == null || !s.actions.take(1.0)) {
            return;
        }

        synchronized (this.relay) {
            switch (r.i()) {
                case 0 -> this.remove(s.id, r.u());
                case 1 -> this.add(s, r.u());
                case 2 -> this.add(s, this.relay.nameToId.get(r.s().strip().toLowerCase(Locale.ROOT)));
                default -> {
                }
            }
        }
    }

    private void add(RelayCore.Session s, UUID other) {
        if (other == null || !this.relay.idToName.containsKey(other) || this.blocks(other, s.id)) {
            this.relay.error(s, NOT_FOUND);
        } else if (other.equals(s.id)) {
            this.relay.error(s, "You can't add yourself.");
        } else if (this.blocks(s.id, other)) {
            this.relay.error(s, "You've blocked that player. Unblock them in Contacts first.");
        } else {
            Set<UUID> mine = this.added.computeIfAbsent(s.id, k -> new HashSet<>());
            if (!mine.contains(other)) {
                if (mine.size() >= MOST_FRIENDS) {
                    this.relay.error(s, "You've reached the Snap friend limit (" + MOST_FRIENDS + ").");
                    return;
                }

                if (!this.hasAdded(other, s.id) && !s.snapAdds.take(1.0)) {
                    this.relay.error(s, "You're adding people too fast. Wait a moment.");
                    return;
                }

                mine.add(other);
                this.dirty = true;
                this.tell(other, s.id);
            }

            this.tell(s.id, other);
        }
    }

    void remove(UUID a, UUID b) {
        if (this.drop(a, b) | this.drop(b, a)) {
            this.dirty = true;
            this.relay.snaps.forget(a, b);
            this.tell(b, a);
        }

        this.tell(a, b);
    }

    private boolean drop(UUID who, UUID other) {
        Set<UUID> theirs = this.added.get(who);
        return theirs != null && theirs.remove(other);
    }

    boolean friends(UUID a, UUID b) {
        return this.state(a, b) == Proto.CONTACT_MUTUAL;
    }

    private boolean hasAdded(UUID who, UUID other) {
        return this.added.getOrDefault(who, Set.of()).contains(other);
    }

    private boolean blocks(UUID who, UUID other) {
        return this.relay.blocked.getOrDefault(who, Set.of()).contains(other);
    }

    private int state(UUID me, UUID other) {
        if (this.blocks(me, other) || this.blocks(other, me)) {
            return Proto.CONTACT_NONE;
        }

        return (this.hasAdded(me, other) ? Proto.CONTACT_OUTGOING : 0) | (this.hasAdded(other, me) ? Proto.CONTACT_INCOMING : 0);
    }

    private void person(Proto.Writer w, UUID me, UUID other) {
        w.u(other).s(this.relay.idToName.getOrDefault(other, "?")).i(this.state(me, other));
    }

    private void tell(UUID me, UUID other) {
        RelayCore.Session s = this.relay.online.get(me);
        if (s != null && s.snaps) {
            Proto.Writer w = Proto.w().i(2).i(1);
            this.person(w, me, other);
            s.send(FRIENDS, w.done());
            if (this.state(me, other) != Proto.CONTACT_NONE) {
                this.picture(s, other);
            }
        }
    }

    private void picture(RelayCore.Session s, UUID who) {
        byte[] png = this.relay.avatars.get(who);
        if (png != null) {
            s.send((byte)93, Proto.w().u(who).b(png).done());
        }
    }
}
