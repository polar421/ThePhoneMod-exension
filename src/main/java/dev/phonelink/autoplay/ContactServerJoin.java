package dev.phonelink.autoplay;

import dev.thephonemod.compat.Compat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

import java.util.regex.Pattern;

/** Joins the Minecraft server that a PhoneLink contact is currently playing on. */
public final class ContactServerJoin {
    private static final Pattern HOST = Pattern.compile("^[A-Za-z0-9._-]{1,253}(?::[0-9]{1,5})?$");
    private static final Pattern IPV6 = Pattern.compile("^\\[[0-9A-Fa-f:.]{2,45}\\](?::[0-9]{1,5})?$");

    private ContactServerJoin() {
    }

    /**
     * Returns the joinable server address from a PhoneLink status, or null when the status
     * is a menu label, singleplayer label, or malformed address.
     */
    public static String joinable(String status) {
        if (status == null) {
            return null;
        }
        String server = status.trim();
        if (server.isEmpty() || server.length() > 255) {
            return null;
        }
        if (server.equals("In menus") || server.equals("In game") || server.equals("Singleplayer")
                || server.startsWith("singleplayer:")) {
            return null;
        }
        if (!HOST.matcher(server).matches() && !IPV6.matcher(server).matches()) {
            return null;
        }
        if (!ServerAddress.isValidAddress(server)) {
            return null;
        }
        ServerAddress address = ServerAddress.parseString(server);
        if (address == null || address.getHost() == null || address.getHost().isBlank()
                || address.getPort() < 1 || address.getPort() > 65535) {
            return null;
        }
        return server;
    }

    /** Closes PhoneLink and starts Minecraft's normal server connection screen. */
    public static boolean join(String status) {
        String server = joinable(status);
        Minecraft minecraft = Minecraft.getInstance();
        if (server == null || minecraft == null) {
            return false;
        }
        Compat.closeScreen();
        ServerData data = new ServerData(server, server, ServerData.Type.OTHER);
        ConnectScreen.startConnecting(new TitleScreen(), minecraft, ServerAddress.parseString(server), data, false, null);
        return true;
    }
}
