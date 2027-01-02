package dev.phonelink.autoplay.vr;

import dev.phonelink.autoplay.DebugLog;
import dev.thephonemod.media.CameraFeed;
import dev.thephonemod.media.Capture;
import dev.thephonemod.video.Recorder;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.vmstudio.visor.api.VisorAPI;
import org.vmstudio.visor.api.client.player.VRLocalPlayer;
import org.vmstudio.visor.api.client.player.pose.PlayerPoseType;
import org.vmstudio.visor.api.client.player.pose.VRPlayerPoseClient;
import org.vmstudio.visor.api.client.render.VRRenderPass;
import org.vmstudio.visor.api.common.player.VRPose;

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
 * PhoneLink's camera pass runs inside Visor's world pass. The 3D phone stays visible in that
 * pass, so previews and photos include it. {@link VrBridge#isVrCameraPassActive()} marks the pass
 * for render-path debug logging.
 */
final class PhoneVrCamera implements VrBridge.CameraBridge {
    private static final LoggerHolder LOG = new LoggerHolder();

    private final PhoneVrRuntime runtime;

    private volatile boolean active;
    private volatile boolean photoPending;
    private long lastPassNs;
    private boolean poseOverridden;
    private float aimYawDeg;
    private float aimPitchDeg;
    private final SavedPose[] saved = {new SavedPose(), new SavedPose()};
    private final Matrix4f phoneWorld = new Matrix4f();
    private final Matrix4f look = new Matrix4f();
    private final Vector3f phoneCamPos = new Vector3f();
    private final Vector3f headPos = new Vector3f();
    private final Vector3f upHint = new Vector3f();
    private final Vector3f rearTarget = new Vector3f();
    private final Vector3f rearUp = new Vector3f();
    private final Vector3f zero = new Vector3f();
    private final Matrix4f aimRot = new Matrix4f();
    private final Vector3f aimPos = new Vector3f();
    private final Vector3f aimDir = new Vector3f();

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
            DebugLog.log("VR-CAMERA", "Preview active=" + want + " (cameraApp=" + active
                    + " armOut=" + Capture.armOut() + ")");
            this.active = want;
            if (want) {
                // Drop any preview grabs started before the camera opened; those frames came from
                // the normal world pass and still contain the 3D phone.
                try {
                    CameraFeed.flush();
                } catch (Throwable ignored) {
                }
            }
            if (!want) {
                photoPending = false;
                aimYawDeg = 0.0F;
                aimPitchDeg = 0.0F;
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
            DebugLog.log("VR-CAMERA", "Pass forced for photo request");
            return true;
        }
        if (Recorder.due()) {
            return true;
        }
        long now = System.nanoTime();
        long interval = Math.max(intervalNs(PhoneVrConfig.cameraPassFps),
                intervalNs(PhoneVrConfig.cameraPreviewFps));
        return now - lastPassNs >= interval;
    }

    @Override
    public void beginPass(boolean selfie) {
        if (!active) {
            return;
        }
        lastPassNs = System.nanoTime();
        DebugLog.log("VR-CAMERA", "beginPass selfie=" + selfie
                + " aimYaw=" + aimYawDeg + " aimPitch=" + aimPitchDeg);
        VrBridge.setVrCameraPassActive(true);
        VrBridge.setVrSelfiePassRenderActive(selfie);
        if (selfie) {
            aimYawDeg = 0.0F;
            aimPitchDeg = 0.0F;
            if (PhoneVrConfig.selfieCameraPhoneTracking) {
                overrideSelfiePose();
            }
        } else if (!PhoneVrConfig.rearCameraHeadTracking) {
            overrideRearPhonePose();
        } else {
            applyRearHeadAimOffset();
        }
    }

    @Override
    public void endPass() {
        DebugLog.log("VR-CAMERA", "endPass poseOverridden=" + poseOverridden);
        restorePose();
        VrBridge.setVrCameraPassActive(false);
        VrBridge.setVrSelfiePassRenderActive(false);
    }

    /**
     * Drag on the camera viewfinder: aim the rear camera pass by a small yaw/pitch offset. The
     * host's normal mouse-look turns the Minecraft player, which the tracked headset overrides.
     */
    @Override
    public void look(double dx, double dy) {
        if (!active || Capture.selfie()) {
            return;
        }
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.options == null) {
                return;
            }
            double sensitivity = mc.options.sensitivity().get();
            if (!Double.isFinite(sensitivity) || sensitivity < 0.0) {
                sensitivity = 0.5;
            }
            double f = sensitivity * 0.6 + 0.2;
            double scale = f * f * f * 8.0 * Math.max(1, mc.getWindow().getGuiScale());
            double invert = Boolean.TRUE.equals(mc.options.invertMouseY().get()) ? -1.0 : 1.0;
            aimYawDeg = wrapDegrees(aimYawDeg + (float) (dx * scale * 0.15));
            aimPitchDeg = clamp(aimPitchDeg + (float) (dy * scale * invert * 0.15), -85.0F, 85.0F);
            DebugLog.log("VR-CAMERA", "look dx=" + dx + " dy=" + dy
                    + " -> aimYaw=" + aimYawDeg + " aimPitch=" + aimPitchDeg);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void photoRequested() {
        DebugLog.log("VR-CAMERA", "photoRequested active=" + active);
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

    /** Rear camera on the back of the phone when head tracking is disabled. */
    private void overrideRearPhonePose() {
        try {
            VRLocalPlayer player = VisorAPI.client().getVRLocalPlayer();
            if (player == null) {
                return;
            }
            VRPlayerPoseClient pose = player.getPoseData(PlayerPoseType.RENDER);
            if (pose == null || !runtime.computePhoneWorldMatrix(phoneWorld)) {
                return;
            }
            VRPose left = pose.getCameraPose(VRRenderPass.EYE_LEFT);
            VRPose right = pose.getCameraPose(VRRenderPass.EYE_RIGHT);
            if (left == null || right == null) {
                return;
            }
            phoneCamPos.set(0.0F, PhoneSpec.HALF_H * 0.65F, PhoneSpec.BACK_Z);
            phoneWorld.transformPosition(phoneCamPos);
            rearTarget.set(0.0F, PhoneSpec.HALF_H * 0.65F, PhoneSpec.BACK_Z - 1.0F);
            phoneWorld.transformPosition(rearTarget);
            if (rearTarget.distanceSquared(phoneCamPos) < 1.0e-8F) {
                return;
            }
            rearUp.set(0.0F, 1.0F, 0.0F);
            phoneWorld.transformDirection(rearUp);
            if (rearUp.lengthSquared() < 1.0e-6F) {
                rearUp.set(0.0F, 1.0F, 0.0F);
            }
            VrPhoneMath.lookRotation(phoneCamPos, rearTarget, rearUp, look);
            Vector3f direction = new Vector3f(rearTarget).sub(phoneCamPos).normalize();
            if (hasAimOffset()) {
                VrPhoneMath.aimRotation(look, aimYawDeg, aimPitchDeg, aimRot);
                look.set(aimRot);
                direction.set(0.0F, 0.0F, -1.0F);
                look.transformDirection(direction);
            }
            savePose(0, left);
            savePose(1, right);
            poseOverridden = true;
            applyPose(left, phoneCamPos, look, direction);
            applyPose(right, phoneCamPos, look, direction);
        } catch (Throwable t) {
            LOG.warnOnce("VR rear camera pose unavailable: " + t);
        }
    }

    /** Rear camera that follows the headset, with the viewfinder-drag aim offset applied. */
    private void applyRearHeadAimOffset() {
        if (!hasAimOffset()) {
            return;
        }
        try {
            VRLocalPlayer player = VisorAPI.client().getVRLocalPlayer();
            if (player == null) {
                return;
            }
            VRPlayerPoseClient pose = player.getPoseData(PlayerPoseType.RENDER);
            if (pose == null) {
                return;
            }
            VRPose left = pose.getCameraPose(VRRenderPass.EYE_LEFT);
            VRPose right = pose.getCameraPose(VRRenderPass.EYE_RIGHT);
            if (left == null || right == null) {
                return;
            }
            savePose(0, left);
            savePose(1, right);
            poseOverridden = true;
            aimPose(left);
            aimPose(right);
        } catch (Throwable t) {
            LOG.warnOnce("VR camera look offset unavailable: " + t);
        }
    }

    private void aimPose(VRPose pose) {
        aimPos.set(pose.getPosition());
        VrPhoneMath.aimRotation(pose.getRotation(), aimYawDeg, aimPitchDeg, aimRot);
        aimDir.set(0.0F, 0.0F, -1.0F);
        aimRot.transformDirection(aimDir);
        pose.update(zero, aimRot, aimDir, aimPos, 0.0F, 1.0F);
    }

    private boolean hasAimOffset() {
        return Math.abs(aimYawDeg) > 1.0e-3F || Math.abs(aimPitchDeg) > 1.0e-3F;
    }

    private static float wrapDegrees(float degrees) {
        float d = degrees % 360.0F;
        if (d >= 180.0F) {
            d -= 360.0F;
        }
        if (d < -180.0F) {
            d += 360.0F;
        }
        return d;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static long intervalNs(int fps) {
        int clamped = Math.max(1, Math.min(120, fps));
        return 1_000_000_000L / clamped;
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
