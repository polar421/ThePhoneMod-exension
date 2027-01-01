package dev.thephonemod.net;

import dev.thephonemod.Config;
import dev.thephonemod.PhoneData;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.chat.ChatVideos;
import dev.thephonemod.media.Images;
import dev.thephonemod.proto.Proto;
import dev.thephonemod.ui.Notifications;
import dev.thephonemod.video.Clip;
import dev.thephonemod.video.Mp4;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Minecraft;

public final class Snap {
    public static final int TEXT = 0;
    public static final int PHOTO = 1;
    public static final int VIDEO = 2;
    public static final int MOST_AT_ONCE = 20;
    private static final byte FRIEND = -110;
    private static final byte SEND = -111;
    private static final byte VIEW = -112;
    private static final ExecutorService work = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "The Phone Mod snaps");
        t.setDaemon(true);
        return t;
    });
    private static final Map<Long, Item> items = new LinkedHashMap<>();
    public static final Images.LiveTexture photo = new Images.LiveTexture("snap/photo", true);
    public static ChatVideos.Player video;
    public static Item opened;
    public static boolean failed;
    private static long lastSent;
    private static boolean offered;

    private Snap() {
    }

    public static boolean add(UUID who) {
        return send(FRIEND, Proto.w().i(1).u(who));
    }

    public static boolean add(String name) {
        return send(FRIEND, Proto.w().i(2).s(name));
    }

    public static boolean remove(UUID who) {
        return send(FRIEND, Proto.w().i(0).u(who));
    }

    public static boolean ready() {
        if (!ThePhoneMod.relay.online() || !offered) {
            ThePhoneMod.ui().toast(ThePhoneMod.relay.online() ? "This relay doesn't have Snap yet" : ThePhoneMod.noService());
            return false;
        }

        return true;
    }

    private static boolean send(byte type, Proto.Writer w) {
        if (!ready()) {
            return false;
        }

        ThePhoneMod.relay.send(type, w.done());
        return true;
    }

    public static boolean text(UUID who, String text) {
        return send(List.of(who), TEXT, text, new byte[0]);
    }

    private static boolean send(List<UUID> to, int kind, String text, byte[] media) {
        lastSent = Math.max(lastSent + 1L, System.currentTimeMillis());
        Proto.Writer w = Proto.w().i(to.size());
        to.forEach(w::u);
        return send(SEND, w.l(lastSent).i(kind).s(text).b(media));
    }

    public static void sendPhoto(List<UUID> to, int[] px, int w, int h, Clip.Filter filter) {
        make(to, PHOTO, () -> {
            BufferedImage img = Images.fromArgb(Clip.apply(px, filter, null), w, h);
            float quality = 0.9F;
            byte[] jpeg = Images.jpeg(img, quality);

            while (jpeg.length > Proto.MAX_IMAGE && quality > 0.3F) {
                quality -= 0.15F;
                jpeg = Images.jpeg(img, quality);
            }

            return jpeg;
        });
    }

    public static void sendVideo(List<UUID> to, Clip clip, Clip.Filter filter) {
        Clip.Edit edit = new Clip.Edit(0, clip.frames.size(), 1.0F, filter, false, "");
        make(to, VIDEO, () -> Mp4.forChat(clip.rendered(edit), clip.soundFor(edit), Proto.MAX_IMAGE).bytes());
    }

    private static void make(List<UUID> to, int kind, Maker maker) {
        ThePhoneMod.ui().toast("Sending...");
        work.execute(() -> {
            try {
                byte[] media = maker.make();
                Minecraft.getInstance().execute(() -> {
                    if (send(to, kind, "", media)) {
                        ThePhoneMod.ui().toast("Snap sent");
                    }
                });
            } catch (Throwable e) {
                ThePhoneMod.LOG.warn("The Phone Mod: couldn't make a snap", e);
                Minecraft.getInstance().execute(() -> ThePhoneMod.ui().toast("Couldn't send that snap"));
            }
        });
    }

    private static void forgetOld() {
        long now = System.currentTimeMillis();
        items.values().removeIf(i -> i.until != 0L && now >= i.until);
    }

    public static List<Item> with(UUID who) {
        forgetOld();
        List<Item> out = new ArrayList<>();

        for (Item i : items.values()) {
            if (i.who.equals(who)) {
                out.add(i);
            }
        }

        return out;
    }

    public static boolean has(Item i) {
        forgetOld();
        return items.containsKey(i.id);
    }

    public static int unread() {
        forgetOld();
        return (int)items.values().stream().filter(Item::unread).count();
    }

    public static void read(UUID who) {
        if (!ThePhoneMod.relay.online() || !offered) {
            return;
        }

        long now = System.currentTimeMillis();
        List<Item> seen = with(who).stream().filter(i -> i.unread() && i.kind == TEXT && now - i.asked > 5000L).limit(100L).toList();
        if (!seen.isEmpty()) {
            Proto.Writer w = Proto.w().i(seen.size());

            for (Item i : seen) {
                i.asked = now;
                w.l(i.id);
            }

            send(VIEW, w);
        }
    }

    public static boolean open(Item i) {
        close();
        if (!send(VIEW, Proto.w().i(1).l(i.id))) {
            return false;
        }

        opened = i;
        return true;
    }

    public static void close() {
        if (video != null) {
            ChatVideos.stop();
        }

        photo.clear();
        video = null;
        opened = null;
        failed = false;
    }

    public static void onMedia(Proto.Reader r) throws IOException {
        long id = r.l();
        byte[] media = r.b();
        Item i = opened;
        if (i == null || i.id != id) {
            return;
        }

        if (i.kind == VIDEO) {
            video = ChatVideos.play(media);
            return;
        }

        work.execute(() -> {
            BufferedImage img = null;

            try {
                img = Images.decode(media, 2048, 2048);
            } catch (Exception e) {
                ThePhoneMod.LOG.info("The Phone Mod: couldn't open a snap: {}", e.toString());
            }

            BufferedImage got = img;
            Minecraft.getInstance().execute(() -> {
                if (opened == i) {
                    failed = got == null;
                    if (got != null) {
                        photo.set(got);
                    }
                }
            });
        });
    }

    public static void onSnaps(Proto.Reader r) throws IOException {
        int kind = r.i();
        if (kind == 1) {
            items.clear();
        } else if (kind == 2) {
            boolean fresh = r.z();

            for (int n = r.i(); n > 0; n--) {
                Item i = new Item();
                long now = System.currentTimeMillis();
                i.id = r.l();
                i.who = r.u();
                i.out = r.z();
                r.l();
                i.time = now - r.l();
                long left = r.l();
                i.until = left < 0L ? 0L : now + left;
                i.kind = r.i();
                i.text = r.s();
                items.put(i.id, i);
                if (fresh) {
                    arrived(i);
                }
            }
        } else if (kind == 3) {
            for (int n = r.i(); n > 0; n--) {
                items.remove(r.l());
            }
        } else if (kind == 4) {
            r.l();
            ThePhoneMod.ui().toast(r.s());
        }
    }

    private static void arrived(Item i) {
        if (!Config.isMuted(i.who) && !ThePhoneMod.ui().isViewingSnaps(i.who)) {
            String what = i.kind == TEXT ? "Sent you a message" : (i.kind == PHOTO ? "Sent you a snap" : "Sent you a video snap");
            ThePhoneMod.ui().notifications.post(Notifications.Kind.SNAP, ThePhoneMod.data.nameOf(i.who), what, "snap:" + i.who);
        }
    }

    public static int state(UUID who) {
        PhoneData.Contact c = ThePhoneMod.data.snapFriends.get(who);
        return c == null ? Proto.CONTACT_NONE : c.state;
    }

    public static void onFrame(Proto.Reader r) throws IOException {
        Map<UUID, PhoneData.Contact> friends = ThePhoneMod.data.snapFriends;
        Map<UUID, PhoneData.Contact> before = new HashMap<>(friends);
        boolean all = r.i() == 1;
        if (all) {
            offered = true;
            friends.clear();
        }

        for (int n = r.i(); n > 0; n--) {
            PhoneData.Contact c = new PhoneData.Contact();
            c.id = r.u();
            c.name = r.s();
            c.state = r.i();
            PhoneData.Contact old = before.get(c.id);
            if (c.state == Proto.CONTACT_NONE) {
                friends.remove(c.id);
            } else {
                ThePhoneMod.data.remember(c.id, c.name);
                friends.put(c.id, c);
                changed(c, old == null ? Proto.CONTACT_NONE : old.state, all);
            }
        }

        ThePhoneMod.data.markDirty();
    }

    private static void changed(PhoneData.Contact c, int before, boolean quiet) {
        if (c.state == before) {
            return;
        }

        Notifications alerts = ThePhoneMod.ui().notifications;
        if (c.state == Proto.CONTACT_INCOMING) {
            alerts.post(Notifications.Kind.SNAP, c.shown() + " wants to be friends", "Accept or decline in Snap", "snap:" + c.id);
        } else if (c.state == Proto.CONTACT_MUTUAL && before == Proto.CONTACT_OUTGOING) {
            alerts.post(Notifications.Kind.SNAP, c.shown() + " accepted", "You're now friends on Snap", "snap:" + c.id);
        } else if (!quiet) {
            ThePhoneMod.ui().toast(c.state == Proto.CONTACT_MUTUAL ? "Friend added" : "Request sent");
        }
    }

    public static void onRelayLost() {
        offered = false;
        failed = opened != null && !photo.hasImage() && video == null;
    }

    private interface Maker {
        byte[] make() throws Exception;
    }

    public static final class Item {
        public long id;
        public UUID who;
        public boolean out;
        public long time;
        public long until;
        public int kind;
        public String text;
        private long asked;

        public boolean unread() {
            return !this.out && this.until == 0L;
        }
    }
}
