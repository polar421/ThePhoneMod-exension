package dev.phonelink.autoplay.vr;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.Window;
import dev.phonelink.autoplay.DebugLog;
import dev.phonelink.autoplay.screen.PhoneDisplay;
import dev.thephonemod.ThePhoneMod;
import dev.phonelink.autoplay.vr.PhoneVrKeyboard.Key;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.compat.PhoneScreenTexture;
import dev.thephonemod.games.Cosmetics;
import dev.thephonemod.media.Capture;
import dev.thephonemod.net.PhoneLooks;
import dev.thephonemod.ui.Gfx;
import dev.thephonemod.ui.PhoneUi;
import me.phoenixra.atumvr.api.enums.ControllerType;
import me.phoenixra.atumvr.api.input.action.VRActionIdentifier;
import me.phoenixra.atumvr.api.input.action.data.VRActionDataButton;
import me.phoenixra.atumvr.api.input.profile.VRInteractionProfile;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.vmstudio.visor.api.VisorAPI;
import org.vmstudio.visor.api.client.VRStateMode;
import org.vmstudio.visor.api.client.events.SessionStateChangedVREvent;
import org.vmstudio.visor.api.client.events.render.HandRenderStateVREvent;
import org.vmstudio.visor.api.client.events.render.RenderFrameStartedVREvent;
import org.vmstudio.visor.api.client.events.render.RenderPipelineStageVREvent;
import org.vmstudio.visor.api.client.gui.VRCursorHandler;
import org.vmstudio.visor.api.client.gui.overlays.VROverlay;
import org.vmstudio.visor.api.client.input.VRInputManager;
import org.vmstudio.visor.api.client.input.action.framework.VRActionVec2;
import org.vmstudio.visor.api.client.player.VRClientPlayer;
import org.vmstudio.visor.api.client.player.VRLocalPlayer;
import org.vmstudio.visor.api.client.player.VRRemotePlayer;
import org.vmstudio.visor.api.client.player.pose.RawHand;
import org.vmstudio.visor.api.client.player.pose.RawHandJoint;
import org.vmstudio.visor.api.client.player.pose.RawHands;
import org.vmstudio.visor.api.client.player.pose.VRPlayerPoseClient;
import org.vmstudio.visor.api.client.render.RenderPipelineStage;
import org.vmstudio.visor.api.client.render.decoration.hand.HandRenderState;
import org.vmstudio.visor.api.client.render.VRRenderPass;
import org.vmstudio.visor.api.common.HandType;
import org.vmstudio.visor.api.compatibility.mcversion.McVersionClientUtils;
import org.vmstudio.visor.api.common.eventbus.listener.VREventHandler;
import org.vmstudio.visor.api.common.eventbus.listener.VREventListener;
import org.vmstudio.visor.api.common.player.VRHandDataSource;
import org.vmstudio.visor.api.common.player.VRHandJointType;
import org.vmstudio.visor.api.common.player.VRPose;
import org.vmstudio.visor.api.common.player.VRPoseHand;
import org.vmstudio.visor.api.common.player.VRPoseHands;
import org.vmstudio.visor.api.client.player.pose.PlayerPoseType;

import java.util.Collection;
import java.util.function.Consumer;

/**
 * Visor-only state machine for the physical handheld phone. Runs on the render thread for pose,
 * rendering and pointer sampling, and receives desktop key actions through {@link VrControlSink}.
 */
public final class PhoneVrRuntime implements VREventListener, VrControlSink {
    private static final Logger LOG = LoggerFactory.getLogger("phonelink_autoplay");
    private static final String[] BIND_ACTIONS = {"summon", "putAway", "switchHand", "reposition", "reset", "toggle"};
    private static final float MAX_RAY_DISTANCE = 2.5F;

    private final PhoneVrRenderer renderer = new PhoneVrRenderer();
    private final PhoneVrOverlay overlay = new PhoneVrOverlay();
    private final PhoneVrCamera camera = new PhoneVrCamera(this);
    private final PhoneCosmetics cosmetics = new PhoneCosmetics();
    private final RemoteTopperCache remoteTops = new RemoteTopperCache();
    private long frameSeq;
    private final java.util.EnumMap<VRRenderPass, String> lastPreviewRenderLog =
            new java.util.EnumMap<>(VRRenderPass.class);
    private final Matrix4f tmpHead = new Matrix4f();
    private int uiW;
    private int uiH;
    private final Consumer<Gfx> screenConsumer = g -> {
        PhoneUi ui = ThePhoneMod.ui();
        if (ui != null) {
            ui.renderOnPhone(g, uiW, uiH);
        }
    };

    // Scratch objects to keep the per-frame render path allocation-free.
    private final Matrix4f tmpCamToView = new Matrix4f();
    private final Matrix4f tmpHandToView = new Matrix4f();
    private final Matrix4f tmpRot = new Matrix4f();
    private final Matrix4f tmpPhone = new Matrix4f();
    private final Matrix4f tmpInv = new Matrix4f();
    private final Vector3f tmpVec = new Vector3f();
    private final Vector3f tmpVec2 = new Vector3f();
    private final Vector3f tmpRayOrigin = new Vector3f();
    private final Vector3f tmpRayDir = new Vector3f();
    private final Vector3f tmpCamPos = new Vector3f();
    private final Vector3f tmpLocal = new Vector3f();
    private final Vector3f tmpTip = new Vector3f();
    private final Vector3f tmpTipDir = new Vector3f();
    private final Matrix4f touchInv = new Matrix4f();
    private final Vector3f touchLocal = new Vector3f();
    private final float[] hitOut = new float[6];
    private final float[] touchOut = new float[4];
    private final float[] altTouchOut = new float[4];
    private final float[] hoverOut = new float[4];
    private final PhoneVrTouch.PressEdge directEdge = new PhoneVrTouch.PressEdge();

    // Lifecycle / animation state.
    private boolean sessionActive;
    private boolean summoned;
    private boolean awake;
    private float presence;
    private float dimFactor = 1.0F;
    private float worldLight = 1.0F;
    private float loggedWorldLight = 1.0F;
    private long lastFrameNs;
    private long lastInteractionNs;
    private boolean repositionMode;
    private boolean repositionDragActive;
    private float lastRepositionNx;
    private float lastRepositionNy;

    // Screen texture mapping.
    private int lastGuiHeight = -1;
    private boolean screenReady;
    private float u1;
    private float v1;

    // Pointer / UI input state.
    private boolean uiTouchActive;
    private float lastUiPX;
    private float lastUiPY;
    private float touchStartUiX;
    private float touchStartUiY;
    private boolean touchStartInKeyboard;
    private Key heldKey;
    private float backspaceRepeatTimer;
    private float scrollCooldown;
    private boolean prevTriggerDown;
    private boolean prevHoldingTrigger;
    private int directContactSource;
    private int activeTouchSource;

    // Binding cache.
    private final VRActionIdentifier[] bindIds = new VRActionIdentifier[BIND_ACTIONS.length];
    private final boolean[] bindPrev = new boolean[BIND_ACTIONS.length];
    private VRInteractionProfile bindProfile;
    private int bindRevision = -1;

    // VisorEssentials optional compatibility.
    private VROverlay essOverlay;
    private boolean essSuspended;
    private boolean essWarned;

    PhoneVrRuntime() {
        VrBridge.setOverlay(overlay);
        VrBridge.setControlSink(this);
    }

    public PhoneVrOverlay overlayState() {
        return overlay;
    }

    // ------------------------------------------------------------ lifecycle events

    @VREventHandler
    public void onSessionStateChanged(SessionStateChangedVREvent event) {
        VRStateMode next = event.getNewState();
        DebugLog.log("VR", "Session state changed: " + next);
        if (next.isActive()) {
            sessionActive = true;
            VrBridge.setVrSessionActive(true);
        } else {
            shutdown();
        }
    }

    @VREventHandler
    public void onRenderFrameStarted(RenderFrameStartedVREvent event) {
        VRStateMode state = VisorAPI.clientState().stateMode();
        if (!state.isActive()) {
            if (sessionActive) {
                shutdown();
            }
            return;
        }
        sessionActive = true;
        VrBridge.setVrSessionActive(true);
        if (!PhoneVrConfig.enabled) {
            if (summoned) {
                putAway();
            }
            presence = 0.0F;
            dimFactor = 1.0F;
            worldLight = 1.0F;
            screenReady = false;
            lastFrameNs = 0L;
            camera.updateActive(false);
            VrBridge.setForcePhoneOpen(false);
            updateEssentials(false);
            return;
        }

        long now = System.nanoTime();
        float dt;
        if (lastFrameNs == 0L) {
            dt = 0.016F;
        } else {
            dt = Math.min(0.1F, Math.max(0.0F, (now - lastFrameNs) / 1_000_000_000.0F));
        }
        lastFrameNs = now;
        frameSeq++;
        float timeSeconds = (float) ((now % 1_000_000_000_000L) / 1_000_000_000.0);
        cosmetics.update(frameSeq, timeSeconds);
        updateRemoteTops(timeSeconds);
        overlay.tick(dt);

        float target = summoned ? 1.0F : 0.0F;
        float speed = summoned ? 7.5F : 8.5F;
        presence += (target - presence) * Math.min(1.0F, dt * speed);
        if (Math.abs(target - presence) < 0.002F) {
            presence = target;
        }

        boolean idle = summoned && PhoneVrConfig.displayBehavior == PhoneVrConfig.DisplayBehavior.WAKE_ON_SUMMON
                && PhoneVrConfig.autoDimSeconds > 0 && state.isFocused()
                && (now - lastInteractionNs) > PhoneVrConfig.autoDimSeconds * 1_000_000_000L;
        float dimTarget = idle ? 0.35F : 1.0F;
        dimFactor += (dimTarget - dimFactor) * Math.min(1.0F, dt * 3.0F);

        // Match the desktop hand phone: the unlit 3D body is lit by the world light level, while
        // the self-lit display stays readable. The dark floor keeps the silhouette visible.
        float lightTarget = 1.0F;
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.player != null && mc.level != null) {
            try {
                lightTarget = VrPhoneMath.worldLight(mc.player.getLightLevelDependentMagicValue(), 0.12F);
            } catch (Throwable ignored) {
            }
        }
        worldLight += (lightTarget - worldLight) * Math.min(1.0F, dt * 5.0F);
        if (Math.abs(worldLight - loggedWorldLight) >= 0.1F) {
            loggedWorldLight = worldLight;
            DebugLog.log("VR", String.format(java.util.Locale.ROOT,
                    "World light target=%.3f smoothed=%.3f", lightTarget, worldLight));
        }

        VrBridge.setForcePhoneOpen(summoned && presence > 0.02F);

        PhoneUi cameraUi = ThePhoneMod.ui();
        boolean cameraPreview = summoned && awake && presence > 0.3F
                && cameraUi != null && cameraUi.inCameraApp();
        camera.updateActive(cameraPreview);

        // Render the phone display texture once per frame, outside the stereo eye passes.
        // Rendering it inside the left-eye pass changes the GL/render target state and makes the
        // phone disappear from the left eye.
        if (presence > 0.001F) {
            refreshUiSize();
            refreshScreenTexture();
        } else {
            screenReady = false;
        }

        if (summoned) {
            updateEssentials(true);
        } else {
            updateEssentials(false);
            if (presence <= 0.0001F) {
                presence = 0.0F;
                onFullyStowed();
            }
        }
    }

    /** Hides Visor's hand model on the holding hand while the phone is visible. */
    @VREventHandler
    public void onHandRenderState(HandRenderStateVREvent event) {
        if (!sessionActive || event.getState().isOff()) {
            return;
        }
        if (!summoned && presence <= 0.02F) {
            return;
        }
        if (PhoneVrConfig.showHoldingHand) {
            return;
        }
        if (event.getHandType() == holdingHandType()) {
            event.setState(HandRenderState.OFF);
        }
    }

    @VREventHandler
    public void onRenderPipelineStage(RenderPipelineStageVREvent event) {
        boolean cameraPass = VrBridge.isVrCameraPassActive();
        boolean cameraPreview = VrBridge.isVrCameraPreviewActive();
        boolean updater = event.getRenderPass() == VRRenderPass.worldUpdater();
        if (event.getStage() != RenderPipelineStage.AFTER_TRANSLUCENT) {
            logCameraRender(event, cameraPass, cameraPreview, updater, false, false, "skipped-stage");
            return;
        }
        if (!event.getRenderPhase().isVRWorld() || !sessionActive) {
            logCameraRender(event, cameraPass, cameraPreview, updater, false, false, "skipped-phase-or-session");
            return;
        }
        VRStateMode state = VisorAPI.clientState().stateMode();
        // Always poll bindings, even while the phone is fully stowed, so the open/close
        // button can open it in the first place.
        if (updater && state.isActive()) {
            if (state.isFocused()) {
                pollBindings(state, event.getRenderPass());
            } else {
                clearBindings();
            }
        }
        if (!state.isActive()) {
            overlay.active = false;
            overlay.pointerVisible = false;
            logCameraRender(event, cameraPass, cameraPreview, updater, false, false, "session-not-active");
            return;
        }

        // Tops (head cosmetics) are worn on the tracked avatar head and show in the VR world
        // even while the phone is stowed. Keep them in camera passes too: switching them off
        // for a camera frame makes them flicker in the headset.
        boolean topDrawn = false;
        if (cosmetics.hasTopper()) {
            if (computeHeadMatrix(event.getRenderPass(), tmpHead)) {
                renderer.drawCosmetic(cosmetics.topperVertices(), cosmetics.topperLength(), tmpHead, worldLight);
                topDrawn = true;
            }
        }
        renderRemoteTops(event.getRenderPass());

        if (presence <= 0.001F) {
            overlay.active = false;
            overlay.pointerVisible = false;
            logCameraRender(event, cameraPass, cameraPreview, updater, topDrawn, false, "stowed");
            return;
        }
        if (updater) {
            overlay.active = true;
        }

        // Keep the 3D phone model (with its case and charm) visible in camera previews and
        // photos too. Hiding it made the phone flicker in VR and removed it from photos.
        if (!computePhoneMatrix(event.getRenderPass(), tmpPhone)) {
            logCameraRender(event, cameraPass, cameraPreview, updater, topDrawn, false, "no-phone-matrix");
            return;
        }
        if (updater) {
            if (state.isFocused()) {
                processInteraction(event.getRenderPass(), tmpPhone);
            } else {
                releaseInteraction();
                overlay.pointerVisible = false;
                heldKey = null;
                overlay.pressedKey = "";
            }
        }

        float power = screenPower();
        // Brightness is applied once in the shared phone texture (flat and VR).
        float brightness = dimFactor;
        // An equipped PhoneLink Style case replaces the local fallback case shell.
        PhoneVrConfig.CaseStyle fallbackCase = cosmetics.hasCase()
                ? PhoneVrConfig.CaseStyle.NONE : PhoneVrConfig.caseStyle;
        PhoneModel.Baked model = PhoneModel.get(PhoneVrConfig.appearance, fallbackCase);
        renderer.render(tmpPhone, model, power, brightness, worldLight, screenReady, u1, v1,
                cosmetics.hasCase() ? cosmetics.caseVertices() : null, cosmetics.caseLength());
        if (cosmetics.hasCharm()) {
            renderer.drawCosmetic(cosmetics.charmVertices(), cosmetics.charmLength(), tmpPhone, worldLight);
        }
        logCameraRender(event, cameraPass, cameraPreview, updater, topDrawn, true, "drawn");
    }

    /**
     * Debug log for the VR camera render path. During a nested camera pass every pipeline event is
     * logged so the actual render pass sequence is visible. Outside that pass, preview frames log
     * only when the state for a render pass changes, so the log does not slow rendering.
     */
    private void logCameraRender(RenderPipelineStageVREvent event, boolean cameraPass, boolean cameraPreview,
                                 boolean updater, boolean topDrawn, boolean phoneDrawn, String reason) {
        if (!DebugLog.enabled) {
            return;
        }
        if (!cameraPass) {
            if (!cameraPreview || event.getStage() != RenderPipelineStage.AFTER_TRANSLUCENT) {
                return;
            }
        }
        boolean selfieRender = VrBridge.isVrSelfiePassRenderActive();
        String key = event.getStage() + "|" + event.getRenderPhase() + "|" + event.getRenderPass()
                + "|" + cameraPreview + "|" + cameraPass + "|" + selfieRender + "|" + updater
                + "|" + topDrawn + "|" + phoneDrawn + "|" + screenReady + "|" + reason;
        if (!cameraPass) {
            String previous = lastPreviewRenderLog.put(event.getRenderPass(), key);
            if (key.equals(previous)) {
                return;
            }
        }
        DebugLog.log("VR-CAMERA-RENDER", "frame=" + frameSeq
                + " stage=" + event.getStage()
                + " phase=" + event.getRenderPhase()
                + " pass=" + event.getRenderPass()
                + " cameraPreview=" + cameraPreview
                + " cameraPass=" + cameraPass
                + " selfieRender=" + selfieRender
                + " updater=" + updater
                + " topDrawn=" + topDrawn
                + " phoneDrawn=" + phoneDrawn
                + " screenReady=" + screenReady
                + " reason=" + reason);
    }

    private void shutdown() {
        releaseInteraction();
        if (!summoned && presence <= 0.0F && !sessionActive) {
            return;
        }
        DebugLog.log("VR", "Shutdown summoned=" + summoned + " presence=" + presence + " sessionActive=" + sessionActive);
        PhoneUi ui = ThePhoneMod.ui();
        if (ui != null && ui.isTyping()) {
            ui.keyPressed(41, 0, 0);
        }
        summoned = false;
        awake = false;
        presence = 0.0F;
        repositionMode = false;
        dimFactor = 1.0F;
        worldLight = 1.0F;
        lastFrameNs = 0L;
        screenReady = false;
        camera.updateActive(false);
        overlay.clear();
        overlay.active = false;
        remoteTops.clear();
        updateEssentials(false);
        VrBridge.setForcePhoneOpen(false);
        VrBridge.setVrSessionActive(false);
        sessionActive = false;
        clearBindings();
    }

    private void onFullyStowed() {
        awake = false;
        repositionMode = false;
        repositionDragActive = false;
        screenReady = false;
        overlay.active = false;
        overlay.pointerVisible = false;
        overlay.pointerDown = false;
        directEdge.reset();
        directContactSource = 0;
        activeTouchSource = 0;
    }

    // ------------------------------------------------------------ control sink

    @Override
    public void summon() {
        if (!sessionActive || !PhoneVrConfig.enabled) {
            return;
        }
        if (!summoned) {
            DebugLog.log("VR", "Summon phone");
            summoned = true;
            presence = Math.max(presence, 0.01F);
            awake = true;
            lastInteractionNs = System.nanoTime();
            VrBridge.setForcePhoneOpen(true);
            updateEssentials(true);
        } else {
            awake = true;
        }
    }

    @Override
    public void putAway() {
        if (!summoned) {
            return;
        }
        DebugLog.log("VR", "Put away phone");
        PhoneUi ui = ThePhoneMod.ui();
        if (ui != null && ui.isTyping()) {
            ui.keyPressed(41, 0, 0);
        }
        releaseInteraction();
        overlay.keyboardVisible = false;
        overlay.pointerVisible = false;
        overlay.pressedKey = "";
        heldKey = null;
        summoned = false;
        awake = false;
        repositionMode = false;
        repositionDragActive = false;
        VrBridge.setForcePhoneOpen(false);
        updateEssentials(false);
    }

    @Override
    public void switchHand() {
        if (!sessionActive) {
            return;
        }
        releaseInteraction();
        PhoneVrConfig.hand = PhoneVrConfig.hand.opposite();
        DebugLog.log("VR", "Switch hand to " + PhoneVrConfig.hand);
        PhoneVrConfig.save();
        toast("Phone hand: " + (PhoneVrConfig.hand == PhoneVrConfig.HandSide.LEFT ? "LEFT" : "RIGHT"));
        if (PhoneVrConfig.haptics) {
            haptic(interactingHandType(), 0.05F);
        }
    }

    @Override
    public void toggleReposition() {
        if (!sessionActive) {
            return;
        }
        if (!summoned) {
            toast("Summon the phone first");
            return;
        }
        releaseInteraction();
        repositionMode = !repositionMode;
        DebugLog.log("VR", "Reposition mode " + (repositionMode ? "ON" : "OFF"));
        lastInteractionNs = System.nanoTime();
        toast(repositionMode ? "Reposition: drag screen (scroll = depth)" : "Reposition finished");
    }

    @Override
    public void resetPosition() {
        releaseInteraction();
        PhoneVrConfig.resetPosition();
        repositionMode = false;
        DebugLog.log("VR", "Reset phone position");
        toast("Phone position reset");
    }

    // ------------------------------------------------------------ pose

    private ControllerType holdingController() {
        return PhoneVrConfig.hand == PhoneVrConfig.HandSide.LEFT ? ControllerType.LEFT : ControllerType.RIGHT;
    }

    private ControllerType interactingController() {
        return holdingController().reversed();
    }

    HandType holdingHandType() {
        VRInputManager input = VisorAPI.client().getInputManager();
        return HandType.fromController(holdingController(), input.isLeftHanded());
    }

    private HandType interactingHandType() {
        VRInputManager input = VisorAPI.client().getInputManager();
        return HandType.fromController(interactingController(), input.isLeftHanded());
    }

    private boolean computePhoneMatrix(VRRenderPass pass, Matrix4f dest) {
        VRLocalPlayer localPlayer = VisorAPI.client().getVRLocalPlayer();
        VRPlayerPoseClient pose = localPlayer.getPoseData(PlayerPoseType.RENDER);
        VRPose cam = pose.getCameraPose(pass);
        HandType holdType = holdingHandType();
        VRPose hand = pose.getBody() != null
                ? pose.getBody().getHand(holdType).getPose()
                : pose.getGripHand(holdType);
        if (hand == null) {
            hand = pose.getGripHand(holdType);
        }
        tmpCamPos.set(cam.getPosition());
        tmpCamToView.set(cam.getRotation()).transpose();
        // Match Visor's hand pose stack: rotate the camera orientation, then translate by the
        // hand offset in world axes (the rotation applies to that offset once, not twice).
        tmpVec.set(hand.getPosition()).sub(tmpCamPos);
        tmpHandToView.set(tmpCamToView).translate(tmpVec);
        tmpRot.set(hand.getRotation()).invert().transpose();
        tmpHandToView.mul(tmpRot);
        float worldScale = pose.getWorldScale();
        if (worldScale > 0.0F) {
            tmpHandToView.scale(worldScale, worldScale, worldScale);
        }

        float slide = summonSlide();
        dest.set(tmpHandToView);
        applyGripTransform(dest, slide);
        return true;
    }

    /**
     * Rebuilds cached Tops vertex data for other VR players from their synced PhoneLink look.
     * Runs once per rendered frame before the stereo eye passes.
     */
    private void updateRemoteTops(float timeSeconds) {
        remoteTops.beginFrame(frameSeq, timeSeconds);
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            remoteTops.endFrame();
            return;
        }
        for (AbstractClientPlayer player : mc.level.players()) {
            if (player == mc.player || !player.isAlive() || player.isInvisible() || player.isSpectator()) {
                remoteTops.update(player.getUUID(), null);
                continue;
            }
            VRClientPlayer vrPlayer = VisorAPI.client().getVRPlayer(player.getUUID());
            if (!(vrPlayer instanceof VRRemotePlayer)) {
                remoteTops.update(player.getUUID(), null);
                continue;
            }
            PhoneLooks.Look look = PhoneLooks.lookFor(player.getUUID());
            if (look == null || look.topper() == null) {
                remoteTops.update(player.getUUID(), null);
                continue;
            }
            remoteTops.update(player.getUUID(), look.topper());
        }
        remoteTops.endFrame();
    }

    /** Draws Tops for all visible other VR players using their own tracked head pose. */
    private void renderRemoteTops(VRRenderPass pass) {
        if (remoteTops.isEmpty()) {
            return;
        }
        VRLocalPlayer localPlayer = VisorAPI.client().getVRLocalPlayer();
        if (localPlayer == null) {
            return;
        }
        VRPlayerPoseClient localPose = localPlayer.getPoseData(PlayerPoseType.RENDER);
        if (localPose == null) {
            return;
        }
        VRPose cam = localPose.getCameraPose(pass);
        if (cam == null) {
            return;
        }
        tmpCamPos.set(cam.getPosition());
        tmpCamToView.set(cam.getRotation()).transpose();
        for (RemoteTopperCache.Entry entry : remoteTops.entries()) {
            if (!entry.hasTopper()) {
                continue;
            }
            VRClientPlayer vrPlayer = VisorAPI.client().getVRPlayer(entry.playerId);
            if (vrPlayer == null) {
                continue;
            }
            VRPlayerPoseClient pose = vrPlayer.getPoseData(PlayerPoseType.RENDER);
            if (pose == null) {
                continue;
            }
            VRPose hmd = pose.getHmd();
            if (hmd == null) {
                continue;
            }
            tmpVec.set(hmd.getPosition()).sub(tmpCamPos);
            tmpRot.set(hmd.getRotation());
            VrPhoneMath.headToView(tmpHead, tmpCamToView, tmpVec, tmpRot, pose.getWorldScale());
            renderer.drawCosmetic(entry.vertices(), entry.length(), tmpHead, worldLight);
        }
    }

    /**
     * View-space transform for the tracked head (Tops attachment). Uses the HMD world pose so the
     * cosmetic stays on the avatar head in every VR render pass (first person, third person,
     * mirror/selfie), independent of the phone transform.
     */
    private boolean computeHeadMatrix(VRRenderPass pass, Matrix4f dest) {
        VRLocalPlayer localPlayer = VisorAPI.client().getVRLocalPlayer();
        if (localPlayer == null) {
            return false;
        }
        VRPlayerPoseClient pose = localPlayer.getPoseData(PlayerPoseType.RENDER);
        if (pose == null) {
            return false;
        }
        VRPose hmd = pose.getHmd();
        if (hmd == null) {
            return false;
        }
        VRPose cam = pose.getCameraPose(pass);
        if (cam == null) {
            return false;
        }
        tmpCamPos.set(cam.getPosition());
        tmpVec.set(hmd.getPosition()).sub(tmpCamPos);
        tmpCamToView.set(cam.getRotation()).transpose();
        tmpRot.set(hmd.getRotation());
        VrPhoneMath.headToView(dest, tmpCamToView, tmpVec, tmpRot, pose.getWorldScale());
        return true;
    }

    /** World-space phone model transform (used by the VR selfie camera mount). */
    boolean computePhoneWorldMatrix(Matrix4f dest) {
        VRLocalPlayer localPlayer = VisorAPI.client().getVRLocalPlayer();
        if (localPlayer == null) {
            return false;
        }
        VRPlayerPoseClient pose = localPlayer.getPoseData(PlayerPoseType.RENDER);
        if (pose == null) {
            return false;
        }
        HandType holdType = holdingHandType();
        VRPose hand = pose.getBody() != null
                ? pose.getBody().getHand(holdType).getPose()
                : pose.getGripHand(holdType);
        if (hand == null) {
            hand = pose.getGripHand(holdType);
        }
        if (hand == null) {
            return false;
        }
        dest.identity().translate(hand.getPosition().x(), hand.getPosition().y(), hand.getPosition().z());
        tmpRot.set(hand.getRotation()).invert().transpose();
        dest.mul(tmpRot);
        float worldScale = pose.getWorldScale();
        if (worldScale > 0.0F) {
            dest.scale(worldScale, worldScale, worldScale);
        }
        applyGripTransform(dest, summonSlide());
        return true;
    }

    private float summonSlide() {
        float p = Math.max(0.0F, Math.min(1.0F, presence));
        float ease = 1.0F - (1.0F - p) * (1.0F - p) * (1.0F - p);
        return 1.0F - ease;
    }

    private void applyGripTransform(Matrix4f dest, float slide) {
        float ease = 1.0F - slide;
        float ox = PhoneVrConfig.mirroredOffsetX();
        float oy = PhoneVrConfig.gripOffsetY - 0.075F * slide;
        float oz = PhoneVrConfig.gripOffsetZ + 0.020F * slide;
        float rx = PhoneVrConfig.gripRotX - 40.0F * slide;
        float ry = PhoneVrConfig.mirroredRotationY();
        float rz = PhoneVrConfig.mirroredRotationZ() + 12.0F * slide;
        float scale = PhoneVrConfig.scale * (0.55F + 0.45F * ease);
        dest.translate(ox, oy, oz);
        dest.rotateY((float) Math.toRadians(ry));
        dest.rotateX((float) Math.toRadians(rx));
        dest.rotateZ((float) Math.toRadians(rz));
        dest.scale(scale);
    }

    private float screenPower() {
        if (presence <= 0.001F) {
            return 0.0F;
        }
        if (summoned) {
            if (!awake) {
                return 0.0F;
            }
            return clamp01((presence - 0.30F) / 0.35F);
        }
        // Stowing: dim and switch off while the phone travels out of view.
        return clamp01((presence - 0.10F) / 0.55F);
    }

    // ------------------------------------------------------------ bindings

    private void clearBindings() {
        for (int i = 0; i < bindPrev.length; i++) {
            bindPrev[i] = false;
        }
        prevHoldingTrigger = false;
    }

    private void pollBindings(VRStateMode state, VRRenderPass pass) {
        VRInputManager input = VisorAPI.client().getInputManager();
        VRInteractionProfile profile = null;
        try {
            profile = input.getProfileManager().getActiveProfile();
        } catch (Throwable t) {
            profile = null;
        }
        if (profile != bindProfile || bindRevision != PhoneVrConfig.revision) {
            rebuildBindings(profile);
        }
        if (profile == null) {
            clearBindings();
            return;
        }
        pollShutterTrigger(profile);
        for (int i = 0; i < BIND_ACTIONS.length; i++) {
            VRActionIdentifier id = bindIds[i];
            VRActionDataButton button = id == null ? null : profile.getButton(id);
            boolean pressed = button != null && button.isPressed();
            if (pressed && !bindPrev[i]) {
                triggerBinding(i);
            }
            bindPrev[i] = pressed;
        }
    }

    private void rebuildBindings(VRInteractionProfile profile) {
        bindProfile = profile;
        bindRevision = PhoneVrConfig.revision;
        for (int i = 0; i < bindIds.length; i++) {
            bindIds[i] = null;
            bindPrev[i] = false;
        }
        if (profile == null) {
            return;
        }
        String type = profile.getType() == null ? "" : profile.getType().name();
        Collection<VRActionIdentifier> ids = profile.getButtonIds();
        String toggleId = PhoneVrConfig.resolvedBinding("toggle", type);
        for (int i = 0; i < BIND_ACTIONS.length; i++) {
            String wanted = PhoneVrConfig.resolvedBinding(BIND_ACTIONS[i], type);
            if (wanted.isEmpty()) {
                continue;
            }
            // If summon/put away share the toggle button, the toggle action owns that button.
            if (!toggleId.isEmpty() && wanted.equals(toggleId)
                    && ("summon".equals(BIND_ACTIONS[i]) || "putAway".equals(BIND_ACTIONS[i]))) {
                continue;
            }
            for (VRActionIdentifier id : ids) {
                if (id != null && wanted.equals(id.getValue())) {
                    bindIds[i] = id;
                    break;
                }
            }
        }
    }

    /**
     * Trigger on the holding hand works as the camera shutter while the camera app is open.
     * This matches the on-screen shutter button: photo mode takes a photo, video mode toggles
     * recording.
     */
    private void pollShutterTrigger(VRInteractionProfile profile) {
        VRActionDataButton trigger = profile.getTriggerButton(holdingController());
        boolean pressed = trigger != null && trigger.isPressed();
        boolean edge = pressed && !prevHoldingTrigger;
        prevHoldingTrigger = pressed;
        if (!edge || !summoned || !awake || presence <= 0.3F
                || McVersionClientUtils.screen() != null) {
            return;
        }
        PhoneUi ui = ThePhoneMod.ui();
        if (ui == null || !ui.inCameraApp()) {
            return;
        }
        lastInteractionNs = System.nanoTime();
        if (ui.cameraVideoOn()) {
            DebugLog.log("VR", "Shutter trigger: toggle recording");
            ui.toggleRecording();
        } else {
            DebugLog.log("VR", "Shutter trigger: take photo");
            Capture.takePhoto();
        }
        if (PhoneVrConfig.haptics) {
            haptic(holdingHandType(), 0.035F);
        }
    }

    private void triggerBinding(int index) {
        if (index >= 0 && index < BIND_ACTIONS.length) {
            DebugLog.log("VR", "Binding trigger: " + BIND_ACTIONS[index]);
        }
        switch (index) {
            case 0 -> summon();
            case 1 -> putAway();
            case 2 -> switchHand();
            case 3 -> toggleReposition();
            case 4 -> resetPosition();
            case 5 -> togglePhone();
            default -> {
            }
        }
    }

    /** Opens the phone if it is closed, otherwise puts it away. */
    private void togglePhone() {
        if (!summoned) {
            summon();
        } else {
            putAway();
        }
    }

    // ------------------------------------------------------------ interaction

    private void processInteraction(VRRenderPass pass, Matrix4f phoneToView) {
        Minecraft mc = Minecraft.getInstance();
        VRLocalPlayer localPlayer = VisorAPI.client().getVRLocalPlayer();
        VRInputManager input = VisorAPI.client().getInputManager();
        VRPlayerPoseClient pose = localPlayer.getPoseData(PlayerPoseType.RENDER);
        VRCursorHandler cursor = VisorAPI.client().getGuiManager().getCursorHandler();
        PhoneUi ui = ThePhoneMod.ui();

        overlay.active = true;
        boolean typing = ui != null && ui.isTyping();
        if (typing != overlay.keyboardVisible) {
            overlay.keyboardVisible = typing;
            if (!typing) {
                overlay.symbols = false;
                overlay.caps = false;
                overlay.pressedKey = "";
                heldKey = null;
            }
        }
        overlay.symbols = overlay.symbols && typing;
        overlay.caps = overlay.caps && typing;

        if (ui == null || McVersionClientUtils.screen() != null || !awake) {
            releaseInteraction();
            overlay.pointerVisible = false;
            prevTriggerDown = false;
            return;
        }

        VRInteractionProfile profile = null;
        try {
            profile = input.getProfileManager().getActiveProfile();
        } catch (Throwable ignored) {
        }
        ControllerType interactController = interactingController();
        HandType interactType = interactingHandType();
        boolean triggerDown = false;
        if (profile != null) {
            VRActionDataButton trigger = profile.getTriggerButton(interactController);
            triggerDown = trigger != null && trigger.isPressed();
        }

        VRPose cam = pose.getCameraPose(pass);
        tmpCamPos.set(cam.getPosition());
        tmpCamToView.set(cam.getRotation()).transpose();

        PhoneVrConfig.InteractionMode mode = PhoneVrConfig.interactionMode;
        boolean allowDirect = PhoneVrConfig.directInteraction
                && mode != PhoneVrConfig.InteractionMode.CONTROLLER_RAY;
        boolean allowRay = PhoneVrConfig.rayInteraction
                && mode != PhoneVrConfig.InteractionMode.DIRECT_TOUCH;

        boolean have = false;
        float nx = 0.0F;
        float ny = 0.0F;
        boolean rawDown = false;
        boolean pressEdge = false;
        boolean directPointer = false;
        int pointerSrc = 0;
        HandType pointerHand = interactType;

        // Direct physical touch is preferred: real index fingertip, or a controller forward tip
        // when no hand skeleton is available. The holding hand is excluded unless enabled.
        if (allowDirect) {
            HandType holdType = holdingHandType();
            boolean allowHold = PhoneVrConfig.touchWithHoldingHand && holdType != interactType;
            RawHands rawHands = localPlayer.getRawHands();
            int primaryState = sampleDirectHand(interactController, interactType, pose, rawHands,
                    phoneToView, profile, directEdge.isDown() && directContactSource == 1, touchOut);
            int holdState = allowHold
                    ? sampleDirectHand(holdingController(), holdType, pose, rawHands, phoneToView,
                            profile, directEdge.isDown() && directContactSource == 2, altTouchOut)
                    : 0;
            int chosen = 0;
            if (primaryState == 2 && holdState == 2) {
                chosen = directContactSource == 2 ? 2 : 1;
            } else if (primaryState == 2) {
                chosen = 1;
            } else if (holdState == 2) {
                chosen = 2;
            }
            if (chosen != 0) {
                float[] src = chosen == 1 ? touchOut : altTouchOut;
                nx = src[0];
                ny = src[1];
                rawDown = true;
                directPointer = true;
                pointerSrc = chosen;
                pointerHand = chosen == 1 ? interactType : holdType;
                have = true;
                if (directEdge.isDown() && directContactSource != chosen) {
                    // The other hand started a new contact; end the old touch first.
                    finishUiTouch(false);
                    heldKey = null;
                    overlay.pressedKey = "";
                    directEdge.reset();
                }
                pressEdge = directEdge.update(true);
                directContactSource = chosen;
                activeTouchSource = chosen;
            } else {
                directEdge.update(false);
                directContactSource = 0;
                int hoverSrc = primaryState == 1 ? 1 : (holdState == 1 ? 2 : 0);
                if (hoverSrc != 0) {
                    float[] src = hoverSrc == 1 ? touchOut : altTouchOut;
                    nx = src[0];
                    ny = src[1];
                    have = true;
                    directPointer = true;
                    pointerSrc = hoverSrc;
                    pointerHand = hoverSrc == 1 ? interactType : holdType;
                }
            }
        } else {
            directEdge.reset();
            directContactSource = 0;
        }

        // Controller ray: the only mode in Controller Ray, and a fallback in Hybrid when the direct
        // hand is not near the screen.
        if (allowRay && !have) {
            VRPose aim = pose.getHand(interactType);
            if (aim != null) {
                tmpVec.set(aim.getPosition()).sub(tmpCamPos);
                tmpCamToView.transformPosition(tmpVec);
                tmpRayOrigin.set(tmpVec);
                tmpRayDir.set(aim.getDirection());
                tmpCamToView.transformDirection(tmpRayDir);
                if (tmpRayDir.lengthSquared() > 1.0e-8F) {
                    tmpRayDir.normalize();
                    if (VrPhoneMath.intersectScreen(phoneToView, tmpRayOrigin, tmpRayDir,
                            tmpInv, tmpLocal, tmpVec2, hitOut)
                            && hitOut[2] <= MAX_RAY_DISTANCE) {
                        float sensitivity = Math.max(0.1F, PhoneVrConfig.sensitivity);
                        nx = Math.max(-1.0F, Math.min(1.0F, hitOut[0] * sensitivity));
                        ny = Math.max(-1.0F, Math.min(1.0F, hitOut[1] * sensitivity));
                        rawDown = triggerDown;
                        pressEdge = triggerDown && !prevTriggerDown;
                        have = true;
                        directPointer = false;
                        pointerSrc = 3;
                        pointerHand = interactType;
                    }
                }
            }
        }
        prevTriggerDown = triggerDown;

        boolean pointerAllowed = presence > 0.35F && have;
        // Give Visor overlays a chance to release focus first: if another overlay currently has
        // focus on the touching hand, clear it and skip touch for this frame so the press
        // cannot activate both the overlay and the phone.
        if (pointerAllowed && cursor.isHandFocused(pointerHand, false)) {
            cursor.clearFocus(pointerHand);
            pointerAllowed = false;
        }
        if (!pointerAllowed) {
            finishUiTouch(false);
            if (heldKey != null) {
                heldKey = null;
                overlay.pressedKey = "";
            }
            overlay.pointerVisible = false;
            overlay.pointerDown = false;
            directEdge.reset();
            directContactSource = 0;
            activeTouchSource = 0;
            scrollCooldown = Math.max(0.0F, scrollCooldown - 0.016F);
            return;
        }

        // The phone display is the focused element for this hand; keep Visor overlays unfocused.
        cursor.clearFocus(pointerHand);
        overlay.pointerVisible = true;
        overlay.pointerNx = nx;
        overlay.pointerNy = ny;
        overlay.pointerDown = rawDown;
        overlay.pointerDirect = directPointer;

        if (uiTouchActive && activeTouchSource != pointerSrc) {
            finishUiTouch(false);
        }
        if (heldKey != null && activeTouchSource != pointerSrc) {
            heldKey = null;
            overlay.pressedKey = "";
        }

        float sx = (nx + 1.0F) * 0.5F;
        float topY = (1.0F - ny) * 0.5F;
        boolean inKeyboard = typing && topY >= PhoneVrKeyboard.PANEL_TOP;

        // Release handling for the virtual keyboard.
        if (heldKey != null && !rawDown) {
            heldKey = null;
            overlay.pressedKey = "";
        }

        if (uiTouchActive) {
            // Continue an in-progress PhoneLink touch/drag while contact holds.
            if (rawDown) {
                float px = VrPhoneMath.uiX(nx, uiW);
                float py = VrPhoneMath.uiY(ny, uiH);
                if (Math.abs(px - lastUiPX) > 0.3F || Math.abs(py - lastUiPY) > 0.3F) {
                    DebugLog.log("VR-TOUCH", "drag x=" + px + " y=" + py);
                    ui.mouseDragged(px, py, 0);
                    lastUiPX = px;
                    lastUiPY = py;
                    lastInteractionNs = System.nanoTime();
                }
            } else {
                finishUiTouch(true);
            }
        } else if (repositionMode) {
            handleRepositionDrag(rawDown && have, nx, ny, input, interactType);
        } else if (heldKey != null) {
            // Key repeat (backspace only).
            if (rawDown) {
                if (inKeyboard) {
                    Key under = PhoneVrKeyboard.hit(overlay.symbols, sx, topY);
                    if (under != heldKey) {
                        heldKey = null;
                        overlay.pressedKey = "";
                    } else if (heldKey.action == PhoneVrKeyboard.ACTION_BACKSPACE) {
                        backspaceRepeatTimer -= 0.016F;
                        if (backspaceRepeatTimer <= 0.0F) {
                            backspaceRepeatTimer = 0.07F;
                            executeKey(heldKey, ui, true, pointerHand);
                        }
                    }
                } else {
                    heldKey = null;
                    overlay.pressedKey = "";
                }
            }
        } else if (rawDown && pressEdge) {
            lastInteractionNs = System.nanoTime();
            activeTouchSource = pointerSrc;
            if (inKeyboard) {
                Key key = PhoneVrKeyboard.hit(overlay.symbols, sx, topY);
                if (key != null) {
                    heldKey = key;
                    overlay.pressedKey = key.id;
                    backspaceRepeatTimer = 0.45F;
                    overlay.triggerPulse(nx, ny);
                    executeKey(key, ui, false, pointerHand);
                }
            } else {
                touchStartUiX = VrPhoneMath.uiX(nx, uiW);
                touchStartUiY = VrPhoneMath.uiY(ny, uiH);
                touchStartInKeyboard = false;
                lastUiPX = touchStartUiX;
                lastUiPY = touchStartUiY;
                DebugLog.log("VR-TOUCH", "press x=" + lastUiPX + " y=" + lastUiPY + " source=" + pointerSrc);
                ui.mouseClicked(lastUiPX, lastUiPY, 0);
                uiTouchActive = true;
                overlay.triggerPulse(nx, ny);
                haptic(pointerHand, 0.035F);
            }
        }
        if (!uiTouchActive && heldKey == null) {
            activeTouchSource = 0;
        }

        // Thumbstick scrolling while pointing at the display.
        if (heldKey == null && !repositionMode && !uiTouchActive) {
            VRActionVec2 scroll = input.getActionScrollMouse(interactType);
            if (scroll != null && scroll.isActive() && scrollCooldown <= 0.0F) {
                float y = scroll.getState().y;
                if (Math.abs(y) > 0.65F) {
                    double amount = y > 0.0F ? 1.0 : -1.0;
                    DebugLog.log("VR-TOUCH", "scroll amount=" + amount);
                    ui.mouseScrolled(amount);
                    scrollCooldown = 0.08F;
                    lastInteractionNs = System.nanoTime();
                }
            }
        }
        if (scrollCooldown > 0.0F) {
            scrollCooldown = Math.max(0.0F, scrollCooldown - 0.016F);
        }
    }

    /**
     * Samples one direct-touch hand. Returns 2 for contact, 1 for hover near the screen and 0 for
     * nothing. Uses the tracked index fingertip when Visor reports a real hand skeleton; otherwise
     * emulates a fingertip from the tracked controller's forward touch point. Never uses a ray.
     */
    private int sampleDirectHand(ControllerType controller, HandType handType, VRPlayerPoseClient pose,
                                 RawHands rawHands, Matrix4f phoneToView, VRInteractionProfile profile,
                                 boolean held, float[] out) {
        if (pose == null) {
            return 0;
        }
        RawHand rawHand = rawHands == null ? null : rawHands.getHand(controller);
        float radius;
        if (PhoneVrConfig.handTracking && rawHands != null && rawHands.isTracking()
                && rawHand != null && rawHand.isTracking()
                && rawHand.getDataSource() == VRHandDataSource.HAND) {
            RawHandJoint rawJoint = rawHand.getJoint(VRHandJointType.INDEX_TIP);
            if (rawJoint == null || !rawJoint.isTracking()) {
                return 0;
            }
            VRPoseHands hands = pose.getHands();
            if (hands == null || !hands.isActive()) {
                return 0;
            }
            VRPoseHand tracked = hands.getHand(controller);
            if (tracked == null || !tracked.isActive()) {
                return 0;
            }
            VRPose tip = tracked.getJoint(VRHandJointType.INDEX_TIP);
            if (tip == null) {
                return 0;
            }
            tmpVec.set(tip.getPosition()).sub(tmpCamPos);
            tmpCamToView.transformPosition(tmpVec);
            float r = rawJoint.getRadius();
            radius = Float.isFinite(r) && r > 0.002F && r < 0.03F
                    ? r : PhoneVrTouch.DEFAULT_FINGER_RADIUS;
        } else {
            if (profile == null) {
                return 0;
            }
            // Losing controller tracking must not leave a stale contact point on the screen.
            if (rawHands != null && rawHand != null && !rawHand.isTracking()) {
                return 0;
            }
            VRPose aim = pose.getHand(handType);
            if (aim == null) {
                return 0;
            }
            Vector3fc position = aim.getPosition();
            Vector3fc direction = aim.getDirection();
            if (position == null || direction == null) {
                return 0;
            }
            if (!Float.isFinite(position.x()) || !Float.isFinite(position.y()) || !Float.isFinite(position.z())
                    || !Float.isFinite(direction.x()) || !Float.isFinite(direction.y()) || !Float.isFinite(direction.z())) {
                return 0;
            }
            if (direction.lengthSquared() < 0.25F) {
                return 0;
            }
            tmpVec2.set(position).sub(tmpCamPos);
            tmpCamToView.transformPosition(tmpVec2);
            tmpTipDir.set(direction);
            tmpCamToView.transformDirection(tmpTipDir);
            PhoneVrTouch.tipPoint(tmpVec2, tmpTipDir, PhoneVrTouch.CONTROLLER_TIP_OFFSET, tmpVec);
            radius = PhoneVrTouch.CONTROLLER_TIP_RADIUS;
        }
        if (PhoneVrTouch.contact(phoneToView, tmpVec, radius, held, touchInv, touchLocal, out)) {
            return 2;
        }
        if (PhoneVrTouch.hover(phoneToView, tmpVec, radius, touchInv, touchLocal, hoverOut)) {
            out[0] = hoverOut[0];
            out[1] = hoverOut[1];
            return 1;
        }
        return 0;
    }

    private void handleRepositionDrag(boolean down, float nx, float ny,
                                      VRInputManager input, HandType interactType) {
        scrollCooldown = Math.max(0.0F, scrollCooldown - 0.016F);
        if (down) {
            if (!repositionDragActive) {
                DebugLog.log("VR", "Reposition drag started");
                repositionDragActive = true;
                lastRepositionNx = nx;
                lastRepositionNy = ny;
            } else {
                float dx = nx - lastRepositionNx;
                float dy = ny - lastRepositionNy;
                float sign = PhoneVrConfig.hand == PhoneVrConfig.HandSide.LEFT ? 1.0F : -1.0F;
                PhoneVrConfig.gripOffsetX = clamp(PhoneVrConfig.gripOffsetX + dx * 0.03F * sign, -0.25F, 0.25F);
                PhoneVrConfig.gripOffsetY = clamp(PhoneVrConfig.gripOffsetY + dy * 0.03F, -0.25F, 0.25F);
                lastRepositionNx = nx;
                lastRepositionNy = ny;
                lastInteractionNs = System.nanoTime();
            }
            VRActionVec2 scroll = input.getActionScrollMouse(interactType);
            if (scroll != null && scroll.isActive() && scrollCooldown <= 0.0F
                    && Math.abs(scroll.getState().y) > 0.5F) {
                PhoneVrConfig.gripOffsetZ = clamp(PhoneVrConfig.gripOffsetZ
                        + Math.signum(scroll.getState().y) * 0.004F, -0.25F, 0.25F);
                PhoneVrConfig.save();
                scrollCooldown = 0.12F;
                lastInteractionNs = System.nanoTime();
            }
        } else if (repositionDragActive) {
            repositionDragActive = false;
            DebugLog.log("VR", "Reposition drag ended: offset=" + PhoneVrConfig.gripOffsetX
                    + "," + PhoneVrConfig.gripOffsetY + "," + PhoneVrConfig.gripOffsetZ);
            PhoneVrConfig.save();
            toast("Phone reposition saved");
        }
    }

    private void finishUiTouch(boolean gestureEnded) {
        if (!uiTouchActive) {
            return;
        }
        PhoneUi ui = ThePhoneMod.ui();
        boolean handled = false;
        if (ui != null) {
            handled = ui.mouseReleased(lastUiPX, lastUiPY, 0);
        }
        DebugLog.log("VR-TOUCH", "release x=" + lastUiPX + " y=" + lastUiPY + " handled=" + handled);
        uiTouchActive = false;
        // Direct-touch swipe fallback for long lists: the host UI handles its own page swipes on
        // release; if it did not consume a clear vertical drag, convert it to wheel scrolling.
        if (gestureEnded && !handled && ui != null && !repositionMode && !touchStartInKeyboard
                && uiW > 0 && uiH > 0) {
            float dx = lastUiPX - touchStartUiX;
            float dy = lastUiPY - touchStartUiY;
            float minTravel = Math.max(16.0F, uiH * 0.05F);
            if (Math.abs(dy) > minTravel && Math.abs(dy) > Math.abs(dx) * 1.5F) {
                int notches = Math.max(1, Math.min(8,
                        Math.round(Math.abs(dy) / Math.max(8.0F, uiH * 0.08F))));
                double amount = dy > 0.0F ? 1.0 : -1.0;
                for (int i = 0; i < notches; i++) {
                    ui.mouseScrolled(amount);
                }
                lastInteractionNs = System.nanoTime();
            }
        }
        activeTouchSource = 0;
    }

    private void executeKey(Key key, PhoneUi ui, boolean repeat, HandType hand) {
        DebugLog.log("VR-KEY", "key=" + key.id + " action=" + key.action + " repeat=" + repeat);
        lastInteractionNs = System.nanoTime();
        switch (key.action) {
            case PhoneVrKeyboard.ACTION_CHAR -> ui.charTyped(
                    String.valueOf(PhoneVrKeyboard.character(key, overlay.caps)));
            case PhoneVrKeyboard.ACTION_SPACE -> ui.charTyped(" ");
            case PhoneVrKeyboard.ACTION_BACKSPACE -> ui.keyPressed(42, 0, 0);
            case PhoneVrKeyboard.ACTION_ENTER -> ui.keyPressed(40, 0, 0);
            case PhoneVrKeyboard.ACTION_HIDE -> ui.keyPressed(41, 0, 0);
            case PhoneVrKeyboard.ACTION_CAPS -> {
                overlay.caps = !overlay.caps;
                heldKey = null;
                overlay.pressedKey = "";
            }
            case PhoneVrKeyboard.ACTION_LAYER -> {
                overlay.symbols = !overlay.symbols;
                heldKey = null;
                overlay.pressedKey = "";
            }
            default -> {
            }
        }
        if (!repeat) {
            haptic(hand, 0.025F);
        }
    }

    private void releaseInteraction() {
        if (uiTouchActive) {
            finishUiTouch(false);
        }
        heldKey = null;
        overlay.pressedKey = "";
        overlay.pointerDown = false;
        overlay.pointerDirect = false;
        overlay.touchPulse = 0.0F;
        repositionDragActive = false;
        prevTriggerDown = false;
        prevHoldingTrigger = false;
        directEdge.reset();
        directContactSource = 0;
        activeTouchSource = 0;
    }

    private void haptic(HandType hand, float seconds) {
        if (!PhoneVrConfig.haptics) {
            return;
        }
        float strength = Math.max(0.0F, Math.min(1.0F, PhoneVrConfig.hapticStrength));
        if (strength <= 0.01F) {
            return;
        }
        try {
            VisorAPI.client().getInputManager().triggerHapticPulse(hand, 160.0F, strength, seconds);
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------ screen texture

    private void refreshUiSize() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getWindow() == null) {
            return;
        }
        int h = mc.getWindow().getGuiScaledHeight();
        if (h != lastGuiHeight || uiW <= 0 || uiH <= 0) {
            lastGuiHeight = h;
            int[] size = PhoneUi.phoneSize(h);
            uiW = size != null && size.length >= 2 ? size[0] : 0;
            uiH = size != null && size.length >= 2 ? size[1] : 0;
        }
    }

    private void refreshScreenTexture() {
        if (uiW <= 0 || uiH <= 0 || !awake) {
            screenReady = false;
            return;
        }
        PhoneUi ui = ThePhoneMod.ui();
        if (ui == null) {
            screenReady = false;
            return;
        }
        try {
            Compat.renderPhoneScreen(uiW, uiH, screenConsumer);
            screenReady = PhoneScreenTexture.ready();
            if (screenReady) {
                RenderTarget target = PhoneScreenTexture.target();
                if (target != null && target.width > 0 && target.height > 0) {
                    // The extension scales the UI into the full 1:2 target, so the texture UVs
                    // cover the whole display in both VR eyes and flat mode.
                    u1 = 1.0F;
                    v1 = 1.0F;
                }
            }
        } catch (Throwable t) {
            screenReady = false;
        }
    }

    // ------------------------------------------------------------ VisorEssentials compatibility

    private void updateEssentials(boolean hold) {
        if (!FabricLoader.getInstance().isModLoaded("visor_essentials")) {
            return;
        }
        boolean wantSuspend = hold && PhoneVrConfig.suspendOffhandInventory;
        if (wantSuspend) {
            if (essSuspended) {
                return;
            }
            try {
                VROverlay inv = VisorAPI.client().getGuiManager().getOverlayManager().getOverlay("inventory");
                if (inv != null) {
                    essOverlay = inv;
                    if (inv.isEnabled()) {
                        inv.setEnabled(false);
                        essSuspended = true;
                    }
                    VRCursorHandler cursor = VisorAPI.client().getGuiManager().getCursorHandler();
                    cursor.clearFocus(HandType.MAIN);
                    cursor.clearFocus(HandType.OFFHAND);
                }
            } catch (Throwable t) {
                if (!essWarned) {
                    essWarned = true;
                    LOG.warn("VisorEssentials inventory suspension unavailable: {}", t.toString());
                }
            }
        } else {
            restoreEssentials();
        }
    }

    private void restoreEssentials() {
        if (!essSuspended) {
            essOverlay = null;
            return;
        }
        try {
            if (essOverlay != null) {
                essOverlay.setEnabled(true);
            }
        } catch (Throwable t) {
            if (!essWarned) {
                essWarned = true;
                LOG.warn("Could not restore VisorEssentials inventory overlay: {}", t.toString());
            }
        }
        essOverlay = null;
        essSuspended = false;
    }

    // ------------------------------------------------------------ helpers

    private void toast(String message) {
        PhoneUi ui = ThePhoneMod.ui();
        if (ui != null) {
            ui.toast(message);
        }
    }

    private static float clamp01(float v) {
        return Math.max(0.0F, Math.min(1.0F, v));
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}
