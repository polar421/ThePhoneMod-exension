package dev.thephonemod.compat;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

public final class CameraView {
    public static final Identifier ID = Identifier.fromNamespaceAndPath("thephonemod", "camera_view");
    private static final Gpu.TargetTexture TEXTURE = new Gpu.TargetTexture();
    private static TextureTarget view;
    private static TextureTarget big;
    private static boolean swapped;

    private CameraView() {
    }

    // always the whole picture, the game's texture copy gets it wrong when it doesn't start at 0, 0
    public static void take(RenderTarget from) {
        int w = from.width;
        int h = from.height;
        if (view == null) {
            view = Gpu.target("thephonemod camera view", w, h);
            TEXTURE.use(view);
            Shims.show(ID, TEXTURE);
        } else if (view.width != w || view.height != h) {
            Gpu.resize(view, w, h);
            TEXTURE.use(view);
        }

        Gpu.copy(from, view);
    }

    public static void begin(int w, int h) {
        if (big == null) {
            big = Gpu.target("thephonemod camera", w, h);
        } else if (big.width != w || big.height != h) {
            try {
                Gpu.resize(big, w, h);
            } catch (RuntimeException | OutOfMemoryError e) {
                big = null;
                throw e;
            }
        }

        Gpu.swap(Compat.mainTarget(), big);
        swapped = true;
        Compat.useMainTarget();
    }

    public static void end() {
        if (swapped) {
            swapped = false;
            Gpu.swap(Compat.mainTarget(), big);
            Compat.useMainTarget();
        }
    }

    public static boolean rest() {
        if (swapped || big == null && view == null) {
            return false;
        }

        if (big != null) {
            big.destroyBuffers();
            big = null;
        }

        boolean had = view != null;
        if (had) {
            Minecraft.getInstance().getTextureManager().release(ID);
            view.destroyBuffers();
            view = null;
        }

        return had;
    }
}
