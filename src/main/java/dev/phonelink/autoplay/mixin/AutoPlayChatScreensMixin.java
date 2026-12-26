package dev.phonelink.autoplay.mixin;

import dev.thephonemod.ThePhoneMod;
import dev.phonelink.autoplay.DirectoryAddAll;
import dev.phonelink.autoplay.MixinReflect;
import dev.phonelink.autoplay.PlayerAddOverlay;
import dev.thephonemod.compat.PhoneFonts;
import dev.thephonemod.net.Directory;
import dev.thephonemod.ui.Gfx;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.thephonemod.ui.ChatScreens")
abstract class AutoPlayChatScreensMixin {
    @Inject(method = "drawPlayers", at = @At("RETURN"))
    private void phonelinkExtension$playerAdd(Gfx g, CallbackInfo ci) {
        int sx = MixinReflect.intField(this, "sx");
        int sy = MixinReflect.intField(this, "sy");
        int sw = MixinReflect.intField(this, "sw");
        int sh = MixinReflect.intField(this, "sh");
        if (sw <= 0 || sh <= 0) {
            return;
        }
        DirectoryAddAll.drawButton(g, sx, sy, sw);
        int top = sy + 61;
        int bottom = sy + sh - 10;
        int scroll = MixinReflect.intField(this, "scroll");
        int rowH = 20;
        int y = top - scroll;
        for (Directory.Player p : Directory.players) {
            if (y >= top && y + rowH <= bottom) {
                dev.thephonemod.PhoneData.Contact c = ThePhoneMod.data.contacts.get(p.id());
                boolean blocked = ThePhoneMod.data != null && dev.phonelink.autoplay.PlayerAddOverlay.isBlocked(ThePhoneMod.data.blocked, p.id());
                if (!blocked && (c == null || (!c.mutual() && c.state != 1))) {
                    String tag = c == null ? "" : (c.mutual() ? "Contact" : (c.state == 2 ? "Added you" : "Requested"));
                    int tagW = tag.isEmpty() ? 0 : (int) (PhoneFonts.get().width(tag) * 0.6F) + 6;
                    int bw = Math.max(22, tagW);
                    int bh = 12;
                    int bx = sx + sw - bw - 3;
                    int by = y + 4;
                    boolean pending = PlayerAddOverlay.isPending(p.id());
                    PlayerAddOverlay.drawAdd(g, bx, by, bw, bh, pending);
                    PlayerAddOverlay.add(bx, by, bx + bw, by + bh, p.id(), p.name(), c == null ? 0 : c.state);
                }
            }
            y += rowH;
        }
    }
}
