package dev.phonelink.autoplay.vr;

/** Actions triggered by desktop keys or VR controller bindings. */
public interface VrControlSink {
    void summon();

    void putAway();

    void switchHand();

    void toggleReposition();

    void resetPosition();
}
