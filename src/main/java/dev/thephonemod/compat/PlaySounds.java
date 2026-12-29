package dev.thephonemod.compat;

import dev.thephonemod.ThePhoneMod;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

public final class PlaySounds {
    private record Sound(String id, float pitch, float spread, float volume) {
    }

    private static final Map<String, Sound> SOUNDS = Map.ofEntries(
        Map.entry("tap", new Sound("ui.button.click", 1.0F, 0.0F, 0.25F)),
        Map.entry("flap", new Sound("entity.parrot.fly", 1.1F, 0.2F, 0.7F)),
        Map.entry("coin", new Sound("entity.experience_orb.pickup", 1.0F, 0.35F, 0.2F)),
        Map.entry("good", new Sound("entity.arrow.hit_player", 1.0F, 0.0F, 0.3F)),
        Map.entry("great", new Sound("entity.player.levelup", 1.2F, 0.0F, 0.45F)),
        Map.entry("bad", new Sound("entity.player.hurt", 1.0F, 0.1F, 0.6F)),
        Map.entry("boom", new Sound("entity.generic.explode", 1.1F, 0.2F, 0.3F)),
        Map.entry("place", new Sound("block.stone.place", 0.9F, 0.15F, 0.6F)),
        Map.entry("turn", new Sound("item.book.page_turn", 1.2F, 0.15F, 0.35F)),
        Map.entry("win", new Sound("ui.toast.challenge_complete", 1.0F, 0.0F, 0.5F)),
        Map.entry("dig", new Sound("block.stone.hit", 0.9F, 0.2F, 0.6F)),
        Map.entry("break", new Sound("block.stone.break", 0.9F, 0.2F, 0.7F)),
        Map.entry("fall", new Sound("block.stone.break", 0.6F, 0.1F, 0.9F)),
        Map.entry("beacon", new Sound("block.beacon.activate", 1.3F, 0.0F, 0.6F)),
        Map.entry("heal", new Sound("block.brewing_stand.brew", 1.4F, 0.1F, 0.5F)),
        Map.entry("storm", new Sound("entity.lightning_bolt.thunder", 1.0F, 0.0F, 0.3F))
    );
    private static final Map<String, SoundEvent> EVENTS = new HashMap<>();
    private static final Map<String, Long> LAST = new HashMap<>();

    private PlaySounds() {
    }

    public static void play(String name) {
        Sound s = SOUNDS.get(name);
        if (s == null) {
            ThePhoneMod.LOG.debug("No game sound called {}", name);
            return;
        }

        // the same sound twice in one frame would only be louder
        long now = System.currentTimeMillis();
        Long last = LAST.put(name, now);
        if (last == null || now - last > 25L) {
            start(s.id, s.pitch + (float)(Math.random() - 0.5) * 2.0F * s.spread, s.volume);
        }
    }

    public static void note(String instrument, float pitch, float volume) {
        start("block.note_block." + instrument, pitch, volume);
    }

    private static void start(String id, float pitch, float volume) {
        float v = Math.min(1.0F, volume * PhoneSounds.volume() * 100.0F / PhoneSounds.DEFAULT_VOLUME);
        if (v > 0.002F) {
            SoundEvent e = EVENTS.computeIfAbsent(id, i -> SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("minecraft", i)));
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(e, Math.max(0.5F, Math.min(2.0F, pitch)), v));
        }
    }
}
