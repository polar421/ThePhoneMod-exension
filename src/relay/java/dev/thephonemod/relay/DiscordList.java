package dev.thephonemod.relay;

import dev.thephonemod.proto.Proto;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

// Who has been given the Discord app, by the owners and moderators
final class DiscordList {
    static final byte ASK = -25;
    private static final byte STATE = -86;
    private static final byte LIST = -87;
    private static final String FIRST = "1.4.0";
    private static final int MOST = 5000;
    private static final int SHOWN = 200;
    private final RelayCore relay;
    private final Map<UUID, Given> given = new LinkedHashMap<>();
    private boolean loaded;

    DiscordList(RelayCore relay) {
        this.relay = relay;
    }

    private Path file() {
        return this.relay.dataFile.toAbsolutePath().resolveSibling("phonelink-discord.txt");
    }

    private void load() {
        if (this.loaded) {
            return;
        }

        try {
            if (Files.exists(this.file())) {
                for (String line : Files.readAllLines(this.file(), StandardCharsets.UTF_8)) {
                    String[] p = line.strip().split(" ");
                    if (p.length >= 4) {
                        this.given.put(UUID.fromString(p[0]), new Given(p[1], Long.parseLong(p[2]), Boolean.parseBoolean(p[3])));
                    }
                }
            }

            this.loaded = true;
        } catch (IOException | IllegalArgumentException e) {
            RelayCore.log("Couldn't read who has the Discord app: " + e);
        }
    }

    private boolean save() {
        if (!this.loaded) {
            return false;
        }

        List<String> lines = new ArrayList<>();
        this.given.forEach((id, g) -> lines.add(id + " " + g.name + " " + g.at + " " + g.told));

        try {
            Path tmp = this.file().resolveSibling("phonelink-discord.tmp");
            Files.write(tmp, lines, StandardCharsets.UTF_8);
            Files.move(tmp, this.file(), StandardCopyOption.REPLACE_EXISTING);
            return true;
        } catch (IOException e) {
            RelayCore.log("Couldn't save who has the Discord app: " + e);
            return false;
        }
    }

    private static boolean knows(RelayCore.Session s) {
        return s != null && s.modVersion != null && Proto.validVersion(s.modVersion) && Proto.compareVersions(s.modVersion, FIRST) >= 0;
    }

    synchronized void tell(RelayCore.Session s) {
        if (!knows(s) || s.id == null) {
            return;
        }

        this.load();
        Given g = this.given.get(s.id);
        s.send(STATE, Proto.w().z(g != null).l(g == null || g.told ? 0L : g.at).done());
        if (g != null && !g.told) {
            g.told = true;
            this.save();
        }
    }

    void ask(RelayCore.Session s, Proto.Reader r) throws IOException {
        int what = r.i();
        String name = r.s().strip();
        if (!this.relay.isStaff(s.id)) {
            return;
        }

        UUID id;
        synchronized (this.relay) {
            id = this.relay.nameToId.get(name.toLowerCase(Locale.ROOT));
            name = id == null ? name : this.relay.idToName.getOrDefault(id, name);
        }

        synchronized (this) {
            this.load();
            this.list(s, what == 0 ? "" : this.change(s, what == 1, id, name));
        }
    }

    private String change(RelayCore.Session by, boolean give, UUID id, String name) {
        if (!name.matches("[A-Za-z0-9_]{1,16}")) {
            return "Type a player's name";
        }

        if (!this.loaded) {
            return "The relay couldn't read its list. Nothing changed";
        }

        for (Map.Entry<UUID, Given> e : this.given.entrySet()) {
            if (!give && e.getValue().name.equalsIgnoreCase(name)) {
                id = e.getKey();
            }
        }

        if (id == null) {
            return name + " hasn't used the phone on this relay yet";
        }

        Given before = this.given.get(id);
        if (give == (before != null)) {
            return give ? name + " already has Discord" : name + " doesn't have Discord";
        }

        if (give && this.given.size() >= MOST) {
            return "The list is full";
        }

        if (give) {
            this.given.put(id, new Given(name, System.currentTimeMillis(), false));
        } else {
            this.given.remove(id);
        }

        if (!this.save()) {
            if (before == null) {
                this.given.remove(id);
            } else {
                this.given.put(id, before);
            }

            return "The relay couldn't save that. Nothing changed";
        }

        RelayCore.log(by.name + (give ? " gave Discord to " : " took Discord from ") + name);
        RelayCore.Session to = this.relay.online.get(id);
        this.tell(to);
        if (!give) {
            return name + " no longer has Discord";
        }

        return "Gave Discord to " + name + (knows(to) ? "" : to == null ? ". They'll hear when they're back" : ". They need the new update first");
    }

    private void list(RelayCore.Session s, String note) {
        List<Map.Entry<UUID, Given>> all = new ArrayList<>(this.given.entrySet());
        all.sort((a, b) -> Long.compare(b.getValue().at, a.getValue().at));
        List<Map.Entry<UUID, Given>> shown = all.subList(0, Math.min(SHOWN, all.size()));
        Proto.Writer w = Proto.w().s(note).i(all.size()).i(shown.size());
        for (Map.Entry<UUID, Given> e : shown) {
            RelayCore.Session o = this.relay.online.get(e.getKey());
            w.s(e.getValue().name).i(o == null ? 0 : knows(o) ? 1 : 2);
        }

        s.send(LIST, w.done());
    }

    private static final class Given {
        final String name;
        final long at;
        boolean told;

        Given(String name, long at, boolean told) {
            this.name = name;
            this.at = at;
            this.told = told;
        }
    }
}
