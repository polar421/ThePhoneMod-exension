package dev.thephonemod.ui;

import dev.thephonemod.Config;
import dev.thephonemod.PhoneData;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.call.CallManager;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.live.Mitch;
import dev.thephonemod.media.Capture;
import dev.thephonemod.media.Images;
import dev.thephonemod.net.Snap;
import dev.thephonemod.proto.Proto;
import dev.thephonemod.video.Clip;
import dev.thephonemod.video.Recorder;
import dev.thephonemod.video.SoundPlayer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

abstract class SnapScreens extends LockScreens {
    static final int SNAP_YELLOW = 0xFFFFD60A;
    static final int SNAP_INK = 0xFF3A2A00;
    private static final int[] FILTER_COLORS = new int[]{-1, 0xFFFF9F43, 0xFF4AA8FF, 0xFF8E8E93, 0xFFFF4FA3, 0xFF30D158};
    final PhoneUiBase.Field snapNameField = new PhoneUiBase.Field(16);
    private static final int SNAP_SECONDS = Clip.SMALL.maxSeconds();
    private final PhoneUiBase.Field snapField = new PhoneUiBase.Field(500);
    private final Images.LiveTexture shotTexture = new Images.LiveTexture("snap/shot", true);
    private final Set<UUID> snapPicked = new LinkedHashSet<>();
    private UUID snapPeer;
    private UUID snapTo;
    private Clip.Filter snapFilter = Clip.Filter.NONE;
    private Clip.Filter shotFilter;
    private boolean snapVideo;
    private boolean snapRecording;
    private int[] shot;
    private Clip shotClip;
    private int shotFrame;
    private long shotStart;

    void drawSnap(Gfx g) {
        int top = this.header(g, "Snap", true);
        this.iconButton(g, Icons.PLUS, this.sx + this.sw - 9, this.sy + 22, 10, SNAP_YELLOW, () -> this.go(PhoneUiBase.App.SNAP_ADD));
        if (!ThePhoneMod.data.snapFriends.isEmpty()) {
            this.drawSnapFriends(g, top);
            this.roundButton(g, this.sx + this.sw / 2, this.sy + this.sh - 22, 10, Icons.CAMERA, SNAP_YELLOW, SNAP_INK, () -> this.openSnapCamera(null));
            return;
        }

        int cx = this.sx + this.sw / 2;
        circle(g, cx, top + 32, 14, SNAP_YELLOW);
        Icons.centered(g, Icons.SNAP, cx, top + 32, 18.0F, SNAP_INK);
        this.centered(g, "No friends yet", cx, top + 54, -1);
        int y = this.snapNote(g, "Snap has its own friends. They have to accept before you can send each other anything.", top + 67);
        this.button(g, cx - 35, y + 5, 70, 14, "Add friends", SNAP_YELLOW, SNAP_INK, () -> this.go(PhoneUiBase.App.SNAP_ADD));
    }

    private void drawSnapFriends(Gfx g, int top) {
        List<PhoneData.Contact> requests = ThePhoneMod.data.snapFriends(Proto.CONTACT_INCOMING);
        List<PhoneData.Contact> friends = this.snapFriends();
        List<PhoneData.Contact> waiting = ThePhoneMod.data.snapFriends(Proto.CONTACT_OUTGOING);
        int headH = 12;
        int total = (requests.isEmpty() ? 0 : headH + requests.size() * 34)
            + (friends.isEmpty() ? 0 : headH + friends.size() * 24)
            + (waiting.isEmpty() ? 0 : headH + waiting.size() * 24);
        int bottom = this.sy + this.sh - 34;
        this.scroll = Math.min(this.scroll, Math.max(0, total - (bottom - top)));
        g.scissor(this.sx, top, this.sx + this.sw, bottom);
        int firstHit = this.hits.size();
        int y = top - this.scroll;
        if (!requests.isEmpty()) {
            g.textScaled("REQUESTS (" + requests.size() + ")", this.sx + 6, y + 3, 0.75F, SNAP_YELLOW);
            y += headH;

            for (PhoneData.Contact c : requests) {
                this.snapPerson(g, c, y, 34, this.sw - 32);
                this.button(g, this.sx + 26, y + 17, 34, 13, "Accept", SNAP_YELLOW, SNAP_INK, () -> Snap.add(c.id));
                this.button(g, this.sx + 63, y + 17, 34, 13, "Decline", 0xFF3A3A42, -1, () -> Snap.remove(c.id));
                y += 34;
            }
        }

        if (!friends.isEmpty()) {
            g.textScaled("FRIENDS", this.sx + 6, y + 3, 0.75F, 0xFF9A9AA4);
            y += headH;

            for (PhoneData.Contact c : friends) {
                this.snapFriend(g, c, y);
                y += 24;
            }
        }

        if (!waiting.isEmpty()) {
            g.textScaled("WAITING FOR THEM", this.sx + 6, y + 3, 0.75F, 0xFF9A9AA4);
            y += headH;

            for (PhoneData.Contact c : waiting) {
                this.snapPerson(g, c, y, 24, this.sw - 46);
                this.iconButton(g, Icons.CLOSE, this.sx + this.sw - 11, y + 12, 8, 0xFF9A9AA4, () -> Snap.remove(c.id));
                y += 24;
            }
        }

        g.endScissor();
        this.clipHits(firstHit, top, bottom);
    }

    private void snapPerson(Gfx g, PhoneData.Contact c, int y, int h, int w) {
        this.avatar(g, c.id, c.shown(), this.sx + 14, y + 12, 8);
        this.fitText(g, c.shown(), this.sx + 26, y + (h > 24 ? 5 : 8), w, -1);
        g.fill(this.sx + 26, y + h - 1, this.sx + this.sw, y + h, 0xFF2A2A32);
    }

    private List<PhoneData.Contact> snapFriends() {
        List<PhoneData.Contact> friends = new ArrayList<>(ThePhoneMod.data.snapFriends(Proto.CONTACT_MUTUAL));
        friends.sort(Comparator.comparingLong((PhoneData.Contact c) -> {
            List<Snap.Item> all = Snap.with(c.id);
            return all.isEmpty() ? 0L : all.get(all.size() - 1).time;
        }).reversed());
        return friends;
    }

    private void snapFriend(Gfx g, PhoneData.Contact c, int y) {
        List<Snap.Item> all = Snap.with(c.id);
        long unread = all.stream().filter(Snap.Item::unread).count();
        this.avatar(g, c.id, c.shown(), this.sx + 14, y + 12, 8);
        this.fitText(g, c.shown(), this.sx + 26, y + 4, this.sw - 46, -1);
        String line = "Tap to chat";
        int color = 0xFF9A9AA4;
        if (!all.isEmpty()) {
            Snap.Item last = all.get(all.size() - 1);

            for (Snap.Item i : all) {
                last = i.unread() ? i : last;
            }

            line = snapLine(last) + " · " + ago(last.time);
            color = last.unread() ? snapColor(last.kind) : color;
        }

        g.textScaled(this.ellipsize(line, (int)((this.sw - 44) / 0.6F)), this.sx + 26, y + 14, 0.6F, color);
        g.fill(this.sx + 26, y + 23, this.sx + this.sw, y + 24, 0xFF2A2A32);
        this.hitButton(this.sx, y, this.sx + this.sw, y + 24, 0, () -> this.openSnapChat(c.id));
        this.hitButton(this.sx, y, this.sx + this.sw, y + 24, 1, () -> this.snapMenu(c));
        if (unread > 0L) {
            circle(g, this.sx + this.sw - 11, y + 12, 5, SNAP_YELLOW);
            this.centeredScaled(g, unread > 9L ? "9+" : String.valueOf(unread), this.sx + this.sw - 11, y + 9, 0.7F, SNAP_INK);
        }
    }

    private void snapMenu(PhoneData.Contact c) {
        this.openPopup(
            c.shown(),
            List.of(
                new PhoneUiBase.PopItem("Send a snap", -1, () -> this.openSnapCamera(c.id)),
                new PhoneUiBase.PopItem("Remove friend", 0xFFFF453A, () -> Snap.remove(c.id))
            )
        );
    }

    private static String snapLine(Snap.Item i) {
        if (!i.unread()) {
            return i.until == 0L ? "Delivered" : "Opened";
        }

        return i.kind == Snap.TEXT ? "New message" : (i.kind == Snap.PHOTO ? "New snap" : "New video snap");
    }

    private static int snapColor(int kind) {
        return kind == Snap.TEXT ? 0xFF4AA8FF : (kind == Snap.PHOTO ? 0xFFFF5A5F : 0xFFBF7BFF);
    }

    private static String snapLeft(long until) {
        long mins = Math.max(1L, (until - System.currentTimeMillis() + 59999L) / 60000L);
        return (mins >= 60L ? Math.round(mins / 60.0F) + "h" : mins + "m") + " left";
    }

    @Override
    void openSnapChat(UUID who) {
        if (Snap.state(who) != Proto.CONTACT_MUTUAL) {
            this.go(PhoneUiBase.App.SNAP);
            return;
        }

        if (!who.equals(this.snapPeer)) {
            this.snapField.set("");
        }

        this.snapPeer = who;
        this.go(PhoneUiBase.App.SNAP_CHAT);
        this.scroll = 0;
    }

    public boolean isViewingSnaps(UUID who) {
        return Compat.phoneOpen() && !this.locked() && this.app == PhoneUiBase.App.SNAP_CHAT && who.equals(this.snapPeer);
    }

    void drawSnapChat(Gfx g) {
        UUID who = this.snapPeer;
        if (who == null) {
            this.goBack();
            return;
        }

        int top = this.header(g, ThePhoneMod.data.nameOf(who), true);
        if (this.isViewingSnaps(who)) {
            Snap.read(who);
        }

        List<Snap.Item> all = Snap.with(who);
        boolean friends = Snap.state(who) == Proto.CONTACT_MUTUAL;
        int inputY = this.sy + this.sh - 27;
        int bottom = inputY - 3;
        int cursor = bottom - 3 + this.scroll;
        int total = 0;
        g.scissor(this.sx, top, this.sx + this.sw, bottom);
        int firstHit = this.hits.size();

        for (int k = all.size() - 1; k >= 0; k--) {
            int h = this.drawSnapItem(g, all.get(k), cursor, top, bottom);
            cursor -= h;
            total += h;
        }

        this.scroll = Math.min(this.scroll, Math.max(0, total - (bottom - top) + 6));
        g.endScissor();
        this.clipHits(firstHit, top, bottom);
        if (all.isEmpty() && friends) {
            this.centered(g, "Say hi!", this.sx + this.sw / 2, (top + bottom) / 2 - 10, 0xFF9A9AA4);
            this.snapNote(g, "Everything here vanishes 24 hours after it's viewed.", (top + bottom) / 2 + 4);
        }

        if (!friends) {
            this.centeredScaled(g, "Not friends on Snap", this.sx + this.sw / 2, inputY + 5, 0.75F, 0xFF9A9AA4);
            return;
        }

        int cy = inputY + 8;
        this.roundButton(g, this.sx + 11, cy, 7, Icons.CAMERA, SNAP_YELLOW, SNAP_INK, () -> this.openSnapCamera(who));
        this.field(g, this.snapField, this.sx + 21, inputY, this.sw - 42, 16, "Message");
        boolean empty = this.snapField.get().isBlank();
        this.roundButton(g, this.sx + this.sw - 11, cy, 7, Icons.SEND, empty ? 0xFF3A3A42 : SNAP_YELLOW, empty ? -1 : SNAP_INK, this::sendSnapText);
    }

    private int drawSnapItem(Gfx g, Snap.Item i, int end, int top, int bottom) {
        List<List<RichText.Piece>> lines = List.of();
        int w = 62;
        int h = 16;
        if (i.kind == Snap.TEXT) {
            lines = RichText.wrap(clean(i.text), (int)(this.sw * 0.72F) - 10);
            w = 10;

            for (List<RichText.Piece> l : lines) {
                w = Math.max(w, RichText.width(l) + 10);
            }

            h = lines.size() * 10 + 5;
        }

        int y = end - h - 9;
        int x = i.out ? this.sx + this.sw - 5 - w : this.sx + 5;
        if (y >= bottom || end <= top) {
            return h + 11;
        }

        if (i.kind == Snap.TEXT) {
            roundRect(g, x, y, w, h, 6, i.out ? 0xFF7A5F00 : 0xFF2C2C33);
            int ty = y + 3;

            for (List<RichText.Piece> l : lines) {
                RichText.draw(g, l, x + 5, ty, 1.0F, -1);
                ty += 10;
            }
        } else {
            int color = snapColor(i.kind);
            roundRect(g, x, y, w, h, 6, 0xFF2C2C33);
            roundRect(g, x + 4, y + 4, 8, 8, 2, color);
            if (!i.unread()) {
                g.fill(x + 6, y + 6, x + 10, y + 10, 0xFF2C2C33);
            }

            String label = i.out ? (i.kind == Snap.PHOTO ? "Snap" : "Video snap") : (i.unread() ? "Tap to open" : "Open again");
            this.fitText(g, label, x + 16, y + 4, w - 20, i.unread() ? color : 0xFFD0D0D8);
            if (!i.out) {
                this.hit(x, y, x + w, y + h, () -> this.openSnap(i));
            }
        }

        String state = i.out ? (i.until == 0L ? "Delivered" : "Opened · " + snapLeft(i.until)) : (i.until == 0L ? ago(i.time) : snapLeft(i.until));
        int sw2 = Math.round(this.font().width(state) * 0.55F);
        g.textScaled(state, i.out ? this.sx + this.sw - 7 - sw2 : this.sx + 7, y + h + 2, 0.55F, 0xFF7A7A84);
        return h + 11;
    }

    private void sendSnapText() {
        String text = this.snapField.get().trim();
        if (!text.isEmpty() && Snap.text(this.snapPeer, text)) {
            this.snapField.set("");
            this.scroll = 0;
        }
    }

    private void openSnap(Snap.Item i) {
        if (Snap.open(i)) {
            this.go(PhoneUiBase.App.SNAP_VIEW);
        }
    }

    void drawSnapView(Gfx g) {
        Snap.Item i = Snap.opened;
        if (i == null || !Snap.has(i)) {
            this.goBack();
            return;
        }

        g.fill(this.sx, this.sy, this.sx + this.sw, this.sy + this.sh, 0xFF000000);
        int mid = this.sy + this.sh / 2;
        boolean broken = Snap.failed || Snap.video != null && Snap.video.failed;
        if (Snap.video != null && Snap.video.prepare(!Compat.phoneOpen())) {
            cover(g, Snap.video.texture, this.sx, this.sy, this.sw, this.sh);
        } else if (Snap.photo.prepare()) {
            cover(g, Snap.photo, this.sx, this.sy, this.sw, this.sh);
        } else {
            this.centeredScaled(g, broken ? "Couldn't open this snap" : "Loading...", this.sx + this.sw / 2, mid, 0.75F, -1);
        }

        g.fill(this.sx, this.sy, this.sx + this.sw, this.sy + 29, 0x66000000);
        this.avatar(g, i.who, ThePhoneMod.data.nameOf(i.who), this.sx + 11, this.sy + 21, 6);
        this.fitText(g, ThePhoneMod.data.nameOf(i.who), this.sx + 20, this.sy + 17, this.sw - 34, -1);
        Icons.centered(g, Icons.CLOSE, this.sx + this.sw - 9, this.sy + 21, 8.0F, -1);
        if (Snap.video != null) {
            g.fill(this.sx, this.sy + this.sh - 2, this.sx + Math.round(this.sw * Snap.video.progress()), this.sy + this.sh, SNAP_YELLOW);
        }

        this.hit(this.sx, this.sy + 13, this.sx + this.sw, this.sy + this.sh, this::goBack);
    }

    private void openSnapCamera(UUID to) {
        this.dropShot();
        this.snapTo = to;
        this.snapFilter = Clip.Filter.NONE;
        this.snapVideo = false;
        this.go(PhoneUiBase.App.SNAP_CAMERA);
    }

    public Clip.Filter liveFilter() {
        return this.app == PhoneUiBase.App.SNAP_CAMERA ? this.snapFilter : Clip.Filter.NONE;
    }

    private boolean reviewing() {
        return this.shot != null || this.shotClip != null;
    }

    private void dropShot() {
        if (this.shotClip != null) {
            SoundPlayer.stop();
        }

        this.shot = null;
        this.shotClip = null;
        this.shotFilter = null;
        this.shotFrame = -1;
        this.shotTexture.clear();
    }

    void drawSnapCamera(Gfx g) {
        if (this.snapRecording && (!Recorder.recording() || Recorder.seconds() >= SNAP_SECONDS)) {
            this.takeClip(Recorder.stop());
        }

        int mid = this.sx + this.sw / 2;
        int y1 = this.sy + 26;
        int y2 = this.sy + this.sh - 40;
        Images.LiveTexture view = this.reviewing() ? this.shotTexture : Capture.selfView;
        if (this.reviewing()) {
            this.updateShot();
        }

        g.fill(this.sx, y1, this.sx + this.sw, y2, 0xFF000000);
        if (view.prepare()) {
            g.scissor(this.sx, y1, this.sx + this.sw, y2);
            cover(g, view, this.sx, y1, this.sw, y2 - y1);
            g.endScissor();
        } else {
            this.centeredScaled(g, "Starting camera...", mid, (y1 + y2) / 2 - 3, 0.75F, 0xFF9A9AA4);
        }

        g.fill(this.sx, this.sy + 12, this.sx + this.sw, y1, 0x66000000);
        g.fill(this.sx, y2, this.sx + this.sw, this.sy + this.sh, 0xFF0C0C10);
        this.iconButton(g, this.reviewing() ? Icons.CLOSE : Icons.BACK, this.sx + 8, this.sy + 19, 9, -1, this::goBack);
        String title = this.snapTo == null ? "Snap" : "To " + ThePhoneMod.data.nameOf(this.snapTo);
        this.centered(g, this.ellipsize(title, this.sw - 36), mid, this.sy + 15, -1);
        this.drawSnapFilters(g, y2);
        int cy = this.sy + this.sh - 23;
        if (this.reviewing()) {
            int half = (this.sw - 14) / 2;
            this.button(g, this.sx + 5, cy - 7, half, 14, "Retake", 0xFF2A2A32, -1, this::dropShot);
            this.button(g, this.sx + 9 + half, cy - 7, half, 14, this.snapTo == null ? "Send to" : "Send", SNAP_YELLOW, SNAP_INK, this::nextSnap);
        } else {
            this.drawSnapShutter(g, mid, cy);
        }

        if (System.currentTimeMillis() < Capture.flashUntil) {
            g.fill(this.sx, y1, this.sx + this.sw, y2, 0xCCFFFFFF);
        }
    }

    private void drawSnapFilters(Gfx g, int bottom) {
        Clip.Filter[] all = Clip.Filter.values();
        int step = 15;
        int x = this.sx + this.sw / 2 - (all.length - 1) * step / 2;
        int y = bottom - 10;
        int tw = Math.round(this.font().width(this.snapFilter.label) * 0.6F) + 8;
        roundRect(g, this.sx + this.sw / 2 - tw / 2, y - 18, tw, 9, 4, 0x88000000);
        this.centeredScaled(g, this.snapFilter.label, this.sx + this.sw / 2, y - 16, 0.6F, -1);

        for (Clip.Filter f : all) {
            if (f == this.snapFilter) {
                circle(g, x, y, 7, -1);
                circle(g, x, y, 6, 0xFF000000);
            }

            circle(g, x, y, 5, FILTER_COLORS[f.ordinal()]);
            this.hit(x - 7, y - 8, x + 8, y + 8, () -> this.snapFilter = f);
            x += step;
        }
    }

    private void drawSnapShutter(Gfx g, int mid, int cy) {
        boolean rec = Recorder.recording();
        circle(g, mid, cy, 12, SNAP_YELLOW);
        circle(g, mid, cy, 10, 0xFF000000);
        if (rec) {
            g.fill(mid - 4, cy - 4, mid + 4, cy + 4, 0xFFFF3B30);
            this.centeredScaled(g, String.format("● %.1fs / %ds", Recorder.seconds(), SNAP_SECONDS), mid, this.sy + 29, 0.6F, 0xFFFF453A);
        } else {
            circle(g, mid, cy, 9, this.snapVideo ? 0xFFFF3B30 : -1);
            this.roundButton(g, this.sx + 17, cy, 9, this.snapVideo ? Icons.CAMERA : Icons.VIDEO, 0xFF3A3A42, -1, () -> this.snapVideo = !this.snapVideo);
            if (this.snapVideo) {
                this.soundChip(g);
            }
        }

        this.hit(mid - 13, cy - 13, mid + 13, cy + 13, this::snapShutter);
        this.roundButton(g, this.sx + this.sw - 17, cy, 9, Icons.FLIP, 0xFF3A3A42, -1, () -> Capture.setSelfie(!Capture.selfie()));
    }

    private void soundChip(Gfx g) {
        String t = "Sound: " + (Config.mineSound == 0 ? "off" : (Config.mineSound == 1 ? "game" : "game + mic"));
        int tw = Math.round(this.font().width(t) * 0.6F) + 8;
        roundRect(g, this.sx + this.sw / 2 - tw / 2, this.sy + 26, tw, 9, 4, -2013265920);
        this.centeredScaled(g, t, this.sx + this.sw / 2, this.sy + 28, 0.6F, Config.mineSound == 0 ? -855638017 : 0xFF7CF29A);
        this.hit(
            this.sx + this.sw / 2 - tw / 2,
            this.sy + 25,
            this.sx + this.sw / 2 + tw / 2,
            this.sy + 36,
            () -> {
                Config.mineSound = (Config.mineSound + 1) % 3;
                Config.save();
                this.toast(
                    Config.mineSound == 0
                        ? "Videos record no sound"
                        : (Config.mineSound == 1 ? "Videos keep the game's sounds" : "Videos keep the game's sounds and your microphone")
                );
            }
        );
    }

    private void updateShot() {
        if (this.shot != null) {
            if (this.shotFilter != this.snapFilter) {
                this.shotFilter = this.snapFilter;
                this.shotTexture.setArgb(Clip.apply(this.shot, this.snapFilter, null), Capture.LIVE_W, Capture.LIVE_H);
            }

            return;
        }

        Clip c = this.shotClip;
        long len = c.frames.size() * 1000L / c.fps;
        long at = (System.currentTimeMillis() - this.shotStart) % len;
        int frame = (int)Math.min(c.frames.size() - 1, at * c.fps / 1000L);
        if (c.sound != null && Compat.phoneOpen()) {
            SoundPlayer.drive(c, c.sound, at, len, true, SoundPlayer.masterVolume());
        }

        if (frame != this.shotFrame || this.shotFilter != this.snapFilter) {
            this.shotFrame = frame;
            this.shotFilter = this.snapFilter;
            this.shotTexture.setArgb(Clip.apply(c.reader().read(frame), this.snapFilter, null), c.w, c.h);
        }
    }

    public boolean snapShutter() {
        if (this.app != PhoneUiBase.App.SNAP_CAMERA) {
            return false;
        }

        if (this.snapRecording) {
            this.takeClip(Recorder.stop());
        } else if (!this.reviewing() && this.snapVideo) {
            if (ThePhoneMod.calls.state() != CallManager.State.NONE || Mitch.streaming()) {
                this.toast("You can't record during a call or a stream");
            } else {
                Recorder.start(Config.mineSound >= 1, Config.mineSound == 2, Clip.SMALL, false);
                this.snapRecording = true;
            }
        } else if (!this.reviewing()) {
            Capture.takeSnap(px -> {
                if (this.app == PhoneUiBase.App.SNAP_CAMERA) {
                    this.shot = px;
                }
            });
        }

        return true;
    }

    private void takeClip(Clip c) {
        this.snapRecording = false;
        Recorder.last = null;
        if (c == null || c.frames.size() < c.fps / 2) {
            this.toast("Too short - hold on a little longer");
            return;
        }

        if (Recorder.micError != null) {
            this.toast("No microphone: the video has the game's sounds only");
        }

        this.shotClip = c;
        this.shotStart = System.currentTimeMillis();
    }

    private void nextSnap() {
        if (this.snapTo != null) {
            this.sendSnap(List.of(this.snapTo));
        } else {
            this.snapPicked.clear();
            this.go(PhoneUiBase.App.SNAP_SEND);
        }
    }

    private boolean sendSnap(List<UUID> to) {
        if (!Snap.ready()) {
            return false;
        }

        if (this.shot != null) {
            Snap.sendPhoto(to, this.shot, Capture.LIVE_W, Capture.LIVE_H, this.snapFilter);
        } else if (this.shotClip != null) {
            Snap.sendVideo(to, this.shotClip, this.snapFilter);
        }

        this.dropShot();
        this.goBack();
        return true;
    }

    void drawSnapSend(Gfx g) {
        int top = this.header(g, "Send to", true);
        List<PhoneData.Contact> friends = this.snapFriends();
        if (friends.isEmpty()) {
            this.snapNote(g, "Add some friends first, then you can send them snaps.", top + 10);
            return;
        }

        this.snapPicked.removeIf(id -> Snap.state(id) != Proto.CONTACT_MUTUAL);
        int bottom = this.sy + this.sh - 32;
        this.scroll = Math.min(this.scroll, Math.max(0, friends.size() * 24 - (bottom - top)));
        g.scissor(this.sx, top, this.sx + this.sw, bottom);
        int firstHit = this.hits.size();
        int y = top - this.scroll;

        for (PhoneData.Contact c : friends) {
            boolean on = this.snapPicked.contains(c.id);
            this.snapPerson(g, c, y, 24, this.sw - 46);
            circle(g, this.sx + this.sw - 11, y + 12, 5, on ? SNAP_YELLOW : 0xFF3A3A42);
            if (on) {
                Icons.centered(g, Icons.CHECK, this.sx + this.sw - 11, y + 12, 7.0F, SNAP_INK);
            }

            this.hit(this.sx, y, this.sx + this.sw, y + 24, () -> this.pickSnapFriend(c.id));
            y += 24;
        }

        g.endScissor();
        this.clipHits(firstHit, top, bottom);
        int n = this.snapPicked.size();
        this.button(g, this.sx + 5, bottom + 5, this.sw - 10, 14, n == 0 ? "Pick friends" : "Send (" + n + ")", n == 0 ? 0xFF3A3A42 : SNAP_YELLOW, n == 0 ? -1 : SNAP_INK, () -> {
            if (!this.snapPicked.isEmpty() && this.sendSnap(List.copyOf(this.snapPicked))) {
                this.goBack();
            }
        });
    }

    private void pickSnapFriend(UUID id) {
        if (!this.snapPicked.remove(id)) {
            if (this.snapPicked.size() >= Snap.MOST_AT_ONCE) {
                this.toast("Up to " + Snap.MOST_AT_ONCE + " friends at once");
            } else {
                this.snapPicked.add(id);
            }
        }
    }

    @Override
    void goBack() {
        if (this.app == PhoneUiBase.App.SNAP_CAMERA && this.reviewing()) {
            this.dropShot();
        } else {
            super.goBack();
        }
    }

    @Override
    void onLeave(PhoneUiBase.App from) {
        super.onLeave(from);
        if (from == PhoneUiBase.App.SNAP_CAMERA) {
            Capture.takeSnap(null);
            SoundPlayer.stop();
            if (this.snapRecording) {
                Recorder.stop();
                Recorder.last = null;
                this.snapRecording = false;
            }
        } else if (from == PhoneUiBase.App.SNAP_VIEW) {
            Snap.close();
        }
    }

    void drawSnapAdd(Gfx g) {
        int top = this.header(g, "Add friends", true);
        this.field(g, this.snapNameField, this.sx + 5, top + 4, this.sw - 40, 14, "Username");
        this.button(g, this.sx + this.sw - 33, top + 4, 28, 14, "Add", SNAP_YELLOW, SNAP_INK, this::addSnapName);
        g.textScaled("FROM YOUR CONTACTS", this.sx + 6, top + 25, 0.75F, 0xFF9A9AA4);
        top += 34;
        List<PhoneData.Contact> contacts = ThePhoneMod.data.sortedContacts();
        if (contacts.isEmpty()) {
            this.snapNote(g, "People in your contacts show up here.", top + 8);
            return;
        }

        int rowH = 24;
        int bottom = this.sy + this.sh - 10;
        this.scroll = Math.min(this.scroll, Math.max(0, contacts.size() * rowH - (bottom - top)));
        g.scissor(this.sx, top, this.sx + this.sw, bottom);
        int firstHit = this.hits.size();
        int y = top - this.scroll;

        for (PhoneData.Contact c : contacts) {
            int bx = this.sx + this.sw - 33;
            int state = Snap.state(c.id);
            this.snapPerson(g, c, y, rowH, bx - this.sx - 30);
            if (state == Proto.CONTACT_MUTUAL || state == Proto.CONTACT_OUTGOING) {
                this.centeredScaled(g, state == Proto.CONTACT_MUTUAL ? "Friends" : "Sent", bx + 14, y + 9, 0.7F, 0xFF9A9AA4);
            } else {
                this.button(g, bx, y + 5, 28, 14, state == Proto.CONTACT_INCOMING ? "Accept" : "Add", SNAP_YELLOW, SNAP_INK, () -> Snap.add(c.id));
            }

            y += rowH;
        }

        g.endScissor();
        this.clipHits(firstHit, top, bottom);
    }

    private int snapNote(Gfx g, String text, int y) {
        for (String l : this.wrap(text, (int)((this.sw - 16) / 0.75F))) {
            this.centeredScaled(g, l, this.sx + this.sw / 2, y, 0.75F, 0xFF9A9AA4);
            y += 8;
        }

        return y;
    }

    private void addSnapName() {
        String name = this.snapNameField.get().trim();
        if (name.matches("[A-Za-z0-9_]{1,16}")) {
            if (Snap.add(name)) {
                this.snapNameField.set("");
            }
        } else {
            this.toast("Type a Minecraft username");
            this.focused = this.snapNameField;
        }
    }

    @Override
    boolean submitExtra(PhoneUiBase.Field f) {
        if (f == this.snapNameField) {
            this.addSnapName();
            return true;
        } else if (f == this.snapField) {
            this.sendSnapText();
            return true;
        } else {
            return super.submitExtra(f);
        }
    }
}
