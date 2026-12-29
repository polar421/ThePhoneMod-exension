package dev.thephonemod.compat;

import dev.thephonemod.Config;
import dev.thephonemod.media.WebView;
import dev.thephonemod.music.Music;
import dev.thephonemod.music.Spotify;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

public final class Discs {
    private static final float LOUDNESS = 0.55F;
    private static final long PATIENCE = 600L;
    private static Playing now;
    private static String asked;
    private static long askedAt;
    private static long startedAt;
    private static long hushedAt;
    private static long lookedAt;
    private static boolean own;

    private Discs() {
    }

    public static void play(String names) {
        long t = System.currentTimeMillis();
        if (ownMusic(t)) {
            return;
        }

        asked = names;
        askedAt = t;
        SoundManager sounds = Minecraft.getInstance().getSoundManager();
        if (now != null && now.names.equals(names) && !now.isStopped() && sounds.isActive(now)) {
            if (t - hushedAt > 250L) {
                // the game's background music would play right through it
                hushedAt = t;
                sounds.stop(null, SoundSource.MUSIC);
            }
        } else if (now == null || !now.names.equals(names) || t - startedAt > 1500L) {
            startedAt = t;
            Identifier id = find(sounds, names);
            if (id != null) {
                now = new Playing(SoundEvent.createVariableRangeEvent(id), names);
                sounds.play(now);
            }
        }
    }

    private static boolean ownMusic(long t) {
        if (t - lookedAt > 500L) {
            lookedAt = t;
            boolean paused = Music.playingInBrowser() != null ? WebView.paused() : !Spotify.nowPlaying;
            own = Music.nowPlaying() != null && !paused;
        }

        return own;
    }

    private static Identifier find(SoundManager sounds, String names) {
        for (String name : names.split("\\|")) {
            Identifier id = Identifier.fromNamespaceAndPath("minecraft", "music_disc." + name);
            if (sounds.getSoundEvent(id) != null) {
                return id;
            }
        }

        return null;
    }

    private static final class Playing extends AbstractTickableSoundInstance {
        private final String names;
        private float fade;

        Playing(SoundEvent event, String names) {
            super(event, SoundSource.RECORDS, SoundInstance.createUnseededRandom());
            this.names = names;
            this.looping = true;
            this.delay = 0;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.volume = 0.0F;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            boolean wanted = this == now && this.names.equals(asked) && System.currentTimeMillis() - askedAt < PATIENCE;
            this.fade += wanted ? 0.1F : -0.1F;
            if (this.fade <= 0.0F) {
                this.stop();
            }

            this.fade = Math.max(0.0F, Math.min(1.0F, this.fade));
            this.volume = this.fade * LOUDNESS * Config.mediaVolume;
        }
    }
}
