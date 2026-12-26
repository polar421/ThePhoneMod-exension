package dev.thephonemod.ui;

/** Shared access to a The Phone Mod text field used for typing the Keybeat rate. */
public final class AutoPlayRateField {
    private static final PhoneUiBase.Field FIELD = new PhoneUiBase.Field(3);

    private AutoPlayRateField() {
    }

    public static boolean focusedOn(Object ui) {
        return ui instanceof PhoneUiBase base && base.focused == FIELD;
    }

    public static void focus(Object ui, String initial) {
        if (ui instanceof PhoneUiBase base) {
            FIELD.set(initial == null ? "" : initial);
            base.focused = FIELD;
        }
    }

    public static void clear(Object ui) {
        if (ui instanceof PhoneUiBase base && base.focused == FIELD) {
            base.focused = null;
        }
    }

    public static void draw(Object ui, Gfx g, int x, int y, int w, int h) {
        if (ui instanceof PhoneUiBase base) {
            base.field(g, FIELD, x, y, w, h, "1-100");
        }
    }

    public static String text() {
        return FIELD.get();
    }

    public static void typeDigits(String s) {
        if (s == null) {
            return;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9' && FIELD.text.length() < FIELD.max) {
                FIELD.text.append(c);
            }
        }
    }

    public static void backspace() {
        if (FIELD.text.length() > 0) {
            FIELD.text.setLength(FIELD.text.length() - 1);
        }
    }
}
