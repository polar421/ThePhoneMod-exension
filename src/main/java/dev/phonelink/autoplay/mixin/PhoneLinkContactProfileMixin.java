package dev.phonelink.autoplay.mixin;

import dev.thephonemod.PhoneData;
import dev.thephonemod.ThePhoneMod;
import dev.phonelink.autoplay.ContactServerJoin;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.ui.Gfx;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

/**
 * Adds a Join button for a contact who is on a Minecraft server and resets the Block
 * confirmation between contact profiles. The rest of the profile layout is The Phone Mod's own.
 */
@Mixin(targets = "dev.thephonemod.ui.ChatScreens")
abstract class PhoneLinkContactProfileMixin {
    @Unique
    private static final int PHONELINK_AUTOPLAY$ROW_HEIGHT = 16;
    @Unique
    private static final int PHONELINK_AUTOPLAY$JOIN_COLOR = 0xFF34C759;

    @Shadow
    private UUID personId;

    @Inject(method = "openPerson", at = @At("HEAD"))
    private void phonelinkAutoplay$resetConfirmBlock(UUID id, CallbackInfo ci) {
        PhoneUiBaseInvoker ui = (PhoneUiBaseInvoker) (Object) this;
        if (ui.phonelinkAutoplay$confirmBlock()) {
            ui.phonelinkAutoplay$setConfirmBlock(false);
        }
    }

    @Inject(method = "drawPerson", at = @At("RETURN"))
    private void phonelinkAutoplay$joinButton(Gfx g, CallbackInfo ci) {
        String server = phonelinkAutoplay$joinAddress();
        if (server == null) {
            return;
        }
        PhoneUiBaseInvoker ui = (PhoneUiBaseInvoker) (Object) this;
        int x = ui.phonelinkAutoplay$sx() + 8;
        // Keep the extra button on the bottom edge of the phone screen, below the normal rows.
        int y = ui.phonelinkAutoplay$sy() + ui.phonelinkAutoplay$sh() - PHONELINK_AUTOPLAY$ROW_HEIGHT - 3;
        int w = ui.phonelinkAutoplay$sw() - 16;
        String label = ui.phonelinkAutoplay$ellipsize("Join " + server, w - 12);
        ui.phonelinkAutoplay$button(g, x, y, w, PHONELINK_AUTOPLAY$ROW_HEIGHT, label,
                PHONELINK_AUTOPLAY$JOIN_COLOR, -1, () -> ContactServerJoin.join(server));
    }

    @Unique
    private PhoneData.Contact phonelinkAutoplay$contact() {
        if (this.personId == null || ThePhoneMod.data == null) {
            return null;
        }
        return ThePhoneMod.data.contacts.get(this.personId);
    }

    @Unique
    private String phonelinkAutoplay$joinAddress() {
        if (this.personId == null || ThePhoneMod.data == null) {
            return null;
        }
        if (ThePhoneMod.data.blocked.containsKey(this.personId)
                || this.personId.equals(PhoneData.ANNOUNCEMENTS)
                || this.personId.equals(Compat.myId())) {
            return null;
        }
        PhoneData.Contact contact = phonelinkAutoplay$contact();
        if (contact == null || !contact.mutual() || !contact.online) {
            return null;
        }
        return ContactServerJoin.joinable(contact.status);
    }
}
