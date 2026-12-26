package dev.phonelink.autoplay.vr;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.Window;
import dev.thephonemod.ThePhoneMod;
import dev.phonelink.autoplay.summon.SummonAnimator;
import dev.phonelink.autoplay.summon.SummonPose;
import dev.phonelink.autoplay.summon.SummonTransform;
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
    private static final String[] BIND_ACTIONS = {"summon", "putAway", "switchHand", "reset", "toggle"};
    private static final float MAX_RAY_DISTANCE = 2.5F;

    private final PhoneVrRenderer renderer = new PhoneVrRenderer();
    private final PhoneVrOverlay overlay = new PhoneVrOverlay();
    private final PhoneVrCamera camera = new PhoneVrCamera(this);
    private final PhoneCosmetics cosmetics = new PhoneCosmetics();
    private final RemoteTopperCache remoteTops = new RemoteTopperCache();
    private long frameSeq;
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
    private final float[] hitOut = new float[6];

    // Lifecycle / animation state.
    private boolean sessionActive;
    private final SummonAnimator anim = new SummonAnimator();
    private final SummonPose pose = new SummonPose();
    private final Matrix4f lastHandToView = new Matrix4f();
    private boolean haveLastHand;
    private final Vector3f lastWorldPos = new Vector3f();
    private final Matrix4f lastWorldRot = new Matrix4f();
    private boolean haveLastWorld;
    private boolean wasVisible;
    private boolean awake;
    private float presence;
    private float dimFactor = 1.0F;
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
    private Key heldKey;
    private float backspaceRepeatTimer;
    private float scrollCooldown;
    private boolean prevRawDown;
    private boolean prevTriggerDown;
    private boolean prevHoldingTrigger;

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

        // Advance the summon / put-away state machine. Progress pauses when Visor is not
        // focused or the holding controller pose is unavailable, so it never uses a stale pose.
        boolean focused = state.isFocused();
        boolean trackingOk = focused && hasHoldingPose();
        anim.update(dt, focused, trackingOk);
        anim.sample(pose);
        presence = SummonAnimator.visibility(anim.state(), pose);
        boolean visible = anim.isVisible();
        awake = visible;
        boolean held = anim.isHeld();

        boolean idle = held && PhoneVrConfig.autoDimSeconds > 0 && focused
                && (now - lastInteractionNs) > PhoneVrConfig.autoDimSeconds * 1_000_000_000L;
        float dimTarget = idle ? 0.35F : 1.0F;
        dimFactor += (dimTarget - dimFactor) * Math.min(1.0F, dt * 3.0F);

        VrBridge.setForcePhoneOpen(visible);

        PhoneUi cameraUi = ThePhoneMod.ui();
        boolean cameraPreview = held && awake && presence > 0.3F
                && cameraUi != null && cameraUi.inCameraApp();
        camera.updateActive(cameraPreview);

        // Render the phone display texture once per frame, outside the stereo eye passes.
        // Rendering it inside the left-eye pass changes the GL/render target state and makes the
        // phone disappear from the left eye.
        if (presence > 0.001F && awake && pose.screen > 0.005F) {
            refreshUiSize();
            refreshScreenTexture();
        } else {
            screenReady = false;
        }

        if (visible) {
            wasVisible = true;
            updateEssentials(true);
        } else {
            updateEssentials(false);
            if (wasVisible) {
                wasVisible = false;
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
        if (!anim.isVisible()) {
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
        if (event.getStage() != RenderPipelineStage.AFTER_TRANSLUCENT) {
            return;
        }
        if (!event.getRenderPhase().isVRWorld() || !sessionActive) {
            return;
        }
        VRStateMode state = VisorAPI.clientState().stateMode();
        boolean updater = event.getRenderPass() == VRRenderPass.worldUpdater();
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
            return;
        }

        // Tops (head cosmetics) are worn on the tracked avatar head and show in the VR world
        // even while the phone is stowed. The clean rear camera pass hides the player's own
        // cosmetics; the selfie pass keeps them so the avatar in the photo wears them.
        boolean cameraPass = VrBridge.isVrCameraPassActive();
        if (cosmetics.hasTopper() && (!cameraPass || VrBridge.isVrSelfiePassRenderActive())) {
            if (computeHeadMatrix(event.getRenderPass(), tmpHead)) {
                renderer.drawCosmetic(cosmetics.topperVertices(), cosmetics.topperLength(), tmpHead);
            }
        }
        renderRemoteTops(event.getRenderPass());

        if (presence <= 0.001F) {
            overlay.active = false;
            overlay.pointerVisible = false;
            return;
        }
        if (updater) {
            overlay.active = true;
        }

        // The clean camera pass must not include the 3D phone model (or its case and charm).
        if (cameraPass) {
            return;
        }

        if (!computePhoneMatrix(event.getRenderPass(), tmpPhone)) {
            return;
        }
        if (updater) {
            // Touch interaction is enabled only while the phone is fully held. During playback
            // and put-away the pointer and keyboard are released safely.
            if (state.isFocused() && anim.isHeld()) {
                processInteraction(event.getRenderPass(), tmpPhone);
            } else {
                releaseInteraction();
                overlay.keyboardVisible = false;
                overlay.pointerVisible = false;
                heldKey = null;
                overlay.pressedKey = "";
            }
        }

        float power = screenPower();
        float brightness = PhoneVrConfig.brightness * dimFactor;
        float alpha = clamp01(pose.alpha);
        float effect = clamp01(pose.effect);
        // An equipped PhoneLink Style case replaces the local fallback case shell.
        PhoneVrConfig.CaseStyle fallbackCase = cosmetics.hasCase()
                ? PhoneVrConfig.CaseStyle.NONE : PhoneVrConfig.caseStyle;
        PhoneModel.Baked model = PhoneModel.get(PhoneVrConfig.appearance, fallbackCase);
        renderer.render(tmpPhone, model, power, brightness, screenReady, u1, v1,
                cosmetics.hasCase() ? cosmetics.caseVertices() : null, cosmetics.caseLength(),
                alpha, effect);
        if (cosmetics.hasCharm()) {
            renderer.drawCosmetic(cosmetics.charmVertices(), cosmetics.charmLength(), tmpPhone, alpha);
        }
    }

    private void shutdown() {
        releaseInteraction();
        if (!anim.isVisible() && presence <= 0.0F && !sessionActive) {
            return;
        }
        PhoneUi ui = ThePhoneMod.ui();
        if (ui != null && ui.isTyping()) {
            ui.keyPressed(41, 0, 0);
        }
        anim.forceStowed();
        pose.reset();
        pose.alpha = 0.0F;
        pose.screen = 0.0F;
        wasVisible = false;
        haveLastHand = false;
        haveLastWorld = false;
        awake = false;
        presence = 0.0F;
        repositionMode = false;
        dimFactor = 1.0F;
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
        presence = 0.0F;
        anim.forceStowed();
        pose.reset();
        pose.alpha = 0.0F;
        pose.screen = 0.0F;
        releaseInteraction();
        repositionMode = false;
        repositionDragActive = false;
        screenReady = false;
        overlay.active = false;
        overlay.keyboardVisible = false;
        overlay.pointerVisible = false;
        overlay.pressedKey = "";
        VrBridge.setForcePhoneOpen(false);
        updateEssentials(false);
    }

    // ------------------------------------------------------------ control sink

    @Override
    public void summon() {
        if (!sessionActive) {
            return;
        }
        if (anim.requestSummon()) {
            // Start the selected summon animation from the stowed pose.
            awake = true;
            lastInteractionNs = System.nanoTime();
            anim.sample(pose);
            presence = SummonAnimator.visibility(anim.state(), pose);
            VrBridge.setForcePhoneOpen(true);
            updateEssentials(true);
            if (PhoneVrConfig.haptics) {
                haptic(holdingHandType(), 0.03F);
            }
            if (anim.state() == SummonAnimator.State.STOWED) {
                onFullyStowed();
            }
        } else if (anim.isVisible()) {
            // Duplicate summon press: keep the phone awake, do not restart the animation.
            awake = true;
            lastInteractionNs = System.nanoTime();
        }
    }

    @Override
    public void putAway() {
        if (anim.state() == SummonAnimator.State.STOWED) {
            return;
        }
        if (!anim.requestPutAway()) {
            return;
        }
        // Stop touch interaction safely at the start of the put-away animation.
        PhoneUi ui = ThePhoneMod.ui();
        if (ui != null && ui.isTyping()) {
            ui.keyPressed(41, 0, 0);
        }
        releaseInteraction();
        overlay.keyboardVisible = false;
        overlay.pointerVisible = false;
        overlay.pressedKey = "";
        heldKey = null;
        repositionMode = false;
        repositionDragActive = false;
        anim.sample(pose);
        presence = SummonAnimator.visibility(anim.state(), pose);
        if (anim.state() == SummonAnimator.State.STOWED) {
            // Instant put-away finishes at once.
            onFullyStowed();
        }
    }

    @Override
    public void switchHand() {
        if (!sessionActive) {
            return;
        }
        releaseInteraction();
        PhoneVrConfig.hand = PhoneVrConfig.hand.opposite();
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
        if (!anim.isHeld()) {
            toast("Summon the phone first");
            return;
        }
        releaseInteraction();
        repositionMode = !repositionMode;
        lastInteractionNs = System.nanoTime();
        toast(repositionMode ? "Reposition: drag screen (scroll = depth)" : "Reposition finished");
    }

    @Override
    public void resetPosition() {
        releaseInteraction();
        PhoneVrConfig.resetPosition();
        repositionMode = false;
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
        if (localPlayer == null) {
            return false;
        }
        VRPlayerPoseClient poseData = localPlayer.getPoseData(PlayerPoseType.RENDER);
        if (poseData == null) {
            return false;
        }
        VRPose cam = poseData.getCameraPose(pass);
        if (cam == null) {
            return false;
        }
        HandType holdType = holdingHandType();
        VRPose hand = poseData.getBody() != null
                ? poseData.getBody().getHand(holdType).getPose()
                : poseData.getGripHand(holdType);
        if (hand == null) {
            hand = poseData.getGripHand(holdType);
        }
        if (hand == null || hand.getPosition() == null || hand.getRotation() == null) {
            // Controller tracking unavailable: keep the last tracked hand pose so the phone
            // stays attached to where the hand was, instead of jumping to an old origin.
            if (!haveLastHand) {
                return false;
            }
            dest.set(lastHandToView);
            applyGripTransform(dest);
            return true;
        }
        tmpCamPos.set(cam.getPosition());
        tmpCamToView.set(cam.getRotation()).transpose();
        // Match Visor's hand pose stack: rotate the camera orientation, then translate by the
        // hand offset in world axes (the rotation applies to that offset once, not twice).
        tmpVec.set(hand.getPosition()).sub(tmpCamPos);
        tmpHandToView.set(tmpCamToView).translate(tmpVec);
        tmpRot.set(hand.getRotation()).invert().transpose();
        tmpHandToView.mul(tmpRot);
        float worldScale = poseData.getWorldScale();
        if (worldScale > 0.0F) {
            tmpHandToView.scale(worldScale, worldScale, worldScale);
        }
        lastHandToView.set(tmpHandToView);
        haveLastHand = true;

        dest.set(tmpHandToView);
        applyGripTransform(dest);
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
            renderer.drawCosmetic(entry.vertices(), entry.length(), tmpHead);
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
        if (hand == null || hand.getPosition() == null || hand.getRotation() == null) {
            if (!haveLastWorld) {
                return false;
            }
            dest.identity().translate(lastWorldPos.x(), lastWorldPos.y(), lastWorldPos.z());
            dest.mul(lastWorldRot);
            tmpRot.identity().scale(pose.getWorldScale() > 0.0F ? pose.getWorldScale() : 1.0F);
            dest.mul(tmpRot);
            applyGripTransform(dest);
            return true;
        }
        dest.identity().translate(hand.getPosition().x(), hand.getPosition().y(), hand.getPosition().z());
        tmpRot.set(hand.getRotation()).invert().transpose();
        dest.mul(tmpRot);
        lastWorldPos.set(hand.getPosition());
        lastWorldRot.set(tmpRot);
        haveLastWorld = true;
        float worldScale = pose.getWorldScale();
        if (worldScale > 0.0F) {
            dest.scale(worldScale, worldScale, worldScale);
        }
        applyGripTransform(dest);
        return true;
    }

    /** Applies the current animation pose to the real phone transform. */
    private void applyGripTransform(Matrix4f dest) {
        SummonTransform.apply(dest, pose,
                PhoneVrConfig.gripOffsetX, PhoneVrConfig.gripOffsetY, PhoneVrConfig.gripOffsetZ,
                PhoneVrConfig.gripRotX, PhoneVrConfig.gripRotY, PhoneVrConfig.gripRotZ,
                PhoneVrConfig.scale, PhoneVrConfig.hand == PhoneVrConfig.HandSide.LEFT);
    }

    /** True when the holding controller (or tracked hand) currently reports a valid pose. */
    private boolean hasHoldingPose() {
        try {
            VRLocalPlayer localPlayer = VisorAPI.client().getVRLocalPlayer();
            if (localPlayer == null) {
                return false;
            }
            VRPlayerPoseClient poseData = localPlayer.getPoseData(PlayerPoseType.RENDER);
            if (poseData == null) {
                return false;
            }
            HandType holdType = holdingHandType();
            VRPose hand = poseData.getBody() != null
                    ? poseData.getBody().getHand(holdType).getPose()
                    : poseData.getGripHand(holdType);
            if (hand == null) {
                hand = poseData.getGripHand(holdType);
            }
            return hand != null && hand.getPosition() != null;
        } catch (Throwable t) {
            return false;
        }
    }

        private float screenPower() {
        if (anim.state() == SummonAnimator.State.STOWED || presence <= 0.001F) {
            return 0.0F;
        }
        if (anim.isHeld()) {
            return awake ? 1.0F : 0.0F;
        }
        // Summoning / putting away: the wake and shutdown timing from the animation pose.
        return clamp01(pose.screen);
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
        if (!edge || !anim.isHeld() || !awake || presence <= 0.3F
                || McVersionClientUtils.screen() != null) {
            return;
        }
        PhoneUi ui = ThePhoneMod.ui();
        if (ui == null || !ui.inCameraApp()) {
            return;
        }
        lastInteractionNs = System.nanoTime();
        if (ui.cameraVideoOn()) {
            ui.debugToggleRecording();
        } else {
            Capture.takePhoto();
        }
        if (PhoneVrConfig.haptics) {
            haptic(holdingHandType(), 0.035F);
        }
    }

    private void triggerBinding(int index) {
        switch (index) {
            case 0 -> summon();
            case 1 -> putAway();
            case 2 -> switchHand();
            case 3 -> resetPosition();
            case 4 -> togglePhone();
            default -> {
            }
        }
    }

    /** Opens the phone if it is closed, otherwise puts it away. */
    private void togglePhone() {
        if (!anim.isVisible()) {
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
            prevRawDown = false;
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

        boolean have = false;
        float nx = 0.0F;
        float ny = 0.0F;
        boolean rawDown = false;
        boolean pressEdge = false;
        float bestDistance = Float.MAX_VALUE;

        // Controller ray interaction.
        if (PhoneVrConfig.rayInteraction) {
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
                        nx = hitOut[0];
                        ny = hitOut[1];
                        bestDistance = hitOut[2];
                        rawDown = triggerDown;
                        pressEdge = triggerDown && !prevTriggerDown;
                        have = true;
                    }
                }
            }
        }

        // Optional hand-tracking finger interaction (only when a real hand skeleton is active).
        if (PhoneVrConfig.directInteraction && PhoneVrConfig.handTracking) {
            RawHands rawHands = localPlayer.getRawHands();
            RawHand rawHand = rawHands.getHand(interactController);
            boolean handSource = rawHands.isTracking() && rawHand != null && rawHand.isTracking()
                    && rawHand.getDataSource() == VRHandDataSource.HAND
                    && rawHand.getJoint(VRHandJointType.INDEX_TIP).isTracking();
            if (handSource) {
                VRPoseHands hands = pose.getHands();
                if (hands.isActive()) {
                    VRPoseHand trackedHand = hands.getHand(interactController);
                    VRPose tip = trackedHand.isActive() ? trackedHand.getJoint(VRHandJointType.INDEX_TIP) : null;
                    if (tip != null) {
                        tmpVec.set(tip.getPosition()).sub(tmpCamPos);
                        tmpVec2.set(tmpVec);
                        tmpCamToView.transformPosition(tmpVec);
                        float dist = tmpVec2.length();
                        tmpInv.set(phoneToView).invert();
                        tmpLocal.set(tmpVec);
                        tmpInv.transformPosition(tmpLocal);
                        if (Math.abs(tmpLocal.x) <= PhoneSpec.SCREEN_HALF_W + 0.012F
                                && Math.abs(tmpLocal.y) <= PhoneSpec.SCREEN_HALF_H + 0.012F
                                && tmpLocal.z >= PhoneSpec.SCREEN_Z - 0.010F
                                && tmpLocal.z <= PhoneSpec.SCREEN_Z + 0.038F) {
                            float cnx = Math.max(-1.0F, Math.min(1.0F, tmpLocal.x / PhoneSpec.SCREEN_HALF_W));
                            float cny = Math.max(-1.0F, Math.min(1.0F, tmpLocal.y / PhoneSpec.SCREEN_HALF_H));
                            if (!have || dist <= bestDistance + 0.06F) {
                                nx = cnx;
                                ny = cny;
                                bestDistance = dist;
                                rawDown = tmpLocal.z <= PhoneSpec.SCREEN_Z + 0.011F;
                                pressEdge = rawDown && !prevRawDown;
                                have = true;
                            }
                        }
                    }
                }
            }
        }

        boolean pointerAllowed = presence > 0.35F && have;
        // Give Visor overlays a chance to release focus first: if another overlay currently has
        // focus on the interacting hand, clear it and skip touch for this frame so the press
        // cannot activate both the overlay and the phone.
        if (pointerAllowed && cursor.isHandFocused(interactType, false)) {
            cursor.clearFocus(interactType);
            pointerAllowed = false;
        }
        if (!pointerAllowed) {
            if (uiTouchActive && !triggerDown) {
                finishUiTouch();
            }
            if (heldKey != null) {
                heldKey = null;
                overlay.pressedKey = "";
            }
            overlay.pointerVisible = false;
            prevRawDown = false;
            prevTriggerDown = triggerDown;
            scrollCooldown = Math.max(0.0F, scrollCooldown - 0.016F);
            return;
        }

        // The phone display is the focused element for this hand; keep Visor overlays unfocused.
        cursor.clearFocus(interactType);
        overlay.pointerVisible = true;
        overlay.pointerNx = nx;
        overlay.pointerNy = ny;

        float sx = (nx + 1.0F) * 0.5F;
        float topY = (1.0F - ny) * 0.5F;
        boolean inKeyboard = typing && topY >= PhoneVrKeyboard.PANEL_TOP;

        // Release handling for the virtual keyboard.
        if (heldKey != null && !rawDown) {
            heldKey = null;
            overlay.pressedKey = "";
        }

        if (uiTouchActive) {
            // Continue an in-progress PhoneLink touch/drag, independent of pointer leaving screen.
            if (rawDown) {
                float px = VrPhoneMath.uiX(nx, uiW);
                float py = VrPhoneMath.uiY(ny, uiH);
                if (Math.abs(px - lastUiPX) > 0.3F || Math.abs(py - lastUiPY) > 0.3F) {
                    ui.mouseDragged(px, py, 0);
                    lastUiPX = px;
                    lastUiPY = py;
                    lastInteractionNs = System.nanoTime();
                }
            } else {
                finishUiTouch();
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
                            executeKey(heldKey, ui, true);
                        }
                    }
                } else {
                    heldKey = null;
                    overlay.pressedKey = "";
                }
            }
        } else if (rawDown && pressEdge) {
            lastInteractionNs = System.nanoTime();
            if (inKeyboard) {
                Key key = PhoneVrKeyboard.hit(overlay.symbols, sx, topY);
                if (key != null) {
                    heldKey = key;
                    overlay.pressedKey = key.id;
                    backspaceRepeatTimer = 0.45F;
                    executeKey(key, ui, false);
                }
            } else {
                lastUiPX = VrPhoneMath.uiX(nx, uiW);
                lastUiPY = VrPhoneMath.uiY(ny, uiH);
                ui.mouseClicked(lastUiPX, lastUiPY, 0);
                uiTouchActive = true;
                if (PhoneVrConfig.haptics) {
                    haptic(interactType, 0.035F);
                }
            }
        }
        prevRawDown = rawDown;
        prevTriggerDown = triggerDown;

        // Thumbstick scrolling while pointing at the display.
        if (heldKey == null && !repositionMode && !uiTouchActive) {
            VRActionVec2 scroll = input.getActionScrollMouse(interactType);
            if (scroll != null && scroll.isActive() && scrollCooldown <= 0.0F) {
                float y = scroll.getState().y;
                if (Math.abs(y) > 0.65F) {
                    double amount = y > 0.0F ? 1.0 : -1.0;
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

    private void handleRepositionDrag(boolean down, float nx, float ny,
                                      VRInputManager input, HandType interactType) {
        scrollCooldown = Math.max(0.0F, scrollCooldown - 0.016F);
        if (down) {
            if (!repositionDragActive) {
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
            PhoneVrConfig.save();
            toast("Phone reposition saved");
        }
    }

    private void finishUiTouch() {
        if (uiTouchActive) {
            PhoneUi ui = ThePhoneMod.ui();
            if (ui != null) {
                ui.mouseReleased(lastUiPX, lastUiPY, 0);
            }
            uiTouchActive = false;
        }
    }

    private void executeKey(Key key, PhoneUi ui, boolean repeat) {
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
        if (!repeat && PhoneVrConfig.haptics) {
            haptic(interactingHandType(), 0.025F);
        }
    }

    private void releaseInteraction() {
        if (uiTouchActive) {
            finishUiTouch();
        }
        heldKey = null;
        overlay.pressedKey = "";
        repositionDragActive = false;
        prevRawDown = false;
        prevTriggerDown = false;
        prevHoldingTrigger = false;
    }

    private void haptic(HandType hand, float seconds) {
        try {
            VisorAPI.client().getInputManager().triggerHapticPulse(hand, seconds);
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
            screenReady = Compat.phoneScreenReady();
            if (screenReady) {
                RenderTarget target = PhoneScreenTexture.target();
                if (target != null && target.width > 0 && target.height > 0) {
                    Minecraft mc = Minecraft.getInstance();
                    int scale = Math.max(1, mc.getWindow().getGuiScale());
                    u1 = clamp01((float) uiW * scale / target.width);
                    v1 = clamp01((float) uiH * scale / target.height);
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
