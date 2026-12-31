package dev.thephonemod.mixin;

import dev.thephonemod.compat.Compat;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// has to run before Feather starts its frame
@Mixin(value = GameRenderer.class, priority = 500)
public abstract class PhoneScreenMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void thephonemod$screenInHand(CallbackInfo ci) {
        Compat.drawWaitingScreen();
    }
}
