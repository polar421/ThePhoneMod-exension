package dev.thephonemod.relay;

import dev.thephonemod.proto.Proto;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;

abstract class RelayExtras extends RelayMine {
    private static final int SOCIAL_MAGIC = 1347179313;
    private static final int MAX_VOICE_PACKET = 1500;
    private final Map<UUID, Set<UUID>> follows = new HashMap<>();
    private final Map<UUID, Card> cards = new HashMap<>();
    private final Map<Long, List<MineComment>> mineComments = new HashMap<>();
    private final Map<UUID, Long> firstSeen = new HashMap<>();
    private boolean socialLoaded;
    private final Map<UUID, RateLimit> followLimits = new ConcurrentHashMap<>();
    private final Map<UUID, RateLimit> commentLimits = new ConcurrentHashMap<>();

    RelayExtras(int port, boolean onlineMode, Path dataFile, Path keyFile, int historyDays, Path updatesDir) {
        super(port, onlineMode, dataFile, keyFile, historyDays, updatesDir);
    }

    private Path socialFile() {
        return this.dataFile.toAbsolutePath().resolveSibling("phonelink-social.dat");
    }

    private synchronized void loadSocial() {
        if (!this.socialLoaded) {
            this.socialLoaded = true;
            Path f = this.socialFile();
            if (Files.exists(f)) {
                try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(f)))) {
                    if (in.readInt() != 1347179313) {
                        throw new IOException("not a social file");
                    }

                    for (int n = in.readInt(); n > 0; n--) {
                        UUID who = id(in);
                        Set<UUID> set = new LinkedHashSet<>();

                        for (int m = in.readInt(); m > 0; m--) {
                            set.add(id(in));
                        }

                        this.follows.put(who, set);
                    }

                    for (int n = in.readInt(); n > 0; n--) {
                        this.cards.put(id(in), new Card(in.readUTF(), in.readUTF(), in.readInt(), in.readUTF()));
                    }

                    for (int n = in.readInt(); n > 0; n--) {
                        long video = in.readLong();
                        List<MineComment> list = new ArrayList<>();

                        for (int m = in.readInt(); m > 0; m--) {
                            list.add(new MineComment(in.readLong(), id(in), in.readLong(), in.readUTF(), 0L));
                        }

                        this.mineComments.put(video, list);
                    }

                    for (int n = in.readInt(); n > 0; n--) {
                        this.firstSeen.put(id(in), in.readLong());
                    }

                    try {
                        for (int n = in.readInt(); n > 0; n--) {
                            long video = in.readLong();
                            long cid = in.readLong();
                            long parent = in.readLong();
                            List<MineComment> list = this.mineComments.get(video);
                            if (list != null) {
                                for (int i = 0; i < list.size(); i++) {
                                    if (list.get(i).id() == cid) {
                                        list.set(i, list.get(i).withParent(parent));
                                    }
                                }
                            }
                        }
                    } catch (EOFException end) {
                    }
                } catch (IOException e) {
                    log("Couldn't read " + f.getFileName() + ": " + e.getMessage());
                }
            }
        }
    }

    private synchronized void saveSocial() {
        Path f = this.socialFile();
        Path tmp = f.resolveSibling(f.getFileName() + ".tmp");

        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp)))) {
            out.writeInt(1347179313);
            out.writeInt(this.follows.size());

            for (Entry<UUID, Set<UUID>> e : this.follows.entrySet()) {
                id(out, e.getKey());
                out.writeInt(e.getValue().size());

                for (UUID u : e.getValue()) {
                    id(out, u);
                }
            }

            out.writeInt(this.cards.size());

            for (Entry<UUID, Card> e : this.cards.entrySet()) {
                id(out, e.getKey());
                Card c = e.getValue();
                out.writeUTF(c.bio());
                out.writeUTF(c.pronouns());
                out.writeInt(c.color());
                out.writeUTF(c.link());
            }

            out.writeInt(this.mineComments.size());

            for (Entry<Long, List<MineComment>> e : this.mineComments.entrySet()) {
                out.writeLong(e.getKey());
                out.writeInt(e.getValue().size());

                for (MineComment c : e.getValue()) {
                    out.writeLong(c.id());
                    id(out, c.author());
                    out.writeLong(c.time());
                    out.writeUTF(c.text());
                }
            }

            out.writeInt(this.firstSeen.size());

            for (Entry<UUID, Long> e : this.firstSeen.entrySet()) {
                id(out, e.getKey());
                out.writeLong(e.getValue());
            }

            int replies = 0;

            for (List<MineComment> l : this.mineComments.values()) {
                for (MineComment c : l) {
                    if (c.parent() != 0L) {
                        replies++;
                    }
                }
            }

            out.writeInt(replies);

            for (Entry<Long, List<MineComment>> e : this.mineComments.entrySet()) {
                for (MineComment c : e.getValue()) {
                    if (c.parent() != 0L) {
                        out.writeLong(e.getKey());
                        out.writeLong(c.id());
                        out.writeLong(c.parent());
                    }
                }
            }
        } catch (IOException e) {
            log("Couldn't save " + f.getFileName() + ": " + e.getMessage());
            return;
        }

        try {
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            try {
                Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e2) {
                log("Couldn't save " + f.getFileName() + ": " + e2.getMessage());
            }
        }
    }

    private static UUID id(DataInputStream in) throws IOException {
        return new UUID(in.readLong(), in.readLong());
    }

    private static void id(DataOutputStream out, UUID u) throws IOException {
        out.writeLong(u.getMostSignificantBits());
        out.writeLong(u.getLeastSignificantBits());
    }

    void noteSeen(UUID who) {
        this.loadSocial();
        synchronized (this) {
            if (this.firstSeen.putIfAbsent(who, System.currentTimeMillis()) == null) {
                this.saveSocial();
            }
        }
    }

    @Override
    synchronized boolean authorShown(UUID viewer, UUID author, UUID filter) {
        if (!filter.equals(Proto.FOLLOWING)) {
            return super.authorShown(viewer, author, filter);
        }

        this.loadSocial();
        Set<UUID> f = this.follows.get(viewer);
        return f != null && f.contains(author);
    }

    void follow(Session s, UUID who, boolean on) {
        this.loadSocial();
        if (!who.equals(s.id)) {
            if (on && !this.followLimits.computeIfAbsent(s.id, k -> new RateLimit(1.0, 20.0)).take(1.0)) {
                this.error(s, "You're following people too fast. Wait a moment.");
            } else {
                boolean notify = false;
                synchronized (this) {
                    if (!this.idToName.containsKey(who)) {
                        return;
                    }

                    if (on && this.blockedEither(s.id, who)) {
                        this.error(s, "You can't follow that player.");
                        return;
                    }

                    Set<UUID> mine = this.follows.computeIfAbsent(s.id, k -> new LinkedHashSet<>());
                    if (on && mine.size() >= 1000) {
                        this.error(s, "You're following as many people as you can.");
                        return;
                    }

                    boolean changed = on ? mine.add(who) : mine.remove(who);
                    if (mine.isEmpty()) {
                        this.follows.remove(s.id);
                    }

                    if (changed) {
                        this.saveSocial();
                        notify = on;
                    }
                }

                s.send((byte)-64, this.followingFrame(s.id));
                if (notify) {
                    this.sendTo(who, (byte)-68, Proto.w().u(s.id).s(s.name).done());
                }

                this.cardGet(s, who);
            }
        }
    }

    synchronized byte[] followingFrame(UUID who) {
        this.loadSocial();
        Set<UUID> f = this.follows.getOrDefault(who, Set.of());
        List<UUID> shown = new ArrayList<>();

        for (UUID u : f) {
            if (!this.blockedEither(who, u)) {
                shown.add(u);
            }
        }

        Proto.Writer w = Proto.w().i(shown.size());

        for (UUID u : shown) {
            w.u(u).s(this.idToName.getOrDefault(u, "?"));
        }

        return w.done();
    }

    @Override
    synchronized void onBlocked(UUID a, UUID b) {
        super.onBlocked(a, b);
        this.loadSocial();
        boolean changed = false;
        Set<UUID> fa = this.follows.get(a);
        Set<UUID> fb = this.follows.get(b);
        if (fa != null) {
            changed |= fa.remove(b);
        }

        if (fb != null) {
            changed |= fb.remove(a);
        }

        if (changed) {
            this.saveSocial();
        }
    }

    void cardSet(Session s, String bio, String pronouns, int color, String link) {
        this.loadSocial();
        bio = this.filtered(RelaySocial.clean(bio, 200, true));
        pronouns = this.filtered(RelaySocial.clean(pronouns, 24, false));
        link = RelaySocial.clean(link, 80, false);
        if (!link.isEmpty() && !link.matches("(?i)(https?://)?[a-z0-9.-]+\\.[a-z]{2,}(/[A-Za-z0-9._~%/?#=&+-]*)?")) {
            link = "";
        }

        synchronized (this) {
            this.cards.put(s.id, new Card(bio, pronouns, 0xFF000000 | color & 16777215, this.filtered(link)));
            this.saveSocial();
        }

        this.cardGet(s, s.id);
    }

    void cardGet(Session s, UUID who) {
        this.loadSocial();
        Proto.Writer w;
        synchronized (this) {
            String name = this.idToName.get(who);
            if (name == null || this.blockedEither(s.id, who)) {
                this.error(s, "That player isn't on The Phone Mod.");
                return;
            }

            Card c = this.cards.getOrDefault(who, new Card("", "", 0, ""));
            int followers = 0;

            for (Entry<UUID, Set<UUID>> e : this.follows.entrySet()) {
                if (e.getValue().contains(who)) {
                    followers++;
                }
            }

            int following = this.follows.getOrDefault(who, Set.of()).size();
            boolean youFollow = this.follows.getOrDefault(s.id, Set.of()).contains(who);
            RelayLive.Live l = this.lives.get(who);
            int posts = 0;

            for (BlogPost p : this.blog) {
                if (p.author().equals(who)) {
                    posts++;
                }
            }

            w = Proto.w()
                .u(who)
                .s(name)
                .s(c.bio())
                .s(c.pronouns())
                .i(c.color())
                .s(c.link())
                .i(followers)
                .i(following)
                .z(youFollow)
                .z(l != null && this.online.containsKey(who))
                .s(l == null ? "" : l.title)
                .i(this.mineCount(who))
                .i(posts)
                .l(this.firstSeen.getOrDefault(who, 0L));
        }

        s.send((byte)-65, w.done());
    }

    private byte[] mineCommentsFrame(Session s, long video) {
        synchronized (this) {
            List<MineComment> all = this.mineComments.getOrDefault(video, List.of());
            List<MineComment> shown = new ArrayList<>();

            for (MineComment c : all) {
                if (!this.blockedEither(s.id, c.author())) {
                    shown.add(c);
                }
            }

            Proto.Writer w = Proto.w().l(video).i(shown.size());

            for (MineComment c : shown) {
                w.l(c.id()).u(c.author()).s(this.idToName.getOrDefault(c.author(), "?")).l(c.time()).s(c.text());
            }

            Set<Long> ids = new HashSet<>();

            for (MineComment c : shown) {
                ids.add(c.id());
            }

            List<MineComment> replies = new ArrayList<>();

            for (MineComment c : shown) {
                if (c.parent() != 0L && ids.contains(c.parent())) {
                    replies.add(c);
                }
            }

            w.i(replies.size());

            for (MineComment c : replies) {
                w.l(c.id()).l(c.parent());
            }

            return w.done();
        }
    }

    void mineComments(Session s, long video) {
        this.loadSocial();
        if (this.mineAuthor(video) == null) {
            s.send((byte)-66, Proto.w().l(video).i(0).done());
        } else {
            s.watchingMine = video;
            s.send((byte)-66, this.mineCommentsFrame(s, video));
        }
    }

    void mineComment(Session s, long video, String text, long parent) {
        this.loadSocial();
        String t = this.filtered(RelaySocial.clean(text, 200, false));
        if (!t.isEmpty()) {
            UUID author = this.mineAuthor(video);
            if (author == null) {
                this.error(s, "That video has been deleted.");
            } else if (!this.commentLimits.computeIfAbsent(s.id, k -> new RateLimit(0.16666666666666666, 4.0)).take(1.0)) {
                this.error(s, "You're commenting too fast. Wait a moment.");
            } else {
                MineComment target = null;
                synchronized (this) {
                    if (this.blockedEither(s.id, author)) {
                        this.error(s, "You can't comment on that video.");
                        return;
                    }

                    List<MineComment> list = this.mineComments.computeIfAbsent(video, k -> new ArrayList<>());
                    long top = 0L;
                    if (parent != 0L) {
                        for (MineComment c : list) {
                            if (c.id() == parent && !this.blockedEither(s.id, c.author())) {
                                target = c;
                            }
                        }

                        if (target != null) {
                            top = target.id();

                            for (MineComment c : list) {
                                if (target.parent() != 0L && c.id() == target.parent()) {
                                    top = c.id();
                                }
                            }

                            if (top != target.id()) {
                                t = RelaySocial.replyText(t, this.idToName.getOrDefault(target.author(), "?"), 200);
                            }
                        }
                    }

                    long id = Math.max(System.currentTimeMillis(), list.isEmpty() ? 0L : list.get(list.size() - 1).id() + 1L);
                    list.add(new MineComment(id, s.id, System.currentTimeMillis(), t, top));

                    while (list.size() > 200) {
                        list.remove(0);
                    }

                    this.saveSocial();
                }

                this.mineCommentsChanged(video);
                if (target != null && !target.author().equals(s.id)) {
                    Session to = this.online.get(target.author());
                    if (to != null && to.id != null && !this.blockedEither(s.id, target.author())) {
                        to.send((byte)-78, Proto.w().l(video).u(s.id).s(s.name).s(t).done());
                    }
                }
            }
        }
    }

    void mineCommentDelete(Session s, long video, long comment) {
        this.loadSocial();
        UUID author = this.mineAuthor(video);
        synchronized (this) {
            List<MineComment> list = this.mineComments.get(video);
            if (list == null) {
                return;
            }

            boolean owner = s.id.equals(author) || this.isStaff(s.id);
            if (!list.removeIf(c -> c.id() == comment && (owner || c.author().equals(s.id)))) {
                return;
            }

            list.replaceAll(c -> c.parent() == comment ? c.withParent(0L) : c);
            this.saveSocial();
        }

        this.mineCommentsChanged(video);
    }

    private void mineCommentsChanged(long video) {
        for (Session o : this.online.values()) {
            if (o.id != null && o.watchingMine == video) {
                o.send((byte)-66, this.mineCommentsFrame(o, video));
            }
        }
    }

    @Override
    void onMineDeleted(long video) {
        this.loadSocial();
        synchronized (this) {
            if (this.mineComments.remove(video) != null) {
                this.saveSocial();
            }
        }
    }

    synchronized String mineCommentCopy(long id, UUID author) {
        this.loadSocial();

        for (List<MineComment> list : this.mineComments.values()) {
            for (MineComment c : list) {
                if (c.id() == id && c.author().equals(author)) {
                    return "Mine comment: " + c.text();
                }
            }
        }

        return null;
    }

    synchronized String cardCopy(UUID author) {
        this.loadSocial();
        Card c = this.cards.get(author);
        return c == null ? null : "profile card: pronouns \"" + c.pronouns() + "\", bio \"" + c.bio() + "\", link \"" + c.link() + "\"";
    }

    void liveAudio(Session s, int kind, byte[] data) {
        if (kind == 1 || kind == 2) {
            if (data.length != 0 && data.length <= (kind == 1 ? 1500 : 8000)) {
                if (s.mediaBytes.take(data.length)) {
                    RelayLive.Live l = this.lives.get(s.id);
                    if (l != null && !l.viewers.isEmpty()) {
                        byte[] out = Proto.w().u(s.id).i(kind).b(data).done();

                        for (UUID v : l.viewers) {
                            this.sendTo(v, (byte)-67, out);
                        }
                    }
                }
            }
        }
    }

    record Card(String bio, String pronouns, int color, String link) {
    }

    record MineComment(long id, UUID author, long time, String text, long parent) {
        MineComment withParent(long p) {
            return new MineComment(this.id, this.author, this.time, this.text, p);
        }
    }
}
