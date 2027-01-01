package dev.thephonemod.media;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.Window;
import dev.thephonemod.Config;
import dev.thephonemod.HandPhone;
import dev.thephonemod.Perf;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.call.CallManager;
import dev.thephonemod.call.CallVideo;
import dev.thephonemod.call.VideoPace;
import dev.thephonemod.compat.CameraView;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.compat.Gpu;
import dev.thephonemod.compat.PhoneSounds;
import dev.thephonemod.games.Rewards;
import dev.thephonemod.live.Mitch;
import dev.thephonemod.proto.Proto;
import dev.thephonemod.video.Clip;
import dev.thephonemod.video.Recorder;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class Capture {
    private static final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "The Phone Mod capture");
        t.setDaemon(true);
        return t;
    });
    public static final int[] PHOTO_LONG = new int[]{3840, 2560, 1920, 0};
    public static final String[] PHOTO_NAMES = new String[]{"4K", "1440p", "1080p", "Window"};
    public static final float AUTO_FOV = 76.0F;
    public static final float MAX_ZOOM = 8.0F;
    public static final int LIVE_W = 540;
    public static final int LIVE_H = 960;
    private static boolean photoArmed;
    private static volatile Consumer<int[]> snapWanted;
    private static long nextLive;
    private static volatile long lastSent;
    private static long nextSend;
    private static long nextShare;
    public static volatile int framesDone;
    public static long flashUntil;
    private static boolean selfie;
    public static boolean selfiePass;
    public static boolean frontPass;
    private static boolean photoPass;
    private static CameraType passRestoreType;
    private static int[] passRestoreSize;
    public static final Images.LiveTexture selfView = new Images.LiveTexture("self_view", true);
    private static float extraMs = 6.0F;
    private static boolean sharper;
    private static boolean ownSize;
    private static boolean directBroken;
    private static float zoom = 1.0F;
    private static volatile boolean frameErrorLogged;
    private static long passStart;
    private static int selfiePasses;
    public static float[] RUN_FRONT = new float[]{2.2F, 0.35F, 0.25F};
    private static float runBlend;
    private static long runBlendAt;

    private Capture() {
    }

    public static boolean selfie() {
        return selfie;
    }

    public static void setSelfie(boolean on) {
        if (on != selfie) {
            selfie = on;
            zoom = 1.0F;
            CameraFeed.flush();
            selfView.clear();
        }
    }

    public static float zoom() {
        return zoom;
    }

    public static void setZoom(float z) {
        zoom = Math.max(1.0F, Math.min(MAX_ZOOM, z));
    }

    public static void takePhoto() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.player != null) {
            photoArmed = true;
        }
    }

    public static void takeSnap(Consumer<int[]> to) {
        snapWanted = to;
    }

    private static void snap(int[] px) {
        Consumer<int[]> to = snapWanted;
        if (to != null) {
            snapWanted = null;
            Minecraft.getInstance().execute(() -> {
                flashUntil = System.currentTimeMillis() + 180L;
                PhoneSounds.play(PhoneSounds.Kind.UNLOCK);
                to.accept(px);
            });
        }
    }

    public static int photoSize() {
        return Math.max(0, Math.min(PHOTO_LONG.length - 1, Config.num("camera.size", 0)));
    }

    public static boolean armOut() {
        if (!selfie) {
            return false;
        }

        CallManager calls = ThePhoneMod.calls;
        boolean callCam = calls.state() != CallManager.State.NONE && calls.video() && calls.cameraOn() && !calls.sharing();
        return callCam || ThePhoneMod.ui().inCameraApp() || WebCamera.on();
    }

    public static boolean armOutOnBody() {
        return armOut() && (selfiePass || !Minecraft.getInstance().options.getCameraType().isFirstPerson());
    }

    private static boolean cameraOpen() {
        CallManager calls = ThePhoneMod.calls;
        boolean callCam = calls.state() != CallManager.State.NONE && calls.video() && calls.cameraOn() && !calls.sharing();
        return callCam || ThePhoneMod.ui().inCameraApp() || Mitch.streaming() || Recorder.recording() || WebCamera.on();
    }

    private static boolean needsExtra() {
        return selfie || !Minecraft.getInstance().options.getCameraType().isFirstPerson() || Shaders.active() || sharper();
    }

    private static boolean sharper() {
        Minecraft mc = Minecraft.getInstance();
        int have = mc.getWindow().getHeight();
        if (Shaders.active() || !Gpu.ownSize() || Room.left() < 2) {
            sharper = false;
        } else if (Recorder.recording()) {
            sharper = Recorder.hdHeight() > have * 1.05F;
        } else if (CallVideo.sending() && CallVideo.size().hdHeight > have * 1.05F) {
            sharper = sharper ? extraMs < 9.0F && mc.getFps() > 50 : extraMs < 6.5F && mc.getFps() > 75;
        } else {
            sharper = false;
        }

        return sharper;
    }

    private static int[] passSize() {
        int have = Minecraft.getInstance().getWindow().getHeight();
        int h = Recorder.recording() && Recorder.hdHeight() > 0 ? Recorder.hdHeight() : Math.max(640, Math.min(1920, have * 6 / 5));
        if (!Recorder.recording() && CallVideo.sending()) {
            h = Math.max(960, CallVideo.size().hdHeight);
        }

        if (Room.left() < 2) {
            h = Math.min(h, Room.left() == 0 ? 640 : 1280);
        }

        h &= ~15;
        return new int[]{h * 9 / 16 & ~1, h};
    }

    private static float liveRate() {
        float want = Recorder.recording() ? Math.max(30, Recorder.fps()) : Math.max(Config.videoFps, Config.num("camera.fps", 60));
        return needsExtra() ? Math.min(want, Math.max(10.0F, 350.0F / Math.max(1.0F, extraMs))) : want;
    }

    private static boolean liveDue() {
        return cameraOpen() && !Room.waiting() && !CameraFeed.busy() && System.nanoTime() >= nextLive - 1_500_000L;
    }

    private static void markLive() {
        long now = System.nanoTime();
        long step = (long)(1.0E9 / liveRate());
        nextLive = now - nextLive > step ? now + step : nextLive + step;
    }

    public static boolean wantSelfieFrame() {
        Minecraft mc = Minecraft.getInstance();
        return !selfiePass && mc.level != null && mc.getCameraEntity() != null && (photoArmed || needsExtra() && liveDue());
    }

    public static float fov(float game) {
        if (!selfiePass) {
            return game;
        }

        float f = frontPass ? (Config.selfieFov > 0 ? Config.selfieFov : AUTO_FOV) : game;
        if (zoom > 1.0F && (photoPass || frontPass || ownSize)) {
            f = (float)Math.toDegrees(2.0 * Math.atan(Math.tan(Math.toRadians(f) / 2.0) / zoom));
        }

        return f;
    }

    public static void beginSelfiePass() {
        selfiePasses++;
        Perf.selfieBegin();
        Minecraft mc = Minecraft.getInstance();
        passStart = System.nanoTime();
        photoPass = photoArmed;
        selfiePass = true;
        frontPass = selfie;
        passRestoreType = mc.options.getCameraType();
        mc.gameRenderer.setRenderBlockOutline(false);
        if (!frontPass) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }

        if (photoPass) {
            photoArmed = false;
            int size = PHOTO_LONG[photoSize()];
            if (size > 0) {
                Window win = mc.getWindow();
                int[] was = new int[]{win.getWidth(), win.getHeight()};
                int side = size * 9 / 16;
                int w = Config.photoPortrait ? side : size;
                int h = Config.photoPortrait ? size : side;
                win.setWidth(w);
                win.setHeight(h);
                Compat.resizeMainTarget(w, h);
                passRestoreSize = was;
            }
        } else {
            markLive();
            if (!Shaders.active() && Gpu.ownSize()) {
                Window win = mc.getWindow();
                int[] size = passSize();
                try {
                    CameraView.begin(size[0], size[1]);
                    passRestoreSize = new int[]{win.getWidth(), win.getHeight()};
                    ownSize = true;
                    win.setWidth(size[0]);
                    win.setHeight(size[1]);
                } catch (RuntimeException | OutOfMemoryError e) {
                    Room.failed(e);
                }
            }
        }
    }

    public static void endSelfiePass() {
        Minecraft mc = Minecraft.getInstance();
        if (ownSize) {
            ownSize = false;
            mc.getWindow().setWidth(passRestoreSize[0]);
            mc.getWindow().setHeight(passRestoreSize[1]);
            passRestoreSize = null;
            CameraView.end();
        }

        if (passRestoreSize != null) {
            mc.getWindow().setWidth(passRestoreSize[0]);
            mc.getWindow().setHeight(passRestoreSize[1]);
            Compat.resizeMainTarget(passRestoreSize[0], passRestoreSize[1]);
            passRestoreSize = null;
        }

        mc.options.setCameraType(passRestoreType);
        mc.gameRenderer.setRenderBlockOutline(true);
        selfiePass = false;
        frontPass = false;
        Perf.selfieEnd();
        if (!photoPass) {
            extraMs = extraMs * 0.9F + (float)(System.nanoTime() - passStart) / 1000000.0F * 0.1F;
        }

        photoPass = false;
    }

    public static void onSelfieRendered() {
        Room.worked();
        if (photoPass) {
            develop();
        }
    }

    public static void onWorldDrawn() {
        if (selfiePass) {
            if (!photoPass) {
                live();
            }
        } else if (!cameraOpen()) {
            CameraFeed.rest();
            if (CameraView.rest()) {
                selfView.clear();
            }
        } else if (!needsExtra() && liveDue()) {
            markLive();
            live();
        }
    }

    private static void develop() {
        flashUntil = System.currentTimeMillis() + 180L;
        boolean portrait = Config.photoPortrait;
        boolean front = frontPass;
        Compat.takeScreenshot(img -> worker.execute(() -> {
            BufferedImage photo;

            try {
                photo = Images.fromNative(img, 4096, 4096);
            } finally {
                img.close();
            }

            Photos.savePhoto(portrait ? portraitCrop(photo) : photo);
            Rewards.count("photos");
            if (front) {
                Rewards.count("selfies");
            }
        }));
        PhoneSounds.play(PhoneSounds.Kind.UNLOCK);
    }

    private static void live() {
        long t0 = System.nanoTime();

        try {
            RenderTarget from = Compat.mainTarget();
            float closer = frontPass || ownSize ? 1.0F : zoom;
            List<CameraFeed.Sink> sinks = new ArrayList<>();
            Clip.Filter filter = ThePhoneMod.ui().liveFilter();
            if (filter == Clip.Filter.NONE) {
                preview(from, 9.0F / 16.0F, closer, 540, 960, sinks);
            } else {
                sinks.add(new CameraFeed.Sink(CameraFeed.worker, s -> {
                    selfView.setArgb(Clip.apply(s.argb(LIVE_W, LIVE_H), filter, null), LIVE_W, LIVE_H);
                    framesDone++;
                }));
            }

            if (snapWanted != null) {
                sinks.add(new CameraFeed.Sink(CameraFeed.worker, s -> snap(s.argb(LIVE_W, LIVE_H))));
            }

            if (Recorder.due()) {
                Recorder.markRequested();
                int w = Recorder.width();
                int h = Recorder.height();
                sinks.add(new CameraFeed.Sink(CameraFeed.worker, s -> Recorder.add(s.argb(w, h))));
            }

            if (Recorder.hdDue()) {
                sinks.add(new CameraFeed.Sink(CameraFeed.film, s -> Recorder.addHd(s.px, s.w, s.h)));
            }

            CallManager calls = ThePhoneMod.calls;
            boolean send = calls.state() == CallManager.State.ACTIVE && calls.video() && calls.cameraOn() && !calls.sharing();
            stream(sinks, calls.effectiveQuality(), 0.0F, send, Mitch.streaming(), false);
            if (WebCamera.due()) {
                WebCamera.requested();
                sinks.add(new CameraFeed.Sink(CameraFeed.call, WebCamera::picture));
            }

            CameraFeed.grab(from, 9.0F / 16.0F, closer, sinks);
        } finally {
            Perf.capture(System.nanoTime() - t0);
        }
    }

    private static void preview(RenderTarget from, float aspect, float closer, int w, int h, List<CameraFeed.Sink> sinks) {
        int[] c = CameraFeed.crop(from, aspect, closer);
        int have = Minecraft.getInstance().getWindow().getHeight();
        if (c != null && !directBroken && (!ownSize || c[3] <= (passRestoreSize == null ? have : passRestoreSize[1]) * 1.35F)) {
            try {
                CameraView.take(from);
                selfView.showDirect(CameraView.ID, c, from.width, from.height);
                framesDone++;
                return;
            } catch (RuntimeException e) {
                directBroken = true;
                ThePhoneMod.LOG.warn("The Phone Mod: the camera preview can't use the graphics card directly", e);
            }
        }

        sinks.add(new CameraFeed.Sink(CameraFeed.worker, s -> {
            s.show(selfView, w, h);
            framesDone++;
        }));
    }

    private static void stream(List<CameraFeed.Sink> sinks, Config.VideoQuality chosen, float sharp, boolean send, boolean live, boolean wide) {
        long call = ThePhoneMod.calls.callId();
        long now = System.nanoTime();
        boolean hd = send && CallVideo.sending();
        if (hd && now >= nextSend - 2_000_000L && VideoPace.open()) {
            long step = 1_000_000_000L / CallVideo.fps();
            nextSend = now - nextSend > step ? now + step : nextSend + step;
            sinks.add(new CameraFeed.Sink(CameraFeed.call, s -> CallVideo.picture(s.px, s.w, s.h, call, wide)));
        }

        boolean jpegs = send && !hd;
        long ms = System.currentTimeMillis();
        if ((jpegs || live) && ms - lastSent >= 1000L / Math.max(1, Math.min(30, Config.videoFps)) - 4L && (hd || VideoPace.room())) {
            lastSent = ms;
            Config.VideoQuality q = wide ? chosen : VideoPace.size(chosen);
            int w = wide ? q.height : q.width;
            int h = wide ? q.width : q.height;
            float quality = sharp > 0.0F ? sharp : chosen.jpegQuality;
            sinks.add(new CameraFeed.Sink(CameraFeed.worker, s -> send(s.argb(w, h), w, h, chosen, quality, call, jpegs, live)));
        }
    }

    public static void onScreenDrawn() {
        CallManager calls = ThePhoneMod.calls;
        long now = System.nanoTime();
        if (calls.sharing() && !CameraFeed.busy() && now >= nextShare - 1_500_000L) {
            long step = 1_000_000_000L / Math.max(15, Config.videoFps);
            nextShare = now - nextShare > step ? now + step : nextShare + step;
            RenderTarget from = Compat.mainTarget();
            Config.VideoQuality q = calls.participants().size() > 2 ? Config.VideoQuality.HIGH : Config.VideoQuality.ULTRA;
            List<CameraFeed.Sink> sinks = new ArrayList<>();
            preview(from, 16.0F / 9.0F, 1.0F, 960, 540, sinks);
            stream(sinks, q, 0.7F, true, false, true);
            CameraFeed.grab(from, 16.0F / 9.0F, 1.0F, sinks);
        }
    }

    private static void send(int[] px, int w, int h, Config.VideoQuality chosen, float quality, long call_id, boolean call, boolean live) {
        try {
            byte[] jpeg = Images.jpeg(Images.fromArgb(px, w, h), VideoPace.sharpness(quality));
            VideoPace.sent(jpeg.length, quality, chosen);
            if (call) {
                ThePhoneMod.relay.sendVideo(Proto.w().l(call_id).b(jpeg).done());
            }

            if (live) {
                Mitch.sendFrame(jpeg);
            }
        } catch (Exception e) {
            if (!frameErrorLogged) {
                ThePhoneMod.LOG.warn("The Phone Mod video frame failed", e);
            }

            frameErrorLogged = true;
        }
    }

    static BufferedImage portraitCrop(BufferedImage img) {
        int h = img.getHeight();
        int w = Math.min(img.getWidth(), Math.round(h * 9 / 16.0F));
        BufferedImage out = new BufferedImage(w, h, 1);
        Graphics2D g = out.createGraphics();
        g.drawImage(img, 0, 0, w, h, (img.getWidth() - w) / 2, 0, (img.getWidth() - w) / 2 + w, h, null);
        g.dispose();
        return out;
    }

    public static float selfieReach() {
        return Config.selfieDistance;
    }

    private static float runBlend(Entity e) {
        boolean want = Config.selfieRunFront && e.isSprinting();
        long now = System.nanoTime();
        float dt = runBlendAt == 0L ? 0.0F : Math.min(0.1F, (float)(now - runBlendAt) / 1.0E9F);
        runBlendAt = now;
        runBlend = want ? Math.min(1.0F, runBlend + dt * 2.5F) : Math.max(0.0F, runBlend - dt * 2.5F);
        float u = runBlend;
        return u * u * (3.0F - 2.0F * u);
    }

    private static Vec3 outOfWalls(Entity e, Vec3 eye, Vec3 want) {
        double far = want.distanceTo(eye);
        if (far < 0.01) {
            return want;
        }

        BlockHitResult hit = e.level().clip(new ClipContext(eye, want, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, e));
        if (hit.getType() == HitResult.Type.MISS) {
            return want;
        }

        double d = Math.min(far, Math.max(0.35, hit.getLocation().distanceTo(eye) - 0.12));
        return eye.add(want.subtract(eye).scale(d / far));
    }

    public static double[] selfiePose(Entity e, float partialTick) {
        Vec3 eye = e.getEyePosition(partialTick);
        float yaw = e.getViewYRot(partialTick);
        float pitch = e.getViewXRot(partialTick);
        Vec3 look = e.getViewVector(partialTick);
        if (e == Minecraft.getInstance().player) {
            Vector3f[] front = HandPhone.frontCamera();
            Vector3f at = new Vector3f(front[0]);
            float len = at.length();
            if (len > 0.001F) {
                at.mul(Config.selfieDistance / len);
            }

            double yr = Math.toRadians(yaw);
            double pr = Math.toRadians(pitch);
            double fx = look.x;
            double fy = look.y;
            double fz = look.z;
            double rx = -Math.cos(yr);
            double ry = 0.0;
            double rz = -Math.sin(yr);
            double ux = ry * fz - rz * fy;
            double uy = rz * fx - rx * fz;
            double uz = rx * fy - ry * fx;
            if (uy < 0.0) {
                ux = -ux;
                uy = -uy;
                uz = -uz;
            }

            double x = eye.x + rx * at.x + ux * at.y + fx * -at.z;
            double y = eye.y + ry * at.x + uy * at.y + fy * -at.z;
            double z = eye.z + rz * at.x + uz * at.y + fz * -at.z;
            float run = runBlend(e);
            if (run > 0.0F) {
                double fl = Math.sqrt(look.x * look.x + look.z * look.z);
                double hx = fl < 1.0E-4 ? -Math.sin(yr) : look.x / fl;
                double hz = fl < 1.0E-4 ? Math.cos(yr) : look.z / fl;
                double ax = eye.x + hx * RUN_FRONT[0] + rx * RUN_FRONT[2];
                double ay = eye.y + RUN_FRONT[1];
                double az = eye.z + hz * RUN_FRONT[0] + rz * RUN_FRONT[2];
                x += (ax - x) * run;
                y += (ay - y) * run;
                z += (az - z) * run;
            }

            Vec3 clear = outOfWalls(e, eye, new Vec3(x, y, z));
            x = clear.x;
            y = clear.y;
            z = clear.z;
            double dx = eye.x - x;
            double dy = eye.y - y;
            double dz = eye.z - z;
            double horiz = Math.sqrt(dx * dx + dz * dz);
            return new double[]{x, y, z, Math.toDegrees(Math.atan2(-dx, dz)), -Math.toDegrees(Math.atan2(dy, horiz))};
        } else {
            double yr = Math.toRadians(yaw);
            double rx = -Math.cos(yr);
            double rz = -Math.sin(yr);
            boolean rightHanded = !(e instanceof Player p && p.getMainArm() != HumanoidArm.RIGHT);
            double side = rightHanded ? -0.32 : 0.32;
            double x = eye.x + look.x * 1.15 + rx * side;
            double y = eye.y + look.y * 1.15 - 0.18;
            double z = eye.z + look.z * 1.15 + rz * side;
            double dx = eye.x - x;
            double dy = eye.y - y;
            double dz = eye.z - z;
            double horiz = Math.sqrt(dx * dx + dz * dz);
            double camYaw = Math.toDegrees(Math.atan2(-dx, dz));
            double camPitch = -Math.toDegrees(Math.atan2(dy, horiz));
            return new double[]{x, y, z, camYaw, camPitch};
        }
    }
}
