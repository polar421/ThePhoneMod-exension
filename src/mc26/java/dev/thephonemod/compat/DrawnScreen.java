package dev.thephonemod.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

abstract class DrawnScreen extends Screen {
    DrawnScreen() {
        super(Component.literal("Phone"));
    }

    abstract void paint(GuiGraphicsExtractor g, int mx, int my);

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        this.paint(g, mx, my);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float pt) {
        if (Minecraft.getInstance().level == null) {
            super.extractBackground(g, mx, my, pt);
        }
    }
}
