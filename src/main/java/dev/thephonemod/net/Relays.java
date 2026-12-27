package dev.thephonemod.net;

import dev.thephonemod.proto.Proto;
import java.util.List;

public final class Relays {
    public static final String DEFAULT = "ash-4.vipservers.host:25584";
    static final String KEY = "302a300506032b6570032100907a938bb788c8aee1f26c468982e09723d7bc587fe186c0ed4db11816ff2641";
    public static final String BEFORE = "216.230.234.90:25590";
    // Relay key until 1.2.3, still good for items it gave out
    private static final String LOST_KEY = "302a300506032b65700321003a0d67e8fa79c7f9d6595eb5ebc457f0584de7a5903ecfc5a7e72fb758398da0";
    // Same relay by number, 1.2.3 and older get in this way
    public static final String BY_IP = "162.141.166.231:25584";

    private Relays() {
    }

    static byte[] keyOf(String name) {
        if ((name.equals(DEFAULT) || name.equals(BY_IP)) && !KEY.isEmpty()) {
            return Proto.Secure.unhex(KEY);
        } else {
            return name.equals(BEFORE) ? Proto.Secure.unhex(Proto.COSMETICS_KEY) : null;
        }
    }

    static List<byte[]> issuers() {
        byte[] before = Proto.Secure.unhex(Proto.COSMETICS_KEY);
        byte[] lost = Proto.Secure.unhex(LOST_KEY);
        return KEY.isEmpty() ? List.of(lost, before) : List.of(Proto.Secure.unhex(KEY), lost, before);
    }
}
