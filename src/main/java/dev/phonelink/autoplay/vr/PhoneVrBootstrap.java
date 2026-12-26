package dev.phonelink.autoplay.vr;

import org.vmstudio.visor.api.VisorAPI;

/** Loaded only when Visor is installed. Registers the PhoneLink Visor addon. */
public final class PhoneVrBootstrap {
    private PhoneVrBootstrap() {
    }

    public static void install() {
        VisorAPI.registerAddon(new PhoneVrAddon());
    }
}
