package dev.phonelink.autoplay.vr;

import dev.phonelink.autoplay.screen.DisplayQuality;
import me.phoenixra.atumvr.api.input.action.VRActionIdentifier;
import me.phoenixra.atumvr.api.input.profile.VRInteractionProfileType;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import org.vmstudio.visor.api.VisorAPI;
import org.vmstudio.visor.api.compatibility.mcversion.McVersionClientUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Visor addon settings page for the PhoneLink VR phone, shown under
 * Visor Settings -> Addons -> ThePhoneMod-extension -> VR Settings.
 * All changes apply immediately and are saved to config/phonelink-extension/vr.properties.
 */
final class PhoneVrSettingsScreen extends Screen {
    private static final String[] TAB_LABELS = {
            "Positioning", "Hand & Controller", "Touchscreen", "Camera",
            "Display", "Display Quality", "Performance"
    };
    private static final String[] GROUP_TITLES = {
            "Phone Positioning", "Hand & Controller", "Touchscreen Interaction", "Camera",
            "Display", "Display Quality", "VR Performance"
    };
    private static final int PAGE_DISPLAY_QUALITY = 5;
    private static final String[] BIND_LABELS = {
            "Summon", "Put away", "Switch hand", "Reposition", "Reset position", "Open / Close"
    };
    private static final String[] BIND_ACTIONS = {
            "summon", "putAway", "switchHand", "reposition", "reset", "toggle"
    };
    private static final int ROW_H = 18;
    private static final int ROW_STEP = 21;

    private final Screen backScreen;
    private int page;
    private int panelX;
    private int panelW;
    private int contentY;
    private int footerY;

    PhoneVrSettingsScreen(Screen backScreen) {
        super(Component.literal("VR Settings"));
        this.backScreen = backScreen;
    }

    @Override
    protected void init() {
        layout();
    }

    private void layout() {
        panelW = Math.min(480, Math.max(280, this.width - 16));
        panelX = (this.width - panelW) / 2;
        contentY = page == PAGE_DISPLAY_QUALITY ? 72 : 62;
        footerY = this.height - 22;

        int gap = 4;
        for (int i = 0; i < TAB_LABELS.length; i++) {
            final int index = i;
            boolean secondRow = i >= 4;
            int inRow = secondRow ? i - 4 : i;
            int count = secondRow ? TAB_LABELS.length - 4 : 4;
            int tabW = (panelW - gap * (count - 1)) / count;
            int tabX = panelX + inRow * (tabW + gap);
            int tabY = secondRow ? 33 : 17;
            String label = i == page ? "[" + TAB_LABELS[i] + "]" : TAB_LABELS[i];
            addRenderableWidget(Button.builder(Component.literal(label), b -> {
                page = index;
                rebuildWidgets();
            }).bounds(tabX, tabY, tabW, 14).build());
        }

        switch (page) {
            case 0 -> layoutPositioning();
            case 1 -> layoutHand();
            case 2 -> layoutTouch();
            case 3 -> layoutCamera();
            case 4 -> layoutDisplay();
            case 5 -> layoutDisplayQuality();
            default -> layoutPerformance();
        }

        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
                .bounds(panelX + panelW - 88, footerY, 88, 16).build());
        addRenderableWidget(Button.builder(Component.literal("Reset all defaults"), b -> {
            PhoneVrConfig.resetDefaults();
            PhoneVrConfig.save();
            rebuildWidgets();
        }).bounds(panelX, footerY, 126, 16).build());
    }

    private void layoutPositioning() {
        int colW = (panelW - 4) / 2;
        int row = contentY;

        addSlider(panelX, row, colW, ROW_H, "Phone scale", 0.5F, 3.0F, PhoneVrConfig.scale,
                v -> PhoneVrConfig.scale = v);
        row += ROW_STEP;

        addSlider(panelX, row, colW, ROW_H, "Position offset X (m)", -0.25F, 0.25F, PhoneVrConfig.gripOffsetX,
                v -> PhoneVrConfig.gripOffsetX = v);
        addSlider(panelX + colW + 4, row, colW, ROW_H, "Position offset Y (m)", -0.25F, 0.25F, PhoneVrConfig.gripOffsetY,
                v -> PhoneVrConfig.gripOffsetY = v);
        row += ROW_STEP;

        addSlider(panelX, row, colW, ROW_H, "Position offset Z (m)", -0.25F, 0.25F, PhoneVrConfig.gripOffsetZ,
                v -> PhoneVrConfig.gripOffsetZ = v);
        addSlider(panelX + colW + 4, row, colW, ROW_H, "Rotation X", -180F, 180F, PhoneVrConfig.gripRotX,
                v -> PhoneVrConfig.gripRotX = v);
        row += ROW_STEP;

        addSlider(panelX, row, colW, ROW_H, "Rotation Y", -180F, 180F, PhoneVrConfig.gripRotY,
                v -> PhoneVrConfig.gripRotY = v);
        addSlider(panelX + colW + 4, row, colW, ROW_H, "Rotation Z", -180F, 180F, PhoneVrConfig.gripRotZ,
                v -> PhoneVrConfig.gripRotZ = v);
        row += ROW_STEP;

        addRenderableWidget(Button.builder(Component.literal("Reset position, rotation and scale"), b -> {
            PhoneVrConfig.resetPosition();
            rebuildWidgets();
        }).bounds(panelX, row, panelW, ROW_H).build());
    }

    private void layoutHand() {
        int colW = (panelW - 4) / 2;
        int row = contentY;

        addBoolCycle(panelX, row, colW, ROW_H, "Enable VR phone", PhoneVrConfig.enabled,
                v -> PhoneVrConfig.enabled = v);
        addEnumCycle(panelX + colW + 4, row, colW, ROW_H, "Holding hand", () -> PhoneVrConfig.hand,
                PhoneVrConfig.HandSide.values(),
                h -> h == PhoneVrConfig.HandSide.LEFT ? "Left hand" : "Right hand",
                v -> PhoneVrConfig.hand = v);
        row += ROW_STEP;

        addBoolCycle(panelX, row, panelW, ROW_H, "Show holding hand while phone is open",
                PhoneVrConfig.showHoldingHand, v -> PhoneVrConfig.showHoldingHand = v);
        row += ROW_STEP;

        VRInteractionProfileType active = activeProfile();
        String profileType = active == null ? "" : active.name();
        for (int i = 0; i < BIND_ACTIONS.length; i++) {
            final String action = BIND_ACTIONS[i];
            List<String> options = bindingOptions(action, active);
            String defaultId = PhoneVrConfig.defaultBinding(action, profileType);
            CycleButton<String> button = CycleButton.<String>builder(
                            id -> Component.literal(id.isEmpty()
                                    ? "Auto (" + (defaultId.isEmpty() ? "none" : defaultId) + ")" : id),
                            () -> PhoneVrConfig.binding(action))
                    .withValues(options)
                    .create(panelX + (i % 2) * (colW + 4), row + (i / 2) * ROW_STEP, colW, ROW_H,
                            Component.literal(BIND_LABELS[i]), (btn, value) -> {
                                PhoneVrConfig.setBinding(action, value);
                                PhoneVrConfig.save();
                            });
            addRenderableWidget(button);
        }
        row += 3 * ROW_STEP;
        String profileNote = active == null ? "No active controller profile detected" : "Profile: " + active.name();
        addRenderableWidget(Button.builder(Component.literal(profileNote), b -> rebuildWidgets())
                .bounds(panelX, row, panelW, ROW_H).build());
    }

    private void layoutTouch() {
        int colW = (panelW - 4) / 2;
        int row = contentY;

        addEnumCycle(panelX, row, colW, ROW_H, "Interaction mode", () -> PhoneVrConfig.interactionMode,
                PhoneVrConfig.InteractionMode.values(), m -> m.label, v -> PhoneVrConfig.interactionMode = v);
        addBoolCycle(panelX + colW + 4, row, colW, ROW_H, "Holding hand can touch",
                PhoneVrConfig.touchWithHoldingHand, v -> PhoneVrConfig.touchWithHoldingHand = v);
        row += ROW_STEP;

        addBoolCycle(panelX, row, colW, ROW_H, "Controller ray interaction", PhoneVrConfig.rayInteraction,
                v -> PhoneVrConfig.rayInteraction = v);
        addBoolCycle(panelX + colW + 4, row, colW, ROW_H, "Direct touch interaction", PhoneVrConfig.directInteraction,
                v -> PhoneVrConfig.directInteraction = v);
        row += ROW_STEP;

        addBoolCycle(panelX, row, colW, ROW_H, "Fingertip hand tracking", PhoneVrConfig.handTracking,
                v -> PhoneVrConfig.handTracking = v);
        addBoolCycle(panelX + colW + 4, row, colW, ROW_H, "Haptic feedback", PhoneVrConfig.haptics,
                v -> PhoneVrConfig.haptics = v);
        row += ROW_STEP;

        addSlider(panelX, row, colW, ROW_H, "Ray sensitivity", 0.4F, 2.5F, PhoneVrConfig.sensitivity,
                v -> PhoneVrConfig.sensitivity = v);
        addSlider(panelX + colW + 4, row, colW, ROW_H, "Haptic strength", 0.0F, 1.0F, PhoneVrConfig.hapticStrength,
                v -> PhoneVrConfig.hapticStrength = v);
    }

    private void layoutCamera() {
        int colW = (panelW - 4) / 2;
        int row = contentY;
        addBoolCycle(panelX, row, colW, ROW_H, "Rear camera head tracking",
                PhoneVrConfig.rearCameraHeadTracking, v -> PhoneVrConfig.rearCameraHeadTracking = v);
        addBoolCycle(panelX + colW + 4, row, colW, ROW_H, "Selfie camera phone tracking",
                PhoneVrConfig.selfieCameraPhoneTracking, v -> PhoneVrConfig.selfieCameraPhoneTracking = v);
    }

    private void layoutDisplay() {
        int colW = (panelW - 4) / 2;
        int row = contentY;
        addEnumCycle(panelX, row, colW, ROW_H, "Phone appearance", () -> PhoneVrConfig.appearance,
                PhoneVrConfig.PhoneAppearance.values(), a -> a.label, v -> PhoneVrConfig.appearance = v);
        addEnumCycle(panelX + colW + 4, row, colW, ROW_H, "Fallback case", () -> PhoneVrConfig.caseStyle,
                PhoneVrConfig.CaseStyle.values(), c -> c.label, v -> PhoneVrConfig.caseStyle = v);
        row += ROW_STEP;

        addSlider(panelX, row, panelW, ROW_H, "Auto-dim after (s, 0=off)", 0F, 120F,
                PhoneVrConfig.autoDimSeconds, v -> PhoneVrConfig.autoDimSeconds = Math.round(v));
        row += ROW_STEP;

        addEnumCycle(panelX, row, panelW, ROW_H, "Display behavior", () -> PhoneVrConfig.displayBehavior,
                PhoneVrConfig.DisplayBehavior.values(), d -> d.label, v -> PhoneVrConfig.displayBehavior = v);
    }

    private void layoutDisplayQuality() {
        int colW = (panelW - 4) / 2;
        int row = contentY;
        addEnumCycle(panelX, row, colW, ROW_H, "Resolution", () -> PhoneVrConfig.displayResolution,
                PhoneVrConfig.DisplayResolution.values(), r -> r.label,
                v -> PhoneVrConfig.displayResolution = v);
        addEnumCycle(panelX + colW + 4, row, colW, ROW_H, "Resolution mode",
                () -> PhoneVrConfig.displayResolutionMode,
                PhoneVrConfig.DisplayResolutionMode.values(), m -> m.label,
                v -> PhoneVrConfig.displayResolutionMode = v);
        row += ROW_STEP;
        addPercentSlider(panelX, row, colW, ROW_H, "Render scale", 50F, 200F,
                PhoneVrConfig.displayRenderScale * 100.0F,
                v -> PhoneVrConfig.displayRenderScale = Math.max(0.5F, Math.min(2.0F, v / 100.0F)));
        addPercentSlider(panelX + colW + 4, row, colW, ROW_H, "Display brightness", 25F, 100F,
                PhoneVrConfig.brightness * 100.0F,
                v -> PhoneVrConfig.brightness = Math.max(0.25F, Math.min(1.0F, v / 100.0F)));
        row += ROW_STEP;
        addEnumCycle(panelX, row, colW, ROW_H, "Texture filtering", () -> PhoneVrConfig.displayFilter,
                PhoneVrConfig.DisplayFilter.values(), f -> f.label,
                v -> PhoneVrConfig.displayFilter = v);
        addEnumCycle(panelX + colW + 4, row, colW, ROW_H, "Anti-aliasing",
                () -> PhoneVrConfig.displayAntiAliasing,
                PhoneVrConfig.DisplayAntiAliasing.values(), a -> a.label,
                v -> PhoneVrConfig.displayAntiAliasing = v);
        row += ROW_STEP;
        addSlider(panelX, row, colW, ROW_H, "Custom width", 256F, 1280F,
                PhoneVrConfig.displayCustomWidth, v -> PhoneVrConfig.displayCustomWidth = Math.round(v));
        addSlider(panelX + colW + 4, row, colW, ROW_H, "Custom height", 512F, 2560F,
                PhoneVrConfig.displayCustomHeight, v -> PhoneVrConfig.displayCustomHeight = Math.round(v));
        row += ROW_STEP;
        addRenderableWidget(Button.builder(Component.literal("Reset display defaults"), b -> {
            PhoneVrConfig.resetDisplayDefaults();
            PhoneVrConfig.save();
            rebuildWidgets();
        }).bounds(panelX, row, panelW, ROW_H).build());
    }

    private void layoutPerformance() {
        int colW = (panelW - 4) / 2;
        int row = contentY;
        addSlider(panelX, row, colW, ROW_H, "Camera pass rate (FPS)", 5F, 60F, PhoneVrConfig.cameraPassFps,
                v -> PhoneVrConfig.cameraPassFps = Math.round(v));
        addSlider(panelX + colW + 4, row, colW, ROW_H, "Camera preview rate (FPS)", 5F, 60F,
                PhoneVrConfig.cameraPreviewFps, v -> PhoneVrConfig.cameraPreviewFps = Math.round(v));
        row += ROW_STEP;
        addBoolCycle(panelX, row, panelW, ROW_H, "Suspend VisorEssentials inventory while held",
                PhoneVrConfig.suspendOffhandInventory, v -> PhoneVrConfig.suspendOffhandInventory = v);
    }

    private static VRInteractionProfileType activeProfile() {
        try {
            return VisorAPI.client().getInputManager().getActiveProfile();
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static List<String> bindingOptions(String action, VRInteractionProfileType active) {
        List<String> options = new ArrayList<>();
        options.add("");
        if (active != null) {
            for (VRActionIdentifier id : VRInteractionProfileType.getButtonIdsOf(active)) {
                if (id != null && id.getValue() != null && !options.contains(id.getValue())) {
                    options.add(id.getValue());
                }
            }
        }
        String current = PhoneVrConfig.binding(action);
        if (!current.isEmpty() && !options.contains(current)) {
            options.add(current);
        }
        return options;
    }

    private <T extends Enum<T>> void addEnumCycle(int x, int y, int w, int h, String label,
                                                  java.util.function.Supplier<T> getter, T[] values,
                                                  java.util.function.Function<T, String> name,
                                                  Consumer<T> setter) {
        CycleButton<T> button = CycleButton.<T>builder(v -> Component.literal(name.apply(v)), getter::get)
                .withValues(List.of(values))
                .create(x, y, w, h, Component.literal(label), (btn, value) -> {
                    setter.accept(value);
                    PhoneVrConfig.save();
                });
        addRenderableWidget(button);
    }

    private void addBoolCycle(int x, int y, int w, int h, String label, boolean initial, Consumer<Boolean> setter) {
        CycleButton<Boolean> button = CycleButton.onOffBuilder(initial)
                .create(x, y, w, h, Component.literal(label), (btn, value) -> {
                    setter.accept(value);
                    PhoneVrConfig.save();
                });
        addRenderableWidget(button);
    }

    private void addPercentSlider(int x, int y, int w, int h, String label, float min, float max,
                                  float current, Consumer<Float> setter) {
        float clamped = Math.max(min, Math.min(max, current));
        double initial = max > min ? (clamped - min) / (max - min) : 0.0;
        addRenderableWidget(new AbstractSliderButton(x, y, w, h, Component.empty(), initial) {
            {
                updateMessage();
            }

            private float currentValue() {
                return (float) (min + this.value * (max - min));
            }

            @Override
            protected void updateMessage() {
                setMessage(Component.literal(label + ": " + Math.round(currentValue()) + "%"));
            }

            @Override
            protected void applyValue() {
                setter.accept(currentValue());
                updateMessage();
            }

            @Override
            public void onRelease(@NotNull MouseButtonEvent event) {
                super.onRelease(event);
                PhoneVrConfig.save();
            }
        });
    }

    private void addSlider(int x, int y, int w, int h, String label, float min, float max, float current,
                           Consumer<Float> setter) {
        float clamped = Math.max(min, Math.min(max, current));
        double initial = max > min ? (clamped - min) / (max - min) : 0.0;
        addRenderableWidget(new AbstractSliderButton(x, y, w, h, Component.empty(), initial) {
            {
                updateMessage();
            }

            private float currentValue() {
                return (float) (min + this.value * (max - min));
            }

            @Override
            protected void updateMessage() {
                float v = currentValue();
                String text = Math.abs(max - min) >= 20.0F
                        ? String.format(Locale.ROOT, "%.0f", v)
                        : String.format(Locale.ROOT, "%.2f", v);
                setMessage(Component.literal(label + ": " + text));
            }

            @Override
            protected void applyValue() {
                setter.accept(currentValue());
                updateMessage();
            }

            @Override
            public void onRelease(@NotNull MouseButtonEvent event) {
                super.onRelease(event);
                PhoneVrConfig.save();
            }
        });
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        g.centeredText(this.font, "VR Settings", this.width / 2, 4, 0xFFFFFFFF);
        g.centeredText(this.font, GROUP_TITLES[page], this.width / 2, 50, 0xFFB8C4D6);
        if (page == PAGE_DISPLAY_QUALITY) {
            g.centeredText(this.font,
                    "Target: " + DisplayQuality.sizeText(DisplayQuality.effectiveTarget()) + " (1:2)",
                    this.width / 2, 60, 0xFF8FA3BF);
        }
    }

    @Override
    public void onClose() {
        PhoneVrConfig.save();
        McVersionClientUtils.setScreen(backScreen);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
