package dev.thephonemod.compat;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

public final class Shims {
    private record Painted(NativeImage pixels, TextureResources to) {
        void drop() {
            this.pixels.close();
            this.to.close();
        }
    }

    private Shims() {
    }

    public static SimpleSoundInstance ui(SoundEvent e, float pitch, float volume) {
        return SimpleSoundInstance.forUI(Holder.direct(e), pitch, volume);
    }

    static SoundEventListener heard(Consumer<SoundInstance> then) {
        return (s, w, range, on) -> then.accept(s);
    }

    public static double mouseX() {
        Minecraft mc = Minecraft.getInstance();
        return mc.mouseHandler.getScaledXPos(mc.getWindow());
    }

    public static double mouseY() {
        Minecraft mc = Minecraft.getInstance();
        return mc.mouseHandler.getScaledYPos(mc.getWindow());
    }

    static KeyEvent key(int key, int code) {
        return new KeyEvent(key, code, 0, false);
    }

    static void show(Identifier id, TextureHandle t) {
        Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(t, (name, folder) -> {
        }));
    }

    static Object texture(Identifier id, int w, int h, boolean smooth) {
        NativeImage img = new NativeImage(w, h, false);
        String name = "thephonemod " + id;
        Painted t = new Painted(img, TextureResources.from2dImage(() -> name, img, smooth ? Gpu.smooth() : Gpu.sharp()));
        Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(t.to) {
            @Override
            public void releaseTexture(TextureHandle old) {
                t.drop();
            }
        });
        return t;
    }

    static NativeImage pixels(Object tex) {
        return ((Painted)tex).pixels;
    }

    static void upload(Object tex) {
        Painted t = (Painted)tex;
        t.pixels.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), t.to.texture());
    }
}
