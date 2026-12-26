package dev.thephonemod.ui;

import dev.phonelink.autoplay.extsettings.ExtensionSettingsUi;

/**
 * Host-package bridge for Extension Settings mixins. Keeps package-private PhoneLink access in a
 * plain extension class so the mixin package stays separate from the host package.
 */
public final class ExtensionSettingsBridge {
    private ExtensionSettingsBridge() {
    }

    /** Cancels the host settings page and draws the extension page while it is open. */
    public static boolean drawSettings(Object ui, Gfx g) {
        if (!(ui instanceof PhoneUiBase base) || !ExtensionSettingsUi.isOpen()) {
            return false;
        }
        if (base.app != PhoneUiBase.App.SETTINGS) {
            ExtensionSettingsUi.close();
            return false;
        }
        ExtensionSettingsUi.draw(g, base, base.sx, base.sy, base.sw, base.sh);
        return true;
    }

    /** Closes the extension page when the phone leaves the Settings app. */
    public static void onDrawApp(Object ui) {
        if (ui instanceof PhoneUiBase base && ExtensionSettingsUi.isOpen()
                && base.app != PhoneUiBase.App.SETTINGS) {
            ExtensionSettingsUi.close();
        }
    }

    /** Adds the Extension Settings row at the end of the host main Settings list. */
    public static int drawMainRow(Object ui, Gfx g, int y) {
        if (!(ui instanceof PhoneUiBase base) || base.app != PhoneUiBase.App.SETTINGS) {
            return y;
        }
        if (base.settingsPage != null || ExtensionSettingsUi.isOpen()) {
            return y;
        }
        PhoneUiBase.roundRect(g, base.sx + 5, y, base.sw - 10, 18, 5, 0xFF1C1C22);
        PhoneUiBase.roundRect(g, base.sx + 8, y + 3, 12, 12, 3, 0xFF8B5CF6);
        Icons.centered(g, Icons.GEAR, base.sx + 14, y + 9, 8.0F, -1);
        base.fitText(g, "Extension Settings", base.sx + 25, y + 5, base.sw - 44, -1);
        g.text("›", base.sx + base.sw - 13, y + 5, 0xFF9A9AA4);
        base.hit(base.sx + 5, y, base.sx + base.sw - 5, y + 18, ExtensionSettingsUi::open);
        return y + 21;
    }

    public static boolean click(Object ui, double mx, double my, int button) {
        if (ui instanceof PhoneUiBase base && ExtensionSettingsUi.isOpen()
                && base.app == PhoneUiBase.App.SETTINGS) {
            if (button == 0) {
                ExtensionSettingsUi.click(mx, my);
            }
            return true;
        }
        return false;
    }

    public static boolean scroll(Object ui, double amount) {
        if (ui instanceof PhoneUiBase base && ExtensionSettingsUi.isOpen()
                && base.app == PhoneUiBase.App.SETTINGS) {
            ExtensionSettingsUi.scroll(amount);
            return true;
        }
        return false;
    }

    public static boolean keyPressed(Object ui, int key) {
        if (ui instanceof PhoneUiBase base && ExtensionSettingsUi.isOpen()
                && base.app == PhoneUiBase.App.SETTINGS) {
            if (key == 41 || key == 42) {
                ExtensionSettingsUi.back();
                return true;
            }
        }
        return false;
    }
}
