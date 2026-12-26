package dev.thephonemod.ui;

/**
 * Extension-owned text input adapter for the Navigator app. It uses one PhoneUiBase.Field so the
 * host phone treats the Navigator as typing (which also shows the VR virtual keyboard).
 */
public final class NavigatorInput {
    public enum Target { NONE, SEARCH, NAME, CONV_X, CONV_Z }

    private static final PhoneUiBase.Field FIELD = new PhoneUiBase.Field(40);
    private static Target active = Target.NONE;

    private NavigatorInput() {
    }

    public static boolean focusedOn(Object ui) {
        return active != Target.NONE && ui instanceof PhoneUiBase base && base.focused == FIELD;
    }

    public static Target activeTarget() {
        return active;
    }

    public static void focus(Object ui, Target target, String initial) {
        if (ui instanceof PhoneUiBase base) {
            FIELD.set(initial == null ? "" : initial);
            active = target;
            base.focused = FIELD;
        }
    }

    public static void clear(Object ui) {
        if (ui instanceof PhoneUiBase base && base.focused == FIELD) {
            base.focused = null;
        }
        active = Target.NONE;
    }

    public static String text() {
        return FIELD.get();
    }

    public static void setText(String text) {
        FIELD.set(text == null ? "" : text);
    }

    public static int maxLength(Target target) {
        return switch (target) {
            case NAME -> 32;
            case CONV_X, CONV_Z -> 12;
            case SEARCH -> 28;
            default -> 40;
        };
    }

    public static boolean allowed(Target target, char c) {
        if (c == '\u00a7' || c < ' ' || c == 127) {
            return false;
        }
        if (target == Target.CONV_X || target == Target.CONV_Z) {
            return (c >= '0' && c <= '9') || c == '-' || c == '.';
        }
        return true;
    }

    public static void append(String value) {
        if (value == null || active == Target.NONE) {
            return;
        }
        int max = maxLength(active);
        for (int i = 0; i < value.length() && FIELD.text.length() < max; i++) {
            char c = value.charAt(i);
            if (allowed(active, c)) {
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
