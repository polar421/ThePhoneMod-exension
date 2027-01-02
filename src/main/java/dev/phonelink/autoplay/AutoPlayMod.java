package dev.phonelink.autoplay;

import com.mojang.blaze3d.platform.InputConstants;
import dev.phonelink.autoplay.nav.NavigatorManager;
import dev.phonelink.autoplay.vr.PhoneVrConfig;
import dev.phonelink.autoplay.vr.PhoneVrHook;
import dev.phonelink.autoplay.vr.VrBridge;
import dev.phonelink.autoplay.vr.VrControlSink;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public final class AutoPlayMod implements ClientModInitializer {
    public static final String MOD_ID = "phonelink_autoplay";
    public static KeyMapping toggleKey;
    private static KeyMapping vrSummonKey;
    private static KeyMapping vrPutAwayKey;
    private static KeyMapping vrSwitchHandKey;
    private static KeyMapping vrRepositionKey;
    private static KeyMapping vrResetPositionKey;
    private static KeyMapping.Category category;
    private static KeyMapping.Category vrCategory;

    private static KeyMapping.Category category() {
        if (category == null) {
            category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "autoplay"));
        }
        return category;
    }

    private static KeyMapping.Category vrCategory() {
        if (vrCategory == null) {
            vrCategory = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "vr"));
        }
        return vrCategory;
    }

    private static KeyMapping registerVrKey(String name, int key) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping(name, key, vrCategory()));
    }

    @Override
    public void onInitializeClient() {
        DebugLog.load();
        AutoPlayConfig.load();
        ScorePrivacyConfig.load();
        NavigatorManager.init();
        PhoneVrConfig.load();
        PhoneVrHook.installIfAvailable();
        toggleKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.phonelink_autoplay.toggle",
                297,
                category()
        ));
        // Register desktop keys only when Visor is installed, so pure desktop installs stay untouched.
        if (FabricLoader.getInstance().isModLoaded("visor")) {
            vrSummonKey = registerVrKey("key.phonelink_autoplay.vr_summon", InputConstants.KEY_V);
            vrPutAwayKey = registerVrKey("key.phonelink_autoplay.vr_put_away", InputConstants.KEY_B);
            vrSwitchHandKey = registerVrKey("key.phonelink_autoplay.vr_switch_hand", InputConstants.KEY_H);
            vrRepositionKey = registerVrKey("key.phonelink_autoplay.vr_reposition", InputConstants.KEY_G);
            vrResetPositionKey = registerVrKey("key.phonelink_autoplay.vr_reset_position", InputConstants.KEY_R);
        }
        DebugLog.log("EXT", "Client initialized (autoPlay=" + AutoPlayConfig.enabled
                + ", autoRedo=" + AutoPlayConfig.autoRedo
                + ", debugLog=" + DebugLog.enabled
                + ", visor=" + FabricLoader.getInstance().isModLoaded("visor") + ")");
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleKey.consumeClick()) {
                AutoPlay.toggle();
            }
            pollVrKeys();
            PurrzleAutoPlay.onClientTick();
            DirectoryAddAll.tick();
            NavigatorManager.tick(client);
        });
    }

    private static void pollVrKeys() {
        if (!VrBridge.isVrSessionActive()) {
            return;
        }
        VrControlSink sink = VrBridge.controlSink();
        if (sink == null) {
            return;
        }
        if (vrSummonKey != null) {
            while (vrSummonKey.consumeClick()) {
                sink.summon();
            }
        }
        if (vrPutAwayKey != null) {
            while (vrPutAwayKey.consumeClick()) {
                sink.putAway();
            }
        }
        if (vrSwitchHandKey != null) {
            while (vrSwitchHandKey.consumeClick()) {
                sink.switchHand();
            }
        }
        if (vrRepositionKey != null) {
            while (vrRepositionKey.consumeClick()) {
                sink.toggleReposition();
            }
        }
        if (vrResetPositionKey != null) {
            while (vrResetPositionKey.consumeClick()) {
                sink.resetPosition();
            }
        }
    }
}
