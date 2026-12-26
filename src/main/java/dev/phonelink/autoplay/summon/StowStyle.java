package dev.phonelink.autoplay.summon;

/** Put-away animation choices for the physical VR phone. Pure Java. */
public enum StowStyle {
    CLASSIC_STOW("Classic Stow",
            "Moves down in a smooth arc while the screen fades off.", 0.42F),
    QUICK_STOW("Quick Stow",
            "Short fast move with little rotation.", 0.20F),
    FLIP_AWAY("Flip Away",
            "One controlled half turn away from you, then it is gone.", 0.46F),
    SLIDE_AWAY("Slide Away",
            "Slides back to the stowed pose, keeping its angle.", 0.34F),
    POWER_DOWN("Power Down",
            "The screen turns off first. Then the phone fades away.", 0.50F),
    INSTANT_PUT_AWAY("Instant Put-Away",
            "Hides the phone at once with no transition.", 0.0F);

    public final String label;
    public final String description;
    /** Base duration in seconds before the speed and duration settings. */
    public final float baseDuration;

    StowStyle(String label, String description, float baseDuration) {
        this.label = label;
        this.description = description;
        this.baseDuration = baseDuration;
    }

    public boolean instant() {
        return this == INSTANT_PUT_AWAY;
    }

    public static StowStyle fromId(String id) {
        if (id != null) {
            String wanted = id.trim();
            for (StowStyle s : values()) {
                if (s.name().equalsIgnoreCase(wanted) || s.label.equalsIgnoreCase(wanted)) {
                    return s;
                }
            }
        }
        return CLASSIC_STOW;
    }
}
