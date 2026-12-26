package dev.phonelink.autoplay.mixin;

import dev.thephonemod.Config;
import dev.phonelink.autoplay.AutoPlayConfig;
import dev.thephonemod.media.SongPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;

/** Plays Keybeat songs faster while keeping the audio clock in step with the chart. */
@Mixin(SongPlayer.class)
abstract class SongPlayerSpeedMixin {
    @Shadow
    private short[] pcm;
    @Shadow
    private int rate;
    @Shadow
    private volatile boolean stopped;
    @Shadow
    private volatile SourceDataLine line;
    @Shadow
    public volatile float gain;

    @Inject(method = "run", at = @At("HEAD"), cancellable = true)
    private void phonelinkAutoplay$runFaster(CallbackInfo ci) {
        int speed = AutoPlayConfig.rhythmRate;
        if (speed <= 1) {
            return;
        }
        ci.cancel();
        SourceDataLine out = null;
        try {
            AudioFormat format = new AudioFormat((float) this.rate, 16, 1, true, false);
            out = AudioSystem.getSourceDataLine(format);
            out.open(format, 8192);
            byte[] buf = new byte[2048];
            double step = speed;
            double source = 0.0;
            int len = this.pcm.length;
            out.start();
            this.line = out;
            while (!this.stopped && source < len) {
                double remaining = (len - source) / step;
                int count = (int) Math.min(1024.0, Math.ceil(remaining));
                if (count <= 0) {
                    break;
                }
                float volume = Config.mediaVolume * this.gain;
                for (int i = 0; i < count; i++) {
                    double pos = source + i * step;
                    int a = (int) pos;
                    if (a >= len) {
                        a = len - 1;
                    }
                    int b = Math.min(a + 1, len - 1);
                    double frac = pos - a;
                    float sample = (float) (this.pcm[a] * (1.0 - frac) + this.pcm[b] * frac) * volume;
                    int value = Math.round(sample);
                    buf[i * 2] = (byte) value;
                    buf[i * 2 + 1] = (byte) (value >> 8);
                }
                out.write(buf, 0, count * 2);
                source += count * step;
            }
            if (!this.stopped) {
                out.drain();
            }
            this.line = null;
        } catch (Throwable ignored) {
            this.line = null;
        } finally {
            if (out != null) {
                try {
                    out.stop();
                } catch (Throwable ignored) {
                }
                try {
                    out.flush();
                } catch (Throwable ignored) {
                }
                try {
                    out.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }
}
