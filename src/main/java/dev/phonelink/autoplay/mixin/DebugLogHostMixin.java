package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.DebugLog;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.UUID;

/** Logs The Phone Mod lifecycle, relay, contact and hand-phone actions when debug logging is ON. */
@Mixin(targets = "dev.thephonemod.ThePhoneMod")
abstract class DebugLogHostMixin {
    @Inject(method = "start", at = @At("HEAD"))
    private static void phonelinkDebug$start(CallbackInfo ci) {
        DebugLog.log("PHONE", "ThePhoneMod.start");
    }

    @Inject(method = "stopping", at = @At("HEAD"))
    private static void phonelinkDebug$stopping(CallbackInfo ci) {
        DebugLog.log("PHONE", "ThePhoneMod.stopping");
    }

    @Inject(method = "onOpenKey", at = @At("HEAD"))
    private static void phonelinkDebug$onOpenKey(CallbackInfo ci) {
        DebugLog.log("PHONE", "ThePhoneMod.onOpenKey");
    }

    @Inject(method = "onRelayReady", at = @At("HEAD"))
    private static void phonelinkDebug$onRelayReady(CallbackInfo ci) {
        DebugLog.log("PHONE", "ThePhoneMod.onRelayReady");
    }

    @Inject(method = "onRelayPaused", at = @At("HEAD"))
    private static void phonelinkDebug$onRelayPaused(CallbackInfo ci) {
        DebugLog.log("PHONE", "ThePhoneMod.onRelayPaused");
    }

    @Inject(method = "onRelayResumed", at = @At("HEAD"))
    private static void phonelinkDebug$onRelayResumed(CallbackInfo ci) {
        DebugLog.log("PHONE", "ThePhoneMod.onRelayResumed");
    }

    @Inject(method = "onRelayLost", at = @At("HEAD"))
    private static void phonelinkDebug$onRelayLost(CallbackInfo ci) {
        DebugLog.log("PHONE", "ThePhoneMod.onRelayLost");
    }

    @Inject(method = "sendPrivacy", at = @At("HEAD"))
    private static void phonelinkDebug$sendPrivacy(CallbackInfo ci) {
        DebugLog.log("PHONE", "ThePhoneMod.sendPrivacy");
    }

    @Inject(method = "addContact", at = @At("HEAD"))
    private static void phonelinkDebug$addContact(UUID id, CallbackInfo ci) {
        DebugLog.log("PHONE", "ThePhoneMod.addContact " + id);
    }

    @Inject(method = "block", at = @At("HEAD"))
    private static void phonelinkDebug$block(UUID id, CallbackInfo ci) {
        DebugLog.log("PHONE", "ThePhoneMod.block " + id);
    }

    @Inject(method = "unblock", at = @At("HEAD"))
    private static void phonelinkDebug$unblock(UUID id, CallbackInfo ci) {
        DebugLog.log("PHONE", "ThePhoneMod.unblock " + id);
    }

    @Inject(method = "removeContact", at = @At("HEAD"))
    private static void phonelinkDebug$removeContact(UUID id, CallbackInfo ci) {
        DebugLog.log("PHONE", "ThePhoneMod.removeContact " + id);
    }

    @Inject(method = "sendText", at = @At("HEAD"))
    private static void phonelinkDebug$sendText(UUID peer, String text, String reply, CallbackInfo ci) {
        DebugLog.log("PHONE", "ThePhoneMod.sendText peer=" + peer + " len=" + (text == null ? 0 : text.length()));
    }

    @Inject(method = "createGroup", at = @At("HEAD"))
    private static void phonelinkDebug$createGroup(String name, List<UUID> members, CallbackInfo ci) {
        DebugLog.log("PHONE", "ThePhoneMod.createGroup name=" + name + " members=" + (members == null ? 0 : members.size()));
    }

    @Inject(method = "addToGroup", at = @At("HEAD"))
    private static void phonelinkDebug$addToGroup(UUID group, UUID member, CallbackInfo ci) {
        DebugLog.log("PHONE", "ThePhoneMod.addToGroup group=" + group + " member=" + member);
    }

    @Inject(method = "leaveGroup", at = @At("HEAD"))
    private static void phonelinkDebug$leaveGroup(UUID group, CallbackInfo ci) {
        DebugLog.log("PHONE", "ThePhoneMod.leaveGroup " + group);
    }

    @Inject(method = "renameGroup", at = @At("HEAD"))
    private static void phonelinkDebug$renameGroup(UUID group, String name, CallbackInfo ci) {
        DebugLog.log("PHONE", "ThePhoneMod.renameGroup group=" + group + " name=" + name);
    }

    @Inject(method = "lookup", at = @At("HEAD"))
    private static void phonelinkDebug$lookup(String name, CallbackInfo ci) {
        DebugLog.log("PHONE", "ThePhoneMod.lookup " + name);
    }

    @Inject(method = "playClick", at = @At("HEAD"))
    private static void phonelinkDebug$playClick(float volume, CallbackInfo ci) {
        DebugLog.log("PHONE", "ThePhoneMod.playClick volume=" + volume);
    }

    @Inject(method = "playRing", at = @At("HEAD"))
    private static void phonelinkDebug$playRing(CallbackInfo ci) {
        DebugLog.log("PHONE", "ThePhoneMod.playRing");
    }

    @Inject(method = "playMessage", at = @At("HEAD"))
    private static void phonelinkDebug$playMessage(CallbackInfo ci) {
        DebugLog.log("PHONE", "ThePhoneMod.playMessage");
    }
}
