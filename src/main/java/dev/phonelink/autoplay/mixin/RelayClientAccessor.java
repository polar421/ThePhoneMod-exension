package dev.phonelink.autoplay.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.ArrayDeque;

/** Access to PhoneLink's relay queues so disabled uploads can be cancelled safely. */
@Mixin(targets = "dev.thephonemod.net.RelayClient")
public interface RelayClientAccessor {
    @Accessor("writeLock")
    Object phonelinkAutoplay$writeLock();

    @Accessor("mainQueue")
    ArrayDeque<byte[]> phonelinkAutoplay$mainQueue();

    @Accessor("held")
    ArrayDeque<byte[]> phonelinkAutoplay$held();
}
