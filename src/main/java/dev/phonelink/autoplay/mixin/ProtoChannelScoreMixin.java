package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.ScorePrivacy;
import dev.thephonemod.proto.Proto;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Last boundary before encryption/write: blocks queued or replayed score frames after disabling. */
@Mixin(targets = "dev.thephonemod.proto.Proto$Channel")
abstract class ProtoChannelScoreMixin {
    @Inject(method = "writeTyped", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$gateScoreFrame(byte[] typed, CallbackInfo ci) {
        if (typed != null && typed.length > 0 && typed[0] == Proto.C_RHYTHM_SCORE) {
            if (!ScorePrivacy.protocolAllowed(typed[0])) {
                ci.cancel();
                return;
            }
            ScorePrivacy.noteProtocolWritten(typed[0]);
        }
    }
}
