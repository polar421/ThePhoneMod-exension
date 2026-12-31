package dev.thephonemod.net;

import dev.thephonemod.Config;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.proto.Proto;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;

public final class DiscordAccess {
    private static final byte ASK = -25;
    public static List<Person> people = List.of();
    public static int count;
    public static boolean loaded;
    public static String note = "";

    private DiscordAccess() {
    }

    public static boolean given() {
        return Config.flag("discord.given", false);
    }

    public static void ask(int what, String name) {
        if (Admin.admin && ThePhoneMod.relay.online() && !ThePhoneMod.relay.modern) {
            loaded = true;
            note = "This relay needs its update first";
        } else if (Admin.admin && ThePhoneMod.relay.online()) {
            ThePhoneMod.relay.send(ASK, Proto.w().i(what).s(name).done());
        }
    }

    public static void onState(Proto.Reader r) throws IOException {
        boolean has = r.z();
        long at = r.l();
        Minecraft.getInstance().execute(() -> {
            if (has != given()) {
                Config.hold("discord.given", has);
                Config.save();
                ThePhoneMod.ui().discordChanged(has);
            }

            if (has && at != 0L) {
                ThePhoneMod.discordGiven(at);
            }
        });
    }

    public static void onList(Proto.Reader r) throws IOException {
        String said = r.s();
        int all = r.i();
        int n = Math.min(200, r.i());
        List<Person> now = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            now.add(new Person(r.s(), r.i()));
        }

        Minecraft.getInstance().execute(() -> {
            people = now;
            count = all;
            loaded = true;
            note = said;
        });
    }

    // online: 0 away, 1 online, 2 online with an older phone
    public record Person(String name, int online) {
    }
}
