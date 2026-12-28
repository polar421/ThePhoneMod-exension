package dev.thephonemod.net;

import com.mojang.authlib.exceptions.AuthenticationException;
import com.mojang.authlib.exceptions.AuthenticationUnavailableException;
import com.mojang.authlib.exceptions.InsufficientPrivilegesException;
import com.mojang.authlib.exceptions.InvalidCredentialsException;
import com.mojang.authlib.exceptions.UserBannedException;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.net.RelayClient.Refused;
import dev.thephonemod.proto.Proto;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.Signature;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.ProfileKeyPair;
import net.minecraft.world.entity.player.ProfilePublicKey;

final class SignIn {
    private static final long KEY_WAIT = 5L;

    private SignIn() {
    }

    static byte[] prove(String serverId) throws IOException {
        ProfileKeyPair pair = chatKey();
        if (pair == null) {
            ThePhoneMod.LOG.info("The Phone Mod: no chat key, signing in like on a server");
            join(serverId);
            return new byte[0];
        }

        ProfilePublicKey.Data pub = pair.publicKey().data();
        try {
            Signature s = Signature.getInstance("SHA256withRSA");
            s.initSign(pair.privateKey());
            s.update(Proto.loginKeyPayload(serverId, Compat.myId()));
            return Proto.w().b(pub.key().getEncoded()).l(pub.expiresAt().toEpochMilli()).b(pub.keySignature()).b(s.sign()).done();
        } catch (GeneralSecurityException e) {
            throw new Refused("Couldn't sign in with your Minecraft account: " + e.getMessage());
        }
    }

    private static ProfileKeyPair chatKey() {
        try {
            return Minecraft.getInstance().getProfileKeyPairManager().prepareKeyPair().get(KEY_WAIT, TimeUnit.SECONDS).orElse(null);
        } catch (Exception e) {
            return null;
        }
    }

    private static void join(String serverId) throws IOException {
        try {
            Compat.joinServer(serverId);
        } catch (InvalidCredentialsException e) {
            throw new Refused("Your Minecraft login ran out. Restart the game from your launcher");
        } catch (InsufficientPrivilegesException e) {
            throw new Refused("Multiplayer is off for this Minecraft account. Check its Microsoft privacy settings");
        } catch (UserBannedException e) {
            throw new Refused("This Minecraft account is banned from multiplayer");
        } catch (AuthenticationUnavailableException e) {
            throw new IOException("Mojang's servers aren't answering");
        } catch (AuthenticationException e) {
            throw new IOException("Mojang couldn't check your account: " + e.getMessage());
        }
    }
}
