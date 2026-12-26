package dev.thephonemod.ui;

import dev.phonelink.autoplay.summon.SummonStyleUi;

/**
 * Host-package bridge for the Summon Animations Style category. Keeps package-private PhoneLink
 * access in a plain extension class, so the mixin package stays separate from the host package.
 * The category lives inside the existing Style app; it never duplicates the cosmetics inventory.
 */
public final class SummonStyleBridge {
    private SummonStyleBridge() {
    }

    /** Draws the extension category page inside Style and cancels the host Style tabs. */
    public static boolean drawShop(Object ui, Gfx g) {
        if (!(ui instanceof PhoneUiBase base) || !SummonStyleUi.isOpen()) {
            return false;
        }
        if (base.styleEditing != null || (ui instanceof CaseScreens cs && cs.making != null)) {
            SummonStyleUi.close();
            return false;
        }
        SummonStyleUi.draw(g, ui, base.sx, base.sy, base.sw, base.sh);
        return true;
    }

    /** Draws the Summon Animations entry button in the Style header when the tabs are shown. */
    public static void drawEntry(Object ui, Gfx g) {
        if (!(ui instanceof PhoneUiBase base)) {
            return;
        }
        if (base.app != PhoneUiBase.App.SHOP || SummonStyleUi.isOpen()) {
            return;
        }
        if (base.styleEditing != null || (ui instanceof CaseScreens cs && cs.making != null)) {
            return;
        }
        SummonStyleUi.drawEntry(g, base.sx, base.sy, base.sw, base.sh);
    }

    /** Closes the category page when the phone leaves the Style app. */
    public static void onDrawApp(Object ui) {
        if (ui instanceof PhoneUiBase base && base.app != PhoneUiBase.App.SHOP && SummonStyleUi.isOpen()) {
            SummonStyleUi.close();
        }
    }

    public static boolean click(Object ui, double mx, double my, int button) {
        if (!(ui instanceof PhoneUiBase base) || base.app != PhoneUiBase.App.SHOP || button != 0) {
            return false;
        }
        if (SummonStyleUi.isOpen()) {
            return SummonStyleUi.click(mx, my);
        }
        return SummonStyleUi.clickEntry(mx, my);
    }

    public static boolean scroll(Object ui, double amount) {
        if (ui instanceof PhoneUiBase base && base.app == PhoneUiBase.App.SHOP && SummonStyleUi.isOpen()) {
            SummonStyleUi.scroll(amount);
            return true;
        }
        return false;
    }

    public static boolean keyPressed(Object ui, int key) {
        if (!(ui instanceof PhoneUiBase base) || base.app != PhoneUiBase.App.SHOP || !SummonStyleUi.isOpen()) {
            return false;
        }
        if (key == 41 || key == 42) {
            SummonStyleUi.close();
            return true;
        }
        return false;
    }
}
