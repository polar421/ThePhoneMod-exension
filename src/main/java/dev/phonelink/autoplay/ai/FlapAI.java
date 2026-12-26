package dev.phonelink.autoplay.ai;

import dev.thephonemod.games.FlapGame;

public final class FlapAI {
    private FlapAI() {
    }

    public static boolean shouldFlap(FlapGame g) {
        if (g.over()) {
            return false;
        }
        if (!g.started()) {
            return true;
        }
        float target = 73.0F;
        float nearest = Float.MAX_VALUE;
        float gapHalf = 28.0F;
        for (FlapGame.Pillar p : g.pillars()) {
            float right = p.x + FlapGame.PILLAR_W;
            if (right > FlapGame.BIRD_X - FlapGame.BIRD_R && p.x < nearest) {
                nearest = p.x;
                target = p.gapTop + p.gap * 0.5F;
                gapHalf = p.gap * 0.5F;
            }
        }
        float y = g.birdY();
        float vy = g.velocity();
        float margin = Math.max(1.0F, Math.min(6.0F, (gapHalf - 8.0F) * 0.3F));
        if (y > 134.0F) {
            return true;
        }
        if (y > target + margin && vy > -32.0F) {
            return true;
        }
        return y > target + gapHalf * 0.45F;
    }
}
