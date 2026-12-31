package dev.thephonemod.compat;

import dev.thephonemod.ThePhoneMod;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

final class PhoneScreen extends DrawnScreen {
    private boolean textInputOn;
    final Screen parent;

    PhoneScreen(Screen parent) {
        this.parent = parent;
    }

    @Override
    public void onClose() {
        Compat.closeScreen();
    }

    @Override
    protected void init() {
        ThePhoneMod.ui().onOpened();
    }

    @Override
    void paint(GuiGraphicsExtractor g, int mx, int my) {
        this.syncTextInput();
        ThePhoneMod.ui().render(new GfxImpl(g), mx, my);
    }

    @Override
    public void onFilesDrop(List<Path> fileList) {
        ThePhoneMod.ui().onFilesDropped(fileList);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent evt) {
        return ThePhoneMod.ui().mouseReleased(evt.x(), evt.y(), Input.button(evt.button())) || super.mouseReleased(evt);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return ThePhoneMod.ui().mouseDragged(event.x(), event.y(), Input.button(event.button())) || super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent ev, boolean doubleClick) {
        boolean handled = ThePhoneMod.ui().mouseClicked(ev.x(), ev.y(), Input.button(ev.button())) || super.mouseClicked(ev, doubleClick);
        this.syncTextInput();
        return handled;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        return ThePhoneMod.ui().mouseScrolled(scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent ev) {
        if (ThePhoneMod.ui().passMovement(Input.key(ev), Input.code(ev), true)) {
            return true;
        }

        boolean handled = ThePhoneMod.ui().keyPressed(Input.key(ev), Input.code(ev), Input.mods(ev)) || super.keyPressed(ev);
        this.syncTextInput();
        return handled;
    }

    @Override
    public boolean keyReleased(KeyEvent ev) {
        ThePhoneMod.ui().passMovement(Input.key(ev), Input.code(ev), false);
        return super.keyReleased(ev);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return ThePhoneMod.ui().charTyped(event.codepointAsString());
    }

    void syncTextInput() {
        boolean want = ThePhoneMod.ui().isTyping();
        if (want != this.textInputOn) {
            this.textInputOn = want;
            Minecraft.getInstance().onTextInputFocusChange(this, want);
        }
    }

    @Override
    public void removed() {
        if (this.textInputOn) {
            this.textInputOn = false;
            Minecraft.getInstance().onTextInputFocusChange(this, false);
        }

        ThePhoneMod.ui().onClosed();
    }
}
