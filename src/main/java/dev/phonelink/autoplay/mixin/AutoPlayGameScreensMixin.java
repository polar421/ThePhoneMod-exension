package dev.phonelink.autoplay.mixin;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.ai.BlockAI;
import dev.phonelink.autoplay.ai.FlapAI;
import dev.phonelink.autoplay.ai.RunAI;
import dev.phonelink.autoplay.ai.SnakeAI;
import dev.thephonemod.compat.Compat;
import dev.thephonemod.ui.Gfx;
import dev.thephonemod.games.BlockGame;
import dev.thephonemod.games.FlapGame;
import dev.thephonemod.games.Rewards;
import dev.thephonemod.games.RunGame;
import dev.thephonemod.games.SnakeGame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.thephonemod.ui.GameScreens")
abstract class AutoPlayGameScreensMixin {
    @Shadow
    private BlockGame blocks;
    @Shadow
    private SnakeGame snake;
    @Shadow
    private FlapGame flap;
    @Shadow
    private RunGame run;

    @Inject(method = "drawBlocks", at = @At("HEAD"))
    private void phonelinkAutoplay$blocks(Gfx g, CallbackInfo ci) {
        if (!AutoPlay.enabled() || !Compat.phoneOpen() || this.blocks == null || this.blocks.over()) {
            return;
        }
        int[] m = BlockAI.choose(this.blocks);
        if (m != null) {
            int before = this.blocks.linesCleared();
            if (this.blocks.place(m[0], m[1], m[2]) && this.blocks.linesCleared() > before) {
                Rewards.onBlocksLines(this.blocks.linesCleared() - before);
            }
        }
    }

    @Inject(method = "drawSnake", at = @At("HEAD"))
    private void phonelinkAutoplay$snake(Gfx g, CallbackInfo ci) {
        if (!AutoPlay.enabled() || !Compat.phoneOpen() || this.snake == null || this.snake.over()) {
            return;
        }
        int d = SnakeAI.decide(this.snake);
        if (d >= 0) {
            this.snake.turn(d);
        }
    }

    @Inject(method = "drawFlap", at = @At("HEAD"))
    private void phonelinkAutoplay$flap(Gfx g, CallbackInfo ci) {
        if (!AutoPlay.enabled() || !Compat.phoneOpen() || this.flap == null || this.flap.over()) {
            return;
        }
        if (FlapAI.shouldFlap(this.flap)) {
            this.flap.flap();
        }
    }

    @Inject(method = "drawRun", at = @At("HEAD"))
    private void phonelinkAutoplay$run(Gfx g, CallbackInfo ci) {
        if (!AutoPlay.enabled() || !Compat.phoneOpen() || this.run == null || this.run.over()) {
            return;
        }
        int act = RunAI.decide(this.run);
        switch (act) {
            case RunAI.START -> this.run.move(0);
            case RunAI.LEFT -> this.run.move(-1);
            case RunAI.RIGHT -> this.run.move(1);
            case RunAI.JUMP -> this.run.jump();
            case RunAI.SLIDE -> this.run.slide();
            default -> {
            }
        }
    }
}
