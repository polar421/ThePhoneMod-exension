package dev.thephonemod.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

public final class Shims {
    private Shims() {
    }

    public static SimpleSoundInstance ui(SoundEvent e, float pitch, float volume) {
        return SimpleSoundInstance.forUI(e, pitch, volume);
    }

    public static double mouseX() {
        return Minecraft.getInstance().mouseHandler.xpos();
    }

    public static double mouseY() {
        return Minecraft.getInstance().mouseHandler.ypos();
    }

    static void show(ResourceLocation id, AbstractTexture t) {
        Minecraft.getInstance().getTextureManager().register(id, t);
    }
}
