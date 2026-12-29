package dev.thephonemod.compat;

import dev.thephonemod.media.RenderQuirks;
import dev.thephonemod.ui.Gfx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

final class GfxImpl implements Gfx {
    private final GuiGraphicsExtractor g;

    GfxImpl(GuiGraphicsExtractor g) {
        this.g = g;
    }

    @Override
    public int width() {
        return Minecraft.getInstance().getWindow().getGuiScaledWidth();
    }

    @Override
    public int height() {
        return Minecraft.getInstance().getWindow().getGuiScaledHeight();
    }

    @Override
    public void fill(int x1, int y1, int x2, int y2, int argb) {
        this.g.fill(x1, y1, x2, y2, argb);
    }

    @Override
    public void text(String s, int x, int y, int argb) {
        if (Codes.in(s)) {
            this.g.text(PhoneFonts.get(), Codes.read(s), x, y, argb, PhoneFonts.shadow());
        } else {
            this.g.text(PhoneFonts.get(), s, x, y, argb, PhoneFonts.shadow());
        }
    }

    @Override
    public void textScaled(String s, float x, float y, float scale, int argb) {
        this.g.pose().pushMatrix();
        this.g.pose().translate(x, y);
        this.g.pose().scale(scale, scale);
        this.text(s, 0, 0, argb);
        this.g.pose().popMatrix();
    }

    @Override
    public void image(Object texId, int x, int y, int w, int h, int u, int v, int rw, int rh, int texW, int texH) {
        Identifier tex = (Identifier)texId;
        this.g.pose().pushMatrix();
        this.g.pose().translate(x, y);
        this.g.pose().scale((float)w / rw, (float)h / rh);
        this.g.blit(RenderPipelines.GUI_TEXTURED, tex, 0, 0, u, v, rw, rh, texW, texH);
        this.g.pose().popMatrix();
    }

    @Override
    public void camera(Object texId, int x, int y, int w, int h, int u, int v, int rw, int rh, int texW, int texH) {
        boolean up = RenderQuirks.bottomRowFirst();
        this.g.pose().pushMatrix();
        this.g.pose().translate(x, y);
        this.g.pose().scale((float)w / rw, (float)h / rh);
        this.g.blit(Gpu.camera(), (Identifier)texId, 0, 0, u, up ? texH - v : v, rw, rh, rw, up ? -rh : rh, texW, texH);
        this.g.pose().popMatrix();
    }

    @Override
    public void stamp(Object texId, float x, float y, float w, float h, int u, int v, int rw, int rh, int texW, int texH, int argb) {
        this.g.pose().pushMatrix();
        this.g.pose().translate(x, y);
        this.g.pose().scale(w / rw, h / rh);
        this.g.blit(RenderPipelines.GUI_TEXTURED, (Identifier)texId, 0, 0, u, v, rw, rh, rw, rh, texW, texH, argb);
        this.g.pose().popMatrix();
    }

    @Override
    public void pushTurned(float x, float y) {
        this.g.pose().pushMatrix();
        this.g.pose().translate(x, y);
        this.g.pose().rotate((float) (Math.PI / 2));
    }

    @Override
    public void push(float x, float y, float scale) {
        this.g.pose().pushMatrix();
        this.g.pose().translate(x, y);
        this.g.pose().scale(scale, scale);
    }

    @Override
    public void pop() {
        this.g.pose().popMatrix();
    }

    @Override
    public void scissor(int x1, int y1, int x2, int y2) {
        var m = this.g.pose();
        if (Math.abs(m.m01()) <= Math.abs(m.m00())) {
            this.g.enableScissor(x1, y1, x2, y2);
            return;
        }

        // vanilla only clips upright boxes
        float ax = m.m00() * x1 + m.m10() * y1 + m.m20();
        float ay = m.m01() * x1 + m.m11() * y1 + m.m21();
        float bx = m.m00() * x2 + m.m10() * y2 + m.m20();
        float by = m.m01() * x2 + m.m11() * y2 + m.m21();
        m.pushMatrix();
        m.identity();
        this.g.enableScissor(Math.round(Math.min(ax, bx)), Math.round(Math.min(ay, by)), Math.round(Math.max(ax, bx)), Math.round(Math.max(ay, by)));
        m.popMatrix();
    }

    @Override
    public void endScissor() {
        this.g.disableScissor();
    }

    @Override
    public void item(Object stk, int x, int y) {
        ItemStack st = (ItemStack)stk;
        this.g.item(st, x, y);
        this.g.itemDecorations(Minecraft.getInstance().font, st, x, y);
    }
}
