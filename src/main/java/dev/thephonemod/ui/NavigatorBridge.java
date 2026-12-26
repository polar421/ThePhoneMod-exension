package dev.thephonemod.ui;

import dev.phonelink.autoplay.nav.NavigatorUi;
import dev.phonelink.autoplay.nav.NavigatorUiState;
import net.minecraft.client.Minecraft;

/**
 * Host-package bridge for Navigator mixins. Keeps all package-private PhoneLink access in a plain
 * extension class (not a mixin) so the mixin package stays separate from the host package.
 */
public final class NavigatorBridge {
    private NavigatorBridge() {
    }

    public static boolean drawApp(Object ui, Gfx g) {
        if (!(ui instanceof PhoneUiBase base)) {
            return false;
        }
        if (NavigatorUiState.active() && base.app == PhoneUiBase.App.GAMES) {
            NavigatorUi.draw(g, ui, base.sx, base.sy, base.sw, base.sh);
            return true;
        }
        if (NavigatorUiState.active()) {
            NavigatorUiState.deactivate();
            NavigatorInput.clear(ui);
        } else if (NavigatorInput.focusedOn(ui)) {
            NavigatorInput.clear(ui);
        }
        return false;
    }

    public static boolean click(Object ui, double mx, double my, int button) {
        if (ui instanceof PhoneUiBase base && NavigatorUiState.active()
                && base.app == PhoneUiBase.App.GAMES && button == 0) {
            return NavigatorUi.click(ui, mx, my);
        }
        return false;
    }

    public static boolean scroll(Object ui, double amount) {
        if (ui instanceof PhoneUiBase base && NavigatorUiState.active()
                && base.app == PhoneUiBase.App.GAMES) {
            NavigatorUi.scroll(amount);
            return true;
        }
        return false;
    }

    public static boolean keyPressed(Object ui, int key) {
        if (ui instanceof LockScreens lock && lock.locked()) {
            return false;
        }
        if (NavigatorInput.focusedOn(ui)) {
            switch (key) {
                case 40, 88 -> NavigatorUi.onEnter(ui);
                case 41 -> NavigatorUi.onEscape(ui);
                case 25 -> {
                    Minecraft mc = Minecraft.getInstance();
                    if (mc != null && mc.keyboardHandler != null) {
                        String clip = mc.keyboardHandler.getClipboard();
                        if (clip != null) {
                            NavigatorInput.append(clip.replace('\n', ' '));
                        }
                    }
                }
                case 42 -> NavigatorInput.backspace();
                default -> {
                }
            }
            return true;
        }
        if (ui instanceof PhoneUiBase base && NavigatorUiState.active()
                && base.app == PhoneUiBase.App.GAMES && key == 41) {
            return NavigatorUi.handleBackKey(ui);
        }
        return false;
    }

    public static boolean charTyped(Object ui, String text) {
        if (NavigatorInput.focusedOn(ui)) {
            NavigatorInput.append(text);
            return true;
        }
        return false;
    }
}
