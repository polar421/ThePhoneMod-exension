package dev.phonelink.autoplay.vr;

import com.mojang.blaze3d.platform.NativeImage;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.media.Capture;
import dev.thephonemod.media.Images;
import dev.thephonemod.video.Recorder;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.vmstudio.visor.api.VisorAPI;
import org.vmstudio.visor.api.client.player.VRLocalPlayer;
import org.vmstudio.visor.api.client.player.pose.PlayerPoseType;
import org.vmstudio.visor.api.client.player.pose.VRPlayerPoseClient;
import org.vmstudio.visor.api.client.render.VRRenderPass;
import org.vmstudio.visor.api.common.player.VRPose;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * VR camera controller for PhoneLink's camera app.
 * <p>
 * Two camera systems are implemented:
 * <ul>
 *   <li>Rear (main) camera: uses the normal VR headset view. The nested PhoneLink camera pass
 *       renders from the tracked HMD pose, so moving or rotating the phone never changes it.</li>
 *   <li>Selfie (front) camera: its mount is computed from the physical phone model transform and
 *       it always aims at the tracked headset position.</li>
 * </ul>
 * PhoneLink's camera pass runs inside Visor's world pass. During that extra pass the 3D phone is
 * hidden (see {@link VrBridge#isVrCameraPassActive()}) so previews and photos never show the phone.
 */
final class PhoneVrCamera implements VrBridge.CameraBridge {
    private static final LoggerHolder LOG = new LoggerHolder();
    private static final int PREVIEW_W = 192;
    private static final int PREVIEW_H = 320;
    private static final long PASS_INTERVAL_NS = 66_000_000L;
    private static final long PREVIEW_INTERVAL_NS = 50_000_000L;

    private final PhoneVrRuntime runtime;
    private final AtomicBoolean previewBusy = new AtomicBoolean();
    private final ExecutorService previewWorker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "PhoneLink VR camera preview");
        t.setDaemon(true);
        return t;
    });

    private volatile boolean active;
    private volatile boolean photoPending;
    private long lastPassNs;
    private long lastPreviewNs;
    private boolean poseOverridden;
    private final SavedPose[] saved = {new SavedPose(), new SavedPose()};
    private final Matrix4f phoneWorld = new Matrix4f();
    private final Matrix4f look = new Matrix4f();
    private final Vector3f phoneCamPos = new Vector3f();
    private final Vector3f headPos = new Vector3f();
    private final Vector3f upHint = new Vector3f();
    private final Vector3f zero = new Vector3f();

    PhoneVrCamera(PhoneVrRuntime runtime) {
        this.runtime = runtime;
        VrBridge.setCameraBridge(this);
    }

    /** Called once per VR frame with whether the phone camera app is visible and awake. */
    void updateActive(boolean active) {
        // Also own the pass during a video call selfie: PhoneLink's own nested pass at
        // Config.videoFps would otherwise run at full frame rate inside Visor.
        boolean want = active || Capture.armOut();
        if (this.active != want) {
            this.active = want;
            if (!want) {
                photoPending = false;
                restorePose();
            }
        }
        VrBridge.setVrCameraPreviewActive(want);
    }

    // ------------------------------------------------------------ CameraBridge

    @Override
    public boolean wantsPass() {
        if (!active || Capture.selfiePass) {
            return false;
        }
        if (photoPending) {
            photoPending = false;
            return true;
        }
        long now = System.nanoTime();
        if (now - lastPassNs < PASS_INTERVAL_NS) {
            return false;
        }
        return Recorder.due() || now - lastPassNs >= PASS_INTERVAL_NS;
    }

    @Override
    public void beginPass(boolean selfie) {
        if (!active) {
            return;
        }
        lastPassNs = System.nanoTime();
        VrBridge.setVrCameraPassActive(true);
        VrBridge.setVrSelfiePassRenderActive(selfie);
        if (selfie) {
            overrideSelfiePose();
        }
    }

    @Override
    public void endPass() {
        restorePose();
        VrBridge.setVrCameraPassActive(false);
        VrBridge.setVrSelfiePassRenderActive(false);
    }

    @Override
    public void grab() {
        if (!active) {
            return;
        }
        // In selfie mode PhoneLink's own preview capture fills selfView from this same pass,
        // so a second full-target readback here would only cost frames.
        if (Capture.selfie()) {
            return;
        }
        long now = System.nanoTime();
        if (now - lastPreviewNs < PREVIEW_INTERVAL_NS || previewBusy.get()) {
            return;
        }
        lastPreviewNs = now;
        try {
            Compat.takeScreenshot(img -> {
                if (!previewBusy.compareAndSet(false, true)) {
                    img.close();
                    return;
                }
                try {
                    previewWorker.execute(() -> {
                        try {
                            int[] px = Images.cropScaled(img, PREVIEW_W, PREVIEW_H);
                            Capture.selfView.setArgb(px, PREVIEW_W, PREVIEW_H);
                        } catch (Throwable ignored) {
                        } finally {
                            img.close();
                            previewBusy.set(false);
                        }
                    });
                } catch (Throwable t) {
                    img.close();
                    previewBusy.set(false);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void photoRequested() {
        if (active) {
            photoPending = true;
        }
    }

    // ------------------------------------------------------------ selfie pose

    private void overrideSelfiePose() {
        try {
            VRLocalPlayer player = VisorAPI.client().getVRLocalPlayer();
            if (player == null) {
                return;
            }
            VRPlayerPoseClient pose = player.getPoseData(PlayerPoseType.RENDER);
            if (pose == null || !runtime.computePhoneWorldMatrix(phoneWorld)) {
                return;
            }
            VrPhoneMath.frontCameraLocal(phoneCamPos);
            phoneWorld.transformPosition(phoneCamPos);
            VRPose head = pose.getHmd();
            headPos.set(head.getPosition());
            VRPose left = pose.getCameraPose(VRRenderPass.EYE_LEFT);
            VRPose right = pose.getCameraPose(VRRenderPass.EYE_RIGHT);
            upHint.set(left.transformDirection(new Vector3f(0.0F, 1.0F, 0.0F)));
            if (upHint.lengthSquared() < 1.0e-6F) {
                upHint.set(0.0F, 1.0F, 0.0F);
            }
            if (headPos.distanceSquared(phoneCamPos) < 1.0e-4F) {
                return;
            }
            VrPhoneMath.lookRotation(phoneCamPos, headPos, upHint, look);
            Vector3f direction = new Vector3f(headPos).sub(phoneCamPos).normalize();
            savePose(0, left);
            savePose(1, right);
            poseOverridden = true;
            applyPose(left, phoneCamPos, look, direction);
            applyPose(right, phoneCamPos, look, direction);
        } catch (Throwable t) {
            LOG.warnOnce("VR selfie camera pose unavailable: " + t);
        }
    }

    private void applyPose(VRPose pose, Vector3fc position, Matrix4f rotation, Vector3f direction) {
        pose.update(zero, rotation, direction, position, 0.0F, 1.0F);
    }

    private void savePose(int index, VRPose pose) {
        SavedPose s = saved[index];
        s.pose = pose;
        if (s.rawPosition == null) {
            s.rawPosition = new Vector3f();
            s.rawRotation = new Matrix4f();
            s.rawDirection = new Vector3f();
            s.origin = new Vector3f();
        }
        s.rawPosition.set(pose.getRawPosition());
        s.rawRotation.set(pose.getRawRotation());
        s.rawDirection.set(pose.getRawDirection());
        s.origin.set(pose.getUsedOrigin());
        s.rotationY = pose.getUsedRotationY();
        s.worldScale = pose.getUsedWorldScale();
    }

    private void restorePose() {
        if (!poseOverridden) {
            return;
        }
        poseOverridden = false;
        for (SavedPose s : saved) {
            if (s.pose != null) {
                try {
                    s.pose.update(s.rawPosition, s.rawRotation, s.rawDirection, s.origin, s.rotationY, s.worldScale);
                } catch (Throwable ignored) {
                }
                s.pose = null;
            }
        }
    }

    private static final class SavedPose {
        VRPose pose;
        Vector3f rawPosition;
        Matrix4f rawRotation;
        Vector3f rawDirection;
        Vector3f origin;
        float rotationY;
        float worldScale;
    }

    /** Small lazy logger wrapper to keep this class free of startup logging costs. */
    private static final class LoggerHolder {
        private final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger("phonelink_autoplay");
        private boolean warned;

        void warnOnce(String message) {
            if (!warned) {
                warned = true;
                log.warn(message);
            }
        }
    }
}
