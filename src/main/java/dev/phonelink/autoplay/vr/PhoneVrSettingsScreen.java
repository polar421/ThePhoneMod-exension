package dev.phonelink.autoplay.vr;

import dev.phonelink.autoplay.summon.StowStyle;
import dev.phonelink.autoplay.summon.SummonConfig;
import dev.phonelink.autoplay.summon.SummonStyle;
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
 * Tabbed PhoneLink VR settings screen, shown under Visor Settings -> Addons.
 * All changes apply immediately and are saved when a slider is released, a cycle value changes,
 * a button is pressed, or the screen closes.
 */
final class PhoneVrSettingsScreen extends Screen {
    private static final String[] TABS = {"Hand", "Display", "Input", "Controls", "Summon"};
    private static final String[] BIND_LABELS = {"Summon", "Put away", "Switch hand", "Reset position", "Open / Close"};
    private static final String[] BIND_ACTIONS = {"summon", "putAway", "switchHand", "reset", "toggle"};

    private final Screen backScreen;
    private int page;
    private int panelX;
    private int panelW;
    private int contentY;

    PhoneVrSettingsScreen(Screen backScreen) {
        super(Component.literal("The Phone Mod VR Settings"));
        this.backScreen = backScreen;
    }

    @Override
    protected void init() {
        layout();
    }

    @Override
    public void rebuildWidgets() {
        super.rebuildWidgets();
    }

    private void layout() {
        panelW = Math.min(380, Math.max(260, this.width - 24));
        panelX = (this.width - panelW) / 2;
        contentY = 58;
        int footerY = this.height - 26;

        int tabGap = 4;
        int tabW = (panelW - tabGap * (TABS.length - 1)) / TABS.length;
        for (int i = 0; i < TABS.length; i++) {
            final int index = i;
            String label = (i == page ? "[ " + TABS[i] + " ]" : TABS[i]);
            addRenderableWidget(Button.builder(Component.literal(label), b -> {
                page = index;
                rebuildWidgets();
            }).bounds(panelX + i * (tabW + tabGap), 30, tabW, 18).build());
        }

        switch (page) {
            case 0 -> layoutHand();
            case 1 -> layoutDisplay();
            case 2 -> layoutInput();
            case 3 -> layoutControls();
            default -> layoutSummon();
        }

        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
                .bounds(panelX + panelW - 92, footerY, 92, 18).build());
        addRenderableWidget(Button.builder(Component.literal("Reset all defaults"), b -> {
            PhoneVrConfig.resetDefaults();
            PhoneVrConfig.save();
            SummonConfig.resetDefaults();
            SummonConfig.save();
            rebuildWidgets();
        }).bounds(panelX, footerY, 130, 18).build());
    }

    private void layoutHand() {
        int gap = 4;
        int colW = (panelW - gap) / 2;
        int rowH = 20;
        int row = contentY;

        addEnumCycle(panelX, row, colW, rowH, "Holding hand", () -> PhoneVrConfig.hand,
                PhoneVrConfig.HandSide.values(), h -> h == PhoneVrConfig.HandSide.LEFT ? "Left hand" : "Right hand",
                v -> PhoneVrConfig.hand = v);
        addSlider(panelX + colW + gap, row, colW, rowH, "Phone scale", 0.5F, 3.0F, PhoneVrConfig.scale,
                v -> PhoneVrConfig.scale = v);
        row += rowH + gap;

        addSlider(panelX, row, colW, rowH, "Grip offset X (m)", -0.10F, 0.10F, PhoneVrConfig.gripOffsetX,
                v -> PhoneVrConfig.gripOffsetX = v);
        addSlider(panelX + colW + gap, row, colW, rowH, "Grip offset Y (m)", -0.10F, 0.10F, PhoneVrConfig.gripOffsetY,
                v -> PhoneVrConfig.gripOffsetY = v);
        row += rowH + gap;

        addSlider(panelX, row, colW, rowH, "Grip offset Z (m)", -0.10F, 0.10F, PhoneVrConfig.gripOffsetZ,
                v -> PhoneVrConfig.gripOffsetZ = v);
        addSlider(panelX + colW + gap, row, colW, rowH, "Grip rotation X", -90F, 90F, PhoneVrConfig.gripRotX,
                v -> PhoneVrConfig.gripRotX = v);
        row += rowH + gap;

        addSlider(panelX, row, colW, rowH, "Grip rotation Y", -90F, 90F, PhoneVrConfig.gripRotY,
                v -> PhoneVrConfig.gripRotY = v);
        addSlider(panelX + colW + gap, row, colW, rowH, "Grip rotation Z", -90F, 90F, PhoneVrConfig.gripRotZ,
                v -> PhoneVrConfig.gripRotZ = v);
        row += rowH + gap;

        addRenderableWidget(Button.builder(Component.literal("Reset grip position / rotation / scale"), b -> {
            PhoneVrConfig.resetPosition();
            rebuildWidgets();
        }).bounds(panelX, row, panelW, rowH).build());
    }

    private void layoutDisplay() {
        int gap = 4;
        int colW = (panelW - gap) / 2;
        int rowH = 20;
        int row = contentY;

        addEnumCycle(panelX, row, colW, rowH, "Phone appearance", () -> PhoneVrConfig.appearance,
                PhoneVrConfig.PhoneAppearance.values(), a -> a.label, v -> PhoneVrConfig.appearance = v);
        addEnumCycle(panelX + colW + gap, row, colW, rowH, "Fallback case", () -> PhoneVrConfig.caseStyle,
                PhoneVrConfig.CaseStyle.values(), c -> c.label, v -> PhoneVrConfig.caseStyle = v);
        row += rowH + gap;

        addSlider(panelX, row, colW, rowH, "Screen brightness", 0.25F, 1.0F, PhoneVrConfig.brightness,
                v -> PhoneVrConfig.brightness = v);
        addSlider(panelX + colW + gap, row, colW, rowH, "Auto-dim after (s, 0=off)", 0F, 120F, PhoneVrConfig.autoDimSeconds,
                v -> PhoneVrConfig.autoDimSeconds = Math.round(v));
        row += rowH + gap;

        addEnumCycle(panelX, row, panelW, rowH, "Display behavior", () -> PhoneVrConfig.displayBehavior,
                PhoneVrConfig.DisplayBehavior.values(), d -> d.label, v -> PhoneVrConfig.displayBehavior = v);
    }

    private void layoutInput() {
        int gap = 4;
        int colW = (panelW - gap) / 2;
        int rowH = 20;
        int row = contentY;

        addBoolCycle(panelX, row, colW, rowH, "Controller ray interaction", PhoneVrConfig.rayInteraction,
                v -> PhoneVrConfig.rayInteraction = v);
        addBoolCycle(panelX + colW + gap, row, colW, rowH, "Direct screen interaction", PhoneVrConfig.directInteraction,
                v -> PhoneVrConfig.directInteraction = v);
        row += rowH + gap;

        addBoolCycle(panelX, row, colW, rowH, "Hand-tracking finger pointer", PhoneVrConfig.handTracking,
                v -> PhoneVrConfig.handTracking = v);
        addBoolCycle(panelX + colW + gap, row, colW, rowH, "Haptic feedback", PhoneVrConfig.haptics,
                v -> PhoneVrConfig.haptics = v);
        row += rowH + gap;

        addSlider(panelX, row, colW, rowH, "Interaction sensitivity", 0.4F, 2.5F, PhoneVrConfig.sensitivity,
                v -> PhoneVrConfig.sensitivity = v);
        addBoolCycle(panelX + colW + gap, row, colW, rowH, "Suspend VisorEssentials inventory while held",
                PhoneVrConfig.suspendOffhandInventory, v -> PhoneVrConfig.suspendOffhandInventory = v);
        row += rowH + gap;

        addBoolCycle(panelX, row, panelW, rowH, "Show holding hand while phone is open",
                PhoneVrConfig.showHoldingHand, v -> PhoneVrConfig.showHoldingHand = v);
    }

    private void layoutControls() {
        int rowH = 20;
        int row = contentY;
        VRInteractionProfileType active = null;
        try {
            active = VisorAPI.client().getInputManager().getActiveProfile();
        } catch (Throwable ignored) {
        }
        String profileType = active == null ? "" : active.name();
        int colW = panelW;
        for (int i = 0; i < BIND_ACTIONS.length; i++) {
            final String action = BIND_ACTIONS[i];
            List<String> options = bindingOptions(action, active, profileType);
            String defaultId = PhoneVrConfig.defaultBinding(action, profileType);
            CycleButton<String> button = CycleButton.<String>builder(
                            id -> Component.literal(id.isEmpty() ? "Auto (" + (defaultId.isEmpty() ? "none" : defaultId) + ")" : id),
                            () -> PhoneVrConfig.binding(action))
                    .withValues(options)
                    .create(panelX, row, colW, rowH, Component.literal(BIND_LABELS[i]), (btn, value) -> {
                        PhoneVrConfig.setBinding(action, value);
                        PhoneVrConfig.save();
                    });
            addRenderableWidget(button);
            row += rowH + 3;
        }
        String profileNote = active == null ? "No active controller profile detected" : "Profile: " + active.name();
        addRenderableWidget(Button.builder(Component.literal(profileNote), b -> rebuildWidgets())
                .bounds(panelX, row + 2, colW, 16).build());
    }

    private void layoutSummon() {
        int gap = 4;
        int colW = (panelW - gap) / 2;
        int rowH = 18;
        int row = contentY;
        int step = rowH + 3;

        addEnumCycle(panelX, row, colW, rowH, "Summon style", () -> SummonConfig.summonStyle,
                SummonStyle.values(), s -> s.label, v -> SummonConfig.summonStyle = v);
        addEnumCycle(panelX + colW + gap, row, colW, rowH, "Put-away style", () -> SummonConfig.stowStyle,
                StowStyle.values(), s -> s.label, v -> SummonConfig.stowStyle = v);
        row += step;

        addSlider(panelX, row, colW, rowH, "Summon speed", SummonConfig.MIN_SPEED, SummonConfig.MAX_SPEED, SummonConfig.summonSpeed,
                v -> SummonConfig.summonSpeed = v);
        addSlider(panelX + colW + gap, row, colW, rowH, "Summon duration sx", SummonConfig.MIN_DURATION, SummonConfig.MAX_DURATION, SummonConfig.summonDuration,
                v -> SummonConfig.summonDuration = v);
        row += step;

        addSlider(panelX, row, colW, rowH, "Summon distance sx", SummonConfig.MIN_DISTANCE, SummonConfig.MAX_DISTANCE, SummonConfig.summonDistance,
                v -> SummonConfig.summonDistance = v);
        addSlider(panelX + colW + gap, row, colW, rowH, "Summon rotation sx", SummonConfig.MIN_ROTATION, SummonConfig.MAX_ROTATION, SummonConfig.summonRotation,
                v -> SummonConfig.summonRotation = v);
        row += step;

        addSlider(panelX, row, colW, rowH, "Stow speed", SummonConfig.MIN_SPEED, SummonConfig.MAX_SPEED, SummonConfig.stowSpeed,
                v -> SummonConfig.stowSpeed = v);
        addSlider(panelX + colW + gap, row, colW, rowH, "Stow duration sx", SummonConfig.MIN_DURATION, SummonConfig.MAX_DURATION, SummonConfig.stowDuration,
                v -> SummonConfig.stowDuration = v);
        row += step;

        addSlider(panelX, row, colW, rowH, "Stow distance sx", SummonConfig.MIN_DISTANCE, SummonConfig.MAX_DISTANCE, SummonConfig.stowDistance,
                v -> SummonConfig.stowDistance = v);
        addSlider(panelX + colW + gap, row, colW, rowH, "Stow rotation sx", SummonConfig.MIN_ROTATION, SummonConfig.MAX_ROTATION, SummonConfig.stowRotation,
                v -> SummonConfig.stowRotation = v);
        row += step;

        addSlider(panelX, row, colW, rowH, "Smoothing", 0.0F, 1.0F, SummonConfig.smoothing,
                v -> SummonConfig.smoothing = v);
        addBoolCycle(panelX + colW + gap, row, colW, rowH, "Reduced motion", SummonConfig.reducedMotion,
                v -> SummonConfig.reducedMotion = v);
        row += step;

        addSlider(panelX, row, colW, rowH, "Screen wake timing", 0.0F, 1.0F, SummonConfig.wakeTiming,
                v -> SummonConfig.wakeTiming = v);
        addSlider(panelX + colW + gap, row, colW, rowH, "Screen off timing", 0.05F, 1.0F, SummonConfig.shutdownTiming,
                v -> SummonConfig.shutdownTiming = v);
        row += step;

        addSlider(panelX, row, colW, rowH, "Effect intensity", 0.0F, 1.0F, SummonConfig.effectIntensity,
                v -> SummonConfig.effectIntensity = v);
        addBoolCycle(panelX + colW + gap, row, colW, rowH, "Decor effects", SummonConfig.effectsEnabled,
                v -> SummonConfig.effectsEnabled = v);
    }

    private static List<String> bindingOptions(String action, VRInteractionProfileType active, String profileType) {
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
                    SummonConfig.save();
                });
        addRenderableWidget(button);
    }

    private void addBoolCycle(int x, int y, int w, int h, String label, boolean initial, Consumer<Boolean> setter) {
        CycleButton<Boolean> button = CycleButton.onOffBuilder(initial)
                .create(x, y, w, h, Component.literal(label), (btn, value) -> {
                    setter.accept(value);
                    PhoneVrConfig.save();
                    SummonConfig.save();
                });
        addRenderableWidget(button);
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
                        : String.format(Locale.ROOT, "%.3f", v);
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
                SummonConfig.save();
            }
        });
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        g.centeredText(this.font, "The Phone Mod VR Settings", this.width / 2, 10, 0xFFFFFFFF);
        String hint = switch (page) {
            case 0 -> "Pick the holding hand and fine-tune the grip pose. Reposition in VR with the Reposition binding.";
            case 1 -> "Choose the phone finish, case, screen brightness and auto-dim behaviour.";
            case 2 -> "Ray and direct touch work with the hand that is NOT holding the phone.";
            case 3 -> "Cycle each binding through buttons of the active controller profile. Auto uses the profile default.";
            default -> "Summon and put-away styles, speed, distance, rotation, timing and comfort. Pick styles in Style > Summon.";
        };
        g.centeredText(this.font, hint, this.width / 2, 18, 0xFFB8C4D6);
        g.centeredText(this.font, "Saved to config/phonelink-extension/vr.properties", this.width / 2, this.height - 12, 0xFF8793A6);
    }

    @Override
    public void onClose() {
        PhoneVrConfig.save();
        SummonConfig.save();
        McVersionClientUtils.setScreen(backScreen);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
