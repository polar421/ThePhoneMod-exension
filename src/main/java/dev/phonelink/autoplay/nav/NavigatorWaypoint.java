package dev.phonelink.autoplay.nav;

/** One saved location. Independent of Minecraft classes so it can be unit tested. */
public final class NavigatorWaypoint {
    public static final int MAX_NAME_LENGTH = 32;
    public static final int MAX_COORD = 30_000_000;
    public static final int MAX_Y = 10_000;

    public final String id;
    public String name;
    public String icon;
    public int color;
    public int x;
    public int y;
    public int z;
    public String dimension;
    public boolean favorite;
    public boolean death;

    public NavigatorWaypoint(String id, String name, String icon, int color,
                             int x, int y, int z, String dimension, boolean favorite, boolean death) {
        this.id = id;
        this.name = name;
        this.icon = icon;
        this.color = color & 0xFFFFFF;
        this.x = x;
        this.y = y;
        this.z = z;
        this.dimension = dimension;
        this.favorite = favorite;
        this.death = death;
    }

    public NavigatorWaypoint copy() {
        return new NavigatorWaypoint(this.id, this.name, this.icon, this.color, this.x, this.y, this.z,
                this.dimension, this.favorite, this.death);
    }

    public boolean coordinateInRange() {
        return Math.abs(this.x) <= MAX_COORD && Math.abs(this.z) <= MAX_COORD && Math.abs(this.y) <= MAX_Y;
    }

    public boolean dimensionValid() {
        return this.dimension != null && !this.dimension.isEmpty() && this.dimension.length() <= 80;
    }

    /** Removes formatting characters and control characters, trims, and limits length. */
    public static String cleanName(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder b = new StringBuilder(Math.min(raw.length(), MAX_NAME_LENGTH));
        for (int i = 0; i < raw.length() && b.length() < MAX_NAME_LENGTH; i++) {
            char c = raw.charAt(i);
            if (c == '\u00a7') {
                i++;
                continue;
            }
            if (c < ' ' || c == 127) {
                continue;
            }
            b.append(c);
        }
        return b.toString().trim();
    }

    public static String defaultIcon(String icon) {
        return NavigatorIcons.valid(icon) ? icon : NavigatorIcons.id(NavigatorIcons.DEFAULT_ICON);
    }

    public static int defaultColor(int color) {
        return (color & 0xFFFFFF) == 0 ? NavigatorIcons.DEFAULT_COLOR : color & 0xFFFFFF;
    }
}
