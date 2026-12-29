package dev.thephonemod.proto;

import java.util.Map;
import java.util.UUID;

public final class Creators {
    public static final Map<UUID, String> ALL = Map.of(
        UUID.fromString("ab9e7e51-4617-4b14-9bc3-7fe5c31b3dfe"), "Kagaries",
        UUID.fromString("9c59ec7b-dee6-433c-a56c-bfe1837943b1"), "nickklips",
        UUID.fromString("f3a13091-91cc-47a9-b8ee-401e34ba248f"), "reking"
    );
    public static final String RELAY = "302a300506032b6570032100907a938bb788c8aee1f26c468982e09723d7bc587fe186c0ed4db11816ff2641";

    private Creators() {
    }

    public static boolean is(UUID id) {
        return id != null && ALL.containsKey(id);
    }
}
