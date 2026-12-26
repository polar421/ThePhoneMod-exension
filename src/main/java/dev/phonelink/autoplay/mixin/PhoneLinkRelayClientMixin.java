package dev.phonelink.autoplay.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Lets PhoneLink's relay sign-in use the real Mojang profile key manager.
 * NoChatReports replaces Minecraft.getProfileKeyPairManager() with an empty manager
 * unless chat signing is allowed, which makes relay sign-in fail with a signing-key error.
 */
@Mixin(targets = "dev.thephonemod.net.RelayClient")
abstract class PhoneLinkRelayClientMixin {
    @Redirect(method = "keyAuth", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Minecraft;getProfileKeyPairManager()Lnet/minecraft/client/multiplayer/ProfileKeyPairManager;"))
    private static ProfileKeyPairManager phonelinkAutoplay$realProfileKeyManager(Minecraft minecraft) {
        return ((MinecraftProfileKeyAccessor) (Object) minecraft).phonelinkAutoplay$profileKeyPairManager();
    }
}
