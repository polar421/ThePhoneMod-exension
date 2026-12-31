package dev.thephonemod.compat;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

public final class Shims {
    private Shims() {
    }

    public static SimpleSoundInstance ui(SoundEvent e, float pitch, float volume) {
        return SimpleSoundInstance.forUI(e, pitch, volume);
    }

    static SoundEventListener heard(Consumer<SoundInstance> then) {
        return (s, w, range) -> then.accept(s);
    }

    public static double mouseX() {
        return Minecraft.getInstance().mouseHandler.xpos();
    }

    public static double mouseY() {
        return Minecraft.getInstance().mouseHandler.ypos();
    }

    static KeyEvent key(int key, int code) {
        return new KeyEvent(key, code, 0);
    }

    static void show(Identifier id, AbstractTexture t) {
        Minecraft.getInstance().getTextureManager().register(id, t);
    }

    static Object texture(Identifier id, int w, int h, boolean smooth) {
        NativeImage img = new NativeImage(w, h, false);
        DynamicTexture t = !smooth ? new DynamicTexture(() -> "thephonemod " + id, img) : new DynamicTexture(() -> "thephonemod " + id, img) {
            {
                this.sampler = Gpu.smooth();
            }
        };
        show(id, t);
        return t;
    }

    static NativeImage pixels(Object tex) {
        return ((DynamicTexture)tex).getPixels();
    }

    static void upload(Object tex) {
        ((DynamicTexture)tex).upload();
    }
}
