package dev.thephonemod.relay;

import dev.thephonemod.proto.Proto;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;

abstract class RelaySocial extends RelayCore {
    private static final int MAX_GROUPS_PER_PLAYER = 100;
    private static final int MAX_CONTACTS_PER_PLAYER = 1000;
    final Map<Long, Call> calls = new HashMap<>();
    static final int MAX_BLOG_POSTS = 1000;
    static final int MAX_BLOG_POSTS_PER_AUTHOR = 100;
    static final long EARN_PER_HOUR = 4000L;
    static final long EARN_SLACK = 3000L;
    static final long FIRST_BACKUP_MAX_EARNED = 100000L;

    RelaySocial(int port, boolean onlineMode, Path dataFile, Path keyFile, int historyDays, Path updatesDir) {
        super(port, onlineMode, dataFile, keyFile, historyDays, updatesDir);
    }

    abstract void leave(UUID who, long call);

    abstract void dropFromCall(UUID who, long call);

    boolean hasAdded(UUID who, UUID other) {
        Set<UUID> a = this.added.get(who);
        return a != null && a.contains(other);
    }

    boolean mutual(UUID a, UUID b) {
        return this.hasAdded(a, b) && this.hasAdded(b, a);
    }

    void share(Session s, List<UUID> to, byte[] status) {
        if (s.id != null && status.length <= 16384) {
            byte[] frame = Proto.w().u(s.id).s(s.name).b(status).done();
            Set<UUID> sent = new HashSet<>();

            for (UUID t : to) {
                if (!t.equals(s.id) && sent.add(t)) {
                    Session o;
                    synchronized (this) {
                        if (!this.mutual(s.id, t)) {
                            continue;
                        }

                        o = this.online.get(t);
                    }

                    if (o != null) {
                        o.send((byte)91, frame);
                    }
                }
            }
        }
    }

    abstract String photoBlocked(Session s, byte[] jpeg, String where);

    abstract String filtered(String text);

    abstract String filteredBetween(String text, Collection<UUID> people);

    boolean allows(UUID to, UUID from) {
        return !this.blockedEither(to, from) && (!this.contactsOnly.contains(to) || this.hasAdded(to, from));
    }

    // in a group, knowing whoever made it is enough
    boolean mayCall(UUID to, UUID from, UUID owner) {
        Session o = this.online.get(to);
        return o != null && o.anyoneCalls || this.hasAdded(to, from) || owner != null && (owner.equals(to) || this.hasAdded(to, owner));
    }

    synchronized boolean hasBlocked(UUID who, UUID other) {
        Set<UUID> b = this.blocked.get(who);
        return b != null && b.contains(other);
    }

    void onBlocked(UUID who, UUID other) {
    }

    synchronized boolean blockedEither(UUID a, UUID b) {
        return this.hasBlocked(a, b) || this.hasBlocked(b, a);
    }

    @Override
    boolean hiddenFrom(UUID viewer, UUID sender) {
        return this.blockedEither(viewer, sender);
    }

    synchronized boolean blockedWithAny(UUID who, Collection<UUID> others) {
        for (UUID o : others) {
            if (!o.equals(who) && this.blockedEither(who, o)) {
                return true;
            }
        }

        return false;
    }

    byte[] blocksFrame(UUID who) {
        Set<UUID> b = this.blocked.getOrDefault(who, Set.of());
        Proto.Writer w = Proto.w().i(b.size());

        for (UUID o : b) {
            w.u(o).s(this.idToName.getOrDefault(o, "?"));
        }

        return w.done();
    }

    void block(Session s, UUID other) {
        synchronized (this) {
            if (other.equals(s.id) || !this.idToName.containsKey(other)) {
                return;
            }

            Set<UUID> mine = this.blocked.computeIfAbsent(s.id, k -> new HashSet<>());
            if (mine.size() >= 1000 || !mine.add(other)) {
                return;
            }

            Set<UUID> a = this.added.get(s.id);
            Set<UUID> b = this.added.get(other);
            if (a != null) {
                a.remove(other);
            }

            if (b != null) {
                b.remove(s.id);
            }

            this.dirty = true;
            this.onBlocked(s.id, other);
            this.contactChanged(s.id, other);
            this.sendTo(s.id, (byte)92, this.blocksFrame(s.id));

            for (Call c : List.copyOf(this.calls.values())) {
                boolean meIn = c.participants.contains(s.id);
                boolean meAsked = c.invited.contains(s.id);
                boolean themIn = c.participants.contains(other);
                boolean themAsked = c.invited.contains(other);
                if ((meIn || meAsked) && (themIn || themAsked)) {
                    if (c.group == null) {
                        this.leave(s.id, c.id);
                    } else if (meAsked && themIn) {
                        this.dropFromCall(s.id, c.id);
                    } else {
                        this.dropFromCall(other, c.id);
                    }
                }
            }
        }

        log(s.name + " blocked " + this.idToName.getOrDefault(other, "?"));
    }

    void unblock(Session s, UUID other) {
        synchronized (this) {
            Set<UUID> mine = this.blocked.get(s.id);
            if (mine != null && mine.remove(other)) {
                if (mine.isEmpty()) {
                    this.blocked.remove(s.id);
                }

                this.dirty = true;
                this.sendTo(s.id, (byte)92, this.blocksFrame(s.id));
            }
        }
    }

    Set<UUID> related(UUID id) {
        Set<UUID> r = new LinkedHashSet<>(this.added.getOrDefault(id, Set.of()));

        for (Entry<UUID, Set<UUID>> e : this.added.entrySet()) {
            if (e.getValue().contains(id)) {
                r.add(e.getKey());
            }
        }

        for (Group g : this.groups.values()) {
            if (g.members.contains(id)) {
                r.addAll(g.members);
            }
        }

        r.remove(id);
        r.removeIf(o -> this.blockedEither(id, o));
        return r;
    }

    void setAvatar(Session s, byte[] png) {
        if (png.length <= 32768) {
            if (png.length <= 0 || png.length > 8 && (png[0] & 255) == 137 && png[1] == 80 && png[2] == 78 && png[3] == 71) {
                if (!s.avatarSets.take(1.0)) {
                    this.error(s, "You're changing your profile picture too often. Try again in a few seconds.");
                } else {
                    String unsafe = this.photoBlocked(s, png, "profile picture");
                    if (unsafe != null) {
                        this.error(s, "Your profile picture was blocked by the relay's safety check.");
                    } else {
                        Set<UUID> to;
                        synchronized (this) {
                            byte[] old = png.length == 0 ? this.avatars.remove(s.id) : this.avatars.put(s.id, png);
                            if (Arrays.equals(old, png.length == 0 ? null : png)) {
                                return;
                            }

                            this.dirty = true;
                            to = this.related(s.id);
                        }

                        byte[] f = Proto.w().u(s.id).b(png).done();

                        for (UUID o : to) {
                            Session os = this.online.get(o);
                            if (os != null) {
                                os.send((byte)93, f);
                            }
                        }
                    }
                }
            }
        }
    }

    synchronized byte[] profileFrame(UUID id) {
        Profile p = this.profiles.get(id);
        return p == null
            ? Proto.w().z(false).l(0L).i(0).l(0L).b(new byte[0]).done()
            : Proto.w().z(true).l(p.time()).i(p.coins()).l(p.earned()).b(p.data()).done();
    }

    void profileSave(Session s, long time, int coins, long earned, byte[] data) {
        if (this.backups && s.id != null) {
            String why = null;
            boolean resend = false;
            long now = System.currentTimeMillis();
            synchronized (this) {
                Profile old = this.profiles.get(s.id);
                earned = Math.max(earned, Math.max(0, coins));
                if (data.length > 65536) {
                    why = "Too much to back up";
                } else if (coins < 0 || time <= 0L || time > now + 86400000L) {
                    why = "That backup doesn't add up";
                } else if (old != null && time <= old.time()) {
                    why = "The relay has a newer backup";
                    resend = true;
                } else if (old == null && earned > 100000L) {
                    why = "More coins than a first backup can hold";
                } else if (old != null && earned > old.earned()) {
                    double hours = Math.max(0L, now - old.savedAt()) / 3600000.0;
                    if (earned - old.earned() > 12000.0 * hours + 20000.0) {
                        why = "Coins grew faster than the games pay; it will back up again later";
                    }
                }

                if (why == null) {
                    long keepEarned = old == null ? earned : Math.max(old.earned(), earned);
                    this.profiles.put(s.id, new Profile(time, coins, Math.max(keepEarned, coins), now, data));
                    this.dirty = true;
                }
            }

            if (why != null) {
                log(s.name + "'s backup wasn't kept: " + why);
            }

            s.send((byte)104, Proto.w().z(why == null).l(time).s(why == null ? "" : why).done());
            if (resend) {
                s.send((byte)103, this.profileFrame(s.id));
            }
        }
    }

    void backupCommand(String arg) {
        String[] a = arg.trim().split("\\s+");
        boolean clear = a.length == 2 && a[0].equalsIgnoreCase("clear");
        String who = clear ? a[1] : a[0];
        if (who.isEmpty()) {
            synchronized (this) {
                log(this.profiles.size() + " backup" + (this.profiles.size() == 1 ? "" : "s") + " kept" + (this.backups ? "" : " (backups are off: --no-backups)"));
            }

            log("Usage: backup <player> | backup clear <player>");
        } else {
            synchronized (this) {
                UUID id = this.nameToId.get(who.toLowerCase());
                Profile p = id == null ? null : this.profiles.get(id);
                if (p == null) {
                    log("No backup for " + who);
                } else {
                    if (clear) {
                        this.profiles.remove(id);
                        this.dirty = true;
                        log("Removed " + this.idToName.get(id) + "'s backup");
                    } else {
                        log(
                            this.idToName.get(id)
                                + ": "
                                + p.coins()
                                + " coins ("
                                + p.earned()
                                + " earned), "
                                + p.data().length
                                + " bytes, saved "
                                + Instant.ofEpochMilli(p.savedAt())
                        );
                    }
                }
            }
        }
    }

    private Proto.Writer blogSummary(Proto.Writer w, BlogPost p) {
        return w.l(p.id()).u(p.author()).s(this.idToName.getOrDefault(p.author(), "?")).s(p.title()).l(p.time()).s(p.preview());
    }

    boolean authorShown(UUID viewer, UUID author, UUID filter) {
        return filter.equals(Proto.NO_ONE) || filter.equals(author);
    }

    void blogList(Session s, long before, int max) {
        this.blogList(s, before, max, Proto.NO_ONE);
    }

    void blogList(Session s, long before, int max, UUID filter) {
        max = Math.max(1, Math.min(50, max));
        Proto.Writer w;
        synchronized (this) {
            List<BlogPost> page = new ArrayList<>();
            boolean more = false;

            for (int i = this.blog.size() - 1; i >= 0; i--) {
                BlogPost p = this.blog.get(i);
                if ((before == 0L || p.id() < before) && !this.blockedEither(s.id, p.author()) && this.authorShown(s.id, p.author(), filter)) {
                    if (page.size() == max) {
                        more = true;
                        break;
                    }

                    page.add(p);
                }
            }

            w = Proto.w().l(before).z(more).i(page.size());

            for (BlogPost p : page) {
                this.blogSummary(w, p);
            }
        }

        s.send((byte)99, w.done());
    }

    private BlogPost findPost(long id) {
        for (int i = this.blog.size() - 1; i >= 0; i--) {
            if (this.blog.get(i).id() == id) {
                return this.blog.get(i);
            }
        }

        return null;
    }

    void blogGet(Session s, long id) {
        BlogPost p;
        String name;
        synchronized (this) {
            p = this.findPost(id);
            if (p == null || this.blockedEither(s.id, p.author())) {
                this.error(s, "That post has been deleted.");
                return;
            }

            name = this.idToName.getOrDefault(p.author(), "?");
        }

        s.send((byte)100, Proto.w().l(p.id()).u(p.author()).s(name).s(p.title()).l(p.time()).s(p.body()).b(this.blogImageBytes(p.id())).done());
        s.readingPost = id;
        s.send((byte)105, this.commentsFrame(s, id));
    }

    private synchronized byte[] commentsFrame(Session s, long post) {
        List<BlogComment> all = this.comments.getOrDefault(post, List.of());
        List<BlogComment> shown = new ArrayList<>();

        for (BlogComment c : all) {
            if (!this.blockedEither(s.id, c.author())) {
                shown.add(c);
            }
        }

        Proto.Writer w = Proto.w().l(post).i(shown.size());

        for (BlogComment c : shown) {
            w.l(c.id()).u(c.author()).s(this.idToName.getOrDefault(c.author(), "?")).l(c.time()).s(c.text());
        }

        Set<Long> ids = new HashSet<>();

        for (BlogComment c : shown) {
            ids.add(c.id());
        }

        List<BlogComment> replies = new ArrayList<>();

        for (BlogComment c : shown) {
            if (c.parent() != 0L && ids.contains(c.parent())) {
                replies.add(c);
            }
        }

        w.i(replies.size());

        for (BlogComment c : replies) {
            w.l(c.id()).l(c.parent());
        }

        return w.done();
    }

    static String replyText(String text, String name, int max) {
        String at = "@" + name;
        return text.regionMatches(true, 0, at, 0, at.length()) ? text : clean(at + " " + text, max, false);
    }

    private void commentsChanged(long post) {
        for (Session o : this.online.values()) {
            if (o.readingPost == post) {
                o.send((byte)105, this.commentsFrame(o, post));
            }
        }
    }

    void blogComment(Session s, long post, String text, long parent) {
        text = this.filtered(clean(text, 500, false));
        if (!text.isEmpty()) {
            if (!s.blogComments.take(1.0)) {
                this.error(s, "You're commenting too fast. Try again in a few seconds.");
            } else {
                BlogComment target = null;
                BlogPost p;
                synchronized (this) {
                    p = this.findPost(post);
                    if (p == null || this.blockedEither(s.id, p.author())) {
                        this.error(s, "That post has been deleted.");
                        return;
                    }

                    List<BlogComment> list = this.comments.computeIfAbsent(post, k -> new ArrayList<>());
                    long top = 0L;
                    if (parent != 0L) {
                        for (BlogComment c : list) {
                            if (c.id() == parent && !this.blockedEither(s.id, c.author())) {
                                target = c;
                            }
                        }

                        if (target != null) {
                            top = target.id();

                            for (BlogComment c : list) {
                                if (target.parent() != 0L && c.id() == target.parent()) {
                                    top = c.id();
                                }
                            }

                            if (top != target.id()) {
                                text = replyText(text, this.idToName.getOrDefault(target.author(), "?"), 500);
                            }
                        }
                    }

                    long id = Math.max(System.currentTimeMillis(), list.isEmpty() ? 0L : list.get(list.size() - 1).id() + 1L);
                    list.add(new BlogComment(id, s.id, System.currentTimeMillis(), text, top));

                    while (list.size() > 200) {
                        list.remove(0);
                    }

                    this.dirty = true;
                }

                s.readingPost = post;
                this.commentsChanged(post);
                UUID replied = target != null && !target.author().equals(s.id) ? target.author() : null;
                if (replied != null) {
                    Session to = this.online.get(replied);
                    if (to != null && !this.blockedEither(s.id, replied)) {
                        to.send((byte)106, Proto.w().l(post).s(p.title()).u(s.id).s(s.name).s(text).z(true).done());
                    }
                }

                if (!p.author().equals(s.id) && !p.author().equals(replied)) {
                    Session author = this.online.get(p.author());
                    if (author != null && author.readingPost != post) {
                        author.send((byte)106, Proto.w().l(post).s(p.title()).u(s.id).s(s.name).s(text).done());
                    }
                }
            }
        }
    }

    void blogCommentDelete(Session s, long post, long comment) {
        synchronized (this) {
            BlogPost p = this.findPost(post);
            List<BlogComment> list = this.comments.get(post);
            if (p == null || list == null) {
                return;
            }

            boolean postOwner = p.author().equals(s.id) || this.isStaff(s.id);
            if (!list.removeIf(c -> c.id() == comment && (postOwner || c.author().equals(s.id)))) {
                return;
            }

            list.replaceAll(c -> c.parent() == comment ? c.withParent(0L) : c);
            this.dirty = true;
        }

        this.commentsChanged(post);
    }

    static String clean(String text, int max, boolean newlines) {
        StringBuilder b = new StringBuilder();

        for (int i = 0; i < text.length() && b.length() < max; i++) {
            char c = text.charAt(i);
            if (c != 167 && c != 127 && (c >= ' ' || newlines && c == '\n')) {
                b.append(c);
            }
        }

        return b.toString().strip().replaceAll("\n{3,}", "\n\n");
    }

    private Path blogImage(long id) {
        return this.dataFile.toAbsolutePath().resolveSibling("phonelink-blog-images").resolve(id + ".jpg");
    }

    private void dropBlogImage(long id) {
        try {
            Files.deleteIfExists(this.blogImage(id));
        } catch (IOException ignored) {
        }
    }

    static boolean looksLikeImage(byte[] b) {
        if (b.length < 8) {
            return false;
        }

        boolean jpeg = (b[0] & 255) == 255 && (b[1] & 255) == 216;
        boolean png = (b[0] & 255) == 137 && b[1] == 80 && b[2] == 78 && b[3] == 71;
        return jpeg || png;
    }

    private byte[] blogImageBytes(long id) {
        try {
            Path p = this.blogImage(id);
            return Files.exists(p) ? Files.readAllBytes(p) : new byte[0];
        } catch (IOException e) {
            return new byte[0];
        }
    }

    void blogPost(Session s, String title, String body, byte[] image) {
        title = this.filtered(clean(title, 80, false));
        body = this.filtered(clean(body, 4000, true));
        if (!title.isEmpty() && !body.isEmpty()) {
            if (image.length <= 0 || image.length <= 524288 && looksLikeImage(image)) {
                if (!s.blogPosts.take(1.0)) {
                    this.error(s, "You're posting too fast. Try again in a minute.");
                } else if (image.length > 0 && this.photoBlocked(s, image, "blog post") != null) {
                    this.error(s, "That picture was blocked by the relay's safety check.");
                } else {
                    List<Session> to = new ArrayList<>();
                    BlogPost p;
                    synchronized (this) {
                        long id = Math.max(System.currentTimeMillis(), this.blog.isEmpty() ? 0L : this.blog.get(this.blog.size() - 1).id() + 1L);
                        p = new BlogPost(id, s.id, title, body, System.currentTimeMillis());
                        this.blog.add(p);
                        int mine = 0;

                        for (BlogPost b : this.blog) {
                            if (b.author().equals(s.id)) {
                                mine++;
                            }
                        }

                        Iterator<BlogPost> it = this.blog.iterator();

                        while (it.hasNext() && mine > 100) {
                            BlogPost old = it.next();
                            if (old.author().equals(s.id)) {
                                it.remove();
                                this.dropBlogImage(old.id());
                                mine--;
                            }
                        }

                        while (this.blog.size() > 1000) {
                            this.dropBlogImage(this.blog.remove(0).id());
                        }

                        this.dirty = true;

                        for (Session o : this.online.values()) {
                            if (!this.blockedEither(o.id, s.id)) {
                                to.add(o);
                            }
                        }
                    }

                    if (image.length > 0) {
                        try {
                            Files.createDirectories(this.blogImage(p.id()).getParent());
                            Files.write(this.blogImage(p.id()), image);
                        } catch (IOException e) {
                            log("Couldn't save a blog picture: " + e.getMessage());
                        }
                    }

                    byte[] news = this.blogSummary(Proto.w(), p).done();

                    for (Session o : to) {
                        o.send((byte)101, news);
                    }

                    log(s.name + " posted to the blog: \"" + p.title() + "\" (id " + p.id() + ")");
                }
            } else {
                this.error(s, "That picture can't be posted.");
            }
        } else {
            this.error(s, "A post needs a title and some text.");
        }
    }

    void blogDelete(Session s, long id) {
        synchronized (this) {
            BlogPost p = this.findPost(id);
            if (p == null || !p.author().equals(s.id)) {
                return;
            }

            this.blog.remove(p);
            this.comments.remove(id);
            this.dirty = true;
        }

        this.dropBlogImage(id);
        byte[] gone = Proto.w().l(id).done();

        for (Session o : this.online.values()) {
            o.send((byte)102, gone);
        }
    }

    int deleteBlogsBy(UUID author) {
        List<Long> ids = new ArrayList<>();
        synchronized (this) {
            for (BlogPost p : List.copyOf(this.blog)) {
                if (p.author().equals(author)) {
                    this.blog.remove(p);
                    this.comments.remove(p.id());
                    this.dropBlogImage(p.id());
                    ids.add(p.id());
                }
            }

            if (!ids.isEmpty()) {
                this.dirty = true;
            }
        }

        for (long id : ids) {
            byte[] gone = Proto.w().l(id).done();

            for (Session o : this.online.values()) {
                o.send((byte)102, gone);
            }
        }

        return ids.size();
    }

    void blogCommand(String arg) {
        if (arg.toLowerCase(Locale.ROOT).startsWith("delete ")) {
            long id;
            try {
                id = Long.parseLong(arg.substring(7).strip());
            } catch (NumberFormatException e) {
                log("Usage: blog delete <id>");
                return;
            }

            BlogPost p;
            synchronized (this) {
                p = this.findPost(id);
                if (p != null) {
                    this.blog.remove(p);
                    this.comments.remove(id);
                    this.dirty = true;
                }

                this.dropBlogImage(id);
            }

            if (p == null) {
                log("No post with id " + id);
            } else {
                byte[] gone = Proto.w().l(id).done();

                for (Session o : this.online.values()) {
                    o.send((byte)102, gone);
                }

                log("Deleted \"" + p.title() + "\"");
            }
        } else {
            synchronized (this) {
                log(this.blog.size() + " blog post" + (this.blog.size() == 1 ? "" : "s") + (this.blog.isEmpty() ? "" : ", newest first:"));

                for (int i = this.blog.size() - 1; i >= Math.max(0, this.blog.size() - 20); i--) {
                    BlogPost p = this.blog.get(i);
                    log("  " + p.id() + "  " + this.idToName.getOrDefault(p.author(), "?") + ": " + p.title());
                }
            }
        }
    }

    void getAvatar(Session s, UUID who) {
        byte[] png;
        synchronized (this) {
            if (this.blockedEither(s.id, who)) {
                return;
            }

            png = this.avatars.get(who);
        }

        s.send((byte)93, Proto.w().u(who).b(png).done());
    }

    private int contactState(UUID me, UUID other) {
        boolean out = this.hasAdded(me, other);
        boolean in = this.hasAdded(other, me);
        return out && in ? 3 : (out ? 1 : (in ? 2 : 0));
    }

    byte[] contactFrame(UUID me, UUID other) {
        int state = this.contactState(me, other);
        Session o = state == 3 ? this.shown(this.online.get(other)) : null;
        return Proto.w()
            .u(other)
            .s(this.idToName.getOrDefault(other, "?"))
            .i(state)
            .z(o != null)
            .s(o != null ? o.status : "")
            .i(o != null ? o.presence : 0)
            .done();
    }

    private void contactChanged(UUID a, UUID b) {
        this.sendTo(a, (byte)82, this.contactFrame(a, b));
        this.sendTo(b, (byte)82, this.contactFrame(b, a));
        if (!this.blockedEither(a, b)) {
            byte[] pa = this.avatars.get(a);
            byte[] pb = this.avatars.get(b);
            if (pb != null) {
                this.sendTo(a, (byte)93, Proto.w().u(b).b(pb).done());
            }

            if (pa != null) {
                this.sendTo(b, (byte)93, Proto.w().u(a).b(pa).done());
            }
        }
    }

    void contactAdd(Session s, UUID other) {
        synchronized (this) {
            if (other.equals(s.id) || !this.idToName.containsKey(other)) {
                this.error(s, "That player isn't on The Phone Mod.");
            } else if (this.blockedEither(s.id, other)) {
                this.error(s, this.hasBlocked(s.id, other) ? "You've blocked that player. Unblock them in Contacts first." : "You can't add that player.");
            } else {
                Set<UUID> mine = this.added.computeIfAbsent(s.id, k -> new HashSet<>());
                if (!mine.contains(other) && mine.size() >= 1000) {
                    this.error(s, "You've reached the contact limit (1000).");
                } else if (!mine.add(other)) {
                    this.sendTo(s.id, (byte)82, this.contactFrame(s.id, other));
                } else {
                    this.dirty = true;
                    this.contactChanged(s.id, other);
                }
            }
        }
    }

    void contactRemove(Session s, UUID other) {
        synchronized (this) {
            Set<UUID> a = this.added.get(s.id);
            if (a != null && a.remove(other)) {
                this.dirty = true;
                this.contactChanged(s.id, other);
            }
        }
    }

    byte[] groupFrame(Group g) {
        Proto.Writer w = Proto.w().u(g.id).s(g.name).u(g.owner).i(g.members.size());

        for (UUID m : g.members) {
            w.u(m).s(this.idToName.getOrDefault(m, "?"));
        }

        return w.done();
    }

    private static String cleanGroupName(String name) {
        String n = name.replaceAll("\\p{Cntrl}|§", "").trim();
        return n.length() > 32 ? n.substring(0, 32) : n;
    }

    private int groupCount(UUID who) {
        int n = 0;

        for (Group g : this.groups.values()) {
            if (g.members.contains(who)) {
                n++;
            }
        }

        return n;
    }

    void groupCreate(Session s, String rawName, List<UUID> requested) {
        String name = cleanGroupName(rawName);
        if (name.isEmpty()) {
            this.error(s, "Give the group a name.");
        } else {
            synchronized (this) {
                if (this.groupCount(s.id) >= 100) {
                    this.error(s, "You're in too many groups. Leave one first.");
                    return;
                }
            }

            Group g;
            byte[] frame;
            synchronized (this) {
                g = new Group(UUID.randomUUID(), name, s.id);
                g.members.add(s.id);
                List<String> refused = new ArrayList<>();
                List<String> blockedOut = new ArrayList<>();
                List<String> tooFast = new ArrayList<>();

                for (UUID m : requested) {
                    if (g.members.size() >= 16) {
                        break;
                    }

                    if (this.idToName.containsKey(m) && !g.members.contains(m)) {
                        if (this.groupCount(m) >= 100 || !this.allows(m, s.id)) {
                            refused.add(this.idToName.get(m));
                        } else if (this.blockedWithAny(m, g.members)) {
                            blockedOut.add(this.idToName.get(m));
                        } else if (!s.groupAdds.take(1.0)) {
                            tooFast.add(this.idToName.get(m));
                        } else {
                            g.members.add(m);
                        }
                    }
                }

                this.addRefusals(s, refused, blockedOut, tooFast);
                if (g.members.size() < 2) {
                    this.error(s, "Add at least one friend who uses The Phone Mod.");
                    return;
                }

                this.groups.put(g.id, g);
                this.dirty = true;
                frame = this.groupFrame(g);
            }

            log(s.name + " created group '" + name + "' with " + g.members.size() + " members");

            for (UUID m : g.members) {
                this.sendTo(m, (byte)77, frame);
            }
        }
    }

    void groupAdd(Session s, UUID gid, List<UUID> add) {
        Group g;
        byte[] frame;
        synchronized (this) {
            g = this.groups.get(gid);
            if (g == null || !g.members.contains(s.id)) {
                return;
            }

            List<String> refused = new ArrayList<>();
            List<String> blockedOut = new ArrayList<>();
            List<String> tooFast = new ArrayList<>();

            for (UUID m : add) {
                if (g.members.size() >= 16) {
                    break;
                }

                if (this.idToName.containsKey(m) && !g.members.contains(m)) {
                    if (this.groupCount(m) >= 100 || !this.allows(m, s.id)) {
                        refused.add(this.idToName.get(m));
                    } else if (this.blockedWithAny(m, g.members)) {
                        blockedOut.add(this.idToName.get(m));
                    } else if (!s.groupAdds.take(1.0)) {
                        tooFast.add(this.idToName.get(m));
                    } else {
                        g.members.add(m);
                    }
                }
            }

            this.addRefusals(s, refused, blockedOut, tooFast);
            this.dirty = true;
            frame = this.groupFrame(g);
        }

        for (UUID m : g.members) {
            this.sendTo(m, (byte)77, frame);
        }
    }

    private void addRefusals(Session s, List<String> refused, List<String> blockedOut, List<String> tooFast) {
        if (!refused.isEmpty()) {
            this.error(s, String.join(", ", refused) + " can't be added (contacts only, or in too many groups).");
        }

        if (!blockedOut.isEmpty()) {
            this.error(s, String.join(", ", blockedOut) + " can't be added: there's a block between them and someone in the group.");
        }

        if (!tooFast.isEmpty()) {
            this.error(
                s,
                "You're adding people to groups too fast. "
                    + String.join(", ", tooFast)
                    + (tooFast.size() == 1 ? " wasn't" : " weren't")
                    + " added; try again in a minute."
            );
        }
    }

    void groupLeave(UUID who, UUID gid) {
        byte[] frame = null;
        List<UUID> remaining;
        synchronized (this) {
            Group g = this.groups.get(gid);
            if (g == null || !g.members.remove(who)) {
                return;
            }

            this.forgetGroup(who, gid);
            if (g.members.isEmpty()) {
                this.groups.remove(gid);
            } else {
                if (who.equals(g.owner)) {
                    g.owner = g.members.iterator().next();
                }

                frame = this.groupFrame(g);
            }

            remaining = new ArrayList<>(g.members);
            this.dirty = true;
        }

        this.sendTo(who, (byte)78, Proto.w().u(gid).done());
        if (frame != null) {
            for (UUID m : remaining) {
                this.sendTo(m, (byte)77, frame);
            }
        }
    }

    void groupRename(Session s, UUID gid, String rawName) {
        String name = cleanGroupName(rawName);
        if (!name.isEmpty()) {
            Group g;
            byte[] frame;
            synchronized (this) {
                g = this.groups.get(gid);
                if (g == null || !g.members.contains(s.id)) {
                    return;
                }

                g.name = name;
                this.dirty = true;
                frame = this.groupFrame(g);
            }

            for (UUID m : g.members) {
                this.sendTo(m, (byte)77, frame);
            }
        }
    }

    void groupText(Session s, UUID gid, long msgId, String body, byte[] image) {
        if (body.length() > 500) {
            body = body.substring(0, 500);
        }

        if (image.length > 524288) {
            this.error(s, "Photo too large");
        } else if (image.length > 0 && !s.imageBytes.take(image.length)) {
            s.send((byte)83, Proto.w().l(msgId).s("You're sending photos too fast. Wait a moment.").done());
        } else {
            String unsafe = this.photoBlocked(s, image, "group message");
            if (unsafe != null) {
                s.send((byte)83, Proto.w().l(msgId).s(unsafe).done());
            } else {
                List<UUID> members;
                synchronized (this) {
                    Group g = this.groups.get(gid);
                    if (g == null || !g.members.contains(s.id)) {
                        this.error(s, "You're not in that group any more.");
                        return;
                    }

                    members = new ArrayList<>(g.members);
                }

                body = this.filteredBetween(body, members);
                long time = System.currentTimeMillis();
                byte[] msg = Proto.w().u(gid).u(s.id).s(s.name).l(msgId).l(time).s(body).b(image).done();
                List<UUID> to = new ArrayList<>();
                synchronized (this) {
                    Hist h = new Hist(time, (byte)79, msg);
                    this.remember(s.id, h);

                    for (UUID m : members) {
                        if (!m.equals(s.id) && !this.blockedEither(m, s.id)) {
                            this.remember(m, h);
                            to.add(m);
                        }
                    }
                }

                boolean allNow = true;

                for (UUID m : to) {
                    allNow &= this.deliver(m, (byte)79, msg, s.id);
                }

                synchronized (this) {
                    for (UUID m : to) {
                        allNow &= this.mutual(s.id, m) && this.shown(this.online.get(m)) != null;
                    }
                }

                s.send((byte)69, Proto.w().l(msgId).z(allNow).done());
            }
        }
    }

    static final class Call {
        final long id;
        final UUID group;
        final boolean video;
        final LinkedHashSet<UUID> participants = new LinkedHashSet<>();
        final Set<UUID> invited = new LinkedHashSet<>();
        boolean everJoined;

        Call(long id, UUID group, boolean video) {
            this.id = id;
            this.group = group;
            this.video = video;
        }
    }
}
