package dev.phonelink.autoplay.summon;

/** Summon animation choices for the physical VR phone. Pure Java. */
public enum SummonStyle {
    CLASSIC_PULL("Classic Pull",
            "Moves up in a smooth arc. Wakes as it reaches your hand.", 0.42F),
    QUICK_PULL("Quick Pull",
            "Fast short pull. Small movement, no spin.", 0.20F),
    FLIP_REVEAL("Flip Reveal",
            "One controlled half turn. The display faces you at the end.", 0.46F),
    SLIDE_IN("Slide In",
            "Slides in from the stowed pose, keeping its angle.", 0.34F),
    MATERIALIZE("Materialize",
            "Fades in already held with a soft glow.", 0.40F),
    INSTANT("Instant",
            "Attaches to your hand with no transition.", 0.0F);

    public final String label;
    public final String description;
    /** Base duration in seconds before the speed and duration settings. */
    public final float baseDuration;

    SummonStyle(String label, String description, float baseDuration) {
        this.label = label;
        this.description = description;
        this.baseDuration = baseDuration;
    }

    public boolean instant() {
        return this == INSTANT;
    }

    public static SummonStyle fromId(String id) {
        if (id != null) {
            String wanted = id.trim();
            for (SummonStyle s : values()) {
                if (s.name().equalsIgnoreCase(wanted) || s.label.equalsIgnoreCase(wanted)) {
                    return s;
                }
            }
        }
        return CLASSIC_PULL;
    }
}
