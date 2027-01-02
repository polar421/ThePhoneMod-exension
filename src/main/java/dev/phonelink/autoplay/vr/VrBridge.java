package dev.phonelink.autoplay.vr;

/**
 * Visor-free bridge shared with PhoneLink mixins.
 * <p>
 * This class deliberately references no Visor types, so it is safe to load when Visor is absent.
 */
public final class VrBridge {
    private static volatile boolean vrSessionActive;
    private static volatile boolean forcePhoneOpen;
    private static volatile VrControlSink controlSink;
    private static volatile PhoneVrOverlay overlay;

    // VR camera integration: PhoneLink asks the bridge for clean camera passes and preview frames.
    private static volatile CameraBridge cameraBridge;
    private static volatile boolean vrCameraPreviewActive;
    private static volatile boolean vrCameraPassActive;
    private static volatile boolean vrSelfiePassRenderActive;

    public interface CameraBridge {
        /** True when a clean camera render pass should start now. */
        boolean wantsPass();

        /** Called when PhoneLink starts a selfie/camera render pass. */
        void beginPass(boolean selfie);

        /** Called when PhoneLink finishes its selfie/camera render pass. */
        void endPass();

        /** Called when the camera preview is dragged in VR (same UI-pixel deltas as look()). */
        void look(double dx, double dy);

        /** Called when the shutter button asks for a photo. */
        void photoRequested();
    }

    private VrBridge() {
    }

    public static boolean isVrSessionActive() {
        return vrSessionActive;
    }

    public static void setVrSessionActive(boolean active) {
        vrSessionActive = active;
        if (!active) {
            forcePhoneOpen = false;
            vrCameraPreviewActive = false;
            vrCameraPassActive = false;
            vrSelfiePassRenderActive = false;
        }
    }

    public static boolean isForcePhoneOpen() {
        return vrSessionActive && forcePhoneOpen;
    }

    public static void setForcePhoneOpen(boolean open) {
        forcePhoneOpen = vrSessionActive && open;
    }

    public static VrControlSink controlSink() {
        return controlSink;
    }

    public static void setControlSink(VrControlSink sink) {
        controlSink = sink;
    }

    public static PhoneVrOverlay overlay() {
        return overlay;
    }

    public static void setOverlay(PhoneVrOverlay value) {
        overlay = value;
    }

    public static void setCameraBridge(CameraBridge bridge) {
        cameraBridge = bridge;
    }

    public static boolean isVrCameraPreviewActive() {
        return vrCameraPreviewActive;
    }

    public static void setVrCameraPreviewActive(boolean active) {
        vrCameraPreviewActive = active;
    }

    /** True while the nested camera render pass is rendering. */
    public static boolean isVrCameraPassActive() {
        return vrCameraPassActive;
    }

    public static void setVrCameraPassActive(boolean active) {
        vrCameraPassActive = active;
    }

    /** True while the nested selfie camera pass renders, so the local player model is shown. */
    public static boolean isVrSelfiePassRenderActive() {
        return vrSelfiePassRenderActive;
    }

    public static void setVrSelfiePassRenderActive(boolean active) {
        vrSelfiePassRenderActive = active;
    }

    public static boolean wantsVrCameraPass() {
        CameraBridge bridge = cameraBridge;
        return bridge != null && bridge.wantsPass();
    }

    public static void vrCameraPassBegin(boolean selfie) {
        CameraBridge bridge = cameraBridge;
        if (bridge != null) {
            bridge.beginPass(selfie);
        }
    }

    public static void vrCameraPassEnd() {
        vrCameraPassActive = false;
        vrSelfiePassRenderActive = false;
        CameraBridge bridge = cameraBridge;
        if (bridge != null) {
            bridge.endPass();
        }
    }

    public static void vrCameraLook(double dx, double dy) {
        CameraBridge bridge = cameraBridge;
        if (bridge != null) {
            bridge.look(dx, dy);
        }
    }

    public static void requestVrCameraPhoto() {
        CameraBridge bridge = cameraBridge;
        if (bridge != null) {
            bridge.photoRequested();
        }
    }
}
