package dev.thephonemod.games;

import java.util.List;

/** Small bridge that lets the VR addon build The Phone Mod's own cosmetic geometry. */
public final class PhoneVrCosmeticAccess {
    private PhoneVrCosmeticAccess() {
    }

    /** Builds the desktop topper quads for one item, starting at y = top. */
    public static void topperShape(List<Cosmetics.Quad> out, Cosmetics.Item item, float top, float timeSeconds) {
        Cosmetics.topperShape(out, item, top, timeSeconds);
    }
}
