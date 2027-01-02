package dev.phonelink.autoplay.vr;

import dev.phonelink.autoplay.DebugLog;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Locale;
import java.util.Properties;

/**
 * Persisted PhoneLink VR preferences. This class has no Visor dependencies so it can be loaded
 * (and tested) on desktop installs.
 */
public final class PhoneVrConfig {
    private static final long MAX_CONFIG_BYTES = 64L * 1024L;

    public enum HandSide {
        LEFT, RIGHT;

        public HandSide opposite() {
            return this == LEFT ? RIGHT : LEFT;
        }
    }

    public enum PhoneAppearance {
        TITANIUM_GREY("Titanium Grey"),
        GRAPHITE("Graphite"),
        SILVER("Silver"),
        MIDNIGHT_BLUE("Midnight Blue"),
        ROSE_GOLD("Rose Gold");

        public final String label;

        PhoneAppearance(String label) {
            this.label = label;
        }
    }

    public enum CaseStyle {
        NONE("No case"),
        CLEAR("Clear case"),
        BLACK("Black bumper"),
        NAVY("Navy bumper"),
        LEATHER_BROWN("Leather brown");

        public final String label;

        CaseStyle(String label) {
            this.label = label;
        }
    }

    public enum DisplayBehavior {
        WAKE_ON_SUMMON("Wake on summon"),
        ALWAYS_ON("Always on while held");

        public final String label;

        DisplayBehavior(String label) {
            this.label = label;
        }
    }

    public enum InteractionMode {
        DIRECT_TOUCH("Direct Touch"),
        CONTROLLER_RAY("Controller Ray"),
        HYBRID("Hybrid");

        public final String label;

        InteractionMode(String label) {
            this.label = label;
        }
    }

    /** Phone display resolutions. The physical phone screen is exactly 1:2 (width:height). */
    public enum DisplayResolution {
        LOW("Low", 384, 768),
        MEDIUM("Medium", 576, 1152),
        HIGH("High", 768, 1536),
        ULTRA("Ultra", 1152, 2304),
        CUSTOM("Custom", 0, 0);

        public final String label;
        public final int width;
        public final int height;

        DisplayResolution(String label, int width, int height) {
            this.label = label;
            this.width = width;
            this.height = height;
        }
    }

    public enum DisplayFilter {
        LINEAR("Smooth (linear)"),
        NEAREST("Crisp (nearest)");

        public final String label;

        DisplayFilter(String label) {
            this.label = label;
        }
    }

    public enum DisplayAntiAliasing {
        OFF("Off", 1),
        SSAA_2X("2x SSAA", 2);

        public final String label;
        public final int factor;

        DisplayAntiAliasing(String label, int factor) {
            this.label = label;
            this.factor = factor;
        }
    }

    public enum DisplayResolutionMode {
        STABLE("Stable quality"),
        DYNAMIC("Dynamic resolution");

        public final String label;

        DisplayResolutionMode(String label) {
            this.label = label;
        }
    }

    // Hand settings
    public static HandSide hand = HandSide.LEFT;
    public static float gripOffsetX = 0.006F;
    public static float gripOffsetY = 0.030F;
    public static float gripOffsetZ = -0.020F;
    public static float gripRotX = -22.0F;
    public static float gripRotY = 14.0F;
    public static float gripRotZ = 0.0F;

    // Master switch for the VR phone
    public static boolean enabled = true;

    // Appearance / display
    public static float scale = 2.0F;
    public static PhoneAppearance appearance = PhoneAppearance.TITANIUM_GREY;
    public static CaseStyle caseStyle = CaseStyle.NONE;
    public static float brightness = 0.90F;
    public static DisplayBehavior displayBehavior = DisplayBehavior.WAKE_ON_SUMMON;
    public static int autoDimSeconds = 0;

    // Shared flat/VR display quality (one authoritative set, saved in vr.properties).
    public static DisplayResolution displayResolution = DisplayResolution.HIGH;
    public static int displayCustomWidth = 768;
    public static int displayCustomHeight = 1536;
    public static float displayRenderScale = 1.0F;
    public static DisplayFilter displayFilter = DisplayFilter.LINEAR;
    public static DisplayAntiAliasing displayAntiAliasing = DisplayAntiAliasing.OFF;
    public static DisplayResolutionMode displayResolutionMode = DisplayResolutionMode.STABLE;

    // Interaction
    public static InteractionMode interactionMode = InteractionMode.DIRECT_TOUCH;
    public static boolean rayInteraction = true;
    public static boolean directInteraction = true;
    public static boolean handTracking = true;
    public static boolean touchWithHoldingHand = false;
    public static boolean haptics = true;
    public static float sensitivity = 1.0F;
    public static float hapticStrength = 1.0F;
    public static boolean suspendOffhandInventory = true;
    public static boolean showHoldingHand = false;

    // Camera tracking
    public static boolean rearCameraHeadTracking = true;
    public static boolean selfieCameraPhoneTracking = true;

    // VR performance
    public static int cameraPassFps = 15;
    public static int cameraPreviewFps = 20;

    // Controller bindings; blank means "use the default for the active controller profile".
    public static String bindSummon = "";
    public static String bindPutAway = "";
    public static String bindSwitchHand = "";
    public static String bindReposition = "";
    public static String bindReset = "";
    public static String bindToggle = "";
    /** Incremented whenever settings are saved, so the runtime refreshes cached bindings. */
    public static volatile int revision;

    private PhoneVrConfig() {
    }

    private static Path file() {
        try {
            return FabricLoader.getInstance().getConfigDir()
                    .resolve("phonelink-extension")
                    .resolve("vr.properties");
        } catch (Throwable t) {
            return null;
        }
    }

    public static void load() {
        resetDefaults();
        Path path = file();
        try {
            if (path == null || !Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
                    || Files.isSymbolicLink(path) || Files.size(path) > MAX_CONFIG_BYTES) {
                return;
            }
            Properties p = new Properties();
            try (InputStream in = Files.newInputStream(path)) {
                p.load(in);
            }
            apply(p);
        } catch (Throwable ignored) {
            resetDefaults();
        }
    }

    public static void resetDefaults() {
        enabled = true;
        hand = HandSide.LEFT;
        gripOffsetX = 0.006F;
        gripOffsetY = 0.030F;
        gripOffsetZ = -0.020F;
        gripRotX = -22.0F;
        gripRotY = 14.0F;
        gripRotZ = 0.0F;
        scale = 2.0F;
        appearance = PhoneAppearance.TITANIUM_GREY;
        caseStyle = CaseStyle.NONE;
        brightness = 0.90F;
        displayBehavior = DisplayBehavior.WAKE_ON_SUMMON;
        autoDimSeconds = 0;
        resetDisplayDefaults();
        interactionMode = InteractionMode.DIRECT_TOUCH;
        rayInteraction = true;
        directInteraction = true;
        handTracking = true;
        touchWithHoldingHand = false;
        haptics = true;
        sensitivity = 1.0F;
        hapticStrength = 1.0F;
        suspendOffhandInventory = true;
        showHoldingHand = false;
        rearCameraHeadTracking = true;
        selfieCameraPhoneTracking = true;
        cameraPassFps = 15;
        cameraPreviewFps = 20;
        bindSummon = "";
        bindPutAway = "";
        bindSwitchHand = "";
        bindReposition = "";
        bindReset = "";
        bindToggle = "";
    }

    /** Restores only the shared display-quality settings to their defaults. */
    public static void resetDisplayDefaults() {
        brightness = 0.90F;
        displayResolution = DisplayResolution.HIGH;
        displayCustomWidth = 768;
        displayCustomHeight = 1536;
        displayRenderScale = 1.0F;
        displayFilter = DisplayFilter.LINEAR;
        displayAntiAliasing = DisplayAntiAliasing.OFF;
        displayResolutionMode = DisplayResolutionMode.STABLE;
    }

    public static void resetPosition() {
        gripOffsetX = 0.006F;
        gripOffsetY = 0.030F;
        gripOffsetZ = -0.020F;
        gripRotX = -22.0F;
        gripRotY = 14.0F;
        gripRotZ = 0.0F;
        scale = 2.0F;
        save();
    }

    public static void save() {
        revision++;
        Path path = file();
        if (path == null) {
            return;
        }
        saveTo(path);
        DebugLog.log("VR-CONFIG", "Saved rev=" + revision + " enabled=" + enabled
                + " hand=" + hand + " mode=" + interactionMode + " scale=" + scale
                                + " brightness=" + brightness
                + " display=" + displayResolution + "@" + displayRenderScale
                + " passFps=" + cameraPassFps
                + " previewFps=" + cameraPreviewFps);
    }

    public static void saveTo(Path path) {
        try {
            if (path == null || Files.isSymbolicLink(path)) {
                return;
            }
            Path parent = path.getParent();
            if (parent == null) {
                return;
            }
            Files.createDirectories(parent);
            Properties p = toProperties();
            Path tmp = Files.createTempFile(parent, "phonelink-vr-", ".tmp");
            try {
                restrictOwnerOnly(tmp);
                try (OutputStream out = Files.newOutputStream(tmp)) {
                    p.store(out, "The Phone Mod VR settings");
                }
                try {
                    Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(tmp);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void restrictOwnerOnly(Path path) {
        try {
            Files.setPosixFilePermissions(path, PosixFilePermissions.fromString("rw-------"));
        } catch (IOException | UnsupportedOperationException ignored) {
        }
    }

    public static Properties toProperties() {
        Properties p = new Properties();
        p.setProperty("hand", hand.name());
        p.setProperty("phone.enabled", Boolean.toString(enabled));
        // Shared fields
        p.setProperty("interaction.mode", interactionMode.name());
        p.setProperty("interaction.ray", Boolean.toString(rayInteraction));
        p.setProperty("interaction.direct", Boolean.toString(directInteraction));
        p.setProperty("interaction.handTracking", Boolean.toString(handTracking));
        p.setProperty("interaction.holdHandTouch", Boolean.toString(touchWithHoldingHand));
        p.setProperty("interaction.haptics", Boolean.toString(haptics));
        p.setProperty("interaction.sensitivity", fmt(sensitivity));
        p.setProperty("interaction.hapticStrength", fmt(hapticStrength));
        p.setProperty("compat.suspendOffhandInventory", Boolean.toString(suspendOffhandInventory));
        p.setProperty("hand.showWhileOpen", Boolean.toString(showHoldingHand));
        p.setProperty("camera.rearHeadTracking", Boolean.toString(rearCameraHeadTracking));
        p.setProperty("camera.selfiePhoneTracking", Boolean.toString(selfieCameraPhoneTracking));
        p.setProperty("performance.cameraPassFps", Integer.toString(cameraPassFps));
        p.setProperty("performance.cameraPreviewFps", Integer.toString(cameraPreviewFps));
        p.setProperty("binding.summon", bindSummon);
        p.setProperty("binding.putAway", bindPutAway);
        p.setProperty("binding.switchHand", bindSwitchHand);
        p.setProperty("binding.reposition", bindReposition);
        p.setProperty("binding.reset", bindReset);
        p.setProperty("binding.toggle", bindToggle);
        p.setProperty("grip.offset.x", fmt(gripOffsetX));
        p.setProperty("grip.offset.y", fmt(gripOffsetY));
        p.setProperty("grip.offset.z", fmt(gripOffsetZ));
        p.setProperty("grip.rotation.x", fmt(gripRotX));
        p.setProperty("grip.rotation.y", fmt(gripRotY));
        p.setProperty("grip.rotation.z", fmt(gripRotZ));
        p.setProperty("phone.scale", fmt(scale));
        p.setProperty("appearance", appearance.name());
        p.setProperty("case", caseStyle.name());
        p.setProperty("screen.brightness", fmt(brightness));
        p.setProperty("display.behavior", displayBehavior.name());
        p.setProperty("display.autoDimSeconds", Integer.toString(autoDimSeconds));
        p.setProperty("screen.resolution", displayResolution.name());
        p.setProperty("screen.customWidth", Integer.toString(displayCustomWidth));
        p.setProperty("screen.customHeight", Integer.toString(displayCustomHeight));
        p.setProperty("screen.renderScale", fmt(displayRenderScale));
        p.setProperty("screen.filter", displayFilter.name());
        p.setProperty("screen.antiAliasing", displayAntiAliasing.name());
        p.setProperty("screen.resolutionMode", displayResolutionMode.name());
        return p;
    }

    public static void apply(Properties p) {
        resetDefaults();
        // Shared fields
        enabled = parseBool(p, "phone.enabled", true);
        hand = parseEnum(p.getProperty("hand"), HandSide.class, HandSide.LEFT);
        interactionMode = parseEnum(p.getProperty("interaction.mode"), InteractionMode.class, InteractionMode.DIRECT_TOUCH);
        rayInteraction = parseBool(p, "interaction.ray", true);
        directInteraction = parseBool(p, "interaction.direct", true);
        handTracking = parseBool(p, "interaction.handTracking", true);
        touchWithHoldingHand = parseBool(p, "interaction.holdHandTouch", false);
        haptics = parseBool(p, "interaction.haptics", true);
        sensitivity = clampFloat(p, "interaction.sensitivity", 1.0F, 0.4F, 2.5F);
        hapticStrength = clampFloat(p, "interaction.hapticStrength", 1.0F, 0.0F, 1.0F);
        suspendOffhandInventory = parseBool(p, "compat.suspendOffhandInventory", true);
        showHoldingHand = parseBool(p, "hand.showWhileOpen", false);
        rearCameraHeadTracking = parseBool(p, "camera.rearHeadTracking", true);
        selfieCameraPhoneTracking = parseBool(p, "camera.selfiePhoneTracking", true);
        cameraPassFps = clampInt(p, "performance.cameraPassFps", 15, 5, 60);
        cameraPreviewFps = clampInt(p, "performance.cameraPreviewFps", 20, 5, 60);
        bindSummon = cleanBinding(p.getProperty("binding.summon"));
        bindPutAway = cleanBinding(p.getProperty("binding.putAway"));
        bindSwitchHand = cleanBinding(p.getProperty("binding.switchHand"));
        bindReposition = cleanBinding(p.getProperty("binding.reposition"));
        bindReset = cleanBinding(p.getProperty("binding.reset"));
        bindToggle = cleanBinding(p.getProperty("binding.toggle"));
        gripOffsetX = clampFloat(p, "grip.offset.x", gripOffsetX, -0.25F, 0.25F);
        gripOffsetY = clampFloat(p, "grip.offset.y", gripOffsetY, -0.25F, 0.25F);
        gripOffsetZ = clampFloat(p, "grip.offset.z", gripOffsetZ, -0.25F, 0.25F);
        gripRotX = clampFloat(p, "grip.rotation.x", gripRotX, -180.0F, 180.0F);
        gripRotY = clampFloat(p, "grip.rotation.y", gripRotY, -180.0F, 180.0F);
        gripRotZ = clampFloat(p, "grip.rotation.z", gripRotZ, -180.0F, 180.0F);
        scale = clampFloat(p, "phone.scale", scale, 0.5F, 3.0F);
        appearance = parseEnum(p.getProperty("appearance"), PhoneAppearance.class, appearance);
        caseStyle = parseEnum(p.getProperty("case"), CaseStyle.class, caseStyle);
        brightness = clampFloat(p, "screen.brightness", brightness, 0.25F, 1.0F);
        displayBehavior = parseEnum(p.getProperty("display.behavior"), DisplayBehavior.class, displayBehavior);
        autoDimSeconds = clampInt(p, "display.autoDimSeconds", autoDimSeconds, 0, 600);
        displayResolution = parseEnum(p.getProperty("screen.resolution"), DisplayResolution.class, displayResolution);
        displayCustomWidth = clampInt(p, "screen.customWidth", displayCustomWidth, 160, 1600);
        displayCustomHeight = clampInt(p, "screen.customHeight", displayCustomHeight, 320, 3200);
        displayRenderScale = clampFloat(p, "screen.renderScale", displayRenderScale, 0.5F, 2.0F);
        displayFilter = parseEnum(p.getProperty("screen.filter"), DisplayFilter.class, displayFilter);
        displayAntiAliasing = parseEnum(p.getProperty("screen.antiAliasing"), DisplayAntiAliasing.class, displayAntiAliasing);
        displayResolutionMode = parseEnum(p.getProperty("screen.resolutionMode"), DisplayResolutionMode.class, displayResolutionMode);
    }

    public static float mirroredOffsetX() {
        return hand == HandSide.LEFT ? gripOffsetX : -gripOffsetX;
    }

    public static float mirroredRotationY() {
        return hand == HandSide.LEFT ? gripRotY : -gripRotY;
    }

    public static float mirroredRotationZ() {
        return hand == HandSide.LEFT ? gripRotZ : -gripRotZ;
    }

    public static String binding(String action) {
        String configured = switch (action) {
            case "summon" -> bindSummon;
            case "putAway" -> bindPutAway;
            case "switchHand" -> bindSwitchHand;
            case "reposition" -> bindReposition;
            case "reset" -> bindReset;
            case "toggle" -> bindToggle;
            default -> "";
        };
        return configured == null ? "" : configured.trim();
    }

    public static void setBinding(String action, String id) {
        String value = cleanBinding(id);
        switch (action) {
            case "summon" -> bindSummon = value;
            case "putAway" -> bindPutAway = value;
            case "switchHand" -> bindSwitchHand = value;
            case "reposition" -> bindReposition = value;
            case "reset" -> bindReset = value;
            case "toggle" -> bindToggle = value;
            default -> {
            }
        }
    }

    /**
     * Default controller buttons for an action, chosen per profile. These are best-effort defaults;
     * players can rebind every action in the The Phone Mod VR settings page.
     */
    public static String defaultBinding(String action, String profileType) {
        if ("toggle".equals(action)) {
            // The menu button (three lines) on the left controller opens and closes the phone.
            return "button.menu";
        }
        if ("reset".equals(action) || "reposition".equals(action)) {
            // No default key for resetting or repositioning the phone.
            return "";
        }
        String profile = profileType == null ? "" : profileType.toUpperCase(Locale.ROOT);
        return switch (profile) {
            case "OCULUS_TOUCH" -> switch (action) {
                case "summon" -> "button.x";
                // No default put-away button: the A button is Visor's right mouse click and
                // must not close the phone.
                case "putAway" -> "";
                case "switchHand" -> "button.thumbrest.touch.left";
                case "reposition" -> "button.thumbrest.touch.right";
                case "reset" -> "button.y";
                default -> "";
            };
            case "VALVE_INDEX" -> switch (action) {
                case "summon" -> "button.a.left";
                case "putAway" -> "button.a.right";
                case "switchHand" -> "button.grip.left";
                case "reposition" -> "button.grip.right";
                case "reset" -> "button.trigger.click.left";
                default -> "";
            };
            case "STEAM_FRAME" -> switch (action) {
                case "summon" -> "button.dpad.left";
                case "putAway" -> "button.dpad.right";
                case "switchHand" -> "button.trigger.click.left";
                case "reposition" -> "button.trigger.click.right";
                case "reset" -> "button.view";
                default -> "";
            };
            case "VIVE" -> switch (action) {
                case "summon" -> "button.trigger.click.left";
                case "putAway" -> "button.trigger.click.right";
                case "switchHand" -> "button.menu.left";
                case "reposition" -> "button.menu.right";
                case "reset" -> "button.system.left";
                default -> "";
            };
            case "VIVE_COSMOS" -> switch (action) {
                case "summon" -> "button.x";
                case "putAway" -> "button.a";
                case "switchHand" -> "button.menu";
                case "reposition" -> "button.shoulder.left";
                case "reset" -> "button.shoulder.right";
                default -> "";
            };
            case "HP_MIXED_REALITY" -> switch (action) {
                case "summon" -> "button.x";
                case "putAway" -> "button.a";
                case "switchHand" -> "button.menu.left";
                case "reposition" -> "button.menu.right";
                case "reset" -> "button.grip.left";
                default -> "";
            };
            case "WINDOWS_MOTION" -> switch (action) {
                case "summon" -> "button.menu.right";
                case "putAway" -> "button.menu.left";
                case "switchHand" -> "button.trackpad.touch.right";
                case "reposition" -> "button.trackpad.touch.left";
                case "reset" -> "button.grip.right";
                default -> "";
            };
            default -> switch (action) {
                case "summon" -> "button.x";
                case "putAway" -> "button.a";
                case "switchHand" -> "button.grip.left";
                case "reposition" -> "button.grip.right";
                case "reset" -> "button.menu.left";
                default -> "";
            };
        };
    }

    public static String resolvedBinding(String action, String profileType) {
        String configured = binding(action);
        return configured.isEmpty() ? defaultBinding(action, profileType) : configured;
    }

    private static String cleanBinding(String value) {
        if (value == null) {
            return "";
        }
        String v = value.trim();
        if (v.length() > 64) {
            v = v.substring(0, 64);
        }
        return v;
    }

    private static String fmt(float value) {
        return Float.toString(value);
    }

    private static float clampFloat(Properties p, String key, float fallback, float min, float max) {
        String v = p.getProperty(key);
        if (v == null) {
            return fallback;
        }
        try {
            float f = Float.parseFloat(v.trim());
            if (!Float.isFinite(f)) {
                return fallback;
            }
            return Math.max(min, Math.min(max, f));
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static int clampInt(Properties p, String key, int fallback, int min, int max) {
        String v = p.getProperty(key);
        if (v == null) {
            return fallback;
        }
        try {
            int i = Integer.parseInt(v.trim());
            return Math.max(min, Math.min(max, i));
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static boolean parseBool(Properties p, String key, boolean fallback) {
        String v = p.getProperty(key);
        if (v == null) {
            return fallback;
        }
        v = v.trim();
        if ("true".equalsIgnoreCase(v)) {
            return true;
        }
        if ("false".equalsIgnoreCase(v)) {
            return false;
        }
        return fallback;
    }

    private static <E extends Enum<E>> E parseEnum(String value, Class<E> type, E fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            return fallback;
        }
    }
}
