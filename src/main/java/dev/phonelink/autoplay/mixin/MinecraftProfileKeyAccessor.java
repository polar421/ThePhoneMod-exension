package dev.phonelink.autoplay.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Reads Minecraft's real profile key manager directly.
 * Other mods (for example NoChatReports) can replace the public getter with an empty manager.
 */
@Mixin(Minecraft.class)
public interface MinecraftProfileKeyAccessor {
    @Accessor("profileKeyPairManager")
    ProfileKeyPairManager phonelinkAutoplay$profileKeyPairManager();
}
