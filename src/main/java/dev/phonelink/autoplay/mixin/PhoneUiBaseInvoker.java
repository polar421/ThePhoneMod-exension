package dev.phonelink.autoplay.mixin;

import dev.thephonemod.ui.Gfx;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Access to PhoneLink's shared screen layout helpers and state. */
@Mixin(targets = "dev.thephonemod.ui.PhoneUiBase")
public interface PhoneUiBaseInvoker {
    @Invoker("button")
    void phonelinkAutoplay$button(Gfx g, int x, int y, int w, int h, String text, int bg, int fg, Runnable action);

    @Invoker("iconLabelButton")
    void phonelinkAutoplay$iconLabelButton(Gfx g, int x, int y, int w, int h, String[] icon, String label,
                                           int color, Runnable action);

    @Invoker("ellipsize")
    String phonelinkAutoplay$ellipsize(String text, int width);

    @Accessor("sx")
    int phonelinkAutoplay$sx();

    @Accessor("sy")
    int phonelinkAutoplay$sy();

    @Accessor("sw")
    int phonelinkAutoplay$sw();

    @Accessor("sh")
    int phonelinkAutoplay$sh();

    @Accessor("onPhone")
    boolean phonelinkAutoplay$onPhone();

    @Accessor("confirmBlock")
    boolean phonelinkAutoplay$confirmBlock();

    @Accessor("confirmBlock")
    void phonelinkAutoplay$setConfirmBlock(boolean value);

    @Accessor("confirmBuy")
    String phonelinkAutoplay$confirmBuy();

    @Accessor("confirmBuy")
    void phonelinkAutoplay$setConfirmBuy(String value);
}
