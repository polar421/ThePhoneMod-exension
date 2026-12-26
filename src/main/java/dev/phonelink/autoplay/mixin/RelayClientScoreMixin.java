package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.ScorePrivacy;
import dev.thephonemod.proto.Proto;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Blocks score frames at the shared relay send boundary without touching other opcodes. */
@Mixin(targets = "dev.thephonemod.net.RelayClient")
abstract class RelayClientScoreMixin {
    @Inject(method = "send", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$gateScoreSend(byte opcode, byte[] data, CallbackInfo ci) {
        if (opcode == Proto.C_RHYTHM_SCORE) {
            if (!ScorePrivacy.protocolAllowed(opcode)) {
                ci.cancel();
                return;
            }
            ScorePrivacy.noteProtocolQueued(opcode);
        }
    }
}
