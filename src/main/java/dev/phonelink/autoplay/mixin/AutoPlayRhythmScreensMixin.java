package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.AutoPlayConfig;
import dev.phonelink.autoplay.AutoPlayToast;
import dev.phonelink.autoplay.MixinReflect;
import dev.thephonemod.Config;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.games.Rewards;
import dev.thephonemod.media.SongPlayer;
import dev.thephonemod.net.RhythmBoard;
import dev.thephonemod.ui.AutoPlayRateField;
import dev.thephonemod.ui.Gfx;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

@Mixin(targets = "dev.thephonemod.ui.RhythmScreens")
abstract class AutoPlayRhythmScreensMixin {
    @Shadow
    public double rhythmAutoOffset;
    @Shadow
    private boolean rhythmNewBest;
    @Shadow
    private int rhythmCoins;

    @Unique
    private static boolean phonelinkAutoplay$touched;
    @Unique
    private boolean phonelinkAutoplay$autoPlayUsed;
    @Unique
    private Object phonelinkAutoplay$lastPlay;

    @Inject(method = "drawRhythmMenu", at = @At("RETURN"))
    private void phonelinkAutoplay$rateButton(Gfx g, CallbackInfo ci) {
        PhoneUiBaseInvoker ui = (PhoneUiBaseInvoker) (Object) this;
        int w = 48;
        int h = 13;
        int x = ui.phonelinkAutoplay$sx() + ui.phonelinkAutoplay$sw() - w - 6;
        int y = ui.phonelinkAutoplay$sy() + 12;
        if (AutoPlayRateField.focusedOn(this)) {
            AutoPlayRateField.draw(this, g, x, y, w, h);
            return;
        }
        int rate = AutoPlayConfig.rhythmRate;
        ui.phonelinkAutoplay$button(g, x, y, w, h, "RATE " + rate + "x",
                rate > 1 ? -13318311 : -14013902, -1,
                () -> AutoPlayRateField.focus(this, ""));
    }

    @Redirect(method = "rhythmNow", at = @At(value = "INVOKE",
            target = "Ldev/thephonemod/media/SongPlayer;clock()D"))
    private double phonelinkAutoplay$scaledRhythmClock(SongPlayer player) {
        return player.clock() * AutoPlayConfig.rhythmRate;
    }

    @Inject(method = "drawRhythmPlay", at = @At("HEAD"))
    private void phonelinkAutoplay$rhythm(Gfx g, CallbackInfo ci) {
        Object play = MixinReflect.objectField(this, "rhythmPlay");
        if (play != this.phonelinkAutoplay$lastPlay) {
            this.phonelinkAutoplay$lastPlay = play;
            this.phonelinkAutoplay$autoPlayUsed = false;
        }
        if (AutoPlay.enabled() && Compat.phoneOpen()) {
            if (Double.isNaN(this.rhythmAutoOffset)) {
                this.rhythmAutoOffset = 0.0;
                phonelinkAutoplay$touched = true;
            }
            if (play != null) {
                this.phonelinkAutoplay$autoPlayUsed = true;
            }
        } else if (phonelinkAutoplay$touched && this.rhythmAutoOffset == 0.0) {
            this.rhythmAutoOffset = Double.NaN;
            phonelinkAutoplay$touched = false;
        }
    }

    @Redirect(method = "finishRhythm", at = @At(value = "INVOKE",
            target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"))
    private Object phonelinkAutoplay$gateRhythmBest(Map<?, ?> map, Object key, Object value) {
        if (!AutoPlay.scoresAllowed()) {
            AutoPlayToast.scoreBlocked();
            return map.get(key);
        }
        return ((Map<Object, Object>) map).put(key, value);
    }

    @Redirect(method = "finishRhythm", at = @At(value = "INVOKE",
            target = "Ldev/thephonemod/games/Rewards;earn(I)V"))
    private void phonelinkAutoplay$gateRhythmCoins(int coins) {
        if (AutoPlay.scoresAllowed()) {
            Rewards.earn(coins);
        } else {
            this.rhythmCoins = 0;
            AutoPlayToast.scoreBlocked();
        }
    }

    @Redirect(method = "finishRhythm", at = @At(value = "INVOKE",
            target = "Ldev/thephonemod/Config;setGameInt(Ljava/lang/String;I)V"))
    private void phonelinkAutoplay$gateRhythmClears(String key, int value) {
        if (AutoPlay.scoresAllowed()) {
            Config.setGameInt(key, value);
        } else {
            AutoPlayToast.scoreBlocked();
        }
    }

    @Redirect(method = "finishRhythm", at = @At(value = "INVOKE",
            target = "Ldev/thephonemod/net/RhythmBoard;submit(Ljava/lang/String;IIIII)Z"))
    private boolean phonelinkAutoplay$skipAutoPlayedScoreUpload(String song, int perfect, int great, int good, int miss, int combo) {
        if (!AutoPlay.scoresAllowed() || this.phonelinkAutoplay$autoPlayUsed) {
            return false;
        }
        return RhythmBoard.submit(song, perfect, great, good, miss, combo);
    }

    @Inject(method = "finishRhythm", at = @At("RETURN"))
    private void phonelinkAutoplay$resetRun(CallbackInfo ci) {
        this.phonelinkAutoplay$autoPlayUsed = false;
        this.phonelinkAutoplay$lastPlay = null;
        if (!AutoPlay.scoresAllowed()) {
            this.rhythmNewBest = false;
            this.rhythmCoins = 0;
        }
    }
}
