package dev.phonelink.autoplay;

/** Minimal storage boundary used by local score management and tests. */
public interface ScoreStore {
    String get(String key);

    void set(String key, String value);

    void save();
}
