package dev.phonelink.autoplay.vr;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Optional Visor entry point. The Visor-dependent bootstrap is loaded reflectively only when the
 * Visor mod is present, so desktop installs never see Visor classes.
 */
public final class PhoneVrHook {
    private static final Logger LOG = LoggerFactory.getLogger("phonelink_autoplay");

    private PhoneVrHook() {
    }

    public static void installIfAvailable() {
        if (!FabricLoader.getInstance().isModLoaded("visor")) {
            return;
        }
        try {
            Class<?> bootstrap = Class.forName("dev.phonelink.autoplay.vr.PhoneVrBootstrap");
            bootstrap.getMethod("install").invoke(null);
        } catch (Throwable t) {
            LOG.warn("The Phone Mod VR integration could not start; desktop PhoneLink remains available", unwrap(t));
        }
    }

    private static Throwable unwrap(Throwable t) {
        Throwable cause = t;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        return cause;
    }
}
