package dev.phonelink.autoplay.nav;

import java.util.Locale;

/** Pure navigation math: headings, bearings, distances, arrival and coordinate conversion. */
public final class NavigatorMath {
    public static final String OVERWORLD = "minecraft:overworld";
    public static final String NETHER = "minecraft:the_nether";
    public static final String END = "minecraft:the_end";

    private static final String[] DIRECTION_NAMES = {
        "North", "Northeast", "East", "Southeast", "South", "Southwest", "West", "Northwest"
    };
    private static final String[] DIRECTION_SHORT = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

    private NavigatorMath() {
    }

    public static float normalizeDegrees(float degrees) {
        float d = degrees % 360.0F;
        if (d < 0.0F) {
            d += 360.0F;
        }
        return d >= 360.0F ? 0.0F : d;
    }

    /**
     * Minecraft yaw 0 faces south (+Z), yaw -90 faces east (+X), yaw 90 faces west (-X) and yaw 180 faces north.
     * The returned heading is clockwise from north in [0, 360).
     */
    public static float headingFromYaw(float yaw) {
        return normalizeDegrees(yaw + 180.0F);
    }

    public static int directionSector(float bearing) {
        float b = normalizeDegrees(bearing);
        return (int) Math.floor((b + 22.5F) / 45.0F) & 7;
    }

    public static String directionName(float bearing) {
        return DIRECTION_NAMES[directionSector(bearing)];
    }

    public static String directionShort(float bearing) {
        return DIRECTION_SHORT[directionSector(bearing)];
    }

    /** Bearing in degrees clockwise from north from one point to another (x east, z south). */
    public static float bearingDegrees(double fromX, double fromZ, double toX, double toZ) {
        double dx = toX - fromX;
        double dz = toZ - fromZ;
        if (dx == 0.0 && dz == 0.0) {
            return 0.0F;
        }
        double deg = Math.toDegrees(Math.atan2(dx, -dz));
        return normalizeDegrees((float) deg);
    }

    /** Bearing of a target relative to the player's facing. Positive is clockwise (right). */
    public static float relativeBearing(float targetBearing, float playerHeading) {
        return normalizeDegrees(targetBearing - playerHeading);
    }

    public static double horizontalDistance(double x1, double z1, double x2, double z2) {
        double dx = x2 - x1;
        double dz = z2 - z1;
        return Math.sqrt(dx * dx + dz * dz);
    }

    public static double distance3d(double x1, double y1, double z1, double x2, double y2, double z2) {
        double dx = x2 - x1;
        double dy = y2 - y1;
        double dz = z2 - z1;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public static boolean arrived(double distance3d, int radius) {
        return distance3d <= Math.max(1, radius);
    }

    public static double overworldToNether(double value) {
        return value / 8.0;
    }

    public static double netherToOverworld(double value) {
        return value * 8.0;
    }

    public static boolean isOverworld(String dimension) {
        return OVERWORLD.equals(dimension);
    }

    public static boolean isNether(String dimension) {
        return NETHER.equals(dimension);
    }

    public static boolean isEnd(String dimension) {
        return END.equals(dimension);
    }

    public static boolean isNetherPair(String a, String b) {
        return (isOverworld(a) && isNether(b)) || (isNether(a) && isOverworld(b));
    }

    public static String dimensionDisplayName(String dimension) {
        if (dimension == null || dimension.isEmpty()) {
            return "Unknown";
        }
        if (isOverworld(dimension)) {
            return "Overworld";
        }
        if (isNether(dimension)) {
            return "Nether";
        }
        if (isEnd(dimension)) {
            return "End";
        }
        int split = dimension.indexOf(':');
        String namespace = split >= 0 ? dimension.substring(0, split) : "";
        String path = split >= 0 ? dimension.substring(split + 1) : dimension;
        String pretty = titleCase(path.replace('_', ' ').replace('/', ' ').trim());
        if (pretty.isEmpty()) {
            pretty = "Custom";
        }
        if (!namespace.isEmpty() && !"minecraft".equals(namespace)) {
            return titleCase(namespace.replace('_', ' ')) + ": " + pretty;
        }
        return pretty;
    }

    private static String titleCase(String text) {
        StringBuilder b = new StringBuilder(text.length());
        boolean start = true;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isWhitespace(c)) {
                if (b.length() > 0 && b.charAt(b.length() - 1) != ' ') {
                    b.append(' ');
                }
                start = true;
            } else if (start) {
                b.append(Character.toUpperCase(c));
                start = false;
            } else {
                b.append(Character.toLowerCase(c));
            }
        }
        return b.toString().trim();
    }

    public static String formatBlocks(double blocks) {
        double d = Math.max(0.0, blocks);
        if (d >= 1000.0) {
            return String.format(Locale.ROOT, "%.1fk blocks", d / 1000.0);
        }
        return String.format(Locale.ROOT, "%.0f blocks", d);
    }

    public static String formatVertical(double dy) {
        if (Math.abs(dy) < 0.5) {
            return "Level";
        }
        String amount = String.format(Locale.ROOT, "%.0f", Math.abs(dy));
        return dy > 0.0 ? amount + " blocks up" : amount + " blocks down";
    }

    public static String formatWhole(double value) {
        return Long.toString(Math.round(value));
    }

    public static String formatEstimate(double value) {
        double rounded = Math.rint(value);
        if (Math.abs(value - rounded) < 0.05) {
            return Long.toString((long) rounded);
        }
        return String.format(Locale.ROOT, "%.1f", value);
    }
}
