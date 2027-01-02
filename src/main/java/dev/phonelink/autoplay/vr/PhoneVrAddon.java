package dev.phonelink.autoplay.vr;

import dev.phonelink.autoplay.DebugLog;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.vmstudio.visor.api.VisorAPI;
import org.vmstudio.visor.api.common.addon.VisorAddon;

/** Official Visor addon entry for the PhoneLink handheld smartphone. */
public final class PhoneVrAddon implements VisorAddon {
    public static final String ADDON_ID = "phonelink_vr";
    public static final String MOD_ID = "phonelink_autoplay";
    private static final Logger LOG = LoggerFactory.getLogger("phonelink_autoplay");

    private PhoneVrRuntime runtime;

    @Override
    public void onAddonLoad() {
        runtime = new PhoneVrRuntime();
        VisorAPI.eventBus().registerListener(this, runtime);
        PhoneVrConfig.load();
        LOG.info("The Phone Mod VR addon loaded (handheld smartphone available in VR)");
        DebugLog.log("VR", "VR addon loaded (enabled=" + PhoneVrConfig.enabled
                + " hand=" + PhoneVrConfig.hand
                + " mode=" + PhoneVrConfig.interactionMode + ")");
    }

    @Override
    public @NotNull String getAddonId() {
        return ADDON_ID;
    }

    @Override
    public @NotNull Component getAddonName() {
        return Component.literal("ThePhoneMod-extension");
    }

    @Override
    public @Nullable String getAddonPackagePath() {
        return "dev.phonelink.autoplay.vr";
    }

    @Override
    public @NotNull String getModId() {
        return MOD_ID;
    }

    @Override
    public @Nullable Screen createAddonSettingsScreen(@NotNull Screen backScreen) {
        return new PhoneVrSettingsScreen(backScreen);
    }
}
