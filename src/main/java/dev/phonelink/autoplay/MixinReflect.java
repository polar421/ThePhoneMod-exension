package dev.phonelink.autoplay;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

/** Reads package-private fields from PhoneLink screen classes without a compile-time dependency. */
public final class MixinReflect {
    private static final Map<String, Field> FIELDS = new HashMap<>();

    private MixinReflect() {
    }

    public static String enumName(Object target, String name) {
        Object v = value(target, name);
        return v instanceof Enum<?> e ? e.name() : "";
    }

    public static int intField(Object target, String name) {
        Object v = value(target, name);
        return v instanceof Number n ? n.intValue() : 0;
    }

    public static Object objectField(Object target, String name) {
        return value(target, name);
    }

    private static Object value(Object target, String name) {
        if (target == null) {
            return null;
        }
        try {
            Field f = FIELDS.get(name);
            if (f == null) {
                Class<?> c = target.getClass();
                while (c != null && f == null) {
                    try {
                        f = c.getDeclaredField(name);
                        f.setAccessible(true);
                    } catch (NoSuchFieldException e) {
                        c = c.getSuperclass();
                    }
                }
                if (f == null) {
                    return null;
                }
                FIELDS.put(name, f);
            }
            return f.get(target);
        } catch (Exception e) {
            return null;
        }
    }
}
