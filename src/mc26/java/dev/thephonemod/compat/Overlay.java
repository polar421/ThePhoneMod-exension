package dev.thephonemod.compat;

import dev.thephonemod.ui.Gfx;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;

final class Overlay {
    private Overlay() {
    }

    static void hud(Identifier id, Consumer<Gfx> draw) {
        HudElementRegistry.addLast(id, (g, ticks) -> draw.accept(new GfxImpl(g)));
    }

    static void menu(Screen screen, Consumer<Gfx> draw) {
        ScreenEvents.afterExtract(screen).register((s, g, mx, my, ticks) -> draw.accept(new GfxImpl(g)));
    }
}
