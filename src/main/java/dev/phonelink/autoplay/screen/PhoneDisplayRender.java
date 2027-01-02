package dev.phonelink.autoplay.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import dev.phonelink.autoplay.DebugLog;
import dev.phonelink.autoplay.vr.PhoneVrConfig;
import dev.thephonemod.compat.PhoneScreenTexture;
import dev.thephonemod.ui.Gfx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.WindowRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;

import java.util.function.Consumer;

/**
 * Drives the extension-only high-resolution phone display path.
 *
 * <p>The host renders the phone UI through its own GuiRenderer into PhoneScreenTexture's target.
 * For one phone render call this class temporarily tells the host window-state and target sizing
 * to use the selected 1:2 target, scales the logical UI into the whole target, and restores the
 * normal Minecraft window state afterwards. No host classes, host JAR or logical UI coordinates
 * are changed.</p>
 */
public final class PhoneDisplayRender {
    private static final long RESIZE_DEBOUNCE_NS = 250_000_000L;
    private static final long DYNAMIC_WINDOW_NS = 2_000_000_000L;
    private static final double SLOW_AVG_MS = 18.0D;
    private static final double FAST_AVG_MS = 14.0D;
    private static final float DYNAMIC_STEP = 0.1F;
    private static final float DYNAMIC_MIN = 0.5F;

    private static final ThreadLocal<Frame> FRAMES = new ThreadLocal<>();
    private static final Consumer<Gfx> WRAPPED_CONSUMER = PhoneDisplayRender::drawWrapped;

    // Main-thread state. No GPU resource is created here; the host target is resized in place.
    private static int committedW;
    private static int committedH;
    private static int pendingW;
    private static int pendingH;
    private static long pendingSinceNs;
    private static int lastTargetW;
    private static int lastTargetH;
    private static int lastLoggedTargetW;
    private static int lastLoggedTargetH;
    private static PhoneVrConfig.DisplayFilter lastAppliedFilter;
    private static float dynamicScale = 1.0F;
    private static long lastFrameNs;
    private static long dynamicWindowStartNs;
    private static long dynamicWindowTotalNs;
    private static int dynamicWindowFrames;

    private PhoneDisplayRender() {
    }

    private static final class Frame {
        boolean active;
        int uiW;
        int uiH;
        int targetW;
        int targetH;
        int savedWindowW;
        int savedWindowH;
        int savedGuiScale;
        int guiScale;
        float baseScale;
        float baseOffsetX;
        float baseOffsetY;
        Consumer<Gfx> callback;
        final DisplayGfx gfx = new DisplayGfx();
    }

    /**
     * Starts one high-resolution phone render pass. Returns true when the override is active.
     * Must be paired with {@link #end()}.
     */
    public static boolean begin(int uiW, int uiH) {
        if (uiW <= 0 || uiH <= 0) {
            return false;
        }
        Frame existing = FRAMES.get();
        if (existing != null && existing.active) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.gameRenderer == null || mc.getTextureManager() == null) {
            return false;
        }
        WindowRenderState wrs = mc.gameRenderer.gameRenderState().windowRenderState;
        if (wrs == null || wrs.width <= 0 || wrs.height <= 0 || wrs.guiScale <= 0) {
            return false;
        }
        long now = System.nanoTime();
        updateDynamicResolution(now);
        float effectiveDynamic = PhoneVrConfig.displayResolutionMode == PhoneVrConfig.DisplayResolutionMode.DYNAMIC
                ? dynamicScale : 1.0F;
        int candidateW = DisplayQuality.effectiveTargetWidth(effectiveDynamic);
        int chosenW = chooseTargetWidth(candidateW, now);

        Frame f = existing;
        if (f == null) {
            f = new Frame();
            FRAMES.set(f);
        }
        f.active = true;
        f.uiW = uiW;
        f.uiH = uiH;
        f.targetW = chosenW;
        f.targetH = chosenW * 2;
        if (f.targetW != lastLoggedTargetW || f.targetH != lastLoggedTargetH) {
            lastLoggedTargetW = f.targetW;
            lastLoggedTargetH = f.targetH;
            DebugLog.log("DISPLAY", "Phone render target " + f.targetW + "x" + f.targetH
                    + " ui=" + uiW + "x" + uiH
                    + " preset=" + PhoneVrConfig.displayResolution
                    + " scale=" + PhoneVrConfig.displayRenderScale
                    + " aa=" + PhoneVrConfig.displayAntiAliasing
                    + " mode=" + PhoneVrConfig.displayResolutionMode);
        }
        f.savedWindowW = wrs.width;
        f.savedWindowH = wrs.height;
        f.savedGuiScale = wrs.guiScale;
        f.guiScale = Math.max(1, wrs.guiScale);
        f.callback = null;

        // GuiRenderer builds its projection from WindowRenderState. The target has the preset
        // dimensions; the GUI scale stays the real window scale so item-atlas caching is stable.
        wrs.width = f.targetW;
        wrs.height = f.targetH;

        double scaleX = (double) f.targetW / ((double) uiW * f.guiScale);
        double scaleY = (double) f.targetH / ((double) uiH * f.guiScale);
        double scale = Math.max(1.0e-4D, Math.min(scaleX, scaleY));
        f.baseScale = (float) scale;
        double usedW = uiW * scale * f.guiScale;
        double usedH = uiH * scale * f.guiScale;
        f.baseOffsetX = (float) (((f.targetW - usedW) * 0.5D) / f.guiScale);
        f.baseOffsetY = (float) (((f.targetH - usedH) * 0.5D) / f.guiScale);
        return true;
    }

    /** Wraps the host/extension UI callback so logical UI coordinates fill the high-res target. */
    public static Consumer<Gfx> wrap(Consumer<Gfx> consumer, int uiW, int uiH) {
        Frame f = FRAMES.get();
        if (f == null || !f.active) {
            return consumer;
        }
        f.callback = consumer;
        return WRAPPED_CONSUMER;
    }

    private static void drawWrapped(Gfx realGfx) {
        Frame f = FRAMES.get();
        if (f == null || !f.active) {
            return;
        }
        DisplayGfx gfx = f.gfx;
        gfx.reset(realGfx, f.uiW, f.uiH);
        gfx.pushBase(f.baseOffsetX, f.baseOffsetY, f.baseScale);
        try {
            if (f.callback != null) {
                f.callback.accept(gfx);
            }
            int overlay = DisplayQuality.brightnessOverlayArgb();
            if (overlay != 0) {
                gfx.fill(0, 0, f.uiW, f.uiH, overlay);
            }
        } finally {
            gfx.popBase();
            gfx.clearDelegate();
            f.callback = null;
        }
    }

    /** Restores the normal Minecraft window state and applies the selected texture filter. */
    public static void end() {
        Frame f = FRAMES.get();
        if (f == null || !f.active) {
            return;
        }
        f.active = false;
        f.callback = null;
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.gameRenderer != null) {
                WindowRenderState wrs = mc.gameRenderer.gameRenderState().windowRenderState;
                if (wrs != null) {
                    wrs.width = f.savedWindowW;
                    wrs.height = f.savedWindowH;
                    wrs.guiScale = f.savedGuiScale;
                }
            }
        } catch (Throwable ignored) {
        }
        applyTextureFilter(f);
    }

    /** Chooses the active width without per-frame allocation (height is always 2 * width). */
    private static int chooseTargetWidth(int cw, long now) {
        int ch = cw * 2;
        if (committedW <= 0 || (cw == committedW && ch == committedH)) {
            committedW = cw;
            committedH = ch;
            pendingW = cw;
            pendingH = ch;
            pendingSinceNs = now;
            return cw;
        }
        if (cw != pendingW || ch != pendingH) {
            pendingW = cw;
            pendingH = ch;
            pendingSinceNs = now;
            // Keep using the committed target while sliders are moving.
            return committedW;
        }
        if (now - pendingSinceNs >= RESIZE_DEBOUNCE_NS) {
            committedW = cw;
            committedH = ch;
            DebugLog.log("DISPLAY", "Phone target resolution " + cw + "x" + ch);
            return cw;
        }
        return committedW;
    }

    private static void applyTextureFilter(Frame f) {
        try {
            PhoneVrConfig.DisplayFilter filter = PhoneVrConfig.displayFilter;
            if (filter == null) {
                filter = PhoneVrConfig.DisplayFilter.LINEAR;
            }
            boolean targetChanged = f.targetW != lastTargetW || f.targetH != lastTargetH;
            if (filter == lastAppliedFilter && !targetChanged) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc == null) {
                return;
            }
            AbstractTexture texture = mc.getTextureManager().getTexture(PhoneScreenTexture.ID);
            if (texture instanceof DisplayTextureAccessor accessor) {
                FilterMode mode = filter == PhoneVrConfig.DisplayFilter.NEAREST
                        ? FilterMode.NEAREST : FilterMode.LINEAR;
                GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(mode);
                accessor.phonelink$setSampler(sampler);
                lastAppliedFilter = filter;
                lastTargetW = f.targetW;
                lastTargetH = f.targetH;
            }
        } catch (Throwable ignored) {
        }
    }

    private static void updateDynamicResolution(long now) {
        if (PhoneVrConfig.displayResolutionMode != PhoneVrConfig.DisplayResolutionMode.DYNAMIC) {
            dynamicScale = 1.0F;
            lastFrameNs = 0L;
            dynamicWindowStartNs = 0L;
            dynamicWindowTotalNs = 0L;
            dynamicWindowFrames = 0;
            return;
        }
        if (lastFrameNs != 0L) {
            long dt = now - lastFrameNs;
            if (dt > 1_000_000L && dt < 250_000_000L) {
                if (dynamicWindowStartNs == 0L) {
                    dynamicWindowStartNs = lastFrameNs;
                }
                dynamicWindowTotalNs += dt;
                dynamicWindowFrames++;
            }
        }
        lastFrameNs = now;
        if (dynamicWindowStartNs != 0L && now - dynamicWindowStartNs >= DYNAMIC_WINDOW_NS
                && dynamicWindowFrames > 0) {
            double avgMs = (double) dynamicWindowTotalNs / 1_000_000.0D / dynamicWindowFrames;
            float before = dynamicScale;
            if (avgMs > SLOW_AVG_MS) {
                dynamicScale = Math.max(DYNAMIC_MIN, dynamicScale - DYNAMIC_STEP);
            } else if (avgMs < FAST_AVG_MS) {
                dynamicScale = Math.min(1.0F, dynamicScale + DYNAMIC_STEP);
            }
            if (Math.abs(before - dynamicScale) > 0.001F) {
                DebugLog.log("DISPLAY", String.format(java.util.Locale.ROOT,
                        "Dynamic resolution avg=%.2fms scale=%.2f", avgMs, dynamicScale));
            }
            dynamicWindowStartNs = now;
            dynamicWindowTotalNs = 0L;
            dynamicWindowFrames = 0;
        }
    }

    // ------------------------------------------------------------ Window mixin overrides

    public static int overrideWidth() {
        Frame f = FRAMES.get();
        return f != null && f.active ? f.targetW : -1;
    }

    public static int overrideHeight() {
        Frame f = FRAMES.get();
        return f != null && f.active ? f.targetH : -1;
    }

    /** Logical GUI width of the active phone render target (window projection units). */
    public static int scissorWidth() {
        Frame f = FRAMES.get();
        if (f == null || !f.active) {
            return -1;
        }
        return Math.max(1, (int) Math.ceil((double) f.targetW / (double) f.guiScale));
    }

    /** Logical GUI height of the active phone render target (window projection units). */
    public static int scissorHeight() {
        Frame f = FRAMES.get();
        if (f == null || !f.active) {
            return -1;
        }
        return Math.max(1, (int) Math.ceil((double) f.targetH / (double) f.guiScale));
    }

    public static float currentDynamicScale() {
        return dynamicScale;
    }
}
